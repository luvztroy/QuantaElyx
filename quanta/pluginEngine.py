import json
import time

from core import const
from core.javaClient import call, initClass, teardownCall, type as javaType
from core.qlog import d, i, e
from quanta.clientApis import ClientApis
from quanta.clientFileIntentApis import ClientFileIntentApis

lazyMixins = (
    ("quanta.pluginPerms", "PermHooks"),
    ("quanta.settings", "AppSettings"),
)


lazyMethods = tuple(frozenset(group.split()) for group in (
    "applyMasterEnabled callerPidFrom clearTransientPermState gateAttributedPid guardCap masterSync maybeGrandfatherPermissions maybeRegrantIsolated permPageCall teardownPermissionGate",
    "checkUpdates forceReload onMarqueeRowsChanged onRestartClicked onRestartToggleChanged onShowLogsChanged previewVibration resetWithUndo teardownRestartItem vibrationChanged",
))


teardownOnly = frozenset(("teardownRestartItem", "clearTransientPermState", "teardownPermissionGate"))
engineGeneration = 0
mixinClasses = {}


def loadMixin(moduleName, className):
    cls = mixinClasses.get(moduleName)
    if cls is None:
        from elyx import import_module
        cls = getattr(import_module(moduleName), className)
        mixinClasses[moduleName] = cls
    return cls


class PluginEngine(ClientApis, ClientFileIntentApis):

    def __getattr__(self, name):
        if name.startswith("__"):
            raise AttributeError(name)
        for (moduleName, className), methods in zip(lazyMixins, lazyMethods):
            if name not in methods:
                continue
            loaded = self.__dict__.setdefault("loadedMixins", set())
            if name in teardownOnly and moduleName not in loaded:
                return lambda: None
            cls = loadMixin(moduleName, className)
            loaded.add(moduleName)
            attr = cls.__dict__.get(name)
            if attr is not None:
                bound = attr.__get__(self, type(self)) if hasattr(attr, "__get__") else attr
                self.__dict__[name] = bound
                return bound
        raise AttributeError(name)

    def engineCall(self, name, sig, *args):
        try:
            if name == "stop":
                return teardownCall("com.quanta.core.QuantaEngine", name, sig, *args)
            return call(initClass("com.quanta.core.QuantaEngine"), name, sig, *args)
        except Exception as ex:
            e(f"[engine] {name} failed: {ex}")
            return None

    def engineStart(self):
        import store as settings
        try:
            snapshot = json.dumps(settings.cachedSettings(), default=str)
        except Exception:
            snapshot = "{}"
        self.engineCall("start", ("java.lang.String",), snapshot)


    def sequenceCall(self, name, sig, *args):
        return call(initClass("com.quanta.core.QuantaEngineSequence"), name, sig, *args)

    def setAttr(self, name, value):
        setattr(self, str(name), value)

    def bindConfigChanged(self):
        self.configChangedCallback = lambda: self.sequenceCall(
            "configChanged", ())

    def initEngineState(self):
        global engineGeneration
        self.teardownClientApis()
        engineGeneration += 1
        self.engineGen = engineGeneration
        self.lifecycleGeneration = const.lifecycleGeneration
        i(f"[PluginEngine] engine generation start gen={self.engineGen}")
        i("[PluginEngine] mixin preload skipped, lazy load on first use")
        for ref in list(getattr(self, "hookRefs", []) or []):
            if ref:
                try:
                    self.unhook_method(ref)
                except Exception:
                    pass
        self.hookRefs = []
        self.restartMenuItem = None
        self.restartItemAdded = False
        self.restHooksGen = None
        self.gateInstalledMaster = None
        self.pillsSettingsMethod = None
        self.pillsCountsMethod = None
        self.pillsClearMethod = None
        self.javaHookMethods = {}
        if getattr(self, "permPySinks", None):
            try:
                from quanta import permissions as perms
                perms.uninstallPythonSinks()
            except Exception as ex:
                d(f"[PluginEngine] python sink reset failed: {ex}")
            self.permPySinks = False
        try:
            self.sequenceCall("reset", ())
        except Exception as ex:
            d(f"[PluginEngine] sequence reset failed: {ex}")

        d("[PluginEngine] state initialized")

    def setupEngine(self):
        self.quantaLoadedAt = time.time()
        from core.sheets import iconFields
        token = self.sequenceCall(
            "setup",
            ("java.lang.String", "java.lang.String"),
            getattr(const, "buildChannel", "dev"),
            json.dumps(iconFields()))
        if token is not None and int(token) >= 0:
            self.dexReadyToken = int(token)


    def registerInstallHook(self):
        try:
            from hook_utils import find_class
            cls = find_class("com.exteragram.messenger.plugins.PluginsController")
            fragmentCls = find_class("org.telegram.ui.ActionBar.BaseFragment").getClass()
            paramsCls = find_class(
                "com.exteragram.messenger.plugins.ui.components.InstallPluginBottomSheet$PluginInstallParams").getClass()
            messageCls = find_class("org.telegram.messenger.MessageObject").getClass()
            method = cls.getClass().getDeclaredMethod(
                "showInstallDialog", fragmentCls, paramsCls, messageCls)
            method.setAccessible(True)

            def before(param):
                try:
                    fragment = param.args[0]
                    params = param.args[1]
                    if params is None:
                        return
                    path = str(params.getFilePath() or "")
                    if not path:
                        return

                    messageObject = param.args[2] if len(param.args) > 2 else None

                    def reinvoke():
                        method.invoke(param.thisObject, fragment, params, messageObject)

                    from core.branchChannel import handleInstall
                    if handleInstall(path, reinvoke):
                        param.setResult(None)
                except Exception as ex:
                    e(f"[branch] install intercept failed: {ex}")
                    try:
                        from android_utils import log
                        log(f"[branch] install intercept failed: {ex}")
                    except Exception:
                        pass

            ref = self.hook_method(method, before=before)
            if ref:
                self.hookRefs.append(ref)
                i("[branch] install intercept registered")
        except Exception as ex:
            e(f"[branch] install intercept register failed: {ex}")

    def dexBootstrap(self):
        if getattr(self, "closed", False) or not const.lifecycleCurrent(
                getattr(self, "lifecycleGeneration", -1)):
            i("[PluginEngine] dex bootstrap stale skipped")
            return
        try:
            from core.sheets import ensureDexWithSheet
            ensureDexWithSheet()
        except Exception as ex:
            e(f"[PluginEngine] dex bootstrap failed: {ex}")

    def deferredHookInstall(self, gen):
        if getattr(self, "closed", False) or int(gen) != getattr(self, "engineGen", -1):
            i(f"[PluginEngine] deferred hooks stale skipped gen={gen} "
              f"current={getattr(self, 'engineGen', None)}")
            return
        self.sequenceCall("deferredHookInstall", ("int",), int(gen))

    def resolveClass(self, className):
        cached = self.classCache.get(className)
        if cached is not None:
            return cached
        from hook_utils import find_class
        cls = find_class(className)
        if cls is not None:
            self.classCache[className] = cls
        return cls

    def appLoader(self):
        dexVersion = const.dex
        if getattr(self, "cachedAppLoader", None) is None or getattr(self, "cachedAppLoaderDex", None) != dexVersion:
            ChatActivityClass = self.resolveClass("org.telegram.ui.ChatActivity")
            self.cachedAppLoader = ChatActivityClass.getClass().getClassLoader() if ChatActivityClass else None
            self.cachedAppLoaderDex = dexVersion
            self.dexClasses = {}
            self.hookSetupMethods = {}
            self.javaHookMethods = {}
        return self.cachedAppLoader

    def dexClass(self, dex, fqcn):
        from core.dexloader import loadClass
        loader = self.appLoader()
        if loader is None:
            return None
        cache = getattr(self, "dexClasses", None)
        if cache is None:
            cache = self.dexClasses = {}
        key = (dex, fqcn)
        cls = cache.get(key)
        if cls is not None:
            return cls
        try:
            cls = loadClass(dex, fqcn, loader)
        except Exception as ex:
            if "dex not ready" not in str(ex):
                raise
            i(f"[PluginEngine] dex class deferred {dex} {fqcn}: {ex}")
            return None
        if cls is not None:
            cache[key] = cls
        return cls

    def hookSetupMethod(self, methodName):
        cache = getattr(self, "hookSetupMethods", None)
        if cache is None:
            cache = self.hookSetupMethods = {}
        method = cache.get(methodName)
        if method is not None:
            return method
        cls = self.dexClass("hooks.dex", "com.quanta.hooks.QuantaHookSetup")
        if cls is None:
            return None
        if methodName == "applyAll":
            method = cls.getMethod(methodName, javaType("java.lang.String"), javaType("java.lang.String"))
        elif methodName in ("applyForKey", "applyToggle"):
            method = cls.getMethod(methodName, javaType("java.lang.String"))
        else:
            method = cls.getMethod(methodName)
        cache[methodName] = method
        return method

    def javaHookRegister(self, methodName):
        try:
            cache = getattr(self, "javaHookMethods", None)
            if cache is None:
                cache = self.javaHookMethods = {}
            method = cache.get(methodName)
            if method is None:
                cls = self.dexClass("hooks.dex", "com.quanta.hooks.QuantaJavaHooks")
                if cls is None:
                    return False
                method = cache[methodName] = cls.getMethod(methodName)
            return bool(method.invoke(None))
        except Exception as ex:
            e(f"[java_hooks] register {methodName} failed: {ex}")
            return False

    def gated(self, key, default=False):
        import store as settings
        return settings.getPrefBool(key, default)

    def mixinMethod(self, moduleName, className, name):
        cls = loadMixin(moduleName, className)
        self.__dict__.setdefault("loadedMixins", set()).add(moduleName)
        return getattr(cls, name)

    def installPermissionGate(self):
        master = self.gated("plugin_permissions_enabled", False)
        if getattr(self, "gateInstalledMaster", None) == master \
                and bool(getattr(self, "permPySinks", False)) == master:
            i(f"[PluginEngine] permission gate duplicate skipped master={master}")
            return
        self.mixinMethod("quanta.pluginPerms", "PermHooks",
                         "installPermissionGate")(self)

    def updateRestartItem(self):
        if not getattr(self, "restartItemAdded", False) \
                and not self.gated("show_restart_menu", False):
            i("[PluginEngine] restart item skipped, disabled and not added")
            return
        self.mixinMethod("quanta.settings", "AppSettings",
                         "updateRestartItem")(self)

    def applyHooks(self):
        self.sequenceCall("applyHooks", ())

    def applyHooksOnce(self):
        try:
            self.syncClientApis("applyHooks")
            from core.dexloader import isReady
            if not isReady(const.dex):
                return
            import store as settings
            key = settings.takeLastChangedKey()
            if key:
                try:
                    method = self.hookSetupMethod("applyForKey")
                    if method is not None and bool(method.invoke(None, str(key))):
                        return
                except Exception as ex:
                    e(f"[hook_setup] applyForKey failed: {ex}")
            from tweaks.nativeSettings import quantaIconBase64, quantaChevronBase64
            method = self.hookSetupMethod("applyAll")
            if method is not None:
                method.invoke(None, quantaIconBase64(), quantaChevronBase64())
                self.applyRestHooks()
        except Exception as ex:
            e(f"[hook_setup] applyHooks failed: {ex}")

    def applyRestHooks(self):
        self.sequenceCall("applyRest", ())

    def applyRestNow(self):
        method = self.hookSetupMethod("applyRest")
        if method is not None:
            method.invoke(None)

    def applyNativeToggle(self, key):
        try:
            method = self.hookSetupMethod("applyToggle")
            if method is not None:
                method.invoke(None, str(key))
        except Exception as ex:
            e(f"[hook_setup] applyNativeToggle failed: {ex}")

    def pillMethod(self, name):
        cache = getattr(self, "dexClasses", {}) or {}
        cls = cache.get(("plugins.dex", "com.quanta.others.plugins.QuantaPills"))
        if cls is None:
            cls = self.dexClass("plugins.dex", "com.quanta.others.plugins.QuantaPills")
        return cls.getMethod(name) if cls is not None else None

    def onPillSettingsChanged(self, key):
        try:
            i(f"[PluginEngine] pill settings changed key={key}")
            if getattr(self, "pillsSettingsMethod", None) is None:
                self.pillsSettingsMethod = self.pillMethod("settingsChanged")
                if self.pillsSettingsMethod is not None:
                    self.pillsCountsMethod = self.pillMethod("countsChanged")
            method = self.pillsCountsMethod if key == "pill_show_counts" else self.pillsSettingsMethod
            if method is None:
                i("[PluginEngine] pill settings apply deferred: QuantaPills unavailable")
                return
            method.invoke(None)
            i("[PluginEngine] pill settings applied")
        except Exception as ex:
            e(f"[PluginEngine] pill settings apply failed: {ex}")

    def clearPillViews(self):
        try:
            if getattr(self, "pillsClearMethod", None) is None:
                self.pillsClearMethod = self.pillMethod("clear")
            if self.pillsClearMethod is not None:
                self.pillsClearMethod.invoke(None)
                i("[PluginEngine] pill views cleared")
        except Exception as ex:
            e(f"[PluginEngine] clear pill views failed: {ex}")

    def teardownEngine(self):
        i("[PluginEngine] tearing down")
        self.teardownClientApis()
        try:
            cache = getattr(self, "hookSetupMethods", {}) or {}
            method = cache.get("teardown")
            if method is None and ("hooks.dex", "com.quanta.hooks.QuantaHookSetup") in (getattr(self, "dexClasses", {}) or {}):
                method = self.hookSetupMethod("teardown")
            if method is not None:
                method.invoke(None)
        except Exception as ex:
            e(f"[PluginEngine] hook teardown failed: {ex}")
        self.engineCall("stop", ())
        global engineGeneration
        engineGeneration += 1
        self.engineGen = engineGeneration
        i(f"[PluginEngine] engine generation teardown gen={self.engineGen}")
        try:
            from core.dexloader import cancelDexReady
            cancelDexReady(getattr(self, "dexReadyToken", None))
        except Exception:
            pass
        try:
            from quanta import permissions as perms
            perms.clearTransientState()
            from core import dexloader as dl
            dl.clearCaches()
            perms.uninstallPythonSinks()
        except Exception:
            pass
        self.clearPillViews()
        self.teardownPermissionGate()
        self.clearTransientPermState()
        refs = list(getattr(self, "hookRefs", []) or [])
        i(f"[PluginEngine] teardown unhooking {len(refs)} hook refs")
        for ref in refs:
            if ref:
                try:
                    self.unhook_method(ref)
                except Exception as ex:
                    e(f"[PluginEngine] teardown unhook failed: {ex}")
        self.hookRefs = []
        i("[PluginEngine] teardown complete")

