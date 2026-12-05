package com.quanta.search;

public class QuantaSettingsSearch {

    static final String LISTENER_CLASS = "org.telegram.ui.ActionBar.ActionBarMenuItem$ActionBarMenuItemSearchListener";
    static final String UITEM_CLASS = "org.telegram.ui.Components.UItem";
    static final int SEARCH_ITEM_ID = 1001;
    static final int MAX_HISTORY = 5;
    static final int HISTORY_HEADER_ID = -1001;
    static final int HISTORY_ROW_ID_BASE = -2000;

    static final java.util.Map<Integer, State> STATES = new java.util.HashMap<>();
    static Class<?> uItemClass;

    static final class State {
        final java.lang.ref.WeakReference<Object> activityRef;
        final java.lang.ref.WeakReference<Object> searchItemRef;
        final String pluginId;
        boolean searching;
        String query;
        final java.util.List<String> history = new java.util.ArrayList<>();
        java.util.function.Consumer<java.util.List<String>> saver;
        String recentLabel;

        State(Object activity, Object searchItem, String pluginId) {
            this.activityRef = new java.lang.ref.WeakReference<>(activity);
            this.searchItemRef = new java.lang.ref.WeakReference<>(searchItem);
            this.pluginId = pluginId;
        }
    }

    static class SearchListener extends org.telegram.ui.ActionBar.ActionBarMenuItem.ActionBarMenuItemSearchListener {
        final int stateKey;

        SearchListener(int stateKey) {
            this.stateKey = stateKey;
        }

        @Override
        public void onSearchExpand() {
            QuantaSettingsSearch.onSearchExpand(stateKey);
        }

        @Override
        public void onSearchCollapse() {
            QuantaSettingsSearch.onSearchCollapse(stateKey);
        }

        @Override
        public void onTextChanged(android.widget.EditText field) {
            String text = "";
            try {
                if (field != null && field.getText() != null) {
                    text = field.getText().toString();
                }
            } catch (Throwable t) {
                log("onTextChanged read failed: " + t);
            }
            QuantaSettingsSearch.onSearchTextChanged(stateKey, text);
        }
    }

    public static Object attach(Object activity, String pluginId, java.util.List<String> history,
                                String recentLabel, String searchHint, int searchIcon,
                                java.util.function.Consumer<java.util.List<String>> saver) {
        try {
            int key = System.identityHashCode(activity);
            synchronized (STATES) {
                State old = STATES.get(key);
                if (old != null && old.activityRef.get() == activity) {
                    Object existing = old.searchItemRef.get();
                    if (existing != null) {
                        return existing;
                    }
                    STATES.remove(key);
                }
            }
            Object actionBar = prop(activity, "actionBar");
            if (actionBar == null) {
                log("attach: actionBar not found");
                return null;
            }
            Object menu = prop(actionBar, "menu");
            if (menu == null) {
                log("attach: actionBar menu not found");
                return null;
            }
            Object item = call(menu, "addItem", new Class<?>[]{int.class, int.class}, SEARCH_ITEM_ID, searchIcon);
            if (item == null) {
                log("attach: addItem returned null");
                return null;
            }
            setProp(item, "isSearchField", true);
            if (searchHint != null) {
                try {
                    call(item, "setSearchFieldHint", new Class<?>[]{CharSequence.class}, searchHint);
                } catch (Throwable t) {
                    log("attach: setSearchFieldHint failed: " + t);
                }
            }
            State st = new State(activity, item, pluginId);
            if (history != null) {
                for (String h : history) {
                    if (h != null && !h.isEmpty()) {
                        st.history.add(h);
                    }
                }
            }
            st.recentLabel = recentLabel != null ? recentLabel : com.quanta.core.QuantaStrings.get("recent_searches", "Recent searches");
            st.saver = saver;
            synchronized (STATES) {
                STATES.put(key, st);
            }
            Class<?> listenerType = Class.forName(LISTENER_CLASS);
            Object listener = new SearchListener(key);
            call(item, "setActionBarMenuItemSearchListener", new Class<?>[]{listenerType}, listener);
            log("attached search for plugin " + pluginId);
            return item;
        } catch (Throwable t) {
            log("attach failed: " + t);
            return null;
        }
    }

    public static void filterItems(java.util.List items, java.util.List allItems, Object activity) {
        try {
            State st = stateFor(activity);
            if (st == null || !st.searching) {
                return;
            }
            if (items == null) {
                return;
            }
            String q = st.query == null ? "" : st.query.trim().toLowerCase(java.util.Locale.ROOT);
            if (q.isEmpty()) {
                if (st.history.isEmpty()) {
                    stripChrome(items);
                } else {
                    showHistory(items, st);
                }
                return;
            }
            if (hasSubFragmentCallback(activity)) {
                for (int i = items.size() - 1; i >= 0; i--) {
                    Object it = items.get(i);
                    if (it == null || !matchesQuery(it, q)) {
                        items.remove(i);
                    }
                }
                return;
            }
            java.util.List src = allItems != null ? allItems : items;
            java.util.List keep = new java.util.ArrayList(src.size());
            for (Object it : src) {
                if (it != null && matchesQuery(it, q)) {
                    keep.add(it);
                }
            }
            items.clear();
            for (Object it : keep) {
                items.add(it);
            }
        } catch (Throwable t) {
            log("filterItems failed: " + t);
        }
    }

    public static boolean isSearching(Object activity) {
        State st = stateFor(activity);
        return st != null && st.searching;
    }

    public static boolean isHistoryRow(Object item) {
        Object v = prop(item, "id");
        int id = v instanceof Number ? ((Number) v).intValue() : 0;
        return id <= HISTORY_ROW_ID_BASE && id > HISTORY_ROW_ID_BASE - 1000;
    }

    public static String historyQuery(Object item) {
        Object v = prop(item, "object2");
        return v == null ? null : v.toString();
    }

    public static void setSearchFieldText(Object activity, String text) {
        try {
            State st = stateFor(activity);
            if (st == null) {
                return;
            }
            Object item = st.searchItemRef.get();
            if (item == null) {
                return;
            }
            Object field = call(item, "getSearchField", new Class<?>[0]);
            if (field == null) {
                return;
            }
            String t = text == null ? "" : text;
            call(field, "setText", new Class<?>[]{CharSequence.class}, t);
            call(field, "setSelection", new Class<?>[]{int.class}, t.length());
        } catch (Throwable t) {
            log("setSearchFieldText failed: " + t);
        }
    }

    public static void clearAll() {
        synchronized (STATES) {
            STATES.clear();
        }
    }

    static void onSearchExpand(int stateKey) {
        State st = stateFor(stateKey);
        if (st == null) {
            return;
        }
        st.searching = true;
        log("search expanded");
        if (!st.history.isEmpty()) {
            refresh(st);
        }
    }

    static void onSearchTextChanged(int stateKey, String text) {
        State st = stateFor(stateKey);
        if (st == null || !st.searching) {
            return;
        }
        String now = text == null ? "" : text;
        String prev = st.query == null ? "" : st.query;
        if (!now.equals(prev)) {
            if (prev.length() >= 2 && now.isEmpty()) {
                saveHistory(st, prev);
            }
            st.query = now;
            refresh(st);
        }
    }

    static void onSearchCollapse(int stateKey) {
        State st = stateFor(stateKey);
        if (st == null) {
            return;
        }
        if (st.query != null && st.query.length() >= 2) {
            saveHistory(st, st.query);
        }
        st.searching = false;
        st.query = null;
        log("search collapsed");
        refresh(st);
    }

    static void saveHistory(State st, String query) {
        String s = query == null ? "" : query.trim();
        if (s.length() < 2) {
            return;
        }
        st.history.remove(s);
        st.history.add(0, s);
        while (st.history.size() > MAX_HISTORY) {
            st.history.remove(st.history.size() - 1);
        }
        java.util.function.Consumer<java.util.List<String>> saver = st.saver;
        if (saver != null) {
            try {
                saver.accept(new java.util.ArrayList<>(st.history));
            } catch (Throwable t) {
                log("history save failed: " + t);
            }
        }
    }

    static void refresh(State st) {
        try {
            Object activity = st.activityRef.get();
            if (activity == null) {
                return;
            }
            Object listView = prop(activity, "listView");
            if (listView == null) {
                return;
            }
            Object adapter = call(listView, "getAdapter", new Class<?>[0]);
            if (adapter == null) {
                return;
            }
            call(adapter, "update", new Class<?>[]{boolean.class}, true);
        } catch (Throwable t) {
            log("refresh failed: " + t);
        }
    }

    static State stateFor(Object activity) {
        if (activity == null) {
            return null;
        }
        return stateFor(System.identityHashCode(activity));
    }

    static State stateFor(int key) {
        synchronized (STATES) {
            State st = STATES.get(key);
            if (st != null && st.activityRef.get() == null) {
                STATES.remove(key);
                return null;
            }
            return st;
        }
    }

    static void showHistory(java.util.List items, State st) {
        items.clear();
        Object header = call(uItemClass(), "asHeader", new Class<?>[]{CharSequence.class}, st.recentLabel);
        setProp(header, "id", HISTORY_HEADER_ID);
        items.add(header);
        int n = 0;
        for (String h : st.history) {
            Object row = call(uItemClass(), "asButton", new Class<?>[]{int.class, CharSequence.class}, 0, h);
            setProp(row, "id", HISTORY_ROW_ID_BASE - n);
            setProp(row, "object2", h);
            items.add(row);
            n++;
        }
    }

    static void stripChrome(java.util.List items) {
        for (int i = items.size() - 1; i >= 0; i--) {
            if (isQuantaChrome(items.get(i))) {
                items.remove(i);
            }
        }
    }

    static boolean matchesQuery(Object item, String q) {
        Object vt = prop(item, "viewType");
        int viewType = vt instanceof Number ? ((Number) vt).intValue() : -999;
        if (viewType == 0 || viewType == 7 || viewType == 8) {
            return false;
        }
        if (isQuantaChrome(item)) {
            return false;
        }
        for (String field : new String[]{"text", "subtext", "animatedText", "textValue", "object2"}) {
            if (fieldContains(item, field, q)) {
                return true;
            }
        }
        Object si = prop(item, "settingItem");
        if (si != null) {
            for (String field : new String[]{"text", "subtext", "hint", "key"}) {
                if (fieldContains(si, field, q)) {
                    return true;
                }
            }
        }
        return false;
    }

    static boolean isQuantaChrome(Object item) {
        Object si = prop(item, "settingItem");
        if (si == null) {
            return false;
        }
        if (!si.getClass().getSimpleName().equals("HeaderSetting")) {
            return false;
        }
        Object t = prop(si, "text");
        String s = t == null ? null : t.toString();
        return "quanta_header".equals(s) || "quanta_footer".equals(s);
    }

    static boolean hasSubFragmentCallback(Object activity) {
        return prop(activity, "createSubFragmentCallback") != null;
    }

    static boolean fieldContains(Object o, String field, String q) {
        Object v = prop(o, field);
        return v != null && v.toString().toLowerCase(java.util.Locale.ROOT).contains(q);
    }

    static Class<?> uItemClass() {
        synchronized (QuantaSettingsSearch.class) {
            if (uItemClass == null) {
                try {
                    uItemClass = Class.forName(UITEM_CLASS);
                } catch (ClassNotFoundException e) {
                    throw new RuntimeException(e);
                }
            }
            return uItemClass;
        }
    }

    static Object prop(Object o, String name) {
        if (o == null) {
            return null;
        }
        Class<?> c = o instanceof Class ? (Class<?>) o : o.getClass();
        Object recv = o instanceof Class ? null : o;
        for (Class<?> k = c; k != null; k = k.getSuperclass()) {
            try {
                java.lang.reflect.Field f = k.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(recv);
            } catch (NoSuchFieldException e) {
            } catch (Throwable t) {
                return null;
            }
        }
        String cap = Character.toUpperCase(name.charAt(0)) + name.substring(1);
        for (String gn : new String[]{"get" + cap, "is" + cap}) {
            try {
                return call(o, gn, new Class<?>[0]);
            } catch (Throwable t) {
            }
        }
        return null;
    }

    static void setProp(Object o, String name, Object value) {
        Class<?> c = o.getClass();
        for (Class<?> k = c; k != null; k = k.getSuperclass()) {
            try {
                java.lang.reflect.Field f = k.getDeclaredField(name);
                f.setAccessible(true);
                f.set(o, value);
                return;
            } catch (NoSuchFieldException e) {
            } catch (Throwable t) {
                throw new RuntimeException(t);
            }
        }
        throw new RuntimeException(new NoSuchFieldException(name));
    }

    static Object call(Object target, String name, Class<?>[] types, Object... args) {
        Class<?> c = target instanceof Class ? (Class<?>) target : target.getClass();
        Object recv = target instanceof Class ? null : target;
        for (Class<?> k = c; k != null; k = k.getSuperclass()) {
            for (java.lang.reflect.Method m : k.getDeclaredMethods()) {
                if (!m.getName().equals(name)) {
                    continue;
                }
                Class<?>[] ps = m.getParameterTypes();
                if (ps.length != types.length) {
                    continue;
                }
                boolean ok = true;
                for (int i = 0; i < ps.length; i++) {
                    if (!ps[i].isAssignableFrom(types[i])) {
                        ok = false;
                        break;
                    }
                }
                if (!ok) {
                    continue;
                }
                try {
                    m.setAccessible(true);
                    return m.invoke(recv, args);
                } catch (java.lang.reflect.InvocationTargetException e) {
                    Throwable cause = e.getCause();
                    throw new RuntimeException(cause != null ? cause : e);
                } catch (Throwable t) {
                    throw new RuntimeException(t);
                }
            }
        }
        throw new RuntimeException(new NoSuchMethodException(name));
    }

    static void log(String msg) {
        try {
            android.util.Log.i("QuantaSearch", msg);
        } catch (Throwable t) {
        }
    }
}
