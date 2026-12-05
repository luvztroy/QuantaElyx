package com.quanta.gif;

import java.lang.reflect.Field;

public class QuantaGifActions {

    private static volatile boolean spoilerFlag = false;

    public static void setSpoilerFlag() {
        spoilerFlag = true;
    }

    public static boolean consumeSpoilerFlag() {
        boolean v = spoilerFlag;
        spoilerFlag = false;
        return v;
    }

    public static void applySpoilerToParams(Object sendMessageParams) {
        try {
            if (sendMessageParams == null) {
                return;
            }
            if (!consumeSpoilerFlag()) {
                return;
            }
            Field f = findField(sendMessageParams.getClass(), "hasMediaSpoilers");
            if (f == null) {
                return;
            }
            f.setAccessible(true);
            f.setBoolean(sendMessageParams, true);
        } catch (Throwable t) {
        }
    }

    private static Field findField(Class<?> cls, String name) {
        try {
            Class<?> c = cls;
            while (c != null && c != Object.class) {
                try {
                    return c.getDeclaredField(name);
                } catch (NoSuchFieldException e) {
                    c = c.getSuperclass();
                }
            }
        } catch (Throwable t) {
        }
        return null;
    }
}
