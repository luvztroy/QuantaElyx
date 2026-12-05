import json
import time

from android_utils import run_on_ui_thread
from client_utils import get_last_fragment
from ui.bulletin import BulletinHelper
from ui.settings import Header, Text, Divider
from hook_utils import find_class

from core.qlog import d, i, e
from core.utils import getString
import store as settings
from quanta.pluginHelpers import lottieIntroItem


def cloudDone(plugin, op):
    from elyx import Runnable

    def done():
        try:
            plugin.cloudOpDone(op)
        except Exception as ex:
            e(f"[PluginEngine] cloud done error: {ex}")

    return Runnable(done)


class CloudHooks:
    def cloudIntroItem(self):
        try:
            ctx = self.fragmentCtx()
            if not ctx:
                return None
            row = lottieIntroItem(ctx, "utyan_saved_messages", "cloud_intro")
            if row is not None:
                row.skip_search = True
            return row
        except Exception as ex:
            e(f"[PluginEngine] cloud intro failed: {ex}")
            return None

    def cloudDateText(self, tsMs):
        if not tsMs or int(tsMs) <= 0:
            return getString("cloud_never", "Never")
        return time.strftime("%d %b %Y, %I:%M %p", time.localtime(int(tsMs) / 1000))

    def cloudBackupPage(self):
        import quanta.cloudBackup as cloud
        items = []
        intro = self.cloudIntroItem()
        if intro is not None:
            items.append(intro)
        info = self.centeredInfoItem(getString("cloud_info", "Back up plugin and client settings to your Telegram account. Restore them on any device."))
        if info is not None:
            items.append(info)
        if not cloud.configured():
            unavailable = self.centeredInfoItem(getString("cloud_not_configured", "Cloud backup is not available yet"))
            if unavailable is not None:
                items.append(unavailable)
            return items
        backend = cloud.backend()
        busyUpload = False
        busyRestore = False
        if backend:
            try:
                if backend.get("currentOp") is not None:
                    op = backend["currentOp"].invoke(None)
                    op = str(op) if op else ""
                    busyUpload = op in ("upload", "uploadClient")
                    busyRestore = op in ("download", "downloadClient")
                elif bool(backend["isBusy"].invoke(None)):
                    busyUpload = True
                    busyRestore = True
            except Exception as ex:
                e(f"[PluginEngine] cloud page busy status failed: {ex}")
                pass
            if not getattr(self, "cloudInfoFetched", False):
                self.cloudInfoFetched = True
                try:
                    backend["fetchInfo"].invoke(None, cloudDone(self, "info"))
                except Exception as ex:
                    e(f"[PluginEngine] cloud page fetch info failed: {ex}")
                    pass
            if backend.get("fetchClientInfo") is not None and not getattr(self, "cloudClientInfoFetched", False):
                self.cloudClientInfoFetched = True
                try:
                    backend["fetchClientInfo"].invoke(None, cloud.clientSlug(), cloudDone(self, "client_info"))
                except Exception as ex:
                    e(f"[PluginEngine] cloud page fetch client info failed: {ex}")
                    pass
        status = self.centeredInfoItem(self.backupStatusText(backend))
        if status is not None:
            items.append(status)
            try:
                self.cloudStatusView = status.item.view
            except Exception as ex:
                d(f"[PluginEngine] cloud page status view ref failed: {ex}")
                pass
        items.append(Divider())
        items.append(Header(text=getString("cloud_header", "Cloud")))
        uploadText = getString("cloud_uploading", "Backing up…") if busyUpload else getString("cloud_upload", "Back up now")
        items.append(Text(text=uploadText, on_click=lambda v: self.cloudUpload()))
        restoreText = getString("cloud_restoring", "Restoring…") if busyRestore else getString("cloud_restore", "Restore from cloud")
        items.append(Text(text=restoreText, on_click=lambda v: self.cloudRestore()))
        items.append(Text(text=getString("cloud_delete", "Delete cloud backup"), red=True, on_click=lambda v: self.cloudDelete()))
        items.append(Divider())
        items.append(Header(text=getString("export", "Export")))
        items.append(Text(text=getString("export_all_settings", "Export All Plugin Settings"), on_click=self.onExportSettings))
        items.append(Text(text=getString("export_all_plugins", "Export All Plugins"), on_click=self.exportAllPlugins))
        items.append(Divider())
        items.append(Header(text=getString("cloud_options", "Options")))
        cloudSwitches = (
            ("cloud_include_sensitive", getString("cloud_include_sensitive", "Include sensitive keys")),
            ("cloud_include_app_settings", getString("cloud_include_app_settings", "Include app settings")),
            ("cloud_auto_sync", getString("cloud_auto_sync", "Auto-sync on start")),
            ("cloud_auto_backup", getString("cloud_auto_backup", "Auto backup on start")),
        )
        for pos, (key, label) in enumerate(cloudSwitches):
            row = self.cloudSwitchRow(key, label, pos == len(cloudSwitches) - 1)
            if row is not None:
                items.append(row)
        return items

    def cloudSwitchRow(self, key, title, last):
        try:
            from android_utils import OnClickListener
            from org.telegram.ui.Cells import TextCheckCell
            from org.telegram.ui.Components import UItem
            from ui.settings import Custom
            ctx = self.fragmentCtx()
            cell = TextCheckCell(ctx)
            cell.setTextAndCheck(title, bool(settings.get(key, False)), not last)
            def onTap(v=None, _key=key, _cell=cell):
                try:
                    newVal = not bool(settings.get(_key, False))
                    settings.set(_key, newVal)
                    _cell.setChecked(newVal)
                    self.updateCloudStatusLine()
                except Exception as ex:
                    e(f"[PluginEngine] cloud switch failed: {ex}")
            cell.setOnClickListener(OnClickListener(onTap))
            item = UItem.asCustom(hash(f"cloud_switch_{key}") & 0x7FFFFFFF, cell)
            row = Custom(item=item, on_click=lambda v: None)
            row.key = key
            row.skip_search = True
            return row
        except Exception as ex:
            e(f"[PluginEngine] cloud switch failed: {ex}")
            return None

    def refreshCloudPage(self):
        try:
            run_on_ui_thread(self.updateCloudStatusLine)
        except Exception as ex:
            e(f"[PluginEngine] cloud refresh failed: {ex}")
            pass

    def updateCloudStatusLine(self):
        try:
            view = getattr(self, "cloudStatusView", None)
            if view is None:
                return
            import quanta.cloudBackup as cloud
            backend = cloud.backend()
            view.setText(self.backupStatusText(backend))
        except Exception as ex:
            d(f"[PluginEngine] cloud status line update failed: {ex}")
            pass

    def backupStatusText(self, backend):
        try:
            import quanta.cloudBackup as cloud
            localTs = -1
            remoteTs = -1
            clientLast = -1
            clientKnown = False
            if backend:
                try:
                    localTs = int(backend["localUpdatedAt"].invoke(None))
                    remoteTs = int(backend["cloudUpdatedAt"].invoke(None))
                except Exception as ex:
                    e(f"[PluginEngine] backup status timestamps failed: {ex}")
                    pass
                if backend.get("clientUpdatedAt") is not None:
                    try:
                        cRemote = int(backend["clientUpdatedAt"].invoke(None))
                        cLocal = int(backend["clientLocalUpdatedAt"].invoke(None, cloud.clientSlug()))
                        clientKnown = bool(backend["clientInfoKnown"].invoke(None))
                        clientLast = cRemote if cRemote > 0 else cLocal
                    except Exception as ex:
                        e(f"[PluginEngine] backup status client timestamps failed: {ex}")
                        pass
            lastTs = remoteTs if remoteTs > 0 else localTs
            combined = max(lastTs, clientLast)
            if combined > 0:
                return getString("cloud_last_backup", "Last back up at {time}").format(time=self.cloudDateText(combined))
            if remoteTs < 0 and not clientKnown:
                return getString("cloud_checking", "Checking…")
            return getString("cloud_no_backup", "No cloud backup found")
        except Exception:
            return getString("cloud_checking", "Checking…")

    def clientOpsReady(self, backend):
        try:
            return backend is not None and backend.get("uploadClient") is not None
        except Exception:
            return False

    def clientUploadWanted(self, backend):
        return bool(self.gated("cloud_include_app_settings", False)) and self.clientOpsReady(backend)

    def startClientUpload(self, op):
        try:
            import quanta.cloudBackup as cloud
            backend = cloud.backend()
            if not self.clientUploadWanted(backend):
                return False
            payload = cloud.gatherClientSettings(bool(self.gated("cloud_include_sensitive", False)))
            if payload is None:
                return False
            payloadHash = self.payloadHash(payload)
            if payloadHash is not None and payloadHash == settings.get("cloud_last_client_hash", None):
                i(f"[PluginEngine] client upload skipped: no changes ({cloud.clientSlug()})")
                return False
            self.pendingClientHash = payloadHash
            payloadJson = json.dumps(payload)
            i(f"[PluginEngine] client upload started: {cloud.clientSlug()} {len(payloadJson)} bytes")
            backend["uploadClient"].invoke(None, cloud.clientSlug(), payloadJson, cloudDone(self, op))
            return True
        except Exception as ex:
            e(f"[PluginEngine] client upload start failed: {ex}")
            return False

    def startClientDownload(self, op):
        try:
            import quanta.cloudBackup as cloud
            backend = cloud.backend()
            if not bool(self.gated("cloud_include_app_settings", False)):
                return False
            if not self.clientOpsReady(backend):
                return False
            backend["downloadClient"].invoke(None, cloud.clientSlug(), cloudDone(self, op))
            return True
        except Exception as ex:
            e(f"[PluginEngine] client download start failed: {ex}")
            return False

    def startClientDelete(self, op):
        try:
            import quanta.cloudBackup as cloud
            backend = cloud.backend()
            if not self.clientOpsReady(backend):
                return False
            backend["deleteClientBackup"].invoke(None, cloud.clientSlug(), cloudDone(self, op))
            return True
        except Exception as ex:
            e(f"[PluginEngine] client delete start failed: {ex}")
            return False

    def maybeClientAutoSync(self):
        try:
            if not self.gated("cloud_auto_sync", False):
                self.maybeCloudAutoBackup()
                return
            import quanta.cloudBackup as cloud
            if not cloud.configured():
                return
            backend = cloud.backend()
            if not backend or not self.clientOpsReady(backend):
                self.maybeCloudAutoBackup()
                return
            backend["fetchClientInfo"].invoke(None, cloud.clientSlug(), cloudDone(self, "client_autosync"))
        except Exception as ex:
            e(f"[PluginEngine] client auto-sync failed: {ex}")

    def cloudLog(self, op, ok, detail=""):
        try:
            msg = f"[PluginEngine] cloud {op}: {'ok' if ok else 'failed'}"
            if detail:
                msg += f" ({detail})"
            if ok:
                i(msg)
            else:
                e(msg)
        except Exception:
            pass

    def payloadHash(self, payloadDict):
        try:
            import hashlib as hashlibMod
            raw = json.dumps(payloadDict, sort_keys=True).encode("utf-8")
            return hashlibMod.sha256(raw).hexdigest()
        except Exception:
            return None

    def pluginPayloadForHash(self, payloadDict):
        try:
            import copy as copyMod
            data = copyMod.deepcopy(payloadDict)
            quantaSettings = data.get("plugins", {}).get("quanta", {}).get("settings", {})
            quantaSettings.pop("cloud_last_plugin_hash", None)
            quantaSettings.pop("cloud_last_client_hash", None)
            return data
        except Exception:
            return payloadDict

    def storeHash(self, key, value):
        try:
            if value:
                settings.set(key, value)
        except Exception as ex:
            e(f"[PluginEngine] store hash setting failed: {ex}")
            pass

    def cloudInt(self, backend, key, arg=None):
        try:
            m = backend.get(key)
            if m is None:
                return None
            return int(m.invoke(None, arg)) if arg is not None else int(m.invoke(None))
        except Exception:
            return None

    def fireCloudRipple(self):
        try:
            fragment = get_last_fragment()
            if not fragment:
                return
            activity = fragment.getParentActivity()
            if not activity:
                return
            self.fireRipple(activity.getWindow().getDecorView())
        except Exception as ex:
            d(f"[PluginEngine] cloud ripple failed: {ex}")
            pass

    def cloudErrorText(self, error):
        if error == "BOT_NOT_FOUND":
            return getString("cloud_bot_missing", "Cloud bot not found")
        return getString("cloud_failed", "Cloud backup failed")

    def cloudConfirm(self, title, message, actionText, onConfirm):
        try:
            fragment = get_last_fragment()
            if not fragment:
                return
            context = fragment.getParentActivity()
            if not context:
                return
            from org.telegram.ui.ActionBar import AlertDialog
            from elyx import gen
            builder = AlertDialog.Builder(context)
            builder.setTitle(title)
            builder.setMessage(message)
            OnButtonClick = gen(find_class("org.telegram.ui.ActionBar.AlertDialog$OnButtonClickListener"), "onClick")
            builder.setPositiveButton(actionText, OnButtonClick(lambda dialog, which: onConfirm()))
            builder.setNegativeButton(getString("cancel", "Cancel"), None)
            dialog = builder.create()
            try:
                fragment.showDialog(dialog)
            except Exception:
                dialog.show()
        except Exception as ex:
            e(f"[PluginEngine] cloud confirm failed: {ex}")

    def cloudUpload(self):
        import quanta.cloudBackup as cloud
        backend = cloud.backend()
        if backend is None or not cloud.configured():
            BulletinHelper.show_error(getString("cloud_not_configured", "Cloud backup is not available yet"))
            return
        try:
            if bool(backend["isBusy"].invoke(None)):
                return
            payloadDict = cloud.gatherSettings(bool(self.gated("cloud_include_sensitive", False)))
            payloadHash = self.payloadHash(self.pluginPayloadForHash(payloadDict))
            if payloadHash is not None and payloadHash == settings.get("cloud_last_plugin_hash", None):
                if self.startClientUpload("client_upload"):
                    self.refreshCloudPage()
                    return
                BulletinHelper.show_info(getString("already_uptodate", "Already up to date"))
                return
            self.pendingPluginHash = payloadHash
            payload = json.dumps(payloadDict)
            i(f"[PluginEngine] cloud upload started: plugin {len(payload)} bytes")
            backend["upload"].invoke(None, payload, cloudDone(self, "upload"))
            self.refreshCloudPage()
        except Exception as ex:
            e(f"[PluginEngine] cloud upload failed: {ex}")
            BulletinHelper.show_error(getString("cloud_failed", "Cloud backup failed"))

    def cloudRestore(self):
        import quanta.cloudBackup as cloud
        backend = cloud.backend()
        if backend is None or not cloud.configured():
            BulletinHelper.show_error(getString("cloud_not_configured", "Cloud backup is not available yet"))
            return
        try:
            if bool(backend["isBusy"].invoke(None)):
                return
        except Exception:
            return

        def startRestore():
            try:
                i("[PluginEngine] cloud restore started")
                backend["download"].invoke(None, cloudDone(self, "restore"))
                self.refreshCloudPage()
            except Exception as ex:
                e(f"[PluginEngine] cloud restore failed: {ex}")
                BulletinHelper.show_error(getString("cloud_failed", "Cloud backup failed"))

        self.cloudConfirm(getString("cloud_restore", "Restore from cloud"), getString("cloud_restore_confirm", "Replace this device's settings with the cloud backup?"), getString("cloud_restore_action", "Restore"), startRestore)

    def cloudDelete(self):
        import quanta.cloudBackup as cloud
        backend = cloud.backend()
        if backend is None or not cloud.configured():
            BulletinHelper.show_error(getString("cloud_not_configured", "Cloud backup is not available yet"))
            return
        try:
            if bool(backend["isBusy"].invoke(None)):
                return
        except Exception:
            return

        def startDelete():
            try:
                i("[PluginEngine] cloud delete started")
                backend["deleteBackup"].invoke(None, cloudDone(self, "delete"))
            except Exception as ex:
                e(f"[PluginEngine] cloud delete failed: {ex}")
                BulletinHelper.show_error(getString("cloud_failed", "Cloud backup failed"))

        self.cloudConfirm(getString("cloud_delete", "Delete cloud backup"), getString("cloud_delete_confirm", "Delete the settings backup from your Telegram account?"), getString("cloud_delete_action", "Delete"), startDelete)

    def cloudRestartAuto(self):
        try:
            BulletinHelper.show_info(getString("cloud_restarting", "Your client will restart now!"))
        except Exception as ex:
            d(f"[PluginEngine] cloud restart bulletin failed: {ex}")
            pass
        try:
            from android.os import Handler, Looper
            from elyx import Runnable
            def doRestart():
                try:
                    from widgets.bottomSheet import getRestartApp
                    getRestartApp()(get_last_fragment())
                except Exception as ex:
                    e(f"[PluginEngine] cloud restart failed: {ex}")
            Handler(Looper.getMainLooper()).postDelayed(Runnable(doRestart), 1500)
        except Exception as ex:
            e(f"[PluginEngine] cloud restart schedule failed: {ex}")

    def cloudOpDone(self, op):
        import quanta.cloudBackup as cloud
        backend = cloud.backend()
        if backend is None:
            return
        try:
            if op.startswith("client_"):
                ok = bool(backend["clientLastOk"].invoke(None))
                error = backend["clientLastError"].invoke(None)
            else:
                ok = bool(backend["lastOk"].invoke(None))
                error = backend["lastError"].invoke(None)
            error = str(error) if error else None
        except Exception:
            ok, error = False, None
        if error and op not in ("info", "auto", "autosync", "autoapply", "client_info", "client_auto", "client_autosync", "client_autoapply"):
            e(f"[PluginEngine] cloud {op} error: {error}")
        if op == "info":
            run_on_ui_thread(self.updateCloudStatusLine)
            self.cloudLog("info", True, f"remote={self.cloudInt(backend, 'cloudUpdatedAt')} local={self.cloudInt(backend, 'localUpdatedAt')} chunks={self.cloudInt(backend, 'cloudChunks')}")
            return
        if op == "client_info":
            run_on_ui_thread(self.updateCloudStatusLine)
            self.cloudLog("client_info", True, f"{cloud.clientSlug()} remote={self.cloudInt(backend, 'clientUpdatedAt')} local={self.cloudInt(backend, 'clientLocalUpdatedAt', cloud.clientSlug())} chunks={self.cloudInt(backend, 'clientChunks')}")
            return
        if op == "auto":
            if ok:
                self.storeHash("cloud_last_plugin_hash", getattr(self, "pendingPluginHash", None))
            if not ok:
                self.cloudLog("auto", False, error)
            elif self.startClientUpload("client_auto"):
                self.cloudLog("auto", True, f"plugin {self.cloudInt(backend, 'cloudChunks')} chunks; client auto upload starting")
            else:
                self.cloudLog("auto", True, f"plugin {self.cloudInt(backend, 'cloudChunks')} chunks")
            return
        if op == "client_auto":
            if ok:
                self.storeHash("cloud_last_client_hash", getattr(self, "pendingClientHash", None))
                self.cloudLog("client_auto", True, f"{cloud.clientSlug()} {self.cloudInt(backend, 'clientChunks')} chunks")
            else:
                self.cloudLog("client_auto", False, error)
            return
        if op == "autosync":
            newer = False
            if ok:
                try:
                    cloudTs = int(backend["cloudUpdatedAt"].invoke(None))
                    localTs = int(backend["localUpdatedAt"].invoke(None))
                    appliedTs = int(settings.get("cloud_last_applied", 0))
                    newer = cloudTs > max(localTs, appliedTs)
                except Exception:
                    newer = False
            self.cloudLog("autosync", ok, f"newer={newer}")
            if newer:
                try:
                    backend["download"].invoke(None, cloudDone(self, "autoapply"))
                    return
                except Exception as ex:
                    e(f"[PluginEngine] cloud auto-sync download failed: {ex}")
            self.maybeClientAutoSync()
            return
        if op == "autoapply":
            if ok:
                try:
                    payload = backend["lastPayload"].invoke(None)
                    cloud.applyPayload(str(payload))
                    self.storeHash("cloud_last_plugin_hash", self.payloadHash(self.pluginPayloadForHash(json.loads(str(payload)))))
                    settings.set("cloud_last_applied", int(backend["cloudUpdatedAt"].invoke(None)))
                    BulletinHelper.show_success(getString("cloud_restored", "Settings restored"))
                    self.cloudLog("autoapply", True, "plugin applied")
                except Exception as ex:
                    self.cloudLog("autoapply", False, str(ex))
            else:
                self.cloudLog("autoapply", False, error)
            self.maybeClientAutoSync()
            return
        if op == "client_autosync":
            newer = False
            if ok and bool(self.gated("cloud_include_app_settings", False)):
                try:
                    cloudTs = int(backend["clientUpdatedAt"].invoke(None))
                    localTs = int(backend["clientLocalUpdatedAt"].invoke(None, cloud.clientSlug()))
                    appliedTs = int(settings.get("cloud_client_last_applied", 0))
                    newer = cloudTs > max(localTs, appliedTs)
                except Exception:
                    newer = False
            self.cloudLog("client_autosync", ok, f"newer={newer}")
            if newer:
                try:
                    backend["downloadClient"].invoke(None, cloud.clientSlug(), cloudDone(self, "client_autoapply"))
                    return
                except Exception as ex:
                    e(f"[PluginEngine] client auto-sync download failed: {ex}")
            self.maybeCloudAutoBackup()
            return
        if op == "client_autoapply":
            if ok:
                try:
                    payload = backend["clientLastPayload"].invoke(None)
                    cloud.applyClientSettings(str(payload))
                    self.storeHash("cloud_last_client_hash", self.payloadHash(json.loads(str(payload))))
                    settings.set("cloud_client_last_applied", int(backend["clientUpdatedAt"].invoke(None)))
                    self.cloudLog("client_autoapply", True, f"{cloud.clientSlug()} applied")
                except Exception as ex:
                    self.cloudLog("client_autoapply", False, str(ex))
            else:
                self.cloudLog("client_autoapply", False, error)
            self.maybeCloudAutoBackup()
            return
        if op == "restore":
            pluginApplied = False
            applyFailed = False
            applyError = None
            if ok:
                try:
                    payload = backend["lastPayload"].invoke(None)
                    pluginApplied = cloud.applyPayload(str(payload)) > 0
                    self.storeHash("cloud_last_plugin_hash", self.payloadHash(self.pluginPayloadForHash(json.loads(str(payload)))))
                    try:
                        settings.set("cloud_last_applied", int(backend["cloudUpdatedAt"].invoke(None)))
                    except Exception as ex:
                        e(f"[PluginEngine] cloud last applied setting failed: {ex}")
                        pass
                except Exception as ex:
                    applyFailed = True
                    applyError = str(ex)
                    e(f"[PluginEngine] cloud restore apply failed: {ex}")
            self.restorePluginApplied = pluginApplied
            if self.startClientDownload("client_restore"):
                self.cloudLog("restore", True, "plugin applied; client restore starting" if pluginApplied else "client restore starting")
                self.refreshCloudPage()
                return
            if pluginApplied:
                self.cloudLog("restore", True, "plugin applied")
            elif error == "NO_BACKUP":
                self.cloudLog("restore", True, "no plugin backup")
            elif applyFailed:
                self.cloudLog("restore", False, applyError)
            elif ok:
                self.cloudLog("restore", True, "already up to date")
            else:
                self.cloudLog("restore", False, error)
            self.refreshCloudPage()
            if pluginApplied:
                self.fireCloudRipple()
                BulletinHelper.show_success(getString("cloud_restored", "Settings restored"))
                run_on_ui_thread(self.cloudRestartAuto)
            elif error == "NO_BACKUP":
                BulletinHelper.show_info(getString("cloud_no_backup", "No cloud backup found"))
            elif applyFailed or not ok:
                BulletinHelper.show_error(self.cloudErrorText(applyError or error))
            elif ok:
                BulletinHelper.show_info(getString("already_uptodate", "Already up to date"))
            return
        if op == "client_restore":
            clientApplied = False
            applyFailed = False
            applyError = None
            if ok:
                try:
                    payload = backend["clientLastPayload"].invoke(None)
                    clientApplied = cloud.applyClientSettings(str(payload)) > 0
                    self.storeHash("cloud_last_client_hash", self.payloadHash(json.loads(str(payload))))
                    try:
                        settings.set("cloud_client_last_applied", int(backend["clientUpdatedAt"].invoke(None)))
                    except Exception as ex:
                        e(f"[PluginEngine] cloud client last applied setting failed: {ex}")
                        pass
                except Exception as ex:
                    applyFailed = True
                    applyError = str(ex)
                    e(f"[PluginEngine] client restore apply failed: {ex}")
            if clientApplied or getattr(self, "restorePluginApplied", False):
                self.cloudLog("client_restore", True, f"plugin applied={getattr(self, 'restorePluginApplied', False)} client applied={clientApplied}")
            elif error == "NO_BACKUP":
                self.cloudLog("client_restore", True, "no client backup")
            elif applyFailed:
                self.cloudLog("client_restore", False, applyError)
            elif ok:
                self.cloudLog("client_restore", True, "already up to date")
            else:
                self.cloudLog("client_restore", False, error)
            self.refreshCloudPage()
            if getattr(self, "restorePluginApplied", False) or clientApplied:
                self.fireCloudRipple()
                BulletinHelper.show_success(getString("cloud_restored", "Settings restored"))
                run_on_ui_thread(self.cloudRestartAuto)
            elif error == "NO_BACKUP":
                BulletinHelper.show_info(getString("cloud_no_backup", "No cloud backup found"))
            elif applyFailed or not ok:
                BulletinHelper.show_error(self.cloudErrorText(applyError or error))
            elif ok:
                BulletinHelper.show_info(getString("already_uptodate", "Already up to date"))
            return
        self.refreshCloudPage()
        if op == "upload":
            if ok:
                self.storeHash("cloud_last_plugin_hash", getattr(self, "pendingPluginHash", None))
            if ok and self.startClientUpload("client_upload"):
                self.cloudLog("upload", True, f"plugin {self.cloudInt(backend, 'cloudChunks')} chunks; client upload starting")
                return
            self.cloudLog("upload", ok, f"plugin {self.cloudInt(backend, 'cloudChunks')} chunks" if ok else error)
            if ok:
                self.fireCloudRipple()
                BulletinHelper.show_success(getString("cloud_uploaded", "Settings backed up"))
            else:
                BulletinHelper.show_error(self.cloudErrorText(error))
        elif op == "client_upload":
            if ok:
                self.storeHash("cloud_last_client_hash", getattr(self, "pendingClientHash", None))
            self.cloudLog("client_upload", ok, f"{cloud.clientSlug()} {self.cloudInt(backend, 'clientChunks')} chunks" if ok else error)
            if ok:
                self.fireCloudRipple()
                BulletinHelper.show_success(getString("cloud_uploaded", "Settings backed up"))
            else:
                BulletinHelper.show_error(self.cloudErrorText(error))
        elif op == "delete":
            self.deletePluginDeleted = ok
            if (ok or error == "NO_BACKUP") and self.startClientDelete("client_delete"):
                self.cloudLog("delete", True, "plugin deleted; client delete starting" if ok else "no plugin backup; client delete starting")
                return
            if ok:
                self.cloudLog("delete", True, "plugin deleted")
            elif error == "NO_BACKUP":
                self.cloudLog("delete", True, "no plugin backup")
            else:
                self.cloudLog("delete", False, error)
            if ok:
                BulletinHelper.show_success(getString("cloud_deleted", "Cloud backup deleted"))
            elif error == "NO_BACKUP":
                BulletinHelper.show_info(getString("cloud_no_backup", "No cloud backup found"))
            else:
                BulletinHelper.show_error(self.cloudErrorText(error))
        elif op == "client_delete":
            if ok:
                self.cloudLog("client_delete", True, f"{cloud.clientSlug()} deleted")
            elif error == "NO_BACKUP":
                self.cloudLog("client_delete", True, "no client backup")
            else:
                self.cloudLog("client_delete", False, error)
            if ok or (error == "NO_BACKUP" and getattr(self, "deletePluginDeleted", False)):
                BulletinHelper.show_success(getString("cloud_deleted", "Cloud backup deleted"))
            elif error == "NO_BACKUP":
                BulletinHelper.show_info(getString("cloud_no_backup", "No cloud backup found"))
            else:
                BulletinHelper.show_error(self.cloudErrorText(error))

    def maybeCloudAutoSync(self):
        try:
            if not self.gated("cloud_auto_sync", False):
                self.maybeCloudAutoBackup()
                return
            import quanta.cloudBackup as cloud
            if not cloud.configured():
                return
            backend = cloud.backend()
            if not backend:
                return
            backend["fetchInfo"].invoke(None, cloudDone(self, "autosync"))
        except Exception as ex:
            e(f"[PluginEngine] cloud auto-sync failed: {ex}")

    def maybeCloudAutoBackup(self):
        try:
            if not self.gated("cloud_auto_backup", False):
                return
            import quanta.cloudBackup as cloud
            if not cloud.configured():
                return
            backend = cloud.backend()
            if not backend:
                return
            if bool(backend["isBusy"].invoke(None)):
                return
            payloadDict = cloud.gatherSettings(bool(self.gated("cloud_include_sensitive", False)))
            payloadHash = self.payloadHash(self.pluginPayloadForHash(payloadDict))
            if payloadHash is None or payloadHash != settings.get("cloud_last_plugin_hash", None):
                self.pendingPluginHash = payloadHash
                payload = json.dumps(payloadDict)
                i(f"[PluginEngine] cloud auto backup started: plugin {len(payload)} bytes")
                backend["upload"].invoke(None, payload, cloudDone(self, "auto"))
            elif not self.startClientUpload("client_auto"):
                i("[PluginEngine] cloud auto backup skipped: no changes")
        except Exception as ex:
            e(f"[PluginEngine] cloud auto backup failed: {ex}")
