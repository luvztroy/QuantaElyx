package com.quanta.chats.confirmation;

import com.quanta.core.QuantaClient;
import com.quanta.core.QuantaConfig;
import com.quanta.core.QuantaLog;
import com.quanta.core.QuantaStrings;



import android.content.Context;
import android.view.View;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class QuantaConfirmation {
    private static final String TAG = "QuantaConfirmation";

    private static final List<PendingSend> pendingParams = new ArrayList<>();

    private static class PendingSend {
        final int account;
        final Object params;

        PendingSend(int account, Object params) {
            this.account = account;
            this.params = params;
        }
    }
    private static long pendingAt;
    private static String pendingGroupId = null;
    private static boolean isResending = false;
    private static int pendingGeneration;

    private static boolean forwardSuppressNext = false;
    private static boolean recordPausedForConfirm = false;
    private static long recordPausedForConfirmAt;

    private static final java.util.Map<String, Field> fieldCache =
        new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.Set<String> missingFields =
        java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<>());

    private static Object getField(Object obj, String name) {
        if (obj == null) return null;
        String key = obj.getClass().getName() + "#" + name;
        Field cached = fieldCache.get(key);
        if (cached != null) {
            try {
                return cached.get(obj);
            } catch (Exception e) {
                QuantaLog.w(TAG, "getField " + key + " failed", e);
                return null;
            }
        }
        if (missingFields.contains(key)) return null;
        Class<?> c = obj.getClass();
        while (c != null) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                fieldCache.put(key, f);
                return f.get(obj);
            } catch (NoSuchFieldException ignored) {
                c = c.getSuperclass();
            } catch (Exception e) {
                QuantaLog.w(TAG, "getField " + key + " failed", e);
                return null;
            }
        }
        if (missingFields.add(key)) {
            QuantaLog.i(TAG, "field absent on this client: " + key);
        }
        return null;
    }

    private static boolean runOnMain(Runnable action) {
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            return false;
        }
        QuantaClient.post(action);
        return true;
    }

    private static Object call(Object obj, String name, Class<?>[] types, Object[] args) {
        try {
            Method m = obj.getClass().getMethod(name, types);
            m.setAccessible(true);
            return m.invoke(obj, args);
        } catch (Exception e) {
            com.quanta.core.QuantaLog.w("QuantaConfirmation", "call: caught Exception", e);
            return null;
        }
    }

    private static boolean getSetting(String key) {
        return com.quanta.core.QuantaConfig.getBoolean(key, false);
    }

    public static boolean isResending() {
        return isResending;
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
                    if ("onClick".equals(method.getName())) {
                        action.run();
                    } else if ("hashCode".equals(method.getName())) {
                        return System.identityHashCode(proxy);
                    } else if ("equals".equals(method.getName())) {
                        return proxy == (args == null ? null : args[0]);
                    } else if ("toString".equals(method.getName())) {
                        return "QuantaConfirmationListener";
                    }
                    return com.quanta.core.QuantaClient.proxyDefault(method);
                }
            });
    }

    public static boolean onBeforeSendMessageClient(int account,
            Object sendParams) {
        if (isResending || sendParams == null) return false;
        try {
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

            boolean anyEnabled = getSetting("confirm_stickers") ||
                    getSetting("confirm_commands") ||
                    getSetting("confirm_round_video") ||
                    getSetting("confirm_video_file") ||
                    getSetting("confirm_photo") ||
                    getSetting("confirm_document") ||
                    getSetting("confirm_gif") ||
                    getSetting("confirm_voice");
            if (!anyEnabled) return false;

            boolean shouldConfirm = false;
            String messageType = "";
            if (isCommand && getSetting("confirm_commands")) {
                shouldConfirm = true;
                messageType = QuantaStrings.getString(QuantaStrings.CONFIRM_TYPE_COMMAND, "command");
            } else if (isPhoto && getSetting("confirm_photo")) {
                shouldConfirm = true;
                messageType = QuantaStrings.getString(QuantaStrings.CONFIRM_TYPE_PHOTO, "photo");
            } else if (isSticker && getSetting("confirm_stickers")) {
                shouldConfirm = true;
                messageType = QuantaStrings.getString(QuantaStrings.CONFIRM_TYPE_STICKER, "sticker");
            } else if (isVoice && getSetting("confirm_voice")) {
                shouldConfirm = true;
                messageType = QuantaStrings.getString(QuantaStrings.CONFIRM_TYPE_VOICE_MESSAGE, "voice message");
            } else if (isRoundVideo && getSetting("confirm_round_video")) {
                shouldConfirm = true;
                messageType = QuantaStrings.getString(QuantaStrings.CONFIRM_TYPE_ROUND_VIDEO_MESSAGE, "round video message");
            } else if (isVideoFile && getSetting("confirm_video_file")) {
                shouldConfirm = true;
                messageType = QuantaStrings.getString(QuantaStrings.CONFIRM_TYPE_VIDEO_FILE, "video file");
            } else if (isGif && getSetting("confirm_gif")) {
                shouldConfirm = true;
                messageType = QuantaStrings.getString(QuantaStrings.CONFIRM_TYPE_GIF, "GIF");
            } else if (isGenericDocument && getSetting("confirm_document")) {
                shouldConfirm = true;
                messageType = QuantaStrings.getString(QuantaStrings.CONFIRM_TYPE_FILE, "file");
            }

            if (!shouldConfirm) return false;

            String dialogText = null;
            synchronized (QuantaConfirmation.class) {
                if (isCommand) {
                    resetPending();
                    pendingParams.add(new PendingSend(account, sendParams));
                    pendingAt = System.currentTimeMillis();
                    dialogText = QuantaStrings.getString(
                        QuantaStrings.CONFIRM_TYPE_COMMAND, "command");
                } else if (groupId != null && !groupId.equals("0")) {
                    if ((pendingGroupId != null
                            && !groupId.equals(pendingGroupId))
                            || System.currentTimeMillis() - pendingAt > 60000) {
                        resetPending();
                    }
                    pendingGroupId = groupId;
                    pendingParams.add(new PendingSend(account, sendParams));
                    pendingAt = System.currentTimeMillis();
                    if (!isGroupFinal) {
                        final int gen = ++pendingGeneration;
                        final String expiryGroup = groupId;
                        QuantaClient.postDelayed(new Runnable() {
                                @Override public void run() {
                                    synchronized (QuantaConfirmation.class) {
                                        if (gen == pendingGeneration
                                                && expiryGroup.equals(
                                                    pendingGroupId)) {
                                            QuantaLog.i(TAG,
                                                "[memory] confirmation pending "
                                                + "group expired count="
                                                + pendingParams.size());
                                            resetPending();
                                        }
                                    }
                                }
                            }, 60000);
                    } else {
                        int count = pendingParams.size();
                        if (count > 1) {
                            if (isPhoto) messageType = QuantaStrings.getString(QuantaStrings.CONFIRM_TYPE_PHOTOS, "photos");
                            else if (isVideoFile) messageType = QuantaStrings.getString(QuantaStrings.CONFIRM_TYPE_VIDEO_FILES, "video files");
                            else if (isRoundVideo) messageType = QuantaStrings.getString(QuantaStrings.CONFIRM_TYPE_ROUND_VIDEO_MESSAGES, "round video messages");
                            else if (isGenericDocument) messageType = QuantaStrings.getString(QuantaStrings.CONFIRM_TYPE_FILES, "files");
                        }
                        dialogText = count + " " + messageType;
                    }
                } else {
                    resetPending();
                    pendingParams.add(new PendingSend(account, sendParams));
                    pendingAt = System.currentTimeMillis();
                    dialogText = messageType;
                }
            }
            QuantaLog.i(TAG, "send confirmation veto account=" + account
                + " type=" + messageType + " pending=" + pendingParams.size());
            if (dialogText != null) {
                showConfirmationDialog(dialogText);
            }
            return true;
        } catch (Exception e) {
            QuantaLog.w(TAG, "onBeforeSendMessageClient failed", e);
        }
        return false;
    }

    private static void showConfirmationDialog(final String messageType) {
        if (runOnMain(new Runnable() {
                @Override public void run() { showConfirmationDialog(messageType); }
            })) {
            QuantaLog.i(TAG, "confirmation dialog posted to main thread type=" + messageType);
            return;
        }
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
                com.quanta.core.QuantaLog.e("QuantaConfirmation", "showConfirmationDialog: caught Exception", e);
                proceedSending();
                return;
            }

            Method setTitle = builderClass.getMethod("setTitle", CharSequence.class);
            setTitle.invoke(builder, com.quanta.core.QuantaStrings.getString(com.quanta.core.QuantaStrings.CONFIRM_SEND_TITLE, "Confirm Send"));

            String confirmationText = com.quanta.core.QuantaStrings.getString(com.quanta.core.QuantaStrings.CONFIRM_SEND_MESSAGE, "Do you really want to send this ") + messageType + "?";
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
            setPositiveButton.invoke(builder, com.quanta.core.QuantaStrings.getString(com.quanta.core.QuantaStrings.SEND, "Send"), positiveListener);
            Method setNegativeButton = builderClass.getMethod("setNegativeButton", CharSequence.class, onButtonClickListenerClass);
            setNegativeButton.invoke(builder, com.quanta.core.QuantaStrings.getString(com.quanta.core.QuantaStrings.CANCEL, "Cancel"), negativeListener);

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
            } catch (Exception ignored) {
                com.quanta.core.QuantaLog.e("QuantaConfirmation", "showConfirmationDialog: caught Exception", ignored);}
            try {
                Class<?> onDismissListenerClass = Class.forName("android.content.DialogInterface$OnDismissListener");
                Object dismissListener = buttonListener(onDismissListenerClass, new Runnable() {
                    @Override
                    public void run() {
                        cancelSending();
                    }
                });
                Method setOnDismissListener = dialog.getClass().getMethod("setOnDismissListener", onDismissListenerClass);
                setOnDismissListener.invoke(dialog, dismissListener);
            } catch (Exception ignored) {
                com.quanta.core.QuantaLog.e("QuantaConfirmation", "showConfirmationDialog: caught Exception", ignored);}
            Method show = dialog.getClass().getMethod("show");
            show.invoke(dialog);
            QuantaLog.i(TAG, "confirmation dialog shown type=" + messageType);
            try {
                Method setCanceledOnTouchOutside = dialog.getClass().getMethod("setCanceledOnTouchOutside", boolean.class);
                setCanceledOnTouchOutside.invoke(dialog, false);
            } catch (Exception ignored) {
                com.quanta.core.QuantaLog.e("QuantaConfirmation", "showConfirmationDialog: caught Exception", ignored);}
        } catch (Exception e) {
            QuantaLog.w(TAG, "showConfirmationDialog failed", e);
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
            QuantaLog.w(TAG, "getLastFragment failed", e);
        }
        return null;
    }

    private static void proceedSending() {
        List<PendingSend> pending;
        synchronized (QuantaConfirmation.class) {
            if (pendingParams.isEmpty()) return;
            pending = new ArrayList<>(pendingParams);
            resetPending();
        }
        QuantaLog.i(TAG, "confirmation confirmed count=" + pending.size());
        int sent = 0;
        try {
            isResending = true;
            for (PendingSend item : pending) {
                try {
                    Class<?> helper = Class.forName(
                        "org.telegram.messenger.SendMessagesHelper");
                    Object instance = helper.getMethod("getInstance", int.class)
                        .invoke(null, Integer.valueOf(item.account));
                    Method send = null;
                    for (Method method : helper.getMethods()) {
                        if ("sendMessage".equals(method.getName())
                                && method.getParameterTypes().length == 1
                                && method.getParameterTypes()[0]
                                    .isAssignableFrom(item.params.getClass())) {
                            send = method;
                            break;
                        }
                    }
                    if (send == null) {
                        throw new NoSuchMethodException("sendMessage(params)");
                    }
                    send.invoke(instance, item.params);
                    sent++;
                } catch (Exception e) {
                    QuantaLog.w(TAG, "resend failed account=" + item.account, e);
                }
            }
        } finally {
            isResending = false;
        }
        QuantaLog.i(TAG, "confirmation resend done sent=" + sent
            + "/" + pending.size());
    }

    private static void cancelSending() {
        int count;
        synchronized (QuantaConfirmation.class) {
            count = pendingParams.size();
            resetPending();
        }
        if (count > 0) {
            QuantaLog.i(TAG, "confirmation cancelled count=" + count);
        }
    }

    public static void teardown() {
        int count;
        synchronized (QuantaConfirmation.class) {
            count = pendingParams.size();
            resetPending();
        }
        forwardSuppressNext = false;
        isResending = false;
        QuantaLog.i(TAG, "[memory] confirmation teardown pending=" + count);
    }

    private static synchronized void resetPending() {
        pendingGeneration++;
        pendingParams.clear();
        pendingGroupId = null;
        pendingAt = 0;
    }

    public static boolean onBeforeForward(final Object activity, final Object[] args,
            final Object method) {
        if (android.os.Looper.myLooper() != android.os.Looper.getMainLooper()
                && !forwardSuppressNext) {
            QuantaLog.i(TAG, "forward confirmation posted to main thread");
            QuantaClient.post(new Runnable() {
                @Override public void run() { onBeforeForward(activity, args, method); }
            });
            return true;
        }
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
            setTitle.invoke(builder, com.quanta.core.QuantaStrings.getString(com.quanta.core.QuantaStrings.CONFIRM_FORWARD_TITLE, "Confirm Forwarding Messages"));
            Method setMessage = builderClass.getMethod("setMessage", CharSequence.class);
            setMessage.invoke(builder, com.quanta.core.QuantaStrings.getString(com.quanta.core.QuantaStrings.CONFIRM_FORWARD_MESSAGE, "Are you sure you want to forward this message?"));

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
                        QuantaLog.w(TAG, "forward resend failed", e);
                    }
                }
            });
            Method setPositiveButton = builderClass.getMethod("setPositiveButton", CharSequence.class, onButtonClickListenerClass);
            setPositiveButton.invoke(builder, com.quanta.core.QuantaStrings.getString(com.quanta.core.QuantaStrings.OK, "OK"), positiveListener);
            Method setNegativeButton = builderClass.getMethod("setNegativeButton", CharSequence.class, onButtonClickListenerClass);
            setNegativeButton.invoke(builder, com.quanta.core.QuantaStrings.getString(com.quanta.core.QuantaStrings.CANCEL, "Cancel"), null);

            Method create = builderClass.getMethod("create");
            Object dialog = create.invoke(builder);
            Method show = dialog.getClass().getMethod("show");
            show.invoke(dialog);
            QuantaLog.i(TAG, "forward confirmation shown");
            return true;
        } catch (Exception e) {
            QuantaLog.w(TAG, "onBeforeForward failed", e);
        }
        return false;
    }

    public static void clearRecordPause() {
        if (recordPausedForConfirm) {
            QuantaLog.i(TAG, "voice confirm pause cleared on unhook");
        }
        recordPausedForConfirm = false;
        recordPausedForConfirmAt = 0;
    }

    public static boolean onRecordInterfaceState(int state) {
        if (!recordPausedForConfirm) return false;
        if (state == 1) {
            if (System.currentTimeMillis() - recordPausedForConfirmAt <= 15000) {
                QuantaLog.i(TAG, "voice confirm holding sending transition for recorded panel");
                return true;
            }
            QuantaLog.w(TAG, "voice confirm recorded panel timed out");
        } else if (state == 3) {
            QuantaLog.i(TAG, "voice confirm recorded panel preparing");
        } else if (state != 0) {
            QuantaLog.i(TAG, "voice confirm recorded panel cleared state=" + state);
        } else {
            return false;
        }
        recordPausedForConfirm = false;
        recordPausedForConfirmAt = 0;
        return false;
    }

    public static boolean onBeforeRecordStop(Object controller, int send) {
        if (send != 1 && send != 3) {
            recordPausedForConfirm = false;
            recordPausedForConfirmAt = 0;
            return false;
        }
        if (recordPausedForConfirm) {
            recordPausedForConfirm = false;
            recordPausedForConfirmAt = 0;
            return false;
        }
        try {
            Object recordingAudio = getField(controller, "recordingAudio");
            if (recordingAudio == null) return false;
            Object paused = call(controller, "isRecordingPaused", new Class[0], new Object[0]);
            if (paused instanceof Boolean && (Boolean) paused) {
                recordPausedForConfirm = true;
                recordPausedForConfirmAt = System.currentTimeMillis();
                QuantaLog.i(TAG, "voice confirm already paused send=" + send);
                return true;
            }
            Method pauseMethod = controller.getClass().getDeclaredMethod("toggleRecordingPause", boolean.class);
            pauseMethod.setAccessible(true);
            recordPausedForConfirm = true;
            recordPausedForConfirmAt = System.currentTimeMillis();
            Object once = getField(controller, "audioRecorderV2VoiceOnce");
            boolean voiceOnce = once instanceof Boolean && (Boolean) once;
            pauseMethod.invoke(controller, voiceOnce);
            QuantaLog.i(TAG, "voice confirm pausing recording for recorded panel send=" + send);
            return true;
        } catch (Exception e) {
            recordPausedForConfirm = false;
            recordPausedForConfirmAt = 0;
            QuantaLog.w(TAG, "onBeforeRecordStop failed", e);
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
            com.quanta.core.QuantaLog.e("QuantaConfirmation", "isJoinClick: caught Exception", e);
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

            if (java.lang.reflect.Proxy.isProxyClass(originalListener.getClass())) {
                Object handler = java.lang.reflect.Proxy.getInvocationHandler(originalListener);
                if (handler != null && handler.getClass().getEnclosingClass() == QuantaConfirmation.class) {
                    return;
                }
            }

            Class<?> onClickListenerClass = Class.forName("android.view.View$OnClickListener");
            final Object originalRef = originalListener;
            Object wrapper = java.lang.reflect.Proxy.newProxyInstance(
                onClickListenerClass.getClassLoader(),
                new Class[]{onClickListenerClass},
                new java.lang.reflect.InvocationHandler() {
                    @Override
                    public Object invoke(Object proxy, Method method, Object[] args) {
                        Object objectResult = com.quanta.core.QuantaClient.proxyObjectMethod(proxy, method, args);
                        if (objectResult != com.quanta.core.QuantaClient.proxyUnhandled) return objectResult;
                        if (method.getName().equals("onClick")) {
                            if (isJoinClick(args[0])) {
                                showJoinConfirmation(args[0], originalRef);
                            } else {
                                try {
                                    method.invoke(originalRef, args);
                                } catch (Exception e) {
                                    com.quanta.core.QuantaLog.e("QuantaConfirmation", "invoke: caught Exception", e);
                                }
                            }
                            return com.quanta.core.QuantaClient.proxyDefault(method);
                        }
                        try {
                            return method.invoke(originalRef, args);
                        } catch (Exception e) {
                            com.quanta.core.QuantaLog.e("QuantaConfirmation", "invoke: caught Exception", e);
                            return com.quanta.core.QuantaClient.proxyDefault(method);
                        }
                    }
                });
            if (overlayView instanceof View) {
                com.quanta.core.QuantaClient.captureListeners((View) overlayView,
                    "join-overlay");
            }
            Method setOnClickListener = viewClass.getMethod("setOnClickListener", onClickListenerClass);
            setOnClickListener.invoke(overlayView, wrapper);
            if (overlayView instanceof View) {
                com.quanta.core.QuantaClient.markListenersInstalled((View) overlayView);
            }
            QuantaLog.i(TAG, "[memory] join listener wrapped, original captured");
        } catch (Exception e) {
            QuantaLog.w(TAG, "wrapJoinClickListener failed", e);
        }
    }

    private static void showJoinConfirmation(final Object view,
            final Object originalListener) {
        if (runOnMain(new Runnable() {
                @Override public void run() { showJoinConfirmation(view, originalListener); }
            })) {
            QuantaLog.i(TAG, "join confirmation posted to main thread");
            return;
        }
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
            setTitle.invoke(builder, com.quanta.core.QuantaStrings.getString(com.quanta.core.QuantaStrings.CONFIRM_JOIN_TITLE, "Confirm Join"));
            Method setMessage = builderClass.getMethod("setMessage", CharSequence.class);
            setMessage.invoke(builder, com.quanta.core.QuantaStrings.getString(com.quanta.core.QuantaStrings.CONFIRM_JOIN_MESSAGE, "Are you sure you want to join this chat?"));

            Class<?> onButtonClickListenerClass = Class.forName("org.telegram.ui.ActionBar.AlertDialog$OnButtonClickListener");
            Object positiveListener = buttonListener(onButtonClickListenerClass, new Runnable() {
                @Override
                public void run() {
                    try {
                        Class<?> onClickListenerClass = Class.forName("android.view.View$OnClickListener");
                        Method onClick = onClickListenerClass.getMethod("onClick", View.class);
                        onClick.invoke(listenerRef, viewRef);
                    } catch (Exception e) {
                        QuantaLog.w(TAG, "join confirm failed", e);
                    }
                }
            });
            Method setPositiveButton = builderClass.getMethod("setPositiveButton", CharSequence.class, onButtonClickListenerClass);
            setPositiveButton.invoke(builder, com.quanta.core.QuantaStrings.getString(com.quanta.core.QuantaStrings.JOIN, "Join"), positiveListener);
            Method setNegativeButton = builderClass.getMethod("setNegativeButton", CharSequence.class, onButtonClickListenerClass);
            setNegativeButton.invoke(builder, com.quanta.core.QuantaStrings.getString(com.quanta.core.QuantaStrings.CANCEL, "Cancel"), null);

            Method create = builderClass.getMethod("create");
            Object dialog = create.invoke(builder);
            Method show = dialog.getClass().getMethod("show");
            show.invoke(dialog);
        } catch (Exception e) {
            QuantaLog.w(TAG, "showJoinConfirmation failed", e);
        }
    }
}
