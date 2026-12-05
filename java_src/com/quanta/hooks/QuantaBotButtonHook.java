package com.quanta.hooks;

import android.view.View;
import java.lang.reflect.Field;

public class QuantaBotButtonHook {
    public static void hideBotButtons(Object enterView) {
        setGone(enterView, "botButton");
        setGone(enterView, "botCommandsMenuButton");
    }

    private static void setGone(Object target, String fieldName) {
        try {
            Field f = findField(target.getClass(), fieldName);
            if (f != null) {
                f.setAccessible(true);
                Object v = f.get(target);
                if (v instanceof View) {
                    ((View) v).setVisibility(View.GONE);
                }
            }
        } catch (Throwable t) {
        }
    }

    private static Field findField(Class<?> cls, String name) {
        for (Class<?> c = cls; c != null; c = c.getSuperclass()) {
            try {
                return c.getDeclaredField(name);
            } catch (NoSuchFieldException e) {
            }
        }
        return null;
    }
}
