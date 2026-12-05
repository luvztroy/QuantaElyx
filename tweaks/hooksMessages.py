import traceback
import os
import weakref
import time
from typing import Any
from base_plugin import MethodHook, hook_filters, HookFilter
from elyx import gen
import store as settings
from hook_utils import find_class, get_private_field
from java import jclass
from java.util.concurrent.atomic import AtomicBoolean
from client_utils import get_last_fragment, send_message
from android_utils import OnClickListener
from android.view import View, ViewGroup
from android.widget import TextView, LinearLayout
from org.telegram.messenger import AndroidUtilities
from org.telegram.messenger import SendMessagesHelper
from org.telegram.tgnet import TLRPC
from org.telegram.ui import ChatActivity, LaunchActivity
from core.qlog import d, i, e
from core.utils import getString


class SendConfirmationHook:
    def __init__(self, plugin):
        self.plugin = plugin

    @hook_filters(HookFilter.ArgumentNotNull(0))
    def before_hooked_method(self, param: Any):
        try:
            plugin = self.plugin
            if not plugin:
                return
            cls = plugin.confirmationClass()
            if cls is None:
                return
            HashMap = jclass("java.util.HashMap")
            settings = HashMap()
            for key in ["confirm_stickers", "confirm_commands", "confirm_round_video",
                        "confirm_video_file", "confirm_photo", "confirm_document", "confirm_gif",
                        "confirm_voice"]:
                settings.put(key, bool(plugin.gated(key, False)))
            m = cls.getMethod("onBeforeSendMessage", jclass("java.lang.Object"), jclass("java.util.Map"))
            m.invoke(None, param, settings)
        except Exception as ex:
            e(f"[hooks_messages] send confirmation failed: {ex}")
            pass


starFilterMethodsCache = None


def starFilterMethods():
    global starFilterMethodsCache
    if starFilterMethodsCache is None:
        try:
            from tweaks.hooksMisc import StarFilter
            cls = StarFilter.loadClass()
            if cls is not None:
                booleanType = jclass("java.lang.Boolean").TYPE
                listClass = jclass("java.util.List").getClass()
                starFilterMethodsCache = {
                    'setEnabled': cls.getMethod("setEnabled", booleanType),
                    'filterContainer': cls.getMethod("filterContainer", jclass("java.lang.Object").getClass()),
                    'filterVisibleReactions': cls.getMethod("filterVisibleReactions", listClass),
                    'filterReactionCounts': cls.getMethod("filterReactionCounts", listClass),
                    'clearHasStar': cls.getMethod("clearHasStar", jclass("java.lang.Object").getClass()),
                }
        except Exception as ex:
            e(f"[starfilter] starFilterMethods failed: {ex}")
    return starFilterMethodsCache


class StarReactionMenuHook:
    def __init__(self, plugin):
        self.pluginRef = weakref.ref(plugin)

    @hook_filters(HookFilter.Condition("param.thisObject != null"))
    def before_hooked_method(self, param):
        try:
            plugin = self.pluginRef()
            if not plugin:
                return
            if not plugin.gated("hide_star_reaction", False):
                return
            hideLocation = settings.get("star_reaction_hide_location", 0)
            if hideLocation not in [0, 2]:
                return
            container = param.thisObject
            if container is None:
                return
            filterClass = starFilterMethods()
            if filterClass is not None:
                filterClass['setEnabled'].invoke(None, True)
                filterClass['filterContainer'].invoke(None, container)
        except BaseException as ex:
            e(f"[hooks_messages] hide star reaction failed: {ex}")
            pass


class StarReactionListHook:
    def __init__(self, plugin):
        self.plugin = plugin

    @hook_filters(HookFilter.ArgumentNotNull(0))
    def before_hooked_method(self, param):
        try:
            if not self.plugin.gated("hide_star_reaction", False):
                return
            hideLocation = settings.get("star_reaction_hide_location", 0)
            if hideLocation not in [0, 2]:
                return
            reactionsList = param.args[0]
            if reactionsList is None or reactionsList.size() == 0:
                return
            filterClass = starFilterMethods()
            if filterClass is not None:
                filterClass['setEnabled'].invoke(None, True)
                filtered = filterClass['filterVisibleReactions'].invoke(None, reactionsList)
                if filtered != reactionsList:
                    param.args[0] = filtered
        except BaseException as ex:
            e(f"[hooks_messages] hide star reaction list failed: {ex}")
            pass


hideStarGradientEnabled = AtomicBoolean(False)


class StarBadgeClearHook:
    def __init__(self, plugin):
        self.plugin = plugin
        self.cleared = set()

    @hook_filters(HookFilter.Condition("param.thisObject != null"), HookFilter.Condition("object.get()", hideStarGradientEnabled))
    def before_hooked_method(self, param):
        try:
            container = param.thisObject
            if container is None:
                return
            cid = id(container)
            if cid in self.cleared:
                return
            try:
                if container.getVisibility() != 0:
                    return
            except BaseException as ex:
                d(f"[hooks_messages] star badge visibility probe failed: {ex}")
                pass
            filterClass = starFilterMethods()
            if filterClass is not None:
                filterClass['setEnabled'].invoke(None, True)
                filterClass['clearHasStar'].invoke(None, container)
                self.cleared.add(cid)
                if len(self.cleared) > 100:
                    self.cleared.clear()
        except BaseException as ex:
            e(f"[hooks_messages] clear star badge failed: {ex}")
            pass


class StarReactionCountsHook:
    def __init__(self, plugin):
        self.pluginRef = weakref.ref(plugin)

    @hook_filters(HookFilter.ArgumentNotNull(0))
    def before_hooked_method(self, param):
        try:
            plugin = self.pluginRef()
            if not plugin:
                return
            if not plugin.gated("hide_star_reaction", False):
                return
            hideCells = plugin.gated("star_reaction_hide_cells", False)
            if not hideCells:
                return
            messageObject = param.args[0] if len(param.args) > 0 else None
            if messageObject is None:
                return
            try:
                reactions = messageObject.messageOwner.reactions
                if reactions is None:
                    return
                originalResults = reactions.results
                if originalResults is None:
                    return
                filterClass = starFilterMethods()
                if filterClass is not None:
                    filterClass['setEnabled'].invoke(None, True)
                    filtered = filterClass['filterReactionCounts'].invoke(None, originalResults)
                    if filtered != originalResults:
                        reactions.results = filtered
            except BaseException as ex:
                e(f"[hooks_messages] filter reaction counts failed: {ex}")
                pass
        except BaseException as ex:
            e(f"[hooks_messages] hide star reaction cells failed: {ex}")
            pass


class DownloadVisibilityHook:
    def __init__(self, plugin):
        d("DownloadVisibilityHook.__init__: called")
        self.pluginRef = weakref.ref(plugin)

    @hook_filters(HookFilter.Condition("param.thisObject != null"))
    def before_hooked_method(self, param):
        try:
            plugin = self.pluginRef()
            if plugin and plugin.gated("always_show_download_manager", False):
                param.setResult(True)
        except Exception as ex:
            e("DownloadVisibilityHook.before_hooked_method failed: {ex}".format(ex=ex))
            pass


class TypingInsteadStickerHook:
    def __init__(self, plugin):
        d("TypingInsteadStickerHook.__init__: called")
        self.pluginRef = weakref.ref(plugin)

    @hook_filters(HookFilter.Condition("param.thisObject != null"))
    def before_hooked_method(self, param):
        try:
            plugin = self.pluginRef()
            if not plugin or not plugin.gated("typing_instead_sticker", False):
                return

            if len(param.args) < 3:
                return

            action = param.args[2]
            if action == 10:
                from java.lang import Integer
                param.args[2] = Integer(0)
        except Exception as ex:
            e(f"[hooks_messages] typing instead of sticker failed: {ex}")
            pass


class RecordStopConfirmationHook:
    def __init__(self, plugin):
        self.pluginRef = weakref.ref(plugin)

    @hook_filters(HookFilter.Condition("param.thisObject != null"))
    def before_hooked_method(self, param):
        try:
            plugin = self.pluginRef()
            if not plugin:
                return
            if not plugin.gated("confirm_voice", False):
                return
            cls = plugin.confirmationClass()
            if cls is None:
                return
            send = int(param.args[0]) if param.args[0] is not None else 0
            m = cls.getMethod("onBeforeRecordStop", jclass("java.lang.Object"), jclass("java.lang.Integer").TYPE)
            blocked = m.invoke(None, param.thisObject, send)
            if blocked:
                param.setResult(None)
        except Exception as ex:
            e(f"[hooks_messages] record stop confirmation failed: {ex}")
            pass


def clearPlaylistIfPlaying(mediaController, methodName):
    cls = mediaController.getClass()
    playingField = cls.getDeclaredField("playingMessageObject")
    playingField.setAccessible(True)
    playingMessage = playingField.get(mediaController)
    if not playingMessage:
        return
    check = getattr(playingMessage, methodName, None)
    if check is None or not check():
        return
    playlistField = cls.getDeclaredField("voiceMessagesPlaylist")
    playlistField.setAccessible(True)
    playlist = playlistField.get(mediaController)
    if playlist and playlist.size() > 1:
        playlistField.set(mediaController, None)
        playlistMapField = cls.getDeclaredField("voiceMessagesPlaylistMap")
        playlistMapField.setAccessible(True)
        playlistMapField.set(mediaController, None)


class VoiceAutoplayStopHook:
    def __init__(self, plugin):
        d("VoiceAutoplayStopHook.__init__: called")
        self.pluginRef = weakref.ref(plugin)

    @hook_filters(HookFilter.Condition("param.thisObject != null"), HookFilter.ArgumentIsTrue(2))
    def before_hooked_method(self, param):
        try:
            if not param.args[2]:
                return
            mediaController = param.thisObject
            if mediaController is None:
                return
            try:
                clearPlaylistIfPlaying(mediaController, "isVoice")
            except Exception as ex:
                e("VoiceAutoplayStopHook.before_hooked_method failed: {ex}".format(ex=ex))
                pass
        except Exception as ex:
            e("VoiceAutoplayStopHook.before_hooked_method failed: {ex}".format(ex=ex))
            pass


class VideoAutoplayStopHook:
    def __init__(self, plugin):
        d("VideoAutoplayStopHook.__init__: called")
        self.pluginRef = weakref.ref(plugin)

    @hook_filters(HookFilter.Condition("param.thisObject != null"), HookFilter.ArgumentIsTrue(2))
    def before_hooked_method(self, param):
        try:
            if not param.args[2] or not param.thisObject:
                return
            try:
                clearPlaylistIfPlaying(param.thisObject, "isRoundVideo")
            except:
                e("VideoAutoplayStopHook.before_hooked_method failed")
                pass
        except:
            e("VideoAutoplayStopHook.before_hooked_method failed")
            pass


class ForwardConfirmationHook:
    def __init__(self, plugin, reflectedMethod):
        self.pluginRef = weakref.ref(plugin)
        self.reflectedMethod = reflectedMethod

    @hook_filters(HookFilter.Condition("param.thisObject != null"))
    def before_hooked_method(self, param):
        try:
            plugin = self.pluginRef()
            if not plugin:
                return
            if not plugin.gated("confirm_forward", False):
                return
            cls = plugin.confirmationClass()
            if cls is None:
                return
            m = cls.getMethod("onBeforeForward", jclass("java.lang.Object"), jclass("[Ljava.lang.Object;"), jclass("java.lang.Object"))
            blocked = m.invoke(None, param.thisObject, param.args, self.reflectedMethod)
            if blocked:
                param.setResult(None)
            return
        except Exception as ex:
            e(f"[hooks_messages] forward confirmation failed: {ex}")
            pass


class JoinConfirmationHook:
    def __init__(self, plugin):
        self.pluginRef = weakref.ref(plugin)

    @hook_filters(HookFilter.Condition("param.thisObject != null"))
    def after_hooked_method(self, param: Any):
        try:
            plugin = self.pluginRef()
            if not plugin:
                return
            if not plugin.gated("confirm_join_chat", False):
                return
            chatActivity = param.thisObject
            if not chatActivity:
                return
            cls = plugin.confirmationClass()
            if cls is None:
                return
            chatCls = plugin.resolveClass("org.telegram.ui.ChatActivity").getClass()
            fkey = (chatCls.getName(), "bottomOverlayChatText")
            overlayField = plugin.fieldCache.get(fkey)
            if overlayField is None:
                try:
                    overlayField = chatCls.getDeclaredField("bottomOverlayChatText")
                    overlayField.setAccessible(True)
                    plugin.fieldCache[fkey] = overlayField
                except Exception:
                    overlayField = None
            overlayView = overlayField.get(chatActivity) if overlayField else None
            if not overlayView:
                return
            m = cls.getMethod("wrapJoinClickListener", jclass("java.lang.Object"), jclass("java.lang.Object"))
            m.invoke(None, chatActivity, overlayView)
        except Exception as ex:
            pass
            e("JoinConfirmationHook.after_hooked_method failed: {ex}".format(ex=ex))
            pass


RIGHT_DURATION = 99901

def showDurationSheet(context, onDurationSelected, plugin):
    try:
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
        from client_utils import get_last_fragment
        from core.utils import getString
        now = int(time.time())
        options = [
            (getString("duration_forever", "Forever"), 0),
            (getString("duration_day", "1 day"), now + 86400),
            (getString("duration_week", "1 week"), now + 7 * 86400),
            (getString("duration_month", "1 month"), now + 30 * 86400),
            (getString("duration_custom", "Custom"), -1),
        ]
        fragment = get_last_fragment()
        provider = fragment.getResourceProvider() if fragment is not None else None
        pending = [0]
        bottomSheet = BottomSheet(context, False, provider)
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
        titleView.setText(getString("duration_title", "Ban Duration"))
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20)
        titleView.setTypeface(AndroidUtilities.bold())
        titleView.setTextColor(Theme.getColor(Theme.key_dialogTextBlack))
        contentLayout.addView(titleView, LayoutHelper.createLinear(-1, -2, Gravity.TOP, 16, 0, 16, 0))
        card = LinearLayout(context)
        card.setOrientation(LinearLayout.VERTICAL)
        card.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(14), Theme.getColor(Theme.key_windowBackgroundWhite)))
        contentLayout.addView(card, LayoutHelper.createLinear(-1, -2, Gravity.TOP, 16, 16, 16, 0))
        radioCells = []
        sheetHolder = [None]
        for idx, (label, duration) in enumerate(options):
            radio = RadioCell(context)
            radio.setText(str(label), idx == pending[0], False)
            radioCells.append(radio)
            def onPick(v, i=idx, d=duration):
                try:
                    v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                except Exception:
                    pass
                if d == -1:
                    try:
                        if sheetHolder[0]:
                            sheetHolder[0].dismiss()
                    except Exception:
                        pass
                    showDatePicker(context, onDurationSelected, plugin)
                    return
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
                onDurationSelected(options[pending[0]][1])
            except Exception as ex:
                e(f"[hooks_messages] duration selection failed: {ex}")
            try:
                bottomSheet.dismiss()
            except Exception:
                pass
        saveView.setOnClickListener(OnClickListener(onSave))
        footer.addView(saveView, LayoutHelper.createLinear(-1, 50, Gravity.CENTER_VERTICAL, 0, 0, 0, 0))
        bottomSheet.setCustomView(root)
        sheetHolder[0] = bottomSheet
        bottomSheet.show()
    except Exception as ex:
        if plugin:
            plugin.log(f"Duration selector failed: {ex}")


def showDatePicker(context, onDurationSelected, plugin):
    try:
        from core.utils import getString
        AlertsCreator = jclass("org.telegram.ui.Components.AlertsCreator")
        delegateIface = AlertsCreator.ScheduleDatePickerDelegate
        def didSelectDate(notify, scheduleDate, scheduleRepeatPeriod):
            try:
                onDurationSelected(int(scheduleDate))
            except Exception as ex:
                e(f"[hooks_messages] duration date selection failed: {ex}")
                pass
        DateSelection = gen(delegateIface, "didSelectDate")
        titleText = getString("duration_title", "Ban Duration")
        target = None
        for m in AlertsCreator.getClass().getDeclaredMethods():
            if m.getName() == "createScheduleDatePickerDialog":
                pt = m.getParameterTypes()
                if len(pt) == 7 and pt[1].getName() == "java.lang.String":
                    target = m
                    break
        if target is None:
            raise Exception("forcedTitle overload not found")
        target.setAccessible(True)
        builder = target.invoke(None, context, titleText, 0, -1, True, DateSelection(didSelectDate), None)
        sheet = builder.create()
        try:
            adjustDatePicker(sheet, plugin)
        except Exception as ex:
            d(f"[hooks_messages] adjust date picker call failed: {ex}")
            pass
        sheet.show()
    except Exception as ex:
        if plugin:
            plugin.log(f"Custom date picker failed: {ex}")


def adjustDatePicker(sheet, plugin):
    try:
        from android.widget import Button
        def renamePickerButtons(view):
            try:
                if isinstance(view, (TextView, Button)):
                    text = str(view.getText())
                    if "schedul" in text.lower():
                        view.setText(getString("set_duration", "Set Duration"))
                viewClass = view.getClass().getName()
                if "RLottieImageView" in viewClass:
                    view.setVisibility(View.GONE)
                    return False
                if isinstance(view, ViewGroup):
                    for i in range(view.getChildCount()):
                        renamePickerButtons(view.getChildAt(i))
            except Exception as ex:
                d(f"[hooks_messages] rename picker buttons failed: {ex}")
                pass
            return False
        try:
            container = sheet.getContainer()
            if container:
                renamePickerButtons(container)
        except Exception as ex:
            d(f"[hooks_messages] date picker container rename failed: {ex}")
            pass
    except Exception as ex:
        d(f"[hooks_messages] adjust date picker failed: {ex}")
        pass


class BanDurationRowHook:
    def __init__(self, plugin):
        d("BanDurationRowHook.__init__: called")
        self.pluginRef = weakref.ref(plugin)
    
    @hook_filters(HookFilter.Condition("param.thisObject != null"), HookFilter.ArgumentNotNull(0))
    def after_hooked_method(self, param):
        d("BanDurationRowHook.after_hooked_method: called")
        try:
            sheetInstance = param.thisObject
            items = param.args[0]
            banOrRestrict = get_private_field(sheetInstance, 'banOrRestrict')
            restrict = get_private_field(sheetInstance, 'restrict')
            bannedRights = get_private_field(sheetInstance, 'bannedRights')
            
            if banOrRestrict and bannedRights:
                checks = get_private_field(banOrRestrict, 'checks')
                if checks and (checks[0] or restrict):
                    plugin = self.pluginRef()
                    if not plugin:
                        return
                    UItem = plugin.resolveClass("org.telegram.ui.Components.UItem")
                    LocaleController = plugin.resolveClass("org.telegram.messenger.LocaleController")
                    RString = plugin.resolveClass("org.telegram.messenger.R$string")
                    
                    if bannedRights.until_date == 0 or abs(bannedRights.until_date - int(time.time())) > 10 * 365 * 24 * 60 * 60:
                        value = LocaleController.getString("UserRestrictionsUntilForever", RString.UserRestrictionsUntilForever)
                    else:
                        value = LocaleController.formatDateForBan(bannedRights.until_date)
                    
                    durationItem = UItem.asButton(
                        RIGHT_DURATION,
                        LocaleController.getString("UserRestrictionsDuration", RString.UserRestrictionsDuration),
                        value
                    )
                    items.add(durationItem)
                    
        except Exception as ex:
            e("BanDurationRowHook.after_hooked_method failed: {ex}".format(ex=ex))
            plugin = self.pluginRef()
            if plugin:
                plugin.log(f"Error adding duration item: {ex}")


class BanDurationPickerHook:
    def __init__(self, plugin):
        d("BanDurationPickerHook.__init__: called")
        self.pluginRef = weakref.ref(plugin)
    
    @hook_filters(HookFilter.Condition("param.thisObject != null"), HookFilter.ArgumentNotNull(0))
    def before_hooked_method(self, param):
        try:
            sheetInstance = param.thisObject
            item = param.args[0]
            
            if item.id == RIGHT_DURATION:
                context = sheetInstance.getContext()
                
                bannedRights = get_private_field(sheetInstance, 'bannedRights')
                adapter = get_private_field(sheetInstance, 'adapter')
                
                def onDurationSelected(duration):
                    if bannedRights:
                        bannedRights.until_date = duration
                        if adapter:
                            adapter.update(True)
                
                plugin = self.pluginRef()
                showDurationSheet(context, onDurationSelected, plugin)
                param.setResult(None)
                return
                
        except Exception as ex:
            e("BanDurationPickerHook.before_hooked_method failed: {ex}".format(ex=ex))
            plugin = self.pluginRef()
            if plugin:
                plugin.log(f"Error handling duration click: {ex}")


sleepTimerInMenu = False
sleepTimerAlert = None

class SleepTimerCaptureHook(MethodHook):
    def __init__(self, plugin):
        self.pluginRef = weakref.ref(plugin)
        MethodHook.__init__(self)
    
    @hook_filters(HookFilter.Condition("param.thisObject != null"))
    def after_hooked_method(self, param):
        try:
            global sleepTimerAlert
            sleepTimerAlert = param.thisObject
        except Exception as ex:
            e(f"[hooks_messages] sleep timer capture failed: {ex}")
            pass


class SleepTimerMenuHook(MethodHook):
    def __init__(self, plugin):
        self.pluginRef = weakref.ref(plugin)
        MethodHook.__init__(self)
    
    @hook_filters(HookFilter.Condition("param.thisObject != null"))
    def before_hooked_method(self, param):
        global sleepTimerInMenu, sleepTimerAlert
        sleepTimerInMenu = True
        try:
            sleepTimerAlert = param.thisObject
        except Exception as ex:
            e(f"[hooks_messages] sleep timer menu failed: {ex}")
            pass
    
    @hook_filters(HookFilter.Condition("param.thisObject != null"))
    def after_hooked_method(self, param):
        global sleepTimerInMenu
        sleepTimerInMenu = False


class SleepTimerOptionsHook(MethodHook):
    def __init__(self, plugin):
        self.pluginRef = weakref.ref(plugin)
        MethodHook.__init__(self)
    
    @hook_filters(HookFilter.Condition("param.thisObject != null"))
    def before_hooked_method(self, param):
        global sleepTimerInMenu, sleepTimerAlert
        if not sleepTimerInMenu:
            return
        try:
            plugin = self.pluginRef()
            if not plugin or not plugin.gated("enable_sleep_timer", False):
                return
            alert = sleepTimerAlert
            if alert is None:
                return
            itemOptions = param.thisObject
            cls = plugin.sleepTimerClass()
            if cls is None:
                return
            m = cls.getMethod("onItemOptionsShowing", jclass("java.lang.Object"), jclass("java.lang.Object"))
            m.invoke(None, alert, itemOptions)
        except Exception as ex:
            e(f"SleepTimerOptionsHook failed: {ex}")


class MusicSpeedButtonHook:
    def __init__(self, plugin):
        d("MusicSpeedButtonHook.__init__: called")
        self.plugin = plugin
        self.isMusicField = None
        self.playbackButtonField = None
        self.titleTextViewField = None
        self.subtitleTextViewField = None
    
    @hook_filters(HookFilter.Condition("param.thisObject != null"))
    def after_hooked_method(self, param):
        d("MusicSpeedButtonHook.after_hooked_method: called")
        try:
            instance = param.thisObject
            if self.isMusicField is None or self.playbackButtonField is None:
                c = instance.getClass()
                while c is not None and not c.getName().endswith(".FragmentContextView"):
                    c = c.getSuperclass()
                
                if not c:
                    return
                self.isMusicField = c.getDeclaredField("isMusic")
                self.isMusicField.setAccessible(True)
                self.playbackButtonField = c.getDeclaredField("playbackSpeedButton")
                self.playbackButtonField.setAccessible(True)
                try:
                    self.titleTextViewField = c.getDeclaredField("titleTextView")
                    self.titleTextViewField.setAccessible(True)
                except Exception as ex:
                    e(f"[hooks_messages] title text view field failed: {ex}")
                    pass
                try:
                    self.subtitleTextViewField = c.getDeclaredField("subtitleTextView")
                    self.subtitleTextViewField.setAccessible(True)
                except Exception as ex:
                    e(f"[hooks_messages] subtitle text view field failed: {ex}")
                    pass
            isMusic = self.isMusicField.getBoolean(instance)
            btn = self.playbackButtonField.get(instance)
            if isMusic and btn is not None:
                if btn.getVisibility() != 0:
                    btn.setVisibility(0)
                if btn.getAlpha() < 1.0:
                    btn.setAlpha(1.0)
                if not btn.isEnabled():
                    btn.setEnabled(True)
                
                speedBtnWidth = AndroidUtilities.dp(36)
                for field in (self.titleTextViewField, self.subtitleTextViewField):
                    try:
                        if field is not None:
                            view = field.get(instance)
                            if view is not None:
                                currentRight = view.getPaddingRight()
                                if currentRight < speedBtnWidth:
                                    view.setPadding(
                                        view.getPaddingLeft(),
                                        view.getPaddingTop(),
                                        currentRight + speedBtnWidth + AndroidUtilities.dp(8),
                                        view.getPaddingBottom()
                                    )
                    except Exception as ex:
                        e("MusicSpeedButtonHook.after_hooked_method failed: {ex}".format(ex=ex))
                        pass

                try:
                    methods = instance.getClass().getDeclaredMethods()
                    for m in methods:
                        if m.getName() == "updatePlaybackButton" and len(m.getParameterTypes()) == 1:
                            m.setAccessible(True)
                            m.invoke(instance, False)
                            break
                except Exception as ex:
                    e("MusicSpeedButtonHook.after_hooked_method failed: {ex}".format(ex=ex))
                    pass
                    
        except Exception as ex:
            e("MusicSpeedButtonHook.after_hooked_method failed: {ex}".format(ex=ex))
            pass


class ForwardCommentCaptureHook:
    def __init__(self, plugin):
        self.pluginRef = weakref.ref(plugin)

    @hook_filters(HookFilter.ArgumentNotNull(2))
    def before_hooked_method(self, param):
        try:
            plugin = self.pluginRef()
            if not plugin:
                return
            enabled = plugin.gated("send_comments_after_forward", False)
            if not enabled:
                return
            message = param.args[2]
            msgStr = str(message) if message else ""
            if not msgStr:
                return
            dids = param.args[1]
            didList = []
            if dids is not None:
                try:
                    size = dids.size()
                    for i in range(size):
                        didList.append(dids.get(i))
                except Exception as ex:
                    i(f"[fwdcomment] dids convert failed: {ex}")
                    return
            if not hasattr(plugin, 'fwdSavedStack'):
                plugin.fwdSavedStack = []
            plugin.fwdSavedStack.append((msgStr, didList, param.thisObject.getCurrentAccount()))
            param.args[2] = None
        except Exception as ex:
            i(f"[fwdcomment] BEFORE ERROR: {ex}\n{traceback.format_exc()}")

    def after_hooked_method(self, param):
        try:
            plugin = self.pluginRef()
            if not plugin:
                return
            stack = getattr(plugin, 'fwdSavedStack', [])
            if not stack:
                return
            msgStr, didList, account = stack.pop()
            helper = SendMessagesHelper.getInstance(account)
            sent = 0
            for did in didList:
                try:
                    dialogId = did.dialogId if hasattr(did, 'dialogId') else int(str(did))
                    params = SendMessagesHelper.SendMessageParams.of(
                        msgStr, dialogId, None, None, None, True,
                        None, None, None, True, 0, 0, None, False)
                    plugin.fwdInchatBypass = True
                    try:
                        helper.sendMessage(params)
                    finally:
                        plugin.fwdInchatBypass = False
                    sent += 1
                except Exception as ex:
                    i(f"[fwdcomment] send failed for one: {ex}")
        except Exception as ex:
            i(f"[fwdcomment] AFTER ERROR: {ex}\n{traceback.format_exc()}")


class ForwardCommentGateHook:
    def __init__(self, plugin):
        self.pluginRef = weakref.ref(plugin)

    @hook_filters(HookFilter.Condition("param.thisObject != null"), HookFilter.ArgumentNotNull(0))
    def before_hooked_method(self, param):
        try:
            plugin = self.pluginRef()
            if not plugin or not plugin.gated("send_comments_after_forward", False):
                return
            if getattr(plugin, 'fwdInchatBypass', False):
                return
            params = param.args[0]
            message = getattr(params, "message", "")
            if not isinstance(message, str) or not message:
                return
            if getattr(params, 'replyToStoryItem', None) is not None:
                return
            try:
                from org.telegram.ui.Components import ShareAlert
                fragment = LaunchActivity.getLastFragment()
                if fragment is None:
                    return
                isForward = False
                if isinstance(fragment, ChatActivity):
                    preview = get_private_field(fragment, "messagePreviewParams")
                    if preview is not None:
                        forward = getattr(preview, "forwardMessages", None)
                        if forward is not None:
                            messages = getattr(forward, "messages", None)
                            try:
                                hasForward = messages is not None and not messages.isEmpty()
                            except:
                                hasForward = False
                            if hasForward:
                                isForward = True
                    if not isForward:
                        visibleDialog = get_private_field(fragment, "visibleDialog")
                        if visibleDialog is not None and isinstance(visibleDialog, ShareAlert):
                            sending = get_private_field(visibleDialog, "sendingMessageObjects")
                            try:
                                if sending is not None and not sending.isEmpty():
                                    isForward = True
                            except BaseException as ex:
                                d(f"[hooks_messages] forward comment probe failed: {ex}")
                                pass
                if not isForward:
                    return
                if not hasattr(plugin, 'fwdInchatSaved'):
                    plugin.fwdInchatSaved = []
                peer = getattr(params, "peer", 0)
                account = param.thisObject.getCurrentAccount() if hasattr(param.thisObject, 'getCurrentAccount') else 0
                plugin.fwdInchatSaved.append((params, peer, account))
                param.setResult(None)
            except Exception as ex:
                i(f"[fwdcomment] in-chat detect error: {ex}")
        except Exception as ex:
            i(f"[fwdcomment] in-chat hook error: {ex}")


class UnifiedSendMessageHook:
    def __init__(self, plugin):
        self.confirmation = SendConfirmationHook(plugin)
        self.forwardGate = ForwardCommentGateHook(plugin)

    def before_hooked_method(self, param):
        try:
            self.confirmation.before_hooked_method(param)
        except Exception as ex:
            e(f"[hooks_messages] unified send confirmation failed: {ex}")
        try:
            self.forwardGate.before_hooked_method(param)
        except Exception as ex:
            e(f"[hooks_messages] unified send forward gate failed: {ex}")


def flushForwardComments(plugin, clearFirst, failMessage):
    saved = getattr(plugin, 'fwdInchatSaved', [])
    if not saved:
        return
    if clearFirst:
        plugin.fwdInchatSaved = []
    for params, peer, account in saved:
        try:
            plugin.fwdInchatBypass = True
            helper = SendMessagesHelper.getInstance(account)
            helper.sendMessage(params)
        except Exception as ex:
            i(f"[fwdcomment] {failMessage}: {ex}")
        finally:
            plugin.fwdInchatBypass = False
    if not clearFirst:
        plugin.fwdInchatSaved = []


class ForwardCommentSendHook:
    def __init__(self, plugin):
        self.pluginRef = weakref.ref(plugin)

    def after_hooked_method(self, param):
        try:
            plugin = self.pluginRef()
            if not plugin:
                return
            flushForwardComments(plugin, False, "in-chat send failed")
        except Exception as ex:
            i(f"[fwdcomment] forward after error: {ex}")


class ForwardCommentFlushHook:
    def __init__(self, plugin):
        self.pluginRef = weakref.ref(plugin)

    def after_hooked_method(self, param):
        try:
            plugin = self.pluginRef()
            if not plugin:
                return
            flushForwardComments(plugin, True, "send failed")
        except Exception as ex:
            i(f"[fwdcomment] forward list error: {ex}")


class EmojiUpdateBlockHook:
    def before_hooked_method(self, param):
        param.setResult(None)


class ChatSoundHook:
    def __init__(self, plugin):
        self.plugin = plugin

    def vibrate(self, vibrateType):
        try:
            from android.os import Build
            VibrationEffect = jclass("android.os.VibrationEffect")
            ApplicationLoader = self.plugin.resolveClass("org.telegram.messenger.ApplicationLoader")
            context = ApplicationLoader.applicationContext
            vibrator = context.getSystemService("vibrator")
            if vibrator is None:
                return
            try:
                if not vibrator.hasVibrator():
                    return
            except Exception as ex:
                d(f"[hooks_messages] vibrator probe failed: {ex}")
                pass
            sdk = Build.VERSION.SDK_INT
            if vibrateType == 1:
                if sdk >= 29:
                    effect = VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
                    vibrator.cancel()
                    vibrator.vibrate(effect)
            elif vibrateType == 2:
                if sdk >= 28:
                    timings = [75, 10, 5, 10]
                    amplitudes = [5, 20, 90, 20]
                    effect = VibrationEffect.createWaveform(timings, amplitudes, -1)
                    vibrator.cancel()
                    vibrator.vibrate(effect)
            elif vibrateType == 3:
                if sdk >= 26:
                    effect = VibrationEffect.createOneShot(3, VibrationEffect.DEFAULT_AMPLITUDE)
                    vibrator.vibrate(effect, None)
                else:
                    vibrator.vibrate(3)
            elif vibrateType == 4:
                if sdk >= 26:
                    effect = VibrationEffect.createOneShot(200, VibrationEffect.DEFAULT_AMPLITUDE)
                    vibrator.vibrate(effect, None)
                else:
                    vibrator.vibrate(200)
        except Exception as ex:
            e("ChatSoundHook.vibrate failed: {ex}".format(ex=ex))

    @hook_filters(HookFilter.Condition("param.thisObject != null"))
    def before_hooked_method(self, param):
        try:
            SystemClock = jclass("android.os.SystemClock")
            now = SystemClock.elapsedRealtime()
            last = getattr(self.plugin, "lastSoundPlay", 0)
            if abs(now - last) <= 500:
                return
            self.plugin.lastSoundPlay = now
        except Exception as ex:
            e(f"[hooks_messages] chat sound throttle failed: {ex}")
            pass

        setting = settings.get("notification_sound", 1)
        vibrateSetting = settings.get("in_chat_vibration", 0)

        if vibrateSetting != 0:
            self.vibrate(vibrateSetting)

        if setting == 0:
            param.setResult(None)

        if setting == 2:
            try:
                soundPool = get_private_field(param.thisObject, "soundPool")
                if soundPool is None:
                    return
                sampleId = getattr(self.plugin, "iosSoundId", 0)
                if not sampleId:
                    soundPath = getattr(self.plugin, "iosSoundPath", None)
                    if not soundPath or not os.path.exists(soundPath):
                        return
                    sampleId = soundPool.load(soundPath, 1)
                    self.plugin.iosSoundId = sampleId
                soundPool.play(sampleId, 1.0, 1.0, 1, 0, 1.0)
                param.setResult(None)
            except Exception as ex:
                e("ChatSoundHook ios sound failed: {ex}".format(ex=ex))


class IosSoundLoadHook:
    def __init__(self, plugin):
        d("IosSoundLoadHook.__init__: called")
        self.plugin = plugin
    
    @hook_filters(HookFilter.ArgumentNotNull(0), HookFilter.ArgumentNotNull(1))
    def after_hooked_method(self, param):
        d("IosSoundLoadHook.after_hooked_method: called")
        try:
            context = param.args[0]
            resId = param.args[1]
            
            R = find_class("org.telegram.messenger.R")
            if R and resId == R.raw.sound_in:
                setting = settings.get("notification_sound", 1)
                if setting == 2 and os.path.exists(self.plugin.iosSoundPath):
                    soundpool = param.thisObject
                    iosId = soundpool.load(self.plugin.iosSoundPath, 1)
                    self.plugin.soundpoolInstance = soundpool
                    self.plugin.iosSoundId = iosId
                    param.setResult(iosId)
        except Exception as ex:
            e("IosSoundLoadHook.after_hooked_method failed: {ex}".format(ex=ex))
            pass


class PinnedReactionsHook(MethodHook):
    
    def __init__(self, plugin):
        d("PinnedReactionsHook.__init__: called")
        self.plugin = plugin
        MethodHook.__init__(self)
    
    @hook_filters(HookFilter.Condition("param.thisObject != null"), HookFilter.ArgumentNotNull(0))
    def before_hooked_method(self, param):
        try:
            container = param.thisObject
            
            isChannel = self.isChannel(container)
            
            pinnedReactions = self.plugin.getPinnedReactions(isChannel)
            
            if not pinnedReactions:
                return
            
            originalList = param.args[0]
            
            allowedReactionsType = self.allowedReactionsType(isChannel)
            
            starReactions = []
            allowedReactions = []
            for i in range(originalList.size()):
                reaction = originalList.get(i)
                if hasattr(reaction, 'isStar') and reaction.isStar:
                    starReactions.append((i, reaction))
                else:
                    allowedReactions.append(reaction)
            
            ArrayList = jclass("java.util.ArrayList")
            VisibleReaction = jclass("org.telegram.ui.Components.Reactions.ReactionsLayoutInBubble$VisibleReaction")
            newList = ArrayList()

            def toVisibleReaction(pinnedDict):
                try:
                    vr = VisibleReaction()
                    if "emoticon" in pinnedDict and pinnedDict["emoticon"]:
                        vr.emojicon = pinnedDict["emoticon"]
                        vr.hash = hash(pinnedDict["emoticon"])
                    elif "document_id" in pinnedDict and pinnedDict["document_id"]:
                        vr.documentId = int(pinnedDict["document_id"])
                        vr.hash = int(pinnedDict["document_id"])
                    else:
                        return None
                    return vr
                except:
                    return None

            addedHashes = set()
            for pinnedDict in pinnedReactions:
                pinnedVr = toVisibleReaction(pinnedDict)
                if pinnedVr is None:
                    continue
                found = False
                for allowed in allowedReactions:
                    try:
                        if pinnedVr.hash == allowed.hash:
                            newList.add(pinnedVr)
                            addedHashes.add(pinnedVr.hash)
                            found = True
                            break
                    except BaseException as ex:
                        d(f"[hooks_messages] pinned reaction probe failed: {ex}")
                        pass

                if not found:
                    if "All" in str(allowedReactionsType):
                        newList.add(pinnedVr)
                        addedHashes.add(pinnedVr.hash)
            
            for allowed in allowedReactions:
                if allowed.hash not in addedHashes:
                    newList.add(allowed)
 
            for originalPos, starReaction in starReactions:
                if originalPos <= newList.size():
                    newList.add(originalPos, starReaction)
                else:
                    newList.add(starReaction)
            
            param.args[0] = newList
            
            
        except Exception as ex:
            e(f"[hooks_messages] pinned reactions failed: {ex}")
            pass
    
    def currentChat(self):
        try:
            fragment = get_last_fragment()
            if fragment is None:
                return None
            ChatActivity = find_class("org.telegram.ui.ChatActivity")
            if isinstance(fragment, ChatActivity):
                return fragment.getCurrentChat()
            return None
        except Exception:
            return None

    def isChannel(self, container):
        d("PinnedReactionsHook.isChannel: called")
        try:
            currentChat = self.currentChat()
            if currentChat is not None:
                if hasattr(currentChat, 'megagroup'):
                    return not currentChat.megagroup
                else:
                    return False
            return False
        except Exception:
            return False
    
    def allowedReactionsType(self, isChannel):
        d("PinnedReactionsHook.allowedReactionsType: called")
        try:
            currentChat = self.currentChat()
            if currentChat is not None:
                if not hasattr(currentChat, 'megagroup'):
                    return "TL_chatReactionsAll"
                MessagesController = find_class("org.telegram.messenger.MessagesController")
                if MessagesController:
                    mc = MessagesController.getInstance(0)
                    chatFull = mc.getChatFull(currentChat.id)
                    if chatFull and hasattr(chatFull, 'available_reactions'):
                        reactionsObj = chatFull.available_reactions
                        if reactionsObj:
                            return reactionsObj.getClass().getSimpleName()
            return "TL_chatReactionsAll"
        except Exception:
            return "TL_chatReactionsAll"


class ViaBotResendHook(MethodHook):
    def __init__(self, plugin):
        d("ViaBotResendHook.__init__: called")
        self.pluginRef = weakref.ref(plugin)
        MethodHook.__init__(self)
    
    @hook_filters(HookFilter.ArgumentNotNull(2))
    def before_hooked_method(self, param):
        try:
            result = param.args[2]
            if result is None:
                return
            
            document = getattr(result, 'document', None)
            photo = getattr(result, 'photo', None)
            
            if not isinstance(document, TLRPC.TL_document) and not isinstance(photo, TLRPC.TL_photo):
                return
            
            sendMessageObj = getattr(result, 'send_message', None)
            caption = getattr(sendMessageObj, 'caption', "") if sendMessageObj else ""
            
            sendParams = {
                "peer": param.args[4],
                "document": document if isinstance(document, TLRPC.TL_document) else None,
                "photo": photo if isinstance(photo, TLRPC.TL_photo) else None,
                "message": caption or None,
                "replyToMsg": param.args[5],
                "replyToTopMsg": param.args[6],
                "scheduleDate": param.args[10]
            }
            send_message(sendParams)
            param.setResult(None)
        except Exception as ex:
            e(f"[hooks_messages] via bot resend failed: {ex}")
            pass

