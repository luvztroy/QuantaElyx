import json
import os
import threading
import time

from core import const
from core.qlog import i, w, e

lock = threading.Lock()
running = False
pending = False
runningOwner = 0
generation = 0
closed = False
appliedVersion = None
appliedLang = None
localesDir = None


def dir():
    global localesDir
    if localesDir is None:
        from core.dexloader import localesDir as loadLocalesDir
        localesDir = loadLocalesDir()
    return localesDir


def localePath(name):
    d = dir()
    return os.path.join(d, name) if d else None


def cachedPath():
    return localePath("locales.dex")


def sidecarPath():
    return localePath("locales.json")


def writeSidecar(version, generation=None):
    path = sidecarPath()
    tmpMeta = path + f".{generation if generation is not None else runGeneration}.tmp"
    with open(tmpMeta, "w", encoding="utf-8") as f:
        json.dump({"version": version}, f)
    os.replace(tmpMeta, path)


def cachedVersion():
    try:
        with open(sidecarPath(), encoding="utf-8") as f:
            return int(json.load(f).get("version") or 0)
    except Exception:
        return 0


def applyBytes(data):
    from core.dexloader import makeLoader, refreshDexStrings, stringsClass
    from java import jclass
    cls = stringsClass()
    if cls is None:
        return False
    from core.utils import selectedLanguage
    cls.getMethod("setLanguage",
                  jclass("java.lang.String").getClass()).invoke(
                      None, selectedLanguage())
    loader = makeLoader(data, None, pin=False)
    method = cls.getMethod("applyOverrides", jclass("java.lang.ClassLoader").getClass())
    if not bool(method.invoke(None, loader)):
        return False
    refreshDexStrings()
    return True


def applyCached():
    path = cachedPath()
    if not path or not os.path.isfile(path):
        return False
    try:
        with open(path, "rb") as f:
            return applyBytes(f.read())
    except Exception as ex:
        e(f"[locales] cached apply failed: {ex}")
        return False


def check(runGeneration=None, lifecycleGeneration=None, downloadDelay=0):
    global appliedVersion, appliedLang
    if runGeneration is None:
        runGeneration = generation
    if lifecycleGeneration is None:
        lifecycleGeneration = const.lifecycleGeneration
    def current():
        return (not closed and runGeneration == generation
                and const.lifecycleCurrent(lifecycleGeneration))
    if not current():
        e("[locales] check stale skipped")
        return False
    try:
        from core.utils import selectedLanguage
        lang = selectedLanguage()
    except Exception:
        lang = None
    cached = cachedVersion()
    if cached != appliedVersion or lang != appliedLang:
        if applyCached() and current():
            appliedVersion = cached
            appliedLang = lang
    if downloadDelay:
        i(f"[locales] download staggered {downloadDelay}s, cached applied")
        waited = 0.0
        while waited < downloadDelay and not pending and current():
            time.sleep(min(0.5, downloadDelay - waited))
            waited += 0.5
        if not current():
            i("[locales] staggered download stale skipped")
            return False
    try:
        d = dir()
        if not d:
            return False
        os.makedirs(d, exist_ok=True)
        tmp = os.path.join(d, f"locales.{runGeneration}.{lifecycleGeneration}.dex.tmp")
        from core.javaClient import javaCall
        result = str(javaCall("com.quanta.core.QuantaDexLoader",
            "downloadLocalesGithub", ("java.lang.String", "long"),
            tmp, cached) or "")
        if result == "current":
            return False
        version = int(result) if result.isdigit() else 0
        got = version > cached
        if not current():
            try:
                os.remove(tmp)
            except Exception:
                pass
            i("[memory] locales download stale skipped")
            return False
        if not got or not os.path.isfile(tmp) or os.path.getsize(tmp) == 0:
            try:
                os.remove(tmp)
            except Exception:
                pass
            w("[locales] download failed, keeping cache")
            return False
        os.replace(tmp, cachedPath())
        writeSidecar(version, runGeneration)
        if not current():
            i("[memory] locales apply stale skipped after replace")
            return False
        i(f"[locales] updated to v{version}")
        applied = applyCached()
        if applied:
            appliedVersion = version
            try:
                from core.utils import selectedLanguage
                appliedLang = selectedLanguage()
            except Exception:
                pass
        return applied
    except Exception as ex:
        e(f"[locales] check failed: {ex}")
        return False


def stop():
    global pending, generation, closed, appliedVersion, appliedLang, localesDir, runningOwner
    with lock:
        generation += 1
        closed = True
        pending = False
        runningOwner = 0
    appliedVersion = None
    appliedLang = None
    localesDir = None
    i(f"[memory] locales ota stopped gen={generation}")


def start():
    global closed
    with lock:
        closed = False
    i(f"[memory] locales ota started gen={generation}")


def check_async(downloadDelay=0):
    global running, pending, runningOwner
    lifecycleGeneration = const.lifecycleGeneration
    with lock:
        if closed or const.closed:
            i("[memory] locales ota check rejected while stopped")
            return False
        if running:
            pending = True
            return True
        running = True
        gen = generation
        runningOwner = gen

    def run():
        global running, pending, runningOwner
        delay = downloadDelay
        try:
            while True:
                if closed or gen != generation or not const.lifecycleCurrent(lifecycleGeneration):
                    i(f"[memory] locales ota stale run skipped gen={gen}")
                    return
                check(gen, lifecycleGeneration, delay)
                delay = 0
                with lock:
                    if closed or gen != generation or not pending:
                        return
                    pending = False
        finally:
            with lock:
                if runningOwner == gen:
                    running = False
                    runningOwner = 0
                else:
                    i("[memory] locales ota running owner retained by newer run")

    try:
        threading.Thread(target=run, daemon=True).start()
        return True
    except Exception:
        with lock:
            if runningOwner == gen:
                running = False
                runningOwner = 0
        raise
