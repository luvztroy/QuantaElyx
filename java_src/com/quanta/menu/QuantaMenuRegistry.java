package com.quanta.menu;

import android.util.Log;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

public class QuantaMenuRegistry {
    private static final String TAG = "QuantaMenu";

    public static class MenuItem {
        public final int handleId;
        public final String text;
        public final int optionId;
        public final int iconRes;
        public final boolean insertTop;
        public final int positionBefore;
        public final int positionAfter;
        public volatile boolean enabled = true;

        MenuItem(int handleId, String text, int optionId, int iconRes, boolean insertTop, int positionBefore, int positionAfter) {
            this.handleId = handleId;
            this.text = text;
            this.optionId = optionId;
            this.iconRes = iconRes;
            this.insertTop = insertTop;
            this.positionBefore = positionBefore;
            this.positionAfter = positionAfter;
        }
    }

    private static final List<MenuItem> items = new ArrayList<>();
    private static final AtomicInteger nextHandle = new AtomicInteger(1);
    private static final Object lock = new Object();

    public static int registerItem(String text, int optionId, int iconRes, boolean insertTop) {
        return registerItem(text, optionId, iconRes, insertTop, -1, -1);
    }

    public static int registerItem(String text, int optionId, int iconRes, boolean insertTop, int positionBefore, int positionAfter) {
        try {
            synchronized (lock) {
                for (MenuItem existing : items) {
                    if (existing.optionId == optionId) {
                        Log.i(TAG, "item already registered: " + optionId);
                        return existing.handleId;
                    }
                }
                int handleId = nextHandle.getAndIncrement();
                items.add(new MenuItem(handleId, text, optionId, iconRes, insertTop, positionBefore, positionAfter));
                Log.i(TAG, "registered item: " + text + " id=" + optionId);
                return handleId;
            }
        } catch (Exception e) {
            Log.e(TAG, "registerItem: " + e);
            return -1;
        }
    }

    public static boolean unregisterItem(int handleId) {
        try {
            synchronized (lock) {
                for (int i = 0; i < items.size(); i++) {
                    if (items.get(i).handleId == handleId) {
                        items.remove(i);
                        Log.i(TAG, "unregistered item handle=" + handleId);
                        return true;
                    }
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "unregisterItem: " + e);
        }
        return false;
    }

    public static MenuItem[] getItemsSnapshot() {
        synchronized (lock) {
            return items.toArray(new MenuItem[0]);
        }
    }

    private static List<MenuItem> enabledSnapshot() {
        synchronized (lock) {
            List<MenuItem> result = new ArrayList<>();
            for (MenuItem item : items) {
                if (item.enabled) result.add(item);
            }
            return result;
        }
    }

    public static int getEnabledItemCount() {
        return enabledSnapshot().size();
    }

    public static String[] getEnabledItemTexts() {
        List<MenuItem> enabled = enabledSnapshot();
        String[] arr = new String[enabled.size()];
        for (int i = 0; i < enabled.size(); i++) arr[i] = enabled.get(i).text;
        return arr;
    }

    public static int[] getEnabledItemOptionIds() {
        List<MenuItem> enabled = enabledSnapshot();
        int[] arr = new int[enabled.size()];
        for (int i = 0; i < enabled.size(); i++) arr[i] = enabled.get(i).optionId;
        return arr;
    }

    public static int[] getEnabledItemIconRes() {
        List<MenuItem> enabled = enabledSnapshot();
        int[] arr = new int[enabled.size()];
        for (int i = 0; i < enabled.size(); i++) arr[i] = enabled.get(i).iconRes;
        return arr;
    }

    public static int[] getEnabledItemPositionBefore() {
        List<MenuItem> enabled = enabledSnapshot();
        int[] arr = new int[enabled.size()];
        for (int i = 0; i < enabled.size(); i++) arr[i] = enabled.get(i).positionBefore;
        return arr;
    }

    public static int[] getEnabledItemPositionAfter() {
        List<MenuItem> enabled = enabledSnapshot();
        int[] arr = new int[enabled.size()];
        for (int i = 0; i < enabled.size(); i++) arr[i] = enabled.get(i).positionAfter;
        return arr;
    }

    public static boolean[] getEnabledItemInsertTop() {
        List<MenuItem> enabled = enabledSnapshot();
        boolean[] arr = new boolean[enabled.size()];
        for (int i = 0; i < enabled.size(); i++) arr[i] = enabled.get(i).insertTop;
        return arr;
    }

    public static MenuItem findByOptionId(int optionId) {
        synchronized (lock) {
            for (MenuItem item : items) {
                if (item.optionId == optionId) return item;
            }
        }
        return null;
    }

    public static void setEnabled(int handleId, boolean enabled) {
        synchronized (lock) {
            for (MenuItem item : items) {
                if (item.handleId == handleId) {
                    item.enabled = enabled;
                    break;
                }
            }
        }
    }

    public static void clear() {
        synchronized (lock) {
            items.clear();
            Log.i(TAG, "registry cleared");
        }
    }

    public static int getItemCount() {
        synchronized (lock) {
            return items.size();
        }
    }
}
