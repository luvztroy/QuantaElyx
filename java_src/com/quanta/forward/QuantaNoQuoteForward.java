package com.quanta.forward;

import android.util.Log;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

public class QuantaNoQuoteForward {
    private static final String TAG = "QuantaNoQuote";

    public static String forwardWithoutQuote(Object chatActivity, Object message, ClassLoader appLoader, String behaviour) {
        Log.e(TAG, "forwardWithoutQuote called");
        try {
            Class<?> chatActivityClass = chatActivity.getClass();

            chatActivityClass.getMethod("setForwardParams", boolean.class).invoke(chatActivity, true);
            Log.e(TAG, "setForwardParams(true)");

            setField(chatActivity, "forwardingMessage", message);

            Object messageGroup = getMessageGroup(chatActivity, message, appLoader);
            if (messageGroup != null) {
                setField(chatActivity, "forwardingMessageGroup", messageGroup);
            }

            if ("share_alert".equals(behaviour)) {
                try {
                    Method openM = findMethod(chatActivityClass, "openForward", boolean.class);
                    if (openM != null) {
                        openM.setAccessible(true);
                        openM.invoke(chatActivity, false);
                        Log.e(TAG, "openForward(false) ok");
                        return "ok";
                    }
                    Log.e(TAG, "openForward not found, falling back to picker");
                } catch (Exception e) {
                    Log.e(TAG, "shareAlert forward failed, falling back to picker", e);
                }
            }

            Class<?> bundleClass = Class.forName("android.os.Bundle", true, appLoader);
            Object args = bundleClass.getDeclaredConstructor().newInstance();
            bundleClass.getMethod("putBoolean", String.class, boolean.class).invoke(args, "onlySelect", true);
            Class<?> dialogsActivityClass = Class.forName("org.telegram.ui.DialogsActivity", true, appLoader);
            bundleClass.getMethod("putInt", String.class, int.class).invoke(args, "dialogsType", 3);
            bundleClass.getMethod("putBoolean", String.class, boolean.class).invoke(args, "canSelectTopics", true);
            bundleClass.getMethod("putBoolean", String.class, boolean.class).invoke(args, "forward_noquote", true);

            try {
                boolean isPoll = (Boolean) message.getClass().getMethod("isPoll").invoke(message);
                bundleClass.getMethod("putInt", String.class, int.class).invoke(args, "hasPoll", isPoll ? 1 : 0);
            } catch (Exception e) {
                Log.e(TAG, "hasPoll: " + e);
            }
            try {
                boolean isInvoice = (Boolean) message.getClass().getMethod("isInvoice").invoke(message);
                bundleClass.getMethod("putBoolean", String.class, boolean.class).invoke(args, "hasInvoice", isInvoice);
            } catch (Exception e) {
                Log.e(TAG, "hasInvoice: " + e);
            }

            Object dialogsFragment = dialogsActivityClass.getConstructor(bundleClass).newInstance(args);
            Log.e(TAG, "DialogsActivity created");

            Class<?> delegateClass = Class.forName("org.telegram.ui.DialogsActivity$DialogsActivityDelegate", true, appLoader);
            dialogsActivityClass.getMethod("setDelegate", delegateClass).invoke(dialogsFragment, chatActivity);
            Log.e(TAG, "delegate = chatActivity");

            Class<?> baseFragmentClass = Class.forName("org.telegram.ui.ActionBar.BaseFragment", true, appLoader);
            Method presentMethod = findMethod(chatActivityClass, "presentFragment", baseFragmentClass);
            if (presentMethod == null) return "presentFragment not found";
            presentMethod.setAccessible(true);
            presentMethod.invoke(chatActivity, dialogsFragment);
            Log.e(TAG, "presented");
            return "ok";
        } catch (Exception e) {
            Log.e(TAG, "failed", e);
            return "failed: " + e.toString();
        }
    }

    private static void setField(Object obj, String name, Object value) {
        try {
            Class<?> cls = obj.getClass();
            while (cls != null) {
                try {
                    Field f = cls.getDeclaredField(name);
                    f.setAccessible(true);
                    f.set(obj, value);
                    return;
                } catch (NoSuchFieldException e) {
                    cls = cls.getSuperclass();
                }
            }
            Log.e(TAG, "field not found: " + name);
        } catch (Exception e) {
            Log.e(TAG, "setField " + name + ": " + e);
        }
    }

    private static Object getMessageGroup(Object chatActivity, Object message, ClassLoader appLoader) {
        try {
            long groupId = (Long) message.getClass().getMethod("getGroupId").invoke(message);
            if (groupId == 0) return null;
            Class<?> cls = chatActivity.getClass();
            Field messagesDictField = null;
            while (cls != null) {
                try {
                    messagesDictField = cls.getDeclaredField("messagesDict");
                    break;
                } catch (NoSuchFieldException e) {
                    cls = cls.getSuperclass();
                }
            }
            if (messagesDictField == null) return null;
            messagesDictField.setAccessible(true);
            Object dictArray = messagesDictField.get(chatActivity);
            if (dictArray == null) return null;
            int dictCount = java.lang.reflect.Array.getLength(dictArray);
            Class<?> sparseArrayClass = Class.forName("android.util.SparseArray", true, appLoader);
            Method saSize = sparseArrayClass.getMethod("size");
            Method saValueAt = sparseArrayClass.getMethod("valueAt", int.class);
            Class<?> gmClass = Class.forName("org.telegram.messenger.MessageObject$GroupedMessages", true, appLoader);
            Object group = gmClass.getDeclaredConstructor().newInstance();
            gmClass.getField("groupId").setLong(group, groupId);
            Object groupMessages = gmClass.getField("messages").get(group);
            Method listAdd = groupMessages.getClass().getMethod("add", Object.class);
            Method getGroupId = message.getClass().getMethod("getGroupId");
            for (int a = 0; a < dictCount; a++) {
                Object sparse = java.lang.reflect.Array.get(dictArray, a);
                if (sparse == null) continue;
                int size = (Integer) saSize.invoke(sparse);
                for (int idx = 0; idx < size; idx++) {
                    Object msg = saValueAt.invoke(sparse, idx);
                    if (msg == null) continue;
                    long gid = (Long) getGroupId.invoke(msg);
                    if (gid == groupId) listAdd.invoke(groupMessages, msg);
                }
            }
            int count = (Integer) groupMessages.getClass().getMethod("size").invoke(groupMessages);
            return count == 0 ? null : group;
        } catch (Exception e) {
            Log.e(TAG, "getMessageGroup: " + e);
            return null;
        }
    }

    private static Method findMethod(Class<?> cls, String name, Class<?>... params) {
        while (cls != null) {
            try {
                return cls.getDeclaredMethod(name, params);
            } catch (NoSuchMethodException e) {
                cls = cls.getSuperclass();
            }
        }
        return null;
    }
}
