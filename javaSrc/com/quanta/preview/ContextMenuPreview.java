package com.quanta.preview;

import com.quanta.chats.QuantaContextMenu;
import com.quanta.core.QuantaLog;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.PorterDuff;
import android.graphics.Color;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.MotionEvent;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;


import java.util.ArrayList;
import org.telegram.messenger.Emoji;
import org.telegram.messenger.NotificationCenter;
import org.telegram.ui.ActionBar.Theme;

public class ContextMenuPreview extends WallpaperLayout {

    private static final String[] REACTIONS = {
        "\uD83D\uDC8B", "\uD83D\uDE48", "\uD83D\uDE01",
        "\uD83D\uDE2D", "\uD83D\uDE18", "\u2764",
        "\uD83D\uDE4A"
    };
    public ContextMenuPreview(Context context, String messageText,
            ArrayList<String> main, ArrayList<String> bar) {
        super(context);
        childTouchEnabled = true;
        setClipChildren(true);
        setClipToPadding(true);
        setPadding(dp(14), dp(14), dp(14), dp(14));
        addView(reactionPill(context), new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, dp(52)));
        View message = QuantaPreviewCell.create(context,
            PreviewSupport.messageObject(
                PreviewSupport.textMessage(messageText)));
        LinearLayout.LayoutParams messageParams = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT);
        messageParams.topMargin = dp(6);
        addView(message, messageParams);
        ArrayList<String> bottomKeys = bar == null
            ? QuantaContextMenu.defaultBar()
            : new ArrayList<String>(bar);
        ArrayList<String> menuKeys = main == null
            ? QuantaContextMenu.defaultMain() : main;
        for (String key : menuKeys) {
            if (bottomKeys.size() >= QuantaContextMenu.BAR_CAP) {
                break;
            }
            if (!bottomKeys.contains(key)
                    && QuantaContextMenu.canBar(key)) {
                bottomKeys.add(key);
            }
        }
        while (bottomKeys.size() > QuantaContextMenu.BAR_CAP) {
            bottomKeys.remove(bottomKeys.size() - 1);
        }
        ScrollView menu = menuCard(context, menuKeys);
        LinearLayout.LayoutParams menuParams = new LinearLayout.LayoutParams(
            dp(252), dp(262));
        menuParams.topMargin = dp(8);
        addView(menu, menuParams);
        LinearLayout actions = bottomBar(context, bottomKeys);
        LinearLayout.LayoutParams actionParams = new LinearLayout.LayoutParams(
            dp(252), dp(56));
        actionParams.topMargin = dp(8);
        addView(actions, actionParams);
        QuantaLog.i("ContextMenuPreview",
            "[context-menu] preview built menu=" + menuKeys
            + " bottom=" + bottomKeys);
    }

    private LinearLayout reactionPill(Context context) {
        LinearLayout pill = new LinearLayout(context);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setPadding(dp(10), 0, dp(8), 0);
        pill.setBackground(roundRect(
            Theme.getColor(Theme.key_actionBarDefaultSubmenuBackground),
            dp(26)));
        for (String emoticon : REACTIONS) {
            Emoji.preloadEmoji(emoticon);
            Drawable drawable = Emoji.getEmojiBigDrawable(emoticon);
            if (drawable == null) {
                drawable = Emoji.getEmojiBigDrawable(
                    emoticon.replace("\uFE0F", ""));
            }
            if (drawable == null) {
                drawable = Emoji.getEmojiBigDrawable(emoticon + "\uFE0F");
            }
            View item;
            if (drawable == null) {
                TextView text = new TextView(context);
                text.setText(emoticon);
                text.setTextSize(24);
                text.setGravity(Gravity.CENTER);
                item = text;
            } else {
                drawable.setAlpha(255);
                drawable.clearColorFilter();
                ImageView image = new ImageView(context);
                image.setScaleType(ImageView.ScaleType.CENTER);
                image.setImageDrawable(drawable);
                image.setImageAlpha(255);
                image.clearColorFilter();
                item = image;
            }
            NotificationCenter.listenEmojiLoading(item);
            pill.addView(item, new LinearLayout.LayoutParams(dp(38), dp(48)));
        }
        FrameLayout expandContainer = new FrameLayout(context);
        int expandBackground = blend(
            Theme.getColor(Theme.key_actionBarDefaultSubmenuItemIcon),
            Theme.getColor(Theme.key_dialogBackground), 0.7f);
        expandContainer.setBackground(roundRect(expandBackground, dp(20)));
        ImageView expand = new ImageView(context);
        int expandIcon = QuantaContextMenu.drawableId(
            "msg_reactions_expand");
        if (expandIcon != 0) {
            expand.setImageResource(expandIcon);
        } else {
            QuantaLog.w("ContextMenuPreview",
                "[context-menu] native expand drawable missing");
        }
        expand.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        expand.setColorFilter(new PorterDuffColorFilter(
            Theme.getColor(Theme.isCurrentThemeDark()
                ? Theme.key_actionBarDefaultSubmenuItemIcon
                : Theme.key_dialogBackground), PorterDuff.Mode.MULTIPLY));
        expand.setBackground(Theme.createSimpleSelectorCircleDrawable(
            dp(28), Color.TRANSPARENT,
            Color.argb(40, Color.red(Theme.getColor(Theme.key_listSelector)),
                Color.green(Theme.getColor(Theme.key_listSelector)),
                Color.blue(Theme.getColor(Theme.key_listSelector)))));
        expand.setPadding(dp(2), dp(2), dp(2), dp(2));
        expand.setContentDescription("Expand");
        expandContainer.addView(expand, new FrameLayout.LayoutParams(
            dp(30), dp(30), Gravity.CENTER));
        LinearLayout.LayoutParams expandParams =
            new LinearLayout.LayoutParams(dp(40), dp(40));
        expandParams.leftMargin = dp(2);
        pill.addView(expandContainer, expandParams);
        return pill;
    }

    private int blend(int foreground, int background, float ratio) {
        float inverse = 1f - ratio;
        return Color.rgb(
            (int) (Color.red(foreground) * inverse
                + Color.red(background) * ratio),
            (int) (Color.green(foreground) * inverse
                + Color.green(background) * ratio),
            (int) (Color.blue(foreground) * inverse
                + Color.blue(background) * ratio));
    }

    private ScrollView menuCard(Context context, ArrayList<String> keys) {
        ScrollView scroll = new ScrollView(context);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setNestedScrollingEnabled(true);
        scroll.setClipChildren(true);
        scroll.setClipToPadding(true);
        scroll.setClipToOutline(true);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setBackground(roundRect(
            Theme.getColor(Theme.key_actionBarDefaultSubmenuBackground),
            dp(18)));
        scroll.setOnTouchListener((view, event) -> {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                QuantaLog.i("ContextMenuPreview",
                    "[context-menu] preview menu touch down y="
                    + scroll.getScrollY());
            }
            if (action == MotionEvent.ACTION_DOWN
                    || action == MotionEvent.ACTION_MOVE) {
                if (view.getParent() != null) {
                    view.getParent().requestDisallowInterceptTouchEvent(true);
                }
            } else if ((action == MotionEvent.ACTION_UP
                    || action == MotionEvent.ACTION_CANCEL)
                    && view.getParent() != null) {
                view.getParent().requestDisallowInterceptTouchEvent(false);
                QuantaLog.i("ContextMenuPreview",
                    "[context-menu] preview menu scroll end y="
                    + scroll.getScrollY());
            }
            return false;
        });
        LinearLayout menu = new LinearLayout(context);
        menu.setOrientation(LinearLayout.VERTICAL);
        menu.setPadding(0, dp(6), 0, dp(6));
        menu.setClipChildren(true);
        menu.setClipToPadding(true);
        for (String key : keys) {
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(18), 0, dp(16), 0);
            ImageView icon = iconView(context, QuantaContextMenu.iconId(key),
                Theme.getColor(Theme.key_actionBarDefaultSubmenuItemIcon),
                PorterDuff.Mode.SRC_IN);
            row.addView(icon, new LinearLayout.LayoutParams(dp(28), dp(28)));
            TextView title = new TextView(context);
            title.setText(QuantaContextMenu.label(key));
            title.setTextSize(16);
            title.setSingleLine(true);
            title.setTextColor(Theme.getColor(
                Theme.key_actionBarDefaultSubmenuItem));
            LinearLayout.LayoutParams titleParams =
                new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            titleParams.leftMargin = dp(18);
            row.addView(title, titleParams);
            menu.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(50)));
        }
        scroll.addView(menu, new ScrollView.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT));
        return scroll;
    }

    private LinearLayout bottomBar(Context context, ArrayList<String> bottomKeys) {
        LinearLayout bar = new LinearLayout(context);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER);
        bar.setBackground(roundRect(
            Theme.getColor(Theme.key_actionBarDefaultSubmenuBackground),
            dp(18)));
        for (String key : bottomKeys) {
            ImageView icon = iconView(context, QuantaContextMenu.iconId(key),
                Theme.getColor(Theme.key_actionBarDefaultSubmenuItemIcon),
                PorterDuff.Mode.MULTIPLY);
            bar.addView(icon, new LinearLayout.LayoutParams(0, dp(32), 1f));
        }
        return bar;
    }

    private ImageView iconView(Context context, int iconId, int color,
            PorterDuff.Mode mode) {
        ImageView icon = new ImageView(context);
        icon.setScaleType(ImageView.ScaleType.CENTER);
        if (iconId != 0) {
            try {
                Drawable drawable = context.getResources()
                    .getDrawable(iconId).mutate();
                drawable.setColorFilter(new PorterDuffColorFilter(
                    color, mode));
                icon.setImageDrawable(drawable);
            } catch (Throwable t) {
                QuantaLog.w("ContextMenuPreview",
                    "[context-menu] preview icon failed id=" + iconId
                    + " cause=" + t);
            }
        }
        return icon;
    }

    private GradientDrawable roundRect(int color, float radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(radius);
        return drawable;
    }
}
