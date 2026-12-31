package com.quanta.general.recent;

import com.quanta.core.QuantaClient;
import com.quanta.core.QuantaLog;
import com.quanta.core.QuantaStrings;


import android.content.Context;
import android.content.SharedPreferences;

import java.lang.ref.WeakReference;
import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

import org.json.JSONArray;
import org.json.JSONObject;

public class QuantaRecentChats {
    private static final String TAG = "QuantaRecent";
    private static final String PREFS_NAME = "quanta_recent_chats";
    private static final int MAX_RECENT = 50;
    private static final ConcurrentHashMap<Integer, List<Long>> idsCache = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Integer, Map<String, Long>> tsCache = new ConcurrentHashMap<>();
    private static final WeakHashMap<Object, WeakReference<Object>> installedListeners =
        new WeakHashMap<>();
    private static final WeakHashMap<Object, WeakReference<RecentListenerHandler>> installedHandlers =
        new WeakHashMap<>();
    private static volatile boolean showingPopup = false;
    private static volatile boolean chatsPopupExpected = false;
    private static volatile long chatsPopupExpectedAt = 0;

    private static final class RecentListenerHandler
            implements java.lang.reflect.InvocationHandler {
        final WeakReference<Object> activityRef;
        final Object original;
        RecentListenerHandler(Object activity, Object original) {
            this.activityRef = new WeakReference<>(activity);
            this.original = original;
        }
        @Override public Object invoke(Object proxy, Method method, Object[] args)
                throws Throwable {
            Object objectResult = com.quanta.core.QuantaClient.proxyObjectMethod(proxy, method, args);
            if (objectResult != com.quanta.core.QuantaClient.proxyUnhandled) return objectResult;
            if (method.getName().equals("onLongClick")) {
                try {
                    Object act = activityRef.get();
                    if (act == null) return false;
                    Integer acc = (Integer) call(act, "getCurrentAccount",
                        new Class[]{}, new Object[]{});
                    if (acc != null) {
                        Object mc = messagesController(acc);
                        Object filters = mc != null ? call(mc, "getDialogFilters",
                            new Class[]{}, new Object[]{}) : null;
                        int size = 0;
                        if (filters != null) {
                            try {
                                size = (Integer) filters.getClass()
                                    .getMethod("size").invoke(filters);
                            } catch (Exception ignored) {
                                com.quanta.core.QuantaLog.e("QuantaRecentChats",
                                    "installLongPress: caught Exception", ignored);
                            }
                        }
                        if (filters == null || size <= 1) {
                            showPopup(act, args[0], com.quanta.core.QuantaStrings.getString(
                                com.quanta.core.QuantaStrings.CLEAR_RECENT_CHATS,
                                "Clear Recent Chats"));
                            return true;
                        }
                    }
                } catch (Exception ignored) {
                    com.quanta.core.QuantaLog.e("QuantaRecentChats",
                        "installLongPress: caught Exception", ignored);
                }
                chatsPopupExpected = true;
                chatsPopupExpectedAt = System.currentTimeMillis();
                if (original != null) {
                    try {
                        Method m = original.getClass().getMethod("onLongClick", cls("android.view.View"));
                        return m.invoke(original, args[0]);
                    } catch (Exception ignored) {
                        com.quanta.core.QuantaLog.e("QuantaRecentChats",
                            "installLongPress: caught Exception", ignored);
                    }
                }
                return false;
            }
            if (method.getName().equals("onLongClickUseDefaultHapticFeedback")) {
                return false;
            }
            return com.quanta.core.QuantaClient.proxyDefault(method);
        }
    }

    public static void teardown() {
        java.util.List<java.util.Map.Entry<Object, WeakReference<Object>>> copy;
        synchronized (installedListeners) {
            copy = new ArrayList<>(installedListeners.entrySet());
            installedListeners.clear();
        }
        int restored = 0;
        for (java.util.Map.Entry<Object, WeakReference<Object>> entry : copy) {
            Object tab = entry.getKey();
            Object listener = entry.getValue() == null ? null : entry.getValue().get();
            WeakReference<RecentListenerHandler> handlerRef;
            synchronized (installedHandlers) {
                handlerRef = installedHandlers.remove(tab);
            }
            RecentListenerHandler handler = handlerRef == null ? null : handlerRef.get();
            try {
                if (listener != null && longClickListener(tab) == listener) {
                    call(tab, "setOnLongClickListener",
                        new Class[]{cls("android.view.View$OnLongClickListener")},
                        new Object[]{handler == null ? null : handler.original});
                    restored++;
                }
            } catch (Exception ignored) {
                com.quanta.core.QuantaLog.e("QuantaRecentChats",
                    "teardown listener failed", ignored);
            }
        }
        synchronized (installedHandlers) {
            installedHandlers.clear();
        }
        clearCache();
        QuantaLog.i(TAG, "[memory] recent listener teardown restored=" + restored);
    }

    public static void clearCache() {
        idsCache.clear();
        tsCache.clear();
    }

    private static Object longClickListener(Object tab) {
        Object info = getField(tab, "mListenerInfo");
        return info == null ? null : getField(info, "mOnLongClickListener");
    }

    private static Object getField(Object obj, String name) {
        Class<?> c = obj.getClass();
        while (c != null) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(obj);
            } catch (NoSuchFieldException ignored) {
            } catch (Exception e) {
                com.quanta.core.QuantaLog.e("QuantaRecentChats", "getField: caught Exception", e);
                return null;
            }
            c = c.getSuperclass();
        }
        QuantaLog.i(TAG, "[recent] field absent class=" + obj.getClass().getName() + " name=" + name);
        return null;
    }

    private static Object callStatic(Class<?> clazz, String name, Class<?>[] types, Object[] args) {
        try {
            Method m = clazz.getDeclaredMethod(name, types);
            m.setAccessible(true);
            return m.invoke(null, args);
        } catch (Exception e) {
            com.quanta.core.QuantaLog.e("QuantaRecentChats", "callStatic: caught Exception", e);
            return null;
        }
    }

    private static Object call(Object obj, String name, Class<?>[] types, Object[] args) {
        try {
            Method m = obj.getClass().getMethod(name, types);
            m.setAccessible(true);
            return m.invoke(obj, args);
        } catch (Exception e) {
            com.quanta.core.QuantaLog.e("QuantaRecentChats", "call: caught Exception", e);
            return null;
        }
    }

    private static Class<?> cls(String name) {
        try {
            return Class.forName(name);
        } catch (Exception e) {
            com.quanta.core.QuantaLog.e("QuantaRecentChats", "cls: caught Exception", e);
            return null;
        }
    }

    private static int dp(float v) {
        try {
            Class<?> au = cls("org.telegram.messenger.AndroidUtilities");
            Method m = au.getDeclaredMethod("dp", float.class);
            m.setAccessible(true);
            return (Integer) m.invoke(null, v);
        } catch (Exception e) {
            return (int) v;
        }
    }

    private static int themeColor(int key) {
        try {
            Class<?> theme = cls("org.telegram.ui.ActionBar.Theme");
            Method m = theme.getDeclaredMethod("getColor", int.class);
            m.setAccessible(true);
            return (Integer) m.invoke(null, key);
        } catch (Exception e) {
            com.quanta.core.QuantaLog.e("QuantaRecentChats", "themeColor: caught Exception", e);
            return 0;
        }
    }

    private static int themeKey(String name) {
        try {
            Class<?> theme = cls("org.telegram.ui.ActionBar.Theme");
            return theme.getField(name).getInt(null);
        } catch (Exception e) {
            com.quanta.core.QuantaLog.e("QuantaRecentChats", "themeKey: caught Exception", e);
            return 0;
        }
    }

    private static Object messagesController(int account) {
        try {
            Class<?> mc = cls("org.telegram.messenger.MessagesController");
            Method m = mc.getDeclaredMethod("getInstance", int.class);
            m.setAccessible(true);
            return m.invoke(null, account);
        } catch (Exception e) {
            com.quanta.core.QuantaLog.e("QuantaRecentChats", "messagesController: caught Exception", e);
            return null;
        }
    }

    private static long serverTime(int account) {
        try {
            Class<?> cm = cls("org.telegram.tgnet.ConnectionsManager");
            Method gi = cm.getDeclaredMethod("getInstance", int.class);
            gi.setAccessible(true);
            Object inst = gi.invoke(null, account);
            Method gt = cm.getDeclaredMethod("getCurrentTime");
            gt.setAccessible(true);
            return ((Integer) gt.invoke(inst)).longValue();
        } catch (Exception e) {
            com.quanta.core.QuantaLog.e("QuantaRecentChats", "serverTime: caught Exception", e);
            return System.currentTimeMillis() / 1000L;
        }
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    private static JSONObject prefsJson(Context ctx, int account) {
        try {
            String raw = prefs(ctx).getString("account_" + account, null);
            if (raw != null) return new JSONObject(raw);
        } catch (Exception e) {
            QuantaLog.d(TAG, "load prefs failed: " + e);
        }
        return null;
    }

    private static List<Long> getIds(Context ctx, int account) {
        List<Long> ids = idsCache.get(account);
        if (ids != null) {
            return ids;
        }
        ids = new ArrayList<>();
        JSONObject obj = prefsJson(ctx, account);
        if (obj != null) {
            JSONArray arr = obj.optJSONArray("ids");
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    ids.add(arr.optLong(i));
                }
            }
        }
        idsCache.put(account, ids);
        return ids;
    }

    private static Map<String, Long> getTs(Context ctx, int account) {
        Map<String, Long> ts = tsCache.get(account);
        if (ts != null) return ts;
        ts = new ConcurrentHashMap<>();
        JSONObject obj = prefsJson(ctx, account);
        if (obj != null) {
            JSONObject t = obj.optJSONObject("ts");
            if (t != null) {
                java.util.Iterator<String> keys = t.keys();
                while (keys.hasNext()) {
                    String k = keys.next();
                    ts.put(k, t.optLong(k));
                }
            }
        }
        tsCache.put(account, ts);
        return ts;
    }

    private static void persist(Context ctx, int account) {
        try {
            List<Long> ids = idsCache.get(account);
            Map<String, Long> ts = tsCache.get(account);
            if (ids == null) return;
            JSONObject obj = new JSONObject();
            JSONArray arr = new JSONArray();
            for (Long id : ids) arr.put(id.longValue());
            obj.put("ids", arr);
            JSONObject t = new JSONObject();
            if (ts != null) {
                for (Map.Entry<String, Long> e : ts.entrySet()) {
                    t.put(e.getKey(), e.getValue().longValue());
                }
            }
            obj.put("ts", t);
            prefs(ctx).edit().putString("account_" + account, obj.toString()).apply();
        } catch (Exception e) {
            QuantaLog.e(TAG, "persist failed: " + e);
        }
    }

    public static void addDialog(Context ctx, int account, long dialogId) {
        try {
            if (ctx == null) {
                return;
            }
            List<Long> ids = getIds(ctx, account);
            Map<String, Long> ts = getTs(ctx, account);
            synchronized (ids) {
                Long id = dialogId;
                ids.remove(id);
                ids.add(0, id);
                while (ids.size() > MAX_RECENT) {
                    Long rem = ids.remove(ids.size() - 1);
                    ts.remove(String.valueOf(rem));
                }
                ts.put(String.valueOf(dialogId), serverTime(account));
            }
            persist(ctx, account);
        } catch (Exception e) {
            QuantaLog.e(TAG, "addDialog failed: " + e);
        }
    }

    public static void clear(Context ctx, int account) {
        try {
            if (ctx == null) return;
            idsCache.put(account, new ArrayList<Long>());
            tsCache.put(account, new ConcurrentHashMap<String, Long>());
            persist(ctx, account);
        } catch (Exception e) {
            QuantaLog.e(TAG, "clear failed: " + e);
        }
    }

    private static Object getChatsTabView(Object activity) {
        try {
            Object tabs = getField(activity, "tabs");
            if (tabs == null || Array.getLength(tabs) < 1) return null;
            return Array.get(tabs, 0);
        } catch (Exception e) {
            QuantaLog.d(TAG, "getChatsTabView failed: " + e);
            return null;
        }
    }

    public static void installLongPress(final Object activity) {
        try {
            if (activity == null) return;
            final Object chatsTab = getChatsTabView(activity);
            if (chatsTab == null) return;
            Object original = longClickListener(chatsTab);
            final Object origFinal = original;
            synchronized (installedListeners) {
                WeakReference<Object> installed = installedListeners.get(chatsTab);
                if (original != null && installed != null
                        && original == installed.get()) {
                    return;
                }
            }
            ClassLoader cl = activity.getClass().getClassLoader();
            RecentListenerHandler handler =
                new RecentListenerHandler(activity, origFinal);
            Object listener = Proxy.newProxyInstance(cl,
                new Class[]{cls("android.view.View$OnLongClickListener")}, handler);
            call(chatsTab, "setOnLongClickListener",
                new Class[]{cls("android.view.View$OnLongClickListener")}, new Object[]{listener});
            synchronized (installedListeners) {
                installedListeners.put(chatsTab, new WeakReference<>(listener));
            }
            synchronized (installedHandlers) {
                installedHandlers.put(chatsTab, new WeakReference<>(handler));
            }
        } catch (Exception e) {
            QuantaLog.d(TAG, "installLongPress failed: " + e);
        }
    }

    public static boolean injectMenuItem(final Object options, final Object fragment) {
        try {
            if (options == null || fragment == null || showingPopup) return false;
            if (!chatsPopupExpected || System.currentTimeMillis() - chatsPopupExpectedAt > 2000) return false;
            chatsPopupExpected = false;
            Class<?> mta = cls("org.telegram.ui.MainTabsActivity");
            if (mta == null || !mta.isInstance(fragment)) return false;
            Integer account = (Integer) call(fragment, "getCurrentAccount", new Class[]{}, new Object[]{});
            if (account == null) return false;
            Object mc = messagesController(account);
            if (mc == null) return false;
            Object filters = call(mc, "getDialogFilters", new Class[]{}, new Object[]{});
            if (filters == null) return false;
            int fsize = (Integer) filters.getClass().getMethod("size").invoke(filters);
            if (fsize <= 1) return false;
            int itemsCount = 0;
            try {
                Object c = call(options, "getItemsCount", new Class[]{}, new Object[]{});
                if (c instanceof Integer) itemsCount = (Integer) c;
            } catch (Exception ignored) {
                com.quanta.core.QuantaLog.e("QuantaRecentChats", "injectMenuItem: caught Exception", ignored);}
            if (itemsCount < fsize) return false;
            int iconRes = 0;
            try {
                iconRes = cls("org.telegram.messenger.R$drawable").getField("msg_recent_solar").getInt(null);
            } catch (Exception ignored) {
                com.quanta.core.QuantaLog.e("QuantaRecentChats", "injectMenuItem: caught Exception", ignored);}
            final WeakReference<Object> fragRef = new WeakReference<>(fragment);
            ClassLoader cl = options.getClass().getClassLoader();
            Object runnable = Proxy.newProxyInstance(cl,
                new Class[]{cls("java.lang.Runnable")},
                (proxy, method, args) -> {
                    Object objectResult = com.quanta.core.QuantaClient.proxyObjectMethod(proxy, method, args);
                    if (objectResult != com.quanta.core.QuantaClient.proxyUnhandled) return objectResult;
                    if (method.getName().equals("run")) {
                        try {
                            call(options, "dismiss", new Class[]{}, new Object[]{});
                            Object frag = fragRef.get();
                            if (frag != null) {
                                Object anchor = getChatsTabView(frag);
                                if (anchor != null) {
                                    showPopup(frag, anchor, com.quanta.core.QuantaStrings.getString(com.quanta.core.QuantaStrings.CLEAR_RECENT_CHATS, "Clear Recent Chats"));
                                }
                            }
                        } catch (Exception e) {
                            QuantaLog.e(TAG, "menu runnable failed: " + e);
                        }
                    }
                    return com.quanta.core.QuantaClient.proxyDefault(method);
                });
            Method add3 = null;
            for (Method m : options.getClass().getDeclaredMethods()) {
                if (!m.getName().equals("add") || m.getParameterTypes().length != 3) continue;
                Class<?>[] p = m.getParameterTypes();
                if (p[0] == int.class && CharSequence.class.isAssignableFrom(p[1]) && p[2] == Runnable.class) {
                    add3 = m;
                    break;
                }
            }
            if (add3 == null) return false;
            add3.setAccessible(true);
            add3.invoke(options, iconRes, com.quanta.core.QuantaStrings.getString(com.quanta.core.QuantaStrings.RECENT_CHATS, "Recent Chats"), runnable);
            try {
                Object layout = call(options, "getLinearLayout", new Class[]{}, new Object[]{});
                if (layout != null) {
                    int count = (Integer) call(layout, "getChildCount", new Class[]{}, new Object[]{});
                    if (count > 0) {
                        Object last = call(layout, "getChildAt", new Class[]{int.class}, new Object[]{count - 1});
                        call(layout, "removeView", new Class[]{cls("android.view.View")}, new Object[]{last});
                        call(layout, "addView", new Class[]{cls("android.view.View"), int.class}, new Object[]{last, 0});
                    }
                }
            } catch (Exception e) {
                QuantaLog.d(TAG, "menu reorder failed: " + e);
            }
            return true;
        } catch (Exception e) {
            QuantaLog.e(TAG, "injectMenuItem failed: " + e);
            return false;
        }
    }

    public static void showPopup(final Object fragment, final Object anchorView, final String clearLabel) {
        try {
            if (fragment == null || anchorView == null) return;
            Integer account = (Integer) call(fragment, "getCurrentAccount", new Class[]{}, new Object[]{});
            Object ctx = call(fragment, "getParentActivity", new Class[]{}, new Object[]{});
            if (account == null || ctx == null) return;
            List<Long> ids = getIds((Context) ctx, account);
            if (ids.isEmpty()) {
                return;
            }
            Class<?> itemOptionsClass = cls("org.telegram.ui.Components.ItemOptions");
            if (itemOptionsClass == null) return;
            Class<?> baseFragmentClass = cls("org.telegram.ui.ActionBar.BaseFragment");
            Class<?> viewClass = cls("android.view.View");
            final Object options = callStatic(itemOptionsClass, "makeOptions",
                new Class[]{baseFragmentClass, viewClass}, new Object[]{fragment, anchorView});
            if (options == null) return;
            int clearRes = 0;
            try {
                clearRes = cls("org.telegram.messenger.R$drawable").getField("msg_reset_solar").getInt(null);
            } catch (Exception ignored) {
                com.quanta.core.QuantaLog.e("QuantaRecentChats", "showPopup: caught Exception", ignored);}
            final Context ctxFinal = (Context) ctx;
            final int accFinal = account;
            ClassLoader cl = options.getClass().getClassLoader();
            Object clearRunnable = Proxy.newProxyInstance(cl,
                new Class[]{cls("java.lang.Runnable")},
                (proxy, method, args) -> {
                    Object objectResult = com.quanta.core.QuantaClient.proxyObjectMethod(proxy, method, args);
                    if (objectResult != com.quanta.core.QuantaClient.proxyUnhandled) return objectResult;
                    if (method.getName().equals("run")) {
                        showClearConfirm(ctxFinal, accFinal, options, clearLabel);
                    }
                    return com.quanta.core.QuantaClient.proxyDefault(method);
                });
            Method add4 = null;
            for (Method m : itemOptionsClass.getDeclaredMethods()) {
                if (!m.getName().equals("add") || m.getParameterTypes().length != 4) continue;
                Class<?>[] p = m.getParameterTypes();
                if (p[0] == int.class && CharSequence.class.isAssignableFrom(p[1]) && p[2] == boolean.class && p[3] == Runnable.class) {
                    add4 = m;
                    break;
                }
            }
            if (add4 != null) {
                add4.setAccessible(true);
                add4.invoke(options, clearRes, clearLabel, false, clearRunnable);
            }
            call(options, "addGap", new Class[]{}, new Object[]{});
            Object mc = messagesController(account);
            if (mc == null) return;
            Class<?> lhClass = cls("org.telegram.ui.Components.LayoutHelper");
            Method createLinear2 = lhClass.getDeclaredMethod("createLinear", int.class, int.class);
            createLinear2.setAccessible(true);
            Class<?> llpClass = cls("android.widget.LinearLayout$LayoutParams");
            int shown = 0;
            for (Long idObj : new ArrayList<>(ids)) {
                try {
                    long did = idObj;
                    Object chat = null;
                    Object user = null;
                    if (did < 0) {
                        chat = call(mc, "getChat", new Class[]{Long.class}, new Object[]{Long.valueOf(-did)});
                    } else {
                        user = call(mc, "getUser", new Class[]{Long.class}, new Object[]{Long.valueOf(did)});
                    }
                    if (chat == null && user == null) continue;
                    Object cell = buildCell(ctxFinal, account, did, chat, user, fragment, options);
                    if (cell == null) continue;
                    Object lp = createLinear2.invoke(null, 230, 48);
                    call(options, "addView", new Class[]{viewClass, llpClass}, new Object[]{cell, lp});
                    shown++;
                } catch (Exception e) {
                    QuantaLog.d(TAG, "cell skipped: " + e);
                }
            }
            Class<?> mta = cls("org.telegram.ui.MainTabsActivity");
            boolean mainTabs = mta != null && mta.isInstance(fragment);
            if (mainTabs) {
                call(options, "setBlur", new Class[]{boolean.class}, new Object[]{true});
                call(options, "translate", new Class[]{float.class, float.class}, new Object[]{0f, (float) -dp(4)});
            }
            Object bg = scrimBackground(mainTabs, themeColor(themeKey("key_windowBackgroundWhite")));
            call(options, "setScrimViewBackground",
                new Class[]{cls("android.graphics.drawable.Drawable")}, new Object[]{bg});
            showingPopup = true;
            try {
                call(options, "show", new Class[]{}, new Object[]{});
                QuantaLog.d(TAG, "popup shown with " + shown + " chats");
            } finally {
                showingPopup = false;
            }
        } catch (Exception e) {
            QuantaLog.e(TAG, "showPopup failed: " + e);
            showingPopup = false;
        }
    }

    private static Object scrimBackground(boolean mainTabs, int white) throws Exception {
        Class<?> theme = cls("org.telegram.ui.ActionBar.Theme");
        if (mainTabs) {
            Method rrd = theme.getDeclaredMethod("createRoundRectDrawable", int.class, int.class);
            rrd.setAccessible(true);
            Object bg = rrd.invoke(null, dp(28), white);
            try {
                Object paint = call(bg, "getPaint", new Class[]{}, new Object[]{});
                Method sl = paint.getClass().getMethod("setShadowLayer", float.class, float.class, float.class, int.class);
                Method multAlpha = theme.getDeclaredMethod("multAlpha", int.class, float.class);
                multAlpha.setAccessible(true);
                int shadow = (Integer) multAlpha.invoke(null, 0xFF000000, 0.15f);
                sl.invoke(paint, (float) dp(6), 0f, (float) dp(1), shadow);
            } catch (Exception ignored) {
                com.quanta.core.QuantaLog.e("QuantaRecentChats", "scrimBackground: caught Exception", ignored);}
            return bg;
        }
        Method ccd = theme.getDeclaredMethod("createCircleDrawable", int.class, int.class);
        ccd.setAccessible(true);
        return ccd.invoke(null, dp(40), white);
    }

    private static void showClearConfirm(Context ctx, int account, Object options, String clearLabel) {
        try {
            if (options != null) {
                try {
                    options.getClass().getMethod("dismiss").invoke(options);
                } catch (Exception ignored) {
                    com.quanta.core.QuantaLog.e("QuantaRecentChats", "showClearConfirm: caught Exception", ignored);}
            }
            Class<?> builderClass = cls("org.telegram.ui.ActionBar.AlertDialog$Builder");
            if (builderClass == null) builderClass = cls("androidx.appcompat.app.AlertDialog$Builder");
            if (builderClass == null) builderClass = cls("android.app.AlertDialog$Builder");
            if (builderClass == null) return;
            Constructor<?> ctor = builderClass.getConstructor(Context.class);
            Object b = ctor.newInstance(ctx);
            call(b, "setTitle", new Class[]{CharSequence.class}, new Object[]{clearLabel});
            call(b, "setMessage", new Class[]{CharSequence.class},
                new Object[]{QuantaStrings.getString(QuantaStrings.CLEAR_RECENT_CHATS_CONFIRM, "Are you sure you want to clear all recent chats?")});
            Class<?> obclClass = cls("org.telegram.ui.ActionBar.AlertDialog$OnButtonClickListener");
            ClassLoader cl = b.getClass().getClassLoader();
            Object yes = Proxy.newProxyInstance(cl,
                new Class[]{obclClass},
                (proxy, method, args) -> {
                    Object objectResult = com.quanta.core.QuantaClient.proxyObjectMethod(proxy, method, args);
                    if (objectResult != com.quanta.core.QuantaClient.proxyUnhandled) return objectResult;
                    if (method.getName().equals("onClick")) {
                        clear(ctx, account);
                        try {
                            args[0].getClass().getMethod("dismiss").invoke(args[0]);
                        } catch (Exception ignored) {
                            com.quanta.core.QuantaLog.e("QuantaRecentChats", "showClearConfirm: caught Exception", ignored);}
                    }
                    return com.quanta.core.QuantaClient.proxyDefault(method);
                });
            Object no = Proxy.newProxyInstance(cl,
                new Class[]{obclClass},
                (proxy, method, args) -> {
                    Object objectResult = com.quanta.core.QuantaClient.proxyObjectMethod(proxy, method, args);
                    if (objectResult != com.quanta.core.QuantaClient.proxyUnhandled) return objectResult;
                    if (method.getName().equals("onClick")) {
                        try {
                            args[0].getClass().getMethod("dismiss").invoke(args[0]);
                        } catch (Exception ignored) {
                            com.quanta.core.QuantaLog.e("QuantaRecentChats", "showClearConfirm: caught Exception", ignored);}
                    }
                    return com.quanta.core.QuantaClient.proxyDefault(method);
                });
            Method setPos = null, setNeg = null;
            for (Method m : builderClass.getMethods()) {
                if (!m.getName().equals("setPositiveButton") && !m.getName().equals("setNegativeButton")) continue;
                Class<?>[] pt = m.getParameterTypes();
                if (pt.length == 2 && pt[0] == CharSequence.class && obclClass.isAssignableFrom(pt[1])) {
                    if (m.getName().equals("setPositiveButton")) setPos = m;
                    else setNeg = m;
                }
            }
            if (setPos != null) setPos.invoke(b, com.quanta.core.QuantaStrings.getString(com.quanta.core.QuantaStrings.CLEAR, "Clear"), yes);
            if (setNeg != null) setNeg.invoke(b, com.quanta.core.QuantaStrings.getString(com.quanta.core.QuantaStrings.CANCEL, "Cancel"), no);
            Object dialog = call(b, "show", new Class[]{}, new Object[]{});
            if (dialog != null) {
                try {
                    Object btn = call(dialog, "getButton", new Class[]{int.class}, new Object[]{-1});
                    if (btn != null) {
                        call(btn, "setTextColor", new Class[]{int.class}, new Object[]{0xFFF44336});
                    }
                } catch (Exception ignored) {
                    com.quanta.core.QuantaLog.e("QuantaRecentChats", "showClearConfirm: caught Exception", ignored);}
            }
        } catch (Exception e) {
            QuantaLog.e(TAG, "showClearConfirm failed: " + e);
        }
    }

    private static Object buildCell(Context ctx, int account, long did, Object chat, Object user,
                                    Object fragment, Object options) {
        try {
            Class<?> frameLayoutClass = cls("android.widget.FrameLayout");
            Class<?> textViewClass = cls("android.widget.TextView");
            Class<?> lhClass = cls("org.telegram.ui.Components.LayoutHelper");
            Class<?> themeClass = cls("org.telegram.ui.ActionBar.Theme");
            Class<?> gravityClass = cls("android.view.Gravity");
            Class<?> viewClass = cls("android.view.View");
            Class<?> lpClass = cls("android.view.ViewGroup$LayoutParams");
            if (frameLayoutClass == null || lhClass == null || themeClass == null) return null;
            Method createFrameRel = null;
            for (Method m : lhClass.getDeclaredMethods()) {
                if (m.getName().equals("createFrameRelatively") && m.getParameterTypes().length == 7) {
                    createFrameRel = m;
                    break;
                }
            }
            if (createFrameRel == null) return null;
            createFrameRel.setAccessible(true);
            int start = gravityClass.getField("START").getInt(null);
            int centerVert = gravityClass.getField("CENTER_VERTICAL").getInt(null);
            Object cell = frameLayoutClass.getConstructor(Context.class).newInstance(ctx);
            Class<?> bivClass = cls("org.telegram.ui.Components.BackupImageView");
            Object imageView = bivClass.getConstructor(Context.class).newInstance(ctx);
            int radius = dp(16);
            call(imageView, "setRoundRadius", new Class[]{int.class}, new Object[]{radius});
            Object avatarLp = createFrameRel.invoke(null, 32f, 32f, start | centerVert, 13f, 0f, 1f, 0f);
            call(cell, "addView", new Class[]{viewClass, lpClass}, new Object[]{imageView, avatarLp});
            Object titleView = textViewClass.getConstructor(Context.class).newInstance(ctx);
            call(titleView, "setLines", new Class[]{int.class}, new Object[]{1});
            call(titleView, "setTextSize", new Class[]{int.class, float.class}, new Object[]{2, 16f});
            call(titleView, "setTextColor", new Class[]{int.class}, new Object[]{themeColor(themeKey("key_actionBarDefaultSubmenuItem"))});
            Class<?> taClass = cls("android.text.TextUtils$TruncateAt");
            Object end = taClass.getField("END").get(null);
            call(titleView, "setEllipsize", new Class[]{taClass}, new Object[]{end});
            Object titleLp = createFrameRel.invoke(null, -1f, -2f, start | centerVert, 59f, 0f, 12f, 0f);
            call(cell, "addView", new Class[]{viewClass, lpClass}, new Object[]{titleView, titleLp});
            Class<?> avatarDrawableClass = cls("org.telegram.ui.Components.AvatarDrawable");
            Object avatarDrawable = avatarDrawableClass.newInstance();
            call(avatarDrawable, "setScaleSize", new Class[]{float.class}, new Object[]{0.8f});
            Class<?> imageLocationClass = cls("org.telegram.messenger.ImageLocation");
            int typeSmall = 0;
            try {
                typeSmall = imageLocationClass.getField("TYPE_SMALL").getInt(null);
            } catch (Exception ignored) {
                com.quanta.core.QuantaLog.e("QuantaRecentChats", "buildCell: caught Exception", ignored);}
            Class<?> userObjectClass = cls("org.telegram.messenger.UserObject");
            if (chat != null) {
                call(avatarDrawable, "setInfo", new Class[]{cls("org.telegram.tlgen.TLGen_Chat")}, new Object[]{chat});
                Object thumb = avatarDrawable;
                try {
                    Object photo = getField(chat, "photo");
                    Object stripped = photo != null ? getField(photo, "strippedBitmap") : null;
                    if (stripped != null) thumb = stripped;
                } catch (Exception ignored) {
                    com.quanta.core.QuantaLog.e("QuantaRecentChats", "buildCell: caught Exception", ignored);}
                Object loc = getImageLocation(imageLocationClass, true, chat, typeSmall);
                setImageOnView(imageView, loc, thumb, chat);
                Object title = getField(chat, "title");
                call(titleView, "setText", new Class[]{CharSequence.class},
                    new Object[]{title != null ? title.toString() : ""});
            } else {
                call(avatarDrawable, "setInfo", new Class[]{cls("org.telegram.tlgen.TLGen_User")}, new Object[]{user});
                boolean isReply = false;
                boolean isDeleted = false;
                try {
                    Method m = userObjectClass.getDeclaredMethod("isReplyUser", cls("org.telegram.tlgen.TLGen_User"));
                    m.setAccessible(true);
                    isReply = (Boolean) m.invoke(null, user);
                } catch (Exception ignored) {
                    com.quanta.core.QuantaLog.e("QuantaRecentChats", "buildCell: caught Exception", ignored);}
                try {
                    Method m = userObjectClass.getDeclaredMethod("isDeleted", cls("org.telegram.tlgen.TLGen_User"));
                    m.setAccessible(true);
                    isDeleted = (Boolean) m.invoke(null, user);
                } catch (Exception ignored) {
                    com.quanta.core.QuantaLog.e("QuantaRecentChats", "buildCell: caught Exception", ignored);}
                Object thumb = avatarDrawable;
                try {
                    Object photo = getField(user, "photo");
                    Object stripped = photo != null ? getField(photo, "strippedBitmap") : null;
                    if (stripped != null) thumb = stripped;
                } catch (Exception ignored) {
                    com.quanta.core.QuantaLog.e("QuantaRecentChats", "buildCell: caught Exception", ignored);}
                if (isReply) {
                    try {
                        int repliesType = avatarDrawableClass.getField("AVATAR_TYPE_REPLIES").getInt(null);
                        call(avatarDrawable, "setAvatarType", new Class[]{int.class}, new Object[]{repliesType});
                    } catch (Exception ignored) {
                        com.quanta.core.QuantaLog.e("QuantaRecentChats", "buildCell: caught Exception", ignored);}
                    call(imageView, "setImageDrawable",
                        new Class[]{cls("android.graphics.drawable.Drawable")}, new Object[]{avatarDrawable});
                    call(titleView, "setText", new Class[]{CharSequence.class}, new Object[]{com.quanta.core.QuantaStrings.getString(com.quanta.core.QuantaStrings.REPLIES, "Replies")});
                } else if (isDeleted) {
                    Object loc = getImageLocation(imageLocationClass, false, user, typeSmall);
                    setImageOnView(imageView, loc, avatarDrawable, user);
                    call(titleView, "setText", new Class[]{CharSequence.class}, new Object[]{com.quanta.core.QuantaStrings.getString(com.quanta.core.QuantaStrings.DELETED_ACCOUNT, "Deleted Account")});
                } else {
                    Object loc = getImageLocation(imageLocationClass, false, user, typeSmall);
                    setImageOnView(imageView, loc, thumb, user);
                    String name = "";
                    try {
                        Method m = userObjectClass.getDeclaredMethod("getUserName", cls("org.telegram.tlgen.TLGen_User"));
                        m.setAccessible(true);
                        name = (String) m.invoke(null, user);
                    } catch (Exception ignored) {
                        com.quanta.core.QuantaLog.e("QuantaRecentChats", "buildCell: caught Exception", ignored);}
                    call(titleView, "setText", new Class[]{CharSequence.class}, new Object[]{name != null ? name : ""});
                }
            }
            Method gsd = themeClass.getDeclaredMethod("getSelectorDrawable", int.class, boolean.class);
            gsd.setAccessible(true);
            Object selector = gsd.invoke(null, themeColor(themeKey("key_listSelector")), false);
            call(cell, "setBackground", new Class[]{cls("android.graphics.drawable.Drawable")}, new Object[]{selector});
            final long didFinal = did;
            final int accFinal = account;
            final Object fragFinal = fragment;
            final WeakReference<Object> optRef = new WeakReference<>(options);
            ClassLoader cl = ctx.getClass().getClassLoader();
            Object clickListener = Proxy.newProxyInstance(cl,
                new Class[]{cls("android.view.View$OnClickListener")},
                (proxy, method, args) -> {
                    Object objectResult = com.quanta.core.QuantaClient.proxyObjectMethod(proxy, method, args);
                    if (objectResult != com.quanta.core.QuantaClient.proxyUnhandled) return objectResult;
                    if (method.getName().equals("onClick")) {
                        try {
                            Object opt = optRef.get();
                            if (opt != null) call(opt, "dismiss", new Class[]{}, new Object[]{});
                            openChat(fragFinal, accFinal, didFinal, false);
                        } catch (Exception e) {
                            QuantaLog.e(TAG, "cell click failed: " + e);
                        }
                    }
                    return com.quanta.core.QuantaClient.proxyDefault(method);
                });
            Object longClickListener = Proxy.newProxyInstance(cl,
                new Class[]{cls("android.view.View$OnLongClickListener")},
                (proxy, method, args) -> {
                    Object objectResult = com.quanta.core.QuantaClient.proxyObjectMethod(proxy, method, args);
                    if (objectResult != com.quanta.core.QuantaClient.proxyUnhandled) return objectResult;
                    if (method.getName().equals("onLongClick")) {
                        try {
                            Object opt = optRef.get();
                            if (opt != null) call(opt, "dismiss", new Class[]{}, new Object[]{});
                            openChat(fragFinal, accFinal, didFinal, true);
                        } catch (Exception e) {
                            QuantaLog.e(TAG, "cell long click failed: " + e);
                        }
                        return true;
                    }
                    if (method.getName().equals("onLongClickUseDefaultHapticFeedback")) {
                        return false;
                    }
                    return com.quanta.core.QuantaClient.proxyDefault(method);
                });
            call(cell, "setOnClickListener",
                new Class[]{cls("android.view.View$OnClickListener")}, new Object[]{clickListener});
            call(cell, "setOnLongClickListener",
                new Class[]{cls("android.view.View$OnLongClickListener")}, new Object[]{longClickListener});
            return cell;
        } catch (Exception e) {
            QuantaLog.e(TAG, "buildCell failed: " + e);
            return null;
        }
    }

    private static Object getImageLocation(Class<?> imageLocationClass, boolean isChat, Object peer, int type) {
        try {
            if (isChat) {
                Method m = imageLocationClass.getDeclaredMethod("getForChat",
                    cls("org.telegram.tlgen.TLGen_Chat"), int.class);
                m.setAccessible(true);
                return m.invoke(null, peer, type);
            } else {
                Method m = imageLocationClass.getDeclaredMethod("getForUser",
                    cls("org.telegram.tlgen.TLGen_User"), int.class);
                m.setAccessible(true);
                return m.invoke(null, peer, type);
            }
        } catch (Exception e) {
            QuantaLog.d(TAG, "getImageLocation failed: " + e);
            return null;
        }
    }

    private static void setImageOnView(Object imageView, Object location, Object thumb, Object parent) {
        try {
            if (location == null) {
                call(imageView, "setImageDrawable",
                    new Class[]{cls("android.graphics.drawable.Drawable")}, new Object[]{thumb});
                return;
            }
            Class<?> biv = imageView.getClass();
            Method found = null;
            for (Method m : biv.getMethods()) {
                if (!m.getName().equals("setImage") || m.getParameterTypes().length != 4) continue;
                Class<?>[] p = m.getParameterTypes();
                if (p[0].isAssignableFrom(location.getClass())
                    && p[1] == String.class
                    && p[2].isAssignableFrom(thumb.getClass())
                    && p[3] == Object.class) {
                    found = m;
                    break;
                }
            }
            if (found != null) {
                found.invoke(imageView, location, "50_50", thumb, parent);
            } else {
                call(imageView, "setImageDrawable",
                    new Class[]{cls("android.graphics.drawable.Drawable")}, new Object[]{thumb});
            }
        } catch (Exception e) {
            QuantaLog.d(TAG, "setImage failed: " + e);
        }
    }

    private static void openChat(Object fragment, int account, long did, boolean profile) {
        try {
            Class<?> bundleClass = cls("android.os.Bundle");
            Object b = bundleClass.newInstance();
            if (did < 0) {
                call(b, "putLong", new Class[]{String.class, long.class}, new Object[]{"chat_id", -did});
            } else {
                call(b, "putLong", new Class[]{String.class, long.class}, new Object[]{"user_id", did});
            }
            Class<?> targetClass;
            if (profile) {
                targetClass = cls("org.telegram.ui.ProfileActivity");
            } else if (did < 0) {
                Object mc = messagesController(account);
                boolean isForum = false;
                if (mc != null) {
                    try {
                        Method m = mc.getClass().getMethod("isForum", long.class);
                        isForum = (Boolean) m.invoke(mc, did);
                    } catch (Exception ignored) {
                        com.quanta.core.QuantaLog.e("QuantaRecentChats", "openChat: caught Exception", ignored);}
                }
                targetClass = isForum ? cls("org.telegram.ui.TopicsFragment") : cls("org.telegram.ui.ChatActivity");
            } else {
                targetClass = cls("org.telegram.ui.ChatActivity");
            }
            if (targetClass == null) return;
            Object target = targetClass.getConstructor(bundleClass).newInstance(b);
            call(fragment, "presentFragment",
                new Class[]{cls("org.telegram.ui.ActionBar.BaseFragment")}, new Object[]{target});
        } catch (Exception e) {
            QuantaLog.e(TAG, "openChat failed: " + e);
        }
    }
}
