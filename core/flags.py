import json
import os
import re
import secrets
import threading
import time

import core.const as const
from core.qlog import i, e
from core.utils import isOnline

flagsTimeout = 15
flagsRetryDelays = (2, 5, 15)

_lock = threading.Lock()
_states = {}
_seenKeys = set()
_fetchedAt = 0
_fetching = False
_isDev = False
_badBuilds = []
_targetedUpdate = None
_badChanged = False
_fetchedOnce = False
_firstFetchChanged = False


def isDev():
    try:
        return bool(_isDev)
    except Exception:
        return False
_fetchThread = None
_timeOffset = 0.0
_changeCallback = None
_killedChanged = False

_staleKeyRe = re.compile(r"^(create_settings|general_settings|appearance_settings|chats_settings|others_settings|language_settings|pinned_reactions_settings|debug_page|cloud_backup_page)_(header|divider|text|custom)_[0-9]+$")
_retiredKeys = frozenset({
    "flags_overrides",
    "reset_install_id",
    "export_all_settings",
    "export_all_plugins",
    "support_boosty",
    "support_tonkeeper",
    "flags_test_early_access",
})


def _isStaleKey(key):
    try:
        if not isinstance(key, str):
            return False
        if key in _retiredKeys:
            return True
        return _staleKeyRe.match(key) is not None
    except Exception:
        return False


def flagsDir():
    try:
        from file_utils import get_files_dir
        base = get_files_dir()
        if not base:
            return None
        return os.path.join(base, "quanta", "flags")
    except Exception:
        return None


def cachePath():
    d = flagsDir()
    return os.path.join(d, "flags.json") if d else None


def _atomicWrite(path, data):
    tmp = path + ".tmp"
    with open(tmp, "w") as f:
        f.write(data)
    os.replace(tmp, path)


def loadCache():
    global _states, _fetchedAt, _seenKeys, _isDev, _badBuilds
    try:
        path = cachePath()
        if not path or not os.path.exists(path):
            i(f"[flags] cache file missing: {path}, starting empty")
            return
        with open(path) as f:
            data = json.load(f)
        if not isinstance(data, dict):
            i(f"[flags] cache file invalid: {path}, starting empty")
            return
        seen = data.get("seenKeys")
        if isinstance(seen, list):
            _seenKeys = set(k for k in seen if isinstance(k, str))
        cachedTid = data.get("telegramId")
        currentTid = telegramId()
        if currentTid is None or cachedTid != currentTid:
            i(f"[flags] cache account mismatch (cached={cachedTid} current={currentTid}), starting empty")
            return
        states = data.get("states")
        fetched = data.get("fetchedAt")
        devFlag = data.get("isDev")
        if isinstance(devFlag, bool):
            _isDev = devFlag
        if isinstance(states, dict):
            _states = states
            stale = [k for k in list(_states) if _isStaleKey(k)]
            if stale:
                for k in stale:
                    del _states[k]
                i(f"[flags] cache pruned: dropped {len(stale)} stale keys")
                saveCache()
        if isinstance(fetched, (int, float)):
            _fetchedAt = fetched
        bad = data.get("badBuilds")
        if isinstance(bad, list):
            _badBuilds = [int(b) for b in bad if isinstance(b, (int, float)) and not isinstance(b, bool)]
        killed = killedKeys()
        killedStr = ", ".join(killed) if killed else "none"
        i(f"[flags] cache loaded: {len(_states)} keys, {len(killed)} killed: {killedStr} @ {path}")
    except Exception as ex:
        e(f"[flags] cache load failed, using defaults: {ex}")


def saveCache(force=False):
    try:
        path = cachePath()
        if not path:
            e("[flags] cache save failed: no cache path")
            return
        with _lock:
            if not force and not _states:
                try:
                    with open(path) as f:
                        diskStates = json.load(f).get("states")
                    if isinstance(diskStates, dict) and diskStates:
                        i("[flags] cache save skipped: protecting non-empty on-disk cache")
                        return
                except Exception:
                    pass
            os.makedirs(os.path.dirname(path), exist_ok=True)
            seen = sorted(_seenKeys)
            if not seen:
                try:
                    with open(path) as f:
                        diskSeen = json.load(f).get("seenKeys")
                    if isinstance(diskSeen, list) and diskSeen:
                        seen = sorted(k for k in diskSeen if isinstance(k, str))
                except Exception:
                    pass
            _atomicWrite(path, json.dumps({
                "states": _states,
                "seenKeys": seen,
                "fetchedAt": _fetchedAt,
                "isDev": _isDev,
                "telegramId": telegramId(),
                "badBuilds": _badBuilds,
            }))
        i(f"[flags] cache saved: {len(_states)} keys @ {path}")
    except Exception as ex:
        e(f"[flags] cache save failed: {ex}")


def recordKey(key):
    try:
        with _lock:
            if key in _seenKeys:
                return
            _seenKeys.add(key)
    except Exception as ex:
        e(f"[flags] record key failed: {ex}")


def seenKeys():
    return sorted(_seenKeys)


def _state(key):
    state = _states.get(key)
    return state if isinstance(state, dict) else None


def enabled(key):
    try:
        state = _state(key)
        if state is not None and "enabled" in state:
            return bool(state["enabled"])
        return True
    except Exception as ex:
        e(f"[flags] enabled check failed: {ex}")
        return True


def killedKeys():
    try:
        return sorted(k for k, s in _states.items() if isinstance(s, dict) and "enabled" in s and not s["enabled"])
    except Exception:
        return []


def stateReason(key):
    try:
        state = _state(key)
        if state is not None:
            reason = state.get("reason")
            if isinstance(reason, str) and reason:
                return reason
        return "killed"
    except Exception:
        return "killed"


def deviceLocale():
    try:
        from org.telegram.messenger import LocaleController
        code = LocaleController.getInstance().getCurrentLocaleInfo().getLangCode()
        code = str(code).strip() if code else ""
        return code or None
    except Exception as ex:
        e(f"[flags] locale read failed: {ex}")
        return None


def telegramId():
    try:
        from org.telegram.messenger import UserConfig
        account = UserConfig.selectedAccount
        userId = UserConfig.getInstance(account).getClientUserId()
        if userId:
            return int(userId)
        return None
    except Exception as ex:
        e(f"[flags] telegram id read failed: {ex}")
        return None


def installToken(tid=None):
    try:
        import store as settings
        if tid is None:
            tid = telegramId()
        if tid is None:
            return None
        key = "install_token_" + str(tid)
        token = settings.get(key)
        if isinstance(token, str) and re.fullmatch(r"[0-9a-f]{32}", token):
            return token
        token = secrets.token_hex(16)
        settings.set(key, token)
        return token
    except Exception as ex:
        e(f"[flags] install token failed: {ex}")
        return None


def reportId():
    try:
        return installToken(telegramId()) or None
    except Exception as ex:
        e(f"[flags] report id failed: {ex}")
        return None


def clientVersion():
    try:
        from org.telegram.messenger import BuildVars
        version = BuildVars.BUILD_VERSION_STRING
        version = str(version).strip() if version else ""
        return version or None
    except Exception as ex:
        e(f"[flags] client version read failed: {ex}")
        return None


def clientPackage():
    try:
        from org.telegram.messenger import ApplicationLoader
        package = ApplicationLoader.applicationContext.getPackageName()
        package = str(package).strip() if package else ""
        return package or None
    except Exception as ex:
        e(f"[flags] client package read failed: {ex}")
        return None


def setChangeCallback(cb):
    global _changeCallback
    _changeCallback = cb


def killedChanged():
    return _killedChanged


def isBuildBad(build):
    try:
        return int(build) in _badBuilds
    except Exception:
        return False


def badBuildsChanged():
    return _badChanged


def pendingTargetedUpdate():
    return _targetedUpdate


def fetchedOnce():
    return _fetchedOnce


def firstFetchChanged():
    return _firstFetchChanged


def clearAccountState():
    global _isDev, _states, _fetchedOnce, _targetedUpdate
    with _lock:
        _isDev = False
        _states = {}
        _fetchedOnce = False
        _targetedUpdate = None


def fetchAsync():
    global _fetching, _fetchThread
    if const.closed:
        return
    try:
        thread = threading.Thread(target=fetchNow, daemon=True)
        with _lock:
            if _fetching:
                return
            _fetching = True
            _fetchThread = thread
            thread.start()
    except Exception as ex:
        e(f"[flags] fetch spawn failed: {ex}")
        with _lock:
            _fetching = False


def stop():
    global _fetching
    with _lock:
        if _fetchThread is not None and _fetchThread.is_alive():
            return
        _fetching = False


def _serverTimeSeconds(data):
    try:
        value = data.get("serverTime")
        if isinstance(value, bool):
            return None
        if isinstance(value, (int, float)):
            if value > 1000000000000:
                value = value / 1000
            return float(value)
        if isinstance(value, str):
            text = value.strip()
            if not text:
                return None
            try:
                return float(text)
            except Exception:
                pass
            from datetime import datetime, timezone
            parsed = datetime.fromisoformat(text.replace("Z", "+00:00"))
            if parsed.tzinfo is None:
                parsed = parsed.replace(tzinfo=timezone.utc)
            return parsed.timestamp()
    except Exception:
        return None
    return None


def _postFeatures(body):
    import requests
    for attempt in range(4):
        try:
            resp = requests.post(
                const.flagsEndpoint,
                json=body,
                headers={
                    "Content-Type": "application/json",
                },
                timeout=flagsTimeout,
            )
            status = resp.status_code
            if status == 400:
                e("[flags] fetch rejected (400), not retrying")
                return None, None, False, None, None
            if status == 429:
                if attempt < 3:
                    if const.closed:
                        return None, None, False, None, None
                    e(f"[flags] fetch rate-limited (429), retrying in 60s (attempt {attempt + 1}/4)")
                    time.sleep(60)
                    continue
                e("[flags] fetch rate-limited (429), giving up")
                return None, None, False, None, None
            resp.raise_for_status()
            data = resp.json()
            features = data.get("features")
            if not isinstance(features, dict):
                raise ValueError("evaluate response has no features map")
            badRaw = data.get("badBuilds")
            badList = []
            if isinstance(badRaw, list):
                badList = [int(b) for b in badRaw if isinstance(b, (int, float)) and not isinstance(b, bool)]
            targetedRaw = data.get("targetedUpdate")
            targetedName = targetedRaw.get("filename") if isinstance(targetedRaw, dict) else None
            targeted = targetedName.strip() if isinstance(targetedName, str) and targetedName.strip() else None
            return features, _serverTimeSeconds(data), bool(data.get("isDev")), badList, targeted
        except Exception as ex:
            if attempt < 3:
                if const.closed:
                    return None, None, False, None, None
                delay = flagsRetryDelays[attempt]
                e(f"[flags] fetch failed, retrying in {delay}s (attempt {attempt + 1}/4): {ex}")
                time.sleep(delay)
            else:
                e(f"[flags] fetch failed, keeping cache ({len(_states)} keys, {len(killedKeys())} killed): {ex}")
                return None, None, False, None, None


def _applyFeatures(keys, features):
    global _states
    if not keys:
        return False
    requested = set(keys)
    kept = {k: v for k, v in _states.items() if k not in requested}
    newStates = dict(kept)
    newStates.update(features)
    changed = newStates != _states
    _states = newStates
    return changed


def fetchNow():
    global _states, _fetchedAt, _fetching, _killedChanged, _timeOffset, _isDev, _badBuilds, _badChanged, _fetchedOnce, _firstFetchChanged, _targetedUpdate
    keys = []
    capped = False
    features = None
    try:
        from core.const import __build__, __version__
        with _lock:
            keys = sorted(_seenKeys)
            capped = len(keys) > 200
            keys = keys[:200]
        if not keys:
            i("[flags] no keys recorded, skipping fetch")
            return
        telegramIdVal = telegramId()
        if not telegramIdVal:
            i("[flags] no telegram id, skipping fetch")
            return
        ts = int(time.time() + _timeOffset)
        body = {
            "p_build": __build__,
            "p_app_version": __version__,
            "p_locale": deviceLocale(),
            "p_features": keys,
            "p_timestamp": ts,
        }
        installTokenVal = installToken(telegramIdVal)
        if installTokenVal:
            body["p_install_token"] = installTokenVal
        clientVersionVal = clientVersion()
        if clientVersionVal:
            body["p_client_version"] = clientVersionVal
        clientPackageVal = clientPackage()
        if clientPackageVal:
            body["p_client_package"] = clientPackageVal
        try:
            import store as settings
            body["p_update_branch"] = min(3, max(0, int(settings.get("update_branch", 0) or 0)))
        except Exception:
            pass
        if not isOnline(const.flagsEndpoint):
            i("[flags] no internet connection, using cache")
            return
        features, serverTs, devFlag, badBuilds, targeted = _postFeatures(body)
        if features is None:
            return
        if serverTs:
            _timeOffset = serverTs - time.time()
        if const.closed:
            return
        with _lock:
            _isDev = bool(devFlag)
            oldKilled = set(killedKeys())
            changed = _applyFeatures(keys, features)
            _killedChanged = oldKilled != set(killedKeys())
            oldBad = set(_badBuilds)
            _badBuilds = list(badBuilds) if isinstance(badBuilds, list) else []
            _badChanged = oldBad != set(_badBuilds)
            _targetedUpdate = targeted
            _fetchedAt = time.time()
            _firstFetchChanged = not _fetchedOnce
            _fetchedOnce = True
        saveCache()
        if changed or _badChanged or _firstFetchChanged or _targetedUpdate:
            cb = _changeCallback
            if cb is not None:
                try:
                    cb()
                except Exception as ex:
                    e(f"[flags] change callback failed: {ex}")
        i(f"[flags] fetch ok: {len(_states)} keys, {len(killedKeys())} killed, targeted={_targetedUpdate}")
    except Exception as ex:
        e(f"[flags] fetch failed, keeping cache ({len(_states)} keys, {len(killedKeys())} killed): {ex}")
    finally:
        with _lock:
            _fetching = False
        with _lock:
            pending = sorted(set(_seenKeys) - set(keys))
        if pending and not capped:
            fetchAsync()


def start():
    try:
        loadCache()
        try:
            from com.exteragram.messenger.plugins import PluginsController
            PluginsController.getInstance().loadPluginSettings("quanta")
        except Exception:
            pass
        fetchAsync()
    except Exception as ex:
        e(f"[flags] start failed: {ex}")


def refreshNow():
    fetchAsync()


def lastSyncedText():
    try:
        if not _fetchedAt:
            return "Never"
        return time.strftime("%Y-%m-%d %H:%M", time.localtime(_fetchedAt))
    except Exception:
        return "Unknown"
