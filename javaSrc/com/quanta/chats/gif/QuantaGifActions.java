package com.quanta.chats.gif;

import com.quanta.core.QuantaLog;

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

    public static boolean applySpoilerToParams(Object sendMessageParams) {
        try {
            if (sendMessageParams == null || !consumeSpoilerFlag()) {
                return false;
            }
            Field f = findField(sendMessageParams.getClass(), "hasMediaSpoilers");
            if (f == null) {
                com.quanta.core.QuantaLog.e("QuantaGifActions",
                    "gif spoiler failed: hasMediaSpoilers absent");
                return false;
            }
            f.setAccessible(true);
            f.setBoolean(sendMessageParams, true);
            return true;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaGifActions",
                "gif spoiler apply failed", t);
            return false;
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
