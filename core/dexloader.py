import threading
import time

from core import const
from core.javaClient import call, initClass, teardownCall
from core.qlog import d, e

lock = threading.Lock()
liveBuffers = []
assetClassCache = {}
assetLoaderCache = None
langSet = False
langRetryAt = 0.0


def dexClass():
    global langSet, langRetryAt
    cls = initClass("com.quanta.core.QuantaDexLoader")
    if not langSet and time.monotonic() >= langRetryAt:
        try:
            from core.utils import selectedLanguage
            call(cls, "setLanguage", ("java.lang.String",), selectedLanguage())
            langSet = True
        except Exception as ex:
            langRetryAt = time.monotonic() + 5
            e(f"[dexloader] set language failed: {ex}")
        try:
            call(cls, "registerLanguageObserver", ())
        except Exception as ex:
            langRetryAt = time.monotonic() + 5
            e(f"[dexloader] language observer failed: {ex}")
    return cls


def callLocal(name, sig, *args):
    return call(dexClass(), name, sig, *args)


def assetLoader(parentLoader):
    global assetLoaderCache
    with lock:
        if isinstance(assetLoaderCache, tuple) and assetLoaderCache[0] == const.__build__:
            return assetLoaderCache[1]
    raw = None
    for attempt in range(3):
        try:
            from elyx import assets
            raw = assets["core.dex"].content_bytes()
            break
        except ImportError:
            if attempt == 2:
                raise
            d("[dexloader] elyx assets import failed, retrying")
            time.sleep(0.5)
    loader = makeLoader(raw, parentLoader)
    with lock:
        if not isinstance(assetLoaderCache, tuple) or assetLoaderCache[0] != const.__build__:
            assetLoaderCache = (const.__build__, loader)
        return assetLoaderCache[1]


def loadAssetClass(className, parentLoader):
    key = (className, const.__build__)
    with lock:
        entry = assetClassCache.get(key)
        if entry is not None:
            return entry
    cls = assetLoader(parentLoader).loadClass(className)
    with lock:
        return assetClassCache.setdefault(key, cls)


def loadClass(dexName, className, parentLoader):
    return callLocal("loadClass",
                 ("java.lang.String", "java.lang.String", "java.lang.ClassLoader"),
                 dexName, className, parentLoader)


def clearCaches():
    global assetLoaderCache, langSet, langRetryAt
    try:
        teardownCall("com.quanta.core.QuantaDexLoader", "unregisterLanguageObserver")
        teardownCall("com.quanta.core.QuantaDexLoader", "clearCaches")
    except Exception as ex:
        e(f"[memory] java dex cache clear failed: {ex}")
    buffers = len(liveBuffers)
    assetClassCache.clear()
    assetLoaderCache = None
    liveBuffers.clear()
    liveBuffers[:] = []
    langSet = False
    langRetryAt = 0.0
    d(f"[memory] python dex cleanup buffers={buffers}")


def loadedDexNames():
    return callLocal("loadedDexNames", ())


def refreshDexStrings():
    try:
        from core.utils import selectedLanguage
        callLocal("setLanguage", ("java.lang.String",), selectedLanguage())
    except Exception as ex:
        e(f"[dexloader] set language failed: {ex}")
    callLocal("refreshStrings", ())


def makeLoader(dexData, parentLoader, pin=True):
    from java import jclass
    data = bytes(dexData)
    try:
        InMemoryDexClassLoader = jclass("dalvik.system.InMemoryDexClassLoader")
        ByteBuffer = jclass("java.nio.ByteBuffer")
        buf = ByteBuffer.wrap(data)
        loader = InMemoryDexClassLoader(buf, parentLoader)
        if pin:
            liveBuffers[:] = [(loader, buf, data)]
        return loader
    except Exception as ex:
        d(f"dexloader: in-memory failed ({ex}), file fallback")
    import tempfile, os
    tmp = tempfile.NamedTemporaryFile(suffix=".dex", delete=False)
    tmp.write(data)
    tmp.close()
    DexClassLoader = jclass("dalvik.system.DexClassLoader")
    loader = DexClassLoader(tmp.name, os.path.dirname(tmp.name), None, parentLoader)
    try:
        os.unlink(tmp.name)
    except Exception:
        pass
    return loader


def softCall(name, default, transform=lambda value: value, sig=(), args=()):
    try:
        return transform(callLocal(name, sig, *args))
    except Exception:
        return default


def stringsClass():
    return softCall("stringsClass", None)


def localesDir():
    return softCall("localesDirPath", None, lambda value: value or None)


def branchLocal():
    return softCall("branchName", "stable", lambda value: str(value or "stable"))


def isReady(build):
    return softCall("isReady", False, bool, ("java.lang.String",), (str(build),))


def onDexReady(kind, arg="", timeout=None):
    return int(callLocal("onDexReady",
                         ("java.lang.String", "java.lang.String", "long"),
                         kind, arg or "", int((timeout or 0) * 1000)))


def cancelDexReady(token):
    if not token:
        return False
    return bool(teardownCall("com.quanta.core.QuantaDexLoader",
                             "cancelDexReady", ("long",), int(token)))


def cancelAllDexReady():
    teardownCall("com.quanta.core.QuantaDexLoader", "cancelAllDexReady")


