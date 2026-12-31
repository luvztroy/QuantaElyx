package com.quanta.hooks;
import com.quanta.core.QuantaHookEngine.PhaseHook;
import com.quanta.core.QuantaHookEngine.Interceptor;
import com.quanta.core.QuantaHookEngine.Handle;
import com.quanta.core.QuantaHookEngine.Chain;

import com.quanta.appearance.QuantaHiddenFolders;
import com.quanta.appearance.badge.QuantaBackBadge;
import com.quanta.appearance.folders.ShareFolders;
import com.quanta.appearance.profile.QuantaMutualContact;
import com.quanta.chats.QuantaContextMenu;
import com.quanta.chats.QuantaSelectionMenu;
import com.quanta.chats.audio.QuantaAdaptiveAudio;
import com.quanta.chats.bookmarks.QuantaBookmarksHelper;
import com.quanta.chats.bookmarks.QuantaBookmarksPage;
import com.quanta.chats.confirmation.QuantaConfirmation;
import com.quanta.chats.forward.QuantaForwardButton;
import com.quanta.chats.forward.QuantaNoQuoteForward;
import com.quanta.chats.forward.QuantaShareAlert;
import com.quanta.chats.gif.QuantaGifMenu;
import com.quanta.chats.menu.QuantaMenuHelper;
import com.quanta.chats.menu.QuantaMenuInjector;
import com.quanta.chats.menu.QuantaMenuRegistry;
import com.quanta.chats.reactions.QuantaStarFilter;
import com.quanta.chats.sendpreview.QuantaEditFileName;
import com.quanta.chats.sleeptimer.QuantaSleepTimer;
import com.quanta.core.QuantaClient;
import com.quanta.core.QuantaConfig;
import com.quanta.core.QuantaDexLoader;
import com.quanta.core.QuantaHookEngine;
import com.quanta.core.QuantaLog;
import com.quanta.core.QuantaPerf;
import com.quanta.core.QuantaServerConfig;
import com.quanta.core.QuantaStrings;
import com.quanta.core.QuantaTelegram;
import com.quanta.general.account.QuantaAccountSwitcher;
import com.quanta.general.privacy.QuantaPrivacyPage;
import com.quanta.general.recent.QuantaRecentChats;
import com.quanta.others.QuantaCloud;
import com.quanta.others.QuantaDebug;
import com.quanta.others.QuantaPresets;
import com.quanta.others.plugins.QuantaPills;
import com.quanta.permissions.QuantaPermissionsPage;
import com.quanta.preview.QuantaPreviewLock;
import com.quanta.preview.QuantaPreviewSendButton;
import com.quanta.settings.QuantaNativeSettings;

import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.PorterDuff;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;


import org.json.JSONObject;
import org.telegram.ui.Components.UItem;

import java.io.File;
import java.lang.ref.WeakReference;
import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Member;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.io.BufferedReader;
import java.io.FileReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;


public class QuantaJavaHooks {

    private static final Set<String> registered = ConcurrentHashMap.newKeySet();
    private static volatile boolean pluginSearchFull;
    private static volatile Boolean bookmarksHelperReady;
    private static final Object clientObserverLock = new Object();

    private static class ClientObserver {
        final String name;
        final String label;
        Object observer;
        Object center;
        int[] events = new int[0];
        int generation;
        int account = Integer.MIN_VALUE;
        int pendingAccount = Integer.MIN_VALUE;
        boolean wanted;

        ClientObserver(String name, String label) {
            this.name = name;
            this.label = label;
        }
    }

    private static final ClientObserver accountClientObserver =
        new ClientObserver("configAccountSwitch", "account switch");
    private static final ClientObserver hiddenFolderClientObserver =
        new ClientObserver("hiddenFolderNotification", "hidden folders");
    private static final Set<View> hiddenFolderRoots =
        Collections.newSetFromMap(new WeakHashMap<View, Boolean>());
    private static volatile boolean hiddenTabsWereSame;
    private static final Map<String, Handle> unhooks =
        new ConcurrentHashMap<String, Handle>();
    private static final Map<Integer, Integer> menuItemHandles =
        new HashMap<Integer, Integer>();
    private static final Map<String, Method> methodCache =
        new ConcurrentHashMap<String, Method>();
    private static final Map<String, Field> fieldCache =
        new ConcurrentHashMap<String, Field>();
    private static final Set<String> methodMisses = ConcurrentHashMap.newKeySet();
    private static final Set<String> fieldMisses = ConcurrentHashMap.newKeySet();
    private static final Set<String> installPromptInFlight = ConcurrentHashMap.newKeySet();
    private static final Map<String, Object[]> pendingInstall = new ConcurrentHashMap<String, Object[]>();
    private static final WeakHashMap<View, Boolean> fabListenerViews = new WeakHashMap<View, Boolean>();
    private static final WeakHashMap<View, View.OnAttachStateChangeListener> fabAttachListeners =
        new WeakHashMap<View, View.OnAttachStateChangeListener>();
    private static final WeakHashMap<View, Boolean> starClearedViews = new WeakHashMap<View, Boolean>();
    private static final WeakHashMap<Object, Boolean> gotoAddedActivities = new WeakHashMap<Object, Boolean>();
    private static final WeakHashMap<Object, Boolean> shareFoldersProcessed = new WeakHashMap<Object, Boolean>();
    private static final WeakHashMap<Object, Boolean> selectAllAddedLayouts = new WeakHashMap<Object, Boolean>();
    private static final WeakHashMap<Object, Integer> selectAllCountTokens = new WeakHashMap<Object, Integer>();
    private static int selectAllCountToken;
    private static final WeakHashMap<Object, Boolean> selectAllAddedModes = new WeakHashMap<Object, Boolean>();
    private static final WeakHashMap<Object, List<?>> pinnedOriginalReactions = new WeakHashMap<Object, List<?>>();
    private static final WeakHashMap<Object, int[]> pinnedScrimSaved = new WeakHashMap<Object, int[]>();
    private static final WeakHashMap<Object, Boolean> pinnedApplied = new WeakHashMap<Object, Boolean>();

    private static volatile long pinnedCacheGeneration = -1;
    private static volatile boolean pinnedEnabledCache;
    private static volatile boolean pinnedChatsEnabledCache;
    private static volatile boolean pinnedChannelsEnabledCache;
    private static volatile boolean pinnedChatsEmptyCache = true;
    private static volatile boolean pinnedChannelsEmptyCache = true;
    private static volatile org.json.JSONArray pinnedChatsCache;
    private static volatile org.json.JSONArray pinnedChannelsCache;

    private static void refreshPinnedCache() {
        long generation = QuantaConfig.generation();
        if (generation == pinnedCacheGeneration) {
            return;
        }
        pinnedChatsEnabledCache = "true".equals(configString(
            "pinned_reactions_enabled_chats", "true"));
        pinnedChannelsEnabledCache = "true".equals(configString(
            "pinned_reactions_enabled_channels", "true"));
        pinnedEnabledCache = pinnedChatsEnabledCache
            || pinnedChannelsEnabledCache;
        pinnedChatsCache = pinnedData("pinned_reactions_chats");
        pinnedChannelsCache = pinnedData("pinned_reactions_channels");
        pinnedChatsEmptyCache = pinnedChatsCache.length() == 0;
        pinnedChannelsEmptyCache = pinnedChannelsCache.length() == 0;
        pinnedCacheGeneration = generation;
    }

    private static org.json.JSONArray pinnedData(String key) {
        try {
            String data = configString(key, "[]");
            return new org.json.JSONArray(data == null ? "[]" : data);
        } catch (Throwable t) {
            return new org.json.JSONArray();
        }
    }

    private static volatile long pinnedEmojiCacheGeneration = -1;
    private static volatile boolean pinnedEmojiEnabledCache;
    private static volatile boolean pinnedEmojiHideRecentCache;
    private static volatile ArrayList<String> pinnedEmojiCache =
        new ArrayList<String>();
    private static volatile ArrayList<String> pinnedEmojiMergedAnimated;
    private static volatile ArrayList<String> pinnedEmojiMergedPlain;
    private static volatile long pinnedEmojiMergedAnimatedGeneration = -1;
    private static volatile int pinnedEmojiMergedAnimatedRecentVersion = -1;
    private static volatile long pinnedEmojiMergedPlainGeneration = -1;
    private static volatile int pinnedEmojiMergedPlainRecentVersion = -1;
    private static volatile Field emojiAllowAnimatedField;
    private static volatile boolean emojiAllowAnimatedChecked;
    private static volatile Field emojiRecentVersionField;
    private static volatile boolean emojiRecentVersionChecked;

    private static void refreshPinnedEmojiCache() {
        long generation = QuantaConfig.generation();
        if (generation == pinnedEmojiCacheGeneration) {
            return;
        }
        loadConfig();
        boolean oldEnabled = pinnedEmojiEnabledCache;
        boolean oldHideRecent = pinnedEmojiHideRecentCache;
        ArrayList<String> oldPinned = pinnedEmojiCache;
        pinnedEmojiEnabledCache = QuantaConfig.getBoolean(
            "enable_pinned_emojis", false);
        pinnedEmojiHideRecentCache = QuantaConfig.getBoolean(
            "hide_recent_emojis", false);
        ArrayList<String> next = new ArrayList<String>();
        org.json.JSONArray data = pinnedData("pinned_emojis");
        for (int i = 0; i < data.length() && next.size() < 25; i++) {
            String value = data.optString(i, "");
            if (validPinnedEmoji(value) && !next.contains(value)) {
                next.add(value);
            }
        }
        pinnedEmojiCache = next;
        pinnedEmojiMergedAnimatedGeneration = -1;
        pinnedEmojiMergedPlainGeneration = -1;
        pinnedEmojiCacheGeneration = generation;
        if (oldEnabled != pinnedEmojiEnabledCache
                || oldHideRecent != pinnedEmojiHideRecentCache
                || !oldPinned.equals(next)) {
            bumpEmojiRecentVersion();
        }
        com.quanta.core.QuantaLog.i("QuantaHooks",
            "[pinned-emojis] cache refreshed enabled="
            + pinnedEmojiEnabledCache + " hideRecent="
            + pinnedEmojiHideRecentCache + " count=" + next.size());
    }

    private static boolean validPinnedEmoji(String value) {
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

    private static void bumpEmojiRecentVersion() {
        try {
            if (!emojiRecentVersionChecked) {
                emojiRecentVersionChecked = true;
                emojiRecentVersionField = Class.forName(
                    "org.telegram.messenger.Emoji")
                    .getField("recentEmojiVersion");
            }
            if (emojiRecentVersionField != null) {
                int next = emojiRecentVersionField.getInt(null) + 1;
                emojiRecentVersionField.setInt(null, next);
                com.quanta.core.QuantaLog.i("QuantaHooks",
                    "[pinned-emojis] recent version bumped value=" + next);
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.w("QuantaHooks",
                "[pinned-emojis] recent version bump failed cause=" + t);
        }
    }

    private static int emojiRecentVersion() {
        try {
            if (!emojiRecentVersionChecked) {
                emojiRecentVersionChecked = true;
                emojiRecentVersionField = Class.forName(
                    "org.telegram.messenger.Emoji")
                    .getField("recentEmojiVersion");
            }
            return emojiRecentVersionField == null ? -1
                : emojiRecentVersionField.getInt(null);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.w("QuantaHooks",
                "[pinned-emojis] recent version unavailable cause=" + t);
            return -1;
        }
    }

    private static ArrayList<String> pinnedEmojiMerged(Object emojiView,
            Object original) {
        refreshPinnedEmojiCache();
        if (!pinnedEmojiEnabledCache
                || pinnedEmojiCache.isEmpty()
                    && !pinnedEmojiHideRecentCache
                || !(original instanceof List)) {
            return null;
        }
        boolean allowAnimated = true;
        boolean allowAnimatedKnown = true;
        try {
            if (!emojiAllowAnimatedChecked) {
                emojiAllowAnimatedChecked = true;
                emojiAllowAnimatedField = emojiView.getClass()
                    .getDeclaredField("allowAnimatedEmoji");
                emojiAllowAnimatedField.setAccessible(true);
            }
            if (emojiAllowAnimatedField != null) {
                allowAnimated = emojiAllowAnimatedField.getBoolean(emojiView);
            } else {
                allowAnimatedKnown = false;
            }
        } catch (Throwable t) {
            allowAnimatedKnown = false;
            com.quanta.core.QuantaLog.w("QuantaHooks",
                "[pinned-emojis] allowAnimated unavailable cause=" + t);
        }
        long generation = pinnedEmojiCacheGeneration;
        int recentVersion = emojiRecentVersion();
        ArrayList<String> cached = allowAnimated
            ? pinnedEmojiMergedAnimated : pinnedEmojiMergedPlain;
        if (allowAnimatedKnown && recentVersion >= 0 && cached != null
                && generation == (allowAnimated
                    ? pinnedEmojiMergedAnimatedGeneration
                    : pinnedEmojiMergedPlainGeneration)
                && recentVersion == (allowAnimated
                    ? pinnedEmojiMergedAnimatedRecentVersion
                    : pinnedEmojiMergedPlainRecentVersion)) {
            return cached;
        }
        ArrayList<String> merged = new ArrayList<String>();
        for (String value : pinnedEmojiCache) {
            if (allowAnimated || !value.startsWith("animated_")) {
                merged.add(value);
            }
        }
        if (!pinnedEmojiHideRecentCache) {
            for (Object value : (List<?>) original) {
                if (value instanceof String
                        && !merged.contains(value)) {
                    merged.add((String) value);
                }
            }
        }
        if (!allowAnimatedKnown || recentVersion < 0) {
            com.quanta.core.QuantaLog.i("QuantaHooks",
                "[pinned-emojis] recent merged uncached pinned="
                + pinnedEmojiCache.size() + " shown=" + merged.size());
            return merged;
        }
        if (allowAnimated) {
            pinnedEmojiMergedAnimated = merged;
            pinnedEmojiMergedAnimatedGeneration = generation;
            pinnedEmojiMergedAnimatedRecentVersion = recentVersion;
        } else {
            pinnedEmojiMergedPlain = merged;
            pinnedEmojiMergedPlainGeneration = generation;
            pinnedEmojiMergedPlainRecentVersion = recentVersion;
        }
        com.quanta.core.QuantaLog.i("QuantaHooks",
            "[pinned-emojis] recent merged pinned="
            + pinnedEmojiCache.size() + " shown=" + merged.size()
            + " hideRecent=" + pinnedEmojiHideRecentCache
            + " allowAnimated=" + allowAnimated);
        return merged;
    }

    private static boolean pinnedScrimFlip(Object reactions) {
        try {
            if (reactions == null) {
                return false;
            }
            refreshPinnedCache();
            if (!pinnedEnabledCache
                    || pinnedChatsEmptyCache && pinnedChannelsEmptyCache) {
                return false;
            }
            Object typeValue = fieldValueOrNull(reactions, "type");
            if (typeValue instanceof Number
                && ((Number) typeValue).intValue() != 0) {
                return false;
            }
            if (pinnedChannel() ? pinnedChannelsEmptyCache
                    : pinnedChatsEmptyCache) {
                return false;
            }
            if (!Boolean.TRUE.equals(pinnedApplied.get(reactions))) {
                return false;
            }
            int[] saved = pinnedScrimSaved.get(reactions);
            if (saved != null) {
                saved[2]++;
                return true;
            }
            Object all = fieldValueOrNull(
                reactions, "allReactionsAvailable");
            Object expandable = fieldValueOrNull(
                reactions, "showExpandableReactions");
            pinnedScrimSaved.put(reactions, new int[]{
                Boolean.TRUE.equals(all) ? 1 : 0,
                Boolean.TRUE.equals(expandable) ? 1 : 0, 1});
            setFieldValue(reactions, "allReactionsAvailable",
                Boolean.FALSE);
            setFieldValue(reactions, "showExpandableReactions",
                Boolean.FALSE);
            return true;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks",
                "pinnedScrimFlip failed", t);
            return false;
        }
    }

    private static void pinnedScrimRestore(Object reactions) {
        try {
            int[] saved = reactions == null ? null
                : pinnedScrimSaved.get(reactions);
            if (saved == null || --saved[2] > 0) {
                return;
            }
            pinnedScrimSaved.remove(reactions);
            setFieldValue(reactions, "allReactionsAvailable",
                Boolean.valueOf(saved[0] != 0));
            setFieldValue(reactions, "showExpandableReactions",
                Boolean.valueOf(saved[1] != 0));
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks",
                "pinnedScrimRestore failed", t);
        }
    }
    private static final int selectAllId = 1000;
    private static long customSavedRedirectId;
    private static long lastSoundPlay;
    private static int iosSoundId;
    private static java.lang.ref.WeakReference<android.media.SoundPool>
        iosSoundPool;
    private static boolean fwdInchatBypass;
    private static final List<Object[]> fwdSavedStack = new ArrayList<Object[]>();
    private static final List<Object[]> fwdInchatSaved = new ArrayList<Object[]>();
    private static boolean sleepTimerInMenu;
    private static java.lang.ref.WeakReference<Object> sleepTimerAlert;
    private static volatile WeakReference<Object> lastForwardLayout;
    private static final int gotoMessageMenuId = 2047;
    private static final int rightDuration = 99901;
    private static Object lastMenuMessage;
    private static final long pasteHistoryTtlMs = 60L * 60L * 1000L;
    private static final int pasteHistoryMax = 5;
    private static final ArrayList<Object[]> pasteHistory =
        new ArrayList<Object[]>();
    private static ClipboardManager.OnPrimaryClipChangedListener pasteClipListener;
    private static long lastPasteClipboardSync;
    private static long lastClipboardTimestamp;
    private static volatile Object[] pasteMenuCache;
    private static volatile Object[] clipboardParseCache;
    private static final Map<String, Boolean> clipboardImageCache =
        new ConcurrentHashMap<String, Boolean>();
    private static final Object leaveNoCallback = new Object();
    private static final Map<Object, Object[]> leaveFoldersState =
        new WeakHashMap<Object, Object[]>();
    private static String nativeIconBase64;
    private static android.content.Context appContext;
    private static File filesDir;

    private static android.content.Context appContext() {
        if (appContext == null) {
            try {
                Class<?> loader = Class.forName("org.telegram.messenger.ApplicationLoader");
                appContext = (android.content.Context)
                    loader.getField("applicationContext").get(null);
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaJavaHooks", "appContext: caught Throwable", ignored);
            }
        }
        return appContext;
    }

    private static File filesDir() {
        if (filesDir == null) {
            try {
                Class<?> loader = Class.forName("org.telegram.messenger.ApplicationLoader");
                filesDir = (File) loader.getMethod("getFilesDirFixed").invoke(null);
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaJavaHooks", "filesDir: caught Throwable", ignored);
            }
        }
        return filesDir;
    }

    private static void loadConfig() {
        if (!QuantaConfig.ready()) {
            QuantaConfig.load(appContext());
        }
    }

    public static void initPerfLog() {
        loadConfig();
        com.quanta.core.QuantaPerf.setEnabled(
            QuantaConfig.getBoolean("perf_log", false));
    }

    private static final String[] FLAG_KEYS = {
        "always_show_download_manager", "always_visible_schedule_button", "confirm_ayugram_deeplinks", "confirm_deeplinks", "confirm_external_links", "confirm_forward", "confirm_join_chat", "confirm_voice", "custom_privacy",
        "disable_article_viewer_swipe", "disable_auto_web_login", "disable_emoji_suggestions", "disable_link_preview", "disable_topics_swipe", "dont_auto_play_enabled", "enable_account_switcher", "enable_adaptive_audio_length", "enable_bookmark_chat",
        "enable_contact_status_in_profile", "enable_copy_paste_document", "enable_custom_saved_messages", "enable_delete_with_duration", "enable_edit_file_name", "enable_forward_button_modes", "enable_gif_spoiler", "enable_goto_message", "enable_join_request_direct_profile",
        "enable_message_preview_enhancement", "enable_music_speed_control", "enable_no_quote_forward", "enable_non_clickable_preview", "enable_remove_from_feed", "enable_reply_private_chat", "enable_search_by_user_id", "enable_select_all_dialogs", "enable_select_all_media",
        "enable_sender_select_enhancement", "enable_share_sheet_folders", "enable_sleep_timer", "enable_unify_username_behavior", "expand_collapsed_quotes", "hide_birthday_alert", "hide_bot_button", "hide_bot_open", "hide_phone_number",
        "hide_star_reaction", "hide_via_bot", "prevent_swipe_while_editing", "prevent_swipe_while_typing", "prevent_webapp_swipe_down", "recent_chats_fragment", "remove_from_folders_on_leave", "remove_https_from_links", "send_comments_after_forward",
        "separate_photos_videos", "separate_voice_video_messages", "star_reaction_hide_cells", "star_reaction_hide_menu", "unread_badge_on_back_button", "dont_auto_play_next_voice", "dont_auto_play_next_video", "marquee_rows"};
    private static volatile long flagMask, cacheGeneration = -1;
    private static volatile int notificationSound = 1, inChatVibration;
    private static volatile int starLocation;
    private static volatile String forwardBehaviour = "default";
    private static volatile String forwardMode = "forward";

    private static void refreshCaches() {
        long generation = QuantaConfig.generation();
        if (generation == cacheGeneration) return;
        synchronized (hookIds) {
            if (generation == cacheGeneration) return;
            loadConfig();
            long mask = 0;
            for (int i = 0; i < FLAG_KEYS.length; i++) {
                if (QuantaConfig.getBoolean(FLAG_KEYS[i], i == 61)) mask |= 1L << i;
            }
            flagMask = mask;
            notificationSound = QuantaConfig.getInt("notification_sound", 1);
            inChatVibration = QuantaConfig.getInt("in_chat_vibration", 0);
            starLocation = QuantaConfig.getInt("star_reaction_hide_location", 0);
            int behaviour = QuantaConfig.getInt("forward_sheet_behaviour", 0);
            forwardBehaviour = behaviour == 1 ? "classic"
                : behaviour == 2 ? "share_alert" : "default";
            forwardMode = "no_quote".equals(QuantaConfig.getString(
                "forward_button_mode", "forward")) ? "no_quote" : "forward";
            long[] disabled = new long[Math.max(4, (hookIds.size() + 63) / 64)];
            for (Map.Entry<String, Integer> entry : hookIds.entrySet()) {
                boolean off = QuantaConfig.getBoolean(
                    "hook_disabled_" + entry.getKey(), false);
                for (Map.Entry<String, String> alias
                        : hookAliases.entrySet()) {
                    if (!off && alias.getValue().equals(entry.getKey())) {
                        off = QuantaConfig.getBoolean(
                            "hook_disabled_" + alias.getKey(), false);
                    }
                }
                if (off) {
                    int id = entry.getValue().intValue();
                    disabled[id >>> 6] |= 1L << (id & 63);
                }
            }
            hookDisabledMask = disabled; cacheGeneration = QuantaConfig.generation();
        }
    }

    public static boolean gated(int index) {
        if (QuantaConfig.generation() != cacheGeneration) refreshCaches();
        return (flagMask & (1L << index)) != 0;
    }

    public static boolean gated(String key) {
        for (int i = 0; i < FLAG_KEYS.length; i++) {
            if (FLAG_KEYS[i].equals(key)) return gated(i);
        }
        loadConfig();
        return QuantaConfig.getBoolean(key, false);
    }

    private static int configInt(String key, int fallback) {
        loadConfig();
        return QuantaConfig.getInt(key, fallback);
    }

    private static boolean gatedInt(String key) {
        return configInt(key, 0) != 0;
    }

    public static boolean featureEnabled(String key) {
        if ("marquee_rows".equals(key)) {
            return gated(61);
        }
        if ("fab_action_selector".equals(key)) {
            return gatedInt(key);
        }
        if ("forward_sheet_behaviour".equals(key)
                || "notification_sound".equals(key)
                || "in_chat_vibration".equals(key)) {
            refreshCaches();
            return "forward_sheet_behaviour".equals(key)
                ? !"default".equals(forwardBehaviour)
                : "notification_sound".equals(key)
                    ? notificationSound != 1 : inChatVibration != 0;
        }
        if ("selection_menu_order".equals(key)
                || "selection_menu_hidden".equals(key)) {
            loadConfig();
            return com.quanta.chats.QuantaSelectionMenu.modified();
        }
        if ("context_menu_order".equals(key)
                || "context_menu_bar".equals(key)) {
            loadConfig();
            return com.quanta.chats.QuantaContextMenu.modified();
        }
        if ("enable_pinned_emojis".equals(key)
                || "hide_recent_emojis".equals(key)
                || "pinned_emojis".equals(key)) {
            refreshPinnedEmojiCache();
            return pinnedEmojiEnabledCache
                && (!pinnedEmojiCache.isEmpty()
                    || pinnedEmojiHideRecentCache);
        }
        if ("pinned_reactions_enabled_chats".equals(key)
                || "pinned_reactions_enabled_channels".equals(key)
                || "pinned_reactions_chats".equals(key)
                || "pinned_reactions_channels".equals(key)) {
            refreshPinnedCache();
            return pinnedChatsEnabledCache && !pinnedChatsEmptyCache
                || pinnedChannelsEnabledCache
                    && !pinnedChannelsEmptyCache;
        }
        return gated(key);
    }

    private static final java.util.concurrent.atomic.AtomicReferenceArray<Object[]>
        methodSlots =
            new java.util.concurrent.atomic.AtomicReferenceArray<Object[]>(16);
    private static final java.util.concurrent.atomic.AtomicReferenceArray<Object[]>
        fieldSlots =
            new java.util.concurrent.atomic.AtomicReferenceArray<Object[]>(16);

    private static int slotIndex(Class<?> cls, String name, int argCount) {
        return (System.identityHashCode(cls) ^ name.hashCode() ^ argCount)
            & 15;
    }

    private static Method findMethod(Class<?> cls, String methodName, int argCount) {
        int slot = slotIndex(cls, methodName, argCount);
        Object[] entry = methodSlots.get(slot);
        if (entry != null && entry[0] == cls
                && methodName.equals(entry[1])
                && ((Integer) entry[2]).intValue() == argCount) {
            return (Method) entry[3];
        }
        String key = cls.getName() + "#" + methodName + "#" + argCount;
        Method cached = methodCache.get(key);
        if (cached != null || methodMisses.contains(key)) {
            methodSlots.set(slot, new Object[]{cls, methodName,
                Integer.valueOf(argCount), cached});
            return cached;
        }
        for (Class<?> c = cls; c != null; c = c.getSuperclass()) {
            for (Method m : c.getDeclaredMethods()) {
                if (m.getName().equals(methodName) && m.getParameterTypes().length == argCount
                        && !Modifier.isAbstract(m.getModifiers())) {
                    m.setAccessible(true);
                    methodCache.put(key, m);
                    methodSlots.set(slot, new Object[]{cls, methodName,
                        Integer.valueOf(argCount), m});
                    return m;
                }
            }
        }
        methodMisses.add(key);
        methodSlots.set(slot, new Object[]{cls, methodName,
            Integer.valueOf(argCount), null});
        return null;
    }

    private static Field resolveField(Class<?> cls, String name)
            throws Exception {
        Object[] entry = fieldSlots.get(slotIndex(cls, name, 0));
        if (entry != null && entry[0] == cls && name.equals(entry[1])) {
            if (entry[2] == null) throw new NoSuchFieldException(name);
            return (Field) entry[2];
        }
        String key = cls.getName() + "#" + name;
        Field cached = fieldCache.get(key);
        if (cached != null) {
            fieldSlots.set(slotIndex(cls, name, 0),
                new Object[]{cls, name, cached});
            return cached;
        }
        if (fieldMisses.contains(key)) throw new NoSuchFieldException(name);
        for (Class<?> c = cls; c != null; c = c.getSuperclass()) {
            try {
                Field field = c.getDeclaredField(name);
                field.setAccessible(true);
                fieldCache.put(key, field);
                fieldSlots.set(slotIndex(cls, name, 0),
                    new Object[]{cls, name, field});
                return field;
            } catch (NoSuchFieldException ignored) {
            }
        }
        fieldMisses.add(key);
        fieldSlots.set(slotIndex(cls, name, 0),
            new Object[]{cls, name, null});
        throw new NoSuchFieldException(name);
    }

    private static Object fieldValue(Object target, String name) throws Exception {
        return resolveField(target.getClass(), name).get(target);
    }

    private static boolean booleanField(Object target, String name) throws Exception {
        Object value = fieldValue(target, name);
        return value instanceof Boolean && ((Boolean) value).booleanValue();
    }

    private static boolean callBoolean(Object target, String methodName) throws Exception {
        Method method = findMethod(target.getClass(), methodName, 0);
        return method != null && Boolean.TRUE.equals(method.invoke(target));
    }

    public static synchronized String[] hookNames() {
        java.util.ArrayList<String> names =
            new java.util.ArrayList<String>(registered);
        Collections.sort(names);
        return names.toArray(new String[0]);
    }

    public static class Param {
        public Member method;
        public Object thisObject;
        public Object[] args;
        Object result; Throwable throwable; boolean resultSet;

        Param(Member m, Object t, Object[] a) {
            method = m; thisObject = t; args = a;
        }
        public Object getResult() { return result; }
        public void setResult(Object v) {
            result = v; resultSet = true; throwable = null;
        }
        public Throwable getThrowable() { return throwable; }
        public boolean hasThrowable() { return throwable != null; }
        public void setThrowable(Throwable v) {
            throwable = v; result = null; resultSet = false;
        }
    }

    public static abstract class Hook {
        final int priority;
        boolean hasBefore, hasAfter;
        Hook() { priority = 50; }
        Hook(int priority) { this.priority = priority; }
        protected void beforeHookedMethod(Param param) throws Throwable {}
        protected void afterHookedMethod(Param param) throws Throwable {}
    }

    private static final Map<String, Integer> hookIds =
        new ConcurrentHashMap<String, Integer>();
    private static volatile long[] hookDisabledMask = new long[4];

    private static int hookId(String name) {
        Integer id = hookIds.get(name);
        if (id != null) return id.intValue();
        synchronized (hookIds) {
            id = hookIds.get(name);
            if (id == null) {
                id = Integer.valueOf(hookIds.size());
                hookIds.put(name, id);
                cacheGeneration = -1;
            }
            return id.intValue();
        }
    }

    private static final Map<String, String> hookAliases =
        new HashMap<String, String>();
    static {
        hookAliases.put("mutualContactBind", "profileBind"); hookAliases.put("unifyUsernameBind", "profileBind");
        hookAliases.put("botButtonResume", "chatResume"); hookAliases.put("unreadBadgeResume", "chatResume");
        hookAliases.put("recentChatsChatResume", "chatResume"); hookAliases.put("gotoCreateView", "chatCreateView");
        hookAliases.put("joinConfirm", "chatCreateView"); hookAliases.put("bookmarkCreateView", "chatCreateView");
        hookAliases.put("hiddenFolderResume", "dialogsResume"); hookAliases.put("recentChatsMenu", "itemOptionsShow");
        hookAliases.put("sleepTimerOptions", "itemOptionsShow");
    }

    public static String hookAlias(String name) {
        String canonical = hookAliases.get(name);
        return canonical == null ? name : canonical;
    }

    public static boolean hookDisabled(String name) {
        return hookOff(hookId(hookAlias(name))); }

    private static boolean overridesHookPhase(Hook hook, String phase) {
        for (Class<?> cls = hook.getClass(); cls != null && cls != Hook.class;
                cls = cls.getSuperclass()) {
            try {
                cls.getDeclaredMethod(phase, Param.class);
                return true;
            } catch (NoSuchMethodException ignored) {
            }
        }
        return false;
    }

    private static boolean hookOff(int id) {
        refreshCaches();
        long[] mask = hookDisabledMask;
        return id < mask.length * 64
            && (mask[id >>> 6] & (1L << (id & 63))) != 0;
    }

    private static void phase(String name, Hook hook, Param param,
            boolean before) {
        long start = com.quanta.core.QuantaPerf.enabled
            ? System.nanoTime() : 0L;
        try {
            if (before) hook.beforeHookedMethod(param);
            else hook.afterHookedMethod(param);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaHooks",
                (before ? "before" : "after") + " failed " + name, t);
        } finally {
            if (start != 0L) {
                com.quanta.core.QuantaPerf.record(name,
                    System.nanoTime() - start);
            }
        }
    }

    private static void syncPhase(Param param,
            QuantaHookEngine.Param phase) {
        phase.args = param.args;
        phase.result = param.result;
        phase.throwable = param.throwable;
        phase.resultSet = param.resultSet;
    }

    private static PhaseHook phaseHook(final String name, final int id,
            final long[] fires, final Hook hook) {
        return new PhaseHook() {
            public void before(QuantaHookEngine.Param phase) {
                if (hookOff(id)) return;
                fires[0]++;
                Param param = new Param(phase.method, phase.thisObject,
                    phase.args);
                phase.attachment = param;
                if (hook.hasBefore) phase(name, hook, param, true);
                syncPhase(param, phase);
            }

            public void after(QuantaHookEngine.Param phase) {
                if (!(phase.attachment instanceof Param)) return;
                Param param = (Param) phase.attachment;
                param.result = phase.result;
                param.throwable = phase.throwable;
                param.resultSet = true;
                if (hook.hasAfter) phase(name, hook, param, false);
                syncPhase(param, phase);
            }
        };
    }

    private static Object runRaw(String name, int id, long[] fires,
            Chain chain, Interceptor body) throws Throwable {
        if (hookOff(id)) return chain.proceed();
        fires[0]++;
        if (!com.quanta.core.QuantaPerf.enabled) {
            return body.intercept(chain);
        }
        long start = System.nanoTime();
        try {
            return body.intercept(chain);
        } finally {
            com.quanta.core.QuantaPerf.record(name,
                System.nanoTime() - start);
        }
    }

    private static synchronized boolean hookHandle(String name,
            Handle handle) {
        Handle previous = unhooks.put(name, handle);
        if (previous != null && previous != handle) {
            try {
                previous.unhook();
                com.quanta.core.QuantaLog.i("QuantaHooks",
                    "[hooks] duplicate handle unhooked name=" + name);
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaHooks",
                    "[hooks] duplicate unhook failed name=" + name, t);
            }
        }
        registered.add(name);
        return true;
    }

    private static synchronized boolean hookMember(String name,
            Member target, Hook hook) {
        hook.hasBefore = overridesHookPhase(hook, "beforeHookedMethod");
        hook.hasAfter = overridesHookPhase(hook, "afterHookedMethod");
        final int id = hookId(name);
        final long[] fires = com.quanta.core.QuantaDexLoader.hookFireCounter(name);
        if (registered.contains(name)) return true;
        if (hookDisabled(name)) return false;
        try {
            return hookHandle(name, QuantaHookEngine.hookPhases(name,
                target, hook.priority, phaseHook(name, id, fires, hook)));
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaHooks",
                "register failed " + name, t);
            return false;
        }
    }

    private static synchronized boolean hookMemberRaw(String name,
            Member target, int priority, Interceptor body) {
        final int id = hookId(name);
        final long[] fires = com.quanta.core.QuantaDexLoader.hookFireCounter(name);
        return hookMemberRaw(name, target, priority,
            chain -> runRaw(name, id, fires, chain, body), true);
    }

    private static synchronized boolean hookMemberRaw(String name,
            Member target, int priority, Interceptor body, boolean wrap) {
        if (registered.contains(name)) return true;
        if (hookDisabled(name)) return false;
        try {
            return hookHandle(name, QuantaHookEngine.hook(name, target,
                priority, body));
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaHooks",
                "register failed " + name, t);
            return false;
        }
    }

    private interface NotificationCallback {
        void onNotification(int generation, int account, Object[] args);
    }

    private static Object notificationObserver(final ClientObserver state,
            final int generation, final NotificationCallback callback)
            throws Exception {
        Class<?> delegate = Class.forName(
            "org.telegram.messenger.NotificationCenter$NotificationCenterDelegate");
        return Proxy.newProxyInstance(delegate.getClassLoader(),
            new Class<?>[]{delegate}, new InvocationHandler() {
                @Override
                public Object invoke(Object proxy, Method method, Object[] args) {
                    Object objectResult = QuantaClient.proxyObjectMethod(
                        proxy, method, args);
                    if (objectResult != QuantaClient.proxyUnhandled) {
                        return objectResult;
                    }
                    if ("didReceivedNotification".equals(method.getName())
                            && args != null && args.length >= 3
                            && args[0] instanceof Number
                            && args[1] instanceof Number) {
                        synchronized (clientObserverLock) {
                            if (generation != state.generation) {
                                return QuantaClient.proxyDefault(method);
                            }
                        }
                        try {
                            callback.onNotification(generation,
                                ((Number) args[1]).intValue(),
                                args[2] instanceof Object[]
                                    ? (Object[]) args[2] : new Object[0]);
                        } catch (Throwable t) {
                            com.quanta.core.QuantaLog.e("QuantaHooks",
                                state.label + " observer failed", t);
                        }
                    }
                    return QuantaClient.proxyDefault(method);
                }
            });
    }

    private static boolean registerClientObserver(final ClientObserver state,
            final int account, final String[] eventNames,
            final NotificationCallback callback) {
        if (state == hiddenFolderClientObserver && hookDisabled(state.name)) {
            synchronized (clientObserverLock) {
                state.wanted = false;
            }
            com.quanta.core.QuantaLog.i("QuantaHooks",
                "[client-api] " + state.label + " observer skipped disabled");
            return false;
        }
        final int generation;
        synchronized (clientObserverLock) {
            state.wanted = true;
            if (state.observer != null && state.account == account) {
                return true;
            }
            if (state.pendingAccount == account) return true;
            generation = ++state.generation;
            if (Looper.myLooper() != Looper.getMainLooper()) {
                state.pendingAccount = account;
                boolean ok = QuantaClient.post(new Runnable() {
                    @Override public void run() {
                        synchronized (clientObserverLock) {
                            if (state.pendingAccount == account) {
                                state.pendingAccount = Integer.MIN_VALUE;
                            }
                            if (generation != state.generation
                                    || !state.wanted) {
                                com.quanta.core.QuantaLog.i("QuantaHooks",
                                    "[client-api] " + state.label
                                        + " observer stale register skipped");
                                return;
                            }
                        }
                        registerClientObserver(state, account, eventNames,
                            callback);
                    }
                });
                if (!ok) state.pendingAccount = Integer.MIN_VALUE;
                com.quanta.core.QuantaLog.i("QuantaHooks",
                    "[client-api] " + state.label
                        + " observer register posted main account=" + account
                        + " ok=" + ok);
                return ok;
            }
        }
        Object oldObserver;
        Object oldCenter;
        int[] oldEvents;
        synchronized (clientObserverLock) {
            oldObserver = state.observer;
            oldCenter = state.center;
            oldEvents = state.events;
            state.observer = null;
            state.center = null;
            state.events = new int[0];
            state.account = Integer.MIN_VALUE;
        }
        if (oldObserver != null) {
            for (int event : oldEvents) {
                QuantaClient.removeObserverMain(oldCenter, oldObserver, event,
                    state.label);
            }
        }
        Object observer = null;
        Object center = null;
        int[] events = new int[eventNames.length];
        int added = 0;
        try {
            Class<?> centerClass = Class.forName(
                "org.telegram.messenger.NotificationCenter");
            center = account < 0
                ? centerClass.getMethod("getGlobalInstance").invoke(null)
                : centerClass.getMethod("getInstance", int.class).invoke(null,
                    Integer.valueOf(account));
            for (int i = 0; i < eventNames.length; i++) {
                events[i] = centerClass.getField(eventNames[i]).getInt(null);
            }
            observer = notificationObserver(state, generation, callback);
            synchronized (clientObserverLock) {
                if (generation != state.generation || !state.wanted) {
                    com.quanta.core.QuantaLog.i("QuantaHooks",
                        "[client-api] " + state.label
                            + " observer stale register skipped");
                    return false;
                }
                state.observer = observer;
                state.center = center;
                state.events = events;
                state.account = account;
            }
            Class<?> delegate = Class.forName(
                "org.telegram.messenger.NotificationCenter$NotificationCenterDelegate");
            Method add = center.getClass().getMethod("addObserver", delegate,
                int.class);
            for (int event : events) {
                add.invoke(center, observer, Integer.valueOf(event));
                added++;
            }
            registered.add(state.name);
            com.quanta.core.QuantaLog.i("QuantaHooks",
                "[client-api] " + state.label + " observer registered account="
                    + account);
            return true;
        } catch (Throwable t) {
            for (int i = 0; i < added; i++) {
                QuantaClient.removeObserverMain(center, observer, events[i],
                    state.label);
            }
            synchronized (clientObserverLock) {
                if (generation == state.generation
                        && state.observer == observer) {
                    state.observer = null;
                    state.center = null;
                    state.events = new int[0];
                    state.account = Integer.MIN_VALUE;
                }
            }
            registered.remove(state.name);
            com.quanta.core.QuantaLog.e("QuantaHooks",
                "[client-api] " + state.label
                    + " observer register failed account=" + account, t);
            return false;
        }
    }

    private static boolean unregisterClientObserver(ClientObserver state) {
        Object observer;
        Object center;
        int[] events;
        synchronized (clientObserverLock) {
            state.generation++;
            state.pendingAccount = Integer.MIN_VALUE;
            state.wanted = false;
            observer = state.observer;
            center = state.center;
            events = state.events;
            state.observer = null;
            state.center = null;
            state.events = new int[0];
            state.account = Integer.MIN_VALUE;
        }
        registered.remove(state.name);
        if (observer == null) return false;
        for (int event : events) {
            QuantaClient.removeObserverMain(center, observer, event,
                state.label);
        }
        com.quanta.core.QuantaLog.i("QuantaHooks",
            "[client-api] " + state.label + " observer removed");
        return true;
    }

    private static void trackHiddenFolderRoot(Object root) {
        if (root instanceof View) {
            synchronized (hiddenFolderRoots) {
                hiddenFolderRoots.add((View) root);
            }
        }
    }

    private static void rearmHiddenFolderObserver(int account) {
        synchronized (clientObserverLock) {
            if (!hiddenFolderClientObserver.wanted
                    || hiddenFolderClientObserver.account == account
                    || hiddenFolderClientObserver.pendingAccount == account) {
                return;
            }
        }
        registerHiddenFolderObserver(account);
    }

    private static boolean registerAccountObserver() {
        return registerClientObserver(accountClientObserver, -1,
            new String[]{"activeAccountChanged"}, new NotificationCallback() {
                @Override
                public void onNotification(final int generation, int account,
                        Object[] args) {
                    final int current = args.length > 0
                            && args[0] instanceof Number
                        ? ((Number) args[0]).intValue() : account;
                    com.quanta.core.QuantaLog.i("QuantaHooks",
                        "[client-api] account switch observer account="
                            + current);
                    rearmHiddenFolderObserver(current);
                    QuantaHookSetup.reconcileConditional(
                        "registerHiddenFolders");
                    if (hookDisabled("configAccountSwitch")) {
                        com.quanta.core.QuantaLog.i("QuantaHooks",
                            "[client-api] account switch refresh skipped disabled");
                        return;
                    }
                    QuantaClient.post(new Runnable() {
                        @Override public void run() {
                            synchronized (clientObserverLock) {
                                if (generation
                                        != accountClientObserver.generation) {
                                    return;
                                }
                            }
                            try {
                                com.quanta.core.QuantaDexLoader.extrasCall(
                                    "com.quanta.others.QuantaCloud",
                                    "accountSwitched", new Class<?>[0]);
                                hidePhoneUserIds.clear();
                                synchronized (botOpenOriginal) {
                                    botOpenApplied.clear();
                                }
                                com.quanta.core.QuantaLog.i("QuantaHooks",
                                    "[hidebotopen] account switch, bot open gate re-arms");
                                QuantaServerConfig.refreshNow();
                                com.quanta.core.QuantaDexLoader.extrasCall(
                                    "com.quanta.others.QuantaDebug",
                                    "reloadSettings", new Class<?>[0]);
                                QuantaHiddenFolders.requestRebuild(
                                    "accountSwitch");
                                com.quanta.core.QuantaLog.i("QuantaHooks",
                                    "[client-api] account switch refresh done account="
                                        + current);
                            } catch (Throwable t) {
                                com.quanta.core.QuantaLog.e("QuantaHooks",
                                    "account switch refresh failed", t);
                            }
                        }
                    });
                }
            });
    }

    private static boolean registerHiddenFolderObserver(int account) {
        return registerClientObserver(hiddenFolderClientObserver, account,
            new String[]{"dialogFiltersUpdated", "filterSettingsUpdated"},
            new NotificationCallback() {
                @Override
                public void onNotification(final int generation,
                        int eventAccount, Object[] args) {
                    if (hookDisabled("hiddenFolderNotification")) return;
                    final ArrayList<View> roots;
                    synchronized (hiddenFolderRoots) {
                        roots = new ArrayList<View>(hiddenFolderRoots);
                    }
                    com.quanta.core.QuantaLog.i("QuantaHooks",
                        "[client-api] hidden folder notification account="
                            + eventAccount + " roots=" + roots.size());
                    if (roots.isEmpty()) return;
                    QuantaClient.postDelayed(new Runnable() {
                        @Override public void run() {
                            synchronized (clientObserverLock) {
                                if (generation
                                        != hiddenFolderClientObserver.generation) {
                                    return;
                                }
                            }
                            for (View root : roots) {
                                if (root != null) {
                                    QuantaHiddenFolders
                                        .applyExternalBarVisibility(root,
                                            "notification");
                                }
                            }
                        }
                    }, 32);
                }
            });
    }

    public static void unregisterClientObservers() {
        unregisterClientObserver(accountClientObserver);
        unregisterClientObserver(hiddenFolderClientObserver);
        synchronized (hiddenFolderRoots) {
            hiddenFolderRoots.clear();
        }
    }

    public static synchronized boolean unhook(String name) {
        if ("pluginSearchSentinel".equals(name)) {
            pluginSearchFull = false;
            for (String full : new String[]{"pluginSearchCreateView",
                    "pluginSearchFill", "pluginCardBind", "pluginSearchDestroy",
                    "pluginSearchBack", "pluginSearchSwipeBack",
                    "pluginSearchCanSlide", "pluginSearchInsets"}) {
                unhook(full);
            }
        }
        if ("configAccountSwitch".equals(name)) {
            registered.remove(name);
            boolean kept;
            synchronized (clientObserverLock) {
                kept = accountClientObserver.observer != null
                    || accountClientObserver.pendingAccount != Integer.MIN_VALUE;
            }
            com.quanta.core.QuantaLog.i("QuantaHooks",
                "[client-api] account observer kept for hidden folder rearm="
                    + kept + " refresh disabled");
            return kept;
        }
        if ("hiddenFolderNotification".equals(name)) {
            return unregisterClientObserver(hiddenFolderClientObserver);
        }
        Handle handle = unhooks.get(name);
        if (handle == null) {
            registered.remove(name);
            return false;
        }
        try {
            handle.unhook();
            unhooks.remove(name);
            registered.remove(name);
            return true;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaHooks", "unhook failed " + name
                + " retained for retry", t);
            return false;
        }
    }

    public static synchronized int unhookAll() {
        pluginSearchFull = false;
        marqueeOwner = null; marqueeKindValue = 0;
        unregisterClientObservers();
        int count = 0;
        for (String name : new ArrayList<String>(unhooks.keySet())) {
            if (unhook(name)) {
                count++;
            }
        }
        lastMenuMessage = null;
        synchronized (pasteHistory) {
            pasteHistory.clear();
        }
        if (pasteClipListener != null && appContext() != null) {
            ClipboardManager clipboard = (ClipboardManager) appContext()
                .getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard != null) {
                clipboard.removePrimaryClipChangedListener(pasteClipListener);
            }
            pasteClipListener = null;
        }
        lastStarCleared = null;
        restoreBotOpenCells();
        QuantaBotButtonHook.restoreBotButtons();
        synchronized (fabAttachListeners) {
            int removed = 0;
            for (java.util.Map.Entry<View, View.OnAttachStateChangeListener> entry
                    : new ArrayList<java.util.Map.Entry<View, View.OnAttachStateChangeListener>>(
                        fabAttachListeners.entrySet())) {
                try {
                    entry.getKey().removeOnAttachStateChangeListener(entry.getValue());
                    removed++;
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.e("QuantaJavaHooks",
                        "[memory] fab attach listener remove failed", t);
                }
            }
            fabAttachListeners.clear();
            com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                "[memory] fab attach listeners removed=" + removed);
        }
        synchronized (fabListenerViews) { fabListenerViews.clear(); }
        synchronized (selectAllAddedLayouts) { selectAllAddedLayouts.clear(); }
        synchronized (selectAllCountTokens) {
            int cancelled = selectAllCountTokens.size();
            for (Object layout : selectAllCountTokens.keySet()) {
                setSelectAllRollCancel(layout, false);
            }
            selectAllCountTokens.clear();
            com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                "[select-all] count animation cancelled unload=" + cancelled);
        }
        synchronized (selectAllAddedModes) { selectAllAddedModes.clear(); }
        synchronized (starClearedViews) { starClearedViews.clear(); }
        synchronized (gotoAddedActivities) { gotoAddedActivities.clear(); }
        synchronized (shareFoldersProcessed) { shareFoldersProcessed.clear(); }
        synchronized (quoteDefaulted) { quoteDefaulted.clear(); }
        synchronized (pinnedOriginalReactions) { pinnedOriginalReactions.clear(); }
        synchronized (pinnedScrimSaved) { pinnedScrimSaved.clear(); }
        synchronized (botOpenOriginal) { botOpenOriginal.clear(); }
        synchronized (botOpenApplied) { botOpenApplied.clear(); }
        botOpenAllowField = null;
        botOpenBuildLayout = null;
        botOpenTextField = null;
        botOpenTextCtor = null;
        botOpenUpdateHelper = null;
        botOpenSizeHash = null;
        pendingInstall.clear();
        installPromptInFlight.clear();
        menuItemHandles.clear();
        aliasesReady = false;
        aliasesRegistering = false;
        aliasesLastAttempt = 0;
        forwardAppliedSig = null;
        forwardClickProxyCache = null;
        forwardLongProxyCache = null;
        pasteMenuCache = null;
        clipboardParseCache = null;
        clipboardImageCache.clear();
        synchronized (marqueePending) { marqueePending.clear(); }
        fwdSavedStack.clear();
        fwdInchatSaved.clear();
        com.quanta.core.QuantaLog.i("QuantaHooks",
            "[memory] hook teardown remaining=" + registered.size());
        return count;
    }

    public static void setMenuItemEnabled(int optionId, boolean enabled) {
        Integer handle = menuItemHandles.get(Integer.valueOf(optionId));
        if (handle != null) {
            QuantaMenuRegistry.setEnabled(handle.intValue(), enabled);
        }
    }

    private static boolean skipAbsentExteraHook(String name, String className, Throwable t) {
        String pkg = appContext() == null ? "" : appContext().getPackageName();
        boolean ayu = "com.radolyn.ayugram".equals(pkg) || "org.telegram.messenger".equals(pkg)
            || "org.telegram.messenger.web".equals(pkg);
        if ((!ayu && !"documentIcon".equals(name))
                || !className.startsWith("com.exteragram.")
                || !(t instanceof ClassNotFoundException || t instanceof NoClassDefFoundError)) {
            return false;
        }
        com.quanta.core.QuantaLog.i("QuantaHooks", "register skipped " + name
            + ": exteraGram-only class absent " + className);
        return true;
    }

    private static synchronized boolean register(String name, String className, String methodName, int argCount, Hook hook) {
        if (registered.contains(name)) {
            return true;
        }
        try {
            Method target = findMethod(Class.forName(className), methodName, argCount);
            if (target == null) {
                return false;
            }
            return hookMember(name, target, hook);
        } catch (Throwable t) {
            if (skipAbsentExteraHook(name, className, t)) return true;
            com.quanta.core.QuantaLog.e("QuantaHooks", "register failed " + name, t);
            return false;
        }
    }

    private static synchronized boolean registerConstructor(String name, String className, int argCount, Hook hook) {
        if (registered.contains(name)) {
            return true;
        }
        try {
            Constructor<?> target = null;
            for (Constructor<?> c : Class.forName(className).getDeclaredConstructors()) {
                if (c.getParameterTypes().length == argCount) {
                    target = c;
                    break;
                }
            }
            if (target == null) {
                return false;
            }
            target.setAccessible(true);
            return hookMember(name, target, hook);
        } catch (Throwable t) {
            if (skipAbsentExteraHook(name, className, t)) return true;
            com.quanta.core.QuantaLog.e("QuantaHooks", "register failed " + name, t);
            return false;
        }
    }

    private static synchronized boolean registerRaw(String name,
            String className, String methodName, int argCount,
            Interceptor body) {
        return registerRaw(name, className, methodName, argCount, 50, body);
    }

    private static synchronized boolean registerRaw(String name,
            String className, String methodName, int argCount,
            int priority, Interceptor body) {
        if (registered.contains(name)) return true;
        try {
            Method target = findMethod(Class.forName(className),
                methodName, argCount);
            return target != null
                && hookMemberRaw(name, target, priority, body);
        } catch (Throwable t) {
            if (skipAbsentExteraHook(name, className, t)) return true;
            com.quanta.core.QuantaLog.e("QuantaHooks",
                "register failed " + name, t);
            return false;
        }
    }

    private static Hook blockHook() {
        return new Hook() {
            @Override
            protected void beforeHookedMethod(Param param) {
                if (gated(11)) {
                    param.setResult(null);
                }
            }
        };
    }

    public static boolean registerSelectionMenu() {
        return register("selectionMenuPrepare",
            "org.telegram.ui.Components.EditTextBoldCursor$ActionModeCallback2Wrapper",
            "onPrepareActionMode", 2,
            new Hook() {
                @Override
                protected void afterHookedMethod(Param param) {
                    try {
                        loadConfig();
                        if (param.args != null && param.args.length > 1
                            && param.args[1] instanceof android.view.Menu) {
                            com.quanta.chats.QuantaSelectionMenu.applyToMenu(
                                (android.view.Menu) param.args[1]);
                        }
                    } catch (Throwable t) {
                        com.quanta.core.QuantaLog.w("QuantaHooks",
                            "selection menu apply failed", t);
                    }
                }
            });
    }

    public static boolean registerDownloads() {
        return register("downloads", "org.telegram.messenger.DownloadController", "hasUnviewedDownloads", 0,
            new Hook() {
                @Override
                protected void beforeHookedMethod(Param param) {
                    if (param.thisObject != null && gated(0)) {
                        param.setResult(Boolean.TRUE);
                    }
                }
            });
    }

    public static boolean registerArticleSwipe() {
        return register("articleSwipe", "org.telegram.ui.ArticleViewer$WindowView", "handleTouchEvent", 1,
            new Hook() {
                @Override
                protected void beforeHookedMethod(Param param) {
                    if (gated(9)) {
                        param.setResult(Boolean.FALSE);
                    }
                }
            });
    }

    public static boolean registerTopicSwipe() {
        return registerRaw("topicSwipe", "org.telegram.ui.TopicsFragment$TouchHelperCallback", "getMovementFlags", 2,
            chain -> chain.getThisObject() != null
                && gated(13)
                ? Integer.valueOf(0) : chain.proceed());
    }

    public static boolean registerBirthdayAlert() {
        return register("birthdayAlert", "org.telegram.ui.DialogsActivity", "updateDialogsHint", 0,
            new Hook() {
                @Override
                protected void afterHookedMethod(Param param) {
                    if (param.thisObject == null || !gated(41)) {
                        return;
                    }
                    try {
                        Object account = fieldValue(param.thisObject, "currentAccount");
                        if (account == null) {
                            return;
                        }
                        Object controller = Class.forName("org.telegram.messenger.MessagesController")
                            .getMethod("getInstance", int.class)
                            .invoke(null, Integer.valueOf(((Number) account).intValue()));
                        Object pending = fieldValue(controller, "pendingSuggestions");
                        if (pending instanceof Set && ((Set<?>) pending).contains("BIRTHDAY_SETUP")) {
                            Object cell = fieldValue(param.thisObject, "dialogsHintCell");
                            if (cell instanceof View) {
                                ((View) cell).setVisibility(8);
                            }
                        }
                    } catch (Throwable ignored) {
                        com.quanta.core.QuantaLog.e("QuantaJavaHooks", "afterHookedMethod: caught Throwable", ignored);
                    }
                }
            });
    }

    public static boolean registerWebAppSwipe() {
        return registerConstructor("webAppSwipe",
            "org.telegram.ui.bots.ChatAttachAlertBotWebViewLayout$WebViewSwipeContainer", 1,
            new Hook() {
                @Override
                protected void afterHookedMethod(Param param) {
                    if (param.thisObject == null || !gated(49)) {
                        return;
                    }
                    try {
                        Method method = findMethod(param.thisObject.getClass(), "setAllowSwipes", 1);
                        if (method != null) {
                            method.invoke(param.thisObject, Boolean.FALSE);
                        }
                    } catch (Throwable ignored) {
                        com.quanta.core.QuantaLog.e("QuantaJavaHooks", "afterHookedMethod: caught Throwable", ignored);
                    }
                }
            });
    }

    private static void updateScheduleIcon(ImageView scheduledButton) {
        try {
            if (scheduledButton == null) {
                return;
            }
            Class<?> theme = Class.forName("org.telegram.ui.ActionBar.Theme");
            int keyColor = theme.getField("key_chat_messagePanelIcons").getInt(null);
            int color = ((Number) theme.getMethod("getColor", int.class)
                .invoke(null, Integer.valueOf(keyColor))).intValue();
            int drawableId = Class.forName("org.telegram.messenger.R$drawable")
                .getField("msg_calendar2").getInt(null);
            Drawable drawable = scheduledButton.getContext().getResources().getDrawable(drawableId).mutate();
            drawable.setColorFilter(new PorterDuffColorFilter(color, PorterDuff.Mode.MULTIPLY));
            scheduledButton.setImageDrawable(drawable);
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "updateScheduleIcon: caught Throwable", ignored);
        }
    }

    private static void pinScheduleButton(Object enterView) {
        try {
            boolean scheduleButtonHidden = booleanField(enterView, "scheduleButtonHidden");
            boolean recordingAudioVideo = booleanField(enterView, "recordingAudioVideo");
            boolean isInScheduleMode = callBoolean(enterView, "isInScheduleMode");
            boolean hasText = callBoolean(enterView, "hasText");
            boolean visible = !scheduleButtonHidden && !recordingAudioVideo && !hasText && !isInScheduleMode;
            ImageView scheduledButton = (ImageView) fieldValue(enterView, "scheduledButton");
            if (visible && scheduledButton == null) {
                try {
                    Method create = findMethod(enterView.getClass(), "createScheduledButton", 0);
                    if (create != null) {
                        create.invoke(enterView);
                        scheduledButton = (ImageView) fieldValue(enterView, "scheduledButton");
                        updateScheduleIcon(scheduledButton);
                    }
                } catch (Throwable ignored) {
                    com.quanta.core.QuantaLog.e("QuantaJavaHooks", "pinScheduleButton: caught Throwable", ignored);
                }
            }
            if (scheduledButton != null) {
                if (visible) {
                    if (scheduledButton.getVisibility() != 0) {
                        scheduledButton.setVisibility(0);
                    }
                    if (scheduledButton.getAlpha() != 1.0f) {
                        scheduledButton.setAlpha(1.0f);
                    }
                    if (scheduledButton.getScaleX() != 1.0f) {
                        scheduledButton.setScaleX(1.0f);
                    }
                    if (scheduledButton.getScaleY() != 1.0f) {
                        scheduledButton.setScaleY(1.0f);
                    }
                    if (!Integer.valueOf(1).equals(scheduledButton.getTag())) {
                        scheduledButton.setTag(Integer.valueOf(1));
                    }
                } else if (scheduledButton.getVisibility() != 8) {
                    scheduledButton.setVisibility(8);
                }
            }
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "pinScheduleButton: caught Throwable", ignored);
        }
    }

    public static boolean registerScheduleButton() {
        boolean ok = registerRaw("scheduleButton", "org.telegram.ui.Components.ChatActivityEnterView",
            "updateScheduleButton", 1, chain -> {
                if (chain.getThisObject() == null
                        || !gated(1)) {
                    return chain.proceed();
                }
                pinScheduleButton(chain.getThisObject());
                return null;
            });
        ok = registerRaw("scheduleRefresh", "org.telegram.ui.Components.ChatActivityEnterView",
            "checkSendButton", 1, chain -> {
                Object result = chain.proceed();
                if (chain.getThisObject() != null
                        && gated(1)) {
                    pinScheduleButton(chain.getThisObject());
                }
                return result;
            }) && ok;
        return ok;
    }

    public static boolean registerEmojiSuggestions() {
        String className = "org.telegram.ui.Components.SuggestEmojiView";
        boolean ok = register("emojiUpdate", className, "update", 0,
            blockHook());
        ok = register("emojiFireUpdate", className, "fireUpdate", 0,
            blockHook()) && ok;
        ok = register("emojiSearchKeywords", className, "searchKeywords", 1,
            blockHook()) && ok;
        ok = register("emojiSearchAnimated", className, "searchAnimated", 1,
            blockHook()) && ok;
        return ok;
    }

    private static final Map<Integer, Long> hidePhoneUserIds =
        new ConcurrentHashMap<Integer, Long>();

    private static boolean isOtherProfile() {
        try {
            Object fragment = lastFragment();
            if (fragment == null || !"ProfileActivity".equals(fragment.getClass().getSimpleName())) {
                return false;
            }
            long userId = ((Number) fieldValue(fragment, "userId")).longValue();
            if (userId == 0) {
                return false;
            }
            int account = ((Number) findMethod(fragment.getClass(), "getCurrentAccount", 0)
                .invoke(fragment)).intValue();
            Long currentUserId = hidePhoneUserIds.get(Integer.valueOf(account));
            if (currentUserId == null) {
                Class<?> userConfigClass = Class.forName("org.telegram.messenger.UserConfig");
                Method getInstance = findMethod(userConfigClass, "getInstance", 1);
                Object userConfig = getInstance.invoke(null, Integer.valueOf(account));
                Method getClientUserId = findMethod(userConfigClass, "getClientUserId", 0);
                currentUserId = Long.valueOf(
                    ((Number) getClientUserId.invoke(userConfig)).longValue());
                hidePhoneUserIds.put(Integer.valueOf(account), currentUserId);
            }
            return userId != currentUserId.longValue();
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "isOtherProfile: caught Throwable", t);
            return false;
        }
    }

    public static boolean registerHidePhone() {
        return register("hidePhone", "org.telegram.PhoneFormat.PhoneFormat", "format", 1,
            new Hook() {
                @Override
                protected void afterHookedMethod(Param param) {
                    if (!gated(44)) {
                        return;
                    }
                    try {
                        if (param.args == null || param.args.length < 1 || param.args[0] == null) {
                            return;
                        }
                        if (String.valueOf(param.args[0]).startsWith("+") && isOtherProfile()) {
                            param.setResult(QuantaStrings.getString(QuantaStrings.MOBILE_HIDDEN, "Mobile hidden"));
                        }
                    } catch (Throwable ignored) {
                        com.quanta.core.QuantaLog.e("QuantaJavaHooks", "afterHookedMethod: caught Throwable", ignored);
                    }
                }
            });
    }

    private static Object fieldValueOrNull(Object target, String name) {
        if (target == null) return null;
        try {
            return resolveField(target.getClass(), name).get(target);
        } catch (Throwable t) {
            return null;
        }
    }

    static boolean isRtl() {
        try {
            String key = "org.telegram.messenger.LocaleController#isRTL";
            Field field = fieldCache.get(key);
            if (field == null) {
                field = Class.forName("org.telegram.messenger.LocaleController").getField("isRTL");
                field.setAccessible(true);
                fieldCache.put(key, field);
            }
            return field.getBoolean(null);
        } catch (Throwable t) {
            return false;
        }
    }

    private static volatile Field densityField;
    private static volatile boolean densityTried;

    static int dp(float value) {
        if (value == 0) return 0;
        try {
            if (!densityTried) {
                densityField = Class.forName(
                    "org.telegram.messenger.AndroidUtilities")
                    .getField("density");
                densityTried = true;
            }
            return densityField == null ? (int) value
                : (int) Math.ceil(densityField.getFloat(null) * value);
        } catch (Throwable t) {
            densityTried = true;
            return (int) value;
        }
    }

    private static void openArchivedChats(Object dialogsActivity) {
        try {
            Bundle bundle = new Bundle();
            bundle.putInt("folderId", 1);
            Object archived = Class.forName("org.telegram.ui.DialogsActivity")
                .getConstructor(Bundle.class).newInstance(bundle);
            callExact(dialogsActivity, "presentFragment",
                new Class<?>[] {Class.forName(
                    "org.telegram.ui.ActionBar.BaseFragment")}, archived);
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "openArchivedChats: caught Throwable", ignored);
        }
    }

    static void attachFabListenerToStack() {
        try {
            if (!gatedInt("fab_action_selector")) {
                return;
            }
            Object fragment = lastFragment();
            if (fragment == null) {
                return;
            }
            Method getParent = findMethod(fragment.getClass(), "getParentActivity", 0);
            Object activity = getParent == null ? null : getParent.invoke(fragment);
            if (!(activity instanceof android.app.Activity)) {
                return;
            }
            Object layout = fieldValueOrNull(activity, "actionBarLayout");
            Object stack = layout == null ? null : fieldValueOrNull(layout, "fragmentsStack");
            if (stack instanceof java.util.List) {
                for (Object entry : (java.util.List) stack) {
                    if (entry != null && "org.telegram.ui.DialogsActivity".equals(entry.getClass().getName())) {
                        setupFabListener(entry);
                        return;
                    }
                }
            }
            if ("org.telegram.ui.DialogsActivity".equals(fragment.getClass().getName())) {
                setupFabListener(fragment);
            }
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "attachFabListenerToStack: caught Throwable", ignored);
        }
    }

    private static void setupFabListener(final Object dialogsActivity) {
        try {
            Object largeButton = fieldValueOrNull(dialogsActivity, "floatingButton3");
            if (!(largeButton instanceof View)) {
                return;
            }
            View button = (View) largeButton;
            boolean reinstall;
            synchronized (fabListenerViews) {
                reinstall = fabListenerViews.containsKey(button);
                if (!reinstall) {
                    fabListenerViews.put(button, Boolean.TRUE);
                }
            }
            if (reinstall && QuantaClient.quantaListenersInstalled(button)) {
                return;
            }
            com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                "[fab] listener " + (reinstall ? "reinstall after detach"
                    : "install"));
            QuantaClient.captureListeners(button, "fab");
            final QuantaFabRadialMenu[] menu = new QuantaFabRadialMenu[1];
            final WeakReference<Object> dialogsRef =
                new WeakReference<Object>(dialogsActivity);
            final View fabButton = button;
            View.OnAttachStateChangeListener attachListener =
                new View.OnAttachStateChangeListener() {
                    @Override public void onViewAttachedToWindow(View v) {
                        QuantaClient.postView(v, new Runnable() {
                            @Override public void run() {
                                Object dialogs = dialogsRef.get();
                                if (dialogs != null
                                        && gatedInt("fab_action_selector")) {
                                    setupFabListener(dialogs);
                                }
                            }
                        });
                    }
                    @Override public void onViewDetachedFromWindow(View v) {
                        if (menu[0] != null) {
                            menu[0].dismiss();
                            menu[0] = null;
                        }
                    }
                };
            View.OnAttachStateChangeListener oldAttach;
            synchronized (fabAttachListeners) {
                oldAttach = fabAttachListeners.put(button, attachListener);
            }
            if (oldAttach != null && oldAttach != attachListener) {
                button.removeOnAttachStateChangeListener(oldAttach);
            }
            QuantaClient.registerCleanup(
                "fab-" + System.identityHashCode(button), new Runnable() {
                    @Override public void run() {
                        if (menu[0] != null) {
                            menu[0].dismiss();
                            menu[0] = null;
                        }
                        View.OnAttachStateChangeListener listener;
                        synchronized (fabAttachListeners) {
                            listener = fabAttachListeners.remove(fabButton);
                        }
                        if (listener != null) {
                            fabButton.removeOnAttachStateChangeListener(listener);
                        }
                        synchronized (fabListenerViews) {
                            fabListenerViews.remove(fabButton);
                        }
                        com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                            "[memory] fab menu and attach listener removed on teardown");
                    }
                });
            button.addOnAttachStateChangeListener(attachListener);
            button.setOnTouchListener(new View.OnTouchListener() {
                @Override
                public boolean onTouch(View v, MotionEvent event) {
                    try {
                        int action = event.getActionMasked();
                        if (menu[0] != null) {
                            android.view.ViewParent parent = v.getParent();
                            if (parent != null) {
                                parent.requestDisallowInterceptTouchEvent(true);
                            }
                        }
                        if (action == MotionEvent.ACTION_DOWN) {
                            if (menu[0] != null) {
                                menu[0].dismiss();
                                menu[0] = null;
                            }
                        } else if (action == MotionEvent.ACTION_MOVE) {
                            if (menu[0] != null) {
                                menu[0].update(event.getRawX(), event.getRawY());
                            }
                        } else if (action == MotionEvent.ACTION_UP) {
                            if (menu[0] != null) {
                                QuantaFabRadialMenu shown = menu[0];
                                int pick = shown.dismiss();
                                menu[0] = null;
                                android.view.ViewParent parent = v.getParent();
                                if (parent != null) {
                                    parent.requestDisallowInterceptTouchEvent(false);
                                }
                                if (pick >= 0) {
                                    boolean opened = openNativeSettings(
                                        dialogsRef.get(), shown.aliasFor(pick));
                                    com.quanta.core.QuantaLog.i(
                                        "QuantaJavaHooks",
                                        "[fab] radial pick=" + pick
                                            + " settings open success=" + opened);
                                } else if (pick == QuantaFabRadialMenu.PICK_MAIN) {
                                    boolean opened = openNativeSettings(
                                        dialogsRef.get(), null);
                                    com.quanta.core.QuantaLog.i(
                                        "QuantaJavaHooks",
                                        "[fab] radial main settings open success="
                                            + opened);
                                }
                            }
                        } else if (action == MotionEvent.ACTION_CANCEL) {
                            if (menu[0] != null) {
                                menu[0].dismiss();
                                menu[0] = null;
                                android.view.ViewParent parent = v.getParent();
                                if (parent != null) {
                                    parent.requestDisallowInterceptTouchEvent(false);
                                }
                            }
                        }
                    } catch (Throwable ignored) {
                        com.quanta.core.QuantaLog.e("QuantaJavaHooks", "fab touch: caught Throwable", ignored);
                    }
                    return menu[0] != null;
                }
            });
            button.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View view) {
                    try {
                        int action = configInt("fab_action_selector", 0);
                        com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                            "[fab] long-press action=" + action);
                        if (action == 0) {
                            com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                                "[fab] long-press rejected, action off");
                            return false;
                        }
                        android.app.Activity activity = null;
                        try {
                            Object dialogs = dialogsRef.get();
                            if (dialogs == null) return true;
                            Method getParent = findMethod(dialogs.getClass(), "getParentActivity", 0);
                            Object parent = getParent == null ? null : getParent.invoke(dialogs);
                            if (parent instanceof android.app.Activity) {
                                activity = (android.app.Activity) parent;
                                View root = activity.getWindow().getDecorView();
                                int flags = HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING
                                    | HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING;
                                root.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP, flags);
                            }
                        } catch (Throwable ignored) {
                            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "onLongClick: caught Throwable", ignored);
                        }
                        if (action == 1) {
                            if (activity != null) {
                                menu[0] = QuantaFabRadialMenu.show(activity, view);
                                if (menu[0] != null) {
                                    android.view.ViewParent parent = view.getParent();
                                    if (parent != null) {
                                        parent.requestDisallowInterceptTouchEvent(true);
                                    }
                                }
                            }
                            if (menu[0] == null) {
                                boolean opened = openNativeSettings(
                                    dialogsRef.get(), null);
                                com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                                    "[fab] settings open success=" + opened);
                            } else {
                                com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                                    "[fab] radial menu shown");
                            }
                        } else if (action == 2) {
                            openArchivedChats(dialogsRef.get());
                            com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                                "[fab] archived chats opened");
                        }
                    } catch (Throwable ignored) {
                        com.quanta.core.QuantaLog.e("QuantaJavaHooks", "onLongClick: caught Throwable", ignored);
                    }
                    return true;
                }
            });
            QuantaClient.markListenersInstalled(button);
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "setupFabListener: caught Throwable", ignored);
        }
    }

    private static boolean registerDialogsResume() {
        return register("dialogsResume", "org.telegram.ui.DialogsActivity", "onResume", 0,
            new Hook() {
                @Override
                protected void afterHookedMethod(Param param) {
                    trackHiddenFolderRoot(fieldValueOrNull(param.thisObject,
                        "fragmentView"));
                    if (param.thisObject != null && gatedInt("fab_action_selector")) {
                        setupFabListener(param.thisObject);
                    }
                    if (isMainDialogs(param.thisObject)) {
                        QuantaHiddenFolders.requestRebuild("resume",
                            param.thisObject);
                    }
                }
            });
    }

    public static boolean registerDialogs() {
        return registerDialogsResume();
    }

    private static final WeakHashMap<Object, Boolean> botOpenOriginal =
        new WeakHashMap<Object, Boolean>();
    private static final WeakHashMap<Object, Long> botOpenApplied =
        new WeakHashMap<Object, Long>();
    private static Field botOpenAllowField;
    private static boolean botOpenFieldMissing;
    private static Method botOpenBuildLayout;
    private static Field botOpenTextField;
    private static boolean botOpenTextMissing;
    private static Constructor<?> botOpenTextCtor;
    private static Method botOpenTextString;
    private static Method botOpenTextBold;
    private static int botOpenTextResId;
    private static volatile boolean botOpenDirty;
    private static WeakReference<Object> lastBotCell;
    private static volatile long lastBotGeneration = -1;
    private static Field botOpenUpdateHelper;
    private static Field botOpenSizeHash;
    private static boolean botOpenHelperMissing;

    private static Field botOpenField(Object cell) {
        if (botOpenAllowField != null || botOpenFieldMissing) {
            return botOpenAllowField;
        }
        try {
            for (Class<?> c = cell.getClass(); c != null;
                    c = c.getSuperclass()) {
                try {
                    botOpenAllowField =
                        c.getDeclaredField("allowBotOpenButton");
                    break;
                } catch (NoSuchFieldException ignored) {
                }
            }
            if (botOpenAllowField == null) {
                throw new NoSuchFieldException("allowBotOpenButton");
            }
            botOpenAllowField.setAccessible(true);
        } catch (Throwable t) {
            botOpenFieldMissing = true;
            com.quanta.core.QuantaLog.i("QuantaHooks",
                "[hidebotopen] allow field absent, feature skipped: " + t);
        }
        return botOpenAllowField;
    }

    private static boolean ensureBotOpenText(Object cell) {
        if (botOpenTextMissing) {
            return false;
        }
        try {
            if (botOpenTextCtor == null) {
                Field textField = null;
                for (Class<?> c = cell.getClass(); c != null
                        && textField == null; c = c.getSuperclass()) {
                    try {
                        textField = c.getDeclaredField("openButtonText");
                    } catch (NoSuchFieldException ignored) {
                    }
                }
                if (textField == null) {
                    botOpenTextMissing = true;
                    com.quanta.core.QuantaLog.i("QuantaHooks",
                        "[hidebotopen] open button text field absent,"
                            + " button kept hidden");
                    return false;
                }
                textField.setAccessible(true);
                Class<?> locale = Class.forName(
                    "org.telegram.messenger.LocaleController");
                try {
                    botOpenTextString =
                        locale.getMethod("getString", int.class);
                } catch (NoSuchMethodException absent) {
                    botOpenTextString = locale.getMethod("getString",
                        String.class, int.class);
                }
                botOpenTextBold = Class.forName(
                    "org.telegram.messenger.AndroidUtilities")
                    .getMethod("bold");
                botOpenTextResId = Class.forName(
                    "org.telegram.messenger.R$string")
                    .getField("BotOpen").getInt(null);
                botOpenTextField = textField;
                botOpenTextCtor = textField.getType().getConstructor(
                    CharSequence.class, float.class, Typeface.class);
                botOpenTextCtor.setAccessible(true);
            }
            if (botOpenTextField.get(cell) != null) {
                return true;
            }
            Object label = botOpenTextString.getParameterTypes().length == 1
                ? botOpenTextString.invoke(null,
                    Integer.valueOf(botOpenTextResId))
                : botOpenTextString.invoke(null, "BotOpen",
                    Integer.valueOf(botOpenTextResId));
            if (label == null) {
                throw new IllegalStateException("BotOpen label absent");
            }
            botOpenTextField.set(cell, botOpenTextCtor.newInstance(label,
                Float.valueOf(14f), botOpenTextBold.invoke(null)));
            com.quanta.core.QuantaLog.i("QuantaHooks",
                "[hidebotopen] open button text repaired");
            return true;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.w("QuantaHooks",
                "[hidebotopen] open button text repair failed,"
                    + " button kept hidden: " + t);
            return false;
        }
    }

    private static void applyBotOpenGate(Object cell) {
        if (cell == null) {
            return;
        }
        boolean hide = gated(43);
        if (!hide && !botOpenDirty) {
            return;
        }
        long generation = QuantaConfig.generation();
        WeakReference<Object> last = lastBotCell;
        if (last != null && last.get() == cell
                && lastBotGeneration == generation) {
            return;
        }
        synchronized (botOpenOriginal) {
            Long applied = botOpenApplied.get(cell);
            if (applied != null && applied.longValue() == generation) {
                return;
            }
            Field field = botOpenField(cell);
            if (field == null) {
                botOpenApplied.put(cell, Long.valueOf(generation));
                return;
            }
            try {
                Boolean original = botOpenOriginal.get(cell);
                if (original == null) {
                    original = Boolean.valueOf(field.getBoolean(cell));
                    botOpenOriginal.put(cell, original);
                }
                boolean target = original.booleanValue() && !hide;
                if (original.booleanValue() && hide) {
                    botOpenDirty = true;
                }
                if (target && !ensureBotOpenText(cell)) {
                    target = false;
                }
                if (field.getBoolean(cell) != target) {
                    field.setBoolean(cell, target);
                }
                botOpenApplied.put(cell, Long.valueOf(generation));
                lastBotCell = new WeakReference<Object>(cell);
                lastBotGeneration = generation;
                if (!hide && botOpenDirty) {
                    boolean pending = false;
                    for (Map.Entry<Object, Boolean> entry
                            : botOpenOriginal.entrySet()) {
                        Long done = botOpenApplied.get(entry.getKey());
                        if (Boolean.TRUE.equals(entry.getValue())
                                && (done == null
                                    || done.longValue() != generation)) {
                            pending = true;
                            break;
                        }
                    }
                    botOpenDirty = pending;
                }
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.w("QuantaHooks",
                    "[hidebotopen] gate apply failed: " + t);
            }
        }
    }

    private static void forceBotOpenLayout(Object cell) {
        if (botOpenHelperMissing) {
            return;
        }
        try {
            if (botOpenUpdateHelper == null) {
                for (Class<?> c = cell.getClass(); c != null
                        && botOpenUpdateHelper == null;
                        c = c.getSuperclass()) {
                    try {
                        botOpenUpdateHelper =
                            c.getDeclaredField("updateHelper");
                    } catch (NoSuchFieldException ignored) {
                    }
                }
                if (botOpenUpdateHelper == null) {
                    throw new NoSuchFieldException("updateHelper");
                }
                botOpenUpdateHelper.setAccessible(true);
                botOpenSizeHash = botOpenUpdateHelper.getType()
                    .getDeclaredField("lastDrawnSizeHash");
                botOpenSizeHash.setAccessible(true);
            }
            Object helper = botOpenUpdateHelper.get(cell);
            if (helper != null) {
                botOpenSizeHash.setInt(helper, -1);
            }
        } catch (Throwable t) {
            botOpenHelperMissing = true;
            com.quanta.core.QuantaLog.i("QuantaHooks",
                "[hidebotopen] update helper absent, plain refresh: " + t);
        }
    }

    private static void restoreBotOpenCells() {
        ArrayList<java.util.Map.Entry<Object, Boolean>> cells;
        synchronized (botOpenOriginal) {
            cells = new ArrayList<java.util.Map.Entry<Object, Boolean>>(
                botOpenOriginal.entrySet());
        }
        int restored = 0;
        int deferred = 0;
        int failed = 0;
        for (java.util.Map.Entry<Object, Boolean> entry : cells) {
            Object cell = entry.getKey();
            try {
                Field field = botOpenField(cell);
                if (field == null) {
                    failed++;
                    continue;
                }
                field.setBoolean(cell, Boolean.TRUE.equals(entry.getValue()));
                forceBotOpenLayout(cell);
                if (cell instanceof View && ((View) cell).getWidth() > 0) {
                    if (botOpenBuildLayout == null) {
                        botOpenBuildLayout = cell.getClass().getMethod("buildLayout");
                    }
                    botOpenBuildLayout.invoke(cell);
                    ((View) cell).invalidate();
                    restored++;
                } else {
                    deferred++;
                }
            } catch (Throwable t) {
                failed++;
                com.quanta.core.QuantaLog.w("QuantaHooks",
                    "[hidebotopen] teardown restore failed: " + t);
            }
        }
        com.quanta.core.QuantaLog.i("QuantaHooks",
            "[hidebotopen] teardown restore restored=" + restored
            + " deferred=" + deferred + " failed=" + failed);
    }

    public static void refreshBotOpenCells() {
        boolean hide = gated(43);
        com.quanta.core.QuantaLog.i("QuantaHooks",
            "[hidebotopen] toggle refresh start hide=" + hide);
        ArrayList<Object> cells = new ArrayList<Object>();
        synchronized (botOpenOriginal) {
            for (java.util.Map.Entry<Object, Boolean> entry
                    : botOpenOriginal.entrySet()) {
                if (Boolean.TRUE.equals(entry.getValue())) {
                    cells.add(entry.getKey());
                }
            }
            botOpenApplied.clear();
            lastBotGeneration = -1;
        }
        int refreshed = 0;
        int deferred = 0;
        int failed = 0;
        for (Object cell : cells) {
            try {
                if (!(cell instanceof View)
                        || ((View) cell).getWidth() <= 0) {
                    deferred++;
                    continue;
                }
                applyBotOpenGate(cell);
                forceBotOpenLayout(cell);
                if (botOpenBuildLayout == null) {
                    botOpenBuildLayout = cell.getClass()
                        .getMethod("buildLayout");
                }
                botOpenBuildLayout.invoke(cell);
                ((View) cell).invalidate();
                refreshed++;
            } catch (Throwable t) {
                failed++;
                com.quanta.core.QuantaLog.w("QuantaHooks",
                    "[hidebotopen] cell refresh failed: " + t);
            }
        }
        com.quanta.core.QuantaLog.i("QuantaHooks",
            "[hidebotopen] toggle refresh done hide=" + hide
                + " refreshed=" + refreshed + " deferred=" + deferred
                + " failed=" + failed);
    }

    public static boolean registerDialogCell() {
        boolean allow = registerRaw("dialogCellBotButtonAllow",
            "org.telegram.ui.Cells.DialogCell", "allowBotOpenButton", 2,
            chain -> {
                Object result = chain.proceed();
                if (chain.getThisObject() != null) {
                    synchronized (botOpenOriginal) {
                        botOpenOriginal.put(chain.getThisObject(),
                            Boolean.valueOf(
                                Boolean.TRUE.equals(chain.arg(0))));
                        botOpenApplied.remove(chain.getThisObject());
                    }
                    lastBotGeneration = -1;
                    applyBotOpenGate(chain.getThisObject());
                }
                return result;
            });
        boolean layout = registerRaw("dialogCellBotButtonLayout",
            "org.telegram.ui.Cells.DialogCell", "buildLayout", 0,
            chain -> {
                applyBotOpenGate(chain.getThisObject());
                return chain.proceed();
            });
        return allow && layout;
    }

    private static boolean shouldAllowSwipeBack(Object activity, boolean preventEditing, boolean preventTyping) {
        try {
            Object swipeBackEnabled = fieldValueOrNull(activity, "swipeBackEnabled");
            if (swipeBackEnabled instanceof Boolean
                && !((Boolean) swipeBackEnabled).booleanValue()) {
                return false;
            }
            Object forwardingPreviewView = fieldValueOrNull(activity, "forwardingPreviewView");
            if (forwardingPreviewView != null && callBoolean(forwardingPreviewView, "isShowing")) {
                return false;
            }
            boolean isEditing = preventEditing
                && fieldValueOrNull(activity, "editingMessageObject") != null;
            boolean isKeyboardOpen = preventTyping && callBoolean(activity, "isKeyboardVisible");
            return !((preventEditing && isEditing) || (preventTyping && isKeyboardOpen));
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "shouldAllowSwipeBack: caught Throwable", t);
            return true;
        }
    }

    public static boolean registerSwipeGuard() {
        return register("swipeGuard", "org.telegram.ui.ChatActivity", "isSwipeBackEnabled", 1,
            new Hook() {
                @Override
                protected void beforeHookedMethod(Param param) {
                    if (param.thisObject == null) {
                        return;
                    }
                    boolean preventEditing = gated(47);
                    boolean preventTyping = gated(48);
                    if (!preventEditing && !preventTyping) {
                        return;
                    }
                    param.setResult(Boolean.valueOf(
                        shouldAllowSwipeBack(param.thisObject, preventEditing, preventTyping)));
                }
            });
    }

    private static void shareLogs() {
        com.quanta.core.QuantaTelegram.LogViewer.shareLogs();
    }

    public static boolean registerArticleViewerShare() {
        return register("articleViewerShare", "org.telegram.ui.ArticleViewer", "showDialog", 1,
            new Hook() {
                @Override
                protected void beforeHookedMethod(Param param) {
                    try {
                        if (param.thisObject == null || param.args == null || param.args.length < 1
                            || param.args[0] == null) {
                            return;
                        }
                        if (!"org.telegram.ui.Components.ShareAlert"
                            .equals(param.args[0].getClass().getName())) {
                            return;
                        }
                        Object pages = fieldValueOrNull(param.thisObject, "pages");
                        if (pages == null || Array.getLength(pages) == 0) {
                            return;
                        }
                        Object page = Array.get(pages, 0);
                        if (page == null) {
                            return;
                        }
                        Object adapter = fieldValueOrNull(page, "adapter");
                        if (adapter == null) {
                            return;
                        }
                        Object currentPage = fieldValueOrNull(adapter, "currentPage");
                        if (currentPage == null) {
                            return;
                        }
                        if (!"logs.txt".equals(fieldValueOrNull(currentPage, "url"))) {
                            return;
                        }
                        shareLogs();
                        param.setResult(null);
                    } catch (Throwable ignored) {
                        com.quanta.core.QuantaLog.e("QuantaJavaHooks", "beforeHookedMethod: caught Throwable", ignored);
                    }
                }
            });
    }

    private static final Map<String, Boolean> rtlTextCache =
        new ConcurrentHashMap<String, Boolean>();

    private static boolean isRtlText(View view) {
        try {
            CharSequence text;
            if (view instanceof TextView) {
                text = ((TextView) view).getText();
            } else {
                Method getText = findMethod(view.getClass(), "getText", 0);
                if (getText == null) {
                    return false;
                }
                Object value = getText.invoke(view);
                text = value instanceof CharSequence
                    ? (CharSequence) value : null;
            }
            if (text == null || text.length() == 0) {
                return false;
            }
            String key = text.toString();
            Boolean cached = rtlTextCache.get(key);
            if (cached != null) {
                return cached.booleanValue();
            }
            boolean result = new java.text.Bidi(key,
                java.text.Bidi.DIRECTION_DEFAULT_LEFT_TO_RIGHT).getBaseLevel() == 1;
            if (rtlTextCache.size() > 256) {
                rtlTextCache.clear();
            }
            rtlTextCache.put(key, Boolean.valueOf(result));
            return result;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static final WeakHashMap<View, Boolean> marqueeStates =
        new WeakHashMap<View, Boolean>();

    private static boolean textOverflows(TextView textView) {
        CharSequence text = textView.getText();
        int width = textView.getWidth() - textView.getPaddingLeft()
            - textView.getPaddingRight();
        return text != null && text.length() > 0 && width > 0
            && textView.getPaint().measureText(text.toString()) > width + 1;
    }

    private static void marqueeTextView(View view, boolean enabled) {
        if (view instanceof TextView && !(view instanceof EditText)) {
            TextView textView = (TextView) view;
            if (enabled && textOverflows(textView)) {
                if (textView.getEllipsize() != TextUtils.TruncateAt.MARQUEE) {
                    textView.setEllipsize(TextUtils.TruncateAt.MARQUEE);
                    textView.setMarqueeRepeatLimit(-1);
                }
                if (!textView.isSelected()) textView.setSelected(true);
            } else if (textView.getEllipsize()
                    == TextUtils.TruncateAt.MARQUEE) {
                textView.setEllipsize(TextUtils.TruncateAt.END);
                if (textView.isSelected()) textView.setSelected(false);
            }
            return;
        }
        if (!enabled) {
            synchronized (marqueeStates) {
                if (!Boolean.TRUE.equals(marqueeStates.get(view))) return;
                marqueeStates.remove(view);
            }
        }
        try {
            Boolean state = Boolean.valueOf(enabled && !isRtlText(view));
            synchronized (marqueeStates) {
                if (state.equals(marqueeStates.get(view))) return;
                marqueeStates.put(view, state);
            }
            Method method = selectorMethod(view, "setScrollNonFitText", 1);
            if (method != null) {
                method.invoke(view, state);
            }
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "marqueeTextView: caught Throwable", ignored);
        }
    }

    private static void marqueeViews(View view, boolean enabled) {
        if (view instanceof TextView) {
            marqueeTextView(view, enabled);
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int index = 0; index < group.getChildCount(); index++) {
                marqueeViews(group.getChildAt(index), enabled);
            }
        }
    }

    private static void marqueeCustomTitle(View row, boolean enabled) {
        try {
            Object titleObject = fieldValueOrNull(row, "textView");
            if (!(titleObject instanceof View)
                    || titleObject instanceof TextView) {
                return;
            }
            View title = (View) titleObject;
            if (!enabled) {
                marqueeTextView(title, false);
                return;
            }
            Method getText = selectorMethod(title, "getText", 0);
            Method getPaint = selectorMethod(title, "getPaint", 0);
            Method getRightPadding =
                selectorMethod(title, "getRightPadding", 0);
            Object textObject = getText == null ? null
                : getText.invoke(title);
            CharSequence text = textObject instanceof CharSequence
                ? (CharSequence) textObject : null;
            android.text.TextPaint paint = getPaint == null ? null
                : (android.text.TextPaint) getPaint.invoke(title);
            int rightPadding = getRightPadding == null ? 0
                : (int) Math.ceil(((Number) getRightPadding.invoke(title))
                    .floatValue());
            int width = title.getWidth() - rightPadding;
            if (text != null && paint != null && width > dp(16)
                    && paint.measureText(text.toString()) > width + 1) {
                marqueeTextView(title, true);
            } else {
                marqueeTextView(title, false);
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks",
                "marqueeCustomTitle failed", t);
        }
    }

    private static TextView marqueeOverlay(ViewGroup group, String tag) {
        for (int index = 0; index < group.getChildCount(); index++) {
            View child = group.getChildAt(index);
            if (child instanceof TextView
                    && tag.equals(String.valueOf(child.getTag()))) {
                return (TextView) child;
            }
        }
        return null;
    }

    private static void marqueeCheckBoxTitle(View row, boolean enabled) {
        try {
            if (!row.getClass().getName().endsWith(".CheckBoxCell")
                    || !(row instanceof ViewGroup)) {
                return;
            }
            ViewGroup group = (ViewGroup) row;
            Object titleObject = fieldValueOrNull(row, "textView");
            if (!(titleObject instanceof View)
                    || titleObject instanceof TextView) {
                return;
            }
            View title = (View) titleObject;
            TextView overlay = marqueeOverlay(group, "quanta_marquee_child");
            Method getText = selectorMethod(title, "getText", 0);
            Method getColor = selectorMethod(title, "getTextColor", 0);
            Method setColor = selectorMethod(title, "setTextColor", 1);
            Object textObject = getText == null ? null : getText.invoke(title);
            CharSequence text = textObject instanceof CharSequence
                ? (CharSequence) textObject : null;
            int color = getColor == null ? 0
                : ((Number) getColor.invoke(title)).intValue();
            if (color == 0 && overlay != null) {
                color = overlay.getCurrentTextColor();
            }
            Method getPaint = selectorMethod(title, "getPaint", 0);
            android.text.TextPaint paint = getPaint == null ? null
                : (android.text.TextPaint) getPaint.invoke(title);
            Method getRightPadding = selectorMethod(title, "getRightPadding", 0);
            int rightPadding = getRightPadding == null ? 0
                : (int) Math.ceil(((Number) getRightPadding.invoke(title))
                    .floatValue());
            int width = title.getWidth() - rightPadding;
            boolean overflow = enabled && text != null && paint != null
                && width > dp(16)
                && paint.measureText(text.toString()) > width + 1;
            if (!overflow) {
                if (overlay != null) {
                    marqueeTextView(overlay, false);
                    group.removeView(overlay);
                    if (setColor != null && color != 0) {
                        setColor.invoke(title, Integer.valueOf(color));
                    }
                }
                return;
            }
            boolean created = overlay == null;
            if (created) {
                overlay = new TextView(row.getContext());
                overlay.setTag("quanta_marquee_child");
                overlay.setLines(1);
                overlay.setSingleLine(true);
                group.addView(overlay);
            }
            overlay.setTextSize(TypedValue.COMPLEX_UNIT_PX, paint.getTextSize());
            overlay.setTypeface(paint.getTypeface());
            if (color != 0) {
                overlay.setTextColor(color);
            }
            overlay.setAlpha(title.getAlpha());
            overlay.setGravity((isRtl() ? Gravity.RIGHT : Gravity.LEFT)
                | Gravity.CENTER_VERTICAL);
            if (!text.toString().equals(String.valueOf(overlay.getText()))) {
                overlay.setText(text);
            }
            int x = title.getLeft() + (int) title.getTranslationX()
                + (isRtl() ? rightPadding : 0);
            int height = Math.max(1, title.getHeight());
            FrameLayout.LayoutParams params =
                new FrameLayout.LayoutParams(width, height,
                    Gravity.LEFT | Gravity.TOP);
            params.leftMargin = x;
            params.topMargin = title.getTop();
            overlay.setLayoutParams(params);
            overlay.measure(
                View.MeasureSpec.makeMeasureSpec(width,
                    View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height,
                    View.MeasureSpec.EXACTLY));
            overlay.layout(x, title.getTop(), x + width,
                title.getTop() + height);
            overlay.setVisibility(View.VISIBLE);
            marqueeTextView(overlay, true);
            if (setColor != null && overlay.getWidth() > 0
                    && overlay.getHeight() > 0) {
                setColor.invoke(title, Integer.valueOf(0));
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks",
                "marqueeCheckBoxTitle failed", t);
        }
    }

    private static void layoutValueOverlay(View itemView, View value, TextView overlay) {
        int cellWidth = itemView.getWidth();
        if (cellWidth <= 0 || overlay.getText() == null) {
            return;
        }
        int cap = Math.max(dp(40), (cellWidth - dp(42)) / 2);
        int textWidth = (int) Math.ceil(
            overlay.getPaint().measureText(overlay.getText().toString()));
        int width = Math.max(1, Math.min(textWidth, cap));
        int height = value.getHeight() > 0 ? value.getHeight() : dp(20);
        int right = isRtl() ? dp(21) + width : cellWidth - dp(21);
        int top = value.getHeight() > 0 ? value.getTop()
            : Math.max(0, (itemView.getHeight() - height) / 2);
        overlay.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
        overlay.layout(right - width, top, right, top + height);
    }

    private static final Map<String, Method> selectorMethods =
        new ConcurrentHashMap<String, Method>();

    private static final java.util.Set<String> selectorMethodMisses =
        ConcurrentHashMap.newKeySet();

    private static Method selectorMethod(View value, String name, int args) {
        String key = value.getClass().getName() + "#" + name;
        Method method = selectorMethods.get(key);
        if (method == null && !selectorMethodMisses.contains(key)) {
            method = findMethod(value.getClass(), name, args);
            if (method != null) {
                selectorMethods.put(key, method);
            } else {
                selectorMethodMisses.add(key);
            }
        }
        return method;
    }

    private static void marqueeSelectorValue(View itemView, boolean enabled, boolean serverPage) {
        try {
            String className = itemView.getClass().getName();
            boolean textCell = className.endsWith(".TextCell");
            if (!textCell && className.indexOf("TextSettingsCell") < 0) {
                return;
            }
            if (textCell) {
                enabled = false;
            }
            Object valueObject = fieldValueOrNull(itemView, "valueTextView");
            if (!(valueObject instanceof View) || !(itemView instanceof ViewGroup)) {
                return;
            }
            View value = (View) valueObject;
            ViewGroup group = (ViewGroup) itemView;
            TextView overlay = marqueeOverlay(group, "quanta_marquee_value");
            if (!enabled) {
                if (overlay != null) {
                    removeMarqueeOverlay(group, value, overlay);
                }
                return;
            }
            if (value.getVisibility() != View.VISIBLE) {
                if (overlay != null) {
                    overlay.setVisibility(View.GONE);
                }
                return;
            }
            Object fullText = fieldValueOrNull(itemView, "valueText");
            Method getText = value instanceof TextView ? null
                : selectorMethod(value, "getText", 0);
            Object text = fullText != null ? fullText
                : value instanceof TextView ? ((TextView) value).getText()
                : getText == null ? null : getText.invoke(value);
            CharSequence next = text instanceof CharSequence
                ? (CharSequence) text : null;
            Method getPaint = value instanceof TextView ? null
                : selectorMethod(value, "getPaint", 0);
            android.text.TextPaint paint = value instanceof TextView
                ? ((TextView) value).getPaint()
                : getPaint == null ? null
                : (android.text.TextPaint) getPaint.invoke(value);
            int cap = Math.max(dp(40), (itemView.getWidth() - dp(42)) / 2);
            if (next == null || paint == null || itemView.getWidth() <= 0
                    || paint.measureText(next.toString()) <= cap + 1) {
                if (overlay != null) {
                    removeMarqueeOverlay(group, value, overlay);
                }
                return;
            }
            Method getTextColor = selectorMethod(value, "getTextColor", 0);
            Method setTextColor = selectorMethod(value, "setTextColor", 1);
            {
                if (overlay == null) {
                    overlay = new TextView(itemView.getContext());
                    overlay.setTag("quanta_marquee_value");
                    overlay.setLines(1);
                    overlay.setSingleLine(true);
                    overlay.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
                    overlay.setGravity((isRtl() ? Gravity.RIGHT : Gravity.LEFT) | Gravity.CENTER_VERTICAL);
                    ViewGroup.LayoutParams layoutParams = value.getLayoutParams();
                    FrameLayout.LayoutParams copy;
                    if (layoutParams instanceof ViewGroup.MarginLayoutParams) {
                        copy = new FrameLayout.LayoutParams((ViewGroup.MarginLayoutParams) layoutParams);
                    } else {
                        copy = new FrameLayout.LayoutParams(layoutParams);
                    }
                    group.addView(overlay, copy);
                }
                CharSequence current = overlay.getText();
                if (next == null ? current != null && current.length() > 0
                        : !next.toString().equals(current == null ? null : current.toString())) {
                    overlay.setText(next);
                }
                if (getTextColor != null) {
                    int color = ((Number) getTextColor.invoke(value)).intValue();
                    if (color != 0 && overlay.getCurrentTextColor() != color) {
                        overlay.setTextColor(color);
                    }
                }
                overlay.setVisibility(View.VISIBLE);
                layoutValueOverlay(itemView, value, overlay);
                marqueeTextView(overlay, true);
                if (setTextColor != null) {
                    setTextColor.invoke(value, Integer.valueOf(0));
                }
            }
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "marqueeSelectorValue: caught Throwable", ignored);
        }
    }

    private static void removeMarqueeOverlay(ViewGroup group, View value,
            TextView overlay) {
        try {
            marqueeTextView(overlay, false);
            overlay.setSelected(false);
            Method getTextColor = selectorMethod(value, "getTextColor", 0);
            Method setTextColor = selectorMethod(value, "setTextColor", 1);
            boolean restored = false;
            if (getTextColor != null && setTextColor != null
                    && ((Number) getTextColor.invoke(value)).intValue() == 0
                    && overlay.getCurrentTextColor() != 0) {
                setTextColor.invoke(value,
                    Integer.valueOf(overlay.getCurrentTextColor()));
                restored = true;
            }
            group.removeView(overlay);
            resetValueText(group, value, true);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks",
                "removeMarqueeOverlay failed", t);
        }
    }

    private static void resetValueText(View row, View value, boolean rewrite) {
        marqueeTextView(value, false);
        value.setSelected(false);
        Object spoilers = fieldValueOrNull(row, "valueSpoilersTextView");
        if (spoilers instanceof View) {
            ((View) spoilers).setVisibility(View.GONE);
        }
        if (!rewrite) {
            value.invalidate();
            return;
        }
        try {
            Object full = fieldValueOrNull(row, "valueText");
            Method getPaint = selectorMethod(value, "getPaint", 0);
            Method setText = findMethod(value.getClass(), "setText", 2);
            if (full instanceof CharSequence && getPaint != null
                    && setText != null && value.getWidth() > 0) {
                CharSequence ellipsized = TextUtils.ellipsize(
                    (CharSequence) full,
                    (android.text.TextPaint) getPaint.invoke(value),
                    value.getWidth(), TextUtils.TruncateAt.END);
                setText.invoke(value, ellipsized, Boolean.FALSE);
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks",
                "resetValueText failed", t);
        }
        value.invalidate();
        row.invalidate();
    }

    private static void staticRowTitle(View row) {
        Object title = fieldValueOrNull(row, "textView");
        if (title instanceof View) {
            marqueeTextView((View) title, false);
            ((View) title).setSelected(false);
        }
        Object valueObject = fieldValueOrNull(row, "valueTextView");
        if (valueObject instanceof View) {
            View value = (View) valueObject;
            boolean removed = false;
            if (row instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) row;
                for (int index = group.getChildCount() - 1; index >= 0; index--) {
                    View child = group.getChildAt(index);
                    if (child instanceof TextView
                            && "quanta_marquee_value".equals(
                                String.valueOf(child.getTag()))) {
                        removeMarqueeOverlay(group, value, (TextView) child);
                        removed = true;
                    }
                }
            }
            if (!removed) {
                resetValueText(row, value, false);
            }
        }
    }

    private static final WeakHashMap<View, int[]> marqueePending =
        new WeakHashMap<View, int[]>();
    private static volatile Field marqueeItemViewField;
    private static volatile Object marqueeOwner; private static volatile int marqueeKindValue;


    public static boolean setMarqueeSettings(Object page, int kind) {
        if (kind == 0) {
            if (marqueeOwner == page) {
                marqueeOwner = null; marqueeKindValue = 0;
                com.quanta.core.QuantaLog.i("QuantaHooks",
                    "[marquee] settings closed, hooks uninstalling");
                return true;
            }
            return false;
        }
        marqueeOwner = page; marqueeKindValue = kind;

        com.quanta.core.QuantaLog.i("QuantaHooks",
            "[marquee] settings open kind=" + kind + ", hooks installing");
        return true;
    }

    public static boolean marqueeSettingsOpen() {
        return marqueeOwner != null;
    }
    private static int marqueeKind() {
        return marqueeOwner == null ? 0 : marqueeKindValue;
    }

    private static void applyRowMarquee(Object adapter, Object holder) {
        try {
            int kind = marqueeKind();
            if (holder == null || kind == 0) {
                return;
            }
            Object itemView;
            if (marqueeItemViewField == null) {
                try {
                    marqueeItemViewField =
                        holder.getClass().getField("itemView");
                } catch (Throwable ignored) {
                    com.quanta.core.QuantaLog.e("QuantaJavaHooks",
                        "applyRowMarquee: caught Throwable", ignored);
                }
            }
            itemView = marqueeItemViewField == null
                ? fieldValueOrNull(holder, "itemView")
                : marqueeItemViewField.get(holder);
            if (!(itemView instanceof View)) {
                return;
            }
            View row = (View) itemView;
            boolean enabled = gated(61);
            if (kind == 2) {
                marqueeViews(row, false);
                marqueeCheckBoxTitle(row, false);
                staticRowTitle(row);
            } else {
                marqueeViews(row, enabled);
            }
            final View bindRow = row;
            synchronized (marqueePending) {
                int[] pending = marqueePending.get(bindRow);
                if (pending != null) {
                    pending[0] = kind;
                    return;
                }
                marqueePending.put(bindRow, new int[]{kind});
            }
            boolean posted = QuantaClient.postView(row, new Runnable() {
                @Override
                public void run() {
                    int bindKind;
                    synchronized (marqueePending) {
                        int[] pending = marqueePending.remove(bindRow);
                        bindKind = pending == null ? 0 : pending[0];
                    }
                    if (bindKind == 0) {
                        return;
                    }
                    constrainMarqueeTitle(bindRow, bindKind);
                    boolean bindEnabled = bindKind == 1 && gated(61);
                    marqueeViews(bindRow, bindEnabled);
                    marqueeCustomTitle(bindRow, bindEnabled);
                    marqueeSelectorValue(bindRow, bindEnabled, false);
                    marqueeCheckBoxTitle(bindRow, bindEnabled);
                }
            });
            if (!posted) {
                synchronized (marqueePending) {
                    marqueePending.remove(bindRow);
                }
            }
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "applyRowMarquee: caught Throwable", ignored);
        }
    }

    public static boolean registerRowMarquee() {
        boolean installed = registerRaw("rowMarquee", "org.telegram.ui.Components.UniversalAdapter", "onBindViewHolder", 2,
            chain -> {
                Object result = chain.proceed();
                applyRowMarquee(chain.getThisObject(), chain.arg(0));
                return result;
            });
        return installed;
    }

    private static void constrainMarqueeTitle(Object cellObject) {
        if (cellObject instanceof View) {
            constrainMarqueeTitle(cellObject, marqueeKind());
        }
    }

    private static void constrainMarqueeTitle(Object cellObject, int kind) {
        try {
            if (kind == 0 || !(cellObject instanceof View)) {
                return;
            }
            View cell = (View) cellObject;
            if (kind == 2) {
                staticRowTitle(cell);
            }
            if (!gated(61)) {
                return;
            }
            int cellWidth = cell.getWidth();
            if (cellWidth <= 0) {
                return;
            }
            Object titleObject = fieldValueOrNull(cell, "textView");
            if (!(titleObject instanceof View)) {
                return;
            }
            View title = (View) titleObject;
            View container = null;
            Method getContainer = findMethod(cell.getClass(), "getCollapseContainer", 0);
            if (getContainer != null) {
                Object containerObject = getContainer.invoke(cell);
                if (containerObject instanceof View) {
                    container = (View) containerObject;
                }
            }
            Object boxObject = fieldValueOrNull(cell, "checkBox");
            View box = boxObject instanceof View ? (View) boxObject : null;
            Object valueObject = fieldValueOrNull(cell, "valueTextView");
            View value = valueObject instanceof View ? (View) valueObject : null;
            if (isRtl()) {
                int limit = dp(21);
                if (container != null && container.getMeasuredWidth() > 0) {
                    limit = Math.max(limit, container.getLeft() + (int) container.getTranslationX() + container.getMeasuredWidth() + dp(8));
                    limit = Math.max(limit, dp(76) + dp(8));
                } else if (box != null) {
                    limit = Math.max(limit, box.getRight() + dp(8));
                } else if (value != null && value.getVisibility() == View.VISIBLE) {
                    limit = Math.max(limit, value.getRight() + dp(8));
                }
                if (title.getLeft() < limit && limit < title.getRight() - dp(16)) {
                    title.layout(limit, title.getTop(), title.getRight(), title.getBottom());
                }
            } else {
                int limit = cellWidth - dp(21);
                if (container != null && container.getMeasuredWidth() > 0) {
                    limit = Math.min(limit, container.getLeft() + (int) container.getTranslationX() - dp(8));
                    limit = Math.min(limit, cellWidth - dp(76) - dp(8));
                } else if (box != null) {
                    limit = Math.min(limit, box.getLeft() - dp(8));
                } else if (value != null && value.getVisibility() == View.VISIBLE) {
                    limit = Math.min(limit, value.getLeft() - dp(8));
                }
                if (title.getRight() > limit && limit > title.getLeft() + dp(16)) {
                    title.layout(title.getLeft(), title.getTop(), limit, title.getBottom());
                }
            }
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "constrainMarqueeTitle: caught Throwable", ignored);
        }
    }

    private static void clampCollapseArrow(Object cellObject) {
        try {
            if (!(cellObject instanceof View)) {
                return;
            }
            View cell = (View) cellObject;
            if (!gated(61)) {
                return;
            }
            int kind = marqueeKind();
            if (kind == 0) {
                return;
            }
            Method getContainer = findMethod(cell.getClass(), "getCollapseContainer", 0);
            if (getContainer == null) {
                return;
            }
            Object containerObject = getContainer.invoke(cell);
            if (!(containerObject instanceof View)) {
                return;
            }
            View container = (View) containerObject;
            int width = container.getMeasuredWidth();
            if (width <= 0) {
                constrainMarqueeTitle(cell, kind);
                return;
            }
            Object textViewObject = fieldValueOrNull(cell, "textView");
            if (!(textViewObject instanceof View)) {
                return;
            }
            View textView = (View) textViewObject;
            if (isRtl()) {
                int desired = textView.getLeft() - width - dp(8);
                int minX = dp(76) + dp(8);
                container.setTranslationX(Math.max(desired, minX));
            } else {
                int desired = textView.getRight() + dp(8);
                int maxX = cell.getWidth() - dp(76) - width - dp(8);
                container.setTranslationX(Math.min(desired, maxX));
            }
            constrainMarqueeTitle(cell, kind);
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "clampCollapseArrow: caught Throwable", ignored);
        }
    }

    public static boolean registerTitleWidthClamp() {
        boolean installed = registerRaw("titleWidthClamp", "org.telegram.ui.Cells.TextSettingsCell", "onLayout", 5,
            chain -> {
                Object result = chain.proceed();
                constrainMarqueeTitle(chain.getThisObject());
                return result;
            });
        return installed;
    }

    public static boolean registerCollapseArrowClamp() {
        boolean installed = registerRaw("collapseArrowClamp", "org.telegram.ui.Cells.TextCheckCell2", "onLayout", 5,
            chain -> {
                Object result = chain.proceed();
                clampCollapseArrow(chain.getThisObject());
                return result;
            });
        return installed;
    }

    private interface DurationCallback {
        void onSelected(int duration);
    }

    private static volatile Method lastFragmentMethod;
    private static volatile boolean lastFragmentTried;
    private static volatile WeakReference<Object> lastFragmentCache;
    private static volatile long lastFragmentAt;

    private static Object lastFragment() {
        long now = System.currentTimeMillis();
        if (now - lastFragmentAt < 50) {
            WeakReference<Object> cached = lastFragmentCache;
            return cached == null ? null : cached.get();
        }
        try {
            if (!lastFragmentTried) {
                lastFragmentMethod = findMethod(Class.forName(
                    "org.telegram.ui.LaunchActivity"), "getLastFragment", 0);
                lastFragmentTried = true;
            }
            Object fragment = lastFragmentMethod == null
                ? null : lastFragmentMethod.invoke(null);
            lastFragmentCache = new WeakReference<Object>(fragment);
            lastFragmentAt = now;
            return fragment;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "lastFragment: caught Throwable", t);
            return null;
        }
    }

    static int themeColor(String keyName) {
        try {
            Class<?> theme = Class.forName("org.telegram.ui.ActionBar.Theme");
            String key = "org.telegram.ui.ActionBar.Theme#" + keyName;
            Field field = fieldCache.get(key);
            if (field == null) {
                field = theme.getField(keyName);
                field.setAccessible(true);
                fieldCache.put(key, field);
            }
            Method method = findMethod(theme, "getColor", 1);
            if (method == null) {
                return 0;
            }
            return ((Number) method.invoke(null, Integer.valueOf(field.getInt(null)))).intValue();
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "themeColor: caught Throwable", t);
            return 0;
        }
    }

    private static int resourceId(String type, String name) {
        try {
            String key = "org.telegram.messenger.R$" + type + "#" + name;
            Field field = fieldCache.get(key);
            if (field == null) {
                field = Class.forName("org.telegram.messenger.R$" + type).getField(name);
                field.setAccessible(true);
                fieldCache.put(key, field);
            }
            return field.getInt(null);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "resourceId: caught Throwable", t);
            return 0;
        }
    }

    private static Object callMethod(Object target, String methodName, Object... args) {
        try {
            Method method = findMethod(target.getClass(), methodName, args.length);
            return method == null ? null : method.invoke(target, args);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "callMethod: caught Throwable", t);
            return null;
        }
    }

    private static void setFieldValue(Object target, String name, Object value) {
        try {
            resolveField(target.getClass(), name).set(target, value);
        } catch (NoSuchFieldException ignored) {
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "setFieldValue: caught Throwable", ignored);
        }
    }

    private static volatile java.lang.ref.WeakReference<Object> lastStarCleared;
    public static boolean registerStarMenu() {
        String className = "org.telegram.ui.Components.ReactionsContainerLayout";
        boolean ok = register("starMenuSetMessage", className, "setMessage", 3,
            new Hook() {
                @Override
                protected void beforeHookedMethod(Param param) {
                    if (param.thisObject == null || !(gated(45) && gated(57) && (starLocation == 0 || starLocation == 2))) {
                        return;
                    }
                    QuantaStarFilter.setEnabled(true);
                    QuantaStarFilter.filterContainer(param.thisObject);
                }
            });
        ok = register("starVisibleList", className, "setVisibleReactionsList", 2,
            new Hook() {
                @Override
                protected void beforeHookedMethod(Param param) {
                    if (param.args == null || param.args.length < 1
                        || !(param.args[0] instanceof List)
                        || ((List<?>) param.args[0]).isEmpty() || !(gated(45) && gated(57) && (starLocation == 0 || starLocation == 2))) {
                        return;
                    }
                    QuantaStarFilter.setEnabled(true);
                    List filtered = QuantaStarFilter.filterVisibleReactions((List) param.args[0]);
                    if (filtered != param.args[0]) {
                        param.args[0] = filtered;
                    }
                }
            }) && ok;
        ok = register("starGradient", className, "dispatchDraw", 1,
            new Hook() {
                @Override
                protected void beforeHookedMethod(Param param) {
                    if (!(param.thisObject instanceof View) || !(gated(45) && gated(57) && (starLocation == 0 || starLocation == 2))) {
                        return;
                    }
                    View container = (View) param.thisObject;
                    if (lastStarCleared != null && container == lastStarCleared.get()
                        || container.getVisibility() != View.VISIBLE) {
                        return;
                    }
                    synchronized (starClearedViews) {
                        if (starClearedViews.containsKey(container)) {
                            lastStarCleared = new java.lang.ref.WeakReference<Object>(container);
                            return;
                        }
                        QuantaStarFilter.setEnabled(true);
                        QuantaStarFilter.clearHasStar(container);
                        starClearedViews.put(container, Boolean.TRUE);
                        lastStarCleared = new java.lang.ref.WeakReference<Object>(container);
                        if (starClearedViews.size() > 100) {
                            starClearedViews.clear();
                            lastStarCleared = null;
                        }
                    }
                }
            }) && ok;
        return ok;
    }

    public static boolean registerStarLayout() {
        return registerRaw("starLayoutSetMessage",
            "org.telegram.ui.Components.Reactions.ReactionsLayoutInBubble", "setMessage", 4,
            chain -> {
                Object message = chain.arg(0);
                if (message != null && gated(45)
                        && gated(56)) {
                    try {
                        Object messageOwner = fieldValueOrNull(message, "messageOwner");
                        Object reactions = messageOwner == null ? null
                            : fieldValueOrNull(messageOwner, "reactions");
                        Object results = reactions == null ? null
                            : fieldValueOrNull(reactions, "results");
                        if (results instanceof List) {
                            QuantaStarFilter.setEnabled(true);
                            List filtered = QuantaStarFilter.filterReactionCounts((List) results);
                            if (filtered != results) {
                                setFieldValue(reactions, "results", filtered);
                            }
                        }
                    } catch (Throwable ignored) {
                        com.quanta.core.QuantaLog.e("QuantaJavaHooks", "starLayoutSetMessage: caught Throwable", ignored);
                    }
                }
                return chain.proceed();
            });
    }

    private static void clearPlaylistIfPlaying(Object mediaController, String methodName) {
        try {
            Object playingMessage = fieldValueOrNull(mediaController, "playingMessageObject");
            if (playingMessage == null || !callBoolean(playingMessage, methodName)) {
                return;
            }
            Object playlist = fieldValueOrNull(mediaController, "voiceMessagesPlaylist");
            if (playlist instanceof List && ((List<?>) playlist).size() > 1) {
                setFieldValue(mediaController, "voiceMessagesPlaylist", null);
                setFieldValue(mediaController, "voiceMessagesPlaylistMap", null);
            }
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "clearPlaylistIfPlaying: caught Throwable", ignored);
        }
    }

    private static boolean registerAutoplay(String name, final int childFlag,
            final String methodName) {
        return register(name, "org.telegram.messenger.MediaController", "cleanupPlayer", 4,
            new Hook() {
                @Override
                protected void beforeHookedMethod(Param param) {
                    if (param.thisObject == null || param.args == null || param.args.length < 3
                        || !Boolean.TRUE.equals(param.args[2])
                        || !gated(14) || !gated(childFlag)) {
                        return;
                    }
                    clearPlaylistIfPlaying(param.thisObject, methodName);
                }
            });
    }

    public static boolean registerVoiceControl() {
        return registerAutoplay("voiceControl", 59, "isVoice");
    }

    public static boolean registerVideoControl() {
        return registerAutoplay("videoControl", 60, "isRoundVideo");
    }

    private static boolean registerChatResume() {
        return register("chatResume", "org.telegram.ui.ChatActivity", "onResume", 0,
            new Hook() {
                @Override
                protected void afterHookedMethod(Param param) {
                    if (param.thisObject != null) {
                        if (!gated(58)) {
                            QuantaBackBadge.destroyBadge(param.thisObject);
                        } else {
                            Object backButton = backButton(param.thisObject);
                            if (backButton != null) {
                                Object actionBar = fieldValueOrNull(
                                    param.thisObject, "actionBar");
                                if (!QuantaBackBadge.hasBadge(backButton)) {
                                    QuantaBackBadge.createBadge(actionBar, backButton);
                                }
                                QuantaBackBadge.updateBadge(param.thisObject);
                                registerGlassDraw(actionBar);
                            }
                        }
                        if (gated(42)
                                || QuantaBotButtonHook.hasHidden()) {
                            Object enterView = fieldValueOrNull(
                                param.thisObject, "chatActivityEnterView");
                            if (enterView != null) {
                                if (gated(42)) {
                                    QuantaBotButtonHook.hideBotButtons(enterView);
                                } else {
                                    callMethod(enterView, "updateBotButton",
                                        Boolean.FALSE);
                                }
                            }
                        }
                    }
                    if (param.thisObject != null
                            && gated(50)) {
                        try {
                            Object account = callMethod(param.thisObject,
                                "getCurrentAccount");
                            Object dialogId = callMethod(param.thisObject,
                                "getDialogId");
                            Context context = recentContext();
                            if (account instanceof Number
                                && dialogId instanceof Number && context != null) {
                                QuantaRecentChats.addDialog(context,
                                    ((Number) account).intValue(),
                                    ((Number) dialogId).longValue());
                            }
                        } catch (Throwable ignored) {
                            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "afterHookedMethod: caught Throwable", ignored);
                        }
                    }
                }
            });
    }

    public static boolean registerBotButton() {
        boolean ok = registerRaw("botButton", "org.telegram.ui.Components.ChatActivityEnterView",
            "updateBotButton", 1, chain -> {
                if (chain.getThisObject() == null
                        || !gated(42)) {
                    return chain.proceed();
                }
                QuantaBotButtonHook.hideBotButtons(chain.getThisObject());
                return null;
            });
        ok = registerChatResume() && ok;
        return ok;
    }

    private static Object backButton(Object chatActivity) {
        Object actionBar = fieldValueOrNull(chatActivity, "actionBar");
        return actionBar == null ? null : fieldValueOrNull(actionBar, "backButtonImageView");
    }

    private static void registerGlassDraw(Object actionBar) {
        if (actionBar == null || registered.contains("unreadBadgeGlass")) {
            return;
        }
        Object glass = fieldValueOrNull(actionBar, "glassDrawableBack");
        if (glass == null) {
            glass = fieldValueOrNull(actionBar, "glassDrawable");
        }
        if (glass == null) {
            return;
        }
        Method draw = findMethod(glass.getClass(), "draw", 1);
        if (draw != null) {
            hookMemberRaw("unreadBadgeGlass", draw, 50, chain -> {
                QuantaBackBadge.adjustGlass(chain.getThisObject());
                return chain.proceed();
            });
        }
    }

    public static boolean registerUnreadBadge() {
        boolean ok = registerChatResume();
        ok = register("unreadBadgeDestroy", "org.telegram.ui.ChatActivity",
            "onFragmentDestroy", 0,
            new Hook() {
                @Override
                protected void afterHookedMethod(Param param) {
                    if (param.thisObject != null && backButton(param.thisObject) != null) {
                        QuantaBackBadge.destroyBadge(param.thisObject);
                    }
                }
            }) && ok;
        Hook refreshBadge = new Hook() {
            @Override
            protected void afterHookedMethod(Param param) {
                if (gated(58)) {
                    QuantaBackBadge.refreshForActionBar(param.thisObject);
                }
            }
        };
        ok = register("unreadBadgeActionShow", "org.telegram.ui.ActionBar.ActionBar",
            "showActionMode", 7, refreshBadge) && ok;
        ok = register("unreadBadgeActionHide", "org.telegram.ui.ActionBar.ActionBar",
            "hideActionMode", 0, refreshBadge) && ok;
        ok = register("unreadBadgeSearch", "org.telegram.ui.ActionBar.ActionBar",
            "onSearchFieldVisibilityChanged", 1, refreshBadge) && ok;
        return ok;
    }

    private static void showBulletinError(Object fragment, String text) {
        try {
            Class<?> factoryClass = Class.forName("org.telegram.ui.Components.BulletinFactory");
            Class<?> fragmentClass = Class.forName("org.telegram.ui.ActionBar.BaseFragment");
            Object factory = factoryClass.getMethod("of", fragmentClass).invoke(null, fragment);
            Object bulletin = factory.getClass()
                .getMethod("createSimpleBulletin", int.class, CharSequence.class)
                .invoke(factory, Integer.valueOf(resourceId("raw", "error")), text);
            bulletin.getClass().getMethod("show", boolean.class)
                .invoke(bulletin, Boolean.TRUE);
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "showBulletinError: caught Throwable", ignored);
        }
    }

    private static void confirmGotoMessage(final Object chatActivity, EditText inputField) {
        try {
            int msgId = Integer.parseInt(inputField.getText().toString().trim());
            if (msgId <= 0) {
                throw new NumberFormatException("invalid id");
            }
            com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                "[goto-message] scroll requested id=" + msgId);
            callMethod(chatActivity, "scrollToMessageId", Integer.valueOf(msgId),
                Integer.valueOf(0), Boolean.TRUE, Integer.valueOf(0), Boolean.TRUE,
                Integer.valueOf(0));
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "confirmGotoMessage: caught Throwable", t);
            showBulletinError(chatActivity,
                QuantaStrings.getString(QuantaStrings.GOTO_MESSAGE_NOT_FOUND, "Message not found"));
        }
    }

    private static Object dialogButtonListener(final Runnable action) {
        try {
            Class<?> listenerClass = Class.forName(
                "org.telegram.ui.ActionBar.AlertDialog$OnButtonClickListener");
            return Proxy.newProxyInstance(listenerClass.getClassLoader(),
                new Class<?>[] {listenerClass}, new InvocationHandler() {
                    @Override
                    public Object invoke(Object proxy, Method method, Object[] args) {
                        Object objectResult = com.quanta.core.QuantaClient.proxyObjectMethod(proxy, method, args);
                        if (objectResult != com.quanta.core.QuantaClient.proxyUnhandled) return objectResult;
                        if (action != null) {
                            action.run();
                        }
                        if (args != null && args.length > 0 && args[0] != null) {
                            callMethod(args[0], "dismiss");
                        }
                        return com.quanta.core.QuantaClient.proxyDefault(method);
                    }
                });
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "dialogButtonListener: caught Throwable", t);
            return null;
        }
    }

    private static void showGotoDialog(final Object chatActivity) {
        try {
            Object activityObject = callMethod(chatActivity, "getParentActivity");
            if (!(activityObject instanceof android.app.Activity)) {
                return;
            }
            final android.app.Activity activity = (android.app.Activity) activityObject;
            Object inputObject = Class.forName("org.telegram.ui.Components.EditTextBoldCursor")
                .getConstructor(Context.class).newInstance(activity);
            if (!(inputObject instanceof EditText)) {
                return;
            }
            final EditText inputField = (EditText) inputObject;
            inputField.setHint(QuantaStrings.getString(QuantaStrings.GOTO_MESSAGE_HINT, "Message ID"));
            inputField.setInputType(InputType.TYPE_CLASS_NUMBER);
            inputField.setMaxLines(1);
            inputField.setSingleLine(true);
            inputField.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18);
            inputField.setTextColor(themeColor("key_windowBackgroundWhiteBlackText"));
            inputField.setHintTextColor(themeColor("key_windowBackgroundWhiteHintText"));
            try {
                Class<?> theme = Class.forName("org.telegram.ui.ActionBar.Theme");
                Drawable background = (Drawable) theme
                    .getMethod("createEditTextDrawable", Context.class, boolean.class)
                    .invoke(null, activity, Boolean.TRUE);
                inputField.setBackground(background);
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaJavaHooks", "showGotoDialog: caught Throwable", ignored);
            }
            callMethod(inputField, "setCursorColor",
                Integer.valueOf(themeColor("key_windowBackgroundWhiteBlueHeader")));
            callMethod(inputField, "setCursorSize", Integer.valueOf(dp(20)));
            callMethod(inputField, "setCursorWidth", Float.valueOf(1.5f));
            inputField.setPadding(0, 0, 0, 0);
            inputField.setFocusable(true);
            Class<?> builderClass = Class.forName("org.telegram.ui.ActionBar.AlertDialog$Builder");
            Object builder = builderClass.getConstructor(Context.class).newInstance(activity);
            Class<?> listenerClass = Class.forName(
                "org.telegram.ui.ActionBar.AlertDialog$OnButtonClickListener");
            builderClass.getMethod("setTitle", CharSequence.class).invoke(builder,
                QuantaStrings.getString(QuantaStrings.GOTO_MESSAGE, "Go to Message"));
            builderClass.getMethod("setView", View.class).invoke(builder, inputField);
            builderClass.getMethod("setNegativeButton", CharSequence.class, listenerClass)
                .invoke(builder, QuantaStrings.getString(QuantaStrings.CANCEL, "Cancel"),
                    dialogButtonListener(null));
            builderClass.getMethod("setPositiveButton", CharSequence.class, listenerClass)
                .invoke(builder, QuantaStrings.getString(QuantaStrings.GO, "Go"),
                    dialogButtonListener(new Runnable() {
                        @Override
                        public void run() {
                            confirmGotoMessage(chatActivity, inputField);
                        }
                    }));
            builderClass.getMethod("show").invoke(builder);
            QuantaClient.postDelayed(new Runnable() {
                @Override
                public void run() {
                    try {
                        ViewGroup.LayoutParams layoutParams = inputField.getLayoutParams();
                        if (layoutParams instanceof ViewGroup.MarginLayoutParams) {
                            ViewGroup.MarginLayoutParams margins =
                                (ViewGroup.MarginLayoutParams) layoutParams;
                            margins.rightMargin = dp(24);
                            margins.leftMargin = dp(24);
                            margins.height = dp(36);
                            margins.bottomMargin = dp(15);
                            inputField.setLayoutParams(margins);
                        }
                        inputField.requestFocus();
                        Class.forName("org.telegram.messenger.AndroidUtilities")
                            .getMethod("showKeyboard", View.class)
                            .invoke(null, inputField);
                    } catch (Throwable ignored) {
                        com.quanta.core.QuantaLog.e("QuantaJavaHooks", "run: caught Throwable", ignored);
                    }
                }
            }, 100);
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "showGotoDialog: caught Throwable", ignored);
        }
    }

    private static void hookGotoClick(Object chatActivity) {
        try {
            Object actionBar = fieldValueOrNull(chatActivity, "actionBar");
            Object callback = actionBar == null ? null
                : fieldValueOrNull(actionBar, "actionBarMenuOnItemClick");
            if (callback == null) {
                return;
            }
            register("gotoClick:" + callback.getClass().getName(),
                callback.getClass().getName(), "onItemClick", 1,
                new Hook() {
                    @Override
                    protected void beforeHookedMethod(Param param) {
                        if (param.args == null || param.args.length < 1
                            || !(param.args[0] instanceof Number)
                            || ((Number) param.args[0]).intValue() != gotoMessageMenuId
                            || !gated(25)) {
                            return;
                        }
                        Object chat = param.thisObject == null ? null
                            : fieldValueOrNull(param.thisObject, "this$0");
                        if (chat != null) {
                            showGotoDialog(chat);
                        }
                        param.setResult(null);
                    }
                });
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "hookGotoClick: caught Throwable", ignored);
        }
    }

    private static void addGotoItem(Object chatActivity) {
        synchronized (gotoAddedActivities) {
            if (gotoAddedActivities.containsKey(chatActivity)) {
                return;
            }
            gotoAddedActivities.put(chatActivity, Boolean.TRUE);
        }
        QuantaMenuHelper.addMenuItem(chatActivity, gotoMessageMenuId,
            resourceId("drawable", "msg_to_beginning"), QuantaStrings.getString(QuantaStrings.GOTO_MESSAGE, "Go to Message"));
        hookGotoClick(chatActivity);
    }

    private static boolean registerChatCreateView() {
        return register("chatCreateView", "org.telegram.ui.ChatActivity", "createView", 1,
            new Hook() {
                @Override
                protected void afterHookedMethod(Param param) {
                    if (param.thisObject != null
                            && gated(17)) {
                        setupBookmarkMenu(param.thisObject);
                    }
                    if (param.thisObject != null && gated(25)) {
                        addGotoItem(param.thisObject);
                    }
                    if (param.thisObject != null && gated(6)) {
                        try {
                            Object overlayView = fieldValueOrNull(param.thisObject,
                                "bottomOverlayChatText");
                            if (overlayView != null) {
                                QuantaConfirmation.wrapJoinClickListener(param.thisObject,
                                    overlayView);
                            }
                        } catch (Throwable ignored) {
                            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "afterHookedMethod: caught Throwable", ignored);
                        }
                    }
                }
            });
    }

    public static boolean registerGotoMessage() {
        return registerChatCreateView();
    }

    private static ViewGroup.LayoutParams createFrame(float height, int gravity,
            float bottomMargin) {
        try {
            Object result = Class.forName("org.telegram.ui.Components.LayoutHelper")
                .getMethod("createFrame", int.class, float.class, int.class, float.class,
                    float.class, float.class, float.class)
                .invoke(null, Integer.valueOf(-1), Float.valueOf(height),
                    Integer.valueOf(gravity), Float.valueOf(0),
                    Float.valueOf(0), Float.valueOf(0),
                    Float.valueOf(bottomMargin));
            return (ViewGroup.LayoutParams) result;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "createFrame: caught Throwable", t);
            return new FrameLayout.LayoutParams(-1, (int) height, gravity);
        }
    }

    private static ViewGroup.LayoutParams createLinear(int width, int height, int gravity,
            int leftMargin, int topMargin, int rightMargin, int bottomMargin) {
        try {
            Object result = Class.forName("org.telegram.ui.Components.LayoutHelper")
                .getMethod("createLinear", int.class, int.class, int.class, int.class,
                    int.class, int.class, int.class)
                .invoke(null, Integer.valueOf(width), Integer.valueOf(height),
                    Integer.valueOf(gravity), Integer.valueOf(leftMargin),
                    Integer.valueOf(topMargin), Integer.valueOf(rightMargin),
                    Integer.valueOf(bottomMargin));
            return (ViewGroup.LayoutParams) result;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "createLinear: caught Throwable", t);
            return new LinearLayout.LayoutParams(width, height);
        }
    }

    private static android.graphics.Typeface boldTypeface() {
        try {
            Object result = Class.forName("org.telegram.messenger.AndroidUtilities")
                .getMethod("bold").invoke(null);
            return result instanceof android.graphics.Typeface
                ? (android.graphics.Typeface) result : null;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "boldTypeface: caught Throwable", t);
            return null;
        }
    }

    private static Drawable roundRectDrawable(int radius, int color) {
        try {
            Object result = Class.forName("org.telegram.ui.ActionBar.Theme")
                .getMethod("createRoundRectDrawable", int.class, int.class)
                .invoke(null, Integer.valueOf(radius), Integer.valueOf(color));
            return result instanceof Drawable ? (Drawable) result : null;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "roundRectDrawable: caught Throwable", t);
            return null;
        }
    }

    private static void renamePickerButtons(View view) {
        try {
            if (view instanceof TextView) {
                CharSequence text = ((TextView) view).getText();
                if (text != null && text.toString().toLowerCase().indexOf("schedul") >= 0) {
                    ((TextView) view).setText(
                        QuantaStrings.getString(QuantaStrings.SET_DURATION, "Set Duration"));
                }
            }
            if (view.getClass().getName().indexOf("RLottieImageView") >= 0) {
                view.setVisibility(View.GONE);
                return;
            }
            if (view instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) view;
                for (int index = 0; index < group.getChildCount(); index++) {
                    renamePickerButtons(group.getChildAt(index));
                }
            }
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "renamePickerButtons: caught Throwable", ignored);
        }
    }

    private static void showDatePicker(final Context context, final DurationCallback callback) {
        try {
            Class<?> alertsCreator = Class.forName("org.telegram.ui.Components.AlertsCreator");
            Class<?> delegateClass = Class.forName(
                "org.telegram.ui.Components.AlertsCreator$ScheduleDatePickerDelegate");
            Object delegate = Proxy.newProxyInstance(delegateClass.getClassLoader(),
                new Class<?>[] {delegateClass}, new InvocationHandler() {
                    @Override
                    public Object invoke(Object proxy, Method method, Object[] args) {
                        Object objectResult = com.quanta.core.QuantaClient.proxyObjectMethod(proxy, method, args);
                        if (objectResult != com.quanta.core.QuantaClient.proxyUnhandled) return objectResult;
                        if (args != null && args.length > 1 && args[1] instanceof Number) {
                            callback.onSelected(((Number) args[1]).intValue());
                        }
                        return com.quanta.core.QuantaClient.proxyDefault(method);
                    }
                });
            Method target = null;
            for (Method method : alertsCreator.getDeclaredMethods()) {
                if (method.getName().equals("createScheduleDatePickerDialog")
                    && method.getParameterTypes().length == 7
                    && method.getParameterTypes()[1] == String.class) {
                    target = method;
                    break;
                }
            }
            if (target == null) {
                return;
            }
            target.setAccessible(true);
            Object builder = target.invoke(null, context,
                QuantaStrings.getString(QuantaStrings.DURATION_TITLE, "Ban Duration"),
                Long.valueOf(0), Long.valueOf(-1), Boolean.TRUE, delegate, null);
            Object sheet = callMethod(builder, "create");
            if (sheet == null) {
                return;
            }
            Object container = callMethod(sheet, "getContainer");
            if (container instanceof View) {
                renamePickerButtons((View) container);
            }
            callMethod(sheet, "show");
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "showDatePicker: caught Throwable", ignored);
        }
    }

    private static void showDurationSheet(final Context context,
            final DurationCallback callback) {
        try {
            Object fragment = lastFragment();
            Object provider = fragment == null ? null
                : callMethod(fragment, "getResourceProvider");
            Class<?> providerClass = Class.forName(
                "org.telegram.ui.ActionBar.Theme$ResourcesProvider");
            Class<?> sheetClass = Class.forName("org.telegram.ui.ActionBar.BottomSheet");
            final Object sheet = sheetClass
                .getConstructor(Context.class, boolean.class, providerClass)
                .newInstance(context, Boolean.FALSE, provider);
            callMethod(sheet, "setApplyBottomPadding", Boolean.FALSE);
            callMethod(sheet, "setApplyTopPadding", Boolean.FALSE);
            callMethod(sheet, "fixNavigationBar",
                Integer.valueOf(themeColor("key_windowBackgroundGray")));
            FrameLayout root = new FrameLayout(context);
            GradientDrawable sheetBackground = new GradientDrawable();
            float corner = dp(24);
            sheetBackground.setCornerRadii(new float[] {corner, corner, corner, corner,
                0, 0, 0, 0});
            sheetBackground.setColor(themeColor("key_windowBackgroundGray"));
            root.setBackground(sheetBackground);
            Object scrollObject = Class.forName("androidx.core.widget.NestedScrollView")
                .getConstructor(Context.class).newInstance(context);
            ViewGroup scrollView = (ViewGroup) scrollObject;
            root.addView(scrollView, createFrame(-1, Gravity.TOP, 0));
            LinearLayout contentLayout = new LinearLayout(context);
            contentLayout.setOrientation(LinearLayout.VERTICAL);
            scrollView.addView(contentLayout, createFrame(-2, Gravity.TOP, 0));
            View handle = new View(context);
            GradientDrawable handleBackground = new GradientDrawable();
            handleBackground.setCornerRadius(dp(2));
            handleBackground.setColor(themeColor("key_dialogTextGray3"));
            handle.setBackground(handleBackground);
            contentLayout.addView(handle, createLinear(36, 4,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 10, 0, 14));
            TextView titleView = new TextView(context);
            titleView.setText(QuantaStrings.getString(QuantaStrings.DURATION_TITLE, "Ban Duration"));
            titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
            titleView.setTypeface(boldTypeface());
            titleView.setTextColor(themeColor("key_dialogTextBlack"));
            contentLayout.addView(titleView,
                createLinear(-1, -2, Gravity.TOP, 16, 0, 16, 0));
            LinearLayout card = new LinearLayout(context);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(roundRectDrawable(dp(14),
                themeColor("key_windowBackgroundWhite")));
            contentLayout.addView(card, createLinear(-1, -2, Gravity.TOP, 16, 16, 16, 0));
            int now = (int) (System.currentTimeMillis() / 1000);
            final String[] labels = {
                QuantaStrings.getString(QuantaStrings.DURATION_FOREVER, "Forever"),
                QuantaStrings.getString(QuantaStrings.DURATION_DAY, "1 day"),
                QuantaStrings.getString(QuantaStrings.DURATION_WEEK, "1 week"),
                QuantaStrings.getString(QuantaStrings.DURATION_MONTH, "1 month"),
                QuantaStrings.getString(QuantaStrings.DURATION_CUSTOM, "Custom")
            };
            final int[] durations = {0, now + 86400, now + 7 * 86400, now + 30 * 86400, -1};
            final int[] pending = {0};
            final List<View> radioCells = new ArrayList<View>();
            Class<?> radioClass = Class.forName("org.telegram.ui.Cells.RadioCell");
            for (int index = 0; index < labels.length; index++) {
                final int optionIndex = index;
                final View radio = (View) radioClass.getConstructor(Context.class)
                    .newInstance(context);
                callMethod(radio, "setText", labels[index],
                    Boolean.valueOf(index == pending[0]), Boolean.FALSE);
                radioCells.add(radio);
                radio.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
                        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                        if (durations[optionIndex] == -1) {
                            callMethod(sheet, "dismiss");
                            showDatePicker(context, callback);
                            return;
                        }
                        pending[0] = optionIndex;
                        for (int cellIndex = 0; cellIndex < radioCells.size(); cellIndex++) {
                            callMethod(radioCells.get(cellIndex), "setChecked",
                                Boolean.valueOf(cellIndex == optionIndex), Boolean.TRUE);
                        }
                    }
                });
                card.addView(radio, createLinear(-1, -2, Gravity.TOP, 0, 0, 0, 0));
            }
            contentLayout.setPadding(0, 0, 0, dp(100));
            LinearLayout footer = new LinearLayout(context);
            footer.setOrientation(LinearLayout.HORIZONTAL);
            footer.setGravity(Gravity.CENTER_VERTICAL);
            footer.setBackgroundColor(themeColor("key_windowBackgroundGray"));
            footer.setPadding(dp(16), dp(12), dp(16), dp(28));
            root.addView(footer, createFrame(-2, Gravity.BOTTOM, 0));
            TextView saveView = new TextView(context);
            saveView.setText(QuantaStrings.getString(QuantaStrings.SAVE, "Save"));
            saveView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
            saveView.setTypeface(boldTypeface());
            saveView.setTextColor(themeColor("key_featuredStickers_buttonText"));
            saveView.setGravity(Gravity.CENTER);
            int saveColor = themeColor("key_featuredStickers_addButton");
            saveView.setBackground(roundRectDrawable(dp(25), saveColor));
            try {
                Object ripple = Class.forName("org.telegram.ui.ActionBar.Theme$AdaptiveRipple")
                    .getMethod("rect", int.class, float[].class)
                    .invoke(null, Integer.valueOf(saveColor),
                        new float[] {(float) dp(25)});
                if (ripple instanceof Drawable) {
                    saveView.setForeground((Drawable) ripple);
                }
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaJavaHooks", "showDurationSheet: caught Throwable", ignored);
            }
            saveView.setClickable(true);
            saveView.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    callback.onSelected(durations[pending[0]]);
                    callMethod(sheet, "dismiss");
                }
            });
            footer.addView(saveView,
                createLinear(-1, 50, Gravity.CENTER_VERTICAL, 0, 0, 0, 0));
            callMethod(sheet, "setCustomView", root);
            callMethod(sheet, "show");
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "showDurationSheet: caught Throwable", ignored);
        }
    }

    private static String localeString(String key, String resourceName) {
        try {
            Object result = Class.forName("org.telegram.messenger.LocaleController")
                .getMethod("getString", String.class, int.class)
                .invoke(null, key, Integer.valueOf(resourceId("string", resourceName)));
            return result == null ? null : String.valueOf(result);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "localeString: caught Throwable", t);
            return null;
        }
    }

    public static boolean registerDeleteDuration() {
        String className = "org.telegram.ui.Components.DeleteMessagesBottomSheet";
        boolean ok = register("deleteDurationFill", className, "fillItems", 2,
            new Hook() {
                @Override
                protected void afterHookedMethod(Param param) {
                    if (param.thisObject == null || param.args == null || param.args.length < 1
                        || !(param.args[0] instanceof List)
                        || !gated(21)) {
                        return;
                    }
                    try {
                        Object banOrRestrict = fieldValueOrNull(param.thisObject, "banOrRestrict");
                        boolean restrict = booleanField(param.thisObject, "restrict");
                        Object bannedRights = fieldValueOrNull(param.thisObject, "bannedRights");
                        if (banOrRestrict == null || bannedRights == null) {
                            return;
                        }
                        Object checksObject = fieldValueOrNull(banOrRestrict, "checks");
                        if (!(checksObject instanceof boolean[])) {
                            return;
                        }
                        boolean[] checks = (boolean[]) checksObject;
                        if (checks.length == 0 || !(checks[0] || restrict)) {
                            return;
                        }
                        Object untilObject = fieldValueOrNull(bannedRights, "until_date");
                        int untilDate = untilObject instanceof Number
                            ? ((Number) untilObject).intValue() : 0;
                        int now = (int) (System.currentTimeMillis() / 1000);
                        String value;
                        if (untilDate == 0
                            || Math.abs((long) untilDate - now) > 10L * 365 * 24 * 60 * 60) {
                            value = localeString("UserRestrictionsUntilForever",
                                "UserRestrictionsUntilForever");
                        } else {
                            Object formatted = Class.forName(
                                "org.telegram.messenger.LocaleController")
                                .getMethod("formatDateForBan", long.class)
                                .invoke(null, Long.valueOf(untilDate));
                            value = formatted == null ? null : String.valueOf(formatted);
                        }
                        Object item = Class.forName("org.telegram.ui.Components.UItem")
                            .getMethod("asButton", int.class, CharSequence.class,
                                CharSequence.class)
                            .invoke(null, Integer.valueOf(rightDuration),
                                localeString("UserRestrictionsDuration",
                                    "UserRestrictionsDuration"), value);
                        if (item != null) {
                            ((List) param.args[0]).add(item);
                        }
                    } catch (Throwable ignored) {
                        com.quanta.core.QuantaLog.e("QuantaJavaHooks", "afterHookedMethod: caught Throwable", ignored);
                    }
                }
            });
        ok = register("deleteDurationClick", className, "onClick", 5,
            new Hook() {
                @Override
                protected void beforeHookedMethod(Param param) {
                    if (param.thisObject == null || param.args == null || param.args.length < 1
                        || param.args[0] == null || !gated(21)) {
                        return;
                    }
                    Object id = fieldValueOrNull(param.args[0], "id");
                    if (!(id instanceof Number) || ((Number) id).intValue() != rightDuration) {
                        return;
                    }
                    Object contextObject = callMethod(param.thisObject, "getContext");
                    if (!(contextObject instanceof Context)) {
                        return;
                    }
                    final Object bannedRights = fieldValueOrNull(param.thisObject, "bannedRights");
                    final Object adapter = fieldValueOrNull(param.thisObject, "adapter");
                    showDurationSheet((Context) contextObject, new DurationCallback() {
                        @Override
                        public void onSelected(int duration) {
                            if (bannedRights != null) {
                                setFieldValue(bannedRights, "until_date",
                                    Integer.valueOf(duration));
                                if (adapter != null) {
                                    callMethod(adapter, "update", Boolean.TRUE);
                                }
                            }
                        }
                    });
                    param.setResult(null);
                }
            }) && ok;
        return ok;
    }

    private static synchronized boolean registerExact(String name, String className, String methodName,
            Class<?>[] parameterTypes, Hook hook) {
        if (registered.contains(name)) {
            return true;
        }
        try {
            Method target = Class.forName(className)
                .getDeclaredMethod(methodName, parameterTypes);
            target.setAccessible(true);
            return hookMember(name, target, hook);
        } catch (Throwable t) {
            if (skipAbsentExteraHook(name, className, t)) return true;
            com.quanta.core.QuantaLog.e("QuantaHooks", "register failed " + name, t);
            return false;
        }
    }

    public static boolean registerForwardConfirm() {
        return register("forwardConfirm", "org.telegram.ui.ChatActivity",
            "forwardMessages", 6,
            new Hook() {
                @Override
                protected void beforeHookedMethod(Param param) {
                    if (param.thisObject == null || !gated(5)) {
                        return;
                    }
                    try {
                        if (QuantaConfirmation.onBeforeForward(param.thisObject,
                                param.args, param.method)) {
                            param.setResult(null);
                        }
                    } catch (Throwable ignored) {
                        com.quanta.core.QuantaLog.e("QuantaJavaHooks", "beforeHookedMethod: caught Throwable", ignored);
                    }
                }
            });
    }

    public static boolean registerJoinConfirm() {
        return registerChatCreateView();
    }

    public static boolean registerDeeplink() {
        Hook hook = new Hook() {
                private Object pendingIntent;
                private Object pendingParam;
                private String pendingUrl;
                private Object proceedingIntent;

                @Override
                protected void beforeHookedMethod(Param param) {
                    try {
                        if (param.args == null || param.args.length < 1
                            || !(param.args[0] instanceof Intent)) {
                            return;
                        }
                        Intent intent = (Intent) param.args[0];
                        Uri data = intent.getData();
                        if (data == null) {
                            return;
                        }
                        String url = data.toString();
                        if (!gated(3)
                            && !gated(2)) {
                            return;
                        }
                        if (intent == proceedingIntent) {
                            return;
                        }
                        if (param.args.length < 6) {
                            return;
                        }
                        String action = intent.getAction();
                        if (action != null && action.toLowerCase().contains("voice")) {
                            return;
                        }
                        if (url.startsWith("tg://Quanta") || url.startsWith("tg://quanta")
                            || "tg://refresh".equals(url)
                            || "tg://restart".equals(url)
                            || "tg://log".equals(url)
                            || "tg://telegramid".equals(url)) {
                            return;
                        }
                        if (url.startsWith("tg://ayu/")) {
                            if (!gated(2)) {
                                return;
                            }
                            boolean excluded = "tg://ayu/prefs".equals(url)
                                || "tg://ayu/db_export".equals(url)
                                || "tg://ayu/db_import".equals(url);
                            deferDeeplink(intent, param, url, !excluded);
                            return;
                        }
                        if (url.startsWith("tg://")) {
                            if (!gated(3)) {
                                return;
                            }
                            deferDeeplink(intent, param, url, false);
                        }
                    } catch (Throwable t) {
                        com.quanta.core.QuantaLog.e("QuantaHooks", "deeplink hook failed", t);
                    }
                }

                private void deferDeeplink(final Intent intent, final Param param,
                        final String url, final boolean warning) {
                    param.setResult(Boolean.FALSE);
                    if (pendingParam != null) {
                        com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                            "[deeplink] duplicate blocked url=" + url
                                + " pending=" + pendingUrl);
                        return;
                    }
                    pendingIntent = intent;
                    pendingParam = param;
                    pendingUrl = url;
                    com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                        "[deeplink] deferred awaiting confirmation url=" + url);
                    QuantaClient.runUi(new Runnable() {
                        @Override
                        public void run() {
                            showDeeplinkDialog(url, warning);
                        }
                    });
                }

                private void showDeeplinkDialog(final String url, final boolean warning) {
                    try {
                        Object fragment = lastFragment();
                        Object activity = fragment == null ? null
                            : callMethod(fragment, "getParentActivity");
                        if (!(activity instanceof Context)
                                && pendingParam != null
                                && ((Param) pendingParam).thisObject instanceof Context) {
                            activity = ((Param) pendingParam).thisObject;
                        }
                        if (!(activity instanceof Context)) {
                            com.quanta.core.QuantaLog.w("QuantaJavaHooks",
                                "[deeplink] confirmation unavailable, cancelled url="
                                    + url);
                            cancelLink();
                            return;
                        }
                        Context context = (Context) activity;
                        Class<?> builderClass = Class.forName(
                            "org.telegram.ui.ActionBar.AlertDialog$Builder");
                        Object builder = builderClass.getConstructor(Context.class)
                            .newInstance(context);
                        Class<?> listenerClass = Class.forName(
                            "org.telegram.ui.ActionBar.AlertDialog$OnButtonClickListener");
                        if (warning) {
                            builderClass.getMethod("setTitle", CharSequence.class).invoke(builder,
                                QuantaStrings.getString(QuantaStrings.AYUGRAM_DEEPLINK_TITLE,
                                    "AyuGram Deep Link"));
                            builderClass.getMethod("setMessage", CharSequence.class).invoke(builder,
                                QuantaStrings.getString(QuantaStrings.AYUGRAM_DEEPLINK_MESSAGE,
                                    "This AyuGram link may redirect to auto-playing content with blocked controls."));
                            builderClass.getMethod("setPositiveButton", CharSequence.class,
                                listenerClass).invoke(builder,
                                QuantaStrings.getString(QuantaStrings.PROCEED_ANYWAY,
                                    "Proceed Anyway"),
                                dialogButtonListener(new Runnable() {
                                    @Override
                                    public void run() {
                                        proceedLink();
                                    }
                                }));
                        } else {
                            builderClass.getMethod("setTitle", CharSequence.class).invoke(builder,
                                QuantaStrings.getString(QuantaStrings.CONFIRM_DEEPLINK_TITLE,
                                    "Confirm Deep Link"));
                            String message = QuantaStrings.getString(
                                QuantaStrings.CONFIRM_DEEPLINK_MESSAGE,
                                "Do you really want to open this deep link?\n{url}");
                            builderClass.getMethod("setMessage", CharSequence.class).invoke(builder,
                                message.replace("{url}", url));
                            builderClass.getMethod("setPositiveButton", CharSequence.class,
                                listenerClass).invoke(builder,
                                QuantaStrings.getString(QuantaStrings.OPEN, "Open"),
                                dialogButtonListener(new Runnable() {
                                    @Override
                                    public void run() {
                                        proceedLink();
                                    }
                                }));
                        }
                        builderClass.getMethod("setNegativeButton", CharSequence.class,
                            listenerClass).invoke(builder,
                            QuantaStrings.getString(QuantaStrings.CANCEL, "Cancel"),
                            dialogButtonListener(new Runnable() {
                                @Override
                                public void run() {
                                    cancelLink();
                                }
                            }));
                        Object dialog = builderClass.getMethod("create").invoke(builder);
                        try {
                            Class<?> cancelClass = Class.forName(
                                "android.content.DialogInterface$OnCancelListener");
                            Object cancelListener = Proxy.newProxyInstance(
                                cancelClass.getClassLoader(), new Class<?>[]{cancelClass},
                                new InvocationHandler() {
                                    @Override
                                    public Object invoke(Object proxy, Method method,
                                            Object[] args) {
                                        Object objectResult = com.quanta.core.QuantaClient.proxyObjectMethod(proxy, method, args);
                                        if (objectResult != com.quanta.core.QuantaClient.proxyUnhandled) return objectResult;
                                        cancelLink();
                                        return com.quanta.core.QuantaClient.proxyDefault(method);
                                    }
                                });
                            dialog.getClass().getMethod("setOnCancelListener", cancelClass)
                                .invoke(dialog, cancelListener);
                        } catch (Throwable ignored) {
                            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "showDeeplinkDialog: caught Throwable", ignored);
                        }
                        dialog.getClass().getMethod("show").invoke(dialog);
                        com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                            "[deeplink] confirmation shown url=" + url);
                        try {
                            dialog.getClass().getMethod("setCanceledOnTouchOutside",
                                boolean.class).invoke(dialog, Boolean.FALSE);
                        } catch (Throwable ignored) {
                            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "showDeeplinkDialog: caught Throwable", ignored);
                        }
                    } catch (Throwable t) {
                        com.quanta.core.QuantaLog.e("QuantaJavaHooks",
                            "[deeplink] confirmation failed, cancelled url=" + url, t);
                        cancelLink();
                    }
                }

                private void proceedLink() {
                    Param param = (Param) pendingParam;
                    Object intent = pendingIntent;
                    String url = pendingUrl;
                    pendingIntent = null;
                    pendingParam = null;
                    pendingUrl = null;
                    if (param == null || intent == null) {
                        com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                            "[deeplink] confirm ignored, nothing pending");
                        return;
                    }
                    try {
                        com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                            "[deeplink] confirmed, opening once url=" + url);
                        Method method = (Method) param.method;
                        method.setAccessible(true);
                        proceedingIntent = intent;
                        method.invoke(param.thisObject, param.args);
                        com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                            "[deeplink] opened after confirmation url=" + url);
                    } catch (Throwable ignored) {
                        com.quanta.core.QuantaLog.e("QuantaJavaHooks",
                            "[deeplink] open after confirmation failed url=" + url,
                            ignored);
                    } finally {
                        proceedingIntent = null;
                    }
                }

                private void cancelLink() {
                    if (pendingParam != null) {
                        com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                            "[deeplink] cancelled, nothing opened url="
                                + pendingUrl);
                    }
                    pendingIntent = null;
                    pendingParam = null;
                    pendingUrl = null;
                }
        };
        return register("deeplink", "org.telegram.ui.LaunchActivity", "handleIntent", 7, hook);
    }

    public static boolean registerConfigAccountSwitch() {
        if (hookDisabled("configAccountSwitch")) {
            com.quanta.core.QuantaLog.i("QuantaHooks",
                "[client-api] account refresh disabled, observer kept for hidden folder rearm");
        }
        return registerAccountObserver();
    }

    private static volatile int documentIconId = -1;
    private static final Set<String> documentIconLogged =
        ConcurrentHashMap.newKeySet();

    public static boolean registerDocumentIcons() {
        try {
            android.content.Context context = appContext();
            if (context == null) {
                com.quanta.core.QuantaLog.e("QuantaHooks",
                    "[documentIcon] register failed: no context");
                return false;
            }
            int size = dp(96);
            com.caverock.androidsvg.SVG svg = com.caverock.androidsvg.SVG
                .getFromInputStream(new java.io.ByteArrayInputStream(
                    ("<svg width=\"24\" height=\"24\" viewBox=\"0 0 24 24\" fill=\"none\" xmlns=\"http://www.w3.org/2000/svg\">"
                    + "<path d=\"M17.5777 4.43152L15.5777 3.38197C13.8221 2.46066 12.9443 2 12 2C11.0557 2 10.1779 2.46066 8.42229 3.38197L6.42229 4.43152C4.64855 5.36234 3.6059 5.9095 2.95969 6.64132L12 11.1615L21.0403 6.64132C20.3941 5.9095 19.3515 5.36234 17.5777 4.43152Z\" fill=\"black\"/>"
                    + "<path d=\"M21.7484 7.96435L12.75 12.4635V21.904C13.4679 21.7252 14.2848 21.2965 15.5777 20.618L17.5777 19.5685C19.7294 18.4393 20.8052 17.8748 21.4026 16.8603C22 15.8458 22 14.5833 22 12.0585V11.9415C22 10.0489 22 8.86558 21.7484 7.96435Z\" fill=\"black\"/>"
                    + "<path d=\"M11.25 21.904V12.4635L2.25164 7.96434C2 8.86557 2 10.0489 2 11.9415V12.0585C2 14.5833 2 15.8458 2.5974 16.8603C3.19479 17.8748 4.27063 18.4393 6.42229 19.5685L8.42229 20.618C9.71524 21.2965 10.5321 21.7252 11.25 21.904Z\" fill=\"black\"/></svg>")
                    .getBytes(StandardCharsets.UTF_8)));
            svg.setDocumentWidth(size);
            svg.setDocumentHeight(size);
            Bitmap bitmap = Bitmap.createBitmap(size, size,
                Bitmap.Config.ARGB_8888);
            bitmap.setDensity(4 * context.getResources()
                .getDisplayMetrics().densityDpi);
            svg.renderToCanvas(new Canvas(bitmap));
            Drawable drawable = new BitmapDrawable(
                context.getResources(), bitmap);
            Method register = Class.forName(
                "com.exteragram.messenger.plugins.PluginsController")
                .getMethod("registerFileIcon", String.class, Drawable.class);
            for (String ext : new String[]{"qdex", "plugins", "quanta"}) {
                Object id = register.invoke(null, ext, drawable);
                documentIconId = id instanceof Number
                    ? ((Number) id).intValue() : -1;
                com.quanta.core.QuantaLog.i("QuantaHooks",
                    "[documentIcon] register ." + ext + " id="
                        + documentIconId + " intrinsic="
                        + drawable.getIntrinsicWidth() + "x"
                        + drawable.getIntrinsicHeight() + " dp24=" + dp(24));
            }
        } catch (Throwable t) {
            if (skipAbsentExteraHook("documentIcon",
                    "com.exteragram.messenger.plugins.PluginsController", t)) return true;
            com.quanta.core.QuantaLog.e("QuantaHooks",
                "[documentIcon] register failed", t);
            return false;
        }
        return register("documentIcon",
            "com.exteragram.messenger.ExteraFileHandler", "getFileIcon", 3,
            new Hook() {
                @Override
                protected void beforeHookedMethod(Param param) {
                    try {
                        if (documentIconId < 101 || param.args == null
                                || param.args.length < 2
                                || !(param.args[1] instanceof String)) {
                            return;
                        }
                        String name = (String) param.args[1];
                        boolean scoped = name.length() > 24
                            && name.regionMatches(true, 0,
                                "plugin settings-", 0, 16)
                            && name.regionMatches(true,
                                name.length() - 7, ".backup", 0, 7);
                        if (!scoped) {
                            if (name.length() > 4 && name.regionMatches(
                                    true, name.length() - 4, ".txt", 0, 4)
                                    && documentIconLogged.add("txt-skip")) {
                                com.quanta.core.QuantaLog.i("QuantaHooks",
                                    "[documentIcon] skip .txt " + name);
                            }
                            return;
                        }
                        param.setResult(Integer.valueOf(documentIconId));
                        String ext = "backup";
                        if (documentIconLogged.add(ext)) {
                            com.quanta.core.QuantaLog.i("QuantaHooks",
                                "[documentIcon] applied ." + ext
                                    + " id=" + documentIconId);
                        }
                    } catch (Throwable t) {
                        com.quanta.core.QuantaLog.e("QuantaHooks",
                            "[documentIcon] apply failed", t);
                    }
                }
            });
    }

    public static void unregisterDocumentIcons() {
        try {
            Method unregister = Class.forName(
                "com.exteragram.messenger.plugins.PluginsController")
                .getMethod("unregisterFileIcon", String.class);
            for (String ext : new String[]{"qdex", "plugins", "quanta"}) {
                unregister.invoke(null, ext);
            }
            documentIconId = -1;
            documentIconLogged.clear();
            com.quanta.core.QuantaLog.i("QuantaHooks",
                "[documentIcon] unregistered qdex/plugins/quanta");
        } catch (Throwable t) {
            if (!skipAbsentExteraHook("documentIcon",
                    "com.exteragram.messenger.plugins.PluginsController", t)) {
                com.quanta.core.QuantaLog.e("QuantaHooks",
                    "[documentIcon] unregister failed", t);
            }
        }
    }

    private static String installFilePathFromMessage(Object messageObject) {
        try {
            if (messageObject == null) {
                return null;
            }
            Class<?> paramsClass = Class.forName(
                "com.exteragram.messenger.plugins.ui.components.InstallPluginBottomSheet$PluginInstallParams");
            Object params = paramsClass.getMethod("of",
                Class.forName("org.telegram.messenger.MessageObject")).invoke(null, messageObject);
            if (params == null) {
                return null;
            }
            Object filePath = paramsClass.getMethod("getFilePath").invoke(params);
            return filePath == null ? null : filePath.toString();
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean hasShowInstallDialog(Class<?>[] parameterTypes) {
        try {
            Class.forName("com.exteragram.messenger.plugins.PluginsController")
                .getDeclaredMethod("showInstallDialog", parameterTypes);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean registerInstallPrompt() {
        try {
            Class<?> fragmentClass = Class.forName("org.telegram.ui.ActionBar.BaseFragment");
            Class<?> messageClass = Class.forName("org.telegram.messenger.MessageObject");
            Hook hook = new Hook() {
                @Override
                protected void beforeHookedMethod(Param param) {
                    try {
                        if (param.args == null || param.args.length < 2) {
                            return;
                        }
                        Object fragment = param.args[0];
                        Object messageObject = param.args[1];
                        String filePath;
                        if (param.args.length >= 3 && param.args[2] != null) {
                            filePath = param.args[2].toString();
                        } else {
                            filePath = installFilePathFromMessage(messageObject);
                        }
                        if (filePath == null || filePath.isEmpty()) {
                            return;
                        }
                        try {
                            Class.forName(
                                "com.quanta.permissions.QuantaPermissionsPage")
                                .getMethod("captureInstallSource", Object.class,
                                    String.class)
                                .invoke(null, messageObject, filePath);
                        } catch (Throwable t) {
                            com.quanta.core.QuantaLog.w("QuantaHooks",
                                "install source capture skipped: " + t);
                        }
                        if (installPromptInFlight.remove(filePath)) {
                            return;
                        }
                        if (fragment == null
                            || !"org.telegram.ui.ChatActivity".equals(
                                fragment.getClass().getName())) {
                            return;
                        }
                        if (!QuantaClient.pythonBool("nativeInstallPromptAllowed")) {
                            return;
                        }
                        Object[] icon = pluginIconFromFile(filePath);
                        pendingInstall.values().removeIf(entry -> entry.length < 3
                            || ((WeakReference<?>) entry[0]).get() == null
                            || ((WeakReference<?>) entry[1]).get() == null);
                        pendingInstall.put(filePath, new Object[]{
                            new WeakReference<Object>(fragment),
                            new WeakReference<Object>(messageObject), param.method});
                        param.setResult(null);
                        QuantaClient.python("nativeInstallPrompt", icon[0], icon[1], filePath);
                    } catch (Throwable t) {
                        com.quanta.core.QuantaLog.e("QuantaHooks",
                            "install prompt hook failed", t);
                    }
                }
            };
            Hook fileHook = new Hook() {
                @Override
                protected void beforeHookedMethod(Param param) {
                    try {
                        if (param.args == null || param.args.length < 2
                                || param.args[1] == null) {
                            return;
                        }
                        String filePath = param.args[1].toString();
                        if (filePath.isEmpty()) {
                            return;
                        }
                        Class.forName(
                            "com.quanta.permissions.QuantaPermissionsPage")
                            .getMethod("captureInstallSourceUnknown",
                                String.class)
                            .invoke(null, filePath);
                    } catch (Throwable t) {
                        com.quanta.core.QuantaLog.w("QuantaHooks",
                            "install source unknown capture skipped: " + t);
                    }
                }
            };
            Class<?>[] fileThreeArg = new Class<?>[]{
                fragmentClass, String.class, boolean.class};
            Class<?>[] fileTwoArg = new Class<?>[]{
                fragmentClass, String.class};
            if (hasShowInstallDialog(fileThreeArg)) {
                registerExact("installPromptFile",
                    "com.exteragram.messenger.plugins.PluginsController",
                    "showInstallDialog", fileThreeArg, fileHook);
            } else if (hasShowInstallDialog(fileTwoArg)) {
                registerExact("installPromptFile",
                    "com.exteragram.messenger.plugins.PluginsController",
                    "showInstallDialog", fileTwoArg, fileHook);
            }
            Class<?>[] threeArg = new Class<?>[]{fragmentClass, messageClass, String.class};
            Class<?>[] twoArg = new Class<?>[]{fragmentClass, messageClass};
            if (hasShowInstallDialog(threeArg)) {
                return registerExact("installPrompt",
                    "com.exteragram.messenger.plugins.PluginsController", "showInstallDialog",
                    threeArg, hook);
            }
            if (hasShowInstallDialog(twoArg)) {
                return registerExact("installPrompt",
                    "com.exteragram.messenger.plugins.PluginsController", "showInstallDialog",
                    twoArg, hook);
            }
            com.quanta.core.QuantaLog.w("QuantaHooks",
                "install prompt skipped: no showInstallDialog");
            return false;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaHooks", "register installPrompt failed", t);
            return false;
        }
    }

    public static void installPromptContinue(String filePath) {
        Object[] pending = pendingInstall.remove(filePath);
        if (pending == null || filePath == null) {
            return;
        }
        try {
            installPromptInFlight.add(filePath);
            Object fragment = ((WeakReference<?>) pending[0]).get();
            Object messageObject = ((WeakReference<?>) pending[1]).get();
            if (fragment == null || messageObject == null) {
                return;
            }
            Method method = (Method) pending[2];
            Object controller = Class.forName(
                "com.exteragram.messenger.plugins.PluginsController")
                .getMethod("getInstance").invoke(null);
            if (method.getParameterTypes().length == 2) {
                method.invoke(controller, fragment, messageObject);
            } else {
                method.invoke(controller, fragment, messageObject, filePath);
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaHooks", "install prompt continue failed", t);
        } finally {
            installPromptInFlight.remove(filePath);
        }
    }

    public static void installPromptDiscard(String filePath) {
        if (filePath == null) {
            return;
        }
        pendingInstall.remove(filePath);
    }

    private static Object[] pluginIconFromFile(String filePath) {
        String iconValue = null;
        String lowerPath = filePath == null ? "" : filePath.toLowerCase();
        try {
            if (!lowerPath.endsWith(".elyx") && !lowerPath.endsWith(".eaf")
                    && !lowerPath.endsWith(".plugins")) {
                throw new java.util.zip.ZipException("not a zip plugin");
            }
            ZipFile zipFile = new ZipFile(filePath);
            try {
                ZipEntry entry = zipFile.getEntry("metainfo.yml");
                if (entry != null) {
                    InputStream input = zipFile.getInputStream(entry);
                    BufferedReader reader = new BufferedReader(
                        new InputStreamReader(input, StandardCharsets.UTF_8));
                    String line;
                    while ((line = reader.readLine()) != null) {
                        String stripped = line.trim();
                        if (stripped.startsWith("icon:")) {
                            iconValue = stripped.substring(5).trim()
                                .replaceAll("^[\"']|[\"']$", "").trim();
                            break;
                        }
                    }
                    reader.close();
                }
            } finally {
                zipFile.close();
            }
        } catch (java.util.zip.ZipException ignored) {
            com.quanta.core.QuantaLog.w("QuantaJavaHooks",
                "pluginIconFromFile: not a zip, using source fallback " + filePath);
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.w("QuantaJavaHooks",
                "pluginIconFromFile: zip read failed, using source fallback "
                    + filePath + ": " + ignored);
        }
        if (iconValue == null) {
            try {
                BufferedReader reader = new BufferedReader(new FileReader(filePath));
                StringBuilder source = new StringBuilder();
                char[] buffer = new char[8192];
                int read;
                while ((read = reader.read(buffer)) != -1) {
                    source.append(buffer, 0, read);
                }
                reader.close();
                Matcher match = Pattern.compile(
                    "^__icon__\\s*=\\s*[\"']([^\"']+)[\"']",
                    Pattern.MULTILINE).matcher(source.toString());
                if (match.find()) {
                    iconValue = match.group(1).trim();
                }
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.w("QuantaJavaHooks",
                    "pluginIconFromFile: source icon read failed " + filePath
                        + ": " + ignored);
            }
        }
        if (iconValue == null) {
            return new Object[]{null, null};
        }
        Matcher packMatch = Pattern.compile("^([a-zA-Z][a-zA-Z0-9_]*)/(\\d+)$")
            .matcher(iconValue);
        if (!packMatch.matches()) {
            return new Object[]{null, null};
        }
        return new Object[]{packMatch.group(1),
            Integer.valueOf(Integer.parseInt(packMatch.group(2)))};
    }

    public static boolean registerRecordConfirm() {
        boolean confirm = register("recordConfirm", "org.telegram.messenger.MediaController",
            "stopRecording", 5,
            new Hook() {
                @Override
                protected void beforeHookedMethod(Param param) {
                    if (param.thisObject == null || !gated(7)) {
                        return;
                    }
                    try {
                        int send = param.args != null && param.args.length > 0
                            && param.args[0] instanceof Number
                            ? ((Number) param.args[0]).intValue() : 0;
                        if (QuantaConfirmation.onBeforeRecordStop(param.thisObject, send)) {
                            param.setResult(null);
                        }
                    } catch (Throwable ignored) {
                        com.quanta.core.QuantaLog.e("QuantaJavaHooks", "beforeHookedMethod: caught Throwable", ignored);
                    }
                }
            });
        boolean guard = register("recordInterfaceGuard", "org.telegram.ui.Components.ChatActivityEnterView",
            "updateRecordInterface", 2,
            new Hook() {
                @Override
                protected void beforeHookedMethod(Param param) {
                    try {
                        int state = param.args != null && param.args.length > 0
                            && param.args[0] instanceof Number
                            ? ((Number) param.args[0]).intValue() : -1;
                        if (param.thisObject != null && (fieldValueOrNull(param.thisObject, "delegate") == null
                                || QuantaConfirmation.onRecordInterfaceState(state))) {
                            param.setResult(null);
                        }
                    } catch (Throwable ignored) {
                        com.quanta.core.QuantaLog.e("QuantaJavaHooks", "beforeHookedMethod: caught Throwable", ignored);
                    }
                }
            });
        return confirm && guard;
    }

    private static void clearAutologinDomains() {
        try {
            int account = Class.forName("org.telegram.messenger.UserConfig")
                .getField("selectedAccount").getInt(null);
            Object instance = Class.forName("org.telegram.messenger.AccountInstance")
                .getMethod("getInstance", int.class)
                .invoke(null, Integer.valueOf(account));
            Object controller = instance.getClass()
                .getMethod("getMessagesController").invoke(instance);
            Object config = fieldValueOrNull(controller, "config");
            Object domains = config == null ? null
                : fieldValueOrNull(config, "autologinDomains");
            if (domains == null) {
                com.quanta.core.QuantaLog.w("QuantaJavaHooks",
                    "[auto-web-login] autologinDomains unavailable, clear skipped");
                return;
            }
            Object current = fieldValueOrNull(domains, "value");
            if (current instanceof Set && ((Set<?>) current).isEmpty()) {
                return;
            }
            setFieldValue(domains, "value", Collections.emptySet());
            Object cleared = fieldValueOrNull(domains, "value");
            if (cleared instanceof Set && ((Set<?>) cleared).isEmpty()) {
                com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                    "[auto-web-login] autologinDomains cleared");
            } else {
                com.quanta.core.QuantaLog.w("QuantaJavaHooks",
                    "[auto-web-login] autologinDomains clear failed");
            }
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "clearAutologinDomains: caught Throwable", ignored);
        }
    }

    public static boolean registerAutoWebLogin() {
        Hook hook = new Hook() {
            @Override
            protected void beforeHookedMethod(Param param) {
                if (gated(10)) {
                    clearAutologinDomains();
                }
            }
        };
        try {
            String className = "org.telegram.messenger.browser.Browser";
            Class<?> progress = Class.forName(
                "org.telegram.messenger.browser.Browser$Progress");
            boolean ok = registerExact("autoWebLoginSystem", className,
                "openUrlInSystemBrowser",
                new Class<?>[] {Context.class, String.class}, hook);
            ok = registerExact("autoWebLoginString", className, "openUrl",
                new Class<?>[] {Context.class, String.class}, hook) && ok;
            ok = registerExact("autoWebLoginUri", className, "openUrl",
                new Class<?>[] {Context.class, Uri.class}, hook) && ok;
            ok = registerExact("autoWebLoginStringBool", className, "openUrl",
                new Class<?>[] {Context.class, String.class, boolean.class}, hook) && ok;
            ok = registerExact("autoWebLoginUriBool", className, "openUrl",
                new Class<?>[] {Context.class, Uri.class, boolean.class}, hook) && ok;
            ok = registerExact("autoWebLoginStringBoolBool", className, "openUrl",
                new Class<?>[] {Context.class, String.class, boolean.class,
                    boolean.class}, hook) && ok;
            ok = registerExact("autoWebLoginUriBoolBool", className, "openUrl",
                new Class<?>[] {Context.class, Uri.class, boolean.class,
                    boolean.class}, hook) && ok;
            ok = registerExact("autoWebLoginUriProgress", className, "openUrl",
                new Class<?>[] {Context.class, Uri.class, boolean.class,
                    boolean.class, progress}, hook) && ok;
            ok = registerExact("autoWebLoginUriFull", className, "openUrl",
                new Class<?>[] {Context.class, Uri.class, boolean.class,
                    boolean.class, boolean.class, progress, String.class,
                    boolean.class, boolean.class, boolean.class}, hook) && ok;
            ok = registerExact("autoWebLoginUriFullAuth", className, "openUrl",
                new Class<?>[] {Context.class, Uri.class, boolean.class,
                    boolean.class, boolean.class, progress, String.class,
                    boolean.class, boolean.class, boolean.class, boolean.class},
                hook) && ok;
            ok = registerExact("autoWebLoginSystemAuth", className,
                "openUrlInSystemBrowser",
                new Class<?>[] {Context.class, String.class, boolean.class},
                hook) && ok;
            return ok;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaHooks", "register failed autoWebLogin", t);
            return false;
        }
    }

    private static boolean isGifDocument(Object document) {
        try {
            for (Method method : Class.forName("org.telegram.messenger.MessageObject")
                    .getDeclaredMethods()) {
                if (method.getName().equals("isGifDocument")
                    && method.getParameterTypes().length == 1
                    && method.getParameterTypes()[0].getName()
                        .equals("org.telegram.tgnet.TLRPC$Document")) {
                    method.setAccessible(true);
                    return Boolean.TRUE.equals(method.invoke(null, document));
                }
            }
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "isGifDocument: caught Throwable", ignored);
        }
        return false;
    }

    public static boolean registerGifSpoiler() {
        return register("gifSpoilerMenu", "org.telegram.ui.ContentPreviewViewer$1",
            "run", 0,
            new Hook() {
                @Override
                protected void afterHookedMethod(Param param) {
                    if (param.thisObject == null || !gated(24)) {
                        return;
                    }
                    try {
                        Object viewer = fieldValueOrNull(param.thisObject, "this$0");
                        if (viewer == null) {
                            return;
                        }
                        Object document = fieldValueOrNull(viewer, "currentDocument");
                        if (document == null || !isGifDocument(document)) {
                            return;
                        }
                        Object popupWindow = fieldValueOrNull(viewer, "popupWindow");
                        if (popupWindow == null) {
                            return;
                        }
                        Object previewMenu = callMethod(popupWindow, "getContentView");
                        if (previewMenu == null) {
                            return;
                        }
                        Object delegate = fieldValueOrNull(viewer, "delegate");
                        if (delegate == null) {
                            return;
                        }
                        QuantaGifMenu.insertSpoilerItem(viewer, previewMenu, delegate,
                            document);
                    } catch (Throwable ignored) {
                        com.quanta.core.QuantaLog.e("QuantaJavaHooks", "afterHookedMethod: caught Throwable", ignored);
                    }
                }
            });
    }

    private static boolean isExternalUrl(String url) {
        try {
            String authority = Uri.parse(url).getHost();
            if (authority == null || authority.length() == 0) {
                return false;
            }
            authority = authority.toLowerCase();
            String[] domains = {"t.me", "telegram.me", "telegram.dog",
                "telegram.org", "telegram.com"};
            for (String domain : domains) {
                if (authority.equals(domain) || authority.endsWith("." + domain)) {
                    return false;
                }
            }
            return true;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "isExternalUrl: caught Throwable", t);
            return true;
        }
    }

    public static boolean registerExternalLinks() {
        return register("externalLinks", "org.telegram.ui.ChatActivity",
            "processExternalUrl", 6,
            new Hook() {
                @Override
                protected void beforeHookedMethod(Param param) {
                    if (!gated(4) || param.args == null
                        || param.args.length < 5 || param.args[1] == null) {
                        return;
                    }
                    try {
                        String url = param.args[1] instanceof String
                            ? (String) param.args[1] : String.valueOf(param.args[1]);
                        if (url.length() > 0 && isExternalUrl(url)) {
                            param.args[4] = Boolean.TRUE;
                        }
                    } catch (Throwable ignored) {
                        com.quanta.core.QuantaLog.e("QuantaJavaHooks", "beforeHookedMethod: caught Throwable", ignored);
                    }
                }
            });
    }

    private static synchronized boolean registerConstructorExact(String name, String className,
            Class<?>[] parameterTypes, Hook hook) {
        if (registered.contains(name)) {
            return true;
        }
        try {
            Constructor<?> target = Class.forName(className)
                .getDeclaredConstructor(parameterTypes);
            target.setAccessible(true);
            return hookMember(name, target, hook);
        } catch (Throwable t) {
            if (skipAbsentExteraHook(name, className, t)) return true;
            com.quanta.core.QuantaLog.e("QuantaHooks", "register failed " + name, t);
            return false;
        }
    }

    private static int selectedAccount() throws Exception {
        return Class.forName("org.telegram.messenger.UserConfig")
            .getField("selectedAccount").getInt(null);
    }

    private static Object messagesController(int account) throws Exception {
        return Class.forName("org.telegram.messenger.MessagesController")
            .getMethod("getInstance", int.class)
            .invoke(null, Integer.valueOf(account));
    }

    public static boolean registerMessagePreview() {
        try {
            return registerConstructorExact("messagePreview",
                "org.telegram.ui.Components.MessagePreviewView",
                new Class<?>[] {Context.class,
                    Class.forName("org.telegram.ui.ChatActivity"),
                    Class.forName("org.telegram.ui.Components.blur3.BlurredBackgroundDrawableViewFactory"),
                    Class.forName("org.telegram.messenger.MessagePreviewParams"),
                    Class.forName("org.telegram.tlgen.TLGen_User"),
                    Class.forName("org.telegram.tlgen.TLGen_Chat"),
                    int.class,
                    Class.forName("org.telegram.ui.Components.MessagePreviewView$ResourcesDelegate"),
                    int.class, boolean.class},
                new Hook() {
                    @Override
                    protected void afterHookedMethod(Param param) {
                        if (param.thisObject == null || param.args == null
                            || param.args.length < 2 || param.args[1] == null
                            || !gated(27)) {
                            return;
                        }
                        QuantaPreviewSendButton.addSendButton(param.thisObject,
                            param.args[1]);
                    }
                });
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaHooks", "register failed messagePreview", t);
            return false;
        }
    }

    private static Object[] ownedMegagroup(long dialogId) {
        try {
            int account = selectedAccount();
            Object controller = messagesController(account);
            Object chat = controller.getClass().getMethod("getChat", Long.class)
                .invoke(controller, Long.valueOf(-dialogId));
            if (chat == null) {
                return null;
            }
            Object megagroup = Class.forName("org.telegram.messenger.ChatObject")
                .getMethod("isMegagroup",
                    Class.forName("org.telegram.tlgen.TLGen_Chat"))
                .invoke(null, chat);
            if (!Boolean.TRUE.equals(megagroup) || !booleanField(chat, "creator")) {
                return null;
            }
            Object userConfig = Class.forName("org.telegram.messenger.UserConfig")
                .getMethod("getInstance", int.class)
                .invoke(null, Integer.valueOf(account));
            Object currentUser = userConfig.getClass().getMethod("getCurrentUser")
                .invoke(userConfig);
            if (currentUser == null) {
                return null;
            }
            return new Object[] {controller, chat, currentUser};
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "ownedMegagroup: caught Throwable", t);
            return null;
        }
    }

    private static void insertPersonalSendAsPeer(Object[] args) {
        try {
            Object sendAsPeers = null;
            long dialogId = 0;
            for (Object arg : args) {
                if (arg == null) {
                    continue;
                }
                String className = arg.getClass().getName();
                if (className.indexOf("TLGen_channels_SendAsPeers") >= 0) {
                    sendAsPeers = arg;
                } else if (className.indexOf("ChatActivity") >= 0) {
                    Object id = callMethod(arg, "getDialogId");
                    if (id instanceof Number) {
                        dialogId = ((Number) id).longValue();
                    }
                }
            }
            if (sendAsPeers == null || dialogId == 0) {
                return;
            }
            Object[] found = ownedMegagroup(dialogId);
            if (found == null) {
                return;
            }
            long selfId = ((Number) fieldValue(found[2], "id")).longValue();
            Object peersObject = fieldValueOrNull(sendAsPeers, "peers");
            if (!(peersObject instanceof List)) {
                return;
            }
            List peers = (List) peersObject;
            for (Object peer : peers) {
                Object peerObject = peer == null ? null
                    : fieldValueOrNull(peer, "peer");
                Object userId = peerObject == null ? null
                    : fieldValueOrNull(peerObject, "user_id");
                if (userId instanceof Number
                    && ((Number) userId).longValue() == selfId) {
                    return;
                }
            }
            Object personalPeer = Class.forName(
                "org.telegram.tlgen.TLGen_SendAsPeer").newInstance();
            Object personalUser = Class.forName(
                "org.telegram.tlgen.TLGen_Peer_peerUser").newInstance();
            setFieldValue(personalUser, "user_id", Long.valueOf(selfId));
            setFieldValue(personalUser, "channel_id", Long.valueOf(0));
            setFieldValue(personalUser, "chat_id", Long.valueOf(0));
            setFieldValue(personalPeer, "peer", personalUser);
            peers.add(0, personalPeer);
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "insertPersonalSendAsPeer: caught Throwable", ignored);
        }
    }

    private static void syncSendAsAnonymous(Object[] args) {
        try {
            long dialogId = ((Number) args[0]).longValue();
            long peerId = ((Number) args[1]).longValue();
            Object[] found = ownedMegagroup(dialogId);
            if (found == null) {
                return;
            }
            Object adminRights = fieldValueOrNull(found[1], "admin_rights");
            if (adminRights == null) {
                return;
            }
            long selfId = ((Number) fieldValue(found[2], "id")).longValue();
            long chatId = ((Number) fieldValue(found[1], "id")).longValue();
            setFieldValue(adminRights, "anonymous",
                Boolean.valueOf(peerId != selfId));
            Object rank = found[0].getClass()
                .getMethod("getAdminRank", long.class, long.class)
                .invoke(found[0], Long.valueOf(chatId), Long.valueOf(selfId));
            Method setRole = findMethod(found[0].getClass(), "setUserAdminRole", 10);
            if (setRole != null) {
                setRole.invoke(found[0], new Object[] {Long.valueOf(chatId),
                    found[2], adminRights, rank, Boolean.FALSE, null,
                    Boolean.FALSE, Boolean.FALSE, null, null});
            }
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "syncSendAsAnonymous: caught Throwable", ignored);
        }
    }

    public static boolean registerSenderPopup() {
        Hook popupHook = new Hook() {
            @Override
            protected void afterHookedMethod(Param param) {
                if (param.args != null
                    && gated(36)) {
                    insertPersonalSendAsPeer(param.args);
                }
            }
        };
        boolean ok = false;
        try {
            String className = "org.telegram.ui.Components.SenderSelectPopup";
            ok = registerConstructorExact("senderPopup", className,
                new Class<?>[] {Context.class,
                    Class.forName("org.telegram.ui.ChatActivity"),
                    Class.forName("org.telegram.messenger.MessagesController"),
                    boolean.class,
                    Class.forName("org.telegram.tlgen.TLGen_Peer"),
                    Class.forName("org.telegram.tlgen.TLGen_channels_SendAsPeers"),
                    Class.forName("org.telegram.ui.Components.SenderSelectPopup$OnSelectCallback"),
                    Class.forName("org.telegram.ui.ActionBar.Theme$ResourcesProvider")},
                popupHook);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaHooks", "register failed senderPopup", t);
        }
        ok = register("setDefaultSendAs",
            "org.telegram.messenger.MessagesController", "setDefaultSendAs", 2,
            new Hook() {
                @Override
                protected void afterHookedMethod(Param param) {
                    if (param.args == null || param.args.length < 2
                        || param.args[0] == null || param.args[1] == null
                        || !gated(36)) {
                        return;
                    }
                    syncSendAsAnonymous(param.args);
                }
            }) && ok;
        return ok;
    }

    private static boolean isMainDialogs(Object dialogs) {
        Object folderId = fieldValueOrNull(dialogs, "folderId");
        Object communityId = fieldValueOrNull(dialogs, "communityId");
        Object onlySelect = fieldValueOrNull(dialogs, "onlySelect");
        return folderId instanceof Number
            && ((Number) folderId).intValue() == 0
            && communityId instanceof Number
            && ((Number) communityId).longValue() == 0
            && !Boolean.TRUE.equals(onlySelect);
    }

    public static boolean registerHiddenFolders() {
        QuantaHiddenFolders.resetRebuildState();
        boolean tab = registerRaw("hiddenFolderTab",
            "org.telegram.ui.Components.FilterTabsView", "addTab", 8,
            chain -> {
                try {
                    int index = ((Number) chain.arg(0)).intValue();
                    int stableId = ((Number) chain.arg(1)).intValue();
                    if (QuantaHiddenFolders.isHiddenTab(index, stableId,
                            chain.arg(2),
                            Boolean.TRUE.equals(chain.arg(6)))) {
                        return null;
                    }
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.e("QuantaHooks",
                        "[hiddenfolders] tab hook failed", t);
                }
                return chain.proceed();
            });
        boolean selected = register("hiddenFolderSelected",
            "org.telegram.ui.DialogsActivity", "updateFilterTabs", 2,
            new Hook(10000) {
                @Override
                protected void beforeHookedMethod(Param param) {
                    hiddenTabsWereSame = false;
                }

                @Override
                protected void afterHookedMethod(Param param) {
                    trackHiddenFolderRoot(fieldValueOrNull(param.thisObject,
                        "fragmentView"));
                    QuantaHiddenFolders.applyExternalBarVisibility(
                        fieldValueOrNull(param.thisObject, "fragmentView"),
                        "updateFilterTabs");
                    try {
                        boolean tabsWereSame = hiddenTabsWereSame;
                        hiddenTabsWereSame = false;
                        Object tabs = fieldValueOrNull(param.thisObject,
                            "filterTabsView");
                        Object right = fieldValueOrNull(param.thisObject,
                            "rightSlidingDialogContainer");
                        boolean main = tabs != null
                            && isMainDialogs(param.thisObject)
                            && !Boolean.TRUE.equals(fieldValueOrNull(
                                param.thisObject, "inPreviewMode"))
                            && !Boolean.TRUE.equals(fieldValueOrNull(
                                param.thisObject, "searchIsShowed"))
                            && (right == null
                                || !callBoolean(right, "hasFragment"));
                        int hidden = main
                            ? QuantaHiddenFolders.markRebuildApplied(
                                param.thisObject)
                            : QuantaHiddenFolders.activeHiddenCount();
                        if (hidden == 0) {
                            return;
                        }
                        Object pagesValue = fieldValueOrNull(param.thisObject,
                            "viewPages");
                        if (tabs == null || !(pagesValue instanceof Object[])) {
                            return;
                        }
                        Object[] pages = (Object[]) pagesValue;
                        if (pages.length == 0 || pages[0] == null) {
                            return;
                        }
                        int selectedType = ((Number) fieldValue(
                            pages[0], "selectedType")).intValue();
                        java.util.ArrayList<org.telegram.messenger.MessagesController.DialogFilter> filters =
                            QuantaHiddenFolders.dialogFilters();
                        if (selectedType < 0 || selectedType >= filters.size()) {
                            return;
                        }
                        if (!QuantaHiddenFolders.isHidden(
                                filters.get(selectedType))) {
                            if (tabsWereSame) {
                                return;
                            }
                            Object localId = fieldValueOrNull(
                                filters.get(selectedType), "localId");
                            int stableId = filters.get(selectedType).isDefault()
                                ? 0 : localId instanceof Number
                                    ? ((Number) localId).intValue() : -1;
                            if (stableId >= 0) {
                                Method select = findMethod(tabs.getClass(),
                                    "selectTabWithStableId", 1);
                                if (select != null) {
                                    select.invoke(tabs,
                                        Integer.valueOf(stableId));
                                }
                            }
                            return;
                        }
                        Method tabsCount = findMethod(tabs.getClass(),
                            "getTabsCount", 0);
                        Method getTab = findMethod(tabs.getClass(), "getTab", 1);
                        if (tabsCount == null || getTab == null) {
                            return;
                        }
                        int count = ((Number) tabsCount.invoke(tabs)).intValue();
                        if (count == 0) {
                            return;
                        }
                        Object tab = getTab.invoke(tabs, Integer.valueOf(0));
                        Object delegate = fieldValueOrNull(tabs, "delegate");
                        if (tab == null || delegate == null) {
                            return;
                        }
                        Method onPageSelected = findMethod(
                            delegate.getClass(), "onPageSelected", 2);
                        if (onPageSelected == null) {
                            return;
                        }
                        onPageSelected.invoke(delegate, tab, Boolean.FALSE);
                        com.quanta.core.QuantaLog.i("QuantaHooks",
                            "[hiddenfolders] selected folder hidden, switched to first visible tab");
                    } catch (Throwable t) {
                        com.quanta.core.QuantaLog.e("QuantaHooks",
                            "[hiddenfolders] selected switch failed", t);
                    }
                }
            });
        register("hiddenFolderSame",
            "org.telegram.ui.DialogsActivity", "areFilterTabsSame", 1,
            new Hook() {
                @Override
                protected void beforeHookedMethod(Param param) {
                    int state = QuantaHiddenFolders.tabState(
                        param.thisObject);
                    hiddenTabsWereSame = state > 0;
                    if (state >= 0) {
                        if (state == 0) {
                            com.quanta.core.QuantaLog.i("QuantaHooks",
                                "[hiddenfolders] rebuild forced");
                        }
                        param.setResult(Boolean.valueOf(state > 0));
                    }
                }
            });
        boolean reorder = register("hiddenFolderReorder",
            "org.telegram.ui.Components.FilterTabsView$ListAdapter",
            "swapElements", 2,
            new Hook() {
                @Override
                protected void beforeHookedMethod(Param param) {
                    if (QuantaHiddenFolders.hasActiveHidden()) {
                        com.quanta.core.QuantaLog.i("QuantaHooks",
                            "[hiddenfolders] reorder blocked while folders hidden");
                        param.setResult(null);
                    }
                }
            });
        register("hiddenFolderFinish",
            "org.telegram.ui.Components.FilterTabsView", "finishAddingTabs", 1,
            new Hook(10000) {
                @Override
                protected void beforeHookedMethod(Param param) {
                    try {
                        Method tabsCount = findMethod(
                            param.thisObject.getClass(), "getTabsCount", 0);
                        int count = tabsCount == null ? -1
                            : ((Number) tabsCount.invoke(
                                param.thisObject)).intValue();
                        if (count == 0
                                && QuantaHiddenFolders.hasActiveHidden()) {
                            com.quanta.core.QuantaLog.e("QuantaHooks",
                                "[hiddenfolders] all tabs hidden, skipping finishAddingTabs");
                            param.setResult(null);
                        }
                    } catch (Throwable t) {
                        com.quanta.core.QuantaLog.e("QuantaHooks",
                            "[hiddenfolders] finish guard failed", t);
                    }
                }

                @Override
                protected void afterHookedMethod(Param param) {
                    trackHiddenFolderRoot(param.thisObject);
                    if (param.thisObject instanceof android.view.View) {
                        QuantaHiddenFolders.applyExternalBarVisibility(
                            param.thisObject, "finishAddingTabs");
                    }
                }
            });
        boolean notification;
        try {
            notification = registerHiddenFolderObserver(selectedAccount());
        } catch (Throwable t) {
            notification = false;
            com.quanta.core.QuantaLog.e("QuantaHooks",
                "[client-api] hidden folder observer account failed", t);
        }
        boolean resume = registerDialogsResume();
        com.quanta.core.QuantaLog.i("QuantaHooks",
            "[hiddenfolders] hooks registered tab=" + tab + " selected=" + selected
                + " reorder=" + reorder + " resume=" + resume
                + " notification=" + notification);
        if (tab && selected) {
            QuantaHiddenFolders.requestRebuild("hooksReady");
        }
        return tab && selected && resume;
    }

    public static boolean registerShareFolders() {
        return register("shareFolders", "org.telegram.ui.ActionBar.BottomSheet",
            "show", 0,
            new Hook() {
                @Override
                protected void afterHookedMethod(Param param) {
                    if (param.thisObject == null
                        || !gated(37)) {
                        return;
                    }
                    try {
                        if (!Class.forName(
                                "org.telegram.ui.Components.ShareAlert")
                                .isInstance(param.thisObject)) {
                            return;
                        }
                        synchronized (shareFoldersProcessed) {
                            if (shareFoldersProcessed.containsKey(param.thisObject)) {
                                return;
                            }
                            shareFoldersProcessed.put(param.thisObject,
                                Boolean.TRUE);
                        }
                        if (ShareFolders.addFolderTabs(param.thisObject)) {
                            registerShareMeasureHook(param.thisObject);
                        }
                    } catch (Throwable ignored) {
                        com.quanta.core.QuantaLog.e("QuantaJavaHooks", "afterHookedMethod: caught Throwable", ignored);
                    }
                }
            });
    }

    private static void registerShareMeasureHook(Object shareAlert) {
        try {
            Object container = fieldValue(shareAlert, "containerView");
            if (container == null) {
                return;
            }
            Method target = null;
            for (Class<?> c = container.getClass(); c != null && target == null;
                 c = c.getSuperclass()) {
                try {
                    target = c.getDeclaredMethod("onMeasure", int.class, int.class);
                } catch (NoSuchMethodException ignored) {
                }
            }
            if (target == null) {
                return;
            }
            target.setAccessible(true);
            hookMemberRaw("shareFoldersMeasure", target, 50, chain -> {
                Object result = chain.proceed();
                if (chain.getThisObject() != null
                        && gated(37)) {
                    ShareFolders.onContainerMeasure(chain.getThisObject());
                }
                return result;
            });
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.w("QuantaHooks",
                "share measure hook failed", t);
        }
    }

    public static boolean registerNonClickablePreview() {
        boolean ok = false;
        try {
            ok = registerExact("nonClickablePresent",
                "org.telegram.ui.ActionBar.BaseFragment",
                "presentFragmentAsPreviewWithMenu",
                new Class<?>[] {
                    Class.forName("org.telegram.ui.ActionBar.BaseFragment"),
                    Class.forName("org.telegram.ui.ActionBar.ActionBarPopupWindow$ActionBarPopupWindowLayout")},
                new Hook() {
                    @Override
                    protected void afterHookedMethod(Param param) {
                        if (param.thisObject == null || param.args == null
                            || param.args.length < 2 || param.args[0] == null
                            || param.args[1] == null
                            || !gated(30)) {
                            return;
                        }
                        QuantaPreviewLock.onPreviewShown(param.thisObject,
                            param.args[0], param.args[1]);
                    }
                });
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaHooks", "register failed nonClickablePresent", t);
        }
        try {
            Method dispatch = Class.forName(
                "org.telegram.ui.ChatActivity$ChatActivityFragmentView")
                .getDeclaredMethod("dispatchTouchEvent", MotionEvent.class);
            dispatch.setAccessible(true);
            ok = hookMemberRaw("nonClickableDispatch", dispatch, 50,
                chain -> {
                if (chain.getThisObject() != null
                        && gated(30)) {
                    QuantaPreviewLock.onDispatchTouch(chain.getThisObject());
                }
                    return chain.proceed();
                }) && ok;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaHooks",
                "register failed nonClickableDispatch", t);
            ok = false;
        }
        return ok;
    }

    public static boolean registerMutualContact() {
        boolean ok = register("mutualContactRows",
            "org.telegram.ui.ProfileActivity", "updateRowsIds", 0,
            new Hook(0) {
                @Override
                protected void afterHookedMethod(Param param) {
                    if (param.thisObject != null
                        && gated(18)) {
                        QuantaMutualContact.onUpdateRowsIds(param.thisObject);
                    }
                }
            });
        ok = register("mutualContactType",
            "org.telegram.ui.ProfileActivity$ListAdapter", "getItemViewType", 1,
            new Hook(0) {
                @Override
                protected void beforeHookedMethod(Param param) {
                    if (param.thisObject == null || param.args == null
                        || param.args.length < 1
                        || !(param.args[0] instanceof Number)
                        || !gated(18)) {
                        return;
                    }
                    int viewType = QuantaMutualContact.getItemViewType(
                        param.thisObject,
                        ((Number) param.args[0]).longValue());
                    if (viewType != -1) {
                        param.setResult(Integer.valueOf(viewType));
                    }
                }
            }) && ok;
        ok = registerProfileBind() && ok;
        return ok;
    }

    private static void showCopyBulletin(Object fragment, String text) {
        try {
            Class<?> factoryClass = Class.forName(
                "org.telegram.ui.Components.BulletinFactory");
            Class<?> fragmentClass = Class.forName(
                "org.telegram.ui.ActionBar.BaseFragment");
            Object factory = factoryClass.getMethod("of", fragmentClass)
                .invoke(null, fragment);
            Object bulletin = factory.getClass()
                .getMethod("createSimpleBulletin", int.class, CharSequence.class)
                .invoke(factory, Integer.valueOf(resourceId("raw", "copy")), text);
            bulletin.getClass().getMethod("show", boolean.class)
                .invoke(bulletin, Boolean.TRUE);
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "showCopyBulletin: caught Throwable", ignored);
        }
    }

    private static void copyToClipboard(String text) {
        try {
            Class.forName("org.telegram.messenger.AndroidUtilities")
                .getMethod("addToClipboard", CharSequence.class)
                .invoke(null, text);
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "copyToClipboard: caught Throwable", ignored);
        }
    }

    private static boolean registerProfileBind() {
        return registerRaw("profileBind",
            "org.telegram.ui.ProfileActivity$ListAdapter", "onBindViewHolder", 2,
            0, chain -> {
                Object result = chain.proceed();
                if (chain.getThisObject() != null
                        && chain.arg(1) instanceof Number) {
                    long position = ((Number) chain.arg(1)).longValue();
                    if (gated(18)) {
                        QuantaMutualContact.onBindViewHolder(
                            chain.getThisObject(), chain.arg(0), position);
                    }
                    if (chain.arg(0) != null
                            && gated(39)) {
                        bindUsernameRow(chain.getThisObject(), chain.arg(0),
                            (int) position);
                    }
                }
                return result;
            });
    }

    private static volatile Field usernameThisField;
    private static volatile Field usernameRowField;
    private static volatile Field usernameUserField;
    private static volatile Field usernameChatField;
    private static volatile Field usernameAccountField;
    private static volatile Field usernameItemViewField;
    private static volatile Class<?> textDetailCellClass;
    private static volatile Method getChatMethod;
    private static volatile Method getPublicUsernameMethod;
    private static volatile Method setTextAndValueMethod;
    private static volatile Method themeGetColorMethod;
    private static volatile Method themeSelectorMethod;
    private static volatile int themeListSelectorKey = Integer.MIN_VALUE;

    private static Field cachedField(Field cached, Object target, String name)
            throws Exception {
        if (cached != null) {
            return cached;
        }
        for (Class<?> c = target.getClass(); c != null; c = c.getSuperclass()) {
            try {
                Field field = c.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException ignored) {
            }
        }
        throw new NoSuchFieldException(name);
    }

    private static void bindUsernameRow(Object adapter, Object holder,
            int position) {
        try {
            usernameThisField = cachedField(usernameThisField, adapter, "this$0");
            Object profileActivity = usernameThisField.get(adapter);
            if (profileActivity == null) {
                return;
            }
            usernameRowField = cachedField(usernameRowField, profileActivity,
                "usernameRow");
            int usernameRow = usernameRowField.getInt(profileActivity);
            if (position != usernameRow) {
                usernameItemViewField = cachedField(usernameItemViewField, holder,
                    "itemView");
                Object recycled = usernameItemViewField.get(holder);
                if (recycled instanceof View) {
                    QuantaClient.restoreListeners((View) recycled);
                }
                return;
            }
            usernameUserField = cachedField(usernameUserField, profileActivity,
                "userId");
            usernameChatField = cachedField(usernameChatField, profileActivity,
                "chatId");
            long userId = usernameUserField.getLong(profileActivity);
            long chatId = usernameChatField.getLong(profileActivity);
            if (userId != 0 || chatId == 0) {
                return;
            }
            usernameAccountField = cachedField(usernameAccountField,
                profileActivity, "currentAccount");
            int account = usernameAccountField.getInt(profileActivity);
            Object controller = messagesController(account);
            if (getChatMethod == null) {
                getChatMethod = controller.getClass()
                    .getMethod("getChat", Long.class);
            }
            Object chat = getChatMethod.invoke(controller, Long.valueOf(chatId));
            if (chat == null) {
                return;
            }
            if (getPublicUsernameMethod == null) {
                getPublicUsernameMethod = Class.forName(
                        "org.telegram.messenger.ChatObject")
                    .getMethod("getPublicUsername",
                        Class.forName("org.telegram.tlgen.TLGen_Chat"));
            }
            Object usernameObject = getPublicUsernameMethod.invoke(null, chat);
            if (usernameObject == null
                || String.valueOf(usernameObject).length() == 0) {
                return;
            }
            usernameItemViewField = cachedField(usernameItemViewField, holder,
                "itemView");
            Object viewObject = usernameItemViewField.get(holder);
            if (textDetailCellClass == null) {
                textDetailCellClass = Class.forName(
                    "org.telegram.ui.Cells.TextDetailCell");
            }
            if (!(viewObject instanceof View)
                || !textDetailCellClass.isInstance(viewObject)) {
                return;
            }
            View view = (View) viewObject;
            final String username = String.valueOf(usernameObject);
            if (setTextAndValueMethod == null) {
                setTextAndValueMethod = findMethod(view.getClass(),
                    "setTextAndValue", 3);
            }
            if (setTextAndValueMethod != null) {
                setTextAndValueMethod.invoke(view, "@" + username,
                    localeString("Username", "Username"), Boolean.TRUE);
            }
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "bindUsernameRow: caught Throwable", ignored);
        }
    }

    public static boolean registerUnifyUsername() {
        boolean ok = register("unifyUsernameClick",
            "org.telegram.ui.ProfileActivity", "processOnClickOrPress", 5,
            new Hook() {
                @Override
                protected void beforeHookedMethod(Param param) {
                    if (param.thisObject == null || param.args == null
                        || param.args.length < 1
                        || !(param.args[0] instanceof Number)
                        || !gated(39)) {
                        return;
                    }
                    try {
                        int position = ((Number) param.args[0]).intValue();
                        int usernameRow = ((Number) fieldValue(param.thisObject,
                            "usernameRow")).intValue();
                        int setUsernameRow = ((Number) fieldValue(
                            param.thisObject, "setUsernameRow")).intValue();
                        if (position != usernameRow
                            && position != setUsernameRow) {
                            return;
                        }
                        long userId = ((Number) fieldValue(param.thisObject,
                            "userId")).longValue();
                        long chatId = ((Number) fieldValue(param.thisObject,
                            "chatId")).longValue();
                        if (userId != 0 || chatId == 0) {
                            return;
                        }
                        int account = ((Number) fieldValue(param.thisObject,
                            "currentAccount")).intValue();
                        Object controller = messagesController(account);
                        Object chat = callExact(controller, "getChat",
                            new Class<?>[] {Long.class},
                            Long.valueOf(chatId));
                        Object usernameObject = chat == null ? null
                            : Class.forName(
                                "org.telegram.messenger.ChatObject")
                                .getMethod("getPublicUsername",
                                    Class.forName(
                                        "org.telegram.tlgen.TLGen_Chat"))
                                .invoke(null, chat);
                        if (usernameObject == null
                            || String.valueOf(usernameObject).length() == 0) {
                            return;
                        }
                        String username = String.valueOf(usernameObject);
                        boolean longPress = param.args.length > 4
                            && Boolean.TRUE.equals(param.args[4]);
                        com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                            "[username] tap longPress=" + longPress);
                        if (longPress && param.args.length > 1
                            && param.args[1] instanceof View) {
                            ((View) param.args[1]).performHapticFeedback(
                                HapticFeedbackConstants.LONG_PRESS,
                                HapticFeedbackConstants
                                    .FLAG_IGNORE_GLOBAL_SETTING);
                        }
                        copyToClipboard(longPress
                            ? "https://t.me/" + username
                            : "@" + username);
                        showCopyBulletin(param.thisObject, localeString(
                            longPress ? "LinkCopied" : "UsernameCopied",
                            longPress ? "LinkCopied" : "UsernameCopied"));
                        param.setResult(Boolean.TRUE);
                    } catch (Throwable ignored) {
                        com.quanta.core.QuantaLog.e("QuantaJavaHooks", "beforeHookedMethod: caught Throwable", ignored);
                    }
                }
            });
        ok = registerProfileBind() && ok;
        return ok;
    }

    public static boolean registerUserSearch() {
        return register("userSearch",
            "org.telegram.ui.Adapters.MentionsAdapter",
            "searchUsernameOrHashtag", 5,
            new Hook() {
                private Object pendingUser;
                private Object pendingChat;
                private final Handler handler =
                    new Handler(Looper.getMainLooper());
                private Runnable pendingSelect;

                private void cancelPending() {
                    pendingUser = null;
                    pendingChat = null;
                    if (pendingSelect != null) {
                        QuantaClient.removeCallbacks(handler, pendingSelect);
                        pendingSelect = null;
                    }
                }

                @Override
                protected void beforeHookedMethod(Param param) {
                    boolean forSearch = param.args != null
                        && param.args.length > 4
                        && Boolean.TRUE.equals(param.args[4]);
                    if (!forSearch) {
                        return;
                    }
                    cancelPending();
                    if (!gated(33)) {
                        return;
                    }
                    try {
                        if (param.args[0] == null) {
                            return;
                        }
                        String text = String.valueOf(param.args[0]).trim();
                        if (text.startsWith("@")) {
                            text = text.substring(1);
                        }
                        boolean digits = text.length() > 0 && text.length() <= 20;
                        for (int index = 0; digits && index < text.length();
                                index++) {
                            digits = Character.isDigit(text.charAt(index));
                        }
                        if (!digits) {
                            return;
                        }
                        long userId = Long.parseLong(text);
                        Object controller = messagesController(selectedAccount());
                        Object user = controller.getClass()
                            .getMethod("getUser", Long.class)
                            .invoke(controller, Long.valueOf(userId));
                        Object chat = controller.getClass()
                            .getMethod("getChat", Long.class)
                            .invoke(controller, Long.valueOf(userId));
                        if (chat == null && text.startsWith("100")
                            && text.length() > 10) {
                            chat = controller.getClass()
                                .getMethod("getChat", Long.class)
                                .invoke(controller,
                                    Long.valueOf(Long.parseLong(
                                        text.substring(3))));
                        }
                        if (user != null) {
                            pendingUser = user;
                        } else if (chat != null) {
                            pendingChat = chat;
                        }
                    } catch (Throwable ignored) {
                        com.quanta.core.QuantaLog.e("QuantaJavaHooks", "beforeHookedMethod: caught Throwable", ignored);
                    }
                }

                @Override
                protected void afterHookedMethod(Param param) {
                    final Object user = pendingUser;
                    final Object chat = pendingChat;
                    pendingUser = null;
                    pendingChat = null;
                    if ((user == null && chat == null)
                        || !gated(33)) {
                        return;
                    }
                    final Object chatActivity = param.thisObject == null
                        ? null
                        : fieldValueOrNull(param.thisObject,
                            "parentFragment");
                    if (chatActivity == null) {
                        return;
                    }
                    if (pendingSelect != null) {
                        QuantaClient.removeCallbacks(handler, pendingSelect);
                    }
                    pendingSelect = new Runnable() {
                        @Override
                        public void run() {
                            pendingSelect = null;
                            if (!gated(33)
                                || !Boolean.TRUE.equals(fieldValueOrNull(
                                    chatActivity, "searchingForUser"))
                                || callMethod(chatActivity,
                                    "getParentActivity") == null) {
                                return;
                            }
                            try {
                                Method search = chatActivity.getClass()
                                    .getDeclaredMethod("searchUserMessages",
                                        Class.forName(
                                            "org.telegram.tlgen.TLGen_User"),
                                        Class.forName(
                                            "org.telegram.tlgen.TLGen_Chat"));
                                search.setAccessible(true);
                                search.invoke(chatActivity,
                                    new Object[] {user, chat});
                            } catch (Throwable ignored) {
                                com.quanta.core.QuantaLog.e("QuantaJavaHooks", "afterHookedMethod: caught Throwable", ignored);
                            }
                        }
                    };
                    QuantaClient.postDelayed(handler, pendingSelect, 500);
                }
            });
    }

    private static long configLong(String key, long fallback) {
        loadConfig();
        Object value = QuantaConfig.get(key);
        return value instanceof Number ? ((Number) value).longValue() : fallback;
    }

    private static Context recentContext() {
        try {
            Object fragment = lastFragment();
            Object activity = fragment == null ? null
                : callMethod(fragment, "getParentActivity");
            if (activity instanceof Context) {
                return (Context) activity;
            }
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "recentContext: caught Throwable", ignored);
        }
        return appContext();
    }

    private static void applyRecentLongPress() {
        if (!gated(50)) {
            return;
        }
        try {
            Object fragment = lastFragment();
            Object activity = fragment == null ? null
                : callMethod(fragment, "getParentActivity");
            Object layout = activity == null ? null
                : callMethod(activity, "getActionBarLayout");
            Object stack = layout == null ? null
                : callMethod(layout, "getFragmentStack");
            Class<?> mainTabs = Class.forName("org.telegram.ui.MainTabsActivity");
            if (stack instanceof List) {
                for (Object item : (List<?>) stack) {
                    if (mainTabs.isInstance(item)) {
                        QuantaRecentChats.installLongPress(item);
                        break;
                    }
                }
            }
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "applyRecentLongPress: caught Throwable", ignored);
        }
    }

    private static boolean registerItemOptionsShow() {
        return register("itemOptionsShow",
            "org.telegram.ui.Components.ItemOptions", "show", 0,
            new Hook() {
                @Override
                protected void beforeHookedMethod(Param param) {
                    if (param.thisObject != null
                            && gated(50)) {
                        Object fragment = fieldValueOrNull(param.thisObject, "fragment");
                        if (fragment != null) {
                            QuantaRecentChats.injectMenuItem(param.thisObject, fragment);
                        }
                    }
                    Object alert = sleepTimerAlert == null ? null
                        : sleepTimerAlert.get();
                    if (sleepTimerInMenu && param.thisObject != null
                            && alert != null
                            && gated(38)) {
                        QuantaSleepTimer.onItemOptionsShowing(
                            alert, param.thisObject);
                    }
                }
            });
    }

    public static boolean registerRecentChats() {
        applyRecentLongPress();
        boolean ok = register("recentChatsCreateView",
            "org.telegram.ui.MainTabsActivity", "createView", 1,
            new Hook() {
                @Override
                protected void afterHookedMethod(Param param) {
                    if (param.thisObject != null
                        && gated(50)) {
                        QuantaRecentChats.installLongPress(param.thisObject);
                    }
                }
            });
        ok = registerItemOptionsShow() && ok;
        ok = registerChatResume() && ok;
        String[] resumeClasses = {
            "org.telegram.ui.ProfileActivity",
            "org.telegram.ui.TopicsFragment"
        };
        String[] resumeNames = {
            "recentChatsProfileResume",
            "recentChatsTopicsResume"
        };
        for (int index = 0; index < resumeClasses.length; index++) {
            ok = register(resumeNames[index], resumeClasses[index], "onResume", 0,
                new Hook() {
                    @Override
                    protected void afterHookedMethod(Param param) {
                        if (param.thisObject == null
                            || !gated(50)) {
                            return;
                        }
                        try {
                            Object account = callMethod(param.thisObject,
                                "getCurrentAccount");
                            Object dialogId = callMethod(param.thisObject,
                                "getDialogId");
                            Context context = recentContext();
                            if (account instanceof Number
                                && dialogId instanceof Number && context != null) {
                                QuantaRecentChats.addDialog(context,
                                    ((Number) account).intValue(),
                                    ((Number) dialogId).longValue());
                            }
                        } catch (Throwable ignored) {
                            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "afterHookedMethod: caught Throwable", ignored);
                        }
                    }
                }) && ok;
        }
        return ok;
    }

    private static int sparseSize(Object sparseArray) {
        Object size = sparseArray == null ? null
            : callMethod(sparseArray, "size");
        return size instanceof Number ? ((Number) size).intValue() : 0;
    }

    private static void setSelectAllRollCancel(Object layout, boolean allow) {
        Object simpleBar = fieldValueOrNull(layout, "simpleActionBar");
        Object title = simpleBar == null ? null
            : callMethod(simpleBar, "getActionModeTitle");
        if (title != null) {
            callMethod(title, "setAllowCancel", Boolean.valueOf(allow));
        }
    }

    private static void setSelectAllCount(Object layout, int count) {
        try {
            Method setCount = findMethod(layout.getClass(),
                "setSelectedMessagesCount", 2);
            if (setCount != null) {
                setCount.invoke(layout, Integer.valueOf(count), Boolean.TRUE);
                return;
            }
            Object textView = fieldValueOrNull(layout,
                "selectedMessagesCountTextView");
            if (textView != null) {
                callMethod(textView, "setNumber",
                    Integer.valueOf(count), Boolean.TRUE);
            }
            Object simpleBar = fieldValueOrNull(layout, "simpleActionBar");
            if (simpleBar != null) {
                callMethod(simpleBar, "setActionModeCount",
                    Integer.valueOf(count), Boolean.TRUE);
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks",
                "[select-all] count set failed count=" + count, t);
        }
    }

    private static void animateSelectAllCount(final WeakReference<Object> layoutRef,
            final WeakReference<Object> selectedRef, final int token,
            final int from, final int to, final long started,
            final long duration, final int[] shown) {
        Object layout = layoutRef.get();
        Object selectedFiles = selectedRef.get();
        if (layout == null || selectedFiles == null) {
            com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                "[select-all] count animation cancelled layout gone");
            return;
        }
        synchronized (selectAllCountTokens) {
            Integer current = selectAllCountTokens.get(layout);
            if (current == null || current.intValue() != token) {
                com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                    "[select-all] count animation cancelled replaced");
                return;
            }
        }
        int actual = sparseSize(Array.get(selectedFiles, 0))
            + sparseSize(Array.get(selectedFiles, 1));
        if (actual != to) {
            synchronized (selectAllCountTokens) {
                selectAllCountTokens.remove(layout);
            }
            setSelectAllCount(layout, actual);
            setSelectAllRollCancel(layout, false);
            com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                "[select-all] count animation cancelled actual=" + actual
                    + " target=" + to);
            return;
        }
        float progress = Math.min(1f,
            (System.currentTimeMillis() - started) / (float) duration);
        int value = progress >= 1f ? to
            : from + Math.round((to - from) * progress);
        if (value != shown[0]) {
            shown[0] = value;
            setSelectAllCount(layout, value);
        }
        if (progress >= 1f) {
            synchronized (selectAllCountTokens) {
                selectAllCountTokens.remove(layout);
            }
            setSelectAllRollCancel(layout, false);
            com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                "[select-all] count animation complete from=" + from
                    + " to=" + to);
            return;
        }
        QuantaClient.postDelayed(new Runnable() {
            @Override
            public void run() {
                animateSelectAllCount(layoutRef, selectedRef, token,
                    from, to, started, duration, shown);
            }
        }, 80);
    }

    private static void finishSelectAllMedia(Object layout, Object listView,
            Object selectedFiles, int startCount) {
        try {
            int count = sparseSize(Array.get(selectedFiles, 0))
                + sparseSize(Array.get(selectedFiles, 1));
            int from = Math.max(0, Math.min(startCount, count));
            Object gotoItem = fieldValueOrNull(layout, "gotoItem");
            if (gotoItem instanceof View && count != 1) {
                ((View) gotoItem).setVisibility(View.GONE);
            }
            Object adapter = listView == null ? null
                : callMethod(listView, "getAdapter");
            if (adapter != null) {
                callMethod(adapter, "notifyDataSetChanged");
            }
            if (count - from <= 1) {
                synchronized (selectAllCountTokens) {
                    selectAllCountTokens.remove(layout);
                }
                setSelectAllCount(layout, count);
                com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                    "[select-all] count updated count=" + count);
                return;
            }
            long duration = Math.min(600L,
                240L + (count - from) * 4L);
            final int token;
            synchronized (selectAllCountTokens) {
                token = ++selectAllCountToken;
                selectAllCountTokens.put(layout, Integer.valueOf(token));
            }
            setSelectAllRollCancel(layout, true);
            com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                "[select-all] count animation start from=" + from
                    + " to=" + count + " duration=" + duration
                    + " digitRoll=true step=80");
            animateSelectAllCount(new WeakReference<Object>(layout),
                new WeakReference<Object>(selectedFiles), token, from,
                count, System.currentTimeMillis(), duration,
                new int[] {from});
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "finishSelectAllMedia: caught Throwable", ignored);
        }
    }

    private static boolean loadMoreMedia(final Object layout, Object data,
            long dialogId, int mediaType) {
        try {
            Object endReached = fieldValueOrNull(data, "endReached");
            if (endReached != null && Boolean.TRUE.equals(Array.get(endReached, 0))) {
                return false;
            }
            if (Boolean.TRUE.equals(fieldValueOrNull(data, "loading"))) {
                return true;
            }
            Object profileActivity = fieldValueOrNull(layout, "profileActivity");
            if (profileActivity == null) {
                return false;
            }
            Object controller = callMethod(profileActivity, "getMediaDataController");
            if (controller == null) {
                return false;
            }
            Object maxId = fieldValueOrNull(data, "max_id");
            int maxIdValue = maxId == null ? 0
                : ((Number) Array.get(maxId, 0)).intValue();
            Object topicIdValue = fieldValueOrNull(layout, "topicId");
            long topicId = topicIdValue instanceof Number
                ? ((Number) topicIdValue).longValue() : 0;
            Object classGuid = callMethod(profileActivity, "getClassGuid");
            Object requestIndex = fieldValueOrNull(data, "requestIndex");
            Method loadMedia = findMethod(controller.getClass(), "loadMedia", 11);
            if (loadMedia == null) {
                return false;
            }
            loadMedia.invoke(controller, Long.valueOf(dialogId),
                Integer.valueOf(100), Integer.valueOf(maxIdValue),
                Integer.valueOf(0), Integer.valueOf(mediaType),
                Long.valueOf(topicId), Integer.valueOf(1), classGuid,
                requestIndex instanceof Number ? requestIndex : Integer.valueOf(0),
                null, null);
            return true;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "loadMoreMedia: caught Throwable", t);
            return false;
        }
    }

    private static void scrollSelectMedia(final WeakReference<Object> layoutRef,
            final Object listView, final Object selectedFiles,
            final long dialogId, final Object data, final int mediaType,
            final int totalCount, final int[] state) {
        try {
            Object layout = layoutRef.get();
            if (layout == null) {
                return;
            }
            Object messages = fieldValueOrNull(data, "messages");
            if (!(messages instanceof List)) {
                return;
            }
            List<?> messageList = (List<?>) messages;
            int countNow = messageList.size();
            while (state[0] < countNow) {
                if (sparseSize(Array.get(selectedFiles, 0))
                    + sparseSize(Array.get(selectedFiles, 1)) >= 100) {
                    break;
                }
                int index = state[0];
                try {
                    Object message = messageList.get(index);
                    if (message != null) {
                        Object messageDialogId = callMethod(message, "getDialogId");
                        Object messageId = callMethod(message, "getId");
                        int loadIndex = messageDialogId instanceof Number
                            && ((Number) messageDialogId).longValue() == dialogId
                            ? 0 : 1;
                        Object sparse = Array.get(selectedFiles, loadIndex);
                        Object keyIndex = callMethod(sparse, "indexOfKey", messageId);
                        if (keyIndex instanceof Number
                            && ((Number) keyIndex).intValue() < 0) {
                            callMethod(sparse, "put", messageId, message);
                        }
                    }
                } catch (Throwable ignored) {
                    com.quanta.core.QuantaLog.e("QuantaJavaHooks", "scrollSelectMedia: caught Throwable", ignored);
                }
                state[0] = index + 1;
            }
            int totalSelected = sparseSize(Array.get(selectedFiles, 0))
                + sparseSize(Array.get(selectedFiles, 1));
            if (totalSelected >= 100
                || (totalCount != 0 && totalSelected >= totalCount)) {
                finishSelectAllMedia(layout, listView, selectedFiles, state[2]);
                return;
            }
            if (state[0] >= countNow) {
                Object endReached = fieldValueOrNull(data, "endReached");
                boolean ended = endReached == null
                    || Boolean.TRUE.equals(Array.get(endReached, 0));
                if (ended || state[1] >= 30) {
                    finishSelectAllMedia(layout, listView, selectedFiles, state[2]);
                    return;
                }
                state[1]++;
                loadMoreMedia(layout, data, dialogId, mediaType);
                final int previousCount = countNow;
                QuantaClient.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        Object newMessages = fieldValueOrNull(data, "messages");
                        int newCount = newMessages instanceof List
                            ? ((List<?>) newMessages).size() : 0;
                        if (newCount > previousCount) {
                            state[1] = 0;
                        }
                        scrollSelectMedia(layoutRef, listView, selectedFiles,
                            dialogId, data, mediaType, totalCount, state);
                    }
                }, 800);
                return;
            }
            QuantaClient.post(new Runnable() {
                @Override
                public void run() {
                    scrollSelectMedia(layoutRef, listView, selectedFiles,
                        dialogId, data, mediaType, totalCount, state);
                }
            });
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "scrollSelectMedia: caught Throwable", ignored);
        }
    }

    private static void selectAllMedia(Object layout) {
        try {
            Object mediaPages = fieldValueOrNull(layout, "mediaPages");
            if (mediaPages == null || Array.getLength(mediaPages) == 0) {
                return;
            }
            Object tabStrip = fieldValueOrNull(layout, "scrollSlidingTextTabStrip");
            Object currentTab = tabStrip == null ? null
                : callMethod(tabStrip, "getCurrentTabId");
            int currentTabId = currentTab instanceof Number
                ? ((Number) currentTab).intValue() : 0;
            Object currentPage = null;
            for (int index = 0; index < Array.getLength(mediaPages); index++) {
                Object page = Array.get(mediaPages, index);
                if (page != null) {
                    Object selectedType = fieldValueOrNull(page, "selectedType");
                    if (selectedType instanceof Number
                        && ((Number) selectedType).intValue() == currentTabId) {
                        currentPage = page;
                        break;
                    }
                }
            }
            if (currentPage == null) {
                return;
            }
            Object listView = fieldValueOrNull(currentPage, "listView");
            Object selectedFiles = fieldValueOrNull(layout, "selectedFiles");
            Object dialogIdValue = fieldValueOrNull(layout, "dialog_id");
            Object sharedMediaData = fieldValueOrNull(layout, "sharedMediaData");
            if (listView == null || selectedFiles == null
                || sharedMediaData == null) {
                return;
            }
            Object mediaTypeValue = fieldValueOrNull(currentPage, "selectedType");
            int mediaType = mediaTypeValue instanceof Number
                ? ((Number) mediaTypeValue).intValue() : 0;
            if (mediaType >= Array.getLength(sharedMediaData)) {
                return;
            }
            Object data = Array.get(sharedMediaData, mediaType);
            Object messages = data == null ? null
                : fieldValueOrNull(data, "messages");
            if (!(messages instanceof List) || ((List<?>) messages).isEmpty()) {
                return;
            }
            Object totalCountArray = fieldValueOrNull(data, "totalCount");
            int totalCount = totalCountArray == null ? 0
                : ((Number) Array.get(totalCountArray, 0)).intValue();
            long dialogId = dialogIdValue instanceof Number
                ? ((Number) dialogIdValue).longValue() : 0;
            final WeakReference<Object> layoutRef = new WeakReference<Object>(layout);
            final Object finalListView = listView;
            final Object finalSelectedFiles = selectedFiles;
            final Object finalData = data;
            final int finalMediaType = mediaType;
            final int finalTotalCount = totalCount;
            final int startCount = sparseSize(Array.get(selectedFiles, 0))
                + sparseSize(Array.get(selectedFiles, 1));
            final long finalDialogId = dialogId;
            QuantaClient.post(new Runnable() {
                @Override
                public void run() {
                    scrollSelectMedia(layoutRef, finalListView,
                        finalSelectedFiles, finalDialogId, finalData,
                        finalMediaType, finalTotalCount,
                        new int[] {0, 0, startCount});
                }
            });
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "selectAllMedia: caught Throwable", ignored);
        }
    }

    private static void addSelectAllButton(final Object layout) {
        try {
            synchronized (selectAllAddedLayouts) {
                if (selectAllAddedLayouts.containsKey(layout)) {
                    return;
                }
            }
            Method factory = findMethod(layout.getClass(),
                "createActionModeItem", 4);
            Class<?>[] types = factory == null ? null
                : factory.getParameterTypes();
            if (types == null || types.length != 4
                || types[0] != Context.class || types[1] != int.class
                || types[2] != int.class
                || !CharSequence.class.isAssignableFrom(types[3])) {
                com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                    "[select-all] client factory unavailable, skipped");
                return;
            }
            Object actionModeLayout = fieldValueOrNull(layout,
                "actionModeLayout");
            Context context = layout instanceof View
                ? ((View) layout).getContext()
                : actionModeLayout instanceof View
                    ? ((View) actionModeLayout).getContext() : null;
            if (context == null) {
                com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                    "[select-all] context unavailable, skipped");
                return;
            }
            Object itemObject = factory.invoke(layout, context,
                Integer.valueOf(selectAllId),
                Integer.valueOf(resourceId("drawable",
                    "msg_select_between_solar")),
                QuantaStrings.getString(QuantaStrings.SELECT_ALL,
                    "Select all"));
            if (!(itemObject instanceof View)) {
                com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                    "[select-all] client factory returned no view, skipped");
                return;
            }
            View item = (View) itemObject;
            boolean simple = fieldValueOrNull(layout, "simpleActionBar")
                != null;
            Object actionModeViews = fieldValueOrNull(layout,
                "actionModeViews");
            List clientList = !simple && actionModeViews instanceof List
                ? (List) actionModeViews : null;
            android.view.ViewParent parent = item.getParent();
            if (parent instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) parent;
                int target = simple ? 0
                    : Math.min(2, Math.max(0, group.getChildCount() - 1));
                if (group.indexOfChild(item) != target) {
                    android.view.ViewGroup.LayoutParams params =
                        item.getLayoutParams();
                    group.removeView(item);
                    group.addView(item, target, params);
                }
            }
            if (clientList != null && clientList.contains(item)) {
                clientList.remove(item);
                clientList.add(Math.min(2, clientList.size()), item);
            }
            QuantaClient.registerInjectedView(item, clientList,
                "select-all-media-client");
            synchronized (selectAllAddedLayouts) {
                selectAllAddedLayouts.put(layout, Boolean.TRUE);
            }
            com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                "[select-all] client item added simple=" + simple
                    + " id=" + selectAllId);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks",
                "[select-all] client item add failed", t);
        }
    }

    private static final int photosTabId = 0;
    private static final int videosTabId = 17;
    private static final int voiceTabId = 2;
    private static final int videoTabId = 16;
    private static boolean voiceTabRebuilding;
    private static final WeakHashMap<Object, Object> separationTabCache =
        new WeakHashMap<Object, Object>();
    private static final WeakHashMap<Object, WeakReference<Object>>
        separationStripLayout =
            new WeakHashMap<Object, WeakReference<Object>>();
    private static final WeakHashMap<Object, Object[]> voiceDataState =
        new WeakHashMap<Object, Object[]>();
    private static final Set<Object> voiceRebuilding =
        Collections.newSetFromMap(new WeakHashMap<Object, Boolean>());
    private static volatile Method voiceUpdateIdsMethod;

    private static Object[] registerVoiceLayout(Object layout) {
        try {
            Object strip = fieldValueOrNull(layout,
                "scrollSlidingTextTabStrip");
            if (strip != null) {
                synchronized (separationStripLayout) {
                    separationStripLayout.put(strip,
                        new WeakReference<Object>(layout));
                }
            }
            Object array = fieldValueOrNull(layout, "sharedMediaData");
            if (array == null || Array.getLength(array) <= 2) return null;
            Object data = Array.get(array, 2);
            if (data == null) return null;
            synchronized (voiceDataState) {
                Object[] state = voiceDataState.get(data);
                if (state != null) {
                    state[0] = new WeakReference<Object>(layout);
                    if (!gated(55)) {
                        return state;
                    }
                    Object messages = fieldValueOrNull(data, "messages");
                    int[] scanSig = state.length > 8
                        ? (int[]) state[8] : null;
                    boolean scanCurrent = scanSig != null
                        && scanSig[0] != 0
                        && messages instanceof List
                        && scanSig[1] == ((List<?>) messages).size()
                        && scanSig[2] == photoEdgeHash(
                            (List<?>) messages);
                    long dialogId = scanCurrent ? 0
                        : ((Number) fieldValue(layout,
                            "dialog_id")).longValue();
                    if (!scanCurrent && messages instanceof List) {
                        for (Object message : (List<?>) messages) {
                            Object did = callMethod(message, "getDialogId");
                            voiceBackupAdd(state, message,
                                did instanceof Number
                                    && ((Number) did).longValue()
                                        != dialogId ? 1 : 0, false);
                        }
                        if (scanSig != null) {
                            scanSig[0] = 1;
                            scanSig[1] = ((List<?>) messages).size();
                            scanSig[2] = photoEdgeHash(
                                (List<?>) messages);
                        }
                    }
                    Object totalValue = fieldValueOrNull(data, "totalCount");
                    if (totalValue instanceof int[] && ((Integer) state[1])
                            .intValue() == 0) {
                        int[] src = (int[]) totalValue;
                        int[] total = (int[]) state[3];
                        if (src.length > 0) {
                            total[0] = Math.max(total[0], src[0]);
                        }
                        if (src.length > 1) {
                            total[1] = Math.max(total[1], src[1]);
                        }
                    }
                    return state;
                }
                ArrayList<Object[]> all = new ArrayList<Object[]>();
                java.util.HashSet<Long> seen =
                    new java.util.HashSet<Long>();
                boolean voiceEnabled =
                    gated(55);
                Object messages = voiceEnabled
                    ? fieldValueOrNull(data, "messages") : null;
                long dialogId = voiceEnabled
                    ? ((Number) fieldValue(layout, "dialog_id"))
                        .longValue() : 0;
                if (messages instanceof List) {
                    for (Object message : (List<?>) messages) {
                        Object did = callMethod(message, "getDialogId");
                        int loadIndex = did instanceof Number
                            && ((Number) did).longValue() != dialogId ? 1 : 0;
                        all.add(new Object[]{message, Integer.valueOf(loadIndex)});
                        seen.add(Long.valueOf(voiceMessageKey(message)));
                    }
                }
                int[] total = new int[]{0, 0};
                Object totalValue = voiceEnabled
                    ? fieldValueOrNull(data, "totalCount") : null;
                if (totalValue instanceof int[]) {
                    int[] src = (int[]) totalValue;
                    total[0] = src.length > 0 ? src[0] : 0;
                    total[1] = src.length > 1 ? src[1] : 0;
                }
                int[] scanSig = new int[]{voiceEnabled ? 1 : 0,
                    messages instanceof List
                        ? ((List<?>) messages).size() : -1,
                    messages instanceof List
                        ? photoEdgeHash((List<?>) messages) : 0};
                state = new Object[]{new WeakReference<Object>(layout),
                    Integer.valueOf(0), all, total, Integer.valueOf(0),
                    Integer.valueOf(0), seen, new int[]{-1, -1, -1, 0},
                    scanSig};
                voiceDataState.put(data, state);
                com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                    "[voice-video] layout registered loaded=" + all.size());
                return state;
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.w("QuantaJavaHooks",
                "[voice-video] layout register failed", t);
            return null;
        }
    }

    private static boolean voiceMessageMatches(Object message, int filter) {
        try {
            boolean round = callBoolean(message, "isRoundVideo");
            boolean voice = callBoolean(message, "isVoice");
            return filter == 0 || (filter == 1 ? voice && !round : round);
        } catch (Throwable t) {
            return true;
        }
    }

    private static long voiceMessageKey(Object message) {
        Object id = callMethod(message, "getId");
        Object did = callMethod(message, "getDialogId");
        long i = id instanceof Number ? ((Number) id).longValue() : 0;
        long d = did instanceof Number ? ((Number) did).longValue() : 0;
        return (d << 32) ^ (i & 0xffffffffL);
    }

    private static void voiceBackupAdd(Object[] state, Object message,
            int loadIndex, boolean isNew) {
        ArrayList<Object[]> all = (ArrayList<Object[]>) state[2];
        java.util.HashSet<Long> seen =
            (java.util.HashSet<Long>) state[6];
        long key = voiceMessageKey(message);
        synchronized (all) {
            if (!seen.add(Long.valueOf(key))) return;
            Object[] entry = new Object[]{message, Integer.valueOf(loadIndex)};
            if (isNew) all.add(0, entry); else all.add(entry);
        }
    }

    private static Object[] voiceStateForLayout(Object layout) {
        Object array = fieldValueOrNull(layout, "sharedMediaData");
        if (array == null || Array.getLength(array) <= 2) return null;
        Object data = Array.get(array, 2);
        if (data == null) return null;
        synchronized (voiceDataState) {
            return voiceDataState.get(data);
        }
    }

    private static void voiceUpdateTotal(Object data, Object[] state) {
        try {
            int filter = ((Integer) state[1]).intValue();
            int[] total = (int[]) fieldValue(data, "totalCount");
            if (filter == 0) {
                int[] original = (int[]) state[3];
                int sum = Math.max(original[0] + original[1],
                    ((ArrayList<?>) state[2]).size());
                total[0] = sum;
                if (total.length > 1) total[1] = 0;
                return;
            }
            Object dicts = fieldValue(data, "messagesDict");
            for (int i = 0; i < total.length && i < Array.getLength(dicts); i++) {
                Object size = callMethod(Array.get(dicts, i), "size");
                total[i] = size instanceof Number ? ((Number) size).intValue() : 0;
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.w("QuantaJavaHooks",
                "[voice-video] total update failed", t);
        }
    }

    private static void voiceLoadMore(final Object layout, final Object data,
            final Object[] state) {
        if (!(layout instanceof View)) return;
        int[] pending = (int[]) state[7];
        synchronized (state) {
            if (pending.length > 3 && pending[3] != 0) return;
            if (pending.length > 3) pending[3] = 1;
        }
        QuantaClient.postViewDelayed((View) layout, new Runnable() {
            @Override public void run() {
                synchronized (state) {
                    int[] p = (int[]) state[7];
                    if (p.length > 3) p[3] = 0;
                }
                try {
                    int filter = ((Integer) state[1]).intValue();
                    Object messages = fieldValueOrNull(data, "messages");
                    int shown = messages instanceof List ? ((List<?>) messages).size() : 0;
                    if (!gated(55) || filter == 0
                            || shown >= 10 || Boolean.TRUE.equals(
                                fieldValueOrNull(data, "loading"))) {
                        return;
                    }
                    boolean[] end = (boolean[]) fieldValue(data, "endReached");
                    long mergeId = ((Number) fieldValue(layout, "mergeDialogId")).longValue();
                    int loadIndex = !end[0] ? 0 : (mergeId != 0 && end.length > 1 && !end[1] ? 1 : -1);
                    if (loadIndex < 0) {
                        com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                            "[voice-video] load more done shown=" + shown);
                        return;
                    }
                    Object fragment = fieldValue(layout, "profileActivity");
                    Object controller = callMethod(fragment, "getMediaDataController");
                    Method load = controller == null ? null
                        : findMethod(controller.getClass(), "loadMedia", 11);
                    if (load == null) {
                        com.quanta.core.QuantaLog.w("QuantaJavaHooks",
                            "[voice-video] load more unavailable");
                        return;
                    }
                    long dialogId = loadIndex == 0
                        ? ((Number) fieldValue(layout, "dialog_id")).longValue() : mergeId;
                    int[] maxId = (int[]) fieldValue(data, "max_id");
                    int guid = ((Number) callMethod(fragment, "getClassGuid")).intValue();
                    int request = ((Number) fieldValue(data, "requestIndex")).intValue();
                    long topic = ((Number) fieldValue(layout, "topicId")).longValue();
                    setFieldValue(data, "loading", Boolean.TRUE);
                    com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                        "[voice-video] load more start shown=" + shown
                            + " loadIndex=" + loadIndex);
                    load.invoke(controller, Long.valueOf(dialogId), Integer.valueOf(50),
                        Integer.valueOf(maxId[loadIndex]), Integer.valueOf(0),
                        Integer.valueOf(2), Long.valueOf(topic), Integer.valueOf(1),
                        Integer.valueOf(guid), Integer.valueOf(request), null, null);
                    com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                        "[voice-video] load more requested");
                } catch (Throwable t) {
                    setFieldValue(data, "loading", Boolean.FALSE);
                    com.quanta.core.QuantaLog.w("QuantaJavaHooks",
                        "[voice-video] load more failed", t);
                }
            }
        }, 350);
    }


    // RecyclerView layout-state crash guard: never mutate/notify a
    // shared-media list while it is computing layout or flinging.
    // Returns true when a retry was posted and caller must stop.
    private static boolean separationLayoutBusy(final Object layout,
            final Runnable retry, final int attempt, final String what) {
        try {
            Object pages = fieldValueOrNull(layout, "mediaPages");
            boolean busy = false;
            if (pages != null) {
                for (int i = 0; i < Array.getLength(pages); i++) {
                    Object page = Array.get(pages, i);
                    Object list = page == null ? null
                        : fieldValueOrNull(page, "listView");
                    if (list == null) continue;
                    if (Boolean.TRUE.equals(callMethod(list,
                            "isComputingLayout"))) {
                        busy = true;
                    }
                    Object state = callMethod(list, "getScrollState");
                    if (state instanceof Number
                            && ((Number) state).intValue() == 2) {
                        callMethod(list, "stopScroll");
                    }
                }
            }
            if (!busy) return false;
            if (attempt >= 20) {
                com.quanta.core.QuantaLog.w("QuantaJavaHooks",
                    "[separation] layout busy give-up what=" + what
                        + " attempts=" + attempt);
                return false;
            }
            com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                "[separation] layout busy defer what=" + what
                    + " attempt=" + attempt);
            return QuantaClient.postDelayed(retry, 60);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.w("QuantaJavaHooks",
                "[separation] layout busy check failed what=" + what, t);
            return false;
        }
    }

    private static void separationStopScroll(Object layout) {
        try {
            Object pages = fieldValueOrNull(layout, "mediaPages");
            if (pages == null) return;
            for (int i = 0; i < Array.getLength(pages); i++) {
                Object page = Array.get(pages, i);
                Object list = page == null ? null
                    : fieldValueOrNull(page, "listView");
                if (list != null) callMethod(list, "stopScroll");
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.w("QuantaJavaHooks",
                "[separation] stop scroll failed", t);
        }
    }

    private static void separationResetAlpha(Object layout) {
        try {
            Object pages = fieldValueOrNull(layout, "mediaPages");
            if (pages == null) return;
            for (int i = 0; i < Array.getLength(pages); i++) {
                Object page = Array.get(pages, i);
                Object list = page == null ? null
                    : fieldValueOrNull(page, "listView");
                if (list instanceof View) {
                    ((View) list).animate().cancel();
                    ((View) list).setAlpha(1f);
                }
            }
            setFieldValue(layout, "changeTypeAnimation", Boolean.FALSE);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.w("QuantaJavaHooks",
                "[separation] alpha reset failed", t);
        }
    }

    private static boolean separationDataClean(Object data,
            List<Object[]> snapshot, int filter, boolean voice) {
        try {
            Object messages = fieldValueOrNull(data, "messages");
            if (!(messages instanceof List)) return false;
            int expected = 0;
            if (snapshot != null) {
                for (Object[] entry : snapshot) {
                    if (voiceMessageMatches(entry[0], filter)) expected++;
                }
            }
            List<?> shown = (List<?>) messages;
            if (snapshot != null && shown.size() != expected) return false;
            for (Object message : shown) {
                boolean ok = voice ? voiceMessageMatches(message, filter)
                    : filter == 0 || (filter == 1
                        ? callBoolean(message, "isPhoto")
                        : !callBoolean(message, "isPhoto"));
                if (!ok) return false;
            }
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static void applyVoiceFilter(final Object layout,
            final Object[] state, final int filter) {
        applyVoiceFilter(layout, state, filter, 0);
    }

    private static void applyVoiceFilter(final Object layout,
            final Object[] state, final int filter, final int attempt) {
        if (attempt == 0 && filter == 0
                && ((Integer) state[1]).intValue() == 0
                && (state.length <= 8 || ((int[]) state[8])[0] == 0)) {
            return;
        }
        if (attempt == 0
                && ((Integer) state[1]).intValue() == filter) {
            int[] applied = (int[]) state[7];
            Object array = fieldValueOrNull(layout, "sharedMediaData");
            Object data = array == null || Array.getLength(array) <= 2
                ? null : Array.get(array, 2);
            Object shownNow = data == null ? null
                : fieldValueOrNull(data, "messages");
            if (applied[0] == filter
                    && applied[1] == ((ArrayList<?>) state[2]).size()
                    && shownNow instanceof List
                    && applied[2] == ((List<?>) shownNow).size()) {
                return;
            }
        }
        if (separationLayoutBusy(layout, new Runnable() {
            @Override public void run() {
                applyVoiceFilter(layout, state, filter, attempt + 1);
            }
        }, attempt, "voice-filter")) {
            com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                "[voice-video] filter deferred filter=" + filter);
            return;
        }
        separationStopScroll(layout);
        applyVoiceFilterNow(layout, state, filter);
    }

    private static void applyVoiceFilterNow(Object layout, Object[] state,
            int filter) {
        com.quanta.core.QuantaLog.i("QuantaJavaHooks",
            "[voice-video] filter start filter=" + filter);
        try {
            Object array = fieldValue(layout, "sharedMediaData");
            Object data = Array.get(array, 2);
            ArrayList<Object[]> all = (ArrayList<Object[]>) state[2];
            int[] applied = (int[]) state[7];
            Object shownNow = fieldValueOrNull(data, "messages");
            if (((Integer) state[1]).intValue() == filter
                    && applied[0] == filter
                    && applied[1] == all.size()
                    && shownNow instanceof List
                    && applied[2] == ((List<?>) shownNow).size()) {
                return;
            }
            List<Object[]> snapshot;
            synchronized (all) { snapshot = new ArrayList<Object[]>(all); }
            if (((Integer) state[1]).intValue() == filter
                    && separationDataClean(data, snapshot, filter, true)) {
                Object done = fieldValueOrNull(data, "messages");
                applied[0] = filter;
                applied[1] = snapshot.size();
                applied[2] = done instanceof List
                    ? ((List<?>) done).size() : -1;
                com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                    "[voice-video] filter already filter=" + filter);
                return;
            }
            state[1] = Integer.valueOf(filter);
            long dialogId = ((Number) fieldValue(layout, "dialog_id")).longValue();
            boolean enc = false;
            try {
                Method encrypted = findMethod(Class.forName(
                    "org.telegram.messenger.DialogObject"), "isEncryptedDialog", 1);
                enc = encrypted != null && Boolean.TRUE.equals(
                    encrypted.invoke(null, Long.valueOf(dialogId)));
            } catch (Throwable ignored) {
            }
            synchronized (voiceRebuilding) { voiceRebuilding.add(data); }
            try {
                ((List<?>) fieldValue(data, "messages")).clear();
                ((List<?>) fieldValue(data, "sections")).clear();
                ((Map<?, ?>) fieldValue(data, "sectionArrays")).clear();
                Object dicts = fieldValue(data, "messagesDict");
                for (int i = 0; i < Array.getLength(dicts); i++) {
                    callMethod(Array.get(dicts, i), "clear");
                }
                setFieldValue(data, "startOffset", Integer.valueOf(0));
                setFieldValue(data, "endLoadingStubs", Integer.valueOf(0));
                setFieldValue(data, "loadingAfterFastScroll", Boolean.FALSE);
                setFieldValue(data, "fastScrollDataLoaded", Boolean.FALSE);
                Object periods = fieldValueOrNull(data, "fastScrollPeriods");
                if (periods instanceof List) ((List<?>) periods).clear();
                Method add = findMethod(data.getClass(), "addMessage", 4);
                for (Object[] entry : snapshot) {
                    if (voiceMessageMatches(entry[0], filter)) {
                        add.invoke(data, entry[0], entry[1], Boolean.FALSE,
                            Boolean.valueOf(enc));
                    }
                }
            } finally {
                synchronized (voiceRebuilding) { voiceRebuilding.remove(data); }
            }
            voiceUpdateTotal(data, state);
            Object adapter = fieldValueOrNull(layout, "voiceAdapter");
            Object pages = fieldValueOrNull(layout, "mediaPages");
            if (pages != null) {
                for (int i = 0; i < Array.getLength(pages); i++) {
                    Object page = Array.get(pages, i);
                    Object list = page == null ? null
                        : fieldValueOrNull(page, "listView");
                    if (list != null && callMethod(list, "getAdapter")
                            == adapter) {
                        callMethod(list, "stopScroll");
                    }
                }
            }
            if (adapter != null) callMethod(adapter, "notifyDataSetChanged");
            separationResetAlpha(layout);
            int shown = ((List<?>) fieldValue(data, "messages")).size();
            applied[0] = filter;
            applied[1] = snapshot.size();
            applied[2] = shown;
            com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                "[voice-video] filter success filter=" + filter
                    + " shown=" + shown + " loaded=" + snapshot.size());
            voiceLoadMore(layout, data, state);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks",
                "[voice-video] filter failed filter=" + filter, t);
        }
    }

    private static Object voiceLayoutForStrip(Object strip) {
        try {
            synchronized (separationStripLayout) {
                WeakReference<Object> cached =
                    separationStripLayout.get(strip);
                Object layout = cached == null ? null : cached.get();
                if (layout != null) return layout;
            }
            if (strip instanceof View) {
                android.view.ViewParent parent = ((View) strip).getParent();
                while (parent != null) {
                    if ("org.telegram.ui.Components.SharedMediaLayout"
                            .equals(parent.getClass().getName())) {
                        synchronized (separationStripLayout) {
                            separationStripLayout.put(strip,
                            new WeakReference<Object>(parent));
                        }
                        return parent;
                    }
                    parent = parent instanceof View
                        ? ((View) parent).getParent() : null;
                }
            }
            Object delegate = fieldValueOrNull(strip, "delegate");
            if (delegate != null) {
                for (java.lang.reflect.Field field
                        : delegate.getClass().getDeclaredFields()) {
                    if (!field.isSynthetic()) continue;
                    field.setAccessible(true);
                    Object outer = field.get(delegate);
                    if (outer != null
                            && "org.telegram.ui.Components.SharedMediaLayout"
                                .equals(outer.getClass().getName())) {
                        synchronized (separationStripLayout) {
                            separationStripLayout.put(strip,
                                new WeakReference<Object>(outer));
                        }
                        return outer;
                    }
                }
            }
            return null;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.w("QuantaJavaHooks",
                "[voice-video] tab layout lookup failed", t);
            return null;
        }
    }

    private static volatile Method clientGetString;
    private static final Map<String, Integer> clientStringIds =
        new ConcurrentHashMap<String, Integer>();

    private static CharSequence clientTabLabel(Object strip, String field,
            String fallback) {
        try {
            Integer cachedId = clientStringIds.get(field);
            int id = cachedId != null ? cachedId.intValue()
                : Class.forName("org.telegram.messenger.R$string")
                    .getField(field).getInt(null);
            if (cachedId == null) {
                clientStringIds.put(field, Integer.valueOf(id));
            }
            Method getString = clientGetString;
            if (getString == null) {
                getString = Class.forName(
                    "org.telegram.messenger.LocaleController")
                    .getMethod("getString", String.class, int.class);
                clientGetString = getString;
            }
            Object result = getString.invoke(null, field,
                Integer.valueOf(id));
            if (result != null && String.valueOf(result).length() > 0) {
                return String.valueOf(result);
            }
        } catch (Throwable ignored) {
        }
        return fallback;
    }

    private static CharSequence separationTabLabel(Object strip, int tabId) {
        if (tabId == photosTabId) {
            return clientTabLabel(strip, "AutoDownloadPhotos", "Photos");
        }
        if (tabId == videosTabId) {
            return clientTabLabel(strip, "AutoDownloadVideos", "Videos");
        }
        if (tabId == videoTabId) {
            return clientTabLabel(strip, "AttachRound", "Video message");
        }
        return null;
    }

    private static void addSeparationTab(Object strip, Object layout,
            int tabId, Object cache) {
        boolean photo = tabId == videosTabId;
        if (voiceTabRebuilding || layout == null || !gated(photo
                ? "separate_photos_videos"
                : "separate_voice_video_messages")) return;
        try {
            if (Boolean.TRUE.equals(callMethod(strip, "hasTab",
                    Integer.valueOf(tabId)))) return;
            com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                "[separation] tab add start tab=" + tabId);
            if (!photo) registerVoiceLayout(layout);
            Method add = findMethod(strip.getClass(), "addTextTab", 3);
            if (add == null) {
                com.quanta.core.QuantaLog.w("QuantaJavaHooks",
                    "[separation] tab add unavailable tab=" + tabId);
                return;
            }
            Object useCache = cache;
            if (useCache == null || callMethod(useCache, "get",
                    Integer.valueOf(tabId)) == null) {
                synchronized (separationTabCache) {
                    Object stored = separationTabCache.get(strip);
                    if (stored != null && callMethod(stored, "get",
                            Integer.valueOf(tabId)) != null) {
                        useCache = stored;
                    }
                }
            }
            add.invoke(strip, Integer.valueOf(tabId),
                separationTabLabel(strip, tabId), useCache);
            com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                "[separation] tab add success tab=" + tabId);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks",
                "[separation] tab add failed tab=" + tabId, t);
        }
    }

    private static int photoEdgeHash(List<?> shown) {
        if (shown.isEmpty()) return 0;
        return System.identityHashCode(shown.get(0)) * 31
            + System.identityHashCode(shown.get(shown.size() - 1));
    }

    private static final WeakHashMap<Object, int[]> photoApplied =
        new WeakHashMap<Object, int[]>();
    private static final WeakHashMap<Object, long[]> photoLoadCheckAt =
        new WeakHashMap<Object, long[]>();

    private static int[] photoSigFor(int filter, List<?> shown) {
        return new int[]{filter, shown.size(), photoEdgeHash(shown),
            shown.isEmpty() ? 0
                : System.identityHashCode(shown.get(shown.size() - 1)),
            shown.isEmpty() ? 0
                : System.identityHashCode(shown.get(0))};
    }

    private static boolean photoDeltaClean(int[] sig, List<?> shown,
            int filter) {
        try {
            if (sig == null || sig.length < 5 || sig[0] != filter
                    || sig[1] <= 0 || shown.size() <= sig[1]) {
                return false;
            }
            int delta = shown.size() - sig[1];
            int from;
            int to;
            if (System.identityHashCode(shown.get(0)) == sig[4]
                    && System.identityHashCode(
                        shown.get(sig[1] - 1)) == sig[3]) {
                from = sig[1];
                to = shown.size();
            } else if (System.identityHashCode(shown.get(delta)) == sig[4]
                    && System.identityHashCode(
                        shown.get(shown.size() - 1)) == sig[3]) {
                from = 0;
                to = delta;
            } else {
                return false;
            }
            for (int i = from; i < to; i++) {
                boolean photo = callBoolean(shown.get(i), "isPhoto");
                if (filter == 1 ? !photo : filter == 2 && photo) {
                    return false;
                }
            }
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    // After a filter rebuild the shown list is only the preloader subset;
    // ask the client to load more now instead of waiting for a scroll that
    // may never come on a short/empty Videos tab.
    private static void separationPhotoLoadCheck(final Object layout,
            Object data, final int filter) {
        try {
            if (Boolean.TRUE.equals(
                    fieldValueOrNull(data, "loadingAfterFastScroll"))) {
                setFieldValue(data, "loadingAfterFastScroll",
                    Boolean.FALSE);
                setFieldValue(data, "startReached", Boolean.TRUE);
                com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                    "[separation] photo loading state reset filter="
                        + filter);
            }
            long now = System.currentTimeMillis();
            synchronized (photoLoadCheckAt) {
                long[] last = photoLoadCheckAt.get(data);
                if (last != null && last[1] == filter
                        && now - last[0] < 1000) {
                    return;
                }
                photoLoadCheckAt.put(data, new long[]{now, filter});
            }
            Object pages = fieldValueOrNull(layout, "mediaPages");
            if (pages == null) return;
            for (int i = 0; i < Array.getLength(pages); i++) {
                final Object page = Array.get(pages, i);
                Object type = page == null ? null
                    : fieldValueOrNull(page, "selectedType");
                if (!(type instanceof Number)
                        || ((Number) type).intValue() != photosTabId) {
                    continue;
                }
                Object list = fieldValueOrNull(page, "listView");
                if (!(list instanceof View)) return;
                QuantaClient.postView((View) list, new Runnable() {
                    @Override public void run() {
                        try {
                            Object listView =
                                fieldValueOrNull(page, "listView");
                            Object manager = listView == null ? null
                                : callMethod(listView, "getLayoutManager");
                            Method check = findMethod(layout.getClass(),
                                "checkLoadMoreScroll", 3);
                            if (check != null && listView != null
                                    && manager != null) {
                                check.invoke(layout, page, listView,
                                    manager);
                                com.quanta.core.QuantaLog.i(
                                    "QuantaJavaHooks",
                                    "[separation] photo load check"
                                        + " filter=" + filter);
                            }
                        } catch (Throwable t) {
                            com.quanta.core.QuantaLog.w("QuantaJavaHooks",
                                "[separation] photo load check failed"
                                    + " filter=" + filter, t);
                        }
                    }
                });
                return;
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.w("QuantaJavaHooks",
                "[separation] photo load check failed filter=" + filter,
                t);
        }
    }

    private static void applyPhotoFilter(final Object layout,
            final int filter, final String source) {
        applyPhotoFilter(layout, filter, source, 0);
    }

    private static void applyPhotoFilter(final Object layout,
            final int filter, final String source, final int attempt) {
        if (attempt == 0) {
            Object array = fieldValueOrNull(layout, "sharedMediaData");
            Object data = array == null || Array.getLength(array) == 0
                ? null : Array.get(array, 0);
            Object current = data == null ? null
                : fieldValueOrNull(data, "filterType");
            Object shownList = data == null ? null
                : fieldValueOrNull(data, "messages");
            int[] photoSig;
            synchronized (photoApplied) {
                photoSig = data == null ? null : photoApplied.get(data);
            }
            if (current instanceof Number
                    && ((Number) current).intValue() == filter
                    && photoSig != null && photoSig[0] == filter
                    && shownList instanceof List
                    && photoSig[1] == ((List<?>) shownList).size()
                    && photoSig[2] == photoEdgeHash(
                        (List<?>) shownList)) {
                separationPhotoLoadCheck(layout, data, filter);
                return;
            }
        }
        if (separationLayoutBusy(layout, new Runnable() {
            @Override public void run() {
                applyPhotoFilter(layout, filter, source, attempt + 1);
            }
        }, attempt, "photo-filter")) {
            return;
        }
        separationStopScroll(layout);
        try {
            Object array = fieldValue(layout, "sharedMediaData");
            Object data = Array.get(array, 0);
            Object current = fieldValueOrNull(data, "filterType");
            Object shownList = fieldValueOrNull(data, "messages");
            int[] photoSig;
            synchronized (photoApplied) {
                photoSig = photoApplied.get(data);
            }
            if (current instanceof Number
                    && ((Number) current).intValue() == filter
                    && photoSig != null && photoSig[0] == filter
                    && shownList instanceof List
                    && photoSig[1] == ((List<?>) shownList).size()
                    && photoSig[2] == photoEdgeHash((List<?>) shownList)) {
                separationPhotoLoadCheck(layout, data, filter);
                return;
            }
            if (current instanceof Number
                    && ((Number) current).intValue() == filter
                    && shownList instanceof List
                    && (photoDeltaClean(photoSig, (List<?>) shownList,
                            filter)
                        || separationDataClean(data, null, filter,
                            false))) {
                synchronized (photoApplied) {
                    photoApplied.put(data,
                        photoSigFor(filter, (List<?>) shownList));
                }
                separationPhotoLoadCheck(layout, data, filter);
                return;
            }
            setFieldValue(data, "filterType", Integer.valueOf(filter));
            Object preloader = fieldValueOrNull(layout,
                "sharedMediaPreloader");
            Object preData = preloader == null ? null
                : callMethod(preloader, "getSharedMediaData");
            Object preMessages = preData == null
                || Array.getLength(preData) == 0 ? null
                : fieldValueOrNull(Array.get(preData, 0), "messages");
            if (!(preMessages instanceof List)) {
                com.quanta.core.QuantaLog.w("QuantaJavaHooks",
                    "[separation] photo filter preloader unavailable"
                        + " filter=" + filter);
                return;
            }
            Object countsValue = callMethod(preloader,
                "getLastMediaCount");
            int[] counts = countsValue instanceof int[]
                ? (int[]) countsValue : new int[0];
            Method setTotal = findMethod(data.getClass(),
                "setTotalCount", 2);
            if (setTotal != null) {
                setTotal.invoke(data, Integer.valueOf(1),
                    Integer.valueOf(0));
                int countIndex = filter == 0 ? 0 : filter == 1 ? 6 : 7;
                setTotal.invoke(data, Integer.valueOf(0),
                    Integer.valueOf(countIndex < counts.length
                        ? counts[countIndex] : 0));
            }
            setFieldValue(data, "fastScrollDataLoaded", Boolean.FALSE);
            long dialogId = ((Number) fieldValue(layout,
                "dialog_id")).longValue();
            boolean enc = false;
            try {
                Method encrypted = findMethod(Class.forName(
                    "org.telegram.messenger.DialogObject"),
                    "isEncryptedDialog", 1);
                enc = encrypted != null && Boolean.TRUE.equals(
                    encrypted.invoke(null, Long.valueOf(dialogId)));
            } catch (Throwable ignored) {
            }
            Method jump = findMethod(layout.getClass(), "jumpToDate", 4);
            if (jump != null) {
                jump.invoke(layout, Integer.valueOf(0),
                    Integer.valueOf(enc ? Integer.MIN_VALUE
                        : Integer.MAX_VALUE),
                    Integer.valueOf(0), Boolean.TRUE);
            } else {
                ((List<?>) fieldValue(data, "messages")).clear();
                ((List<?>) fieldValue(data, "sections")).clear();
                ((Map<?, ?>) fieldValue(data, "sectionArrays")).clear();
                Object dicts = fieldValue(data, "messagesDict");
                for (int i = 0; i < Array.getLength(dicts); i++) {
                    callMethod(Array.get(dicts, i), "clear");
                }
            }
            Method loadFast = findMethod(layout.getClass(),
                "loadFastScrollData", 1);
            if (loadFast != null) {
                loadFast.invoke(layout, Boolean.FALSE);
            }
            Method addMessage = findMethod(data.getClass(),
                "addMessage", 4);
            int shown = 0;
            for (Object message : new ArrayList<Object>(
                    (List<?>) preMessages)) {
                boolean photo = callBoolean(message, "isPhoto");
                if (filter == 0 || (filter == 1 ? photo : !photo)) {
                    if (addMessage != null && Boolean.TRUE.equals(
                            addMessage.invoke(data, message,
                                Integer.valueOf(0), Boolean.FALSE,
                                Boolean.valueOf(enc)))) {
                        shown++;
                    }
                }
            }
            // jumpToDate leaves loadingAfterFastScroll/startReached in
            // fast-scroll state: with no shown videos the client then loops
            // loadFromStart forever (infinity loading). This rebuild is
            // from the newest preloader batch, so start is reached.
            setFieldValue(data, "loadingAfterFastScroll", Boolean.FALSE);
            setFieldValue(data, "loading", Boolean.FALSE);
            setFieldValue(data, "startReached", Boolean.TRUE);
            setFieldValue(data, "endLoadingStubs", Integer.valueOf(0));
            Object totalValue = callMethod(data, "getTotalCount");
            int total = totalValue instanceof Number
                ? ((Number) totalValue).intValue() : 0;
            Object endReached = fieldValueOrNull(data, "endReached");
            if (endReached != null && Array.getLength(endReached) > 0
                    && total > 0 && shown >= total) {
                Array.setBoolean(endReached, 0, true);
            }
            if (shown == 0) {
                Object maxId = fieldValueOrNull(data, "max_id");
                if (maxId != null && Array.getLength(maxId) > 0) {
                    Array.setInt(maxId, 0, 0);
                }
                setFieldValue(data, "min_id", Integer.valueOf(0));
            }
            Object adapter = fieldValueOrNull(layout, "photoVideoAdapter");
            if (adapter != null) {
                callMethod(adapter, "notifyDataSetChanged");
            }
            separationPhotoLoadCheck(layout, data, filter);
            separationResetAlpha(layout);
            synchronized (photoApplied) {
                Object done = fieldValueOrNull(data, "messages");
                if (done instanceof List) {
                    photoApplied.put(data,
                        photoSigFor(filter, (List<?>) done));
                }
            }
            com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                "[separation] photo filter success filter=" + filter
                    + " shown=" + shown + " source=" + source);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks",
                "[separation] photo filter failed filter=" + filter, t);
        }
    }

    private static void applySeparationTab(Object layout, int tabId,
            String source) {
        if (tabId == photosTabId || tabId == videosTabId) {
            if (!gated(54)) return;
            com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                "[separation] photo tab apply start tab=" + tabId
                    + " source=" + source);
            applyPhotoFilter(layout, tabId == photosTabId ? 1 : 2, source);
        } else {
            applyVoiceTab(layout, tabId, source);
        }
    }

    private static boolean separationTabEnabled(int tabId) {
        if (tabId == photosTabId || tabId == videosTabId) {
            return gated(54);
        }
        if (tabId == voiceTabId || tabId == videoTabId) {
            return gated(55);
        }
        return false;
    }

    private static int voiceCurrentTab(Object layout) {
        Object strip = fieldValueOrNull(layout, "scrollSlidingTextTabStrip");
        Object current = strip == null ? null
            : callMethod(strip, "getCurrentTabId");
        return current instanceof Number ? ((Number) current).intValue() : -1;
    }

    // Client tab ids 16/17 are strip-only: sharedMediaData has 9 slots,
    // so a page selectedType must stay client-mapped (16->2, 17->0) or
    // checkLoadMoreScroll indexes sharedMediaData[17] and crashes.
    private static void normalizeSeparationPage(Object page) {
        if (page == null) return;
        Object type = fieldValueOrNull(page, "selectedType");
        if (!(type instanceof Number)) return;
        int tab = ((Number) type).intValue();
        int client = tab == videoTabId ? voiceTabId
            : tab == videosTabId ? photosTabId : -1;
        if (client < 0) return;
        setFieldValue(page, "selectedType", Integer.valueOf(client));
        com.quanta.core.QuantaLog.i("QuantaJavaHooks",
            "[separation] page type normalized from=" + tab
                + " to=" + client);
    }

    private static void normalizeSeparationPages(Object layout) {
        Object pages = layout == null ? null
            : fieldValueOrNull(layout, "mediaPages");
        if (pages == null) return;
        for (int i = 0; i < Array.getLength(pages); i++) {
            normalizeSeparationPage(Array.get(pages, i));
        }
    }

    private static void applyVoiceTab(Object layout, int tabId, String source) {
        if (!gated(55)
                || tabId != voiceTabId && tabId != videoTabId) return;
        Object[] state = registerVoiceLayout(layout);
        if (state == null) {
            com.quanta.core.QuantaLog.w("QuantaJavaHooks",
                "[voice-video] tab apply unavailable tab=" + tabId
                    + " source=" + source);
            return;
        }
        com.quanta.core.QuantaLog.i("QuantaJavaHooks",
            "[voice-video] tab apply start tab=" + tabId
                + " source=" + source);
        applyVoiceFilter(layout, state, tabId == voiceTabId ? 1 : 2);
    }

    private static int separationCounterpart(int tab) {
        if (tab == photosTabId) return videosTabId;
        if (tab == videosTabId) return photosTabId;
        if (tab == voiceTabId) return videoTabId;
        if (tab == videoTabId) return voiceTabId;
        return -1;
    }

    private static void reconcileSeparationTabs(final Object layout) {
        reconcileSeparationTabs(layout, 0);
    }

    private static void reconcileSeparationTabs(final Object layout,
            final int attempt) {
        normalizeSeparationPages(layout);
        if (separationLayoutBusy(layout, new Runnable() {
            @Override public void run() {
                reconcileSeparationTabs(layout, attempt + 1);
            }
        }, attempt, "tab-reconcile")) return;
        try {
            Object strip = fieldValueOrNull(layout,
                "scrollSlidingTextTabStrip");
            if (strip == null) return;
            synchronized (separationStripLayout) {
                separationStripLayout.put(strip,
                        new WeakReference<Object>(layout));
            }
            Object idsValue = callMethod(strip, "getTabIds");
            Object container = callMethod(strip, "getTabsContainer");
            if (!(idsValue instanceof List)
                    || !(container instanceof ViewGroup)) return;
            List<?> ids = (List<?>) idsValue;
            ViewGroup tabs = (ViewGroup) container;
            if (ids.size() != tabs.getChildCount()) {
                com.quanta.core.QuantaLog.w("QuantaJavaHooks",
                    "[separation] tab reconcile skipped ids=" + ids.size()
                        + " views=" + tabs.getChildCount());
                return;
            }
            ArrayList<Integer> current = new ArrayList<Integer>();
            ArrayList<CharSequence> labels = new ArrayList<CharSequence>();
            for (int i = 0; i < ids.size(); i++) {
                if (!(ids.get(i) instanceof Number)
                        || !(tabs.getChildAt(i) instanceof TextView)) return;
                current.add(Integer.valueOf(
                    ((Number) ids.get(i)).intValue()));
                labels.add(((TextView) tabs.getChildAt(i)).getText());
            }
            boolean photoEnabled = gated(54);
            boolean voiceEnabled = gated(55);
            ArrayList<Integer> desired = new ArrayList<Integer>(current);
            if (photoEnabled && desired.contains(Integer.valueOf(photosTabId))
                    && !desired.contains(Integer.valueOf(videosTabId))) {
                desired.add(desired.indexOf(Integer.valueOf(photosTabId)) + 1,
                    Integer.valueOf(videosTabId));
            } else if (!photoEnabled) {
                desired.remove(Integer.valueOf(videosTabId));
            }
            if (voiceEnabled && desired.contains(Integer.valueOf(voiceTabId))
                    && !desired.contains(Integer.valueOf(videoTabId))) {
                desired.add(desired.indexOf(Integer.valueOf(voiceTabId)) + 1,
                    Integer.valueOf(videoTabId));
            } else if (!voiceEnabled) {
                desired.remove(Integer.valueOf(videoTabId));
            }
            boolean labelsOk = true;
            for (int id : desired) {
                CharSequence want = separationLabelFor(strip, id,
                    photoEnabled);
                int oldIndex = current.indexOf(Integer.valueOf(id));
                if (want != null && (oldIndex < 0
                        || !want.toString().equals(
                            String.valueOf(labels.get(oldIndex))))) {
                    labelsOk = false;
                }
            }
            if (desired.equals(current)) {
                if (!labelsOk) {
                    for (int i = 0; i < desired.size(); i++) {
                        CharSequence want = separationLabelFor(strip,
                            desired.get(i), photoEnabled);
                        if (want != null && !want.toString().equals(
                                String.valueOf(labels.get(i)))) {
                            ((TextView) tabs.getChildAt(i)).setText(want);
                        }
                    }
                    if (strip instanceof View) ((View) strip).requestLayout();
                    com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                        "[separation] tab labels fixed in place");
                }
                applySeparationCurrent(layout, photoEnabled, voiceEnabled,
                    "reconcile-current");
                return;
            }
            int currentTab = voiceCurrentTab(layout);
            Object[] state = registerVoiceLayout(layout);
            Method add = findMethod(strip.getClass(), "addTextTab", 3);
            Method remove = findMethod(strip.getClass(), "removeTabs", 0);
            Method finish = findMethod(strip.getClass(),
                "finishAddingTabs", 0);
            if (add == null || remove == null || finish == null) {
                com.quanta.core.QuantaLog.w("QuantaJavaHooks",
                    "[separation] tab reconcile unavailable");
                return;
            }
            Object cache = remove.invoke(strip);
            voiceTabRebuilding = true;
            try {
                for (int id : desired) {
                    int oldIndex = current.indexOf(Integer.valueOf(id));
                    CharSequence label = separationLabelFor(strip, id,
                        photoEnabled);
                    if (label == null) {
                        label = oldIndex >= 0 ? labels.get(oldIndex) : "";
                    }
                    add.invoke(strip, Integer.valueOf(id), label, cache);
                }
            } finally {
                voiceTabRebuilding = false;
            }
            finish.invoke(strip);
            if (!photoEnabled && currentTab == videosTabId) {
                resetSeparationPage(layout, strip, videosTabId, photosTabId);
            }
            if (!voiceEnabled && currentTab == videoTabId) {
                resetSeparationPage(layout, strip, videoTabId, voiceTabId);
            }
            if (!photoEnabled) applyPhotoFilter(layout, 0, "reconcile-off");
            if (!voiceEnabled && state != null) {
                applyVoiceFilter(layout, state, 0);
            }
            applySeparationCurrent(layout, photoEnabled, voiceEnabled,
                "reconcile");
            com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                "[separation] tab reconcile success photo=" + photoEnabled
                    + " voice=" + voiceEnabled);
        } catch (Throwable t) {
            voiceTabRebuilding = false;
            com.quanta.core.QuantaLog.e("QuantaJavaHooks",
                "[separation] tab reconcile failed", t);
        }
    }

    private static CharSequence separationLabelFor(Object strip, int tabId,
            boolean photoEnabled) {
        if (tabId == photosTabId && !photoEnabled) {
            return clientTabLabel(strip, "SharedMediaTab2", "Media");
        }
        return separationTabLabel(strip, tabId);
    }

    private static void applySeparationCurrent(Object layout,
            boolean photoEnabled, boolean voiceEnabled, String source) {
        int tab = voiceCurrentTab(layout);
        if (photoEnabled && (tab == photosTabId || tab == videosTabId)) {
            applySeparationTab(layout, tab, source);
        }
        if (voiceEnabled && (tab == voiceTabId || tab == videoTabId)) {
            applySeparationTab(layout, tab, source);
        }
    }

    private static void resetSeparationPage(Object layout, Object strip,
            int fromTab, int toTab) {
        Object pages = fieldValueOrNull(layout, "mediaPages");
        if (pages != null) {
            for (int i = 0; i < Array.getLength(pages); i++) {
                Object page = Array.get(pages, i);
                Object type = page == null ? null
                    : fieldValueOrNull(page, "selectedType");
                if (type instanceof Number
                        && ((Number) type).intValue() == fromTab) {
                    setFieldValue(page, "selectedType",
                        Integer.valueOf(toTab));
                }
            }
        }
        callMethod(strip, "setInitialTabId", Integer.valueOf(toTab));
        Method switchMode = findMethod(layout.getClass(),
            "switchToCurrentSelectedMode", 1);
        try {
            if (switchMode != null) {
                switchMode.invoke(layout, Boolean.FALSE);
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.w("QuantaJavaHooks",
                "[separation] page reset switch failed from=" + fromTab, t);
        }
    }

    // Client fillOptions adds Show photos/videos only when
    // hasDifferentTypes (hasPhotos && hasVideos, or not end/start
    // reached). Suppress that state during fillOptions instead of
    // removing popup views afterwards, which missed the old-header
    // popup container on shipped clients.
    private static final WeakHashMap<Object, Object[]>
        separationOptionsState = new WeakHashMap<Object, Object[]>();

    private static Object separationPhotoData(Object layout) {
        Object array = fieldValueOrNull(layout, "sharedMediaData");
        return array == null || Array.getLength(array) == 0 ? null
            : Array.get(array, 0);
    }

    private static void separationOptionsSuppress(Object layout, int tab) {
        try {
            Object data = separationPhotoData(layout);
            if (data == null) return;
            Object endReached = fieldValueOrNull(data, "endReached");
            boolean[] savedEnd = endReached instanceof boolean[]
                ? ((boolean[]) endReached).clone() : null;
            synchronized (separationOptionsState) {
                separationOptionsState.put(layout, new Object[]{data,
                    fieldValueOrNull(data, "hasPhotos"),
                    fieldValueOrNull(data, "hasVideos"), savedEnd,
                    fieldValueOrNull(data, "startReached")});
            }
            setFieldValue(data, "hasPhotos", Boolean.FALSE);
            setFieldValue(data, "hasVideos", Boolean.FALSE);
            if (endReached != null) {
                for (int i = 0; i < Array.getLength(endReached); i++) {
                    Array.setBoolean(endReached, i, true);
                }
            }
            setFieldValue(data, "startReached", Boolean.TRUE);
            com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                "[separation] show photos/videos suppressed tab=" + tab);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.w("QuantaJavaHooks",
                "[separation] show photos/videos suppress failed tab="
                    + tab, t);
        }
    }

    private static void separationOptionsRestore(Object layout, int tab) {
        Object[] saved;
        synchronized (separationOptionsState) {
            saved = separationOptionsState.remove(layout);
        }
        if (saved == null) return;
        try {
            Object data = saved[0];
            setFieldValue(data, "hasPhotos", saved[1]);
            setFieldValue(data, "hasVideos", saved[2]);
            Object endReached = fieldValueOrNull(data, "endReached");
            if (endReached != null && saved[3] instanceof boolean[]) {
                boolean[] values = (boolean[]) saved[3];
                for (int i = 0; i < Math.min(values.length,
                        Array.getLength(endReached)); i++) {
                    Array.setBoolean(endReached, i, values[i]);
                }
            }
            setFieldValue(data, "startReached", saved[4]);
            com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                "[separation] options state restored tab=" + tab);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.w("QuantaJavaHooks",
                "[separation] options state restore failed tab=" + tab, t);
        }
    }

    public static boolean registerVoiceVideoFilter() {
        Hook constructor = new Hook() {
            @Override protected void afterHookedMethod(Param param) {
                if (param.thisObject != null
                        && gated(55)) {
                    registerVoiceLayout(param.thisObject);
                }
            }
        };
        boolean ok = registerConstructor("voiceVideo13",
            "org.telegram.ui.Components.SharedMediaLayout", 13, constructor);
        ok = registerConstructor("voiceVideo14",
            "org.telegram.ui.Components.SharedMediaLayout", 14, constructor) || ok;
        ok = register("voiceVideoTabAdd",
            "org.telegram.ui.Components.ScrollSlidingTextTabStrip",
            "addTextTab", 3, new Hook(10) {
                @Override protected void beforeHookedMethod(Param param) {
                    if (param.thisObject == null || param.args == null
                            || param.args.length < 2
                            || !(param.args[0] instanceof Number)) return;
                    if (((Number) param.args[0]).intValue() == photosTabId
                            && gated(54)
                            && voiceLayoutForStrip(param.thisObject) != null) {
                        param.args[1] = separationTabLabel(param.thisObject,
                            photosTabId);
                    }
                }
                @Override protected void afterHookedMethod(Param param) {
                    if (param.thisObject == null || param.args == null
                            || param.args.length < 1
                            || !(param.args[0] instanceof Number)) {
                        return;
                    }
                    int added = ((Number) param.args[0]).intValue();
                    int next = added == photosTabId ? videosTabId
                        : added == voiceTabId ? videoTabId : -1;
                    if (next < 0 || !separationTabEnabled(next)) return;
                    Object layout = voiceLayoutForStrip(param.thisObject);
                    if (layout == null) {
                        return;
                    }
                    addSeparationTab(param.thisObject, layout, next,
                        param.args.length > 2 ? param.args[2] : null);
                }
            }) && ok;
        ok = register("voiceVideoTabsUpdate",
            "org.telegram.ui.Components.SharedMediaLayout", "updateTabs", 1,
            new Hook(10) {
                @Override protected void afterHookedMethod(Param param) {
                    if (param.thisObject != null) {
                        reconcileSeparationTabs(param.thisObject);
                    }
                }
            }) && ok;
        ok = register("voiceVideoSwitch",
            "org.telegram.ui.Components.SharedMediaLayout",
            "switchToCurrentSelectedMode", 1, new Hook(10) {
                @Override protected void beforeHookedMethod(Param param) {
                    if (param.thisObject == null || param.args == null
                            || param.args.length < 1) return;
                    try {
                        boolean animated = Boolean.TRUE.equals(param.args[0]);
                        Object pages = fieldValueOrNull(param.thisObject,
                            "mediaPages");
                        if (pages == null
                                || Array.getLength(pages) <= (animated ? 1 : 0)) {
                            return;
                        }
                        Object page = Array.get(pages, animated ? 1 : 0);
                        Object type = page == null ? null
                            : fieldValueOrNull(page, "selectedType");
                        if (!(type instanceof Number)) return;
                        int tab = ((Number) type).intValue();
                        normalizeSeparationPage(page);
                        if (!animated && tab == photosTabId
                                && voiceCurrentTab(param.thisObject)
                                    == videosTabId) {
                            tab = videosTabId;
                        } else if (!animated && tab == voiceTabId
                                && voiceCurrentTab(param.thisObject)
                                    == videoTabId) {
                            tab = videoTabId;
                        }
                        Object[] state = registerVoiceLayout(param.thisObject);
                        if (state == null) return;
                        if (!separationTabEnabled(tab)) {
                            state[4] = Integer.valueOf(tab);
                            return;
                        }
                        int depth = ((Integer) state[5]).intValue() + 1;
                        state[5] = Integer.valueOf(depth);
                        if (depth == 1 || tab == videoTabId
                                || tab == videosTabId) {
                            state[4] = Integer.valueOf(tab);
                        }
                        if (depth == 1) {
                            com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                                "[voice-video] tab switch start tab=" + tab
                                    + " animated=" + animated);
                            applySeparationTab(param.thisObject, tab,
                                "switch");
                        }
                    } catch (Throwable t) {
                        com.quanta.core.QuantaLog.e("QuantaJavaHooks",
                            "[separation] tab switch start failed", t);
                    }
                }
                @Override protected void afterHookedMethod(Param param) {
                    if (param.thisObject == null || param.args == null
                            || param.args.length < 1) return;
                    try {
                        normalizeSeparationPages(param.thisObject);
                        Object[] state =
                            voiceStateForLayout(param.thisObject);
                        if (state == null) return;
                        int depth = ((Integer) state[5]).intValue();
                        if (depth <= 0) return;
                        depth--;
                        state[5] = Integer.valueOf(depth);
                        if (depth != 0) return;
                        int tab = ((Integer) state[4]).intValue();
                        if (!separationTabEnabled(tab)
                                && tab != photosTabId) return;
                        boolean animated = Boolean.TRUE.equals(param.args[0]);
                        if (!animated) {
                            applySeparationTab(param.thisObject, tab,
                                "switch");
                        }
                        com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                            "[separation] tab switch success tab=" + tab
                                + " animated=" + animated);
                    } catch (Throwable t) {
                        com.quanta.core.QuantaLog.e("QuantaJavaHooks",
                            "[separation] tab switch finish failed", t);
                    }
                }
            }) && ok;
        ok = register("voiceVideoTabClick",
            "org.telegram.ui.Components.ScrollSlidingTextTabStrip",
            "scrollTo", 3, new Hook(10) {
                @Override protected void beforeHookedMethod(Param param) {
                    if (param.thisObject == null || param.args == null
                            || param.args.length < 2
                            || !(param.args[0] instanceof Number)) return;
                    int tab = ((Number) param.args[0]).intValue();
                    if (tab != photosTabId && tab != voiceTabId) return;
                    if (!separationTabEnabled(tab)) return;
                    Object layout = voiceLayoutForStrip(param.thisObject);
                    if (layout == null) return;
                    int currentTab = voiceCurrentTab(layout);
                    if (separationCounterpart(tab) != currentTab) return;
                    Object pages = fieldValueOrNull(layout, "mediaPages");
                    if (pages == null || Array.getLength(pages) == 0) return;
                    Object page = Array.get(pages, 0);
                    if (page == null) return;
                    setFieldValue(page, "selectedType",
                        Integer.valueOf(currentTab));
                    com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                        "[separation] tab tap native tab=" + tab
                            + " from=" + currentTab);
                }
            }) && ok;
        ok = register("voiceVideoTabSwipe",
            "org.telegram.ui.Components.ScrollSlidingTextTabStrip",
            "selectTabWithId", 2, new Hook(10) {
                @Override protected void beforeHookedMethod(Param param) {
                    if (param.thisObject == null || param.args == null
                            || param.args.length < 2
                            || !(param.args[0] instanceof Number)) return;
                    if (!gated(54)
                            && !gated(55)) {
                        return;
                    }
                    Object layout = voiceLayoutForStrip(param.thisObject);
                    Object[] state = layout == null ? null
                        : voiceStateForLayout(layout);
                    if (state == null) return;
                    int pending = ((Integer) state[4]).intValue();
                    int id = ((Number) param.args[0]).intValue();
                    int client = pending == videosTabId ? photosTabId
                        : pending == videoTabId ? voiceTabId : -1;
                    if (client >= 0 && id == client) {
                        param.args[0] = Integer.valueOf(pending);
                        float progress = param.args[1] instanceof Number
                            ? ((Number) param.args[1]).floatValue() : -1f;
                        if (progress <= 0f || progress >= 1f) {
                            com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                                "[separation] tab select remap client=" + client
                                    + " tab=" + pending);
                        }
                    }
                }
            }) && ok;
        ok = register("separationTabCache",
            "org.telegram.ui.Components.ScrollSlidingTextTabStrip",
            "removeTabs", 0, new Hook(10) {
                @Override protected void afterHookedMethod(Param param) {
                    if (param.thisObject != null
                            && param.getResult() != null) {
                        synchronized (separationTabCache) {
                            separationTabCache.put(param.thisObject,
                                param.getResult());
                        }
                    }
                }
            }) && ok;
        ok = register("separationLoadMore",
            "org.telegram.ui.Components.SharedMediaLayout",
            "checkLoadMoreScroll", 3, new Hook(10) {
                @Override protected void beforeHookedMethod(Param param) {
                    if (param.args != null && param.args.length > 0) {
                        normalizeSeparationPage(param.args[0]);
                    }
                }
            }) && ok;
        ok = register("separationOptions",
            "org.telegram.ui.Components.SharedMediaLayout",
            "fillOptions", 2, new Hook(10) {
                @Override protected void beforeHookedMethod(Param param) {
                    if (param.thisObject == null || param.args == null
                            || param.args.length < 2
                            || !(param.args[0] instanceof Number)
                            || !gated(54)) return;
                    int tab = ((Number) param.args[0]).intValue();
                    if (tab == photosTabId || tab == videosTabId) {
                        separationOptionsSuppress(param.thisObject, tab);
                    }
                }
                @Override protected void afterHookedMethod(Param param) {
                    if (param.thisObject == null || param.args == null
                            || param.args.length < 2
                            || !(param.args[0] instanceof Number)) return;
                    int tab = ((Number) param.args[0]).intValue();
                    if (tab == photosTabId || tab == videosTabId) {
                        separationOptionsRestore(param.thisObject, tab);
                    }
                }
            }) && ok;
        ok = register("voiceVideoAdd",
            "org.telegram.ui.Components.SharedMediaLayout$SharedMediaData",
            "addMessage", 4, new Hook(10) {
                @Override protected void beforeHookedMethod(Param param) {
                    if (param.args == null || param.args.length < 4
                            || !gated(55)) {
                        return;
                    }
                    Object[] state;
                    synchronized (voiceDataState) {
                        state = voiceDataState.get(param.thisObject);
                    }
                    if (state == null) {
                        return;
                    }
                    synchronized (voiceRebuilding) {
                        if (voiceRebuilding.contains(param.thisObject)) return;
                    }
                    int loadIndex = ((Number) param.args[1]).intValue();
                    boolean isNew = Boolean.TRUE.equals(param.args[2]);
                    voiceBackupAdd(state, param.args[0], loadIndex, isNew);
                    int filter = ((Integer) state[1]).intValue();
                    if (filter != 0 && !voiceMessageMatches(param.args[0], filter)) {
                        Method updateIds = voiceUpdateIdsMethod;
                        if (updateIds == null || updateIds.getDeclaringClass()
                                != param.thisObject.getClass()) {
                            updateIds = findMethod(
                                param.thisObject.getClass(), "updateIds", 3);
                            voiceUpdateIdsMethod = updateIds;
                        }
                        try {
                            if (updateIds != null) {
                                updateIds.invoke(param.thisObject, param.args[0],
                                    param.args[1], param.args[3]);
                            }
                        } catch (Throwable t) {
                            com.quanta.core.QuantaLog.w("QuantaJavaHooks",
                                "[voice-video] excluded id update failed", t);
                        }
                        voiceUpdateTotal(param.thisObject, state);
                        Object layout = ((WeakReference<?>) state[0]).get();
                        if (layout != null) {
                            voiceLoadMore(layout, param.thisObject, state);
                        }
                        param.setResult(Boolean.FALSE);
                    }
                }
            }) && ok;
        ok = register("voiceVideoDelete",
            "org.telegram.ui.Components.SharedMediaLayout$SharedMediaData",
            "deleteMessage", 2, new Hook() {
                @Override protected void afterHookedMethod(Param param) {
                    if (!gated(55)) return;
                    Object[] state;
                    synchronized (voiceDataState) {
                        state = voiceDataState.get(param.thisObject);
                    }
                    if (state == null || param.getResult() == null) return;
                    ArrayList<Object[]> all = (ArrayList<Object[]>) state[2];
                    synchronized (all) {
                        for (int i = all.size() - 1; i >= 0; i--) {
                            if (all.get(i)[0] == param.getResult()) {
                                all.remove(i);
                                ((java.util.HashSet<Long>) state[6]).remove(
                                    Long.valueOf(voiceMessageKey(
                                        param.getResult())));
                            }
                        }
                    }
                    voiceUpdateTotal(param.thisObject, state);
                    com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                        "[voice-video] delete synced loaded=" + all.size());
                }
            }) && ok;
        return ok;
    }

    public static boolean registerSelectAllMedia() {
        Hook hook = new Hook() {
            @Override
            protected void afterHookedMethod(Param param) {
                if (param.thisObject != null
                    && gated(35)) {
                    addSelectAllButton(param.thisObject);
                }
            }
        };
        boolean ok = registerConstructor("selectAllMedia13",
            "org.telegram.ui.Components.SharedMediaLayout", 13, hook);
        ok = registerConstructor("selectAllMedia14",
            "org.telegram.ui.Components.SharedMediaLayout", 14, hook) && ok;
        ok = register("selectAllMediaClick",
            "org.telegram.ui.Components.SharedMediaLayout",
            "onActionBarItemClick", 2, new Hook(10) {
                @Override
                protected void beforeHookedMethod(Param param) {
                    if (param.thisObject == null || param.args == null
                        || param.args.length < 2
                        || !(param.args[1] instanceof Number)
                        || ((Number) param.args[1]).intValue()
                            != selectAllId) {
                        return;
                    }
                    com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                        "[select-all] tap id=" + selectAllId);
                    if (gated(35)) {
                        selectAllMedia(param.thisObject);
                    } else {
                        com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                            "[select-all] tap rejected disabled");
                    }
                    param.setResult(null);
                }
            }) && ok;
        return ok;
    }

    private static void addSelectAllDialogsItem(Object dialogsActivity) {
        try {
            Object actionBar = fieldValueOrNull(dialogsActivity, "actionBar");
            Object actionMode = actionBar == null ? null
                : callMethod(actionBar, "getActionMode");
            if (!(actionMode instanceof ViewGroup)) {
                return;
            }
            synchronized (selectAllAddedModes) {
                if (selectAllAddedModes.containsKey(actionMode)) {
                    return;
                }
            }
            ViewGroup mode = (ViewGroup) actionMode;
            Object otherItem = null;
            for (int index = 0; index < mode.getChildCount(); index++) {
                View child = mode.getChildAt(index);
                if (child != null && child.getClass().getName()
                    .endsWith("ActionBarMenuItem")
                    && callBoolean(child, "hasSubMenu")) {
                    otherItem = child;
                    break;
                }
            }
            if (otherItem == null) {
                return;
            }
            Object popup = fieldValueOrNull(otherItem, "popupLayout");
            if (popup != null) {
                Object count = callMethod(popup, "getItemsCount");
                int itemsCount = count instanceof Number
                    ? ((Number) count).intValue() : 0;
                for (int index = 0; index < itemsCount; index++) {
                    Object item = callMethod(popup, "getItemAt",
                        Integer.valueOf(index));
                    if (item instanceof View
                        && Integer.valueOf(selectAllId)
                            .equals(((View) item).getTag())) {
                        synchronized (selectAllAddedModes) {
                            selectAllAddedModes.put(actionMode, Boolean.TRUE);
                        }
                        return;
                    }
                }
            }
            Object added = callExact(otherItem, "addSubItem",
                new Class<?>[] {int.class, int.class, CharSequence.class},
                Integer.valueOf(selectAllId),
                Integer.valueOf(resourceId("drawable",
                    "msg_select_between_solar")),
                QuantaStrings.getString(QuantaStrings.SELECT_ALL, "Select all"));
            if (added instanceof View) {
                QuantaClient.registerInjectedView((View) added, null,
                    "select-all-dialogs");
            } else if (popup != null) {
                Object count = callMethod(popup, "getItemsCount");
                int itemsCount = count instanceof Number
                    ? ((Number) count).intValue() : 0;
                for (int index = 0; index < itemsCount; index++) {
                    Object item = callMethod(popup, "getItemAt",
                        Integer.valueOf(index));
                    if (item instanceof View && Integer.valueOf(selectAllId)
                            .equals(((View) item).getTag())) {
                        QuantaClient.registerInjectedView((View) item, null,
                            "select-all-dialogs");
                    }
                }
            }
            synchronized (selectAllAddedModes) {
                selectAllAddedModes.put(actionMode, Boolean.TRUE);
            }
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "addSelectAllDialogsItem: caught Throwable", ignored);
        }
    }

    private static void selectAllDialogs(Object menu) {
        try {
            Object actionBar = fieldValueOrNull(menu, "parentActionBar");
            Object fragment = actionBar == null ? null
                : fieldValueOrNull(actionBar, "parentFragment");
            if (fragment == null || !"org.telegram.ui.DialogsActivity"
                .equals(fragment.getClass().getName())) {
                return;
            }
            Object selected = fieldValueOrNull(fragment, "selectedDialogs");
            if (!(selected instanceof List)) {
                return;
            }
            List selectedList = (List) selected;
            Object controller = callMethod(fragment, "getMessagesController");
            Object dialogsDict = controller == null ? null
                : fieldValueOrNull(controller, "dialogs_dict");
            if (dialogsDict == null) {
                return;
            }
            Object size = callMethod(dialogsDict, "size");
            int count = size instanceof Number ? ((Number) size).intValue() : 0;
            for (int index = 0; index < count; index++) {
                try {
                    Object dialog = callMethod(dialogsDict, "valueAt",
                        Integer.valueOf(index));
                    Object dialogId = dialog == null ? null
                        : fieldValueOrNull(dialog, "id");
                    if (dialogId instanceof Number) {
                        Long value = Long.valueOf(
                            ((Number) dialogId).longValue());
                        if (!selectedList.contains(value)) {
                            selectedList.add(value);
                        }
                    }
                } catch (Throwable ignored) {
                    com.quanta.core.QuantaLog.e("QuantaJavaHooks", "selectAllDialogs: caught Throwable", ignored);
                }
            }
            try {
                Method updateCounters = findMethod(fragment.getClass(),
                    "updateCounters", 1);
                if (updateCounters != null) {
                    updateCounters.invoke(fragment, Boolean.FALSE);
                }
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaJavaHooks", "selectAllDialogs: caught Throwable", ignored);
            }
            try {
                Object countTextView = fieldValueOrNull(fragment,
                    "selectedDialogsCountTextView");
                if (countTextView != null) {
                    callMethod(countTextView, "setNumber",
                        Integer.valueOf(selectedList.size()), Boolean.TRUE);
                }
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaJavaHooks", "selectAllDialogs: caught Throwable", ignored);
            }
            try {
                Object viewPages = fieldValueOrNull(fragment, "viewPages");
                if (viewPages != null && Array.getLength(viewPages) > 0) {
                    Object page = Array.get(viewPages, 0);
                    Object listView = page == null ? null
                        : fieldValueOrNull(page, "listView");
                    Object adapter = listView == null ? null
                        : callMethod(listView, "getAdapter");
                    if (adapter != null) {
                        callMethod(adapter, "notifyDataSetChanged");
                    }
                }
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaJavaHooks", "selectAllDialogs: caught Throwable", ignored);
            }
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "selectAllDialogs: caught Throwable", ignored);
        }
    }

    public static boolean registerSelectAllDialogs() {
        boolean ok = register("selectAllDialogsMenu",
            "org.telegram.ui.DialogsActivity", "createActionMode", 1,
            new Hook() {
                @Override
                protected void afterHookedMethod(Param param) {
                    if (param.thisObject != null
                        && gated(34)) {
                        addSelectAllDialogsItem(param.thisObject);
                    }
                }
            });
        ok = register("selectAllDialogsClick",
            "org.telegram.ui.ActionBar.ActionBarMenu", "onItemClick", 1,
            new Hook(10) {
                @Override
                protected void beforeHookedMethod(Param param) {
                    if (param.thisObject == null || param.args == null
                        || param.args.length < 1
                        || !(param.args[0] instanceof Number)
                        || ((Number) param.args[0]).intValue() != selectAllId
                        || !gated(34)) {
                        return;
                    }
                    selectAllDialogs(param.thisObject);
                }
            }) && ok;
        return ok;
    }

    public static boolean registerSleepTimer() {
        boolean ok = registerConstructor("sleepTimerCapture",
            "org.telegram.ui.Components.AudioPlayerAlert", 2,
            new Hook() {
                @Override
                protected void afterHookedMethod(Param param) {
                    if (param.thisObject != null
                        && gated(38)) {
                        sleepTimerAlert =
                            new java.lang.ref.WeakReference<Object>(
                                param.thisObject);
                    }
                }
            });
        ok = register("sleepTimerMenu",
            "org.telegram.ui.Components.AudioPlayerAlert", "showMenuOptions", 1,
            new Hook() {
                @Override
                protected void beforeHookedMethod(Param param) {
                    if (param.thisObject != null
                        && gated(38)) {
                        sleepTimerInMenu = true;
                        sleepTimerAlert =
                            new java.lang.ref.WeakReference<Object>(
                                param.thisObject);
                    }
                }

                @Override
                protected void afterHookedMethod(Param param) {
                    sleepTimerInMenu = false;
                }
            }) && ok;
        ok = registerItemOptionsShow() && ok;
        return ok;
    }

    public static boolean registerAdaptiveAudio() {
        return registerRaw("adaptiveAudioContent",
            "org.telegram.ui.Cells.ChatMessageCell", "setMessageContent", 6,
            chain -> {
                Object result = chain.proceed();
                if (chain.getThisObject() != null
                        && gated(16)) {
                    QuantaAdaptiveAudio.applyAdaptiveWidth(
                        chain.getThisObject());
                }
                return result;
            });
    }

    private static void showMusicSpeedButton(Object instance) {
        try {
            Object isMusic = fieldValueOrNull(instance, "isMusic");
            Object button = fieldValueOrNull(instance, "playbackSpeedButton");
            if (!Boolean.TRUE.equals(isMusic) || !(button instanceof View)) {
                return;
            }
            View speedButton = (View) button;
            if (speedButton.getVisibility() != View.VISIBLE) {
                speedButton.setVisibility(View.VISIBLE);
            }
            if (speedButton.getAlpha() < 1.0f) {
                speedButton.setAlpha(1.0f);
            }
            if (!speedButton.isEnabled()) {
                speedButton.setEnabled(true);
            }
            int speedButtonWidth = dp(36);
            String[] textFields = {"titleTextView", "subtitleTextView"};
            for (String fieldName : textFields) {
                try {
                    Object viewObject = fieldValueOrNull(instance, fieldName);
                    if (viewObject instanceof View) {
                        View view = (View) viewObject;
                        int currentRight = view.getPaddingRight();
                        if (currentRight < speedButtonWidth) {
                            view.setPadding(view.getPaddingLeft(),
                                view.getPaddingTop(),
                                currentRight + speedButtonWidth + dp(8),
                                view.getPaddingBottom());
                        }
                    }
                } catch (Throwable ignored) {
                    com.quanta.core.QuantaLog.e("QuantaJavaHooks", "showMusicSpeedButton: caught Throwable", ignored);
                }
            }
            try {
                Method update = findMethod(instance.getClass(),
                    "updatePlaybackButton", 1);
                if (update != null) {
                    update.invoke(instance, Boolean.FALSE);
                }
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaJavaHooks", "showMusicSpeedButton: caught Throwable", ignored);
            }
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "showMusicSpeedButton: caught Throwable", ignored);
        }
    }

    public static boolean registerMusicSpeed() {
        return register("musicSpeed",
            "org.telegram.ui.Components.FragmentContextView", "checkPlayer", 1,
            new Hook() {
                @Override
                protected void afterHookedMethod(Param param) {
                    if (param.thisObject != null
                        && gated(28)) {
                        showMusicSpeedButton(param.thisObject);
                    }
                }
            });
    }

    public static boolean registerSavedChat() {
        boolean ok = register("customSavedForward",
            "org.telegram.ui.ChatActivity", "forwardMessages", 7,
            new Hook() {
                @Override
                protected void beforeHookedMethod(Param param) {
                    if (param.thisObject == null || param.args == null
                        || param.args.length < 6
                        || !(param.args[5] instanceof Number)
                        || !gated(20)) {
                        return;
                    }
                    try {
                        Object userConfig = callMethod(param.thisObject,
                            "getUserConfig");
                        Object clientId = userConfig == null ? null
                            : callMethod(userConfig, "getClientUserId");
                        if (!(clientId instanceof Number)
                            || ((Number) param.args[5]).longValue()
                                != ((Number) clientId).longValue()) {
                            return;
                        }
                        long customId = configLong("custom_saved_chat_id", 0);
                        if (customId != 0
                            && customId != ((Number) clientId).longValue()) {
                            param.args[5] = Long.valueOf(customId);
                            customSavedRedirectId = customId;
                        }
                    } catch (Throwable ignored) {
                        com.quanta.core.QuantaLog.e("QuantaJavaHooks", "beforeHookedMethod: caught Throwable", ignored);
                    }
                }
            });
        ok = register("customSavedBulletin",
            "org.telegram.ui.Components.BulletinFactory",
            "showForwardedBulletinWithTag", 2,
            new Hook() {
                @Override
                protected void beforeHookedMethod(Param param) {
                    if (param.thisObject != null && customSavedRedirectId != 0
                        && gated(20)) {
                        param.setResult(Boolean.FALSE);
                    }
                }
            }) && ok;
        ok = registerExact("customSavedUndo",
            "org.telegram.ui.Components.UndoView", "showWithAction",
            new Class<?>[] {long.class, int.class, Object.class,
                Object.class, Runnable.class, Runnable.class},
            new Hook() {
                @Override
                protected void beforeHookedMethod(Param param) {
                    if (param.thisObject == null || param.args == null
                        || param.args.length < 2
                        || !(param.args[1] instanceof Number)
                        || customSavedRedirectId == 0
                        || !gated(20)) {
                        return;
                    }
                    if (((Number) param.args[1]).intValue() == 53) {
                        param.args[0] = Long.valueOf(customSavedRedirectId);
                        customSavedRedirectId = 0;
                    }
                }
            }) && ok;
        return ok;
    }

    private static String configString(String key, String fallback) {
        loadConfig();
        return QuantaConfig.getString(key, fallback);
    }

    public static boolean registerRemoveHttps() {
        return register("removeHttpsClipboard",
            "android.content.ClipboardManager", "setPrimaryClip", 1,
            new Hook() {
                @Override
                protected void beforeHookedMethod(Param param) {
                    if (param.args == null || param.args.length < 1
                        || param.args[0] == null
                        || !gated(52)) {
                        return;
                    }
                    try {
                        android.content.ClipData clip =
                            (android.content.ClipData) param.args[0];
                        if (clip.getItemCount() < 1) {
                            return;
                        }
                        CharSequence text = clip.getItemAt(0).getText();
                        if (text == null) {
                            return;
                        }
                        String textStr = text.toString();
                        if (textStr.startsWith("https://t.me/")
                            || textStr.startsWith("https://")) {
                            param.args[0] = android.content.ClipData
                                .newPlainText("label",
                                    textStr.replaceFirst("https://", ""));
                        }
                    } catch (Throwable ignored) {
                        com.quanta.core.QuantaLog.e("QuantaJavaHooks", "beforeHookedMethod: caught Throwable", ignored);
                    }
                }
            });
    }

    public static boolean registerJoinProfile() {
        return register("joinRequestDirectProfile",
            "org.telegram.ui.Delegates.MemberRequestsDelegate",
            "onItemClick", 2,
            new Hook() {
                @Override
                protected void beforeHookedMethod(final Param param) {
                    if (param.thisObject == null || param.args == null
                        || param.args.length < 1 || param.args[0] == null
                        || !gated(26)) {
                        return;
                    }
                    try {
                        Class<?> cellClass = Class.forName(
                            "org.telegram.ui.Cells.MemberRequestCell");
                        if (!cellClass.isInstance(param.args[0])) {
                            return;
                        }
                        final Object delegate = param.thisObject;
                        final Object cell = param.args[0];
                        boolean searchExpanded =
                            booleanField(delegate, "isSearchExpanded");
                        if (searchExpanded) {
                            Object fragment =
                                fieldValueOrNull(delegate, "fragment");
                            Object activity = fragment == null ? null
                                : callMethod(fragment, "getParentActivity");
                            Object focus = activity == null ? null
                                : callMethod(activity, "getCurrentFocus");
                            Class.forName(
                                "org.telegram.messenger.AndroidUtilities")
                                .getMethod("hideKeyboard", View.class)
                                .invoke(null, focus);
                        }
                        Runnable openProfile = new Runnable() {
                            @Override
                            public void run() {
                                try {
                                    Object importer =
                                        callMethod(cell, "getImporter");
                                    if (importer == null) {
                                        return;
                                    }
                                    Object users =
                                        fieldValueOrNull(delegate, "users");
                                    Object userId =
                                        fieldValueOrNull(importer, "user_id");
                                    if (users == null
                                        || !(userId instanceof Number)) {
                                        return;
                                    }
                                    Method get = findMethod(users.getClass(),
                                        "get", 1);
                                    Object user = get == null ? null
                                        : get.invoke(users, Long.valueOf(
                                            ((Number) userId).longValue()));
                                    if (user == null) {
                                        return;
                                    }
                                    Object fragment =
                                        fieldValueOrNull(delegate, "fragment");
                                    if (fragment == null) {
                                        return;
                                    }
                                    Object controller = callMethod(fragment,
                                        "getMessagesController");
                                    Method putUser = controller == null ? null
                                        : findMethod(controller.getClass(),
                                            "putUser", 2);
                                    if (putUser != null) {
                                        putUser.invoke(controller, user,
                                            Boolean.FALSE);
                                    }
                                    setFieldValue(delegate,
                                        "isNeedRestoreList", Boolean.TRUE);
                                    callMethod(fragment,
                                        "dismissCurrentDialog");
                                    Object id = fieldValueOrNull(user, "id");
                                    Bundle args = new Bundle();
                                    args.putLong("user_id",
                                        id instanceof Number
                                            ? ((Number) id).longValue() : 0);
                                    args.putBoolean(
                                        "removeFragmentOnChatOpen", false);
                                    Object profile = Class.forName(
                                        "org.telegram.ui.ProfileActivity")
                                        .getConstructor(Bundle.class)
                                        .newInstance(args);
                                    callExact(fragment, "presentFragment",
                                        new Class<?>[] {Class.forName(
                                            "org.telegram.ui.ActionBar.BaseFragment")},
                                        profile);
                                } catch (Throwable ignored) {
                                    com.quanta.core.QuantaLog.e("QuantaJavaHooks", "run: caught Throwable", ignored);
                                }
                            }
                        };
                        if (!QuantaClient.postDelayed(openProfile,
                                searchExpanded ? 100 : 0)) {
                            QuantaClient.i("[memory] username profile open stale skipped");
                        }
                        param.setResult(null);
                    } catch (Throwable ignored) {
                        com.quanta.core.QuantaLog.e("QuantaJavaHooks", "beforeHookedMethod: caught Throwable", ignored);
                    }
                }
            });
    }

    private static final Pattern nestedQuantifier =
        Pattern.compile("\\)\\s*[+*{]");
    private static volatile String excludePatternSource;
    private static volatile Pattern excludePattern;

    private static Pattern excludePattern(String value) {
        if (value == null || value.trim().length() == 0
                || value.length() > 500
                || nestedQuantifier.matcher(value).find()) {
            return null;
        }
        if (value.equals(excludePatternSource)) {
            return excludePattern;
        }
        Pattern compiled;
        try {
            compiled = Pattern.compile(value, Pattern.CASE_INSENSITIVE);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks",
                "excludePattern: caught Throwable", t);
            compiled = null;
        }
        excludePatternSource = value;
        excludePattern = compiled;
        return compiled;
    }

    public static boolean registerLinkPreview() {
        boolean ok = register("linkPreviewSearchLinks",
            "org.telegram.ui.ChatActivity", "searchLinks", 2,
            new Hook() {
                @Override
                protected void beforeHookedMethod(Param param) {
                    if (!gated(12)) {
                        return;
                    }
                    try {
                        Object text = param.args == null
                            || param.args.length < 1 ? null : param.args[0];
                        if (text == null || text.toString().length() == 0) {
                            param.setResult(null);
                            return;
                        }
                        Pattern pattern = excludePattern(configString(
                            "disable_link_preview_exclude_pattern", ""));
                        if (pattern == null) {
                            param.setResult(null);
                            return;
                        }
                        boolean excluded = pattern
                            .matcher(text.toString()).find();
                        if (!excluded) {
                            param.setResult(null);
                        }
                    } catch (Throwable t) {
                        com.quanta.core.QuantaLog.e("QuantaJavaHooks", "beforeHookedMethod: caught Throwable", t);
                        param.setResult(null);
                    }
                }
            });
        try {
            Class<?> enterView = Class.forName(
                "org.telegram.ui.Components.ChatActivityEnterView");
            int index = 0;
            for (Constructor<?> constructor
                    : enterView.getDeclaredConstructors()) {
                constructor.setAccessible(true);
                ok = hookMember("linkPreviewEnterView" + index, constructor,
                    new Hook() {
                        @Override
                        protected void afterHookedMethod(
                                Param param) {
                            if (param.thisObject != null
                                && gated(12)) {
                                setFieldValue(param.thisObject,
                                    "messageWebPageSearch", Boolean.FALSE);
                            }
                        }
                    }) && ok;
                index++;
            }
            Class<?> params = Class.forName(
                "org.telegram.messenger.SendMessagesHelper$SendMessageParams");
            index = 0;
            for (Method method : params.getDeclaredMethods()) {
                if (!method.getName().equals("of")
                    || method.getReturnType() != params) {
                    continue;
                }
                method.setAccessible(true);
                ok = hookMember("linkPreviewParamsOf" + index, method,
                    new Hook() {
                        @Override
                        protected void afterHookedMethod(
                                Param param) {
                            Object result = param.getResult();
                            if (result != null
                                && gated(12)) {
                                setFieldValue(result, "searchLinks",
                                    Boolean.FALSE);
                            }
                        }
                    }) && ok;
                index++;
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaHooks",
                "register failed linkPreview", t);
            ok = false;
        }
        return ok;
    }

    private static File iosSoundFile() {
        String base = QuantaClient.filesDir;
        return base == null || base.length() == 0 ? null
            : new File(base, "quanta/assets/custom_received.mp3");
    }

    private static void vibrateInChat(int percent) {
        try {
            percent = Math.max(0, Math.min(100, percent));
            Context context = appContext();
            if (percent == 0 || context == null) {
                return;
            }
            android.os.Vibrator vibrator = (android.os.Vibrator)
                context.getSystemService(Context.VIBRATOR_SERVICE);
            if (vibrator == null || !vibrator.hasVibrator()) {
                return;
            }
            long duration = 10L + Math.round(percent * 1.9f);
            vibrator.cancel();
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                int amplitude = vibrator.hasAmplitudeControl()
                    ? Math.max(1, Math.round(percent * 2.55f))
                    : android.os.VibrationEffect.DEFAULT_AMPLITUDE;
                vibrator.vibrate(android.os.VibrationEffect
                    .createOneShot(duration, amplitude));
            } else {
                vibrator.vibrate(duration);
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks",
                "[vibration] failed strength=" + percent + "%", t);
        }
    }

    public static boolean registerChatSound() {
        return register("chatSoundPlay",
            "org.telegram.messenger.NotificationsController",
            "playInChatSound", 0,
            new Hook() {
                @Override
                protected void beforeHookedMethod(Param param) {
                    if (param.thisObject == null) {
                        return;
                    }
                    long now = android.os.SystemClock.elapsedRealtime();
                    if (Math.abs(now - lastSoundPlay) <= 500) {
                        return;
                    }
                    lastSoundPlay = now;
                    int setting = notificationSound;
                    int vibrateSetting = inChatVibration;
                    if (vibrateSetting != 0) {
                        vibrateInChat(vibrateSetting);
                    }
                    if (setting == 0) {
                        param.setResult(null);
                    }
                    if (setting == 2) {
                        try {
                            Object pool = fieldValueOrNull(param.thisObject,
                                "soundPool");
                            if (!(pool instanceof android.media.SoundPool)) {
                                return;
                            }
                            android.media.SoundPool soundPool =
                                (android.media.SoundPool) pool;
                            int sampleId = iosSoundPool != null
                                && iosSoundPool.get() == soundPool
                                ? iosSoundId : 0;
                            if (sampleId == 0) {
                                File sound = iosSoundFile();
                                if (sound == null || !sound.exists()) {
                                    com.quanta.core.QuantaLog.w(
                                        "QuantaJavaHooks",
                                        "[sound] iOS file missing path="
                                            + (sound == null ? "null"
                                                : sound.getAbsolutePath())
                                            + " exists=false, client fallback");
                                    return;
                                }
                                sampleId = soundPool.load(
                                    sound.getAbsolutePath(), 1);
                                iosSoundId = sampleId;
                                iosSoundPool = new java.lang.ref
                                    .WeakReference<android.media.SoundPool>(
                                        soundPool);
                                com.quanta.core.QuantaLog.i(
                                    "QuantaJavaHooks",
                                    "[sound] iOS load requested sample="
                                        + sampleId);
                            }
                            int streamId = sampleId == 0 ? 0
                                : soundPool.play(sampleId, 1.0f, 1.0f,
                                    1, 0, 1.0f);
                            if (streamId != 0) {
                                param.setResult(null);
                            } else {
                                com.quanta.core.QuantaLog.i(
                                    "QuantaJavaHooks",
                                    "[sound] iOS not ready, client fallback");
                            }
                        } catch (Throwable t) {
                            com.quanta.core.QuantaLog.e("QuantaJavaHooks",
                                "[sound] iOS play failed", t);
                        }
                    }
                }
            });
    }

    public static boolean registerSoundLoad() {
        return register("iosSoundPoolLoad", "android.media.SoundPool",
            "load", 3,
            new Hook() {
                @Override
                protected void afterHookedMethod(Param param) {
                    if (param.thisObject == null || param.args == null
                        || param.args.length < 2 || param.args[0] == null
                        || !(param.args[1] instanceof Number)) {
                        return;
                    }
                    try {
                        if (((Number) param.args[1]).intValue()
                                != resourceId("raw", "sound_in")
                            || notificationSound != 2) {
                            return;
                        }
                        File sound = iosSoundFile();
                        if (sound == null || !sound.exists()) {
                            com.quanta.core.QuantaLog.w("QuantaJavaHooks",
                                "[sound] iOS file missing path="
                                    + (sound == null ? "null"
                                        : sound.getAbsolutePath())
                                    + " exists=false, client fallback");
                            return;
                        }
                        android.media.SoundPool soundPool =
                            (android.media.SoundPool) param.thisObject;
                        int iosId = soundPool.load(
                            sound.getAbsolutePath(), 1);
                        iosSoundId = iosId;
                        iosSoundPool = new java.lang.ref
                            .WeakReference<android.media.SoundPool>(soundPool);
                        if (iosId != 0) {
                            param.setResult(Integer.valueOf(iosId));
                            com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                                "[sound] iOS load requested sample=" + iosId);
                        } else {
                            com.quanta.core.QuantaLog.e("QuantaJavaHooks",
                                "[sound] iOS load failed sample=0");
                        }
                    } catch (Throwable t) {
                        com.quanta.core.QuantaLog.e("QuantaJavaHooks",
                            "[sound] iOS load failed", t);
                    }
                }
            });
    }

    private static volatile Class<?> chatActivityClass;
    private static volatile java.lang.reflect.Constructor<?> visibleReactionCtor;

    private static Object currentChat() {
        try {
            Object fragment = lastFragment();
            if (chatActivityClass == null) {
                chatActivityClass = Class.forName(
                    "org.telegram.ui.ChatActivity");
            }
            if (fragment == null
                    || !chatActivityClass.isInstance(fragment)) {
                return null;
            }
            return callMethod(fragment, "getCurrentChat");
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "currentChat: caught Throwable", t);
            return null;
        }
    }

    private static boolean pinnedChannel() {
        Object chat = currentChat();
        if (chat == null) {
            return false;
        }
        Object megagroup = fieldValueOrNull(chat, "megagroup");
        return megagroup instanceof Boolean
            && !((Boolean) megagroup).booleanValue();
    }

    private static String allowedReactionsType() {
        Object chat = currentChat();
        if (chat == null || fieldValueOrNull(chat, "megagroup") == null) {
            return "TLGen_ChatReactions_chatReactionsAll";
        }
        try {
            Object controller = Class.forName(
                "org.telegram.messenger.MessagesController")
                .getMethod("getInstance", int.class)
                .invoke(null, Integer.valueOf(0));
            Object id = fieldValueOrNull(chat, "id");
            Method getChatFull = findMethod(controller.getClass(),
                "getChatFull", 1);
            Object full = getChatFull == null || !(id instanceof Number)
                ? null : getChatFull.invoke(controller,
                    Long.valueOf(((Number) id).longValue()));
            Object reactions = full == null ? null
                : fieldValueOrNull(full, "available_reactions");
            if (reactions != null) {
                return reactions.getClass().getSimpleName();
            }
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "allowedReactionsType: caught Throwable", ignored);
        }
        return "TLGen_ChatReactions_chatReactionsAll";
    }




    public static boolean registerPinnedEmojis() {
        boolean ok = register("pinnedEmojisRecent",
            "org.telegram.ui.Components.EmojiView", "getRecentEmoji", 0,
            new Hook() {
                @Override
                protected void afterHookedMethod(Param param) {
                    if (param.thisObject == null) {
                        return;
                    }
                    ArrayList<String> merged = pinnedEmojiMerged(
                        param.thisObject, param.getResult());
                    if (merged != null) {
                        param.setResult(merged);
                    }
                }
            });
        if (!ok) {
            com.quanta.core.QuantaLog.e("QuantaHooks",
                "[pinned-emojis] hook register failed"
                + " target=EmojiView.getRecentEmoji");
        }
        return ok;
    }

    public static boolean registerPinnedReactions() {
        boolean ok = register("pinnedReactionsVisibleList",
            "org.telegram.ui.Components.ReactionsContainerLayout",
            "setVisibleReactionsList", 2,
            new Hook() {
                @Override
                protected void beforeHookedMethod(Param param) {
                                        if (param.thisObject == null || param.args == null
                        || param.args.length < 1
                        || !(param.args[0] instanceof List)) {
                        return;
                    }
                    refreshPinnedCache();
                    if (!pinnedEnabledCache
                            || pinnedChatsEmptyCache
                                && pinnedChannelsEmptyCache) {
                        return;
                    }
                    try {
                        boolean isChannel = pinnedChannel();
                        org.json.JSONArray pinned = isChannel
                            ? pinnedChannelsCache : pinnedChatsCache;
                        if (pinned == null || pinned.length() == 0) {
                            return;
                        }
                        Object typeValue = fieldValueOrNull(
                            param.thisObject, "type");
                        if (typeValue instanceof Number
                            && ((Number) typeValue).intValue() != 0) {
                            return;
                        }
                        List<?> original = (List<?>) param.args[0];
                        pinnedOriginalReactions.put(param.thisObject,
                            new ArrayList<Object>(original));
                        String allowedType = null;
                        Set<Long> allowedHashes = new HashSet<Long>();
                        java.util.Map<String, String> allowedEmoticons =
                            new java.util.HashMap<String, String>();
                        for (int i = 0; i < original.size(); i++) {
                            Object reaction = original.get(i);
                            Object allowedHash = reaction == null ? null
                                : fieldValueOrNull(reaction, "hash");
                            if (allowedHash instanceof Number) {
                                allowedHashes.add(Long.valueOf(
                                    ((Number) allowedHash).longValue()));
                            }
                            Object allowedEmoticon = reaction == null ? null
                                : fieldValueOrNull(reaction, "emojicon");
                            if (allowedEmoticon instanceof String) {
                                allowedEmoticons.put(
                                    ((String) allowedEmoticon).replace("\uFE0F", ""),
                                    (String) allowedEmoticon);
                            }
                        }
                        if (visibleReactionCtor == null) {
                            visibleReactionCtor = Class.forName(
                                "org.telegram.ui.Components.Reactions"
                                + ".ReactionsLayoutInBubble$VisibleReaction")
                                .getDeclaredConstructor();
                        }
                        List<Object> newList = new ArrayList<Object>();
                        Set<Long> addedHashes = new HashSet<Long>();
                        for (int i = 0; i < pinned.length(); i++) {
                            JSONObject entry = pinned.optJSONObject(i);
                            if (entry == null) {
                                continue;
                            }
                            Object visible =
                                visibleReactionCtor.newInstance();
                            String emoticon =
                                entry.optString("emoticon", "");
                            long documentId =
                                entry.optLong("document_id", 0);
                            long hash;
                            if (emoticon.length() > 0) {
                                String canonical = allowedEmoticons.get(
                                    emoticon.replace("\uFE0F", ""));
                                if (canonical != null) {
                                    emoticon = canonical;
                                }
                                setFieldValue(visible, "emojicon", emoticon);
                                hash = emoticon.hashCode();
                            } else if (documentId != 0) {
                                setFieldValue(visible, "documentId",
                                    Long.valueOf(documentId));
                                hash = documentId;
                            } else {
                                continue;
                            }
                            setFieldValue(visible, "hash",
                                Long.valueOf(hash));
                            boolean found = allowedHashes.contains(
                                Long.valueOf(hash));
                            if (!found && allowedType == null) {
                                allowedType = allowedReactionsType();
                            }
                            if (found || allowedType.indexOf("All") >= 0) {
                                if (!addedHashes.contains(
                                        Long.valueOf(hash))) {
                                    newList.add(visible);
                                    addedHashes.add(Long.valueOf(hash));
                                }
                            }
                        }
                        if (newList.isEmpty()) {
                            pinnedApplied.put(param.thisObject, Boolean.FALSE);
                            pinnedOriginalReactions.remove(
                                param.thisObject);
                            com.quanta.core.QuantaLog.w("QuantaHooks",
                                "[pinned-reactions] no pinned allowed"
                                + " in this chat channel=" + isChannel
                                + " pinned=" + pinned.length()
                                + " original=" + original.size()
                                + " allowedType=" + allowedType
                                + ", keeping client reactions");
                            return;
                        }
                        setFieldValue(param.thisObject,
                            "showExpandableReactions", Boolean.TRUE);
                        pinnedApplied.put(param.thisObject, Boolean.TRUE);
                        param.args[0] = newList;
                        com.quanta.core.QuantaLog.i("QuantaHooks",
                            "[pinned-reactions] applied channel="
                            + isChannel + " pinned=" + pinned.length()
                            + " shown=" + newList.size()
                            + " original=" + original.size());
                                            } catch (Throwable ignored) {
                        com.quanta.core.QuantaLog.e("QuantaJavaHooks", "beforeHookedMethod: caught Throwable", ignored);
                    }
                }

                @Override
                protected void afterHookedMethod(Param param) {
                    if (param.thisObject == null) {
                                                return;
                    }
                    List<?> original = pinnedOriginalReactions.remove(
                        param.thisObject);
                    if (original == null) {
                                                return;
                    }
                    Object allReactions = fieldValueOrNull(
                        param.thisObject, "allReactionsList");
                    if (allReactions instanceof List) {
                        ((List) allReactions).clear();
                        ((List) allReactions).addAll(original);
                    }
                                        if (param.thisObject instanceof View) {
                        ViewGroup.LayoutParams layoutParams =
                            ((View) param.thisObject).getLayoutParams();
                        if (layoutParams != null) {
                            layoutParams.width =
                                ViewGroup.LayoutParams.MATCH_PARENT;
                        }
                    }
                                    }
            });
        boolean windowOk = register("pinnedReactionsWindowType",
            "org.telegram.ui.Components.ReactionsContainerLayout",
            "getWindowType", 0,
            new Hook() {
                @Override
                protected void afterHookedMethod(Param param) {
                    if (param.thisObject == null
                        || !(param.getResult() instanceof Number)
                        || ((Number) param.getResult()).intValue() != 8) {
                        return;
                    }
                    try {
                        refreshPinnedCache();
                        if (!pinnedEnabledCache
                                || pinnedChatsEmptyCache
                                    && pinnedChannelsEmptyCache) {
                            return;
                        }
                        boolean isChannel = pinnedChannel();
                        if (isChannel ? pinnedChannelsEmptyCache
                                : pinnedChatsEmptyCache) {
                            return;
                        }
                        Object typeValue = fieldValueOrNull(
                            param.thisObject, "type");
                        if (typeValue instanceof Number
                            && ((Number) typeValue).intValue() != 0) {
                            return;
                        }
                        if (!Boolean.TRUE.equals(
                                pinnedApplied.get(param.thisObject))) {
                            return;
                        }
                        param.setResult(Integer.valueOf(1));
                    } catch (Throwable ignored) {
                        com.quanta.core.QuantaLog.e("QuantaJavaHooks", "afterHookedMethod: caught Throwable", ignored);
                    }
                }
            }) && ok;
        boolean scrimOk = register("pinnedReactionsScrimMeasure",
            "org.telegram.ui.Components.ChatScrimPopupContainerLayout",
            "onMeasure", 2,
            new Hook() {
                @Override
                protected void beforeHookedMethod(Param param) {
                    refreshPinnedCache();
                    if (!pinnedEnabledCache
                            || pinnedChatsEmptyCache
                                && pinnedChannelsEmptyCache) {
                        return;
                    }
                    Object reactions = param.thisObject == null ? null
                        : fieldValueOrNull(param.thisObject,
                            "reactionsLayout");
                    if (reactions != null) {
                        pinnedScrimFlip(reactions);
                    }
                }

                @Override
                protected void afterHookedMethod(Param param) {
                    if (pinnedScrimSaved.isEmpty()) {
                        return;
                    }
                    Object reactions = param.thisObject == null ? null
                        : fieldValueOrNull(param.thisObject,
                            "reactionsLayout");
                    if (reactions != null) {
                        pinnedScrimRestore(reactions);
                    }
                }
            });
        return scrimOk && windowOk && ok;
    }

    public static boolean registerEditFileName() {
        return register("editFileNameOptions",
            "org.telegram.ui.MessageSendPreview", "setItemOptions", 1,
            new Hook() {
                @Override
                protected void beforeHookedMethod(Param param) {
                    if (param.thisObject == null || param.args == null
                        || param.args.length < 1 || param.args[0] == null
                        || !gated(22)) {
                        return;
                    }
                    QuantaEditFileName.onSetItemOptions(param.thisObject,
                        param.args[0]);
                }
            });
    }

    private static Object sendHelper(int account) throws Exception {
        return Class.forName("org.telegram.messenger.SendMessagesHelper")
            .getMethod("getInstance", int.class)
            .invoke(null, Integer.valueOf(account));
    }

    private static void sendParams(Object helper, Object params) {
        Method send = findMethod(helper.getClass(), "sendMessage", 1);
        if (send == null) {
            return;
        }
        fwdInchatBypass = true;
        try {
            send.invoke(helper, params);
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "sendParams: caught Throwable", ignored);
        } finally {
            fwdInchatBypass = false;
        }
    }

    private static void flushForwardComments(boolean clearFirst) {
        if (fwdInchatSaved.isEmpty()) {
            return;
        }
        List<Object[]> saved = new ArrayList<Object[]>(fwdInchatSaved);
        if (clearFirst) {
            fwdInchatSaved.clear();
        }
        for (Object[] entry : saved) {
            try {
                int account = entry[2] instanceof Number
                    ? ((Number) entry[2]).intValue() : 0;
                sendParams(sendHelper(account), entry[0]);
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaJavaHooks", "flushForwardComments: caught Throwable", ignored);
            }
        }
        if (!clearFirst) {
            fwdInchatSaved.clear();
        }
    }

    public static boolean registerForwardComments() {
        boolean ok = register("forwardCommentCapture",
            "org.telegram.ui.ChatActivity", "didSelectDialogs", 8,
            new Hook() {
                @Override
                protected void beforeHookedMethod(Param param) {
                    if (param.thisObject == null || param.args == null
                        || param.args.length < 3 || param.args[2] == null
                        || !gated(53)) {
                        return;
                    }
                    try {
                        String message = param.args[2].toString();
                        if (message.length() == 0) {
                            return;
                        }
                        List<Object> didList = new ArrayList<Object>();
                        if (param.args[1] instanceof List) {
                            didList.addAll((List<?>) param.args[1]);
                        } else if (param.args[1] != null) {
                            return;
                        }
                        Object account = callMethod(param.thisObject,
                            "getCurrentAccount");
                        fwdSavedStack.add(new Object[]{message, didList,
                            account});
                        param.args[2] = null;
                    } catch (Throwable ignored) {
                        com.quanta.core.QuantaLog.e("QuantaJavaHooks", "beforeHookedMethod: caught Throwable", ignored);
                    }
                }

                @Override
                protected void afterHookedMethod(Param param) {
                    if (fwdSavedStack.isEmpty()) {
                        return;
                    }
                    Object[] saved =
                        fwdSavedStack.remove(fwdSavedStack.size() - 1);
                    try {
                        String message = (String) saved[0];
                        List<?> didList = (List<?>) saved[1];
                        int account = saved[2] instanceof Number
                            ? ((Number) saved[2]).intValue() : 0;
                        Object helper = sendHelper(account);
                        Class<?> paramsClass = Class.forName(
                            "org.telegram.messenger.SendMessagesHelper"
                            + "$SendMessageParams");
                        Method of = null;
                        for (Method method
                                : paramsClass.getDeclaredMethods()) {
                            if (method.getName().equals("of")
                                && method.getParameterTypes().length == 14
                                && method.getParameterTypes()[0]
                                    == String.class) {
                                of = method;
                                break;
                            }
                        }
                        if (of == null) {
                            return;
                        }
                        of.setAccessible(true);
                        for (Object did : didList) {
                            try {
                                Object dialogId = did == null ? null
                                    : fieldValueOrNull(did, "dialogId");
                                long peer = dialogId instanceof Number
                                    ? ((Number) dialogId).longValue()
                                    : Long.parseLong(String.valueOf(did));
                                Object params = of.invoke(null, message,
                                    Long.valueOf(peer), null, null, null,
                                    Boolean.TRUE, null, null, null,
                                    Boolean.TRUE, Integer.valueOf(0),
                                    Integer.valueOf(0), null, Boolean.FALSE);
                                sendParams(helper, params);
                            } catch (Throwable ignored) {
                                com.quanta.core.QuantaLog.e("QuantaJavaHooks", "afterHookedMethod: caught Throwable", ignored);
                            }
                        }
                    } catch (Throwable ignored) {
                        com.quanta.core.QuantaLog.e("QuantaJavaHooks", "afterHookedMethod: caught Throwable", ignored);
                    }
                }
            });
        ok = register("forwardCommentSend",
            "org.telegram.ui.ChatActivity", "forwardMessages", 6,
            new Hook() {
                @Override
                protected void afterHookedMethod(Param param) {
                    flushForwardComments(false);
                }
            }) && ok;
        ok = register("forwardCommentGate",
            "org.telegram.messenger.SendMessagesHelper", "sendMessage", 1,
            new Hook() {
                @Override
                protected void beforeHookedMethod(Param param) {
                    if (param.thisObject == null || param.args == null
                        || param.args.length < 1 || param.args[0] == null
                        || fwdInchatBypass
                        || !gated(53)) {
                        return;
                    }
                    try {
                        Object params = param.args[0];
                        Object message =
                            fieldValueOrNull(params, "message");
                        if (!(message instanceof String)
                            || ((String) message).length() == 0
                            || fieldValueOrNull(params,
                                "replyToStoryItem") != null) {
                            return;
                        }
                        Object fragment = lastFragment();
                        if (fragment == null || !Class.forName(
                                "org.telegram.ui.ChatActivity")
                                .isInstance(fragment)) {
                            return;
                        }
                        boolean isForward = false;
                        Object preview = fieldValueOrNull(fragment,
                            "messagePreviewParams");
                        Object forward = preview == null ? null
                            : fieldValueOrNull(preview, "forwardMessages");
                        Object messages = forward == null ? null
                            : fieldValueOrNull(forward, "messages");
                        if (messages instanceof List
                            && !((List<?>) messages).isEmpty()) {
                            isForward = true;
                        }
                        if (!isForward) {
                            Object dialog = fieldValueOrNull(fragment,
                                "visibleDialog");
                            if (dialog != null && Class.forName(
                                    "org.telegram.ui.Components.ShareAlert")
                                    .isInstance(dialog)) {
                                Object sending = fieldValueOrNull(dialog,
                                    "sendingMessageObjects");
                                if (sending instanceof List
                                    && !((List<?>) sending).isEmpty()) {
                                    isForward = true;
                                }
                            }
                        }
                        if (!isForward) {
                            return;
                        }
                        Object peer = fieldValueOrNull(params, "peer");
                        Object account = fieldValueOrNull(param.thisObject,
                            "currentAccount");
                        long now = System.currentTimeMillis();
                        fwdInchatSaved.removeIf(entry -> entry.length < 4
                            || now - longValue(entry[3]) > 120000);
                        fwdInchatSaved.add(new Object[]{params, peer,
                            account == null ? Integer.valueOf(0) : account,
                            Long.valueOf(now)});
                        param.setResult(null);
                    } catch (Throwable ignored) {
                        com.quanta.core.QuantaLog.e("QuantaJavaHooks", "beforeHookedMethod: caught Throwable", ignored);
                    }
                }
            }) && ok;
        Hook flushHook = new Hook() {
            @Override
            protected void afterHookedMethod(Param param) {
                flushForwardComments(true);
            }
        };
        register("forwardCommentFlushList",
            "org.telegram.messenger.SendMessagesHelper", "sendMessage", 7,
            flushHook);
        register("forwardCommentFlushList2",
            "org.telegram.messenger.SendMessagesHelper", "sendMessage", 12,
            flushHook);
        return ok;
    }

    private static Object callExact(Object target, String methodName,
            Class<?>[] types, Object... args) throws Exception {
        for (Class<?> c = target.getClass(); c != null; c = c.getSuperclass()) {
            try {
                Method method = c.getDeclaredMethod(methodName, types);
                method.setAccessible(true);
                return method.invoke(target, args);
            } catch (NoSuchMethodException ignored) {
            }
        }
        throw new NoSuchMethodException(methodName);
    }

    private static Object callStaticExact(String className, String methodName,
            Class<?>[] types, Object... args) throws Exception {
        Method method = Class.forName(className).getDeclaredMethod(methodName, types);
        method.setAccessible(true);
        return method.invoke(null, args);
    }

    private static long longValue(Object value) {
        return value instanceof Number ? ((Number) value).longValue() : 0;
    }

    private static int intValue(Object value) {
        return value instanceof Number ? ((Number) value).intValue() : 0;
    }

    private static boolean registerMessageMenuHooks() {
        boolean ok = register("messageMenuFill", "org.telegram.ui.ChatActivity",
            "fillMessageMenu", 4,
            new Hook() {
                @Override
                protected void afterHookedMethod(Param param) {
                    if (param.thisObject == null || param.args == null
                        || param.args.length < 4 || param.args[0] == null
                        || !(param.args[1] instanceof List)
                        || !(param.args[2] instanceof List)
                        || !(param.args[3] instanceof List)) {
                        return;
                    }
                    try {
                        lastMenuMessage = param.args[0];
                        List<Integer> allowed = new ArrayList<Integer>();
                        for (QuantaMenuRegistry.MenuItem item
                                : QuantaMenuRegistry.enabledItems()) {
                            int optionId = item.optionId;
                            if (menuCondition(optionId, param.args[0],
                                    param.thisObject)) {
                                allowed.add(Integer.valueOf(optionId));
                            }
                        }
                        int[] allowedIds = new int[allowed.size()];
                        for (int i = 0; i < allowed.size(); i++) {
                            allowedIds[i] = allowed.get(i).intValue();
                        }
                        QuantaMenuInjector.injectMenuItems((List) param.args[1],
                            (List) param.args[2], (List) param.args[3], allowedIds);
                        com.quanta.chats.QuantaContextMenu.applyToMenu(
                            (List) param.args[1], (List) param.args[2],
                            (List) param.args[3], param.thisObject,
                            param.args[0]);
                    } catch (Throwable ignored) {
                        com.quanta.core.QuantaLog.e("QuantaJavaHooks", "afterHookedMethod: caught Throwable", ignored);
                    }
                }
            });
        if (com.quanta.chats.QuantaContextMenu.modified()) {
            ok = register("messageMenuActionRow",
                "com.exteragram.messenger.components.ActionRow",
                "updateItems", 2,
                new Hook() {
                    @Override
                    protected void beforeHookedMethod(Param param) {
                        if (param.args != null && param.args.length > 0
                                && param.args[0] instanceof List) {
                            List replacement = com.quanta.chats.QuantaContextMenu.applyToActionRow(
                                    (List) param.args[0]);
                            if (replacement != null) {
                                param.args[0] = replacement;
                            }
                        }
                    }
                }) && ok;
        }
        ok = register("messageMenuProcess", "org.telegram.ui.ChatActivity",
            "processSelectedOption", 1,
            new Hook() {
                @Override
                protected void beforeHookedMethod(Param param) {
                    if (param.thisObject == null || param.args == null
                        || param.args.length < 1
                        || !(param.args[0] instanceof Number)) {
                        return;
                    }
                    int optionId = ((Number) param.args[0]).intValue();
                    if (!isMenuOption(optionId)) {
                        return;
                    }
                    try {
                        Object message = fieldValueOrNull(param.thisObject,
                            "selectedObject");
                        if (message == null) {
                            message = lastMenuMessage;
                        }
                        try {
                            callMethod(param.thisObject, "closeMenu");
                        } catch (Throwable ignored) {
                            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "beforeHookedMethod: caught Throwable", ignored);
                        }
                        menuClick(optionId, param.thisObject, message);
                        param.setResult(null);
                    } catch (Throwable ignored) {
                        com.quanta.core.QuantaLog.e("QuantaJavaHooks", "beforeHookedMethod: caught Throwable", ignored);
                    }
                }
            }) && ok;
        return ok;
    }

    private static boolean isMenuOption(int optionId) {
        return optionId == 2045 || optionId == 2033 || optionId == 9999
            || optionId == 2046 || optionId == 2051 || optionId == 2052
            || optionId == 2053;
    }

    private static boolean registerMenuItem(String textKey, String fallback,
            int optionId, int iconRes, boolean insertTop, int positionBefore) {
        if (iconRes == 0) {
            return false;
        }
        int handle = QuantaMenuRegistry.registerItem(QuantaStrings.get(textKey, fallback),
            optionId, iconRes, insertTop, positionBefore, -1);
        if (handle >= 0) {
            menuItemHandles.put(Integer.valueOf(optionId), Integer.valueOf(handle));
        }
        return registerMessageMenuHooks();
    }

    private static boolean menuCondition(int optionId, Object message,
            Object chatActivity) {
        try {
            if (optionId == 2045) {
                return message != null && gated(17);
            }
            if (optionId == 2033) {
                return canReplyPrivate(message);
            }
            if (optionId == 9999) {
                return canNoQuote(message);
            }
            if (optionId == 2046) {
                return canRemoveFromFeed(message, chatActivity);
            }
            if (optionId == 2051) {
                return canCopyDocument(message);
            }
            if (optionId == 2052) {
                return canPasteDocument(message, chatActivity);
            }
            if (optionId == 2053) {
                return canPastePhoto(message, chatActivity);
            }
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "menuCondition: caught Throwable", ignored);
        }
        return false;
    }

    private static void menuClick(int optionId, Object chatActivity,
            Object message) {
        if (optionId == 2045) {
            bookmarkTap(chatActivity, message);
        } else if (optionId == 2033) {
            replyPrivately(chatActivity, message);
        } else if (optionId == 9999) {
            forwardNoQuote(chatActivity, message);
        } else if (optionId == 2046) {
            removeFromFeed(chatActivity, message);
        } else if (optionId == 2051) {
            copyDocument(chatActivity, message);
        } else if (optionId == 2052) {
            pasteDocument(chatActivity, message);
        } else if (optionId == 2053) {
            pastePhoto(chatActivity, message);
        }
    }


    private static Object documentOf(Object message) {
        try {
            Object document = message == null ? null
                : callMethod(message, "getDocument");
            if (document == null
                    || longValue(fieldValueOrNull(document, "id")) == 0
                    || longValue(fieldValueOrNull(document,
                        "access_hash")) == 0) {
                return null;
            }
            return document;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.w("QuantaHooks",
                "[copy-document] document lookup failed: " + t);
            return null;
        }
    }

    private static boolean canCopyDocument(Object message) {
        try {
            if (message == null || !gated(19)
                    || documentOf(message) == null
                    || callBoolean(message, "isSticker")
                    || callBoolean(message, "isVoice")
                    || callBoolean(message, "isRoundVideo")) {
                return false;
            }
            Object owner = messageOwner(message);
            return owner != null
                && !Boolean.TRUE.equals(fieldValueOrNull(owner, "noforwards"));
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.w("QuantaHooks",
                "[copy-document] copy check failed: " + t);
            return false;
        }
    }

    private static Object[] pasteMenuState(Object message,
            Object chatActivity) {
        long now = System.currentTimeMillis();
        Object[] cache = pasteMenuCache;
        if (cache != null
                && ((WeakReference<?>) cache[0]).get() == message
                && ((WeakReference<?>) cache[1]).get() == chatActivity
                && now - ((Long) cache[4]).longValue() < 250) {
            return cache;
        }
        Object[] latest = latestPasteEntry(chatActivity);
        boolean target = latest != null
            && canPasteTarget(message, chatActivity);
        cache = new Object[]{new WeakReference<Object>(message),
            new WeakReference<Object>(chatActivity), latest,
            Boolean.valueOf(target), Long.valueOf(now)};
        pasteMenuCache = cache;
        return cache;
    }

    private static boolean canPasteDocument(Object message,
            Object chatActivity) {
        Object[] state = pasteMenuState(message, chatActivity);
        Object[] latest = (Object[]) state[2];
        return latest != null && !Boolean.TRUE.equals(latest[0])
            && Boolean.TRUE.equals(state[3]);
    }

    private static boolean canPastePhoto(Object message,
            Object chatActivity) {
        try {
            Object[] state = pasteMenuState(message, chatActivity);
            Object[] latest = (Object[]) state[2];
            return latest != null && Boolean.TRUE.equals(latest[0])
                && Boolean.TRUE.equals(state[3]);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.w("QuantaHooks",
                "[copy-document] paste photo check failed: " + t);
            return false;
        }
    }

    private static void prunePasteHistory(long now) {
        synchronized (pasteHistory) {
            int before = pasteHistory.size();
            for (int i = pasteHistory.size() - 1; i >= 0; i--) {
                if (now - longValue(pasteHistory.get(i)[4])
                        > pasteHistoryTtlMs) {
                    pasteHistory.remove(i);
                }
            }
            if (pasteHistory.size() != before) {
                com.quanta.core.QuantaLog.i("QuantaHooks",
                    "[copy-document] clipboard history expired="
                        + (before - pasteHistory.size())
                        + " size=" + pasteHistory.size());
            }
        }
    }

    private static void addPasteEntry(boolean photo, Object document,
            int account, Uri uri, long copiedAt, boolean refresh) {
        String key = photo ? "photo:" + uri
            : "document:" + account + ":"
                + longValue(fieldValueOrNull(document, "id"));
        synchronized (pasteHistory) {
            prunePasteHistory(System.currentTimeMillis());
            for (int i = 0; i < pasteHistory.size(); i++) {
                if (key.equals(pasteHistory.get(i)[5])) {
                    if (!refresh) {
                        return;
                    }
                    pasteHistory.remove(i);
                    break;
                }
            }
            pasteHistory.add(0, new Object[] {Boolean.valueOf(photo),
                document, Integer.valueOf(account), uri,
                Long.valueOf(copiedAt), key});
            while (pasteHistory.size() > pasteHistoryMax) {
                pasteHistory.remove(pasteHistory.size() - 1);
            }
            com.quanta.core.QuantaLog.i("QuantaHooks",
                "[copy-document] clipboard history added type="
                    + (photo ? "photo" : "document")
                    + " size=" + pasteHistory.size());
        }
    }

    private static void syncClipboardPhoto(boolean refresh) {
        long now = System.currentTimeMillis();
        if (!refresh && now - lastPasteClipboardSync < 500) {
            return;
        }
        lastPasteClipboardSync = now;
        Uri uri = clipboardPhotoUri();
        if (uri == null) {
            return;
        }
        long copiedAt = lastClipboardTimestamp > 0
            ? lastClipboardTimestamp : now;
        if (now - copiedAt > pasteHistoryTtlMs) {
            com.quanta.core.QuantaLog.i("QuantaHooks",
                "[copy-document] clipboard photo expired ageMs="
                    + (now - copiedAt));
            return;
        }
        boolean newer = refresh;
        synchronized (pasteHistory) {
            for (Object[] entry : pasteHistory) {
                if (("photo:" + uri).equals(entry[5])) {
                    if (copiedAt <= longValue(entry[4])) {
                        return;
                    }
                    newer = true;
                }
            }
            if (!pasteHistory.isEmpty()
                    && copiedAt > longValue(pasteHistory.get(0)[4])) {
                newer = true;
            }
        }
        addPasteEntry(true, null, -1, uri, copiedAt, newer);
    }

    private static ArrayList<Object[]> pasteEntries(Object chatActivity) {
        syncClipboardPhoto(false);
        prunePasteHistory(System.currentTimeMillis());
        int account = chatActivity == null ? -1
            : intValue(callMethod(chatActivity, "getCurrentAccount"));
        ArrayList<Object[]> entries = new ArrayList<Object[]>();
        synchronized (pasteHistory) {
            for (Object[] entry : pasteHistory) {
                if (Boolean.TRUE.equals(entry[0])
                        || intValue(entry[2]) == account) {
                    entries.add(entry);
                }
            }
        }
        return entries;
    }

    private static Object[] latestPasteEntry(Object chatActivity) {
        if (chatActivity == null || !gated(19)) {
            return null;
        }
        ArrayList<Object[]> entries = pasteEntries(chatActivity);
        return entries.isEmpty() ? null : entries.get(0);
    }

    private static void registerPasteClipboardListener() {
        if (pasteClipListener != null || appContext() == null) {
            return;
        }
        try {
            ClipboardManager clipboard = (ClipboardManager) appContext()
                .getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard == null) {
                return;
            }
            pasteClipListener =
                new ClipboardManager.OnPrimaryClipChangedListener() {
                    @Override
                    public void onPrimaryClipChanged() {
                        if (!gated(19)) {
                            return;
                        }
                        com.quanta.core.QuantaLog.i("QuantaHooks",
                            "[copy-document] clipboard changed");
                        syncClipboardPhoto(true);
                    }
                };
            clipboard.addPrimaryClipChangedListener(pasteClipListener);
            com.quanta.core.QuantaLog.i("QuantaHooks",
                "[copy-document] clipboard listener registered deferred=true");
        } catch (Throwable t) {
            pasteClipListener = null;
            com.quanta.core.QuantaLog.w("QuantaHooks",
                "[copy-document] clipboard listener failed: " + t);
        }
    }

    private static String lastClipboardPhotoLog;

    private static boolean clipboardUriIsImage(Context context, Uri uri,
            boolean imageClip) {
        String key = uri + "|" + imageClip;
        Boolean cached = clipboardImageCache.get(key);
        if (cached != null) {
            return cached.booleanValue();
        }
        boolean result = clipboardUriIsImageUncached(context, uri,
            imageClip);
        if (clipboardImageCache.size() > 32) {
            clipboardImageCache.clear();
        }
        clipboardImageCache.put(key, Boolean.valueOf(result));
        return result;
    }

    private static boolean clipboardUriIsImageUncached(Context context,
            Uri uri, boolean imageClip) {
        String type = null;
        try {
            type = context.getContentResolver().getType(uri);
        } catch (Throwable ignored) {
        }
        if (type != null && type.startsWith("image/")) {
            return true;
        }
        String path = uri.getLastPathSegment();
        path = path == null ? "" : path.toLowerCase(java.util.Locale.US);
        if (path.endsWith(".jpg") || path.endsWith(".jpeg")
                || path.endsWith(".png") || path.endsWith(".webp")
                || path.endsWith(".gif") || path.endsWith(".heic")
                || path.endsWith(".heif") || path.endsWith(".bmp")) {
            return true;
        }
        if (type != null && !type.equals("application/octet-stream")
                && !imageClip) {
            return false;
        }
        try {
            android.graphics.BitmapFactory.Options bounds =
                new android.graphics.BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            java.io.InputStream in = context.getContentResolver()
                .openInputStream(uri);
            android.graphics.BitmapFactory.decodeStream(in, null, bounds);
            if (in != null) {
                in.close();
            }
            return bounds.outWidth > 0 && bounds.outHeight > 0;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.w("QuantaHooks",
                "[copy-document] clipboard image check failed uri="
                    + uri.getScheme() + "://" + uri.getAuthority()
                    + " type=" + type + " error=" + t);
            return false;
        }
    }

    private static void addClipboardCandidates(ArrayList<Uri> candidates,
            String text) {
        if (text == null) {
            return;
        }
        Matcher match = Pattern.compile(
            "(?i)(?:content|file):/{1,3}[^\\s\"'<>]+"
                + "|/(?:storage|sdcard)/[^\\s\"'<>]+?\\."
                + "(?:jpg|jpeg|png|webp|gif|heic|heif|bmp)")
            .matcher(text);
        while (match.find()) {
            String value = match.group();
            Uri uri = value.startsWith("/")
                ? Uri.fromFile(new File(value)) : Uri.parse(value);
            if (!candidates.contains(uri)) {
                candidates.add(uri);
            }
        }
    }

    private static Uri latestScreenshotUri(Context context, long afterMs) {
        long now = System.currentTimeMillis();
        long afterSec = Math.max((now - pasteHistoryTtlMs) / 1000,
            afterMs / 1000);
        boolean relative = android.os.Build.VERSION.SDK_INT >= 29;
        String selection = "date_added>? AND ("
            + (relative ? "relative_path LIKE ? OR " : "")
            + "_display_name LIKE ?)";
        String[] args = relative
            ? new String[]{String.valueOf(afterSec), "%Screenshots%",
                "Screenshot%"}
            : new String[]{String.valueOf(afterSec), "Screenshot%"};
        android.database.Cursor cursor = null;
        try {
            cursor = context.getContentResolver().query(
                android.provider.MediaStore.Images.Media
                    .EXTERNAL_CONTENT_URI,
                new String[]{"_id", "date_added"}, selection, args,
                "date_added DESC");
            if (cursor != null && cursor.moveToFirst()) {
                lastClipboardTimestamp = cursor.getLong(1) * 1000;
                return android.content.ContentUris.withAppendedId(
                    android.provider.MediaStore.Images.Media
                        .EXTERNAL_CONTENT_URI, cursor.getLong(0));
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.w("QuantaHooks",
                "[copy-document] screenshot clipboard check failed: " + t);
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
        return null;
    }

    private static Uri clipboardPhotoUri() {
        Context context = appContext();
        if (context == null) {
            return null;
        }
        ClipboardManager clipboard = (ClipboardManager)
            context.getSystemService(Context.CLIPBOARD_SERVICE);
        ClipData clip = clipboard == null ? null : clipboard.getPrimaryClip();
        if (clip == null) {
            return null;
        }
        ClipDescription description = clip.getDescription();
        lastClipboardTimestamp = description != null
            && android.os.Build.VERSION.SDK_INT >= 26
            ? description.getTimestamp() : 0;
        boolean imageClip = description != null
            && description.hasMimeType("image/*");
        long clipTimestamp = lastClipboardTimestamp;
        Object[] parseCache = clipboardParseCache;
        if (clipTimestamp > 0 && parseCache != null
                && ((Long) parseCache[0]).longValue() == clipTimestamp
                && ((Integer) parseCache[1]).intValue()
                    == clip.getItemCount()
                && ((Boolean) parseCache[2]).booleanValue()
                    == imageClip) {
            Uri cached = (Uri) parseCache[3];
            return cached != null ? cached
                : latestScreenshotUri(context, clipTimestamp);
        }
        ArrayList<Uri> candidates = new ArrayList<Uri>();
        StringBuilder kinds = new StringBuilder();
        for (int i = 0; i < clip.getItemCount(); i++) {
            ClipData.Item item = clip.getItemAt(i);
            int before = candidates.size();
            if (item.getUri() != null
                    && !candidates.contains(item.getUri())) {
                candidates.add(item.getUri());
            }
            Intent intent = item.getIntent();
            if (intent != null) {
                Object stream = intent.getParcelableExtra(Intent.EXTRA_STREAM);
                Uri streamUri = stream instanceof Uri ? (Uri) stream
                    : intent.getData();
                if (streamUri != null && !candidates.contains(streamUri)) {
                    candidates.add(streamUri);
                }
                Object clipData = intent.getParcelableExtra("clipData");
                if (clipData instanceof ClipData) {
                    ClipData nested = (ClipData) clipData;
                    for (int j = 0; j < nested.getItemCount(); j++) {
                        Uri nestedUri = nested.getItemAt(j).getUri();
                        if (nestedUri != null
                                && !candidates.contains(nestedUri)) {
                            candidates.add(nestedUri);
                        }
                    }
                }
            }
            addClipboardCandidates(candidates, item.getHtmlText());
            if (item.getText() != null) {
                addClipboardCandidates(candidates,
                    item.getText().toString());
            }
            try {
                CharSequence coerced = item.coerceToText(context);
                addClipboardCandidates(candidates,
                    coerced == null ? null : coerced.toString());
            } catch (Throwable ignored) {
            }
            kinds.append(candidates.size() > before ? " uri" : intent != null
                    ? " intent" : item.getHtmlText() != null ? " html"
                    : item.getText() != null ? " text" : " empty");
        }
        Uri best = null;
        int bestScore = -1;
        for (int i = 0; i < candidates.size(); i++) {
            Uri uri = candidates.get(i);
            if (!("content".equals(uri.getScheme())
                    || "file".equals(uri.getScheme())
                    || "android.resource".equals(uri.getScheme()))) {
                continue;
            }
            if (!clipboardUriIsImage(context, uri, imageClip)) {
                continue;
            }
            String value = String.valueOf(uri).toLowerCase(
                java.util.Locale.US);
            int score = i;
            if (value.contains("screenshot")) {
                score += 100;
            }
            if (value.contains("media")) {
                score += 10;
            }
            if (score > bestScore) {
                bestScore = score;
                best = uri;
            }
        }
        boolean screenshot = false;
        if (best == null) {
            best = latestScreenshotUri(context, clipTimestamp);
            screenshot = best != null;
        }
        if (best != null) {
            String log = "candidates=" + candidates.size()
                + " source=" + (screenshot ? "screenshot" : "clipboard")
                + " chosen=" + best.getScheme() + "://"
                + best.getAuthority();
            if (!log.equals(lastClipboardPhotoLog)) {
                lastClipboardPhotoLog = log;
                com.quanta.core.QuantaLog.i("QuantaHooks",
                    "[copy-document] paste photo clipboard " + log);
            }
            if (clipTimestamp > 0) {
                clipboardParseCache = new Object[]{
                    Long.valueOf(clipTimestamp),
                    Integer.valueOf(clip.getItemCount()),
                    Boolean.valueOf(imageClip), best};
            }
            return best;
        }
        StringBuilder mimes = new StringBuilder();
        if (description != null) {
            for (int i = 0; i < description.getMimeTypeCount(); i++) {
                mimes.append(i == 0 ? "" : ",").append(description.getMimeType(i));
            }
        }
        String log = "mimes=" + mimes + " items=" + clip.getItemCount() + kinds;
        if (!log.equals(lastClipboardPhotoLog)) {
            lastClipboardPhotoLog = log;
            com.quanta.core.QuantaLog.i("QuantaHooks",
                "[copy-document] paste photo clipboard no photo " + log);
        }
        if (clipTimestamp > 0) {
            clipboardParseCache = new Object[]{
                Long.valueOf(clipTimestamp),
                Integer.valueOf(clip.getItemCount()),
                Boolean.valueOf(imageClip), null};
        }
        return null;
    }

    private static boolean canPasteTarget(Object message,
            Object chatActivity) {
        try {
            if (message == null || chatActivity == null
                    || !gated(19)
                    || intValue(callMethod(message, "getId")) <= 0
                    || documentOf(message) != null) {
                return false;
            }
            int type = intValue(fieldValueOrNull(message, "type"));
            Object owner = messageOwner(message);
            if (owner == null || (type != 0 && type != 19)
                    || fieldValueOrNull(owner, "action") != null
                    || !callBoolean(message, "canEditMedia")) {
                return false;
            }
            Object chat = fieldValueOrNull(chatActivity, "currentChat");
            Object canEdit = callExact(message, "canEditMessage",
                new Class<?>[] {Class.forName("org.telegram.tlgen.TLGen_Chat")},
                chat);
            if (!Boolean.TRUE.equals(canEdit)) {
                return false;
            }
            Object text = fieldValueOrNull(owner, "message");
            int limit = 1024;
            try {
                Object controller = callMethod(chatActivity,
                    "getMessagesController");
                int clientLimit = controller == null ? 0
                    : intValue(callMethod(controller,
                        "getCaptionMaxLengthLimit"));
                if (clientLimit > 0) {
                    limit = clientLimit;
                }
            } catch (Throwable ignored) {
            }
            return text == null || String.valueOf(text).length() <= limit;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.w("QuantaHooks",
                "[copy-document] paste check failed: " + t);
            return false;
        }
    }

    private static void copyDocument(Object chatActivity, Object message) {
        com.quanta.core.QuantaLog.i("QuantaHooks",
            "[copy-document] copy tapped");
        try {
            Object document = canCopyDocument(message)
                ? documentOf(message) : null;
            if (document == null) {
                com.quanta.core.QuantaLog.w("QuantaHooks",
                    "[copy-document] copy rejected: no copyable document");
                return;
            }
            int account = intValue(callMethod(chatActivity,
                "getCurrentAccount"));
            addPasteEntry(false, document, account, null,
                System.currentTimeMillis(), true);
            com.quanta.core.QuantaLog.i("QuantaHooks",
                "[copy-document] copy success account=" + account
                    + " document="
                    + longValue(fieldValueOrNull(document, "id")));
            showCopyBulletin(chatActivity,
                QuantaStrings.get("document_copied", "Document copied"));
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaHooks",
                "[copy-document] copy failed", t);
        }
    }

    private static void pasteDocument(Object chatActivity, Object message) {
        pasteDocumentEntry(chatActivity, message,
            latestPasteEntry(chatActivity));
    }

    private static void pasteDocumentEntry(Object chatActivity,
            Object message, Object[] entry) {
        com.quanta.core.QuantaLog.i("QuantaHooks",
            "[copy-document] paste tapped");
        try {
            Object document = entry == null
                    || Boolean.TRUE.equals(entry[0]) ? null : entry[1];
            int account = entry == null ? -1 : intValue(entry[2]);
            if (document == null
                    || intValue(callMethod(chatActivity,
                        "getCurrentAccount")) != account
                    || !canPasteTarget(message, chatActivity)) {
                com.quanta.core.QuantaLog.w("QuantaHooks",
                    "[copy-document] paste rejected: target not editable text");
                showCopyBulletin(chatActivity, QuantaStrings.get(
                    "document_paste_failed", "Couldn't paste document"));
                return;
            }
            Object owner = messageOwner(message);
            setFieldValue(message, "editingMessage",
                fieldValueOrNull(owner, "message"));
            setFieldValue(message, "editingMessageEntities",
                fieldValueOrNull(owner, "entities"));
            Object helper = sendHelper(account);
            callExact(helper, "editMessage", new Class<?>[] {
                    Class.forName("org.telegram.messenger.MessageObject"),
                    Class.forName("org.telegram.tgnet.TLRPC$TL_photo"),
                    Class.forName("org.telegram.messenger.VideoEditedInfo"),
                    Class.forName("org.telegram.tgnet.TLRPC$TL_document"),
                    String.class,
                    Class.forName("org.telegram.tgnet.TLRPC$PhotoSize"),
                    java.util.HashMap.class, boolean.class, boolean.class,
                    Object.class},
                message, null, null, document, null, null,
                new java.util.HashMap<String, String>(), Boolean.FALSE,
                Boolean.FALSE, null);
            com.quanta.core.QuantaLog.i("QuantaHooks",
                "[copy-document] paste success edit submitted message="
                    + intValue(callMethod(message, "getId"))
                    + " document=" + longValue(fieldValueOrNull(
                        document, "id")));
            showCopyBulletin(chatActivity,
                QuantaStrings.get("document_pasted", "Document pasted"));
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaHooks",
                "[copy-document] paste failed", t);
            showCopyBulletin(chatActivity, QuantaStrings.get(
                "document_paste_failed", "Couldn't paste document"));
        }
    }

    private static void pastePhoto(Object chatActivity, Object message) {
        pastePhotoEntry(chatActivity, message,
            latestPasteEntry(chatActivity));
    }

    private static void pastePhotoEntry(Object chatActivity,
            Object message, Object[] entry) {
        com.quanta.core.QuantaLog.i("QuantaHooks",
            "[copy-document] paste photo tapped");
        try {
            Uri uri = entry == null || !Boolean.TRUE.equals(entry[0])
                ? null : (Uri) entry[3];
            long dialogId = longValue(fieldValueOrNull(chatActivity,
                "dialog_id"));
            if (uri == null || dialogId == 0
                    || !canPasteTarget(message, chatActivity)) {
                com.quanta.core.QuantaLog.w("QuantaHooks",
                    "[copy-document] paste photo rejected: no clipboard photo or target not editable text");
                showCopyBulletin(chatActivity, QuantaStrings.get(
                    "photo_paste_failed", "Couldn't paste photo"));
                return;
            }
            Object owner = messageOwner(message);
            Object caption = fieldValueOrNull(owner, "message");
            Object entities = fieldValueOrNull(owner, "entities");
            setFieldValue(message, "editingMessage", caption);
            setFieldValue(message, "editingMessageEntities", entities);
            Object accountInstance = callMethod(chatActivity,
                "getAccountInstance");
            if (accountInstance == null) {
                accountInstance = Class.forName(
                    "org.telegram.messenger.AccountInstance")
                    .getMethod("getInstance", int.class).invoke(null,
                        Integer.valueOf(intValue(callMethod(chatActivity,
                            "getCurrentAccount"))));
            }
            callStaticExact("org.telegram.messenger.SendMessagesHelper",
                "prepareSendingPhoto", new Class<?>[] {
                    Class.forName("org.telegram.messenger.AccountInstance"),
                    String.class, Uri.class, long.class,
                    Class.forName("org.telegram.messenger.MessageObject"),
                    Class.forName("org.telegram.messenger.MessageObject"),
                    Class.forName("org.telegram.ui.ChatActivity$ReplyQuote"),
                    CharSequence.class, ArrayList.class, ArrayList.class,
                    Class.forName("androidx.core.view.inputmethod."
                        + "InputContentInfoCompat"),
                    int.class,
                    Class.forName("org.telegram.messenger.MessageObject"),
                    boolean.class, int.class, int.class,
                    Class.forName("org.telegram.messenger."
                        + "SendMessageChatArguments")},
                accountInstance, null, uri, Long.valueOf(dialogId), null,
                null, null, caption,
                entities instanceof ArrayList ? entities : null, null, null,
                Integer.valueOf(0), message, Boolean.TRUE,
                Integer.valueOf(0), Integer.valueOf(0),
                callMethod(chatActivity, "getMessageChatSendParams"));
            com.quanta.core.QuantaLog.i("QuantaHooks",
                "[copy-document] paste photo success edit submitted message="
                    + intValue(callMethod(message, "getId")));
            showCopyBulletin(chatActivity,
                QuantaStrings.get("photo_pasted", "Photo pasted"));
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaHooks",
                "[copy-document] paste photo failed", t);
            showCopyBulletin(chatActivity, QuantaStrings.get(
                "photo_paste_failed", "Couldn't paste photo"));
        }
    }

    private static String pasteEntryLabel(Object[] entry) {
        try {
            if (Boolean.TRUE.equals(entry[0])) {
                Uri uri = (Uri) entry[3];
                android.database.Cursor cursor = appContext() == null
                    ? null : appContext().getContentResolver().query(uri,
                        new String[] {android.provider.OpenableColumns
                            .DISPLAY_NAME}, null, null, null);
                if (cursor != null) {
                    try {
                        if (cursor.moveToFirst()) {
                            String name = cursor.getString(0);
                            if (name != null && name.length() > 0) {
                                return name;
                            }
                        }
                    } finally {
                        cursor.close();
                    }
                }
                String segment = uri.getLastPathSegment();
                return segment == null || segment.length() == 0
                    ? QuantaStrings.get("paste_clipboard_photo", "Photo")
                    : segment;
            }
            Object attributes = fieldValueOrNull(entry[1], "attributes");
            if (attributes instanceof List) {
                for (Object attribute : (List<?>) attributes) {
                    Object name = fieldValueOrNull(attribute, "file_name");
                    if (name != null && String.valueOf(name).length() > 0) {
                        return String.valueOf(name);
                    }
                }
            }
            Object mime = fieldValueOrNull(entry[1], "mime_type");
            return mime == null || String.valueOf(mime).length() == 0
                ? QuantaStrings.get("paste_clipboard_document", "Document")
                : String.valueOf(mime);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.w("QuantaHooks",
                "[copy-document] clipboard label failed: " + t);
            return Boolean.TRUE.equals(entry[0])
                ? QuantaStrings.get("paste_clipboard_photo", "Photo")
                : QuantaStrings.get("paste_clipboard_document", "Document");
        }
    }

    private static void loadPasteThumb(final ImageView imageView,
            final Uri uri) {
        QuantaClient.newThread(new Runnable() {
            @Override
            public void run() {
                try {
                    android.graphics.BitmapFactory.Options bounds =
                        new android.graphics.BitmapFactory.Options();
                    bounds.inJustDecodeBounds = true;
                    java.io.InputStream in = appContext()
                        .getContentResolver().openInputStream(uri);
                    android.graphics.BitmapFactory.decodeStream(in, null,
                        bounds);
                    if (in != null) {
                        in.close();
                    }
                    int sample = 1;
                    while (bounds.outWidth / (sample * 2) >= 96
                            && bounds.outHeight / (sample * 2) >= 96) {
                        sample *= 2;
                    }
                    android.graphics.BitmapFactory.Options options =
                        new android.graphics.BitmapFactory.Options();
                    options.inSampleSize = sample;
                    in = appContext().getContentResolver()
                        .openInputStream(uri);
                    final Bitmap bitmap = android.graphics.BitmapFactory
                        .decodeStream(in, null, options);
                    if (in != null) {
                        in.close();
                    }
                    if (bitmap != null) {
                        QuantaClient.postView(imageView, new Runnable() {
                            @Override
                            public void run() {
                                imageView.clearColorFilter();
                                imageView.setImageBitmap(bitmap);
                            }
                        });
                        com.quanta.core.QuantaLog.i("QuantaHooks",
                            "[copy-document] clipboard thumb loaded");
                    } else {
                        com.quanta.core.QuantaLog.w("QuantaHooks",
                            "[copy-document] clipboard thumb empty");
                    }
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.w("QuantaHooks",
                        "[copy-document] clipboard thumb failed: " + t);
                }
            }
        }).start();
    }

    private static void showPasteClipboard(final Object chatActivity,
            final Object message) {
        com.quanta.core.QuantaLog.i("QuantaHooks",
            "[copy-document] clipboard sheet long press");
        try {
            final ArrayList<Object[]> entries = pasteEntries(chatActivity);
            if (entries.isEmpty() || !canPasteTarget(message, chatActivity)) {
                com.quanta.core.QuantaLog.w("QuantaHooks",
                    "[copy-document] clipboard sheet rejected entries="
                        + entries.size());
                return;
            }
            Context context = (Context) callMethod(chatActivity,
                "getParentActivity");
            if (context == null) {
                context = appContext();
            }
            Object provider = callMethod(chatActivity, "getResourceProvider");
            Class<?> providerClass = Class.forName(
                "org.telegram.ui.ActionBar.Theme$ResourcesProvider");
            Class<?> sheetClass = Class.forName(
                "org.telegram.ui.ActionBar.BottomSheet");
            final Object sheet = sheetClass
                .getConstructor(Context.class, boolean.class, providerClass)
                .newInstance(context, Boolean.FALSE, provider);
            callMethod(sheet, "setApplyBottomPadding", Boolean.FALSE);
            callMethod(sheet, "setApplyTopPadding", Boolean.FALSE);
            callMethod(sheet, "fixNavigationBar",
                Integer.valueOf(themeColor("key_windowBackgroundGray")));
            LinearLayout root = new LinearLayout(context);
            root.setOrientation(LinearLayout.VERTICAL);
            GradientDrawable sheetBackground = new GradientDrawable();
            float corner = dp(24);
            sheetBackground.setCornerRadii(new float[] {corner, corner,
                corner, corner, 0, 0, 0, 0});
            sheetBackground.setColor(themeColor("key_windowBackgroundGray"));
            root.setBackground(sheetBackground);
            root.setPadding(0, 0, 0, dp(28));
            View handle = new View(context);
            GradientDrawable handleBackground = new GradientDrawable();
            handleBackground.setCornerRadius(dp(2));
            handleBackground.setColor(themeColor("key_dialogTextGray3"));
            handle.setBackground(handleBackground);
            root.addView(handle, createLinear(36, 4,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 10, 0, 14));
            TextView titleView = new TextView(context);
            titleView.setText(QuantaStrings.get("paste_clipboard_title",
                "Clipboard"));
            titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
            titleView.setTypeface(boldTypeface());
            titleView.setTextColor(themeColor("key_dialogTextBlack"));
            root.addView(titleView,
                createLinear(-1, -2, Gravity.TOP, 16, 0, 16, 0));
            LinearLayout card = new LinearLayout(context);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(roundRectDrawable(dp(14),
                themeColor("key_windowBackgroundWhite")));
            root.addView(card, createLinear(-1, -2, Gravity.TOP, 16, 16,
                16, 0));
            java.text.SimpleDateFormat timeFormat =
                new java.text.SimpleDateFormat("HH:mm",
                    java.util.Locale.US);
            for (int i = 0; i < entries.size(); i++) {
                final Object[] entry = entries.get(i);
                final boolean photo = Boolean.TRUE.equals(entry[0]);
                LinearLayout row = new LinearLayout(context);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(12), dp(8), dp(12), dp(8));
                row.setClickable(true);
                try {
                    Object ripple = Class.forName(
                        "org.telegram.ui.ActionBar.Theme$AdaptiveRipple")
                        .getMethod("rect", int.class, float[].class)
                        .invoke(null, Integer.valueOf(themeColor(
                            "key_windowBackgroundWhite")),
                            new float[] {(float) dp(14)});
                    if (ripple instanceof Drawable) {
                        row.setForeground((Drawable) ripple);
                    }
                } catch (Throwable ignored) {
                }
                ImageView imageView = new ImageView(context);
                imageView.setScaleType(ImageView.ScaleType.CENTER_CROP);
                int icon = resourceId("drawable", photo
                    ? "msg_photos_solar" : "msg_sendfile_solar");
                if (icon != 0) {
                    imageView.setImageResource(icon);
                    imageView.setColorFilter(themeColor(
                        "key_windowBackgroundWhiteGrayIcon"));
                }
                imageView.setBackground(roundRectDrawable(dp(10),
                    themeColor("key_windowBackgroundGray")));
                imageView.setClipToOutline(true);
                row.addView(imageView, createLinear(48, 48,
                    Gravity.CENTER_VERTICAL, 0, 0, 12, 0));
                if (photo) {
                    loadPasteThumb(imageView, (Uri) entry[3]);
                }
                LinearLayout texts = new LinearLayout(context);
                texts.setOrientation(LinearLayout.VERTICAL);
                TextView label = new TextView(context);
                label.setText(pasteEntryLabel(entry));
                label.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
                label.setTextColor(themeColor("key_dialogTextBlack"));
                label.setSingleLine(true);
                label.setEllipsize(TextUtils.TruncateAt.END);
                texts.addView(label, createLinear(-1, -2, Gravity.TOP, 0, 0,
                    0, 0));
                TextView sub = new TextView(context);
                sub.setText(QuantaStrings.get(photo
                        ? "paste_clipboard_photo"
                        : "paste_clipboard_document",
                        photo ? "Photo" : "Document")
                    + " - " + timeFormat.format(
                        new java.util.Date(longValue(entry[4]))));
                sub.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
                sub.setTextColor(themeColor(
                    "key_windowBackgroundWhiteGrayText"));
                texts.addView(sub, createLinear(-1, -2, Gravity.TOP, 0, 2,
                    0, 0));
                row.addView(texts, createLinear(-1, -2,
                    Gravity.CENTER_VERTICAL, 0, 0, 0, 0));
                row.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
                        view.performHapticFeedback(
                            HapticFeedbackConstants.VIRTUAL_KEY);
                        com.quanta.core.QuantaLog.i("QuantaHooks",
                            "[copy-document] clipboard entry tapped type="
                                + (photo ? "photo" : "document"));
                        callMethod(sheet, "dismiss");
                        if (photo) {
                            pastePhotoEntry(chatActivity, message, entry);
                        } else {
                            pasteDocumentEntry(chatActivity, message, entry);
                        }
                    }
                });
                card.addView(row, createLinear(-1, -2, Gravity.TOP, 0, 0,
                    0, 0));
            }
            callMethod(sheet, "setCustomView", root);
            callMethod(sheet, "show");
            com.quanta.core.QuantaLog.i("QuantaHooks",
                "[copy-document] clipboard sheet shown entries="
                    + entries.size());
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaHooks",
                "[copy-document] clipboard sheet failed", t);
        }
    }

    public static boolean registerCopyPasteDocument() {
        registerPasteClipboardListener();
        boolean ok = registerMenuItem("copy_document", "Copy document", 2051,
            resourceId("drawable", "msg_copy_solar"), false, 3);
        ok = registerMenuItem("paste_document", "Paste document", 2052,
            resourceId("drawable", "msg_sendfile_solar"), false, 3) && ok;
        ok = registerMenuItem("paste_photo", "Paste photo", 2053,
            resourceId("drawable", "msg_photos_solar"), false, 3) && ok;
        boolean longOk = register("pasteClipboardLong",
            "org.telegram.ui.ChatActivity", "handleContextMenuLongClick", 1,
            new Hook() {
                @Override
                protected void beforeHookedMethod(Param param) {
                    if (param.thisObject == null || param.args == null
                            || param.args.length < 1
                            || !(param.args[0] instanceof Number)) {
                        return;
                    }
                    int optionId = ((Number) param.args[0]).intValue();
                    if (optionId != 2052 && optionId != 2053) {
                        return;
                    }
                    Object message = fieldValueOrNull(param.thisObject,
                        "selectedObject");
                    if (message == null) {
                        message = lastMenuMessage;
                    }
                    try {
                        callMethod(param.thisObject, "closeMenu");
                    } catch (Throwable ignored) {
                    }
                    showPasteClipboard(param.thisObject, message);
                    param.setResult(Boolean.TRUE);
                }
            });
        if (!longOk) {
            com.quanta.core.QuantaLog.w("QuantaHooks",
                "[copy-document] clipboard long press hook unavailable");
        }
        return ok;
    }

    private static Object messageOwner(Object message) {
        return message == null ? null : fieldValueOrNull(message, "messageOwner");
    }

    private static boolean canReplyPrivate(Object message) {
        try {
            if (message == null || !gated(32)
                || callBoolean(message, "isOut") || !isGroupChat(message)) {
                return false;
            }
            Object owner = messageOwner(message);
            Object fromId = owner == null ? null
                : fieldValueOrNull(owner, "from_id");
            return fromId != null
                && longValue(fieldValueOrNull(fromId, "user_id")) != 0;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "canReplyPrivate: caught Throwable", t);
            return false;
        }
    }

    private static boolean isGroupChat(Object message) {
        try {
            Object owner = messageOwner(message);
            if (owner == null) {
                return false;
            }
            Object peerId = fieldValueOrNull(owner, "peer_id");
            if (peerId == null) {
                return false;
            }
            long chatId = longValue(fieldValueOrNull(peerId, "channel_id"));
            if (chatId == 0) {
                chatId = longValue(fieldValueOrNull(peerId, "chat_id"));
            }
            return chatId != 0;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "isGroupChat: caught Throwable", t);
            return false;
        }
    }

    private static void replyPrivately(Object chatActivity, Object message) {
        try {
            if (message == null || chatActivity == null) {
                return;
            }
            Object owner = messageOwner(message);
            Object fromId = owner == null ? null
                : fieldValueOrNull(owner, "from_id");
            long senderId = fromId == null ? 0
                : longValue(fieldValueOrNull(fromId, "user_id"));
            if (senderId == 0) {
                return;
            }
            Bundle chatArgs = new Bundle();
            chatArgs.putLong("user_id", senderId);
            Object privateChat = Class.forName("org.telegram.ui.ChatActivity")
                .getConstructor(Bundle.class).newInstance(chatArgs);
            callExact(chatActivity, "presentFragment",
                new Class<?>[] {Class.forName(
                    "org.telegram.ui.ActionBar.BaseFragment")}, privateChat);
            try {
                Object privateEnter = fieldValueOrNull(privateChat,
                    "chatActivityEnterView");
                Object enterView = fieldValueOrNull(chatActivity,
                    "chatActivityEnterView");
                if (privateEnter != null && enterView != null) {
                    Object originalText = callMethod(enterView, "getFieldText");
                    if (originalText != null
                        && String.valueOf(originalText).length() > 0) {
                        callMethod(privateEnter, "setFieldText", originalText);
                    }
                }
                setFieldValue(privateChat, "replyingTopMessage", message);
                callExact(privateChat, "showFieldPanelForReplyQuote",
                    new Class<?>[] {
                        Class.forName("org.telegram.messenger.MessageObject"),
                        Class.forName("org.telegram.ui.ChatActivity$ReplyQuote")},
                    message, null);
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaJavaHooks", "replyPrivately: caught Throwable", ignored);
            }
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "replyPrivately: caught Throwable", ignored);
        }
    }

    public static boolean registerReplyPrivate() {
        return registerMenuItem("reply_in_private_chat",
            "Reply in private chat", 2033,
            resourceId("drawable", "msg_reply_solar"), false, 13);
    }

    private static boolean canNoQuote(Object message) {
        try {
            if (message == null || !gated(29)) {
                return false;
            }
            Object owner = messageOwner(message);
            if (owner != null && Class.forName(
                    "org.telegram.tgnet.TLRPC$TL_messageService")
                    .isInstance(owner)) {
                return false;
            }
            if (owner != null
                && (intValue(fieldValueOrNull(owner, "send_state")) == 2
                    || longValue(fieldValueOrNull(owner, "id")) < 0)) {
                return false;
            }
            Object scheduled = fieldValueOrNull(message, "scheduled");
            return !(scheduled instanceof Boolean
                && ((Boolean) scheduled).booleanValue());
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "canNoQuote: caught Throwable", t);
            return false;
        }
    }

    private static void forwardNoQuote(Object chatActivity, Object message) {
        refreshCaches();
        try {
            if (chatActivity == null || message == null) {
                return;
            }
            QuantaNoQuoteForward.forwardWithoutQuote(chatActivity, message,
                chatActivity.getClass().getClassLoader(), forwardBehaviour);
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "forwardNoQuote: caught Throwable", ignored);
        }
    }

    public static boolean registerNoQuote() {
        return registerMenuItem("no_quote_forward", "NoQuote forward", 9999,
            resourceId("drawable", "media_share"), true, -1);
    }

    private static boolean canRemoveFromFeed(Object message,
            Object chatActivity) {
        try {
            if (message == null || !gated(31)
                || chatActivity == null
                || !callBoolean(chatActivity, "isFeedSearch")) {
                return false;
            }
            if (longValue(callMethod(message, "getDialogId")) >= 0) {
                return false;
            }
            Class.forName("com.exteragram.messenger.feed.FeedConfig");
            return true;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "canRemoveFromFeed: caught Throwable", t);
            return false;
        }
    }

    private static void removeFromFeed(Object chatActivity, Object message) {
        try {
            if (chatActivity == null || message == null) {
                return;
            }
            long dialogId = longValue(callMethod(message, "getDialogId"));
            if (dialogId >= 0) {
                return;
            }
            int account = intValue(callMethod(chatActivity,
                "getCurrentAccount"));
            Object config = callStaticExact(
                "com.exteragram.messenger.feed.FeedConfig", "getInstance",
                new Class<?>[] {int.class}, Integer.valueOf(account));
            if (Boolean.TRUE.equals(callExact(config, "isExcluded",
                    new Class<?>[] {long.class}, Long.valueOf(dialogId)))) {
                return;
            }
            try {
                Object controller = callMethod(chatActivity,
                    "getMessagesController");
                Object chat = controller == null ? null : callExact(controller,
                    "getChat", new Class<?>[] {Long.class},
                    Long.valueOf(-dialogId));
                Object title = chat == null ? ""
                    : fieldValueOrNull(chat, "title");
                callExact(chatActivity, "hideFeedChannelWithUndo",
                    new Class<?>[] {long.class, CharSequence.class},
                    Long.valueOf(dialogId),
                    title == null ? "" : String.valueOf(title));
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaJavaHooks", "removeFromFeed: caught Throwable", t);
                callExact(config, "setExcluded",
                    new Class<?>[] {long.class, boolean.class},
                    Long.valueOf(dialogId), Boolean.TRUE);
                try {
                    Object feedController = callStaticExact(
                        "com.exteragram.messenger.feed.FeedController",
                        "getInstance", new Class<?>[] {int.class},
                        Integer.valueOf(account));
                    callMethod(feedController, "markConfigApplied");
                } catch (Throwable ignored) {
                    com.quanta.core.QuantaLog.e("QuantaJavaHooks", "removeFromFeed: caught Throwable", ignored);
                }
            }
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "removeFromFeed: caught Throwable", ignored);
        }
    }

    public static boolean registerFeedRemove() {
        int icon = resourceId("drawable", "menu_hide_gift");
        if (icon == 0) {
            icon = resourceId("drawable", "msg_message_s");
        }
        return registerMenuItem("remove_from_feed", "Remove", 2046, icon,
            false, -1);
    }

    private static boolean bookmarksHelperReady() {
        Boolean ready = bookmarksHelperReady;
        if (ready != null) return ready.booleanValue();
        try {
            java.lang.reflect.Field cache =
                QuantaBookmarksHelper.class.getDeclaredField("cache");
            ready = Boolean.valueOf(java.lang.reflect.Modifier.isStatic(
                cache.getModifiers())
                && cache.getType() == ConcurrentHashMap.class);
        } catch (Throwable t) {
            ready = Boolean.FALSE;
        }
        bookmarksHelperReady = ready;
        if (!ready.booleanValue()) {
            com.quanta.core.QuantaLog.w("QuantaJavaHooks",
                "[bookmarks] helper mismatch, bookmarks disabled until restart");
        }
        return ready.booleanValue();
    }

    private static void bookmarkTap(Object chatActivity, Object message) {
        try {
            if (message == null || chatActivity == null
                    || !bookmarksHelperReady()) {
                return;
            }
            QuantaBookmarksHelper.init(appContext());
            int account = intValue(callMethod(chatActivity,
                "getCurrentAccount"));
            long dialogId = longValue(callMethod(message, "getDialogId"));
            int[] ids = new int[] {intValue(callMethod(message, "getId"))};
            int result = QuantaBookmarksHelper.toggleBookmarks(account,
                dialogId, ids);
            showBookmarkBulletin(chatActivity, result);
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "bookmarkTap: caught Throwable", ignored);
        }
    }

    private static void showBookmarkBulletin(final Object chatActivity,
            final int result) {
        QuantaClient.post(new Runnable() {
            @Override
            public void run() {
                try {
                    Class<?> factoryClass = Class.forName(
                        "org.telegram.ui.Components.BulletinFactory");
                    Object factory = factoryClass.getMethod("of",
                        Class.forName(
                            "org.telegram.ui.ActionBar.BaseFragment"))
                        .invoke(null, chatActivity);
                    Object bulletin;
                    if (result == 2) {
                        bulletin = callExact(factory, "createSimpleBulletin",
                            new Class<?>[] {int.class, CharSequence.class},
                            Integer.valueOf(resourceId("raw", "error")),
                            QuantaStrings.getString(QuantaStrings.BOOKMARK_LIMIT_REACHED,
                                "You can save up to 30 messages per chat."));
                    } else if (result == 0) {
                        bulletin = callExact(factory, "createSimpleBulletin",
                            new Class<?>[] {int.class, CharSequence.class,
                                CharSequence.class, int.class, Runnable.class},
                            Integer.valueOf(resourceId("raw", "tag_icon_3")),
                            QuantaStrings.getString(QuantaStrings.BOOKMARK_ADDED,
                                "Added to bookmarks."),
                            QuantaStrings.getString(QuantaStrings.OPEN, "Open"),
                            Integer.valueOf(10000), new Runnable() {
                                @Override
                                public void run() {
                                    openBookmarks(chatActivity);
                                }
                            });
                    } else {
                        bulletin = callExact(factory, "createSimpleBulletin",
                            new Class<?>[] {int.class, CharSequence.class},
                            Integer.valueOf(resourceId("raw", "tag_icon_3")),
                            QuantaStrings.getString(QuantaStrings.BOOKMARK_REMOVED,
                                "Removed from bookmarks."));
                    }
                    if (bulletin != null) {
                        callMethod(bulletin, "show");
                    }
                } catch (Throwable ignored) {
                    com.quanta.core.QuantaLog.e("QuantaJavaHooks", "run: caught Throwable", ignored);
                }
            }
        });
    }

    private static void openBookmarks(Object chatActivity) {
        try {
            if (!bookmarksHelperReady()) return;
            QuantaBookmarksPage.open(chatActivity,
                longValue(callMethod(chatActivity, "getDialogId")),
                intValue(callMethod(chatActivity, "getCurrentAccount")));
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "openBookmarks: caught Throwable", ignored);
        }
    }

    private static void setupBookmarkMenu(Object chatActivity) {
        try {
            if (!bookmarksHelperReady()) return;
            addBookmarksMenu(chatActivity);
            hookBookmarkClicks(chatActivity);
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "setupBookmarkMenu: caught Throwable", ignored);
        }
    }

    private static void addBookmarksMenu(Object chatActivity) {
        try {
            final Object headerItem = fieldValueOrNull(chatActivity, "headerItem");
            if (headerItem == null) return;
            Object lazyMapObject = fieldValueOrNull(headerItem, "lazyMap");
            if (lazyMapObject instanceof Map
                    && ((Map) lazyMapObject).containsKey(Integer.valueOf(2046))) {
                com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                    "[menu] bookmarks lazy item duplicate skipped");
                updateBookmarkMenu(chatActivity);
                return;
            }
            Object item = callExact(headerItem, "lazilyAddSubItem",
                new Class<?>[] {int.class, int.class, CharSequence.class},
                Integer.valueOf(2046),
                Integer.valueOf(resourceId("drawable", "msg_fave")),
                QuantaStrings.getString(QuantaStrings.BOOKMARKS, "Bookmarks"));
            Object lazyListObject = fieldValueOrNull(headerItem, "lazyList");
            if (item != null && lazyListObject instanceof List) {
                List lazyList = (List) lazyListObject;
                lazyList.remove(item);
                Object adminGap = fieldValueOrNull(chatActivity, "adminItemsGap");
                int insertPosition = lazyList.size();
                if (adminGap != null) {
                    for (int i = 0; i < lazyList.size(); i++) {
                        if (lazyList.get(i) == adminGap) {
                            insertPosition = i;
                            break;
                        }
                    }
                }
                lazyList.add(insertPosition, item);
                com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                    "[menu] bookmarks lazy item added position=" + insertPosition);
            }
            final WeakReference<Object> headerRef =
                new WeakReference<Object>(headerItem);
            final WeakReference<Object> itemRef =
                new WeakReference<Object>(item);
            QuantaClient.registerCleanup(
                "bookmarks-lazy-" + System.identityHashCode(headerItem),
                new Runnable() {
                    @Override public void run() {
                        try {
                            Object header = headerRef.get();
                            Object lazyItem = itemRef.get();
                            if (header != null) {
                                Object list = fieldValueOrNull(header, "lazyList");
                                if (list instanceof List) ((List) list).remove(lazyItem);
                                Object map = fieldValueOrNull(header, "lazyMap");
                                if (map instanceof Map
                                        && ((Map) map).get(Integer.valueOf(2046)) == lazyItem) {
                                    ((Map) map).remove(Integer.valueOf(2046));
                                }
                            }
                            Object view = lazyItem == null ? null
                                : callMethod(lazyItem, "getView");
                            if (view instanceof View) {
                                View itemView = (View) view;
                                itemView.setOnClickListener(null);
                                if (itemView.getParent() instanceof android.view.ViewGroup) {
                                    ((android.view.ViewGroup) itemView.getParent())
                                        .removeView(itemView);
                                } else {
                                    itemView.setVisibility(View.GONE);
                                }
                            }
                            com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                                "[menu] bookmarks lazy item cleanup done");
                        } catch (Throwable t) {
                            com.quanta.core.QuantaLog.e("QuantaJavaHooks",
                                "[menu] bookmarks lazy item cleanup failed", t);
                        }
                    }
                });
            updateBookmarkMenu(chatActivity);
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "addBookmarksMenu: caught Throwable", ignored);
        }
    }

    private static void updateBookmarkMenu(Object chatActivity) {
        try {
            if (!bookmarksHelperReady()) return;
            QuantaBookmarksHelper.init(appContext());
            Object headerItem = fieldValueOrNull(chatActivity, "headerItem");
            if (headerItem != null) {
                int[] ids = QuantaBookmarksHelper.getBookmarkedMessageIds(
                    intValue(callMethod(chatActivity, "getCurrentAccount")),
                    longValue(callMethod(chatActivity, "getDialogId")));
                callExact(headerItem, "setSubItemShown",
                    new Class<?>[] {int.class, boolean.class},
                    Integer.valueOf(2046),
                    Boolean.valueOf(ids != null && ids.length > 0));
            }
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "updateBookmarkMenu: caught Throwable", ignored);
        }
    }

    private static void hookBookmarkClicks(Object chatActivity) {
        try {
            Object actionBar = fieldValueOrNull(chatActivity, "actionBar");
            Object callback = actionBar == null ? null
                : fieldValueOrNull(actionBar, "actionBarMenuOnItemClick");
            if (callback == null) {
                return;
            }
            register("bookmarkClick:" + callback.getClass().getName(),
                callback.getClass().getName(), "onItemClick", 1,
                new Hook() {
                    @Override
                    protected void beforeHookedMethod(Param param) {
                        if (param.args == null || param.args.length < 1
                            || !(param.args[0] instanceof Number)
                            || ((Number) param.args[0]).intValue() != 2046
                            || !gated(17)) {
                            return;
                        }
                        Object fragment = lastFragment();
                        if (fragment != null) {
                            openBookmarks(fragment);
                        }
                        param.setResult(null);
                    }
                });
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "hookBookmarkClicks: caught Throwable", ignored);
        }
    }

    public static boolean registerBookmarks() {
        if (!bookmarksHelperReady()) return false;
        QuantaBookmarksHelper.init(appContext());
        boolean ok = registerMenuItem("bookmark", "Bookmark", 2045,
            resourceId("drawable", "msg_fave"), false, 13);
        ok = registerChatCreateView() && ok;
        return ok;
    }

    public static boolean registerHideViaBot() {
        Hook hook = new Hook() {
            @Override
            protected void beforeHookedMethod(Param param) {
                try {
                    if (!gated(46) || param.args == null
                        || param.args.length <= 10 || param.args[2] == null) {
                        return;
                    }
                    Object result = param.args[2];
                    Object document = fieldValueOrNull(result, "document");
                    Object photo = fieldValueOrNull(result, "photo");
                    boolean isDocument = document != null && Class.forName(
                        "org.telegram.tgnet.TLRPC$TL_document")
                        .isInstance(document);
                    boolean isPhoto = photo != null && Class.forName(
                        "org.telegram.tgnet.TLRPC$TL_photo").isInstance(photo);
                    if (!isDocument && !isPhoto) {
                        return;
                    }
                    Object sendMessage = fieldValueOrNull(result,
                        "send_message");
                    Object caption = sendMessage == null ? null
                        : fieldValueOrNull(sendMessage, "caption");
                    String captionText = caption == null ? ""
                        : String.valueOf(caption);
                    Class<?> paramsClass = Class.forName(
                        "org.telegram.messenger.SendMessagesHelper"
                        + "$SendMessageParams");
                    final Object params = paramsClass.newInstance();
                    setFieldValue(params, "peer",
                        Long.valueOf(longValue(param.args[4])));
                    setFieldValue(params, "document",
                        isDocument ? document : null);
                    setFieldValue(params, "photo", isPhoto ? photo : null);
                    setFieldValue(params, "message",
                        captionText.length() == 0 ? null : captionText);
                    setFieldValue(params, "replyToMsg", param.args[5]);
                    setFieldValue(params, "replyToTopMsg", param.args[6]);
                    setFieldValue(params, "scheduleDate",
                        Integer.valueOf(intValue(param.args[10])));
                    setFieldValue(params, "notify", Boolean.TRUE);
                    setFieldValue(params, "searchLinks", Boolean.TRUE);
                    final Object helper = sendHelper(selectedAccount());
                    QuantaClient.post(new Runnable() {
                        @Override
                        public void run() {
                            try {
                                Method send = findMethod(helper.getClass(),
                                    "sendMessage", 1);
                                if (send != null) {
                                    send.invoke(helper, params);
                                }
                            } catch (Throwable ignored) {
                                com.quanta.core.QuantaLog.e("QuantaJavaHooks", "run: caught Throwable", ignored);
                            }
                        }
                    });
                    param.setResult(null);
                } catch (Throwable ignored) {
                    com.quanta.core.QuantaLog.e("QuantaJavaHooks", "beforeHookedMethod: caught Throwable", ignored);
                }
            }
        };
        boolean ok = register("hideViaBot14",
            "org.telegram.messenger.SendMessagesHelper",
            "prepareSendingBotContextResult", 14, hook);
        ok = register("hideViaBot15",
            "org.telegram.messenger.SendMessagesHelper",
            "prepareSendingBotContextResult", 15, hook) && ok;
        return ok;
    }

    private static final WeakHashMap<Object, HashSet<Integer>>
        quoteDefaulted = new WeakHashMap<Object, HashSet<Integer>>();

    private static void seedExpandedQuotes(Object message, Object blocks,
            String source) {
        try {
            if (message == null || !(blocks instanceof List)
                || !gated(40)) {
                return;
            }
            HashSet<Integer> defaulted;
            synchronized (quoteDefaulted) {
                defaulted = quoteDefaulted.get(message);
                if (defaulted == null) {
                    defaulted = new HashSet<Integer>();
                    quoteDefaulted.put(message, defaulted);
                }
            }
            Object expanded = fieldValueOrNull(message, "expandedQuotes");
            HashSet<Integer> expandedSet = expanded instanceof HashSet
                ? (HashSet<Integer>) expanded : null;
            int seeded = 0;
            for (Object block : new ArrayList<Object>((List<?>) blocks)) {
                if (!Boolean.TRUE.equals(
                        fieldValueOrNull(block, "quoteCollapse"))) {
                    continue;
                }
                Object index = fieldValueOrNull(block, "index");
                if (!(index instanceof Number)) {
                    continue;
                }
                Integer key = Integer.valueOf(((Number) index).intValue());
                synchronized (quoteDefaulted) {
                    if (!defaulted.add(key)) {
                        continue;
                    }
                }
                if (expandedSet == null) {
                    expandedSet = new HashSet<Integer>();
                    setFieldValue(message, "expandedQuotes", expandedSet);
                    if (fieldValueOrNull(message, "expandedQuotes")
                            != expandedSet) {
                        com.quanta.core.QuantaLog.i("QuantaHooks",
                            "[quotes] expandedQuotes field missing, skip");
                        return;
                    }
                }
                if (expandedSet.add(key)) {
                    seeded++;
                }
            }
            if (seeded > 0) {
                com.quanta.core.QuantaLog.i("QuantaHooks",
                    "[quotes] expanded by default source=" + source
                        + " count=" + seeded);
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaHooks",
                "[quotes] seed expanded failed source=" + source, t);
        }
    }

    public static boolean registerExpandedQuotes() {
        boolean ok = registerRaw("expandedQuotes",
            "org.telegram.messenger.MessageObject", "generateLayout", 1,
            chain -> {
                Object result = chain.proceed();
                if (gated(40)) {
                    seedExpandedQuotes(chain.getThisObject(),
                        fieldValueOrNull(chain.getThisObject(),
                            "textLayoutBlocks"), "text");
                }
                return result;
            });
        try {
            Constructor<?> caption = null;
            for (Constructor<?> c : Class.forName(
                    "org.telegram.messenger.MessageObject$TextLayoutBlocks")
                    .getDeclaredConstructors()) {
                if (c.getParameterTypes().length == 4) caption = c;
            }
            if (caption != null) caption.setAccessible(true);
            ok = caption != null && hookMemberRaw("expandedQuotesCaption",
                caption, 50, chain -> {
                Object result = chain.proceed();
                if (gated(40)) {
                    seedExpandedQuotes(chain.arg(0),
                        fieldValueOrNull(chain.getThisObject(),
                            "textLayoutBlocks"), "caption");
                }
                    return result;
                }) && ok;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaHooks",
                "register failed expandedQuotesCaption", t);
            ok = false;
        }
        return ok;
    }

    public static boolean registerLeaveFolders() {
        return register("leaveFolders",
            "org.telegram.ui.Components.AlertsCreator",
            "createClearOrDeleteDialogAlert", 11,
            new Hook() {
                @Override
                protected void beforeHookedMethod(Param param) {
                    try {
                        if (!gated(51)
                            || param.args == null || param.args.length < 10
                            || Boolean.TRUE.equals(param.args[1])
                            || Boolean.TRUE.equals(param.args[2])
                            || param.args[3] == null) {
                            return;
                        }
                        long chatId = -longValue(fieldValueOrNull(
                            param.args[3], "id"));
                        List folders = foldersWithChat(chatId);
                        if (folders.isEmpty()) {
                            return;
                        }
                        Object callback = param.args[9];
                        Object key = callback == null ? leaveNoCallback
                            : callback;
                        long now = System.currentTimeMillis();
                        leaveFoldersState.values().removeIf(
                            entry -> entry.length < 6
                                || now - longValue(entry[5]) > 300000);
                        leaveFoldersState.put(key, new Object[] {
                            Boolean.FALSE, Long.valueOf(chatId),
                            Integer.valueOf(folders.size()),
                            new WeakReference<Object>(param.args[0]),
                            new WeakReference<Object>(callback),
                            Long.valueOf(now)});
                        param.args[9] = wrapLeaveCallback(key);
                    } catch (Throwable ignored) {
                        com.quanta.core.QuantaLog.e("QuantaJavaHooks", "beforeHookedMethod: caught Throwable", ignored);
                    }
                }

                @Override
                protected void afterHookedMethod(Param param) {
                    try {
                        if (!gated(51)
                            || param.args == null || param.args.length < 4
                            || Boolean.TRUE.equals(param.args[1])
                            || Boolean.TRUE.equals(param.args[2])
                            || param.args[3] == null) {
                            return;
                        }
                        final Object fragment = param.args[0];
                        final long chatId = -longValue(fieldValueOrNull(
                            param.args[3], "id"));
                        QuantaClient.post(
                            new Runnable() {
                                @Override
                                public void run() {
                                    addLeaveCheckbox(fragment, chatId);
                                }
                            });
                    } catch (Throwable ignored) {
                        com.quanta.core.QuantaLog.e("QuantaJavaHooks", "afterHookedMethod: caught Throwable", ignored);
                    }
                }
            });
    }

    private static Object wrapLeaveCallback(final Object key) throws Exception {
        Class<?> callbackClass = Class.forName(
            "org.telegram.messenger.MessagesStorage$BooleanCallback");
        return Proxy.newProxyInstance(callbackClass.getClassLoader(),
            new Class<?>[] {callbackClass}, new InvocationHandler() {
                @Override
                public Object invoke(Object proxy, Method method,
                        Object[] args) {
                    Object objectResult = com.quanta.core.QuantaClient.proxyObjectMethod(proxy, method, args);
                    if (objectResult != com.quanta.core.QuantaClient.proxyUnhandled) return objectResult;
                    if (!"run".equals(method.getName())) {
                        return com.quanta.core.QuantaClient.proxyDefault(method);
                    }
                    Object[] state = leaveFoldersState.get(key);
                    try {
                        if (state != null
                            && Boolean.TRUE.equals(state[0])
                            && longValue(state[1]) != 0
                            && state[3] instanceof WeakReference
                            && ((WeakReference<?>) state[3]).get() != null) {
                            removeFromAllFolders(longValue(state[1]));
                        }
                    } catch (Throwable ignored) {
                        com.quanta.core.QuantaLog.e("QuantaJavaHooks", "invoke: caught Throwable", ignored);
                    } finally {
                        try {
                            Object originalCallback = state != null
                                && state[4] instanceof WeakReference
                                ? ((WeakReference<?>) state[4]).get() : null;
                            if (originalCallback != null) {
                                callMethod(originalCallback, "run",
                                    args != null && args.length > 0
                                        ? args[0] : Boolean.FALSE);
                            }
                        } catch (Throwable ignored) {
                            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "invoke: caught Throwable", ignored);
                        }
                        leaveFoldersState.remove(key);
                    }
                    return com.quanta.core.QuantaClient.proxyDefault(method);
                }
            });
    }

    private static void addLeaveCheckbox(Object fragment, long chatId) {
        try {
            Object dialog = fieldValueOrNull(fragment, "visibleDialog");
            if (dialog == null) {
                return;
            }
            Object[] state = null;
            for (Object[] entry : leaveFoldersState.values()) {
                if (longValue(entry[1]) == chatId) {
                    state = entry;
                    break;
                }
            }
            if (state == null) {
                return;
            }
            final Object[] leaveState = state;
            int filtersCount = intValue(state[2]);
            Object customView = fieldValueOrNull(dialog, "customView");
            if (!(customView instanceof ViewGroup)) {
                return;
            }
            ViewGroup layout = (ViewGroup) customView;
            Object activity = callMethod(fragment, "getParentActivity");
            if (!(activity instanceof Context)) {
                return;
            }
            Context context = (Context) activity;
            int existingChecks = 0;
            TextView messageText = null;
            for (int i = 0; i < layout.getChildCount(); i++) {
                View child = layout.getChildAt(i);
                if (child.getClass().getName().endsWith("CheckBoxCell")) {
                    existingChecks++;
                } else if (child instanceof TextView) {
                    messageText = (TextView) child;
                }
            }
            if (messageText != null) {
                messageText.setPadding(messageText.getPaddingLeft(),
                    messageText.getPaddingTop(),
                    messageText.getPaddingRight(),
                    messageText.getPaddingBottom() + dp(48));
            }
            Class<?> cellClass = Class.forName(
                "org.telegram.ui.Cells.CheckBoxCell");
            Class<?> providerClass = Class.forName(
                "org.telegram.ui.ActionBar.Theme$ResourcesProvider");
            final View checkBox = (View) cellClass.getConstructor(
                Context.class, int.class, providerClass)
                .newInstance(context, Integer.valueOf(1), null);
            checkBox.setBackground(null);
            callExact(checkBox, "setText",
                new Class<?>[] {CharSequence.class, String.class,
                    boolean.class, boolean.class},
                QuantaStrings.getString(QuantaStrings.REMOVE_FROM_ALL_FOLDERS,
                    "Remove from all folders") + " (" + filtersCount + ")",
                "", Boolean.FALSE, Boolean.FALSE);
            boolean rtl = isRtl();
            checkBox.setPadding(dp(rtl ? 16 : 8), 0, dp(rtl ? 8 : 16), 0);
            callExact(checkBox, "setChecked",
                new Class<?>[] {boolean.class, boolean.class},
                Boolean.FALSE, Boolean.FALSE);
            checkBox.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    try {
                        boolean newChecked = !Boolean.TRUE.equals(
                            leaveState[0]);
                        leaveState[0] = Boolean.valueOf(newChecked);
                        callExact(checkBox, "setChecked",
                            new Class<?>[] {boolean.class, boolean.class},
                            Boolean.valueOf(newChecked), Boolean.TRUE);
                    } catch (Throwable ignored) {
                        com.quanta.core.QuantaLog.e("QuantaJavaHooks", "onClick: caught Throwable", ignored);
                    }
                }
            });
            layout.addView(checkBox, createFrame(48,
                Gravity.BOTTOM | Gravity.LEFT, 48 * existingChecks));
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "addLeaveCheckbox: caught Throwable", ignored);
        }
    }

    private static List dialogFilters() throws Exception {
        Object controller = messagesController(selectedAccount());
        Object filters = callMethod(controller, "getDialogFilters");
        return filters instanceof List ? (List) filters : new ArrayList();
    }

    private static List foldersWithChat(long chatId) {
        List result = new ArrayList();
        try {
            for (Object filter : dialogFilters()) {
                if (intValue(fieldValueOrNull(filter, "id")) == 0) {
                    continue;
                }
                Object alwaysShow = fieldValueOrNull(filter, "alwaysShow");
                if (alwaysShow instanceof List
                    && ((List) alwaysShow).contains(Long.valueOf(chatId))) {
                    result.add(filter);
                }
            }
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "foldersWithChat: caught Throwable", ignored);
        }
        return result;
    }

    private static void removeFromAllFolders(long chatId) {
        try {
            List filters = dialogFilters();
            if (filters.isEmpty()) {
                return;
            }
            Object storage = callStaticExact(
                "org.telegram.messenger.MessagesStorage", "getInstance",
                new Class<?>[] {int.class},
                Integer.valueOf(selectedAccount()));
            for (Object filter : filters) {
                if (intValue(fieldValueOrNull(filter, "id")) == 0) {
                    continue;
                }
                Object alwaysShowObject = fieldValueOrNull(filter,
                    "alwaysShow");
                if (!(alwaysShowObject instanceof List)) {
                    continue;
                }
                List alwaysShow = (List) alwaysShowObject;
                int index = alwaysShow.indexOf(Long.valueOf(chatId));
                if (index < 0) {
                    continue;
                }
                alwaysShow.remove(index);
                Object pinned = fieldValueOrNull(filter, "pinnedDialogs");
                if (pinned != null) {
                    callExact(pinned, "delete",
                        new Class<?>[] {long.class}, Long.valueOf(chatId));
                }
                pushFolderUpdate(filter);
                callExact(storage, "saveDialogFilter",
                    new Class<?>[] {Class.forName(
                        "org.telegram.messenger.MessagesController"
                        + "$DialogFilter"), boolean.class, boolean.class},
                    filter, Boolean.FALSE, Boolean.TRUE);
            }
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "removeFromAllFolders: caught Throwable", ignored);
        }
    }

    private static void pushFolderUpdate(Object filter) {
        try {
            Object controller = messagesController(selectedAccount());
            Class<?> controllerClass = Class.forName(
                "org.telegram.messenger.MessagesController");
            Object request = Class.forName(
                "org.telegram.tlgen.TLMethod_messages_updateDialogFilter")
                .newInstance();
            int filterId = intValue(fieldValueOrNull(filter, "id"));
            int filterFlags = intValue(fieldValueOrNull(filter, "flags"));
            setFieldValue(request, "id", Integer.valueOf(filterId));
            setFieldValue(request, "flags", Integer.valueOf(
                intValue(fieldValueOrNull(request, "flags")) | 1));
            Object dialogFilter = Class.forName(
                "org.telegram.tlgen.TLGen_DialogFilter_dialogFilter").newInstance();
            setFieldValue(request, "filter", dialogFilter);
            setFieldValue(dialogFilter, "id", Integer.valueOf(filterId));
            String[] flagNames = {"contacts", "non_contacts", "groups",
                "broadcasts", "bots", "exclude_muted", "exclude_read",
                "exclude_archived"};
            String[] constantNames = {"DIALOG_FILTER_FLAG_CONTACTS",
                "DIALOG_FILTER_FLAG_NON_CONTACTS",
                "DIALOG_FILTER_FLAG_GROUPS",
                "DIALOG_FILTER_FLAG_CHANNELS", "DIALOG_FILTER_FLAG_BOTS",
                "DIALOG_FILTER_FLAG_EXCLUDE_MUTED",
                "DIALOG_FILTER_FLAG_EXCLUDE_READ",
                "DIALOG_FILTER_FLAG_EXCLUDE_ARCHIVED"};
            for (int i = 0; i < flagNames.length; i++) {
                int flag = controllerClass.getField(constantNames[i])
                    .getInt(null);
                setFieldValue(dialogFilter, flagNames[i],
                    Boolean.valueOf((filterFlags & flag) != 0));
            }
            Object title = Class.forName(
                "org.telegram.tgnet.TLRPC$TL_textWithEntities").newInstance();
            Object name = fieldValueOrNull(filter, "name");
            setFieldValue(title, "text", name == null ? "" : name);
            Object entities = fieldValueOrNull(filter, "entities");
            setFieldValue(title, "entities",
                entities instanceof List && !((List) entities).isEmpty()
                    ? entities : new ArrayList());
            setFieldValue(dialogFilter, "title", title);
            Object titleNoAnimate = fieldValueOrNull(filter,
                "title_noanimate");
            setFieldValue(dialogFilter, "title_noanimate",
                Boolean.valueOf(Boolean.TRUE.equals(titleNoAnimate)));
            Object emoticon = fieldValueOrNull(filter, "emoticon");
            if (emoticon != null && String.valueOf(emoticon).length() > 0) {
                setFieldValue(dialogFilter, "emoticon", emoticon);
                setFieldValue(dialogFilter, "flags", Integer.valueOf(
                    intValue(fieldValueOrNull(dialogFilter, "flags"))
                        | 33554432));
            }
            Object color = fieldValueOrNull(filter, "color");
            if (color instanceof Number
                && ((Number) color).intValue() >= 0) {
                setFieldValue(dialogFilter, "color", color);
                setFieldValue(dialogFilter, "flags", Integer.valueOf(
                    intValue(fieldValueOrNull(dialogFilter, "flags"))
                        | 134217728));
            }
            Object pinned = fieldValueOrNull(filter, "pinnedDialogs");
            List<long[]> pinnedList = new ArrayList<long[]>();
            if (pinned != null) {
                int size = intValue(callMethod(pinned, "size"));
                for (int i = 0; i < size; i++) {
                    long dialogId = longValue(callExact(pinned, "keyAt",
                        new Class<?>[] {int.class}, Integer.valueOf(i)));
                    if (dialogId != 0) {
                        int order = intValue(callExact(pinned, "get",
                            new Class<?>[] {long.class},
                            Long.valueOf(dialogId)));
                        pinnedList.add(new long[] {dialogId, order});
                    }
                }
            }
            Collections.sort(pinnedList, new Comparator<long[]>() {
                @Override
                public int compare(long[] first, long[] second) {
                    return Long.compare(first[1], second[1]);
                }
            });
            List pinnedPeers = (List) fieldValueOrNull(dialogFilter,
                "pinned_peers");
            for (long[] entry : pinnedList) {
                Object peer = makeInputPeer(entry[0], controller);
                if (peer != null && pinnedPeers != null) {
                    pinnedPeers.add(peer);
                }
            }
            List includePeers = (List) fieldValueOrNull(dialogFilter,
                "include_peers");
            Object alwaysShow = fieldValueOrNull(filter, "alwaysShow");
            if (alwaysShow instanceof List) {
                for (Object entry : (List) alwaysShow) {
                    long dialogId = longValue(entry);
                    int pinnedIndex = pinned == null ? -1
                        : intValue(callExact(pinned, "indexOfKey",
                            new Class<?>[] {long.class},
                            Long.valueOf(dialogId)));
                    if (pinnedIndex < 0) {
                        Object peer = makeInputPeer(dialogId, controller);
                        if (peer != null && includePeers != null) {
                            includePeers.add(peer);
                        }
                    }
                }
            }
            List excludePeers = (List) fieldValueOrNull(dialogFilter,
                "exclude_peers");
            Object neverShow = fieldValueOrNull(filter, "neverShow");
            if (neverShow instanceof List) {
                for (Object entry : (List) neverShow) {
                    Object peer = makeInputPeer(longValue(entry),
                        controller);
                    if (peer != null && excludePeers != null) {
                        excludePeers.add(peer);
                    }
                }
            }
            Object manager = callStaticExact(
                "org.telegram.tgnet.ConnectionsManager", "getInstance",
                new Class<?>[] {int.class},
                Integer.valueOf(selectedAccount()));
            Class<?> delegateClass = Class.forName(
                "org.telegram.tgnet.RequestDelegate");
            Object delegate = Proxy.newProxyInstance(
                delegateClass.getClassLoader(),
                new Class<?>[] {delegateClass}, new InvocationHandler() {
                    @Override
                    public Object invoke(Object proxy, Method method,
                            Object[] args) {
                        Object objectResult = com.quanta.core.QuantaClient.proxyObjectMethod(proxy, method, args);
                        if (objectResult != com.quanta.core.QuantaClient.proxyUnhandled) return objectResult;
                        return com.quanta.core.QuantaClient.proxyDefault(method);
                    }
                });
            callExact(manager, "sendRequest",
                new Class<?>[] {Class.forName("org.telegram.tgnet.TLMethod"),
                    delegateClass}, request, delegate);
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "pushFolderUpdate: caught Throwable", ignored);
        }
    }

    private static Object makeInputPeer(long dialogId, Object controller) {
        try {
            Object encrypted = callStaticExact(
                "org.telegram.messenger.DialogObject", "isEncryptedDialog",
                new Class<?>[] {long.class}, Long.valueOf(dialogId));
            if (Boolean.TRUE.equals(encrypted)) {
                return null;
            }
            if (dialogId > 0) {
                Object user = callExact(controller, "getUser",
                    new Class<?>[] {Long.class}, Long.valueOf(dialogId));
                if (user != null) {
                    Object peer = Class.forName(
                        "org.telegram.tlgen.TLGen_InputPeer_inputPeerUser")
                        .newInstance();
                    setFieldValue(peer, "user_id", Long.valueOf(dialogId));
                    setFieldValue(peer, "access_hash",
                        fieldValueOrNull(user, "access_hash"));
                    return peer;
                }
            } else {
                Object chat = callExact(controller, "getChat",
                    new Class<?>[] {Long.class}, Long.valueOf(-dialogId));
                if (chat != null) {
                    Object isChannel = callStaticExact(
                        "org.telegram.messenger.ChatObject", "isChannel",
                        new Class<?>[] {Class.forName(
                            "org.telegram.tlgen.TLGen_Chat")}, chat);
                    if (Boolean.TRUE.equals(isChannel)) {
                        Object peer = Class.forName(
                            "org.telegram.tlgen.TLGen_InputPeer_inputPeerChannel")
                            .newInstance();
                        setFieldValue(peer, "channel_id",
                            Long.valueOf(-dialogId));
                        setFieldValue(peer, "access_hash",
                            fieldValueOrNull(chat, "access_hash"));
                        return peer;
                    }
                    Object peer = Class.forName(
                        "org.telegram.tlgen.TLGen_InputPeer_inputPeerChat")
                        .newInstance();
                    setFieldValue(peer, "chat_id", Long.valueOf(-dialogId));
                    return peer;
                }
            }
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "makeInputPeer: caught Throwable", ignored);
        }
        return null;
    }

    private static volatile Object[] forwardAppliedSig;

    private static boolean forwardButtonActive() {
        return gated(23) || "classic".equals(forwardBehaviour);
    }
    private static volatile Object[] forwardClickProxyCache;
    private static volatile Object[] forwardLongProxyCache;

    private static View.OnClickListener forwardClickProxy(
            final View.OnClickListener original, final Object layout) {
        Object[] cache = forwardClickProxyCache;
        if (cache != null
                && ((WeakReference<?>) cache[0]).get() == original
                && ((WeakReference<?>) cache[1]).get() == layout
                && ((WeakReference<?>) cache[2]).get() != null) {
            updateForwardText(layout);
            return (View.OnClickListener)
                ((WeakReference<?>) cache[2]).get();
        }
        updateForwardText(layout);
        final WeakReference<Object> layoutRef =
            new WeakReference<Object>(layout);
        View.OnClickListener proxy = new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                if (!forwardButtonActive()) {
                    if (original != null) {
                        original.onClick(view);
                    } else {
                        QuantaForwardButton.doStockForward(lastFragment());
                    }
                    return;
                }
                if (layoutRef.get() == null) {
                    com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                        "[memory] forward click skipped, layout gone");
                    return;
                }
                QuantaForwardButton.onClick(view, lastFragment(), original,
                    gated(23) ? forwardMode : "forward",
                    forwardBehaviour);
            }
        };
        forwardClickProxyCache = new Object[]{
            new WeakReference<Object>(original),
            new WeakReference<Object>(layout),
            new WeakReference<Object>(proxy)};
        return proxy;
    }

    private static View.OnLongClickListener forwardLongProxy(
            final View.OnLongClickListener original, final Object layout) {
        Object[] cache = forwardLongProxyCache;
        if (cache != null
                && ((WeakReference<?>) cache[0]).get() == original
                && ((WeakReference<?>) cache[1]).get() == layout
                && ((WeakReference<?>) cache[2]).get() != null) {
            return (View.OnLongClickListener)
                ((WeakReference<?>) cache[2]).get();
        }
        final WeakReference<Object> layoutRef =
            new WeakReference<Object>(layout);
        View.OnLongClickListener proxy = new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View view) {
                if (!gated(23)) {
                    if (original != null) {
                        return original.onLongClick(view);
                    }
                    QuantaForwardButton.doNoQuoteForward(lastFragment());
                    return true;
                }
                Object targetLayout = layoutRef.get();
                if (targetLayout == null) {
                    com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                        "[memory] forward long click skipped, layout gone");
                    return true;
                }
                showForwardModes(view, targetLayout);
                return true;
            }
        };
        forwardLongProxyCache = new Object[]{
            new WeakReference<Object>(original),
            new WeakReference<Object>(layout),
            new WeakReference<Object>(proxy)};
        return proxy;
    }

    private static View forwardButtonView(Object layout) {
        Object holder = layout == null ? null
            : fieldValueOrNull(layout, "forwardButton");
        Object button = holder == null ? null
            : fieldValueOrNull(holder, "button");
        return button instanceof View ? (View) button : null;
    }

    public static void refreshForwardButtonState(String reason) {
        refreshCaches();
        try {
            Object layout = lastForwardLayout == null ? null
                : lastForwardLayout.get();
            if (layout == null) {
                Object chatActivity = lastFragment();
                layout = chatActivity == null ? null
                    : fieldValueOrNull(chatActivity, "actionsButtonsLayout");
            }
            if (layout == null) {
                com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                    "[forward] refresh skipped no layout reason=" + reason
                        + " modes=" + gated(23)
                        + " behaviour=" + forwardBehaviour);
                return;
            }
            lastForwardLayout = new WeakReference<Object>(layout);
            View button = forwardButtonView(layout);
            updateForwardText(layout);
            if (button == null) {
                return;
            }
                boolean active = forwardButtonActive();
            Object[] sig = forwardAppliedSig;
            if (sig != null
                    && ((WeakReference<?>) sig[0]).get() == layout
                    && ((WeakReference<?>) sig[1]).get() == button
                    && ((Long) sig[2]).longValue()
                        == cacheGeneration
                    && ((Boolean) sig[3]).booleanValue() == active) {
                return;
            }
            if (!active) {
                Object click = QuantaClient.originalListener(button, false);
                Object longClick = QuantaClient.originalListener(button, true);
                if (click instanceof View.OnClickListener) {
                    button.setOnClickListener((View.OnClickListener) click);
                }
                if (longClick instanceof View.OnLongClickListener) {
                    button.setOnLongClickListener(
                        (View.OnLongClickListener) longClick);
                }
                QuantaClient.restoreListeners(button);
                forwardAppliedSig = new Object[]{
                    new WeakReference<Object>(layout),
                    new WeakReference<Object>(button),
                    Long.valueOf(cacheGeneration),
                    Boolean.FALSE};
                com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                    "[forward] cleared reason=" + reason
                        + " modes=false behaviour=" + forwardBehaviour);
                return;
            }
            QuantaClient.captureListeners(button, "forward-button");
            Object click = QuantaClient.originalListener(button, false);
            Object longClick = QuantaClient.originalListener(button, true);
            button.setOnClickListener(forwardClickProxy(
                click instanceof View.OnClickListener
                    ? (View.OnClickListener) click : null, layout));
            button.setOnLongClickListener(forwardLongProxy(
                longClick instanceof View.OnLongClickListener
                    ? (View.OnLongClickListener) longClick : null, layout));
            QuantaClient.markListenersInstalled(button);
            forwardAppliedSig = new Object[]{
                new WeakReference<Object>(layout),
                new WeakReference<Object>(button),
                Long.valueOf(cacheGeneration),
                Boolean.TRUE};
            com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                "[forward] refreshed reason=" + reason
                    + " modes=" + gated(23)
                    + " mode=" + forwardMode
                    + " behaviour=" + forwardBehaviour);
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "refreshForwardButtonState: caught Throwable", ignored);
        }
    }

    private static void reapplyForwardButtonProxy() {
        refreshForwardButtonState("selection");
    }

    public static boolean registerForwardButton() {
        String className = "org.telegram.ui.Components.chat.layouts"
            + ".ChatActivityActionsButtonsLayout";
        boolean ok = register("forwardButtonClick", className,
            "setForwardButtonOnClickListener", 1,
            new Hook() {
                @Override
                protected void beforeHookedMethod(Param param) {
                    if (param.thisObject == null || param.args == null
                        || param.args.length < 1 || param.args[0] == null
                        || !(param.args[0] instanceof View.OnClickListener)) {
                        return;
                    }
                    lastForwardLayout =
                        new WeakReference<Object>(param.thisObject);
                    final View button = forwardButtonView(param.thisObject);
                    if (button != null) {
                        QuantaClient.rememberOriginalListener(button,
                            param.args[0], false);
                        QuantaClient.postView(button, new Runnable() {
                            @Override public void run() {
                                QuantaClient.markListenersInstalled(button);
                            }
                        });
                    }
                    param.args[0] = forwardClickProxy(
                        (View.OnClickListener) param.args[0],
                        param.thisObject);
                }
            });
        ok = register("forwardButtonLong", className,
            "setForwardButtonOnLongClickListener", 1,
            new Hook() {
                @Override
                protected void beforeHookedMethod(Param param) {
                    if (param.thisObject == null || param.args == null
                        || param.args.length < 1 || param.args[0] == null
                        || !(param.args[0]
                            instanceof View.OnLongClickListener)) {
                        return;
                    }
                    lastForwardLayout =
                        new WeakReference<Object>(param.thisObject);
                    final View button = forwardButtonView(param.thisObject);
                    if (button != null) {
                        QuantaClient.rememberOriginalListener(button,
                            param.args[0], true);
                        QuantaClient.postView(button, new Runnable() {
                            @Override public void run() {
                                QuantaClient.markListenersInstalled(button);
                            }
                        });
                    }
                    param.args[0] = forwardLongProxy(
                        (View.OnLongClickListener) param.args[0],
                        param.thisObject);
                }
            }) && ok;
        register("forwardButtonSelect", "org.telegram.ui.ChatActivity",
            "addToSelectedMessages", 3,
            new Hook() {
                @Override
                protected void beforeHookedMethod(Param param) {
                    reapplyForwardButtonProxy();
                }
            });
        reapplyForwardButtonProxy();
        return ok;
    }

    public static boolean registerShareAlertForward() {
        boolean ok = register("shareAlertOpenForward",
            "org.telegram.ui.ChatActivity", "openForward", 1,
            new Hook() {
                @Override
                protected void beforeHookedMethod(Param param) {
                    if (!"share_alert".equals(forwardBehaviour)
                        || param.args == null || param.args.length < 1
                        || !Boolean.TRUE.equals(param.args[0])) {
                        return;
                    }
                    param.args[0] = QuantaShareAlert
                        .shouldForceShareSheet(true);
                }
            });
        ok = register("shareAlertProcessOption",
            "org.telegram.ui.ChatActivity", "processSelectedOption", 1,
            new Hook() {
                @Override
                protected void beforeHookedMethod(Param param) {
                    if (!"share_alert".equals(forwardBehaviour)
                        || param.thisObject == null || param.args == null
                        || param.args.length < 1
                        || !(param.args[0] instanceof Number)
                        || ((Number) param.args[0]).intValue() != 2) {
                        return;
                    }
                    if (QuantaShareAlert.handleForwardOption(
                            param.thisObject)) {
                        param.setResult(null);
                    }
                }
            }) && ok;
        return ok;
    }

    private static void showForwardModes(View buttonView,
            final Object layout) {
        try {
            Context context = buttonView.getContext();
            final String[] options = {
                QuantaStrings.getString(QuantaStrings.FORWARD_BUTTON_FORWARD, "Forward"),
                QuantaStrings.getString(QuantaStrings.FORWARD_BUTTON_NO_QUOTE, "No Quote")};
            final String[] modes = {"forward", "no_quote"};
            int currentIndex = 0;
            for (int i = 0; i < modes.length; i++) {
                if (modes[i].equals(forwardMode)) {
                    currentIndex = i;
                    break;
                }
            }
            try {
                Class<?> cls = com.quanta.core.QuantaDexLoader.loadClass(
                    "settings.dex", "com.quanta.others.QuantaPresets",
                    context.getClass().getClassLoader());
                Object shown = cls.getMethod("showGlassSelector",
                    Context.class, View.class, String.class,
                    CharSequence[].class, int.class, boolean.class,
                    String.class, int[].class,
                    java.util.function.IntConsumer.class,
                    Runnable.class).invoke(null, context, buttonView,
                    QuantaStrings.getString(QuantaStrings.FORWARD_MODE,
                        "Forward Mode"),
                    options, currentIndex, true, "forward-mode", null,
                    new java.util.function.IntConsumer() {
                        @Override public void accept(int index) {
                            loadConfig();
                            boolean persisted = QuantaConfig.setCommitted(
                                "forward_button_mode",
                                "\"" + modes[index] + "\"");
                            com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                                "[forward] mode selected " + modes[index]
                                    + " persisted=" + persisted
                                    + " selector=glass");
                            updateForwardText(layout);
                        }
                    }, new Runnable() {
                        @Override public void run() {
                            com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                                "[forward] glass selector cancelled");
                        }
                    });
                if (Boolean.TRUE.equals(shown)) {
                    com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                        "[forward] glass selector shown current="
                            + modes[currentIndex]);
                    return;
                }
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaJavaHooks",
                    "[forward] glass selector failed, alert fallback", t);
            }
            Class<?> builderClass = Class.forName(
                "org.telegram.ui.ActionBar.AlertDialog$Builder");
            final Object builder = builderClass.getConstructor(Context.class)
                .newInstance(context);
            callMethod(builder, "setTitle", QuantaStrings.getString(QuantaStrings.FORWARD_MODE, "Forward Mode"));
            LinearLayout linear = new LinearLayout(context);
            linear.setOrientation(LinearLayout.VERTICAL);
            callExact(builder, "setView", new Class<?>[] {View.class},
                linear);
            Class<?> cellClass = Class.forName(
                "org.telegram.ui.Cells.RadioColorCell");
            for (int i = 0; i < options.length; i++) {
                final int index = i;
                View cell = (View) cellClass.getConstructor(Context.class)
                    .newInstance(context);
                cell.setPadding(dp(4), 0, dp(4), 0);
                callExact(cell, "setCheckColor",
                    new Class<?>[] {int.class, int.class},
                    Integer.valueOf(themeColor("key_radioBackground")),
                    Integer.valueOf(
                        themeColor("key_dialogRadioBackgroundChecked")));
                callExact(cell, "setTextAndValue",
                    new Class<?>[] {CharSequence.class, boolean.class},
                    options[i], Boolean.valueOf(i == currentIndex));
                Object selector = callStaticExact(
                    "org.telegram.ui.ActionBar.Theme", "getSelectorDrawable",
                    new Class<?>[] {boolean.class}, Boolean.FALSE);
                if (selector instanceof Drawable) {
                    cell.setBackground((Drawable) selector);
                }
                linear.addView(cell);
                cell.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
                        try {
                            loadConfig();
                            boolean persisted = QuantaConfig.setCommitted("forward_button_mode", "\"" + modes[index] + "\"");
                            com.quanta.core.QuantaLog.i("QuantaJavaHooks", "[forward] mode selected " + modes[index] + " persisted=" + persisted);
                            updateForwardText(layout);
                            Object dismiss = callMethod(builder,
                                "getDismissRunnable");
                            if (dismiss instanceof Runnable) {
                                ((Runnable) dismiss).run();
                            }
                        } catch (Throwable ignored) {
                            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "onClick: caught Throwable", ignored);
                        }
                    }
                });
            }
            Class<?> listenerClass = Class.forName(
                "org.telegram.ui.ActionBar.AlertDialog"
                + "$OnButtonClickListener");
            callExact(builder, "setNegativeButton",
                new Class<?>[] {CharSequence.class, listenerClass},
                QuantaStrings.getString(QuantaStrings.CANCEL, "Cancel"), null);
            callMethod(builder, "show");
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "showForwardModes: caught Throwable", ignored);
        }
    }

    private static void updateForwardText(final Object layout) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            QuantaClient.post(new Runnable() {
                @Override
                public void run() {
                    updateForwardText(layout);
                }
            });
            return;
        }
        try {
            String text = QuantaStrings.getString(QuantaStrings.FORWARD_BUTTON_FORWARD,
                "Forward");
            if (gated(23) && "no_quote".equals(forwardMode)) {
                text = QuantaStrings.getString(QuantaStrings.FORWARD_BUTTON_NO_QUOTE,
                    "No Quote");
            }
            Object holder = fieldValueOrNull(layout, "forwardButton");
            Object textView = holder == null ? null
                : fieldValueOrNull(holder, "textView");
            if (textView instanceof TextView
                    && !text.equals(String.valueOf(
                        ((TextView) textView).getText()))) {
                com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                    "[forward] button text=" + text
                        + " modes=" + gated(23)
                        + " behaviour=" + forwardBehaviour);
                ((TextView) textView).setText(text);
                ((TextView) textView).invalidate();
                ((TextView) textView).requestLayout();
            }
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks", "updateForwardText: caught Throwable", ignored);
        }
    }

    public static boolean registerCustomPrivacy() {
        boolean ok = register("customPrivacyMenu",
            "org.telegram.ui.ProfileActivity", "createActionBarMenu", 1,
            new Hook() {
                @Override
                protected void afterHookedMethod(Param param) {
                    if (param.thisObject != null
                        && gated(8)) {
                        addCustomPrivacyItem(param.thisObject);
                    }
                }
            });
        Hook clickHook = new Hook(10) {
            @Override
            protected void beforeHookedMethod(Param param) {
                if (param.thisObject == null || param.args == null
                    || param.args.length < 1
                    || !(param.args[0] instanceof Number)
                    || ((Number) param.args[0]).intValue() != 2047) {
                    return;
                }
                com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                    "[custom-privacy] tap id=2047 menu="
                        + param.thisObject.getClass().getSimpleName());
                if (!gated(8)) {
                    com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                        "[custom-privacy] tap rejected disabled");
                    param.setResult(null);
                    return;
                }
                Object actionBar = fieldValueOrNull(param.thisObject,
                    "parentActionBar");
                Object fragment = actionBar == null ? null
                    : fieldValueOrNull(actionBar, "parentFragment");
                if (fragment == null) {
                    Object parentBar = fieldValueOrNull(param.thisObject,
                        "parentBar");
                    fragment = parentBar == null ? null
                        : fieldValueOrNull(parentBar, "this$0");
                    if (fragment == null && parentBar != null) {
                        Object callback = fieldValueOrNull(parentBar,
                            "actionBarMenuOnItemClick");
                        fragment = callback == null ? null
                            : fieldValueOrNull(callback, "this$0");
                    }
                }
                if (fragment == null || !"org.telegram.ui.ProfileActivity"
                    .equals(fragment.getClass().getName())) {
                    com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                        "[custom-privacy] tap rejected no profile");
                    param.setResult(null);
                    return;
                }
                long userId = longValue(fieldValueOrNull(fragment,
                    "userId"));
                int account = intValue(fieldValueOrNull(fragment,
                    "currentAccount"));
                if (userId != 0) {
                    QuantaPrivacyPage.open(fragment, userId, account);
                    com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                        "[custom-privacy] opened userId=" + userId);
                } else {
                    com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                        "[custom-privacy] tap rejected no user");
                }
                param.setResult(null);
            }
        };
        ok = register("customPrivacyClick",
            "org.telegram.ui.ActionBar.ActionBarMenu", "onItemClick", 1,
            clickHook) && ok;
        try {
            Class.forName(
                "org.telegram.ui.ActionBar.SimpleActionBarMenu");
            ok = register("customPrivacySimpleClick",
                "org.telegram.ui.ActionBar.SimpleActionBarMenu",
                "onItemClick", 1, clickHook) && ok;
        } catch (ClassNotFoundException absent) {
            com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                "[custom-privacy] simple menu absent, skipped");
        }
        return ok;
    }

    private static void addCustomPrivacyItem(final Object profileActivity) {
        try {
            if (longValue(fieldValueOrNull(profileActivity, "chatId")) != 0) {
                return;
            }
            long userId = longValue(fieldValueOrNull(profileActivity,
                "userId"));
            if (userId == 0) {
                return;
            }
            int currentAccount = intValue(fieldValueOrNull(
                profileActivity, "currentAccount"));
            Object otherItem = fieldValueOrNull(profileActivity,
                "otherItem");
            if (otherItem == null) {
                return;
            }
            Object controller = messagesController(currentAccount);
            Object user = callExact(controller, "getUser",
                new Class<?>[] {Long.class}, Long.valueOf(userId));
            if (user == null
                || Boolean.TRUE.equals(fieldValueOrNull(user, "self"))) {
                return;
            }
            Object subItem = callExact(otherItem, "addSubItem",
                new Class<?>[] {int.class, int.class, CharSequence.class},
                Integer.valueOf(2047),
                Integer.valueOf(resourceId("drawable",
                    "menu_privacy_policy")),
                QuantaStrings.getString(
                    QuantaStrings.CUSTOM_PRIVACY_MANAGE_PRIVACY,
                    "Manage Privacy"));
            if (!(subItem instanceof View)) {
                com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                    "[custom-privacy] client item unavailable, skipped");
                return;
            }
            View item = (View) subItem;
            callMethod(item, "setMinimumWidth", Integer.valueOf(dp(196)));
            if (item.getParent() instanceof ViewGroup) {
                ViewGroup linearLayout = (ViewGroup) item.getParent();
                int insertIndex = -1;
                for (int i = 0; i < linearLayout.getChildCount(); i++) {
                    Object tag = linearLayout.getChildAt(i).getTag();
                    if (tag instanceof Number) {
                        int tagValue = ((Number) tag).intValue();
                        if (tagValue == 5) {
                            insertIndex = i + 1;
                            break;
                        } else if (tagValue == 1) {
                            insertIndex = i + 1;
                        }
                    }
                }
                if (insertIndex >= 0
                    && linearLayout.indexOfChild(item) != insertIndex) {
                    android.view.ViewGroup.LayoutParams params =
                        item.getLayoutParams();
                    linearLayout.removeView(item);
                    linearLayout.addView(item, insertIndex, params);
                }
            }
            QuantaClient.registerInjectedView(item, null,
                "custom-privacy-client");
            com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                "[custom-privacy] client item added id=2047");
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaJavaHooks",
                "[custom-privacy] client item add failed", t);
        }
    }


    private static boolean openNativeSettings(Object fragment, String alias) {
        try {
            if (fragment == null) {
                com.quanta.core.QuantaLog.e("QuantaHooks",
                    "[native_settings] gate decision=blocked reason=no_fragment");
                return false;
            }
            String pkg = appContext() == null ? ""
                : appContext().getPackageName();
            String client = "com.radolyn.ayugram".equals(pkg)
                    || "org.telegram.messenger".equals(pkg)
                    || "org.telegram.messenger.web".equals(pkg) ? "AyuGram"
                : "com.exteragram.messenger".equals(pkg) ? "exteraGram"
                : "com.exteraless.app".equals(pkg) ? "exteraLess" : "unknown";
            boolean basePresent;
            try {
                fragment.getClass().getClassLoader().loadClass(
                    "com.exteragram.messenger.preferences.BasePreferencesActivity");
                basePresent = true;
            } catch (Throwable ignored) {
                basePresent = false;
            }
            com.quanta.core.QuantaLog.i("QuantaHooks",
                "[native_settings] gate decision=allow package=" + pkg
                    + " client=" + client + " basePreferences=" + basePresent
                    + " alias=" + (alias == null ? "" : alias));
            try {
                Class<?> settingsCls = currentSettingsClass(fragment
                    .getClass().getClassLoader());
                if (alias != null && !alias.isEmpty()) {
                    settingsCls.getMethod("open", Object.class, String.class)
                        .invoke(null, fragment, alias);
                } else {
                    settingsCls.getMethod("open", Object.class)
                        .invoke(null, fragment);
                }
            } catch (Throwable t) {
                Throwable cause = t instanceof java.lang.reflect
                        .InvocationTargetException
                        && ((java.lang.reflect.InvocationTargetException) t)
                            .getCause() != null
                    ? ((java.lang.reflect.InvocationTargetException) t)
                        .getCause() : t;
                try {
                    if (alias != null && !alias.isEmpty()) {
                        QuantaNativeSettings.open(fragment, alias);
                    } else {
                        QuantaNativeSettings.open(fragment);
                    }
                    com.quanta.core.QuantaLog.w("QuantaHooks",
                        "native settings open: reflective open failed, "
                            + "direct open ok cause=" + cause);
                } catch (Throwable fallback) {
                    com.quanta.core.QuantaLog.e("QuantaHooks",
                        "native settings open failed reflective=" + cause
                            + " direct=" + fallback, fallback);
                    return false;
                }
            }
            com.quanta.core.QuantaLog.i("QuantaHooks",
                "[native_settings] opened package=" + pkg + " client=" + client);
            return true;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaHooks", "native settings open failed", t);
            return false;
        }
    }

    private static Class<?> currentSettingsClass(ClassLoader appLoader)
            throws Exception {
        return com.quanta.core.QuantaDexLoader.loadClass("settings.dex",
            "com.quanta.settings.QuantaNativeSettings", appLoader);
    }

    private static volatile boolean aliasesReady;
    private static volatile boolean aliasesRegistering;
    private static volatile long aliasesLastAttempt;

    private static void ensureAliases(String source) {
        if (aliasesReady || aliasesRegistering) {
            return;
        }
        synchronized (QuantaJavaHooks.class) {
            if (aliasesReady || aliasesRegistering) {
                return;
            }
            long now = System.currentTimeMillis();
            if (aliasesLastAttempt != 0
                    && now - aliasesLastAttempt < 10000) {
                return;
            }
            aliasesLastAttempt = now;
            aliasesRegistering = true;
            try {
                com.quanta.core.QuantaLog.i("QuantaHooks",
                    "[aliases] lazy registration start source=" + source);
                ClassLoader appLoader = appContext() != null
                    ? appContext().getClassLoader()
                    : QuantaJavaHooks.class.getClassLoader();
                Class<?> settingsClass = currentSettingsClass(appLoader);
                settingsClass.getMethod("registerAliasesAtStartup")
                    .invoke(null);
                boolean registered = true;
                try {
                    Field field = settingsClass
                        .getDeclaredField("aliasesRegistered");
                    field.setAccessible(true);
                    registered = field.getBoolean(null);
                } catch (Throwable ignored) {
                }
                aliasesReady = registered;
                if (registered) {
                    com.quanta.core.QuantaLog.i("QuantaHooks",
                        "[aliases] lazy registration success source="
                            + source);
                } else {
                    com.quanta.core.QuantaLog.w("QuantaHooks",
                        "[aliases] lazy registration incomplete source="
                            + source + " retryAfterMs=10000");
                }
            } catch (Throwable t) {
                Throwable cause = t instanceof java.lang.reflect
                        .InvocationTargetException
                    && ((java.lang.reflect.InvocationTargetException) t)
                        .getCause() != null
                    ? ((java.lang.reflect.InvocationTargetException) t)
                        .getCause() : t;
                com.quanta.core.QuantaLog.e("QuantaHooks",
                    "[aliases] lazy registration failed source=" + source
                        + ": " + cause, cause);
            } finally {
                aliasesRegistering = false;
            }
        }
    }

    private static String gearControllerClass() {
        for (String name : new String[]{
            "com.exteragram.messenger.plugins.PluginsController$Companion",
            "app.exteraless.plugins.PluginsController"}) {
            try {
                Class.forName(name);
                return name;
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static volatile boolean nativeSettingsSearchSkipLogged;
    private static volatile boolean nativeSettingsSearchCheckLogged;

    private static boolean clientSettingsSearchVisible(Object settings) {
        try {
            Object searchItem = fieldValue(settings, "searchItem");
            return searchItem != null
                && (callBoolean(searchItem, "isSearchFieldVisible2")
                    || callBoolean(searchItem, "isSearchFieldVisible"));
        } catch (Throwable t) {
            if (!nativeSettingsSearchCheckLogged) {
                nativeSettingsSearchCheckLogged = true;
                com.quanta.core.QuantaLog.i("QuantaHooks",
                    "[native_settings] search check unavailable, row kept cause="
                    + t);
            }
            return false;
        }
    }

    public static boolean registerNativeSettings(String iconBase64) {
        if (iconBase64 != null) {
            nativeIconBase64 = iconBase64;
        }
        boolean ok = register("nativeSettingsFill",
            "org.telegram.ui.SettingsActivity", "fillItems", 2,
            new Hook() {
                @Override
                protected void afterHookedMethod(Param param) {
                    try {
                        if (param.thisObject == null || param.args == null
                            || param.args.length < 1
                            || !(param.args[0] instanceof List)) {
                            return;
                        }
                        List items = (List) param.args[0];
                        if (clientSettingsSearchVisible(param.thisObject)) {
                            if (!nativeSettingsSearchSkipLogged) {
                                nativeSettingsSearchSkipLogged = true;
                                com.quanta.core.QuantaLog.i("QuantaHooks",
                                    "[native_settings] row skipped, client search visible");
                            }
                            return;
                        }
                        nativeSettingsSearchSkipLogged = false;
                        UItem stale = null;
                        for (Object item : items) {
                            if (item instanceof UItem
                                && ((UItem) item).id == 987001) {
                                stale = (UItem) item;
                                break;
                            }
                        }
                        Object context = appContext();
                        UItem row;
                        try {
                            row = (UItem) currentSettingsClass(param.thisObject
                                .getClass().getClassLoader())
                                .getMethod("createRow", Object.class,
                                    String.class, Object.class)
                                .invoke(null, context, nativeIconBase64,
                                    param.thisObject);
                        } catch (Throwable t) {
                            Throwable cause = t instanceof java.lang.reflect
                                    .InvocationTargetException
                                && ((java.lang.reflect.InvocationTargetException) t)
                                    .getCause() != null
                                ? ((java.lang.reflect.InvocationTargetException) t)
                                    .getCause() : t;
                            row = (UItem) QuantaNativeSettings.createRow(context,
                                nativeIconBase64, param.thisObject);
                            com.quanta.core.QuantaLog.w("QuantaHooks",
                                "native settings fill: reflective row failed, "
                                    + "direct row ok cause=" + cause);
                        }
                        if (stale != null) {
                            stale.viewType = row.viewType;
                            stale.text = row.text;
                            stale.subtext = row.subtext;
                            stale.pad = row.pad;
                            stale.intValue = row.intValue;
                            stale.object = row.object;
                            stale.iconResId = row.iconResId;
                            stale.hideDivider = row.hideDivider;
                            stale.id = row.id;
                            return;
                        }
                        for (int i = 0; i < items.size(); i++) {
                            Object item = items.get(i);
                            if (item instanceof UItem
                                && ((UItem) item).id == -1) {
                                items.add(i + 1, row);
                                return;
                            }
                        }
                        items.add(row);
                    } catch (Throwable t) {
                        com.quanta.core.QuantaLog.e("QuantaHooks",
                            "native settings fill failed", t);
                    }
                }
            });
        ok = register("nativeSettingsClick",
            "org.telegram.ui.SettingsActivity", "onClick", 5,
            new Hook() {
                @Override
                protected void beforeHookedMethod(Param param) {
                    try {
                        // 987002: the stale pre-2010 click hook matches 987001 and consumes the tap, so the row uses an id it never sees
                        if (param.args == null || param.args.length < 1
                            || !(param.args[0] instanceof UItem)
                            || ((UItem) param.args[0]).id != 987002) {
                            return;
                        }
                        if (openNativeSettings(param.thisObject, null)) {
                            param.setResult(null);
                        }
                    } catch (Throwable t) {
                        com.quanta.core.QuantaLog.e("QuantaHooks",
                            "native settings click failed", t);
                    }
                }
            }) && ok;
        ok = register("nativeSettingsLongClick",
            "org.telegram.ui.SettingsActivity", "onLongClick", 5,
            new Hook() {
                @Override
                protected void beforeHookedMethod(Param param) {
                    try {
                        if (param.args == null || param.args.length < 1
                            || !(param.args[0] instanceof UItem)
                            || ((UItem) param.args[0]).id != 987002) {
                            return;
                        }
                        com.quanta.core.QuantaLog.i("QuantaHooks",
                            "native settings long click start open debug");
                        if (openNativeSettings(param.thisObject, "debug")) {
                            com.quanta.core.QuantaLog.i("QuantaHooks",
                                "native settings long click success debug opened");
                            param.setResult(Boolean.TRUE);
                        } else {
                            com.quanta.core.QuantaLog.e("QuantaHooks",
                                "native settings long click failed debug not opened");
                        }
                    } catch (Throwable t) {
                        com.quanta.core.QuantaLog.e("QuantaHooks",
                            "native settings long click failed", t);
                    }
                }
            }) && ok;
        Hook gearHook = new Hook() {
            @Override
            protected void beforeHookedMethod(Param param) {
                try {
                    if (param.args == null || param.args.length < 1
                        || !"quanta".equals(param.args[0])) {
                        return;
                    }
                    String alias = param.args.length > 1
                        && param.args[1] != null
                        && !String.valueOf(param.args[1]).isEmpty()
                        ? String.valueOf(param.args[1]) : null;
                    if ("debug".equals(alias)
                            || (alias != null && alias.startsWith("debug:"))) {
                        com.quanta.core.QuantaLog.i("QuantaHooks",
                            "native settings gear debug blocked, long press only");
                        alias = null;
                    }
                    if (alias != null) {
                        ensureAliases("gear");
                    }
                    if (openNativeSettings(lastFragment(), alias)) {
                        param.setResult(null);
                    }
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.e("QuantaHooks",
                        "native settings gear failed", t);
                }
            }
        };
        String gearClass = gearControllerClass();
        if (gearClass != null) {
            ok = register("nativeSettingsGear",
                gearClass,
                "openPluginSettings", 1, gearHook) && ok;
            ok = register("nativeSettingsGearAlias",
                gearClass,
                "openPluginSettings", 2, gearHook) && ok;
        } else {
            com.quanta.core.QuantaLog.w("QuantaHooks",
                "native settings gear skipped: no plugin controller");
        }
        ok = register("nativeSettingsGearOuter",
            "com.exteragram.messenger.plugins.PluginsController",
            "openPluginSettings", 2, gearHook) && ok;
        String registryClass =
            "com.exteragram.messenger.preferences.utils.SettingsRegistry";
        boolean registryPresent = true;
        try {
            Class.forName(registryClass);
        } catch (Throwable t) {
            registryPresent = false;
            com.quanta.core.QuantaLog.i("QuantaHooks",
                "[aliases] lazy registration skipped, registry absent");
        }
        if (registryPresent) {
            Hook aliasHook = new Hook() {
                @Override
                protected void beforeHookedMethod(Param param) {
                    ensureAliases("registry");
                }
            };
            boolean linkOk = register("nativeSettingsAliasLink",
                registryClass, "handleLink", 2, new Hook() {
                    @Override
                    protected void beforeHookedMethod(
                            Param param) {
                        Object pluginId = param.args != null
                                && param.args.length > 1
                            ? param.args[1] : null;
                        if (pluginId == null
                                || String.valueOf(pluginId).isEmpty()) {
                            ensureAliases("handleLink");
                        }
                    }
                });
            boolean searchOk = register("nativeSettingsAliasSearch",
                registryClass, "getSearchResults", 1, aliasHook);
            register("nativeSettingsAliasCopyLink", registryClass,
                "getFirstSettingLink", 2, aliasHook);
            if (linkOk && searchOk) {
                com.quanta.core.QuantaLog.i("QuantaHooks",
                    "[aliases] lazy registration armed, no startup load");
            } else {
                com.quanta.core.QuantaLog.w("QuantaHooks",
                    "[aliases] lazy hooks unavailable link=" + linkOk
                        + " search=" + searchOk
                        + ", startup registration fallback");
                aliasesLastAttempt = 0;
                ensureAliases("startup-fallback");
            }
        }
        return ok;
    }

    public static boolean registerMessageMenu() {
        if (!gated(17) && !gated(32)
                && !gated(29) && !gated(31)
                && !gated(19)
                && !com.quanta.chats.QuantaContextMenu.modified()) {
            com.quanta.core.QuantaLog.i("QuantaJavaHooks",
                "[startup] message menu hooks skipped, all menu features off");
            return true;
        }
        return registerMessageMenuHooks();
    }

    public static boolean registerPluginSearch() {
        if (pluginSearchFull) return registerPluginSearchFull();
        boolean ok = registerConstructor("pluginSearchSentinel",
            "com.exteragram.messenger.plugins.ui.PluginsActivity", 0,
            new Hook() {
                @Override
                protected void afterHookedMethod(Param param) {
                    if (!pluginSearchFull) {
                        pluginSearchFull = true;
                        com.quanta.core.QuantaLog.i("QuantaHooks",
                            "[pills] plugin search sentinel fired, full hooks installing");
                        registerPluginSearchFull();
                    }
                }
            });
        Object fragment = lastFragment();
        if (fragment != null && "com.exteragram.messenger.plugins.ui.PluginsActivity"
                .equals(fragment.getClass().getName())) {

            pluginSearchFull = true;
            ok = registerPluginSearchFull() && ok;
            try {
                Method getParent = findMethod(fragment.getClass(), "getParentActivity", 0);
                Object activity = getParent == null ? null : getParent.invoke(fragment);
                if (activity instanceof Context) {
                    pillsMethod("attach", Object.class, Context.class)
                        .invoke(null, fragment, activity);
                    com.quanta.core.QuantaLog.i("QuantaHooks",
                        "[pills] plugin search already open, full hooks attached");
                }
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaHooks",
                    "[pills] plugin search attach failed", t);
            }
        }
        return ok;
    }

    private static boolean registerPluginSearchFull() {
        boolean ok = register("pluginSearchCreateView",
            "com.exteragram.messenger.plugins.ui.PluginsActivity", "createView", 1,
            new Hook() {
                @Override
                protected void afterHookedMethod(Param param) {
                    if (param.thisObject == null || param.args == null
                        || param.args.length < 1 || param.args[0] == null) {
                        return;
                    }
                    try {
                        pillsMethod("attach", Object.class, Context.class)
                            .invoke(null, param.thisObject, param.args[0]);
                    } catch (Throwable ignored) {
                        com.quanta.core.QuantaLog.e("QuantaJavaHooks", "afterHookedMethod: caught Throwable", ignored);
                    }
                }
            });
        ok = register("pluginSearchFill",
            "com.exteragram.messenger.plugins.ui.PluginsActivity", "fillItems", 2,
            new Hook() {
                @Override
                protected void beforeHookedMethod(Param param) {
                    if (param.thisObject == null) {
                        return;
                    }
                    try {
                        pillsMethod("beforeFill", Object.class)
                            .invoke(null, param.thisObject);
                    } catch (Throwable ignored) {
                        com.quanta.core.QuantaLog.e("QuantaJavaHooks", "beforeHookedMethod: caught Throwable", ignored);
                    }
                }

                @Override
                protected void afterHookedMethod(Param param) {
                    if (param.thisObject == null || param.args == null
                        || param.args.length < 1 || param.args[0] == null) {
                        return;
                    }
                    try {
                        pillsMethod("afterFill", Object.class, Object.class)
                            .invoke(null, param.args[0], param.thisObject);
                    } catch (Throwable ignored) {
                        com.quanta.core.QuantaLog.e("QuantaJavaHooks", "afterHookedMethod: caught Throwable", ignored);
                    }
                }
            }) && ok;

        ok = registerRaw("pluginCardBind",
            "com.exteragram.messenger.plugins.ui.components.PluginCell", "set", 2,
            chain -> {
                Object result = chain.proceed();
                try {
                    pillsMethod("bindPluginCard", Object.class, Object.class)
                        .invoke(null, chain.arg(0), chain.getThisObject());
                } catch (Throwable ignored) {
                    com.quanta.core.QuantaLog.e("QuantaJavaHooks", "plugin card bind failed", ignored);
                }
                return result;
            }) && ok;
        ok = register("pluginSearchDestroy",
            "com.exteragram.messenger.plugins.ui.PluginsActivity", "onFragmentDestroy", 0,
            new Hook() {
                @Override
                protected void afterHookedMethod(Param param) {
                    if (param.thisObject == null) {
                        return;
                    }
                    try {
                        pillsMethod("detach", Object.class)
                            .invoke(null, param.thisObject);
                    } catch (Throwable ignored) {
                        com.quanta.core.QuantaLog.e("QuantaJavaHooks", "afterHookedMethod: caught Throwable", ignored);
                    }
                }
            }) && ok;
        ok = register("pluginSearchBack",
            "com.exteragram.messenger.plugins.ui.PluginsActivity", "onBackPressed", 1,
            new Hook() {
                @Override
                protected void beforeHookedMethod(Param param) {
                    try {
                        boolean invoked = param.args != null
                            && param.args.length > 0
                            && Boolean.TRUE.equals(param.args[0]);
                        if (Boolean.TRUE.equals(pillsMethod(
                                "presetMenuBack", boolean.class)
                                .invoke(null, invoked))) {
                            param.setResult(Boolean.FALSE);
                            return;
                        }
                        boolean reorder = Boolean.TRUE.equals(
                            pillsMethod("isReorderMode").invoke(null));
                        if (reorder) {
                            param.setResult(Boolean.FALSE);
                            return;
                        }
                        Object page = pillsMethod("pagerPage").invoke(null);
                        if (page instanceof Integer && (Integer) page > 0) {
                            if (invoked) pillsMethod("pagerBack").invoke(null);
                            param.setResult(Boolean.FALSE);
                        }
                    } catch (Throwable ignored) {
                        com.quanta.core.QuantaLog.e("QuantaJavaHooks", "beforeHookedMethod: caught Throwable", ignored);
                    }
                }
            }) && ok;
        ok = register("pluginSearchSwipeBack",
            "com.exteragram.messenger.plugins.ui.PluginsActivity", "isSwipeBackEnabled", 1,
            new Hook() {
                @Override
                protected void beforeHookedMethod(Param param) {
                    if (param.thisObject == null
                            || !"com.exteragram.messenger.plugins.ui.PluginsActivity"
                                .equals(param.thisObject.getClass().getName())) {
                        return;
                    }
                    try {
                        boolean reorder = Boolean.TRUE.equals(
                            pillsMethod("isReorderMode").invoke(null));
                        boolean presetMenu = Boolean.TRUE.equals(
                            pillsMethod("presetMenuOpen").invoke(null));
                        Object page = pillsMethod("pagerPage").invoke(null);
                        if (presetMenu || reorder
                                || (page instanceof Integer
                                    && (Integer) page > 0)) {
                            param.setResult(Boolean.FALSE);
                        }
                    } catch (Throwable ignored) {
                        com.quanta.core.QuantaLog.e("QuantaJavaHooks", "beforeHookedMethod: caught Throwable", ignored);
                    }
                }
            }) && ok;
        ok = register("pluginSearchCanSlide",
            "com.exteragram.messenger.plugins.ui.PluginsActivity", "canBeginSlide", 0,
            new Hook() {
                @Override
                protected void beforeHookedMethod(Param param) {
                    if (param.thisObject == null
                            || !"com.exteragram.messenger.plugins.ui.PluginsActivity"
                                .equals(param.thisObject.getClass().getName())) {
                        return;
                    }
                    try {
                        boolean presetMenu = Boolean.TRUE.equals(
                            pillsMethod("presetMenuOpen").invoke(null));
                        Object page = pillsMethod("pagerPage").invoke(null);
                        if (presetMenu || (page instanceof Integer
                                && (Integer) page > 0)) {
                            param.setResult(Boolean.FALSE);
                        }
                    } catch (Throwable ignored) {
                        com.quanta.core.QuantaLog.e("QuantaJavaHooks", "beforeHookedMethod: caught Throwable", ignored);
                    }
                }
            }) && ok;
        ok = register("pluginSearchInsets",
            "com.exteragram.messenger.plugins.ui.PluginsActivity", "onInsets", 4,
            new Hook() {
                @Override
                protected void afterHookedMethod(Param param) {
                    try {
                        pillsMethod("syncInsets").invoke(null);
                    } catch (Throwable ignored) {
                        com.quanta.core.QuantaLog.e("QuantaJavaHooks", "afterHookedMethod: caught Throwable", ignored);
                    }
                }
            }) && ok;
        return ok;
    }

    private static final Map<String, Method> pillsMethods =
        new ConcurrentHashMap<String, Method>();
    private static volatile long pillsUnavailableUntil;

    private static Object pillsUnavailable0() { return null; }
    private static Object pillsUnavailable1(Object a) { return null; }
    private static Object pillsUnavailable2(Object a, Object b) { return null; }
    private static Method pillsUnavailableMethod(int args) throws Exception {
        return QuantaJavaHooks.class.getDeclaredMethod("pillsUnavailable" + args,
            args == 0 ? new Class<?>[0] : args == 1
                ? new Class<?>[]{Object.class} : new Class<?>[]{Object.class, Object.class});
    }

    private static Method pillsMethod(String name, Class<?>... sig) throws Exception {
        String key = name + "#" + sig.length;
        Method method = pillsMethods.get(key);
        if (method != null) return method;
        if (System.currentTimeMillis() < pillsUnavailableUntil) {
            return pillsUnavailableMethod(sig.length);
        }
        try {
            method = Class.forName("com.quanta.others.plugins.QuantaPills").getMethod(name, sig);
        } catch (ClassNotFoundException | NoClassDefFoundError | NoSuchMethodException t) {
            pillsUnavailableUntil = System.currentTimeMillis() + 30000;
            com.quanta.core.QuantaLog.w("QuantaJavaHooks",
                "pills unavailable, skip " + name + ": " + t);
            return pillsUnavailableMethod(sig.length);
        }
        pillsMethods.put(key, method);
        return method;
    }


    public static boolean registerAccountSwitcher() {
        boolean ok = register("accountSwitcherSetup",
            "org.telegram.ui.Components.ChatActivityEnterView",
            "setDelegate", 1,
            new Hook() {
                @Override
                protected void afterHookedMethod(Param param) {
                    if (param.thisObject == null
                        || !gated(15)) {
                        return;
                    }
                    final Object enterView = param.thisObject;
                    QuantaClient.post(
                        new Runnable() {
                            @Override
                            public void run() {
                                QuantaAccountSwitcher
                                    .setupForPrivateChat(enterView);
                            }
                        });
                }
            });
        ok = register("accountSwitcherBlock",
            "org.telegram.messenger.MessagesController",
            "setDefaultSendAs", 2,
            new Hook() {
                @Override
                protected void beforeHookedMethod(Param param) {
                    if (gated(15)
                        && QuantaAccountSwitcher
                            .shouldBlockSetDefaultSendAs()) {
                        param.setResult(null);
                    }
                }
            }) && ok;
        ok = register("accountSwitcherDestroy",
            "org.telegram.ui.ChatActivity", "onFragmentDestroy", 0,
            new Hook() {
                @Override
                protected void afterHookedMethod(Param param) {
                    QuantaAccountSwitcher.reset();
                }
            }) && ok;
        return ok;
    }
}
