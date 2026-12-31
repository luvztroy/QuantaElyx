package com.quanta.preview;

import com.quanta.core.QuantaLog;
import com.quanta.core.QuantaPerf;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Shader;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.MotionEvent;
import android.widget.LinearLayout;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BackgroundGradientDrawable;


public class WallpaperLayout extends LinearLayout {

    private static final Class<?> motionBackgroundClass = resolveMotion();

    private static Class<?> resolveMotion() {
        String[] names = {
            "org.telegram.utils.wallpaper.drawable.MotionBackgroundDrawable",
            "org.telegram.ui.Components.MotionBackgroundDrawable"};
        for (String name : names) {
            try {
                Class<?> cls = Class.forName(name);
                QuantaLog.i("WallpaperLayout",
                    "[preview] MotionBackgroundDrawable resolved " + name);
                return cls;
            } catch (Throwable ignored) {
            }
        }
        QuantaLog.w("WallpaperLayout",
            "[preview] MotionBackgroundDrawable absent, plain wallpaper fallback");
        return null;
    }

    private final Drawable monetBackgroundDrawable = new ColorDrawable(Theme.getColor(Theme.key_windowBackgroundGray));
    private final Drawable shadowDrawable;
    private BackgroundGradientDrawable.Disposable backgroundGradientDisposable;
    private Drawable backgroundDrawable;
    protected boolean childTouchEnabled;

    public WallpaperLayout(Context context) {
        super(context);
        setWillNotDraw(false);
        setOrientation(VERTICAL);
        setPadding(0, dp(11), 0, dp(11));
        shadowDrawable = Theme.getThemedDrawableByKey(context, R.drawable.greydivider_bottom, Theme.key_windowBackgroundGrayShadow);
    }

    private void disposeGradient() {
        if (backgroundGradientDisposable != null) {
            backgroundGradientDisposable.dispose();
            backgroundGradientDisposable = null;
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        boolean perf = com.quanta.core.QuantaPerf.enabled;
        long perfStart = perf ? System.nanoTime() : 0L;
        try {
            drawWallpaper(canvas);
        } finally {
            if (perf) {
                com.quanta.core.QuantaPerf.record("settingsPreviewDraw",
                    System.nanoTime() - perfStart);
            }
        }
    }

    private void drawWallpaper(Canvas canvas) {
        Drawable newDrawable = Theme.isCurrentThemeMonet() ? monetBackgroundDrawable : Theme.getCachedWallpaperNonBlocking();
        if (newDrawable != backgroundDrawable && newDrawable != null) {
            disposeGradient();
            backgroundDrawable = newDrawable;
        }
        Drawable drawable = backgroundDrawable;
        if (drawable != null) {
            drawable.setAlpha(drawable == monetBackgroundDrawable ? 150 : 255);
            if (drawable instanceof ColorDrawable || drawable instanceof GradientDrawable
                    || (motionBackgroundClass != null
                        && motionBackgroundClass.isInstance(drawable))
                    || !(drawable instanceof BitmapDrawable)) {
                drawable.setBounds(0, 0, getMeasuredWidth(), getMeasuredHeight());
                if (drawable instanceof BackgroundGradientDrawable) {
                    backgroundGradientDisposable = ((BackgroundGradientDrawable) drawable).drawExactBoundsSize(canvas, this);
                } else {
                    drawable.draw(canvas);
                }
            } else if (drawable instanceof BitmapDrawable) {
                BitmapDrawable bitmapDrawable = (BitmapDrawable) drawable;
                if (bitmapDrawable.getTileModeX() == Shader.TileMode.REPEAT) {
                    canvas.save();
                    float scale = 2.0f / AndroidUtilities.density;
                    canvas.scale(scale, scale);
                    drawable.setBounds(0, 0, (int) Math.ceil(getMeasuredWidth() / scale), (int) Math.ceil(getMeasuredHeight() / scale));
                } else {
                    int viewHeight = getMeasuredHeight();
                    float scaleX = (float) getMeasuredWidth() / (float) drawable.getIntrinsicWidth();
                    float scaleY = (float) viewHeight / (float) drawable.getIntrinsicHeight();
                    float scale = Math.max(scaleX, scaleY);
                    int width = (int) Math.ceil(drawable.getIntrinsicWidth() * scale);
                    int height = (int) Math.ceil(drawable.getIntrinsicHeight() * scale);
                    int x = (getMeasuredWidth() - width) / 2;
                    int y = (viewHeight - height) / 2;
                    canvas.save();
                    canvas.clipRect(0, 0, width, getMeasuredHeight());
                    drawable.setBounds(x, y, x + width, y + height);
                }
                drawable.draw(canvas);
                canvas.restore();
            }
        }
        shadowDrawable.setBounds(0, 0, getMeasuredWidth(), getMeasuredHeight());
        shadowDrawable.draw(canvas);
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        disposeGradient();
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent event) {
        return false;
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        return childTouchEnabled && super.dispatchTouchEvent(event);
    }

    @Override
    protected void dispatchSetPressed(boolean pressed) {
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        return false;
    }
}
