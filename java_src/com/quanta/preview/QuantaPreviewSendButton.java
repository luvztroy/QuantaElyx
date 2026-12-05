package com.quanta.preview;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import com.quanta.core.QuantaStrings;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Set;
import java.util.WeakHashMap;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

public class QuantaPreviewSendButton {

    private static final Set<Object> added = Collections.newSetFromMap(new WeakHashMap<Object, Boolean>());

    public static void addSendButton(Object previewView, Object chatActivity) {
        try {
            if (previewView == null || chatActivity == null || added.contains(previewView)) {
                return;
            }
            Handler handler = new Handler(Looper.getMainLooper());
            handler.postDelayed(new AddRunnable(previewView, chatActivity), 100);
        } catch (Throwable t) {
        }
    }

    private static class AddRunnable implements Runnable {
        private final Object previewView;
        private final Object chatActivity;

        AddRunnable(Object previewView, Object chatActivity) {
            this.previewView = previewView;
            this.chatActivity = chatActivity;
        }

        @Override
        public void run() {
            addButtonNow(previewView, chatActivity);
        }
    }

    private static void addButtonNow(Object previewView, Object chatActivity) {
        try {
            if (previewView == null || chatActivity == null || added.contains(previewView)) {
                return;
            }
            Object params = getField(previewView, "messagePreviewParams");
            if (params == null) {
                return;
            }
            Object webpage = getField(params, "webpage");
            if (webpage == null) {
                return;
            }
            Object photo = getField(webpage, "photo");
            Object document = getField(webpage, "document");
            if (photo == null && document == null) {
                return;
            }
            boolean isVideo = getBooleanField(params, "isVideo");
            Context context = ((View) previewView).getContext();
            Object resourcesProvider = getField(previewView, "resourcesProvider");
            if (!(resourcesProvider instanceof Theme.ResourcesProvider)) {
                return;
            }
            View button = makeButton(context, (Theme.ResourcesProvider) resourcesProvider, document != null, isVideo);
            if (button == null) {
                return;
            }
            button.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    sendMedia(previewView, chatActivity, webpage, isVideo);
                }
            });
            View menu = findMenu((View) previewView);
            if (menu == null) {
                return;
            }
            ViewGroup linearLayout = (ViewGroup) getField(menu, "linearLayout");
            if (linearLayout == null) {
                return;
            }
            int index = applyChangesIndex(linearLayout);
            if (index >= 0) {
                linearLayout.addView(button, index, LayoutHelper.createLinear(-1, 48));
            } else {
                linearLayout.addView(button, LayoutHelper.createLinear(-1, 48));
            }
            linearLayout.requestLayout();
            added.add(previewView);
        } catch (Throwable t) {
        }
    }

    private static int applyChangesIndex(ViewGroup linearLayout) {
        try {
            String target = applyChangesText();
            if (target == null) {
                return -1;
            }
            for (int i = 0; i < linearLayout.getChildCount(); i++) {
                View child = linearLayout.getChildAt(i);
                if (child == null) {
                    continue;
                }
                Object textView = getField(child, "textView");
                if (textView instanceof TextView) {
                    CharSequence text = ((TextView) textView).getText();
                    if (text != null && target.equals(text.toString())) {
                        return i;
                    }
                }
            }
        } catch (Throwable t) {
        }
        return -1;
    }

    private static String applyChangesText() {
        try {
            Class<?> rString = Class.forName("org.telegram.messenger.R$string");
            int id = rString.getField("ApplyChanges").getInt(null);
            Class<?> localeController = Class.forName("org.telegram.messenger.LocaleController");
            Method getString = localeController.getMethod("getString", int.class);
            Object text = getString.invoke(null, id);
            if (text instanceof String) {
                return (String) text;
            }
        } catch (Throwable t) {
        }
        return null;
    }

    private static View makeButton(Context context, Theme.ResourcesProvider resourcesProvider, boolean hasDocument, boolean isVideo) {
        try {
            Class<?> itemClass = Class.forName("org.telegram.ui.ActionBar.ActionBarMenuSubItem");
            Constructor<?> ctor = itemClass.getConstructor(Context.class, boolean.class, boolean.class, Theme.ResourcesProvider.class);
            Object button = ctor.newInstance(context, false, false, resourcesProvider);
            String label;
            if (hasDocument) {
                if (isVideo) {
                    label = QuantaStrings.get("send_video", "Send Video");
                } else {
                    label = QuantaStrings.get("send_file", "Send File");
                }
            } else {
                label = QuantaStrings.get("send_photo", "Send Photo");
            }
            Method setTextAndIcon = itemClass.getMethod("setTextAndIcon", CharSequence.class, int.class);
            setTextAndIcon.invoke(button, label, drawableId("msg_send"));
            ((View) button).setVisibility(View.VISIBLE);
            return (View) button;
        } catch (Throwable t) {
            return null;
        }
    }

    private static View findMenu(View view) {
        try {
            if (view instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) view;
                for (int i = 0; i < group.getChildCount(); i++) {
                    View child = group.getChildAt(i);
                    if (child == null) {
                        continue;
                    }
                    if (child.getClass().getSimpleName().contains("ActionBarPopupWindowLayout")) {
                        return child;
                    }
                    View found = findMenu(child);
                    if (found != null) {
                        return found;
                    }
                }
            }
        } catch (Throwable t) {
        }
        return null;
    }

    private static void sendMedia(Object previewView, Object chatActivity, Object webpage, boolean isVideo) {
        try {
            long dialogId = getLongField(chatActivity, "dialog_id");
            if (dialogId == 0) {
                return;
            }
            int account = getIntField(chatActivity, "currentAccount");
            if (account < 0) {
                account = selectedAccount();
            }
            Object photo = getField(webpage, "photo");
            Object document = getField(webpage, "document");
            Object replyToMsg = replyValue(chatActivity, "getReplyMessage", "replyingMessageObject");
            Object replyToTopMsg = replyValue(chatActivity, "getThreadMessage", "threadMessageObject");
            if (replyToTopMsg == null) {
                replyToTopMsg = replyValue(chatActivity, "getReplyTopMessage", "replyingTopMessage");
            }
            Object params = null;
            if (isVideo && document != null) {
                params = documentParams(document, dialogId, webpage, replyToMsg, replyToTopMsg);
            } else if (photo != null) {
                params = photoParams(photo, dialogId, webpage, replyToMsg, replyToTopMsg);
            } else if (document != null) {
                params = documentParams(document, dialogId, webpage, replyToMsg, replyToTopMsg);
            }
            if (params == null) {
                return;
            }
            Object helper = sendHelper(account);
            if (helper == null) {
                return;
            }
            Class<?> paramsClass = Class.forName("org.telegram.messenger.SendMessagesHelper$SendMessageParams");
            Method sendMessage = helper.getClass().getMethod("sendMessage", paramsClass);
            sendMessage.invoke(helper, params);
            try {
                Method dismiss = previewView.getClass().getMethod("dismiss", boolean.class);
                dismiss.invoke(previewView, true);
            } catch (Throwable t) {
            }
        } catch (Throwable t) {
        }
    }

    private static Object documentParams(Object document, long dialogId, Object webpage, Object replyToMsg, Object replyToTopMsg) {
        try {
            Class<?> documentClass = Class.forName("org.telegram.tgnet.TLRPC$TL_document");
            if (!documentClass.isInstance(document)) {
                return null;
            }
            Class<?> paramsClass = Class.forName("org.telegram.messenger.SendMessagesHelper$SendMessageParams");
            Class<?>[] types = new Class<?>[] {
                documentClass,
                Class.forName("org.telegram.messenger.VideoEditedInfo"),
                String.class, long.class,
                Class.forName("org.telegram.messenger.MessageObject"),
                Class.forName("org.telegram.messenger.MessageObject"),
                String.class, ArrayList.class,
                Class.forName("org.telegram.tgnet.TLRPC$ReplyMarkup"),
                HashMap.class,
                boolean.class, int.class, int.class, int.class, Object.class,
                Class.forName("org.telegram.messenger.MessageObject$SendAnimationData"),
                boolean.class, boolean.class
            };
            Method of = paramsClass.getMethod("of", types);
            Object[] args = new Object[] {
                document, null, null, dialogId, replyToMsg, replyToTopMsg, null, null, null, null,
                true, 0, 0, 0, webpage, null, false, false
            };
            return of.invoke(null, args);
        } catch (Throwable t) {
            return null;
        }
    }

    private static Object photoParams(Object photo, long dialogId, Object webpage, Object replyToMsg, Object replyToTopMsg) {
        try {
            Class<?> photoClass = Class.forName("org.telegram.tgnet.TLRPC$TL_photo");
            if (!photoClass.isInstance(photo)) {
                return null;
            }
            Class<?> paramsClass = Class.forName("org.telegram.messenger.SendMessagesHelper$SendMessageParams");
            Class<?>[] types = new Class<?>[] {
                photoClass, String.class, long.class,
                Class.forName("org.telegram.messenger.MessageObject"),
                Class.forName("org.telegram.messenger.MessageObject"),
                String.class, ArrayList.class,
                Class.forName("org.telegram.tgnet.TLRPC$ReplyMarkup"),
                HashMap.class,
                boolean.class, int.class, int.class, int.class, Object.class,
                boolean.class, boolean.class
            };
            Method of = paramsClass.getMethod("of", types);
            Object[] args = new Object[] {
                photo, null, dialogId, replyToMsg, replyToTopMsg, null, null, null, null,
                true, 0, 0, 0, webpage, false, false
            };
            return of.invoke(null, args);
        } catch (Throwable t) {
            return null;
        }
    }

    private static Object sendHelper(int account) {
        try {
            Class<?> helperClass = Class.forName("org.telegram.messenger.SendMessagesHelper");
            Method getInstance = helperClass.getMethod("getInstance", int.class);
            return getInstance.invoke(null, account);
        } catch (Throwable t) {
            return null;
        }
    }

    private static int selectedAccount() {
        try {
            Class<?> userConfig = Class.forName("org.telegram.messenger.UserConfig");
            Field field = userConfig.getField("selectedAccount");
            return field.getInt(null);
        } catch (Throwable t) {
            return 0;
        }
    }

    private static int drawableId(String name) {
        try {
            Class<?> rDrawable = Class.forName("org.telegram.messenger.R$drawable");
            return rDrawable.getField(name).getInt(null);
        } catch (Throwable t) {
            return 0;
        }
    }

    private static Object getField(Object target, String name) {
        try {
            if (target == null) {
                return null;
            }
            Class<?> cls = target.getClass();
            while (cls != null) {
                try {
                    Field field = cls.getDeclaredField(name);
                    field.setAccessible(true);
                    return field.get(target);
                } catch (NoSuchFieldException e) {
                }
                cls = cls.getSuperclass();
            }
        } catch (Throwable t) {
        }
        return null;
    }

    private static Object callMethod(Object target, String name) {
        try {
            if (target == null) {
                return null;
            }
            Class<?> cls = target.getClass();
            while (cls != null) {
                try {
                    Method method = cls.getDeclaredMethod(name);
                    method.setAccessible(true);
                    return method.invoke(target);
                } catch (NoSuchMethodException e) {
                }
                cls = cls.getSuperclass();
            }
        } catch (Throwable t) {
        }
        return null;
    }

    private static Object replyValue(Object target, String getter, String field) {
        Object value = callMethod(target, getter);
        if (value != null) {
            return value;
        }
        return getField(target, field);
    }

    private static boolean getBooleanField(Object target, String name) {
        try {
            Object value = getField(target, name);
            if (value instanceof Boolean) {
                return ((Boolean) value).booleanValue();
            }
        } catch (Throwable t) {
        }
        return false;
    }

    private static long getLongField(Object target, String name) {
        try {
            Object value = getField(target, name);
            if (value instanceof Number) {
                return ((Number) value).longValue();
            }
        } catch (Throwable t) {
        }
        return 0;
    }

    private static int getIntField(Object target, String name) {
        try {
            Object value = getField(target, name);
            if (value instanceof Number) {
                return ((Number) value).intValue();
            }
        } catch (Throwable t) {
        }
        return -1;
    }
}
