import weakref
from base_plugin import hook_filters, HookFilter
from hook_utils import find_class, get_private_field
from elyx import OnClickListener
import store as settings
from core.qlog import d, i, e
from core.dexloader import loadClass
from tweaks.hooksChats import ActivityCleanupHook
from tweaks.hooksBackup import FileImportHook, InstallPromptHook
from tweaks.hookRecentChats import RecentChatHooks
from tweaks.hookFolders import FolderHooks
from tweaks.hookBookmarks import BookmarkHooks
from tweaks.hookPrivacy import PrivacyHooks
from tweaks.hookConfirm import ConfirmHooks
from tweaks.hookMedia import MediaHooks
from tweaks.hookDialogs import DialogHooks
from tweaks.hookMisc import MiscHooks


fullApplyDone = False

class HookSetup(RecentChatHooks, FolderHooks, BookmarkHooks, PrivacyHooks, ConfirmHooks, MediaHooks, DialogHooks, MiscHooks):
    HOOK_REF_ATTRS = (
        "hook_dialogs_ref",
        "hook_dialogs_destroy_ref",
        "hook_dialog_cell_ref",
        "hook_swipe_prevention_ref",
        "hook_star_reaction_menu_ref",
        "hook_star_reaction_visible_list_ref",
        "hook_star_reaction_gradient_ref",
        "hook_star_reaction_layout_draw_ref",
        "hook_link_confirmation_ref",
        "hook_article_viewer_ref",
        "hook_article_viewer_share_ref",
        "hook_webapp_swipe_prevention_ref",
        "hook_download_manager_ref",
        "hook_phone_number_ref",
        "hook_update_bot_button_ref",
        "hook_settings_header_ref",
        "hook_reset_cloud_ref",
        "hook_voice_message_control_ref",
        "hook_voice_message_time_display_ref",
        "hook_video_message_control_ref",
        "hook_forward_confirmation_ref",
        "unhookSetCommand",
        "hook_record_stop_confirm_ref",
        "unifiedChatActivityCreateViewRef",
        "hook_send_typing_refs",
        "hook_gif_spoiler_ref",
        "hook_gif_dismiss_ref",
        "hook_gif_menu_java_ref",
        "hook_gif_spoiler_params_ref",
        "hook_process_external_url_ref",
        "hook_fill_action_mode_menu_ref",
        "hook_perform_menu_action_ref",
        "hook_drawer_icon_ref",

        "hook_call_buttons_ref",
        "hook_group_voice_chat_icon_ref",
        "hook_message_preview_view_ref",
        "hook_browser_open_url_ref",
        "hook_disable_auto_web_login_ref",
        "hook_non_clickable_dispatch_ref",
        "hook_non_clickable_present_ref",
        "hook_non_clickable_present_ref2",
        "hook_birthday_alert_ref",
        "hook_sender_select_popup_ref",
        "hook_set_default_send_as_ref",
        "hook_share_sheet_folders_ref",
        "hook_disable_topic_swipe_ref",
        "contact_status_update_rows_hook",
        "contact_status_get_item_view_type_hook",
        "contact_status_bind_view_holder_hook",
        "row_marquee_bind_ref",
        "collapse_arrow_clamp_ref",
        "safe_mode_hook_ref",
        "hook_search_by_user_id_ref",
        "hookChatActivityCleanupRef",
        "hookBackupImportRef",
        "hook_install_prompt_ref",
        "hook_open_forward_ref",
        "hook_sleep_timer_menu_ref",
        "hook_sleep_timer_show_ref",
        "hook_no_quote_pause_ref",
        "hookChatActionBarClickRef",
        "delete_with_duration_fillitems_ref",
        "delete_with_duration_onclick_ref",
        "hook_select_all_media_ref",
        "hook_select_all_menu_ref",
        "hook_select_all_click_ref",
        "hook_always_visible_schedule_button_ref",
        "hook_remove_https_from_links_ref",
        "hook_sleep_timer_ref",
        "hook_sleep_timer_click_ref",
        "hook_adaptive_audio_ref",
        "hook_music_speed_control_ref",
        "hook_custom_saved_messages_ref",
        "hook_custom_saved_bulletin_ref",
        "hook_custom_saved_undo_ref",
        "hook_disable_emoji_suggestions_ref",
        "hook_emoji_suggestions_extra_refs",
        "hook_join_request_direct_profile_ref",
        "create_view_hook_ref",
        "destroy_hook_ref",
        "resume_hook_ref",

        "hook_check_send_button_ref",
        "hook_unread_count_ref",
        "hook_play_sound_ref",
        "hook_soundpool_load_ref",
        "hook_search_links_ref",
        "hook_enter_view_constructor_ref",
        "hook_send_message_params_ref",
        "hook_reactions_container_ref",
        "hook_unify_username_behavior_process_click_ref",
        "hook_unify_username_behavior_bind_ref",
        "hook_edit_file_name_ref",
        "hook_send_comments_after_forward_ref",
        "hook_before_message_send_ref",
        "hook_fwd_after_ref",
        "unifiedSendMessageRef",
        "hook_fwd_list_ref",
        "hook_fwd_list2_ref",
        "hook_forward_complete_ref",
        "hook_share_alert_open_forward_ref",
        "hook_share_alert_process_option_ref",
        "hook_hide_via_bot_ref",
        "hookRemoveFromFoldersRef",
        "hook_bookmark_action_bar_ref",
        "hookCustomPrivacyRef",
        "hookDeeplinkRef",
        "hook_flags_account_switch_ref",

        "hook_account_switcher_update_send_as_ref",
        "hook_account_switcher_set_default_send_as_ref",

        "hookRecentChatsPopupLongclickRef",
        "hookRecentChatsMenuInjectRef",
        "hookRecentChatsFragmentActivityResumeRefs",

        "hookExpandedQuotesRef",
        "hook_forward_button_refs",

        "lifecycle_hook_resume",
        "lifecycle_hook_pause",
    )

    def cleanupActivity(self, activityId):
        try:
            setsToCheck = [
                '_goto_items_added',
                'hooked_activities',
                '_no_quote_buttons_created',
                'selectAllAddedModes',
                'chatActionBarHookedActivities',
            ]
            for setName in setsToCheck:
                if hasattr(self, setName):
                    s = getattr(self, setName)
                    if s and activityId in s:
                        s.discard(activityId)
            dictsToCheck = [
                '_no_quote_button_cache',
            ]
            for dictName in dictsToCheck:
                if hasattr(self, dictName):
                    dd = getattr(self, dictName)
                    if dd and activityId in dd:
                        del dd[activityId]
        except Exception as ex:
            e(f"Error in cleanupActivity: {ex}")


    def resolveClass(self, className: str):
        cached = self.classCache.get(className)
        if cached is not None:
            return cached
        cls = find_class(className)
        if cls is not None:
            self.classCache[className] = cls
        return cls

    def dexClass(self, dex, fqcn):
        ChatActivityClass = self.resolveClass("org.telegram.ui.ChatActivity")
        if not ChatActivityClass:
            return None
        appLoader = ChatActivityClass.getClass().getClassLoader()
        return loadClass(dex, fqcn, appLoader)

    def accountSwitcherClass(self):
        try:
            return self.dexClass("classes5.dex", "com.quanta.account.QuantaAccountSwitcher")
        except:
            return None

    def recentChatsClass(self):
        try:
            return self.dexClass("classes6.dex", "com.quanta.recent.QuantaRecentChats")
        except Exception as ex:
            e(f"recent_chats: load failed: {ex}")
            return None

    def backBadgeClass(self):
        try:
            return self.dexClass("classes12.dex", "com.quanta.badge.QuantaBackBadge")
        except Exception as ex:
            e(f"back_badge: load failed: {ex}")
            return None

    def settingsHeaderClass(self):
        try:
            return self.dexClass("classes13.dex", "com.quanta.settings.QuantaSettingsHeader")
        except Exception as ex:
            e(f"settings_header: load failed: {ex}")
            return None

    def previewLockClass(self):
        try:
            return self.dexClass("classes6.dex", "com.quanta.preview.QuantaPreviewLock")
        except Exception:
            return None

    def editFileNameClass(self):
        try:
            return self.dexClass("classes7.dex", "com.quanta.sendpreview.QuantaEditFileName")
        except Exception:
            return None

    def sleepTimerClass(self):
        try:
            return self.dexClass("classes8.dex", "com.quanta.sleeptimer.QuantaSleepTimer")
        except Exception:
            return None

    def confirmationClass(self):
        try:
            return self.dexClass("classes9.dex", "com.quanta.confirmation.QuantaConfirmation")
        except Exception:
            return None

    def declaredMethod(self, clazz, methodName: str, *signatureClasses):
        try:
            sig = tuple(c.getName() if hasattr(c, 'getName') else str(c) for c in signatureClasses)
            key = (clazz.getName(), methodName, sig)
        except Exception:
            key = None
        if key is not None:
            cached = self.methodCache.get(key)
            if cached is not None:
                return cached
        try:
            m = clazz.getDeclaredMethod(methodName, *signatureClasses)
            m.setAccessible(True)
            if key is not None:
                self.methodCache[key] = m
            return m
        except Exception:
            return None

    def findMethodsByName(self, clazz, methodName: str):
        found = []
        try:
            current = clazz
            while current is not None:
                try:
                    for m in current.getDeclaredMethods():
                        if m.getName() == methodName:
                            found.append(m)
                    if found:
                        break
                except Exception:
                    pass
                try:
                    current = current.getSuperclass()
                except Exception:
                    break
        except Exception:
            pass
        return found

    def findMethodByCount(self, clazz, methodName: str, argCount: int):
        try:
            key = (clazz.getName(), methodName, ("count", argCount))
        except Exception:
            key = None
        if key is not None:
            cached = self.methodCache.get(key)
            if cached is not None:
                return cached
        for m in self.findMethodsByName(clazz, methodName):
            try:
                if len(m.getParameterTypes()) == argCount:
                    m.setAccessible(True)
                    if key is not None:
                        self.methodCache[key] = m
                    return m
            except Exception:
                pass
        return None

    def hookByName(self, className, methodName, hookObj, refAttr, argCount, priority=None):
        cls = self.resolveClass(className)
        if cls is None:
            return False
        method = self.findMethodByCount(cls.getClass(), methodName, argCount)
        if method is None:
            return False
        if getattr(self, refAttr, None):
            self._markSeen(refAttr)
            try:
                self.recordHookInstall(self.methodLabel(method), True)
            except Exception:
                pass
            return True
        if priority is None:
            setattr(self, refAttr, self.trackHook(self.hook_method(method, hookObj)))
        else:
            setattr(self, refAttr, self.trackHook(self.hook_method(method, hookObj, priority=priority)))
        self._markSeen(refAttr)
        return True

    def hookDeclared(self, className, methodName, hookObj, refAttr, *signatureClasses):
        cls = self.resolveClass(className)
        if cls is None:
            return False
        method = self.declaredMethod(cls.getClass(), methodName, *signatureClasses)
        if method is None:
            return False
        if getattr(self, refAttr, None):
            self._markSeen(refAttr)
            try:
                self.recordHookInstall(self.methodLabel(method), True)
            except Exception:
                pass
            return True
        setattr(self, refAttr, self.trackHook(self.hook_method(method, hookObj)))
        self._markSeen(refAttr)
        return True

    def _markSeen(self, refAttr):
        seen = getattr(self, "_applySeenRefs", None)
        if seen is not None:
            seen.add(refAttr)

    def _hookGuard(self, *refAttrs):
        seen = getattr(self, "_applySeenRefs", None)
        installed = True
        for refAttr in refAttrs:
            if getattr(self, refAttr, None):
                if seen is not None:
                    seen.add(refAttr)
            else:
                installed = False
        if installed and seen is not None:
            for refAttr in refAttrs:
                try:
                    self.recordHookInstall(refAttr, True)
                except Exception:
                    pass
        return installed

    def _unhookRef(self, refAttr):
        ref = getattr(self, refAttr, None)
        if ref:
            if isinstance(ref, list):
                for r in ref:
                    if r:
                        self.unhook_method(r)
            else:
                self.unhook_method(ref)
            setattr(self, refAttr, None)

    def _sweepStaleHooks(self, installedBefore):
        seen = getattr(self, "_applySeenRefs", None) or set()
        swept = set()
        for refAttr in installedBefore - seen:
            try:
                self._unhookRef(refAttr)
                swept.add(refAttr)
            except Exception as ex:
                e(f"[hook_setup] HookSetup._sweepStaleHooks: unhook failed for {refAttr}: {ex}")
        if "hook_forward_button_refs" in swept and hasattr(self, 'fwdbtnHooked'):
            self.fwdbtnHooked = False
        if ("hook_disable_emoji_suggestions_ref" in swept or "hook_emoji_suggestions_extra_refs" in swept) and hasattr(self, 'emojiSuggestionsHooked'):
            self.emojiSuggestionsHooked = False

    def hookChatCleanup(self):
        try:
            if self._hookGuard("hookChatActivityCleanupRef"):
                return
            self.hookByName("org.telegram.ui.ChatActivity", "onFragmentDestroy", ActivityCleanupHook(self, "after"), "hookChatActivityCleanupRef", argCount=0)
        except Exception as ex:
            e(f"[hook_setup] HookSetup.hookChatCleanup failed: {ex}")
            pass

    def hookInstallPrompt(self):
        try:
            if self._hookGuard("hook_install_prompt_ref"):
                return
            from java import jclass
            baseFragment = jclass("org.telegram.ui.ActionBar.BaseFragment").getClass()
            messageObject = jclass("org.telegram.messenger.MessageObject").getClass()
            stringCls = jclass("java.lang.String").getClass()
            sig = (baseFragment, messageObject, stringCls)
            method = self.declaredMethod(self.resolveClass("com.exteragram.messenger.plugins.PluginsController").getClass(), "showInstallDialog", *sig)
            if method is None:
                return
            if not self.hookDeclared("com.exteragram.messenger.plugins.PluginsController", "showInstallDialog", InstallPromptHook(self, method), "hook_install_prompt_ref", *sig):
                return
            d("hook_setup: install prompt hook installed")
        except Exception as ex:
            e(f"hook_setup: failed to install install prompt hook: {ex}")

    def hookBackupImport(self):
        try:
            if self._hookGuard("hookBackupImportRef"):
                return
            if not self.hookByName("org.telegram.messenger.AndroidUtilities", "openForView", FileImportHook(self), "hookBackupImportRef", argCount=4):
                return
            d("hook_setup: backup import hook installed")
        except Exception as ex:
            e(f"hook_setup: failed to install backup import hook: {ex}")

    def gated(self, key, default=False):
        try:
            from core.flags import recordKey, enabled
            recordKey(key)
            return bool(settings.get(key, default)) and enabled(key)
        except Exception as ex:
            e(f"[hook_setup] HookSetup.gated failed: {ex}")
            return bool(settings.get(key, default))

    def serverEnabled(self, key):
        try:
            from core.flags import enabled
            return enabled(key)
        except Exception as ex:
            e(f"[hook_setup] HookSetup.serverEnabled failed: {ex}")
            return True

    KEY_HOOKS = {
        "hide_bot_open": ("hookDialogs", "hookDialogCell"),
        "fab_action_selector": ("hookDialogs", "hookDialogCell"),
        "prevent_swipe_while_editing": ("hookSwipeGuard",),
        "prevent_swipe_while_typing": ("hookSwipeGuard",),
        "disable_article_viewer_swipe": ("hookArticleViewer",),
        "prevent_webapp_swipe_down": ("hookWebAppSwipe",),
        "always_show_download_manager": ("hookDownloads",),
        "hide_phone_number": ("hookHidePhone",),
        "enable_goto_message": ("hookGotoMessage",),
        "enable_delete_with_duration": ("hookDeleteDuration",),
        "dont_auto_play_enabled": ("hookVoiceControl", "hookVideoControl"),
        "dont_auto_play_next_voice": ("hookVoiceControl",),
        "dont_auto_play_next_video": ("hookVideoControl",),
        "unread_badge_on_back_button": ("hookUnreadBadge",),
        "hide_bot_button": ("hookBotButton",),
        "confirm_forward": ("hookForwardConfirm",),
        "confirm_join_chat": ("hookJoinConfirm",),
        "confirm_voice": ("hookRecordConfirm",),
        "typing_instead_sticker": ("hookSendTyping",),
        "hide_birthday_alert": ("hookBirthdayAlert",),
        "disable_auto_web_login": ("hookAutoLogin",),
        "enable_gif_spoiler": ("hookGifMenu",),
        "confirm_external_links": ("hookExternalUrl",),
        "enable_message_preview_enhancement": ("hookMessagePreview",),
        "enable_sender_select_enhancement": ("hookSenderPopup",),
        "enable_share_sheet_folders": ("hookShareFolders",),
        "enable_non_clickable_preview": ("hookNonClickablePreview",),
        "disable_topics_swipe": ("hookTopicSwipe",),
        "enable_contact_status_in_profile": ("hookMutualContact",),
        "enable_unify_username_behavior": ("hookUnifyUsername",),
        "enable_search_by_user_id": ("hookUserSearch",),
        "recent_chats_fragment": ("hookRecentChats",),
        "enable_select_all_media": ("hookSelectAllMedia",),
        "enable_select_all_dialogs": ("hookSelectAllDialogs",),
        "always_visible_schedule_button": ("hookScheduleButton",),
        "enable_sleep_timer": ("hookSleepTimer",),
        "enable_adaptive_audio_length": ("hookAdaptiveAudio",),
        "enable_music_speed_control": ("hookMusicSpeed",),
        "enable_custom_saved_messages": ("hookSavedChat",),
        "disable_emoji_suggestions": ("hookEmojiSuggestions",),
        "remove_https_from_links": ("hookRemoveHttps",),
        "enable_join_request_direct_profile": ("hookJoinProfile",),
        "disable_link_preview": ("hookLinkPreview",),
        "enable_edit_file_name": ("hookEditFileName",),
        "send_comments_after_forward": ("hookForwardComments",),
        "hide_via_bot": ("hookHideViaBot",),
        "remove_from_folders_on_leave": ("hookLeaveFolders",),
        "expand_collapsed_quotes": ("hookExpandedQuotes",),
        "enable_forward_button_modes": ("hookForwardButton",),
        "custom_privacy": ("hookCustomPrivacy",),
        "enable_account_switcher": ("hookAccountSwitcher",),
        "confirm_deeplinks": (),
        "enable_remove_from_feed": ("hookFeedRemove",),
        "enable_reply_private_chat": ("hookReplyPrivate",),
        "enable_no_quote_forward": ("hookNoQuote",),
        "enable_bookmark_chat": ("hookBookmarks",),
    }

    def applyHooks(self):
        global fullApplyDone
        lock = getattr(self, "applyHooksLock", None)
        if lock is None:
            import threading
            lock = threading.RLock()
            self.applyHooksLock = lock
        with lock:
            key = settings.lastChangedKey
            settings.lastChangedKey = None
            hooks = self.KEY_HOOKS.get(key) if key else None
            if hooks is not None and fullApplyDone and self.gated(key, False):
                self._applySeenRefs = set()
                for name in hooks:
                    getattr(self, name)()
                self._applySeenRefs = None
                return
            self.applyHooksBody()
            fullApplyDone = True

    def applyHooksBody(self):
        d(f"applyHooks: enable_contact_status_in_profile={settings.get('enable_contact_status_in_profile', False)}")
        installedBefore = {name for name in self.HOOK_REF_ATTRS if getattr(self, name, None)}
        self._applySeenRefs = set()
        self.hookInstallResults = {}
        self.hookChatCleanup()
        self.hookBackupImport()
        self.hookInstallPrompt()
        self.hookRowMarquee()
        self.hookCollapseArrowClamp()
        self.hookArticleViewerShare()
        try:
            if (self.gated("hide_bot_open", False) or
                self.gated("fab_action_selector", 0)):
                self.hookDialogs()
                if self.gated("hide_bot_open", False):
                    self.hookDialogCell()
            from tweaks.hooksChats import swipePreventionEnabled
            swipePreventionEnabled.set(self.gated("prevent_swipe_while_editing", False) or self.gated("prevent_swipe_while_typing", False))
            if self.gated("prevent_swipe_while_editing", False) or self.gated("prevent_swipe_while_typing", False):
                self.hookSwipeGuard()
            if self.gated("disable_article_viewer_swipe", False):
                self.hookArticleViewer()
            if self.gated("prevent_webapp_swipe_down", False):
                self.hookWebAppSwipe()
            hideStar = self.gated("hide_star_reaction", False)
            hideMenuSetting = self.gated("star_reaction_hide_menu", False)
            hideCellsSetting = self.gated("star_reaction_hide_cells", False)
            if not hideStar and (hideMenuSetting or hideCellsSetting):
                hideStar = True
                settings.set("hide_star_reaction", True, reload_settings=False)
            from tweaks.hooksMessages import hideStarGradientEnabled
            hideStarGradientEnabled.set(hideStar and settings.get("star_reaction_hide_location", 0) in (0, 2))
            if hideStar:
                hideMenu = hideMenuSetting
                hideCells = hideCellsSetting

                if hideMenu:
                    self.hookStarMenu()

                if hideCells:
                    self.hookStarLayout()
            else:
                self.removeStarHooks()
            if self.gated("always_show_download_manager", False):
                self.hookDownloads()
            if self.gated("hide_phone_number", False):
                self.hookHidePhone()
            if self.gated("enable_goto_message", False):
                self.hookGotoMessage()
            if self.gated("enable_delete_with_duration", False):
                self.hookDeleteDuration()
            if self.gated("dont_auto_play_enabled", False):
                if self.gated("dont_auto_play_next_voice", False):
                    self.hookVoiceControl()
                if self.gated("dont_auto_play_next_video", False):
                    self.hookVideoControl()
            if self.gated("unread_badge_on_back_button", False):
                self.hookUnreadBadge()
            if self.gated("hide_bot_button", False):
                self.hookBotButton()
            if self.gated("confirm_forward", True):
                self.hookForwardConfirm()
            if self.gated("confirm_join_chat", False):
                self.hookJoinConfirm()
            if any(self.gated(k, False) for k in ("confirm_stickers", "confirm_voice", "confirm_round_video", "confirm_video_file", "confirm_photo", "confirm_document", "confirm_gif", "confirm_commands")):
                self.setupConfirmHooks()
            if self.gated("confirm_voice", False):
                self.hookRecordConfirm()
            if self.gated("typing_instead_sticker", False):
                self.hookSendTyping()

            if self.gated("hide_birthday_alert", False):
                self.hookBirthdayAlert()

            if self.gated("disable_auto_web_login", False):
                self.hookAutoLogin()

            if self.gated("enable_gif_spoiler", False):
                self.hookGifMenu()

            if self.gated("confirm_external_links", False):
                self.hookExternalUrl()

            if self.gated("enable_message_preview_enhancement", False):
                self.hookMessagePreview()

            if self.gated("enable_sender_select_enhancement", False):
                self.hookSenderPopup()

            if self.gated("enable_share_sheet_folders", False):
                self.hookShareFolders()

            if self.gated("enable_non_clickable_preview", False):
                self.hookNonClickablePreview()

            if self.gated("disable_topics_swipe", False):
                self.hookTopicSwipe()


            if self.gated("enable_contact_status_in_profile", False):
                self.hookMutualContact()

            if self.gated("enable_unify_username_behavior", False):
                self.hookUnifyUsername()


            if self.gated("enable_search_by_user_id", False):
                self.hookUserSearch()

            if self.gated("recent_chats_fragment", False):
                self.hookRecentChats()

            if self.gated("enable_select_all_media", False):
                self.hookSelectAllMedia()
            if self.gated("enable_select_all_dialogs", False):
                self.hookSelectAllDialogs()

            if self.gated("always_visible_schedule_button", False):
                self.hookScheduleButton()

            if self.gated("enable_sleep_timer", False):
                self.hookSleepTimer()

            if self.gated("enable_adaptive_audio_length", False):
                self.hookAdaptiveAudio()

            if self.gated("enable_music_speed_control", False):
                self.hookMusicSpeed()

            if self.gated("enable_custom_saved_messages", False):
                self.hookSavedChat()

            if self.gated("disable_emoji_suggestions", False):
                self.hookEmojiSuggestions()


            if self.gated("remove_https_from_links", False):
                self.hookRemoveHttps()

            if self.gated("enable_join_request_direct_profile", False):
                self.hookJoinProfile()

            if settings.get("notification_sound", 1) != 1 or settings.get("in_chat_vibration", 0) != 0:
                self.ensureIosSound()
                self.hookChatSound()
                if settings.get("notification_sound", 1) == 2:
                    self.hookSoundLoad()

            if self.gated("disable_link_preview", False):
                self.hookLinkPreview()

            if settings.get("pinned_reactions_enabled_chats", "true") == "true" or settings.get("pinned_reactions_enabled_channels", "true") == "true":
                self.hookPinnedReactions()

            if self.gated("enable_edit_file_name", False):
                self.hookEditFileName()

            from core.qlog import i as logD
            scf = settings.get("send_comments_after_forward", False)
            logD(f"[fwdcomment] setting send_comments_after_forward={scf}")
            if self.gated("send_comments_after_forward", False):
                self.hookForwardComments()

            if self.gated("hide_via_bot", False):
                self.hookHideViaBot()


            if self.gated("remove_from_folders_on_leave", False):
                self.hookLeaveFolders()

            self.hookBookmarks()
            self.hookReplyPrivate()
            self.hookNoQuote()
            if self.gated("expand_collapsed_quotes", False):
                self.hookExpandedQuotes()
            self.hookFeedRemove()
            if self.gated("enable_forward_button_modes", False) or self.forwardSheetBehaviour() == "classic":
                self.hookForwardButton()
            if self.forwardSheetBehaviour() == "share_alert":
                self.hookShareAlertForward()
            self.hookSettingsHeader()
            self.hookResetCloudButton()

            if self.gated("custom_privacy", False):
                self.hookCustomPrivacy()

            self.hookDeeplink()
            self.hookFlagsAccountSwitch()

            if self.gated("enable_account_switcher", False):
                self.hookAccountSwitcher()



        except Exception as ex:
            e(f"[hook_setup] HookSetup.applyHooks: settings read failed: {ex}")
            pass
        self._sweepStaleHooks(installedBefore)
        self._applySeenRefs = None

    def hookUserSearch(self):
        try:
            class UserSearchHook:
                def __init__(self, plugin):
                    self.pluginRef = weakref.ref(plugin)

                @hook_filters(HookFilter.ArgumentNotNull(0))
                def before_hooked_method(self, param):
                    try:
                        if not hasattr(self, 'pending_user'):
                            self.pending_user = None
                        if not hasattr(self, 'pending_chat'):
                            self.pending_chat = None

                        charSequence = param.args[0]
                        forSearch = param.args[4] if len(param.args) > 4 else False

                        if not forSearch or charSequence is None:
                            self.pending_user = None
                            self.pending_chat = None
                            return

                        if isinstance(charSequence, str):
                            text = charSequence.strip()
                        else:
                            text = str(charSequence).strip()

                        if text.startswith("@"):
                            text = text[1:]

                        if text and text.isdigit() and len(text) <= 20:
                            try:
                                from org.telegram.messenger import UserConfig, MessagesController
                                userId = int(text)
                                currentAccount = UserConfig.selectedAccount
                                user = MessagesController.getInstance(currentAccount).getUser(userId)
                                chat = MessagesController.getInstance(currentAccount).getChat(userId)

                                if chat is None and text.startswith("100") and len(text) > 10:
                                    chatId = int(text[3:])
                                    chat = MessagesController.getInstance(currentAccount).getChat(chatId)

                                if user is not None:
                                    self.pending_user = user
                                elif chat is not None:
                                    self.pending_chat = chat

                            except BaseException as ex:
                                e(f"[hook_setup] HookSetup.UserSearchHook.hookUserSearch.before_hooked_method: user lookup failed: {ex}")
                                pass

                    except BaseException as ex:
                        e(f"[hook_setup] HookSetup.UserSearchHook.hookUserSearch.before_hooked_method: user lookup failed: {ex}")
                        pass

                def after_hooked_method(self, param):
                    try:
                        if self.pending_user is None and self.pending_chat is None:
                            return

                        adapter = param.thisObject

                        try:
                            parentFragmentField = adapter.getClass().getDeclaredField("parentFragment")
                            parentFragmentField.setAccessible(True)
                            chatActivity = parentFragmentField.get(adapter)

                            if chatActivity:
                                plugin = self.pluginRef()
                                if not plugin:
                                    return
                                searchUserMethod = chatActivity.getClass().getDeclaredMethod(
                                    "searchUserMessages",
                                    plugin.resolveClass("org.telegram.tgnet.TLRPC$User"),
                                    plugin.resolveClass("org.telegram.tgnet.TLRPC$Chat")
                                )
                                searchUserMethod.setAccessible(True)

                                if self.pending_user:
                                    searchUserMethod.invoke(chatActivity, self.pending_user, None)
                                elif self.pending_chat:
                                    searchUserMethod.invoke(chatActivity, None, self.pending_chat)

                        except BaseException as ex:
                            e(f"[hook_setup] HookSetup.UserSearchHook.hookUserSearch.after_hooked_method: class resolve failed: {ex}")
                            pass

                        self.pending_user = None
                        self.pending_chat = None

                    except BaseException as ex:
                        e(f"[hook_setup] HookSetup.UserSearchHook.hookUserSearch.after_hooked_method: class resolve failed: {ex}")
                        pass

            self.hookByName("org.telegram.ui.Adapters.MentionsAdapter", "searchUsernameOrHashtag", UserSearchHook(self), "hook_search_by_user_id_ref", argCount=5)

        except BaseException as ex:
            e(f"[hook_setup] HookSetup.hookUserSearch: hook install failed: {ex}")
            pass

    def addSelectAllButton(self, sharedMediaLayout):
        try:
            from org.telegram.ui.ActionBar import ActionBarMenuItem, Theme
            from org.telegram.messenger import AndroidUtilities, R as R_tg
            from android.widget import LinearLayout
            layoutHc = sharedMediaLayout.hashCode()
            if layoutHc in self.selectAllAddedLayouts:
                return
            actionModeLayout = get_private_field(sharedMediaLayout, "actionModeLayout")
            actionModeViews = get_private_field(sharedMediaLayout, "actionModeViews")
            if not actionModeLayout or actionModeViews is None:
                return
            selectAllItem = ActionBarMenuItem(
                actionModeLayout.getContext(), None,
                Theme.getColor(Theme.key_actionBarActionModeDefaultSelector),
                Theme.getColor(Theme.key_actionBarActionModeDefaultIcon), False
            )
            selectAllItem.setIcon(R_tg.drawable.msg_select_between_solar)
            selectAllItem.setContentDescription("Select All")
            selectAllItem.setDuplicateParentStateEnabled(False)
            sml = sharedMediaLayout
            plg = self
            def onSelectAllClick(v):
                try:
                    plg.selectAllMedia(sml)
                except Exception as ex:
                    e(f"[hook_setup] HookSetup.addSelectAllButton.onClick failed: {ex}")
                    pass
            selectAllItem.setClickable(True)
            selectAllItem.setEnabled(True)
            selectAllItem.setOnClickListener(OnClickListener(onSelectAllClick))
            actionModeLayout.addView(selectAllItem, 2, LinearLayout.LayoutParams(AndroidUtilities.dp(54), LinearLayout.LayoutParams.MATCH_PARENT))
            actionModeViews.add(2, selectAllItem)
            self.selectAllAddedLayouts.add(layoutHc)
        except BaseException as ex:
            e(f"[hook_setup] HookSetup.addSelectAllButton: class lookup failed: {ex}")
            pass

    def menuGate(self, settingKey, handleAttr, update):
        try:
            if not self.gated(settingKey, False):
                self.menuUnhook(handleAttr)
                return
            update()
        except BaseException as ex:
            e(f"[hook_setup] HookSetup.menuGate: settings read failed: {ex}")
            pass

    def menuUnhook(self, handleAttr):
        try:
            import quanta.messageMenu as mm
            handle = getattr(self, handleAttr, None)
            if handle:
                try:
                    mm.utilities.unregisterItem(handle)
                except BaseException as ex:
                    e(f"[hook_setup] HookSetup.menuUnhook failed: {ex}")
                    pass
                setattr(self, handleAttr, None)
        except BaseException as ex:
            e(f"[hook_setup] HookSetup.menuUnhook failed: {ex}")
            pass

    def menuRegister(self, handleAttr, **kwargs):
        try:
            if getattr(self, handleAttr, None):
                return
            import quanta.messageMenu as mm
            mm.ensureMenuHooks(self)
            handle = mm.utilities.registerItem(**kwargs)
            setattr(self, handleAttr, handle)
        except BaseException as ex:
            e(f"[hook_setup] HookSetup.menuRegister failed: {ex}")
            pass
