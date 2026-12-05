from core.const import LEGACY_PREFIXES
from core.qlog import e
import store as settings


def migrateLegacy(plugin):
    if settings.get("migrated_v2", False):
        return
    own = plugin.export_settings() or {}
    try:
        from com.exteragram.messenger.plugins import PluginsController
        controller = PluginsController.getInstance()
        for prefix in LEGACY_PREFIXES:
            legacyId = prefix[len("plugin_setting_"):].rstrip("_")
            if not controller.plugins.containsKey(legacyId):
                continue
            engine = controller.getPluginEngine(legacyId)
            if engine is None:
                continue
            legacySettings = engine.getAllPluginSettings(legacyId)
            if legacySettings is not None:
                for key in legacySettings.keySet().toArray():
                    value = legacySettings.get(key)
                    if str(key) not in own and value is not None:
                        settings.set(str(key), value)
            controller.deletePlugin(legacyId, None)
    except Exception as ex:
        e(f"[migration] migrate legacy settings failed: {ex}")
    settings.set("migrated_v2", True)
