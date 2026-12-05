package com.quanta.menu;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;

public class QuantaMenuHelper {

    public static Object addMenuItem(Object chatActivity, int itemId, int iconResId, String title) {
        try {
            Field headerItemField = findField(chatActivity.getClass(), "headerItem");
            if (headerItemField == null) { return null; }
            headerItemField.setAccessible(true);
            Object headerItem = headerItemField.get(chatActivity);
            if (headerItem == null) { return null; }
    
            Field lazyListField = findField(headerItem.getClass(), "lazyList");
            Field lazyMapField = findField(headerItem.getClass(), "lazyMap");
            if (lazyListField == null || lazyMapField == null) { return null; }
            lazyListField.setAccessible(true);
            lazyMapField.setAccessible(true);
            List<Object> lazyList = (List<Object>) lazyListField.get(headerItem);
            Map<Object, Object> lazyMap = (Map<Object, Object>) lazyMapField.get(headerItem);
            if (lazyList == null || lazyMap == null) { return null; }
    
            Integer key = itemId;
            if (lazyMap.containsKey(key)) {
                        return lazyMap.get(key);
            }

            int insertPosition = lazyList.size();
            try {
                for (int i = 0; i < lazyList.size(); i++) {
                    Object li = lazyList.get(i);
                    Field idField = findField(li.getClass(), "id");
                    if (idField != null) {
                        idField.setAccessible(true);
                        int lid = idField.getInt(li);
                        if (lid == 95) {
                            insertPosition = i;
                            break;
                        }
                    }
                }
            } catch (Exception e) {
            }
    
            Class<?> itemClass = Class.forName("org.telegram.ui.ActionBar.ActionBarMenuItem$Item");
            Class<?> drawableClass = Class.forName("android.graphics.drawable.Drawable");
            Method asSubItem;
            try {
                asSubItem = itemClass.getDeclaredMethod("asSubItem", int.class, int.class, drawableClass, CharSequence.class, boolean.class, boolean.class);
                asSubItem.setAccessible(true);
                    } catch (Exception e) {
                        return null;
            }
            Object item = asSubItem.invoke(null, key, iconResId, null, title, true, false);
            if (item == null) { return null; }
    
            lazyList.add(insertPosition, item);
            lazyMap.put(key, item);

            try {
                Method setShown = headerItem.getClass().getMethod("setSubItemShown", int.class, boolean.class);
                setShown.invoke(headerItem, itemId, true);
                    } catch (Exception e) {
                    }
            return item;
        } catch (Exception e) {
                return null;
        }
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
