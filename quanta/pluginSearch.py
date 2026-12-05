import json
import os
import weakref

from java import jclass
from elyx import Runnable
from java.io import File
from android_utils import run_on_ui_thread
from hook_utils import find_class, get_private_field
from ui.bulletin import BulletinHelper
from core.qlog import d, i, w, e, recordCrash
from core.utils import getString
import core.const as const
from elyx import Callback, gen, gen2
import store as settings
from quanta.settingsTools import shareFile
from quanta.pluginHelpers import exportAllSettings


def isPermissionsPicker(activity):
    try:
        items = get_private_field(activity, "settingItems")
    except Exception:
        return None
    if items is None or int(items.size()) == 0:
        return None
    masterText = getString("perm_master_switch", "Enable Permissions")
    for idx in range(int(items.size())):
        uitem = getattr(items.get(idx), "item", None)
        if uitem is not None and str(getattr(uitem, "text", "")) == masterText:
            return True
    return False


def syncPermissionsSettingsGear(plugin, activity=None, pid=None, enabled=None):
    try:
        if activity is None:
            from client_utils import get_last_fragment
            activity = get_last_fragment()
        if activity is None or (pid is not None and pid != "quanta"):
            return
        import quanta.permissions as perms
        if enabled is None:
            enabled = bool(settings.get(perms.MASTER_KEY, False))
        actionBar = activity.getActionBar()
        if actionBar is None:
            return
        title = actionBar.getTitle()
        if title is None or str(title) != "Permissions":
            return
        View = jclass("android.view.View")
        menu = actionBar.createMenu()
        if menu is None:
            return
        if isPermissionsPicker(activity) is False:
            item = menu.getItem(1002)
            if item is not None:
                menu.setItemVisibility(1002, int(View.GONE))
            return
        item = menu.getItem(1002)
        if enabled:
            if item is None:
                R = jclass("org.telegram.messenger.R")
                item = menu.addItem(1002, int(R.drawable.msg_settings))
                if item is None:
                    return
                from android_utils import OnClickListener
                item.setOnClickListener(OnClickListener(lambda v=None: plugin.openPermissionsSettings(v)))
            else:
                menu.setItemVisibility(1002, int(View.VISIBLE))
        elif item is not None:
            menu.setItemVisibility(1002, int(View.GONE))
    except Exception as ex:
        e(f"[PluginEngine] permissions settings gear failed: {ex}")


class SettingsSearchCreateHook:
    def __init__(self, plugin):
        self.pluginRef = weakref.ref(plugin)

    def after_hooked_method(self, param):
        try:
            plugin = self.pluginRef()
            if not plugin:
                return
            activity = param.thisObject
            pluginObj = get_private_field(activity, "plugin")
            if not pluginObj:
                return
            pid = pluginObj.getId()
            if pid == "quanta":
                prefix = get_private_field(activity, "settingsLinkPrefix")
                if prefix:
                    key = {"perm_settings": "plugin_permissions", "cloud_backup": "cloud_backup_title"}.get(prefix, prefix)
                    try:
                        activity.actionBar.setTitle(getString(key, prefix.replace("_", " ").title()))
                    except Exception:
                        pass

            searchCls = plugin.settingsSearchClass()
            if not searchCls:
                return

            cached = getattr(self, "attachCache", None)
            if cached is None:
                R = jclass("org.telegram.messenger.R")
                LocaleController = jclass("org.telegram.messenger.LocaleController")
                RString = jclass("org.telegram.messenger.R$string")
                ArrayList = jclass("java.util.ArrayList")
                List = jclass("java.util.List")
                Object = jclass("java.lang.Object")
                String = jclass("java.lang.String")
                Consumer = jclass("java.util.function.Consumer")

                HistorySaver = gen(Consumer, "accept")

                attach = searchCls.getMethod("attach", Object, String, List,
                                              String, String, jclass("java.lang.Integer").TYPE, Consumer)
                Integer = jclass("java.lang.Integer")
                cached = (ArrayList, LocaleController, RString, HistorySaver, attach, Integer(int(R.drawable.outline_header_search)))
                self.attachCache = cached
            ArrayList, LocaleController, RString, HistorySaver, attach, iconVal = cached

            history = plugin.getSearchHistory(pid)
            jhistory = ArrayList()
            for q in history:
                jhistory.add(q)

            def saveHistory(lst):
                p = self.pluginRef()
                if p:
                    pylist = [lst.get(i) for i in range(lst.size())]
                    p.searchHistoryCache[pid] = pylist
                    settings.set(f"search_history_{pid}", json.dumps(pylist))
                    d(f"[PluginEngine] search history saved for {pid}: {len(pylist)} items")

            saver = HistorySaver(saveHistory)
            searchItem = attach.invoke(
                None, activity, pid, jhistory,
                getString("recent_searches", "Recent searches"),
                LocaleController.getString(RString.Search),
                iconVal,
                saver)
            if searchItem:
                d(f"[PluginEngine] search attached for {pid}")
            syncPermissionsSettingsGear(plugin, activity, pid)
            def warmSearchCache():
                try:
                    p = self.pluginRef()
                    if not p:
                        return
                    empty = ArrayList()
                    p.collectAllItems(activity, pluginObj, empty)
                except Exception as ex:
                    d(f"[PluginEngine] search prewarm failed: {ex}")
            import threading
            threading.Thread(target=warmSearchCache, daemon=True).start()
        except Exception as ex:
            e(f"[PluginEngine] search createView hook failed: {ex}")


class SettingsSearchBackHook:
    def __init__(self, plugin):
        self.pluginRef = weakref.ref(plugin)

    def before_hooked_method(self, param):
        try:
            plugin = self.pluginRef()
            if not plugin:
                return
            activity = param.thisObject
            searchCls = plugin.settingsSearchClass()
            if not searchCls:
                return
            Object = jclass("java.lang.Object")
            searching = bool(searchCls.getMethod("isSearching", Object).invoke(None, activity))
            if searching:
                actionBar = get_private_field(activity, "actionBar")
                if actionBar is not None:
                    actionBar.closeSearchField()
                param.setResult(False)
        except Exception as ex:
            e(f"[PluginEngine] search back hook failed: {ex}")


pendingDeepLinkTarget = None


class SettingsSearchFillHook:
    def __init__(self, plugin):
        self.pluginRef = weakref.ref(plugin)

    def before_hooked_method(self, param):
        try:
            target = get_private_field(param.thisObject, "targetSettingName")
            if target:
                global pendingDeepLinkTarget
                pendingDeepLinkTarget = target
        except Exception:
            pass

    def after_hooked_method(self, param):
        try:
            plugin = self.pluginRef()
            if not plugin:
                return
            activity = param.thisObject
            items = param.args[0]
            if not items:
                return
            try:
                plugin.lastSearchActivity = weakref.ref(activity)
            except Exception as ex:
                d(f"[PluginEngine] search activity ref failed: {ex}")
                pass
            searchCls = plugin.settingsSearchClass()
            if not searchCls:
                return

            List = jclass("java.util.List")
            Object = jclass("java.lang.Object")
            String = jclass("java.lang.String")

            subCallback = get_private_field(activity, "createSubFragmentCallback")
            jall = None
            pluginObj = get_private_field(activity, "plugin")
            if subCallback is None:
                if pluginObj:
                    allItems = plugin.collectAllItems(activity, pluginObj, items)
                    ArrayList = jclass("java.util.ArrayList")
                    jall = ArrayList()
                    for it in allItems:
                        jall.add(it)
            else:
                if pluginObj:
                    try:
                        isSearching = searchCls.getMethod("isSearching", Object)
                        searching = bool(isSearching.invoke(None, activity))
                    except Exception:
                        searching = False
                    if searching:
                        try:
                            subItems = plugin.collectSubItems(subCallback, pluginObj, None)
                            if subItems:
                                items.clear()
                                for it in subItems:
                                    items.add(it)
                        except Exception as ex:
                            d(f"[PluginEngine] subfragment search rebuild failed: {ex}")

            searchCls.getMethod("filterItems", List, List, Object).invoke(None, items, jall, activity)


            isHr = searchCls.getMethod("isHistoryRow", Object)
            hq = searchCls.getMethod("historyQuery", Object)
            setText = searchCls.getMethod("setSearchFieldText", Object, String)
            TextSetting = jclass("com.exteragram.messenger.plugins.models.TextSetting")
            for idx in range(items.size()):
                item = items.get(idx)
                if item is None:
                    continue
                if isHr.invoke(None, item):
                    q = hq.invoke(None, item)
                    def makeCb(query, act):
                        def cb(view):
                            try:
                                setText.invoke(None, act, query)
                            except Exception as ex:
                                d(f"[PluginEngine] search fill set text failed: {ex}")
                                pass
                        return cb
                    item.settingItem = TextSetting(q, None, None, False, False,
                                                  makeCb(q, activity), None, None, None)
            global pendingDeepLinkTarget
            target = pendingDeepLinkTarget
            if target:
                pendingDeepLinkTarget = None
                for idx in range(items.size()):
                    item = items.get(idx)
                    settingItem = getattr(item, "settingItem", None) if item is not None else None
                    if settingItem is not None and getattr(settingItem, "linkAlias", None) == target:
                        def scrollHighlight(act=activity, pos=idx):
                            try:
                                listView = None
                                cls = act.getClass()
                                while cls is not None:
                                    try:
                                        field = cls.getDeclaredField("listView")
                                        field.setAccessible(True)
                                        listView = field.get(act)
                                        break
                                    except Exception:
                                        cls = cls.getSuperclass()
                                if listView is None:
                                    return
                                listView.smoothScrollToPosition(pos)
                                IntReturnCallback = jclass("org.telegram.ui.Components.RecyclerListView$IntReturnCallback")
                                callback = gen(IntReturnCallback, "run", return_value=True, default_value=pos)(lambda: pos)
                                listView.postDelayed(Runnable(lambda: listView.highlightRow(callback)), 350)
                            except Exception as ex:
                                d(f"[deeplink] highlight failed: {ex}")
                        from android.os import Handler, Looper
                        Handler(Looper.getMainLooper()).postDelayed(Runnable(scrollHighlight), 500)
                        break
        except Exception as ex:
            e(f"[PluginEngine] search fillItems hook failed: {ex}")


class SearchHooks:
    def kickIconLoad(self, pack):
        try:
            kicked = getattr(self, "iconKicked", None)
            if kicked is None:
                kicked = self.iconKicked = set()
            if pack in kicked:
                return
            kicked.add(pack)
            MediaDataController = jclass("org.telegram.messenger.MediaDataController")
            UserConfig = jclass("org.telegram.messenger.UserConfig")
            ShortName = jclass("org.telegram.tgnet.TLRPC$TL_inputStickerSetShortName")
            inp = ShortName()
            inp.short_name = pack
            def applyIcon(result):
                try:
                    self.applyLoadedIcon(pack, result)
                except Exception as ex:
                    d(f"[PluginEngine] icon load apply failed: {ex}")
                    pass

            MediaDataController.getInstance(UserConfig.selectedAccount).getStickerSet(inp, 0, False, Callback(applyIcon))
        except Exception as ex:
            e(f"[PluginEngine] icon load kick failed: {ex}")

    def applyLoadedIcon(self, pack, stickerSet):
        try:
            waiters = getattr(self, "iconWaiters", {})
            pending = waiters.pop(pack, [])
            if stickerSet is None or stickerSet.documents is None:
                return
            ImageLocation = jclass("org.telegram.messenger.ImageLocation")
            DocumentObject = jclass("org.telegram.messenger.DocumentObject")
            TgTheme = jclass("org.telegram.ui.ActionBar.Theme")
            for view, idx in pending:
                try:
                    if idx < stickerSet.documents.size():
                        doc = stickerSet.documents.get(idx)
                        thumb = DocumentObject.getSvgThumb(doc, TgTheme.key_windowBackgroundWhiteGrayIcon, 0.2)
                        view.setColorFilter(None)
                        view.setImage(ImageLocation.getForDocument(doc), "100_100", thumb, 0, doc)
                except Exception as ex:
                    d(f"[PluginEngine] loaded icon apply failed: {ex}")
                    recordCrash("loaded icon apply", ex)
                    pass
        except Exception as ex:
            e(f"[PluginEngine] apply loaded icon failed: {ex}")

    def pluginIconView(self, ctx, jp):
        try:
            icon = None
            if jp is not None:
                try:
                    icon = jp.getIcon()
                except Exception:
                    icon = None
                if not icon:
                    try:
                        icon = jp.icon
                    except Exception:
                        icon = None
            if icon:
                iconKey = str(icon)
                iconCache = getattr(self, "iconViewCache", None)
                if iconCache is None:
                    iconCache = self.iconViewCache = {}
                cachedIcon = iconCache.get(iconKey)
                if cachedIcon is not None:
                    try:
                        cachedBitmap = cachedIcon.getImageReceiver().getBitmap()
                        if cachedBitmap is not None and cachedBitmap.isRecycled():
                            cachedBitmap = None
                    except Exception:
                        cachedBitmap = None
                    if cachedBitmap is not None:
                        try:
                            BackupImageView = jclass("org.telegram.ui.Components.BackupImageView")
                            AndroidUtilities = jclass("org.telegram.messenger.AndroidUtilities")
                            bitmapView = BackupImageView(ctx)
                            try:
                                bitmapView.setRoundRadius(AndroidUtilities.dp(16))
                            except Exception:
                                pass
                            bitmapView.setImageBitmap(cachedBitmap)
                            return bitmapView
                        except Exception:
                            pass
                pack, sep, idxText = iconKey.rpartition("/")
                if sep and pack:
                    idx = int(idxText.strip())
                    if idx >= 0:
                        AndroidUtilities = jclass("org.telegram.messenger.AndroidUtilities")
                        UserConfig = jclass("org.telegram.messenger.UserConfig")
                        MediaDataController = jclass("org.telegram.messenger.MediaDataController")
                        stickerSet = MediaDataController.getInstance(UserConfig.selectedAccount).getStickerSetByName(pack)
                        if stickerSet is None:
                            BackupImageView = jclass("org.telegram.ui.Components.BackupImageView")
                            view = BackupImageView(ctx)
                            try:
                                view.setRoundRadius(AndroidUtilities.dp(16))
                            except Exception as ex:
                                d(f"[PluginEngine] plugin icon round radius failed: {ex}")
                                pass
                            try:
                                from org.telegram.messenger import R as RTg
                                from org.telegram.ui.ActionBar import Theme as FallbackTheme
                                drawableId = getattr(RTg.drawable, "msg_plugins", 0)
                                if drawableId:
                                    view.setImageResource(drawableId)
                                    PorterDuff = jclass("android.graphics.PorterDuff")
                                    PorterDuffColorFilter = jclass("android.graphics.PorterDuffColorFilter")
                                    view.setColorFilter(PorterDuffColorFilter(FallbackTheme.getColor(FallbackTheme.key_windowBackgroundWhiteGrayText), PorterDuff.Mode.SRC_ATOP))
                            except Exception as ex:
                                d(f"[PluginEngine] plugin icon fallback drawable failed: {ex}")
                                pass
                            waiters = getattr(self, "iconWaiters", None)
                            if waiters is None:
                                waiters = self.iconWaiters = {}
                            waiters.setdefault(pack, []).append((view, idx))
                            self.kickIconLoad(pack)
                            iconCache[iconKey] = view
                            return view
                        if stickerSet is not None and stickerSet.documents is not None and idx < stickerSet.documents.size():
                            doc = stickerSet.documents.get(idx)
                            BackupImageView = jclass("org.telegram.ui.Components.BackupImageView")
                            ImageLocation = jclass("org.telegram.messenger.ImageLocation")
                            DocumentObject = jclass("org.telegram.messenger.DocumentObject")
                            TgTheme = jclass("org.telegram.ui.ActionBar.Theme")
                            view = BackupImageView(ctx)
                            try:
                                view.setRoundRadius(AndroidUtilities.dp(16))
                            except Exception as ex:
                                d(f"[PluginEngine] plugin icon round radius failed: {ex}")
                                pass
                            thumb = DocumentObject.getSvgThumb(doc, TgTheme.key_windowBackgroundWhiteGrayIcon, 0.2)
                            view.setImage(ImageLocation.getForDocument(doc), "100_100", thumb, 0, doc)
                            iconCache[iconKey] = view
                            return view
        except Exception as ex:
            e(f"[PluginEngine] plugin icon failed: {ex}")
        try:
            from android.widget import ImageView
            from org.telegram.messenger import R as RTg
            from org.telegram.ui.ActionBar import Theme
            image = ImageView(ctx)
            drawableId = getattr(RTg.drawable, "msg_plugins", 0)
            if drawableId:
                image.setImageResource(drawableId)
                image.setColorFilter(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText))
            image.setScaleType(ImageView.ScaleType.CENTER)
            return image
        except Exception:
            return None

    def setupPluginSearch(self):
        try:
            from base_plugin import MethodHook
            from com.exteragram.messenger.plugins import PluginsController

            class PluginSearchHook(MethodHook):
                def __init__(self, quanta):
                    self.quantaRef = weakref.ref(quanta)

                def before_hooked_method(self, param):
                    try:
                        quanta = self.quantaRef()
                        if not quanta:
                            return
                        import time
                        t0 = time.time()
                        activity = param.thisObject
                        loader = quanta.loadJavaClasses()
                        if loader is None:
                            return
                        quanta.beforeFillMethod.invoke(None, activity)
                        d(f"[plist] beforeFill {int((time.time() - t0) * 1000)}ms")
                    except Exception as ex:
                        e(f"[PluginEngine] Java beforeFillItems failed: {ex}")

                def after_hooked_method(self, param):
                    try:
                        quanta = self.quantaRef()
                        if not quanta:
                            return
                        import time
                        t0 = time.time()
                        items = param.args[0]
                        activity = param.thisObject
                        loader = quanta.loadJavaClasses()
                        if loader is None:
                            return
                        currentFilter = quanta.jInteger(int(quanta.currentFilter))
                        quanta.afterFillMethod.invoke(None, items, activity, currentFilter)
                        if quanta.pillsContainer and items.size() > 0:
                            from org.telegram.ui.Components import UItem
                            try:
                                pillsItem = UItem.asFullyCustom(quanta.pillsContainer)
                                insertPosition = 1 if items.size() > 1 else items.size()
                                items.add(insertPosition, pillsItem)
                            except BaseException as ex:
                                d(f"[PluginEngine] search pills insert failed: {ex}")
                                pass
                            try:
                                counts = quanta.addEmptyView(items, activity)
                            except Exception:
                                counts = None
                            run_on_ui_thread(lambda: quanta.updatePillCounts(counts))
                        d(f"[plist] afterFill {int((time.time() - t0) * 1000)}ms")
                    except Exception as ex:
                        e(f"[PluginEngine] Java afterFillItems failed: {ex}")

            class CreateViewHook(MethodHook):
                def __init__(self, quanta):
                    self.quantaRef = weakref.ref(quanta)

                def after_hooked_method(self, param):
                    try:
                        quanta = self.quantaRef()
                        if not quanta:
                            return
                        import time
                        t0 = time.time()
                        activity = param.thisObject
                        context = param.args[0]
                        quanta.storedContext = context
                        quanta.storedActivity = activity
                        quanta.addPills()
                        d(f"[plist] createView addPills {int((time.time() - t0) * 1000)}ms")
                    except Exception as ex:
                        e(f"[PluginEngine] plugin search createView hook failed: {ex}")

            PluginsActivityClass = find_class("com.exteragram.messenger.plugins.ui.PluginsActivity")
            if PluginsActivityClass:
                if self.hookByName("com.exteragram.messenger.plugins.ui.PluginsActivity", "createView", CreateViewHook(self), "hookPluginsActivityCreateViewRef", argCount=1):
                    i("[PluginEngine] hooked PluginsActivity.createView")
                if self.hookByName("com.exteragram.messenger.plugins.ui.PluginsActivity", "fillItems", PluginSearchHook(self), "hookPluginsActivityFillItemsRef", argCount=2):
                    i("[PluginEngine] hooked PluginsActivity.fillItems")
                i("[PluginEngine] enhanced plugin search enabled")
            else:
                w("[PluginEngine] PluginsActivity class not found, enhanced search disabled")
        except Exception as ex:
            e(f"[PluginEngine] failed to setup enhanced plugin search: {ex}")

    def isRecentlyUpdated(self, plugin):
        try:
            import time
            pluginId = str(plugin.getId())
            cache = getattr(self, "recentlyUpdatedCache", {})
            cacheTime = getattr(self, "recentlyUpdatedCacheTime", {})
            now = time.time()
            if pluginId in cache and (now - cacheTime.get(pluginId, 0)) < 300.0:
                return cache[pluginId]
            from com.exteragram.messenger.plugins import PluginsController
            pluginsController = PluginsController.getInstance()
            pluginPath = pluginsController.getPluginPath(plugin.getId())

            if not pluginPath:
                return False

            pluginFile = File(pluginPath)
            if not pluginFile.exists():
                return False

            lastModified = pluginFile.lastModified()
            currentTime = int(time.time() * 1000)
            oneDayMs = 24 * 60 * 60 * 1000

            result = (currentTime - lastModified) <= oneDayMs
            cache[pluginId] = result
            cacheTime[pluginId] = now
            self.recentlyUpdatedCache = cache
            self.recentlyUpdatedCacheTime = cacheTime
            return result
        except:
            return False

    def isQuantaPlugin(self, plugin):
        try:
            author = str(plugin.getAuthor()).lower()
            return const.authorHandle in author
        except:
            return False

    def onExportSettings(self, view):
        i("[PluginEngine] export all settings tapped")
        exportAllSettings()

    def exportAllPlugins(self, view):
        try:
            from com.exteragram.messenger.plugins import PluginsController
            i("[PluginEngine] export all plugins tapped")
            controller = PluginsController.getInstance()
            pluginsDir = controller.pluginsDir
            pluginFiles = pluginsDir.listFiles()

            if not pluginFiles or len(pluginFiles) == 0:
                BulletinHelper.show_error(getString("no_plugins_to_export", "No plugins to export"))
                w("[PluginEngine] no plugins to export")
                return

            pluginIds = [str(f.getName()).replace(".py", "").replace(".elyx", "") for f in pluginFiles if f.isFile() and (str(f.getName()).endswith(".py") or str(f.getName()).endswith(".elyx"))]
            i(f"[PluginEngine] exporting {len(pluginIds)} plugins")
            self.exportPlugins(pluginIds, "Plugins Backup")
        except Exception as ex:
            e(f"[PluginEngine] error exporting plugins: {ex}")
            BulletinHelper.show_error(getString("failed_to_export_plugins", "Failed to export plugins"))

    def exportPlugins(self, pluginIds, prefix="Plugins", pillData=None):
        try:
            from file_utils import get_cache_dir
            from com.exteragram.messenger.plugins import PluginsController
            from org.telegram.messenger import Utilities
            from java.io import File, FileOutputStream
            from java.util.zip import ZipOutputStream, ZipEntry, Deflater
            from java.nio.file import Files
            from java.text import SimpleDateFormat
            from java.util import Date

            controller = PluginsController.getInstance()
            cacheDir = get_cache_dir()
            randomStr = Utilities.generateRandomString(4)
            formatter = SimpleDateFormat("yyyy-MM-dd_HH-mm")
            timestamp = formatter.format(Date())
            zipFilename = f"{prefix} {timestamp} {randomStr}.plugins"
            zipFilePath = os.path.join(cacheDir, zipFilename)

            zipFile = File(zipFilePath)
            if zipFile.exists():
                zipFile.delete()

            fos = FileOutputStream(zipFile)
            zos = ZipOutputStream(fos)
            zos.setLevel(Deflater.BEST_COMPRESSION)

            if pillData:
                try:
                    zos.putNextEntry(ZipEntry("pill.json"))
                    zos.write(json.dumps(pillData).encode("utf-8"))
                    zos.closeEntry()
                except Exception as ex:
                    e(f"[PluginEngine] failed to add pill to export: {ex}")

            exportedCount = 0
            for pluginId in pluginIds:
                try:
                    pluginPath = controller.getPluginPath(pluginId)
                    if pluginPath:
                        pluginFile = File(pluginPath)
                        if pluginFile.exists():
                            entry = ZipEntry(pluginFile.getName())
                            zos.putNextEntry(entry)
                            fileBytes = Files.readAllBytes(pluginFile.toPath())
                            zos.write(fileBytes)
                            zos.closeEntry()
                            exportedCount += 1
                except Exception as ex:
                    e(f"[PluginEngine] failed to export {pluginId}: {ex}")

            zos.close()
            fos.close()

            if exportedCount == 0:
                BulletinHelper.show_error(getString("no_plugins_exported", "No plugins were exported"))
                w("[PluginEngine] no plugins were exported")
                return

            def openShare():
                shareFile(zipFile)
                BulletinHelper.show_success(getString("exported_plugins_count", "Exported {count} plugins").format(count=exportedCount))

            run_on_ui_thread(openShare)
            i(f"[PluginEngine] exported {exportedCount} plugins")
        except Exception as ex:
            e(f"[PluginEngine] error exporting plugins: {ex}")
            BulletinHelper.show_error(getString("failed_to_export_plugins", "Failed to export plugins"))

    def setupSettingsSearch(self):
        try:
            PluginSettingsActivity = find_class("com.exteragram.messenger.plugins.ui.PluginSettingsActivity")
            if not PluginSettingsActivity:
                w("[PluginEngine] PluginSettingsActivity not found, settings search disabled")
                return

            if self.hookByName("com.exteragram.messenger.plugins.ui.PluginSettingsActivity", "createView", SettingsSearchCreateHook(self), "settingsSearchCreateHook", argCount=1):
                i("[PluginEngine] hooked PluginSettingsActivity.createView")
            if self.hookByName("com.exteragram.messenger.plugins.ui.PluginSettingsActivity", "fillItems", SettingsSearchFillHook(self), "settingsSearchFillHook", argCount=2):
                i("[PluginEngine] hooked PluginSettingsActivity.fillItems")
            if self.hookByName("com.exteragram.messenger.plugins.ui.PluginSettingsActivity", "onBackPressed", SettingsSearchBackHook(self), "settingsSearchBackHook", argCount=1):
                i("[PluginEngine] hooked PluginSettingsActivity.onBackPressed")
            i("[PluginEngine] plugin settings search enabled")

        except Exception as ex:
            e(f"[PluginEngine] failed to setup plugin settings search: {ex}")

    def settingsSearchClass(self):
        cls = getattr(self, "settingsSearchClassCache", None)
        if cls is not None:
            return cls
        try:
            from core.dexloader import loadClass
            ChatActivityClass = self.resolveClass("org.telegram.ui.ChatActivity")
            if not ChatActivityClass:
                return None
            appLoader = ChatActivityClass.getClass().getClassLoader()
            cls = loadClass("classes9.dex", "com.quanta.search.QuantaSettingsSearch", appLoader)
            if cls is not None:
                self.settingsSearchClassCache = cls
            return cls
        except Exception as ex:
            return None

    def getSearchHistory(self, pluginId):
        history = self.searchHistoryCache.get(pluginId)
        if history is None:
            historyStr = settings.get(f"search_history_{pluginId}", "")
            d(f"[PluginEngine] search history loaded for {pluginId}: {len(historyStr)} chars")
            if historyStr:
                try:
                    history = json.loads(historyStr)
                except Exception as ex:
                    e(f"[PluginEngine] failed to parse search history for {pluginId}: {ex}")
                    history = []
            else:
                history = []
            self.searchHistoryCache[pluginId] = history
        return list(history)

    def toUItem(self, pyObj, plugin, parentPrefix=None):
        try:
            UItem = jclass("org.telegram.ui.Components.UItem")
            PC = jclass("com.exteragram.messenger.plugins.PluginsController")
            AppLoader = jclass("org.telegram.messenger.ApplicationLoader")

            TextSetting = jclass("com.exteragram.messenger.plugins.models.TextSetting")
            SwitchSetting = jclass("com.exteragram.messenger.plugins.models.SwitchSetting")
            SelectorSetting = jclass("com.exteragram.messenger.plugins.models.SelectorSetting")
            InputSetting = jclass("com.exteragram.messenger.plugins.models.InputSetting")
            HeaderSetting = jclass("com.exteragram.messenger.plugins.models.HeaderSetting")
            DividerSetting = jclass("com.exteragram.messenger.plugins.models.DividerSetting")
            EditTextSetting = jclass("com.exteragram.messenger.plugins.models.EditTextSetting")

            clsName = pyObj.__class__.__name__
            key = getattr(pyObj, 'key', None)
            text = getattr(pyObj, 'text', None)

            icon = getattr(pyObj, 'icon', None)
            iconRes = 0
            if icon:
                ctx = AppLoader.applicationContext
                iconRes = ctx.getResources().getIdentifier(icon, "drawable", ctx.getPackageName())

            onLongClick = getattr(pyObj, 'on_long_click', None)
            rawLinkAlias = getattr(pyObj, 'link_alias', None)
            linkAlias = f"{parentPrefix}:{rawLinkAlias}" if parentPrefix and rawLinkAlias else rawLinkAlias

            item = None
            setting = None

            if clsName == 'Header':
                if text:
                    setting = HeaderSetting(text)
                    item = UItem.asHeader(text)

            elif clsName == 'Switch':
                if key and text:
                    default = getattr(pyObj, 'default', False) or False
                    subtext = getattr(pyObj, 'subtext', None)
                    onChange = getattr(pyObj, 'on_change', None)

                    setting = SwitchSetting(key, text, default, subtext, icon, onChange, onLongClick, linkAlias)

                    val = PC.getInstance().getPluginSettingBoolean(plugin.getId(), key, default)
                    if subtext:
                        item = UItem.asButtonCheck(0, text, subtext, iconRes) if iconRes else UItem.asButtonCheck(0, text, subtext)
                    else:
                        item = UItem.asCheck(0, text, iconRes)

                    if item:
                        item.setChecked(val)

            elif clsName == 'EditText':
                if key:
                    hint = getattr(pyObj, 'hint', "")
                    default = getattr(pyObj, 'default', "")
                    multiline = getattr(pyObj, 'multiline', False)
                    maxLen = int(getattr(pyObj, 'max_length', 0) or 0)
                    mask = getattr(pyObj, 'mask', None)
                    onChange = getattr(pyObj, 'on_change', None)

                    setting = EditTextSetting(key, hint, default, multiline, maxLen, mask, onChange)
                    val = PC.getInstance().getPluginSettingString(plugin.getId(), key, default)

                    try:
                        EditTextCell = jclass("org.telegram.ui.Cells.EditTextCell")
                        Theme = jclass("org.telegram.ui.ActionBar.Theme")
                        TextWatcher = jclass("android.text.TextWatcher")

                        cell = EditTextCell(AppLoader.applicationContext, hint, multiline, False, maxLen, None)
                        cell.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite))
                        cell.setText(val)

                        watcherState = {"old": "", "updating": False}
                        def beforeTextChanged(s, start, count, after):
                            if watcherState["updating"]: return
                            watcherState["old"] = str(s)

                        def onTextChanged(s, start, before, count): pass

                        def afterTextChanged(s):
                            if watcherState["updating"]: return
                            newTxt = str(s)
                            if newTxt == watcherState["old"]: return

                            PC.getInstance().setPluginSetting(plugin.getId(), key, newTxt)
                            if onChange:
                                try: onChange(newTxt)
                                except Exception as ex:
                                    e(f"[PluginEngine] input text callback failed: {ex}")
                                    pass

                        EditTextWatcher = gen2(TextWatcher, beforeTextChanged=beforeTextChanged, onTextChanged=onTextChanged, afterTextChanged=afterTextChanged)
                        watcher = EditTextWatcher()
                        cell.editText.addTextChangedListener(watcher)
                        item = UItem.asCustom(cell)

                    except BaseException as ex:
                        d(f"[PluginEngine] input cell create failed: {ex}")
                        pass

            elif clsName == 'Input':
                if key and text:
                    default = getattr(pyObj, 'default', "")
                    subtext = getattr(pyObj, 'subtext', None)
                    onChange = getattr(pyObj, 'on_change', None)

                    setting = InputSetting(key, text, default, subtext, icon, onChange, onLongClick, linkAlias)
                    val = PC.getInstance().getPluginSettingString(plugin.getId(), key, default)

                    item = UItem.asButton(0, text, val)
                    if iconRes and item: item.iconResId = iconRes

            elif clsName == 'Selector':
                if key and text:
                    items = getattr(pyObj, 'items', None)
                    if items:
                        default = getattr(pyObj, 'default', 0)
                        onChange = getattr(pyObj, 'on_change', None)
                        itemsList = list(items)

                        setting = SelectorSetting(key, text, default, itemsList, icon, onChange, onLongClick, linkAlias)
                        val = PC.getInstance().getPluginSettingInt(plugin.getId(), key, default)

                        if val < 0 or val >= len(items): val = 0
                        item = UItem.asButton(0, text, items[val])
                        if iconRes and item: item.iconResId = iconRes

            elif clsName == 'Text':
                if text:
                    accent = getattr(pyObj, 'accent', False) or False
                    red = getattr(pyObj, 'red', False) or False
                    onClick = getattr(pyObj, 'on_click', None)
                    createSub = getattr(pyObj, 'create_sub_fragment', None)

                    subtext = getattr(pyObj, 'subtext', None)
                    setting = TextSetting(text, subtext, icon, accent, red, onClick, createSub, onLongClick, linkAlias)
                    item = UItem.asButton(0, text)
                    if iconRes and item: item.iconResId = iconRes
                    if item:
                        if accent: item = item.accent()
                        if red: item = item.red()

            elif clsName == 'Divider':
                txt = getattr(pyObj, 'text', "") or ""
                setting = DividerSetting(txt)
                item = UItem.asShadow(txt)
            elif clsName == 'Custom' or (clsName == 'dict' and isinstance(pyObj, dict) and pyObj.get('type') == 'custom'):
                if clsName == 'dict':
                    item = None
                    factory = pyObj.get('factory')
                    rawLinkAlias = pyObj.get('link_alias')
                    linkAlias = f"{parentPrefix}:{rawLinkAlias}" if parentPrefix and rawLinkAlias else rawLinkAlias
                    onClick = None
                    createSub = None
                else:
                    item = getattr(pyObj, 'item', None)
                    factory = getattr(pyObj, 'factory', None)
                    onClick = getattr(pyObj, 'on_click', None)
                    createSub = getattr(pyObj, 'create_sub_fragment', None)
                if item is None and factory is not None:
                    try:
                        item = factory.create(None, None, None)
                    except Exception:
                        item = None
                if item is None:
                    view = getattr(pyObj, 'view', None)
                    if view is not None:
                        try:
                            item = UItem.asCustom(view)
                        except Exception:
                            item = None
                if item is not None:
                    if text:
                        try:
                            item.text = text
                        except Exception:
                            pass
                    if onClick is not None or createSub is not None:
                        try:
                            CustomSetting = jclass("com.exteragram.messenger.plugins.models.CustomSetting")
                            CustomSetting(item, onClick, createSub, onLongClick, linkAlias)
                        except Exception as ex:
                            d(f"[PluginEngine] custom setting create failed: {ex}")
                            pass
                    if linkAlias:
                        try:
                            item.object2 = linkAlias
                        except BaseException as ex:
                            d(f"[PluginEngine] custom setting link alias failed: {ex}")
                            pass

            if item and setting:
                item.settingItem = setting
                if key: item.object2 = key

            return item

        except Exception as ex:
            e(f"[PluginEngine] failed to create uitem from py object: {ex}")
            return None

    def collectAllItems(self, activity, plugin, items):
        cacheKey = None
        try:
            from core.utils import selectedLanguage
            PC0 = jclass("com.exteragram.messenger.plugins.PluginsController")
            cacheKey = (str(plugin.getId()), str(selectedLanguage()), int(PC0.getInstance().plugins.size()))
            cache = getattr(self, "searchCollectCache", None)
            if cache is None:
                cache = self.searchCollectCache = {}
            if cacheKey in cache:
                return cache[cacheKey]
        except Exception:
            cacheKey = None
        allItems = []

        try:
            try:
                self.esCollecting = True
            except Exception as ex:
                d(f"[PluginEngine] collect flag set failed: {ex}")
                pass
            for idx in range(items.size()):
                item = items.get(idx)
                if item:
                    allItems.append(item)

            PC = jclass("com.exteragram.messenger.plugins.PluginsController")
            mainSettings = PC.getInstance().getPluginSettingsList(plugin.getId())

            if mainSettings:
                for idx in range(mainSettings.size()):
                    setting = mainSettings.get(idx)
                    if setting is None:
                        continue

                    if hasattr(setting, 'createSubFragmentCallback') and setting.createSubFragmentCallback:
                        parentLinkAlias = getattr(setting, 'linkAlias', None)
                        if parentLinkAlias in ("quanta_footer", "others"):
                            continue
                        subItems = self.collectSubItems(setting.createSubFragmentCallback, plugin, parentLinkAlias)
                        allItems.extend(subItems)

            for alias, builder in (
                ("general", self.generalSettings),
                ("appearance", self.appearanceSettings),
                ("chats", self.chatsSettings),
                ("plugin_permissions", self.pluginPermissionsPicker),
            ):
                subItems = self.collectSubItems(builder, plugin, alias)
                allItems.extend(subItems)
            d(f"[PluginEngine] collected {len(allItems)} items for search")
            if cacheKey is not None:
                try:
                    self.searchCollectCache[cacheKey] = allItems
                except Exception as ex:
                    d(f"[PluginEngine] collect cache store failed: {ex}")
                    pass

        except Exception as ex:
            e(f"[PluginEngine] failed to collect all items: {ex}")
        finally:
            try:
                self.esCollecting = False
            except Exception as ex:
                d(f"[PluginEngine] collect flag clear failed: {ex}")
                pass

        return allItems

    def collectSubItems(self, callback, plugin, parentPrefix=None):
        subItems = []

        try:
            pyResult = callback()
            if not pyResult:
                return subItems

            for pyItem in pyResult:
                if pyItem is None:
                    continue
                if getattr(pyItem, 'link_alias', None) == "others":
                    continue

                try:
                    item = self.toUItem(pyItem, plugin, parentPrefix)
                    if item and not getattr(pyItem, 'skip_search', False):
                        subItems.append(item)

                    if hasattr(pyItem, 'create_sub_fragment') and pyItem.create_sub_fragment and not getattr(pyItem, 'skip_search_collect', False) and getattr(pyItem, 'link_alias', None) != "pinned_reactions":
                        itemLinkAlias = getattr(pyItem, 'link_alias', None)
                        nestedPrefix = f"{parentPrefix}:{itemLinkAlias}" if parentPrefix and itemLinkAlias else (itemLinkAlias or parentPrefix)
                        nestedItems = self.collectSubItems(pyItem.create_sub_fragment, plugin, nestedPrefix)
                        subItems.extend(nestedItems)

                except Exception as ex:
                    e(f"[PluginEngine] failed to collect sub item: {ex}")

        except Exception as ex:
            e(f"[PluginEngine] failed to collect sub items: {ex}")

        return subItems
