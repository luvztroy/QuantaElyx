package com.quanta.others;

import com.quanta.core.QuantaClient;
import com.quanta.core.QuantaConfig;
import com.quanta.core.QuantaDexLoader;
import com.quanta.core.QuantaLog;
import com.quanta.core.QuantaStrings;
import com.quanta.core.QuantaTelegram;
import com.quanta.core.QuantaUpdater;
import android.content.Context;
import android.content.SharedPreferences;


import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.GZIPOutputStream;

public class QuantaDebug {

    static final String[] PREF_NAMES = {
        "quanta_config", "quanta_server_config", "quanta_bookmarks",
        "quanta_plugin_perms", "quanta_plugin_perms_v2", "quanta_perm_secret",
        "quanta_perm_ipc", "quanta_recent_chats",
        "quanta_search", "quanta_sleep_timer"
    };
    static final String[] TEXT_EXTS = {
        ".json", ".txt", ".log", ".md", ".xml", ".yaml", ".yml", ".properties"
    };

    static JSONObject cachedHookResults = null;

    public static void init(String json) {
        cachedHookResults = null;
        QuantaClient.init(json);
    }

    static String formatFileSize(long size) {
        if (size < 1024) {
            return size + " B";
        }
        if (size < 1024 * 1024) {
            return String.format(Locale.US, "%.0f KB", size / 1024.0);
        }
        return String.format(Locale.US, "%.1f MB", size / (1024.0 * 1024.0));
    }

    static String uptimeText() {
        try {
            String raw = QuantaClient.pythonString("nativeLoadedAt");
            if (raw == null || raw.length() == 0) {
                return "unknown";
            }
            long loadedAt = (long) (Double.parseDouble(raw) * 1000);
            long mins = (System.currentTimeMillis() - loadedAt) / 60000;
            if (mins < 0) {
                mins = 0;
            }
            if (mins >= 60) {
                return (mins / 60) + "h " + (mins % 60) + "m";
            }
            return mins + "m";
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaDebug", "uptimeText: caught Throwable", ignored);
            return "unknown";
        }
    }

    static JSONObject hookResults() {
        if (QuantaClient.closed) {
            com.quanta.core.QuantaLog.i("QuantaDebug",
                "hookResults: plugin closed, serving cached "
                    + (cachedHookResults == null ? 0 : cachedHookResults.length())
                    + " hooks, no Python import");
            return cachedHookResults == null ? new JSONObject() : cachedHookResults;
        }
        try {
            String raw = QuantaClient.pythonString("nativeHookResults");
            cachedHookResults = raw == null ? new JSONObject() : new JSONObject(raw);
            return cachedHookResults;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.i("QuantaDebug",
                "hookResults: Python unavailable, serving cached "
                    + (cachedHookResults == null ? 0 : cachedHookResults.length())
                    + " hooks: " + t);
            return cachedHookResults == null ? new JSONObject() : cachedHookResults;
        }
    }

    static String cloudUsedText() {
        try {
            JSONObject payload = QuantaCloud.gatherSettings();
            byte[] raw = QuantaClient.pythonDumps(payload, false).getBytes("UTF-8");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            GZIPOutputStream gzip = new GZIPOutputStream(out);
            gzip.write(raw);
            gzip.close();
            byte[] compressed = out.toByteArray();
            int encoded = (compressed.length + 2) / 3 * 4;
            return String.valueOf(encoded);
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaDebug", "cloudUsedText: caught Throwable", ignored);
            return null;
        }
    }

    static JSONObject chunkInfo(boolean client) {
        try {
            String raw = QuantaCloud.chunkInfo(client);
            return raw == null ? new JSONObject() : new JSONObject(raw);
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaDebug", "chunkInfo: caught Throwable", ignored);
            return new JSONObject();
        }
    }

    static String debugStr(boolean english, int id, String def) {
        return english ? def : QuantaDexLoader.str(id, def);
    }

    static void cloudStoragePairs(JSONArray pairs, JSONObject data, boolean english) {
        if (data.optBoolean("cloud_known") && !data.isNull("cloud_chunks")
                && data.optInt("cloud_chunks") >= 0) {
            int chunks = data.optInt("cloud_chunks");
            pairs.put(pair(debugStr(english, QuantaStrings.DEBUG_CLOUD_STORAGE, "Cloud storage"), String.format(Locale.US, "\u2248%.1f KB / 4.0 MB",
                chunks * 3000 / 1024.0)));
            pairs.put(pair(debugStr(english, QuantaStrings.DEBUG_CLOUD_KEYS, "Cloud keys"), (chunks + 3) + " / 1024"));
        } else if (data.optBoolean("cloud_known")) {
            pairs.put(pair(debugStr(english, QuantaStrings.DEBUG_CLOUD_STORAGE, "Cloud storage"), debugStr(english, QuantaStrings.DEBUG_NO_BACKUP, "No backup")));
        } else if (!data.isNull("cloud_used")) {
            pairs.put(pair(debugStr(english, QuantaStrings.DEBUG_CLOUD_STORAGE, "Cloud storage"), String.format(Locale.US, "%.1f KB / 4.0 MB",
                data.optDouble("cloud_used") / 1024.0)));
        }
        if (data.optBoolean("client_cloud_known")
                && !data.isNull("client_cloud_chunks")
                && data.optInt("client_cloud_chunks") >= 0) {
            int chunks = data.optInt("client_cloud_chunks");
            pairs.put(pair(debugStr(english, QuantaStrings.DEBUG_CLIENT_CLOUD, "Client cloud"), String.format(Locale.US, "\u2248%.1f KB",
                chunks * 3000 / 1024.0)));
            pairs.put(pair(debugStr(english, QuantaStrings.DEBUG_CLIENT_CLOUD_KEYS, "Client cloud keys"), (chunks + 3) + " / 1024"));
        } else if (data.optBoolean("client_cloud_known")) {
            pairs.put(pair(debugStr(english, QuantaStrings.DEBUG_CLIENT_CLOUD, "Client cloud"), debugStr(english, QuantaStrings.DEBUG_NO_BACKUP, "No backup")));
        }
    }

    static JSONArray pair(String label, String value) {
        JSONArray row = new JSONArray();
        row.put(label);
        row.put(value);
        return row;
    }

    static JSONObject cloudData() {
        JSONObject data = new JSONObject();
        try {
            String used = cloudUsedText();
            if (used == null) {
                data.put("cloud_used", JSONObject.NULL);
            } else {
                data.put("cloud_used", Long.parseLong(used));
            }
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaDebug", "cloudData: caught Throwable", ignored);
            try {
                data.put("cloud_used", JSONObject.NULL);
            } catch (Throwable ignored2) {
                com.quanta.core.QuantaLog.e("QuantaDebug", "cloudData: caught Throwable", ignored2);
            }
        }
        try {
            JSONObject cloud = chunkInfo(false);
            data.put("cloud_chunks", cloud.opt("chunks"));
            data.put("cloud_known", cloud.opt("known"));
            JSONObject client = chunkInfo(true);
            data.put("client_cloud_chunks", client.opt("chunks"));
            data.put("client_cloud_known", client.opt("known"));
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaDebug", "cloudData: caught Throwable", ignored);
        }
        return data;
    }

    public static String nativeDebugExtras() {
        JSONObject groups = new JSONObject();
        try {
            JSONArray quanta = new JSONArray();
            quanta.put(pair("Quanta", QuantaClient.version + " (build " + QuantaClient.build + ")"));
            quanta.put(pair(QuantaDexLoader.str(QuantaStrings.DEBUG_UPTIME, "Uptime"), uptimeText()));
            groups.put("quanta", quanta);
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaDebug", "nativeDebugExtras: caught Throwable", ignored);
        }
        try {
            JSONArray cloud = new JSONArray();
            cloudStoragePairs(cloud, cloudData(), false);
            groups.put("cloud", cloud);
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaDebug", "nativeDebugExtras: caught Throwable", ignored);
        }
        try {
            JSONArray hooks = new JSONArray();
            JSONObject results = hookResults();
            int ok = 0;
            List<String> failed = new ArrayList<String>();
            for (String key : sortedKeys(results)) {
                if (results.optBoolean(key)) {
                    ok++;
                } else {
                    failed.add(key);
                }
            }
            hooks.put(pair(QuantaDexLoader.str(QuantaStrings.DEBUG_METHOD_HOOKS, "Method hooks"), ok + "/" + results.length()));
            for (String label : failed) {
                hooks.put(pair(QuantaDexLoader.str(QuantaStrings.DEBUG_FAILED_HOOK, "Failed hook"), label));
            }
            hooks.put(pair(QuantaDexLoader.str(QuantaStrings.DEBUG_ENGINE_ERROR, "Engine error"), engineErrorText()));
            groups.put("hooks", hooks);
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaDebug", "nativeDebugExtras: caught Throwable", ignored);
        }
        return groups.toString();
    }

    static List<String> sortedKeys(JSONObject data) {
        List<String> keys = new ArrayList<String>();
        java.util.Iterator<String> it = data.keys();
        while (it.hasNext()) {
            keys.add(it.next());
        }
        Collections.sort(keys);
        return keys;
    }

    static Object pluginsController() {
        try {
            Class<?> cls = Class.forName(
                "com.exteragram.messenger.plugins.PluginsController");
            return cls.getMethod("getInstance").invoke(null);
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaDebug", "pluginsController: caught Throwable", ignored);
            return null;
        }
    }

    static Object pluginError() {
        try {
            Object controller = pluginsController();
            if (controller == null) {
                return "unknown";
            }
            Object plugins = QuantaClient.call(controller, "getPlugins", new Class<?>[0]);
            Object plugin = ((java.util.Map<?, ?>) plugins).get("quanta");
            if (plugin == null) {
                return "unknown";
            }
            return plugin.getClass().getMethod("getError").invoke(plugin);
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaDebug", "pluginError: caught Throwable", ignored);
            return "unknown";
        }
    }

    static String engineErrorText() {
        try {
            Object err = pluginError();
            if (err == null) {
                return "none";
            }
            if (err instanceof String) {
                return (String) err;
            }
            try {
                Object msg = err.getClass().getMethod("getMessage").invoke(err);
                if (msg != null) {
                    return String.valueOf(msg);
                }
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaDebug", "engineErrorText: caught Throwable", ignored);
            }
            return String.valueOf(err);
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaDebug", "engineErrorText: caught Throwable", ignored);
            return "unknown";
        }
    }

    static String joinStrings(List<String> parts, String sep) {
        StringBuilder out = new StringBuilder();
        for (int idx = 0; idx < parts.size(); idx++) {
            if (idx > 0) {
                out.append(sep);
            }
            out.append(parts.get(idx));
        }
        return out.toString();
    }

    public static void viewLogs(Object activity) {
        QuantaTelegram.LogViewer.viewLogs(activity);
    }

    public static void clearLogs() {
        QuantaTelegram.LogViewer.clearLogs();
    }

    public static void nativeDebugAction(String action, Object activity) {
        try {
            if ("checkUpdates".equals(action)) {
                QuantaClient.python("nativeCheckUpdates", activity);
            } else if ("previewUpdateSheet".equals(action)) {
                onPreviewUpdateSheet();
            } else if ("previewBranchPrompt".equals(action)) {
                QuantaClient.python("nativeBranchPreview", activity);
            } else if ("testDexSheet".equals(action)) {
                QuantaClient.python("nativeTestDexSheet", activity);
            } else if ("forceFetch".equals(action)) {
                QuantaClient.python("nativeForceFetch", activity);
            } else if ("clearBotStart".equals(action)) {
                QuantaClient.python("nativeClearBotStart", activity);
            } else if ("viewLogs".equals(action)) {
                QuantaTelegram.LogViewer.viewLogs(activity);
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaDebug", "nativeDebugAction: caught Throwable", t);
            QuantaClient.e("[PluginEngine] native debug action failed: " + t);
        }
    }

    static void onPreviewUpdateSheet() {
        try {
            QuantaUpdater.previewStartupSheet();
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaDebug", "onPreviewUpdateSheet: caught Throwable", t);
            QuantaClient.e("[PluginEngine] preview update sheet failed: " + t);
        }
        try {
            reloadSettings();
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaDebug", "onPreviewUpdateSheet: caught Throwable", t);
            QuantaClient.d("[PluginEngine] preview settings reload failed: " + t);
        }
    }

    public static void reloadSettings() throws Exception {
        Object controller = pluginsController();
        if (controller == null) {
            return;
        }
        controller.getClass().getMethod("loadPluginSettings", String.class)
            .invoke(controller, "quanta");
        Class<?> centerClass = Class.forName("org.telegram.messenger.NotificationCenter");
        Object center = centerClass.getMethod("getGlobalInstance").invoke(null);
        int id = centerClass.getField("pluginSettingsRegistered").getInt(null);
        centerClass.getMethod("postNotificationName", int.class, Object[].class)
            .invoke(center, id, new Object[]{"quanta"});
    }

    private static final java.util.concurrent.atomic.AtomicBoolean deleteRunning =
        new java.util.concurrent.atomic.AtomicBoolean();

    public static void nativeDebugDelete(final String chosenCsv) {
        if (!deleteRunning.compareAndSet(false, true)) {
            QuantaClient.i("[delete] ignored: already running");
            return;
        }
        final Object[] loading = QuantaClient.showLoading(null, "debug delete");
        QuantaClient.newThread(new Runnable() {
            public void run() {
                Object[] result = null;
                try {
                    result = runDebugDelete(chosenCsv);
                } finally {
                    final Object[] resultFinal = result;
                    QuantaClient.dismissLoading(loading, "debug delete",
                        new Runnable() {
                            public void run() {
                                deleteRunning.set(false);
                                if (resultFinal != null) {
                                    finishDebugDelete(
                                        (List<String>) resultFinal[0],
                                        (List<String>) resultFinal[1],
                                        (Boolean) resultFinal[2],
                                        (Boolean) resultFinal[3]);
                                }
                            }
                        });
                }
            }
        }, "QuantaDebug-delete").start();
    }

    private static Object[] runDebugDelete(String chosenCsv) {
        List<String> done = new ArrayList<String>();
        List<String> failed = new ArrayList<String>();
        boolean resetChosen = false;
        boolean reload = false;
        try {
            Set<Integer> chosen = new HashSet<Integer>();
            for (String part : chosenCsv.split(",")) {
                if (part.trim().length() > 0) {
                    chosen.add(Integer.parseInt(part.trim()));
                }
            }
            QuantaClient.i("[delete] tapped, chosen: " + chosen);
            if (chosen.isEmpty()) {
                QuantaClient.i("[delete] cancelled, nothing selected");
                return null;
            }
            resetChosen = chosen.contains(2);
            if (chosen.contains(0)) {
                if (QuantaTelegram.LogViewer.clearLogs()) {
                    done.add("Logs cleared");
                } else {
                    failed.add("logs");
                }
            }
            if (chosen.contains(1)) {
                reload = !resetChosen;
                if (deleteQuantaData(false)) {
                    done.add("Quanta files deleted");
                } else {
                    failed.add("Quanta files");
                }
            }
            if (chosen.contains(4)) {
                if (deleteLocaleFolder()) {
                    done.add("Locale folder deleted");
                } else {
                    failed.add("locale folder");
                }
            }
            if (chosen.contains(5)) {
                try {
                    QuantaClient.python("nativeClearBotStart");
                    done.add("Bot start flag cleared");
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.e("QuantaDebug", "nativeDebugDelete: caught Throwable", t);
                    QuantaClient.e("[delete] clear bot start flag failed: " + t);
                    failed.add("bot start flag");
                }
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaDebug", "nativeDebugDelete: caught Throwable", t);
            QuantaClient.e("[delete] native debug delete failed: " + t);
            failed.add("delete");
        }
        return new Object[]{done, failed, reload, resetChosen};
    }

    private static void finishDebugDelete(List<String> done, List<String> failed,
            boolean reload, boolean resetChosen) {
        if (!failed.isEmpty()) {
            QuantaClient.e("[delete] failed: " + failed + ", done: " + done);
            QuantaClient.bulletinUi("error", "Could not delete: " + joinStrings(failed, ", "));
        } else if (!done.isEmpty()) {
            QuantaClient.i("[delete] success: " + done);
            QuantaClient.bulletinUi("success", joinStrings(done, ". "));
        }
        if (reload) {
            reloadPluginForPermissions("quanta");
        }
        if (resetChosen) {
            QuantaClient.i("[delete] reset shared preferences, undo bulletin next");
            try {
                QuantaClient.python("nativeResetWithUndo");
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaDebug", "nativeDebugDelete: caught Throwable", t);
                QuantaClient.e("[delete] reset shared preferences failed: " + t);
                QuantaClient.bulletinUi("error", "Reset failed");
            }
        }
    }

    private static void wipeLog(String label, boolean ok, List<String> failed) {
        if (!ok) failed.add(label);
        QuantaClient.i("[wipe] " + label + " " + (ok ? "ok" : "failed"));
    }

    private static void wipeDir(File dir, String label, List<String> failed) {
        try {
            if (dir != null && dir.exists()) QuantaClient.deleteRecursive(dir);
            wipeLog(label, dir == null || !dir.exists(), failed);
        } catch (Throwable t) {
            QuantaClient.e("[wipe] " + label + " failed: " + t);
            failed.add(label);
        }
    }

    private static int sweepKeys(SharedPreferences prefs, String... prefixes) {
        SharedPreferences.Editor editor = prefs.edit();
        int count = 0;
        for (String key : new ArrayList<String>(prefs.getAll().keySet())) {
            for (String prefix : prefixes) {
                if (key.startsWith(prefix) || key.equals(prefix)) {
                    editor.remove(key);
                    count++;
                    break;
                }
            }
        }
        return editor.commit() ? count : -1;
    }

    static boolean deleteQuantaData(boolean blockWrites) {
        List<String> failed = new ArrayList<String>();
        try {
            Context ctx = QuantaClient.context();
            QuantaClient.i("[wipe] local delete start, cloud untouched");
            try {
                wipeLog("config " + com.quanta.core.QuantaConfig.clearAll(blockWrites), true, failed);
            } catch (Throwable t) {
                QuantaClient.e("[wipe] config failed: " + t);
                failed.add("config");
            }
            Set<String> names = new HashSet<String>(Arrays.asList(PREF_NAMES));
            File[] prefFiles = new File(ctx.getFilesDir().getParentFile(), "shared_prefs").listFiles();
            if (prefFiles != null) {
                for (File file : prefFiles) {
                    String name = file.getName();
                    if (name.startsWith("quanta") && name.endsWith(".xml")
                            && !name.equals("quanta_cloud_backup.xml")) {
                        names.add(name.substring(0, name.length() - 4));
                    }
                }
            }
            for (String name : names) {
                try {
                    SharedPreferences prefs = ctx.getSharedPreferences(name, 0);
                    boolean had = !prefs.getAll().isEmpty();
                    boolean ok = prefs.edit().clear().commit()
                        && (ctx.deleteSharedPreferences(name) || !had);
                    wipeLog("prefs " + name, ok, failed);
                } catch (Throwable t) {
                    QuantaClient.e("[wipe] prefs " + name + " failed: " + t);
                    failed.add("prefs " + name);
                }
            }
            try {
                java.security.KeyStore store = java.security.KeyStore.getInstance("AndroidKeyStore");
                store.load(null);
                if (store.containsAlias("quanta_perm_hmac_v2")) {
                    store.deleteEntry("quanta_perm_hmac_v2");
                }
                if (store.containsAlias("quanta_cloud_bot_token")) {
                    store.deleteEntry("quanta_cloud_bot_token");
                }
                wipeLog("keystore", !store.containsAlias("quanta_perm_hmac_v2")
                    && !store.containsAlias("quanta_cloud_bot_token"), failed);
            } catch (Throwable t) {
                QuantaClient.e("[wipe] keystore failed: " + t);
                failed.add("keystore");
            }
            try {
                Class<?> controllerClass = Class.forName("com.exteragram.messenger.plugins.PluginsController");
                Object controller = controllerClass.getMethod("getInstance").invoke(null);
                java.lang.reflect.Field field = controllerClass.getDeclaredField("preferences");
                field.setAccessible(true);
                int count = sweepKeys((SharedPreferences) field.get(controller),
                    "plugin_setting_quanta_", "quanta_");
                wipeLog("client keys=" + count, count >= 0, failed);
            } catch (Throwable t) {
                QuantaClient.e("[wipe] client keys failed: " + t);
                failed.add("client keys");
            }
            for (int account = 0; account < 5; account++) {
                try {
                    Class<?> messagesClass = Class.forName("org.telegram.messenger.MessagesController");
                    Object messages = messagesClass.getMethod("getInstance", int.class)
                        .invoke(null, account);
                    int count = sweepKeys((SharedPreferences) messagesClass
                        .getMethod("getMainSettings").invoke(messages), "quanta_", "debug_revealed");
                    wipeLog("account " + account + " keys=" + count, count >= 0, failed);
                } catch (Throwable t) {
                    QuantaClient.i("[wipe] account " + account + " skipped: " + t);
                }
            }
            wipeDir(new File(QuantaClient.cacheDir, "quanta"), "cache/quanta", failed);
            wipeDir(new File(QuantaClient.cacheDir, "cloud_restore.backup"), "cloud staging", failed);
            File external = ctx.getExternalFilesDir(null);
            if (external != null) wipeDir(new File(external, "quanta"), "external/quanta", failed);
            wipeDir(new File(QuantaClient.filesDir, "quanta"), "files/quanta", failed);
            if (!QuantaClient.legacyFilesDir.isEmpty()
                    && !QuantaClient.legacyFilesDir.equals(QuantaClient.filesDir)) {
                wipeDir(new File(QuantaClient.legacyFilesDir, "quanta"), "legacy/quanta", failed);
            }
            if (blockWrites) {
                File plugins = new File(QuantaClient.filesDir, "plugins");
                File elyx = new File(plugins, "ElyxPlugins");
                wipeDir(new File(elyx, "quanta"), "source ElyxPlugins/quanta", failed);
                wipeDir(new File(elyx, "quanta_backup"), "source backup", failed);
                wipeDir(new File(new File(elyx, "archives"), "quanta.elyx"), "archive quanta.elyx", failed);
                wipeDir(new File(new File(elyx, "archives"), "quanta.elyx.zip"), "archive quanta.elyx.zip", failed);
                wipeDir(new File(new File(plugins, "archives"), "quanta.elyx"), "plugins archive quanta.elyx", failed);
                wipeDir(new File(plugins, "quanta.py"), "source quanta.py", failed);
                wipeDir(new File(plugins, "quanta.py.bak"), "source quanta.py.bak", failed);
                wipeDir(new File(new File(plugins, "elyx_local_libs"), "quanta"), "elyx_local_libs/quanta", failed);
            }
            QuantaClient.i("[wipe] local delete " + (failed.isEmpty() ? "ok" : "incomplete " + failed));
            return failed.isEmpty();
        } catch (Throwable t) {
            QuantaClient.e("[wipe] local delete failed: " + t);
            return false;
        }
    }

    public static void wipeAllLocalData() {
        wipeAllLocalData(0L);
    }

    private static boolean reinstalledAfterDelete(long deleteRequestedAt) {
        try {
            File source = new File(new File(new File(QuantaClient.filesDir,
                "plugins"), "ElyxPlugins"), "quanta");
            if (!new File(source, "metainfo.yml").isFile()) {
                return false;
            }
            if (deleteRequestedAt > 0
                    && source.lastModified() > deleteRequestedAt) {
                return true;
            }
            Object controller = pluginsController();
            if (controller == null) {
                return false;
            }
            Object plugins = QuantaClient.call(controller, "getPlugins",
                new Class<?>[0]);
            return plugins instanceof java.util.Map
                && ((java.util.Map<?, ?>) plugins).containsKey("quanta");
        } catch (Throwable t) {
            QuantaClient.e("[wipe] reinstall check failed: " + t);
            return false;
        }
    }

    private static Object permissionsCall(String className, String method)
            throws Exception {
        return QuantaDexLoader.loadClass("permissions.dex",
            "com.quanta.permissions." + className,
            QuantaDexLoader.assetLoader()).getMethod(method).invoke(null);
    }

    public static void wipeAllLocalData(long deleteRequestedAt) {
        if (!QuantaClient.closed || reinstalledAfterDelete(deleteRequestedAt)) {
            QuantaClient.i("[wipe] skipped, quanta reinstalled after delete closed="
                + QuantaClient.closed);
            return;
        }
        QuantaClient.i("[wipe] Quanta deleted, cloud untouched");
        QuantaClient.closed = true;
        List<String> failed = new ArrayList<String>();
        try { wipeLog("perm v2 " + permissionsCall("QuantaPermissionsV2", "removeAllData"), true, failed); }
        catch (Throwable t) { QuantaClient.e("[wipe] perm v2 failed: " + t); failed.add("perm v2"); }
        try { wipeLog("perm old " + permissionsCall("QuantaPermissions", "clearAllData"), true, failed); }
        catch (Throwable t) { QuantaClient.e("[wipe] perm old failed: " + t); failed.add("perm old"); }
        try { wipeLog("scan cache " + permissionsCall("QuantaPermissionsScan", "clearScanCache"), true, failed); }
        catch (Throwable t) { QuantaClient.e("[wipe] scan cache failed: " + t); failed.add("scan cache"); }
        try { permissionsCall("QuantaPermissionsLog", "clearAllActivity"); wipeLog("perm activity", true, failed); }
        catch (Throwable t) { QuantaClient.e("[wipe] perm activity failed: " + t); failed.add("perm activity"); }
        if (!QuantaClient.closed || reinstalledAfterDelete(deleteRequestedAt)) {
            QuantaClient.i("[wipe] aborted, quanta reinstalled during wipe");
            return;
        }
        boolean ok = deleteQuantaData(true) && failed.isEmpty();
        try {
            QuantaClient.python("nativeWipeLocalData");
        } catch (Throwable t) {
            android.util.Log.w("QuantaWipe", "[wipe] python skipped after unload: " + t);
        }
        android.util.Log.i("QuantaWipe", "[wipe] all local " + (ok ? "deleted ok" : "incomplete")
            + ", cloud untouched");
    }


    static void reloadPluginForPermissions(String pid) {
        try {
            Object controller = pluginsController();
            if (controller == null) {
                return;
            }
            Object plugins = QuantaClient.call(controller, "getPlugins", new Class<?>[0]);
            Object plugin = ((java.util.Map<?, ?>) plugins).get(pid);
            if (plugin == null) {
                return;
            }
            boolean enabled = (Boolean) plugin.getClass().getMethod("isEnabled").invoke(plugin);
            if (!enabled) {
                return;
            }
            Class<?> callbackClass = Class.forName("org.telegram.messenger.Utilities$Callback");
            java.lang.reflect.Method setEnabled = controller.getClass().getMethod("setPluginEnabled",
                String.class, boolean.class, callbackClass);
            setEnabled.invoke(controller, pid, false, null);
            setEnabled.invoke(controller, pid, true, null);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaDebug", "reloadPluginForPermissions: caught Throwable", t);
            QuantaClient.e("[PluginEngine] permission reload failed: " + t);
        }
    }

    static boolean deleteLocaleFolder() {
        try {
            File folder = new File(new File(QuantaClient.filesDir, "quanta"), "locales");
            if (folder.isDirectory()) {
                QuantaClient.deleteRecursive(folder);
            }
            QuantaClient.python("nativeClearCachedLanguage");
            QuantaClient.i("[PluginEngine] locale folder deleted");
            return !folder.exists();
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaDebug", "deleteLocaleFolder: caught Throwable", t);
            QuantaClient.e("[PluginEngine] delete locale folder failed: " + t);
            return false;
        }
    }

    static File appFilesDir() {
        try {
            Class<?> loader = Class.forName("org.telegram.messenger.ApplicationLoader");
            Object fixed = loader.getMethod("getFilesDirFixed").invoke(null);
            if (fixed instanceof File) {
                return (File) fixed;
            }
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaDebug", "appFilesDir: caught Throwable", ignored);
        }
        Context ctx = QuantaClient.context();
        return ctx == null ? null : ctx.getFilesDir();
    }

    public static String nativeDebugFilesData() {
        try {
            List<String[]> roots = new ArrayList<String[]>();
            File appBase = appFilesDir();
            if (appBase != null) {
                roots.add(new String[]{
                    QuantaClient.string("app_files", "App files"),
                    new File(appBase, "quanta").getPath()});
            }
            if (QuantaClient.filesDir != null && QuantaClient.filesDir.length() > 0) {
                roots.add(new String[]{
                    QuantaClient.string("plugin_files", "Plugin files"),
                    new File(new File(QuantaClient.filesDir), "quanta").getPath()});
            }
            if (QuantaClient.legacyFilesDir != null
                    && QuantaClient.legacyFilesDir.length() > 0
                    && !QuantaClient.legacyFilesDir.equals(QuantaClient.filesDir)) {
                roots.add(new String[]{"Legacy plugin files",
                    new File(new File(QuantaClient.legacyFilesDir), "quanta").getPath()});
            }
            if (QuantaClient.cacheDir != null && QuantaClient.cacheDir.length() > 0) {
                roots.add(new String[]{
                    QuantaClient.string("cache", "Cache"),
                    new File(new File(QuantaClient.cacheDir), "quanta").getPath()});
            }
            Set<String> seen = new HashSet<String>();
            JSONArray groups = new JSONArray();
            long total = 0;
            int count = 0;
            SimpleDateFormat stamp = new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US);
            for (String[] root : roots) {
                File quantaDir = new File(root[1]);
                String real;
                try {
                    real = quantaDir.getCanonicalPath();
                } catch (Throwable ignored) {
                    com.quanta.core.QuantaLog.e("QuantaDebug", "nativeDebugFilesData: caught Throwable", ignored);
                    real = quantaDir.getAbsolutePath();
                }
                if (!seen.add(real)) {
                    continue;
                }
                List<JSONObject> files = new ArrayList<JSONObject>();
                if (quantaDir.isDirectory()) {
                    List<File> all = new ArrayList<File>();
                    collectFilesFlat(quantaDir, all);
                    for (File file : all) {
                        try {
                            JSONObject item = new JSONObject();
                            String rel = quantaDir.toURI().relativize(file.toURI()).getPath();
                            item.put("rel", rel);
                            item.put("full", file.getPath());
                            item.put("size", file.length());
                            item.put("detail", formatFileSize(file.length()) + " \u00b7 "
                                + stamp.format(new Date(file.lastModified())));
                            files.add(item);
                            total += file.length();
                            count++;
                        } catch (Throwable ignored) {
                            com.quanta.core.QuantaLog.e("QuantaDebug", "nativeDebugFilesData: caught Throwable", ignored);
                        }
                    }
                }
                Collections.sort(files, new java.util.Comparator<JSONObject>() {
                    public int compare(JSONObject a, JSONObject b) {
                        return a.optString("rel").compareTo(b.optString("rel"));
                    }
                });
                if (!files.isEmpty()) {
                    JSONObject group = new JSONObject();
                    group.put("label", root[0]);
                    JSONArray items = new JSONArray();
                    for (JSONObject item : files) {
                        items.put(item);
                    }
                    group.put("files", items);
                    groups.put(group);
                }
            }
            JSONObject data = new JSONObject();
            data.put("groups", groups);
            data.put("subtitle", QuantaClient.string("files_subtitle", "{count} files \u00b7 {size}")
                .replace("{count}", String.valueOf(count))
                .replace("{size}", formatFileSize(total)));
            return data.toString();
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaDebug", "nativeDebugFilesData: caught Throwable", t);
            QuantaClient.e("[PluginEngine] native debug files failed: " + t);
            return "{}";
        }
    }

    static void collectFilesFlat(File dir, List<File> out) {
        File[] files = dir.listFiles();
        if (files == null) {
            return;
        }
        for (File file : files) {
            if (file.isDirectory()) {
                collectFilesFlat(file, out);
            } else {
                out.add(file);
            }
        }
    }

    public static void nativeDebugFile(String action, String full, String rel) {
        try {
            if ("view".equals(action)) {
                String ext = "";
                int dot = full.lastIndexOf('.');
                if (dot >= 0) {
                    ext = full.substring(dot).toLowerCase(Locale.US);
                }
                boolean text = false;
                for (String allowed : TEXT_EXTS) {
                    if (allowed.equals(ext)) {
                        text = true;
                        break;
                    }
                }
                if (text) {
                    QuantaTelegram.LogViewer.viewTextFile(full, rel);
                } else {
                    QuantaClient.bulletin("info", rel + " \u00b7 "
                        + formatFileSize(new File(full).length()));
                }
            } else if ("share".equals(action)) {
                QuantaTelegram.LogViewer.shareFile(new File(full));
            } else if ("delete".equals(action)) {
                new File(full).delete();
                QuantaClient.bulletin("success", "Deleted " + rel);
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaDebug", "nativeDebugFile: caught Throwable", t);
            QuantaClient.e("[PluginEngine] native debug file failed: " + t);
            if ("delete".equals(action)) {
                QuantaClient.bulletin("error", "Could not delete " + rel);
            }
        }
    }
}
