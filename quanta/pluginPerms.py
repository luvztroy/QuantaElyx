import sys
import time

import quanta.permissions as perms
import store as settings
from core.const import dex
from core.dexloader import isReady
from core.javaClient import call
from core.qlog import d, i, e

CLIENT_NATIVE_LIBS = {
    "libfreetype.so", "libharfbuzz.so", "libfribidi.so", "libraqm.so",
    "libjpeg.so", "libpng16.so", "libwebp.so", "libwebpmux.so",
    "libwebpdemux.so", "libtiff.so", "libopenjp2.so", "liblcms2.so",
}


class PermHooks:
    def permPageCall(self, name, sig, *args):
        try:
            if not isReady(dex):
                i(f"[PluginEngine] perm page {name} deferred: dex {dex} not ready")
                return None
            cls = self.dexClass("permissions.dex",
                                "com.quanta.permissions.QuantaPermissionsPage")
            if cls is None:
                e(f"[PluginEngine] perm page class missing for {name}")
                return None
            return call(cls, name, sig, *args)
        except Exception as ex:
            if "dex not ready" in str(ex):
                i(f"[PluginEngine] perm page {name} deferred: {ex}")
            else:
                e(f"[PluginEngine] perm page {name} failed: {ex}")
            return None

    def maybeGrandfatherPermissions(self):
        self.permPageCall("maybeGrandfatherPermissions", ())

    def maybeRegrantIsolated(self):
        self.permPageCall("maybeRegrantIsolated", ())

    def clearTransientPermState(self):
        self.permPageCall("clearTransientPermState", ())

    def applyMasterEnabled(self, newVal):
        self.permPageCall("applyMasterEnabled", ("boolean",), bool(newVal))

    def masterSync(self, enabled):
        perms.setMasterEnabled(bool(enabled))
        self.installPermissionGate()
        i(f"[PluginEngine] permission master synced enabled={bool(enabled)}")

    def gateAttributedPid(self):
        pid = perms.threadPid() or perms.markCurrent()
        if pid:
            return str(pid)
        frame = sys._getframe(1)
        if frame is not None:
            frame = frame.f_back
        return self.callerPidFrom(frame) or ""

    def callerPidFrom(self, frame):
        try:
            while frame is not None:
                try:
                    gid = frame.f_globals.get("__id__")
                    if not gid:
                        mod = frame.f_globals.get("__name__") or ""
                        if mod.startswith("ElyxPlugins."):
                            gid = mod.split(".")[1]
                    path = None
                    if not gid:
                        path = (perms.callerFile(frame) or "").replace("\\", "/")
                        if "/ElyxPlugins/" in path:
                            gid = path.split("/ElyxPlugins/")[1].split("/")[0]
                    if isinstance(gid, str) and gid:
                        if gid != "quanta":
                            return gid
                        if path is None:
                            path = perms.callerFile(frame)
                        if perms.isQuantaFile(path):
                            return "quanta"
                    s = frame.f_locals.get("self")
                    if s is not None:
                        sid = getattr(s, "id", None)
                        if isinstance(sid, str) and sid:
                            if sid != "quanta":
                                return sid
                            if path is None:
                                path = perms.callerFile(frame)
                            if perms.isQuantaFile(path):
                                return "quanta"
                except Exception as ex:
                    d(f"[PluginEngine] caller pid frame probe failed: {ex}")
                frame = frame.f_back
            return None
        except Exception:
            return None


    def installPermissionGate(self):
        master = settings.getPrefBool(perms.MASTER_KEY, False)
        i(f"[PluginEngine] permission master update read enabled={master}")
        perms.setMasterEnabled(master)
        try:
            if master:
                self.permPySinks = bool(perms.installPythonSinks(
                    self.guardCap, self.callerPidFrom))
                i("[PluginEngine] python capability sinks installed")
            else:
                perms.uninstallPythonSinks()
                self.permPySinks = False
                i("[PluginEngine] python capability sinks removed master off")
        except Exception as ex:
            e(f"[PluginEngine] python sink install failed: {ex}")
        try:
            if getattr(self, "gateInstalledMaster", None) == master:
                return
            if not isReady(dex):
                return
            cls = self.dexClass("gates.dex", "com.quanta.permissions.gates.QuantaGates")
            if cls is None:
                return
            call(cls, "install", ("boolean",), master)
            self.gateInstalledMaster = master
        except Exception as ex:
            e(f"[PluginEngine] permission gate install failed: {ex}")

    def teardownPermissionGate(self):
        i("[permv2] gate teardown start")
        try:
            cls = (getattr(self, "dexClasses", {}) or {}).get(
                ("gates.dex", "com.quanta.permissions.gates.QuantaGates"))
            if cls is None:
                i("[permv2] gate teardown ok gates not loaded unhooked=0")
                return
            cls.getMethod("teardown").invoke(None)
            self.gateInstalledMaster = None
            i("[permv2] gate teardown ok")
        except Exception as ex:
            e(f"[permv2] gate teardown failed: {ex}")

    def guardCap(self, perm, frame=None, detail=None):
        if not perms.masterOn():
            return True
        pid = None
        try:
            pid = perms.threadPid() or perms.markCurrent()
            if pid:
                pid = str(pid)
            else:
                if frame is None:
                    frame = sys._getframe(1)
                pid = self.callerPidFrom(frame)
            if not pid or pid == "quanta":
                if not pid and perm == perms.NATIVE:
                    probe = frame
                    while probe is not None:
                        if perms.isQuantaFile(perms.callerFile(probe)):
                            return True
                        probe = probe.f_back
                    if detail in CLIENT_NATIVE_LIBS:
                        i(f"[permv2] unattributed client native pass detail={detail}")
                        return True
                    perms.logBlocked("unattributed", perm, detail)
                    i(f"[permv2] unattributed native denied detail={detail}")
                    return False
                if not pid:
                    counts = getattr(self, "unattributedCounts", None)
                    if counts is None:
                        counts = self.unattributedCounts = {}
                    counts[perm] = counts.get(perm, 0) + 1
                    summaryAt = getattr(self, "unattributedSummaryAt", None)
                    if summaryAt is None:
                        summaryAt = self.unattributedSummaryAt = {}
                    now = time.time()
                    if counts[perm] == 1:
                        summaryAt[perm] = now
                        i(f"[permv2] unattributed pass perm={perm} detail={detail} documented residual repeats suppressed")
                    elif counts[perm] % 10000 == 0 and now - summaryAt.get(perm, 0) >= 900:
                        summaryAt[perm] = now
                        i(f"[permv2] unattributed pass summary perm={perm} count={counts[perm]} repeats suppressed")
                return True
            if not perms.checkPermission(pid, perm):
                perms.logBlocked(pid, perm, detail)
                return False
            perms.logUse(pid, perm, detail)
            return True
        except Exception as ex:
            e(f"[PluginEngine] guard gate failed: {ex}")
            return not pid or pid == "quanta"
