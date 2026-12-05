import traceback
import weakref
from java import jclass
from com.exteragram.messenger.plugins.ui.components.templates import UniversalFragment
from org.telegram.messenger import MessagesController, DialogObject, ChatMessageSharedResources, MessagesStorage
from org.telegram.messenger import MessageObject
from org.telegram.ui.Components import LayoutHelper, UItem
from org.telegram.ui.ActionBar import Theme
from android.widget import FrameLayout
from android_utils import run_on_ui_thread, OnClickListener
from hook_utils import get_private_field, find_class
from core.utils import getString
from core.qlog import e


class BookmarksState:
    def __init__(self, acc, dialogId, title, pluginRef, clearRefs):
        self.acc = acc
        self.dialogId = dialogId
        self.title = title
        self.ctx = None
        self.messagesData = []
        self.sharedResources = None
        self.cellDelegate = None
        self.pluginRef = pluginRef
        self.clearRefs = clearRefs

    def afterCreateView(self, v):
        self.ctx = v.getContext()
        try:
            wallpaper = Theme.getCachedWallpaper()
            if wallpaper:
                copiedState = wallpaper.getConstantState()
                if copiedState:
                    wallpaperCopy = copiedState.newDrawable().mutate()
                    v.setBackground(wallpaperCopy)
            else:
                v.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray))

            p = self.pluginRef()
            if p and p.bookmarkFragment:
                listView = p.bookmarkFragment.listView
                listView.layoutManager.setStackFromEnd(False)
                listView.adapter.setUseSectionStyle(False)
                listView.adapter.setApplyBackground(False)
        except:
            pass

        try:
            self.sharedResources = ChatMessageSharedResources(self.ctx)
            self.loadMessages()
        except Exception as ex:
            e(f"[bookmark] afterCreateView tail failed: {ex}")
            e(traceback.format_exc()[:500])
        return None

    def loadMessages(self):
        try:
            p = self.pluginRef()
            if not p or not p.bookmarkHelper:
                e("[bookmark] no helper in loadMessages")
                return
            storage = MessagesStorage.getInstance(self.acc)
            messageIds = p.bookmarkHelper.bookmarkedIds(self.acc, self.dialogId)

            self.messagesData = []
            for msgId in messageIds:
                try:
                    tlrpcMsg = storage.getMessage(self.dialogId, msgId)
                    if tlrpcMsg:
                        msgObj = MessageObject(self.acc, tlrpcMsg, False, True)
                        self.messagesData.append({'message_object': msgObj, 'message_id': msgId})
                except Exception as ex:
                    e(f"[bookmark] load msg {msgId}: {ex}")

            self.refreshList()

            if p.bookmarkFragment:
                actionBar = get_private_field(p.bookmarkFragment, "actionBar")
                if actionBar:
                    actionBar.setSubtitle(getString("bookmarks_count", "Bookmarks") + f" ({len(self.messagesData)}/30)")
        except Exception as ex:
            e(f"[bookmark] loadMessages FAILED: {ex}")
            e(traceback.format_exc()[:500])

    def refreshList(self):
        try:
            p = self.pluginRef()
            if not p or not getattr(p, 'bookmarkFragment', None):
                return
            frag = p.bookmarkFragment
            lv = getattr(frag, 'listView', None)
            if not lv:
                return
            adapter = lv.getAdapter()
            if not adapter:
                return
            def applyUpdate():
                try:
                    adapter.update(True)
                except Exception:
                    pass
            run_on_ui_thread(applyUpdate)
        except Exception:
            pass

    def fillItems(self, items, adapter):
        if not self.messagesData or not self.ctx:
            return
        p = self.pluginRef()
        if not p:
            return
        try:
            from org.telegram.messenger import AndroidUtilities
            lv = p.bookmarkFragment.listView
            lv.setPadding(0, AndroidUtilities.dp(8), 0, 0)
            lv.setClipToPadding(False)
        except:
            pass
        ChatMessageCell = find_class("org.telegram.ui.Cells.ChatMessageCell")
        for msgItem in self.messagesData:
            try:
                msgObj, msgId = msgItem['message_object'], msgItem['message_id']
                container = FrameLayout(self.ctx)
                cell = ChatMessageCell(self.ctx, self.acc, False, self.sharedResources, None)
                cell.setMessageObject(msgObj, None, True, True, False)
                cell.setDelegate(self.cellDelegate)
                container.addView(cell, LayoutHelper.createFrame(-1, -2))
                container.setOnClickListener(OnClickListener(lambda v, mo=msgObj, mid=msgId, did=self.dialogId, acc=self.acc, cel=cell: p.showBookmarkMenu(cel, mo, mid, did, acc)))
                container.setBackground(Theme.getSelectorDrawable(False))
                item = UItem.asCustom(container)
                item.transparent = True
                items.add(item)
            except:
                pass

    def onFragmentDestroy(self):
        self.messagesData = []
        self.sharedResources = None
        self.ctx = None
        self.clearRefs()

    def onBackPressed(self):
        self.clearRefs()
        return None


def createBookmarks(plugin, currentAccount, dialogId):
    pluginRef = weakref.ref(plugin)

    def clearRefs():
        p = pluginRef()
        if p:
            p.bookmarkFragment = None
            p.bookmarkDelegate = None
    mc = MessagesController.getInstance(currentAccount)

    if DialogObject.isUserDialog(dialogId):
        user = mc.getUser(dialogId)
        chatName = (user.first_name if user else None) or "User"
    else:
        chat = mc.getChat(-dialogId)
        chatName = (chat.title if chat else None) or "Chat"

    from elyx import gen2
    CellDelegate = jclass("org.telegram.ui.Cells.ChatMessageCell$ChatMessageCellDelegate")
    BookmarkCellDelegate = gen2(CellDelegate, return_value=True,
        getTextSelectionHelper=lambda: None,
        didPressUrl=lambda cell, url, longPress: None,
        canPerformActions=lambda: False,
        hasSelectedMessages=lambda: False,
        isProgressLoading=lambda cell, type: False,
        getProgressLoadingLink=lambda cell: None,
        getPinchToZoomHelper=lambda: None,
        getProgressLoadingBotButtonUrl=lambda cell: None,
        keyboardIsOpened=lambda: False,
        isLandscape=lambda: False,
        canDrawOutboundsContent=lambda: True,
        shouldDrawThreadProgress=lambda cell, delayed: False,
        getAdminRank=lambda uid: None,
        shouldRepeatSticker=lambda message: True,
        canPerformReply=lambda: False,
        drawingVideoPlayerContainer=lambda: False,
        needPlayMessage=lambda cell, messageObject, muted: False,
        didPressAnimatedEmoji=lambda cell, span: False,
        shouldShowTopicButton=lambda cell: False,
        shouldShowDialogButton=lambda cell: False,
        doNotShowLoadingReply=lambda msg: True,
        isReplyOrSelf=lambda: False,
        videoTimerReached=lambda: None)

    state = BookmarksState(currentAccount, dialogId, chatName, pluginRef, clearRefs)
    state.cellDelegate = BookmarkCellDelegate()
    BookmarksDelegate = gen2(UniversalFragment.UniversalFragmentDelegate, return_value=True,
        getTitle=lambda: state.title,
        beforeCreateView=lambda: None,
        afterCreateView=lambda v: state.afterCreateView(v),
        onFragmentCreate=lambda: None,
        onFragmentDestroy=lambda: state.onFragmentDestroy(),
        onBackPressed=lambda: state.onBackPressed(),
        fillItems=lambda items, adapter: state.fillItems(items, adapter),
        onClick=lambda item, view, pos, x, y: None,
        onLongClick=lambda item, view, pos, x, y: False,
        onMenuItemClick=lambda mid: None)
    delegate = BookmarksDelegate()
    delegate.state = state
    return delegate
