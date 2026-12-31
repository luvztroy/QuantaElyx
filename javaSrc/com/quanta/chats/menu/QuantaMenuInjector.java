package com.quanta.chats.menu;

import com.quanta.core.QuantaLog;

import java.util.HashSet;
import java.util.List;

public class QuantaMenuInjector {
    private static final String TAG = "QuantaMenuInjector";

    public static int injectMenuItems(List icons, List items, List options, int[] allowedOptionIds) {
        int injected = 0;
        try {
            HashSet<Integer> allowed = null;
            if (allowedOptionIds != null) {
                allowed = new HashSet<>();
                for (int id : allowedOptionIds) allowed.add(id);
            }
            for (QuantaMenuRegistry.MenuItem item : QuantaMenuRegistry.enabledItems()) {
                if (allowed != null && !allowed.contains(item.optionId)) continue;
                try {
                    Integer iconInt = item.iconRes;
                    Integer optionInt = item.optionId;
                    int insertAt = -1;
                    if (item.positionBefore != -1) {
                        insertAt = findOptionIndex(options, item.positionBefore);
                    } else if (item.positionAfter != -1) {
                        int idx = findOptionIndex(options, item.positionAfter);
                        if (idx != -1) insertAt = idx + 1;
                    } else if (item.insertTop) {
                        insertAt = 0;
                    }
                    if (insertAt != -1) {
                        icons.add(insertAt, iconInt);
                        options.add(insertAt, optionInt);
                        items.add(insertAt, item.text);
                    } else {
                        icons.add(iconInt);
                        options.add(optionInt);
                        items.add(item.text);
                    }
                    injected++;
                } catch (Exception e) {
                    QuantaLog.e(TAG, "inject item " + item.optionId + ": " + e);
                }
            }
        } catch (Exception e) {
            QuantaLog.e(TAG, "injectMenuItems: " + e);
        }
        return injected;
    }

    private static int findOptionIndex(List options, int targetOptionId) {
        try {
            for (int i = 0; i < options.size(); i++) {
                Object o = options.get(i);
                if (o instanceof Integer && ((Integer) o).intValue() == targetOptionId) {
                    return i;
                }
            }
        } catch (Exception e) {
            com.quanta.core.QuantaLog.e("QuantaMenuInjector", "findOptionIndex: caught Exception", e);}
        return -1;
    }

}
