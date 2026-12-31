package com.quanta.preview;

import org.telegram.tlgen.*;
import com.quanta.core.QuantaPerf;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Canvas;

import com.exteragram.messenger.ExteraConfig;

import org.telegram.messenger.ImageReceiver;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.Cells.ChatMessageCell;

public class QuantaPreviewCell extends ChatMessageCell {

    private static final java.lang.reflect.Method DRAW_AVATAR = java.util.Arrays.stream(ChatMessageCell.class.getMethods())
        .filter(method -> method.getName().equals("drawAvatarWithOnlineStatus")).findFirst().orElse(null);
    public QuantaPreviewCell(Context context, int currentAccount) {
        super(context, currentAccount);
    }

    public static QuantaPreviewCell create(Context context, MessageObject messageObject) {
        QuantaPreviewCell cell = new QuantaPreviewCell(context, UserConfig.selectedAccount);
        cell.setDelegate(new ChatMessageCell.ChatMessageCellDelegate() {
            @Override
            public boolean canPerformActions() {
                return true;
            }
        });
        cell.isChat = false;
        try {
            ChatMessageCell.class.getField("hideViews").setBoolean(cell, true);
        } catch (Throwable ignored) {
        }
        cell.setFullyDraw(true);
        cell.setMessageObject(messageObject, null, false, false, false);
        return cell;
    }

    @Override
    protected boolean isUserOnline(TLGen_User user) {
        return true;
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        boolean perf = com.quanta.core.QuantaPerf.enabled;
        long perfStart = perf ? System.nanoTime() : 0L;
        try {
            drawCell(canvas);
        } finally {
            if (perf) {
                com.quanta.core.QuantaPerf.record("settingsPreviewDraw",
                    System.nanoTime() - perfStart);
            }
        }
    }

    private void drawCell(Canvas canvas) {
        ImageReceiver avatar = getAvatarImage();
        if (avatar != null && avatar.getImageHeight() != 0) {
            avatar.setImageCoords(avatar.getImageX(), getMeasuredHeight() - avatar.getImageHeight() - dp(4), avatar.getImageWidth(), avatar.getImageHeight());
            avatar.setRoundRadius(ExteraConfig.getAvatarCorners(avatar.getImageHeight(), true));
            try { if (DRAW_AVATAR == null) avatar.draw(canvas); else DRAW_AVATAR.invoke(this, canvas, avatar); } catch (Throwable ignored) { avatar.draw(canvas); }
        }
        super.dispatchDraw(canvas);
    }
}
