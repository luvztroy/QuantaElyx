import weakref

from base_plugin import MethodHook, MethodReplacement, HookFilter, hook_filters
from hook_utils import get_private_field
from java import jclass
from java.util.concurrent.atomic import AtomicBoolean
from core.qlog import d, w, e

swipePreventionEnabled = AtomicBoolean(False)


class Hook:
    def __init__(self, plugin):
        self.pluginRef = weakref.ref(plugin)

    @property
    def plugin(self):
        return self.pluginRef() if self.pluginRef else None


def backButton(activity):
    if activity is None:
        return None
    actionBar = activity.actionBar
    if actionBar is None:
        return None
    return actionBar.backButtonImageView


class PreviewTouchHook:
    def __init__(self, plugin=None):
        if plugin is not None:
            self.pluginRef = weakref.ref(plugin)
        else:
            self.pluginRef = None
        self.onDispatchTouch = None
        self.methodResolved = False

    @hook_filters(HookFilter.Condition("param.thisObject != null"))
    def before_hooked_method(self, param):
        try:
            plugin = self.pluginRef() if self.pluginRef else None
            if not plugin:
                return
            if not self.methodResolved:
                try:
                    cls = plugin.previewLockClass()
                    if cls is not None:
                        self.onDispatchTouch = cls.getMethod("onDispatchTouch", jclass("java.lang.Object"))
                except Exception:
                    self.onDispatchTouch = None
                self.methodResolved = True
            if self.onDispatchTouch is None:
                return
            self.onDispatchTouch.invoke(None, param.thisObject)
        except Exception as ex:
            w(f"PreviewTouchHook error: {ex}")


class PreviewShownHook:
    def __init__(self, plugin=None):
        if plugin is not None:
            self.pluginRef = weakref.ref(plugin)
        else:
            self.pluginRef = None

    @hook_filters(HookFilter.ArgumentNotNull(0), HookFilter.ArgumentNotNull(1))
    def after_hooked_method(self, param):
        try:
            plugin = self.pluginRef() if self.pluginRef else None
            if not plugin:
                return
            cls = plugin.previewLockClass()
            if cls is None:
                return
            m = cls.getMethod("onPreviewShown", jclass("java.lang.Object"), jclass("java.lang.Object"), jclass("java.lang.Object"))
            m.invoke(None, param.thisObject, param.args[0], param.args[1])
        except Exception as ex:
            w(f"PreviewShownHook error: {ex}")



class FabSettingsHook(Hook):

    @hook_filters(HookFilter.Condition("param.thisObject != null"))
    def after_hooked_method(self, param):
        try:
            plugin = self.pluginRef()
            if not plugin:
                return
            dialogsActivity = param.thisObject
            if dialogsActivity is None:
                return
            if plugin.gated("fab_action_selector", 0):
                try:
                    if plugin.setupFabListener(dialogsActivity):
                        d("FabSettingsHook: set up fab settings listener")
                except Exception as ex:
                    w(f"FabSettingsHook fab error: {ex}")
        except Exception as ex:
            w(f"FabSettingsHook error: {ex}")


class ActivityCleanupHook(Hook):
    def __init__(self, plugin, phase):
        Hook.__init__(self, plugin)
        self.phase = phase

    @hook_filters(HookFilter.Condition("param.thisObject != null"))
    def before_hooked_method(self, param):
        if self.phase == "before":
            self.cleanup(param)

    @hook_filters(HookFilter.Condition("param.thisObject != null"))
    def after_hooked_method(self, param):
        if self.phase == "after":
            self.cleanup(param)

    def cleanup(self, param):
        try:
            plugin = self.pluginRef()
            if not plugin:
                return
            activity = param.thisObject
            if activity is None:
                return
            activityId = id(activity)
            plugin.cleanupActivity(activityId)
            d(f"ActivityCleanupHook: cleaned up activity {activityId}")
        except Exception as ex:
            w(f"ActivityCleanupHook error: {ex}")


class DialogBotButtonHook(Hook):

    @hook_filters(HookFilter.Condition("param.thisObject != null"))
    def after_hooked_method(self, param):
        try:
            plugin = self.pluginRef()
            if not plugin:
                return
            if not plugin.gated("hide_bot_open", False):
                return
            try:
                show = bool(param.args[0])
            except Exception:
                return
            if show:
                cell = param.thisObject
                if cell is not None:
                    try:
                        cell.setOpenBotButton(False)
                    except Exception as ex:
                        d(f"[hooks_chats] set open bot button failed: {ex}")
                        pass
        except Exception as ex:
            e(f"[hooks_chats] dialog bot button hook failed: {ex}")
            pass


swipeWorkerMethod = None


def loadSwipeWorkerMethod(activity):
    global swipeWorkerMethod
    if swipeWorkerMethod is not None:
        return swipeWorkerMethod
    try:
        from core.dexloader import loadClass
        appLoader = activity.getClass().getClassLoader()
        workerCls = loadClass("classes15.dex", "com.quanta.hooks.QuantaSwipePrevention", appLoader)
        if workerCls is None:
            return None
        objCls = jclass("java.lang.Object")
        boolType = jclass("java.lang.Boolean").TYPE
        method = workerCls.getMethod("shouldAllowSwipeBack", objCls, boolType, boolType)
        swipeWorkerMethod = method
        return method
    except Exception:
        return None


class SwipePreventionHook(Hook, MethodReplacement):

    @hook_filters(HookFilter.Condition("object.get()", swipePreventionEnabled))
    def replace_hooked_method(self, param):
        try:
            plugin = self.pluginRef()
            if not plugin:
                return True
            preventEditing = plugin.gated("prevent_swipe_while_editing", False)
            preventTyping = plugin.gated("prevent_swipe_while_typing", False)
            if not preventEditing and not preventTyping:
                return True
            activity = param.thisObject
            if activity is None:
                return True
            method = loadSwipeWorkerMethod(activity)
            if method is None:
                return True
            return bool(method.invoke(None, activity, preventEditing, preventTyping))
        except Exception as ex:
            w(f"SwipePreventionHook error: {ex}")
            return True


def loadBotHookClass():
    try:
        from core.dexloader import loadClass
        from org.telegram.ui.Components import ChatActivityEnterView
        appLoader = ChatActivityEnterView.getClass().getClassLoader()
        return loadClass("classes10.dex", "com.quanta.hooks.QuantaBotButtonHook", appLoader)
    except Exception:
        return None


class UpdateBotButtonHook(Hook):

    @hook_filters(HookFilter.Condition("param.thisObject != null"))
    def replace_hooked_method(self, param):
        try:
            plugin = self.pluginRef()
            if plugin and plugin.gated("hide_bot_button", False):
                javaCls = loadBotHookClass()
                if javaCls is not None:
                    try:
                        javaCls.hideBotButtons(param.thisObject)
                    except Exception:
                        objCls = jclass("java.lang.Object")
                        m = javaCls.getMethod("hideBotButtons", objCls)
                        m.invoke(None, param.thisObject)
                else:
                    selfInstance = param.thisObject
                    botButton = getattr(selfInstance, 'botButton', None)
                    if botButton:
                        botButton.setVisibility(8)
                    botCommandsMenuButton = getattr(selfInstance, 'botCommandsMenuButton', None)
                    if botCommandsMenuButton:
                        botCommandsMenuButton.setVisibility(8)
            return None
        except Exception as ex:
            w(f"UpdateBotButtonHook error: {ex}")
            return None


class BackBadgeHook(Hook, MethodHook):

    @hook_filters(HookFilter.Condition("param.thisObject != null"))
    def after_hooked_method(self, param):
        try:
            plugin = self.pluginRef()
            if not plugin:
                return
            chatActivity = param.thisObject
            back_button = backButton(chatActivity)
            if back_button is None:
                return
            try:
                badgeClass = plugin.backBadgeClass()
                if badgeClass:
                    objClass = jclass("java.lang.Object").getClass()
                    hasMethod = badgeClass.getMethod("hasBadge", objClass)
                    hasBadge = hasMethod.invoke(None, back_button)
                    if not hasBadge:
                        createMethod = badgeClass.getMethod("createBadge", objClass, objClass)
                        createMethod.invoke(None, chatActivity.actionBar, back_button)
                    updateMethod = badgeClass.getMethod("updateBadge", objClass)
                    updateMethod.invoke(None, chatActivity)
            except Exception as ex:
                w(f"BackBadgeHook badge error: {ex}")
        except Exception as ex:
            w(f"BackBadgeHook error: {ex}")


class BadgeCleanupHook(Hook, MethodHook):
    def __init__(self, plugin):
        Hook.__init__(self, plugin)
        MethodHook.__init__(self)

    @hook_filters(HookFilter.Condition("param.thisObject != null"))
    def after_hooked_method(self, param):
        try:
            chatActivity = param.thisObject
            if backButton(chatActivity) is None:
                return
            plugin = self.pluginRef()
            if not plugin:
                return
            try:
                badgeClass = plugin.backBadgeClass()
                if badgeClass:
                    objClass = jclass("java.lang.Object").getClass()
                    method = badgeClass.getMethod("destroyBadge", objClass)
                    method.invoke(None, chatActivity)
                    d("BadgeCleanupHook: removed badge via Java")
            except Exception as dex:
                w(f"BadgeCleanupHook badge destroy error: {dex}")
        except Exception as ex:
            w(f"BadgeCleanupHook error: {ex}")


def loadPreviewSendButtonClass():
    try:
        from core.dexloader import loadClass
        from org.telegram.ui.Components import ChatActivityEnterView
        appLoader = ChatActivityEnterView.getClass().getClassLoader()
        return loadClass("classes10.dex", "com.quanta.preview.QuantaPreviewSendButton", appLoader)
    except Exception:
        return None


class PreviewSendButtonHook(Hook):

    @hook_filters(HookFilter.Condition("param.thisObject != null"))
    def after_hooked_method(self, param):
        try:
            plugin = self.pluginRef()
            if not plugin:
                return
            previewView = param.thisObject
            chatActivity = param.args[1] if param.args and len(param.args) > 1 else None
            if previewView is None or chatActivity is None:
                return
            javaCls = loadPreviewSendButtonClass()
            if javaCls is not None:
                try:
                    javaCls.addSendButton(previewView, chatActivity)
                except Exception:
                    objCls = jclass("java.lang.Object")
                    m = javaCls.getMethod("addSendButton", objCls, objCls)
                    m.invoke(None, previewView, chatActivity)
        except Exception as ex:
            w(f"PreviewSendButtonHook error: {ex}")


class GoToMessageHook(Hook):

    @hook_filters(HookFilter.Condition("param.thisObject != null"))
    def after_hooked_method(self, param):
        try:
            plugin = self.pluginRef()
            if not plugin:
                return
            chatActivity = param.thisObject
            activityId = id(chatActivity)
            if activityId not in plugin.chatActionBarHookedActivities:
                plugin.chatActionBarHookedActivities.add(activityId)
                if plugin.gated("enable_goto_message", False):
                    self.addGoToMessageItem(chatActivity)
                    d("GoToMessageHook: added goto message item")
        except Exception as ex:
            plugin = self.pluginRef()
            if plugin:
                w(f"GoToMessageHook error: {ex}")

    def loadMenuClass(self, chatActivity):
        try:
            from core.dexloader import loadClass
            appLoader = chatActivity.getClass().getClassLoader()
            return loadClass("classes4.dex", "com.quanta.menu.QuantaMenuHelper", appLoader)
        except Exception:
            return None

    def addGoToMessageItem(self, chatActivity):
        try:
            plugin = self.pluginRef()
            if not plugin:
                return
            menuClass = self.loadMenuClass(chatActivity)
            if menuClass is None:
                return
            R = plugin.resolveClass("org.telegram.messenger.R")
            if R is None:
                return
            gotoIcon = R.drawable.msg_to_beginning
            gotoText = "Go to Message"
            Integer = jclass("java.lang.Integer")
            addItem = menuClass.getMethod("addMenuItem",
                jclass("java.lang.Object").getClass(),
                jclass("java.lang.Integer").TYPE,
                jclass("java.lang.Integer").TYPE,
                jclass("java.lang.String").getClass())
            addItem.invoke(None, chatActivity, Integer(plugin.gotoMessageMenuId), Integer(gotoIcon), gotoText)
            d("GoToMessageHook: added goto item via QuantaMenuHelper")
            self.hookActionBarClick(chatActivity)
        except Exception as ex:
            plugin = self.pluginRef()
            if plugin:
                w(f"addGoToMessageItem error: {ex}")

    def hookActionBarClick(self, chatActivity):
        try:
            actionBar = get_private_field(chatActivity, "actionBar")
            if actionBar is None:
                return
            currentCallback = get_private_field(actionBar, "actionBarMenuOnItemClick")
            if currentCallback is None:
                return
            callbackClass = currentCallback.getClass()
            plugin = self.pluginRef()
            if not plugin:
                return
            onItemClickMethod = plugin.findMethodByCount(callbackClass, "onItemClick", 1)
            hookHandler = GoToMessageClickHook(plugin, chatActivity)
            if plugin.hookChatActionBarClickRef:
                plugin.unhook_method(plugin.hookChatActionBarClickRef)
            plugin.hookChatActionBarClickRef = plugin.trackHook(plugin.hook_method(
                onItemClickMethod,
                hookHandler
            ))
            d("GoToMessageHook: hooked action bar click callback")
        except Exception as ex:
            plugin = self.pluginRef()
            if plugin:
                w(f"hookActionBarClick error: {ex}")


class GoToMessageClickHook(Hook):
    def __init__(self, plugin, chatActivity):
        Hook.__init__(self, plugin)
        self.chatActivity = chatActivity

    @hook_filters(HookFilter.ArgumentNotNull(0))
    def before_hooked_method(self, param):
        try:
            plugin = self.pluginRef()
            if not plugin:
                return
            itemId = int(param.args[0])
            if itemId == plugin.gotoMessageMenuId:
                plugin.showGotoDialog(self.chatActivity)
                param.setResult(None)
                d("GoToMessageClickHook: goto message clicked")
        except Exception as ex:
            plugin = self.pluginRef()
            if plugin:
                w(f"GoToMessageClickHook error: {ex}")


class UsernameClickHook(MethodHook):
    @hook_filters(HookFilter.Condition("param.thisObject != null"), HookFilter.ArgumentNotNull(0))
    def before_hooked_method(self, param):
        try:
            profileActivity = param.thisObject
            position = param.args[0]
            usernameRow = get_private_field(profileActivity, "usernameRow")
            setUsernameRow = get_private_field(profileActivity, "setUsernameRow")
            if position != usernameRow and position != setUsernameRow:
                return
            userId = get_private_field(profileActivity, "userId")
            chatId = get_private_field(profileActivity, "chatId")
            if userId != 0:
                return
            if chatId == 0:
                return
            param.setResult(True)
            d("unify_username: blocked default click for channel username row")
        except Exception as ex:
            e(f"unify_username process_click failed: {ex}")


class UsernameRowHook(Hook, MethodHook):
    def __init__(self, plugin):
        Hook.__init__(self, plugin)
        MethodHook.__init__(self)

    @hook_filters(HookFilter.Condition("param.thisObject != null"), HookFilter.ArgumentNotNull(0), HookFilter.ArgumentNotNull(1))
    def after_hooked_method(self, param):
        try:
            listAdapter = param.thisObject
            holder = param.args[0]
            position = param.args[1]
            thisClass = listAdapter.getClass()
            outerField = thisClass.getDeclaredField("this$0")
            outerField.setAccessible(True)
            profileActivity = outerField.get(listAdapter)
            usernameRow = get_private_field(profileActivity, "usernameRow")
            if position != usernameRow:
                return
            userId = get_private_field(profileActivity, "userId")
            chatId = get_private_field(profileActivity, "chatId")
            if userId != 0:
                return
            if chatId == 0:
                return
            from org.telegram.messenger import MessagesController, ChatObject, LocaleController, R
            currentAccount = get_private_field(profileActivity, "currentAccount")
            messagesController = MessagesController.getInstance(currentAccount)
            chat = messagesController.getChat(chatId)
            if not chat:
                return
            username = ChatObject.getPublicUsername(chat)
            if not username:
                return
            view = holder.itemView
            plugin = self.pluginRef()
            if not plugin:
                return
            textDetailCellClass = plugin.resolveClass("org.telegram.ui.Cells.TextDetailCell")
            if not textDetailCellClass.getClass().isInstance(view):
                return
            newText = "@" + username
            newLabel = LocaleController.getString(R.string.Username)
            view.setTextAndValue(newText, newLabel, True)
            from android_utils import OnClickListener, OnLongClickListener
            from org.telegram.messenger import AndroidUtilities
            from android.view import HapticFeedbackConstants
            def onClick(v):
                text = "@" + username
                AndroidUtilities.addToClipboard(text)
                from ui.bulletin import BulletinHelper
                from org.telegram.messenger import R as R_tg
                BulletinHelper.show_simple(LocaleController.getString(R.string.UsernameCopied), R_tg.raw.copy, profileActivity)
            def onLongClick(v):
                v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING)
                link = "https://t.me/" + username
                AndroidUtilities.addToClipboard(link)
                from ui.bulletin import BulletinHelper
                from org.telegram.messenger import R as R_tg
                BulletinHelper.show_simple(LocaleController.getString(R.string.LinkCopied), R_tg.raw.copy, profileActivity)
                return True
            from org.telegram.ui.ActionBar import Theme as UITheme
            view.setForeground(UITheme.createSelectorDrawable(UITheme.getColor(UITheme.key_listSelector), 2))
            view.setOnClickListener(OnClickListener(onClick))
            view.setOnLongClickListener(OnLongClickListener(onLongClick))
            d(f"unify_username: set username row to @{username}")
        except Exception as ex:
            e(f"unify_username bind failed: {ex}")


