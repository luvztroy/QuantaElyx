package com.quanta.badge;

import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;

public class QuantaBackBadge {
    private static final Map<Integer, Object> badgeViews = new HashMap<>();

    private static Field findField(Class<?> cls, String name) {
        for (Class<?> c = cls; c != null; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (Throwable t) {
            }
        }
        return null;
    }

    private static Object call(Object target, String methodName, Class<?>[] paramTypes, Object[] args) {
        try {
            Method m = null;
            try {
                m = target.getClass().getMethod(methodName, paramTypes);
            } catch (NoSuchMethodException e) {
                m = target.getClass().getDeclaredMethod(methodName, paramTypes);
            }
            m.setAccessible(true);
            return m.invoke(target, args);
        } catch (Throwable t) {
            return null;
        }
    }

    private static int dp(float value) {
        return (int) (value * android.content.res.Resources.getSystem().getDisplayMetrics().density + 0.5f);
    }

    private static int getThemeKeyInt(String keyName) {
        try {
            Class<?> themeClass = Class.forName("org.telegram.ui.ActionBar.Theme");
            Field f = themeClass.getField(keyName);
            return f.getInt(null);
        } catch (Throwable t) {
            return 0;
        }
    }

    public static void createBadge(Object actionBar, Object backButton) {
        try {
            if (actionBar == null || backButton == null) {
                return;
            }
            int buttonId = System.identityHashCode(backButton);
            if (badgeViews.containsKey(buttonId)) {
                return;
            }
            Class<?> counterClass;
            try {
                counterClass = Class.forName("org.telegram.ui.Components.CounterView");
            } catch (Throwable t) {
                return;
            }
            Object context = call(backButton, "getContext", new Class[]{}, new Object[]{});
            if (context == null) {
                return;
            }
            Object counter;
            try {
                counter = counterClass.getConstructor(android.content.Context.class, Class.forName("org.telegram.ui.ActionBar.Theme$ResourcesProvider")).newInstance(context, null);
            } catch (Throwable t) {
                return;
            }
            Method setGravity = counterClass.getMethod("setGravity", int.class);
            setGravity.invoke(counter, Gravity.LEFT);
            Method setReverse = counterClass.getMethod("setReverse", boolean.class);
            setReverse.invoke(counter, false);
            int bgKey = getThemeKeyInt("key_actionBarActionModeDefault");
            int textKey = getThemeKeyInt("key_actionBarActionModeDefaultIcon");
            try {
                Method setColors = counterClass.getMethod("setColors", int.class, int.class);
                setColors.invoke(counter, bgKey, textKey);
            } catch (Throwable t) {
            }
            try {
                Method setTextSize = counterClass.getMethod("setTextSize", float.class);
                setTextSize.invoke(counter, 12.0f);
            } catch (Throwable t) {
            }
            Class<?> layoutHelper;
            try {
                layoutHelper = Class.forName("org.telegram.ui.Components.LayoutHelper");
            } catch (Throwable t) {
                return;
            }
            Object layoutParams;
            try {
                Method createFrame = layoutHelper.getMethod("createFrame", float.class, float.class, int.class, float.class, float.class, float.class, float.class);
                layoutParams = createFrame.invoke(null, (float) -2, 24.0f, Gravity.LEFT | Gravity.CENTER_VERTICAL, (float) dp(12), 0f, 0f, 0f);
            } catch (Throwable t) {
                return;
            }
            try {
                Method addView = actionBar.getClass().getMethod("addView", android.view.View.class, android.view.ViewGroup.LayoutParams.class);
                addView.invoke(actionBar, counter, layoutParams);
            } catch (Throwable t) {
                return;
            }
            badgeViews.put(buttonId, counter);
            try {
                Method setVisibility = counter.getClass().getMethod("setVisibility", int.class);
                setVisibility.invoke(counter, View.GONE);
                Method bringToFront = counter.getClass().getMethod("bringToFront");
                bringToFront.invoke(counter);
                Method requestLayout = actionBar.getClass().getMethod("requestLayout");
                requestLayout.invoke(actionBar);
                Method invalidate = actionBar.getClass().getMethod("invalidate");
                invalidate.invoke(actionBar);
            } catch (Throwable t) {
            }
        } catch (Throwable t) {
        }
    }

    public static void updateBadge(Object activity) {
        try {
            if (activity == null) {
                return;
            }
            String className = activity.getClass().getName();
            boolean isFeed = false;
            try {
                Method isFeedSearch = activity.getClass().getMethod("isFeedSearch");
                Object result = isFeedSearch.invoke(activity);
                isFeed = result instanceof Boolean && (Boolean) result;
            } catch (Throwable t) {
            }
            Object actionBar = null;
            try {
                Field f = findField(activity.getClass(), "actionBar");
                if (f != null) {
                    actionBar = f.get(activity);
                }
            } catch (Throwable t) {
            }
            if (actionBar == null) {
                actionBar = call(activity, "getActionBar", new Class[]{}, new Object[]{});
            }
            if (actionBar == null) {
                return;
            }
            Object backButton = null;
            try {
                Field f = findField(actionBar.getClass(), "backButtonImageView");
                if (f != null) {
                    backButton = f.get(actionBar);
                }
            } catch (Throwable t) {
            }
            if (backButton == null) {
                return;
            }
            int buttonId = System.identityHashCode(backButton);
            Object counter = badgeViews.get(buttonId);
            if (counter == null) {
                return;
            }
            if (isFeed) {
                updateBadgeView(counter, 0, false);
                return;
            }
            Object messagesStorage = call(activity, "getMessagesStorage", new Class[]{}, new Object[]{});
            if (messagesStorage == null) {
                return;
            }
            Object countObj = call(messagesStorage, "getMainUnreadCount", new Class[]{}, new Object[]{});
            if (countObj == null) {
                return;
            }
            int unreadCount = countObj instanceof Integer ? (Integer) countObj : 0;
            if (unreadCount > 999) {
                unreadCount = 999;
            }
            boolean inPreview = false;
            try {
                Field f = findField(activity.getClass(), "inPreviewMode");
                if (f != null) {
                    inPreview = f.getBoolean(activity);
                }
            } catch (Throwable t) {
            }
            updateBadgeView(counter, unreadCount, inPreview);
        } catch (Throwable t) {
        }
    }

    private static void updateBadgeView(Object counter, int unreadCount, boolean inPreview) {
        try {
            Method setVisibility = counter.getClass().getMethod("setVisibility", int.class);
            if (unreadCount > 0 && !inPreview) {
                String countStr = String.valueOf(unreadCount);
                float badgeW = countStr.length() == 1 ? 18.0f : (countStr.length() == 2 ? 24.0f : 30.0f);
                try {
                    Method setBackgroundSize = counter.getClass().getMethod("setBackgroundSize", float.class, float.class);
                    setBackgroundSize.invoke(counter, badgeW, 16.0f);
                } catch (Throwable t) {
                }
                try {
                    Method setCount = counter.getClass().getMethod("setCount", int.class, boolean.class);
                    setCount.invoke(counter, unreadCount, true);
                } catch (Throwable t) {
                }
                setVisibility.invoke(counter, View.VISIBLE);
                try {
                    Method bringToFront = counter.getClass().getMethod("bringToFront");
                    bringToFront.invoke(counter);
                } catch (Throwable t) {
                }
            } else {
                setVisibility.invoke(counter, View.GONE);
            }
        } catch (Throwable t) {
        }
    }

    public static void destroyBadge(Object activity) {
        try {
            if (activity == null) {
                return;
            }
            Object actionBar = null;
            try {
                Field f = findField(activity.getClass(), "actionBar");
                if (f != null) {
                    actionBar = f.get(activity);
                }
            } catch (Throwable t) {
            }
            if (actionBar == null) {
                return;
            }
            Object backButton = null;
            try {
                Field f = findField(actionBar.getClass(), "backButtonImageView");
                if (f != null) {
                    backButton = f.get(actionBar);
                }
            } catch (Throwable t) {
            }
            if (backButton == null) {
                return;
            }
            int buttonId = System.identityHashCode(backButton);
            Object counter = badgeViews.remove(buttonId);
            if (counter instanceof View && actionBar instanceof ViewGroup) {
                try {
                    ((ViewGroup) actionBar).removeView((View) counter);
                } catch (Throwable t) {
                }
            }
        } catch (Throwable t) {
        }
    }

    public static boolean hasBadge(Object backButton) {
        try {
            if (backButton == null) {
                return false;
            }
            return badgeViews.containsKey(System.identityHashCode(backButton));
        } catch (Throwable t) {
            return false;
        }
    }
}
