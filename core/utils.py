import base64

from core.qlog import i

cachedLang = None
assetFailures = {}


def clearCachedLanguage():
    global cachedLang
    cachedLang = None


def selectedLanguage():
    global cachedLang
    if cachedLang is not None:
        return cachedLang
    try:
        from base_plugin import PluginsController
        from hook_utils import get_private_field
        from org.telegram.messenger import LocaleController
        prefs = get_private_field(PluginsController.getInstance(), "preferences")
        prefLang = prefs.getString("plugin_setting_quanta_selected_language", None)
        if prefLang:
            cachedLang = prefLang
            return prefLang
        cachedLang = LocaleController.getInstance().getCurrentLocaleInfo().getLangCode()
        return cachedLang
    except Exception:
        return "en"


def getString(key, default=None):
    fallback = default if default is not None else key
    try:
        from core.javaClient import javaCall
        value = javaCall("com.quanta.core.QuantaDexLoader", "strByKey",
                         ("java.lang.String", "java.lang.String"), key, fallback)
        return fallback if value is None else str(value)
    except Exception as ex:
        i(f"[strings] getString deferred, dex not ready key={key}: {ex}")
        return fallback


assetCache = {}


def assetBase64(name):
    value = assetCache.get(name)
    if value is None:
        if name in assetFailures:
            raise assetFailures[name]
        try:
            from elyx import assets
            data = assets[name].content_bytes()
        except Exception:
            try:
                from core.javaClient import javaCall
                path = javaCall("com.quanta.core.QuantaDexLoader", "assetPath",
                                ("java.lang.String",), name)
                with open(str(path), "rb") as f:
                    data = f.read()
            except Exception as ex:
                assetFailures[name] = ex
                raise
        raw = data if isinstance(data, bytes) else str(data).encode("utf-8")
        value = assetCache[name] = base64.b64encode(raw).decode("ascii")
    return value


def clearCaches():
    global cachedLang
    cachedLang = None
    count = len(assetCache)
    assetCache.clear()
    assetFailures.clear()
    i(f"[memory] utils caches cleared assets={count}")
