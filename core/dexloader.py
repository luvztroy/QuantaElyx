import threading

from core.qlog import d, e

lock = threading.Lock()
liveBuffers = []
classCache = {}
loaderCache = {}
assetClassCache = {}


def loadAssetClass(dexName, className, parentLoader):
    key = (dexName, className)
    with lock:
        entry = assetClassCache.get(key)
        if entry is not None:
            return entry
    from elyx import assets
    raw = assets[dexName].content_bytes()
    loader = makeLoader(raw, parentLoader)
    cls = loader.loadClass(className)
    with lock:
        assetClassCache[key] = cls
    return cls


def dexBytes(dexName):
    try:
        from core.dexstore import storedBytes
        data = storedBytes(dexName)
        if data is not None:
            return data
    except Exception as ex:
        e(f"[dexloader] stored dex bytes failed: {ex}")
    return None


def preloadDex(dexName, parentLoader):
    from core.const import dex
    with lock:
        loader = loaderCache.get((dexName, dex))
        if loader is not None:
            return loader
    raw = dexBytes(dexName)
    if raw is None:
        raise RuntimeError(f"dex not ready: {dexName}")
    loader = makeLoader(raw, parentLoader)
    with lock:
        loaderCache[(dexName, dex)] = loader
    return loader


def loadClass(dexName, className, parentLoader):
    from core.const import dex
    key = (dexName, className, dex)
    with lock:
        entry = classCache.get(key)
        if entry is not None:
            return entry["cls"]
        loader = loaderCache.get((dexName, dex))
    if loader is None:
        raw = dexBytes(dexName)
        if raw is None:
            raise RuntimeError(f"dex not ready: {dexName}")
        loader = makeLoader(raw, parentLoader)
        with lock:
            loaderCache[(dexName, dex)] = loader
    cls = loader.loadClass(className)
    with lock:
        classCache[key] = {"cls": cls, "loader": loader}
    return cls


def makeLoader(dexData, parentLoader):
    from java import jclass
    data = bytes(dexData)
    try:
        InMemoryDexClassLoader = jclass("dalvik.system.InMemoryDexClassLoader")
        ByteBuffer = jclass("java.nio.ByteBuffer")
        buf = ByteBuffer.wrap(data)
        loader = InMemoryDexClassLoader(buf, parentLoader)
        with lock:
            liveBuffers.append((loader, buf, data))
        d("dexloader: in-memory ok")
        populateDexStrings(loader)
        return loader
    except Exception as ex:
        d(f"dexloader: in-memory failed ({ex}), file fallback")
    import tempfile, os
    tmp = tempfile.NamedTemporaryFile(suffix=".dex", delete=False)
    tmp.write(data)
    tmp.close()
    DexClassLoader = jclass("dalvik.system.DexClassLoader")
    loader = DexClassLoader(tmp.name, os.path.dirname(tmp.name), None, parentLoader)
    populateDexStrings(loader)
    return loader


DEX_STRING_KEYS = (
    "all_chats",
    "both_saved_as_contacts",
    "cancel",
    "clear",
    "clear_recent_chats",
    "confirm_forward_message",
    "confirm_forward_title",
    "confirm_join_message",
    "confirm_join_title",
    "confirm_send_message",
    "confirm_send_title",
    "deleted_account",
    "edit_file_name",
    "file_name_hint",
    "hide_with_spoiler",
    "join",
    "mutual_contact",
    "ok",
    "open",
    "recent_chats",
    "recent_searches",
    "replies",
    "save",
    "send",
    "send_file",
    "send_photo",
    "send_video",
    "settings_header_subtitle",
    "sleep_timer",
    "sleep_timer_10min",
    "sleep_timer_1hour",
    "sleep_timer_1min",
    "sleep_timer_20min",
    "sleep_timer_40min",
    "sleep_timer_5min",
    "sleep_timer_custom",
    "sleep_timer_disable",
    "sleep_timer_disabled",
    "sleep_timer_set_to",
    "switch_account",
)


def populateDexStrings(loader):
    try:
        cls = loader.loadClass("com.quanta.core.QuantaStrings")
    except Exception:
        return
    try:
        from java import jclass
        from core.utils import getString, selectedLanguage
        lang = selectedLanguage()
        if lang == "en":
            return
        HashMap = jclass("java.util.HashMap")
        m = HashMap()
        for k in DEX_STRING_KEYS:
            m.put(k, getString(k))
        cls.getField("strings").set(None, m)
        d(f"dexloader: populated {len(DEX_STRING_KEYS)} strings for {lang}")
    except Exception as ex:
        e(f"dexloader: populate strings failed: {ex}")
