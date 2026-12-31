package com.quanta.core;

import com.quanta.others.plugins.QuantaPluginList;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.widget.NestedScrollView;

import java.util.Iterator;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;


public class QuantaDexSheet {

    private static QuantaDexSheet activeSheet;
    private static int nextGeneration;
    private static final AtomicInteger currentGeneration = new AtomicInteger(0);
    private static final AtomicBoolean downloadRunning = new AtomicBoolean(false);
    private static final AtomicInteger downloadOwner = new AtomicInteger(0);
    private static final AtomicInteger nextDownloadOwner = new AtomicInteger(0);
    private static final AtomicInteger bulletinOwner = new AtomicInteger(0);
    private static final AtomicInteger nextBulletinOwner = new AtomicInteger(0);
    private static final AtomicBoolean bulletinPending = new AtomicBoolean(false);
    private static final AtomicInteger stateGeneration = new AtomicInteger(0);
    private static volatile String pendingEnsureIconJson;
    private static volatile String lastIconJson = "{}";
    private int generation;

    private static volatile boolean sheetDismissLocked = true;

    private static void setSheetDismissLocked(boolean locked) {
        sheetDismissLocked = locked;
    }

    private static Object createSheetGuard() throws Exception {
        Class<?> iface = Class.forName(
                "org.telegram.ui.ActionBar.BottomSheet$BottomSheetDelegateInterface",
                false, QuantaDexSheet.class.getClassLoader());
        return java.lang.reflect.Proxy.newProxyInstance(
                iface.getClassLoader(), new Class<?>[]{iface},
                (proxy, method, args) -> {
                    String name = method.getName();
                    if ("canDismiss".equals(name)) return !sheetDismissLocked;
                    if ("hashCode".equals(name)) return System.identityHashCode(proxy);
                    if ("equals".equals(name)) return proxy == args[0];
                    if ("toString".equals(name)) return "QuantaSheetGuard";
                    return com.quanta.core.QuantaClient.proxyDefault(method);
                });
    }

    private BottomSheet sheet;
    private TextView titleView;
    private TextView detailView;
    private String titleText;
    private TextView retryBtn;
    private TextView factSize;
    private LinearLayout content;
    private boolean dismissed;
    private boolean downloading = true;
    private boolean cancelled;
    private long lastUiMs;
    private long shownAt;
    private long lastDoneBytes;
    private long lastTotal;
    private boolean sizeSeen;
    private long shownDone;
    private ValueAnimator doneAnimator;

    public static boolean blocksEnsure() {
        return activeSheet != null && (!activeSheet.dismissed
            || (activeSheet.cancelled && activeSheet.downloading));
    }

    public static boolean isShowing() {
        return activeSheet != null && !activeSheet.dismissed;
    }

    public static int show(String jsonText) {
        if (isShowing()) {
            return 0;
        }
        QuantaDexSheet sheet = null;
        try {
            BaseFragment fragment = QuantaTelegram.SheetUi.lastFragment();
            Activity activity = fragment == null ? null : fragment.getParentActivity();
            if (activity == null) {
                return 0;
            }
            sheet = new QuantaDexSheet(fragment, activity, new JSONObject(jsonText));
            sheet.generation = ++nextGeneration;
            activeSheet = sheet;
            sheet.showSheet();
            return sheet.generation;
        } catch (Throwable t) {
            if (sheet != null && activeSheet == sheet) activeSheet = null;
            com.quanta.core.QuantaLog.e("QuantaDexSheet", "show: caught Throwable", t);
            QuantaTelegram.SheetUi.log("ERROR", "[dexsheet] show failed: " + t);
            return 0;
        }
    }

    public static void finishSheet() {
        QuantaDexSheet sheet = activeSheet;
        if (sheet == null || sheet.dismissed) {
            return;
        }
        QuantaClient.post(sheet::finishAll);
    }

    public static void updateUi(int generation, long doneBytes, long total, String name, int doneFiles, int count) {
        QuantaDexSheet sheet = activeSheet;
        if (sheet == null || sheet.dismissed || sheet.generation != generation) {
            return;
        }
        QuantaClient.post(() -> { if (activeSheet == sheet && sheet.generation == generation) sheet.applyUpdateUi(doneBytes, total, doneFiles); });
    }

    public static void downloadFinished(int generation, boolean ok, boolean dexClassesLoaded, String reason) {
        QuantaDexSheet sheet = activeSheet;
        if (sheet == null || sheet.generation != generation) {
            return;
        }
        QuantaClient.post(() -> {
            if (activeSheet != sheet || sheet.generation != generation) return;
            if (ok) {
                sheet.onDone(dexClassesLoaded);
            } else {
                sheet.onFailed(reason);
            }
        });
    }

    private QuantaDexSheet(BaseFragment fragment, Activity activity, JSONObject json) {
        Context ctx = activity;
        int blackText = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText);
        int grayText = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText);
        int blue = Theme.getColor(Theme.key_featuredStickers_addButton);
        int cardBg = Theme.getColor(Theme.key_windowBackgroundWhite);
        int grayBg = Theme.getColor(Theme.key_windowBackgroundGray);
        int dividerColor = Theme.getColor(Theme.key_divider);

        sheet = new BottomSheet(ctx, false, fragment.getResourceProvider());
        sheet.setApplyBottomPadding(false);
        sheet.setApplyTopPadding(false);
        sheet.fixNavigationBar(Theme.getColor(Theme.key_windowBackgroundGray));
        sheet.setCanDismissWithSwipe(false);
        sheet.setCanDismissWithTouchOutside(false);
        sheet.setCancelable(false);
        sheet.setCanceledOnTouchOutside(false);
        setSheetDismissLocked(true);
        try {
            sheet.setDelegate((BottomSheet.BottomSheetDelegateInterface)
                createSheetGuard());
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaDexSheet", "downloadFinished: caught Throwable", t);
            QuantaTelegram.SheetUi.log("ERROR", "[dex_sheet] sheet guard install failed: " + t);
        }

        FrameLayout root = new FrameLayout(ctx);
        root.setBackground(QuantaTelegram.SheetUi.sheetBackground(grayBg));

        NestedScrollView scrollView = new NestedScrollView(ctx);
        root.addView(scrollView, LayoutHelper.createFrame(-1, -1, Gravity.TOP, 0, 0, 0, 0));
        content = new LinearLayout(ctx);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setClickable(true);
        scrollView.addView(content, LayoutHelper.createFrame(-1, -2, Gravity.TOP, 0, 0, 0, 0));
        content.setPadding(0, 0, 0, AndroidUtilities.dp(96));

        QuantaTelegram.SheetUi.addHandle(ctx, content, 16);

        LinearLayout hero = new LinearLayout(ctx);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setGravity(Gravity.CENTER_HORIZONTAL);
        content.addView(hero, LayoutHelper.createLinear(-1, -2, 0, 16, 8, 16, 0));

        hero.addView(new QuantaDexHero(ctx, blue, blackText, cardBg),
            LayoutHelper.createLinear(-1, 120, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 0));

        TextView title = QuantaTelegram.SheetUi.text(ctx, 21, blackText, true, Gravity.CENTER);
        titleText = QuantaTelegram.SheetUi.jsonStr(json, "title", "Setting up Quanta");
        title.setText(titleText);
        title.setSingleLine(true);
        titleView = title;
        hero.addView(title, LayoutHelper.createLinear(-1, -2, Gravity.CENTER_HORIZONTAL, 0, 13, 0, 0));

        detailView = QuantaTelegram.SheetUi.text(ctx, 14, grayText, false, Gravity.CENTER);
        detailView.setVisibility(View.GONE);
        hero.addView(detailView, LayoutHelper.createLinear(-1, -2, Gravity.CENTER_HORIZONTAL, 0, 6, 0, 0));

        LinearLayout factsCard = new LinearLayout(ctx);
        factsCard.setOrientation(LinearLayout.VERTICAL);
        factsCard.setBackground(QuantaTelegram.SheetUi.roundBackground(12, cardBg));
        content.addView(factsCard, LayoutHelper.createLinear(-1, -2, 0, 16, 16, 16, 0));

        QuantaTelegram.SheetUi.addFactRow(ctx, factsCard, blackText, grayText, dividerColor, true,
            QuantaDexLoader.strByKey("dex_facts_version", "Version"),
            json.optString("version", "").length() > 0 ? json.optString("version", "") : "\u2026");
        factSize = QuantaTelegram.SheetUi.addFactRow(ctx, factsCard, blackText, grayText, dividerColor, false,
            QuantaDexLoader.strByKey("dex_facts_size", "Download size"), "\u2026");

        LinearLayout footer = QuantaTelegram.SheetUi.footer(ctx, LinearLayout.VERTICAL, grayBg);
        root.addView(footer, LayoutHelper.createFrame(-1, -2, Gravity.BOTTOM, 0, 0, 0, 0));
        LinearLayout footerRow = new LinearLayout(ctx);
        footerRow.setOrientation(LinearLayout.HORIZONTAL);
        footer.addView(footerRow, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 0, 0));

        TextView cancelBtn = QuantaTelegram.SheetUi.text(ctx, 16,
            Theme.getColor(Theme.key_dialogTextGray3), true, Gravity.CENTER);
        cancelBtn.setText(QuantaTelegram.SheetUi.jsonStr(json, "cancel", "Cancel"));
        cancelBtn.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(25), cardBg));
        try {
            cancelBtn.setForeground(Theme.AdaptiveRipple.rect(cardBg, (float) AndroidUtilities.dp(25)));
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaDexSheet", "downloadFinished: caught Throwable", ignored);
        }
        cancelBtn.setOnClickListener(v -> onCancelClick());
        footerRow.addView(cancelBtn, LayoutHelper.createLinear(0, 50, 1.0f, Gravity.CENTER_VERTICAL, 0, 0, 0, 0));

        retryBtn = QuantaTelegram.SheetUi.primaryButton(ctx, QuantaTelegram.SheetUi.jsonStr(json, "retry", "Retry"));
        retryBtn.setVisibility(View.GONE);
        retryBtn.setOnClickListener(v -> onRetryClick());
        footerRow.addView(retryBtn, LayoutHelper.createLinear(0, 50, 1.0f, Gravity.CENTER_VERTICAL, 8, 0, 0, 0));

        sheet.setCustomView(root);
    }

    private static String formatBytes(long bytes) {
        if (bytes < 1000) {
            return bytes + " B";
        }
        if (bytes < 1000 * 1000) {
            return String.format(Locale.US, "%.0f KB", bytes / 1000.0);
        }
        return String.format(Locale.US, "%.2f MB", bytes / 1000000.0);
    }

    private void finishAll() {
        long elapsedMs = shownAt == 0 ? 0 : System.currentTimeMillis() - shownAt;
        long delayMs = Math.max(600, 3000 - elapsedMs);
        QuantaClient.postDelayed(this::dismiss, delayMs);
    }

    private void showSheet() {
        shownAt = System.currentTimeMillis();
        sheet.show();
        sheet.setAllowNestedScroll(true);
    }

    private void dismiss() {
        if (dismissed) {
            return;
        }
        dismissed = true;
        stopShownAnimation(false);
        if (activeSheet == this) {
            activeSheet = null;
        }
        try {
            setSheetDismissLocked(false);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaDexSheet", "dismiss: caught Throwable", t);
            QuantaTelegram.SheetUi.log("DEBUG", "[dex_sheet] sheet guard unlock failed: " + t);
        }
        try {
            sheet.dismiss();
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaDexSheet", "dismiss: caught Throwable", t);
            QuantaTelegram.SheetUi.log("DEBUG", "[dex_sheet] dismiss sheet failed: " + t);
        }
        sheet = null;
    }

    private void applyUpdateUi(long doneBytes, long total, int doneFiles) {
        if (dismissed) {
            return;
        }
        long now = System.currentTimeMillis();
        boolean phaseDone = doneFiles > 0 || (total > 0 && doneBytes >= total);
        if (!phaseDone && now - lastUiMs < 100) {
            return;
        }
        lastUiMs = now;
        lastDoneBytes = doneBytes;
        lastTotal = total;
        sizeSeen = true;
        animateShownTo(doneBytes);
    }

    private void animateShownTo(long target) {
        if (doneAnimator != null) {
            doneAnimator.cancel();
            doneAnimator = null;
        }
        if (dismissed || shownDone == target) {
            renderSize();
            return;
        }
        long start = shownDone;
        doneAnimator = QuantaClient.valueAnimator(0f, 1f);
        doneAnimator.setDuration(800);
        doneAnimator.setInterpolator(new DecelerateInterpolator());
        doneAnimator.addUpdateListener(animator -> {
            if (dismissed) {
                return;
            }
            float fraction = (Float) animator.getAnimatedValue();
            shownDone = start + Math.round((target - start) * fraction);
            renderSize();
        });
        doneAnimator.start();
    }

    private void stopShownAnimation(boolean snapToTruth) {
        if (doneAnimator != null) {
            doneAnimator.cancel();
            doneAnimator = null;
        }
        if (snapToTruth) {
            shownDone = lastDoneBytes;
            renderSize();
        }
    }

    private void renderSize() {
        if (dismissed || !sizeSeen) {
            return;
        }
        factSize.setText(formatBytes(shownDone) + " / " + formatBytes(lastTotal));
    }

    private void onDone(boolean dexClassesLoaded) {
        downloading = false;
        if (dismissed) {
            return;
        }
        if (lastTotal > 0) {
            lastDoneBytes = lastTotal;
            animateShownTo(lastTotal);
        }
        if (dexClassesLoaded) {
            finishAll();
        }
    }

    private void onFailed(String reason) {
        downloading = false;
        if (dismissed) {
            return;
        }
        stopShownAnimation(true);
        try {
            String text = reason != null && reason.length() > 0 ? reason
                : QuantaClient.string("dex_download_failed", "Download failed");
            int split = text.indexOf('\n');
            titleView.setText(split > 0 ? text.substring(0, split) : text);
            detailView.setText(split > 0 ? text.substring(split + 1) : "");
            detailView.setVisibility(split > 0 ? View.VISIBLE : View.GONE);
            titleView.setTextColor(Theme.getColor(Theme.key_text_RedRegular));
            retryBtn.setVisibility(View.VISIBLE);
            content.setPadding(0, 0, 0, AndroidUtilities.dp(96));
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaDexSheet", "onFailed: caught Throwable", t);
            QuantaTelegram.SheetUi.log("ERROR", "[dexsheet] show download failed state failed: " + t);
        }
    }

    private void onCancelClick() {
        QuantaClient.i("[dexsheet] cancel tapped owner="
            + downloadOwner.get() + " downloading=" + downloading);
        cancelled = true;
        QuantaDexLoader.cancelDexDownload();
        dismiss();
    }

    private void onRetryClick() {
        if (downloading) {
            return;
        }
        downloading = true;
        try {
            setSheetDismissLocked(true);
            retryBtn.setVisibility(View.GONE);
            content.setPadding(0, 0, 0, AndroidUtilities.dp(96));
            titleView.setText(titleText);
            detailView.setVisibility(View.GONE);
            titleView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
            stopShownAnimation(false);
            lastDoneBytes = 0;
            lastTotal = 0;
            shownDone = 0;
            factSize.setText("\u2026");
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaDexSheet", "onRetryClick: caught Throwable", t);
            QuantaTelegram.SheetUi.log("DEBUG", "[dex_sheet] retry state failed: " + t);
        }
        retryDownload();
    }

    public static void init(String json) {
        QuantaClient.init(json);
    }

    private static int claimDownload() {
        if (!downloadRunning.compareAndSet(false, true)) return 0;
        int owner = nextDownloadOwner.incrementAndGet();
        downloadOwner.set(owner);
        QuantaClient.i("[dexsheet] download claimed owner=" + owner);
        return owner;
    }

    private static void releaseDownload(int owner, String reason) {
        if (downloadOwner.compareAndSet(owner, 0)) {
            downloadRunning.set(false);
            QuantaClient.i("[dexsheet] download released owner=" + owner
                + " reason=" + reason);
            String pending = pendingEnsureIconJson;
            if (pending != null) {
                pendingEnsureIconJson = null;
                boolean ready = QuantaDexLoader.isReady(QuantaClient.dex);
                QuantaClient.i("[dexsheet] pending ensure consumed ready="
                    + ready);
                if (!ready && !QuantaClient.closed) {
                    QuantaClient.newThread(new Runnable() {
                        public void run() {
                            ensure(pending);
                        }
                    }).start();
                }
            }
        } else {
            QuantaClient.i("[dexsheet] download release stale skipped owner=" + owner
                + " current=" + downloadOwner.get());
        }
    }

    public static void clear() {
        QuantaDexSheet sheet = activeSheet;
        activeSheet = null;
        int state = stateGeneration.incrementAndGet();
        currentGeneration.incrementAndGet();
        QuantaClient.i("[dexsheet] clear stateGen=" + state
            + " downloadOwner=" + downloadOwner.get());
        if (sheet != null) {
            QuantaClient.postTeardown(() -> {
                try { sheet.dismiss(); } catch (Throwable t) {
                    QuantaClient.e("[dexsheet] clear dismiss failed: " + t);
                }
            });
        }
    }

    public static void ensure(final String iconJson) {
        final int lifecycleGen = QuantaClient.lifecycleGeneration();
        final int stateGen = stateGeneration.get();
        String dex = QuantaClient.dex;
        if (QuantaDexLoader.isReady(dex) && QuantaDexLoader.cachedDecryptable()) {
            QuantaClient.d("[dexsheet] dex " + dex + " ready, no sheet");
            return;
        }
        if (QuantaDexLoader.isReady(dex)) {
            QuantaClient.e("[dexsheet] dex " + dex
                + " files ready but not decryptable, showing sheet");
        } else if (QuantaDexLoader.adoptIfMatchingState() != 0) {
            return;
        }
        QuantaClient.d("[dexsheet] showing sheet for dex " + dex);
        lastIconJson = iconJson == null ? "{}" : iconJson;
        if (blocked(false)) {
            pendingEnsureIconJson = lastIconJson;
            QuantaClient.i("[dexsheet] ensure queued pending reason=blocked");
            return;
        }
        for (int attempt = 0; attempt < 30; attempt++) {
            if (!QuantaClient.lifecycleCurrent(lifecycleGen)
                    || stateGen != stateGeneration.get()) {
                QuantaClient.i("[dexsheet] ensure stale skipped");
                return;
            }
            if (QuantaTelegram.SheetUi.hasFragment()) {
                break;
            }
            try {
                Thread.sleep(1000);
            } catch (Throwable t) {
                return;
            }
            if (attempt == 29) {
                QuantaClient.e("[dexsheet] no fragment after 30s, giving up until next start");
                return;
            }
        }
        if (!QuantaClient.lifecycleCurrent(lifecycleGen)
                || stateGen != stateGeneration.get()) {
            QuantaClient.i("[dexsheet] ensure show stale skipped");
            return;
        }
        QuantaClient.post(new Runnable() {
            public void run() {
                if (stateGen == stateGeneration.get()) showDexSheet(iconJson);
            }
        });
    }

    private static boolean blocked(boolean test) {
        try {
            if (blocksEnsure()) {
                if (test) {
                    QuantaClient.d("[dexsheet] test blocked by open sheet");
                } else {
                    QuantaClient.i("[dexsheet] blocked by open sheet, waiting for next trigger");
                }
                return true;
            }
        } catch (Throwable t) {
            QuantaClient.e("[dexsheet] " + (test ? "test " : "") + "blocksEnsure failed: " + t);
            return true;
        }
        return false;
    }

    private static String payload(String iconJson) throws Exception {
        JSONObject payload = new JSONObject();
        payload.put("title", QuantaClient.string("dex_setup_title", "Setting up Quanta"));
        payload.put("cancel", QuantaClient.string("cancel", "Cancel"));
        payload.put("retry", QuantaClient.string("dex_setup_retry", "Retry"));
        payload.put("version", QuantaClient.dex);
        JSONObject icon = new JSONObject(iconJson == null ? "{}" : iconJson);
        Iterator<String> keys = icon.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            payload.put(key, icon.opt(key));
        }
        return payload.toString();
    }

    private static void showDexSheet(String iconJson) {
        if (QuantaClient.closed) return;
        int owner = claimDownload();
        if (owner == 0) {
            pendingEnsureIconJson = iconJson == null ? "{}" : iconJson;
            QuantaClient.i("[dexsheet] ensure queued pending reason=claim"
                + " owner=" + downloadOwner.get());
            return;
        }
        QuantaDexLoader.resetDexDownloadCancel();
        try {
            int generation = show(payload(iconJson));
            if (generation != 0) {
                currentGeneration.set(generation);
                startDownload(generation, owner);
            } else {
                releaseDownload(owner, "show-zero");
                QuantaClient.d("[dexsheet] show returned 0, sheet already open");
            }
        } catch (Throwable t) {
            releaseDownload(owner, "show-failed");
            QuantaClient.e("[dexsheet] show failed: " + t);
        }
    }

    private static void startDownload(final int generation, final int owner) {
        try {
            QuantaClient.newThread(new Runnable() {
                public void run() {
                    try {
                        downloadInner(generation);
                    } finally {
                        releaseDownload(owner, "finished");
                    }
                }
            }).start();
        } catch (Throwable t) {
            releaseDownload(owner, "spawn-failed");
            QuantaClient.e("[dexsheet] download spawn failed: " + t);
        }
    }

    private static void retryDownload() {
        int owner = claimDownload();
        if (owner == 0) {
            pendingEnsureIconJson = lastIconJson;
            QuantaClient.i("[dexsheet] retry claim failed queued owner="
                + downloadOwner.get());
            return;
        }
        QuantaDexLoader.resetDexDownloadCancel();
        startDownload(currentGeneration.get(), owner);
    }

    public static void progress(long doneBytes, long total, String name,
            int doneFiles, int count) {
        if (QuantaClient.closed) {
            return;
        }
        updateUi(currentGeneration.get(), doneBytes, total, name == null ? "" : name,
            doneFiles, count);
    }

    private static void downloadInner(int generation) {
        final int lifecycleGen = QuantaClient.lifecycleGeneration();
        final int stateGen = stateGeneration.get();
        if (generation != currentGeneration.get()
                || !QuantaClient.lifecycleCurrent(lifecycleGen)) {
            QuantaClient.i("[dexsheet] download stale skipped generation=" + generation);
            return;
        }
        boolean ok;
        try {
            ok = QuantaDexLoader.ensureDownloadedState() != 0;
        } catch (Throwable t) {
            QuantaClient.w("[dexsheet] download error: " + t);
            ok = false;
        }
        if (!QuantaClient.lifecycleCurrent(lifecycleGen)
                || stateGen != stateGeneration.get()
                || generation != currentGeneration.get()) {
            QuantaClient.i("[dexsheet] download result stale skipped generation="
                + generation);
            return;
        }
        if (!ok) {
            QuantaDexLoader.notifyDexFailed("download failed");
            QuantaDexSheet sheet = activeSheet;
            if (sheet != null && sheet.dismissed) {
                QuantaClient.i("[dexsheet] failure bulletin shown"
                    + " cancelled=" + sheet.cancelled);
                QuantaClient.post(new Runnable() {
                    public void run() {
                        try {
                            QuantaClient.bulletin("error",
                                QuantaClient.string("dex_download_failed",
                                    "Download failed"));
                        } catch (Throwable t) {
                            QuantaClient.e("[dexsheet] failure bulletin"
                                + " failed: " + t);
                        }
                    }
                });
            }
        }
        if (ok) {
            try {
                QuantaClient.python("nativeSyncStore");
                QuantaClient.post(new Runnable() {
                    public void run() {
                        if (stateGen != stateGeneration.get()
                                || generation != currentGeneration.get()) return;
                        QuantaClient.pluginCall("teardownRestartItem");
                        QuantaClient.pluginCall("updateRestartItem");
                    }
                });
            } catch (Throwable t) {
                QuantaClient.e("[dexsheet] restart item refresh failed: " + t);
            }
        }
        boolean classesLoaded = false;
        if (ok) {
            try {
                classesLoaded = QuantaDexLoader.hasLoadedClass("plugins.dex",
                    "com.quanta.others.plugins.QuantaPluginList");
            } catch (Throwable ignored) {
                classesLoaded = false;
            }
        }
        downloadFinished(generation, ok, classesLoaded,
            ok ? "" : QuantaDexLoader.dexFailReason());
        if (ok) {
            QuantaDexLoader.qdexLog("[dex] server download success: dex "
                + QuantaClient.dex, false);
            bulletin("server download");
        }
    }

    public static void bulletin(final String source) {
        if (!bulletinPending.compareAndSet(false, true)) {
            QuantaDexLoader.qdexLog("[dex] imported bulletin already pending, ignoring "
                + source, false);
            return;
        }
        final int owner = nextBulletinOwner.incrementAndGet();
        bulletinOwner.set(owner);
        final int lifecycleGen = QuantaClient.lifecycleGeneration();
        final int gen = stateGeneration.get();
        QuantaDexLoader.qdexLog("[dex] successfully imported via " + source
            + ", bulletin queued owner=" + owner, false);
        try {
            QuantaClient.newThread(new Runnable() {
                public void run() {
                    try {
                        for (int attempt = 0; attempt < 120; attempt++) {
                            if (!QuantaClient.lifecycleCurrent(lifecycleGen)
                                    || gen != stateGeneration.get()) {
                                QuantaClient.i("[dexsheet] bulletin stale skipped owner=" + owner);
                                return;
                            }
                            try {
                                if (!isShowing()) break;
                            } catch (Throwable t) {
                                break;
                            }
                            try {
                                Thread.sleep(250);
                            } catch (Throwable t) {
                                break;
                            }
                        }
                        if (!QuantaClient.lifecycleCurrent(lifecycleGen)
                                || gen != stateGeneration.get()) return;
                        boolean posted = QuantaClient.post(new Runnable() {
                            public void run() {
                                if (gen == stateGeneration.get()) {
                                    showBulletin(owner);
                                } else if (bulletinOwner.compareAndSet(owner, 0)) {
                                    bulletinPending.set(false);
                                    QuantaClient.i("[dexsheet] bulletin stale skipped owner="
                                        + owner);
                                }
                            }
                        });
                        if (!posted && bulletinOwner.compareAndSet(owner, 0)) {
                            bulletinPending.set(false);
                            QuantaClient.i("[dexsheet] bulletin post rejected owner="
                                + owner);
                        }
                    } catch (Throwable t) {
                        if (bulletinOwner.compareAndSet(owner, 0)) {
                            bulletinPending.set(false);
                        }
                        QuantaClient.e("[dexsheet] bulletin wait failed owner="
                            + owner + ": " + t);
                    }
                }
            }).start();
        } catch (Throwable t) {
            if (bulletinOwner.compareAndSet(owner, 0)) bulletinPending.set(false);
            QuantaClient.e("[dexsheet] bulletin spawn failed: " + t);
        }
    }

    private static void showBulletin(int owner) {
        try {
            BaseFragment fragment = QuantaTelegram.SheetUi.lastFragment();
            Class<?> rawClass = Class.forName("org.telegram.messenger.R$raw");
            int icon = rawClass.getField("contact_check").getInt(null);
            Class<?> factoryClass = Class.forName(
                "org.telegram.ui.Components.BulletinFactory");
            Object factory = factoryClass.getMethod("of", BaseFragment.class)
                .invoke(null, fragment);
            Object bulletin = factory.getClass().getMethod("createSimpleBulletin",
                int.class, CharSequence.class, CharSequence.class, Runnable.class)
                .invoke(factory, Integer.valueOf(icon),
                    QuantaClient.string("dex_qdex_imported_title", "Dex successfully imported"),
                    QuantaClient.string("settings", "Settings"),
                    new Runnable() {
                        public void run() {
                            QuantaDexLoader.qdexLog(
                                "[dex] imported bulletin Settings tapped", false);
                            try {
                                QuantaClient.python("nativeOpenSettings", "");
                            } catch (Throwable t) {
                                QuantaDexLoader.qdexLog(
                                    "[dex] open settings from bulletin failed: " + t, true);
                            }
                        }
                    });
            bulletin.getClass().getMethod("show", boolean.class)
                .invoke(bulletin, Boolean.FALSE);
            QuantaDexLoader.qdexLog(
                "[dex] successfully imported bulletin shown bottom", false);
        } catch (Throwable t) {
            QuantaDexLoader.qdexLog("[dex] imported bulletin failed: " + t, true);
        } finally {
            if (bulletinOwner.compareAndSet(owner, 0)) {
                bulletinPending.set(false);
            }
        }
    }

    public static void test(final String iconJson) {
        final int lifecycleGen = QuantaClient.lifecycleGeneration();
        final int stateGen = stateGeneration.get();
        if (QuantaClient.closed || blocked(true)) {
            return;
        }
        QuantaClient.post(new Runnable() {
            public void run() {
                if (!QuantaClient.lifecycleCurrent(lifecycleGen)
                        || stateGen != stateGeneration.get()) {
                    return;
                }
                try {
                    final int generation = show(payload(iconJson));
                    if (generation != 0) {
                        QuantaClient.newThread(new Runnable() {
                            public void run() {
                                testRun(generation);
                            }
                        }).start();
                    } else {
                        QuantaClient.d("[dexsheet] test show returned 0, sheet already open");
                    }
                } catch (Throwable t) {
                    QuantaClient.e("[dexsheet] test show failed: " + t);
                }
            }
        });
    }

    private static void testRun(int generation) {
        String[] names = {"bookmarks-privacy.dex", "chat-features.dex", "runtime.dex",
            "extras.dex", "folders.dex", "gates.dex", "hooks.dex", "menu.dex",
            "permissions.dex", "plugins.dex", "previews.dex", "settings.dex"};
        long total = 1134802;
        int steps = 16;
        try {
            for (int step = 0; step <= steps; step++) {
                if (!isShowing()) {
                    return;
                }
                updateUi(generation, total * step / steps, total, "", 0, names.length);
                Thread.sleep(200);
            }
            Thread.sleep(800);
            for (int index = 0; index < names.length; index++) {
                if (!isShowing()) {
                    return;
                }
                updateUi(generation, total, total, names[index], index + 1, names.length);
                Thread.sleep(150);
            }
            for (int index = 0; index < 3; index++) {
                if (!isShowing()) {
                    return;
                }
                Thread.sleep(600);
            }
            if (!isShowing()) {
                return;
            }
            Thread.sleep(600);
            finishSheet();
        } catch (Throwable t) {
            QuantaClient.d("[dexsheet] test update failed: " + t);
        }
    }
}
