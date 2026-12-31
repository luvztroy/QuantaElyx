package com.quanta.others.plugins;

import com.quanta.core.QuantaLog;

import java.io.File;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;

public class QuantaPluginCache {
    private static final long MTIME_TTL_MS = 60L * 1000;
    private static final Map<String, long[]> mtimeById = new HashMap<>();
    private static int[] cachedCounts = null;
    private static volatile Object cachedController = null;
    private static volatile Method cachedGetPlugins = null;
    private static volatile Method cachedGetId = null;
    private static volatile Method cachedIsEnabled = null;
    private static volatile Method cachedGetAuthor = null;
    private static volatile File cachedPluginsDir = null;

    public static void invalidateCounts() {
        synchronized (QuantaPluginCache.class) {
            cachedCounts = null;
        }
    }

    public static Map<?, ?> getPluginsMap() throws Exception {
        ensureReflection();
        return (Map<?, ?>) cachedGetPlugins.invoke(cachedController);
    }


    public static File pluginSource(String pluginId) {
        try {
            if (pluginId == null || pluginId.length() == 0
                    || pluginId.indexOf('/') >= 0 || pluginId.indexOf('\\') >= 0
                    || !ensureReflection() || cachedPluginsDir == null) {
                return null;
            }
            File legacy = new File(cachedPluginsDir, pluginId + ".py");
            if (legacy.isFile()) {
                return legacy;
            }
            File elyx = new File(cachedPluginsDir, "ElyxPlugins/" + pluginId);
            return elyx.isDirectory() ? elyx : null;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaPluginCache", "pluginSource: caught Throwable", t);
            return null;
        }
    }

    private static long readMtime(String pluginId) {
        File source = pluginSource(pluginId);
        if (source == null) {
            return 0;
        }
        File mainPy = source.isDirectory() ? new File(source, "main.py") : source;
        return mainPy.isFile() ? mainPy.lastModified() : 0;
    }



    private static long getMtime(String pluginId) {
        long now = System.currentTimeMillis();
        long previous = 0;
        synchronized (QuantaPluginCache.class) {
            long[] cached = mtimeById.get(pluginId);
            if (cached != null) {
                if (now - cached[1] < MTIME_TTL_MS) {
                    return cached[0];
                }
                previous = cached[0];
            }
        }
        long mtime = readMtime(pluginId);
        if (mtime > 0) {
            synchronized (QuantaPluginCache.class) {
                mtimeById.put(pluginId, new long[]{mtime, now});
            }
            if (previous > 0 && previous != mtime) {
                com.quanta.core.QuantaLog.i("QuantaPluginCache",
                    "[recent] mtime changed plugin=" + pluginId
                        + " old=" + previous + " new=" + mtime);
            }
        }
        return mtime;
    }

    private static volatile Class<?> cachedPluginClass2 = null;
    private static volatile Method cachedGetId2 = null;

    public static boolean isRecentlyUpdated(Object plugin) {
        try {
            Class<?> pluginClass = plugin.getClass();
            if (cachedPluginClass2 != pluginClass || cachedGetId2 == null) {
                synchronized (QuantaPluginCache.class) {
                    if (cachedPluginClass2 != pluginClass || cachedGetId2 == null) {
                        try {
                            cachedGetId2 = pluginClass.getMethod("getId");
                        } catch (Throwable t) {
                            com.quanta.core.QuantaLog.e("QuantaPluginCache", "isRecentlyUpdated: caught Throwable", t);
                            cachedGetId2 = null;
                        }
                        cachedPluginClass2 = pluginClass;
                    }
                }
            }
            if (cachedGetId2 == null) {
                return false;
            }
            String id = (String) cachedGetId2.invoke(plugin);
            long mtime = getMtime(id);
            if (mtime == 0) {
                return false;
            }
            return (System.currentTimeMillis() - mtime) <= 24L * 60 * 60 * 1000;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaPluginCache", "isRecentlyUpdated: caught Throwable", t);
            return false;
        }
    }

    public static boolean isQuantaPlugin(Object plugin) {
        try {
            Method getAuthor = plugin.getClass().getMethod("getAuthor");
            String author = (String) getAuthor.invoke(plugin);
            return author != null && author.toLowerCase().contains("@luvztroy");
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaPluginCache", "isQuantaPlugin: caught Throwable", t);
            return false;
        }
    }

    private static boolean ensureReflection() {
        if (cachedController != null) {
            return true;
        }
        try {
            Class<?> pcClass = Class.forName("com.exteragram.messenger.plugins.PluginsController");
            Method getInstance = pcClass.getMethod("getInstance");
            Object controller = getInstance.invoke(null);
            cachedGetPlugins = pcClass.getMethod("getPlugins");
            cachedPluginsDir = (File) pcClass.getMethod("getPluginsDir").invoke(controller);
            cachedController = controller;
            return true;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaPluginCache", "ensureReflection: caught Throwable", t);
            return false;
        }
    }

    public static int[] getCounts() {
        synchronized (QuantaPluginCache.class) {
            if (cachedCounts != null) {
                return cachedCounts;
            }
        }
        int[] counts = new int[7];
        try {
            if (!ensureReflection()) {
                return counts;
            }
            for (Object plugin : getPluginsMap().values()) {
                if (plugin == null) {
                    continue;
                }
                if (cachedGetId == null) {
                    Class<?> pluginClass = plugin.getClass();
                    cachedGetId = pluginClass.getMethod("getId");
                    cachedIsEnabled = pluginClass.getMethod("isEnabled");
                    cachedGetAuthor = pluginClass.getMethod("getAuthor");
                }
                String id = (String) cachedGetId.invoke(plugin);
                counts[0]++;
                if ((Boolean) cachedIsEnabled.invoke(plugin)) counts[1]++;
                else counts[2]++;
                if (isRecentlyUpdated(plugin)) counts[3]++;
                String author = (String) cachedGetAuthor.invoke(plugin);
                if (author != null && author.toLowerCase().contains("@luvztroy")) counts[6]++;
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaPluginCache", "getCounts: caught Throwable", t);
        }
        synchronized (QuantaPluginCache.class) {
            cachedCounts = counts;
        }
        return counts;
    }
}
