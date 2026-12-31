package com.quanta.core;

import com.quanta.others.QuantaCloud;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

public class QuantaConfig {

    private static final String JSON_PREFIX = "quanta_json:";
    private static final ConcurrentHashMap<String, Object> values =
        new ConcurrentHashMap<String, Object>();
    private static SharedPreferences prefs;
    private static SharedPreferences serverPrefs;
    private static final ConcurrentHashMap<String, String> serverValues =
        new ConcurrentHashMap<String, String>();
    private static volatile boolean loaded;
    private static volatile boolean wiped;
    private static volatile String lastChangedKey;
    private static final AtomicLong configGeneration = new AtomicLong();

    public static void init(String clientJson) {
        loadFromClient();
    }

    public static boolean ready() {
        if (!loaded) {
            loadFromClient();
        }
        return loaded && !wiped;
    }

    private static void loadFromClient() {
        if (loaded || wiped) {
            return;
        }
        try {
            Class<?> loader = Class.forName("org.telegram.messenger.ApplicationLoader");
            Object context = loader.getField("applicationContext").get(null);
            if (context instanceof Context) {
                load((Context) context);
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaConfig", "client load failed", t);
        }
    }

    public static String takeLastChangedKey() {
        String key = lastChangedKey;
        lastChangedKey = null;
        return key == null ? "" : key;
    }

    public static long generation() {
        return configGeneration.get();
    }

    public static void resetWiped() {
        wiped = false;
        loaded = false;
    }

    public static void load(Context context) {
        if (wiped || loaded || context == null) {
            return;
        }
        synchronized (QuantaConfig.class) {
        if (wiped || loaded || context == null) {
            return;
        }
        loaded = true;
        try {
            prefs = context.getSharedPreferences("quanta_config", Context.MODE_PRIVATE);
            serverPrefs = context.getSharedPreferences("quanta_server_config", Context.MODE_PRIVATE);
            for (Map.Entry<String, ?> entry : serverPrefs.getAll().entrySet()) {
                if (entry.getValue() != null) {
                    serverValues.put(entry.getKey(), String.valueOf(entry.getValue()));
                }
            }
            Map<String, ?> all = prefs.getAll();
            for (Map.Entry<String, ?> entry : all.entrySet()) {
                Object value = entry.getValue();
                if (value instanceof String
                        && ((String) value).startsWith(JSON_PREFIX)) {
                    value = parseJsonValue(
                        ((String) value).substring(JSON_PREFIX.length()));
                }
                values.putIfAbsent(entry.getKey(), value);
            }
            mergeStoreJson();
            sweepDeadKeys();
            migrateLegacyIdentity();
            migrateVibrationStrength();
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaConfig", "load failed", t);
        }
        configGeneration.incrementAndGet();
        }
    }

    private static void migrateVibrationStrength() {
        if (Boolean.TRUE.equals(values.get("in_chat_vibration_percent_v1"))) {
            return;
        }
        int old = getInt("in_chat_vibration", 0);
        int percent = old <= 0 ? 0 : old == 1 ? 25 : old == 2 ? 50
            : old == 3 ? 75 : old == 4 ? 100 : Math.min(100, old);
        set("in_chat_vibration", percent);
        set("in_chat_vibration_percent_v1", true);
        com.quanta.core.QuantaLog.i("QuantaConfig",
            "[vibration] migrated strength " + old + " -> " + percent + "%");
    }

    private static Object parseJsonValue(String text) {
        try {
            String trimmed = text.trim();
            if (trimmed.startsWith("{")) {
                return new JSONObject(trimmed);
            }
            if (trimmed.startsWith("[")) {
                return new JSONArray(trimmed);
            }
            if ("true".equals(trimmed)) {
                return Boolean.TRUE;
            }
            if ("false".equals(trimmed)) {
                return Boolean.FALSE;
            }
            try {
                return Long.valueOf(trimmed);
            } catch (NumberFormatException ignored) {
            }
            return Double.valueOf(trimmed);
        } catch (Throwable ignored) {
            return text;
        }
    }

    private static void mergeStoreJson() {
        try {
            if (prefs.getBoolean("store_json_migrated_v1", false)) {
                return;
            }
            Class<?> loader = Class.forName("org.telegram.messenger.ApplicationLoader");
            File base = (File) loader.getMethod("getFilesDirFixed").invoke(null);
            File file = new File(base, "quanta/store.json");
            if (!file.exists()) {
                return;
            }
            byte[] data = new byte[(int) file.length()];
            FileInputStream input = new FileInputStream(file);
            int read = 0;
            while (read < data.length) {
                int n = input.read(data, read, data.length - read);
                if (n < 0) {
                    break;
                }
                read += n;
            }
            input.close();
            if (read <= 0) {
                return;
            }
            JSONObject store = new JSONObject(new String(data, 0, read, "UTF-8"));
            Iterator<String> keys = store.keys();
            SharedPreferences.Editor editor = prefs.edit();
            while (keys.hasNext()) {
                String key = keys.next();
                Object value = store.opt(key);
                if (value == null || value == JSONObject.NULL) {
                    continue;
                }
                values.put(key, value);
                putEditor(editor, key, value);
            }
            editor.apply();
            File backup = new File(base, "quanta/store.json.bak");
            if (!file.renameTo(backup)) {
                prefs.edit().putBoolean("store_json_migrated_v1", true).apply();
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaConfig", "store import failed", t);
        }
    }

    private static void putEditor(SharedPreferences.Editor editor, String key, Object value) {
        if (value instanceof Boolean) {
            editor.putBoolean(key, (Boolean) value);
        } else if (value instanceof Integer) {
            editor.putInt(key, (Integer) value);
        } else if (value instanceof Long) {
            editor.putLong(key, (Long) value);
        } else if (value instanceof JSONArray || value instanceof JSONObject) {
            editor.putString(key, JSON_PREFIX + value.toString());
        } else if (value instanceof Number) {
            editor.putString(key, JSON_PREFIX + String.valueOf(value));
        } else {
            editor.putString(key, String.valueOf(value));
        }
    }

    public static void setBoolean(String key, boolean value) {
        set(key, Boolean.valueOf(value));
    }

    public static void setLong(String key, long value) {
        set(key, Long.valueOf(value));
    }

    public static void setString(String key, String value) {
        set(key, value);
    }

    public static void setJson(String key, String json) {
        if (json == null) {
            set(key, null);
            return;
        }
        set(key, parseJsonValue(json));
    }

    public static void remove(String key) {
        set(key, null);
    }

    public static Object get(String key) {
        if (!loaded) {
            loadFromClient();
        }
        return values.get(key);
    }

    public static boolean has(String key) {
        if (!loaded) {
            loadFromClient();
        }
        return values.containsKey(key);
    }

    public static String getJson(String key) {
        if (!loaded) {
            loadFromClient();
        }
        if (!values.containsKey(key)) {
            return null;
        }
        Object value = values.get(key);
        if (value == null) {
            return "null";
        }
        if (value instanceof JSONObject || value instanceof JSONArray
                || value instanceof Boolean || value instanceof Number) {
            return String.valueOf(value);
        }
        return JSONObject.quote(String.valueOf(value));
    }

    public static boolean getPrefBoolean(String key, boolean fallback) {
        if (!loaded) {
            loadFromClient();
        }
        boolean value = fallback;
        boolean present = false;
        try {
            if (prefs != null) {
                present = prefs.contains(key);
                value = prefs.getBoolean(key, fallback);
            }
        } catch (ClassCastException ignored) {
            Object stored = values.get(key);
            value = stored instanceof Boolean ? (Boolean) stored : fallback;
            present = stored instanceof Boolean;
        }
        if (present) {
            values.put(key, Boolean.valueOf(value));
        }
        return value;
    }

    public static boolean getBoolean(String key, boolean fallback) {
        if (!loaded) loadFromClient();
        Object value = values.get(key);
        return value instanceof Boolean ? (Boolean) value : fallback;
    }

    public static int getInt(String key, int fallback) {
        if (!loaded) loadFromClient();
        Object value = values.get(key);
        return value instanceof Number ? ((Number) value).intValue() : fallback;
    }

    public static String getString(String key, String fallback) {
        if (!loaded) loadFromClient();
        Object value = values.get(key);
        return value != null ? String.valueOf(value) : fallback;
    }

    public static void set(String key, Object value) {
        setInternal(key, value, false);
    }

    public static boolean setCommitted(String key, String json) {
        Object value;
        if (json == null) {
            value = null;
        } else if (json.startsWith("\"")) {
            try {
                value = new JSONObject("{\"v\":" + json + "}").optString("v");
            } catch (Throwable ignored) {
                value = json;
            }
        } else {
            value = parseJsonValue(json);
        }
        return setInternal(key, value, true);
    }

    private static final String[] DEAD_KEYS = {
        "cloud_auto_backup", "cloud_include_app_settings",
        "client_autosync", "client_autoapply", "flags_overrides",
        "flags_test_early_access", "dex_b64", "eaf_sha256",
        "signature_b64", "file_hashes", "dex_download_telegram",
        "author_handle", "channel_username", "group_username",
        "log_pack", "targeted_update_endpoint", "update_tag_beta",
        "update_tag_dev", "update_tag_stable"
    };

    public static boolean isDeadKey(String key) {
        if (key == null) {
            return false;
        }
        for (String dead : DEAD_KEYS) {
            if (dead.equals(key)) {
                return true;
            }
        }
        return key.matches("update_branch_[0-9]+")
            || key.matches("announcement_seen_[0-9]+_.*")
            || key.matches("bot_start_done_[0-9]+")
            || key.startsWith("signing_")
            || key.startsWith("install_token_")
            || key.equals("install_signing_secret");
    }

    private static JSONObject nestedObject(Object value) {
        if (value instanceof JSONObject) {
            try {
                return new JSONObject(value.toString());
            } catch (Throwable ignored) {
                return new JSONObject();
            }
        }
        if (value instanceof String) {
            try {
                return new JSONObject((String) value);
            } catch (Throwable ignored) {
            }
        }
        return new JSONObject();
    }

    private static void migrateLegacyIdentity() {
        try {
            java.util.ArrayList<String> keys =
                new java.util.ArrayList<String>(values.keySet());
            SharedPreferences.Editor editor =
                prefs == null ? null : prefs.edit();
            int removed = 0;
            int branch = -1;
            boolean botDone = Boolean.TRUE.equals(
                values.get("bot_start_done"));
            for (String key : keys) {
                Object value = values.get(key);
                if (key.matches("update_branch_[0-9]+")) {
                    if (value instanceof Number) {
                        branch = Math.max(branch,
                            ((Number) value).intValue());
                    }
                    values.remove(key);
                    if (editor != null) editor.remove(key);
                    removed++;
                } else if (key.matches(
                        "announcement_seen_[0-9]+_.*")) {
                    String rest = key.substring(
                        "announcement_seen_".length());
                    String migrated = "announcement_seen_all_"
                        + rest.substring(rest.indexOf('_') + 1);
                    values.put(migrated, Boolean.TRUE);
                    if (editor != null) {
                        editor.remove(key);
                        editor.putBoolean(migrated, true);
                    }
                    values.remove(key);
                    removed++;
                } else if (key.matches("bot_start_done_[0-9]+")) {
                    botDone = botDone || Boolean.TRUE.equals(value)
                        || (value instanceof Number
                            && ((Number) value).doubleValue() != 0);
                    values.remove(key);
                    if (editor != null) editor.remove(key);
                    removed++;
                } else if (key.startsWith("signing_")
                        || key.startsWith("install_token_")
                        || key.equals("install_signing_secret")) {
                    values.remove(key);
                    if (editor != null) editor.remove(key);
                    removed++;
                }
            }
            if (branch >= 0 && !values.containsKey("update_branch")) {
                values.put("update_branch", Long.valueOf(branch));
                if (editor != null) {
                    editor.putLong("update_branch", branch);
                }
            }
            if (botDone && !Boolean.TRUE.equals(
                    values.get("bot_start_done"))) {
                values.put("bot_start_done", Boolean.TRUE);
                if (editor != null) {
                    editor.putBoolean("bot_start_done", true);
                }
            }
            Object indexRaw = values.get("announcement_seen_index");
            if (indexRaw instanceof String) {
                java.util.LinkedHashSet<String> seen =
                    new java.util.LinkedHashSet<String>();
                for (String line : ((String) indexRaw).split("\n")) {
                    String key = line.trim();
                    if (key.matches("announcement_seen_[0-9]+_.*")) {
                        String rest = key.substring(
                            "announcement_seen_".length());
                        key = "announcement_seen_all_"
                            + rest.substring(rest.indexOf('_') + 1);
                    }
                    if (key.startsWith("announcement_seen_all_")) {
                        seen.add(key);
                    }
                }
                while (seen.size() > 20) {
                    seen.remove(seen.iterator().next());
                }
                StringBuilder index = new StringBuilder();
                for (String key : seen) {
                    if (index.length() > 0) index.append("\n");
                    index.append(key);
                }
                values.put("announcement_seen_index", index.toString());
                if (editor != null) {
                    editor.putString("announcement_seen_index",
                        index.toString());
                }
            }
            for (String nestedKey : new String[]{
                    "hidefolders_data", "hidefolders_allchats"}) {
                if (!values.containsKey(nestedKey)) {
                    continue;
                }
                JSONObject nested = nestedObject(values.get(nestedKey));
                java.util.ArrayList<String> nestedKeys =
                    new java.util.ArrayList<String>();
                Iterator<String> it = nested.keys();
                while (it.hasNext()) {
                    nestedKeys.add(it.next());
                }
                boolean changed = false;
                java.util.TreeSet<Integer> union =
                    new java.util.TreeSet<Integer>();
                JSONArray current = nested.optJSONArray("_all");
                for (int i = 0; current != null
                        && i < current.length(); i++) {
                    int id = current.optInt(i, 0);
                    if (id != 0) union.add(Integer.valueOf(id));
                }
                boolean allChats = nested.optBoolean("_all", false);
                for (String nestedName : nestedKeys) {
                    if (!nestedName.matches("_[0-9]+")
                            && !nestedName.matches("_acct[0-9]+")) {
                        continue;
                    }
                    changed = true;
                    removed++;
                    if ("hidefolders_data".equals(nestedKey)) {
                        JSONArray ids = nested.optJSONArray(nestedName);
                        for (int i = 0; ids != null
                                && i < ids.length(); i++) {
                            int id = ids.optInt(i, 0);
                            if (id != 0) {
                                union.add(Integer.valueOf(id));
                            }
                        }
                    } else {
                        allChats = allChats
                            || nested.optBoolean(nestedName, false);
                    }
                    nested.remove(nestedName);
                }
                if (changed) {
                    if ("hidefolders_data".equals(nestedKey)) {
                        JSONArray ids = new JSONArray();
                        for (Integer id : union) {
                            ids.put(id.intValue());
                        }
                        nested.put("_all", ids);
                    } else {
                        nested.put("_all", allChats);
                    }
                    values.put(nestedKey, nested);
                    if (editor != null) {
                        putEditor(editor, nestedKey, nested);
                    }
                }
            }
            if (editor != null && removed > 0) {
                editor.apply();
            }
            if (removed > 0) {
                com.quanta.core.QuantaLog.i("QuantaConfig",
                    "[identity] legacy account keys migrated removed="
                        + removed);
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaConfig",
                "legacy identity migration failed", t);
        }
    }

    private static void sweepDeadKeys() {
        StringBuilder removed = new StringBuilder();
        SharedPreferences.Editor editor = prefs == null ? null : prefs.edit();
        for (String dead : DEAD_KEYS) {
            if (values.remove(dead) != null
                    || (prefs != null && prefs.contains(dead))) {
                if (removed.length() > 0) {
                    removed.append(",");
                }
                removed.append(dead);
            }
            if (editor != null) {
                editor.remove(dead);
            }
        }
        if (editor != null && removed.length() > 0) {
            editor.apply();
        }
        if (removed.length() > 0) {
            com.quanta.core.QuantaLog.i("QuantaConfig",
                "[dead-keys] swept " + removed);
        }
    }

    public static boolean isInternalKey(String key) {
        return key != null && (isDeadKey(key)
            || key.startsWith("cloud_last_") || key.startsWith("cloud_include_")
            || key.startsWith("new_seen_") || key.startsWith("announcement_seen_")
            || key.startsWith("perm_blocked_")
            || key.startsWith("perm_used_") || key.startsWith("perm_event_")
            || key.startsWith("install_source_") || key.startsWith("bot_start_done")
            || key.startsWith("crash_report_") || key.equals("update_last_checked")
            || key.equals("cloud_client_last_applied") || key.equals("telemetry_queue")
            || key.equals("cloud_new_device_checked") || key.equals("telemetry_pending")
            || key.equals("cloud_new_device_pending") || key.equals("permRegrantV1")
            || key.equals("permGrandfatheredV1")
            || key.equals("in_chat_vibration_percent_v1")
            || key.startsWith("changelog_")
            || key.equals("perm_install_warn"));
    }

    private static boolean setInternal(String key, Object value, boolean commit) {
        if (wiped || (value != null && isDeadKey(key))) {
            if (value != null && isDeadKey(key)) {
                com.quanta.core.QuantaLog.i("QuantaConfig",
                    "[dead-keys] write rejected key=" + key);
            }
            return false;
        }
        if (!loaded) {
            loadFromClient();
        }
        Object old = values.get(key);
        boolean changed = value == null ? old != null : !value.equals(old);
        if (!changed && !commit) {
            return prefs != null;
        }
        if (value == null) {
            values.remove(key);
        } else {
            values.put(key, value);
        }
        if (changed) {
            lastChangedKey = key;
            configGeneration.incrementAndGet();
        }
        boolean ok = prefs != null;
        if (prefs != null) {
            SharedPreferences.Editor editor = prefs.edit();
            if (value == null) {
                editor.remove(key);
            } else {
                putEditor(editor, key, value);
            }
            if (commit) {
                ok = editor.commit();
            } else {
                editor.apply();
            }
        }
        if (changed && ok && Boolean.TRUE.equals(values.get("cloud_auto_sync"))
                && !isInternalKey(key)) {
            try {
                if (com.quanta.core.QuantaDexLoader.isReady(
                        com.quanta.core.QuantaDexLoader.dexBuild())) {
                    com.quanta.core.QuantaDexLoader.extrasCall(
                        "com.quanta.others.QuantaCloud", "settingsChanged",
                        new Class<?>[]{String.class}, key);
                }
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaConfig",
                    "[cloud] auto sync notify failed key=" + key, t);
            }
        }
        if ("plugin_permissions_enabled".equals(key) && commit) {
            com.quanta.core.QuantaLog.i("QuantaConfig",
                "[PluginEngine] permission master write enabled=" + value
                    + " committed=" + ok);
        }
        return ok;
    }

    public static JSONObject snapshot() {
        if (!loaded) {
            loadFromClient();
        }
        JSONObject store = new JSONObject();
        for (Map.Entry<String, Object> entry : values.entrySet()) {
            try {
                store.put(entry.getKey(), entry.getValue());
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaConfig", "snapshot: caught Throwable", ignored);
            }
        }
        return store;
    }

    public static void syncFrom(JSONObject store) {
        Iterator<String> keys = store.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            Object value = store.opt(key);
            if (value != null && value != JSONObject.NULL
                && !isDeadKey(key)
                && !value.equals(values.get(key))) {
                set(key, value);
            }
        }
    }
    public static synchronized String clearAll(boolean blockWrites) {
        int count = values.size() + serverValues.size();
        values.clear();
        serverValues.clear();
        lastChangedKey = null;
        boolean prefsOk = true;
        boolean serverOk = true;
        try {
            if (prefs != null) {
                prefsOk = prefs.edit().clear().commit();
            }
        } catch (Throwable t) {
            prefsOk = false;
            com.quanta.core.QuantaLog.e("QuantaConfig", "clearAll prefs failed", t);
        }
        try {
            if (serverPrefs != null) {
                serverOk = serverPrefs.edit().clear().commit();
            }
        } catch (Throwable t) {
            serverOk = false;
            com.quanta.core.QuantaLog.e("QuantaConfig", "clearAll server prefs failed", t);
        }
        try {
            if (QuantaClient.filesDir != null
                    && QuantaClient.filesDir.length() > 0) {
                new File(QuantaClient.filesDir,
                    "quanta/bootstrap.json").delete();
            }
        } catch (Throwable ignored) {
        }
        prefs = null;
        serverPrefs = null;
        wiped = blockWrites;
        loaded = !blockWrites;
        configGeneration.incrementAndGet();
        String result = "keys=" + count + " prefs=" + prefsOk
            + " serverPrefs=" + serverOk;
        com.quanta.core.QuantaLog.i("QuantaConfig", "[wipe] config clear " + result);
        return result;
    }

    public static void setServerConfig(String json) {
        try {
            JSONObject config = new JSONObject(json);
            java.util.HashMap<String, String> next = new java.util.HashMap<String, String>();
            Iterator<String> keys = config.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                Object value = config.opt(key);
                if (value == null || value == JSONObject.NULL) {
                    continue;
                }
                next.put(key, String.valueOf(value));
            }
            if (next.equals(serverValues)) {
                return;
            }
            configGeneration.incrementAndGet();
            serverValues.clear();
            serverValues.putAll(next);
            if (serverPrefs != null) {
                SharedPreferences.Editor editor = serverPrefs.edit();
                editor.clear();
                for (Map.Entry<String, String> entry : next.entrySet()) {
                    editor.putString(entry.getKey(), entry.getValue());
                }
                editor.apply();
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaConfig", "server config failed", t);
        }
    }

    public static String getServerString(String key, String fallback) {
        if (!loaded) {
            try {
                Class<?> loader = Class.forName("org.telegram.messenger.ApplicationLoader");
                Object context = loader.getField("applicationContext").get(null);
                if (context instanceof Context) {
                    load((Context) context);
                }
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaConfig", "getServerString: caught Throwable", ignored);
            }
        }
        String value = serverValues.get(key);
        return value != null && value.length() > 0 ? value : fallback;
    }

}
