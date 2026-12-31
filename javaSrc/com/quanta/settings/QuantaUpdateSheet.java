package com.quanta.settings;

import com.quanta.core.QuantaClient;
import com.quanta.core.QuantaLog;
import com.quanta.core.QuantaStrings;
import com.quanta.core.QuantaTelegram;


import android.animation.ObjectAnimator;
import android.animation.TimeAnimator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.GradientDrawable;
import android.text.SpannableString;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.widget.NestedScrollView;

import com.exteragram.messenger.utils.text.LocaleUtils;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.Emoji;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.SharedConfig;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AnimatedEmojiSpan;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RadioButton;
import org.telegram.ui.Components.RadialProgressView;
import org.telegram.ui.Components.spoilers.SpoilersTextView;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Locale;
import java.util.function.Consumer;

public class QuantaUpdateSheet {

    private static final int STATE_CHECKING = 0;
    private static final int STATE_LATEST = 1;
    private static final int STATE_AVAILABLE = 2;
    private static final int STATE_FAILED = 3;

    private static QuantaUpdateSheet activeSheet;
    private static StartupSheet startupSheet;

    private final Activity activity;
    private final JSONObject strings;
    private final int blue;
    private final int buttonTextColor;
    private final int red;
    private final int blackText;
    private BottomSheet sheet;
    private FrameLayout iconWrap;
    private ImageView statusImage;
    private RadialProgressView statusProgress;
    private TextView statusTitle;
    private TextView statusSubtitle;
    private TextView versionText;
    private NestedScrollView notesScroll;
    private TextView notesView;
    private View notesSkeleton;
    private FrameLayout barRoot;
    private View barFill;
    private TextView actionBtn;
    private final ArrayList<RadioButton> branchChecks = new ArrayList<>();
    private final ArrayList<LinearLayout> branchRows = new ArrayList<>();
    private JSONArray branchValues;
    private boolean dismissed;
    private boolean downloading;
    private boolean installed;
    private int state = STATE_CHECKING;
    private int selectedBranch = 0;
    private int barW;
    private View branchHighlight;
    private TimeAnimator branchAnimator;
    private float highlightY;
    private float highlightH;
    private float highlightVy;
    private float highlightVh;
    private float highlightTargetY;
    private float highlightTargetH;
    private boolean highlightPlaced;

    public static void clear() {
        QuantaUpdateSheet sheet = activeSheet;
        activeSheet = null;
        if (sheet != null) {
            try { sheet.sheet.dismiss(); } catch (Throwable ignored) {}
        }
        StartupSheet startup = startupSheet;
        startupSheet = null;
        if (startup != null) {
            try { startup.dismiss(); } catch (Throwable ignored) {}
        }
        com.quanta.core.QuantaLog.i("QuantaUpdateSheet",
            "[memory] update sheets cleared active=" + (sheet != null)
                + " startup=" + (startup != null));
    }

    public static boolean hasActive() {
        return activeSheet != null && !activeSheet.dismissed;
    }

    public static boolean isShowing() {
        return hasActive() && activeSheet.sheet.isShowing();
    }

    public static boolean show(Activity activity, String jsonText) {
        if (activeSheet != null && !activeSheet.dismissed) {
            try {
                if (activeSheet.sheet.isShowing()) {
                    return true;
                }
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaUpdateSheet", "show: caught Throwable", ignored);
            }
            activeSheet = null;
        }
        QuantaUpdateSheet sheet = null;
        try {
            sheet = new QuantaUpdateSheet(activity, new JSONObject(jsonText));
            activeSheet = sheet;
            sheet.sheet.show();
            return true;
        } catch (Throwable t) {
            if (sheet != null && activeSheet == sheet) activeSheet = null;
            com.quanta.core.QuantaLog.e("QuantaUpdateSheet", "show: caught Throwable", t);
            QuantaTelegram.SheetUi.log("ERROR", "[update_sheet] show failed: " + t);
            return false;
        }
    }

    public static void setChecking(String checkedText) {
        if (hasActive()) {
            activeSheet.applyChecking(checkedText);
        }
    }

    public static void applyLatest(String checkedText) {
        if (hasActive()) {
            activeSheet.applyLatestState(checkedText);
        }
    }

    public static void applyAvailable(String jsonText, Object entitiesObject) {
        if (hasActive()) {
            try {
                activeSheet.applyAvailableState(new JSONObject(jsonText), entitiesObject);
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaUpdateSheet", "applyAvailable: caught Throwable", t);
                QuantaTelegram.SheetUi.log("ERROR", "[update_sheet] apply available failed: " + t);
            }
        }
    }

    public static void setFailed() {
        if (hasActive()) {
            activeSheet.applyFailedState();
        }
    }

    public static void branchSelected(int index) {
        if (hasActive()) {
            activeSheet.updateBranch(index);
        }
    }

    public static void downloadProgress(long done, long total) {
        if (hasActive()) {
            activeSheet.setDownloadProgress(done, total);
        }
    }

    public static void downloadFinished(boolean success) {
        if (activeSheet != null) {
            activeSheet.onDownloadFinished(success);
        }
    }

    public static void downloadStartFailed() {
        if (activeSheet != null) {
            activeSheet.downloading = false;
            activeSheet.barRoot.setVisibility(View.GONE);
            activeSheet.applyAvailableState(activeSheet.lastAvailable, activeSheet.lastEntities);
        }
    }

    public static boolean showStartup(Activity activity, String jsonText, Object entitiesObject) {
        StartupSheet sheet = null;
        try {
            sheet = new StartupSheet(activity, new JSONObject(jsonText), entitiesObject);
            startupSheet = sheet;
            sheet.sheet.show();
            return true;
        } catch (Throwable t) {
            if (sheet != null && startupSheet == sheet) startupSheet = null;
            com.quanta.core.QuantaLog.e("QuantaUpdateSheet", "showStartup: caught Throwable", t);
            QuantaTelegram.SheetUi.log("ERROR", "[update_sheet] startup show failed: " + t);
            return false;
        }
    }

    public static void dismissStartup() {
        if (startupSheet != null) {
            startupSheet.dismiss();
        }
    }

    public static void startupInstallFailed() {
        if (startupSheet != null) {
            startupSheet.installing = false;
        }
    }

    private JSONObject lastAvailable;
    private Object lastEntities;

    private String str(String key, String def) {
        return QuantaTelegram.SheetUi.jsonStr(strings, key, def);
    }

    private QuantaUpdateSheet(Activity activity, JSONObject json) {
        this.activity = activity;
        this.strings = json.optJSONObject("strings") == null
            ? new JSONObject() : json.optJSONObject("strings");
        Context ctx = activity;
        blackText = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText);
        int grayText = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText);
        blue = Theme.getColor(Theme.key_featuredStickers_addButton);
        buttonTextColor = Theme.getColor(Theme.key_featuredStickers_buttonText);
        int cardBg = Theme.getColor(Theme.key_windowBackgroundWhite);
        red = Theme.getColor(Theme.key_text_RedRegular);

        sheet = new BottomSheet(ctx, false, null);
        sheet.setApplyBottomPadding(false);
        sheet.setApplyTopPadding(false);
        sheet.fixNavigationBar(cardBg);

        FrameLayout root = new FrameLayout(ctx);
        GradientDrawable sheetBg = new GradientDrawable();
        float sheetRadius = AndroidUtilities.dp(28);
        sheetBg.setCornerRadii(new float[]{sheetRadius, sheetRadius, sheetRadius, sheetRadius, 0, 0, 0, 0});
        sheetBg.setColor(cardBg);
        root.setBackground(sheetBg);
        NestedScrollView scrollView = new NestedScrollView(ctx);
        root.addView(scrollView, LayoutHelper.createFrame(-1, -1, Gravity.TOP, 0, 0, 0, 0));
        LinearLayout content = new LinearLayout(ctx);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setClickable(true);
        content.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(12),
            AndroidUtilities.dp(20), AndroidUtilities.dp(24));
        scrollView.addView(content, LayoutHelper.createFrame(-1, -2, Gravity.TOP, 0, 0, 0, 0));

        View handle = new View(ctx);
        handle.setBackground(QuantaTelegram.SheetUi.roundBackground(2,
            Theme.getColor(Theme.key_dialogTextGray3)));
        content.addView(handle, LayoutHelper.createLinear(32, 4,
            Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 0, 0, 20));

        TextView title = QuantaTelegram.SheetUi.text(ctx, 24, blackText, true, 0);
        title.setText(str("updateSheetTitle", "Update Branch"));
        title.setSingleLine(true);
        content.addView(title, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 0, 0));

        TextView intro = QuantaTelegram.SheetUi.text(ctx, 15, grayText, false, 0);
        intro.setText(str("updateSheetIntro", "Pick how early you get new builds."));
        content.addView(intro, LayoutHelper.createLinear(-1, -2, 0, 0, 4, 0, 16));

        FrameLayout branchWrap = new FrameLayout(ctx);
        content.addView(branchWrap, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 0, 20));
        branchHighlight = new View(ctx);
        branchHighlight.setBackground(QuantaTelegram.SheetUi.roundBackground(16,
            QuantaTelegram.SheetUi.alpha(blue, 0x14)));
        branchHighlight.setVisibility(View.INVISIBLE);
        branchWrap.addView(branchHighlight, LayoutHelper.createFrame(-1, 64, Gravity.TOP));
        LinearLayout branchList = new LinearLayout(ctx);
        branchList.setOrientation(LinearLayout.VERTICAL);
        branchWrap.addView(branchList, LayoutHelper.createFrame(-1, -2, Gravity.TOP));

        JSONArray labels = json.optJSONArray("branchLabels");
        JSONArray tags = json.optJSONArray("branchTags");
        branchValues = json.optJSONArray("branchValues");
        if (labels != null) {
            for (int idx = 0; idx < labels.length(); idx++) {
                LinearLayout row = new LinearLayout(ctx);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setMinimumHeight(AndroidUtilities.dp(64));
                row.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12),
                    AndroidUtilities.dp(14), AndroidUtilities.dp(12));
                branchList.addView(row, LayoutHelper.createLinear(-1, -2, 0, 0, idx == 0 ? 0 : 4, 0, 0));
                branchRows.add(row);

                RadioButton radio = new RadioButton(ctx);
                radio.setSize(AndroidUtilities.dp(22));
                radio.setColor(Theme.getColor(Theme.key_dialogTextGray3),
                    Theme.getColor(Theme.key_radioBackgroundChecked));
                radio.setChecked(false, false);
                row.addView(radio, LayoutHelper.createLinear(22, 22, Gravity.CENTER_VERTICAL, 0, 0, 14, 0));
                branchChecks.add(radio);

                LinearLayout texts = new LinearLayout(ctx);
                texts.setOrientation(LinearLayout.VERTICAL);
                row.addView(texts, LayoutHelper.createLinear(0, -2, 1.0f, Gravity.CENTER_VERTICAL, 0, 0, 0, 0));
                TextView name = QuantaTelegram.SheetUi.text(ctx, 16, blackText, true, 0);
                name.setText(labels.optString(idx, ""));
                texts.addView(name, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 0, 0));
                TextView tag = QuantaTelegram.SheetUi.text(ctx, 14, grayText, false, 0);
                tag.setText(tags == null ? "" : tags.optString(idx, ""));
                texts.addView(tag, LayoutHelper.createLinear(-1, -2, 0, 0, 2, 0, 0));

                if (branchValues != null && branchValues.optInt(idx, 0) == 2) {
                    TextView pill = QuantaTelegram.SheetUi.text(ctx, 12, blue, true, Gravity.CENTER);
                    pill.setText(str("channelDev", "Dev channel"));
                    pill.setSingleLine(true);
                    pill.setPadding(AndroidUtilities.dp(10), AndroidUtilities.dp(4),
                        AndroidUtilities.dp(10), AndroidUtilities.dp(4));
                    pill.setBackground(QuantaTelegram.SheetUi.roundBackground(10,
                        QuantaTelegram.SheetUi.alpha(blue, 0x29)));
                    row.addView(pill, LayoutHelper.createLinear(-2, -2, Gravity.CENTER_VERTICAL, 8, 0, 0, 0));
                }

                int rowIdx = idx;
                row.setOnClickListener(v -> selectBranch(rowIdx));
            }
        }

        LinearLayout statusRow = new LinearLayout(ctx);
        statusRow.setOrientation(LinearLayout.HORIZONTAL);
        statusRow.setGravity(Gravity.CENTER_VERTICAL);
        statusRow.setPadding(AndroidUtilities.dp(2), 0, AndroidUtilities.dp(4), 0);
        content.addView(statusRow, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 0, 16));

        iconWrap = new FrameLayout(ctx);
        iconWrap.setClipChildren(false);
        iconWrap.setClipToPadding(false);
        statusRow.addView(iconWrap, LayoutHelper.createLinear(20, 20, Gravity.CENTER_VERTICAL, 0, 0, 6, 0));
        statusImage = new ImageView(ctx);
        statusImage.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iconWrap.addView(statusImage, LayoutHelper.createFrame(20, 20, Gravity.CENTER));
        try {
            RadialProgressView progress = new RadialProgressView(ctx, null);
            progress.setSize(AndroidUtilities.dp(14));
            progress.setProgressColor(blue);
            iconWrap.addView(progress, LayoutHelper.createFrame(20, 20, Gravity.CENTER));
            statusProgress = progress;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaUpdateSheet", "str: caught Throwable", t);
            QuantaTelegram.SheetUi.log("DEBUG", "[update_sheet] radial progress failed: " + t);
        }

        statusTitle = QuantaTelegram.SheetUi.text(ctx, 14, grayText, false, 0);
        statusTitle.setSingleLine(true);
        statusTitle.setEllipsize(TextUtils.TruncateAt.END);
        statusRow.addView(statusTitle, LayoutHelper.createLinear(0, -2, 1.0f, Gravity.CENTER_VERTICAL, 0, 0, 8, 0));
        versionText = QuantaTelegram.SheetUi.text(ctx, 14, grayText, false, Gravity.END);
        versionText.setText("v" + json.optString("version", ""));
        versionText.setSingleLine(true);
        statusRow.addView(versionText, LayoutHelper.createLinear(-2, -2, Gravity.CENTER_VERTICAL, 0, 0, 0, 0));

        statusSubtitle = QuantaTelegram.SheetUi.text(ctx, 14, grayText, false, 0);
        statusSubtitle.setVisibility(View.GONE);
        content.addView(statusSubtitle, LayoutHelper.createLinear(-1, -2, 0, 4, -12, 4, 16));

        notesScroll = new NestedScrollView(ctx);
        notesScroll.setVerticalScrollBarEnabled(false);
        notesScroll.setVisibility(View.GONE);
        content.addView(notesScroll, LayoutHelper.createLinear(-1, -2, 0, 4, -12, 4, 16));
        notesView = QuantaTelegram.SheetUi.text(ctx, 14, blackText, false, 0);
        notesView.setLineSpacing(AndroidUtilities.dp(2), 1.0f);
        LinearLayout notesWrap = new LinearLayout(ctx);
        notesWrap.setOrientation(LinearLayout.VERTICAL);
        notesScroll.addView(notesWrap, LayoutHelper.createFrame(-1, -2, Gravity.TOP, 0, 0, 0, 0));
        notesSkeleton = changelogSkeleton(ctx);
        notesSkeleton.setVisibility(View.GONE);
        notesWrap.addView(notesSkeleton, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 0, 0));
        notesWrap.addView(notesView, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 0, 0));

        barRoot = new FrameLayout(ctx);
        barRoot.setBackground(QuantaTelegram.SheetUi.roundBackground(3,
            QuantaTelegram.SheetUi.alpha(blue, 0x29)));
        barRoot.setVisibility(View.GONE);
        content.addView(barRoot, LayoutHelper.createLinear(-1, 6, 0, 4, -12, 4, 16));
        barFill = new View(ctx);
        barFill.setBackground(QuantaTelegram.SheetUi.roundBackground(3, blue));
        barRoot.addView(barFill, LayoutHelper.createFrame(0, -1, Gravity.LEFT));

        actionBtn = QuantaTelegram.SheetUi.text(ctx, 16, buttonTextColor, true, Gravity.CENTER);
        actionBtn.setSingleLine(true);
        actionBtn.setEllipsize(TextUtils.TruncateAt.END);
        actionBtn.setPadding(AndroidUtilities.dp(12), 0, AndroidUtilities.dp(12), 0);
        try {
            actionBtn.setForeground(Theme.AdaptiveRipple.rect(blue, (float) AndroidUtilities.dp(26)));
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaUpdateSheet", "str: caught Throwable", ignored);
        }
        actionBtn.setOnClickListener(v -> onAction());
        content.addView(actionBtn, LayoutHelper.createLinear(-1, 52, 0, 0, 0, 0, 0));

        sheet.setCustomView(root);
        sheet.setOnDismissListener(dialog -> onDismissed());
        updateBranch(json.optInt("selectedBranch", 0));
        applyChecking(json.isNull("checkedText") ? null : json.optString("checkedText", null));
    }

    private void setStatusIcon(String drawableName, int iconColor) {
        try {
            int resId = QuantaTelegram.SheetUi.drawableId(drawableName);
            if (resId == 0 && drawableName.endsWith("_solar")) {
                resId = QuantaTelegram.SheetUi.drawableId(
                    drawableName.substring(0, drawableName.length() - 6));
            }
            statusImage.setImageDrawable(activity.getResources().getDrawable(resId));
            statusImage.setColorFilter(new PorterDuffColorFilter(iconColor, PorterDuff.Mode.SRC_IN));
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaUpdateSheet", "setStatusIcon: caught Throwable", t);
            QuantaTelegram.SheetUi.log("DEBUG", "[update_sheet] status icon failed: " + t);
        }
    }

    private void applyChecking(String checkedText) {
        state = STATE_CHECKING;
        if (statusProgress != null) {
            statusProgress.setVisibility(View.VISIBLE);
        }
        statusImage.setVisibility(View.GONE);
        statusTitle.setText(str("checkingUpdates", "Checking for updates\u2026")
            + (checkedText == null || checkedText.length() == 0 ? "" : " \u00b7 " + checkedText));
        statusSubtitle.setVisibility(View.GONE);
        setChangelogSkeleton(notesSkeleton, notesView, false);
        notesScroll.setVisibility(View.GONE);
        barRoot.setVisibility(View.GONE);
        updateAction();
    }

    private void applyLatestState(String checkedText) {
        if (dismissed || downloading) {
            return;
        }
        state = STATE_LATEST;
        if (statusProgress != null) {
            statusProgress.setVisibility(View.GONE);
        }
        statusImage.setVisibility(View.VISIBLE);
        setStatusIcon("checkbig", blue);
        statusTitle.setText(str("latestVersion", "Up to date")
            + (checkedText == null || checkedText.length() == 0 ? "" : " \u00b7 " + checkedText));
        statusSubtitle.setVisibility(View.GONE);
        setChangelogSkeleton(notesSkeleton, notesView, false);
        notesScroll.setVisibility(View.GONE);
        updateAction();
    }

    private void applyAvailableState(JSONObject json, Object entitiesObject) {
        if (dismissed || downloading || json == null) {
            return;
        }
        lastAvailable = json;
        lastEntities = entitiesObject;
        state = STATE_AVAILABLE;
        if (statusProgress != null) {
            statusProgress.setVisibility(View.GONE);
        }
        statusImage.setVisibility(View.VISIBLE);
        setStatusIcon("msg_download_solar", blue);
        String version = json.optString("version", "");
        long build = json.optLong("build", 0);
        statusTitle.setText(String.format(str("updateAvailableVersion", "Version %s is available"), version));
        statusSubtitle.setText("v" + version + " (build " + build + ")");
        statusSubtitle.setVisibility(View.VISIBLE);
        updateAction();
        String rawNotes = json.optString("changelog", "");
        CharSequence notes = buildChangelogSpannable(rawNotes,
            entitiesObject, notesView.getPaint().getFontMetricsInt());
        int generation = ++notesGeneration;
        boolean[] pending = new boolean[1];
        boolean[] terminal = new boolean[1];
        translateChangelog(rawNotes, entitiesObject,
            notesView.getPaint().getFontMetricsInt(), () -> {
                pending[0] = true;
                if (!dismissed && generation == notesGeneration
                        && state == STATE_AVAILABLE) {
                    notesScroll.setVisibility(View.VISIBLE);
                    setChangelogSkeleton(notesSkeleton, notesView, true);
                }
            }, translated -> {
                terminal[0] = true;
                if (!dismissed && generation == notesGeneration
                        && state == STATE_AVAILABLE) {
                    showNotes(translated);
                }
            });
        if (!pending[0] && !terminal[0]) {
            showNotes(notes);
        }
    }

    private int notesGeneration;

    private void showNotes(CharSequence notes) {
        setChangelogSkeleton(notesSkeleton, notesView, false);
        if (notes != null) {
            try {
                notesView.setText(notes, TextView.BufferType.SPANNABLE);
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaUpdateSheet", "applyAvailableState: caught Throwable", t);
                notesView.setText(String.valueOf(notes));
            }
            try {
                notesView.setMovementMethod(new AndroidUtilities.LinkMovementMethodMy());
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaUpdateSheet", "applyAvailableState: caught Throwable", ignored);
            }
            if (notes.length() > 500) {
                try {
                    int dpH = (int) (AndroidUtilities.displaySize.y / AndroidUtilities.density * 0.32);
                    notesScroll.setLayoutParams(LayoutHelper.createLinear(-1, dpH, 0, 4, -12, 4, 16));
                } catch (Throwable ignored) {
                    com.quanta.core.QuantaLog.e("QuantaUpdateSheet", "applyAvailableState: caught Throwable", ignored);
                }
            }
            notesScroll.setVisibility(View.VISIBLE);
            try {
                notesScroll.scrollTo(0, 0);
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaUpdateSheet", "applyAvailableState: caught Throwable", ignored);
            }
        } else {
            notesScroll.setVisibility(View.GONE);
        }
    }

    private void applyFailedState() {
        if (dismissed || downloading) {
            return;
        }
        state = STATE_FAILED;
        if (statusProgress != null) {
            statusProgress.setVisibility(View.GONE);
        }
        statusImage.setVisibility(View.VISIBLE);
        setStatusIcon("msg_warning", red);
        statusTitle.setText(str("updateCheckFailed", "Couldn't check for updates"));
        statusSubtitle.setText(str("updateFailedInfo", "Check your connection and try again"));
        statusSubtitle.setVisibility(View.VISIBLE);
        setChangelogSkeleton(notesSkeleton, notesView, false);
        notesScroll.setVisibility(View.GONE);
        updateAction();
    }

    private void updateAction() {
        actionBtn.setTextColor(buttonTextColor);
        actionBtn.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(26), blue));
        actionBtn.setVisibility(View.VISIBLE);
        if (downloading) {
            actionBtn.setEnabled(false);
            actionBtn.setAlpha(0.5f);
            actionBtn.setText(str("downloadingUpdate", "Downloading update..."));
            return;
        }
        boolean checking = state == STATE_CHECKING;
        actionBtn.setEnabled(!checking);
        actionBtn.setAlpha(checking ? 0.5f : 1.0f);
        if (state == STATE_AVAILABLE) {
            actionBtn.setText(str("updateNow", "Update Now"));
        } else if (state == STATE_FAILED) {
            actionBtn.setText(str("tryAgain", "Try again"));
        } else {
            actionBtn.setText(str("checkForUpdates", "Check for Updates"));
        }
    }

    private void selectBranch(int index) {
        if (branchValues == null || index < 0 || index >= branchValues.length()) {
            return;
        }
        QuantaTelegram.SheetUi.log("INFO", "[update_sheet] branch tapped index=" + index);
        QuantaTelegram.SheetUi.pythonAction("update", "branch", String.valueOf(index));
    }

    public static void refreshAction() {
        if (hasActive()) {
            try {
                activeSheet.activity.runOnUiThread(() -> {
                    if (hasActive()) {
                        activeSheet.updateAction();
                    }
                });
            } catch (Throwable ignored) {
            }
        }
    }

    private void updateBranch(int selected) {
        selectedBranch = selected;
        for (int idx = 0; idx < branchChecks.size(); idx++) {
            branchChecks.get(idx).setChecked(idx == selected, true);
        }
        if (selected >= 0 && selected < branchRows.size()) {
            LinearLayout row = branchRows.get(selected);
            if (row.getHeight() > 0) {
                moveHighlight(row);
            } else {
                QuantaClient.postView(row, () -> {
                    if (!dismissed && selectedBranch == selected) {
                        moveHighlight(row);
                    }
                });
            }
        }
        updateAction();
    }

    private void moveHighlight(LinearLayout row) {
        highlightTargetY = row.getTop();
        highlightTargetH = row.getHeight();
        if (!highlightPlaced || !SharedConfig.animationsEnabled()) {
            if (branchAnimator != null) {
                branchAnimator.cancel();
            }
            highlightY = highlightTargetY;
            highlightH = highlightTargetH;
            highlightVy = 0;
            highlightVh = 0;
            highlightPlaced = true;
            applyHighlight();
            return;
        }
        QuantaTelegram.SheetUi.log("INFO", "[update_sheet] branch highlight spring to y="
            + (int) highlightTargetY + " h=" + (int) highlightTargetH);
        if (branchAnimator == null) {
            branchAnimator = new TimeAnimator();
            branchAnimator.setTimeListener((animator, totalTime, deltaTime) ->
                springStep(Math.min(deltaTime, 32) / 1000f));
        }
        if (!branchAnimator.isRunning()) {
            branchAnimator.start();
        }
    }

    private void springStep(float dt) {
        if (dt <= 0) {
            return;
        }
        float stiffness = 70f;
        float damping = 2f * 0.7f * (float) Math.sqrt(stiffness);
        int steps = Math.max(1, (int) Math.ceil(dt / (1f / 240f)));
        float step = dt / steps;
        for (int i = 0; i < steps; i++) {
            highlightVy += (-stiffness * (highlightY - highlightTargetY)
                - damping * highlightVy) * step;
            highlightY += highlightVy * step;
            highlightVh += (-stiffness * (highlightH - highlightTargetH)
                - damping * highlightVh) * step;
            highlightH += highlightVh * step;
        }
        if (Math.abs(highlightY - highlightTargetY) < 0.5f
                && Math.abs(highlightVy) < 5f
                && Math.abs(highlightH - highlightTargetH) < 0.5f
                && Math.abs(highlightVh) < 5f) {
            highlightY = highlightTargetY;
            highlightH = highlightTargetH;
            highlightVy = 0;
            highlightVh = 0;
            branchAnimator.cancel();
            QuantaTelegram.SheetUi.log("INFO", "[update_sheet] branch highlight spring settled");
        }
        applyHighlight();
    }

    private void applyHighlight() {
        branchHighlight.setVisibility(View.VISIBLE);
        branchHighlight.setTranslationY(highlightY);
        FrameLayout.LayoutParams params =
            (FrameLayout.LayoutParams) branchHighlight.getLayoutParams();
        int height = Math.max(AndroidUtilities.dp(48), Math.round(highlightH));
        if (params.height != height) {
            params.height = height;
            branchHighlight.setLayoutParams(params);
        }
    }

    private void onAction() {
        if (dismissed) {
            return;
        }
        if (state == STATE_AVAILABLE) {
            if (!downloading) {
                startDownload();
            }
        } else if (state == STATE_LATEST || state == STATE_FAILED) {
            QuantaTelegram.SheetUi.log("INFO", "[update_sheet] check tapped");
            QuantaTelegram.SheetUi.pythonAction("update", "check", "");
        }
    }

    private void startDownload() {
        QuantaTelegram.SheetUi.log("INFO", "[update_sheet] download tapped");
        downloading = true;
        barRoot.setVisibility(View.VISIBLE);
        setDownloadProgress(0, 0);
        updateAction();
        QuantaTelegram.SheetUi.pythonAction("update", "download", "");
    }

    private int barWidth() {
        try {
            int w = barRoot.getMeasuredWidth();
            if (w > 0) {
                barW = w;
            }
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaUpdateSheet", "barWidth: caught Throwable", ignored);
        }
        if (barW == 0) {
            try {
                barW = AndroidUtilities.displaySize.x - AndroidUtilities.dp(48);
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaUpdateSheet", "barWidth: caught Throwable", t);
                barW = 0;
            }
        }
        return barW;
    }

    private void setDownloadProgress(long done, long total) {
        try {
            if (total > 0) {
                double fraction = Math.max(0.0, Math.min(1.0, (double) done / total));
                int w = barWidth();
                if (w > 0) {
                    FrameLayout.LayoutParams params =
                        new FrameLayout.LayoutParams((int) (w * fraction), -1);
                    params.gravity = Gravity.LEFT;
                    barFill.setLayoutParams(params);
                }
                statusSubtitle.setText(fmtSize(done) + " of " + fmtSize(total));
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaUpdateSheet", "setDownloadProgress: caught Throwable", t);
            QuantaTelegram.SheetUi.log("DEBUG", "[update_sheet] download progress failed: " + t);
        }
    }

    private void onDownloadFinished(boolean success) {
        downloading = false;
        barRoot.setVisibility(View.GONE);
        if (dismissed) {
            return;
        }
        if (success) {
            installed = true;
            dismissSheet();
        } else {
            applyAvailableState(lastAvailable, lastEntities);
        }
    }

    private void dismissSheet() {
        if (dismissed) {
            return;
        }
        dismissed = true;
        try {
            sheet.dismiss();
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaUpdateSheet", "dismissSheet: caught Throwable", t);
            QuantaTelegram.SheetUi.log("DEBUG", "[update_sheet] dismiss failed: " + t);
        }
    }

    private void onDismissed() {
        dismissed = true;
        setChangelogSkeleton(notesSkeleton, notesView, false);
        if (branchAnimator != null) {
            branchAnimator.cancel();
        }
        if (activeSheet == this) {
            activeSheet = null;
        }
        QuantaTelegram.SheetUi.pythonAction("update", "dismiss",
            (installed ? "1" : "0") + ":" + state);
    }

    private static String fmtSize(long size) {
        if (size < 1024) {
            return size + " B";
        }
        if (size < 1024 * 1024) {
            return String.format(Locale.US, "%.1f KB", size / 1024.0);
        }
        return String.format(Locale.US, "%.1f MB", size / (1024.0 * 1024));
    }

    private static String translatedNotesKey;
    private static String translatedNotesText;
    private static ArrayList<TLRPC.MessageEntity> translatedNotesEntities;

    private static String changelogTargetLanguage() {
        String code = QuantaNativeSettings.LanguagePage.selectedLanguage();
        if (code == null) {
            return null;
        }
        code = code.trim().toLowerCase(Locale.US);
        if (code.length() == 0 || code.equals("en") || code.startsWith("en-")
                || code.equals("qicui")) {
            return null;
        }
        if (code.startsWith("ja")) {
            return "ja";
        }
        if (code.startsWith("zh")) {
            return "zh";
        }
        return code.replace("-raw", "");
    }

    static View changelogSkeleton(Context ctx) {
        int grayText = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText);
        int blue = Theme.getColor(Theme.key_featuredStickers_addButton);
        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        LinearLayout status = new LinearLayout(ctx);
        status.setOrientation(LinearLayout.HORIZONTAL);
        status.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(status, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 0, 20));
        try {
            RadialProgressView spinner = new RadialProgressView(ctx, null);
            spinner.setSize(AndroidUtilities.dp(14));
            spinner.setProgressColor(blue);
            status.addView(spinner, LayoutHelper.createLinear(16, 16,
                Gravity.CENTER_VERTICAL, 0, 0, 9, 0));
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaUpdateSheet",
                "changelogSkeleton spinner failed", t);
        }
        TextView label = QuantaTelegram.SheetUi.text(ctx, 14, grayText, false, 0);
        label.setText(com.quanta.core.QuantaStrings.get("translating_changelog",
            "Translating changelog\u2026"));
        status.addView(label, LayoutHelper.createLinear(-2, -2,
            Gravity.CENTER_VERTICAL, 0, 0, 0, 0));
        int[] widths = {100, 92, 64, 100, 84, 52, -42, 92, 100, 76,
            -42, 100, 84, 92, 64};
        for (int width : widths) {
            boolean head = width < 0;
            int pct = Math.abs(width);
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            View line = new View(ctx);
            line.setBackground(QuantaTelegram.SheetUi.roundBackground(7,
                QuantaTelegram.SheetUi.alpha(grayText, 0x33)));
            row.addView(line, LayoutHelper.createLinear(0, head ? 19 : 15,
                pct / 100f, Gravity.CENTER_VERTICAL, 0, 0, 0, 0));
            if (pct < 100) {
                row.addView(new View(ctx), LayoutHelper.createLinear(0, 1,
                    (100 - pct) / 100f, Gravity.CENTER_VERTICAL, 0, 0, 0, 0));
            }
            root.addView(row, LayoutHelper.createLinear(-1, -2, 0,
                head ? 13 : 0, 0, 0, head ? 16 : 13));
        }
        return root;
    }

    static void setChangelogSkeleton(View skeleton, View text, boolean show) {
        if (skeleton == null) {
            return;
        }
        Object tag = skeleton.getTag();
        if (show) {
            skeleton.setVisibility(View.VISIBLE);
            if (text != null) {
                text.setVisibility(View.GONE);
            }
            if (!(tag instanceof ObjectAnimator)) {
                ObjectAnimator animator = QuantaClient.objectAnimator(
                    skeleton, "alpha", 1f, 0.45f);
                animator.setDuration(700);
                animator.setRepeatMode(ValueAnimator.REVERSE);
                animator.setRepeatCount(ValueAnimator.INFINITE);
                skeleton.setTag(animator);
                animator.start();
            }
            QuantaTelegram.SheetUi.log("INFO",
                "[update_sheet] changelog skeleton shown");
        } else {
            if (tag instanceof ObjectAnimator) {
                ((ObjectAnimator) tag).cancel();
                skeleton.setTag(null);
            }
            skeleton.setAlpha(1f);
            skeleton.setVisibility(View.GONE);
            if (text != null) {
                text.setVisibility(View.VISIBLE);
            }
        }
    }

    private static ArrayList<TLRPC.MessageEntity> changelogEntities(
            Object entitiesObject, int start, int end) throws Exception {
        ArrayList<TLRPC.MessageEntity> result = new ArrayList<>();
        if (!(entitiesObject instanceof ArrayList)) {
            return result;
        }
        for (Object item : (ArrayList<?>) entitiesObject) {
            if (!(item instanceof TLRPC.MessageEntity)) {
                continue;
            }
            TLRPC.MessageEntity entity = (TLRPC.MessageEntity) item;
            int left = Math.max(entity.offset, start);
            int right = Math.min(entity.offset + entity.length, end);
            if (right <= left) {
                continue;
            }
            TLRPC.MessageEntity copy = entity.getClass().newInstance();
            for (Class<?> type = entity.getClass(); type != null;
                    type = type.getSuperclass()) {
                for (Field field : type.getDeclaredFields()) {
                    if (!Modifier.isStatic(field.getModifiers())) {
                        field.setAccessible(true);
                        field.set(copy, field.get(entity));
                    }
                }
            }
            copy.offset = left - start;
            copy.length = right - left;
            result.add(copy);
        }
        return result;
    }

    static void translateChangelog(String raw, Object entitiesObject,
                                           Paint.FontMetricsInt fm,
                                           Runnable onPending,
                                           Consumer<CharSequence> apply) {
        if (raw == null || raw.trim().length() == 0) {
            return;
        }
        String lang = changelogTargetLanguage();
        if (lang == null) {
            QuantaTelegram.SheetUi.log("INFO",
                "[update_sheet] changelog translate skipped lang=en");
            return;
        }
        if (onPending != null) {
            onPending.run();
        }
        boolean[] finished = new boolean[1];
        String requestedLang = lang;
        Consumer<String> fail = reason -> {
            synchronized (finished) {
                if (finished[0]) {
                    QuantaTelegram.SheetUi.log("INFO",
                        "[update_sheet] changelog translate duplicate failure ignored lang="
                            + requestedLang + " reason=" + reason);
                    return;
                }
                finished[0] = true;
            }
            QuantaTelegram.SheetUi.log("WARN",
                "[update_sheet] changelog translate failed lang=" + requestedLang
                    + " reason=" + reason + " keeping original");
            CharSequence original = buildChangelogSpannable(
                raw, entitiesObject, fm);
            if (original != null) {
                AndroidUtilities.runOnUIThread(() -> apply.accept(original));
            }
        };
        try {
            Class<?> utils = Class.forName(
                "com.exteragram.messenger.translator.TranslatorUtils");
            Class<?> callbackClass = Class.forName(
                "com.exteragram.messenger.translator.TranslatorUtils$TranslateCallback");
            String provider = "client";
            try {
                Object name = utils.getMethod("getCurrentTranslatorName")
                    .invoke(null);
                if (name != null) {
                    provider = String.valueOf(name);
                }
            } catch (Throwable ignored) {
                QuantaTelegram.SheetUi.log("DEBUG",
                    "[update_sheet] changelog translator provider unknown");
            }
            if ("pt-br".equals(lang) && "Yandex".equals(provider)) {
                QuantaTelegram.SheetUi.log("INFO",
                    "[update_sheet] changelog translate lang mapped pt-br->pt provider=Yandex");
                lang = "pt";
            }
            String targetLang = lang;
            String providerName = provider;
            String key = targetLang + ":" + raw.hashCode() + ":" + raw.length();
            if (key.equals(translatedNotesKey) && translatedNotesText != null) {
                QuantaTelegram.SheetUi.log("INFO",
                    "[update_sheet] changelog translate cache hit lang=" + targetLang);
                CharSequence cached = buildChangelogSpannable(translatedNotesText,
                    translatedNotesEntities, fm);
                if (cached != null) {
                    synchronized (finished) {
                        finished[0] = true;
                    }
                    apply.accept(cached);
                } else {
                    fail.accept("cache spannable null");
                }
                return;
            }
            ArrayList<int[]> ranges = new ArrayList<>();
            ArrayList<String> separators = new ArrayList<>();
            int start = 0;
            while (start < raw.length()) {
                int end = Math.min(raw.length(), start + 3500);
                if (end < raw.length()) {
                    int boundary = raw.lastIndexOf('\n', end - 1);
                    if (boundary <= start + 1000) {
                        boundary = raw.lastIndexOf(' ', end - 1);
                    }
                    if (boundary > start + 1000) {
                        end = boundary;
                    }
                    if (entitiesObject instanceof ArrayList) {
                        for (Object item : (ArrayList<?>) entitiesObject) {
                            if (item instanceof TLRPC.MessageEntity) {
                                TLRPC.MessageEntity entity =
                                    (TLRPC.MessageEntity) item;
                                if (entity.offset > start && entity.offset < end
                                        && entity.offset + entity.length > end) {
                                    end = entity.offset;
                                }
                            }
                        }
                    }
                    if (end > start && Character.isHighSurrogate(raw.charAt(end - 1))) {
                        end--;
                    }
                }
                ranges.add(new int[]{start, end});
                int next = end;
                while (next < raw.length()
                        && (raw.charAt(next) == '\n' || raw.charAt(next) == '\r')) {
                    next++;
                }
                separators.add(raw.substring(end, next));
                start = next;
            }
            QuantaTelegram.SheetUi.log("INFO",
                "[update_sheet] changelog translate start lang=" + targetLang
                    + " provider=" + provider + " chars=" + raw.length()
                    + " chunks=" + ranges.size());
            StringBuilder joined = new StringBuilder();
            ArrayList<TLRPC.MessageEntity> joinedEntities = new ArrayList<>();
            int[] index = new int[1];
            Runnable[] nextChunk = new Runnable[1];
            nextChunk[0] = () -> {
                synchronized (finished) {
                    if (finished[0]) {
                        return;
                    }
                }
                if (index[0] >= ranges.size()) {
                    synchronized (finished) {
                        if (finished[0]) {
                            return;
                        }
                        finished[0] = true;
                    }
                    translatedNotesKey = key;
                    translatedNotesText = joined.toString();
                    translatedNotesEntities = joinedEntities.isEmpty()
                        ? null : new ArrayList<>(joinedEntities);
                    QuantaTelegram.SheetUi.log("INFO",
                        "[update_sheet] changelog translate success lang=" + targetLang
                            + " provider=" + providerName + " chunks=" + ranges.size()
                            + " chars=" + joined.length() + " entities="
                            + joinedEntities.size());
                    CharSequence translated = buildChangelogSpannable(
                        translatedNotesText, translatedNotesEntities, fm);
                    if (translated != null) {
                        AndroidUtilities.runOnUIThread(
                            () -> apply.accept(translated));
                    }
                    return;
                }
                int chunk = index[0];
                int chunkStart = ranges.get(chunk)[0];
                int chunkEnd = ranges.get(chunk)[1];
                String text = raw.substring(chunkStart, chunkEnd);
                ArrayList<TLRPC.MessageEntity> chunkEntities;
                try {
                    chunkEntities = changelogEntities(
                        entitiesObject, chunkStart, chunkEnd);
                } catch (Throwable t) {
                    fail.accept("entity clone chunk=" + (chunk + 1) + "/" + ranges.size()
                        + " error=" + t);
                    return;
                }
                boolean[] chunkDone = new boolean[1];
                String[] stringResult = new String[1];
                java.util.function.BiConsumer<String, ArrayList<TLRPC.MessageEntity>>
                        succeed = (resultText, resultEntities) -> {
                    synchronized (chunkDone) {
                        if (chunkDone[0]) {
                            QuantaTelegram.SheetUi.log("INFO",
                                "[update_sheet] changelog translate duplicate success ignored lang="
                                    + targetLang + " chunk=" + (chunk + 1) + "/"
                                    + ranges.size());
                            return;
                        }
                        chunkDone[0] = true;
                    }
                    int offset = joined.length();
                    joined.append(resultText);
                    if (resultEntities != null) {
                        for (TLRPC.MessageEntity entity : resultEntities) {
                            entity.offset += offset;
                            joinedEntities.add(entity);
                        }
                    }
                    joined.append(separators.get(chunk));
                    index[0]++;
                    QuantaTelegram.SheetUi.log("INFO",
                        "[update_sheet] changelog translate chunk success lang="
                            + targetLang + " chunk=" + (chunk + 1) + "/"
                            + ranges.size() + " chars=" + resultText.length());
                    nextChunk[0].run();
                };
                Consumer<String> chunkFail = reason -> {
                    synchronized (chunkDone) {
                        if (chunkDone[0]) {
                            QuantaTelegram.SheetUi.log("INFO",
                                "[update_sheet] changelog translate duplicate failure ignored lang="
                                    + targetLang + " chunk=" + (chunk + 1) + "/"
                                    + ranges.size() + " reason=" + reason);
                            return;
                        }
                        chunkDone[0] = true;
                    }
                    fail.accept("chunk=" + (chunk + 1) + "/" + ranges.size()
                        + " " + reason);
                };
                Object callback = Proxy.newProxyInstance(
                    callbackClass.getClassLoader(), new Class<?>[]{callbackClass},
                    (proxy, method, args) -> {
                        Object objectResult = QuantaClient.proxyObjectMethod(
                            proxy, method, args);
                        if (objectResult != QuantaClient.proxyUnhandled) {
                            return objectResult;
                        }
                        String name = method.getName();
                        if ("onSuccess".equals(name) && args != null
                                && args.length == 1 && args[0] instanceof String) {
                            String result = (String) args[0];
                            QuantaTelegram.SheetUi.log("INFO",
                                "[update_sheet] changelog translate callback=String lang="
                                    + targetLang + " chunk=" + (chunk + 1) + "/"
                                    + ranges.size() + " chars=" + result.length());
                            if (result.trim().length() == 0) {
                                QuantaTelegram.SheetUi.log("WARN",
                                    "[update_sheet] changelog translate empty String ignored lang="
                                        + targetLang + " chunk=" + (chunk + 1)
                                        + "/" + ranges.size());
                            } else if (chunkEntities.isEmpty()) {
                                succeed.accept(result, null);
                            } else {
                                stringResult[0] = result;
                                QuantaTelegram.SheetUi.log("INFO",
                                    "[update_sheet] changelog translate String waiting TL_textWithEntities lang="
                                        + targetLang + " chunk=" + (chunk + 1)
                                        + "/" + ranges.size());
                            }
                        } else if ("onSuccess".equals(name) && args != null
                                && args.length == 1
                                && args[0] instanceof TLRPC.TL_textWithEntities) {
                            TLRPC.TL_textWithEntities result =
                                (TLRPC.TL_textWithEntities) args[0];
                            QuantaTelegram.SheetUi.log("INFO",
                                "[update_sheet] changelog translate callback=TL_textWithEntities lang="
                                    + targetLang + " chunk=" + (chunk + 1) + "/"
                                    + ranges.size() + " chars="
                                    + (result.text == null ? 0 : result.text.length())
                                    + " entities=" + (result.entities == null
                                        ? 0 : result.entities.size()));
                            if (result.text != null
                                    && result.text.trim().length() > 0) {
                                succeed.accept(result.text, result.entities == null
                                    ? null : new ArrayList<>(result.entities));
                            } else if (stringResult[0] != null) {
                                succeed.accept(stringResult[0], null);
                            } else {
                                chunkFail.accept("empty TL_textWithEntities");
                            }
                        } else if ("onSuccess".equals(name) && args != null
                                && args.length == 2) {
                            String error = args[1] instanceof TLRPC.TL_error
                                ? ((TLRPC.TL_error) args[1]).code + ":"
                                    + ((TLRPC.TL_error) args[1]).text
                                : String.valueOf(args[1]);
                            QuantaTelegram.SheetUi.log("INFO",
                                "[update_sheet] changelog translate callback=TLObject ignored lang="
                                    + targetLang + " chunk=" + (chunk + 1) + "/"
                                    + ranges.size() + " object="
                                    + (args[0] == null ? "null"
                                        : args[0].getClass().getSimpleName())
                                    + " error=" + error);
                        } else if ("onFailed".equals(name)) {
                            String error = args != null && args.length == 1
                                && args[0] != null
                                ? args[0].getClass().getSimpleName() + ":" + args[0]
                                : "none";
                            QuantaTelegram.SheetUi.log("WARN",
                                "[update_sheet] changelog translate callback=onFailed lang="
                                    + targetLang + " chunk=" + (chunk + 1) + "/"
                                    + ranges.size() + " error=" + error);
                            chunkFail.accept("onFailed error=" + error);
                        } else {
                            QuantaTelegram.SheetUi.log("DEBUG",
                                "[update_sheet] changelog translate callback ignored name="
                                    + name + " lang=" + targetLang + " chunk="
                                    + (chunk + 1) + "/" + ranges.size());
                        }
                        return QuantaClient.proxyDefault(method);
                    });
                try {
                    QuantaTelegram.SheetUi.log("INFO",
                        "[update_sheet] changelog translate chunk start lang="
                            + targetLang + " chunk=" + (chunk + 1) + "/"
                            + ranges.size() + " chars=" + text.length()
                            + " entities=" + chunkEntities.size());
                    Method translate = utils.getMethod("translate",
                        CharSequence.class, String.class, ArrayList.class,
                        callbackClass);
                    translate.invoke(null, text, targetLang,
                        chunkEntities.isEmpty() ? null : chunkEntities, callback);
                } catch (Throwable t) {
                    chunkFail.accept("invoke error=" + t);
                }
            };
            nextChunk[0].run();
        } catch (Throwable t) {
            fail.accept("unavailable error=" + t);
        }
    }

    static CharSequence buildChangelogSpannable(String raw, Object entitiesObject,
                                                Paint.FontMetricsInt fm) {
        if (raw == null || raw.trim().length() == 0) {
            return null;
        }
        ArrayList<TLRPC.MessageEntity> entities = entitiesObject instanceof ArrayList
            ? (ArrayList<TLRPC.MessageEntity>) entitiesObject : null;
        try {
            if (entities != null && entities.size() > 0) {
                LocaleUtils.parseCustomEmojis(raw, entities);
            }
            CharSequence text = Emoji.replaceEmoji(new SpannableString(raw), fm, false);
            if (entities != null && entities.size() > 0) {
                MessageObject.addEntitiesToText(text, entities, false, false, false, false);
                text = MessageObject.replaceAnimatedEmoji(text, entities, fm);
            }
            try {
                AnimatedEmojiSpan[] spans = ((android.text.Spanned) text)
                    .getSpans(0, text.length(), AnimatedEmojiSpan.class);
                QuantaTelegram.SheetUi.log("DEBUG",
                    "[update_sheet] changelog animated spans: " + spans.length);
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaUpdateSheet", "buildChangelogSpannable: caught Throwable", t);
                QuantaTelegram.SheetUi.log("DEBUG", "[update_sheet] changelog span count failed: " + t);
            }
            return text;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaUpdateSheet", "buildChangelogSpannable: caught Throwable", t);
            QuantaTelegram.SheetUi.log("DEBUG", "[update_sheet] changelog spans failed: " + t);
            try {
                return new SpannableString(raw);
            } catch (Throwable t2) {
                com.quanta.core.QuantaLog.e("QuantaUpdateSheet", "buildChangelogSpannable: caught Throwable", t2);
                return raw;
            }
        }
    }

    private static class StartupSheet {
        private final BottomSheet sheet;
        private boolean dismissed;
        private boolean installing;

        StartupSheet(Activity activity, JSONObject json, Object entitiesObject) {
            Context ctx = activity;
            JSONObject strings = json.optJSONObject("strings") == null
                ? new JSONObject() : json.optJSONObject("strings");
            int blackText = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText);
            int grayText = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText);
            int blue = Theme.getColor(Theme.key_featuredStickers_addButton);
            int buttonTextColor = Theme.getColor(Theme.key_featuredStickers_buttonText);
            int cardBg = Theme.getColor(Theme.key_windowBackgroundWhite);
            int grayBg = Theme.getColor(Theme.key_windowBackgroundGray);

            sheet = new BottomSheet(ctx, false, null);
            sheet.setApplyBottomPadding(false);
            sheet.setApplyTopPadding(false);
            sheet.fixNavigationBar(grayBg);

            FrameLayout root = new FrameLayout(ctx);
            root.setBackground(QuantaTelegram.SheetUi.sheetBackground(grayBg));
            NestedScrollView scrollView = new NestedScrollView(ctx);
            root.addView(scrollView, LayoutHelper.createFrame(-1, -1, Gravity.TOP, 0, 0, 0, 0));
            LinearLayout content = new LinearLayout(ctx);
            content.setOrientation(LinearLayout.VERTICAL);
            content.setClickable(true);
            scrollView.addView(content, LayoutHelper.createFrame(-1, -2, Gravity.TOP, 0, 0, 0, 0));
            content.setPadding(0, 0, 0, AndroidUtilities.dp(96));
            QuantaTelegram.SheetUi.addHandle(ctx, content, 16);

            String pack = json.isNull("stickerPack") ? null : json.optString("stickerPack", null);
            if (pack != null && pack.length() > 0) {
                BackupImageView stickerView = new BackupImageView(ctx);
                stickerView.setRoundRadius(AndroidUtilities.dp(0));
                content.addView(stickerView, LayoutHelper.createLinear(160, 160,
                    Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 0, 0, 0));
                QuantaTelegram.SheetUi.loadStickerAvatar(stickerView, pack, json.optInt("stickerIndex", 0), 0);
            }

            String version = json.optString("version", "");
            TextView title = QuantaTelegram.SheetUi.text(ctx, 20, blackText, true, Gravity.CENTER);
            title.setText(QuantaTelegram.SheetUi.jsonStr(strings, "updateAvailable", "Update Available"));
            title.setSingleLine(true);
            content.addView(title, LayoutHelper.createLinear(-1, -2,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL, 16, 12, 16, 0));
            if (version.length() > 0) {
                TextView subtitle = QuantaTelegram.SheetUi.text(ctx, 14, grayText, false, Gravity.CENTER);
                subtitle.setText("Quanta! " + version + " build " + json.optLong("build", 0));
                subtitle.setSingleLine(true);
                content.addView(subtitle, LayoutHelper.createLinear(-1, -2,
                    Gravity.TOP | Gravity.CENTER_HORIZONTAL, 16, 2, 16, 0));
            }

            SpoilersTextView descView = new SpoilersTextView(ctx);
            descView.setGravity(Gravity.LEFT | Gravity.TOP);
            descView.setTextColor(blackText);
            descView.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 15);
            String rawNotes = json.optString("changelog", "");
            CharSequence notes = buildChangelogSpannable(rawNotes,
                entitiesObject, descView.getPaint().getFontMetricsInt());
            if (notes != null) {
                LinearLayout card = new LinearLayout(ctx);
                card.setOrientation(LinearLayout.VERTICAL);
                card.setBackground(QuantaTelegram.SheetUi.roundBackground(16, cardBg));
                card.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(14),
                    AndroidUtilities.dp(16), AndroidUtilities.dp(14));
                content.addView(card, LayoutHelper.createLinear(-1, -2, 0, 16, 20, 16, 0));
                try {
                    descView.setText(notes, TextView.BufferType.SPANNABLE);
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.e("QuantaUpdateSheet", "buildChangelogSpannable: caught Throwable", t);
                    descView.setText(String.valueOf(notes));
                }
                try {
                    descView.setMovementMethod(new AndroidUtilities.LinkMovementMethodMy());
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.e("QuantaUpdateSheet", "buildChangelogSpannable: caught Throwable", t);
                    QuantaTelegram.SheetUi.log("DEBUG", "[update_sheet] startup link movement failed: " + t);
                }
                descView.setLinkTextColor(Theme.getColor(Theme.key_dialogTextLink));
                View skeleton = changelogSkeleton(ctx);
                skeleton.setVisibility(View.GONE);
                card.addView(skeleton, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 0));
                card.addView(descView, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 0));
                translateChangelog(rawNotes, entitiesObject,
                    descView.getPaint().getFontMetricsInt(),
                    () -> setChangelogSkeleton(skeleton, descView, true),
                    translated -> {
                        if (!dismissed) {
                            setChangelogSkeleton(skeleton, descView, false);
                            try {
                                descView.setText(translated, TextView.BufferType.SPANNABLE);
                            } catch (Throwable t) {
                                descView.setText(String.valueOf(translated));
                            }
                        }
                    });
            }

            LinearLayout footer = QuantaTelegram.SheetUi.footer(ctx, LinearLayout.HORIZONTAL, grayBg);
            root.addView(footer, LayoutHelper.createFrame(-1, -2, Gravity.BOTTOM, 0, 0, 0, 0));
            TextView actionBtn = QuantaTelegram.SheetUi.text(ctx, 16, buttonTextColor, true, Gravity.CENTER);
            actionBtn.setText(QuantaTelegram.SheetUi.jsonStr(strings, "updateNow", "Update Now"));
            actionBtn.setSingleLine(true);
            actionBtn.setEllipsize(TextUtils.TruncateAt.END);
            actionBtn.setPadding(AndroidUtilities.dp(12), 0, AndroidUtilities.dp(12), 0);
            actionBtn.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(25), blue));
            try {
                actionBtn.setForeground(Theme.AdaptiveRipple.rect(blue, (float) AndroidUtilities.dp(25)));
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaUpdateSheet", "buildChangelogSpannable: caught Throwable", ignored);
            }
            actionBtn.setOnClickListener(v -> onUpdateNow());
            footer.addView(actionBtn, LayoutHelper.createLinear(-1, 50,
                Gravity.CENTER_VERTICAL, 0, 0, 0, 0));

            sheet.setCustomView(root);
            sheet.setOnDismissListener(dialog -> {
                dismissed = true;
                if (startupSheet == this) {
                    startupSheet = null;
                }
                QuantaTelegram.SheetUi.pythonAction("startup", "dismiss", installing ? "1" : "0");
            });
        }

        private void onUpdateNow() {
            if (dismissed || installing) {
                return;
            }
            installing = true;
            QuantaTelegram.SheetUi.pythonAction("startup", "update", "");
        }

        private void dismiss() {
            if (dismissed) {
                return;
            }
            dismissed = true;
            try {
                sheet.dismiss();
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaUpdateSheet", "dismiss: caught Throwable", t);
                QuantaTelegram.SheetUi.log("DEBUG", "[update_sheet] startup dismiss failed: " + t);
            }
        }
    }
}
