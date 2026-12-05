import weakref
from base_plugin import hook_filters, HookFilter
import store as settings
from hook_utils import find_class, get_private_field
from java import jclass
from core.qlog import d, e, i
from core.dexloader import loadClass
from tweaks.hooksMessages import VoiceAutoplayStopHook, VideoAutoplayStopHook, BanDurationRowHook, BanDurationPickerHook, MusicSpeedButtonHook, ChatSoundHook, IosSoundLoadHook, PinnedReactionsHook


class MediaHooks:
    def hookVoiceControl(self):
        self.hookAutoplayCleanup(VoiceAutoplayStopHook(self), "hook_voice_message_control_ref", "hookVoiceControl")

    def hookVideoControl(self):
        self.hookAutoplayCleanup(VideoAutoplayStopHook(self), "hook_video_message_control_ref", "hookVideoControl")

    def hookAutoplayCleanup(self, hook, refAttr, name):
        try:
            self.hookByName("org.telegram.messenger.MediaController", "cleanupPlayer", hook, refAttr, argCount=4)
        except Exception as ex:
            e(f"[hook_setup] HookSetup.{name}: hook install failed: {ex}")
            pass

    def hookDeleteDuration(self):
        try:
            DeleteMessagesBottomSheet = self.resolveClass("org.telegram.ui.Components.DeleteMessagesBottomSheet")
            if not DeleteMessagesBottomSheet:
                i("Failed to find DeleteMessagesBottomSheet class")
                return

            self.hookByName("org.telegram.ui.Components.DeleteMessagesBottomSheet", "fillItems", BanDurationRowHook(self), "delete_with_duration_fillitems_ref", argCount=2)
            self.hookByName("org.telegram.ui.Components.DeleteMessagesBottomSheet", "onClick", BanDurationPickerHook(self), "delete_with_duration_onclick_ref", argCount=5)

        except Exception as ex:
            i(f"Failed to hook delete with duration: {ex}")
            import traceback
            traceback.print_exc()

    def hookAdaptiveAudio(self):
        try:
            ChatMessageCellClass = self.resolveClass("org.telegram.ui.Cells.ChatMessageCell")
            if not ChatMessageCellClass:
                return
            from java import jclass
            appLoader = ChatMessageCellClass.getClass().getClassLoader()
            audioClass = loadClass("classes10.dex", "com.quanta.audio.QuantaAdaptiveAudio", appLoader)
            objClass = jclass("java.lang.Object").getClass()

            class AdaptiveAudioHook:
                @hook_filters(HookFilter.Condition("param.thisObject != null"))
                def after_hooked_method(hookSelf, param):
                    try:
                        audioClass.getMethod("applyAdaptiveWidth", objClass).invoke(None, param.thisObject)
                    except Exception as ex:
                        e(f"[hook_setup] HookSetup.AdaptiveAudioHook.hookAdaptiveAudio.after_hooked_method: method lookup failed: {ex}")
                        pass

            if not self._hookGuard("hook_adaptive_audio_ref"):
                self.hook_adaptive_audio_ref = self.trackHook(self.hook_all_methods(
                    ChatMessageCellClass,
                    "setMessageObject",
                    AdaptiveAudioHook(),
                    priority=50
                ))

        except BaseException as ex:
            e(f"[hook_setup] HookSetup.hookAdaptiveAudio: hook install failed: {ex}")
            pass

    def hookMusicSpeed(self):
        try:
            FragmentContextViewClass = self.resolveClass("org.telegram.ui.Components.FragmentContextView")
            if not FragmentContextViewClass:
                return

            methods = FragmentContextViewClass.getClass().getDeclaredMethods()
            for m in methods:
                if m.getName() == "checkPlayer" and len(m.getParameterTypes()) == 1:
                    if not self._hookGuard("hook_music_speed_control_ref"):
                        self.hook_music_speed_control_ref = self.trackHook(self.hook_method(m, MusicSpeedButtonHook(self)))
                    break
        except BaseException as ex:
            e(f"[hook_setup] HookSetup.hookMusicSpeed: hook install failed: {ex}")
            pass

    def hookGifMenu(self):
        try:
            from core.dexloader import dexBytes as resolveDexBytes
            from core.dexloader import makeLoader
            from org.telegram.ui.ActionBar import ActionBarMenuItem

            ContentPreviewViewer = self.resolveClass("org.telegram.ui.ContentPreviewViewer")
            if not ContentPreviewViewer:
                return
            dexData = resolveDexBytes("classes5.dex")
            appLoader = ContentPreviewViewer.getClass().getClassLoader()
            loader = makeLoader(dexData, appLoader)
            gifMenuClass = loader.loadClass("com.quanta.gif.QuantaGifMenu")
            gifActionsClass = loader.loadClass("com.quanta.gif.QuantaGifActions")
            objClass = jclass("java.lang.Object").getClass()
            setSpoilerMethod = gifActionsClass.getMethod("setSpoilerFlag")
            applySpoilerMethod = gifActionsClass.getMethod("applySpoilerToParams", objClass)
            pluginRef = weakref.ref(self)

            SHOW_SHEET_RUNNABLE = self.resolveClass("org.telegram.ui.ContentPreviewViewer$1")
            if not SHOW_SHEET_RUNNABLE:
                d("GifMenu: ContentPreviewViewer$1 not found")
                return

            class GifMenuHook:
                @hook_filters(HookFilter.Condition("param.thisObject != null"))
                def after_hooked_method(hookSelf, param):
                    try:
                        plugin = pluginRef()
                        if not plugin:
                            return
                        viewer = get_private_field(param.thisObject, "this$0")
                        if not viewer:
                            return
                        MessageObject = plugin.resolveClass("org.telegram.messenger.MessageObject")
                        document = get_private_field(viewer, "currentDocument")
                        if not document:
                            return
                        isGif = MessageObject.isGifDocument(document)
                        if not isGif:
                            return
                        popupWindow = get_private_field(viewer, "popupWindow")
                        if not popupWindow:
                            return
                        previewMenu = popupWindow.getContentView()
                        if not previewMenu:
                            return
                        delegate = get_private_field(viewer, "delegate")
                        if not delegate:
                            return
                        insertMethod = gifMenuClass.getMethod("insertSpoilerItem", objClass, objClass, objClass, objClass)
                        try:
                            result = insertMethod.invoke(None, viewer, previewMenu, delegate, document)
                        except Exception as ex:
                            d("GifMenu: insert failed {e}".format(e=ex))
                    except Exception as ex:
                        d("GifMenu: failed {e}".format(e=ex))

            self.hookByName("org.telegram.ui.ContentPreviewViewer$1", "run", GifMenuHook(), "hook_gif_menu_java_ref", argCount=0)

            class GifSpoilerParamsHook:
                @hook_filters(HookFilter.Condition("param.thisObject != null"))
                def before_hooked_method(hookSelf, param):
                    try:
                        if len(param.args) > 0 and param.args[0]:
                            applySpoilerMethod.invoke(None, param.args[0])
                    except Exception as ex:
                        e(f"[hook_setup] HookSetup.GifSpoilerParamsHook.hookGifMenu.before_hooked_method: method invoke failed: {ex}")
                        pass
            self.hookByName("org.telegram.messenger.SendMessagesHelper", "sendMessage", GifSpoilerParamsHook(), "hook_gif_spoiler_params_ref", argCount=1)
        except Exception as ex:
            e(f"[hook_setup] HookSetup.hookGifMenu: hook install failed: {ex}")
            pass

    def hookSavedChat(self):
        pluginRef = weakref.ref(self)

        class CustomSavedMessagesHook:
            @hook_filters(HookFilter.Condition("param.thisObject != null"))
            def before_hooked_method(self, param):
                plugin = pluginRef()
                if plugin and len(param.args) >= 6:
                    clientId = param.thisObject.getUserConfig().getClientUserId()
                    if param.args[5] == clientId:
                        try:
                            customId = int(settings.get("custom_saved_chat_id", 0) or 0)
                        except Exception:
                            customId = 0
                        if customId != 0 and customId != clientId:
                            param.args[5] = customId
                            plugin.customSavedRedirectId = customId

        if not self.hookByName("org.telegram.ui.ChatActivity", "forwardMessages", CustomSavedMessagesHook(), "hook_custom_saved_messages_ref", argCount=7):
            return
        self.hookSavedBulletin(pluginRef)

    def hookSavedBulletin(self, pluginRef):
        try:
            class CustomSavedBulletinHook:
                @hook_filters(HookFilter.Condition("param.thisObject != null"))
                def before_hooked_method(self, param):
                    plugin = pluginRef()
                    if plugin and getattr(plugin, "customSavedRedirectId", 0):
                        param.setResult(False)
            self.hookByName("org.telegram.ui.Components.BulletinFactory", "showForwardedBulletinWithTag", CustomSavedBulletinHook(), "hook_custom_saved_bulletin_ref", argCount=2)
            class CustomSavedUndoHook:
                @hook_filters(HookFilter.Condition("param.thisObject != null"))
                def before_hooked_method(self, param):
                    plugin = pluginRef()
                    if plugin and len(param.args) >= 2:
                        redirectId = getattr(plugin, "customSavedRedirectId", 0)
                        if redirectId and int(param.args[1]) == 53:
                            param.args[0] = redirectId
                            plugin.customSavedRedirectId = 0
            self.hookByName("org.telegram.ui.Components.UndoView", "showWithAction", CustomSavedUndoHook(), "hook_custom_saved_undo_ref", argCount=6)
        except Exception as ex:
            e(f"[hook_setup] HookSetup.hookSavedBulletin: hook install failed: {ex}")
            pass

    def hookSleepTimer(self):
        try:
            from tweaks.hooksMessages import SleepTimerCaptureHook, SleepTimerMenuHook, SleepTimerOptionsHook
            AudioPlayerAlert = find_class("org.telegram.ui.Components.AudioPlayerAlert")
            if not AudioPlayerAlert:
                return
            Context = jclass("android.content.Context")
            Theme_ResourcesProvider = jclass("org.telegram.ui.ActionBar.Theme$ResourcesProvider")

            constructor = AudioPlayerAlert.getClass().getDeclaredConstructor(Context, Theme_ResourcesProvider)
            constructor.setAccessible(True)
            if not self._hookGuard("hook_sleep_timer_ref"):
                self.hook_sleep_timer_ref = self.trackHook(self.hook_method(constructor, SleepTimerCaptureHook(self)))

            try:
                self.hookByName("org.telegram.ui.Components.AudioPlayerAlert", "showMenuOptions", SleepTimerMenuHook(self), "hook_sleep_timer_menu_ref", argCount=1)
            except Exception as ex:
                e(f"sleep_timer: failed to hook showMenuOptions: {ex}")

            try:
                if not self.hookByName("org.telegram.ui.Components.ItemOptions", "show", SleepTimerOptionsHook(self), "hook_sleep_timer_show_ref", argCount=0):
                    e("sleep_timer: failed to hook ItemOptions.show")
            except Exception as ex:
                e(f"sleep_timer: failed to hook ItemOptions.show: {ex}")
        except Exception as ex:
            e(f"sleep_timer hook setup failed: {ex}")

    def hookChatSound(self):
        try:
            self.hookByName("org.telegram.messenger.NotificationsController", "playInChatSound", ChatSoundHook(self), "hook_play_sound_ref", argCount=0)
        except Exception as ex:
            e(f"[hook_setup] HookSetup.hookChatSound: hook install failed: {ex}")
            pass

    def hookSoundLoad(self):
        try:
            self.hookByName("android.media.SoundPool", "load", IosSoundLoadHook(self), "hook_soundpool_load_ref", argCount=3)
        except Exception as ex:
            e(f"[hook_setup] HookSetup.hookSoundLoad: hook install failed: {ex}")
            pass

    def ensureIosSound(self):
        try:
            from core.dexstore import assetPath
            self.iosSoundPath = assetPath("custom_received.mp3")
        except Exception as ex:
            e(f"[hook_setup] HookSetup.ensureIosSound: file io failed: {ex}")
            pass

    def hookPinnedReactions(self):
        try:
            self.hookByName("org.telegram.ui.Components.ReactionsContainerLayout", "setVisibleReactionsList", PinnedReactionsHook(self), "hook_reactions_container_ref", argCount=2)
        except Exception as ex:
            e(f"[hook_setup] HookSetup.hookPinnedReactions: hook install failed: {ex}")
            pass
