package com.quanta.preview;

import com.quanta.core.QuantaClient;
import com.quanta.core.QuantaLog;
import com.quanta.core.QuantaStrings;


import static org.telegram.ui.Components.LayoutHelper.createLinear;

import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;


import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.R;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.messenger.VideoEditedInfo;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBarMenuSubItem;
import org.telegram.ui.ActionBar.ActionBarPopupWindow;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Set;
import java.util.WeakHashMap;

public class QuantaPreviewSendButton {

    private static final String logTag = "QuantaPreviewSendButton";
    private static final Set<Object> added = Collections.newSetFromMap(new WeakHashMap<Object, Boolean>());

    public static void teardown() {
        int count = added.size();
        added.clear();
        QuantaLog.i(logTag, "[memory] preview send teardown added=" + count);
    }

    public static void addSendButton(Object previewView, Object chatActivity) {
        if (previewView == null || chatActivity == null || added.contains(previewView)) {
            return;
        }
        final java.lang.ref.WeakReference<Object> previewRef =
            new java.lang.ref.WeakReference<Object>(previewView);
        final java.lang.ref.WeakReference<Object> chatRef =
            new java.lang.ref.WeakReference<Object>(chatActivity);
        QuantaClient.postDelayed(() -> {
            Object preview = previewRef.get();
            Object chat = chatRef.get();
            if (preview != null && chat != null) {
                addButtonNow(preview, chat);
            } else {
                QuantaLog.i(logTag,
                    "[memory] preview send skipped, client gone");
            }
        }, 100);
    }

    private static void addButtonNow(Object previewView, Object chatActivity) {
        try {
            if (added.contains(previewView)) {
                return;
            }
            Object params = PreviewSupport.field(previewView, "messagePreviewParams");
            Object webpage = PreviewSupport.field(params, "webpage");
            Object photo = PreviewSupport.field(webpage, "photo");
            Object document = PreviewSupport.field(webpage, "document");
            if (photo == null && document == null) {
                return;
            }
            boolean isVideo = Boolean.TRUE.equals(PreviewSupport.field(params, "isVideo"));
            Object resourcesProviderField = PreviewSupport.field(previewView, "resourcesProvider");
            if (!(resourcesProviderField instanceof Theme.ResourcesProvider)) {
                return;
            }
            Theme.ResourcesProvider resourcesProvider = (Theme.ResourcesProvider) resourcesProviderField;
            ActionBarPopupWindow.ActionBarPopupWindowLayout menu = findMenu((View) previewView);
            if (menu == null) {
                return;
            }
            Object linearLayoutField = PreviewSupport.field(menu, "linearLayout");
            if (!(linearLayoutField instanceof ViewGroup)) {
                return;
            }
            ViewGroup linearLayout = (ViewGroup) linearLayoutField;
            String label = document == null ? QuantaStrings.getString(QuantaStrings.SEND_PHOTO, "Send Photo")
                : isVideo ? QuantaStrings.getString(QuantaStrings.SEND_VIDEO, "Send Video")
                : QuantaStrings.getString(QuantaStrings.SEND_FILE, "Send File");
            ActionBarMenuSubItem button = org.telegram.ui.ActionBar.ActionBarMenuItem.addItem(
                menu, R.drawable.msg_send, label, false, resourcesProvider);
            final java.lang.ref.WeakReference<Object> previewRef =
                new java.lang.ref.WeakReference<Object>(previewView);
            final java.lang.ref.WeakReference<Object> chatRef =
                new java.lang.ref.WeakReference<Object>(chatActivity);
            button.setOnClickListener(v -> {
                Object preview = previewRef.get();
                Object chat = chatRef.get();
                if (preview != null && chat != null) {
                    sendMedia(preview, chat, webpage, photo, document,
                        isVideo);
                }
            });
            int index = applyChangesIndex(linearLayout);
            if (index >= 0 && button.getParent() instanceof ViewGroup) {
                ((ViewGroup) button.getParent()).removeView(button);
                linearLayout.addView(button, index, createLinear(-1, 48));
            }
            linearLayout.requestLayout();
            added.add(previewView);
            QuantaClient.registerInjectedView(button, null, "preview-send");
            QuantaLog.i(logTag, "[memory] preview send client item added");
        } catch (Throwable t) {
            QuantaLog.e(logTag, "addButtonNow failed", t);
        }
    }

    private static int applyChangesIndex(ViewGroup linearLayout) {
        String target = LocaleController.getString(R.string.ApplyChanges);
        for (int i = 0; i < linearLayout.getChildCount(); i++) {
            Object textViewField = PreviewSupport.field(linearLayout.getChildAt(i), "textView");
            if (textViewField instanceof TextView && target.contentEquals(((TextView) textViewField).getText())) {
                return i;
            }
        }
        return -1;
    }

    private static ActionBarPopupWindow.ActionBarPopupWindowLayout findMenu(View view) {
        if (view instanceof ActionBarPopupWindow.ActionBarPopupWindowLayout) {
            return (ActionBarPopupWindow.ActionBarPopupWindowLayout) view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                ActionBarPopupWindow.ActionBarPopupWindowLayout found = findMenu(group.getChildAt(i));
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static void sendMedia(Object previewView, Object chatActivity, Object webpage, Object photo, Object document, boolean isVideo) {
        try {
            if (!(chatActivity instanceof org.telegram.ui.ChatActivity)) {
                return;
            }
            org.telegram.ui.ChatActivity chat = (org.telegram.ui.ChatActivity) chatActivity;
            if (chat.getDialogId() == 0) {
                return;
            }
            Object replyToMsg = replyValue(chat, "getReplyMessage", "replyingMessageObject");
            Object replyToTopMsg = replyValue(chat, "getThreadMessage", "threadMessageObject");
            if (replyToTopMsg == null) {
                replyToTopMsg = replyValue(chat, "getReplyTopMessage", "replyingTopMessage");
            }
            Object params = sendParams(photo, document, isVideo, chat.getDialogId(), webpage, replyToMsg, replyToTopMsg);
            if (params == null) {
                return;
            }
            SendMessagesHelper.getInstance(((BaseFragment) chat).getCurrentAccount()).sendMessage((SendMessagesHelper.SendMessageParams) params);
            previewView.getClass().getMethod("dismiss", boolean.class).invoke(previewView, true);
        } catch (Throwable t) {
            QuantaLog.e(logTag, "sendMedia failed", t);
        }
    }

    private static Object sendParams(Object photo, Object document, boolean isVideo, long dialogId, Object webpage, Object replyToMsg, Object replyToTopMsg) throws ReflectiveOperationException {
        Class<?> paramsClass = SendMessagesHelper.SendMessageParams.class;
        if (document != null && (isVideo || photo == null)) {
            if (!(document instanceof TLRPC.TL_document)) {
                return null;
            }
            Method of = paramsClass.getMethod("of", TLRPC.TL_document.class, VideoEditedInfo.class, String.class, long.class,
                MessageObject.class, MessageObject.class, String.class, ArrayList.class, TLRPC.ReplyMarkup.class, HashMap.class,
                boolean.class, int.class, int.class, int.class, Object.class, MessageObject.SendAnimationData.class, boolean.class, boolean.class);
            return of.invoke(null, document, null, null, dialogId, replyToMsg, replyToTopMsg, null, null, null, null,
                true, 0, 0, 0, webpage, null, false, false);
        }
        if (photo instanceof TLRPC.TL_photo) {
            Method of = paramsClass.getMethod("of", TLRPC.TL_photo.class, String.class, long.class,
                MessageObject.class, MessageObject.class, String.class, ArrayList.class, TLRPC.ReplyMarkup.class, HashMap.class,
                boolean.class, int.class, int.class, int.class, Object.class, boolean.class, boolean.class);
            return of.invoke(null, photo, null, dialogId, replyToMsg, replyToTopMsg, null, null, null, null,
                true, 0, 0, 0, webpage, false, false);
        }
        return null;
    }

    private static Object replyValue(Object target, String getter, String fieldName) {
        for (Class<?> type = target.getClass(); type != null; type = type.getSuperclass()) {
            try {
                Method method = type.getDeclaredMethod(getter);
                method.setAccessible(true);
                Object value = method.invoke(target);
                if (value != null) {
                    return value;
                }
                break;
            } catch (ReflectiveOperationException ignored) {
            }
        }
        return PreviewSupport.field(target, fieldName);
    }
}
