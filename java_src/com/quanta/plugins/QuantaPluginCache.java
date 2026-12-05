package com.quanta.plugins;

import java.io.File;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;

public class QuantaPluginCache {
    private static final Map<String, Long> mtimeById = new HashMap<>();
    private static int[] cachedCounts = null;
    private static volatile Object cachedController = null;
    private static volatile Method cachedGetPlugins = null;
    private static volatile Method cachedGetId = null;
    private static volatile Method cachedIsEnabled = null;
    private static volatile Method cachedGetAuthor = null;

    public static void invalidate() {
        synchronized (QuantaPluginCache.class) {
            mtimeById.clear();
            cachedCounts = null;
        }
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    warmUp();
                } catch (Throwable th) {
                }
            }
        }, "QuantaPluginCache-warmup");
        t.start();
    }

    public static void invalidateCounts() {
        synchronized (QuantaPluginCache.class) {
            cachedCounts = null;
        }
    }

    public static void warmUp() {
        try {
            if (!ensureReflection()) {
                return;
            }
            Object controller = cachedController;
            Object pluginsMap = cachedGetPlugins.invoke(controller);
            Method keySet = pluginsMap.getClass().getMethod("keySet");
            Object keySetObj = keySet.invoke(pluginsMap);
            Method toArray = keySetObj.getClass().getMethod("toArray");
            Object[] keys = (Object[]) toArray.invoke(keySetObj);
            Method get = pluginsMap.getClass().getMethod("get", Object.class);
            Method getIdM = null;
            for (Object key : keys) {
                Object plugin = get.invoke(pluginsMap, key);
                if (plugin == null) {
                    continue;
                }
                if (getIdM == null) {
                    getIdM = plugin.getClass().getMethod("getId");
                }
                String id = (String) getIdM.invoke(plugin);
                boolean needMtime;
                synchronized (QuantaPluginCache.class) {
                    needMtime = !mtimeById.containsKey(id);
                }
                long mtime = needMtime ? readMtime(id) : 0;
                synchronized (QuantaPluginCache.class) {
                    if (needMtime) {
                        mtimeById.put(id, mtime);
                    }
                }
            }
        } catch (Throwable t) {
        }
    }

    private static volatile Method cachedGetPluginPath = null;



    private static long readMtime(String pluginId) {
        long mtime = 0;
        try {
            if (!ensureReflection()) {
                return mtime;
            }
            if (cachedGetPluginPath == null) {
                cachedGetPluginPath = cachedController.getClass().getMethod("getPluginPath", String.class);
            }
            String path = (String) cachedGetPluginPath.invoke(cachedController, pluginId);
            if (path != null) {
                File mainPy = new File(path, "main.py");
                if (!mainPy.exists()) {
                    mainPy = new File(path);
                }
                if (mainPy.exists()) {
                    mtime = mainPy.lastModified();
                }
            }
        } catch (Throwable t) {
        }
        return mtime;
    }



    private static long getMtime(String pluginId) {
        synchronized (QuantaPluginCache.class) {
            Long cached = mtimeById.get(pluginId);
            if (cached != null) {
                return cached;
            }
            return 0;
        }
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
                mtime = readMtime(id);
            }
            if (mtime == 0) {
                return false;
            }
            return (System.currentTimeMillis() - mtime) <= 24L * 60 * 60 * 1000;
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean isQuantaPlugin(Object plugin) {
        try {
            Method getAuthor = plugin.getClass().getMethod("getAuthor");
            String author = (String) getAuthor.invoke(plugin);
            return author != null && author.toLowerCase().contains("@luvztroy");
        } catch (Throwable t) {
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
            cachedController = controller;
            return true;
        } catch (Throwable t) {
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
            Object controller = cachedController;
            Object pluginsMap = cachedGetPlugins.invoke(controller);
            Method keySet = pluginsMap.getClass().getMethod("keySet");
            Object keySetObj = keySet.invoke(pluginsMap);
            Method toArray = keySetObj.getClass().getMethod("toArray");
            Object[] keys = (Object[]) toArray.invoke(keySetObj);
            Method get = pluginsMap.getClass().getMethod("get", Object.class);
            for (Object key : keys) {
                Object plugin = get.invoke(pluginsMap, key);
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
        }
        synchronized (QuantaPluginCache.class) {
            cachedCounts = counts;
        }
        return counts;
    }
}
