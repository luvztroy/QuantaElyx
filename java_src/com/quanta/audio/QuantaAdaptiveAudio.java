package com.quanta.audio;

import java.lang.reflect.Field;

public class QuantaAdaptiveAudio {
    private static final String TAG = "QuantaAdaptiveAudio";

    public static void applyAdaptiveWidth(Object cell) {
        try {
            Class<?> cellClass = cell.getClass();

            Field documentAttachTypeField = findField(cellClass, "documentAttachType");
            if (documentAttachTypeField == null) return;
            documentAttachTypeField.setAccessible(true);
            int documentAttachType = documentAttachTypeField.getInt(cell);
            if (documentAttachType != 3) return;

            Field documentAttachField = findField(cellClass, "documentAttach");
            if (documentAttachField == null) return;
            documentAttachField.setAccessible(true);
            Object documentAttach = documentAttachField.get(cell);
            if (documentAttach == null) return;

            double duration = 0;
            Field attributesField = findField(documentAttach.getClass(), "attributes");
            if (attributesField == null) return;
            attributesField.setAccessible(true);
            Object attributes = attributesField.get(documentAttach);
            if (attributes == null) return;
            int attrSize = (Integer) attributes.getClass().getMethod("size").invoke(attributes);
            for (int a = 0; a < attrSize; a++) {
                Object attr = attributes.getClass().getMethod("get", int.class).invoke(attributes, a);
                if (attr.getClass().getName().contains("TL_documentAttributeAudio")) {
                    Field durationField = findField(attr.getClass(), "duration");
                    if (durationField != null) {
                        durationField.setAccessible(true);
                        duration = durationField.getDouble(attr);
                    }
                    break;
                }
            }
            if (duration <= 0) return;

            int extra = 0;
            if (duration >= 180) {
                extra = dp(120);
            } else if (duration >= 120) {
                extra = dp(80);
            } else if (duration >= 60) {
                extra = dp(40);
            }
            if (extra == 0) return;

            Field backgroundWidthField = findField(cellClass, "backgroundWidth");
            if (backgroundWidthField == null) return;
            backgroundWidthField.setAccessible(true);
            int currentWidth = backgroundWidthField.getInt(cell);

            Class<?> androidUtilitiesClass = Class.forName("org.telegram.messenger.AndroidUtilities");
            Field displaySizeField = androidUtilitiesClass.getDeclaredField("displaySize");
            displaySizeField.setAccessible(true);
            Object displaySize = displaySizeField.get(null);
            int displayWidth = displaySize.getClass().getField("x").getInt(displaySize);
            int screenLimit = displayWidth - dp(75);

            int newWidth = Math.min(currentWidth + extra, screenLimit);
            backgroundWidthField.setInt(cell, newWidth);

            try {
                Field wasLayoutField = findField(cellClass, "wasLayout");
                if (wasLayoutField != null) {
                    wasLayoutField.setAccessible(true);
                    wasLayoutField.setBoolean(cell, false);
                }
                Field forcedLayoutField = findField(cellClass, "forcedLayout");
                if (forcedLayoutField != null) {
                    forcedLayoutField.setAccessible(true);
                    forcedLayoutField.setBoolean(cell, true);
                }
            } catch (Exception e) {
            }

            try {
                Class<?> messageObjectClass = Class.forName("org.telegram.messenger.MessageObject");
                Field messageObjectField = findField(cellClass, "messageObject");
                if (messageObjectField != null) {
                    messageObjectField.setAccessible(true);
                    Object messageObject = messageObjectField.get(cell);
                    if (messageObject != null) {
                        messageObjectClass.getMethod("resetLayout").invoke(messageObject);
                    }
                }
            } catch (Exception e) {
            }
            try {
                cellClass.getMethod("requestLayout").invoke(cell);
                cellClass.getMethod("invalidate").invoke(cell);
            } catch (Exception e) {
            }
        } catch (Exception e) {
        }
    }

    private static int dp(float value) {
        try {
            Class<?> androidUtilitiesClass = Class.forName("org.telegram.messenger.AndroidUtilities");
            return (Integer) androidUtilitiesClass.getMethod("dp", float.class).invoke(null, value);
        } catch (Exception e) {
            return (int) value;
        }
    }

    private static Field findField(Class<?> cls, String name) {
        while (cls != null) {
            try {
                return cls.getDeclaredField(name);
            } catch (NoSuchFieldException e) {
                cls = cls.getSuperclass();
            }
        }
        return null;
    }
}
