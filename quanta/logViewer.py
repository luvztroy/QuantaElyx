import os

from java import jclass
from client_utils import get_last_fragment
import core.qlog as qlog


CHUNK_BYTES = 8192
TITLE = "logs.txt"


def isErrorLine(line):
    return "[ERROR]" in line or "[CRASH]" in line


def readLines():
    try:
        path = qlog.getLogPath()
    except Exception:
        path = None
    if path:
        try:
            if os.path.exists(path) and os.path.getsize(path) > 0:
                with open(path, "r", encoding="utf-8", errors="replace") as f:
                    return f.read().splitlines()
        except Exception:
            pass
    try:
        return qlog.getLogLines()
    except Exception:
        return []


def plain(text):
    node = jclass("org.telegram.tgnet.tl.TL_iv$textPlain")()
    node.text = text
    return node


def bold(text):
    node = jclass("org.telegram.tgnet.tl.TL_iv$textBold")()
    node.text = plain(text)
    return node


def preformatted(text):
    block = jclass("org.telegram.tgnet.tl.TL_iv$pageBlockPreformatted")()
    block.text = plain(text)
    block.language = ""
    return block


def errorParagraph(text):
    block = jclass("org.telegram.tgnet.tl.TL_iv$pageBlockParagraph")()
    block.text = bold(text)
    return block


def chunkLines(lines):
    chunks = []
    current = []
    currentBytes = 0
    currentError = False
    for line in lines:
        error = isErrorLine(line)
        size = len(line.encode("utf-8")) + 1
        if current and (error != currentError or currentBytes + size > CHUNK_BYTES):
            chunks.append((currentError, "\n".join(current)))
            current = []
            currentBytes = 0
        current.append(line)
        currentBytes += size
        currentError = error
    if current:
        chunks.append((currentError, "\n".join(current)))
    return chunks


def buildPage(blocks, title=TITLE):
    page = jclass("org.telegram.tgnet.tl.TL_iv$TL_page")()
    page.url = title
    for block in blocks:
        page.blocks.add(block)
    webpage = jclass("org.telegram.tgnet.TLRPC$TL_webPage")()
    webpage.url = title
    webpage.site_name = title
    webpage.title = title
    webpage.type = "article"
    webpage.cached_page = page
    return webpage


def viewTextFile(path, title):
    try:
        if not os.path.exists(path):
            return
        with open(path, "r", encoding="utf-8", errors="replace") as f:
            lines = f.read().splitlines()
        if lines:
            chunks = chunkLines(lines)
        else:
            chunks = [(False, "Empty file.")]
        blocks = []
        for isError, text in chunks:
            if isError:
                blocks.append(errorParagraph(text))
            else:
                blocks.append(preformatted(text))
        webpage = buildPage(blocks, title=title)
        fragment = get_last_fragment()
        if fragment is None:
            return
        viewer = fragment.createArticleViewer(False)
        if viewer is None:
            return
        viewer.open(webpage, "")
    except Exception as ex:
        try:
            qlog.e(f"[logviewer] view file failed: {ex}")
        except Exception:
            pass


def viewLogs():
    try:
        lines = readLines()
        if lines:
            chunks = chunkLines(lines)
        else:
            chunks = [(False, "No logs recorded yet.")]
        blocks = []
        for isError, text in chunks:
            if isError:
                blocks.append(errorParagraph(text))
            else:
                blocks.append(preformatted(text))
        webpage = buildPage(blocks)
        fragment = get_last_fragment()
        if fragment is None:
            return
        viewer = fragment.createArticleViewer(False)
        if viewer is None:
            return
        viewer.open(webpage, "")
    except Exception as ex:
        try:
            qlog.e(f"[logviewer] view logs failed: {ex}")
        except Exception:
            pass


def clearLogs():
    try:
        qlog.clearLog()
    except Exception as ex:
        try:
            qlog.e(f"[logviewer] clear logs failed: {ex}")
        except Exception:
            pass


def shareLogs():
    try:
        from quanta.settingsTools import shareFile
        from java.io import File
        path = qlog.getLogPath()
        if path is None or not os.path.exists(path):
            return
        shareFile(File(path))
    except Exception as ex:
        try:
            qlog.e(f"[logviewer] share logs failed: {ex}")
        except Exception:
            pass
