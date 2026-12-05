package com.quanta.preview;

import android.content.Context;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

public class QuantaPreviewLock {
    private static final String TAG = "QuantaPreview";

    private static final java.util.concurrent.ConcurrentHashMap<String, Field> fieldCache =
            new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.concurrent.ConcurrentHashMap<String, Method> methodCache =
            new java.util.concurrent.ConcurrentHashMap<>();

    private static Field cachedField(Class<?> c, String name) {
        String key = c.getName() + "#" + name;
        Field f = fieldCache.get(key);
        if (f != null) {
            return f;
        }
        Class<?> k = c;
        while (k != null) {
            try {
                f = k.getDeclaredField(name);
                f.setAccessible(true);
                fieldCache.put(key, f);
                return f;
            } catch (Exception ignored) {}
            k = k.getSuperclass();
        }
        return null;
    }

    private static Method cachedMethod(Class<?> c, String name, Class<?>[] types) {
        String key = c.getName() + "#" + name;
        Method m = methodCache.get(key);
        if (m != null) {
            return m;
        }
        try {
            m = c.getMethod(name, types);
            m.setAccessible(true);
            methodCache.put(key, m);
            return m;
        } catch (Exception e) {
            return null;
        }
    }

    private static void addMenuItemAtTop(Object previewMenu, Object item) {
        try {
            Field f = cachedField(previewMenu.getClass(), "linearLayout");
            if (f != null) {
                Object linearLayout = f.get(previewMenu);
                if (linearLayout instanceof ViewGroup) {
                    ((ViewGroup) linearLayout).addView((View) item, 0);
                    return;
                }
            }
        } catch (Exception ignored) {
        }
        ((ViewGroup) previewMenu).addView((View) item);
    }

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

    private static void setBooleanField(Object obj, String name, boolean value) {
        Class<?> c = obj.getClass();
        while (c != null) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                f.setBoolean(obj, value);
                return;
            } catch (Exception ignored) {}
            c = c.getSuperclass();
        }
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

    private static Object callStatic(Class<?> clazz, String name, Class<?>[] types, Object[] args) {
        try {
            Method m = clazz.getDeclaredMethod(name, types);
            m.setAccessible(true);
            return m.invoke(null, args);
        } catch (Exception e) {
            return null;
        }
    }

    public static void onDispatchTouch(Object fragmentView) {
        try {
            if (fragmentView == null) return;
            Field this0 = cachedField(fragmentView.getClass(), "this$0");
            if (this0 == null) return;
            Object chatActivity = this0.get(fragmentView);
            if (chatActivity == null) return;
            Field parentLayoutField = cachedField(chatActivity.getClass().getSuperclass(), "parentLayout");
            Object parentLayout = null;
            if (parentLayoutField != null) {
                parentLayout = parentLayoutField.get(chatActivity);
            }
            if (parentLayout == null) {
                Field fallback = cachedField(chatActivity.getClass(), "parentLayout");
                if (fallback != null) {
                    parentLayout = fallback.get(chatActivity);
                }
            }
            if (parentLayout == null) return;
            Method isInPreview = cachedMethod(parentLayout.getClass(), "isInPreviewMode", new Class[0]);
            if (isInPreview == null) return;
            Object inPreview = isInPreview.invoke(parentLayout);
            if (Boolean.TRUE.equals(inPreview)) {
                Field allowExpand = cachedField(chatActivity.getClass(), "allowExpandPreviewByClick");
                if (allowExpand != null) {
                    allowExpand.setBoolean(chatActivity, false);
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "onDispatchTouch failed", e);
        }
    }

    public static void onPreviewShown(Object fragment, Object previewFragment, Object previewMenu) {
        try {
            if (fragment == null || previewFragment == null || previewMenu == null) {
                return;
            }
            Class<?> chatActivityClass = Class.forName("org.telegram.ui.ChatActivity");
            if (!chatActivityClass.isInstance(previewFragment)) {
                return;
            }

            setBooleanField(previewFragment, "allowExpandPreviewByClick", false);

            Object chatListView = getField(previewFragment, "chatListView");
            if (chatListView instanceof View) {
                View v = (View) chatListView;
                try { v.setOnClickListener(null); } catch (Exception ignored) {}
                try { v.setOnLongClickListener(null); } catch (Exception ignored) {}
                try { v.setClickable(false); } catch (Exception ignored) {}
                try { v.setLongClickable(false); } catch (Exception ignored) {}
            }

            long dialogId;
            try {
                Object id = call(previewFragment, "getDialogId", new Class[0], new Object[0]);
                dialogId = ((Long) id).longValue();
            } catch (Exception e) {
                return;
            }

            Class<?> dialogObjectClass = Class.forName("org.telegram.messenger.DialogObject");
            Object isUser = callStatic(dialogObjectClass, "isUserDialog", new Class[]{long.class}, new Object[]{dialogId});

            Class<?> messagesControllerClass = Class.forName("org.telegram.messenger.MessagesController");
            Object mc = callStatic(messagesControllerClass, "getInstance",
                    new Class[]{int.class}, new Object[]{getAccount(fragment)});
            if (mc == null) {
                return;
            }

            addOpenChatItem(fragment, previewMenu);
            addOpenProfileItem(fragment, previewMenu, dialogId, Boolean.TRUE.equals(isUser));
        } catch (Exception e) {
            Log.w(TAG, "onPreviewShown failed", e);
        }
    }

    private static int getAccount(Object fragment) {
        try {
            Object acc = getField(fragment, "currentAccount");
            if (acc instanceof Integer) return (Integer) acc;
        } catch (Exception ignored) {}
        return 0;
    }

    private static void addMenuSubItem(Object fragment, Object previewMenu, String text, String drawableName, View.OnClickListener listener) {
        try {
            Context context = (Context) call(fragment, "getParentActivity", new Class[0], new Object[0]);
            if (context == null) return;
            Class<?> subItemClass = Class.forName("org.telegram.ui.ActionBar.ActionBarMenuSubItem");
            Object item = subItemClass.getConstructor(Context.class, boolean.class, boolean.class)
                    .newInstance(context, false, false);
            call(item, "setTextAndIcon", new Class[]{CharSequence.class, int.class},
                    new Object[]{text, getDrawableId(drawableName)});
            call(item, "setMinimumWidth", new Class[]{int.class}, new Object[]{160});
            call(item, "setOnClickListener", new Class[]{View.OnClickListener.class},
                    new Object[]{listener});
            addMenuItemAtTop(previewMenu, item);
        } catch (Exception e) {
            Log.w(TAG, "addMenuSubItem failed", e);
        }
    }

    private static void addOpenProfileItem(Object fragment, Object previewMenu, long dialogId, boolean isUser) {
        final Object fragRef = fragment;
        final long didRef = dialogId;
        final boolean userRef = isUser;
        addMenuSubItem(fragment, previewMenu, "Open Profile", "msg_openprofile",
                new View.OnClickListener() {
                    public void onClick(View v) {
                        openProfile(fragRef, didRef, userRef);
                    }
                });
    }

    private static void addOpenChatItem(Object fragment, Object previewMenu) {
        final Object fragRef = fragment;
        addMenuSubItem(fragment, previewMenu, "Open Chat", "msg_msgbubble3",
                new View.OnClickListener() {
                    public void onClick(View v) {
                        openChat(fragRef);
                    }
                });
    }

    private static int getDrawableId(String name) {
        try {
            Class<?> rDrawable = Class.forName("org.telegram.messenger.R$drawable");
            Field f = rDrawable.getField(name);
            return f.getInt(null);
        } catch (Exception e) {
            return 0;
        }
    }

    private static void openChat(Object fragment) {
        try {
            Object parentLayout = call(fragment, "getParentLayout", new Class[0], new Object[0]);
            if (parentLayout == null) return;
            Object previewFragment = getField(parentLayout, "previewFragment");
            if (previewFragment != null) {
                setBooleanField(previewFragment, "allowExpandPreviewByClick", true);
            }
            call(parentLayout, "expandPreviewFragment", new Class[0], new Object[0]);
        } catch (Exception e) {
            Log.w(TAG, "openChat failed", e);
        }
    }

    private static void openProfile(Object fragment, long dialogId, boolean isUser) {
        try {
            Object parentLayout = call(fragment, "getParentLayout", new Class[0], new Object[0]);
            if (parentLayout != null) {
                try {
                    call(parentLayout, "finishPreviewFragment", new Class[0], new Object[0]);
                } catch (Exception ignored) {}
            }
            Class<?> bundleClass = Class.forName("android.os.Bundle");
            Object args = bundleClass.newInstance();
            if (isUser) {
                call(args, "putLong", new Class[]{String.class, long.class}, new Object[]{"user_id", dialogId});
            } else {
                call(args, "putLong", new Class[]{String.class, long.class}, new Object[]{"chat_id", -dialogId});
            }
            Class<?> profileClass = Class.forName("org.telegram.ui.ProfileActivity");
            Object profile = profileClass.getConstructor(bundleClass).newInstance(args);
            call(fragment, "presentFragment", new Class[]{Class.forName("org.telegram.ui.ActionBar.BaseFragment")},
                    new Object[]{profile});
        } catch (Exception e) {
            Log.w(TAG, "openProfile failed", e);
        }
    }
}
