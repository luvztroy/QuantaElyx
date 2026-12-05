import json
import time
import os

from android_utils import run_on_ui_thread
from client_utils import get_last_fragment
from ui.bulletin import BulletinHelper
from ui.settings import Header, Text, Divider

from core.qlog import d, i, e
from core.utils import getString
import store as settings


class DebugHooks:
    def debugPage(self):
        return [
            Header(text=getString("updates", "Updates")),
            Text(text=getString("check_update", "Check for Plugin Updates"), accent=True, on_click=lambda v: self.checkUpdates()),
            Text(text=getString("preview_update_sheet", "Preview update sheet"), accent=True, on_click=lambda v: self.onPreviewUpdateSheet()),
            Header(text=getString("general", "General")),
            self.switchRow("show_logs", getString("enable_debug_logging_quanta", "Enable Debug Logging"), False, lambda v: self.onShowLogsChanged(v)),
            self.switchRow("show_restart_menu", getString("quanta_show_restart", "Show Restart in Drawer"), False, lambda v: self.onRestartToggleChanged(v)),
            self.switchRow("marquee_rows", getString("marquee_rows", "Scroll Long Row Text"), True, lambda v: self.onMarqueeRowsChanged(v)),
            Header(text="Diagnostics"),
            *self.diagnosticsRows(),
            Text(text="View logs", accent=True, on_click=lambda v: self.viewLogs()),
            *self.flagsRows(),
            Divider(),
            Text(text="Browse Quanta files", accent=True, on_click=lambda v: self.showFilesSheet()),
            Text(text=getString("delete", "Delete"), icon="msg_delete", red=True, on_click=lambda v: self.showDeleteSheet()),
        ]

    def onPreviewUpdateSheet(self):
        try:
            from quanta.updater import previewStartupSheet
            previewStartupSheet(self)
        except Exception as ex:
            e(f"[PluginEngine] preview update sheet failed: {ex}")
        try:
            from com.exteragram.messenger.plugins import PluginsController
            from org.telegram.messenger import NotificationCenter

            def reloadSettings():
                PluginsController.getInstance().loadPluginSettings("quanta")
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.pluginSettingsRegistered, "quanta")
            run_on_ui_thread(reloadSettings)
        except Exception as ex:
            d(f"[PluginEngine] preview settings reload failed: {ex}")
            pass

    def flagsRows(self):
        try:
            from core.flags import lastSyncedText
            rows = [Header(text="Feature Flags")]
            rows.append(Divider(text=f"Last synced: {lastSyncedText()}."))
            return rows
        except Exception as ex:
            e(f"[PluginEngine] flags rows failed: {ex}")
            return []

    def showDeleteSheet(self):
        try:
            from org.telegram.ui.ActionBar import BottomSheet, Theme
            from org.telegram.ui.Components import LayoutHelper
            from org.telegram.messenger import AndroidUtilities
            from org.telegram.ui.Components import CheckBox2
            from android.widget import LinearLayout, TextView, FrameLayout
            from android.view import Gravity, View, HapticFeedbackConstants
            from android.util import TypedValue
            from androidx.core.widget import NestedScrollView
            from android.graphics.drawable import GradientDrawable
            from android_utils import OnClickListener
            fragment = get_last_fragment()
            if fragment is None:
                return
            context = fragment.getContext()
            items = ["Clear logs", "Delete Quanta files", getString("reset_shared_preferences", "Reset Shared Preferences"), "Delete permission fingerprints", "Delete locale folder"]
            selected = set()
            checkboxes = {}
            bottomSheet = BottomSheet(context, False, fragment.getResourceProvider())
            bottomSheet.setApplyBottomPadding(False)
            bottomSheet.setApplyTopPadding(False)
            bottomSheet.fixNavigationBar(Theme.getColor(Theme.key_windowBackgroundGray))
            root = FrameLayout(context)
            sheetBg = GradientDrawable()
            sheetBg.setCornerRadii([AndroidUtilities.dp(24), AndroidUtilities.dp(24), AndroidUtilities.dp(24), AndroidUtilities.dp(24), 0, 0, 0, 0])
            sheetBg.setColor(Theme.getColor(Theme.key_windowBackgroundGray))
            root.setBackground(sheetBg)
            scrollView = NestedScrollView(context)
            root.addView(scrollView, LayoutHelper.createFrame(-1, -1, Gravity.TOP, 0, 0, 0, 0))
            contentLayout = LinearLayout(context)
            contentLayout.setOrientation(LinearLayout.VERTICAL)
            scrollView.addView(contentLayout, LayoutHelper.createFrame(-1, -2, Gravity.TOP, 0, 0, 0, 0))
            handle = View(context)
            handleBg = GradientDrawable()
            handleBg.setCornerRadius(AndroidUtilities.dp(2))
            handleBg.setColor(Theme.getColor(Theme.key_dialogTextGray3))
            handle.setBackground(handleBg)
            contentLayout.addView(handle, LayoutHelper.createLinear(36, 4, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 10, 0, 14))
            headerRow = LinearLayout(context)
            headerRow.setOrientation(LinearLayout.HORIZONTAL)
            headerRow.setGravity(Gravity.CENTER_VERTICAL)
            contentLayout.addView(headerRow, LayoutHelper.createLinear(-1, -2, Gravity.TOP, 16, 0, 16, 0))
            titleBlock = LinearLayout(context)
            titleBlock.setOrientation(LinearLayout.VERTICAL)
            headerRow.addView(titleBlock, LayoutHelper.createLinear(0, -2, 1.0, Gravity.CENTER_VERTICAL, 0, 0, 0, 0))
            titleView = TextView(context)
            titleView.setText(getString("delete", "Delete"))
            titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20)
            titleView.setTypeface(AndroidUtilities.bold())
            titleView.setTextColor(Theme.getColor(Theme.key_dialogTextBlack))
            titleBlock.addView(titleView, LayoutHelper.createLinear(-2, -2, Gravity.TOP, 0, 0, 0, 0))
            subtitleView = TextView(context)
            subtitleView.setText(getString("choose_what_to_delete", "Choose what to delete"))
            subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13)
            subtitleView.setTextColor(Theme.getColor(Theme.key_dialogTextGray3))
            titleBlock.addView(subtitleView, LayoutHelper.createLinear(-2, -2, Gravity.TOP, 0, 2, 0, 0))
            selectAllView = TextView(context)
            selectAllView.setText(getString("select_all", "Select all"))
            selectAllView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13)
            selectAllView.setTypeface(AndroidUtilities.bold())
            selectAllView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText))
            selectAllView.setGravity(Gravity.CENTER)
            selectAllView.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(18), Theme.getColor(Theme.key_windowBackgroundWhite)))
            selectAllView.setClickable(True)
            def onSelectAll(v):
                if len(selected) == len(items):
                    selected.clear()
                    for cb in checkboxes.values():
                        cb.setChecked(False, True)
                    selectAllView.setText(getString("select_all", "Select all"))
                else:
                    selected.clear()
                    for idx in range(len(items)):
                        selected.add(idx)
                        checkboxes[idx].setChecked(True, True)
                    selectAllView.setText(getString("deselect_all", "Deselect All"))
            selectAllView.setOnClickListener(OnClickListener(onSelectAll))
            headerRow.addView(selectAllView, LayoutHelper.createLinear(-2, 36, Gravity.CENTER_VERTICAL, 8, 0, 0, 0))
            selectAllView.setPadding(AndroidUtilities.dp(14), 0, AndroidUtilities.dp(14), 0)
            card = LinearLayout(context)
            card.setOrientation(LinearLayout.VERTICAL)
            card.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(14), Theme.getColor(Theme.key_windowBackgroundWhite)))
            contentLayout.addView(card, LayoutHelper.createLinear(-1, -2, Gravity.TOP, 16, 16, 16, 0))
            def onItemClick(v, itemIndex):
                try:
                    v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                except Exception:
                    pass
                checkbox = checkboxes.get(itemIndex)
                if checkbox:
                    if itemIndex in selected:
                        selected.remove(itemIndex)
                        checkbox.setChecked(False, True)
                    else:
                        selected.add(itemIndex)
                        checkbox.setChecked(True, True)
                if len(selected) == len(items):
                    selectAllView.setText(getString("deselect_all", "Deselect All"))
                else:
                    selectAllView.setText(getString("select_all", "Select all"))
            for idx, itemText in enumerate(items):
                row = LinearLayout(context)
                row.setOrientation(LinearLayout.HORIZONTAL)
                row.setGravity(Gravity.CENTER_VERTICAL)
                row.setClickable(True)
                row.setPadding(AndroidUtilities.dp(14), 0, AndroidUtilities.dp(14), 0)
                card.addView(row, LayoutHelper.createLinear(-1, 44, Gravity.TOP, 0, 0, 0, 0))
                labelView = TextView(context)
                labelView.setText(itemText)
                labelView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15)
                labelView.setTextColor(Theme.getColor(Theme.key_dialogTextBlack))
                labelView.setGravity(Gravity.CENTER_VERTICAL)
                row.addView(labelView, LayoutHelper.createLinear(0, -1, 1.0, Gravity.CENTER_VERTICAL, 0, 0, 0, 0))
                checkbox = CheckBox2(context, 21, fragment.getResourceProvider())
                checkbox.setColor(Theme.key_dialogRoundCheckBox, Theme.key_checkboxDisabled, Theme.key_dialogRoundCheckBoxCheck)
                checkbox.setDrawUnchecked(True)
                checkbox.setDrawBackgroundAsArc(10)
                checkbox.setChecked(False, False)
                checkbox.setVisibility(1)
                checkboxes[idx] = checkbox
                row.addView(checkbox, LayoutHelper.createLinear(24, 24, Gravity.CENTER_VERTICAL, 0, 0, 0, 0))
                row.setOnClickListener(OnClickListener(lambda v, itemIndex=idx: onItemClick(v, itemIndex)))
            contentLayout.setPadding(0, 0, 0, AndroidUtilities.dp(100))
            footer = LinearLayout(context)
            footer.setOrientation(LinearLayout.HORIZONTAL)
            footer.setGravity(Gravity.CENTER_VERTICAL)
            footer.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray))
            footer.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(12), AndroidUtilities.dp(16), AndroidUtilities.dp(28))
            root.addView(footer, LayoutHelper.createFrame(-1, -2, Gravity.BOTTOM, 0, 0, 0, 0))
            deleteButton = TextView(context)
            deleteButton.setText(getString("delete", "Delete"))
            deleteButton.setTextColor(Theme.getColor(Theme.key_featuredStickers_buttonText))
            deleteButton.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16)
            deleteButton.setTypeface(AndroidUtilities.bold())
            deleteButton.setGravity(Gravity.CENTER)
            deleteButton.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(25), Theme.getColor(Theme.key_featuredStickers_addButton)))
            try:
                deleteButton.setForeground(Theme.AdaptiveRipple.rect(Theme.getColor(Theme.key_featuredStickers_addButton), float(AndroidUtilities.dp(25))))
            except Exception:
                pass
            deleteButton.setClickable(True)
            deleteButton.setSingleLine(True)
            def onDelete(v):
                chosen = set(selected)
                try:
                    bottomSheet.dismiss()
                except Exception:
                    pass
                if not chosen:
                    return
                if 0 in chosen:
                    self.clearLogs()
                resetChosen = 2 in chosen
                if 1 in chosen:
                    self.deleteQuantaData(autoReload=not resetChosen)
                if resetChosen:
                    self.resetWithUndo()
                if 3 in chosen:
                    self.resetPluginPermissions()
                if 4 in chosen:
                    self.deleteLocaleFolder()
            deleteButton.setOnClickListener(OnClickListener(onDelete))
            footer.addView(deleteButton, LayoutHelper.createLinear(-1, 50, Gravity.CENTER_VERTICAL, 0, 0, 0, 0))
            bottomSheet.setCustomView(root)
            bottomSheet.show()
        except Exception as ex:
            e(f"[PluginEngine] delete sheet failed: {ex}")

    def deleteLocaleFolder(self):
        try:
            import shutil
            from core.dexstore import localesDir
            from core.utils import clearCachedLanguage
            folder = localesDir()
            if folder and os.path.isdir(folder):
                shutil.rmtree(folder, ignore_errors=True)
            clearCachedLanguage()
            i("[PluginEngine] locale folder deleted")
            BulletinHelper.show_success("Locale folder deleted")
        except Exception as ex:
            e(f"[PluginEngine] delete locale folder failed: {ex}")

    def resetPluginPermissions(self):
        try:
            import quanta.permissions as perms
            if perms.backend() is None:
                return
            from java import jclass
            from com.exteragram.messenger.plugins import PluginsController
            controller = PluginsController.getInstance()
            ids = jclass("java.util.ArrayList")(controller.plugins.keySet())
            done = 0
            for idx in range(ids.size()):
                pid = str(ids.get(idx))
                if pid == "quanta":
                    continue
                try:
                    perms.clear(pid)
                    perms.setLevel(pid, perms.TRUSTED)
                    perms.setGranted(pid, list(perms.REQUESTABLE))
                    current = self.pluginCodeSignature(pid)
                    if current is not None:
                        perms.setFingerprint(pid, current)
                    self.syncPermissionMirrors(pid)
                    done += 1
                except Exception as ex:
                    e(f"[PluginEngine] permission reset failed for {pid}: {ex}")
            i(f"[PluginEngine] permission fingerprints deleted, full access granted to {done} plugins")
            BulletinHelper.show_success("Plugin permissions reset — every plugin now has full access")
        except Exception as ex:
            e(f"[PluginEngine] permission reset failed: {ex}")

    def showFilesSheet(self):
        try:
            from org.telegram.ui.ActionBar import BottomSheet, Theme
            from org.telegram.ui.Components import LayoutHelper
            from org.telegram.messenger import AndroidUtilities, R as RTg
            from android.widget import LinearLayout, TextView, FrameLayout, ImageView
            from android.view import Gravity, View, HapticFeedbackConstants
            from android.text import TextUtils
            from android.util import TypedValue
            from androidx.core.widget import NestedScrollView
            from android.graphics.drawable import GradientDrawable
            from android_utils import OnClickListener
            from java.io import File as JavaFile
            import quanta.logViewer as logViewer
            from quanta.settingsTools import shareFile
            fragment = get_last_fragment()
            if fragment is None:
                return
            context = fragment.getContext()
            roots = []
            appBase = settings._filesDir()
            if appBase is not None:
                roots.append(("App files", os.path.join(appBase, "quanta")))
            try:
                from file_utils import get_files_dir, get_cache_dir
                pluginBase = get_files_dir()
                if pluginBase is not None:
                    roots.append(("Plugin files", os.path.join(pluginBase, "quanta")))
                cacheBase = get_cache_dir()
                if cacheBase is not None:
                    roots.append(("Cache", os.path.join(cacheBase, "quanta")))
            except Exception:
                pass
            seen = set()
            groups = []
            for label, quantaDir in roots:
                real = os.path.realpath(quantaDir)
                if real in seen:
                    continue
                seen.add(real)
                files = []
                if os.path.isdir(quantaDir):
                    for dirpath, dirs, names in os.walk(quantaDir):
                        for name in names:
                            full = os.path.join(dirpath, name)
                            try:
                                size = os.path.getsize(full)
                                mtime = os.path.getmtime(full)
                            except Exception:
                                continue
                            files.append((os.path.relpath(full, quantaDir), full, size, mtime))
                files.sort(key=lambda item: item[0])
                if files:
                    groups.append((label, files))

            def formatSize(size):
                if size < 1024:
                    return f"{size} B"
                if size < 1024 * 1024:
                    return f"{size / 1024:.0f} KB"
                return f"{size / (1024 * 1024):.1f} MB"

            def formatDate(mtime):
                return time.strftime("%d %b %Y, %I:%M %p", time.localtime(mtime))

            bottomSheet = BottomSheet(context, False, fragment.getResourceProvider())
            bottomSheet.setApplyBottomPadding(False)
            bottomSheet.setApplyTopPadding(False)
            bottomSheet.fixNavigationBar(Theme.getColor(Theme.key_windowBackgroundGray))
            root = FrameLayout(context)
            sheetBg = GradientDrawable()
            sheetBg.setCornerRadii([AndroidUtilities.dp(24), AndroidUtilities.dp(24), AndroidUtilities.dp(24), AndroidUtilities.dp(24), 0, 0, 0, 0])
            sheetBg.setColor(Theme.getColor(Theme.key_windowBackgroundGray))
            root.setBackground(sheetBg)
            scrollView = NestedScrollView(context)
            root.addView(scrollView, LayoutHelper.createFrame(-1, -1, Gravity.TOP, 0, 0, 0, 0))
            contentLayout = LinearLayout(context)
            contentLayout.setOrientation(LinearLayout.VERTICAL)
            scrollView.addView(contentLayout, LayoutHelper.createFrame(-1, -2, Gravity.TOP, 0, 0, 0, 0))
            handle = View(context)
            handleBg = GradientDrawable()
            handleBg.setCornerRadius(AndroidUtilities.dp(2))
            handleBg.setColor(Theme.getColor(Theme.key_dialogTextGray3))
            handle.setBackground(handleBg)
            contentLayout.addView(handle, LayoutHelper.createLinear(36, 4, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 10, 0, 14))
            headerRow = LinearLayout(context)
            headerRow.setOrientation(LinearLayout.HORIZONTAL)
            headerRow.setGravity(Gravity.CENTER_VERTICAL)
            contentLayout.addView(headerRow, LayoutHelper.createLinear(-1, -2, Gravity.TOP, 16, 0, 16, 0))
            titleBlock = LinearLayout(context)
            titleBlock.setOrientation(LinearLayout.VERTICAL)
            headerRow.addView(titleBlock, LayoutHelper.createLinear(0, -2, 1.0, Gravity.CENTER_VERTICAL, 0, 0, 0, 0))
            titleView = TextView(context)
            titleView.setText(getString("quanta_files", "Quanta files"))
            titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20)
            titleView.setTypeface(AndroidUtilities.bold())
            titleView.setTextColor(Theme.getColor(Theme.key_dialogTextBlack))
            titleBlock.addView(titleView, LayoutHelper.createLinear(-2, -2, Gravity.TOP, 0, 0, 0, 0))
            subtitleView = TextView(context)
            subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13)
            subtitleView.setTextColor(Theme.getColor(Theme.key_dialogTextGray3))
            titleBlock.addView(subtitleView, LayoutHelper.createLinear(-2, -2, Gravity.TOP, 0, 2, 0, 0))
            remaining = {"count": sum(len(files) for _, files in groups), "total": sum(item[2] for _, files in groups for item in files)}

            def updateSubtitle():
                subtitleView.setText(f"{remaining['count']} files · {formatSize(remaining['total'])}")

            updateSubtitle()
            textExts = {".json", ".txt", ".log", ".md", ".xml", ".yaml", ".yml", ".properties"}

            def onView(rel, full, size):
                try:
                    ext = os.path.splitext(full)[1].lower()
                    if ext in textExts:
                        logViewer.viewTextFile(full, rel)
                    else:
                        BulletinHelper.show_info(f"{rel} · {formatSize(size)}")
                except Exception as ex:
                    e(f"[PluginEngine] file view failed: {ex}")

            def onShare(v, rel, full):
                try:
                    v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                except Exception:
                    pass
                try:
                    shareFile(JavaFile(full))
                except Exception as ex:
                    e(f"[PluginEngine] file share failed: {ex}")

            def addEmptyRow(card):
                emptyView = TextView(context)
                emptyView.setText(getString("no_files", "No files"))
                emptyView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15)
                emptyView.setTextColor(Theme.getColor(Theme.key_dialogTextGray3))
                emptyView.setGravity(Gravity.CENTER)
                emptyView.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(14), AndroidUtilities.dp(14), AndroidUtilities.dp(14))
                card.addView(emptyView, LayoutHelper.createLinear(-1, -2, Gravity.TOP, 0, 0, 0, 0))

            def onDelete(v, rel, full, size, row, card):
                try:
                    v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                except Exception:
                    pass
                try:
                    os.remove(full)
                except Exception as ex:
                    e(f"[PluginEngine] file delete failed: {ex}")
                    BulletinHelper.show_error(f"Could not delete {rel}")
                    return
                remaining["count"] -= 1
                remaining["total"] -= size
                card.removeView(row)
                updateSubtitle()
                if card.getChildCount() == 0:
                    addEmptyRow(card)
                BulletinHelper.show_success(f"Deleted {rel}")

            def addFileRow(card, rel, full, size, mtime):
                row = LinearLayout(context)
                row.setOrientation(LinearLayout.HORIZONTAL)
                row.setGravity(Gravity.CENTER_VERTICAL)
                row.setClickable(True)
                row.setPadding(AndroidUtilities.dp(14), 0, AndroidUtilities.dp(14), 0)
                card.addView(row, LayoutHelper.createLinear(-1, 58, Gravity.TOP, 0, 0, 0, 0))
                textBlock = LinearLayout(context)
                textBlock.setOrientation(LinearLayout.VERTICAL)
                row.addView(textBlock, LayoutHelper.createLinear(0, -2, 1.0, Gravity.CENTER_VERTICAL, 0, 0, 0, 0))
                nameView = TextView(context)
                nameView.setText(rel)
                nameView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15)
                nameView.setTextColor(Theme.getColor(Theme.key_dialogTextBlack))
                nameView.setSingleLine(True)
                nameView.setEllipsize(TextUtils.TruncateAt.END)
                textBlock.addView(nameView, LayoutHelper.createLinear(-1, -2, Gravity.TOP, 0, 0, 0, 0))
                detailView = TextView(context)
                detailView.setText(f"{formatSize(size)} · {formatDate(mtime)}")
                detailView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13)
                detailView.setTextColor(Theme.getColor(Theme.key_dialogTextGray3))
                detailView.setSingleLine(True)
                detailView.setEllipsize(TextUtils.TruncateAt.END)
                textBlock.addView(detailView, LayoutHelper.createLinear(-1, -2, Gravity.TOP, 0, 2, 0, 0))
                iconColor = Theme.getColor(Theme.key_windowBackgroundWhiteGrayIcon)
                shareIcon = ImageView(context)
                shareIcon.setImageResource(RTg.drawable.msg_shareout)
                shareIcon.setColorFilter(iconColor)
                shareIcon.setClickable(True)
                shareIcon.setPadding(AndroidUtilities.dp(6), AndroidUtilities.dp(6), AndroidUtilities.dp(6), AndroidUtilities.dp(6))
                row.addView(shareIcon, LayoutHelper.createLinear(36, 36, Gravity.CENTER_VERTICAL, 4, 0, 0, 0))
                deleteIcon = ImageView(context)
                deleteIcon.setImageResource(RTg.drawable.msg_delete)
                deleteIcon.setColorFilter(iconColor)
                deleteIcon.setClickable(True)
                deleteIcon.setPadding(AndroidUtilities.dp(6), AndroidUtilities.dp(6), AndroidUtilities.dp(6), AndroidUtilities.dp(6))
                row.addView(deleteIcon, LayoutHelper.createLinear(36, 36, Gravity.CENTER_VERTICAL, 0, 0, 0, 0))
                row.setOnClickListener(OnClickListener(lambda v, _rel=rel, _full=full, _size=size: onView(_rel, _full, _size)))
                shareIcon.setOnClickListener(OnClickListener(lambda v, _rel=rel, _full=full: onShare(v, _rel, _full)))
                deleteIcon.setOnClickListener(OnClickListener(lambda v, _rel=rel, _full=full, _size=size, _row=row, _card=card: onDelete(v, _rel, _full, _size, _row, _card)))

            if not groups:
                card = LinearLayout(context)
                card.setOrientation(LinearLayout.VERTICAL)
                card.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(14), Theme.getColor(Theme.key_windowBackgroundWhite)))
                contentLayout.addView(card, LayoutHelper.createLinear(-1, -2, Gravity.TOP, 16, 16, 16, 0))
                addEmptyRow(card)
            for label, files in groups:
                groupLabel = TextView(context)
                groupLabel.setText(label.upper())
                groupLabel.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12)
                groupLabel.setTypeface(AndroidUtilities.bold())
                groupLabel.setTextColor(Theme.getColor(Theme.key_dialogTextGray3))
                groupLabel.setLetterSpacing(0.06)
                contentLayout.addView(groupLabel, LayoutHelper.createLinear(-1, -2, Gravity.TOP, 16, 16, 16, 0))
                card = LinearLayout(context)
                card.setOrientation(LinearLayout.VERTICAL)
                card.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(14), Theme.getColor(Theme.key_windowBackgroundWhite)))
                contentLayout.addView(card, LayoutHelper.createLinear(-1, -2, Gravity.TOP, 16, 8, 16, 0))
                for rel, full, size, mtime in files:
                    addFileRow(card, rel, full, size, mtime)
            contentLayout.setPadding(0, 0, 0, AndroidUtilities.dp(24))
            bottomSheet.setCustomView(root)
            bottomSheet.show()
        except Exception as ex:
            e(f"[PluginEngine] files sheet failed: {ex}")

    def deleteQuantaData(self, autoReload=True):
        try:
            from org.telegram.messenger import ApplicationLoader
            from file_utils import get_cache_dir
            import shutil
            ctx = ApplicationLoader.applicationContext
            prefsNames = ["quanta_bookmarks", "quanta_plugin_perms", "quanta_perm_secret", "quanta_perm_ipc", "quanta_cloud_backup", "quanta_recent_chats"]
            deleted = []
            failed = []
            for name in prefsNames:
                try:
                    ctx.getSharedPreferences(name, 0).edit().clear().apply()
                    if ctx.deleteSharedPreferences(name):
                        deleted.append(name)
                    else:
                        failed.append(name)
                except Exception:
                    failed.append(name)
            cacheDir = get_cache_dir()
            quantaDir = os.path.join(cacheDir, "quanta")
            if os.path.exists(quantaDir):
                try:
                    shutil.rmtree(quantaDir, ignore_errors=True)
                    if os.path.exists(quantaDir):
                        failed.append("quanta cache")
                    else:
                        deleted.append("quanta cache")
                except Exception:
                    failed.append("quanta cache")
            staging = os.path.join(cacheDir, "cloud_restore.backup")
            if os.path.exists(staging):
                try:
                    os.remove(staging)
                    deleted.append("cloud restore staging")
                except Exception:
                    failed.append("cloud restore staging")
            try:
                from core.dexstore import clearStored
                dexDeleted, dexFailed = clearStored()
                deleted.extend(dexDeleted)
                failed.extend(dexFailed)
            except Exception:
                failed.append("downloaded dex")
            i(f"[PluginEngine] deleted quanta files and dex: {deleted}, failed: {failed}")
            if autoReload:
                self.reloadPluginForPermissions("quanta")
        except Exception as ex:
            e(f"[PluginEngine] delete quanta data failed: {ex}")

    def cloudStoragePairs(self, data):
        pairs = []
        if data.get("cloud_chunks") is not None:
            pairs.append(("Cloud storage", f"≈{data['cloud_chunks'] * 3000 / 1024:.1f} KB / 4.0 MB"))
            pairs.append(("Cloud keys", f"{data['cloud_chunks'] + 3} / 1024"))
        elif data.get("cloud_known"):
            pairs.append(("Cloud storage", "No backup"))
        elif data["cloud_used"] is not None:
            pairs.append(("Cloud storage", f"{data['cloud_used'] / 1024:.1f} KB / 4.0 MB"))
        if data.get("client_cloud_chunks") is not None:
            pairs.append(("Client cloud", f"≈{data['client_cloud_chunks'] * 3000 / 1024:.1f} KB"))
            pairs.append(("Client cloud keys", f"{data['client_cloud_chunks'] + 3} / 1024"))
        elif data.get("client_cloud_known"):
            pairs.append(("Client cloud", "No backup"))
        return pairs

    def backendChunkInfo(self, chunksKey, knownKey):
        try:
            from quanta.cloudBackup import backend as cloudBackend
            be = cloudBackend()
            chunks = None
            known = None
            if be is not None and be.get(chunksKey) is not None:
                chunks = int(be[chunksKey].invoke(None))
                if chunks < 0:
                    chunks = None
            if be is not None and be.get(knownKey) is not None:
                known = bool(be[knownKey].invoke(None))
            return chunks, known
        except Exception:
            return None, None

    def diagnosticsRows(self):
        try:
            ctx = self.fragmentCtx()
            if not ctx:
                return []
            data = self.diagnosticsData()
            pairs = []
            pairs.append(("App", data["app"]))
            pairs.append(("Android", data["android"]))
            pairs.append(("Device", data["device"]))
            if data["screen"] != "unknown":
                pairs.append(("Screen", data["screen"]))
            if data["theme"] != "unknown":
                pairs.append(("Theme", data["theme"]))
            if data["language"] != "unknown":
                pairs.append(("Language", data["language"]))
            if data["ram"] != "unknown":
                pairs.append(("RAM", data["ram"]))
            if data["font_scale"] != "unknown":
                pairs.append(("Font scale", data["font_scale"]))
            pairs.append(("Quanta", data["quanta"]))
            pairs.append(("Branch", data["branch"]))
            pairs.append(("Uptime", data["uptime"]))
            if data["memory"] is not None:
                pairs.append(("Memory", data["memory"]))
            pairs.extend(self.cloudStoragePairs(data))
            if data["dexes"] is None:
                pairs.append(("Dexes", "unknown"))
            else:
                for name, count, loaded in data["dexes"]:
                    value = f"{count} · {'loaded' if loaded else 'not loaded'}" if count is not None else "missing"
                    pairs.append((name, value))
            if data["hooks_ok"] is None:
                pairs.append(("Method hooks", "unknown"))
            else:
                pairs.append(("Method hooks", f"{data['hooks_ok']}/{data['hooks_total']}"))
                for label in data["hooks_failed"]:
                    pairs.append(("Failed hook", label))
            if data["engine_error"] == "unknown":
                pairs.append(("Engine error", "unknown"))
            elif data["engine_error"] is None:
                pairs.append(("Engine error", "none"))
            else:
                pairs.append(("Engine error", str(data["engine_error"])))
            if data["crashes"] is None or data["error_lines"] is None:
                pairs.append(("Crashes/errors", "unknown"))
            else:
                pairs.append(("Hook crashes", str(len(data["crashes"]))))
                pairs.append(("Recent errors", str(len(data["error_lines"]))))
            rows = []
            for idx, (label, value) in enumerate(pairs):
                row = self.diagnosticRow(ctx, f"diag_{idx}", label, value)
                if row is not None:
                    rows.append(row)
            return rows
        except Exception as ex:
            e(f"[PluginEngine] diagnostics rows failed: {ex}")
            return []

    def diagnosticRow(self, ctx, key, label, value):
        try:
            from org.telegram.ui.Components import UItem
            from ui.settings import Custom
            from android.view import ViewGroup
            from org.telegram.ui.Cells import TextSettingsCell
            cell = TextSettingsCell(ctx)
            cell.setTextAndValue(label, value, True)
            cell.setLayoutParams(ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            item = UItem.asCustom(hash(key) & 0x7FFFFFFF, cell)
            return Custom(item=item, on_click=lambda v: None)
        except Exception as ex:
            e(f"[PluginEngine] diagnostic row failed: {ex}")
            return None

    def diagnosticsData(self):
        data = {}
        try:
            from org.telegram.messenger import ApplicationLoader
            ctx = ApplicationLoader.applicationContext
            pkg = ctx.getPackageName()
            data["package"] = pkg
            try:
                info = ctx.getPackageManager().getPackageInfo(pkg, 0)
                data["app"] = f"{info.versionName} ({info.versionCode})"
            except Exception:
                data["app"] = "unknown"
        except Exception:
            data["package"] = "unknown"
            data["app"] = "unknown"
        try:
            from java import jclass
            Build = jclass("android.os.Build")
            Version = jclass("android.os.Build$VERSION")
            data["android"] = f"{Version.RELEASE} (SDK {Version.SDK_INT})"
            data["device"] = f"{Build.MANUFACTURER} {Build.MODEL}"
        except Exception:
            data["android"] = "unknown"
            data["device"] = "unknown"
        try:
            from core.const import __version__, __build__
            branch = settings.get("update_branch", 0)
            branchName = ["Main", "Beta", "Dev", "Off"][branch] if isinstance(branch, int) and 0 <= branch < 4 else str(branch)
            loadedAt = getattr(self, "quantaLoadedAt", None)
            if loadedAt:
                mins = int((time.time() - loadedAt) // 60)
                uptime = f"{mins // 60}h {mins % 60}m" if mins >= 60 else f"{mins}m"
            else:
                uptime = "unknown"
            data["quanta"] = f"{__version__} (build {__build__})"
            data["branch"] = branchName
            data["uptime"] = uptime
        except Exception:
            data["quanta"] = "unknown"
            data["branch"] = "unknown"
            data["uptime"] = "unknown"
        try:
            import struct
            import core.dexloader as dexloader
            try:
                cached = set()
                with dexloader.lock:
                    for key in dexloader.classCache:
                        cached.add(key[0])
                    for key in dexloader.assetClassCache:
                        cached.add(key[0])
            except Exception:
                cached = set()
            names = []
            try:
                from core.dexstore import storedManifest
                manifest = storedManifest()
                if manifest and manifest.get("dexes"):
                    names = list(manifest["dexes"].keys())
            except Exception:
                names = []
            if not names:
                try:
                    import os
                    from core.dexstore import dexDir
                    d = dexDir()
                    if d and os.path.isdir(d):
                        names = [f for f in os.listdir(d) if f.endswith(".dex")]
                except Exception:
                    names = []
            if "animation.dex" not in names:
                names.append("animation.dex")
            def dexNum(n):
                if n == "classes.dex":
                    return 1
                if n.startswith("classes") and n.endswith(".dex"):
                    try:
                        return int(n[len("classes"):-len(".dex")])
                    except Exception:
                        pass
                return 9999
            names = sorted(names, key=dexNum)
            dexes = []
            total = 0
            for name in names:
                try:
                    raw = dexloader.dexBytes(name)
                    if raw is None and name == "animation.dex":
                        from elyx import assets
                        raw = assets[name].content_bytes()
                    raw = bytes(raw)
                    count = struct.unpack("<I", raw[96:100])[0]
                    total += count
                    dexes.append((name, count, name in cached))
                except Exception:
                    dexes.append((name, None, False))
            data["dexes"] = dexes
            data["dex_total"] = total
        except Exception:
            data["dexes"] = None
        try:
            results = getattr(self, "hookInstallResults", None) or {}
            data["hooks_ok"] = len([v for v in results.values() if v])
            data["hooks_total"] = len(results)
            data["hooks_failed"] = [k for k, v in results.items() if not v]
        except Exception:
            data["hooks_ok"] = None
        try:
            from java import jclass
            PC = jclass("com.exteragram.messenger.plugins.PluginsController")
            plugin = PC.getInstance().plugins.get("quanta")
            err = plugin.getError() if plugin is not None else None
            if err is not None:
                try:
                    msg = err.getMessage()
                except Exception:
                    msg = str(err)
                if msg is None:
                    msg = str(err)
                data["engine_error"] = msg
                try:
                    data["engine_stack"] = [str(el) for el in list(err.getStackTrace())[:3]]
                except Exception:
                    data["engine_stack"] = []
            else:
                data["engine_error"] = None
                data["engine_stack"] = []
        except Exception:
            data["engine_error"] = "unknown"
            data["engine_stack"] = []
        try:
            import core.qlog as qlog
            data["crashes"] = qlog.getCrashRecords()
            data["error_lines"] = qlog.getErrorLines()
        except Exception:
            data["crashes"] = None
            data["error_lines"] = None
        try:
            from java import jclass
            rt = jclass("java.lang.Runtime").getRuntime()
            used = (rt.totalMemory() - rt.freeMemory()) // (1024 * 1024)
            total = rt.totalMemory() // (1024 * 1024)
            data["memory"] = f"{used}/{total} MB heap"
        except Exception:
            data["memory"] = None
        try:
            from org.telegram.messenger import ApplicationLoader
            ctx = ApplicationLoader.applicationContext
            metrics = ctx.getResources().getDisplayMetrics()
            w = metrics.widthPixels
            h = metrics.heightPixels
            dpi = metrics.densityDpi
            if dpi <= 120:
                bucket = "ldpi"
            elif dpi <= 160:
                bucket = "mdpi"
            elif dpi <= 240:
                bucket = "hdpi"
            elif dpi <= 320:
                bucket = "xhdpi"
            elif dpi <= 480:
                bucket = "xxhdpi"
            else:
                bucket = "xxxhdpi"
            data["screen"] = f"{w}x{h} @ {dpi}dpi ({bucket})"
            try:
                data["font_scale"] = f"{ctx.getResources().getConfiguration().fontScale:.2f}x"
            except Exception:
                data["font_scale"] = "unknown"
        except Exception:
            data["screen"] = "unknown"
            data["font_scale"] = "unknown"
        try:
            from java import jclass
            Theme = jclass("org.telegram.ui.ActionBar.Theme")
            dark = Theme.isCurrentThemeDark()
            monet = Theme.isCurrentThemeMonet()
            data["theme"] = ("Dark" if dark else "Light") + (" + Monet" if monet else "")
        except Exception:
            data["theme"] = "unknown"
        try:
            from org.telegram.messenger import LocaleController
            from java import jclass
            Locale = jclass("java.util.Locale")
            lc = LocaleController.getInstance()
            appLocale = None
            try:
                info = lc.getCurrentLocaleInfo()
                if info is not None:
                    appLocale = info.name
            except Exception:
                pass
            if appLocale is None:
                try:
                    appLocale = str(lc.getCurrentLocale())
                except Exception:
                    appLocale = "unknown"
            deviceLocale = str(Locale.getDefault())
            data["language"] = appLocale if appLocale == deviceLocale else f"{appLocale} (device {deviceLocale})"
        except Exception:
            data["language"] = "unknown"
        try:
            from org.telegram.messenger import ApplicationLoader
            from java import jclass
            Context = jclass("android.content.Context")
            ActivityManager = jclass("android.app.ActivityManager")
            MemoryInfo = jclass("android.app.ActivityManager$MemoryInfo")
            ctx = ApplicationLoader.applicationContext
            am = ctx.getSystemService(Context.ACTIVITY_SERVICE)
            memInfo = MemoryInfo()
            am.getMemoryInfo(memInfo)
            data["ram"] = f"{memInfo.totalMem / (1024 * 1024 * 1024):.1f} GB"
        except Exception:
            data["ram"] = "unknown"
        try:
            import gzip as gzipMod, base64 as b64Mod
            from quanta.cloudBackup import gatherSettings
            payload = gatherSettings(bool(self.gated("cloud_include_sensitive", False)))
            raw = json.dumps(payload).encode("utf-8")
            data["cloud_used"] = len(b64Mod.b64encode(gzipMod.compress(raw)))
        except Exception:
            data["cloud_used"] = None
        data["cloud_chunks"], data["cloud_known"] = self.backendChunkInfo("cloudChunks", "cloudInfoKnown")
        data["client_cloud_chunks"], data["client_cloud_known"] = self.backendChunkInfo("clientChunks", "clientInfoKnown")
        return data

    def buildDiagnosticsReport(self):
        data = self.diagnosticsData()
        lines = ["Quanta! Diagnostics"]
        if data["app"] != "unknown":
            lines.append(f"App: {data['package']} {data['app']}")
        elif data["package"] != "unknown":
            lines.append(f"App: {data['package']}")
        else:
            lines.append("App: unknown")
        if data["android"] != "unknown":
            lines.append(f"Android: {data['android']} {data['device']}")
        else:
            lines.append("Android: unknown")
        if data["screen"] != "unknown":
            lines.append(f"Screen: {data['screen']}")
        if data["theme"] != "unknown":
            lines.append(f"Theme: {data['theme']}")
        if data["language"] != "unknown":
            lines.append(f"Language: {data['language']}")
        if data["ram"] != "unknown":
            lines.append(f"RAM: {data['ram']}")
        if data["font_scale"] != "unknown":
            lines.append(f"Font scale: {data['font_scale']}")
        if data["quanta"] != "unknown":
            lines.append(f"Quanta: {data['quanta']} branch {data['branch']} up {data['uptime']}")
        else:
            lines.append("Quanta: unknown")
        try:
            from core.flags import reportId
            rid = reportId()
        except Exception:
            rid = None
        lines.append(f"Report ID: {rid}" if rid else "Report ID: unknown")
        if data["dexes"] is None:
            lines.append("Dexes: unknown")
        else:
            parts = []
            for name, count, loaded in data["dexes"]:
                if loaded:
                    continue
                if count is None:
                    parts.append(f"{name}: missing")
                else:
                    parts.append(f"{name}: {count} not loaded")
            if parts:
                lines.append("Dexes not loaded:\n  " + "\n  ".join(parts))
            else:
                lines.append("Dexes: all loaded")
        if data["hooks_ok"] is None:
            lines.append("Method hooks: unknown")
        else:
            line = f"Method hooks: {data['hooks_ok']}/{data['hooks_total']} installed"
            if data["hooks_failed"]:
                line += "\n  failed: " + ", ".join(data["hooks_failed"])
            lines.append(line)
        if data["engine_error"] == "unknown":
            lines.append("Engine error: unknown")
        elif data["engine_error"] is None:
            lines.append("Engine error: none")
        else:
            lines.append(f"Engine error: {data['engine_error']}")
            for el in data["engine_stack"]:
                lines.append(f"  at {el}")
        if data["crashes"] is None or data["error_lines"] is None:
            lines.append("Crashes/errors: unknown")
        else:
            if data["crashes"]:
                lines.append(f"Hook crashes: {len(data['crashes'])}")
                for rec in data["crashes"][-3:]:
                    t = time.strftime("%H:%M", time.localtime(rec["time"]))
                    lines.append(f"  {t} {rec['label']}: {rec['exc']}")
            else:
                lines.append("Hook crashes: none")
            if data["error_lines"]:
                lines.append("Recent errors:")
                for ts, msg in data["error_lines"][-5:]:
                    t = time.strftime("%H:%M", time.localtime(ts))
                    lines.append(f"  {t} {msg}")
            else:
                lines.append("Recent errors: none")
        if data["memory"] is not None:
            lines.append(f"Memory: {data['memory']}")
        for label, value in self.cloudStoragePairs(data):
            lines.append(f"{label}: {value}")
        return "\n".join(lines)

    def viewLogs(self, view=None):
        from quanta.logViewer import viewLogs
        viewLogs()

    def clearLogs(self, view=None):
        from quanta.logViewer import clearLogs
        clearLogs()

    def openDebugPage(self, view=None):
        try:
            if self.isExteraLess():
                self.openExteraLessPage("debug", getString("debug", "Debug"))
                return
            fragment = get_last_fragment()
            item = getattr(self, "debugFooterItem", None)
            if not fragment or item is None:
                return
            run_on_ui_thread(lambda: fragment.onClick(item, view, 0, 0.0, 0.0))
        except Exception as ex:
            e(f"[PluginEngine] open debug page failed: {ex}")

    def openCloudBackupPage(self, view=None):
        try:
            if self.isExteraLess():
                self.openExteraLessPage("cloud_backup", getString("cloud_backup_title", "Cloud Backup"))
                return
            fragment = get_last_fragment()
            if fragment is None or view is None:
                return
            from org.telegram.ui.Components import UItem
            from com.exteragram.messenger.plugins.models import CustomSetting
            item = UItem.asCustom(view)
            CustomSetting(item, None, self.cloudBackupPage, None, None)
            item.text = getString("cloud_backup_title", "Cloud Backup")
            run_on_ui_thread(lambda: fragment.onClick(item, view, 0, 0.0, 0.0))
        except Exception as ex:
            e(f"[PluginEngine] open cloud backup page failed: {ex}")

