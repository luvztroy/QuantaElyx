package com.quanta.preview;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.view.View;
import android.widget.FrameLayout;

public class InputFieldPreview extends FrameLayout {

    private boolean hideBotButton;
    private boolean showScheduleButton;

    public InputFieldPreview(Context context, boolean hideBotButton, boolean showScheduleButton) {
        super(context);
        this.hideBotButton = hideBotButton;
        this.showScheduleButton = showScheduleButton;
        buildRealInput(context);
    }

    private int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private Activity getActivity(Context context) {
        while (context instanceof ContextWrapper) {
            if (context instanceof Activity) {
                return (Activity) context;
            }
            context = ((ContextWrapper) context).getBaseContext();
        }
        return null;
    }

    private void buildRealInput(Context context) {
        try {
            Class<?> enterViewClass = Class.forName("org.telegram.ui.Components.ChatActivityEnterView");
            Class<?> sizeNotifierClass = Class.forName("org.telegram.ui.Components.SizeNotifierFrameLayout");
            Class<?> resourcesProviderClass = Class.forName("org.telegram.ui.ActionBar.Theme$ResourcesProvider");

            Activity activity = getActivity(context);
            if (activity == null) {
                throw new RuntimeException("No activity");
            }

            Object sizeNotifier = sizeNotifierClass.getConstructor(Context.class).newInstance(context);
            addView((View) sizeNotifier, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));

            Object enterView = enterViewClass.getConstructor(
                Activity.class,
                sizeNotifierClass,
                Class.forName("org.telegram.ui.ChatActivity"),
                boolean.class,
                resourcesProviderClass,
                boolean.class
            ).newInstance(activity, sizeNotifier, null, true, null, false);

            View enterViewAsView = (View) enterView;
            enterViewAsView.setClickable(false);
            enterViewAsView.setFocusable(false);

            try {
                enterViewClass.getMethod("setAllowStickersAndGifs", boolean.class, boolean.class, boolean.class)
                    .invoke(enterView, true, true, true);
            } catch (Throwable t) {
            }

            try {
                java.lang.reflect.Field field = enterViewClass.getField("messageEditText");
                Object editText = field.get(enterView);
                if (editText != null) {
                    Class<?> editTextClass = editText.getClass();
                    editTextClass.getMethod("setFocusable", boolean.class).invoke(editText, false);
                    editTextClass.getMethod("setClickable", boolean.class).invoke(editText, false);
                    try {
                        editTextClass.getMethod("setCursorVisible", boolean.class).invoke(editText, false);
                    } catch (Throwable t) {
                    }
                }
            } catch (Throwable t) {
            }

            ((FrameLayout) sizeNotifier).addView(enterViewAsView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));

        } catch (Throwable t) {
            buildFallback(context);
        }
    }

    private void buildFallback(Context context) {
        View v = new View(context);
        v.setBackgroundColor(0xFF1E1E1E);
        addView(v, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, dp(52)));
    }

    public void setHideBotButton(boolean hide) {
        if (hideBotButton != hide) {
            hideBotButton = hide;
            invalidate();
        }
    }

    public void setShowScheduleButton(boolean show) {
        if (showScheduleButton != show) {
            showScheduleButton = show;
            invalidate();
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(dp(64), MeasureSpec.EXACTLY));
    }
}
