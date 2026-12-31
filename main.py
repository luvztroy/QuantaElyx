import core.killswitch as killswitchLocal

killswitchLocal.check_or_raise()
loadDone = killswitchLocal.arm_watchdog()

import json, threading, time

from core.lru import SyncLRU

from base_plugin import BasePlugin
import store as settings
from ui.settings import Text

import core.qlog as qlog
import core.const as const
from core.const import __version__, __build__

from core.javaClient import javaCall
from quanta.clientApis import ClientApis
from quanta.pluginEngine import PluginEngine

plugin = None
sentinel = object()

def lazyCall(module, name, *args):
    return getattr(__import__(module, fromlist=[name]), name)(*args)

def nativeLog(level, msg):
    qlog.emit(str(level), str(msg))

def nativeDebugLog(text):
    qlog.debugLog(str(text))

def nativeCrashLog(line):
    qlog.noteCrash(str(line))

def nativeQdexLog(msg, error=False):
    qlog.qdexLog(str(msg), bool(error))

def queueStartupTelemetry(bucket, loadFailed):
    try:
        from core.javaClient import call, initClass
        call(initClass("com.quanta.core.QuantaServerConfig$Telemetry"), "event",
             ("java.lang.String", "java.lang.String", "java.lang.String",
              "java.lang.String", "int"),
             "startup_result", "failed" if loadFailed else "ok",
             loadFailed, bucket, 0)
        qlog.i("[telemetry] startup queued")
    except Exception as ex:
        qlog.i(f"[telemetry] init waiting, dex not ready: {ex}")

def nativeDexReady(kind, arg=""):
    kind = str(kind)
    arg = "" if arg is None else str(arg)
    if kind == "hooks":
        if plugin is not None:
            plugin.deferredHookInstall(int(arg or 0))
    elif kind == "nativeSettings":
        from android_utils import run_on_ui_thread
        from tweaks.nativeSettings import clearWaiting, openNativeSettings
        clearWaiting()
        generation = const.lifecycleGeneration
        def openSettings():
            if const.lifecycleCurrent(generation):
                openNativeSettings(None, arg or None)
            else:
                qlog.i("[memory] native settings dex-ready stale skipped")
        run_on_ui_thread(openSettings)
    elif kind in ("nativeSettingsTimeout", "nativeSettingsFailed"):
        qlog.e(f"[native_settings] dex {kind} bulletin shown")
        try:
            from tweaks.nativeSettings import clearWaiting
            clearWaiting()
        except Exception:
            pass
        try:
            from ui.bulletin import BulletinHelper
            from core.utils import getString
            def _retryDex():
                qlog.i("[native_settings] dex retry tapped")
                from core.sheets import ensureDexWithSheet
                import threading
                threading.Thread(target=ensureDexWithSheet, daemon=True).start()
            from org.telegram.messenger import R as R_tg
            BulletinHelper.show_with_button(
                getString("dex_download_failed", "Download failed"),
                R_tg.raw.info,
                getString("dex_setup_retry", "Retry"), _retryDex)
        except Exception as ex:
            qlog.e(f"[native_settings] dex failed bulletin failed: {ex}")
    elif kind == "telemetry":
        bucket, _, failed = arg.partition("|")
        qlog.i("[telemetry] dex ready, init now")
        queueStartupTelemetry(bucket or "gt10s", failed)

def nativeDexProgress(doneBytes, total, name, doneFiles, count):
    javaCall("com.quanta.core.QuantaDexSheet", "progress",
             ("long", "long", "java.lang.String", "int", "int"),
             int(doneBytes), int(total), str(name or ""), int(doneFiles), int(count))

flushLog = qlog.flushLog

def nativeSheetAction(token, action, value):
    lazyCall("core.sheets", "handleAction", str(token), str(action),
             "" if value is None else str(value))

def hookNames(dexName, fqcn, label):
    names = set()
    try:
        cls = plugin.dexClass(dexName, fqcn)
        if cls is not None:
            for name in cls.getMethod("hookNames").invoke(None):
                names.add(str(name))
    except Exception as ex:
        if "dex not ready" in str(ex):
            qlog.d(f"[hooks] {label} hook names deferred: {ex}")
        else:
            qlog.e(f"[hooks] {label} hook names failed: {ex}")
    return names

def dexReady():
    ready = lazyCall("core.dexloader", "isReady", const.dex)
    if not ready:
        qlog.d(f"[hooks] dex deferred: {const.dex} not ready")
    return ready

def nativeHookNames():
    if plugin is None:
        return ""
    names = set()
    if not dexReady():
        return "\n".join(sorted(names))
    names |= hookNames("hooks.dex", "com.quanta.hooks.QuantaJavaHooks", "java")
    names |= hookNames("gates.dex", "com.quanta.permissions.gates.QuantaGates", "gate")
    return "\n".join(sorted(names))

def nativeInstallPromptAllowed():
    import quanta.permissions as perms
    allowed = (not perms.masterOn()) and bool(settings.get(perms.INSTALL_WARN_KEY, True))
    if not perms.masterOn() and not allowed:
        qlog.i("[permissions] install bulletin skipped already shown")
    return allowed

def nativeInstallPrompt(iconPack, iconIndex, filePath):
    import quanta.permissions as perms
    from core.utils import getString
    filePath = str(filePath)
    qlog.i("[permissions] install bulletin tap file=" + filePath.rsplit("/", 1)[-1])

    def onEnable():
        qlog.i("[permissions] install bulletin enable tapped")
        try:
            if plugin is not None:
                plugin.applyMasterEnabled(True)
            qlog.i("[permissions] install bulletin enable success")
        except Exception as ex:
            qlog.e(f"[permissions] install bulletin enable failed: {ex}")
        installPromptResult("Continue", filePath)

    try:
        settings.set(perms.INSTALL_WARN_KEY, False)
        from org.telegram.messenger import R as R_tg
        from ui.bulletin import BulletinHelper
        BulletinHelper.show_with_button(
            getString("perm_install_title", "Permissions are disabled"),
            R_tg.raw.info,
            getString("perm_install_enable", "Enable"),
            onEnable)
        qlog.i("[permissions] install bulletin shown once")
    except Exception as ex:
        qlog.e(f"[permissions] install bulletin failed: {ex}")
        installPromptResult("Continue", filePath)

def installPromptResult(action, filePath):
    if plugin is None:
        return
    try:
        cls = plugin.dexClass("hooks.dex", "com.quanta.hooks.QuantaJavaHooks")
        if cls is None:
            return
        lazyCall("core.javaClient", "call", cls, f"installPrompt{action}",
                 ("java.lang.String",), str(filePath))
    except Exception as ex:
        qlog.e(f"[hooks_backup] prompt {action.lower()} failed: {ex}")

def nativeApplyHooks():
    if plugin is not None:
        plugin.applyHooks()

def nativeDownloadProgress(done, total):
    import core.tgdownload as tgdownload
    callback = tgdownload.progressCallback
    if callback is not None:
        callback(int(done), int(total))

def nativeShowUpdateSheet():
    return lazyCall("core.sheets", "showUpdateSheet", plugin, True, None)

def nativeRestartToggleChanged(value):
    if plugin is not None:
        plugin.onRestartToggleChanged(bool(value))

def nativeSavedChatChanged(chatId, name):
    qlog.d(f"[custom_saved] did={chatId} name={name}")
    settings.set("custom_saved_chat_id", int(chatId))
    settings.set("custom_saved_chat_name", str(name))

def nativeVersionText():
    return f"Quanta! {__version__} ({__build__})"

def nativeGatePid():
    return plugin.gateAttributedPid() if plugin is not None else ""

def nativePermSinkState():
    try:
        import quanta.permissions as perms
        return ",".join(perms.repairSinks())
    except Exception as ex:
        qlog.e(f"[permv2] sink state failed: {ex}")
        return ""

def nativeMasterSync(enabled):
    if plugin is not None:
        plugin.masterSync(bool(enabled))

def nativeDebugAction(action, activity=None):
    if plugin is None:
        return
    if str(action) == "reportBug":
        from quanta.crashReport import reportBugSheet
        reportBugSheet()
    elif str(action).startswith("reportBugAddInfo:"):
        from quanta.crashReport import addInfoSheet
        parts = str(action).split(":", 3)
        addInfoSheet(parts[1] if len(parts) > 1 else "",
                     parts[2] if len(parts) > 2 else "open",
                     parts[3] if len(parts) > 3 else "")

def nativeHookResults():
    if plugin is None:
        return "{}"
    if not dexReady():
        return "{}"
    names = hookNames("hooks.dex", "com.quanta.hooks.QuantaJavaHooks", "java")
    return json.dumps({str(k): True for k in sorted(names)})

def nativeLoadedAt():
    value = getattr(plugin, "quantaLoadedAt", None)
    return "" if value is None else str(value)

def nativeDexLoaded():
    try:
        from core.dexloader import loadedDexNames
        return loadedDexNames()
    except Exception:
        return "[]"

def nativeLogData():
    return json.dumps({"crashes": qlog.getCrashRecords(),
                       "errors": qlog.getErrorLines()})

def nativeLogLines():
    return "\n".join(qlog.getLogLines())

nativeClearLogs = qlog.clearLog

def nativeWipeLocalData():
    settings.clear()
    qlog.disable()
    return "cleared"

def nativeResetWithUndo():
    if plugin is not None:
        plugin.resetWithUndo()

def nativeClearCachedLanguage():
    lazyCall("core.utils", "clearCachedLanguage")

def nativeOpenSettings(alias=None):
    from tweaks.nativeSettings import openNativeSettings
    target = str(alias) if alias else None
    openNativeSettings(None, target)

def nativeString(key, default=None):
    return lazyCall("core.utils", "getString", str(key), default)

def nativeBulletin(kind, text):
    from ui.bulletin import BulletinHelper
    if kind == "error":
        BulletinHelper.show_error(str(text))
    elif kind == "success":
        BulletinHelper.show_success(str(text))
    else:
        BulletinHelper.show_info(str(text))

def nativeRemoteConfig(username, channelId):
    return json.dumps(lazyCall("core.tgdownload", "fetchRemoteConfig",
                               str(username), int(channelId)))

def nativeConfigFetched(notify):
    callback = getattr(plugin, "configChangedCallback", None)
    if notify and callback:
        try:
            callback()
        except Exception as ex:
            qlog.e(f"[config] callback failed: {ex}")

restartHandler = None
restartRunnable = None
updateTimer = None

def cancelCloudRestart():
    global restartHandler, restartRunnable
    try:
        if restartHandler is not None and restartRunnable is not None:
            restartHandler.removeCallbacks(restartRunnable)
    except Exception:
        pass
    restartHandler = None
    restartRunnable = None

def nativeCloudRestart():
    global restartHandler, restartRunnable
    from android.os import Handler, Looper
    from elyx import Runnable

    generation = const.lifecycleGeneration
    def doRestart():
        if not const.lifecycleCurrent(generation):
            qlog.i("[memory] cloud restart stale skipped")
            return
        try:
            lazyCall("core.sheets", "getRestartApp")()
        except Exception as ex:
            qlog.e(f"[PluginEngine] restart failed: {ex}")

    cancelCloudRestart()
    handler = Handler(Looper.getMainLooper())
    runnable = Runnable(doRestart)
    restartHandler = handler
    restartRunnable = runnable
    handler.postDelayed(runnable, 1500)

def nativeResolveUpdate(channel, tag):
    return lazyCall("quanta.updater", "resolveUpdate", channel, tag)

def nativeChangelog(textMsgId):
    return lazyCall("quanta.updater", "changelogFor", textMsgId)

def nativeDownloadUpdate(tmpPath, hasProgress):
    return lazyCall("quanta.updater", "downloadUpdate", str(tmpPath), bool(hasProgress))

def nativeUpdateCheckResult(newer, failed, showOnLoad):
    lazyCall("quanta.updater", "updateCheckResult",
             bool(newer), bool(failed), bool(showOnLoad))

def nativeUpdatePreview():
    lazyCall("quanta.updater", "updatePreview")

def nativeUpdateProgress(done, total):
    lazyCall("quanta.updater", "updateProgress", int(done), int(total))

def nativeUpdateFinished(ok):
    lazyCall("quanta.updater", "updateFinished", bool(ok))

def nativeChangelogEntities():
    return lazyCall("quanta.updater", "changelogEntities")

def nativePluginCall(name, arg1=None, arg2=None):
    if plugin is None:
        raise RuntimeError(f"plugin call {name} failed: no plugin instance")
    method = getattr(plugin, str(name))
    if arg2 is not None:
        return method(arg1, arg2)
    if arg1 is not None:
        return method(arg1)
    return method()

def nativePluginInt(name, fallback=0):
    value = getattr(plugin, str(name), None) if plugin else None
    return int(value) if isinstance(value, (int, float)) and not isinstance(value, bool) else int(fallback)

def nativePluginBool(name):
    return bool(getattr(plugin, str(name), False)) if plugin else False

def nativeBranchReinvoke(token, action):
    lazyCall("core.branchChannel", "reinvokeAction", token, action)

def nativeUpdateRegister():
    import quanta.updater as updaterLocal
    updaterLocal.bindPlugin(plugin)
    try:
        javaCall("com.quanta.core.QuantaUpdater", "maybeShowTargetedUpdate", ())
    except Exception as ex:
        qlog.e(f"[updater] targeted reshow check failed: {ex}")

def nativeUpdateFlowDownload(sheetMode):
    from quanta.updater import downloadAndInstall
    if not sheetMode:
        downloadAndInstall(plugin)
        return
    from core.sheets import flowCall

    downloadAndInstall(
        plugin,
        onProgress=lambda done, total: flowCall(
            "downloadProgressUi", ("long", "long"), int(done), int(total)),
        onFinished=lambda success: flowCall(
            "downloadFinishedUi", ("boolean",), bool(success)))

def nativeTargetedFinished(ok, filename):
    lazyCall("quanta.updater", "targetedFinished", bool(ok), str(filename))

def nativeCheckUpdates(activity=None):
    qlog.d("[update] header tap")
    if plugin is not None:
        plugin.checkUpdates(activity)
    else:
        qlog.e("[update] no plugin instance")

def nativeClosed():
    return bool(const.closed)

def nativeBranchLog(message, error=False, warn=False):
    text = str(message)
    (qlog.e if error else qlog.w if warn else qlog.i)(text)
    try:
        from android_utils import log
        log(text)
    except Exception:
        pass

def nativeMaybeAnnouncement():
    lazyCall("core.sheets", "maybeShowAnnouncement")

def nativeSyncStore():
    settings.syncFromConfig()

def nativeLocalesCheck():
    from core.localesOta import check_async
    check_async(12)

def nativeBranchPreview(activity=None):
    lazyCall("core.branchChannel", "previewBranchPrompt")

def nativeTestDexSheet(activity=None):
    lazyCall("core.sheets", "testDexSheet")

def nativeServerData():
    try:
        data = json.loads(str(lazyCall("core.javaClient", "serverCall", "serverJson")))
    except Exception:
        data = {}
    data.setdefault("dexRoute", "GitHub")
    if not data.get("dexBranch"):
        try:
            from core.dexloader import branchLocal
            branch = branchLocal()
        except Exception:
            branch = "stable"
        data["dexBranch"] = "canary" if branch == "dev" else branch
    return json.dumps(data)

def nativeForceFetch(activity=None):
    if not const.closed:
        lazyCall("core.javaClient", "serverCall", "fetchAsync")

def nativeClearBotStart(activity=None):
    settings.set("bot_start_done", False)
    qlog.d("[botstart] flag cleared")

def nativeCommunityLog(message):
    text = str(message)
    (qlog.e if "failed" in text else qlog.d)(f"[community] {text}")

def nativeLanguageChanged(code, name=None):
    try:
        from base_plugin import PluginsController
        from hook_utils import get_private_field
        from core.utils import clearCachedLanguage
        from core.dexloader import refreshDexStrings
        from org.telegram.messenger import NotificationCenter
        prefs = get_private_field(PluginsController.getInstance(), "preferences")
        if name is None:
            prefs.edit().remove("plugin_setting_quanta_selected_language").apply()
        else:
            prefs.edit().putString("plugin_setting_quanta_selected_language", str(code)).apply()
        clearCachedLanguage()
        refreshDexStrings()
        from core.localesOta import check_async
        check_async()
        PluginsController.getInstance().loadPluginSettings("quanta")
        NotificationCenter.getGlobalInstance().postNotificationName(
            NotificationCenter.pluginSettingsRegistered, "quanta")
    except Exception as ex:
        qlog.e(f"language change failed: {ex}")

class QuantaPlugin(BasePlugin, PluginEngine):

    def __init__(self):
        global plugin
        super().__init__()
        plugin = self
        self.classCache = SyncLRU(256)

    def pre_request_hook(self, request_name, account, request):
        return ClientApis.pre_request_hook(self, request_name, account, request)

    def on_send_message_hook(self, account, params):
        return ClientApis.on_send_message_hook(self, account, params)

    def on_plugin_load(self):
        try:
            killswitchLocal.check_or_raise()
            self._load_plugin_impl()
        finally:
            loadDone.set()

    def _load_plugin_impl(self):
        loadStarted = time.time()
        loadFailed = ""
        self.closed = False
        self.lifecycleGeneration = const.beginLifecycle()
        qlog.init(self)
        try:
            from core.javaClient import initClass
            initClass("com.quanta.core.QuantaClient")
            qlog.i("[memory] QuantaClient cached at load gen="
                   + str(self.lifecycleGeneration))
        except Exception as ex:
            qlog.e(f"[memory] QuantaClient cache at load failed: {ex}")
        qlog.setDebug(settings.getPrefBool("show_logs", False))
        qlog.i(f"Quanta! v{__version__} loading")

        try:
            from core.localesOta import start as localesStart
            localesStart()
        except Exception as ex:
            qlog.e(f"[locales] start failed: {ex}")
        try:
            self.initEngineState()
            self.setupEngine()
            qlog.i("engine setup done")
        except Exception as ex:
            loadFailed = "engine_setup"
            qlog.e(f"engine setup failed: {ex}")

        try:
            self.updateRestartItem()
        except Exception as ex:
            qlog.e(f"[main] restart item failed: {ex}")

        try:
            from quanta.crashReport import start
            start()
        except Exception as ex:
            qlog.e(f"[main] crash watch failed: {ex}")

        try:
            generation = self.lifecycleGeneration
            def updateLater():
                if getattr(self, "closed", False) or not const.lifecycleCurrent(generation):
                    qlog.i("[memory] update timer stale skipped")
                    return
                try:
                    from quanta.updater import autoCheck
                    autoCheck(self)
                except Exception as ex:
                    qlog.e(f"[main] update check failed: {ex}")
            global updateTimer
            updateTimer = threading.Timer(6.0, updateLater)
            updateTimer.daemon = True
            updateTimer.start()
        except Exception as ex:
            qlog.e(f"[main] update check failed: {ex}")

        elapsed = time.time() - loadStarted
        bucket = ("lt1s" if elapsed < 1 else "1_3s" if elapsed < 3
                  else "3_5s" if elapsed < 5 else "5_10s" if elapsed < 10
                  else "gt10s")
        try:
            from core.dexloader import isReady, onDexReady
            if isReady(const.dex):
                queueStartupTelemetry(bucket, loadFailed)
            else:
                qlog.i(f"[telemetry] waiting for dex {const.dex} ready")
                onDexReady("telemetry",
                           bucket + "|" + str(loadFailed).replace("|", "/"))
        except Exception as ex:
            qlog.i(f"[telemetry] init waiting, dex not ready: {ex}")
        qlog.i(f"Quanta! v{__version__} loaded")

    def on_plugin_unload(self):
        global plugin
        loadDone.set()
        self.closed = True
        generation = const.endLifecycle()
        try:
            self.configChangedCallback = None
            from core.javaClient import teardownCall
            teardownCall("com.quanta.core.QuantaServerConfig", "stop")
        except Exception:
            pass
        qlog.i("Quanta! unloading")

        def lazy(module, name):
            return lambda: lazyCall(module, name)

        def cancelUpdateTimer():
            global updateTimer
            if updateTimer is not None:
                updateTimer.cancel()
                updateTimer = None
                qlog.i("[memory] update timer cancelled")

        steps = (
            (cancelUpdateTimer,),
            (self.teardownRestartItem, qlog.d, "[main] teardown restart failed"),
            (self.teardownEngine, qlog.e, "[main] teardown failed"),
            (cancelCloudRestart,),
            (lazy("quanta.crashReport", "stop"),),
            (lazy("quanta.updater", "clear"),),
            (lazy("core.sheets", "clearSheetState"),),
            (lazy("core.localesOta", "stop"),),
            (lazy("core.branchChannel", "clear"),),
            (lazy("core.tgdownload", "clear"),),
            (lazy("quanta.permissions", "clearCaches"),),
            (lambda: teardownCall("com.quanta.core.QuantaClient",
                                  "teardownLifecycle"),),
            (lazy("core.dexloader", "cancelAllDexReady"),),
            (lazy("core.dexloader", "clearCaches"),),
            (lazy("core.killswitch", "clearCaches"),),
            (lazy("core.utils", "clearCaches"),),
            (lazy("core.javaClient", "clearCaches"),),
            (lambda: (settings.flush(), settings.clear()),),
            (qlog.clear, qlog.e, "[main] log clear failed"),
        )
        for step in steps:
            try:
                step[0]()
            except Exception as ex:
                if len(step) > 1:
                    step[1](f"{step[2]}: {ex}")

        qlog.i("Quanta! unloaded")
        if plugin is self:
            plugin = None
        cleared = len(self.__dict__)
        self.__dict__.clear()
        self.__dict__["closed"] = True
        self.__dict__["lifecycleGeneration"] = generation
        qlog.i(f"[memory] plugin instance dict cleared entries={cleared} gen={generation}")

    def create_settings(self):
        if not dexReady():
            qlog.i("[dex-empty] settings page shown reason=dex-not-ready")
            try:
                javaCall("com.quanta.core.QuantaTelegram$DexEmpty", "preload", ())
            except Exception as ex:
                qlog.e(f"[dex-empty] sticker preload failed: {ex}")
            from ui.settings import Custom, SimpleSettingFactory

            def createEmptyView(context, list_view, current_account,
                                class_guid, resources_provider):
                try:
                    return javaCall(
                        "com.quanta.core.QuantaTelegram$DexEmpty", "createView",
                        ("android.content.Context",), context)
                except Exception as ex:
                    qlog.e(f"[dex-empty] view failed: {ex}")
                    from android.widget import TextView
                    fallback = TextView(context)
                    fallback.setText(
                        "Quanta couldn't load its dex, so settings are "
                        "unavailable. Check your connection and restart "
                        "the app.")
                    return fallback

            factory = SimpleSettingFactory(
                createEmptyView,
                lambda view, item, divider, adapter, list_view: None,
                is_clickable=False,
                is_shadow=True,
            )
            return [Custom(factory=factory.instance.java)]

        def openNative(view=None):
            from tweaks.nativeSettings import openNativeSettings
            if not openNativeSettings():
                try:
                    from ui.bulletin import BulletinHelper
                    BulletinHelper.show_error("Preferences failed to open")
                except Exception:
                    pass

        return [Text(text="Quanta! Preferences", icon="msg_plugins", on_click=openNative)]
