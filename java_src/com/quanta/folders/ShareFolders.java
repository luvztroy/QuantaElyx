package com.quanta.folders;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.Components.LayoutHelper;

public class ShareFolders {
    private static final String TAG = "QuantaFolders";
    private static ExecutorService bgExecutor = Executors.newSingleThreadExecutor();
    private static Handler uiHandler = new Handler(Looper.getMainLooper());

    public static void logErr(String m) { Log.e(TAG, m); }
    public static void logInfo(String m) { Log.i(TAG, m); }

    private static Object getField(Object o, String n) throws Exception {
        Class<?> c = o instanceof Class ? (Class<?>) o : o.getClass();
        while (c != null) {
            try { Field f = c.getDeclaredField(n); f.setAccessible(true); return f.get(o instanceof Class ? null : o); }
            catch (NoSuchFieldException e) { c = c.getSuperclass(); }
        }
        throw new NoSuchFieldException(n);
    }

    private static void setField(Object o, String n, Object v) throws Exception {
        Class<?> c = o.getClass();
        while (c != null) {
            try { Field f = c.getDeclaredField(n); f.setAccessible(true); f.set(o, v); return; }
            catch (NoSuchFieldException e) { c = c.getSuperclass(); }
        }
        throw new NoSuchFieldException(n);
    }

    public static boolean addFolderTabs(Object shareAlert) {
        try {
            logInfo("addFolderTabs start");
            final Object frameLayout = getField(shareAlert, "frameLayout");
            final Context context = (Context) frameLayout.getClass().getMethod("getContext").invoke(frameLayout);
            final int currentAccount = (Integer) getField(shareAlert, "currentAccount");
            Object rp = null;
            try { rp = getField(shareAlert, "resourcesProvider"); } catch (Exception e) {}

            Class<?> mcClass = Class.forName("org.telegram.messenger.MessagesController");
            Object mc = mcClass.getMethod("getInstance", int.class).invoke(null, currentAccount);
            List<?> filters = (List<?>) mcClass.getMethod("getDialogFilters").invoke(mc);
            if (filters == null || filters.size() <= 1) {
                logInfo("no folders (count=" + (filters == null ? 0 : filters.size()) + ")");
                return false;
            }
            logInfo("folders count=" + filters.size());

            final List<?> finalFilters = filters;
            final Object finalFrameLayout = frameLayout;
            final Object finalRp = rp;
            final int finalAccount = currentAccount;

            uiHandler.post(new Runnable() {
                @Override public void run() {
                    try { addTabsOnUi(finalFrameLayout, context, finalRp, finalAccount, finalFilters, shareAlert); }
                    catch (Exception e) { logErr("addTabsOnUi: " + e); }
                }
            });
            return true;
        } catch (Exception e) {
            logErr("addFolderTabs: " + e);
            return false;
        }
    }

    private static void addTabsOnUi(Object frameLayout, Context context, Object rp, int account,
                                     List<?> filters, Object shareAlert) throws Exception {
        logInfo("building tabs UI");

        Class<?> rpClass = Class.forName("org.telegram.ui.ActionBar.Theme$ResourcesProvider");
        Class<?> tabsViewClass = Class.forName("com.quanta.folders.QuantaFilterTabsView");
        Class<?> foldersViewClass = Class.forName("com.quanta.folders.QuantaFoldersView");

        Constructor<?> foldersCtor = foldersViewClass.getConstructor(Context.class, rpClass);
        final Object foldersView = foldersCtor.newInstance(context, rp);

        final Object tabsView = getField(foldersView, "filterTabsView");

        Class<?> delegateClass = Class.forName("org.telegram.ui.Components.FilterTabsView$FilterTabsViewDelegate");
        Object delegate = java.lang.reflect.Proxy.newProxyInstance(
            delegateClass.getClassLoader(),
            new Class<?>[]{ delegateClass },
            new FolderDelegateHandler(shareAlert, tabsView, account, filters)
        );
        tabsViewClass.getMethod("setDelegate", delegateClass).invoke(tabsView, delegate);

        Class<?> filterClass = Class.forName("org.telegram.messenger.MessagesController$DialogFilter");
        Method addTab = tabsViewClass.getMethod("addTab", int.class, int.class, String.class,
            String.class, ArrayList.class, boolean.class, boolean.class, boolean.class);

        for (int a = 0; a < filters.size(); a++) {
            try {
                Object f = filters.get(a);
                boolean isDefault = (Boolean) filterClass.getMethod("isDefault").invoke(f);
                String name;
                int stableId;
                String emoticon = null;
                ArrayList<?> entities = null;
                boolean noanimate = false;
                boolean locked = false;
                try { locked = (Boolean) getField(f, "locked"); } catch (Exception e) {}
                try { emoticon = (String) getField(f, "emoticon"); } catch (Exception e) {}
                if (isDefault) {
                    name = com.quanta.core.QuantaStrings.get("all_chats", "All Chats");
                    stableId = 0;
                } else {
                    name = (String) getField(f, "name");
                    stableId = (Integer) getField(f, "localId");
                    try { entities = (ArrayList<?>) getField(f, "entities"); } catch (Exception e) {}
                    try { noanimate = (Boolean) getField(f, "title_noanimate"); } catch (Exception e) {}
                }
                addTab.invoke(tabsView, a, stableId, name, emoticon, entities, noanimate, isDefault, locked);
            } catch (Exception e) {
                logErr("tab " + a + ": " + e);
            }
        }
        tabsViewClass.getMethod("finishAddingTabs", boolean.class).invoke(tabsView, false);
        logInfo("tabs added: " + filters.size());

        foldersViewClass.getMethod("applyColors").invoke(foldersView);

        ViewGroup fl = (ViewGroup) frameLayout;

        try {
            Object searchView = getField(shareAlert, "searchView");
            if (searchView instanceof View) {
                View sv = (View) searchView;
                ViewGroup.LayoutParams slp = sv.getLayoutParams();
                if (slp instanceof FrameLayout.LayoutParams) {
                    FrameLayout.LayoutParams sflp = (FrameLayout.LayoutParams) slp;
                    sflp.gravity = Gravity.TOP | Gravity.LEFT;
                    sv.setLayoutParams(sflp);
                    logInfo("searchView moved to TOP");
                }
            }
        } catch (Exception e) { logErr("moveSearch: " + e); }

        growHeader(fl);

        FrameLayout.LayoutParams lp = LayoutHelper.createFrame(FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.LEFT, 0, 0, 0, 0);
        fl.addView((View) foldersView, lp);
        logInfo("foldersView added at BOTTOM");

        pushGridDown(shareAlert);

        try { setField(shareAlert, "_quanta_folders_added", Boolean.TRUE); } catch (Exception e) {}
        logInfo("done");
    }

    private static void growHeader(ViewGroup frameLayout) {
        try {
            ViewGroup.LayoutParams lp = frameLayout.getLayoutParams();
            if (lp != null && lp.height > 0) {
                lp.height = lp.height + AndroidUtilities.dp(35);
                frameLayout.setLayoutParams(lp);
                logInfo("header grown to " + lp.height);
            }
        } catch (Exception e) { logErr("growHeader: " + e); }
    }

    private static void pushGridDown(Object shareAlert) {
        try {
            Object gridView = getField(shareAlert, "gridView");
            if (gridView instanceof View) {
                View gv = (View) gridView;
                gv.setPadding(gv.getPaddingLeft(), gv.getPaddingTop() + AndroidUtilities.dp(35),
                              gv.getPaddingRight(), gv.getPaddingBottom());
                ViewGroup.LayoutParams lp = gv.getLayoutParams();
                if (lp instanceof ViewGroup.MarginLayoutParams) {
                    ((ViewGroup.MarginLayoutParams) lp).topMargin += AndroidUtilities.dp(35);
                    gv.setLayoutParams(lp);
                }
                logInfo("grid pushed down");
            }
        } catch (Exception e) { logErr("pushGridDown: " + e); }
    }

    static class FolderDelegateHandler implements java.lang.reflect.InvocationHandler {
        private Object shareAlert, tabsView;
        private int account;
        private List<?> filters;
        FolderDelegateHandler(Object sa, Object tv, int a, List<?> f) {
            shareAlert = sa; tabsView = tv; account = a; filters = f;
        }
        @Override public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            String name = method.getName();
            try {
                if ("onPageSelected".equals(name)) {
                    Object tab = args[0];
                    Class<?> tabClass = tab.getClass();
                    boolean isLocked = false;
                    try { isLocked = tabClass.getField("isLocked").getBoolean(tab); } catch (Exception e) {}
                    if (isLocked) {
                        logInfo("locked tab tapped");
                        return null;
                    }
                    int tabId = tabClass.getField("id").getInt(tab);
                    boolean isDefault = (Boolean) tabsView.getClass().getMethod("currentTabIsDefault").invoke(tabsView);
                    if (isDefault) {
                        restoreAll();
                    } else {
                        applyFilter(tabId);
                    }
                    return null;
                } else if ("canPerformActions".equals(name)) {
                    return true;
                }
            } catch (Exception e) {
                logErr("delegate." + name + ": " + e);
            }
            Class<?> rt = method.getReturnType();
            if (rt == boolean.class) return false;
            if (rt == int.class) return 0;
            return null;
        }

        private void restoreAll() {
            try {
                final Object adapter = getField(shareAlert, "listAdapter");
                uiHandler.post(new Runnable() {
                    @Override public void run() {
                        try {
                            adapter.getClass().getMethod("fetchDialogs").invoke(adapter);
                            adapter.getClass().getMethod("notifyDataSetChanged").invoke(adapter);
                            logInfo("restored all dialogs");
                        } catch (Exception e) { logErr("restoreAll: " + e); }
                    }
                });
            } catch (Exception e) { logErr("restoreAll: " + e); }
        }

        private void applyFilter(int tabId) {
            try {
                if (tabId < 0 || tabId >= filters.size()) { logErr("bad tabId " + tabId); return; }
                final Object filter = filters.get(tabId);
                Class<?> mcClass = Class.forName("org.telegram.messenger.MessagesController");
                Object mc = mcClass.getMethod("getInstance", int.class).invoke(null, account);
                final List<?> allDialogs = (List<?>) mcClass.getMethod("getAllDialogs").invoke(mc);
                if (allDialogs == null) { logErr("no dialogs"); return; }

                Class<?> aiClass = Class.forName("org.telegram.messenger.AccountInstance");
                final Object accInst = aiClass.getMethod("getInstance", int.class).invoke(null, account);
                final Class<?> filterClass = Class.forName("org.telegram.messenger.MessagesController$DialogFilter");
                final Method includesMethod = filterClass.getMethod("includesDialog", aiClass, long.class);

                bgExecutor.execute(new Runnable() {
                    @Override public void run() {
                        try {
                            ArrayList<Object> filtered = new ArrayList<>();
                            Class<?> tlDialogClass = Class.forName("org.telegram.tgnet.TLRPC$TL_dialog");
                            for (Object d : allDialogs) {
                                if (d == null) continue;
                                if (!tlDialogClass.isInstance(d)) continue;
                                long id = (Long) d.getClass().getField("id").get(d);
                                if ((Boolean) includesMethod.invoke(filter, accInst, id)) {
                                    filtered.add(d);
                                }
                            }
                            final ArrayList<Object> result = filtered;
                            uiHandler.post(new Runnable() {
                                @Override public void run() {
                                    try {
                                        Object adapter = getField(shareAlert, "listAdapter");
                                        Object dialogsField = getField(adapter, "dialogs");
                                        if (dialogsField instanceof List) {
                                            List<Object> dialogs = (List<Object>) dialogsField;
                                            dialogs.clear();
                                            dialogs.addAll(result);
                                        }
                                        try {
                                            Object mapField = getField(adapter, "dialogsMap");
                                            mapField.getClass().getMethod("clear").invoke(mapField);
                                        } catch (Exception e) {}
                                        adapter.getClass().getMethod("notifyDataSetChanged").invoke(adapter);
                                        logInfo("filtered to " + result.size());
                                    } catch (Exception e) { logErr("applyFilter UI: " + e); }
                                }
                            });
                        } catch (Exception e) { logErr("applyFilter bg: " + e); }
                    }
                });
            } catch (Exception e) { logErr("applyFilter: " + e); }
        }
    }
}
