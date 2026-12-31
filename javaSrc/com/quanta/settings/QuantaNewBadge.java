package com.quanta.settings;

import com.quanta.core.QuantaLog;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.SpannableStringBuilder;

public class QuantaNewBadge {

    public static final int PINNED = 1001;
    public static final int UPDATE = 1002;
    public static final int SELECTION = 1003;
    public static final int REPORT = 1004;
    public static final int HIDE_FOLDERS = 1005;
    public static final int SETTINGS_DESIGN = 1006;
    public static final int PLUGIN_ENGINE = 1009;
    public static final int PERM_AUDIT = 1011;
    public static final int PERM_PENDING = 1012;
    public static final int PERM_RECOVERY = 1013;
    public static final int PERM_REMOVE_DATA = 1014;
    public static final int PERM_INSTALL_SOURCE = 1015;
    public static final int TELEMETRY = 1016;
    public static final int BATCH_PERMISSION_PREVIEW = 1017;
    public static final int UPI = 1018;
    public static final int PLUGIN_PRESETS = 1019;
    public static final int OWN_BOT = 1020;
    public static final int EXPERIMENTAL = 1021;
    public static final int VOICE_VIDEO = 1022;
    public static final int COPY_PASTE_DOCUMENT = 1023;
    public static final int PHOTOS_VIDEOS = 1024;
    public static final int RECENT_CHANGES = 1025;
    public static final int QUANTA_ID = 1026;
    public static final int PINNED_EMOJIS = 1027;
    public static final int CONTEXT_MENU = 1028;
    public static final int VIEW_REPORTS = 1029;

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("quanta_config", Context.MODE_PRIVATE);
    }

    public static boolean isSeen(Context context, int type) {
        try {
            return prefs(context).getBoolean("new_seen_" + type, false);
        } catch (Throwable t) {
            return true;
        }
    }

    public static void hideNew(Context context, int type) {
        try {
            prefs(context).edit().putBoolean("new_seen_" + type, true).apply();
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNewBadge", "hideNew failed", t);
        }
    }

    public static CharSequence withNew(Context context, int type, CharSequence title) {
        if (context == null || isSeen(context, type)) {
            return title;
        }
        return withPill(title, null, "key_premiumGradient1");
    }

    static CharSequence withPill(CharSequence title, String label,
            String colorKey) {
        try {
            SpannableStringBuilder text = new SpannableStringBuilder(title);
            if (title.length() > 0) {
                text.append("  ");
            }
            text.append("d");
            Object span = Class.forName("org.telegram.ui.FilterCreateActivity$NewSpan")
                .getConstructor(float.class).newInstance(10f);
            span.getClass().getMethod("setColor", int.class)
                .invoke(span, themeColor(colorKey));
            if (label != null) {
                span.getClass().getMethod("setText", CharSequence.class)
                    .invoke(span, label);
            }
            text.setSpan(span, text.length() - 1, text.length(), 0);
            return text;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNewBadge", "withPill failed", t);
            return label == null ? title : label;
        }
    }

    private static int themeColor(String keyName) throws Exception {
        Class<?> themeClass = Class.forName("org.telegram.ui.ActionBar.Theme");
        int key = themeClass.getField(keyName).getInt(null);
        return (Integer) themeClass.getMethod("getColor", int.class).invoke(null, key);
    }
}
