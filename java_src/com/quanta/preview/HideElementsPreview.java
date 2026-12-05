package com.quanta.preview;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.view.View;
import android.widget.FrameLayout;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;

public class HideElementsPreview extends FrameLayout {

    private boolean hideOpenButton;
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint buttonPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint buttonTextPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private String openText;

    public HideElementsPreview(Context context, boolean hideOpenButton) {
        super(context);
        this.hideOpenButton = hideOpenButton;
        setWillNotDraw(false);
        openText = getOpenText();
        buttonTextPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        buttonTextPaint.setTextSize(AndroidUtilities.dp(14));
    }

    private String getOpenText() {
        try {
            String s = com.quanta.core.QuantaStrings.get("open", null);
            if (s != null && !s.isEmpty()) {
                return s;
            }
            s = LocaleController.getString(R.string.BotOpen);
            if (s != null && !s.startsWith("LOC_ERR") && !s.isEmpty()) {
                return s;
            }
        } catch (Throwable t) {
        }
        return "Open";
    }

    public void setHideOpenButton(boolean hide) {
        if (hideOpenButton != hide) {
            hideOpenButton = hide;
            invalidate();
        }
    }

    private static int themeColor(String keyName) {
        try {
            Class<?> themeClass = Class.forName("org.telegram.ui.ActionBar.Theme");
            java.lang.reflect.Field keyField = themeClass.getField(keyName);
            int key = keyField.getInt(null);
            java.lang.reflect.Method getColor = themeClass.getMethod("getColor", int.class);
            return (Integer) getColor.invoke(null, key);
        } catch (Throwable t) {
            return 0xFF000000;
        }
    }

    private static int themeMultAlpha(int color, float alpha) {
        try {
            Class<?> themeClass = Class.forName("org.telegram.ui.ActionBar.Theme");
            java.lang.reflect.Method multAlpha = themeClass.getMethod("multAlpha", int.class, float.class);
            return (Integer) multAlpha.invoke(null, color, alpha);
        } catch (Throwable t) {
            return color;
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getMeasuredWidth();

        linePaint.setColor(themeMultAlpha(themeColor("key_listSelector"), 1.0f));

        float avatarSize = AndroidUtilities.dp(56);
        float avatarLeft = AndroidUtilities.dp(15);
        float avatarTop = AndroidUtilities.dp(8);
        rect.set(avatarLeft, avatarTop, avatarLeft + avatarSize, avatarTop + avatarSize);
        canvas.drawRoundRect(rect, avatarSize / 2f, avatarSize / 2f, linePaint);

        float textStart = AndroidUtilities.dp(89);

        float lineH = AndroidUtilities.dp(8);
        float corner = AndroidUtilities.dp(4);

        rect.set(textStart, AndroidUtilities.dp(22), textStart + w * 0.5f, AndroidUtilities.dp(22) + lineH);
        canvas.drawRoundRect(rect, corner, corner, linePaint);

        rect.set(textStart, AndroidUtilities.dp(44), textStart + w * 0.34f, AndroidUtilities.dp(44) + lineH);
        canvas.drawRoundRect(rect, corner, corner, linePaint);

        if (!hideOpenButton) {
            buttonTextPaint.setColor(themeColor("key_featuredStickers_buttonText"));
            float textW = buttonTextPaint.measureText(openText);
            float btnW = textW + AndroidUtilities.dp(26);
            float btnH = AndroidUtilities.dp(28);
            float btnRight = w - AndroidUtilities.dp(13);
            float btnTop = AndroidUtilities.dp(36);
            rect.set(btnRight - btnW, btnTop, btnRight, btnTop + btnH);
            buttonPaint.setColor(themeColor("key_featuredStickers_addButton"));
            canvas.drawRoundRect(rect, btnH / 2f, btnH / 2f, buttonPaint);
            float ty = btnTop + btnH / 2f - (buttonTextPaint.descent() + buttonTextPaint.ascent()) / 2f;
            canvas.drawText(openText, btnRight - btnW / 2f - textW / 2f, ty, buttonTextPaint);
        }

        try {
            Class<?> themeClass = Class.forName("org.telegram.ui.ActionBar.Theme");
            java.lang.reflect.Field dividerField = themeClass.getField("dividerPaint");
            android.graphics.Paint dividerPaint = (android.graphics.Paint) dividerField.get(null);
            canvas.drawLine(0, getMeasuredHeight() - 1, w, getMeasuredHeight() - 1, dividerPaint);
        } catch (Throwable t) {
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(72), MeasureSpec.EXACTLY));
    }
}
