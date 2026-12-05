package com.quanta.preview;

import android.content.Context;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import com.quanta.core.QuantaStrings;

import org.telegram.messenger.LocaleController;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;

public class ProfilePreview extends FrameLayout {

    public ProfilePreview(Context context, boolean mutualEnabled, boolean unifyEnabled) {
        super(context);
        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setBackgroundColor(themeColor("key_windowBackgroundWhite"));
        addView(column, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));

        View mutualCell = buildCell(context,
                QuantaStrings.get("mutual_contact", "Mutual contact"),
                QuantaStrings.get("both_saved_as_contacts", "Both saved as contacts"),
                true);
        if (mutualCell != null) {
            if (!mutualEnabled) {
                mutualCell.setAlpha(0.35f);
            }
            column.addView(mutualCell, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        }

        View usernameCell = buildCell(context,
                unifyEnabled ? "@username" : "t.me/username",
                unifyEnabled ? tgString("Username", "Username") : tgString("InviteLink", "Invite Link"),
                false);
        if (usernameCell != null) {
            column.addView(usernameCell, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        }
    }

    private View buildCell(Context context, String text, String value, boolean divider) {
        try {
            Class<?> cellClass = Class.forName("org.telegram.ui.Cells.TextDetailCell");
            Constructor<?> ctor = cellClass.getConstructor(Context.class);
            Object cell = ctor.newInstance(context);
            Method setText = cellClass.getMethod("setTextAndValue", CharSequence.class, CharSequence.class, boolean.class);
            setText.invoke(cell, text, value, divider);
            View view = (View) cell;
            view.setClickable(false);
            view.setFocusable(false);
            return view;
        } catch (Throwable t) {
            return null;
        }
    }

    private String tgString(String field, String fallback) {
        try {
            Class<?> rString = Class.forName("org.telegram.messenger.R$string");
            int resId = rString.getField(field).getInt(null);
            String s = LocaleController.getString(resId);
            if (s != null && !s.startsWith("LOC_ERR") && !s.isEmpty()) {
                return s;
            }
        } catch (Throwable t) {
        }
        return fallback;
    }

    private static int themeColor(String keyName) {
        try {
            Class<?> themeClass = Class.forName("org.telegram.ui.ActionBar.Theme");
            java.lang.reflect.Field keyField = themeClass.getField(keyName);
            int key = keyField.getInt(null);
            Method getColor = themeClass.getMethod("getColor", int.class);
            return (Integer) getColor.invoke(null, key);
        } catch (Throwable t) {
            return 0xFFFFFFFF;
        }
    }
}
