package com.quanta.hooks;

import com.quanta.appearance.QuantaHiddenFolders;
import com.quanta.appearance.badge.QuantaBackBadge;
import com.quanta.appearance.folders.ShareFolders;
import com.quanta.chats.bookmarks.QuantaBookmarksHelper;
import com.quanta.chats.confirmation.QuantaConfirmation;
import com.quanta.chats.menu.QuantaMenuRegistry;
import com.quanta.chats.sleeptimer.QuantaSleepTimer;
import com.quanta.core.QuantaClient;
import com.quanta.core.QuantaDexLoader;
import com.quanta.core.QuantaLog;
import com.quanta.general.account.QuantaAccountSwitcher;
import com.quanta.general.recent.QuantaRecentChats;
import com.quanta.others.QuantaBackup;
import com.quanta.others.QuantaCloud;
import com.quanta.others.QuantaPresets;
import com.quanta.others.plugins.QuantaCloudBackup;
import com.quanta.others.plugins.QuantaPills;
import com.quanta.others.plugins.QuantaPluginList;
import com.quanta.permissions.QuantaPermissionsScan;
import com.quanta.permissions.QuantaPermissionsV2;
import com.quanta.permissions.gates.QuantaGates;
import com.quanta.preview.QuantaPreviewLock;
import com.quanta.preview.QuantaPreviewSendButton;
import com.quanta.settings.QuantaNativeSettings;
import com.quanta.settings.QuantaSettingsHeader;
import com.quanta.settings.QuantaUpdateSheet;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Set;
import java.util.Map;

public class QuantaHookSetup {
    private static volatile boolean fullApplyDone;
    private static volatile boolean priorityApplyDone;
    private static volatile boolean closed;
    private static volatile int generation;
    private static final Object reconcileLock = new Object();
    private static final Set<String> reconciledGroups = new HashSet<String>();
    private static final Set<String> installedGroups = new HashSet<String>();
    private static final Map<String, Boolean> conditionalStates = new HashMap<String, Boolean>();
    private static final Set<String> PRIORITY_GROUPS = new HashSet<String>();
    static {
        String[] priority = {
            "registerDocumentIcons", "registerInstallPrompt", "registerDialogs", "registerDialogCell",
            "registerSwipeGuard", "registerUnreadBadge", "registerBotButton", "registerRecordConfirm",
            "registerDeeplink", "registerConfigAccountSwitch", "registerAccountSwitcher", "registerPluginSearch",
            "registerSelectionMenu", "registerSavedChat", "registerRecentChats", "registerCustomPrivacy",
            "registerBookmarks", "registerReplyPrivate", "registerNoQuote", "registerFeedRemove",
            "registerCopyPasteDocument", "registerMessageMenu", "registerSelectAllDialogs", "registerScheduleButton", "registerHiddenFolders"};
        for (String name : priority) {
            PRIORITY_GROUPS.add(name);
        }
    }

    private static final Map<String, String[]> KEY_HOOKS = new HashMap<String, String[]>();
    private static final Map<String, String[]> REGISTER_HOOKS = new LinkedHashMap<String, String[]>();
    private static final Map<String, int[]> MENU_OPTION_IDS = new HashMap<String, int[]>();
    private static final Map<String, String[]> REGISTER_KEYS = new HashMap<String, String[]>();
    private static final Map<String, Method> registerMethods = new HashMap<String, Method>();
    private static Class<?> gatesClass;

    static {
        KEY_HOOKS.put("fab_action_selector", new String[]{"registerDialogs"});
        KEY_HOOKS.put("prevent_swipe_while_editing", new String[]{"registerSwipeGuard"});
        KEY_HOOKS.put("prevent_swipe_while_typing", new String[]{"registerSwipeGuard"});
        KEY_HOOKS.put("disable_article_viewer_swipe", new String[]{"registerArticleSwipe"});
        KEY_HOOKS.put("prevent_webapp_swipe_down", new String[]{"registerWebAppSwipe"});
        KEY_HOOKS.put("always_show_download_manager", new String[]{"registerDownloads"});
        KEY_HOOKS.put("hide_phone_number", new String[]{"registerHidePhone"});
        KEY_HOOKS.put("enable_goto_message", new String[]{"registerGotoMessage"});
        KEY_HOOKS.put("enable_delete_with_duration", new String[]{"registerDeleteDuration"});
        KEY_HOOKS.put("dont_auto_play_enabled", new String[]{"registerVoiceControl", "registerVideoControl"});
        KEY_HOOKS.put("dont_auto_play_next_voice", new String[]{"registerVoiceControl"});
        KEY_HOOKS.put("dont_auto_play_next_video", new String[]{"registerVideoControl"});
        KEY_HOOKS.put("unread_badge_on_back_button", new String[]{"registerUnreadBadge"});
        KEY_HOOKS.put("hide_bot_button", new String[]{"registerBotButton"});
        KEY_HOOKS.put("confirm_forward", new String[]{"registerForwardConfirm"});
        KEY_HOOKS.put("confirm_join_chat", new String[]{"registerJoinConfirm"});
        KEY_HOOKS.put("confirm_voice", new String[]{"registerRecordConfirm"});
        KEY_HOOKS.put("hide_birthday_alert", new String[]{"registerBirthdayAlert"});
        KEY_HOOKS.put("disable_auto_web_login", new String[]{"registerAutoWebLogin"});
        KEY_HOOKS.put("enable_gif_spoiler", new String[]{"registerGifSpoiler"});
        KEY_HOOKS.put("confirm_external_links", new String[]{"registerExternalLinks"});
        KEY_HOOKS.put("enable_message_preview_enhancement", new String[]{"registerMessagePreview"});
        KEY_HOOKS.put("enable_sender_select_enhancement", new String[]{"registerSenderPopup"});
        KEY_HOOKS.put("enable_share_sheet_folders", new String[]{"registerShareFolders"});
        KEY_HOOKS.put("enable_non_clickable_preview", new String[]{"registerNonClickablePreview"});
        KEY_HOOKS.put("disable_topics_swipe", new String[]{"registerTopicSwipe"});
        KEY_HOOKS.put("enable_contact_status_in_profile", new String[]{"registerMutualContact"});
        KEY_HOOKS.put("enable_unify_username_behavior", new String[]{"registerUnifyUsername"});
        KEY_HOOKS.put("enable_search_by_user_id", new String[]{"registerUserSearch"});
        KEY_HOOKS.put("recent_chats_fragment", new String[]{"registerRecentChats"});
        KEY_HOOKS.put("enable_select_all_media", new String[]{"registerSelectAllMedia"});
        KEY_HOOKS.put("separate_voice_video_messages", new String[]{"registerVoiceVideoFilter"});
        KEY_HOOKS.put("separate_photos_videos", new String[]{"registerVoiceVideoFilter"});
        KEY_HOOKS.put("enable_select_all_dialogs", new String[]{"registerSelectAllDialogs"});
        KEY_HOOKS.put("always_visible_schedule_button", new String[]{"registerScheduleButton"});
        KEY_HOOKS.put("enable_sleep_timer", new String[]{"registerSleepTimer"});
        KEY_HOOKS.put("enable_adaptive_audio_length", new String[]{"registerAdaptiveAudio"});
        KEY_HOOKS.put("enable_music_speed_control", new String[]{"registerMusicSpeed"});
        KEY_HOOKS.put("enable_custom_saved_messages", new String[]{"registerSavedChat"});
        KEY_HOOKS.put("disable_emoji_suggestions", new String[]{"registerEmojiSuggestions"});
        KEY_HOOKS.put("remove_https_from_links", new String[]{"registerRemoveHttps"});
        KEY_HOOKS.put("enable_join_request_direct_profile", new String[]{"registerJoinProfile"});
        KEY_HOOKS.put("disable_link_preview", new String[]{"registerLinkPreview"});
        KEY_HOOKS.put("enable_edit_file_name", new String[]{"registerEditFileName"});
        KEY_HOOKS.put("send_comments_after_forward", new String[]{"registerForwardComments"});
        KEY_HOOKS.put("hide_via_bot", new String[]{"registerHideViaBot"});
        KEY_HOOKS.put("remove_from_folders_on_leave", new String[]{"registerLeaveFolders"});
        KEY_HOOKS.put("expand_collapsed_quotes", new String[]{"registerExpandedQuotes"});
        KEY_HOOKS.put("enable_forward_button_modes", new String[]{"registerForwardButton"});
        KEY_HOOKS.put("custom_privacy", new String[]{"registerCustomPrivacy"});
        KEY_HOOKS.put("enable_account_switcher", new String[]{"registerAccountSwitcher"});
        KEY_HOOKS.put("hide_star_reaction", new String[]{"registerStarMenu", "registerStarLayout"});
        KEY_HOOKS.put("star_reaction_hide_menu", new String[]{"registerStarMenu"});
        KEY_HOOKS.put("star_reaction_hide_cells", new String[]{"registerStarLayout"});
        KEY_HOOKS.put("forward_sheet_behaviour", new String[]{"registerForwardButton", "registerShareAlertForward"});
        KEY_HOOKS.put("notification_sound", new String[]{"registerChatSound", "registerSoundLoad"});
        KEY_HOOKS.put("pinned_reactions_enabled_chats", new String[]{"registerPinnedReactions"});
        KEY_HOOKS.put("pinned_reactions_enabled_channels", new String[]{"registerPinnedReactions"});
        KEY_HOOKS.put("pinned_reactions_chats", new String[]{"registerPinnedReactions"});
        KEY_HOOKS.put("pinned_reactions_channels", new String[]{"registerPinnedReactions"});
        KEY_HOOKS.put("enable_pinned_emojis", new String[]{"registerPinnedEmojis"});
        KEY_HOOKS.put("hide_recent_emojis", new String[]{"registerPinnedEmojis"});
        KEY_HOOKS.put("pinned_emojis", new String[]{"registerPinnedEmojis"});
        KEY_HOOKS.put("enable_remove_from_feed", new String[]{"registerFeedRemove", "registerMessageMenu"});
        KEY_HOOKS.put("enable_reply_private_chat", new String[]{"registerReplyPrivate", "registerMessageMenu"});
        KEY_HOOKS.put("enable_no_quote_forward", new String[]{"registerNoQuote", "registerMessageMenu"});
        KEY_HOOKS.put("enable_bookmark_chat", new String[]{"registerBookmarks", "registerMessageMenu"});
        KEY_HOOKS.put("enable_copy_paste_document", new String[]{"registerCopyPasteDocument", "registerMessageMenu"});
        KEY_HOOKS.put("confirm_deeplinks", new String[]{"registerDeeplink"});
        KEY_HOOKS.put("confirm_ayugram_deeplinks", new String[]{"registerDeeplink"});
        KEY_HOOKS.put("in_chat_vibration", new String[]{"registerChatSound"});
        KEY_HOOKS.put("marquee_rows", new String[]{"registerRowMarquee",
            "registerCollapseArrowClamp", "registerTitleWidthClamp"});
        KEY_HOOKS.put("hide_bot_open", new String[]{"registerDialogCell"});
        KEY_HOOKS.put("hidefolders_data", new String[]{"registerHiddenFolders"});
        KEY_HOOKS.put("hidefolders_allchats", new String[]{"registerHiddenFolders"});
        KEY_HOOKS.put("hidefolders_enabled", new String[]{"registerHiddenFolders"});
        KEY_HOOKS.put("selection_menu_order",
            new String[]{"registerSelectionMenu"});
        KEY_HOOKS.put("selection_menu_hidden",
            new String[]{"registerSelectionMenu"});
        KEY_HOOKS.put("context_menu_order",
            new String[]{"registerMessageMenu"});
        KEY_HOOKS.put("context_menu_bar",
            new String[]{"registerMessageMenu"});
        REGISTER_HOOKS.put("registerDocumentIcons", new String[]{"documentIcon"});
        REGISTER_HOOKS.put("registerInstallPrompt", new String[]{"installPrompt"});
        REGISTER_HOOKS.put("registerRowMarquee", new String[]{"rowMarquee"});
        REGISTER_HOOKS.put("registerCollapseArrowClamp", new String[]{"collapseArrowClamp"});
        REGISTER_HOOKS.put("registerTitleWidthClamp", new String[]{"titleWidthClamp"});
        REGISTER_HOOKS.put("registerArticleViewerShare", new String[]{"articleViewerShare"});
        REGISTER_HOOKS.put("registerDialogs", new String[]{"dialogsResume"});
        REGISTER_HOOKS.put("registerDialogCell",
            new String[]{"dialogCellBotButtonAllow", "dialogCellBotButtonLayout"});
        REGISTER_HOOKS.put("registerSwipeGuard", new String[]{"swipeGuard"});
        REGISTER_HOOKS.put("registerArticleSwipe", new String[]{"articleSwipe"});
        REGISTER_HOOKS.put("registerWebAppSwipe", new String[]{"webAppSwipe"});
        REGISTER_HOOKS.put("registerStarMenu", new String[]{"starMenuSetMessage", "starVisibleList", "starGradient"});
        REGISTER_HOOKS.put("registerStarLayout", new String[]{"starLayoutSetMessage"});
        REGISTER_HOOKS.put("registerDownloads", new String[]{"downloads"});
        REGISTER_HOOKS.put("registerHidePhone", new String[]{"hidePhone"});
        REGISTER_HOOKS.put("registerGotoMessage", new String[]{"chatCreateView"});
        REGISTER_HOOKS.put("registerDeleteDuration", new String[]{"deleteDurationFill", "deleteDurationClick"});
        REGISTER_HOOKS.put("registerVoiceControl", new String[]{"voiceControl"});
        REGISTER_HOOKS.put("registerVideoControl", new String[]{"videoControl"});
        REGISTER_HOOKS.put("registerUnreadBadge", new String[]{"chatResume", "unreadBadgeDestroy", "unreadBadgeGlass", "unreadBadgeActionShow", "unreadBadgeActionHide", "unreadBadgeSearch"});
        REGISTER_HOOKS.put("registerBotButton", new String[]{"botButton", "chatResume"});
        REGISTER_HOOKS.put("registerForwardConfirm", new String[]{"forwardConfirm"});
        REGISTER_HOOKS.put("registerJoinConfirm", new String[]{"chatCreateView"});
        REGISTER_HOOKS.put("registerRecordConfirm", new String[]{"recordConfirm", "recordInterfaceGuard"});
        REGISTER_HOOKS.put("registerBirthdayAlert", new String[]{"birthdayAlert"});
        REGISTER_HOOKS.put("registerAutoWebLogin", new String[]{"autoWebLoginSystem", "autoWebLoginString", "autoWebLoginUri", "autoWebLoginStringBool", "autoWebLoginUriBool", "autoWebLoginStringBoolBool", "autoWebLoginUriBoolBool", "autoWebLoginUriProgress", "autoWebLoginUriFull"});
        REGISTER_HOOKS.put("registerGifSpoiler", new String[]{"gifSpoilerMenu"});
        REGISTER_HOOKS.put("registerExternalLinks", new String[]{"externalLinks"});
        REGISTER_HOOKS.put("registerMessagePreview", new String[]{"messagePreview"});
        REGISTER_HOOKS.put("registerSenderPopup", new String[]{"setDefaultSendAs"});
        REGISTER_HOOKS.put("registerShareFolders", new String[]{"shareFolders"});
        REGISTER_HOOKS.put("registerHiddenFolders",
            new String[]{"hiddenFolderTab", "hiddenFolderSelected",
                "hiddenFolderSame", "hiddenFolderReorder",
                "hiddenFolderFinish", "hiddenFolderNotification",
                "dialogsResume"});
        REGISTER_HOOKS.put("registerNonClickablePreview", new String[]{"nonClickablePresent", "nonClickableDispatch"});
        REGISTER_HOOKS.put("registerTopicSwipe", new String[]{"topicSwipe"});
        REGISTER_HOOKS.put("registerMutualContact", new String[]{"mutualContactRows", "mutualContactType", "profileBind"});
        REGISTER_HOOKS.put("registerUnifyUsername", new String[]{"unifyUsernameClick", "profileBind"});
        REGISTER_HOOKS.put("registerUserSearch", new String[]{"userSearch"});
        REGISTER_HOOKS.put("registerRecentChats", new String[]{"recentChatsCreateView", "itemOptionsShow", "chatResume", "recentChatsProfileResume", "recentChatsTopicsResume"});
        REGISTER_HOOKS.put("registerSelectAllMedia", new String[]{"selectAllMedia13", "selectAllMedia14", "selectAllMediaClick"});
        REGISTER_HOOKS.put("registerVoiceVideoFilter", new String[]{"voiceVideo13", "voiceVideo14", "voiceVideoTabAdd", "voiceVideoTabsUpdate", "voiceVideoSwitch", "voiceVideoTabClick", "voiceVideoTabSwipe", "separationLoadMore",
                "separationOptions", "voiceVideoAdd", "voiceVideoDelete", "separationTabCache"});
        REGISTER_HOOKS.put("registerSelectAllDialogs", new String[]{"selectAllDialogsMenu", "selectAllDialogsClick"});
        REGISTER_HOOKS.put("registerScheduleButton", new String[]{"scheduleButton", "scheduleRefresh"});
        REGISTER_HOOKS.put("registerSleepTimer", new String[]{"sleepTimerCapture", "sleepTimerMenu", "itemOptionsShow"});
        REGISTER_HOOKS.put("registerAdaptiveAudio", new String[]{"adaptiveAudioContent"});
        REGISTER_HOOKS.put("registerMusicSpeed", new String[]{"musicSpeed"});
        REGISTER_HOOKS.put("registerSavedChat", new String[]{"customSavedForward", "customSavedBulletin", "customSavedUndo"});
        REGISTER_HOOKS.put("registerEmojiSuggestions", new String[]{"emojiUpdate", "emojiFireUpdate", "emojiSearchKeywords", "emojiSearchAnimated"});
        REGISTER_HOOKS.put("registerRemoveHttps", new String[]{"removeHttpsClipboard"});
        REGISTER_HOOKS.put("registerJoinProfile", new String[]{"joinRequestDirectProfile"});
        REGISTER_HOOKS.put("registerChatSound", new String[]{"chatSoundPlay"});
        REGISTER_HOOKS.put("registerSoundLoad", new String[]{"iosSoundPoolLoad"});
        REGISTER_HOOKS.put("registerLinkPreview", new String[]{"linkPreviewSearchLinks"});
        REGISTER_HOOKS.put("registerPinnedReactions", new String[]{"pinnedReactionsVisibleList", "pinnedReactionsWindowType", "pinnedReactionsScrimMeasure"});
        REGISTER_HOOKS.put("registerPinnedEmojis", new String[]{"pinnedEmojisRecent"});
        REGISTER_HOOKS.put("registerEditFileName", new String[]{"editFileNameOptions"});
        REGISTER_HOOKS.put("registerForwardComments", new String[]{"forwardCommentCapture", "forwardCommentSend", "forwardCommentGate", "forwardCommentFlushList", "forwardCommentFlushList2"});
        REGISTER_HOOKS.put("registerHideViaBot", new String[]{"hideViaBot14", "hideViaBot15"});
        REGISTER_HOOKS.put("registerLeaveFolders", new String[]{"leaveFolders"});
        REGISTER_HOOKS.put("registerBookmarks", new String[]{"chatCreateView"});
        REGISTER_HOOKS.put("registerReplyPrivate", new String[]{});
        REGISTER_HOOKS.put("registerNoQuote", new String[]{});
        REGISTER_HOOKS.put("registerExpandedQuotes",
            new String[]{"expandedQuotes", "expandedQuotesCaption"});
        REGISTER_HOOKS.put("registerFeedRemove", new String[]{});
        REGISTER_HOOKS.put("registerCopyPasteDocument",
            new String[]{"pasteClipboardLong"});
        REGISTER_HOOKS.put("registerMessageMenu", new String[]{"messageMenuFill", "messageMenuProcess", "messageMenuActionRow"});
        REGISTER_HOOKS.put("registerForwardButton", new String[]{"forwardButtonClick", "forwardButtonLong", "forwardButtonSelect"});
        REGISTER_HOOKS.put("registerShareAlertForward", new String[]{"shareAlertOpenForward", "shareAlertProcessOption"});
        REGISTER_HOOKS.put("registerCustomPrivacy",
            new String[]{"customPrivacyMenu", "customPrivacyClick",
                "customPrivacySimpleClick"});
        REGISTER_HOOKS.put("registerDeeplink", new String[]{"deeplink"});
        REGISTER_HOOKS.put("registerConfigAccountSwitch", new String[]{"configAccountSwitch"});
        REGISTER_HOOKS.put("registerAccountSwitcher", new String[]{"accountSwitcherSetup", "accountSwitcherBlock", "accountSwitcherDestroy"});
        REGISTER_HOOKS.put("registerPluginSearch", new String[]{"pluginSearchSentinel", "pluginSearchCreateView", "pluginSearchFill", "pluginCardBind", "pluginSearchDestroy", "pluginSearchBack", "pluginSearchSwipeBack", "pluginSearchCanSlide", "pluginSearchInsets"});
        REGISTER_HOOKS.put("registerSelectionMenu", new String[]{"selectionMenuPrepare"});
        MENU_OPTION_IDS.put("registerBookmarks", new int[] {2045});
        MENU_OPTION_IDS.put("registerReplyPrivate", new int[] {2033});
        MENU_OPTION_IDS.put("registerNoQuote", new int[] {9999});
        MENU_OPTION_IDS.put("registerFeedRemove", new int[] {2046});
        MENU_OPTION_IDS.put("registerCopyPasteDocument", new int[] {2051, 2052, 2053});
        Map<String, ArrayList<String>> reverse = new HashMap<String, ArrayList<String>>();
        for (Map.Entry<String, String[]> entry : KEY_HOOKS.entrySet()) {
            for (String name : entry.getValue()) {
                ArrayList<String> keys = reverse.get(name);
                if (keys == null) {
                    keys = new ArrayList<String>();
                    reverse.put(name, keys);
                }
                keys.add(entry.getKey());
            }
        }
        for (Map.Entry<String, ArrayList<String>> entry : reverse.entrySet()) {
            REGISTER_KEYS.put(entry.getKey(), entry.getValue().toArray(new String[0]));
        }
    }

    private static boolean enabledFor(String name) {
        if ("registerHiddenFolders".equals(name)) {
            return QuantaHiddenFolders.hasActiveHidden();
        }
        if ("registerRowMarquee".equals(name)
                || "registerCollapseArrowClamp".equals(name)
                || "registerTitleWidthClamp".equals(name)) {
            return QuantaJavaHooks.marqueeSettingsOpen()
                && QuantaJavaHooks.featureEnabled("marquee_rows");
        }

        String[] keys = REGISTER_KEYS.get(name);
        if (keys == null || keys.length == 0) {
            return true;
        }
        for (String key : keys) {
            if (QuantaJavaHooks.featureEnabled(key)) {
                return true;
            }
        }
        return false;
    }

    private static boolean sharedHookStillNeeded(String name, String hook) {
        for (Map.Entry<String, String[]> entry : REGISTER_HOOKS.entrySet()) {
            if (entry.getKey().equals(name)
                    || !installedGroups.contains(entry.getKey())
                    || !enabledFor(entry.getKey())) {
                continue;
            }
            for (String other : entry.getValue()) {
                if (other.equals(hook)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void setMenuItemsEnabled(String name, boolean enabled) {
        int[] optionIds = MENU_OPTION_IDS.get(name);
        if (optionIds != null) {
            for (int optionId : optionIds) {
                QuantaJavaHooks.setMenuItemEnabled(optionId, enabled);
            }
        }
    }

    private static void unhookGroup(String name) {
        if ("registerHiddenFolders".equals(name)) {
            QuantaHiddenFolders.restoreExternalBar();
        } else if ("registerRecordConfirm".equals(name)) {
            com.quanta.chats.confirmation.QuantaConfirmation.clearRecordPause();
        }
        String[] hooks = REGISTER_HOOKS.get(name);
        if (hooks != null) {
            for (String hook : hooks) {
                if (!sharedHookStillNeeded(name, hook)) {
                    QuantaJavaHooks.unhook(hook);
                }
            }
        }
        setMenuItemsEnabled(name, false);
    }

    private static boolean conditionalGroup(String name) {
        return "registerHiddenFolders".equals(name)
            || "registerRecordConfirm".equals(name);
    }

    public static boolean reconcileConditional(String name) {
        synchronized (reconcileLock) {
            boolean enabled = enabledFor(name);
            Boolean previous = conditionalStates.get(name);
            if (previous != null && previous.booleanValue() == enabled
                    && reconciledGroups.contains(name)) return true;
            return reconcileGroupLocked(name);
        }
    }

    private static boolean reconcileGroup(String name) {
        synchronized (reconcileLock) {
            return reconcileGroupLocked(name);
        }
    }

    private static boolean applyCurrent(int gen, int clientGen) {
        return !closed && gen == generation
            && com.quanta.core.QuantaClient.lifecycleCurrent(clientGen);
    }

    private static boolean reconcileGroupLocked(String name) {
        if (closed || com.quanta.core.QuantaClient.closed) {
            com.quanta.core.QuantaLog.i("QuantaHookSetup",
                "[memory] reconcile skipped closed gen=" + generation + " group=" + name);
            return false;
        }
        long startMs = System.currentTimeMillis();
        boolean ok = true;
        if (!enabledFor(name)) {
            if (installedGroups.remove(name)) {
                unhookGroup(name);
            } else {
                setMenuItemsEnabled(name, false);
            }
        } else {
            ok = invokeRegister(name);
            installedGroups.add(name);
            setMenuItemsEnabled(name, true);
        }
        reconciledGroups.add(name);
        if (conditionalGroup(name)) {
            conditionalStates.put(name,
                Boolean.valueOf(installedGroups.contains(name)));
        }
        long elapsedMs = System.currentTimeMillis() - startMs;
        if (elapsedMs >= 10) {
            com.quanta.core.QuantaLog.i("QuantaHookSetup",
                "[startup] group " + name + " " + elapsedMs + "ms");
        }
        return ok;
    }

    public static void teardown() {
        synchronized (reconcileLock) {
            closed = true;
            generation++;
            QuantaJavaHooks.unregisterClientObservers();
            QuantaJavaHooks.unregisterDocumentIcons();
            com.quanta.core.QuantaDexLoader.teardownDexClass("chat-features.dex",
                "com.quanta.appearance.badge.QuantaBackBadge", "destroyAll");
            com.quanta.core.QuantaDexLoader.teardownDexClass("chat-features.dex",
                "com.quanta.general.recent.QuantaRecentChats", "teardown");
            com.quanta.core.QuantaDexLoader.teardownDexClass("chat-features.dex",
                "com.quanta.general.account.QuantaAccountSwitcher", "reset");
            com.quanta.core.QuantaDexLoader.teardownDexClass("chat-features.dex",
                "com.quanta.chats.confirmation.QuantaConfirmation", "teardown");
            com.quanta.core.QuantaDexLoader.teardownDexClass("chat-features.dex",
                "com.quanta.chats.sleeptimer.QuantaSleepTimer", "cancelTimer");
            com.quanta.core.QuantaDexLoader.teardownDexClass("settings.dex",
                "com.quanta.others.QuantaPresets", "teardown");
            com.quanta.core.QuantaDexLoader.teardownDexClass("settings.dex",
                "com.quanta.settings.QuantaSettingsHeader", "teardown");
            com.quanta.core.QuantaDexLoader.teardownDexClass("settings.dex",
                "com.quanta.settings.QuantaNativeSettings", "teardown");
            com.quanta.core.QuantaDexLoader.teardownDexClass("settings.dex",
                "com.quanta.settings.QuantaUpdateSheet", "clear");
            com.quanta.core.QuantaClient.clearPermScanListeners();
            com.quanta.core.QuantaDexLoader.teardownDexClass("extras.dex",
                "com.quanta.others.QuantaBackup", "clear");
            com.quanta.core.QuantaDexLoader.teardownDexClass("plugins.dex",
                "com.quanta.others.plugins.QuantaPluginList", "teardown");
            com.quanta.core.QuantaDexLoader.teardownDexClass("menu.dex",
                "com.quanta.chats.menu.QuantaMenuRegistry", "clear");
            com.quanta.core.QuantaDexLoader.teardownDexClass("extras.dex",
                "com.quanta.others.QuantaCloud", "teardown");
            com.quanta.core.QuantaDexLoader.teardownDexClass("plugins.dex",
                "com.quanta.others.plugins.QuantaCloudBackup", "teardown");
            com.quanta.core.QuantaDexLoader.teardownDexClass("folders.dex",
                "com.quanta.appearance.folders.ShareFolders", "teardown");
            com.quanta.core.QuantaDexLoader.teardownDexClass("permissions.dex",
                "com.quanta.permissions.QuantaPermissionsScan", "teardown");
            com.quanta.core.QuantaDexLoader.teardownDexClass("permissions.dex",
                "com.quanta.permissions.QuantaPermissionsV2", "teardown");
            com.quanta.core.QuantaDexLoader.teardownDexClass("previews.dex",
                "com.quanta.preview.QuantaPreviewSendButton", "teardown");
            com.quanta.core.QuantaDexLoader.teardownDexClass("previews.dex",
                "com.quanta.preview.QuantaPreviewLock", "teardown");
            com.quanta.core.QuantaDexLoader.teardownDexClass("plugins.dex",
                "com.quanta.others.plugins.QuantaPills", "clear");
            com.quanta.core.QuantaDexLoader.teardownDexClass("bookmarks-privacy.dex",
                "com.quanta.chats.bookmarks.QuantaBookmarksHelper", "clearCache");
            com.quanta.core.QuantaDexLoader.teardownDexClass("gates.dex",
                "com.quanta.permissions.gates.QuantaGates", "teardown");
            int count = QuantaJavaHooks.unhookAll();
            fullApplyDone = false;
            priorityApplyDone = false;
            reconciledGroups.clear();
            installedGroups.clear();
            conditionalStates.clear();
            registerMethods.clear();
            gatesClass = null;
            com.quanta.core.QuantaDexLoader.teardownDexClass("runtime.dex",
                "com.quanta.appearance.QuantaHiddenFolders", "teardown");
            com.quanta.core.QuantaLog.i("QuantaHookSetup",
                "[hooks] teardown unhooked=" + count);
        }
    }

    private static volatile int marqueeGen;

    public static void marqueeSettings(Object page, int kind) {
        boolean changed = QuantaJavaHooks.setMarqueeSettings(page, kind);
        if (kind == 0 && !changed) return;
        final int gen = ++marqueeGen;
        if (kind != 0) {
            reconcileMarquee(gen);
            return;
        }
        boolean posted = com.quanta.core.QuantaClient.postDelayed(new Runnable() {
            @Override public void run() {
                if (gen != marqueeGen
                        || QuantaJavaHooks.marqueeSettingsOpen()) return;
                com.quanta.core.QuantaClient.newThread(new Runnable() {
                    @Override public void run() {
                        try {
                            if (gen == marqueeGen
                                    && !QuantaJavaHooks.marqueeSettingsOpen()) {
                                com.quanta.core.QuantaLog.i("QuantaHookSetup",
                                    "[marquee] deferred unhook run gen=" + gen);
                                reconcileMarquee(gen);
                            }
                        } catch (Throwable t) {
                            com.quanta.core.QuantaLog.e("QuantaHookSetup",
                                "[marquee] deferred unhook failed gen=" + gen, t);
                        }
                    }
                }, "quanta-marquee-unhook").start();
            }
        }, 600);
        com.quanta.core.QuantaLog.i("QuantaHookSetup",
            "[marquee] unhook deferred gen=" + gen + " posted=" + posted);
        if (!posted) reconcileMarquee(gen);
    }

    private static void reconcileMarquee(int gen) {
        synchronized (reconcileLock) {
            if (gen != marqueeGen) return;
            for (String name : new String[]{"registerRowMarquee",
                    "registerCollapseArrowClamp", "registerTitleWidthClamp"}) {
                reconcileGroupLocked(name);
            }
        }
    }

    public static boolean applyAll(String iconBase64, String chevronBase64) {
        final int gen;
        final int clientGen = com.quanta.core.QuantaClient.lifecycleGeneration();
        synchronized (reconcileLock) {
            if (com.quanta.core.QuantaClient.closed) {
                com.quanta.core.QuantaLog.i("QuantaHookSetup",
                    "[hooks] applyAll stale skipped client closed");
                return false;
            }
            closed = false;
            gen = generation;
        }
        QuantaBackBadge.setChevronSvg(chevronBase64);
        QuantaJavaHooks.initPerfLog();
        boolean ok = true;
        try {
            if (iconBase64 != null) {
                if (!QuantaJavaHooks.registerNativeSettings(iconBase64)) {
                    ok = false;
                }
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaHookSetup", "registerNativeSettings failed", t);
            ok = false;
        }
        if (!priorityApplyDone) {
            long startMs = System.currentTimeMillis();
            int groups = 0;
            boolean complete = true;
            for (String name : REGISTER_HOOKS.keySet()) {
                if (!applyCurrent(gen, clientGen)) {
                    ok = false;
                    complete = false;
                    break;
                }
                if (!PRIORITY_GROUPS.contains(name)
                        || conditionalGroup(name)) {
                    continue;
                }
                synchronized (reconcileLock) {
                    if (reconciledGroups.contains(name)) {
                        continue;
                    }
                    groups++;
                    if (!reconcileGroupLocked(name)) {
                        ok = false;
                    }
                }
            }
            synchronized (reconcileLock) {
                if (complete && applyCurrent(gen, clientGen)) {
                    priorityApplyDone = true;
                } else {
                    com.quanta.core.QuantaLog.i("QuantaHookSetup",
                        "[hooks] applyPriority incomplete, done flag kept false gen=" + gen);
                }
            }
            com.quanta.core.QuantaLog.i("QuantaHookSetup", "[startup] applyPriority groups="
                + groups + " " + (System.currentTimeMillis() - startMs) + "ms");
        }
        reconcileConditional("registerHiddenFolders");
        reconcileConditional("registerRecordConfirm");
        if (!applyCurrent(gen, clientGen)) return false;
        try {
            QuantaJavaHooks.attachFabListenerToStack();
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaHookSetup", "attachFabListenerToStack failed", ignored);
        }
        return ok;
    }

    public static boolean applyRest() {
        final int gen = generation;
        final int clientGen = com.quanta.core.QuantaClient.lifecycleGeneration();
        if (!applyCurrent(gen, clientGen) || fullApplyDone) {
            com.quanta.core.QuantaLog.i("QuantaHookSetup",
                "[hooks] applyRest skipped closed=" + closed + " full=" + fullApplyDone);
            return false;
        }
        long startMs = System.currentTimeMillis();
        boolean ok = true;
        boolean complete = true;
        int groups = 0;
        for (String name : REGISTER_HOOKS.keySet()) {
            if (!applyCurrent(gen, clientGen)) {
                ok = false;
                complete = false;
                break;
            }
            synchronized (reconcileLock) {
                if (reconciledGroups.contains(name)
                        || conditionalGroup(name)) {
                    continue;
                }
                groups++;
                if (!reconcileGroupLocked(name)) {
                    ok = false;
                }
            }
        }
        reconcileConditional("registerHiddenFolders");
        reconcileConditional("registerRecordConfirm");
        synchronized (reconcileLock) {
            if (complete && applyCurrent(gen, clientGen)) {
                fullApplyDone = true;
            } else {
                com.quanta.core.QuantaLog.i("QuantaHookSetup",
                    "[hooks] applyRest incomplete, done flag kept false gen=" + gen);
            }
        }
        com.quanta.core.QuantaLog.i("QuantaHookSetup", "[startup] applyRest groups="
            + groups + " " + (System.currentTimeMillis() - startMs) + "ms");
        return ok;
    }

    public static boolean applyForKey(String key) {
        if (key == null || closed || com.quanta.core.QuantaClient.closed
                || !priorityApplyDone) {
            com.quanta.core.QuantaLog.i("QuantaHookSetup",
                "[hooks] applyForKey skipped key=" + key + " closed=" + closed);
            return false;
        }
        if ("hide_bot_open".equals(key)) {
            reconcileGroup("registerDialogCell");
            QuantaJavaHooks.refreshBotOpenCells();
            return true;
        }
        String[] names = KEY_HOOKS.get(key);
        if (names == null) {
            return false;
        }
        for (String name : names) {
            if (conditionalGroup(name)) {
                reconcileConditional(name);
            } else {
                reconcileGroup(name);
            }
        }
        if ("enable_forward_button_modes".equals(key)
                || "forward_sheet_behaviour".equals(key)) {
            QuantaJavaHooks.refreshForwardButtonState(key);
        }
        return true;
    }

    public static void applyToggle(String key) {
        if (closed || com.quanta.core.QuantaClient.closed) {
            com.quanta.core.QuantaLog.i("QuantaHookSetup",
                "[hooks] applyToggle stale skipped key=" + key);
            return;
        }
        if ("hide_bot_open".equals(key)) {
            reconcileGroup("registerDialogCell");
            QuantaJavaHooks.refreshBotOpenCells();
            return;
        }
        if (key != null && key.startsWith("hook_disabled_")) {
            applyHookToggle(key.substring("hook_disabled_".length()));
            return;
        }
        applyForKey(key);
    }

    private static void applyHookToggle(String rawHookName) {
        if (closed || com.quanta.core.QuantaClient.closed) {
            com.quanta.core.QuantaLog.i("QuantaHookSetup",
                "[hooks] hook toggle stale skipped hook=" + rawHookName);
            return;
        }
        String hookName = QuantaJavaHooks.hookAlias(rawHookName);
        boolean disabled = QuantaJavaHooks.hookDisabled(hookName);
        String[] groups = groupsForHook(hookName);
        if (disabled) {
            if (groups.length > 0) {
                QuantaJavaHooks.unhook(hookName);
                for (String group : groups) {
                    if (groupDisabled(group)) {
                        setMenuItemsEnabled(group, false);
                    }
                }
            }
        } else {
            for (String group : groups) {
                reconcileGroup(group);
            }
        }
        applyGateHookToggle(hookName, disabled);
    }

    private static String[] groupsForHook(String hookName) {
        ArrayList<String> groups = new ArrayList<String>();
        for (Map.Entry<String, String[]> entry : REGISTER_HOOKS.entrySet()) {
            for (String hook : entry.getValue()) {
                if (hook.equals(hookName)) {
                    groups.add(entry.getKey());
                    break;
                }
            }
        }
        return groups.toArray(new String[0]);
    }

    private static boolean groupDisabled(String group) {
        String[] hooks = REGISTER_HOOKS.get(group);
        if (hooks == null) {
            return true;
        }
        for (String hook : hooks) {
            if (!QuantaJavaHooks.hookDisabled(hook)) {
                return false;
            }
        }
        return true;
    }

    private static void applyGateHookToggle(String hookName, boolean disabled) {
        if (closed || com.quanta.core.QuantaClient.closed) return;
        try {
            if (!com.quanta.core.QuantaDexLoader.hasLoadedClass("gates.dex",
                    "com.quanta.permissions.gates.QuantaGates")) {
                return;
            }
            if (gatesClass == null) {
                gatesClass = com.quanta.core.QuantaDexLoader.loadClass("gates.dex",
                    "com.quanta.permissions.gates.QuantaGates", QuantaHookSetup.class.getClassLoader());
            }
            gatesClass.getMethod("applyHookToggle", String.class, boolean.class)
                .invoke(null, hookName, Boolean.valueOf(disabled));
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaHookSetup", "gate hook toggle failed " + hookName, t);
        }
    }

    private static boolean invokeRegister(String name) {
        try {
            Method method = registerMethods.get(name);
            if (method == null) {
                method = QuantaJavaHooks.class.getMethod(name);
                registerMethods.put(name, method);
            }
            Object result = method.invoke(null);
            return result instanceof Boolean && (Boolean) result;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaHookSetup", "register failed " + name, t);
            return false;
        }
    }
}
