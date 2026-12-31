from core import const
from core.javaClient import call, javaCall
from core.qlog import e, i


class ClientFileIntentApis:
    def syncFileHooks(self, reason=""):
        desired = {}
        if not self.clientDisabled("backupImport"):
            desired.update({
                "backup": "showBackupImportSheet",
                "quanta": "showBackupImportSheet",
                "plugins": "showPluginsImportSheet",
            })
        if not self.clientDisabled("qdex"):
            desired["qdex"] = "showQdexSheet"
        current = getattr(self, "clientFileHooks", None)
        if current is None:
            current = self.clientFileHooks = {}
        for ext in list(current):
            if ext not in desired:
                self.unregisterFileHook(ext, reason)
        missing = [ext for ext in desired if ext not in current]
        if not missing:
            return
        registered = []
        try:
            from file_utils import FilesController
            for ext in missing:
                sheet = desired[ext]
                generation = const.lifecycleGeneration

                def onClick(args, ext=ext, sheet=sheet,
                            generation=generation):
                    self.onClientFileClick(ext, sheet, args, generation)

                secret = FilesController.register(FilesController.FileInfo(
                    ext=ext, on_click=onClick))
                if not secret:
                    raise RuntimeError("client returned no file hook secret")
                current[ext] = secret
                registered.append(ext)
                i(f"[client-api] file hook registered ext={ext} reason={reason}")
        except Exception as ex:
            e(f"[client-api] file hook register failed exts={missing} "
              f"reason={reason}: {ex}")
            for ext in registered:
                self.unregisterFileHook(ext, "register rollback")

    def unregisterFileHook(self, ext, reason=""):
        current = getattr(self, "clientFileHooks", {}) or {}
        secret = current.get(ext)
        if not secret:
            return
        try:
            from file_utils import FilesController
            FilesController.unregister(ext, secret)
        except Exception as ex:
            e(f"[client-api] file hook remove failed ext={ext} "
              f"reason={reason}: {ex}")
            return
        current.pop(ext, None)
        i(f"[client-api] file hook removed ext={ext} reason={reason}")
        if ext in ("qdex", "plugins", "quanta") and not getattr(
                self, "closed", False):
            self.javaHookRegister("registerDocumentIcons")

    def unregisterFileHooks(self, reason=""):
        for ext in list(getattr(self, "clientFileHooks", {}) or {}):
            self.unregisterFileHook(ext, reason)

    def onClientFileClick(self, ext, sheet, args, generation):
        i(f"[client-api] file tap ext={ext} place={getattr(args, 'place', '')}")
        if getattr(self, "closed", False) or not const.lifecycleCurrent(
                generation):
            e(f"[client-api] file tap rejected stale ext={ext}")
            raise RuntimeError("Quanta lifecycle stale")
        try:
            if ext == "qdex":
                path = str(args.file.getAbsolutePath())
                from core.sheets import showQdexSheet
                showQdexSheet(path)
            else:
                cls = self.dexClass("extras.dex", "com.quanta.others.QuantaBackup")
                if cls is None:
                    raise RuntimeError("extras dex not ready")
                call(cls, sheet, ("java.lang.Object",), args.message)
            i(f"[client-api] file sheet shown ext={ext}")
        except Exception as ex:
            e(f"[client-api] file tap failed ext={ext}: {ex}")
            raise

    def syncIntentHooks(self, reason=""):
        desired = not self.clientDisabled("deeplink")
        handles = getattr(self, "clientIntentHandles", None)
        if not isinstance(handles, dict):
            handles = self.clientIntentHandles = {}
        if not desired:
            self.unregisterIntentHooks(reason)
            return
        missing = [authority for authority in ("quanta", "restart", "log",
                                     "telegramid") if authority not in handles]
        if not missing:
            return
        registered = []
        try:
            from intents import IntentsManager
            generation = const.lifecycleGeneration
            for authority in missing:
                def onIntent(intent=None, authority=authority, generation=generation,
                             **kwargs):
                    return self.onClientIntent(intent, authority, generation)

                handle = self.addIntentHook(IntentsManager, onIntent, authority)
                if handle is None:
                    raise RuntimeError("client returned no intent handle")
                handles[authority] = handle
                registered.append(authority)
                i(f"[client-api] intent hook registered authority={authority} "
                  f"reason={reason}")
        except Exception as ex:
            e(f"[client-api] intent hook register failed reason={reason}: {ex}")
            for authority in registered:
                self.unregisterIntentHook(authority, "register rollback")

    def addIntentHook(self, manager, callback, authority):
        infoType = getattr(manager, "HandlerInfo", None)
        if infoType is not None:
            info = infoType(callback=callback, scheme="tg", host=authority,
                            priority=-10000)
            return manager.new_global_before_handler(info)
        return manager.new_global_before_handler(
            callback, scheme="tg", host=authority, priority=-10000)

    def unregisterIntentHook(self, authority, reason=""):
        handles = getattr(self, "clientIntentHandles", {}) or {}
        handle = handles.get(authority)
        if handle is None:
            return
        try:
            handle.unhandle()
        except Exception as ex:
            e(f"[client-api] intent hook remove failed authority={authority} "
              f"reason={reason}: {ex}")
            return
        handles.pop(authority, None)
        i(f"[client-api] intent hook removed authority={authority} reason={reason}")

    def unregisterIntentHooks(self, reason=""):
        for authority in list(getattr(self, "clientIntentHandles", {}) or {}):
            self.unregisterIntentHook(authority, reason)

    def onClientIntent(self, intent, authority, generation):
        if getattr(self, "closed", False) or not const.lifecycleCurrent(
                generation):
            e(f"[client-api] intent rejected stale authority={authority}")
            return False
        try:
            data = intent.getData() if intent is not None else None
            url = str(data.toString()) if data is not None else ""
            handled = bool(javaCall(
                "com.quanta.core.QuantaTelegram$Deeplink", "handle",
                ("java.lang.String",), url))
            i(f"[client-api] intent authority={authority} handled={handled}")
            return handled
        except Exception as ex:
            e(f"[client-api] intent failed authority={authority}: {ex}")
            return False
