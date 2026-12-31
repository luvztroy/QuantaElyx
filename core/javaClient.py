import base64
import json

from core import const
from core.qlog import e, i

typeCache = {}
classCache = {}
initCache = {}
methodCache = {}
primitiveCache = {}
clientJsonCache = None


PRIMITIVES = {"int": ("java.lang.Integer", int), "long": ("java.lang.Long", int),
              "boolean": ("java.lang.Boolean", bool), "double": ("java.lang.Double", float)}


def primitive(name):
    value = primitiveCache.get(name)
    if value is None:
        from java import jclass
        cls = jclass(PRIMITIVES[name][0])
        value = primitiveCache[name] = (cls.TYPE, cls)
    return value


def type(name):
    value = typeCache.get(name)
    if value is None:
        if name in PRIMITIVES:
            value = primitive(name)[0]
        else:
            from java import jclass
            value = jclass(name).getClass()
        typeCache[name] = value
    return value


def arg(name, value):
    if value is None:
        return None
    prim = PRIMITIVES.get(name)
    if prim is not None:
        return primitive(name)[1](prim[1](value))
    return str(value) if name == "java.lang.String" else value


def call(cls, name, sig, *args):
    key = (const.dex, id(cls), name, sig)
    entry = methodCache.get(key)
    if entry is None:
        types = [type(t) for t in sig]
        entry = (cls, cls.getMethod(name, *types))
        methodCache[key] = entry
    return entry[1].invoke(None, *(arg(t, v) for t, v in zip(sig, args)))


def clearCaches():
    global clientJsonCache
    clientJsonCache = None
    typeCache.clear()
    classCache.clear()
    initCache.clear()
    methodCache.clear()
    primitiveCache.clear()


def sheetClass(fqcn):
    key = (fqcn, const.__build__)
    if key in classCache:
        return classCache[key]
    from org.telegram.messenger import ApplicationLoader
    from core.dexloader import loadAssetClass
    cls = loadAssetClass(fqcn,
                         ApplicationLoader.applicationContext.getClass().getClassLoader())
    classCache[key] = cls
    return cls


def clientJson():
    global clientJsonCache
    key = (const.__version__, const.__build__, const.dex)
    if clientJsonCache is not None and clientJsonCache[0] == key:
        return clientJsonCache[1]
    filesDir = ""
    legacyFilesDir = ""
    cacheDir = ""
    try:
        from file_utils import get_files_dir, get_cache_dir
        legacyFilesDir = get_files_dir() or ""
        cacheDir = get_cache_dir() or ""
    except Exception as ex:
        e(f"[javaClient] legacy dirs failed: {ex}")
    try:
        from org.telegram.messenger import ApplicationLoader
        filesDir = str(ApplicationLoader.getFilesDirFixed())
    except Exception as ex:
        e(f"[javaClient] permanent files dir failed: {ex}")
        filesDir = legacyFilesDir
    value = json.dumps({
        "filesDir": str(filesDir),
        "legacyFilesDir": str(legacyFilesDir),
        "cacheDir": str(cacheDir),
        "version": const.__version__,
        "build": const.__build__,
        "dex": const.dex,
        "channel": const.buildChannel,
        "configEndpoint": base64.b64decode(const.configEndpoint).decode("ascii"),
        "bugEndpoint": base64.b64decode(const.bugReportEndpoint).decode("ascii"),
    })
    if filesDir and legacyFilesDir and cacheDir:
        clientJsonCache = (key, value)
    return value


def initClass(fqcn):
    key = (fqcn, const.__build__)
    if key in initCache:
        return initCache[key]
    if const.closed:
        raise RuntimeError(f"plugin closed, skip init {fqcn}")
    cls = sheetClass(fqcn)
    try:
        call(cls, "init", ("java.lang.String",), clientJson())
    except Exception as ex:
        if "init" in str(ex) and "NoSuchMethod" in str(type(ex).__name__ + str(ex)):
            i(f"[javaClient] init {fqcn} waiting, dex not ready: {ex}")
            return cls
        e(f"[javaClient] init {fqcn} failed: {ex}")
        raise
    initCache[key] = cls
    return cls


def javaCall(fqcn, name, sig, *args):
    return call(initClass(fqcn), name, sig, *args)


def cachedClass(fqcn):
    for cache in (initCache, classCache):
        cls = cache.get((fqcn, const.__build__))
        if cls is not None:
            return cls
    for cache in (initCache, classCache):
        for (name, build), cls in cache.items():
            if name == fqcn:
                return cls
    return None


def teardownCall(fqcn, name, sig=(), *args):
    cls = cachedClass(fqcn)
    if cls is None:
        try:
            cls = sheetClass(fqcn)
            i(f"[javaClient] teardown loaded bundled class without init "
              f"{fqcn}.{name} closed={const.closed}")
        except Exception as ex:
            i(f"[javaClient] teardown skip {fqcn}.{name}: "
              f"class not cached and bundled load failed: {ex}")
            return None
    try:
        result = call(cls, name, sig, *args)
        i(f"[javaClient] teardown ok {fqcn}.{name}")
        return result
    except Exception as ex:
        i(f"[javaClient] teardown {fqcn}.{name} failed soft: {ex}")
        return None


def serverCall(name, sig=(), *args):
    return javaCall("com.quanta.core.QuantaServerConfig", name, sig, *args)


def extrasClass(fqcn):
    from org.telegram.messenger import ApplicationLoader
    from core.dexloader import loadClass
    return loadClass("extras.dex", fqcn,
                     ApplicationLoader.applicationContext.getClass().getClassLoader())


def extrasCall(fqcn, name, sig=(), *args):
    i(f"[extras] call start {fqcn}.{name}")
    try:
        out = call(extrasClass(fqcn), name, sig, *args)
        i(f"[extras] call ok {fqcn}.{name}")
        return out
    except Exception as ex:
        e(f"[extras] call failed {fqcn}.{name}: {ex}")
        raise
