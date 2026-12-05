from java import jclass
from ui.alert import AlertDialogBuilder
from android_utils import run_on_ui_thread
from core.qlog import i, e
from core.utils import getString
from tweaks.hooksChats import PreviewSendButtonHook
from tweaks.hooksMessages import RecordStopConfirmationHook, ForwardConfirmationHook


class UnifiedChatActivityCreateViewHook:
    def __init__(self, plugin, bookmarkHook, joinHook, gotoHook):
        self.bookmarkHook = bookmarkHook
        self.joinHook = joinHook
        self.gotoHook = gotoHook

    def after_hooked_method(self, param):
        try:
            self.bookmarkHook.after_hooked_method(param)
        except Exception as ex:
            e(f"[hook_setup] unified createView bookmark failed: {ex}")
        try:
            self.joinHook.after_hooked_method(param)
        except Exception as ex:
            e(f"[hook_setup] unified createView join failed: {ex}")
        try:
            self.gotoHook.after_hooked_method(param)
        except Exception as ex:
            e(f"[hook_setup] unified createView goto failed: {ex}")


class ConfirmHooks:
    def hookRecordConfirm(self):
        try:
            if self._hookGuard("hook_record_stop_confirm_ref"):
                return
            self.hookByName("org.telegram.messenger.MediaController", "stopRecording", RecordStopConfirmationHook(self), "hook_record_stop_confirm_ref", argCount=5)
        except BaseException as ex:
            e(f"[hook_setup] HookSetup.hookRecordConfirm failed: {ex}")
            pass

    def hookUnifiedSendMessage(self):
        try:
            if self._hookGuard("unifiedSendMessageRef"):
                return True
            from tweaks.hooksMessages import UnifiedSendMessageHook
            return self.hookByName("org.telegram.messenger.SendMessagesHelper", "sendMessage", UnifiedSendMessageHook(self), "unifiedSendMessageRef", argCount=1)
        except Exception as ex:
            e(f"[hook_setup] hookUnifiedSendMessage failed: {ex}")
            return False

    def setupConfirmHooks(self):
        try:
            self.hookUnifiedSendMessage()
        except Exception as ex:
            e(f"[hook_setup] HookSetup.setupConfirmHooks: hook install failed: {ex}")
            pass

    def hookForwardConfirm(self):
        try:
            if self._hookGuard("hook_forward_confirmation_ref"):
                return
            chatCls = self.resolveClass("org.telegram.ui.ChatActivity")
            method = self.findMethodByCount(chatCls.getClass(), "forwardMessages", 6)
            if method is None:
                return
            self.hook_forward_confirmation_ref = self.trackHook(self.hook_method(method, ForwardConfirmationHook(self, method)))
        except Exception as ex:
            e(f"[hook_setup] HookSetup.hookForwardConfirm: hook install failed: {ex}")
            pass

    def hookUnifiedChatActivityCreateView(self):
        try:
            if self._hookGuard("unifiedChatActivityCreateViewRef"):
                return True
            from tweaks.hooksMessages import JoinConfirmationHook
            from tweaks.hooksChats import GoToMessageHook
            from tweaks.hooksMisc import BookmarkCreateViewHook
            hook = UnifiedChatActivityCreateViewHook(self, BookmarkCreateViewHook(self), JoinConfirmationHook(self), GoToMessageHook(self))
            return self.hookByName("org.telegram.ui.ChatActivity", "createView", hook, "unifiedChatActivityCreateViewRef", argCount=1)
        except Exception as ex:
            e(f"[hook_setup] hookUnifiedChatActivityCreateView failed: {ex}")
            return False

    def hookJoinConfirm(self):
        try:
            self.hookUnifiedChatActivityCreateView()
        except Exception as ex:
            e(f"[hook_setup] HookSetup.hookJoinConfirm: class resolve failed: {ex}")
            pass

    def hookMessagePreview(self):
        try:
            if self._hookGuard("hook_message_preview_view_ref"):
                return

            cls = self.resolveClass("org.telegram.ui.Components.MessagePreviewView")
            contextClass = jclass("android.content.Context")
            chatActivityClass = self.resolveClass("org.telegram.ui.ChatActivity")
            blurClass = self.resolveClass("org.telegram.ui.Components.blur3.BlurredBackgroundDrawableViewFactory")
            paramsClass = self.resolveClass("org.telegram.messenger.MessagePreviewParams")
            userClass = self.resolveClass("org.telegram.tgnet.TLRPC$User")
            chatClass = self.resolveClass("org.telegram.tgnet.TLRPC$Chat")
            intClass = jclass("java.lang.Integer").TYPE
            booleanClass = jclass("java.lang.Boolean").TYPE
            resourcesClass = self.resolveClass("org.telegram.ui.Components.MessagePreviewView$ResourcesDelegate")

            method = cls.getClass().getDeclaredConstructor(
                contextClass, chatActivityClass, blurClass, paramsClass, userClass,
                chatClass, intClass, resourcesClass, intClass, booleanClass
            )
            self.hook_message_preview_view_ref = self.trackHook(self.hook_method(method, PreviewSendButtonHook(self)))
        except BaseException as ex:
            e(f"[hook_setup] HookSetup.hookMessagePreview: hook install failed: {ex}")
            pass

    def hookGotoMessage(self):
        self.hookChatBar()

    def showGotoDialog(self, chatActivity):
        try:
            from org.telegram.ui.Components import EditTextBoldCursor
            from android.text import InputType
            from android.util import TypedValue
            from org.telegram.messenger import AndroidUtilities
            from org.telegram.ui.ActionBar import Theme
            activity = chatActivity.getParentActivity()
            if not activity:
                return
            inputField = EditTextBoldCursor(activity)
            inputField.setHint(getString("goto_message_hint", "Message ID"))
            inputField.setInputType(InputType.TYPE_CLASS_NUMBER)
            inputField.setMaxLines(1)
            inputField.setSingleLine(True)
            inputField.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18)
            inputField.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText))
            inputField.setHintTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteHintText))
            inputField.setBackground(Theme.createEditTextDrawable(activity, True))
            inputField.setCursorColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueHeader))
            inputField.setCursorSize(AndroidUtilities.dp(20))
            inputField.setCursorWidth(1.5)
            inputField.setPadding(0, 0, 0, 0)
            inputField.setFocusable(True)
            def confirmGo(dialog, which):
                try:
                    from ui.bulletin import BulletinHelper
                    from org.telegram.messenger import R as R_tg
                    text = inputField.getText().toString().strip()
                    msgId = int(text)
                    if msgId <= 0:
                        raise ValueError("invalid id")
                    found = False
                    try:
                        messages = chatActivity.getMessages()
                        if messages is not None:
                            for i in range(messages.size()):
                                m = messages.get(i)
                                if m is not None and m.getId() == msgId:
                                    found = True
                                    break
                    except Exception as ex:
                        e(f"[hook_setup] HookSetup.showGotoDialog.confirmGo failed: {ex}")
                        pass
                    if not found:
                        try:
                            mc = chatActivity.getMessagesController()
                            if mc is not None:
                                msg = mc.getMessage(msgId)
                                if msg is not None:
                                    found = True
                        except Exception as ex:
                            e(f"[hook_setup] HookSetup.showGotoDialog.confirmGo: controller lookup failed: {ex}")
                            pass
                    if found:
                        chatActivity.scrollToMessageId(msgId, 0, True, 0, True, 0)
                    else:
                        BulletinHelper.show_simple(getString("goto_message_not_found", "Message not found"), R_tg.raw.error, chatActivity)
                except Exception:
                    try:
                        from ui.bulletin import BulletinHelper
                        from org.telegram.messenger import R as R_tg
                        BulletinHelper.show_simple(getString("goto_message_not_found", "Message not found"), R_tg.raw.error, chatActivity)
                    except Exception as ex:
                        e(f"[hook_setup] HookSetup.showGotoDialog.confirmGo failed: {ex}")
                        pass
                dialog.dismiss()
            def cancelDialog(dialog, which):
                dialog.dismiss()
            builder = AlertDialogBuilder(activity)
            builder.set_title(getString("goto_message", "Go to Message"))
            builder.set_view(inputField)
            builder.set_negative_button(getString("cancel", "Cancel"), cancelDialog)
            builder.set_positive_button(getString("go", "Go"), confirmGo)
            dialog = builder.show()
            def fitGotoInput():
                try:
                    layoutParams = inputField.getLayoutParams()
                    if layoutParams is not None:
                        if hasattr(layoutParams, 'rightMargin'):
                            layoutParams.rightMargin = AndroidUtilities.dp(24)
                            layoutParams.leftMargin = AndroidUtilities.dp(24)
                            layoutParams.height = AndroidUtilities.dp(36)
                            layoutParams.bottomMargin = AndroidUtilities.dp(15)
                        inputField.setLayoutParams(layoutParams)
                    inputField.requestFocus()
                    AndroidUtilities.showKeyboard(inputField)
                except Exception as ex:
                    e(f"[hook_setup] HookSetup.showGotoDialog.fitGotoInput: set layout params failed: {ex}")
                    pass
            run_on_ui_thread(fitGotoInput, delay=100)
        except Exception as ex:
            e(f"showGotoDialog failed: {ex}")

    def hookChatBar(self):
        try:
            self._markSeen("hookChatActionBarClickRef")
            if getattr(self, 'hookChatActionBarClickRef', None):
                self.recordHookInstall("hookChatActionBarClickRef", True)
            if getattr(self, 'unifiedChatActivityCreateViewRef', None):
                self.chatActionBarHookedActivities.clear()
            self.hookUnifiedChatActivityCreateView()
        except Exception as ex:
            i(f"Error hooking Chat Action Bar Items: {ex}")
