import json
import threading

lock = threading.Lock()
pluginRef = None
crashCallback = None
pendingCrash = None
debugEnabled = False
disabled = False
loading = False
bootstrap = []
CRASH_SKIP_PREFIXES = ("[community]", "[crashreport]", "[dexstore]", "[dexsheet]")


def javaLog(name, sig=(), *args):
    global loading
    if loading:
        raise RuntimeError("log bridge loading")
    loading = True
    try:
        from core.javaClient import javaCall
        result = javaCall("com.quanta.core.QuantaLog", name, sig, *args)
        if bootstrap:
            lines = bootstrap[:]
            del bootstrap[:]
            for level, msg in lines:
                javaCall("com.quanta.core.QuantaLog", "emitRaw",
                         ("java.lang.String", "java.lang.String"), level, msg)
        return result
    finally:
        loading = False


def setCrashCallback(cb):
    global crashCallback
    crashCallback = cb


def takePendingCrash():
    global pendingCrash
    with lock:
        pending = pendingCrash
        pendingCrash = None
    return pending


def noteCrash(errorLine):
    global pendingCrash
    with lock:
        cb = crashCallback
        if cb is None:
            pendingCrash = errorLine
            return
    try:
        cb(errorLine)
    except Exception:
        pass


def debugLog(text):
    if pluginRef:
        try:
            pluginRef.log(text)
            return
        except Exception:
            pass
    print(text)


def init(plugin):
    global pluginRef, disabled
    pluginRef = plugin
    disabled = False
    try:
        javaLog("initLog")
    except Exception:
        pass


def clear():
    global pluginRef, crashCallback, pendingCrash, debugEnabled, disabled
    try:
        javaLog("stopFlusher")
    except Exception:
        pass
    pluginRef = None
    crashCallback = None
    pendingCrash = None
    debugEnabled = False
    disabled = True
    with lock:
        del bootstrap[:]


def setDebug(enabled):
    global debugEnabled
    debugEnabled = bool(enabled)
    try:
        javaLog("setDebug", ("boolean",), debugEnabled)
    except Exception:
        pass


def emit(level, msg):
    if disabled:
        return
    try:
        javaLog("emitRaw", ("java.lang.String", "java.lang.String"),
                str(level), str(msg))
        return
    except Exception:
        pass
    with lock:
        bootstrap.append((str(level), str(msg)))
        del bootstrap[:-20000]
    if level in ("ERROR", "CRASH") and not str(msg).startswith(CRASH_SKIP_PREFIXES):
        import time
        noteCrash(f"{time.strftime('%H:%M:%S')} [{level}] {msg}")
    if debugEnabled:
        debugLog(f"[Quanta!][{level}] {msg}")


def flushLog():
    try:
        javaLog("flush")
    except Exception:
        pass


def logFile():
    try:
        return str(javaLog("logFilePath") or "") or None
    except Exception:
        return None


def getLogLines():
    try:
        return json.loads(str(javaLog("logLinesJson")))
    except Exception:
        return [f"[{level}] {msg}" for level, msg in bootstrap]


def getErrorLines():
    try:
        return [tuple(pair) for pair in json.loads(str(javaLog("errorLinesJson")))]
    except Exception:
        return []


def getCrashRecords():
    return []


def disable():
    global disabled
    disabled = True
    with lock:
        del bootstrap[:]
    try:
        javaLog("disable")
    except Exception:
        pass


def clearLog():
    global disabled
    disabled = False
    with lock:
        del bootstrap[:]
    try:
        javaLog("clearLog")
    except Exception:
        pass


def d(msg):
    emit("DEBUG", msg)


def i(msg):
    emit("INFO", msg)


def w(msg):
    emit("WARN", msg)


def e(msg):
    emit("ERROR", msg)


def qdexLog(msg, error=False):
    (e if error else i)(msg)
    try:
        from android_utils import log
        log(msg)
    except Exception:
        pass
