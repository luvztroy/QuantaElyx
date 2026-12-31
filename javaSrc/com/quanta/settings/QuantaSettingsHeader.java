package com.quanta.settings;

import com.quanta.core.QuantaClient;
import com.quanta.core.QuantaLog;
import com.quanta.core.QuantaStrings;


import android.content.Context;
import android.graphics.Typeface;
import android.text.Html;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;


import java.lang.reflect.Field;
import java.lang.reflect.Method;

public class QuantaSettingsHeader {


    private static View cachedHeader = null;
    private static TextView cachedTitle = null;
    private static TextView cachedSubtitle = null;
    private static Object themeObserver = null;
    private static boolean themeObserverRegistered = false;
    private static boolean themeObserverPending = false;
    private static boolean themeObserverWanted = false;
    private static int themeObserverGeneration = 0;
    private static final Object themeObserverLock = new Object();
    private static String cachedSubtitleHtml = null;
    private static View cachedFooter = null;
    private static String cachedVersion = null;
    private static int cachedMonth = -1;
    private static int cachedIconSize = 0;
    private static Runnable iconClickRunnable = null;
    private static Object cachedIconView = null;
    private static View cachedSkeleton = null;
    private static android.animation.ObjectAnimator skeletonAnimator = null;
    private static boolean iconLoaded = false;
    private static boolean retryRunning = false;
    private static int retryGeneration = 0;
    private static final String[][] EGG = {
        {"Quanta!", "Do not file a bug report for this"},
        {"Quanta?", "Who let you in here?"},
        {"Quanta Lite", "Now with fewer excuses"},
        {"Quanta Beta", "Stable enough for a screenshot"},
        {"Quanta\u00B2", "Twice the settings, same defaults"},
        {"Quanta.exe", "It worked on the other device"},
        {"Quanta Labs", "The lab is also the production server"},
        {"Quanta (modded)", "Please don't ask what we changed"},
        {"Quanta Settings", "You held it. Now what?"},
        {"Quanta!", "Let go of the icon, we're shy"}
    };
    private static final String[] EGG_EMPTY_TITLES = {
        "getSettings() returned dust",
        "Settings object disposed.",
        "onCollapse() called successfully.",
        "View hierarchy not found.",
        "renderSettings() returned empty.",
        "QuantaUI has stopped responding."
    };
    private static final String EGG_EMPTY_SUBTEXT =
        "Won't fix. Easily reproduced, fully intentional, and still not"
            + " getting patched.";
    private static int eggGeneration = 0;
    private static int eggIndex = 0;
    private static boolean eggHolding = false;
    private static boolean eggCollapsePending = false;
    private static boolean eggCollapsed = false;
    private static View eggEmpty = null;
    private static View eggList = null;
    private static View eggRoot = null;
    private static Object eggEffect = null;
    private static int eggEmptyTitle = -1;

    public static View createEggEmptyView(Context context) {
        if (eggEmptyTitle < 0) {
            eggEmptyTitle = (int) (Math.random()
                * EGG_EMPTY_TITLES.length);
        }
        com.quanta.core.QuantaLog.i("QuantaSettingsHeader",
            "[easter-egg] real empty shown title=" + eggEmptyTitle);
        View overlay = QuantaBsod.create(context,
            EGG_EMPTY_TITLES[eggEmptyTitle], EGG_EMPTY_SUBTEXT,
            "getSettings() returned dust \u00B7 renderSettings() returned empty",
            new Runnable() {
                public void run() {
                    QuantaClient.python("nativeDebugAction", "reportBug");
                }
            },
            new Runnable() {
                public void run() { eggRestore("bsod-close"); }
            });
        overlay.setClickable(true);
        overlay.setFocusable(true);
        overlay.setFocusableInTouchMode(true);
        overlay.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(View v, MotionEvent event) { return true; }
        });
        overlay.setOnKeyListener(new View.OnKeyListener() {
            public boolean onKey(View v, int keyCode, android.view.KeyEvent event) {
                if (keyCode == android.view.KeyEvent.KEYCODE_BACK
                        && event.getAction() == android.view.KeyEvent.ACTION_UP) {
                    com.quanta.core.QuantaLog.i("QuantaSettingsHeader",
                        "[bsod] overlay back tapped");
                    eggRestore("bsod-back");
                    return true;
                }
                return false;
            }
        });
        return overlay;
    }

    private static int currentMonth() {
        try {
            return java.util.Calendar.getInstance().get(java.util.Calendar.MONTH);
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaSettingsHeader", "currentMonth: caught Throwable", ignored);
            return -1;
        }
    }

    public static void setIconClickRunnable(Runnable r) {
        iconClickRunnable = r;
    }

    private static void detachFromParent(final View v) {
        if (android.os.Looper.myLooper() != android.os.Looper.getMainLooper()) {
            boolean posted = QuantaClient.postTeardown(new Runnable() {
                @Override public void run() { detachFromParent(v); }
            });
            com.quanta.core.QuantaLog.i("QuantaSettingsHeader",
                "[memory] header detach posted to main thread ok=" + posted);
            return;
        }
        try {
            Object parent = v.getParent();
            if (parent instanceof android.view.ViewGroup) {
                ((android.view.ViewGroup) parent).removeView(v);
            }
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaSettingsHeader", "detachFromParent: caught Throwable", ignored);}
    }

    private static int getThemeKey(String name) {
        try {
            Class<?> themeClass = Class.forName("org.telegram.ui.ActionBar.Theme");
            Field f = themeClass.getField(name);
            return f.getInt(null);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaSettingsHeader", "getThemeKey: caught Throwable", t);
            return 0;
        }
    }

    private static int getThemeColor(String name) {
        try {
            Class<?> themeClass = Class.forName("org.telegram.ui.ActionBar.Theme");
            int key = getThemeKey(name);
            Method m = themeClass.getMethod("getColor", int.class);
            return (Integer) m.invoke(null, key);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaSettingsHeader", "getThemeColor: caught Throwable", t);
            return 0xff000000;
        }
    }

    private static int dp(float value) {
        try {
            Class<?> au = Class.forName("org.telegram.messenger.AndroidUtilities");
            Method m = au.getMethod("dp", float.class);
            return (Integer) m.invoke(null, value);
        } catch (Throwable t) {
            return (int) value;
        }
    }

    private static Object createFrame(float w, float h, int gravity, float lm, float tm, float rm, float bm) {
        try {
            Class<?> lh = Class.forName("org.telegram.ui.Components.LayoutHelper");
            Method m = lh.getMethod("createFrame", float.class, float.class, int.class, float.class, float.class, float.class, float.class);
            return m.invoke(null, w, h, gravity, lm, tm, rm, bm);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaSettingsHeader", "createFrame: caught Throwable", t);
            return null;
        }
    }

    private static void refreshThemeColors(String source) {
        try {
            if (cachedTitle != null) {
                cachedTitle.setTextColor(getThemeColor("key_windowBackgroundWhiteBlackText"));
            }
            if (cachedSubtitle != null) {
                cachedSubtitle.setTextColor(getThemeColor("key_windowBackgroundWhiteGrayText"));
            }
            if (cachedFooter instanceof TextView) {
                ((TextView) cachedFooter).setTextColor(getThemeColor("key_windowBackgroundWhiteGrayText"));
            }
            if (cachedSkeleton != null && cachedSkeleton.getBackground() instanceof android.graphics.drawable.GradientDrawable) {
                ((android.graphics.drawable.GradientDrawable) cachedSkeleton.getBackground())
                    .setColor(getThemeColor("key_windowBackgroundWhite"));
            }
            if (cachedHeader != null) {
                cachedHeader.invalidate();
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaHeader", "theme refresh failed source=" + source, t);
        }
    }

    private static void registerThemeObserver() {
        registerThemeObserver(-1);
    }

    private static void registerThemeObserver(final int generation) {
        synchronized (themeObserverLock) {
        if (generation >= 0 && generation != themeObserverGeneration) {
            com.quanta.core.QuantaLog.i("QuantaHeader",
                "theme observer stale register skipped gen=" + generation
                    + " current=" + themeObserverGeneration);
            return;
        }
        themeObserverWanted = true;
        if (themeObserverRegistered) {
            return;
        }
        if (android.os.Looper.myLooper()
                != android.os.Looper.getMainLooper()) {
            if (themeObserverPending) return;
            themeObserverPending = true;
            final int posted = themeObserverGeneration;
            boolean ok = QuantaClient.post(
                new Runnable() {
                    @Override
                    public void run() {
                        registerThemeObserver(posted);
                    }
                });
            if (!ok) themeObserverPending = false;
            com.quanta.core.QuantaLog.i("QuantaHeader",
                "theme observer posted to main thread ok=" + ok
                    + " gen=" + posted);
            return;
        }
        themeObserverPending = false;
        themeObserverRegistered = true;
        try {
            Class<?> ncClass = Class.forName("org.telegram.messenger.NotificationCenter");
            Object center = ncClass.getMethod("getGlobalInstance").invoke(null);
            int eventId = ncClass.getField("didSetNewTheme").getInt(null);
            Class<?> delegateClass = Class.forName(
                "org.telegram.messenger.NotificationCenter$NotificationCenterDelegate");
            themeObserver = java.lang.reflect.Proxy.newProxyInstance(
                delegateClass.getClassLoader(), new Class<?>[]{delegateClass},
                new java.lang.reflect.InvocationHandler() {
                    public Object invoke(Object proxy, java.lang.reflect.Method method,
                                         Object[] methodArgs) {
                        if (method.getName().equals("equals")) {
                            return proxy == methodArgs[0];
                        }
                        if (method.getName().equals("hashCode")) {
                            return System.identityHashCode(proxy);
                        }
                        if (method.getName().equals("toString")) {
                            return "QuantaHeaderThemeObserver";
                        }
                        if (method.getName().equals("didReceivedNotification")) {
                            refreshThemeColors("didSetNewTheme");
                        }
                        return com.quanta.core.QuantaClient.proxyDefault(method);
                    }
                });
            center.getClass().getMethod("addObserver", delegateClass, int.class)
                .invoke(center, themeObserver, eventId);
            com.quanta.core.QuantaLog.i("QuantaHeader",
                "theme observer registered gen=" + themeObserverGeneration);
        } catch (Throwable t) {
            themeObserver = null;
            themeObserverRegistered = false;
            com.quanta.core.QuantaLog.e("QuantaHeader", "theme observer failed", t);
        }
        }
    }

    private static void removeThemeObserver(final Object observer) {
        if (android.os.Looper.myLooper()
                != android.os.Looper.getMainLooper()) {
            boolean ok = QuantaClient.postTeardown(new Runnable() {
                @Override public void run() { removeThemeObserver(observer); }
            });
            com.quanta.core.QuantaLog.i("QuantaSettingsHeader",
                "theme observer remove posted to main thread ok=" + ok);
            return;
        }
        synchronized (themeObserverLock) {
            try {
                Class<?> ncClass = Class.forName("org.telegram.messenger.NotificationCenter");
                Object center = ncClass.getMethod("getGlobalInstance").invoke(null);
                int eventId = ncClass.getField("didSetNewTheme").getInt(null);
                Class<?> delegateClass = Class.forName(
                    "org.telegram.messenger.NotificationCenter$NotificationCenterDelegate");
                center.getClass().getMethod("removeObserver", delegateClass, int.class)
                    .invoke(center, observer, eventId);
                if (themeObserver == observer) {
                    themeObserver = null;
                    themeObserverRegistered = false;
                }
                com.quanta.core.QuantaLog.i("QuantaSettingsHeader",
                    "theme observer removed gen=" + themeObserverGeneration);
                if (themeObserverWanted && !themeObserverRegistered) {
                    registerThemeObserver();
                }
            } catch (Throwable t) {
                if (themeObserver == null) {
                    themeObserver = observer;
                    themeObserverRegistered = true;
                }
                com.quanta.core.QuantaLog.e("QuantaSettingsHeader",
                    "theme observer remove failed, retained for retry", t);
            }
        }
    }

    public static void teardown() {
        if (android.os.Looper.myLooper() != android.os.Looper.getMainLooper()) {
            boolean posted = QuantaClient.postTeardown(new Runnable() {
                @Override public void run() { teardown(); }
            });
            com.quanta.core.QuantaLog.i("QuantaSettingsHeader",
                "[memory] header teardown queued to main thread ok=" + posted);
            return;
        }
        eggRestore("teardown");
        eggCancel("teardown");
        Object observer;
        synchronized (themeObserverLock) {
            themeObserverGeneration++;
            themeObserverPending = false;
            themeObserverWanted = false;
            observer = themeObserver;
        }
        if (observer != null) removeThemeObserver(observer);
        stopSkeletonPulse();
        retryGeneration++;
        retryRunning = false;
        iconLoaded = false;
        if (cachedHeader != null) detachFromParent(cachedHeader);
        if (cachedFooter != null) detachFromParent(cachedFooter);
        cachedHeader = null;
        cachedTitle = null;
        cachedSubtitle = null;
        cachedSubtitleHtml = null;
        cachedFooter = null;
        cachedVersion = null;
        cachedIconView = null;
        cachedSkeleton = null;
        iconClickRunnable = null;
        com.quanta.core.QuantaLog.i("QuantaSettingsHeader",
            "[memory] header teardown observer/views cleared");
    }

    private static void eggRestoreText() {
        if (cachedTitle != null) cachedTitle.setText("Quanta!");
        if (cachedSubtitle != null && cachedSubtitleHtml != null) {
            try { cachedSubtitle.setText(Html.fromHtml(cachedSubtitleHtml)); }
            catch (Throwable t) { cachedSubtitle.setText(cachedSubtitleHtml); }
        }
    }

    private static void eggCancel(String reason) {
        boolean reset = reason.equals("detach") || reason.equals("teardown");
        if (eggCollapsed) {
            if (reset) eggRestore(reason);
            return;
        }
        if (!eggHolding && !reset) return;
        eggHolding = false;
        if (reset) {
            eggGeneration++;
            eggIndex = 0;
            eggCollapsePending = false;
            eggRestoreText();
        } else if (!eggCollapsePending) {
            eggGeneration++;
        }
        if (cachedIconView instanceof View) {
            View v = (View) cachedIconView;
            QuantaClient.animate(v).cancel();
            QuantaClient.animate(v).scaleX(1f).scaleY(1f).rotation(0f)
                .setDuration(180).start();
        }
        com.quanta.core.QuantaLog.i("QuantaSettingsHeader",
            "[easter-egg] hold ended reason=" + reason
                + " phrases=" + eggIndex + "/10");
    }

    private static void eggAdvance(final int generation) {
        if (!eggHolding || generation != eggGeneration || eggCollapsed
                || eggIndex >= EGG.length) return;
        int index = eggIndex++;
        if (cachedTitle != null) cachedTitle.setText(EGG[index][0]);
        if (cachedSubtitle != null) cachedSubtitle.setText(EGG[index][1]);
        boolean haptic = false;
        if (cachedIconView instanceof View) {
            View v = (View) cachedIconView;
            QuantaClient.animate(v).cancel();
            QuantaClient.animate(v).scaleX(0.92f).scaleY(0.92f)
                .rotation(index % 2 == 0 ? -2f : 2f).setDuration(160).start();
            haptic = v.performHapticFeedback(
                HapticFeedbackConstants.LONG_PRESS,
                HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
        }
        com.quanta.core.QuantaLog.i("QuantaSettingsHeader",
            "[easter-egg] separate long press phrase " + (index + 1)
                + "/10 title=" + EGG[index][0] + " haptic=" + haptic);
        if (eggIndex == EGG.length) {
            eggCollapsePending = true;
            runDelayed(new Runnable() {
                public void run() { eggCollapse(generation); }
            }, 900);
        }
    }

    private static void eggStart(View v) {
        if (eggHolding || eggCollapsed || eggCollapsePending) return;
        eggHolding = true;
        final int generation = ++eggGeneration;
        com.quanta.core.QuantaLog.i("QuantaSettingsHeader",
            "[easter-egg] hold start next=" + (eggIndex + 1) + "/10");
        QuantaClient.animate(v).scaleX(0.95f).scaleY(0.95f)
            .setDuration(180).start();
        runDelayed(new Runnable() {
            public void run() { eggAdvance(generation); }
        }, 450);
    }

    private static void eggRestore(String reason) {
        if (!eggCollapsed) return;
        eggCollapsed = false;
        eggHolding = false;
        eggIndex = 0;
        eggCollapsePending = false;
        eggGeneration++;
        try {
            if (eggEmpty != null && eggEmpty.getParent() instanceof ViewGroup) {
                ((ViewGroup) eggEmpty.getParent()).removeView(eggEmpty);
            }
            if (eggList != null) eggList.setVisibility(View.VISIBLE);
            if (eggRoot != null) eggRoot.setAlpha(1f);
            if (eggEffect != null) {
                try {
                    eggEffect.getClass().getMethod("kill").invoke(eggEffect);
                } catch (Throwable ignored) {
                    com.quanta.core.QuantaLog.w("QuantaSettingsHeader",
                        "[easter-egg] dust kill unavailable");
                }
                if (eggEffect instanceof View
                        && ((View) eggEffect).getParent() instanceof ViewGroup) {
                    ((ViewGroup) ((View) eggEffect).getParent())
                        .removeView((View) eggEffect);
                }
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaSettingsHeader",
                "[easter-egg] restore failed", t);
        }
        eggEmpty = null;
        eggList = null;
        eggRoot = null;
        eggEffect = null;
        eggRestoreText();
        if (cachedIconView instanceof View) {
            View v = (View) cachedIconView;
            v.setScaleX(1f); v.setScaleY(1f); v.setRotation(0f);
        }
        com.quanta.core.QuantaLog.i("QuantaSettingsHeader",
            "[easter-egg] restored reason=" + reason);
    }

    private static void eggCollapse(final int generation) {
        if (!eggCollapsePending || generation != eggGeneration || eggCollapsed
                || !(cachedIconView instanceof View)) return;
        try {
            View icon = (View) cachedIconView;
            View list = icon;
            while (list != null && !list.getClass().getName().endsWith(
                    "UniversalRecyclerView")) {
                Object parent = list.getParent();
                list = parent instanceof View ? (View) parent : null;
            }
            if (list == null || !(list.getParent() instanceof ViewGroup)) {
                throw new IllegalStateException("settings list not found");
            }
            final ViewGroup content = (ViewGroup) list.getParent();
            final View realList = list;
            int emptyTitle = (int) (Math.random()
                * EGG_EMPTY_TITLES.length);
            eggEmptyTitle = emptyTitle;
            View empty = createEggEmptyView(content.getContext());
            content.addView(empty, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
            eggEmpty = empty;
            eggList = realList;
            eggRoot = content;
            eggCollapsed = true;
            eggHolding = false;
            eggCollapsePending = false;
            boolean dust = false;
            try {
                Class<?> cls = Class.forName(
                    "org.telegram.ui.Components.ThanosEffect");
                if (Boolean.TRUE.equals(cls.getMethod("supports").invoke(null))) {
                    Object effect = cls.getConstructor(Context.class,
                        Runnable.class).newInstance(content.getContext(),
                        new Runnable() {
                            public void run() {
                                com.quanta.core.QuantaLog.i(
                                    "QuantaSettingsHeader",
                                    "[easter-egg] dust done realEmpty=true");
                            }
                        });
                    ((View) effect).setClickable(false);
                    content.addView((View) effect,
                        new FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT));
                    eggEffect = effect;
                    cls.getMethod("animate", View.class, Runnable.class)
                        .invoke(effect, realList, new Runnable() {
                            public void run() {
                                com.quanta.core.QuantaLog.i(
                                    "QuantaSettingsHeader",
                                    "[easter-egg] dust animation done"
                                        + " realView=true");
                            }
                        });
                    dust = true;
                }
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.w("QuantaSettingsHeader",
                    "[easter-egg] dust unavailable, real empty only: " + t);
            }
            empty.requestFocus();
            com.quanta.core.QuantaLog.i("QuantaSettingsHeader",
                "[bsod] overlay attached over settings dust=" + dust);
            com.quanta.core.QuantaLog.i("QuantaSettingsHeader",
                "[easter-egg] dust realEmpty=true realView=true dust=" + dust
                    + " emptyTitle=" + emptyTitle);
        } catch (Throwable t) {
            eggHolding = false;
            eggIndex = 0;
            eggCollapsePending = false;
            eggRestoreText();
            com.quanta.core.QuantaLog.e("QuantaSettingsHeader",
                "[easter-egg] dust failed", t);
        }
    }

    public static View createHeader(Object contextObj, int iconSize) {
        try {
            eggRestore("reopen");
            registerThemeObserver();
            int month = currentMonth();
            if (cachedHeader != null) {
                if ((month < 0 || month == cachedMonth) && iconSize == cachedIconSize) {
                    String subtitleHtml = QuantaStrings.getString(QuantaStrings.SETTINGS_HEADER_SUBTITLE, "Tweak your client as <strike>god</strike> we intended!");
                    if (cachedSubtitle != null && !subtitleHtml.equals(cachedSubtitleHtml)) {
                        try {
                            cachedSubtitle.setText(Html.fromHtml(subtitleHtml));
                        } catch (Throwable t) {
                            com.quanta.core.QuantaLog.e("QuantaSettingsHeader", "createHeader: caught Throwable", t);
                            cachedSubtitle.setText(subtitleHtml);
                        }
                        cachedSubtitleHtml = subtitleHtml;
                    }
                    if (!iconLoaded) {
                        startRetry(500);
                    }
                    refreshThemeColors("headerCacheHit");
                    detachFromParent(cachedHeader);
                    return cachedHeader;
                }
                cachedHeader = null;
                cachedTitle = null;
                cachedSubtitle = null;
                cachedSubtitleHtml = null;
                cachedIconView = null;
                cachedSkeleton = null;
                iconLoaded = false;
                retryRunning = false;
                retryGeneration++;
                stopSkeletonPulse();
            }
            com.quanta.core.QuantaLog.i("QuantaHeader", "header cache MISS, building");
            Context context = ((Context) contextObj).getApplicationContext();
            FrameLayout container = new FrameLayout(context);

            try {
                Class<?> bivClass = Class.forName("org.telegram.ui.Components.BackupImageView");
                Object imageView = bivClass.getConstructor(Context.class).newInstance(context);
                Method setRound = bivClass.getMethod("setRoundRadius", int.class);
                setRound.invoke(imageView, dp(iconSize / 2));
                cachedIconView = imageView;
                View skeleton = new View(context);
                android.graphics.drawable.GradientDrawable skeletonBg = new android.graphics.drawable.GradientDrawable();
                skeletonBg.setShape(android.graphics.drawable.GradientDrawable.OVAL);
                skeletonBg.setColor(getThemeColor("key_windowBackgroundWhite"));
                skeleton.setBackground(skeletonBg);
                cachedSkeleton = skeleton;
                Object lp = createFrame(iconSize, iconSize, Gravity.CENTER | Gravity.TOP, 0, iconSize == 72 ? 28 : 20, 0, 0);
                container.addView(skeleton, (FrameLayout.LayoutParams) lp);
                container.addView((View) imageView, (FrameLayout.LayoutParams) lp);
                if (tryLoadSticker(imageView)) {
                    onIconLoaded();
                } else {
                    startSkeletonPulse();
                    requestStickerSet();
                    startRetry(1500);
                }
                ((View) imageView).setOnTouchListener(new View.OnTouchListener() {
                    private long downAt;
                    public boolean onTouch(View v, MotionEvent event) {
                        int action = event.getActionMasked();
                        if (action == MotionEvent.ACTION_DOWN) {
                            downAt = android.os.SystemClock.uptimeMillis();
                            eggStart(v);
                            return true;
                        }
                        if (action == MotionEvent.ACTION_UP) {
                            long held = android.os.SystemClock.uptimeMillis() - downAt;
                            if (held < 450 && !eggCollapsed) {
                                eggCancel("tap");
                                try {
                                    Runnable r = iconClickRunnable;
                                    if (r != null) r.run();
                                } catch (Throwable t) {
                                    com.quanta.core.QuantaLog.e("QuantaSettingsHeader",
                                        "onClick: caught Throwable", t);
                                }
                            } else if (!eggCollapsed) {
                                eggCancel("release");
                            }
                            return true;
                        }
                        if (action == MotionEvent.ACTION_CANCEL) {
                            eggCancel("cancel");
                            return true;
                        }
                        return true;
                    }
                });
                ((View) imageView).addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                    public void onViewAttachedToWindow(View v) {
                    }
                    public void onViewDetachedFromWindow(View v) {
                        eggCancel("detach");
                        QuantaClient.animate(v).cancel();
                        v.setScaleX(1f);
                        v.setScaleY(1f);
                        v.setRotation(0f);
                    }
                });
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaSettingsHeader", "createHeader: caught Throwable", ignored);}

            TextView title = new TextView(context);
            title.setTextColor(getThemeColor("key_windowBackgroundWhiteBlackText"));
            try {
                Class<?> au = Class.forName("org.telegram.messenger.AndroidUtilities");
                Method getTypeface = au.getMethod("getTypeface", String.class);
                Field tfField = au.getField("TYPEFACE_ROBOTO_MEDIUM");
                Object tf = getTypeface.invoke(null, tfField.get(null));
                title.setTypeface((Typeface) tf);
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaSettingsHeader", "createHeader: caught Throwable", ignored);}
            title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, iconSize == 72 ? 20 : 22);
            title.setText("Quanta!");
            title.setSingleLine(true);
            title.setGravity(Gravity.CENTER);
            Object titleLp = createFrame(-2, -2, Gravity.CENTER | Gravity.TOP, 50, iconSize == 72 ? 116 : 145, 50, 0);
            container.addView(title, (FrameLayout.LayoutParams) titleLp);
            cachedTitle = title;

            TextView subtitle = new TextView(context);
            subtitle.setTextColor(getThemeColor("key_windowBackgroundWhiteGrayText"));
            subtitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, iconSize == 72 ? 15 : 14);
            String subtitleHtml = QuantaStrings.getString(QuantaStrings.SETTINGS_HEADER_SUBTITLE, "Tweak your client as <strike>god</strike> we intended!");
            try {
                subtitle.setText(Html.fromHtml(subtitleHtml));
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaSettingsHeader", "createHeader: caught Throwable", t);
                subtitle.setText(subtitleHtml);
            }
            subtitle.setGravity(Gravity.CENTER);
            Object subLp = createFrame(-2, -2, Gravity.CENTER | Gravity.TOP, 60, iconSize == 72 ? 142 : 180, 60, iconSize == 72 ? 28 : 27);
            container.addView(subtitle, (FrameLayout.LayoutParams) subLp);
            cachedSubtitle = subtitle;
            cachedSubtitleHtml = subtitleHtml;

            cachedHeader = container;
            cachedMonth = month;
            cachedIconSize = iconSize;
            return container;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaSettingsHeader", "createHeader: caught Throwable", t);
            return null;
        }
    }

    private static void runDelayed(Runnable runnable, long delay) {
        if (!com.quanta.core.QuantaClient.postDelayed(runnable, delay)) {
            com.quanta.core.QuantaLog.i("QuantaSettingsHeader",
                "[memory] delayed header callback stale skipped");
        }
    }

    private static void requestStickerSet() {
        try {
            String pack = "luvztroyIcons";
            if (pack == null || pack.length() == 0) {
                return;
            }
            Class<?> mdc = Class.forName("org.telegram.messenger.MediaDataController");
            Object inst = mdc.getMethod("getInstance", int.class).invoke(null, 0);
            mdc.getMethod("loadStickersByEmojiOrName", String.class, boolean.class, boolean.class).invoke(inst, pack, false, false);
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaSettingsHeader", "requestStickerSet: caught Throwable", ignored);}
    }

    private static void startSkeletonPulse() {
        try {
            if (cachedSkeleton == null || skeletonAnimator != null) {
                return;
            }
            cachedSkeleton.setVisibility(View.VISIBLE);
            skeletonAnimator = QuantaClient.objectAnimator(cachedSkeleton, "alpha", 1f, 0.35f);
            skeletonAnimator.setDuration(700);
            skeletonAnimator.setRepeatMode(android.animation.ValueAnimator.REVERSE);
            skeletonAnimator.setRepeatCount(android.animation.ValueAnimator.INFINITE);
            skeletonAnimator.start();
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaSettingsHeader", "startSkeletonPulse: caught Throwable", ignored);}
    }

    public static void stopSkeleton() {
        retryGeneration++;
        retryRunning = false;
        stopSkeletonPulse();
        com.quanta.core.QuantaLog.i("QuantaSettingsHeader",
            "[memory] header skeleton stopped on fragment destroy");
    }

    private static void stopSkeletonPulse() {
        final android.animation.ObjectAnimator animator = skeletonAnimator;
        skeletonAnimator = null;
        if (animator == null) return;
        if (android.os.Looper.myLooper() != android.os.Looper.getMainLooper()) {
            boolean posted = QuantaClient.postTeardown(new Runnable() {
                @Override public void run() { animator.cancel(); }
            });
            com.quanta.core.QuantaLog.i("QuantaSettingsHeader",
                "[memory] header skeleton stop posted to main thread ok=" + posted);
            return;
        }
        try {
            animator.cancel();
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaSettingsHeader", "stopSkeletonPulse: caught Throwable", ignored);}
    }

    private static void onIconLoaded() {
        iconLoaded = true;
        retryRunning = false;
        runDelayed(new Runnable() {
            public void run() {
                stopSkeletonPulse();
                try {
                    if (cachedSkeleton != null) {
                        cachedSkeleton.setAlpha(1f);
                        cachedSkeleton.setVisibility(View.GONE);
                    }
                } catch (Throwable ignored) {
                    com.quanta.core.QuantaLog.e("QuantaSettingsHeader", "run: caught Throwable", ignored);}
            }
        }, 800);
    }

    private static void startRetry(final long delay) {
        if (iconLoaded || retryRunning || cachedIconView == null) {
            return;
        }
        retryRunning = true;
        startSkeletonPulse();
        scheduleRetry(delay, 0, retryGeneration);
    }

    private static void scheduleRetry(final long delay, final int attempt,
            final int generation) {
        runDelayed(new Runnable() {
            public void run() {
                if (generation != retryGeneration) {
                    return;
                }
                if (iconLoaded || cachedIconView == null || attempt >= 20) {
                    retryRunning = false;
                    stopSkeletonPulse();
                    return;
                }
                requestStickerSet();
                if (tryLoadSticker(cachedIconView)) {
                    onIconLoaded();
                    return;
                }
                scheduleRetry(Math.min(delay + 1500, 5000), attempt + 1,
                    generation);
            }
        }, delay);
    }

    private static boolean tryLoadSticker(Object imageView) {
        try {
            Class<?> mdc = Class.forName("org.telegram.messenger.MediaDataController");
            Method getInst = mdc.getMethod("getInstance", int.class);
            Object inst = getInst.invoke(null, 0);
            Object set = null;
            try {
                set = mdc.getMethod("getStickerSetByName", String.class).invoke(inst, "luvztroyIcons");
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaSettingsHeader", "tryLoadSticker: caught Throwable", ignored);}
            if (set == null) {
                try {
                    set = mdc.getMethod("getStickerSetByEmojiOrName", String.class).invoke(inst, "luvztroyIcons");
                } catch (Throwable ignored) {
                    com.quanta.core.QuantaLog.e("QuantaSettingsHeader", "tryLoadSticker: caught Throwable", ignored);}
            }
            if (set != null) {
                Field docsField = set.getClass().getField("documents");
                Object docs = docsField.get(set);
                Method sizeM = docs.getClass().getMethod("size");
                int size = (Integer) sizeM.invoke(docs);
                if (size > 0) {
                    int idx = 0;
                    if (currentMonth() == java.util.Calendar.DECEMBER) {
                        idx = 1;
                    }
                    idx = Math.min(idx, size - 1);
                    Object doc = docs.getClass().getMethod("get", int.class).invoke(docs, idx);
                    Class<?> ilClass = Class.forName("org.telegram.messenger.ImageLocation");
                    Object loc = ilClass.getMethod("getForDocument", Class.forName("org.telegram.tgnet.TLRPC$Document")).invoke(null, doc);
                    imageView.getClass().getMethod("setImage", ilClass, String.class, android.graphics.drawable.Drawable.class, Object.class).invoke(imageView, loc, cachedIconSize + "_" + cachedIconSize, null, null);
                    return true;
                }
            }
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaSettingsHeader", "tryLoadSticker: caught Throwable", ignored);}
        return false;
    }

    public static View createFooter(Object contextObj, String versionText) {
        try {
            registerThemeObserver();
            if (cachedFooter != null) {
                refreshThemeColors("footerCacheHit");
                detachFromParent(cachedFooter);
                if (versionText != null && !versionText.equals(cachedVersion)) {
                    ((TextView) cachedFooter).setText(versionText);
                    cachedVersion = versionText;
                }
                return cachedFooter;
            }
            Context context = ((Context) contextObj).getApplicationContext();
            TextView footer = new TextView(context);
            footer.setTextColor(getThemeColor("key_windowBackgroundWhiteGrayText"));
            footer.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            footer.setText(versionText);
            footer.setGravity(Gravity.CENTER);
            footer.setPadding(0, dp(14), 0, dp(14));
            cachedFooter = footer;
            cachedVersion = versionText;
            return footer;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaSettingsHeader", "createFooter: caught Throwable", t);
            return null;
        }
    }
}
