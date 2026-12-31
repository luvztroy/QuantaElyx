import threading
import time

from android_utils import run_on_ui_thread
from client_utils import get_account_instance, send_request, RequestCallback
from elyx import Callback

from core import const
from core.qlog import d, e, i, w


def parseFields(text):
    info = {}
    for line in text.splitlines():
        k, sep, v = line.partition("=")
        if sep:
            k, v = k.strip(), v.strip()
            info[k] = int(v) if v.isdigit() else v
    return info


def history(chat, limit, offsetId=0):
    generation = const.lifecycleGeneration
    from org.telegram.tlgen import TLGen_InputPeer_inputPeerChannel, TLMethod_messages_getHistory
    req = TLMethod_messages_getHistory()
    req.peer = TLGen_InputPeer_inputPeerChannel()
    req.peer.channel_id = chat.id
    req.peer.access_hash = chat.access_hash
    req.offset_id = offsetId
    req.limit = limit
    respHolder = []
    respEvent = threading.Event()

    def handle(response, error):
        if not const.lifecycleCurrent(generation):
            d("[memory] tg history callback stale skipped")
        elif response and not error:
            respHolder.append(response)
        respEvent.set()

    send_request(req, RequestCallback(handle))
    respEvent.wait(30)
    if not respHolder:
        return None
    return respHolder[0].messages


def resolveChannel(username):
    generation = const.lifecycleGeneration
    account = get_account_instance()
    chatHolder = []
    resolveEvent = threading.Event()

    def resolve():
        if not const.lifecycleCurrent(generation):
            d("[memory] tg resolve stale skipped")
            resolveEvent.set()
            return
        try:
            mc = account.getMessagesController()

            def onResolved(peerId):
                def done():
                    if not const.lifecycleCurrent(generation):
                        d("[memory] tg resolve callback stale skipped")
                        resolveEvent.set()
                        return
                    if peerId and peerId < 0:
                        try:
                            chatHolder.append(mc.getChat(-peerId))
                        except Exception as ex:
                            w(f"[tgdownload] resolve chat failed: {ex}")
                    resolveEvent.set()
                run_on_ui_thread(done)

            mc.getUserNameResolver().resolve(username, Callback(onResolved))
        except Exception as ex:
            w(f"[tgdownload] resolve failed: {ex}")
            resolveEvent.set()

    run_on_ui_thread(resolve)
    resolveEvent.wait(10)
    return chatHolder[0] if chatHolder and chatHolder[0] else None


def fetchChannelMessages(username, limit=50):
    chat = resolveChannel(username)
    return history(chat, limit) if chat else None


def fetchRemoteConfig(username, expectedId, messageId=65):
    for attempt in (1, 2):
        chat = resolveChannel(username)
        if not chat or int(chat.id) != int(expectedId):
            w("[config] telegram config channel unavailable "
              f"id={getattr(chat, 'id', None)} attempt={attempt}")
        else:
            for messages in (history(chat, 1, messageId + 1),
                             history(chat, 50)):
                if not messages:
                    continue
                for idx in range(messages.size()):
                    text = str(messages.get(idx).message or "")
                    if text.startswith("remote_config"):
                        return parseFields(text)
            w(f"[config] telegram config empty attempt={attempt}")
        if attempt == 1:
            time.sleep(2)
    return {}


def findTagInfo(messages, tag, build=None):
    if not tag or not isinstance(tag, str):
        return {}
    try:
        for idx in range(messages.size()):
            msg = messages.get(idx)
            text = str(msg.message or "")
            if text.startswith(tag):
                info = parseFields(text)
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
                    if doc:
                        for attrIdx in range(doc.attributes.size()):
                            try:
                                fileName = str(doc.attributes.get(attrIdx).file_name or "")
                            except Exception:
                                continue
                            if fileName.endswith(extension):
                                return doc
                except Exception as ex:
                    d(f"[tgdownload] read message document failed: {ex}")
    except Exception as ex:
        e(f"[tgdownload] document scan failed: {ex}")
    return None


def resolveChannelDocument(username, tag, extension, limit=50):
    if not tag or not isinstance(tag, str):
        return {}, None, None
    messages = fetchChannelMessages(username, limit)
    if not messages:
        return {}, None, None
    info = findTagInfo(messages, tag)
    document = None
    docId = info.get("document", 0)
    if docId:
        document = findDocument(messages, docId, extension)
    return info, document, messages


progressCallback = None
progressOwner = 0
downloadGeneration = 0


def downloadDocument(document, destPath, timeout=90, onProgress=None,
                     parent="download", progressTarget=0):
    global progressCallback, progressOwner, downloadGeneration
    generation = const.lifecycleGeneration
    downloadGeneration += 1
    owner = downloadGeneration
    progressOwner = owner
    progressCallback = onProgress
    target = progressTarget or (2 if onProgress is not None else 0)
    try:
        from core.javaClient import javaCall
        got = javaCall("com.quanta.core.QuantaServerConfig$Download", "download",
                       ("java.lang.Object", "java.lang.String", "long",
                        "java.lang.String", "int"),
                       document, str(destPath), int(timeout), str(parent),
                       int(target))
        if not const.lifecycleCurrent(generation):
            i("[memory] tg download result stale skipped")
            return None
        return str(got) if got else None
    except Exception as ex:
        e(f"[tgdownload] download failed: {ex}")
        return None
    finally:
        if progressOwner == owner:
            progressCallback = None
            progressOwner = 0
        else:
            i("[memory] tg download progress owner retained by newer download")


def clear():
    global progressCallback, progressOwner, downloadGeneration
    downloadGeneration += 1
    progressCallback = None
    progressOwner = 0
    d("[memory] tg download callback cleared")
