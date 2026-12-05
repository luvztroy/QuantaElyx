import hashlib
import json
import os

from core.const import dexChannel, dexTag
from core.qlog import i, e
from core.tgdownload import downloadDocument, fetchChannelMessages, findDocument, findTagInfo

readyCache = {}


def filesSubDir(name):
    try:
        from file_utils import get_files_dir
        base = get_files_dir()
        if not base:
            return None
        return os.path.join(base, "quanta", name)
    except Exception:
        return None


def dexDir():
    return filesSubDir("dex")


def manifestPath():
    d = dexDir()
    return os.path.join(d, "manifest.json") if d else None


def assetDir():
    return filesSubDir("assets")


def localesDir():
    return filesSubDir("locales")


def assetPath(name):
    d = assetDir()
    return os.path.join(d, name) if d else None


def localePath(locale):
    d = localesDir()
    return os.path.join(d, f"strings_{locale}.json") if d else None


def storedManifest():
    try:
        path = manifestPath()
        if not path:
            return None
        with open(path, "r", encoding="utf-8") as f:
            return json.load(f)
    except Exception:
        return None


def fileSha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        while True:
            chunk = f.read(65536)
            if not chunk:
                break
            h.update(chunk)
    return h.hexdigest()


def verifyFile(d, name, entry):
    if not d:
        return False
    path = os.path.join(d, name)
    try:
        if os.path.getsize(path) != entry["size"]:
            return False
        return fileSha256(path) == entry["sha256"]
    except Exception:
        return False


def tmpVerified(tmp, entry):
    try:
        return os.path.getsize(tmp) == entry["size"] and fileSha256(tmp) == entry["sha256"]
    except Exception:
        return False


def verifyDex(name, entry):
    return verifyFile(dexDir(), name, entry)


def writeManifest(manifest):
    tmpManifest = manifestPath() + ".tmp"
    with open(tmpManifest, "w", encoding="utf-8") as f:
        json.dump(manifest, f)
    os.replace(tmpManifest, manifestPath())


def fetchRemoteManifest():
    from core.const import dex
    messages = fetchChannelMessages(dexChannel)
    if not messages:
        return None, None, {}
    info = findTagInfo(messages, dexTag, build=dex)
    manifestId = info.get("manifest", 0)
    if not manifestId:
        e("[dexstore] no manifest in dex metadata")
        return None, None, {}
    doc = findDocument(messages, manifestId, ".json")
    if not doc:
        e("[dexstore] manifest document not found")
        return None, None, {}
    d = dexDir()
    if not d:
        return None, None, {}
    os.makedirs(d, exist_ok=True)
    tmp = os.path.join(d, "manifest.json.remote.tmp")
    try:
        got = downloadDocument(doc, tmp, parent="dex")
        if not got:
            return None, None, {}
        with open(tmp, "r", encoding="utf-8") as f:
            return json.load(f), messages, info
    except Exception as ex:
        e(f"[dexstore] manifest fetch failed: {ex}")
        return None, None, {}
    finally:
        try:
            os.remove(tmp)
        except Exception:
            pass


def adoptIfMatching():
    from core.const import dex
    if isReady(dex):
        return True
    try:
        manifest, messages, info = fetchRemoteManifest()
        if not manifest or manifest.get("build") != dex:
            return False
        dexes = manifest.get("dexes") or {}
        if not dexes:
            return False
        if not all(verifyDex(name, entry) for name, entry in dexes.items()):
            return False
        assets = manifest.get("assets") or {}
        if not all(verifyFile(assetDir(), name, entry) for name, entry in assets.items()):
            return False
        locales = manifest.get("locales") or {}
        if locales and not all(verifyFile(localesDir(), name, entry) for name, entry in locales.items()):
            return False
        d = dexDir()
        if not d:
            return False
        os.makedirs(d, exist_ok=True)
        writeManifest(manifest)
        i(f"[dexstore] dex adopted for build {dex}")
        return True
    except Exception as ex:
        e(f"[dexstore] adopt failed: {ex}")
        return False


def isReady(build):
    manifest = storedManifest()
    if not manifest or manifest.get("build") != build:
        return False
    dexes = manifest.get("dexes") or {}
    if not dexes:
        return False
    d = dexDir()
    if not d:
        return False
    try:
        stats = []
        for name in sorted(dexes):
            st = os.stat(os.path.join(d, name))
            stats.append((name, st.st_size, st.st_mtime_ns, st.st_ctime_ns, st.st_ino))
        locales = manifest.get("locales") or {}
        ld = localesDir()
        if locales:
            if not ld:
                return False
            for name in sorted(locales):
                st = os.stat(os.path.join(ld, name))
                stats.append((name, st.st_size, st.st_mtime_ns, st.st_ctime_ns, st.st_ino))
        fingerprint = (json.dumps(manifest, sort_keys=True), tuple(stats))
    except Exception:
        return False
    cached = readyCache.get(build)
    if cached is not None and cached[0] == fingerprint:
        return cached[1]
    result = all(verifyDex(name, entry) for name, entry in dexes.items())
    if result and locales:
        result = all(verifyFile(localesDir(), name, entry) for name, entry in locales.items())
    readyCache[build] = (fingerprint, result)
    return result


def clearStored():
    d = dexDir()
    if not d or not os.path.exists(d):
        return [], []
    deleted, failed = [], []
    for name in os.listdir(d):
        path = os.path.join(d, name)
        try:
            if os.path.isfile(path):
                os.remove(path)
                deleted.append(name)
        except Exception:
            failed.append(name)
    return deleted, failed


def storedBytes(dexName):
    from core.const import dex
    manifest = storedManifest()
    if not manifest or manifest.get("build") != dex:
        return None
    entry = (manifest.get("dexes") or {}).get(dexName)
    if not entry or not verifyDex(dexName, entry):
        return None
    d = dexDir()
    with open(os.path.join(d, dexName), "rb") as f:
        return f.read()


def extractVerified(zf, zipName, destDir, fileName, entry):
    try:
        data = zf.read(zipName)
    except Exception:
        e(f"[dexstore] archive missing: {zipName}")
        return False
    path = os.path.join(destDir, fileName)
    ftmp = path + ".tmp"
    try:
        with open(ftmp, "wb") as f:
            f.write(data)
    except Exception as ex:
        e(f"[dexstore] archive extract failed: {ex}")
        return False
    ok = tmpVerified(ftmp, entry)
    if not ok:
        try:
            os.remove(ftmp)
        except Exception:
            pass
        e(f"[dexstore] bad archive entry: {zipName}")
        return False
    os.replace(ftmp, path)
    return True


def downloadArchive(manifest, dexes, d, onProgress, archiveDoc):
    from core.const import dex
    archive = manifest["archive"]
    total = manifest.get("archive_size") or sum(e["size"] for e in dexes.values())
    count = len(dexes)
    if onProgress is not None:
        onProgress(0, total, archive, 0, count)
    tmp = os.path.join(d, archive + ".tmp")
    try:
        def progress(doneBytes, totalBytes):
            if onProgress is not None:
                onProgress(doneBytes, totalBytes, archive, 0, count)

        got = downloadDocument(archiveDoc, tmp, onProgress=progress, parent="dex")
        if not got:
            e("[dexstore] archive download failed")
            return False
        expectedSha = manifest.get("archive_sha256")
        if expectedSha and fileSha256(tmp) != expectedSha:
            e("[dexstore] bad archive download")
            return False
        import zipfile
        doneFiles = 0
        with zipfile.ZipFile(tmp) as zf:
            for name, entry in dexes.items():
                if not extractVerified(zf, name, d, name, entry):
                    return False
                doneFiles += 1
                if onProgress is not None:
                    onProgress(total, total, name, doneFiles, count)
            assets = manifest.get("assets") or {}
            ad = assetDir()
            if assets and ad:
                os.makedirs(ad, exist_ok=True)
                for name, entry in assets.items():
                    if not extractVerified(zf, entry.get("path") or name, ad, name, entry):
                        return False
            locales = manifest.get("locales") or {}
            ld = localesDir()
            if locales and ld:
                os.makedirs(ld, exist_ok=True)
                for name, entry in locales.items():
                    if not extractVerified(zf, entry.get("path") or name, ld, name, entry):
                        return False
        writeManifest(manifest)
        i(f"[dexstore] dex ready for build {dex}")
        return True
    except Exception as ex:
        e(f"[dexstore] archive download failed: {ex}")
        return False
    finally:
        try:
            os.remove(tmp)
        except Exception:
            pass


def ensureDownloaded(onProgress=None):
    from core.const import dex
    if isReady(dex):
        return True
    try:
        manifest, messages, info = fetchRemoteManifest()
        if not manifest:
            return False
        if manifest.get("build") != dex:
            e("[dexstore] manifest build mismatch")
            return False
        dexes = manifest.get("dexes") or {}
        if not dexes:
            e("[dexstore] empty manifest")
            return False
        d = dexDir()
        if not d:
            return False
        os.makedirs(d, exist_ok=True)
        archiveDoc = findDocument(messages, info.get("archive", 0), ".qdex")
        if not archiveDoc:
            e("[dexstore] archive document not found")
            return False
        return downloadArchive(manifest, dexes, d, onProgress, archiveDoc)
    except Exception as ex:
        e(f"[dexstore] download failed: {ex}")
        return False
