package com.quanta.chats.audio;

import com.quanta.core.QuantaLog;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

public class QuantaAdaptiveAudio {
    private static final Map<String, Field> fieldCache =
        new ConcurrentHashMap<String, Field>();
    private static final Set<String> fieldMisses =
        ConcurrentHashMap.newKeySet();
    private static final Map<Object, Integer> appliedWidths =
        new WeakHashMap<Object, Integer>();
    private static final Map<Object, Object> appliedMessages =
        new WeakHashMap<Object, Object>();
    private static volatile Method dpMethod;
    private static volatile Field displaySizeField;
    private static volatile Field displayXField;
    private static volatile Field documentAttachTypeField;
    private static volatile Field documentAttachField;
    private static volatile Field attributesField;
    private static volatile Field durationField;
    private static volatile Field backgroundWidthField;
    private static volatile Field currentMessageObjectField;
    private static volatile int cachedScreenX;
    private static volatile int dp40;
    private static volatile int dp75;
    private static volatile int dp80;
    private static volatile int dp120;

    public static void applyAdaptiveWidth(Object cell) {
        try {
            Class<?> cellClass = cell.getClass();
            if (documentAttachTypeField == null) documentAttachTypeField = findField(cellClass, "documentAttachType");
            if (documentAttachTypeField == null
                    || documentAttachTypeField.getInt(cell) != 3) return;
            if (documentAttachField == null) documentAttachField = findField(cellClass, "documentAttach");
            if (documentAttachField == null) return;
            Object documentAttach = documentAttachField.get(cell);
            if (documentAttach == null) return;
            if (attributesField == null) attributesField = findField(documentAttach.getClass(), "attributes");
            if (attributesField == null) return;
            Object attributes = attributesField.get(documentAttach);
            if (!(attributes instanceof List)) return;
            double duration = 0;
            List<?> attributeList = (List<?>) attributes;
            for (int a = 0; a < attributeList.size(); a++) {
                Object attr = attributeList.get(a);
                if (attr != null && attr.getClass().getName()
                        .contains("TL_documentAttributeAudio")) {
                    if (durationField == null) durationField = findField(attr.getClass(), "duration");
                    if (durationField != null) {
                        duration = durationField.getDouble(attr);
                    }
                    break;
                }
            }
            if (duration < 60) return;
            if (backgroundWidthField == null) backgroundWidthField = findField(cellClass, "backgroundWidth");
            if (backgroundWidthField == null) return;
            int currentWidth = backgroundWidthField.getInt(cell);
            if (currentMessageObjectField == null) {
                currentMessageObjectField = findField(cellClass, "currentMessageObject");
            }
            Object message = currentMessageObjectField == null ? null
                : currentMessageObjectField.get(cell);
            Integer applied = appliedWidths.get(cell);
            if (message != null && appliedMessages.get(cell) == message
                    && applied != null && applied.intValue() == currentWidth) return;
            if (displaySizeField == null) {
                displaySizeField = Class.forName(
                    "org.telegram.messenger.AndroidUtilities")
                    .getDeclaredField("displaySize");
                displaySizeField.setAccessible(true);
            }
            Object displaySize = displaySizeField.get(null);
            if (displayXField == null) {
                displayXField = displaySize.getClass().getField("x");
            }
            int screenX = displayXField.getInt(displaySize);
            if (screenX != cachedScreenX) {
                dp40 = dp(40);
                dp75 = dp(75);
                dp80 = dp(80);
                dp120 = dp(120);
                cachedScreenX = screenX;
            }
            int extra = duration >= 180 ? dp120
                : duration >= 120 ? dp80 : dp40;
            int target = Math.min(currentWidth + extra, screenX - dp75);
            if (target != currentWidth) {
                backgroundWidthField.setInt(cell, target);
            }
            appliedWidths.put(cell, Integer.valueOf(target));
            if (message != null) appliedMessages.put(cell, message);
        } catch (Exception e) {
            com.quanta.core.QuantaLog.e("QuantaAdaptiveAudio", "applyAdaptiveWidth: caught Exception", e);
        }
    }

    private static int dp(float value) {
        try {
            if (dpMethod == null) {
                dpMethod = Class.forName(
                    "org.telegram.messenger.AndroidUtilities")
                    .getMethod("dp", float.class);
            }
            return ((Number) dpMethod.invoke(null, Float.valueOf(value))).intValue();
        } catch (Exception e) {
            return (int) value;
        }
    }

    private static Field findField(Class<?> cls, String name) {
        String key = cls.getName() + "#" + name;
        Field cached = fieldCache.get(key);
        if (cached != null) return cached;
        if (fieldMisses.contains(key)) return null;
        for (Class<?> c = cls; c != null; c = c.getSuperclass()) {
            try {
                Field field = c.getDeclaredField(name);
                field.setAccessible(true);
                fieldCache.put(key, field);
                return field;
            } catch (NoSuchFieldException ignored) {
            }
        }
        fieldMisses.add(key);
        return null;
    }
}
