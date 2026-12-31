package com.quanta.hooks;

import com.quanta.core.QuantaClient;
import com.quanta.core.QuantaLog;


import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;

import java.lang.reflect.Method;

public class QuantaFabRadialMenu extends View {
    public static final int PICK_MAIN = -1;
    public static final int PICK_CANCEL = -2;

    private static final float STEP_DP = 36f;
    private static final float FIRST_STEP_DP = 44f;
    private static final float BUBBLE_DP = 16f;
    private static final float ICON_DP = 16f;
    private static final float DEAD_ZONE_DP = 48f;
    private static final float STACK_GAP_DP = 56f;

    private final String[] aliases;
    private final Drawable[] icons;
    private final float fabX;
    private final float fabY;
    private final float bubbleX;
    private final int decorX;
    private final int decorY;
    private final int displayHeight;
    private final RectF rect = new RectF();

    private final Paint gradientPaint;
    private final Paint darkenPaint;
    private final boolean gradientOk;
    private final boolean frameDark;
    private final Object serviceBackground;
    private final Method serviceApplyMethod;
    private final Object serviceAction;
    private final Paint flatPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final ColorFilter iconFilter;

    private int slot;
    private float carriage;
    private boolean stepped;
    private boolean scrubbing;
    private boolean tracking;
    private boolean nearFab = true;
    private float anchorY;
    private float lastX;
    private float lastY;
    private float driftX;
    private float driftY;
    private boolean dismissed;

    private float enterT;
    private ValueAnimator enterAnimator;
    private ValueAnimator carriageAnimator;
    private float dismissT;
    private ValueAnimator dismissAnimator;

    public static QuantaFabRadialMenu show(Activity activity, View fab) {
        try {
            ViewGroup decor = (ViewGroup) activity.getWindow().getDecorView();
            int[] fabLoc = new int[2];
            fab.getLocationOnScreen(fabLoc);
            int[] decorLoc = new int[2];
            decor.getLocationOnScreen(decorLoc);
            float cx = fabLoc[0] - decorLoc[0] + fab.getWidth() / 2f;
            float cy = fabLoc[1] - decorLoc[1] + fab.getHeight() / 2f;
            QuantaFabRadialMenu menu = new QuantaFabRadialMenu(activity, decorLoc[0], decorLoc[1], cx, cy);
            decor.addView(menu, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            return menu;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaFabRadialMenu", "show failed", t);
            return null;
        }
    }

    private QuantaFabRadialMenu(Context context, int decorX, int decorY, float fabX, float fabY) {
        super(context);
        this.decorX = decorX;
        this.decorY = decorY;
        this.fabX = fabX;
        this.fabY = fabY;
        setClickable(false);
        setFocusable(false);
        displayHeight = context.getResources().getDisplayMetrics().heightPixels;
        bubbleX = QuantaJavaHooks.isRtl()
            ? fabX + QuantaJavaHooks.dp(STACK_GAP_DP)
            : fabX - QuantaJavaHooks.dp(STACK_GAP_DP);
        String[] allAliases = {"general", "appearance", "chats", "plugin_permissions"};
        String[] allIcons = {"msg_media", "msg_theme", "msg_msgbubble3",
                "msg_permissions"};
        boolean[] wanted = {true, true, true, true};
        int count = 0;
        for (boolean w : wanted) {
            if (w) {
                count++;
            }
        }
        aliases = new String[count];
        icons = new Drawable[count];
        int at = 0;
        for (int i = 0; i < allAliases.length; i++) {
            if (!wanted[i]) {
                continue;
            }
            aliases[at] = allAliases[i];
            icons[at] = loadIcon(context, allIcons[i]);
            at++;
        }
        slot = 0;
        carriage = 0f;
        Paint darken = themePaint("paintChatActionBackgroundDarken");
        Object background = null;
        Method apply = null;
        Object action = null;
        try {
            Class<?> theme = Class.forName("org.telegram.ui.ActionBar.Theme");
            background = theme.getMethod("getServiceBackground").invoke(null);
            Class<?> type = Class.forName("org.telegram.ui.ActionBar.ServiceType");
            action = type.getField("ACTION").get(null);
            apply = background.getClass().getMethod("apply", type, Paint.class,
                    float.class, float.class, float.class, float.class, float.class);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaFabRadialMenu",
                    "service background unavailable, using flat fill", t);
            background = null;
            apply = null;
            action = null;
        }
        gradientOk = background != null;
        gradientPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        darkenPaint = darken;
        serviceBackground = background;
        serviceApplyMethod = apply;
        serviceAction = action;
        frameDark = Color.luminance(QuantaJavaHooks.themeColor("key_windowBackgroundWhite")) <= .5f;
        flatPaint.setColor(QuantaJavaHooks.themeColor("key_chats_actionBackground"));
        int iconColor = QuantaJavaHooks.themeColor("key_chat_serviceIcon");
        if (iconColor == 0) {
            iconColor = 0xFFFFFFFF;
        }
        iconFilter = new PorterDuffColorFilter(iconColor, PorterDuff.Mode.MULTIPLY);
        startEntrance();
    }

    private void startEntrance() {
        ValueAnimator animator = QuantaClient.valueAnimator(0f, 1f);
        animator.setDuration(280);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                enterT = (Float) animation.getAnimatedValue();
                invalidate();
            }
        });
        enterAnimator = animator;
        animator.start();
    }

    private static Paint themePaint(String paintKey) {
        try {
            Class<?> theme = Class.forName("org.telegram.ui.ActionBar.Theme");
            Class<?> rpClass = Class.forName("org.telegram.ui.ActionBar.Theme$ResourcesProvider");
            Method method = theme.getMethod("getThemePaint", String.class, rpClass);
            return (Paint) method.invoke(null, paintKey, null);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaFabRadialMenu", "themePaint failed: " + paintKey, t);
            return null;
        }
    }

    private Drawable loadIcon(Context context, String name) {
        try {
            int id = context.getResources().getIdentifier(name, "drawable", context.getPackageName());
            if (id == 0) {
                com.quanta.core.QuantaLog.e("QuantaFabRadialMenu", "icon missing: " + name);
                return null;
            }
            return context.getResources().getDrawable(id).mutate();
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaFabRadialMenu", "icon failed: " + name, t);
            return null;
        }
    }

    public void update(float rawX, float rawY) {
        if (dismissed) {
            return;
        }
        float x = rawX - decorX;
        float y = rawY - decorY;
        float dx = x - fabX;
        float dy = y - fabY;
        nearFab = Math.hypot(dx, dy) <= QuantaJavaHooks.dp(DEAD_ZONE_DP);
        if (!tracking) {
            tracking = true;
            lastX = x;
            lastY = y;
            driftX = 0f;
            driftY = 0f;
            return;
        }
        float movedX = Math.abs(x - lastX);
        float movedY = y - lastY;
        lastX = x;
        lastY = y;
        if (!scrubbing) {
            driftX = driftX * .7f + movedX * .3f;
            driftY = driftY * .7f + Math.abs(movedY) * .3f;
            if (driftY < QuantaJavaHooks.dp(.5f) || driftY <= driftX * 1.5f) {
                return;
            }
            scrubbing = true;
            anchorY = y;
            return;
        }
        float travel = anchorY - y;
        float threshold = QuantaJavaHooks.dp(stepped ? STEP_DP : FIRST_STEP_DP);
        if (travel >= threshold) {
            anchorY = y;
            stepped = true;
            if (slot < aliases.length - 1) {
                move(1);
            }
        } else if (travel <= -threshold) {
            anchorY = y;
            stepped = true;
            if (slot > 0) {
                move(-1);
            }
        }
    }

    private void move(int delta) {
        slot += delta;
        try {
            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK,
                    HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
        } catch (Throwable ignored) {
        }
        animateCarriage(slot);
        invalidate();
    }

    private void animateCarriage(float toSlot) {
        if (carriageAnimator != null) {
            carriageAnimator.cancel();
        }
        ValueAnimator animator = QuantaClient.valueAnimator(carriage, toSlot);
        animator.setDuration(180);
        animator.setInterpolator(new OvershootInterpolator(1.2f));
        animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                carriage = (Float) animation.getAnimatedValue();
                invalidate();
            }
        });
        carriageAnimator = animator;
        animator.start();
    }

    public int dismiss() {
        if (dismissed) {
            return PICK_CANCEL;
        }
        dismissed = true;
        int result = !stepped ? PICK_MAIN : (nearFab ? PICK_CANCEL : slot);
        if (enterAnimator != null) {
            enterAnimator.cancel();
        }
        if (carriageAnimator != null) {
            carriageAnimator.cancel();
        }
        ValueAnimator animator = QuantaClient.valueAnimator(0f, 1f);
        animator.setDuration(200);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                dismissT = (Float) animation.getAnimatedValue();
                invalidate();
            }
        });
        animator.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                removeFromParent();
            }

            @Override
            public void onAnimationCancel(android.animation.Animator animation) {
                removeFromParent();
            }
        });
        dismissAnimator = animator;
        animator.start();
        return result;
    }

    private void removeFromParent() {
        try {
            ViewGroup parent = (ViewGroup) getParent();
            if (parent != null) {
                parent.removeView(this);
            }
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaFabRadialMenu", "dismiss failed", ignored);
        }
    }

    public String aliasFor(int pick) {
        return pick >= 0 && pick < aliases.length ? aliases[pick] : null;
    }

    @Override
    protected void onDetachedFromWindow() {
        dismissed = true;
        if (enterAnimator != null) {
            enterAnimator.cancel();
        }
        if (carriageAnimator != null) {
            carriageAnimator.cancel();
        }
        if (dismissAnimator != null) {
            dismissAnimator.cancel();
        }
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (aliases.length == 0) {
            return;
        }
        float step = QuantaJavaHooks.dp(STEP_DP);
        float radius = QuantaJavaHooks.dp(BUBBLE_DP);
        int first = Math.max((int) Math.ceil(carriage - 2f), 0);
        int last = Math.min((int) Math.floor(carriage + 2f), aliases.length - 1);
        for (int s = first; s <= last; s++) {
            if (s != slot) {
                drawBubble(canvas, s, step, radius);
            }
        }
        drawBubble(canvas, slot, step, radius);
    }

    private void drawBubble(Canvas canvas, int s, float step, float radius) {
        float distance = Math.abs(s - carriage);
        if (distance >= 2f) {
            return;
        }
        float positionFactor = Math.max(0f, 1f - distance);
        float alphaFactor = Math.max(positionFactor, (2f - distance) * .45f);
        float shrink = (.7f + .3f * positionFactor) * (.85f + .15f * enterT);
        float vis = alphaFactor * enterT * (1f - dismissT);
        if (vis <= 0f) {
            return;
        }
        float y = fabY + (s - carriage) * -step;
        float r = radius * shrink;
        rect.set(bubbleX - r, y - r, bubbleX + r, y + r);
        if (gradientOk) {
            try {
                serviceApplyMethod.invoke(serviceBackground, serviceAction, gradientPaint,
                        (float) getWidth(), (float) displayHeight, 0f, decorY + rect.top, vis * .6f);
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaFabRadialMenu", "service apply failed", t);
                gradientPaint.setShader(null);
                gradientPaint.setColor(flatPaint.getColor());
                gradientPaint.setAlpha((int) (vis * .6f * 255));
            }
            canvas.drawRoundRect(rect, r, r, gradientPaint);
            if (darkenPaint != null) {
                int wasDarken = darkenPaint.getAlpha();
                if (frameDark) {
                    darkenPaint.setColor(Color.WHITE);
                }
                darkenPaint.setAlpha((int) (vis * .6f * 255));
                canvas.drawRoundRect(rect, r, r, darkenPaint);
                darkenPaint.setAlpha(wasDarken);
            }
        } else {
            int was = flatPaint.getAlpha();
            flatPaint.setAlpha((int) (vis * 255));
            canvas.drawRoundRect(rect, r, r, flatPaint);
            flatPaint.setAlpha(was);
        }
        Drawable icon = icons[s];
        if (icon != null) {
            float half = QuantaJavaHooks.dp(ICON_DP) * shrink / 2f;
            int left = (int) (bubbleX - half);
            int top = (int) (y - half);
            icon.setColorFilter(iconFilter);
            icon.setAlpha((int) (vis * 255));
            icon.setBounds(left, top, left + (int) (half * 2), top + (int) (half * 2));
            icon.draw(canvas);
        }
    }
}
