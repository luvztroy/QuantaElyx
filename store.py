import json

from core.qlog import e

fallback = {}
sentinel = object()


def javaCall(name, sig=(), *args):
    from core.javaClient import javaCall as call
    return call("com.quanta.core.QuantaConfig", name, sig, *args)


def replayFallback():
    if not fallback:
        return
    items = list(fallback.items())
    fallback.clear()
    for key, value in items:
        set(key, value)


def get(key, default=None):
    try:
        replayFallback()
        raw = javaCall("getJson", ("java.lang.String",), str(key))
        return default if raw is None else json.loads(str(raw))
    except Exception as ex:
        e(f"[store] get failed {key}: {ex}")
        return fallback.get(key, default)


def set(key, value):
    key = str(key)
    try:
        replayFallback()
        if key == "plugin_permissions_enabled":
            ok = javaCall("setCommitted",
                          ("java.lang.String", "java.lang.String"),
                          key, json.dumps(value))
            if not ok:
                e(f"[PluginEngine] permission master write failed enabled={value}")
            return
        if value is None:
            javaCall("remove", ("java.lang.String",), key)
        elif isinstance(value, bool):
            javaCall("setBoolean", ("java.lang.String", "boolean"), key, value)
        elif isinstance(value, int):
            javaCall("setLong", ("java.lang.String", "long"), key, value)
        elif isinstance(value, str):
            javaCall("setString", ("java.lang.String", "java.lang.String"),
                     key, value)
        else:
            javaCall("setJson", ("java.lang.String", "java.lang.String"),
                     key, json.dumps(value, ensure_ascii=False))
    except Exception as ex:
        e(f"[store] set failed {key}: {ex}")
        fallback[key] = value
        persistPref(key, value)


def setCached(key, value):
    pass


def persistPref(key, value):
    if value is not None and not isinstance(value, (bool, str)):
        return False
    try:
        from org.telegram.messenger import ApplicationLoader
        editor = ApplicationLoader.applicationContext.getSharedPreferences(
            "quanta_config", 0).edit()
        if value is None:
            editor.remove(key)
        elif isinstance(value, bool):
            editor.putBoolean(key, value)
        else:
            editor.putString(key, value)
        return bool(editor.commit())
    except Exception as ex:
        e(f"[store] pref write failed {key}: {ex}")
        return False


def getPrefBool(key, default=False):
    try:
        replayFallback()
        return bool(javaCall("getPrefBoolean",
                             ("java.lang.String", "boolean"),
                             str(key), bool(default)))
    except Exception as ex:
        e(f"[store] pref read failed {key}: {ex}")
        if key in fallback:
            return bool(fallback[key])
        try:
            from org.telegram.messenger import ApplicationLoader
            prefs = ApplicationLoader.applicationContext.getSharedPreferences(
                "quanta_config", 0)
            return bool(prefs.getBoolean(key, default))
        except Exception:
            return bool(get(key, default))


def snapshot():
    try:
        replayFallback()
        return json.loads(str(javaCall("snapshot").toString()))
    except Exception as ex:
        e(f"[store] snapshot failed: {ex}")
        return dict(fallback)


def get_settings():
    return snapshot()


def cachedSettings():
    return snapshot()


def syncFromConfig():
    try:
        replayFallback()
        javaCall("ready")
    except Exception as ex:
        e(f"[store] sync failed: {ex}")


def configReady():
    try:
        return bool(javaCall("ready"))
    except Exception:
        return False


def takeLastChangedKey():
    try:
        return str(javaCall("takeLastChangedKey") or "") or None
    except Exception:
        return None


def flush():
    return True


def clear():
    fallback.clear()
    takeLastChangedKey()
