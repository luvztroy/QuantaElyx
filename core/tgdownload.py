import os
import shutil
import threading
import time

from android_utils import run_on_ui_thread
from client_utils import get_account_instance, send_request, RequestCallback
from elyx import Callback

from core.qlog import d, e


def parseFields(text):
    info = {}
    for line in text.split("\n"):
        line = line.strip()
        if not line or "=" not in line:
            continue
        k, v = line.split("=", 1)
        k, v = k.strip(), v.strip()
        if v.isdigit():
            info[k] = int(v)
        else:
            info[k] = v
    return info


def fetchChannelMessages(username, limit=50):
    from org.telegram.tgnet import TLRPC
    account = get_account_instance()
    chatHolder = []
    resolveEvent = threading.Event()

    def resolve():
        try:
            mc = account.getMessagesController()

            def onResolved(peerId):
                def done():
                    if peerId and peerId < 0:
                        try:
                            chatHolder.append(mc.getChat(-peerId))
                        except Exception as ex:
                            e(f"[tgdownload] resolve chat failed: {ex}")
                    resolveEvent.set()
                run_on_ui_thread(done)

            mc.getUserNameResolver().resolve(username, Callback(onResolved))
        except Exception as ex:
            e(f"[tgdownload] resolve failed: {ex}")
            resolveEvent.set()

    run_on_ui_thread(resolve)
    resolveEvent.wait(10)
    if not chatHolder:
        return None
    chat = chatHolder[0]
    req = TLRPC.TL_messages_getHistory()
    req.peer = TLRPC.TL_inputPeerChannel()
    req.peer.channel_id = chat.id
    req.peer.access_hash = chat.access_hash
    req.offset_id = 0
    req.limit = limit
    respHolder = []
    respEvent = threading.Event()

    def handle(response, error):
        if response and not error:
            respHolder.append(response)
        respEvent.set()

    send_request(req, RequestCallback(handle))
    respEvent.wait(30)
    if not respHolder:
        return None
    return respHolder[0].messages


def findTagInfo(messages, tag, build=None):
    try:
        for idx in range(messages.size()):
            msg = messages.get(idx)
            if msg.message and str(msg.message).startswith(tag):
                info = parseFields(str(msg.message))
                if build is None or str(info.get("build")) == str(build):
                    return info
    except Exception as ex:
        e(f"[tgdownload] tag scan failed: {ex}")
    return {}


def findDocument(messages, msgId, extension):
    if not msgId or not messages:
        return None
    try:
        for idx in range(messages.size()):
            msg = messages.get(idx)
            if msg.id == msgId and msg.media:
                try:
                    doc = msg.media.getDocument()
                    if doc and str(doc.attributes.get(0).file_name or "").endswith(extension):
                        return doc
                except Exception as ex:
                    d(f"[tgdownload] read message document failed: {ex}")
    except Exception as ex:
        e(f"[tgdownload] document scan failed: {ex}")
    return None


def resolveChannelDocument(username, tag, extension, limit=50):
    messages = fetchChannelMessages(username, limit)
    if not messages:
        return {}, None, None
    info = findTagInfo(messages, tag)
    document = None
    docId = info.get("document", 0)
    if docId:
        document = findDocument(messages, docId, extension)
    return info, document, messages


def downloadDocument(document, destPath, timeout=90, onProgress=None, parent="download"):
    from org.telegram.messenger import FileLoader, UserConfig
    account = UserConfig.selectedAccount
    loader = FileLoader.getInstance(account)
    pathHolder = []
    pathEvent = threading.Event()

    def getPathUi():
        try:
            f = loader.getPathToAttach(document, True)
            if f is not None:
                pathHolder.append("%s" % f.getAbsolutePath())
        except Exception as ex:
            e(f"[tgdownload] resolve download path failed: {ex}")
        pathEvent.set()

    def tgPath():
        pathHolder.clear()
        pathEvent.clear()
        run_on_ui_thread(getPathUi)
        pathEvent.wait(5)
        return pathHolder[0] if pathHolder else None

    total = 0
    try:
        total = int(document.size or 0)
    except Exception:
        total = 0
    expected = total if total > 0 else 1

    def report():
        if onProgress is not None and total > 0:
            try:
                onProgress(min(os.path.getsize(pathHolder[0]), total), total)
            except Exception:
                pass

    path = tgPath()
    if not (path and os.path.exists(path) and os.path.getsize(path) >= expected):
        started = []
        dlEvent = threading.Event()

        def doStart():
            try:
                loader.loadFile(document, parent, 3, 1)
                started.append(True)
            except Exception as ex:
                e(f"[tgdownload] loadFile failed: {ex}")
            dlEvent.set()

        run_on_ui_thread(doStart)
        dlEvent.wait(5)
        if not started:
            e("[tgdownload] failed to start download")
            return None
        done = False
        for _ in range(timeout):
            time.sleep(1)
            path = tgPath()
            if path and os.path.exists(path):
                report()
                try:
                    if os.path.getsize(path) >= expected:
                        done = True
                        break
                except Exception:
                    pass
        if not done:
            e("[tgdownload] download timeout")
            return None
    else:
        report()
    try:
        destDir = os.path.dirname(destPath)
        if destDir:
            os.makedirs(destDir, exist_ok=True)
        shutil.copyfile(path, destPath)
        return destPath
    except Exception as ex:
        e(f"[tgdownload] copy failed: {ex}")
        return None
