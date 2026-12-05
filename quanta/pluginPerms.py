from base_plugin import MethodHook
from client_utils import get_last_fragment
from ui.bulletin import BulletinHelper
from ui.settings import Header, Text, Divider
from hook_utils import find_class, get_private_field
from java import jclass
from java.lang import Integer

from core.qlog import d, i, e
from core.utils import getString
from elyx import Callback
import store as settings
from quanta.pluginHelpers import lottieIntroItem

scanTries = {}
customizeOpenPids = set()
MAX_SCAN_TRIES = 3

analyzerGroupTitles = {3: "PluginAnalysisGroupCritical", 2: "PluginAnalysisGroupDanger", 1: "PluginAnalysisGroupCaution", 0: "PluginAnalysisGroupInfo"}
analyzerGroupFallback = {3: "Critical", 2: "Dangerous", 1: "Needs attention", 0: "Other"}
permSummaryPhrases = {
    "hooks": "modify the app",
    "native": "run native code",
    "network": "use the network",
    "files": "read and write files",
    "messages.read": "read messages",
    "messages.send": "send messages",
    "intents": "open other apps",
}


def analyzerGroupTitle(severity):
    try:
        from java import jclass
        RString = jclass("org.telegram.messenger.R$string")
        LocaleController = jclass("org.telegram.messenger.LocaleController")
        return LocaleController.getString(getattr(RString, analyzerGroupTitles[severity]))
    except Exception:
        return analyzerGroupFallback.get(severity, "Other")


def analyzerLimitations():
    try:
        from java import jclass
        RString = jclass("org.telegram.messenger.R$string")
        LocaleController = jclass("org.telegram.messenger.LocaleController")
        return LocaleController.getString(RString.PluginAnalysisLimitations)
    except Exception:
        return "Static analysis can't see code that a plugin downloads or decrypts while running."


def permDisplayLabel(perm):
    if perm == "full":
        return getString("perm_level_full", "Full access")
    return getString(f"perm_{perm.replace('.', '_')}", perm)


def permLevelNames():
    return [getString("perm_level_isolated", "Isolated"), getString("perm_level_limited", "Limited"), getString("perm_level_full", "Full access")]

class PermHooks:
    def maybeGrandfatherPermissions(self):
        try:
            if settings.get("permGrandfatheredV1", False):
                return
            import quanta.permissions as perms
            if perms.backend() is None:
                return
            settings.set("permGrandfatheredV1", True)
            from com.exteragram.messenger.plugins import PluginsController
            controller = PluginsController.getInstance()
            ids = jclass("java.util.ArrayList")(controller.plugins.keySet())
            done = 0
            for idx in range(ids.size()):
                pid = str(ids.get(idx))
                if pid == "quanta":
                    continue
                try:
                    if perms.stored(pid) is not None or perms.storedFingerprint(pid) is not None:
                        continue
                    if any(perms.isDenied(pid, p) for p in perms.REQUESTABLE):
                        continue
                    path = controller.getPluginPath(pid)
                    disableDefault = bool(settings.get(perms.DISABLE_BY_DEFAULT_KEY, False))
                    if disableDefault:
                        grants, level = [], perms.ISOLATED
                    else:
                        grants, level = self.detectedGrants(pid, path)
                    perms.setLevel(pid, level)
                    if grants:
                        perms.setGranted(pid, grants)
                    self.stampPluginFingerprint(pid)
                    self.syncPermissionMirrors(pid)
                    done += 1
                except Exception as ex:
                    e(f"[PluginEngine] grandfather failed for {pid}: {ex}")
            i(f"[PluginEngine] grandfathered permissions for {done} existing plugins")
            if done:
                self.showGrandfatherSheet()
        except Exception as ex:
            e(f"[PluginEngine] permission grandfathering failed: {ex}")

    def maybeRegrantIsolated(self):
        try:
            if settings.get("permRegrantV1", False):
                return
            import quanta.permissions as perms
            if perms.backend() is None:
                return
            settings.set("permRegrantV1", True)
            disableDefault = bool(settings.get(perms.DISABLE_BY_DEFAULT_KEY, False))
            if disableDefault:
                return
            from com.exteragram.messenger.plugins import PluginsController
            controller = PluginsController.getInstance()
            ids = jclass("java.util.ArrayList")(controller.plugins.keySet())
            done = 0
            regranted = []
            for idx in range(ids.size()):
                pid = str(ids.get(idx))
                if pid == "quanta":
                    continue
                try:
                    if perms.getLevel(pid) != perms.ISOLATED:
                        continue
                    if perms.stored(pid):
                        continue
                    if any(perms.isDenied(pid, p) for p in perms.REQUESTABLE):
                        continue
                    path = controller.getPluginPath(pid)
                    grants, level = self.detectedGrants(pid, path)
                    perms.setLevel(pid, level)
                    if grants:
                        perms.setGranted(pid, grants)
                    self.syncPermissionMirrors(pid)
                    done += 1
                    regranted.append(pid)
                except Exception as ex:
                    e(f"[PluginEngine] re-grant failed for {pid}: {ex}")
            i(f"[PluginEngine] re-granted permissions for {done} plugins: {', '.join(regranted)}")
        except Exception as ex:
            e(f"[PluginEngine] permission re-grant failed: {ex}")

    def detectedGrants(self, pid, path):
        import quanta.permissions as perms
        blockNativeDefault = bool(settings.get(perms.BLOCK_NATIVE_BY_DEFAULT_KEY, False))
        detected = perms.engineAnalysisNeeds(pid, str(path)) if path else None
        if detected is None:
            grants = [p for p in perms.REQUESTABLE if not (blockNativeDefault and p == perms.NATIVE)]
        else:
            grants = [p for p in perms.REQUESTABLE if p in detected and not (blockNativeDefault and p == perms.NATIVE)]
        if any(p in perms.DANGEROUS for p in grants):
            level = perms.TRUSTED
        elif grants:
            level = perms.GATED
        else:
            level = perms.ISOLATED
        return grants, level

    def showGrandfatherSheet(self, attempt=0):
        try:
            if get_last_fragment() is None:
                if attempt < 10:
                    from android.os import Handler, Looper
                    from elyx import Runnable
                    Handler(Looper.getMainLooper()).postDelayed(Runnable(lambda: self.showGrandfatherSheet(attempt + 1)), 1000)
                else:
                    e("[PluginEngine] grandfather sheet dropped: no fragment after 10s")
                return
            from widgets.bottomSheet import showBottomSheet
            from org.telegram.messenger import R as RTg
            showBottomSheet(
                title=getString("perm_grandfather_title", "Permissions are on"),
                description=getString("perm_grandfather_message", "Your existing plugins kept the access they already had, so nothing breaks. New plugins will ask before using sensitive features."),
                button_text=getString("perm_grandfather_review", "Review plugins"),
                button2_text=getString("perm_grandfather_got_it", "Got it"),
                on_button_click=lambda: self.openPermissionsPicker(),
                show_close_button=True,
                lottie_raw=getattr(RTg.raw, "media_forbidden", 0) or None,
                sticker_size=120,
            )
        except Exception as ex:
            e(f"[PluginEngine] grandfather sheet failed: {ex}")

    def openPermissionsPicker(self):
        try:
            self.openCategoryPage("plugin_permissions")
        except Exception as ex:
            e(f"[PluginEngine] open permissions picker failed: {ex}")

    def openPermissionsSettings(self, view=None):
        try:
            if self.isExteraLess():
                self.openExteraLessPage("perm_settings", getString("perm_settings_title", "Permissions"))
                return
            fragment = get_last_fragment()
            if fragment is None or view is None:
                return
            from org.telegram.ui.Components import UItem
            from com.exteragram.messenger.plugins.models import CustomSetting
            from android_utils import run_on_ui_thread
            item = UItem.asCustom(view)
            CustomSetting(item, None, self.pluginPermissionsSettingsPage, None, None)
            item.text = getString("perm_settings_title", "Permissions")
            run_on_ui_thread(lambda: fragment.onClick(item, view, 0, 0.0, 0.0))
        except Exception as ex:
            e(f"[PluginEngine] open permissions settings failed: {ex}")

    def installPermissionGate(self):
        import quanta.permissions as perms
        perms.setMasterEnabled(bool(settings.get(perms.MASTER_KEY, False)))
        try:
            gatePriority = jclass("de.robv.android.xposed.XC_MethodHook").PRIORITY_HIGHEST
        except Exception:
            gatePriority = 10000
        gateHook = lambda method, hook: self.hook_method(method, hook, priority=gatePriority)

        gateErrorCounts = {}

        def gateError(name, ex):
            count = gateErrorCounts.get(name, 0) + 1
            gateErrorCounts[name] = count
            e(f"[PluginEngine] {name} gate failed ({count}x): {ex}")

        class EventGate(MethodHook):
            def before_hooked_method(self, param):
                pid = None
                try:
                    pid = param.args[0]
                    if not pid:
                        return
                    pid = str(pid)
                    if pid == "quanta":
                        perms.logBlocked(pid, perms.MESSAGES_READ, "spoofed quanta event hook")
                        notifyBlocked(pid, perms.MESSAGES_READ)
                        param.setResult(None)
                        return
                    name = str(param.args[1]) if param.args[1] else ""
                    perm = perms.MESSAGES_SEND if name == "send_message_hook" else perms.MESSAGES_READ
                    if not perms.checkPermission(pid, perm):
                        perms.logBlocked(pid, perm, name)
                        notifyBlocked(pid, perm)
                        param.setResult(None)
                        return
                    perms.logUse(pid, perm, name)
                except Exception as ex:
                    gateError("event", ex)
                    if pid:
                        param.setResult(None)

        class XposedGate(MethodHook):
            def __init__(self, multi=False):
                self.multi = multi

            def before_hooked_method(self, param):
                pid = None
                handles = []
                try:
                    pid = param.args[0]
                    if pid:
                        pid = str(pid)
                    if self.multi:
                        unhooks = param.args[1]
                        if unhooks is not None:
                            for idx in range(unhooks.size()):
                                handles.append(unhooks.get(idx))
                    else:
                        handles.append(param.args[1])
                    for u in handles:
                        if u is None:
                            continue
                        try:
                            cb = u.getCallback()
                        except Exception:
                            cb = None
                        if cb is None:
                            continue
                        try:
                            cbName = str(cb.getClass().getName() or "")
                        except Exception:
                            continue
                        if "PyMethodHook" not in cbName:
                            continue
                        try:
                            cbPid = get_private_field(cb, "pluginId")
                        except Exception:
                            cbPid = None
                        if cbPid is not None and str(cbPid) != pid:
                            try:
                                u.unhook()
                            except Exception:
                                pass
                            perms.logBlocked(pid or str(cbPid), perms.HOOKS, "forged hook registration")
                            notifyBlocked(pid or str(cbPid), perms.HOOKS)
                            param.setResult(None)
                            return
                    if not pid or pid == "quanta":
                        return
                    if not perms.checkPermission(pid, perms.HOOKS):
                        perms.logBlocked(pid, perms.HOOKS, "install hook")
                        notifyBlocked(pid, perms.HOOKS)
                        for u in handles:
                            if u is not None:
                                try:
                                    u.unhook()
                                except Exception as ex:
                                    e(f"[PluginEngine] permission gate unhook failed: {ex}")
                                    pass
                        param.setResult(None)
                        return
                    perms.logUse(pid, perms.HOOKS, "install hook")
                except Exception as ex:
                    gateError("xposed", ex)
                    if pid and pid != "quanta":
                        for u in handles:
                            if u is not None:
                                try:
                                    u.unhook()
                                except Exception:
                                    pass
                        param.setResult(None)

        class EngineMarkHook(MethodHook):
            def before_hooked_method(self, param):
                try:
                    pid = param.args[param.args.length - 1]
                    if pid:
                        perms.markPush(str(pid))
                except Exception as ex:
                    e(f"[PluginEngine] permission gate mark push failed: {ex}")
                    pass

            def after_hooked_method(self, param):
                try:
                    perms.markPop()
                except Exception as ex:
                    e(f"[PluginEngine] permission gate mark pop failed: {ex}")
                    pass

        def peerTitle(peer):
            try:
                from org.telegram.messenger import MessagesController, UserConfig
                account = UserConfig.selectedAccount
                mc = MessagesController.getInstance(account)
                def peerInt(attr):
                    try:
                        value = getattr(peer, attr, None)
                        return int(value) if value else 0
                    except Exception:
                        return 0
                chatId = peerInt("chat_id")
                userId = peerInt("user_id")
                channelId = peerInt("channel_id")
                if channelId:
                    chat = mc.getChat(channelId)
                    if chat is not None and chat.title:
                        return str(chat.title)
                if chatId:
                    chat = mc.getChat(chatId)
                    if chat is not None and chat.title:
                        return str(chat.title)
                if userId:
                    user = mc.getUser(userId)
                    if user is not None:
                        name = ""
                        try:
                            if user.first_name:
                                name = str(user.first_name)
                            if user.last_name:
                                name = (name + " " + str(user.last_name)).strip()
                        except Exception:
                            pass
                        if name:
                            return name
                        try:
                            if user.username:
                                return "@" + str(user.username)
                        except Exception:
                            pass
            except Exception:
                pass
            return None

        class SendSinkHook(MethodHook):
            def before_hooked_method(self, param):
                pid = None
                try:
                    pid = attributedPid()
                    if not pid or pid == "quanta":
                        return
                    detail = "send message"
                    try:
                        params = param.args[0] if param.args else None
                        if params is not None:
                            peer = getattr(params, "peer", None)
                            if peer is not None:
                                title = peerTitle(peer)
                                if title:
                                    detail = "send to " + title
                    except Exception:
                        pass
                    if not perms.checkPermission(pid, perms.MESSAGES_SEND):
                        perms.logBlocked(pid, perms.MESSAGES_SEND, detail)
                        notifyBlocked(pid, perms.MESSAGES_SEND)
                        param.setResult(None)
                        return
                    perms.logUse(pid, perms.MESSAGES_SEND, detail)
                except Exception as ex:
                    gateError("send", ex)
                    if pid and pid != "quanta":
                        param.setResult(None)

        tlBulletinSeen = set()

        def pluginDisplayName(pid):
            try:
                from com.exteragram.messenger.plugins import PluginsController
                jp = PluginsController.getInstance().plugins.get(pid)
                if jp is not None and jp.name:
                    return str(jp.name)
            except Exception as ex:
                e(f"[PluginEngine] permission gate plugin name failed: {ex}")
                pass
            return pid

        def notifyBlocked(pid, perm):
            pair = (pid, perm)
            if pair in tlBulletinSeen:
                return
            tlBulletinSeen.add(pair)
            if perm == "full":
                label = getString("perm_level_full", "Full access")
            else:
                label = getString(f"perm_{perm.replace('.', '_')}", perm)
            BulletinHelper.show_error(getString("perm_blocked_short", "{name}: {perm} blocked").format(name=pluginDisplayName(pid), perm=label))

        TL_READ_NS = {"messages", "users", "contacts", "channels", "stickers", "help", "updates", "photos"}
        TL_READ_VERBS = ("get", "search", "read", "check", "view")
        TL_SEND_VERBS = ("send", "forward", "edit", "delete", "update", "set", "mark")

        def tlRequestPerm(fullName):
            ns = method = None
            if "$TL_" in fullName:
                tail = fullName.split("$TL_", 1)[1]
                if "_" in tail:
                    ns, method = tail.split("_", 1)
            elif ".tl.TL_" in fullName and "$" in fullName:
                outer, method = fullName.rsplit("$", 1)
                ns = outer.split(".tl.TL_", 1)[1]
            if not ns or not method:
                return None
            verb = method.lower()
            if ns == "upload":
                if verb.startswith("get"):
                    return perms.MESSAGES_READ
                if verb.startswith("save"):
                    return perms.MESSAGES_SEND
                return None
            if ns in TL_READ_NS and verb.startswith(TL_READ_VERBS):
                return perms.MESSAGES_READ
            if ns == "messages" and verb.startswith(TL_SEND_VERBS):
                return perms.MESSAGES_SEND
            return None

        def tlShortName(fullName):
            try:
                short = str(fullName).rsplit(".", 1)[-1]
                if "$" in short:
                    short = short.rsplit("$", 1)[-1]
                if short.startswith("TL_"):
                    short = short[3:]
                if "_" in short:
                    short = short.replace("_", ".", 1)
                return short
            except Exception:
                return str(fullName)

        tlZero = jclass("java.lang.Integer")(0)

        class TlGate(MethodHook):
            def __init__(self, voidMethod=False):
                self.voidMethod = voidMethod

            def before_hooked_method(self, param):
                pid = None
                try:
                    pid = attributedPid()
                    if not pid or pid == "quanta":
                        return
                    name = ""
                    try:
                        if param.args and param.args[0] is not None and hasattr(param.args[0], "getClass"):
                            name = str(param.args[0].getClass().getName())
                    except Exception as ex:
                        d(f"[PluginEngine] tl gate arg probe failed: {ex}")
                        pass
                    perm = tlRequestPerm(name)
                    short = tlShortName(name)
                    if perm is not None:
                        if not perms.checkPermission(pid, perm):
                            perms.logBlocked(pid, perm, short)
                            notifyBlocked(pid, perm)
                        else:
                            perms.logUse(pid, perm, short)
                            return
                    else:
                        if perms.getLevel(pid) == perms.TRUSTED:
                            return
                        perms.logBlocked(pid, "full", short)
                        notifyBlocked(pid, "full")
                    param.setResult(None if self.voidMethod else tlZero)
                except Exception as ex:
                    gateError("tl", ex)
                    if pid and pid != "quanta":
                        param.setResult(None if self.voidMethod else tlZero)

        def attributedPid(frame=None):
            pid = perms.markCurrent()
            if pid:
                return str(pid)
            if frame is None:
                import sys
                frame = sys._getframe(1)
            return callerPidFrom(frame)

        def callerPidFrom(frame):
            try:
                while frame is not None:
                    try:
                        gid = frame.f_globals.get("__id__")
                        if isinstance(gid, str) and gid:
                            if gid == "quanta":
                                if perms.isQuantaFile(perms.callerFile(frame)):
                                    return None
                            else:
                                return gid
                        s = frame.f_locals.get("self")
                        if s is not None:
                            sid = getattr(s, "id", None)
                            if isinstance(sid, str) and sid:
                                if sid == "quanta":
                                    if perms.isQuantaFile(perms.callerFile(frame)):
                                        return None
                                else:
                                    return sid
                    except Exception as ex:
                        d(f"[PluginEngine] caller pid frame probe failed: {ex}")
                        pass
                    frame = frame.f_back
                return None
            except Exception:
                return "quanta:unattributed"

        def calledFromPython(methodName):
            try:
                from java.lang import Thread
                stack = Thread.currentThread().getStackTrace()
                anchorIdx = -1
                for idx in range(stack.length):
                    el = stack[idx]
                    cls = str(el.getClassName())
                    mth = str(el.getMethodName())
                    if (cls == "de.robv.android.xposed.XposedBridge" and mth == "handleHookedMethod") or (cls == "com.exteragram.messenger.plugins.PluginsController" and mth == methodName):
                        anchorIdx = idx
                        break
                if anchorIdx < 0:
                    return False
                for idx in range(anchorIdx + 1, stack.length):
                    if str(stack[idx].getClassName()).startswith("com.chaquo.python"):
                        return True
                return False
            except Exception:
                return True

        def guardCap(perm, frame=None, detail=None):
            pid = None
            try:
                pid = attributedPid(frame)
                if not pid or pid == "quanta":
                    return True
                if not perms.checkPermission(pid, perm):
                    perms.logBlocked(pid, perm, detail)
                    notifyBlocked(pid, perm)
                    return False
                perms.logUse(pid, perm, detail)
                return True
            except Exception as ex:
                gateError("guard", ex)
                return not pid or pid == "quanta"

        class IntentGate(MethodHook):
            def before_hooked_method(self, param):
                try:
                    detail = None
                    try:
                        intent = param.args[0] if param.args else None
                        if intent is not None:
                            data = intent.getData()
                            if data is not None:
                                detail = str(data)
                            else:
                                action = intent.getAction()
                                if action:
                                    detail = str(action)
                    except Exception:
                        pass
                    if not guardCap(perms.INTENTS, detail=detail):
                        param.setResult(None)
                except Exception as ex:
                    gateError("intent", ex)

        class NativeGate(MethodHook):
            def before_hooked_method(self, param):
                try:
                    detail = None
                    try:
                        if param.args and param.args.length:
                            detail = str(param.args[param.args.length - 1])
                    except Exception:
                        pass
                    if not guardCap(perms.NATIVE, detail=detail):
                        param.setResult(None)
                except Exception as ex:
                    gateError("native", ex)

        class JavaGate(MethodHook):
            def __init__(self, perm, kind, ctor=False):
                self.perm = perm
                self.kind = kind
                self.ctor = ctor

            def before_hooked_method(self, param):
                if not perms.masterSwitchOn:
                    return
                try:
                    detail = self.kind
                    try:
                        if self.kind == "fileArg":
                            detail = str(param.args[0].getPath())
                        elif self.kind == "fileThis":
                            detail = str(param.thisObject.getPath())
                        elif self.kind == "url":
                            detail = str(param.thisObject.getHost())
                        elif self.kind == "okhttpArg":
                            detail = str(param.args[0].url().host())
                        elif self.kind == "okhttpThis":
                            detail = str(param.thisObject.request().url().host())
                    except Exception:
                        detail = None
                    if self.kind in ("fileArg", "fileThis") and (detail is None or not perms.extPath(detail)):
                        return
                    if not guardCap(self.perm, detail=detail):
                        if self.ctor:
                            try:
                                param.setThrowable(jclass("java.lang.SecurityException")("Quanta: files permission not granted"))
                            except Exception:
                                param.setResult(None)
                        else:
                            param.setResult(None)
                except Exception as ex:
                    gateError("java", ex)

        pluginSelf = self

        class UpdateResetHook(MethodHook):
            def after_hooked_method(self, param):
                try:
                    pid = param.args[0]
                    if pid:
                        pluginSelf.resetIfCodeChanged(str(pid))
                except Exception as ex:
                    e(f"[PluginEngine] update reset failed: {ex}")

        class DeleteWipeHook(MethodHook):
            def after_hooked_method(self, param):
                try:
                    pid = param.args[0]
                    if not pid:
                        return
                    pid = str(pid)
                    if pid == "quanta":
                        return
                    perms.clear(pid)
                    i(f"[PermissionGate] cleared permission history for deleted plugin {pid}")
                except Exception as ex:
                    e(f"[PluginEngine] permission wipe failed: {ex}")

        class ProtectQuantaHook(MethodHook):
            def __init__(self, methodName):
                self.methodName = methodName

            def before_hooked_method(self, param):
                caller = None
                targetQuanta = False
                try:
                    if not perms.masterSwitchOn:
                        return
                    target = param.args[0] if param.args else None
                    if not target or str(target) != "quanta":
                        return
                    targetQuanta = True
                    caller = attributedPid()
                    if caller == "quanta":
                        return
                    if not caller and not calledFromPython(self.methodName):
                        return
                    who = caller or "a plugin"
                    i(f"[PermissionGate] blocked {self.methodName} of quanta by {who}")
                    pair = (who, "protect-" + self.methodName)
                    if pair not in tlBulletinSeen:
                        tlBulletinSeen.add(pair)
                        BulletinHelper.show_error(f"Blocked an attempt to {self.methodName} Quanta")
                    param.setResult(None)
                except Exception as ex:
                    e(f"[PluginEngine] protect quanta failed: {ex}")
                    if targetQuanta and caller != "quanta":
                        param.setResult(None)

        try:
            controllerClass = find_class("com.exteragram.messenger.plugins.PluginsController").getClass()
            eventMethod = self.findMethodByCount(controllerClass, "addEventHook", 4)
            self.hookRefs.append(gateHook(eventMethod, EventGate()))
            xposedMethod = self.findMethodByCount(controllerClass, "addXposedHook", 2)
            self.hookRefs.append(gateHook(xposedMethod, XposedGate()))
            xposedMultiMethod = self.findMethodByCount(controllerClass, "addXposedHooks", 2)
            self.hookRefs.append(gateHook(xposedMultiMethod, XposedGate(multi=True)))
            engineClass = find_class("com.exteragram.messenger.plugins.PythonPluginsEngine").getClass()
            mark = EngineMarkHook()
            self.hookRefs.append(gateHook(self.findMethodByCount(engineClass, "executePreRequestHook", 4), mark))
            self.hookRefs.append(gateHook(self.findMethodByCount(engineClass, "executePostRequestHook", 5), mark))
            self.hookRefs.append(gateHook(self.findMethodByCount(engineClass, "executeUpdateHook", 4), mark))
            self.hookRefs.append(gateHook(self.findMethodByCount(engineClass, "executeUpdatesHook", 4), mark))
            self.hookRefs.append(gateHook(self.findMethodByCount(engineClass, "executeSendMessageHook", 3), mark))
            helperClass = find_class("org.telegram.messenger.SendMessagesHelper").getClass()
            self.hookRefs.append(gateHook(self.findMethodByCount(helperClass, "sendMessage", 1), SendSinkHook()))
            callbackClass = find_class("org.telegram.messenger.Utilities$Callback").getClass()
            self.hookRefs.append(gateHook(self.findMethodByCount(controllerClass, "deletePlugin", 2), DeleteWipeHook()))
            i("[PluginEngine] permission gate installed")
        except Exception as ex:
            e(f"[PluginEngine] permission gate install failed: {ex}")
        try:
            controllerClass = find_class("com.exteragram.messenger.plugins.PluginsController").getClass()
            self.hookRefs.append(gateHook(self.findMethodByCount(controllerClass, "deletePlugin", 2), ProtectQuantaHook("deletePlugin")))
            self.hookRefs.append(gateHook(self.findMethodByCount(controllerClass, "setPluginEnabled", 3), ProtectQuantaHook("setPluginEnabled")))
        except Exception as ex:
            e(f"[PluginEngine] protect quanta install failed: {ex}")
        try:
            activityClass = find_class("android.app.Activity").getClass()
            wrapperClass = find_class("android.content.ContextWrapper").getClass()
            self.hookRefs.append(gateHook(self.findMethodByCount(activityClass, "startActivity", 1), IntentGate()))
            self.hookRefs.append(gateHook(self.findMethodByCount(activityClass, "startActivity", 2), IntentGate()))
            self.hookRefs.append(gateHook(self.findMethodByCount(wrapperClass, "startActivity", 1), IntentGate()))
            runtimeClass = jclass("java.lang.Runtime").getClass()
            nativeMethod = self.findMethodByCount(runtimeClass, "loadLibrary0", 2)
            if nativeMethod is None:
                nativeMethod = self.findMethodByCount(runtimeClass, "loadLibrary0", 3)
            if nativeMethod is not None:
                self.hookRefs.append(gateHook(nativeMethod, NativeGate()))
            try:
                load0Method = self.findMethodByCount(runtimeClass, "load0", 2)
                if load0Method is not None:
                    self.hookRefs.append(gateHook(load0Method, NativeGate()))
            except Exception as ex:
                e(f"[PluginEngine] permission gate native hook failed: {ex}")
                pass
            i("[PluginEngine] intent/native gates installed")
        except Exception as ex:
            e(f"[PluginEngine] intent/native gate install failed: {ex}")
        try:
            if not getattr(self, "permPySinks", None):
                perms.installPythonSinks(guardCap)
                self.permPySinks = True
                i("[PluginEngine] python capability sinks installed")
        except Exception as ex:
            e(f"[PluginEngine] python sink install failed: {ex}")
        try:
            engineClass = find_class("com.exteragram.messenger.plugins.PythonPluginsEngine").getClass()
            loadMethod = self.findMethodByCount(engineClass, "loadPlugin", 4)
            self.hookRefs.append(gateHook(loadMethod, UpdateResetHook()))
            i("[PluginEngine] plugin update reset hook installed")
        except Exception as ex:
            e(f"[PluginEngine] update reset hook install failed: {ex}")
        try:
            cmClass = find_class("org.telegram.tgnet.ConnectionsManager").getClass()
            tlGate = TlGate()
            self.hookRefs.append(gateHook(self.findMethodByCount(cmClass, "sendRequest", 9), tlGate))
            self.hookRefs.append(gateHook(self.findMethodByCount(cmClass, "sendRequestSync", 8), tlGate))
            internalGate = TlGate(voidMethod=True)
            self.hookRefs.append(gateHook(self.findMethodByCount(cmClass, "sendRequestInternal", 10), internalGate))
            i("[PluginEngine] TL gate installed")
        except Exception as ex:
            e(f"[PluginEngine] TL gate install failed: {ex}")
        try:
            cmClass = find_class("org.telegram.tgnet.ConnectionsManager").getClass()
            nativeGate = TlGate(voidMethod=True)
            self.hookRefs.append(gateHook(self.findMethodByCount(cmClass, "native_sendRequest", 8), nativeGate))
            i("[PluginEngine] TL native gate installed")
        except Exception as ex:
            e(f"[PluginEngine] TL native gate install failed: {ex}")
        try:
            def sigClass(name):
                if name == "boolean":
                    return jclass("java.lang.Boolean").TYPE
                if name == "int":
                    return jclass("java.lang.Integer").TYPE
                cls = find_class(name)
                return cls.getClass() if cls is not None else None

            javaGates = [
                ("java.io.FileInputStream", None, ("java.io.File",), JavaGate(perms.FILES, "fileArg", ctor=True)),
                ("java.io.FileOutputStream", None, ("java.io.File", "boolean"), JavaGate(perms.FILES, "fileArg", ctor=True)),
                ("java.io.RandomAccessFile", None, ("java.io.File", "java.lang.String"), JavaGate(perms.FILES, "fileArg", ctor=True)),
                ("java.io.File", "list", (), JavaGate(perms.FILES, "fileThis")),
                ("java.io.File", "listFiles", (), JavaGate(perms.FILES, "fileThis")),
                ("java.net.Socket", "connect", ("java.net.SocketAddress",), JavaGate(perms.NETWORK, "socket connect")),
                ("java.net.Socket", "connect", ("java.net.SocketAddress", "int"), JavaGate(perms.NETWORK, "socket connect")),
                ("java.net.DatagramSocket", "send", ("java.net.DatagramPacket",), JavaGate(perms.NETWORK, "datagram send")),
                ("java.net.URL", "openConnection", (), JavaGate(perms.NETWORK, "url")),
                ("java.net.URL", "openConnection", ("java.net.Proxy",), JavaGate(perms.NETWORK, "url")),
                ("okhttp3.OkHttpClient", "newCall", ("okhttp3.Request",), JavaGate(perms.NETWORK, "okhttpArg")),
                ("okhttp3.internal.connection.RealCall", "execute", (), JavaGate(perms.NETWORK, "okhttpThis")),
                ("okhttp3.internal.connection.RealCall", "enqueue", ("okhttp3.Callback",), JavaGate(perms.NETWORK, "okhttpThis")),
            ]
            installed = 0
            for className, methodName, sigNames, gate in javaGates:
                try:
                    cls = find_class(className)
                    sig = tuple(sigClass(name) for name in sigNames)
                    if cls is None or None in sig:
                        continue
                    if methodName is None:
                        member = cls.getClass().getDeclaredConstructor(*sig)
                        member.setAccessible(True)
                    else:
                        member = self.declaredMethod(cls.getClass(), methodName, *sig)
                    if member is None:
                        continue
                    self.hookRefs.append(gateHook(member, gate))
                    installed += 1
                except Exception as ex:
                    e(f"[PluginEngine] java gate install failed for {className}.{methodName}: {ex}")
            i(f"[PluginEngine] java gates installed ({installed}/{len(javaGates)})")
        except Exception as ex:
            e(f"[PluginEngine] java gate install failed: {ex}")

    def enforcePermissionRevocation(self, pid):
        try:
            import quanta.permissions as perms
            if perms.HOOKS in (perms.effective(pid) or []):
                return
            from com.exteragram.messenger.plugins import PluginsController
            PluginsController.getInstance().removeHooksByPluginId(pid)
        except Exception as ex:
            e(f"[PluginEngine] permission revocation enforce failed: {ex}")

    def reloadPluginForPermissions(self, pid):
        try:
            from com.exteragram.messenger.plugins import PluginsController
            controller = PluginsController.getInstance()
            jp = controller.plugins.get(pid)
            if jp is None or not jp.isEnabled():
                return
            controller.setPluginEnabled(pid, False, None)
            controller.setPluginEnabled(pid, True, None)
        except Exception as ex:
            e(f"[PluginEngine] permission reload failed: {ex}")

    def fragmentCtx(self):
        fragment = get_last_fragment()
        if not fragment:
            return None
        return fragment.getParentActivity()

    def pluginCodeSignature(self, pid):
        try:
            import quanta.permissions as perms
            if pid == "quanta":
                from elyx import get_environment
                envAssets = get_environment().get("assets")
                if envAssets is None:
                    return None
                return perms.scan_signature(str(envAssets.dir_path.parent))
            import os
            from com.exteragram.messenger.plugins import PluginsController
            pluginsDir = PluginsController.getInstance().pluginsDir
            base = str(pluginsDir.getAbsolutePath()) if pluginsDir else None
            if not base:
                e(f"[PermissionGate] no plugins dir for {pid}; fingerprint unavailable")
                return None
            refDir = os.path.join(base, "ElyxPlugins", pid)
            if os.path.isdir(refDir):
                path = refDir
            else:
                pyFile = os.path.join(base, pid + ".py")
                if os.path.isfile(pyFile):
                    path = pyFile
                else:
                    e(f"[PermissionGate] no plugin file for {pid}; fingerprint unavailable")
                    return None
            return perms.scan_signature(str(path))
        except Exception:
            return None

    def resetIfCodeChanged(self, pid):
        import quanta.permissions as perms
        try:
            current = self.pluginCodeSignature(pid)
            if current is None:
                return
            stamped = perms.storedFingerprint(pid)
            if stamped is None:
                if perms.stored(pid) is not None:
                    perms.setFingerprint(pid, current)
                else:
                    if pid == "quanta":
                        perms.setLevel(pid, perms.TRUSTED)
                        perms.setGranted(pid, list(perms.REQUESTABLE))
                        perms.setFingerprint(pid, current)
                        self.syncPermissionMirrors(pid)
                        return
                    disableDefault = bool(settings.get(perms.DISABLE_BY_DEFAULT_KEY, False))
                    blockNativeDefault = bool(settings.get(perms.BLOCK_NATIVE_BY_DEFAULT_KEY, False))
                    if disableDefault:
                        perms.setLevel(pid, perms.ISOLATED)
                        perms.setGranted(pid, [])
                        perms.setFingerprint(pid, current)
                        self.syncPermissionMirrors(pid)
                        i(f"[PermissionGate] new plugin {pid} set to isolated (access disabled by default)")
                    else:
                        grants = [p for p in perms.REQUESTABLE if not (blockNativeDefault and p == perms.NATIVE)]
                        if any(p in perms.DANGEROUS for p in grants):
                            level = perms.TRUSTED
                        elif grants:
                            level = perms.GATED
                        else:
                            level = perms.ISOLATED
                        perms.setLevel(pid, level)
                        if grants:
                            perms.setGranted(pid, grants)
                        perms.setFingerprint(pid, current)
                        self.syncPermissionMirrors(pid)
                        i(f"[PermissionGate] new plugin {pid} set to level {level} (native {'blocked' if blockNativeDefault else 'allowed'} by default)")
                return
            if stamped == current:
                return
            perms.setFingerprint(pid, current)
            i(f"[PermissionGate] code changed for {pid}; grants kept")
        except Exception as ex:
            e(f"[PluginEngine] code-change check failed: {ex}")

    def stampPluginFingerprint(self, pid):
        import quanta.permissions as perms
        current = self.pluginCodeSignature(pid)
        if current is not None:
            perms.setFingerprint(pid, current)

    def syncPermissionMirrors(self, pid):
        try:
            import quanta.permissions as perms
            lvl = perms.getLevel(pid)
            st = set(perms.stored(pid) or [])
            for p in perms.REQUESTABLE:
                settings.set(f"perm_{pid}_{p}", p in st, reload_settings=False)
            settings.set(f"perm_level_{pid}", lvl, reload_settings=False)
        except Exception as ex:
            e(f"[PluginEngine] permission mirror sync failed: {ex}")

    def grantPermission(self, pid, perm):
        import quanta.permissions as perms
        perms.grant(pid, perm)
        need = perms.TRUSTED if perm in perms.DANGEROUS else perms.GATED
        if perms.getLevel(pid) < need:
            perms.setLevel(pid, need)
            settings.set(f"perm_level_{pid}", need)

    def setPluginBlocked(self, pid, blocked):
        import quanta.permissions as perms
        try:
            if blocked:
                perms.setLevel(pid, perms.ISOLATED)
                perms.setGranted(pid, [])
                self.syncPermissionMirrors(pid)
                self.enforcePermissionRevocation(pid)
            changed = False
            try:
                from com.exteragram.messenger.plugins import PluginsController
                PluginsController.getInstance().setPluginEnabled(pid, not blocked, self.toggleRefreshCallback())
                changed = True
            except Exception as ex2:
                e(f"[PluginEngine] {'block' if blocked else 'unblock'}: engine {'disable' if blocked else 'enable'} failed: {ex2}")
            if changed:
                BulletinHelper.show_success(getString("perm_blocked" if blocked else "perm_unblocked", "Plugin blocked" if blocked else "Plugin unblocked"))
            else:
                BulletinHelper.show_error(getString("perm_block_failed" if blocked else "perm_unblock_failed", "Could not disable the plugin" if blocked else "Could not enable the plugin"))
        except Exception as ex:
            e(f"[PluginEngine] {'block' if blocked else 'unblock'} plugin failed: {ex}")

    def centeredInfoItem(self, text):
        try:
            from android.widget import TextView
            from android.view import Gravity, ViewGroup
            from android.util import TypedValue
            from org.telegram.messenger import AndroidUtilities
            from org.telegram.ui.ActionBar import Theme
            from org.telegram.ui.Components import UItem
            from ui.settings import Custom
            WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
            MATCH = ViewGroup.LayoutParams.MATCH_PARENT
            ctx = self.fragmentCtx()
            if not ctx:
                return None
            view = TextView(ctx)
            view.setText(text)
            view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14)
            view.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText))
            view.setGravity(Gravity.CENTER)
            side = AndroidUtilities.dp(32)
            view.setPadding(side, AndroidUtilities.dp(10), side, AndroidUtilities.dp(6))
            view.setLayoutParams(ViewGroup.LayoutParams(MATCH, WRAP))
            item = UItem.asCustom(hash(f"perm_centered_{text[:16]}") & 0x7FFFFFFF, view)
            item.setTransparent(True)
            row = Custom(item=item, on_click=lambda v: None)
            row.skip_search = True
            return row
        except Exception as ex:
            e(f"[PluginEngine] centered info failed: {ex}")
            return None

    def permissionsIntroItem(self):
        try:
            ctx = self.fragmentCtx()
            if not ctx:
                return None
            return lottieIntroItem(ctx, "media_forbidden", "perm_intro")
        except Exception as ex:
            e(f"[PluginEngine] permissions intro failed: {ex}")
            return None

    def permissionsHeaderItem(self, pid, jp, name, statusText, loading=False):
        try:
            from android.widget import LinearLayout, TextView
            from android.view import Gravity, ViewGroup
            from android.util import TypedValue
            from org.telegram.messenger import AndroidUtilities
            from org.telegram.ui.ActionBar import Theme
            from org.telegram.ui.Components import UItem
            from ui.settings import Custom
            WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
            ctx = self.fragmentCtx()
            if not ctx:
                return None, None
            column = LinearLayout(ctx)
            column.setOrientation(LinearLayout.VERTICAL)
            column.setGravity(Gravity.CENTER_HORIZONTAL)
            column.setPadding(0, AndroidUtilities.dp(24), 0, AndroidUtilities.dp(20))
            iconView = self.pluginIconView(ctx, jp)
            if iconView is not None:
                column.addView(iconView, LinearLayout.LayoutParams(AndroidUtilities.dp(72), AndroidUtilities.dp(72)))
            nameView = TextView(ctx)
            nameView.setText(name)
            nameView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18)
            nameView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText))
            nameView.setGravity(Gravity.CENTER)
            try:
                medium = AndroidUtilities.getTypeface("fonts/rmedium.ttf")
                if medium:
                    nameView.setTypeface(medium)
            except Exception as ex:
                d(f"[PluginEngine] permissions header typeface failed: {ex}")
                pass
            nameLp = LinearLayout.LayoutParams(WRAP, WRAP)
            nameLp.topMargin = AndroidUtilities.dp(12)
            column.addView(nameView, nameLp)
            if loading:
                bar = self.skeletonBar()
                barLp = LinearLayout.LayoutParams(AndroidUtilities.dp(180), AndroidUtilities.dp(14))
                barLp.topMargin = AndroidUtilities.dp(4)
                column.addView(bar, barLp)
                statusView = None
            else:
                statusView = TextView(ctx)
                statusView.setText(statusText)
                statusView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14)
                statusView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText))
                statusView.setGravity(Gravity.CENTER)
                statusLp = LinearLayout.LayoutParams(WRAP, WRAP)
                statusLp.topMargin = AndroidUtilities.dp(4)
                column.addView(statusView, statusLp)
            item = UItem.asCustom(hash(f"perm_header_{pid}") & 0x7FFFFFFF, column)
            item.setTransparent(True)
            return Custom(item=item, on_click=lambda v: None), statusView
        except Exception as ex:
            e(f"[PluginEngine] permissions header failed: {ex}")
            return None, None

    def pluginPickerRow(self, pid, jp, name, levelText=None):
        try:
            from android.widget import LinearLayout, TextView
            from android.view import Gravity, ViewGroup
            from android.util import TypedValue
            from org.telegram.messenger import AndroidUtilities
            from org.telegram.ui.ActionBar import Theme
            from org.telegram.ui.Components import UItem
            from ui.settings import Custom
            WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
            ctx = self.fragmentCtx()
            if not ctx:
                return None
            row = LinearLayout(ctx)
            row.setOrientation(LinearLayout.HORIZONTAL)
            row.setGravity(Gravity.CENTER_VERTICAL)
            row.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(8), AndroidUtilities.dp(16), AndroidUtilities.dp(8))
            iconView = self.pluginIconView(ctx, jp)
            if iconView is not None:
                try:
                    iconView.setRoundRadius(AndroidUtilities.dp(9))
                except Exception:
                    pass
                size = AndroidUtilities.dp(40)
                iconLp = LinearLayout.LayoutParams(size, size)
                iconLp.rightMargin = AndroidUtilities.dp(16)
                row.addView(iconView, iconLp)
            nameView = TextView(ctx)
            nameView.setText(name)
            nameView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16)
            nameView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText))
            nameView.setGravity(Gravity.CENTER_VERTICAL)
            nameLp = LinearLayout.LayoutParams(0, WRAP, 1) if levelText else LinearLayout.LayoutParams(WRAP, WRAP)
            row.addView(nameView, nameLp)
            if levelText:
                levelView = TextView(ctx)
                levelView.setText(levelText)
                levelView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14)
                levelView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText))
                levelView.setGravity(Gravity.CENTER_VERTICAL)
                row.addView(levelView, LinearLayout.LayoutParams(WRAP, WRAP))
            item = UItem.asCustom(hash(f"perm_picker_{pid}") & 0x7FFFFFFF, row)
            custom = Custom(item=item, create_sub_fragment=(lambda _pid=pid: self.pluginPermissionsPage(_pid)))
            custom.skip_search_collect = True
            return custom
        except Exception as ex:
            e(f"[PluginEngine] permissions picker row failed: {ex}")
            return None

    def pluginPermissionsSettingsPage(self):
        import quanta.permissions as perms
        items = []
        for key, titleKey, title in (
            (perms.DISABLE_BY_DEFAULT_KEY, "perm_disable_by_default", "Disable access by default"),
            (perms.BLOCK_NATIVE_BY_DEFAULT_KEY, "perm_block_native_by_default", "Block native code by default"),
        ):
            items.append(self.switchRow(key, getString(titleKey, title), bool(settings.get(key, False)), lambda v, k=key: settings.set(k, bool(v), reload_settings=False), subtext=getString("perm_new_plugins_only", "Only applies to plugins you install from now on")))
        items.append(self.switchRow(perms.INSTALL_WARN_KEY, getString("perm_install_warn", "Warn before installing plugins"), bool(settings.get(perms.INSTALL_WARN_KEY, True)), lambda v: settings.set(perms.INSTALL_WARN_KEY, bool(v), reload_settings=False), subtext=getString("perm_install_warn_sub", "Show the permissions warning when the master switch is off")))
        return items

    def applyMasterEnabled(self, newVal):
        import quanta.permissions as perms
        settings.set(perms.MASTER_KEY, newVal, reload_settings=False)
        perms.setMasterEnabled(newVal)
        from quanta.pluginSearch import syncPermissionsSettingsGear
        syncPermissionsSettingsGear(self, enabled=newVal)
        self.forceReload()

    def pluginPermissionsPicker(self):
        self.disableRefreshAnimations()
        import quanta.permissions as perms
        from org.telegram.ui.Components import UItem
        from ui.settings import Custom
        enabled = bool(settings.get(perms.MASTER_KEY, False))
        masterItem = UItem.asRippleCheck(0, getString("perm_master_switch", "Enable Permissions"))
        masterItem.setChecked(enabled)

        def masterTap(view):
            newVal = not bool(settings.get(perms.MASTER_KEY, False))
            self.applyMasterEnabled(newVal)
            if newVal:
                try:
                    from onboarding import showPermissionsSheet
                    showPermissionsSheet()
                except Exception as ex:
                    e(f"[PluginEngine] permissions sheet failed: {ex}")

        items = [Custom(item=masterItem, on_click=masterTap)]
        if not enabled:
            return items
        intro = self.permissionsIntroItem()
        if intro is not None:
            items.append(intro)
        infoItem = self.centeredInfoItem(getString("perm_picker_info", "Choose a plugin to control what it can access"))
        if infoItem is not None:
            items.append(infoItem)
        else:
            items.append(Divider(text=getString("perm_picker_info", "Choose a plugin to control what it can access")))
        items.append(Divider())
        try:
            from com.exteragram.messenger.plugins import PluginsController
            plugins = PluginsController.getInstance().plugins
            ids = jclass("java.util.ArrayList")(plugins.keySet())
            entries = []
            for idx in range(ids.size()):
                pid = ids.get(idx)
                if pid == "quanta":
                    continue
                name = None
                enabled = False
                pObj = None
                try:
                    pObj = plugins.get(pid)
                    name = pObj.getName()
                    enabled = bool(pObj.isEnabled())
                except Exception as ex:
                    e(f"[PluginEngine] permissions picker plugin info failed: {ex}")
                    pass
                entries.append((pid, name, enabled, pObj))
            entries.sort(key=lambda entry: not entry[2])
            levelNames = permLevelNames()
            for pid, name, enabled, pObj in entries:
                row = self.pluginPickerRow(pid, pObj, name or pid, levelText=levelNames[perms.getLevel(pid)])
                if row is None:
                    row = Text(text=name or pid, subtext=levelNames[perms.getLevel(pid)], create_sub_fragment=(lambda _pid=pid: self.pluginPermissionsPage(_pid)))
                    row.skip_search_collect = True
                items.append(row)
        except Exception as ex:
            e(f"[PluginEngine] permissions picker failed: {ex}")
        return items

    def disableRefreshAnimations(self):
        try:
            from android_utils import run_on_ui_thread
            from client_utils import get_last_fragment
            fragment = get_last_fragment()
            if fragment is None:
                return
            try:
                listView = fragment.listView
            except Exception:
                try:
                    from hook_utils import get_private_field
                    listView = get_private_field(fragment, "listView")
                except Exception:
                    return
            if listView is None:
                return
            run_on_ui_thread(lambda: listView.setItemAnimator(None))
        except Exception as ex:
            e(f"[PluginEngine] disable refresh animations failed: {ex}")

    def refreshPermissionsPage(self):
        try:
            from android_utils import run_on_ui_thread
            run_on_ui_thread(self.forceReload)
        except Exception as ex:
            e(f"[PluginEngine] permissions page refresh failed: {ex}")

    def toggleRefreshCallback(self):
        engine = self
        def onToggleDone(result):
            try:
                engine.refreshPermissionsPage()
            except Exception as ex:
                e(f"[PluginEngine] toggle refresh failed: {ex}")

        return Callback(onToggleDone)

    def onScanDone(self, pid, sig, result):
        if result is not None:
            scanTries.pop((pid, sig), None)
        else:
            tries = scanTries.get((pid, sig), 0) + 1
            scanTries[(pid, sig)] = tries
            if tries >= MAX_SCAN_TRIES:
                e(f"[PluginEngine] plugin scan failed for {pid} after {MAX_SCAN_TRIES} attempts")
        self.refreshPermissionsPage()

    def scanSkeletonItem(self):
        from org.telegram.ui.Components import FlickerLoadingView
        from org.telegram.ui.Components import UItem
        from ui.settings import Custom
        skeleton = FlickerLoadingView(self.fragmentCtx())
        skeleton.setIsSingleCell(True)
        skeleton.setItemsCount(5)
        skeleton.setIgnoreHeightCheck(True)
        skeleton.setViewType(FlickerLoadingView.CHECKBOX_TYPE)
        skeletonItem = UItem.asCustom(hash("perm_scan_skeleton") & 0x7FFFFFFF, skeleton)
        skeletonItem.setTransparent(True)
        skeletonRow = Custom(item=skeletonItem, on_click=lambda v: None)
        skeletonRow.skip_search = True
        return skeletonRow

    def skeletonBar(self):
        from org.telegram.ui.Components import FlickerLoadingView
        bar = FlickerLoadingView(self.fragmentCtx())
        bar.setItemsCount(1)
        bar.setViewType(FlickerLoadingView.STAR_GIFT)
        return bar

    def pluginPermissionsPage(self, pid):
        self.disableRefreshAnimations()
        import quanta.permissions as perms
        self.resetIfCodeChanged(pid)
        name = None
        jp = None
        try:
            from com.exteragram.messenger.plugins import PluginsController
            jp = PluginsController.getInstance().plugins.get(pid)
            if jp:
                name = jp.getName()
        except Exception as ex:
            e(f"[PluginEngine] permissions page plugin info failed: {ex}")
            pass
        storedSet = set(perms.stored(pid) or [])
        self.syncPermissionMirrors(pid)
        levelNames = permLevelNames()
        rows = None
        try:
            from com.exteragram.messenger.plugins import PluginsController
            pluginPath = PluginsController.getInstance().getPluginPath(pid)
            if pluginPath:
                scanSig = perms.scanSignature(str(pluginPath))
                rows = perms.cachedRows(pid, str(pluginPath))
                if rows is None and scanTries.get((pid, scanSig), 0) < MAX_SCAN_TRIES:
                    perms.prefetchNeeds(pid, str(pluginPath), onDone=lambda result: self.onScanDone(pid, scanSig, result), plugin=self)
        except Exception as ex:
            e(f"[PluginEngine] plugin scan failed for {pid}: {ex}")
            rows = None
        switchRows = [row for row in rows if perms.engineStatementPerms.get(row[0])] if rows is not None else None
        summaryText = None
        if switchRows:
            foundPerms = {perms.engineStatementPerms[row[0]] for row in switchRows}
            parts = [getString(f"perm_can_{perm.replace('.', '_')}", phrase) for perm, phrase in permSummaryPhrases.items() if perm in foundPerms]
            if parts:
                summaryText = getString("perm_summary", "Can {actions}").format(actions=", ".join(parts))

        def statusTextNow():
            liveLevel = perms.getLevel(pid)
            liveStored = set(perms.stored(pid) or [])
            if rows is not None:
                mapped = [row for row in rows if row[0] in perms.engineStatementPerms]
                totalNow = len(mapped)
                grantedNow = len([row for row in mapped if perms.engineStatementPerms[row[0]] in liveStored])
            else:
                totalNow = len(perms.REQUESTABLE)
                grantedNow = len([p for p in perms.REQUESTABLE if p in liveStored])
            if totalNow:
                return getString("perm_status_line", "{level} · {count} of {total} permissions").format(level=levelNames[liveLevel], count=grantedNow, total=totalNow)
            return levelNames[liveLevel]
        statusText = statusTextNow()
        loading = rows is None
        items = []
        headerItem, statusView = self.permissionsHeaderItem(pid, jp, name or pid, statusText, loading=loading)
        if headerItem is not None:
            items.append(headerItem)
        else:
            items.append(Header(text=name or pid))
            items.append(Divider(text=statusText))
        if summaryText:
            summaryItem = self.centeredInfoItem(summaryText)
            if summaryItem is not None:
                items.append(summaryItem)
        switchCells = {}

        def refreshStatus():
            try:
                if statusView is not None:
                    statusView.setText(statusTextNow())
            except Exception as ex:
                e(f"[PluginEngine] permission header refresh failed: {ex}")

        def onLevel(v, _pid=pid):
            try:
                idx = int(v) if v is not None else 0
                perms.setLevel(_pid, idx)
                if idx == perms.TRUSTED:
                    perms.setGranted(_pid, list(perms.REQUESTABLE))
                elif idx == perms.ISOLATED:
                    perms.setGranted(_pid, [])
                newStored = set(perms.stored(_pid) or [])
                for p in perms.REQUESTABLE:
                    settings.set(f"perm_{_pid}_{p}", p in newStored, reload_settings=False)
                settings.set(f"perm_level_{_pid}", idx)
                self.stampPluginFingerprint(_pid)
                self.enforcePermissionRevocation(_pid)
                self.reloadPluginForPermissions(_pid)
                for cellPerm, cell in switchCells.items():
                    try:
                        cell.setChecked(cellPerm in newStored)
                    except Exception:
                        pass
                refreshStatus()
            except Exception as ex:
                e(f"[PluginEngine] permission level change failed: {ex}")

        isCustomizing = pid in customizeOpenPids

        def toggleCustomize(v=None, _pid=pid):
            try:
                if _pid in customizeOpenPids:
                    customizeOpenPids.discard(_pid)
                else:
                    customizeOpenPids.add(_pid)
                self.refreshPermissionsPage()
            except Exception as ex:
                e(f"[PluginEngine] customize toggle failed: {ex}")

        def openLevelSheet(v=None, _pid=pid, _jp=jp, _name=name):
            try:
                from onboarding import showLevelSheet
                level = perms.getLevel(_pid)
                checked = 0 if level == perms.TRUSTED else 1 if level == perms.ISOLATED else -1
                pack = None
                idx = None
                try:
                    icon = _jp.getIcon() if _jp is not None else None
                    if icon:
                        pack, sep, idxText = str(icon).rpartition("/")
                        idx = int(idxText.strip()) if sep and pack else None
                        if idx is None:
                            pack = None
                except Exception:
                    pack = None
                    idx = None
                def onPick(choice):
                    if choice == "trust" and level != perms.TRUSTED:
                        onLevel(perms.TRUSTED)
                        self.refreshPermissionsPage()
                    elif choice == "isolate" and level != perms.ISOLATED:
                        onLevel(perms.ISOLATED)
                        self.refreshPermissionsPage()
                showLevelSheet(pack, idx, _name or _pid, checked, onPick)
            except Exception as ex:
                e(f"[PluginEngine] level sheet failed: {ex}")

        items.append(Text(text=getString("perm_grant_access", "Grant access"), subtext=levelNames[perms.getLevel(pid)], on_click=openLevelSheet))

        def allowBlocked(perm, v=None, _pid=pid):
            try:
                if perm == "full":
                    onLevel(perms.TRUSTED)
                else:
                    self.grantPermission(_pid, perm)
                    self.stampPluginFingerprint(_pid)
                    self.reloadPluginForPermissions(_pid)
                perms.clearBlocked(_pid, perm)
                self.refreshPermissionsPage()
            except Exception as ex:
                e(f"[PluginEngine] allow blocked failed: {ex}")

        visibleBlocked = []
        for perm, count, _ts in perms.blockedRecords(pid):
            if perm == "full":
                if perms.getLevel(pid) != perms.TRUSTED:
                    visibleBlocked.append((perm, count))
            elif not perms.checkPermission(pid, perm):
                visibleBlocked.append((perm, count))
        if visibleBlocked:
            items.append(Header(text=getString("perm_recently_blocked", "Recently blocked")))
            for perm, count in visibleBlocked:
                items.append(Text(text=getString("perm_allow", "Allow {perm}").format(perm=permDisplayLabel(perm)), subtext=getString("perm_blocked_times", "Blocked {count} times").format(count=count), on_click=lambda v, _perm=perm: allowBlocked(_perm)))
        items.append(Text(text=getString("perm_customize", "Customize permissions"), subtext=getString("perm_customize_hide", "Hide permissions") if isCustomizing else getString("perm_customize_show", "Show individual permissions"), on_click=toggleCustomize))

        def makeSwitch(permKey, title, info, last):
            key = f"perm_{pid}_{permKey}"
            try:
                from android_utils import OnClickListener
                from org.telegram.ui.Cells import TextCheckCell
                from org.telegram.ui.Components import UItem
                from ui.settings import Custom
                ctx = self.fragmentCtx()
                cell = TextCheckCell(ctx)
                if info:
                    cell.setTextAndValueAndCheck(title, info, permKey in storedSet, False, not last)
                else:
                    cell.setTextAndCheck(title, permKey in storedSet, not last)
                switchCells[permKey] = cell

                def onSwitchTap(v=None, _perm=permKey, _key=key, _cell=cell):
                    try:
                        newVal = _perm not in set(perms.stored(pid) or [])
                        settings.set(_key, newVal, reload_settings=False)
                        if newVal:
                            self.grantPermission(pid, _perm)
                        else:
                            perms.revoke(pid, _perm)
                            self.enforcePermissionRevocation(pid)
                        self.stampPluginFingerprint(pid)
                        self.reloadPluginForPermissions(pid)
                        _cell.setChecked(_perm in set(perms.stored(pid) or []))
                        refreshStatus()
                    except Exception as ex:
                        e(f"[PluginEngine] permission toggle failed: {ex}")

                cell.setOnClickListener(OnClickListener(onSwitchTap))
                item = UItem.asCustom(hash(f"perm_switch_{pid}_{permKey}") & 0x7FFFFFFF, cell)
                row = Custom(item=item, on_click=lambda v: None)
                row.skip_search = True
                return row
            except Exception as ex:
                e(f"[PluginEngine] permission switch failed: {ex}")
                return None

        if isCustomizing:
            if switchRows is not None:
                for severity in (3, 2, 1, 0):
                    group = [row for row in switchRows if row[1] == severity]
                    if not group:
                        continue
                    items.append(Header(text=analyzerGroupTitle(severity)))
                    for pos, (stmtId, _sev, title, info) in enumerate(group):
                        perm = perms.engineStatementPerms.get(stmtId)
                        if perm:
                            row = makeSwitch(perm, title, info, pos == len(group) - 1)
                            if row is not None:
                                items.append(row)
                if not switchRows:
                    items.append(Divider(text=getString("perm_none_needed", "This plugin doesn't need any permissions")))
                items.append(Divider(text=analyzerLimitations()))
            else:
                items.append(self.scanSkeletonItem())

        if jp is not None and not jp.isEnabled():
            items.append(Text(text=getString("perm_unblock_plugin", "Unblock plugin"), red=True, on_click=lambda v: self.setPluginBlocked(pid, False)))
        else:
            items.append(Text(text=getString("perm_block_plugin", "Block plugin"), red=True, on_click=lambda v: self.setPluginBlocked(pid, True)))
        return items
