package com.quanta.appearance.badge;

import com.quanta.core.QuantaClient;
import com.quanta.core.QuantaLog;


import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.PathInterpolator;
import android.util.Base64;
import android.widget.FrameLayout;
import android.widget.ImageView;
import com.caverock.androidsvg.SVG;
import java.io.ByteArrayInputStream;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

public class QuantaBackBadge {
    private static final Map<Object, WeakReference<State>> states = new WeakHashMap<>();
    private static final Map<Object, WeakReference<State>> backGlassStates = new WeakHashMap<>();
    private static final Map<Object, WeakReference<State>> middleGlassStates = new WeakHashMap<>();
    private static final Map<String, Field> fieldCache = new HashMap<>();
    private static final Map<String, Method> methodCache = new HashMap<>();
    private static Bitmap chevronBitmap;
    private static int chevronBitmapSize;
    private static PorterDuffColorFilter chevronFilter;
    private static int chevronFilterColor;
    private static Method themeGetColor;
    private static int themeTextKey = -1;
    private static int themeCircleKey = -1;
    private static int themeIconKey = -1;
    private static boolean themeLookupFailed;
    private static String chevronSvg;

    private static State stateOf(Map<Object, WeakReference<State>> map, Object key) {
        if (key == null) return null;
        WeakReference<State> ref = map.get(key);
        State state = ref == null ? null : ref.get();
        if (state == null && ref != null) map.remove(key);
        return state;
    }

    private static class State {
        View actionBar;
        View backButton;
        View avatarContainer;
        BadgeView badge;
        WeakReference<Object> activityRef;
        Object messagesStorage;
        Object notificationCenter;
        Object unreadObserver;
        int account = -1;
        int updateEvent = -1;
        int dialogsEvent = -1;
        long excludedDialogId;
        long excludedTopicId;
        int excludedTotal = -1;
        Drawable glassBack;
        Drawable glassMiddle;
        Drawable originalBackground;
        Drawable originalIcon;
        android.graphics.ColorFilter originalFilter;
        boolean chevronInstalled;
        Drawable rippleBackground;
        RippleDrawable ripple;
        int rippleColor;
        int rippleHeight;
        int count;
        boolean shown;
        boolean blocked;
        boolean destroyed;
        boolean applyingLayout;
        boolean chevronTriggered;
        boolean clientMovesAvatar;
        boolean middleMovesAvatar;
        float density;
        float appliedGrowth = -1f;
        int glassPadding;
        float growth;
        float targetGrowth;
        float shownGrowth;
        float chevron;
        long lastCountCheck;
        ValueAnimator growthAnimator;
        ValueAnimator chevronAnimator;
        View.OnLayoutChangeListener backLayoutListener;
        View.OnLayoutChangeListener badgeLayoutListener;
    }

    private static class BadgeView extends View {
        private final Paint circlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private String text = "";
        private int badgeWidthDp = 18;
        private float textWidth;
        private final Paint.FontMetrics metrics = new Paint.FontMetrics();

        BadgeView(Context context) {
            super(context);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTextSize(px(context, 12f));
            textPaint.setTypeface(boldTypeface());
            setClickable(false);
            setFocusable(false);
            setVisibility(GONE);
        }

        void setCount(int count) {
            String next = String.valueOf(count);
            if (next.equals(text)) {
                return;
            }
            text = next;
            badgeWidthDp = text.length() == 1 ? 18 : text.length() == 2 ? 24 : 30;
            textWidth = textPaint.measureText(text);
            requestLayout();
            invalidate();
        }

        float textWidthPx() {
            return textWidth;
        }

        int badgeWidthPx() {
            return dp(getContext(), badgeWidthDp);
        }

        int badgeHeightPx() {
            return dp(getContext(), 16f);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            setMeasuredDimension(badgeWidthPx(), badgeHeightPx());
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (text.isEmpty()) {
                return;
            }
            circlePaint.setColor(themeColor(false));
            textPaint.setColor(themeColor(true));
            rect.set(0, 0, getWidth(), getHeight());
            float radius = getHeight() / 2f;
            canvas.drawRoundRect(rect, radius, radius, circlePaint);
            textPaint.getFontMetrics(metrics);
            float baseline = getHeight() / 2f - (metrics.ascent + metrics.descent) / 2f;
            canvas.drawText(text, getWidth() / 2f, baseline, textPaint);
        }
    }

    private static float density(Context context) {
        return context.getResources().getDisplayMetrics().density;
    }

    private static int dp(Context context, float value) {
        return (int) Math.ceil(density(context) * value);
    }

    private static float px(Context context, float value) {
        return density(context) * value;
    }

    private static Typeface boldTypeface() {
        try {
            Class<?> utilities = Class.forName("org.telegram.messenger.AndroidUtilities");
            Object typeface = utilities.getMethod("bold").invoke(null);
            if (typeface instanceof Typeface) {
                return (Typeface) typeface;
            }
        } catch (Throwable t) {
        }
        return Typeface.DEFAULT_BOLD;
    }

    private static int themeColor(boolean text) {
        try {
            if (themeGetColor == null && !themeLookupFailed) {
                Class<?> theme = Class.forName("org.telegram.ui.ActionBar.Theme");
                themeTextKey = theme.getField("key_actionBarActionModeDefault").getInt(null);
                themeCircleKey = theme.getField("key_actionBarActionModeDefaultIcon").getInt(null);
                themeIconKey = theme.getField("key_actionBarDefaultIcon").getInt(null);
                themeGetColor = theme.getMethod("getColor", int.class);
            }
            if (themeGetColor != null) {
                Object color = themeGetColor.invoke(null, Integer.valueOf(text ? themeTextKey : themeCircleKey));
                if (color instanceof Integer) {
                    return (Integer) color;
                }
            }
        } catch (Throwable t) {
            themeLookupFailed = true;
        }
        return text ? Color.WHITE : Color.GRAY;
    }

    private static Field findField(Class<?> cls, String name) {
        String key = cls.getName() + "#" + name;
        Field cached = fieldCache.get(key);
        if (cached != null) {
            return cached;
        }
        for (Class<?> c = cls; c != null; c = c.getSuperclass()) {
            try {
                Field field = c.getDeclaredField(name);
                field.setAccessible(true);
                fieldCache.put(key, field);
                return field;
            } catch (Throwable t) {
            }
        }
        return null;
    }

    private static Object fieldValue(Object target, String name) {
        if (target == null) {
            return null;
        }
        try {
            Field field = findField(target.getClass(), name);
            return field == null ? null : field.get(target);
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean booleanField(Object target, String name) {
        Object value = fieldValue(target, name);
        return value instanceof Boolean && (Boolean) value;
    }

    private static int intField(Object target, String name, int fallback) {
        Object value = fieldValue(target, name);
        return value instanceof Number ? ((Number) value).intValue() : fallback;
    }

    private static Object call(Object target, String methodName) {
        return call(target, methodName, new Class<?>[0]);
    }

    private static Object call(Object target, String methodName,
            Class<?>[] types, Object... args) {
        if (target == null) {
            return null;
        }
        try {
            StringBuilder key = new StringBuilder(target.getClass().getName())
                .append('#').append(methodName);
            for (Class<?> type : types) {
                key.append('#').append(type.getName());
            }
            Method method = methodCache.get(key.toString());
            if (method == null) {
                for (Class<?> c = target.getClass(); c != null && method == null;
                        c = c.getSuperclass()) {
                    try {
                        method = c.getDeclaredMethod(methodName, types);
                    } catch (NoSuchMethodException ignored) {
                    }
                }
                if (method == null) {
                    return null;
                }
                method.setAccessible(true);
                methodCache.put(key.toString(), method);
            }
            return method.invoke(target, args);
        } catch (Throwable t) {
            return null;
        }
    }

    private static long longField(Object target, String name) {
        Object value = fieldValue(target, name);
        return value instanceof Number ? ((Number) value).longValue() : 0L;
    }

    public static void setChevronSvg(String svgBase64) {
        if (svgBase64 != null && svgBase64.length() > 0) {
            chevronSvg = svgBase64;
        }
    }

    private static int iconColor() {
        themeColor(true);
        try {
            if (themeGetColor != null && themeIconKey >= 0) {
                Object color = themeGetColor.invoke(null, Integer.valueOf(themeIconKey));
                if (color instanceof Integer) {
                    return (Integer) color;
                }
            }
        } catch (Throwable t) {
        }
        return Color.BLACK;
    }

    private static void tintChevron(State state) {
        if (state.chevronInstalled && state.backButton instanceof ImageView) {
            int color = iconColor();
            if (chevronFilter == null || chevronFilterColor != color) {
                chevronFilter = new PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN);
                chevronFilterColor = color;
            }
            ((ImageView) state.backButton).setColorFilter(chevronFilter);
        }
    }

    private static void installChevron(State state) {
        if (state.chevronInstalled || chevronSvg == null
                || !(state.backButton instanceof ImageView)) {
            return;
        }
        try {
            Context context = state.backButton.getContext();
            int size = dp(context, 24f);
            if (chevronBitmap == null || chevronBitmapSize != size) {
                byte[] raw = Base64.decode(chevronSvg, Base64.DEFAULT);
                SVG svg = SVG.getFromInputStream(new ByteArrayInputStream(raw));
                svg.setDocumentWidth(size);
                svg.setDocumentHeight(size);
                chevronBitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
                svg.renderToCanvas(new Canvas(chevronBitmap));
                chevronBitmapSize = size;
            }
            Bitmap bitmap = chevronBitmap;
            ImageView back = (ImageView) state.backButton;
            state.originalIcon = back.getDrawable();
            state.originalFilter = back.getColorFilter();
            back.setImageDrawable(new BitmapDrawable(context.getResources(), bitmap));
            state.chevronInstalled = true;
            tintChevron(state);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaBackBadge", "installChevron: caught Throwable", t);
        }
    }

    public static boolean hasBadge(Object backButton) {
        return stateOf(states, backButton) != null;
    }

    public static void createBadge(Object actionBarObject, Object backButtonObject) {
        try {
            if (!(actionBarObject instanceof ViewGroup) || !(backButtonObject instanceof View)) {
                return;
            }
            if (stateOf(states, backButtonObject) != null) {
                return;
            }
            final State state = new State();
            state.actionBar = (View) actionBarObject;
            state.backButton = (View) backButtonObject;
            state.density = density(state.backButton.getContext());
            state.badge = new BadgeView(state.backButton.getContext());
            state.originalBackground = state.backButton.getBackground();
            FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                dp(state.backButton.getContext(), 30f),
                dp(state.backButton.getContext(), 16f),
                Gravity.LEFT | Gravity.TOP);
            params.leftMargin = dp(state.backButton.getContext(), 30f);
            ((ViewGroup) state.actionBar).addView(state.badge, params);
            state.backLayoutListener = new View.OnLayoutChangeListener() {
                @Override
                public void onLayoutChange(View view, int left, int top, int right, int bottom,
                        int oldLeft, int oldTop, int oldRight, int oldBottom) {
                    applyBackLayout(state);
                    positionBadge(state);
                }
            };
            state.badgeLayoutListener = new View.OnLayoutChangeListener() {
                @Override
                public void onLayoutChange(View view, int left, int top, int right, int bottom,
                        int oldLeft, int oldTop, int oldRight, int oldBottom) {
                    positionBadge(state);
                }
            };
            state.backButton.addOnLayoutChangeListener(state.backLayoutListener);
            state.badge.addOnLayoutChangeListener(state.badgeLayoutListener);
            states.put(state.backButton, new WeakReference<State>(state));
            installChevron(state);
            refreshGlass(state);
            installRipple(state);
            applyBackLayout(state);
            positionBadge(state);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaBackBadge", "createBadge: caught Throwable", t);
        }
    }

    private static void refreshGlass(State state) {
        Object glassBack = fieldValue(state.actionBar, "glassDrawableBack");
        if (glassBack instanceof Drawable && glassBack != state.glassBack) {
            if (state.glassBack != null) {
                backGlassStates.remove(state.glassBack);
            }
            state.glassBack = (Drawable) glassBack;
            backGlassStates.put(state.glassBack, new WeakReference<State>(state));
        }
        Object glassMiddle = fieldValue(state.actionBar, "glassDrawable");
        if (glassMiddle instanceof Drawable && glassMiddle != state.glassMiddle) {
            if (state.glassMiddle != null) {
                middleGlassStates.remove(state.glassMiddle);
            }
            state.glassMiddle = (Drawable) glassMiddle;
            middleGlassStates.put(state.glassMiddle, new WeakReference<State>(state));
        }
        if (state.avatarContainer == null || state.avatarContainer.getParent() != state.actionBar) {
            Object avatar = fieldValue(state.actionBar, "chatAvatarContainer");
            if (avatar instanceof View && ((View) avatar).getParent() == state.actionBar) {
                state.avatarContainer = (View) avatar;
            }
        }
        Object clientAvatar = fieldValue(state.actionBar, "chatAvatarContainer");
        boolean center = booleanField(state.actionBar, "centerTitleAndGlass");
        state.clientMovesAvatar = clientAvatar == state.avatarContainer
            && booleanField(state.actionBar, "drawGlassMiddlePill") && !center;
        state.middleMovesAvatar = clientAvatar == state.avatarContainer && !center;
        state.glassPadding = intField(state.actionBar, "glassPadding",
            (int) Math.ceil(state.density * 6f));
    }

    private static int rippleColor(State state) {
        boolean actionMode = booleanField(state.actionBar, "actionModeVisible");
        return intField(state.actionBar,
            actionMode ? "itemsActionModeBackgroundColor" : "itemsBackgroundColor", Color.GRAY);
    }

    private static void installRipple(State state) {
        try {
            int height = state.backButton.getHeight();
            int color = rippleColor(state);
            if (state.rippleBackground != null && state.rippleHeight == height) {
                if (state.rippleColor != color && state.ripple != null) {
                    state.ripple.setColor(ColorStateList.valueOf(color));
                    state.rippleColor = color;
                }
                if (state.backButton.getBackground() != state.rippleBackground) {
                    state.backButton.setBackground(state.rippleBackground);
                }
                return;
            }
            Context context = state.backButton.getContext();
            GradientDrawable mask = new GradientDrawable();
            mask.setColor(Color.WHITE);
            mask.setCornerRadius(px(context, 23f));
            state.ripple = new RippleDrawable(ColorStateList.valueOf(color), null, mask);
            int verticalInset = height > 0
                ? Math.max(0, (height - dp(context, 46f)) / 2)
                : dp(context, 5f);
            state.rippleBackground = new InsetDrawable(state.ripple,
                dp(context, 4f), verticalInset, 0, verticalInset);
            state.rippleColor = color;
            state.rippleHeight = height;
            state.backButton.setBackground(state.rippleBackground);
        } catch (Throwable t) {
        }
    }

    private static float growthForCount(int count) {
        int digits = String.valueOf(count).length();
        float rightPadding = digits == 1 ? 3.5f : digits == 2 ? 7.5f : 13.5f;
        return 30f + 35f + rightPadding - 58f;
    }

    private static void applyBackLayout(State state) {
        if (state.destroyed || state.applyingLayout) {
            return;
        }
        View back = state.backButton;
        if (back.getHeight() == 0) {
            return;
        }
        Context context = back.getContext();
        int width = Math.max(dp(context, 54f),
            Math.round(px(context, 50f + state.growth)));
        int chevronShift = Math.round(px(context, 6f) * state.chevron);
        int paddingLeft = -chevronShift;
        int paddingRight = width - dp(context, 54f) + chevronShift;
        state.applyingLayout = true;
        try {
            if (back.getPaddingLeft() != paddingLeft || back.getPaddingRight() != paddingRight) {
                Field ignoreField = findField(state.actionBar.getClass(), "ignoreLayoutRequest");
                boolean wasIgnoring = false;
                try {
                    if (ignoreField != null) {
                        wasIgnoring = ignoreField.getBoolean(state.actionBar);
                        ignoreField.setBoolean(state.actionBar, true);
                    }
                    back.setPadding(paddingLeft, 0, paddingRight, 0);
                } finally {
                    if (ignoreField != null) {
                        ignoreField.setBoolean(state.actionBar, wasIgnoring);
                    }
                }
            }
            if (back.getWidth() != width) {
                back.layout(back.getLeft(), back.getTop(),
                    back.getLeft() + width, back.getBottom());
            }
        } catch (Throwable t) {
        } finally {
            state.applyingLayout = false;
        }
        installRipple(state);
    }

    private static void positionBadge(State state) {
        if (state.destroyed || state.badge == null) {
            return;
        }
        View back = state.backButton;
        if (back.getHeight() == 0) {
            return;
        }
        Context context = back.getContext();
        int badgeWidth = state.badge.badgeWidthPx();
        int badgeHeight = state.badge.badgeHeightPx();
        float defaultWidth = Math.max(px(context, 12f), state.badge.textWidthPx())
            + px(context, 11f);
        int left = Math.round(px(context, 30f) + (defaultWidth - badgeWidth) / 2f);
        int top = back.getTop() + (back.getHeight() - badgeHeight) / 2;
        if (state.badge.getLeft() != left || state.badge.getTop() != top
                || state.badge.getWidth() != badgeWidth
                || state.badge.getHeight() != badgeHeight) {
            state.badge.measure(
                View.MeasureSpec.makeMeasureSpec(badgeWidth, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(badgeHeight, View.MeasureSpec.EXACTLY));
            state.badge.layout(left, top, left + badgeWidth, top + badgeHeight);
        }
    }

    private static void applyGrowth(State state) {
        if (state.growth == state.appliedGrowth) {
            return;
        }
        state.appliedGrowth = state.growth;
        float progress = state.shownGrowth > 0f
            ? Math.max(0f, Math.min(1f, state.growth / state.shownGrowth))
            : 0f;
        state.badge.setAlpha(progress);
        state.badge.setScaleX(progress);
        state.badge.setScaleY(progress);
        state.badge.setVisibility(state.shown || state.growth > 0f ? View.VISIBLE : View.GONE);
        if (state.avatarContainer != null
                && state.avatarContainer.getParent() == state.actionBar) {
            if (!state.clientMovesAvatar) {
                state.avatarContainer.setTranslationX(state.density * state.growth);
            }
        }
        applyBackLayout(state);
        positionBadge(state);
        state.actionBar.invalidate();
    }

    private static void animateChevron(State state, float target) {
        if (state.chevronAnimator != null) {
            state.chevronAnimator.cancel();
            state.chevronAnimator = null;
        }
        if (state.chevron == target) {
            return;
        }
        ValueAnimator animator = QuantaClient.valueAnimator(state.chevron, target);
        animator.setDuration(220);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                state.chevron = (Float) animation.getAnimatedValue();
                applyBackLayout(state);
                state.actionBar.invalidate();
            }
        });
        state.chevronAnimator = animator;
        animator.start();
    }

    private static void animateGrowth(State state, float target) {
        state.targetGrowth = target;
        if (target > 0f) {
            state.shownGrowth = target;
        }
        if (state.growthAnimator != null) {
            state.growthAnimator.cancel();
            state.growthAnimator = null;
        }
        if (state.growth == target) {
            applyGrowth(state);
            return;
        }
        final boolean showing = target > state.growth;
        state.chevronTriggered = false;
        if (!showing) {
            animateChevron(state, 0f);
        }
        ValueAnimator animator = QuantaClient.valueAnimator(state.growth, target);
        animator.setDuration(380);
        animator.setInterpolator(new PathInterpolator(0.23f, 1f, 0.32f, 1f));
        animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                state.growth = (Float) animation.getAnimatedValue();
                if (showing && !state.chevronTriggered
                        && animation.getAnimatedFraction() >= 0.5f) {
                    state.chevronTriggered = true;
                    animateChevron(state, 1f);
                }
                applyGrowth(state);
            }
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                state.growth = target;
                if (showing) {
                    animateChevron(state, 1f);
                }
                applyGrowth(state);
            }
        });
        state.growthAnimator = animator;
        animator.start();
    }

    private static void applyCount(State state, int count, boolean blocked) {
        int clamped = Math.max(0, Math.min(999, count));
        boolean changed = clamped != state.count || blocked != state.blocked;
        state.count = clamped;
        state.blocked = blocked;
        state.shown = clamped > 0 && !blocked && state.glassBack != null;
        if (clamped > 0 && changed) {
            state.badge.setCount(clamped);
        }
        float target = state.shown ? growthForCount(clamped) : 0f;
        if (changed || target != state.targetGrowth) {
            animateGrowth(state, target);
        } else {
            applyGrowth(state);
        }
        positionBadge(state);
    }

    private static boolean activityBlocked(State state, Object activity) {
        if (activity == null) {
            return true;
        }
        Object feed = call(activity, "isFeedSearch");
        if (feed instanceof Boolean && (Boolean) feed) {
            return true;
        }
        if (booleanField(activity, "inPreviewMode")) {
            return true;
        }
        return booleanField(state.actionBar, "actionModeVisible")
            || booleanField(state.actionBar, "isSearchFieldVisible")
            || state.backButton.getVisibility() != View.VISIBLE;
    }

    private static int currentDialogContribution(Object activity) {
        Object controller = call(activity, "getMessagesController");
        Object dialogValue = call(activity, "getDialogId");
        long dialogId = dialogValue instanceof Number
            ? ((Number) dialogValue).longValue() : longField(activity, "dialog_id");
        if (controller == null || dialogId == 0) {
            return 0;
        }
        Object dialog = call(controller, "getDialog",
            new Class<?>[]{long.class}, Long.valueOf(dialogId));
        if (dialog == null || intField(dialog, "folder_id", 0) == 1) {
            return 0;
        }
        Object topicValue = call(activity, "getTopicId");
        long topicId = topicValue instanceof Number
            ? ((Number) topicValue).longValue() : 0L;
        if (topicId != 0) {
            Object topic = fieldValue(activity, "forumTopic");
            if (topic == null || intField(topic, "unread_count", 0) <= 0) {
                return 0;
            }
            Object topics = call(controller, "getTopicsController");
            Object counts = call(topics, "getForumUnreadCount",
                new Class<?>[]{long.class}, Long.valueOf(-dialogId));
            if (!(counts instanceof int[]) || ((int[]) counts).length == 0
                    || ((int[]) counts)[0] != 1) {
                return 0;
            }
        } else {
            Object thread = call(activity, "isThreadChat");
            if (Boolean.TRUE.equals(thread) && !booleanField(activity, "isTopic")) {
                return 0;
            }
            if (intField(dialog, "unread_count", 0) <= 0
                    && !booleanField(dialog, "unread_mark")) {
                return 0;
            }
        }
        Object muted = call(controller, "isDialogMuted",
            new Class<?>[]{long.class, long.class},
            Long.valueOf(dialogId), Long.valueOf(0L));
        if (Boolean.TRUE.equals(muted)
                && intField(dialog, "unread_mentions_count", 0) <= 0) {
            Object notifications = call(activity, "getNotificationsController");
            if (!booleanField(notifications, "showBadgeMuted")) {
                return 0;
            }
        }
        return 1;
    }

    private static void removeUnreadObserver(State state) {
        if (state.notificationCenter == null || state.unreadObserver == null) {
            return;
        }
        com.quanta.core.QuantaClient.removeObserverMain(state.notificationCenter,
            state.unreadObserver, state.updateEvent, "back badge unread");
        com.quanta.core.QuantaClient.removeObserverMain(state.notificationCenter,
            state.unreadObserver, state.dialogsEvent, "back badge dialogs");
        state.notificationCenter = null;
        state.unreadObserver = null;
        state.account = -1;
    }

    private static void registerUnreadObserver(final State state, Object activity) {
        try {
            Object accountValue = call(activity, "getCurrentAccount");
            int account = accountValue instanceof Number
                ? ((Number) accountValue).intValue() : -1;
            Object center = call(activity, "getNotificationCenter");
            if (center == null || account < 0) {
                return;
            }
            if (center == state.notificationCenter && account == state.account
                    && state.unreadObserver != null) {
                return;
            }
            removeUnreadObserver(state);
            Class<?> centerClass = Class.forName(
                "org.telegram.messenger.NotificationCenter");
            final int updateEvent = centerClass.getField("updateInterfaces").getInt(null);
            final int dialogsEvent = centerClass.getField("dialogsNeedReload").getInt(null);
            Class<?> delegate = Class.forName(
                "org.telegram.messenger.NotificationCenter$NotificationCenterDelegate");
            Object observer = Proxy.newProxyInstance(delegate.getClassLoader(),
                new Class<?>[]{delegate}, new InvocationHandler() {
                    @Override
                    public Object invoke(Object proxy, Method method, Object[] args) {
                        if ("equals".equals(method.getName())) {
                            return Boolean.valueOf(proxy == args[0]);
                        }
                        if ("hashCode".equals(method.getName())) {
                            return Integer.valueOf(System.identityHashCode(proxy));
                        }
                        if ("toString".equals(method.getName())) {
                            return "QuantaBackBadgeUnreadObserver";
                        }
                        if (!"didReceivedNotification".equals(method.getName())
                                || state.destroyed || args == null || args.length < 3
                                || !(args[0] instanceof Number)) {
                            return com.quanta.core.QuantaClient.proxyDefault(method);
                        }
                        int id = ((Number) args[0]).intValue();
                        if (id == dialogsEvent) {
                            refreshCount(state);
                        } else if (id == updateEvent && args[2] instanceof Object[]) {
                            Object[] values = (Object[]) args[2];
                            int mask = values.length > 0 && values[0] instanceof Number
                                ? ((Number) values[0]).intValue() : 0;
                            if (mask == 0 || (mask & 256) != 0) {
                                refreshCount(state);
                            }
                        }
                        return com.quanta.core.QuantaClient.proxyDefault(method);
                    }
                });
            state.notificationCenter = center;
            state.unreadObserver = observer;
            state.account = account;
            state.updateEvent = updateEvent;
            state.dialogsEvent = dialogsEvent;
            Class<?>[] types = new Class<?>[]{delegate, int.class};
            boolean weak = false;
            for (Class<?> c = center.getClass(); c != null && !weak;
                    c = c.getSuperclass()) {
                try {
                    c.getDeclaredMethod("addWeakObserver", types);
                    weak = true;
                } catch (NoSuchMethodException ignored) {
                }
            }
            String add = weak ? "addWeakObserver" : "addObserver";
            call(center, add, types, observer, Integer.valueOf(updateEvent));
            call(center, add, types, observer, Integer.valueOf(dialogsEvent));
            com.quanta.core.QuantaLog.i("QuantaBackBadge",
                "[backbadge] unread observer registered account=" + account);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.w("QuantaBackBadge",
                "[backbadge] unread observer failed", t);
        }
    }

    private static void refreshCount(State state) {
        Object activity = state.activityRef == null ? null : state.activityRef.get();
        if (activity == null || state.messagesStorage == null) {
            applyCount(state, state.count,
                booleanField(state.actionBar, "actionModeVisible")
                    || booleanField(state.actionBar, "isSearchFieldVisible"));
            return;
        }
        Object countObject = call(state.messagesStorage, "getMainUnreadCount");
        int total = countObject instanceof Integer ? (Integer) countObject : state.count;
        int excluded = currentDialogContribution(activity);
        int count = Math.max(0, total - excluded);
        Object dialogValue = call(activity, "getDialogId");
        long dialogId = dialogValue instanceof Number
            ? ((Number) dialogValue).longValue() : longField(activity, "dialog_id");
        Object topicValue = call(activity, "getTopicId");
        long topicId = topicValue instanceof Number
            ? ((Number) topicValue).longValue() : 0L;
        if (excluded > 0 && (dialogId != state.excludedDialogId
                || topicId != state.excludedTopicId || total != state.excludedTotal)) {
            state.excludedDialogId = dialogId;
            state.excludedTopicId = topicId;
            state.excludedTotal = total;
            com.quanta.core.QuantaLog.i("QuantaBackBadge",
                "[backbadge] excluded current dialog account=" + state.account
                    + " dialog=" + dialogId + " topic=" + topicId
                    + " total=" + total + " shown=" + count);
        } else if (excluded == 0) {
            state.excludedDialogId = 0;
            state.excludedTopicId = 0;
            state.excludedTotal = -1;
        }
        applyCount(state, count, activityBlocked(state, activity));
    }

    public static void updateBadge(Object activity) {
        try {
            if (activity == null) {
                return;
            }
            Object actionBar = fieldValue(activity, "actionBar");
            if (actionBar == null) {
                actionBar = call(activity, "getActionBar");
            }
            if (actionBar == null) {
                return;
            }
            Object backButton = fieldValue(actionBar, "backButtonImageView");
            State state = stateOf(states, backButton);
            if (state == null) {
                return;
            }
            installChevron(state);
            tintChevron(state);
            state.activityRef = new WeakReference<>(activity);
            state.messagesStorage = call(activity, "getMessagesStorage");
            Object avatar = fieldValue(activity, "avatarContainer");
            if (avatar instanceof View && ((View) avatar).getParent() == state.actionBar) {
                state.avatarContainer = (View) avatar;
            }
            refreshGlass(state);
            installRipple(state);
            registerUnreadObserver(state, activity);
            state.lastCountCheck = System.currentTimeMillis();
            refreshCount(state);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaBackBadge", "updateBadge: caught Throwable", t);
        }
    }

    public static void refreshForActionBar(Object actionBar) {
        try {
            for (WeakReference<State> ref : states.values()) {
                State state = ref == null ? null : ref.get();
                if (state != null && state.actionBar == actionBar && !state.destroyed) {
                    refreshGlass(state);
                    installRipple(state);
                    refreshCount(state);
                    return;
                }
            }
        } catch (Throwable t) {
        }
    }

    public static void adjustGlass(Object drawableObject) {
        try {
            if (!(drawableObject instanceof Drawable)) {
                return;
            }
            Drawable drawable = (Drawable) drawableObject;
            State backState = stateOf(backGlassStates, drawable);
            if (backState != null && !backState.destroyed) {
                long now = System.currentTimeMillis();
                if (now - backState.lastCountCheck >= 400) {
                    backState.lastCountCheck = now;
                    refreshGlass(backState);
                    refreshCount(backState);
                }
                if (backState.growth > 0f) {
                    if (backState.avatarContainer != null && !backState.clientMovesAvatar
                            && backState.avatarContainer.getParent() == backState.actionBar) {
                        float translation = backState.density * backState.growth;
                        if (backState.avatarContainer.getTranslationX() != translation) {
                            backState.avatarContainer.setTranslationX(translation);
                        }
                    }
                    Rect bounds = drawable.getBounds();
                    if (bounds.width() == (int) Math.ceil(backState.density * 46f)
                            + backState.glassPadding * 2) {
                        drawable.setBounds(bounds.left, bounds.top,
                            bounds.right + Math.round(backState.density * backState.growth),
                            bounds.bottom);
                    }
                }
                return;
            }
            State middleState = stateOf(middleGlassStates, drawable);
            if (middleState != null && !middleState.destroyed && middleState.growth > 0f) {
                int gap = Math.min(middleState.glassPadding,
                    (int) Math.ceil(middleState.density * 6f));
                Rect bounds = drawable.getBounds();
                if (bounds.left == (int) Math.ceil(middleState.density * 46f) + gap) {
                    drawable.setBounds(
                        bounds.left + Math.round(middleState.density * middleState.growth),
                        bounds.top, bounds.right, bounds.bottom);
                    if (middleState.avatarContainer != null
                            && middleState.avatarContainer.getParent() == middleState.actionBar) {
                        float growthPx = middleState.density * middleState.growth;
                        float translation = middleState.middleMovesAvatar
                            ? middleState.avatarContainer.getTranslationX() + growthPx
                            : growthPx;
                        if (middleState.avatarContainer.getTranslationX() != translation) {
                            middleState.avatarContainer.setTranslationX(translation);
                        }
                    }
                }
            }
        } catch (Throwable t) {
        }
    }

    public static void destroyBadge(final Object activity) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            com.quanta.core.QuantaLog.i("QuantaBackBadge",
                "[memory] badge destroy queued to main thread");
            QuantaClient.postTeardown(new Runnable() {
                public void run() { destroyBadge(activity); }
            });
            return;
        }
        try {
            if (activity == null) {
                return;
            }
            Object actionBar = fieldValue(activity, "actionBar");
            Object backButton = actionBar == null
                ? null : fieldValue(actionBar, "backButtonImageView");
            State state = stateOf(states, backButton);
            if (backButton != null) states.remove(backButton);
            if (state == null) {
                return;
            }
            destroyState(state);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaBackBadge", "destroyBadge: caught Throwable", t);
        }
    }

    public static void destroyAll() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            com.quanta.core.QuantaLog.i("QuantaBackBadge",
                "[memory] badge teardown queued to main thread");
            QuantaClient.postTeardown(new Runnable() {
                public void run() { destroyAll(); }
            });
            return;
        }
        java.util.List<State> copy = new java.util.ArrayList<State>();
        for (WeakReference<State> ref : states.values()) {
            State state = ref == null ? null : ref.get();
            if (state != null) copy.add(state);
        }
        int destroyed = 0;
        for (State state : copy) {
            if (state != null && !state.destroyed) {
                destroyState(state);
                destroyed++;
            }
        }
        states.clear();
        backGlassStates.clear();
        middleGlassStates.clear();
        chevronBitmap = null;
        chevronFilter = null;
        com.quanta.core.QuantaLog.i("QuantaBackBadge",
            "[memory] badge teardown destroyed=" + destroyed);
    }

    private static void destroyState(State state) {
        try {
            if (state == null || state.destroyed) {
                return;
            }
            state.destroyed = true;
            removeUnreadObserver(state);
            if (state.growthAnimator != null) {
                state.growthAnimator.cancel();
            }
            if (state.chevronAnimator != null) {
                state.chevronAnimator.cancel();
            }
            if (state.glassBack != null) {
                backGlassStates.remove(state.glassBack);
            }
            if (state.glassMiddle != null) {
                middleGlassStates.remove(state.glassMiddle);
            }
            state.backButton.removeOnLayoutChangeListener(state.backLayoutListener);
            state.badge.removeOnLayoutChangeListener(state.badgeLayoutListener);
            if (state.badge.getParent() instanceof ViewGroup) {
                ((ViewGroup) state.badge.getParent()).removeView(state.badge);
            }
            Context context = state.backButton.getContext();
            state.backButton.setPadding(dp(context, 1f), 0, 0, 0);
            if (state.backButton.getHeight() > 0) {
                state.backButton.layout(state.backButton.getLeft(), state.backButton.getTop(),
                    state.backButton.getLeft() + dp(context, 54f),
                    state.backButton.getBottom());
            }
            state.backButton.setBackground(state.originalBackground);
            if (state.chevronInstalled && state.backButton instanceof ImageView) {
                ((ImageView) state.backButton).setImageDrawable(state.originalIcon);
                ((ImageView) state.backButton).setColorFilter(state.originalFilter);
            }
            if (state.avatarContainer != null) {
                state.avatarContainer.setTranslationX(0f);
            }
            state.actionBar.invalidate();
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaBackBadge", "destroyState: caught Throwable", t);
        } finally {
            if (state != null) {
                try { removeUnreadObserver(state); } catch (Throwable ignored) {}
                try {
                    if (state.backButton != null && state.backLayoutListener != null) {
                        state.backButton.removeOnLayoutChangeListener(state.backLayoutListener);
                    }
                    if (state.badge != null && state.badgeLayoutListener != null) {
                        state.badge.removeOnLayoutChangeListener(state.badgeLayoutListener);
                    }
                } catch (Throwable ignored) {}
                state.actionBar = null;
                state.backButton = null;
                state.avatarContainer = null;
                state.badge = null;
                state.messagesStorage = null;
                state.glassBack = null;
                state.glassMiddle = null;
                state.originalBackground = null;
                state.originalIcon = null;
                state.rippleBackground = null;
                state.ripple = null;
                state.growthAnimator = null;
                state.chevronAnimator = null;
                state.backLayoutListener = null;
                state.badgeLayoutListener = null;
            }
        }
    }

}
