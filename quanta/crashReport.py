import base64
import hashlib
import os
import threading
import time

import store as settings
import core.const as const
import core.qlog as qlog
from core.javaClient import call, javaCall, serverCall, sheetClass
from core.qlog import e, i, w
from core.utils import getString

SHOW_COOLDOWN_SEC = 600
SEND_COOLDOWN_SEC = 300
MAX_SENDS_HOUR = 5
MAX_REPORTED_KEPT = 100

started = False
sheetOpen = False
lastShownLocal = {}
pendingSignature = None
pendingManual = False
lifecycleGeneration = -1
prebuilt = {}
prebuiltAt = 0.0


def stop():
    global started, sheetOpen, pendingSignature, pendingManual, lifecycleGeneration
    lifecycleGeneration = -1
    started = False
    sheetOpen = False
    lastShownLocal.clear()
    pendingSignature = None
    pendingManual = False
    try:
        if qlog.crashCallback is onCrash:
            qlog.setCrashCallback(None)
    except Exception:
        pass


def start():
    global started, lifecycleGeneration
    if started and const.lifecycleCurrent(lifecycleGeneration):
        return
    lifecycleGeneration = const.lifecycleGeneration
    started = True
    qlog.setCrashCallback(onCrash)
    pending = qlog.takePendingCrash()
    if pending is not None:
        onCrash(pending)


def signatureLocal(errorLine):
    parts = str(errorLine).split(" ", 2)
    core = parts[2] if len(parts) == 3 else str(errorLine)
    return core.strip()[:160]


def toFloat(value, default=0.0):
    try:
        return float(value)
    except Exception:
        return default


def sentTimes():
    now = time.time()
    try:
        stored = settings.get("crash_report_sent_at") or []
    except Exception:
        return []
    return [t for t in (toFloat(t, None) for t in stored)
            if t is not None and now - t < 3600]


def reportedKey(signature):
    digest = hashlib.sha256(str(signature).encode("utf-8")).hexdigest()
    return f"{const.__build__}:{digest}"


def reportedKeys():
    try:
        keys = settings.get("crash_report_reported") or []
        return list(keys) if isinstance(keys, list) else []
    except Exception:
        return []


def isReported(signature):
    try:
        keys = settings.get("crash_report_reported") or []
        return isinstance(keys, list) and reportedKey(signature) in keys
    except Exception:
        return False


def storedKeys(name):
    try:
        keys = settings.get(name) or []
        return list(keys) if isinstance(keys, list) else []
    except Exception:
        return []


def isDismissed(signature):
    return reportedKey(signature) in storedKeys("crash_report_dismissed")


def shownAt(signature):
    try:
        stored = settings.get("crash_report_shown_at") or {}
        if isinstance(stored, dict):
            return toFloat(stored.get(reportedKey(signature)), None)
    except Exception:
        pass
    return None


def recordShown(signature):
    try:
        stored = settings.get("crash_report_shown_at") or {}
        if not isinstance(stored, dict):
            stored = {}
        now = time.time()
        stored = {k: v for k, v in stored.items()
                  if toFloat(v, None) is not None
                  and now - toFloat(v) < SHOW_COOLDOWN_SEC}
        stored[reportedKey(signature)] = now
        settings.set("crash_report_shown_at", stored)
    except Exception as ex:
        e(f"[crashreport] shown persist failed: {ex}")


def canShow(signature):
    if sheetOpen:
        return False
    now = time.time()
    lastShown = lastShownLocal.get(signature)
    if lastShown is None:
        lastShown = shownAt(signature)
    if lastShown is not None and now - lastShown < SHOW_COOLDOWN_SEC:
        i("[crashreport] auto sheet dedupe shown-cooldown build="
          + str(const.__build__))
        return False
    if settings.get("disable_crash_report_sheet", False):
        return False
    if isReported(signature):
        i("[crashreport] auto sheet dedupe already-reported build="
          + str(const.__build__))
        return False
    if isDismissed(signature):
        i("[crashreport] auto sheet dedupe dismissed build="
          + str(const.__build__))
        return False
    if len(sentTimes()) >= MAX_SENDS_HOUR:
        return False
    lastSent = toFloat(settings.get("crash_report_last_sent", 0) or 0)
    return now - lastSent >= SEND_COOLDOWN_SEC


def onCrash(errorLine):
    generation = lifecycleGeneration
    try:
        if not started or not const.lifecycleCurrent(generation):
            i("[memory] crash callback stale skipped")
            return
        signature = signatureLocal(errorLine)
        if not canShow(signature):
            return
        now = time.time()
        for shown in [s for s, t in lastShownLocal.items() if now - t >= SHOW_COOLDOWN_SEC]:
            lastShownLocal.pop(shown, None)
        prebuild(False)
        from android_utils import run_on_ui_thread
        def showCurrent():
            if started and const.lifecycleCurrent(generation):
                show(errorLine)
            else:
                i("[memory] crash show stale skipped")
        run_on_ui_thread(showCurrent)
    except Exception as ex:
        e(f"[crashreport] watch failed: {ex}")


def lastErrorFromFile():
    try:
        qlog.flushLog()
        path = qlog.logFile()
        if not path:
            return None
        with open(path, "rb") as f:
            f.seek(0, 2)
            size = f.tell()
            f.seek(max(0, size - 65536))
            chunk = f.read()
        lines = chunk.decode("utf-8", errors="replace").splitlines()
        if size > 65536:
            lines = lines[1:]
        for line in reversed(lines):
            if "[ERROR]" in line or "[CRASH]" in line:
                return line
    except Exception:
        pass
    return None


LOG_TAIL_BYTES = 96 * 1024


def fullLogText():
    try:
        qlog.flushLog()
        path = qlog.logFile()
        if path:
            with open(path, "rb") as f:
                f.seek(0, 2)
                size = f.tell()
                f.seek(max(0, size - LOG_TAIL_BYTES))
                chunk = f.read()
            text = chunk.decode("utf-8", errors="replace")
            if size > LOG_TAIL_BYTES:
                text = text.split("\n", 1)[-1]
            if text.strip():
                return text
        return "\n".join(qlog.getLogLines())[-LOG_TAIL_BYTES:]
    except Exception:
        return ""


def prebuild(manual):
    global prebuilt, prebuiltAt
    def build():
        global prebuilt, prebuiltAt
        out = {}
        def diag():
            try:
                out["diagnostics"] = str(javaCall(
                    "com.quanta.core.QuantaTelegram$Diagnostics",
                    "buildDiagnosticsReport", ()))
            except Exception:
                out["diagnostics"] = ""
        def log():
            out["fullLog"] = fullLogText() if manual else ""
        threads = [threading.Thread(target=diag, daemon=True),
                   threading.Thread(target=log, daemon=True)]
        for t in threads:
            t.start()
        for t in threads:
            t.join()
        prebuilt = out
        prebuiltAt = time.time()
    threading.Thread(target=build, daemon=True).start()


def reportBugSheet():
    prebuild(True)
    generation = const.lifecycleGeneration
    from android_utils import run_on_ui_thread
    def showCurrent():
        if const.lifecycleCurrent(generation):
            reportBugShow()
        else:
            i("[memory] crash manual show stale skipped")
    run_on_ui_thread(showCurrent)


def reportBugShow():
    errorLine = None
    for line in reversed(qlog.getLogLines()):
        if "[ERROR]" in line or "[CRASH]" in line:
            errorLine = line
            break
    if errorLine is None:
        errorLine = lastErrorFromFile()
    if errorLine is None:
        errorLine = "No recent error in logs"
    show(errorLine, manual=True)


def addInfoSheet(code, status, title):
    i(f"[viewreports] add info sheet code={code} status={status}")
    prebuild(True)
    generation = const.lifecycleGeneration
    from android_utils import run_on_ui_thread
    def showCurrent():
        if const.lifecycleCurrent(generation):
            context = f"#{code} \u00b7 {status}"
            if title:
                context += f"\n{title}"
            show(context, manual=True, addInfoCode=code, addInfoStatus=status)
        else:
            i("[memory] add info show stale skipped")
    run_on_ui_thread(showCurrent)


def show(errorLine, manual=False, addInfoCode="", addInfoStatus=""):
    global sheetOpen, pendingSignature, pendingManual
    if const.closed or sheetOpen:
        i("[memory] crash sheet show skipped closed=" + str(const.closed))
        return
    if prebuilt and time.time() - prebuiltAt < 60:
        diagnostics = prebuilt.get("diagnostics", "")
        fullLog = prebuilt.get("fullLog", "") if manual else ""
        if manual and not fullLog:
            fullLog = fullLogText()
    else:
        try:
            diagnostics = str(javaCall("com.quanta.core.QuantaTelegram$Diagnostics",
                "buildDiagnosticsReport", ()))
        except Exception:
            diagnostics = ""
        fullLog = fullLogText() if manual else ""
    try:
        from core.sheets import showCrashReportSheet
        sheetOpen = True
        if not showCrashReportSheet(errorLine, diagnostics, onSent, onDismiss, manual, fullLog, addInfoCode, addInfoStatus):
            sheetOpen = False
            e("[crashreport] sheet unavailable, cooldown not started")
        else:
            pendingSignature = signatureLocal(errorLine)
            pendingManual = manual
            if not manual:
                lastShownLocal[pendingSignature] = time.time()
                recordShown(pendingSignature)
    except Exception as ex:
        sheetOpen = False
        e(f"[crashreport] sheet failed: {ex}")


def onSent(value):
    global sheetOpen, pendingSignature, pendingManual
    if not const.lifecycleCurrent(lifecycleGeneration):
        i("[memory] crash sent callback stale skipped")
        sheetOpen = False
        pendingSignature = None
        pendingManual = False
        return
    sheetOpen = False
    pendingManual = False
    parts = str(value).split("\n", 2)
    bugId = parts[0]
    botStart = len(parts) > 1 and parts[1] == "1"
    photoPath = parts[2] if len(parts) > 2 else ""
    now = time.time()
    try:
        if pendingSignature is not None:
            keys = reportedKeys()
            key = reportedKey(pendingSignature)
            if key not in keys:
                keys.append(key)
            settings.set("crash_report_reported", keys[-MAX_REPORTED_KEPT:])
        pendingSignature = None
    except Exception:
        pass
    try:
        settings.set("crash_report_sent_at", sentTimes() + [now])
        settings.set("crash_report_last_sent", now)
    except Exception:
        pass
    if bugId:
        label = getString("bug_report_sent_id", "Bug report #{id} sent").replace("{id}", str(bugId))
    else:
        label = getString("bug_report_sent", "Bug report sent")
    def showBulletin():
        try:
            from ui.bulletin import BulletinHelper
            BulletinHelper.show_success(label)
            i(f"[crashreport] bulletin shown bug={bugId}")
        except Exception as ex:
            e(f"[crashreport] bulletin failed: {ex}")
    def scheduleBulletin():
        from android_utils import run_on_ui_thread
        run_on_ui_thread(showBulletin)
    threading.Timer(0.35, scheduleBulletin).start()
    i(f"[crashreport] bulletin scheduled delay_ms=350 bug={bugId}")
    if botStart:
        try:
            doneKey = "bot_start_done"
            if not settings.get(doneKey, False):
                threading.Thread(target=botStartLocal, args=(doneKey,), daemon=True).start()
        except Exception:
            pass
    if photoPath:
        try:
            threading.Thread(target=sendScreenshot, args=(bugId, photoPath), daemon=True).start()
        except Exception:
            pass


def sendScreenshot(bugId, path):
    try:
        if not bugId:
            return
        endpoint = base64.b64decode(const.bugReportEndpoint).decode("ascii")
        cls = sheetClass("com.quanta.core.QuantaTelegram$CrashReportSheet")
        call(cls, "uploadPhoto", ("java.lang.String", "java.lang.String"),
             endpoint + "/" + str(bugId) + "/photo", path)
        i(f"[screenshot] sent for bug #{bugId}")
    except Exception as ex:
        w(f"[screenshot] send failed for bug #{bugId}: {ex}")
    finally:
        try:
            os.remove(path)
        except Exception:
            pass


def botStartLocal(doneKey):
    try:
        from org.telegram.messenger import UserConfig
        cls = sheetClass("com.quanta.core.QuantaTelegram$BotStart")
        result = call(cls, "startBot", ("int",), UserConfig.selectedAccount)
        if str(result) in ("ok", "delete_failed", "timeout"):
            settings.set(doneKey, True)
            i(f"[botstart] handshake done: {result}")
        else:
            w(f"[botstart] handshake failed: {result}")
    except Exception as ex:
        w(f"[botstart] handshake failed: {ex}")


def onDismiss():
    global sheetOpen, pendingSignature, pendingManual
    if not const.lifecycleCurrent(lifecycleGeneration):
        i("[memory] crash dismiss callback stale skipped")
    if pendingSignature is not None and not pendingManual:
        try:
            keys = storedKeys("crash_report_dismissed")
            key = reportedKey(pendingSignature)
            if key not in keys:
                keys.append(key)
            settings.set("crash_report_dismissed",
                         keys[-MAX_REPORTED_KEPT:])
            i("[crashreport] auto sheet dismissed persisted build="
              + str(const.__build__))
        except Exception as ex:
            e(f"[crashreport] dismissed persist failed: {ex}")
    sheetOpen = False
    pendingSignature = None
    pendingManual = False
