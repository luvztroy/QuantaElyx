import weakref
from hook_utils import find_class, get_private_field
from java import jclass
from client_utils import get_last_fragment
from core.qlog import e


class RecentChatHooks:
    def addRecentDialog(self, account, dialogId):
        try:
            rc = self.recentChatsClass()
            if rc:
                ctx = None
                try:
                    frag = get_last_fragment()
                    ctx = frag.getParentActivity() if frag else None
                except Exception as ex:
                    e(f"[hook_setup] HookSetup.addRecentDialog failed: {ex}")
                    pass
                if ctx is None:
                    try:
                        from org.telegram.messenger import ApplicationLoader
                        ctx = ApplicationLoader.applicationContext
                    except Exception as ex:
                        e(f"[hook_setup] HookSetup.addRecentDialog failed: {ex}")
                        pass
                if ctx:
                    Integer = jclass("java.lang.Integer")
                    Long = jclass("java.lang.Long")
                    m = rc.getMethod("addDialog", jclass("android.content.Context"), Integer.TYPE, Long.TYPE)
                    m.invoke(None, ctx, Integer(int(account)), Long(int(dialogId)))
        except Exception as ex:
            e(f"recent_chats: add_dialog failed: {ex}")

    def addRecentMenuItem(self, options):
        try:
            rc = self.recentChatsClass()
            if not rc:
                return
            fragment = get_private_field(options, "fragment")
            if not fragment:
                return
            m = rc.getMethod("injectMenuItem", jclass("java.lang.Object"), jclass("java.lang.Object"))
            m.invoke(None, options, fragment)
        except Exception as ex:
            e(f"recent_chats: inject menu item failed: {ex}")

    def hookRecentChats(self):
        try:
            plugin = self

            def applyLongPress(activity):
                try:
                    rc = plugin.recentChatsClass()
                    if rc:
                        m = rc.getMethod("installLongPress", jclass("java.lang.Object"))
                        m.invoke(None, activity)
                        return True
                    return False
                except Exception:
                    return False

            try:
                frag = get_last_fragment()
                if frag:
                    MainTabsActivityClass = find_class("org.telegram.ui.MainTabsActivity")
                    la = frag.getParentActivity() if MainTabsActivityClass else None
                    pl = la.getActionBarLayout() if la and hasattr(la, 'getActionBarLayout') else None
                    frags = pl.getFragmentStack() if pl else None
                    if frags:
                        for i in range(frags.size()):
                            f = frags.get(i)
                            if MainTabsActivityClass.getClass().isInstance(f):
                                applyLongPress(f)
                                break
            except Exception as ex:
                e(f"[hook_setup] HookSetup.hookRecentChats: class lookup failed: {ex}")
                pass

            if not self._hookGuard("hookRecentChatsPopupLongclickRef"):
                class MainTabsViewHook:
                    def __init__(self, plugin):
                        self.pluginRef = weakref.ref(plugin)

                    def after_hooked_method(self, param):
                        try:
                            plugin = self.pluginRef()
                            if not plugin or not plugin.gated("recent_chats_fragment", False):
                                return
                            activity = param.thisObject
                            if not activity:
                                return
                            applyLongPress(activity)
                        except Exception as ex:
                            e(f"[hook_setup] HookSetup.MainTabsViewHook.hookRecentChats.after_hooked_method: settings read failed: {ex}")
                            pass

                self.hookByName("org.telegram.ui.MainTabsActivity", "createView", MainTabsViewHook(self), "hookRecentChatsPopupLongclickRef", argCount=1)

            if not self._hookGuard("hookRecentChatsMenuInjectRef"):
                try:
                    class RecentMenuHook:
                        def __init__(self, plugin):
                            self.pluginRef = weakref.ref(plugin)

                        def before_hooked_method(self, param):
                            try:
                                plugin = self.pluginRef()
                                if not plugin or not plugin.gated("recent_chats_fragment", False):
                                    return
                                options = param.thisObject
                                if not options:
                                    return
                                plugin.addRecentMenuItem(options)
                            except Exception as ex:
                                e(f"[hook_setup] HookSetup.RecentMenuHook.hookRecentChats.before_hooked_method: settings read failed: {ex}")
                                pass

                    self.hookByName("org.telegram.ui.Components.ItemOptions", "show", RecentMenuHook(self), "hookRecentChatsMenuInjectRef", argCount=0)
                except Exception as ex:
                    e(f"[hook_setup] HookSetup.hookRecentChats: hook install failed: {ex}")
                    pass

            if not self._hookGuard("hookRecentChatsFragmentActivityResumeRefs"):
                self.hookRecentChatsFragmentActivityResumeRefs = []

                def hookResume(className, getter):
                    try:
                        C = find_class(className)
                        if not C:
                            return
                        m = self.findMethodByCount(C.getClass(), "onResume", 0)
                        if m is None:
                            return

                        class RecentResumeHook:
                            def __init__(self, plugin):
                                self.pluginRef = weakref.ref(plugin)
                                self.getter = getter

                            def after_hooked_method(self, param):
                                try:
                                    plugin = self.pluginRef()
                                    if not plugin or not plugin.gated("recent_chats_fragment", False):
                                        return
                                    obj = param.thisObject
                                    if not obj:
                                        return
                                    plugin.addRecentDialog(obj.getCurrentAccount(), self.getter(obj))
                                except Exception as ex:
                                    e(f"[hook_setup] HookSetup.RecentResumeHook.hookRecentChats.hookResume.after_hooked_method: settings read failed: {ex}")
                                    pass

                        self.hookRecentChatsFragmentActivityResumeRefs.append(self.trackHook(self.hook_method(m, RecentResumeHook(self))))
                    except Exception as ex:
                        e(f"[hook_setup] HookSetup.hookRecentChats.hookResume: hook install failed: {ex}")
                        pass

                hookResume("org.telegram.ui.ChatActivity", lambda a: a.getDialogId())
                hookResume("org.telegram.ui.ProfileActivity", lambda a: a.getDialogId())
                hookResume("org.telegram.ui.TopicsFragment", lambda a: a.getDialogId())

        except Exception as ex:
            e(f"[hook_setup] HookSetup.hookRecentChats: hook install failed: {ex}")
            pass
