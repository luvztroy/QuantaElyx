package com.quanta.preview;

import com.quanta.core.QuantaClient;
import com.quanta.core.QuantaLog;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewParent;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;


import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.Emoji;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AnimatedEmojiDrawable;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.LayoutHelper;

public class PinnedReactionsPreview extends WallpaperLayout {

    public interface ReorderListener {
        boolean onPinnedReactionsReorderCommit(boolean isChannel, int from,
            int to, String expectedOrder);
        void onPinnedReactionsReorderSettled(boolean isChannel, int from,
            int to, boolean committed);
    }

    private static final String[] defaultReactions = {"\uD83D\uDC4D", "\u2764\uFE0F", "\uD83D\uDD25", "\uD83C\uDF89", "\uD83D\uDE02", "\uD83D\uDE2E", "\uD83D\uDE22"};
    private static final long[] refreshDelays = {300L, 1000L, 2500L, 5000L};

    private final boolean defaultPreview;
    private final boolean enabled;
    private final int highlighted;
    private String currentOrder;
    private PreviewSupport.ReactionBar bar;
    private int refreshAttempt;
    private final java.util.ArrayList<View> itemViews =
        new java.util.ArrayList<View>();
    private final int reactionCount;
    private java.lang.ref.WeakReference<ReorderListener> reorderListener;
    private boolean reorderChannel;
    private String reorderDescription;
    private float[] springPos;
    private float[] springVel;
    private float[] springTarget;
    private float springScale = 1f;
    private float springScaleVel;
    private float springScaleTarget = 1f;
    private int dragIndex = -1;
    private int targetIndex = -1;
    private int activePointerId = -1;
    private int frameGeneration;
    private boolean touchDown;
    private boolean dragging;
    private boolean settling;
    private boolean settleCancelled;
    private boolean commitSent;
    private boolean frameRunning;
    private ReorderListener pendingListener;
    private boolean pendingChannel;
    private String pendingDescription;
    private boolean pendingBind;
    private float downRawX;
    private float downRawY;
    private float fingerLogical;
    private float fingerVelocity;
    private float lastFingerLogical;
    private long lastMoveTime;
    private long lastFrameTime;
    private final Runnable longPressRunnable = new Runnable() {
        @Override
        public void run() {
            startDrag();
        }
    };
    private final Runnable refreshRunnable = new Runnable() {
        @Override
        public void run() {
            refreshDefaultPreview();
        }
    };

    private static JSONArray clientDefaultReactions() {
        JSONArray out = new JSONArray();
        java.util.HashSet<String> seen = new java.util.HashSet<String>();
        try {
            Class<?> controllerClass = Class.forName(
                "org.telegram.messenger.MediaDataController");
            Object controller = controllerClass.getMethod("getInstance", int.class)
                .invoke(null, UserConfig.selectedAccount);
            try {
                controllerClass.getMethod("loadRecentAndTopReactions", boolean.class)
                    .invoke(controller, false);
            } catch (Throwable t) {
                QuantaLog.w("PinnedReactionsPreview",
                    "[pinned-reactions] client recent/top load failed cause=" + t);
            }
            boolean premium = UserConfig.getInstance(UserConfig.selectedAccount)
                .isPremium();
            int top = addClientReactions(out, seen, controllerClass
                .getMethod("getTopReactions").invoke(controller), premium, true);
            int recent = addClientReactions(out, seen, controllerClass
                .getMethod("getRecentReactions").invoke(controller), premium, false);
            int enabled = addClientReactions(out, seen, controllerClass
                .getMethod("getEnabledReactionsList").invoke(controller), premium, false);
            if (out.length() > 0) {
                QuantaLog.i("PinnedReactionsPreview",
                    "[pinned-reactions] client reaction bar order source=top>recent>enabled"
                    + " top=" + top + " recent=" + recent + " enabled=" + enabled
                    + " premium=" + premium + " account="
                    + UserConfig.selectedAccount + " order=" + out);
                return out;
            }
            QuantaLog.w("PinnedReactionsPreview",
                "[pinned-reactions] client reaction bar empty, static fallback");
        } catch (Throwable t) {
            QuantaLog.w("PinnedReactionsPreview",
                "[pinned-reactions] client reaction bar failed, static fallback cause=" + t);
        }
        for (String emoticon : defaultReactions) {
            addDefaultReaction(out, seen, emoticon);
        }
        return out;
    }

    private static int addClientReactions(JSONArray out,
            java.util.HashSet<String> seen, Object reactions,
            boolean premium, boolean top) {
        int added = 0;
        if (!(reactions instanceof java.util.List)) return added;
        for (Object reaction : (java.util.List<?>) reactions) {
            if (out.length() >= 7) break;
            try {
                long documentId = 0;
                Object emoticon = null;
                try {
                    documentId = reaction.getClass().getField("document_id")
                        .getLong(reaction);
                } catch (NoSuchFieldException ignored) {
                }
                if (documentId == 0) {
                    try {
                        emoticon = reaction.getClass().getField("emoticon")
                            .get(reaction);
                    } catch (NoSuchFieldException ignored) {
                    }
                }
                if (documentId == 0 && emoticon == null) {
                    try {
                        emoticon = reaction.getClass().getField("reaction")
                            .get(reaction);
                    } catch (NoSuchFieldException ignored) {
                    }
                }
                if (documentId == 0 && emoticon == null) {
                    continue;
                }
                if (documentId != 0 && top && !premium) continue;
                String value = documentId != 0 ? "animated_" + documentId
                    : emoticon == null ? null : String.valueOf(emoticon);
                if (addDefaultReaction(out, seen, value)) added++;
            } catch (Throwable t) {
                QuantaLog.w("PinnedReactionsPreview",
                    "[pinned-reactions] client reaction skipped cause=" + t);
            }
        }
        return added;
    }

    private static boolean addDefaultReaction(JSONArray out,
            java.util.HashSet<String> seen, String reaction) {
        if (reaction == null || reaction.isEmpty() || out.length() >= 7
                || !seen.add(reaction)) {
            return false;
        }
        try {
            JSONObject entry = new JSONObject();
            if (reaction.startsWith("animated_")) {
                entry.put("document_id",
                    Long.parseLong(reaction.substring("animated_".length())));
            } else {
                entry.put("emoticon", reaction);
            }
            out.put(entry);
            return true;
        } catch (Throwable t) {
            QuantaLog.w("PinnedReactionsPreview",
                "[pinned-reactions] default reaction skipped cause=" + t);
            return false;
        }
    }

    public PinnedReactionsPreview(Context context, String messageText, JSONArray reactions, boolean enabled, int highlighted) {
        super(context);
        this.enabled = enabled;
        this.highlighted = highlighted;
        defaultPreview = reactions == null || reactions.length() == 0;
        if (defaultPreview) {
            reactions = clientDefaultReactions();
        }
        currentOrder = reactions.toString();
        reactionCount = defaultPreview ? 0 : reactions.length();
        springPos = new float[reactions.length()];
        springVel = new float[reactions.length()];
        springTarget = new float[reactions.length()];
        setClipChildren(false);
        setClipToPadding(false);
        bar = buildBar(context, reactions);
        int count = reactions.length();
        int barWidth = dp(16) + count * dp(36) + (count - 1) * dp(2);
        LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(barWidth, dp(74));
        barParams.leftMargin = dp(59);
        addView(bar, barParams);
        addView(QuantaPreviewCell.create(context, PreviewSupport.messageObject(PreviewSupport.textMessage(messageText))),
            LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (defaultPreview) {
            refreshAttempt = 0;
            scheduleRefresh();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(refreshRunnable);
        cancelDrag("detach", true);
        super.onDetachedFromWindow();
    }

    public void bindReorderListener(ReorderListener listener,
            boolean isChannel, String description) {
        if (dragging || settling) {
            pendingListener = listener;
            pendingChannel = isChannel;
            pendingDescription = description;
            pendingBind = true;
            QuantaLog.i("PinnedReactionsPreview",
                "[pinned-reactions] menu drag bind deferred channel="
                + isChannel + " dragging=" + dragging
                + " settling=" + settling);
            return;
        }
        reorderChannel = isChannel;
        reorderDescription = description;
        reorderListener = listener == null || defaultPreview
            || reactionCount < 2 ? null
            : new java.lang.ref.WeakReference<ReorderListener>(listener);
        childTouchEnabled = reorderListener != null;
        setOnTouchListener(null);
        if (bar != null) {
            bar.setOnTouchListener(null);
            bar.setClipChildren(false);
            bar.setClipToPadding(false);
            bar.items.setOnTouchListener(null);
            bar.items.setClipChildren(false);
            bar.items.setClipToPadding(false);
        }
        bindItemTouch();
        clearNonItemTouch(this);
        QuantaLog.i("PinnedReactionsPreview",
            "[pinned-reactions] menu drag bind channel=" + isChannel
            + " enabled=" + childTouchEnabled + " count=" + reactionCount
            + " default=" + defaultPreview);
    }

    private void bindItemTouch() {
        for (int i = 0; i < itemViews.size(); i++) {
            View item = itemViews.get(i);
            item.setClickable(childTouchEnabled);
            item.setLongClickable(false);
            item.setContentDescription(childTouchEnabled
                ? reorderDescription : null);
            item.setOnTouchListener(childTouchEnabled
                ? new MenuTouchListener(i) : null);
        }
    }

    private boolean reorderItemViews(int from, int to) {
        try {
            JSONArray entries = new JSONArray(currentOrder);
            JSONObject moved = entries.optJSONObject(from);
            if (moved == null || entries.length() != itemViews.size()) {
                throw new IllegalStateException("order size "
                    + entries.length() + " views=" + itemViews.size());
            }
            JSONArray next = new JSONArray();
            java.util.ArrayList<JSONObject> order =
                new java.util.ArrayList<JSONObject>();
            for (int i = 0; i < entries.length(); i++) {
                if (i != from) {
                    order.add(entries.optJSONObject(i));
                }
            }
            order.add(to, moved);
            for (JSONObject entry : order) {
                next.put(entry);
            }
            View movedView = itemViews.remove(from);
            itemViews.add(to, movedView);
            bar.items.removeAllViews();
            for (int i = 0; i < itemViews.size(); i++) {
                View item = itemViews.get(i);
                LinearLayout.LayoutParams params =
                    new LinearLayout.LayoutParams(dp(36), dp(48));
                params.setMargins(0, 0,
                    i < itemViews.size() - 1 ? dp(2) : 0, 0);
                bar.items.addView(item, params);
            }
            currentOrder = next.toString();
            bindItemTouch();
            QuantaLog.i("PinnedReactionsPreview",
                "[pinned-reactions] menu drag rebind in-place channel="
                + reorderChannel + " from=" + from + " to=" + to
                + " order=" + currentOrder);
            return true;
        } catch (Throwable t) {
            QuantaLog.e("PinnedReactionsPreview",
                "[pinned-reactions] menu drag rebind failed channel="
                + reorderChannel + " from=" + from + " to=" + to, t);
            return false;
        }
    }

    private void clearNonItemTouch(View view) {
        if (!itemViews.contains(view)) {
            view.setOnTouchListener(null);
            view.setClickable(false);
            view.setLongClickable(false);
        }
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                clearNonItemTouch(group.getChildAt(i));
            }
        }
    }

    private boolean isRtl() {
        return getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
    }

    private float logicalToPhysical(float logical) {
        return isRtl() ? -logical : logical;
    }

    private float physicalToLogical(float physical) {
        return isRtl() ? -physical : physical;
    }

    private float stepPx() {
        return dp(38);
    }

    private float clampFinger(float logical) {
        float step = stepPx();
        float min = -dragIndex * step;
        float max = (reactionCount - 1 - dragIndex) * step;
        if (logical < min) {
            return min - Math.min(dp(8), (min - logical) * 0.28f);
        }
        if (logical > max) {
            return max + Math.min(dp(8), (logical - max) * 0.28f);
        }
        return logical;
    }

    private float slotFinger() {
        float step = stepPx();
        return Math.max(-dragIndex * step,
            Math.min((reactionCount - 1 - dragIndex) * step,
                fingerLogical));
    }

    private void setDisallowIntercept(boolean disallow) {
        ViewParent parent = getParent();
        while (parent != null) {
            parent.requestDisallowInterceptTouchEvent(disallow);
            parent = parent.getParent();
        }
    }

    private void updateSiblingTargets() {
        float step = stepPx();
        for (int i = 0; i < reactionCount; i++) {
            if (i == dragIndex) {
                continue;
            }
            float logical = 0f;
            if (dragIndex < targetIndex && i > dragIndex
                    && i <= targetIndex) {
                logical = -step;
            } else if (dragIndex > targetIndex && i < dragIndex
                    && i >= targetIndex) {
                logical = step;
            }
            springTarget[i] = logicalToPhysical(logical);
        }
    }

    private void updateTargetIndex(boolean release) {
        float step = stepPx();
        float raw = (dragIndex * step + slotFinger()) / step;
        int next = targetIndex;
        if (release) {
            next = Math.round(raw);
        } else {
            while (next < reactionCount - 1 && raw > next + 0.56f) {
                next++;
            }
            while (next > 0 && raw < next - 0.56f) {
                next--;
            }
        }
        next = Math.max(0, Math.min(reactionCount - 1, next));
        if (next != targetIndex) {
            targetIndex = next;
            updateSiblingTargets();
            if (dragging && dragIndex >= 0) {
                itemViews.get(dragIndex).performHapticFeedback(
                    HapticFeedbackConstants.KEYBOARD_TAP);
            }
            QuantaLog.i("PinnedReactionsPreview",
                "[pinned-reactions] menu drag target channel="
                + reorderChannel + " from=" + dragIndex
                + " to=" + targetIndex);
        }
    }

    private void startDrag() {
        if (!touchDown || dragging || settling || dragIndex < 0
                || !isAttachedToWindow()) {
            return;
        }
        dragging = true;
        targetIndex = dragIndex;
        fingerLogical = clampFinger(physicalToLogical(
            fingerLogical));
        lastFingerLogical = fingerLogical;
        fingerVelocity = 0f;
        springTarget[dragIndex] = logicalToPhysical(fingerLogical);
        updateSiblingTargets();
        springScaleTarget = 1.16f;
        View item = itemViews.get(dragIndex);
        item.setTranslationZ(dp(8));
        item.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS,
            HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING
                | HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
        setDisallowIntercept(true);
        QuantaLog.i("PinnedReactionsPreview",
            "[pinned-reactions] menu drag started channel="
            + reorderChannel + " from=" + dragIndex
            + " count=" + reactionCount + " order=" + currentOrder);
        scheduleSpringFrame();
    }

    private void beginSettle(boolean cancelled, float velocity) {
        if (!dragging || dragIndex < 0) {
            return;
        }
        dragging = false;
        settling = true;
        settleCancelled = cancelled;
        touchDown = false;
        activePointerId = -1;
        com.quanta.core.QuantaClient.removeViewCallbacks(this, longPressRunnable);
        commitSent = false;
        if (cancelled) {
            targetIndex = dragIndex;
            updateSiblingTargets();
        } else {
            float step = stepPx();
            float projection = slotFinger() + Math.max(-step * 0.65f,
                Math.min(step * 0.65f, velocity * 0.11f));
            fingerLogical = clampFinger(projection);
            updateTargetIndex(true);
            if (targetIndex != dragIndex) {
                ReorderListener listener = reorderListener == null ? null
                    : reorderListener.get();
                commitSent = listener != null
                    && listener.onPinnedReactionsReorderCommit(
                        reorderChannel, dragIndex, targetIndex,
                        currentOrder);
                if (!commitSent) {
                    settleCancelled = true;
                    targetIndex = dragIndex;
                    updateSiblingTargets();
                    QuantaLog.w("PinnedReactionsPreview",
                        "[pinned-reactions] menu drag reorder failed channel="
                        + reorderChannel + " from=" + dragIndex
                        + " cause=commit rejected");
                }
            }
        }
        springTarget[dragIndex] = logicalToPhysical(
            (targetIndex - dragIndex) * stepPx());
        float physicalVelocity = logicalToPhysical(velocity);
        springVel[dragIndex] = springVel[dragIndex] * 0.65f
            + physicalVelocity * 0.35f;
        springScaleTarget = 1f;
        QuantaLog.i("PinnedReactionsPreview",
            "[pinned-reactions] menu drag settling channel="
            + reorderChannel + " from=" + dragIndex + " to=" + targetIndex
            + " cancelled=" + cancelled + " velocity=" + velocity);
        scheduleSpringFrame();
    }

    private void cancelDrag(String reason, boolean immediate) {
        com.quanta.core.QuantaClient.removeViewCallbacks(this, longPressRunnable);
        if (dragging && !immediate) {
            QuantaLog.i("PinnedReactionsPreview",
                "[pinned-reactions] menu drag cancel requested channel="
                + reorderChannel + " from=" + dragIndex
                + " reason=" + reason);
            beginSettle(true, fingerVelocity);
            return;
        }
        if (dragging || settling || touchDown) {
            QuantaLog.i("PinnedReactionsPreview",
                "[pinned-reactions] menu drag cancelled channel="
                + reorderChannel + " from=" + dragIndex
                + " to=" + targetIndex + " reason=" + reason);
        }
        boolean notifySettled = commitSent && dragIndex >= 0
            && targetIndex >= 0 && dragIndex != targetIndex;
        ReorderListener listener = reorderListener == null ? null
            : reorderListener.get();
        boolean channel = reorderChannel;
        int from = dragIndex;
        int to = targetIndex;
        boolean reordered = !notifySettled
            || reorderItemViews(from, to);
        frameGeneration++;
        frameRunning = false;
        touchDown = false;
        dragging = false;
        settling = false;
        settleCancelled = false;
        commitSent = false;
        activePointerId = -1;
        dragIndex = -1;
        targetIndex = -1;
        resetSprings();
        setDisallowIntercept(false);
        if (notifySettled && listener != null) {
            QuantaLog.i("PinnedReactionsPreview",
                "[pinned-reactions] menu drag settled on cancel channel="
                + channel + " from=" + from + " to=" + to
                + " reason=" + reason);
            listener.onPinnedReactionsReorderSettled(channel, from, to,
                reordered);
        }
        applyPendingBind();
    }

    private void applyPendingBind() {
        if (!pendingBind || dragging || settling) {
            return;
        }
        ReorderListener listener = pendingListener;
        boolean channel = pendingChannel;
        String description = pendingDescription;
        pendingListener = null;
        pendingDescription = null;
        pendingBind = false;
        bindReorderListener(listener, channel, description);
    }

    private void resetSprings() {
        if (springPos == null) {
            return;
        }
        for (int i = 0; i < springPos.length; i++) {
            springPos[i] = 0f;
            springVel[i] = 0f;
            springTarget[i] = 0f;
        }
        springScale = 1f;
        springScaleVel = 0f;
        springScaleTarget = 1f;
        applySprings();
    }

    private void applySprings() {
        for (int i = 0; i < itemViews.size()
                && i < springPos.length; i++) {
            View item = itemViews.get(i);
            item.setTranslationX(springPos[i]);
            if (i == dragIndex && (dragging || settling)) {
                item.setScaleX(springScale);
                item.setScaleY(springScale);
                item.setTranslationY(-dp(2) * (springScale - 1f) / 0.16f);
                item.setTranslationZ(dp(8));
            } else {
                item.setScaleX(1f);
                item.setScaleY(1f);
                item.setTranslationY(0f);
                item.setTranslationZ(0f);
            }
        }
    }

    private void scheduleSpringFrame() {
        if (frameRunning) {
            return;
        }
        frameRunning = true;
        lastFrameTime = 0L;
        final int generation = ++frameGeneration;
        boolean posted = com.quanta.core.QuantaClient.postViewAnimation(this,
            new Runnable() {
                @Override
                public void run() {
                    if (generation == frameGeneration) {
                        runSpringFrame();
                    }
                }
            });
        if (!posted) {
            QuantaLog.w("PinnedReactionsPreview",
                "[pinned-reactions] menu drag frame post failed channel="
                + reorderChannel + " settling=" + settling);
            frameRunning = false;
            frameGeneration++;
            if (settling) {
                finishSettle();
            } else {
                cancelDrag("frame-post-failed", true);
            }
        }
    }

    private void runSpringFrame() {
        if (!frameRunning) {
            return;
        }
        long now = System.nanoTime();
        float dt = lastFrameTime == 0L ? 1f / 60f
            : (now - lastFrameTime) / 1000000000f;
        lastFrameTime = now;
        if (!SharedConfig.animationsEnabled()) {
            for (int i = 0; i < reactionCount; i++) {
                springPos[i] = springTarget[i];
                springVel[i] = 0f;
            }
            springScale = springScaleTarget;
            springScaleVel = 0f;
            applySprings();
            frameRunning = false;
            frameGeneration++;
            if (settling) {
                finishSettle();
            }
            return;
        }
        dt = Math.max(1f / 240f, Math.min(1f / 30f, dt));
        int substeps = Math.max(1, (int) Math.ceil(dt / (1f / 240f)));
        float h = dt / substeps;
        float step = stepPx();
        for (int sub = 0; sub < substeps; sub++) {
            for (int i = 0; i < reactionCount; i++) {
                float stiffness;
                float dampingRatio;
                if (i == dragIndex && dragging) {
                    stiffness = 260f;
                    dampingRatio = 0.82f;
                } else if (i == dragIndex && settling) {
                    stiffness = 245f;
                    dampingRatio = targetIndex == 0
                        || targetIndex == reactionCount - 1 ? 1f : 0.78f;
                } else {
                    stiffness = 215f;
                    dampingRatio = 0.88f;
                }
                float accel = stiffness * (springTarget[i] - springPos[i])
                    - 2f * dampingRatio * (float) Math.sqrt(stiffness)
                    * springVel[i];
                springVel[i] += accel * h;
                springPos[i] += springVel[i] * h;
                float logical = physicalToLogical(springPos[i]);
                float min = -i * step;
                float max = (reactionCount - 1 - i) * step;
                if (i == dragIndex && dragging) {
                    min -= dp(8);
                    max += dp(8);
                }
                if (logical < min || logical > max) {
                    logical = Math.max(min, Math.min(max, logical));
                    springPos[i] = logicalToPhysical(logical);
                    if ((logical == min && physicalToLogical(springVel[i]) < 0f)
                            || (logical == max
                            && physicalToLogical(springVel[i]) > 0f)) {
                        springVel[i] = 0f;
                    }
                }
            }
            float scaleAccel = 220f * (springScaleTarget - springScale)
                - 2f * 0.8f * (float) Math.sqrt(220f) * springScaleVel;
            springScaleVel += scaleAccel * h;
            springScale += springScaleVel * h;
            springScale = Math.max(0.98f, Math.min(1.2f, springScale));
        }
        applySprings();
        boolean active = Math.abs(springScale - springScaleTarget) > 0.001f
            || Math.abs(springScaleVel) > 0.02f;
        for (int i = 0; i < reactionCount; i++) {
            if (Math.abs(springTarget[i] - springPos[i]) > 0.1f
                    || Math.abs(springVel[i]) > 2f) {
                active = true;
                break;
            }
        }
        if (active && (dragging || settling)) {
            final int generation = frameGeneration;
            boolean posted = com.quanta.core.QuantaClient.postViewAnimation(this,
                new Runnable() {
                    @Override
                    public void run() {
                        if (generation == frameGeneration) {
                            runSpringFrame();
                        }
                    }
                });
            if (!posted) {
                QuantaLog.w("PinnedReactionsPreview",
                    "[pinned-reactions] menu drag frame repost failed"
                    + " channel=" + reorderChannel
                    + " settling=" + settling);
                frameRunning = false;
                frameGeneration++;
                if (settling) {
                    finishSettle();
                } else {
                    cancelDrag("frame-repost-failed", true);
                }
            }
            return;
        }
        frameRunning = false;
        frameGeneration++;
        if (settling) {
            finishSettle();
        }
    }

    private void finishSettle() {
        int from = dragIndex;
        int to = targetIndex;
        boolean cancelled = settleCancelled;
        boolean committed = commitSent;
        boolean reordered = !committed || from == to
            || reorderItemViews(from, to);
        settling = false;
        settleCancelled = false;
        dragIndex = -1;
        targetIndex = -1;
        resetSprings();
        setDisallowIntercept(false);
        ReorderListener listener = reorderListener == null ? null
            : reorderListener.get();
        commitSent = false;
        QuantaLog.i("PinnedReactionsPreview",
            "[pinned-reactions] menu drag "
            + (cancelled ? "cancelled" : from == to ? "unchanged"
                : "settled")
            + " channel=" + reorderChannel + " from=" + from
            + " to=" + to + " committed=" + committed);
        if (listener != null && from >= 0 && to >= 0 && from != to) {
            listener.onPinnedReactionsReorderSettled(reorderChannel,
                from, to, committed && reordered);
        }
        applyPendingBind();
    }

    private class MenuTouchListener implements View.OnTouchListener {
        private final int index;

        MenuTouchListener(int index) {
            this.index = index;
        }

        @Override
        public boolean onTouch(View view, MotionEvent event) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                if (touchDown || dragging || settling || defaultPreview
                        || reactionCount < 2 || reorderListener == null
                        || reorderListener.get() == null
                        || event.getPointerCount() != 1) {
                    QuantaLog.i("PinnedReactionsPreview",
                        "[pinned-reactions] menu drag rejected channel="
                        + reorderChannel + " index=" + index
                        + " dragging=" + dragging + " settling=" + settling
                        + " pointers=" + event.getPointerCount());
                    return true;
                }
                touchDown = true;
                dragIndex = index;
                targetIndex = index;
                activePointerId = event.getPointerId(0);
                downRawX = event.getRawX();
                downRawY = event.getRawY();
                fingerLogical = 0f;
                lastFingerLogical = 0f;
                fingerVelocity = 0f;
                lastMoveTime = event.getEventTime();
                com.quanta.core.QuantaClient.postViewDelayed(PinnedReactionsPreview.this,
                    longPressRunnable,
                    ViewConfiguration.getLongPressTimeout());
                return true;
            }
            if (!touchDown && !dragging) {
                return false;
            }
            if (action == MotionEvent.ACTION_POINTER_DOWN
                    || action == MotionEvent.ACTION_POINTER_UP) {
                int pointerId = event.getPointerId(event.getActionIndex());
                QuantaLog.i("PinnedReactionsPreview",
                    "[pinned-reactions] menu drag extra pointer channel="
                    + reorderChannel + " active=" + activePointerId
                    + " pointer=" + pointerId + " action=" + action);
                if (action == MotionEvent.ACTION_POINTER_UP
                        && pointerId == activePointerId && dragging) {
                    beginSettle(false, fingerVelocity);
                }
                return true;
            }
            float dx = event.getRawX() - downRawX;
            float dy = event.getRawY() - downRawY;
            float logical = physicalToLogical(dx);
            if (action == MotionEvent.ACTION_MOVE) {
                if (!dragging) {
                    int slop = ViewConfiguration.get(getContext())
                        .getScaledTouchSlop();
                    if (Math.abs(dx) > slop || Math.abs(dy) > slop) {
                        com.quanta.core.QuantaClient.removeViewCallbacks(PinnedReactionsPreview.this, longPressRunnable);
                        touchDown = false;
                        dragIndex = -1;
                        targetIndex = -1;
                        activePointerId = -1;
                        QuantaLog.i("PinnedReactionsPreview",
                            "[pinned-reactions] menu drag cancelled before start"
                            + " channel=" + reorderChannel
                            + " index=" + index);
                        return false;
                    }
                    fingerLogical = logical;
                    return true;
                }
                if (Math.abs(dy) > dp(72)) {
                    QuantaLog.i("PinnedReactionsPreview",
                        "[pinned-reactions] menu drag vertical escape channel="
                        + reorderChannel + " from=" + dragIndex
                        + " dy=" + dy);
                    beginSettle(true, fingerVelocity);
                    return true;
                }
                long now = event.getEventTime();
                float next = clampFinger(logical);
                long elapsed = now - lastMoveTime;
                if (elapsed > 0L) {
                    float instant = (next - lastFingerLogical)
                        * 1000f / elapsed;
                    instant = Math.max(-dp(4000),
                        Math.min(dp(4000), instant));
                    fingerVelocity = fingerVelocity * 0.65f
                        + instant * 0.35f;
                }
                fingerLogical = next;
                lastFingerLogical = next;
                lastMoveTime = now;
                springTarget[dragIndex] = logicalToPhysical(fingerLogical);
                updateTargetIndex(false);
                scheduleSpringFrame();
                return true;
            }
            if (action == MotionEvent.ACTION_UP) {
                com.quanta.core.QuantaClient.removeViewCallbacks(PinnedReactionsPreview.this, longPressRunnable);
                if (!dragging) {
                    touchDown = false;
                    dragIndex = -1;
                    targetIndex = -1;
                    activePointerId = -1;
                    QuantaLog.i("PinnedReactionsPreview",
                        "[pinned-reactions] menu item tapped channel="
                        + reorderChannel + " index=" + index);
                    return true;
                }
                long held = event.getEventTime() - lastMoveTime;
                float velocity = held > 80L
                    ? fingerVelocity * (float) Math.exp(-held / 90f)
                    : fingerVelocity;
                fingerLogical = clampFinger(logical);
                beginSettle(false, velocity);
                return true;
            }
            if (action == MotionEvent.ACTION_CANCEL
                    || action == MotionEvent.ACTION_OUTSIDE) {
                com.quanta.core.QuantaClient.removeViewCallbacks(PinnedReactionsPreview.this, longPressRunnable);
                if (dragging) {
                    beginSettle(true, fingerVelocity);
                } else {
                    touchDown = false;
                    dragIndex = -1;
                    targetIndex = -1;
                    activePointerId = -1;
                    QuantaLog.i("PinnedReactionsPreview",
                        "[pinned-reactions] menu drag cancelled before start"
                        + " channel=" + reorderChannel + " index=" + index
                        + " action=" + action);
                }
                return true;
            }
            return dragging;
        }
    }

    private void scheduleRefresh() {
        if (refreshAttempt >= refreshDelays.length) {
            QuantaLog.i("PinnedReactionsPreview",
                "[pinned-reactions] client reaction bar refresh exhausted order="
                + currentOrder);
            return;
        }
        long delay = refreshDelays[refreshAttempt++];
        QuantaLog.i("PinnedReactionsPreview",
            "[pinned-reactions] client reaction bar refresh scheduled attempt="
            + refreshAttempt + " delayMs=" + delay);
        postDelayed(refreshRunnable, delay);
    }

    private void refreshDefaultPreview() {
        if (!defaultPreview || !isAttachedToWindow()) {
            return;
        }
        JSONArray next = clientDefaultReactions();
        String nextOrder = next.toString();
        if (nextOrder.equals(currentOrder)) {
            QuantaLog.i("PinnedReactionsPreview",
                "[pinned-reactions] client reaction bar refresh unchanged attempt="
                + refreshAttempt + " order=" + currentOrder);
        } else {
            int index = indexOfChild(bar);
            android.view.ViewGroup.LayoutParams params = bar.getLayoutParams();
            params.width = dp(16) + next.length() * dp(36)
                + (next.length() - 1) * dp(2);
            removeView(bar);
            bar = buildBar(getContext(), next);
            addView(bar, index, params);
            QuantaLog.i("PinnedReactionsPreview",
                "[pinned-reactions] client reaction bar refreshed attempt="
                + refreshAttempt + " old=" + currentOrder + " new=" + nextOrder);
            currentOrder = nextOrder;
        }
        scheduleRefresh();
    }

    private PreviewSupport.ReactionBar buildBar(Context context, JSONArray reactions) {
        int count = reactions.length();
        int barWidth = dp(16) + count * dp(36) + (count - 1) * dp(2);
        PreviewSupport.ReactionBar bar = new PreviewSupport.ReactionBar(context, Theme.key_actionBarDefaultSubmenuBackground, barWidth);
        bar.setClipChildren(false);
        bar.setClipToPadding(false);
        bar.items.setClipChildren(false);
        bar.items.setClipToPadding(false);
        itemViews.clear();
        for (int i = 0; i < count; i++) {
            View item;
            JSONObject entry = reactions.optJSONObject(i);
            long documentId = entry == null ? 0 : entry.optLong("document_id");
            if (documentId != 0) {
                BackupImageView image = new BackupImageView(context);
                image.setAnimatedEmojiDrawable(new AnimatedEmojiDrawable(
                    AnimatedEmojiDrawable.CACHE_TYPE_MESSAGES_LARGE,
                    UserConfig.selectedAccount, documentId));
                item = image;
                QuantaLog.i("PinnedReactionsPreview",
                    "[pinned-reactions] preview item=" + i + " documentId=" + documentId);
            } else {
                String emoticon = entry == null ? "?"
                    : entry.optString("emoticon", "?");
                Emoji.preloadEmoji(emoticon);
                android.graphics.drawable.Drawable drawable =
                    Emoji.getEmojiBigDrawable(emoticon);
                if (drawable == null) {
                    drawable = Emoji.getEmojiBigDrawable(
                        emoticon.replace("\uFE0F", ""));
                }
                if (drawable == null) {
                    drawable = Emoji.getEmojiBigDrawable(emoticon + "\uFE0F");
                }
                QuantaLog.i("PinnedReactionsPreview",
                    "[pinned-reactions] preview item=" + i + " emoticon="
                    + emoticon.codePoints().count() + " drawable=" + (drawable != null));
                if (drawable == null) {
                    TextView text = new TextView(context);
                    text.setText(emoticon);
                    text.setTextSize(24);
                    text.setGravity(Gravity.CENTER);
                    item = text;
                } else {
                    ImageView image = new ImageView(context);
                    image.setScaleType(ImageView.ScaleType.CENTER);
                    image.setImageDrawable(drawable);
                    image.setImageAlpha(255);
                    image.clearColorFilter();
                    item = image;
                }
            }
            NotificationCenter.listenEmojiLoading(item);
            item.setAlpha(1.0f);
            if (!defaultPreview && i == highlighted) {
                item.setBackground(Theme.createRoundRectDrawable(dp(18),
                    ColorUtils.setAlphaComponent(Theme.getColor(Theme.key_chat_messagePanelSend), 0x4D)));
            }
            LinearLayout.LayoutParams itemParams = new LinearLayout.LayoutParams(dp(36), dp(48));
            itemParams.setMargins(0, 0, i < count - 1 ? dp(2) : 0, 0);
            itemViews.add(item);
            bar.items.addView(item, itemParams);
        }
        bar.setAlpha(enabled ? 1.0f : 0.4f);
        QuantaLog.i("PinnedReactionsPreview",
            "[pinned-reactions] preview enabled=" + enabled + " barAlpha=" + bar.getAlpha());
        return bar;
    }
}
