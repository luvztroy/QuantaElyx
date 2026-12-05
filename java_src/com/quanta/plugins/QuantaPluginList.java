package com.quanta.plugins;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

public class QuantaPluginList {
    private static Field searchingField = null;
    private static Field queryField = null;
    private static int viewTypeSpace = -1;
    private static final List<Object> matchedPlugins = new ArrayList<>();
    private static final java.util.Map<Object, String> originalNames = new java.util.HashMap<>();
    private static volatile Class<?> cachedItemClass = null;
    private static volatile Field cachedObjectField = null;
    private static volatile Field cachedPluginField = null;
    private static volatile Class<?> cachedPluginClass = null;
    private static volatile Method cachedGetId = null;
    private static volatile Method cachedIsEnabled = null;
    private static volatile Method cachedGetName = null;
    private static volatile Method cachedGetAuthor = null;
    private static volatile Method cachedGetDescription = null;
    private static volatile Method cachedGetVersion = null;
    private static final java.util.Set<String> customMembers = new java.util.HashSet<>();
    private static volatile int currentFilter = 0;

    public static void setCustomMembers(String csv) {
        synchronized (customMembers) {
            customMembers.clear();
            if (csv != null && !csv.isEmpty()) {
                for (String s : csv.split(",")) {
                    if (!s.isEmpty()) {
                        customMembers.add(s);
                    }
                }
            }
        }
    }

    public static int getCurrentFilter() {
        return currentFilter;
    }

    public static void setCurrentFilter(int filterId) {
        currentFilter = filterId;
    }

    private static Field findField(Class<?> cls, String name) {
        for (Class<?> c = cls; c != null; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (Throwable t) {
            }
        }
        return null;
    }

    private static int getViewTypeSpace() {
        if (viewTypeSpace != -1) {
            return viewTypeSpace;
        }
        try {
            Class<?> adapterClass = Class.forName("org.telegram.ui.Components.UniversalAdapter");
            Field f = adapterClass.getField("VIEW_TYPE_SPACE");
            viewTypeSpace = f.getInt(null);
        } catch (Throwable t) {
            viewTypeSpace = 28;
        }
        return viewTypeSpace;
    }

    private static boolean matchesSearch(Object plugin, String queryLower) {
        try {
            ensurePluginMethods(plugin);
            if (cachedGetName == null || cachedGetAuthor == null || cachedGetDescription == null || cachedGetId == null || cachedGetVersion == null) {
                return false;
            }
            String searchable = String.valueOf(cachedGetName.invoke(plugin)) + " " +
                String.valueOf(cachedGetAuthor.invoke(plugin)) + " " +
                String.valueOf(cachedGetDescription.invoke(plugin)) + " " +
                String.valueOf(cachedGetId.invoke(plugin)) + " " +
                String.valueOf(cachedGetVersion.invoke(plugin));
            if (queryLower == null || queryLower.isEmpty() || searchable.isEmpty()) {
                return false;
            }
            return searchable.toLowerCase().contains(queryLower.toLowerCase());
        } catch (Throwable t) {
            return false;
        }
    }

    private static Object getPluginFromItem(Object item) {
        try {
            Class<?> itemClass = item.getClass();
            if (cachedItemClass != itemClass) {
                synchronized (QuantaPluginList.class) {
                    if (cachedItemClass != itemClass) {
                        cachedObjectField = findField(itemClass, "object");
                        cachedPluginField = findField(itemClass, "plugin");
                        cachedItemClass = itemClass;
                    }
                }
            }
            if (cachedObjectField != null) {
                Object obj = cachedObjectField.get(item);
                if (obj != null) {
                    try {
                        String className = obj.getClass().getName();
                        if (className.contains("com.exteragram.messenger.plugins.Plugin")) {
                            return obj;
                        }
                    } catch (Throwable t) {
                    }
                }
            }
            if (cachedPluginField != null) {
                Object p = cachedPluginField.get(item);
                if (p != null) {
                    return p;
                }
            }
        } catch (Throwable t) {
        }
        return null;
    }

    private static Method resolveMethod(Class<?> pluginClass, String name) {
        try {
            return pluginClass.getMethod(name);
        } catch (Throwable t) {
            return null;
        }
    }

    private static void ensurePluginMethods(Object plugin) {
        Class<?> pluginClass = plugin.getClass();
        if (cachedPluginClass == pluginClass && cachedGetId != null) {
            return;
        }
        synchronized (QuantaPluginList.class) {
            if (cachedPluginClass == pluginClass && cachedGetId != null) {
                return;
            }
            cachedGetId = resolveMethod(pluginClass, "getId");
            cachedIsEnabled = resolveMethod(pluginClass, "isEnabled");
            cachedGetName = resolveMethod(pluginClass, "getName");
            cachedGetAuthor = resolveMethod(pluginClass, "getAuthor");
            cachedGetDescription = resolveMethod(pluginClass, "getDescription");
            cachedGetVersion = resolveMethod(pluginClass, "getVersion");
            cachedPluginClass = pluginClass;
        }
    }

    private static String getPluginId(Object plugin) {
        try {
            ensurePluginMethods(plugin);
            if (cachedGetId == null) {
                return null;
            }
            return String.valueOf(cachedGetId.invoke(plugin));
        } catch (Throwable t) {
            return null;
        }
    }

    private static int getViewType(Object item) {
        try {
            Field f = findField(item.getClass(), "viewType");
            if (f != null) {
                return f.getInt(item);
            }
        } catch (Throwable t) {
        }
        return -999;
    }

    private static Object asSpace(int heightPx, boolean transparent) {
        try {
            Class<?> uItemClass = Class.forName("org.telegram.ui.Components.UItem");
            Method asSpace = uItemClass.getMethod("asSpace", int.class);
            Object item = asSpace.invoke(null, heightPx);
            if (transparent) {
                Field tField = findField(item.getClass(), "transparent");
                if (tField != null) {
                    tField.setBoolean(item, true);
                }
            }
            return item;
        } catch (Throwable t) {
            return null;
        }
    }

    private static int dp(float value) {
        return (int) (value * android.content.res.Resources.getSystem().getDisplayMetrics().density + 0.5f);
    }

    public static void onBeforeFillItems(Object activity) {
        try {
            matchedPlugins.clear();
            if (searchingField == null) {
                searchingField = findField(activity.getClass(), "searching");
            }
            if (queryField == null) {
                queryField = findField(activity.getClass(), "query");
            }
            boolean searching = false;
            String query = null;
            if (searchingField != null) {
                searching = searchingField.getBoolean(activity);
            }
            if (queryField != null) {
                Object q = queryField.get(activity);
                if (q != null) {
                    query = q.toString();
                }
            }
            if (!searching || query == null || query.isEmpty()) {
                return;
            }
            String queryLower = query.toLowerCase();
            Class<?> pcClass = Class.forName("com.exteragram.messenger.plugins.PluginsController");
            Method getInstance = pcClass.getMethod("getInstance");
            Object controller = getInstance.invoke(null);
            Method getPlugins = pcClass.getMethod("getPlugins");
            Object pluginsMap = getPlugins.invoke(controller);
            Method keySet = pluginsMap.getClass().getMethod("keySet");
            Object keySetObj = keySet.invoke(pluginsMap);
            Method toArray = keySetObj.getClass().getMethod("toArray");
            Object[] keys = (Object[]) toArray.invoke(keySetObj);
            Method get = pluginsMap.getClass().getMethod("get", Object.class);
            for (Object key : keys) {
                Object plugin = get.invoke(pluginsMap, key);
                if (plugin != null && matchesSearch(plugin, queryLower)) {
                    matchedPlugins.add(plugin);
                }
            }
            for (Object plugin : matchedPlugins) {
                try {
                    Field nameField = plugin.getClass().getDeclaredField("name");
                    nameField.setAccessible(true);
                    String originalName = String.valueOf(nameField.get(plugin));
                    originalNames.put(plugin, originalName);
                    nameField.set(plugin, originalName + " " + queryLower);
                } catch (Throwable t) {
                    break;
                }
            }
        } catch (Throwable t) {
        }
    }

    public static void onAfterFillItems(Object itemsObj, Object activity, int currentFilter) {
        try {
            List<Object> items = (List<Object>) itemsObj;
            for (Object plugin : matchedPlugins) {
                try {
                    String originalName = originalNames.get(plugin);
                    if (originalName != null) {
                        Field nameField = plugin.getClass().getDeclaredField("name");
                        nameField.setAccessible(true);
                        nameField.set(plugin, originalName);
                    }
                } catch (Throwable t) {
                }
            }
            matchedPlugins.clear();
            originalNames.clear();
            if (searchingField == null) {
                searchingField = findField(activity.getClass(), "searching");
            }
            boolean searching = false;
            if (searchingField != null) {
                try {
                    searching = searchingField.getBoolean(activity);
                } catch (Throwable t) {
                }
            }
            if (searching) {
                return;
            }
            if (currentFilter != 0) {
                int spaceType = getViewTypeSpace();
                List<Object> pluginItems = new ArrayList<>();
                List<Object> structuralItems = new ArrayList<>();
                for (Object item : new ArrayList<>(items)) {
                    Object plugin = getPluginFromItem(item);
                    if (plugin != null) {
                        pluginItems.add(item);
                    } else if (getViewType(item) != spaceType) {
                        structuralItems.add(item);
                    }
                }
                List<Object> filteredItems = new ArrayList<>();
                for (Object item : pluginItems) {
                    Object plugin = getPluginFromItem(item);
                    if (plugin == null) {
                        continue;
                    }
                    boolean keep = false;
                    if (currentFilter == 1) {
                        try {
                            ensurePluginMethods(plugin);
                            keep = cachedIsEnabled != null && (Boolean) cachedIsEnabled.invoke(plugin);
                        } catch (Throwable t) {
                        }
                    } else if (currentFilter == 2) {
                        try {
                            ensurePluginMethods(plugin);
                            keep = cachedIsEnabled != null && !((Boolean) cachedIsEnabled.invoke(plugin));
                        } catch (Throwable t) {
                        }
                    } else if (currentFilter == 3) {
                        keep = QuantaPluginCache.isRecentlyUpdated(plugin);
                    } else if (currentFilter == 6) {
                        keep = QuantaPluginCache.isQuantaPlugin(plugin);
                    } else if (currentFilter >= 1000) {
                        try {
                            String pid = getPluginId(plugin);
                            synchronized (customMembers) {
                                keep = pid != null && customMembers.contains(pid);
                            }
                        } catch (Throwable t) {
                        }
                    }
                    if (keep) {
                        filteredItems.add(item);
                    }
                }
                items.clear();
                items.addAll(structuralItems);
                Object space = asSpace(dp(8), true);
                if (space != null) {
                    items.add(space);
                }
                for (Object item : filteredItems) {
                    items.add(item);
                    Object sep = asSpace(dp(8), true);
                    if (sep != null) {
                        items.add(sep);
                    }
                }
            }
        } catch (Throwable t) {
        }
    }

}
