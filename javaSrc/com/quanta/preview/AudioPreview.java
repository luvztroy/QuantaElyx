package com.quanta.preview;

import org.telegram.tlgen.*;
import com.quanta.chats.audio.QuantaAdaptiveAudio;
import com.quanta.core.QuantaClient;
import com.quanta.core.QuantaLog;
import com.quanta.core.QuantaStrings;


import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;


import org.telegram.messenger.MessagesController;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.Components.LayoutHelper;

import java.util.Random;

public class AudioPreview extends WallpaperLayout {

    private final QuantaPreviewCell cell;
    private final PreviewSpring spring;
    private int baseWidth;
    private int adaptiveWidth;
    public static int lastMeasuredHeight;

    public AudioPreview(Context context, boolean adaptiveEnabled) {
        super(context);
        TLGen_Chat_chat chat = new TLGen_Chat_chat();
        chat.id = 1;
        chat.title = QuantaStrings.getString(QuantaStrings.PREVIEW_TEST_GROUP, "Test Group");
        MessagesController.getInstance(UserConfig.selectedAccount).putChat(chat, false);

        TLRPC.TL_message message = PreviewSupport.message("", 257);
        message.peer_id = new TLGen_Peer_peerChat();
        message.peer_id.chat_id = 1;
        message.dialog_id = -1;

        TLRPC.TL_documentAttributeAudio audio = new TLRPC.TL_documentAttributeAudio();
        audio.voice = true;
        audio.duration = 125.0;
        audio.waveform = new byte[100];
        new Random(7).nextBytes(audio.waveform);
        audio.flags |= 4;

        TLRPC.TL_document document = new TLRPC.TL_document();
        document.mime_type = "audio/ogg";
        document.file_reference = new byte[0];
        document.access_hash = 0;
        document.date = message.date - 60;
        document.attributes.add(audio);

        TLRPC.TL_messageMediaDocument media = new TLRPC.TL_messageMediaDocument();
        media.flags = 1;
        media.document = document;
        message.media = media;

        cell = QuantaPreviewCell.create(context, PreviewSupport.messageObject(message));
        float progress = adaptiveEnabled ? 1f : 0f;
        spring = new PreviewSpring(this, "[audio] preview spring",
            new Runnable() {
                @Override
                public void run() {
                    applyWidth();
                }
            },
            new float[]{progress},
            new float[]{180f},
            new float[]{0.8f});
        addView(cell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        QuantaClient.postView(cell, () -> {
            try {
                Object width = PreviewSupport.field(cell, "backgroundWidth");
                baseWidth = width instanceof Number
                    ? ((Number) width).intValue() : 0;
                QuantaAdaptiveAudio.applyAdaptiveWidth(cell);
                width = PreviewSupport.field(cell, "backgroundWidth");
                adaptiveWidth = width instanceof Number
                    ? ((Number) width).intValue() : baseWidth;
                QuantaLog.i("QuantaNative", "[audio] preview widths"
                    + " base=" + baseWidth + " adaptive=" + adaptiveWidth
                    + " progress=" + spring.pos(0));
                applyWidth();
            } catch (Throwable t) {
                QuantaLog.e("AudioPreview", "applyAdaptiveWidth failed", t);
            }
        });
    }

    public void setState(boolean adaptiveEnabled, boolean animate) {
        spring.setTargets(new float[]{adaptiveEnabled ? 1f : 0f}, animate,
            "adaptive=" + adaptiveEnabled);
    }

    private void applyWidth() {
        if (baseWidth <= 0 || adaptiveWidth <= 0) {
            return;
        }
        int width = Math.round(baseWidth
            + (adaptiveWidth - baseWidth) * spring.pos(0));
        PreviewSupport.setField(cell, "backgroundWidth",
            Integer.valueOf(Math.max(dp(120), width)));
        cell.invalidate();
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        super.onMeasure(widthSpec, heightSpec);
        if (getMeasuredHeight() > 0) {
            lastMeasuredHeight = getMeasuredHeight();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        spring.cancelDetach();
        super.onDetachedFromWindow();
    }
}
