package com.quanta.hooks;

import com.quanta.core.QuantaLog;

import android.view.View;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Map;
import java.util.WeakHashMap;

public class QuantaBotButtonHook {
    private static final WeakHashMap<View, Integer> originalVisibility =
        new WeakHashMap<View, Integer>();

    public static boolean hasHidden() {
        synchronized (originalVisibility) {
            return !originalVisibility.isEmpty();
        }
    }

    public static void hideBotButtons(Object enterView) {
        setGone(enterView, "botButton");
        setGone(enterView, "botCommandsMenuButton");
    }

    public static void restoreBotButtons() {
        ArrayList<Map.Entry<View, Integer>> entries;
        synchronized (originalVisibility) {
            entries = new ArrayList<Map.Entry<View, Integer>>(
                originalVisibility.entrySet());
            originalVisibility.clear();
        }
        int restored = 0;
        int skipped = 0;
        for (Map.Entry<View, Integer> entry : entries) {
            View view = entry.getKey();
            if (view.getVisibility() == View.GONE
                    && entry.getValue().intValue() != View.GONE) {
                view.setVisibility(entry.getValue().intValue());
                restored++;
            } else {
                skipped++;
            }
        }
        com.quanta.core.QuantaLog.i("QuantaBotButtonHook",
            "[memory] bot buttons restored=" + restored + " skipped=" + skipped);
    }

    private static void setGone(Object target, String fieldName) {
        try {
            Field f = findField(target.getClass(), fieldName);
            if (f != null) {
                f.setAccessible(true);
                Object v = f.get(target);
                if (v instanceof View) {
                    View view = (View) v;
                    synchronized (originalVisibility) {
                        if (!originalVisibility.containsKey(view)) {
                            originalVisibility.put(view,
                                Integer.valueOf(view.getVisibility()));
                        }
                    }
                    view.setVisibility(View.GONE);
                }
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaBotButtonHook", "setGone: caught Throwable", t);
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
