package com.quanta.appearance.profile;

import com.quanta.core.QuantaLog;
import com.quanta.core.QuantaStrings;


import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

public class QuantaMutualContact {
    private static final int VIEW_TYPE_TEXT_DETAIL = 2;
    private static final Map<Object, Integer> mutualRows =
        Collections.synchronizedMap(new WeakHashMap<Object, Integer>());
    private static volatile Field this0Field;
    private static volatile Field itemViewField;
    private static volatile Method setTextAndValueMethod;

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
                Field listViewField = findField(activity.getClass(), "listView");
                if (listViewField == null) throw new NoSuchFieldException("listView");
                listViewField.setAccessible(true);
                Object listView = listViewField.get(activity);
                if (listView != null) {
                    Object pool = listView.getClass().getMethod("getRecycledViewPool").invoke(listView);
                    if (pool != null) {
                        pool.getClass().getMethod("clear").invoke(pool);
                    }
                }
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.w("QuantaMutualContact", "onUpdateRowsIds: skipped " + ignored);}
            return pos;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.w("QuantaMutualContact", "onUpdateRowsIds: skipped " + t);
            return -1;
        }
    }

    public static int getItemViewType(Object adapter, long position) {
        if (mutualRows.isEmpty()) {
            return -1;
        }
        try {
            if (this0Field == null || this0Field.getDeclaringClass() != adapter.getClass()) {
                this0Field = findField(adapter.getClass(), "this$0");
                this0Field.setAccessible(true);
            }
            Object activity = this0Field.get(adapter);
            Integer row = mutualRows.get(activity);
            if (row != null && row == (int) position) {
                return VIEW_TYPE_TEXT_DETAIL;
            }
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.w("QuantaMutualContact", "getItemViewType: skipped " + ignored);}
        return -1;
    }

    public static boolean onBindViewHolder(Object adapter, Object holder, long position) {
        if (mutualRows.isEmpty()) {
            return false;
        }
        try {
            if (this0Field == null || this0Field.getDeclaringClass() != adapter.getClass()) {
                this0Field = findField(adapter.getClass(), "this$0");
                this0Field.setAccessible(true);
            }
            Object activity = this0Field.get(adapter);
            Integer row = mutualRows.get(activity);
            if (row == null || row != (int) position) {
                return false;
            }
            if (itemViewField == null) {
                itemViewField = holder.getClass().getField("itemView");
            }
            Object itemView = itemViewField.get(holder);
            if (setTextAndValueMethod == null) {
                setTextAndValueMethod = itemView.getClass().getMethod(
                    "setTextAndValue", CharSequence.class,
                    CharSequence.class, boolean.class);
            }
            setTextAndValueMethod.invoke(itemView,
                    QuantaStrings.getString(QuantaStrings.MUTUAL_CONTACT, "Mutual contact"),
                    QuantaStrings.getString(QuantaStrings.BOTH_SAVED_AS_CONTACTS, "Both saved as contacts"),
                    true);
            return true;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.w("QuantaMutualContact", "onBindViewHolder: skipped " + t);
            return false;
        }
    }

    private static Object getAdapter(Object activity) {
        try {
            Field f = findField(activity.getClass(), "listAdapter");
            if (f == null) throw new NoSuchFieldException("listAdapter");
            f.setAccessible(true);
            return f.get(activity);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.w("QuantaMutualContact", "getAdapter: skipped " + t);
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
            com.quanta.core.QuantaLog.w("QuantaMutualContact", "isMutualContact: skipped " + t);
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
            for (Class<?> c = activity.getClass(); c != null; c = c.getSuperclass()) {
              for (Field f : c.getDeclaredFields()) {
                if (f.getType() == int.class && f.getName().endsWith("Row")) {
                    f.setAccessible(true);
                    int v = f.getInt(activity);
                    if (v >= pos) {
                        f.setInt(activity, v + 1);
                    }
                }
              }
            }
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.w("QuantaMutualContact", "shiftRows: skipped " + ignored);}
    }

    private static void incrementRowCount(Object activity) {
        try {
            Field f = findField(activity.getClass(), "rowCount");
            if (f == null) throw new NoSuchFieldException("rowCount");
            f.setAccessible(true);
            f.setInt(activity, f.getInt(activity) + 1);
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.w("QuantaMutualContact", "incrementRowCount: skipped " + ignored);}
    }

    private static int getIntField(Object obj, String name) {
        try {
            Field f = findField(obj.getClass(), name);
            if (f == null) throw new NoSuchFieldException(name);
            f.setAccessible(true);
            return f.getInt(obj);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.w("QuantaMutualContact", "getIntField: skipped " + name + " " + t);
            return -1;
        }
    }

    private static long getLongField(Object obj, String name) {
        try {
            Field f = findField(obj.getClass(), name);
            if (f == null) throw new NoSuchFieldException(name);
            f.setAccessible(true);
            return f.getLong(obj);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.w("QuantaMutualContact", "getLongField: skipped " + name + " " + t);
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
