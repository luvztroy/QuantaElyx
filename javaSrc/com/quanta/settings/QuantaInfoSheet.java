package com.quanta.settings;

import com.quanta.core.QuantaLog;
import com.quanta.core.QuantaTelegram;

import android.app.Activity;
import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.widget.NestedScrollView;


import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessageObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RLottieImageView;
import org.telegram.ui.Components.spoilers.SpoilersTextView;
import org.telegram.ui.Stories.recorder.ButtonWithCounterView;

import java.lang.reflect.Field;
import java.util.ArrayList;

public class QuantaInfoSheet {

    public static boolean show(String jsonText, Object descriptionObject,
                               Object entitiesObject) {
        try {
            BaseFragment fragment = QuantaTelegram.SheetUi.lastFragment();
            Activity activity = fragment == null ? null : fragment.getParentActivity();
            if (activity == null) {
                return false;
            }
            JSONObject json = new JSONObject(jsonText);
            String token = json.optString("token", "");
            Context context = activity;
            String button2Text = json.isNull("button2Text") ? null : json.optString("button2Text", null);
            boolean hasButton2 = button2Text != null && json.optBoolean("hasButton2", false);
            int stickerSize = json.optInt("stickerSize", 90);
            int lottieRaw = json.optInt("lottieRaw", 0);

            BottomSheet bottomSheet = new BottomSheet(context, false, fragment.getResourceProvider());
            bottomSheet.setApplyBottomPadding(false);
            bottomSheet.setApplyTopPadding(false);
            bottomSheet.fixNavigationBar(Theme.getColor(Theme.key_windowBackgroundGray));
            bottomSheet.setCanDismissWithSwipe(false);

            int btnHeight = (48 * (hasButton2 ? 2 : 1)) + (hasButton2 ? 10 : 0) + 28;
            FrameLayout mainContainer = new FrameLayout(context);
            LinearLayout linearLayout = new LinearLayout(context);
            linearLayout.setOrientation(LinearLayout.VERTICAL);
            linearLayout.setClickable(true);
            FrameLayout frameLayout = new FrameLayout(context);
            frameLayout.addView(linearLayout);
            NestedScrollView scrollView = new NestedScrollView(context);
            scrollView.addView(frameLayout);
            scrollView.setClipToPadding(false);
            scrollView.setPadding(0, 0, 0, AndroidUtilities.dp(btnHeight));
            scrollView.setFillViewport(false);
            int maxScrollPx = (int) (AndroidUtilities.displaySize.y * 0.9
                - AndroidUtilities.dp(btnHeight));
            scrollView.getViewTreeObserver().addOnGlobalLayoutListener(
                new ViewTreeObserver.OnGlobalLayoutListener() {
                    @Override
                    public void onGlobalLayout() {
                        try {
                            if (scrollView.getHeight() > maxScrollPx) {
                                android.view.ViewGroup.LayoutParams lp = scrollView.getLayoutParams();
                                lp.height = maxScrollPx;
                                scrollView.setLayoutParams(lp);
                            }
                            scrollView.getViewTreeObserver().removeOnGlobalLayoutListener(this);
                        } catch (Throwable t) {
                            com.quanta.core.QuantaLog.e("QuantaInfoSheet", "onGlobalLayout: caught Throwable", t);
                            QuantaTelegram.SheetUi.log("DEBUG",
                                "[bottom_sheet] max height enforce failed: " + t);
                        }
                    }
                });
            mainContainer.addView(scrollView, LayoutHelper.createFrame(-1, -2, Gravity.TOP));

            if (json.optBoolean("showCloseButton", true)) {
                ImageView closeView = new ImageView(context);
                closeView.setBackground(
                    Theme.createSelectorDrawable(Theme.getColor(Theme.key_listSelector)));
                closeView.setColorFilter(Theme.getColor(Theme.key_sheet_other));
                closeView.setImageResource(QuantaTelegram.SheetUi.drawableId("ic_layer_close"));
                closeView.setOnClickListener(v -> bottomSheet.dismiss());
                int pad = AndroidUtilities.dp(8);
                closeView.setPadding(pad, pad, pad, pad);
                frameLayout.addView(closeView, LayoutHelper.createFrame(36, 36,
                    Gravity.TOP | Gravity.END, 6, 8, 8, 0));
            }

            View avatarView;
            BackupImageView backupAvatar = null;
            if (lottieRaw != 0) {
                RLottieImageView lottieView = new RLottieImageView(context);
                int lottieSize = AndroidUtilities.dp(stickerSize);
                lottieView.setAnimation(lottieRaw, lottieSize, lottieSize);
                lottieView.playAnimation();
                avatarView = lottieView;
            } else {
                backupAvatar = new BackupImageView(context);
                backupAvatar.setRoundRadius(
                    AndroidUtilities.dp(json.optBoolean("stickerCircle", true) ? 45 : 0));
                avatarView = backupAvatar;
            }
            linearLayout.addView(avatarView, LayoutHelper.createLinear(stickerSize, stickerSize,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL, 17, 20, 17, 0));
            String stickerPack = json.isNull("stickerPack") ? null : json.optString("stickerPack", null);
            if (stickerPack != null && lottieRaw == 0 && backupAvatar != null) {
                QuantaTelegram.SheetUi.loadStickerAvatar(backupAvatar, stickerPack,
                    json.optInt("stickerIndex", 0), json.optInt("account", 0));
            }

            TextView titleView = QuantaTelegram.SheetUi.text(context, 20,
                Theme.getColor(Theme.key_windowBackgroundWhiteBlackText), true, Gravity.CENTER_HORIZONTAL);
            titleView.setText(json.optString("title", ""));
            linearLayout.addView(titleView, LayoutHelper.createLinear(-1, -2, 0, 40, 20, 40, 0));

            String subtitle = json.isNull("subtitle") ? null : json.optString("subtitle", null);
            if (subtitle != null && subtitle.length() > 0) {
                TextView subView = QuantaTelegram.SheetUi.text(context, 14,
                    Theme.getColor(Theme.key_windowBackgroundWhiteGrayText), false,
                    Gravity.CENTER_HORIZONTAL);
                subView.setText(subtitle);
                linearLayout.addView(subView, LayoutHelper.createLinear(-1, -2, 0, 21,
                    json.optInt("titleSubtitleGap", 15), 21, 8));
            }

            String description = json.isNull("description") ? null : json.optString("description", null);
            if (descriptionObject != null || (description != null && description.length() > 0)) {
                SpoilersTextView descView = new SpoilersTextView(context);
                descView.setGravity((json.optBoolean("descriptionCentered", false)
                    ? Gravity.CENTER_HORIZONTAL : Gravity.LEFT) | Gravity.TOP);
                try {
                    if (descriptionObject instanceof CharSequence) {
                        ArrayList<TLRPC.MessageEntity> entities = entitiesObject instanceof ArrayList
                            ? (ArrayList<TLRPC.MessageEntity>) entitiesObject : null;
                        if (entities != null && entities.size() > 0) {
                            MessageObject.replaceAnimatedEmoji((CharSequence) descriptionObject,
                                entities, descView.getPaint().getFontMetricsInt());
                        }
                        descView.setText((CharSequence) descriptionObject);
                    } else {
                        descView.setText(AndroidUtilities.replaceTags(
                            description.replace("\\n", "\n")));
                    }
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.e("QuantaInfoSheet", "show: caught Throwable", t);
                    descView.setText(descriptionObject != null
                        ? String.valueOf(descriptionObject) : description);
                }
                descView.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
                descView.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 15);
                try {
                    descView.setMovementMethod(new AndroidUtilities.LinkMovementMethodMy());
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.e("QuantaInfoSheet", "show: caught Throwable", t);
                    QuantaTelegram.SheetUi.log("DEBUG", "[bottom_sheet] link movement method failed: " + t);
                }
                descView.setLinkTextColor(Theme.getColor(Theme.key_dialogTextLink));
                linearLayout.addView(descView, LayoutHelper.createLinear(-1, -2,
                    Gravity.LEFT | Gravity.TOP, 23, 15, 23, 20));
            }

            LinearLayout buttonContainer = new LinearLayout(context);
            buttonContainer.setOrientation(LinearLayout.VERTICAL);
            buttonContainer.setClickable(true);
            buttonContainer.setBackgroundColor(Theme.getColor(Theme.key_dialogBackground));
            buttonContainer.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(14),
                AndroidUtilities.dp(14), AndroidUtilities.dp(14));

            TextView downloadButton = new TextView(context);
            downloadButton.setBackground(Theme.createSimpleSelectorRoundRectDrawable(
                AndroidUtilities.dp(24), Theme.getColor(Theme.key_featuredStickers_addButton),
                Theme.getColor(Theme.key_featuredStickers_addButtonPressed)));
            downloadButton.setGravity(Gravity.CENTER);
            downloadButton.setSingleLine(true);
            downloadButton.setText(QuantaTelegram.SheetUi.jsonStr(json, "buttonText", "Download"));
            downloadButton.setTextColor(Theme.getColor(Theme.key_featuredStickers_buttonText));
            downloadButton.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 14);
            downloadButton.setTypeface(AndroidUtilities.bold());
            downloadButton.setOnClickListener(v -> {
                QuantaTelegram.SheetUi.pythonAction(token, "button", "");
                bottomSheet.dismiss();
            });
            buttonContainer.addView(downloadButton,
                LayoutHelper.createLinear(-1, 48, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 0));

            if (hasButton2) {
                ButtonWithCounterView btn2 = new ButtonWithCounterView(
                    context, false, fragment.getResourceProvider());
                btn2.setText(button2Text, false);
                try {
                    btn2.setRoundRadius(24);
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.e("QuantaInfoSheet", "show: caught Throwable", t);
                    QuantaTelegram.SheetUi.log("DEBUG", "[bottom_sheet] button round radius failed: " + t);
                }
                try {
                    btn2.setBackground(Theme.createSimpleSelectorRoundRectDrawable(
                        AndroidUtilities.dp(24), Theme.getColor(Theme.key_buttonNeutral),
                        Theme.getColor(Theme.key_buttonNeutral)));
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.e("QuantaInfoSheet", "show: caught Throwable", t);
                    QuantaTelegram.SheetUi.log("DEBUG", "[bottom_sheet] button background failed: " + t);
                }
                btn2.setOnClickListener(v -> {
                    QuantaTelegram.SheetUi.pythonAction(token, "button2", "");
                    bottomSheet.dismiss();
                });
                buttonContainer.addView(btn2,
                    LayoutHelper.createLinear(-1, 48, Gravity.CENTER_HORIZONTAL, 0, 10, 0, 0));
            }

            mainContainer.addView(buttonContainer, LayoutHelper.createFrame(-1, -2, Gravity.BOTTOM));
            bottomSheet.setCustomView(mainContainer);
            try {
                Field nestedScrollField = bottomSheet.getClass().getDeclaredField("nestedScrollChild");
                nestedScrollField.setAccessible(true);
                nestedScrollField.set(bottomSheet, scrollView);
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaInfoSheet", "show: caught Throwable", t);
                QuantaTelegram.SheetUi.log("DEBUG", "[bottom_sheet] nested scroll field failed: " + t);
            }
            bottomSheet.setOnDismissListener(dialog ->
                QuantaTelegram.SheetUi.pythonAction(token, "dismiss", ""));
            bottomSheet.show();
            bottomSheet.setAllowNestedScroll(true);
            QuantaTelegram.SheetUi.log("DEBUG", "BottomSheet shown: " + json.optString("title", ""));
            return true;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaInfoSheet", "show: caught Throwable", t);
            QuantaTelegram.SheetUi.log("ERROR", "Error showing bottom sheet: " + t);
            return false;
        }
    }
}
