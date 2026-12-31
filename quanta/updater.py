import json
import os

from core import const
from core.javaClient import javaCall
from core.qlog import d, e, i

pluginLocal = None
documentLocal = None
messagesLocal = None
onProgressLocal = None
onFinishedLocal = None
changelogEntitiesLocal = None
lifecycleGeneration = -1


def clear():
    global pluginLocal, documentLocal, messagesLocal, onProgressLocal, onFinishedLocal, changelogEntitiesLocal, lifecycleGeneration
    lifecycleGeneration = -1
    from core.javaClient import teardownCall
    teardownCall("com.quanta.core.QuantaUpdater", "setClosed", ("boolean",), True)
    pluginLocal = None
    documentLocal = None
    messagesLocal = None
    onProgressLocal = None
    onFinishedLocal = None
    changelogEntitiesLocal = None


def setClosedLocal(plugin):
    try:
        javaCall("com.quanta.core.QuantaUpdater", "setClosed", ("boolean",), bool(getattr(plugin, "closed", False)))
    except Exception:
        pass


def changelogEntities():
    return changelogEntitiesLocal


def extractChangelog(textMsgId, messages):
    if not textMsgId or not messages:
        return "", None
    try:
        count = messages.size()
        for idx in range(count):
            msg = messages.get(idx)
            if msg.id == textMsgId and msg.message:
                entities = None
                try:
                    entities = msg.entities
                except BaseException as ex:
                    d(f"[updater] read message entities failed: {ex}")
                return str(msg.message), entities
    except Exception as ex:
        e(f"[updater] extract changelog failed: {ex}")
    return "", None


def resolveUpdate(channel, tag):
    global documentLocal, messagesLocal
    generation = const.lifecycleGeneration
    from core.tgdownload import resolveChannelDocument
    info, document, messages = resolveChannelDocument(channel, tag, ".eaf")
    if not const.lifecycleCurrent(generation):
        i("[memory] updater resolve stale skipped")
        return json.dumps({"hasDocument": False})
    documentLocal = document
    messagesLocal = messages
    data = dict(info or {})
    data["hasDocument"] = document is not None
    return json.dumps(data, default=str)


def changelogFor(textMsgId):
    global changelogEntitiesLocal
    try:
        msgId = int(str(textMsgId))
    except Exception:
        msgId = textMsgId
    text, entities = extractChangelog(msgId, messagesLocal)
    changelogEntitiesLocal = entities
    return json.dumps({"text": text})


def downloadUpdate(tmpPath, hasProgress):
    generation = const.lifecycleGeneration
    from core.tgdownload import downloadDocument
    got = downloadDocument(documentLocal, str(tmpPath), parent="update",
                           progressTarget=1 if hasProgress else 0)
    if not const.lifecycleCurrent(generation):
        i("[memory] updater download stale skipped")
        return False
    return bool(got)


def updateCheckResult(newer, failed, showOnLoad):
    from core.sheets import onCheckResult
    if not const.lifecycleCurrent(lifecycleGeneration):
        i("[memory] updater check result stale skipped")
        return
    if pluginLocal is None:
        if newer:
            i("[updater] update sheet skipped: no plugin instance")
        return
    onCheckResult(pluginLocal, bool(newer), failed=bool(failed),
                  showOnLoad=bool(showOnLoad))


def updatePreview():
    from core.sheets import showStartupUpdateSheet
    if const.lifecycleCurrent(lifecycleGeneration) and pluginLocal is not None:
        showStartupUpdateSheet(pluginLocal, preview=True)


def runCallback(callback, *args):
    if callback is not None:
        try:
            callback(*args)
        except Exception:
            pass


def updateProgress(done, total):
    runCallback(onProgressLocal, int(done), int(total))


def updateFinished(ok):
    runCallback(onFinishedLocal, bool(ok))


def bindPlugin(plugin, closed=True):
    global pluginLocal, lifecycleGeneration
    pluginLocal = plugin
    lifecycleGeneration = const.lifecycleGeneration
    if closed:
        setClosedLocal(plugin)


def downloadAndInstall(plugin, onProgress=None, onFinished=None):
    global onProgressLocal, onFinishedLocal
    bindPlugin(plugin)
    onProgressLocal = onProgress
    onFinishedLocal = onFinished
    javaCall("com.quanta.core.QuantaUpdater", "downloadAndInstall", ("boolean", "boolean"),
          onProgress is not None, onFinished is not None)


def autoCheck(plugin):
    bindPlugin(plugin)
    javaCall("com.quanta.core.QuantaUpdater", "autoCheck", ())


def targetedUpdateFile(filename):
    path = javaCall("com.quanta.core.QuantaUpdater", "targetedUpdateFile", ("java.lang.String",), str(filename))
    return str(path) if path is not None else None


def targetedFinished(ok, filename):
    if not const.lifecycleCurrent(lifecycleGeneration):
        i("[memory] targeted finished stale skipped")
        return
    if ok:
        try:
            localPath = targetedUpdateFile(filename)
            if localPath:
                os.remove(localPath)
        except Exception:
            pass
