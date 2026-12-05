import weakref
from base_plugin import MethodHook, hook_filters, HookFilter
from elyx import gen
import store as settings
from hook_utils import find_class, get_private_field
from java import jclass
from android_utils import run_on_ui_thread, OnLongClickListener, OnClickListener
from core.qlog import e
from core.dexloader import loadClass
from tweaks.hooksChats import PreviewTouchHook, PreviewShownHook
from tweaks.hooksMisc import SendAsPopupHook, SetDefaultSendAsHook, DeepLinkHook, AccountSwitchHook


class FolderHooks:
    def hookSenderPopup(self):
        try:
            SenderSelectPopupClass = self.resolveClass("org.telegram.ui.Components.SenderSelectPopup")
            if not SenderSelectPopupClass:
                return

            try:
                constructor = SenderSelectPopupClass.getClass().getDeclaredConstructor(
                    jclass("android.content.Context"),
                    jclass("org.telegram.ui.ChatActivity"),
                    jclass("org.telegram.messenger.MessagesController"),
                    jclass("java.lang.Boolean").TYPE,
                    jclass("org.telegram.tgnet.TLRPC$Peer"),
                    jclass("org.telegram.tgnet.TLRPC$TL_channels_sendAsPeers"),
                    jclass("org.telegram.ui.Components.SenderSelectPopup$OnSelectCallback"),
                    jclass("org.telegram.ui.ActionBar.Theme$ResourcesProvider")
                )
            except:
                constructor = SenderSelectPopupClass.getClass().getDeclaredConstructor(
                    jclass("android.content.Context"),
                    jclass("org.telegram.ui.ChatActivity"),
                    jclass("org.telegram.messenger.MessagesController"),
                    jclass("org.telegram.tgnet.TLRPC$ChatFull"),
                    jclass("org.telegram.tgnet.TLRPC$TL_channels_sendAsPeers"),
                    jclass("org.telegram.ui.Components.SenderSelectPopup$OnSelectCallback")
                )
            constructor.setAccessible(True)
            if not self._hookGuard("hook_sender_select_popup_ref"):
                self.hook_sender_select_popup_ref = self.trackHook(self.hook_method(constructor, SendAsPopupHook(self)))

            MessagesControllerClass = self.resolveClass("org.telegram.messenger.MessagesController")
            method = self.findMethodByCount(MessagesControllerClass.getClass(), "setDefaultSendAs", 2)
            if method is None:
                return
            if not self._hookGuard("hook_set_default_send_as_ref"):
                self.hook_set_default_send_as_ref = self.trackHook(self.hook_method(method, SetDefaultSendAsHook(self)))

        except Exception as ex:
            e(f"[hook_setup] HookSetup.hookSenderPopup: hook install failed: {ex}")
            pass


    def addFolderTabs(self, shareAlert):
        from core.qlog import i
        try:
            shareFoldersClass = getattr(self, "shareFoldersClass", None)
            if shareFoldersClass is None:
                context = shareAlert.getContext()
                shareFoldersClass = loadClass("classes.dex", "com.quanta.folders.ShareFolders", context.getClassLoader())
                self.shareFoldersClass = shareFoldersClass
            from java import jclass
            method = shareFoldersClass.getMethod("addFolderTabs", jclass("java.lang.Object"))
            result = method.invoke(None, shareAlert)
            return bool(result)
        except Exception as e:
            i(f"[dex] FAILED: {e}")
            import traceback
            i(traceback.format_exc()[:800])
            return False

    def hookShareFolders(self):
        try:
            shareAlertClass = self.resolveClass("org.telegram.ui.Components.ShareAlert")
            if not shareAlertClass:
                return

            bottomSheetClass = self.resolveClass("org.telegram.ui.ActionBar.BottomSheet")
            if not bottomSheetClass:
                return

            pluginRef = weakref.ref(self)

            class ShareFoldersHook(MethodHook):
                def __init__(hookSelf):
                    super().__init__()
                    hookSelf.processed_instances = set()

                def after_hooked_method(hookSelf, param):
                    try:
                        plugin = pluginRef()
                        if not plugin:
                            return

                        bottomSheetInstance = param.thisObject
                        if bottomSheetInstance is None:
                            return

                        if shareAlertClass.getClass().isInstance(bottomSheetInstance):
                            instanceId = id(bottomSheetInstance)
                            if instanceId in hookSelf.processed_instances:
                                return
                            hookSelf.processed_instances.add(instanceId)

                            plugin.addFolderTabs(bottomSheetInstance)
                    except BaseException as ex:
                        e(f"[hook_setup] HookSetup.ShareFoldersHook.hookShareFolders.after_hooked_method: class lookup failed: {ex}")
                        pass

            self.hookByName("org.telegram.ui.ActionBar.BottomSheet", "show", ShareFoldersHook(), "hook_share_sheet_folders_ref", argCount=0)
        except BaseException as ex:
            e(f"[hook_setup] HookSetup.hookShareFolders: hook install failed: {ex}")
            pass

    def hookNonClickablePreview(self):
        try:
            BaseFragmentClass = jclass("org.telegram.ui.ActionBar.BaseFragment")
            methods = BaseFragmentClass.getClass().getDeclaredMethods()
            presentMethod = None
            for m in methods:
                if m.getName() == "presentFragmentAsPreviewWithMenu":
                    presentMethod = m
                    break
            if presentMethod is None:
                raise Exception("presentFragmentAsPreviewWithMenu not found on BaseFragment")
            presentMethod.setAccessible(True)
            if not self._hookGuard("hook_non_clickable_present_ref"):
                self.hook_non_clickable_present_ref = self.trackHook(self.hook_method(presentMethod, PreviewShownHook(self)))
        except BaseException as ex:
            e(f"[hook_setup] HookSetup.hookNonClickablePreview: hook install failed: {ex}")
            pass

        try:
            ChatActivityClass = jclass("org.telegram.ui.ChatActivity")
            innerClasses = ChatActivityClass.getClass().getDeclaredClasses()
            fragmentViewClass = None
            for c in innerClasses:
                if "ChatActivityFragmentView" in c.getSimpleName():
                    fragmentViewClass = c
                    break
            if fragmentViewClass is None:
                raise Exception("ChatActivityFragmentView not found")

            dispatchMethod = self.findMethodByCount(fragmentViewClass, "dispatchTouchEvent", 1)
            if dispatchMethod is None:
                raise Exception("dispatchTouchEvent not found on ChatActivityFragmentView")
            if not self._hookGuard("hook_non_clickable_dispatch_ref"):
                self.hook_non_clickable_dispatch_ref = self.trackHook(self.hook_method(dispatchMethod, PreviewTouchHook(self)))
        except BaseException as ex:
            e(f"[hook_setup] HookSetup.hookNonClickablePreview: hook install failed: {ex}")
            pass

    def hookTopicSwipe(self):
        try:
            TouchHelperCallbackClass = self.resolveClass("org.telegram.ui.TopicsFragment$TouchHelperCallback")
            if not TouchHelperCallbackClass:
                return

            class DisableTopicSwipeHook:
                def __init__(self, pluginInstance):
                    self.plugin = pluginInstance

                @hook_filters(HookFilter.Condition("param.thisObject != null"))
                def before_hooked_method(self, param):
                    param.setResult(jclass("java.lang.Integer")(0))
                    param.returnEarly = True

            self.hookByName("org.telegram.ui.TopicsFragment$TouchHelperCallback", "getMovementFlags", DisableTopicSwipeHook(self), "hook_disable_topic_swipe_ref", argCount=2)

        except Exception as ex:
            e(f"[hook_setup] HookSetup.hookTopicSwipe: hook install failed: {ex}")
            pass

    def hookDeeplink(self):
        if self._hookGuard("hookDeeplinkRef"):
            return
        try:
            self.hookByName("org.telegram.ui.LaunchActivity", "handleIntent", DeepLinkHook(self), "hookDeeplinkRef", argCount=7)
        except Exception as ex:
            e(f"[hook_setup] HookSetup.hookDeeplink: hook install failed: {ex}")
            pass

    def hookFlagsAccountSwitch(self):
        if self._hookGuard("hook_flags_account_switch_ref"):
            return
        try:
            self.hookByName("org.telegram.ui.LaunchActivity", "switchToAccount", AccountSwitchHook(self), "hook_flags_account_switch_ref", argCount=3)
        except Exception as ex:
            e(f"[hook_setup] HookSetup.hookFlagsAccountSwitch: hook install failed: {ex}")
            pass

    def openArchivedChats(self, dialogsActivity):
        try:
            bundle = jclass("android.os.Bundle")()
            bundle.putInt("folderId", 1)
            archivedDialogsActivity = jclass("org.telegram.ui.DialogsActivity")(bundle)
            dialogsActivity.presentFragment(archivedDialogsActivity)
        except Exception as ex:
            e(f"[hook_setup] HookSetup.openArchivedChats: present fragment failed: {ex}")
            pass

    def setupFabListener(self, dialogsActivity):
        try:
            from android.view import HapticFeedbackConstants
            largeBtn = get_private_field(dialogsActivity, "floatingButton3")
            if largeBtn is None:
                return False
            if hasattr(largeBtn, 'quantaListenerSet'):
                return False
            pluginRef = weakref.ref(self)
            def fabLongPress(*args):
                try:
                    plugin = pluginRef()
                    if not plugin:
                        return True
                    action = settings.get("fab_action_selector", 0)
                    if action == 0:
                        return False
                    try:
                        root = dialogsActivity.getParentActivity().getWindow().getDecorView()
                        flags = HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING | HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING
                        root.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP, flags)
                    except BaseException as ex:
                        e(f"[hook_setup] HookSetup.setupFabListener.fabLongPress failed: {ex}")
                        pass
                    if action == 1:
                        from com.exteragram.messenger.plugins import PluginsController
                        from com.exteragram.messenger.plugins.ui import PluginSettingsActivity
                        javaPlugin = PluginsController.getInstance().plugins.get("quanta")
                        if javaPlugin:
                            dialogsActivity.presentFragment(PluginSettingsActivity(javaPlugin))
                    elif action == 2:
                        plugin.openArchivedChats(dialogsActivity)
                except Exception as ex:
                    e(f"[hook_setup] HookSetup.setupFabListener.fabLongPress: settings read failed: {ex}")
                    pass
                return True
            largeBtn.setOnLongClickListener(OnLongClickListener(fabLongPress))
            largeBtn.quantaListenerSet = True
            return True
        except Exception as ex:
            e(f"[hook_setup] HookSetup.setupFabListener: settings read failed: {ex}")
            pass
        return False

    def hookLeaveFolders(self):
        try:
            if self._hookGuard("hookRemoveFromFoldersRef"):
                return
            pluginRef = weakref.ref(self)

            class LeaveDialogHook(MethodHook):
                def before_hooked_method(self, param):
                    try:
                        p = pluginRef()
                        if not p or not p.gated("remove_from_folders_on_leave", False):
                            return
                        fr, cl, ad, ch, cb = param.args[0], param.args[1], param.args[2], param.args[3], param.args[9]
                        if cl or ad or ch is None: return
                        chatId = -ch.id
                        fwc = p.foldersWithChat(chatId, fr)
                        if not fwc: return
                        cid = id(cb) if cb else 0
                        p.removeFromFoldersState[cid] = {'checked': False, 'chat_id': chatId, 'filters_count': len(fwc), 'fragment': fr}
                        param.args[9] = p.wrapLeaveCallback(cb, cid)
                    except BaseException as ex:
                        e(f"[hook_setup] HookSetup.LeaveDialogHook.hookLeaveFolders.before_hooked_method: settings read failed: {ex}")
                        pass

                def after_hooked_method(self, param):
                    try:
                        p = pluginRef()
                        if not p or not p.gated("remove_from_folders_on_leave", False):
                            return
                        fr, cl, ad, ch = param.args[0], param.args[1], param.args[2], param.args[3]
                        if cl or ad or ch is None: return
                        run_on_ui_thread(lambda: p.addLeaveCheckbox(fr, -ch.id))
                    except BaseException as ex:
                        e(f"[hook_setup] HookSetup.LeaveDialogHook.hookLeaveFolders.after_hooked_method: settings read failed: {ex}")
                        pass

            self.hookByName("org.telegram.ui.Components.AlertsCreator", "createClearOrDeleteDialogAlert", LeaveDialogHook(), "hookRemoveFromFoldersRef", argCount=11)
        except BaseException as ex:
            e(f"[hook_setup] HookSetup.hookLeaveFolders: hook install failed: {ex}")
            pass

    def wrapLeaveCallback(self, originalCallback, callbackId):
        pluginRef = weakref.ref(self)
        BCC = find_class("org.telegram.messenger.MessagesStorage$BooleanCallback")
        def onLeave(deleteForAll):
            try:
                p = pluginRef()
                if p:
                    st = p.removeFromFoldersState.get(callbackId, {})
                    if st.get('checked') and st.get('chat_id') and st.get('fragment'):
                        p.removeFromAllFolders(st['chat_id'], st['fragment'])
            except BaseException as ex:
                e(f"[hook_setup] HookSetup.LeaveCallback.wrapLeaveCallback.run failed: {ex}")
                pass
            finally:
                if originalCallback: originalCallback.run(deleteForAll)
                p = pluginRef()
                if p: p.removeFromFoldersState.pop(callbackId, None)
        LeaveCallback = gen(BCC, "run")
        return LeaveCallback(onLeave)

    def addLeaveCheckbox(self, fragment, chatId):
        try:
            if not hasattr(fragment, 'visibleDialog') or not fragment.visibleDialog: return
            dlg = fragment.visibleDialog
            cid = next((k for k, st in self.removeFromFoldersState.items() if st.get('chat_id') == chatId), None)
            if cid is None: return
            st = self.removeFromFoldersState[cid]
            fc = st.get('filters_count', 0)
            try:
                cvf = dlg.getClass().getDeclaredField("customView")
                cvf.setAccessible(True)
                fl = cvf.get(dlg)
            except:
                try:
                    cvf = dlg.getClass().getSuperclass().getDeclaredField("customView")
                    cvf.setAccessible(True)
                    fl = cvf.get(dlg)
                except: return
            if not fl: return
            ctx = fragment.getParentActivity()
            if not ctx: return
            from core.utils import getString
            from org.telegram.messenger import AndroidUtilities
            from org.telegram.ui.ActionBar import Theme
            from org.telegram.ui.Components import LayoutHelper
            from android.view import Gravity
            ec, mtv, TextView = 0, None, find_class("android.widget.TextView")
            for i in range(fl.getChildCount()):
                child = fl.getChildAt(i)
                if child.getClass().getName().endswith("CheckBoxCell"): ec += 1
                elif TextView and isinstance(child, TextView): mtv = child
            if mtv:
                mtv.setPadding(mtv.getPaddingLeft(), mtv.getPaddingTop(), mtv.getPaddingRight(), mtv.getPaddingBottom() + AndroidUtilities.dp(48))
            CheckBoxCell = find_class("org.telegram.ui.Cells.CheckBoxCell")
            cbx = CheckBoxCell(ctx, 1, None)
            cbx.setBackgroundDrawable(Theme.getSelectorDrawable(False))
            cbx.setText(getString("remove_from_all_folders", "Remove from all folders") + f" ({fc})", "", False, False)
            LC = find_class("org.telegram.messenger.LocaleController")
            isRtl = LC.isRTL if LC else False
            cbx.setPadding(AndroidUtilities.dp(8 if not isRtl else 16), 0, AndroidUtilities.dp(16 if not isRtl else 8), 0)
            cbx.setChecked(False, False)
            def toggleLeave(v, _st=st, _cbx=cbx):
                try:
                    newChecked = not _st.get('checked', False)
                    _st['checked'] = newChecked
                    _cbx.setChecked(newChecked, True)
                except Exception as ex:
                    e(f"[hook_setup] HookSetup.addLeaveCheckbox.toggleLeave failed: {ex}")
                    pass
            cbx.setOnClickListener(OnClickListener(toggleLeave))
            fl.addView(cbx, LayoutHelper.createFrame(-1, 48, Gravity.BOTTOM | Gravity.LEFT, 0, 0, 0, 48 * ec))
        except BaseException as ex:
            e(f"[hook_setup] HookSetup.addLeaveCheckbox: class lookup failed: {ex}")
            pass

    def folderFieldList(self, flt, fieldName):
        field = flt.getClass().getDeclaredField(fieldName)
        field.setAccessible(True)
        return field.get(flt)

    def foldersWithChat(self, chatId, fragment):
        try:
            from client_utils import get_messages_controller
            flts = get_messages_controller().getDialogFilters()
            if not flts or flts.size() == 0: return []
            cidL = jclass("java.lang.Long").valueOf(chatId)
            res = []
            for i in range(flts.size()):
                f = flts.get(i)
                if f.id == 0: continue
                asv = self.folderFieldList(f, "alwaysShow")
                if asv and asv.contains(cidL): res.append(f)
            return res
        except: return []

    def removeFromAllFolders(self, chatId, fragment):
        try:
            from client_utils import get_messages_controller, get_messages_storage
            mc, flts = get_messages_controller(), get_messages_controller().getDialogFilters()
            if not flts or flts.size() == 0: return
            mod, cidL = 0, jclass("java.lang.Long").valueOf(chatId)
            for i in range(flts.size()):
                f = flts.get(i)
                if f.id == 0: continue
                asv = self.folderFieldList(f, "alwaysShow")
                if asv and asv.contains(cidL):
                    idx = asv.indexOf(cidL)
                    if idx >= 0: asv.remove(idx)
                    f.pinnedDialogs.delete(chatId)
                    self.pushFolderUpdate(f, fragment)
                    get_messages_storage().saveDialogFilter(f, False, True)
                    mod += 1
        except BaseException as ex:
            e(f"[hook_setup] HookSetup.removeFromAllFolders: class lookup failed: {ex}")
            pass

    def pushFolderUpdate(self, flt, fragment):
        try:
            from client_utils import get_messages_controller, send_request
            from org.telegram.tgnet import TLRPC
            mc, MC = get_messages_controller(), find_class("org.telegram.messenger.MessagesController")
            if not MC: return
            req = TLRPC.TL_messages_updateDialogFilter()
            req.id, req.flags = flt.id, req.flags | 1
            req.filter = TLRPC.TL_dialogFilter()
            req.filter.id, flags = flt.id, flt.flags
            req.filter.contacts = (flags & MC.DIALOG_FILTER_FLAG_CONTACTS) != 0
            req.filter.non_contacts = (flags & MC.DIALOG_FILTER_FLAG_NON_CONTACTS) != 0
            req.filter.groups = (flags & MC.DIALOG_FILTER_FLAG_GROUPS) != 0
            req.filter.broadcasts = (flags & MC.DIALOG_FILTER_FLAG_CHANNELS) != 0
            req.filter.bots = (flags & MC.DIALOG_FILTER_FLAG_BOTS) != 0
            req.filter.exclude_muted = (flags & MC.DIALOG_FILTER_FLAG_EXCLUDE_MUTED) != 0
            req.filter.exclude_read = (flags & MC.DIALOG_FILTER_FLAG_EXCLUDE_READ) != 0
            req.filter.exclude_archived = (flags & MC.DIALOG_FILTER_FLAG_EXCLUDE_ARCHIVED) != 0
            req.filter.title = TLRPC.TL_textWithEntities()
            req.filter.title.text = flt.name or ""
            req.filter.title.entities = flt.entities if hasattr(flt, 'entities') and flt.entities else jclass("java.util.ArrayList")()
            req.filter.title_noanimate = getattr(flt, 'title_noanimate', False)
            if hasattr(flt, 'emoticon') and flt.emoticon:
                req.filter.emoticon, req.filter.flags = flt.emoticon, req.filter.flags | 33554432
            if hasattr(flt, 'color') and flt.color >= 0:
                req.filter.color, req.filter.flags = flt.color, req.filter.flags | 134217728
            pinnedList = sorted([(flt.pinnedDialogs.keyAt(j), flt.pinnedDialogs.get(flt.pinnedDialogs.keyAt(j))) for j in range(flt.pinnedDialogs.size()) if flt.pinnedDialogs.keyAt(j) != 0], key=lambda x: x[1])
            for did, _ in pinnedList:
                ip = self.makeInputPeer(did, mc)
                if ip: req.filter.pinned_peers.add(ip)
            alwaysShow = self.folderFieldList(flt, "alwaysShow")
            for j in range(alwaysShow.size()):
                did = alwaysShow.get(j)
                if flt.pinnedDialogs.indexOfKey(did) < 0:
                    ip = self.makeInputPeer(did, mc)
                    if ip: req.filter.include_peers.add(ip)
            neverShow = self.folderFieldList(flt, "neverShow")
            for j in range(neverShow.size()):
                ip = self.makeInputPeer(neverShow.get(j), mc)
                if ip: req.filter.exclude_peers.add(ip)
            send_request(req, lambda r, e: None)
        except BaseException as ex:
            e(f"[hook_setup] HookSetup.pushFolderUpdate: class lookup failed: {ex}")
            pass

    def makeInputPeer(self, did, mc):
        try:
            from org.telegram.tgnet import TLRPC
            DO = find_class("org.telegram.messenger.DialogObject")
            if DO.isEncryptedDialog(did): return None
            if did > 0:
                user = mc.getUser(did)
                if user:
                    ip = TLRPC.TL_inputPeerUser()
                    ip.user_id, ip.access_hash = did, user.access_hash
                    return ip
            else:
                chat = mc.getChat(-did)
                if chat:
                    CO = find_class("org.telegram.messenger.ChatObject")
                    if CO.isChannel(chat):
                        ip = TLRPC.TL_inputPeerChannel()
                        ip.channel_id, ip.access_hash = -did, chat.access_hash
                    else:
                        ip = TLRPC.TL_inputPeerChat()
                        ip.chat_id = -did
                    return ip
            return None
        except: return None
