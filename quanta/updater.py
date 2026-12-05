import os
import shutil
import threading
import time
import zipfile

from android_utils import run_on_ui_thread
from java import jclass
from ui.bulletin import BulletinHelper

from core.const import __version__, targetedUpdateEndpoint, updateChannel, updateTags
from core.qlog import d, i, e
from core.tgdownload import downloadDocument, resolveChannelDocument
from core.utils import getString
from elyx import Callback, Runnable
import store as settings


def findEngineForFile(tmpPath):
    from com.exteragram.messenger.plugins import PluginsController
    engines = PluginsController.getEngines()
    jFile = jclass("java.io.File")(tmpPath)
    for key in engines.keySet().toArray():
        try:
            eng = engines.get(key)
            if eng is not None and eng.isPlugin(jFile, None):
                return str(key), eng
        except Exception as ex:
            d(f"[updater] isPlugin check failed for {key}: {ex}")
            pass
    return None, None


def isNewer(latest, current):
    try:
        from packaging.version import Version
        return Version(str(latest).strip()) > Version(str(current).strip())
    except Exception:
        return False


def fail():
    BulletinHelper.show_error(getString("update_failed", "Update failed"))


def _currentBuildBad():
    try:
        from core import flags as flagsModule
        from core.const import __build__ as curBuildStr
        return flagsModule.isBuildBad(int(curBuildStr))
    except Exception:
        return False


def pendingUpdate(plugin):
    if plugin is None:
        return None
    version = getattr(plugin, "latestVersion", None)
    document = getattr(plugin, "updateDocument", None)
    build = getattr(plugin, "updateBuild", 0) or 0
    if not version or not document:
        return None
    try:
        dismissed = int(settings.get("update_dismissed_build", 0))
    except Exception:
        dismissed = 0
    if build and build <= dismissed and not _currentBuildBad():
        return None
    return version, document, build


def checkUpdates(plugin, showOnLoad=False, preview=False):
    if getattr(plugin, "checkingUpdate", False):
        return
    plugin.checkingUpdate = True

    branchSetting = settings.get("update_branch", 0)
    try:
        from core import flags
        showDev = flags.isDev()
    except Exception:
        showDev = False
    branch = branchSetting if branchSetting != 2 or showDev else 0
    tag = updateTags.get(branch, updateTags[0])

    def onInfo(version, textMsgId, messages, document, pack=None, sticker=0, build=0):
        try:
            if getattr(plugin, "closed", False):
                return
            changelog, changelogEntities = extractChangelog(textMsgId, messages)
            from core.const import __build__
            try:
                curBuild = int(__build__)
            except:
                curBuild = 0
            isNewerVer = version and isNewer(version, __version__)
            isNewerBuild = build and (build > curBuild or (_currentBuildBad() and build != curBuild))
            newer = bool(isNewerVer or isNewerBuild)
            try:
                settings.set("update_last_checked", int(time.time()))
            except Exception:
                pass
            if preview:
                plugin.latestVersion = version
                plugin.updateDocument = document
                plugin.updateBuild = build
                plugin.changelog = changelog
                plugin.changelogEntities = changelogEntities
                plugin.stickerPack = pack
                plugin.stickerIndex = sticker

                def report():
                    try:
                        from widgets.updateSheet import showStartupUpdateSheet
                        showStartupUpdateSheet(plugin)
                    except Exception as ex:
                        e(f"quanta.updater: preview sheet failed: {ex}")
                run_on_ui_thread(report)
                return
            if newer:
                plugin.latestVersion = version
                plugin.updateDocument = document
                plugin.updateBuild = build
                plugin.changelog = changelog
                plugin.changelogEntities = changelogEntities
                plugin.stickerPack = pack
                plugin.stickerIndex = sticker
                i(f"quanta.updater: update available: {__version__} (build {curBuild}) -> {version} (build {build})")
            else:
                i("quanta.updater: already up to date")
                plugin.updateDocument = None

            def report():
                try:
                    from widgets.updateSheet import onCheckResult
                    onCheckResult(plugin, newer, showOnLoad=showOnLoad)
                except Exception as ex:
                    e(f"quanta.updater: sheet result failed: {ex}")
            run_on_ui_thread(report)
        except Exception as ex:
            e(f"quanta.updater: {ex}")
        finally:
            plugin.checkingUpdate = False

    errorReported = [False]

    def onError():
        if errorReported[0]:
            return
        errorReported[0] = True
        try:
            settings.set("update_last_checked", int(time.time()))
        except Exception:
            pass

        def report():
            try:
                from widgets.updateSheet import onCheckResult
                onCheckResult(plugin, False, failed=True, showOnLoad=showOnLoad)
            except Exception as ex:
                e(f"quanta.updater: sheet failure failed: {ex}")
        run_on_ui_thread(report)
        plugin.checkingUpdate = False

    def fetch():
        try:
            fetchUpdate(plugin, tag, onInfo, onError)
        except Exception as ex:
            e(f"quanta.updater: fetch failed: {ex}")
            plugin.checkingUpdate = False

    threading.Thread(target=fetch, daemon=True).start()


def extractChangelog(textMsgId, messages):
    if not textMsgId or not messages:
        return "", None
    try:
        for idx in range(messages.size()):
            msg = messages.get(idx)
            if msg.id == textMsgId and msg.message:
                text = str(msg.message)
                entities = None
                try:
                    entities = msg.entities
                except BaseException as ex:
                    d(f"[updater] read message entities failed: {ex}")
                    pass
                return text, entities
    except Exception as ex:
        e(f"[updater] extract changelog failed: {ex}")
        pass
    return "", None


def fetchUpdate(plugin, tag, onInfo, onError=None):
    try:
        info, document, messages = resolveChannelDocument(updateChannel, tag, ".eaf")
        if not info.get("version"):
            plugin.checkingUpdate = False
            if onError is not None:
                onError()
            return
        try:
            sticker = int(info.get("sticker", 0))
        except Exception:
            sticker = 0
        onInfo(info.get("version"), info.get("text"), messages, document,
               info.get("pack"), sticker, info.get("build", 0))
    except Exception as ex:
        e(f"quanta.updater: fetch failed: {ex}")
        plugin.checkingUpdate = False
        if onError is not None:
            onError()

def downloadAndInstall(plugin, onProgress=None, onFinished=None):


    version = getattr(plugin, "latestVersion", None)
    document = getattr(plugin, "updateDocument", None)
    if not version or not document:
        run_on_ui_thread(fail)
        if onFinished is not None:
            onFinished(False)
        return
    i(f"quanta.updater: downloading v{version} from channel")
    if onProgress is None:
        run_on_ui_thread(lambda: BulletinHelper.show_info(
            getString("downloading_update", "Downloading update...")))

    def _finish(ok):
        if onFinished is not None:
            try:
                onFinished(ok)
            except Exception:
                pass

    def worker():
        try:
            from file_utils import get_cache_dir, ensure_dir_exists
            cacheDir = os.path.join(get_cache_dir(), "quanta")
            ensure_dir_exists(cacheDir)
            tmpPath = os.path.join(cacheDir, "quanta_update.eaf")
            got = downloadDocument(document, tmpPath, onProgress=onProgress, parent="update")
            if getattr(plugin, "closed", False):
                return
            if not got:
                e("quanta.updater: download failed")
                run_on_ui_thread(fail)
                _finish(False)
                return
            i(f"quanta.updater: copied to {tmpPath}")
            run_on_ui_thread(lambda: install(plugin, tmpPath, version, onFinished))
        except Exception as ex:
            e(f"quanta.updater: download failed: {ex}")
            if not getattr(plugin, "closed", False):
                run_on_ui_thread(fail)
                _finish(False)

    threading.Thread(target=worker, daemon=True).start()


def parseMetainfo(text):
    info = {}
    for line in text.splitlines():
        if not line or line[0].isspace() or ":" not in line:
            continue
        key, _, value = line.partition(":")
        value = value.strip()
        if not value:
            continue
        if len(value) >= 2 and value[0] == value[-1] and value[0] in "\"'":
            value = value[1:-1]
        info[key.strip()] = value
    return info


def install(plugin, tmpPath, version, onFinished=None):
    if getattr(plugin, "closed", False):
        return

    def _finish(ok):
        if onFinished is not None:
            try:
                onFinished(ok)
            except Exception:
                pass

    try:
        from org.telegram.messenger import Utilities
        from com.exteragram.messenger.plugins import PluginsController, Plugin

        if not os.path.exists(tmpPath) or os.path.getsize(tmpPath) == 0:
            e("quanta.updater: tmp file missing or empty")
            run_on_ui_thread(fail)
            _finish(False)
            return
        try:
            with zipfile.ZipFile(tmpPath, 'r') as z:
                names = z.namelist()
                if "main.py" not in names and "metainfo.yml" not in names:
                    e("quanta.updater: not a valid elyx zip")
                    run_on_ui_thread(fail)
                    _finish(False)
                    return
                if "metainfo.yml" not in names:
                    e("quanta.updater: metainfo.yml missing")
                    run_on_ui_thread(fail)
                    _finish(False)
                    return
                info = parseMetainfo(z.read("metainfo.yml").decode("utf-8"))
                pluginsDir = PluginsController.getInstance().pluginsDir.getAbsolutePath()
                staleTargets = []
                for name in names:
                    if name in ("metainfo.yml", "refmap.yml") or name.startswith("/") or ".." in name.split("/"):
                        continue
                    top = "quanta.py" if name == "main.py" else name.split("/")[0]
                    target = os.path.join(pluginsDir, top)
                    if target not in staleTargets:
                        staleTargets.append(target)
        except Exception as ex:
            e(f"quanta.updater: zip validation failed: {ex}")
            run_on_ui_thread(fail)
            _finish(False)
            return

        metaId = info.get("id", "")
        metaName = info.get("name", "")
        if not metaId or not metaName:
            e("quanta.updater: metainfo.yml missing id or name")
            run_on_ui_thread(fail)
            _finish(False)
            return
        metadata = Plugin(metaId, metaName)
        setters = {"description": metadata.setDescription, "author": metadata.setAuthor,
                   "version": metadata.setVersion, "icon": metadata.setIcon,
                   "app_version": metadata.setAppVersion, "sdk_version": metadata.setSdkVersion}
        for key, setter in setters.items():
            if key in info:
                setter(info[key])

        def onInstalled(error):
            try:
                if tmpPath and os.path.exists(tmpPath):
                    os.remove(tmpPath)
            except Exception as ex:
                d(f"[updater] remove temp file failed: {ex}")
                pass
            try:
                if error:
                    e(f"quanta.updater: install failed: {error}")
                    run_on_ui_thread(fail)
                else:
                    i(f"quanta.updater: installed v{version}")
                    for target in staleTargets:
                        try:
                            if os.path.isdir(target):
                                shutil.rmtree(target)
                            elif os.path.exists(target):
                                os.remove(target)
                        except Exception as ex:
                            d(f"[updater] stale cleanup failed {target}: {ex}")
                            pass
                    run_on_ui_thread(lambda: BulletinHelper.show_success(
                        getString("update_installed", "Update installed")))
            except Exception as ex:
                e(f"quanta.updater: callback failed: {ex}")
            _finish(not error)

        cb = Callback(onInstalled)

        def resolveAndLoad():
            if getattr(plugin, "closed", False):
                return
            try:
                engineKey, eng = findEngineForFile(tmpPath)
                if eng is None:
                    keys = [str(k) for k in PluginsController.getEngines().keySet().toArray()]
                    e(f"quanta.updater: no engine claims file engines={keys}")
                    run_on_ui_thread(fail)
                    _finish(False)
                    return
                metadata.setEngine(engineKey)

                def loadFromEngine():
                    if getattr(plugin, "closed", False):
                        try:
                            if tmpPath and os.path.exists(tmpPath):
                                os.remove(tmpPath)
                        except Exception:
                            pass
                        return
                    try:
                        eng.loadPluginFromFile(tmpPath, metadata, cb, None)
                    except Exception as ex:
                        onInstalled(str(ex))

                Utilities.pluginsQueue.postRunnable(Runnable(loadFromEngine))
            except Exception as ex:
                e(f"quanta.updater: install failed: {ex}")
                run_on_ui_thread(fail)
                _finish(False)

        threading.Thread(target=resolveAndLoad, daemon=True).start()
    except Exception as ex:
        e(f"quanta.updater: install failed: {ex}")
        run_on_ui_thread(fail)
        _finish(False)


def previewStartupSheet(plugin):
    try:
        checkUpdates(plugin, preview=True)
    except Exception as ex:
        e(f"[updater] preview check failed: {ex}")


def autoCheck(plugin):
    try:
        if settings.get("update_branch", 0) == 3 and not _currentBuildBad():
            return
        checkUpdates(plugin, showOnLoad=True)
    except Exception as ex:
        e(f"[updater] auto update check failed: {ex}")
        pass


_targetedShownFor = None


def maybeShowTargetedUpdate(plugin):
    global _targetedShownFor
    try:
        from core.flags import pendingTargetedUpdate
        filename = pendingTargetedUpdate()
    except Exception:
        return
    if not filename or filename == _targetedShownFor:
        return
    if showTargetedUpdateSheet(plugin, filename):
        _targetedShownFor = filename


def showTargetedUpdateSheet(plugin, filename):
    from onboarding import showHighlightsSheet

    def onInstall(sheet):
        try:
            sheet.dismiss()
        except Exception:
            pass
        installTargetedUpdate(plugin, filename)

    def onLater(sheet):
        try:
            sheet.dismiss()
        except Exception:
            pass

    return showHighlightsSheet(
        "Update Available",
        "This update was sent only to you",
        [("msg_download", filename, "Ready to install")],
        "Install",
        onInstall,
        button2Text="Later",
        onButton2=onLater,
    )


def targetedUpdateFile(filename):
    from file_utils import get_files_dir
    base = get_files_dir()
    name = os.path.basename(str(filename))
    if not base or not name:
        return None
    return os.path.join(base, "quanta", "targeted", name)


def installTargetedUpdate(plugin, filename):
    localPath = targetedUpdateFile(filename)
    if not localPath:
        e("quanta.updater: targeted update has no local path")
        run_on_ui_thread(fail)
        return

    def onFinished(ok):
        if ok:
            try:
                os.remove(localPath)
            except Exception:
                pass
        elif not getattr(plugin, "closed", False):
            run_on_ui_thread(lambda: showTargetedUpdateSheet(plugin, filename))

    def startInstall():
        try:
            from file_utils import get_cache_dir, ensure_dir_exists
            cacheDir = os.path.join(get_cache_dir(), "quanta")
            ensure_dir_exists(cacheDir)
            tmpPath = os.path.join(cacheDir, "quanta_update.eaf")
            shutil.copyfile(localPath, tmpPath)
        except Exception as ex:
            e(f"quanta.updater: targeted copy failed: {ex}")
            run_on_ui_thread(fail)
            onFinished(False)
            return
        run_on_ui_thread(lambda: install(plugin, tmpPath, filename, onFinished))

    if os.path.exists(localPath) and os.path.getsize(localPath) > 0:
        i(f"quanta.updater: installing targeted update from local file {filename}")
        startInstall()
        return
    run_on_ui_thread(lambda: BulletinHelper.show_info(
        getString("downloading_update", "Downloading update...")))

    def worker():
        try:
            from core.flags import reportId
            token = reportId()
            if not token:
                raise ValueError("no report id")
            import requests
            resp = requests.get(targetedUpdateEndpoint, params={"token": token}, timeout=60)
            if resp.status_code != 200 or not resp.content:
                raise ValueError(f"download status {resp.status_code}")
            os.makedirs(os.path.dirname(localPath), exist_ok=True)
            tmpLocal = localPath + ".tmp"
            with open(tmpLocal, "wb") as f:
                f.write(resp.content)
            os.replace(tmpLocal, localPath)
            i(f"quanta.updater: targeted update downloaded {filename} ({len(resp.content)} bytes)")
        except Exception as ex:
            e(f"quanta.updater: targeted download failed: {ex}")
            if not getattr(plugin, "closed", False):
                run_on_ui_thread(fail)
                onFinished(False)
            return
        if getattr(plugin, "closed", False):
            return
        startInstall()

    threading.Thread(target=worker, daemon=True).start()
