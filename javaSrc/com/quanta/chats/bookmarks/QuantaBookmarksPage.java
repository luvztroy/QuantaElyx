package com.quanta.chats.bookmarks;

import org.telegram.tlgen.*;
import com.quanta.core.QuantaLog;
import com.quanta.core.QuantaStrings;

import android.app.Activity;
import android.content.Context;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.text.style.CharacterStyle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;

import com.exteragram.messenger.preferences.BasePreferencesActivity;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ChatMessageSharedResources;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBarMenuSubItem;
import org.telegram.ui.ActionBar.ActionBarPopupWindow;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.ChatMessageCell;
import org.telegram.ui.Cells.TextSelectionHelper;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.Components.AnimatedEmojiSpan;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.PinchToZoomHelper;

import java.util.ArrayList;
import java.util.HashMap;

public class QuantaBookmarksPage extends BasePreferencesActivity {

    private final long dialogId;
    private final int account;
    private final String title;
    private final ArrayList<MessageObject> messages = new ArrayList<MessageObject>();
    private final ArrayList<Integer> messageIds = new ArrayList<Integer>();
    private Context context;
    private ChatMessageSharedResources sharedResources;
    private UniversalAdapter adapter;
    private final HashMap<Integer, FrameLayout> containers =
        new HashMap<Integer, FrameLayout>();

    private final ChatMessageCell.ChatMessageCellDelegate cellDelegate =
        new ChatMessageCell.ChatMessageCellDelegate() {
            @Override
            public TextSelectionHelper.ChatListTextSelectionHelper getTextSelectionHelper() {
                return null;
            }

            @Override
            public void didPressUrl(ChatMessageCell cell, CharacterStyle url, boolean longPress) {
            }

            @Override
            public boolean canPerformActions() {
                return false;
            }

            @Override
            public boolean hasSelectedMessages() {
                return false;
            }

            @Override
            public boolean isProgressLoading(ChatMessageCell cell, int type) {
                return false;
            }

            @Override
            public CharacterStyle getProgressLoadingLink(ChatMessageCell cell) {
                return null;
            }

            @Override
            public PinchToZoomHelper getPinchToZoomHelper() {
                return null;
            }

            @Override
            public String getProgressLoadingBotButtonUrl(ChatMessageCell cell) {
                return null;
            }

            @Override
            public boolean keyboardIsOpened() {
                return false;
            }

            @Override
            public boolean isLandscape() {
                return false;
            }

            @Override
            public boolean canDrawOutboundsContent() {
                return true;
            }

            @Override
            public boolean shouldDrawThreadProgress(ChatMessageCell cell, boolean delayed) {
                return false;
            }

            @Override
            public String getAdminRank(long uid) {
                return null;
            }

            @Override
            public boolean shouldRepeatSticker(MessageObject message) {
                return true;
            }

            @Override
            public boolean canPerformReply() {
                return false;
            }

            @Override
            public boolean drawingVideoPlayerContainer() {
                return false;
            }

            @Override
            public boolean needPlayMessage(ChatMessageCell cell, MessageObject messageObject,
                                           boolean muted) {
                return false;
            }

            @Override
            public boolean didPressAnimatedEmoji(ChatMessageCell cell, AnimatedEmojiSpan span) {
                return false;
            }

            @Override
            public boolean shouldShowTopicButton(ChatMessageCell cell) {
                return false;
            }

            @Override
            public boolean shouldShowDialogButton(ChatMessageCell cell) {
                return false;
            }

            @Override
            public boolean doNotShowLoadingReply(MessageObject msg) {
                return true;
            }

            @Override
            public boolean isReplyOrSelf() {
                return false;
            }

            @Override
            public void videoTimerReached() {
            }
        };

    public QuantaBookmarksPage(long dialogId, int account, String title) {
        this.dialogId = dialogId;
        this.account = account;
        this.title = title;
    }

    public static void open(Object clientFragment, long dialogId, int account) {
        MessagesController messagesController = MessagesController.getInstance(account);
        String chatName;
        if (DialogObject.isUserDialog(dialogId)) {
            TLGen_User user = messagesController.getUser(dialogId);
            chatName = user != null && user.first_name != null ? user.first_name : QuantaStrings.getString(QuantaStrings.FALLBACK_USER_NAME, "User");
        } else {
            TLGen_Chat chat = messagesController.getChat(-dialogId);
            chatName = chat != null && chat.title != null ? chat.title : QuantaStrings.getString(QuantaStrings.FALLBACK_CHAT_NAME, "Chat");
        }
        QuantaBookmarksPage page = new QuantaBookmarksPage(dialogId, account, chatName);
        page.setCurrentAccount(account);
        ((BaseFragment) clientFragment).presentFragment(page);
    }

    @Override
    public String getTitle() {
        return title;
    }

    @Override
    public View createView(Context context) {
        this.context = context;
        try {
            QuantaBookmarksHelper.init(context);
            sharedResources = new ChatMessageSharedResources(context);
            loadMessages();
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNative", "bookmarks load failed", t);
        }
        View root = super.createView(context);
        try {
            Drawable wallpaper = Theme.getCachedWallpaper();
            if (wallpaper != null && wallpaper.getConstantState() != null) {
                root.setBackground(wallpaper.getConstantState().newDrawable().mutate());
            } else if (wallpaper == null) {
                root.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray));
            }
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaBookmarksPage", "createView: caught Throwable", ignored);
        }
        try {
            Object listView = findListView();
            if (listView != null) {
                Object layoutManager = listView.getClass()
                    .getMethod("getLayoutManager").invoke(listView);
                if (layoutManager != null) {
                    layoutManager.getClass().getMethod("setStackFromEnd", boolean.class)
                        .invoke(layoutManager, false);
                }
            }
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaBookmarksPage", "createView: caught Throwable", ignored);
        }
        updateSubtitle();
        return root;
    }

    @Override
    public void onResume() {
        super.onResume();
        updateSubtitle();
    }

    @Override
    public void onFragmentDestroy() {
        messages.clear();
        messageIds.clear();
        containers.clear();
        sharedResources = null;
        context = null;
        adapter = null;
        super.onFragmentDestroy();
    }

    private Object findListView() {
        Class<?> cls = getClass();
        while (cls != null) {
            try {
                java.lang.reflect.Field field = cls.getDeclaredField("listView");
                field.setAccessible(true);
                return field.get(this);
            } catch (NoSuchFieldException e) {
                cls = cls.getSuperclass();
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaBookmarksPage", "findListView: caught Throwable", t);
                return null;
            }
        }
        return null;
    }

    private void loadMessages() {
        try {
            MessagesStorage storage = MessagesStorage.getInstance(account);
            int[] ids = QuantaBookmarksHelper.getBookmarkedMessageIds(account, dialogId);
            messages.clear();
            messageIds.clear();
            for (int msgId : ids) {
                try {
                    TLRPC.Message message = storage.getMessage(dialogId, msgId);
                    if (message != null) {
                        messages.add(new MessageObject(account, message, false, true));
                        messageIds.add(msgId);
                    }
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.e("QuantaNative",
                        "bookmarks load msg " + msgId + " failed", t);
                }
            }
            if (adapter != null) {
                adapter.update(true);
            }
            updateSubtitle();
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNative", "bookmarks loadMessages failed", t);
        }
    }

    private void updateSubtitle() {
        try {
            java.lang.reflect.Field field = null;
            Class<?> cls = getClass();
            while (cls != null && field == null) {
                try {
                    field = cls.getDeclaredField("actionBar");
                } catch (NoSuchFieldException e) {
                    cls = cls.getSuperclass();
                }
            }
            if (field == null) {
                return;
            }
            field.setAccessible(true);
            Object bar = field.get(this);
            if (bar != null) {
                bar.getClass().getMethod("setSubtitle", CharSequence.class).invoke(bar,
                    QuantaStrings.getString(QuantaStrings.BOOKMARKS_COUNT, "Bookmarks")
                        + " (" + messages.size() + "/" + QuantaBookmarksHelper.MAX_PER_CHAT + ")");
            }
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaBookmarksPage", "updateSubtitle: caught Throwable", ignored);
        }
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        this.adapter = adapter;
        try {
            adapter.setApplyBackground(false);
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaBookmarksPage", "fillItems: caught Throwable", ignored);
        }
        Context ctx = context != null ? context : getParentActivity();
        if (messages.isEmpty() || ctx == null) {
            return;
        }
        for (int i = 0; i < messages.size(); i++) {
            try {
                final MessageObject messageObject = messages.get(i);
                final int msgId = messageIds.get(i);
                FrameLayout container = containers.get(msgId);
                if (container == null) {
                    container = new FrameLayout(ctx);
                    final ChatMessageCell cell =
                        new ChatMessageCell(ctx, account, false, sharedResources, null);
                    cell.setMessageObject(messageObject, null, true, true, false);
                    cell.setDelegate(cellDelegate);
                    container.addView(cell, LayoutHelper.createFrame(-1, -2));
                    container.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View view) {
                            showBookmarkMenu(cell, messageObject, msgId);
                        }
                    });
                    container.setBackground(Theme.getSelectorDrawable(false));
                    containers.put(msgId, container);
                }
                UItem item = UItem.asCustom(container);
                item.transparent = true;
                items.add(item);
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaBookmarksPage", "fillItems: caught Throwable", ignored);
            }
        }
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
    }

    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }

    private void bulletin(String text, String rawName) {
        try {
            BulletinFactory.of(this)
                .createSimpleBulletin(QuantaBookmarksHelper.resId("QuantaBookmarksPage", "raw", rawName), text).show();
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNative", "bookmarks bulletin failed", t);
        }
    }

    private void openBookmarkedMessage(int messageId) {
        try {
            Bundle bundle = new Bundle();
            if (DialogObject.isEncryptedDialog(dialogId)) {
                bundle.putInt("enc_id", DialogObject.getEncryptedChatId(dialogId));
            } else if (DialogObject.isUserDialog(dialogId)) {
                bundle.putLong("user_id", dialogId);
            } else {
                bundle.putLong("chat_id", -dialogId);
            }
            bundle.putInt("message_id", messageId);
            presentFragment(new ChatActivity(bundle), true);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNative", "bookmarks open message failed", t);
        }
    }

    private void showBookmarkMenu(final ChatMessageCell cell, final MessageObject messageObject,
                                  final int msgId) {
        try {
            Activity activity = getParentActivity();
            if (activity == null) {
                return;
            }
            ActionBarPopupWindow.ActionBarPopupWindowLayout popupLayout =
                new ActionBarPopupWindow.ActionBarPopupWindowLayout(activity,
                    QuantaBookmarksHelper.resId("QuantaBookmarksPage", "drawable", "popup_fixed_alert"), getResourceProvider(), 0);
            popupLayout.setMinimumWidth(AndroidUtilities.dp(200));
            popupLayout.setBackgroundColor(
                Theme.getColor(Theme.key_actionBarDefaultSubmenuBackground));
            final ActionBarPopupWindow[] popup = new ActionBarPopupWindow[1];
            addMenuItem(activity, popupLayout, popup,
                QuantaStrings.getString(QuantaStrings.SHOW_IN_CHAT, "Show in Chat"),
                QuantaBookmarksHelper.resId("QuantaBookmarksPage", "drawable", "msg_openin"), new Runnable() {
                    @Override
                    public void run() {
                        openBookmarkedMessage(msgId);
                    }
                });
            if (messageObject.messageOwner != null
                    && messageObject.messageOwner.message != null
                    && !messageObject.messageOwner.message.isEmpty()) {
                addMenuItem(activity, popupLayout, popup,
                    QuantaStrings.getString(QuantaStrings.COPY, "Copy"),
                    QuantaBookmarksHelper.resId("QuantaBookmarksPage", "drawable", "msg_copy"), new Runnable() {
                        @Override
                        public void run() {
                            AndroidUtilities.addToClipboard(
                                messageObject.messageOwner.message);
                            bulletin(QuantaStrings.getString(QuantaStrings.TEXT_COPIED, "Text copied"), "copy");
                        }
                    });
            }
            addMenuItem(activity, popupLayout, popup,
                QuantaStrings.getString(QuantaStrings.REMOVE_BOOKMARK, "Remove Bookmark"),
                QuantaBookmarksHelper.resId("QuantaBookmarksPage", "drawable", "msg_unfave"), new Runnable() {
                    @Override
                    public void run() {
                        removeBookmark(msgId);
                    }
                });
            popup[0] = new ActionBarPopupWindow(popupLayout, -2, -2);
            popup[0].setOutsideTouchable(true);
            popup[0].setClippingEnabled(true);
            popup[0].setAnimationStyle(QuantaBookmarksHelper.resId("QuantaBookmarksPage", "style", "PopupContextAnimation"));
            popup[0].setFocusable(true);
            popupLayout.setFitItems(true);
            int[] location = new int[2];
            cell.getLocationInWindow(location);
            popup[0].showAtLocation(cell, Gravity.TOP | Gravity.LEFT, location[0], location[1]);
            popup[0].dimBehind();
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNative", "bookmarks menu failed", t);
        }
    }

    private void addMenuItem(Activity activity,
                             ActionBarPopupWindow.ActionBarPopupWindowLayout popupLayout,
                             final ActionBarPopupWindow[] popup, String text, int icon,
                             final Runnable action) {
        ActionBarMenuSubItem item =
            org.telegram.ui.ActionBar.ActionBarMenuItem.addItem(
                popupLayout, icon, text, false, getResourceProvider());
        item.setMinimumWidth(AndroidUtilities.dp(200));
        item.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                if (popup[0] != null) {
                    popup[0].dismiss();
                }
                action.run();
            }
        });
    }

    private void removeBookmark(int msgId) {
        QuantaLog.i("QuantaBookmarksPage", "[bookmarks] remove tap msg=" + msgId
            + " count=" + messages.size());
        try {
            boolean removed = QuantaBookmarksHelper.removeBookmarks(account, dialogId,
                new int[]{msgId});
            for (int i = messageIds.size() - 1; i >= 0; i--) {
                if (messageIds.get(i) == msgId) {
                    messageIds.remove(i);
                    messages.remove(i);
                }
            }
            containers.remove(msgId);
            if (adapter != null) {
                adapter.update(true);
            }
            updateSubtitle();
            bulletin(QuantaStrings.getString(QuantaStrings.BOOKMARK_REMOVED,
                "Removed from bookmarks."), "ic_delete");
            QuantaLog.i("QuantaBookmarksPage", "[bookmarks] remove ok msg=" + msgId
                + " removed=" + removed + " count=" + messages.size());
        } catch (Throwable t) {
            QuantaLog.e("QuantaBookmarksPage", "[bookmarks] remove failed msg=" + msgId, t);
        }
    }
}
