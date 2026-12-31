package com.quanta.preview;

import com.quanta.core.QuantaClient;
import com.quanta.core.QuantaLog;
import com.quanta.core.QuantaStrings;

import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;


import org.telegram.messenger.DialogObject;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBarMenuItem;
import org.telegram.ui.ActionBar.ActionBarMenuSubItem;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.INavigationLayout;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.ProfileActivity;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Map;
import java.util.WeakHashMap;

public class QuantaPreviewLock {

    private static final String logTag = "QuantaPreview";
    private static class ChatListState {
        boolean clickable;
        boolean longClickable;
    }
    private static final WeakHashMap<View, ChatListState> chatListStates =
        new WeakHashMap<View, ChatListState>();

    public static void teardown() {
        ArrayList<Map.Entry<View, ChatListState>> entries;
        synchronized (chatListStates) {
            entries = new ArrayList<Map.Entry<View, ChatListState>>(
                chatListStates.entrySet());
            chatListStates.clear();
        }
        QuantaClient.postTeardown(new Runnable() {
            @Override public void run() {
                int restored = 0;
                int skipped = 0;
                for (Map.Entry<View, ChatListState> entry : entries) {
                    View view = entry.getKey();
                    if (!view.isClickable() && !view.isLongClickable()) {
                        view.setClickable(entry.getValue().clickable);
                        view.setLongClickable(entry.getValue().longClickable);
                        restored++;
                    } else {
                        skipped++;
                    }
                }
                QuantaLog.i(logTag, "[memory] preview lock teardown restored="
                    + restored + " skipped=" + skipped);
            }
        });
    }

    private static void restoreChatList(View view) {
        ChatListState state;
        synchronized (chatListStates) {
            state = chatListStates.remove(view);
        }
        QuantaClient.restoreListeners(view);
        if (state != null && !view.isClickable() && !view.isLongClickable()) {
            view.setClickable(state.clickable);
            view.setLongClickable(state.longClickable);
            QuantaLog.i(logTag, "[memory] preview chat list restored");
        }
    }

    public static void onDispatchTouch(Object fragmentView) {
        try {
            Object chatActivity = PreviewSupport.field(fragmentView, "this$0");
            Object parentLayout = PreviewSupport.field(chatActivity, "parentLayout");
            if (parentLayout instanceof INavigationLayout && ((INavigationLayout) parentLayout).isInPreviewMode()) {
                PreviewSupport.setField(chatActivity, "allowExpandPreviewByClick", false);
            }
        } catch (Exception e) {
            QuantaLog.w(logTag, "onDispatchTouch failed", e);
        }
    }

    public static void onPreviewShown(Object fragment, Object previewFragment, Object previewMenu) {
        try {
            if (!(fragment instanceof BaseFragment) || !(previewFragment instanceof ChatActivity) || previewMenu == null) {
                return;
            }
            BaseFragment baseFragment = (BaseFragment) fragment;
            ChatActivity chatActivity = (ChatActivity) previewFragment;
            PreviewSupport.setField(chatActivity, "allowExpandPreviewByClick", false);
            Object chatListViewField = PreviewSupport.field(chatActivity, "chatListView");
            if (chatListViewField instanceof View) {
                View chatListView = (View) chatListViewField;
                synchronized (chatListStates) {
                    if (!chatListStates.containsKey(chatListView)) {
                        ChatListState state = new ChatListState();
                        state.clickable = chatListView.isClickable();
                        state.longClickable = chatListView.isLongClickable();
                        chatListStates.put(chatListView, state);
                    }
                }
                QuantaClient.captureListeners(chatListView, "preview-lock-chat-list");
                chatListView.setOnClickListener(null);
                chatListView.setOnLongClickListener(null);
                chatListView.setClickable(false);
                chatListView.setLongClickable(false);
                QuantaClient.markListenersInstalled(chatListView);
                final WeakReference<View> chatListRef =
                    new WeakReference<View>(chatListView);
                QuantaClient.registerCleanup(
                    "preview-lock-chat-list-" + System.identityHashCode(chatListView),
                    new Runnable() {
                        @Override public void run() {
                            View view = chatListRef.get();
                            if (view != null) restoreChatList(view);
                        }
                    });
            }
            long dialogId = chatActivity.getDialogId();
            addMenuItem(baseFragment, previewMenu, QuantaStrings.getString(QuantaStrings.OPEN_CHAT, "Open Chat"),
                R.drawable.msg_msgbubble3, v -> openChat(baseFragment));
            addMenuItem(baseFragment, previewMenu, QuantaStrings.getString(QuantaStrings.OPEN_PROFILE, "Open Profile"),
                R.drawable.msg_openprofile, v -> openProfile(baseFragment, dialogId));
        } catch (Exception e) {
            QuantaLog.w(logTag, "onPreviewShown failed", e);
        }
    }

    private static void addMenuItem(BaseFragment fragment, Object previewMenu, String text, int icon, View.OnClickListener listener) {
        try {
            Object linearLayoutField = PreviewSupport.field(previewMenu, "linearLayout");
            if (!(linearLayoutField instanceof ViewGroup)) {
                QuantaLog.e(logTag, "[preview] lock menu layout unavailable");
                return;
            }
            ViewGroup linearLayout = (ViewGroup) linearLayoutField;
            Theme.ResourcesProvider provider = fragment.getResourceProvider();
            ActionBarMenuSubItem item = ActionBarMenuItem.addItem(
                linearLayout, icon, text, false, provider);
            if (item == null) {
                QuantaLog.e(logTag, "[preview] lock client item unavailable");
                return;
            }
            item.setOnClickListener(listener);
            if (item.getParent() instanceof ViewGroup) {
                ((ViewGroup) item.getParent()).removeView(item);
            }
            linearLayout.addView(item, 0);
            linearLayout.requestLayout();
            QuantaClient.registerInjectedView(item, null, "preview-lock");
            QuantaLog.i(logTag, "[preview] lock client item added at top text=" + text);
        } catch (Throwable t) {
            QuantaLog.e(logTag, "[preview] lock client item failed", t);
        }
    }

    private static void openChat(BaseFragment fragment) {
        try {
            INavigationLayout layout = fragment.getParentLayout();
            if (layout != null) {
                Object preview = PreviewSupport.field(layout, "previewFragment");
                PreviewSupport.setField(preview, "allowExpandPreviewByClick", true);
                Object chatList = PreviewSupport.field(preview, "chatListView");
                if (chatList instanceof View) restoreChatList((View) chatList);
                layout.expandPreviewFragment();
            }
        } catch (Exception e) {
            QuantaLog.w(logTag, "openChat failed", e);
        }
    }

    private static void openProfile(BaseFragment fragment, long dialogId) {
        try {
            INavigationLayout layout = fragment.getParentLayout();
            if (layout != null) {
                Object preview = PreviewSupport.field(layout, "previewFragment");
                Object chatList = PreviewSupport.field(preview, "chatListView");
                if (chatList instanceof View) restoreChatList((View) chatList);
                layout.finishPreviewFragment();
            }
            Bundle args = new Bundle();
            if (DialogObject.isUserDialog(dialogId)) {
                args.putLong("user_id", dialogId);
            } else {
                args.putLong("chat_id", -dialogId);
            }
            fragment.presentFragment(new ProfileActivity(args));
        } catch (Exception e) {
            QuantaLog.w(logTag, "openProfile failed", e);
        }
    }
}
