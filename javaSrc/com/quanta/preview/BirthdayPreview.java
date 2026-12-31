package com.quanta.preview;

import com.quanta.core.QuantaStrings;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;
import android.widget.LinearLayout;

import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

public class BirthdayPreview extends LinearLayout {

    private final TextPaint titlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint messagePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final String title = QuantaStrings.getString(
        QuantaStrings.PREVIEW_BIRTHDAY_TITLE, "Add your birthday! \ud83c\udf82");
    private final String message = QuantaStrings.getString(
        QuantaStrings.PREVIEW_BIRTHDAY_MESSAGE,
        "Let your contacts know when you're celebrating");
    private final PreviewSupport.ChatRows chatRows;

    private final PreviewSpring spring;

    public BirthdayPreview(Context context, boolean hideOpenButton,
            boolean hideBanner) {
        super(context);
        setWillNotDraw(false);
        setOrientation(VERTICAL);
        float banner = hideBanner ? 0f : 1f;
        float open = hideOpenButton ? 0f : 1f;
        titlePaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        titlePaint.setTextSize(dp(15));
        messagePaint.setTextSize(dp(14));
        pillPaint.setStyle(Paint.Style.STROKE);
        pillPaint.setStrokeWidth(dp(0.5f));
        chatRows = new PreviewSupport.ChatRows(context, 1, false,
            QuantaStrings.getString(QuantaStrings.OPEN, "Open"));
        spring = new PreviewSpring(this, "[chat-list] preview spring",
            new Runnable() {
                @Override
                public void run() {
                    chatRows.setButtonProgress(spring.pos(2));
                    applyBannerHeight();
                    invalidate();
                }
            },
            new float[]{banner, banner, open},
            new float[]{180f, 300f, 240f},
            new float[]{0.8f, 1f, 0.82f});
        chatRows.setButtonProgress(open);
        addView(chatRows,
            LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        applyBannerHeight();
    }

    public void setState(boolean hideOpenButton, boolean hideBanner,
            boolean animate) {
        float banner = hideBanner ? 0f : 1f;
        spring.setTargets(new float[]{banner, banner,
            hideOpenButton ? 0f : 1f}, animate,
            "hide_open=" + hideOpenButton
                + " hide_birthday=" + hideBanner);
    }

    private void applyBannerHeight() {
        setPadding(0, Math.round(dp(92)
            * Math.max(0f, spring.pos(0))), 0, 0);
    }

    @Override
    protected void onDetachedFromWindow() {
        spring.cancelDetach();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        canvas.drawColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        float bannerPos = spring.pos(0);
        float alpha = Math.max(0f, Math.min(1f, spring.pos(1)));
        if (alpha <= 0.001f || bannerPos <= 0.001f) {
            return;
        }
        float scale = 0.97f + 0.03f * Math.max(0f, Math.min(1f, bannerPos));
        canvas.save();
        canvas.translate(getWidth() / 2f, dp(16) + dp(10) * (bannerPos - 1f));
        canvas.scale(scale, scale);
        canvas.translate(-getWidth() / 2f, -dp(16));
        pillPaint.setColor(Theme.multAlpha(Theme.getColor(
            Theme.key_windowBackgroundWhiteBlackText),
            (Theme.isCurrentThemeDark() ? 0.135f : 0.12f) * alpha));
        canvas.drawRoundRect(dp(21), dp(16), getWidth() - dp(21), dp(74), dp(12), dp(12), pillPaint);
        titlePaint.setColor(Theme.multAlpha(Theme.getColor(
            Theme.key_windowBackgroundWhiteBlackText), alpha));
        messagePaint.setColor(Theme.multAlpha(Theme.getColor(
            Theme.key_windowBackgroundWhiteGrayText), alpha));
        float maxWidth = getWidth() - dp(74);
        String titleText = TextUtils.ellipsize(title, titlePaint, maxWidth,
            TextUtils.TruncateAt.END).toString();
        String messageText = TextUtils.ellipsize(message, messagePaint, maxWidth,
            TextUtils.TruncateAt.END).toString();
        boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        canvas.drawText(titleText,
            rtl ? getWidth() - dp(37) - titlePaint.measureText(titleText) : dp(37),
            dp(42), titlePaint);
        canvas.drawText(messageText,
            rtl ? getWidth() - dp(37) - messagePaint.measureText(messageText) : dp(37),
            dp(64), messagePaint);
        canvas.restore();
    }
}
