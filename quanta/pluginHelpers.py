import os

from android_utils import run_on_ui_thread
from elyx import OnClickListener, gen
from client_utils import get_last_fragment
from hook_utils import find_class
from org.telegram.ui.ActionBar import Theme
from org.telegram.ui.Components import LayoutHelper
from android.view import Gravity
from android.widget import FrameLayout

from core.qlog import d, i, e
from core.utils import getString
from quanta.settingsTools import toSerializable, writeBackup, shareFile

def lottieIntroItem(ctx, lottieName, hashKey, tintKey=None):
    from android.widget import LinearLayout
    from android.view import Gravity
    from org.telegram.messenger import AndroidUtilities, R as RTg
    from org.telegram.ui.Components import UItem, RLottieImageView
    from ui.settings import Custom
    lottieId = getattr(RTg.raw, lottieName, 0)
    if not lottieId:
        return None
    column = LinearLayout(ctx)
    column.setOrientation(LinearLayout.VERTICAL)
    column.setGravity(Gravity.CENTER_HORIZONTAL)
    column.setPadding(0, AndroidUtilities.dp(16), 0, AndroidUtilities.dp(4))
    lottie = RLottieImageView(ctx)
    size = AndroidUtilities.dp(120)
    lottie.setAnimation(lottieId, size, size)
    if tintKey is not None:
        from android.graphics import PorterDuff
        from org.telegram.ui.ActionBar import Theme
        lottie.setColorFilter(Theme.getColor(tintKey), PorterDuff.Mode.SRC_IN)
    lottie.playAnimation()
    column.addView(lottie, LinearLayout.LayoutParams(size, size))
    item = UItem.asCustom(hash(hashKey) & 0x7FFFFFFF, column)
    item.setTransparent(True)
    return Custom(item=item, on_click=lambda v: None)


SENSITIVE_KEYWORDS = ['api', 'key', 'token', 'secret', 'password', 'auth', 'credential']


def hasSensitiveKeys(allSettings):
    for pluginSettings in allSettings.values():
        for key in pluginSettings.get("settings", {}).keys():
            if any(kw in str(key).lower() for kw in SENSITIVE_KEYWORDS):
                return True
    return False


def exportAllSettings(includeSensitive=None):
    try:
        from file_utils import get_cache_dir
        from com.exteragram.messenger.plugins import PluginsController
        from org.telegram.messenger import Utilities
        from java.text import SimpleDateFormat
        from java.util import Date

        i("[PluginEngine] exporting all plugin settings")
        controller = PluginsController.getInstance()
        allSettings = {}
        exportedCount = 0

        pluginIds = controller.plugins.keySet().toArray()
        for pluginId in pluginIds:
            plugin = controller.plugins.get(pluginId)
            engine = controller.getPluginEngine(pluginId)
            if engine:
                settings = engine.getAllPluginSettings(pluginId)
                if settings and not settings.isEmpty():
                    pluginSettings = {}
                    settingKeys = settings.keySet().toArray()
                    for key in settingKeys:
                        value = settings.get(key)
                        if value is not None:
                            if includeSensitive == False and any(kw in str(key).lower() for kw in SENSITIVE_KEYWORDS):
                                continue
                            pluginSettings[str(key)] = toSerializable(value)

                    if pluginSettings:
                        allSettings[str(pluginId)] = {
                            "name": plugin.getName(),
                            "version": plugin.getVersion(),
                            "enabled": plugin.isEnabled(),
                            "settings": pluginSettings
                        }
                        exportedCount += 1

        if includeSensitive is None and hasSensitiveKeys(allSettings):
            from org.telegram.ui.ActionBar import AlertDialog
            from org.telegram.ui.Cells import CheckBoxCell
            fragment = get_last_fragment()
            if fragment:
                context = fragment.getParentActivity()
                builder = AlertDialog.Builder(context)
                builder.setTitle(getString("export_warning_title", "Export Settings"))
                builder.setMessage(getString("export_warning_message", "Some plugins contain sensitive data.Would you like to Include them?"))

                checkboxCell = CheckBoxCell(context, 1)
                checkboxCell.setBackgroundDrawable(Theme.getSelectorDrawable(False))
                checkboxCell.setText(getString("include_api_keys", "Include sensitive data"), "", False, False)

                checkboxCell.setOnClickListener(OnClickListener(lambda v: checkboxCell.setChecked(not checkboxCell.isChecked(), True)))

                frame = FrameLayout(context)
                frame.addView(checkboxCell, LayoutHelper.createFrame(-1, 48, Gravity.BOTTOM | Gravity.LEFT, 0, 0, 0, 0))
                builder.setView(frame)

                OnButtonClick = gen(find_class("org.telegram.ui.ActionBar.AlertDialog$OnButtonClickListener"), "onClick")
                builder.setPositiveButton(getString("export", "Export"), OnButtonClick(lambda dialog, which: exportAllSettings(includeSensitive=checkboxCell.isChecked())))
                builder.setNegativeButton(getString("cancel", "Cancel"), None)
                run_on_ui_thread(lambda: builder.show())
            return

        formatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss")
        backupData = {
            "exported_at": formatter.format(Date()),
            "plugin_count": exportedCount,
            "plugins": allSettings
        }

        cacheDir = get_cache_dir()
        randomStr = Utilities.generateRandomString(4)
        backupFilename = f"Plugin Settings-{randomStr}.backup"
        backupFilePath = os.path.join(cacheDir, backupFilename)

        backupFile = writeBackup(backupFilePath, backupData)
        shareFile(backupFile)

        i(f"[PluginEngine] exported settings for {exportedCount} plugins")

    except Exception as ex:
        e(f"[PluginEngine] error exporting all plugin settings: {ex}")


def performHaptic(host=None):
    try:
        from android.view import HapticFeedbackConstants
        root = None
        if host:
            getPa = getattr(host, 'getParentActivity', None)
            if callable(getPa):
                act = getPa()
                if act:
                    root = act.getWindow().getDecorView()
            if root is None and hasattr(host, 'getWindow'):
                root = host.getWindow().getDecorView()
        if root is None:
            cf = get_last_fragment()
            if cf:
                act = cf.getParentActivity()
                if act:
                    root = act.getWindow().getDecorView()
        if root:
            flags = HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING | HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING
            root.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP, flags)
    except BaseException as ex:
        d(f"[PluginEngine] haptic feedback failed: {ex}")
        pass
