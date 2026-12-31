package com.quanta.appearance.folders;

import com.quanta.core.QuantaLog;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.Gravity;
import android.widget.FrameLayout;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.ActionBar.Theme;

public class QuantaFoldersView extends FrameLayout {
    private Paint backgroundPaint;
    private Paint outlinePaint;
    private RectF rect;
    public QuantaFilterTabsView filterTabsView;

    public QuantaFoldersView(Context context, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        setWillNotDraw(false);
        backgroundPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        outlinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        rect = new RectF();

        filterTabsView = new QuantaFilterTabsView(context, resourcesProvider);
        addView(filterTabsView, LayoutHelper.createFrame(FrameLayout.LayoutParams.MATCH_PARENT, 55, Gravity.LEFT | Gravity.TOP, 0, 45, 0, 10));
    }

    public void applyColors() {
        try {
            Class<?> themeClass = Class.forName("org.telegram.ui.ActionBar.Theme");
            int key = themeClass.getField("key_switchTrack").getInt(null);
            java.lang.reflect.Method getColor = themeClass.getMethod("getColor", int.class);
            int color = (Integer) getColor.invoke(null, key);
            backgroundPaint.setColor(setAlpha(color, 20));
            outlinePaint.setStyle(Paint.Style.STROKE);
            outlinePaint.setStrokeWidth(Math.max(2, AndroidUtilities.dp(1f)));
            outlinePaint.setColor(setAlpha(color, 0x3F));
            invalidate();
        } catch (Exception e) {
            com.quanta.core.QuantaLog.e("QuantaFoldersView", "applyColors: caught Exception", e);
            ShareFolders.logErr("applyColors: " + e);
        }
    }

    private int setAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        try {
            float w = getMeasuredWidth();
            float h = getMeasuredHeight();
            if (w <= 0 || h <= 0) return;
            float radius = AndroidUtilities.dp(50);
            float stroke = outlinePaint.getStrokeWidth() / 2;
            rect.set(stroke + AndroidUtilities.dp(8), stroke + AndroidUtilities.dp(8) + (h / 2),
                     w - stroke - AndroidUtilities.dp(8), h - stroke - AndroidUtilities.dp(2));
            canvas.drawRoundRect(rect, radius, radius, backgroundPaint);
            canvas.drawRoundRect(rect, radius, radius, outlinePaint);
        } catch (Exception e) {
            com.quanta.core.QuantaLog.e("QuantaFoldersView", "onDraw: caught Exception", e);
            ShareFolders.logErr("onDraw: " + e);
        }
    }
}
