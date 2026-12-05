package com.quanta.menu;

import android.util.Log;
import java.util.HashSet;
import java.util.List;

public class QuantaMenuInjector {
    private static final String TAG = "QuantaMenuInjector";

    public static int injectMenuItems(List icons, List items, List options, int[] allowedOptionIds) {
        int injected = 0;
        try {
            int count = QuantaMenuRegistry.getEnabledItemCount();
            if (count == 0) return 0;

            String[] texts = QuantaMenuRegistry.getEnabledItemTexts();
            int[] optionIds = QuantaMenuRegistry.getEnabledItemOptionIds();
            int[] iconRes = QuantaMenuRegistry.getEnabledItemIconRes();
            boolean[] insertTop = QuantaMenuRegistry.getEnabledItemInsertTop();
            int[] posBefore = QuantaMenuRegistry.getEnabledItemPositionBefore();
            int[] posAfter = QuantaMenuRegistry.getEnabledItemPositionAfter();

            HashSet<Integer> allowed = null;
            if (allowedOptionIds != null) {
                allowed = new HashSet<>();
                for (int id : allowedOptionIds) allowed.add(id);
            }

            for (int i = 0; i < count; i++) {
                if (allowed != null && !allowed.contains(optionIds[i])) continue;
                try {
                    Integer iconInt = iconRes[i];
                    Integer optionInt = optionIds[i];
                    int insertAt = -1;
                    if (posBefore[i] != -1) {
                        insertAt = findOptionIndex(options, posBefore[i]);
                    } else if (posAfter[i] != -1) {
                        int idx = findOptionIndex(options, posAfter[i]);
                        if (idx != -1) insertAt = idx + 1;
                    } else if (insertTop[i]) {
                        insertAt = 0;
                    }
                    if (insertAt != -1) {
                        icons.add(insertAt, iconInt);
                        options.add(insertAt, optionInt);
                        items.add(insertAt, texts[i]);
                    } else {
                        icons.add(iconInt);
                        options.add(optionInt);
                        items.add(texts[i]);
                    }
                    injected++;
                } catch (Exception e) {
                    Log.e(TAG, "inject item " + optionIds[i] + ": " + e);
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "injectMenuItems: " + e);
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
        } catch (Exception e) {}
        return -1;
    }

    public static int injectMenuItems(List icons, List items, List options) {
        return injectMenuItems(icons, items, options, null);
    }

    public static boolean isOurOption(int optionId) {
        return QuantaMenuRegistry.findByOptionId(optionId) != null;
    }
}
