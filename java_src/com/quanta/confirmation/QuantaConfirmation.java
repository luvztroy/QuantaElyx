package com.quanta.confirmation;

import android.content.Context;
import android.util.Log;
import android.view.View;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class QuantaConfirmation {
    private static final String TAG = "QuantaConfirmation";

    private static List<Object> pendingParams = new ArrayList<>();
    private static String pendingGroupId = null;
    private static boolean isResending = false;

    private static boolean forwardSuppressNext = false;
    private static boolean recordPausedForConfirm = false;

    private static Object getField(Object obj, String name) {
        Class<?> c = obj.getClass();
        while (c != null) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(obj);
            } catch (Exception ignored) {}
            c = c.getSuperclass();
        }
        return null;
    }

    private static Object call(Object obj, String name, Class<?>[] types, Object[] args) {
        try {
            Method m = obj.getClass().getMethod(name, types);
            m.setAccessible(true);
            return m.invoke(obj, args);
        } catch (Exception e) {
            return null;
        }
    }

    private static boolean getSetting(Map<String, Boolean> settings, String key) {
        if (settings == null) return false;
        Boolean v = settings.get(key);
        return v != null && v;
    }

    private static Context getParentContext() {
        Object fragment = getLastFragment();
        if (fragment == null) return null;
        Object parentActivity = call(fragment, "getParentActivity", new Class[0], new Object[0]);
        return parentActivity instanceof Context ? (Context) parentActivity : null;
    }

    private static Object buttonListener(Class<?> iface, final Runnable action) {
        return java.lang.reflect.Proxy.newProxyInstance(
            iface.getClassLoader(),
            new Class[]{iface},
            new java.lang.reflect.InvocationHandler() {
                @Override
                public Object invoke(Object proxy, Method method, Object[] args) {
                    action.run();
                    return null;
                }
            });
    }

    public static boolean onBeforeSendMessage(Object param, Map<String, Boolean> settings) {
        if (isResending) return false;
        try {
            Object[] args = (Object[]) getField(param, "args");
            if (args == null || args.length < 1) return false;
            Object sendParams = args[0];
            if (sendParams == null) return false;

            Object paramsMap = getField(sendParams, "params");
            String groupId = null;
            boolean isGroupFinal = false;
            if (paramsMap instanceof Map) {
                Object gid = ((Map<?, ?>) paramsMap).get("groupId");
                if (gid != null) groupId = gid.toString();
                Object fin = ((Map<?, ?>) paramsMap).get("final");
                isGroupFinal = "1".equals(fin != null ? fin.toString() : null);
            }

            String msgText = (String) getField(sendParams, "message");
            boolean isCommand = msgText != null && msgText.trim().startsWith("/");

            boolean isPhoto = getField(sendParams, "photo") != null;
            Object doc = getField(sendParams, "document");

            boolean isSticker = false;
            boolean isVoice = false;
            boolean isRoundVideo = false;
            boolean isVideoFile = false;
            boolean isGif = false;
            boolean isGenericDocument = false;

            if (doc != null) {
                Object attributes = getField(doc, "attributes");
                boolean hasAnimated = false;
                boolean hasSticker = false;
                if (attributes != null) {
                    int size = (int) call(attributes, "size", new Class[0], new Object[0]);
                    for (int i = 0; i < size; i++) {
                        Object attr = call(attributes, "get", new Class[]{int.class}, new Object[]{i});
                        if (attr == null) continue;
                        String clsName = attr.getClass().getName();
                        if (clsName.contains("TL_documentAttributeSticker")) {
                            hasSticker = true;
                        } else if (clsName.contains("TL_documentAttributeAudio")) {
                            Object voice = getField(attr, "voice");
                            if (voice instanceof Boolean && (Boolean) voice) isVoice = true;
                        } else if (clsName.contains("TL_documentAttributeAnimated")) {
                            hasAnimated = true;
                        } else if (clsName.contains("TL_documentAttributeVideo")) {
                            Object round = getField(attr, "round_message");
                            if (round instanceof Boolean && (Boolean) round) {
                                isRoundVideo = true;
                            } else {
                                isVideoFile = true;
                            }
                        }
                    }
                }
                if (hasSticker) {
                    isSticker = true;
                    isRoundVideo = false;
                    isVideoFile = false;
                } else if (hasAnimated) {
                    isGif = true;
                    isVideoFile = false;
                }
                if (!isSticker && !isVoice && !isRoundVideo && !isVideoFile && !isGif) {
                    isGenericDocument = true;
                }
            }

            boolean anyEnabled = getSetting(settings, "confirm_stickers") ||
                    getSetting(settings, "confirm_commands") ||
                    getSetting(settings, "confirm_round_video") ||
                    getSetting(settings, "confirm_video_file") ||
                    getSetting(settings, "confirm_photo") ||
                    getSetting(settings, "confirm_document") ||
                    getSetting(settings, "confirm_gif") ||
                    getSetting(settings, "confirm_voice");
            if (!anyEnabled) return false;

            boolean shouldConfirm = false;
            String messageType = "";
            if (isCommand && getSetting(settings, "confirm_commands")) {
                shouldConfirm = true;
                messageType = "command";
            } else if (isPhoto && getSetting(settings, "confirm_photo")) {
                shouldConfirm = true;
                messageType = "photo";
            } else if (isSticker && getSetting(settings, "confirm_stickers")) {
                shouldConfirm = true;
                messageType = "sticker";
            } else if (isVoice && getSetting(settings, "confirm_voice")) {
                shouldConfirm = true;
                messageType = "voice message";
            } else if (isRoundVideo && getSetting(settings, "confirm_round_video")) {
                shouldConfirm = true;
                messageType = "round video message";
            } else if (isVideoFile && getSetting(settings, "confirm_video_file")) {
                shouldConfirm = true;
                messageType = "video file";
            } else if (isGif && getSetting(settings, "confirm_gif")) {
                shouldConfirm = true;
                messageType = "GIF";
            } else if (isGenericDocument && getSetting(settings, "confirm_document")) {
                shouldConfirm = true;
                messageType = "file";
            }

            if (!shouldConfirm) return false;

            try {
                Method setResult = param.getClass().getMethod("setResult", Object.class);
                setResult.invoke(param, (Object) null);
            } catch (Exception ignored) {}

            if (isCommand) {
                pendingParams.add(param);
                showConfirmationDialog("command");
                return true;
            }

            if (groupId != null && !groupId.equals("0")) {
                if (pendingGroupId != null && !groupId.equals(pendingGroupId)) {
                    resetPending();
                }
                pendingGroupId = groupId;
                pendingParams.add(param);
                if (isGroupFinal) {
                    int count = pendingParams.size();
                    if (count > 1) {
                        if (isPhoto) messageType = "photos";
                        else if (isVideoFile) messageType = "video files";
                        else if (isRoundVideo) messageType = "round video messages";
                        else if (isGenericDocument) messageType = "files";
                    }
                    showConfirmationDialog(count + " " + messageType);
                }
                return true;
            } else {
                pendingParams.add(param);
                showConfirmationDialog(messageType);
                return true;
            }
        } catch (Exception e) {
            Log.w(TAG, "onBeforeSendMessage failed", e);
        }
        return false;
    }

    private static void showConfirmationDialog(String messageType) {
        try {
            Context activity = getParentContext();
            if (activity == null) {
                proceedSending();
                return;
            }

            final Context ctx = activity;
            Class<?> builderClass = Class.forName("org.telegram.ui.ActionBar.AlertDialog$Builder");
            Object builder = null;
            try {
                builder = builderClass.getConstructor(Context.class).newInstance(ctx);
            } catch (Exception e) {
                proceedSending();
                return;
            }

            Method setTitle = builderClass.getMethod("setTitle", CharSequence.class);
            setTitle.invoke(builder, com.quanta.core.QuantaStrings.get("confirm_send_title", "Confirm Send"));

            String confirmationText = com.quanta.core.QuantaStrings.get("confirm_send_message", "Do you really want to send this ") + messageType + "?";
            Method setMessage = builderClass.getMethod("setMessage", CharSequence.class);
            setMessage.invoke(builder, confirmationText);

            Class<?> onButtonClickListenerClass = Class.forName("org.telegram.ui.ActionBar.AlertDialog$OnButtonClickListener");
            Object positiveListener = buttonListener(onButtonClickListenerClass, new Runnable() {
                @Override
                public void run() {
                    proceedSending();
                }
            });
            Object negativeListener = buttonListener(onButtonClickListenerClass, new Runnable() {
                @Override
                public void run() {
                    cancelSending();
                }
            });

            Method setPositiveButton = builderClass.getMethod("setPositiveButton", CharSequence.class, onButtonClickListenerClass);
            setPositiveButton.invoke(builder, com.quanta.core.QuantaStrings.get("send", "Send"), positiveListener);
            Method setNegativeButton = builderClass.getMethod("setNegativeButton", CharSequence.class, onButtonClickListenerClass);
            setNegativeButton.invoke(builder, com.quanta.core.QuantaStrings.get("cancel", "Cancel"), negativeListener);

            Method create = builderClass.getMethod("create");
            Object dialog = create.invoke(builder);
            try {
                Class<?> onCancelListenerClass = Class.forName("android.content.DialogInterface$OnCancelListener");
                Object cancelListener = buttonListener(onCancelListenerClass, new Runnable() {
                    @Override
                    public void run() {
                        cancelSending();
                    }
                });
                Method setOnCancelListener = dialog.getClass().getMethod("setOnCancelListener", onCancelListenerClass);
                setOnCancelListener.invoke(dialog, cancelListener);
            } catch (Exception ignored) {}
            Method show = dialog.getClass().getMethod("show");
            show.invoke(dialog);
            try {
                Method setCanceledOnTouchOutside = dialog.getClass().getMethod("setCanceledOnTouchOutside", boolean.class);
                setCanceledOnTouchOutside.invoke(dialog, false);
            } catch (Exception ignored) {}
        } catch (Exception e) {
            Log.w(TAG, "showConfirmationDialog failed", e);
            proceedSending();
        }
    }

    private static Object getLastFragment() {
        try {
            Class<?> launchActivityClass = Class.forName("org.telegram.ui.LaunchActivity");
            Method getLastFragment = null;
            for (Method m : launchActivityClass.getDeclaredMethods()) {
                if (m.getName().equals("getLastFragment")) {
                    getLastFragment = m;
                    break;
                }
            }
            if (getLastFragment != null) {
                getLastFragment.setAccessible(true);
                return getLastFragment.invoke(null);
            }
        } catch (Exception e) {
            Log.w(TAG, "getLastFragment failed", e);
        }
        return null;
    }

    private static void proceedSending() {
        if (pendingParams.isEmpty()) return;
        try {
            isResending = true;
            for (Object param : new ArrayList<>(pendingParams)) {
                try {
                    Object method = getField(param, "method");
                    Object[] args = (Object[]) getField(param, "args");
                    Object thisObject = getField(param, "thisObject");
                    if (method instanceof Method) {
                        ((Method) method).invoke(thisObject, args);
                    }
                } catch (Exception e) {
                    Log.w(TAG, "resend failed", e);
                }
            }
        } finally {
            isResending = false;
            resetPending();
        }
    }

    private static void cancelSending() {
        resetPending();
    }

    private static void resetPending() {
        pendingParams.clear();
        pendingGroupId = null;
    }

    public static boolean onBeforeForward(Object activity, Object[] args, Object method) {
        if (forwardSuppressNext) {
            forwardSuppressNext = false;
            return false;
        }
        try {
            Context ctx = getParentContext();
            if (ctx == null) return false;

            final Object activityRef = activity;
            final Object[] argsRef = args;
            final Object methodRef = method;

            Class<?> builderClass = Class.forName("org.telegram.ui.ActionBar.AlertDialog$Builder");
            Object builder = builderClass.getConstructor(Context.class).newInstance(ctx);
            Method setTitle = builderClass.getMethod("setTitle", CharSequence.class);
            setTitle.invoke(builder, com.quanta.core.QuantaStrings.get("confirm_forward_title", "Confirm Forwarding Messages"));
            Method setMessage = builderClass.getMethod("setMessage", CharSequence.class);
            setMessage.invoke(builder, com.quanta.core.QuantaStrings.get("confirm_forward_message", "Are you sure you want to forward this message?"));

            Class<?> onButtonClickListenerClass = Class.forName("org.telegram.ui.ActionBar.AlertDialog$OnButtonClickListener");
            Object positiveListener = buttonListener(onButtonClickListenerClass, new Runnable() {
                @Override
                public void run() {
                    try {
                        forwardSuppressNext = true;
                        if (methodRef instanceof Method) {
                            ((Method) methodRef).setAccessible(true);
                            ((Method) methodRef).invoke(activityRef, argsRef);
                        }
                    } catch (Exception e) {
                        Log.w(TAG, "forward resend failed", e);
                    }
                }
            });
            Method setPositiveButton = builderClass.getMethod("setPositiveButton", CharSequence.class, onButtonClickListenerClass);
            setPositiveButton.invoke(builder, com.quanta.core.QuantaStrings.get("ok", "OK"), positiveListener);
            Method setNegativeButton = builderClass.getMethod("setNegativeButton", CharSequence.class, onButtonClickListenerClass);
            setNegativeButton.invoke(builder, com.quanta.core.QuantaStrings.get("cancel", "Cancel"), null);

            Method create = builderClass.getMethod("create");
            Object dialog = create.invoke(builder);
            Method show = dialog.getClass().getMethod("show");
            show.invoke(dialog);
            return true;
        } catch (Exception e) {
            Log.w(TAG, "onBeforeForward failed", e);
        }
        return false;
    }

    public static boolean onBeforeRecordStop(Object controller, int send) {
        if (send != 1 && send != 3) {
            recordPausedForConfirm = false;
            return false;
        }
        if (recordPausedForConfirm) {
            recordPausedForConfirm = false;
            return false;
        }
        try {
            Object recordingAudio = getField(controller, "recordingAudio");
            if (recordingAudio == null) return false;
            Method pauseMethod = controller.getClass().getDeclaredMethod("toggleRecordingPause", boolean.class);
            pauseMethod.setAccessible(true);
            recordPausedForConfirm = true;
            pauseMethod.invoke(controller, false);
            return true;
        } catch (Exception e) {
            recordPausedForConfirm = false;
            Log.w(TAG, "onBeforeRecordStop failed", e);
        }
        return false;
    }

    private static boolean isJoinClick(Object view) {
        try {
            if (view == null) return false;
            Method getText = view.getClass().getMethod("getText");
            Object text = getText.invoke(view);
            if (text == null) return false;
            String current = text.toString().trim();
            if (current.isEmpty()) return false;
            Class<?> localeClass = Class.forName("org.telegram.messenger.LocaleController");
            Method getString = localeClass.getMethod("getString", String.class);
            String[] joinKeys = {"ChannelJoinNoCaps", "GroupJoinNoCaps", "ChannelJoinRequestNoCaps", "GroupJoinRequestNoCaps"};
            for (String key : joinKeys) {
                Object s = getString.invoke(null, key);
                if (s != null && current.equals(s.toString().trim())) {
                    return true;
                }
            }
            return false;
        } catch (Exception e) {
            return false;
        }
    }

    public static void wrapJoinClickListener(Object chatActivity, Object overlayView) {
        try {
            if (overlayView == null) return;
            Class<?> viewClass = Class.forName("android.view.View");
            Method getListenerInfo = null;
            for (Method m : viewClass.getDeclaredMethods()) {
                if (m.getName().equals("getListenerInfo")) {
                    getListenerInfo = m;
                    break;
                }
            }
            if (getListenerInfo == null) return;
            getListenerInfo.setAccessible(true);
            Object listenerInfo = getListenerInfo.invoke(overlayView);
            if (listenerInfo == null) return;

            Field clickField = null;
            for (Field f : listenerInfo.getClass().getDeclaredFields()) {
                if (f.getName().equals("mOnClickListener")) {
                    clickField = f;
                    break;
                }
            }
            if (clickField == null) return;
            clickField.setAccessible(true);
            Object originalListener = clickField.get(listenerInfo);
            if (originalListener == null) return;

            String listenerClassName = originalListener.getClass().getName();
            if (listenerClassName.contains("QuantaConfirmation")) return;

            Class<?> onClickListenerClass = Class.forName("android.view.View$OnClickListener");
            final Object originalRef = originalListener;
            Object wrapper = java.lang.reflect.Proxy.newProxyInstance(
                onClickListenerClass.getClassLoader(),
                new Class[]{onClickListenerClass},
                new java.lang.reflect.InvocationHandler() {
                    @Override
                    public Object invoke(Object proxy, Method method, Object[] args) {
                        if (method.getName().equals("onClick")) {
                            if (isJoinClick(args[0])) {
                                showJoinConfirmation(args[0], originalRef);
                            } else {
                                try {
                                    method.invoke(originalRef, args);
                                } catch (Exception e) {
                                }
                            }
                            return null;
                        }
                        try {
                            return method.invoke(originalRef, args);
                        } catch (Exception e) {
                            return null;
                        }
                    }
                });
            Method setOnClickListener = viewClass.getMethod("setOnClickListener", onClickListenerClass);
            setOnClickListener.invoke(overlayView, wrapper);
        } catch (Exception e) {
            Log.w(TAG, "wrapJoinClickListener failed", e);
        }
    }

    private static void showJoinConfirmation(Object view, Object originalListener) {
        try {
            Context ctx = null;
            if (view instanceof View) {
                ctx = ((View) view).getContext();
            }
            if (ctx == null) return;

            final Object viewRef = view;
            final Object listenerRef = originalListener;

            Class<?> builderClass = Class.forName("org.telegram.ui.ActionBar.AlertDialog$Builder");
            Object builder = builderClass.getConstructor(Context.class).newInstance(ctx);
            Method setTitle = builderClass.getMethod("setTitle", CharSequence.class);
            setTitle.invoke(builder, com.quanta.core.QuantaStrings.get("confirm_join_title", "Confirm Join"));
            Method setMessage = builderClass.getMethod("setMessage", CharSequence.class);
            setMessage.invoke(builder, com.quanta.core.QuantaStrings.get("confirm_join_message", "Are you sure you want to join this chat?"));

            Class<?> onButtonClickListenerClass = Class.forName("org.telegram.ui.ActionBar.AlertDialog$OnButtonClickListener");
            Object positiveListener = buttonListener(onButtonClickListenerClass, new Runnable() {
                @Override
                public void run() {
                    try {
                        Class<?> onClickListenerClass = Class.forName("android.view.View$OnClickListener");
                        Method onClick = onClickListenerClass.getMethod("onClick", View.class);
                        onClick.invoke(listenerRef, viewRef);
                    } catch (Exception e) {
                        Log.w(TAG, "join confirm failed", e);
                    }
                }
            });
            Method setPositiveButton = builderClass.getMethod("setPositiveButton", CharSequence.class, onButtonClickListenerClass);
            setPositiveButton.invoke(builder, com.quanta.core.QuantaStrings.get("join", "Join"), positiveListener);
            Method setNegativeButton = builderClass.getMethod("setNegativeButton", CharSequence.class, onButtonClickListenerClass);
            setNegativeButton.invoke(builder, com.quanta.core.QuantaStrings.get("cancel", "Cancel"), null);

            Method create = builderClass.getMethod("create");
            Object dialog = create.invoke(builder);
            Method show = dialog.getClass().getMethod("show");
            show.invoke(dialog);
        } catch (Exception e) {
            Log.w(TAG, "showJoinConfirmation failed", e);
        }
    }
}
