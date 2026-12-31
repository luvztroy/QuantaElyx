import json
import core.const as const
from core.javaClient import call as callLocal, javaCall, serverCall
from core.javaClient import sheetClass as sheetClassLocal
from core.qlog import d, e, i
from core.utils import assetBase64, getString

svgFailed = False


def iconFields():
    global svgFailed
    try:
        svg = assetBase64("quantaIcon.svg")
    except Exception as ex:
        if not svgFailed:
            svgFailed = True
            d(f"[sheets] svg load failed: {ex}")
        svg = ""
    return {"svg": svg, "iconPack": "luvztroyIcons"}


sheetCallbacks = {}
crashCallbacks = {}


def callbackClass():
    return sheetClassLocal("com.quanta.core.QuantaTelegram$SheetCallbacks")


def nextToken():
    return str(callLocal(callbackClass(), "nextToken", ()))


def registerCallback(token, handle, button, button2, dismiss, row):
    sheetCallbacks[token] = (handle, button, button2, dismiss, row)


def unregisterCallback(token):
    if token:
        sheetCallbacks.pop(token, None)
        crashCallbacks.pop(token, None)
        callLocal(callbackClass(), "unregister", ("java.lang.String",), token)


class SheetHandle:
    def __init__(self, dismiss):
        self.dismissLocal = dismiss

    def dismiss(self):
        self.dismissLocal()


def handleAction(token, action, value):
    try:
        if token == "update":
            updateAction(action, value)
            return
        if token == "startup":
            startupAction(action, value)
            return
        crash = crashCallbacks.get(token)
        if crash is not None:
            sent, dismiss = crash
            if action in ("sent", "failed", "dismiss"):
                crashCallbacks.pop(token, None)
            if action == "sent":
                if sent is not None:
                    sent(value)
            elif action == "failed":
                from ui.bulletin import BulletinHelper
                BulletinHelper.show_error(
                    getString("bug_report_failed", "Bug report failed to send")
                    + (f": {value}" if value else ""))
                if dismiss is not None:
                    dismiss()
            elif action == "dismiss":
                if dismiss is not None:
                    dismiss()
            return
        entry = sheetCallbacks.get(token)
        if entry is not None:
            handle, button, button2, dismiss, row = entry
            if action == "dismiss":
                sheetCallbacks.pop(token, None)
                if dismiss is not None:
                    dismiss(None)
            elif action in ("button", "button2"):
                callback = button if action == "button" else button2
                if callback is not None:
                    try:
                        callback(handle)
                    finally:
                        sheetCallbacks.pop(token, None)
            elif action == "row" and row is not None:
                row(int(value), handle)
            return
        callLocal(callbackClass(), "handle",
                  ("java.lang.String", "java.lang.String", "java.lang.String"),
                  token, action, value)
    except Exception as ex:
        e(f"[sheets] action {token}/{action} failed: {ex}")

def dexCall(name, sig=(), *args):
    return javaCall("com.quanta.core.QuantaDexSheet", name, sig, *args)


def ensureDexWithSheet():
    dexCall("ensure", ("java.lang.String",), json.dumps(iconFields()))


def testDexSheet():
    dexCall("test", ("java.lang.String",), json.dumps(iconFields()))


def showHighlightsSheet(title, subtitle, highlights, buttonText, onButton, onDismiss=None,
                        button2Text=None, onButton2=None, rowClicks=None,
                        checkedIndex=-1, iconMode="quanta", stickerPack=None,
                        stickerIndex=0, valueRows=False):
    token = None
    try:
        token = nextToken()
        cls = sheetClassLocal("com.quanta.core.QuantaTelegram$HighlightsSheet")
        handle = SheetHandle(lambda: callLocal(cls, "dismiss", ("java.lang.String",), token))
        registerCallback(token, handle, onButton, onButton2, onDismiss,
                         (lambda i, h: rowClicks[i](h)) if rowClicks is not None else None)
        shown = javaCall("com.quanta.core.QuantaTelegram$HighlightsSheet", "showHighlights",
                         ("java.lang.String",), json.dumps({
                             "token": token, "title": title, "subtitle": subtitle,
                             "rows": [list(row) for row in highlights],
                             "buttonText": buttonText, "button2Text": button2Text,
                             "hasButton2": onButton2 is not None,
                             "hasRowClicks": rowClicks is not None,
                             "rowClickable": [click is not None for click in rowClicks] if rowClicks else [],
                             "checkedIndex": checkedIndex, "iconMode": iconMode,
                             "stickerPack": stickerPack, "stickerIndex": stickerIndex or 0,
                             "valueRows": valueRows, **iconFields()}))
        if not shown:
            unregisterCallback(token)
            return False
        return True
    except Exception as ex:
        if token:
            unregisterCallback(token)
        e(f"highlights sheet failed: {ex}")
        return False


def showCrashReportSheet(errorLine, diagnostics, onSent, onDismiss=None, manual=False, fullLog="", addInfoCode="", addInfoStatus=""):
    token = None
    try:
        token = nextToken()
        crashCallbacks[token] = (onSent, onDismiss)
        shown = javaCall("com.quanta.core.QuantaTelegram$CrashReportSheet", "showPayload",
                         ("java.lang.String", "java.lang.String", "java.lang.String",
                          "boolean", "java.lang.String", "java.lang.String",
                          "java.lang.String"),
                         token, errorLine, diagnostics, bool(manual), fullLog,
                         addInfoCode, addInfoStatus)
        if not shown:
            unregisterCallback(token)
            return False
        return True
    except Exception as ex:
        if token:
            unregisterCallback(token)
        e(f"[crashreport] sheet failed: {ex}")
        return False


def clearSheetState():
    global svgFailed
    svgFailed = False
    pending = list(sheetCallbacks.items())
    pendingCrash = list(crashCallbacks.items())
    i(f"[memory] sheet clear start callbacks={len(pending)} crash={len(pendingCrash)}")
    from core.javaClient import teardownCall
    for fqcn in ("com.quanta.core.QuantaUpdateFlow",
                 "com.quanta.core.QuantaTelegram$Announcement", "com.quanta.core.QuantaDexSheet",
                 "com.quanta.core.QuantaQdexSheet",
                 "com.quanta.core.QuantaTelegram$HighlightsSheet",
                 "com.quanta.core.QuantaTelegram$CrashReportSheet"):
        teardownCall(fqcn, "clear")
    for token, entry in pending:
        if sheetCallbacks.pop(token, None) is entry and entry[3] is not None:
            try:
                entry[3](None)
                i(f"[memory] sheet dismiss side effect delivered token={token}")
            except Exception as ex:
                e(f"[memory] sheet dismiss side effect failed token={token}: {ex}")
    for token, entry in pendingCrash:
        if crashCallbacks.pop(token, None) is entry and entry[1] is not None:
            try:
                entry[1]()
                i(f"[memory] crash dismiss side effect delivered token={token}")
            except Exception as ex:
                e(f"[memory] crash dismiss side effect failed token={token}: {ex}")
    sheetCallbacks.clear()
    crashCallbacks.clear()
    teardownCall("com.quanta.core.QuantaTelegram$SheetCallbacks", "clear")
    i("[memory] sheet clear complete")


def maybeShowAnnouncement():
    if const.closed:
        return
    javaCall("com.quanta.core.QuantaTelegram$Announcement", "maybeShow",
             ("java.lang.String",), json.dumps(iconFields()))


def getRestartApp():
    def restart(fragment=None):
        javaCall("com.quanta.core.QuantaTelegram$Deeplink", "restartApp", ())
    return restart


def flowCall(name, sig, *args):
    return javaCall("com.quanta.core.QuantaUpdateFlow", name, sig, *args)


def showUpdateSheet(plugin, runCheck=True, activity=None):
    try:
        return bool(flowCall("showUpdateSheet",
                             ("boolean", "boolean", "android.app.Activity", "java.lang.String"),
                             plugin is not None, bool(runCheck), activity,
                             json.dumps(iconFields())))
    except Exception as ex:
        e(f"[update_sheet] show failed: {ex}")
        return False


def onCheckResult(plugin, newer, failed=False, showOnLoad=False):
    flowCall("onCheckResult",
             ("boolean", "boolean", "boolean", "boolean", "java.lang.String"),
             plugin is not None, bool(newer), bool(failed), bool(showOnLoad),
             json.dumps(iconFields()))


def showStartupUpdateSheet(plugin, activity=None, preview=False):
    try:
        return bool(flowCall("showStartup",
                             ("boolean", "android.app.Activity", "boolean"),
                             plugin is not None, activity, bool(preview)))
    except Exception as ex:
        e(f"[update_sheet] startup show failed: {ex}")
        return False


def updateAction(action, value):
    flowCall("updateAction", ("java.lang.String", "java.lang.String"), action, value)


def startupAction(action, value):
    flowCall("startupAction", ("java.lang.String", "java.lang.String"), action, value)

def showQdexSheet(path):
    javaCall("com.quanta.core.QuantaQdexSheet", "show",
             ("java.lang.String", "java.lang.String"), path, json.dumps(iconFields()))
