package com.quanta.chats.menu;

import com.quanta.core.QuantaClient;
import com.quanta.core.QuantaLog;

import android.view.View;
import android.view.ViewGroup;


import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;

public class QuantaMenuHelper {

    public static Object addMenuItem(Object chatActivity, final int itemId,
            int iconResId, String title) {
        try {
            Field headerItemField = findField(chatActivity.getClass(), "headerItem");
            if (headerItemField == null) return null;
            headerItemField.setAccessible(true);
            final Object headerItem = headerItemField.get(chatActivity);
            if (headerItem == null) return null;
            Map<Object, Object> lazyMap = lazyMap(headerItem);
            Integer key = Integer.valueOf(itemId);
            if (lazyMap != null && lazyMap.containsKey(key)) {
                com.quanta.core.QuantaLog.i("QuantaMenuHelper",
                    "[menu] lazy item duplicate skipped id=" + itemId);
                return lazyMap.get(key);
            }
            Method add = headerItem.getClass().getMethod("lazilyAddSubItem",
                int.class, int.class, CharSequence.class);
            final Object item = add.invoke(headerItem, key,
                Integer.valueOf(iconResId), title);
            if (item == null) return null;
            List<Object> lazyList = lazyList(headerItem);
            if (lazyList != null) {
                lazyList.remove(item);
                int insertPosition = lazyList.size();
                for (int i = 0; i < lazyList.size(); i++) {
                    Object candidate = lazyList.get(i);
                    Field idField = findField(candidate.getClass(), "id");
                    if (idField != null) {
                        idField.setAccessible(true);
                        if (idField.getInt(candidate) == 95) {
                            insertPosition = i;
                            break;
                        }
                    }
                }
                lazyList.add(insertPosition, item);
                com.quanta.core.QuantaLog.i("QuantaMenuHelper",
                    "[menu] lazy item added id=" + itemId
                    + " position=" + insertPosition);
            }
            try {
                Method setShown = headerItem.getClass().getMethod(
                    "setSubItemShown", int.class, boolean.class);
                setShown.invoke(headerItem, key, Boolean.TRUE);
            } catch (Exception e) {
                com.quanta.core.QuantaLog.e("QuantaMenuHelper",
                    "[menu] lazy item shown failed id=" + itemId, e);
            }
            final WeakReference<Object> headerRef =
                new WeakReference<Object>(headerItem);
            final WeakReference<Object> itemRef =
                new WeakReference<Object>(item);
            QuantaClient.registerCleanup(
                "menu-lazy-" + itemId + "-" + System.identityHashCode(headerItem),
                new Runnable() {
                    @Override public void run() {
                        try {
                            Object header = headerRef.get();
                            Object lazyItem = itemRef.get();
                            if (header != null) {
                                List<Object> list = lazyList(header);
                                if (list != null) list.remove(lazyItem);
                                Map<Object, Object> map = lazyMap(header);
                                if (map != null
                                        && map.get(Integer.valueOf(itemId)) == lazyItem) {
                                    map.remove(Integer.valueOf(itemId));
                                }
                            }
                            Object view = null;
                            if (lazyItem != null) {
                                try {
                                    view = lazyItem.getClass()
                                        .getMethod("getView").invoke(lazyItem);
                                } catch (NoSuchMethodException missing) {
                                    Field viewField = findField(
                                        lazyItem.getClass(), "view");
                                    if (viewField != null) {
                                        viewField.setAccessible(true);
                                        view = viewField.get(lazyItem);
                                    } else {
                                        com.quanta.core.QuantaLog.i(
                                            "QuantaMenuHelper",
                                            "[menu] lazy item view absent id="
                                            + itemId);
                                    }
                                }
                            }
                            if (view instanceof View) {
                                View itemView = (View) view;
                                itemView.setOnClickListener(null);
                                if (itemView.getParent() instanceof ViewGroup) {
                                    ((ViewGroup) itemView.getParent())
                                        .removeView(itemView);
                                } else {
                                    itemView.setVisibility(View.GONE);
                                }
                            }
                            com.quanta.core.QuantaLog.i("QuantaMenuHelper",
                                "[menu] lazy item cleanup done id=" + itemId);
                        } catch (Throwable t) {
                            com.quanta.core.QuantaLog.e("QuantaMenuHelper",
                                "[menu] lazy item cleanup failed id=" + itemId, t);
                        }
                    }
                });
            return item;
        } catch (Exception e) {
            com.quanta.core.QuantaLog.e("QuantaMenuHelper",
                "[menu] lazy item add failed id=" + itemId, e);
            return null;
        }
    }

    private static List<Object> lazyList(Object headerItem) throws Exception {
        Field field = findField(headerItem.getClass(), "lazyList");
        if (field == null) return null;
        field.setAccessible(true);
        Object value = field.get(headerItem);
        return value instanceof List ? (List<Object>) value : null;
    }

    private static Map<Object, Object> lazyMap(Object headerItem) throws Exception {
        Field field = findField(headerItem.getClass(), "lazyMap");
        if (field == null) return null;
        field.setAccessible(true);
        Object value = field.get(headerItem);
        return value instanceof Map ? (Map<Object, Object>) value : null;
    }

    private static Field findField(Class<?> cls, String name) {
        Class<?> c = cls;
        while (c != null) {
            try {
                return c.getDeclaredField(name);
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            }
        }
        return null;
    }
}
