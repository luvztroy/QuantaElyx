from android_utils import run_on_ui_thread
from client_utils import get_last_fragment

from core.qlog import d, i, e
import core.const as const


def resolveFn(name):
    for mod in ("quanta.updater", "quanta.localization", "quanta.settings"):
        try:
            m = __import__(mod, fromlist=[name])
            fn = getattr(m, name, None)
            if fn:
                return fn
        except Exception as ex:
            d(f"[deeplink] resolve {name} in {mod} failed: {ex}")
            pass
    return None


def restartApp():
    i("[deeplink] tg://restart received")
    try:
        from widgets.multiSelector import restartApp as drawerRestartApp
        drawerRestartApp()
    except Exception as ex:
        e(f"[deeplink] restart failed: {ex}")


def presentFragment(fragment, activity):
    try:
        fragment.presentFragment(activity)
    except Exception as ex:
        e(f"[deeplink] presentFragment failed: {ex}")


def openQuantaSettings(targetAlias=None):
    try:
        from com.exteragram.messenger.plugins import PluginsController
        from com.exteragram.messenger.plugins.ui import PluginSettingsActivity
        javaPlugin = PluginsController.getInstance().plugins.get("quanta")
        if not javaPlugin:
            return
        if targetAlias in ("general", "appearance", "chats", "plugin_permissions", "others"):
            targetAlias = None
        fragment = get_last_fragment()
        if not fragment:
            return
        activity = PluginSettingsActivity(javaPlugin, targetAlias) if targetAlias else PluginSettingsActivity(javaPlugin)
        run_on_ui_thread(lambda: presentFragment(fragment, activity))
    except Exception as ex:
        e(f"[deeplink] open quanta settings failed: {ex}")


def _openDebugDirect(plugin):
    try:
        from com.exteragram.messenger.plugins import PluginsController
        from client_utils import get_last_fragment, run_on_queue, PLUGINS_QUEUE
        from android_utils import run_on_ui_thread
        javaPlugin = PluginsController.getInstance().plugins.get("quanta")
        if not javaPlugin:
            return False
        fragment = get_last_fragment()
        if fragment is None:
            return False
        engine = PluginsController.getEngines().get("python")
        if engine is None:
            return False

        def build_and_present():
            try:
                from com.exteragram.messenger.plugins.ui import PluginSettingsActivity
                from core.utils import getString
                from java import jarray, jclass
                from java.util import Arrays
                pyArray = jarray(jclass("com.chaquo.python.PyObject"))(plugin.debugPage())
                javaList = Arrays.asList(pyArray)
                javaItems = engine.parsePySettingDefinitions(javaList)
                if javaItems is None or javaItems.isEmpty():
                    return
                activity = PluginSettingsActivity(javaPlugin, getString("debug", "Debug"), javaItems, plugin.debugPage)
                run_on_ui_thread(lambda: fragment.presentFragment(activity))
            except Exception as ex:
                e(f"[deeplink] open debug direct build failed: {ex}")

        run_on_queue(build_and_present, PLUGINS_QUEUE)
        return True
    except Exception as ex:
        e(f"[deeplink] open debug direct failed: {ex}")
        return False


def openDebug(plugin):
    try:
        i("[deeplink] tg://debug received")
        if _openDebugDirect(plugin):
            return
        openQuantaSettings(None)
        from android.os import Handler, Looper
        from elyx import Runnable

        def tryOpen(attempt):
            try:
                if plugin.isExteraLess():
                    if "debug" not in (getattr(plugin, "exteraLessPageIndex", None) or {}):
                        raise RuntimeError("exteraLess debug carrier not ready")
                    plugin.openDebugPage()
                    return
                fragment = get_last_fragment()
                if fragment is None:
                    raise RuntimeError("no fragment")
                clsName = ""
                try:
                    clsName = str(fragment.getClass().getName())
                except Exception:
                    pass
                if "PluginSettingsActivity" not in clsName:
                    raise RuntimeError("not a settings fragment yet")
                view = None
                try:
                    view = fragment.getFragmentView()
                except Exception:
                    view = None
                if view is None:
                    raise RuntimeError("no fragment view")
                from org.telegram.ui.Components import UItem
                from com.exteragram.messenger.plugins.models import CustomSetting
                from core.utils import getString
                item = UItem.asCustom(view)
                CustomSetting(item, None, plugin.debugPage, None, "debug")
                item.text = getString("debug", "Debug")
                run_on_ui_thread(lambda: fragment.onClick(item, view, 0, 0.0, 0.0))
            except Exception as ex:
                if attempt < 20:
                    Handler(Looper.getMainLooper()).postDelayed(Runnable(lambda: tryOpen(attempt + 1)), 150)
                else:
                    e(f"[deeplink] debug open failed after retries: {ex}")

        Handler(Looper.getMainLooper()).postDelayed(Runnable(lambda: tryOpen(0)), 200)
    except Exception as ex:
        e(f"[deeplink] open debug failed: {ex}")


def _loadLogSticker(avatarView):
    try:
        from org.telegram.messenger import MediaDataController, ImageLocation, UserConfig
        from org.telegram.tgnet import TLRPC
        from elyx import Callback
        media = MediaDataController.getInstance(UserConfig.selectedAccount)
        if not media:
            return False
        stickerSet = media.getStickerSetByName(const.logPack)
        if stickerSet is not None and stickerSet.documents is not None and stickerSet.documents.size() > 61:
            doc = stickerSet.documents.get(61)
            avatarView.setImage(ImageLocation.getForDocument(doc), "160_160", None, 0, doc)
            return True
        inputSet = TLRPC.TL_inputStickerSetShortName()
        inputSet.short_name = const.logPack

        def onResponse(result):
            try:
                if result is not None and result.documents is not None and result.documents.size() > 61:
                    doc = result.documents.get(61)
                    run_on_ui_thread(lambda: avatarView.setImage(ImageLocation.getForDocument(doc), "160_160", None, 0, doc))
            except BaseException as ex:
                d(f"[deeplink] log sticker response failed: {ex}")
                pass

        media.getStickerSet(inputSet, None, False, Callback(onResponse))
        return False
    except BaseException as ex:
        d(f"[deeplink] log sticker failed: {ex}")
        return False


def sendLogs(plugin):
    try:
        i("[deeplink] tg://log received")
        from client_utils import get_last_fragment
        from org.telegram.messenger import UserConfig
        from ui.bulletin import BulletinHelper
        fragment = get_last_fragment()
        if fragment is None:
            return
        clsName = ""
        try:
            clsName = str(fragment.getClass().getName())
        except Exception:
            pass
        if "ChatActivity" not in clsName:
            try:
                BulletinHelper.show_error("Open a chat first")
            except Exception:
                pass
            return
        dialogId = fragment.getDialogId()
        report = None
        try:
            report = plugin.buildDiagnosticsReport()
        except Exception as ex:
            e(f"[deeplink] diagnostics report failed: {ex}")
        if report and len(report) > 1024:
            report = report[:1024]
        import core.qlog as qlog
        logPath = qlog.getLogPath()
        if logPath is None:
            return
        from org.telegram.ui.ActionBar import BottomSheet, Theme
        from org.telegram.ui.Components import LayoutHelper, BackupImageView
        from org.telegram.messenger import AndroidUtilities
        from android.widget import LinearLayout, TextView, FrameLayout
        from android.view import Gravity, View
        from android.util import TypedValue
        from androidx.core.widget import NestedScrollView
        from android.graphics.drawable import GradientDrawable
        from android_utils import OnClickListener
        from core.utils import getString
        context = fragment.getContext()
        bottomSheet = BottomSheet(context, False, fragment.getResourceProvider())
        bottomSheet.setApplyBottomPadding(False)
        bottomSheet.setApplyTopPadding(False)
        bottomSheet.fixNavigationBar(Theme.getColor(Theme.key_windowBackgroundWhite))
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
        stickerView = BackupImageView(context)
        stickerView.setRoundRadius(AndroidUtilities.dp(16))
        contentLayout.addView(stickerView, LayoutHelper.createLinear(160, 160, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 0, 0, 0))
        _loadLogSticker(stickerView)
        titleView = TextView(context)
        titleView.setText("Quanta! report")
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20)
        titleView.setTypeface(AndroidUtilities.bold())
        titleView.setTextColor(Theme.getColor(Theme.key_dialogTextBlack))
        titleView.setGravity(Gravity.CENTER)
        contentLayout.addView(titleView, LayoutHelper.createLinear(-1, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 16, 12, 16, 0))
        subtitleView = TextView(context)
        subtitleView.setText("You are about to send diagnostic report to this chat! It may contain your device info and other details for debugging")
        subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14)
        subtitleView.setTextColor(Theme.getColor(Theme.key_dialogTextGray3))
        subtitleView.setGravity(Gravity.CENTER)
        contentLayout.addView(subtitleView, LayoutHelper.createLinear(-1, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 16, 2, 16, 0))
        contentLayout.setPadding(0, 0, 0, AndroidUtilities.dp(100))
        footer = LinearLayout(context)
        footer.setOrientation(LinearLayout.HORIZONTAL)
        footer.setGravity(Gravity.CENTER_VERTICAL)
        footer.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray))
        footer.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(12), AndroidUtilities.dp(16), AndroidUtilities.dp(28))
        root.addView(footer, LayoutHelper.createFrame(-1, -2, Gravity.BOTTOM, 0, 0, 0, 0))
        sendButton = TextView(context)
        sendButton.setText(getString("send", "Send"))
        sendButton.setTextColor(Theme.getColor(Theme.key_featuredStickers_buttonText))
        sendButton.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16)
        sendButton.setTypeface(AndroidUtilities.bold())
        sendButton.setGravity(Gravity.CENTER)
        sendButton.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(25), Theme.getColor(Theme.key_featuredStickers_addButton)))
        try:
            sendButton.setForeground(Theme.AdaptiveRipple.rect(Theme.getColor(Theme.key_featuredStickers_addButton), float(AndroidUtilities.dp(25))))
        except Exception:
            pass
        sendButton.setClickable(True)
        sendButton.setSingleLine(True)
        def onSend(v):
            try:
                bottomSheet.dismiss()
            except Exception:
                pass
            try:
                from org.telegram.messenger import SendMessagesHelper, AccountInstance, MessageObject
                from org.telegram.tgnet import TLRPC
                from java.util import ArrayList
                account = AccountInstance.getInstance(UserConfig.selectedAccount)
                paths = ArrayList()
                paths.add(logPath)
                originalPaths = ArrayList()
                originalPaths.add(logPath)
                quoteEntity = TLRPC.TL_messageEntityBlockquote()
                quoteEntity.offset = 0
                quoteEntity.length = len(report)
                quoteEntity.collapsed = True
                captionEntities = ArrayList()
                captionEntities.add(quoteEntity)
                topicId = 0
                try:
                    topicId = fragment.getTopicId()
                except Exception:
                    pass
                replyToMsg = None
                if topicId != 0:
                    try:
                        topicsController = account.getMessagesController().getTopicsController()
                        topic = topicsController.findTopic(-dialogId, topicId)
                        if topic is not None and topic.topicStartMessage is not None:
                            replyToMsg = MessageObject(account.getCurrentAccount(), topic.topicStartMessage, False, False)
                            replyToMsg.isTopicMainMessage = True
                    except Exception as ex:
                        e(f"[deeplink] topic reply failed: {ex}")
                monoForumPeerId = 0
                try:
                    monoForumPeerId = fragment.getSendMonoForumPeerId()
                except Exception:
                    pass
                SendMessagesHelper.prepareSendingDocuments(account, paths, originalPaths, None, report, captionEntities, "text/plain", dialogId, replyToMsg, replyToMsg, None, None, None, True, 0, 0, None, None, 0, False, 0, monoForumPeerId, None)
            except Exception as ex:
                e(f"[deeplink] send logs failed: {ex}")
        sendButton.setOnClickListener(OnClickListener(onSend))
        footer.addView(sendButton, LayoutHelper.createLinear(-1, 50, Gravity.CENTER_VERTICAL, 0, 0, 0, 0))
        bottomSheet.setCustomView(root)
        bottomSheet.show()
    except Exception as ex:
        e(f"[deeplink] send logs failed: {ex}")


def copyReportId():
    try:
        i("[deeplink] tg://reportid received")
        from core.flags import reportId
        from ui.bulletin import BulletinHelper
        from org.telegram.messenger import AndroidUtilities, R as R_tg
        rid = reportId()
        if not rid:
            BulletinHelper.show_simple("Report ID unavailable", R_tg.raw.error, get_last_fragment())
            return
        AndroidUtilities.addToClipboard(rid)
        BulletinHelper.show_simple("Report ID copied", R_tg.raw.copy, get_last_fragment())
    except Exception as ex:
        e(f"[deeplink] copy report id failed: {ex}")


def handleQuantaLink(plugin, url):
    def dispatchUpdate(logMsg):
        fn = resolveFn("check_quanta_updates")
        if fn:
            i(logMsg)
            run_on_ui_thread(fn)

    try:
        from urllib.parse import urlparse, parse_qs
        if url == "tg://ui/update":
            dispatchUpdate("[deeplink] tg://ui/update received")
            return True
        if url == "tg://restart":
            run_on_ui_thread(restartApp)
            return True
        if url == "tg://debug":
            run_on_ui_thread(lambda: openDebug(plugin))
            return True
        if url == "tg://log":
            run_on_ui_thread(lambda: sendLogs(plugin))
            return True
        if url == "tg://reportid":
            run_on_ui_thread(copyReportId)
            return True
        parsed = urlparse(url)
        if (parsed.scheme or "").lower() != "tg":
            return False
        if (parsed.hostname or "").lower() != "quanta":
            return False
        path = (parsed.path or "").rstrip("/") or "/"
        if path == "/settings":
            params = parse_qs(parsed.query or "")
            target = (params.get("s") or [None])[0]
            i(f"[deeplink] tg://quanta/settings s={target}")
            openQuantaSettings(target)
            return True
        if path == "/":
            i("[deeplink] tg://quanta received")
            openQuantaSettings(None)
            return True
        if path == "/update":
            dispatchUpdate("[deeplink] tg://quanta/update received")
            return True
        if path == "/restart":
            run_on_ui_thread(restartApp)
            return True
        i(f"[deeplink] tg://quanta unknown path {path}, opening settings")
        openQuantaSettings(None)
        return True
    except Exception as ex:
        e(f"[deeplink] handle_quanta_link failed: {ex}")
    return False
