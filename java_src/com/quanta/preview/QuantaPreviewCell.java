package com.quanta.preview;

import android.content.Context;
import android.graphics.Canvas;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ImageReceiver;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.Cells.ChatMessageCell;

public class QuantaPreviewCell extends ChatMessageCell {
    public QuantaPreviewCell(Context context, int currentAccount) {
        super(context, currentAccount);
    }

    @Override
    protected boolean isUserOnline(TLRPC.User user) {
        return true;
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        ImageReceiver avatar = getAvatarImage();
        if (avatar != null && avatar.getImageHeight() != 0) {
            float h = avatar.getImageHeight();
            avatar.setImageCoords(avatar.getImageX(), getMeasuredHeight() - h - AndroidUtilities.dp(4), avatar.getImageWidth(), h);
            avatar.setRoundRadius((int) (h / 2));
            drawAvatarWithOnlineStatus(canvas, avatar);
        }
        super.dispatchDraw(canvas);
    }
}
