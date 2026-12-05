import json
import os
import socket
from urllib.parse import urlparse

from core.qlog import e

_localeCache = {}
_cachedLang = None


def clearCachedLanguage():
    global _cachedLang
    _cachedLang = None


def _loadLocale(locale):
    if locale in _localeCache:
        return _localeCache[locale]
    data = {}
    try:
        from core.dexstore import localePath
        path = localePath(locale)
        if path:
            with open(path, "r", encoding="utf-8") as f:
                data = json.load(f)
    except Exception:
        data = {}
    _localeCache[locale] = data
    return data


def isOnline(target):
    try:
        host = urlparse(target).hostname if "://" in target else target
        if not host:
            return False
        socket.getaddrinfo(host, 443)
        return True
    except OSError:
        return False


def selectedLanguage():
    global _cachedLang
    if _cachedLang is not None:
        return _cachedLang
    try:
        from base_plugin import PluginsController
        from hook_utils import get_private_field
        from org.telegram.messenger import LocaleController
        prefs = get_private_field(PluginsController.getInstance(), "preferences")
        prefLang = prefs.getString("plugin_setting_quanta_selected_language", None)
        if prefLang:
            _cachedLang = prefLang
            return prefLang
        return LocaleController.getInstance().getCurrentLocaleInfo().getLangCode()
    except Exception:
        return "en"


def getString(key, default=None):
    fallback = default if default is not None else key
    try:
        lang = selectedLanguage()
        val = _loadLocale(lang).get(key)
        if val is None and lang != "en":
            val = _loadLocale("en").get(key)
        if val is None:
            return fallback
        return val
    except Exception as ex:
        e(f"getString failed for {key}: {ex}")
        return fallback
