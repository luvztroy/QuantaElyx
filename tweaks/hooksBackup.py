import weakref
import json

from java import jclass
from android_utils import run_on_ui_thread
from ui.bulletin import BulletinHelper
from core.qlog import d, i, w, e
from core.utils import getString


class FileImportHook:
    def __init__(self, plugin):
        self.pluginRef = weakref.ref(plugin)

    def before_hooked_method(self, param):
        try:
            plugin = self.pluginRef()
            if not plugin:
                return
            if len(param.args) >= 1:
                msg = param.args[0]
                if msg and hasattr(msg, "getDocumentName"):
                    name = msg.getDocumentName()
                    if name:
                        nameLower = str(name).lower()
                        if nameLower.endswith(".backup") or nameLower.endswith(".quanta"):
                            d(f"hooks_backup: detected backup tap: {name}")
                            showBackupImportSheet(plugin, msg)
                            param.setResult(False)
                        elif nameLower.endswith(".plugins"):
                            d(f"hooks_backup: detected .plugins tap: {name}")
                            showPluginsImportSheet(plugin, msg)
                            param.setResult(False)
        except Exception as ex:
            e(f"[hooks_backup] backup tap hook failed: {ex}")
            pass


def iconPackIndex(value, filePath):
    import re
    if not re.match(r"^[a-zA-Z][a-zA-Z0-9_]*/\d+$", value):
        return None, None
    pack, indexText = value.split("/", 1)
    return pack, int(indexText)


def pluginIconFromFile(filePath):
    try:
        import zipfile
        try:
            with zipfile.ZipFile(filePath, "r") as zf:
                raw = zf.read("metainfo.yml")
            for line in raw.decode("utf-8", "replace").splitlines():
                stripped = line.strip()
                if not stripped.startswith("icon:"):
                    continue
                return iconPackIndex(stripped[5:].strip().strip("\"'").strip(), filePath)
        except Exception:
            pass
        import re
        with open(filePath, "r", encoding="utf-8", errors="replace") as f:
            source = f.read()
        match = re.search(r"^__icon__\s*=\s*[\"']([^\"']+)[\"']", source, re.M)
        if match is None:
            return None, None
        return iconPackIndex(match.group(1).strip(), filePath)
    except Exception:
        return None, None


_installPromptInFlight = set()


class InstallPromptHook:
    def __init__(self, plugin, method):
        self.pluginRef = weakref.ref(plugin)
        self.installMethod = method

    def before_hooked_method(self, param):
        try:
            plugin = self.pluginRef()
            if plugin is None:
                return
            args = param.args
            if args is None or len(args) < 3:
                return
            fragment = args[0]
            messageObject = args[1]
            filePath = args[2]
            if filePath is None:
                return
            filePath = str(filePath)
            if filePath in _installPromptInFlight:
                _installPromptInFlight.discard(filePath)
                return
            if fragment is None:
                return
            try:
                fragName = fragment.getClass().getName()
            except Exception:
                return
            if fragName != "org.telegram.ui.ChatActivity":
                return
            import quanta.permissions as perms
            if perms.masterSwitchOn:
                return
            import store as settings
            if not settings.get(perms.INSTALL_WARN_KEY, True):
                return
            pack, index = pluginIconFromFile(filePath)
            def continueInstall():
                try:
                    _installPromptInFlight.add(filePath)
                    from com.exteragram.messenger.plugins import PluginsController
                    self.installMethod.invoke(PluginsController.getInstance(), fragment, messageObject, filePath)
                except Exception as ex:
                    e(f"[hooks_backup] install prompt continue failed: {ex}")
                finally:
                    _installPromptInFlight.discard(filePath)
            def onEnable():
                try:
                    plugin.applyMasterEnabled(True)
                except Exception as ex:
                    e(f"[hooks_backup] install prompt enable failed: {ex}")
                continueInstall()
            def onNeverAgain():
                try:
                    settings.set(perms.INSTALL_WARN_KEY, False, reload_settings=False)
                except Exception:
                    pass
                continueInstall()
            from onboarding import showInstallPromptSheet
            showInstallPromptSheet(pack, index, onEnable, onNeverAgain)
            param.setResult(None)
        except Exception as ex:
            e(f"[hooks_backup] install prompt hook failed: {ex}")


def readZipText(zipFile, entry):
    from java.io import BufferedReader, InputStreamReader
    reader = BufferedReader(InputStreamReader(zipFile.getInputStream(entry), "UTF-8"))
    text = ""
    line = reader.readLine()
    while line is not None:
        text += line + "\n"
        line = reader.readLine()
    reader.close()
    return text


def isPluginEntry(entry):
    if entry.isDirectory():
        return False
    name = str(entry.getName())
    return name.endswith(".py") or name.endswith(".elyx")


def destWithin(pluginsDir, entryName):
    from java.io import File
    basePath = pluginsDir.getCanonicalPath() + "/"
    destPath = File(pluginsDir, entryName.replace("\\", "/").lstrip("/")).getCanonicalPath()
    return destPath if destPath.startswith(basePath) else None


def sheet(title, subtitle, description, buttonText, button2Text, onButtonClick):
    from widgets.bottomSheet import showBottomSheet
    showBottomSheet(
        title=title,
        subtitle=subtitle,
        description=description,
        button_text=buttonText,
        button2_text=button2Text,
        show_close_button=False,
        sticker_pack="exteraGramPlaceholders",
        sticker_index=6,
        on_button_click=onButtonClick,
        on_button2_click=lambda: None
    )


def showBackupImportSheet(plugin, messageObject):
    def showSheet():
        try:
            from quanta.settingsTools import importFromMessage

            ChatUtils = jclass("com.exteragram.messenger.utils.chats.ChatUtils")
            PluginsController = jclass("com.exteragram.messenger.plugins.PluginsController")

            changesByPlugin = {}
            try:
                from file_utils import read_file
                filePath = ChatUtils.getInstance().getPathToMessage(messageObject)
                if filePath:
                    content = read_file(filePath)
                    if content:
                        backupData = json.loads(content)
                        allSettings = backupData.get("plugins", {})
                        if not allSettings and "settings" in backupData:
                            pluginId = backupData.get("plugin", "")
                            if pluginId:
                                allSettings = {pluginId: {"settings": backupData.get("settings", {})}}
                        controller = PluginsController.getInstance()
                        for pluginId, pluginData in allSettings.items():
                            if controller.plugins.containsKey(pluginId):
                                settings = pluginData.get("settings", {})
                                engine = controller.getPluginEngine(pluginId)
                                if engine and settings:
                                    currentSettings = engine.getAllPluginSettings(pluginId)
                                    for key, value in settings.items():
                                        currentValue = currentSettings.get(key) if currentSettings else None
                                        if currentValue != value:
                                            entry = key
                                            if key == "disable_link_preview_exclude_pattern":
                                                entry = key + " = " + str(value)[:60]
                                            changesByPlugin.setdefault(pluginId, []).append(entry)
            except Exception:
                changesByPlugin = {"?": ["?"]}

            changesCount = sum(len(keys) for keys in changesByPlugin.values())
            if changesCount == 0:
                BulletinHelper.show_error(getString("settings_same_as_current", "It looks like the settings are the same as the current ones."))
                return

            description = None
            otherPlugins = sorted(p for p in changesByPlugin if p != "quanta")
            if otherPlugins:
                description = getString("import_other_plugins_warning", "Also applies to other installed plugins: {names}.").format(names=", ".join(otherPlugins))

            subtitle = getString("changes_will_be_applied_singular", "{count} change will be applied to the current settings.").format(count=changesCount) if changesCount == 1 else getString("changes_will_be_applied_plural", "{count} changes will be applied to the current settings.").format(count=changesCount)

            def onImportClick():
                if importFromMessage(messageObject) > 0:
                    try:
                        plugin.applyHooks()
                    except Exception as ex:
                        e(f"hooks_backup: failed to re-apply hooks after import: {ex}")

            sheet(
                title=getString("apply_settings_confirmation", "Are you sure you want to apply these settings?"),
                subtitle=subtitle,
                description=description,
                buttonText=getString("yes_apply", "Yes, apply"),
                button2Text=getString("no_leave_as_is", "No, leave as is"),
                onButtonClick=onImportClick
            )
        except Exception as ex:
            e(f"hooks_backup: error showing backup sheet: {ex}")
    run_on_ui_thread(showSheet)


def showPluginsImportSheet(plugin, messageObject):
    def showSheet():
        try:
            from java.io import File
            from java.util.zip import ZipFile
            from java.util import Collections

            ChatUtils = jclass("com.exteragram.messenger.utils.chats.ChatUtils")

            filePath = ChatUtils.getInstance().getPathToMessage(messageObject)
            if not filePath:
                return

            PluginsController = jclass("com.exteragram.messenger.plugins.PluginsController")
            pluginsDir = PluginsController.getInstance().pluginsDir

            zipFile = ZipFile(File(filePath))
            entriesList = Collections.list(zipFile.entries())

            pluginCount = 0
            pillData = None
            for idx in range(entriesList.size()):
                entry = entriesList.get(idx)
                entryName = str(entry.getName())
                if isPluginEntry(entry):
                    if destWithin(pluginsDir, entryName):
                        pluginCount += 1
                elif entryName == "pill.json" and not entry.isDirectory():
                    try:
                        data = json.loads(readZipText(zipFile, entry))
                        name = str(data.get("name") or "").strip()
                        if isinstance(data, dict) and data.get("type") == "quanta-pill" and name and isinstance(data.get("plugins"), list):
                            pillData = {"name": name, "plugins": [str(x) for x in data["plugins"] if str(x)]}
                    except Exception as ex:
                        d(f"hooks_backup: bad pill.json: {ex}")

            zipFile.close()

            if pluginCount == 0 and not pillData:
                BulletinHelper.show_error(getString("no_plugins_in_file", "No plugins found in file"))
                return

            if pillData:
                key, default = {0: ("import_pill_alone", "1 pill will be imported."), 1: ("import_pill_with_plugin", "1 pill with 1 plugin will be imported.")}.get(pluginCount, ("import_pill_with_plugins", "1 pill with {count} plugins will be imported."))
            elif pluginCount == 1:
                key, default = "plugins_will_be_imported_singular", "{count} plugin will be imported."
            else:
                key, default = "plugins_will_be_imported_plural", "{count} plugins will be imported."
            subtitle = getString(key, default).format(count=pluginCount)

            def onImportClick():
                importPlugins(messageObject, plugin, pillData)

            sheet(
                title=getString("import_pill_confirmation", "Import Pill?") if pillData else getString("import_plugins_confirmation", "Import Plugins?"),
                subtitle=subtitle,
                description=None,
                buttonText=getString("yes_import", "Yes, import"),
                button2Text=getString("cancel", "Cancel"),
                onButtonClick=onImportClick
            )
        except Exception as ex:
            e(f"hooks_backup: error showing plugins sheet: {ex}")
            BulletinHelper.show_error(getString("failed_to_read_plugins_file", "Failed to read plugins file"))
    run_on_ui_thread(showSheet)


def installSharedPill(plugin, pillData):
    try:
        if plugin is None or not hasattr(plugin, "customPills"):
            return False
        pills = plugin.customPills()
        if any(p.get("name") == pillData.get("name") for p in pills):
            d("hooks_backup: pill already exists, only its plugins imported")
            return False
        members = list(dict.fromkeys(str(p) for p in pillData.get("plugins", []) if str(p)))
        pills.append({"id": plugin.nextPillId(), "name": pillData["name"], "plugins": members})
        plugin.saveCustomPills(pills)
        try:
            plugin.rebuildPills()
        except Exception as ex:
            e(f"[hooks_backup] rebuild pills failed: {ex}")
            pass
        d(f"hooks_backup: installed shared pill '{pillData['name']}'")
        return True
    except Exception as ex:
        e(f"hooks_backup: install shared pill failed: {ex}")
        return False


def importPlugins(messageObject, plugin=None, pillData=None):
    loadingDialog = [None]
    loadingView = [None]

    def showLoadingDialog():
        try:
            from client_utils import get_last_fragment
            from java import jclass
            LoadingModelView = jclass("com.exteragram.messenger.speech.ui.LoadingModelView")

            context = get_last_fragment().getParentActivity()
            loadingView[0] = LoadingModelView(context)

            try:
                loadingViewClass = loadingView[0].getClass()
                titleField = loadingViewClass.getDeclaredField("title")
                titleField.setAccessible(True)
                titleField.get(loadingView[0]).setText(getString("importing_plugins", "Importing plugins..."))

                subtitleField = loadingViewClass.getDeclaredField("subtitle")
                subtitleField.setAccessible(True)
                subtitleField.get(loadingView[0]).setText(getString("importing_plugins_info", "Please keep this window open while plugins are importing."))
            except Exception as ex:
                d(f"hooks_backup: could not change loading view text: {ex}")

            from org.telegram.ui.ActionBar import AlertDialog
            builder = AlertDialog.Builder(context)
            builder.setView(loadingView[0])
            dialog = builder.create()
            dialog.setCanceledOnTouchOutside(False)
            dialog.setCancelable(False)
            loadingDialog[0] = dialog
            dialog.show()
        except Exception as ex:
            e(f"hooks_backup: error showing loading dialog: {ex}")

    def dismissDialog():
        try:
            dialog = loadingDialog[0]
            def dismiss():
                try:
                    if dialog and dialog.isShowing():
                        dialog.dismiss()
                except BaseException as ex:
                    d(f"[hooks_backup] dismiss dialog failed: {ex}")
                    pass
            run_on_ui_thread(dismiss)
        except BaseException as ex:
            d(f"[hooks_backup] dismiss dialog dispatch failed: {ex}")
            pass

    def updateProgress(view, progress):
        try:
            run_on_ui_thread(lambda: view.setProgress(progress) if view else None)
        except BaseException as ex:
            d(f"[hooks_backup] update progress failed: {ex}")
            pass

    run_on_ui_thread(showLoadingDialog)

    def runImport():
        try:
            from java import jclass
            from java.io import File
            from java.util.zip import ZipFile
            from java.util import Collections
            from java.nio.file import Files as NIOFiles, StandardCopyOption

            ChatUtils = jclass("com.exteragram.messenger.utils.chats.ChatUtils")
            PluginsController = jclass("com.exteragram.messenger.plugins.PluginsController")
            PluginsConstants = jclass("com.exteragram.messenger.plugins.PluginsConstants")

            filePath = ChatUtils.getInstance().getPathToMessage(messageObject)
            if not filePath:
                dismissDialog()
                return

            controller = PluginsController.getInstance()
            pluginsDir = controller.pluginsDir

            zipFile = ZipFile(File(filePath))
            entriesList = Collections.list(zipFile.entries())

            pluginEntries = [entriesList.get(i) for i in range(entriesList.size()) if isPluginEntry(entriesList.get(i))]
            total = len(pluginEntries)

            importedCount = 0
            skippedCount = 0

            for idx, entry in enumerate(pluginEntries):
                try:
                    entryName = str(entry.getName())
                    if not destWithin(pluginsDir, entryName):
                        skippedCount += 1
                        w(f"hooks_backup: skipped unsafe entry {entryName}")
                        continue
                    pluginId = entryName.replace(".elyx", "").replace(".plugin", "").replace(".py", "")
                    existing = controller.plugins.get(pluginId)

                    if existing and entryName.endswith(".py"):
                        contentText = readZipText(zipFile, entry)

                        backupVer = [line.split('=', 1)[1].strip(' "\'\n') for line in contentText.split('\n') if '__version__' in line and '=' in line][:1]
                        if backupVer and existing.getVersion() >= backupVer[0]:
                            skippedCount += 1
                            d(f"hooks_backup: skipped {pluginId} (same or newer version)")
                            continue

                    inputStream = zipFile.getInputStream(entry)
                    NIOFiles.copy(inputStream, File(pluginsDir, entryName).toPath(), StandardCopyOption.REPLACE_EXISTING)
                    inputStream.close()
                    importedCount += 1
                    d(f"hooks_backup: imported {pluginId}")
                except Exception as ex:
                    w(f"hooks_backup: error importing {entry.getName()}: {ex}")
                finally:
                    if loadingView[0] and total > 0:
                        updateProgress(loadingView[0], float(idx + 1) / float(total))

            zipFile.close()

            if loadingView[0]:
                updateProgress(loadingView[0], 1.0)

            pillInstalled = False
            if pillData:
                pillInstalled = installSharedPill(plugin, pillData)

            if getattr(plugin, "closed", False):
                dismissDialog()
                return

            if importedCount > 0:
                reloadDone = threading.Event()
                try:
                    pythonEngine = PluginsController.engines.get(PluginsConstants.PYTHON)
                    if pythonEngine:
                        from elyx import Runnable
                        pythonEngine.loadPlugins(Runnable(lambda: reloadDone.set()))
                        reloadDone.wait(timeout=30)
                        i(f"hooks_backup: engine reloaded after importing {importedCount} plugins")
                    else:
                        w("hooks_backup: python engine not found, skipping reload")
                except Exception as ex:
                    e(f"hooks_backup: error reloading plugins: {ex}")

                dismissDialog()
                msg = getString("imported_plugins_count_reloaded", "Imported {count} plugins successfully!").format(count=importedCount)
                if skippedCount > 0:
                    msg += " " + getString("plugins_skipped_count", "({count} skipped)").format(count=skippedCount)
                run_on_ui_thread(lambda: BulletinHelper.show_success(msg))
            else:
                dismissDialog()
                if pillInstalled:
                    run_on_ui_thread(lambda: BulletinHelper.show_success(getString("pill_imported", "Pill imported")))
                elif skippedCount > 0:
                    run_on_ui_thread(lambda: BulletinHelper.show_info(getString("plugins_skipped_count", "({count} skipped)").format(count=skippedCount)))
                else:
                    run_on_ui_thread(lambda: BulletinHelper.show_error(getString("no_plugins_imported", "No plugins were imported")))
        except Exception as ex:
            e(f"hooks_backup: failed to import plugins: {ex}")
            dismissDialog()
            if not getattr(plugin, "closed", False):
                run_on_ui_thread(lambda: BulletinHelper.show_error(getString("failed_to_import_plugins", "Failed to import plugins")))

    import threading
    threading.Thread(target=runImport, daemon=True).start()
