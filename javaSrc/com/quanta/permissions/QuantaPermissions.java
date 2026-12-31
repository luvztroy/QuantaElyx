package com.quanta.permissions;

import com.quanta.core.QuantaLog;
import com.quanta.permissions.gates.QuantaGates;

import android.content.Context;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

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

    private static Context appContext;

    private QuantaPermissions() {
    }

    public static void init(Context context) {
        if (context != null) {
            appContext = context.getApplicationContext();
            QuantaPermissionsV2.initContext(appContext);
        }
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
        QuantaPermissionsV2.Record record =
            QuantaPermissionsV2.record(pluginId);
        return record == null ? null : QuantaPermissionsV2.maskCsv(
            record.mask & ~QuantaPermissionsV2.BIT_UI);
    }

    public static synchronized void setGranted(String pluginId, String csv) {
        if (!mutationCallerOk() || pluginId == null) {
            return;
        }
        QuantaPermissionsV2.Record record =
            QuantaPermissionsV2.record(pluginId);
        int mask = QuantaPermissionsV2.BIT_UI
            | QuantaPermissionsV2.csvMask(csv);
        int denied = record == null ? 0 : record.deniedMask & ~mask;
        int level = record == null ? ISOLATED : record.level;
        QuantaPermissionsV2.update(pluginId, mask, denied, level, null);
    }

    public static synchronized void clear(String pluginId) {
        if (!mutationCallerOk() || pluginId == null) {
            return;
        }
        QuantaPermissionsV2.removeAsync(pluginId);
    }

    public static synchronized String clearAllData() {
        if (!mutationCallerOk() || appContext == null) {
            com.quanta.core.QuantaLog.e("PermV2",
                "[permv2] remove-data old prefs denied");
            return "oldPrefs=false secret=false";
        }
        boolean oldOk = appContext.getSharedPreferences(
            "quanta_plugin_perms", Context.MODE_PRIVATE)
            .edit().clear().commit();
        boolean secretOk = appContext.getSharedPreferences(
            "quanta_perm_secret", Context.MODE_PRIVATE)
            .edit().clear().commit();
        String result = "oldPrefs=" + oldOk + " secret=" + secretOk;
        com.quanta.core.QuantaLog.i("PermV2",
            "[permv2] remove-data old " + result);
        return result;
    }

    public static String getFingerprint(String pluginId) {
        QuantaPermissionsV2.Record record =
            QuantaPermissionsV2.record(pluginId);
        return record == null || record.fingerprint.isEmpty()
            ? null : record.fingerprint;
    }

    public static synchronized void setFingerprint(String pluginId,
            String fingerprint) {
        if (!mutationCallerOk() || pluginId == null || fingerprint == null) {
            return;
        }
        QuantaPermissionsV2.Record record =
            QuantaPermissionsV2.record(pluginId);
        QuantaPermissionsV2.update(pluginId,
            record == null ? QuantaPermissionsV2.BIT_UI : record.mask,
            record == null ? 0 : record.deniedMask,
            record == null ? ISOLATED : record.level, fingerprint);
    }

    public static boolean isDenied(String pluginId, String perm) {
        QuantaPermissionsV2.Record record =
            QuantaPermissionsV2.record(pluginId);
        return record != null
            && (record.deniedMask & QuantaPermissionsV2.bitFor(perm)) != 0;
    }

    public static void grant(String pluginId, String perm) {
        update(pluginId, perm, true);
    }

    public static void revoke(String pluginId, String perm) {
        update(pluginId, perm, false);
    }

    private static synchronized void update(String pluginId, String perm,
            boolean add) {
        if (!mutationCallerOk() || !isKnown(perm) || UI.equals(perm)) {
            return;
        }
        Set<String> current = new LinkedHashSet<>(getEffectiveRaw(pluginId));
        if (add) {
            current.add(perm);
        } else {
            current.remove(perm);
        }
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

    public static int getLevel(String pluginId) {
        QuantaPermissionsV2.Record record =
            QuantaPermissionsV2.record(pluginId);
        return record == null ? ISOLATED : record.level;
    }

    public static synchronized void setLevel(String pluginId, int level) {
        if (!mutationCallerOk() || pluginId == null) {
            return;
        }
        int clamped = Math.max(ISOLATED, Math.min(TRUSTED, level));
        QuantaPermissionsV2.Record record =
            QuantaPermissionsV2.record(pluginId);
        int old = record == null ? -1 : record.level;
        int mask = record == null ? QuantaPermissionsV2.BIT_UI : record.mask;
        if (clamped == ISOLATED) {
            mask = QuantaPermissionsV2.BIT_UI;
        } else if (clamped == GATED) {
            mask &= ~QuantaPermissionsV2.DANGEROUS;
        }
        QuantaPermissionsV2.update(pluginId, mask,
            record == null ? 0 : record.deniedMask, clamped, null);
        com.quanta.core.QuantaLog.i("QuantaPermissions", "level " + pluginId
            + " " + old + " -> " + clamped);
    }

    public static synchronized boolean applyState(String pluginId, int level,
            int mask, int pendingMask) {
        return applyState(pluginId, level, mask, pendingMask, 0);
    }

    public static synchronized boolean applyState(String pluginId, int level,
            int mask, int pendingMask, int deniedBits) {
        if (!mutationCallerOk() || pluginId == null) {
            return false;
        }
        QuantaPermissionsV2.Record record =
            QuantaPermissionsV2.record(pluginId);
        int clamped = Math.max(ISOLATED, Math.min(TRUSTED, level));
        int nextMask = QuantaPermissionsV2.BIT_UI | mask;
        if (clamped == ISOLATED) {
            nextMask = QuantaPermissionsV2.BIT_UI;
        } else if (clamped == GATED) {
            nextMask &= ~QuantaPermissionsV2.DANGEROUS;
        }
        int denied = ((record == null ? 0 : record.deniedMask) | deniedBits)
            & ~nextMask;
        QuantaPermissionsV2.update(pluginId, nextMask, denied, clamped, null,
            pendingMask);
        com.quanta.core.QuantaLog.i("QuantaPermissions", "state " + pluginId
            + " level=" + clamped + " mask="
            + QuantaPermissionsV2.maskCsv(nextMask) + " pending="
            + QuantaPermissionsV2.maskCsv(pendingMask));
        return true;
    }

    public static boolean check(String pluginId, String perm) {
        if (UI.equals(perm)) {
            return true;
        }
        if (pluginId == null || !isKnown(perm)) {
            return false;
        }
        try {
            return QuantaPermissionsV2.check(pluginId,
                QuantaPermissionsV2.bitFor(perm));
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaPermissions",
                "check failed, isolated", t);
            return false;
        }
    }

    private static boolean mutationCallerOk() {
        String caller = null;
        try {
            StackTraceElement[] stack = Thread.currentThread().getStackTrace();
            for (StackTraceElement frame : stack) {
                String name = frame.getClassName();
                if (name == null || name.equals("java.lang.Thread")
                        || name.equals("dalvik.system.VMStack")
                        || name.equals(QuantaPermissions.class.getName())
                        || name.startsWith("java.lang.reflect.")
                        || name.startsWith("jdk.internal.reflect.")) {
                    continue;
                }
                caller = name;
                break;
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaPermissions",
                "mutation caller stack failed", t);
        }
        if (caller != null && caller.startsWith("com.quanta.")) {
            com.quanta.core.QuantaLog.d("QuantaPermissions",
                "mutation allowed java caller=" + caller);
            return true;
        }
        if (caller != null
                && caller.startsWith("com.exteragram.messenger.plugins.")) {
            com.quanta.core.QuantaLog.e("QuantaPermissions",
                "mutation denied engine dispatch caller=" + caller);
            return false;
        }
        boolean quantaFrame = false;
        String otherPlugin = null;
        try {
            PyObject frame = Python.getInstance().getModule("sys")
                .callAttr("_getframe", 0);
            for (int depth = 0; depth < 96 && frame != null; depth++) {
                PyObject code = frame.get("f_code");
                PyObject filename = code == null ? null : code.get("co_filename");
                if (filename != null) {
                    String path = String.valueOf(filename.toJava(String.class))
                        .replace('\\', '/');
                    if (path.contains("/ElyxPlugins/quanta/")
                            || path.endsWith("/quanta/permissions.py")) {
                        quantaFrame = true;
                    } else if (path.contains("/ElyxPlugins/")) {
                        String rest = path.split("/ElyxPlugins/", 2)[1];
                        otherPlugin = rest.split("/", 2)[0];
                    } else if (path.contains("/plugins/")
                            && path.endsWith(".py")
                            && !path.endsWith("/plugins/quanta.py")) {
                        String rest = path.substring(
                            path.lastIndexOf("/plugins/") + 9);
                        if (!rest.contains("/")) {
                            otherPlugin = rest;
                        }
                    }
                }
                frame = frame.get("f_back");
            }
        } catch (Throwable t) {
            if (!String.valueOf(t).contains("call stack is not deep enough")) {
                com.quanta.core.QuantaLog.e("QuantaPermissions",
                    "mutation caller python check failed", t);
            }
        }
        if (quantaFrame && otherPlugin == null) {
            com.quanta.core.QuantaLog.d("QuantaPermissions",
                "mutation allowed quanta python caller=" + caller);
            return true;
        }
        com.quanta.core.QuantaLog.e("QuantaPermissions",
            "mutation denied caller=" + caller + " quantaFrame=" + quantaFrame
                + " otherPlugin=" + otherPlugin);
        return false;
    }

    private static final ThreadLocal<java.util.ArrayDeque<String>> CURRENT = new ThreadLocal<>();

    private static boolean markGateOk() {
        try {
            StackTraceElement[] stack = Thread.currentThread().getStackTrace();
            boolean callerOk = false;
            boolean engine = false;
            int limit = Math.min(stack.length, 48);
            for (int idx = 0; idx < limit; idx++) {
                String name = stack[idx].getClassName();
                if (name == null || name.equals("java.lang.Thread")
                        || name.equals("dalvik.system.VMStack")
                        || name.equals(QuantaPermissions.class.getName())) {
                    continue;
                }
                if (!callerOk) {
                    if (!name.startsWith("com.quanta.permissions.gates.QuantaGates")) {
                        return false;
                    }
                    callerOk = true;
                }
                if (name.startsWith("com.exteragram.messenger.plugins.")) {
                    engine = true;
                    break;
                }
            }
            return callerOk && engine;
        } catch (Exception ignored) {
            com.quanta.core.QuantaLog.e("QuantaPermissions", "markGateOk: caught Exception", ignored);
        }
        return false;
    }

    private static volatile Object markToken;

    public static void pushCurrent(Object token, String pluginId) {
        if (token == null || (token != markToken && !markGateOk())) {
            return;
        }
        markToken = token;
        java.util.ArrayDeque<String> stack = CURRENT.get();
        if (stack == null) {
            stack = new java.util.ArrayDeque<>();
            CURRENT.set(stack);
        }
        stack.push(pluginId == null ? "" : pluginId);
    }

    public static void popCurrent(Object token) {
        if (token == null || token != markToken) {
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
