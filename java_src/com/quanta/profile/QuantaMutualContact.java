package com.quanta.profile;

import com.quanta.core.QuantaStrings;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class QuantaMutualContact {
    private static final int VIEW_TYPE_TEXT_DETAIL = 2;
    private static final Map<Object, Integer> mutualRows = new ConcurrentHashMap<>();

    private static final String[] ANCHORS = {
        "phoneRow", "bizHoursRow", "bizLocationRow", "usernameRow",
        "userInfoRow", "birthdayRow", "infoHeaderRow", "infoHeaderRowEmpty"
    };

    public static int onUpdateRowsIds(Object activity) {
        try {
            if (!isMutualContact(activity)) {
                mutualRows.remove(activity);
                return -1;
            }
            int pos = calculateInsertPosition(activity);
            if (pos == -1) {
                mutualRows.remove(activity);
                return -1;
            }
            shiftRows(activity, pos);
            incrementRowCount(activity);
            mutualRows.put(activity, pos);
            try {
                Object adapter = getAdapter(activity);
                if (adapter != null) {
                    adapter.getClass().getMethod("notifyDataSetChanged").invoke(adapter);
                }
                Field listViewField = activity.getClass().getDeclaredField("listView");
                listViewField.setAccessible(true);
                Object listView = listViewField.get(activity);
                if (listView != null) {
                    Object pool = listView.getClass().getMethod("getRecycledViewPool").invoke(listView);
                    if (pool != null) {
                        pool.getClass().getMethod("clear").invoke(pool);
                    }
                }
            } catch (Throwable ignored) {}
            return pos;
        } catch (Throwable t) {
            return -1;
        }
    }

    public static int getItemViewType(Object adapter, long position) {
        try {
            Field this0 = adapter.getClass().getDeclaredField("this$0");
            this0.setAccessible(true);
            Object activity = this0.get(adapter);
            Integer row = mutualRows.get(activity);
            if (row != null && row == (int) position) {
                return VIEW_TYPE_TEXT_DETAIL;
            }
        } catch (Throwable ignored) {}
        return -1;
    }

    public static boolean onBindViewHolder(Object adapter, Object holder, long position) {
        try {
            Field this0 = adapter.getClass().getDeclaredField("this$0");
            this0.setAccessible(true);
            Object activity = this0.get(adapter);
            Integer row = mutualRows.get(activity);
            if (row == null || row != (int) position) {
                return false;
            }
            Field itemViewField = holder.getClass().getField("itemView");
            Object itemView = itemViewField.get(holder);
            itemView.getClass()
                .getMethod("setTextAndValue", CharSequence.class, CharSequence.class, boolean.class)
                .invoke(itemView,
                    QuantaStrings.get("mutual_contact", "Mutual contact"),
                    QuantaStrings.get("both_saved_as_contacts", "Both saved as contacts"),
                    true);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static Object getAdapter(Object activity) {
        try {
            Field f = activity.getClass().getDeclaredField("listAdapter");
            f.setAccessible(true);
            return f.get(activity);
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean isMutualContact(Object activity) {
        try {
            long userId = getLongField(activity, "userId");
            if (userId == 0) return false;
            Class<?> ucClass = Class.forName("org.telegram.messenger.UserConfig");
            int account = ucClass.getField("selectedAccount").getInt(null);
            Class<?> mcClass = Class.forName("org.telegram.messenger.MessagesController");
            Object controller = mcClass.getMethod("getInstance", int.class).invoke(null, account);
            if (controller == null) return false;
            Object user = controller.getClass()
                .getMethod("getUser", Long.class)
                .invoke(controller, userId);
            if (user == null) return false;
            Field f = findField(user.getClass(), "mutual_contact");
            if (f == null) return false;
            f.setAccessible(true);
            return f.getBoolean(user);
        } catch (Throwable t) {
            return false;
        }
    }

    private static int calculateInsertPosition(Object activity) {
        for (String name : ANCHORS) {
            int v = getIntField(activity, name);
            if (v != -1) return v + 1;
        }
        return -1;
    }

    private static void shiftRows(Object activity, int pos) {
        try {
            for (Field f : activity.getClass().getDeclaredFields()) {
                if (f.getType() == int.class && f.getName().endsWith("Row")) {
                    f.setAccessible(true);
                    int v = f.getInt(activity);
                    if (v >= pos) {
                        f.setInt(activity, v + 1);
                    }
                }
            }
        } catch (Throwable ignored) {}
    }

    private static void incrementRowCount(Object activity) {
        try {
            Field f = activity.getClass().getDeclaredField("rowCount");
            f.setAccessible(true);
            f.setInt(activity, f.getInt(activity) + 1);
        } catch (Throwable ignored) {}
    }

    private static int getIntField(Object obj, String name) {
        try {
            Field f = obj.getClass().getDeclaredField(name);
            f.setAccessible(true);
            return f.getInt(obj);
        } catch (Throwable t) {
            return -1;
        }
    }

    private static long getLongField(Object obj, String name) {
        try {
            Field f = obj.getClass().getDeclaredField(name);
            f.setAccessible(true);
            return f.getLong(obj);
        } catch (Throwable t) {
            return 0;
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
