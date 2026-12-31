package com.quanta.appearance.folders;

import com.quanta.core.QuantaClient;
import com.quanta.core.QuantaLog;
import com.quanta.core.QuantaStrings;


import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.WeakHashMap;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.Components.LayoutHelper;

public class ShareFolders {
    private static final String TAG = "QuantaFolders";
    private static final ThreadPoolExecutor bgExecutor = new ThreadPoolExecutor(
        1, 1, 60, TimeUnit.SECONDS, new ArrayBlockingQueue<Runnable>(1),
        new ThreadPoolExecutor.DiscardOldestPolicy());

    static {
        bgExecutor.allowCoreThreadTimeOut(true);
    }
    private static Handler uiHandler = new Handler(Looper.getMainLooper());

    public static void logErr(String m) { QuantaLog.e(TAG, m); }
    public static void logInfo(String m) { QuantaLog.i(TAG, m); }

    private static void fetchDialogs(Object adapter) throws Exception {
        Method fetch = adapter.getClass().getMethod("fetchDialogs");
        fetch.setAccessible(true);
        try { fetch.invoke(adapter); } finally {
            adapter.getClass().getMethod("notifyDataSetChanged").invoke(adapter);
        }
    }

    private static class SheetPin {
        WeakReference<View> gridView;
        WeakReference<View> topicsGridView;
        int contentHeight = -1;
        int pinnedPadding;
        int effectivePadding;
        int captureTotal;
        int lastTotal;
        int originalTopOffset;
        boolean originalFullHeight;
        boolean originalIgnoreLayout;
        int originalGridPadding;
        int originalTopicsPadding;
        int appliedTopOffset;
        boolean appliedFullHeight;
        int appliedGridPadding;
        int appliedTopicsPadding;
        boolean captured;
    }

    private static final WeakHashMap<Object, SheetPin> sheetPins = new WeakHashMap<>();
    private static class ClientMutation {
        WeakReference<View> searchView;
        int searchGravity;
        int appliedSearchGravity;
        WeakReference<View> frameLayout;
        int frameHeight;
        int appliedFrameHeight;
        WeakReference<View> gridView;
        int gridPaddingTop;
        int appliedGridPaddingTop;
        int gridTopMargin;
        int appliedGridTopMargin;
        WeakReference<Object> adapter;
        boolean adapterFiltered;
    }
    private static final WeakHashMap<Object, ClientMutation> clientMutations =
        new WeakHashMap<Object, ClientMutation>();
    private static volatile int shareGeneration;

    private static ClientMutation mutation(Object shareAlert) {
        synchronized (clientMutations) {
            ClientMutation mutation = clientMutations.get(shareAlert);
            if (mutation == null) {
                mutation = new ClientMutation();
                clientMutations.put(shareAlert, mutation);
            }
            return mutation;
        }
    }
    private static Field topOffsetField;
    private static Field fullHeightField;
    private static Field ignoreLayoutField;
    private static boolean pinFieldsMissing;

    private static Field findField(Class<?> cls, String name) {
        for (Class<?> c = cls; c != null; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {
            }
        }
        return null;
    }

    private static boolean resolvePinFields(Class<?> cls) {
        if (topOffsetField != null) {
            return true;
        }
        if (pinFieldsMissing) {
            return false;
        }
        topOffsetField = findField(cls, "topOffset");
        fullHeightField = findField(cls, "fullHeight");
        ignoreLayoutField = findField(cls, "ignoreLayout");
        if (topOffsetField == null || fullHeightField == null || ignoreLayoutField == null) {
            pinFieldsMissing = true;
            topOffsetField = null;
            logInfo("sheet height pin unavailable on this client");
            return false;
        }
        return true;
    }

    public static void pinSheetHeight(Object shareAlert) {
        try {
            Object container = getField(shareAlert, "containerView");
            SheetPin pin = new SheetPin();
            Object grid = getField(shareAlert, "gridView");
            if (grid instanceof View) {
                pin.gridView = new WeakReference<>((View) grid);
            }
            try {
                Object topics = getField(shareAlert, "topicsGridView");
                if (topics instanceof View) {
                    pin.topicsGridView = new WeakReference<>((View) topics);
                }
            } catch (Exception ignored) {
            }
            sheetPins.put(container, pin);
        } catch (Exception e) {
            logInfo("pinSheetHeight: " + e);
        }
    }

    private static void applyPadding(View view, int padding) {
        if (view != null && view.getPaddingTop() != padding) {
            view.setPadding(view.getPaddingLeft(), padding,
                view.getPaddingRight(), view.getPaddingBottom());
        }
    }

    public static void onContainerMeasure(Object container) {
        SheetPin pin = sheetPins.get(container);
        if (pin == null || !(container instanceof View)) {
            return;
        }
        try {
            if (!resolvePinFields(container.getClass())) {
                return;
            }
            int total = ((View) container).getMeasuredHeight();
            View grid = pin.gridView == null ? null : pin.gridView.get();
            if (total <= 0 || grid == null) {
                return;
            }
            if (pin.contentHeight < 0) {
                pin.captureTotal = total;
                pin.lastTotal = total;
                pin.originalTopOffset = topOffsetField.getInt(container);
                pin.originalFullHeight = fullHeightField.getBoolean(container);
                pin.originalIgnoreLayout = ignoreLayoutField.getBoolean(container);
                pin.originalGridPadding = grid.getPaddingTop();
                View topics = pin.topicsGridView == null ? null
                    : pin.topicsGridView.get();
                pin.originalTopicsPadding = topics == null ? -1
                    : topics.getPaddingTop();
                pin.appliedTopOffset = pin.originalTopOffset;
                pin.appliedFullHeight = pin.originalFullHeight;
                pin.appliedGridPadding = pin.originalGridPadding;
                pin.appliedTopicsPadding = pin.originalTopicsPadding;
                pin.captured = true;
                pin.contentHeight = total - pin.originalTopOffset;
                pin.pinnedPadding = grid.getPaddingTop();
                pin.effectivePadding = pin.pinnedPadding;
                logInfo("sheet height pinned content=" + pin.contentHeight
                    + " padding=" + pin.pinnedPadding);
                return;
            }
            pin.lastTotal = total;
            int topOffset = Math.max(0, total - pin.contentHeight);
            if (topOffsetField.getInt(container) != topOffset) {
                topOffsetField.setInt(container, topOffset);
            }
            pin.appliedTopOffset = topOffset;
            boolean full = pin.contentHeight >= total;
            if (fullHeightField.getBoolean(container) != full) {
                fullHeightField.setBoolean(container, full);
            }
            pin.appliedFullHeight = full;
            int padding = Math.max(grid.getPaddingTop() + AndroidUtilities.dp(35), pin.captureTotal > 0
                ? Math.round(pin.effectivePadding * (float) total / pin.captureTotal) : pin.effectivePadding);
            ignoreLayoutField.setBoolean(container, true);
            try {
                applyPadding(grid, padding);
                pin.appliedGridPadding = padding;
                View topics = pin.topicsGridView == null ? null
                    : pin.topicsGridView.get();
                applyPadding(topics, padding);
                if (topics != null) pin.appliedTopicsPadding = padding;
            } finally {
                ignoreLayoutField.setBoolean(container,
                    pin.originalIgnoreLayout);
            }
        } catch (Exception e) {
            logInfo("onContainerMeasure: " + e);
        }
    }

    public static void captureSheetTop(Object shareAlert, Object container) {
        SheetPin pin = container == null ? null : sheetPins.get(container);
        if (pin == null || pin.contentHeight < 0) {
            return;
        }
        try {
            int scroll = (Integer) getField(shareAlert, "scrollOffsetY");
            int effective = scroll + AndroidUtilities.dp(8);
            if (pin.lastTotal > 0 && pin.captureTotal > 0) {
                effective = Math.round(effective * (float) pin.captureTotal / pin.lastTotal);
            }
            pin.effectivePadding = Math.max(0, Math.min(pin.pinnedPadding, effective));
        } catch (Exception e) {
            logInfo("captureSheetTop: " + e);
        }
    }

    private static Object getField(Object o, String n) throws Exception {
        Class<?> c = o instanceof Class ? (Class<?>) o : o.getClass();
        while (c != null) {
            try { Field f = c.getDeclaredField(n); f.setAccessible(true); return f.get(o instanceof Class ? null : o); }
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
            try { rp = getField(shareAlert, "resourcesProvider"); } catch (Exception e) {
                com.quanta.core.QuantaLog.e("ShareFolders", "addFolderTabs: caught Exception", e);}

            Class<?> mcClass = Class.forName("org.telegram.messenger.MessagesController");
            Object mc = mcClass.getMethod("getInstance", int.class).invoke(null, currentAccount);
            List<?> liveFilters = (List<?>) mcClass.getMethod("getDialogFilters").invoke(mc);
            List<?> filters = liveFilters == null ? null : new ArrayList<>(liveFilters);
            if (filters == null || filters.size() <= 1) {
                logInfo("no folders (count=" + (filters == null ? 0 : filters.size()) + ")");
                return false;
            }
            logInfo("folders count=" + filters.size());
            pinSheetHeight(shareAlert);

            final List<?> finalFilters = filters;
            final Object finalFrameLayout = frameLayout;
            final Object finalRp = rp;
            final int finalAccount = currentAccount;

            QuantaClient.post(uiHandler, new Runnable() {
                @Override public void run() {
                    try { addTabsOnUi(finalFrameLayout, context, finalRp, finalAccount, finalFilters, shareAlert); }
                    catch (Exception e) {
                        com.quanta.core.QuantaLog.e("ShareFolders", "run: caught Exception", e); logErr("addTabsOnUi: " + e); }
                }
            });
            return true;
        } catch (Exception e) {
            com.quanta.core.QuantaLog.e("ShareFolders", "addFolderTabs: caught Exception", e);
            logErr("addFolderTabs: " + e);
            return false;
        }
    }

    private static void addTabsOnUi(Object frameLayout, Context context, Object rp, int account,
                                     List<?> filters, Object shareAlert) throws Exception {
        logInfo("building tabs UI");

        Class<?> rpClass = Class.forName("org.telegram.ui.ActionBar.Theme$ResourcesProvider");
        Class<?> tabsViewClass = Class.forName("com.quanta.appearance.folders.QuantaFilterTabsView");
        Class<?> foldersViewClass = Class.forName("com.quanta.appearance.folders.QuantaFoldersView");

        Constructor<?> foldersCtor = foldersViewClass.getConstructor(Context.class, rpClass);
        final Object foldersView = foldersCtor.newInstance(context, rp);

        final Object tabsView = getField(foldersView, "filterTabsView");

        Class<?> delegateClass = Class.forName("org.telegram.ui.Components.FilterTabsView$FilterTabsViewDelegate");
        Object containerView = null;
        try { containerView = getField(shareAlert, "containerView"); } catch (Exception ignored) {
        }
        Object delegate = java.lang.reflect.Proxy.newProxyInstance(
            delegateClass.getClassLoader(),
            new Class<?>[]{ delegateClass },
            new FolderDelegateHandler(shareAlert, tabsView, account, filters, containerView)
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
                try { locked = (Boolean) getField(f, "locked"); } catch (Exception e) {
                    com.quanta.core.QuantaLog.e("ShareFolders", "addTabsOnUi: caught Exception", e);}
                try { emoticon = (String) getField(f, "emoticon"); } catch (Exception e) {
                    com.quanta.core.QuantaLog.e("ShareFolders", "addTabsOnUi: caught Exception", e);}
                if (isDefault) {
                    name = com.quanta.core.QuantaStrings.getString(com.quanta.core.QuantaStrings.ALL_CHATS, "All Chats");
                    stableId = 0;
                } else {
                    name = (String) getField(f, "name");
                    stableId = (Integer) getField(f, "localId");
                    try { entities = (ArrayList<?>) getField(f, "entities"); } catch (Exception e) {
                        com.quanta.core.QuantaLog.e("ShareFolders", "addTabsOnUi: caught Exception", e);}
                    try { noanimate = (Boolean) getField(f, "title_noanimate"); } catch (Exception e) {
                        com.quanta.core.QuantaLog.e("ShareFolders", "addTabsOnUi: caught Exception", e);}
                }
                addTab.invoke(tabsView, a, stableId, name, emoticon, entities, noanimate, isDefault, locked);
            } catch (Exception e) {
                com.quanta.core.QuantaLog.e("ShareFolders", "addTabsOnUi: caught Exception", e);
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
                    ClientMutation mutation = mutation(shareAlert);
                    if (mutation.searchView == null) {
                        mutation.searchView = new WeakReference<View>(sv);
                        mutation.searchGravity = sflp.gravity;
                    }
                    sflp.gravity = Gravity.TOP | Gravity.LEFT;
                    mutation.appliedSearchGravity = sflp.gravity;
                    sv.setLayoutParams(sflp);
                    logInfo("searchView moved to TOP");
                }
            }
        } catch (Exception e) {
            com.quanta.core.QuantaLog.e("ShareFolders", "addTabsOnUi: caught Exception", e); logErr("moveSearch: " + e); }

        growHeader(fl, shareAlert);

        FrameLayout.LayoutParams lp = LayoutHelper.createFrame(FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.LEFT, 0, 0, 0, 0);
        fl.addView((View) foldersView, lp);
        QuantaClient.registerInjectedView((View) foldersView, null,
            "share-folders");
        logInfo("foldersView added at BOTTOM");

        pushGridDown(shareAlert);

        logInfo("done");
    }

    private static void growHeader(ViewGroup frameLayout, Object shareAlert) {
        try {
            ViewGroup.LayoutParams lp = frameLayout.getLayoutParams();
            if (lp != null && lp.height > 0) {
                ClientMutation mutation = mutation(shareAlert);
                if (mutation.frameLayout == null) {
                    mutation.frameLayout = new WeakReference<View>(frameLayout);
                    mutation.frameHeight = lp.height;
                }
                lp.height = mutation.frameHeight + AndroidUtilities.dp(35);
                mutation.appliedFrameHeight = lp.height;
                frameLayout.setLayoutParams(lp);
                logInfo("header grown to " + lp.height);
            }
        } catch (Exception e) {
            com.quanta.core.QuantaLog.e("ShareFolders", "growHeader: caught Exception", e); logErr("growHeader: " + e); }
    }

    private static void pushGridDown(Object shareAlert) {
        try {
            Object gridView = getField(shareAlert, "gridView");
            if (gridView instanceof View) {
                View gv = (View) gridView;
                ClientMutation mutation = mutation(shareAlert);
                if (mutation.gridView == null) {
                    mutation.gridView = new WeakReference<View>(gv);
                    mutation.gridPaddingTop = gv.getPaddingTop();
                    ViewGroup.LayoutParams originalLp = gv.getLayoutParams();
                    mutation.gridTopMargin = originalLp instanceof
                        ViewGroup.MarginLayoutParams
                        ? ((ViewGroup.MarginLayoutParams) originalLp).topMargin : 0;
                }
                mutation.appliedGridPaddingTop = mutation.gridPaddingTop
                    + AndroidUtilities.dp(35);
                gv.setPadding(gv.getPaddingLeft(), mutation.appliedGridPaddingTop,
                              gv.getPaddingRight(), gv.getPaddingBottom());
                ViewGroup.LayoutParams lp = gv.getLayoutParams();
                if (lp instanceof ViewGroup.MarginLayoutParams) {
                    mutation.appliedGridTopMargin = mutation.gridTopMargin
                        + AndroidUtilities.dp(35);
                    ((ViewGroup.MarginLayoutParams) lp).topMargin =
                        mutation.appliedGridTopMargin;
                    gv.setLayoutParams(lp);
                }
                logInfo("grid pushed down");
            }
        } catch (Exception e) {
            com.quanta.core.QuantaLog.e("ShareFolders", "pushGridDown: caught Exception", e); logErr("pushGridDown: " + e); }
    }

    public static void teardown() {
        shareGeneration++;
        final ArrayList<java.util.Map.Entry<Object, SheetPin>> pins;
        synchronized (sheetPins) {
            pins = new ArrayList<java.util.Map.Entry<Object, SheetPin>>(
                sheetPins.entrySet());
            sheetPins.clear();
        }
        final ArrayList<ClientMutation> mutations;
        synchronized (clientMutations) {
            mutations = new ArrayList<ClientMutation>(clientMutations.values());
            clientMutations.clear();
        }
        QuantaClient.postTeardown(new Runnable() {
            @Override public void run() {
                int restored = 0;
                int skipped = 0;
                for (java.util.Map.Entry<Object, SheetPin> entry : pins) {
                    Object container = entry.getKey();
                    SheetPin pin = entry.getValue();
                    try {
                        if (pin.captured && resolvePinFields(container.getClass())) {
                            if (topOffsetField.getInt(container)
                                    == pin.appliedTopOffset) {
                                topOffsetField.setInt(container,
                                    pin.originalTopOffset);
                                restored++;
                            } else skipped++;
                            if (fullHeightField.getBoolean(container)
                                    == pin.appliedFullHeight) {
                                fullHeightField.setBoolean(container,
                                    pin.originalFullHeight);
                            }
                            ignoreLayoutField.setBoolean(container,
                                pin.originalIgnoreLayout);
                            View grid = pin.gridView == null ? null
                                : pin.gridView.get();
                            if (grid != null && grid.getPaddingTop()
                                    == pin.appliedGridPadding) {
                                applyPadding(grid, pin.originalGridPadding);
                                restored++;
                            }
                            View topics = pin.topicsGridView == null ? null
                                : pin.topicsGridView.get();
                            if (topics != null && pin.originalTopicsPadding >= 0
                                    && topics.getPaddingTop()
                                        == pin.appliedTopicsPadding) {
                                applyPadding(topics, pin.originalTopicsPadding);
                                restored++;
                            }
                        }
                    } catch (Throwable t) {
                        skipped++;
                        logErr("share pin restore failed: " + t);
                    }
                }
                for (ClientMutation mutation : mutations) {
                    try {
                        View search = mutation.searchView == null ? null
                            : mutation.searchView.get();
                        if (search != null && search.getLayoutParams()
                                instanceof FrameLayout.LayoutParams) {
                            FrameLayout.LayoutParams lp =
                                (FrameLayout.LayoutParams) search.getLayoutParams();
                            if (lp.gravity == mutation.appliedSearchGravity) {
                                lp.gravity = mutation.searchGravity;
                                search.setLayoutParams(lp);
                                restored++;
                            } else skipped++;
                        }
                        View frame = mutation.frameLayout == null ? null
                            : mutation.frameLayout.get();
                        if (frame != null && frame.getLayoutParams() != null
                                && frame.getLayoutParams().height
                                    == mutation.appliedFrameHeight) {
                            frame.getLayoutParams().height = mutation.frameHeight;
                            frame.setLayoutParams(frame.getLayoutParams());
                            restored++;
                        }
                        View grid = mutation.gridView == null ? null
                            : mutation.gridView.get();
                        if (grid != null) {
                            if (grid.getPaddingTop()
                                    == mutation.appliedGridPaddingTop) {
                                grid.setPadding(grid.getPaddingLeft(),
                                    mutation.gridPaddingTop,
                                    grid.getPaddingRight(),
                                    grid.getPaddingBottom());
                                restored++;
                            }
                            if (grid.getLayoutParams() instanceof
                                    ViewGroup.MarginLayoutParams) {
                                ViewGroup.MarginLayoutParams lp =
                                    (ViewGroup.MarginLayoutParams)
                                        grid.getLayoutParams();
                                if (lp.topMargin
                                        == mutation.appliedGridTopMargin) {
                                    lp.topMargin = mutation.gridTopMargin;
                                    grid.setLayoutParams(lp);
                                    restored++;
                                }
                            }
                        }
                        Object adapter = mutation.adapter == null ? null
                            : mutation.adapter.get();
                        if (adapter != null && mutation.adapterFiltered) {
                            fetchDialogs(adapter);
                            restored++;
                        }
                    } catch (Throwable t) {
                        skipped++;
                        logErr("share client restore failed: " + t);
                    }
                }
                logInfo("[memory] share folders client restored=" + restored
                    + " skipped=" + skipped);
            }
        });
        int queued = bgExecutor.getQueue().size();
        int active = bgExecutor.getActiveCount();
        bgExecutor.getQueue().clear();
        bgExecutor.purge();
        QuantaClient.trackExecutor(bgExecutor);
        logInfo("[memory] share folders teardown pins=" + pins.size()
            + " mutations=" + mutations.size() + " queued=" + queued
            + " active=" + active + " gen=" + shareGeneration);
    }

    static class FolderDelegateHandler implements java.lang.reflect.InvocationHandler {
        private WeakReference<Object> shareAlertRef, tabsViewRef, containerViewRef;
        private int account;
        private List<?> filters;
        private final int generation = shareGeneration;
        private final int clientGeneration = QuantaClient.lifecycleGeneration();
        FolderDelegateHandler(Object sa, Object tv, int a, List<?> f, Object cv) {
            shareAlertRef = new WeakReference<Object>(sa);
            tabsViewRef = new WeakReference<Object>(tv);
            account = a; filters = f;
            containerViewRef = new WeakReference<Object>(cv);
        }
        private Object shareAlert() { return shareAlertRef.get(); }
        private Object tabsView() { return tabsViewRef.get(); }
        private Object containerView() { return containerViewRef.get(); }
        @Override public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            Object objectResult = com.quanta.core.QuantaClient.proxyObjectMethod(proxy, method, args);
            if (objectResult != com.quanta.core.QuantaClient.proxyUnhandled) return objectResult;
            String name = method.getName();
            try {
                if ("onPageSelected".equals(name)) {
                    if (generation != shareGeneration
                            || !QuantaClient.lifecycleCurrent(clientGeneration)) {
                        logInfo("[memory] folder delegate stale skipped");
                        return com.quanta.core.QuantaClient.proxyDefault(method);
                    }
                    Object tab = args[0];
                    Class<?> tabClass = tab.getClass();
                    boolean isLocked = false;
                    try { isLocked = tabClass.getField("isLocked").getBoolean(tab); } catch (Exception e) {
                        com.quanta.core.QuantaLog.e("ShareFolders", "invoke: caught Exception", e);}
                    if (isLocked) {
                        logInfo("locked tab tapped");
                        return com.quanta.core.QuantaClient.proxyDefault(method);
                    }
                    int tabId = tabClass.getField("id").getInt(tab);
                    captureSheetTop(shareAlert(), containerView());
                    Object tabs = tabsView();
                    if (tabs == null || shareAlert() == null) {
                        logInfo("[memory] folder delegate skipped, client gone");
                        return com.quanta.core.QuantaClient.proxyDefault(method);
                    }
                    boolean isDefault = (Boolean) tabs.getClass().getMethod("currentTabIsDefault").invoke(tabs);
                    if (isDefault) {
                        restoreAll();
                    } else {
                        applyFilter(tabId);
                    }
                    return com.quanta.core.QuantaClient.proxyDefault(method);
                } else if ("canPerformActions".equals(name)) {
                    return true;
                }
            } catch (Exception e) {
                com.quanta.core.QuantaLog.e("ShareFolders", "invoke: caught Exception", e);
                logErr("delegate." + name + ": " + e);
            }
            Class<?> rt = method.getReturnType();
            if (rt == boolean.class) return false;
            if (rt == int.class) return 0;
            return com.quanta.core.QuantaClient.proxyDefault(method);
        }

        private void restoreAll() {
            try {
                final Object adapter = getField(shareAlert(), "listAdapter");
                QuantaClient.post(uiHandler, new Runnable() {
                    @Override public void run() {
                        try {
                            fetchDialogs(adapter);
                            ClientMutation mutation = mutation(shareAlert());
                            mutation.adapterFiltered = false;
                            logInfo("restored all dialogs");
                        } catch (Exception e) {
                            com.quanta.core.QuantaLog.e("ShareFolders", "run: caught Exception", e); logErr("restoreAll: " + e); }
                    }
                });
            } catch (Exception e) {
                com.quanta.core.QuantaLog.e("ShareFolders", "restoreAll: caught Exception", e); logErr("restoreAll: " + e); }
        }

        private void applyFilter(int tabId) {
            try {
                if (tabId < 0 || tabId >= filters.size()) { logErr("bad tabId " + tabId); return; }
                final Object filter = filters.get(tabId);
                Class<?> mcClass = Class.forName("org.telegram.messenger.MessagesController");
                Object mc = mcClass.getMethod("getInstance", int.class).invoke(null, account);
                List<?> liveDialogs = (List<?>) mcClass.getMethod("getAllDialogs").invoke(mc);
                if (liveDialogs == null) { logErr("no dialogs"); return; }
                final List<?> allDialogs = new ArrayList<>(liveDialogs);

                Class<?> aiClass = Class.forName("org.telegram.messenger.AccountInstance");
                final Object accInst = aiClass.getMethod("getInstance", int.class).invoke(null, account);
                final Class<?> filterClass = Class.forName("org.telegram.messenger.MessagesController$DialogFilter");
                final Method includesMethod = filterClass.getMethod("includesDialog", aiClass, long.class);

                QuantaClient.execute(bgExecutor, new Runnable() {
                    @Override public void run() {
                        try {
                            if (generation != shareGeneration
                                    || !QuantaClient.lifecycleCurrent(clientGeneration)) {
                                logInfo("[memory] folder filter stale skipped");
                                return;
                            }
                            ArrayList<Object> filtered = new ArrayList<>();
                            Class<?> tlDialogClass = Class.forName("org.telegram.tlgen.TLGen_Dialog_dialog");
                            for (Object d : allDialogs) {
                                if (d == null) continue;
                                if (!tlDialogClass.isInstance(d)) continue;
                                long id = (Long) d.getClass().getField("id").get(d);
                                if ((Boolean) includesMethod.invoke(filter, accInst, id)) {
                                    filtered.add(d);
                                }
                            }
                            final ArrayList<Object> result = filtered;
                            QuantaClient.post(uiHandler, new Runnable() {
                                @Override public void run() {
                                    try {
                                        if (generation != shareGeneration
                                                || !QuantaClient.lifecycleCurrent(clientGeneration)) {
                                            logInfo("[memory] folder filter UI stale skipped");
                                            return;
                                        }
                                        Object adapter = getField(shareAlert(), "listAdapter");
                                        ClientMutation mutation = mutation(shareAlert());
                                        mutation.adapter =
                                            new WeakReference<Object>(adapter);
                                        mutation.adapterFiltered = true;
                                        Object dialogsField = getField(adapter, "dialogs");
                                        if (dialogsField instanceof List) {
                                            List<Object> dialogs = (List<Object>) dialogsField;
                                            dialogs.clear();
                                            dialogs.addAll(result);
                                        }
                                        try {
                                            Object mapField = getField(adapter, "dialogsMap");
                                            mapField.getClass().getMethod("clear").invoke(mapField);
                                        } catch (Exception e) {
                                            com.quanta.core.QuantaLog.e("ShareFolders", "run: caught Exception", e);}
                                        adapter.getClass().getMethod("notifyDataSetChanged").invoke(adapter);
                                        logInfo("filtered to " + result.size());
                                    } catch (Exception e) {
                                        com.quanta.core.QuantaLog.e("ShareFolders", "run: caught Exception", e); logErr("applyFilter UI: " + e); }
                                }
                            });
                        } catch (Exception e) {
                            com.quanta.core.QuantaLog.e("ShareFolders", "run: caught Exception", e); logErr("applyFilter bg: " + e); }
                    }
                });
            } catch (Exception e) {
                com.quanta.core.QuantaLog.e("ShareFolders", "applyFilter: caught Exception", e); logErr("applyFilter: " + e); }
        }
    }
}
