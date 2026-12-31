package com.quanta.preview;

import org.telegram.tlgen.*;
import com.quanta.core.QuantaLog;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;


import org.telegram.messenger.R;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RLottieDrawable;

public class ReactionPreview extends WallpaperLayout {

    private final PreviewSupport.ReactionBar bar;
    private final QuantaPreviewCell cell;
    private final View spacer;
    private final PreviewSpring spring;
    private final TLRPC.TL_message message;
    private final TLGen_MessageReactions_messageReactions reactions;
    private final int heightWithReactions;
    private final int heightWithoutReactions;
    private boolean reactionsInCell;
    private static String cachedHeightKey;
    private static int cachedHeightWith;
    private static int cachedHeightWithout;

    public ReactionPreview(Context context, String messageText, boolean hideStarMenu, boolean hideStarCells) {
        super(context);
        String emoji = "\uD83D\uDE42";
        message = PreviewSupport.textMessage(messageText + " " + emoji);
        try {
            TLRPC.TL_messageEntityCustomEmoji entity =
                new TLRPC.TL_messageEntityCustomEmoji();
            entity.offset = messageText.length() + 1;
            entity.length = emoji.length();
            entity.document_id = 5265052906104567197L;
            message.entities.add(entity);
            QuantaLog.i("ReactionPreview",
                "[preview] emoji applied id=5265052906104567197");
        } catch (Throwable t) {
            QuantaLog.w("ReactionPreview", "[preview] emoji failed", t);
        }
        TLRPC.TL_reactionCount reactionCount = new TLRPC.TL_reactionCount();
        reactionCount.reaction = new TLRPC.TL_reactionPaid();
        reactionCount.count = 3;
        reactions = new TLGen_MessageReactions_messageReactions();
        reactions.results.add(reactionCount);
        message.reactions = reactions;

        cell = QuantaPreviewCell.create(context, PreviewSupport.messageObject(message));
        int widthPx = context.getResources().getDisplayMetrics().widthPixels;
        String heightKey = widthPx + "|" + Theme.isCurrentThemeDark() + "|"
            + context.getResources().getConfiguration().fontScale + "|"
            + messageText.hashCode();
        reactionsInCell = !hideStarCells;
        if (heightKey.equals(cachedHeightKey) && cachedHeightWith > 0) {
            heightWithReactions = cachedHeightWith;
            heightWithoutReactions = cachedHeightWithout;
            if (!reactionsInCell) {
                message.reactions = null;
                cell.setMessageObject(PreviewSupport.messageObject(message), null, false, false, false);
            }
            QuantaLog.i("ReactionPreview",
                "[reactions] preview heights cached with=" + heightWithReactions
                    + " without=" + heightWithoutReactions);
        } else {
            int widthSpec = View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY);
            cell.measure(widthSpec, 0);
            heightWithReactions = cell.getMeasuredHeight();
            message.reactions = null;
            cell.setMessageObject(PreviewSupport.messageObject(message), null, false, false, false);
            cell.measure(widthSpec, 0);
            heightWithoutReactions = cell.getMeasuredHeight();
            cachedHeightKey = heightKey;
            cachedHeightWith = heightWithReactions;
            cachedHeightWithout = heightWithoutReactions;
            QuantaLog.i("ReactionPreview", "[reactions] preview heights measured with="
                + heightWithReactions + " without=" + heightWithoutReactions);
            if (reactionsInCell) {
                message.reactions = reactions;
                cell.setMessageObject(PreviewSupport.messageObject(message), null, false, false, false);
            }
        }

        bar = new PreviewSupport.ReactionBar(context, Theme.key_chat_inBubble, dp(48));
        {
            ImageView starView = new ImageView(context) {
                private RLottieDrawable star;
                @Override
                protected void onAttachedToWindow() {
                    super.onAttachedToWindow();
                    if (star == null) {
                        star = new RLottieDrawable(
                            R.raw.star_reaction, dp(30), dp(30));
                        setImageDrawable(star);
                    }
                    star.start();
                }

                @Override
                protected void onDetachedFromWindow() {
                    super.onDetachedFromWindow();
                    if (star != null) star.stop();
                }
            };
            starView.setScaleType(ImageView.ScaleType.CENTER);
            LinearLayout.LayoutParams starParams = new LinearLayout.LayoutParams(dp(30), dp(30));
            starParams.setMargins(dp(1), 0, dp(1), 0);
            bar.items.addView(starView, starParams);
        }
        LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(dp(48), dp(74));
        barParams.leftMargin = dp(59);
        float menu = hideStarMenu ? 0f : 1f;
        spring = new PreviewSpring(this, "[reactions] preview spring",
            new Runnable() {
                @Override
                public void run() {
                    applyProgress();
                }
            },
            new float[]{menu},
            new float[]{240f},
            new float[]{0.82f});
        addView(bar, barParams);
        addView(cell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        spacer = new View(context);
        addView(spacer, new LinearLayout.LayoutParams(LayoutHelper.MATCH_PARENT, 0));
        setClipChildren(true);
        applyProgress();
    }

    public void setState(boolean hideStarMenu, boolean hideStarCells,
            boolean animate) {
        if (hideStarCells == reactionsInCell) {
            reactionsInCell = !hideStarCells;
            message.reactions = reactionsInCell ? reactions : null;
            cell.setMessageObject(PreviewSupport.messageObject(message), null, false, false, false);
            QuantaLog.i("ReactionPreview", "[reactions] preview cells hide=" + hideStarCells);
        }
        spring.setTargets(new float[]{hideStarMenu ? 0f : 1f}, animate,
            "hide_menu=" + hideStarMenu + " hide_cells=" + hideStarCells);
        applyProgress();
    }

    private void applyProgress() {
        float menu = spring.pos(0);
        float menuAlpha = Math.max(0f, Math.min(1f, menu));
        bar.setVisibility(menuAlpha <= 0.001f ? INVISIBLE : VISIBLE);
        bar.setAlpha(menuAlpha);
        float menuScale = 0.85f + 0.15f * menuAlpha;
        bar.setScaleX(menuScale);
        bar.setScaleY(menuScale);
        bar.setTranslationY(dp(6) * (1f - menu));
        LinearLayout.LayoutParams spacerParams =
            (LinearLayout.LayoutParams) spacer.getLayoutParams();
        if (spacerParams != null) {
            int height = reactionsInCell ? 0 : Math.max(0,
                heightWithReactions - heightWithoutReactions);
            if (spacerParams.height != height) {
                spacerParams.height = height;
                spacer.setLayoutParams(spacerParams);
                requestLayout();
            }
        }
        invalidate();
    }

    @Override
    protected void onDetachedFromWindow() {
        spring.cancelDetach();
        super.onDetachedFromWindow();
    }
}
