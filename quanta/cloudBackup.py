import json
import os
import re
import xml.etree.ElementTree as xmlMod

from core.dexloader import loadClass
from core.qlog import e

botUsername = "quantacloudbot"

methods = None
loadFailed = False

SENSITIVE_WORDS = ("api", "key", "token", "secret", "password", "auth", "credential")


def configured():
    return bool(botUsername)


def optMethod(cls, name, *sig):
    try:
        return cls.getMethod(name, *sig)
    except Exception:
        return None


def backend():
    global methods, loadFailed
    if methods is not None:
        return methods
    from core.dexstore import isReady
    from core.const import dex
    if not isReady(dex):
        return None
    try:
        from client_utils import get_last_fragment
        fragment = get_last_fragment()
        if not fragment:
            return None
        activity = fragment.getParentActivity()
        if not activity:
            return None
        from java import jclass
        appLoader = activity.getClass().getClassLoader()
        cls = loadClass("classes11.dex", "com.quanta.plugins.QuantaCloudBackup", appLoader)
        String = jclass("java.lang.String").getClass()
        Context = jclass("android.content.Context").getClass()
        Runnable = jclass("java.lang.Runnable").getClass()
        Integer = jclass("java.lang.Integer")
        m = {
            "init": cls.getMethod("init", Context, Integer.TYPE, String),
            "upload": cls.getMethod("upload", String, Runnable),
            "download": cls.getMethod("download", Runnable),
            "fetchInfo": cls.getMethod("fetchInfo", Runnable),
            "deleteBackup": cls.getMethod("deleteBackup", Runnable),
            "isBusy": cls.getMethod("isBusy"),
            "lastOk": cls.getMethod("lastOk"),
            "lastError": cls.getMethod("lastError"),
            "lastPayload": cls.getMethod("lastPayload"),
            "cloudUpdatedAt": cls.getMethod("cloudUpdatedAt"),
            "localUpdatedAt": cls.getMethod("localUpdatedAt"),
        }
        m["cloudChunks"] = optMethod(cls, "cloudChunks")
        m["cloudInfoKnown"] = optMethod(cls, "cloudInfoKnown")
        try:
            m["uploadClient"] = cls.getMethod("uploadClient", String, String, Runnable)
            m["downloadClient"] = cls.getMethod("downloadClient", String, Runnable)
            m["fetchClientInfo"] = cls.getMethod("fetchClientInfo", String, Runnable)
            m["deleteClientBackup"] = cls.getMethod("deleteClientBackup", String, Runnable)
            m["clientLastOk"] = cls.getMethod("clientLastOk")
            m["clientLastError"] = cls.getMethod("clientLastError")
            m["clientLastPayload"] = cls.getMethod("clientLastPayload")
            m["clientUpdatedAt"] = cls.getMethod("clientUpdatedAt")
            m["clientChunks"] = cls.getMethod("clientChunks")
            m["clientInfoKnown"] = cls.getMethod("clientInfoKnown")
            m["clientLocalUpdatedAt"] = cls.getMethod("clientLocalUpdatedAt", String)
        except Exception:
            for key in ("uploadClient", "downloadClient", "fetchClientInfo", "deleteClientBackup", "clientLastOk", "clientLastError", "clientLastPayload", "clientUpdatedAt", "clientChunks", "clientInfoKnown", "clientLocalUpdatedAt"):
                m[key] = None
        m["currentOp"] = optMethod(cls, "currentOp")
        from org.telegram.messenger import UserConfig
        m["init"].invoke(None, activity, Integer(int(UserConfig.selectedAccount)), botUsername)
        methods = m
        return m
    except Exception as ex:
        if not loadFailed:
            loadFailed = True
            e(f"cloud backup: backend load failed: {ex}")
        return None


def gatherSettings(includeSensitive):
    from com.exteragram.messenger.plugins import PluginsController
    from quanta.settingsTools import toSerializable
    controller = PluginsController.getInstance()
    allSettings = {}
    for pluginId in controller.plugins.keySet().toArray():
        try:
            if str(pluginId) == "quanta":
                import store as quantaStore
                raw = quantaStore.get_settings()
                pluginSettings = {}
                for key, value in raw.items():
                    if not includeSensitive and any(word in str(key).lower() for word in SENSITIVE_WORDS):
                        continue
                    if value is not None:
                        pluginSettings[str(key)] = toSerializable(value)
                if pluginSettings:
                    allSettings[str(pluginId)] = {"settings": pluginSettings}
                continue
            engine = controller.getPluginEngine(pluginId)
            if not engine:
                continue
            settings = engine.getAllPluginSettings(pluginId)
            if not settings or settings.isEmpty():
                continue
            pluginSettings = {}
            for key in settings.keySet().toArray():
                if not includeSensitive and any(word in str(key).lower() for word in SENSITIVE_WORDS):
                    continue
                value = settings.get(key)
                if value is not None:
                    pluginSettings[str(key)] = toSerializable(value)
            if pluginSettings:
                allSettings[str(pluginId)] = {"settings": pluginSettings}
        except Exception as ex:
            e(f"cloud backup: gather failed for {pluginId}: {ex}")
    payload = {"plugins": allSettings}
    pins = readPinnedPlugins()
    if pins is not None:
        payload["pinnedPlugins"] = pins
    return payload


def readPinnedPlugins():
    try:
        path = os.path.join(clientPrefsDir(), "exteraconfig.xml")
        root = xmlMod.parse(path).getroot()
        for child in root:
            if child.tag == "set" and child.get("name") == "pinnedPlugins":
                return sorted(s.text or "" for s in child)
        return None
    except Exception:
        return None


def applyPinnedPlugins(pins):
    from java import jclass
    HashSet = jclass("java.util.HashSet")
    hs = HashSet()
    for item in (pins or []):
        hs.add(str(item))
    jclass("com.exteragram.messenger.ExteraConfigKt").setPinnedPlugins(hs)


def applyPayload(payload):
    from file_utils import get_cache_dir
    from quanta.settingsTools import importSettings, writeBackup
    data = json.loads(payload)
    path = os.path.join(get_cache_dir(), "cloud_restore.backup")
    writeBackup(path, data)
    count = importSettings(path, quiet=True)
    pins = data.get("pinnedPlugins")
    if pins is not None:
        try:
            applyPinnedPlugins(pins)
            count += 1
        except Exception as ex:
            e(f"cloud backup: pinned plugins apply failed: {ex}")
    return count


CLIENT_PREFS_FILES = ("exteraconfig", "aiConfig", "pillstackconfig", "custompills", "mainconfig", "mainconfig1", "mainconfig2", "mainconfig3", "mainconfig4")
CLIENT_HARD_DENY = ("pushString2", "pushAuthKey")
CLIENT_DENY_PREFIXES = ("proxy",)

EXTERA_EXCLUDED_KEYS = (
    "pluginsUnknownSources", "editingIconPackId", "iconPacksLayout", "iconPacksHidden",
    "updateScheduleTimestamp", "sdkUpdateScheduleTimestamp", "selectedService", "selectedServiceId",
    "lastActivePillId", "customWeatherLocation", "customWeatherAddress", "debugCameraMetrics",
    "forceCompactSavedMusic", "disableApiRequests", "disableChatFadeWallpaperBlend",
    "chatFadeUseWhiteBackground", "heapMonitorEnabled", "heapMonitorLimitMb",
)
CLIENT_ALLOW = {
    "aiConfig": ("roles",),
    "pillstackconfig": ("activePills", "hiddenPills"),
    "custompills": ("pills",),
    "mainconfig": ("ChatSwipeAction", "mediaColumnsCount", "bubbleRadius", "fons_size"),
}


def clientKeyInScope(name, key, kind):
    base = re.sub(r"\d+$", "", name)
    if base == "exteraconfig":
        return key not in EXTERA_EXCLUDED_KEYS and kind != "long"
    allowed = CLIENT_ALLOW.get(base)
    return allowed is not None and key in allowed


def clientSlug():
    try:
        from org.telegram.messenger import ApplicationLoader
        pkg = str(ApplicationLoader.applicationContext.getPackageName())
    except Exception:
        return "unknown"
    if pkg == "com.exteragram.messenger":
        return "extera"
    if pkg == "org.telegram.messenger.web":
        return "ayu"
    slug = "".join(ch if (ch.isalnum() or ch == "_") else "_" for ch in pkg.lower())
    return slug or "unknown"


def clientPrefsDir():
    from org.telegram.messenger import ApplicationLoader
    ctx = ApplicationLoader.applicationContext
    try:
        dataDir = str(ctx.getApplicationInfo().dataDir)
    except Exception:
        dataDir = "/data/data/" + str(ctx.getPackageName())
    return os.path.join(dataDir, "shared_prefs")


def gatherClientSettings(includeSensitive):
    prefsDir = clientPrefsDir()
    files = {}
    for name in CLIENT_PREFS_FILES:
        path = os.path.join(prefsDir, name + ".xml")
        if not os.path.exists(path):
            continue
        try:
            root = xmlMod.parse(path).getroot()
        except Exception as ex:
            e(f"cloud backup: client prefs parse failed for {name}: {ex}")
            continue
        entries = {}
        for child in root:
            key = child.get("name")
            if not key:
                continue
            try:
                if child.tag == "string":
                    kind, value = "string", child.text or ""
                elif child.tag == "int":
                    kind, value = "int", int(child.get("value"))
                elif child.tag == "long":
                    kind, value = "long", int(child.get("value"))
                elif child.tag == "float":
                    kind, value = "float", float(child.get("value"))
                elif child.tag == "boolean":
                    kind, value = "boolean", child.get("value") == "true"
                elif child.tag == "set":
                    kind, value = "set", sorted(s.text or "" for s in child)
                else:
                    continue
            except Exception:
                continue
            if key in CLIENT_HARD_DENY or any(key.startswith(p) for p in CLIENT_DENY_PREFIXES):
                continue
            if not includeSensitive and any(word in key.lower() for word in SENSITIVE_WORDS):
                continue
            if not clientKeyInScope(name, key, kind):
                continue
            entries[key] = {"t": kind, "v": value}
        if entries:
            files[name] = entries
    if not files:
        return None
    try:
        from org.telegram.messenger import ApplicationLoader
        ctx = ApplicationLoader.applicationContext
        pkg = str(ctx.getPackageName())
        try:
            info = ctx.getPackageManager().getPackageInfo(pkg, 0)
            version = str(info.versionName) + " (" + str(info.versionCode) + ")"
        except Exception:
            version = "unknown"
    except Exception:
        pkg = "unknown"
        version = "unknown"
    return {"client": clientSlug(), "package": pkg, "app_version": version, "files": files}


def applyClientSettings(payload):
    from java import jclass
    from org.telegram.messenger import ApplicationLoader
    data = json.loads(payload)
    slug = clientSlug()
    if data.get("client") != slug:
        raise ValueError("Client mismatch")
    ctx = ApplicationLoader.applicationContext
    HashSet = jclass("java.util.HashSet")
    applied = 0
    for name, entries in (data.get("files") or {}).items():
        if name not in CLIENT_PREFS_FILES:
            continue
        editor = ctx.getSharedPreferences(name, 0).edit()
        for key, tagged in entries.items():
            kind = tagged.get("t")
            value = tagged.get("v")
            if not clientKeyInScope(name, key, kind):
                continue
            try:
                if kind == "string":
                    editor.putString(key, str(value))
                elif kind == "int":
                    editor.putInt(key, int(value))
                elif kind == "long":
                    editor.putLong(key, int(value))
                elif kind == "float":
                    editor.putFloat(key, float(value))
                elif kind == "boolean":
                    editor.putBoolean(key, bool(value))
                elif kind == "set":
                    hs = HashSet()
                    for item in (value or []):
                        hs.add(str(item))
                    editor.putStringSet(key, hs)
                applied += 1
            except Exception as ex:
                e(f"cloud backup: client apply failed for {name}/{key}: {ex}")
        editor.apply()
    return applied
