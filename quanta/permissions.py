import hashlib
import json
import os
import stat as statmod
import threading
import time
import store as settings

from core.dexloader import loadClass
from core.qlog import e, i

UI = "ui"
MESSAGES_READ = "messages.read"
MESSAGES_SEND = "messages.send"
NETWORK = "network"
FILES = "files"
INTENTS = "intents"
HOOKS = "hooks"
NATIVE = "native"

ALL = [UI, MESSAGES_READ, MESSAGES_SEND, NETWORK, FILES, INTENTS, HOOKS, NATIVE]
REQUESTABLE = ALL[1:]
DANGEROUS = (HOOKS, NATIVE)

ISOLATED = 0
GATED = 1
TRUSTED = 2

methods = None
loadFailed = False

MASTER_KEY = "plugin_permissions_enabled"
DISABLE_BY_DEFAULT_KEY = "perm_disable_access_by_default"
BLOCK_NATIVE_BY_DEFAULT_KEY = "perm_block_native_by_default"
INSTALL_WARN_KEY = "perm_install_warn"
masterSwitchOn = False

_quantaPluginFile = None


def setMasterEnabled(value):
    if not _mutationCallerOk():
        return
    global masterSwitchOn
    masterSwitchOn = bool(value)


def masterOn():
    if not masterSwitchOn:
        return False
    try:
        from core.flags import enabled
        return enabled("plugin_permissions")
    except Exception:
        return True


def backend():
    global methods, loadFailed
    if methods is not None:
        return methods
    try:
        from org.telegram.messenger import ApplicationLoader
        ctx = ApplicationLoader.applicationContext
        if not ctx:
            return None
        from core.dexstore import isReady
        from core.const import dex
        if not isReady(dex):
            return None
        from java import jclass
        appLoader = ctx.getClass().getClassLoader()
        cls = loadClass("classes11.dex", "com.quanta.plugins.QuantaPermissions", appLoader)
        String = jclass("java.lang.String").getClass()
        Context = jclass("android.content.Context").getClass()
        Integer = jclass("java.lang.Integer")
        m = {
            "init": cls.getMethod("init", Context),
            "getStoredCsv": cls.getMethod("getStoredCsv", String),
            "setGranted": cls.getMethod("setGranted", String, String),
            "grant": cls.getMethod("grant", String, String),
            "revoke": cls.getMethod("revoke", String, String),
            "getEffectiveCsv": cls.getMethod("getEffectiveCsv", String),
            "getLevel": cls.getMethod("getLevel", String),
            "setLevel": cls.getMethod("setLevel", String, Integer.TYPE),
            "has": cls.getMethod("has", String, String),
            "check": cls.getMethod("check", String, String),
            "deny": cls.getMethod("deny", String, String),
            "isDenied": cls.getMethod("isDenied", String, String),
            "clear": cls.getMethod("clear", String),
            "getFingerprint": cls.getMethod("getFingerprint", String),
            "setFingerprint": cls.getMethod("setFingerprint", String, String),
            "pushCurrent": cls.getMethod("pushCurrent", String),
            "popCurrent": cls.getMethod("popCurrent"),
            "currentPlugin": cls.getMethod("currentPlugin"),
            "Integer": Integer,
        }
        m["init"].invoke(None, ctx)
        methods = m
        return m
    except Exception as ex:
        if not loadFailed:
            loadFailed = True
            e(f"permissions: backend load failed: {ex}")
        return None


def parseCsv(csv):
    if not csv:
        return []
    return [part.strip() for part in str(csv).split(",") if part.strip()]


def invokeVoid(name, *args):
    m = backend()
    if m is not None:
        m[name].invoke(None, *args)


def stored(pluginId):
    m = backend()
    if m is None:
        return None
    raw = m["getStoredCsv"].invoke(None, pluginId)
    if raw is None:
        return None
    return parseCsv(raw)


def setGranted(pluginId, perms):
    if not _mutationCallerOk():
        return
    invokeVoid("setGranted", pluginId, ",".join(perms))


def grant(pluginId, perm):
    if not _mutationCallerOk():
        return
    invokeVoid("grant", pluginId, perm)


def revoke(pluginId, perm):
    if not _mutationCallerOk():
        return
    invokeVoid("revoke", pluginId, perm)


def effective(pluginId):
    m = backend()
    if m is None:
        return [UI]
    return parseCsv(m["getEffectiveCsv"].invoke(None, pluginId))


def getLevel(pluginId):
    if not masterOn():
        return TRUSTED
    m = backend()
    if m is None:
        return ISOLATED
    try:
        return int(m["getLevel"].invoke(None, pluginId))
    except Exception:
        return ISOLATED


def setLevel(pluginId, level):
    if not _mutationCallerOk():
        return
    m = backend()
    if m is not None:
        m["setLevel"].invoke(None, pluginId, m["Integer"](int(level)))


def checkPermission(pluginId, perm):
    if not masterOn():
        return True
    m = backend()
    if m is None:
        return perm == UI
    try:
        return bool(m["check"].invoke(None, pluginId, perm))
    except Exception:
        return perm == UI


def deny(pluginId, perm):
    if not _mutationCallerOk():
        return
    invokeVoid("deny", pluginId, perm)


def isDenied(pluginId, perm):
    if not masterOn():
        return False
    m = backend()
    if m is None:
        return False
    return bool(m["isDenied"].invoke(None, pluginId, perm))


def clear(pluginId):
    if not _mutationCallerOk():
        return
    invokeVoid("clear", pluginId)


def scan_signature(path):
    sig = scanSignature(path)
    if sig is None:
        return None
    if isinstance(sig[0], tuple):
        return ";".join(":".join(str(part) for part in entry) for entry in sig)
    return ":".join(str(part) for part in sig)


def storedFingerprint(pluginId):
    m = backend()
    if m is None:
        return None
    return m["getFingerprint"].invoke(None, pluginId)


def setFingerprint(pluginId, fingerprint):
    if not _mutationCallerOk():
        return
    if fingerprint:
        invokeVoid("setFingerprint", pluginId, fingerprint)


def scanFiles(path):
    if os.path.isdir(path):
        out = []
        for root, dirs, files in os.walk(path):
            dirs[:] = [d for d in dirs if d != "__pycache__"]
            for fn in files:
                out.append(os.path.join(root, fn))
        return out
    return [path]


def scanSignature(path):
    def entry(fp):
        st = os.stat(fp)
        digest = "big"
        if statmod.S_ISREG(st.st_mode):
            h = hashlib.sha256()
            with open(fp, "rb") as fh:
                while True:
                    chunk = fh.read(65536)
                    if not chunk:
                        break
                    h.update(chunk)
            digest = h.hexdigest()[:16]
        return (st.st_size, digest)

    try:
        if os.path.isdir(path):
            sig = []
            for fp in scanFiles(path):
                sig.append((os.path.basename(fp),) + entry(fp))
            return tuple(sorted(sig)) if sig else None
        return entry(path)
    except Exception:
        return None


engineStatementPerms = {
    "network": NETWORK,
    "webview_bridge": NETWORK,
    "device_id_upload": NETWORK,
    "traffic_interception": NETWORK,
    "files": FILES,
    "telegram_files": FILES,
    "exfiltrate_files": FILES,
    "media_library": FILES,
    "messages_read": MESSAGES_READ,
    "exfiltrate_messages": MESSAGES_READ,
    "telegram_leak": MESSAGES_READ,
    "contacts": MESSAGES_READ,
    "typed_text": MESSAGES_READ,
    "notifications": MESSAGES_READ,
    "session_data": MESSAGES_READ,
    "telegram_api": MESSAGES_READ,
    "sensitive_requests": MESSAGES_READ,
    "intercepts_requests": MESSAGES_READ,
    "session_via_telegram": MESSAGES_READ,
    "messages_send": MESSAGES_SEND,
    "messages_delete": MESSAGES_SEND,
    "forward_messages": MESSAGES_SEND,
    "java_hooks": HOOKS,
    "intents": INTENTS,
    "native_code": NATIVE,
}

engineScanCache = {}
scanCacheLock = threading.Lock()
scanCacheLoaded = False


def scanCachePath():
    try:
        from file_utils import get_files_dir
        base = get_files_dir()
        if not base:
            return None
        return os.path.join(base, "quanta", "scan_cache.json")
    except Exception:
        return None


def scanCacheLoad():
    global scanCacheLoaded
    if scanCacheLoaded:
        return
    with scanCacheLock:
        if scanCacheLoaded:
            return
        try:
            path = scanCachePath()
            if not path or not os.path.exists(path):
                return
            with open(path) as f:
                data = json.load(f)
            if not isinstance(data, dict):
                return
            entries = data.get("entries")
            if not isinstance(entries, list):
                return
            loaded = 0
            for entry in entries:
                if not isinstance(entry, dict):
                    continue
                entryPath = entry.get("path")
                sig = entry.get("sig")
                rows = entry.get("rows")
                if not isinstance(entryPath, str) or not isinstance(sig, list) or not isinstance(rows, list):
                    continue
                if sig and isinstance(sig[0], list):
                    sigKey = tuple(tuple(part) for part in sig)
                elif len(sig) == 2:
                    sigKey = tuple(sig)
                else:
                    continue
                engineScanCache[(entryPath, sigKey)] = [tuple(row) for row in rows if isinstance(row, list) and len(row) == 4]
                loaded += 1
            i(f"[permissions] scan cache loaded: {loaded} entries @ {path}")
        except Exception as ex:
            e(f"[permissions] scan cache load failed, starting empty: {ex}")
        finally:
            scanCacheLoaded = True


def scanCacheSave():
    if not scanCacheLoaded:
        return
    try:
        path = scanCachePath()
        if not path:
            return
        with scanCacheLock:
            entries = [{"path": key[0], "sig": key[1], "rows": value} for key, value in engineScanCache.items()]
            os.makedirs(os.path.dirname(path), exist_ok=True)
            tmp = path + ".tmp"
            with open(tmp, "w") as f:
                f.write(json.dumps({"entries": entries}))
            os.replace(tmp, path)
        i(f"[permissions] scan cache saved: {len(entries)} entries @ {path}")
    except Exception as ex:
        e(f"[permissions] scan cache save failed: {ex}")


def scanCachePut(key, rows):
    engineScanCache[key] = list(rows)
    for oldKey in [k for k in engineScanCache if k[0] == key[0] and k != key]:
        del engineScanCache[oldKey]
    scanCacheSave()


def rowsToNeeds(rows):
    return {engineStatementPerms[row[0]] for row in rows if row[0] in engineStatementPerms}


def engineReportRows(result):
    try:
        if result is None:
            e("[permissions] engine analysis returned no result")
            return None
        from java import jclass
        analyzerCls = jclass("com.exteragram.messenger.plugins.analyzer.PluginAnalyzer")
        status = result.getStatus()
        if status != analyzerCls.STATUS_DONE:
            try:
                msg = result.getMessage()
            except Exception:
                msg = None
            e(f"[permissions] engine analysis status {status}: {msg}")
            return None
        report = result.getReport()
        if report is None:
            e("[permissions] engine analysis done but report is None")
            return None
        try:
            catalog = report.getCatalog()
        except Exception:
            catalog = None
        if catalog is None:
            try:
                catalog = jclass("com.exteragram.messenger.plugins.analyzer.AnalysisCatalog").Companion.getBundled()
            except Exception:
                catalog = None
        rows = []
        stmts = report.getStatements()
        for idx in range(stmts.size()):
            stmt = stmts.get(idx)
            if catalog is not None:
                try:
                    name = str(catalog.name(stmt))
                    desc = str(catalog.description(stmt))
                except Exception:
                    name = str(stmt.getTitle())
                    desc = ""
            else:
                name = str(stmt.getTitle())
                desc = ""
            rows.append((str(stmt.getId()), int(stmt.getSeverity()), name, desc))
        return rows
    except Exception as ex:
        e(f"[permissions] engine report parse failed: {ex}")
        return None


def engineAnalysisNeeds(pid, path):
    if not pid or not path or not os.path.isfile(path):
        e(f"[permissions] engine analysis skipped, no file for {pid}: {path}")
        return None
    scanCacheLoad()
    sig = scanSignature(path)
    if sig is None:
        e(f"[permissions] engine analysis skipped, no signature for {pid}")
        return None
    key = (str(path), sig)
    if key in engineScanCache:
        cached = engineScanCache[key]
        return rowsToNeeds(cached) if cached is not None else None
    try:
        from java import jclass
        analyzerCls = jclass("com.exteragram.messenger.plugins.analyzer.PluginAnalyzer")
        requestCls = jclass("com.exteragram.messenger.plugins.analyzer.PluginAnalyzer$Request")
    except Exception as ex:
        e(f"[permissions] engine analyzer unavailable: {ex}")
        return None
    event = threading.Event()
    holder = []
    try:
        from extera_utils.classes import Base, java_subclass, joverride
        Object = jclass("java.lang.Object")
        Function1 = jclass("kotlin.jvm.functions.Function1")

        @java_subclass(Object, Function1)
        class EngineCallback(Base):
            @joverride("invoke", ["java.lang.Object"])
            def invoke(self, result):
                try:
                    rows = engineReportRows(result)
                    if rows is not None:
                        scanCachePut(key, rows)
                        needs = rowsToNeeds(rows)
                        holder.append(needs)
                        i(f"[permissions] engine analysis cached for {pid}: {sorted(needs)}")
                except Exception:
                    pass
                finally:
                    event.set()
                return None

        javaCallback = EngineCallback.new_instance().java
    except Exception as ex:
        e(f"[permissions] engine callback build failed: {ex}")
        return None
    try:
        request = requestCls(str(path), os.path.basename(str(path)), None, True)
        analyzerCls.INSTANCE.analyze(request, javaCallback)
    except Exception as ex:
        e(f"[permissions] engine analyze call failed: {ex}")
        return None
    if not event.wait(15):
        i(f"[permissions] engine analysis timed out for {pid}")
        return None
    if not holder:
        e(f"[permissions] engine analysis for {pid} finished with no result")
        return None
    i(f"[permissions] engine analysis for {pid}: {sorted(holder[0])}")
    return holder[0]


def cachedRows(pid, path):
    if not pid or not path or not os.path.isfile(path):
        return None
    scanCacheLoad()
    sig = scanSignature(path)
    if sig is None:
        return None
    cached = engineScanCache.get((str(path), sig))
    return list(cached) if cached is not None else None


def prefetchNeeds(pid, path, onDone=None, plugin=None):
    rows = cachedRows(pid, path)
    cached = rowsToNeeds(rows) if rows is not None else None
    if cached is not None:
        if onDone is not None and not getattr(plugin, "closed", False):
            try:
                onDone(cached)
            except Exception:
                pass
        return cached

    def run():
        result = None
        try:
            result = engineAnalysisNeeds(pid, path)
        except Exception as ex:
            e(f"[permissions] engine prefetch failed for {pid}: {ex}")
        if onDone is not None and not getattr(plugin, "closed", False):
            try:
                onDone(result)
            except Exception:
                pass

    try:
        threading.Thread(target=run, daemon=True).start()
    except Exception as ex:
        e(f"[permissions] engine prefetch start failed for {pid}: {ex}")
    return None


def _quantaPluginFilePath():
    global _quantaPluginFile
    if _quantaPluginFile is not None:
        return _quantaPluginFile
    try:
        from com.exteragram.messenger.plugins import PluginsController
        qpath = PluginsController.getInstance().getPluginPath("quanta")
        if qpath:
            _quantaPluginFile = str(qpath)
    except Exception:
        pass
    return _quantaPluginFile


def isQuantaFile(path):
    try:
        qfile = _quantaPluginFilePath()
        if not path or not isinstance(path, str):
            return False
        norm = path.replace("\\", "/")
        if qfile:
            qf = qfile.replace("\\", "/")
            if norm == qf or norm.startswith(qf.rstrip("/") + "/"):
                return True
        if "/quanta/" in norm:
            return True
        return False
    except Exception:
        return False


def callerFile(frame):
    try:
        g = frame.f_globals
        return g.get("__file__") or getattr(g.get("__spec__"), "origin", "") or ""
    except Exception:
        return ""


def _markCallerOk(funcName):
    try:
        import sys
        caller = sys._getframe(2)
        if caller is None:
            return False
        if caller.f_code.co_name != funcName:
            return False
        return isQuantaFile(callerFile(caller))
    except Exception:
        return False


def _mutationCallerOk():
    try:
        import sys
        caller = sys._getframe(2)
        if caller is None:
            return False
        return isQuantaFile(callerFile(caller))
    except Exception:
        return False


def markPush(pluginId):
    if not _markCallerOk("before_hooked_method"):
        return
    invokeVoid("pushCurrent", pluginId)


def markPop():
    if not _markCallerOk("after_hooked_method"):
        return
    invokeVoid("popCurrent")


def markCurrent():
    m = backend()
    if m is None:
        return None
    try:
        return m["currentPlugin"].invoke(None)
    except Exception:
        return None


loggedFirst = set()


def logUse(pluginId, perm, detail=None):
    if not masterOn():
        return
    try:
        key = (pluginId, perm)
        if key not in loggedFirst:
            loggedFirst.add(key)
            i(f"[PermissionGate] {pluginId} used {perm} (logged)" + (f" {detail}" if detail else ""))
    except Exception:
        pass


def logBlocked(pluginId, perm, detail=None):
    if not masterOn():
        return
    recordBlocked(pluginId, perm)
    try:
        key = (pluginId, perm)
        if key not in loggedFirst:
            loggedFirst.add(key)
            i(f"[PermissionGate] blocked {perm} use by {pluginId}" + (f" {detail}" if detail else ""))
    except Exception:
        pass


blockedCache = {}
blockedFlushAt = {}
BLOCKED_MAX = 5
BLOCKED_FLUSH_SEC = 60


def loadBlocked(pluginId):
    try:
        raw = settings.get(f"perm_blocked_{pluginId}", None)
        if not isinstance(raw, list):
            return []
        return [[entry[0], int(entry[1]), int(entry[2])] for entry in raw if isinstance(entry, list) and len(entry) == 3 and isinstance(entry[0], str)][:BLOCKED_MAX]
    except Exception:
        return []


def recordBlocked(pluginId, perm):
    try:
        now = int(time.time())
        entries = blockedCache.get(pluginId)
        if entries is None:
            entries = blockedCache[pluginId] = loadBlocked(pluginId)
        for entry in entries:
            if entry[0] == perm:
                entry[1] += 1
                entry[2] = now
                break
        else:
            entries.insert(0, [perm, 1, now])
        del entries[BLOCKED_MAX:]
        if now - blockedFlushAt.get(pluginId, 0) >= BLOCKED_FLUSH_SEC:
            blockedFlushAt[pluginId] = now
            settings.set(f"perm_blocked_{pluginId}", [list(entry) for entry in entries], reload_settings=False)
    except Exception:
        pass


def blockedRecords(pluginId):
    entries = blockedCache.get(pluginId)
    if entries is None:
        entries = blockedCache[pluginId] = loadBlocked(pluginId)
    return [tuple(entry) for entry in entries]


def clearBlocked(pluginId, perm):
    try:
        entries = blockedCache.get(pluginId)
        if entries is None:
            entries = blockedCache[pluginId] = loadBlocked(pluginId)
        entries[:] = [entry for entry in entries if entry[0] != perm]
        settings.set(f"perm_blocked_{pluginId}", [list(entry) for entry in entries], reload_settings=False)
    except Exception:
        pass


EXT_ROOTS = ("/storage/", "/sdcard/", "/mnt/sdcard/", "/mnt/media_rw/")


def extPath(p):
    try:
        ap = os.fsdecode(os.fspath(p))
    except Exception:
        return False
    if ".." in ap or not ap.startswith("/"):
        ap = os.path.abspath(ap)
    return ap.startswith(EXT_ROOTS) or ap + "/" in EXT_ROOTS


def installPythonSinks(guard):
    import builtins
    import io
    import socket
    import sys

    origOpen = builtins.open
    origListdir = os.listdir
    origScandir = os.scandir
    origConnect = socket.socket.connect
    origConnectEx = socket.socket.connect_ex

    def callerFrame():
        try:
            return sys._getframe(2)
        except ValueError:
            return None

    def connectDetail(address):
        try:
            if isinstance(address, tuple) and len(address) >= 2:
                return f"{address[0]}:{address[1]}"
            return str(address)
        except Exception:
            return None

    def guardedOpen(file, *args, **kwargs):
        if extPath(file) and not guard(FILES, callerFrame(), str(file)):
            raise PermissionError("Quanta: files permission not granted")
        return origOpen(file, *args, **kwargs)

    def guardedListdir(path="."):
        if extPath(path) and not guard(FILES, callerFrame(), str(path)):
            raise PermissionError("Quanta: files permission not granted")
        return origListdir(path)

    def guardedScandir(path="."):
        if extPath(path) and not guard(FILES, callerFrame(), str(path)):
            raise PermissionError("Quanta: files permission not granted")
        return origScandir(path)

    def guardedConnect(sock, address):
        if not guard(NETWORK, callerFrame(), connectDetail(address)):
            raise OSError("Quanta: network permission not granted")
        return origConnect(sock, address)

    def guardedConnectEx(sock, address):
        if not guard(NETWORK, callerFrame(), connectDetail(address)):
            raise OSError("Quanta: network permission not granted")
        return origConnectEx(sock, address)

    builtins.open = guardedOpen
    io.open = guardedOpen
    os.listdir = guardedListdir
    os.scandir = guardedScandir
    socket.socket.connect = guardedConnect
    socket.socket.connect_ex = guardedConnectEx
    try:
        import ctypes

        origCDLL = ctypes.CDLL

        class GuardedCDLL(origCDLL):
            def __init__(self, name, *args, **kwargs):
                if name and not guard(NATIVE, callerFrame(), os.path.basename(str(name))):
                    raise OSError("Quanta: native permission not granted")
                super().__init__(name, *args, **kwargs)

        ctypes.CDLL = GuardedCDLL
    except Exception as ex:
        e(f"[permissions] install native guard failed: {ex}")
        pass
    return True
