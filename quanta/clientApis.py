from core import const
from core.javaClient import call
from core.qlog import e, i, w

confirmKeys = (
    "confirm_stickers", "confirm_commands", "confirm_round_video",
    "confirm_video_file", "confirm_photo", "confirm_document",
    "confirm_gif", "confirm_voice",
)
hookResultTypes = None


def resultTypes():
    global hookResultTypes
    if hookResultTypes is None:
        from base_plugin import HookResult, HookStrategy
        hookResultTypes = (HookResult, HookStrategy)
    return hookResultTypes


class ClientApis:
    def clientDisabled(self, name):
        return self.gated("hook_disabled_" + name, False)

    def syncClientApis(self, reason=""):
        self.clientApiGeneration = const.lifecycleGeneration
        self.clientConfirmEnabled = (
            not self.clientDisabled("sendConfirm")
            and any(self.gated(key, False) for key in confirmKeys))
        self.clientGifSpoilerEnabled = (
            not self.clientDisabled("gifSpoilerParams")
            and self.gated("enable_gif_spoiler", False))
        self.clientTypingEnabled = (
            not self.clientDisabled("typing")
            and self.gated("typing_instead_sticker", False))
        self.syncSendHook(reason)
        self.syncTypingHook(reason)
        self.syncFileHooks(reason)
        self.syncIntentHooks(reason)

    def registerClientApis(self):
        i("[client-api] register start")
        self.syncClientApis("load")
        i("[client-api] register done send="
          + str(bool(getattr(self, "clientSendRegistered", False)))
          + " typing=" + str(bool(getattr(self, "clientTypingRegistered", False)))
          + " files=" + str(len(getattr(self, "clientFileHooks", {}) or {}))
          + " intents=" + str(len(getattr(self, "clientIntentHandles", []) or [])))

    def teardownClientApis(self):
        self.clientConfirmEnabled = False
        self.clientGifSpoilerEnabled = False
        self.clientTypingEnabled = False
        self.syncSendHook("teardown", False)
        self.syncTypingHook("teardown", False)
        self.unregisterFileHooks("teardown")
        self.unregisterIntentHooks("teardown")
        i("[client-api] teardown done")

    def syncSendHook(self, reason="", desired=None):
        if desired is None:
            desired = bool(getattr(self, "clientConfirmEnabled", False)
                           or getattr(self, "clientGifSpoilerEnabled", False))
        registered = bool(getattr(self, "clientSendRegistered", False))
        if desired == registered:
            return
        try:
            if desired:
                self.add_on_send_message_hook(priority=10000)
                self.clientSendRegistered = True
                i(f"[client-api] send hook registered reason={reason}")
            else:
                self.remove_hook("send_message_hook")
                self.clientSendRegistered = False
                i(f"[client-api] send hook removed reason={reason}")
        except Exception as ex:
            self.clientSendRegistered = False if desired else registered
            e(f"[client-api] send hook {'register' if desired else 'remove'} "
              f"failed reason={reason}: {ex}")

    def syncTypingHook(self, reason="", desired=None):
        if desired is None:
            desired = bool(getattr(self, "clientTypingEnabled", False))
        registered = bool(getattr(self, "clientTypingRegistered", False))
        if desired == registered:
            return
        try:
            if desired:
                self.add_hook("TLMethod_messages_setTyping",
                              match_substring=False, priority=10000)
                self.clientTypingRegistered = True
                i(f"[client-api] typing hook registered reason={reason}")
            else:
                self.remove_hook("TLMethod_messages_setTyping")
                self.clientTypingRegistered = False
                i(f"[client-api] typing hook removed reason={reason}")
        except Exception as ex:
            self.clientTypingRegistered = False if desired else registered
            e(f"[client-api] typing hook {'register' if desired else 'remove'} "
              f"failed reason={reason}: {ex}")

    def clientCurrent(self):
        return (not getattr(self, "closed", False)
                and const.lifecycleCurrent(
                    getattr(self, "clientApiGeneration", -1)))

    def confirmationClass(self):
        return self.dexClass(
            "chat-features.dex", "com.quanta.chats.confirmation.QuantaConfirmation")

    def on_send_message_hook(self, account, params):
        HookResult = None
        try:
            HookResult, HookStrategy = resultTypes()
            if not self.clientCurrent() or params is None:
                return HookResult()
            cls = self.confirmationClass()
            if cls is not None and bool(call(cls, "isResending", ())):
                i("[client-api] send confirm resend bypass account="
                  + str(account))
                return HookResult()
            if getattr(self, "clientGifSpoilerEnabled", False):
                cls = self.dexClass(
                    "menu.dex", "com.quanta.chats.gif.QuantaGifActions")
                if cls is None:
                    if not getattr(self, "clientGifDexWarned", False):
                        self.clientGifDexWarned = True
                        w("[client-api] gif spoiler skipped: menu dex "
                          "not ready")
                elif bool(call(cls, "applySpoilerToParams",
                               ("java.lang.Object",), params)):
                    i("[client-api] gif spoiler applied account="
                      + str(account))
            if getattr(self, "clientConfirmEnabled", False):
                cls = self.confirmationClass()
                if cls is None:
                    if not getattr(self, "clientConfirmDexWarned", False):
                        self.clientConfirmDexWarned = True
                        w("[client-api] send confirm skipped: "
                          "chat-features dex not ready, send allowed "
                          "account=" + str(account))
                    return HookResult()
                veto = bool(call(
                    cls, "onBeforeSendMessageClient",
                    ("int", "java.lang.Object"), int(account), params))
                if veto:
                    i("[client-api] send confirm veto account=" + str(account))
                    return HookResult(strategy=HookStrategy.CANCEL)
            return HookResult()
        except Exception as ex:
            e(f"[client-api] send hook failed account={account}: {ex}")
            return HookResult() if HookResult is not None else None

    def pre_request_hook(self, request_name, account, request):
        HookResult = None
        try:
            HookResult, HookStrategy = resultTypes()
            if (not self.clientCurrent()
                    or not getattr(self, "clientTypingEnabled", False)
                    or str(request_name) != "TLMethod_messages_setTyping"
                    or request is None):
                return HookResult()
            action = request.action
            if action is None or not str(
                    action.getClass().getName()).endswith(
                        "TLGen_SendMessageAction_sendMessageChooseStickerAction"):
                return HookResult()
            from org.telegram.tlgen import TLGen_SendMessageAction_sendMessageTypingAction
            request.action = TLGen_SendMessageAction_sendMessageTypingAction()
            i("[client-api] typing instead of sticker applied account="
              + str(account))
            return HookResult(strategy=HookStrategy.MODIFY, request=request)
        except Exception as ex:
            e(f"[client-api] typing hook failed account={account}: {ex}")
            return HookResult() if HookResult is not None else None

