import traceback
from core.qlog import e
from tweaks.hooksMisc import Bookmarks as BookmarksHelper


class BookmarkHooks:
    def hookBookmarks(self):
        try:
            if not self.gated("enable_bookmark_chat", False):
                self.unhookBookmarks()
                return
            self._markSeen("hook_bookmark_action_bar_ref")
            if getattr(self, 'hook_bookmark_action_bar_ref', None):
                self.recordHookInstall("hook_bookmark_action_bar_ref", True)
            if not getattr(self, 'bookmarkHelper', None):
                self.bookmarkHelper = BookmarksHelper(self)
            self.addBookmarkMenu()
            self.hookBookmarkBar()
        except Exception as ex:
            e(f"[bookmark] hook failed: {ex}")

    def unhookBookmarks(self):
        try:
            import quanta.messageMenu as mm
            handle = getattr(self, 'bookmarkMenuHandle', None)
            if handle:
                try:
                    mm.utilities.unregisterItem(handle)
                except BaseException as ex:
                    e(f"[hook_setup] HookSetup.unhookBookmarks failed: {ex}")
                    pass
                self.bookmarkMenuHandle = None
            actionRef = getattr(self, 'hook_bookmark_action_bar_ref', None)
            if actionRef:
                try:
                    self.unhook_method(actionRef)
                except BaseException as ex:
                    e(f"[hook_setup] HookSetup.unhookBookmarks: hook install failed: {ex}")
                    pass
                self.hook_bookmark_action_bar_ref = None
            if hasattr(self, 'bookmarkHelper'):
                self.bookmarkHelper = None
            if hasattr(self, 'bookmarkFragment'):
                self.bookmarkFragment = None
            if hasattr(self, 'bookmarkDelegate'):
                self.bookmarkDelegate = None
        except BaseException as ex:
            e(f"[hook_setup] HookSetup.unhookBookmarks: hook install failed: {ex}")
            pass

    def addBookmarkMenu(self):
        try:
            if getattr(self, 'bookmarkMenuHandle', None):
                return
            import quanta.messageMenu as mm
            mm.ensureMenuHooks(self)
            from core.utils import getString
            from org.telegram.messenger import R as R_tg
            handle = mm.utilities.registerItem(
                text=getString("bookmark", "Bookmark"), option_id=2045, icon_res=R_tg.drawable.msg_fave,
                condition_predicate=lambda m: m is not None and self.gated("enable_bookmark_chat", False),
                on_click=self.bookmarkTap, insert_at_top=False, position_before=13
            )
            self.bookmarkMenuHandle = handle
        except Exception as ex:
            e(f"[bookmark] menu registration failed: {ex}")
            e(traceback.format_exc()[:500])

    def bookmarkTap(self, chat_activity, message, grouped_messages=None):
        try:
            if not message or not chat_activity or not self.bookmarkHelper:
                e("[bookmark] click: missing message/activity/helper")
                return
            acc, did = chat_activity.getCurrentAccount(), message.getDialogId()
            if grouped_messages and hasattr(grouped_messages, 'messages') and grouped_messages.messages:
                ids = [msg.getId() for msg in grouped_messages.messages]
            else:
                ids = [message.getId()]
            result = self.bookmarkHelper.toggleBookmarks(acc, did, ids)
            self.showBookmarkBulletin(chat_activity, result)
        except Exception as ex:
            e(f"[bookmark] click FAILED: {ex}")
            e(traceback.format_exc()[:500])

    def showBookmarkBulletin(self, chatActivity, result):
        try:
            from ui.bulletin import BulletinHelper
            from core.utils import getString
            from org.telegram.messenger import R
            if result == "limit_reached":
                BulletinHelper.show_simple(getString("bookmark_limit_reached", "You can save up to 30 messages per chat."), R.raw.error, chatActivity)
            elif result == "added":
                BulletinHelper.show_with_button(
                    getString("bookmark_added", "Added to bookmarks."),
                    R.raw.tag_icon_3,
                    getString("open", "Open"),
                    lambda: self.openBookmarks(chatActivity),
                    chatActivity,
                    10000,
                )
            else:
                BulletinHelper.show_simple(getString("bookmark_removed", "Removed from bookmarks."), R.raw.tag_icon_3, chatActivity)
        except BaseException as ex:
            e(f"[hook_setup] HookSetup.showBookmarkBulletin failed: {ex}")
            pass

    def hookBookmarkBar(self):
        try:
            self.hookUnifiedChatActivityCreateView()
        except Exception as ex:
            e(f"[bookmark] createView hook FAILED: {ex}")
            e(traceback.format_exc()[:800])

    def setupBookmarkMenu(self, chatActivity):
        try:
            self.addBookmarksMenu(chatActivity)
            self.hookBookmarkClicks(chatActivity)
        except Exception as ex:
            e(f"[bookmark] setupBookmarkMenu failed: {ex}")

    def addBookmarksMenu(self, chatActivity):
        try:
            from hook_utils import get_private_field
            from java import jclass
            from core.utils import getString
            from org.telegram.messenger import R as R_tg
            headerItem = get_private_field(chatActivity, "headerItem")
            if not headerItem:
                e("[bookmark] no headerItem")
                return
            lazyList = get_private_field(headerItem, "lazyList")
            lazyMap = get_private_field(headerItem, "lazyMap")
            if not lazyList:
                e("[bookmark] no lazy_list")
                return
            def findMenuSlot(target):
                if target is None:
                    return None
                for idx in range(lazyList.size()):
                    if lazyList.get(idx) == target:
                        return idx
                return None
            adminGap = get_private_field(chatActivity, "adminItemsGap")
            gapPos = findMenuSlot(adminGap)
            insertPosition = gapPos if gapPos is not None else lazyList.size()
            ItemClass = jclass("org.telegram.ui.ActionBar.ActionBarMenuItem$Item")
            asSubItemMethod = ItemClass.getClass().getDeclaredMethod("asSubItem",
                jclass("java.lang.Integer").TYPE, jclass("java.lang.Integer").TYPE,
                jclass("android.graphics.drawable.Drawable"), jclass("java.lang.CharSequence"),
                jclass("java.lang.Boolean").TYPE, jclass("java.lang.Boolean").TYPE)
            asSubItemMethod.setAccessible(True)
            Integer = jclass("java.lang.Integer")
            Boolean = jclass("java.lang.Boolean")
            ourItem = asSubItemMethod.invoke(None, Integer(2046), Integer(R_tg.drawable.msg_fave),
                None, getString("bookmarks", "Bookmarks"), Boolean(True), Boolean(False))
            lazyList.add(insertPosition, ourItem)
            if lazyMap:
                lazyMap.put(Integer(2046), ourItem)
            self.updateBookmarkMenu(chatActivity)
        except Exception as ex:
            e(f"[bookmark] header item FAILED: {ex}")
            e(traceback.format_exc()[:800])

    def updateBookmarkMenu(self, chatActivity):
        try:
            from hook_utils import get_private_field
            if not getattr(self, 'bookmarkHelper', None):
                return
            h = get_private_field(chatActivity, "headerItem")
            if h:
                ids = self.bookmarkHelper.bookmarkedIds(chatActivity.getCurrentAccount(), chatActivity.getDialogId())
                h.setSubItemShown(2046, bool(ids))
        except BaseException as ex:
            e(f"[hook_setup] HookSetup.updateBookmarkMenu: field read failed: {ex}")
            pass

    def hookBookmarkClicks(self, chatActivity):
        try:
            from hook_utils import get_private_field
            from java import jclass
            from tweaks.hooksMisc import BookmarkActionBarClickHook
            actionBar = get_private_field(chatActivity, "actionBar")
            if not actionBar:
                return
            currentCallback = get_private_field(actionBar, "actionBarMenuOnItemClick")
            if not currentCallback:
                return
            onItemClickMethod = self.findMethodByCount(currentCallback.getClass(), "onItemClick", 1)
            if onItemClickMethod is None:
                return
            if getattr(self, 'hook_bookmark_action_bar_ref', None):
                try:
                    self.unhook_method(self.hook_bookmark_action_bar_ref)
                except BaseException as ex:
                    e(f"[hook_setup] HookSetup.hookBookmarkClicks: hook install failed: {ex}")
                    pass
            self.hook_bookmark_action_bar_ref = self.trackHook(self.hook_method(onItemClickMethod, BookmarkActionBarClickHook(self)))
        except BaseException as ex:
            e(f"[hook_setup] HookSetup.hookBookmarkClicks: hook install failed: {ex}")
            pass

    def openBookmarks(self, chatActivity):
        try:
            from com.exteragram.messenger.plugins.ui.components.templates import UniversalFragment
            from tweaks.bookmarksUi import createBookmarks
            acc = chatActivity.getCurrentAccount()
            did = chatActivity.getDialogId()
            self.bookmarkDelegate = createBookmarks(self, acc, did)
            self.bookmarkFragment = UniversalFragment(self.bookmarkDelegate)
            chatActivity.presentFragment(self.bookmarkFragment)
        except Exception as ex:
            e(f"[bookmark] fragment FAILED: {ex}")
            e(traceback.format_exc()[:800])

    def openBookmarkedMessage(self, dialogId, messageId, acc):
        def openMessage():
            try:
                from android.os import Bundle
                from org.telegram.messenger import DialogObject
                from org.telegram.ui import ChatActivity
                frag = self.bookmarkFragment
                if frag:
                    b = Bundle()
                    if DialogObject.isEncryptedDialog(dialogId):
                        b.putInt("enc_id", DialogObject.getEncryptedChatId(dialogId))
                    elif DialogObject.isUserDialog(dialogId):
                        b.putLong("user_id", dialogId)
                    else:
                        b.putLong("chat_id", -dialogId)
                    b.putInt("message_id", messageId)
                    self.bookmarkFragment = None
                    frag.presentFragment(ChatActivity(b), True)
            except BaseException as ex:
                e(f"[hook_setup] HookSetup.openBookmarkedMessage.openMessage: present fragment failed: {ex}")
                pass
        try:
            from android_utils import run_on_ui_thread
            run_on_ui_thread(openMessage)
        except BaseException as ex:
            e(f"[hook_setup] HookSetup.openBookmarkedMessage: file read failed: {ex}")
            pass

    def showBookmarkMenu(self, cell, msgObj, msgId, dialogId, acc):
        try:
            import weakref
            from android_utils import OnClickListener
            from org.telegram.messenger import AndroidUtilities, R as R_tg
            from org.telegram.ui.ActionBar import ActionBarPopupWindow, ActionBarMenuSubItem, Theme
            from android.view import Gravity
            from ui.bulletin import BulletinHelper
            from core.utils import getString
            frag = self.bookmarkFragment
            if not frag:
                return
            activity = frag.getParentActivity()
            if not activity:
                return
            popupLayout = ActionBarPopupWindow.ActionBarPopupWindowLayout(activity, R_tg.drawable.popup_fixed_alert, frag.getResourceProvider(), 0)
            popupLayout.setMinimumWidth(AndroidUtilities.dp(200))
            popupLayout.setBackgroundColor(Theme.getColor(Theme.key_actionBarDefaultSubmenuBackground))
            pluginRef = weakref.ref(self)
            pw = [None]
            def addMenuItem(text, icon, action):
                item = ActionBarMenuSubItem(activity, False, False, frag.getResourceProvider())
                item.setMinimumWidth(AndroidUtilities.dp(200))
                item.setTextAndIcon(text, icon)
                item.setOnClickListener(OnClickListener(lambda v: (pw[0].dismiss() if pw[0] else None, action())))
                popupLayout.addView(item)
            addMenuItem(getString("show_in_chat", "Show in Chat"), R_tg.drawable.msg_openin, lambda: self.openBookmarkedMessage(dialogId, msgId, acc))
            if msgObj.messageOwner and msgObj.messageOwner.message:
                from org.telegram.messenger import R
                addMenuItem(getString("copy", "Copy"), R_tg.drawable.msg_copy, lambda: (AndroidUtilities.addToClipboard(msgObj.messageOwner.message), BulletinHelper.show_simple(getString("text_copied", "Text copied"), R.raw.copy, frag)))
            def remove():
                p = pluginRef()
                if not p or not p.bookmarkHelper:
                    return
                from org.telegram.messenger import R
                p.bookmarkHelper.removeBookmark(acc, dialogId, msgId)
                BulletinHelper.show_simple(getString("bookmark_removed", "Removed from bookmarks."), R.raw.ic_delete, frag)
                if p.bookmarkDelegate and hasattr(p.bookmarkDelegate, 'state'):
                    p.bookmarkDelegate.state.messagesData = [m for m in p.bookmarkDelegate.state.messagesData if m['message_id'] != msgId]
                if frag.listView and frag.listView.getAdapter():
                    frag.listView.getAdapter().update(True)
            addMenuItem(getString("remove_bookmark", "Remove Bookmark"), R_tg.drawable.msg_unfave, remove)
            pw[0] = ActionBarPopupWindow(popupLayout, -2, -2)
            pw[0].setOutsideTouchable(True)
            pw[0].setClippingEnabled(True)
            pw[0].setAnimationStyle(R_tg.style.PopupContextAnimation)
            pw[0].setFocusable(True)
            popupLayout.setFitItems(True)
            loc = [0, 0]
            cell.getLocationInWindow(loc)
            pw[0].showAtLocation(cell, Gravity.TOP | Gravity.LEFT, loc[0], loc[1])
            pw[0].dimBehind()
        except BaseException as ex:
            e(f"[hook_setup] HookSetup.showBookmarkMenu: set text failed: {ex}")
            pass
