package com.quanta.hooks;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.ConcurrentHashMap;

public class QuantaSwipePrevention {
    private static final ConcurrentHashMap<String, Field> fieldCache = new ConcurrentHashMap<String, Field>();
    private static final ConcurrentHashMap<String, Method> methodCache = new ConcurrentHashMap<String, Method>();

    public static boolean shouldAllowSwipeBack(Object activity, boolean preventEditing, boolean preventTyping) {
        try {
            if (activity == null) {
                return true;
            }
            if (!preventEditing && !preventTyping) {
                return true;
            }
            if (!fieldBoolean(activity, "swipeBackEnabled", true)) {
                return false;
            }
            Object forwardingPreviewView = fieldValue(activity, "forwardingPreviewView");
            if (forwardingPreviewView != null && callBoolean(forwardingPreviewView, "isShowing")) {
                return false;
            }
            boolean isEditing = false;
            if (preventEditing) {
                isEditing = fieldValue(activity, "editingMessageObject") != null;
            }
            boolean isKeyboardOpen = false;
            if (preventTyping) {
                isKeyboardOpen = callBoolean(activity, "isKeyboardVisible");
            }
            boolean shouldPrevent = (preventEditing && isEditing) || (preventTyping && isKeyboardOpen);
            return !shouldPrevent;
        } catch (Throwable t) {
            return true;
        }
    }

    private static boolean fieldBoolean(Object target, String name, boolean fallback) {
        try {
            Field field = findField(target.getClass(), name);
            if (field == null) {
                return fallback;
            }
            Object value = field.get(target);
            if (value instanceof Boolean) {
                return ((Boolean) value).booleanValue();
            }
            return fallback;
        } catch (Throwable t) {
            return fallback;
        }
    }

    private static Object fieldValue(Object target, String name) {
        try {
            Field field = findField(target.getClass(), name);
            if (field == null) {
                return null;
            }
            return field.get(target);
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean callBoolean(Object target, String name) {
        try {
            Method method = findMethod(target.getClass(), name);
            if (method == null) {
                return false;
            }
            Object result = method.invoke(target);
            return Boolean.TRUE.equals(result);
        } catch (Throwable t) {
            return false;
        }
    }

    private static Field findField(Class<?> cls, String name) {
        String key = cls.getName() + "#" + name;
        Field cached = fieldCache.get(key);
        if (cached != null) {
            return cached;
        }
        for (Class<?> c = cls; c != null; c = c.getSuperclass()) {
            try {
                Field field = c.getDeclaredField(name);
                field.setAccessible(true);
                fieldCache.put(key, field);
                return field;
            } catch (NoSuchFieldException e) {
            }
        }
        return null;
    }

    private static Method findMethod(Class<?> cls, String name) {
        String key = cls.getName() + "#" + name;
        Method cached = methodCache.get(key);
        if (cached != null) {
            return cached;
        }
        try {
            Method method = cls.getMethod(name);
            methodCache.put(key, method);
            return method;
        } catch (NoSuchMethodException e) {
        }
        for (Class<?> c = cls; c != null; c = c.getSuperclass()) {
            try {
                Method method = c.getDeclaredMethod(name);
                method.setAccessible(true);
                methodCache.put(key, method);
                return method;
            } catch (NoSuchMethodException e) {
            }
        }
        return null;
    }
}
