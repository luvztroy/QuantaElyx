import json
import os

from core.qlog import d, i, w, e
from core.utils import getString

from android_utils import run_on_ui_thread
from ui.bulletin import BulletinHelper


def toSerializable(value):
    if value is None:
        return None
    valueType = type(value).__name__
    if valueType in ['bool', 'int', 'float', 'str']:
        return value
    elif valueType == 'Boolean':
        return bool(value)
    elif valueType in ['Integer', 'Long']:
        return int(value)
    elif valueType == 'Float':
        return float(value)
    elif valueType == 'String':
        return str(value)
    else:
        try:
            return str(value)
        except Exception as ex:
            w(f"settings_tools: cannot serialize {valueType}: {ex}")
            return None


def shareFile(backupFile):
    def openShare():
        try:
            from org.telegram.messenger import ApplicationLoader
            from android.content import Intent
            from android.net import Uri
            from org.telegram.ui import LaunchActivity
            context = ApplicationLoader.applicationContext
            fileUri = Uri.fromFile(backupFile)
            intent = Intent(context, LaunchActivity)
            intent.setAction(Intent.ACTION_SEND)
            intent.setType("application/octet-stream")
            intent.putExtra(Intent.EXTRA_STREAM, fileUri)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            context.startActivity(intent)
            i("settings_tools: share sheet opened")
        except Exception as ex:
            e(f"settings_tools: failed to open share sheet: {ex}")
    run_on_ui_thread(openShare)


def writeBackup(backupFilePath, backupData):
    from java.io import File, FileOutputStream, OutputStreamWriter
    from java.nio.charset import StandardCharsets
    backupFile = File(backupFilePath)
    if backupFile.exists():
        backupFile.delete()
    stream = FileOutputStream(backupFile)
    writer = OutputStreamWriter(stream, StandardCharsets.UTF_8)
    writer.write(json.dumps(backupData, indent=2))
    writer.flush()
    writer.close()
    return backupFile


def exportSettings(pluginId, pluginName="Plugin", version="1.0.0"):
    try:
        from file_utils import get_cache_dir
        from com.exteragram.messenger.plugins import PluginsController
        from org.telegram.messenger import Utilities
        from java.text import SimpleDateFormat
        from java.util import Date

        i(f"settings_tools: exporting settings for {pluginId}")
        controller = PluginsController.getInstance()
        pluginSettings = {}

        if controller.plugins.containsKey(pluginId):
            engine = controller.getPluginEngine(pluginId)
            if engine:
                settings = engine.getAllPluginSettings(pluginId)
                if settings and not settings.isEmpty():
                    settingKeys = settings.keySet().toArray()
                    for key in settingKeys:
                        value = settings.get(key)
                        if value is not None:
                            pluginSettings[str(key)] = toSerializable(value)
                    if pluginSettings:
                        d(f"settings_tools: collected {len(pluginSettings)} keys for {pluginId}")
            else:
                w(f"settings_tools: no engine for {pluginId}")
        else:
            w(f"settings_tools: plugin {pluginId} not installed")

        if not pluginSettings:
            w(f"settings_tools: nothing to export for {pluginId}")
            return

        formatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss")
        backupData = {
            "plugin": pluginName,
            "version": version,
            "exported_at": formatter.format(Date()),
            "settings": pluginSettings
        }

        cacheDir = get_cache_dir()
        randomStr = Utilities.generateRandomString(4)
        backupFilename = f"backup-{randomStr}.quanta"
        backupFilePath = os.path.join(cacheDir, backupFilename)

        backupFile = writeBackup(backupFilePath, backupData)
        i(f"settings_tools: wrote {backupFilename}")
        shareFile(backupFile)

    except Exception as ex:
        e(f"settings_tools: exportSettings failed for {pluginId}: {ex}")


def importSettings(filePath, quiet=False):
    importedCount = 0
    try:
        from file_utils import read_file
        from java import jclass
        from tweaks.hooksMisc import isSafeExcludePattern

        i(f"settings_tools: importing settings from {filePath}")
        content = read_file(filePath)
        if not content:
            w("settings_tools: import file is empty or unreadable")
            if not quiet:
                BulletinHelper.show_error(getString("failed_to_import_settings", "Failed to import settings"))
            return 0

        backupData = json.loads(content)
        pluginId = backupData.get("plugin", "")
        allSettings = backupData.get("plugins", {}) or ({pluginId: {"settings": backupData.get("settings", {})}} if pluginId and "settings" in backupData else {})

        PluginsController = jclass("com.exteragram.messenger.plugins.PluginsController")
        controller = PluginsController.getInstance()

        for pluginId, pluginData in allSettings.items():
            try:
                if controller.plugins.containsKey(pluginId):
                    settings = pluginData.get("settings", {})
                    engine = controller.getPluginEngine(pluginId)
                    pluginImported = 0
                    if engine and settings:
                        for key, value in settings.items():
                            try:
                                if key == "disable_link_preview_exclude_pattern" and not isSafeExcludePattern(value):
                                    w(f"settings_tools: rejected unsafe regex for {pluginId}.{key}")
                                    continue
                                if str(pluginId) == "quanta":
                                    import store as quantaStore
                                    quantaStore.set(key, value)
                                else:
                                    engine.setPluginSetting(pluginId, key, value)
                                importedCount += 1
                                pluginImported += 1
                            except Exception as ex:
                                w(f"settings_tools: failed to set {pluginId}.{key}: {ex}")
                        controller.loadPluginSettings(pluginId)
                        if pluginImported > 0:
                            try:
                                from org.telegram.messenger import NotificationCenter
                                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.pluginSettingsRegistered, pluginId)
                            except Exception as ex:
                                w(f"settings_tools: failed to notify settings refresh for {pluginId}: {ex}")
                        d(f"settings_tools: imported {pluginId}")
                else:
                    w(f"settings_tools: skipping {pluginId}, not installed")
            except Exception as ex:
                w(f"settings_tools: failed to import {pluginId}: {ex}")

        if importedCount > 0:
            i(f"settings_tools: imported {importedCount} settings from {len(allSettings)} plugins")
            if not quiet:
                BulletinHelper.show_success(getString("imported_settings_from_plugins", "Imported settings from {count} plugins").format(count=len(allSettings)))
        else:
            w("settings_tools: nothing was imported")
            if not quiet:
                BulletinHelper.show_error(getString("failed_to_import_settings", "Failed to import settings"))

    except Exception as ex:
        e(f"settings_tools: importSettings failed: {ex}")
        if not quiet:
            BulletinHelper.show_error(getString("failed_to_import_settings", "Failed to import settings"))

    return importedCount


def importFromMessage(messageObject):
    try:
        from java import jclass

        ChatUtils = jclass("com.exteragram.messenger.utils.chats.ChatUtils")
        filePath = ChatUtils.getInstance().getPathToMessage(messageObject)
        if not filePath:
            w("settings_tools: could not resolve file path from message")
            return 0
        d(f"settings_tools: resolved import path {filePath}")
        return importSettings(filePath)
    except Exception as ex:
        e(f"settings_tools: importFromMessage failed: {ex}")
        return 0
