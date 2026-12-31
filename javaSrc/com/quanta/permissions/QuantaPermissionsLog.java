package com.quanta.permissions;

import com.quanta.core.QuantaClient;
import com.quanta.core.QuantaLog;
import com.quanta.core.QuantaServerConfig;


import org.json.JSONArray;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class QuantaPermissionsLog {

    private static final int ACTIVITY_MAX = 5;
    private static final long ACTIVITY_FLUSH_SEC = 60;
    private static final Set<String> loggedFirst =
        Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());
    private static final Set<String> bulletinSeen =
        Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());
    private static final Map<String, List<String[]>> activityCache =
        new ConcurrentHashMap<String, List<String[]>>();
    private static final Map<String, Long> activityFlushAt =
        new ConcurrentHashMap<String, Long>();
    private static final Set<String> hooksBlockedPlugins =
        Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());

    private static volatile boolean masterCached;

    private QuantaPermissionsLog() {
    }

    public static void setMaster(boolean master) {
        masterCached = master;
    }

    private static boolean masterOn() {
        return masterCached;
    }

    private static void logFirst(String pid, String perm, String msg,
            String detail) {
        String key = pid + "\n" + perm;
        if (loggedFirst.add(key)) {
            QuantaClient.i(msg + (detail == null || detail.isEmpty()
                ? "" : " " + detail));
        }
    }

    public static void logUse(String pid, String perm, String detail) {
        if (masterOn()) {
            if (QuantaPermissions.HOOKS.equals(perm)
                    || QuantaPermissions.NATIVE.equals(perm)) {
                recordActivity(pid, perm, "used");
            }
            logFirst(pid, perm,
                "[PermissionGate] " + pid + " used " + perm + " (logged)", detail);
        }
    }

    public static void logBlocked(String pid, String perm, String detail) {
        if (!masterOn()) {
            return;
        }
        recordActivity(pid, perm, "blocked");
        com.quanta.core.QuantaServerConfig.Telemetry.event("permission_block",
            "blocked", "", perm, 0);
        logFirst(pid, perm,
            "[PermissionGate] blocked " + perm + " use by " + pid, detail);
    }

    private static List<String[]> loadActivity(String pid, String kind) {
        List<String[]> out = new ArrayList<String[]>();
        try {
            Object raw = QuantaClient.storeGet("perm_" + kind + "_" + pid);
            if (raw instanceof JSONArray) {
                JSONArray array = (JSONArray) raw;
                for (int idx = 0; idx < array.length()
                        && out.size() < maxEntries(kind); idx++) {
                    JSONArray entry = array.optJSONArray(idx);
                    if (entry != null && entry.length() == 3) {
                        out.add(new String[]{entry.optString(0),
                            String.valueOf(entry.optInt(1)),
                            String.valueOf(entry.optLong(2))});
                    }
                }
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaPermissionsLog",
                "loadActivity failed", t);
        }
        return out;
    }

    private static int maxEntries(String kind) {
        return "event".equals(kind) ? 20 : ACTIVITY_MAX;
    }

    private static List<String[]> activityEntries(String pid, String kind) {
        String key = kind + "\n" + pid;
        List<String[]> entries = activityCache.get(key);
        if (entries == null) {
            entries = loadActivity(pid, kind);
            activityCache.put(key, entries);
        }
        return entries;
    }

    private static void saveActivity(String pid, String kind, List<String[]> entries) {
        try {
            JSONArray array = new JSONArray();
            for (String[] entry : entries) {
                JSONArray row = new JSONArray();
                row.put(entry[0]);
                row.put(Integer.parseInt(entry[1]));
                row.put(Long.parseLong(entry[2]));
                array.put(row);
            }
            QuantaClient.storeSet("perm_" + kind + "_" + pid, array);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaPermissionsLog",
                "saveActivity failed", t);
        }
    }

    private static void recordActivity(String pid, String perm, String kind) {
        try {
            long now = System.currentTimeMillis() / 1000;
            List<String[]> entries = activityEntries(pid, kind);
            boolean found = false;
            synchronized (entries) {
                for (String[] entry : entries) {
                    if (entry[0].equals(perm)) {
                        entry[1] = String.valueOf(Integer.parseInt(entry[1]) + 1);
                        entry[2] = String.valueOf(now);
                        found = true;
                        break;
                    }
                }
                if (!found) {
                    entries.add(0, new String[]{perm, "1", String.valueOf(now)});
                }
                while (entries.size() > maxEntries(kind)) {
                    entries.remove(entries.size() - 1);
                }
            }
            String flushKey = kind + "\n" + pid;
            Long flushed = activityFlushAt.get(flushKey);
            if (flushed == null || now - flushed >= ACTIVITY_FLUSH_SEC) {
                activityFlushAt.put(flushKey, now);
                saveActivity(pid, kind, entries);
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaPermissionsLog",
                "recordActivity failed", t);
        }
    }

    public static void recordEvent(String pid, String action, String result) {
        try {
            List<String[]> entries = activityEntries(pid, "event");
            synchronized (entries) {
                entries.add(0, new String[]{action + "\n" + result, "1",
                    String.valueOf(System.currentTimeMillis() / 1000)});
                while (entries.size() > maxEntries("event")) {
                    entries.remove(entries.size() - 1);
                }
            }
            saveActivity(pid, "event", entries);
            QuantaClient.i("[permv2] audit write " + pid + " action=" + action
                + " result=" + result + " entries=" + entries.size());
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaPermissionsLog",
                "recordEvent failed", t);
            QuantaClient.e("[permv2] audit write failed " + pid + " action="
                + action + ": " + t);
        }
    }

    public static List<String[]> eventRecords(String pid) {
        return new ArrayList<String[]>(activityEntries(pid, "event"));
    }

    public static List<String[]> blockedRecords(String pid) {
        return new ArrayList<String[]>(activityEntries(pid, "blocked"));
    }

    public static List<String[]> usedRecords(String pid) {
        return new ArrayList<String[]>(activityEntries(pid, "used"));
    }

    public static void clearBlocked(String pid, String perm) {
        try {
            List<String[]> entries = activityEntries(pid, "blocked");
            synchronized (entries) {
                for (int idx = entries.size() - 1; idx >= 0; idx--) {
                    if (entries.get(idx)[0].equals(perm)) {
                        entries.remove(idx);
                    }
                }
            }
            saveActivity(pid, "blocked", entries);
            QuantaClient.i("[PermissionGate] cleared blocked record " + pid
                + " " + perm);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaPermissionsLog",
                "clearBlocked failed", t);
        }
    }

    public static void clearPluginState(String pid) {
        hooksBlockedPlugins.remove(pid);
        for (String key : new ArrayList<String>(loggedFirst)) {
            if (key.startsWith(pid + "\n")) {
                loggedFirst.remove(key);
            }
        }
        for (String key : new ArrayList<String>(bulletinSeen)) {
            if (key.startsWith(pid + "\n")) {
                bulletinSeen.remove(key);
            }
        }
        activityCache.remove("blocked\n" + pid);
        activityCache.remove("used\n" + pid);
        activityCache.remove("event\n" + pid);
        activityFlushAt.remove("blocked\n" + pid);
        activityFlushAt.remove("used\n" + pid);
        QuantaClient.storeSet("perm_blocked_" + pid, null);
        QuantaClient.storeSet("perm_used_" + pid, null);
        QuantaClient.storeSet("perm_event_" + pid, null);
    }

    public static void clearAllActivity() {
        loggedFirst.clear();
        bulletinSeen.clear();
        activityCache.clear();
        activityFlushAt.clear();
hooksBlockedPlugins.clear();
    }

    private static String permDisplayLabel(String perm) {
        if ("full".equals(perm)) {
            return QuantaClient.string("perm_level_special", "Special access");
        }
        return QuantaClient.string("perm_" + perm.replace(".", "_"), perm);
    }

    private static void noteHooksBlocked(String pid) {
        if (hooksBlockedPlugins.add(pid)) {
            QuantaClient.i("[permissions] hooks blocked pid=" + pid
                + " plugins=" + hooksBlockedPlugins.size()
                + " startup bulletin removed, badge only");
        }
    }

    private static void gateNotifyBlocked(String pid, String perm,
            String detail) {
        if (QuantaPermissions.HOOKS.equals(perm)
                && "install hook".equals(detail)) {
            noteHooksBlocked(pid);
            return;
        }
        String key = pid + "\n" + perm;
        if (!bulletinSeen.add(key)) {
            return;
        }
        String name = pid;
        try {
            Class<?> cls = Class.forName(
                "com.exteragram.messenger.plugins.PluginsController");
            Object controller = cls.getMethod("getInstance").invoke(null);
            Object plugins = null;
            try {
                plugins = controller.getClass().getMethod("getPlugins")
                    .invoke(controller);
            } catch (Throwable ignored) {
                java.lang.reflect.Field field =
                    controller.getClass().getDeclaredField("plugins");
                field.setAccessible(true);
                plugins = field.get(controller);
            }
            Object plugin = plugins instanceof Map
                ? ((Map<?, ?>) plugins).get(pid) : null;
            if (plugin != null) {
                Method getName = plugin.getClass().getMethod("getName");
                Object raw = getName.invoke(plugin);
                if (raw != null && !String.valueOf(raw).isEmpty()) {
                    name = String.valueOf(raw);
                }
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaPermissionsLog",
                "blocked plugin name failed", t);
            QuantaClient.e("[PluginEngine] permission gate plugin name failed: "
                + t);
        }
        QuantaClient.bulletinUi("error", QuantaClient.string("perm_blocked_short",
            "{name}: {perm} blocked").replace("{name}", name)
            .replace("{perm}", permDisplayLabel(perm)));
    }

    public static void gateBlocked(String pid, String perm, String detail) {
        logBlocked(pid, perm, detail);
        if (masterOn()) {
            gateNotifyBlocked(pid, perm, detail);
        }
    }

    public static void gateUsed(String pid, String perm, String detail) {
        logUse(pid, perm, detail);
    }
}
