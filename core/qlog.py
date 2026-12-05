import os
import threading
import time
from collections import deque

TAG = "Quanta!"

lock = threading.Lock()
debugEnabled = False
pluginRef = None
errorLines = deque(maxlen=50)
crashRecords = deque(maxlen=20)
logLines = deque(maxlen=20000)
logPath = None
MAX_FILE_BYTES = 1000000
TRUNC_KEEP_BYTES = 500000
LOG_MAX_AGE_SEC = 86400


def init(plugin):
    global pluginRef
    with lock:
        pluginRef = plugin


def clear():
    global pluginRef
    with lock:
        pluginRef = None


def setDebug(enabled):
    global debugEnabled
    with lock:
        debugEnabled = bool(enabled)


def logFile():
    global logPath
    if logPath is not None:
        return logPath
    try:
        from file_utils import get_files_dir
        base = get_files_dir()
        if not base:
            return None
        d = os.path.join(base, "quanta")
        os.makedirs(d, exist_ok=True)
        logPath = os.path.join(d, "logs.txt")
        oldPath = os.path.join(d, "latestlog.txt")
        if os.path.exists(oldPath) and not os.path.exists(logPath):
            try:
                os.rename(oldPath, logPath)
            except Exception:
                pass
        return logPath
    except Exception:
        return None


def deleteIfStale(path):
    try:
        if os.path.exists(path) and time.time() - os.path.getmtime(path) > LOG_MAX_AGE_SEC:
            os.remove(path)
    except Exception:
        pass


def appendFile(lines):
    try:
        path = logFile()
        if path is None:
            return
        deleteIfStale(path)
        if os.path.exists(path) and os.path.getsize(path) > MAX_FILE_BYTES:
            with open(path, "rb") as f:
                f.seek(-TRUNC_KEEP_BYTES, os.SEEK_END)
                tail = f.read()
            with open(path, "wb") as f:
                f.write(b"[log rotated]\n")
                f.write(tail)
        with open(path, "a", encoding="utf-8") as f:
            for line in lines:
                f.write(line + "\n")
    except Exception:
        pass


def getLogLines():
    with lock:
        return list(logLines)


def getLogPath():
    return logFile()


def clearLog():
    with lock:
        logLines.clear()
        errorLines.clear()
        crashRecords.clear()
        try:
            path = logFile()
            if path is not None:
                with open(path, "w", encoding="utf-8") as f:
                    f.write("")
        except Exception:
            pass


def emit(level, msg):
    with lock:
        plugin = pluginRef
        debug = debugEnabled
    stamp = time.strftime("%H:%M:%S", time.localtime())
    line = f"{stamp} [{level}] {msg}"
    with lock:
        logLines.append(line)
        if level == "ERROR":
            errorLines.append((time.time(), msg))
        appendFile([line])
    if not debug:
        return
    text = f"[{TAG}][{level}] {msg}"
    if plugin:
        try:
            plugin.log(text)
            return
        except Exception:
            pass
    print(text)


def recordCrash(label, exc):
    import traceback
    try:
        tb = traceback.format_exc()
    except Exception:
        tb = ""
    stamp = time.strftime("%H:%M:%S", time.localtime())
    line = f"{stamp} [CRASH] {label}: {exc}"
    with lock:
        crashRecords.append({"time": time.time(), "label": label, "exc": str(exc), "tb": tb})
        logLines.append(line)
        fileLines = [line]
        if tb:
            fileLines.extend(tb.rstrip("\n").split("\n"))
        appendFile(fileLines)


def getErrorLines():
    with lock:
        return list(errorLines)


def getCrashRecords():
    with lock:
        return list(crashRecords)


def d(msg):
    emit("DEBUG", msg)


def i(msg):
    emit("INFO", msg)


def w(msg):
    emit("WARN", msg)


def e(msg):
    emit("ERROR", msg)
