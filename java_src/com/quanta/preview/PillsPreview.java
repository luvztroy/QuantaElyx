package com.quanta.preview;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.quanta.core.QuantaStrings;

import org.telegram.messenger.AndroidUtilities;

import java.lang.reflect.Method;

public class PillsPreview extends FrameLayout {

    private static final String[][] PILLS = {
            {"filter_all", "All"},
            {"filter_recently_updated", "Recently Updated"},
            {"filter_quanta", "Quanta!"},
            {"filter_enabled", "Enabled"},
            {"filter_disabled", "Disabled"},
    };

    public PillsPreview(Context context, boolean chips) {
        super(context);
        HorizontalScrollView scrollView = new HorizontalScrollView(context);
        scrollView.setHorizontalScrollBarEnabled(false);
        scrollView.setClipToPadding(false);
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(15), AndroidUtilities.dp(12), AndroidUtilities.dp(8));
        scrollView.addView(row, new HorizontalScrollView.LayoutParams(
                HorizontalScrollView.LayoutParams.WRAP_CONTENT, HorizontalScrollView.LayoutParams.WRAP_CONTENT));
        addView(scrollView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));

        float radius = AndroidUtilities.dp(chips ? 8 : 16);
        int divider = themeColor("key_divider");
        for (int idx = 0; idx < PILLS.length; idx++) {
            boolean selected = idx == 0;
            TextView pill = new TextView(context);
            pill.setText(QuantaStrings.get(PILLS[idx][0], PILLS[idx][1]));
            pill.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
            pill.setGravity(Gravity.CENTER);
            pill.setSingleLine(true);
            pill.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(6), AndroidUtilities.dp(16), AndroidUtilities.dp(6));
            pill.setClickable(false);
            pill.setFocusable(false);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(radius);
            if (selected) {
                int line = themeColor("key_actionBarTabLine");
                bg.setColor((line & 0x00FFFFFF) | 0x1F000000);
                pill.setTextColor(themeColor("key_actionBarTabActiveText"));
            } else {
                bg.setColor(themeColor("key_windowBackgroundWhite"));
                pill.setTextColor(themeColor("key_actionBarTabUnactiveText"));
            }
            bg.setStroke(AndroidUtilities.dp(1), divider);
            pill.setBackground(bg);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            int margin = AndroidUtilities.dp(4);
            lp.setMargins(margin, 0, margin, 0);
            pill.setLayoutParams(lp);
            row.addView(pill);
        }
    }

    private static int themeColor(String keyName) {
        try {
            Class<?> themeClass = Class.forName("org.telegram.ui.ActionBar.Theme");
            java.lang.reflect.Field keyField = themeClass.getField(keyName);
            int key = keyField.getInt(null);
            Method getColor = themeClass.getMethod("getColor", int.class);
            return (Integer) getColor.invoke(null, key);
        } catch (Throwable t) {
            return 0xFF000000;
        }
    }
}
