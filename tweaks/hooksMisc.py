import re
import weakref
from base_plugin import BasePlugin, MethodHook, HookFilter, hook_filters
import store as settings
from hook_utils import find_class, get_private_field, set_private_field
from java import jclass
from ui.alert import AlertDialogBuilder
from client_utils import get_last_fragment, send_request, RequestCallback
from android_utils import run_on_ui_thread, log, OnClickListener
from com.exteragram.messenger.plugins.ui.components.templates import UniversalFragment
from android.os import Bundle
from java.util import ArrayList
from org.telegram.messenger import R as R_tg
from org.telegram.messenger import MessagesController, UserConfig, ApplicationLoader, LocaleController, AndroidUtilities
from org.telegram.messenger import UserObject, ChatObject, AccountInstance
from org.telegram.tgnet import TLRPC
from org.telegram.tgnet.tl import TL_account
from org.telegram.messenger import ContactsController
from org.telegram.ui.ActionBar import Theme
from org.telegram.ui.Components import UItem
from org.telegram.ui import ProfileActivity
from core.qlog import i, e, d
from core.utils import getString


class PluginHook:
    def __init__(self, plugin):
        self.pluginRef = weakref.ref(plugin)


class AccountSwitchHook(PluginHook):

    def before_hooked_method(self, param):
        try:
            self.prevAccount = UserConfig.selectedAccount
        except Exception:
            self.prevAccount = None

    def after_hooked_method(self, param):
        try:
            if self.prevAccount is not None and self.prevAccount == UserConfig.selectedAccount:
                return
            from core.flags import clearAccountState, refreshNow
            clearAccountState()
            refreshNow()
            p = self.pluginRef()
            if p:
                p.forceReload()
        except Exception as ex:
            e(f"[flags] account switch refresh failed: {ex}")


class BookmarkCreateViewHook(PluginHook):

    def after_hooked_method(self, param):
        try:
            p = self.pluginRef()
            if not p:
                return
            enabled = p.gated("enable_bookmark_chat", False)
            if enabled:
                p.setupBookmarkMenu(param.thisObject)
        except Exception as ex:
            e(f"[bookmark] createView hook error: {ex}")


class BookmarkActionBarClickHook(PluginHook):
    
    def before_hooked_method(self, param):
        try:
            p = self.pluginRef()
            opt = int(param.args[0]) if param.args and param.args[0] is not None else -1
            if opt == 2046:
                frag = get_last_fragment()
                if frag:
                    p.openBookmarks(frag)
                    param.setResult(None)
        except Exception as ex:
            e(f"[bookmark] header click failed: {ex}")


def ownedMegagroup(dialogId):
    account = UserConfig.selectedAccount
    controller = MessagesController.getInstance(account)
    chat = controller.getChat(-dialogId)
    if not chat or not ChatObject.isMegagroup(chat) or not chat.creator:
        return None
    currentUser = UserConfig.getInstance(account).getCurrentUser()
    if not currentUser:
        return None
    return account, controller, chat, currentUser


class SetDefaultSendAsHook(PluginHook):

    @hook_filters(HookFilter.ArgumentNotNull(0), HookFilter.ArgumentNotNull(1))
    def after_hooked_method(self, param):
        try:
            dialogId, peerId = param.args[0], param.args[1]
            found = ownedMegagroup(dialogId)
            if not found:
                return
            _, controller, chat, currentUser = found
            if not chat.admin_rights:
                return

            selfId = currentUser.id
            adminRights = chat.admin_rights
            adminRights.anonymous = peerId != selfId
            rank = controller.getAdminRank(chat.id, selfId)
            controller.setUserAdminRole(
                chat.id, currentUser, adminRights, rank, False, None, False, False, None, None
            )

        except Exception as ex:
            e(f"[hooks_misc] set admin role failed: {ex}")
            pass


class SendAsPopupHook(PluginHook):

    def after_hooked_method(self, param):
        try:
            args = param.args
            sendAsPeers = None
            dialogId = 0
            for i, a in enumerate(args):
                if a is None:
                    continue
                cn = a.getClass().getName() if hasattr(a, 'getClass') else ''
                if 'TL_channels_sendAsPeers' in cn:
                    sendAsPeers = a
                elif 'ChatActivity' in cn:
                    try:
                        dialogId = a.getDialogId()
                    except BaseException as ex:
                        d(f"[hooks_misc] dialog id probe failed: {ex}")
                        pass
            if not sendAsPeers or not dialogId:
                return

            found = ownedMegagroup(dialogId)
            if not found:
                return
            _, _, _, currentUser = found

            selfId = currentUser.id
            peers = sendAsPeers.peers
            
            for i in range(peers.size()):
                peer = peers.get(i)
                if hasattr(peer, 'peer') and hasattr(peer.peer, 'user_id') and peer.peer.user_id == selfId:
                    return

            personalPeer = TLRPC.TL_sendAsPeer()
            personalPeer.peer = TLRPC.TL_peerUser()
            personalPeer.peer.user_id = selfId
            personalPeer.peer.channel_id = 0
            personalPeer.peer.chat_id = 0
            peers.add(0, personalPeer)

        except Exception as ex:
            e(f"[hooks_misc] send-as personal peer insert failed: {ex}")
            pass


class BirthdayAlertHook(PluginHook):
    
    @hook_filters(HookFilter.Condition("param.thisObject != null"))
    def after_hooked_method(self, param):
        instance = param.thisObject
        if instance is None:
            return
        
        try:
            currentAccount = get_private_field(instance, "currentAccount")
            if currentAccount is None:
                return
            
            messagesController = MessagesController.getInstance(currentAccount)
            pendingSuggestions = get_private_field(messagesController, "pendingSuggestions")
            
            if pendingSuggestions and pendingSuggestions.contains("BIRTHDAY_SETUP"):
                dialogsHintCell = get_private_field(instance, "dialogsHintCell")
                if dialogsHintCell:
                    dialogsHintCell.setVisibility(8)
        except Exception as ex:
            d(f"[hooks_misc] dialogs hint cell hide failed: {ex}")
            pass


class DeepLinkHook:
    def __init__(self, plugin: BasePlugin):
        self.pluginRef = weakref.ref(plugin)
        self.pendingIntent = None
        self.pendingParam = None
        self.isProcessing = False

    def before_hooked_method(self, param):
        try:
            plugin = self.pluginRef()
            if not plugin:
                return
            if len(param.args) < 1:
                return
            intent = param.args[0]
            data = intent.getData() if intent else None
            if data:
                url = str(data)
                try:
                    from quanta.deeplink import handleQuantaLink
                    if handleQuantaLink(plugin, url):
                        param.setResult(True)
                        return
                except Exception as ex:
                    e(f"[hooks_misc] quanta deeplink handle failed: {ex}")
                    pass
            if not plugin.gated("confirm_deeplinks", False) and not plugin.gated("confirm_ayugram_deeplinks", False):
                return

            if self.isProcessing:
                return

            if len(param.args) < 7:
                return

            if not intent:
                return

            for i in range(1, 7):
                if param.args[i] is None:
                    return

            action = intent.getAction()
            if action and "voice" in action.lower():
                return

            data = intent.getData()
            if not data:
                return

            url = str(data)
            if url.startswith("tg://Quanta") or url.startswith("tg://quanta") or url == "tg://refresh":
                return
            elif url.startswith("tg://ayu/"):
                plugin = self.pluginRef()
                if not plugin or not plugin.gated("confirm_ayugram_deeplinks", False):
                    return
                
                excludedLinks = ["tg://ayu/prefs", "tg://ayu/db_export", "tg://ayu/db_import"]
                if url in excludedLinks:
                    self.deferDeeplink(intent, param, None, lambda hook: hook.showDeeplinkDialog(url))
                    return
                
                self.deferDeeplink(intent, param, None, lambda hook: hook.showDeeplinkDialog(url, warning=True))
                return
            elif url.startswith("tg://"):
                plugin = self.pluginRef()
                if not plugin or not plugin.gated("confirm_deeplinks", False):
                    return
                self.deferDeeplink(intent, param, False, lambda hook: hook.showDeeplinkDialog(url))
                return

        except Exception as ex:
            e(f"[hooks_misc] deeplink confirm handling failed: {ex}")
            pass

    def deferDeeplink(self, intent, param, result, showCallback):
        self.pendingIntent = intent
        self.pendingParam = param
        param.setResult(result)
        selfRef = weakref.ref(self)
        run_on_ui_thread(lambda: selfRef() and showCallback(selfRef()))

    def showDeeplinkDialog(self, url: str, warning: bool = False):
        try:
            fragment = get_last_fragment()
            activity = fragment.getParentActivity() if fragment else None

            if not activity:
                self.proceedLink()
                return

            builder = AlertDialogBuilder(activity)
            if warning:
                builder.set_title(getString("ayugram_deeplink_title", "AyuGram Deep Link"))
                builder.set_message(getString("ayugram_deeplink_message", "This AyuGram link may redirect to auto-playing content with blocked controls."))
                builder.set_positive_button(getString("proceed_anyway", "Proceed Anyway"), lambda b, w: self.proceedLink())
            else:
                builder.set_title(getString("confirm_deeplink_title", "Confirm Deep Link"))
                builder.set_message(getString("confirm_deeplink_message", "Do you really want to open this deep link?\n{url}").format(url=url))
                builder.set_positive_button(getString("open", "Open"), lambda b, w: self.proceedLink())
            builder.set_negative_button(getString("cancel", "Cancel"), lambda b, w: self.cancelLink())
            builder.set_on_cancel_listener(lambda b: self.cancelLink())
            if warning:
                builder.make_button_red(AlertDialogBuilder.BUTTON_POSITIVE)
            builder.show()

        except Exception as e:
            self.proceedLink()

    def proceedLink(self):
        try:
            if self.pendingParam and self.pendingIntent:
                
                self.isProcessing = True
                
                instance = self.pendingParam.thisObject
                originalMethod = self.pendingParam.method
                arguments = [self.pendingIntent, True, False, False, None, True, False]
                originalMethod.invoke(instance, *arguments)
                
                
                self.pendingIntent = None
                self.pendingParam = None
                self.isProcessing = False
        except Exception as e:
            self.isProcessing = False
            pass

    def cancelLink(self):
        self.pendingIntent = None
        self.pendingParam = None
        self.isProcessing = False



class ArticleSwipeHook(PluginHook):

    def before_hooked_method(self, param):
        try:
            plugin = self.pluginRef()
            if plugin and plugin.gated("disable_article_viewer_swipe", False):
                param.setResult(False)
        except Exception as ex:
            e(f"[hooks_misc] disable article swipe failed: {ex}")
            pass


class WebAppSwipeHook(PluginHook):

    def after_hooked_method(self, param):
        try:
            swipeContainer = param.thisObject
            if swipeContainer:
                swipeContainer.setAllowSwipes(False)
        except Exception as ex:
            e(f"[hooks_misc] disable article swipe container failed: {ex}")
            pass


class HiddenPhoneHook(PluginHook):
    
    def after_hooked_method(self, param):
        try:
            phoneStr = param.args[0]
            if phoneStr and str(phoneStr).startswith('+'):
                isOther = self.isOtherProfile()
                if isOther:
                    param.setResult(getString("MobileHidden", "Mobile hidden"))
        except BaseException as ex:
            e(f"[hooks_misc] hide phone for other profile failed: {ex}")
            pass
    
    def isOtherProfile(self):
        try:
            fragment = get_last_fragment()
            if not fragment or fragment.getClass().getSimpleName() != "ProfileActivity":
                return False
            
            userId = get_private_field(fragment, "userId")
            
            if userId == 0:
                return False
            
            currentUserId = UserConfig.getInstance(fragment.getCurrentAccount()).getClientUserId()
            return userId != currentUserId
        except:
            return False


class ProcessExternalUrlHook(PluginHook):

    @hook_filters(HookFilter.ArgumentNotNull(1))
    def before_hooked_method(self, param):
        try:
            url = param.args[1]
            if url and self.isExternal(url):
                param.args[4] = True
        except Exception as ex:
            e(f"[hooks_misc] external url flag failed: {ex}")
            pass

    def isExternal(self, url):
        try:
            from android.net import Uri
            uri = Uri.parse(url)
            host = uri.getHost()
            if not host:
                return False
            host = host.lower()
            return not any(host == domain or host.endswith("." + domain) 
                          for domain in ["t.me", "telegram.me", "telegram.dog", "telegram.org", "telegram.com"])
        except Exception:
            return True


class DisableAutoWebLoginHook(PluginHook):

    def before_hooked_method(self, param):
        try:
            currentAccount = UserConfig.selectedAccount
            messagesController = AccountInstance.getInstance(currentAccount).getMessagesController()
            if hasattr(messagesController, 'autologinDomains'):
                messagesController.autologinDomains.clear()
        except Exception as ex:
            e(f"[hooks_misc] clear autologin domains failed: {ex}")
            pass


class ScheduleRefreshHook(PluginHook):

    @hook_filters(HookFilter.Condition("param.thisObject != null"))
    def after_hooked_method(self, param):
        try:
            enterView = param.thisObject
            enterView.updateScheduleButton(True)
        except Exception as ex:
            d(f"[hooks_misc] schedule button update failed: {ex}")
            pass


class SchedulePinHook(PluginHook):
    
    @hook_filters(HookFilter.Condition("param.thisObject != null"))
    def replace_hooked_method(self, param):
        try:
            enterView = param.thisObject
            animated = param.args[0]
            
            scheduleButtonHidden = get_private_field(enterView, "scheduleButtonHidden")
            recordingAudioVideo = get_private_field(enterView, "recordingAudioVideo")
            isInScheduleMode = enterView.isInScheduleMode()
            
            hasText = enterView.hasText()
            
            visible = (not scheduleButtonHidden) and (not recordingAudioVideo) and (not hasText) and (not isInScheduleMode)
            scheduledButton = get_private_field(enterView, "scheduledButton")
            
            if visible and not scheduledButton:
                try:
                    ChatActivityEnterViewClass = find_class("org.telegram.ui.Components.ChatActivityEnterView")
                    plugin = self.pluginRef()
                    createMethod = plugin.findMethodByCount(ChatActivityEnterViewClass.getClass(), "createScheduledButton", 0) if plugin else None
                    if createMethod:
                        createMethod.invoke(enterView)
                        scheduledButton = get_private_field(enterView, "scheduledButton")
                        self.updateScheduleIcon(scheduledButton, enterView)
                except Exception as ex:
                    d(f"[hooks_misc] create scheduled button failed: {ex}")
                    pass
            
            if scheduledButton:
                if visible:
                    scheduledButton.setVisibility(0)
                    scheduledButton.setAlpha(1.0)
                    scheduledButton.setScaleX(1.0)
                    scheduledButton.setScaleY(1.0)
                    scheduledButton.setTag(1)
                else:
                    scheduledButton.setVisibility(8)
                    
        except Exception as ex:
            d(f"[hooks_misc] schedule button visibility failed: {ex}")
            pass
        
        return None
    
    def updateScheduleIcon(self, scheduledButton, enterView):
        try:
            if not scheduledButton:
                return
            
            PorterDuff = find_class("android.graphics.PorterDuff")
            PorterDuffColorFilter = find_class("android.graphics.PorterDuffColorFilter")
            
            context = scheduledButton.getContext()
            
            keyColor = getattr(Theme, 'key_chat_messagePanelIcons')
            color = Theme.getColor(keyColor)
            
            drawable = context.getResources().getDrawable(R_tg.drawable.msg_calendar2).mutate()
            drawable.setColorFilter(PorterDuffColorFilter(color, PorterDuff.Mode.MULTIPLY))
            scheduledButton.setImageDrawable(drawable)
        except Exception as ex:
            d(f"[hooks_misc] schedule button icon failed: {ex}")
            pass


class DisableEmojiSuggestionsHook:
    def before_hooked_method(self, param):
        param.setResult(None)


class RemoveHttpsHook(MethodHook):
    @hook_filters(HookFilter.ArgumentNotNull(0))
    def before_hooked_method(self, param):
        try:
            clipData = param.args[0]
            if clipData:
                item = clipData.getItemAt(0)
                if item:
                    text = item.getText()
                    if text:
                        textStr = str(text)
                        if textStr.startswith("https://t.me/") or textStr.startswith("https://"):
                            modifiedText = textStr.replace("https://", "", 1)
                            ClipDataClass = find_class("android.content.ClipData")
                            newClip = ClipDataClass.newPlainText("label", modifiedText)
                            param.args[0] = newClip
        except Exception as ex:
            e(f"[hooks_misc] clipboard text modify failed: {ex}")
            pass


def isSafeExcludePattern(value):
    if not isinstance(value, str) or len(value) > 500:
        return False
    try:
        re.compile(value)
    except re.error:
        return False
    if re.search(r"\)\s*[+*{]", value):
        return False
    return True


class DirectProfileHook(PluginHook):
    
    @hook_filters(HookFilter.Condition("param.thisObject != null"))
    def before_hooked_method(self, param):
        try:
            delegate = param.thisObject
            if not delegate:
                return
            
            if len(param.args) < 1:
                return
            
            view = param.args[0]
            
            memberRequestCellClass = find_class("org.telegram.ui.Cells.MemberRequestCell")
            if not memberRequestCellClass:
                return
                
            if not isinstance(view, memberRequestCellClass):
                return
            
            isSearchExpanded = get_private_field(delegate, "isSearchExpanded")
            if isSearchExpanded:
                fragment = get_private_field(delegate, "fragment")
                if fragment and fragment.getParentActivity():
                    AndroidUtilities.hideKeyboard(fragment.getParentActivity().getCurrentFocus())
            
            cell = view
            
            def openProfile():
                try:
                    importer = cell.getImporter()
                    if not importer:
                        return
                    
                    users = get_private_field(delegate, "users")
                    if not users:
                        return
                    
                    user = users.get(importer.user_id)
                    if not user:
                        return
                    
                    fragment = get_private_field(delegate, "fragment")
                    if not fragment:
                        return
                    
                    fragment.getMessagesController().putUser(user, False)
                    
                    set_private_field(delegate, "isNeedRestoreList", True)
                    
                    fragment.dismissCurrentDialog()
                    
                    args = Bundle()
                    args.putLong("user_id", user.id)
                    args.putBoolean("removeFragmentOnChatOpen", False)
                    
                    profileActivity = ProfileActivity(args)
                    
                    fragment.presentFragment(profileActivity)
                    
                except Exception as ex:
                    e(f"[hooks_misc] open profile failed: {ex}")
                    pass
            
            from android_utils import R
            
            delay = 100 if isSearchExpanded else 0
            AndroidUtilities.runOnUIThread(R(openProfile), delay)
            
            param.setResult(None)
            
        except Exception as ex:
            e(f"[hooks_misc] member request cell hook failed: {ex}")
            pass


class LinkPreviewFilter(MethodHook):
    def __init__(self, pluginInstance):
        self.plugin = pluginInstance
        MethodHook.__init__(self)
    
    @hook_filters(HookFilter.ArgumentNotNull(0))
    def before_hooked_method(self, param):
        try:
            text = param.args[0] if len(param.args) > 0 else None
            if not text:
                param.setResult(None)
                return
            
            textStr = str(text)
            excludePattern = settings.get("disable_link_preview_exclude_pattern", "")
            
            if not excludePattern or excludePattern.strip() == "":
                param.setResult(None)
                return
            
            if not isSafeExcludePattern(excludePattern):
                param.setResult(None)
                return
            
            try:
                if re.search(excludePattern, textStr, re.IGNORECASE):
                    return
                else:
                    param.setResult(None)
                    return
            except re.error as e:
                param.setResult(None)
                return
            
        except Exception as e:
            param.setResult(None)
            return


class EnterViewConstructorHook:
    @hook_filters(HookFilter.Condition("param.thisObject != null"))
    def after_hooked_method(self, param):
        try:
            enterView = param.thisObject
            set_private_field(enterView, "messageWebPageSearch", False)
        except BaseException as ex:
            d(f"[hooks_misc] disable message web page search flag failed: {ex}")
            pass


class SendMessageParamsHook:
    @hook_filters(HookFilter.RESULT_NOT_NULL)
    def after_hooked_method(self, param):
        try:
            params = param.getResult()
            if params is not None:
                set_private_field(params, "searchLinks", False)
        except BaseException as ex:
            d(f"[hooks_misc] disable search links flag failed: {ex}")
            pass


class EditNameOptionsHook(MethodHook):
    def __init__(self, plugin):
        self.pluginRef = weakref.ref(plugin)
        MethodHook.__init__(self)

    @hook_filters(HookFilter.Condition("param.thisObject != null"))
    def before_hooked_method(self, param):
        try:
            plugin = self.pluginRef()
            if not plugin:
                return
            if param.args is None or len(param.args) < 1:
                return
            if param.args[0] is None:
                return
            cls = plugin.editFileNameClass()
            if cls is None:
                return
            m = cls.getMethod("onSetItemOptions", jclass("java.lang.Object"), jclass("java.lang.Object"))
            m.invoke(None, param.thisObject, param.args[0])
        except Exception as ex:
            e(f"[hooks_misc] edit file name options failed: {ex}")
            pass


cloudPathData = "M 5.61 18.14 L 18.71 18.14 C 19.4307 18.1775 20.1439 17.9776 20.7402 17.5711 C 21.3365 17.1646 21.7831 16.5737 22.0116 15.8892 C 22.2401 15.2046 22.2378 14.4640 22.0052 13.7808 C 21.7726 13.0976 21.3224 12.5095 20.7236 12.1066 C 20.1248 11.7037 19.4105 11.5082 18.6900 11.5500 C 18.8350 10.3202 18.5249 9.0798 17.8181 8.0629 C 17.1114 7.0460 16.0569 6.3229 14.8537 6.0301 C 13.6504 5.7373 12.3816 5.8950 11.2867 6.4734 C 10.1917 7.0519 9.3463 8.0111 8.9100 9.1700 C 8.5533 8.8155 8.0980 8.5768 7.6035 8.4851 C 7.1091 8.3935 6.5984 8.4530 6.1384 8.6561 C 5.6783 8.8591 5.2901 9.1962 5.0246 9.6233 C 4.7591 10.0503 4.6285 10.5476 4.6500 11.0500 C 3.8079 11.2823 3.0787 11.8121 2.5974 12.5410 C 2.1161 13.2700 1.9155 14.1488 2.0327 15.0144 C 2.1499 15.8800 2.5770 16.6738 3.2348 17.2485 C 3.8926 17.8232 4.7365 18.1400 5.6100 18.1400 Z"


def cloudPathDrawable(context):
    try:
        from android.graphics import Bitmap, Canvas, Paint, Path
        from android.graphics.drawable import BitmapDrawable
        metrics = context.getResources().getDisplayMetrics()
        size = int(24 * metrics.density + 0.5)
        bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        bitmap.setDensity(metrics.densityDpi)
        canvas = Canvas(bitmap)
        canvas.scale(size / 24.0, size / 24.0)
        paint = Paint()
        paint.setAntiAlias(True)
        paint.setARGB(255, 255, 255, 255)
        paint.setStyle(Paint.Style.STROKE)
        paint.setStrokeWidth(1.67)
        paint.setStrokeCap(Paint.Cap.ROUND)
        paint.setStrokeJoin(Paint.Join.ROUND)
        path = Path()
        tokens = re.findall(r'[MLCZ]|-?\d*\.?\d+', cloudPathData)
        cmd = None
        i = 0
        while i < len(tokens):
            token = tokens[i]
            if token in 'MLCZ':
                cmd = token
                i += 1
                if cmd == 'Z':
                    path.close()
                continue
            if cmd == 'M':
                path.moveTo(float(tokens[i]), float(tokens[i + 1]))
                i += 2
                cmd = 'L'
            elif cmd == 'L':
                path.lineTo(float(tokens[i]), float(tokens[i + 1]))
                i += 2
            elif cmd == 'C':
                path.cubicTo(float(tokens[i]), float(tokens[i + 1]), float(tokens[i + 2]), float(tokens[i + 3]), float(tokens[i + 4]), float(tokens[i + 5]))
                i += 6
            else:
                break
        canvas.drawPath(path, paint)
        return BitmapDrawable(context.getResources(), bitmap)
    except Exception as ex:
        e(f"[settings] cloud path draw failed: {ex}")
        return None


class ResetCloudButtonHook(PluginHook):

    @hook_filters(HookFilter.Condition("param.thisObject != null"), HookFilter.ArgumentNotNull(0))
    def after_hooked_method(self, param):
        try:
            activity = param.thisObject
            if activity is None:
                return
            pluginObj = get_private_field(activity, "plugin")
            if not pluginObj or str(pluginObj.getId()) != "quanta":
                return
            if get_private_field(activity, "createSubFragmentCallback") is not None:
                return
            resetItem = get_private_field(activity, "resetItem")
            if resetItem is None:
                return
            plugin = self.pluginRef()
            if not plugin:
                return
            context = param.args[0]
            drawable = cloudPathDrawable(context)
            if drawable is not None:
                resetItem.setIcon(drawable)
            else:
                iconId = context.getResources().getIdentifier("msg_emoji_objects_solar", "drawable", context.getPackageName())
                if iconId == 0:
                    e("[settings] cloud button icon unavailable")
                    return
                resetItem.setIcon(iconId)
            resetItem.setOnClickListener(OnClickListener(lambda v: plugin.openCloudBackupPage(v)))
            resetItem.setContentDescription(getString("cloud_backup_title", "Cloud Backup"))
            resetItem.setVisibility(0)
        except Exception as ex:
            e(f"[settings] reset cloud button failed: {ex}")


class QuantaSettingsHeaderHook(PluginHook):
    
    @hook_filters(HookFilter.Condition("param.thisObject != null"), HookFilter.ArgumentNotNull(0))
    def after_hooked_method(self, param):
        try:
            activity = param.thisObject
            items = param.args[0]
            if not items or items.size() == 0:
                return

            pluginObj = get_private_field(activity, "plugin")
            pid = str(pluginObj.getId()) if pluginObj else "None"
            if not pluginObj or pid != "quanta":
                return

            if get_private_field(activity, "createSubFragmentCallback") is not None:
                return

            if get_private_field(activity, "subPageIndex") is not None:
                return

            plugin = self.pluginRef()
            if not plugin:
                return
            try:
                searchCls = plugin.settingsSearchClass()
                if searchCls and searchCls.getMethod(
                        "isSearching", jclass("java.lang.Object")).invoke(None, activity):
                    return
            except Exception as ex:
                d(f"[hooks_misc] settings search probe failed: {ex}")
                pass
            try:
                from com.exteragram.messenger.plugins.models import HeaderSetting, TextSetting
                categoryAliases = {"general", "appearance", "chats", "plugin_permissions", "others"}
                toRemove = []
                for idx in range(items.size()):
                    try:
                        existing = items.get(idx)
                        si = getattr(existing, 'settingItem', None)
                        if si is not None and isinstance(si, HeaderSetting):
                            try:
                                sid = str(si.text)
                                if sid == "quanta_header" or sid == "quanta_footer":
                                    toRemove.append(existing)
                            except BaseException as ex:
                                d(f"[hooks_misc] header footer item probe failed: {ex}")
                                pass
                        elif si is not None and isinstance(si, TextSetting):
                            try:
                                alias = getattr(si, 'linkAlias', None)
                                if alias is not None and str(alias) in categoryAliases:
                                    toRemove.append(existing)
                            except BaseException as ex:
                                d(f"[hooks_misc] category row probe failed: {ex}")
                                pass
                    except BaseException as ex:
                        d(f"[hooks_misc] header footer removal scan failed: {ex}")
                        pass
                for r in toRemove:
                    try:
                        items.remove(r)
                    except BaseException as ex:
                        d(f"[hooks_misc] remove header footer item failed: {ex}")
                        pass
            except BaseException as ex:
                d(f"[hooks_misc] header footer removal failed: {ex}")
                pass
            header = None
            footer = None
            headerCls = plugin.settingsHeaderClass()
            if headerCls is not None:
                objClass = jclass("java.lang.Object").getClass()
                strClass = jclass("java.lang.String").getClass()
                createHeader = headerCls.getMethod("createHeader", objClass)
                header = createHeader.invoke(None, activity.getContext())
                createFooter = headerCls.getMethod("createFooter", objClass, strClass)
                from core.const import __version__, __build__
                footer = createFooter.invoke(None, activity.getContext(), f"Quanta! {__version__} ({__build__})")
            try:
                from elyx import Runnable as _Runnable
                runCls = jclass("java.lang.Runnable")
                setter = headerCls.getMethod("setIconClickRunnable", runCls)
                pluginRef = plugin

                def _onHeaderIconTap():
                    try:
                        if getattr(pluginRef, "closed", False):
                            return
                        from widgets.updateSheet import showUpdateSheet
                        showUpdateSheet(pluginRef)
                    except BaseException:
                        pass

                setter.invoke(None, _Runnable(_onHeaderIconTap))
            except BaseException as ex:
                d(f"[hooks_misc] header icon tap wire failed: {ex}")
                pass
            if header:
                item = UItem.asCustom(header)
                from com.exteragram.messenger.plugins.models import HeaderSetting
                item.settingItem = HeaderSetting("quanta_header")
                try: item.setTransparent(True)
                except Exception as ex:
                    d(f"[hooks_misc] header transparency failed: {ex}")
                    pass
                items.add(0, item)
                items.add(1, UItem.asShadow())
            debugKey = None
            try:
                from tweaks.settingsFilter import deriveFragmentKey
                from core.flags import recordKey
                debugKey = deriveFragmentKey(plugin.debugPage)
                if debugKey:
                    recordKey(debugKey)
            except Exception:
                pass
            debugPageEnabled = True
            try:
                if debugKey:
                    debugPageEnabled = plugin.serverEnabled(debugKey)
            except Exception:
                pass
            if footer and debugPageEnabled:
                footer.setPadding(0, AndroidUtilities.dp(14), 0, AndroidUtilities.dp(14))
                from com.exteragram.messenger.plugins.models import HeaderSetting
                fitem = UItem.asCustom(footer)
                fitem.settingItem = HeaderSetting("quanta_footer")
                try:
                    try:
                        from app.exteraless.plugins.models import CustomSetting
                    except Exception:
                        from com.exteragram.messenger.plugins.models import CustomSetting
                    opener = UItem.asCustom(footer)
                    CustomSetting(opener, None, plugin.debugPage, None, "quanta_footer")
                    opener.text = "Debug"
                    plugin.debugFooterItem = opener
                except Exception as ex:
                    log(f"[Quanta] debug opener setup failed: {ex}")
                try: fitem.setTransparent(True)
                except Exception as ex:
                    d(f"[hooks_misc] footer transparency failed: {ex}")
                    pass
                items.add(UItem.asShadow())
                items.add(fitem)
                items.add(UItem.asShadow())
        except BaseException as ex:
            e(f"[hooks_misc] plugin settings items build failed: {ex}")
            pass

PRIVACY_TYPES = {
    0:  LocaleController.getString("PrivacyLastSeen", R_tg.string.PrivacyLastSeen),
    1:  LocaleController.getString("PrivacyInvites", R_tg.string.PrivacyInvites),
    2:  LocaleController.getString("Calls", R_tg.string.Calls),
    3:  LocaleController.getString("PrivacyP2PHeader", R_tg.string.PrivacyP2PHeader),
    4:  LocaleController.getString("PrivacyProfilePhoto", R_tg.string.PrivacyProfilePhoto),
    5:  LocaleController.getString("PrivacyForwards", R_tg.string.PrivacyForwards),
    6:  LocaleController.getString("PrivacyPhone", R_tg.string.PrivacyPhone),
    8:  LocaleController.getString("PrivacyVoiceMessages", R_tg.string.PrivacyVoiceMessages),
    9:  LocaleController.getString("PrivacyBio", R_tg.string.PrivacyBio),
    11: LocaleController.getString("PrivacyBirthday", R_tg.string.PrivacyBirthday),
    14: LocaleController.getString("PrivacyMusic", R_tg.string.PrivacyMusic),
}

INPUT_PRIVACY_KEYS = {
    0:  lambda: TLRPC.TL_inputPrivacyKeyStatusTimestamp(),
    1:  lambda: TLRPC.TL_inputPrivacyKeyChatInvite(),
    2:  lambda: TLRPC.TL_inputPrivacyKeyPhoneCall(),
    3:  lambda: TLRPC.TL_inputPrivacyKeyPhoneP2P(),
    4:  lambda: TLRPC.TL_inputPrivacyKeyProfilePhoto(),
    5:  lambda: TLRPC.TL_inputPrivacyKeyForwards(),
    6:  lambda: TLRPC.TL_inputPrivacyKeyPhoneNumber(),
    8:  lambda: TLRPC.TL_inputPrivacyKeyVoiceMessages(),
    9:  lambda: TLRPC.TL_inputPrivacyKeyAbout(),
    11: lambda: TLRPC.TL_inputPrivacyKeyBirthday(),
    14: lambda: TLRPC.TL_inputPrivacyKeySavedMusic(),
}

STATE_DEFAULT = 0
STATE_ALWAYS = 1
STATE_NEVER = 2

STATE_LABELS = {
    STATE_DEFAULT: LocaleController.getString("Default", R_tg.string.Default),
    STATE_ALWAYS: getString("custom_privacy_state_enabled", "Enabled"),
    STATE_NEVER: getString("custom_privacy_state_disabled", "Disabled"),
}


class PrivacyState:
    def __init__(self, plugin, user, account):
        self.pluginRef = weakref.ref(plugin)
        self.user = user
        self.account = account
        self.fragment = None
        self.currentStates = {}
        self.loading = True
        self.pendingFetches = len(PRIVACY_TYPES)
        self.proxy = None

    @property
    def plugin(self):
        return self.pluginRef()

    def getTitle(self):
        return LocaleController.getString(R_tg.string.PrivacyTitle)

    def onFragmentCreate(self):
        selfRef = weakref.ref(self)
        run_on_ui_thread(lambda: selfRef() and selfRef().fetchAllPrivacy(), 1200)

    def onFragmentDestroy(self):
        try:
            plugin = self.plugin
            if plugin and hasattr(plugin, "privacyDelegates"):
                if self.proxy in plugin.privacyDelegates:
                    plugin.privacyDelegates.remove(self.proxy)
        except Exception as ex:
            d(f"[hooks_misc] privacy delegate removal failed: {ex}")
            pass

    def beforeCreateView(self): return None

    def afterCreateView(self, view):
        if self.fragment and self.fragment.listView:
            adapter = self.fragment.listView.getAdapter()
            if adapter:
                try:
                    adapter.setUseSectionStyle(True)
                except Exception as ex:
                    d(f"[hooks_misc] section style failed: {ex}")
                    pass
        return view

    def onBackPressed(self):
        return None

    def onMenuItemClick(self, id): pass

    def fetchAllPrivacy(self):
        for privacyType in PRIVACY_TYPES:
            self.fetchPrivacy(privacyType)

    def fetchPrivacy(self, privacyType):
        keyFactory = INPUT_PRIVACY_KEYS.get(privacyType)
        if not keyFactory: return
        req = TL_account.getPrivacy()
        req.key = keyFactory()
        
        selfRef = weakref.ref(self)

        def onResponse(response, error):
            adapterSelf = selfRef()
            if not adapterSelf: return
            if error or not response:
                e(f"custom_privacy: fetch failed for type {privacyType}, error={error}")
                def failProcess():
                    fs = selfRef()
                    if not fs: return
                    fs.pendingFetches -= 1
                    if fs.pendingFetches <= 0:
                        fs.loading = False
                        if fs.fragment and fs.fragment.listView:
                            fs.fragment.listView.getAdapter().update(True)
                run_on_ui_thread(failProcess)
                return
            
            def process():
                adapterSelf = selfRef()
                if not adapterSelf: return
                
                contacts = ContactsController.getInstance(adapterSelf.account)
                MessagesController.getInstance(adapterSelf.account).putUsers(response.users, False)
                MessagesController.getInstance(adapterSelf.account).putChats(response.chats, False)
                contacts.setPrivacyRules(response.rules, privacyType)

                state = STATE_DEFAULT
                for i in range(response.rules.size()):
                    rule = response.rules.get(i)
                    if isinstance(rule, TLRPC.TL_privacyValueAllowUsers):
                        if rule.users.contains(adapterSelf.user.id):
                            state = STATE_ALWAYS
                            break
                    elif isinstance(rule, TLRPC.TL_privacyValueDisallowUsers):
                        if rule.users.contains(adapterSelf.user.id):
                            state = STATE_NEVER
                            break

                adapterSelf.currentStates[privacyType] = state
                adapterSelf.pendingFetches -= 1

                if adapterSelf.pendingFetches <= 0:
                    adapterSelf.loading = False

                if adapterSelf.fragment and adapterSelf.fragment.listView:
                    adapter = adapterSelf.fragment.listView.getAdapter()
                    if adapterSelf.loading == False and adapterSelf.pendingFetches <= 0:
                        adapter.update(True)
                    else:
                        adapterSelf.refreshPrivacyItem(adapter, privacyType, state, response.rules)
            
            run_on_ui_thread(process)

        send_request(req, RequestCallback(onResponse))

    def refreshPrivacyItem(self, adapter, privacyType, state, rules):
        searchId = 1000 if privacyType == 0 else privacyType
        for i in range(adapter.getItemCount()):
            item = adapter.getItem(i)
            if item and int(item.id) == searchId:
                effective = self.isAllowed(self.user, rules, state)
                item.subtext = STATE_LABELS.get(state, "")
                item.checked = effective
                adapter.notifyItemChanged(i)
                break

    def setPrivacyState(self, privacyType, newState):
        if self.currentStates.get(privacyType) == newState: return
        self.currentStates[privacyType] = newState

        if self.fragment and self.fragment.listView:
            adapter = self.fragment.listView.getAdapter()
            rules = ContactsController.getInstance(self.account).getPrivacyRules(privacyType)
            self.refreshPrivacyItem(adapter, privacyType, newState, rules)

        self.savePrivacy(
            self.account, self.user, privacyType, newState, self.onPrivacySaved
        )

    def onPrivacySaved(self, privacyType, success):
        if not success:
            self.fetchAllPrivacy()
            if self.fragment and self.fragment.listView:
                self.fragment.listView.getAdapter().update(True)

    def fillItems(self, items, adapter):
        try:
            from org.telegram.ui.Cells import ProfileSearchCell
            lastFrag = get_last_fragment()
            if not lastFrag:
                return

            context = lastFrag.getContext()
            if not context:
                return

            userCell = ProfileSearchCell(context)
            userCell.setData(self.user, None, None, None, False, False)
            items.add(UItem.asCustom(-1, userCell))

            isContact = ContactsController.getInstance(self.account).contactsDict.get(int(self.user.id)) is not None
            if isContact:
                deleteItem = UItem.asButton(100, R_tg.drawable.msg_delete, LocaleController.getString("DeleteContactTitle", R_tg.string.DeleteContactTitle)).red()
                items.add(deleteItem)
                name = UserObject.getFirstName(self.user)
                items.add(UItem.asShadow(getString("custom_privacy_also_added_you", "Also {name} added you to their contacts.").format(name=name)))

            if self.loading:
                items.add(UItem.asHeader(getString("custom_privacy_section_see", "What can they see?")))
                for _ in range(6):
                    items.add(UItem.asFlicker(6))
                items.add(UItem.asHeader(getString("custom_privacy_section_do", "What can they do?")))
                for _ in range(5):
                    items.add(UItem.asFlicker(6))
                return

            items.add(UItem.asHeader(getString("custom_privacy_section_see", "What can they see?")))
            for pType in [0, 4, 6, 9, 11, 14]:
                self.addPrivacyItem(items, pType)

            items.add(UItem.asHeader(getString("custom_privacy_section_do", "What can they do?")))
            for pType in [1, 2, 3, 5, 8]:
                self.addPrivacyItem(items, pType)

            items.add(UItem.asShadow(None))

        except Exception as ex:
            e(f"[hooks_misc] privacy fill items failed: {ex}")
            pass

    def addPrivacyItem(self, items, pType):
        label = PRIVACY_TYPES[pType]
        state = self.currentStates.get(pType, STATE_DEFAULT)

        contacts = ContactsController.getInstance(self.account)
        rules = contacts.getPrivacyRules(pType)
        effective = self.isAllowed(self.user, rules, state)

        subtext = STATE_LABELS.get(state, "")
        uitemId = 1000 if pType == 0 else pType

        item = UItem.asButtonCheck(uitemId, label, subtext)
        item.checked = effective
        items.add(item)

    def onClick(self, item, view, position, x, y):
        actualId = 0 if item.id == 1000 else item.id

        if actualId in PRIVACY_TYPES:
            currentState = self.currentStates.get(actualId, STATE_DEFAULT)

            contacts = ContactsController.getInstance(self.account)
            rules = contacts.getPrivacyRules(actualId)
            globalAllows = self.isAllowed(self.user, rules, STATE_DEFAULT)

            if globalAllows:
                newState = STATE_DEFAULT if currentState == STATE_NEVER else STATE_NEVER
            else:
                newState = STATE_DEFAULT if currentState == STATE_ALWAYS else STATE_ALWAYS

            self.setPrivacyState(actualId, newState)
            return

        if item.id == 100:
            self.confirmDeleteContact()

    def onLongClick(self, item, view, position, x, y): return False

    def confirmDeleteContact(self):
        lastFrag = get_last_fragment()
        if not lastFrag: return
        activity = lastFrag.getParentActivity()
        if not activity: return

        selfRef = weakref.ref(self)
        builder = AlertDialogBuilder(activity)
        builder.set_title(LocaleController.getString("DeleteContactTitle", R_tg.string.DeleteContactTitle))
        builder.set_message(LocaleController.getString("DeleteContactSubtitle", R_tg.string.DeleteContactSubtitle))
        builder.set_positive_button(LocaleController.getString(R_tg.string.Delete), lambda d, w: selfRef() and selfRef().deleteContact())
        builder.set_negative_button(LocaleController.getString(R_tg.string.Cancel), None)
        builder.show()

    def deleteContact(self):
        users = ArrayList()
        users.add(self.user)
        ContactsController.getInstance(self.account).deleteContact(users, True)
        run_on_ui_thread(lambda: get_last_fragment().finishFragment())

    def isAllowed(self, user, rules, state):
        if state == STATE_ALWAYS: return True
        if state == STATE_NEVER: return False
        if not rules: return True
        for i in range(rules.size()):
            rule = rules.get(i)
            if isinstance(rule, TLRPC.TL_privacyValueAllowUsers):
                if rule.users.contains(user.id):
                    return True
            elif isinstance(rule, TLRPC.TL_privacyValueDisallowUsers):
                if rule.users.contains(user.id):
                    return False

        for i in range(rules.size()):
            rule = rules.get(i)
            if isinstance(rule, TLRPC.TL_privacyValueAllowAll):
                return True
            if isinstance(rule, TLRPC.TL_privacyValueDisallowAll):
                return False
            if isinstance(rule, TLRPC.TL_privacyValueAllowContacts):
                return user.contact
            if isinstance(rule, TLRPC.TL_privacyValueDisallowContacts):
                return not user.contact

        return True

    def savePrivacy(self, account, user, privacyType, newState, callback):
        contacts = ContactsController.getInstance(account)
        rules = contacts.getPrivacyRules(privacyType)
        inputRules = ArrayList()
        userId = user.id

        keyFactory = INPUT_PRIVACY_KEYS.get(privacyType)
        if not keyFactory:
            run_on_ui_thread(lambda: callback(privacyType, False))
            return
        inputKey = keyFactory()

        found = {}

        if rules:
            for i in range(rules.size()):
                rule = rules.get(i)
                inputRule = self.toInputRule(account, rule)
                if not inputRule:
                    continue

                if isinstance(inputRule, (TLRPC.TL_inputPrivacyValueAllowUsers, TLRPC.TL_inputPrivacyValueDisallowUsers)):
                    bucket = found.get(type(inputRule))
                    if bucket is None:
                        bucket = type(inputRule)()
                        found[type(inputRule)] = bucket
                    for j in range(inputRule.users.size()):
                        curU = inputRule.users.get(j)
                        isTarget = isinstance(curU, (TLRPC.TL_inputUser, TLRPC.TL_inputUserSelf)) and curU.user_id == userId
                        if not isTarget:
                            bucket.users.add(curU)

                else:
                    inputRules.add(inputRule)

        foundAllow = found.get(TLRPC.TL_inputPrivacyValueAllowUsers)
        foundDisallow = found.get(TLRPC.TL_inputPrivacyValueDisallowUsers)

        if foundAllow:
            inputRules.add(0, foundAllow)
        if foundDisallow:
            inputRules.add(0, foundDisallow)

        inputUser = MessagesController.getInstance(account).getInputUser(user)

        if newState == STATE_ALWAYS or newState == STATE_NEVER:
            if newState == STATE_ALWAYS:
                bucket, bucketCls = foundAllow, TLRPC.TL_inputPrivacyValueAllowUsers
            else:
                bucket, bucketCls = foundDisallow, TLRPC.TL_inputPrivacyValueDisallowUsers
            if not bucket:
                bucket = bucketCls()
                inputRules.add(0, bucket)
            bucket.users.add(inputUser)

        for i in range(inputRules.size() - 1, -1, -1):
            r = inputRules.get(i)
            if isinstance(r, (TLRPC.TL_inputPrivacyValueAllowUsers, TLRPC.TL_inputPrivacyValueDisallowUsers)):
                if r.users.isEmpty():
                    inputRules.remove(i)

        req = TL_account.setPrivacy()
        req.key = inputKey
        req.rules = inputRules

        def onResponse(response, error):
            if error:
                run_on_ui_thread(lambda: callback(privacyType, False))
            else:
                def process():
                    contacts.setPrivacyRules(response.rules, privacyType)
                    callback(privacyType, True)
                run_on_ui_thread(process)

        send_request(req, RequestCallback(onResponse))

    def toInputRule(self, account, rule):
        mc = MessagesController.getInstance(account)

        singletons = (
            (TLRPC.TL_privacyValueAllowAll, TLRPC.TL_inputPrivacyValueAllowAll),
            (TLRPC.TL_privacyValueAllowContacts, TLRPC.TL_inputPrivacyValueAllowContacts),
            (TLRPC.TL_privacyValueDisallowAll, TLRPC.TL_inputPrivacyValueDisallowAll),
            (TLRPC.TL_privacyValueDisallowContacts, TLRPC.TL_inputPrivacyValueDisallowContacts),
        )
        for srcCls, dstCls in singletons:
            if isinstance(rule, srcCls):
                return dstCls()

        if isinstance(rule, (TLRPC.TL_privacyValueAllowUsers, TLRPC.TL_privacyValueDisallowUsers)):
            res = TLRPC.TL_inputPrivacyValueAllowUsers() if isinstance(rule, TLRPC.TL_privacyValueAllowUsers) else TLRPC.TL_inputPrivacyValueDisallowUsers()
            for i in range(rule.users.size()):
                u = mc.getUser(rule.users.get(i))
                if u:
                    res.users.add(mc.getInputUser(u))
            return res

        if isinstance(rule, (TLRPC.TL_privacyValueAllowChatParticipants, TLRPC.TL_privacyValueDisallowChatParticipants)):
            res = TLRPC.TL_inputPrivacyValueAllowChatParticipants() if isinstance(rule, TLRPC.TL_privacyValueAllowChatParticipants) else TLRPC.TL_inputPrivacyValueDisallowChatParticipants()
            for i in range(rule.chats.size()):
                res.chats.add(rule.chats.get(i))
            return res

        return None


def UserPrivacy(plugin, user, account):
    from elyx import gen2
    state = PrivacyState(plugin, user, account)
    proxy = gen2(UniversalFragment.UniversalFragmentDelegate, return_value=True,
        getTitle=lambda: state.getTitle(),
        onFragmentCreate=lambda: state.onFragmentCreate(),
        onFragmentDestroy=lambda: state.onFragmentDestroy(),
        beforeCreateView=lambda: state.beforeCreateView(),
        afterCreateView=lambda view: state.afterCreateView(view),
        onBackPressed=lambda: state.onBackPressed(),
        onMenuItemClick=lambda mid: state.onMenuItemClick(mid),
        fillItems=lambda items, adapter: state.fillItems(items, adapter),
        onClick=lambda item, view, position, x, y: state.onClick(item, view, position, x, y),
        onLongClick=lambda item, view, position, x, y: state.onLongClick(item, view, position, x, y))()
    state.proxy = proxy
    proxy.state = state
    return proxy


class SendAsSetupHook(PluginHook):

    def after_hooked_method(self, param):
        try:
            plugin = self.pluginRef()
            if plugin and plugin.gated("enable_account_switcher", False):
                switcherClass = plugin.accountSwitcherClass()
                if switcherClass:
                    objClass = jclass("java.lang.Object").getClass()
                    setupMethod = switcherClass.getMethod("setupForPrivateChat", objClass)
                    enterView = param.thisObject
                    run_on_ui_thread(lambda: setupMethod.invoke(None, enterView))
        except BaseException as ex:
            e(f"[hooks_misc] account switcher setup failed: {ex}")
            pass


class SendAsBlockHook(PluginHook):

    def before_hooked_method(self, param):
        try:
            plugin = self.pluginRef()
            if plugin:
                switcherClass = plugin.accountSwitcherClass()
                if switcherClass:
                    shouldBlock = switcherClass.getMethod("shouldBlockSetDefaultSendAs")
                    if shouldBlock.invoke(None):
                        param.setResult(None)
        except BaseException as ex:
            e(f"[hooks_misc] block default send-as failed: {ex}")
            pass




class Bookmarks:
    def __init__(self, plugin):
        self.helperClass = None
        self.loadDex()

    def loadDex(self):
        try:
            from core.dexloader import loadClass
            frag = get_last_fragment()
            context = frag.getParentActivity() if frag else None
            if not context:
                context = ApplicationLoader.applicationContext
            for dexName in ["classes2.dex", "classes.dex"]:
                try:
                    cls = loadClass(dexName, "com.quanta.bookmarks.QuantaBookmarksHelper", context.getClassLoader())
                    initMethod = cls.getMethod("init", jclass("android.content.Context"))
                    initMethod.invoke(None, context)
                    self.helperClass = cls
                    break
                except Exception:
                    continue
        except Exception as ex:
            e(f"Bookmarks init failed: {ex}")

    def bookmarkedIds(self, accountId, dialogId):
        if not self.helperClass:
            return []
        try:
            Integer = jclass("java.lang.Integer")
            Long = jclass("java.lang.Long")
            m = self.helperClass.getDeclaredMethod("getBookmarkedMessageIds", Integer.TYPE, Long.TYPE)
            result = m.invoke(None, Integer(int(accountId)), Long(int(dialogId)))
            return list(result) if result else []
        except Exception:
            return []

    def toggleBookmarks(self, accountId, dialogId, messageIds):
        if not self.helperClass:
            return "removed"
        try:
            Integer = jclass("java.lang.Integer")
            Long = jclass("java.lang.Long")
            Array = jclass("java.lang.reflect.Array")
            intArr = Array.newInstance(Integer.TYPE, len(messageIds))
            for i, mid in enumerate(messageIds):
                Array.setInt(intArr, i, int(mid))
            m = self.helperClass.getDeclaredMethod("toggleBookmarks", Integer.TYPE, Long.TYPE, intArr.getClass())
            jAccount = Integer(int(accountId))
            jDialog = Long(int(dialogId))
            result = int(m.invoke(None, jAccount, jDialog, intArr))
            return ["added", "removed", "limit_reached"][result]
        except Exception as ex:
            e(f"toggleBookmarks dex failed: {ex}")
            return "removed"

    def removeBookmark(self, accountId, dialogId, messageId):
        if not self.helperClass:
            return False
        try:
            Integer = jclass("java.lang.Integer")
            Long = jclass("java.lang.Long")
            m = self.helperClass.getDeclaredMethod("removeBookmark", Integer.TYPE, Long.TYPE, Integer.TYPE)
            return bool(m.invoke(None, Integer(int(accountId)), Long(int(dialogId)), Integer(int(messageId))))
        except Exception:
            return False


class StarFilter:

    @classmethod
    def loadClass(cls):
        try:
            from core.dexloader import loadClass
            try:
                frag = get_last_fragment()
                context = frag.getParentActivity() if frag else None
            except Exception:
                context = None
            if not context:
                context = ApplicationLoader.applicationContext
            return loadClass("classes3.dex", "com.quanta.reactions.QuantaStarFilter", context.getClassLoader())
        except Exception as ex:
            e(f"[starfilter] loadClass failed: {ex}")
            return None
