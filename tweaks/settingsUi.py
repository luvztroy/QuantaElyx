from ui.settings import Header, Divider, Text, Custom
from org.telegram.ui.Components import UItem
from ui.bulletin import BulletinHelper
from hook_utils import get_private_field

from core.utils import clearCachedLanguage, getString
from core.qlog import d, i, e
import core.const as const
from tweaks.customSwitch import customSwitch, customSwitchChild
import store as settings

previewMethods = {
    "InputFieldPreview": ("createInputFieldItem", 2),
    "AudioPreview": ("createAudioPreviewItem", 1),
    "ReactionPreview": ("createReactionPreviewItem", 2, "preview_reaction_message"),
}


def applyDividers(items):
    try:
        from org.telegram.ui.Cells import TextCheckCell, TextSettingsCell
        for idx, row in enumerate(items):
            if row is None:
                continue
            cell = getattr(row, "view", None)
            if cell is None:
                continue
            isCheck = isinstance(cell, TextCheckCell)
            isSettings = isinstance(cell, TextSettingsCell)
            if not (isCheck or isSettings):
                continue
            nxt = None
            for j in range(idx + 1, len(items)):
                if items[j] is not None:
                    nxt = items[j]
                    break
            show = True
            if nxt is None:
                show = False
            elif isinstance(nxt, Header):
                show = False
            elif isinstance(nxt, Divider):
                show = False
            if isCheck:
                cell.setDivider(show)
            else:
                cell.needDivider = show
    except Exception as ex:
        e(f"applyDividers failed: {ex}")
    return items


def showSelectorSheet(ui, key, text, items, on_change, cell):
    try:
        from client_utils import get_last_fragment
        from org.telegram.ui.ActionBar import BottomSheet, Theme
        from org.telegram.ui.Components import LayoutHelper
        from org.telegram.messenger import AndroidUtilities
        from org.telegram.ui.Cells import RadioCell
        from android.widget import LinearLayout, TextView, FrameLayout
        from android.view import Gravity, View, HapticFeedbackConstants
        from android.util import TypedValue
        from androidx.core.widget import NestedScrollView
        from android.graphics.drawable import GradientDrawable
        from android_utils import OnClickListener
        fragment = get_last_fragment()
        if fragment is None:
            return
        context = fragment.getContext()
        current = settings.get(key, 0)
        try:
            current = int(current)
        except Exception:
            current = 0
        if current < 0 or current >= len(items):
            current = 0
        pending = [current]
        bottomSheet = BottomSheet(context, False, fragment.getResourceProvider())
        bottomSheet.setApplyBottomPadding(False)
        bottomSheet.setApplyTopPadding(False)
        bottomSheet.fixNavigationBar(Theme.getColor(Theme.key_windowBackgroundGray))
        root = FrameLayout(context)
        sheetBg = GradientDrawable()
        sheetBg.setCornerRadii([AndroidUtilities.dp(24), AndroidUtilities.dp(24), AndroidUtilities.dp(24), AndroidUtilities.dp(24), 0, 0, 0, 0])
        sheetBg.setColor(Theme.getColor(Theme.key_windowBackgroundGray))
        root.setBackground(sheetBg)
        scrollView = NestedScrollView(context)
        root.addView(scrollView, LayoutHelper.createFrame(-1, -1, Gravity.TOP, 0, 0, 0, 0))
        contentLayout = LinearLayout(context)
        contentLayout.setOrientation(LinearLayout.VERTICAL)
        scrollView.addView(contentLayout, LayoutHelper.createFrame(-1, -2, Gravity.TOP, 0, 0, 0, 0))
        handle = View(context)
        handleBg = GradientDrawable()
        handleBg.setCornerRadius(AndroidUtilities.dp(2))
        handleBg.setColor(Theme.getColor(Theme.key_dialogTextGray3))
        handle.setBackground(handleBg)
        contentLayout.addView(handle, LayoutHelper.createLinear(36, 4, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 10, 0, 14))
        titleView = TextView(context)
        titleView.setText(text)
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20)
        titleView.setTypeface(AndroidUtilities.bold())
        titleView.setTextColor(Theme.getColor(Theme.key_dialogTextBlack))
        contentLayout.addView(titleView, LayoutHelper.createLinear(-1, -2, Gravity.TOP, 16, 0, 16, 0))
        card = LinearLayout(context)
        card.setOrientation(LinearLayout.VERTICAL)
        card.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(14), Theme.getColor(Theme.key_windowBackgroundWhite)))
        contentLayout.addView(card, LayoutHelper.createLinear(-1, -2, Gravity.TOP, 16, 16, 16, 0))
        radioCells = []
        for idx, itemText in enumerate(items):
            radio = RadioCell(context)
            radio.setText(str(itemText), idx == pending[0], False)
            radioCells.append(radio)
            def onPick(v, i=idx):
                try:
                    v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                except Exception:
                    pass
                pending[0] = i
                for j, rc in enumerate(radioCells):
                    try:
                        rc.setChecked(j == i, True)
                    except Exception:
                        pass
            radio.setOnClickListener(OnClickListener(onPick))
            card.addView(radio, LayoutHelper.createLinear(-1, -2, Gravity.TOP, 0, 0, 0, 0))
        contentLayout.setPadding(0, 0, 0, AndroidUtilities.dp(100))
        footer = LinearLayout(context)
        footer.setOrientation(LinearLayout.HORIZONTAL)
        footer.setGravity(Gravity.CENTER_VERTICAL)
        footer.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray))
        footer.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(12), AndroidUtilities.dp(16), AndroidUtilities.dp(28))
        root.addView(footer, LayoutHelper.createFrame(-1, -2, Gravity.BOTTOM, 0, 0, 0, 0))
        saveView = TextView(context)
        saveView.setText(getString("save", "Save"))
        saveView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16)
        saveView.setTypeface(AndroidUtilities.bold())
        saveView.setTextColor(Theme.getColor(Theme.key_featuredStickers_buttonText))
        saveView.setGravity(Gravity.CENTER)
        saveView.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(25), Theme.getColor(Theme.key_featuredStickers_addButton)))
        try:
            saveView.setForeground(Theme.AdaptiveRipple.rect(Theme.getColor(Theme.key_featuredStickers_addButton), float(AndroidUtilities.dp(25))))
        except Exception:
            pass
        saveView.setClickable(True)
        def onSave(v):
            try:
                settings.set(key, pending[0])
                try:
                    cell.setTextAndValue(text, str(items[pending[0]]), False)
                except Exception:
                    pass
                if on_change is not None:
                    try:
                        on_change(pending[0])
                    except Exception:
                        pass
            except Exception as ex:
                e(f"selector save failed for {key}: {ex}")
            try:
                bottomSheet.dismiss()
            except Exception:
                pass
        saveView.setOnClickListener(OnClickListener(onSave))
        footer.addView(saveView, LayoutHelper.createLinear(-1, 50, Gravity.CENTER_VERTICAL, 0, 0, 0, 0))
        bottomSheet.setCustomView(root)
        bottomSheet.show()
    except Exception as ex:
        e(f"selector sheet failed for {key}: {ex}")




class SettingsPages:

    def generalSettings(self):
        navChildren = [
            ("prevent_swipe_while_editing", False),
            ("prevent_swipe_while_typing", False),
            ("disable_article_viewer_swipe", False),
            ("prevent_webapp_swipe_down", False),
            ("disable_topics_swipe", False),
        ]
        return applyDividers([
            Header(text=getString("security_and_privacy", "Security & Privacy")),
            self.switchRow("confirm_deeplinks", getString("confirm_deeplinks", "Confirm Telegram Deep Links"), False, lambda v: self.applyHooks(), link_alias="confirm_deeplinks"),
            self.switchRow("confirm_ayugram_deeplinks", getString("confirm_ayugram_deeplinks", "Confirm AyuGram Deep Links"), False, lambda v: self.applyHooks(), link_alias="confirm_ayugram_deeplinks"),
            self.switchRow("disable_auto_web_login", getString("disable_auto_web_login", "Disable Auto Web Login"), False, lambda v: self.applyHooks(), link_alias="disable_auto_web_login"),
            self.switchRow("custom_privacy", getString("custom_privacy", "Custom Privacy"), False, lambda v: self.applyHooks(), link_alias="custom_privacy"),

            self.switchRow("hide_phone_number", getString("hide_phone_number", "Hide Phone Number in Profiles"), False, lambda v: self.applyHooks(), link_alias="hide_phone_number"),
            Divider(text=getString("hide_phone_number_info", "This will hide the recipient's phone number from their profile.")),
            
            Header(text=getString("profile_and_chats", "Profile & Chats")),
            self.switchRow("hide_birthday_alert", getString("hide_birthday_alert", "Hide Birthday Alert"), False, lambda v: self.applyHooks(), link_alias="hide_birthday_alert"),
            self.switchRow("enable_account_switcher", getString("enable_account_switcher", "Account Switcher"), False, lambda v: self.applyHooks(), link_alias="enable_account_switcher"),

            
            Header(text=getString("navigation_controls", "Navigation Controls")),
            customSwitch(self, "navigation_controls_enabled", getString("navigation_controls_switch", "Swipe Gesture Controls"), navChildren, link_alias="navigation_controls_enabled"),
            customSwitchChild(self, "prevent_swipe_while_editing", getString("prevent_swipe_while_editing", "While Editing"), False, parentKey="navigation_controls_enabled", siblings=navChildren),
            customSwitchChild(self, "prevent_swipe_while_typing", getString("prevent_swipe_while_typing", "While Typing"), False, parentKey="navigation_controls_enabled", siblings=navChildren),
            customSwitchChild(self, "disable_article_viewer_swipe", getString("disable_article_viewer_swipe", "Article Viewer"), False, parentKey="navigation_controls_enabled", siblings=navChildren),
            customSwitchChild(self, "prevent_webapp_swipe_down", getString("prevent_webapp_swipe_down", "Webapp Bots"), False, parentKey="navigation_controls_enabled", siblings=navChildren),
            customSwitchChild(self, "disable_topics_swipe", getString("disable_topics_swipe", "Topics"), False, parentKey="navigation_controls_enabled", siblings=navChildren),
            Divider(text=getString("navigation_controls_info", "This will prevent the Telegram navigation gestures to work from these scenarios.")),
            
            Header(text=getString("quick_access", "Quick Access")),
            self.selectorRow("fab_action_selector", getString("fab_settings_shortcut", "FAB Shortcut"), [getString("fab_action_no_action", "No action"), getString("fab_action_quanta_settings", "Quanta! Settings"), getString("fab_action_archived_chats", "Archived Chats")], 0, lambda v: self.applyHooks(), link_alias="fab_settings_shortcut"),
            self.switchRow("recent_chats_fragment", getString("recent_chats_fragment", "Recent Chats Manager"), False, lambda v: (self.applyHooks(), self.forceReload()), link_alias="recent_chats_fragment"),
            Divider(text=getString("recent_chats_info", "Long-press the Chats tab to open recent chats popup.")) if settings.get("recent_chats_fragment", False) else None,

            Header(text=getString("general", "General")),
            self.switchRow("enable_select_all_media", getString("enable_select_all_media", "Select All Media Button"), False, lambda v: self.applyHooks(), link_alias="enable_select_all_media"),
            self.switchRow("remove_https_from_links", getString("remove_https_from_links", "Remove HTTPS From Links"), False, lambda v: self.applyHooks(), link_alias="remove_https_from_links"),
            self.switchRow("enable_remove_from_feed", getString("enable_remove_from_feed", "Remove from feed"), False, lambda v: (settings.set("enable_remove_from_feed", bool(v)), self.applyHooks(), self.forceReload()), link_alias="enable_remove_from_feed"),
            Divider(text=getString("enable_remove_from_feed_info", "Adds \"remove\" item to the context menu in feed")) if settings.get("enable_remove_from_feed", False) else None,

        ])


    def appearanceSettings(self):
        items = []
        
        items.extend([
            Header(text=getString("hide_elements", "Hide Elements")),
            self.previewItem("HideElementsPreview", bool(settings.get("hide_bot_open", False))),
            self.switchRow("hide_bot_open", getString("hide_bot_open", "Bot 'Open' button in chat list"), False, lambda v: (self.refreshPreview("HideElementsPreview", bool(v)), self.applyHooks()), link_alias="hide_bot_open"),
        ])

        items.extend([
            Header(text=getString("manage_folders", "Manage Folders")),
            self.switchRow("remove_from_folders_on_leave", getString("remove_from_folders_on_leave", "Remove chat from folders on leave"), False, lambda v: self.applyHooks(), link_alias="remove_from_folders_on_leave"),
            self.switchRow("enable_select_all_dialogs", getString("select_all_dialogs_menu", "Select All Chats"), False, lambda v: self.applyHooks(), link_alias="enable_select_all_dialogs"),
            self.switchRow("enable_non_clickable_preview", getString("non_clickable_preview", "Non-Clickable Chat Preview"), False, lambda v: self.applyHooks(), link_alias="enable_non_clickable_preview"),
        ])

        items.extend([
            Header(text=getString("profile", "Profile")),
            self.previewItem("ProfilePreview", bool(settings.get("enable_contact_status_in_profile", False)), bool(settings.get("enable_unify_username_behavior", False))),
            self.switchRow("enable_contact_status_in_profile", getString("contact_status_in_profile", "Mutual Contact in Profile"), False, lambda v: (self.refreshPreview("ProfilePreview", bool(v), bool(settings.get("enable_unify_username_behavior", False))), self.applyHooks()), link_alias="enable_contact_status_in_profile"),
            self.switchRow("enable_unify_username_behavior", getString("unify_username_behavior", "Unify Username Behavior"), False, lambda v: (self.refreshPreview("ProfilePreview", bool(settings.get("enable_contact_status_in_profile", False)), bool(v)), self.applyHooks()), link_alias="enable_unify_username_behavior"),
        ])
        
        items.extend([
            Header(text=getString("action_bar", "Action Bar")),
            self.switchRow("always_show_download_manager", getString("always_show_download_manager", "Always Show Download Manager"), False, lambda v: self.applyHooks(), link_alias="always_show_download_manager"),
            self.switchRow("unread_badge_on_back_button", getString("unread_badge_on_back_button", "Unread Badge on Back Button"), False, lambda v: self.applyHooks(), link_alias="unread_badge_on_back_button"),
        ])

        items.extend([
            Header(text=getString("plugin_pill", "Plugin pill")),
            self.previewItem("PillsPreview", bool(settings.get("pill_shape_style", 0))),
            self.selectorRow("pill_shape_style", getString("pill_shape_style", "Pills Shape"), [getString("pill_shape_pill", "Pill"), getString("pill_shape_chips", "Chips")], 0, self.onPillShapeChanged, link_alias="pill_shape_style"),
        ])

        return applyDividers(items)


    def chatsSettings(self):
        starChildren = [
            ("star_reaction_hide_menu", False),
            ("star_reaction_hide_cells", False),
        ]
        confirmChildren = [
            ("confirm_stickers", False),
            ("confirm_voice", False),
            ("confirm_commands", False),
            ("confirm_round_video", False),
            ("confirm_video_file", False),
            ("confirm_photo", False),
            ("confirm_document", False),
            ("confirm_gif", False),
            ("confirm_forward", False),
            ("confirm_join_chat", False),
            ("confirm_external_links", False),
        ]
        autoplayChildren = [
            ("dont_auto_play_next_voice", False),
            ("dont_auto_play_next_video", False),
        ]
        items = []
        
        items.extend([
            Header(text=getString("input_field", "Input Field")),
            self.previewItem("InputFieldPreview", bool(settings.get("hide_bot_button", False)), bool(settings.get("always_visible_schedule_button", False))),
            self.switchRow("hide_bot_button", getString("hide_bot_button", "Hide Bot Button in Input Field"), False, lambda v: self.hideBotButtonChanged(), link_alias="hide_bot_button"),
            self.switchRow("typing_instead_sticker", getString("typing_instead_sticker", "Typing Instead of Choosing Sticker"), False, lambda v: self.applyHooks(), link_alias="typing_instead_sticker"),
            self.switchRow("always_visible_schedule_button", getString("always_visible_schedule_button", "Always Visible Schedule Button"), False, lambda v: (self.refreshPreview("InputFieldPreview", bool(settings.get("hide_bot_button", False)), bool(v)), self.applyHooks()), link_alias="always_visible_schedule_button"),
            self.switchRow("disable_emoji_suggestions", getString("disable_emoji_suggestions", "Disable Emoji Suggestions"), False, lambda v: self.applyHooks(), link_alias="disable_emoji_suggestions"),
        ])
        
        items.extend([
            Header(text=getString("message_reactions", "Message Reactions")),
            self.previewItem("ReactionPreview", bool(settings.get("star_reaction_hide_menu", False)), bool(settings.get("star_reaction_hide_cells", False))),
            customSwitch(self, "hide_star_reaction", getString("hide_star_reaction", "Hide Star Reaction"), starChildren, link_alias="hide_star_reaction"),
            customSwitchChild(self, "star_reaction_hide_menu", getString("item_reaction_menu", "Reaction Menu"), False, parentKey="hide_star_reaction", siblings=starChildren),
            customSwitchChild(self, "star_reaction_hide_cells", getString("item_message_cells", "Message Cells"), False, parentKey="hide_star_reaction", siblings=starChildren),
            self.textRow(text=getString("pinned_reactions", "Pinned Reactions"),create_sub_fragment=self.pinnedReactionsSettings,link_alias="pinned_reactions"),
        ])
        
        items.extend([
            Header(text=getString("forwarding", "Forwarding")),
            self.switchRow("send_comments_after_forward", getString("send_comments_after_forward", "Send Comments After Forward"), False, lambda v: self.applyHooks(), link_alias="send_comments_after_forward"),
            self.switchRow("enable_no_quote_forward", getString("enable_no_quote_forward", "Enable No-Quote Forward"), False, lambda v: (settings.set("enable_no_quote_forward", bool(v)), self.applyHooks()), link_alias="enable_no_quote_forward"),
            self.switchRow("enable_forward_button_modes", getString("enable_forward_button_modes", "Forward Button Modes"), False, lambda v: self.applyHooks(), link_alias="enable_forward_button_modes"),
            self.selectorRow("forward_sheet_behaviour", getString("forward_sheet_behaviour", "Forward Sheet Behaviour"), [getString("default", "Default"), getString("forward_sheet_classic", "classic only"), getString("forward_sheet_share_alert", "Share Alert")], 0, lambda v: self.applyHooks(), link_alias="forward_sheet_behaviour"),
        ])

        items.extend([
            Header(text=getString("sending", "Sending")),
            customSwitch(self, "enable_confirmation_settings", getString("enable_confirmation_settings", "Confirmation Settings"), confirmChildren, link_alias="enable_confirmation_settings"),
            customSwitchChild(self, "confirm_stickers", getString("item_stickers", "Stickers"), False, parentKey="enable_confirmation_settings", siblings=confirmChildren),
            customSwitchChild(self, "confirm_voice", getString("item_voice_messages", "Voice Messages"), False, parentKey="enable_confirmation_settings", siblings=confirmChildren),
            customSwitchChild(self, "confirm_commands", getString("item_bot_commands", "Bot Commands"), False, parentKey="enable_confirmation_settings", siblings=confirmChildren),
            customSwitchChild(self, "confirm_round_video", getString("item_video_messages", "Video Messages"), False, parentKey="enable_confirmation_settings", siblings=confirmChildren),
            customSwitchChild(self, "confirm_video_file", getString("item_video_files", "Video Files"), False, parentKey="enable_confirmation_settings", siblings=confirmChildren),
            customSwitchChild(self, "confirm_photo", getString("item_photos", "Photos"), False, parentKey="enable_confirmation_settings", siblings=confirmChildren),
            customSwitchChild(self, "confirm_document", getString("item_documents", "Documents"), False, parentKey="enable_confirmation_settings", siblings=confirmChildren),
            customSwitchChild(self, "confirm_gif", getString("item_gifs", "GIFs"), False, parentKey="enable_confirmation_settings", siblings=confirmChildren),
            customSwitchChild(self, "confirm_forward", getString("item_forward", "Forward"), False, parentKey="enable_confirmation_settings", siblings=confirmChildren),
            customSwitchChild(self, "confirm_join_chat", getString("item_join_chat", "Join Chat"), False, parentKey="enable_confirmation_settings", siblings=confirmChildren),
            customSwitchChild(self, "confirm_external_links", getString("item_external_links", "External Links"), False, parentKey="enable_confirmation_settings", siblings=confirmChildren),
            self.switchRow("enable_edit_file_name", getString("enable_edit_file_name", "Edit File Name"), False, lambda v: self.applyHooks(), link_alias="enable_edit_file_name"),
            self.switchRow("enable_message_preview_enhancement", getString("message_preview_send_button", "Share media from link preview"), False, lambda v: self.applyHooks(), link_alias="enable_message_preview_enhancement"),
            self.switchRow("enable_sender_select_enhancement", getString("sender_select_improvements", "Send-as menu improvements"), False, lambda v: self.applyHooks(), link_alias="enable_sender_select_enhancement"),
            Divider(text=getString("sender_select_subtext", "Show personal account in \"send message as\" menu where you are the owner of the group")),
        ])

        items.extend([
            Header(text=getString("messages", "Messages")),
            self.switchRow("enable_reply_private_chat", getString("enable_reply_private_chat", "Enable Reply in Private Chat"), False, lambda v: (settings.set("enable_reply_private_chat", bool(v)), self.updateReplyMenu()), link_alias="enable_reply_private_chat"),
            self.switchRow("enable_delete_with_duration", getString("enable_delete_with_duration", "Delete with Duration Selection"), False, lambda v: (self._apply_delete_with_duration_hooks(), self.forceReload()), link_alias="enable_delete_with_duration"),
            Divider(text=getString("delete_with_duration_info", "Adds duration selection when banning/restricting users after deleting their messages.")) if settings.get("enable_delete_with_duration", False) else None,
            self.switchRow("enable_custom_saved_messages", getString("enable_custom_saved_messages", "Custom Saved Messages"), False, lambda v: (self.applyHooks(), self.forceReload()), link_alias="enable_custom_saved_messages"),
            self.savedChatRow() if settings.get("enable_custom_saved_messages", False) else None,
        ])
        
        items.extend([
            Header(text=getString("media_playback", "Media Playback")),
            self.previewItem("AudioPreview", bool(settings.get("enable_adaptive_audio_length", False))),
            self.switchRow("enable_adaptive_audio_length", getString("enable_adaptive_audio_length", "Adaptive Audio Message Length"), False, lambda v: (self.refreshPreview("AudioPreview", bool(v)), self.applyHooks()), link_alias="enable_adaptive_audio_length"),
            customSwitch(self, "dont_auto_play_enabled", getString("dont_auto_play_enabled", "Don't Auto Play Next"), autoplayChildren, link_alias="dont_auto_play_enabled"),
            customSwitchChild(self, "dont_auto_play_next_voice", getString("dont_auto_play_voice", "Voice Messages"), False, parentKey="dont_auto_play_enabled", siblings=autoplayChildren),
            customSwitchChild(self, "dont_auto_play_next_video", getString("dont_auto_play_video", "Video Messages"), False, parentKey="dont_auto_play_enabled", siblings=autoplayChildren),
            Divider(text=getString("dont_auto_play_info", "Prevents automatic playback of the next voice or video message in a chat, giving you control over when media plays.")),
            self.switchRow("enable_sleep_timer", getString("sleep_timer", "Music Sleep Timer"), False, lambda v: self.applyHooks(), link_alias="enable_sleep_timer"),
            self.switchRow("enable_music_speed_control", getString("enable_music_speed_control", "Music Speed Control"), False, lambda v: (self.applyHooks(), self.forceReload()), link_alias="enable_music_speed_control"),
            Divider(text=getString("music_speed_control_info", "Enable playback speed control for all music files regardless of duration.")) if settings.get("enable_music_speed_control", False) else None,
        ])
        
        items.extend([
            Header(text=getString("general", "General")),
            self.switchRow("enable_goto_message", getString("enable_goto_message", "Search by Message ID"), False, lambda v: self.applyHooks(), link_alias="enable_goto_message"),
            self.switchRow("hide_via_bot", getString("hide_via_bot", "Hide 'Via Bot' caption"), False, lambda v: self.applyHooks(), link_alias="hide_via_bot"),
            self.switchRow("enable_gif_spoiler", getString("enable_gif_spoiler", "GIF Spoiler"), False, lambda v: (settings.set("enable_gif_spoiler", bool(v)), self.applyHooks()), link_alias="enable_gif_spoiler"),
            self.switchRow("expand_collapsed_quotes", getString("expand_collapsed_quotes", "Expand Collapsed Quotes"), False, lambda v: self.applyHooks(), link_alias="expand_collapsed_quotes"),
            self.switchRow("enable_search_by_user_id", getString("search_by_user_id", "Search by User ID"), False, lambda v: self.applyHooks(), link_alias="enable_search_by_user_id"),
            self.switchRow("enable_bookmark_chat", getString("enable_bookmark_chat", "Bookmark Chat"), False, lambda v: (settings.set("enable_bookmark_chat", bool(v)), self.applyHooks()), link_alias="enable_bookmark_chat"),
            self.switchRow("disable_link_preview", getString("disable_link_preview", "Disable Link Preview"), False, lambda v: (self.applyHooks(), self.forceReload()), link_alias="disable_link_preview"),
            self.editTextRow("disable_link_preview_exclude_pattern", getString("disable_link_preview_pattern_hint", "Regex pattern to exclude"), "", 500, True) if settings.get("disable_link_preview", False) else None,
            Divider(text=getString("disable_link_preview_info", "You can exclude links that match the regex pattern. Use regex101.com to check your pattern")),
            self.switchRow("enable_share_sheet_folders", getString("add_folders_to_share_sheet", "Folders in direct share sheet"), False, lambda v: self.applyHooks(), link_alias="enable_share_sheet_folders"),
            self.switchRow("enable_join_request_direct_profile", getString("join_request_direct_profile", "Direct profile from join requests"), False, lambda v: self.applyHooks(), link_alias="enable_join_request_direct_profile"),
            Divider(text=getString("join_request_direct_profile_info", "Opens the user's profile directly when tapping a join request.")),
        ])
        
        items.extend([
            Header(text=getString("notifications", "Notifications")),
            self.selectorRow("notification_sound", getString("notification_sound", "Sound Type"), [getString("sound_disable", "Disable"), getString("sound_default", "Default"), getString("sound_ios", "iOS")], 1, lambda v: self._on_notification_sound_change(v), link_alias="notification_sound"),
            self.selectorRow("in_chat_vibration", getString("in_chat_vibration", "In-Chat Vibration"), [getString("vibrate_disable", "Disable"), getString("vibrate_click", "1"), getString("vibrate_wave", "2"), getString("vibrate_keyboard", "3"), getString("vibrate_long", "4")], 0, lambda v: self.vibrationChanged(v), link_alias="in_chat_vibration"),


        ])
        
        return applyDividers(items)


    def othersSettings(self):
        items = []
        
        items.extend([
            Header(text=getString("support", "Support Development")),
            self.boostyRow(),
            self.tonKeeperRow(),
            self.buyMeACoffeeRow(),
            Divider(text=getString("another_services", f"If the provided services are not available in your country, you can contact me via [direct message]({const.contactUrl})")),
        ])
        
        items.extend([
            Text(text=getString("Language", "Language"), icon="msg_language", create_sub_fragment=self.languageSettings, link_alias="language"),
        ])
        
        
        return applyDividers(items)


    def resetWithUndo(self):
        try:
            from java import jclass
            from org.telegram.messenger import UserConfig
            from client_utils import get_last_fragment
            account = UserConfig.selectedAccount
            settings = jclass("org.telegram.messenger.MessagesController").getInstance(account).getMainSettings()
            count = settings.getAll().size()
            i(f"settings_ui: total preferences: {count}")

            def applyReset():
                settings.edit().clear().apply()
                jclass("org.telegram.messenger.BirthdayController").getInstance(account).check()
                i(f"settings_ui: cleared {count} preferences")
                self.onRestartClicked(None)

            def cancelReset():
                i("settings_ui: reset cancelled")

            from ui.bulletin import BulletinHelper
            BulletinHelper.show_undo(
                getString("shared_preferences_reset_success", "Reset {count} preferences? App will restart.").format(count=count),
                on_undo=cancelReset,
                on_action=applyReset,
                fragment=get_last_fragment()
            )
        except Exception as ex:
            e(f"settings_ui: resetWithUndo failed: {ex}")
            try:
                from ui.bulletin import BulletinHelper
                BulletinHelper.show_error(getString("reset_failed", "Reset failed"))
            except BaseException as ex:
                d(f"[settings_ui] reset error bulletin failed: {ex}")
                pass

    def hideBotButtonChanged(self):
        try:
            enabled = settings.get("hide_bot_button", False)
            self.applyHooks()
            self.refreshPreview("InputFieldPreview", bool(enabled), bool(settings.get("always_visible_schedule_button", False)))
            from android_utils import run_on_ui_thread
            def refreshOpenChats():
                try:
                    from org.telegram.ui import LaunchActivity
                    from java import jclass
                    activity = LaunchActivity.instance
                    if not activity:
                        return
                    fragments = activity.getActionBarLayout().getFragmentStack()
                    if not fragments:
                        return
                    for i in range(fragments.size()):
                        frag = fragments.get(i)
                        if frag is None:
                            continue
                        clsName = frag.getClass().getName()
                        if "ChatActivity" not in clsName:
                            continue
                        try:
                            enterView = frag.chatActivityEnterView
                            if enterView is None:
                                continue
                            if not enabled:
                                botButton = getattr(enterView, 'botButton', None)
                                if botButton is not None:
                                    botButton.setVisibility(0)
                                menuBtn = getattr(enterView, 'botCommandsMenuButton', None)
                                if menuBtn is not None:
                                    menuBtn.setVisibility(0)
                            method = enterView.getClass().getDeclaredMethod("updateBotButton", jclass("java.lang.Boolean").TYPE)
                            method.setAccessible(True)
                            method.invoke(enterView, True)
                        except BaseException as ex:
                            d(f"[settings_ui] bot button update failed: {ex}")
                            pass
                except BaseException as ex:
                    d(f"[settings_ui] refresh open chats fragment scan failed: {ex}")
                    pass
            run_on_ui_thread(refreshOpenChats)
        except BaseException as ex:
            e(f"[settings_ui] hide bot button changed failed: {ex}")
            pass

    def forceReload(self):
        try:
            from com.exteragram.messenger.plugins import PluginsController
            from org.telegram.messenger import NotificationCenter
            PluginsController.getInstance().loadPluginSettings("quanta")
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.pluginSettingsRegistered, "quanta")
        except Exception as ex:
            e(f"[settings_ui] force reload failed: {ex}")
            pass

    def previewUItem(self, className, *args):
        try:
            from client_utils import get_last_fragment
            from java import jclass
            fragment = get_last_fragment()
            if not fragment:
                return None
            ctx = fragment.getParentActivity()
            if not ctx:
                return None
            from core.dexloader import loadClass
            appLoader = ctx.getClass().getClassLoader()
            factoryCls = loadClass("classes10.dex", "com.quanta.preview.PreviewFactory", appLoader)
            Context = jclass("android.content.Context")
            String = jclass("java.lang.String")
            Boolean = jclass("java.lang.Boolean")
            spec = previewMethods.get(className)
            if spec is not None:
                methodName, boolCount = spec[0], spec[1]
                strKey = spec[2] if len(spec) > 2 else None
                values = [bool(args[k]) if len(args) > k else False for k in range(boolCount)]
                if strKey is not None:
                    m = factoryCls.getMethod(methodName, Context, String, *([Boolean.TYPE] * boolCount))
                    item = m.invoke(None, ctx, getString(strKey, "Some things are better left unexplained!"), *values)
                else:
                    m = factoryCls.getMethod(methodName, *([Context] + [Boolean.TYPE] * boolCount))
                    item = m.invoke(None, ctx, *values)
                if className == "ReactionPreview" and item is not None:
                    d("[preview] ReactionPreview built (plain ImageView bar)")
                return item
            m = factoryCls.getMethod("createItem", Context, String, Boolean.TYPE, Boolean.TYPE, Boolean.TYPE)
            a1 = bool(args[0]) if len(args) > 0 else False
            a2 = bool(args[1]) if len(args) > 1 else False
            return m.invoke(None, ctx, className, a1, a2, len(args) > 1)
        except Exception as ex:
            try:
                e(f"settings_ui: preview {className} failed: {ex}")
            except Exception:
                pass
            return None

    def previewItem(self, className, *args):
        try:
            item = self.previewUItem(className, *args)
            if item is None:
                return None
            row = Custom(item=item, on_click=lambda v: None)
            row.skip_search = True
            return row
        except Exception as ex:
            e(f"[preview] {className} row failed: {ex}")
            return None

    def refreshPreview(self, className, *args):
        try:
            item = self.previewUItem(className, *args)
            if item is None:
                return
            from client_utils import get_last_fragment
            from java import jclass
            from core.dexloader import loadClass
            fragment = get_last_fragment()
            if not fragment:
                return
            ctx = fragment.getParentActivity()
            if not ctx:
                return
            factoryCls = loadClass("classes10.dex", "com.quanta.preview.PreviewFactory", ctx.getClass().getClassLoader())
            String = jclass("java.lang.String")
            Object = jclass("java.lang.Object")
            factoryCls.getMethod("refreshPreview", String, Object).invoke(None, className, item)
        except Exception as ex:
            e(f"[settings_ui] preview refresh failed: {ex}")

    def switchRow(self, key, text, default=True, on_change=None, subtext=None, link_alias=None, on_long_click=None, icon=None):
        try:
            from client_utils import get_last_fragment
            from org.telegram.ui.Cells import TextCheckCell
            from android_utils import OnClickListener, OnLongClickListener
            fragment = get_last_fragment()
            if fragment is None:
                return None
            context = fragment.getContext()
            cell = TextCheckCell(context)
            cell.setHeight(56)
            checked = bool(settings.get(key, default))
            if subtext:
                cell.setTextAndValueAndCheck(text, subtext, checked, False, True)
            else:
                cell.setTextAndCheck(text, checked, False)
            switch = cell.getCheckBox()
            def toggle(v, k=key, d=default, oc=on_change, sw=switch):
                newVal = not bool(settings.get(k, d))
                settings.set(k, newVal)
                try:
                    sw.setChecked(newVal, True)
                except Exception:
                    pass
                if oc is not None:
                    try:
                        oc(newVal)
                    except Exception:
                        pass
            switch.setOnClickListener(OnClickListener(toggle))
            if on_long_click is not None:
                try:
                    cell.setOnLongClickListener(OnLongClickListener(on_long_click))
                except Exception:
                    pass
            row = Custom(view=cell, on_click=lambda v: toggle(v), link_alias=link_alias)
            row.esKey = key
            row.key = key
            row.text = text
            return row
        except Exception as ex:
            e(f"switchRow failed for {key}: {ex}")
            return None

    def selectorRow(self, key, text, items, default=0, on_change=None, link_alias=None):
        try:
            from client_utils import get_last_fragment
            from org.telegram.ui.Cells import TextSettingsCell
            fragment = get_last_fragment()
            if fragment is None:
                return None
            context = fragment.getContext()
            cell = TextSettingsCell(context)
            current = settings.get(key, default)
            try:
                current = int(current)
            except Exception:
                current = default
            if current < 0 or current >= len(items):
                current = default
            valueText = str(items[current]) if items else ""
            cell.setTextAndValue(text, valueText, False)
            row = Custom(view=cell, on_click=lambda v: showSelectorSheet(self, key, text, items, on_change, cell), link_alias=link_alias)
            row.esKey = key
            row.key = key
            row.text = text
            return row
        except Exception as ex:
            e(f"selectorRow failed for {key}: {ex}")
            return None

    def editTextRow(self, key, hint, default="", max_length=500, multiline=True, link_alias=None):
        try:
            from client_utils import get_last_fragment
            from org.telegram.ui.Cells import EditTextSettingsCell
            from org.telegram.ui.ActionBar import Theme
            from android.text import TextWatcher
            from elyx import gen2
            fragment = get_last_fragment()
            if fragment is None:
                return None
            context = fragment.getContext()
            cell = EditTextSettingsCell(context)
            cell.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite))
            current = str(settings.get(key, default) or "")
            cell.setTextAndHint(current, hint, False)
            watcherState = {"old": current, "updating": False}
            def beforeTextChanged(s, start, count, after):
                if watcherState["updating"]:
                    return
                watcherState["old"] = str(s)
            def onTextChanged(s, start, before, count):
                pass
            def afterTextChanged(s):
                if watcherState["updating"]:
                    return
                newTxt = str(s)
                if newTxt == watcherState["old"]:
                    return
                settings.set(key, newTxt)
            EditTextWatcher = gen2(TextWatcher, beforeTextChanged=beforeTextChanged, onTextChanged=onTextChanged, afterTextChanged=afterTextChanged)
            watcher = EditTextWatcher()
            cell.getTextView().addTextChangedListener(watcher)
            row = Custom(view=cell, link_alias=link_alias)
            row.esKey = key
            row.key = key
            row.text = hint
            return row
        except Exception as ex:
            e(f"editTextRow failed for {key}: {ex}")
            return None

    def textRow(self, text, icon=None, link_alias=None, create_sub_fragment=None, on_click=None, accent=None):
        try:
            kwargs = dict(text=text, icon=icon, create_sub_fragment=create_sub_fragment, on_click=on_click, accent=accent)
            if link_alias:
                kwargs["link_alias"] = link_alias
            return Text(**kwargs)
        except Exception:
            return Text(text=text, icon=icon, create_sub_fragment=create_sub_fragment, on_click=on_click, accent=accent) if any([icon, create_sub_fragment, on_click, accent]) else Text(text=text, icon=icon)


    def openBoosty(self):
        try:
            from android.content import Intent
            from android.net import Uri
            from client_utils import get_last_fragment
            intent = Intent(Intent.ACTION_VIEW)
            intent.setData(Uri.parse(const.boostyUrl))
            get_last_fragment().getParentActivity().startActivity(intent)
        except Exception as ex:
            e(f"openBoosty failed: {ex}")

    def openBuyMeACoffee(self):
        try:
            from android.content import Intent
            from android.net import Uri
            from client_utils import get_last_fragment
            intent = Intent(Intent.ACTION_VIEW)
            intent.setData(Uri.parse(const.coffeeUrl))
            get_last_fragment().getParentActivity().startActivity(intent)
        except Exception as ex:
            e(f"openBuyMeACoffee failed: {ex}")

    def copyTonAddress(self):
        try:
            from android.content import Context, ClipData
            from client_utils import get_last_fragment
            clipboard = get_last_fragment().getParentActivity().getSystemService(Context.CLIPBOARD_SERVICE)
            clipboard.setPrimaryClip(ClipData.newPlainText("TON Address", const.tonAddress))
            BulletinHelper.show_copied_to_clipboard(getString("ton_address_copied", "TON address copied to clipboard"))
        except Exception as ex:
            e(f"copyTonAddress failed: {ex}")

    def boostyRow(self):
        try:
            from org.telegram.messenger import ApplicationLoader
            from org.telegram.ui.ActionBar import Theme
            ctx = ApplicationLoader.applicationContext
            iconRes = ctx.getResources().getIdentifier("boosty_icon", "drawable", ctx.getPackageName())
            if iconRes != 0:
                color = -0x111112 if Theme.isCurrentThemeDark() else -0xdbd4d4
                item = UItem.asButton(hash("support_boosty") & 0x7FFFFFFF, iconRes, getString("boosty", "Boosty"))
                item.setColorfulIcon(iconRes, color)
                return Custom(item=item, on_click=lambda v: self.openBoosty())
        except Exception as ex:
            e(f"boostyRow failed: {ex}")
        return Text(text=getString("boosty", "Boosty"), icon="boosty_icon", on_click=lambda v: self.openBoosty())

    def tonKeeperRow(self):
        try:
            from org.telegram.messenger import ApplicationLoader
            ctx = ApplicationLoader.applicationContext
            iconRes = ctx.getResources().getIdentifier("keeper_icon", "drawable", ctx.getPackageName())
            if iconRes != 0:
                item = UItem.asButton(hash("support_tonkeeper") & 0x7FFFFFFF, iconRes, getString("ton_keeper", "Ton Keeper"))
                item.setColorfulIcon(iconRes, -0xe28c0b)
                return Custom(item=item, on_click=lambda v: self.copyTonAddress())
        except Exception as ex:
            e(f"tonKeeperRow failed: {ex}")
        return Text(text=getString("ton_keeper", "Ton Keeper"), icon="keeper_icon", on_click=lambda v: self.copyTonAddress())

    def buyMeACoffeeRow(self):
        try:
            from java import jclass
            from elyx import assets
            from android.graphics import Bitmap, Canvas, Paint
            from android.view import Gravity
            from android.widget import FrameLayout, TextView
            from android.util import TypedValue
            from android.text import TextUtils
            from client_utils import get_last_fragment
            from org.telegram.messenger import AndroidUtilities
            from org.telegram.ui.ActionBar import Theme
            LayoutHelper = jclass("org.telegram.ui.Components.LayoutHelper")
            BackupImageView = jclass("org.telegram.ui.Components.BackupImageView")
            fragment = get_last_fragment()
            if not fragment:
                return None
            ctx = fragment.getParentActivity()
            if not ctx:
                return None
            data = assets["coffee-cup.svg"].content_bytes()
            if not data:
                raise ValueError("coffee-cup.svg missing")
            raw = data if isinstance(data, bytes) else str(data).encode("utf-8")
            size = int(AndroidUtilities.dp(28))
            stream = jclass("java.io.ByteArrayInputStream")(raw)
            svg = jclass("com.caverock.androidsvg.SVG").getFromInputStream(stream)
            svg.setDocumentWidth(float(size))
            svg.setDocumentHeight(float(size))
            bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            canvas = Canvas(bitmap)
            paint = Paint()
            paint.setARGB(255, 255, 221, 0)
            canvas.drawPaint(paint)
            svg.renderToCanvas(canvas)
            cell = FrameLayout(ctx)
            cell.setMinimumHeight(AndroidUtilities.dp(50))
            imageView = BackupImageView(ctx)
            imageView.setRoundRadius(AndroidUtilities.dp(8))
            imageView.setImageBitmap(bitmap)
            cell.addView(imageView, LayoutHelper.createFrame(28, 28, Gravity.START | Gravity.CENTER_VERTICAL, 21, 0, 0, 0))
            titleView = TextView(ctx)
            titleView.setLines(1)
            titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16)
            titleView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText))
            titleView.setEllipsize(TextUtils.TruncateAt.END)
            titleView.setText(getString("buy_me_a_coffee", "Buy Me a Coffee"))
            cell.addView(titleView, LayoutHelper.createFrameRelatively(-1, -2, Gravity.START | Gravity.CENTER_VERTICAL, 70, 0, 16, 0))
            cell.setBackground(Theme.getSelectorDrawable(False))
            item = UItem.asCustom(hash("support_buymeacoffee") & 0x7FFFFFFF, cell)
            return Custom(item=item, on_click=lambda v: self.openBuyMeACoffee())
        except Exception as ex:
            e(f"buyMeACoffeeRow failed: {ex}")
        return Text(text=getString("buy_me_a_coffee", "Buy Me a Coffee"), on_click=lambda v: self.openBuyMeACoffee())

    def languageSettings(self):
        items = []
        try:
            from client_utils import get_last_fragment
            from quanta.pluginHelpers import lottieIntroItem
            from org.telegram.ui.ActionBar import Theme
            fragment = get_last_fragment()
            ctx = fragment.getParentActivity() if fragment else None
            if ctx:
                intro = lottieIntroItem(ctx, "msg_translate", "language_intro", Theme.key_windowBackgroundWhiteGrayIcon)
                if intro is not None:
                    intro.skip_search = True
                    items.append(intro)
        except Exception as ex:
            e(f"language intro failed: {ex}")
        items.append(Header(text=getString("available_languages", "Available Languages")))
        try:
            from base_plugin import PluginsController
            prefs = get_private_field(PluginsController.getInstance(), "preferences")
            selected = prefs.getString("plugin_setting_quanta_selected_language", None) or "en"
        except Exception:
            selected = "en"
        try:
            from quanta.localization import AVAILABLE_LANGUAGES
            languages = AVAILABLE_LANGUAGES
        except Exception:
            languages = []
        defaultItem = UItem.asRadio(-1, getString("default", "Default"), getString("english", "English"))
        defaultItem.checked = (selected == "en" or not selected)
        items.append(Custom(item=defaultItem, on_click=lambda v: self.selectLanguage("en", "English", v)))
        if not languages:
            items.append(Text(text=getString("loading", "Loading...")))
            return items
        for i, lang in enumerate(languages):
            langCode = lang.get("code", "")
            if langCode == "en":
                continue
            nativeName = lang.get("display_name", langCode)
            try:
                from java.util import Locale
                cleanCode = langCode.replace("-raw", "")
                locale = Locale(*cleanCode.split("-"))
                englishName = locale.getDisplayLanguage(Locale.ENGLISH)
            except Exception:
                englishName = langCode.replace("-raw", "").title()
            item = UItem.asRadio(i, englishName, nativeName)
            item.checked = (langCode == selected)
            items.append(Custom(item=item, on_click=lambda v, c=langCode, n=nativeName: self.selectLanguage(c, n, v)))
        return items

    def fireRipple(self, view):
        try:
            from android_utils import run_on_ui_thread

            def fire():
                try:
                    from java import jclass
                    loc = view.getLocationOnScreen()
                    x = float(loc[0]) + view.getWidth() / 2.0
                    y = float(loc[1]) + view.getHeight() / 2.0
                    jclass("org.telegram.ui.LaunchActivity").makeRipple(x, y, 1.0)
                except Exception as ex:
                    d(f"[settings_ui] ripple failed: {ex}")
                    pass

            run_on_ui_thread(fire)
        except Exception as ex:
            d(f"[settings_ui] fire ripple failed: {ex}")
            pass

    def selectLanguage(self, langCode, displayName, view=None):
        try:
            from base_plugin import PluginsController
            from client_utils import get_last_fragment
            from org.telegram.messenger import NotificationCenter, R

            def saveLang(code):
                try:
                    prefs = get_private_field(PluginsController.getInstance(), "preferences")
                    prefs.edit().putString("plugin_setting_quanta_selected_language", code).apply()
                    clearCachedLanguage()
                except Exception as ex:
                    e(f"[settings_ui] save language preference failed: {ex}")
                    pass

            def applyAndClose(msg, ripple=True):
                if ripple and view is not None:
                    self.fireRipple(view)
                PluginsController.getInstance().loadPluginSettings("quanta")
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.pluginSettingsRegistered, "quanta")
                try:
                    frag = get_last_fragment()
                    if frag:
                        frag.finishFragment()
                except Exception as ex:
                    d(f"[settings_ui] finish fragment after language apply failed: {ex}")
                    pass
                BulletinHelper.show_simple(msg, R.raw.contact_check, get_last_fragment())

            saveLang(langCode)
            doneMsg = getString("language_changed_to", "Language changed to") + f" {displayName}"
            applyAndClose(doneMsg)
        except Exception as ex:
            e(f"selectLanguage failed: {ex}")

    def refreshPinnedPage(self):
        try:
            from org.telegram.messenger import NotificationCenter
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.pluginSettingsRegistered, "quanta")
        except Exception as ex:
            d(f"[settings_ui] pinned page notification failed: {ex}")
            pass

    def emojiSpan(self, documentId):
        try:
            from android.text import SpannableString, Spanned
            from org.telegram.ui.Components import AnimatedEmojiSpan
            spannable = SpannableString(" ")
            span = AnimatedEmojiSpan(documentId, None)
            spannable.setSpan(span, 0, spannable.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            return spannable
        except Exception:
            return f"ID: {documentId}"

    def pinnedReactionsSettings(self):
        from java import jarray, jclass
        from elyx import Callback
        from org.telegram.messenger import AndroidUtilities
        items = []
        tab = getattr(self, "pinnedTab", 0)

        def tabChanged(tabIndex):
            self.pinnedTab = int(tabIndex)
            self.refreshPinnedPage()

        try:
            from org.telegram.messenger import ApplicationLoader
            from org.telegram.ui.ActionBar import Theme
            FilledTabsView = jclass("org.telegram.ui.Components.FilledTabsView")
            tabsView = FilledTabsView(ApplicationLoader.applicationContext)
            String = jclass('java.lang.String')
            tabsView.setTabs(jarray(String)([getString("chats", "Chats"), getString("channels", "Channels")]))
            tabsView.setColors(
                Theme.getColor(Theme.key_windowBackgroundGray),
                Theme.getColor(Theme.key_windowBackgroundWhite),
                Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2),
                Theme.getColor(Theme.key_windowBackgroundWhiteBlackText),
            )
            tabsView.setSelected(float(tab))
            tabsView.onTabSelected(Callback(tabChanged))
            tabsView.setMinimumHeight(AndroidUtilities.dp(48))
            try:
                tabsItem = UItem.asCustomShadow(tabsView)
            except Exception:
                tabsItem = UItem.asCustom(tabsView)
            tabsItem.intValue = 48
            items.append(Custom(item=tabsItem, on_click=lambda v: None))
        except Exception as ex:
            e(f"pinned tabs failed: {ex}")

        isChannel = tab == 1
        reactionsList = self.getPinnedReactions(isChannel)
        enableKey = "pinned_reactions_enabled_channels" if isChannel else "pinned_reactions_enabled_chats"
        isEnabled = settings.get(enableKey, "true") == "true"

        def toggleEnabled(v, key=enableKey):
            current = settings.get(key, "true") == "true"
            settings.set(key, "false" if current else "true")
            self.refreshPinnedPage()

        switchTitle = getString("channels_switch", "Enable Pinned Reactions in Channels") if isChannel else getString("chats_switch", "Enable Pinned Reactions in Chats")
        items.append(Custom(item=UItem.asCheck(1, switchTitle).setChecked(isEnabled), on_click=toggleEnabled))
        items.append(Divider(text=getString("pin_reactions_info", "You can pin reactions from any pack")))
        items.append(Header(text=getString("pinned_reactions_count", "Pinned Reactions ({count}/7)").format(count=len(reactionsList))))

        if reactionsList:
            for idx, reaction in enumerate(reactionsList):
                if "document_id" in reaction:
                    from android.text import SpannableStringBuilder
                    combined = SpannableStringBuilder()
                    combined.append(self.emojiSpan(reaction["document_id"]))
                    combined.append(f"  {getString('tap_to_remove', 'Tap to remove')}")
                    buttonItem = UItem.asButton(100 + idx, combined).accent()
                else:
                    emoji = reaction.get("emoticon", "?")
                    buttonItem = UItem.asButton(100 + idx, f"{emoji}  {getString('tap_to_remove', 'Tap to remove')}").accent()
                items.append(Custom(item=buttonItem, on_click=lambda v, i=idx, ch=isChannel: self.removePinnedReaction(ch, i)))
        else:
            items.append(Divider(text=getString("no_reactions_pinned", "No reactions pinned yet")))

        if len(reactionsList) < 7:
            items.append(Custom(item=UItem.asButton(200, getString("add_reaction", "Add Reaction")).accent(), on_click=lambda v: self.addReactionSheet()))
        items.append(Divider(text=getString("add_reaction_hint", "Tap Add Reaction to select an emoji from the picker")))
        return items

    def removePinnedReaction(self, isChannel, idx):
        reactions = self.getPinnedReactions(isChannel)
        if idx < len(reactions):
            reactions.pop(idx)
            self.savePinnedReactions(isChannel, reactions)
            self.refreshPinnedPage()

    def addReactionSheet(self):
        try:
            from org.telegram.ui.ActionBar import Theme, BottomSheet
            from client_utils import get_last_fragment
            from org.telegram.messenger import AndroidUtilities, UserConfig
            from org.telegram.messenger import R as R_tg
            from android.widget import FrameLayout, LinearLayout
            from android.view import View, ViewGroup
            from android_utils import run_on_ui_thread
            from java import jclass
            import weakref

            fragment = get_last_fragment()
            if fragment is None:
                return
            activity = fragment.getParentActivity()
            if activity is None:
                return
            dp = AndroidUtilities.dp
            pluginRef = weakref.ref(self)
            currentTab = getattr(self, "pinnedTab", 0)
            sheetRef = [None]

            container = LinearLayout(activity)
            container.setOrientation(LinearLayout.VERTICAL)
            from android.graphics.drawable import GradientDrawable
            sheetBg = GradientDrawable()
            sheetBg.setCornerRadii([dp(24), dp(24), dp(24), dp(24), 0, 0, 0, 0])
            sheetBg.setColor(Theme.getColor(Theme.key_windowBackgroundWhite))
            container.setBackground(sheetBg)
            container.setClipToOutline(True)
            container.setPadding(0, dp(8), 0, dp(24))
            emojiContainer = FrameLayout(activity)

            EmojiView = jclass("org.telegram.ui.Components.EmojiView")
            EmojiViewDelegate = jclass("org.telegram.ui.Components.EmojiView$EmojiViewDelegate")

            def showBulletin(text, icon):
                from org.telegram.ui.Components import BulletinFactory
                run_on_ui_thread(lambda: BulletinFactory.of(fragment).createSimpleBulletin(icon, text).show(True))

            def isEmojiAllowed(emoticon):
                try:
                    from org.telegram.messenger import MediaDataController, UserConfig
                    if UserConfig.getInstance(UserConfig.selectedAccount).isPremium():
                        return True
                    enabled = MediaDataController.getInstance(UserConfig.selectedAccount).getEnabledReactionsList()
                    if enabled:
                        for i in range(enabled.size()):
                            avail = enabled.get(i)
                            if avail and hasattr(avail, 'reaction') and avail.reaction == emoticon:
                                return True
                    return False
                except Exception:
                    return True

            def addReaction(emoticon=None, documentId=None):
                plugin = pluginRef()
                if not plugin:
                    return
                isChannel = currentTab == 1
                reactions = plugin.getPinnedReactions(isChannel)
                if emoticon and not isEmojiAllowed(emoticon):
                    showBulletin(getString("reaction_not_allowed", "This emoji can't be used as reaction"), R_tg.raw.ic_pin)
                    return
                if documentId:
                    if not UserConfig.getInstance(UserConfig.selectedAccount).isPremium():
                        showBulletin(getString("premium_required", "Premium required"), R_tg.raw.star_premium_2)
                        return
                    for reaction in reactions:
                        if reaction.get("document_id") == documentId:
                            showBulletin(getString("already_pinned", "Already pinned"), R_tg.raw.ic_pin)
                            return
                    reactions.append({"document_id": documentId})
                elif emoticon:
                    for reaction in reactions:
                        if reaction.get("emoticon") == emoticon:
                            showBulletin(getString("already_pinned", "Already pinned"), R_tg.raw.ic_pin)
                            return
                    reactions.append({"emoticon": emoticon})
                else:
                    return
                plugin.savePinnedReactions(isChannel, reactions)
                plugin.refreshPinnedPage()
                if sheetRef[0]:
                    sheetRef[0].dismiss()

            from elyx import gen2

            def emojiSelected(emoji):
                try:
                    if emoji:
                        addReaction(emoticon=str(emoji))
                except Exception as ex:
                    e(f"[settings_ui] add emoji reaction failed: {ex}")
                    pass

            def customEmojiSelected(documentId, document, emoticon, isRecent):
                try:
                    if documentId:
                        addReaction(documentId=int(documentId))
                except Exception as ex:
                    e(f"[settings_ui] add custom emoji reaction failed: {ex}")
                    pass

            EmojiEvents = gen2(EmojiViewDelegate, return_value=True,
                onEmojiSelected=emojiSelected,
                onCustomEmojiSelected=customEmojiSelected,
                onBackspace=lambda: False,
                isSearchOpened=lambda: False,
                isExpanded=lambda: False,
                isUserSelf=lambda: True,
                getDialogId=lambda: 0,
                getThreadId=lambda: 0,
                canSchedule=lambda: False,
                isInScheduleMode=lambda: False,
                getProgressToSearchOpened=lambda: 0.0,
                onStickerSelected=lambda view, sticker, query, parent, sendAnimationData, notify, scheduleDate, scheduleRepeatPeriod: None,
                onStickersSettingsClick=lambda: None,
                onEmojiSettingsClick=lambda frozenEmojiPacks: None,
                onStickersGroupClick=lambda chatId: None,
                onGifSelected=lambda view, gif, query, parent, notify, scheduleDate, scheduleRepeatPeriod: None,
                onTabOpened=lambda type: None,
                onClearEmojiRecent=lambda: None,
                onShowStickerSet=lambda stickerSet, inputStickerSet, edit: None,
                onStickerSetAdd=lambda stickerSet: None,
                onStickerSetRemove=lambda stickerSet: None,
                onSearchOpenClose=lambda type: None,
                onAnimatedEmojiUnlockClick=lambda: None,
                showTrendingStickersAlert=lambda layout: None,
                invalidateEnterView=lambda: None)

            emojiView = EmojiView(fragment, True, False, False, activity, False, None, None, True, None, False)
            emojiView.setDelegate(EmojiEvents())
            emojiView.setVisibility(View.VISIBLE)
            emojiContainer.addView(emojiView, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(300)))
            container.addView(emojiContainer, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(300)))

            builder = BottomSheet.Builder(activity, True)
            builder.setCustomView(container)
            sheet = builder.create()
            sheet.setApplyBottomPadding(False)
            sheet.fixNavigationBar(Theme.getColor(Theme.key_windowBackgroundWhite))
            sheet.setCanDismissWithSwipe(False)
            sheetRef[0] = sheet
            sheet.show()
        except Exception as ex:
            e(f"addReactionSheet failed: {ex}")

    def savedChatRow(self):
        try:
            from java import jclass
            from client_utils import get_last_fragment
            from android.view import Gravity
            from android.widget import FrameLayout, TextView
            from android.util import TypedValue
            from android.text import TextUtils
            from org.telegram.messenger import AndroidUtilities, MessagesController, UserConfig, DialogObject, UserObject
            from org.telegram.ui.ActionBar import Theme
            LayoutHelper = jclass("org.telegram.ui.Components.LayoutHelper")
            BackupImageView = jclass("org.telegram.ui.Components.BackupImageView")
            AvatarDrawable = jclass("org.telegram.ui.Components.AvatarDrawable")
            ImageLocation = jclass("org.telegram.messenger.ImageLocation")
            UItem = jclass("org.telegram.ui.Components.UItem")
            fragment = get_last_fragment()
            if not fragment:
                return None
            ctx = fragment.getParentActivity()
            if not ctx:
                return None
            account = UserConfig.selectedAccount
            controller = MessagesController.getInstance(account)
            did = 0
            try:
                did = int(settings.get("custom_saved_chat_id", 0) or 0)
            except Exception as ex:
                d(f"[settings_ui] custom saved chat id parse failed: {ex}")
                pass
            cell = FrameLayout(ctx)
            cell.setMinimumHeight(AndroidUtilities.dp(56))
            imageView = BackupImageView(ctx)
            imageView.setRoundRadius(AndroidUtilities.dp(21))
            cell.addView(imageView, LayoutHelper.createFrame(42, 42, Gravity.START | Gravity.CENTER_VERTICAL, 16, 0, 0, 0))
            titleView = TextView(ctx)
            self.savedChatTitleView = titleView
            titleView.setLines(1)
            titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16)
            titleView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText))
            titleView.setEllipsize(TextUtils.TruncateAt.END)
            cell.addView(titleView, LayoutHelper.createFrameRelatively(-1, -2, Gravity.START | Gravity.CENTER_VERTICAL, 70, 0, 16, 0))
            avatarDrawable = AvatarDrawable()
            avatarDrawable.setScaleSize(0.8)
            name = str(settings.get("custom_saved_chat_name", "") or "")
            if did != 0:
                try:
                    if DialogObject.isUserDialog(did):
                        user = controller.getUser(did)
                        if user is not None:
                            avatarDrawable.setInfo(user)
                            imageView.setImage(ImageLocation.getForUser(user, ImageLocation.TYPE_SMALL), "50_50", avatarDrawable, user)
                            if not name or name == "None":
                                name = str(UserObject.getUserName(user))
                        else:
                            imageView.setImageDrawable(avatarDrawable)
                    else:
                        chat = controller.getChat(-did)
                        if chat is not None:
                            avatarDrawable.setInfo(chat)
                            imageView.setImage(ImageLocation.getForChat(chat, ImageLocation.TYPE_SMALL), "50_50", avatarDrawable, chat)
                            if not name or name == "None":
                                name = str(chat.title)
                        else:
                            imageView.setImageDrawable(avatarDrawable)
                except Exception:
                    imageView.setImageDrawable(avatarDrawable)
            else:
                try:
                    clientId = UserConfig.getInstance(account).getClientUserId()
                    me = controller.getUser(clientId)
                    if me is not None:
                        avatarDrawable.setInfo(me)
                        imageView.setImage(ImageLocation.getForUser(me, ImageLocation.TYPE_SMALL), "50_50", avatarDrawable, me)
                        name = str(UserObject.getUserName(me))
                    else:
                        imageView.setImageDrawable(avatarDrawable)
                except Exception:
                    imageView.setImageDrawable(avatarDrawable)
            titleView.setText(name if name and name != "None" else getString("select_chat", "Select Chat"))
            cell.setBackground(Theme.getSelectorDrawable(False))
            item = UItem.asCustom(hash("custom_saved_chat_row") & 0x7FFFFFFF, cell)
            return Custom(item=item, on_click=lambda v: self.pickSavedChat())
        except Exception as ex:
            e(f"custom_saved: row failed: {ex}")
            return None


    def pickSavedChat(self):
        try:
            from java import jclass
            from elyx import gen2
            from client_utils import get_last_fragment
            from android.os import Bundle
            from org.telegram.messenger import MessagesController, UserConfig, DialogObject, UserObject
            fragment = get_last_fragment()
            if not fragment:
                return
            account = UserConfig.selectedAccount
            controller = MessagesController.getInstance(account)
            DialogsActivity = jclass("org.telegram.ui.DialogsActivity")
            DelegateIface = jclass("org.telegram.ui.DialogsActivity$DialogsActivityDelegate")
            args = Bundle()
            args.putBoolean("onlySelect", True)
            args.putBoolean("allowGlobalSearch", False)
            args.putInt("dialogsType", 3)
            args.putBoolean("resetDelegate", False)
            args.putBoolean("closeFragment", True)
            pluginRef = self
            def selectDialogs(frag, dids, message, param, notify, scheduleDate, scheduleRepeatPeriod, topicsFragment):
                picked = True
                try:
                    if dids is None or dids.isEmpty():
                        return False
                    did = dids.get(0).dialogId
                    name = None
                    try:
                        if DialogObject.isUserDialog(did):
                            user = controller.getUser(did)
                            if user is not None:
                                name = str(UserObject.getUserName(user))
                        else:
                            chat = controller.getChat(-did)
                            if chat is not None:
                                name = str(chat.title)
                    except Exception as ex:
                        d(f"[settings_ui] saved chat name lookup failed: {ex}")
                        pass
                    if not name:
                        name = str(did)
                    settings.set("custom_saved_chat_id", int(did))
                    settings.set("custom_saved_chat_name", name)
                    try:
                        tv = getattr(pluginRef, "savedChatTitleView", None)
                        if tv is not None:
                            tv.setText(name)
                    except Exception:
                        pass
                except Exception as ex:
                    e(f"custom_saved: delegate failed: {ex}")
                    picked = False
                try:
                    frag.finishFragment(True)
                except Exception as ex:
                    d(f"[settings_ui] finish fragment after chat pick failed: {ex}")
                    pass
                return picked
            ChatPickEvents = gen2(DelegateIface, return_value=True, didSelectDialogs=selectDialogs)
            picker = DialogsActivity(args)
            picker.setDelegate(ChatPickEvents())
            fragment.presentFragment(picker)
            try:
                from android_utils import run_on_ui_thread
                titleText = getString("select_chat", "Select Chat")
                def applyTitle():
                    try:
                        bar = picker.getActionBar()
                        if bar is not None:
                            bar.setTitle(titleText)
                    except Exception as ex:
                        d(f"[settings_ui] picker title failed: {ex}")
                        pass
                run_on_ui_thread(applyTitle, delay=300)
            except Exception as ex:
                d(f"[settings_ui] picker title apply failed: {ex}")
                pass
        except Exception as ex:
            e(f"custom_saved: pickSavedChat failed: {ex}")

    def vibrationChanged(self, value):
        try:
            self.previewVibration(value)
        except Exception as ex:
            d(f"[settings_ui] vibration preview failed: {ex}")
            pass
        try:
            self.applyHooks()
        except Exception as ex:
            e(f"[settings_ui] apply hooks after vibration change failed: {ex}")
            pass

    def previewVibration(self, vibrateType):
        try:
            if vibrateType == 0:
                return
            ApplicationLoader = self.resolveClass("org.telegram.messenger.ApplicationLoader")
            context = ApplicationLoader.applicationContext
            vibrator = context.getSystemService("vibrator")
            if vibrateType == 3:
                pattern = [0, 50, 50, 50]
                vibrator.vibrate(pattern, -1)
            elif vibrateType in (1, 2, 4):
                vibrator.vibrate({1: 30, 2: 50, 4: 200}[vibrateType])
        except Exception as ex:
            d(f"[settings_ui] vibration preview vibrate failed: {ex}")
            pass
