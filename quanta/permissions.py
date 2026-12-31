import os
import sys
import threading
import time

from core import const

from core.dexloader import loadClass
from core.qlog import e, i

UI = "ui"
NETWORK = "network"
FILES = "files"
HOOKS = "hooks"
NATIVE = "native"


methods = None
methodsDex = None
backendFailedAt = {}
sinkGuard = None
sinksInstalled = False
origSinks = {}
guardedSinks = {}
sinkOwnerCache = None

MASTER_KEY = "plugin_permissions_enabled"
INSTALL_WARN_KEY = "perm_install_warn"
masterSwitchOn = False
loggedUses = set()
logMethods = None
logMethodsDex = None

quantaPluginFile = None
quantaPluginPrefix = None
threadPids = {}
threadPidFromFrame = None


def markThread(thread, pid):
    if thread is not None and pid and pid != "quanta":
        key = thread.ident or id(thread)
        if threadPids.get(key) != str(pid):
            threadPids[key] = str(pid)
            i(f"[permv2] thread marked pid={pid} thread={thread.name}")


def threadPid():
    thread = threading.current_thread()
    return threadPids.get(thread.ident) or threadPids.get(id(thread))


def targetPid(thread):
    try:
        target = getattr(thread, "_target", None)
        owner = getattr(target, "__self__", None)
        pid = getattr(owner, "id", None)
        if isinstance(pid, str) and pid:
            return pid
        gid = getattr(target, "__globals__", {}).get("__id__")
        return gid if isinstance(gid, str) and gid else None
    except Exception:
        return None


def scanThreads(pidFromFrame):
    global threadPidFromFrame
    if pidFromFrame is not None:
        threadPidFromFrame = pidFromFrame
    if threadPidFromFrame is None:
        return
    try:
        frames = sys._current_frames()
        for thread in threading.enumerate():
            if thread is threading.main_thread() \
                    or thread is threading.current_thread():
                continue
            if threadPidFromFrame is not None and thread.ident in threadPids:
                continue
            frame = frames.get(thread.ident)
            pid = threadPidFromFrame(frame) if frame is not None else None
            markThread(thread, pid or targetPid(thread))
    except Exception as ex:
        e(f"[permv2] existing thread mark failed: {ex}")


def installThreadSink(pidFromFrame):
    scanThreads(pidFromFrame)
    origStart = sinkOriginal(threading.Thread.start, "Thread.start") \
        or threading.Thread.start

    def guardedStart(thread, _orig=origStart):
        try:
            pid = pidFromFrame(callerFrameForStart()) or threadPid()
            if pid and pid != "quanta":
                target = getattr(thread, "_target", None)
                if target is not None:
                    def markedTarget(*a, _t=target, _pid=pid, **kw):
                        markThread(threading.current_thread(), _pid)
                        return _t(*a, **kw)
                    thread._target = markedTarget
                else:
                    origRun = thread.run

                    def markedRun(_r=origRun, _pid=pid):
                        markThread(threading.current_thread(), _pid)
                        return _r()
                    thread.run = markedRun
        except Exception as ex:
            e(f"[permv2] thread start mark failed: {ex}")
        return _orig(thread)

    markSink("Thread.start", guardedStart, origStart)
    threading.Thread.start = guardedStart


def callerFrameForStart():
    try:
        return sys._getframe(2)
    except ValueError:
        return None


def setMasterEnabled(value):
    if not mutationCallerOk():
        return
    global masterSwitchOn
    masterSwitchOn = bool(value)


def masterOn():
    return masterSwitchOn


def loadBackend(fqcn, names, readyOnly=False):
    from org.telegram.messenger import ApplicationLoader
    ctx = ApplicationLoader.applicationContext
    if not ctx:
        return None, None
    if readyOnly:
        from core.dexloader import isReady
        if not isReady(const.dex):
            return None, None
    from core.javaClient import type as javaType
    cls = loadClass("permissions.dex", fqcn, ctx.getClass().getClassLoader())
    if cls is None:
        return None, None
    string = javaType("java.lang.String")
    types = {"init": (javaType("android.content.Context"),), "check": (string, string),
             "gateUsed": (string, string, string),
             "gateBlocked": (string, string, string)}
    return ctx, {name: cls.getMethod(name, *types.get(name, ())) for name in names}


def backend():
    global methods, methodsDex
    if methods is not None and methodsDex == const.dex:
        return methods
    if time.monotonic() < backendFailedAt.get("backend", 0):
        return None
    methods = None
    try:
        ctx, loaded = loadBackend("com.quanta.permissions.QuantaPermissions",
                                  ("init", "check", "currentPlugin"), True)
        if loaded is None:
            return None
        loaded["init"].invoke(None, ctx)
        methods, methodsDex = loaded, const.dex
        return methods
    except Exception as ex:
        backendFailedAt["backend"] = time.monotonic() + 5
        e(f"permissions: backend load failed: {ex}")
        return None


def checkPermission(pluginId, perm):
    if not masterOn():
        return True
    m = methods if methodsDex == const.dex else backend()
    if m is None:
        return perm == UI
    try:
        return bool(m["check"].invoke(None, pluginId, perm))
    except Exception:
        return perm == UI


scanMethods = None
scanMethodsDex = None


def scanBackend():
    global scanMethods, scanMethodsDex
    if scanMethods is not None and scanMethodsDex == const.dex:
        return scanMethods
    if time.monotonic() < backendFailedAt.get("scan", 0):
        return None
    scanMethods = None
    try:
        _, loaded = loadBackend("com.quanta.permissions.QuantaPermissionsScan",
                                ("clearTransientState",), True)
        if loaded is None:
            return None
        scanMethods, scanMethodsDex = loaded, const.dex
        return scanMethods
    except Exception as ex:
        backendFailedAt["scan"] = time.monotonic() + 5
        e(f"[permissions] scan backend load failed: {ex}")
        return None


def clearTransientState():
    m = scanMethods if scanMethodsDex == const.dex else (None if const.closed else scanBackend())
    if m is None:
        i("[memory] permissions transient clear skipped, scan backend not cached")
        return
    try:
        m["clearTransientState"].invoke(None)
        i("[memory] permissions transient clear ok")
    except Exception as ex:
        e(f"[memory] permissions transient clear failed: {ex}")


def quantaPluginFilePath():
    global quantaPluginFile, quantaPluginPrefix
    if quantaPluginFile is not None:
        return quantaPluginFile
    try:
        from com.exteragram.messenger.plugins import PluginsController
        qpath = PluginsController.getInstance().getPluginPath("quanta")
        if qpath:
            quantaPluginFile = str(qpath).replace("\\", "/")
            quantaPluginPrefix = quantaPluginFile.rstrip("/") + "/"
    except Exception:
        pass
    return quantaPluginFile


def isQuantaFile(path):
    try:
        if not path or not isinstance(path, str):
            return False
        norm = path.replace("\\", "/")
        qfile = quantaPluginFilePath()
        if qfile:
            root = qfile.rsplit("/", 1)[0]
            return norm == qfile or norm.startswith(root + "/quanta/") \
                or norm.startswith(root + "/ElyxPlugins/quanta/")
        return "/ElyxPlugins/quanta/" in norm or norm.endswith("/plugins/quanta.py")
    except Exception:
        return False


def callerFile(frame):
    try:
        g = frame.f_globals
        return g.get("__file__") or getattr(g.get("__spec__"), "origin", "") or ""
    except Exception:
        return ""


def mutationCallerOk():
    try:
        caller = sys._getframe(2)
        if caller is None:
            return False
        return isQuantaFile(callerFile(caller))
    except Exception:
        return False


def markCurrent():
    m = methods if methodsDex == const.dex else backend()
    if m is None:
        return None
    try:
        return m["currentPlugin"].invoke(None)
    except Exception:
        return None


def logBackend():
    global logMethods, logMethodsDex
    if logMethods is not None and logMethodsDex == const.dex:
        return logMethods
    if time.monotonic() < backendFailedAt.get("log", 0):
        return None
    try:
        _, loaded = loadBackend("com.quanta.permissions.QuantaPermissionsLog",
                                ("gateUsed", "gateBlocked"))
        if loaded is None:
            return None
        logMethods, logMethodsDex = loaded, const.dex
        return logMethods
    except Exception:
        backendFailedAt["log"] = time.monotonic() + 5
        return None


def logUse(pluginId, perm, detail=None):
    key = (str(pluginId), str(perm))
    if key in loggedUses:
        return
    methods = logBackend()
    if methods is not None:
        loggedUses.add(key)
        methods["gateUsed"].invoke(
            None, key[0], key[1],
            None if detail is None else str(detail))


def logBlocked(pluginId, perm, detail=None):
    methods = logBackend()
    if methods is not None:
        methods["gateBlocked"].invoke(
            None, str(pluginId), str(perm),
            None if detail is None else str(detail))


EXT_ROOTS = ("/storage/", "/sdcard/", "/mnt/sdcard/", "/mnt/media_rw/")


def extPath(p):
    try:
        ap = os.fsdecode(os.fspath(p))
    except Exception:
        return False
    if ap.startswith(EXT_ROOTS):
        return ".." not in ap or os.path.abspath(ap).startswith(EXT_ROOTS)
    if ".." in ap or not ap.startswith("/"):
        ap = os.path.abspath(ap)
        return ap.startswith(EXT_ROOTS) or ap + "/" in EXT_ROOTS
    return ap + "/" in EXT_ROOTS


def currentGuard(cap, frame, detail=None):
    if sinkGuard is None:
        return True
    return sinkGuard(cap, frame, detail)


def markSink(name, guarded, orig):
    try:
        guarded._quantaSinkName = name
        guarded._quantaSinkOriginal = orig
    except Exception:
        pass
    origSinks[name] = orig
    guardedSinks[name] = guarded
    return guarded


def sinkOriginal(current, name):
    if getattr(current, "_quantaSinkName", None) == name:
        return getattr(current, "_quantaSinkOriginal", None)
    return None


def uninstallPythonSinks():
    global sinkGuard, sinksInstalled, sinkOwnerCache
    sinkGuard = None
    restored = []
    kept = []
    try:
        for name, owner, attr in sinkOwners():
            current = getattr(owner, attr, None)
            orig = origSinks.get(name)
            if orig is None:
                orig = sinkOriginal(current, name)
            if orig is None:
                continue
            if current is guardedSinks.get(name) or sinkOriginal(current, name) is not None:
                setattr(owner, attr, orig)
                restored.append(name)
                guardedSinks.pop(name, None)
                origSinks.pop(name, None)
            else:
                kept.append(name)
    except Exception as ex:
        e(f"[permv2] python sinks uninstall failed: {ex}")
    sinksInstalled = bool(kept)
    if not kept:
        sinkOwnerCache = None
    i(f"[permv2] python sinks uninstall ok restored={restored} keptForeign={kept}")


def sinkOwners():
    global sinkOwnerCache
    if sinkOwnerCache is not None:
        return sinkOwnerCache
    import builtins
    import io
    import socket
    owners = [("open", builtins, "open"), ("io.open", io, "open"),
              ("listdir", os, "listdir"), ("scandir", os, "scandir"),
              ("connect", socket.socket, "connect"),
              ("connect_ex", socket.socket, "connect_ex"),
              ("sendto", socket.socket, "sendto"),
              ("os.open", os, "open"),
              ("system", os, "system"), ("popen", os, "popen"),
              ("posix_spawn", os, "posix_spawn"),
              ("Thread.start", threading.Thread, "start")]
    try:
        import subprocess
        owners.append(("Popen", subprocess, "Popen"))
    except Exception:
        pass
    try:
        import ctypes
        owners.append(("CDLL", ctypes, "CDLL"))
    except Exception:
        pass
    try:
        from base_plugin import BasePlugin
        owners += [(name, BasePlugin, name) for name in
                   ("hook_method", "hook_all_methods", "hook_all_constructors")]
    except Exception:
        pass
    owners = [(name, owner, attr) for name, owner, attr in owners
              if hasattr(owner, attr)]
    if {"Popen", "CDLL", "hook_method"} <= {name for name, _, _ in owners}:
        sinkOwnerCache = owners
    return owners


def repairSinks():
    if not sinksInstalled or const.closed:
        return []
    scanThreads(None)
    replaced = [name for name, owner, attr in sinkOwners()
                if name in guardedSinks
                and getattr(owner, attr, None) is not guardedSinks[name]
                and sinkOriginal(getattr(owner, attr, None), name) is None]
    if replaced:
        e(f"[permv2] integrity python sinks replaced={replaced}")
        for name, owner, attr in sinkOwners():
            if name in replaced:
                setattr(owner, attr, guardedSinks[name])
        i(f"[permv2] integrity python sinks re-armed={replaced}")
    return replaced


def installPythonSinks(guard, pidFromFrame=None):
    global sinkGuard, sinksInstalled
    sinkGuard = guard
    if sinksInstalled and guardedSinks:
        i("[permv2] python sinks install duplicate, guard updated")
        if pidFromFrame is not None:
            installThreadSink(pidFromFrame)
        return True
    import builtins
    import io
    import socket

    currentCore = {"open": builtins.open, "io.open": io.open,
                   "listdir": os.listdir, "scandir": os.scandir,
                   "connect": socket.socket.connect,
                   "connect_ex": socket.socket.connect_ex,
                   "sendto": socket.socket.sendto, "os.open": os.open}
    adopted = {}
    for name, current in currentCore.items():
        orig = sinkOriginal(current, name)
        if orig is not None:
            adopted[name] = markSink(name, current, orig)
    if adopted:
        i(f"[permv2] python sinks adopted existing={sorted(adopted)}")
    origOpen = sinkOriginal(builtins.open, "open") or builtins.open
    origListdir = sinkOriginal(os.listdir, "listdir") or os.listdir
    origScandir = sinkOriginal(os.scandir, "scandir") or os.scandir
    origConnect = sinkOriginal(socket.socket.connect, "connect") or socket.socket.connect
    origConnectEx = sinkOriginal(socket.socket.connect_ex, "connect_ex") or socket.socket.connect_ex
    origSendto = sinkOriginal(socket.socket.sendto, "sendto") or socket.socket.sendto
    origOsOpen = sinkOriginal(os.open, "os.open") or os.open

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

    def fileGuard(orig):
        def guarded(path=".", *args, **kwargs):
            if masterSwitchOn and extPath(path) and sinkGuard is not None and not sinkGuard(FILES, callerFrame(), str(path)):
                raise PermissionError("Quanta: files permission not granted")
            return orig(path, *args, **kwargs)
        return guarded

    def connectGuard(orig):
        def guarded(sock, address):
            if masterSwitchOn and sinkGuard is not None and not sinkGuard(NETWORK, callerFrame(), connectDetail(address)):
                raise OSError("Quanta: network permission not granted")
            return orig(sock, address)
        return guarded

    guardedOpen = adopted.get("open") or markSink("open", fileGuard(origOpen), origOpen)
    markSink("io.open", guardedOpen, origOpen)
    guardedListdir = adopted.get("listdir") or markSink("listdir", fileGuard(origListdir), origListdir)
    guardedScandir = adopted.get("scandir") or markSink("scandir", fileGuard(origScandir), origScandir)
    guardedConnect = adopted.get("connect") or markSink("connect", connectGuard(origConnect), origConnect)
    guardedConnectEx = adopted.get("connect_ex") or markSink("connect_ex", connectGuard(origConnectEx), origConnectEx)

    def sendtoGuard(orig):
        def guarded(sock, data, *args, **kwargs):
            address = args[-1] if args else kwargs.get("address")
            if masterSwitchOn and sinkGuard is not None and not sinkGuard(NETWORK, callerFrame(), connectDetail(address)):
                raise OSError("Quanta: network permission not granted")
            return orig(sock, data, *args, **kwargs)
        return guarded

    guardedSendto = adopted.get("sendto") or markSink("sendto", sendtoGuard(origSendto), origSendto)
    guardedOsOpen = adopted.get("os.open") or markSink("os.open", fileGuard(origOsOpen), origOsOpen)
    builtins.open = guardedOpen
    io.open = guardedOpen
    os.listdir = guardedListdir
    os.scandir = guardedScandir
    socket.socket.connect = guardedConnect
    socket.socket.connect_ex = guardedConnectEx
    socket.socket.sendto = guardedSendto
    os.open = guardedOsOpen

    if pidFromFrame is not None:
        installThreadSink(pidFromFrame)

    def nativeDetail(cmd):
        try:
            if isinstance(cmd, (list, tuple)) and cmd:
                return os.path.basename(str(cmd[0]))
            parts = str(cmd).split()
            return parts[0] if parts else None
        except Exception:
            return None

    def guardedNative(cmd):
        if masterSwitchOn and not currentGuard(NATIVE, callerFrame(), nativeDetail(cmd)):
            raise OSError("Quanta: native permission not granted")

    for sinkName in ("system", "popen", "posix_spawn"):
        if not hasattr(os, sinkName):
            i(f"[permv2] optional sink absent os.{sinkName}, skipped")
            continue
        currentNative = getattr(os, sinkName)
        origNative = sinkOriginal(currentNative, sinkName)
        if origNative is not None:
            markSink(sinkName, currentNative, origNative)
            continue
        origNative = currentNative

        def guardedOsNative(*args, _orig=origNative, **kwargs):
            guardedNative(args[0] if args else None)
            return _orig(*args, **kwargs)

        markSink(sinkName, guardedOsNative, origNative)
        setattr(os, sinkName, guardedOsNative)
    try:
        import subprocess

        if not hasattr(subprocess, "Popen"):
            raise AttributeError("subprocess.Popen absent")
        origPopen = sinkOriginal(subprocess.Popen, "Popen")
        if origPopen is not None:
            markSink("Popen", subprocess.Popen, origPopen)
            raise RuntimeError("adopted existing Popen sink")
        origPopen = subprocess.Popen

        class GuardedPopen(origPopen):
            def __init__(self, args, *a, **kw):
                if masterSwitchOn and not currentGuard(NATIVE, callerFrame(), nativeDetail(args)):
                    raise OSError("Quanta: native permission not granted")
                super().__init__(args, *a, **kw)

        markSink("Popen", GuardedPopen, origPopen)
        subprocess.Popen = GuardedPopen
    except RuntimeError as ex:
        i(f"[permv2] {ex}")
    except Exception as ex:
        e(f"[permissions] install subprocess guard failed: {ex}")
    try:
        import ctypes

        if not hasattr(ctypes, "CDLL"):
            raise AttributeError("ctypes.CDLL absent")
        origCDLL = sinkOriginal(ctypes.CDLL, "CDLL")
        if origCDLL is not None:
            markSink("CDLL", ctypes.CDLL, origCDLL)
            raise RuntimeError("adopted existing CDLL sink")
        origCDLL = ctypes.CDLL

        class GuardedCDLL(origCDLL):
            def __init__(self, name, *args, **kwargs):
                if name and masterSwitchOn and not currentGuard(NATIVE, callerFrame(), os.path.basename(str(name))):
                    raise OSError("Quanta: native permission not granted")
                super().__init__(name, *args, **kwargs)

        markSink("CDLL", GuardedCDLL, origCDLL)
        ctypes.CDLL = GuardedCDLL
    except RuntimeError as ex:
        i(f"[permv2] {ex}")
    except Exception as ex:
        e(f"[permissions] install native guard failed: {ex}")

    try:
        from base_plugin import BasePlugin

        def hookTargetName(target):
            try:
                cls = target.getDeclaringClass()
            except Exception:
                cls = target
            try:
                return str(cls.getName())
            except Exception:
                return None

        def hookAllowed(plugin, target):
            pid = getattr(plugin, "id", None)
            if not masterSwitchOn or not pid or pid == "quanta":
                return True
            name = hookTargetName(target)
            if name and (name.startswith("com.quanta.")
                         or name.startswith("de.robv.android.xposed.XposedBridge")):
                logBlocked(pid, HOOKS, "reflection denylist " + name)
                return False
            if not checkPermission(pid, HOOKS):
                logBlocked(pid, HOOKS, "install hook")
                return False
            logUse(pid, HOOKS, "install hook")
            return True

        for hookName in ("hook_method", "hook_all_methods", "hook_all_constructors"):
            if not hasattr(BasePlugin, hookName):
                i(f"[permv2] optional sink absent {hookName}, skipped")
                continue
            currentHook = getattr(BasePlugin, hookName)
            origHook = sinkOriginal(currentHook, hookName)
            if origHook is not None:
                markSink(hookName, currentHook, origHook)
                continue
            origHook = currentHook

            def guardedHook(plugin, target, *args, _orig=origHook, **kwargs):
                if not hookAllowed(plugin, target):
                    return None
                return _orig(plugin, target, *args, **kwargs)

            markSink(hookName, guardedHook, origHook)
            setattr(BasePlugin, hookName, guardedHook)
        i("[permv2] hook sink installed base_plugin")
    except Exception as ex:
        e(f"[permissions] install hook guard failed: {ex}")
    sinksInstalled = bool(guardedSinks)
    i(f"[permv2] python sinks install ok sinks={sorted(guardedSinks)}")
    return sinksInstalled


def clearCaches():
    global methods, methodsDex, scanMethods, scanMethodsDex
    global logMethods, logMethodsDex, sinkOwnerCache, masterSwitchOn
    methods = None
    methodsDex = None
    scanMethods = None
    scanMethodsDex = None
    logMethods = None
    logMethodsDex = None
    sinkOwnerCache = None
    masterSwitchOn = False
    backendFailedAt.clear()
    loggedUses.clear()
    if sinksInstalled or guardedSinks:
        i("[memory] permissions sink records retained until uninstall")
    else:
        origSinks.clear()
        guardedSinks.clear()
    i("[memory] permissions python caches cleared")
