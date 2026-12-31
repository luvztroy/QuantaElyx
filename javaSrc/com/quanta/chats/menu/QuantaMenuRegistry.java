package com.quanta.chats.menu;

import com.quanta.core.QuantaLog;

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

    public static int registerItem(String text, int optionId, int iconRes, boolean insertTop, int positionBefore, int positionAfter) {
        try {
            synchronized (lock) {
                for (MenuItem existing : items) {
                    if (existing.optionId == optionId) {
                        QuantaLog.i(TAG, "item already registered: " + optionId);
                        return existing.handleId;
                    }
                }
                int handleId = nextHandle.getAndIncrement();
                items.add(new MenuItem(handleId, text, optionId, iconRes, insertTop, positionBefore, positionAfter));
                QuantaLog.i(TAG, "registered item: " + text + " id=" + optionId);
                return handleId;
            }
        } catch (Exception e) {
            QuantaLog.e(TAG, "registerItem: " + e);
            return -1;
        }
    }

    public static List<MenuItem> enabledItems() {
        synchronized (lock) {
            List<MenuItem> result = new ArrayList<>();
            for (MenuItem item : items) {
                if (item.enabled) result.add(item);
            }
            return result;
        }
    }

    public static void clear() {
        synchronized (lock) {
            int count = items.size();
            items.clear();
            QuantaLog.i(TAG, "[memory] menu registry cleared=" + count);
        }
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

}
