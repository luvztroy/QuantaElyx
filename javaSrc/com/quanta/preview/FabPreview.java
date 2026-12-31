package com.quanta.preview;

import com.quanta.core.QuantaClient;


import static org.telegram.messenger.AndroidUtilities.dp;

import android.animation.AnimatorSet;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.View;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;

import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;

public class FabPreview extends FrameLayout {

    private final View fab;
    private AnimatorSet pulseAnimator;
    private int currentAction = -1;

    public FabPreview(Context context) {
        super(context);
        addView(new PreviewSupport.ChatRows(context, 2, true, null),
            new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        Drawable icon = PreviewSupport.icon(context, R.drawable.filled_fab_compose_32);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        fab = new View(context) {
            @Override
            protected void onDraw(Canvas canvas) {
                float radius = getWidth() / 2f;
                paint.setColor(Theme.getColor(Theme.key_chats_actionBackground));
                canvas.drawCircle(radius, radius, radius, paint);
                PreviewSupport.drawIcon(canvas, icon, Theme.getColor(Theme.key_chats_actionIcon), radius, radius);
            }
        };
        FrameLayout.LayoutParams fabParams = new FrameLayout.LayoutParams(dp(56), dp(56), Gravity.BOTTOM | Gravity.RIGHT);
        fabParams.rightMargin = dp(16);
        fabParams.bottomMargin = dp(16);
        addView(fab, fabParams);
    }

    @Override
    protected void onDetachedFromWindow() {
        if (pulseAnimator != null) {
            pulseAnimator.cancel();
        }
        QuantaClient.animate(fab).cancel();
        fab.setScaleX(1f);
        fab.setScaleY(1f);
        super.onDetachedFromWindow();
    }

    public void setAction(int action) {
        if (action == currentAction) {
            return;
        }
        currentAction = action;
        QuantaClient.animate(fab).cancel();
        if (pulseAnimator != null) {
            pulseAnimator.cancel();
        }
        AnimatorSet press = new AnimatorSet();
        press.playTogether(QuantaClient.objectAnimator(fab, View.SCALE_X, 0.9f), QuantaClient.objectAnimator(fab, View.SCALE_Y, 0.9f));
        press.setDuration(240);
        AnimatorSet release = new AnimatorSet();
        release.playTogether(QuantaClient.objectAnimator(fab, View.SCALE_X, 1f), QuantaClient.objectAnimator(fab, View.SCALE_Y, 1f));
        release.setInterpolator(new OvershootInterpolator(1.5f));
        release.setDuration(1050);
        pulseAnimator = new AnimatorSet();
        pulseAnimator.playSequentially(press, release);
        pulseAnimator.start();
    }
}
