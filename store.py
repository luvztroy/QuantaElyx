from core.qlog import d, e

import json
import os
import threading

_lock = threading.RLock()
_cache = {}
_loaded = False
_storePath = None
_migrated = False
lastChangedKey = None


def _filesDir():
    try:
        from org.telegram.messenger import ApplicationLoader
        base = ApplicationLoader.getFilesDirFixed()
        return str(base.getAbsolutePath())
    except Exception as ex:
        e(f"[store] files dir failed: {ex}")
        return None


def _storeFilePath():
    global _storePath
    if _storePath is not None:
        return _storePath
    base = _filesDir()
    if base is None:
        return None
    folder = os.path.join(base, "quanta")
    try:
        os.makedirs(folder, exist_ok=True)
    except Exception:
        pass
    _storePath = os.path.join(folder, "store.json")
    return _storePath


def _saveToFile():
    path = _storeFilePath()
    if path is None:
        return
    try:
        with _lock:
            data = dict(_cache)
            tmp = path + "." + str(threading.get_ident()) + ".tmp"
            with open(tmp, "w", encoding="utf-8") as f:
                json.dump(data, f, ensure_ascii=False)
            os.replace(tmp, path)
    except Exception as ex:
        e(f"[store] save failed: {ex}")


def _saveAsync():
    try:
        t = threading.Thread(target=_saveToFile, daemon=True)
        t.start()
    except Exception:
        _saveToFile()


def _migrateFromElyx():
    global _migrated
    if _migrated:
        return
    _migrated = True
    try:
        from elyx import settings as elyxSettings
        data = elyxSettings.get_settings()
        if isinstance(data, dict) and data:
            with _lock:
                for k, v in data.items():
                    if k not in _cache:
                        _cache[k] = v
            d(f"[store] migrated {len(data)} keys from elyx settings")
            _saveAsync()
    except Exception as ex:
        e(f"[store] migration failed: {ex}")


def _load():
    global _loaded
    if _loaded:
        return
    _loaded = True
    path = _storeFilePath()
    if path is not None and os.path.exists(path):
        try:
            with open(path, "r", encoding="utf-8") as f:
                data = json.load(f)
            if isinstance(data, dict):
                with _lock:
                    _cache.update(data)
                return
        except Exception as ex:
            e(f"[store] load failed: {ex}")
    _migrateFromElyx()


def get(key, default=None):
    _load()
    with _lock:
        return _cache.get(key, default)


def set(key, value, reload_settings=False):
    global lastChangedKey
    lastChangedKey = key
    _load()
    with _lock:
        _cache[key] = value
    _saveAsync()


def get_settings():
    _load()
    with _lock:
        return dict(_cache)


def clear_settings():
    with _lock:
        _cache.clear()
    _saveAsync()


def __call__(key, default=None):
    return get(key, default)
