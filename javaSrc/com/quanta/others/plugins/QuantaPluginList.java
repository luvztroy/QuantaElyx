package com.quanta.others.plugins;

import com.quanta.core.QuantaLog;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

public class QuantaPluginList {
    private static Field searchingField = null;
    private static Field queryField = null;
    private static final List<Object> matchedPlugins = new ArrayList<>();
    private static final java.util.Map<Object, String> originalNames =
        java.util.Collections.synchronizedMap(new java.util.WeakHashMap<Object, String>());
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
    private static final java.util.Set<String> presetMembers = new java.util.HashSet<>();
    private static volatile boolean presetScoped = false;
    private static volatile int currentFilter = 0;

    public static void teardown() {
        int matched = matchedPlugins.size();
        matchedPlugins.clear();
        synchronized (originalNames) { originalNames.clear(); }
        synchronized (customMembers) { customMembers.clear(); }
        synchronized (presetMembers) { presetMembers.clear(); }
        presetScoped = false;
        searchingField = null;
        queryField = null;
        cachedItemClass = null;
        cachedObjectField = null;
        cachedPluginField = null;
        cachedPluginClass = null;
        cachedGetId = null;
        cachedIsEnabled = null;
        cachedGetName = null;
        cachedGetAuthor = null;
        cachedGetDescription = null;
        cachedGetVersion = null;
        com.quanta.core.QuantaLog.i("PluginEngine",
            "[memory] plugin list teardown matched=" + matched);
    }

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

    public static void setPresetMembers(String csv) {
        synchronized (presetMembers) {
            presetMembers.clear();
            presetScoped = csv != null;
            if (csv != null && !csv.isEmpty()) {
                for (String s : csv.split(",")) {
                    if (!s.isEmpty()) presetMembers.add(s);
                }
            }
        }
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
            com.quanta.core.QuantaLog.e("QuantaPluginList", "matchesSearch: caught Throwable", t);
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
                        com.quanta.core.QuantaLog.e("QuantaPluginList", "getPluginFromItem: caught Throwable", t);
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
            com.quanta.core.QuantaLog.e("QuantaPluginList", "getPluginFromItem: caught Throwable", t);
        }
        return null;
    }

    private static Method resolveMethod(Class<?> pluginClass, String name) {
        try {
            return pluginClass.getMethod(name);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaPluginList", "resolveMethod: caught Throwable", t);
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
            com.quanta.core.QuantaLog.e("QuantaPluginList", "getPluginId: caught Throwable", t);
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
            com.quanta.core.QuantaLog.e("QuantaPluginList", "getViewType: caught Throwable", t);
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
            com.quanta.core.QuantaLog.e("QuantaPluginList", "asSpace: caught Throwable", t);
            return null;
        }
    }

    private static int dp(float value) {
        return (int) (value * android.content.res.Resources.getSystem().getDisplayMetrics().density + 0.5f);
    }


    private static void sortPinned(List<Object> pluginItems, int filterId) {
        final java.util.Set<String> pinned = QuantaPills.pinnedIds(filterId);
        java.util.Collections.sort(pluginItems, new java.util.Comparator<Object>() {
            @Override public int compare(Object a, Object b) {
                Object pa = getPluginFromItem(a);
                Object pb = getPluginFromItem(b);
                boolean pinA = pa != null && pinned.contains(getPluginId(pa));
                boolean pinB = pb != null && pinned.contains(getPluginId(pb));
                if (pinA != pinB) return pinA ? -1 : 1;
                String nameA = "";
                String nameB = "";
                try {
                    ensurePluginMethods(pa);
                    nameA = String.valueOf(cachedGetName.invoke(pa));
                    nameB = String.valueOf(cachedGetName.invoke(pb));
                } catch (Throwable ignored) {
                }
                return nameA.compareToIgnoreCase(nameB);
            }
        });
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
            for (Object plugin : QuantaPluginCache.getPluginsMap().values()) {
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
                    com.quanta.core.QuantaLog.e("QuantaPluginList", "onBeforeFillItems: caught Throwable", t);
                    break;
                }
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaPluginList", "onBeforeFillItems: caught Throwable", t);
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
                    com.quanta.core.QuantaLog.e("QuantaPluginList", "onAfterFillItems: caught Throwable", t);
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
                    com.quanta.core.QuantaLog.e("QuantaPluginList", "onAfterFillItems: caught Throwable", t);
                }
            }
            if (searching) {
                if (presetScoped) {
                    java.util.Iterator<Object> it = items.iterator();
                    while (it.hasNext()) {
                        Object plugin = getPluginFromItem(it.next());
                        if (plugin == null) continue;
                        String pid = getPluginId(plugin);
                        synchronized (presetMembers) {
                            if (pid == null || !presetMembers.contains(pid)) {
                                it.remove();
                            }
                        }
                    }
                }
                return;
            }
            if (currentFilter != 0 || presetScoped) {
                int spaceType = 28;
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
                    if (presetScoped) {
                        String pid = getPluginId(plugin);
                        synchronized (presetMembers) {
                            if (pid == null || !presetMembers.contains(pid)) {
                                continue;
                            }
                        }
                    }
                    if (currentFilter == 0) {
                        keep = true;
                    } else if (currentFilter == 1) {
                        try {
                            ensurePluginMethods(plugin);
                            keep = cachedIsEnabled != null && (Boolean) cachedIsEnabled.invoke(plugin);
                        } catch (Throwable t) {
                            com.quanta.core.QuantaLog.e("QuantaPluginList", "onAfterFillItems: caught Throwable", t);
                        }
                    } else if (currentFilter == 2) {
                        try {
                            ensurePluginMethods(plugin);
                            keep = cachedIsEnabled != null && !((Boolean) cachedIsEnabled.invoke(plugin));
                        } catch (Throwable t) {
                            com.quanta.core.QuantaLog.e("QuantaPluginList", "onAfterFillItems: caught Throwable", t);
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
                            com.quanta.core.QuantaLog.e("QuantaPluginList", "onAfterFillItems: caught Throwable", t);
                        }
                    }
                    if (keep) {
                        filteredItems.add(item);
                    }
                }
                sortPinned(filteredItems, currentFilter);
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
            } else {
                List<Integer> indexes = new ArrayList<>();
                List<Object> pluginItems = new ArrayList<>();
                for (int i = 0; i < items.size(); i++) {
                    if (getPluginFromItem(items.get(i)) != null) {
                        indexes.add(i);
                        pluginItems.add(items.get(i));
                    }
                }
                sortPinned(pluginItems, 0);
                for (int i = 0; i < indexes.size(); i++) {
                    items.set(indexes.get(i), pluginItems.get(i));
                }
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaPluginList", "onAfterFillItems: caught Throwable", t);
        }
    }

}
