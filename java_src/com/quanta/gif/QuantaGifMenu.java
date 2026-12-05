package com.quanta.gif;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

public class QuantaGifMenu {
    public static final int ACTION_SPOILER = 1391;

    public static String getSpoilerText() {
        try {
            Class<?> localeController = Class.forName("org.telegram.messenger.LocaleController");
            Method getString = localeController.getMethod("getString", String.class, int.class);
            Object instance = localeController.getMethod("getInstance").invoke(null);
            Class<?> rString = Class.forName("org.telegram.messenger.R$string");
            int resId = rString.getField("EnablePhotoSpoiler").getInt(null);
            return (String) getString.invoke(instance, "EnablePhotoSpoiler", resId);
        } catch (Exception e) {
            return com.quanta.core.QuantaStrings.get("hide_with_spoiler", "Hide with spoiler");
        }
    }

    public static int getSpoilerIcon() {
        try {
            Class<?> rDrawable = Class.forName("org.telegram.messenger.R$drawable");
            return rDrawable.getField("msg_spoiler").getInt(null);
        } catch (Exception e) {
            return 0;
        }
    }

    public static String insertSpoilerItem(Object viewer, Object previewMenu, Object delegate, Object document) {
        try {
            if (viewer == null) return "null viewer";
            if (previewMenu == null) return "null previewMenu";
            if (delegate == null) return "null delegate";
            if (document == null) return "null document";
            Object linearLayout = getField(previewMenu, "linearLayout");
            if (linearLayout == null) {
                return "no linearLayout";
            }
            Method getChildCount = linearLayout.getClass().getMethod("getChildCount");
            Method getChildAt = linearLayout.getClass().getMethod("getChildAt", int.class);
            int childCount = (Integer) getChildCount.invoke(linearLayout);
            if (childCount < 2) {
                return "childCount<2";
            }
            for (int i = 0; i < childCount; i++) {
                Object child = getChildAt.invoke(linearLayout, i);
                try {
                    Method getTextView = child.getClass().getMethod("getTextView");
                    Object tv = getTextView.invoke(child);
                    if (tv != null) {
                        Method getText = tv.getClass().getMethod("getText");
                        CharSequence text = (CharSequence) getText.invoke(tv);
                        if (text != null && text.toString().toLowerCase().contains("spoiler")) {
                            return "already added";
                        }
                    }
                } catch (Exception ignored) {
                }
            }
            Method needSend = findMethod(delegate.getClass(), "needSend", int.class);
            if (needSend == null) {
                return "no needSend";
            }
            boolean canSend = (Boolean) needSend.invoke(delegate, 1);
            if (!canSend) {
                return "cannot send";
            }
            Object resourcesProvider = getField(viewer, "resourcesProvider");
            String spoilerText = getSpoilerText();
            int spoilerIcon = getSpoilerIcon();
            Class<?> actionBarMenuItem = Class.forName("org.telegram.ui.ActionBar.ActionBarMenuItem");
            Class<?> viewGroup = Class.forName("android.view.ViewGroup");
            Class<?> themeResourcesProvider = Class.forName("org.telegram.ui.ActionBar.Theme$ResourcesProvider");
            Method addItem = actionBarMenuItem.getMethod("addItem", viewGroup, int.class, CharSequence.class, boolean.class, themeResourcesProvider);
            Object menuItem = addItem.invoke(null, previewMenu, spoilerIcon, spoilerText, false, resourcesProvider);
            if (menuItem == null) {
                return "addItem null";
            }
            final Object fViewer = viewer;
            final Object fDelegate = delegate;
            final Object fDocument = document;
            Class<?> onClickListener = Class.forName("android.view.View$OnClickListener");
            Object listener = java.lang.reflect.Proxy.newProxyInstance(
                QuantaGifMenu.class.getClassLoader(),
                new Class<?>[]{onClickListener},
                (proxy, method, args) -> {
                    if ("onClick".equals(method.getName())) {
                        onSpoilerClick(fViewer, fDelegate, fDocument);
                    }
                    return null;
                }
            );
            Method setOnClickListener = menuItem.getClass().getMethod("setOnClickListener", onClickListener);
            setOnClickListener.invoke(menuItem, listener);
            Method getParent = menuItem.getClass().getMethod("getParent");
            Object parent = getParent.invoke(menuItem);
            if (parent != null) {
                Method removeView = parent.getClass().getMethod("removeView", Class.forName("android.view.View"));
                removeView.invoke(parent, menuItem);
            }
            int insertAt = (Integer) getChildCount.invoke(linearLayout) - 1;
            if (insertAt < 0) {
                insertAt = 0;
            }
            Method addView = linearLayout.getClass().getMethod("addView", Class.forName("android.view.View"), int.class);
            addView.invoke(linearLayout, menuItem, insertAt);
            return "ok at " + insertAt;
        } catch (Exception e) {
            return "ex: " + e.getMessage();
        }
    }

    private static void onSpoilerClick(Object viewer, Object delegate, Object document) {
        try {
            QuantaGifActions.setSpoilerFlag();
            Object parentObject = getField(viewer, "parentObject");
            Method sendGif = findMethod(delegate.getClass(), "sendGif", Object.class, Object.class, boolean.class, int.class, int.class);
            if (sendGif != null) {
                sendGif.invoke(delegate, document, parentObject, true, 0, 0);
            }
            Method dismiss = findMethod(viewer.getClass(), "dismissPopupWindow");
            if (dismiss != null) {
                dismiss.invoke(viewer);
            }
        } catch (Exception ignored) {
        }
    }

    private static Object getField(Object obj, String name) {
        try {
            Class<?> c = obj.getClass();
            while (c != null && c != Object.class) {
                try {
                    Field f = c.getDeclaredField(name);
                    f.setAccessible(true);
                    return f.get(obj);
                } catch (NoSuchFieldException e) {
                    c = c.getSuperclass();
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private static Method findMethod(Class<?> cls, String name, Class<?>... params) {
        try {
            Class<?> c = cls;
            while (c != null && c != Object.class) {
                try {
                    Method m = c.getDeclaredMethod(name, params);
                    m.setAccessible(true);
                    return m;
                } catch (NoSuchMethodException e) {
                    c = c.getSuperclass();
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }
}
