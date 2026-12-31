package com.quanta.preview;

import org.telegram.tlgen.*;
import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import org.telegram.messenger.MessageObject;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class PreviewSupport {

    public static void disableTouchRecursive(View view) {
        view.setClickable(false);
        view.setFocusable(false);
        view.setFocusableInTouchMode(false);
        view.setOnTouchListener((v, event) -> true);
        if (view instanceof ViewGroup) {
            ViewGroup viewGroup = (ViewGroup) view;
            for (int i = 0; i < viewGroup.getChildCount(); i++) {
                disableTouchRecursive(viewGroup.getChildAt(i));
            }
        }
    }

    private static final Map<String, Field> fieldCache =
        new ConcurrentHashMap<String, Field>();
    private static final Set<String> fieldMisses =
        ConcurrentHashMap.newKeySet();

    private static Field cachedField(Object target, String name) {
        if (target == null) {
            return null;
        }
        String key = target.getClass().getName() + "#" + name;
        Field cached = fieldCache.get(key);
        if (cached != null) {
            return cached;
        }
        if (fieldMisses.contains(key)) {
            return null;
        }
        for (Class<?> type = target.getClass(); type != null;
                type = type.getSuperclass()) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                fieldCache.put(key, field);
                return field;
            } catch (ReflectiveOperationException ignored) {
            }
        }
        fieldMisses.add(key);
        return null;
    }

    static Object field(Object target, String name) {
        try {
            Field field = cachedField(target, name);
            return field == null ? null : field.get(target);
        } catch (ReflectiveOperationException ignored) {
            return null;
        }
    }

    static void setField(Object target, String name, Object value) {
        try {
            Field field = cachedField(target, name);
            if (field != null) {
                field.set(target, value);
            }
        } catch (ReflectiveOperationException ignored) {
        }
    }

    static TLRPC.TL_message message(String text, int flags) {
        TLRPC.TL_message message = new TLRPC.TL_message();
        message.message = text;
        message.date = (int) (System.currentTimeMillis() / 1000) - 60 * 60 + 60;
        message.dialog_id = 1;
        message.flags = flags;
        message.id = 1;
        message.out = false;
        message.from_id = new TLGen_Peer_peerUser();
        message.from_id.user_id = UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId();
        message.peer_id = new TLGen_Peer_peerUser();
        message.peer_id.user_id = 0;
        return message;
    }

    static TLRPC.TL_message textMessage(String text) {
        TLRPC.TL_message message = message(text, 259 | TLRPC.MESSAGE_FLAG_EDITED | TLRPC.MESSAGE_FLAG_HAS_VIEWS);
        message.forwards = 67;
        message.edit_date = message.date + 60;
        return message;
    }

    static MessageObject messageObject(TLRPC.TL_message message) {
        MessageObject messageObject = new MessageObject(UserConfig.selectedAccount, message, true, false);
        messageObject.viewsReloaded = true;
        messageObject.forceAvatar = true;
        messageObject.resetLayout();
        messageObject.eventId = 1;
        return messageObject;
    }

    static Drawable icon(Context context, int resourceId) {
        return context.getResources().getDrawable(resourceId).mutate();
    }

    static void drawIcon(Canvas canvas, Drawable icon, int color, float centerX, float centerY) {
        int halfWidth = icon.getIntrinsicWidth() / 2;
        int halfHeight = icon.getIntrinsicHeight() / 2;
        icon.setColorFilter(new PorterDuffColorFilter(color, PorterDuff.Mode.MULTIPLY));
        icon.setBounds((int) centerX - halfWidth, (int) centerY - halfHeight, (int) centerX + halfWidth, (int) centerY + halfHeight);
        icon.draw(canvas);
    }

    static class ChatRows extends View {

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint buttonTextPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final int rows;
        private final boolean opaque;
        private final String buttonText;
        private float buttonProgress = 1f;

        ChatRows(Context context, int rows, boolean opaque, String buttonText) {
            super(context);
            this.rows = rows;
            this.opaque = opaque;
            this.buttonText = buttonText;
            buttonTextPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            buttonTextPaint.setTextSize(dp(14));
        }

        void setButtonProgress(float progress) {
            buttonProgress = progress;
            invalidate();
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(dp(72 * rows), MeasureSpec.EXACTLY));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int width = getMeasuredWidth();
            if (opaque) {
                canvas.drawColor(Theme.getColor(Theme.key_windowBackgroundWhite));
            }
            paint.setColor(Theme.getColor(Theme.key_listSelector));
            for (int i = 0; i < rows; i++) {
                float top = dp(72 * i);
                rect.set(dp(15), top + dp(8), dp(71), top + dp(64));
                canvas.drawRoundRect(rect, dp(28), dp(28), paint);
                rect.set(dp(89), top + dp(22), dp(89) + width * 0.5f, top + dp(30));
                canvas.drawRoundRect(rect, dp(4), dp(4), paint);
                rect.set(dp(89), top + dp(44), dp(89) + width * 0.34f, top + dp(52));
                canvas.drawRoundRect(rect, dp(4), dp(4), paint);
            }
            if (buttonText != null && buttonProgress > 0.001f) {
                float alpha = Math.max(0f, Math.min(1f, buttonProgress));
                float scale = 0.85f + 0.15f * Math.max(0f,
                    Math.min(1f, buttonProgress));
                buttonTextPaint.setColor(Theme.multAlpha(
                    Theme.getColor(Theme.key_featuredStickers_buttonText), alpha));
                float textWidth = buttonTextPaint.measureText(buttonText);
                float buttonWidth = textWidth + dp(26);
                float buttonHeight = dp(28);
                float buttonRight = width - dp(13);
                float buttonTop = dp(36);
                rect.set(buttonRight - buttonWidth, buttonTop, buttonRight, buttonTop + buttonHeight);
                paint.setColor(Theme.multAlpha(
                    Theme.getColor(Theme.key_featuredStickers_addButton), alpha));
                canvas.save();
                canvas.translate(buttonRight - buttonWidth / 2f,
                    buttonTop + buttonHeight / 2f);
                canvas.scale(scale, scale);
                canvas.translate(-(buttonRight - buttonWidth / 2f),
                    -(buttonTop + buttonHeight / 2f));
                canvas.drawRoundRect(rect, buttonHeight / 2f, buttonHeight / 2f, paint);
                float baseline = buttonTop + buttonHeight / 2f - (buttonTextPaint.descent() + buttonTextPaint.ascent()) / 2f;
                canvas.drawText(buttonText, buttonRight - buttonWidth / 2f - textWidth / 2f, baseline, buttonTextPaint);
                canvas.restore();
            }
            canvas.drawLine(0, getMeasuredHeight() - 1, width, getMeasuredHeight() - 1, Theme.dividerPaint);
        }
    }

    static class DetailRows extends View {

        private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint valuePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final String[] texts;
        private final String[] values;
        private final float[] alphas;
        private final boolean outlined;
        private final Paint outlinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF outlineRect = new RectF();

        DetailRows(Context context, String[] texts, String[] values, float[] alphas) {
            this(context, texts, values, alphas, false);
        }

        DetailRows(Context context, String[] texts, String[] values, float[] alphas,
                boolean outlined) {
            super(context);
            this.texts = texts;
            this.values = values;
            this.alphas = alphas;
            this.outlined = outlined;
            textPaint.setTextSize(dp(16));
            valuePaint.setTextSize(dp(13));
            outlinePaint.setStyle(Paint.Style.STROKE);
            outlinePaint.setStrokeWidth(dp(0.5f));
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(
                dp(60) * texts.length + texts.length - 1 + (outlined ? dp(32) : 0),
                MeasureSpec.EXACTLY));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int width = getMeasuredWidth();
            float textX = outlined ? dp(37) : dp(23);
            float textWidth = width - textX * 2;
            canvas.drawColor(Theme.getColor(Theme.key_windowBackgroundWhite));
            if (outlined) {
                outlinePaint.setColor(Theme.multAlpha(Theme.getColor(
                    Theme.key_windowBackgroundWhiteBlackText),
                    Theme.isCurrentThemeDark() ? 0.135f : 0.12f));
                outlineRect.set(dp(21), dp(16), width - dp(21),
                    getMeasuredHeight() - dp(16));
                canvas.drawRoundRect(outlineRect, dp(12), dp(12), outlinePaint);
            }
            textPaint.setColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
            valuePaint.setColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2));
            float top = outlined ? dp(16) : 0;
            for (int i = 0; i < texts.length; i++) {
                boolean divider = i < texts.length - 1;
                float bottom = top + dp(60) + (divider ? 1 : 0);
                canvas.saveLayerAlpha(outlined ? dp(21) : 0, top,
                    outlined ? width - dp(21) : width, bottom, (int) (255 * alphas[i]));
                canvas.drawText(TextUtils.ellipsize(texts[i], textPaint, textWidth, TextUtils.TruncateAt.END).toString(), textX, top + dp(8) - textPaint.getFontMetrics().top, textPaint);
                canvas.drawText(TextUtils.ellipsize(values[i], valuePaint, textWidth, TextUtils.TruncateAt.END).toString(), textX, top + dp(33) - valuePaint.getFontMetrics().top, valuePaint);
                if (divider) {
                    canvas.drawLine(outlined ? dp(37) : dp(20), bottom - 1,
                        outlined ? width - dp(21) : width, bottom - 1, Theme.dividerPaint);
                }
                canvas.restore();
                top = bottom;
            }
        }
    }

    static class ReactionBar extends FrameLayout {

        final LinearLayout items;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final int colorKey;
        private final int barWidth;

        ReactionBar(Context context, int colorKey, int barWidth) {
            super(context);
            this.colorKey = colorKey;
            this.barWidth = barWidth;
            setWillNotDraw(false);
            items = new LinearLayout(context);
            items.setGravity(Gravity.CENTER_VERTICAL);
            items.setPadding(dp(8), 0, dp(8), 0);
            addView(items, new FrameLayout.LayoutParams(barWidth, dp(52)));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            paint.setColor(Theme.getColor(colorKey));
            rect.set(0, 0, barWidth, dp(52));
            canvas.drawRoundRect(rect, dp(26), dp(26), paint);
            canvas.drawCircle(barWidth - dp(36), dp(52), dp(8), paint);
            canvas.drawCircle(barWidth - dp(28), dp(67), dp(4), paint);
        }
    }
}
