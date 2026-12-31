package com.quanta.chats.forward;

import com.quanta.core.QuantaLog;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

public class QuantaShareAlert {
    private static final String TAG = "QuantaShareAlert";

    public static Boolean shouldForceShareSheet(boolean fromActionBar) {
        return Boolean.FALSE;
    }

    public static boolean handleForwardOption(Object chatActivity) {
        try {
            if (chatActivity == null) {
                return false;
            }
            Field selectedObjectField = findField(chatActivity.getClass(), "selectedObject");
            if (selectedObjectField == null) {
                return false;
            }
            selectedObjectField.setAccessible(true);
            Object selectedObject = selectedObjectField.get(chatActivity);
            if (selectedObject == null) {
                return false;
            }
            Field selectedGroupField = findField(chatActivity.getClass(), "selectedObjectGroup");
            Object selectedGroup = null;
            if (selectedGroupField != null) {
                selectedGroupField.setAccessible(true);
                selectedGroup = selectedGroupField.get(chatActivity);
            }
            Field forwardingMessageField = findField(chatActivity.getClass(), "forwardingMessage");
            if (forwardingMessageField != null) {
                forwardingMessageField.setAccessible(true);
                forwardingMessageField.set(chatActivity, selectedObject);
            }
            Field forwardingGroupField = findField(chatActivity.getClass(), "forwardingMessageGroup");
            if (forwardingGroupField != null) {
                forwardingGroupField.setAccessible(true);
                forwardingGroupField.set(chatActivity, selectedGroup);
            }
            try {
                Field scrimField = findField(chatActivity.getClass(), "scrimPopupWindow");
                if (scrimField != null) {
                    scrimField.setAccessible(true);
                    Object scrim = scrimField.get(chatActivity);
                    if (scrim != null) {
                        scrim.getClass().getMethod("dismiss").invoke(scrim);
                    }
                }
            } catch (Exception e) {
                QuantaLog.e(TAG, "scrim dismiss failed", e);
            }
            Method openM = findMethod(chatActivity.getClass(), "openForward", boolean.class);
            if (openM == null) {
                return false;
            }
            openM.setAccessible(true);
            openM.invoke(chatActivity, false);
            return true;
        } catch (Exception e) {
            QuantaLog.e(TAG, "handleForwardOption failed", e);
            return false;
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

    private static Field findField(Class<?> cls, String name) {
        while (cls != null) {
            try {
                return cls.getDeclaredField(name);
            } catch (NoSuchFieldException e) {
                cls = cls.getSuperclass();
            }
        }
        return null;
    }
}
