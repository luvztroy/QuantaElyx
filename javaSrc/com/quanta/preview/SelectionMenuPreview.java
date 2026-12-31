package com.quanta.preview;

import com.quanta.chats.QuantaContextMenu;
import com.quanta.chats.QuantaSelectionMenu;
import com.quanta.core.QuantaClient;
import com.quanta.core.QuantaLog;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.AnimatedVectorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.StrikethroughSpan;
import android.text.style.TypefaceSpan;
import android.text.style.UnderlineSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.Theme;

public class SelectionMenuPreview extends WallpaperLayout {

    private static final int RADIUS_DP = 12;
    private static final int LINE_DP = 48;
    private static final int OVERFLOW_W_DP = 56;
    private final ArrayList<String> keys;
    private final ArrayList<CharSequence> styledLabels;
    private final int[] labelWidths;
    private final ArrayList<FrameLayout> buttonPool;
    private final ArrayList<TextView> buttonLabels;
    private final ArrayList<LinearLayout.LayoutParams> buttonParams;
    private final PorterDuffColorFilter iconFilter;
    private final Rect clipRect = new Rect();
    private final FrameLayout stage;
    private final FrameLayout container;
    private final View containerBackground;
    private final LinearLayout mainPanel;
    private final ScrollView overflowPanel;
    private final LinearLayout overflowList;
    private final FrameLayout overflowButton;
    private final ImageView overflowIcon;
    private final TextView backText;
    private final View backShadow;
    private final int stageHeightDp;
    private final int cardHeightDp;
    private int builtWidth;
    private int mainWidth;
    private int panelWidth;
    private int panelHeight;
    private int containerWidth;
    private boolean hasOverflow;
    private boolean expanded;
    private boolean animating;
    private ValueAnimator animator;

    public SelectionMenuPreview(Context context, String messageText,
            ArrayList<String> visible) {
        super(context);
        childTouchEnabled = true;
        setClipChildren(false);
        setClipToPadding(false);
        setPadding(dp(10), dp(8), dp(10), dp(8));
        keys = visible == null
            ? new ArrayList<String>() : new ArrayList<String>(visible);
        styledLabels = new ArrayList<CharSequence>(keys.size());
        labelWidths = new int[keys.size()];
        buttonPool = new ArrayList<FrameLayout>(keys.size());
        buttonLabels = new ArrayList<TextView>(keys.size());
        buttonParams = new ArrayList<LinearLayout.LayoutParams>(keys.size());
        iconFilter = new PorterDuffColorFilter(Theme.getColor(
            Theme.key_windowBackgroundWhiteBlackText), PorterDuff.Mode.SRC_IN);
        TextView probe = new TextView(context);
        probe.setLayoutParams(new ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT));
        probe.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        probe.setTypeface(AndroidUtilities.bold());
        probe.setSingleLine(true);
        for (int i = 0; i < keys.size(); i++) {
            CharSequence styled = styledLabel(context, keys.get(i));
            styledLabels.add(styled);
            probe.setText(styled);
            probe.measure(MeasureSpec.UNSPECIFIED, MeasureSpec.UNSPECIFIED);
            labelWidths[i] = probe.getMeasuredWidth();
            FrameLayout button = new FrameLayout(context);
            try {
                button.setBackground(Theme.createSelectorDrawable(
                    Theme.getColor(Theme.key_listSelector),
                    Theme.RIPPLE_MASK_ALL));
            } catch (Throwable t) {
                QuantaLog.w("SelectionMenuPreview",
                    "[selection-menu] preview selector failed cause=" + t);
            }
            TextView text = label(context, styled);
            text.setGravity(Gravity.CENTER_VERTICAL);
            button.addView(text, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START));
            buttonPool.add(button);
            buttonLabels.add(text);
            buttonParams.add(new LinearLayout.LayoutParams(
                dp(LINE_DP), dp(LINE_DP)));
        }
        int maxRemaining = Math.max(0, keys.size() - 1);
        stageHeightDp = maxRemaining == 0 ? LINE_DP
            : overflowHeightDp(maxRemaining);
        cardHeightDp = 16 + stageHeightDp + 6 + 60;

        stage = new FrameLayout(context);
        stage.setClipChildren(false);
        stage.setClipToPadding(false);
        addView(stage, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(stageHeightDp)));

        container = new FrameLayout(context);
        container.setClipChildren(true);
        container.setElevation(dp(1));
        containerBackground = new View(context);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        bg.setCornerRadius(dp(RADIUS_DP));
        containerBackground.setBackground(bg);
        container.addView(containerBackground, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT));
        FrameLayout.LayoutParams containerParams = new FrameLayout.LayoutParams(
            dp(OVERFLOW_W_DP), dp(LINE_DP), Gravity.BOTTOM | Gravity.END);
        stage.addView(container, containerParams);

        overflowPanel = new ScrollView(context);
        overflowPanel.setFillViewport(true);
        overflowPanel.setVerticalScrollBarEnabled(false);
        overflowPanel.setFadingEdgeLength(dp(16));
        overflowPanel.setVerticalFadingEdgeEnabled(true);
        overflowPanel.setPadding(0, dp(4), 0, dp(2));
        overflowPanel.setClipToPadding(true);
        overflowPanel.setClipChildren(true);
        overflowPanel.setNestedScrollingEnabled(true);
        overflowPanel.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View view, MotionEvent event) {
                boolean canScroll = expanded && overflowList.getHeight()
                    > overflowPanel.getHeight();
                int action = event.getActionMasked();
                if (canScroll && (action == MotionEvent.ACTION_DOWN
                        || action == MotionEvent.ACTION_MOVE)) {
                    view.getParent().requestDisallowInterceptTouchEvent(true);
                    if (action == MotionEvent.ACTION_DOWN) {
                        QuantaLog.i("SelectionMenuPreview",
                            "[selection-menu] preview overflow scroll touch");
                    }
                } else if (action == MotionEvent.ACTION_UP
                        || action == MotionEvent.ACTION_CANCEL) {
                    view.getParent().requestDisallowInterceptTouchEvent(false);
                }
                return false;
            }
        });
        overflowPanel.setVisibility(View.INVISIBLE);
        overflowPanel.setAlpha(0f);
        overflowList = new LinearLayout(context);
        overflowList.setOrientation(LinearLayout.VERTICAL);
        overflowPanel.addView(overflowList, new ScrollView.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT));
        FrameLayout.LayoutParams overflowParams =
            new FrameLayout.LayoutParams(dp(OVERFLOW_W_DP), 0,
                Gravity.BOTTOM | Gravity.END);
        overflowParams.bottomMargin = dp(LINE_DP);
        container.addView(overflowPanel, overflowParams);

        mainPanel = new LinearLayout(context);
        mainPanel.setOrientation(LinearLayout.HORIZONTAL);
        mainPanel.setGravity(Gravity.CENTER_VERTICAL);
        container.addView(mainPanel, new FrameLayout.LayoutParams(
            dp(OVERFLOW_W_DP), dp(LINE_DP),
            Gravity.BOTTOM | Gravity.END));

        overflowButton = new FrameLayout(context);
        overflowIcon = new ImageView(context);
        overflowIcon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        overflowIcon.setPadding(dp(16), dp(12), dp(16), dp(12));
        setOverflowIcon(false, false);
        overflowButton.addView(overflowIcon, new FrameLayout.LayoutParams(
            dp(OVERFLOW_W_DP), dp(LINE_DP),
            Gravity.CENTER_VERTICAL | Gravity.START));
        backText = new TextView(context);
        backText.setText(backLabel(context));
        backText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        backText.setSingleLine(true);
        backText.setAlpha(0f);
        backText.setTextColor(Theme.getColor(
            Theme.key_windowBackgroundWhiteBlackText));
        FrameLayout.LayoutParams backParams = new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER_VERTICAL | Gravity.START);
        backParams.leftMargin = dp(OVERFLOW_W_DP);
        overflowButton.addView(backText, backParams);
        backShadow = new View(context);
        backShadow.setBackgroundColor(Theme.getColor(Theme.key_divider));
        backShadow.setAlpha(0f);
        overflowButton.addView(backShadow, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 1,
            Gravity.TOP | Gravity.FILL_HORIZONTAL));
        overflowButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                toggleExpanded();
            }
        });
        container.addView(overflowButton, new FrameLayout.LayoutParams(
            dp(OVERFLOW_W_DP), dp(LINE_DP), Gravity.BOTTOM | Gravity.END));

        View input = new InputFieldPreview(context, false, false,
            messageText, true);
        LinearLayout.LayoutParams inputParams = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(60));
        inputParams.topMargin = dp(6);
        addView(input, inputParams);
        buildPanels(Math.max(1,
            getResources().getDisplayMetrics().widthPixels - dp(20)));
        QuantaLog.i("SelectionMenuPreview",
            "[selection-menu] preview built keys=" + keys
            + " radiusDp=" + RADIUS_DP + " heightDp=" + cardHeightDp
            + " inputSelected=" + (messageText != null
                && messageText.length() > 0) + " inputFullWidth=true");
    }

    private static int overflowHeightDp(int remaining) {
        int actual = Math.min(4, Math.max(2, remaining));
        int extension = actual < remaining ? LINE_DP / 2 : 0;
        return actual * LINE_DP + LINE_DP + extension;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int available = MeasureSpec.getSize(widthMeasureSpec)
            - getPaddingLeft() - getPaddingRight();
        if (available > 0 && available != builtWidth) {
            buildPanels(available);
        }
        super.onMeasure(widthMeasureSpec,
            MeasureSpec.makeMeasureSpec(dp(cardHeightDp),
                MeasureSpec.EXACTLY));
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        int available = w - getPaddingLeft() - getPaddingRight();
        if (available > 0 && available != builtWidth) {
            QuantaLog.i("SelectionMenuPreview",
                "[selection-menu] preview width changed built=" + builtWidth
                + " available=" + available + " relayout");
            post(new Runnable() {
                @Override
                public void run() {
                    requestLayout();
                }
            });
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        if (animator != null) {
            animator.cancel();
        }
        super.onDetachedFromWindow();
    }

    private void buildPanels(int availableWidth) {
        builtWidth = availableWidth;
        if (animator != null) {
            animator.cancel();
        }
        expanded = false;
        animating = false;
        Context context = getContext();
        ArrayList<String> main = new ArrayList<String>();
        ArrayList<String> remaining = new ArrayList<String>();
        ArrayList<Integer> mainIndexes = new ArrayList<Integer>();
        ArrayList<Integer> remainingIndexes = new ArrayList<Integer>();
        ArrayList<Integer> mainWidths = new ArrayList<Integer>();
        int used = 0;
        for (int i = 0; i < keys.size(); i++) {
            String key = keys.get(i);
            int width = Math.min(buttonWidth(i, i == 0), availableWidth);
            boolean last = i == keys.size() - 1;
            if (!remaining.isEmpty()
                    || !(width <= availableWidth - used - dp(OVERFLOW_W_DP)
                        || (last && width <= availableWidth - used))) {
                remaining.add(key);
                remainingIndexes.add(Integer.valueOf(i));
            } else {
                main.add(key);
                mainIndexes.add(Integer.valueOf(i));
                mainWidths.add(Integer.valueOf(width));
                used += width;
            }
        }
        hasOverflow = !remaining.isEmpty();
        mainWidth = used + (hasOverflow ? dp(OVERFLOW_W_DP) : 0);
        mainPanel.removeAllViews();
        mainPanel.setPaddingRelative(0, 0,
            hasOverflow ? dp(OVERFLOW_W_DP) : 0, 0);
        mainPanel.setAlpha(1f);
        mainPanel.setVisibility(View.VISIBLE);
        for (int i = 0; i < main.size(); i++) {
            int index = mainIndexes.get(i).intValue();
            mainPanel.addView(menuButton(index, false, i == 0),
                buttonParams(index, mainWidths.get(i).intValue(),
                    dp(LINE_DP)));
        }
        overflowList.removeAllViews();
        panelWidth = dp(OVERFLOW_W_DP);
        for (int i = 0; i < remaining.size(); i++) {
            int index = remainingIndexes.get(i).intValue();
            panelWidth = Math.max(panelWidth, overflowRowWidth(index));
            overflowList.addView(menuButton(index, true, false),
                buttonParams(index, ViewGroup.LayoutParams.MATCH_PARENT,
                    dp(42)));
        }
        panelWidth = Math.min(panelWidth, availableWidth);
        panelHeight = hasOverflow ? dp(overflowHeightDp(remaining.size()))
            : dp(LINE_DP);
        overflowPanel.scrollTo(0, 0);
        overflowPanel.setVisibility(View.INVISIBLE);
        overflowPanel.setAlpha(0f);
        FrameLayout.LayoutParams panelParams =
            (FrameLayout.LayoutParams) overflowPanel.getLayoutParams();
        panelParams.width = panelWidth;
        panelParams.height = Math.max(0, panelHeight - dp(LINE_DP));
        FrameLayout.LayoutParams mainParams =
            (FrameLayout.LayoutParams) mainPanel.getLayoutParams();
        mainParams.width = mainWidth;
        containerWidth = Math.max(mainWidth, panelWidth);
        FrameLayout.LayoutParams containerParams =
            (FrameLayout.LayoutParams) container.getLayoutParams();
        containerParams.width = containerWidth;
        containerParams.height = panelHeight;
        containerParams.rightMargin = Math.max(0,
            (availableWidth - mainWidth) / 2);
        FrameLayout.LayoutParams buttonParams =
            (FrameLayout.LayoutParams) overflowButton.getLayoutParams();
        buttonParams.width = panelWidth;
        containerBackground.setPivotX(containerWidth);
        containerBackground.setPivotY(panelHeight);
        backText.setAlpha(0f);
        backShadow.setAlpha(0f);
        setOverflowIcon(false, false);
        overflowButton.setVisibility(hasOverflow ? View.VISIBLE : View.GONE);
        overflowButton.setClickable(hasOverflow);
        overflowButton.setFocusable(hasOverflow);
        overflowButton.setContentDescription(
            "Show remaining selection menu items");
        applyMorphSize(mainWidth, dp(LINE_DP), dp(OVERFLOW_W_DP));
        QuantaLog.i("SelectionMenuPreview",
            "[selection-menu] preview layout main=" + main
            + " remaining=" + remaining
            + " mainWidthDp=" + Math.round(mainWidth
                / getResources().getDisplayMetrics().density)
            + " panelWidthDp=" + Math.round(panelWidth
                / getResources().getDisplayMetrics().density)
            + " panelHeightDp=" + Math.round(panelHeight
                / getResources().getDisplayMetrics().density));
    }

    private int buttonWidth(int index, boolean first) {
        int padding = dp(first ? 24 : 16) + dp(16);
        return Math.max(dp(LINE_DP), labelWidths[index] + padding);
    }

    private int overflowRowWidth(int index) {
        return Math.max(dp(LINE_DP),
            labelWidths[index] + dp(18) + dp(16) + dp(16) + dp(18));
    }

    private LinearLayout.LayoutParams buttonParams(int index, int width,
            int height) {
        LinearLayout.LayoutParams params = buttonParams.get(index);
        params.width = width;
        params.height = height;
        return params;
    }

    private View menuButton(int index, boolean overflow, boolean first) {
        FrameLayout button = buttonPool.get(index);
        button.setMinimumWidth(dp(LINE_DP));
        button.setMinimumHeight(dp(overflow ? 42 : LINE_DP));
        button.setPaddingRelative(overflow ? dp(34) : dp(first ? 24 : 16),
            0, overflow ? dp(34) : dp(16), 0);
        buttonLabels.get(index).setText(styledLabels.get(index));
        return button;
    }

    private TextView label(Context context, CharSequence text) {
        TextView label = new TextView(context);
        label.setText(text);
        label.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        label.setTypeface(AndroidUtilities.bold());
        label.setSingleLine(true);
        label.setEllipsize(TextUtils.TruncateAt.END);
        label.setFocusable(false);
        label.setFocusableInTouchMode(false);
        label.setTextColor(Theme.getColor(
            Theme.key_windowBackgroundWhiteBlackText));
        return label;
    }

    private CharSequence styledLabel(Context context, String key) {
        String text = QuantaSelectionMenu.label(context, key);
        SpannableStringBuilder builder = new SpannableStringBuilder(text);
        Object span = null;
        if ("bold".equals(key)) {
            span = new TypefaceSpan(AndroidUtilities.bold());
        } else if ("italic".equals(key)) {
            span = new TypefaceSpan(Typeface.create(
                AndroidUtilities.bold(), Typeface.ITALIC));
        } else if ("bold_italic".equals(key)) {
            span = new TypefaceSpan(Typeface.create(
                AndroidUtilities.bold(), Typeface.BOLD_ITALIC));
        } else if ("mono".equals(key)) {
            span = new TypefaceSpan(Typeface.MONOSPACE);
        } else if ("strike".equals(key)) {
            span = new StrikethroughSpan();
        } else if ("underline".equals(key)) {
            span = new UnderlineSpan();
        }
        if (span != null && builder.length() > 0) {
            builder.setSpan(span, 0, builder.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return builder;
    }

    private String backLabel(Context context) {
        try {
            Class<?> rString = Class.forName(
                "org.telegram.messenger.R$string");
            int resId = rString.getField("Back").getInt(null);
            Class<?> locale = Class.forName(
                "org.telegram.messenger.LocaleController");
            Object instance = locale.getMethod("getInstance").invoke(null);
            Object text = locale.getMethod("getString", String.class,
                int.class).invoke(instance, "Back",
                    Integer.valueOf(resId));
            if (text != null) {
                return String.valueOf(text);
            }
        } catch (Throwable t) {
            QuantaLog.w("SelectionMenuPreview",
                "[selection-menu] preview back label fallback cause=" + t);
        }
        return "Back";
    }

    private void setOverflowIcon(boolean back, boolean animated) {
        String name = animated
            ? (back ? "ft_avd_toarrow_animation"
                : "ft_avd_tooverflow_animation")
            : (back ? "ft_avd_tooverflow" : "ft_avd_toarrow");
        int icon = QuantaContextMenu.drawableId(name);
        if (icon == 0) {
            QuantaLog.w("SelectionMenuPreview",
                "[selection-menu] preview overflow drawable missing name="
                + name);
            return;
        }
        try {
            Drawable drawable = getContext().getResources()
                .getDrawable(icon).mutate();
            drawable.setColorFilter(iconFilter);
            overflowIcon.setImageDrawable(drawable);
            if (animated && drawable instanceof AnimatedVectorDrawable) {
                ((AnimatedVectorDrawable) drawable).start();
            }
        } catch (Throwable t) {
            QuantaLog.w("SelectionMenuPreview",
                "[selection-menu] preview overflow icon failed cause=" + t);
        }
    }

    private void toggleExpanded() {
        if (!hasOverflow || animating) {
            QuantaLog.i("SelectionMenuPreview",
                "[selection-menu] preview overflow rejected hasOverflow="
                + hasOverflow + " animating=" + animating);
            return;
        }
        QuantaLog.i("SelectionMenuPreview",
            "[selection-menu] preview overflow tap expanded=" + expanded);
        expanded = !expanded;
        animating = true;
        setOverflowIcon(expanded, true);
        overflowPanel.setVisibility(View.VISIBLE);
        mainPanel.setVisibility(View.VISIBLE);
        final int startW = expanded ? mainWidth : panelWidth;
        final int startH = expanded ? dp(LINE_DP) : panelHeight;
        final int targetW = expanded ? panelWidth : mainWidth;
        final int targetH = expanded ? panelHeight : dp(LINE_DP);
        final float startMainAlpha = mainPanel.getAlpha();
        final float startPanelAlpha = overflowPanel.getAlpha();
        final float startBackAlpha = backText.getAlpha();
        animator = QuantaClient.valueAnimator(0f, 1f);
        animator.setDuration(250);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                float t = ((Float) animation.getAnimatedValue()).floatValue();
                int w = Math.round(startW + (targetW - startW) * t);
                int h = Math.round(startH + (targetH - startH) * t);
                applyMorphSize(w, h, expanded ? w : dp(OVERFLOW_W_DP)
                    + Math.round((panelWidth - dp(OVERFLOW_W_DP))
                        * (1f - t)));
                mainPanel.setAlpha(startMainAlpha
                    + ((expanded ? 0f : 1f) - startMainAlpha) * t);
                overflowPanel.setAlpha(startPanelAlpha
                    + ((expanded ? 1f : 0f) - startPanelAlpha) * t);
                float backAlpha = startBackAlpha
                    + ((expanded ? 1f : 0f) - startBackAlpha) * t;
                backText.setAlpha(backAlpha);
                backShadow.setAlpha(backAlpha);
            }
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                finishToggle();
            }

            @Override
            public void onAnimationCancel(Animator animation) {
                finishToggle();
            }
        });
        overflowButton.setContentDescription(expanded
            ? "Hide remaining selection menu items"
            : "Show remaining selection menu items");
        animator.start();
    }

    private void finishToggle() {
        if (!animating) {
            return;
        }
        animating = false;
        applyMorphSize(expanded ? panelWidth : mainWidth,
            expanded ? panelHeight : dp(LINE_DP),
            expanded ? panelWidth : dp(OVERFLOW_W_DP));
        mainPanel.setAlpha(expanded ? 0f : 1f);
        mainPanel.setVisibility(expanded ? View.INVISIBLE : View.VISIBLE);
        overflowPanel.setAlpha(expanded ? 1f : 0f);
        overflowPanel.setVisibility(expanded ? View.VISIBLE
            : View.INVISIBLE);
        backText.setAlpha(expanded ? 1f : 0f);
        backShadow.setAlpha(expanded ? 1f : 0f);
        setOverflowIcon(expanded, false);
        QuantaLog.i("SelectionMenuPreview",
            "[selection-menu] preview overflow ok expanded=" + expanded);
    }

    private void applyMorphSize(int width, int height, int buttonWidth) {
        clipRect.set(containerWidth - width, panelHeight - height,
            containerWidth, panelHeight);
        container.setClipBounds(clipRect);
        containerBackground.setScaleX(containerWidth == 0 ? 1f
            : (float) width / containerWidth);
        containerBackground.setScaleY(panelHeight == 0 ? 1f
            : (float) height / panelHeight);
        overflowButton.setTranslationX(panelWidth - buttonWidth);
    }

}
