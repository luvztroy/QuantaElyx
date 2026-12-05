package com.quanta.plugins;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import com.chaquo.python.PyObject;
import com.chaquo.python.Python;

public class QuantaPermissions {

    public static final String UI = "ui";
    public static final String MESSAGES_READ = "messages.read";
    public static final String MESSAGES_SEND = "messages.send";
    public static final String NETWORK = "network";
    public static final String FILES = "files";
    public static final String INTENTS = "intents";
    public static final String HOOKS = "hooks";
    public static final String NATIVE = "native";

    public static final List<String> ALL = Collections.unmodifiableList(Arrays.asList(
            UI, MESSAGES_READ, MESSAGES_SEND, NETWORK, FILES, INTENTS, HOOKS, NATIVE));

    private static final Set<String> KNOWN = Collections.unmodifiableSet(new LinkedHashSet<>(ALL));

    public static final int ISOLATED = 0;
    public static final int GATED = 1;
    public static final int TRUSTED = 2;

    private static final String PREFS_NAME = "quanta_plugin_perms";
    private static final String KEY_PERMS_PREFIX = "plugin_perms_";
    private static final String KEY_DENIED_PREFIX = "plugin_denied_";
    private static final String KEY_LEVEL_PREFIX = "plugin_level_";
    private static final String KEY_TAG_PREFIX = "plugin_tag_";
    private static final String KEY_FP_PREFIX = "plugin_fp_";
    private static final String SECRET_PREFS = "quanta_perm_secret";
    private static final String SECRET_KEY = "secret";

    private static Context appContext;

    private QuantaPermissions() {
    }

    public static void init(Context context) {
        if (context != null) {
            appContext = context.getApplicationContext();
        }
        SharedPreferences p = prefs();
        if (p == null) {
            return;
        }
        boolean firstRun = secretMissing();
        secret();
        if (!firstRun) {
            return;
        }
        Set<String> ids = new LinkedHashSet<>();
        for (String key : p.getAll().keySet()) {
            if (key.startsWith(KEY_PERMS_PREFIX)) {
                ids.add(key.substring(KEY_PERMS_PREFIX.length()));
            } else if (key.startsWith(KEY_DENIED_PREFIX)) {
                ids.add(key.substring(KEY_DENIED_PREFIX.length()));
            } else if (key.startsWith(KEY_LEVEL_PREFIX)) {
                ids.add(key.substring(KEY_LEVEL_PREFIX.length()));
            }
        }
        for (String pluginId : ids) {
            if (!verified(p, pluginId)) {
                SharedPreferences.Editor editor = p.edit();
                writeTag(editor, p, pluginId);
                editor.apply();
            }
        }
    }

    private static SharedPreferences prefs() {
        if (appContext == null) {
            return null;
        }
        return appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    private static boolean secretMissing() {
        return appContext.getSharedPreferences(SECRET_PREFS, Context.MODE_PRIVATE)
                .getString(SECRET_KEY, null) == null;
    }

    private static byte[] secret() {
        SharedPreferences store = appContext.getSharedPreferences(SECRET_PREFS, Context.MODE_PRIVATE);
        String saved = store.getString(SECRET_KEY, null);
        if (saved != null) {
            try {
                return Base64.decode(saved, Base64.NO_WRAP);
            } catch (Exception ignored) {
            }
        }
        byte[] fresh = new byte[32];
        new SecureRandom().nextBytes(fresh);
        store.edit().putString(SECRET_KEY, Base64.encodeToString(fresh, Base64.NO_WRAP)).apply();
        return fresh;
    }

    private static String tag(SharedPreferences p, String pluginId, boolean withFp) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret(), "HmacSHA256"));
            String payload = pluginId + "\n" + p.getString(KEY_PERMS_PREFIX + pluginId, "<none>")
                    + "\n" + p.getString(KEY_DENIED_PREFIX + pluginId, "<none>")
                    + "\n" + (p.contains(KEY_LEVEL_PREFIX + pluginId)
                            ? String.valueOf(p.getInt(KEY_LEVEL_PREFIX + pluginId, ISOLATED)) : "<none>");
            if (withFp) {
                payload += "\n" + p.getString(KEY_FP_PREFIX + pluginId, "<none>");
            }
            return Base64.encodeToString(mac.doFinal(payload.getBytes("UTF-8")), Base64.NO_WRAP);
        } catch (Exception e) {
            return null;
        }
    }

    private static boolean verified(SharedPreferences p, String pluginId) {
        String stored = p.getString(KEY_TAG_PREFIX + pluginId, null);
        return stored != null && (stored.equals(tag(p, pluginId, true)) || stored.equals(tag(p, pluginId, false)));
    }

    private static void writeTag(SharedPreferences.Editor editor, SharedPreferences p, String pluginId) {
        String value = tag(p, pluginId, true);
        if (value != null) {
            editor.putString(KEY_TAG_PREFIX + pluginId, value);
        }
    }

    private static void sign(SharedPreferences p, String pluginId) {
        SharedPreferences.Editor editor = p.edit();
        writeTag(editor, p, pluginId);
        editor.apply();
    }

    private static void wipeGrants(SharedPreferences.Editor editor, String pluginId) {
        editor.putString(KEY_PERMS_PREFIX + pluginId, "")
                .putString(KEY_DENIED_PREFIX + pluginId, "");
    }

    public static boolean isKnown(String perm) {
        return perm != null && KNOWN.contains(perm);
    }

    public static List<String> sanitize(Collection<String> perms) {
        List<String> out = new ArrayList<>();
        if (perms == null) {
            return out;
        }
        for (String key : ALL) {
            if (perms.contains(key)) {
                out.add(key);
            }
        }
        return out;
    }

    private static List<String> parseCsv(String csv) {
        List<String> out = new ArrayList<>();
        if (csv == null) {
            return out;
        }
        for (String part : csv.split(",")) {
            String key = part.trim();
            if (!key.isEmpty() && isKnown(key) && !out.contains(key)) {
                out.add(key);
            }
        }
        return out;
    }

    private static String toCsv(List<String> perms) {
        StringBuilder sb = new StringBuilder();
        for (String perm : sanitize(perms)) {
            if (sb.length() > 0) {
                sb.append(",");
            }
            sb.append(perm);
        }
        return sb.toString();
    }


    public static String getStoredCsv(String pluginId) {
        SharedPreferences p = prefs();
        if (p == null || pluginId == null || !verified(p, pluginId)) {
            return null;
        }
        return p.getString(KEY_PERMS_PREFIX + pluginId, null);
    }

    public static synchronized void setGranted(String pluginId, String csv) {
        if (!viaQuantaPermissions()) {
            return;
        }
        SharedPreferences p = prefs();
        if (p == null || pluginId == null) {
            return;
        }
        List<String> clean = parseCsv(csv);
        clean.remove(UI);
        Set<String> denied = new LinkedHashSet<>(verified(p, pluginId)
                ? parseCsv(p.getString(KEY_DENIED_PREFIX + pluginId, ""))
                : Collections.<String>emptyList());
        denied.removeAll(clean);
        SharedPreferences.Editor editor = p.edit()
                .putString(KEY_PERMS_PREFIX + pluginId, toCsv(clean))
                .putString(KEY_DENIED_PREFIX + pluginId, toCsv(new ArrayList<>(denied)));
        if (!verified(p, pluginId)) {
            editor.putInt(KEY_LEVEL_PREFIX + pluginId, ISOLATED);
        }
        editor.apply();
        sign(p, pluginId);
    }

    public static synchronized void clear(String pluginId) {
        if (!viaQuantaPermissions()) {
            return;
        }
        SharedPreferences p = prefs();
        if (p == null || pluginId == null) {
            return;
        }
        p.edit().remove(KEY_PERMS_PREFIX + pluginId)
                .remove(KEY_DENIED_PREFIX + pluginId)
                .remove(KEY_LEVEL_PREFIX + pluginId)
                .remove(KEY_TAG_PREFIX + pluginId)
                .remove(KEY_FP_PREFIX + pluginId).apply();
    }

    public static String getFingerprint(String pluginId) {
        SharedPreferences p = prefs();
        if (p == null || pluginId == null || !verified(p, pluginId)) {
            return null;
        }
        return p.getString(KEY_FP_PREFIX + pluginId, null);
    }

    public static synchronized void setFingerprint(String pluginId, String fingerprint) {
        if (!viaQuantaPermissions()) {
            return;
        }
        SharedPreferences p = prefs();
        if (p == null || pluginId == null || fingerprint == null) {
            return;
        }
        p.edit().putString(KEY_FP_PREFIX + pluginId, fingerprint).apply();
        sign(p, pluginId);
    }

    public static boolean isDenied(String pluginId, String perm) {
        SharedPreferences p = prefs();
        if (p == null || pluginId == null || perm == null || !verified(p, pluginId)) {
            return false;
        }
        return parseCsv(p.getString(KEY_DENIED_PREFIX + pluginId, "")).contains(perm);
    }

    public static synchronized void deny(String pluginId, String perm) {
        if (!viaQuantaPermissions()) {
            return;
        }
        SharedPreferences p = prefs();
        if (p == null || pluginId == null || !isKnown(perm) || UI.equals(perm)) {
            return;
        }
        Set<String> current = new LinkedHashSet<>(verified(p, pluginId)
                ? parseCsv(p.getString(KEY_DENIED_PREFIX + pluginId, ""))
                : Collections.<String>emptyList());
        current.add(perm);
        SharedPreferences.Editor editor = p.edit()
                .putString(KEY_DENIED_PREFIX + pluginId, toCsv(new ArrayList<>(current)));
        if (!verified(p, pluginId)) {
            editor.putString(KEY_PERMS_PREFIX + pluginId, "");
        }
        editor.apply();
        sign(p, pluginId);
    }

    public static void grant(String pluginId, String perm) {
        if (!viaQuantaPermissions()) {
            return;
        }
        if (!isKnown(perm) || UI.equals(perm)) {
            return;
        }
        Set<String> current = new LinkedHashSet<>(getEffectiveRaw(pluginId));
        current.add(perm);
        setGranted(pluginId, toCsv(new ArrayList<>(current)));
    }

    public static void revoke(String pluginId, String perm) {
        if (!viaQuantaPermissions()) {
            return;
        }
        if (!isKnown(perm) || UI.equals(perm)) {
            return;
        }
        Set<String> current = new LinkedHashSet<>(getEffectiveRaw(pluginId));
        current.remove(perm);
        setGranted(pluginId, toCsv(new ArrayList<>(current)));
    }


    public static List<String> getEffectiveRaw(String pluginId) {
        String raw = getStoredCsv(pluginId);
        if (raw == null) {
            return new ArrayList<>(Collections.singletonList(UI));
        }
        List<String> stored = parseCsv(raw);
        if (!stored.contains(UI)) {
            stored.add(0, UI);
        }
        return sanitize(stored);
    }

    public static List<String> getEffective(String pluginId) {
        int level = getLevel(pluginId);
        if (level == ISOLATED) {
            return new ArrayList<>(Collections.singletonList(UI));
        }
        List<String> raw = getEffectiveRaw(pluginId);
        if (level != TRUSTED) {
            raw.remove(HOOKS);
            raw.remove(NATIVE);
        }
        return raw;
    }

    public static String getEffectiveCsv(String pluginId) {
        return toCsv(getEffective(pluginId));
    }

    public static int getLevel(String pluginId) {
        SharedPreferences p = prefs();
        if (p == null || pluginId == null) {
            return ISOLATED;
        }
        String key = KEY_LEVEL_PREFIX + pluginId;
        if (!verified(p, pluginId)) {
            SharedPreferences.Editor editor = p.edit();
            wipeGrants(editor, pluginId);
            editor.putInt(key, ISOLATED).apply();
            sign(p, pluginId);
            return ISOLATED;
        }
        if (p.contains(key)) {
            return clampLevel(p.getInt(key, ISOLATED));
        }
        List<String> raw = getEffectiveRaw(pluginId);
        int derived;
        if (raw.contains(HOOKS) || raw.contains(NATIVE)) {
            derived = TRUSTED;
        } else if (raw.size() > 1) {
            derived = GATED;
        } else {
            derived = ISOLATED;
        }
        p.edit().putInt(key, derived).apply();
        sign(p, pluginId);
        return derived;
    }

    public static synchronized void setLevel(String pluginId, int level) {
        if (!viaQuantaPermissions()) {
            return;
        }
        SharedPreferences p = prefs();
        if (p == null || pluginId == null) {
            return;
        }
        int clamped = clampLevel(level);
        SharedPreferences.Editor editor = p.edit().putInt(KEY_LEVEL_PREFIX + pluginId, clamped);
        if (!verified(p, pluginId)) {
            wipeGrants(editor, pluginId);
        }
        editor.apply();
        sign(p, pluginId);
        if (clamped == ISOLATED) {
            setGranted(pluginId, "");
        } else if (clamped == GATED) {
            revoke(pluginId, HOOKS);
            revoke(pluginId, NATIVE);
        }
    }

    private static int clampLevel(int level) {
        return Math.max(ISOLATED, Math.min(TRUSTED, level));
    }


    public static boolean has(String pluginId, String perm) {
        if (UI.equals(perm)) {
            return true;
        }
        if (pluginId == null || !isKnown(perm)) {
            return false;
        }
        return getEffective(pluginId).contains(perm);
    }

    public static boolean check(String pluginId, String perm) {
        return has(pluginId, perm);
    }

    private static boolean inEngineDispatch() {
        try {
            StackTraceElement[] stack = Thread.currentThread().getStackTrace();
            int limit = Math.min(stack.length, 48);
            for (int idx = 0; idx < limit; idx++) {
                String name = stack[idx].getClassName();
                if (name != null && name.startsWith("com.exteragram.messenger.plugins.")) {
                    return true;
                }
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    private static boolean viaQuantaPermissions() {
        try {
            PyObject frame = Python.getInstance().getModule("sys").callAttr("_getframe", 0);
            for (int depth = 0; depth < 64 && frame != null; depth++) {
                PyObject code = frame.get("f_code");
                PyObject filename = code == null ? null : code.get("co_filename");
                if (filename != null && String.valueOf(filename.toJava(String.class))
                        .replace('\\', '/').endsWith("/quanta/permissions.py")) {
                    return true;
                }
                frame = frame.get("f_back");
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static final ThreadLocal<java.util.ArrayDeque<String>> CURRENT = new ThreadLocal<>();

    public static void pushCurrent(String pluginId) {
        if (!inEngineDispatch()) {
            return;
        }
        java.util.ArrayDeque<String> stack = CURRENT.get();
        if (stack == null) {
            stack = new java.util.ArrayDeque<>();
            CURRENT.set(stack);
        }
        stack.push(pluginId == null ? "" : pluginId);
    }

    public static void popCurrent() {
        if (!inEngineDispatch()) {
            return;
        }
        java.util.ArrayDeque<String> stack = CURRENT.get();
        if (stack != null && !stack.isEmpty()) {
            stack.pop();
        }
    }

    public static String currentPlugin() {
        java.util.ArrayDeque<String> stack = CURRENT.get();
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        String top = stack.peek();
        return top == null || top.isEmpty() ? null : top;
    }
}
