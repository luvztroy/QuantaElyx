package com.quanta.preview;

import android.content.Context;
import android.view.View;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;

public class PreviewFactory {

    private static final View.OnTouchListener SWALLOW_TOUCH = new View.OnTouchListener() {
        @Override
        public boolean onTouch(View v, android.view.MotionEvent event) {
            return true;
        }
    };

    private static void disableTouchRecursive(View v) {        v.setClickable(false);
        v.setFocusable(false);
        v.setFocusableInTouchMode(false);
        v.setOnTouchListener(SWALLOW_TOUCH);
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup vg = (android.view.ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                disableTouchRecursive(vg.getChildAt(i));
            }
        }
    }


    private static Object getFieldValue(Class<?> clazz, Object instance, String fieldName) {
        try {
            Class<?> c = clazz;
            while (c != null) {
                try {
                    java.lang.reflect.Field f = c.getDeclaredField(fieldName);
                    f.setAccessible(true);
                    return f.get(instance);
                } catch (Exception ignored) {
                }
                c = c.getSuperclass();
            }
        } catch (Throwable t) {
        }
        return null;
    }

    private static android.widget.ImageView makePreviewIcon(Context ctx, String drawableName, String colorKeyName) {
        try {
            Class<?> rDrawable = Class.forName("org.telegram.messenger.R$drawable");
            int drawableId = rDrawable.getField(drawableName).getInt(null);
            android.widget.ImageView icon = new android.widget.ImageView(ctx);
            try {
                android.graphics.drawable.Drawable d = ctx.getResources().getDrawable(drawableId).mutate();
                try {
                    Class<?> themeClass = Class.forName("org.telegram.ui.ActionBar.Theme");
                    int colorKey = themeClass.getField(colorKeyName).getInt(null);
                    int color = (Integer) themeClass.getMethod("getColor", int.class).invoke(null, colorKey);
                    d.setColorFilter(new android.graphics.PorterDuffColorFilter(color, android.graphics.PorterDuff.Mode.MULTIPLY));
                } catch (Throwable t) {
                }
                icon.setImageDrawable(d);
            } catch (Throwable t) {
                icon.setImageResource(drawableId);
            }
            icon.setScaleType(android.widget.ImageView.ScaleType.CENTER);
            icon.setClickable(false);
            icon.setFocusable(false);
            return icon;
        } catch (Throwable t) {
            return null;
        }
    }

    private static void setupPreviewButtons(Context ctx, Object enterView, Class<?> enterViewClass, boolean hideBotButton, boolean showScheduleButton) {
        try {
            Object attachLayout = getFieldValue(enterViewClass, enterView, "attachLayout");
            if (!(attachLayout instanceof android.widget.LinearLayout)) {
                return;
            }
            android.widget.LinearLayout row = (android.widget.LinearLayout) attachLayout;
            int size = (int) (48 * ctx.getResources().getDisplayMetrics().density + 0.5f);

            Object realAttach = getFieldValue(enterViewClass, enterView, "attachButton");
            Object realBot = getFieldValue(enterViewClass, enterView, "botButton");
            Object container = getFieldValue(enterViewClass, enterView, "messageEditTextContainer");
            if (realAttach instanceof View && container instanceof android.view.ViewGroup) {
                ((android.view.ViewGroup) container).removeView((View) realAttach);
            }
            if (realBot instanceof View) {
                row.removeView((View) realBot);
            }
            android.view.ViewGroup.LayoutParams rowLp = row.getLayoutParams();
            if (rowLp instanceof android.widget.FrameLayout.LayoutParams) {
                ((android.widget.FrameLayout.LayoutParams) rowLp).rightMargin = 0;
                row.setLayoutParams(rowLp);
            }

            android.widget.ImageView scheduleIcon = makePreviewIcon(ctx, "msg_calendar2", "key_glass_defaultIcon");
            if (scheduleIcon != null) {
                scheduleIcon.setVisibility(showScheduleButton ? View.VISIBLE : View.GONE);
                row.addView(scheduleIcon, new android.widget.LinearLayout.LayoutParams(size, size));
            }

            android.widget.ImageView botIcon = makePreviewIcon(ctx, "input_bot2", "key_glass_defaultIcon");
            if (botIcon != null) {
                botIcon.setVisibility(hideBotButton ? View.GONE : View.VISIBLE);
                row.addView(botIcon, new android.widget.LinearLayout.LayoutParams(size, size));
            }

            Object sendContainer = getFieldValue(enterViewClass, enterView, "sendButtonContainer");
            if (sendContainer instanceof android.view.ViewGroup) {
                android.view.ViewGroup sendParent = (android.view.ViewGroup) sendContainer;
                Object audioContainer = getFieldValue(enterViewClass, enterView, "audioVideoButtonContainer");
                if (audioContainer instanceof View) {
                    sendParent.removeView((View) audioContainer);
                }
                android.widget.ImageView sendIcon = makePreviewIcon(ctx, "send_extera_24", "key_chat_messagePanelVoicePressed");
                if (sendIcon != null) {
                    try {
                        Class<?> themeClass = Class.forName("org.telegram.ui.ActionBar.Theme");
                        int colorKey = themeClass.getField("key_chat_messagePanelSend").getInt(null);
                        int circleColor = (Integer) themeClass.getMethod("getColor", int.class).invoke(null, colorKey);
                        android.graphics.drawable.GradientDrawable circle = new android.graphics.drawable.GradientDrawable();
                        circle.setShape(android.graphics.drawable.GradientDrawable.OVAL);
                        circle.setColor(circleColor);
                        float density = ctx.getResources().getDisplayMetrics().density;
                        int padding = (int) (6 * density + 0.5f);
                        int circleSize = (int) (40 * density + 0.5f);
                        android.widget.FrameLayout wrapper = new android.widget.FrameLayout(ctx);
                        android.widget.FrameLayout.LayoutParams iconLp = new android.widget.FrameLayout.LayoutParams(circleSize, circleSize);
                        iconLp.gravity = android.view.Gravity.CENTER;
                        wrapper.addView(sendIcon, iconLp);
                        sendIcon.setPadding(padding, padding, padding, padding);
                        sendIcon.setBackground(circle);
                        wrapper.setClickable(false);
                        wrapper.setFocusable(false);
                        android.widget.FrameLayout.LayoutParams slp = new android.widget.FrameLayout.LayoutParams(size, size);
                        slp.gravity = android.view.Gravity.BOTTOM | android.view.Gravity.RIGHT;
                        sendParent.addView(wrapper, slp);
                    } catch (Throwable t) {
                        android.widget.FrameLayout.LayoutParams slp = new android.widget.FrameLayout.LayoutParams(size, size);
                        slp.gravity = android.view.Gravity.BOTTOM | android.view.Gravity.RIGHT;
                        sendParent.addView(sendIcon, slp);
                    }
                }
            }
        } catch (Throwable t) {
        }
    }

    private static int getSelectedAccount() {
        try {
            Class<?> userConfigClass = Class.forName("org.telegram.messenger.UserConfig");
            return userConfigClass.getField("selectedAccount").getInt(null);
        } catch (Throwable t) {
            return 0;
        }
    }

    private static long getClientUserId(int currentAccount) {
        try {
            Class<?> userConfigClass = Class.forName("org.telegram.messenger.UserConfig");
            Object userConfig = userConfigClass.getMethod("getInstance", int.class).invoke(null, currentAccount);
            return (Long) userConfigClass.getMethod("getClientUserId").invoke(userConfig);
        } catch (Throwable t) {
            return 1L;
        }
    }

    public static Object createItem(Context ctx, String className, boolean arg1, boolean arg2, boolean hasArg2) {
        try {
            Class<?> cls = Class.forName("com.quanta.preview." + className);
            Object view = null;
            try {
                Constructor<?> ctor = cls.getConstructor(Context.class, boolean.class, boolean.class);
                view = ctor.newInstance(ctx, arg1, arg2);
            } catch (NoSuchMethodException e1) {
                try {
                    Constructor<?> ctor = cls.getConstructor(Context.class, boolean.class);
                    view = ctor.newInstance(ctx, arg1);
                } catch (NoSuchMethodException e2) {
                    Constructor<?> ctor = cls.getConstructor(Context.class);
                    view = ctor.newInstance(ctx);
                }
            }
            if (view == null || !(view instanceof View)) {
                return null;
            }
            return wrapInUItem(className, (View) view);
        } catch (Throwable t) {
            return null;
        }
    }

    private static void applyBubbleColor(Object cell, Class<?> cellClass) {
        try {
            Class<?> themeClass = Class.forName("org.telegram.ui.ActionBar.Theme");
            int colorKey = themeClass.getField("key_chat_inBubble").getInt(null);
            int bubbleColor = (Integer) themeClass.getMethod("getColor", int.class).invoke(null, colorKey);
            java.lang.reflect.Field bgField = cellClass.getField("currentBackgroundDrawable");
            Object bgDrawable = bgField.get(cell);
            if (bgDrawable != null) {
                java.lang.reflect.Field overrideField = bgDrawable.getClass().getField("overrideColor");
                overrideField.set(bgDrawable, Integer.valueOf(bubbleColor));
            }
            ((android.view.View) cell).invalidate();
        } catch (Throwable t) {
        }
    }

    private static void setChatBackground(android.widget.LinearLayout container, Context ctx) {
        try {
            Class<?> themeClass = Class.forName("org.telegram.ui.ActionBar.Theme");
            int bgColor;
            try {
                boolean isMonet = (Boolean) themeClass.getMethod("isCurrentThemeMonet").invoke(null);
                if (isMonet) {
                    int colorKey = themeClass.getField("key_windowBackgroundGray").getInt(null);
                    int gray = (Integer) themeClass.getMethod("getColor", int.class).invoke(null, colorKey);
                    bgColor = (gray & 0x00FFFFFF) | (150 << 24);
                } else {
                    int colorKey = themeClass.getField("key_chat_wallpaper").getInt(null);
                    bgColor = (Integer) themeClass.getMethod("getColor", int.class).invoke(null, colorKey);
                }
            } catch (Throwable t) {
                int colorKey = themeClass.getField("key_chat_wallpaper").getInt(null);
                bgColor = (Integer) themeClass.getMethod("getColor", int.class).invoke(null, colorKey);
            }
            float r = 14 * ctx.getResources().getDisplayMetrics().density;
            android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
            bg.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
            bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
            bg.setColor(bgColor);
            container.setBackground(bg);
        } catch (Throwable t) {
        }
    }

    private static void setupPreviewCell(Object cell, Class<?> cellClass) {
        try {
            cellClass.getField("isChat").setBoolean(cell, false);
        } catch (Throwable t) {
        }
        try {
            cellClass.getField("hideViews").setBoolean(cell, true);
        } catch (Throwable t) {
        }
        try {
            cellClass.getMethod("setFullyDraw", boolean.class).invoke(cell, true);
        } catch (Throwable t) {
        }
    }

    private static android.graphics.drawable.Drawable makeStarDrawable(int sizePx) {
        try {
            Class<?> lottieClass = Class.forName("org.telegram.ui.Components.RLottieDrawable");
            Class<?> rRaw = Class.forName("org.telegram.messenger.R$raw");
            int rawId = rRaw.getField("star_reaction").getInt(null);
            java.lang.reflect.Constructor<?> ctor = lottieClass.getConstructor(int.class, int.class, int.class);
            Object d = ctor.newInstance(rawId, sizePx, sizePx);
            return (android.graphics.drawable.Drawable) d;
        } catch (Throwable t) {
            return null;
        }
    }

    private static android.view.View makeReactionTailView(Context ctx, final int barW, final int barH, final int barColor, final float density) {
        final float bigR = 8 * density;
        final float smallR = 4 * density;
        final float bigCx = barW - 36 * density;
        final float bigCy = barH;
        final float smallCx = barW - 28 * density;
        final float smallCy = barH + 15 * density;
        final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        paint.setColor(barColor);
        paint.setStyle(android.graphics.Paint.Style.FILL);
        android.view.View tail = new android.view.View(ctx) {
            @Override
            protected void onDraw(android.graphics.Canvas canvas) {
                super.onDraw(canvas);
                canvas.drawCircle(bigCx, bigCy, bigR, paint);
                canvas.drawCircle(smallCx, smallCy, smallR, paint);
            }
        };
        tail.setWillNotDraw(false);
        return tail;
    }

    private static android.widget.ImageView makeReactionImageView(Context ctx, android.graphics.drawable.Drawable d, int sizePx, int marginPx) {
        android.widget.ImageView iv = new android.widget.ImageView(ctx);
        iv.setImageDrawable(d);
        iv.setScaleType(android.widget.ImageView.ScaleType.CENTER);
        iv.setClickable(false);
        iv.setFocusable(false);
        android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(0, sizePx, 1f);
        lp.setMargins(marginPx, 0, marginPx, 0);
        lp.gravity = android.view.Gravity.CENTER_VERTICAL;
        iv.setLayoutParams(lp);
        if (d instanceof android.graphics.drawable.Animatable) {
            try {
                ((android.graphics.drawable.Animatable) d).start();
            } catch (Throwable t) {
            }
        }
        return iv;
    }

    public static Object createReactionPreviewItem(Context ctx, String messageText, boolean hideStarMenu, boolean hideStarCells) {
        try {
            int currentAccount = getSelectedAccount();

            Class<?> tlMessageClass = Class.forName("org.telegram.tgnet.TLRPC$TL_message");
            Object tlMessage = tlMessageClass.newInstance();
            int date = (int) (System.currentTimeMillis() / 1000) - 3600;
            tlMessageClass.getField("date").setInt(tlMessage, date + 60);
            tlMessageClass.getField("dialog_id").setLong(tlMessage, 1L);
            tlMessageClass.getField("flags").setInt(tlMessage, 259 | 0x400 | 0x8000);
            tlMessageClass.getField("id").setInt(tlMessage, 1);
            tlMessageClass.getField("out").setBoolean(tlMessage, false);
            tlMessageClass.getField("message").set(tlMessage, messageText != null && !messageText.isEmpty() ? messageText : "Some things are better left unexplained!");
            try {
                tlMessageClass.getField("forwards").setInt(tlMessage, 67);
                tlMessageClass.getField("edit_date").setInt(tlMessage, date + 120);
            } catch (Throwable t) {
            }

            Class<?> tlPeerUserClass = Class.forName("org.telegram.tgnet.TLRPC$TL_peerUser");
            Object fromId = tlPeerUserClass.newInstance();
            long clientUserId = getClientUserId(currentAccount);
            tlPeerUserClass.getField("user_id").setLong(fromId, clientUserId);
            tlMessageClass.getField("from_id").set(tlMessage, fromId);
            Object peerId = tlPeerUserClass.newInstance();
            tlPeerUserClass.getField("user_id").setLong(peerId, 0L);
            tlMessageClass.getField("peer_id").set(tlMessage, peerId);

            Class<?> tlMediaEmptyClass = Class.forName("org.telegram.tgnet.TLRPC$TL_messageMediaEmpty");
            Object mediaEmpty = tlMediaEmptyClass.newInstance();
            tlMessageClass.getField("media").set(tlMessage, mediaEmpty);

            if (!hideStarCells) {
                try {
                    Class<?> tlReactionsClass = Class.forName("org.telegram.tgnet.TLRPC$TL_messageReactions");
                    Object reactions = tlReactionsClass.newInstance();
                    Class<?> tlReactionCountClass = Class.forName("org.telegram.tgnet.TLRPC$TL_reactionCount");
                    Class<?> tlReactionPaidClass = Class.forName("org.telegram.tgnet.TLRPC$TL_reactionPaid");
                    Object starReaction = tlReactionPaidClass.newInstance();
                    Object reactionCount = tlReactionCountClass.newInstance();
                    tlReactionCountClass.getField("reaction").set(reactionCount, starReaction);
                    tlReactionCountClass.getField("count").setInt(reactionCount, 3);
                    java.util.ArrayList<Object> results = new java.util.ArrayList<>();
                    results.add(reactionCount);
                    tlReactionsClass.getField("results").set(reactions, results);
                    tlMessageClass.getField("reactions").set(tlMessage, reactions);
                } catch (Throwable t) {
                }
            }

            Class<?> messageObjectClass = Class.forName("org.telegram.messenger.MessageObject");
            java.lang.reflect.Constructor<?> moCtor = messageObjectClass.getConstructor(
                int.class, tlMessageClass.getSuperclass(), boolean.class, boolean.class);
            Object messageObject = moCtor.newInstance(currentAccount, tlMessage, true, false);
            try {
                messageObjectClass.getField("forceAvatar").setBoolean(messageObject, true);
                messageObjectClass.getField("viewsReloaded").setBoolean(messageObject, true);
                messageObjectClass.getField("eventId").setLong(messageObject, 1L);
                java.lang.reflect.Method resetLayout = messageObjectClass.getMethod("resetLayout");
                resetLayout.invoke(messageObject);
            } catch (Throwable t) {
            }

            Class<?> cellClass = Class.forName("org.telegram.ui.Cells.ChatMessageCell");
            Object cell = new QuantaPreviewCell(ctx, currentAccount);
            View view = (View) cell;
            setupPreviewCell(cell, cellClass);

            Class<?> groupedMessagesClass = Class.forName("org.telegram.messenger.MessageObject$GroupedMessages");
            java.lang.reflect.Method setMessageObject = cellClass.getMethod("setMessageObject",
                messageObjectClass, groupedMessagesClass,
                boolean.class, boolean.class, boolean.class);
            try {
                setMessageObject.invoke(cell, messageObject, null, false, false, false);
            } catch (Throwable t) {
            }
            applyBubbleColor(cell, cellClass);

            android.widget.LinearLayout container = new android.widget.LinearLayout(ctx);
            container.setOrientation(android.widget.LinearLayout.VERTICAL);
            int pad = (int) (11 * ctx.getResources().getDisplayMetrics().density);
            container.setPadding(0, pad, 0, pad);
            setChatBackground(container, ctx);

            float density = ctx.getResources().getDisplayMetrics().density;
            int barH = (int) (52 * density);
            int itemSize = (int) (30 * density);
            int itemMargin = (int) (1 * density);
            int hPad = (int) (8 * density);
            int barW = hPad * 2 + itemSize + itemMargin * 2;
            android.widget.LinearLayout bar = new android.widget.LinearLayout(ctx);
            bar.setOrientation(android.widget.LinearLayout.HORIZONTAL);
            bar.setGravity(android.view.Gravity.CENTER_VERTICAL);
            android.graphics.drawable.GradientDrawable barBg = new android.graphics.drawable.GradientDrawable();
            barBg.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
            barBg.setCornerRadius(barH / 2f);
            int barColor = 0xFF1E1E20;
            try {
                Class<?> themeClass = Class.forName("org.telegram.ui.ActionBar.Theme");
                int colorKey = themeClass.getField("key_chat_inBubble").getInt(null);
                barColor = (Integer) themeClass.getMethod("getColor", int.class).invoke(null, colorKey);
            } catch (Throwable t) {
            }
            barBg.setColor(barColor);
            bar.setBackground(barBg);
            bar.setPadding(hPad, 0, hPad, 0);
            if (!hideStarMenu) {
                android.graphics.drawable.Drawable star = makeStarDrawable(itemSize);
                if (star != null) {
                    bar.addView(makeReactionImageView(ctx, star, itemSize, itemMargin));
                }
            }
            if (!hideStarMenu) {
                int tailH = (int) (22 * density);
                android.widget.FrameLayout barWrap = new android.widget.FrameLayout(ctx);
                barWrap.addView(bar, new android.widget.FrameLayout.LayoutParams(barW, barH, android.view.Gravity.START | android.view.Gravity.TOP));
                barWrap.addView(makeReactionTailView(ctx, barW, barH, barColor, density), new android.widget.FrameLayout.LayoutParams(barW, barH + tailH, android.view.Gravity.START | android.view.Gravity.TOP));
                android.widget.LinearLayout.LayoutParams barLp = new android.widget.LinearLayout.LayoutParams(barW, barH + tailH);
                barLp.gravity = android.view.Gravity.START;
                barLp.leftMargin = (int) ((11 + 48) * density);
                container.addView(barWrap, barLp);
            }
            View cellView = view;
            disableTouchRecursive(view);
            disableTouchRecursive(container);
            container.addView(cellView, new android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT));

            return wrapInUItem("ReactionPreview", container);
        } catch (Throwable t) {
            android.util.Log.e("PreviewFactory", "createReactionPreviewItem failed", t);
            return null;
        }
    }

    public static Object createAudioPreviewItem(Context ctx, boolean adaptiveEnabled) {
        try {
            int currentAccount = getSelectedAccount();

            Class<?> tlMessageClass = Class.forName("org.telegram.tgnet.TLRPC$TL_message");
            Object tlMessage = tlMessageClass.newInstance();
            int date = (int) (System.currentTimeMillis() / 1000) - 3600;
            tlMessageClass.getField("date").setInt(tlMessage, date + 60);
            tlMessageClass.getField("dialog_id").setLong(tlMessage, 1L);
            tlMessageClass.getField("flags").setInt(tlMessage, 257);
            tlMessageClass.getField("id").setInt(tlMessage, 1);
            tlMessageClass.getField("out").setBoolean(tlMessage, false);

            Class<?> tlPeerUserClass = Class.forName("org.telegram.tgnet.TLRPC$TL_peerUser");
            Object fromId = tlPeerUserClass.newInstance();
            long clientUserId2 = getClientUserId(currentAccount);
            tlPeerUserClass.getField("user_id").setLong(fromId, clientUserId2);
            tlMessageClass.getField("from_id").set(tlMessage, fromId);
            Class<?> tlPeerChatClass = Class.forName("org.telegram.tgnet.TLRPC$TL_peerChat");
            Object peerId = tlPeerChatClass.newInstance();
            tlPeerChatClass.getField("chat_id").setLong(peerId, 1L);
            tlMessageClass.getField("peer_id").set(tlMessage, peerId);
            tlMessageClass.getField("dialog_id").setLong(tlMessage, -1L);

            try {
                Class<?> tlChatClass = Class.forName("org.telegram.tgnet.TLRPC$TL_chat");
                Object chat = tlChatClass.newInstance();
                tlChatClass.getField("id").setLong(chat, 1L);
                tlChatClass.getField("title").set(chat, "Test Group");
                Class<?> messagesControllerClass = Class.forName("org.telegram.messenger.MessagesController");
                Object mc = messagesControllerClass.getMethod("getInstance", int.class).invoke(null, currentAccount);
                java.lang.reflect.Method putChat = messagesControllerClass.getMethod("putChat",
                    Class.forName("org.telegram.tgnet.TLRPC$Chat"), boolean.class);
                putChat.invoke(mc, chat, false);
            } catch (Throwable t) {
            }

            Class<?> tlDocAttrAudioClass = Class.forName("org.telegram.tgnet.TLRPC$TL_documentAttributeAudio");
            Object audioAttr = tlDocAttrAudioClass.newInstance();
            tlDocAttrAudioClass.getField("voice").setBoolean(audioAttr, true);
            tlDocAttrAudioClass.getField("duration").setDouble(audioAttr, 125.0);
            byte[] waveform = new byte[100];
            java.util.Random waveformRandom = new java.util.Random(7);
            for (int wi = 0; wi < waveform.length; wi++) {
                waveform[wi] = (byte) waveformRandom.nextInt(256);
            }
            tlDocAttrAudioClass.getField("waveform").set(audioAttr, waveform);
            int audioFlags = tlDocAttrAudioClass.getField("flags").getInt(audioAttr);
            tlDocAttrAudioClass.getField("flags").setInt(audioAttr, audioFlags | 4);

            Class<?> tlDocumentClass = Class.forName("org.telegram.tgnet.TLRPC$TL_document");
            Object document = tlDocumentClass.newInstance();
            tlDocumentClass.getField("mime_type").set(document, "audio/ogg");
            tlDocumentClass.getField("file_reference").set(document, new byte[0]);
            tlDocumentClass.getField("access_hash").setLong(document, 0L);
            tlDocumentClass.getField("date").setInt(document, date);
            java.util.ArrayList<Object> attributes = new java.util.ArrayList<>();
            attributes.add(audioAttr);
            tlDocumentClass.getField("attributes").set(document, attributes);

            Class<?> tlMediaDocClass = Class.forName("org.telegram.tgnet.TLRPC$TL_messageMediaDocument");
            Object mediaDoc = tlMediaDocClass.newInstance();
            tlMediaDocClass.getField("flags").setInt(mediaDoc, 1);
            tlMediaDocClass.getField("document").set(mediaDoc, document);
            tlMessageClass.getField("media").set(tlMessage, mediaDoc);

            Class<?> messageObjectClass = Class.forName("org.telegram.messenger.MessageObject");
            java.lang.reflect.Constructor<?> moCtor = messageObjectClass.getConstructor(
                int.class, tlMessageClass.getSuperclass(), boolean.class, boolean.class);
            Object messageObject = moCtor.newInstance(currentAccount, tlMessage, true, false);
            try {
                messageObjectClass.getField("forceAvatar").setBoolean(messageObject, true);
                messageObjectClass.getField("viewsReloaded").setBoolean(messageObject, true);
                messageObjectClass.getField("eventId").setLong(messageObject, 1L);
                java.lang.reflect.Method resetLayout = messageObjectClass.getMethod("resetLayout");
                resetLayout.invoke(messageObject);
            } catch (Throwable t) {
            }

            Class<?> cellClass = Class.forName("org.telegram.ui.Cells.ChatMessageCell");
            Object cell = new QuantaPreviewCell(ctx, currentAccount);
            View view = (View) cell;
            setupPreviewCell(cell, cellClass);

            Class<?> groupedMessagesClass = Class.forName("org.telegram.messenger.MessageObject$GroupedMessages");
            java.lang.reflect.Method setMessageObject = cellClass.getMethod("setMessageObject",
                messageObjectClass, groupedMessagesClass,
                boolean.class, boolean.class, boolean.class);
            try {
                setMessageObject.invoke(cell, messageObject, null, false, false, false);
            } catch (Throwable t) {
            }
            applyBubbleColor(cell, cellClass);
            disableTouchRecursive(view);

            if (adaptiveEnabled) {
                final View fview = view;
                final Object fcell = cell;
                view.post(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            Class<?> adaptiveClass = Class.forName("com.quanta.audio.QuantaAdaptiveAudio");
                            java.lang.reflect.Method applyMethod = adaptiveClass.getMethod("applyAdaptiveWidth", Object.class);
                            applyMethod.invoke(null, fcell);
                                            fview.invalidate();
                        } catch (Throwable t) {
                            android.util.Log.e("PreviewFactory", "applyAdaptiveWidth failed", t);
                                        }
                    }
                });
            }

            android.widget.LinearLayout container = new android.widget.LinearLayout(ctx);
            container.setOrientation(android.widget.LinearLayout.VERTICAL);
            int pad = (int) (11 * ctx.getResources().getDisplayMetrics().density);
            container.setPadding(0, pad, 0, pad);
            setChatBackground(container, ctx);
            container.addView(view, new android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT));

            return wrapInUItem("AudioPreview", container);
        } catch (Throwable t) {
            android.util.Log.e("PreviewFactory", "createAudioPreviewItem failed", t);
            return null;
        }
    }

    public static Object createInputFieldItem(Context ctx, boolean hideBotButton, boolean showScheduleButton) {
        try {
            android.app.Activity activity = (android.app.Activity) ctx;

            Class<?> sizeNotifierClass = Class.forName("org.telegram.ui.Components.SizeNotifierFrameLayout");
            Object sizeNotifier = sizeNotifierClass.getConstructor(Context.class).newInstance(ctx);

            Class<?> enterViewClass = Class.forName("org.telegram.ui.Components.ChatActivityEnterView");
            Class<?> chatActivityClass = Class.forName("org.telegram.ui.ChatActivity");
            Class<?> resourcesProviderClass = Class.forName("org.telegram.ui.ActionBar.Theme$ResourcesProvider");

            Constructor<?> ctor = enterViewClass.getConstructor(
                android.app.Activity.class, sizeNotifierClass, chatActivityClass,
                boolean.class, resourcesProviderClass);
            Object enterView = ctor.newInstance(activity, sizeNotifier, null, true, null);

            if (!hideBotButton) {
                try {
                    java.lang.reflect.Method setBotsCount = enterViewClass.getMethod(
                        "setBotsCount", int.class, boolean.class, boolean.class, boolean.class);
                    setBotsCount.invoke(enterView, 1, true, false, false);
                        } catch (Throwable t) {
                    android.util.Log.e("PreviewFactory", "setBotsCount failed", t);
                        }
            }

            View view = (View) enterView;
            disableTouchRecursive(view);

            setupPreviewButtons(ctx, enterView, enterViewClass, hideBotButton, showScheduleButton);

            try {
                java.lang.reflect.Field editTextField = enterViewClass.getField("messageEditText");
                Object editText = editTextField.get(enterView);
                if (editText instanceof View) {
                    ((View) editText).setFocusable(false);
                    ((View) editText).setClickable(false);
                }
            } catch (Throwable t) {
            }

            return wrapInUItem("InputFieldPreview", view);
        } catch (Throwable t) {
            return null;
        }
    }

    private static final java.util.Map<String, java.util.List<java.lang.ref.WeakReference<View>>> SHIELDS =
        new java.util.HashMap<>();

    public static void refreshPreview(String className, Object freshItem) {
        try {
            java.util.List<java.lang.ref.WeakReference<View>> refs = SHIELDS.get(className);
            if (refs == null || freshItem == null) {
                return;
            }
            Object freshView = freshItem.getClass().getField("view").get(freshItem);
            if (!(freshView instanceof android.view.ViewGroup)) {
                return;
            }
            android.view.ViewGroup fresh = (android.view.ViewGroup) freshView;
            java.util.List<View> attached = new java.util.ArrayList<>();
            for (java.lang.ref.WeakReference<View> ref : refs) {
                View shield = ref.get();
                if (shield != null && shield.getWindowToken() != null) {
                    attached.add(shield);
                }
            }
            refs.clear();
            for (View shield : attached) {
                refs.add(new java.lang.ref.WeakReference<>(shield));
            }
            for (View shieldView : attached) {
                android.view.ViewGroup shield = (android.view.ViewGroup) shieldView;
                shield.removeAllViews();
                while (fresh.getChildCount() > 0) {
                    View child = fresh.getChildAt(0);
                    fresh.removeView(child);
                    shield.addView(child);
                }
                shield.requestLayout();
                shield.invalidate();
            }
        } catch (Throwable t) {
        }
    }

    private static Object wrapInUItem(String className, View view) {
        try {
            android.widget.LinearLayout shield = new android.widget.LinearLayout(view.getContext()) {
                @Override
                public boolean onInterceptTouchEvent(android.view.MotionEvent ev) {
                    return true;
                }
                @Override
                protected void dispatchSetPressed(boolean pressed) {
                }
            };
            shield.setOrientation(android.widget.LinearLayout.VERTICAL);
            shield.setClickable(false);
            shield.setFocusable(false);
            shield.setFocusableInTouchMode(false);
            disableTouchRecursive(view);
            shield.addView(view, new android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT));
            java.util.List<java.lang.ref.WeakReference<View>> refs = SHIELDS.get(className);
            if (refs == null) {
                refs = new java.util.ArrayList<>();
                SHIELDS.put(className, refs);
            }
            refs.add(new java.lang.ref.WeakReference<View>(shield));
            Class<?> uItemClass = Class.forName("org.telegram.ui.Components.UItem");
            Method asCustom = uItemClass.getMethod("asCustom", int.class, View.class);
            int id = System.identityHashCode(shield) & 0x7FFFFFFF;
            return asCustom.invoke(null, id, shield);
        } catch (Throwable t) {
            return null;
        }
    }
}
