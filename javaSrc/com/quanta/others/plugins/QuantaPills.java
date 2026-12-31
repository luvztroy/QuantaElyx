package com.quanta.others.plugins;

import com.quanta.core.QuantaClient;
import com.quanta.core.QuantaConfig;
import com.quanta.core.QuantaDexLoader;
import com.quanta.core.QuantaLog;
import com.quanta.core.QuantaStrings;
import com.quanta.others.QuantaPresets;


import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.SparseIntArray;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.widget.NestedScrollView;

import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.RecyclerView;


import org.json.JSONArray;
import org.json.JSONObject;
import me.vkryl.android.animator.BoolAnimator;
import me.vkryl.android.animator.FactorAnimator;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.ActionBarMenuSubItem;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.ActionBarPopupWindow;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.CheckBox2;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalRecyclerView;
import org.telegram.ui.Components.ViewPagerFixed;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class QuantaPills {
    private static final Handler handler = new Handler(Looper.getMainLooper());
    private static WeakReference<Object> activityRef = new WeakReference<>(null);
    private static WeakReference<Context> contextRef = new WeakReference<>(null);
    private static final java.util.concurrent.atomic.AtomicBoolean exportRunning =
        new java.util.concurrent.atomic.AtomicBoolean();
    private static final java.util.concurrent.atomic.AtomicBoolean deleteRunning =
        new java.util.concurrent.atomic.AtomicBoolean();
    private static WeakReference<Object> listViewRef = new WeakReference<>(null);
    private static final List<Bar> bars = new ArrayList<>();
    private static final List<Pill> pillDefs = new ArrayList<>();
    private static boolean floatingUpdatePending;
    private static boolean floatingShown;
    private static String headerLayerSignature;
    private static int pagerTargetPosition = -1;
    private static boolean headerSwipeActive;
    private static boolean barsClientMode;
    private static final BoolAnimator floatingAnimator = new BoolAnimator(0, new FactorAnimator.Target() {
        @Override
        public void onFactorChanged(int id, float factor, float fraction, FactorAnimator callee) {
            Bar floating = floatBar();
            if (floating == null || floating.wrap == null) return;
            floating.wrap.setAlpha(factor);
            floating.wrap.setVisibility(factor > 0 && !barsClientMode ? View.VISIBLE : View.GONE);
            Bar fixed = listBar();
            if (fixed != null && fixed.wrap != null && !barsClientMode) {
                fixed.wrap.setAlpha(1f - factor);
                fixed.wrap.setVisibility(factor >= 1f ? View.GONE : View.VISIBLE);
            }
        }
    }, CubicBezierInterpolator.EASE_OUT_QUINT, 350);
    private static ViewPagerFixed pager;
    private static LinearLayout headerView;
    private static UniversalRecyclerView switchList;
    private static String switchText;
    private static final Map<Integer, UniversalRecyclerView> pageLists = new HashMap<>();
    private static final Set<Integer> dirtyPages = new HashSet<>();
    private static Boolean catalogShown;
    private static boolean fillingPage;
    private static boolean pagerRefreshPending;
    private static int pagerTopPad;
    private static Object tabsDelegate;
    private static int currentFilter;
    private static boolean reorderMode;
    private static Map<Integer, Integer> countsCache;
    private static boolean countsComputing;
    private static long countsAt;
    private static final Map<String, Integer> resCache = new HashMap<>();
    private static final Map<String, Integer> themeCache = new HashMap<>();
    private static Object controller;
    private static Method pluginsMethod;
    private static Method deletePluginMethod;
    private static final Map<String, Method> pluginMethods = new HashMap<>();
    private static String presetScopeRaw;
    private static Set<String> presetScopeCache;
    private static String presetScopeId = "p1";
    private static long presetsEnabledGeneration = -1;
    private static boolean presetsEnabledCache;
    private static String presetPreloadRaw;
    private static WeakReference<View> presetTitleListenerView =
        new WeakReference<>(null);
    private static String presetTitleRaw;
    private static String presetTitleName;
    private static WeakReference<View> presetTitleBar =
        new WeakReference<>(null);
    private static WeakReference<View> presetTitleView =
        new WeakReference<>(null);
    private static String presetOriginalTitle;
    private static View presetDragMenu;
    private static boolean presetDragActive;
    private static float presetDragDownX;
    private static float presetDragDownY;
    private static float presetDragLastX;
    private static float presetDragLastY;
    private static Runnable presetDragRunnable;
    private static boolean presetTitleApplied;
    private static Method blurredMethod;
    private static boolean pillGlassMissingLogged;
    private static Class<?> blurredDrawableClass;
    private static WeakReference<Object> glassCaptureFor = new WeakReference<>(null);
    private static final Set<View> glassScrolledViews =
        java.util.Collections.newSetFromMap(new java.util.WeakHashMap<View, Boolean>());

    private static class Pill {
        final int id;
        final String base;
        final View view;
        final TextView title;
        final TextView badge;
        Pill(int id, String base, View view) {
            this(id, base, view, null, null);
        }
        Pill(int id, String base, View view, TextView title, TextView badge) {
            this.id = id;
            this.base = base;
            this.view = view;
            this.title = title;
            this.badge = badge;
        }
    }

    private static class Bar {
        Object tabsView;
        HorizontalScrollView scroll;
        android.view.ViewGroup wrap;
        boolean nativeDragDetached;
        ItemTouchHelper dragHelper;
        TouchHelperCallback dragCallback;
        boolean dragActive;
        TextView editText;
        View resetHalf;
        LinearLayout editReset;
        TextView plusPill;
        boolean fitPending;
        int fitRetries;
        android.animation.ValueAnimator countsAnimator;
    }

    private static Bar listBar() {
        return bars.isEmpty() ? null : bars.get(0);
    }

    private static Bar floatBar() {
        return bars.size() > 1 ? bars.get(1) : null;
    }

    private static class Custom {
        int id;
        String name;
        final List<String> plugins = new ArrayList<>();
    }

    private static String str(int id, String fallback) {
        return QuantaStrings.getString(id, fallback);
    }

    private static int resId(String type, String name) {
        String key = type + "/" + name;
        Integer cached = resCache.get(key);
        if (cached != null) return cached;
        int value = 0;
        Context ctx = context();
        if (ctx != null) {
            value = ctx.getResources().getIdentifier(name, type, ctx.getPackageName());
            if (value == 0) QuantaLog.d("QuantaPills", "res " + key + " missing, icon skipped");
        }
        resCache.put(key, value);
        return value;
    }

    private static int themeColor(String name) {
        Integer key = themeCache.get(name);
        if (key == null) {
            try {
                key = Theme.class.getField(name).getInt(null);
            } catch (Throwable t) {
                QuantaLog.e("QuantaPills", "theme " + name + " failed", t);
                return 0;
            }
            themeCache.put(name, key);
        }
        return Theme.getColor(key);
    }

    private static Context context() {
        Context context = contextRef.get();
        if (context != null) return context;
        try {
            Object activity = Class.forName("org.telegram.ui.LaunchActivity")
                .getField("instance").get(null);
            if (activity instanceof Context) return (Context) activity;
        } catch (Throwable t) {
            QuantaLog.w("PluginEngine", "export context activity lookup failed", t);
        }
        try {
            Object app = Class.forName("org.telegram.messenger.ApplicationLoader")
                .getField("applicationContext").get(null);
            if (app instanceof Context) return (Context) app;
        } catch (Throwable t) {
            QuantaLog.w("PluginEngine", "export context app lookup failed", t);
        }
        return null;
    }

    private static Object activity() {
        return activityRef.get();
    }

    private static final Map<String, Field> fieldCache = new HashMap<>();
    private static final Map<String, Method> tabsMethodCache = new HashMap<>();
    private static Class<?> tabsClass;
    private static Method selectTabMethod;
    private static Field tabsXField;
    private static Field tabsWidthField;
    private static Field tabsAddField;

    private static void selectTab(Object view, int id, float progress) {
        try {
            if (selectTabMethod == null) {
                if (tabsClass == null) {
                    tabsClass = Class.forName("org.telegram.ui.Components.FilterTabsView");
                }
                selectTabMethod = tabsClass.getMethod(
                    "selectTabWithId", int.class, float.class);
            }
            selectTabMethod.invoke(view, id, progress);
            if (view instanceof View && ((View) view).getVisibility() != View.VISIBLE) {
                ((View) view).setVisibility(View.VISIBLE);
                QuantaLog.i("PluginEngine", "pill tabs visibility restored after selectTab");
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaPills", "selectTab: caught Throwable", t);
        }
    }

    private static Object tabsCall(Object view, String name, Class<?>[] sig, Object... args) {
        try {
            if (tabsClass == null) {
                tabsClass = Class.forName("org.telegram.ui.Components.FilterTabsView");
            }
            StringBuilder key = new StringBuilder(name);
            for (Class<?> param : sig) key.append('#').append(param.getName());
            Method method = tabsMethodCache.get(key.toString());
            if (method == null) {
                method = tabsClass.getMethod(name, sig);
                tabsMethodCache.put(key.toString(), method);
            }
            return method.invoke(view, args);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaPills", "tabsCall: caught Throwable", t);
            return null;
        }
    }

    private static Object tabsCall(Object view, String name) {
        return tabsCall(view, name, new Class<?>[0]);
    }

    private static Object tabsDelegate() {
        if (tabsDelegate != null) return tabsDelegate;
        try {
            Class<?> iface = Class.forName(
                "org.telegram.ui.Components.FilterTabsView$FilterTabsViewDelegate");
            tabsDelegate = Proxy.newProxyInstance(iface.getClassLoader(), new Class<?>[]{iface},
                (proxy, method, args) -> {
                    String name = method.getName();
                    if (name.equals("equals")) return proxy == args[0];
                    if (name.equals("hashCode")) return System.identityHashCode(proxy);
                    if (name.equals("toString")) return "QuantaPillsTabsDelegate";
                    if (name.equals("getTabCounter")) {
                        int id = (Integer) args[0];
                        if (!showCounts() || countsCache == null) return 0;
                        Integer count = countsCache.get(id);
                        return count == null ? 0 : count;
                    }
                    if (name.equals("canPerformActions")) return true;
                    if (name.equals("isTabMenuVisible")) return false;
                    if (name.equals("onPageSelected")) {
                        try {
                            int id = args[0].getClass().getField("id").getInt(args[0]);
                            onTabSelected(id);
                        } catch (Throwable ignored) {
                            com.quanta.core.QuantaLog.e("QuantaPills", "tabsDelegate: caught Throwable", ignored);
                        }
                        return com.quanta.core.QuantaClient.proxyDefault(method);
                    }
                    if (name.equals("didSelectTab")) {
                        try {
                            if (reorderMode) return false;
                            Object tabView = args[0];
                            int id = (Integer) tabView.getClass().getMethod("getId").invoke(tabView);
                            QuantaClient.post(handler, () -> onTabLongPressed(id, (View) tabView));
                            return true;
                        } catch (Throwable t) {
                            com.quanta.core.QuantaLog.e("QuantaPills", "tabsDelegate: caught Throwable", t);
                            return false;
                        }
                    }
                    if (name.equals("onDeletePressed")) {
                        try {
                            int id = (Integer) args[0];
                            QuantaClient.post(handler, () -> onTabDeletePressed(id));
                        } catch (Throwable ignored) {
                            com.quanta.core.QuantaLog.e("QuantaPills", "tabsDelegate: caught Throwable", ignored);
                        }
                        return com.quanta.core.QuantaClient.proxyDefault(method);
                    }
                    if (name.equals("onPageReorder")) {
                        try {
                            int from = (Integer) args[0];
                            int to = (Integer) args[1];
                            swapPillOrder(from, to);
                        } catch (Throwable ignored) {
                            com.quanta.core.QuantaLog.e("QuantaPills", "tabsDelegate: caught Throwable", ignored);
                        }
                        return com.quanta.core.QuantaClient.proxyDefault(method);
                    }
                    return com.quanta.core.QuantaClient.proxyDefault(method);
                });
        } catch (Throwable t) {
            QuantaLog.e("PluginEngine", "tabs delegate failed", t);
        }
        return tabsDelegate;
    }

    private static Object createTabsView(Context context) {
        try {
            Class<?> cls = Class.forName("org.telegram.ui.Components.FilterTabsView");
            Class<?> rpClass = Class.forName("org.telegram.ui.ActionBar.Theme$ResourcesProvider");
            Object view = cls.getConstructor(Context.class, rpClass).newInstance(context, null);
            cls.getMethod("setDelegate", Class.forName(
                "org.telegram.ui.Components.FilterTabsView$FilterTabsViewDelegate"))
                .invoke(view, tabsDelegate());
            try {
                Class<?> modeClass = Class.forName("com.exteragram.messenger.TabIconsMode");
                Object titlesOnly = modeClass.getField("TITLES_ONLY").get(null);
                cls.getMethod("setForcedTabIcons", modeClass).invoke(view, titlesOnly);
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaPills", "createTabsView: caught Throwable", ignored);
            }
            try {
                Class<?> themeClass = Class.forName("org.telegram.ui.ActionBar.Theme");
                int line = themeClass.getField("key_actionBarTabLine").getInt(null);
                int active = themeClass.getField("key_actionBarTabActiveText").getInt(null);
                int unactive = themeClass.getField("key_actionBarTabUnactiveText").getInt(null);
                int selector = themeClass.getField("key_actionBarTabSelector").getInt(null);
                int background = themeClass.getField("key_actionBarDefault").getInt(null);
                cls.getMethod("setColors", int.class, int.class, int.class, int.class, int.class)
                    .invoke(view, line, active, unactive, selector, background);
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaPills", "createTabsView: caught Throwable", ignored);
            }
            try {
                cls.getMethod("setFillWidth", boolean.class).invoke(view, true);
            } catch (Throwable t) {
                try {
                    Field fillField = findField(cls, "fillWidth");
                    if (fillField == null) throw t;
                    fillField.setBoolean(view, true);
                } catch (Throwable t2) {
                    QuantaLog.e("PluginEngine", "pill tabs fillWidth failed", t2);
                }
            }
            applyGlassBackground(cls, view);
            ((View) view).setPadding(0, dp(7), 0, dp(7));
            if (((View) view).getVisibility() != View.VISIBLE) {
                ((View) view).setVisibility(View.VISIBLE);
                QuantaLog.i("PluginEngine", "pill tabs visibility restored after create");
            }
            return view;
        } catch (Throwable t) {
            QuantaLog.e("PluginEngine", "filter tabs view failed", t);
            return null;
        }
    }

    private static void setTabsBlurredBackground(Class<?> tabsClass, Object view, Object drawable) throws Exception {
        Class<?> drawableClass = drawable.getClass();
        if (blurredMethod != null && blurredDrawableClass == drawableClass) {
            blurredMethod.invoke(view, drawable);
            return;
        }
        Method best = null;
        for (Method candidate : tabsClass.getMethods()) {
            if (!candidate.getName().equals("setBlurredBackground")) continue;
            Class<?>[] params = candidate.getParameterTypes();
            if (params.length != 1 || !params[0].isAssignableFrom(drawableClass)) continue;
            if (best == null || best.getParameterTypes()[0].isAssignableFrom(params[0])) best = candidate;
        }
        if (best == null) {
            throw new NoSuchMethodException(tabsClass.getName() + ".setBlurredBackground " + drawableClass.getName());
        }
        blurredMethod = best;
        blurredDrawableClass = drawableClass;
        best.invoke(view, drawable);
    }

    // Capture-fed glass, same as View Reports / chat folders: drawable
    // from the fragment simpleGlass.factory whose render node
    // syncGlassCapture feeds with the page lists, topPanelTabs provider.
    // The old own-factory colour source captured nothing, so the pill
    // was flat colour with no blur.
    private static void applyGlassBackground(Class<?> tabsClass, Object view) {
        try {
            Object activity = activityRef.get();
            Field glassField = activity == null ? null
                : findField(activity.getClass(), "simpleGlass");
            Object glass = glassField == null ? null : glassField.get(activity);
            if (glass == null) {
                throw new IllegalStateException("no simpleGlass");
            }
            Field factoryField = findField(glass.getClass(), "factory");
            Object factory = factoryField == null ? null
                : factoryField.get(glass);
            if (factory == null) {
                throw new IllegalStateException("no glass factory");
            }
            Class<?> providerClass = Class.forName(
                "org.telegram.ui.Components.blur3.drawable.color.impl.BlurredBackgroundProviderImpl");
            Class<?> rpClass = Class.forName(
                "org.telegram.ui.ActionBar.Theme$ResourcesProvider");
            Object provider = providerClass.getMethod("topPanelTabs", rpClass)
                .invoke(null, new Object[]{null});
            Class<?> colorProviderClass = Class.forName(
                "org.telegram.ui.Components.blur3.drawable.color.BlurredBackgroundColorProvider");
            Object drawable = factory.getClass().getMethod("create",
                View.class, colorProviderClass)
                .invoke(factory, view, provider);
            drawable.getClass().getMethod("setRadius", float.class)
                .invoke(drawable, (float) dp(18));
            drawable.getClass().getMethod("setPadding", int.class)
                .invoke(drawable, dp(6.666f));
            setTabsBlurredBackground(tabsClass, view, drawable);
            QuantaLog.i("PluginEngine",
                "pill glass applied capture-fed");
        } catch (Throwable t) {
            if (t instanceof IllegalStateException
                    && String.valueOf(t.getMessage()).startsWith("no ")) {
                if (!pillGlassMissingLogged) {
                    pillGlassMissingLogged = true;
                    QuantaLog.i("PluginEngine",
                        "pill glass unavailable client, translucent fallback reason="
                            + t.getMessage());
                }
            } else {
                QuantaLog.w("PluginEngine",
                    "pill glass failed, translucent fallback", t);
            }
            GradientDrawable fallback = new GradientDrawable();
            fallback.setCornerRadius(dp(18));
            fallback.setColor(Theme.getColor(Theme.key_windowBackgroundWhite));
            fallback.setStroke(dp(1), Theme.getColor(Theme.key_divider));
            int inset = dp(6.666f);
            ((View) view).setBackground(new InsetDrawable(fallback, inset, inset, inset, inset));
        }
    }

    private static void populateTabs(Bar bar) {
        try {
            Object view = bar.tabsView;
            tabsCall(view, "removeTabs");
            for (Pill def : pillDefs) {
                tabsCall(view, "addTab", new Class<?>[]{int.class, int.class, CharSequence.class,
                    String.class, boolean.class, boolean.class, boolean.class},
                    def.id, def.id, def.base, null, false, false, false);
            }
            tabsCall(view, "finishAddingTabs", new Class<?>[]{boolean.class}, false);
            tabsCall(view, "selectTabWithId", new Class<?>[]{int.class, float.class},
                currentFilter, 1.0f);
            updateEditText(bar);
            updateResetVisibility(bar);
            fitTabsWidth(bar);
        } catch (Throwable t) {
            QuantaLog.e("PluginEngine", "populate tabs failed", t);
        }
    }

    private static TextView buildPillView(Context context, String text, float textSize, float hPadding) {
        TextView pill = new TextView(context);
        pill.setText(text);
        pill.setTextSize(TypedValue.COMPLEX_UNIT_DIP, textSize);
        pill.setTypeface(AndroidUtilities.bold());
        pill.setGravity(Gravity.CENTER);
        pill.setPadding(dp(hPadding), 0, dp(hPadding), 0);
        int margin = dp(4);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, dp(36));
        lp.setMargins(margin, 0, margin, 0);
        pill.setLayoutParams(lp);
        GradientDrawable drawable = new GradientDrawable();
        drawable.setCornerRadius(dp(18));
        pill.setBackground(drawable);
        return pill;
    }

    private static LinearLayout createEditResetPill(Context context, Bar bar) {
        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.HORIZONTAL);
        container.setGravity(Gravity.CENTER_VERTICAL);
        int margin = dp(4);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, dp(36));
        lp.setMargins(margin, 0, margin, 0);
        container.setLayoutParams(lp);
        GradientDrawable drawable = new GradientDrawable();
        drawable.setCornerRadius(dp(18));
        drawable.setStroke(dp(1), Theme.getColor(Theme.key_divider));
        drawable.setColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        container.setBackground(drawable);
        TextView editText = new TextView(context);
        editText.setText(str(QuantaStrings.FILTER_EDIT, "Edit"));
        editText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        editText.setTypeface(AndroidUtilities.bold());
        editText.setTextColor(themeColor("key_actionBarTabUnactiveText"));
        editText.setGravity(Gravity.CENTER);
        editText.setPadding(dp(12.5f), 0, dp(12.5f), 0);
        float editW = editText.getPaint().measureText(str(QuantaStrings.FILTER_EDIT, "Edit"));
        float doneW = editText.getPaint().measureText(str(QuantaStrings.FILTER_DONE, "Done"));
        editText.setMinWidth((int) Math.ceil(2 * dp(12.5f) + Math.max(editW, doneW)));
        editText.setLayoutParams(new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.MATCH_PARENT));
        editText.setOnClickListener(v -> toggleReorder(v));
        container.addView(editText);
        bar.editText = editText;
        LinearLayout resetHalf = new LinearLayout(context);
        resetHalf.setOrientation(LinearLayout.HORIZONTAL);
        resetHalf.setGravity(Gravity.CENTER_VERTICAL);
        resetHalf.setLayoutParams(new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.MATCH_PARENT));
        View divider = new View(context);
        divider.setBackgroundColor(Theme.getColor(Theme.key_divider));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
            dp(1), LinearLayout.LayoutParams.MATCH_PARENT);
        int dmargin = dp(7);
        dlp.setMargins(0, dmargin, 0, dmargin);
        divider.setLayoutParams(dlp);
        resetHalf.addView(divider);
        ImageView icon = new ImageView(context);
        icon.setImageResource(resId("drawable", "msg_reset_solar"));
        icon.setColorFilter(themeColor("key_actionBarTabUnactiveText"));
        icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        icon.setPadding(dp(8), 0, dp(12), 0);
        icon.setLayoutParams(new LinearLayout.LayoutParams(
            dp(36), LinearLayout.LayoutParams.MATCH_PARENT));
        resetHalf.addView(icon);
        resetHalf.setOnClickListener(v -> confirm(
            str(QuantaStrings.RESET_PILL_ORDER_TITLE, "Reset Pill Order"),
            str(QuantaStrings.RESET_PILL_ORDER_MESSAGE, "Restore the default pill order?"),
            str(QuantaStrings.RESET, "Reset"), QuantaPills::resetOrder));
        container.addView(resetHalf);
        bar.resetHalf = resetHalf;
        return container;
    }

    private static void updateEditText(Bar bar) {
        if (bar.editText == null) return;
        bar.editText.setText(reorderMode
            ? str(QuantaStrings.FILTER_DONE, "Done") : str(QuantaStrings.FILTER_EDIT, "Edit"));
        bar.editText.setTextColor(themeColor("key_actionBarTabUnactiveText"));
    }

    private static boolean isOrderCustom() {
        if (!deletedPills().isEmpty()) return true;
        List<Integer> defaults = new ArrayList<>();
        for (Pill pill : defaultPills()) defaults.add(pill.id);
        List<Integer> saved = pillOrder();
        if (saved.isEmpty()) return false;
        return !saved.equals(defaults);
    }

    private static void updateResetVisibility(Bar bar) {
        if (bar.resetHalf == null) return;
        bar.resetHalf.setVisibility(isOrderCustom() ? View.VISIBLE : View.GONE);
    }

    private static void onTabSelected(int id) {
        if (reorderMode) return;
        selectNow(id);
    }

    private static void selectNow(int filterId) {
        currentFilter = filterId;
        persistLast(filterId);
        syncFilter();
        if (pager != null && !searching()) {
            int index = pillIndex(filterId);
            if (index >= 0) {
                for (Bar bar : bars) {
                    tabsCall(bar.tabsView, "stopAnimatingIndicator");
                    if (bar.tabsView instanceof View) ((View) bar.tabsView).setEnabled(true);
                }
                if (pager.getCurrentPosition() != index) {
                    pagerTargetPosition = index;
                    pager.scrollToPosition(index);
                }
                updateCounts();
                return;
            }
        }
        updateStates();
        QuantaClient.post(handler, QuantaPills::refreshList);
    }

    private static int pillIndex(int filterId) {
        for (int i = 0; i < pillDefs.size(); i++) {
            if (pillDefs.get(i).id == filterId) return i;
        }
        return -1;
    }

    private static boolean searching() {
        try {
            Object activity = activity();
            if (activity == null) return false;
            Field field = findField(activity.getClass(), "searching");
            return field != null && field.getBoolean(activity);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static int pagerPage() {
        return pager == null || searching() ? 0 : pager.getCurrentPosition();
    }

    public static boolean pagerBack() {
        if (pager == null || searching() || reorderMode) return false;
        if (pager.getCurrentPosition() == 0) return false;
        pagerTargetPosition = 0;
        pager.scrollToPosition(0);
        return true;
    }

    private static void onTabLongPressed(int id, View anchor) {
        haptic(anchor);
        showMenu(id, anchor);
    }

    private static void onTabDeletePressed(int id) {
        deletePill(id);
    }

    private static void swapPillOrder(int fromId, int toId) {
        int from = -1;
        int to = -1;
        for (int i = 0; i < pillDefs.size(); i++) {
            if (pillDefs.get(i).id == fromId) from = i;
            if (pillDefs.get(i).id == toId) to = i;
        }
        if (from < 0 || to < 0 || from == to) return;
        Pill moved = pillDefs.remove(from);
        pillDefs.add(to, moved);
    }

    public static boolean isReorderMode() {
        return reorderMode;
    }

    public static boolean presetMenuOpen() {
        try {
            Context context = context();
            if (context == null || !com.quanta.core.QuantaDexLoader
                    .hasLoadedClass("settings.dex",
                        "com.quanta.others.QuantaPresets")) {
                return false;
            }
            Class<?> cls = com.quanta.core.QuantaDexLoader.loadClass(
                "settings.dex", "com.quanta.others.QuantaPresets",
                context.getClass().getClassLoader());
            return Boolean.TRUE.equals(
                cls.getMethod("isGlassMenuOpen").invoke(null));
        } catch (Throwable t) {
            QuantaLog.e("PluginEngine",
                "[presets] title menu open check failed", t);
            return false;
        }
    }

    public static boolean presetMenuBack(boolean invoked) {
        try {
            Context context = context();
            if (context == null || !com.quanta.core.QuantaDexLoader
                    .hasLoadedClass("settings.dex",
                        "com.quanta.others.QuantaPresets")) {
                return false;
            }
            Class<?> cls = com.quanta.core.QuantaDexLoader.loadClass(
                "settings.dex", "com.quanta.others.QuantaPresets",
                context.getClass().getClassLoader());
            return Boolean.TRUE.equals(cls.getMethod("handleGlassBack",
                boolean.class, String.class).invoke(null, invoked,
                    "[presets]"));
        } catch (Throwable t) {
            QuantaLog.e("PluginEngine",
                "[presets] title menu back failed invoked=" + invoked, t);
            return false;
        }
    }

    private static boolean detachNativeDrag(Object tabsView) {
        try {
            Object listView = tabsCall(tabsView, "getListView");
            if (listView == null) return false;
            Field listenersField = findField(listView.getClass(), "mOnItemTouchListeners");
            if (listenersField == null) return false;
            List listeners = (List) listenersField.get(listView);
            if (listeners == null) return false;
            for (Object listener : new ArrayList<>(listeners)) {
                Object helper = listener;
                if (listener.getClass().getName()
                        .equals("androidx.recyclerview.widget.ItemTouchHelper")) {
                    // fall through, helper is the listener itself
                } else if (listener.getClass().getName().startsWith(
                        "androidx.recyclerview.widget.ItemTouchHelper$")) {
                    Field thisField = findField(listener.getClass(), "this$0");
                    if (thisField == null) continue;
                    helper = thisField.get(listener);
                    if (helper == null) continue;
                } else {
                    continue;
                }
                Field callbackField = findField(helper.getClass(), "mCallback");
                if (callbackField == null) continue;
                Object callback = callbackField.get(helper);
                if (callback != null && callback.getClass().getName().contains("TouchHelperCallback")) {
                    listeners.remove(listener);
                    return true;
                }
            }
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaPills", "detachNativeDrag: caught Throwable", ignored);
        }
        QuantaLog.e("PluginEngine", "native pill drag detach failed, reorder will not start");
        return false;
    }

    private static void setTabsEditing(boolean editing) {
                for (Bar bar : bars) {
            if (bar.tabsView == null) continue;
                        if (!bar.nativeDragDetached) {
                QuantaLog.e("PluginEngine", "pill reorder skipped, native drag still attached");
                continue;
            }
            try {
                Class<?> cls = bar.tabsView.getClass();
                Field isEditingField = findField(cls, "isEditing");
                isEditingField.setBoolean(bar.tabsView, editing);
                Field animField = findField(cls, "editingForwardAnimation");
                if (animField != null) animField.setBoolean(bar.tabsView, true);
                Object listView = tabsCall(bar.tabsView, "getListView");
                if (listView instanceof RecyclerView) {
                    listView.getClass().getMethod("invalidateViews").invoke(listView);
                    ((RecyclerView) listView).invalidate();
                }
                Object adapter = findField(cls, "adapter").get(bar.tabsView);
                adapter.getClass().getMethod("notifyDataSetChanged").invoke(adapter);
                ((View) bar.tabsView).invalidate();
                if (!editing) {
                    Field orderField = findField(cls, "orderChanged");
                    if (orderField != null && orderField.getBoolean(bar.tabsView)) {
                        commitDragOrder(bar);
                        orderField.setBoolean(bar.tabsView, false);
                    }
                }
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaPills", "setTabsEditing: caught Throwable", t);
                try {
                    Field orderField = findField(bar.tabsView.getClass(), "orderChanged");
                    if (orderField != null) orderField.setBoolean(bar.tabsView, false);
                    tabsCall(bar.tabsView, "setIsEditing", new Class<?>[]{boolean.class}, editing);
                } catch (Throwable ignored) {
                    com.quanta.core.QuantaLog.e("QuantaPills", "setTabsEditing: caught Throwable", ignored);
                }
            }
        }
            }

    private static boolean isViewEditing(Bar bar) {
        try {
            Object editing = tabsCall(bar.tabsView, "isEditing");
            if (editing instanceof Boolean) return (Boolean) editing;
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaPills", "isViewEditing: caught Throwable", ignored);
        }
        return reorderMode;
    }


    private static void setDraggingTag(View view, boolean dragging) {
        try {
            int key = Class.forName("org.telegram.messenger.R$id").getField("dragging").getInt(null);
            view.setTag(key, dragging ? Boolean.TRUE : null);
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaPills", "setDraggingTag: caught Throwable", ignored);
        }
    }

    private static int tabId(Object tab) {
        try {
            return findField(tab.getClass(), "id").getInt(tab);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaPills", "tabId: caught Throwable", t);
            return -1;
        }
    }

    private static void swapSparse(Object sparse, int a, int b) {
        try {
            SparseIntArray array = (SparseIntArray) sparse;
            int tmp = array.get(a);
            array.put(a, array.get(b));
            array.put(b, tmp);
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaPills", "swapSparse: caught Throwable", ignored);
        }
    }

    private static int holderTabId(RecyclerView.ViewHolder holder) {
        try {
            return (Integer) holder.itemView.getClass().getMethod("getId")
                .invoke(holder.itemView);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaPills", "holderTabId: caught Throwable", t);
            return -1;
        }
    }

    private static int tabIndex(Object tabsView, int id) {
        try {
            List tabs = (List) findField(tabsView.getClass(), "tabs").get(tabsView);
            for (int i = 0; i < tabs.size(); i++) {
                if (tabId(tabs.get(i)) == id) return i;
            }
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaPills", "tabIndex: caught Throwable", ignored);
        }
        return -1;
    }

    private static boolean swapElements(Object tabsView, int fromIndex, int toIndex) {
                try {
            Class<?> cls = tabsView.getClass();
            List tabs = (List) findField(cls, "tabs").get(tabsView);
            int count = tabs.size();
            if (fromIndex < 0 || toIndex < 0 || fromIndex >= count || toIndex >= count) return false;
            Object tab1 = tabs.get(fromIndex);
            Object tab2 = tabs.get(toIndex);
            SparseIntArray stableIds = (SparseIntArray) findField(cls, "positionToStableId").get(tabsView);
            int fromStableId = stableIds.get(fromIndex);
            int toStableId = stableIds.get(toIndex);
            stableIds.put(fromIndex, toStableId);
            stableIds.put(toIndex, fromStableId);
            swapSparse(findField(cls, "positionToId").get(tabsView), fromIndex, toIndex);
            if (tabsDelegate != null) {
                try {
                    Class<?> iface = Class.forName(
                        "org.telegram.ui.Components.FilterTabsView$FilterTabsViewDelegate");
                    iface.getMethod("onPageReorder", int.class, int.class)
                        .invoke(tabsDelegate, tabId(tab2), tabId(tab1));
                } catch (Throwable ignored) {
                    com.quanta.core.QuantaLog.e("QuantaPills", "swapElements: caught Throwable", ignored);
                }
            }
            Field currentField = findField(cls, "currentPosition");
            Field selectedField = findField(cls, "selectedTabId");
            Field prevPosField = findField(cls, "previousPosition");
            Field prevIdField = findField(cls, "previousId");
            int current = currentField.getInt(tabsView);
            if (current == fromIndex) {
                currentField.setInt(tabsView, toIndex);
                selectedField.setInt(tabsView, tabId(tab1));
            } else if (current == toIndex) {
                currentField.setInt(tabsView, fromIndex);
                selectedField.setInt(tabsView, tabId(tab2));
            }
            int prev = prevPosField.getInt(tabsView);
            if (prev == fromIndex) {
                prevPosField.setInt(tabsView, toIndex);
                prevIdField.setInt(tabsView, tabId(tab1));
            } else if (prev == toIndex) {
                prevPosField.setInt(tabsView, fromIndex);
                prevIdField.setInt(tabsView, tabId(tab2));
            }
            tabs.set(fromIndex, tab2);
            tabs.set(toIndex, tab1);
            Method widths = cls.getDeclaredMethod("updateTabsWidths");
            widths.setAccessible(true);
            widths.invoke(tabsView);
            Field orderField = findField(cls, "orderChanged");
            if (orderField != null) orderField.setBoolean(tabsView, true);
            Object listView = tabsCall(tabsView, "getListView");
            Object itemAnimator = findField(cls, "itemAnimator").get(tabsView);
            if (listView != null && itemAnimator != null) {
                Class<?> animatorClass = Class.forName(
                    "androidx.recyclerview.widget.RecyclerView$ItemAnimator");
                listView.getClass().getMethod("setItemAnimator", animatorClass)
                    .invoke(listView, itemAnimator);
            }
            Object adapter = findField(cls, "adapter").get(tabsView);
            adapter.getClass().getMethod("notifyItemMoved", int.class, int.class)
                .invoke(adapter, fromIndex, toIndex);
                        return true;
        } catch (Throwable t) {
            QuantaLog.e("PluginEngine", "pill swapElements failed " + fromIndex + " -> " + toIndex, t);
            QuantaLog.flush();
            return false;
        }
    }

    private static void commitDragOrder(Bar bar) {
        try {
            List tabs = (List) findField(bar.tabsView.getClass(), "tabs").get(bar.tabsView);
            List<Pill> reordered = new ArrayList<>();
            for (Object tab : tabs) {
                int id = tabId(tab);
                for (Pill pill : pillDefs) {
                    if (pill.id == id) {
                        reordered.add(pill);
                        break;
                    }
                }
            }
            if (reordered.size() != pillDefs.size()) return;
            pillDefs.clear();
            pillDefs.addAll(reordered);
            saveOrder();
            for (Bar other : bars) {
                if (other == bar) continue;
                populateTabs(other);
            }
            updateStates();
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaPills", "commitDragOrder: caught Throwable", ignored);
        }
    }

    private static class TouchHelperCallback extends ItemTouchHelper.Callback {
        private final Bar bar;
        private boolean dragDirty;
        private int draggedPos = -1;

        @Override
        public void onChildDraw(Canvas canvas, RecyclerView recyclerView,
                                RecyclerView.ViewHolder viewHolder, float dX, float dY,
                                int actionState, boolean isCurrentlyActive) {
            try {
            if (actionState == ItemTouchHelper.ACTION_STATE_DRAG && viewHolder != null) {
                                View view = viewHolder.itemView;
                view.setTranslationX(dX);
                view.setTranslationY(dY);
                if (bar.scroll != null) {
                    int visibleLeft = view.getLeft() - bar.scroll.getScrollX();
                    int visibleRight = view.getRight() - bar.scroll.getScrollX();
                    if (visibleLeft < dp(48)) bar.scroll.scrollBy(-dp(16), 0);
                    else if (visibleRight > bar.scroll.getWidth() - dp(48)) {
                        bar.scroll.scrollBy(dp(16), 0);
                    }
                }
            } else {
                super.onChildDraw(canvas, recyclerView, viewHolder, dX, dY,
                    actionState, isCurrentlyActive);
            }
            } catch (Throwable t) {
                QuantaLog.e("PluginEngine", "pill diag onChildDraw failed", t);
                QuantaLog.flush();
            }
        }

        TouchHelperCallback(Bar bar) {
            this.bar = bar;
        }

        @Override
        public RecyclerView.ViewHolder chooseDropTarget(RecyclerView.ViewHolder selected,
                                                        java.util.List<RecyclerView.ViewHolder> dropTargets,
                                                        int curX, int curY) {
            try {
            int selectedPos = draggedPos;
            if (selectedPos < 0) selectedPos = tabIndex(bar.tabsView, holderTabId(selected));
            int candidateCount = dropTargets == null ? 0 : dropTargets.size();
            StringBuilder targetPosList = new StringBuilder();
            int[] targetPositions = new int[candidateCount];
            for (int i = 0; i < candidateCount; i++) {
                targetPositions[i] = tabIndex(bar.tabsView, holderTabId(dropTargets.get(i)));
                if (i > 0) targetPosList.append(",");
                targetPosList.append(targetPositions[i]);
            }
                        if (selectedPos < 0) {
                                return null;
            }
            int selectedCenterX = curX + selected.itemView.getWidth() / 2;
            int selectedCenterY = curY + selected.itemView.getHeight() / 2;
            RecyclerView.ViewHolder winner = null;
            int winnerScore = Integer.MAX_VALUE;
            for (int i = 0; i < candidateCount; i++) {
                RecyclerView.ViewHolder target = dropTargets.get(i);
                int targetPos = targetPositions[i];
                if (targetPos < 0 || Math.abs(targetPos - selectedPos) != 1) continue;
                View view = target.itemView;
                int centerX = (view.getLeft() + view.getRight()) / 2;
                int centerY = (view.getTop() + view.getBottom()) / 2;
                int dx = selectedCenterX - centerX;
                int dy = selectedCenterY - centerY;
                int score = dx * dx + dy * dy;
                if (score < winnerScore) {
                    winnerScore = score;
                    winner = target;
                }
            }
            if (winner != null) {
                            } else {
                            }
            return winner;
            } catch (Throwable t) {
                QuantaLog.e("PluginEngine", "pill diag chooseDropTarget failed", t);
                QuantaLog.flush();
                return null;
            }
        }

        @Override
        public boolean isLongPressDragEnabled() {
            return isViewEditing(bar);
        }

        @Override
        public int getMovementFlags(RecyclerView recyclerView, RecyclerView.ViewHolder viewHolder) {
            try {
            if (!isViewEditing(bar)) return makeMovementFlags(0, 0);
            int position = tabIndex(bar.tabsView, holderTabId(viewHolder));
            if (position <= 0 || position >= pillDefs.size()) return makeMovementFlags(0, 0);
            return makeMovementFlags(ItemTouchHelper.LEFT | ItemTouchHelper.RIGHT, 0);
            } catch (Throwable t) {
                QuantaLog.e("PluginEngine", "pill diag getMovementFlags failed", t);
                QuantaLog.flush();
                return makeMovementFlags(0, 0);
            }
        }

        @Override
        public boolean onMove(RecyclerView recyclerView, RecyclerView.ViewHolder source,
                              RecyclerView.ViewHolder target) {
            try {
            int from = draggedPos >= 0 ? draggedPos
                : tabIndex(bar.tabsView, holderTabId(source));
            int to = tabIndex(bar.tabsView, holderTabId(target));
                        if (from <= 0 || to <= 0 || from >= pillDefs.size() || to >= pillDefs.size()) return false;
            if (Math.abs(from - to) != 1) return false;
            if (swapElements(bar.tabsView, from, to)) {
                dragDirty = true;
                draggedPos = to;
                return true;
            }
            QuantaLog.e("PluginEngine", "pill swap failed " + from + " -> " + to);
            QuantaLog.flush();
            return false;
            } catch (Throwable t) {
                QuantaLog.e("PluginEngine", "pill diag onMove failed", t);
                QuantaLog.flush();
                return false;
            }
        }

        @Override
        public void onSelectedChanged(RecyclerView.ViewHolder viewHolder, int actionState) {
            bar.dragActive = actionState == ItemTouchHelper.ACTION_STATE_DRAG;
                        try {
            if (actionState != ItemTouchHelper.ACTION_STATE_IDLE) {
                try {
                    Object listView = tabsCall(bar.tabsView, "getListView");
                    if (listView != null) {
                        listView.getClass().getMethod("cancelClickRunnables", boolean.class)
                            .invoke(listView, false);
                    }
                } catch (Throwable ignored) {
                    com.quanta.core.QuantaLog.e("QuantaPills", "onSelectedChanged: caught Throwable", ignored);
                }
                if (viewHolder != null) {
                    draggedPos = tabIndex(bar.tabsView, holderTabId(viewHolder));
                    viewHolder.itemView.setPressed(true);
                    try {
                        Field keyField = findField(bar.tabsView.getClass(), "backgroundColorKey");
                        Object provider = findField(bar.tabsView.getClass(), "resourcesProvider")
                            .get(bar.tabsView);
                        if (keyField != null) {
                            Class<?> bindClass = Class.forName("org.telegram.ui.ActionBar.ThemeBind");
                            Class<?> rpClass = Class.forName(
                                "org.telegram.ui.ActionBar.Theme$ResourcesProvider");
                            bindClass.getMethod("backgroundColor", View.class, int.class, rpClass)
                                .invoke(null, viewHolder.itemView, keyField.getInt(bar.tabsView), provider);
                        }
                    } catch (Throwable ignored) {
                        com.quanta.core.QuantaLog.e("QuantaPills", "onSelectedChanged: caught Throwable", ignored);
                    }
                }
            } else {
                draggedPos = -1;
            }
            super.onSelectedChanged(viewHolder, actionState);
            if (viewHolder != null) {
                setDraggingTag(viewHolder.itemView, actionState == ItemTouchHelper.ACTION_STATE_DRAG);
            }
            } catch (Throwable t) {
                QuantaLog.e("PluginEngine", "pill diag selectedChanged failed state=" + actionState, t);
                QuantaLog.flush();
            }
        }

        @Override
        public void onSwiped(RecyclerView.ViewHolder viewHolder, int direction) {
        }

        @Override
        public void clearView(RecyclerView recyclerView, RecyclerView.ViewHolder viewHolder) {
                        try {
            super.clearView(recyclerView, viewHolder);
            draggedPos = -1;
            if (viewHolder != null) {
                viewHolder.itemView.setPressed(false);
                viewHolder.itemView.setBackground(null);
                setDraggingTag(viewHolder.itemView, false);
            }
            if (!dragDirty) return;
            dragDirty = false;
            commitDragOrder(bar);
            } catch (Throwable t) {
                QuantaLog.e("PluginEngine", "pill diag clearView failed", t);
                QuantaLog.flush();
            }
        }
    }

    private static void attachDrag(Bar bar) {
        try {
            Object listView = tabsCall(bar.tabsView, "getListView");
            if (!(listView instanceof RecyclerView)) return;
            TouchHelperCallback callback = new TouchHelperCallback(bar);
            ItemTouchHelper helper = new ItemTouchHelper(callback);
            helper.attachToRecyclerView((RecyclerView) listView);
            bar.dragCallback = callback;
            bar.dragHelper = helper;
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaPills", "attachDrag: caught Throwable", ignored);
        }
    }

    public static void attach(Object activity, Context context) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            QuantaLog.i("PluginEngine", "pill attach queued main thread="
                + Thread.currentThread().getName());
            QuantaClient.post(handler, () -> attach(activity, context));
            return;
        }
        try {
            if (activity == null || context == null) return;
            QuantaConfig.load(context.getApplicationContext());
            cleanupRollbacks();
            countsAt = 0;
            updateCounts();
            Bar bar = listBar();
            if (bar != null && bar.tabsView != null && !pillDefs.isEmpty() && contextRef.get() == context) {
                activityRef = new WeakReference<>(activity);
                currentFilter = openingFilter();
                persistLast(currentFilter);
                syncFilter();
                if (floatBar() == null) {
                    Bar floating = buildBar(context);
                    if (floating != null) bars.add(floating);
                }
                updateStates();
                installPager(activity, context);
                if (pager != null && pager.getCurrentPosition() != pillIndex(currentFilter)) {
                    pager.setPosition(Math.max(0, pillIndex(currentFilter)));
                    syncPagerTabs();
                }
                syncPresetTitle();
                QuantaLog.i("PluginEngine",
                    "[presets] plugin list attach refresh pages="
                        + pageLists.size());
                schedulePageRefresh();
                return;
            }
            clearViews();
            activityRef = new WeakReference<>(activity);
            contextRef = new WeakReference<>(context);
            pillDefs.clear();
            pillDefs.addAll(orderedPills());
            currentFilter = openingFilter();
            persistLast(currentFilter);
            syncFilter();
            Bar list = buildBar(context);
            if (list != null) bars.add(list);
            Bar floating = buildBar(context);
            if (floating != null) bars.add(floating);
            updateCounts();
            updateStates();
            installPager(activity, context);
            syncPresetTitle();
            QuantaLog.i("PluginEngine", "filter pills added layout=2375");
        } catch (Throwable t) {
            QuantaLog.e("PluginEngine", "failed to add filter pills", t);
        }
    }

    private static Object listViewOf(Object activity) {
        try {
            Field listField = findField(activity.getClass(), "listView");
            if (listField == null) return null;
            return listField.get(activity);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaPills", "listViewOf: caught Throwable", t);
            return null;
        }
    }

    private static boolean installPager(Object activity, Context context) {
        try {
            Object listView = listViewOf(activity);
            if (!(listView instanceof View)) return false;
            Field fragmentField = findField(activity.getClass(), "fragmentView");
            Object fragmentView = fragmentField == null ? null : fragmentField.get(activity);
            if (!(fragmentView instanceof ViewGroup)) return false;
            ViewGroup content = (ViewGroup) fragmentView;
            Bar bar = listBar();
            Bar floating = floatBar();
            if (bar == null || bar.wrap == null || floating == null || floating.wrap == null) {
                return false;
            }
            listViewRef = new WeakReference<>(listView);
            pagerTopPad = ((View) listView).getPaddingTop();
            if (pager == null) {
                pager = newPager(context);
                rebuildPagerAdapter();
            } else if (pager.getParent() != content) {
                rebuildPager();
            }
            if (pager.getParent() != content) {
                if (pager.getParent() instanceof ViewGroup) {
                    ((ViewGroup) pager.getParent()).removeView(pager);
                }
                int index = content.indexOfChild((View) listView);
                content.addView(pager, index >= 0 ? index + 1 : content.getChildCount(),
                    new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT));
            }
            if (headerView == null) {
                headerView = buildHeader(context);
            }
            for (Bar pillBar : bars) {
                if (pillBar.tabsView instanceof View
                        && ((View) pillBar.tabsView).getVisibility() != View.VISIBLE) {
                    ((View) pillBar.tabsView).setVisibility(View.VISIBLE);
                    QuantaLog.i("PluginEngine", "pill tabs visibility restored on install");
                }
                if (pillBar.wrap.getParent() != content) {
                    if (pillBar.wrap.getParent() instanceof ViewGroup) {
                        ((ViewGroup) pillBar.wrap.getParent()).removeView(pillBar.wrap);
                    }
                    FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.WRAP_CONTENT);
                    lp.gravity = Gravity.TOP;
                    lp.leftMargin = dp(12);
                    lp.rightMargin = dp(12);
                    lp.topMargin = pagerTopPad + dp(72);
                    content.addView(pillBar.wrap, lp);
                }
            }
            if (headerView.getParent() != content) {
                if (headerView.getParent() instanceof ViewGroup) {
                    ((ViewGroup) headerView.getParent()).removeView(headerView);
                }
                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT);
                lp.gravity = Gravity.TOP;
                lp.topMargin = pagerTopPad;
                content.addView(headerView, lp);
            }
            syncHeaderLayering();
            syncFloatingBar();
            syncSearchMode();
            syncGlassCapture(activity, content);
            warmNeighbors(pager.getCurrentPosition());
            return true;
        } catch (Throwable t) {
            QuantaLog.e("PluginEngine", "failed to install pill pager", t);
            pager = null;
            return false;
        }
    }

    private static void captureGlassList(View list, Canvas canvas, RectF position,
                                         ViewGroup content) throws Exception {
        if (list == null || list.getVisibility() != View.VISIBLE) return;
        Class<?> captureClass = Class.forName(
            "org.telegram.ui.Components.blur3.capture.IBlur3Capture");
        Class.forName("org.telegram.ui.Components.blur3.utils.Blur3Utils")
            .getMethod("captureRelativeParent", captureClass, Canvas.class,
                RectF.class, View.class, ViewGroup.class)
            .invoke(null, list, canvas, position, list, content);
    }

    private static void syncGlassCapture(Object activity, ViewGroup content) {
        try {
            Field glassField = findField(activity.getClass(), "simpleGlass");
            Object glass = glassField == null ? null : glassField.get(activity);
            if (glass == null) {
                QuantaLog.i("PluginEngine", "pill glass capture skipped, no simpleGlass");
                return;
            }
            if (glassCaptureFor.get() != activity) {
                WeakReference<ViewGroup> contentRef = new WeakReference<>(content);
                Class<?> captureClass = Class.forName(
                    "org.telegram.ui.Components.blur3.capture.IBlur3Capture");
                Object capture = Proxy.newProxyInstance(captureClass.getClassLoader(),
                    new Class<?>[]{captureClass}, (proxy, method, args) -> {
                        Object objectResult = com.quanta.core.QuantaClient.proxyObjectMethod(proxy, method, args);
                        if (objectResult != com.quanta.core.QuantaClient.proxyUnhandled) return objectResult;
                        if (!"capture".equals(method.getName())) return com.quanta.core.QuantaClient.proxyDefault(method);
                        ViewGroup root = contentRef.get();
                        if (root == null) return com.quanta.core.QuantaClient.proxyDefault(method);
                        Canvas canvas = (Canvas) args[0];
                        RectF position = (RectF) args[1];
                        canvas.drawColor(themeColor(
                            "key_windowBackgroundGray"));
                        if (pager != null && pager.getParent() == root
                                && pager.getVisibility() == View.VISIBLE) {
                            captureGlassList(switchList, canvas, position, root);
                            for (UniversalRecyclerView list : pageLists.values()) {
                                captureGlassList(list, canvas, position, root);
                            }
                        } else {
                            Object client = listViewRef.get();
                            if (client instanceof View) {
                                captureGlassList((View) client, canvas, position, root);
                            }
                        }
                        return com.quanta.core.QuantaClient.proxyDefault(method);
                    });
                glass.getClass().getMethod("setCapture", captureClass).invoke(glass, capture);
                glass.getClass().getMethod("setClipView", View.class).invoke(glass, content);
                glassCaptureFor = new WeakReference<>(activity);
                QuantaLog.i("PluginEngine", "pill glass capture registered");
            }
            Field engineField = findField(activity.getClass(), "glassEngine");
            Object engine = engineField == null ? null : engineField.get(activity);
            if (engine == null) return;
            List<View> scrolled = new ArrayList<>();
            if (pager != null) scrolled.add(pager);
            if (switchList != null) scrolled.add(switchList);
            scrolled.addAll(pageLists.values());
            for (View view : scrolled) {
                if (!glassScrolledViews.add(view)) continue;
                for (Method method : engine.getClass().getMethods()) {
                    if (method.getName().equals("addScrolledView")
                            && method.getParameterTypes().length == 1
                            && method.getParameterTypes()[0].isAssignableFrom(view.getClass())) {
                        method.invoke(engine, view);
                        break;
                    }
                }
            }
        } catch (Throwable t) {
            QuantaLog.w("PluginEngine", "pill glass capture failed", t);
        }
    }

    private static void syncHeaderLayering() {
        Bar fixed = listBar();
        Bar floating = floatBar();
        Object activity = activity();
        if (activity == null || pager == null || headerView == null
                || fixed == null || fixed.wrap == null
                || floating == null || floating.wrap == null
                || !(headerView.getParent() instanceof ViewGroup)) return;
        ViewGroup content = (ViewGroup) headerView.getParent();
        View boundary = null;
        String boundaryName = "none";
        for (String name : new String[]{"headerFadeView", "pinnedHeader",
                "actionBar", "simpleActionBar"}) {
            try {
                Field field = findField(activity.getClass(), name);
                Object value = field == null ? null : field.get(activity);
                if (value instanceof View && ((View) value).getParent() == content
                        && (boundary == null || content.indexOfChild((View) value)
                            < content.indexOfChild(boundary))) {
                    boundary = (View) value;
                    boundaryName = name;
                }
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaPills",
                    "syncHeaderLayering: caught Throwable", ignored);
            }
        }
        View[] ordered = {pager, fixed.wrap, headerView, floating.wrap};
        for (View view : ordered) {
            view.setElevation(0f);
            view.setTranslationZ(0f);
        }
        boolean orderedOk = true;
        for (int i = 1; i < ordered.length; i++) {
            orderedOk &= content.indexOfChild(ordered[i - 1])
                < content.indexOfChild(ordered[i]);
        }
        if (boundary != null) {
            orderedOk &= content.indexOfChild(floating.wrap)
                < content.indexOfChild(boundary);
        }
        if (!orderedOk) {
            ViewGroup.LayoutParams[] params =
                new ViewGroup.LayoutParams[ordered.length];
            for (int i = 0; i < ordered.length; i++) {
                params[i] = ordered[i].getLayoutParams();
                if (ordered[i].getParent() instanceof ViewGroup) {
                    ((ViewGroup) ordered[i].getParent()).removeView(ordered[i]);
                }
            }
            int insert = boundary != null && boundary.getParent() == content
                ? content.indexOfChild(boundary) : content.getChildCount();
            for (int i = 0; i < ordered.length; i++) {
                content.addView(ordered[i], insert++, params[i]);
            }
        }
        String signature = boundaryName + ":" + content.indexOfChild(pager)
            + "," + content.indexOfChild(fixed.wrap)
            + "," + content.indexOfChild(headerView)
            + "," + content.indexOfChild(floating.wrap)
            + "," + (boundary == null ? -1 : content.indexOfChild(boundary));
        if (!signature.equals(headerLayerSignature)) {
            headerLayerSignature = signature;
            QuantaLog.i("PluginEngine", "pill header layering boundary="
                + boundaryName + " order=" + signature.substring(
                    boundaryName.length() + 1) + " elevation=0");
        }
    }

    private static boolean engineOn() {
        try {
            Class<?> cls = Class.forName("com.exteragram.messenger.ExteraConfig");
            return Boolean.TRUE.equals(
                cls.getMethod("getPluginsEngine").invoke(null));
        } catch (Throwable ignored) {
            return true;
        }
    }

    private static String switchLabel() {
        if (switchText != null) return switchText;
        try {
            int id = resId("string", "EnablePluginsEngine");
            if (id != 0) {
                Object text = Class.forName("org.telegram.messenger.LocaleController")
                    .getMethod("getString", int.class).invoke(null, id);
                if (text != null) return text.toString();
            }
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaPills", "switchLabel: caught Throwable", ignored);
        }
        return "Enable Plugins Engine";
    }

    private static LinearLayout buildHeader(Context context) {
        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setBackground(new ColorDrawable() {
            @Override
            public void draw(Canvas canvas) {
                setColor(themeColor("key_windowBackgroundGray"));
                super.draw(canvas);
            }
        });
        switchList = new UniversalRecyclerView((BaseFragment) activity(),
            new Utilities.Callback2<ArrayList<UItem>, UniversalAdapter>() {
                @Override
                public void run(ArrayList<UItem> items, UniversalAdapter adapter) {
                    items.add(UItem.asRippleCheck(0, switchLabel()).setChecked(engineOn()));
                }
            },
            new Utilities.Callback5<UItem, View, Integer, Float, Float>() {
                @Override
                public void run(UItem item, View view, Integer pos, Float x, Float y) {
                    clientCall("onClick", new Class<?>[]{UItem.class, View.class,
                        int.class, float.class, float.class}, item, view, pos, x, y);
                }
            },
            new Utilities.Callback5Return<UItem, View, Integer, Float, Float, Boolean>() {
                @Override
                public Boolean run(UItem item, View view, Integer pos, Float x, Float y) {
                    return false;
                }
            });
        switchList.setSections();
        switchList.adapter.setApplyBackground(false);
        switchList.setClipToPadding(false);
        switchList.setOverScrollMode(View.OVER_SCROLL_NEVER);
        switchList.setMinimumHeight(dp(56));
        header.addView(switchList, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT));
        header.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (b - t != ob - ot) syncFloatingBar();
        });
        return header;
    }

    private static void syncFloatingBar() {
        Bar bar = listBar();
        if (bar == null || bar.wrap == null || headerView == null) return;
        int headerHeight = headerView.getHeight();
        if (headerHeight <= 0) headerHeight = dp(72);
        int top = pagerTopPad + headerHeight;
        for (Bar pillBar : bars) {
            if (pillBar.wrap != null
                    && pillBar.wrap.getLayoutParams() instanceof FrameLayout.LayoutParams) {
                FrameLayout.LayoutParams lp =
                    (FrameLayout.LayoutParams) pillBar.wrap.getLayoutParams();
                if (lp.topMargin != top) {
                    lp.topMargin = top;
                    pillBar.wrap.setLayoutParams(lp);
                }
            }
        }
        int barHeight = bar.wrap.getHeight();
        if (barHeight <= 0) barHeight = dp(58);
        int pageTop = top + barHeight + dp(3);
        Object listView = listViewRef.get();
        int bottom = listView instanceof View ? ((View) listView).getPaddingBottom() : 0;
        for (UniversalRecyclerView list : pageLists.values()) {
            if (list.getPaddingTop() != pageTop) {
                list.setPadding(0, pageTop, 0, bottom);
            }
        }
        for (Bar pillBar : bars) {
            if (pillBar.wrap != null && pillBar.wrap.getVisibility() == View.VISIBLE
                    && pillBar.scroll != null && pillBar.scroll.getWidth() > 0) {
                fitTabsWidth(pillBar);
            }
        }
        updateFloatingNow();
    }

    private static boolean pageScrolled(int position) {
        UniversalRecyclerView list = pageLists.get(position);
        return list != null && list.canScrollVertically(-1);
    }

    private static void updateFloating() {
        if (floatingUpdatePending) return;
        floatingUpdatePending = true;
        QuantaClient.post(handler, () -> {
            floatingUpdatePending = false;
            updateFloatingNow();
        });
    }

    private static void syncFloatingScroll(boolean show) {
        Bar fixed = listBar();
        Bar floating = floatBar();
        if (fixed == null || floating == null
                || fixed.scroll == null || floating.scroll == null) return;
        Bar from = show ? fixed : floating;
        Bar to = show ? floating : fixed;
        to.scroll.scrollTo(from.scroll.getScrollX(), 0);
        int index = pillIndex(currentFilter);
        float pos = pager == null ? index : pager.getPositionAnimated();
        if (index >= 0 && pos == Math.floor(pos)) syncBarScroll(to, index, index, 0f);
    }

    private static void updateFloatingNow() {
        Bar fixed = listBar();
        Bar floating = floatBar();
        if (fixed == null || fixed.wrap == null || floating == null || floating.wrap == null) return;
        barsClientMode = pager == null || clientMode();
        if (barsClientMode) {
            floatingShown = false;
            floatingAnimator.setValue(false, false);
            fixed.wrap.setVisibility(View.GONE);
            floating.wrap.setVisibility(View.GONE);
            return;
        }
        floatingShown = false;
        floatingAnimator.setValue(false, false);
        fixed.wrap.setAlpha(1f);
        fixed.wrap.setVisibility(View.VISIBLE);
        floating.wrap.setVisibility(View.GONE);
        applyHeaderScroll();
    }

    private static int headerOffscreen() {
        Bar bar = listBar();
        int headerHeight = headerView.getHeight();
        if (headerHeight <= 0) headerHeight = dp(72);
        int barHeight = bar == null || bar.wrap == null ? dp(58) : bar.wrap.getHeight();
        if (barHeight <= 0) barHeight = dp(58);
        return pagerTopPad + headerHeight + barHeight + dp(3);
    }

    private static int headerShift(int position, int offscreen) {
        UniversalRecyclerView list = pageLists.get(position);
        if (list == null || !list.canScrollVertically(-1)) return 0;
        View child = list.getChildCount() == 0 ? null : list.getChildAt(0);
        int shift = child == null ? offscreen : list.getPaddingTop() - child.getTop();
        return Math.min(Math.max(shift, 0), offscreen);
    }

    private static void applyHeaderShift(int shift, int offscreen) {
        float prev = headerView.getTranslationY();
        if ((shift == 0 && prev != 0) || (shift == offscreen && prev != -offscreen)) {
            QuantaLog.i("PluginEngine", "pill header scroll sync shift=" + shift
                + " offscreen=" + offscreen);
        }
        headerView.setTranslationY(-shift);
        for (Bar pillBar : bars) {
            if (pillBar.wrap != null) pillBar.wrap.setTranslationY(-shift);
        }
    }

    private static boolean applyHeaderScroll() {
        if (pager == null || headerView == null) return false;
        int source = pager.getCurrentPosition();
        float pos = pager.getPositionAnimated();
        int target = pagerTargetPosition;
        if (target < 0 || target == source) {
            target = pos > source ? source + 1 : pos < source ? source - 1 : source;
        }
        target = Math.max(target, 0);
        if (!pillDefs.isEmpty()) {
            target = Math.min(target, pillDefs.size() - 1);
        }
        float progress = target == source ? 0f
            : Math.min(1f, Math.abs(pos - source) / Math.abs(target - source));
        boolean transitioning = target != source
            && (pager.isManualScrolling() || (progress > 0f && progress < 1f));
        int offscreen = headerOffscreen();
        if (!transitioning) {
            applyHeaderShift(headerShift(source, offscreen), offscreen);
            return false;
        }
        int shiftFrom = headerShift(source, offscreen);
        int shiftTo = headerShift(target, offscreen);
        if (!headerSwipeActive) {
            headerSwipeActive = true;
            QuantaLog.i("PluginEngine", "pill header swipe sync from=" + source
                + " to=" + target + " shiftFrom=" + shiftFrom + " shiftTo=" + shiftTo);
        }
        applyHeaderShift(Math.round(shiftFrom + (shiftTo - shiftFrom) * progress),
            offscreen);
        return true;
    }

    private static void applyHeaderScroll(int position) {
        if (pager == null || headerView == null) return;
        int offscreen = headerOffscreen();
        applyHeaderShift(headerShift(position, offscreen), offscreen);
    }

    private static void stripSwitch(List<Object> items) {
        for (int i = items.size() - 1; i >= 0; i--) {
            Object item = items.get(i);
            try {
                Field typeField = findField(item.getClass(), "viewType");
                if (typeField != null && typeField.getInt(item) == 9) {
                    Field textField = findField(item.getClass(), "text");
                    Object text = textField == null ? null : textField.get(item);
                    if (text != null) switchText = text.toString();
                    items.remove(i);
                }
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaPills", "stripSwitch: caught Throwable", ignored);
            }
        }
    }

    private static ViewPagerFixed newPager(Context context) {
        return new ViewPagerFixed(context) {
            @Override
            public void onTabAnimationUpdate(boolean manual) {
                syncPagerTabs();
            }

            @Override
            protected boolean canScroll(MotionEvent e) {
                return !reorderMode && !clientMode();
            }

            @Override
            protected boolean canScrollBackward(MotionEvent e) {
                return canScroll(e);
            }

            @Override
            protected void onScrollEnd() {
                commitPagerPage();
                warmNeighbors(getCurrentPosition());
            }
        };
    }

    private static void rebuildPager() {
        if (pager == null) return;
        try {
            ViewGroup parent = pager.getParent() instanceof ViewGroup
                ? (ViewGroup) pager.getParent() : null;
            int index = parent == null ? -1 : parent.indexOfChild(pager);
            ViewGroup.LayoutParams lp = pager.getLayoutParams();
            if (parent != null) parent.removeView(pager);
            pager = newPager(context());
            rebuildPagerAdapter();
            if (parent != null) {
                parent.addView(pager, index >= 0 ? index : parent.getChildCount(), lp);
            }
            syncSearchMode();
            syncPagerTabs();
            warmNeighbors(pager.getCurrentPosition());
        } catch (Throwable t) {
            QuantaLog.e("PluginEngine", "failed to rebuild pill pager", t);
        }
    }

    private static void rebuildPagerAdapter() {
        pageLists.clear();
        dirtyPages.clear();
        int index = pillIndex(currentFilter);
        pager.currentPosition = index >= 0 ? index : 0;
        pager.setAdapter(new ViewPagerFixed.Adapter() {
            @Override
            public int getItemCount() {
                return pillDefs.size();
            }

            @Override
            public int getItemViewType(int position) {
                return position;
            }

            @Override
            public View createView(int viewType) {
                FrameLayout page = new FrameLayout(context());
                UniversalRecyclerView list = pageList(viewType);
                if (list.getParent() instanceof ViewGroup) {
                    ((ViewGroup) list.getParent()).removeView(list);
                }
                page.addView(list, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT));
                return page;
            }

            @Override
            public void bindView(View view, int position, int viewType) {
            }
        });
    }

    private static UniversalRecyclerView pageList(final int position) {
        UniversalRecyclerView list = pageLists.get(position);
        if (list != null) return list;
        list = new UniversalRecyclerView((BaseFragment) activity(),
            new Utilities.Callback2<ArrayList<UItem>, UniversalAdapter>() {
                @Override
                public void run(ArrayList<UItem> items, UniversalAdapter adapter) {
                    fillPage(position, items, adapter);
                }
            },
            new Utilities.Callback5<UItem, View, Integer, Float, Float>() {
                @Override
                public void run(UItem item, View view, Integer pos, Float x, Float y) {
                    clientCall("onClick", new Class<?>[]{UItem.class, View.class,
                        int.class, float.class, float.class}, item, view, pos, x, y);
                }
            },
            new Utilities.Callback5Return<UItem, View, Integer, Float, Float, Boolean>() {
                @Override
                public Boolean run(UItem item, View view, Integer pos, Float x, Float y) {
                    return false;
                }
            });
        list.setSections();
        list.adapter.setApplyBackground(false);
        list.setClipToPadding(false);
        list.setPadding(0, pagerTopPad + dp(133), 0, 0);
        list.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(RecyclerView recyclerView, int newState) {
                if (newState == 1) {
                    Object activity = activity();
                    if (activity instanceof BaseFragment
                            && ((BaseFragment) activity).getParentActivity() != null) {
                        AndroidUtilities.hideKeyboard(
                            ((BaseFragment) activity).getParentActivity().getCurrentFocus());
                    }
                }
            }

            @Override
            public void onScrolled(RecyclerView recyclerView, int dx, int dy) {
                if (dy != 0) updateCatalogButton(dy < 0);
                if (pager != null && pager.getCurrentPosition() == position) {
                    applyHeaderScroll();
                    updateFloating();
                }
            }
        });
        pageLists.put(position, list);
        syncFloatingBar();
        return list;
    }

    private static void warmNeighbors(final int position) {
        final ViewPagerFixed current = pager;
        QuantaClient.post(handler, () -> {
            Object activity = activity();
            if (pager != current || searching()
                    || !(activity instanceof BaseFragment)
                    || ((BaseFragment) activity).getContext() == null) return;
            for (int i = position - 1; i <= position + 1; i++) {
                if (i >= 0 && i < pillDefs.size() && !pageLists.containsKey(i)) {
                    try {
                        pageList(i);
                    } catch (Throwable ignored) {
                        com.quanta.core.QuantaLog.e("QuantaPills", "warmNeighbors: caught Throwable", ignored);
                    }
                }
            }
        });
    }

    private static final Map<String, Method> clientMethods = new HashMap<>();

    private static Object clientCall(String name, Class<?>[] sig, Object... args) {
        try {
            Object activity = activity();
            if (activity == null) return null;
            String key = activity.getClass().getName() + "#" + name + "#" + sig.length;
            Method method = clientMethods.get(key);
            if (method == null) {
                for (Class<?> cls = activity.getClass(); cls != null && method == null;
                        cls = cls.getSuperclass()) {
                    try {
                        method = cls.getDeclaredMethod(name, sig);
                    } catch (NoSuchMethodException ignored) {
                    }
                }
                if (method == null) return null;
                method.setAccessible(true);
                clientMethods.put(key, method);
            }
            return method.invoke(activity, args);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaPills", "clientCall: caught Throwable", t);
            return null;
        }
    }

    private static void fillPage(int position, ArrayList<UItem> items, UniversalAdapter adapter) {
        if (searching() || position < 0 || position >= pillDefs.size()) return;
        int savedFilter = currentFilter;
        currentFilter = pillDefs.get(position).id;
        syncFilter();
        fillingPage = true;
        try {
            clientCall("fillItems", new Class<?>[]{ArrayList.class, UniversalAdapter.class},
                items, adapter);
        } finally {
            fillingPage = false;
            currentFilter = savedFilter;
            syncFilter();
        }
    }

    private static boolean clientMode() {
        if (searching()) return true;
        if (!engineOn()) return true;
        try {
            Object ctrl = controller();
            if (ctrl == null) return true;
            Map<?, ?> map = (Map<?, ?>) pluginsMethod.invoke(ctrl);
            return map == null || map.isEmpty();
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void syncInsets() {
        try {
            Object listView = listViewRef.get();
            if (pager == null || !(listView instanceof View)) return;
            pagerTopPad = ((View) listView).getPaddingTop();
            if (headerView != null
                    && headerView.getLayoutParams() instanceof FrameLayout.LayoutParams) {
                FrameLayout.LayoutParams lp =
                    (FrameLayout.LayoutParams) headerView.getLayoutParams();
                lp.topMargin = pagerTopPad;
                headerView.setLayoutParams(lp);
            }
            syncHeaderLayering();
            syncFloatingBar();
            syncSearchMode();
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaPills", "syncInsets: caught Throwable", ignored);
        }
    }

    private static void syncSearchMode() {
        if (pager == null) return;
        boolean searching = clientMode();
        if (searching != barsClientMode) syncHeaderLayering();
        barsClientMode = searching;
        Object listView = listViewRef.get();
        if (listView instanceof View) {
            ((View) listView).setVisibility(searching ? View.VISIBLE : View.GONE);
        }
        pager.setVisibility(searching ? View.GONE : View.VISIBLE);
        if (headerView != null) {
            headerView.setVisibility(searching ? View.GONE : View.VISIBLE);
        }
        if (searching) {
            floatingShown = false;
            floatingAnimator.setValue(false, false);
            for (Bar bar : bars) {
                if (bar.wrap != null) bar.wrap.setVisibility(View.GONE);
            }
        } else {
            syncFloatingBar();
        }
        if (!searching && switchList != null) {
            switchList.adapter.update(false);
        }
    }

    private static void syncPagerTabs() {
        if (pager == null || pillDefs.isEmpty()) return;
        float pos = pager.getPositionAnimated();
        if (pos < 0) pos = 0;
        if (pos > pillDefs.size() - 1) pos = pillDefs.size() - 1;
        int from = (int) Math.floor(pos);
        int to = (int) Math.ceil(pos);
        float progress = pos - from;
        for (Bar bar : bars) {
            if (bar.tabsView == null) continue;
            selectTab(bar.tabsView, pillDefs.get(from).id, 1.0f);
            if (from != to) {
                selectTab(bar.tabsView, pillDefs.get(to).id, progress);
            }
            syncBarScroll(bar, from, to, progress);
        }
        refreshDirtyPage(from);
        if (to != from) refreshDirtyPage(to);
        if (from == to && !pager.isManualScrolling()) {
            commitPagerPage(from);
        } else {
            applyHeaderScroll();
        }
    }

    private static void syncBarScroll(Bar bar, int from, int to, float progress) {
        try {
            if (bar.dragActive || bar.scroll == null || bar.tabsView == null) return;
            int visibleWidth = bar.scroll.getWidth();
            if (visibleWidth <= 0 || bar.scroll.getChildCount() == 0) return;
            if (tabsXField == null) {
                tabsXField = findField(bar.tabsView.getClass(), "positionToX");
                tabsWidthField = findField(bar.tabsView.getClass(), "positionToWidth");
                tabsAddField = findField(bar.tabsView.getClass(), "additionalTabWidth");
            }
            if (tabsXField == null || tabsWidthField == null) return;
            SparseIntArray xs = (SparseIntArray) tabsXField.get(bar.tabsView);
            SparseIntArray widths = (SparseIntArray) tabsWidthField.get(bar.tabsView);
            int fromWidth = widths.get(from, 0);
            int toWidth = widths.get(to, 0);
            if (fromWidth <= 0 || toWidth <= 0) return;
            View tabs = (View) bar.tabsView;
            float add = tabsAddField == null ? 0 : tabsAddField.getInt(bar.tabsView) / 2f;
            float left = tabs.getLeft() + xs.get(from, 0)
                + (xs.get(to, 0) - xs.get(from, 0)) * progress - dp(0.5f) - add;
            float width = fromWidth + (toWidth - fromWidth) * progress;
            float right = left + width + dp(25) + add * 2;
            int current = bar.scroll.getScrollX();
            int target = current;
            if (left < current + dp(12)) {
                target = Math.round(left - dp(12));
            } else if (right > current + visibleWidth - dp(12)) {
                target = Math.round(right - visibleWidth + dp(12));
            }
            int max = Math.max(0, bar.scroll.getChildAt(0).getWidth() - visibleWidth);
            target = Math.max(0, Math.min(max, target));
            if (target != current) bar.scroll.scrollTo(target, 0);
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaPills", "syncBarScroll: caught Throwable", ignored);
        }
    }

    private static void commitPagerPage() {
        if (pager != null) commitPagerPage(pager.getCurrentPosition());
    }

    private static void commitPagerPage(int position) {
        if (position < 0 || position >= pillDefs.size()) return;
        pagerTargetPosition = -1;
        applyHeaderScroll(position);
        if (headerSwipeActive) {
            headerSwipeActive = false;
            QuantaLog.i("PluginEngine", "pill header swipe sync settled page=" + position
                + " shift=" + (headerView == null ? 0
                    : Math.round(-headerView.getTranslationY())));
        }
        updateFloating();
        int filterId = pillDefs.get(position).id;
        if (currentFilter == filterId) return;
        currentFilter = filterId;
        persistLast(filterId);
        syncFilter();
        updateStates();
        updateCounts();
        for (Integer page : pageLists.keySet()) {
            if (page != position) dirtyPages.add(page);
        }
        dirtyPages.remove(position);
    }

    private static void refreshDirtyPage(int position) {
        if (!dirtyPages.remove(position)) return;
        UniversalRecyclerView list = pageLists.get(position);
        if (list == null) return;
        try {
            list.adapter.update(false);
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaPills", "refreshDirtyPage: caught Throwable", ignored);
        }
    }

    private static void refreshPages() {
        if (pager == null || searching()) return;
        dirtyPages.clear();
        for (UniversalRecyclerView list : new ArrayList<>(pageLists.values())) {
            try {
                list.adapter.update(false);
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaPills", "refreshPages: caught Throwable", ignored);
            }
        }
    }

    private static void schedulePageRefresh() {
        if (pagerRefreshPending) return;
        pagerRefreshPending = true;
        QuantaClient.post(handler, () -> {
            pagerRefreshPending = false;
            refreshPages();
        });
    }

    private static void updateCatalogButton(boolean shown) {
        if (catalogShown != null && catalogShown == shown) return;
        catalogShown = shown;
        try {
            Object activity = activity();
            if (activity == null) return;
            Field shownField = findField(activity.getClass(), "catalogButtonScrollShown");
            if (shownField != null) shownField.setBoolean(activity, shown);
            clientCall("updateCatalogButton", new Class<?>[]{boolean.class}, true);
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaPills", "updateCatalogButton: caught Throwable", ignored);
        }
    }

    private static Bar buildBar(Context context) {
        try {
            Object tabsView = createTabsView(context);
            if (tabsView == null) return null;
            Bar bar = new Bar();
            bar.tabsView = tabsView;
            bar.nativeDragDetached = detachNativeDrag(tabsView);
                        HorizontalScrollView scroll = new HorizontalScrollView(context) {
                @Override
                public boolean onInterceptTouchEvent(MotionEvent ev) {
                    if (bar.dragActive) return false;
                    return super.onInterceptTouchEvent(ev);
                }
            };
            scroll.setHorizontalScrollBarEnabled(false);
            scroll.setClipToPadding(false);
            scroll.setOnTouchListener((view, event) -> {
                if (event.getActionMasked() == MotionEvent.ACTION_DOWN
                        && bar.countsAnimator != null) {
                    android.animation.ValueAnimator animator = bar.countsAnimator;
                    bar.countsAnimator = null;
                    animator.cancel();
                    QuantaLog.i("PluginEngine",
                        "pill counts animation cancelled reason=touch");
                    fitTabsWidth(bar);
                }
                return false;
            });
            bar.scroll = scroll;
            bar.wrap = scroll;
            scroll.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                if (b - t != ob - ot) syncFloatingBar();
            });
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(4), 0, dp(4));
            row.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT));
            scroll.addView(row);
            LinearLayout.LayoutParams tabsLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(50));
            tabsLp.rightMargin = dp(4);
            row.addView((View) tabsView, tabsLp);
            bar.editReset = createEditResetPill(context, bar);
            row.addView(bar.editReset);
            bar.plusPill = buildPillView(context, "+", 14, 12.5f);
            GradientDrawable plusBg = (GradientDrawable) bar.plusPill.getBackground();
            plusBg.setColor(Theme.getColor(Theme.key_windowBackgroundWhite));
            plusBg.setStroke(dp(1), Theme.getColor(Theme.key_divider));
            bar.plusPill.setTextColor(themeColor("key_actionBarTabUnactiveText"));
            bar.plusPill.setOnClickListener(v -> {
                if (reorderMode) return;
                haptic(v);
                showSheet(null);
            });
            row.addView(bar.plusPill);
            populateTabs(bar);
            attachDrag(bar);
            applyPillShape(bar);
            return bar;
        } catch (Throwable t) {
            QuantaLog.e("PluginEngine", "failed to build pill bar", t);
            return null;
        }
    }

    public static void detach(Object activity) {
        if (activityRef.get() == activity) clear();
    }

    public static void clear() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            QuantaLog.i("PluginEngine", "pill clear posted to main thread");
            QuantaClient.postTeardown(() -> { try {
                if (pillDefs.isEmpty()) clear();
                else QuantaLog.i("PluginEngine",
                    "pill clear skipped, newer attach pages=" + pillDefs.size());
            } catch (Throwable t) {
                QuantaLog.e("PluginEngine", "pill clear failed", t); } });
            pillDefs.clear();
            return;
        }
        restorePresetTitle("clear");
        handler.removeCallbacksAndMessages(null);
        pagerRefreshPending = false;
        currentFilter = 0;
        catalogShown = null;
        QuantaPluginList.setPresetMembers(null);
        QuantaPluginList.setCustomMembers("");
        QuantaPluginList.setCurrentFilter(0);
        pillDefs.clear();
        clearViews();
        countsCache = null;
        dirtyPages.clear();
        glassScrolledViews.clear();
        glassCaptureFor = new WeakReference<>(null);
        tabsDelegate = null;
        controller = null;
        com.quanta.core.QuantaLog.i("PluginEngine",
            "[memory] pill teardown callbacks/views cleared");
    }

    private static void clearViews() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            Object oldPager = pager;
            QuantaLog.i("PluginEngine", "clear pill views posted to main thread");
            QuantaClient.postTeardown(() -> { try {
                if (pager == oldPager) clearViews();
                else QuantaLog.i("PluginEngine", "clear pill views skipped, newer pager");
            } catch (Throwable t) {
                QuantaLog.e("PluginEngine", "clear pill views failed", t); } });
            return;
        }
        floatingShown = false;
        headerLayerSignature = null;
        pagerTargetPosition = -1;
        headerSwipeActive = false;
        floatingAnimator.setValue(false, false);
        Object listView = listViewRef.get();
        if (listView instanceof View) ((View) listView).setVisibility(View.VISIBLE);
        if (pager != null && pager.getParent() instanceof ViewGroup) {
            ((ViewGroup) pager.getParent()).removeView(pager);
        }
        pager = null;
        if (headerView != null && headerView.getParent() instanceof ViewGroup) {
            ((ViewGroup) headerView.getParent()).removeView(headerView);
        }
        headerView = null;
        switchList = null;
        pageLists.clear();
        listViewRef = new WeakReference<>(null);
        for (Bar bar : bars) {
            if (bar.countsAnimator != null) {
                android.animation.ValueAnimator animator = bar.countsAnimator;
                bar.countsAnimator = null;
                animator.cancel();
                QuantaLog.i("PluginEngine",
                    "pill counts animation cancelled reason=detach");
            }
            bar.dragCallback = null;
            if (bar.dragHelper != null) {
                try {
                    bar.dragHelper.attachToRecyclerView(null);
                } catch (Throwable ignored) {
                    com.quanta.core.QuantaLog.e("QuantaPills", "clearViews: caught Throwable", ignored);
                }
                bar.dragHelper = null;
            }
            if (bar.tabsView != null) {
                try {
                    Class<?> delegateClass = Class.forName(
                        "org.telegram.ui.Components.FilterTabsView$FilterTabsViewDelegate");
                    tabsCall(bar.tabsView, "setDelegate",
                        new Class<?>[]{delegateClass}, new Object[]{null});
                } catch (Throwable ignored) {
                    com.quanta.core.QuantaLog.e("QuantaPills", "clearViews: caught Throwable", ignored);
                }
            }
            if (bar.wrap != null && bar.wrap.getParent() instanceof android.view.ViewGroup) {
                ((android.view.ViewGroup) bar.wrap.getParent()).removeView(bar.wrap);
            }
        }
        bars.clear();
        reorderMode = false;
        if (pillDefs.isEmpty() && listView instanceof View
                && ((View) listView).getParent() != null) {
            refreshList();
            QuantaLog.i("PluginEngine", "pill clear client list refreshed");
        }
        activityRef = new WeakReference<>(null);
        contextRef = new WeakReference<>(null);
    }

    private static void fitTabsWidth(Bar bar) {
        bar.fitRetries = 0;
        fitTabsWidthRetry(bar);
    }

    private static void fitTabsWidthRetry(Bar bar) {
        try {
            if (bar.tabsView == null || bar.countsAnimator != null) return;
            Class<?> cls = bar.tabsView.getClass();
            Field allField = findField(cls, "allTabsWidth");
            Field padField = findField(cls, "listViewPaddingH");
            if (allField == null || padField == null) return;
            int all = allField.getInt(bar.tabsView);
            if (all <= 0) return;
            int pad = padField.getInt(bar.tabsView);
            int width = all + pad * 2;
            if (bar.scroll != null) {
                if (bar.scroll.getWidth() == 0) {
                    if (!bar.fitPending && bar.fitRetries < 30) {
                        bar.fitPending = true;
                        bar.fitRetries++;
                        QuantaClient.post(handler, () -> {
                            bar.fitPending = false;
                            fitTabsWidthRetry(bar);
                        });
                        return;
                    }
                } else {
                    bar.fitRetries = 0;
                    int avail = bar.scroll.getWidth();
                    if (avail > width) width = avail;
                }
            }
            View tabs = (View) bar.tabsView;
            android.view.ViewGroup.LayoutParams lp = tabs.getLayoutParams();
            if (lp != null && lp.width == width) return;
            tabs.setLayoutParams(new LinearLayout.LayoutParams(width, dp(50)));
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaPills", "fitTabsWidth: caught Throwable", ignored);
        }
    }

    private static void applyPillShape(Bar bar) {
        try {
            float rad = dp(14);
            float[] radii = new float[]{rad, rad, rad, rad, rad, rad, rad, rad};
            if (bar.tabsView == null) return;
            Object selector = findField(bar.tabsView.getClass(), "selectorDrawable")
                .get(bar.tabsView);
            selector.getClass().getMethod("setCornerRadii", float[].class)
                .invoke(selector, (Object) radii);
            ((View) bar.tabsView).invalidate();
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaPills", "applyPillShape: caught Throwable", ignored);
        }
    }

    private static int dp(float value) {
        return AndroidUtilities.dp(value);
    }

    private static boolean showCounts() {
        return QuantaConfig.getBoolean("pill_show_counts", true);
    }

    private static boolean hideEmpty() {
        return QuantaConfig.getBoolean("pill_hide_empty", false);
    }

    private static int openingFilter() {
        int wanted = QuantaConfig.getBoolean("pill_remember_last", false)
            ? QuantaConfig.getInt("pill_last_filter", 0)
            : QuantaConfig.getInt("pill_default_filter", 0);
        if (pillIndex(wanted) >= 0) return wanted;
        return pillDefs.isEmpty() ? 0 : pillDefs.get(0).id;
    }

    private static void persistLast(int filterId) {
        QuantaConfig.set("pill_last_filter", filterId);
    }

    public static void settingsChanged() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            QuantaLog.i("PluginEngine", "pill settings queued main thread="
                + Thread.currentThread().getName());
            QuantaClient.post(handler, QuantaPills::settingsChanged);
            return;
        }
        QuantaLog.i("PluginEngine", "pill settings apply start bars=" + bars.size()
            + " default=" + QuantaConfig.getInt("pill_default_filter", 0)
            + " remember=" + QuantaConfig.getBoolean("pill_remember_last", false)
            + " hideEmpty=" + hideEmpty() + " counts=" + showCounts());
        try {
            if (bars.isEmpty()) {
                QuantaLog.i("PluginEngine",
                    "pill settings deferred until plugin list opens");
                return;
            }
            syncPresetTitle();
            rebuild();
            QuantaLog.i("PluginEngine", "pill settings applied pills="
                + pillDefs.size() + " current=" + currentFilter);
        } catch (Throwable t) {
            QuantaLog.e("PluginEngine", "pill settings apply failed", t);
        }
    }

    public static void pluginsChanged() {
        QuantaLog.i("PluginEngine", "[presets] plugin list refresh start bars="
            + bars.size() + " pages=" + pageLists.size()
            + " current=" + currentFilter);
        countsAt = 0;
        presetScopeRaw = null;
        if (bars.isEmpty() && activity() == null) {
            QuantaLog.i("PluginEngine",
                "[presets] plugin list refresh deferred until list opens");
            return;
        }
        QuantaClient.post(handler, () -> {
            try {
                syncPresetTitle();
                refreshList();
                QuantaLog.i("PluginEngine",
                    "[presets] plugin list refresh done pages="
                        + pageLists.size());
            } catch (Throwable t) {
                QuantaLog.e("PluginEngine",
                    "[presets] plugin list refresh failed", t);
            }
        });
    }

    public static void countsChanged() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            QuantaLog.i("PluginEngine", "pill counts queued main thread="
                + Thread.currentThread().getName());
            QuantaClient.post(handler, QuantaPills::countsChanged);
            return;
        }
        boolean show = showCounts();
        QuantaLog.i("PluginEngine", "pill counts animation start show=" + show
            + " bars=" + bars.size() + " current=" + currentFilter);
        if (bars.isEmpty()) {
            QuantaLog.i("PluginEngine",
                "pill counts animation deferred until plugin list opens");
            return;
        }
        for (Bar bar : bars) animateBarCounts(bar, show);
    }

    private static void animateBarCounts(Bar bar, boolean show) {
        if (bar.tabsView == null || bar.scroll == null) return;
        if (bar.countsAnimator != null) {
            android.animation.ValueAnimator old = bar.countsAnimator;
            bar.countsAnimator = null;
            old.cancel();
            QuantaLog.i("PluginEngine",
                "pill counts animation cancelled reason=retarget");
        }
        View tabs = (View) bar.tabsView;
        int fromWidth = tabs.getWidth();
        if (fromWidth <= 0 && tabs.getLayoutParams() != null) {
            fromWidth = tabs.getLayoutParams().width;
        }
        int fromScroll = bar.scroll.getScrollX();
        int rowWidth = bar.scroll.getChildCount() > 0
            ? bar.scroll.getChildAt(0).getWidth() : fromWidth;
        for (Pill def : pillDefs) {
            tabsCall(bar.tabsView, "notifyTabCounterChanged",
                new Class<?>[]{int.class}, def.id);
        }
        tabsCall(bar.tabsView, "checkTabsCounter");
        final int startWidth = fromWidth;
        QuantaClient.postView(tabs, () -> {
            try {
                Field allField = findField(bar.tabsView.getClass(), "allTabsWidth");
                Field padField = findField(bar.tabsView.getClass(),
                    "listViewPaddingH");
                int target = allField.getInt(bar.tabsView)
                    + padField.getInt(bar.tabsView) * 2;
                if (bar.scroll.getWidth() > target) {
                    target = bar.scroll.getWidth();
                }
                final int targetWidth = target;
                int maxScroll = Math.max(0, rowWidth + target - startWidth
                    - bar.scroll.getWidth());
                int index = pillIndex(currentFilter);
                int endScroll = index == pillDefs.size() - 1
                    ? maxScroll : Math.min(fromScroll, maxScroll);
                QuantaLog.i("PluginEngine", "pill counts animation bar show="
                    + show + " width=" + startWidth + "->" + target
                    + " scroll=" + fromScroll + "->" + endScroll);
                android.animation.ValueAnimator animator =
                    QuantaClient.valueAnimator(0f, 1f);
                bar.countsAnimator = animator;
                animator.setDuration(350);
                animator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
                animator.addUpdateListener(animation -> {
                    if (!tabs.isAttachedToWindow()) {
                        animation.cancel();
                        return;
                    }
                    float fraction = (Float) animation.getAnimatedValue();
                    android.view.ViewGroup.LayoutParams lp =
                        tabs.getLayoutParams();
                    lp.width = Math.round(startWidth
                        + (targetWidth - startWidth) * fraction);
                    tabs.setLayoutParams(lp);
                    bar.scroll.scrollTo(Math.round(fromScroll
                        + (endScroll - fromScroll) * fraction), 0);
                });
                animator.addListener(
                    new android.animation.AnimatorListenerAdapter() {
                        private boolean cancelled;

                        @Override
                        public void onAnimationCancel(
                                android.animation.Animator animation) {
                            cancelled = true;
                            QuantaLog.i("PluginEngine",
                                "pill counts animation cancelled show=" + show);
                        }

                        @Override
                        public void onAnimationEnd(
                                android.animation.Animator animation) {
                            if (bar.countsAnimator == animator) {
                                bar.countsAnimator = null;
                            }
                            if (!cancelled) {
                                fitTabsWidth(bar);
                                if (index >= 0) {
                                    syncBarScroll(bar, index, index, 0f);
                                }
                                QuantaLog.i("PluginEngine",
                                    "pill counts animation finished show=" + show
                                        + " scroll=" + bar.scroll.getScrollX());
                            }
                        }
                    });
                animator.start();
            } catch (Throwable t) {
                bar.countsAnimator = null;
                QuantaLog.e("PluginEngine", "pill counts animation failed", t);
                applyCounts();
            }
        });
    }

    private static List<Pill> orderedPills() {
        List<Pill> out = allOrderedPills();
        if (!hideEmpty() || countsCache == null) return out;
        int keepDefault = QuantaConfig.getInt("pill_default_filter", 0);
        int keepLast = QuantaConfig.getInt("pill_last_filter", 0);
        out.removeIf(pill -> pill.id != 0 && pill.id != currentFilter
            && pill.id != keepDefault && pill.id != keepLast
            && countsCache.getOrDefault(pill.id, 0) == 0);
        return out.isEmpty() ? allOrderedPills() : out;
    }

    private static List<Pill> allOrderedPills() {
        LinkedHashMap<Integer, String> all = new LinkedHashMap<>();
        all.put(0, str(QuantaStrings.FILTER_ALL, "All"));
        all.put(3, str(QuantaStrings.FILTER_RECENTLY_UPDATED, "Recently Updated"));
        all.put(6, str(QuantaStrings.FILTER_QUANTA, "Quanta!"));
        all.put(1, str(QuantaStrings.FILTER_ENABLED, "Enabled"));
        all.put(2, str(QuantaStrings.FILTER_DISABLED, "Disabled"));
        for (Custom custom : customPills()) all.put(custom.id, custom.name);
        for (int id : deletedPills()) all.remove(id);
        LinkedHashMap<Integer, String> ordered = new LinkedHashMap<>();
        for (int id : pillOrder()) {
            String name = all.remove(id);
            if (name != null) ordered.put(id, name);
        }
        ordered.putAll(all);
        List<Pill> out = new ArrayList<>();
        for (Map.Entry<Integer, String> entry : ordered.entrySet()) {
            out.add(new Pill(entry.getKey(), entry.getValue(), null));
        }
        return out;
    }

    private static List<Pill> defaultPills() {
        List<Pill> out = new ArrayList<>();
        out.add(new Pill(0, str(QuantaStrings.FILTER_ALL, "All"), null));
        out.add(new Pill(3, str(QuantaStrings.FILTER_RECENTLY_UPDATED, "Recently Updated"), null));
        out.add(new Pill(6, str(QuantaStrings.FILTER_QUANTA, "Quanta!"), null));
        out.add(new Pill(1, str(QuantaStrings.FILTER_ENABLED, "Enabled"), null));
        out.add(new Pill(2, str(QuantaStrings.FILTER_DISABLED, "Disabled"), null));
        return out;
    }



    private static final Map<View, Object[]> cardOriginals =
        java.util.Collections.synchronizedMap(new WeakHashMap<View, Object[]>());
    private static final long ROLLBACK_TTL_MS = 24L * 60 * 60 * 1000;

    private static JSONObject pinsData() {
        try {
            Object value = QuantaConfig.get("plugin_pins_by_filter");
            if (value instanceof JSONObject) return (JSONObject) value;
            if (value instanceof String && !((String) value).isEmpty()) {
                return new JSONObject((String) value);
            }
        } catch (Throwable t) {
            QuantaLog.e("PluginEngine", "[pins] read failed", t);
        }
        JSONObject data = new JSONObject();
        try {
            JSONArray all = new JSONArray();
            Context ctx = context();
            if (ctx != null) {
                Set<String> global = ctx.getSharedPreferences("exteraconfig",
                    Context.MODE_PRIVATE).getStringSet("pinnedPlugins", null);
                if (global != null) for (String id : global) all.put(id);
            }
            data.put("0", all);
            QuantaConfig.set("plugin_pins_by_filter", data);
            QuantaLog.i("PluginEngine", "[pins] migrated global pins to All count="
                + all.length());
        } catch (Throwable t) {
            QuantaLog.e("PluginEngine", "[pins] migrate failed", t);
        }
        return data;
    }

    private static final Map<Integer, Set<String>> pinnedCache =
        new HashMap<>();
    private static long pinnedGeneration = -1;

    public static Set<String> pinnedIds(int filterId) {
        long generation = QuantaConfig.generation();
        synchronized (pinnedCache) {
            if (generation != pinnedGeneration) {
                pinnedCache.clear();
                pinnedGeneration = generation;
            }
            Set<String> cached = pinnedCache.get(filterId);
            if (cached != null) return cached;
            Set<String> out = new HashSet<>();
            JSONArray array = pinsData()
                .optJSONArray(String.valueOf(filterId));
            if (array != null) {
                for (int i = 0; i < array.length(); i++) {
                    out.add(array.optString(i));
                }
            }
            Set<String> result =
                java.util.Collections.unmodifiableSet(out);
            pinnedCache.put(filterId, result);
            return result;
        }
    }

    private static void togglePin(String pid, int filterId, ImageView button) {
        boolean pinned = pinnedIds(filterId).contains(pid);
        QuantaLog.i("PluginEngine", "[pins] tap plugin=" + pid
            + " folder=" + filterId + " pinned=" + pinned);
        try {
            JSONObject data = new JSONObject(pinsData().toString());
            JSONArray old = data.optJSONArray(String.valueOf(filterId));
            JSONArray next = new JSONArray();
            if (old != null) {
                for (int i = 0; i < old.length(); i++) {
                    String id = old.optString(i);
                    if (!pid.equals(id)) next.put(id);
                }
            }
            if (!pinned) next.put(pid);
            data.put(String.valueOf(filterId), next);
            QuantaConfig.set("plugin_pins_by_filter", data);
            synchronized (pinnedCache) {
                pinnedCache.clear();
                pinnedGeneration = -1;
            }
            button.setImageResource(resId("drawable",
                pinned ? "msg_pin" : "msg_unpin"));
            QuantaLog.i("PluginEngine", "[pins] saved plugin=" + pid
                + " folder=" + filterId + " pinned=" + !pinned
                + " cacheCleared=true");
            schedulePageRefresh();
            updateCounts();
            if (pager == null) refreshList();
            QuantaLog.i("PluginEngine", "[pins] refresh scheduled plugin="
                + pid + " folder=" + filterId + " pages="
                + pageLists.size());
        } catch (Throwable t) {
            QuantaLog.e("PluginEngine", "[pins] toggle failed plugin=" + pid
                + " folder=" + filterId, t);
        }
    }

    private static boolean rollbackMigrated;

    private static File rollbackRoot() {
        // Permanent dir (getFilesDirFixed), not ctx.getFilesDir(): the
        // legacy plugin files dir does not survive an app restart, which
        // is why saved rollbacks vanished. Same split QuantaClient uses.
        File root = null;
        if (QuantaClient.filesDir != null && !QuantaClient.filesDir.isEmpty()) {
            root = new File(QuantaClient.filesDir, "quanta/plugin-rollback");
        } else {
            try {
                Object fixed = Class.forName(
                    "org.telegram.messenger.ApplicationLoader")
                    .getMethod("getFilesDirFixed").invoke(null);
                if (fixed instanceof File) {
                    root = new File((File) fixed, "quanta/plugin-rollback");
                }
            } catch (Throwable t) {
                QuantaLog.w("PluginEngine",
                    "[rollback] permanent dir lookup failed " + t);
            }
        }
        Context ctx = context();
        if (root == null && ctx != null) {
            root = new File(ctx.getFilesDir(), "quanta/plugin-rollback");
        }
        if (root != null && !rollbackMigrated) {
            rollbackMigrated = true;
            migrateLegacyRollbacks(root, ctx);
        }
        return root;
    }

    private static void migrateLegacyRollbacks(File root, Context ctx) {
        try {
            File[] legacies = {
                QuantaClient.legacyFilesDir == null
                        || QuantaClient.legacyFilesDir.isEmpty() ? null
                    : new File(QuantaClient.legacyFilesDir,
                        "quanta/plugin-rollback"),
                ctx == null ? null
                    : new File(ctx.getFilesDir(), "quanta/plugin-rollback")};
            for (File legacy : legacies) {
                if (legacy == null || !legacy.isDirectory()
                        || legacy.getAbsolutePath()
                            .equals(root.getAbsolutePath())) {
                    continue;
                }
                File[] dirs = legacy.listFiles();
                int moved = 0;
                if (dirs != null) {
                    for (File dir : dirs) {
                        File dest = new File(root, dir.getName());
                        if (!dest.exists()) {
                            copyTree(dir, dest);
                            moved++;
                        }
                    }
                }
                deleteTree(legacy);
                QuantaLog.i("PluginEngine", "[rollback] migrated legacy"
                    + " backups=" + moved + " from=" + legacy + " to=" + root);
            }
        } catch (Throwable t) {
            QuantaLog.w("PluginEngine", "[rollback] legacy migration failed " + t);
        }
    }

    private static void deleteTree(File file) {
        if (file == null || !file.exists()) return;
        File[] children = file.isDirectory() ? file.listFiles() : null;
        if (children != null) for (File child : children) deleteTree(child);
        if (!file.delete()) {
            QuantaLog.w("PluginEngine", "[rollback] delete failed path="
                + file.getAbsolutePath());
        }
    }

    private static void copyTree(File from, File to) throws Exception {
        if (from.isDirectory()) {
            if (!to.exists() && !to.mkdirs()) throw new Exception("mkdir " + to);
            File[] children = from.listFiles();
            if (children != null) {
                for (File child : children) copyTree(child, new File(to, child.getName()));
            }
        } else {
            File parent = to.getParentFile();
            if (parent != null && !parent.exists() && !parent.mkdirs()) {
                throw new Exception("mkdir " + parent);
            }
            try (FileInputStream in = new FileInputStream(from);
                 FileOutputStream out = new FileOutputStream(to)) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) > 0) out.write(buffer, 0, read);
            }
        }
        to.setLastModified(from.lastModified());
    }

    private static long rollbackCleanupAt;

    public static void cleanupRollbacks() {
        long now = System.currentTimeMillis();
        if (now - rollbackCleanupAt < 60000) return;
        rollbackCleanupAt = now;
        File root = rollbackRoot();
        File[] dirs = root == null ? null : root.listFiles();
        if (dirs == null) return;
        for (File dir : dirs) {
            File stamp = new File(dir, ".saved");
            long savedAt = stamp.isFile() ? stamp.lastModified()
                : dir.lastModified();
            if (savedAt > 0 && now - savedAt > ROLLBACK_TTL_MS) {
                deleteTree(dir);
                QuantaLog.i("PluginEngine", "[rollback] expired deleted plugin="
                    + dir.getName());
            }
        }
    }

    public static void backupBeforeInstall(String pid) {
        try {
            if (pid == null) {
                QuantaLog.i("PluginEngine", "[rollback] backup skipped plugin=" + pid);
                return;
            }
            File source = QuantaPluginCache.pluginSource(pid);
            File root = rollbackRoot();
            if (source == null || root == null) {
                QuantaLog.i("PluginEngine", "[rollback] backup skipped new plugin=" + pid);
                return;
            }
            File dest = new File(root, pid);
            deleteTree(dest);
            copyTree(source, new File(dest, "source"));
            try (FileOutputStream stamp = new FileOutputStream(
                    new File(dest, ".saved"))) {
                stamp.write(String.valueOf(System.currentTimeMillis())
                    .getBytes("UTF-8"));
            }
            dest.setLastModified(System.currentTimeMillis());
            QuantaLog.i("PluginEngine", "[rollback] previous saved plugin=" + pid
                + " source=" + source.getName() + " root=" + root);
        } catch (Throwable t) {
            QuantaLog.e("PluginEngine", "[rollback] backup failed plugin=" + pid, t);
        }
    }

    private static File rollbackSource(String pid) {
        cleanupRollbacks();
        File root = rollbackRoot();
        File source = root == null ? null : new File(new File(root, pid), "source");
        return source != null && source.exists() ? source : null;
    }

    private static void doRollback(final String pid, final String name) {
        QuantaLog.i("PluginEngine", "[rollback] start plugin=" + pid);
        try {
            final File backup = rollbackSource(pid);
            if (backup == null) throw new Exception("no backup");
            Runnable task = () -> {
                try {
                    Object ctrl = controller();
                    Object engine = ctrl.getClass()
                        .getMethod("getPluginEngine", String.class).invoke(ctrl, pid);
                    try {
                        engine.getClass().getMethod("unloadPlugin", String.class)
                            .invoke(engine, pid);
                    } catch (Throwable ignored) {
                        QuantaLog.w("PluginEngine", "[rollback] unload skipped plugin="
                            + pid + " reason=" + ignored);
                    }
                    File target = QuantaPluginCache.pluginSource(pid);
                    if (target == null) {
                        Object dir = ctrl.getClass().getMethod("getPluginsDir")
                            .invoke(ctrl);
                        target = new File((File) dir, pid + ".py");
                    }
                    deleteTree(target);
                    copyTree(backup, target);
                    File loadFile = target.isDirectory()
                        ? new File(target, "main.py") : target;
                    engine.getClass().getMethod("loadPlugin", String.class, String.class)
                        .invoke(engine, pid, loadFile.getAbsolutePath());
                    try {
                        ctrl.getClass().getMethod("notifyPluginsChanged").invoke(ctrl);
                    } catch (Throwable ignored) {
                        QuantaLog.w("PluginEngine", "[rollback] notify skipped plugin="
                            + pid);
                    }
                    deleteTree(backup.getParentFile());
                    QuantaLog.i("PluginEngine", "[rollback] success plugin=" + pid);
                    QuantaClient.post(handler, () -> {
                        bulletin(str(QuantaStrings.PLUGIN_ROLLBACK_DONE,
                            "Previous version restored"), "info");
                        schedulePageRefresh();
                        if (pager == null) refreshList();
                        updateCounts();
                    });
                } catch (Throwable t) {
                    QuantaLog.e("PluginEngine", "[rollback] failed plugin=" + pid, t);
                    QuantaClient.post(handler, () -> bulletin(
                        str(QuantaStrings.PLUGIN_ROLLBACK_FAILED, "Rollback failed"),
                        "error"));
                }
            };
            Class.forName("com.exteragram.messenger.plugins.PluginsController")
                .getMethod("runOnPluginsQueue", Runnable.class).invoke(null, task);
        } catch (Throwable t) {
            QuantaLog.e("PluginEngine", "[rollback] failed plugin=" + pid, t);
            bulletin(str(QuantaStrings.PLUGIN_ROLLBACK_FAILED, "Rollback failed"),
                "error");
        }
    }

    private static View.OnClickListener clickListener(View view) {
        try {
            Field infoField = View.class.getDeclaredField("mListenerInfo");
            infoField.setAccessible(true);
            Object info = infoField.get(view);
            if (info == null) return null;
            Field clickField = info.getClass().getDeclaredField("mOnClickListener");
            clickField.setAccessible(true);
            Object listener = clickField.get(info);
            return listener instanceof View.OnClickListener
                ? (View.OnClickListener) listener : null;
        } catch (Throwable t) {
            QuantaLog.w("PluginEngine", "[rollback] listener read failed " + t);
            return null;
        }
    }

    private static int cardFilter(View cell) {
        for (View parent = (View) cell.getParent(); parent != null;
                parent = parent.getParent() instanceof View
                    ? (View) parent.getParent() : null) {
            for (Map.Entry<Integer, UniversalRecyclerView> entry
                    : pageLists.entrySet()) {
                if (entry.getValue() == parent
                        && entry.getKey() < pillDefs.size()) {
                    return pillDefs.get(entry.getKey()).id;
                }
            }
        }
        return currentFilter;
    }

    private static Class<?> cardCellClass;
    private static Field shareField;
    private static Field openField;
    private static Field pinField;

    public static void bindPluginCard(final Object plugin,
            final Object cellObject) {
        if (plugin == null || !(cellObject instanceof View)) return;
        final View cell = (View) cellObject;
        if (cell.isAttachedToWindow()
                && Looper.myLooper() == Looper.getMainLooper()) {
            bindPluginCardNow(plugin, cell);
        } else {
            QuantaClient.postView(cell,
                () -> bindPluginCardNow(plugin, cell));
        }
    }

    private static void bindPluginCardNow(Object plugin, View cell) {
        try {
            final String pid = pluginString(plugin, "getId");
            final String name = pluginString(plugin, "getName");
            if (pid == null) return;
            final int filterId = cardFilter(cell);
            if (cardCellClass != cell.getClass()) {
                cardCellClass = cell.getClass();
                shareField = findField(cardCellClass, "shareButton");
                openField = findField(cardCellClass, "openInButton");
                pinField = findField(cardCellClass, "pinButton");
            }
            ImageView share = (ImageView) shareField.get(cell);
            ImageView open = (ImageView) openField.get(cell);
            final ImageView pin = (ImageView) pinField.get(cell);
            Object[] original = cardOriginals.get(cell);
            if (original == null || original.length < 7) {
                original = new Object[]{share.getDrawable(),
                    clickListener(share), open.getDrawable(),
                    clickListener(open), null, null, null};
                cardOriginals.put(cell, original);
            }
            boolean same = pid.equals(original[4])
                && Integer.valueOf(filterId).equals(original[5])
                && (name == null ? original[6] == null
                    : name.equals(original[6]));
            if (!same) {
                if (filterId == 3) {
                    cleanupRollbacks();
                    share.setImageResource(
                        resId("drawable", "msg_reset_solar"));
                    share.setOnClickListener(v -> {
                        QuantaLog.i("PluginEngine",
                            "[rollback] tap plugin=" + pid);
                        if (rollbackSource(pid) == null) {
                            QuantaLog.w("PluginEngine",
                                "[rollback] unavailable plugin=" + pid
                                    + " root=" + rollbackRoot());
                            bulletin(str(
                                QuantaStrings.PLUGIN_ROLLBACK_UNAVAILABLE,
                                "No previous version saved"), "error");
                            return;
                        }
                        confirm(str(QuantaStrings.PLUGIN_ROLLBACK,
                                "Rollback plugin"),
                            str(QuantaStrings.PLUGIN_ROLLBACK_CONFIRM,
                                "Restore the previous version of {name}?")
                                .replace("{name}",
                                    name == null ? pid : name),
                            str(QuantaStrings.PLUGIN_ROLLBACK,
                                "Rollback plugin"),
                            () -> doRollback(pid, name));
                    });
                } else {
                    share.setImageDrawable((Drawable) original[0]);
                    share.setOnClickListener(
                        (View.OnClickListener) original[1]);
                    open.setImageDrawable((Drawable) original[2]);
                    open.setOnClickListener(
                        (View.OnClickListener) original[3]);
                }
                pin.setOnClickListener(
                    v -> togglePin(pid, filterId, pin));
                original[4] = pid;
                original[5] = Integer.valueOf(filterId);
                original[6] = name;
            }
            share.setVisibility(View.VISIBLE);
            if (filterId == 3) {
                open.setVisibility(View.GONE);
            }
            pin.setImageResource(resId("drawable",
                pinnedIds(filterId).contains(pid)
                    ? "msg_unpin" : "msg_pin"));
        } catch (Throwable t) {
            QuantaLog.e("PluginEngine", "[rollback] card bind failed", t);
        }
    }

    private static String presetActiveName() {
        try {
            Context context = context();
            if (context == null) return null;
            String raw = context.getSharedPreferences("quanta_presets",
                Context.MODE_PRIVATE).getString("data", null);
            if (raw == null || raw.isEmpty()) {
                presetTitleRaw = raw;
                presetTitleName = "Plugins";
                return presetTitleName;
            }
            if ((raw == presetTitleRaw || raw.equals(presetTitleRaw))
                    && presetTitleName != null) {
                return presetTitleName;
            }
            JSONObject root = new JSONObject(raw);
            String active = root.optString("active", "p1");
            JSONArray presets = root.optJSONArray("presets");
            String name = null;
            if (presets != null) {
                for (int i = 0; i < presets.length(); i++) {
                    JSONObject preset = presets.optJSONObject(i);
                    if (preset != null
                            && active.equals(preset.optString("id"))) {
                        name = preset.optString("name", "");
                        break;
                    }
                }
            }
            if ("p1".equals(active) || name == null || name.isEmpty()) {
                name = "Plugins";
            }
            presetTitleRaw = raw;
            presetTitleName = name;
            return name;
        } catch (Throwable t) {
            QuantaLog.e("PluginEngine", "[presets] title name failed", t);
            return null;
        }
    }

    private static View presetBar(Object activity) {
        for (String name : new String[]{"simpleActionBar", "actionBar"}) {
            try {
                Field field = findField(activity.getClass(), name);
                Object bar = field == null ? null : field.get(activity);
                if (bar instanceof View) return (View) bar;
            } catch (Throwable t) {
                QuantaLog.e("PluginEngine",
                    "[presets] title bar lookup failed field=" + name, t);
            }
        }
        return null;
    }

    private static View presetTitleViewOf(View bar) {
        try {
            Object view = bar.getClass().getMethod("getTitleTextView")
                .invoke(bar);
            if (view instanceof View) return (View) view;
        } catch (Throwable ignored) {
        }
        try {
            Field field = findField(bar.getClass(), "titleTextView");
            Object value = field == null ? null : field.get(bar);
            if (value instanceof Object[]
                    && ((Object[]) value).length > 0
                    && ((Object[]) value)[0] instanceof View) {
                return (View) ((Object[]) value)[0];
            }
            if (value instanceof View) return (View) value;
        } catch (Throwable t) {
            QuantaLog.e("PluginEngine",
                "[presets] title view lookup failed", t);
        }
        return null;
    }

    private static String barTitle(View bar) {
        try {
            Object title = bar.getClass().getMethod("getTitle").invoke(bar);
            return title == null ? null : title.toString();
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void restorePresetTitle(String source) {
        View bar = presetTitleBar.get();
        View titleView = presetTitleView.get();
        if (presetTitleApplied) {
            if (bar == null && activityRef.get() != null) {
                bar = presetBar(activityRef.get());
            }
            if (titleView == null && bar != null) {
                titleView = presetTitleViewOf(bar);
            }
            try {
                if (bar != null) {
                    bar.getClass().getMethod("setTitle", CharSequence.class)
                        .invoke(bar, presetOriginalTitle == null
                            ? "Plugins" : presetOriginalTitle);
                }
                QuantaLog.i("PluginEngine", "[presets] title restored"
                    + " source=" + source + " bar=" + (bar != null)
                    + " title=" + presetOriginalTitle);
            } catch (Throwable t) {
                QuantaLog.e("PluginEngine",
                    "[presets] title restore failed source=" + source, t);
            }
        }
        if (titleView != null) {
            titleView.setOnClickListener(null);
            titleView.setOnTouchListener(null);
            titleView.setClickable(false);
            titleView.setLongClickable(false);
        }
        if (presetDragRunnable != null) {
            QuantaClient.removeCallbacks(handler, presetDragRunnable);
            presetDragRunnable = null;
        }
        presetDragActive = false;
        presetDragMenu = null;
        presetTitleApplied = false;
        presetTitleListenerView = new WeakReference<>(null);
        presetTitleBar = new WeakReference<>(null);
        presetTitleView = new WeakReference<>(null);
        presetOriginalTitle = null;
    }


    private static CharSequence presetTitleText(Context context,
            String name) {
        String text = name + " \uFFFC";
        try {
            int id = context.getResources().getIdentifier(
                "ic_arrow_drop_down_solar", "drawable",
                context.getPackageName());
            if (id == 0) {
                QuantaLog.i("PluginEngine",
                    "[presets] title arrow missing drawable");
                return name + " \u25be";
            }
            android.graphics.drawable.Drawable drawable =
                context.getResources().getDrawable(id).mutate();
            drawable.setColorFilter(Theme.getColor(
                Theme.key_windowBackgroundWhiteBlackText),
                android.graphics.PorterDuff.Mode.SRC_IN);
            int size = AndroidUtilities.dp(20);
            drawable.setBounds(0, 0, size, size);
            android.text.SpannableString spanned =
                new android.text.SpannableString(text);
            spanned.setSpan(new android.text.style.ImageSpan(drawable,
                android.text.style.ImageSpan.ALIGN_CENTER),
                text.length() - 1, text.length(),
                android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            return spanned;
        } catch (Throwable t) {
            QuantaLog.e("PluginEngine",
                "[presets] title arrow failed", t);
            return name + " \u25be";
        }
    }

    private static void presetDragCall(View view, int phase) {
        try {
            Class<?> cls = com.quanta.core.QuantaDexLoader.loadClass(
                "settings.dex", "com.quanta.others.QuantaPresets",
                view.getContext().getClass().getClassLoader());
            cls.getMethod("dragTitleMenu", View.class, float.class,
                float.class, int.class).invoke(null, presetDragMenu,
                presetDragLastX, presetDragLastY, phase);
        } catch (Throwable t) {
            QuantaLog.e("PluginEngine",
                "[presets] title drag call failed phase=" + phase, t);
        }
    }

    private static boolean presetTitleTouch(final View view,
            MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                presetDragDownX = presetDragLastX = event.getRawX();
                presetDragDownY = presetDragLastY = event.getRawY();
                presetDragActive = false;
                presetDragMenu = null;
                if (presetDragRunnable != null) {
                    QuantaClient.removeCallbacks(handler, presetDragRunnable);
                }
                presetDragRunnable = () -> {
                    QuantaLog.i("PluginEngine",
                        "[presets] title long-press drag start active="
                        + presetTitleName);
                    view.performHapticFeedback(
                        HapticFeedbackConstants.LONG_PRESS);
                    try {
                        Class<?> cls =
                            com.quanta.core.QuantaDexLoader.loadClass(
                                "settings.dex",
                                "com.quanta.others.QuantaPresets",
                                view.getContext().getClass()
                                    .getClassLoader());
                        Object menu = cls.getMethod("showTitleMenu",
                            Context.class, View.class, boolean.class)
                            .invoke(null, view.getContext(), view, true);
                        presetDragMenu = menu instanceof View
                            ? (View) menu : null;
                        presetDragActive = presetDragMenu != null;
                        QuantaLog.i("PluginEngine",
                            "[presets] title drag menu shown="
                            + presetDragActive);
                        if (presetDragActive) presetDragCall(view, 0);
                    } catch (Throwable t) {
                        presetDragActive = false;
                        QuantaLog.e("PluginEngine",
                            "[presets] title drag menu failed", t);
                    }
                };
                QuantaClient.postDelayed(handler, presetDragRunnable, 380);
                return false;
            case MotionEvent.ACTION_MOVE:
                presetDragLastX = event.getRawX();
                presetDragLastY = event.getRawY();
                if (presetDragActive) {
                    presetDragCall(view, 0);
                    return true;
                }
                if (Math.abs(presetDragLastX - presetDragDownX)
                        > AndroidUtilities.dp(12)
                        || Math.abs(presetDragLastY - presetDragDownY)
                        > AndroidUtilities.dp(12)) {
                    if (presetDragRunnable != null) {
                        QuantaClient.removeCallbacks(handler, presetDragRunnable);
                        presetDragRunnable = null;
                    }
                }
                return false;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                presetDragLastX = event.getRawX();
                presetDragLastY = event.getRawY();
                if (presetDragRunnable != null) {
                    QuantaClient.removeCallbacks(handler, presetDragRunnable);
                    presetDragRunnable = null;
                }
                if (presetDragActive) {
                    presetDragCall(view,
                        event.getActionMasked()
                            == MotionEvent.ACTION_UP ? 1 : 2);
                    presetDragActive = false;
                    presetDragMenu = null;
                    return true;
                }
                return false;
            default:
                return presetDragActive;
        }
    }

    private static boolean presetsEnabled() {
        long generation = QuantaConfig.generation();
        if (generation == presetsEnabledGeneration) {
            return presetsEnabledCache;
        }
        try {
            Context context = context();
            if (context == null) return false;
            Class<?> cls = com.quanta.core.QuantaDexLoader.loadClass(
                "settings.dex", "com.quanta.others.QuantaPresets",
                context.getClass().getClassLoader());
            boolean enabled = Boolean.TRUE.equals(cls.getMethod("enabled",
                Context.class).invoke(null, context));
            presetsEnabledCache = enabled;
            presetsEnabledGeneration = generation;
            return enabled;
        } catch (Throwable t) {
            QuantaLog.e("PluginEngine",
                "[presets] enabled check failed", t);
            return false;
        }
    }

    private static void syncPresetTitle() {
        try {
            Object activity = activity();
            Context context = context();
            if (activity == null || context == null) return;
            if (!presetsEnabled()) {
                restorePresetTitle("experimental-off");
                QuantaLog.i("PluginEngine",
                    "[presets] title skipped experimental off");
                return;
            }
            View bar = presetBar(activity);
            if (bar == null) {
                QuantaLog.i("PluginEngine",
                    "[presets] title skipped reason=no-action-bar");
                return;
            }
            View titleView = presetTitleViewOf(bar);
            String name = presetActiveName();
            if (name == null) {
                QuantaLog.e("PluginEngine",
                    "[presets] title failed reason=no-active-name");
                return;
            }
            if (!presetTitleApplied || presetTitleBar.get() != bar) {
                String current = barTitle(bar);
                presetOriginalTitle = current == null
                        || current.endsWith("\u25be")
                        || current.endsWith("\uFFFC")
                    ? "Plugins" : current;
            }
            String text = name + " \uFFFC";
            if (!text.equals(barTitle(bar))) {
                bar.getClass().getMethod("setTitle", CharSequence.class)
                    .invoke(bar, presetTitleText(context, name));
            }
            presetTitleBar = new WeakReference<>(bar);
            presetTitleView = new WeakReference<>(titleView);
            presetTitleApplied = true;
            if (titleView != null) {
                titleView.setContentDescription(QuantaStrings.get(
                    "plugin_presets", "Plugin Presets") + ": " + name);
                if (presetTitleListenerView.get() != titleView) {
                    presetTitleListenerView =
                        new WeakReference<>(titleView);
                    titleView.setClickable(true);
                    titleView.setOnClickListener(view -> {
                        QuantaLog.i("PluginEngine",
                            "[presets] title tap active=" + presetTitleName);
                        try {
                            Class<?> cls = com.quanta.core.QuantaDexLoader.loadClass(
                                "settings.dex",
                                "com.quanta.others.QuantaPresets",
                                context.getClass().getClassLoader());
                            cls.getMethod("showTitleMenu", Context.class,
                                View.class, boolean.class).invoke(null,
                                context, view, false);
                            QuantaLog.i("PluginEngine",
                                "[presets] title menu routed");
                        } catch (Throwable t) {
                            QuantaLog.e("PluginEngine",
                                "[presets] title menu failed", t);
                        }
                    });
                    titleView.setLongClickable(true);
                    titleView.setOnTouchListener((view, event) ->
                        presetTitleTouch(view, event));
                }
            }
            if (presetTitleRaw != null
                    && !presetTitleRaw.equals(presetPreloadRaw)) {
                presetPreloadRaw = presetTitleRaw;
                try {
                    Class<?> cls = com.quanta.core.QuantaDexLoader.loadClass(
                        "settings.dex",
                        "com.quanta.others.QuantaPresets",
                        context.getClass().getClassLoader());
                    cls.getMethod("preloadIcons", Context.class)
                        .invoke(null, context);
                } catch (Throwable t) {
                    presetPreloadRaw = null;
                    QuantaLog.e("PluginEngine",
                        "[presets] icon preload failed", t);
                }
            }
            QuantaLog.i("PluginEngine", "[presets] title synced active="
                + name + " bar=" + bar.getClass().getSimpleName()
                + " clickable=" + (titleView != null));
        } catch (Throwable t) {
            QuantaLog.e("PluginEngine", "[presets] title sync failed", t);
        }
    }

    // Custom preset = second space: list shows Quanta + selected plugins only.
    // Normal (p1) is unscoped, every installed plugin shows.
    private static Set<String> presetScope() {
        if (!presetsEnabled()) {
            if (presetScopeCache != null) {
                QuantaLog.i("PluginEngine",
                    "[presets] list scope cleared experimental off");
            }
            presetScopeCache = null;
            presetScopeRaw = null;
            return null;
        }
        try {
            Context context = context();
            if (context == null) return null;
            String raw = context.getSharedPreferences("quanta_presets",
                Context.MODE_PRIVATE).getString("data", null);
            if (raw == null || raw.isEmpty()) return null;
            if (raw == presetScopeRaw || raw.equals(presetScopeRaw)) {
                return presetScopeCache;
            }
            JSONObject root = new JSONObject(raw);
            String active = root.optString("active", "p1");
            presetScopeRaw = raw;
            presetScopeId = active;
            if ("p1".equals(active)) {
                presetScopeCache = null;
                return null;
            }
            JSONArray presets = root.optJSONArray("presets");
            if (presets != null) {
                for (int i = 0; i < presets.length(); i++) {
                    JSONObject preset = presets.optJSONObject(i);
                    if (preset == null
                            || !active.equals(preset.optString("id"))) {
                        continue;
                    }
                    Set<String> scope = new HashSet<>();
                    scope.add("quanta");
                    JSONObject enabled = preset.optJSONObject("enabled");
                    if (enabled != null) {
                        java.util.Iterator<String> keys = enabled.keys();
                        while (keys.hasNext()) {
                            String id = keys.next();
                            if (enabled.optBoolean(id, false)) scope.add(id);
                        }
                    }
                    presetScopeCache = scope;
                    QuantaLog.i("PluginEngine", "[presets] list scope preset="
                        + active + " visible=" + scope.size());
                    return scope;
                }
            }
            presetScopeCache = null;
            return null;
        } catch (Throwable t) {
            QuantaLog.e("PluginEngine", "[presets] list scope failed", t);
            return null;
        }
    }

    private static void syncFilter() {
        QuantaPluginList.setCurrentFilter(currentFilter);
        Set<String> scope = presetScope();
        QuantaPluginList.setPresetMembers(scope == null ? null
            : join(new ArrayList<>(scope)));
        if (currentFilter >= 1000) {
            for (Custom custom : customPills()) {
                if (custom.id == currentFilter) {
                    QuantaPluginList.setCustomMembers(join(custom.plugins));
                    return;
                }
            }
            QuantaPluginList.setCustomMembers("");
        }
    }

    private static String join(List<String> values) {
        StringBuilder out = new StringBuilder();
        for (String value : values) {
            if (out.length() > 0) out.append(',');
            out.append(value);
        }
        return out.toString();
    }

    private static void resetTabAnimation(Object tabsView) {
        try {
            Class<?> cls = tabsView.getClass();
            Field animField = findField(cls, "animatingIndicator");
            if (animField != null) animField.setBoolean(tabsView, false);
            Field runnableField = findField(cls, "animationRunnable");
            if (runnableField != null) {
                Object runnable = runnableField.get(tabsView);
                if (runnable instanceof Runnable) {
                    AndroidUtilities.cancelRunOnUIThread((Runnable) runnable);
                }
            }
            Field progressField = findField(cls, "animatingIndicatorProgress");
            if (progressField != null) progressField.setFloat(tabsView, 1.0f);
            Field currentField = findField(cls, "currentPosition");
            Field prevField = findField(cls, "previousPosition");
            if (currentField != null && prevField != null) {
                prevField.setInt(tabsView, currentField.getInt(tabsView));
            }
            ((View) tabsView).invalidate();
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaPills", "resetTabAnimation: caught Throwable", ignored);
        }
    }

    private static void updateStates() {
        try {
            for (Bar bar : bars) {
                if (bar.tabsView == null) continue;
                Object current = tabsCall(bar.tabsView, "getCurrentTabId");
                if (!(current instanceof Integer && (Integer) current == currentFilter)) {
                    if (tabIndex(bar.tabsView, currentFilter) >= 0) {
                        resetTabAnimation(bar.tabsView);
                        tabsCall(bar.tabsView, "selectTabWithId",
                            new Class<?>[]{int.class, float.class}, currentFilter, 1.0f);
                    }
                }
                int index = pillIndex(currentFilter);
                if (index >= 0) syncBarScroll(bar, index, index, 0f);
            }
        } catch (Throwable t) {
            QuantaLog.e("PluginEngine", "failed to update pill states", t);
        }
    }

    private static void haptic(View view) {
        try {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP,
                HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaPills", "haptic: caught Throwable", ignored);
        }
    }

    private static Field findField(Class<?> cls, String name) {
        String key = cls.getName() + "#" + name;
        Field cached = fieldCache.get(key);
        if (cached != null) return cached;
        for (Class<?> c = cls; c != null; c = c.getSuperclass()) {
            try {
                Field field = c.getDeclaredField(name);
                field.setAccessible(true);
                fieldCache.put(key, field);
                return field;
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static void refreshList() {
        try {
            updateCounts();
            if (pager != null && !clientMode()) {
                refreshPages();
                return;
            }
            Object activity = activity();
            if (activity == null) return;
            Field listField = findField(activity.getClass(), "listView");
            if (listField == null) return;
            Object listView = listField.get(activity);
            if (listView == null) return;
            Field adapterField = findField(listView.getClass(), "adapter");
            Object adapter = adapterField == null ? null : adapterField.get(listView);
            if (adapter != null) {
                adapter.getClass().getMethod("update", boolean.class).invoke(adapter, true);
            }
        } catch (Throwable t) {
            QuantaLog.e("PluginEngine", "failed to refresh plugins list", t);
        }
    }

    public static void beforeFill(Object activity) {
        QuantaPluginList.onBeforeFillItems(activity);
    }

    public static void afterFill(Object items, Object activity) {
        try {
            QuantaPluginList.onAfterFillItems(items, activity, currentFilter);
            List<Object> list = (List<Object>) items;
            if (pager != null) {
                if (fillingPage) {
                    stripSwitch(list);
                    addEmptyView(list, activity);
                } else {
                    syncSearchMode();
                    if (!clientMode()) schedulePageRefresh();
                    QuantaClient.post(handler, QuantaPills::updateCounts);
                }
                return;
            }
            Bar bar = listBar();
            if (bar == null || bar.wrap == null || list.isEmpty()) return;
            Bar floating = floatBar();
            if (floating != null && floating.wrap != null) {
                floatingShown = false;
                floatingAnimator.setValue(false, false);
                floating.wrap.setVisibility(View.GONE);
            }
            bar.wrap.setTranslationY(0);
            bar.wrap.setAlpha(1f);
            bar.wrap.setVisibility(View.VISIBLE);
            try {
                Class<?> uItem = Class.forName("org.telegram.ui.Components.UItem");
                Object item = uItem.getMethod("asFullyCustom", View.class).invoke(null, bar.wrap);
                list.add(list.size() > 1 ? 1 : list.size(), item);
            } catch (Throwable t) {
                QuantaLog.d("PluginEngine", "search pills insert failed: " + t);
            }
            addEmptyView(list, activity);
            QuantaClient.post(handler, QuantaPills::updateCounts);
        } catch (Throwable t) {
            QuantaLog.e("PluginEngine", "afterFill failed", t);
        }
    }

    private static void addEmptyView(List<Object> items, Object activity) {
        try {
            Field searchingField = findField(activity.getClass(), "searching");
            if (searchingField != null && searchingField.getBoolean(activity)) return;
            if (currentFilter == 0) return;
            if (countsCache == null) {
                requestCounts();
                return;
            }
            Integer count = countsCache.get(currentFilter);
            if (count != null && count != 0) return;
            if (context() == null) return;
            Class<?> emptyClass = Class.forName("org.telegram.ui.Components.StickerEmptyView");
            Object emptyView = emptyClass.getConstructor(Context.class, View.class, int.class,
                    Theme.ResourcesProvider.class).newInstance(context(), null, 1, null);
            try {
                Object title = emptyClass.getField("title").get(emptyView);
                title.getClass().getMethod("setText", CharSequence.class)
                    .invoke(title, str(QuantaStrings.NO_PLUGINS_IN_FILTER, "No plugins in this filter"));
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaPills", "addEmptyView: caught Throwable", ignored);
            }
            Class<?> uItem = Class.forName("org.telegram.ui.Components.UItem");
            Object item = uItem.getMethod("asFullscreenCustom", View.class, int.class, boolean.class)
                .invoke(null, emptyView, dp(148), true);
            try {
                item.getClass().getMethod("setTransparent", boolean.class).invoke(item, true);
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaPills", "addEmptyView: caught Throwable", ignored);
            }
            items.add(item);
        } catch (Throwable t) {
            QuantaLog.d("PluginEngine", "add empty filter view failed: " + t);
        }
    }


    private static void updateCounts() {
        try {
            if (bars.isEmpty() || pillDefs.isEmpty()) return;
            if (countsCache != null) animateCounts(countsCache);
            requestCounts();
        } catch (Throwable t) {
            QuantaLog.e("PluginEngine", "failed to update pill counts", t);
        }
    }

    private static void requestCounts() {
        synchronized (QuantaPills.class) {
            if (countsComputing) return;
            if (countsCache != null
                    && System.currentTimeMillis() - countsAt < 5000) return;
            countsComputing = true;
        }
        QuantaClient.newThread(() -> {
            try {
                long start = System.currentTimeMillis();
                Map<Integer, Integer> counts = computeCounts();
                boolean changed = !counts.equals(countsCache);
                countsCache = counts;
                countsAt = System.currentTimeMillis();
                QuantaLog.d("plist", "counts computed in " + (System.currentTimeMillis() - start) + "ms");
                QuantaClient.post(handler, () -> {
                    animateCounts(counts);
                    if (changed) schedulePageRefresh();
                });
            } catch (Throwable t) {
                QuantaLog.e("PluginEngine", "pill counts background failed", t);
            } finally {
                synchronized (QuantaPills.class) {
                    countsComputing = false;
                }
            }
        }, "QuantaPills-counts").start();
    }

    private static Map<Integer, Integer> computeCounts() {
        Map<Integer, Integer> counts = new HashMap<>();
        for (int i = 0; i < 7; i++) counts.put(i, 0);
        if (presetScope() != null) {
            for (int id : new int[]{0, 1, 2, 3, 6}) {
                counts.put(id, pluginsInFilter(id).size());
            }
            QuantaLog.i("PluginEngine", "[presets] list counts preset="
                + presetScopeId + " all=" + counts.get(0)
                + " enabled=" + counts.get(1)
                + " disabled=" + counts.get(2)
                + " recent=" + counts.get(3));
        } else {
            QuantaPluginCache.invalidateCounts();
            int[] base = QuantaPluginCache.getCounts();
            for (int i = 0; i < Math.min(7, base.length); i++) counts.put(i, base[i]);
            QuantaLog.i("PluginEngine", "[recent] list counts scope=all"
                + " all=" + counts.get(0) + " recent=" + counts.get(3));
        }
        List<Custom> customs = customPills();
        if (!customs.isEmpty()) {
            Set<String> installed = new HashSet<>();
            for (Object plugin : plugins()) {
                String id = pluginString(plugin, "getId");
                if (id != null) installed.add(id);
            }
            Set<String> scope = presetScope();
            for (Custom custom : customs) {
                int count = 0;
                for (String id : custom.plugins) {
                    if (installed.contains(id)
                            && (scope == null || scope.contains(id))) count++;
                }
                counts.put(custom.id, count);
            }
        }
        return counts;
    }

    private static void applyCounts() {
        for (Bar bar : bars) {
            if (bar.tabsView == null) continue;
            for (Pill def : pillDefs) {
                tabsCall(bar.tabsView, "notifyTabCounterChanged",
                    new Class<?>[]{int.class}, def.id);
            }
            tabsCall(bar.tabsView, "checkTabsCounter");
            fitTabsWidth(bar);
            QuantaClient.post(handler, () -> {
                if (bar.tabsView instanceof View) ((View) bar.tabsView).requestLayout();
                fitTabsWidth(bar);
            });
        }
    }

    private static void animateCounts(Map<Integer, Integer> counts) {
        if (bars.isEmpty() || pillDefs.isEmpty()) return;
        if (reorderMode) return;
        if (hideEmpty()) {
            List<Pill> visible = orderedPills();
            boolean same = visible.size() == pillDefs.size();
            for (int i = 0; same && i < visible.size(); i++) {
                same = visible.get(i).id == pillDefs.get(i).id;
            }
            if (!same) {
                QuantaLog.i("PluginEngine", "pill hide-empty rebuild pills="
                    + visible.size());
                rebuild();
                return;
            }
        }
        applyCounts();
    }

    private static JSONArray storedArray(String key) {
        Object value = QuantaConfig.get(key);
        try {
            if (value instanceof JSONArray) return (JSONArray) value;
            if (value instanceof String && !((String) value).isEmpty()) {
                return new JSONArray((String) value);
            }
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaPills", "storedArray: caught Throwable", ignored);
        }
        return new JSONArray();
    }

    private static List<Custom> customPills() {
        List<Custom> out = new ArrayList<>();
        JSONArray array = storedArray("custom_pills");
        for (int i = 0; i < array.length(); i++) {
            JSONObject object = array.optJSONObject(i);
            if (object == null || !object.has("id") || object.optString("name").isEmpty()) continue;
            Custom custom = new Custom();
            custom.id = object.optInt("id");
            custom.name = object.optString("name");
            JSONArray plugins = object.optJSONArray("plugins");
            if (plugins != null) {
                for (int j = 0; j < plugins.length(); j++) custom.plugins.add(plugins.optString(j));
            }
            out.add(custom);
        }
        return out;
    }

    private static List<Integer> pillOrder() {
        List<Integer> out = new ArrayList<>();
        JSONArray array = storedArray("pill_order");
        for (int i = 0; i < array.length(); i++) out.add(array.optInt(i));
        return out;
    }

    private static Set<Integer> deletedPills() {
        Set<Integer> out = new HashSet<>();
        JSONArray array = storedArray("deleted_pills");
        for (int i = 0; i < array.length(); i++) out.add(array.optInt(i));
        return out;
    }

    private static void saveData(List<Custom> customs, List<Integer> order) {
        saveData(customs, order, null);
    }

    private static void saveData(List<Custom> customs, List<Integer> order, Set<Integer> deleted) {
        try {
            JSONArray customArray = new JSONArray();
            if (customs != null) {
                for (Custom custom : customs) {
                    JSONObject object = new JSONObject();
                    object.put("id", custom.id);
                    object.put("name", custom.name);
                    object.put("plugins", new JSONArray(custom.plugins));
                    customArray.put(object);
                }
                QuantaConfig.set("custom_pills", customArray);
            }
            JSONArray orderArray = new JSONArray();
            if (order != null) {
                for (int id : order) orderArray.put(id);
                QuantaConfig.set("pill_order", orderArray);
            }
            JSONArray deletedArray = new JSONArray();
            if (deleted != null) {
                for (int id : deleted) deletedArray.put(id);
                QuantaConfig.set("deleted_pills", deletedArray);
            }
        } catch (Throwable t) {
            QuantaLog.e("PluginEngine", "save pill data failed", t);
        }
    }

    private static void rebuild() {
        if (bars.isEmpty()) return;
        pillDefs.clear();
        pillDefs.addAll(orderedPills());
        if (pillIndex(currentFilter) < 0) {
            currentFilter = openingFilter();
            persistLast(currentFilter);
            syncFilter();
        }
        for (Bar bar : bars) populateTabs(bar);
        updateStates();
        rebuildPager();
        updateCounts();
        if (pager == null) refreshList();
    }

    private static void toggleReorder(View view) {
        if (view != null) haptic(view);
        if (reorderMode) exitReorder();
        else enterReorder();
    }

    private static void enterReorder() {
                reorderMode = true;
        setTabsEditing(true);
        for (Bar bar : bars) populateTabs(bar);
        updateStates();
        QuantaLog.i("PluginEngine", "pill reorder mode entered");
    }

    private static void exitReorder() {
        reorderMode = false;
        setTabsEditing(false);
        saveOrder();
        for (Bar bar : bars) populateTabs(bar);
        updateStates();
        rebuildPager();
        updateCounts();
        QuantaLog.i("PluginEngine", "pill reorder mode exited, order saved");
    }

    private static void saveOrder() {
        List<Integer> order = new ArrayList<>();
        for (Pill pill : pillDefs) order.add(pill.id);
        for (Pill pill : allOrderedPills()) {
            if (!order.contains(pill.id)) order.add(pill.id);
        }
        saveData(null, order);
    }

    private static void resetOrder() {
        try {
            if (reorderMode) exitReorder();
            List<Integer> defaults = new ArrayList<>();
            for (Pill pill : defaultPills()) defaults.add(pill.id);
            saveData(null, defaults, new HashSet<>());
            rebuild();
            QuantaLog.i("PluginEngine", "pill order reset to default");
        } catch (Throwable t) {
            QuantaLog.e("PluginEngine", "reset pill order failed", t);
        }
    }

    private static Object controller() {
        if (controller != null) return controller;
        try {
            Class<?> cls = Class.forName("com.exteragram.messenger.plugins.PluginsController");
            controller = cls.getMethod("getInstance").invoke(null);
            pluginsMethod = cls.getMethod("getPlugins");
            Class<?> callback = Class.forName("org.telegram.messenger.Utilities$Callback");
            deletePluginMethod = cls.getMethod("deletePlugin", String.class, callback);
        } catch (Throwable t) {
            QuantaLog.e("PluginEngine", "plugins controller failed", t);
        }
        return controller;
    }

    private static List<Object> plugins() {
        List<Object> out = new ArrayList<>();
        try {
            Object ctrl = controller();
            if (ctrl == null) return out;
            Map<?, ?> map = (Map<?, ?>) pluginsMethod.invoke(ctrl);
            out.addAll(map.values());
        } catch (Throwable t) {
            QuantaLog.e("PluginEngine", "plugins list failed", t);
        }
        return out;
    }

    private static Object pluginCall(Object plugin, String name) {
        try {
            String key = plugin.getClass().getName() + "#" + name;
            Method method = pluginMethods.get(key);
            if (method == null) {
                method = plugin.getClass().getMethod(name);
                pluginMethods.put(key, method);
            }
            return method.invoke(plugin);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaPills", "pluginCall: caught Throwable", t);
            return null;
        }
    }

    private static String pluginString(Object plugin, String name) {
        Object value = pluginCall(plugin, name);
        return value == null ? null : String.valueOf(value);
    }

    private static boolean matchesFilter(Object plugin, int filterId) {
        Set<String> scope = presetScope();
        if (scope != null
                && !scope.contains(pluginString(plugin, "getId"))) {
            return false;
        }
        if (filterId == 0) return true;
        if (filterId == 1) return Boolean.TRUE.equals(pluginCall(plugin, "isEnabled"));
        if (filterId == 2) return !Boolean.TRUE.equals(pluginCall(plugin, "isEnabled"));
        if (filterId == 3) return QuantaPluginCache.isRecentlyUpdated(plugin);
        if (filterId == 6) return QuantaPluginCache.isQuantaPlugin(plugin);
        if (filterId >= 1000) {
            String id = pluginString(plugin, "getId");
            for (Custom custom : customPills()) {
                if (custom.id == filterId) return custom.plugins.contains(id);
            }
        }
        return false;
    }

    private static List<Object> pluginsInFilter(int filterId) {
        List<Object> out = new ArrayList<>();
        for (Object plugin : plugins()) if (matchesFilter(plugin, filterId)) out.add(plugin);
        return out;
    }

    private static String filterName(int filterId) {
        for (Pill pill : pillDefs) if (pill.id == filterId) return pill.base;
        return "";
    }

    private static void showMenu(int filterId, View anchor) {
        try {
            ActionBarPopupWindow.ActionBarPopupWindowLayout popupLayout =
                new ActionBarPopupWindow.ActionBarPopupWindowLayout(
                    context(), resId("drawable", "popup_fixed_alert2"), null);
            ActionBarPopupWindow[] popup = new ActionBarPopupWindow[1];
            boolean hasReorder = pillDefs.size() > 1;
            if (hasReorder) {
                addMenuItem(popupLayout, popup, true, false,
                    str(QuantaStrings.REORDER, "Reorder"), "tabs_reorder",
                    () -> enterReorder());
            }
            if (filterId >= 1000) {
                addMenuItem(popupLayout, popup, !hasReorder, false,
                    str(QuantaStrings.EDIT_PILL, "Edit pill"), "msg_edit",
                    () -> showSheet(filterId));
                addMenuItem(popupLayout, popup, false, false,
                    str(QuantaStrings.SHARE_PILL, "Share"), "msg_shareout",
                    () -> exportPill(filterId));
                addMenuItem(popupLayout, popup, false, true,
                    str(QuantaStrings.DELETE_PILL, "Delete pill"), "msg_delete",
                    () -> confirm(str(QuantaStrings.DELETE_PILL, "Delete pill"),
                        str(QuantaStrings.DELETE_PILL_CONFIRM,
                            "Delete this pill? Installed plugins are not affected."),
                        str(QuantaStrings.DELETE, "Delete"), () -> deletePill(filterId)));
            } else {
                addMenuItem(popupLayout, popup, !hasReorder, false,
                    str(QuantaStrings.EXPORT_PLUGINS_IN_FILTER, "Export Plugins"), "msg_shareout",
                    () -> exportPill(filterId));
                addMenuItem(popupLayout, popup, false, true,
                    str(QuantaStrings.DELETE_PLUGINS_IN_FILTER, "Delete Plugins"), "msg_delete",
                    () -> pickDelete(filterId));
            }
            popup[0] = new ActionBarPopupWindow(popupLayout, -2, -2);
            popup[0].setOutsideTouchable(true);
            popup[0].setClippingEnabled(true);
            popup[0].setAnimationStyle(resId("style", "PopupContextAnimation"));
            popup[0].setFocusable(true);
            int[] location = new int[2];
            anchor.getLocationInWindow(location);
            popup[0].showAtLocation(anchor, Gravity.LEFT | Gravity.TOP,
                location[0], location[1] + anchor.getHeight());
        } catch (Throwable t) {
            QuantaLog.e("PluginEngine", "error showing filter menu", t);
        }
    }

    private static void addMenuItem(ActionBarPopupWindow.ActionBarPopupWindowLayout layout,
                                    ActionBarPopupWindow[] popup, boolean top, boolean red,
                                    String text, String icon, Runnable action) {
        ActionBarMenuSubItem item = org.telegram.ui.ActionBar.ActionBarMenuItem.addItem(
            top, red, layout, resId("drawable", icon), text, false, null);
        if (red) {
            item.setColors(themeColor("key_text_RedBold"), themeColor("key_text_RedRegular"));
        }
        item.setOnClickListener(v -> {
            if (popup[0] != null) popup[0].dismiss();
            action.run();
        });
    }

    private static void deletePill(int filterId) {
        if (pillDefs.size() <= 1) return;
        List<Custom> customs = customPills();
        customs.removeIf(custom -> custom.id == filterId);
        Set<Integer> deleted = deletedPills();
        if (filterId < 1000) deleted.add(filterId);
        List<Integer> order = pillOrder();
        order.removeIf(id -> id == filterId);
        if (currentFilter == filterId) {
            for (Pill pill : pillDefs) {
                if (pill.id != filterId) {
                    currentFilter = pill.id;
                    break;
                }
            }
            syncFilter();
        }
        saveData(customs, order.isEmpty() ? null : order, deleted);
        rebuild();
    }

    private static void showSheet(Integer editId) {
        try {
            if (context() == null) return;
            Custom editing = null;
            if (editId != null) {
                for (Custom custom : customPills()) if (custom.id == editId) editing = custom;
            }
            JSONArray entries = new JSONArray();
            for (Object plugin : plugins()) {
                JSONObject entry = new JSONObject();
                entry.put("id", pluginString(plugin, "getId"));
                entry.put("name", pluginString(plugin, "getName"));
                String author = pluginString(plugin, "getAuthor");
                entry.put("author", author == null ? "" : author);
                Object pack = pluginCall(plugin, "getPack");
                entry.put("pack", pack == null ? JSONObject.NULL : String.valueOf(pack));
                Object index = pluginCall(plugin, "getIndex");
                entry.put("index", index instanceof Number ? ((Number) index).intValue() : -1);
                entries.put(entry);
            }
            JSONObject data = new JSONObject();
            data.put("title", editing != null
                ? str(QuantaStrings.EDIT_PILL, "Edit pill") : str(QuantaStrings.NEW_PILL, "New pill"));
            data.put("nameHint", str(QuantaStrings.PILL_NAME, "Pill name"));
            data.put("addPlugins", str(QuantaStrings.ADD_PLUGINS, "Add plugins"));
            data.put("doneText", editing != null
                ? str(QuantaStrings.SAVE, "Save") : str(QuantaStrings.CREATE_PILL, "Create"));
            data.put("nameCannotBeEmpty", str(QuantaStrings.NAME_CANNOT_BE_EMPTY, "Name cannot be empty."));
            data.put("selectAll", str(QuantaStrings.SELECT_ALL, "Select all"));
            data.put("deselectAll", str(QuantaStrings.DESELECT_ALL, "Deselect All"));
            data.put("pickerDone", str(QuantaStrings.FILTER_DONE, "Done"));
            data.put("initialName", editing == null ? "" : editing.name);
            data.put("preselected", editing == null ? "" : join(editing.plugins));
            data.put("account", UserConfig.selectedAccount);
            data.put("plugins", entries);
            final Custom editingFinal = editing;
            QuantaCustomPill.show(context(), data.toString(), () -> {
                try {
                    String result = QuantaCustomPill.pollResult();
                    if (result == null) return;
                    int split = result.indexOf('\n');
                    String name = split < 0 ? result : result.substring(0, split);
                    String csv = split < 0 ? "" : result.substring(split + 1);
                    List<String> ids = new ArrayList<>();
                    for (String id : csv.split(",")) if (!id.isEmpty()) ids.add(id);
                    List<Custom> customs = customPills();
                    if (editingFinal != null) {
                        for (Custom custom : customs) {
                            if (custom.id == editingFinal.id) {
                                custom.name = name;
                                custom.plugins.clear();
                                custom.plugins.addAll(ids);
                            }
                        }
                    } else {
                        Custom custom = new Custom();
                        int max = 999;
                        for (Custom existing : customs) max = Math.max(max, existing.id);
                        custom.id = max + 1;
                        custom.name = name;
                        custom.plugins.addAll(ids);
                        customs.add(custom);
                    }
                    saveData(customs, null);
                    QuantaClient.post(handler, () -> {
                        rebuild();
                        if (editingFinal != null && currentFilter == editingFinal.id) syncFilter();
                    });
                } catch (Throwable t) {
                    QuantaLog.e("PluginEngine", "custom pill done failed", t);
                }
            });
        } catch (Throwable t) {
            QuantaLog.e("PluginEngine", "show custom pill sheet failed", t);
        }
    }

    private static void confirm(String title, String message, String positive, Runnable action) {
        try {
            if (context() == null) {
                action.run();
                return;
            }
            Class<?> builderClass = Class.forName("org.telegram.ui.ActionBar.AlertDialog$Builder");
            Object builder = builderClass.getConstructor(Context.class).newInstance(context());
            builderClass.getMethod("setTitle", CharSequence.class).invoke(builder, title);
            builderClass.getMethod("setMessage", CharSequence.class).invoke(builder, message);
            Class<?> listenerClass = Class.forName(
                "org.telegram.ui.ActionBar.AlertDialog$OnButtonClickListener");
            Object listener = Proxy.newProxyInstance(listenerClass.getClassLoader(),
                new Class<?>[]{listenerClass}, (proxy, method, args) -> {
                    Object objectResult = com.quanta.core.QuantaClient.proxyObjectMethod(proxy, method, args);
                    if (objectResult != com.quanta.core.QuantaClient.proxyUnhandled) return objectResult;
                    if (method.getName().equals("onClick")) action.run();
                    return com.quanta.core.QuantaClient.proxyDefault(method);
                });
            builderClass.getMethod("setPositiveButton", CharSequence.class, listenerClass)
                .invoke(builder, positive, listener);
            builderClass.getMethod("setNegativeButton", CharSequence.class, listenerClass)
                .invoke(builder, str(QuantaStrings.CANCEL, "Cancel"), null);
            QuantaClient.post(handler, () -> {
                try {
                    builderClass.getMethod("show").invoke(builder);
                } catch (Throwable t) {
                    QuantaLog.e("PluginEngine", "confirm show failed", t);
                }
            });
        } catch (Throwable t) {
            QuantaLog.e("PluginEngine", "confirm failed", t);
        }
    }

    private static void bulletin(String text, String raw) {
        try {
            Object activity = activity();
            if (activity == null) return;
            Class<?> factoryClass = Class.forName("org.telegram.ui.Components.BulletinFactory");
            Class<?> fragmentClass = Class.forName("org.telegram.ui.ActionBar.BaseFragment");
            Object factory = factoryClass.getMethod("of", fragmentClass).invoke(null, activity);
            Object bulletin;
            if (raw.equals("error")) {
                bulletin = factoryClass.getMethod("createErrorBulletin", CharSequence.class)
                    .invoke(factory, text);
            } else {
                bulletin = factoryClass.getMethod("createSimpleBulletin", int.class, CharSequence.class)
                    .invoke(factory, resId("raw", raw), text);
            }
            bulletin.getClass().getMethod("show").invoke(bulletin);
        } catch (Throwable t) {
            QuantaLog.e("PluginEngine", "bulletin failed", t);
        }
    }

    private static void exportPill(int filterId) {
        List<Object> matched = pluginsInFilter(filterId);
        if (matched.isEmpty()) {
            bulletin(str(QuantaStrings.NO_PLUGINS_IN_FILTER, "No plugins in this filter"), "info");
            return;
        }
        Custom pillData = null;
        if (filterId >= 1000) {
            for (Custom custom : customPills()) if (custom.id == filterId) pillData = custom;
        }
        final Custom pillFinal = pillData;
        String name = filterName(filterId);
        new SelectorSheet(context(), matched,
            pillData != null ? str(QuantaStrings.SHARE_PILL, "Share")
                : str(QuantaStrings.EXPORT_PLUGINS_IN_FILTER, "Export Plugins"),
            str(QuantaStrings.SELECT_PLUGINS_SUBTITLE, "Choose which plugins to export from {filter}")
                .replace("{filter}", name),
            pillData != null ? str(QuantaStrings.SHARE, "Share") : str(QuantaStrings.EXPORT, "Export"),
            selected -> {
                if (!selected.isEmpty()) {
                    exportPlugins(selected,
                        pillFinal != null ? pillFinal.name + " pill" : name, pillFinal, null);
                }
            }).show();
    }

    private static void pickDelete(int filterId) {
        List<Object> matched = pluginsInFilter(filterId);
        if (matched.isEmpty()) {
            bulletin(str(QuantaStrings.NO_PLUGINS_IN_FILTER, "No plugins in this filter"), "info");
            return;
        }
        new SelectorSheet(context(), matched,
            str(QuantaStrings.SELECT_PLUGINS_TO_DELETE, "Select Plugins to Delete"),
            str(QuantaStrings.SELECT_PLUGINS_TO_DELETE_SUBTITLE,
                "Choose which plugins to remove from {filter}").replace("{filter}", filterName(filterId)),
            str(QuantaStrings.DELETE, "Delete"),
            selected -> {
                if (!selected.isEmpty()) deletePlugins(selected);
            }).show();
    }

    private interface SelectionAction {
        void run(List<String> selected);
    }

    private static class SelectorSheet extends BottomSheet {
        private final List<Object> entries;
        private final Set<Integer> selected = new HashSet<>();
        private final List<CheckBox2> checkboxes = new ArrayList<>();
        private TextView selectAllView;

        SelectorSheet(Context context, List<Object> entries, String title, String subtitle,
                      String actionText, SelectionAction action) {
            super(context, true);
            fixNavigationBar();
            setApplyTopPadding(false);
            setApplyBottomPadding(false);
            this.entries = entries;
            setCustomView(createView(context, title, subtitle, actionText, action));
        }

        private View createView(Context context, String title, String subtitle,
                                String actionText, SelectionAction action) {
            FrameLayout root = QuantaCustomPill.sheetRoot(context);
            NestedScrollView scroll = new NestedScrollView(context);
            root.addView(scroll, QuantaCustomPill.frameLp(-1, -1, Gravity.TOP, 0, 0, 0, 0));
            LinearLayout content = new LinearLayout(context);
            content.setOrientation(LinearLayout.VERTICAL);
            scroll.addView(content);
            content.addView(QuantaCustomPill.dragHandle(context),
                QuantaCustomPill.linearLp(36, 4, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 10, 0, 14));
            LinearLayout header = new LinearLayout(context);
            header.setOrientation(LinearLayout.HORIZONTAL);
            header.setGravity(Gravity.CENTER_VERTICAL);
            content.addView(header, QuantaCustomPill.linearLp(-1, -2, 0, 16, 0, 16, 0));
            LinearLayout titles = new LinearLayout(context);
            titles.setOrientation(LinearLayout.VERTICAL);
            header.addView(titles, QuantaCustomPill.linearLpW(0, -2, 1f, Gravity.CENTER_VERTICAL, 0, 0, 0, 0));
            titles.addView(QuantaCustomPill.sheetTitle(context, title));
            TextView subtitleView = new TextView(context);
            subtitleView.setText(subtitle);
            subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            subtitleView.setTextColor(Theme.getColor(Theme.key_dialogTextGray3));
            titles.addView(subtitleView, QuantaCustomPill.linearLp(-2, -2, 0, 0, 2, 0, 0));
            selectAllView = new TextView(context);
            selectAllView.setText(str(QuantaStrings.SELECT_ALL, "Select all"));
            selectAllView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            selectAllView.setTypeface(AndroidUtilities.bold());
            selectAllView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText));
            selectAllView.setGravity(Gravity.CENTER);
            selectAllView.setBackground(Theme.createRoundRectDrawable(
                dp(18), Theme.getColor(Theme.key_windowBackgroundWhite)));
            selectAllView.setPadding(dp(14), 0, dp(14), 0);
            header.addView(selectAllView, QuantaCustomPill.linearLp(-2, 36, 0, 8, 0, 0, 0));
            selectAllView.setOnClickListener(v -> {
                boolean all = selected.size() == entries.size();
                selected.clear();
                for (int i = 0; i < entries.size(); i++) {
                    if (!all) selected.add(i);
                    checkboxes.get(i).setChecked(!all, true);
                }
                updateSelectAll();
            });
            LinearLayout card = QuantaCustomPill.whiteCard(context);
            content.addView(card, QuantaCustomPill.linearLp(-1, -2, 0, 16, 16, 16, 0));
            for (int i = 0; i < entries.size(); i++) {
                final int index = i;
                LinearLayout row = new LinearLayout(context);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setClickable(true);
                row.setPadding(dp(14), 0, dp(14), 0);
                card.addView(row, new LinearLayout.LayoutParams(-1, dp(44)));
                TextView nameView = new TextView(context);
                nameView.setText(pluginString(entries.get(i), "getName"));
                nameView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
                nameView.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
                nameView.setGravity(Gravity.CENTER_VERTICAL);
                row.addView(nameView, new LinearLayout.LayoutParams(0, -1, 1f));
                CheckBox2 checkbox = new CheckBox2(context, 21, resourcesProvider);
                checkbox.setColor(Theme.key_dialogRoundCheckBox,
                    Theme.key_checkboxDisabled, Theme.key_dialogRoundCheckBoxCheck);
                checkbox.setDrawUnchecked(true);
                checkbox.setDrawBackgroundAsArc(10);
                checkbox.setChecked(false, false);
                checkboxes.add(checkbox);
                row.addView(checkbox, new LinearLayout.LayoutParams(dp(24), dp(24)));
                row.setOnClickListener(v -> {
                    haptic(v);
                    boolean nowSelected = !selected.contains(index);
                    if (nowSelected) selected.add(index);
                    else selected.remove(index);
                    checkbox.setChecked(nowSelected, true);
                    updateSelectAll();
                });
            }
            content.setPadding(0, 0, 0, dp(100));
            LinearLayout footer = QuantaCustomPill.pinnedFooter(context);
            root.addView(footer, QuantaCustomPill.frameLp(-1, -2, Gravity.BOTTOM, 0, 0, 0, 0));
            TextView actionButton = QuantaCustomPill.saveButton(context, actionText);
            actionButton.setSingleLine(true);
            actionButton.setOnClickListener(v -> {
                List<String> ids = new ArrayList<>();
                for (int i = 0; i < entries.size(); i++) {
                    if (selected.contains(i)) ids.add(pluginString(entries.get(i), "getId"));
                }
                action.run(ids);
                dismiss();
            });
            footer.addView(actionButton, QuantaCustomPill.linearLp(-1, 50, Gravity.CENTER_VERTICAL, 0, 0, 0, 0));
            return root;
        }

        private void updateSelectAll() {
            selectAllView.setText(selected.size() == entries.size()
                ? str(QuantaStrings.DESELECT_ALL, "Deselect All")
                : str(QuantaStrings.SELECT_ALL, "Select all"));
        }
    }

    public static boolean importPill(String name, String pluginsJson) {
        QuantaLog.i("PluginEngine", "import pill tapped name=" + name);
        try {
            List<Custom> customs = customPills();
            for (Custom custom : customs) {
                if (custom.name.equals(name)) {
                    QuantaLog.d("PluginEngine",
                        "pill already exists, only its plugins imported");
                    return false;
                }
            }
            Custom custom = new Custom();
            int max = 999;
            for (Custom existing : customs) max = Math.max(max, existing.id);
            custom.id = max + 1;
            custom.name = name;
            JSONArray members = new JSONArray(pluginsJson);
            for (int i = 0; i < members.length(); i++) {
                String member = members.optString(i, "");
                if (!member.isEmpty() && !custom.plugins.contains(member)) {
                    custom.plugins.add(member);
                }
            }
            customs.add(custom);
            saveData(customs, null);
            QuantaClient.post(handler, () -> rebuild());
            QuantaLog.i("PluginEngine", "installed shared pill '" + name + "'");
            return true;
        } catch (Throwable t) {
            QuantaLog.e("PluginEngine", "install shared pill failed", t);
            return false;
        }
    }

    public static void exportAllPlugins(String settingsJson) {
        QuantaLog.i("PluginEngine", "export all plugins tapped includeSettings="
            + (settingsJson != null));
        try {
            List<String> ids = new ArrayList<>();
            for (Object plugin : plugins()) {
                String id = pluginString(plugin, "getId");
                if (id != null && !id.isEmpty()) ids.add(id);
            }
            if (ids.isEmpty()) {
                QuantaLog.w("PluginEngine", "no plugins to export");
                QuantaClient.post(handler, () -> bulletin(
                    str(QuantaStrings.NO_PLUGINS_TO_EXPORT, "No plugins to export"), "error"));
                return;
            }
            QuantaLog.i("PluginEngine", "exporting " + ids.size() + " plugins");
            exportPlugins(ids, "Plugins Backup", null, settingsJson);
        } catch (Throwable t) {
            QuantaLog.e("PluginEngine", "error exporting plugins", t);
            QuantaClient.post(handler, () -> bulletin(
                str(QuantaStrings.FAILED_TO_EXPORT_PLUGINS, "Failed to export plugins"), "error"));
        }
    }

    private static void exportPlugins(List<String> ids, String prefix, Custom pillData,
            String settingsJson) {
        if (!exportRunning.compareAndSet(false, true)) {
            QuantaLog.i("PluginEngine", "export plugins ignored: already running");
            return;
        }
        Context activityContext = context();
        final Context context = activityContext == null ? null
            : activityContext.getApplicationContext();
        if (context == null) {
            exportRunning.set(false);
            QuantaLog.e("PluginEngine", "export plugins failed: no context");
            QuantaClient.post(handler, () -> bulletin(
                str(QuantaStrings.FAILED_TO_EXPORT_PLUGINS, "Failed to export plugins"), "error"));
            return;
        }
        QuantaLog.i("PluginEngine", "export plugins started count=" + ids.size()
            + " includeSettings=" + (settingsJson != null));
        final Object[] loading = com.quanta.core.QuantaClient.showLoading(
            activityContext, "export plugins");
        QuantaClient.newThread(() -> {
            try {
                File cacheDir = context.getExternalCacheDir();
                if (cacheDir == null) cacheDir = context.getCacheDir();
                String random = randomString(4);
                String timestamp = new SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.US).format(new Date());
                File zipFile = new File(cacheDir, prefix + " " + timestamp + " " + random + ".plugins");
                if (zipFile.exists()) zipFile.delete();
                int exported = 0;
                try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(zipFile))) {
                    zip.setLevel(Deflater.BEST_COMPRESSION);
                    if (settingsJson != null) {
                        zip.putNextEntry(new ZipEntry("plugin-settings.backup"));
                        zip.write(settingsJson.getBytes("UTF-8"));
                        zip.closeEntry();
                        QuantaLog.i("PluginEngine",
                            "export settings entry written bytes="
                            + settingsJson.length());
                    }
                    if (pillData != null) {
                        JSONObject pill = new JSONObject();
                        pill.put("type", "quanta-pill");
                        pill.put("v", 1);
                        pill.put("name", pillData.name);
                        pill.put("plugins", new JSONArray(pillData.plugins));
                        zip.putNextEntry(new ZipEntry("pill.json"));
                        zip.write(pill.toString().getBytes("UTF-8"));
                        zip.closeEntry();
                    }
                    for (String id : ids) {
                        File archive = null;
                        try {
                            File source = QuantaPluginCache.pluginSource(id);
                            if (source == null) continue;
                            File pluginFile = source;
                            if (source.isDirectory()) {
                                archive = File.createTempFile("quanta-" + id + "-", ".elyx", cacheDir);
                                zipDirectory(source, archive);
                                pluginFile = archive;
                            }
                            addToZip(zip, pluginFile,
                                source.isDirectory() ? id + ".elyx" : source.getName());
                            exported++;
                        } catch (Throwable t) {
                            QuantaLog.e("PluginEngine", "failed to export " + id, t);
                        } finally {
                            if (archive != null) archive.delete();
                        }
                    }
                }
                if (exported == 0) {
                    finishExport(loading, () -> bulletin(
                        str(QuantaStrings.NO_PLUGINS_EXPORTED, "No plugins were exported"), "error"));
                    return;
                }
                int exportedFinal = exported;
                finishExport(loading, () -> {
                    shareFile(context, zipFile);
                    bulletin(str(QuantaStrings.EXPORTED_PLUGINS_COUNT, "Exported {count} plugins")
                        .replace("{count}", String.valueOf(exportedFinal)), "done");
                });
                QuantaLog.i("PluginEngine", "exported " + exported + " plugins");
            } catch (Throwable t) {
                QuantaLog.e("PluginEngine", "error exporting plugins", t);
                finishExport(loading, () -> bulletin(
                    str(QuantaStrings.FAILED_TO_EXPORT_PLUGINS, "Failed to export plugins"), "error"));
            }
        }, "QuantaPills-export").start();
    }

    private static void finishExport(Object[] loading, Runnable action) {
        com.quanta.core.QuantaClient.dismissLoading(loading, "export plugins",
            () -> {
                exportRunning.set(false);
                action.run();
            });
    }

    private static void addToZip(ZipOutputStream zip, File file, String name) throws Exception {
        zip.putNextEntry(new ZipEntry(name));
        try (FileInputStream input = new FileInputStream(file)) {
            byte[] buffer = new byte[65536];
            int read;
            while ((read = input.read(buffer)) > 0) zip.write(buffer, 0, read);
        }
        zip.closeEntry();
    }

    private static void zipDirectory(File dir, File archive) throws Exception {
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(archive))) {
            zip.setLevel(Deflater.BEST_COMPRESSION);
            zipDirectory(dir, dir, zip);
        }
    }

    private static void zipDirectory(File root, File dir, ZipOutputStream zip) throws Exception {
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File file : files) {
            if (file.isDirectory()) {
                zipDirectory(root, file, zip);
            } else if (file.isFile()) {
                String name = root.toURI().relativize(file.toURI()).getPath();
                addToZip(zip, file, name);
            }
        }
    }

    private static String randomString(int length) {
        String chars = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
        StringBuilder out = new StringBuilder();
        Random random = new Random();
        for (int i = 0; i < length; i++) out.append(chars.charAt(random.nextInt(chars.length())));
        return out.toString();
    }

    private static void shareFile(Context context, File file) {
        try {
            if (context == null) {
                QuantaLog.e("PluginEngine", "share failed: no context");
                return;
            }
            Context app = context.getApplicationContext();
            Class<?> launch = Class.forName("org.telegram.ui.LaunchActivity");
            Intent intent = new Intent(app, launch);
            intent.setAction(Intent.ACTION_SEND);
            intent.setType("application/octet-stream");
            intent.putExtra(Intent.EXTRA_STREAM, Uri.fromFile(file));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            app.startActivity(intent);
        } catch (Throwable t) {
            QuantaLog.e("PluginEngine", "share failed", t);
        }
    }

    private static void deletePlugins(List<String> ids) {
        if (!deleteRunning.compareAndSet(false, true)) {
            QuantaLog.i("PluginEngine", "delete plugins ignored: already running");
            return;
        }
        Object[] loading = com.quanta.core.QuantaClient.showLoading(
            context(), "delete plugins");
        try {
            Object ctrl = controller();
            int count = ids.size();
            long start = System.currentTimeMillis();
            QuantaLog.i("PluginEngine", "deleting " + count + " plugins");
            deleteNext(ctrl, ids, 0, null, start, loading);
        } catch (Throwable t) {
            QuantaLog.e("PluginEngine", "error deleting plugins", t);
            com.quanta.core.QuantaClient.dismissLoading(loading, "delete plugins",
                () -> {
                    deleteRunning.set(false);
                    bulletin(str(QuantaStrings.FAILED_TO_DELETE_PLUGINS,
                        "Failed to delete plugins"), "error");
                });
        }
    }

    private static void deleteNext(Object ctrl, List<String> ids, int index, String error, long start, Object[] loading) {
        if (index >= ids.size()) {
            com.quanta.core.QuantaClient.dismissLoading(loading, "delete plugins", () -> {
                deleteRunning.set(false);
                refreshList();
                if (error != null) {
                    bulletin(error, "error");
                    QuantaLog.e("PluginEngine", "plugin delete error: " + error);
                } else {
                    bulletin(str(QuantaStrings.DELETED_PLUGINS_COUNT, "Deleted {count} plugins")
                        .replace("{count}", String.valueOf(ids.size())), "done");
                    QuantaLog.i("PluginEngine", "deleted " + ids.size() + " plugins in "
                        + (System.currentTimeMillis() - start) + "ms");
                }
                updateCounts();
                updateStates();
            });
            return;
        }
        try {
            Class<?> callbackClass = Class.forName("org.telegram.messenger.Utilities$Callback");
            Object callback = Proxy.newProxyInstance(callbackClass.getClassLoader(),
                new Class<?>[]{callbackClass}, (proxy, method, args) -> {
                    Object objectResult = com.quanta.core.QuantaClient.proxyObjectMethod(proxy, method, args);
                    if (objectResult != com.quanta.core.QuantaClient.proxyUnhandled) return objectResult;
                    if (method.getName().equals("run")) {
                        String nextError = error;
                        if (args != null && args.length > 0 && args[0] != null && nextError == null) {
                            nextError = String.valueOf(args[0]);
                        }
                        deleteNext(ctrl, ids, index + 1, nextError, start, loading);
                    }
                    return com.quanta.core.QuantaClient.proxyDefault(method);
                });
            deletePluginMethod.invoke(ctrl, ids.get(index), callback);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaPills", "deleteNext: caught Throwable", t);
            deleteNext(ctrl, ids, index + 1, error == null ? String.valueOf(t) : error, start, loading);
        }
    }
}
