package com.quanta.settings;

import com.quanta.appearance.QuantaHiddenFolders;
import com.quanta.chats.QuantaContextMenu;
import com.quanta.chats.QuantaSelectionMenu;
import com.quanta.core.QuantaClient;
import com.quanta.core.QuantaConfig;
import com.quanta.core.QuantaDexLoader;
import com.quanta.core.QuantaLog;
import com.quanta.core.QuantaPerf;
import com.quanta.core.QuantaServerConfig;
import com.quanta.core.QuantaStrings;
import com.quanta.others.QuantaCloud;
import com.quanta.others.QuantaDebug;
import com.quanta.others.QuantaPresets;
import com.quanta.permissions.QuantaPermissionsPage;
import com.quanta.permissions.QuantaPermissionsV2;
import com.quanta.preview.AudioPreview;
import com.quanta.preview.ContextMenuPreview;
import com.quanta.preview.FabPreview;
import com.quanta.preview.HideElementsPreview;
import com.quanta.preview.InputFieldPreview;
import com.quanta.preview.PinnedReactionsPreview;
import com.quanta.preview.PluginPresetPreview;
import com.quanta.preview.PreviewSupport;
import com.quanta.preview.ProfilePreview;
import com.quanta.preview.ReactionPreview;
import com.quanta.preview.SelectionMenuPreview;


import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.PorterDuff;
import android.net.Uri;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.util.Base64;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.util.Consumer;

import com.chaquo.python.Python;
import com.exteragram.messenger.preferences.BasePreferencesActivity;

import org.json.JSONObject;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.ActionBarMenu;
import org.telegram.ui.ActionBar.ActionBarMenuItem;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.Components.FilledTabsView;
import org.telegram.ui.Components.RadialProgressView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalRecyclerView;
import org.telegram.ui.Components.ViewPagerFixed;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class QuantaNativeSettings extends BasePreferencesActivity {

    private static Bitmap iconBitmap;
    private static Bitmap glyphBitmap;
    private static final java.util.HashMap<String, Integer> themeColorCache =
        new java.util.HashMap<String, Integer>();
    private static final java.util.HashMap<String, Integer> drawableIdCache =
        new java.util.HashMap<String, Integer>();
    private static String cachedVersionText;
    private static Drawable rowIconCache;
    private static String rowIconKey;
    private static java.lang.ref.WeakReference<Object> subtextOwner;
    private static String subtextText;
    private static Boolean subtextMd3;
    private static java.lang.reflect.Method newSettingsStyleMethod;
    private static boolean newSettingsStyleMissing;
    private static java.lang.reflect.Field primaryAliasesField;
    private static boolean primaryAliasesMissing;
    private static String designLogKey;
    private static java.lang.reflect.Method roundRippleMethod;
    private static java.lang.reflect.Method forceSoftwareMethod;
    private static java.lang.reflect.Method transparentMethod;
    private static java.lang.reflect.Method fixedSizeMethod;
    private static java.lang.reflect.Method itemAnimatorMethod;
    private Object expandAnimator;
    private int expandAnimatorGeneration;
    private boolean searchIconAdded;
    private static boolean aliasesRegistered;
    private static int lastBlockedBadgeCount = -1;
    private static boolean blockedCountFailed;
    protected boolean searchExpanded;
    protected boolean collectingSearch;
    private String searchQuery = "";
    private static String searchCacheKey;
    private static final ArrayList<Object[]> searchEntries = new ArrayList<Object[]>();
    private static final java.util.HashMap<Integer, Object[]> searchEntryByGuid =
        new java.util.HashMap<Integer, Object[]>();
    private static java.lang.reflect.Field searchViewTypeField;
    private static java.lang.reflect.Method translitMethod;
    private static Object translitLocale;
    private final ArrayList<Object[]> searchDisplayed = new ArrayList<Object[]>();
    private final ArrayList<Integer> searchRecent = new ArrayList<Integer>();
    private android.os.Handler searchHandler;
    private static final android.os.Handler regexHandler =
        new android.os.Handler(android.os.Looper.getMainLooper());
    private static Runnable regexRunnable;
    private Runnable searchRunnable;
    private boolean destroyed;
    private static int chatInfoDidLoadCache = -1;

    private static int chatInfoDidLoadId() throws Exception {
        if (chatInfoDidLoadCache < 0) {
            chatInfoDidLoadCache = NotificationCenter.class
                .getField("chatInfoDidLoad").getInt(null);
        }
        return chatInfoDidLoadCache;
    }
    private boolean afterOpenDone;
    private boolean pagePaused;
    private boolean chatsPrewarmPending;
    private long tapNs;
    private long createStartNs;
    private final ArrayList<Runnable> afterOpenQueue = new ArrayList<Runnable>();
    private final ArrayList<Runnable> pendingUi = new ArrayList<Runnable>();
    private Runnable afterOpenFallback;
    private Runnable searchExpandRunnable;
    private Runnable highlightRunnable;
    private String fillSuffixCache;
    private int fillBlockedCache = -1;

    protected void markOpenTap() {
        tapNs = System.nanoTime();
    }

    @Override
    public boolean presentFragment(BaseFragment fragment) {
        if (fragment instanceof QuantaNativeSettings) {
            ((QuantaNativeSettings) fragment).markOpenTap();
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[perf] tap page=" + fragment.getClass().getSimpleName());
        }
        return super.presentFragment(fragment);
    }

    protected void runAfterOpen(Runnable action) {
        if (destroyed) {
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[perf] after-open skipped destroyed page="
                    + getClass().getSimpleName());
            return;
        }
        if (afterOpenDone) {
            postUiDelayed(action, 350);
            return;
        }
        afterOpenQueue.add(action);
    }

    protected void postUiDelayed(final Runnable action, long delayMs) {
        final Runnable wrapped = new Runnable() {
            @Override public void run() {
                pendingUi.remove(this);
                if (!destroyed && getParentActivity() != null) {
                    action.run();
                }
            }
        };
        pendingUi.add(wrapped);
        QuantaClient.postDelayed(wrapped, delayMs);
    }

    private void flushAfterOpen(String reason) {
        if (afterOpenDone || destroyed) {
            return;
        }
        afterOpenDone = true;
        if (afterOpenFallback != null) {
            QuantaClient.removeCallbacks(
                new android.os.Handler(android.os.Looper.getMainLooper()),
                afterOpenFallback);
            afterOpenFallback = null;
        }
        ArrayList<Runnable> queue = new ArrayList<Runnable>(afterOpenQueue);
        afterOpenQueue.clear();
        com.quanta.core.QuantaLog.i("QuantaNative",
            "[perf] after-open flush page=" + getClass().getSimpleName()
                + " reason=" + reason + " tasks=" + queue.size()
                + " since_tap_ms=" + (tapNs == 0 ? -1
                    : (System.nanoTime() - tapNs) / 1000000));
        for (Runnable action : queue) {
            if (!destroyed && getParentActivity() != null) {
                action.run();
            }
        }
    }

    @Override
    public void onTransitionAnimationEnd(boolean isOpen, boolean backward) {
        super.onTransitionAnimationEnd(isOpen, backward);
        com.quanta.core.QuantaLog.i("QuantaNative",
            "[perf] transition_end page=" + getClass().getSimpleName()
                + " open=" + isOpen + " backward=" + backward
                + " since_tap_ms=" + (tapNs == 0 ? -1
                    : (System.nanoTime() - tapNs) / 1000000));
        if (isOpen) {
            flushAfterOpen("transition");
        }
    }

    protected void clearNewBadge(int badge, String logMessage) {
        if (getParentActivity() == null) {
            return;
        }
        if (!QuantaNewBadge.isSeen(getParentActivity(), badge)) {
            com.quanta.core.QuantaLog.i("QuantaNative", logMessage);
        }
        QuantaNewBadge.hideNew(getParentActivity(), badge);
    }

    protected int blockedPermCountOnce() {
        if (fillBlockedCache < 0) {
            fillBlockedCache = blockedPermCount();
        }
        return fillBlockedCache;
    }

    protected String previewKeySuffixOnce() {
        if (fillSuffixCache == null) {
            fillSuffixCache = previewKeySuffix();
        }
        return fillSuffixCache;
    }

    private static final java.util.LinkedHashMap<String, Object[]> previewCache =
        new java.util.LinkedHashMap<String, Object[]>(32, 0.75f, true);
    private static int cachedAccountSuffixAccount = Integer.MIN_VALUE;
    private static String cachedAccountSuffix;
    private static String cachedLocaleSuffix;
    private static boolean accountKeyFailed;
    private static boolean localeKeyFailed;

    private static Object registryEntryValue(Object entry, String name) {
        if (entry == null) return null;
        try {
            java.lang.reflect.Method method = entry.getClass().getDeclaredMethod(name);
            method.setAccessible(true);
            return method.invoke(entry);
        } catch (Throwable ignored) {
            try {
                java.lang.reflect.Field field = entry.getClass().getDeclaredField(name);
                field.setAccessible(true);
                return field.get(entry);
            } catch (Throwable ignoredAgain) {
                return null;
            }
        }
    }

    private static Object settingsRegistry() throws Exception {
        return Class.forName(
            "com.exteragram.messenger.preferences.utils.SettingsRegistry")
            .getMethod("getInstance").invoke(null);
    }

    private static java.util.Map<?, ?> registryMap(Object registry,
            String fieldName) throws Exception {
        java.lang.reflect.Field field =
            registry.getClass().getDeclaredField(fieldName);
        field.setAccessible(true);
        return (java.util.Map<?, ?>) field.get(registry);
    }

    private static boolean quantaRegistryEntry(Object entry) {
        Object fragmentClass = registryEntryValue(entry, "fragmentClass");
        return fragmentClass instanceof Class
            && ((Class<?>) fragmentClass).getName().startsWith("com.quanta.");
    }

    private static void removeAliases() {
        int aliases = 0;
        int prepared = 0;
        int primary = 0;
        try {
            Object registry = settingsRegistry();
            Class<?> registryClass = registry.getClass();
            java.util.Set<Object> removedGuids = new java.util.HashSet<Object>();
            java.util.Set<Object> removedAliases = new java.util.HashSet<Object>();
            for (String fieldName : new String[]{"entriesStringAlias", "preparedEntries"}) {
                java.util.Map<?, ?> map = registryMap(registry, fieldName);
                if (map == null) continue;
                for (java.util.Map.Entry<?, ?> item
                        : new java.util.ArrayList<java.util.Map.Entry<?, ?>>(map.entrySet())) {
                    if (!quantaRegistryEntry(item.getValue())) continue;
                    Object guid = registryEntryValue(item.getValue(), "guid");
                    if (guid != null) removedGuids.add(guid);
                    if ("entriesStringAlias".equals(fieldName)) {
                        removedAliases.add(item.getKey());
                    }
                    if (map.remove(item.getKey()) != null) {
                        if ("entriesStringAlias".equals(fieldName)) aliases++;
                        else prepared++;
                    }
                }
            }
            try {
                if (!primaryAliasesMissing && primaryAliasesField == null) {
                    try {
                        primaryAliasesField =
                            registryClass.getDeclaredField("primaryAliases");
                        primaryAliasesField.setAccessible(true);
                    } catch (NoSuchFieldException t) {
                        primaryAliasesMissing = true;
                        com.quanta.core.QuantaLog.i("QuantaNativeSettings",
                            "[memory] primary alias cleanup unavailable: " + t);
                    }
                }
                java.util.Map<?, ?> map = primaryAliasesField == null ? null
                    : (java.util.Map<?, ?>) primaryAliasesField.get(registry);
                if (map != null) {
                    for (java.util.Map.Entry<?, ?> item
                            : new java.util.ArrayList<java.util.Map.Entry<?, ?>>(map.entrySet())) {
                        if (removedGuids.contains(item.getKey())
                                || removedAliases.contains(item.getValue())) {
                            if (map.remove(item.getKey()) != null) primary++;
                        }
                    }
                }
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.i("QuantaNativeSettings",
                    "[memory] primary alias cleanup failed: " + t);
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.i("QuantaNativeSettings",
                "[memory] alias teardown unavailable: " + t);
        } finally {
            aliasesRegistered = false;
        }
        com.quanta.core.QuantaLog.i("QuantaNativeSettings",
            "[memory] settings aliases removed aliases=" + aliases
                + " prepared=" + prepared + " primary=" + primary
                + " registered=false");
    }

    public static synchronized void teardown() {
        removeAliases();
        if (regexRunnable != null) {
            QuantaClient.removeCallbacks(regexHandler, regexRunnable);
            regexRunnable = null;
        }
        int previews = previewCache.size();
        previewCache.clear();
        searchEntries.clear();
        searchEntryByGuid.clear();
        searchCacheKey = null;
        drawableIdCache.clear();
        rowIconCache = null;
        rowIconKey = null;
        subtextOwner = null;
        subtextText = null;
        themeColorCache.clear();
        permDataCache.clear();
        cachedCommunityChat = null;
        cachedCommunityTitle = null;
        cachedCommunityCount = 0;
        cachedCommunityId = 0;
        communityCachedAt = 0;
        communityRequestedAt = 0;
        iconBitmap = null;
        glyphBitmap = null;
        cloudDrawableCache = null;
        githubBitmap = null;
        OthersPage.upiBitmap = null;
        cachedLocaleSuffix = null;
        cachedAccountSuffix = null;
        cachedAccountSuffixAccount = Integer.MIN_VALUE;
        synchronized (pluginIconCache) {
            com.quanta.core.QuantaLog.i("QuantaNativeSettings",
                "[memory] plugin icon cache cleared size="
                    + pluginIconCache.size() + " hits=" + pluginIconCacheHits
                    + " misses=" + pluginIconCacheMisses);
            pluginIconCache.clear();
            pluginIconCacheHits = 0;
            pluginIconCacheMisses = 0;
        }
        com.quanta.core.QuantaLog.i("QuantaNativeSettings",
            "[memory] settings teardown previews=" + previews);
    }

    protected String previewKeySuffix() {
        StringBuilder suffix = new StringBuilder();
        suffix.append(QuantaStrings.getString(QuantaStrings.GENERAL, "General"));
        suffix.append('|').append(Theme.isCurrentThemeDark());
        suffix.append('|').append(Theme.isCurrentThemeMonet());
        suffix.append('|').append(Theme.getColor(Theme.key_windowBackgroundGray));
        suffix.append('|').append(Theme.getColor(Theme.key_chat_messagePanelSend));
        try {
            int account = UserConfig.selectedAccount;
            if (cachedAccountSuffix == null || cachedAccountSuffixAccount != account) {
                cachedAccountSuffixAccount = account;
                cachedAccountSuffix = "|" + account + "|"
                    + UserConfig.getInstance(account).getClientUserId();
            }
            suffix.append(cachedAccountSuffix);
        } catch (Throwable t) {
            if (!accountKeyFailed) {
                accountKeyFailed = true;
                com.quanta.core.QuantaLog.e("QuantaNativeSettings",
                    "previewKeySuffix account: caught Throwable", t);
            }
        }
        try {
            if (cachedLocaleSuffix == null) {
                Class<?> strings = Class.forName("org.telegram.messenger.R$string");
                cachedLocaleSuffix = "|"
                    + org.telegram.messenger.LocaleController.getString(
                        strings.getField("TypeMessage").getInt(null))
                    + "|" + org.telegram.messenger.LocaleController.getString(
                        strings.getField("BirthdaySetupTitle").getInt(null));
            }
            suffix.append(cachedLocaleSuffix);
        } catch (Throwable t) {
            if (!localeKeyFailed) {
                localeKeyFailed = true;
                com.quanta.core.QuantaLog.e("QuantaNativeSettings",
                    "previewKeySuffix locale: caught Throwable", t);
            }
        }
        return suffix.toString();
    }

    protected View cachedPreview(String cacheKey) {
        Object[] entry = previewCache.get(cacheKey);
        if (entry == null) {
            return null;
        }
        View view = entry[0] instanceof java.lang.ref.WeakReference
            ? (View) ((java.lang.ref.WeakReference<?>) entry[0]).get()
            : (View) entry[0];
        if (view == null) {
            previewCache.remove(cacheKey);
            return null;
        }
        Object owner = ((java.lang.ref.WeakReference<?>) entry[1]).get();
        if (owner != this && view.isAttachedToWindow()) {
            return null;
        }
        if (owner != this) {
            if (view.getParent() instanceof ViewGroup) {
                ((ViewGroup) view.getParent()).removeView(view);
            }
            entry[1] = new java.lang.ref.WeakReference<QuantaNativeSettings>(this);
        }
        return view;
    }

    protected void putPreview(String cacheKey, View view) {
        previewCache.put(cacheKey, new Object[]{view,
            new java.lang.ref.WeakReference<QuantaNativeSettings>(this)});
        while (previewCache.size() > 32) {
            boolean evicted = false;
            java.util.Iterator<java.util.Map.Entry<String, Object[]>> it =
                previewCache.entrySet().iterator();
            while (it.hasNext()) {
                java.util.Map.Entry<String, Object[]> entry = it.next();
                Object rawView = entry.getValue()[0];
                View entryView = rawView instanceof java.lang.ref.WeakReference
                    ? (View) ((java.lang.ref.WeakReference<?>) rawView).get()
                    : (View) rawView;
                if (!entry.getKey().equals(cacheKey)
                        && (entryView == null || !entryView.isAttachedToWindow())) {
                    it.remove();
                    evicted = true;
                    break;
                }
            }
            if (!evicted) {
                break;
            }
        }
    }

    protected interface PreviewBuilder {
        View build(Context ctx) throws Exception;
    }

    private static final java.util.HashMap<String, Integer> previewHeights =
        new java.util.HashMap<String, Integer>();
    private final java.util.HashMap<String, PreviewBuilder> pendingPreviews =
        new java.util.HashMap<String, PreviewBuilder>();

    private int previewHeight(String name) {
        Integer cached = previewHeights.get(name);
        if (cached != null && cached > 0) return cached;
        int dp = name.equals("InputFieldPreview") ? 68
            : name.equals("ReactionPreview") ? 170
            : name.equals("HideElementsPreview") ? 216
            : name.equals("AudioPreview") ? 92
            : name.equals("FabPreview") ? 140
            : name.equals("ProfilePreview") ? 240
            : name.equals("PluginPresetPreview") ? 180 : 140;
        return org.telegram.messenger.AndroidUtilities.dp(dp);
    }

    private View buildPreviewNow(String name, String cacheKey,
            PreviewBuilder builder) {
        boolean perf = com.quanta.core.QuantaPerf.enabled;
        long perfStart = System.nanoTime();
        try {
            View view = builder.build(getParentActivity());
            if (view == null) return null;
            PreviewSupport.disableTouchRecursive(view);
            putPreview(cacheKey, view);
            final String heightName = name;
            view.addOnLayoutChangeListener(
                new View.OnLayoutChangeListener() {
                    @Override public void onLayoutChange(View v, int l,
                            int t, int r, int b, int ol, int ot, int or,
                            int ob) {
                        if (b - t > 0) {
                            previewHeights.put(heightName, b - t);
                            v.removeOnLayoutChangeListener(this);
                        }
                    }
                });
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[perf] preview_ms name=" + name + " ms="
                    + (System.nanoTime() - perfStart) / 1000000);
            return view;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNative",
                "preview failed " + name, t);
            return null;
        } finally {
            if (perf) {
                com.quanta.core.QuantaPerf.record("settingsPreviewBuild",
                    System.nanoTime() - perfStart);
            }
        }
    }

    protected UItem cachedPreviewItem(final String name,
            final String cacheKey, PreviewBuilder builder) {
        if (collectingSearch) {
            return null;
        }
        View cached = cachedPreview(cacheKey);
        if (cached != null) {
            return UItem.asCustom(
                System.identityHashCode(cached) & 0x7FFFFFFF, cached);
        }
        if (!afterOpenDone && getParentActivity() != null) {
            boolean first = !pendingPreviews.containsKey(cacheKey);
            pendingPreviews.put(cacheKey, builder);
            if (first) {
                final int delay = pendingPreviews.size() * 90;
                runAfterOpen(new Runnable() {
                    @Override public void run() {
                        postUiDelayed(new Runnable() {
                            @Override public void run() {
                                PreviewBuilder pending =
                                    pendingPreviews.remove(cacheKey);
                                if (pending == null || destroyed
                                        || cachedPreview(cacheKey) != null) {
                                    return;
                                }
                                long start = System.nanoTime();
                                buildPreviewNow(name, cacheKey, pending);
                                com.quanta.core.QuantaLog.i("QuantaNative",
                                    "[perf] preview_deferred name=" + name
                                        + " ms=" + (System.nanoTime() - start)
                                            / 1000000);
                                adapterUpdateNoAnim();
                            }
                        }, delay);
                    }
                });
            }
            View placeholder = new View(getParentActivity());
            placeholder.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, previewHeight(name)));
            return UItem.asCustom(cacheKey.hashCode() & 0x7FFFFFFF,
                placeholder);
        }
        View view = buildPreviewNow(name, cacheKey, builder);
        return view == null ? null : UItem.asCustom(
            System.identityHashCode(view) & 0x7FFFFFFF, view);
    }

    protected UItem previewItem(String className, boolean arg1, boolean arg2) {
        return previewItem(className, arg1, arg2, false);
    }

    protected UItem previewItem(final String className, final boolean arg1,
            final boolean arg2, final boolean arg3) {
        if (className.equals("HideElementsPreview")
                || className.equals("AudioPreview")
                || className.equals("ReactionPreview")
                || className.equals("InputFieldPreview")) {
            String key = className + previewKeySuffixOnce();
            Object[] entry = previewCache.get(key);
            boolean sameOwner = entry != null
                && ((java.lang.ref.WeakReference<?>) entry[1]).get() == this;
            View cached = cachedPreview(key);
            boolean animate = sameOwner && cached != null
                && cached.isAttachedToWindow();
            if (cached instanceof HideElementsPreview) {
                ((HideElementsPreview) cached).setState(arg1, arg2, animate);
            } else if (cached instanceof AudioPreview) {
                ((AudioPreview) cached).setState(arg1, animate);
            } else if (cached instanceof ReactionPreview) {
                ((ReactionPreview) cached).setState(arg1, arg2, animate);
            } else if (cached instanceof InputFieldPreview) {
                ((InputFieldPreview) cached).setState(arg1, arg2, animate);
            } else {
                cached = null;
            }
            if (cached != null) {
                return UItem.asCustom(
                    System.identityHashCode(cached) & 0x7FFFFFFF, cached);
            }
            return cachedPreviewItem(className, key, new PreviewBuilder() {
                @Override public View build(Context ctx) {
                    if (className.equals("AudioPreview")) {
                        return new AudioPreview(ctx, arg1);
                    } else if (className.equals("ReactionPreview")) {
                        return new ReactionPreview(ctx,
                            QuantaStrings.getString(
                                QuantaStrings.PREVIEW_REACTION_MESSAGE,
                                "Some things are better left unexplained!"),
                            arg1, arg2);
                    } else if (className.equals("InputFieldPreview")) {
                        return new InputFieldPreview(ctx, arg1, arg2);
                    }
                    return new HideElementsPreview(ctx, arg1, arg2);
                }
            });
        }
        return cachedPreviewItem(className,
            className + arg1 + arg2 + arg3 + previewKeySuffixOnce(),
            new PreviewBuilder() {
                @Override public View build(Context ctx) {
                    if (className.equals("InputFieldPreview")) {
                        return new InputFieldPreview(ctx, arg1, arg2);
                    } else if (className.equals("AudioPreview")) {
                        return new AudioPreview(ctx, arg1);
                    } else if (className.equals("ReactionPreview")) {
                        return new ReactionPreview(ctx,
                            QuantaStrings.getString(
                                QuantaStrings.PREVIEW_REACTION_MESSAGE,
                                "Some things are better left unexplained!"),
                            arg1, arg2);
                    } else if (className.equals("HideElementsPreview")) {
                        return new HideElementsPreview(ctx, arg1, arg2);
                    } else if (className.equals("ProfilePreview")) {
                        return new ProfilePreview(ctx, arg1, arg2, arg3);
                    } else if (className.equals("PluginPresetPreview")) {
                        return new PluginPresetPreview(ctx, true, arg1);
                    } else if (className.equals("PinnedReactionsPreview")) {
                        return buildPinnedReactionsPreview(ctx, arg1, arg2);
                    }
                    return null;
                }
            });
    }

    protected View buildPinnedReactionsPreview(Context ctx, boolean isChannel, boolean enabled) {
        return null;
    }

    protected void clearPreviewCache(String className) {
        java.util.Iterator<String> it = previewCache.keySet().iterator();
        while (it.hasNext()) {
            if (it.next().startsWith(className)) {
                it.remove();
            }
        }
    }

    protected UItem previewItemInt(int value) {
        return cachedPreviewItem("FabPreview",
            "FabPreview" + value + previewKeySuffixOnce(),
            new PreviewBuilder() {
                @Override public View build(Context ctx) {
                    return new FabPreview(ctx);
                }
            });
    }

    protected void scheduleChatsPrewarm() {
        if (getClass() != QuantaNativeSettings.class || chatsPrewarmPending
                || destroyed || collectingSearch) {
            return;
        }
        chatsPrewarmPending = true;
        final JSONObject store = readStore();
        final String[] names = {"InputFieldPreview", "ReactionPreview",
            "AudioPreview"};
        final boolean[][] args = {
            {store.optBoolean("hide_bot_button", false),
                store.optBoolean("always_visible_schedule_button", false)},
            {store.optBoolean("star_reaction_hide_menu", false),
                store.optBoolean("star_reaction_hide_cells", false)},
            {store.optBoolean("enable_adaptive_audio_length", false), false}};
        com.quanta.core.QuantaLog.i("QuantaNative",
            "[perf] chats_prewarm scheduled steps=" + names.length);
        for (int i = 0; i < names.length; i++) {
            final int step = i;
            postUiDelayed(new Runnable() {
                @Override public void run() {
                    if (step == names.length - 1) {
                        chatsPrewarmPending = false;
                    }
                    if (destroyed || pagePaused) {
                        chatsPrewarmPending = false;
                        com.quanta.core.QuantaLog.i("QuantaNative",
                            "[perf] chats_prewarm skipped name=" + names[step]
                                + " paused=" + pagePaused
                                + " destroyed=" + destroyed);
                        return;
                    }
                    long start = System.nanoTime();
                    previewItem(names[step], args[step][0], args[step][1]);
                    com.quanta.core.QuantaLog.i("QuantaNative",
                        "[perf] chats_prewarm step name=" + names[step]
                            + " ms=" + (System.nanoTime() - start) / 1000000
                            + " cache=" + previewCache.size());
                }
            }, 800 + i * 300);
        }
    }

    protected void refreshPreview(String className, boolean arg1, boolean arg2) {
        refreshPreview(className, arg1, arg2, false);
    }

    protected void refreshPreview(String className, boolean arg1, boolean arg2,
            boolean arg3) {
        try {
            UItem item = previewItem(className, arg1, arg2, arg3);
            if (item == null) {
                adapterUpdateNoAnim();
                return;
            }
            Object listView = resolveListView();
            Object adapter = listView.getClass().getField("adapter").get(listView);
            adapter.getClass().getMethod("updateWithoutNotify").invoke(adapter);
            int pos = (Integer) listView.getClass().getMethod("findPositionByItemId", int.class).invoke(listView, item.id);
            if (pos < 0) {
                adapterUpdateNoAnim();
                return;
            }
            adapter.getClass().getMethod("notifyItemChanged", int.class).invoke(adapter, pos);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNativeSettings", "refreshPreview: caught Throwable", t);
            adapterUpdateNoAnim();
        }
    }

    protected void refreshPreviewInt(int value) {
        adapterUpdateNoAnim();
        for (Object[] entry : previewCache.values()) {
            Object rawView = entry[0] instanceof java.lang.ref.WeakReference
                ? ((java.lang.ref.WeakReference<?>) entry[0]).get() : entry[0];
            if (rawView instanceof FabPreview) {
                ((FabPreview) rawView).setAction(value);
            }
        }
    }

    protected void adapterUpdateNoAnim() {
        adapterUpdate(false);
    }

    public static void open(Object clientFragment) {
        ((BaseFragment) clientFragment).presentFragment(new QuantaNativeSettings());
    }

    public static void open(Object clientFragment, String alias) {
        String page = alias;
        String setting = null;
        if (alias != null && alias.contains(":")) {
            String[] parts = alias.split(":", 2);
            page = parts[0];
            setting = parts[1];
        }
        QuantaNativeSettings target = pageForAlias(page);
        if (target == null) {
            target = new QuantaNativeSettings();
            if (setting == null) {
                setting = page;
            }
        }
        ((BaseFragment) clientFragment).presentFragment(target);
        if (setting != null && !setting.isEmpty()) {
            highlightAlias(target, setting);
        }
    }

    public static synchronized void registerAliasesAtStartup() {
        if (aliasesRegistered) {
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[aliases] startup registration skipped, already done");
            return;
        }
        long startedAt = System.currentTimeMillis();
        com.quanta.core.QuantaLog.i("QuantaNative",
            "[aliases] startup registration start");
        java.util.Map<?, ?> entries = null;
        java.util.Map<?, ?> search = null;
        try {
            Object registry = settingsRegistry();
            entries = registryMap(registry, "entriesStringAlias");
            try {
                search = registryMap(registry, "preparedEntries");
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.w("QuantaNative",
                    "[aliases] search cleanup unavailable: " + t);
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[aliases] startup registration skipped, registry unavailable: " + t);
            return;
        }
        int aliasesBefore = entries.size();
        int pages = 0;
        int items = 0;
        int failures = 0;
        QuantaNativeSettings root = new QuantaNativeSettings();
        try {
            root.category(1, "msg_media", "general", "General", "general");
            root.category(2, "msg_theme", "appearance", "Appearance",
                "appearance");
            root.category(3, "msg_discussion", "chats", "Chats", "chats");
            root.category(5, "msg_permissions", "plugin_permissions",
                "Permissions", "plugin_permissions");
            root.category(4, "msg_fave", "others", "Others", "others");
            pages++;
            if (search != null) {
                for (int id = 1; id <= 6; id++) {
                    search.remove(java.util.Objects.hash(
                        QuantaNativeSettings.class.getName(), id));
                }
            }
        } catch (Throwable t) {
            failures++;
            com.quanta.core.QuantaLog.e("QuantaNative",
                "[aliases] root registration failed", t);
        }
        GeneralPage general = new GeneralPage();
        general.navExpanded = true;
        AppearancePage appearance = new AppearancePage();
        appearance.sepExpanded = true;
        ChatsPage chats = new ChatsPage();
        java.util.Arrays.fill(chats.expanded, true);
        ArrayList<QuantaNativeSettings> pageList =
            new ArrayList<QuantaNativeSettings>();
        pageList.add(general);
        pageList.add(appearance);
        pageList.add(new PluginEnginePage());
        pageList.add(chats);
        pageList.add(new OthersPage());
        pageList.add(new PermSettingsPage());
        pageList.add(new LanguagePage());
        pageList.add(new ExperimentalPage());
        pageList.add(new PinnedEmojisPage());
        pageList.add(new ContextMenuPage());
        for (QuantaNativeSettings page : pageList) {
            ArrayList<UItem> pageItems = new ArrayList<UItem>();
            try {
                if (page instanceof GeneralPage) {
                    preRegisterCollapsed(page, GeneralPage.rows);
                } else if (page instanceof AppearancePage) {
                    preRegisterCollapsed(page, AppearancePage.rows);
                } else if (page instanceof ChatsPage) {
                    preRegisterCollapsed(page, ChatsPage.rows);
                    preRegisterEditPattern((ChatsPage) page);
                }
                page.collectingSearch = true;
                page.fillItems(pageItems, null);
                pages++;
                items += pageItems.size();
            } catch (Throwable t) {
                failures++;
                com.quanta.core.QuantaLog.e("QuantaNative",
                    "[aliases] page registration failed "
                        + page.getClass().getSimpleName(), t);
            } finally {
                page.collectingSearch = false;
                if (search != null) {
                    for (UItem item : pageItems) {
                        search.remove(java.util.Objects.hash(
                            page.getClass().getName(), item.id));
                    }
                }
            }
        }
        aliasesRegistered = failures == 0;
        com.quanta.core.QuantaLog.i("QuantaNative",
            "[aliases] startup registration done pages=" + pages
                + " items=" + items
                + " aliases=" + (entries.size() - aliasesBefore)
                + " total=" + entries.size()
                + " failures=" + failures
                + " elapsedMs=" + (System.currentTimeMillis() - startedAt));
    }

    private static void preRegisterCollapsed(QuantaNativeSettings page,
            String[][] rows) {
        int toggleId = 100;
        int parentId = 0;
        String parentTitle = "";
        java.util.HashMap<String, Object[]> parents =
            new java.util.HashMap<String, Object[]>();
        for (String[] row : rows) {
            String type = row[0];
            if (!type.equals("t") && !type.equals("p") && !type.equals("c")) {
                continue;
            }
            int id = toggleId++;
            if (type.equals("p")) {
                parentId = id;
                parentTitle = row.length > 4 ? row[3] : row[2];
                if (row.length > 4) {
                    parents.put(row[4], new Object[]{id, row[3]});
                }
            } else if (type.equals("c")) {
                Object[] parent = row.length > 4 ? parents.get(row[4]) : null;
                int targetId = parent != null
                    ? (Integer) parent[0] : parentId;
                String targetTitle = parent != null
                    ? (String) parent[1] : parentTitle;
                if (targetId != 0) {
                    UItem item = UItem.asButton(targetId, targetTitle, "");
                    item.setLinkAlias(toCamelAlias(row[1]), page);
                }
            }
        }
    }

    private static void preRegisterEditPattern(ChatsPage page) {
        int toggleId = 100;
        for (String[] row : ChatsPage.rows) {
            String type = row[0];
            if (!type.equals("t") && !type.equals("p") && !type.equals("c")) {
                continue;
            }
            int id = toggleId++;
            if (row[1].equals("disable_link_preview")) {
                UItem item = UItem.asButton(id, row[3], "");
                item.setLinkAlias(
                    toCamelAlias("disableLinkPreviewExcludePattern"), page);
                return;
            }
        }
    }

    private static QuantaNativeSettings pageForAlias(String page) {
        if (page == null) {
            return null;
        }
        switch (page) {
            case "general": return new GeneralPage();
            case "appearance": return new AppearancePage();
            case "hide_folders": return new HideFoldersPage();
            case "plugin_engine": return new PluginEnginePage();
            case "plugin_presets": return new PluginEnginePage();
            case "manage_presets": return new ManagePresetsPage();
            case "experimental": return new ExperimentalPage();
            case "chats": return new ChatsPage();
            case "pinned_reactions": return new PinnedPage();
            case "pinned_emojis": return new PinnedEmojisPage();
            case "context_menu": return new ContextMenuPage();
            case "selection_menu": return new SelectionMenuPage();
            case "others": return new OthersPage();
            case "plugin_permissions": return new PermissionsPage();
            case "perm_settings": return new PermSettingsPage();
            case "debug": return new DebugPage();
            case "recent_changes": return new RecentChangesPage();
            case "cloud_backup": return new OthersPage();
            case "language": return new LanguagePage();
            default: return null;
        }
    }

    private static void highlightAlias(final QuantaNativeSettings target, final String setting) {
        target.highlightRunnable = new Runnable() {
            @Override public void run() {
                if (target.destroyed || target.getParentActivity() == null) {
                    com.quanta.core.QuantaLog.i("QuantaNative",
                        "highlight alias skipped destroyed " + setting);
                    return;
                }
                try {
                    java.util.Map<?, ?> entries =
                        registryMap(settingsRegistry(), "entriesStringAlias");
                    Object entry = entries.get(setting);
                    if (entry == null) {
                        return;
                    }
                    Object itemId = registryEntryValue(entry, "itemId");
                    if (!(itemId instanceof Integer)) {
                        com.quanta.core.QuantaLog.i("QuantaNative",
                            "highlight alias skipped " + setting + ", no itemId");
                        return;
                    }
                    target.getClass().getMethod("scrollToItem", int.class)
                        .invoke(target, (Integer) itemId);
                    com.quanta.core.QuantaLog.i("QuantaNative",
                        "highlight alias ok " + setting + " itemId=" + itemId);
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.w("QuantaNative", "highlight alias failed " + setting + ": " + t);
                }
            }
        };
        QuantaClient.postDelayed(target.highlightRunnable, 600);
    }

    protected static int dp(Context context, float value) {
        return (int) (value * context.getResources().getDisplayMetrics().density + 0.5f);
    }

    protected static int themeColor(String keyName) {
        try {
            Integer key = themeColorCache.get(keyName);
            if (key == null) {
                key = Theme.class.getField(keyName).getInt(null);
                themeColorCache.put(keyName, key);
            }
            return Theme.getColor(key);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNativeSettings", "themeColor: caught Throwable", t);
            return 0xFF000000;
        }
    }

    private static Bitmap renderSvg(byte[] raw, int size, boolean yellow) throws Exception {
        Class<?> svgClass = Class.forName("com.caverock.androidsvg.SVG");
        Object svg = svgClass.getMethod("getFromInputStream", java.io.InputStream.class)
            .invoke(null, new ByteArrayInputStream(raw));
        svgClass.getMethod("setDocumentWidth", float.class).invoke(svg, (float) size);
        svgClass.getMethod("setDocumentHeight", float.class).invoke(svg, (float) size);
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        if (yellow) {
            Paint paint = new Paint();
            paint.setARGB(255, 255, 221, 0);
            canvas.drawPaint(paint);
        }
        svgClass.getMethod("renderToCanvas", Canvas.class).invoke(svg, canvas);
        return bitmap;
    }

    private static Bitmap quantaIcon(Context context, String svgBase64) {
        if (iconBitmap != null) {
            return iconBitmap;
        }
        try {
            iconBitmap = renderSvg(Base64.decode(svgBase64, Base64.DEFAULT),
                dp(context, 112), false);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNative", "icon render failed", t);
        }
        return iconBitmap;
    }

    private static boolean isMonetTheme() {
        try {
            return Theme.isCurrentThemeMonet();
        } catch (Throwable t) {
            return false;
        }
    }

    private static Bitmap quantaGlyph(Context context, String svgBase64) {
        if (glyphBitmap != null) {
            return glyphBitmap;
        }
        try {
            String svgText = new String(Base64.decode(svgBase64, Base64.DEFAULT),
                java.nio.charset.StandardCharsets.UTF_8)
                .replace("<rect width=\"2160\" height=\"2160\" fill=\"url(#bg)\"/>", "")
                .replace("stroke=\"url(#ring)\"", "stroke=\"#fff\"")
                .replace(" mask=\"url(#fade)\"", "");
            int size = dp(context, 112);
            Bitmap bitmap = renderSvg(
                svgText.getBytes(java.nio.charset.StandardCharsets.UTF_8), size, false);
            int crop = (int) (size * 0.16f);
            glyphBitmap = Bitmap.createBitmap(bitmap, crop, crop,
                size - crop * 2, size - crop * 2);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNative", "glyph render failed", t);
        }
        return glyphBitmap;
    }

    public static Object createRow(Object contextObject, String svgBase64) {
        return createRow(contextObject, svgBase64, null);
    }

    public static Object createRow(Object contextObject, String svgBase64,
            Object owner) {
        Context context = (Context) contextObject;
        boolean md3 = newSettingsStyle();
        Drawable icon = rowIconDrawable(context, svgBase64, md3);
        CharSequence title = QuantaStrings.getString(QuantaStrings.QUANTA_PREFERENCES, "Quanta! Preferences");
        UItem row = icon == null ? UItem.asButton(987002, title)
            : UItem.asButton(987002, icon, title);
        if (owner == null || subtextOwner == null
                || subtextOwner.get() != owner || subtextText == null) {
            String[] lines = QuantaStrings.getString(
                QuantaStrings.QUANTA_PREFERENCES_SUBTEXT,
                "Quantafied preferences").split("\n");
            int index = new java.util.Random().nextInt(lines.length);
            subtextText = lines[index];
            subtextOwner = owner == null ? null
                : new java.lang.ref.WeakReference<Object>(owner);
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[settings] preferences subtext selected index=" + index
                + "/" + lines.length);
        }
        if (subtextMd3 == null || subtextMd3.booleanValue() != md3) {
            subtextMd3 = Boolean.valueOf(md3);
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[settings] preferences row md3=" + md3
                + " subtext=" + md3 + " pad=" + (md3 ? 62 : 64)
                + " height=" + (md3 ? 64 : 50)
                + " icon=" + (md3 ? 36 : 28)
                + " radius=" + (md3 ? 18 : 10));
        }
        row.subtext = md3 ? subtextText : null;
        row.pad = md3 ? 62 : 64;
        row.intValue = md3 ? 64 : 50;
        return row.showDivider(false);
    }

    private static boolean newSettingsStyle() {
        if (newSettingsStyleMissing) {
            return false;
        }
        try {
            if (newSettingsStyleMethod == null) {
                newSettingsStyleMethod = Class.forName(
                    "com.exteragram.messenger.ExteraConfig")
                    .getMethod("getNewSettingsStyle");
            }
            return Boolean.TRUE.equals(newSettingsStyleMethod.invoke(null));
        } catch (NoSuchMethodException | ClassNotFoundException t) {
            newSettingsStyleMissing = true;
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[settings] preferences row md3 unavailable, normal row cause="
                + t);
            return false;
        } catch (Throwable t) {
            if (subtextMd3 == null) {
                com.quanta.core.QuantaLog.w("QuantaNative",
                    "[settings] preferences row md3 check failed, normal row cause="
                    + t);
            }
            return false;
        }
    }

    private static Drawable rowIconDrawable(Context context, String svgBase64,
            boolean md3) {
        boolean monet = isMonetTheme();
        String key = md3 + "|" + monet + "|" + themeColor("key_chats_actionBackground")
            + "|" + themeColor("key_chats_actionIcon") + "|"
            + context.getResources().getDisplayMetrics().density;
        if (rowIconCache != null && key.equals(rowIconKey)) {
            return rowIconCache;
        }
        int size = dp(context, md3 ? 36 : 28);
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        if (monet) {
            Bitmap glyph = quantaGlyph(context, svgBase64);
            if (glyph == null) {
                return null;
            }
            Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
            fill.setColor(themeColor("key_chats_actionBackground"));
            float radius = dp(context, md3 ? 18 : 10);
            canvas.drawRoundRect(0, 0, size, size, radius, radius, fill);
            Paint tint = new Paint(Paint.ANTI_ALIAS_FLAG);
            tint.setColorFilter(new PorterDuffColorFilter(themeColor("key_chats_actionIcon"), PorterDuff.Mode.SRC_IN));
            int glyphSize = dp(context, 24);
            int offset = (size - glyphSize) / 2;
            canvas.drawBitmap(glyph, null, new Rect(offset, offset, offset + glyphSize, offset + glyphSize), tint);
        } else {
            Bitmap icon = quantaIcon(context, svgBase64);
            if (icon == null) {
                return null;
            }
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            Path path = new Path();
            float radius = dp(context, md3 ? 18 : 10);
            path.addRoundRect(0, 0, size, size, radius, radius, Path.Direction.CW);
            canvas.clipPath(path);
            canvas.drawBitmap(icon, null, new Rect(0, 0, size, size), paint);
        }
        Drawable base = new UntintedDrawable(context.getResources(), out);
        int shift = md3 ? dp(context, 4) : 0;
        int lift = dp(context, md3 ? 3 : 1);
        boolean rtl = context.getResources().getConfiguration()
            .getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        rowIconCache = new InsetDrawable(base, rtl ? shift : -shift, -lift,
            rtl ? -shift : shift, lift);
        rowIconKey = key;
        return rowIconCache;
    }

    private static class UntintedDrawable extends BitmapDrawable {
        UntintedDrawable(Resources resources, Bitmap bitmap) {
            super(resources, bitmap);
        }
        @Override public void setColorFilter(ColorFilter colorFilter) { }
        @Override public void setColorFilter(int color, PorterDuff.Mode mode) { }
    }

    @Override
    public String getTitle() {
        return "Quanta!";
    }

    @Override
    protected boolean needHideTitle() {
        return getClass() == QuantaNativeSettings.class;
    }

    protected static int drawableId(String name) {
        Integer id = drawableIdCache.get(name);
        if (id != null) {
            return id;
        }
        try {
            Class<?> rDrawable = Class.forName("org.telegram.messenger.R$drawable");
            id = rDrawable.getField(name).getInt(null);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNativeSettings", "drawableId: caught Throwable", t);
            id = 0;
        }
        drawableIdCache.put(name, id);
        return id;
    }

    private static JSONObject cachedStore;
    private static long cachedStoreGeneration = -1;

    protected JSONObject readStore() {
        QuantaConfig.load(getParentActivity());
        long generation = QuantaConfig.generation();
        if (cachedStore != null && generation == cachedStoreGeneration) {
            return cachedStore;
        }
        cachedStore = QuantaConfig.snapshot();
        cachedStoreGeneration = generation;
        return cachedStore;
    }

    protected void writeStore(JSONObject store) {
        QuantaConfig.load(getParentActivity());
        QuantaConfig.syncFrom(store);
    }

    protected void pythonCallback(String method, Object... args) {
        if (method.startsWith("nativePerm") || method.startsWith("nativeCloud")
                || method.startsWith("nativeDebug")) {
            permDataCache.clear();
        }
        try {
            Python.getInstance().getModule("ElyxPlugins.quanta.main").callAttr(method, args);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNative", "callback failed " + method, t);
        }
    }

    protected JSONObject cachedJavaData(String key) {
        Object[] cached = permDataCache.get(key);
        return cached == null ? null : (JSONObject) cached[0];
    }

    protected JSONObject putJavaData(String key, String raw) {
        try {
            JSONObject data = new JSONObject(raw == null ? "{}" : raw);
            if (!data.optBoolean("scanPending", false)) {
                permDataCache.put(key, new Object[]{data});
            }
            return data;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNative", "java data failed " + key, t);
            return new JSONObject();
        }
    }

    protected JSONObject cloudData() {
        if (collectingSearch) {
            JSONObject cached = cachedJavaData("nativeCloudData[]");
            return cached != null ? cached : new JSONObject();
        }
        JSONObject cached = cachedJavaData("nativeCloudData[]");
        if (cached != null) {
            return cached;
        }
        long cloudStartNs = System.nanoTime();
        try {
            Object raw = com.quanta.core.QuantaDexLoader.extrasCall(
                "com.quanta.others.QuantaCloud", "nativeCloudData", new Class<?>[0]);
            JSONObject result = putJavaData("nativeCloudData[]",
                raw == null ? "{\"scanPending\":true}" : String.valueOf(raw));
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[perf] cloud_data_ms=" + (System.nanoTime() - cloudStartNs) / 1000000);
            return result;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNative", "cloud data failed", t);
            return new JSONObject();
        }
    }

    protected JSONObject debugFilesData() {
        JSONObject cached = cachedJavaData("nativeDebugFilesData[]");
        if (cached != null) {
            return cached;
        }
        try {
            Object raw = com.quanta.core.QuantaDexLoader.extrasCall(
                "com.quanta.others.QuantaDebug", "nativeDebugFilesData", new Class<?>[0]);
            return putJavaData("nativeDebugFilesData[]",
                raw == null ? "{}" : String.valueOf(raw));
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNative", "debug files data failed", t);
            return new JSONObject();
        }
    }

    protected void cloudAction(String action) {
        permDataCache.clear();
        com.quanta.core.QuantaLog.i("QuantaNative", "cloud action tapped " + action);
        try {
            com.quanta.core.QuantaDexLoader.extrasCall("com.quanta.others.QuantaCloud", "nativeCloudAction", new Class<?>[]{String.class}, action);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNative", "cloud action failed " + action, t);
        }
    }

    protected void debugAction(String action) {
        permDataCache.clear();
        com.quanta.core.QuantaLog.i("QuantaNative", "debug action tapped " + action);
        try {
            com.quanta.core.QuantaDexLoader.extrasCall("com.quanta.others.QuantaDebug", "nativeDebugAction", new Class<?>[]{String.class, Object.class}, action, getParentActivity());
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNative", "debug action failed " + action, t);
        }
    }

    protected Class<?> permPageClass() throws Exception {
        if (!com.quanta.core.QuantaDexLoader.isReady(com.quanta.core.QuantaClient.dex)) {
            throw new IllegalStateException("dex not ready");
        }
        android.app.Activity activity = getParentActivity();
        android.content.Context ctx = activity != null ? activity
            : com.quanta.core.QuantaClient.context();
        return com.quanta.core.QuantaDexLoader.loadClass("permissions.dex",
            "com.quanta.permissions.QuantaPermissionsPage",
            ctx != null ? ctx.getClass().getClassLoader()
                : getClass().getClassLoader());
    }

    protected JSONObject permPageData(String method, String pid) {
        String key = method + "[" + (pid == null ? "" : pid) + "]";
        JSONObject cached = cachedJavaData(key);
        if (cached != null) {
            return cached;
        }
        long permStartNs = System.nanoTime();
        try {
            Object raw = pid == null
                ? permPageClass().getMethod(method).invoke(null)
                : permPageClass().getMethod(method, String.class).invoke(null, pid);
            JSONObject result = putJavaData(key, raw == null ? "{}" : String.valueOf(raw));
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[perf] perm_data_ms=" + (System.nanoTime() - permStartNs) / 1000000
                    + " method=" + method);
            return result;
        } catch (Throwable t) {
            Throwable cause = t instanceof java.lang.reflect.InvocationTargetException
                    && ((java.lang.reflect.InvocationTargetException) t).getCause() != null
                ? ((java.lang.reflect.InvocationTargetException) t).getCause() : t;
            if (cause instanceof IllegalStateException
                    || cause instanceof NullPointerException) {
                com.quanta.core.QuantaLog.w("QuantaNative",
                    "perm page data unavailable " + method + " cause=" + cause);
            } else {
                com.quanta.core.QuantaLog.e("QuantaNative", "perm page data failed " + method, t);
            }
            return new JSONObject();
        }
    }

    protected void permPageAction(String method, Object... args) {
        permDataCache.clear();
        com.quanta.core.QuantaLog.i("QuantaNative", "perm action tapped " + method);
        try {
            Class<?>[] sig = new Class<?>[args.length];
            for (int idx = 0; idx < args.length; idx++) {
                Object arg = args[idx];
                sig[idx] = arg instanceof Boolean ? boolean.class
                    : arg instanceof Integer ? int.class : String.class;
            }
            permPageClass().getMethod(method, sig).invoke(null, args);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNative", "perm action failed " + method, t);
        }
    }

    protected void debugFile(String action, String full, String rel) {
        permDataCache.clear();
        com.quanta.core.QuantaLog.i("QuantaNative", "debug file tapped " + action + " " + rel);
        try {
            com.quanta.core.QuantaDexLoader.extrasCall("com.quanta.others.QuantaDebug", "nativeDebugFile", new Class<?>[]{String.class, String.class, String.class}, action, full, rel);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNative", "debug file failed " + action, t);
        }
    }

    private static final java.util.HashMap<String, String> aliasCache =
        new java.util.HashMap<String, String>();

    protected static String toCamelAlias(String alias) {
        if (alias == null) {
            return "";
        }
        String cachedAlias = aliasCache.get(alias);
        if (cachedAlias != null) {
            return cachedAlias;
        }
        StringBuilder out = new StringBuilder();
        boolean upperNext = false;
        for (int i = 0; i < alias.length(); i++) {
            char c = alias.charAt(i);
            if (c == '_' || c == '-') {
                upperNext = true;
            } else if (upperNext) {
                out.append(Character.toUpperCase(c));
                upperNext = false;
            } else {
                out.append(c);
            }
        }
        String result = out.toString();
        aliasCache.put(alias, result);
        return result;
    }

    protected interface EmojiPickerCallback {
        void onEmojiSelected(String emoticon, long documentId);
        void onBackspace();
    }

    private Object emojiPickerSheet;
    private boolean emojiPickerSheetOpen;

    protected void openEmojiPickerSheet(final EmojiPickerCallback callback, final String logTag) {
        if (emojiPickerSheetOpen) {
            boolean showing = false;
            try {
                showing = emojiPickerSheet != null && Boolean.TRUE.equals(
                    emojiPickerSheet.getClass().getMethod("isShowing").invoke(emojiPickerSheet));
            } catch (Throwable ignored) {
            }
            if (showing) {
                return;
            }
            emojiPickerSheetOpen = false;
            emojiPickerSheet = null;
        }
        try {
            Context activity = getParentActivity();
            android.view.inputmethod.InputMethodManager imm =
                (android.view.inputmethod.InputMethodManager) activity
                    .getSystemService(Context.INPUT_METHOD_SERVICE);
            View focus = getFragmentView();
            if (imm != null && focus != null) {
                imm.hideSoftInputFromWindow(focus.getWindowToken(), 0);
            }
            LinearLayout container = new LinearLayout(activity);
            container.setOrientation(LinearLayout.VERTICAL);
            android.graphics.drawable.GradientDrawable bg =
                new android.graphics.drawable.GradientDrawable();
            float radius = dp(activity, 24);
            bg.setCornerRadii(new float[]{radius, radius, radius, radius, 0, 0, 0, 0});
            bg.setColor(themeColor("key_windowBackgroundWhite"));
            container.setBackground(bg);
            container.setClipToOutline(true);
            container.setPadding(0, dp(activity, 8), 0, dp(activity, 24));
            android.widget.FrameLayout emojiContainer = new android.widget.FrameLayout(activity);
            Class<?> emojiViewClass = Class.forName("org.telegram.ui.Components.EmojiView");
            Object emojiView = emojiViewClass.getConstructor(BaseFragment.class, boolean.class,
                boolean.class, boolean.class, Context.class, boolean.class,
                Class.forName("org.telegram.tlgen.TLGen_ChatFull"),
                android.view.ViewGroup.class, boolean.class,
                Theme.ResourcesProvider.class, boolean.class).newInstance(this, true, false, false, activity, false, null, null,
                true, null, false);
            Class<?> delegateClass =
                Class.forName("org.telegram.ui.Components.EmojiView$EmojiViewDelegate");
            Object delegate = java.lang.reflect.Proxy.newProxyInstance(
                delegateClass.getClassLoader(), new Class<?>[]{delegateClass},
                new java.lang.reflect.InvocationHandler() {
                    @Override
                    public Object invoke(Object proxy, java.lang.reflect.Method method, Object[] args) {
                        String name = method.getName();
                        if (name.equals("onEmojiSelected") && args != null && args[0] != null) {
                            callback.onEmojiSelected(String.valueOf(args[0]), 0);
                        } else if (name.equals("onCustomEmojiSelected") && args != null
                                && ((Number) args[0]).longValue() != 0) {
                            callback.onEmojiSelected(null, ((Number) args[0]).longValue());
                        } else if (name.equals("onBackspace")) {
                            callback.onBackspace();
                            return true;
                        } else if (name.equals("isUserSelf")) {
                            return true;
                        } else if (name.equals("hashCode")) {
                            return System.identityHashCode(proxy);
                        } else if (name.equals("equals")) {
                            return proxy == args[0];
                        } else if (name.equals("toString")) {
                            return "QuantaEmojiDelegate";
                        }
                        Class<?> returnType = method.getReturnType();
                        if (returnType == boolean.class) {
                            return false;
                        }
                        if (returnType == int.class || returnType == long.class
                                || returnType == float.class || returnType == double.class) {
                            return 0;
                        }
                        return com.quanta.core.QuantaClient.proxyDefault(method);
                    }
                });
            emojiViewClass.getMethod("setDelegate", delegateClass).invoke(emojiView, delegate);
            emojiViewClass.getMethod("updateColors").invoke(emojiView);
            ((View) emojiView).setVisibility(View.VISIBLE);
            emojiContainer.addView((View) emojiView, new android.widget.FrameLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 300)));
            container.addView(emojiContainer, new LinearLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 300)));
            Class<?> builderClass = Class.forName("org.telegram.ui.ActionBar.BottomSheet$Builder");
            Object builder = builderClass.getConstructor(Context.class, boolean.class)
                .newInstance(activity, true);
            builderClass.getMethod("setCustomView", View.class).invoke(builder, container);
            emojiPickerSheet = builderClass.getMethod("create").invoke(builder);
            emojiPickerSheet.getClass().getMethod("setApplyBottomPadding", boolean.class)
                .invoke(emojiPickerSheet, false);
            emojiPickerSheet.getClass().getMethod("fixNavigationBar", int.class)
                .invoke(emojiPickerSheet, themeColor("key_windowBackgroundWhite"));
            emojiPickerSheet.getClass().getMethod("setCanDismissWithSwipe", boolean.class)
                .invoke(emojiPickerSheet, false);
            try {
                emojiPickerSheet.getClass().getMethod("setOnDismissListener",
                    android.content.DialogInterface.OnDismissListener.class)
                    .invoke(emojiPickerSheet, new android.content.DialogInterface.OnDismissListener() {
                        @Override
                        public void onDismiss(android.content.DialogInterface dialog) {
                            emojiPickerSheetOpen = false;
                            emojiPickerSheet = null;
                            com.quanta.core.QuantaLog.i("QuantaNative",
                                "[" + logTag + "] emoji sheet dismissed");
                        }
                    });
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaNativeSettings", "emojiFieldSheet: caught Throwable", ignored);
            }
            emojiPickerSheetOpen = true;
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[" + logTag + "] emoji sheet opened");
            emojiPickerSheet.getClass().getMethod("show").invoke(emojiPickerSheet);
        } catch (Throwable t) {
            emojiPickerSheetOpen = false;
            com.quanta.core.QuantaLog.e("QuantaNative", "[" + logTag + "] emoji field sheet failed", t);
        }
    }

    protected void applyToggle(String key, boolean value) {
        QuantaConfig.load(getParentActivity());
        QuantaConfig.set(key, value);
        com.quanta.core.QuantaClient.applyToggle(key, value);
        com.quanta.core.QuantaServerConfig.Telemetry.event("feature_toggle", "ok",
            "", key, 0);
    }

    @Override
    public View createView(Context context) {
        createStartNs = System.nanoTime();
        fillSuffixCache = null;
        fillBlockedCache = -1;
        com.quanta.core.QuantaClient.marqueeSettings(this,
            this instanceof ServerPage ? 2 : 1);
        boolean perf = com.quanta.core.QuantaPerf.enabled;
        long perfStart = System.nanoTime();
        long preNs = System.nanoTime();
        try {
            if (getClass() == QuantaNativeSettings.class) {
                com.quanta.core.QuantaServerConfig.refreshIfStale();
                permDataCache.clear();
            }
            if (actionBar != null) {
                setupActionBarButtons(context);
            }
            long superNs = System.nanoTime();
            View root = super.createView(context);
            long postNs = System.nanoTime();
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[perf] create_ms page=" + getClass().getSimpleName()
                    + " pre=" + (superNs - preNs) / 1000000
                    + " super=" + (postNs - superNs) / 1000000
                    + " since_tap_ms=" + (tapNs == 0 ? -1
                        : (postNs - tapNs) / 1000000));
            final Context appContext = context;
            runAfterOpen(new Runnable() {
                @Override public void run() {
                    QuantaPresets.prewarmGlassSelector(appContext);
                    scheduleChatsPrewarm();
                }
            });
            afterOpenFallback = new Runnable() {
                @Override public void run() {
                    flushAfterOpen("fallback");
                }
            };
            QuantaClient.postDelayed(afterOpenFallback, 450);
            if (root != null) {
                root.getViewTreeObserver().addOnPreDrawListener(
                    new android.view.ViewTreeObserver.OnPreDrawListener() {
                        @Override public boolean onPreDraw() {
                            try {
                                root.getViewTreeObserver()
                                    .removeOnPreDrawListener(this);
                            } catch (Throwable ignored) {
                            }
                            com.quanta.core.QuantaLog.i("QuantaNative",
                                "[perf] first_frame_ms page="
                                    + getClass().getSimpleName()
                                    + " create_to_frame_ms="
                                    + (System.nanoTime() - createStartNs)
                                        / 1000000
                                    + " since_tap_ms=" + (tapNs == 0 ? -1
                                        : (System.nanoTime() - tapNs)
                                            / 1000000));
                            return true;
                        }
                    });
            }
            if (!collectingSearch) {
                String page = getClass().getSimpleName()
                    .replaceAll("Page$", "")
                    .replaceAll("([a-z])([A-Z])", "$1_$2")
                    .toLowerCase(java.util.Locale.US);
                com.quanta.core.QuantaServerConfig.Telemetry.event("settings_open",
                    "ok", "", page.isEmpty() ? "main" : page, 0);
            }
            freezeListView();
            if (!searchIconAdded) {
                setupActionBarButtons(context);
            }
            return root;
        } finally {
            if (perf) {
                com.quanta.core.QuantaPerf.record(
                    "settingsPageBuild:" + getClass().getSimpleName(),
                    System.nanoTime() - perfStart);
            }
        }
    }

    private static final java.util.HashMap<Class<?>, java.lang.reflect.Field> listViewFields =
        new java.util.HashMap<Class<?>, java.lang.reflect.Field>();

    protected Object resolveListView() {
        try {
            java.lang.reflect.Field field = listViewFields.get(getClass());
            if (field == null) {
                Class<?> cls = getClass();
                while (cls != null) {
                    try {
                        field = cls.getDeclaredField("listView");
                        field.setAccessible(true);
                        listViewFields.put(getClass(), field);
                        break;
                    } catch (NoSuchFieldException e) {
                        cls = cls.getSuperclass();
                    }
                }
                if (field == null) {
                    return null;
                }
            }
            return field.get(this);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNative", "list view lookup failed", t);
            return null;
        }
    }

    private void freezeListView() {
        try {
            Object listView = resolveListView();
            if (listView == null) {
                return;
            }
            if (fixedSizeMethod == null) {
                fixedSizeMethod = listView.getClass().getMethod(
                    "setHasFixedSize", boolean.class);
                itemAnimatorMethod = listView.getClass().getMethod("setItemAnimator",
                    Class.forName("androidx.recyclerview.widget.RecyclerView$ItemAnimator"));
            }
            fixedSizeMethod.invoke(listView, true);
            if (expandAnimator == null) {
                expandAnimator = listView.getClass().getMethod("getItemAnimator").invoke(listView);
            }
            itemAnimatorMethod.invoke(listView, new Object[]{null});
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNative", "freezeListView failed", t);
        }
    }

    private void setupActionBarButtons(Context context) {
        if (actionBar == null || searchIconAdded) {
            return;
        }
        ActionBarMenu menu = actionBar.menu != null ? actionBar.menu : actionBar.createMenu();
        if (menu == null) {
            return;
        }
        if (getClass() == QuantaNativeSettings.class && menu.getItem(1001) == null) {
            Drawable cloudIcon = cloudDrawable(context);
            ActionBarMenuItem cloudItem = cloudIcon != null
                ? menu.addItem(1001, cloudIcon)
                : menu.addItem(1001, drawableId("msg_archive"));
            if (cloudItem != null) {
                cloudItem.setContentDescription(QuantaStrings.getString(
                    QuantaStrings.CLOUD_BACKUP_TITLE, "Cloud Backup"));
                setupCloudPopup(context, cloudItem);
            }
        }
        if (menu.getItem(1002) != null) {
            searchIconAdded = true;
            return;
        }
        if (getClass() == PermissionsPage.class
                || getClass() == PluginPermPage.class
                || getClass() == SelectionMenuPage.class
                || getClass() == ContextMenuPage.class
                || getClass() == ManagePresetsPage.class) {
            searchIconAdded = true;
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[settings] search button removed page="
                    + getClass().getSimpleName());
            return;
        }
        if (getClass() == ServerPage.class || getClass() == HideFoldersPage.class
                || getClass() == RecentChangesPage.class
                || getClass() == QuantaViewReportsPage.class) {
            boolean hideFolders = getClass() == HideFoldersPage.class;
            boolean recentChanges = getClass() == RecentChangesPage.class;
            boolean viewReports = getClass() == QuantaViewReportsPage.class;
            ActionBarMenuItem resetItem = menu.addItem(1002, drawableId("msg_reset"),
                getResourceProvider());
            if (resetItem == null) {
                com.quanta.core.QuantaLog.e("QuantaNative", hideFolders
                    ? "[hiddenfolders] action bar reset button failed"
                    : recentChanges
                    ? "[changelog] action bar retry button failed"
                    : "[server] action bar reset button failed");
                return;
            }
            resetItem.setContentDescription(hideFolders
                ? QuantaStrings.get("reset", "Reset")
                : recentChanges
                ? QuantaStrings.getString(QuantaStrings.DEX_SETUP_RETRY, "Retry")
                : QuantaStrings.get("force_fetch", "Force fetch"));
            resetItem.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    if (hideFolders) {
                        ((HideFoldersPage) QuantaNativeSettings.this)
                            .resetHiddenFolders();
                    } else if (recentChanges) {
                        ((RecentChangesPage) QuantaNativeSettings.this)
                            .retryFetch();
                    } else if (viewReports) {
                        ((QuantaViewReportsPage) QuantaNativeSettings.this)
                            .refresh();
                    } else {
                        ((ServerPage) QuantaNativeSettings.this).forceFetch();
                    }
                }
            });
            if (hideFolders) {
                ((HideFoldersPage) this).resetItem = resetItem;
                ((HideFoldersPage) this).syncResetItem();
            }
            searchIconAdded = true;
            return;
        }
        int icon = drawableId("outline_header_search");
        if (icon == 0) {
            icon = drawableId("msg_search");
        }
        ActionBarMenuItem item = menu.addItem(1002, icon, getResourceProvider());
        if (item == null) {
            return;
        }
        item.setIsSearchField(true).setActionBarMenuItemSearchListener(
            new ActionBarMenuItem.ActionBarMenuItemSearchListener() {
                @Override
                public void onSearchExpand() {
                    searchExpanded = true;
                    syncCloudVisibility();
                    searchQuery = "";
                    loadSearchRecent();
                    adapterUpdate();
                    searchExpandRunnable = new Runnable() {
                        @Override public void run() {
                            if (searchExpanded && !destroyed
                                    && getParentActivity() != null) {
                                prepareSearchEntries();
                                adapterUpdate();
                            }
                        }
                    };
                    QuantaClient.postDelayed(searchExpandRunnable, 350);
                }

                @Override
                public void onSearchCollapse() {
                    searchExpanded = false;
                    syncCloudVisibility();
                    searchQuery = "";
                    adapterUpdate();
                }

                @Override
                public void onTextChanged(EditText editText) {
                    final String text = editText.getText() == null
                        ? "" : editText.getText().toString();
                    if (searchHandler == null) {
                        searchHandler = new android.os.Handler(
                            android.os.Looper.getMainLooper());
                    }
                    if (searchRunnable != null) {
                        QuantaClient.removeCallbacks(searchHandler, searchRunnable);
                    }
                    searchRunnable = new Runnable() {
                        @Override public void run() {
                            searchQuery = text;
                            adapterUpdate();
                        }
                    };
                    QuantaClient.postDelayed(searchHandler, searchRunnable, 300);
                }
            });
        item.setSearchFieldHint(QuantaStrings.getString(QuantaStrings.SEARCH, "Search"));
        searchIconAdded = true;
    }

    @Override
    public void onResume() {
        super.onResume();
        pagePaused = false;
        com.quanta.core.QuantaClient.marqueeSettings(this,
            this instanceof ServerPage ? 2 : 1);
        if (actionBar != null) {
            actionBar.setTitle(needHideTitle() ? "" : getTitle());
        }
        if (getClass() == QuantaNativeSettings.class) {
            runAfterOpen(new Runnable() {
                @Override public void run() {
                    if (!communityFresh()) {
                        registerCommunityObserver();
                    }
                    maybeCheckNewDeviceCloud(0);
                    scheduleChatsPrewarm();
                }
            });
        }
    }

    private static final String cloudPathData =
        "M 5.61 18.14 L 18.71 18.14 C 19.4307 18.1775 20.1439 17.9776 20.7402 17.5711 "
        + "C 21.3365 17.1646 21.7831 16.5737 22.0116 15.8892 C 22.2401 15.2046 22.2378 14.4640 22.0052 13.7808 "
        + "C 21.7726 13.0976 21.3224 12.5095 20.7236 12.1066 C 20.1248 11.7037 19.4105 11.5082 18.6900 11.5500 "
        + "C 18.8350 10.3202 18.5249 9.0798 17.8181 8.0629 C 17.1114 7.0460 16.0569 6.3229 14.8537 6.0301 "
        + "C 13.6504 5.7373 12.3816 5.8950 11.2867 6.4734 C 10.1917 7.0519 9.3463 8.0111 8.9100 9.1700 "
        + "C 8.5533 8.8155 8.0980 8.5768 7.6035 8.4851 C 7.1091 8.3935 6.5984 8.4530 6.1384 8.6561 "
        + "C 5.6783 8.8591 5.2901 9.1962 5.0246 9.6233 C 4.7591 10.0503 4.6285 10.5476 4.6500 11.0500 "
        + "C 3.8079 11.2823 3.0787 11.8121 2.5974 12.5410 C 2.1161 13.2700 1.9155 14.1488 2.0327 15.0144 "
        + "C 2.1499 15.8800 2.5770 16.6738 3.2348 17.2485 C 3.8926 17.8232 4.7365 18.1400 5.6100 18.1400 Z";

    private static Drawable cloudDrawableCache;

    private Drawable cloudDrawable(Context context) {
        if (cloudDrawableCache != null) {
            return cloudDrawableCache;
        }
        cloudDrawableCache = vectorDrawable(context, cloudPathData, true);
        return cloudDrawableCache;
    }

    private static final String cloudUploadPath =
        "M11.06,12.71L10.1,13.65q-0.28,0.26-0.65,0.26T8.79,13.63q-0.26-0.26-0.26-0.64t0.26-0.66l2.55-2.56Q11.62,9.48 12,9.48t0.66,0.29l2.56,2.56q0.26,0.26 0.27,0.64t-0.28,0.67q-0.26,0.26-0.64,0.27t-0.66-0.26l-0.98-0.94V17.9h5.48q1.03,0 1.75-0.71t0.71-1.76t-0.72-1.75q-0.72-0.71-1.75-0.71H16.93V11.02q0-2.04-1.44-3.48T12,6.1T8.52,7.54Q7.08,8.98 7.08,11.02H6.58q-1.44,0-2.45,0.99T3.13,14.45t1.01,2.44T6.58,17.9H8.25q0.39,0 0.66,0.28t0.28,0.66q0,0.39-0.28,0.66T8.25,19.77H6.58q-2.2,0-3.76-1.53T1.25,14.51q0-1.89 1.16-3.37T5.43,9.27Q6.01,7.02 7.85,5.63Q9.68,4.22 12,4.22q2.84,0 4.82,1.98t1.98,4.81V11.1q1.68,0.13 2.81,1.39t1.14,2.93q0,1.81-1.27,3.09q-1.27,1.27-3.07,1.27H12.94q-0.77,0-1.32-0.55T11.06,17.9V12.71Z";
    private static final String cloudDownloadPath =
        "M11.06,12.25V6.19Q9.16,6.56 8.12,8T7.08,11.02H6.58q-1.43,0-2.44,1T3.13,14.46T4.13,16.9t2.44,1H18.41q1.04,0 1.76-0.71t0.72-1.75t-0.72-1.75T18.4,12.98H16.93V11.02q0-1.25-0.58-2.3T14.81,6.99V4.84q1.85,0.84 2.92,2.5t1.08,3.69v0.09q1.68,0.13 2.81,1.39t1.14,2.94q0,1.8-1.27,3.07q-1.27,1.27-3.08,1.27H6.59q-2.2,0-3.76-1.52T1.26,14.53q0-1.9 1.16-3.38T5.44,9.27Q5.86,7.47 7.5,5.88t3.56-1.59q0.77,0 1.32,0.54t0.55,1.32v6.1l0.98-0.94q0.27-0.26 0.64-0.27t0.66,0.28q0.28,0.28 0.28,0.66t-0.28,0.66l-2.55,2.55Q12.38,15.48 12,15.48t-0.66-0.29L8.79,12.64q-0.26-0.26-0.27-0.64T8.8,11.33q0.26-0.26 0.64-0.27t0.66,0.26l0.96,0.94Z";
    private static final String cloudSyncPath =
        "M6.04,12.04q0,1.11 0.42,2.17q0.42,1.06 1.32,1.96L8.1,16.5V14.96q0-0.39 0.28-0.66t0.66-0.28q0.39,0 0.66,0.28t0.28,0.66v3.92q0,0.39-0.28,0.66T9.04,19.83H5.11q-0.39,0-0.66-0.27q-0.28-0.28-0.28-0.66t0.28-0.66t0.66-0.28H6.93L6.48,17.52Q5.24,16.36 4.7,14.93T4.16,12.04q0-2.29 1.17-4.17Q6.51,5.97 8.5,4.99Q8.84,4.81 9.19,4.97T9.66,5.51Q9.79,5.88 9.66,6.22Q9.53,6.56 9.19,6.75Q7.74,7.54 6.89,8.94T6.04,12.04Zm11.93-0.08q0-1.11-0.42-2.17q-0.42-1.06-1.32-1.96L15.9,7.5V9.04q0,0.39-0.28,0.66T14.96,9.98T14.3,9.7T14.03,9.04V5.11q0-0.39 0.28-0.66q0.28-0.28 0.66-0.28h3.92q0.39,0 0.66,0.28q0.28,0.27 0.28,0.66T19.55,5.77q-0.27,0.28-0.66,0.28H17.08l0.45,0.42q1.2,1.2 1.76,2.61t0.56,2.88q0,2.29-1.18,4.16T15.51,19q-0.34,0.18-0.69,0.02t-0.48-0.53q-0.13-0.36 0.01-0.71t0.47-0.53q1.45-0.79 2.3-2.19t0.85-3.09Z";

    private org.telegram.ui.ActionBar.ActionBarMenuSubItem cloudSyncOption;
    private org.telegram.ui.ActionBar.ActionBarMenuSubItem cloudRestoreOption;
    private org.telegram.ui.ActionBar.ActionBarMenuSubItem cloudAutoSyncOption;
    private View cloudGapOption;
    private LinearLayout cloudSelectLayout;
    private LinearLayout cloudSelectGroup;
    private LinearLayout cloudContentsGroup;
    private LinearLayout cloudContentsLoading;
    private TextView cloudContentsTitle;
    private org.telegram.ui.ActionBar.ActionBarMenuSubItem[] cloudContentsRows;
    private ActionBarMenuItem cloudPopupItem;
    private android.animation.ValueAnimator cloudSelectAnimator;
    private java.lang.reflect.Method cloudPopupUpdateMethod;
    private boolean cloudPopupUpdateFailed;
    private int cloudSelectWidth;
    private int cloudContentsWidth;
    private int cloudSelectGeneration;
    private int cloudPanelMode;
    private int cloudContentsPolls;
    private boolean cloudPopupShowing;
    private boolean cloudNewDevicePolling;

    private Drawable vectorDrawable(Context context, String pathData) {
        return vectorDrawable(context, pathData, false);
    }

    private Drawable vectorDrawable(Context context, String pathData,
            boolean stroke) {
        try {
            int size = dp(context, 24);
            Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            bitmap.setDensity(context.getResources().getDisplayMetrics().densityDpi);
            Canvas canvas = new Canvas(bitmap);
            canvas.scale(size / 24f, size / 24f);
            Paint paint = new Paint();
            paint.setAntiAlias(true);
            paint.setARGB(255, 255, 255, 255);
            paint.setStyle(stroke ? Paint.Style.STROKE : Paint.Style.FILL);
            if (stroke) {
                paint.setStrokeWidth(1.67f);
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setStrokeJoin(Paint.Join.ROUND);
            }
            canvas.drawPath(androidx.core.graphics.PathParser
                .createPathFromPathData(pathData), paint);
            return new BitmapDrawable(context.getResources(), bitmap);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNative", "cloud vector icon failed", t);
            return null;
        }
    }

    private String cloudRelative(long ts) {
        if (ts <= 0) {
            return QuantaStrings.get("cloud_never", "Never");
        }
        long ms = ts < 100000000000L ? ts * 1000 : ts;
        try {
            Class<?> locale = Class.forName("org.telegram.messenger.LocaleController");
            Object text = locale.getMethod("formatRelativeDate", long.class)
                .invoke(null, Math.max(0, (System.currentTimeMillis() - ms) / 1000));
            if (text != null && String.valueOf(text).length() > 0) {
                return String.valueOf(text);
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNative", "cloud relative date failed", t);
        }
        return String.valueOf(android.text.format.DateUtils
            .getRelativeTimeSpanString(ms));
    }

    private void updateCloudPopup() {
        if (cloudSyncOption == null) {
            return;
        }
        JSONObject data = cloudData();
        boolean busyUpload = data.optBoolean("busyUpload");
        boolean busyRestore = data.optBoolean("busyRestore");
        boolean busyInspect = data.optBoolean("busyInspect");
        cloudSyncOption.setSubtext(busyUpload
            ? QuantaStrings.get("cloud_uploading", "Backing up\u2026")
            : QuantaStrings.get("cloud_last_sync", "Last sync: {time}")
                .replace("{time}", cloudRelative(data.optLong("localSyncAt", -1))));
        long cloudAt = data.optLong("cloudAt", -1);
        cloudRestoreOption.setSubtext(busyInspect
            ? QuantaStrings.get("cloud_contents_checking",
                "Checking cloud backup\u2026")
            : busyRestore
            ? QuantaStrings.get("cloud_restoring", "Restoring\u2026")
            : QuantaStrings.get("cloud_cloud_time", "Cloud: {time}")
                .replace("{time}", cloudRelative(cloudAt)));
        boolean hasCloud = cloudAt > 0;
        cloudRestoreOption.setEnabled(hasCloud && !busyRestore
            && !busyInspect);
        cloudRestoreOption.setAlpha(hasCloud ? 1f : 0.5f);
        cloudSyncOption.setEnabled(!busyUpload && !busyInspect);
        setCloudAutoSyncRadio(readStore().optBoolean("cloud_auto_sync", false));
        com.quanta.core.QuantaLog.i("QuantaNative",
            "[cloud] popup updated localSyncAt=" + data.optLong("localSyncAt", -1)
            + " cloudAt=" + cloudAt + " busyUpload=" + busyUpload
            + " busyRestore=" + busyRestore
            + " busyInspect=" + busyInspect);
    }

    private void pollCloudPopup() {
        if (!cloudPopupShowing) {
            return;
        }
        updateCloudPopup();
        JSONObject data = cloudData();
        if (data.optBoolean("scanPending") || data.optBoolean("busyUpload")
                || data.optBoolean("busyRestore")) {
            QuantaClient.postDelayed(new Runnable() {
                @Override public void run() {
                    pollCloudPopup();
                }
            }, 2000);
        }
    }

    private void setCloudAutoSyncRadio(boolean value) {
        if (cloudAutoSyncOption != null) {
            cloudAutoSyncOption.setChecked(value);
        }
    }

    private void squareCloudSelector(
            org.telegram.ui.ActionBar.ActionBarMenuSubItem item) {
        try {
            item.getClass().getMethod("setSelectorOverride",
                int.class, int.class, int.class).invoke(item, 0, 0, 0);
        } catch (NoSuchMethodException missing) {
            item.setBackground(Theme.getSelectorDrawable(false));
            item.setStateListAnimator(null);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNative",
                "[cloud] popup square selector failed", t);
        }
    }

    private boolean cloudInclude(String key) {
        return readStore().optBoolean(key, true);
    }

    private void setCloudMainVisibility(boolean visible) {
        int mainVisibility = visible ? View.VISIBLE : View.GONE;
        cloudSyncOption.setVisibility(mainVisibility);
        cloudRestoreOption.setVisibility(mainVisibility);
        if (cloudGapOption != null) {
            cloudGapOption.setVisibility(mainVisibility);
        }
        cloudAutoSyncOption.setVisibility(mainVisibility);
    }

    private void updateCloudPopupPosition() {
        if (cloudPopupItem == null || cloudPopupUpdateFailed) {
            return;
        }
        try {
            if (cloudPopupUpdateMethod == null) {
                cloudPopupUpdateMethod = cloudPopupItem.getClass()
                    .getMethod("forceUpdatePopupPosition");
            }
            cloudPopupUpdateMethod.invoke(cloudPopupItem);
        } catch (Throwable t) {
            cloudPopupUpdateFailed = true;
            com.quanta.core.QuantaLog.w("QuantaNative",
                "[cloud] selective popup position update unavailable", t);
        }
    }

    private int cloudPanelWidth() {
        return cloudPanelMode == 2 ? cloudContentsWidth : cloudSelectWidth;
    }

    private void setCloudPanelOpen(final int mode, String reason) {
        if (mode != 0) {
            ensureCloudPanels();
        }
        if (cloudSelectLayout == null) {
            return;
        }
        boolean instant = reason.startsWith("popup-");
        if (cloudPanelMode == mode && !instant) {
            return;
        }
        cloudPanelMode = mode;
        final boolean open = mode != 0;
        if (cloudSelectGroup != null) {
            cloudSelectGroup.setVisibility(mode == 1
                ? View.VISIBLE : View.GONE);
        }
        if (cloudContentsGroup != null) {
            cloudContentsGroup.setVisibility(mode == 2
                ? View.VISIBLE : View.GONE);
        }
        final int generation = ++cloudSelectGeneration;
        if (cloudSelectAnimator != null) {
            cloudSelectAnimator.cancel();
            cloudSelectAnimator = null;
        }
        Context context = cloudSelectLayout.getContext();
        ViewGroup.LayoutParams params = cloudSelectLayout.getLayoutParams();
        if (instant) {
            setCloudMainVisibility(!open);
            cloudSelectLayout.setVisibility(open ? View.VISIBLE : View.GONE);
            cloudSelectLayout.setAlpha(1f);
            cloudSelectLayout.setTranslationY(0f);
            if (params != null) {
                params.width = cloudPanelWidth();
                params.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                cloudSelectLayout.setLayoutParams(params);
            }
        } else {
            int mainWidth = Math.max(cloudSyncOption.getWidth(),
                Math.max(cloudRestoreOption.getWidth(),
                    cloudAutoSyncOption.getWidth()));
            if (mainWidth <= 0) {
                mainWidth = cloudPanelWidth();
            }
            int mainHeight = cloudSyncOption.getHeight()
                + cloudRestoreOption.getHeight()
                + (cloudGapOption != null ? cloudGapOption.getHeight() : 0)
                + cloudAutoSyncOption.getHeight();
            if (mainHeight <= 0) {
                mainHeight = dp(context, 150);
            }
            final int startWidth = params != null && params.width > 0
                && cloudSelectLayout.getVisibility() == View.VISIBLE
                ? params.width : mainWidth;
            final int startHeight = params != null && params.height > 0
                && cloudSelectLayout.getVisibility() == View.VISIBLE
                ? params.height : mainHeight;
            final int endWidth = open ? cloudPanelWidth() : mainWidth;
            final int endHeight = mode == 1 ? dp(context, 252)
                : mode == 2 ? dp(context, 112) : mainHeight;
            final float startAlpha = cloudSelectLayout.getVisibility()
                == View.VISIBLE ? cloudSelectLayout.getAlpha() : 0f;
            final float endAlpha = open ? 1f : 0f;
            setCloudMainVisibility(false);
            cloudSelectLayout.setVisibility(View.VISIBLE);
            cloudSelectLayout.setAlpha(startAlpha);
            if (params != null) {
                params.width = startWidth;
                params.height = startHeight;
                cloudSelectLayout.setLayoutParams(params);
            }
            updateCloudPopupPosition();
            android.animation.ValueAnimator animator =
                QuantaClient.valueAnimatorInt(0, 1000);
            cloudSelectAnimator = animator;
            animator.setDuration(open ? 240 : 140);
            animator.setInterpolator(
                org.telegram.ui.Components.CubicBezierInterpolator.EASE_OUT_QUINT);
            animator.addUpdateListener(
                new android.animation.ValueAnimator.AnimatorUpdateListener() {
                    @Override public void onAnimationUpdate(
                            android.animation.ValueAnimator animation) {
                        float fraction = animation.getAnimatedFraction();
                        ViewGroup.LayoutParams lp =
                            cloudSelectLayout.getLayoutParams();
                        if (lp != null) {
                            lp.width = Math.round(startWidth
                                + (endWidth - startWidth) * fraction);
                            lp.height = Math.round(startHeight
                                + (endHeight - startHeight) * fraction);
                            cloudSelectLayout.setLayoutParams(lp);
                        }
                        cloudSelectLayout.setAlpha(startAlpha
                            + (endAlpha - startAlpha) * fraction);
                        cloudSelectLayout.requestLayout();
                        updateCloudPopupPosition();
                    }
                });
            animator.addListener(new android.animation.AnimatorListenerAdapter() {
                private boolean cancelled;

                @Override public void onAnimationCancel(
                        android.animation.Animator animation) {
                    cancelled = true;
                }

                @Override public void onAnimationEnd(
                        android.animation.Animator animation) {
                    if (cancelled || generation != cloudSelectGeneration) {
                        return;
                    }
                    cloudSelectAnimator = null;
                    ViewGroup.LayoutParams lp =
                        cloudSelectLayout.getLayoutParams();
                    if (lp != null) {
                        lp.width = cloudPanelWidth();
                        lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                        cloudSelectLayout.setLayoutParams(lp);
                    }
                    cloudSelectLayout.setAlpha(1f);
                    cloudSelectLayout.setTranslationY(0f);
                    if (!open) {
                        cloudSelectLayout.setVisibility(View.GONE);
                        setCloudMainVisibility(true);
                    }
                    cloudSelectLayout.requestLayout();
                    updateCloudPopupPosition();
                    com.quanta.core.QuantaLog.i("QuantaNative",
                        "[cloud] " + (mode == 2 ? "contents" : "selective")
                        + " popup animation done open=" + open
                        + " width=" + cloudPanelWidth());
                }
            });
            animator.start();
        }
        if (mode == 2) {
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[cloud] contents popup open reason=" + reason
                + " width=" + cloudContentsWidth
                + " animated=" + !instant);
        } else {
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[cloud] selective popup " + (open ? "open" : "close")
                + " reason=" + reason
                + " width=" + cloudSelectWidth
                + " animated=" + !instant
                + " quanta=" + cloudInclude("cloud_include_quanta")
                + " plugins=" + cloudInclude("cloud_include_plugins")
                + " presets=" + cloudInclude("cloud_include_presets")
                + " app=" + cloudInclude("cloud_include_app"));
        }
    }

    private void updateCloudContents(JSONObject data) {
        if (cloudContentsGroup == null) {
            return;
        }
        String state = data.optString("contentsState", "idle");
        boolean loading = "loading".equals(state);
        cloudContentsLoading.setVisibility(loading
            ? View.VISIBLE : View.GONE);
        boolean failed = "error".equals(state);
        cloudContentsTitle.setVisibility(loading
            ? View.GONE : View.VISIBLE);
        cloudContentsTitle.setText(failed
            ? QuantaStrings.get("cloud_contents_failed",
                "Could not check cloud backup")
            : QuantaStrings.get("cloud_contents_title",
                "Cloud backup \u00b7 {time}")
                .replace("{time}",
                    cloudRelative(data.optLong("cloudAt", -1))));
        JSONObject contents = data.optJSONObject("contents");
        String[] keys = {"quanta", "plugins", "presets", "app"};
        String[] detailKeys = {"cloud_contents_settings",
            "cloud_contents_plugins", "cloud_contents_presets",
            "cloud_contents_settings"};
        String[] fallbacks = {"{count} settings saved",
            "{count} plugins saved", "{count} presets saved",
            "{count} settings saved"};
        for (int i = 0; i < cloudContentsRows.length; i++) {
            int count = contents == null ? -1 : contents.optInt(keys[i], -1);
            boolean present = !failed && count >= 0;
            cloudContentsRows[i].setVisibility(loading
                ? View.GONE : View.VISIBLE);
            cloudContentsRows[i].setChecked(present);
            cloudContentsRows[i].setAlpha(present ? 1f : 0.48f);
            cloudContentsRows[i].setSubtext(present
                ? QuantaStrings.get(detailKeys[i], fallbacks[i])
                    .replace("{count}", String.valueOf(count))
                : QuantaStrings.get("cloud_contents_not_included",
                    "Not included"));
        }
        if (!loading) {
            cloudSelectLayout.requestLayout();
            updateCloudPopupPosition();
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[cloud] contents popup shown state=" + state
                + " quanta=" + (contents == null ? -1
                    : contents.optInt("quanta", -1))
                + " plugins=" + (contents == null ? -1
                    : contents.optInt("plugins", -1))
                + " presets=" + (contents == null ? -1
                    : contents.optInt("presets", -1))
                + " app=" + (contents == null ? -1
                    : contents.optInt("app", -1)));
        }
    }

    private void pollCloudContents() {
        if (cloudPanelMode != 2 || !cloudPopupShowing) {
            return;
        }
        permDataCache.clear();
        JSONObject data = cloudData();
        updateCloudContents(data);
        if ("loading".equals(data.optString("contentsState", "idle"))
                && ++cloudContentsPolls <= 45) {
            QuantaClient.postDelayed(new Runnable() {
                @Override public void run() {
                    pollCloudContents();
                }
            }, 700);
        } else if ("loading".equals(
                data.optString("contentsState", "idle"))) {
            com.quanta.core.QuantaLog.w("QuantaNative",
                "[cloud] contents popup poll timeout");
            JSONObject failed = new JSONObject();
            try {
                failed.put("contentsState", "error");
            } catch (Throwable ignored) {
            }
            updateCloudContents(failed);
        }
    }

    private org.telegram.ui.Cells.CheckBoxCell cloudSelectCell(
            Context context, final String key, String labelKey,
            String fallback, boolean divider) {
        final org.telegram.ui.Cells.CheckBoxCell cell =
            exportCheckCell(context, labelKey, fallback,
                cloudInclude(key), divider, key);
        cell.setBackground(Theme.getSelectorDrawable(false));
        cell.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View view) {
                boolean value = !cell.isChecked();
                String[] keys = {"cloud_include_quanta",
                    "cloud_include_plugins", "cloud_include_presets",
                    "cloud_include_app"};
                int selected = 0;
                for (String item : keys) {
                    if (cloudInclude(item)) {
                        selected++;
                    }
                }
                if (!value && selected <= 1) {
                    com.quanta.core.QuantaLog.i("QuantaNative",
                        "[cloud] selective toggle rejected key=" + key
                        + " reason=last-selected");
                    bulletin(QuantaStrings.get("cloud_select_one",
                        "Select at least one item"));
                    return;
                }
                QuantaConfig.load(getParentActivity());
                QuantaConfig.set(key, value);
                cell.setChecked(value, true);
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[cloud] selective toggled key=" + key
                    + " checked=" + value);
            }
        });
        return cell;
    }

    private void maybeCheckNewDeviceCloud(final int attempt) {
        try {
            JSONObject store = readStore();
            boolean pending = store.optBoolean("cloud_new_device_pending", false);
            if (!pending && store.optBoolean("cloud_new_device_checked", false)) {
                return;
            }
            if (destroyed || getParentActivity() == null) {
                cloudNewDevicePolling = false;
                QuantaConfig.set("cloud_new_device_pending", true);
                com.quanta.core.QuantaLog.w("QuantaNative",
                    "[cloud] new device sheet deferred"
                    + " reason=no-parent-activity retry=next-open"
                    + " attempt=" + attempt);
                return;
            }
            int userKeys = 0;
            java.util.Iterator<String> keys = store.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                if (!QuantaConfig.isInternalKey(key)) userKeys++;
            }
            if (userKeys > 3 && !pending) {
                QuantaConfig.load(getParentActivity());
                QuantaConfig.set("cloud_new_device_checked", true);
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[cloud] new device check skipped existing userKeys="
                    + userKeys);
                return;
            }
            if (cloudNewDevicePolling && attempt == 0) {
                return;
            }
            cloudNewDevicePolling = true;
            JSONObject data = cloudData();
            long cloudAt = data.optLong("cloudAt", -1);
            if (cloudAt > 0) {
                cloudNewDevicePolling = false;
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[cloud] new device backup found cloudAt=" + cloudAt
                    + " userKeys=" + userKeys + " pending=" + pending);
                boolean shown = showCloudSheet(QuantaStrings.get("cloud_new_device_title",
                        "Cloud backup found"),
                    QuantaStrings.get("cloud_new_device_desc",
                        "Welcome back. A cloud backup from {time} is available for this account.")
                        .replace("{time}", cloudRelative(cloudAt)),
                    null, QuantaStrings.get("cloud_new_device_restore",
                        "Restore backup"), false, new Runnable() {
                        @Override public void run() {
                            com.quanta.core.QuantaLog.i("QuantaNative",
                                "[cloud] new device restore tapped");
                            cloudAction("restore");
                            adapterUpdate();
                        }
                    }, "new device cloud", null, null, null, false, null,
                    true);
                if (shown) {
                    QuantaConfig.load(getParentActivity());
                    QuantaConfig.set("cloud_new_device_checked", true);
                    QuantaConfig.set("cloud_new_device_pending", null);
                } else {
                    QuantaConfig.set("cloud_new_device_pending", true);
                    com.quanta.core.QuantaLog.w("QuantaNative",
                        "[cloud] new device sheet not shown"
                        + " pending kept retry=next-open");
                }
                return;
            }
            boolean scanPending = !data.has("scanPending")
                || data.optBoolean("scanPending");
            if (!scanPending || attempt >= 15) {
                cloudNewDevicePolling = false;
                if (!scanPending) {
                    QuantaConfig.load(getParentActivity());
                    QuantaConfig.set("cloud_new_device_checked", true);
                    QuantaConfig.set("cloud_new_device_pending", null);
                }
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[cloud] new device " + (scanPending
                        ? "scan timeout retry=next-open" : "no backup")
                    + " attempt=" + attempt + " pending=" + pending);
                return;
            }
            QuantaClient.postDelayed(new Runnable() {
                @Override public void run() {
                    maybeCheckNewDeviceCloud(attempt + 1);
                }
            }, 2000);
        } catch (Throwable t) {
            cloudNewDevicePolling = false;
            if (destroyed || getParentActivity() == null) {
                QuantaConfig.set("cloud_new_device_pending", true);
                com.quanta.core.QuantaLog.w("QuantaNative",
                    "[cloud] new device check deferred"
                    + " reason=no-parent-activity retry=next-open");
            } else {
                com.quanta.core.QuantaLog.e("QuantaNative",
                    "[cloud] new device check failed", t);
            }
        }
    }

    private int measureCloudSelectWidth(Context context) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTextSize(dp(context, 16));
        try {
            paint.setTypeface(
                org.telegram.messenger.AndroidUtilities.regular());
        } catch (Throwable ignored) {
        }
        String[] labels = {
            QuantaStrings.get("cloud_select_quanta", "Quanta settings"),
            QuantaStrings.get("cloud_select_plugins", "Plugin settings"),
            QuantaStrings.get("plugin_presets", "Plugin Presets"),
            QuantaStrings.get("cloud_select_app", "App settings")};
        float textWidth = 0;
        for (String label : labels) {
            textWidth = Math.max(textWidth, paint.measureText(label));
        }
        int width = Math.max(dp(context, 196),
            (int) Math.ceil(textWidth) + dp(context, 102));
        int closeWidth = (int) Math.ceil(paint.measureText(
            QuantaStrings.get("cloud_select_close", "Close")))
            + dp(context, 32);
        width = Math.max(width, closeWidth);
        int maxWidth = context.getResources().getDisplayMetrics().widthPixels
            - dp(context, 40);
        return Math.min(width, maxWidth);
    }

    private int measureCloudContentsWidth(Context context) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTextSize(dp(context, 16));
        try {
            paint.setTypeface(
                org.telegram.messenger.AndroidUtilities.regular());
        } catch (Throwable ignored) {
        }
        String[] labels = {
            QuantaStrings.get("cloud_select_quanta", "Quanta settings"),
            QuantaStrings.get("cloud_select_plugins", "Plugin settings"),
            QuantaStrings.get("plugin_presets", "Plugin Presets"),
            QuantaStrings.get("cloud_select_app", "App settings"),
            QuantaStrings.get("cloud_contents_checking",
                "Checking cloud backup\u2026"),
            QuantaStrings.get("cloud_contents_failed",
                "Could not check cloud backup")};
        float textWidth = 0;
        for (String label : labels) {
            textWidth = Math.max(textWidth, paint.measureText(label));
        }
        paint.setTextSize(dp(context, 13));
        String[] details = {
            QuantaStrings.get("cloud_contents_settings",
                "{count} settings saved").replace("{count}", "0000"),
            QuantaStrings.get("cloud_contents_plugins",
                "{count} plugins saved").replace("{count}", "000"),
            QuantaStrings.get("cloud_contents_presets",
                "{count} presets saved").replace("{count}", "00"),
            QuantaStrings.get("cloud_contents_not_included", "Not included"),
            QuantaStrings.get("cloud_contents_title",
                "Cloud backup \u00b7 {time}").replace("{time}",
                cloudRelative(System.currentTimeMillis() - 86400000L))};
        for (String detail : details) {
            textWidth = Math.max(textWidth, paint.measureText(detail));
        }
        int width = Math.max(dp(context, 272),
            (int) Math.ceil(textWidth) + dp(context, 76));
        int maxWidth = context.getResources().getDisplayMetrics().widthPixels
            - dp(context, 40);
        return Math.min(width, maxWidth);
    }

    private Context cloudPanelContext;

    private void ensureCloudPanels() {
        if (cloudSelectLayout != null || cloudPanelContext == null
                || cloudPopupItem == null) {
            return;
        }
        Context context = cloudPanelContext;
        long startedNs = System.nanoTime();
        try {
            cloudSelectLayout = new LinearLayout(context);
            cloudSelectLayout.setOrientation(LinearLayout.VERTICAL);
            cloudSelectLayout.setVisibility(View.GONE);
            cloudSelectGroup = new LinearLayout(context);
            cloudSelectGroup.setOrientation(LinearLayout.VERTICAL);
            cloudSelectLayout.addView(cloudSelectGroup,
                new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            cloudSelectGroup.addView(cloudSelectCell(context,
                "cloud_include_quanta", "cloud_select_quanta",
                "Quanta settings", true),
                new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            cloudSelectGroup.addView(cloudSelectCell(context,
                "cloud_include_plugins", "cloud_select_plugins",
                "Plugin settings", true),
                new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            cloudSelectGroup.addView(cloudSelectCell(context,
                "cloud_include_presets", "plugin_presets",
                "Plugin Presets", true),
                new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            cloudSelectGroup.addView(cloudSelectCell(context,
                "cloud_include_app", "cloud_select_app",
                "App settings", true),
                new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            cloudContentsGroup = new LinearLayout(context);
            cloudContentsGroup.setOrientation(LinearLayout.VERTICAL);
            cloudContentsGroup.setVisibility(View.GONE);
            cloudSelectLayout.addView(cloudContentsGroup,
                new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            cloudContentsLoading = new LinearLayout(context);
            cloudContentsLoading.setOrientation(LinearLayout.HORIZONTAL);
            cloudContentsLoading.setGravity(Gravity.CENTER_VERTICAL);
            cloudContentsLoading.setPadding(dp(context, 16), dp(context, 14),
                dp(context, 16), dp(context, 14));
            RadialProgressView contentsSpinner =
                new RadialProgressView(context, null);
            contentsSpinner.setSize(dp(context, 18));
            contentsSpinner.setProgressColor(
                themeColor("key_chats_menuItemIcon"));
            cloudContentsLoading.addView(contentsSpinner,
                new LinearLayout.LayoutParams(dp(context, 24),
                    dp(context, 24)));
            TextView contentsChecking = new TextView(context);
            contentsChecking.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            contentsChecking.setTextColor(
                themeColor("key_windowBackgroundWhiteBlackText"));
            contentsChecking.setPadding(dp(context, 12), 0, 0, 0);
            contentsChecking.setText(QuantaStrings.get(
                "cloud_contents_checking", "Checking cloud backup\u2026"));
            cloudContentsLoading.addView(contentsChecking,
                new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            cloudContentsGroup.addView(cloudContentsLoading,
                new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            cloudContentsTitle = new TextView(context);
            cloudContentsTitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            cloudContentsTitle.setTextColor(
                themeColor("key_windowBackgroundWhiteGrayText"));
            cloudContentsTitle.setPadding(dp(context, 16), dp(context, 10),
                dp(context, 16), dp(context, 8));
            cloudContentsGroup.addView(cloudContentsTitle,
                new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            String[] contentsLabels = {
                QuantaStrings.get("cloud_select_quanta", "Quanta settings"),
                QuantaStrings.get("cloud_select_plugins", "Plugin settings"),
                QuantaStrings.get("plugin_presets", "Plugin Presets"),
                QuantaStrings.get("cloud_select_app", "App settings")};
            cloudContentsRows =
                new org.telegram.ui.ActionBar.ActionBarMenuSubItem[4];
            for (int i = 0; i < cloudContentsRows.length; i++) {
                org.telegram.ui.ActionBar.ActionBarMenuSubItem row =
                    new org.telegram.ui.ActionBar.ActionBarMenuSubItem(
                        context, 10 + i, false, false, getResourceProvider());
                row.setTextAndIcon(contentsLabels[i], 0, null);
                row.setClickable(false);
                row.setFocusable(false);
                cloudContentsRows[i] = row;
                cloudContentsGroup.addView(row,
                    new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            org.telegram.ui.ActionBar.ActionBarMenuSubItem closeOption =
                new org.telegram.ui.ActionBar.ActionBarMenuSubItem(
                    context, 4, false, false, getResourceProvider());
            closeOption.setTextAndIcon(
                QuantaStrings.get("cloud_select_close", "Close"), 0, null);
            squareCloudSelector(closeOption);
            closeOption.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View view) {
                    com.quanta.core.QuantaLog.i("QuantaNative",
                        "[cloud] " + (cloudPanelMode == 2
                            ? "contents" : "selective") + " close tapped");
                    setCloudPanelOpen(0, "close-row");
                    updateCloudPopup();
                }
            });
            cloudSelectLayout.addView(closeOption,
                new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            cloudSelectWidth = measureCloudSelectWidth(context);
            cloudContentsWidth = measureCloudContentsWidth(context);
            cloudPopupItem.addSubItem(cloudSelectLayout, cloudSelectWidth,
                ViewGroup.LayoutParams.WRAP_CONTENT);
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[cloud] popup panels built ms="
                    + (System.nanoTime() - startedNs) / 1000000);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNative",
                "[cloud] popup panels build failed", t);
        }
    }

    private void setupCloudPopup(Context context, ActionBarMenuItem cloudItem) {
        long popupStartNs = System.nanoTime();
        try {
            cloudPopupItem = cloudItem;
            cloudSyncOption = cloudItem.addSubItem(0, 0,
                vectorDrawable(context, cloudUploadPath),
                QuantaStrings.get("cloud_sync_to_cloud", "Sync to Cloud"), true, false);
            cloudRestoreOption = cloudItem.addSubItem(1, 0,
                vectorDrawable(context, cloudDownloadPath),
                QuantaStrings.get("cloud_restore", "Restore from cloud"), true, false);
            squareCloudSelector(cloudSyncOption);
            squareCloudSelector(cloudRestoreOption);
            cloudSyncOption.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View view) {
                    com.quanta.core.QuantaLog.i("QuantaNative", "[cloud] popup sync tapped");
                    cloudSyncOption.setSubtext(
                        QuantaStrings.get("cloud_uploading", "Backing up\u2026"));
                    cloudAction("upload");
                    QuantaClient.postDelayed(new Runnable() {
                        @Override public void run() {
                            pollCloudPopup();
                        }
                    }, 600);
                }
            });
            cloudSyncOption.setOnLongClickListener(
                new View.OnLongClickListener() {
                    @Override public boolean onLongClick(View view) {
                        com.quanta.core.QuantaLog.i("QuantaNative",
                            "[cloud] popup sync long pressed");
                        view.performHapticFeedback(
                            android.view.HapticFeedbackConstants.LONG_PRESS);
                        setCloudPanelOpen(1, "sync-long-press");
                        return true;
                    }
                });
            cloudRestoreOption.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View view) {
                    com.quanta.core.QuantaLog.i("QuantaNative", "[cloud] popup restore tapped");
                    confirmCloud(QuantaStrings.getString(QuantaStrings.CLOUD_RESTORE,
                            "Restore from cloud"),
                        QuantaStrings.getString(QuantaStrings.CLOUD_RESTORE_CONFIRM,
                            "Replace this device's settings with the cloud backup?"),
                        QuantaStrings.getString(QuantaStrings.CLOUD_RESTORE_ACTION, "Restore"),
                        "restore");
                }
            });
            cloudRestoreOption.setOnLongClickListener(
                new View.OnLongClickListener() {
                    @Override public boolean onLongClick(View view) {
                        com.quanta.core.QuantaLog.i("QuantaNative",
                            "[cloud] popup restore long pressed");
                        view.performHapticFeedback(
                            android.view.HapticFeedbackConstants.LONG_PRESS);
                        cloudContentsPolls = 0;
                        JSONObject loading = new JSONObject();
                        try {
                            loading.put("contentsState", "loading");
                        } catch (Throwable ignored) {
                        }
                        updateCloudContents(loading);
                        setCloudPanelOpen(2, "restore-long-press");
                        cloudAction("inspect");
                        QuantaClient.postDelayed(new Runnable() {
                            @Override public void run() {
                                pollCloudContents();
                            }
                        }, 500);
                        return true;
                    }
                });
            cloudGapOption = cloudItem.addColoredGap();
            cloudAutoSyncOption =
                new org.telegram.ui.ActionBar.ActionBarMenuSubItem(
                    context, 3, false, false, getResourceProvider());
            cloudAutoSyncOption.setTextAndIcon(
                QuantaStrings.get("cloud_auto_sync_short", "Auto Sync"), 0,
                vectorDrawable(context, cloudSyncPath));
            squareCloudSelector(cloudAutoSyncOption);
            setCloudAutoSyncRadio(readStore().optBoolean("cloud_auto_sync", false));
            cloudAutoSyncOption.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View view) {
                    boolean value = !readStore().optBoolean("cloud_auto_sync", false);
                    com.quanta.core.QuantaLog.i("QuantaNative",
                        "[cloud] popup auto sync tapped value=" + value);
                    applyToggle("cloud_auto_sync", value);
                    setCloudAutoSyncRadio(value);
                    com.quanta.core.QuantaLog.i("QuantaNative",
                        "[cloud] popup auto sync result value=" + value);
                }
            });
            cloudItem.addSubItem(cloudAutoSyncOption,
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
            cloudPanelContext = context;
            cloudItem.setSubMenuDelegate(
                new ActionBarMenuItem.ActionBarSubMenuItemDelegate() {
                    @Override public void onShowSubMenu() {
                        cloudPopupShowing = true;
                        ensureCloudPanels();
                        setCloudPanelOpen(0, "popup-show");
                        com.quanta.core.QuantaLog.i("QuantaNative", "[cloud] popup shown");
                        permDataCache.clear();
                        pollCloudPopup();
                    }
                    @Override public void onHideSubMenu() {
                        cloudPopupShowing = false;
                        setCloudPanelOpen(0, "popup-hide");
                        com.quanta.core.QuantaLog.i("QuantaNative", "[cloud] popup hidden");
                    }
                });
            runAfterOpen(new Runnable() {
                @Override public void run() {
                    ensureCloudPanels();
                    updateCloudPopup();
                }
            });
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[cloud] popup setup done popup_ms="
                    + (System.nanoTime() - popupStartNs) / 1000000);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNative", "cloud popup setup failed", t);
        }
    }

    private void syncCloudVisibility() {
        if (actionBar == null || actionBar.menu == null) {
            return;
        }
        for (int id : new int[]{1001, 1003}) {
            ActionBarMenuItem item = actionBar.menu.getItem(id);
            if (item != null) {
                item.setVisibility(searchExpanded ? View.GONE : View.VISIBLE);
                item.setEnabled(!searchExpanded);
                item.setClickable(!searchExpanded);
            }
        }
    }

    protected String searchQueryText() {
        return searchQuery;
    }

    protected boolean fillSearchIfExpanded(ArrayList<UItem> items) {
        if (!searchExpanded) {
            return false;
        }
        fillSearchItems(items);
        return true;
    }

    protected boolean clickSearchIfExpanded(UItem item) {
        if (!searchExpanded || item.id < 9001
                || item.id - 9001 >= searchDisplayed.size()) {
            return false;
        }
        openSearchEntry(searchDisplayed.get(item.id - 9001));
        return true;
    }

    @Override
    public boolean onBackPressed(boolean invoked) {
        if (QuantaPresets.handleGlassBack(invoked, "[settings]")) {
            return false;
        }
        if (searchExpanded) {
            if (invoked) {
                if (actionBar != null) {
                    actionBar.closeSearchField();
                }
            }
            return false;
        }
        return super.onBackPressed(invoked);
    }

    private int searchCategoryIcon(Class<?> pageClass) {
        if (pageClass == GeneralPage.class) {
            return drawableId("msg_media");
        }
        if (pageClass == AppearancePage.class) {
            return drawableId("msg_theme");
        }
        if (pageClass == PluginEnginePage.class) {
            return drawableId("msg_plugins");
        }
        if (pageClass == ChatsPage.class) {
            return drawableId("msg_discussion");
        }
        if (pageClass == OthersPage.class) {
            return drawableId("msg_fave");
        }
        if (pageClass == PermissionsPage.class || pageClass == PermSettingsPage.class) {
            return drawableId("msg_permissions");
        }
        if (pageClass == LanguagePage.class) {
            return drawableId("msg_translate");
        }
        if (pageClass == PinnedEmojisPage.class) {
            return drawableId("msg_emoji_recent");
        }
        if (pageClass == ContextMenuPage.class) {
            return drawableId("msg_list");
        }
        if (pageClass == DebugPage.class || pageClass == HooksPage.class) {
            return drawableId("msg_info");
        }
        return 0;
    }

    private void prepareSearchEntries() {
        String cacheKey = "true|"
            + QuantaStrings.getString(QuantaStrings.GENERAL, "General") + "|"
            + QuantaStrings.getString(QuantaStrings.CHATS, "Chats");
        if (cacheKey.equals(searchCacheKey) && !searchEntries.isEmpty()) {
            return;
        }
        searchCacheKey = cacheKey;
        searchEntries.clear();
        searchEntryByGuid.clear();
        ArrayList<QuantaNativeSettings> pageList = new ArrayList<QuantaNativeSettings>();
        GeneralPage general = new GeneralPage();
        general.navExpanded = true;
        AppearancePage appearance = new AppearancePage();
        appearance.sepExpanded = true;
        pageList.add(general);
        pageList.add(appearance);
        pageList.add(new PluginEnginePage());
        pageList.add(new ChatsPage());
        pageList.add(new OthersPage());
        pageList.add(new PermissionsPage());
        pageList.add(new PermSettingsPage());
        pageList.add(new LanguagePage());
        pageList.add(new PinnedEmojisPage());
        pageList.add(new ContextMenuPage());
        QuantaNativeSettings[] pages = pageList.toArray(new QuantaNativeSettings[0]);
        java.util.HashSet<Integer> seen = new java.util.HashSet<Integer>();
        boolean ayuClient = false;
        try {
            String pkg = getParentActivity().getPackageName();
            ayuClient = "com.radolyn.ayugram".equals(pkg)
                || "org.telegram.messenger".equals(pkg)
                || "org.telegram.messenger.web".equals(pkg);
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaNativeSettings", "prepareSearchEntries: caught Throwable", ignored);
        }
        String hiddenDeepLinkTitle = ayuClient
            ? QuantaStrings.getString(QuantaStrings.CONFIRM_DEEPLINKS, "Confirm Telegram Deep Links")
            : QuantaStrings.getString(QuantaStrings.CONFIRM_AYUGRAM_DEEPLINKS, "Confirm AyuGram Deep Links");
        for (QuantaNativeSettings page : pages) {
            try {
                ArrayList<UItem> pageItems = new ArrayList<UItem>();
                page.collectingSearch = true;
                page.fillItems(pageItems, null);
                page.collectingSearch = false;
                String pageTitle = page.getTitle();
                int icon = searchCategoryIcon(page.getClass());
                for (UItem item : pageItems) {
                    if (item.id == 0 || item.text == null
                            || item.text.length() == 0
                            || isSearchDivider(item)
                            || hiddenDeepLinkTitle.equals(item.text.toString())) {
                        continue;
                    }
                    int guid = java.util.Objects.hash(
                        page.getClass().getName(), item.id);
                    if (!seen.add(guid)) {
                        continue;
                    }
                    String title = item.text.toString();
                    Object[] entry = new Object[]{page.getClass(), item.id,
                        title, pageTitle, icon, guid,
                        " " + title.toLowerCase(Locale.ROOT)};
                    searchEntries.add(entry);
                    searchEntryByGuid.put(guid, entry);
                }
            } catch (Throwable t) {
                page.collectingSearch = false;
                com.quanta.core.QuantaLog.e("QuantaNative",
                    "search collect failed " + page.getClass().getSimpleName(), t);
            }
        }
        // Collapsed Chats children are never created as UItems, so collect
        // them from the static rows metadata instead of expanding any UI.
        int toggleId = 100;
        int added = 0;
        for (String[] row : ChatsPage.rows) {
            String type = row[0];
            if (!type.equals("t") && !type.equals("p") && !type.equals("c")) {
                continue;
            }
            int id = toggleId++;
            if (!type.equals("c")) {
                continue;
            }
            int guid = java.util.Objects.hash(ChatsPage.class.getName(), id);
            if (!seen.add(guid)) {
                continue;
            }
            String title = QuantaStrings.get(row[2], row[3]).toString();
            Object[] entry = new Object[]{ChatsPage.class, id, title,
                QuantaStrings.getString(QuantaStrings.CHATS, "Chats"),
                searchCategoryIcon(ChatsPage.class), guid,
                " " + title.toLowerCase(Locale.ROOT)};
            searchEntries.add(entry);
            searchEntryByGuid.put(guid, entry);
            added++;
        }
        com.quanta.core.QuantaLog.i("QuantaNative",
            "[search] collapsed chats children indexed=" + added
                + " ayu=" + ayuClient);
    }

    private static boolean isSearchDivider(UItem item) {
        try {
            if (searchViewTypeField == null) {
                Class<?> cls = item.getClass();
                while (cls != null) {
                    try {
                        searchViewTypeField = cls.getDeclaredField("viewType");
                        searchViewTypeField.setAccessible(true);
                        break;
                    } catch (NoSuchFieldException e) {
                        cls = cls.getSuperclass();
                    }
                }
                if (searchViewTypeField == null) {
                    return false;
                }
            }
            int type = searchViewTypeField.getInt(item);
            return type == 7 || type == 8 || type == -4;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNativeSettings", "isSearchDivider: caught Throwable", t);
            return false;
        }
    }

    private void loadSearchRecent() {
        searchRecent.clear();
        try {
            Context ctx = getParentActivity();
            if (ctx == null) ctx = QuantaClient.context();
            if (ctx == null) return;
            String saved = ctx
                .getSharedPreferences("quanta_search", Context.MODE_PRIVATE)
                .getString("recent", "");
            if (saved != null && !saved.isEmpty()) {
                for (String part : saved.split(",")) {
                    searchRecent.add(Integer.parseInt(part));
                }
            }
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaNativeSettings", "loadSearchRecent: caught Throwable", ignored);
        }
    }

    private void addSearchRecent(int guid) {
        searchRecent.remove(Integer.valueOf(guid));
        searchRecent.add(0, guid);
        while (searchRecent.size() > 20) {
            searchRecent.remove(searchRecent.size() - 1);
        }
        try {
            StringBuilder saved = new StringBuilder();
            for (int i = 0; i < searchRecent.size(); i++) {
                if (i > 0) {
                    saved.append(",");
                }
                saved.append(searchRecent.get(i));
            }
            Context ctx = getParentActivity();
            if (ctx == null) ctx = QuantaClient.context();
            if (ctx == null) return;
            ctx.getSharedPreferences("quanta_search", Context.MODE_PRIVATE)
                .edit().putString("recent", saved.toString()).apply();
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaNativeSettings", "addSearchRecent: caught Throwable", ignored);
        }
    }

    private String translitString(String text) {
        try {
            if (translitMethod == null) {
                Class<?> localeClass = Class.forName(
                    "org.telegram.messenger.LocaleController");
                translitLocale = localeClass.getMethod("getInstance").invoke(null);
                translitMethod = localeClass.getMethod("getTranslitString", String.class);
            }
            Object result = translitMethod.invoke(translitLocale, text);
            return result == null ? text : String.valueOf(result);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNativeSettings", "translitString: caught Throwable", t);
            return text;
        }
    }

    private static int editDistance(String a, String b) {
        if (a.length() < b.length()) {
            String swapped = a;
            a = b;
            b = swapped;
        }
        int m = a.length();
        int n = b.length();
        int[] rowMinusTwo = new int[n + 1];
        int[] rowMinusOne = new int[n + 1];
        int[] rowCurrent = new int[n + 1];
        for (int j = 0; j <= n; j++) {
            rowMinusOne[j] = j;
        }
        for (int i = 1; i <= m; i++) {
            rowCurrent[0] = i;
            for (int j = 1; j <= n; j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                int v = Math.min(Math.min(rowMinusOne[j] + 1, rowCurrent[j - 1] + 1),
                    rowMinusOne[j - 1] + cost);
                if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2)
                        && a.charAt(i - 2) == b.charAt(j - 1)) {
                    v = Math.min(v, rowMinusTwo[j - 2] + 1);
                }
                rowCurrent[j] = v;
            }
            int[] tmp = rowMinusTwo;
            rowMinusTwo = rowMinusOne;
            rowMinusOne = rowCurrent;
            rowCurrent = tmp;
        }
        return rowMinusOne[n];
    }

    private static boolean fuzzyWordSpan(String lower, String word, int[] span) {
        if (word.length() < 4) {
            return false;
        }
        int bestDist = Integer.MAX_VALUE;
        int bestStart = -1;
        int bestLen = 0;
        int i = 0;
        while (i < lower.length()) {
            while (i < lower.length() && lower.charAt(i) == ' ') {
                i++;
            }
            int start = i;
            while (i < lower.length() && lower.charAt(i) != ' ') {
                i++;
            }
            if (start >= lower.length()) {
                break;
            }
            String w = lower.substring(start, i);
            int maxDist = Math.min(w.length(), word.length()) <= 4 ? 1 : 2;
            int dist = editDistance(word, w);
            if (dist <= maxDist && dist < bestDist) {
                bestDist = dist;
                bestStart = start;
                bestLen = w.length();
            }
            int partStart = 0;
            for (int p = 0; p <= w.length(); p++) {
                if (p == w.length() || !Character.isLetterOrDigit(w.charAt(p))) {
                    if (p > partStart) {
                        String part = w.substring(partStart, p);
                        int partMax = Math.min(part.length(), word.length()) <= 4 ? 1 : 2;
                        int partDist = editDistance(word, part);
                        if (partDist <= partMax && partDist < bestDist) {
                            bestDist = partDist;
                            bestStart = start + partStart;
                            bestLen = part.length();
                        }
                    }
                    partStart = p + 1;
                }
            }
        }
        if (bestStart < 0) {
            return false;
        }
        span[0] = bestStart - 1;
        span[1] = bestLen;
        return true;
    }

    protected CharSequence highlightedTitle(String title, String lower, String[] args, boolean fuzzy) {
        android.text.SpannableStringBuilder builder = null;
        for (int i = 0; i < args.length; i++) {
            if (args[i].length() == 0) {
                continue;
            }
            String searchString = args[i];
            int index = lower.indexOf(" " + searchString);
            int len = searchString.length();
            if (index < 0) {
                String translit = translitString(searchString);
                if (!translit.equals(searchString)) {
                    searchString = translit;
                    index = lower.indexOf(" " + searchString);
                    len = searchString.length();
                }
            }
            if (index < 0 && fuzzy) {
                int[] span = new int[2];
                if (fuzzyWordSpan(lower, searchString, span)) {
                    index = span[0];
                    len = span[1];
                }
            }
            if (index < 0) {
                return null;
            }
            if (builder == null) {
                builder = new android.text.SpannableStringBuilder(title);
            }
            builder.setSpan(new ForegroundColorSpan(
                themeColor("key_windowBackgroundWhiteBlueText4")),
                index, index + len,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return builder;
    }

    private UItem searchResultItem(int id, CharSequence title, String pageTitle,
            int icon, boolean divider, boolean recent) {
        try {
            Class<?> cellClass = Class.forName(
                "org.telegram.ui.Cells.SettingsSearchCell");
            Object cell = cellClass.getConstructor(Context.class)
                .newInstance(getParentActivity());
            if (recent) {
                cellClass.getMethod("setTextAndValue", CharSequence.class,
                    String[].class, boolean.class, boolean.class)
                    .invoke(cell, title, new String[]{pageTitle}, false, divider);
            } else {
                cellClass.getMethod("setTextAndValueAndIcon", CharSequence.class,
                    String[].class, int.class, boolean.class)
                    .invoke(cell, title, new String[]{pageTitle}, icon, divider);
            }
            return UItem.asCustom(id, (View) cell);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNative", "search cell failed", t);
            return UItem.asButton(id, icon, title, pageTitle);
        }
    }

    private void fillSearchItems(ArrayList<UItem> items) {
        searchDisplayed.clear();
        String query = searchQuery.trim();
        if (query.isEmpty()) {
            ArrayList<Object[]> recent = new ArrayList<Object[]>();
            for (Integer guid : searchRecent) {
                Object[] entry = searchEntryByGuid.get(guid);
                if (entry != null) {
                    recent.add(entry);
                }
            }
            if (recent.isEmpty()) {
                items.add(UItem.asShadow(QuantaStrings.getString(QuantaStrings.SEARCH_SETTINGS_HINT,
                    "Type to search Quanta! settings")));
                return;
            }
            items.add(UItem.asHeader(QuantaStrings.getString(QuantaStrings.RECENT_SEARCHES,
                "Recent searches")));
            for (int i = 0; i < recent.size(); i++) {
                Object[] entry = recent.get(i);
                searchDisplayed.add(entry);
                items.add(searchResultItem(9001 + i, (String) entry[2],
                    (String) entry[3], 0, i < recent.size() - 1, true));
            }
            return;
        }
        String[] queryWords = query.toLowerCase(Locale.ROOT).split(" ");
        ArrayList<CharSequence> titles = new ArrayList<CharSequence>();
        for (Object[] entry : searchEntries) {
            CharSequence highlighted = highlightedTitle((String) entry[2],
                (String) entry[6], queryWords, false);
            if (highlighted != null) {
                searchDisplayed.add(entry);
                titles.add(highlighted);
            }
        }
        java.util.HashSet<Integer> displayedGuids = new java.util.HashSet<Integer>();
        for (Object[] shown : searchDisplayed) {
            displayedGuids.add((Integer) shown[5]);
        }
        for (Object[] entry : searchEntries) {
            if (displayedGuids.contains(entry[5])) {
                continue;
            }
            CharSequence highlighted = highlightedTitle((String) entry[2],
                (String) entry[6], queryWords, true);
            if (highlighted != null) {
                searchDisplayed.add(entry);
                titles.add(highlighted);
            }
        }
        if (searchDisplayed.isEmpty()) {
            items.add(UItem.asShadow(QuantaStrings.getString(QuantaStrings.SEARCH_NO_RESULTS,
                "No results found")));
            return;
        }
        int previousIcon = -1;
        for (int i = 0; i < searchDisplayed.size(); i++) {
            Object[] entry = searchDisplayed.get(i);
            int icon = (Integer) entry[4];
            int shownIcon = icon == previousIcon ? 0 : icon;
            previousIcon = icon;
            items.add(searchResultItem(9001 + i, titles.get(i),
                (String) entry[3], shownIcon,
                i < searchDisplayed.size() - 1, false));
        }
    }

    private void openSearchEntry(Object[] entry) {
        addSearchRecent((Integer) entry[5]);
        try {
            final QuantaNativeSettings target =
                (QuantaNativeSettings) ((Class<?>) entry[0])
                    .getDeclaredConstructor().newInstance();
            final int itemId = (Integer) entry[1];
            if (target instanceof ChatsPage) {
                int toggleId = 100;
                for (String[] row : ChatsPage.rows) {
                    String type = row[0];
                    if (!type.equals("t") && !type.equals("p")
                            && !type.equals("c")) {
                        continue;
                    }
                    int id = toggleId++;
                    if (id == itemId && type.equals("c")) {
                        int group = Integer.parseInt(row[4]);
                        ((ChatsPage) target).expanded[group] = true;
                        com.quanta.core.QuantaLog.i("QuantaNative",
                            "[search] arrival expand chats group=" + group
                                + " item=" + itemId);
                    }
                }
            } else if (target instanceof GeneralPage) {
                ((GeneralPage) target).navExpanded = true;
            } else if (target instanceof AppearancePage) {
                ((AppearancePage) target).sepExpanded = true;
            }
            presentFragment(target);
            target.highlightRunnable = new Runnable() {
                    @Override public void run() {
                        if (target.destroyed
                                || target.getParentActivity() == null) {
                            com.quanta.core.QuantaLog.i("QuantaNative",
                                "search scroll skipped destroyed");
                            return;
                        }
                        try {
                            if (target instanceof OthersPage && itemId == 410) {
                                com.quanta.core.QuantaLog.i("QuantaNative",
                                    "[cloud] search delete cloud opened");
                                target.showDeleteCloudSheet();
                            } else if (target instanceof OthersPage
                                    && itemId == 411) {
                                com.quanta.core.QuantaLog.i("QuantaNative",
                                    "[cloud] search export plugins opened");
                                target.showExportPluginsSheet();
                            } else {
                                target.getClass().getMethod("scrollToItem", int.class)
                                    .invoke(target, itemId);
                            }
                        } catch (Throwable t) {
                            com.quanta.core.QuantaLog.e("QuantaNative",
                                "search scroll failed", t);
                        }
                    }
                };
            QuantaClient.postDelayed(target.highlightRunnable, 600);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNative", "search open failed", t);
        }
    }

    @Override
    public void onPause() {
        pagePaused = true;
        com.quanta.core.QuantaClient.marqueeSettings(this, 0);
        super.onPause();
    }

    public void onFragmentDestroy() {
        destroyed = true;
        long closeStartNs = System.nanoTime();
        com.quanta.core.QuantaClient.marqueeSettings(this, 0);
        int cancelled = pendingUi.size() + afterOpenQueue.size();
        android.os.Handler mainHandler =
            new android.os.Handler(android.os.Looper.getMainLooper());
        for (Runnable pending : pendingUi) {
            QuantaClient.removeCallbacks(mainHandler, pending);
        }
        pendingUi.clear();
        afterOpenQueue.clear();
        if (afterOpenFallback != null) {
            QuantaClient.removeCallbacks(mainHandler, afterOpenFallback);
            afterOpenFallback = null;
        }
        if (searchExpandRunnable != null) {
            QuantaClient.removeCallbacks(mainHandler, searchExpandRunnable);
            searchExpandRunnable = null;
        }
        if (highlightRunnable != null) {
            QuantaClient.removeCallbacks(mainHandler, highlightRunnable);
            highlightRunnable = null;
        }
        cloudPopupShowing = false;
        cloudNewDevicePolling = false;
        QuantaSettingsHeader.stopSkeleton();
        if (regexRunnable != null) {
            QuantaClient.removeCallbacks(regexHandler, regexRunnable);
            Runnable apply = regexRunnable;
            regexRunnable = null;
            apply.run();
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[perf] regex apply flushed on destroy");
        }
        com.quanta.core.QuantaLog.i("QuantaNative",
            "[perf] close page=" + getClass().getSimpleName()
                + " cancelled_ui=" + cancelled
                + " since_tap_ms=" + (tapNs == 0 ? -1
                    : (closeStartNs - tapNs) / 1000000));
        com.quanta.core.QuantaLog.i("QuantaNativeSettings",
            "[memory] fragment destroy previews kept=" + previewCache.size()
                + " page=" + getClass().getSimpleName());
        if (searchHandler != null && searchRunnable != null) {
            QuantaClient.removeCallbacks(searchHandler, searchRunnable);
        }
        searchHandler = null;
        searchRunnable = null;
        if (communityObserver != null) {
            try {
                Object center = NotificationCenter.getInstance(
                    communityObserverAccount);
                int eventId = chatInfoDidLoadId();
                com.quanta.core.QuantaClient.removeObserverMain(center,
                    communityObserver, eventId, "community");
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaNativeSettings", "onFragmentDestroy: caught Throwable", ignored);
            }
            communityObserver = null;
        }
        communityObserverAttempted = false;
        super.onFragmentDestroy();
    }

    protected void fireRipple(View view) {
        try {
            if (view == null) {
                return;
            }
            int[] loc = new int[2];
            view.getLocationOnScreen(loc);
            float x = loc[0] + view.getWidth() / 2f;
            float y = loc[1] + view.getHeight() / 2f;
            Class.forName("org.telegram.ui.LaunchActivity")
                .getMethod("makeRipple", float.class, float.class, float.class)
                .invoke(null, x, y, 1.0f);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNative", "ripple failed", t);
        }
    }

    protected String[] toggleRow(String[][] rows, int id, String types) {
        int toggleId = 100;
        for (String[] row : rows) {
            if (types.contains(row[0])) {
                if (toggleId == id) {
                    return row;
                }
                toggleId++;
            }
        }
        return null;
    }

    protected void bulletin(String text) {
        bulletin(text, "contact_check");
    }

    protected void bulletin(String text, String rawName) {
        try {
            Class<?> rawClass = Class.forName("org.telegram.messenger.R$raw");
            int icon = rawClass.getField(rawName).getInt(null);
            Class<?> factoryClass = Class.forName("org.telegram.ui.Components.BulletinFactory");
            Object factory = factoryClass.getMethod("of", BaseFragment.class).invoke(null, this);
            Object bulletin = factory.getClass()
                .getMethod("createSimpleBulletin", int.class, CharSequence.class)
                .invoke(factory, icon, text);
            bulletin.getClass().getMethod("show", boolean.class).invoke(bulletin, true);
            com.quanta.core.QuantaLog.i("QuantaNative", "bulletin success");
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNative", "bulletin failed", t);
        }
    }


    protected void bulletinAction(String text, String rawName,
            String actionText, Runnable action) {
        try {
            Class<?> rawClass = Class.forName("org.telegram.messenger.R$raw");
            int icon = rawClass.getField(rawName).getInt(null);
            Class<?> factoryClass = Class.forName(
                "org.telegram.ui.Components.BulletinFactory");
            Object factory = factoryClass.getMethod("of", BaseFragment.class)
                .invoke(null, this);
            Object bulletin;
            try {
                bulletin = factory.getClass().getMethod(
                    "createSimpleBulletin", int.class, CharSequence.class,
                    CharSequence.class, Runnable.class)
                    .invoke(factory, icon, text, actionText, action);
            } catch (NoSuchMethodException e) {
                com.quanta.core.QuantaLog.w("QuantaNative",
                    "[bulletin] action unavailable fallback=simple cause=" + e);
                bulletin = factory.getClass().getMethod(
                    "createSimpleBulletin", int.class, CharSequence.class)
                    .invoke(factory, icon, text);
            }
            bulletin.getClass().getMethod("show", boolean.class)
                .invoke(bulletin, true);
            com.quanta.core.QuantaLog.i("QuantaNative",
                "bulletin action success");
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNative",
                "bulletin action failed", t);
        }
    }

    protected void adapterUpdate() {
        adapterUpdate(true);
    }

    protected void adapterUpdate(boolean animate) {
        if (!collectingSearch && (destroyed || getParentActivity() == null)) {
            com.quanta.core.QuantaLog.i("QuantaNative",
                "adapter update skipped destroyed page="
                    + getClass().getSimpleName());
            return;
        }
        try {
            Object listView = resolveListView();
            Object adapter = listView == null ? null : listView.getClass().getField("adapter").get(listView);
            if (adapter == null) { com.quanta.core.QuantaLog.i("QuantaNative", "adapter update skipped, adapter not ready"); return; }
            adapter.getClass().getMethod("update", boolean.class).invoke(adapter, animate);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNative", "adapter update failed", t);
        }
    }

    protected boolean expandGroupRange(int parentId, int childCount, boolean expanding) {
        com.quanta.core.QuantaLog.d("QuantaNative", "expand group start parent=" + parentId
            + " children=" + childCount + " expanding=" + expanding);
        Object listView = null;
        try {
            listView = resolveListView();
            Object adapter = listView.getClass().getField("adapter").get(listView);
            int parentPos = (Integer) listView.getClass().getMethod("findPositionByItemId", int.class).invoke(listView, parentId);
            if (parentPos < 0) {
                com.quanta.core.QuantaLog.e("QuantaNative", "expand group failed parent missing " + parentId);
                return false;
            }
            boolean animated = SharedConfig.animationsEnabled() && expandAnimator != null;
            final int generation = ++expandAnimatorGeneration;
            if (animated) {
                itemAnimatorMethod.invoke(listView, expandAnimator);
            }
            int oldCount = (Integer) adapter.getClass()
                .getMethod("getItemCount").invoke(adapter);
            adapter.getClass().getMethod("updateWithoutNotify").invoke(adapter);
            int newCount = (Integer) adapter.getClass()
                .getMethod("getItemCount").invoke(adapter);
            int delta = expanding ? newCount - oldCount : oldCount - newCount;
            com.quanta.core.QuantaLog.d("QuantaNative", "expand group counts parent="
                + parentId + " parentPos=" + parentPos + " old=" + oldCount
                + " new=" + newCount + " delta=" + delta
                + " children=" + childCount + " expanding=" + expanding);
            if (delta <= 0 || parentPos >= oldCount) {
                com.quanta.core.QuantaLog.w("QuantaNative",
                    "expand group range invalid, full update parent=" + parentId);
                adapterUpdate();
                return true;
            }
            childCount = delta;
            if (expanding) {
                adapter.getClass().getMethod("notifyItemRangeInserted", int.class, int.class).invoke(adapter, parentPos + 1, childCount);
            } else {
                adapter.getClass().getMethod("notifyItemRangeRemoved", int.class, int.class).invoke(adapter, parentPos + 1, childCount);
            }
            adapter.getClass().getMethod("notifyItemChanged", int.class).invoke(adapter, parentPos);
            if (animated) {
                final Object animatedListView = listView;
                QuantaClient.postViewDelayed((View) listView, new Runnable() {
                    @Override
                    public void run() {
                        if (generation != expandAnimatorGeneration) {
                            return;
                        }
                        try {
                            itemAnimatorMethod.invoke(animatedListView, new Object[]{null});
                        } catch (Throwable t) {
                            com.quanta.core.QuantaLog.e("QuantaNative", "expand animator restore failed", t);
                        }
                    }
                }, 390);
            }
            com.quanta.core.QuantaLog.d("QuantaNative", "expand group success parent=" + parentId
                + " expanding=" + expanding + " animated=" + animated);
            return true;
        } catch (Throwable t) {
            expandAnimatorGeneration++;
            try {
                if (listView != null && itemAnimatorMethod != null) {
                    itemAnimatorMethod.invoke(listView, new Object[]{null});
                }
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaNative", "expand animator restore failed", ignored);
            }
            com.quanta.core.QuantaLog.e("QuantaNative", "expand group failed", t);
            return false;
        }
    }

    protected void toggleItem(UItem item, View view, Consumer<Boolean> setter) {
        java.lang.reflect.Method method = null;
        for (java.lang.reflect.Method candidate : BasePreferencesActivity.class.getDeclaredMethods()) {
            if (candidate.getName().startsWith("toggleBooleanSettingAndRefresh")) {
                method = candidate;
                break;
            }
        }
        if (method != null) {
            try {
                method.setAccessible(true);
                method.invoke(this, item, setter);
                return;
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaNative", "toggle refresh failed", t);
            }
        }
        boolean value = !item.checked;
        item.setChecked(value);
        setter.accept(value);
        try {
            view.getClass().getMethod("setChecked", boolean.class, boolean.class)
                .invoke(view, value, true);
        } catch (Throwable ignored) {
            try {
                view.getClass().getMethod("setChecked", boolean.class)
                    .invoke(view, value);
            } catch (Throwable ignoredAgain) {
                com.quanta.core.QuantaLog.e("QuantaNativeSettings", "toggleItem: caught Throwable", ignoredAgain);
            }
        }
    }


    private View mainHeaderView;
    private View mainGridView;
    private View mainLinksView;
    private View legacyLinksView;
    private String legacyLinksKey;
    protected String mainCacheKey;
    private Object communityObserver;
    private int communityObserverAccount;
    private boolean communityObserverAttempted;
    private long communitySheetId;
    private static Object cachedCommunityChat;
    private static String cachedCommunityTitle;
    private static int cachedCommunityCount;
    private static long cachedCommunityId;
    private static long communityCachedAt;
    private static long communityRequestedAt;
    private static boolean communitySourceMissingLogged;
    private static long communitySourceId;

    private android.graphics.drawable.GradientDrawable roundedBg(String key, int radius) {
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setCornerRadius(dp(getParentActivity(), radius));
        bg.setColor(themeColor(key));
        return bg;
    }

    private void pressable(View card, android.graphics.drawable.Drawable bg) {
        try {
            Context ctx = getParentActivity();
            if (roundRippleMethod == null) {
                roundRippleMethod = Theme.class.getMethod(
                    "getRoundRectSelectorDrawable", int.class, int.class);
            }
            Object ripple = roundRippleMethod.invoke(null, dp(ctx, 16),
                themeColor("key_listSelector"));
            if (forceSoftwareMethod == null) {
                forceSoftwareMethod = ripple.getClass().getMethod(
                    "setForceSoftware", boolean.class);
            }
            forceSoftwareMethod.invoke(ripple, true);
            card.setBackground(new android.graphics.drawable.LayerDrawable(
                new android.graphics.drawable.Drawable[]{bg, (android.graphics.drawable.Drawable) ripple}));
            card.setClipToOutline(true);
            card.setOutlineProvider(new ViewOutlineProvider() {
                @Override public void getOutline(View v, Outline o) {
                    o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), dp(ctx, 16));
                }
            });
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNativeSettings", "pressable: caught Throwable", t);
            card.setBackground(bg);
        }
    }

    protected LinearLayout iconBox(String iconName) {
        return iconBox(iconName, false);
    }

    protected LinearLayout iconBox(String iconName, boolean red) {
        Context ctx = getParentActivity();
        LinearLayout box = new LinearLayout(ctx);
        box.setGravity(Gravity.CENTER);
        box.setBackground(roundedBg("key_windowBackgroundGray", 12));
        ImageView icon = new ImageView(ctx);
        int id = drawableId(iconName);
        if (id != 0) {
            icon.setImageResource(id);
            icon.setColorFilter(themeColor(red
                ? "key_text_RedRegular" : "key_windowBackgroundWhiteGrayIcon"));
        }
        box.addView(icon, new LinearLayout.LayoutParams(dp(ctx, 24), dp(ctx, 24)));
        return box;
    }

    protected TextView tileLabel(CharSequence text) {
        TextView label = new TextView(getParentActivity());
        label.setText(text);
        label.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        label.setTextColor(themeColor("key_windowBackgroundWhiteBlackText"));
        label.setMaxLines(1);
        return label;
    }

    protected View tile(String iconName, String titleKey, String fallback, final int pageId) {
        return tile(iconName, titleKey, fallback, pageId, null, false);
    }

    protected View tile(String iconName, String titleKey, String fallback, final int pageId,
            final Runnable action, boolean redIcon) {
        Context ctx = getParentActivity();
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(ctx, 16), dp(ctx, 16), dp(ctx, 16), dp(ctx, 16));
        card.setMinimumHeight(dp(ctx, 108));
        card.setClickable(true);
        pressable(card, roundedBg("key_windowBackgroundWhite", 16));
        LinearLayout iconRow = new LinearLayout(ctx);
        iconRow.setOrientation(LinearLayout.HORIZONTAL);
        iconRow.setGravity(Gravity.CENTER_VERTICAL);
        iconRow.addView(iconBox(iconName, redIcon),
            new LinearLayout.LayoutParams(dp(ctx, 44), dp(ctx, 44)));
        int blocked = pageId == 5 ? blockedPermCountOnce() : 0;
        if (blocked > 0) {
            TextView badge = new TextView(ctx);
            badge.setText(blockedText(blocked));
            badge.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
            badge.setTextColor(themeColor("key_featuredStickers_buttonText"));
            badge.setBackground(roundedBg("key_text_RedRegular", 11));
            badge.setPadding(dp(ctx, 8), dp(ctx, 3), dp(ctx, 8), dp(ctx, 3));
            badge.setMaxLines(1);
            LinearLayout.LayoutParams badgeParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
            badgeParams.leftMargin = dp(ctx, 10);
            iconRow.addView(badge, badgeParams);
        }
        card.addView(iconRow, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(ctx, 44)));
        LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        labelParams.topMargin = dp(ctx, 12);
        card.addView(tileLabel(QuantaStrings.get(titleKey, fallback)), labelParams);
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (action != null) action.run();
                else openMainPage(pageId);
            }
        });
        return card;
    }

    private View wideTile(String iconName, String titleKey, String fallback, final int pageId) {
        Context ctx = getParentActivity();
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(ctx, 16), 0, dp(ctx, 16), 0);
        card.setMinimumHeight(dp(ctx, 64));
        card.setClickable(true);
        pressable(card, roundedBg("key_windowBackgroundWhite", 16));
        card.addView(iconBox(iconName), new LinearLayout.LayoutParams(dp(ctx, 44), dp(ctx, 44)));
        LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        labelParams.leftMargin = dp(ctx, 16);
        CharSequence labelText = QuantaStrings.get(titleKey, fallback);
        card.addView(tileLabel(labelText), labelParams);
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openMainPage(pageId); }
        });
        return card;
    }

    private void openMainPage(int pageId) {
        if (pageId == 5) {
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[permissions] blocked badge row tapped count="
                    + blockedPermCount());
        }
        if (pageId == 1) presentFragment(new GeneralPage());
        else if (pageId == 2) presentFragment(new AppearancePage());
        else if (pageId == 3) presentFragment(new ChatsPage());
        else if (pageId == 5) presentFragment(new PermissionsPage());
        else if (pageId == 4) presentFragment(new OthersPage());
    }

    protected LinearLayout tileRow(View a, View b) {
        Context ctx = getParentActivity();
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.addView(a, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        bp.leftMargin = dp(ctx, 12);
        row.addView(b, bp);
        return row;
    }

    private View buildMainGrid() {
        Context ctx = getParentActivity();
        LinearLayout grid = new LinearLayout(ctx);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setPadding(dp(ctx, 16), dp(ctx, 4), dp(ctx, 16), dp(ctx, 12));
        grid.setBackgroundColor(themeColor("key_windowBackgroundGray"));
        grid.addView(tileRow(
            tile("msg_media_solar", "general", "General", 1),
            tile("msg_theme", "appearance", "Appearance", 2)));
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rowParams.topMargin = dp(ctx, 12);
        grid.addView(tileRow(
            tile("msg_msgbubble3_solar", "chats", "Chats", 3),
            tile("msg_permissions", "plugin_permissions", "Permissions", 5)), rowParams);
        LinearLayout.LayoutParams wideParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        wideParams.topMargin = dp(ctx, 12);
        grid.addView(wideTile("msg_fave_solar", "others", "Others", 4), wideParams);
        return grid;
    }

    private void openMainUrl(String url) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setData(Uri.parse(url));
            getParentActivity().startActivity(intent);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNative", "open url failed", t);
        }
    }

    private View linkRow(String iconName, String titleKey, String fallback, String value,
                         final String url, boolean github) {
        Context ctx = getParentActivity();
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(ctx, 52));
        row.setPadding(dp(ctx, 21), 0, dp(ctx, 20), 0);
        row.setClickable(true);
        try { row.setBackground(Theme.getSelectorDrawable(false)); } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaNativeSettings", "linkRow: caught Throwable", ignored);}
        ImageView icon = new ImageView(ctx);
        if (github) {
            Bitmap bitmap = githubIcon(ctx);
            if (bitmap != null) icon.setImageBitmap(bitmap);
            icon.setColorFilter(themeColor("key_windowBackgroundWhiteBlackText"), PorterDuff.Mode.MULTIPLY);
            LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(dp(ctx, 24), dp(ctx, 24));
            ip.rightMargin = dp(ctx, 26);
            row.addView(icon, ip);
        } else {
            int id = drawableId(iconName);
            if (id != 0) {
                icon.setImageResource(id);
                icon.setColorFilter(themeColor("key_windowBackgroundWhiteGrayIcon"));
            }
            LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(dp(ctx, 24), dp(ctx, 24));
            ip.rightMargin = dp(ctx, 26);
            row.addView(icon, ip);
        }
        row.addView(tileLabel(QuantaStrings.get(titleKey, fallback)),
            new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView valueView = new TextView(ctx);
        valueView.setText(value);
        valueView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        valueView.setTextColor(themeColor("key_windowBackgroundWhiteValueText"));
        valueView.setMaxLines(1);
        row.addView(valueView);
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "link row tapped value=" + value);
                openMainUrl(url);
            }
        });
        return row;
    }

    private static Bitmap githubBitmap;
    private Bitmap githubIcon(Context ctx) {
        if (githubBitmap != null) return githubBitmap;
        try {
            byte[] raw = Base64.decode("PHN2ZyB3aWR0aD0iOTgiIGhlaWdodD0iOTYiIHZpZXdCb3g9IjAgMCA5OCA5NiIgZmlsbD0ibm9uZSIgeG1sbnM9Imh0dHA6Ly93d3cudzMub3JnLzIwMDAvc3ZnIj4KPGcgY2xpcC1wYXRoPSJ1cmwoI2NsaXAwXzczMF8yNzEzNikiPgo8cGF0aCBkPSJNNDEuNDM5NSA2OS4zODQ4QzI4LjgwNjYgNjcuODUzNSAxOS45MDYyIDU4Ljc2MTcgMTkuOTA2MiA0Ni45OTAyQzE5LjkwNjIgNDIuMjA1MSAyMS42Mjg5IDM3LjAzNzEgMjQuNSAzMy41OTE4QzIzLjI1NTkgMzAuNDMzNiAyMy40NDczIDIzLjczNDQgMjQuODgyOCAyMC45NTlDMjguNzEwOSAyMC40ODA1IDMzLjg3ODkgMjIuNDkwMiAzNi45NDE0IDI1LjI2NTZDNDAuNTc4MSAyNC4xMTcyIDQ0LjQwNjIgMjMuNTQzIDQ5LjA5NTcgMjMuNTQzQzUzLjc4NTIgMjMuNTQzIDU3LjYxMzMgMjQuMTE3MiA2MS4wNTg2IDI1LjE2OTlDNjQuMDI1NCAyMi40OTAyIDY5LjI4OTEgMjAuNDgwNSA3My4xMTcyIDIwLjk1OUM3NC40NTcgMjMuNTQzIDc0LjY0ODQgMzAuMjQyMiA3My40MDQzIDMzLjQ5NjFDNzYuNDY2OCAzNy4xMzI4IDc4LjA5MzcgNDIuMDEzNyA3OC4wOTM3IDQ2Ljk5MDJDNzguMDkzNyA1OC43NjE3IDY5LjE5MzQgNjcuNjYyMSA1Ni4zNjkxIDY5LjI4OTFDNTkuNjIzIDcxLjM5NDUgNjEuODI0MiA3NS45ODgzIDYxLjgyNDIgODEuMjUyTDYxLjgyNDIgOTEuMjA1MUM2MS44MjQyIDk0LjA3NjIgNjQuMjE2OCA5NS43MDMxIDY3LjA4NzkgOTQuNTU0N0M4NC40MTAyIDg3Ljk1MTIgOTggNzAuNjI4OSA5OCA0OS4xOTE0Qzk4IDIyLjEwNzQgNzUuOTg4MyA2LjY5NTM5ZS0wNyA0OC45MDQzIDQuMzA5ZS0wN0MyMS44MjAzIDEuOTIyNjFlLTA3IC0xLjk0NzllLTA3IDIyLjEwNzQgLTQuMzM0M2UtMDcgNDkuMTkxNEMtNi4yMDYzMWUtMDcgNzAuNDM3NSAxMy40OTQxIDg4LjA0NjkgMzEuNjc3NyA5NC42NTA0QzM0LjI2MTcgOTUuNjA3NCAzNi43NSA5My44ODQ4IDM2Ljc1IDkxLjMwMDhMMzYuNzUgODMuNjQ0NUMzNS40MTAyIDg0LjIxODggMzMuNjg3NSA4NC42MDE2IDMyLjE1NjIgODQuNjAxNkMyNS44Mzk4IDg0LjYwMTYgMjIuMTA3NCA4MS4xNTYzIDE5LjQyNzcgNzQuNzQ0MUMxOC4zNzUgNzIuMTYwMiAxNy4yMjY2IDcwLjYyODkgMTUuMDI1NCA3MC4zNDE4QzEzLjg3NyA3MC4yNDYxIDEzLjQ5NDEgNjkuNzY3NiAxMy40OTQxIDY5LjE5MzRDMTMuNDk0MSA2OC4wNDQ5IDE1LjQwODIgNjcuMTgzNiAxNy4zMjIzIDY3LjE4MzZDMjAuMDk3NyA2Ny4xODM2IDIyLjQ5MDIgNjguOTA2MyAyNC45Nzg1IDcyLjQ0NzNDMjYuODkyNiA3NS4yMjI3IDI4LjkwMjMgNzYuNDY2OCAzMS4yOTQ5IDc2LjQ2NjhDMzMuNjg3NSA3Ni40NjY4IDM1LjIxODcgNzUuNjA1NSAzNy40MTk5IDczLjQwNDNDMzkuMDQ2OSA3MS43NzczIDQwLjI5MSA3MC4zNDE4IDQxLjQzOTUgNjkuMzg0OFoiIGZpbGw9IndoaXRlIi8+CjwvZz4KPGRlZnM+CjxjbGlwUGF0aCBpZD0iY2xpcDBfNzMwXzI3MTM2Ij4KPHJlY3Qgd2lkdGg9Ijk4IiBoZWlnaHQ9Ijk2IiBmaWxsPSJ3aGl0ZSIvPgo8L2NsaXBQYXRoPgo8L2RlZnM+Cjwvc3ZnPgo=", Base64.DEFAULT);
            githubBitmap = renderSvg(raw, dp(ctx, 24), false);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNative", "github icon failed", t);
        }
        return githubBitmap;
    }

    protected String serverString(String key) {
        return QuantaConfig.getServerString(key, "");
    }

    private void communityLog(String message) {
        com.quanta.core.QuantaLog.i("QuantaNative", "[community] " + message);
        if (message.contains("failed")) {
            pythonCallback("nativeCommunityLog", message);
        }
    }

    protected Object messagesController() throws Exception {
        int account = UserConfig.selectedAccount;
        return Class.forName("org.telegram.messenger.MessagesController")
            .getMethod("getInstance", int.class).invoke(null, account);
    }

    private Object findCommunitySource(Object mc) throws Exception {
        Class<?> mcClass = mc.getClass();
        Object found = mcClass.getMethod("getUserOrChat", String.class)
            .invoke(mc, "QuantaPlayground");
        Class<?> chatClass = Class.forName("org.telegram.tlgen.TLGen_Chat");
        if (chatClass.isInstance(found)) {
            communitySourceId = chatId(found);
            return found;
        }
        if (communitySourceId != 0) {
            Object cached = mcClass.getMethod("getChat", Long.class)
                .invoke(mc, Long.valueOf(communitySourceId));
            if (chatClass.isInstance(cached)) {
                return cached;
            }
        }
        return null;
    }

    private long accessHash(Object chat) {
        try {
            return chat.getClass().getField("access_hash").getLong(chat);
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private long chatId(Object chat) throws Exception {
        return chat.getClass().getField("id").getLong(chat);
    }

    private long linkedCommunityId(Object source) throws Exception {
        return source.getClass().getField("linked_community_id").getLong(source);
    }

    private Object findCommunity(Object mc, Object source) throws Exception {
        long linkedId = linkedCommunityId(source);
        if (linkedId == 0) {
            return null;
        }
        return mc.getClass().getMethod("getChat", Long.class)
            .invoke(mc, Long.valueOf(linkedId));
    }

    private void loadFullChat(Object mc, long id) {
        try {
            mc.getClass().getMethod("loadFullChat", long.class, int.class, boolean.class)
                .invoke(mc, id, 0, false);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNativeSettings", "loadFullChat: caught Throwable", t);
            communityLog("loadFullChat failed id=" + id + ": " + t);
        }
    }

    private void refreshCommunityRow() {
        QuantaClient.postDelayed(() -> {
            if (destroyed || getParentActivity() == null) {
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[community] refresh skipped destroyed");
                return;
            }
            legacyLinksView = null;
            mainLinksView = null;
            adapterUpdate();
        }, 0);
    }

    private void deferCommunityRequest() {
        runAfterOpen(new Runnable() {
            @Override public void run() {
                requestCommunity();
            }
        });
    }

    private void invokeObserverMethod(Object center, String name, Object observer,
            int eventId) throws Exception {
        for (java.lang.reflect.Method method : center.getClass().getMethods()) {
            if (method.getName().equals(name)
                    && method.getParameterTypes().length == 2
                    && method.getParameterTypes()[1] == int.class
                    && method.getParameterTypes()[0].isAssignableFrom(observer.getClass())) {
                method.invoke(center, observer, eventId);
                return;
            }
        }
        throw new NoSuchMethodException(name);
    }

    private void registerCommunityObserver() {
        if (communityObserverAttempted) {
            return;
        }
        communityObserverAttempted = true;
        try {
            int account = UserConfig.selectedAccount;
            communityObserverAccount = account;
            Object center = NotificationCenter.getInstance(account);
            int eventId = chatInfoDidLoadId();
            Class<?> delegateClass = Class.forName(
                "org.telegram.messenger.NotificationCenter$NotificationCenterDelegate");
            communityObserver = java.lang.reflect.Proxy.newProxyInstance(
                delegateClass.getClassLoader(), new Class<?>[]{delegateClass},
                new java.lang.reflect.InvocationHandler() {
                    @Override
                    public Object invoke(Object proxy, java.lang.reflect.Method method,
                                         Object[] methodArgs) {
                        if (method.getName().equals("equals")) {
                            return proxy == methodArgs[0];
                        }
                        if (method.getName().equals("hashCode")) {
                            return System.identityHashCode(proxy);
                        }
                        if (method.getName().equals("toString")) {
                            return "QuantaCommunityObserver";
                        }
                        if (!method.getName().equals("didReceivedNotification")
                                || methodArgs == null || methodArgs.length < 3) {
                            return com.quanta.core.QuantaClient.proxyDefault(method);
                        }
                        try {
                            Object[] args = (Object[]) methodArgs[2];
                            if (args == null || args.length == 0 || args[0] == null) {
                                return com.quanta.core.QuantaClient.proxyDefault(method);
                            }
                            long chatFullId = args[0].getClass().getField("id").getLong(args[0]);
                            Object mc = messagesController();
                            Object source = findCommunitySource(mc);
                            if (source == null) {
                                return com.quanta.core.QuantaClient.proxyDefault(method);
                            }
                            long sourceId = chatId(source);
                            long linkedId = linkedCommunityId(source);
                            if (chatFullId == sourceId || chatFullId == linkedId) {
                                communityLog("chatInfoDidLoad id=" + chatFullId
                                    + " source=" + sourceId + " linkedId=" + linkedId);
                                if (chatFullId == sourceId) {
                                    Object community = findCommunity(mc, source);
                                    if (community != null) {
                                        loadFullChat(mc, chatId(community));
                                    }
                                }
                                refreshCommunityRow();
                            }
                        } catch (Throwable t) {
                            com.quanta.core.QuantaLog.e("QuantaNativeSettings", "invoke: caught Throwable", t);
                            communityLog("chatInfoDidLoad failed: " + t);
                        }
                        return com.quanta.core.QuantaClient.proxyDefault(method);
                    }
                });
            try {
                invokeObserverMethod(center, "addWeakObserver", communityObserver, eventId);
            } catch (NoSuchMethodException missing) {
                invokeObserverMethod(center, "addObserver", communityObserver, eventId);
            }
            final java.lang.ref.WeakReference<Object> observerRef =
                new java.lang.ref.WeakReference<Object>(communityObserver);
            final int observerAccount = communityObserverAccount;
            com.quanta.core.QuantaClient.registerCleanup("community-observer",
                new Runnable() {
                    @Override public void run() {
                        try {
                            Class<?> nc = Class.forName(
                                "org.telegram.messenger.NotificationCenter");
                            Object target = nc.getMethod("getInstance", int.class)
                                .invoke(null, observerAccount);
                            int event = nc.getField("chatInfoDidLoad").getInt(null);
                            Object observer = observerRef.get();
                            if (observer == null) {
                                com.quanta.core.QuantaLog.i(
                                    "QuantaNativeSettings",
                                    "[memory] community observer already gone");
                                return;
                            }
                            com.quanta.core.QuantaClient.removeObserverMain(target,
                                observer, event, "community");
                        } catch (Throwable t) {
                            com.quanta.core.QuantaLog.e("QuantaNativeSettings",
                                "[memory] community observer remove failed", t);
                        }
                    }
                });
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNativeSettings", "registerCommunityObserver: caught Throwable", t);
            Throwable cause = t instanceof java.lang.reflect.InvocationTargetException
                && ((java.lang.reflect.InvocationTargetException) t).getCause() != null
                ? ((java.lang.reflect.InvocationTargetException) t).getCause() : t;
            communityLog("observer failed: " + cause);
        }
    }

    private static boolean communityFresh() {
        return cachedCommunityCount > 0
            && System.currentTimeMillis() - communityCachedAt < 6 * 60 * 60 * 1000L;
    }

    private String communitySubtitle(int count) {
        return count == 1
            ? QuantaStrings.getString(QuantaStrings.COMMUNITY_WITH_ONE_CHAT,
                "Community with 1 chat")
            : QuantaStrings.getString(QuantaStrings.COMMUNITY_WITH_CHATS_COUNT,
                "Community with {count} chats")
                .replace("{count}", String.valueOf(count));
    }

    private void requestCommunity() {
        long now = System.currentTimeMillis();
        if (communityFresh() || now - communityRequestedAt < 10 * 60 * 1000L) {
            return;
        }
        communityRequestedAt = now;
        registerCommunityObserver();
        try {
            final Object mc = messagesController();
            Object source = findCommunitySource(mc);
            if (source != null && accessHash(source) != 0) {
                requestCommunity(mc, source);
                return;
            }
            boolean forceResolve = source != null;
            com.quanta.core.QuantaLog.i("QuantaNativeSettings",
                "[community] resolving username sourceCached=" + (source != null)
                + " hashPresent=" + (source != null && accessHash(source) != 0)
                + " force=" + forceResolve);
            Object resolver = mc.getClass().getMethod("getUserNameResolver").invoke(mc);
            Class<?> callbackClass = Class.forName(
                "org.telegram.messenger.Utilities$Callback");
            Object callback = java.lang.reflect.Proxy.newProxyInstance(
                callbackClass.getClassLoader(), new Class<?>[]{callbackClass},
                new java.lang.reflect.InvocationHandler() {
                    @Override
                    public Object invoke(Object proxy, java.lang.reflect.Method method,
                                         Object[] methodArgs) {
                        Object objectResult = com.quanta.core.QuantaClient.proxyObjectMethod(proxy, method, methodArgs);
                        if (objectResult != com.quanta.core.QuantaClient.proxyUnhandled) return objectResult;
                        try {
                            Object peer = methodArgs == null || methodArgs.length == 0
                                ? null : methodArgs[0];
                            if (!(peer instanceof Number)) {
                                communityRequestedAt = System.currentTimeMillis()
                                    - 9 * 60 * 1000L;
                                com.quanta.core.QuantaLog.w("QuantaNativeSettings",
                                    "[community] username resolve failed peer=null retryInMs=60000");
                                refreshCommunityRow();
                                return com.quanta.core.QuantaClient.proxyDefault(method);
                            }
                            long peerId = ((Number) peer).longValue();
                            communitySourceId = Math.abs(peerId);
                            Object resolved = mc.getClass().getMethod("getChat", Long.class)
                                .invoke(mc, Long.valueOf(communitySourceId));
                            if (resolved == null) {
                                resolved = findCommunitySource(mc);
                            }
                            com.quanta.core.QuantaLog.i("QuantaNativeSettings",
                                "[community] username resolved peerId=" + peerId
                                + " source=" + (resolved != null ? chatId(resolved) : null)
                                + " hashPresent=" + (resolved != null
                                    && accessHash(resolved) != 0)
                                + " linkedId=" + (resolved != null
                                    ? linkedCommunityId(resolved) : 0));
                            if (resolved != null) {
                                communitySourceMissingLogged = false;
                                requestCommunity(mc, resolved);
                            } else {
                                communityRequestedAt = System.currentTimeMillis()
                                    - 9 * 60 * 1000L;
                                com.quanta.core.QuantaLog.w("QuantaNativeSettings",
                                    "[community] resolved peer not in chat cache peerId="
                                    + peerId + " retryInMs=60000");
                            }
                            refreshCommunityRow();
                        } catch (Throwable t) {
                            com.quanta.core.QuantaLog.e("QuantaNativeSettings", "invoke: caught Throwable", t);
                            communityLog("resolve callback failed: " + t);
                        }
                        return com.quanta.core.QuantaClient.proxyDefault(method);
                    }
                });
            try {
                resolver.getClass().getMethod("resolve", String.class, String.class,
                        boolean.class, callbackClass)
                    .invoke(resolver, "QuantaPlayground", null,
                        Boolean.valueOf(forceResolve), callback);
            } catch (NoSuchMethodException missingForce) {
                resolver.getClass().getMethod("resolve", String.class, callbackClass)
                    .invoke(resolver, "QuantaPlayground", callback);
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNativeSettings", "requestCommunity: caught Throwable", t);
            communityLog("request failed: " + t);
        }
    }

    private void requestCommunity(Object mc, Object source) throws Exception {
        communitySourceId = chatId(source);
        long linkedId = linkedCommunityId(source);
        com.quanta.core.QuantaLog.i("QuantaNativeSettings",
            "[community] request source=" + communitySourceId
            + " hashPresent=" + (accessHash(source) != 0)
            + " linkedId=" + linkedId);
        if (linkedId == 0) {
            communityLog("no linked community, loading source " + chatId(source));
            loadFullChat(mc, chatId(source));
            return;
        }
        Object community = findCommunity(mc, source);
        if (community == null) {
            communityLog("community not cached linkedId=" + linkedId
                + ", loading source " + chatId(source));
            loadFullChat(mc, chatId(source));
        } else {
            Object chatFull = mc.getClass().getMethod("getChatFull", long.class)
                .invoke(mc, chatId(community));
            if (chatFull == null) {
                communityLog("chatFull not cached, loading community " + chatId(community));
                loadFullChat(mc, chatId(community));
            }
        }
    }

    private View communityRow() {
        Context ctx = getParentActivity();
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(ctx, 60));
        row.setClickable(true);
        try { row.setBackground(Theme.getSelectorDrawable(false)); } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaNativeSettings", "communityRow: caught Throwable", ignored);}
        String title = "Quanta!";
        String subtitle = "@QuantaPlugins \u00b7 @QuantaPlayground";
        Object chat = null;
        long communityId = 0;
        if (communityFresh()) {
            title = cachedCommunityTitle;
            subtitle = communitySubtitle(cachedCommunityCount);
            chat = cachedCommunityChat;
            communityId = cachedCommunityId;
        } else try {
            Object mc = messagesController();
            Class<?> mcClass = mc.getClass();
            Object found = findCommunitySource(mc);
            if (found != null) {
                communitySourceMissingLogged = false;
                long linkedId = linkedCommunityId(found);
                Object community = findCommunity(mc, found);
                if (community != null) {
                    chat = community;
                    communityId = linkedId;
                }
                if (chat == null) chat = found;
                int count = 0;
                boolean chatFullCached = false;
                if (community != null) {
                    Object chatFull = mcClass.getMethod("getChatFull", long.class)
                        .invoke(mc, chatId(community));
                    chatFullCached = chatFull != null;
                    if (chatFull != null) {
                        Object peers = chatFull.getClass().getField("linked_peers").get(chatFull);
                        count = peers != null ? ((java.util.List<?>) peers).size() : 0;
                    }
                }
                communityLog("account source=" + chatId(found) + " linkedId=" + linkedId
                    + " community=" + (community != null ? chatId(community) : null)
                    + " chatFull=" + chatFullCached + " peers=" + count);
                if (count > 0) {
                    subtitle = communitySubtitle(count);
                } else {
                    deferCommunityRequest();
                }
                Object chatTitle = chat.getClass().getField("title").get(chat);
                if (chatTitle != null && !String.valueOf(chatTitle).isEmpty()) {
                    title = String.valueOf(chatTitle);
                }
                if (count > 0) {
                    cachedCommunityChat = chat;
                    cachedCommunityTitle = title;
                    cachedCommunityCount = count;
                    cachedCommunityId = communityId;
                    communityCachedAt = System.currentTimeMillis();
                }
            } else {
                if (cachedCommunityChat != null) {
                    chat = cachedCommunityChat;
                    communityId = cachedCommunityId;
                    title = cachedCommunityTitle;
                    if (cachedCommunityCount > 0) {
                        subtitle = communitySubtitle(cachedCommunityCount);
                    }
                }
                if (!communitySourceMissingLogged) {
                    communitySourceMissingLogged = true;
                    com.quanta.core.QuantaLog.i("QuantaNativeSettings",
                        "[community] source not cached, resolving username");
                }
                deferCommunityRequest();
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNativeSettings", "communityRow: caught Throwable", t);
            communityLog("resolve failed: " + t);
            deferCommunityRequest();
        }
        communitySheetId = communityId;
        FrameLayout avatarBox = new FrameLayout(ctx);
        try {
            int artId = drawableId("community_cards");
            if (artId != 0) {
                android.graphics.drawable.Drawable art = ctx.getResources().getDrawable(artId).mutate();
                art.setColorFilter(themeColor("key_windowBackgroundWhiteBlackText"), PorterDuff.Mode.MULTIPLY);
                ImageView artView = new ImageView(ctx);
                artView.setImageDrawable(art);
                artView.setScaleType(ImageView.ScaleType.FIT_XY);
                FrameLayout.LayoutParams artParams = new FrameLayout.LayoutParams(dp(ctx, 16), dp(ctx, 29));
                artParams.gravity = Gravity.TOP | Gravity.START;
                artParams.topMargin = dp(ctx, 15);
                artParams.leftMargin = dp(ctx, 8);
                avatarBox.addView(artView, artParams);
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNativeSettings", "communityRow: caught Throwable", t);
            communityLog("art failed: " + t);
        }
        try {
            Class<?> bivClass = Class.forName("org.telegram.ui.Components.BackupImageView");
            Object avatarView = bivClass.getConstructor(Context.class).newInstance(ctx);
            int radius = dp(ctx, 9);
            bivClass.getMethod("setRoundRadius", int.class).invoke(avatarView, radius);
            Class<?> avatarClass = Class.forName("org.telegram.ui.Components.AvatarDrawable");
            if (chat != null) {
                Object avatar = avatarClass.getConstructor(
                    Class.forName("org.telegram.tlgen.TLGen_Chat")).newInstance(chat);
                bivClass.getMethod("setForUserOrChat",
                        Class.forName("org.telegram.tgnet.TLObject"), avatarClass)
                    .invoke(avatarView, chat, avatar);
            } else {
                Object avatar = avatarClass.getConstructor().newInstance();
                try {
                    avatarClass.getMethod("setInfo", long.class, String.class, String.class)
                        .invoke(avatar, 0L, title, null);
                } catch (Throwable ignored) {
                    com.quanta.core.QuantaLog.e("QuantaNativeSettings", "communityRow: caught Throwable", ignored);
                }
                bivClass.getMethod("setImageDrawable", android.graphics.drawable.Drawable.class)
                    .invoke(avatarView, avatar);
            }
            FrameLayout.LayoutParams ap = new FrameLayout.LayoutParams(dp(ctx, 32), dp(ctx, 32));
            ap.gravity = Gravity.CENTER_VERTICAL | Gravity.START;
            ap.leftMargin = dp(ctx, 20);
            avatarBox.addView((View) avatarView, ap);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNativeSettings", "communityRow: caught Throwable", t);
            communityLog("avatar failed: " + t);
        }
        LinearLayout.LayoutParams boxParams = new LinearLayout.LayoutParams(dp(ctx, 52), dp(ctx, 60));
        boxParams.gravity = Gravity.CENTER_VERTICAL;
        row.addView(avatarBox, boxParams);
        LinearLayout textBlock = new LinearLayout(ctx);
        textBlock.setOrientation(LinearLayout.VERTICAL);
        textBlock.setGravity(Gravity.CENTER_VERTICAL);
        textBlock.addView(tileLabel(title));
        TextView subtitleView = new TextView(ctx);
        subtitleView.setText(subtitle);
        subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        subtitleView.setTextColor(themeColor("key_windowBackgroundWhiteGrayText2"));
        subtitleView.setMaxLines(1);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sp.topMargin = dp(ctx, 2);
        textBlock.addView(subtitleView, sp);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        tp.leftMargin = dp(ctx, 19);
        tp.rightMargin = dp(ctx, 8);
        row.addView(textBlock, tp);
        ImageView arrow = new ImageView(ctx);
        int arrowId = drawableId("msg_inputarrow");
        if (arrowId != 0) {
            arrow.setImageResource(arrowId);
            arrow.setColorFilter(themeColor("key_windowBackgroundWhiteGrayText2"));
        }
        LinearLayout.LayoutParams arrowParams = new LinearLayout.LayoutParams(dp(ctx, 24), dp(ctx, 24));
        arrowParams.rightMargin = dp(ctx, 11);
        row.addView(arrow, arrowParams);
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "community row tapped");
                long sheetId = communitySheetId;
                if (sheetId != 0) {
                    try {
                        Class<?> sheetClass = Class.forName("org.telegram.ui.community.CommunitySheet");
                        Object sheet = sheetClass.getConstructor(BaseFragment.class, long.class)
                            .newInstance(QuantaNativeSettings.this, sheetId);
                        try {
                            QuantaNativeSettings.this.getClass().getMethod("showDialog", android.app.Dialog.class)
                                .invoke(QuantaNativeSettings.this, sheet);
                        } catch (Throwable ignored) {
                            com.quanta.core.QuantaLog.e("QuantaNativeSettings", "onClick: caught Throwable", ignored);
                            sheetClass.getMethod("show").invoke(sheet);
                        }
                        com.quanta.core.QuantaLog.i("QuantaNative",
                            "community sheet opened");
                        return;
                    } catch (Throwable t) {
                        com.quanta.core.QuantaLog.e("QuantaNativeSettings", "onClick: caught Throwable", t);
                        communityLog("sheet open failed: " + t);
                    }
                }
                openMainUrl("https://t.me/" + "QuantaPlayground");
            }
        });
        return row;
    }

    private View linkDivider(Context ctx) {
        View divider = new View(ctx);
        divider.setBackgroundColor(themeColor("key_divider"));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 1);
        params.leftMargin = dp(ctx, 71);
        divider.setLayoutParams(params);
        return divider;
    }

    private View buildMainLinks(boolean legacy) {
        Context ctx = getParentActivity();
        LinearLayout wrap = new LinearLayout(ctx);
        wrap.setOrientation(LinearLayout.VERTICAL);
        int side = legacy ? 12 : 16;
        final int radius = legacy ? 20 : 16;
        wrap.setPadding(dp(ctx, side), dp(ctx, 4), dp(ctx, side), 0);
        wrap.setBackgroundColor(themeColor("key_windowBackgroundGray"));
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(roundedBg("key_windowBackgroundWhite", radius));
        card.setClipToOutline(true);
        card.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), dp(ctx, radius));
            }
        });
        card.addView(communityRow());
        card.addView(linkDivider(ctx));
        card.addView(linkRow("msg_link_1_solar", "source_code", "Source code", "GitHub",
            serverString("githubUrl"), true));
        card.addView(linkDivider(ctx));
        card.addView(linkRow("msg_translate_solar", "translate", "Translate", "Crowdin",
            serverString("crowdinUrl"), false));
        card.addView(linkDivider(ctx));
        card.addView(linkRow("msg_language_solar", "website", "Website", "Quanta Docs",
            "https://luvztroy.github.io/QuantaDocs/", false));
        wrap.addView(card);
        return wrap;
    }

    protected boolean legacyDesign() {
        JSONObject store = readStore();
        boolean local = store.has("settings_design");
        String remote = local ? "" : serverString("settingsDesign");
        int value = "0".equals(remote) || "1".equals(remote)
            ? Integer.parseInt(remote)
            : store.optInt("settings_design", 1);
        String source = local ? "local"
            : "0".equals(remote) || "1".equals(remote)
                ? "remote" : "bundled-default";
        String key = source + "=" + value;
        if (!key.equals(designLogKey)) {
            designLogKey = key;
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[settings] design default source=" + source
                + " value=" + value + " design="
                + (value == 1 ? "legacy" : "new"));
        }
        return value == 1;
    }

    private int blockedPermCount() {
        int count = 0;
        try {
            android.app.Activity activity = getParentActivity();
            android.content.Context ctx = activity != null ? activity
                : com.quanta.core.QuantaClient.context();
            Class<?> cls = com.quanta.core.QuantaDexLoader.loadClass(
                "permissions.dex",
                "com.quanta.permissions.QuantaPermissionsV2",
                ctx != null ? ctx.getClass().getClassLoader()
                    : getClass().getClassLoader());
            count = (Integer) cls.getMethod("blockedPluginCount").invoke(null);
            blockedCountFailed = false;
        } catch (Throwable t) {
            if (!blockedCountFailed) {
                blockedCountFailed = true;
                com.quanta.core.QuantaLog.w("QuantaNative",
                    "[permissions] blocked badge count unavailable: " + t);
            }
        }
        if (count != lastBlockedBadgeCount) {
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[permissions] blocked badge "
                    + (count > 0 ? "shown count=" + count : "cleared"));
            lastBlockedBadgeCount = count;
        }
        return count;
    }

    private String blockedText(int count) {
        return QuantaStrings.getString(
            QuantaStrings.PERM_BLOCKED_COUNT, "{count} blocked")
            .replace("{count}", String.valueOf(count));
    }

    private UItem category(int id, String icon, String titleKey, String fallback,
            String alias) {
        CharSequence title = QuantaStrings.get(titleKey, fallback);
        int blocked = id == 5 && !collectingSearch ? blockedPermCountOnce() : 0;
        UItem item = blocked > 0
            ? UItem.asButtonWithSubtext(id, drawableId(icon), title,
                blockedText(blocked), 71, 60)
            : UItem.asButton(id, drawableId(icon), title);
        item.setSearchable(this);
        item.setLinkAlias(alias, this);
        return item;
    }

    protected UItem customItem(int id, View view) {
        if (view == null) {
            com.quanta.core.QuantaLog.w("QuantaNativeSettings",
                "customItem null view id=" + id);
            return UItem.asShadow(null);
        }
        if (view.getParent() instanceof ViewGroup) {
            ((ViewGroup) view.getParent()).removeView(view);
        }
        UItem item = UItem.asCustom(id, view);
        try {
            if (transparentMethod == null) {
                transparentMethod = item.getClass().getMethod(
                    "setTransparent", boolean.class);
            }
            transparentMethod.invoke(item, true);
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaNativeSettings", "customItem: caught Throwable", ignored);}
        return item;
    }


    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        if (searchExpanded) {
            fillSearchItems(items);
            return;
        }
        final java.lang.ref.WeakReference<QuantaNativeSettings> selfRef =
            new java.lang.ref.WeakReference<QuantaNativeSettings>(this);
        QuantaPresets.setPageRefresh(new Runnable() {
            @Override public void run() {
                QuantaNativeSettings page = selfRef.get();
                if (page != null) {
                    page.adapterUpdate();
                }
            }
        });
        QuantaSettingsHeader.setIconClickRunnable(new Runnable() {
            @Override public void run() {
                QuantaNativeSettings page = selfRef.get();
                if (page != null) {
                    com.quanta.core.QuantaLog.i("QuantaNative",
                        "header icon tapped");
                    page.pythonCallback("nativeCheckUpdates",
                        page.getParentActivity());
                }
            }
        });
        if (legacyDesign()) {
            mainHeaderView = QuantaSettingsHeader.createHeader(
                getParentActivity(), 72);
            if (mainHeaderView != null) {
                mainHeaderView.setClickable(false);
                items.add(customItem(7001, mainHeaderView));
            }
            items.add(UItem.asHeader(QuantaStrings.getString(
                QuantaStrings.GENERAL, "General")));
            items.add(category(1, "msg_media", "general", "General", "general"));
            items.add(category(2, "msg_theme", "appearance", "Appearance",
                "appearance"));
            items.add(category(3, "msg_discussion", "chats", "Chats", "chats"));
            items.add(category(5, "msg_permissions", "plugin_permissions",
                "Permissions", "plugin_permissions"));
            items.add(category(4, "msg_fave", "others", "Others", "others"));
            items.add(UItem.asHeader(QuantaStrings.getString(
                QuantaStrings.LINKS, "Links")));
            String linksKey = LanguagePage.selectedLanguage();
            if (legacyLinksView == null || !linksKey.equals(legacyLinksKey)) {
                legacyLinksKey = linksKey;
                legacyLinksView = buildMainLinks(true);
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[settings] links rebuilt language=" + linksKey);
            }
            items.add(customItem(7003, legacyLinksView));
        } else {
            String cacheKey = blockedPermCountOnce() + "|"
                + LanguagePage.selectedLanguage();
            if (!cacheKey.equals(mainCacheKey) || mainGridView == null) {
                mainCacheKey = cacheKey;
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "main settings views rebuilt");
                boolean perf = com.quanta.core.QuantaPerf.enabled;
                long perfStart = System.nanoTime();
                mainHeaderView = QuantaSettingsHeader.createHeader(
                    getParentActivity(), 108);
                mainGridView = buildMainGrid();
                mainLinksView = buildMainLinks(false);
                if (perf) {
                    com.quanta.core.QuantaPerf.record("settingsHeaderBuild",
                        System.nanoTime() - perfStart);
                }
            } else if (mainLinksView == null) {
                mainLinksView = buildMainLinks(false);
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[community] links only rebuilt");
            }
            if (mainHeaderView != null) {
                mainHeaderView.setClickable(false);
                items.add(customItem(7001, mainHeaderView));
            }
            items.add(customItem(7002, mainGridView));
            items.add(UItem.asHeader(QuantaStrings.getString(QuantaStrings.LINKS, "Links")));
            items.add(customItem(7003, mainLinksView));
        }
        if (cachedVersionText == null) {
            Object version = pythonCall("nativeVersionText");
            cachedVersionText = version != null ? String.valueOf(version) : "Quanta!";
        }
        View footer = QuantaSettingsHeader.createFooter(getParentActivity(),
            cachedVersionText);
        if (footer != null) {
            items.add(UItem.asShadow(null));
            items.add(customItem(7004, footer));
            items.add(UItem.asShadow(null));
        }
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        if (searchExpanded && item.id >= 9001
                && item.id - 9001 < searchDisplayed.size()) {
            openSearchEntry(searchDisplayed.get(item.id - 9001));
        } else if (item.id == 7001) {
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[settings] header tap ignored, branch sheet icon only");
        } else if (item.id == 1) {
            presentFragment(new GeneralPage());
        } else if (item.id == 2) {
            presentFragment(new AppearancePage());
        } else if (item.id == 3) {
            presentFragment(new ChatsPage());
        } else if (item.id == 5) {
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[permissions] blocked badge row tapped count="
                    + blockedPermCount());
            presentFragment(new PermissionsPage());
        } else if (item.id == 4) {
            presentFragment(new OthersPage());
        }
    }

    private static int clientStringId(String name) {
        try {
            return Class.forName("org.telegram.messenger.R$string")
                .getField(name).getInt(null);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.w("QuantaNative",
                "[link] client string missing name=" + name);
            return 0;
        }
    }

    private static String clientString(String name, String fallback) {
        try {
            Object text = Class.forName(
                "org.telegram.messenger.LocaleController")
                .getMethod("getString", String.class, int.class)
                .invoke(null, name, clientStringId(name));
            if (text != null && String.valueOf(text).length() > 0) {
                return String.valueOf(text);
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.w("QuantaNative",
                "[link] client string failed name=" + name);
        }
        return fallback;
    }

    protected void invokeBaseMethod(String name, Class<?>[] types,
            Object... args) throws Exception {
        for (Class<?> cls = getClass(); cls != null;
                cls = cls.getSuperclass()) {
            try {
                java.lang.reflect.Method method =
                    cls.getDeclaredMethod(name, types);
                method.setAccessible(true);
                method.invoke(this, args);
                return;
            } catch (NoSuchMethodException ignored) {
            }
        }
        throw new NoSuchMethodException(name);
    }

    protected boolean onLongClick(UItem item, View view, int position,
            float x, float y) {
        final String link;
        try {
            Object registry = settingsRegistry();
            Object value = registry.getClass().getMethod("getFirstSettingLink",
                Class.class, UItem.class).invoke(registry, getClass(),
                    item);
            link = value == null ? null : String.valueOf(value);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.w("QuantaNative",
                "[link] long press link lookup failed page="
                    + getClass().getSimpleName() + " reason="
                    + t.getClass().getSimpleName());
            return false;
        }
        if (link == null || link.length() == 0) {
            return false;
        }
        com.quanta.core.QuantaLog.i("QuantaNative",
            "[link] long press page=" + getClass().getSimpleName()
                + " item=" + (item == null ? -1 : item.id));
        CharSequence[] options = new CharSequence[]{
            clientString("CopyLink", "Copy Link"),
            clientString("ShareLink", "Share Link")};
        int[] icons = new int[]{drawableId("msg_copy"),
            drawableId("msg_share")};
        boolean shown = QuantaPresets.showGlassSelector(
            getParentActivity(), view, "link", options,
            -1, false, "[link]", icons,
            new java.util.function.IntConsumer() {
                @Override
                public void accept(int value) {
                    if (value == 0) {
                        copySettingLink(link);
                    } else if (value == 1) {
                        shareSettingLink(link);
                    }
                }
            }, new Runnable() {
                @Override
                public void run() {
                    com.quanta.core.QuantaLog.i("QuantaNative",
                        "[link] morph popup cancelled");
                }
            });
        if (shown) {
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[link] morph popup shown");
            QuantaPresets.trackGlassDrag(getParentActivity(), "[link]", view);
            return true;
        }
        com.quanta.core.QuantaLog.w("QuantaNative",
            "[link] morph popup failed, client popup fallback");
        try {
            invokeBaseMethod("showCopyLinkOptions",
                new Class<?>[]{View.class, String.class}, view, link);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNative",
                "[link] client popup fallback failed", t);
        }
        return true;
    }

    private void copySettingLink(String link) {
        com.quanta.core.QuantaLog.i("QuantaNative",
            "[link] copy tapped");
        try {
            Object copied = Class.forName(
                "org.telegram.messenger.AndroidUtilities")
                .getMethod("addToClipboard", CharSequence.class)
                .invoke(null, link);
            if (Boolean.TRUE.equals(copied)) {
                bulletin(clientString("LinkCopied", "Link copied"));
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[link] copy success");
            } else {
                com.quanta.core.QuantaLog.w("QuantaNative",
                    "[link] copy rejected clipboard=false");
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNative",
                "[link] copy failed", t);
        }
    }

    private void shareSettingLink(String link) {
        com.quanta.core.QuantaLog.i("QuantaNative",
            "[link] share tapped");
        try {
            invokeBaseMethod("showShareLinkAlert",
                new Class<?>[]{String.class, int.class, int.class,
                    int.class}, link,
                    clientStringId("SettingLinkToSavedMessages"),
                    clientStringId("SettingLinkToUser"),
                    clientStringId("SettingLinkToChats"));
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[link] share success");
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNative",
                "[link] share failed", t);
        }
    }

    public static class GeneralPage extends QuantaNativeSettings {

        private boolean navExpanded;

        private static final String[] navChildren = {
            "prevent_swipe_while_editing", "prevent_swipe_while_typing",
            "disable_article_viewer_swipe", "prevent_webapp_swipe_down", "disable_topics_swipe"
        };


        private static final String[][] rows = {
            {"h", "security_and_privacy", "Security & Privacy"},
            {"t", "confirm_deeplinks", "Confirm Telegram Deep Links"},
            {"t", "confirm_ayugram_deeplinks", "Confirm AyuGram Deep Links"},
            {"t", "disable_auto_web_login", "Disable Auto Web Login"},
            {"t", "custom_privacy", "Custom Privacy"},
            {"t", "remove_https_from_links", "Remove HTTPS From Links"},
            {"h", "navigation_controls", "Navigation Controls"},
            {"p", "navigation_controls_enabled", "Swipe Gesture Controls"},
            {"c", "prevent_swipe_while_editing", "While Editing"},
            {"c", "prevent_swipe_while_typing", "While Typing"},
            {"c", "disable_article_viewer_swipe", "Article Viewer"},
            {"c", "prevent_webapp_swipe_down", "Webapp Bots"},
            {"c", "disable_topics_swipe", "Topics"},
            {"d", "navigation_controls_info", "This will prevent the Telegram navigation gestures to work from these scenarios."},
            {"h", "quick_access", "Quick Access"},
            {"x", "FabPreview", "fab_action_selector", ""},
            {"s", "fab_action_selector", "FAB Shortcut"},
            {"t", "recent_chats_fragment", "Recent Chats Manager"},
            {"e", "recent_chats_fragment", "recent_chats_info", "Long-press the Chats tab to open recent chats popup."},
            {"t", "enable_account_switcher", "Account Switcher"}
        };


        @Override
        public String getTitle() {
            return QuantaStrings.getString(QuantaStrings.GENERAL, "General");
        }

        private boolean anyNavChild(JSONObject store) {
            for (String child : navChildren) {
                if (store.optBoolean(child, false)) {
                    return true;
                }
            }
            return false;
        }

        private String fabTitleKey(int value) {
            if (value == 1) {
                return "fab_action_quanta_settings";
            }
            if (value == 2) {
                return "fab_action_archived_chats";
            }
            return "fab_action_no_action";
        }

        private String fabFallback(int value) {
            if (value == 1) {
                return "Quanta! Settings";
            }
            if (value == 2) {
                return "Archived Chats";
            }
            return "No action";
        }

        @Override
        protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
            if (fillSearchIfExpanded(items)) {
                return;
            }
            JSONObject store = readStore();
            int toggleId = 100;
            for (String[] row : rows) {
                String type = row[0];
                if (type.equals("h")) {
                    items.add(UItem.asHeader(QuantaStrings.get(row[1], row[2])));
                } else if (type.equals("w")) {
                    items.add(UItem.asShadow(null));
                } else if (type.equals("d")) {
                    items.add(UItem.asShadow(QuantaStrings.get(row[1], row[2])));
                } else if (type.equals("e")) {
                    if (store.optBoolean(row[1], false)) {
                        items.add(UItem.asShadow(QuantaStrings.get(row[2], row[3])));
                    }
                } else if (type.equals("v")) {
                    UItem item = previewItem(row[1], store.optBoolean(row[2], false),
                        !row[3].isEmpty() && store.optBoolean(row[3], false));
                    if (item != null) {
                        items.add(item);
                    }
                } else if (type.equals("x")) {
                    UItem item = previewItemInt(store.optInt(row[2], 0));
                    if (item != null) {
                        items.add(item);
                    }
                } else if (type.equals("s")) {
                    int value = store.optInt(row[1], 0);
                    if (value < 0 || value > 2) {
                        value = 0;
                    }
                    UItem item = UItem.asButton(200, QuantaStrings.getString(QuantaStrings.FAB_SETTINGS_SHORTCUT, row[2]),
                        QuantaStrings.get(fabTitleKey(value), fabFallback(value)));
                    item.setSearchable(this);
                    item.setLinkAlias(toCamelAlias("fabSettingsShortcut"), this);
                    items.add(item);
                } else if (type.equals("p")) {
                    String[] children = navChildren;
                    int enabled = 0;
                    for (String child : children) {
                        if (store.optBoolean(child, false)) {
                            enabled++;
                        }
                    }
                    final UItem[] holder = new UItem[1];
                    UItem item = UItem.asExteraExpandableSwitch(toggleId++,
                        QuantaStrings.getString(
                            QuantaStrings.NAVIGATION_CONTROLS_SWITCH,
                            row[2]),
                        enabled + "/" + children.length,
                        new View.OnClickListener() {
                            @Override
                            public void onClick(View view) {
                                boolean value = !holder[0].checked;
                                JSONObject current = readStore();
                                StringBuilder keys = new StringBuilder();
                                try {
                                    for (String child : children) {
                                        current.put(child, value);
                                        keys.append(child).append(",");
                                    }
                                    current.put(
                                        "navigation_controls_enabled",
                                        value);
                                    keys.append(
                                        "navigation_controls_enabled");
                                } catch (Throwable t) {
                                    com.quanta.core.QuantaLog.e("QuantaNativeSettings", "onClick: caught Throwable", t);
                                }
                                writeStore(current);
                                holder[0].setChecked(value);
                                adapterUpdate();
                                com.quanta.core.QuantaClient.applyToggles(keys.toString(), value);
                            }
                        });
                    holder[0] = item;
                    item.setChecked(enabled > 0);
                    item.setCollapsed(!navExpanded);
                    item.setSearchable(this);
                    item.setLinkAlias(toCamelAlias(row[1]), this);
                    items.add(item);
                } else if (type.equals("c")) {
                    int id = toggleId++;
                    if (navExpanded) {
                        CharSequence title = QuantaStrings.get(row[1], row[2]);
                        UItem item = UItem.asRoundCheckbox(id, title);
                        item.setChecked(store.optBoolean(row[1], false)).pad();
                        item.setSearchable(this);
                        item.setLinkAlias(toCamelAlias(row[1]), this);
                        items.add(item);
                    }
                } else {
                    CharSequence title = QuantaStrings.get(row[1], row[2]);
                    UItem item = UItem.asCheck(toggleId++, title);
                    item.setChecked(store.optBoolean(row[1], false));
                    item.setSearchable(this);
                    item.setLinkAlias(toCamelAlias(row[1]), this);
                    items.add(item);
                }
            }
        }

        private void refreshFor(String key) {
            if (key.equals("fab_action_selector")) {
                refreshPreviewInt(readStore().optInt(key, 0));
            }
        }

        @Override
        protected void onClick(UItem item, View view, int position, float x, float y) {
            if (clickSearchIfExpanded(item)) {
                return;
            }
            if (item.id == 200) {
                int current = readStore().optInt("fab_action_selector", 0);
                if (current < 0 || current > 2) {
                    current = 0;
                }
                CharSequence[] options = new CharSequence[3];
                for (int i = 0; i < 3; i++) {
                    options[i] = QuantaStrings.get(fabTitleKey(i), fabFallback(i));
                }
                java.util.function.IntConsumer listener =
                    new java.util.function.IntConsumer() {
                        @Override
                        public void accept(int value) {
                            JSONObject store = readStore();
                            try {
                                store.put("fab_action_selector", value);
                            } catch (Throwable t) {
                                com.quanta.core.QuantaLog.e("QuantaNativeSettings", "onClick: caught Throwable", t);
                            }
                            writeStore(store);
                            refreshFor("fab_action_selector");
                            com.quanta.core.QuantaClient.applySelector("fab_action_selector", value);
                        }
                    };
                showGlassSelector(view,
                    QuantaStrings.getString(QuantaStrings.FAB_SETTINGS_SHORTCUT, "FAB Shortcut"),
                    options, current, "fab", listener);
                return;
            }
            final String[] row = toggleRow(rows, item.id, "tpc");
            if (row == null) {
                return;
            }
            if (row[0].equals("p")) {
                navExpanded = !navExpanded;
                boolean expanded = navExpanded;
                item.setCollapsed(!expanded);
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[separation] group tap key=" + row[1]
                        + " expanded=" + expanded);
                if (!expandGroupRange(item.id,
                        navChildren.length, expanded)) {
                    adapterUpdate();
                }
                return;
            }
            toggleItem(item, view, new Consumer<Boolean>() {
                @Override
                public void accept(Boolean value) {
                    if (row[0].equals("c")) {
                        applyToggle(row[1], value);
                        JSONObject store = readStore();
                        boolean anyOn = anyNavChild(store);
                        if (store.optBoolean(
                                "navigation_controls_enabled", false)
                                != anyOn) {
                            applyToggle("navigation_controls_enabled",
                                anyOn);
                        }
                    } else {
                        applyToggle(row[1], value);
                    }
                    refreshFor(row[1]);
                }
            });
        }
    }

    public static class AppearancePage extends QuantaNativeSettings {

        private boolean sepExpanded;

        private static final String[] sepChildren = {
            "separate_photos_videos", "separate_voice_video_messages"
        };

        private static final String[][] rows = {
            {"h", "chat_list", "Chat List"},
            {"v", "HideElementsPreview", "hide_bot_open", "hide_birthday_alert"},
            {"t", "hide_bot_open", "hide_bot_open", "Bot 'Open' button in chat list"},
            {"t", "hide_birthday_alert", "hide_birthday_alert", "Hide Birthday Alert"},
            {"t", "enable_select_all_dialogs", "select_all_dialogs_menu", "Select All Chats"},
            {"t", "enable_non_clickable_preview", "non_clickable_preview", "Non-Clickable Chat Preview"},
            {"w"},
            {"t", "remove_from_folders_on_leave", "remove_from_folders_on_leave", "Remove chat from folders on leave"},
            {"t", "enable_remove_from_feed", "enable_remove_from_feed", "Remove from feed"},
            {"e", "enable_remove_from_feed", "enable_remove_from_feed_info", "Adds \"remove\" item to the context menu in feed"},
            {"w"},
            {"b", "hide_folders", "hide_folders", "Hide Folders"},
            {"w"},
            {"h", "action_bar", "Action Bar"},
            {"v", "PluginPresetPreview", "always_show_download_manager", ""},
            {"t", "always_show_download_manager", "always_show_download_manager", "Always Show Download Manager"},
            {"t", "unread_badge_on_back_button", "unread_badge_on_back_button", "Unread Badge on Back Button"},
            {"h", "profile", "Profile"},
            {"v", "ProfilePreview", "enable_contact_status_in_profile", "enable_unify_username_behavior", "hide_phone_number"},
            {"t", "enable_contact_status_in_profile", "contact_status_in_profile", "Mutual Contact in Profile"},
            {"t", "enable_unify_username_behavior", "unify_username_behavior", "Unify Username Behavior"},
            {"t", "hide_phone_number", "hide_phone_number", "Hide Phone Number in Profiles"},
            {"d", "hide_phone_number_info", "This will hide the recipient's phone number from their profile."},
            {"p", "separation", "separation", "Separation"},
            {"c", "separate_photos_videos", "separate_photos_videos", "Separate Photos & Videos"},
            {"c", "separate_voice_video_messages", "separate_voice_video_messages", "Separate Voice & Video Messages"},
        };

        @Override
        public void onResume() {
            super.onResume();
            if (!QuantaNewBadge.isSeen(getParentActivity(),
                    QuantaNewBadge.VOICE_VIDEO)) {
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[separation] voice NEW badge cleared on page open");
                QuantaNewBadge.hideNew(getParentActivity(),
                    QuantaNewBadge.VOICE_VIDEO);
            }
            if (!QuantaNewBadge.isSeen(getParentActivity(),
                    QuantaNewBadge.PHOTOS_VIDEOS)) {
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[separation] photos NEW badge cleared on page open");
                QuantaNewBadge.hideNew(getParentActivity(),
                    QuantaNewBadge.PHOTOS_VIDEOS);
            }
        }

        @Override
        public String getTitle() {
            return QuantaStrings.getString(QuantaStrings.APPEARANCE, "Appearance");
        }

        @Override
        protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
            if (fillSearchIfExpanded(items)) {
                return;
            }
            JSONObject store = readStore();
            int toggleId = 100;
            for (String[] row : rows) {
                String type = row[0];
                if (type.equals("h")) {
                    items.add(UItem.asHeader(QuantaStrings.get(row[1], row[2])));
                } else if (type.equals("w")) {
                    items.add(UItem.asShadow(null));
                } else if (type.equals("v")) {
                    UItem item = previewItem(row[1], store.optBoolean(row[2], false),
                        !row[3].isEmpty() && store.optBoolean(row[3], false),
                        row.length > 4 && store.optBoolean(row[4], false));
                    if (item != null) {
                        items.add(item);
                    }
                } else if (type.equals("b")) {
                    int icon = drawableId("msg_folders");
                    if (icon == 0) {
                        icon = drawableId("msg_archive");
                    }
                    int hidden = collectingSearch ? 0
                        : QuantaHiddenFolders.hiddenCount();
                    String value = hidden > 0 ? String.format(Locale.ROOT,
                        QuantaStrings.get("hide_folders_hidden_count", "%d hidden"),
                        Integer.valueOf(hidden)) : "";
                    CharSequence title = QuantaStrings.get(row[2], row[3]);
                    if (!collectingSearch) {
                        title = QuantaNewBadge.withNew(getParentActivity(),
                            QuantaNewBadge.HIDE_FOLDERS, title);
                    }
                    UItem item = UItem.asButton(300, icon, title, value);
                    item.setSearchable(this);
                    item.setLinkAlias(toCamelAlias(row[1]), this);
                    items.add(item);
                } else if (type.equals("d")) {
                    items.add(UItem.asShadow(QuantaStrings.get(row[1], row[2])));
                } else if (type.equals("e")) {
                    if (store.optBoolean(row[1], false)) {
                        items.add(UItem.asShadow(QuantaStrings.get(row[2], row[3])));
                    }
                } else if (type.equals("p")) {
                    int enabled = 0;
                    for (String child : sepChildren) {
                        if (store.optBoolean(child, false)) {
                            enabled++;
                        }
                    }
                    final UItem[] holder = new UItem[1];
                    UItem item = UItem.asExteraExpandableSwitch(toggleId++,
                        QuantaStrings.get(row[2], row[3]),
                        enabled + "/" + sepChildren.length,
                        new View.OnClickListener() {
                            @Override
                            public void onClick(View view) {
                                boolean value = !holder[0].checked;
                                JSONObject current = readStore();
                                StringBuilder keys = new StringBuilder();
                                try {
                                    for (String child : sepChildren) {
                                        current.put(child, value);
                                        keys.append(child).append(",");
                                    }
                                } catch (Throwable t) {
                                    com.quanta.core.QuantaLog.e("QuantaNativeSettings", "onClick: caught Throwable", t);
                                }
                                writeStore(current);
                                holder[0].setChecked(value);
                                adapterUpdate();
                                com.quanta.core.QuantaClient.applyToggles(keys.toString(), value);
                            }
                        });
                    holder[0] = item;
                    item.setChecked(enabled > 0);
                    item.setCollapsed(!sepExpanded);
                    item.setSearchable(this);
                    item.setLinkAlias(toCamelAlias(row[1]), this);
                    items.add(item);
                } else if (type.equals("c")) {
                    int id = toggleId++;
                    if (sepExpanded) {
                        CharSequence title = QuantaStrings.get(row[2], row[3]);
                        if (!collectingSearch) {
                            int badge = row[1].equals(
                                "separate_photos_videos")
                                ? QuantaNewBadge.PHOTOS_VIDEOS
                                : QuantaNewBadge.VOICE_VIDEO;
                            title = QuantaNewBadge.withNew(
                                getParentActivity(), badge, title);
                        }
                        UItem item = UItem.asRoundCheckbox(id, title);
                        item.setChecked(store.optBoolean(row[1], false)).pad();
                        item.setSearchable(this);
                        item.setLinkAlias(toCamelAlias(row[1]), this);
                        items.add(item);
                    }
                } else {
                    UItem item = UItem.asCheck(toggleId++, QuantaStrings.get(row[2], row[3]));
                    item.setChecked(store.optBoolean(row[1], false));
                    item.setSearchable(this);
                    item.setLinkAlias(toCamelAlias(row[1]), this);
                    items.add(item);
                }
            }
        }

        private void refreshFor(String key) {
            JSONObject store = readStore();
            if (key.equals("hide_bot_open") || key.equals("hide_birthday_alert")) {
                refreshPreview("HideElementsPreview",
                    store.optBoolean("hide_bot_open", false),
                    store.optBoolean("hide_birthday_alert", false));
            } else if (key.equals("always_show_download_manager")) {
                refreshPreview("PluginPresetPreview", store.optBoolean(key, false), false);
            } else if (key.equals("hide_phone_number")
                || key.equals("enable_contact_status_in_profile")
                || key.equals("enable_unify_username_behavior")) {
                refreshPreview("ProfilePreview",
                    store.optBoolean("enable_contact_status_in_profile", false),
                    store.optBoolean("enable_unify_username_behavior", false),
                    store.optBoolean("hide_phone_number", false));
            }
        }

        @Override
        protected void onClick(UItem item, View view, int position, float x, float y) {
            if (clickSearchIfExpanded(item)) {
                return;
            }
            if (item.id == 300) {
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[hiddenfolders] Hide Folders tapped");
                if (!QuantaNewBadge.isSeen(getParentActivity(),
                        QuantaNewBadge.HIDE_FOLDERS)) {
                    com.quanta.core.QuantaLog.i("QuantaNative",
                        "[hiddenfolders] NEW badge cleared");
                }
                QuantaNewBadge.hideNew(getParentActivity(),
                    QuantaNewBadge.HIDE_FOLDERS);
                presentFragment(new HideFoldersPage());
                return;
            }
            final String[] row = toggleRow(rows, item.id, "tpc");
            if (row != null && row[0].equals("p")) {
                sepExpanded = !sepExpanded;
                item.setCollapsed(!sepExpanded);
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[separation] group tap key=" + row[1]
                        + " expanded=" + sepExpanded);
                if (!expandGroupRange(item.id, sepChildren.length,
                        sepExpanded)) {
                    adapterUpdate();
                }
                return;
            }
            if (row == null) {
                return;
            }
            toggleItem(item, view, new Consumer<Boolean>() {
                @Override
                public void accept(Boolean value) {
                    if (row[1].equals("enable_copy_paste_document")
                            && !QuantaNewBadge.isSeen(getParentActivity(),
                                QuantaNewBadge.COPY_PASTE_DOCUMENT)) {
                        com.quanta.core.QuantaLog.i("QuantaNative",
                            "[copy-document] NEW badge cleared on tap");
                        QuantaNewBadge.hideNew(getParentActivity(),
                            QuantaNewBadge.COPY_PASTE_DOCUMENT);
                    }
                    if (row[0].equals("c")) {
                        int badge = row[1].equals(
                            "separate_photos_videos")
                            ? QuantaNewBadge.PHOTOS_VIDEOS
                            : QuantaNewBadge.VOICE_VIDEO;
                        if (!QuantaNewBadge.isSeen(getParentActivity(),
                                badge)) {
                            com.quanta.core.QuantaLog.i("QuantaNative",
                                "[separation] NEW badge cleared on tap"
                                    + " key=" + row[1]);
                            QuantaNewBadge.hideNew(getParentActivity(),
                                badge);
                        }
                    }
                    applyToggle(row[1], value);
                    refreshFor(row[1]);
                }
            });
        }
    }

    public static class PluginEnginePage extends QuantaNativeSettings {

        private static final int[] pillIds = {0, 1, 3, 6, 2};
        private static final String[] pillKeys = {
            "filter_all", "filter_enabled", "filter_recently_updated",
            "filter_quanta", "filter_disabled"
        };
        private static final String[] pillFallbacks = {
            "All", "Enabled", "Recently Updated", "Quanta!", "Disabled"
        };
        private static final String[][] toggleRows = {
            {"201", "pill_remember_last", "Remember last pill"},
            {"202", "pill_hide_empty", "Hide empty pills"},
            {"203", "pill_show_counts", "Show counts"}
        };
        private View previewView;
        private String previewKey;
        private boolean openedLogged;
        private android.animation.ValueAnimator previewScrollAnimator;
        private boolean previewScrollDone;
        private Object previewTabs;
        private HorizontalScrollView previewScroll;
        private LinearLayout previewRow;
        private View previewEdit;
        private View previewPlus;
        private int[] previewOrder = new int[0];
        private int previewSelected = Integer.MIN_VALUE;
        private int pendingPreviewSelection = Integer.MIN_VALUE;
        private int previewRestoreScroll = -1;
        private boolean previewPositionPending;
        private boolean previewInitialPending;
        private boolean previewFitDone;
        private int previewFitWidth;
        private boolean previewCounts = true;
        private android.animation.ValueAnimator previewCountsAnimator;

        private void restorePreviewTabsVisibility(Object tabs, String when) {
            if (tabs instanceof View
                    && ((View) tabs).getVisibility() != View.VISIBLE) {
                ((View) tabs).setVisibility(View.VISIBLE);
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[pluginpills] preview tabs visibility restored " + when);
            }
        }

        @Override
        public String getTitle() {
            return QuantaStrings.get("plugin_engine", "Plugin engine");
        }

        private org.json.JSONArray storedPillArray(JSONObject store, String key) {
            try {
                Object value = store.opt(key);
                if (value instanceof org.json.JSONArray) {
                    return (org.json.JSONArray) value;
                }
                if (value instanceof String && !((String) value).isEmpty()) {
                    return new org.json.JSONArray((String) value);
                }
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaNative",
                    "[pluginpills] stored array failed key=" + key, t);
            }
            return new org.json.JSONArray();
        }

        private ArrayList<Object[]> orderedPillOptions(JSONObject store) {
            java.util.LinkedHashMap<Integer, Object[]> all =
                new java.util.LinkedHashMap<Integer, Object[]>();
            int[] defaults = {0, 3, 6, 1, 2};
            int[] sample = {31, 2, 1, 28, 0};
            for (int i = 0; i < defaults.length; i++) {
                int id = defaults[i];
                int index = 0;
                while (pillIds[index] != id) index++;
                all.put(id, new Object[]{id,
                    QuantaStrings.get(pillKeys[index], pillFallbacks[index]),
                    sample[i]});
            }
            org.json.JSONArray customs = storedPillArray(store, "custom_pills");
            for (int i = 0; i < customs.length(); i++) {
                JSONObject custom = customs.optJSONObject(i);
                if (custom == null || !custom.has("id")
                        || custom.optString("name").isEmpty()) {
                    continue;
                }
                org.json.JSONArray plugins = custom.optJSONArray("plugins");
                all.put(custom.optInt("id"), new Object[]{custom.optInt("id"),
                    custom.optString("name"), plugins == null ? 0 : plugins.length()});
            }
            org.json.JSONArray deleted = storedPillArray(store, "deleted_pills");
            for (int i = 0; i < deleted.length(); i++) {
                all.remove(deleted.optInt(i));
            }
            ArrayList<Object[]> out = new ArrayList<Object[]>();
            org.json.JSONArray order = storedPillArray(store, "pill_order");
            for (int i = 0; i < order.length(); i++) {
                Object[] option = all.remove(order.optInt(i));
                if (option != null) out.add(option);
            }
            out.addAll(all.values());
            if (out.isEmpty()) {
                out.add(new Object[]{0,
                    QuantaStrings.get("filter_all", "All"), 31});
            }
            return out;
        }

        private int pillOptionIndex(ArrayList<Object[]> options, int id) {
            for (int i = 0; i < options.size(); i++) {
                if ((Integer) options.get(i)[0] == id) return i;
            }
            return -1;
        }

        private int effectivePillId(ArrayList<Object[]> options, int id) {
            return pillOptionIndex(options, id) >= 0
                ? id : (Integer) options.get(0)[0];
        }

        private String pillLabel(ArrayList<Object[]> options, int id) {
            int index = pillOptionIndex(options, id);
            return (String) options.get(index >= 0 ? index : 0)[1];
        }

        private String pillOrderLog(ArrayList<Object[]> options) {
            StringBuilder out = new StringBuilder();
            for (Object[] option : options) {
                if (out.length() > 0) out.append(",");
                out.append(option[0]);
            }
            return out.toString();
        }

        @Override
        protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
            if (fillSearchIfExpanded(items)) {
                return;
            }
            if (!collectingSearch && !QuantaNewBadge.isSeen(getParentActivity(),
                    QuantaNewBadge.PLUGIN_ENGINE)) {
                QuantaNewBadge.hideNew(getParentActivity(),
                    QuantaNewBadge.PLUGIN_ENGINE);
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[pluginengine] NEW badge cleared");
            }
            JSONObject store = readStore();
            items.add(UItem.asHeader(QuantaStrings.get(
                "plugin_pills", "Plugin Pills")));
            if (!collectingSearch) {
                View preview = pillPreview(store);
                if (preview != null) {
                    items.add(UItem.asCustom(399, preview));
                }
            }
            ArrayList<Object[]> options = orderedPillOptions(store);
            int defaultId = effectivePillId(options,
                store.optInt("pill_default_filter", 0));
            UItem selector = UItem.asButton(200,
                QuantaStrings.get("pill_open_on", "Open on"),
                pillLabel(options, defaultId));
            selector.setSearchable(this);
            selector.setLinkAlias(toCamelAlias("pill_default_filter"), this);
            items.add(selector);
            for (String[] row : toggleRows) {
                UItem item = UItem.asCheck(Integer.parseInt(row[0]),
                    QuantaStrings.get(row[1], row[2]));
                item.setChecked(store.optBoolean(row[1],
                    row[1].equals("pill_show_counts")));
                item.setSearchable(this);
                item.setLinkAlias(toCamelAlias(row[1]), this);
                items.add(item);
            }
            items.add(UItem.asShadow(null));
            items.add(UItem.asHeader(QuantaStrings.get(
                "plugin_presets", "Plugin Presets")));
            if (!collectingSearch) {
                items.add(UItem.asCustom(398,
                    new PluginPresetPreview(getParentActivity())));
            }
            CharSequence presetTitle = QuantaStrings.get(
                "enable_plugin_presets", "Enable Plugin Presets");
            if (!collectingSearch) {
                presetTitle = QuantaNewBadge.withNew(getParentActivity(),
                    QuantaNewBadge.PLUGIN_PRESETS, presetTitle);
            }
            UItem presetItem = UItem.asCheck(204, presetTitle);
            presetItem.setChecked(QuantaPresets.enabled(getParentActivity()));
            presetItem.setSearchable(this);
            presetItem.setLinkAlias("enablePluginPresets", this);
            items.add(presetItem);
            items.add(UItem.asShadow(null));
            if (!collectingSearch && !openedLogged) {
                openedLogged = true;
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[pluginengine] page opened default=" + defaultId
                        + " order=" + pillOrderLog(options)
                        + " remember=" + store.optBoolean("pill_remember_last", false)
                        + " hideEmpty=" + store.optBoolean("pill_hide_empty", false)
                        + " counts=" + store.optBoolean("pill_show_counts", true));
            }
        }

        private void cancelPreviewScroll(String reason) {
            if (previewCountsAnimator != null) {
                android.animation.ValueAnimator animator = previewCountsAnimator;
                previewCountsAnimator = null;
                animator.cancel();
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[pluginpills] preview counts animation cancelled reason="
                        + reason);
            }
            if (previewScrollAnimator != null) {
                android.animation.ValueAnimator animator = previewScrollAnimator;
                previewScrollAnimator = null;
                animator.cancel();
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[pluginpills] preview scroll cancelled reason=" + reason);
            }
            if (previewTabs != null) {
                try {
                    previewTabs.getClass().getMethod("stopAnimatingIndicator")
                        .invoke(previewTabs);
                } catch (Throwable ignored) {
                    com.quanta.core.QuantaLog.e("QuantaNative",
                        "[pluginpills] preview selection cancel failed", ignored);
                }
            }
        }

        private int previewMaxScroll() {
            if (previewScroll == null || previewRow == null) return 0;
            return Math.max(0, previewRow.getWidth() - previewScroll.getWidth());
        }

        private int previewTargetScroll(int id, boolean fromStart) {
            int max = previewMaxScroll();
            int position = -1;
            for (int i = 0; i < previewOrder.length; i++) {
                if (previewOrder[i] == id) position = i;
            }
            if (position < 0 || previewTabs == null || previewScroll == null
                    || position == previewOrder.length - 1) {
                return max;
            }
            try {
                Class<?> cls = previewTabs.getClass();
                java.lang.reflect.Field xField = cls.getDeclaredField("positionToX");
                java.lang.reflect.Field widthField =
                    cls.getDeclaredField("positionToWidth");
                java.lang.reflect.Field addField =
                    cls.getDeclaredField("additionalTabWidth");
                xField.setAccessible(true);
                widthField.setAccessible(true);
                addField.setAccessible(true);
                android.util.SparseIntArray xs =
                    (android.util.SparseIntArray) xField.get(previewTabs);
                android.util.SparseIntArray widths =
                    (android.util.SparseIntArray) widthField.get(previewTabs);
                float add = addField.getInt(previewTabs) / 2f;
                int margin = dp(getParentActivity(), 12);
                float left = ((View) previewTabs).getLeft() + xs.get(position, 0)
                    - dp(getParentActivity(), 0.5f) - add;
                float right = left + widths.get(position, 0)
                    + dp(getParentActivity(), 25) + add * 2;
                int current = fromStart ? 0 : previewScroll.getScrollX();
                int visible = previewScroll.getWidth();
                int target = current;
                if (left < current + margin) {
                    target = Math.round(left - margin);
                } else if (right > current + visible - margin) {
                    target = Math.round(right - visible + margin);
                }
                return Math.max(0, Math.min(max, target));
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaNative",
                    "[pluginpills] preview target failed id=" + id, t);
                return position == previewOrder.length - 1 ? max : 0;
            }
        }

        private boolean previewEditPlusVisible(int scrollX) {
            if (previewScroll == null || previewEdit == null || previewPlus == null) {
                return false;
            }
            return previewEdit.getLeft() >= scrollX
                && previewPlus.getRight() <= scrollX + previewScroll.getWidth();
        }

        private void animatePreviewSelection(int id, String reason) {
            if (previewTabs == null || previewScroll == null) {
                pendingPreviewSelection = id;
                return;
            }
            int position = -1;
            for (int i = 0; i < previewOrder.length; i++) {
                if (previewOrder[i] == id) position = i;
            }
            if (position < 0) {
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[pluginpills] preview selection skipped missing id=" + id);
                return;
            }
            cancelPreviewScroll("new-selection");
            int fromId = previewSelected;
            previewSelected = id;
            pendingPreviewSelection = Integer.MIN_VALUE;
            int fromScroll = previewScroll.getScrollX();
            int target = previewTargetScroll(id, false);
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[pluginpills] preview selection start from=" + fromId
                    + " to=" + id + " scroll=" + fromScroll + "->" + target
                    + " reason=" + reason);
            try {
                Object tab = previewTabs.getClass()
                    .getMethod("getTab", int.class).invoke(previewTabs, position);
                previewTabs.getClass()
                    .getMethod("scrollToTab", tab.getClass(), int.class)
                    .invoke(previewTabs, tab, position);
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaNative",
                    "[pluginpills] preview selection animate failed id=" + id, t);
                try {
                    previewTabs.getClass()
                        .getMethod("selectTabWithId", int.class, float.class)
                        .invoke(previewTabs, id, 1.0f);
                } catch (Throwable ignored) {
                    com.quanta.core.QuantaLog.e("QuantaNative",
                        "[pluginpills] preview selection fallback failed", ignored);
                }
            }
            restorePreviewTabsVisibility(previewTabs, "after selectTab");
            animatePreviewScroll(previewScroll, fromScroll, target, () ->
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[pluginpills] preview selection finished id=" + id
                        + " scroll=" + previewScroll.getScrollX()));
        }

        private void handlePreviewPosition() {
            if (previewScroll == null || previewRow == null
                    || previewScroll.getWidth() <= 0 || previewRow.getWidth() <= 0
                    || (previewFitWidth > 0 && previewTabs instanceof View
                        && ((View) previewTabs).getWidth() != previewFitWidth)) {
                return;
            }
            previewPositionPending = false;
            if (previewInitialPending) {
                previewInitialPending = false;
                int target = previewTargetScroll(previewSelected, true);
                previewScroll.scrollTo(target, 0);
                boolean visible = previewEditPlusVisible(target);
                int max = previewMaxScroll();
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[pluginpills] preview intro decision selected="
                        + previewSelected + " initialScroll=" + target
                        + " max=" + max + " editPlusVisible=" + visible);
                if (previewScrollDone || visible || max <= target) {
                    String reason = previewScrollDone ? "already-done"
                        : visible ? "edit-plus-visible" : "no-scroll-needed";
                    previewScrollDone = true;
                    com.quanta.core.QuantaLog.i("QuantaNative",
                        "[pluginpills] preview intro skipped reason=" + reason);
                    return;
                }
                previewScrollDone = true;
                QuantaClient.postViewDelayed(previewScroll, () -> {
                    if (!previewScroll.isAttachedToWindow()) {
                        com.quanta.core.QuantaLog.i("QuantaNative",
                            "[pluginpills] preview intro skipped reason=detached");
                        return;
                    }
                    com.quanta.core.QuantaLog.i("QuantaNative",
                        "[pluginpills] preview intro start from=" + target
                            + " to=" + max);
                    animatePreviewScroll(previewScroll, target, max, () ->
                        animatePreviewScroll(previewScroll, max, target, () ->
                            com.quanta.core.QuantaLog.i("QuantaNative",
                                "[pluginpills] preview intro finished scroll="
                                    + previewScroll.getScrollX())));
                }, 250);
                return;
            }
            if (previewRestoreScroll >= 0) {
                previewScroll.scrollTo(Math.min(previewRestoreScroll,
                    previewMaxScroll()), 0);
                previewRestoreScroll = -1;
            }
            if (pendingPreviewSelection != Integer.MIN_VALUE) {
                animatePreviewSelection(pendingPreviewSelection, "settings");
            }
        }

        private void animatePreviewScroll(HorizontalScrollView scroll,
                int from, int to, Runnable done) {
            if (from == to) {
                done.run();
                return;
            }
            android.animation.ValueAnimator animator =
                QuantaClient.valueAnimatorInt(from, to);
            previewScrollAnimator = animator;
            int distance = Math.abs(to - from);
            animator.setDuration(Math.max(380,
                Math.min(750, distance * 2L)));
            animator.setInterpolator(
                org.telegram.ui.Components.CubicBezierInterpolator.EASE_OUT_QUINT);
            animator.addUpdateListener(animation ->
                scroll.scrollTo((Integer) animation.getAnimatedValue(), 0));
            animator.addListener(new android.animation.AnimatorListenerAdapter() {
                private boolean cancelled;

                @Override
                public void onAnimationCancel(
                        android.animation.Animator animation) {
                    cancelled = true;
                }

                @Override
                public void onAnimationEnd(
                        android.animation.Animator animation) {
                    if (previewScrollAnimator == animator) {
                        previewScrollAnimator = null;
                    }
                    if (!cancelled) done.run();
                }
            });
            animator.start();
        }

        private TextView previewAction(String text) {
            TextView pill = new TextView(getParentActivity());
            pill.setText(text);
            pill.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            pill.setTypeface(org.telegram.messenger.AndroidUtilities.bold());
            pill.setGravity(Gravity.CENTER);
            pill.setPadding(dp(getParentActivity(), 12.5f), 0,
                dp(getParentActivity(), 12.5f), 0);
            pill.setTextColor(themeColor("key_actionBarTabUnactiveText"));
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(getParentActivity(), 18));
            bg.setColor(themeColor("key_windowBackgroundWhite"));
            bg.setStroke(dp(getParentActivity(), 1), themeColor("key_divider"));
            pill.setBackground(bg);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                dp(getParentActivity(), 36));
            lp.setMargins(dp(getParentActivity(), 4), 0,
                dp(getParentActivity(), 4), 0);
            pill.setLayoutParams(lp);
            return pill;
        }

        private void animatePreviewCounts(boolean show) {
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[pluginpills] preview counts animation start show=" + show
                    + " selected=" + previewSelected);
            if (previewTabs == null || previewScroll == null
                    || previewRow == null) {
                previewCounts = show;
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[pluginpills] preview counts animation deferred");
                return;
            }
            cancelPreviewScroll("counts-retarget");
            View tabs = (View) previewTabs;
            int fromWidth = tabs.getWidth();
            if (fromWidth <= 0 && tabs.getLayoutParams() != null) {
                fromWidth = tabs.getLayoutParams().width;
            }
            int fromScroll = previewScroll.getScrollX();
            int rowWidth = previewRow.getWidth();
            previewCounts = show;
            try {
                for (int id : previewOrder) {
                    previewTabs.getClass().getMethod("notifyTabCounterChanged",
                        int.class).invoke(previewTabs, id);
                }
                previewTabs.getClass().getMethod("checkTabsCounter")
                    .invoke(previewTabs);
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaNative",
                    "[pluginpills] preview counts notify failed", t);
            }
            final int startWidth = fromWidth;
            QuantaClient.postView(tabs, () -> {
                try {
                    Class<?> cls = previewTabs.getClass();
                    java.lang.reflect.Field allField =
                        cls.getDeclaredField("allTabsWidth");
                    java.lang.reflect.Field padField =
                        cls.getDeclaredField("listViewPaddingH");
                    allField.setAccessible(true);
                    padField.setAccessible(true);
                    int target = allField.getInt(previewTabs)
                        + padField.getInt(previewTabs) * 2;
                    previewFitWidth = target;
                    int maxScroll = Math.max(0, rowWidth + target - startWidth
                        - previewScroll.getWidth());
                    int position = -1;
                    for (int i = 0; i < previewOrder.length; i++) {
                        if (previewOrder[i] == previewSelected) position = i;
                    }
                    int endScroll = position == previewOrder.length - 1
                        ? maxScroll : Math.min(fromScroll, maxScroll);
                    com.quanta.core.QuantaLog.i("QuantaNative",
                        "[pluginpills] preview counts animation bar show=" + show
                            + " width=" + startWidth + "->" + target
                            + " scroll=" + fromScroll + "->" + endScroll);
                    android.animation.ValueAnimator animator =
                        QuantaClient.valueAnimator(0f, 1f);
                    previewCountsAnimator = animator;
                    animator.setDuration(350);
                    animator.setInterpolator(
                        org.telegram.ui.Components.CubicBezierInterpolator
                            .EASE_OUT_QUINT);
                    animator.addUpdateListener(animation -> {
                        if (!tabs.isAttachedToWindow()) {
                            animation.cancel();
                            return;
                        }
                        float fraction = (Float) animation.getAnimatedValue();
                        LinearLayout.LayoutParams lp =
                            (LinearLayout.LayoutParams) tabs.getLayoutParams();
                        lp.width = Math.round(startWidth
                            + (target - startWidth) * fraction);
                        tabs.setLayoutParams(lp);
                        previewScroll.scrollTo(Math.round(fromScroll
                            + (endScroll - fromScroll) * fraction), 0);
                    });
                    animator.addListener(
                        new android.animation.AnimatorListenerAdapter() {
                            private boolean cancelled;

                            @Override
                            public void onAnimationCancel(
                                    android.animation.Animator animation) {
                                cancelled = true;
                                com.quanta.core.QuantaLog.i("QuantaNative",
                                    "[pluginpills] preview counts animation "
                                        + "cancelled show=" + show);
                            }

                            @Override
                            public void onAnimationEnd(
                                    android.animation.Animator animation) {
                                if (previewCountsAnimator == animator) {
                                    previewCountsAnimator = null;
                                }
                                if (!cancelled) {
                                    com.quanta.core.QuantaLog.i("QuantaNative",
                                        "[pluginpills] preview counts animation "
                                            + "finished show=" + show
                                            + " scroll="
                                            + previewScroll.getScrollX());
                                }
                            }
                        });
                    animator.start();
                } catch (Throwable t) {
                    previewCountsAnimator = null;
                    com.quanta.core.QuantaLog.e("QuantaNative",
                        "[pluginpills] preview counts animation failed", t);
                }
            });
        }

        private View pillPreview(JSONObject store) {
            boolean remember = store.optBoolean("pill_remember_last", false);
            boolean hideEmpty = store.optBoolean("pill_hide_empty", false);
            boolean counts = store.optBoolean("pill_show_counts", true);
            ArrayList<Object[]> allOptions = orderedPillOptions(store);
            int defaultId = effectivePillId(allOptions,
                store.optInt("pill_default_filter", 0));
            int lastId = effectivePillId(allOptions,
                store.optInt("pill_last_filter", 0));
            int opening = remember ? lastId : defaultId;
            ArrayList<Object[]> visible = new ArrayList<Object[]>();
            for (Object[] option : allOptions) {
                int id = (Integer) option[0];
                if (hideEmpty && id != 0 && id != opening && id != defaultId
                        && id != lastId && (Integer) option[2] == 0) {
                    continue;
                }
                visible.add(option);
            }
            StringBuilder keyBuilder = new StringBuilder();
            for (Object[] option : visible) {
                keyBuilder.append(option[0]).append(":").append(option[1])
                    .append(":").append(option[2]).append("|");
            }
            String key = keyBuilder + "|" + previewKeySuffixOnce();
            if (previewView != null && key.equals(previewKey)) {
                restorePreviewTabsVisibility(previewTabs, "cached");
                if (pendingPreviewSelection != Integer.MIN_VALUE) {
                    int target = pendingPreviewSelection;
                    pendingPreviewSelection = Integer.MIN_VALUE;
                    QuantaClient.postView(previewScroll, () ->
                        animatePreviewSelection(target, "settings"));
                }
                return previewView;
            }
            int previousSelected = previewSelected;
            if (previewScroll != null) {
                previewRestoreScroll = previewScroll.getScrollX();
            }
            cancelPreviewScroll("settings");
            previewCounts = counts;
            try {
                Context context = getParentActivity();
                FrameLayout root = new FrameLayout(context);
                root.setMinimumHeight(dp(context, 74));
                HorizontalScrollView scroll = new HorizontalScrollView(context);
                scroll.setHorizontalScrollBarEnabled(false);
                scroll.setClipToPadding(false);
                LinearLayout row = new LinearLayout(context);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(0, dp(context, 4), 0, dp(context, 4));
                scroll.addView(row, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT));
                FrameLayout.LayoutParams scrollLp = new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
                scrollLp.leftMargin = dp(context, 12);
                scrollLp.rightMargin = dp(context, 12);
                root.addView(scroll, scrollLp);
                View divider = new View(context);
                divider.setBackgroundColor(themeColor("key_divider"));
                FrameLayout.LayoutParams dividerLp = new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, 1, Gravity.BOTTOM);
                root.addView(divider, dividerLp);

                Class<?> tabsClass = Class.forName(
                    "org.telegram.ui.Components.FilterTabsView");
                Class<?> rpClass = Class.forName(
                    "org.telegram.ui.ActionBar.Theme$ResourcesProvider");
                Object tabs = tabsClass.getConstructor(Context.class, rpClass)
                    .newInstance(context, null);
                restorePreviewTabsVisibility(tabs, "after create");
                final java.util.Map<Integer, Integer> sample =
                    new java.util.HashMap<Integer, Integer>();
                for (Object[] option : visible) {
                    sample.put((Integer) option[0], (Integer) option[2]);
                }
                Class<?> delegateClass = Class.forName(
                    "org.telegram.ui.Components.FilterTabsView$FilterTabsViewDelegate");
                Object delegate = Proxy.newProxyInstance(
                    delegateClass.getClassLoader(),
                    new Class<?>[]{delegateClass},
                    (proxy, method, args) -> {
                        String name = method.getName();
                        if (name.equals("equals")) return proxy == args[0];
                        if (name.equals("hashCode")) {
                            return System.identityHashCode(proxy);
                        }
                        if (name.equals("toString")) return "PluginPillsPreview";
                        if (name.equals("getTabCounter")) {
                            return previewCounts
                                ? sample.getOrDefault((Integer) args[0], 0) : 0;
                        }
                        if (name.equals("canPerformActions")
                                || name.equals("didSelectTab")
                                || name.equals("isTabMenuVisible")) {
                            return false;
                        }
                        return com.quanta.core.QuantaClient.proxyDefault(method);
                    });
                tabsClass.getMethod("setDelegate", delegateClass)
                    .invoke(tabs, delegate);
                try {
                    Class<?> modeClass = Class.forName(
                        "com.exteragram.messenger.TabIconsMode");
                    tabsClass.getMethod("setForcedTabIcons", modeClass).invoke(tabs,
                        modeClass.getField("TITLES_ONLY").get(null));
                } catch (Throwable ignored) {
                    com.quanta.core.QuantaLog.e("QuantaNative",
                        "[pluginpills] preview titles-only failed", ignored);
                }
                tabsClass.getMethod("setColors", int.class, int.class, int.class,
                        int.class, int.class)
                    .invoke(tabs,
                        Theme.class.getField("key_actionBarTabLine").getInt(null),
                        Theme.class.getField("key_actionBarTabActiveText").getInt(null),
                        Theme.class.getField("key_actionBarTabUnactiveText").getInt(null),
                        Theme.class.getField("key_actionBarTabSelector").getInt(null),
                        Theme.class.getField("key_actionBarDefault").getInt(null));
                try {
                    tabsClass.getMethod("setFillWidth", boolean.class)
                        .invoke(tabs, true);
                    com.quanta.core.QuantaLog.i("QuantaNative",
                        "[pluginpills] preview fillWidth applied");
                } catch (Throwable t) {
                    try {
                        java.lang.reflect.Field fillField =
                            tabsClass.getDeclaredField("fillWidth");
                        fillField.setAccessible(true);
                        fillField.setBoolean(tabs, true);
                        com.quanta.core.QuantaLog.i("QuantaNative",
                            "[pluginpills] preview fillWidth field applied");
                    } catch (Throwable t2) {
                        com.quanta.core.QuantaLog.e("QuantaNative",
                            "[pluginpills] preview fillWidth failed", t2);
                    }
                }
                GradientDrawable bg = new GradientDrawable();
                bg.setCornerRadius(dp(context, 18));
                bg.setColor(themeColor("key_windowBackgroundWhite"));
                bg.setStroke(dp(context, 1), themeColor("key_divider"));
                android.graphics.drawable.LayerDrawable insetBg =
                    new android.graphics.drawable.LayerDrawable(
                        new android.graphics.drawable.Drawable[]{bg});
                insetBg.setLayerInset(0, dp(context, 6.666f),
                    dp(context, 6.666f), dp(context, 6.666f),
                    dp(context, 6.666f));
                ((View) tabs).setBackground(insetBg);
                ((View) tabs).setPadding(0, dp(context, 7), 0, dp(context, 7));
                previewOrder = new int[visible.size()];
                for (int i = 0; i < visible.size(); i++) {
                    Object[] option = visible.get(i);
                    int id = (Integer) option[0];
                    previewOrder[i] = id;
                    tabsClass.getMethod("addTab", int.class, int.class,
                            CharSequence.class, String.class, boolean.class,
                            boolean.class, boolean.class)
                        .invoke(tabs, id, id, (String) option[1], null, false,
                            false, false);
                }
                tabsClass.getMethod("finishAddingTabs", boolean.class)
                    .invoke(tabs, false);
                int initialSelected = previousSelected;
                boolean previousVisible = false;
                for (int id : previewOrder) {
                    if (id == initialSelected) previousVisible = true;
                }
                if (!previousVisible) initialSelected = opening;
                previewSelected = initialSelected;
                if (pendingPreviewSelection == Integer.MIN_VALUE
                        && previousSelected != Integer.MIN_VALUE
                        && opening != initialSelected) {
                    pendingPreviewSelection = opening;
                }
                tabsClass.getMethod("selectTabWithId", int.class, float.class)
                    .invoke(tabs, initialSelected, 1.0f);
                restorePreviewTabsVisibility(tabs, "after selectTab");
                LinearLayout.LayoutParams tabsLp = new LinearLayout.LayoutParams(
                    dp(context, 430), dp(context, 50));
                tabsLp.rightMargin = dp(context, 4);
                row.addView((View) tabs, tabsLp);
                View edit = previewAction(
                    QuantaStrings.get("filter_edit", "Edit"));
                View plus = previewAction("+");
                row.addView(edit);
                row.addView(plus);
                previewTabs = tabs;
                previewScroll = scroll;
                previewRow = row;
                previewEdit = edit;
                previewPlus = plus;
                previewPositionPending = true;
                previewFitDone = false;
                previewFitWidth = 0;
                previewInitialPending = previousSelected == Integer.MIN_VALUE;
                row.addOnLayoutChangeListener(
                    (view, left, top, right, bottom,
                            oldLeft, oldTop, oldRight, oldBottom) -> {
                        if (previewPositionPending && previewFitDone
                                && previewRow == row) {
                            handlePreviewPosition();
                        }
                    });
                QuantaClient.postView((View) tabs, () -> {
                    try {
                        java.lang.reflect.Field allField =
                            tabsClass.getDeclaredField("allTabsWidth");
                        allField.setAccessible(true);
                        java.lang.reflect.Field padField =
                            tabsClass.getDeclaredField("listViewPaddingH");
                        padField.setAccessible(true);
                        int width = allField.getInt(tabs)
                            + padField.getInt(tabs) * 2;
                        if (width > 0) {
                            previewFitWidth = width;
                            LinearLayout.LayoutParams lp =
                                (LinearLayout.LayoutParams)
                                    ((View) tabs).getLayoutParams();
                            lp.width = width;
                            ((View) tabs).setLayoutParams(lp);
                        }
                    } catch (Throwable t) {
                        com.quanta.core.QuantaLog.e("QuantaNative",
                            "[pluginpills] preview fit failed", t);
                    } finally {
                        if (previewRow == row) {
                            previewFitDone = true;
                            if (previewPositionPending) {
                                QuantaClient.postView(row, this::handlePreviewPosition);
                            }
                        }
                    }
                });
                scroll.setOnTouchListener((view, event) -> {
                    if (event.getActionMasked()
                            == android.view.MotionEvent.ACTION_DOWN) {
                        previewScrollDone = true;
                        cancelPreviewScroll("touch");
                    }
                    return false;
                });
                root.addOnAttachStateChangeListener(
                    new View.OnAttachStateChangeListener() {
                        @Override
                        public void onViewAttachedToWindow(View view) {
                        }

                        @Override
                        public void onViewDetachedFromWindow(View view) {
                            cancelPreviewScroll("detach");
                        }
                    });
                previewView = root;
                previewKey = key;
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[pluginpills] preview built selected=" + previewSelected
                        + " opening=" + opening
                        + " order=" + pillOrderLog(visible)
                        + " hideEmpty=" + hideEmpty + " counts=" + counts
                        + " bgInsetDp=6.666 selectorGapDp=4.333");
                return root;
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaNative",
                    "[pluginpills] preview failed", t);
                return null;
            }
        }

        @Override
        protected void onClick(UItem item, View view, int position, float x, float y) {
            if (clickSearchIfExpanded(item)) {
                return;
            }
            cancelPreviewScroll("settings");
            if (item.id == 200) {
                ArrayList<Object[]> pillOptions =
                    orderedPillOptions(readStore());
                int currentId = effectivePillId(pillOptions,
                    readStore().optInt("pill_default_filter", 0));
                int current = pillOptionIndex(pillOptions, currentId);
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[pluginpills] open-on tapped current=" + currentId
                        + " order=" + pillOrderLog(pillOptions));
                CharSequence[] options = new CharSequence[pillOptions.size()];
                for (int i = 0; i < pillOptions.size(); i++) {
                    options[i] = (String) pillOptions.get(i)[1];
                }
                java.util.function.IntConsumer listener =
                    new java.util.function.IntConsumer() {
                        @Override
                        public void accept(int value) {
                            int id = (Integer) pillOptions.get(value)[0];
                            pendingPreviewSelection = id;
                            JSONObject store = readStore();
                            try {
                                store.put("pill_default_filter", id);
                            } catch (Throwable t) {
                                com.quanta.core.QuantaLog.e("QuantaNative",
                                    "[pluginpills] open-on store failed", t);
                            }
                            writeStore(store);
                            com.quanta.core.QuantaLog.i("QuantaNative",
                                "[pluginpills] open-on changed value=" + id);
                            com.quanta.core.QuantaClient.applySelector(
                                "pill_default_filter", id);
                            adapterUpdate();
                        }
                    };
                if (showGlassSelector(view,
                        QuantaStrings.get("pill_open_on", "Open on"),
                        options, current, "pill-open-on", listener)) {
                    com.quanta.core.QuantaLog.i("QuantaNative",
                        "[pluginpills] open-on selector shown order="
                            + pillOrderLog(pillOptions)
                            + " current=" + currentId);
                }
                return;
            }
            if (item.id == 204) {
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[presets] plugin engine switch tapped current="
                        + QuantaPresets.enabled(getParentActivity()));
                if (!QuantaNewBadge.isSeen(getParentActivity(),
                        QuantaNewBadge.PLUGIN_PRESETS)) {
                    com.quanta.core.QuantaLog.i("QuantaNative",
                        "[presets] NEW badge cleared source=plugin-engine");
                }
                QuantaNewBadge.hideNew(getParentActivity(),
                    QuantaNewBadge.PLUGIN_PRESETS);
                toggleItem(item, view, new Consumer<Boolean>() {
                    @Override
                    public void accept(Boolean value) {
                        try {
                            QuantaPresets.setEnabled(getParentActivity(),
                                value.booleanValue());
                            com.quanta.core.QuantaLog.i("QuantaNative",
                                "[presets] plugin engine switch applied enabled="
                                    + value);
                        } catch (Throwable t) {
                            com.quanta.core.QuantaLog.e("QuantaNative",
                                "[presets] plugin engine switch failed", t);
                        }
                    }
                });
                return;
            }
            for (String[] row : toggleRows) {
                if (item.id != Integer.parseInt(row[0])) {
                    continue;
                }
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[pluginpills] toggle tapped key=" + row[1]
                        + " current=" + item.checked);
                toggleItem(item, view, new Consumer<Boolean>() {
                    @Override
                    public void accept(Boolean value) {
                        if (row[1].equals("pill_remember_last")) {
                            JSONObject store = readStore();
                            ArrayList<Object[]> pillOptions =
                                orderedPillOptions(store);
                            pendingPreviewSelection = effectivePillId(
                                pillOptions, value
                                    ? store.optInt("pill_last_filter", 0)
                                    : store.optInt("pill_default_filter", 0));
                        }
                        applyToggle(row[1], value);
                        com.quanta.core.QuantaLog.i("QuantaNative",
                            "[pluginpills] toggle changed key=" + row[1]
                                + " value=" + value);
                        if (row[1].equals("pill_show_counts")) {
                            animatePreviewCounts(value);
                        }
                        QuantaClient.postView(view, () -> adapterUpdate());
                    }
                });
                return;
            }
        }
    }

    public static class HideFoldersPage extends QuantaNativeSettings
            implements NotificationCenter.NotificationCenterDelegate {

        private static final Pattern EMOJI_PATTERN = Pattern.compile(
            "[\uD83C-\uDBFF\uDC00-\uDFFF\u2600-\u27BF\uFE0F\u200D]");
        private static final Pattern SPACE_PATTERN = Pattern.compile("\\s+");
        private static java.lang.reflect.Field emoticonField;
        private static boolean emoticonFieldMiss;
        private static java.lang.reflect.Constructor<?> previewConstructor;
        private static boolean previewMiss;
        private static java.lang.reflect.Method fullscreenItemMethod;
        private static boolean fullscreenItemMiss;
        private String shownAccount;
        private String previewKey;
        private View previewCell;
        private View emptyView;
        private String emptyViewKey;
        private ActionBarMenuItem resetItem;
        private boolean emptyFolders;
        private boolean emptyLogged;
        private int observerAccount = -1;
        private boolean openedLogged;
        private final ArrayList<org.telegram.messenger.MessagesController.DialogFilter> shown =
            new ArrayList<org.telegram.messenger.MessagesController.DialogFilter>();

        @Override
        public String getTitle() {
            return QuantaStrings.get("hide_folders", "Hide Folders");
        }

        private void syncResetItem() {
            if (resetItem == null) {
                return;
            }
            boolean empty = shownAccount == null
                ? !hasCustomFolders(QuantaHiddenFolders.folders())
                : emptyFolders;
            resetItem.setVisibility(empty ? View.GONE : View.VISIBLE);
            if (empty) {
                return;
            }
            boolean enabled = QuantaHiddenFolders.hiddenCount() > 0;
            resetItem.setEnabled(enabled);
            resetItem.setAlpha(enabled ? 1f : 0.35f);
        }

        private boolean hasCustomFolders(
                ArrayList<org.telegram.messenger.MessagesController.DialogFilter>
                    folders) {
            for (int i = 0; i < folders.size(); i++) {
                if (!folders.get(i).isDefault()) {
                    return true;
                }
            }
            return false;
        }

        private void openChatFolders() {
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[hiddenfolders] create tapped");
            try {
                BaseFragment fragment = (BaseFragment) Class.forName(
                    "org.telegram.ui.FiltersSetupActivity")
                    .getDeclaredConstructor().newInstance();
                if (!presentFragment(fragment)) {
                    com.quanta.core.QuantaLog.e("QuantaNative",
                        "[hiddenfolders] create failed: client fragment not presented");
                    bulletin(QuantaStrings.get("hide_folders_create_failed",
                        "Couldn't open Chat Folders"));
                    return;
                }
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[hiddenfolders] create opened FiltersSetupActivity");
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaNative",
                    "[hiddenfolders] create failed", t);
                bulletin(QuantaStrings.get("hide_folders_create_failed",
                    "Couldn't open Chat Folders"));
            }
        }

        private UItem emptyItem() {
            Context context = getParentActivity();
            String text = QuantaStrings.get("hide_folders_empty",
                "You don't have any folders to hide, create one to continue!");
            String buttonText = QuantaStrings.get("hide_folders_create", "Create");
            String key = shownAccount + "|" + Theme.isCurrentThemeDark() + "|"
                + Theme.isCurrentThemeMonet() + "|"
                + themeColor("key_windowBackgroundWhiteGrayText") + "|"
                + themeColor("key_featuredStickers_addButton") + "|"
                + text + "|" + buttonText;
            if (emptyView == null || !key.equals(emptyViewKey)) {
                if (emptyView != null && emptyView.getParent() instanceof ViewGroup) {
                    ((ViewGroup) emptyView.getParent()).removeView(emptyView);
                }
                LinearLayout empty = new LinearLayout(context);
                empty.setOrientation(LinearLayout.VERTICAL);
                empty.setGravity(Gravity.CENTER);
                empty.setPadding(dp(context, 32), dp(context, 24),
                    dp(context, 32), dp(context, 24));
                TextView message = new TextView(context);
                message.setText(text);
                message.setGravity(Gravity.CENTER);
                message.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
                message.setTextColor(
                    themeColor("key_windowBackgroundWhiteGrayText"));
                empty.addView(message, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
                TextView button = new TextView(context);
                button.setText(buttonText);
                button.setGravity(Gravity.CENTER);
                button.setSingleLine(true);
                button.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
                button.setTextColor(
                    themeColor("key_featuredStickers_buttonText"));
                button.setBackground(Theme.createSimpleSelectorRoundRectDrawable(
                    dp(context, 24),
                    themeColor("key_featuredStickers_addButton"),
                    themeColor("key_featuredStickers_addButtonPressed")));
                button.setClickable(true);
                button.setFocusable(true);
                button.setContentDescription(buttonText);
                button.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
                        openChatFolders();
                    }
                });
                LinearLayout.LayoutParams buttonParams =
                    new LinearLayout.LayoutParams(dp(context, 132),
                        dp(context, 48));
                buttonParams.gravity = Gravity.CENTER_HORIZONTAL;
                buttonParams.topMargin = dp(context, 20);
                empty.addView(button, buttonParams);
                emptyView = empty;
                emptyViewKey = key;
            }
            try {
                if (fullscreenItemMethod == null && !fullscreenItemMiss) {
                    fullscreenItemMethod = UItem.class.getMethod(
                        "asFullscreenCustom", View.class, int.class,
                        boolean.class);
                }
                if (fullscreenItemMethod != null) {
                    UItem item = (UItem) fullscreenItemMethod.invoke(
                        null, emptyView, 0, true);
                    item.id = 398;
                    item.transparent = true;
                    return item;
                }
            } catch (Throwable t) {
                fullscreenItemMiss = true;
                com.quanta.core.QuantaLog.e("QuantaNative",
                    "[hiddenfolders] empty fullscreen item failed", t);
            }
            UItem item = UItem.asCustomShadow(emptyView, 560);
            item.id = 398;
            item.transparent = true;
            return item;
        }

        private void resetHiddenFolders() {
            int hidden = QuantaHiddenFolders.hiddenCount();
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[hiddenfolders] reset tapped hidden=" + hidden);
            if (hidden == 0) {
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[hiddenfolders] reset rejected: no hidden folders");
                syncResetItem();
                return;
            }
            if (!QuantaHiddenFolders.resetHidden()) {
                com.quanta.core.QuantaLog.e("QuantaNative",
                    "[hiddenfolders] reset failed hidden=" + hidden);
                syncResetItem();
                return;
            }
            adapterUpdate();
            syncResetItem();
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[hiddenfolders] reset success shown=" + hidden
                    + " preview=" + (previewCell != null));
        }

        @Override
        protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
            if (fillSearchIfExpanded(items)) {
                return;
            }
            if (!collectingSearch && !QuantaNewBadge.isSeen(getParentActivity(),
                    QuantaNewBadge.HIDE_FOLDERS)) {
                QuantaNewBadge.hideNew(getParentActivity(),
                    QuantaNewBadge.HIDE_FOLDERS);
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[hiddenfolders] NEW badge cleared");
            }
            shown.clear();
            shownAccount = QuantaHiddenFolders.accountSignature();
            shown.addAll(QuantaHiddenFolders.folders());
            emptyFolders = !hasCustomFolders(shown);
            if (emptyFolders) {
                if (previewCell != null) {
                    if (previewCell.getParent() instanceof ViewGroup) {
                        ((ViewGroup) previewCell.getParent())
                            .removeView(previewCell);
                    }
                    previewCell = null;
                    previewKey = null;
                }
                if (!collectingSearch) {
                    items.add(emptyItem());
                }
                if (!emptyLogged) {
                    emptyLogged = true;
                    com.quanta.core.QuantaLog.i("QuantaNative",
                        "[hiddenfolders] page opened empty folders="
                            + shown.size());
                }
                syncResetItem();
                return;
            }
            emptyLogged = false;
            View preview = collectingSearch ? null : folderPreview();
            if (preview != null) {
                UItem previewItem = UItem.asCustom(399, preview);
                previewItem.transparent = true;
                items.add(previewItem);
            }
            if (!collectingSearch) {
                items.add(UItem.asHeader(QuantaStrings.get(
                    "hide_folders", "Hide Folders")));
            }
            int hiddenCount = 0;
            for (int i = 0; i < shown.size(); i++) {
                org.telegram.messenger.MessagesController.DialogFilter filter =
                    shown.get(i);
                boolean hidden = QuantaHiddenFolders.isHidden(filter);
                if (hidden) {
                    hiddenCount++;
                }
                String name = filter.isDefault()
                    ? QuantaStrings.getString(QuantaStrings.ALL_CHATS, "All Chats")
                    : filter.name;
                String emoticon = null;
                try {
                    if (emoticonField == null && !emoticonFieldMiss) {
                        emoticonField = filter.getClass().getField("emoticon");
                    }
                    Object value = emoticonField == null ? null
                        : emoticonField.get(filter);
                    emoticon = value == null ? null : String.valueOf(value);
                } catch (Throwable ignored) {
                    emoticonFieldMiss = true;
                }
                String title = name == null ? "" : name;
                if (emoticon != null && !emoticon.isEmpty()) {
                    title = title.replace(emoticon, "");
                }
                title = SPACE_PATTERN.matcher(
                    EMOJI_PATTERN.matcher(title).replaceAll(""))
                    .replaceAll(" ").trim();
                if (title.isEmpty()) {
                    title = name;
                }
                items.add(UItem.asCustom(400 + i, folderRow(title, hidden)));
            }
            syncResetItem();
            if (!openedLogged) {
                openedLogged = true;
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[hiddenfolders] page opened folders=" + shown.size()
                        + " hidden=" + hiddenCount);
            }
        }

        private View folderPreview() {
            String text = QuantaStrings.get("hide_folders_hint",
                "Hide folders you don't need and quickly switch between "
                    + "the ones you use.");
            String key = text + "|" + Theme.isCurrentThemeDark();
            if (previewCell != null && !key.equals(previewKey)) {
                if (previewCell.getParent() instanceof ViewGroup) {
                    ((ViewGroup) previewCell.getParent())
                        .removeView(previewCell);
                }
                previewCell = null;
                previewKey = null;
            }
            if (previewCell != null || previewMiss) {
                return previewCell;
            }
            try {
                Context context = getParentActivity();
                int resId = context.getResources().getIdentifier(
                    "filters", "raw", context.getPackageName());
                if (resId == 0) {
                    throw new IllegalStateException(
                        "client raw/filters lottie missing");
                }
                if (previewConstructor == null) {
                    previewConstructor = Class.forName(
                        "org.telegram.ui.FiltersSetupActivity$HintInnerCell")
                        .getConstructor(Context.class, int.class,
                            CharSequence.class);
                }
                previewCell = (View) previewConstructor.newInstance(
                    context, resId, text);
                previewCell.setBackground(null);
                previewKey = key;
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[hiddenfolders] preview shown lottie=filters"
                        + " component=HintInnerCell transparent=true");
            } catch (Throwable t) {
                previewMiss = true;
                previewCell = null;
                com.quanta.core.QuantaLog.e("QuantaNative",
                    "[hiddenfolders] preview lottie failed", t);
            }
            return previewCell;
        }

        private View folderRow(String title, boolean hidden) {
            Context context = getParentActivity();
            FrameLayout cell = new FrameLayout(context);
            cell.setMinimumHeight(dp(context, 50));
            cell.setBackground(Theme.getSelectorDrawable(true));
            cell.setAlpha(hidden ? 0.45f : 1f);
            cell.setContentDescription(title + " "
                + QuantaStrings.get(hidden ? "folder_hidden" : "folder_visible",
                    hidden ? "Hidden" : "Visible"));
            TextView text = new TextView(context);
            text.setText(title);
            text.setLines(1);
            text.setEllipsize(android.text.TextUtils.TruncateAt.END);
            text.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
            text.setTextColor(themeColor("key_windowBackgroundWhiteBlackText"));
            FrameLayout.LayoutParams textParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.START | Gravity.CENTER_VERTICAL);
            textParams.leftMargin = dp(context, 21);
            textParams.rightMargin = dp(context, 96);
            cell.addView(text, textParams);
            TextView state = new TextView(context);
            state.setText(QuantaStrings.get(hidden ? "folder_hidden" : "folder_visible",
                hidden ? "Hidden" : "Visible"));
            state.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            state.setTextColor(themeColor(hidden
                ? "key_windowBackgroundWhiteGrayText"
                : "key_windowBackgroundWhiteBlueText4"));
            FrameLayout.LayoutParams stateParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.END | Gravity.CENTER_VERTICAL);
            stateParams.rightMargin = dp(context, 21);
            cell.addView(state, stateParams);
            return cell;
        }

        @Override
        public void onResume() {
            super.onResume();
            int account = UserConfig.selectedAccount;
            if (observerAccount != account) {
                if (observerAccount >= 0) {
                    NotificationCenter.getInstance(observerAccount)
                        .removeObserver(this,
                            NotificationCenter.dialogFiltersUpdated);
                }
                observerAccount = account;
                NotificationCenter.getInstance(account).addObserver(this,
                    NotificationCenter.dialogFiltersUpdated);
            }
            if (shownAccount != null && !shownAccount.equals(
                    QuantaHiddenFolders.accountSignature())) {
                adapterUpdate();
            }
        }

        @Override
        public void didReceivedNotification(int id, int account,
                Object... args) {
            if (id != NotificationCenter.dialogFiltersUpdated
                    || account != UserConfig.selectedAccount
                    || shownAccount == null) {
                return;
            }
            boolean empty = !hasCustomFolders(QuantaHiddenFolders.folders());
            if (empty != emptyFolders) {
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[hiddenfolders] folders updated empty=" + empty);
                adapterUpdate();
            }
        }

        @Override
        public void onFragmentDestroy() {
            if (observerAccount >= 0) {
                NotificationCenter.getInstance(observerAccount)
                    .removeObserver(this,
                        NotificationCenter.dialogFiltersUpdated);
                observerAccount = -1;
            }
            shown.clear();
            previewCell = null;
            previewKey = null;
            emptyView = null;
            emptyViewKey = null;
            resetItem = null;
            super.onFragmentDestroy();
        }

        @Override
        protected void onClick(UItem item, View view, int position, float x, float y) {
            if (clickSearchIfExpanded(item)) {
                return;
            }
            int index = item.id - 400;
            if (index < 0 || index >= shown.size()) {
                return;
            }
            final org.telegram.messenger.MessagesController.DialogFilter filter =
                shown.get(index);
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[hiddenfolders] folder tapped id="
                    + (filter.isDefault() ? 0 : filter.id)
                    + " default=" + filter.isDefault());
            boolean ok = QuantaHiddenFolders.setHidden(
                filter.id, filter.isDefault(),
                !QuantaHiddenFolders.isHidden(filter));
            if (!ok) {
                bulletin(QuantaStrings.get("hide_folders_last_visible",
                    "At least one folder must stay visible"));
            }
            adapterUpdate();
            if (ok) {
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[hiddenfolders] hidden updated hidden="
                        + QuantaHiddenFolders.hiddenCount());
            }
        }
    }

    public static class ChatsPage extends QuantaNativeSettings {

        private final boolean[] expanded = new boolean[3];
        private boolean audioDeferPending;

        @Override
        public void onResume() {
            super.onResume();
            if (!QuantaNewBadge.isSeen(getParentActivity(),
                    QuantaNewBadge.COPY_PASTE_DOCUMENT)) {
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[copy-document] NEW badge cleared on page open");
                QuantaNewBadge.hideNew(getParentActivity(),
                    QuantaNewBadge.COPY_PASTE_DOCUMENT);
            }
        }
        private View savedChatCell;
        private String savedChatKey;
        private android.media.MediaPlayer soundPreviewPlayer;
        private int soundInId;

        private static final String[][] groups = {
            {"star_reaction_hide_menu", "star_reaction_hide_cells"},
            {"confirm_stickers", "confirm_voice", "confirm_commands", "confirm_round_video",
                "confirm_video_file", "confirm_photo", "confirm_document", "confirm_gif",
                "confirm_forward", "confirm_join_chat", "confirm_external_links"},
            {"dont_auto_play_next_voice", "dont_auto_play_next_video"}
        };

        private static final String[] parentKeys = {
            "hide_star_reaction", "enable_confirmation_settings", "dont_auto_play_enabled"
        };

        private static final String[][][] selectorOptions = {
            {{"default", "Default"}, {"forward_sheet_classic", "classic only"},
                {"forward_sheet_share_alert", "Share Alert"}},
            {{"sound_disable", "Disable"}, {"sound_default", "Default"}, {"sound_ios", "iOS"}}
        };

        private static final String[][] rows = {
            {"h", "input_field", "Input Field"},
            {"v", "InputFieldPreview", "hide_bot_button", "always_visible_schedule_button"},
            {"t", "hide_bot_button", "hide_bot_button", "Hide Bot Button in Input Field"},
            {"t", "typing_instead_sticker", "typing_instead_sticker", "Typing Instead of Choosing Sticker"},
            {"t", "always_visible_schedule_button", "always_visible_schedule_button", "Always Visible Schedule Button"},
            {"t", "disable_emoji_suggestions", "disable_emoji_suggestions", "Disable Emoji Suggestions"},
            {"w"},
            {"b", "selection_menu", "selection_menu", "Selection Menu"},
            {"b", "context_menu", "context_menu", "Context Menu"},
            {"b", "pinned_reactions", "pinned_reactions", "Pinned Reactions"},
            {"b", "pinned_emojis", "pinned_emojis", "Pinned Emojis"},
            {"w"},
            {"h", "message_reactions", "Message Reactions"},
            {"v", "ReactionPreview", "star_reaction_hide_menu", "star_reaction_hide_cells"},
            {"p", "hide_star_reaction", "hide_star_reaction", "Hide Star Reaction", "0"},
            {"c", "star_reaction_hide_menu", "item_reaction_menu", "Reaction Menu", "0"},
            {"c", "star_reaction_hide_cells", "item_message_cells", "Message Cells", "0"},
            {"h", "forwarding", "Forwarding"},
            {"t", "send_comments_after_forward", "send_comments_after_forward", "Send Comments After Forward"},
            {"t", "enable_no_quote_forward", "enable_no_quote_forward", "Enable No-Quote Forward"},
            {"t", "enable_forward_button_modes", "enable_forward_button_modes", "Forward Button Modes"},
            {"s", "forward_sheet_behaviour", "forward_sheet_behaviour", "Forward Sheet Behaviour", "0", "0"},
            {"h", "sending", "Sending"},
            {"p", "enable_confirmation_settings", "enable_confirmation_settings", "Confirmation Settings", "1"},
            {"c", "confirm_stickers", "item_stickers", "Stickers", "1"},
            {"c", "confirm_voice", "item_voice_messages", "Voice Messages", "1"},
            {"c", "confirm_commands", "item_bot_commands", "Bot Commands", "1"},
            {"c", "confirm_round_video", "item_video_messages", "Video Messages", "1"},
            {"c", "confirm_video_file", "item_video_files", "Video Files", "1"},
            {"c", "confirm_photo", "item_photos", "Photos", "1"},
            {"c", "confirm_document", "item_documents", "Documents", "1"},
            {"c", "confirm_gif", "item_gifs", "GIFs", "1"},
            {"c", "confirm_forward", "item_forward", "Forward", "1"},
            {"c", "confirm_join_chat", "item_join_chat", "Join Chat", "1"},
            {"c", "confirm_external_links", "item_external_links", "External Links", "1"},
            {"t", "enable_edit_file_name", "enable_edit_file_name", "Edit File Name"},
            {"t", "enable_message_preview_enhancement", "message_preview_send_button", "Share media from link preview"},
            {"t", "enable_sender_select_enhancement", "sender_select_improvements", "Send-as menu improvements"},
            {"d", "sender_select_subtext", "Show personal account in \"send message as\" menu where you are the owner of the group"},
            {"h", "messages", "Messages"},
            {"t", "enable_reply_private_chat", "enable_reply_private_chat", "Enable Reply in Private Chat"},
            {"t", "enable_copy_paste_document", "enable_copy_paste_document", "Copy & Paste Document"},
            {"d", "copy_paste_document_info", "Copy a document or media, then paste it into your text message. Long-press Paste to choose from the last 5 copied items, kept for 1 hour."},
            {"t", "enable_delete_with_duration", "enable_delete_with_duration", "Delete with Duration Selection"},
            {"e", "enable_delete_with_duration", "delete_with_duration_info", "Adds duration selection when banning/restricting users after deleting their messages."},
            {"t", "enable_custom_saved_messages", "enable_custom_saved_messages", "Custom Saved Messages"},
            {"b", "custom_saved_chat", "select_chat", "Select Chat"},
            {"t", "enable_select_all_media", "enable_select_all_media", "Select All Media Button"},
            {"h", "media_playback", "Media Playback"},
            {"a", "AudioPreview", "enable_adaptive_audio_length", ""},
            {"t", "enable_adaptive_audio_length", "enable_adaptive_audio_length", "Adaptive Audio Message Length"},
            {"p", "dont_auto_play_enabled", "dont_auto_play_enabled", "Don't Auto Play Next", "2"},
            {"c", "dont_auto_play_next_voice", "dont_auto_play_voice", "Voice Messages", "2"},
            {"c", "dont_auto_play_next_video", "dont_auto_play_video", "Video Messages", "2"},
            {"d", "dont_auto_play_info", "Prevents automatic playback of the next voice or video message in a chat, giving you control over when media plays."},
            {"t", "enable_sleep_timer", "sleep_timer", "Music Sleep Timer"},
            {"t", "enable_music_speed_control", "enable_music_speed_control", "Music Speed Control"},
            {"e", "enable_music_speed_control", "music_speed_control_info", "Enable playback speed control for all music files regardless of duration."},
            {"h", "general", "General"},
            {"t", "enable_goto_message", "enable_goto_message", "Search by Message ID"},
            {"t", "hide_via_bot", "hide_via_bot", "Hide 'Via Bot' caption"},
            {"t", "enable_gif_spoiler", "enable_gif_spoiler", "GIF Spoiler"},
            {"t", "expand_collapsed_quotes", "expand_collapsed_quotes", "Expand Collapsed Quotes"},
            {"t", "enable_search_by_user_id", "search_by_user_id", "Search by User ID"},
            {"t", "enable_bookmark_chat", "enable_bookmark_chat", "Bookmark Chat"},
            {"t", "disable_link_preview", "disable_link_preview", "Disable Link Preview"},
            {"x", "disable_link_preview_exclude_pattern", "disable_link_preview_pattern_hint", "Regex pattern to exclude"},
            {"d", "disable_link_preview_info", "You can exclude links that match the regex pattern. Use regex101.com to check your pattern"},
            {"t", "enable_share_sheet_folders", "add_folders_to_share_sheet", "Folders in direct share sheet"},
            {"t", "enable_join_request_direct_profile", "join_request_direct_profile", "Direct profile from join requests"},
            {"d", "join_request_direct_profile_info", "Opens the user's profile directly when tapping a join request."},
            {"r", "in_chat_vibration", "in_chat_vibration", "In-Chat Vibration"},
            {"s", "notification_sound", "notification_sound", "Sound Type", "1", "1"}
        };

        @Override
        public String getTitle() {
            return QuantaStrings.getString(QuantaStrings.CHATS, "Chats");
        }


        private void stopSoundPreview() {
            android.media.MediaPlayer player = soundPreviewPlayer;
            soundPreviewPlayer = null;
            if (player != null) {
                try {
                    if (player.isPlaying()) {
                        player.stop();
                    }
                } catch (Throwable ignored) {
                }
                player.release();
            }
        }

        private void previewSoundType(final int value) {
            String name = value == 0 ? "Disable" : value == 2 ? "iOS" : "Default";
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[sound] preview tapped type=" + name);
            stopSoundPreview();
            if (value == 0) {
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[sound] preview silent type=Disable");
                return;
            }
            try {
                Context context = getParentActivity();
                if (context == null) {
                    throw new IllegalStateException("context missing");
                }
                final android.media.MediaPlayer player =
                    new android.media.MediaPlayer();
                soundPreviewPlayer = player;
                player.setAudioStreamType(
                    android.media.AudioManager.STREAM_SYSTEM);
                if (value == 2) {
                    String base = com.quanta.core.QuantaClient.filesDir;
                    File sound = base == null || base.length() == 0 ? null
                        : new File(base, "quanta/assets/custom_received.mp3");
                    boolean exists = sound != null && sound.exists();
                    com.quanta.core.QuantaLog.i("QuantaNative",
                        "[sound] preview iOS path="
                            + (sound == null ? "null" : sound.getAbsolutePath())
                            + " exists=" + exists);
                    if (!exists) {
                        com.quanta.core.QuantaLog.w("QuantaNative",
                            "[sound] preview failed type=iOS file missing");
                        stopSoundPreview();
                        return;
                    }
                    player.setDataSource(sound.getAbsolutePath());
                } else {
                    if (soundInId == 0) {
                        soundInId = Class.forName(
                            "org.telegram.messenger.R$raw")
                            .getField("sound_in").getInt(null);
                    }
                    android.content.res.AssetFileDescriptor descriptor =
                        context.getResources().openRawResourceFd(soundInId);
                    if (descriptor == null) {
                        throw new IllegalStateException("sound_in missing");
                    }
                    try {
                        player.setDataSource(descriptor.getFileDescriptor(),
                            descriptor.getStartOffset(),
                            descriptor.getLength());
                    } finally {
                        descriptor.close();
                    }
                }
                player.setOnPreparedListener(prepared -> {
                    if (soundPreviewPlayer != prepared) return;
                    try {
                        prepared.start();
                        com.quanta.core.QuantaLog.i("QuantaNative",
                            "[sound] preview started type=" + name);
                    } catch (Throwable t) {
                        com.quanta.core.QuantaLog.e("QuantaNative",
                            "[sound] preview failed type=" + name, t);
                        stopSoundPreview();
                    }
                });
                player.setOnCompletionListener(completed -> {
                    if (soundPreviewPlayer == completed) stopSoundPreview();
                });
                player.setOnErrorListener((failed, what, extra) -> {
                    com.quanta.core.QuantaLog.e("QuantaNative",
                        "[sound] preview failed type=" + name
                            + " what=" + what + " extra=" + extra);
                    if (soundPreviewPlayer == failed) stopSoundPreview();
                    return true;
                });
                player.prepareAsync();
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaNative",
                    "[sound] preview failed type=" + name, t);
                stopSoundPreview();
            }
        }

        @Override
        public void onFragmentDestroy() {
            stopSoundPreview();
            super.onFragmentDestroy();
        }

        private final android.os.Handler vibrationHandler =
            new android.os.Handler(android.os.Looper.getMainLooper());
        private Runnable vibrationCommit;
        private int vibrationPending = -1;
        private long vibrationPreviewAt;

        private void onVibrationDrag(int value) {
            vibrationPending = Math.max(0, Math.min(100, value));
            long now = android.os.SystemClock.elapsedRealtime();
            if (vibrationPending > 0 && now - vibrationPreviewAt >= 250) {
                vibrationPreviewAt = now;
                com.quanta.core.QuantaClient.previewVibration(vibrationPending);
            }
            if (vibrationCommit != null) {
                QuantaClient.removeCallbacks(vibrationHandler, vibrationCommit);
            }
            vibrationCommit = new Runnable() {
                @Override
                public void run() {
                    int percent = vibrationPending;
                    try {
                        JSONObject store = readStore();
                        store.put("in_chat_vibration", percent);
                        store.put("in_chat_vibration_percent_v1", true);
                        writeStore(store);
                        com.quanta.core.QuantaLog.i("QuantaNative",
                            "[vibration] drag end strength=" + percent + "%");
                        com.quanta.core.QuantaClient.applySelector(
                            "in_chat_vibration", percent);
                    } catch (Throwable t) {
                        com.quanta.core.QuantaLog.e("QuantaNative",
                            "[vibration] save failed strength=" + percent + "%", t);
                    }
                }
            };
            QuantaClient.postDelayed(vibrationHandler, vibrationCommit, 450);
        }

        private UItem vibrationItem(JSONObject store) {
            int value = Math.max(0, Math.min(100,
                store.optInt("in_chat_vibration", 0)));
            CharSequence title = QuantaStrings.get(
                "in_chat_vibration", "In-Chat Vibration");
            if (collectingSearch || getParentActivity() == null) {
                com.quanta.core.QuantaLog.d("QuantaNative",
                    "[vibration] search placeholder, no view built");
                UItem placeholder = UItem.asButton(203, title, value + "%");
                placeholder.setSearchable(this);
                placeholder.setLinkAlias("inChatVibration", this);
                return placeholder;
            }
            try {
                Class<?> sliderClass = Class.forName(
                    "com.exteragram.messenger.preferences.components.SliderCell");
                Class<?> dataClass = Class.forName(
                    "com.exteragram.messenger.preferences.components.SliderCell$Data");
                Class<?> changedClass = Class.forName(
                    "com.exteragram.messenger.preferences.components.SliderCell$OnValueChanged");
                Object changed = java.lang.reflect.Proxy.newProxyInstance(
                    sliderClass.getClassLoader(), new Class<?>[]{changedClass},
                    new java.lang.reflect.InvocationHandler() {
                        @Override
                        public Object invoke(Object proxy, java.lang.reflect.Method method,
                                Object[] args) {
                            Object objectResult = com.quanta.core.QuantaClient.proxyObjectMethod(proxy, method, args);
                            if (objectResult != com.quanta.core.QuantaClient.proxyUnhandled) return objectResult;
                            if ("onChanged".equals(method.getName()) && args != null
                                    && args.length == 1) {
                                onVibrationDrag(Math.round(
                                    ((Number) args[0]).floatValue()));
                            }
                            return com.quanta.core.QuantaClient.proxyDefault(method);
                        }
                    });
                Object data = dataClass.getMethod("continuous", String.class,
                    CharSequence.class, float.class, float.class, float.class,
                    CharSequence.class, CharSequence.class, changedClass)
                    .invoke(null, "in_chat_vibration", title, 0f, 100f,
                        (float) value, QuantaStrings.get("vibration_off", "Off"),
                        QuantaStrings.get("vibration_high", "High"), changed);
                UItem item = (UItem) sliderClass.getMethod("of", int.class, dataClass)
                    .invoke(null, 203, data);
                item.setSearchable(this);
                item.setLinkAlias("inChatVibration", this);
                return item;
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.w("QuantaNative",
                    "[vibration] SliderCell unavailable, using fallback: " + t);
            }
            try {
                Class<?> callbackReturn = Class.forName(
                    "org.telegram.messenger.Utilities$CallbackReturn");
                Class<?> callback = Class.forName(
                    "org.telegram.messenger.Utilities$Callback");
                Object format = java.lang.reflect.Proxy.newProxyInstance(
                    UItem.class.getClassLoader(), new Class<?>[]{callbackReturn},
                    new java.lang.reflect.InvocationHandler() {
                        @Override
                        public Object invoke(Object proxy, java.lang.reflect.Method method,
                                Object[] args) {
                            Object objectResult = com.quanta.core.QuantaClient.proxyObjectMethod(proxy, method, args);
                            if (objectResult != com.quanta.core.QuantaClient.proxyUnhandled) return objectResult;
                            int percent = args == null || args.length == 0 ? 0
                                : ((Number) args[0]).intValue();
                            return percent == 0 ? QuantaStrings.get("vibration_off", "Off")
                                : percent == 50 ? QuantaStrings.get("vibration_medium", "Medium")
                                : percent == 100 ? QuantaStrings.get("vibration_high", "High")
                                : percent + "%";
                        }
                    });
                Object chose = java.lang.reflect.Proxy.newProxyInstance(
                    UItem.class.getClassLoader(), new Class<?>[]{callback},
                    new java.lang.reflect.InvocationHandler() {
                        @Override
                        public Object invoke(Object proxy, java.lang.reflect.Method method,
                                Object[] args) {
                            Object objectResult = com.quanta.core.QuantaClient.proxyObjectMethod(proxy, method, args);
                            if (objectResult != com.quanta.core.QuantaClient.proxyUnhandled) return objectResult;
                            if (args != null && args.length == 1) {
                                onVibrationDrag(((Number) args[0]).intValue());
                            }
                            return com.quanta.core.QuantaClient.proxyDefault(method);
                        }
                    });
                UItem item = (UItem) UItem.class.getMethod("asIntSlideView",
                    int.class, int.class, int.class, int.class,
                    callbackReturn, callback)
                    .invoke(null, 1, 0, value, 100, format, chose);
                item.id = 203;
                item.text = title;
                item.setSearchable(this);
                item.setLinkAlias("inChatVibration", this);
                return item;
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaNative",
                    "[vibration] fallback slider failed", t);
                return UItem.asButton(203, title, value + "%");
            }
        }

        private UItem editItem(JSONObject store) {
            if (collectingSearch || getParentActivity() == null) {
                com.quanta.core.QuantaLog.d("QuantaNative",
                    "[editrow] search placeholder, no view built");
                UItem placeholder = UItem.asButton(302, QuantaStrings.getString(
                    QuantaStrings.DISABLE_LINK_PREVIEW_PATTERN_HINT,
                    "Regex pattern to exclude"), "");
                placeholder.setSearchable(this);
                placeholder.setLinkAlias(
                    toCamelAlias("disableLinkPreviewExcludePattern"), this);
                return placeholder;
            }
            try {
                Class<?> cellClass = Class.forName("org.telegram.ui.Cells.EditTextSettingsCell");
                Object cell = cellClass.getConstructor(Context.class).newInstance(getParentActivity());
                cellClass.getMethod("setTextAndHint", String.class, String.class, boolean.class)
                    .invoke(cell, store.optString("disable_link_preview_exclude_pattern", ""),
                        QuantaStrings.getString(QuantaStrings.DISABLE_LINK_PREVIEW_PATTERN_HINT, "Regex pattern to exclude"), false);
                Object textView = cellClass.getMethod("getTextView").invoke(cell);
                textView.getClass().getMethod("addTextChangedListener", android.text.TextWatcher.class)
                    .invoke(textView, new android.text.TextWatcher() {
                        @Override
                        public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                        }

                        @Override
                        public void onTextChanged(CharSequence s, int start, int before, int count) {
                        }

                        @Override
                        public void afterTextChanged(android.text.Editable s) {
                            final String value = s.toString();
                            QuantaConfig.load(getParentActivity());
                            QuantaConfig.set("disable_link_preview_exclude_pattern", value);
                            if (regexRunnable != null) {
                                QuantaClient.removeCallbacks(regexHandler, regexRunnable);
                            }
                            regexRunnable = new Runnable() {
                                @Override
                                public void run() {
                                    com.quanta.core.QuantaClient.applyText(
                                        "disable_link_preview_exclude_pattern", value);
                                }
                            };
                            QuantaClient.postDelayed(regexHandler, regexRunnable, 400);
                        }
                    });
                UItem item = UItem.asCustom(302, (View) cell);
                item.setSearchable(this);
                item.setLinkAlias(toCamelAlias("disableLinkPreviewExcludePattern"), this);
                return item;
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaNative", "edit row failed", t);
                return null;
            }
        }

        private UItem savedChatItem(JSONObject store) {
            if (collectingSearch) {
                String name = store.optString("custom_saved_chat_name", "");
                long did = store.optLong("custom_saved_chat_id", 0);
                return UItem.asButton(301,
                    name.isEmpty() || name.equals(String.valueOf(did))
                        ? QuantaStrings.getString(QuantaStrings.SELECT_CHAT, "Select Chat") : name, "");
            }
            String cacheKey = store.optLong("custom_saved_chat_id", 0) + "|"
                + store.optString("custom_saved_chat_name", "") + "|" + previewKeySuffixOnce();
            if (savedChatCell != null && cacheKey.equals(savedChatKey)) {
                UItem cached = UItem.asCustom(301, savedChatCell);
                cached.setSearchable(this);
                return cached;
            }
            try {
                Context context = getParentActivity();
                android.widget.FrameLayout cell = new android.widget.FrameLayout(context);
                cell.setMinimumHeight(dp(context, 56));
                try {
                    cell.setBackground(Theme.getSelectorDrawable(true));
                } catch (Throwable ignored) {
                    com.quanta.core.QuantaLog.e("QuantaNativeSettings", "savedChatItem: caught Throwable", ignored);
                }
                Class<?> imageViewClass = Class.forName("org.telegram.ui.Components.BackupImageView");
                View imageView = (View) imageViewClass.getConstructor(Context.class)
                    .newInstance(context);
                imageViewClass.getMethod("setRoundRadius", int.class)
                    .invoke(imageView, dp(context, 21));
                android.widget.FrameLayout.LayoutParams imageParams =
                    new android.widget.FrameLayout.LayoutParams(dp(context, 42), dp(context, 42),
                        Gravity.START | Gravity.CENTER_VERTICAL);
                imageParams.leftMargin = dp(context, 16);
                cell.addView(imageView, imageParams);
                TextView title = new TextView(context);
                title.setLines(1);
                title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
                title.setTextColor(themeColor("key_windowBackgroundWhiteBlackText"));
                title.setEllipsize(android.text.TextUtils.TruncateAt.END);
                android.widget.FrameLayout.LayoutParams titleParams =
                    new android.widget.FrameLayout.LayoutParams(
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                        android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                        Gravity.START | Gravity.CENTER_VERTICAL);
                titleParams.leftMargin = dp(context, 70);
                titleParams.rightMargin = dp(context, 16);
                cell.addView(title, titleParams);
                Class<?> avatarClass = Class.forName("org.telegram.ui.Components.AvatarDrawable");
                Object avatar = avatarClass.getConstructor().newInstance();
                avatarClass.getMethod("setScaleSize", float.class).invoke(avatar, 0.8f);
                long did = store.optLong("custom_saved_chat_id", 0);
                String name = store.optString("custom_saved_chat_name", "");
                int account = 0;
                try {
                    account = UserConfig.selectedAccount;
                } catch (Throwable ignored) {
                    com.quanta.core.QuantaLog.e("QuantaNativeSettings", "savedChatItem: caught Throwable", ignored);
                }
                Class<?> controllerClass = Class.forName("org.telegram.messenger.MessagesController");
                Object controller = controllerClass.getMethod("getInstance", int.class)
                    .invoke(null, account);
                Class<?> imageLocationClass = Class.forName("org.telegram.messenger.ImageLocation");
                int typeSmall = imageLocationClass.getField("TYPE_SMALL").getInt(null);
                boolean shown = false;
                if (did != 0) {
                    Class<?> dialogObjectClass = Class.forName("org.telegram.messenger.DialogObject");
                    boolean isUser = (Boolean) dialogObjectClass
                        .getMethod("isUserDialog", long.class).invoke(null, did);
                    if (isUser) {
                        Object user = controllerClass.getMethod("getUser", Long.class)
                            .invoke(controller, did);
                        if (user != null) {
                            avatarClass.getMethod("setInfo", Class.forName("org.telegram.tlgen.TLGen_User")).invoke(avatar, user);
                            Object location = imageLocationClass
                                .getMethod("getForUser", Class.forName("org.telegram.tlgen.TLGen_User"), int.class)
                                .invoke(null, user, typeSmall);
                            imageViewClass.getMethod("setImage", imageLocationClass, String.class,
                                android.graphics.drawable.Drawable.class, Object.class)
                                .invoke(imageView, location, "50_50", avatar, user);
                            shown = true;
                            if (name.isEmpty() || name.equals("None") || name.equals(String.valueOf(did))) {
                                name = String.valueOf(Class.forName(
                                    "org.telegram.messenger.UserObject")
                                    .getMethod("getUserName", Class.forName("org.telegram.tlgen.TLGen_User"))
                                    .invoke(null, user));
                            }
                        }
                    } else {
                        Object chat = controllerClass.getMethod("getChat", Long.class)
                            .invoke(controller, -did);
                        if (chat != null) {
                            avatarClass.getMethod("setInfo", Class.forName("org.telegram.tlgen.TLGen_Chat")).invoke(avatar, chat);
                            Object location = imageLocationClass
                                .getMethod("getForChat", Class.forName("org.telegram.tlgen.TLGen_Chat"), int.class)
                                .invoke(null, chat, typeSmall);
                            imageViewClass.getMethod("setImage", imageLocationClass, String.class,
                                android.graphics.drawable.Drawable.class, Object.class)
                                .invoke(imageView, location, "50_50", avatar, chat);
                            shown = true;
                            if (name.isEmpty() || name.equals("None") || name.equals(String.valueOf(did))) {
                                name = String.valueOf(chat.getClass().getField("title").get(chat));
                            }
                        }
                    }
                } else {
                    long clientId = UserConfig.getInstance(account)
                        .getClientUserId();
                    Object me = controllerClass.getMethod("getUser", Long.class)
                        .invoke(controller, clientId);
                    if (me != null) {
                        avatarClass.getMethod("setInfo", Class.forName("org.telegram.tlgen.TLGen_User")).invoke(avatar, me);
                        Object location = imageLocationClass
                            .getMethod("getForUser", Class.forName("org.telegram.tlgen.TLGen_User"), int.class)
                            .invoke(null, me, typeSmall);
                        imageViewClass.getMethod("setImage", imageLocationClass, String.class,
                            android.graphics.drawable.Drawable.class, Object.class)
                            .invoke(imageView, location, "50_50", avatar, me);
                        shown = true;
                        name = String.valueOf(Class.forName("org.telegram.messenger.UserObject")
                            .getMethod("getUserName", Class.forName("org.telegram.tlgen.TLGen_User")).invoke(null, me));
                    }
                }
                if (did != 0 && !name.isEmpty() && !name.equals("None")
                        && !name.equals(String.valueOf(did))) {
                    QuantaConfig.load(context);
                    if (!name.equals(QuantaConfig.getString("custom_saved_chat_name", ""))) {
                        QuantaConfig.set("custom_saved_chat_name", name);
                        pythonCallback("nativeSavedChatChanged", did, name);
                    }
                }
                if (!shown) {
                    imageViewClass.getMethod("setImageDrawable",
                        android.graphics.drawable.Drawable.class).invoke(imageView, avatar);
                }
                title.setText(name.isEmpty() || name.equals("None")
                    || name.equals(String.valueOf(did))
                    ? QuantaStrings.getString(QuantaStrings.SELECT_CHAT, "Select Chat") : name);
                savedChatCell = cell;
                savedChatKey = cacheKey;
                UItem item = UItem.asCustom(301, cell);
                item.setSearchable(this);
                return item;
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaNative", "saved chat row failed", t);
                String name = store.optString("custom_saved_chat_name", "");
                long did = store.optLong("custom_saved_chat_id", 0);
                return UItem.asButton(301,
                    name.isEmpty() || name.equals(String.valueOf(did))
                        ? QuantaStrings.getString(QuantaStrings.SELECT_CHAT, "Select Chat") : name, "");
            }
        }

        @Override
        protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
            if (fillSearchIfExpanded(items)) {
                return;
            }
            long fillStartNs = System.nanoTime();
            long previewNs = 0;
            JSONObject store = readStore();
            int toggleId = 100;
            int selectorId = 200;
            for (String[] row : rows) {
                String type = row[0];
                if (type.equals("h")) {
                    items.add(UItem.asHeader(QuantaStrings.get(row[1], row[2])));
                } else if (type.equals("w")) {
                    items.add(UItem.asShadow(null));
                } else if (type.equals("d")) {
                    items.add(UItem.asShadow(QuantaStrings.get(row[1], row[2])));
                } else if (type.equals("e")) {
                    if (store.optBoolean(row[1], false)) {
                        items.add(UItem.asShadow(QuantaStrings.get(row[2], row[3])));
                    }
                } else if (type.equals("v")) {
                    long previewStartNs = System.nanoTime();
                    UItem item = previewItem(row[1], store.optBoolean(row[2], false),
                        store.optBoolean(row[3], false));
                    previewNs += System.nanoTime() - previewStartNs;
                    if (item != null) {
                        items.add(item);
                    }
                } else if (type.equals("a")) {
                    String audioKey = row[1] + previewKeySuffixOnce();
                    if (!collectingSearch && cachedPreview(audioKey) == null) {
                        View placeholder = new View(getParentActivity());
                        int height = AudioPreview.lastMeasuredHeight > 0
                            ? AudioPreview.lastMeasuredHeight
                            : org.telegram.messenger.AndroidUtilities.dp(92);
                        placeholder.setLayoutParams(new ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, height));
                        items.add(UItem.asCustom(905, placeholder));
                        if (!audioDeferPending) {
                            audioDeferPending = true;
                            final boolean adaptive =
                                store.optBoolean(row[2], false);
                            com.quanta.core.QuantaLog.i("QuantaNative",
                                "[perf] chats_audio_defer placeholder_h=" + height);
                            runAfterOpen(new Runnable() {
                                @Override public void run() {
                                    long start = System.nanoTime();
                                    previewItem("AudioPreview", adaptive, false);
                                    audioDeferPending = false;
                                    com.quanta.core.QuantaLog.i("QuantaNative",
                                        "[perf] chats_audio_defer built ms="
                                            + (System.nanoTime() - start) / 1000000);
                                    adapterUpdateNoAnim();
                                }
                            });
                        }
                        continue;
                    }
                    long previewStartNs = System.nanoTime();
                    UItem item = previewItem(row[1], store.optBoolean(row[2], false), false);
                    previewNs += System.nanoTime() - previewStartNs;
                    if (item != null) {
                        items.add(item);
                    }
                } else if (type.equals("b")) {
                    if (row[1].equals("custom_saved_chat")) {
                        if (!store.optBoolean("enable_custom_saved_messages", false)) {
                            continue;
                        }
                        items.add(savedChatItem(store));
                    } else {
                        CharSequence title = QuantaStrings.get(row[2], row[3]);
                        int badgeType = row[1].equals("pinned_reactions") ? QuantaNewBadge.PINNED
                            : row[1].equals("selection_menu") ? QuantaNewBadge.SELECTION
                            : row[1].equals("pinned_emojis") ? QuantaNewBadge.PINNED_EMOJIS
                            : row[1].equals("context_menu") ? QuantaNewBadge.CONTEXT_MENU : 0;
                        if (!collectingSearch && badgeType != 0) {
                            title = QuantaNewBadge.withNew(getParentActivity(), badgeType, title);
                        }
                        String iconName = row[1].equals("selection_menu")
                            ? "msg_photo_text2" : row[1].equals("pinned_emojis")
                            ? "input_smile" : row[1].equals("context_menu")
                            ? "msg_list" : "msg_reactions";
                        int icon = drawableId(iconName + "_solar");
                        if (icon == 0) {
                            icon = drawableId(iconName);
                        }
                        if (icon == 0 && row[1].equals("pinned_emojis")) {
                            icon = drawableId("msg_reactions");
                        }
                        if (icon == 0 && row[1].equals("context_menu")) {
                            icon = drawableId("msg_photo_text2");
                        }
                        int buttonId = row[1].equals("selection_menu") ? 302
                            : row[1].equals("pinned_emojis") ? 303
                            : row[1].equals("context_menu") ? 304 : 300;
                        UItem item = UItem.asButton(buttonId, icon, title, "");
                        item.setSearchable(this);
                        item.setLinkAlias(toCamelAlias(row[1]), this);
                        items.add(item);
                    }
                } else if (type.equals("x")) {
                    if (store.optBoolean("disable_link_preview", false)) {
                        UItem item = editItem(store);
                        if (item != null) {
                            items.add(item);
                        }
                    }
                } else if (type.equals("r")) {
                    items.add(vibrationItem(store));
                } else if (type.equals("s")) {
                    int group = Integer.parseInt(row[4]);
                    int value = store.optInt(row[1], Integer.parseInt(row[5]));
                    if (value < 0 || value >= selectorOptions[group].length) {
                        value = Integer.parseInt(row[5]);
                    }
                    UItem item = UItem.asButton(selectorId++, QuantaStrings.get(row[2], row[3]),
                        QuantaStrings.get(selectorOptions[group][value][0],
                            selectorOptions[group][value][1]));
                    item.setSearchable(this);
                    item.setLinkAlias(toCamelAlias(row[1]), this);
                    items.add(item);
                } else if (type.equals("p")) {
                    final int group = Integer.parseInt(row[4]);
                    int enabled = 0;
                    for (String child : groups[group]) {
                        if (store.optBoolean(child, false)) {
                            enabled++;
                        }
                    }
                    final UItem[] holder = new UItem[1];
                    UItem item = UItem.asExteraExpandableSwitch(toggleId++,
                        QuantaStrings.get(row[2], row[3]),
                        enabled + "/" + groups[group].length,
                        new View.OnClickListener() {
                            @Override
                            public void onClick(View view) {
                                boolean value = !holder[0].checked;
                                JSONObject current = readStore();
                                StringBuilder keys = new StringBuilder();
                                try {
                                    for (String child : groups[group]) {
                                        current.put(child, value);
                                        keys.append(child).append(",");
                                    }
                                    current.put(parentKeys[group], value);
                                    keys.append(parentKeys[group]);
                                } catch (Throwable t) {
                                    com.quanta.core.QuantaLog.e("QuantaNativeSettings", "onClick: caught Throwable", t);
                                }
                                writeStore(current);
                                holder[0].setChecked(value);
                                adapterUpdate();
                                refreshFor(parentKeys[group]);
                                com.quanta.core.QuantaClient.applyToggles(keys.toString(), value);
                            }
                        });
                    holder[0] = item;
                    item.setChecked(enabled > 0);
                    item.setCollapsed(!expanded[group]);
                    item.setSearchable(this);
                    item.setLinkAlias(toCamelAlias(row[1]), this);
                    items.add(item);
                } else if (type.equals("c")) {
                    int id = toggleId++;
                    if (expanded[Integer.parseInt(row[4])]) {
                        UItem item = UItem.asRoundCheckbox(id, QuantaStrings.get(row[2], row[3]));
                        item.setChecked(store.optBoolean(row[1], false)).pad();
                        item.setSearchable(this);
                        item.setLinkAlias(toCamelAlias(row[1]), this);
                        items.add(item);
                    }
                } else {
                    CharSequence title = QuantaStrings.get(row[2], row[3]);
                    if (!collectingSearch
                            && row[1].equals("enable_copy_paste_document")) {
                        title = QuantaNewBadge.withNew(getParentActivity(),
                            QuantaNewBadge.COPY_PASTE_DOCUMENT, title);
                    }
                    UItem item = UItem.asCheck(toggleId++, title);
                    item.setChecked(store.optBoolean(row[1], false));
                    item.setSearchable(this);
                    item.setLinkAlias(toCamelAlias(row[1]), this);
                    items.add(item);
                }
            }
            logChatsFill(fillStartNs, previewNs, items.size());
        }

        private void logChatsFill(long fillStartNs, long previewNs, int count) {
            long totalMs = (System.nanoTime() - fillStartNs) / 1000000;
            long previewMs = previewNs / 1000000;
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[perf] chats_fill total_ms=" + totalMs
                    + " previews_ms=" + previewMs
                    + " rows_ms=" + Math.max(0, totalMs - previewMs)
                    + " items=" + count + " cache=" + previewCache.size());
        }

        private String[] selectorRow(int id) {
            int selectorId = 200;
            for (String[] row : rows) {
                if (row[0].equals("s")) {
                    if (selectorId == id) {
                        return row;
                    }
                    selectorId++;
                }
            }
            return null;
        }

        private void refreshFor(String key) {
            JSONObject store = readStore();
            if (key.equals("hide_bot_button") || key.equals("always_visible_schedule_button")) {
                refreshPreview("InputFieldPreview", store.optBoolean("hide_bot_button", false),
                    store.optBoolean("always_visible_schedule_button", false));
            } else if (key.equals("hide_star_reaction") || key.equals("star_reaction_hide_menu")
                || key.equals("star_reaction_hide_cells")) {
                refreshPreview("ReactionPreview", store.optBoolean("star_reaction_hide_menu", false),
                    store.optBoolean("star_reaction_hide_cells", false));
            } else if (key.equals("enable_adaptive_audio_length")) {
                refreshPreview("AudioPreview", store.optBoolean(key, false), false);
            }
        }

        private boolean needsAdapterUpdate(String key) {
            return key.equals("enable_copy_paste_document")
                || key.equals("enable_delete_with_duration")
                || key.equals("enable_custom_saved_messages")
                || key.equals("enable_music_speed_control")
                || key.equals("disable_link_preview");
        }

        private void pickSavedChat() {
            try {
                android.os.Bundle args = new android.os.Bundle();
                args.putBoolean("onlySelect", true);
                args.putBoolean("allowGlobalSearch", false);
                args.putInt("dialogsType", 3);
                args.putBoolean("resetDelegate", false);
                args.putBoolean("closeFragment", true);
                Class<?> dialogsClass = Class.forName("org.telegram.ui.DialogsActivity");
                final Object picker = dialogsClass.getConstructor(android.os.Bundle.class)
                    .newInstance(args);
                Class<?> delegateClass = Class.forName(
                    "org.telegram.ui.DialogsActivity$DialogsActivityDelegate");
                Object delegate = java.lang.reflect.Proxy.newProxyInstance(
                    delegateClass.getClassLoader(), new Class<?>[]{delegateClass},
                    new java.lang.reflect.InvocationHandler() {
                        @Override
                        public Object invoke(Object proxy, java.lang.reflect.Method method,
                                             Object[] methodArgs) {
                            Object objectResult = com.quanta.core.QuantaClient.proxyObjectMethod(proxy, method, methodArgs);
                            if (objectResult != com.quanta.core.QuantaClient.proxyUnhandled) return objectResult;
                            if (!method.getName().equals("didSelectDialogs")) {
                                return false;
                            }
                            boolean picked = true;
                            try {
                                java.util.List<?> dids = (java.util.List<?>) methodArgs[1];
                                if (dids == null || dids.isEmpty()) {
                                    return false;
                                }
                                long did = dids.get(0).getClass()
                                    .getField("dialogId").getLong(dids.get(0));
                                String name = null;
                                try {
                                    int account = Class.forName(
                                        "org.telegram.messenger.UserConfig")
                                        .getField("selectedAccount").getInt(null);
                                    Class<?> controllerClass = Class.forName(
                                        "org.telegram.messenger.MessagesController");
                                    Object controller = controllerClass
                                        .getMethod("getInstance", int.class)
                                        .invoke(null, account);
                                    boolean isUser = (Boolean) Class.forName(
                                        "org.telegram.messenger.DialogObject")
                                        .getMethod("isUserDialog", long.class)
                                        .invoke(null, did);
                                    if (isUser) {
                                        Object user = controllerClass
                                            .getMethod("getUser", Long.class)
                                            .invoke(controller, did);
                                        if (user != null) {
                                            name = String.valueOf(Class.forName(
                                                "org.telegram.messenger.UserObject")
                                                .getMethod("getUserName",
                                                    Class.forName("org.telegram.tlgen.TLGen_User"))
                                                .invoke(null, user));
                                        }
                                    } else {
                                        Object chat = controllerClass
                                            .getMethod("getChat", Long.class)
                                            .invoke(controller, -did);
                                        if (chat != null) {
                                            name = String.valueOf(
                                                chat.getClass().getField("title").get(chat));
                                        }
                                    }
                                } catch (Throwable ignored) {
                                    com.quanta.core.QuantaLog.e("QuantaNativeSettings", "invoke: caught Throwable", ignored);
                                }
                                if (name == null || name.isEmpty()) {
                                    com.quanta.core.QuantaLog.e("QuantaNative",
                                        "saved chat name lookup failed did=" + did);
                                    name = "";
                                }
                                QuantaConfig.load(getParentActivity());
                                QuantaConfig.set("custom_saved_chat_id", did);
                                QuantaConfig.set("custom_saved_chat_name", name);
                                pythonCallback("nativeSavedChatChanged", did, name);
                                adapterUpdate();
                            } catch (Throwable t) {
                                com.quanta.core.QuantaLog.e("QuantaNative", "saved chat pick failed", t);
                                picked = false;
                            }
                            try {
                                picker.getClass().getMethod("finishFragment", boolean.class)
                                    .invoke(picker, true);
                            } catch (Throwable ignored) {
                                com.quanta.core.QuantaLog.e("QuantaNativeSettings", "invoke: caught Throwable", ignored);
                            }
                            return picked;
                        }
                    });
                dialogsClass.getMethod("setDelegate", delegateClass).invoke(picker, delegate);
                presentFragment((BaseFragment) picker);
                QuantaClient.postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            try {
                                Object bar = picker.getClass().getMethod("getActionBar")
                                    .invoke(picker);
                                if (bar != null) {
                                    bar.getClass().getMethod("setTitle", CharSequence.class)
                                        .invoke(bar, QuantaStrings.getString(QuantaStrings.SELECT_CHAT, "Select Chat"));
                                }
                            } catch (Throwable ignored) {
                                com.quanta.core.QuantaLog.e("QuantaNativeSettings", "run: caught Throwable", ignored);
                            }
                        }
                    }, 300);
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaNative", "saved chat picker failed", t);
            }
        }

        @Override
        protected void onClick(UItem item, View view, int position, float x, float y) {
            if (clickSearchIfExpanded(item)) {
                return;
            }
            if (item.id == 300) {
                QuantaNewBadge.hideNew(getParentActivity(), QuantaNewBadge.PINNED);
                presentFragment(new PinnedPage());
                return;
            }
            if (item.id == 301) {
                pickSavedChat();
                return;
            }
            if (item.id == 302) {
                QuantaNewBadge.hideNew(getParentActivity(), QuantaNewBadge.SELECTION);
                presentFragment(new SelectionMenuPage());
                return;
            }
            if (item.id == 303) {
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[pinned-emojis] row tapped");
                if (!QuantaNewBadge.isSeen(getParentActivity(),
                        QuantaNewBadge.PINNED_EMOJIS)) {
                    com.quanta.core.QuantaLog.i("QuantaNative",
                        "[pinned-emojis] NEW badge cleared on row tap");
                }
                QuantaNewBadge.hideNew(getParentActivity(),
                    QuantaNewBadge.PINNED_EMOJIS);
                presentFragment(new PinnedEmojisPage());
                return;
            }
            if (item.id == 304) {
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[context-menu] row tapped");
                if (!QuantaNewBadge.isSeen(getParentActivity(),
                        QuantaNewBadge.CONTEXT_MENU)) {
                    com.quanta.core.QuantaLog.i("QuantaNative",
                        "[context-menu] NEW badge cleared on row tap");
                }
                QuantaNewBadge.hideNew(getParentActivity(),
                    QuantaNewBadge.CONTEXT_MENU);
                presentFragment(new ContextMenuPage());
                return;
            }
            final String[] selector = selectorRow(item.id);
            if (selector != null) {
                int group = Integer.parseInt(selector[4]);
                int current = readStore().optInt(selector[1], Integer.parseInt(selector[5]));
                if (current < 0 || current >= selectorOptions[group].length) {
                    current = Integer.parseInt(selector[5]);
                }
                CharSequence[] options = new CharSequence[selectorOptions[group].length];
                for (int i = 0; i < options.length; i++) {
                    options[i] = QuantaStrings.get(selectorOptions[group][i][0],
                        selectorOptions[group][i][1]);
                }
                java.util.function.IntConsumer listener =
                    new java.util.function.IntConsumer() {
                        @Override
                        public void accept(int value) {
                            JSONObject store = readStore();
                            try {
                                store.put(selector[1], value);
                            } catch (Throwable t) {
                                com.quanta.core.QuantaLog.e("QuantaNativeSettings", "onClick: caught Throwable", t);
                            }
                            writeStore(store);
                            com.quanta.core.QuantaClient.applySelector(selector[1], value);
                            if ("notification_sound".equals(selector[1])) {
                                previewSoundType(value);
                            }
                        }
                    };
                showGlassSelector(view,
                    QuantaStrings.get(selector[2], selector[3]),
                    options, current, selector[1], listener);
                return;
            }
            final String[] row = toggleRow(rows, item.id, "tpc");
            if (row == null) {
                return;
            }
            if (row[0].equals("p")) {
                int group = Integer.parseInt(row[4]);
                expanded[group] = !expanded[group];
                item.setCollapsed(!expanded[group]);
                if (!expandGroupRange(item.id, groups[group].length, expanded[group])) {
                    adapterUpdate();
                }
                return;
            }
            toggleItem(item, view, new Consumer<Boolean>() {
                @Override
                public void accept(Boolean value) {
                    applyToggle(row[1], value);
                    if (row[0].equals("c")) {
                        int group = Integer.parseInt(row[4]);
                        JSONObject store = readStore();
                        boolean anyOn = false;
                        for (String child : groups[group]) {
                            if (store.optBoolean(child, false)) {
                                anyOn = true;
                            }
                        }
                        if (store.optBoolean(parentKeys[group], false) != anyOn) {
                            applyToggle(parentKeys[group], anyOn);
                        }
                    }
                    refreshFor(row[1]);
                    if (needsAdapterUpdate(row[1])) {
                        adapterUpdate();
                    }
                }
            });
        }
    }

    public static class SelectionMenuPage extends QuantaNativeSettings {

        private android.graphics.drawable.Drawable gripDrawable;
        private ActionBarMenuItem resetItem;

        @Override
        public String getTitle() {
            return QuantaStrings.getString(QuantaStrings.SELECTION_MENU, "Selection Menu");
        }

        @Override
        public View createView(Context context) {
            View root = super.createView(context);
            try {
                Object listView = resolveListView();
                if (listView instanceof UniversalRecyclerView) {
                    UniversalRecyclerView recycler = (UniversalRecyclerView) listView;
                    recycler.allowReorder(true);
                    recycler.listenReorder(new Utilities.Callback2<Integer, ArrayList<UItem>>() {
                        @Override
                        public void run(Integer sectionId, ArrayList<UItem> items) {
                            saveReorder(sectionId.intValue(), items);
                        }
                    });
                }
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaNative", "selection menu reorder failed", t);
            }
            try {
                if (actionBar != null) {
                    ActionBarMenu menu = actionBar.menu != null ? actionBar.menu : actionBar.createMenu();
                    if (menu != null && menu.getItem(1003) == null) {
                        int icon = drawableId("msg_reset");
                        Object item = icon != 0 ? menu.addItem(1003, icon) : menu.addItem(1003, drawableId("msg_archive"));
                        if (item instanceof ActionBarMenuItem) {
                            resetItem = (ActionBarMenuItem) item;
                            ((ActionBarMenuItem) item).setOnClickListener(new View.OnClickListener() {
                                @Override
                                public void onClick(View view) {
                                    JSONObject store = readStore();
                                    boolean modified = !com.quanta.chats.QuantaSelectionMenu
                                            .visibleKeys(store).equals(
                                                com.quanta.chats.QuantaSelectionMenu
                                                    .defaultVisibleList())
                                        || !com.quanta.chats.QuantaSelectionMenu
                                            .hiddenKeys(store).isEmpty();
                                    com.quanta.core.QuantaLog.i("QuantaNative",
                                        "[selection-menu] reset tap modified="
                                            + modified);
                                    if (!modified) {
                                        com.quanta.core.QuantaLog.i("QuantaNative",
                                            "[selection-menu] reset rejected no changes");
                                        return;
                                    }
                                    saveLists(store, com.quanta.chats.QuantaSelectionMenu.defaultVisibleList(),
                                        new ArrayList<String>());
                                    adapterUpdate();
                                    updateResetVisibility(store);
                                    com.quanta.core.QuantaLog.i("QuantaNative",
                                        "[selection-menu] reset ok");
                                }
                            });
                            if (item instanceof View) {
                                ((View) item).setContentDescription("Reset");
                            }
                        }
                    }
                }
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaNative", "selection menu reset failed", t);
            }
            updateResetVisibility(readStore());
            return root;
        }

        private View previewView(ArrayList<String> visible) {
            if (collectingSearch) {
                return null;
            }
            String cacheKey = "SelectionMenuPreview:" + visible.hashCode()
                + previewKeySuffixOnce();
            View cached = cachedPreview(cacheKey);
            if (cached != null) {
                return cached;
            }
            try {
                View view = new SelectionMenuPreview(getParentActivity(),
                    QuantaStrings.get("selection_menu_preview_message",
                        "See you tomorrow at 6"), visible);
                putPreview(cacheKey, view);
                return view;
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaNative",
                    "[selection-menu] preview failed", t);
                return null;
            }
        }

        @Override
        protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
            if (fillSearchIfExpanded(items)) {
                return;
            }
            JSONObject store = readStore();
            ArrayList<String> visible = com.quanta.chats.QuantaSelectionMenu.visibleKeys(store);
            ArrayList<String> hidden = com.quanta.chats.QuantaSelectionMenu.hiddenKeys(store);
            android.graphics.drawable.Drawable grip = gripDrawable();
            View preview = previewView(visible);
            if (preview != null) {
                items.add(UItem.asCustom(
                    System.identityHashCode(preview) & 0x7FFFFFFF, preview));
            }
            if (adapter != null) adapter.whiteSectionStart();
            items.add(UItem.asHeader(QuantaStrings.getString(QuantaStrings.SELECTION_MENU_ITEMS, "Menu Items")));
            if (adapter != null) adapter.reorderSectionStart();
            for (String key : visible) {
                UItem item = menuItem(key, grip);
                if (item != null) {
                    items.add(item);
                }
            }
            if (adapter != null) adapter.reorderSectionEnd();
            if (adapter != null) adapter.whiteSectionEnd();
            items.add(UItem.asShadow(QuantaStrings.getString(QuantaStrings.SELECTION_MENU_INFO,
                "Tap to show or hide items, hold to reorder.")));
            if (!hidden.isEmpty()) {
                if (adapter != null) adapter.whiteSectionStart();
                items.add(UItem.asHeader(QuantaStrings.getString(QuantaStrings.SELECTION_MENU_HIDDEN_ITEMS,
                    "Hidden Menu Items")));
                if (adapter != null) adapter.reorderSectionStart();
                for (String key : hidden) {
                    UItem item = menuItem(key, grip);
                    if (item != null) {
                        items.add(item);
                    }
                }
                if (adapter != null) adapter.reorderSectionEnd();
                if (adapter != null) adapter.whiteSectionEnd();
                items.add(UItem.asShadow(null));
            }
            updateResetVisibility(store);
        }

        @Override
        protected void onClick(UItem item, View view, int position, float x, float y) {
            if (clickSearchIfExpanded(item)) {
                return;
            }
            String key = com.quanta.chats.QuantaSelectionMenu.keyForId(item.id);
            if (key != null) {
                JSONObject store = readStore();
                ArrayList<String> visible = com.quanta.chats.QuantaSelectionMenu.visibleKeys(store);
                ArrayList<String> hidden = com.quanta.chats.QuantaSelectionMenu.hiddenKeys(store);
                if (visible.contains(key)) {
                    if (visible.size() <= 1) {
                        return;
                    }
                    visible.remove(key);
                    hidden.add(0, key);
                } else if (hidden.contains(key)) {
                    hidden.remove(key);
                    visible.add(key);
                } else {
                    return;
                }
                saveLists(store, visible, hidden);
                adapterUpdate();
                updateResetVisibility(store);
                return;
            }
            super.onClick(item, view, position, x, y);
        }

        private UItem menuItem(String key, android.graphics.drawable.Drawable grip) {
            int id = com.quanta.chats.QuantaSelectionMenu.resolveId(key);
            if (id == 0) {
                return null;
            }
            UItem item = UItem.asButton(id,
                com.quanta.chats.QuantaSelectionMenu.label(getParentActivity(), key));
            if (grip != null) {
                item.object2 = grip;
            }
            return item;
        }

        private android.graphics.drawable.Drawable gripDrawable() {
            if (gripDrawable != null) {
                return gripDrawable;
            }
            try {
                int id = drawableId("list_reorder");
                if (id != 0 && getParentActivity() != null) {
                    gripDrawable = getParentActivity().getResources().getDrawable(id);
                }
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaNative", "grip drawable failed", t);
            }
            return gripDrawable;
        }

        private void saveReorder(int sectionId, ArrayList<UItem> items) {
            JSONObject store = readStore();
            ArrayList<String> visible = com.quanta.chats.QuantaSelectionMenu.visibleKeys(store);
            ArrayList<String> hidden = com.quanta.chats.QuantaSelectionMenu.hiddenKeys(store);
            ArrayList<String> reordered = new ArrayList<String>();
            for (UItem item : items) {
                String key = com.quanta.chats.QuantaSelectionMenu.keyForId(item.id);
                if (key != null) {
                    reordered.add(key);
                }
            }
            if (sectionId == 0) {
                visible = reordered;
            } else if (sectionId == 1) {
                hidden = reordered;
            } else {
                return;
            }
            saveLists(store, visible, hidden);
            adapterUpdate();
            updateResetVisibility(store);
        }

        private void saveLists(JSONObject store, ArrayList<String> visible, ArrayList<String> hidden) {
            try {
                store.put(com.quanta.chats.QuantaSelectionMenu.ORDER_KEY,
                    new org.json.JSONArray(visible).toString());
                store.put(com.quanta.chats.QuantaSelectionMenu.HIDDEN_KEY,
                    new org.json.JSONArray(hidden).toString());
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaNative", "selection menu save failed", t);
            }
            writeStore(store);
            clearPreviewCache("SelectionMenuPreview");
        }

        private void updateResetVisibility(JSONObject store) {
            if (resetItem == null) {
                return;
            }
            boolean modified = !com.quanta.chats.QuantaSelectionMenu.visibleKeys(store)
                .equals(com.quanta.chats.QuantaSelectionMenu.defaultVisibleList())
                || !com.quanta.chats.QuantaSelectionMenu.hiddenKeys(store).isEmpty();
            resetItem.setVisibility(View.VISIBLE);
            resetItem.setEnabled(modified);
            resetItem.setAlpha(modified ? 1f : 0.35f);
        }
    }

    public static class ContextMenuPage extends QuantaNativeSettings {

        private ActionBarMenuItem resetItem;
        private android.graphics.drawable.Drawable gripDrawable;

        @Override
        public String getTitle() {
            return QuantaStrings.get("context_menu", "Context Menu");
        }

        @Override
        public View createView(Context context) {
            View root = super.createView(context);
            try {
                Object listView = resolveListView();
                if (listView instanceof UniversalRecyclerView) {
                    UniversalRecyclerView recycler =
                        (UniversalRecyclerView) listView;
                    recycler.setClipChildren(false);
                    recycler.setClipToPadding(false);
                    if (recycler.getParent() instanceof ViewGroup) {
                        ((ViewGroup) recycler.getParent())
                            .setClipChildren(false);
                        ((ViewGroup) recycler.getParent())
                            .setClipToPadding(false);
                    }
                    recycler.allowReorder(true);
                    recycler.listenReorder(
                        new Utilities.Callback2<Integer, ArrayList<UItem>>() {
                            @Override
                            public void run(Integer sectionId,
                                    ArrayList<UItem> items) {
                                saveReorder(sectionId.intValue(), items);
                            }
                        });
                    com.quanta.core.QuantaLog.i("QuantaNative",
                        "[context-menu] reorder ready handleAndLongPress=true"
                        + " clipChildren=false");
                } else {
                    com.quanta.core.QuantaLog.w("QuantaNative",
                        "[context-menu] reorder unavailable list="
                        + listView);
                }
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaNative",
                    "[context-menu] reorder setup failed", t);
            }
            try {
                if (actionBar != null) {
                    ActionBarMenu menu = actionBar.menu != null
                        ? actionBar.menu : actionBar.createMenu();
                    if (menu != null && menu.getItem(1010) == null) {
                        int icon = drawableId("msg_reset");
                        Object item = icon != 0 ? menu.addItem(1010, icon)
                            : menu.addItem(1010, drawableId("msg_archive"));
                        if (item instanceof ActionBarMenuItem) {
                            resetItem = (ActionBarMenuItem) item;
                            resetItem.setOnClickListener(
                                new View.OnClickListener() {
                                    @Override
                                    public void onClick(View view) {
                                        resetOrder();
                                    }
                                });
                            resetItem.setContentDescription(
                                QuantaStrings.get("reset", "Reset"));
                        }
                    }
                }
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaNative",
                    "[context-menu] reset setup failed", t);
            }
            updateResetVisibility(readStore());
            return root;
        }

        private View previewView(ArrayList<String> main,
                ArrayList<String> bar) {
            if (collectingSearch) {
                return null;
            }
            String cacheKey = "ContextMenuPreview:" + main.hashCode()
                + ":" + bar.hashCode() + previewKeySuffixOnce();
            View cached = cachedPreview(cacheKey);
            if (cached != null) {
                return cached;
            }
            try {
                View view = new ContextMenuPreview(getParentActivity(),
                    QuantaStrings.get("context_menu_preview_message",
                        "Peak productivity!"), main, bar);
                putPreview(cacheKey, view);
                return view;
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaNative",
                    "[context-menu] preview failed", t);
                return null;
            }
        }

        @Override
        protected void fillItems(ArrayList<UItem> items,
                UniversalAdapter adapter) {
            if (fillSearchIfExpanded(items)) {
                return;
            }
            if (!collectingSearch && !QuantaNewBadge.isSeen(
                    getParentActivity(), QuantaNewBadge.CONTEXT_MENU)) {
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[context-menu] NEW badge cleared on page open");
                QuantaNewBadge.hideNew(getParentActivity(),
                    QuantaNewBadge.CONTEXT_MENU);
            }
            JSONObject store = readStore();
            ArrayList<String> main =
                com.quanta.chats.QuantaContextMenu.mainKeys(store);
            ArrayList<String> bar =
                com.quanta.chats.QuantaContextMenu.barKeys(store);
            View preview = previewView(main, bar);
            if (preview != null) {
                items.add(UItem.asCustom(
                    System.identityHashCode(preview) & 0x7FFFFFFF, preview));
            }
            if (adapter != null) adapter.whiteSectionStart();
            items.add(UItem.asHeader(QuantaStrings.get(
                "context_menu_main", "Main")));
            if (adapter != null) adapter.reorderSectionStart();
            for (String key : main) {
                UItem item = menuItem(key, false);
                if (item != null) {
                    items.add(item);
                }
            }
            if (adapter != null) adapter.reorderSectionEnd();
            if (adapter != null) adapter.whiteSectionEnd();
            items.add(UItem.asShadow(null));
            if (adapter != null) adapter.whiteSectionStart();
            items.add(UItem.asHeader(QuantaStrings.get(
                "context_menu_bar", "Bar")));
            if (adapter != null) adapter.reorderSectionStart();
            for (String key : bar) {
                UItem item = menuItem(key, true);
                if (item != null) {
                    items.add(item);
                }
            }
            if (adapter != null) adapter.reorderSectionEnd();
            if (adapter != null) adapter.whiteSectionEnd();
            items.add(UItem.asShadow(QuantaStrings.get(
                "context_menu_info",
                "Drag to reorder. Tap an item to move it between Main and Bar. Bar always has 4 items. Items not listed here keep their original position.")));
            updateResetVisibility(store);
        }

        private UItem menuItem(final String key, boolean inBar) {
            int id = com.quanta.chats.QuantaContextMenu.itemId(key);
            String title = com.quanta.chats.QuantaContextMenu.label(key);
            if (collectingSearch) {
                return UItem.asButton(id,
                    com.quanta.chats.QuantaContextMenu.iconId(key), title, "");
            }
            try {
                Context ctx = getParentActivity();
                LinearLayout row = new LinearLayout(ctx);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(ctx, 18), 0, dp(ctx, 10), 0);
                row.setClipChildren(false);
                row.setClipToPadding(false);
                boolean gated = !inBar
                    && !com.quanta.chats.QuantaContextMenu.canBar(key);
                row.setAlpha(gated ? 0.45f : 1f);
                ImageView icon = new ImageView(ctx);
                icon.setScaleType(ImageView.ScaleType.CENTER);
                int iconId = com.quanta.chats.QuantaContextMenu.iconId(key);
                if (iconId != 0) {
                    android.graphics.drawable.Drawable drawable =
                        ctx.getResources().getDrawable(iconId).mutate();
                    drawable.setColorFilter(new PorterDuffColorFilter(
                        themeColor("key_windowBackgroundWhiteGrayIcon"),
                        PorterDuff.Mode.SRC_IN));
                    icon.setImageDrawable(drawable);
                }
                row.addView(icon, new LinearLayout.LayoutParams(
                    dp(ctx, 28), dp(ctx, 28)));
                TextView text = new TextView(ctx);
                text.setText(title);
                text.setTextSize(16);
                text.setSingleLine(true);
                text.setEllipsize(android.text.TextUtils.TruncateAt.END);
                text.setTextColor(themeColor(
                    "key_windowBackgroundWhiteBlackText"));
                LinearLayout.LayoutParams textParams =
                    new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                textParams.leftMargin = dp(ctx, 18);
                if (gated) {
                    LinearLayout column = new LinearLayout(ctx);
                    column.setOrientation(LinearLayout.VERTICAL);
                    column.addView(text);
                    TextView sub = new TextView(ctx);
                    sub.setText(QuantaStrings.get(
                        "context_menu_main_only",
                        "Main only, cannot move to Bar"));
                    sub.setTextSize(13);
                    sub.setSingleLine(true);
                    sub.setTextColor(themeColor(
                        "key_windowBackgroundWhiteGrayText"));
                    column.addView(sub);
                    row.addView(column, textParams);
                } else {
                    row.addView(text, textParams);
                }
                ImageView grip = new ImageView(ctx);
                grip.setScaleType(ImageView.ScaleType.CENTER);
                grip.setContentDescription(QuantaStrings.get(
                    "context_menu_drag_info", "Drag to reorder"));
                android.graphics.drawable.Drawable gripIcon = gripDrawable();
                if (gripIcon != null) {
                    grip.setImageDrawable(gripIcon.mutate());
                }
                grip.setColorFilter(new PorterDuffColorFilter(
                    themeColor("key_windowBackgroundWhiteGrayIcon"),
                    PorterDuff.Mode.SRC_IN));
                grip.setAlpha(1f);
                grip.setOnTouchListener(new View.OnTouchListener() {
                    @Override
                    public boolean onTouch(View view, MotionEvent event) {
                        if (event.getActionMasked() != MotionEvent.ACTION_DOWN) {
                            return false;
                        }
                        com.quanta.core.QuantaLog.i("QuantaNative",
                            "[context-menu] drag handle down key=" + key);
                        if (!startDragForRow(row, key)) {
                            com.quanta.core.QuantaLog.w("QuantaNative",
                                "[context-menu] drag handle failed key="
                                + key + " longPressFallback=true");
                        }
                        return false;
                    }
                });
                row.addView(grip, new LinearLayout.LayoutParams(
                    dp(ctx, 48), dp(ctx, 50)));
                row.setContentDescription(title + ". " + (gated
                    ? QuantaStrings.get("context_menu_main_only",
                        "Main only, cannot move to Bar")
                    : QuantaStrings.get("context_menu_drag_info",
                        "Drag to reorder")));
                return UItem.asCustom(id, row);
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaNative",
                    "[context-menu] row failed key=" + key, t);
                return null;
            }
        }

        private boolean startDragForRow(View row, String key) {
            try {
                Object listView = resolveListView();
                if (!(listView instanceof UniversalRecyclerView)) {
                    return false;
                }
                UniversalRecyclerView recycler =
                    (UniversalRecyclerView) listView;
                View child = row;
                while (child.getParent() != null
                        && child.getParent() != recycler) {
                    if (!(child.getParent() instanceof View)) {
                        return false;
                    }
                    child = (View) child.getParent();
                }
                Object holder = recycler.getClass()
                    .getMethod("getChildViewHolder", View.class)
                    .invoke(recycler, child);
                if (holder == null) {
                    return false;
                }
                Class<?> holderClass = holder.getClass();
                java.lang.reflect.Method startDrag = null;
                while (holderClass != null && startDrag == null) {
                    try {
                        startDrag = recycler.getClass()
                            .getMethod("startDrag", holderClass);
                    } catch (NoSuchMethodException e) {
                        holderClass = holderClass.getSuperclass();
                    }
                }
                if (startDrag == null) {
                    com.quanta.core.QuantaLog.w("QuantaNative",
                        "[context-menu] drag unavailable holder="
                        + holder.getClass().getName());
                    return false;
                }
                startDrag.invoke(recycler, holder);
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[context-menu] drag started key=" + key);
                return true;
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaNative",
                    "[context-menu] drag start failed key=" + key, t);
                return false;
            }
        }

        private android.graphics.drawable.Drawable gripDrawable() {
            if (gripDrawable != null) {
                return gripDrawable;
            }
            try {
                int id = drawableId("list_reorder");
                if (id != 0 && getParentActivity() != null) {
                    gripDrawable = getParentActivity().getResources()
                        .getDrawable(id);
                }
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaNative",
                    "[context-menu] grip drawable failed", t);
            }
            return gripDrawable;
        }

        private void saveReorder(int sectionId, ArrayList<UItem> items) {
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[context-menu] reorder finished section=" + sectionId
                + " count=" + (items == null ? 0 : items.size()));
            if ((sectionId != 0 && sectionId != 1) || items == null) {
                com.quanta.core.QuantaLog.w("QuantaNative",
                    "[context-menu] reorder rejected section=" + sectionId);
                return;
            }
            JSONObject store = readStore();
            ArrayList<String> main =
                com.quanta.chats.QuantaContextMenu.mainKeys(store);
            ArrayList<String> bar =
                com.quanta.chats.QuantaContextMenu.barKeys(store);
            ArrayList<String> reordered = new ArrayList<String>();
            for (UItem item : items) {
                String key = com.quanta.chats.QuantaContextMenu
                    .keyForItemId(item.id);
                if (key != null && !reordered.contains(key)) {
                    reordered.add(key);
                }
            }
            if (sectionId == 0) {
                for (String key : main) {
                    if (!reordered.contains(key)) {
                        reordered.add(key);
                    }
                }
                main = reordered;
            } else {
                ArrayList<String> clean = new ArrayList<String>();
                for (String key : reordered) {
                    if (com.quanta.chats.QuantaContextMenu.canBar(key)
                            && clean.size()
                                < com.quanta.chats.QuantaContextMenu.BAR_CAP) {
                        clean.add(key);
                    }
                }
                for (String key : bar) {
                    if (!clean.contains(key)
                            && clean.size()
                                < com.quanta.chats.QuantaContextMenu.BAR_CAP) {
                        clean.add(key);
                    }
                }
                bar = clean;
            }
            saveLists(main, bar, sectionId == 0
                ? "reorder-main" : "reorder-bar");
            adapterUpdate();
        }

        private void saveLists(ArrayList<String> main,
                ArrayList<String> bar, String action) {
            while (bar.size()
                    > com.quanta.chats.QuantaContextMenu.BAR_CAP) {
                main.add(bar.remove(bar.size() - 1));
            }
            for (String key : new ArrayList<String>(main)) {
                if (bar.size()
                        >= com.quanta.chats.QuantaContextMenu.BAR_CAP) {
                    break;
                }
                if (com.quanta.chats.QuantaContextMenu.canBar(key)) {
                    main.remove(key);
                    bar.add(key);
                }
            }
            if (bar.size()
                    != com.quanta.chats.QuantaContextMenu.BAR_CAP) {
                com.quanta.core.QuantaLog.w("QuantaNative",
                    "[context-menu] save rejected bar count="
                    + bar.size() + " action=" + action
                    + " main=" + main + " bar=" + bar);
                bulletin(QuantaStrings.get(
                    "context_menu_bar_needs_four",
                    "Bar must have 4 items"), "error");
                return;
            }
            JSONObject store = readStore();
            String mainJson = new org.json.JSONArray(main).toString();
            String barJson = new org.json.JSONArray(bar).toString();
            try {
                store.put(com.quanta.chats.QuantaContextMenu.ORDER_KEY,
                    mainJson);
                store.put(com.quanta.chats.QuantaContextMenu.BAR_KEY,
                    barJson);
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaNative",
                    "[context-menu] save failed action=" + action, t);
                return;
            }
            writeStore(store);
            clearPreviewCache("ContextMenuPreview");
            com.quanta.core.QuantaClient.applyText(
                com.quanta.chats.QuantaContextMenu.ORDER_KEY, mainJson);
            com.quanta.core.QuantaClient.applyText(
                com.quanta.chats.QuantaContextMenu.BAR_KEY, barJson);
            updateResetVisibility(store);
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[context-menu] order saved action=" + action
                + " modified=" + isModified(main, bar)
                + " main=" + main + " bar=" + bar);
        }

        private boolean isModified(ArrayList<String> main,
                ArrayList<String> bar) {
            return !main.equals(
                com.quanta.chats.QuantaContextMenu.defaultMain())
                || !bar.equals(
                    com.quanta.chats.QuantaContextMenu.defaultBar());
        }

        private void resetOrder() {
            JSONObject store = readStore();
            boolean modified = isModified(
                com.quanta.chats.QuantaContextMenu.mainKeys(store),
                com.quanta.chats.QuantaContextMenu.barKeys(store));
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[context-menu] reset tapped modified=" + modified);
            if (!modified) {
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[context-menu] reset rejected no changes");
                return;
            }
            saveLists(com.quanta.chats.QuantaContextMenu.defaultMain(),
                com.quanta.chats.QuantaContextMenu.defaultBar(), "reset");
            adapterUpdate();
            bulletin(QuantaStrings.get("context_menu_reset_done",
                "Context menu order reset"), "ic_pin");
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[context-menu] reset ok");
        }

        private void updateResetVisibility(JSONObject store) {
            if (resetItem == null || store == null) {
                return;
            }
            boolean modified = isModified(
                com.quanta.chats.QuantaContextMenu.mainKeys(store),
                com.quanta.chats.QuantaContextMenu.barKeys(store));
            resetItem.setVisibility(View.VISIBLE);
            resetItem.setEnabled(modified);
            resetItem.setAlpha(modified ? 1f : 0.35f);
        }

        private void moveItem(String key, boolean toBar) {
            JSONObject store = readStore();
            ArrayList<String> main =
                com.quanta.chats.QuantaContextMenu.mainKeys(store);
            ArrayList<String> bar =
                com.quanta.chats.QuantaContextMenu.barKeys(store);
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[context-menu] move tapped key=" + key
                + " to=" + (toBar ? "bar" : "main")
                + " main=" + main + " bar=" + bar);
            String replaced = null;
            String filled = null;
            if (toBar) {
                if (!com.quanta.chats.QuantaContextMenu.canBar(key)) {
                    com.quanta.core.QuantaLog.w("QuantaNative",
                        "[context-menu] move rejected gated key=" + key);
                    bulletin(QuantaStrings.get("context_menu_main_only",
                        "Main only, cannot move to Bar"), "error");
                    return;
                }
                if (!main.remove(key) || bar.contains(key)) {
                    com.quanta.core.QuantaLog.w("QuantaNative",
                        "[context-menu] move rejected not-main key=" + key);
                    return;
                }
                if (bar.size()
                        >= com.quanta.chats.QuantaContextMenu.BAR_CAP) {
                    replaced = bar.remove(bar.size() - 1);
                    main.add(replaced);
                }
                bar.add(key);
            } else {
                int index = bar.indexOf(key);
                if (index < 0 || main.contains(key)) {
                    com.quanta.core.QuantaLog.w("QuantaNative",
                        "[context-menu] move rejected not-bar key=" + key);
                    return;
                }
                for (String candidate : main) {
                    if (com.quanta.chats.QuantaContextMenu
                            .canBar(candidate)) {
                        filled = candidate;
                        break;
                    }
                }
                if (filled == null) {
                    com.quanta.core.QuantaLog.w("QuantaNative",
                        "[context-menu] move rejected bar needs 4 key="
                        + key + " main=" + main + " bar=" + bar);
                    bulletin(QuantaStrings.get(
                        "context_menu_bar_needs_four",
                        "Bar must have 4 items"), "error");
                    return;
                }
                bar.remove(index);
                main.remove(filled);
                bar.add(index, filled);
                main.add(key);
            }
            saveLists(main, bar, toBar ? "move-to-bar" : "move-to-main");
            adapterUpdate();
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[context-menu] move ok key=" + key
                + " to=" + (toBar ? "bar" : "main")
                + " replaced=" + replaced + " filled=" + filled
                + " main=" + main + " bar=" + bar);
        }

        @Override
        protected void onClick(UItem item, View view, int position,
                float x, float y) {
            if (clickSearchIfExpanded(item)) {
                return;
            }
            final String key = com.quanta.chats.QuantaContextMenu
                .keyForItemId(item.id);
            if (key == null) {
                return;
            }
            JSONObject store = readStore();
            final boolean inBar =
                com.quanta.chats.QuantaContextMenu.barKeys(store)
                    .contains(key);
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[context-menu] row tapped key=" + key
                + " section=" + (inBar ? "bar" : "main"));
            if (!inBar
                    && !com.quanta.chats.QuantaContextMenu.canBar(key)) {
                com.quanta.core.QuantaLog.w("QuantaNative",
                    "[context-menu] move popup rejected gated key=" + key);
                bulletin(QuantaStrings.get("context_menu_main_only",
                    "Main only, cannot move to Bar"), "error");
                return;
            }
            CharSequence[] options = new CharSequence[]{
                QuantaStrings.get(inBar ? "context_menu_move_to_main"
                    : "context_menu_move_to_bar",
                    inBar ? "Move to Main" : "Move to Bar")};
            int[] icons = new int[]{drawableId(inBar
                ? "msg_list" : "msg_pin")};
            boolean shown = QuantaPresets.showGlassSelector(
                getParentActivity(), view, "contextMenuMove", options,
                -1, false, "[context-menu]", icons,
                new java.util.function.IntConsumer() {
                    @Override
                    public void accept(int value) {
                        if (value == 0) {
                            moveItem(key, !inBar);
                        }
                    }
                }, new Runnable() {
                    @Override
                    public void run() {
                        com.quanta.core.QuantaLog.i("QuantaNative",
                            "[context-menu] move popup cancelled key="
                            + key);
                    }
                });
            if (shown) {
                QuantaPresets.trackGlassDrag(getParentActivity(),
                    "[context-menu]", view);
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[context-menu] move popup shown key=" + key
                    + " to=" + (inBar ? "main" : "bar"));
            } else {
                com.quanta.core.QuantaLog.w("QuantaNative",
                    "[context-menu] move popup failed key=" + key);
            }
        }
    }

    public static class PinnedPage extends QuantaNativeSettings
            implements PinnedReactionsPreview.ReorderListener {

        private int[] highlighted = new int[]{-1, -1};
        private ViewPagerFixed pager;
        private FilledTabsView tabsRef;
        private LinearLayout pagerContainer;
        private View baseListView;
        private UniversalRecyclerView chatsList;
        private UniversalRecyclerView channelsList;
        private final ArrayList<java.lang.ref.WeakReference<TextView>>[]
            fieldViews = new ArrayList[2];

        @Override
        public View createView(Context context) {
            View root = super.createView(context);
            try {
                Object baseList = resolveListView();
                if (baseList instanceof View && ((View) baseList).getParent() instanceof ViewGroup) {
                    ViewGroup parent = (ViewGroup) ((View) baseList).getParent();
                    int topPad = ((View) baseList).getPaddingTop();
                    baseListView = (View) baseList;
                    baseListView.setVisibility(View.GONE);
                    pagerContainer = new LinearLayout(context);
                    pagerContainer.setOrientation(LinearLayout.VERTICAL);
                    pagerContainer.setPadding(0, topPad, 0, 0);
                    pagerContainer.setBackgroundColor(themeColor("key_windowBackgroundGray"));
                    tabsRef = new FilledTabsView(context);
                    tabsRef.setTabs(
                        QuantaStrings.getString(QuantaStrings.CHATS, "Chats"),
                        QuantaStrings.getString(QuantaStrings.CHANNELS, "Channels"));
                    tabsRef.setColors(themeColor("key_windowBackgroundGray"),
                        themeColor("key_windowBackgroundWhite"),
                        themeColor("key_windowBackgroundWhiteGrayText2"),
                        themeColor("key_windowBackgroundWhiteBlackText"));
                    tabsRef.setSelected(0);
                    tabsRef.onTabSelected(new Utilities.Callback<Integer>() {
                        @Override
                        public void run(Integer tab) {
                            if (pager != null) {
                                pager.scrollToPosition(tab);
                            }
                        }
                    });
                    LinearLayout.LayoutParams tabsParams = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, dp(context, 48));
                    tabsParams.leftMargin = dp(context, 12);
                    tabsParams.rightMargin = dp(context, 12);
                    pagerContainer.addView(tabsRef, tabsParams);
                    pager = new ViewPagerFixed(context) {
                        @Override
                        public void onTabAnimationUpdate(boolean manual) {
                            if (tabsRef != null) {
                                tabsRef.setSelected(getPositionAnimated());
                            }
                        }
                    };
                    pager.setAdapter(new ViewPagerFixed.Adapter() {
                        @Override
                        public int getItemCount() {
                            return 2;
                        }

                        @Override
                        public int getItemViewType(int position) {
                            return position;
                        }

                        @Override
                        public View createView(int viewType) {
                            boolean isChannel = viewType == 1;
                            FrameLayout page = new FrameLayout(context);
                            page.setBackgroundColor(themeColor("key_windowBackgroundGray"));
                            UniversalRecyclerView list = buildPageList(isChannel);
                            page.addView(list, new FrameLayout.LayoutParams(
                                FrameLayout.LayoutParams.MATCH_PARENT,
                                FrameLayout.LayoutParams.MATCH_PARENT));
                            if (isChannel) {
                                channelsList = list;
                            } else {
                                chatsList = list;
                            }
                            return page;
                        }

                        @Override
                        public void bindView(View view, int position, int viewType) {
                        }
                    });
                    pagerContainer.addView(pager, new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.MATCH_PARENT, 1f));
                    parent.addView(pagerContainer, 0);
                }
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaNative", "pinned pager failed", t);
            }
            return root;
        }

        private UniversalRecyclerView buildPageList(final boolean isChannel) {
            UniversalRecyclerView list = new UniversalRecyclerView(this,
                new Utilities.Callback2<ArrayList<UItem>, UniversalAdapter>() {
                    @Override
                    public void run(ArrayList<UItem> items, UniversalAdapter adapter) {
                        fillSectionPage(items, isChannel);
                    }
                },
                new Utilities.Callback5<UItem, View, Integer, Float, Float>() {
                    @Override
                    public void run(UItem item, View view, Integer position, Float x, Float y) {
                        onClick(item, view, position, x, y);
                    }
                },
                new Utilities.Callback5Return<UItem, View, Integer, Float, Float, Boolean>() {
                    @Override
                    public Boolean run(UItem item, View view, Integer position, Float x, Float y) {
                        return false;
                    }
                });
            list.setSections();
            list.setClipToPadding(false);
            return list;
        }

        private void syncSearchMode() {
            if (pagerContainer == null || baseListView == null) {
                return;
            }
            baseListView.setVisibility(searchExpanded ? View.VISIBLE : View.GONE);
            pagerContainer.setVisibility(searchExpanded ? View.GONE : View.VISIBLE);
        }

        @Override
        protected void adapterUpdate(boolean animate) {
            syncSearchMode();
            if (searchExpanded) {
                super.adapterUpdate(animate);
                return;
            }
            updatePageAdapters(animate);
        }

        private void updatePageAdapters(boolean animated) {
            try {
                if (chatsList != null && chatsList.adapter != null) {
                    chatsList.adapter.update(animated);
                }
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaNativeSettings", "updatePageAdapters: caught Throwable", ignored);
            }
            try {
                if (channelsList != null && channelsList.adapter != null) {
                    channelsList.adapter.update(animated);
                }
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaNativeSettings", "updatePageAdapters: caught Throwable", ignored);
            }
        }

        @Override
        public boolean onBackPressed(boolean invoked) {
            if (pager != null && pager.getCurrentPosition() == 1 && !hasShownSheet()) {
                if (invoked) {
                    pager.scrollToPosition(0);
                }
                return false;
            }
            return super.onBackPressed(invoked);
        }

        @Override
        public boolean canBeginSlide() {
            return pager == null || pager.getCurrentPosition() == 0;
        }

        private View pagePreview(boolean isChannel, boolean enabled) {
            String cacheKey = "PinnedReactionsPreview:page:" + isChannel + enabled
                + previewKeySuffixOnce();
            View cached = cachedPreview(cacheKey);
            if (cached != null) {
                return cached;
            }
            boolean perf = com.quanta.core.QuantaPerf.enabled;
            long perfStart = System.nanoTime();
            try {
                View view = buildPinnedReactionsPreview(getParentActivity(),
                    isChannel, enabled);
                if (view == null) {
                    return null;
                }
                PreviewSupport.disableTouchRecursive(view);
                putPreview(cacheKey, view);
                return view;
            } finally {
                if (perf) {
                    com.quanta.core.QuantaPerf.record("settingsPreviewBuild",
                        System.nanoTime() - perfStart);
                }
            }
        }

        @Override
        protected View buildPinnedReactionsPreview(Context ctx, boolean isChannel, boolean enabled) {
            return new PinnedReactionsPreview(ctx,
                QuantaStrings.getString(QuantaStrings.PIN_REACTIONS_INFO,
                    "You can pin reactions from any pack"),
                reactions(readStore(), isChannel), enabled,
                highlighted[isChannel ? 1 : 0]);
        }

        @Override
        public String getTitle() {
            return QuantaStrings.getString(QuantaStrings.PINNED_REACTIONS, "Pinned Reactions");
        }

        private org.json.JSONArray reactions(JSONObject store, boolean isChannel) {
            try {
                return new org.json.JSONArray(store.optString(
                    isChannel ? "pinned_reactions_channels" : "pinned_reactions_chats", "[]"));
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaNativeSettings", "reactions: caught Throwable", t);
                return new org.json.JSONArray();
            }
        }

        private void saveReactions(boolean isChannel, org.json.JSONArray list) {
            saveReactions(isChannel, list, true);
        }

        private void saveReactions(boolean isChannel,
                org.json.JSONArray list, boolean clearPreview) {
            String key = isChannel ? "pinned_reactions_channels" : "pinned_reactions_chats";
            JSONObject store = readStore();
            try {
                store.put(key, list.toString());
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaNativeSettings", "saveReactions: caught Throwable", t);
            }
            writeStore(store);
            if (clearPreview) {
                clearPreviewCache("PinnedReactionsPreview");
            }
            com.quanta.core.QuantaClient.applyText(key, list.toString());
        }

        @Override
        protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
            if (fillSearchIfExpanded(items)) {
                return;
            }
            if (!collectingSearch) {
                QuantaNewBadge.hideNew(getParentActivity(), QuantaNewBadge.PINNED);
            }
            JSONObject store = readStore();
            fillSection(items, store, false);
            fillSection(items, store, true);
            items.add(UItem.asShadow(QuantaStrings.get("pinned_reactions_field_info",
                "Tap the field to open the emoji keyboard, type up to 7 emojis. Long press a reaction in the preview menu and drag to reorder")));
        }

        private void fillSectionPage(ArrayList<UItem> items, boolean isChannel) {
            if (fillSearchIfExpanded(items)) {
                return;
            }
            fillSectionBody(items, readStore(), isChannel);
            items.add(UItem.asShadow(QuantaStrings.get("pinned_reactions_field_info",
                "Tap the field to open the emoji keyboard, type up to 7 emojis. Long press a reaction in the preview menu and drag to reorder")));
        }

        private void fillSection(ArrayList<UItem> items, JSONObject store, boolean isChannel) {
            items.add(UItem.asHeader(QuantaStrings.getString(
                isChannel ? QuantaStrings.CHANNELS : QuantaStrings.CHATS,
                isChannel ? "Channels" : "Chats")));
            fillSectionBody(items, store, isChannel);
        }

        private void fillSectionBody(ArrayList<UItem> items, JSONObject store, boolean isChannel) {
            String enableKey = isChannel
                ? "pinned_reactions_enabled_channels" : "pinned_reactions_enabled_chats";
            boolean enabled = "true".equals(store.optString(enableKey, "true"));
            View previewView = collectingSearch ? null
                : pagePreview(isChannel, enabled);
            if (previewView instanceof PinnedReactionsPreview) {
                ((PinnedReactionsPreview) previewView).bindReorderListener(
                    this, isChannel, QuantaStrings.get(
                        "pinned_reactions_drag_info",
                        "Long press and drag to reorder"));
            }
            UItem preview = previewView == null ? null
                : UItem.asCustom(System.identityHashCode(previewView) & 0x7FFFFFFF,
                    previewView);
            if (preview != null) {
                items.add(preview);
            }
            UItem toggle = UItem.asCheck(isChannel ? 2 : 1, QuantaStrings.get(
                isChannel ? "channels_switch" : "chats_switch",
                isChannel ? "Enable Pinned Reactions in Channels"
                    : "Enable Pinned Reactions in Chats"));
            toggle.setChecked(enabled);
            items.add(toggle);
            UItem field = reactionFieldItem(store, isChannel);
            if (field != null) {
                items.add(field);
            }
        }

        private int selectedAccount() {
            return UserConfig.selectedAccount;
        }

        private boolean isPremium() {
            try {
                return UserConfig.getInstance(selectedAccount()).isPremium();
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaNativeSettings", "isPremium: caught Throwable", t);
                return false;
            }
        }

        private String canonicalReaction(String emoticon) {
            try {
                Class<?> controllerClass = Class.forName("org.telegram.messenger.MediaDataController");
                Object controller = controllerClass.getMethod("getInstance", int.class)
                    .invoke(null, selectedAccount());
                Object enabled = controller.getClass().getMethod("getEnabledReactionsList")
                    .invoke(controller);
                if (enabled != null) {
                    String wanted = emoticon.replace("\uFE0F", "");
                    java.util.List<?> list = (java.util.List<?>) enabled;
                    for (Object avail : list) {
                        Object reaction = avail == null ? null
                            : avail.getClass().getField("reaction").get(avail);
                        if (reaction instanceof String
                                && wanted.equals(((String) reaction).replace("\uFE0F", ""))) {
                            if (!emoticon.equals(reaction)) {
                                com.quanta.core.QuantaClient.i("[pinned-reactions] canonicalized"
                                    + " picker=" + emoticon.codePoints().count()
                                    + " reaction=" + ((String) reaction).codePoints().count());
                            }
                            return (String) reaction;
                        }
                    }
                }
                return isPremium() ? emoticon : null;
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaNativeSettings", "canonicalReaction: caught Throwable", t);
                return emoticon;
            }
        }

        private CharSequence fieldText(JSONObject store, boolean isChannel,
                Paint.FontMetricsInt fm) {
            org.json.JSONArray list = reactions(store, isChannel);
            SpannableStringBuilder sb = new SpannableStringBuilder();
            int standard = 0;
            int custom = 0;
            for (int i = 0; i < list.length(); i++) {
                JSONObject reaction = list.optJSONObject(i);
                if (reaction == null) {
                    continue;
                }
                long documentId = reaction.optLong("document_id");
                if (documentId != 0) {
                    int at = sb.length();
                    sb.append("\uFFFC");
                    try {
                        Object span = Class.forName(
                            "org.telegram.ui.Components.AnimatedEmojiSpan")
                            .getConstructor(long.class, Paint.FontMetricsInt.class)
                            .newInstance(documentId, fm);
                        sb.setSpan(span, at, at + 1,
                            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                        custom++;
                    } catch (Throwable t) {
                        com.quanta.core.QuantaLog.w("QuantaNative",
                            "[pinned-reactions] field custom span failed"
                            + " documentId=" + documentId + " cause=" + t);
                    }
                } else if (reaction.has("emoticon")) {
                    sb.append(reaction.optString("emoticon"));
                    standard++;
                }
            }
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[pinned-reactions] field channel=" + isChannel
                + " standard=" + standard + " custom=" + custom);
            return sb;
        }

        private void appendFieldReaction(boolean isChannel, String emoticon, long documentId) {
            org.json.JSONArray list = reactions(readStore(), isChannel);
            if (list.length() >= 7) {
                bulletin(QuantaStrings.get("pinned_reactions_max", "You can pin up to 7 reactions"), "ic_pin");
                return;
            }
            try {
                if (documentId != 0) {
                    if (!isPremium()) {
                        bulletin(QuantaStrings.getString(QuantaStrings.PREMIUM_REQUIRED, "Premium required"),
                            "star_premium_2");
                        return;
                    }
                    for (int i = 0; i < list.length(); i++) {
                        JSONObject reaction = list.optJSONObject(i);
                        if (reaction != null && reaction.optLong("document_id") == documentId) {
                            bulletin(QuantaStrings.getString(QuantaStrings.ALREADY_PINNED, "Already pinned"), "ic_pin");
                            return;
                        }
                    }
                    list.put(new JSONObject().put("document_id", documentId));
                } else if (emoticon != null) {
                    emoticon = canonicalReaction(emoticon);
                    if (emoticon == null) {
                        bulletin(QuantaStrings.getString(QuantaStrings.REACTION_NOT_ALLOWED,
                            "This emoji can't be used as reaction"), "ic_pin");
                        return;
                    }
                    for (int i = 0; i < list.length(); i++) {
                        JSONObject reaction = list.optJSONObject(i);
                        if (reaction != null && emoticon.equals(reaction.optString("emoticon"))) {
                            bulletin(QuantaStrings.getString(QuantaStrings.ALREADY_PINNED, "Already pinned"), "ic_pin");
                            return;
                        }
                    }
                    list.put(new JSONObject().put("emoticon", emoticon));
                } else {
                    return;
                }
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaNative", "field append failed", t);
                return;
            }
            saveReactions(isChannel, list);
            adapterUpdate();
        }

        private void deleteLastFieldEmoji(boolean isChannel) {
            org.json.JSONArray list = reactions(readStore(), isChannel);
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[pinned-reactions] backspace tapped channel=" + isChannel
                + " count=" + list.length());
            if (list.length() == 0) {
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[pinned-reactions] backspace ignored empty channel="
                    + isChannel);
                return;
            }
            JSONObject removed = list.optJSONObject(list.length() - 1);
            list.remove(list.length() - 1);
            saveReactions(isChannel, list);
            adapterUpdate();
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[pinned-reactions] backspace removed channel=" + isChannel
                + " custom=" + (removed != null
                    && removed.optLong("document_id") != 0)
                + " remaining=" + list.length());
        }

        @Override
        public boolean onPinnedReactionsReorderCommit(boolean isChannel,
                int from, int to, String expectedOrder) {
            org.json.JSONArray list = reactions(readStore(), isChannel);
            try {
                if (!list.toString().equals(expectedOrder)
                        || from < 0 || to < 0 || from >= list.length()
                        || to >= list.length() || from == to) {
                    com.quanta.core.QuantaLog.w("QuantaNative",
                        "[pinned-reactions] menu drag reorder failed channel="
                        + isChannel + " from=" + from + " to=" + to
                        + " cause=stale order");
                    clearPreviewCache("PinnedReactionsPreview");
                    return false;
                }
                org.json.JSONArray next = new org.json.JSONArray();
                JSONObject moved = list.optJSONObject(from);
                ArrayList<JSONObject> order = new ArrayList<JSONObject>();
                for (int i = 0; i < list.length(); i++) {
                    if (i != from) {
                        order.add(list.optJSONObject(i));
                    }
                }
                order.add(to, moved);
                for (JSONObject entry : order) {
                    next.put(entry);
                }
                if (next.length() != list.length() || moved == null) {
                    throw new IllegalStateException("reorder length "
                        + next.length() + " expected " + list.length());
                }
                saveReactions(isChannel, next, false);
                boolean fieldSynced = syncField(isChannel);
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[pinned-reactions] menu drag field sync on commit channel="
                    + isChannel + " synced=" + fieldSynced);
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[pinned-reactions] menu drag reorder saved channel="
                    + isChannel + " from=" + from + " to=" + to
                    + " order=" + next);
                return true;
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaNative",
                    "[pinned-reactions] menu drag reorder failed channel="
                    + isChannel + " from=" + from + " to=" + to, t);
                clearPreviewCache("PinnedReactionsPreview");
                return false;
            }
        }

        @Override
        public void onPinnedReactionsReorderSettled(boolean isChannel,
                int from, int to, boolean committed) {
            if (!committed) {
                com.quanta.core.QuantaLog.w("QuantaNative",
                    "[pinned-reactions] menu drag settled uncommitted"
                    + " channel=" + isChannel + " from=" + from
                    + " to=" + to + " full refresh");
                adapterUpdate();
                return;
            }
            boolean synced = syncField(isChannel);
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[pinned-reactions] menu drag field sync only channel="
                + isChannel + " from=" + from + " to=" + to
                + " synced=" + synced);
        }

        private boolean syncField(boolean isChannel) {
            ArrayList<java.lang.ref.WeakReference<TextView>> views =
                fieldViews[isChannel ? 1 : 0];
            if (views == null) {
                return false;
            }
            boolean synced = false;
            for (int i = views.size() - 1; i >= 0; i--) {
                TextView field = views.get(i).get();
                if (field == null) {
                    views.remove(i);
                } else if (field.isAttachedToWindow()) {
                    field.setText(fieldText(readStore(), isChannel,
                        field.getPaint().getFontMetricsInt()));
                    field.invalidate();
                    synced = true;
                }
            }
            return synced;
        }

        private UItem reactionFieldItem(JSONObject store, final boolean isChannel) {
            try {
                Context ctx = getParentActivity();
                FrameLayout cell = new FrameLayout(ctx);
                TextView text;
                try {
                    text = (TextView) Class.forName(
                        "org.telegram.ui.Components.AnimatedEmojiSpan$TextViewEmojis")
                        .getConstructor(Context.class).newInstance(ctx);
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.w("QuantaNative",
                        "[pinned-reactions] field TextViewEmojis unavailable"
                        + " cause=" + t);
                    text = new TextView(ctx);
                }
                text.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
                text.setSingleLine(true);
                text.setEllipsize(android.text.TextUtils.TruncateAt.END);
                text.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                text.setPadding(dp(ctx, 21), 0, dp(ctx, 21), 0);
                text.setTextColor(themeColor("key_windowBackgroundWhiteBlackText"));
                text.setHintTextColor(themeColor("key_windowBackgroundWhiteHintText"));
                text.setHint(QuantaStrings.get("pinned_reactions_field_hint",
                    "Type up to 7 emojis"));
                text.setText(fieldText(store, isChannel,
                    text.getPaint().getFontMetricsInt()));
                if (fieldViews[isChannel ? 1 : 0] == null) {
                    fieldViews[isChannel ? 1 : 0] =
                        new ArrayList<java.lang.ref.WeakReference<TextView>>();
                }
                fieldViews[isChannel ? 1 : 0].add(
                    new java.lang.ref.WeakReference<TextView>(text));
                View.OnClickListener openSheet = new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        com.quanta.core.QuantaLog.i("QuantaNative",
                            "[pinned-reactions] field tapped channel="
                            + isChannel);
                        emojiFieldSheet(isChannel);
                    }
                };
                text.setClickable(true);
                text.setOnClickListener(openSheet);
                cell.addView(text, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 50)));
                cell.setClickable(true);
                cell.setOnClickListener(openSheet);
                UItem item = UItem.asCustom(isChannel ? 600 : 500, cell);
                item.setSearchable(this);
                return item;
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaNative", "reaction field failed", t);
                return null;
            }
        }

        private void emojiFieldSheet(final boolean isChannel) {
            openEmojiPickerSheet(new EmojiPickerCallback() {
                @Override
                public void onEmojiSelected(String emoticon, long documentId) {
                    appendFieldReaction(isChannel, emoticon, documentId);
                }

                @Override
                public void onBackspace() {
                    deleteLastFieldEmoji(isChannel);
                }
            }, "pinned-reactions");
        }

        @Override
        protected void onClick(UItem item, View view, int position, float x, float y) {
            if (clickSearchIfExpanded(item)) {
                return;
            }
            boolean isChannel = item.id == 2;
            if (item.id == 1 || item.id == 2) {
                String key = isChannel
                    ? "pinned_reactions_enabled_channels" : "pinned_reactions_enabled_chats";
                boolean value = !item.checked;
                item.setChecked(value);
                JSONObject store = readStore();
                try {
                    store.put(key, value ? "true" : "false");
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.e("QuantaNativeSettings", "onClick: caught Throwable", t);
                }
                writeStore(store);
                com.quanta.core.QuantaClient.applyText(key, value ? "true" : "false");
                    clearPreviewCache("PinnedReactionsPreview");
                adapterUpdate();
            }
        }
    }

    public static class PinnedEmojisPage extends QuantaNativeSettings {

        @Override
        public String getTitle() {
            return QuantaStrings.get("pinned_emojis", "Pinned Emojis");
        }

        private org.json.JSONArray pinnedEmojis(JSONObject store) {
            try {
                org.json.JSONArray raw = new org.json.JSONArray(
                    store.optString("pinned_emojis", "[]"));
                org.json.JSONArray result = new org.json.JSONArray();
                for (int i = 0; i < raw.length() && result.length() < 25; i++) {
                    String value = raw.optString(i, "");
                    boolean duplicate = false;
                    for (int j = 0; j < result.length(); j++) {
                        if (value.equals(result.optString(j))) {
                            duplicate = true;
                            break;
                        }
                    }
                    if (validPinnedEmoji(value) && !duplicate) {
                        result.put(value);
                    }
                }
                return result;
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaNative",
                    "[pinned-emojis] list parse failed", t);
                return new org.json.JSONArray();
            }
        }

        private boolean validPinnedEmoji(String value) {
            if (value == null || value.isEmpty() || value.length() > 32) {
                return false;
            }
            if (!value.startsWith("animated_")) {
                return true;
            }
            if (value.length() == 9) {
                return false;
            }
            for (int i = 9; i < value.length(); i++) {
                if (!Character.isDigit(value.charAt(i))) {
                    return false;
                }
            }
            return true;
        }

        private void savePinnedEmojis(org.json.JSONArray list, String action) {
            JSONObject store = readStore();
            try {
                store.put("pinned_emojis", list.toString());
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaNative",
                    "[pinned-emojis] save failed action=" + action, t);
                return;
            }
            writeStore(store);
            com.quanta.core.QuantaClient.applyText("pinned_emojis", list.toString());
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[pinned-emojis] saved action=" + action
                + " count=" + list.length());
        }

        private CharSequence fieldText(JSONObject store,
                Paint.FontMetricsInt fm) {
            org.json.JSONArray list = pinnedEmojis(store);
            SpannableStringBuilder text = new SpannableStringBuilder();
            int standard = 0;
            int custom = 0;
            for (int i = 0; i < list.length(); i++) {
                String value = list.optString(i, "");
                if (value.startsWith("animated_")) {
                    try {
                        long documentId = Long.parseLong(
                            value.substring("animated_".length()));
                        int at = text.length();
                        text.append("\uFFFC");
                        Object span = Class.forName(
                            "org.telegram.ui.Components.AnimatedEmojiSpan")
                            .getConstructor(long.class, Paint.FontMetricsInt.class)
                            .newInstance(documentId, fm);
                        text.setSpan(span, at, at + 1,
                            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                        custom++;
                    } catch (Throwable t) {
                        com.quanta.core.QuantaLog.w("QuantaNative",
                            "[pinned-emojis] field custom span failed cause=" + t);
                    }
                } else if (!value.isEmpty()) {
                    text.append(value);
                    standard++;
                }
            }
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[pinned-emojis] field standard=" + standard
                + " custom=" + custom);
            return text;
        }

        private UItem fieldItem(JSONObject store) {
            if (collectingSearch) {
                UItem item = UItem.asButton(3,
                    QuantaStrings.get("pinned_emojis_add_hint",
                        "Add an emoji..."), "");
                item.setSearchable(this);
                item.setLinkAlias("pinnedEmojisField", this);
                return item;
            }
            try {
                Context ctx = getParentActivity();
                FrameLayout cell = new FrameLayout(ctx);
                TextView text;
                try {
                    text = (TextView) Class.forName(
                        "org.telegram.ui.Components.AnimatedEmojiSpan$TextViewEmojis")
                        .getConstructor(Context.class).newInstance(ctx);
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.w("QuantaNative",
                        "[pinned-emojis] field TextViewEmojis unavailable cause=" + t);
                    text = new TextView(ctx);
                }
                int count = pinnedEmojis(store).length();
                text.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
                text.setSingleLine(false);
                text.setMaxLines(3);
                text.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                text.setPadding(dp(ctx, 21), dp(ctx, 6), dp(ctx, 21), dp(ctx, 6));
                text.setTextColor(themeColor("key_windowBackgroundWhiteBlackText"));
                text.setHintTextColor(themeColor("key_windowBackgroundWhiteHintText"));
                text.setHint(QuantaStrings.get("pinned_emojis_add_hint",
                    "Add an emoji..."));
                text.setText(fieldText(store, text.getPaint().getFontMetricsInt()));
                text.setContentDescription(QuantaStrings.get(
                    "pinned_emojis_add_hint", "Add an emoji..."));
                View.OnClickListener openSheet = new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
                        com.quanta.core.QuantaLog.i("QuantaNative",
                            "[pinned-emojis] field tapped");
                        openEmojiPickerSheet(new EmojiPickerCallback() {
                            @Override
                            public void onEmojiSelected(String emoticon,
                                    long documentId) {
                                appendPinnedEmoji(emoticon, documentId);
                            }

                            @Override
                            public void onBackspace() {
                                deleteLastPinnedEmoji();
                            }
                        }, "pinned-emojis");
                    }
                };
                text.setClickable(true);
                text.setOnClickListener(openSheet);
                cell.addView(text, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    dp(ctx, count <= 10 ? 50 : count <= 20 ? 86 : 122)));
                cell.setClickable(true);
                cell.setOnClickListener(openSheet);
                UItem item = UItem.asCustom(3, cell);
                item.setSearchable(this);
                item.setLinkAlias("pinnedEmojisField", this);
                return item;
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaNative",
                    "[pinned-emojis] field failed", t);
                return null;
            }
        }

        private void appendPinnedEmoji(String emoticon, long documentId) {
            String value = documentId != 0 ? "animated_" + documentId : emoticon;
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[pinned-emojis] add tapped custom=" + (documentId != 0));
            if (value == null || value.isEmpty()) {
                com.quanta.core.QuantaLog.w("QuantaNative",
                    "[pinned-emojis] add rejected empty");
                return;
            }
            org.json.JSONArray list = pinnedEmojis(readStore());
            if (list.length() >= 25) {
                com.quanta.core.QuantaLog.w("QuantaNative",
                    "[pinned-emojis] add rejected max count=" + list.length());
                bulletin(QuantaStrings.get("pinned_emojis_max",
                    "You can pin up to 25 emojis"), "ic_pin");
                return;
            }
            for (int i = 0; i < list.length(); i++) {
                if (value.equals(list.optString(i))) {
                    com.quanta.core.QuantaLog.w("QuantaNative",
                        "[pinned-emojis] add rejected duplicate custom="
                        + (documentId != 0));
                    bulletin(QuantaStrings.getString(
                        QuantaStrings.ALREADY_PINNED, "Already pinned"), "ic_pin");
                    return;
                }
            }
            list.put(value);
            savePinnedEmojis(list, "add");
            adapterUpdate();
            if (!readStore().optBoolean("enable_pinned_emojis", false)) {
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[pinned-emojis] add while disabled bulletin shown count="
                    + list.length());
                bulletinAction(QuantaStrings.get(
                    "pinned_emojis_enable_bulletin",
                    "Enable Pinned Emojis to use them in the keyboard"),
                    "ic_pin", QuantaStrings.get(
                        "pinned_emojis_enable_action", "Enable"),
                    new Runnable() {
                        @Override
                        public void run() {
                            com.quanta.core.QuantaLog.i("QuantaNative",
                                "[pinned-emojis] bulletin enable tapped");
                            applyToggle("enable_pinned_emojis", true);
                            adapterUpdate();
                            com.quanta.core.QuantaLog.i("QuantaNative",
                                "[pinned-emojis] bulletin enable ok enabled="
                                + readStore().optBoolean(
                                    "enable_pinned_emojis", false));
                        }
                    });
            }
        }

        private void deleteLastPinnedEmoji() {
            org.json.JSONArray list = pinnedEmojis(readStore());
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[pinned-emojis] backspace tapped count=" + list.length());
            if (list.length() == 0) {
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[pinned-emojis] backspace ignored empty");
                return;
            }
            String removed = list.optString(list.length() - 1, "");
            list.remove(list.length() - 1);
            savePinnedEmojis(list, "backspace");
            adapterUpdate();
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[pinned-emojis] backspace removed custom="
                + removed.startsWith("animated_")
                + " remaining=" + list.length());
        }

        private void updatePinnedEmojis() {
            JSONObject store = readStore();
            boolean enabled = store.optBoolean("enable_pinned_emojis", false);
            boolean hideRecent = store.optBoolean("hide_recent_emojis", false);
            int count = pinnedEmojis(store).length();
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[pinned-emojis] update tapped enabled=" + enabled
                + " hideRecent=" + hideRecent + " count=" + count);
            try {
                com.quanta.core.QuantaClient.applyToggle("enable_pinned_emojis", enabled);
                com.quanta.core.QuantaClient.applyToggle("hide_recent_emojis", hideRecent);
                com.quanta.core.QuantaClient.applyText("pinned_emojis",
                    pinnedEmojis(store).toString());
                java.lang.reflect.Field version = Class.forName(
                    "org.telegram.messenger.Emoji")
                    .getField("recentEmojiVersion");
                version.setInt(null, version.getInt(null) + 1);
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[pinned-emojis] update ok recentVersion="
                    + version.getInt(null));
                bulletin(QuantaStrings.get("pinned_emojis_updated",
                    "Pinned emojis updated"), "ic_pin");
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaNative",
                    "[pinned-emojis] update failed", t);
                bulletin(QuantaStrings.get("pinned_emojis_update_failed",
                    "Could not update pinned emojis"), "ic_pin");
            }
        }

        @Override
        protected void fillItems(ArrayList<UItem> items,
                UniversalAdapter adapter) {
            if (fillSearchIfExpanded(items)) {
                return;
            }
            if (!collectingSearch && !QuantaNewBadge.isSeen(
                    getParentActivity(), QuantaNewBadge.PINNED_EMOJIS)) {
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[pinned-emojis] NEW badge cleared on page open");
                QuantaNewBadge.hideNew(getParentActivity(),
                    QuantaNewBadge.PINNED_EMOJIS);
            }
            JSONObject store = readStore();
            UItem enable = UItem.asCheck(1, QuantaStrings.get(
                "enable_pinned_emojis", "Enable Pinned Emojis"));
            enable.setChecked(store.optBoolean("enable_pinned_emojis", false));
            enable.setSearchable(this);
            enable.setLinkAlias("enablePinnedEmojis", this);
            items.add(enable);
            items.add(UItem.asShadow(QuantaStrings.get("pin_emojis_info",
                "You can pin emojis from any pack.")));
            items.add(UItem.asHeader(QuantaStrings.get(
                "pinned_emojis", "Pinned Emojis")));
            UItem field = fieldItem(store);
            if (field != null) {
                items.add(field);
            }
            UItem hide = UItem.asCheck(2, QuantaStrings.get(
                "hide_recent_emojis", "Hide Recent Emojis"));
            hide.setChecked(store.optBoolean("hide_recent_emojis", false));
            hide.setSearchable(this);
            hide.setLinkAlias("hideRecentEmojis", this);
            items.add(hide);
            items.add(UItem.asShadow(QuantaStrings.get(
                "hide_recent_emojis_info",
                "You can hide the list of recent emoji and show only the pinned ones by activating this option.")));
            UItem update = UItem.asButton(4, QuantaStrings.get(
                "update_pinned_emojis", "Update Pinned Emojis"), "");
            update.accent();
            update.setSearchable(this);
            update.setLinkAlias("updatePinnedEmojis", this);
            items.add(update);
            items.add(UItem.asShadow(null));
        }

        @Override
        protected void onClick(final UItem item, View view, int position,
                float x, float y) {
            if (clickSearchIfExpanded(item)) {
                return;
            }
            if (item.id == 1 || item.id == 2) {
                final String key = item.id == 1
                    ? "enable_pinned_emojis" : "hide_recent_emojis";
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[pinned-emojis] toggle tapped key=" + key
                    + " checked=" + item.checked);
                toggleItem(item, view, new Consumer<Boolean>() {
                    @Override
                    public void accept(Boolean value) {
                        applyToggle(key, value);
                        JSONObject store = readStore();
                        com.quanta.core.QuantaLog.i("QuantaNative",
                            "[pinned-emojis] toggle saved key=" + key
                            + " value=" + value
                            + " enabled=" + store.optBoolean(
                                "enable_pinned_emojis", false)
                            + " hideRecent=" + store.optBoolean(
                                "hide_recent_emojis", false)
                            + " count=" + pinnedEmojis(store).length());
                    }
                });
                return;
            }
            if (item.id == 4) {
                updatePinnedEmojis();
            }
        }
    }

    public static class OthersPage extends QuantaNativeSettings {

        private View upiCell;
        private String reportsPrefetchAccount;
        private String upiKey;
        private static Bitmap upiBitmap;
        private static String upiGateLog;
        private View supportCell;
        private String supportKey;
        private static java.lang.reflect.Method colorfulIconMethod;
        private static boolean colorfulIconChecked;

        private static final String upiSvgBase64 =
            "PD94bWwgdmVyc2lvbj0iMS4wIiBlbmNvZGluZz0iVVRGLTgiPz48c3ZnIGlkPSJMYXllcl8xIiBkYXRhLW5hbWU9IkxheWVyIDEiIHhtbG5zPSJodHRwOi8vd3d3LnczLm9yZy8yMDAwL3N2ZyIgdmlld0JveD0iMCAwIDQzMiAyMTYiPiAgPHJlY3Qgd2lkdGg9IjQzMiIgaGVpZ2h0PSIyMTYiIHN0eWxlPSJmaWxsOiBub25lOyIvPiAgPGc+ICAgIDxnPiAgICAgIDxwYXRoIGQ9Ik0zMy45OCwxNTQuOTNoMi43N2wtMi41NywxMC43NWMtLjM4LDEuNTktLjMxLDIuOC4yMiwzLjYuNTMuOCwxLjUxLDEuMiwyLjk0LDEuMnMyLjU5LS40LDMuNS0xLjJjLjkxLS44LDEuNTYtMiwxLjk0LTMuNmwyLjU3LTEwLjc1aDIuODFsLTIuNjQsMTEuMDJjLS41NywyLjM5LTEuNTksNC4xOS0zLjA2LDUuMzctMS40NiwxLjE5LTMuMzgsMS43OC01Ljc1LDEuNzhzLTQtLjU5LTQuODktMS43OGMtLjg5LTEuMTgtMS4wNC0yLjk4LS40Ny01LjM4bDIuNjQtMTEuMDJaIiBzdHlsZT0iZmlsbDogIzcxNzE2ZjsiLz4gICAgICA8cGF0aCBkPSJNNDcuNzcsMTcyLjY0bDQuNDEtMTguNDEsOC4zNywxMC44MmMuMjIuMy40NS42My42Ny45OC4yMi4zNS40NS43NC42OCwxLjE3bDIuOTQtMTIuMjdoMi41OWwtNC40LDE4LjM5LTguNTUtMTEuMDJjLS4yMy0uMy0uNDQtLjYxLS42NC0uOTQtLjItLjMzLS4zOC0uNjgtLjU1LTEuMDRsLTIuOTUsMTIuMzFoLTIuNThaIiBzdHlsZT0iZmlsbDogIzcxNzE2ZjsiLz4gICAgICA8cGF0aCBkPSJNNjcuMjEsMTcyLjY0bDQuMjQtMTcuN2gyLjhsLTQuMjQsMTcuN2gtMi44WiIgc3R5bGU9ImZpbGw6ICM3MTcxNmY7Ii8+ICAgICAgPHBhdGggZD0iTTc0LjA1LDE3Mi42NGw0LjI0LTE3LjdoOS42M2wtLjU4LDIuNDRoLTYuODNsLTEuMDYsNC40MWg2LjgzbC0uNiwyLjUzaC02LjgzbC0xLjk5LDguMzJoLTIuOFoiIHN0eWxlPSJmaWxsOiAjNzE3MTZmOyIvPiAgICAgIDxwYXRoIGQ9Ik04Ni43NywxNzIuNjRsNC4yNC0xNy43aDIuOGwtNC4yNCwxNy43aC0yLjhaIiBzdHlsZT0iZmlsbDogIzcxNzE2ZjsiLz4gICAgICA8cGF0aCBkPSJNOTMuNjEsMTcyLjY0bDQuMjQtMTcuN2g5LjYzbC0uNTgsMi40NGgtNi44M2wtMS4wNiw0LjQ0aDYuODNsLS42LDIuNTNoLTYuODNsLTEuMzcsNS43Mmg2LjgzbC0uNjIsMi41OGgtOS42M1oiIHN0eWxlPSJmaWxsOiAjNzE3MTZmOyIvPiAgICAgIDxwYXRoIGQ9Ik0xMDYuNDUsMTcyLjY0bDQuMjQtMTcuN2gzLjc4YzIuNDYsMCw0LjE2LjEzLDUuMS4zOC45NC4yNSwxLjcyLjY4LDIuMzMsMS4yOC44MS43OCwxLjMzLDEuNzksMS41NSwzLjAxLjIyLDEuMjMuMTQsMi42Mi0uMjMsNC4yLS4zOCwxLjU3LS45NywyLjk2LTEuNzcsNC4xOC0uOCwxLjIxLTEuOCwyLjIxLTIuOTksMy0uOS42LTEuODYsMS4wMi0yLjg4LDEuMjgtMS4wMi4yNS0yLjU1LjM4LTQuNTkuMzhoLTQuNTRaTTEwOS44OCwxNzAuMDRoMi4zNmMxLjMsMCwyLjI5LS4wOSwyLjk4LS4yNy42OS0uMTgsMS4zMi0uNDgsMS45MS0uOS43OS0uNTcsMS40NS0xLjI4LDEuOTgtMi4xMy41My0uODUuOTMtMS44NCwxLjItMi45Ny4yNy0xLjEzLjM0LTIuMTIuMjItMi45Ny0uMTItLjg1LS40NC0xLjU2LS45Ni0yLjE0LS4zOS0uNDItLjktLjcyLTEuNTQtLjktLjY0LS4xOC0xLjY4LS4yNy0zLjEyLS4yN2gtMi4wM2wtMywxMi41M1oiIHN0eWxlPSJmaWxsOiAjNzE3MTZmOyIvPiAgICAgIDxwYXRoIGQ9Ik0xMzYuMTQsMTY0LjY5bC0xLjksNy45NWgtMi42M2w0LjI0LTE3LjdoNC4yNGMxLjI2LDAsMi4xNy4wNywyLjczLjIxLjU2LjE0LDEuMDIuMzcsMS4zOC43LjQ0LjQxLjczLjk3Ljg3LDEuNjYuMTQuNy4xMSwxLjQ3LS4wOSwyLjMtLjIuODQtLjU0LDEuNjEtMS4wMiwyLjMyLS40OC43MS0xLjAzLDEuMjctMS42NywxLjY3LS41Mi4zMi0xLjA5LjU1LTEuNzEuNjktLjYzLjE0LTEuNTcuMjEtMi44Mi4yMWgtMS42MlpNMTM2Ljg4LDE2Mi4zM2guNzJjMS41NiwwLDIuNjMtLjE3LDMuMjQtLjUyLjYtLjM1LDEuMDEtLjk2LDEuMjItMS44NC4yMy0uOTQuMTEtMS42MS0uMzUtMS45OS0uNDYtLjM5LTEuNDMtLjU4LTIuOTItLjU4aC0uNzJsLTEuMTgsNC45NFoiIHN0eWxlPSJmaWxsOiAjNzE3MTZmOyIvPiAgICAgIDxwYXRoIGQ9Ik0xNTQuNTQsMTcyLjY0bC0uODctNC41NmgtNi44NGwtMy4wOSw0LjU2aC0yLjk1bDEyLjc2LTE4LjQxLDMuOTQsMTguNDFoLTIuOTZaTTE0OC40NSwxNjUuNjhoNC44MWwtLjgtNC4wNGMtLjA0LS4yNi0uMDctLjU1LS4xLS44OS0uMDMtLjMzLS4wNS0uNzEtLjA2LTEuMTItLjE5LjM5LS4zNy43NS0uNTYsMS4wOC0uMTkuMzMtLjM3LjY0LS41NS45MmwtMi43Myw0LjA0WiIgc3R5bGU9ImZpbGw6ICM3MTcxNmY7Ii8+ICAgICAgPHBhdGggZD0iTTE2MS41MiwxNzIuNjRsMS45NC04LjEtMy41MS05LjZoMi45NWwyLjE4LDYuMDFjLjA1LjE1LjExLjM2LjE4LjYxLjA3LjI1LjE0LjUyLjIuODEuMTgtLjI4LjM2LS41NS41NC0uOC4xOC0uMjUuMzYtLjQ4LjU1LS42OWw1LjEzLTUuOTRoMi44MWwtOC4yNCw5LjYtMS45NCw4LjFoLTIuNzhaIiBzdHlsZT0iZmlsbDogIzcxNzE2ZjsiLz4gICAgICA8cGF0aCBkPSJNMTg4LjI4LDE2My44OWMwLS4xNC4wNC0uNTIuMTItMS4xNC4wNi0uNTIuMTEtLjk0LjE0LTEuMjgtLjE3LjQtLjM2LjgxLS41OSwxLjIxcy0uNDkuODEtLjc4LDEuMjNsLTYuNzcsOS40My0yLjIxLTkuNjNjLS4wOS0uNC0uMTctLjc4LS4yMS0xLjE1LS4wNS0uMzctLjA4LS43NC0uMS0xLjEtLjEuMzctLjIyLjc2LS4zNywxLjE3LS4xNS40MS0uMzMuODMtLjUzLDEuMjhsLTMuOTQsOC43MmgtMi41OGw4LjUtMTguNDUsMi40MiwxMS4xN2MuMDQuMTguMDkuNDcuMTUuODguMDYuNDEuMTMuOTIuMjIsMS41Mi4yOS0uNTEuNy0xLjE1LDEuMjQtMS45NC4xNC0uMjEuMjUtLjM3LjMzLS40OGw3LjY1LTExLjE2LS4yNCwxOC40NWgtMi42MWwuMTgtOC43NFoiIHN0eWxlPSJmaWxsOiAjNzE3MTZmOyIvPiAgICAgIDxwYXRoIGQ9Ik0xOTIuOTQsMTcyLjY0bDQuMjQtMTcuN2g5LjYzbC0uNTgsMi40NGgtNi44M2wtMS4wNiw0LjQ0aDYuODNsLS42LDIuNTNoLTYuODNsLTEuMzcsNS43Mmg2LjgzbC0uNjIsMi41OGgtOS42M1oiIHN0eWxlPSJmaWxsOiAjNzE3MTZmOyIvPiAgICAgIDxwYXRoIGQ9Ik0yMDUuNzksMTcyLjY0bDQuNDEtMTguNDEsOC4zNywxMC44MmMuMjIuMy40NS42My42Ny45OC4yMi4zNS40NS43NC42OCwxLjE3bDIuOTQtMTIuMjdoMi41OWwtNC40LDE4LjM5LTguNTUtMTEuMDJjLS4yMy0uMy0uNDQtLjYxLS42NC0uOTQtLjItLjMzLS4zOC0uNjgtLjU1LTEuMDRsLTIuOTUsMTIuMzFoLTIuNThaIiBzdHlsZT0iZmlsbDogIzcxNzE2ZjsiLz4gICAgICA8cGF0aCBkPSJNMjM0LjQxLDE1Ny4zOGwtMy42NSwxNS4yNmgtMi44bDMuNjUtMTUuMjZoLTQuNThsLjU4LTIuNDRoMTEuOTVsLS41OCwyLjQ0aC00LjU2WiIgc3R5bGU9ImZpbGw6ICM3MTcxNmY7Ii8+ICAgICAgPHBhdGggZD0iTTIzNy4zMiwxNjkuMDlsMi40OS0xLjA2Yy4wMi43OS4yNywxLjM5LjczLDEuODEuNDcuNDIsMS4xNC42MiwyLjAyLjYyLjgzLDAsMS41NS0uMjQsMi4xNi0uNzEuNi0uNDcsMS0xLjExLDEuMTktMS45MS4yNS0xLjA0LS4zNy0xLjk3LTEuODYtMi43OC0uMjEtLjEyLS4zNy0uMjEtLjQ4LS4yNy0xLjY3LS45NS0yLjc0LTEuODEtMy4xOC0yLjU4LS40NS0uNzctLjU0LTEuNzEtLjI3LTIuODIuMzUtMS40NCwxLjEtMi42MSwyLjI3LTMuNTEsMS4xNy0uOSwyLjUzLTEuMzQsNC4wOC0xLjM0LDEuMjcsMCwyLjI4LjI1LDMuMDEuNzYuNzQuNSwxLjE2LDEuMjMsMS4yNiwyLjE3bC0yLjQ3LDEuMTZjLS4yMS0uNTYtLjUtLjk2LS44NS0xLjIyLS4zNS0uMjYtLjc5LS4zOS0xLjMzLS4zOS0uNzUsMC0xLjQuMi0xLjk0LjYtLjU0LjQtLjg5Ljk0LTEuMDUsMS42Mi0uMjUsMS4wNy40OCwyLjA2LDIuMjEsMi45OC4xMy4wNy4yNC4xMy4zMS4xNywxLjUxLjgsMi41LDEuNTksMi45NSwyLjM2LjQ1Ljc3LjU0LDEuNzMuMjcsMi44OC0uNCwxLjY4LTEuMjMsMy4wMS0yLjUsNC0xLjI3Ljk5LTIuNzgsMS40OC00LjUzLDEuNDgtMS40NywwLTIuNTktLjM1LTMuMzYtMS4wNC0uNzctLjY5LTEuMTUtMS42OC0xLjEzLTIuOTdaIiBzdHlsZT0iZmlsbDogIzcxNzE2ZjsiLz4gICAgICA8cGF0aCBkPSJNMjU4LjA1LDE3Mi42NGw0LjI0LTE3LjdoMi44bC00LjI0LDE3LjdoLTIuOFoiIHN0eWxlPSJmaWxsOiAjNzE3MTZmOyIvPiAgICAgIDxwYXRoIGQ9Ik0yNjQuODgsMTcyLjY0bDQuNDEtMTguNDEsOC4zNywxMC44MmMuMjIuMy40NS42My42Ny45OC4yMi4zNS40NS43NC42OCwxLjE3bDIuOTQtMTIuMjdoMi41OWwtNC40LDE4LjM5LTguNTUtMTEuMDJjLS4yMy0uMy0uNDQtLjYxLS42NC0uOTQtLjItLjMzLS4zOC0uNjgtLjU1LTEuMDRsLTIuOTUsMTIuMzFoLTIuNThaIiBzdHlsZT0iZmlsbDogIzcxNzE2ZjsiLz4gICAgICA8cGF0aCBkPSJNMjkzLjUsMTU3LjM4bC0zLjY1LDE1LjI2aC0yLjhsMy42NS0xNS4yNmgtNC41OGwuNTgtMi40NGgxMS45NWwtLjU4LDIuNDRoLTQuNTZaIiBzdHlsZT0iZmlsbDogIzcxNzE2ZjsiLz4gICAgICA8cGF0aCBkPSJNMjk2LjU2LDE3Mi42NGw0LjI0LTE3LjdoOS42M2wtLjU4LDIuNDRoLTYuODNsLTEuMDYsNC40NGg2LjgzbC0uNiwyLjUzaC02LjgzbC0xLjM3LDUuNzJoNi44M2wtLjYyLDIuNThoLTkuNjNaIiBzdHlsZT0iZmlsbDogIzcxNzE2ZjsiLz4gICAgICA8cGF0aCBkPSJNMzEzLjkzLDE2NC43MmwtMS45LDcuOTJoLTIuNjNsNC4yNC0xNy43aDMuOTFjMS4xNSwwLDIuMDIuMDgsMi42MS4yMy42LjE1LDEuMDguNDEsMS40NC43Ni40My40My43MS45OC44NCwxLjY2LjEzLjY4LjEsMS40Mi0uMSwyLjIyLS4zNCwxLjQyLS45NCwyLjUzLTEuOCwzLjMzLS44Ni44LTEuOTYsMS4yOC0zLjMsMS40NGw0LjAxLDguMDVoLTMuMTdsLTMuODQtNy45MmgtLjMyWk0zMTQuNjQsMTYyLjQ4aC41MWMxLjQ4LDAsMi41MS0uMTgsMy4wOS0uNTMuNTctLjM1Ljk3LS45OCwxLjE4LTEuODkuMjMtLjk3LjE0LTEuNjYtLjI5LTIuMDYtLjQzLS40LTEuMzUtLjYtMi43Ni0uNmgtLjUxbC0xLjIyLDUuMDhaIiBzdHlsZT0iZmlsbDogIzcxNzE2ZjsiLz4gICAgICA8cGF0aCBkPSJNMzIyLjkzLDE3Mi42NGw0LjI0LTE3LjdoOS42M2wtLjU4LDIuNDRoLTYuODNsLTEuMDYsNC40MWg2LjgzbC0uNiwyLjUzaC02LjgzbC0xLjk5LDguMzJoLTIuOFoiIHN0eWxlPSJmaWxsOiAjNzE3MTZmOyIvPiAgICAgIDxwYXRoIGQ9Ik0zNDYuMTQsMTcyLjY0bC0uODctNC41NmgtNi44NGwtMy4wOSw0LjU2aC0yLjk1bDEyLjc2LTE4LjQxLDMuOTQsMTguNDFoLTIuOTZaTTM0MC4wNSwxNjUuNjhoNC44MWwtLjgtNC4wNGMtLjA0LS4yNi0uMDctLjU1LS4xMS0uODktLjAzLS4zMy0uMDUtLjcxLS4wNi0xLjEyLS4xOS4zOS0uMzcuNzUtLjU2LDEuMDgtLjE5LjMzLS4zNy42NC0uNTUuOTJsLTIuNzMsNC4wNFoiIHN0eWxlPSJmaWxsOiAjNzE3MTZmOyIvPiAgICAgIDxwYXRoIGQ9Ik0zNjcuMzYsMTU5LjI0Yy0uNjMtLjY5LTEuMzQtMS4yMS0yLjE0LTEuNTYtLjgtLjM1LTEuNjktLjUyLTIuNjYtLjUyLTEuODksMC0zLjU3LjYyLTUuMDUsMS44Ni0xLjQ4LDEuMjQtMi40NiwyLjg1LTIuOTMsNC44My0uNDYsMS45MS0uMjYsMy40OS42LDQuNzMuODUsMS4yNCwyLjE2LDEuODYsMy45MSwxLjg2LDEuMDIsMCwyLjA0LS4xOSwzLjA1LS41NiwxLjAxLS4zNywyLjAzLS45MywzLjA2LTEuNjhsLS43OCwzLjI1Yy0uODkuNTYtMS44MS45Ny0yLjc2LDEuMjUtLjk1LjI3LTEuOTUuNDEtMi45OS40MS0xLjMyLDAtMi40OS0uMjItMy41LS42Ny0xLjAxLS40NC0xLjg0LTEuMDktMi40OC0xLjk2LS42NC0uODUtMS4wNS0xLjg0LTEuMjItMi45OS0uMTgtMS4xNS0uMTEtMi4zNy4yLTMuNjcuMzEtMS4zLjgzLTIuNTIsMS41NS0zLjY2LjcyLTEuMTQsMS42Mi0yLjE0LDIuNjgtMywxLjA3LS44NywyLjIxLTEuNTMsMy40Mi0xLjk4LDEuMjEtLjQ1LDIuNDctLjY3LDMuNzYtLjY3LDEuMDEsMCwxLjk0LjE1LDIuNzkuNDUuODUuMywxLjYzLjc2LDIuMzUsMS4zN2wtLjg1LDIuOVoiIHN0eWxlPSJmaWxsOiAjNzE3MTZmOyIvPiAgICAgIDxwYXRoIGQ9Ik0zNjcuNjMsMTcyLjY0bDQuMjQtMTcuN2g5LjYzbC0uNTgsMi40NGgtNi44M2wtMS4wNiw0LjQ0aDYuODNsLS42LDIuNTNoLTYuODNsLTEuMzcsNS43Mmg2LjgzbC0uNjIsMi41OGgtOS42M1oiIHN0eWxlPSJmaWxsOiAjNzE3MTZmOyIvPiAgICA8L2c+ICAgIDxnPiAgICAgIDxnPiAgICAgICAgPHBhdGggZD0iTTMxNi40NiwxMzkuNTFoLTE5LjI4bDI2LjgyLTk2Ljg2aDE5LjI4bC0yNi44Miw5Ni44NloiIHN0eWxlPSJmaWxsOiAjNmU2ZjcxOyIvPiAgICAgICAgPHBhdGggZD0iTTMwNi40NSw0NS43MWMtMS4zNC0xLjg0LTMuNC0yLjc3LTYuMi0yLjc3aC0xMDYuMDRsLTUuMjUsMTguOTdoMTkuMjlzNzcuMTctLjAxLDc3LjE3LS4wMWwtNS42MSwyMC4yN2gtNzcuMTd2LS4wNHMtMTkuMjgsMC0xOS4yOCwwbC0xNi4wMSw1Ny43OWgxOS4zbDEwLjc0LTM4Ljc5aDg2Ljc1YzIuNzEsMCw1LjI2LS45Miw3LjY2LTIuNzcsMi4zOS0xLjg1LDMuOTctNC4xMyw0LjcyLTYuODZsMTAuNzQtMzguNzljLjc4LTIuODIuNTEtNS4xNS0uODEtN1oiIHN0eWxlPSJmaWxsOiAjNmU2ZjcxOyIvPiAgICAgICAgPHBhdGggZD0iTTE1Ni4xMiwxMzMuNDZjLTEuMDcsMy44My00LjU2LDYuNDktOC41NCw2LjQ5SDQ4LjA5Yy0yLjcxLDAtNC43My0uOTItNi4wNS0yLjc3LTEuMzItMS44NS0xLjYxLTQuMTMtLjg1LTYuODZsMjQuMjgtODcuMzloMTkuM2wtMjEuNjgsNzguMDVoNzcuMjFsMjEuNjgtNzguMDVoMTkuM2wtMjUuMTUsOTAuNTNaIiBzdHlsZT0iZmlsbDogIzZlNmY3MTsiLz4gICAgICA8L2c+ICAgICAgPGc+ICAgICAgICA8cG9seWdvbiBwb2ludHM9IjM3Ni41OSA0Mi44MyA0MDEgOTEuMzggMzQ5LjY4IDEzOS45MiAzNzYuNTkgNDIuODMiIHN0eWxlPSJmaWxsOiAjMGY4MDQxOyIvPiAgICAgICAgPHBvbHlnb24gcG9pbnRzPSIzNTkuNDcgNDIuODMgMzgzLjg3IDkxLjM4IDMzMi41MiAxMzkuOTIgMzU5LjQ3IDQyLjgzIiBzdHlsZT0iZmlsbDogI2U5NzcyNjsiLz4gICAgICA8L2c+ICAgIDwvZz4gIDwvZz48L3N2Zz4K";

        @Override
        public String getTitle() {
            return QuantaStrings.getString(QuantaStrings.OTHERS, "Others");
        }

        private int drawableByName(String name) {
            Integer cached = drawableIdCache.get(name);
            if (cached != null) {
                return cached;
            }
            Context context = getParentActivity();
            if (context == null) {
                return drawableId(name);
            }
            try {
                int id = context.getResources().getIdentifier(name, "drawable",
                    context.getPackageName());
                if (id != 0) {
                    drawableIdCache.put(name, id);
                    return id;
                }
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaNativeSettings", "drawableByName: caught Throwable", ignored);
            }
            return drawableId(name);
        }

        private UItem supportRow(int id, String iconName, String titleKey, String fallback,
                String alias, int color) {
            int icon = drawableByName(iconName);
            UItem item = UItem.asButton(id, icon, QuantaStrings.get(titleKey, fallback));
            if (icon != 0) {
                try {
                    if (!colorfulIconChecked) {
                        colorfulIconChecked = true;
                        for (java.lang.reflect.Method method : UItem.class.getMethods()) {
                            if (method.getName().equals("setColorfulIcon")
                                    && method.getParameterTypes().length == 2) {
                                colorfulIconMethod = method;
                                break;
                            }
                        }
                    }
                    if (colorfulIconMethod != null) {
                        colorfulIconMethod.invoke(item, icon, color);
                    }
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.e("QuantaNative", "colorful icon failed", t);
                }
            }
            item.setSearchable(this);
            item.setLinkAlias(toCamelAlias(alias), this);
            return item;
        }

        private UItem supportCardItem() {
            String title = QuantaStrings.get("support_quanta_title", "Support Quanta!");
            String subtitle = QuantaStrings.get("support_quanta_subtitle",
                "Quanta is free. Help shape what's next.");
            String buttonText = QuantaStrings.get("support_quanta_button", "Buy me a coffee");
            if (collectingSearch) {
                UItem item = UItem.asButton(407, title, subtitle);
                item.setSearchable(this);
                item.setLinkAlias("supportQuanta", this);
                return item;
            }
            boolean rtl = org.telegram.messenger.LocaleController.isRTL;
            String cacheKey = rtl + "|" + title + "|" + subtitle + "|" + buttonText;
            if (supportCell != null && cacheKey.equals(supportKey)) {
                UItem cached = customItem(407, supportCell);
                cached.setSearchable(this);
                cached.setLinkAlias("supportQuanta", this);
                return cached;
            }
            try {
                final Context context = getParentActivity();
                FrameLayout outer = new FrameLayout(context);
                FrameLayout card = new FrameLayout(context);
                GradientDrawable bg = new GradientDrawable(
                    GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{0xFF5F19EC, 0xFF8439F1, 0xFFB363F7});
                bg.setCornerRadius(dp(context, 20));
                card.setBackground(bg);
                card.setClipToOutline(true);
                card.setMinimumHeight(dp(context, 132));
                card.setOutlineProvider(new ViewOutlineProvider() {
                    @Override public void getOutline(View view, Outline outline) {
                        outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(),
                            dp(context, 20));
                    }
                });
                try {
                    card.setForeground(Theme.AdaptiveRipple.rect(0xFF7A2FF0,
                        (float) dp(context, 20)));
                } catch (Throwable ignored) {
                    com.quanta.core.QuantaLog.e("QuantaNativeSettings",
                        "supportCardItem: caught Throwable", ignored);
                }
                View.OnClickListener open = view -> openSupportCard();
                card.setClickable(true);
                card.setContentDescription(title);
                card.setOnClickListener(open);
                FrameLayout.LayoutParams cardParams = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                cardParams.setMargins(dp(context, 12), dp(context, 12),
                    dp(context, 12), dp(context, 12));
                outer.addView(card, cardParams);
                card.addView(new QuantaSparklesView(context, rtl),
                    new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT));
                LinearLayout column = new LinearLayout(context);
                column.setOrientation(LinearLayout.VERTICAL);
                column.setGravity(rtl ? Gravity.RIGHT : Gravity.LEFT);
                FrameLayout.LayoutParams columnParams = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    (rtl ? Gravity.RIGHT : Gravity.LEFT) | Gravity.CENTER_VERTICAL);
                columnParams.leftMargin = rtl ? dp(context, 96) : dp(context, 20);
                columnParams.rightMargin = rtl ? dp(context, 20) : dp(context, 96);
                columnParams.topMargin = dp(context, 18);
                columnParams.bottomMargin = dp(context, 18);
                card.addView(column, columnParams);
                TextView titleView = new TextView(context);
                titleView.setText(title);
                titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18);
                titleView.setTextColor(0xFFFFFFFF);
                titleView.setGravity(rtl ? Gravity.RIGHT : Gravity.LEFT);
                column.addView(titleView);
                TextView subtitleView = new TextView(context);
                subtitleView.setText(subtitle);
                subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
                subtitleView.setTextColor(0xDBFFFFFF);
                subtitleView.setGravity(rtl ? Gravity.RIGHT : Gravity.LEFT);
                LinearLayout.LayoutParams subtitleParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                subtitleParams.topMargin = dp(context, 4);
                column.addView(subtitleView, subtitleParams);
                TextView button = new TextView(context);
                button.setText(buttonText);
                button.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
                button.setTextColor(0xFF6F27EE);
                button.setGravity(Gravity.CENTER);
                button.setPadding(dp(context, 16), 0, dp(context, 16), 0);
                GradientDrawable buttonBg = new GradientDrawable();
                buttonBg.setCornerRadius(dp(context, 18));
                buttonBg.setColor(0xFFFFFFFF);
                button.setBackground(buttonBg);
                try {
                    button.setForeground(Theme.AdaptiveRipple.rect(0xFFFFFFFF,
                        (float) dp(context, 18)));
                } catch (Throwable ignored) {
                    com.quanta.core.QuantaLog.e("QuantaNativeSettings",
                        "supportCardItem: caught Throwable", ignored);
                }
                button.setClickable(true);
                button.setOnClickListener(open);
                LinearLayout.LayoutParams buttonParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, dp(context, 36));
                buttonParams.gravity = rtl ? Gravity.RIGHT : Gravity.LEFT;
                buttonParams.topMargin = dp(context, 14);
                column.addView(button, buttonParams);
                try {
                    android.graphics.Typeface bold = (android.graphics.Typeface) Class
                        .forName("org.telegram.messenger.AndroidUtilities")
                        .getMethod("bold").invoke(null);
                    titleView.setTypeface(bold);
                    button.setTypeface(bold);
                } catch (Throwable ignored) {
                    com.quanta.core.QuantaLog.e("QuantaNativeSettings",
                        "supportCardItem: caught Throwable", ignored);
                }
                supportCell = outer;
                supportKey = cacheKey;
                UItem item = customItem(407, outer);
                item.setSearchable(this);
                item.setLinkAlias("supportQuanta", this);
                return item;
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaNative", "support card failed", t);
                UItem item = UItem.asButton(407, title, subtitle);
                item.setSearchable(this);
                item.setLinkAlias("supportQuanta", this);
                return item;
            }
        }

        private void openSupportCard() {
            com.quanta.core.QuantaLog.i("support",
                "[support] card tapped, opening coffee link");
            if (openUrl(serverString("coffeeUrl"))) {
                com.quanta.core.QuantaLog.i("support",
                    "[support] coffee link opened");
            } else {
                com.quanta.core.QuantaLog.e("support",
                    "[support] coffee link failed");
            }
        }

        private boolean isIndianUser() {
            String signal = "none";
            boolean indian = false;
            try {
                Class<?> userConfig = Class.forName(
                    "org.telegram.messenger.UserConfig");
                int account = userConfig.getField("selectedAccount").getInt(null);
                Object config = userConfig.getMethod("getInstance", int.class)
                    .invoke(null, account);
                Object phone = config.getClass().getMethod("getClientPhone")
                    .invoke(config);
                String digits = phone == null ? ""
                    : String.valueOf(phone).replaceAll("[^0-9]", "");
                if (digits.length() >= 12) {
                    signal = "phone";
                    indian = digits.startsWith("91");
                } else if ("IN".equals(java.util.Locale.getDefault().getCountry())) {
                    signal = "locale";
                    indian = true;
                }
            } catch (Throwable t) {
                signal = "error";
                com.quanta.core.QuantaLog.e("QuantaNative",
                    "[support] upi gate check failed", t);
            }
            String gate = indian + "/" + signal;
            if (!gate.equals(upiGateLog)) {
                upiGateLog = gate;
                com.quanta.core.QuantaLog.i("support",
                    "[support] upi row indian=" + indian + " signal=" + signal);
            }
            return indian;
        }

        private Bitmap upiIcon(Context context) {
            if (upiBitmap != null) {
                return upiBitmap;
            }
            try {
                int size = dp(context, 28);
                Class<?> svgClass = Class.forName("com.caverock.androidsvg.SVG");
                Object svg = svgClass.getMethod("getFromInputStream",
                    java.io.InputStream.class).invoke(null,
                    new ByteArrayInputStream(Base64.decode(upiSvgBase64,
                        Base64.DEFAULT)));
                float scale = size / 365f;
                svgClass.getMethod("setDocumentWidth", float.class)
                    .invoke(svg, 432f * scale);
                svgClass.getMethod("setDocumentHeight", float.class)
                    .invoke(svg, 216f * scale);
                upiBitmap = Bitmap.createBitmap(size, size,
                    Bitmap.Config.ARGB_8888);
                Canvas canvas = new Canvas(upiBitmap);
                canvas.translate(-33f * scale,
                    (size - 127f * scale) / 2f - 45f * scale);
                svgClass.getMethod("renderToCanvas", Canvas.class)
                    .invoke(svg, canvas);
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[support] upi icon loaded transparent=true");
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaNative", "upi icon failed", t);
            }
            return upiBitmap;
        }

        private UItem upiRow() {
            return svgSupportRow(409, QuantaStrings.get("upi", "UPI"),
                "supportUpi", QuantaNewBadge.UPI);
        }

        private UItem svgSupportRow(int id, CharSequence title, String alias,
                int badge) {
            if (badge != 0 && !collectingSearch) {
                title = QuantaNewBadge.withNew(getParentActivity(), badge, title);
            }
            if (collectingSearch) {
                UItem item = UItem.asButton(id, title, "");
                item.setSearchable(this);
                item.setLinkAlias(toCamelAlias(alias), this);
                return item;
            }
            String cacheKey = org.telegram.messenger.LocaleController.isRTL + "|"
                + Theme.isCurrentThemeDark() + "|" + title;
            View cachedCell = upiCell;
            if (cachedCell != null && cacheKey.equals(upiKey)) {
                UItem cached = UItem.asCustom(id, cachedCell);
                cached.setSearchable(this);
                cached.setLinkAlias(toCamelAlias(alias), this);
                return cached;
            }
            try {
                Context context = getParentActivity();
                android.widget.FrameLayout cell = new android.widget.FrameLayout(context);
                cell.setMinimumHeight(dp(context, 50));
                boolean rtl = org.telegram.messenger.LocaleController.isRTL;
                try {
                    cell.setBackground(Theme.getSelectorDrawable(false));
                } catch (Throwable ignored) {
                    com.quanta.core.QuantaLog.e("QuantaNativeSettings", "svgSupportRow: caught Throwable", ignored);
                }
                Class<?> imageViewClass = Class.forName("org.telegram.ui.Components.BackupImageView");
                View imageView = (View) imageViewClass.getConstructor(Context.class)
                    .newInstance(context);
                imageViewClass.getMethod("setRoundRadius", int.class)
                    .invoke(imageView, 0);
                imageView.setTranslationY(dp(context, 1));
                Bitmap bitmap = upiIcon(context);
                if (bitmap != null) {
                    imageViewClass.getMethod("setImageBitmap", Bitmap.class)
                        .invoke(imageView, bitmap);
                }
                android.widget.FrameLayout.LayoutParams imageParams =
                    new android.widget.FrameLayout.LayoutParams(dp(context, 28), dp(context, 28),
                        (rtl ? Gravity.RIGHT : Gravity.LEFT) | Gravity.CENTER_VERTICAL);
                imageParams.leftMargin = rtl ? 0 : dp(context, 18);
                imageParams.rightMargin = rtl ? dp(context, 21) : 0;
                cell.addView(imageView, imageParams);
                TextView titleView = new TextView(context);
                titleView.setLines(1);
                titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
                titleView.setTextColor(themeColor("key_windowBackgroundWhiteBlackText"));
                titleView.setEllipsize(android.text.TextUtils.TruncateAt.END);
                titleView.setGravity(rtl ? Gravity.RIGHT : Gravity.LEFT);
                titleView.setText(title);
                android.widget.FrameLayout.LayoutParams titleParams =
                    new android.widget.FrameLayout.LayoutParams(
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                        android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                        (rtl ? Gravity.RIGHT : Gravity.LEFT) | Gravity.CENTER_VERTICAL);
                titleParams.leftMargin = rtl ? dp(context, 16) : dp(context, 65);
                titleParams.rightMargin = rtl ? dp(context, 65) : dp(context, 16);
                cell.addView(titleView, titleParams);
                View divider = new View(context);
                divider.setBackgroundColor(themeColor("key_divider"));
                android.widget.FrameLayout.LayoutParams dividerParams =
                    new android.widget.FrameLayout.LayoutParams(
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT, 1,
                        Gravity.BOTTOM);
                dividerParams.leftMargin = rtl ? 0 : dp(context, 71);
                dividerParams.rightMargin = rtl ? dp(context, 71) : 0;
                cell.addView(divider, dividerParams);
                upiCell = cell;
                upiKey = cacheKey;
                UItem item = UItem.asCustom(id, cell);
                item.setSearchable(this);
                item.setLinkAlias(toCamelAlias(alias), this);
                return item;
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaNative", "svg support row failed", t);
                UItem item = UItem.asButton(id, title, "");
                item.setSearchable(this);
                item.setLinkAlias(toCamelAlias(alias), this);
                return item;
            }
        }

        private UItem dividerItem() {
            String text = QuantaStrings.getString(QuantaStrings.ANOTHER_SERVICES,
                "If the provided services are not available in your country, you can contact me via [direct message]("
                    + serverString("contactUrl") + ")");
            text = text.replaceAll("\\]\\(https?://[^)]+\\)",
                "](" + java.util.regex.Matcher.quoteReplacement(serverString("contactUrl")) + ")");
            Matcher matcher = Pattern.compile("\\[([^\\]]+)\\]\\(([^)]+)\\)").matcher(text);
            CharSequence content = text;
            if (matcher.find()) {
                String plain = text.substring(0, matcher.start()) + matcher.group(1)
                    + text.substring(matcher.end());
                SpannableString spanned = new SpannableString(plain);
                int start = matcher.start();
                int end = start + matcher.group(1).length();
                spanned.setSpan(new android.text.style.ClickableSpan() {
                    @Override public void onClick(View view) {
                        com.quanta.core.QuantaLog.i("support",
                            "[support] direct message tapped, opening contact link");
                        if (openUrl(matcher.group(2))) {
                            com.quanta.core.QuantaLog.i("support",
                                "[support] contact link opened");
                        } else {
                            com.quanta.core.QuantaLog.e("support",
                                "[support] contact link failed");
                        }
                    }
                    @Override public void updateDrawState(android.text.TextPaint ds) {
                        ds.setColor(themeColor("key_windowBackgroundWhiteBlueText4"));
                        ds.setUnderlineText(false);
                    }
                }, start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                content = spanned;
            }
            UItem item = UItem.asShadow(content);
            item.id = 405;
            return item;
        }

        @Override
        protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
            if (adapter != null && getParentActivity() == null) {
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[others] fill skipped context=null deferred update");
                return;
            }
            if (fillSearchIfExpanded(items)) {
                return;
            }
            items.add(supportCardItem());
            if (isIndianUser()) {
                items.add(upiRow());
                if (!collectingSearch && !QuantaNewBadge.isSeen(
                        getParentActivity(), QuantaNewBadge.UPI)) {
                    QuantaNewBadge.hideNew(getParentActivity(),
                        QuantaNewBadge.UPI);
                    com.quanta.core.QuantaLog.i("support",
                        "[support] upi NEW badge cleared on page open");
                }
            }
            int boostyColor = Theme.isCurrentThemeDark() ? -0x111112 : -0xdbd4d4;
            items.add(supportRow(401, "boosty_icon", "boosty", "Boosty",
                "support_boosty", boostyColor));
            items.add(supportRow(402, "keeper_icon", "ton_keeper", "Ton Keeper",
                "support_tonkeeper", -0xe28c0b));
            items.add(dividerItem());
            UItem language = UItem.asButton(404, drawableByName("msg_language"),
                QuantaStrings.getString(QuantaStrings.LANGUAGE, "Language"));
            language.setSearchable(this);
            language.setLinkAlias(toCamelAlias("language"), this);
            items.add(language);
            CharSequence reportTitle = QuantaStrings.get("report_a_bug", "Report a bug");
            if (!collectingSearch) {
                int badge = QuantaNewBadge.isSeen(getParentActivity(),
                    QuantaNewBadge.VIEW_REPORTS)
                    ? QuantaNewBadge.REPORT : QuantaNewBadge.VIEW_REPORTS;
                reportTitle = QuantaNewBadge.withNew(
                    getParentActivity(), badge, reportTitle);
            }
            CharSequence latestValue = "";
            String latestSubtext = null;
            if (!collectingSearch) {
                org.json.JSONObject latest =
                    QuantaViewReportsPage.latestCached(getParentActivity());
                if (latest != null) {
                    latestValue = QuantaNewBadge.withPill("",
                        "#" + latest.optString("code") + " \u25cf "
                            + QuantaViewReportsPage.latestLabel(latest),
                        QuantaViewReportsPage.latestColor(latest));
                    latestSubtext = QuantaStrings.get(
                        "view_reports_latest", "Latest report");
                } else {
                    latestSubtext = QuantaStrings.get(
                        "view_reports_empty", "No reports yet");
                }
                String account = QuantaViewReportsPage.accountKey();
                if (!account.equals(reportsPrefetchAccount)) {
                    reportsPrefetchAccount = account;
                    QuantaViewReportsPage.prefetch(getParentActivity(),
                        new Runnable() {
                            @Override public void run() {
                                if (getParentActivity() == null) {
                                    com.quanta.core.QuantaLog.i("QuantaNative",
                                        "[viewreports] row pill update skipped context=null");
                                    return;
                                }
                                runAfterOpen(new Runnable() {
                                    @Override public void run() {
                                        com.quanta.core.QuantaLog.i("QuantaNative",
                                            "[viewreports] row pill updated");
                                        adapterUpdate();
                                    }
                                });
                            }
                        });
                }
            }
            UItem reportBug = UItem.asButton(406, drawableByName("msg_psa_solar"), reportTitle, latestValue);
            reportBug.subtext = latestSubtext;
            reportBug.setSearchable(this);
            reportBug.setLinkAlias(toCamelAlias("reportBug"), this);
            items.add(reportBug);
            CharSequence engineTitle = QuantaStrings.get("plugin_engine",
                "Plugin engine");
            if (!collectingSearch) {
                engineTitle = QuantaNewBadge.withNew(getParentActivity(),
                    QuantaNewBadge.PLUGIN_ENGINE, engineTitle);
            }
            UItem pluginEngine = UItem.asButton(413,
                drawableByName("msg_plugins"), engineTitle);
            pluginEngine.setSearchable(this);
            pluginEngine.setLinkAlias(toCamelAlias("plugin_engine"), this);
            items.add(pluginEngine);
            UItem showRestart = UItem.asCheck(414,
                QuantaStrings.get("quanta_show_restart",
                    "Restart in Drawer"),
                drawableByName("msg_reset_solar"));
            showRestart.setChecked(readStore().optBoolean(
                "show_restart_menu", false));
            showRestart.setSearchable(this);
            showRestart.setLinkAlias(toCamelAlias("show_restart_menu"),
                this);
            items.add(showRestart);
            CharSequence telemetryTitle = QuantaStrings.get("telemetry",
                "Telemetry");
            if (!collectingSearch) {
                telemetryTitle = QuantaNewBadge.withNew(getParentActivity(),
                    QuantaNewBadge.TELEMETRY, telemetryTitle);
            }
            UItem telemetry = UItem.asCheck(408, telemetryTitle,
                drawableByName("msg_data_solar"));
            telemetry.setChecked(readStore().optBoolean("telemetry_enabled",
                true));
            telemetry.setSearchable(this);
            telemetry.setLinkAlias(toCamelAlias("telemetry_enabled"), this);
            items.add(telemetry);
            if (collectingSearch) {
                UItem deleteCloud = UItem.asButton(410, QuantaStrings.getString(
                    QuantaStrings.CLOUD_DELETE, "Delete cloud backup"), "");
                deleteCloud.red = true;
                deleteCloud.setSearchable(this);
                UItem.asButton(412, deleteCloud.text, "")
                    .setLinkAlias("cloudDelete", this);
                items.add(deleteCloud);
                UItem exportPlugins = UItem.asButton(411, QuantaStrings.getString(
                    QuantaStrings.EXPORT_PLUGINS_IN_FILTER, "Export Plugins"), "");
                exportPlugins.setSearchable(this);
                UItem.asButton(412, exportPlugins.text, "")
                    .setLinkAlias("exportAllPlugins", this);
                items.add(exportPlugins);
            } else {
                Context ctx = getParentActivity();
                LinearLayout tiles = new LinearLayout(ctx);
                tiles.setOrientation(LinearLayout.VERTICAL);
                tiles.setPadding(dp(ctx, 16), dp(ctx, 12), dp(ctx, 16), dp(ctx, 12));
                tiles.setBackgroundColor(themeColor("key_windowBackgroundGray"));
                tiles.addView(tileRow(
                    tile("msg_plugins_solar", "export_plugins_in_filter", "Export Plugins", 0,
                        new Runnable() {
                            @Override public void run() {
                                com.quanta.core.QuantaLog.i("QuantaNative",
                                    "[cloud] export plugins tile tapped");
                                showExportPluginsSheet();
                            }
                        }, false),
                    tile("msg_delete", "cloud_backup_title", "Cloud Backup", 0,
                        new Runnable() {
                            @Override public void run() {
                                com.quanta.core.QuantaLog.i("QuantaNative",
                                    "[cloud] delete cloud backup tile tapped");
                                showDeleteCloudSheet();
                            }
                        }, true)));
                items.add(customItem(412, tiles));
            }
        }

        private boolean openUrl(String url) {
            try {
                Uri uri = Uri.parse(url);
                String authority = uri.getHost();
                String username = "tg".equals(uri.getScheme())
                    ? uri.getQueryParameter("domain") : uri.getLastPathSegment();
                if (username != null && username.matches("[A-Za-z0-9_]{5,}")
                        && ("tg".equals(uri.getScheme()) || "t.me".equals(authority)
                        || "telegram.me".equals(authority) || "www.t.me".equals(authority))) {
                    try {
                        Object controller = messagesController();
                        controller.getClass().getMethod("openByUserName",
                            String.class, BaseFragment.class, int.class)
                            .invoke(controller, username, this, 1);
                        return true;
                    } catch (Throwable t) {
                        com.quanta.core.QuantaLog.e("QuantaNative",
                            "open username in app failed, falling back to url", t);
                    }
                }
                Intent intent = new Intent(Intent.ACTION_VIEW);
                intent.setData(uri);
                getParentActivity().startActivity(intent);
                return true;
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaNative", "open url failed", t);
                return false;
            }
        }

        private void copyTonAddress() {
            try {
                ClipboardManager clipboard = (ClipboardManager) getParentActivity()
                    .getSystemService(Context.CLIPBOARD_SERVICE);
                clipboard.setPrimaryClip(ClipData.newPlainText(QuantaStrings.getString(QuantaStrings.TON_ADDRESS_LABEL, "TON Address"),
                    serverString("tonAddress")));
                Class<?> rawClass = Class.forName("org.telegram.messenger.R$raw");
                int icon = rawClass.getField("contact_check").getInt(null);
                Class<?> factoryClass = Class.forName("org.telegram.ui.Components.BulletinFactory");
                Object factory = factoryClass.getMethod("of", BaseFragment.class).invoke(null, this);
                Object bulletin = factory.getClass()
                    .getMethod("createSimpleBulletin", int.class, CharSequence.class)
                    .invoke(factory, icon, QuantaStrings.getString(QuantaStrings.TON_ADDRESS_COPIED,
                        "TON address copied to clipboard"));
                bulletin.getClass().getMethod("show", boolean.class).invoke(bulletin, true);
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaNative", "copy ton failed", t);
            }
        }

        @Override
        protected void onClick(UItem item, View view, int position, float x, float y) {
            if (clickSearchIfExpanded(item)) {
                return;
            }
            if (item.id == 413) {
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[pluginengine] Plugin engine tapped");
                if (!QuantaNewBadge.isSeen(getParentActivity(),
                        QuantaNewBadge.PLUGIN_ENGINE)) {
                    com.quanta.core.QuantaLog.i("QuantaNative",
                        "[pluginengine] NEW badge cleared");
                }
                QuantaNewBadge.hideNew(getParentActivity(),
                    QuantaNewBadge.PLUGIN_ENGINE);
                presentFragment(new PluginEnginePage());
            } else if (item.id == 401) {
                openUrl(serverString("boostyUrl"));
            } else if (item.id == 402) {
                copyTonAddress();
            } else if (item.id == 409) {
                com.quanta.core.QuantaLog.i("support",
                    "[support] upi row tapped, opening kulhad link");
                if (!QuantaNewBadge.isSeen(getParentActivity(),
                        QuantaNewBadge.UPI)) {
                    com.quanta.core.QuantaLog.i("support",
                        "[support] upi NEW badge cleared");
                }
                QuantaNewBadge.hideNew(getParentActivity(), QuantaNewBadge.UPI);
                String upiUrl = serverString("upiUrl");
                if (openUrl(upiUrl.length() > 0 ? upiUrl
                        : "https://kulhad.co/luvztroy")) {
                    com.quanta.core.QuantaLog.i("support",
                        "[support] upi link opened");
                } else {
                    com.quanta.core.QuantaLog.e("support",
                        "[support] upi link failed");
                }
            } else if (item.id == 404) {
                presentFragment(new LanguagePage());
            } else if (item.id == 405) {
                openUrl(serverString("contactUrl"));
            } else if (item.id == 406) {
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[viewreports] report row tapped, opening fragment");
                clearNewBadge(QuantaNewBadge.REPORT,
                    "[viewreports] report NEW badge cleared on row tap");
                clearNewBadge(QuantaNewBadge.VIEW_REPORTS,
                    "[viewreports] view reports NEW badge cleared on row tap");
                QuantaViewReportsPage.markTap();
                presentFragment(new QuantaViewReportsPage());
            } else if (item.id == 414) {
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[others] show restart switch tapped");
                toggleItem(item, view, new Consumer<Boolean>() {
                    @Override
                    public void accept(Boolean value) {
                        applyToggle("show_restart_menu", value);
                        com.quanta.core.QuantaLog.i("QuantaNative",
                            "[others] show restart switch result enabled="
                                + value);
                    }
                });
            } else if (item.id == 408) {
                QuantaNewBadge.hideNew(getParentActivity(),
                    QuantaNewBadge.TELEMETRY);
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[telemetry] switch tapped");
                toggleItem(item, view, new Consumer<Boolean>() {
                    @Override
                    public void accept(Boolean value) {
                        applyToggle("telemetry_enabled", value);
                        com.quanta.core.QuantaServerConfig.Telemetry.setEnabled(value);
                        com.quanta.core.QuantaLog.i("QuantaNative",
                            "[telemetry] switch result enabled=" + value);
                    }
                });
            } else if (item.id == 407) {
                openSupportCard();
            } else if (item.id == 410) {
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[cloud] delete row tapped");
                showDeleteCloudSheet();
            } else if (item.id == 411) {
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[cloud] export plugins row tapped");
                showExportPluginsSheet();
            }
        }
    }

    protected void confirmCloud(String title, String message, String actionText,
            final String action) {
        try {
            Context context = getParentActivity();
            Class<?> builderClass =
                Class.forName("org.telegram.ui.ActionBar.AlertDialog$Builder");
            Object builder = builderClass.getConstructor(Context.class)
                .newInstance(context);
            builderClass.getMethod("setTitle", CharSequence.class)
                .invoke(builder, title);
            builderClass.getMethod("setMessage", CharSequence.class)
                .invoke(builder, message);
            Class<?> listenerClass = Class.forName(
                "org.telegram.ui.ActionBar.AlertDialog$OnButtonClickListener");
            Object listener = java.lang.reflect.Proxy.newProxyInstance(
                listenerClass.getClassLoader(), new Class<?>[]{listenerClass},
                new java.lang.reflect.InvocationHandler() {
                    @Override
                    public Object invoke(Object proxy,
                            java.lang.reflect.Method method, Object[] args) {
                        Object objectResult = com.quanta.core.QuantaClient.proxyObjectMethod(proxy, method, args);
                        if (objectResult != com.quanta.core.QuantaClient.proxyUnhandled) return objectResult;
                        if (method.getName().equals("onClick")) {
                            cloudAction(action);
                            adapterUpdate();
                        }
                        return com.quanta.core.QuantaClient.proxyDefault(method);
                    }
                });
            builderClass.getMethod("setPositiveButton", CharSequence.class,
                listenerClass).invoke(builder, actionText, listener);
            builderClass.getMethod("setNegativeButton", CharSequence.class,
                listenerClass).invoke(builder,
                    QuantaStrings.getString(QuantaStrings.CANCEL, "Cancel"), null);
            Object dialog = builderClass.getMethod("create").invoke(builder);
            try {
                getClass().getMethod("showDialog", android.app.Dialog.class)
                    .invoke(this, dialog);
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaNativeSettings", "confirm: caught Throwable", ignored);
                dialog.getClass().getMethod("show").invoke(dialog);
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNative", "cloud confirm failed", t);
        }
    }

    protected void showDeleteCloudSheet() {
        showCloudSheet(QuantaStrings.getString(QuantaStrings.CLOUD_DELETE,
                "Delete cloud backup"),
            QuantaStrings.getString(QuantaStrings.CLOUD_DELETE_CONFIRM,
                "Delete the settings backup from your Telegram account?"),
            null, QuantaStrings.getString(QuantaStrings.CLOUD_DELETE_ACTION,
                "Delete"), true, new Runnable() {
                @Override public void run() {
                    com.quanta.core.QuantaLog.i("QuantaNative",
                        "[cloud] delete cloud backup confirmed");
                    cloudAction("delete");
                    adapterUpdate();
                }
            }, "delete cloud backup");
    }

    private org.telegram.ui.Cells.CheckBoxCell exportCheckCell(
            Context context, String key, String fallback,
            boolean checked, boolean divider, final String label) {
        final org.telegram.ui.Cells.CheckBoxCell cell =
            new org.telegram.ui.Cells.CheckBoxCell(context,
                org.telegram.ui.Cells.CheckBoxCell.TYPE_CHECK_BOX_ROUND,
                21, true, null);
        cell.getCheckBoxRound().setColor(
            Theme.key_switch2TrackChecked, Theme.key_radioBackground,
            Theme.key_checkboxCheck);
        cell.setBackground(null);
        cell.setText(QuantaStrings.get(key, fallback),
            null, checked, divider);
        cell.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                cell.setChecked(!cell.isChecked(), true);
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[cloud] export " + label + " toggled checked="
                    + cell.isChecked());
            }
        });
        return cell;
    }

    protected void showExportPluginsSheet() {
        try {
            Context context = getParentActivity();
            final org.telegram.ui.Cells.CheckBoxCell cell =
                exportCheckCell(context, "include_plugin_settings",
                    "Include plugin settings", true, true,
                    "include settings");
            final org.telegram.ui.Cells.CheckBoxCell sensitiveCell =
                exportCheckCell(context, "cloud_include_sensitive",
                    "Include sensitive keys", false, false,
                    "include sensitive keys");
            LinearLayout rows = new LinearLayout(context);
            rows.setOrientation(LinearLayout.VERTICAL);
            rows.addView(cell, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
            rows.addView(sensitiveCell, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
            showCloudSheet(QuantaStrings.getString(
                    QuantaStrings.EXPORT_PLUGINS_IN_FILTER, "Export Plugins"),
                null, rows, QuantaStrings.getString(QuantaStrings.EXPORT,
                    "Export"), false, new Runnable() {
                    @Override public void run() {
                        boolean include = cell.isChecked();
                        boolean sensitive = sensitiveCell.isChecked();
                        com.quanta.core.QuantaLog.i("QuantaNative",
                            "[cloud] export plugins confirmed"
                            + " includeSettings=" + include
                            + " includeSensitive=" + sensitive);
                        cloudAction(!include ? "exportPlugins"
                            : sensitive
                                ? "exportPluginsWithSettingsSensitive"
                                : "exportPluginsWithSettings");
                    }
                }, "export plugins");
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNative",
                "export plugins sheet failed", t);
        }
    }

    private org.telegram.ui.Components.OutlineTextContainerView botField(
            Context context, String label,
            org.telegram.ui.Components.EditTextBoldCursor field,
            int inputType, int imeOptions) {
        final org.telegram.ui.Components.OutlineTextContainerView container =
            new org.telegram.ui.Components.OutlineTextContainerView(context);
        container.setText(label);
        field.setSingleLine(true);
        field.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        field.setTextColor(themeColor("key_windowBackgroundWhiteBlackText"));
        field.setHintTextColor(themeColor("key_windowBackgroundWhiteHintText"));
        field.setBackground(null);
        field.setCursorSize(dp(context, 20));
        field.setCursorWidth(1.5f);
        field.setInputType(inputType);
        field.setImeOptions(imeOptions
            | android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        field.setPadding(0, dp(context, 16), 0, dp(context, 16));
        field.setFocusable(true);
        field.setFocusableInTouchMode(true);
        container.attachEditText(field);
        android.widget.FrameLayout.LayoutParams params =
            new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        params.leftMargin = dp(context, 16);
        params.rightMargin = dp(context, 16);
        container.addView(field, params);
        field.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View view, boolean hasFocus) {
                container.animateSelection(hasFocus,
                    field.getText().length() > 0);
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[cloud] configure bot field focus=" + hasFocus);
            }
        });
        View.OnClickListener tapField = new View.OnClickListener() {
            @Override public void onClick(View view) {
                boolean focused = field.requestFocus();
                org.telegram.messenger.AndroidUtilities.showKeyboard(field);
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[cloud] configure bot field tapped focus=" + focused);
            }
        };
        field.setOnClickListener(tapField);
        container.setOnClickListener(tapField);
        field.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text,
                    int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence text,
                    int start, int before, int count) {}
            @Override public void afterTextChanged(
                    android.text.Editable text) {
                container.animateSelection(field.isFocused(),
                    text.length() > 0);
            }
        });
        container.animateSelection(false, field.getText().length() > 0,
            false);
        return container;
    }


    protected void copyQuantaId() {
        copyQuantaId(true);
    }

    protected void copyQuantaId(boolean showBulletin) {
        String code = com.quanta.core.QuantaServerConfig.quantaId();
        com.quanta.core.QuantaLog.i("QuantaNative",
            "[identity] copy tapped present=" + (code != null));
        if (code == null) {
            bulletin(QuantaStrings.get(
                "quanta_id_unavailable", "Quanta ID unavailable"),
                "error");
            com.quanta.core.QuantaLog.w("QuantaNative",
                "[identity] copy failed no code");
            return;
        }
        try {
            ClipboardManager clipboard = (ClipboardManager)
                getParentActivity().getSystemService(
                    Context.CLIPBOARD_SERVICE);
            clipboard.setPrimaryClip(
                ClipData.newPlainText("Quanta ID", code));
            if (showBulletin) {
                bulletin(QuantaStrings.get(
                    "quanta_id_copied", "Quanta ID copied"), "copy");
            }
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[identity] copy success bulletin=" + showBulletin);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNative",
                "[identity] copy failed", t);
            bulletin(QuantaStrings.get(
                "quanta_id_failed", "Could not update Quanta ID"),
                "error");
        }
    }

    protected void shareQuantaId() {
        String code = com.quanta.core.QuantaServerConfig.quantaId();
        com.quanta.core.QuantaLog.i("QuantaNative",
            "[identity] share tapped present=" + (code != null));
        if (code == null) {
            bulletin(QuantaStrings.get(
                "quanta_id_unavailable", "Quanta ID unavailable"),
                "error");
            com.quanta.core.QuantaLog.w("QuantaNative",
                "[identity] share failed no code");
            return;
        }
        try {
            invokeBaseMethod("showShareLinkAlert",
                new Class<?>[]{String.class, int.class, int.class,
                    int.class}, code,
                    clientStringId("SettingLinkToSavedMessages"),
                    clientStringId("SettingLinkToUser"),
                    clientStringId("SettingLinkToChats"));
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[identity] share success");
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNative",
                "[identity] share failed", t);
            bulletin(QuantaStrings.get(
                "quanta_id_failed", "Could not update Quanta ID"),
                "error");
        }
    }

    protected boolean showQuantaIdMenu(View view) {
        com.quanta.core.QuantaLog.i("QuantaNative",
            "[identity] long press copy/share menu");
        boolean shown = QuantaPresets.showGlassSelector(
            getParentActivity(), view, "quantaId",
            new CharSequence[]{QuantaStrings.get(
                    "quanta_id_copy", "Copy ID"),
                QuantaStrings.get("quanta_id_share", "Share ID")},
            -1, false, "[identity]",
            new int[]{drawableId("msg_copy"), drawableId("msg_share")},
            new java.util.function.IntConsumer() {
                @Override
                public void accept(int value) {
                    if (value == 0) {
                        copyQuantaId();
                    } else {
                        shareQuantaId();
                    }
                }
            }, new Runnable() {
                @Override
                public void run() {
                    com.quanta.core.QuantaLog.i("QuantaNative",
                        "[identity] copy/share menu cancelled");
                }
            });
        if (shown) {
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[identity] copy/share morph menu shown");
            QuantaPresets.trackGlassDrag(getParentActivity(),
                "[identity]", view);
        } else {
            com.quanta.core.QuantaLog.w("QuantaNative",
                "[identity] copy/share morph menu failed");
        }
        return true;
    }

    protected void showConfigureBotSheet() {
        try {
            Context context = getParentActivity();
            JSONObject cloud = cloudData();
            final String current = cloud.optString("botUsername",
                "quantacloudbot");
            final boolean custom = cloud.optBoolean("ownBot");
            LinearLayout column = new LinearLayout(context);
            column.setOrientation(LinearLayout.VERTICAL);
            column.setPadding(dp(context, 16), dp(context, 12),
                dp(context, 16), dp(context, 12));
            final org.telegram.ui.Components.EditTextBoldCursor tokenField =
                new org.telegram.ui.Components.EditTextBoldCursor(context);
            LinearLayout.LayoutParams tokenParams =
                new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            column.addView(botField(context, QuantaStrings.get(
                    "cloud_bot_token_hint", "Token from @BotFather"),
                tokenField, android.text.InputType.TYPE_CLASS_TEXT
                    | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD,
                android.view.inputmethod.EditorInfo.IME_ACTION_DONE),
                tokenParams);
            final LinearLayout statusRow = new LinearLayout(context);
            statusRow.setOrientation(LinearLayout.HORIZONTAL);
            statusRow.setGravity(Gravity.CENTER_VERTICAL);
            statusRow.setVisibility(View.GONE);
            RadialProgressView spinner =
                new RadialProgressView(context, null);
            spinner.setSize(dp(context, 18));
            spinner.setProgressColor(themeColor("key_chats_menuItemIcon"));
            statusRow.addView(spinner, new LinearLayout.LayoutParams(
                dp(context, 24), dp(context, 24)));
            final TextView statusView = new TextView(context);
            statusView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            statusView.setTextColor(themeColor("key_dialogTextGray3"));
            statusView.setPadding(dp(context, 10), 0, 0, 0);
            statusRow.addView(statusView, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            LinearLayout.LayoutParams statusParams =
                new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            statusParams.topMargin = dp(context, 12);
            column.addView(statusRow, statusParams);
            final RadialProgressView statusSpinner = spinner;
            String message = QuantaStrings.get(custom
                    ? "cloud_own_bot_info" : "cloud_own_bot_default",
                    custom
                        ? "Backups will use @{username}. Tap to change or remove."
                        : "Backups use @quantacloudbot. Tap to use your own bot.")
                .replace("{username}", current);
            final Runnable[] sheetControls = new Runnable[2];
            showCloudSheet(QuantaStrings.get(
                    "cloud_own_bot", "Configure bot"),
                message, column, QuantaStrings.get(
                    "cloud_bot_validate", "Validate and use"),
                false, new Runnable() {
                    @Override public void run() {
                        String token =
                            tokenField.getText().toString().trim();
                        tokenField.setEnabled(false);
                        statusRow.setVisibility(View.VISIBLE);
                        statusSpinner.setVisibility(View.VISIBLE);
                        statusView.setTextColor(
                            themeColor("key_dialogTextGray3"));
                        statusView.setText(QuantaStrings.get(
                            "cloud_bot_validating", "Validating bot\u2026"));
                        org.telegram.messenger.AndroidUtilities
                            .hideKeyboard(tokenField);
                        com.quanta.core.QuantaLog.i("QuantaNative",
                            "[cloud] configure bot validate tapped");
                        try {
                            com.quanta.core.QuantaDexLoader.extrasCall(
                                "com.quanta.others.QuantaCloud",
                                "nativeConfigureBot",
                                new Class<?>[]{String.class},
                                token);
                        } catch (Throwable t) {
                            com.quanta.core.QuantaLog.e("QuantaNative",
                                "[cloud] configure bot failed", t);
                            statusSpinner.setVisibility(View.GONE);
                            statusView.setTextColor(
                                themeColor("key_text_RedRegular"));
                            statusView.setText(QuantaStrings.get(
                                "update_failed_info",
                                "Check your connection and try again"));
                            tokenField.setEnabled(true);
                            if (sheetControls[1] != null) {
                                sheetControls[1].run();
                            }
                            return;
                        }
                        final int[] polls = new int[1];
                        com.quanta.core.QuantaClient.postViewDelayed(statusRow, new Runnable() {
                            @Override public void run() {
                                if (!statusRow.isAttachedToWindow()) {
                                    return;
                                }
                                if (++polls[0] > 160) {
                                    statusSpinner.setVisibility(View.GONE);
                                    statusView.setTextColor(themeColor(
                                        "key_text_RedRegular"));
                                    statusView.setText(QuantaStrings.get(
                                        "update_failed_info",
                                        "Check your connection and try again"));
                                    tokenField.setEnabled(true);
                                    if (sheetControls[1] != null) {
                                        sheetControls[1].run();
                                    }
                                    com.quanta.core.QuantaLog.w(
                                        "QuantaNative",
                                        "[cloud] configure bot sheet poll"
                                            + " timeout, retry re-enabled");
                                    return;
                                }
                                permDataCache.clear();
                                JSONObject state = cloudData();
                                if (state.optBoolean("ownBotValidating")) {
                                    String stage =
                                        state.optString("ownBotStage");
                                    statusView.setText("storage".equals(stage)
                                        ? QuantaStrings.get(
                                            "cloud_bot_checking_storage",
                                            "Checking bot storage\u2026")
                                        : QuantaStrings.get(
                                            "cloud_bot_validating",
                                            "Validating bot\u2026")
                                            + (stage.length() > 10
                                                ? " " + stage.substring(11)
                                                : ""));
                                    com.quanta.core.QuantaClient.postViewDelayed(statusRow, this, 500);
                                    return;
                                }
                                String result =
                                    state.optString("ownBotResult");
                                if (result.length() == 0) {
                                    com.quanta.core.QuantaClient.postViewDelayed(statusRow, this, 500);
                                    return;
                                }
                                statusSpinner.setVisibility(View.GONE);
                                boolean saved =
                                    "cloud_bot_saved".equals(result);
                                statusView.setTextColor(themeColor(saved
                                    ? "key_windowBackgroundWhiteGreenText"
                                    : "key_text_RedRegular"));
                                final String resultText =
                                    QuantaStrings.get(result,
                                        saved ? "Own bot saved"
                                            : "Bot token is invalid")
                                        .replace("{username}",
                                            state.optString(
                                                "ownBotResultUsername"));
                                statusView.setText(resultText);
                                tokenField.setEnabled(!saved);
                                com.quanta.core.QuantaLog.i("QuantaNative",
                                    "[cloud] configure bot sheet result="
                                        + result);
                                adapterUpdate();
                                if (saved) {
                                    tokenField.setText("");
                                }
                                if (saved && sheetControls[0] != null) {
                                    com.quanta.core.QuantaLog.i(
                                        "QuantaNative",
                                        "[cloud] configure bot sheet"
                                            + " auto-close after save");
                                    sheetControls[0].run();
                                    bulletin(resultText);
                                } else if (sheetControls[1] != null) {
                                    sheetControls[1].run();
                                }
                            }
                        }, 500);
                    }
                }, "configure bot",
                custom ? QuantaStrings.get(
                    "cloud_bot_remove", "Remove own bot") : null,
                custom ? new Runnable() {
                    @Override public void run() {
                        com.quanta.core.QuantaLog.i("QuantaNative",
                            "[cloud] configure bot remove tapped");
                        cloudAction("removeOwnBot");
                        adapterUpdate();
                    }
                } : null, tokenField, true, sheetControls, false);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNative",
                "configure bot sheet failed", t);
        }
    }

    private void showCloudSheet(String title, String message, View cardRow,
            String buttonText, boolean red, final Runnable action,
            final String label) {
        showCloudSheet(title, message, cardRow, buttonText, red, action,
            label, null, null, null);
    }

    private void showCloudSheet(String title, String message, View cardRow,
            String buttonText, boolean red, final Runnable action,
            final String label, final String secondaryText,
            final Runnable secondaryAction, final View focusView) {
        showCloudSheet(title, message, cardRow, buttonText, red, action,
            label, secondaryText, secondaryAction, focusView, false, null,
            false);
    }

    private boolean showCloudSheet(String title, String message, View cardRow,
            String buttonText, boolean red, final Runnable action,
            final String label, final String secondaryText,
            final Runnable secondaryAction, final View focusView,
            final boolean keepOpen, final Runnable[] controls,
            final boolean lockedCentered) {
        try {
            final Context context = getParentActivity();
            if (destroyed || context == null) {
                com.quanta.core.QuantaLog.w("QuantaNative",
                    "[cloud] " + label + " sheet deferred"
                    + " reason=no-parent-activity");
                return false;
            }
            LinearLayout[] contentOut = new LinearLayout[1];
            android.widget.FrameLayout[] rootOut =
                new android.widget.FrameLayout[1];
            final Object sheet = makeSheet(contentOut, rootOut,
                label + " sheet failed");
            if (sheet == null) {
                com.quanta.core.QuantaLog.w("QuantaNative",
                    "[cloud] " + label + " sheet unavailable");
                return false;
            }
            final boolean[] locked = new boolean[]{lockedCentered};
            if (lockedCentered) {
                try {
                    for (String setter : new String[]{"setCanDismissWithSwipe",
                            "setCanDismissWithTouchOutside", "setCancelable",
                            "setCanceledOnTouchOutside"}) {
                        sheet.getClass().getMethod(setter, boolean.class)
                            .invoke(sheet, false);
                    }
                    Class<?> delegateClass = Class.forName(
                        "org.telegram.ui.ActionBar.BottomSheet"
                        + "$BottomSheetDelegateInterface");
                    Object delegate = Proxy.newProxyInstance(
                        delegateClass.getClassLoader(),
                        new Class<?>[]{delegateClass},
                        (proxy, method, args) -> {
                            Object result = QuantaClient.proxyObjectMethod(
                                proxy, method, args);
                            return result != QuantaClient.proxyUnhandled ? result
                                : "canDismiss".equals(method.getName())
                                    ? !locked[0]
                                    : QuantaClient.proxyDefault(method);
                        });
                    sheet.getClass().getMethod("setDelegate", delegateClass)
                        .invoke(sheet, delegate);
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.e("QuantaNative",
                        "[cloud] " + label + " sheet guard failed", t);
                }
            }
            LinearLayout content = contentOut[0];
            content.setPadding(dp(context, 20), dp(context, 8), dp(context, 20),
                dp(context, 24));
            if (lockedCentered) {
                LinearLayout lottie = buildLottieColumn(context,
                    "utyan_saved_messages", false, null);
                if (lottie != null) {
                    content.addView(lottie, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT));
                }
            }
            TextView titleView = new TextView(context);
            titleView.setText(title);
            titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 22);
            titleView.setTypeface(
                org.telegram.messenger.AndroidUtilities.bold());
            titleView.setTextColor(themeColor("key_dialogTextBlack"));
            titleView.setGravity(lockedCentered ? Gravity.CENTER : Gravity.START);
            content.addView(titleView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
            if (message != null) {
                TextView messageView = new TextView(context);
                messageView.setText(message);
                messageView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
                messageView.setTextColor(themeColor("key_dialogTextGray3"));
                messageView.setGravity(Gravity.START);
                messageView.setLineSpacing(0, 1.45f);
                LinearLayout.LayoutParams messageParams =
                    new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                messageParams.topMargin = dp(context, 6);
                content.addView(messageView, messageParams);
            }
            if (cardRow != null) {
                LinearLayout card = new LinearLayout(context);
                card.setOrientation(LinearLayout.VERTICAL);
                card.setPadding(0, dp(context, 8), 0, dp(context, 8));
                card.setBackground(roundedBg("key_windowBackgroundWhite", 18));
                card.addView(cardRow, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
                LinearLayout.LayoutParams cardParams =
                    new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                cardParams.topMargin = dp(context, 18);
                content.addView(card, cardParams);
            }
            final boolean[] acted = new boolean[1];
            TextView button = new TextView(context);
            button.setText(buttonText);
            button.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
            button.setTypeface(
                org.telegram.messenger.AndroidUtilities.bold());
            button.setTextColor(themeColor("key_featuredStickers_buttonText"));
            button.setGravity(Gravity.CENTER);
            button.setBackground(roundedBg(red ? "key_text_RedRegular"
                : "key_featuredStickers_addButton", 25));
            button.setClickable(true);
            button.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View view) {
                    acted[0] = true;
                    com.quanta.core.QuantaLog.i("QuantaNative",
                        "[cloud] " + label + " sheet action tapped");
                    if (keepOpen) {
                        view.setEnabled(false);
                        view.setAlpha(0.6f);
                    } else {
                        locked[0] = false;
                        try {
                            sheet.getClass().getMethod("dismiss")
                                .invoke(sheet);
                        } catch (Throwable t) {
                            com.quanta.core.QuantaLog.e("QuantaNative",
                                "[cloud] " + label
                                + " sheet dismiss failed", t);
                        }
                    }
                    action.run();
                }
            });
            LinearLayout.LayoutParams buttonParams =
                new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 52));
            buttonParams.topMargin = dp(context, 16);
            content.addView(button, buttonParams);
            if (controls != null) {
                controls[0] = new Runnable() {
                    @Override public void run() {
                        acted[0] = true;
                        locked[0] = false;
                        try {
                            sheet.getClass().getMethod("dismiss")
                                .invoke(sheet);
                        } catch (Throwable t) {
                            com.quanta.core.QuantaLog.e("QuantaNative",
                                "[cloud] " + label
                                + " sheet dismiss failed", t);
                        }
                    }
                };
                controls[1] = new Runnable() {
                    @Override public void run() {
                        button.setEnabled(true);
                        button.setAlpha(1f);
                    }
                };
            }
            if (secondaryText != null && secondaryAction != null) {
                TextView secondary = new TextView(context);
                secondary.setText(secondaryText);
                secondary.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
                secondary.setTypeface(
                    org.telegram.messenger.AndroidUtilities.bold());
                secondary.setTextColor(themeColor("key_text_RedRegular"));
                secondary.setGravity(Gravity.CENTER);
                secondary.setClickable(true);
                secondary.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View view) {
                        acted[0] = true;
                        com.quanta.core.QuantaLog.i("QuantaNative",
                            "[cloud] " + label
                            + " sheet secondary tapped");
                        locked[0] = false;
                        try {
                            sheet.getClass().getMethod("dismiss")
                                .invoke(sheet);
                        } catch (Throwable t) {
                            com.quanta.core.QuantaLog.e("QuantaNative",
                                "[cloud] " + label
                                + " sheet dismiss failed", t);
                        }
                        secondaryAction.run();
                    }
                });
                LinearLayout.LayoutParams secondaryParams =
                    new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        dp(context, 44));
                secondaryParams.topMargin = dp(context, 4);
                content.addView(secondary, secondaryParams);
            }
            if (!keepOpen) {
            TextView cancel = new TextView(context);
            cancel.setText(QuantaStrings.getString(QuantaStrings.CANCEL,
                "Cancel"));
            cancel.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            cancel.setTextColor(themeColor("key_dialogTextGray3"));
            cancel.setGravity(Gravity.CENTER);
            cancel.setClickable(true);
            cancel.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View view) {
                    acted[0] = true;
                    com.quanta.core.QuantaLog.i("QuantaNative",
                        "[cloud] " + label + " sheet cancelled");
                    locked[0] = false;
                    try {
                        sheet.getClass().getMethod("dismiss").invoke(sheet);
                    } catch (Throwable t) {
                        com.quanta.core.QuantaLog.e("QuantaNative",
                            "[cloud] " + label + " sheet dismiss failed", t);
                    }
                }
            });
            LinearLayout.LayoutParams cancelParams =
                new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 44));
            cancelParams.topMargin = dp(context, 4);
            content.addView(cancel, cancelParams);
            }
            sheet.getClass().getMethod("setOnDismissListener",
                android.content.DialogInterface.OnDismissListener.class)
                .invoke(sheet,
                    new android.content.DialogInterface.OnDismissListener() {
                        @Override public void onDismiss(
                                android.content.DialogInterface dialog) {
                            if (focusView != null) {
                                org.telegram.messenger.AndroidUtilities
                                    .hideKeyboard(focusView);
                            }
                            if (!acted[0]) {
                                com.quanta.core.QuantaLog.i("QuantaNative",
                                    "[cloud] " + label
                                    + " sheet dismissed");
                            }
                        }
                    });
            if (focusView != null) {
                sheet.getClass().getMethod("setFocusable", boolean.class)
                    .invoke(sheet, true);
            }
            sheet.getClass().getMethod("setCustomView", View.class)
                .invoke(sheet, rootOut[0]);
            sheet.getClass().getMethod("show").invoke(sheet);
            if (lockedCentered) {
                sheet.getClass().getMethod("setAllowNestedScroll",
                    boolean.class).invoke(sheet, true);
            }
            if (focusView != null && keepOpen) {
                focusView.clearFocus();
            }
            if (focusView != null && !keepOpen) {
                org.telegram.messenger.AndroidUtilities.runOnUIThread(
                    new Runnable() {
                        @Override public void run() {
                            boolean focused = focusView.requestFocus();
                            org.telegram.messenger.AndroidUtilities
                                .showKeyboard(focusView);
                            com.quanta.core.QuantaLog.i("QuantaNative",
                                "[cloud] " + label
                                + " sheet keyboard requested focus="
                                + focused);
                        }
                    }, 250);
            }
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[cloud] " + label + " sheet shown locked=" + lockedCentered
                + " spring=" + (lockedCentered ? "nestedScroll" : "none")
                + " lottie=" + (lockedCentered
                    ? "utyan_saved_messages" : "none"));
            return true;
        } catch (Throwable t) {
            if (destroyed || getParentActivity() == null) {
                com.quanta.core.QuantaLog.w("QuantaNative",
                    "[cloud] " + label + " sheet deferred"
                    + " reason=no-parent-activity");
            } else {
                com.quanta.core.QuantaLog.e("QuantaNative",
                    label + " sheet failed", t);
            }
            return false;
        }
    }

    public static class LanguagePage extends QuantaNativeSettings {

        private LinearLayout introColumn;
        private View introLottie;

        private static final String[][] languages = {
            {"ar", "\u0627\u0644\u0639\u0631\u0628\u064a\u0629"},
            {"be", "\u0411\u0435\u043b\u0430\u0440\u0443\u0441\u043a\u0430\u044f"},
            {"fa", "\u0641\u0627\u0631\u0633\u06cc"},
            {"ja-raw", "\u65e5\u672c\u8a9e"},
            {"pt-br", "Portugu\u00eas (Brasil)"},
            {"qicui", "Qicui"},
            {"ru", "\u0420\u0443\u0441\u0441\u043a\u0438\u0439"},
            {"uk", "\u0423\u043a\u0440\u0430\u0457\u043d\u0441\u044c\u043a\u0430"},
            {"uz", "O'zbek"},
            {"zh-hans-raw", "\u7b80\u4f53\u4e2d\u6587"}
        };

        @Override
        public String getTitle() {
            return QuantaStrings.getString(QuantaStrings.LANGUAGE, "Language");
        }

        static String selectedLanguage() {
            try {
                Class<?> controllerClass =
                    Class.forName("com.exteragram.messenger.plugins.PluginsController");
                Object controller = controllerClass.getMethod("getInstance").invoke(null);
                Class<?> cls = controller.getClass();
                Object prefs = null;
                while (cls != null && prefs == null) {
                    try {
                        java.lang.reflect.Field field = cls.getDeclaredField("preferences");
                        field.setAccessible(true);
                        prefs = field.get(controller);
                    } catch (NoSuchFieldException e) {
                        cls = cls.getSuperclass();
                    }
                }
                String selected = (String) prefs.getClass()
                    .getMethod("getString", String.class, String.class)
                    .invoke(prefs, "plugin_setting_quanta_selected_language", null);
                if (selected != null && !selected.isEmpty()) {
                    return selected;
                }
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaNative", "selected language failed", t);
            }
            try {
                Class<?> lcClass = Class.forName("org.telegram.messenger.LocaleController");
                Object lc = lcClass.getMethod("getInstance").invoke(null);
                Object info = lcClass.getMethod("getCurrentLocaleInfo").invoke(lc);
                if (info != null) {
                    String code = (String) info.getClass().getMethod("getLangCode").invoke(info);
                    if (code != null && !code.isEmpty()) {
                        code = code.toLowerCase();
                        if (code.startsWith("ja")) {
                            return "ja-raw";
                        }
                        if (code.startsWith("zh")) {
                            return "zh-hans-raw";
                        }
                        if (code.startsWith("pt")) {
                            return "pt-br";
                        }
                        return code;
                    }
                }
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaNative", "client language failed", t);
            }
            return "en";
        }

        private String englishName(String code) {
            try {
                String clean = code.replace("-raw", "");
                String[] parts = clean.split("-");
                Locale locale = parts.length > 1
                    ? new Locale(parts[0], parts[1]) : new Locale(parts[0]);
                String name = locale.getDisplayLanguage(Locale.ENGLISH);
                if (name != null && !name.isEmpty()) {
                    return name;
                }
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaNativeSettings", "englishName: caught Throwable", ignored);
            }
            return code.replace("-raw", "");
        }

        private UItem lottieItem() {
            if (collectingSearch) {
                return null;
            }
            try {
                Context context = getParentActivity();
                if (introColumn != null) {
                    Class<?> lottieClass = Class.forName("org.telegram.ui.Components.RLottieImageView");
                    lottieClass.getMethod("setColorFilter", int.class, PorterDuff.Mode.class)
                        .invoke(introLottie, themeColor("key_windowBackgroundWhiteGrayIcon"),
                            PorterDuff.Mode.SRC_IN);
                    UItem cached = UItem.asCustom(499, introColumn);
                    cached.transparent = true;
                    return cached;
                }
                View[] lottieOut = new View[1];
                LinearLayout column = buildLottieColumn(context, "msg_translate", true, lottieOut);
                if (column == null) {
                    return null;
                }
                introColumn = column;
                introLottie = lottieOut[0];
                UItem item = UItem.asCustom(499, column);
                item.transparent = true;
                return item;
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaNative", "language intro failed", t);
                return null;
            }
        }

        @Override
        protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
            if (fillSearchIfExpanded(items)) {
                return;
            }
            UItem intro = lottieItem();
            if (intro != null) {
                items.add(intro);
            }
            items.add(UItem.asHeader(QuantaStrings.getString(QuantaStrings.AVAILABLE_LANGUAGES,
                "Available Languages")));
            String selected = selectedLanguage();
            UItem defaultItem = UItem.asRadio(500, QuantaStrings.getString(QuantaStrings.DEFAULT, "Default"),
                QuantaStrings.getString(QuantaStrings.ENGLISH, "English"));
            defaultItem.setChecked("en".equals(selected));
            defaultItem.setSearchable(this);
            defaultItem.setLinkAlias(toCamelAlias("languageEn"), this);
            items.add(defaultItem);
            for (int i = 0; i < languages.length; i++) {
                UItem item = UItem.asRadio(501 + i, englishName(languages[i][0]),
                    languages[i][1]);
                item.setChecked(languages[i][0].equals(selected));
                item.setSearchable(this);
                item.setLinkAlias(toCamelAlias("language_" + languages[i][0].replace("-", "_")), this);
                items.add(item);
            }
        }

        @Override
        protected void onClick(UItem item, View view, int position, float x, float y) {
            if (clickSearchIfExpanded(item)) {
                return;
            }
            String code = null;
            String name = null;
            if (item.id == 500) {
                code = "en";
                name = "English";
            } else if (item.id >= 501 && item.id < 501 + languages.length) {
                code = languages[item.id - 501][0];
                name = languages[item.id - 501][1];
            }
            if (code == null) {
                return;
            }
            fireRipple(view);
            pythonCallback("nativeLanguageChanged", code, name);
            adapterUpdate();
            bulletin(QuantaStrings.getString(QuantaStrings.LANGUAGE_CHANGED_TO, "Language changed to")
                + " " + name);
        }
    }

    protected Object pythonCall(String method, Object... args) {
        try {
            return Python.getInstance().getModule("ElyxPlugins.quanta.main").callAttr(method, args);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNative", "call failed " + method, t);
            return null;
        }
    }

    private static final java.util.HashMap<String, Object[]> permDataCache =
        new java.util.HashMap<String, Object[]>();
    private static final java.util.LinkedHashMap<String, Drawable> pluginIconCache =
        new java.util.LinkedHashMap<String, Drawable>(32, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(
                    java.util.Map.Entry<String, Drawable> eldest) {
                return size() > 32;
            }
        };
    private static int pluginIconCacheHits;
    private static int pluginIconCacheMisses;


    protected View pluginIconView(String iconPath, String pack, int index, int sizeDp, int radiusDp) {
        Context context = getParentActivity();
        try {
            Class<?> imageViewClass = Class.forName("org.telegram.ui.Components.BackupImageView");
            View imageView = (View) imageViewClass.getConstructor(Context.class).newInstance(context);
            imageViewClass.getMethod("setRoundRadius", int.class).invoke(imageView, dp(context, radiusDp));
            boolean loaded = false;
            if (iconPath != null && !iconPath.isEmpty()
                    && !"null".equals(iconPath)) {
                try {
                    File iconFile = new File(iconPath);
                    String cacheKey = iconPath + "|"
                        + (iconFile.isFile()
                            ? (iconFile.lastModified() ^ iconFile.length()) : 0);
                    Drawable drawable;
                    synchronized (pluginIconCache) {
                        drawable = pluginIconCache.get(cacheKey);
                        if (drawable != null) {
                            pluginIconCacheHits++;
                        } else {
                            pluginIconCacheMisses++;
                        }
                        if ((pluginIconCacheHits + pluginIconCacheMisses) % 32 == 0) {
                            com.quanta.core.QuantaLog.i("QuantaNative",
                                "[permissions] plugin icon cache hits="
                                    + pluginIconCacheHits + " misses="
                                    + pluginIconCacheMisses + " size="
                                    + pluginIconCache.size());
                        }
                    }
                    if (drawable == null) {
                        drawable = Drawable.createFromPath(iconPath);
                        if (drawable == null) {
                            throw new IllegalArgumentException(
                                "custom icon decode failed");
                        }
                        synchronized (pluginIconCache) {
                            pluginIconCache.put(cacheKey, drawable);
                        }
                    }
                    Drawable.ConstantState state = drawable.getConstantState();
                    imageViewClass.getMethod("setImageDrawable", Drawable.class)
                        .invoke(imageView, state == null ? drawable
                            : state.newDrawable());
                    loaded = true;
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.e("QuantaNative",
                        "[permissions] plugin icon load failed custom path="
                            + iconPath, t);
                }
            }
            if (!loaded && pack != null && !pack.isEmpty() && index >= 0) {
                try {
                    Class<?> userConfigClass = Class.forName("org.telegram.messenger.UserConfig");
                    int account = userConfigClass.getField("selectedAccount").getInt(null);
                    Class<?> mediaClass = Class.forName("org.telegram.messenger.MediaDataController");
                    Object media = mediaClass.getMethod("getInstance", int.class).invoke(null, account);
                    Object provider = null;
                    try {
                        provider = getClass().getMethod("getResourceProvider").invoke(this);
                    } catch (Throwable ignored) {
                        com.quanta.core.QuantaLog.e("QuantaNativeSettings", "pluginIconView: caught Throwable", ignored);
                    }
                    Class<?> providerClass = Class.forName("org.telegram.ui.ActionBar.Theme$ResourcesProvider");
                    mediaClass.getMethod("setPlaceholderImageByIndex",
                        imageViewClass, String.class, int.class, String.class, providerClass)
                        .invoke(media, imageView, pack, index, "150_150", provider);
                    loaded = true;
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.e("QuantaNative", "plugin icon failed", t);
                }
            }
            if (!loaded) {
                int icon = drawableId("msg_plugins_solar");
                if (icon == 0) {
                    icon = drawableId("msg_plugins");
                }
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[permissions] plugin icon fallback msg_plugins_solar pack="
                        + pack + " index=" + index + " custom=" + iconPath
                        + " drawable=" + icon);
                if (icon != 0) {
                    imageViewClass.getMethod("setImageResource", int.class).invoke(imageView, icon);
                    imageViewClass.getMethod("setColorFilter", ColorFilter.class).invoke(imageView,
                        new PorterDuffColorFilter(themeColor("key_windowBackgroundWhiteGrayText"), PorterDuff.Mode.MULTIPLY));
                    int padding = dp(context, Math.max(6, sizeDp / 5));
                    imageView.setPadding(padding, padding, padding, padding);
                }
            }
            imageView.setLayoutParams(new LinearLayout.LayoutParams(dp(context, sizeDp), dp(context, sizeDp)));
            return imageView;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNative", "plugin icon view failed", t);
            return null;
        }
    }

    protected LinearLayout buildLottieColumn(Context context, String rawName,
            boolean tint, View[] lottieOut) throws Exception {
        Class<?> rawClass = Class.forName("org.telegram.messenger.R$raw");
        int lottieId = rawClass.getField(rawName).getInt(null);
        if (lottieId == 0) {
            return null;
        }
        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(Gravity.CENTER_HORIZONTAL);
        column.setPadding(0, dp(context, 16), 0, dp(context, 4));
        Class<?> lottieClass = Class.forName("org.telegram.ui.Components.RLottieImageView");
        View lottie = (View) lottieClass.getConstructor(Context.class).newInstance(context);
        int size = dp(context, 120);
        lottieClass.getMethod("setAnimation", int.class, int.class, int.class)
            .invoke(lottie, lottieId, size, size);
        if (tint) {
            lottieClass.getMethod("setColorFilter", int.class, PorterDuff.Mode.class)
                .invoke(lottie, themeColor("key_windowBackgroundWhiteGrayIcon"),
                    PorterDuff.Mode.SRC_IN);
        }
        lottieClass.getMethod("playAnimation").invoke(lottie);
        column.addView(lottie, new LinearLayout.LayoutParams(size, size));
        if (lottieOut != null) {
            lottieOut[0] = lottie;
        }
        return column;
    }

    protected Object makeSheet(LinearLayout[] contentOut,
            android.widget.FrameLayout[] rootOut, String logMsg) {
        try {
            Context context = getParentActivity();
            if (destroyed || context == null) {
                com.quanta.core.QuantaLog.w("QuantaNative",
                    "[sheet] deferred reason=no-parent-activity " + logMsg);
                return null;
            }
            Class<?> sheetClass = Class.forName("org.telegram.ui.ActionBar.BottomSheet");
            Object provider = null;
            try {
                provider = getClass().getMethod("getResourceProvider").invoke(this);
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.w("QuantaNativeSettings",
                    "makeSheet: resource provider unavailable");
            }
            Class<?> providerClass =
                Class.forName("org.telegram.ui.ActionBar.Theme$ResourcesProvider");
            Object sheet = sheetClass
                .getConstructor(Context.class, boolean.class, providerClass)
                .newInstance(context, false, provider);
            sheetClass.getMethod("setApplyBottomPadding", boolean.class)
                .invoke(sheet, false);
            sheetClass.getMethod("setApplyTopPadding", boolean.class)
                .invoke(sheet, false);
            sheetClass.getMethod("fixNavigationBar", int.class)
                .invoke(sheet, themeColor("key_windowBackgroundGray"));
            android.widget.FrameLayout root = new android.widget.FrameLayout(context);
            android.graphics.drawable.GradientDrawable sheetBg =
                new android.graphics.drawable.GradientDrawable();
            float corner = dp(context, 24);
            sheetBg.setCornerRadii(new float[]{corner, corner, corner, corner, 0, 0, 0, 0});
            sheetBg.setColor(themeColor("key_windowBackgroundGray"));
            root.setBackground(sheetBg);
            androidx.core.widget.NestedScrollView scroll =
                new androidx.core.widget.NestedScrollView(context);
            root.addView(scroll, new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
            LinearLayout content = new LinearLayout(context);
            content.setOrientation(LinearLayout.VERTICAL);
            scroll.addView(content);
            View handle = new View(context);
            android.graphics.drawable.GradientDrawable handleBg =
                new android.graphics.drawable.GradientDrawable();
            handleBg.setCornerRadius(dp(context, 2));
            handleBg.setColor(themeColor("key_dialogTextGray3"));
            handle.setBackground(handleBg);
            LinearLayout.LayoutParams handleParams =
                new LinearLayout.LayoutParams(dp(context, 36), dp(context, 4));
            handleParams.gravity = Gravity.CENTER_HORIZONTAL;
            handleParams.topMargin = dp(context, 10);
            handleParams.bottomMargin = dp(context, 14);
            content.addView(handle, handleParams);
            contentOut[0] = content;
            rootOut[0] = root;
            return sheet;
        } catch (Throwable t) {
            if (destroyed || getParentActivity() == null) {
                com.quanta.core.QuantaLog.w("QuantaNative",
                    "[sheet] deferred reason=no-parent-activity " + logMsg);
            } else {
                com.quanta.core.QuantaLog.e("QuantaNative", logMsg, t);
            }
            return null;
        }
    }

    private void movePermHighlight(final Context context,
            final ArrayList<View> rows, final View[] highlight,
            final float[] spring, final boolean[] placed,
            final android.animation.TimeAnimator[] animator, int index) {
        if (index < 0 || index >= rows.size() || highlight[0] == null) {
            return;
        }
        View row = rows.get(index);
        spring[4] = row.getTop();
        spring[5] = row.getHeight();
        if (!placed[0] || !SharedConfig.animationsEnabled()) {
            if (animator[0] != null) {
                animator[0].cancel();
            }
            spring[0] = spring[4];
            spring[1] = spring[5];
            spring[2] = 0;
            spring[3] = 0;
            placed[0] = true;
            applyPermHighlight(context, highlight, spring);
            return;
        }
        if (animator[0] == null) {
            animator[0] = new android.animation.TimeAnimator();
            animator[0].setTimeListener(
                new android.animation.TimeAnimator.TimeListener() {
                    @Override
                    public void onTimeUpdate(android.animation.TimeAnimator anim,
                            long totalTime, long deltaTime) {
                        float dt = Math.min(deltaTime, 32) / 1000f;
                        if (dt <= 0) {
                            return;
                        }
                        float stiffness = 70f;
                        float damping = 2f * 0.7f * (float) Math.sqrt(stiffness);
                        int steps = Math.max(1, (int) Math.ceil(dt / (1f / 240f)));
                        float step = dt / steps;
                        for (int i = 0; i < steps; i++) {
                            spring[2] += (-stiffness * (spring[0] - spring[4])
                                - damping * spring[2]) * step;
                            spring[0] += spring[2] * step;
                            spring[3] += (-stiffness * (spring[1] - spring[5])
                                - damping * spring[3]) * step;
                            spring[1] += spring[3] * step;
                        }
                        if (Math.abs(spring[0] - spring[4]) < 0.5f
                                && Math.abs(spring[2]) < 5f
                                && Math.abs(spring[1] - spring[5]) < 0.5f
                                && Math.abs(spring[3]) < 5f) {
                            spring[0] = spring[4];
                            spring[1] = spring[5];
                            spring[2] = 0;
                            spring[3] = 0;
                            animator[0].cancel();
                        }
                        applyPermHighlight(context, highlight, spring);
                    }
                });
        }
        if (!animator[0].isRunning()) {
            animator[0].start();
        }
    }

    private void applyPermHighlight(Context context, View[] highlight, float[] spring) {
        highlight[0].setVisibility(View.VISIBLE);
        highlight[0].setTranslationY(spring[0]);
        ViewGroup.LayoutParams params = highlight[0].getLayoutParams();
        int height = Math.max(dp(context, 48), Math.round(spring[1]));
        if (params.height != height) {
            params.height = height;
            highlight[0].setLayoutParams(params);
        }
    }

    protected boolean showGlassSelector(View view, String title,
            CharSequence[] options, int current, String label,
            final java.util.function.IntConsumer listener) {
        boolean shown = QuantaPresets.showGlassSelector(
            getParentActivity(), view, title, options, current, true,
            label, null, new java.util.function.IntConsumer() {
                @Override
                public void accept(int value) {
                    if (listener != null) {
                        listener.accept(value);
                    }
                    adapterUpdate();
                }
            }, null);
        com.quanta.core.QuantaLog.i("QuantaNative",
            label + " glass selector shown=" + shown
                + " current=" + current);
        return shown;
    }

    protected void showSelectorDialog(View view, String title,
            String[][] rows, int checkedIndex, final String label,
            final java.util.function.IntConsumer onPick) {
        CharSequence[] options = new CharSequence[rows.length];
        for (int i = 0; i < rows.length; i++) {
            options[i] = rows[i][0];
        }
        java.util.function.IntConsumer listener =
            new java.util.function.IntConsumer() {
                @Override
                public void accept(int value) {
                    com.quanta.core.QuantaLog.i("QuantaNative",
                        "[permv2] " + label + " selector tapped index=" + value);
                    if (onPick != null) {
                        onPick.accept(value);
                    }
                }
            };
        if (showGlassSelector(view, title, options, checkedIndex,
                label, listener)) {
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[permv2] " + label + " selector opened checked="
                    + checkedIndex);
        }
    }

    protected void showPermSheet(String title, String subtitle, String iconPath,
            String pack, int iconIndex,
            String[][] rows, int checkedIndex, String buttonText,
            final java.util.function.IntConsumer onPick) {
        showPermSheet(title, subtitle, iconPath, pack, iconIndex, rows,
            checkedIndex, buttonText, onPick, null);
    }

    protected void showPermSheet(String title, String subtitle, String iconPath,
            String pack, int iconIndex,
            String[][] rows, int checkedIndex, String buttonText,
            final java.util.function.IntConsumer onPick,
            final Runnable onCancel) {
        final boolean[] picked = new boolean[1];
        try {
            final Context context = getParentActivity();
            LinearLayout[] contentOut = new LinearLayout[1];
            android.widget.FrameLayout[] rootOut = new android.widget.FrameLayout[1];
            final Object sheet = makeSheet(contentOut, rootOut, "perm sheet failed");
            if (sheet == null) {
                return;
            }
            LinearLayout content = contentOut[0];
            android.widget.FrameLayout root = rootOut[0];
            View iconView = buttonText == null ? null : pluginIconView(iconPath, pack, iconIndex, 72, 36);
            if (iconView != null) {
                LinearLayout.LayoutParams iconParams =
                    new LinearLayout.LayoutParams(dp(context, 72), dp(context, 72));
                iconParams.gravity = Gravity.CENTER_HORIZONTAL;
                iconParams.topMargin = dp(context, 8);
                content.addView(iconView, iconParams);
            }
            TextView titleView = new TextView(context);
            titleView.setText(title);
            titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, buttonText == null ? 24 : 20);
            try {
                Class<?> utilitiesClass = Class.forName("org.telegram.messenger.AndroidUtilities");
                titleView.setTypeface((android.graphics.Typeface)
                    utilitiesClass.getMethod("bold").invoke(null));
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaNativeSettings", "showPermSheet: caught Throwable", ignored);
            }
            titleView.setTextColor(themeColor("key_dialogTextBlack"));
            titleView.setGravity(buttonText == null ? Gravity.START : Gravity.CENTER);
            LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            titleParams.leftMargin = dp(context, buttonText == null ? 20 : 16);
            titleParams.rightMargin = dp(context, buttonText == null ? 20 : 16);
            titleParams.topMargin = dp(context, buttonText == null ? 0 : 16);
            content.addView(titleView, titleParams);
            TextView subtitleView = new TextView(context);
            subtitleView.setText(subtitle);
            subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, buttonText == null ? 15 : 13);
            subtitleView.setTextColor(themeColor("key_dialogTextGray3"));
            subtitleView.setGravity(buttonText == null ? Gravity.START : Gravity.CENTER);
            LinearLayout.LayoutParams subtitleParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            subtitleParams.leftMargin = dp(context, buttonText == null ? 20 : 16);
            subtitleParams.rightMargin = dp(context, buttonText == null ? 20 : 16);
            subtitleParams.topMargin = dp(context, 4);
            content.addView(subtitleView, subtitleParams);
            final boolean selection = buttonText == null && checkedIndex >= 0;
            final int[] selected = new int[]{checkedIndex};
            final ArrayList<View> sheetRows = new ArrayList<View>();
            final ArrayList<View> sheetRadios = new ArrayList<View>();
            final View[] highlight = new View[1];
            final float[] spring = new float[6];
            final boolean[] highlightPlaced = new boolean[1];
            final android.animation.TimeAnimator[] animator =
                new android.animation.TimeAnimator[1];
            LinearLayout card = new LinearLayout(context);
            card.setOrientation(LinearLayout.VERTICAL);
            if (!selection) {
                try {
                    card.setBackground((android.graphics.drawable.Drawable) Theme.class
                        .getMethod("createRoundRectDrawable", int.class, int.class)
                        .invoke(null, dp(context, 14), themeColor("key_windowBackgroundWhite")));
                } catch (Throwable ignored) {
                    com.quanta.core.QuantaLog.e("QuantaNativeSettings", "showPermSheet: caught Throwable", ignored);
                }
            }
            LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cardParams.leftMargin = dp(context, buttonText == null ? 20 : 16);
            cardParams.rightMargin = dp(context, buttonText == null ? 20 : 16);
            cardParams.topMargin = dp(context, 18);
            if (selection) {
                android.widget.FrameLayout wrap = new android.widget.FrameLayout(context);
                View hl = new View(context);
                android.graphics.drawable.GradientDrawable hlBg =
                    new android.graphics.drawable.GradientDrawable();
                hlBg.setCornerRadius(dp(context, 16));
                int blue = themeColor("key_featuredStickers_addButton");
                hlBg.setColor((blue & 0x00ffffff) | 0x14000000);
                hl.setBackground(hlBg);
                hl.setVisibility(View.INVISIBLE);
                highlight[0] = hl;
                wrap.addView(hl, new android.widget.FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 64), Gravity.TOP));
                wrap.addView(card, new android.widget.FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP));
                content.addView(wrap, cardParams);
            } else {
                content.addView(card, cardParams);
            }
            for (int i = 0; i < rows.length; i++) {
                final int index = i;
                LinearLayout row = new LinearLayout(context);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setMinimumHeight(dp(context, 64));
                row.setPadding(dp(context, 14), dp(context, 12), dp(context, 14), dp(context, 12));
                android.widget.FrameLayout iconBox = new android.widget.FrameLayout(context);
                android.graphics.drawable.GradientDrawable boxBg =
                    new android.graphics.drawable.GradientDrawable();
                boxBg.setCornerRadius(dp(context, 10));
                boxBg.setColor(themeColor("key_windowBackgroundGray"));
                iconBox.setBackground(boxBg);
                ImageView rowIcon = new ImageView(context);
                int iconId = drawableId(rows[i][0]);
                if (iconId != 0) {
                    rowIcon.setImageResource(iconId);
                    rowIcon.setColorFilter(themeColor("key_windowBackgroundWhiteGrayIcon"));
                }
                android.widget.FrameLayout.LayoutParams rowIconParams =
                    new android.widget.FrameLayout.LayoutParams(dp(context, 24), dp(context, 24));
                rowIconParams.gravity = Gravity.CENTER;
                iconBox.addView(rowIcon, rowIconParams);
                if (buttonText != null) {
                    row.addView(iconBox, new LinearLayout.LayoutParams(dp(context, 40), dp(context, 40)));
                }
                if (buttonText == null) {
                    try {
                        Class<?> radioClass = Class.forName("org.telegram.ui.Components.RadioButton");
                        View radio = (View) radioClass.getConstructor(Context.class).newInstance(context);
                        radioClass.getMethod("setSize", int.class).invoke(radio, dp(context, 22));
                        radioClass.getMethod("setColor", int.class, int.class).invoke(radio,
                            themeColor("key_dialogTextGray3"),
                            themeColor("key_radioBackgroundChecked"));
                        radioClass.getMethod("setChecked", boolean.class, boolean.class)
                            .invoke(radio, index == checkedIndex, true);
                        LinearLayout.LayoutParams radioParams =
                            new LinearLayout.LayoutParams(dp(context, 22), dp(context, 22));
                        radioParams.rightMargin = dp(context, 14);
                        row.addView(radio, radioParams);
                        sheetRadios.add(radio);
                    } catch (Throwable t) {
                        com.quanta.core.QuantaLog.e("QuantaNative", "radio failed", t);
                    }

                }
                LinearLayout textBlock = new LinearLayout(context);
                textBlock.setOrientation(LinearLayout.VERTICAL);
                textBlock.setGravity(Gravity.CENTER_VERTICAL);
                TextView rowTitle = new TextView(context);
                rowTitle.setText(rows[i][1]);
                rowTitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, buttonText == null ? 16 : 15);
                rowTitle.setTextColor(themeColor("key_dialogTextBlack"));
                textBlock.addView(rowTitle);
                TextView rowSub = new TextView(context);
                rowSub.setText(rows[i][2]);
                rowSub.setTextSize(TypedValue.COMPLEX_UNIT_DIP, buttonText == null ? 14 : 13);
                rowSub.setTextColor(themeColor("key_dialogTextGray3"));
                LinearLayout.LayoutParams rowSubParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rowSubParams.topMargin = dp(context, 2);
                if (rows[i][2] == null || rows[i][2].isEmpty()) {
                    rowSub.setVisibility(View.GONE);
                }
                textBlock.addView(rowSub, rowSubParams);
                LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                textParams.leftMargin = dp(context, buttonText == null ? 0 : 12);
                row.addView(textBlock, textParams);
                if (buttonText == null) {
                    row.setClickable(true);
                    if (!selection) {
                        try {
                            row.setForeground(Theme.getSelectorDrawable(false));
                        } catch (Throwable ignored) {
                            com.quanta.core.QuantaLog.e("QuantaNativeSettings", "showPermSheet: caught Throwable", ignored);
                        }
                    }
                    row.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View view) {
                            picked[0] = true;
                            if (!selection) {
                                try {
                                    sheet.getClass().getMethod("dismiss").invoke(sheet);
                                } catch (Throwable ignored) {
                                    com.quanta.core.QuantaLog.e("QuantaNativeSettings", "onClick: caught Throwable", ignored);
                                }
                            }
                            if (onPick != null) {
                                onPick.accept(index);
                            }
                            if (selection) {
                                selected[0] = index;
                                for (int r = 0; r < sheetRadios.size(); r++) {
                                    try {
                                        sheetRadios.get(r).getClass()
                                            .getMethod("setChecked", boolean.class,
                                                boolean.class)
                                            .invoke(sheetRadios.get(r), r == index, true);
                                    } catch (Throwable ignored) {
                                        com.quanta.core.QuantaLog.e("QuantaNativeSettings", "onClick: caught Throwable", ignored);
                                    }
                                }
                                movePermHighlight(context, sheetRows, highlight,
                                    spring, highlightPlaced, animator, index);
                                com.quanta.core.QuantaLog.i("QuantaNative",
                                    "[permv2] grant sheet stays open index=" + index);
                            }
                        }
                    });
                }
                LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (buttonText == null && index > 0) {
                    rowParams.topMargin = dp(context, 4);
                }
                card.addView(row, rowParams);
                sheetRows.add(row);
            }
            if (selection && checkedIndex < sheetRows.size()) {
                final View firstRow = sheetRows.get(checkedIndex);
                QuantaClient.postView(firstRow, new Runnable() {
                    @Override
                    public void run() {
                        movePermHighlight(context, sheetRows, highlight, spring,
                            highlightPlaced, animator, selected[0]);
                    }
                });
            }
            if (buttonText == null) {
                content.setPadding(0, 0, 0, dp(context, 28));
            } else {
                content.setPadding(0, 0, 0, dp(context, 102));
                LinearLayout footer = new LinearLayout(context);
                footer.setOrientation(LinearLayout.VERTICAL);
                footer.setBackgroundColor(themeColor("key_windowBackgroundGray"));
                footer.setPadding(dp(context, 16), dp(context, 12), dp(context, 16), dp(context, 28));
                android.widget.FrameLayout.LayoutParams footerParams =
                    new android.widget.FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                footerParams.gravity = Gravity.BOTTOM;
                root.addView(footer, footerParams);
                TextView button = new TextView(context);
                button.setText(buttonText);
                button.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
                try {
                    Class<?> utilitiesClass = Class.forName("org.telegram.messenger.AndroidUtilities");
                    button.setTypeface((android.graphics.Typeface)
                        utilitiesClass.getMethod("bold").invoke(null));
                } catch (Throwable ignored) {
                    com.quanta.core.QuantaLog.e("QuantaNativeSettings", "showPermSheet: caught Throwable", ignored);
                }
                button.setTextColor(themeColor("key_featuredStickers_buttonText"));
                button.setGravity(Gravity.CENTER);
                try {
                    button.setBackground((android.graphics.drawable.Drawable) Theme.class
                        .getMethod("createRoundRectDrawable", int.class, int.class)
                        .invoke(null, dp(context, 25),
                            themeColor("key_featuredStickers_addButton")));
                } catch (Throwable ignored) {
                    com.quanta.core.QuantaLog.e("QuantaNativeSettings", "showPermSheet: caught Throwable", ignored);
                }
                button.setClickable(true);
                button.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
                        try {
                            sheet.getClass().getMethod("dismiss").invoke(sheet);
                        } catch (Throwable ignored) {
                            com.quanta.core.QuantaLog.e("QuantaNativeSettings", "onClick: caught Throwable", ignored);
                        }
                    }
                });
                footer.addView(button, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 50)));
            }
            if (onCancel != null) {
                sheet.getClass().getMethod("setOnDismissListener",
                    android.content.DialogInterface.OnDismissListener.class)
                    .invoke(sheet,
                        new android.content.DialogInterface.OnDismissListener() {
                            @Override
                            public void onDismiss(
                                    android.content.DialogInterface dialog) {
                                if (!picked[0]) {
                                    onCancel.run();
                                }
                            }
                        });
            }
            sheet.getClass().getMethod("setCustomView", View.class).invoke(sheet, root);
            sheet.getClass().getMethod("show").invoke(sheet);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNative", "perm sheet failed", t);
        }
    }

    public static class PermissionsPage extends QuantaNativeSettings {

        private final java.util.HashMap<String, View> pluginRowCache =
            new java.util.HashMap<String, View>();
        private LinearLayout introColumn;
        private org.json.JSONArray plugins = new org.json.JSONArray();
        private boolean master;

        @Override
        public String getTitle() {
            return QuantaStrings.getString(QuantaStrings.PLUGIN_PERMISSIONS, "Permissions");
        }

        @Override
        public View createView(Context context) {
            View root = super.createView(context);
            syncGear();
            return root;
        }

        private void syncGear() {
            syncGear(permPageData("nativePermissionsData", null).optBoolean("master", false));
        }

        private void syncGear(boolean enabled) {
            if (actionBar == null) {
                return;
            }
            ActionBarMenu menu = actionBar.menu != null ? actionBar.menu : actionBar.createMenu();
            if (menu == null) {
                return;
            }
            ActionBarMenuItem item = menu.getItem(1003);
            if (enabled && item == null) {
                item = menu.addItem(1003, drawableId("msg_settings"));
                if (item != null) {
                    item.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View view) {
                            if (!searchExpanded) {
                                presentFragment(new PermSettingsPage());
                            }
                        }
                    });
                }
            } else if (item != null) {
                menu.setItemVisibility(1003,
                    enabled && !searchExpanded ? View.VISIBLE : View.GONE);
            }
        }

        private UItem introItem() {
            if (collectingSearch) {
                return null;
            }
            try {
                Context context = getParentActivity();
                if (introColumn != null) {
                    UItem cached = UItem.asCustom(601, introColumn);
                    cached.transparent = true;
                    return cached;
                }
                LinearLayout column = buildLottieColumn(context, "media_forbidden", false, null);
                if (column == null) {
                    return null;
                }
                introColumn = column;
                UItem item = UItem.asCustom(601, column);
                item.transparent = true;
                return item;
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaNative", "perm intro failed", t);
                return null;
            }
        }

        private UItem pluginRow(int index, JSONObject plugin) {
            String cacheKey = plugin.optString("id") + "|" + plugin.optString("name")
                + "|" + plugin.optString("levelName") + "|" + plugin.optString("iconPack")
                + "|" + plugin.optInt("iconIndex", -1)
                + "|" + plugin.optString("iconPath")
                + "|" + plugin.optLong("iconVersion", 0)
                + "|" + Theme.isCurrentThemeDark();
            View cachedRow = pluginRowCache.get(cacheKey);
            if (cachedRow != null) {
                UItem cached = UItem.asCustom(610 + index, cachedRow);
                cached.setSearchable(this);
                return cached;
            }
            Context context = getParentActivity();
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(context, 16), dp(context, 8), dp(context, 16), dp(context, 8));
            try {
                row.setBackground(Theme.getSelectorDrawable(false));
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaNativeSettings", "pluginRow: caught Throwable", ignored);
            }
            String pack = plugin.optString("iconPack", null);
            if ("null".equals(pack)) {
                pack = null;
            }
            View iconView = pluginIconView(plugin.optString("iconPath", null), pack, plugin.optInt("iconIndex", -1), 40, 9);
            if (iconView != null) {
                LinearLayout.LayoutParams iconParams =
                    new LinearLayout.LayoutParams(dp(context, 40), dp(context, 40));
                iconParams.rightMargin = dp(context, 16);
                row.addView(iconView, iconParams);
            }
            TextView nameView = new TextView(context);
            nameView.setText(plugin.optString("name", plugin.optString("id")));
            nameView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
            nameView.setTextColor(themeColor("key_windowBackgroundWhiteBlackText"));
            row.addView(nameView, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView levelView = new TextView(context);
            levelView.setText(plugin.optString("levelName"));
            levelView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            levelView.setTextColor(themeColor("key_windowBackgroundWhiteGrayText"));
            row.addView(levelView);
            pluginRowCache.put(cacheKey, row);
            UItem item = UItem.asCustom(610 + index, row);
            item.setSearchable(this);
            return item;
        }

        @Override
        protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
            if (fillSearchIfExpanded(items)) {
                return;
            }
            JSONObject data = permPageData("nativePermissionsData", null);
            master = data.optBoolean("master", false);
            plugins = data.optJSONArray("plugins");
            if (plugins == null) {
                plugins = new org.json.JSONArray();
            }
            UItem masterItem = UItem.asRippleCheck(600,
                QuantaStrings.getString(QuantaStrings.PERM_MASTER_SWITCH, "Enable Permissions"));
            masterItem.setChecked(master);
            masterItem.setSearchable(this);
            items.add(masterItem);
            if (!master) {
                return;
            }
            UItem intro = introItem();
            if (intro != null) {
                items.add(intro);
            }
            items.add(UItem.asShadow(QuantaStrings.getString(QuantaStrings.PERM_PICKER_INFO,
                "Choose a plugin to control what it can access")));
            if (!collectingSearch) {
                for (int i = 0; i < plugins.length(); i++) {
                    JSONObject plugin = plugins.optJSONObject(i);
                    if (plugin != null) {
                        items.add(pluginRow(i, plugin));
                    }
                }
            }
        }

        @Override
        protected void onClick(UItem item, View view, int position, float x, float y) {
            if (clickSearchIfExpanded(item)) {
                return;
            }
            if (item.id == 600) {
                toggleItem(item, view, new Consumer<Boolean>() {
                    @Override
                    public void accept(Boolean value) {
                        permPageAction("nativePermMaster", value);
                        master = value;
                        syncGear(value);
                        permDataCache.remove("nativePermissionsData[]");
                        adapterUpdate();
                    }
                });
            } else if (item.id >= 610 && item.id < 610 + plugins.length()) {
                JSONObject plugin = plugins.optJSONObject(item.id - 610);
                if (plugin != null) {
                    presentFragment(new PluginPermPage(plugin.optString("id"),
                        plugin.optString("name", plugin.optString("id"))));
                }
            }
        }
    }

    public static class PluginPermPage extends QuantaNativeSettings {

        private final String pid;
        private final String pluginName;
        private boolean customizeExpanded;
        private LinearLayout headerColumn;
        private View headerIcon;
        private String headerIconKey;
        private TextView headerName;
        private TextView headerStatus;
        private TextView headerSummary;
        private JSONObject data = new JSONObject();
        private final ArrayList<String[]> switchRows = new ArrayList<String[]>();
        private boolean scanListenerRegistered;
        private boolean installSourceShownLogged;

        public PluginPermPage(String pid, String pluginName) {
            this.pid = pid;
            this.pluginName = pluginName;
        }

        @Override
        public String getTitle() {
            return pluginName;
        }

        private UItem headerItem() {
            Context context = getParentActivity();
            String pack = data.optString("iconPack", null);
            if ("null".equals(pack)) {
                pack = null;
            }
            int iconIndex = data.optInt("iconIndex", -1);
            if (headerColumn == null) {
                headerColumn = new LinearLayout(context);
                headerColumn.setOrientation(LinearLayout.VERTICAL);
                headerColumn.setGravity(Gravity.CENTER_HORIZONTAL);
                headerColumn.setPadding(0, dp(context, 24), 0, dp(context, 20));
                headerName = new TextView(context);
                headerName.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18);
                headerName.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams nameParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                nameParams.topMargin = dp(context, 12);
                headerColumn.addView(headerName, nameParams);
                headerStatus = new TextView(context);
                headerStatus.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
                headerStatus.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams statusParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                statusParams.topMargin = dp(context, 4);
                headerColumn.addView(headerStatus, statusParams);
                headerSummary = new TextView(context);
                headerSummary.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
                headerSummary.setGravity(Gravity.CENTER);
                headerSummary.setPadding(dp(context, 32), dp(context, 10), dp(context, 32), 0);
                headerColumn.addView(headerSummary);
            }
            String iconPath = data.optString("iconPath", null);
            String iconKey = iconPath + "/" + data.optLong("iconVersion", 0)
                + "/" + pack + "/" + iconIndex;
            if (!iconKey.equals(headerIconKey)) {
                headerIconKey = iconKey;
                if (headerIcon != null) {
                    headerColumn.removeView(headerIcon);
                    headerIcon = null;
                }
                headerIcon = pluginIconView(iconPath, pack, iconIndex, 72, 16);
                if (headerIcon != null) {
                    headerColumn.addView(headerIcon, 0,
                        new LinearLayout.LayoutParams(dp(context, 72), dp(context, 72)));
                }
            }
            headerName.setTextColor(themeColor("key_windowBackgroundWhiteBlackText"));
            headerStatus.setTextColor(themeColor("key_windowBackgroundWhiteGrayText"));
            headerSummary.setTextColor(themeColor("key_windowBackgroundWhiteGrayText"));
            String name = data.optString("name", pluginName);
            if (!name.equals(String.valueOf(headerName.getText()))) {
                headerName.setText(name);
            }
            String status = data.optString("status");
            if (status.isEmpty()) {
                headerStatus.setVisibility(View.GONE);
            } else {
                headerStatus.setVisibility(View.VISIBLE);
                if (!status.equals(String.valueOf(headerStatus.getText()))) {
                    headerStatus.setText(status);
                }
            }
            String summary = data.optString("summary", null);
            if (summary == null || summary.isEmpty() || "null".equals(summary)) {
                headerSummary.setVisibility(View.GONE);
            } else {
                headerSummary.setVisibility(View.VISIBLE);
                if (!summary.equals(String.valueOf(headerSummary.getText()))) {
                    headerSummary.setText(summary);
                }
            }
            UItem item = UItem.asCustom(700, headerColumn);
            item.transparent = true;
            return item;
        }

        private void invalidatePermData() {
            permDataCache.remove("nativePermissionPluginData[" + pid + "]");
        }

        private void registerScanListener() {
            if (scanListenerRegistered) {
                return;
            }
            scanListenerRegistered = true;
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[permv2] scan UI waiting callback " + pid);
            com.quanta.core.QuantaClient.registerPermScanListener(pid, new Runnable() {
                @Override
                public void run() {
                    com.quanta.core.QuantaLog.i("QuantaNative",
                        "[permv2] scan UI callback refresh " + pid);
                    invalidatePermData();
                    adapterUpdate();
                }
            });
        }

        @Override
        public void onFragmentDestroy() {
            com.quanta.core.QuantaClient.unregisterPermScanListener(pid);
            scanListenerRegistered = false;
            super.onFragmentDestroy();
        }

        private CharSequence badgeTitle(String key, String fallback, int badge) {
            CharSequence title = QuantaStrings.get(key, fallback);
            return collectingSearch ? title
                : QuantaNewBadge.withNew(getParentActivity(), badge, title);
        }

        private void clearBadge(int badge, String label) {
            if (!QuantaNewBadge.isSeen(getParentActivity(), badge)) {
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[permv2] " + label + " NEW badge cleared");
            }
            QuantaNewBadge.hideNew(getParentActivity(), badge);
        }

        private void showAuditSheet() {
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[permv2] audit tapped " + pid);
            clearBadge(QuantaNewBadge.PERM_AUDIT, "audit");
            org.json.JSONArray audit = data.optJSONArray("audit");
            int count = audit == null ? 0 : audit.length();
            String[][] rows = new String[Math.max(count, 1)][];
            if (count == 0) {
                rows[0] = new String[]{"msg_info", QuantaStrings.get(
                    "perm_audit_empty", "No recent activity"), ""};
            }
            for (int i = 0; i < count; i++) {
                JSONObject entry = audit.optJSONObject(i);
                boolean blocked = entry != null
                    && entry.optBoolean("blocked", false);
                boolean event = entry != null
                    && !entry.optString("action").isEmpty();
                rows[i] = new String[]{
                    blocked ? "outline_header_lock_24" : "msg_policy",
                    (entry == null ? "" : entry.optString("label"))
                        + (event ? "" : " \u00b7 "
                        + QuantaStrings.get(blocked ? "perm_audit_blocked"
                            : "perm_audit_allowed",
                            blocked ? "Blocked" : "Allowed")
                        + " \u00d7" + (entry == null ? 0
                            : entry.optInt("count", 0))),
                    java.text.DateFormat.getDateTimeInstance(
                        java.text.DateFormat.SHORT, java.text.DateFormat.SHORT)
                        .format(new java.util.Date(
                            (entry == null ? 0 : entry.optLong("at", 0))
                                * 1000L))};
            }
            String pack = data.optString("iconPack", null);
            showPermSheet(QuantaStrings.get("perm_audit_title",
                    "Recent activity"),
                data.optString("name", pluginName),
                data.optString("iconPath", null),
                "null".equals(pack) ? null : pack,
                data.optInt("iconIndex", -1), rows, -1,
                QuantaStrings.getString(QuantaStrings.PERM_EXPLAINER_GOT_IT,
                    "Got it"),
                null, new Runnable() {
                    @Override
                    public void run() {
                        com.quanta.core.QuantaLog.i("QuantaNative",
                            "[permv2] audit sheet cancelled " + pid);
                    }
                });
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[permv2] audit sheet ok " + pid + " entries=" + count);
        }

        private void showRecoverySheet() {
            String names = data.optString("storedNames");
            if (names.isEmpty()) {
                names = QuantaStrings.getString(
                    QuantaStrings.PERM_NONE_NEEDED, "No permissions needed");
            }
            final String stored = names;
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[permv2] recovery sheet tapped " + pid + " stored=" + stored);
            clearBadge(QuantaNewBadge.PERM_RECOVERY, "recovery");
            String pack = data.optString("iconPack", null);
            showPermSheet(QuantaStrings.get("perm_recovery_title",
                    "Confirm stored access"),
                QuantaStrings.get("perm_recovery_sub",
                    "Access couldn't be verified and stays isolated until"
                        + " you confirm: {perms}")
                    .replace("{perms}", stored),
                data.optString("iconPath", null),
                "null".equals(pack) ? null : pack,
                data.optInt("iconIndex", -1),
                new String[][]{
                    {"msg_policy", QuantaStrings.get(
                        "perm_recovery_confirm", "Confirm access"),
                        QuantaStrings.get("perm_recovery_confirm_sub",
                            "Restore {perms}").replace("{perms}", stored)},
                    {"outline_header_lock_24", QuantaStrings.get(
                        "perm_recovery_keep", "Keep isolated"),
                        QuantaStrings.get("perm_recovery_keep_sub",
                            "Leave access off, stored record kept")}},
                -1, null, new java.util.function.IntConsumer() {
                    @Override
                    public void accept(int index) {
                        if (index == 0) {
                            permPageAction("nativePermRecover", pid);
                        } else {
                            com.quanta.core.QuantaLog.i("QuantaNative",
                                "[permv2] recovery keep isolated ok " + pid
                                    + " stored record kept");
                        }
                        invalidatePermData();
                        adapterUpdate();
                    }
                }, new Runnable() {
                    @Override
                    public void run() {
                        com.quanta.core.QuantaLog.i("QuantaNative",
                            "[permv2] recovery cancelled " + pid
                                + " stays isolated, stored record kept");
                    }
                });
        }

        @Override
        protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
            if (fillSearchIfExpanded(items)) {
                return;
            }
            data = permPageData("nativePermissionPluginData", pid);
            switchRows.clear();
            items.add(headerItem());
            if (data.optBoolean("unverifiable", false)) {
                UItem recovery = UItem.asButton(706, badgeTitle(
                    "perm_recovery_title", "Confirm stored access",
                    QuantaNewBadge.PERM_RECOVERY), "");
                recovery.subtext = data.optString("storedNames");
                recovery.red = true;
                recovery.setSearchable(this);
                items.add(recovery);
            }
            UItem grant = UItem.asButton(701,
                QuantaStrings.getString(QuantaStrings.PERM_GRANT_ACCESS, "Grant access"),
                data.optString("levelName"));
            grant.setSearchable(this);
            items.add(grant);
            final int granted = data.optInt("granted", 0);
            final int total = data.optInt("total", 0);
            registerScanListener();
            if (data.optBoolean("scanPending", false)) {
                items.add(UItem.asShadow(QuantaStrings.getString(
                    QuantaStrings.LOADING, "Loading...")));
            } else if (data.optBoolean("scanFailed", false)) {
                items.add(UItem.asShadow(QuantaStrings.getString(
                    QuantaStrings.PERM_SCAN_FAILED, "Couldn't analyse this plugin's permissions")));
            } else if (total == 0) {
                items.add(UItem.asShadow(QuantaStrings.getString(
                    QuantaStrings.PERM_NONE_NEEDED, "No permissions needed")));
            } else {
            final UItem[] holder = new UItem[1];
            UItem customize = UItem.asExteraExpandableSwitch(702,
                QuantaStrings.getString(QuantaStrings.PERM_CUSTOMIZE, "Customize permissions"),
                granted + "/" + total,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
                        boolean value = !holder[0].checked;
                        StringBuilder perms = new StringBuilder();
                        org.json.JSONArray groups = data.optJSONArray("groups");
                        if (groups != null) {
                            for (int i = 0; i < groups.length(); i++) {
                                org.json.JSONArray rows = groups.optJSONObject(i) == null
                                    ? null : groups.optJSONObject(i).optJSONArray("rows");
                                if (rows == null) {
                                    continue;
                                }
                                for (int j = 0; j < rows.length(); j++) {
                                    JSONObject row = rows.optJSONObject(j);
                                    if (row != null) {
                                        if (perms.length() > 0) {
                                            perms.append(",");
                                        }
                                        perms.append(row.optString("perm"));
                                    }
                                }
                            }
                        }
                        if (perms.length() > 0) {
                            permPageAction("nativePermCustomizeAll", pid, perms.toString(), value);
                        }
                        invalidatePermData();
                        holder[0].setChecked(value);
                        adapterUpdate();
                    }
                });
            holder[0] = customize;
            customize.setChecked(granted > 0);
            customize.setCollapsed(!customizeExpanded);
            customize.setSearchable(this);
            items.add(customize);
            if (customizeExpanded) {
                org.json.JSONArray groups = data.optJSONArray("groups");
                boolean any = false;
                if (groups != null) {
                    for (int i = 0; i < groups.length(); i++) {
                        JSONObject group = groups.optJSONObject(i);
                        if (group == null) {
                            continue;
                        }
                        org.json.JSONArray rows = group.optJSONArray("rows");
                        if (rows == null || rows.length() == 0) {
                            continue;
                        }
                        any = true;
                        for (int j = 0; j < rows.length(); j++) {
                            JSONObject row = rows.optJSONObject(j);
                            if (row == null) {
                                continue;
                            }
                            int id = 740 + switchRows.size();
                            switchRows.add(new String[]{row.optString("perm")});
                            UItem item = UItem.asCheck(id, row.optString("title"));
                            String info = row.optString("info", "");
                            if (!info.isEmpty()) {
                                item.subtext = info;
                            }
                            item.setChecked(row.optBoolean("granted", false));
                            item.setSearchable(this);
                            items.add(item);
                        }
                    }
                }
                if (!any) {
                    items.add(UItem.asShadow(QuantaStrings.getString(QuantaStrings.PERM_NONE_NEEDED,
                        "This plugin doesn't need any permissions")));
                }
            }
            }
            items.add(UItem.asShadow(data.optString("limitations")));
            org.json.JSONArray audit = data.optJSONArray("audit");
            UItem auditItem = UItem.asButton(704, badgeTitle(
                "perm_audit_title", "Recent activity",
                QuantaNewBadge.PERM_AUDIT),
                audit == null || audit.length() == 0 ? ""
                    : String.valueOf(audit.length()));
            if (audit == null || audit.length() == 0) {
                auditItem.subtext = QuantaStrings.get(
                    "perm_audit_empty", "No recent activity");
            }
            auditItem.setSearchable(this);
            items.add(auditItem);
            String installSource = data.optString("installSource", "");
            UItem sourceItem = UItem.asButton(705, badgeTitle(
                "perm_installed_from", "Installed from",
                QuantaNewBadge.PERM_INSTALL_SOURCE),
                installSource.isEmpty() ? QuantaStrings.get(
                    "perm_installed_unknown", "Unknown") : installSource);
            sourceItem.setSearchable(this);
            items.add(sourceItem);
            if (!installSourceShownLogged) {
                installSourceShownLogged = true;
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[install] source shown " + pid + " from "
                    + (installSource.isEmpty() ? "unknown" : installSource));
            }
            boolean enabled = data.optBoolean("enabled", false);
            UItem block = UItem.asButton(703, QuantaStrings.get(
                enabled ? "perm_block_plugin" : "perm_unblock_plugin",
                enabled ? "Block plugin" : "Unblock plugin"), "");
            block.red = true;
            block.setSearchable(this);
            items.add(block);
        }

        @Override
        protected void onClick(final UItem item, View view, int position, float x, float y) {
            if (clickSearchIfExpanded(item)) {
                return;
            }
            if (item.id == 701) {
                int level = data.optInt("level", 1);
                int checked = Math.max(0, Math.min(2, level));
                showSelectorDialog(view,
                    QuantaStrings.getString(QuantaStrings.PERM_GRANT_ACCESS, "Grant access"),
                    new String[][]{
                        {QuantaStrings.get("perm_level_isolated", "Isolated"),
                            QuantaStrings.getString(QuantaStrings.PERM_ISOLATE_SUB,
                                "No access, runs with nothing")},
                        {QuantaStrings.get("perm_level_limited", "Limited"),
                            QuantaStrings.get("perm_level_limited_sub",
                                "Files, messages and network, no hooks or native code")},
                        {QuantaStrings.get("perm_level_special", "Special access"),
                            QuantaStrings.get("perm_level_special_sub",
                                "Includes hooks and native code. Only for plugins you fully trust")}
                    },
                    checked, "grant",
                    new java.util.function.IntConsumer() {
                        @Override
                        public void accept(int index) {
                            permPageAction("nativePermLevel", pid, index);
                            invalidatePermData();
                            adapterUpdate();
                        }
                    });
            } else if (item.id == 702) {
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[permv2] customize tapped " + pid
                    + " total=" + data.optInt("total", 0));
                if (data.optInt("total", 0) == 0) {
                    com.quanta.core.QuantaLog.e("QuantaNative",
                        "[permv2] customize expand guarded no children " + pid);
                    return;
                }
                long expandStart = System.currentTimeMillis();
                customizeExpanded = !customizeExpanded;
                item.setCollapsed(!customizeExpanded);
                int childCount = 0;
                org.json.JSONArray groups = data.optJSONArray("groups");
                for (int i = 0; groups != null && i < groups.length(); i++) {
                    JSONObject group = groups.optJSONObject(i);
                    org.json.JSONArray rows = group == null ? null
                        : group.optJSONArray("rows");
                    for (int j = 0; rows != null && j < rows.length(); j++) {
                        if (rows.optJSONObject(j) != null) {
                            childCount++;
                        }
                    }
                }
                if (!expandGroupRange(item.id, Math.max(childCount, 1),
                        customizeExpanded)) {
                    adapterUpdate();
                }
                com.quanta.core.QuantaLog.d("QuantaNative",
                    "[permv2] customize expand " + pid
                    + " expanded=" + customizeExpanded
                    + " children=" + Math.max(childCount, 1)
                    + " ms=" + (System.currentTimeMillis() - expandStart));
            } else if (item.id == 705) {
                String source = data.optString("installSource", "");
                String target = data.optString("installSourceTarget", "");
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[install] source tapped " + pid + " from "
                    + (source.isEmpty() ? "unknown" : source)
                    + " target=" + (target.isEmpty() ? "none" : target));
                clearBadge(QuantaNewBadge.PERM_INSTALL_SOURCE,
                    "install-source");
                try {
                    String[] parts = target.split("\\|", -1);
                    if (parts.length != 4) {
                        com.quanta.core.QuantaLog.w("QuantaNative",
                            "[install] source open unavailable " + pid
                            + " from " + (source.isEmpty()
                            ? "unknown" : source)
                            + ": no stored peer/topic");
                        adapterUpdate();
                        return;
                    }
                    int account = Integer.parseInt(parts[0]);
                    long dialogId = Long.parseLong(parts[1]);
                    long topicId = Long.parseLong(parts[2]);
                    int messageId = Integer.parseInt(parts[3]);
                    if (dialogId == 0) {
                        throw new IllegalArgumentException("dialog id 0");
                    }
                    Bundle args = new Bundle();
                    if (dialogId < 0) {
                        args.putLong("chat_id", -dialogId);
                    } else {
                        args.putLong("user_id", dialogId);
                    }
                    if (topicId > 0) {
                        args.putLong("topic_id", topicId);
                    }
                    if (messageId > 0) {
                        args.putInt("message_id", messageId);
                    }
                    ChatActivity chat = new ChatActivity(args);
                    chat.setCurrentAccount(account);
                    boolean opened = presentFragment(chat);
                    com.quanta.core.QuantaLog.i("QuantaNative",
                        "[install] source open " + (opened ? "ok" : "failed")
                        + " " + pid + " dialog=" + dialogId
                        + " topic=" + topicId + " message=" + messageId);
                    if (!opened) {
                        adapterUpdate();
                    }
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.e("QuantaNative",
                        "[install] source open failed " + pid + " from "
                        + source + ": " + t);
                    adapterUpdate();
                }
            } else if (item.id == 704) {
                showAuditSheet();
            } else if (item.id == 706) {
                showRecoverySheet();
            } else if (item.id == 703) {
                permPageAction("nativePermBlock", pid, data.optBoolean("enabled", false));
                invalidatePermData();
                adapterUpdate();
            } else if (item.id >= 740 && item.id < 740 + switchRows.size()) {
                final String perm = switchRows.get(item.id - 740)[0];
                toggleItem(item, view, new Consumer<Boolean>() {
                    @Override
                    public void accept(Boolean value) {
                        permPageAction("nativePermToggle", pid, perm, value);
                        invalidatePermData();
                    }
                });
            }
        }
    }

    public static class PermSettingsPage extends QuantaNativeSettings {

        private static final String[][] rows = {
            {"perm_disable_access_by_default", "perm_disable_by_default",
                "Disable access by default", "perm_new_plugins_only",
                "Only applies to plugins you install from now on", "false"}
        };

        @Override
        public String getTitle() {
            return QuantaStrings.getString(QuantaStrings.PERM_SETTINGS_TITLE, "Permissions");
        }

        @Override
        protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
            if (fillSearchIfExpanded(items)) {
                return;
            }
            JSONObject store = readStore();
            for (int i = 0; i < rows.length; i++) {
                UItem item = UItem.asButtonCheck(800 + i,
                    QuantaStrings.get(rows[i][1], rows[i][2]),
                    QuantaStrings.get(rows[i][3], rows[i][4]));
                item.setChecked(store.optBoolean(rows[i][0],
                    Boolean.parseBoolean(rows[i][5])));
                item.setSearchable(this);
                item.setLinkAlias(toCamelAlias(rows[i][0]), this);
                items.add(item);
            }
        }

        @Override
        protected void onClick(UItem item, View view, int position, float x, float y) {
            if (clickSearchIfExpanded(item)) {
                return;
            }
            if (item.id < 800 || item.id >= 800 + rows.length) {
                return;
            }
            final String key = rows[item.id - 800][0];
            toggleItem(item, view, new Consumer<Boolean>() {
                @Override
                public void accept(Boolean value) {
                    applyToggle(key, value);
                }
            });
        }
    }

    public static class DebugPage extends QuantaNativeSettings {

        protected static JSONObject debugData;
        private static boolean debugLoading;
        private static long debugLoadedAt;

        private static final String[][] toggles = {
            {"show_logs", "enable_debug_logging_quanta", "Enable Debug Logging", "false"},
            {"marquee_rows", "marquee_rows", "Scroll Long Row Text", "true"},
            {"disable_crash_report_sheet", "disable_crash_report_sheet", "Disable crash report sheet", "false"},
            {"perf_log", "perf_log", "Performance log", "false"}
        };

        @Override
        public String getTitle() {
            return QuantaStrings.getString(QuantaStrings.DEBUG, "Debug");
        }

        protected UItem actionRow(int id, CharSequence title, String alias, boolean accent,
                boolean red) {
            UItem item = UItem.asButton(id, title, "");
            if (accent) {
                item.accent();
            }
            item.red = red;
            item.setSearchable(this);
            item.setLinkAlias(toCamelAlias(alias), this);
            return item;
        }

        protected void loadDebugData() {
            if (collectingSearch) {
                return;
            }
            if (debugLoading
                    || System.currentTimeMillis() - debugLoadedAt < 30000) {
                return;
            }
            debugLoading = true;
            final Context context = appContext();
            QuantaClient.newThread(new Runnable() {
                @Override
                public void run() {
                    com.quanta.core.QuantaConfig.load(context);
                    JSONObject data = computeDebugData(context);
                    debugData = data;
                    debugLoadedAt = System.currentTimeMillis();
                    debugLoading = false;
                    QuantaClient.post(new Runnable() {
                            @Override
                            public void run() {
                                if (getParentActivity() != null) {
                                    adapterUpdate();
                                }
                            }
                        });
                }
            }).start();
        }



        protected UItem debugSkeletonRow(int id) {
            android.widget.LinearLayout row = new android.widget.LinearLayout(getParentActivity());
            row.setOrientation(android.widget.LinearLayout.HORIZONTAL);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            row.setLayoutParams(new android.view.ViewGroup.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT, dp(getParentActivity(), 50)));
            org.telegram.ui.Components.FlickerLoadingView title =
                new org.telegram.ui.Components.FlickerLoadingView(getParentActivity());
            title.setItemsCount(1);
            title.setViewType(org.telegram.ui.Components.FlickerLoadingView.STAR_GIFT);
            android.widget.LinearLayout.LayoutParams titleParams =
                new android.widget.LinearLayout.LayoutParams(dp(getParentActivity(), 140), dp(getParentActivity(), 16));
            titleParams.leftMargin = dp(getParentActivity(), 21);
            row.addView(title, titleParams);
            android.widget.LinearLayout.LayoutParams spacerParams =
                new android.widget.LinearLayout.LayoutParams(0, 0, 1);
            row.addView(new android.view.View(getParentActivity()), spacerParams);
            org.telegram.ui.Components.FlickerLoadingView value =
                new org.telegram.ui.Components.FlickerLoadingView(getParentActivity());
            value.setItemsCount(1);
            value.setViewType(org.telegram.ui.Components.FlickerLoadingView.STAR_GIFT);
            android.widget.LinearLayout.LayoutParams valueParams =
                new android.widget.LinearLayout.LayoutParams(dp(getParentActivity(), 80), dp(getParentActivity(), 16));
            valueParams.rightMargin = dp(getParentActivity(), 22);
            row.addView(value, valueParams);
            UItem item = UItem.asCustom(id, row);
            item.intValue = 50;
            item.transparent = true;
            return item;
        }

        private void addExtras(org.json.JSONArray pairs, JSONObject extras,
                String group) {
            org.json.JSONArray rows = extras.optJSONArray(group);
            if (rows == null) {
                return;
            }
            for (int i = 0; i < rows.length(); i++) {
                org.json.JSONArray pair = rows.optJSONArray(i);
                if (pair != null) {
                    addPair(pairs, pair.optString(0), pair.optString(1));
                }
            }
        }

        private Context appContext() {
            try {
                Class<?> loader = Class.forName(
                    "org.telegram.messenger.ApplicationLoader");
                Object ctx = loader.getField("applicationContext").get(null);
                if (ctx instanceof Context) {
                    return (Context) ctx;
                }
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaNativeSettings", "appContext: caught Throwable", ignored);
            }
            return getParentActivity();
        }

        private JSONObject computeDebugData(Context context) {
            if (context == null) {
                context = appContext();
            }
            JSONObject data = new JSONObject();
            org.json.JSONArray pairs = new org.json.JSONArray();
            JSONObject extras = new JSONObject();
            try {
                Object raw = com.quanta.core.QuantaDexLoader.extrasCall("com.quanta.others.QuantaDebug", "nativeDebugExtras", new Class<?>[0]);
                if (raw != null) {
                    extras = new JSONObject(String.valueOf(raw));
                }
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaNativeSettings", "computeDebugData: caught Throwable", ignored);
            }
            try {
                String pkg = context.getPackageName();
                android.content.pm.PackageInfo info =
                    context.getPackageManager().getPackageInfo(pkg, 0);
                String appName = pkg;
                try {
                    CharSequence label =
                        info.applicationInfo.loadLabel(context.getPackageManager());
                    if (label != null) {
                        appName = label.toString();
                    }
                } catch (Throwable ignored) {
                }
                addPair(pairs, QuantaStrings.getString(QuantaStrings.DEBUG_APP, "App"), appName + " " + info.versionName);
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaNativeSettings", "computeDebugData: caught Throwable", ignored);
            }
            addPair(pairs, QuantaStrings.getString(QuantaStrings.DEBUG_ANDROID, "Android"), android.os.Build.VERSION.RELEASE
                + " (SDK " + android.os.Build.VERSION.SDK_INT + ")");
            addPair(pairs, QuantaStrings.getString(QuantaStrings.DEBUG_DEVICE, "Device"), android.os.Build.MANUFACTURER
                + " " + android.os.Build.MODEL);
            try {
                android.util.DisplayMetrics metrics =
                    context.getResources().getDisplayMetrics();
                addPair(pairs, QuantaStrings.getString(QuantaStrings.DEBUG_SCREEN, "Screen"), metrics.widthPixels + "x"
                    + metrics.heightPixels + " @ " + metrics.densityDpi + "dpi");
                addPair(pairs, QuantaStrings.getString(QuantaStrings.DEBUG_FONT_SCALE, "Font scale"), String.format(Locale.US, "%.2fx",
                    context.getResources().getConfiguration().fontScale));
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaNativeSettings", "computeDebugData: caught Throwable", ignored);
            }
            try {
                boolean dark = (Boolean) Theme.class
                    .getMethod("isCurrentThemeDark").invoke(null);
                boolean monet = (Boolean) Theme.class
                    .getMethod("isCurrentThemeMonet").invoke(null);
                addPair(pairs, QuantaStrings.getString(QuantaStrings.DEBUG_THEME, "Theme"),
                    (dark ? QuantaStrings.getString(QuantaStrings.THEME_DARK, "Dark")
                        : QuantaStrings.getString(QuantaStrings.THEME_LIGHT, "Light"))
                    + (monet ? " + Monet" : ""));
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaNativeSettings", "computeDebugData: caught Throwable", ignored);
            }
            addPair(pairs, QuantaStrings.getString(QuantaStrings.LANGUAGE, "Language"), Locale.getDefault().toString());
            try {
                android.app.ActivityManager manager =
                    (android.app.ActivityManager) context.getSystemService(
                        Context.ACTIVITY_SERVICE);
                android.app.ActivityManager.MemoryInfo memoryInfo =
                    new android.app.ActivityManager.MemoryInfo();
                manager.getMemoryInfo(memoryInfo);
                addPair(pairs, QuantaStrings.getString(QuantaStrings.DEBUG_RAM, "RAM"), String.format(Locale.US, "%.1f GB",
                    memoryInfo.totalMem / (1024.0 * 1024 * 1024)));
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaNativeSettings", "computeDebugData: caught Throwable", ignored);
            }
            String[] branches = {
                    QuantaStrings.getString(QuantaStrings.BRANCH_STABLE, "Stable"),
                    QuantaStrings.getString(QuantaStrings.BRANCH_BETA, "Beta"),
                    QuantaStrings.getString(QuantaStrings.BRANCH_CANARY, "Canary"),
                    QuantaStrings.getString(QuantaStrings.BRANCH_STABLE, "Stable")};
            int branch = com.quanta.core.QuantaServerConfig.updateBranch();
            addPair(pairs, QuantaStrings.getString(QuantaStrings.DEBUG_BRANCH, "Branch"),
                branch >= 0 && branch < branches.length
                    ? branches[branch] : String.valueOf(branch));
            String quantaId = com.quanta.core.QuantaServerConfig.quantaId();
            addPair(pairs, QuantaStrings.get("quanta_id", "Quanta ID"),
                quantaId == null ? QuantaStrings.get(
                    "quanta_id_not_set", "Not set yet") : quantaId);
            addExtras(pairs, extras, "quanta");
            Runtime runtime = Runtime.getRuntime();
            addPair(pairs, QuantaStrings.getString(QuantaStrings.DEBUG_MEMORY, "Memory"),
                QuantaStrings.getString(QuantaStrings.DEBUG_MEMORY_VALUE,
                    "{used}/{total} MB heap")
                    .replace("{used}", String.valueOf(
                        (runtime.totalMemory() - runtime.freeMemory()) / 1048576))
                    .replace("{total}", String.valueOf(
                        runtime.totalMemory() / 1048576)));
            addExtras(pairs, extras, "cloud");
            File base = com.quanta.core.QuantaClient.filesDir == null
                    || com.quanta.core.QuantaClient.filesDir.length() == 0
                ? null : new File(com.quanta.core.QuantaClient.filesDir);
            if (base == null && context != null) {
                base = context.getFilesDir();
            }
            File quantaDir = base != null
                ? new File(base, "quanta") : new File("quanta");
            try {
                File dexDir = new File(quantaDir, "dex");
                FileInputStream manifestInput = new FileInputStream(
                    new File(dexDir, "manifest.json"));
                byte[] manifestBytes = new byte[(int) new File(
                    dexDir, "manifest.json").length()];
                int manifestRead = manifestInput.read(manifestBytes);
                manifestInput.close();
                JSONObject manifestJson = new JSONObject(new String(
                    manifestBytes, 0, manifestRead, "UTF-8"));
                String runningBuild = manifestJson.optString("build", "");
                String dexValue = runningBuild.isEmpty()
                    ? QuantaStrings.getString(QuantaStrings.UNKNOWN, "Unknown")
                    : runningBuild;
                String expectedBuild = com.quanta.core.QuantaDexLoader.dexBuild();
                if (expectedBuild != null && !expectedBuild.isEmpty()
                        && !expectedBuild.equals(runningBuild)) {
                    dexValue += " (expected " + expectedBuild + ")";
                }
                addPair(pairs, "Dex", dexValue);
                JSONObject dexes = manifestJson.optJSONObject("dexes");
                if (dexes != null) {
                    java.util.ArrayList<String> names =
                        new java.util.ArrayList<String>();
                    java.util.Iterator<String> keys = dexes.keys();
                    while (keys.hasNext()) {
                        names.add(keys.next());
                    }
                    java.util.Collections.sort(names);
                    for (String name : names) {
                        Integer count = dexClassCount(new File(dexDir, name));
                        addPair(pairs, name, count == null
                            ? QuantaStrings.getString(QuantaStrings.UNKNOWN, "Unknown")
                            : String.valueOf(count));
                    }
                }
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaNativeSettings", "computeDebugData: caught Throwable", ignored);
            }
            addExtras(pairs, extras, "hooks");
            addPair(pairs, QuantaStrings.getString(QuantaStrings.DEBUG_RECENT_ERRORS, "Recent errors"),
                String.valueOf(countLogErrors(new File(quantaDir, "logs.txt"))));
            try {
                File configCache = new File(quantaDir, "config/config.json");
                if (!configCache.exists()) {
                    configCache = new File(quantaDir, "flags/flags.json");
                }
                String synced = configCache.exists()
                    ? new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm",
                        Locale.US).format(new java.util.Date(configCache.lastModified()))
                    : QuantaStrings.getString(QuantaStrings.CLOUD_NEVER, "Never");
                addPair(pairs, QuantaStrings.getString(QuantaStrings.DEBUG_LAST_SYNC, "Last sync"), synced);
                data.put("diagnostics", pairs);
                data.put("configSynced", synced);
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaNativeSettings", "computeDebugData: caught Throwable", ignored);
            }
            return data;
        }

        private void addPair(org.json.JSONArray pairs, String label, String value) {
            org.json.JSONArray pair = new org.json.JSONArray();
            pair.put(label);
            pair.put(value);
            pairs.put(pair);
        }

        private Integer dexClassCount(File file) {
            try {
                byte[] header;
                if (file != null && !"core.dex".equals(file.getName())) {
                    byte[] plain = com.quanta.core.QuantaDexLoader.dexBytes(file.getName());
                    if (plain == null || plain.length < 100
                        || plain[0] != 'd' || plain[1] != 'e'
                        || plain[2] != 'x' || plain[3] != '\n') {
                        return null;
                    }
                    header = plain;
                } else {
                    FileInputStream input = new FileInputStream(file);
                    header = new byte[100];
                    int read = input.read(header);
                    input.close();
                    if (read < 100) {
                        return null;
                    }
                }
                int count = (header[96] & 0xFF) | ((header[97] & 0xFF) << 8)
                    | ((header[98] & 0xFF) << 16) | ((header[99] & 0xFF) << 24);
                if (count < 0 || count > 10000) {
                    return null;
                }
                return count;
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaNativeSettings", "dexClassCount: caught Throwable", t);
                return null;
            }
        }

        private int countLogErrors(File file) {
            int count = 0;
            try {
                java.io.BufferedReader reader = new java.io.BufferedReader(
                    new java.io.FileReader(file));
                String line;
                while ((line = reader.readLine()) != null) {
                    if (line.contains("[ERROR]")) {
                        count++;
                    }
                }
                reader.close();
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaNativeSettings", "countLogErrors: caught Throwable", ignored);
            }
            return count;
        }

        @Override
        protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
            if (fillSearchIfExpanded(items)) {
                return;
            }
            loadDebugData();
            JSONObject store = readStore();
            items.add(UItem.asHeader(QuantaStrings.getString(QuantaStrings.GENERAL, "General")));
            for (int i = 0; i < toggles.length; i++) {
                CharSequence title = QuantaStrings.get(toggles[i][1], toggles[i][2]);
                UItem item = UItem.asCheck(910 + i, title);
                item.setChecked(store.optBoolean(toggles[i][0],
                    Boolean.parseBoolean(toggles[i][3])));
                item.setSearchable(this);
                item.setLinkAlias(toCamelAlias(toggles[i][0]), this);
                items.add(item);
            }
            CharSequence designTitle =
                QuantaStrings.get("settings_design", "Settings design");
            if (!collectingSearch) {
                designTitle = QuantaNewBadge.withNew(getParentActivity(),
                    QuantaNewBadge.SETTINGS_DESIGN, designTitle);
            }
            UItem design = UItem.asButton(990, designTitle,
                legacyDesign() ? QuantaStrings.get("design_legacy", "Legacy")
                    : QuantaStrings.get("design_new", "New"));
            design.setSearchable(this);
            design.setLinkAlias("settingsDesign", this);
            items.add(design);
            items.add(UItem.asHeader(QuantaStrings.get("tools", "Tools")));
            items.add(actionRow(987, QuantaStrings.get("diagnostic", "Diagnostic"), "diagnostic", false, false));
            items.add(actionRow(988, QuantaStrings.get("previews", "Previews"), "previews", false, false));
            if (com.quanta.core.QuantaServerConfig.isDev()) {
                items.add(actionRow(989, QuantaStrings.get("server", "Server"), "server", false, false));
            }
            items.add(actionRow(983, QuantaStrings.getString(QuantaStrings.DEBUG_HOOKS, "Hooks"), "hooks", false, false));
            CharSequence recentTitle =
                QuantaStrings.get("recent_changes", "Recent changes");
            if (!collectingSearch) {
                recentTitle = QuantaNewBadge.withNew(getParentActivity(),
                    QuantaNewBadge.RECENT_CHANGES, recentTitle);
            }
            items.add(actionRow(993, recentTitle, "recent_changes",
                false, false));
            CharSequence experimentalTitle =
                QuantaStrings.get("experimental", "Experimental");
            if (!collectingSearch) {
                experimentalTitle = QuantaNewBadge.withNew(
                    getParentActivity(), QuantaNewBadge.EXPERIMENTAL,
                    experimentalTitle);
            }
            items.add(actionRow(992, experimentalTitle, "experimental",
                false, false));
            CharSequence quantaIdTitle =
                QuantaStrings.get("quanta_id", "Quanta ID");
            if (!collectingSearch) {
                quantaIdTitle = QuantaNewBadge.withNew(
                    getParentActivity(), QuantaNewBadge.QUANTA_ID,
                    quantaIdTitle);
            }
            String quantaIdValue =
                com.quanta.core.QuantaServerConfig.quantaId();
            UItem quantaIdItem = UItem.asButton(994, quantaIdTitle,
                quantaIdValue == null ? QuantaStrings.get(
                    "quanta_id_not_set", "Not set yet") : quantaIdValue);
            quantaIdItem.setSearchable(this);
            quantaIdItem.setLinkAlias("quantaId", this);
            items.add(quantaIdItem);
            items.add(UItem.asHeader(QuantaStrings.get("more", "More")));
            items.add(actionRow(980, QuantaStrings.getString(QuantaStrings.VIEW_LOGS, "View logs"), "view_logs", true, false));
            items.add(actionRow(981, QuantaStrings.getString(QuantaStrings.BROWSE_QUANTA_FILES, "Browse Quanta files"), "browse_files", true, false));
            UItem delete = actionRow(982,
                QuantaStrings.getString(QuantaStrings.DELETE, "Delete"), "delete", false, true);
            items.add(delete);
        }

        @Override
        protected boolean onLongClick(UItem item, View view, int position,
                float x, float y) {
            if (item != null && item.id == 994
                    && getClass() == DebugPage.class) {
                return showQuantaIdMenu(view);
            }
            return super.onLongClick(item, view, position, x, y);
        }

        @Override
        protected void onClick(UItem item, View view, int position, float x, float y) {
            if (clickSearchIfExpanded(item)) {
                return;
            }
            if (item.id == 900) {
                QuantaNewBadge.hideNew(getParentActivity(), QuantaNewBadge.UPDATE);
                debugAction("checkUpdates");
            } else if (item.id == 901) {
                debugAction("previewUpdateSheet");
            } else if (item.id >= 910 && item.id < 910 + toggles.length) {
                final String key = toggles[item.id - 910][0];
                toggleItem(item, view, new Consumer<Boolean>() {
                    @Override
                    public void accept(Boolean value) {
                        try {
                            applyToggle(key, value);
                            if ("perf_log".equals(key)) {
                                com.quanta.core.QuantaPerf.setEnabled(
                                    value.booleanValue());
                            }
                        } catch (Throwable t) {
                            com.quanta.core.QuantaLog.e("QuantaNative",
                                "debug toggle failed " + key, t);
                        }
                    }
                });
            } else if (item.id == 990) {
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "settings design selector tapped current="
                        + (legacyDesign() ? "legacy" : "new"));
                if (!QuantaNewBadge.isSeen(getParentActivity(),
                        QuantaNewBadge.SETTINGS_DESIGN)) {
                    com.quanta.core.QuantaLog.i("QuantaNative",
                        "settings design NEW badge cleared");
                }
                QuantaNewBadge.hideNew(getParentActivity(),
                    QuantaNewBadge.SETTINGS_DESIGN);
                CharSequence[] options = {
                    QuantaStrings.get("design_new", "New"),
                    QuantaStrings.get("design_legacy", "Legacy")};
                java.util.function.IntConsumer listener =
                    new java.util.function.IntConsumer() {
                        @Override
                        public void accept(int value) {
                            try {
                                JSONObject store = readStore();
                                store.put("settings_design", value);
                                writeStore(store);
                                mainCacheKey = null;
                                adapterUpdate();
                                com.quanta.core.QuantaLog.i("QuantaNative",
                                    "settings design changed to "
                                        + (value == 1 ? "legacy" : "new"));
                                com.quanta.core.QuantaClient.applySelector(
                                    "settings_design", value);
                            } catch (Throwable t) {
                                com.quanta.core.QuantaLog.e("QuantaNative",
                                    "settings design change failed", t);
                            }
                        }
                    };
                showGlassSelector(view,
                    QuantaStrings.get("settings_design", "Settings design"),
                    options, legacyDesign() ? 1 : 0,
                    "settings-design", listener);
            } else if (item.id == 987) {
                presentFragment(new DiagnosticPage());
            } else if (item.id == 988) {
                presentFragment(new PreviewsPage());
            } else if (item.id == 989 && com.quanta.core.QuantaServerConfig.isDev()) {
                presentFragment(new ServerPage());
            } else if (item.id == 983) {
                presentFragment(new HooksPage());
            } else if (item.id == 993) {
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[changelog] Recent changes row tapped");
                if (!QuantaNewBadge.isSeen(getParentActivity(),
                        QuantaNewBadge.RECENT_CHANGES)) {
                    com.quanta.core.QuantaLog.i("QuantaNative",
                        "[changelog] NEW badge cleared");
                }
                QuantaNewBadge.hideNew(getParentActivity(),
                    QuantaNewBadge.RECENT_CHANGES);
                presentFragment(new RecentChangesPage());
            } else if (item.id == 992) {
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[experimental] Experimental row tapped");
                if (!QuantaNewBadge.isSeen(getParentActivity(),
                        QuantaNewBadge.EXPERIMENTAL)) {
                    com.quanta.core.QuantaLog.i("QuantaNative",
                        "[experimental] NEW badge cleared");
                }
                QuantaNewBadge.hideNew(getParentActivity(),
                    QuantaNewBadge.EXPERIMENTAL);
                presentFragment(new ExperimentalPage());
            } else if (item.id == 994) {
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[identity] Quanta ID row tapped");
                if (!QuantaNewBadge.isSeen(getParentActivity(),
                        QuantaNewBadge.QUANTA_ID)) {
                    com.quanta.core.QuantaLog.i("QuantaNative",
                        "[identity] NEW badge cleared");
                }
                QuantaNewBadge.hideNew(getParentActivity(),
                    QuantaNewBadge.QUANTA_ID);
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[identity] Quanta ID row tap ignored, "
                        + "long press for Copy ID / Share ID");
            } else if (item.id == 991) {
                com.quanta.core.QuantaLog.i("QuantaNativeSettings", "batch permission sheet preview tapped");
                if (!QuantaNewBadge.isSeen(getParentActivity(),
                        QuantaNewBadge.BATCH_PERMISSION_PREVIEW)) {
                    com.quanta.core.QuantaLog.i("QuantaNativeSettings",
                        "batch permission sheet NEW badge cleared");
                }
                QuantaNewBadge.hideNew(getParentActivity(),
                    QuantaNewBadge.BATCH_PERMISSION_PREVIEW);
                try {
                    permPageClass().getMethod("showBatchConsentPreview", BaseFragment.class)
                        .invoke(null, this);
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.e("QuantaNativeSettings",
                        "batch permission sheet preview failed", t);
                }
            } else if (item.id == 986) {
                com.quanta.core.QuantaLog.d("QuantaNativeSettings", "preview branch prompt tapped");
                debugAction("previewBranchPrompt");
            } else if (item.id == 985) {
                com.quanta.core.QuantaLog.d("QuantaNativeSettings", "test dex sheet tapped");
                debugAction("testDexSheet");
            } else if (item.id == 980) {
                debugAction("viewLogs");
            } else if (item.id == 981) {
                showFilesSheet();
            } else if (item.id == 982) {
                showDeleteSheet();
            }
        }

        private TextView sheetTitle(Context context, CharSequence text, int size,
                boolean bold, String colorKey) {
            TextView view = new TextView(context);
            view.setText(text);
            view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
            if (bold) {
                try {
                    view.setTypeface((android.graphics.Typeface) Class
                        .forName("org.telegram.messenger.AndroidUtilities")
                        .getMethod("bold").invoke(null));
                } catch (Throwable ignored) {
                    com.quanta.core.QuantaLog.e("QuantaNativeSettings", "sheetTitle: caught Throwable", ignored);
                }
            }
            view.setTextColor(themeColor(colorKey));
            return view;
        }

        private LinearLayout sheetCard(Context context, LinearLayout content,
                int topMargin) {
            LinearLayout card = new LinearLayout(context);
            card.setOrientation(LinearLayout.VERTICAL);
            try {
                card.setBackground((android.graphics.drawable.Drawable) Theme.class
                    .getMethod("createRoundRectDrawable", int.class, int.class)
                    .invoke(null, dp(context, 14),
                        themeColor("key_windowBackgroundWhite")));
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaNativeSettings", "sheetCard: caught Throwable", ignored);
            }
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
            params.leftMargin = dp(context, 16);
            params.rightMargin = dp(context, 16);
            params.topMargin = dp(context, topMargin);
            content.addView(card, params);
            return card;
        }

        private void showSheet(Object sheet, android.widget.FrameLayout root) {
            try {
                sheet.getClass().getMethod("setCustomView", View.class)
                    .invoke(sheet, root);
                sheet.getClass().getMethod("show").invoke(sheet);
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaNative", "debug sheet show failed", t);
            }
        }

        private void dismissSheet(Object sheet) {
            try {
                sheet.getClass().getMethod("dismiss").invoke(sheet);
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaNativeSettings", "dismissSheet: caught Throwable", ignored);
            }
        }

        private void showDeleteSheet() {
            final Context context = getParentActivity();
            LinearLayout[] contentOut = new LinearLayout[1];
            android.widget.FrameLayout[] rootOut = new android.widget.FrameLayout[1];
            final Object sheet = makeSheet(contentOut, rootOut, "debug sheet failed");
            if (sheet == null) {
                return;
            }
            LinearLayout content = contentOut[0];
            final CharSequence[] labels = {
                QuantaStrings.getString(QuantaStrings.CLEAR_LOGS, "Clear logs"),
                QuantaStrings.getString(QuantaStrings.DELETE_QUANTA_FILES, "Delete Quanta files"),
                QuantaStrings.getString(QuantaStrings.RESET_SHARED_PREFERENCES, "Reset Shared Preferences"),
                QuantaNewBadge.withNew(getParentActivity(),
                    QuantaNewBadge.PERM_REMOVE_DATA, QuantaStrings.get(
                        "perm_remove_data", "Remove permission data")),
                QuantaStrings.getString(QuantaStrings.DELETE_LOCALE_FOLDER, "Delete locale folder"),
                QuantaStrings.getString(QuantaStrings.DEBUG_CLEAR_BOT_START, "Clear bot start flag")
            };
            final boolean[] selected = new boolean[labels.length];
            final View[] checkboxes = new View[labels.length];
            LinearLayout headerRow = new LinearLayout(context);
            headerRow.setOrientation(LinearLayout.HORIZONTAL);
            headerRow.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams headerParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
            headerParams.leftMargin = dp(context, 16);
            headerParams.rightMargin = dp(context, 16);
            content.addView(headerRow, headerParams);
            LinearLayout titleBlock = new LinearLayout(context);
            titleBlock.setOrientation(LinearLayout.VERTICAL);
            titleBlock.addView(sheetTitle(context,
                QuantaStrings.getString(QuantaStrings.DELETE, "Delete"), 20, true, "key_dialogTextBlack"));
            TextView subtitle = sheetTitle(context,
                QuantaStrings.getString(QuantaStrings.CHOOSE_WHAT_TO_DELETE, "Choose what to delete"),
                13, false, "key_dialogTextGray3");
            LinearLayout.LayoutParams subtitleParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
            subtitleParams.topMargin = dp(context, 2);
            titleBlock.addView(subtitle, subtitleParams);
            headerRow.addView(titleBlock, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            final TextView selectAll = sheetTitle(context,
                QuantaStrings.getString(QuantaStrings.SELECT_ALL, "Select all"), 13, true,
                "key_windowBackgroundWhiteBlueText");
            selectAll.setGravity(Gravity.CENTER);
            selectAll.setPadding(dp(context, 14), 0, dp(context, 14), 0);
            try {
                selectAll.setBackground((android.graphics.drawable.Drawable) Theme.class
                    .getMethod("createRoundRectDrawable", int.class, int.class)
                    .invoke(null, dp(context, 18),
                        themeColor("key_windowBackgroundWhite")));
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaNativeSettings", "showDeleteSheet: caught Throwable", ignored);
            }
            selectAll.setClickable(true);
            LinearLayout.LayoutParams selectParams =
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    dp(context, 36));
            selectParams.leftMargin = dp(context, 8);
            headerRow.addView(selectAll, selectParams);
            LinearLayout card = sheetCard(context, content, 16);
            for (int i = 0; i < labels.length; i++) {
                final int index = i;
                LinearLayout row = new LinearLayout(context);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setClickable(true);
                row.setPadding(dp(context, 14), 0, dp(context, 14), 0);
                try {
                    row.setForeground(Theme.getSelectorDrawable(false));
                } catch (Throwable ignored) {
                    com.quanta.core.QuantaLog.e("QuantaNativeSettings", "showDeleteSheet: caught Throwable", ignored);
                }
                TextView label = sheetTitle(context, labels[i], 15, false,
                    "key_dialogTextBlack");
                label.setGravity(Gravity.CENTER_VERTICAL);
                row.addView(label, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
                try {
                    Class<?> checkClass =
                        Class.forName("org.telegram.ui.Components.CheckBox2");
                    Object provider = null;
                    try {
                        provider = getClass().getMethod("getResourceProvider").invoke(this);
                    } catch (Throwable ignored) {
                        com.quanta.core.QuantaLog.e("QuantaNativeSettings", "showDeleteSheet: caught Throwable", ignored);
                    }
                    Class<?> providerClass =
                        Class.forName("org.telegram.ui.ActionBar.Theme$ResourcesProvider");
                    View checkbox = (View) checkClass
                        .getConstructor(Context.class, int.class, providerClass)
                        .newInstance(context, 21, provider);
                    int roundKey = Theme.class.getField("key_dialogRoundCheckBox")
                        .getInt(null);
                    int disabledKey = Theme.class.getField("key_checkboxDisabled")
                        .getInt(null);
                    int checkKey = Theme.class.getField("key_dialogRoundCheckBoxCheck")
                        .getInt(null);
                    checkClass.getMethod("setColor", int.class, int.class, int.class)
                        .invoke(checkbox, roundKey, disabledKey, checkKey);
                    checkClass.getMethod("setDrawUnchecked", boolean.class)
                        .invoke(checkbox, true);
                    checkClass.getMethod("setDrawBackgroundAsArc", int.class)
                        .invoke(checkbox, 10);
                    checkClass.getMethod("setChecked", boolean.class, boolean.class)
                        .invoke(checkbox, false, false);
                    checkbox.setVisibility(View.VISIBLE);
                    checkboxes[i] = checkbox;
                    row.addView(checkbox, new LinearLayout.LayoutParams(
                        dp(context, 24), dp(context, 24)));
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.e("QuantaNative", "delete checkbox failed", t);
                }
                row.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
                        selected[index] = !selected[index];
                        setCheckbox(checkboxes[index], selected[index]);
                        updateSelectAll(selectAll, selected);
                    }
                });
                card.addView(row, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 44)));
            }
            selectAll.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    boolean all = true;
                    for (boolean value : selected) {
                        if (!value) {
                            all = false;
                        }
                    }
                    for (int i = 0; i < selected.length; i++) {
                        selected[i] = !all;
                        setCheckbox(checkboxes[i], selected[i]);
                    }
                    updateSelectAll(selectAll, selected);
                }
            });
            content.setPadding(0, 0, 0, dp(context, 100));
            LinearLayout footer = new LinearLayout(context);
            footer.setOrientation(LinearLayout.HORIZONTAL);
            footer.setGravity(Gravity.CENTER_VERTICAL);
            footer.setBackgroundColor(themeColor("key_windowBackgroundGray"));
            footer.setPadding(dp(context, 16), dp(context, 12),
                dp(context, 16), dp(context, 28));
            android.widget.FrameLayout.LayoutParams footerParams =
                new android.widget.FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            footerParams.gravity = Gravity.BOTTOM;
            rootOut[0].addView(footer, footerParams);
            TextView button = sheetTitle(context,
                QuantaStrings.getString(QuantaStrings.DELETE, "Delete"), 16, true,
                "key_featuredStickers_buttonText");
            button.setGravity(Gravity.CENTER);
            try {
                button.setBackground((android.graphics.drawable.Drawable) Theme.class
                    .getMethod("createRoundRectDrawable", int.class, int.class)
                    .invoke(null, dp(context, 25),
                        themeColor("key_featuredStickers_addButton")));
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaNativeSettings", "showDeleteSheet: caught Throwable", ignored);
            }
            button.setClickable(true);
            button.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    dismissSheet(sheet);
                    StringBuilder chosen = new StringBuilder();
                    for (int i = 0; i < selected.length; i++) {
                        if (selected[i]) {
                            if (chosen.length() > 0) {
                                chosen.append(",");
                            }
                            chosen.append(i);
                        }
                    }
                    boolean removePermData = selected[3];
                    String rest = chosen.toString().replace("3,", "")
                        .replace(",3", "").replace("3", "");
                    if (rest.length() > 0) {
                        permDataCache.clear();
                        com.quanta.core.QuantaDexLoader.extrasCall("com.quanta.others.QuantaDebug", "nativeDebugDelete", new Class<?>[]{String.class}, rest);
                    }
                    if (removePermData) {
                        com.quanta.core.QuantaLog.i("QuantaNative",
                            "[permv2] remove-data delete sheet tapped");
                        if (!QuantaNewBadge.isSeen(getParentActivity(),
                                QuantaNewBadge.PERM_REMOVE_DATA)) {
                            com.quanta.core.QuantaLog.i("QuantaNative",
                                "[permv2] remove-data NEW badge cleared");
                        }
                        QuantaNewBadge.hideNew(getParentActivity(),
                            QuantaNewBadge.PERM_REMOVE_DATA);
                        permPageAction("removePermissionData");
                    }
                }
            });
            footer.addView(button, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 50)));
            showSheet(sheet, rootOut[0]);
        }

        private void setCheckbox(View checkbox, boolean checked) {
            if (checkbox == null) {
                return;
            }
            try {
                checkbox.getClass().getMethod("setChecked", boolean.class, boolean.class)
                    .invoke(checkbox, checked, true);
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaNativeSettings", "setCheckbox: caught Throwable", ignored);
            }
        }

        private void updateSelectAll(TextView selectAll, boolean[] selected) {
            boolean all = true;
            for (boolean value : selected) {
                if (!value) {
                    all = false;
                }
            }
            selectAll.setText(all
                ? QuantaStrings.getString(QuantaStrings.DESELECT_ALL, "Deselect All")
                : QuantaStrings.getString(QuantaStrings.SELECT_ALL, "Select all"));
        }

        private void showFilesSheet() {
            final Context context = getParentActivity();
            LinearLayout[] contentOut = new LinearLayout[1];
            android.widget.FrameLayout[] rootOut = new android.widget.FrameLayout[1];
            final Object sheet = makeSheet(contentOut, rootOut, "debug sheet failed");
            if (sheet == null) {
                return;
            }
            final LinearLayout content = contentOut[0];
            LinearLayout loadingCard = sheetCard(context, content, 16);
            LinearLayout loadingRow = new LinearLayout(context);
            loadingRow.setOrientation(LinearLayout.HORIZONTAL);
            loadingRow.setGravity(Gravity.CENTER);
            loadingRow.setPadding(dp(context, 14), dp(context, 14),
                dp(context, 14), dp(context, 14));
            RadialProgressView spinner = new RadialProgressView(context, null);
            spinner.setSize(dp(context, 18));
            spinner.setProgressColor(themeColor("key_chats_menuItemIcon"));
            loadingRow.addView(spinner, new LinearLayout.LayoutParams(
                dp(context, 24), dp(context, 24)));
            TextView loading = sheetTitle(context, QuantaStrings.getString(QuantaStrings.LOADING, "Loading..."), 15, false,
                "key_dialogTextGray3");
            loading.setPadding(dp(context, 12), 0, 0, 0);
            loadingRow.addView(loading);
            loadingCard.addView(loadingRow);
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[loading] debug files shown");
            content.setPadding(0, 0, 0, dp(context, 24));
            showSheet(sheet, rootOut[0]);
            QuantaClient.newThread(new Runnable() {
                @Override
                public void run() {
                    final JSONObject data = debugFilesData();
                    QuantaClient.post(new Runnable() {
                            @Override
                            public void run() {
                                if (content.getChildCount() > 1) {
                                    content.removeViews(1,
                                        content.getChildCount() - 1);
                                }
                                com.quanta.core.QuantaLog.i("QuantaNative",
                                    "[loading] debug files dismissed");
                                fillFilesContent(context, content, data);
                            }
                        });
                }
            }).start();
        }

        private void fillFilesContent(Context context, LinearLayout content,
                JSONObject data) {
            LinearLayout titleBlock = new LinearLayout(context);
            titleBlock.setOrientation(LinearLayout.VERTICAL);
            titleBlock.addView(sheetTitle(context,
                QuantaStrings.getString(QuantaStrings.QUANTA_FILES, "Quanta files"), 20, true,
                "key_dialogTextBlack"));
            titleBlock.addView(sheetTitle(context,
                data.optString("subtitle", QuantaStrings.getString(
                    QuantaStrings.FILES_SUBTITLE, "{count} files \u00b7 {size}")
                    .replace("{count}", "0").replace("{size}", "0 B")), 13, false,
                "key_dialogTextGray3"));
            LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
            titleParams.leftMargin = dp(context, 16);
            titleParams.rightMargin = dp(context, 16);
            content.addView(titleBlock, titleParams);
            org.json.JSONArray groups = data.optJSONArray("groups");
            if (groups == null || groups.length() == 0) {
                LinearLayout card = sheetCard(context, content, 16);
                TextView empty = sheetTitle(context,
                    QuantaStrings.getString(QuantaStrings.NO_FILES, "No files"), 15, false,
                    "key_dialogTextGray3");
                empty.setGravity(Gravity.CENTER);
                empty.setPadding(dp(context, 14), dp(context, 14),
                    dp(context, 14), dp(context, 14));
                card.addView(empty);
            } else {
                for (int g = 0; g < groups.length(); g++) {
                    JSONObject group = groups.optJSONObject(g);
                    if (group == null) {
                        continue;
                    }
                    TextView groupLabel = sheetTitle(context,
                        group.optString("label").toUpperCase(Locale.US), 12, true,
                        "key_dialogTextGray3");
                    groupLabel.setLetterSpacing(0.06f);
                    LinearLayout.LayoutParams labelParams =
                        new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT);
                    labelParams.leftMargin = dp(context, 16);
                    labelParams.rightMargin = dp(context, 16);
                    labelParams.topMargin = dp(context, 16);
                    content.addView(groupLabel, labelParams);
                    final LinearLayout card = sheetCard(context, content, 8);
                    org.json.JSONArray files = group.optJSONArray("files");
                    if (files == null) {
                        continue;
                    }
                    for (int i = 0; i < files.length(); i++) {
                        JSONObject file = files.optJSONObject(i);
                        if (file == null) {
                            continue;
                        }
                        final String rel = file.optString("rel");
                        final String full = file.optString("full");
                        final LinearLayout row = new LinearLayout(context);
                        row.setOrientation(LinearLayout.HORIZONTAL);
                        row.setGravity(Gravity.CENTER_VERTICAL);
                        row.setClickable(true);
                        row.setPadding(dp(context, 14), 0, dp(context, 14), 0);
                        try {
                            row.setForeground(Theme.getSelectorDrawable(false));
                        } catch (Throwable ignored) {
                            com.quanta.core.QuantaLog.e("QuantaNativeSettings", "fillFilesContent: caught Throwable", ignored);
                        }
                        LinearLayout textBlock = new LinearLayout(context);
                        textBlock.setOrientation(LinearLayout.VERTICAL);
                        TextView name = sheetTitle(context, rel, 15, false,
                            "key_dialogTextBlack");
                        name.setSingleLine(true);
                        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
                        textBlock.addView(name);
                        TextView detail = sheetTitle(context,
                            file.optString("detail"), 13, false,
                            "key_dialogTextGray3");
                        detail.setSingleLine(true);
                        detail.setEllipsize(android.text.TextUtils.TruncateAt.END);
                        textBlock.addView(detail);
                        row.addView(textBlock, new LinearLayout.LayoutParams(
                            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                        ImageView share = fileIcon(context, "msg_shareout");
                        share.setOnClickListener(new View.OnClickListener() {
                            @Override
                            public void onClick(View view) {
                                debugFile("share", full, rel);
                            }
                        });
                        row.addView(share, new LinearLayout.LayoutParams(
                            dp(context, 36), dp(context, 36)));
                        ImageView delete = fileIcon(context, "msg_delete");
                        delete.setOnClickListener(new View.OnClickListener() {
                            @Override
                            public void onClick(View view) {
                                debugFile("delete", full, rel);
                                card.removeView(row);
                            }
                        });
                        row.addView(delete, new LinearLayout.LayoutParams(
                            dp(context, 36), dp(context, 36)));
                        row.setOnClickListener(new View.OnClickListener() {
                            @Override
                            public void onClick(View view) {
                                debugFile("view", full, rel);
                            }
                        });
                        card.addView(row, new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 58)));
                    }
                }
            }
            content.setPadding(0, 0, 0, dp(context, 24));
        }

        private ImageView fileIcon(Context context, String drawableName) {
            ImageView icon = new ImageView(context);
            int id = drawableId(drawableName);
            if (id != 0) {
                icon.setImageResource(id);
            }
            icon.setColorFilter(themeColor("key_windowBackgroundWhiteGrayIcon"));
            icon.setClickable(true);
            icon.setPadding(dp(context, 6), dp(context, 6),
                dp(context, 6), dp(context, 6));
            return icon;
        }
    }



    public static class ExperimentalPage extends DebugPage {

        @Override
        public String getTitle() {
            return QuantaStrings.get("experimental", "Experimental");
        }

        @Override
        protected void fillItems(ArrayList<UItem> items,
                UniversalAdapter adapter) {
            if (fillSearchIfExpanded(items)) {
                return;
            }
            CharSequence botTitle = QuantaStrings.get(
                "cloud_own_bot", "Configure bot");
            if (!collectingSearch) {
                botTitle = QuantaNewBadge.withNew(getParentActivity(),
                    QuantaNewBadge.OWN_BOT, botTitle);
            }
            JSONObject cloud = cloudData();
            String botValue = cloud.optBoolean("ownBotValidating")
                ? QuantaStrings.get("cloud_bot_validating", "Validating bot\u2026")
                : "@" + cloud.optString("botUsername", "quantacloudbot");
            UItem botItem = UItem.asButton(994, botTitle, botValue);
            botItem.setSearchable(this);
            botItem.setLinkAlias("cloudOwnBot", this);
            items.add(botItem);
            if (!collectingSearch) {
                items.add(UItem.asShadow(QuantaStrings.get(
                    "cloud_own_bot_desc",
                    "You can use your own bot to save cloud backups.")));
            }
        }

        @Override
        protected void onClick(UItem item, View view, int position,
                float x, float y) {
            if (clickSearchIfExpanded(item)) {
                return;
            }
            if (item.id == 994) {
                QuantaNewBadge.hideNew(getParentActivity(),
                    QuantaNewBadge.OWN_BOT);
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[cloud] experimental own bot tapped, NEW badge cleared");
                showConfigureBotSheet();
                return;
            }
        }
    }

    public static class ManagePresetsPage extends QuantaNativeSettings {

        @Override
        public String getTitle() {
            return QuantaStrings.get("manage_presets", "Manage presets");
        }

        @Override
        public View createView(Context context) {
            View root = super.createView(context);
            try {
                Object listView = resolveListView();
                if (listView instanceof UniversalRecyclerView) {
                    UniversalRecyclerView recycler =
                        (UniversalRecyclerView) listView;
                    recycler.allowReorder(true);
                    recycler.listenReorder(
                        new Utilities.Callback2<Integer,
                                ArrayList<UItem>>() {
                            @Override
                            public void run(Integer sectionId,
                                    ArrayList<UItem> items) {
                                ArrayList<String> ids =
                                    new ArrayList<String>();
                                for (UItem item : items) {
                                    if (item.object instanceof String) {
                                        ids.add((String) item.object);
                                    }
                                }
                                com.quanta.core.QuantaLog.i("QuantaNative",
                                    "[presets] manage reorder callback"
                                        + " section=" + sectionId
                                        + " order=" + ids);
                                if (!QuantaPresets.reorderPresets(
                                        getParentActivity(), ids)) {
                                    adapterUpdate();
                                }
                            }
                        });
                    com.quanta.core.QuantaLog.i("QuantaNative",
                        "[presets] manage fragment reorder enabled");
                }
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaNative",
                    "[presets] manage fragment reorder failed", t);
            }
            syncRefresh();
            return root;
        }

        @Override
        public void onResume() {
            super.onResume();
            syncRefresh();
        }

        private void syncRefresh() {
            final java.lang.ref.WeakReference<ManagePresetsPage> selfRef =
                new java.lang.ref.WeakReference<ManagePresetsPage>(this);
            QuantaPresets.setPageRefresh(new Runnable() {
                @Override public void run() {
                    ManagePresetsPage page = selfRef.get();
                    if (page != null
                            && page.getParentActivity() != null) {
                        com.quanta.core.QuantaLog.i("QuantaNative",
                            "[presets] manage fragment refresh");
                        page.adapterUpdate();
                    }
                }
            });
        }

        @Override
        protected void fillItems(ArrayList<UItem> items,
                UniversalAdapter adapter) {
            Context context = getParentActivity();
            if (context == null) {
                context = getContext();
            }
            if (context == null) {
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[presets] manage fill skipped context=null");
                return;
            }
            org.json.JSONArray presets =
                QuantaPresets.managePresets(context);
            String activeId = QuantaPresets.manageActiveId(context);
            if (adapter != null) {
                adapter.whiteSectionStart();
            }
            items.add(UItem.asHeader(QuantaStrings.get(
                "plugin_presets", "Plugin Presets")));
            if (adapter != null) {
                adapter.reorderSectionStart();
            }
            for (int i = 0; i < presets.length(); i++) {
                org.json.JSONObject preset = presets.optJSONObject(i);
                if (preset == null) {
                    continue;
                }
                UItem item = UItem.asCustom(994 + i,
                    presetRow(context, preset,
                        preset.optString("id").equals(activeId)));
                item.object = preset.optString("id");
                items.add(item);
            }
            if (adapter != null) {
                adapter.reorderSectionEnd();
                adapter.whiteSectionEnd();
            }
            items.add(UItem.asShadow(QuantaStrings.getString(
                QuantaStrings.REORDER, "Reorder")));
            items.add(UItem.asButton(999, drawableId("msg_add"),
                QuantaStrings.get("preset_create", "Create preset")));
            items.add(UItem.asShadow(null));
        }

        private View presetRow(final Context context,
                final org.json.JSONObject preset, boolean active) {
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(context, 14), dp(context, 8),
                dp(context, 14), dp(context, 8));
            row.setBackground(Theme.getSelectorDrawable(false));
            final FrameLayout avatar =
                QuantaPresets.avatarView(context, preset, 42);
            row.addView(avatar, new LinearLayout.LayoutParams(
                dp(context, 42), dp(context, 42)));
            LinearLayout texts = new LinearLayout(context);
            texts.setOrientation(LinearLayout.VERTICAL);
            TextView name = new TextView(context);
            name.setText(QuantaPresets.presetName(preset));
            name.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
            name.setTextColor(themeColor(
                "key_windowBackgroundWhiteBlackText"));
            texts.addView(name);
            TextView subtitle = new TextView(context);
            String count = QuantaStrings.get(
                "preset_enabled_count", "{count} enabled").replace(
                    "{count}", String.valueOf(
                        QuantaPresets.enabledCount(preset)));
            subtitle.setText(active
                ? QuantaStrings.get("preset_active", "Active")
                    + " \u00b7 " + count : count);
            subtitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            subtitle.setTextColor(themeColor(
                "key_windowBackgroundWhiteGrayText"));
            texts.addView(subtitle);
            LinearLayout.LayoutParams textParams =
                new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            textParams.leftMargin = dp(context, 12);
            row.addView(texts, textParams);
            ImageView grip = new ImageView(context);
            int gripId = drawableId("list_reorder");
            if (gripId != 0) {
                grip.setImageResource(gripId);
            }
            grip.setColorFilter(themeColor(
                "key_windowBackgroundWhiteGrayIcon"));
            grip.setContentDescription(QuantaStrings.getString(
                QuantaStrings.REORDER, "Reorder"));
            LinearLayout.LayoutParams gripParams =
                new LinearLayout.LayoutParams(dp(context, 24),
                    dp(context, 24));
            gripParams.leftMargin = dp(context, 8);
            row.addView(grip, gripParams);
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    com.quanta.core.QuantaLog.i("QuantaNative",
                        "[presets] manage row tap preset="
                            + preset.optString("id"));
                    QuantaPresets.showPresetMenu(context, preset, avatar);
                }
            });
            return row;
        }

        @Override
        protected void onClick(UItem item, View view, int position,
                float x, float y) {
            if (item.id == 999) {
                com.quanta.core.QuantaLog.i("QuantaNative",
                    "[presets] manage create row tap");
                QuantaPresets.manageCreate(getParentActivity());
            }
        }
    }

    public static class DiagnosticPage extends DebugPage {

        @Override
        public String getTitle() {
            return QuantaStrings.get("diagnostic", "Diagnostic");
        }

        @Override
        protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
            if (fillSearchIfExpanded(items)) {
                return;
            }
            JSONObject data = debugData;
            if (data == null) {
                data = new JSONObject();
            }
            loadDebugData();
            if (debugData == null) {
                for (int i = 0; i < 8; i++) {
                    items.add(debugSkeletonRow(960 + i));
                }
            }
            org.json.JSONArray diagnostics = data.optJSONArray("diagnostics");
            if (diagnostics != null) {
                for (int i = 0; i < diagnostics.length(); i++) {
                    org.json.JSONArray pair = diagnostics.optJSONArray(i);
                    if (pair != null) {
                        items.add(UItem.asButton(920 + i,
                            pair.optString(0), pair.optString(1)));
                    }
                }
            }
        }

        @Override
        protected void onClick(UItem item, View view, int position, float x, float y) {
            clickSearchIfExpanded(item);
        }
    }

    public static class RecentChangesPage extends DebugPage {

        private String translatedText;
        private int translateRequestedFor;
        private boolean translating;
        private boolean badgeCleared;

        @Override
        public String getTitle() {
            return QuantaStrings.get("recent_changes", "Recent changes");
        }

        void retryFetch() {
            com.quanta.core.QuantaLog.i("QuantaNative",
                "[changelog] retry tapped");
            translatedText = null;
            translateRequestedFor = 0;
            translating = false;
            com.quanta.core.QuantaDexLoader.changelogRefresh(true, new Runnable() {
                @Override
                public void run() {
                    if (getParentActivity() != null) {
                        adapterUpdate();
                    }
                }
            });
            adapterUpdate();
        }

        private TextView textRow(String text, boolean bold, int size,
                String colorKey) {
            TextView view = new TextView(getParentActivity());
            if (bold) {
                android.text.SpannableString span =
                    new android.text.SpannableString(text);
                java.util.regex.Matcher version = java.util.regex.Pattern
                    .compile("\\d+\\.\\d+(\\.\\d+)?").matcher(text);
                if (version.find()) {
                    span.setSpan(new android.text.style.StyleSpan(
                        android.graphics.Typeface.BOLD), version.start(),
                        version.end(),
                        android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
                view.setText(span);
                try {
                    view.setTypeface(
                        org.telegram.messenger.AndroidUtilities.bold());
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.w("QuantaNative",
                        "[changelog] version bold typeface failed: " + t);
                }
            } else {
                view.setText(text);
            }
            view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
            view.setTextColor(themeColor(colorKey));
            int pad = dp(getParentActivity(), 21);
            view.setPadding(pad, dp(getParentActivity(), bold ? 14 : 4),
                pad, dp(getParentActivity(), bold ? 2 : 10));
            return view;
        }

        private boolean isHeader(String line) {
            return line.startsWith("Build ")
                || (line.length() < 40 && line.matches(
                    ".*\\d+\\.\\d+(\\.\\d+)?\\s+\\d{3,}\\s*"));
        }

        @Override
        protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
            if (fillSearchIfExpanded(items)) {
                return;
            }
            if (!badgeCleared && !collectingSearch) {
                badgeCleared = true;
                if (!QuantaNewBadge.isSeen(getParentActivity(),
                        QuantaNewBadge.RECENT_CHANGES)) {
                    com.quanta.core.QuantaLog.i("QuantaNative",
                        "[changelog] NEW badge cleared on page open");
                }
                QuantaNewBadge.hideNew(getParentActivity(),
                    QuantaNewBadge.RECENT_CHANGES);
            }
            String raw = com.quanta.core.QuantaDexLoader.changelogCached();
            if (raw == null || raw.trim().length() == 0) {
                items.add(UItem.asShadow(com.quanta.core.QuantaDexLoader
                    .changelogFetching()
                    ? QuantaStrings.getString(QuantaStrings.LOADING,
                        "Loading...")
                    : QuantaStrings.get("recent_changes_empty",
                        "No changelog yet. Tap retry to fetch it.")));
                return;
            }
            if (translatedText == null
                    && translateRequestedFor != raw.hashCode()) {
                translateRequestedFor = raw.hashCode();
                final String source = raw;
                QuantaUpdateSheet.translateChangelog(raw, null,
                    new TextView(getParentActivity()).getPaint()
                        .getFontMetricsInt(),
                    new Runnable() {
                        @Override
                        public void run() {
                            translating = true;
                            com.quanta.core.QuantaLog.i("QuantaNative",
                                "[changelog] translating skeleton shown");
                        }
                    },
                    new java.util.function.Consumer<CharSequence>() {
                        @Override
                        public void accept(CharSequence translated) {
                            translating = false;
                            if (translated != null
                                    && translated.toString().trim().length() > 0
                                    && source.equals(com.quanta.core.QuantaDexLoader
                                        .changelogCached())) {
                                translatedText = translated.toString();
                                com.quanta.core.QuantaLog.i("QuantaNative",
                                    "[changelog] changelog text applied");
                                if (getParentActivity() != null) {
                                    adapterUpdate();
                                }
                            }
                        }
                    });
            }
            if (translating) {
                LinearLayout wrap = new LinearLayout(getParentActivity());
                wrap.setOrientation(LinearLayout.VERTICAL);
                int pad = dp(getParentActivity(), 21);
                wrap.setPadding(pad, dp(getParentActivity(), 14), pad,
                    dp(getParentActivity(), 10));
                View skeleton = QuantaUpdateSheet.changelogSkeleton(
                    getParentActivity());
                wrap.addView(skeleton, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT));
                QuantaUpdateSheet.setChangelogSkeleton(skeleton, null, true);
                items.add(customItem(10999, wrap));
                items.add(UItem.asShadow(null));
                return;
            }
            String text = translatedText != null ? translatedText : raw;
            int id = 11000;
            StringBuilder body = new StringBuilder();
            for (String line : text.split("\n")) {
                String trimmed = line.trim();
                if (isHeader(trimmed)) {
                    if (body.length() > 0) {
                        items.add(customItem(id++, textRow(
                            body.toString().trim(), false, 15,
                            "key_windowBackgroundWhiteGrayText")));
                        body.setLength(0);
                    }
                    items.add(customItem(id++, textRow(trimmed, true, 16,
                        "key_windowBackgroundWhiteBlackText")));
                } else if (trimmed.length() > 0) {
                    if (body.length() > 0) {
                        body.append("\n");
                    }
                    body.append(trimmed);
                }
            }
            if (body.length() > 0) {
                items.add(customItem(id++, textRow(body.toString().trim(),
                    false, 15, "key_windowBackgroundWhiteGrayText")));
            }
            items.add(UItem.asShadow(null));
        }

        @Override
        protected void onClick(UItem item, View view, int position, float x, float y) {
            clickSearchIfExpanded(item);
        }
    }

    public static class PreviewsPage extends DebugPage {

        @Override
        public String getTitle() {
            return QuantaStrings.get("previews", "Previews");
        }

        @Override
        protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
            if (fillSearchIfExpanded(items)) {
                return;
            }
            CharSequence checkTitle = QuantaStrings.getString(QuantaStrings.CHECK_UPDATE,
                "Update branch");
            if (!collectingSearch) {
                checkTitle = QuantaNewBadge.withNew(getParentActivity(),
                    QuantaNewBadge.UPDATE, checkTitle);
            }
            items.add(actionRow(900, checkTitle, "check_update", false, false));
            items.add(actionRow(901,
                QuantaStrings.getString(QuantaStrings.PREVIEW_UPDATE_SHEET, "Update sheet"),
                "preview_update_sheet", false, false));
            items.add(actionRow(986,
                QuantaStrings.getString(QuantaStrings.BRANCH_PREVIEW_PROMPT, "Preview branch prompt"),
                "preview_branch_prompt", false, false));
            items.add(actionRow(985, QuantaStrings.getString(QuantaStrings.DEBUG_TEST_DEX_SHEET, "Dex sheet"), "test_dex_sheet", false, false));
            CharSequence batchTitle = QuantaStrings.get("debug_batch_permission_sheet", "Batch permission sheet");
            if (!collectingSearch) {
                batchTitle = QuantaNewBadge.withNew(getParentActivity(),
                    QuantaNewBadge.BATCH_PERMISSION_PREVIEW, batchTitle);
            }
            items.add(actionRow(991, batchTitle, "batch_permission_sheet", false, false));
        }
    }


    public static class ServerPage extends DebugPage {

        private boolean refreshing;

        @Override
        public String getTitle() {
            return refreshing ? QuantaStrings.get("refreshing", "Refreshing")
                : QuantaStrings.get("server", "Server");
        }

        private void row(ArrayList<UItem> items, int id, String title, String value) {
            items.add(UItem.asButton(id, title, value == null ? "" : value));
        }

        @Override
        protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
            if (fillSearchIfExpanded(items)) {
                return;
            }
            JSONObject data = new JSONObject();
            try {
                Object result = pythonCall("nativeServerData");
                if (result != null) {
                    data = new JSONObject(String.valueOf(result));
                }
            } catch (Throwable ignored) {
            }
            int branch = data.optInt("branch", 0);
            String branchName = branch == 2 ? "Canary" : branch == 1 ? "Beta" : "Stable";
            double fetchedAt = data.optDouble("fetchedAt", 0);
            String lastSync = fetchedAt > 0
                ? new java.text.SimpleDateFormat("dd MMM, HH:mm:ss", Locale.US)
                    .format(new java.util.Date((long) (fetchedAt * 1000)))
                : "never";
            String status = data.optBoolean("fetching") ? "fetching"
                : data.optBoolean("fetchedOnce") ? "ok" : "not fetched yet";
            row(items, 991, "Status", status);
            row(items, 992, "Last sync", lastSync);
            Object error = data.opt("lastError");
            row(items, 993, "Last error",
                error == null || error == JSONObject.NULL ? "none" : String.valueOf(error));
            row(items, 994, "isDev", String.valueOf(data.optBoolean("isDev")));
            row(items, 995, "Branch", branchName);
            org.json.JSONArray bad = data.optJSONArray("badBuilds");
            row(items, 997, "Bad builds",
                bad == null || bad.length() == 0 ? "none" : bad.toString());
            Object targeted = data.opt("targetedUpdate");
            row(items, 998, "Targeted update",
                targeted == null || targeted == JSONObject.NULL
                    ? "none" : String.valueOf(targeted));
            JSONObject ann = data.optJSONObject("announcement");
            row(items, 999, "Announcement", ann == null ? "none"
                : "#" + ann.opt("id") + " v" + ann.opt("version")
                    + " " + ann.optString("title", ""));
            row(items, 1000, "Dex route", data.optString("dexRoute", "GitHub"));
            row(items, 1001, "Dex branch", data.optString("dexBranch", ""));
            row(items, 1003, "Config route",
                data.optString("configRoute", "GitHub"));
            row(items, 1004, "Config branch",
                data.optString("configBranch", "config"));
            row(items, 1005, "Targeted route",
                data.optString("targetedRoute", "server"));
            row(items, 1006, "Identity",
                data.optString("identity", "none"));
            row(items, 1007, "Locales route",
                data.optString("localesRoute", "GitHub"));
            row(items, 1008, "Locales branch",
                data.optString("localesBranch", "locales"));
            JSONObject config = data.optJSONObject("config");
            if (config != null) {
                items.add(UItem.asHeader("QuantaConfig"));
                java.util.Iterator<String> keys = config.keys();
                int id = 1010;
                while (keys.hasNext()) {
                    String key = keys.next();
                    Object value = config.opt(key);
                    row(items, id++, key,
                        value == null || value == JSONObject.NULL
                            ? "" : String.valueOf(value));
                }
            }
        }

        void forceFetch() {
            com.quanta.core.QuantaLog.d("QuantaNative", "[server] action bar reset tapped, force fetch start");
            if (refreshing) {
                com.quanta.core.QuantaLog.d("QuantaNative", "[server] force fetch duplicate tap ignored");
                return;
            }
            refreshing = true;
            setRefreshingTitle(true);
            try {
                debugAction("forceFetch");
                com.quanta.core.QuantaLog.d("QuantaNative", "[server] force fetch dispatched");
                final android.os.Handler handler =
                    new android.os.Handler(android.os.Looper.getMainLooper());
                final long startedAt = System.currentTimeMillis();
                QuantaClient.postDelayed(handler, new Runnable() {
                    @Override
                    public void run() {
                        if (!refreshing) {
                            return;
                        }
                        boolean timedOut = System.currentTimeMillis() - startedAt >= 45000;
                        if (!com.quanta.core.QuantaServerConfig.isFetching() || timedOut) {
                            refreshing = false;
                            setRefreshingTitle(false);
                            com.quanta.core.QuantaLog.d("QuantaNative", timedOut
                                ? "[server] refresh title restored after timeout"
                                : "[server] refresh title restored, fetch complete");
                            if (getParentActivity() != null) {
                                adapterUpdate();
                            }
                            return;
                        }
                        QuantaClient.postDelayed(handler, this, 250);
                    }
                }, 250);
                for (final int delay : new int[] {3000, 8000}) {
                    QuantaClient.postDelayed(handler, new Runnable() {
                        @Override
                        public void run() {
                            if (getParentActivity() != null) {
                                adapterUpdate();
                            }
                        }
                    }, delay);
                }
            } catch (Throwable t) {
                refreshing = false;
                setRefreshingTitle(false);
                com.quanta.core.QuantaLog.e("QuantaNative", "[server] force fetch failed, refresh title restored", t);
            }
        }

        private void setRefreshingTitle(boolean active) {
            if (actionBar != null) {
                actionBar.setTitle(getTitle());
                if (actionBar.menu != null && actionBar.menu.getItem(1002) != null) {
                    actionBar.menu.getItem(1002).setEnabled(!active);
                    actionBar.menu.getItem(1002).setAlpha(active ? 0.5f : 1f);
                }
            }
            com.quanta.core.QuantaLog.d("QuantaNative", active
                ? "[server] refresh title shown" : "[server] refresh title cleared");
        }

        @Override
        protected void onClick(UItem item, View view, int position, float x, float y) {
            clickSearchIfExpanded(item);
        }
    }

    public static class HooksPage extends QuantaNativeSettings {

        private final ArrayList<String> names = new ArrayList<String>();

        @Override
        public String getTitle() {
            return "Hooks";
        }

        private void loadNames() {
            names.clear();
            try {
                Object result = pythonCall("nativeHookNames");
                if (result != null) {
                    for (String name : String.valueOf(result).split("\n")) {
                        if (name.length() > 0 && !names.contains(name)) {
                            names.add(name);
                        }
                    }
                }
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaNativeSettings", "loadNames: caught Throwable", ignored);
            }
            java.util.Collections.sort(names);
        }

        @Override
        protected boolean fillSearchIfExpanded(ArrayList<UItem> items) {
            if (!searchExpanded) {
                return false;
            }
            loadNames();
            QuantaConfig.load(getParentActivity());
            String query = searchQueryText().trim();
            ArrayList<Integer> shown = new ArrayList<Integer>();
            if (query.isEmpty()) {
                for (int i = 0; i < names.size(); i++) {
                    shown.add(i);
                }
            } else {
                String[] queryWords = query.toLowerCase(Locale.ROOT).split(" ");
                for (int i = 0; i < names.size(); i++) {
                    String name = names.get(i);
                    if (highlightedTitle(name, " " + name.toLowerCase(Locale.ROOT), queryWords, false) != null) {
                        shown.add(i);
                    }
                }
                for (int i = 0; i < names.size(); i++) {
                    String name = names.get(i);
                    if (shown.contains(i)) {
                        continue;
                    }
                    if (highlightedTitle(name, " " + name.toLowerCase(Locale.ROOT), queryWords, true) != null) {
                        shown.add(i);
                    }
                }
            }
            if (shown.isEmpty()) {
                items.add(UItem.asShadow(QuantaStrings.getString(QuantaStrings.SEARCH_NO_RESULTS,
                    "No results found")));
                return true;
            }
            items.add(UItem.asShadow(shown.size() + " hooks"));
            for (int i = 0; i < shown.size(); i++) {
                int index = shown.get(i);
                String name = names.get(index);
                UItem item = UItem.asCheck(10000 + index, name);
                item.setChecked(!QuantaConfig.getBoolean(
                    "hook_disabled_" + name, false));
                item.setSearchable(this);
                items.add(item);
            }
            return true;
        }

        @Override
        protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
            if (fillSearchIfExpanded(items)) {
                return;
            }
            loadNames();
            QuantaConfig.load(getParentActivity());
            items.add(UItem.asShadow(names.size() + " hooks"));
            for (int i = 0; i < names.size(); i++) {
                String name = names.get(i);
                UItem item = UItem.asCheck(10000 + i, name);
                item.setChecked(!QuantaConfig.getBoolean(
                    "hook_disabled_" + name, false));
                item.setSearchable(this);
                items.add(item);
            }
        }

        @Override
        protected void onClick(UItem item, View view, int position, float x, float y) {
            if (clickSearchIfExpanded(item)) {
                return;
            }
            int index = item.id - 10000;
            if (index < 0 || index >= names.size()) {
                return;
            }
            final String key = "hook_disabled_" + names.get(index);
            toggleItem(item, view, new Consumer<Boolean>() {
                @Override
                public void accept(Boolean value) {
                    applyToggle(key, !value);
                }
            });
        }
    }
}
