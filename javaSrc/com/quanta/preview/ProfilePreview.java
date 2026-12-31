package com.quanta.preview;

import com.quanta.core.QuantaLog;
import com.quanta.core.QuantaStrings;

import android.content.Context;


import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;

public class ProfilePreview extends PreviewSupport.DetailRows {

    public ProfilePreview(Context context, boolean mutualEnabled, boolean unifyEnabled,
            boolean hidePhone) {
        super(context,
            new String[]{
                QuantaStrings.getString(QuantaStrings.MUTUAL_CONTACT, "Mutual contact"),
                unifyEnabled ? "@username" : "t.me/username",
                hidePhone ? QuantaStrings.getString(QuantaStrings.MOBILE_HIDDEN,
                    "Mobile hidden") : "+1 555 010 0000"},
            new String[]{
                QuantaStrings.getString(QuantaStrings.BOTH_SAVED_AS_CONTACTS, "Both saved as contacts"),
                LocaleController.getString(unifyEnabled ? R.string.Username : R.string.InviteLink),
                QuantaStrings.getString(QuantaStrings.PREVIEW_PHONE_MOBILE, "Mobile")},
            new float[]{mutualEnabled ? 1f : 0.35f, 1f, 1f}, true);
        QuantaLog.i("QuantaNative",
            "[profile] preview outline mutual=" + mutualEnabled
                + " unify=" + unifyEnabled + " hide_phone=" + hidePhone);
    }
}
