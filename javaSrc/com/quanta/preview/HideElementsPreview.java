package com.quanta.preview;

import com.quanta.core.QuantaLog;

import android.content.Context;


public class HideElementsPreview extends BirthdayPreview {

    public HideElementsPreview(Context context, boolean hideOpenButton,
            boolean hideBirthdayBanner) {
        super(context, hideOpenButton, hideBirthdayBanner);
        QuantaLog.i("QuantaNative", "[chat-list] merged preview hide_open=" + hideOpenButton
            + " hide_birthday=" + hideBirthdayBanner);
    }
}
