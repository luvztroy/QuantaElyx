import os
import shutil
import sys
import threading
import time

KILL_NAMES = ("quanta_kill", "quanta_kill.txt")
WATCHDOG_TIMEOUT = 120
KNOWN_PKGS = ("com.exteragram.messenger", "com.radolyn.ayugram", "org.telegram.messenger", "org.telegram.messenger.web", "com.exteraless.app")
SDCARD_BASES = ("/sdcard", "/storage/emulated/0")
clientPkg = None
clientPkgRetryAt = 0.0
candidateCache = None
lastCheckAt = 0.0


def clientPackage():
    global clientPkg, clientPkgRetryAt
    if clientPkg:
        return clientPkg
    if time.monotonic() < clientPkgRetryAt:
        return ""
    clientPkgRetryAt = time.monotonic() + 5
    try:
        from org.telegram.messenger import ApplicationLoader
        ctx = ApplicationLoader.applicationContext
        if ctx is not None:
            pkg = ctx.getPackageName()
            if pkg:
                clientPkg = str(pkg)
    except Exception:
        pass
    return clientPkg or ""


def probePkgs():
    runtime = clientPackage()
    return [runtime, *(pkg for pkg in KNOWN_PKGS if pkg != runtime)] if runtime else list(KNOWN_PKGS)


def spec_origin(mod):
    try:
        spec = getattr(mod, "__spec__", None)
        return getattr(spec, "origin", "") or ""
    except Exception:
        return ""


def module_file(mod):
    try:
        g = getattr(mod, "__dict__", {}) or {}
        path = g.get("__file__") or spec_origin(mod)
        return str(path) if path else ""
    except Exception:
        return ""


def plugin_dirLocal():
    for load in (lambda: __import__("elyx").get_environment().get("assets"),
                 lambda: __import__("elyx").assets):
        try:
            dir_path = getattr(load(), "dir_path", None)
            if dir_path:
                parent = getattr(dir_path, "parent", None)
                return str(parent) if parent else os.path.dirname(str(dir_path))
        except Exception:
            pass
    try:
        for mod in list(sys.modules.values()):
            path = module_file(mod) if mod is not None else ""
            if "ElyxPlugins" in path and "quanta" in path:
                return os.path.dirname(path)
        for entry in sys.path:
            if entry and "ElyxPlugins" in entry and "quanta" in entry:
                return entry
        for pkg in probePkgs():
            cand = os.path.join("/data/user/0", pkg, "files", "plugins", "ElyxPlugins", "quanta")
            if os.path.isdir(cand):
                return cand
    except Exception:
        pass
    return ""


def rootsLocal(plugin_dir=""):
    roots = {"plugins_dir": "", "pkg_dir": "", "app_files": "", "pkg_name": ""}
    here = plugin_dir or plugin_dirLocal()
    if not here:
        return roots
    roots["pkg_dir"] = here
    parts = here.split(os.sep)
    try:
        if "ElyxPlugins" in parts:
            idx = parts.index("ElyxPlugins")
            roots["plugins_dir"] = os.sep.join(parts[:idx])
        else:
            roots["plugins_dir"] = os.path.dirname(here)
        if roots["plugins_dir"]:
            roots["app_files"] = os.path.dirname(roots["plugins_dir"])
        if len(parts) > 4 and parts[1] == "data" and parts[2] == "user" and parts[3] == "0":
            roots["pkg_name"] = parts[4]
        elif "files" in parts:
            fi = parts.index("files")
            if fi > 0:
                roots["pkg_name"] = parts[fi - 1]
    except Exception:
        pass
    return roots


def kill_candidates():
    global candidateCache
    runtime = clientPackage()
    if candidateCache is not None and candidateCache[0] == runtime:
        return candidateCache[1]
    dirs = []
    for pkg in probePkgs():
        for base in SDCARD_BASES:
            dirs.append(os.path.join(base, "Android", "data", pkg, "files"))
            dirs.append(os.path.join(base, "Android", "data", pkg, "files", "Telegram", "Telegram Documents"))
    for base in SDCARD_BASES:
        dirs.append(os.path.join(base, "Download"))
        dirs.append(os.path.join(base, "Telegram", "Telegram Documents"))
    candidates = [os.path.join(d, name) for d in dict.fromkeys(dirs) for name in KILL_NAMES]
    candidateCache = (runtime, candidates)
    return candidates


def removeLocal(path):
    if not path:
        return
    try:
        if os.path.isdir(path) and not os.path.islink(path):
            shutil.rmtree(path, ignore_errors=True)
        elif os.path.exists(path) or os.path.islink(path):
            os.remove(path)
    except Exception:
        pass


def remove_named(parent, prefix):
    if not parent:
        return
    try:
        names = os.listdir(parent)
    except Exception:
        return
    prefix = prefix.lower()
    for name in names:
        if name.lower().startswith(prefix):
            removeLocal(os.path.join(parent, name))


def wipe_quanta_files():
    roots = rootsLocal()
    plugins_dir = roots.get("plugins_dir")
    app_files = roots.get("app_files")
    if plugins_dir:
        removeLocal(os.path.join(plugins_dir, "quanta.py"))
        removeLocal(os.path.join(plugins_dir, "quanta.py.bak"))
        removeLocal(roots.get("pkg_dir"))
        removeLocal(os.path.join(plugins_dir, "elyx_local_libs", "quanta"))
        remove_named(os.path.join(plugins_dir, "archives"), "quanta")
        remove_named(os.path.join(plugins_dir, "__pycache__"), "quanta")
    if app_files:
        removeLocal(os.path.join(app_files, "quanta"))
        remove_named(os.path.join(os.path.dirname(app_files), "shared_prefs"), "quanta")


def find_kill_file():
    for path in kill_candidates():
        try:
            if os.path.isfile(path):
                return path
        except Exception:
            pass
    return None


def check_or_raise():
    global lastCheckAt
    now = time.time()
    if now - lastCheckAt < 2.0:
        return None
    lastCheckAt = now
    kill = find_kill_file()
    if kill is None:
        return None
    wipe_quanta_files()
    removeLocal(kill)
    raise RuntimeError("Quanta kill-switch triggered, plugin files deleted")


def arm_watchdog(timeout=WATCHDOG_TIMEOUT):
    done = threading.Event()

    def watch():
        if done.wait(timeout):
            return
        try:
            wipe_quanta_files()
        except Exception:
            pass

    threading.Thread(target=watch, daemon=True).start()
    return done


def clearCaches():
    global clientPkg, clientPkgRetryAt, candidateCache, lastCheckAt
    clientPkg = None
    clientPkgRetryAt = 0.0
    candidateCache = None
    lastCheckAt = 0.0
