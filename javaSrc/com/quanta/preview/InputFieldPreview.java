package com.quanta.preview;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.view.View;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;

public class InputFieldPreview extends View {

    private final TextPaint hintPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint circlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint backgroundPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF backgroundRect = new RectF();
    private final Drawable smileIcon;
    private final Drawable scheduleIcon;
    private final Drawable botIcon;
    private final Drawable sendIcon;
    private final String hint = LocaleController.getString(R.string.TypeMessage);
    private final PreviewSpring spring;
    private final String selectedText;
    private final boolean fullWidth;
    private final Paint selectionPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF selectionRect = new RectF();

    public InputFieldPreview(Context context, boolean hideBotButton, boolean showScheduleButton) {
        this(context, hideBotButton, showScheduleButton, null, false);
    }

    public InputFieldPreview(Context context, boolean hideBotButton,
            boolean showScheduleButton, String selectedText, boolean fullWidth) {
        super(context);
        spring = new PreviewSpring(this, "[input-field] preview spring",
            new Runnable() {
                @Override
                public void run() {
                    invalidate();
                }
            },
            new float[]{hideBotButton ? 0f : 1f,
                showScheduleButton ? 1f : 0f},
            new float[]{240f, 240f},
            new float[]{0.82f, 0.82f});
        this.selectedText = selectedText;
        this.fullWidth = fullWidth;
        hintPaint.setTextSize(dp(18));
        smileIcon = PreviewSupport.icon(context, R.drawable.input_smile);
        scheduleIcon = PreviewSupport.icon(context, R.drawable.msg_calendar2);
        botIcon = PreviewSupport.icon(context, R.drawable.input_bot2);
        sendIcon = PreviewSupport.icon(context, R.drawable.send_extera_24);
    }

    public void setState(boolean hideBotButton,
            boolean showScheduleButton, boolean animate) {
        spring.setTargets(new float[]{hideBotButton ? 0f : 1f,
            showScheduleButton ? 1f : 0f}, animate,
            "hide_bot=" + hideBotButton
                + " show_schedule=" + showScheduleButton);
    }

    @Override
    protected void onDetachedFromWindow() {
        spring.cancelDetach();
        super.onDetachedFromWindow();
    }

    private void drawProgressIcon(Canvas canvas, Drawable icon, int color,
            float centerX, float centerY, float progress) {
        float alpha = Math.max(0f, Math.min(1f, progress));
        if (alpha <= 0.001f) {
            return;
        }
        float scale = 0.85f + 0.15f * alpha;
        canvas.save();
        canvas.translate(centerX, centerY);
        canvas.scale(scale, scale);
        canvas.translate(-centerX, -centerY);
        icon.setAlpha(Math.round(255f * alpha));
        PreviewSupport.drawIcon(canvas, icon, color, centerX, centerY);
        icon.setAlpha(255);
        canvas.restore();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(dp(fullWidth ? 60 : 68), MeasureSpec.EXACTLY));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int top = dp(fullWidth ? 8 : 16);
        int inset = fullWidth ? 0 : dp(14);
        float centerY = top + dp(24);
        backgroundPaint.setColor(Theme.getColor(Theme.key_chat_messagePanelBackground));
        backgroundPaint.setShadowLayer(dp(2), 0, dp(1), Theme.multAlpha(Theme.getColor(Theme.key_chat_messagePanelShadow), 0.15f));
        backgroundRect.set(inset, top, getMeasuredWidth() - inset, top + dp(48));
        canvas.drawRoundRect(backgroundRect, dp(24), dp(24), backgroundPaint);
        backgroundPaint.clearShadowLayer();
        PreviewSupport.drawIcon(canvas, smileIcon, Theme.getColor(Theme.key_glass_defaultIcon), inset + dp(26), centerY);
        boolean selected = selectedText != null && selectedText.length() > 0;
        hintPaint.setColor(Theme.getColor(selected
            ? Theme.key_windowBackgroundWhiteBlackText
            : Theme.key_chat_messagePanelHint));
        String text = android.text.TextUtils.ellipsize(
            selected ? selectedText : hint, hintPaint,
            Math.max(0, getMeasuredWidth() - inset * 2 - dp(52)
                - dp(50) - dp(48) * (Math.max(0f, spring.pos(0))
                    + Math.max(0f, spring.pos(1)))),
            android.text.TextUtils.TruncateAt.END).toString();
        float textX = inset + dp(52);
        float baseline = centerY
            - (hintPaint.descent() + hintPaint.ascent()) / 2f;
        if (selected) {
            selectionPaint.setColor(Theme.getColor(
                Theme.key_chat_inTextSelectionHighlight));
            selectionRect.set(textX - dp(2),
                baseline + hintPaint.ascent() - dp(2),
                textX + hintPaint.measureText(text) + dp(2),
                baseline + hintPaint.descent() + dp(2));
            canvas.drawRoundRect(selectionRect, dp(4), dp(4),
                selectionPaint);
        }
        canvas.drawText(text, textX, baseline, hintPaint);
        float centerX = getMeasuredWidth() - inset - dp(24);
        int iconColor = Theme.getColor(Theme.key_glass_defaultIcon);
        float bot = spring.pos(0);
        float schedule = spring.pos(1);
        drawProgressIcon(canvas, botIcon, iconColor,
            centerX - dp(48) * bot, centerY, bot);
        drawProgressIcon(canvas, scheduleIcon, iconColor,
            centerX - dp(48) * (bot + schedule), centerY, schedule);
        circlePaint.setColor(Theme.getColor(Theme.key_chat_messagePanelSend));
        canvas.drawCircle(centerX, centerY, dp(20), circlePaint);
        PreviewSupport.drawIcon(canvas, sendIcon, Theme.getColor(Theme.key_chat_messagePanelVoicePressed), centerX, centerY);
    }
}
