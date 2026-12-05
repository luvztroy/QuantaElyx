import time

from android_utils import run_on_ui_thread
from java import jclass
from core.lru import SyncLRU

from core.qlog import d, i, e
from quanta.pluginCloud import CloudHooks
from quanta.pluginDebug import DebugHooks
from quanta.pluginPerms import PermHooks
from quanta.pluginPills import PillHooks
from quanta.pluginSearch import SearchHooks


class PluginEngine(CloudHooks, DebugHooks, PermHooks, PillHooks, SearchHooks):

    def initEngineState(self):
        self.hookRefs = []
        self.restartMenuItem = None
        self.currentFilter = 0
        self.filterPills = []
        self.pillsContainer = None
        self.pillsLayout = None
        self.editPill = None
        self.plusPill = None
        self.editText = None
        self.resetHalf = None
        self.pillReorderMode = False
        self.pillDragState = None
        self.storedContext = None
        self.storedActivity = None

        self.allItemsCache = SyncLRU(128)
        self.searchHistoryCache = SyncLRU(256)
        self.settingsSearchCreateHook = None
        self.settingsSearchFillHook = None
        d("[PluginEngine] state initialized")

    def setupEngine(self):
        self.quantaLoadedAt = time.time()
        i("[PluginEngine] setting up")
        self.setupPluginSearch()
        self.setupSettingsSearch()
        self.maybeGrandfatherPermissions()
        self.maybeRegrantIsolated()
        self.installPermissionGate()
        self.maybeCloudAutoSync()
        try:
            from tweaks.settingsFilter import installSettingsFilter
            installSettingsFilter(self)
        except Exception as ex:
            e(f"[PluginEngine] settings filter install failed: {ex}")
        try:
            import threading
            threading.Thread(target=self.dexBootstrap, daemon=True).start()
            threading.Thread(target=self.deferredHookInstall, daemon=True).start()
            from core.flags import setChangeCallback, start

            def flagsChanged():
                if getattr(self, "closed", False):
                    return
                try:
                    from core.const import dex
                    from core.dexstore import isReady
                    if isReady(dex):
                        self.applyHooks()
                except Exception:
                    pass
                try:
                    from core.flags import firstFetchChanged, killedChanged
                    if killedChanged() or firstFetchChanged():
                        from com.exteragram.messenger.plugins import PluginsController
                        PluginsController.getInstance().loadPluginSettings("quanta")
                except Exception:
                    pass
                try:
                    from core.flags import pendingTargetedUpdate
                    if pendingTargetedUpdate():
                        from quanta.updater import maybeShowTargetedUpdate
                        run_on_ui_thread(lambda: maybeShowTargetedUpdate(self))
                except Exception:
                    pass
                try:
                    from core.flags import badBuildsChanged, isBuildBad
                    from core.const import __build__
                    if badBuildsChanged() and isBuildBad(int(__build__)):
                        from quanta.updater import checkUpdates
                        checkUpdates(self, showOnLoad=True)
                except Exception:
                    pass
            setChangeCallback(flagsChanged)
            start()
        except Exception as ex:
            e(f"[PluginEngine] background warmup threads failed: {ex}")
            pass
        i("[PluginEngine] setup complete")

    def dexBootstrap(self):
        if getattr(self, "closed", False):
            return
        try:
            from widgets.dexSheet import ensureDexWithSheet
            ensureDexWithSheet()
        except Exception as ex:
            e(f"[PluginEngine] dex bootstrap failed: {ex}")

    def deferredHookInstall(self):
        try:
            import time
            from core.const import dex
            from core.dexstore import isReady
            waitedForDex = False
            while not isReady(dex) and not getattr(self, "closed", False):
                waitedForDex = True
                time.sleep(1)
            if getattr(self, "closed", False):
                return
            i("[PluginEngine] dex ready, installing hooks")
            try:
                from core.dexstore import storedManifest
                from core.dexloader import preloadDex
                manifest = storedManifest()
                dexNames = sorted((manifest.get("dexes") or {}).keys()) if manifest else []
                appLoader = None
                try:
                    ChatActivityClass = self.resolveClass("org.telegram.ui.ChatActivity")
                    if ChatActivityClass:
                        appLoader = ChatActivityClass.getClass().getClassLoader()
                except Exception:
                    appLoader = None
                from widgets.dexSheet import updateSheetStep, updateSheetProgress
                updateSheetStep(3, "active", dexNames[0] if dexNames else "loading")
                for idx, dexName in enumerate(dexNames):
                    if getattr(self, "closed", False):
                        return
                    try:
                        preloadDex(dexName, appLoader)
                    except Exception as ex:
                        e(f"[PluginEngine] preload {dexName} failed: {ex}")
                    updateSheetStep(3, "active", dexName)
                    updateSheetProgress(0.5 + 0.2 * ((idx + 1) / len(dexNames) if dexNames else 1.0))
                updateSheetStep(3, "done")
                updateSheetProgress(0.7)
                i("[PluginEngine] dex files preloaded")
            except Exception as ex:
                e(f"[PluginEngine] dex preload failed: {ex}")
            try:
                from widgets.dexSheet import updateSheetStep, updateSheetProgress
                updateSheetStep(4, "active", "installing")
                updateSheetProgress(0.75)
            except Exception:
                pass
            try:
                import quanta.messageMenu as messageMenuMod
                messageMenuMod.ensureMenuHooks(self)
                i("[PluginEngine] message menu hooks done")
            except Exception as ex:
                e(f"[PluginEngine] message menu hooks failed: {ex}")
            if getattr(self, "closed", False):
                return
            try:
                self.applyHooks()
                i("[PluginEngine] tweak hooks setup done")
            except Exception as ex:
                e(f"[PluginEngine] tweak hooks setup failed: {ex}")
            try:
                from widgets.dexSheet import updateSheetStep, updateSheetProgress
                updateSheetStep(4, "done")
                updateSheetStep(5, "active", "warming up")
                updateSheetProgress(0.85)
            except Exception:
                pass
            if getattr(self, "closed", False):
                return
            if waitedForDex:
                try:
                    from com.exteragram.messenger.plugins import PluginsController
                    from org.telegram.messenger import NotificationCenter
                    def reloadSettings():
                        PluginsController.getInstance().loadPluginSettings("quanta")
                        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.pluginSettingsRegistered, "quanta")
                    run_on_ui_thread(reloadSettings)
                except Exception as ex:
                    e(f"[PluginEngine] dex ready settings reload failed: {ex}")
            try:
                self.warmCache()
            except Exception as ex:
                e(f"[PluginEngine] deferred hook install warm cache failed: {ex}")
                pass
            try:
                from widgets.dexSheet import updateSheetStep, updateSheetProgress, finishSheet
                updateSheetStep(5, "done")
                updateSheetStep(6, "done")
                updateSheetProgress(1.0)
                finishSheet()
            except Exception:
                pass
        except Exception as ex:
            e(f"[PluginEngine] deferred hook install failed: {ex}")

    def warmCache(self):
        try:
            loader = self.loadJavaClasses()
            if loader is not None and hasattr(self, 'cacheClass'):
                self.cacheClass.getMethod("warmUp").invoke(None)
                self.requestPillCounts()
        except Exception as ex:
            e(f"[PluginEngine] cache warmup failed: {ex}")

    def teardownEngine(self):
        i("[PluginEngine] tearing down")
        try:
            searchCls = self.settingsSearchClass()
            if searchCls:
                searchCls.getMethod("clearAll").invoke(None)
        except Exception as ex:
            e(f"[PluginEngine] teardown search clear failed: {ex}")
            pass
        try:
            self.allItemsCache.clear()
        except Exception as ex:
            d(f"[PluginEngine] teardown items cache clear failed: {ex}")
            pass
        try:
            self.searchHistoryCache.clear()
        except Exception as ex:
            d(f"[PluginEngine] teardown history cache clear failed: {ex}")
            pass
        self.pillsContainer = None
        self.pillsLayout = None
        self.editPill = None
        self.plusPill = None
        self.editText = None
        self.resetHalf = None
        self.pillReorderMode = False
        self.pillDragState = None
        self.filterPills = []
        self.storedContext = None
        self.storedActivity = None
        for refAttr in ("settingsSearchCreateHook", "settingsSearchFillHook"):
            ref = getattr(self, refAttr, None)
            if ref:
                try:
                    self.unhook_method(ref)
                except Exception as ex:
                    e(f"[PluginEngine] teardown unhook failed: {ex}")
                    pass
                setattr(self, refAttr, None)
        for ref in list(getattr(self, "hookRefs", []) or []):
            if ref:
                try:
                    self.unhook_method(ref)
                except Exception as ex:
                    e(f"[PluginEngine] teardown unhook failed: {ex}")
                    pass
        self.hookRefs = []
        i("[PluginEngine] teardown complete")

    def loadJavaClasses(self):
        try:
            from core.dexstore import isReady
            from core.const import dex
            if not isReady(dex):
                return None
            from core.dexloader import loadClass
            ChatActivityClass = self.resolveClass("org.telegram.ui.ChatActivity")
            if not ChatActivityClass:
                return None
            appLoader = ChatActivityClass.getClass().getClassLoader()
            listCls = loadClass("classes11.dex", "com.quanta.plugins.QuantaPluginList", appLoader)
            if getattr(self, 'listClass', None) is not listCls:
                self.listClass = listCls
                self.pillsClass = loadClass("classes11.dex", "com.quanta.plugins.QuantaPluginList", appLoader)
                self.cacheClass = loadClass("classes11.dex", "com.quanta.plugins.QuantaPluginCache", appLoader)
                self.customPillClass = loadClass("classes11.dex", "com.quanta.plugins.QuantaCustomPill", appLoader)
                objClass = jclass("java.lang.Object").getClass()
                intType = jclass("java.lang.Integer").TYPE
                self.beforeFillMethod = listCls.getMethod("onBeforeFillItems", objClass)
                self.afterFillMethod = listCls.getMethod("onAfterFillItems", objClass, objClass, intType)
                self.countsMethod = self.cacheClass.getMethod("getCounts")
                self.invalidateCountsMethod = self.cacheClass.getMethod("invalidateCounts")
                self.setMembersMethod = listCls.getMethod("setCustomMembers", jclass("java.lang.String").getClass())
                self.showSheetMethod = self.customPillClass.getMethod("show", jclass("android.content.Context").getClass(), jclass("java.lang.String").getClass(), jclass("java.lang.Runnable").getClass())
                self.pollResultMethod = self.customPillClass.getMethod("pollResult")
                self.jInteger = jclass("java.lang.Integer")
            return listCls
        except Exception as ex:
            e(f"[PluginEngine] failed to load plugin Java classes: {ex}")
            return None
