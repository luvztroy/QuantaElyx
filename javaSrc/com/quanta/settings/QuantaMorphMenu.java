package com.quanta.settings;

import com.quanta.core.QuantaClient;
import com.quanta.core.QuantaLog;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;


import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.Theme;

public class QuantaMorphMenu extends FrameLayout {

    public interface Backdrop {
        void draw(Canvas canvas);
    }

    private final View anchor;
    private final Theme.ResourcesProvider resourcesProvider;
    private final Backdrop backdrop;
    private final LinearLayout column;
    private final ScrollView scroll;
    private final Paint tint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shadow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint anchorFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF from = new RectF();
    private final RectF to = new RectF();
    private final RectF current = new RectF();
    private final Path path = new Path();
    private final boolean dark;
    private final int tintAlpha;
    private final int rimColor;
    private final int textColor;
    private int anchorFillColor;
    private int minWidth = AndroidUtilities.dp(220);
    private int maxHeight = Integer.MAX_VALUE;
    private float progress;
    private boolean closing;
    private boolean closedFired;
    private boolean keepAnchorBackground;
    private Drawable anchorBackground;
    private Runnable onClosed;
    private ValueAnimator animator;
    private Object renderNode;
    private boolean backdropFailed;

    public QuantaMorphMenu(Context context, View anchor,
            Theme.ResourcesProvider resourcesProvider, Backdrop backdrop) {
        super(context);
        this.anchor = anchor;
        this.resourcesProvider = resourcesProvider;
        this.backdrop = backdrop;
        setWillNotDraw(false);
        setClipChildren(false);
        setClickable(true);
        int white = Theme.getColor(Theme.key_windowBackgroundWhite,
            resourcesProvider);
        textColor = Theme.getColor(
            Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
        dark = Color.luminance(white) < 0.5f;
        tint.setColor(withAlpha(white, Build.VERSION.SDK_INT >= 31
            ? (dark ? 0.78f : 0.74f) : 0.97f));
        tintAlpha = Color.alpha(tint.getColor());
        anchorFillColor = withAlpha(textColor, 0.06f);
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(AndroidUtilities.dp(0.66f));
        rimColor = dark ? 0x24FFFFFF : 0x17000000;
        rim.setColor(rimColor);
        column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(0, AndroidUtilities.dp(6), 0,
            AndroidUtilities.dp(6));
        scroll = new ScrollView(context);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(OVER_SCROLL_NEVER);
        scroll.addView(column, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT));
        addView(scroll, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private static int withAlpha(int color, float alpha) {
        int value = Math.max(0, Math.min(255,
            Math.round(Color.alpha(color) * alpha)));
        return Color.argb(value, Color.red(color), Color.green(color),
            Color.blue(color));
    }

    private static float lerp(float start, float end, float amount) {
        return start + (end - start) * amount;
    }

    public QuantaMorphMenu setAnchorFill(int color) {
        anchorFillColor = color;
        return this;
    }

    public QuantaMorphMenu setMaxHeight(int dpHeight) {
        maxHeight = AndroidUtilities.dp(dpHeight);
        return this;
    }

    public QuantaMorphMenu setMinWidth(int dpWidth) {
        minWidth = AndroidUtilities.dp(dpWidth);
        return this;
    }

    public QuantaMorphMenu setKeepAnchorBackground(boolean keep) {
        keepAnchorBackground = keep;
        return this;
    }

    public QuantaMorphMenu setOnClosed(Runnable onClosed) {
        this.onClosed = onClosed;
        return this;
    }

    public boolean isClosing() {
        return closing;
    }

    public QuantaMorphMenu addRow(View row, int heightDp,
            final Runnable action) {
        row.setBackground(Theme.createSelectorDrawable(
            withAlpha(textColor, 0.08f), 2));
        if (action != null) {
            row.setOnClickListener(new OnClickListener() {
                public void onClick(View view) {
                    close(action);
                }
            });
        }
        column.addView(row, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            AndroidUtilities.dp(heightDp)));
        return this;
    }

    private void computeFrom() {
        int[] anchorLocation = new int[2];
        int[] menuLocation = new int[2];
        anchor.getLocationInWindow(anchorLocation);
        getLocationInWindow(menuLocation);
        float left = anchorLocation[0] - menuLocation[0]
            - anchor.getPivotX() * (1f - anchor.getScaleX())
            - anchor.getTranslationX();
        float top = anchorLocation[1] - menuLocation[1]
            - anchor.getPivotY() * (1f - anchor.getScaleY())
            - anchor.getTranslationY();
        from.set(left, top, left + anchor.getWidth(),
            top + anchor.getHeight());
    }

    private void computeRects() {
        if (getWidth() <= 0 || getHeight() <= 0) {
            return;
        }
        computeFrom();
        column.measure(MeasureSpec.makeMeasureSpec(0,
            MeasureSpec.UNSPECIFIED), MeasureSpec.makeMeasureSpec(0,
            MeasureSpec.UNSPECIFIED));
        int width = Math.max(minWidth, column.getMeasuredWidth());
        width = Math.min(width, getWidth() - AndroidUtilities.dp(16));
        int heightLimit = Math.min(maxHeight,
            getHeight() - AndroidUtilities.dp(16));
        int height = Math.min(column.getMeasuredHeight(),
            Math.max(AndroidUtilities.dp(48), heightLimit));
        float left = from.centerX() > getWidth() / 2f
            ? from.right - width : from.left;
        if (left + width > getWidth() - AndroidUtilities.dp(8)) {
            left = getWidth() - AndroidUtilities.dp(8) - width;
        }
        left = Math.max(AndroidUtilities.dp(8), left);
        float top = from.top;
        if (top + height > getHeight() - AndroidUtilities.dp(8)) {
            top = Math.max(AndroidUtilities.dp(8),
                getHeight() - AndroidUtilities.dp(8) - height);
        }
        to.set(left, top, left + width, top + height);
    }

    @Override
    protected void onLayout(boolean changed, int left, int top,
            int right, int bottom) {
        computeRects();
        scroll.measure(MeasureSpec.makeMeasureSpec(
            Math.max(1, (int) to.width()), MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(
                Math.max(1, (int) to.height()), MeasureSpec.EXACTLY));
        scroll.layout((int) to.left, (int) to.top,
            (int) to.right, (int) to.bottom);
    }

    private void applyProgress(float value) {
        progress = value;
        if (!to.isEmpty()) {
            scroll.setPivotX(Math.max(0f, Math.min(to.width(),
                from.centerX() - to.left)));
            scroll.setPivotY(Math.max(0f, Math.min(to.height(),
                from.centerY() - to.top)));
            float scale = 0.90f + 0.10f * Math.max(0f, value);
            scroll.setScaleX(scale);
            scroll.setScaleY(scale);
        }
        for (int i = 0; i < column.getChildCount(); i++) {
            View child = column.getChildAt(i);
            float local = Math.max(0f, Math.min(1f,
                (value - 0.30f - Math.min(i, 6) * 0.045f) / 0.42f));
            float eased = 1f - (1f - local) * (1f - local);
            child.setAlpha(eased);
            child.setTranslationY(-AndroidUtilities.dp(6)
                * (1f - eased));
            child.setScaleX(0.96f + 0.04f * eased);
            child.setScaleY(0.96f + 0.04f * eased);
        }
        anchor.setAlpha(1f - Math.max(0f, Math.min(1f,
            (value - 0.10f) / 0.45f)));
        if (anchorBackground != null && !keepAnchorBackground) {
            anchorBackground.setAlpha(Math.round(255
                * (1f - Math.max(0f, Math.min(1f, value)))));
        }
        invalidate();
    }

    public void open() {
        QuantaLog.i("QuantaMorphMenu", "[presets] bundled glass open rows="
            + column.getChildCount());
        anchorBackground = anchor.getBackground();
        computeRects();
        applyProgress(0f);
        animateProgress(1f, 260, true, null);
    }

    public void close(final Runnable after) {
        if (closing) {
            return;
        }
        closing = true;
        QuantaLog.i("QuantaMorphMenu", "[presets] bundled glass close action="
            + (after != null));
        if (after != null) {
            after.run();
        }
        animateProgress(0f, 240, false, new Runnable() {
            public void run() {
                removeAndFireClosed();
            }
        });
    }

    private void removeAndFireClosed() {
        if (closedFired) {
            return;
        }
        closedFired = true;
        if (anchorBackground != null && !keepAnchorBackground) {
            anchorBackground.setAlpha(255);
        }
        anchor.setAlpha(1f);
        if (getParent() instanceof ViewGroup) {
            ((ViewGroup) getParent()).removeView(this);
        }
        if (onClosed != null) {
            onClosed.run();
        }
    }

    private void animateProgress(float target, long duration,
            boolean overshoot, final Runnable end) {
        if (animator != null) {
            animator.cancel();
        }
        animator = QuantaClient.valueAnimator(progress, target);
        animator.setDuration(duration);
        animator.setInterpolator(overshoot
            ? new OvershootInterpolator(0.86f)
            : new DecelerateInterpolator(1.4f));
        animator.addUpdateListener(
            new ValueAnimator.AnimatorUpdateListener() {
                public void onAnimationUpdate(ValueAnimator animation) {
                    applyProgress((Float) animation.getAnimatedValue());
                }
            });
        animator.addListener(new AnimatorListenerAdapter() {
            private boolean ended;

            @Override
            public void onAnimationCancel(Animator animation) {
                // A gesture/fragment transition cancelling the close
                // animation must not strand the menu on the decor view:
                // run the same removal the animation end would have.
                if (!ended && end != null) {
                    ended = true;
                    end.run();
                }
            }

            @Override
            public void onAnimationEnd(Animator animation) {
                animator = null;
                if (!ended && end != null) {
                    ended = true;
                    end.run();
                }
            }
        });
        animator.start();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN
                && !current.contains(event.getX(), event.getY())) {
            close(null);
        }
        return true;
    }

    private void drawBackdrop(Canvas canvas, int width, int height) {
        if (Build.VERSION.SDK_INT < 31 || backdropFailed
                || !canvas.isHardwareAccelerated() || backdrop == null
                || width <= 0 || height <= 0) {
            return;
        }
        try {
            drawBackdropBlur(canvas, width, height);
        } catch (Throwable t) {
            backdropFailed = true;
            renderNode = null;
            QuantaLog.e("QuantaMorphMenu",
                "[presets] bundled glass backdrop failed, blur disabled", t);
        }
    }

    private void drawBackdropBlur(Canvas canvas, int width, int height) {
        android.graphics.RenderNode node =
            (android.graphics.RenderNode) renderNode;
        if (node == null) {
            node = new android.graphics.RenderNode("quantaMorphBlur");
            ColorMatrix matrix = new ColorMatrix();
            matrix.setSaturation(1.35f);
            node.setRenderEffect(
                android.graphics.RenderEffect.createChainEffect(
                    android.graphics.RenderEffect
                        .createColorFilterEffect(
                            new ColorMatrixColorFilter(matrix)),
                    android.graphics.RenderEffect.createBlurEffect(
                        AndroidUtilities.dp(22),
                        AndroidUtilities.dp(22),
                        android.graphics.Shader.TileMode.CLAMP)));
            renderNode = node;
        }
        int margin = AndroidUtilities.dp(24);
        node.setPosition(0, 0, width + 2 * margin,
            height + 2 * margin);
        android.graphics.RecordingCanvas recording =
            node.beginRecording(width + 2 * margin,
                height + 2 * margin);
        try {
            recording.translate(margin - current.left,
                margin - current.top);
            backdrop.draw(recording);
        } finally {
            node.endRecording();
        }
        canvas.save();
        canvas.translate(current.left - margin,
            current.top - margin);
        canvas.drawRenderNode(node);
        canvas.restore();
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        if (from.isEmpty() && getWidth() > 0) {
            computeRects();
        }
        if (closing) {
            computeFrom();
        }
        current.set(lerp(from.left, to.left, progress),
            lerp(from.top, to.top, progress),
            lerp(from.right, to.right, progress),
            lerp(from.bottom, to.bottom, progress));
        if (current.width() <= 1 || current.height() <= 1) {
            return;
        }
        float amount = Math.max(0f, Math.min(1f, progress));
        float radius = lerp(from.height() / 2f,
            AndroidUtilities.dp(16), amount);
        path.rewind();
        path.addRoundRect(current, radius, radius, Path.Direction.CW);
        if (amount > 0f) {
            canvas.save();
            if (Build.VERSION.SDK_INT >= 26) {
                canvas.clipOutPath(path);
            } else {
                canvas.clipPath(path,
                    android.graphics.Region.Op.DIFFERENCE);
            }
            shadow.setColor(withAlpha(
                Theme.getColor(Theme.key_windowBackgroundWhite,
                    resourcesProvider), 0.01f));
            shadow.setShadowLayer(AndroidUtilities.dp(6), 0,
                AndroidUtilities.dp(1.5f), withAlpha(0xFF000000,
                    (dark ? 0.30f : 0.10f) * amount));
            canvas.drawRoundRect(current, radius, radius, shadow);
            shadow.setShadowLayer(AndroidUtilities.dp(1), 0,
                AndroidUtilities.dp(0.5f), withAlpha(0xFF000000,
                    (dark ? 0.25f : 0.07f) * amount));
            canvas.drawRoundRect(current, radius, radius, shadow);
            canvas.restore();
        }
        canvas.save();
        canvas.clipPath(path);
        if (amount > 0f) {
            int save = canvas.saveLayerAlpha(current.left, current.top,
                current.right, current.bottom,
                (int) (255 * amount));
            drawBackdrop(canvas, (int) Math.ceil(current.width()),
                (int) Math.ceil(current.height()));
            canvas.restoreToCount(save);
        }
        tint.setAlpha((int) (tintAlpha * amount));
        canvas.drawRect(current, tint);
        if (anchorBackground == null
                && Color.alpha(anchorFillColor) > 0) {
            anchorFillPaint.setColor(anchorFillColor);
            anchorFillPaint.setAlpha(Math.round(
                Color.alpha(anchorFillColor) * (1f - amount)));
            canvas.drawRect(current, anchorFillPaint);
        }
        canvas.restore();
        canvas.save();
        canvas.clipPath(path);
        super.dispatchDraw(canvas);
        canvas.restore();
        rim.setAlpha((int) (Color.alpha(rimColor) * amount));
        RectF rimRect = new RectF(current.left
            + AndroidUtilities.dp(0.33f), current.top
            + AndroidUtilities.dp(0.33f), current.right
            - AndroidUtilities.dp(0.33f), current.bottom
            - AndroidUtilities.dp(0.33f));
        canvas.drawRoundRect(rimRect, radius, radius, rim);
    }

    @Override
    protected void onDetachedFromWindow() {
        if (!closedFired) {
            // Force-removed (navigation teardown) without close().
            // Mark closed before cancelling so the cancel listener
            // cannot re-enter removal, and defer the cleanup: firing
            // onClosed here removes the anchor sibling from the decor
            // while the decor is mid-removal of this menu, which
            // corrupts its child array and leaves a null child for
            // the next FrameLayout.layoutChildren pass.
            closedFired = true;
            final Runnable closed = onClosed;
            onClosed = null;
            QuantaClient.postView(anchor, new Runnable() {
                public void run() {
                    if (anchorBackground != null
                            && !keepAnchorBackground) {
                        anchorBackground.setAlpha(255);
                    }
                    anchor.setAlpha(1f);
                    if (closed != null) {
                        closed.run();
                    }
                }
            });
            QuantaLog.i("QuantaMorphMenu",
                "[presets] bundled glass detached cleanup deferred");
        }
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        super.onDetachedFromWindow();
    }
}
