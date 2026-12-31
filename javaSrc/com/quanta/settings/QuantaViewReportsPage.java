package com.quanta.settings;

import android.animation.ValueAnimator;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.quanta.core.QuantaClient;
import com.quanta.core.QuantaLog;
import com.quanta.core.QuantaServerConfig;
import com.quanta.core.QuantaStrings;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.FlickerLoadingView;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.ViewPagerFixed;

import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.lang.ref.WeakReference;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

// View Reports: status pages swipe below the exact client folder
// component (FilterTabsView match-parent, as DialogsActivity adds it),
// folders only, plus ViewPagerFixed. Report a bug is the floating
// pill from PluginsActivity's Plugin Catalog button.
// Reports are cached on
// first open; later opens show the cache instantly and fetch only the
// delta (new or status-changed reports) from the server.
public class QuantaViewReportsPage extends QuantaNativeSettings {

    private static final String[] FILTERS =
        {"all", "open", "fixed", "closed", "duplicate"};
    private static final String[][] FILTER_LABELS = {
        {"view_reports_all", "All"},
        {"view_reports_open", "Open"},
        {"view_reports_fixed", "Fixed"},
        {"view_reports_closed", "Closed"},
        {"view_reports_duplicate", "Duplicate"}};

    private JSONArray reports;
    private boolean loading;
    private boolean failed;
    private boolean badgeCleared;
    private String loadedAccountKey;
    private int currentPage;
    private Object tabs;
    private boolean tabsPopulated;
    private boolean glassCaptureRegistered;
    private int topPad;
    private int tabsHeightDp = 50;
    private View reportPill;
    private boolean pillShown = true;
    private boolean destroyed;
    private final HashMap<String, java.lang.reflect.Method> tabsMethodCache =
        new HashMap<String, java.lang.reflect.Method>();
    private final HashSet<View> glassScrolledViews = new HashSet<View>();
    private ViewPagerFixed pager;
    private final RecyclerListView[] pageLists =
        new RecyclerListView[FILTERS.length];
    private final ReportsAdapter[] pageAdapters =
        new ReportsAdapter[FILTERS.length];
    // One recycled pool for all five pages: only visible cards are
    // ever created (~6-8), however many reports exist.
    private final RecyclerView.RecycledViewPool cardPool =
        new RecyclerView.RecycledViewPool();
    private final HashSet<String> expandedKeys = new HashSet<String>();
    private Snapshot snapshot;
    private final boolean[] dirtyPages = new boolean[FILTERS.length];
    private int cardsCreated;
    private int cardsBound;
    private long createStartNs;
    private static volatile long tapNs;
    private static volatile Snapshot sharedSnapshot;
    private static final Object snapshotLock = new Object();
    private static final ArrayList<Runnable> snapshotWarmWaiters =
        new ArrayList<Runnable>();
    private static boolean snapshotWarming;
    private static volatile java.lang.reflect.Method captureMethod;

    static void markTap() {
        tapNs = System.nanoTime();
    }

    // One parsed snapshot shared by the Others row, prefetch and the
    // fragment: cache JSON is parsed once, sigs/page rows and
    // card strings are precomputed once, never per open or per bind.
    private static class Row {
        JSONObject report;
        String key;
        String sig;
        String meta;
        String reportedDate;
        String seenDate;
    }

    private static class Snapshot {
        String account;
        String raw;
        String buildWord;
        JSONArray reports;
        ArrayList<Row>[] pages;
    }

    private static Snapshot buildSnapshot(String account, String raw,
            JSONArray reports) {
        long start = System.nanoTime();
        Snapshot snap = new Snapshot();
        snap.account = account;
        snap.raw = raw;
        snap.buildWord = QuantaStrings.get("view_reports_build", "Build");
        snap.reports = reports;
        snap.pages = new ArrayList[FILTERS.length];
        for (int i = 0; i < FILTERS.length; i++) {
            snap.pages[i] = new ArrayList<Row>();
        }
        SimpleDateFormat metaFormat = new SimpleDateFormat(
            "d MMM yyyy \u00b7 h:mm a", Locale.US);
        SimpleDateFormat shortFormat = new SimpleDateFormat(
            "d MMM, h:mm a", Locale.US);
        if (reports != null) {
            for (int i = 0; i < reports.length(); i++) {
                JSONObject report = reports.optJSONObject(i);
                if (report == null) {
                    continue;
                }
                Row row = new Row();
                row.report = report;
                row.key = keyOf(report);
                row.sig = cardSigOf(report);
                StringBuilder meta = new StringBuilder(metaFormat.format(
                    new Date(report.optLong("created_at") * 1000L)));
                if (report.optString("build").length() > 0) {
                    meta.append("  \u00b7  ").append(snap.buildWord)
                        .append(' ').append(report.optString("build"));
                }
                String client = clientLabel(report.optString("app"));
                if (client.length() > 0) {
                    meta.append("  \u00b7  ").append(client);
                }
                row.meta = meta.toString();
                row.reportedDate = shortFormat.format(
                    new Date(report.optLong("created_at") * 1000L));
                long seenAt = report.optLong("seen_at");
                row.seenDate = seenAt > 0 ? shortFormat.format(
                    new Date(seenAt * 1000L)) : "";
                snap.pages[0].add(row);
                snap.pages[pageOf(report.optString("status"))].add(row);
            }
        }
        QuantaLog.i("QuantaNative", "[viewreports] snapshot built count="
            + (reports == null ? 0 : reports.length()) + " ms="
            + (System.nanoTime() - start) / 1000000L);
        return snap;
    }

    private static Snapshot sharedSnapshotFor(Context ctx, String account) {
        String raw = ctx.getSharedPreferences("quanta_config",
            Context.MODE_PRIVATE).getString(cacheKeyFor(account), null);
        Snapshot shared = sharedSnapshot;
        return shared != null && account.equals(shared.account)
                && (raw == null ? shared.raw == null
                    : raw.equals(shared.raw))
                && QuantaStrings.get("view_reports_build", "Build")
                    .equals(shared.buildWord) ? shared : null;
    }

    private static Snapshot snapshotFor(Context ctx, String account) {
        Snapshot shared = sharedSnapshotFor(ctx, account);
        if (shared != null) {
            return shared;
        }
        synchronized (snapshotLock) {
            shared = sharedSnapshotFor(ctx, account);
            if (shared != null) {
                return shared;
            }
            String raw = ctx.getSharedPreferences("quanta_config",
                Context.MODE_PRIVATE).getString(cacheKeyFor(account), null);
            JSONArray reports = null;
            if (raw != null && raw.length() > 0) {
                try {
                    reports = new JSONArray(raw);
                } catch (Throwable t) {
                    QuantaLog.w("QuantaNative",
                        "[viewreports] snapshot parse failed", t);
                    raw = null;
                }
            }
            Snapshot snap = buildSnapshot(account, raw, reports);
            sharedSnapshot = snap;
            return snap;
        }
    }

    private static void warmSnapshot(final Context ctx,
            final String account, Runnable onReady) {
        synchronized (snapshotWarmWaiters) {
            if (onReady != null) {
                snapshotWarmWaiters.add(onReady);
            }
            if (snapshotWarming) {
                return;
            }
            snapshotWarming = true;
        }
        QuantaLog.i("QuantaNative", "[viewreports] snapshot warm start");
        final Context app = ctx.getApplicationContext();
        QuantaClient.newThread(new Runnable() {
            @Override
            public void run() {
                try {
                    snapshotFor(app, account);
                } catch (Throwable t) {
                    QuantaLog.w("QuantaNative",
                        "[viewreports] snapshot warm failed", t);
                }
                ArrayList<Runnable> waiters;
                synchronized (snapshotWarmWaiters) {
                    snapshotWarming = false;
                    waiters = new ArrayList<Runnable>(snapshotWarmWaiters);
                    snapshotWarmWaiters.clear();
                }
                for (Runnable waiter : waiters) {
                    QuantaClient.post(waiter);
                }
            }
        }).start();
    }

    @Override
    public String getTitle() {
        return QuantaStrings.get("view_reports", "View Reports");
    }

    private int d(float v) {
        return dp(getParentActivity(), v);
    }

    private TextView text(String value, int size, String color, boolean bold) {
        TextView view = new TextView(getParentActivity());
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
        view.setTextColor(themeColor(color));
        view.setIncludeFontPadding(false);
        if (bold) {
            try {
                view.setTypeface(org.telegram.messenger.AndroidUtilities.bold());
            } catch (Throwable t) {
                view.setTypeface(Typeface.DEFAULT_BOLD);
            }
        }
        return view;
    }

    private GradientDrawable round(String colorKey, float radius) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(themeColor(colorKey));
        bg.setCornerRadius(d(radius));
        return bg;
    }

    private LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    // ---------- cache + delta load ----------

    private SharedPreferences prefs() {
        Context ctx = getParentActivity();
        return ctx == null ? null
            : ctx.getSharedPreferences("quanta_config", Context.MODE_PRIVATE);
    }

    // Per-account cache: QNT code is install-wide, so keying cache by
    // QNT alone served the previous account's list after a switch and
    // delta merge never replaced it. Account identity stays local
    // (hashed), never sent to the server.
    static String accountKey() {
        try {
            Class<?> userConfig = Class.forName(
                "org.telegram.messenger.UserConfig");
            int account = userConfig.getField("selectedAccount")
                .getInt(null);
            Object config = userConfig.getMethod("getInstance", int.class)
                .invoke(null, account);
            Object userId = config.getClass()
                .getMethod("getClientUserId").invoke(config);
            return account + "-"
                + Integer.toHexString(String.valueOf(userId).hashCode());
        } catch (Throwable t) {
            QuantaLog.e("QuantaNative",
                "[viewreports] account key failed", t);
            return "unknown";
        }
    }

    private String cacheKey() {
        return cacheKeyFor(accountKey());
    }

    private static String cacheKeyFor(String account) {
        String code = QuantaServerConfig.quantaId();
        // cache2: pre-account-scope caches hold the install-wide list
        // under every account key; never read them again.
        return "view_reports_cache2_" + (code == null ? "none" : code)
            + "_" + account;
    }

    // Latest report from cache for the Others row pill; null when no
    // reports cached yet. Reports are stored newest first.
    static JSONObject latestCached(Context ctx) {
        try {
            String account = accountKey();
            Snapshot snap = sharedSnapshotFor(ctx, account);
            if (snap != null) {
                return snap.reports != null && snap.reports.length() > 0
                    ? snap.reports.optJSONObject(0) : null;
            }
            String raw = ctx.getSharedPreferences("quanta_config",
                Context.MODE_PRIVATE).getString(cacheKeyFor(account), null);
            warmSnapshot(ctx, account, null);
            if (raw == null || raw.length() == 0) {
                return null;
            }
            org.json.JSONTokener tokener = new org.json.JSONTokener(raw);
            if (tokener.nextClean() != '[') {
                return null;
            }
            char next = tokener.nextClean();
            if (next == ']') {
                return null;
            }
            tokener.back();
            Object first = tokener.nextValue();
            return first instanceof JSONObject ? (JSONObject) first : null;
        } catch (Throwable t) {
            QuantaLog.w("QuantaNative",
                "[viewreports] latest cache read failed", t);
        }
        return null;
    }

    // Delta prefetch before the fragment opens: Others page shows the
    // cached latest status instantly, this updates cache + row pill in
    // the background so tapping opens from fresh cache, no freeze.
    static void prefetch(final Context ctx, final Runnable onUpdate) {
        final String account = accountKey();
        final String key = cacheKeyFor(account);
        QuantaLog.i("QuantaNative", "[viewreports] prefetch start");
        QuantaClient.newThread(new Runnable() {
            @Override
            public void run() {
                try {
                    Snapshot base = snapshotFor(ctx, account);
                    MergeResult result = fetchReports(base.reports, account);
                    if (result.changed > 0) {
                        ctx.getSharedPreferences("quanta_config",
                            Context.MODE_PRIVATE).edit()
                            .putString(key, result.cache).apply();
                    }
                    QuantaLog.i("QuantaNative",
                        "[viewreports] prefetch success changed="
                            + result.changed + " total="
                            + result.reports.length());
                    if (result.changed > 0 && onUpdate != null
                            && account.equals(accountKey())) {
                        QuantaClient.post(onUpdate);
                    }
                } catch (Throwable t) {
                    QuantaLog.w("QuantaNative",
                        "[viewreports] prefetch failed", t);
                }
            }
        }).start();
    }

    @Override
    public void onResume() {
        super.onResume();
        String key = accountKey();
        if (loadedAccountKey != null && !loadedAccountKey.equals(key)) {
            QuantaLog.i("QuantaNative",
                "[viewreports] account switched, full refresh");
            reports = null;
            snapshot = null;
            failed = false;
            loadCache();
            loadedAccountKey = key;
            syncTabs();
            updatePages();
            load();
        }
    }

    @Override
    public void onFragmentDestroy() {
        destroyed = true;
        if (reportPill != null) {
            reportPill.animate().cancel();
        }
        int cardsCancelled = 0;
        for (RecyclerListView list : pageLists) {
            if (list == null) {
                continue;
            }
            for (int i = 0; i < list.getChildCount(); i++) {
                RecyclerView.ViewHolder holder =
                    list.getChildViewHolder(list.getChildAt(i));
                if (holder instanceof Holder
                        && ((Holder) holder).animator != null) {
                    ((Holder) holder).stopAnimator();
                    cardsCancelled++;
                }
            }
        }
        QuantaLog.i("QuantaNative",
            "[viewreports] fragment destroy pending cancelled cards="
                + cardsCancelled);
        super.onFragmentDestroy();
    }

    private void loadCache() {
        try {
            Context ctx = getParentActivity();
            if (ctx == null) {
                return;
            }
            String account = accountKey();
            Snapshot snap = sharedSnapshotFor(ctx, account);
            if (snap == null) {
                reports = null;
                snapshot = null;
                QuantaLog.i("QuantaNative",
                    "[viewreports] cache snapshot warming");
                loadCacheAsync(ctx.getApplicationContext(), account);
                return;
            }
            snapshot = snap;
            reports = snap.reports;
            if (reports != null) {
                QuantaLog.i("QuantaNative",
                    "[viewreports] cache hit count=" + reports.length());
            }
        } catch (Throwable t) {
            QuantaLog.e("QuantaNative", "[viewreports] cache read failed", t);
            reports = null;
            snapshot = null;
        }
    }

    private void loadCacheAsync(final Context ctx, final String account) {
        warmSnapshot(ctx, account, new Runnable() {
            @Override
            public void run() {
                applyWarmSnapshot(ctx, account);
            }
        });
    }

    private void applyWarmSnapshot(Context ctx, String account) {
        if (destroyed || reports != null
                || !account.equals(accountKey())) {
            QuantaLog.i("QuantaNative",
                "[viewreports] warm snapshot dropped destroyed=" + destroyed
                    + " cached=" + (reports != null));
            return;
        }
        Snapshot snap = sharedSnapshot;
        if (snap == null || !account.equals(snap.account)) {
            loadCacheAsync(ctx, account);
            return;
        }
        snapshot = snap;
        reports = snap.reports;
        if (reports != null) {
            QuantaLog.i("QuantaNative",
                "[viewreports] cache hit count=" + reports.length());
        }
        syncTabs();
        updatePages();
    }

    private void saveCache(String key, String value) {
        try {
            SharedPreferences prefs = prefs();
            if (prefs != null && value != null) {
                prefs.edit().putString(key, value).apply();
            }
        } catch (Throwable t) {
            QuantaLog.e("QuantaNative", "[viewreports] cache save failed", t);
        }
    }

    private static int pageOf(String status) {
        for (int i = 1; i < FILTERS.length; i++) {
            if (FILTERS[i].equals(status)) {
                return i;
            }
        }
        return 1;
    }

    private static String cardSigOf(JSONObject report) {
        return sigOf(report) + "|" + report.optString("title").hashCode()
            + "|" + report.optString("detail").hashCode()
            + "|" + report.optString("build")
            + "|" + report.optString("app").hashCode()
            + "|" + report.optBoolean("manual")
            + "|" + report.optString("close_reason").hashCode();
    }

    private static class MergeResult {
        JSONArray reports;
        Snapshot snapshot;
        boolean[] pages = new boolean[FILTERS.length];
        int changed;
        boolean delta;
        String cache;
        long fetchMs;
        long parseMs;
        long mergeMs;
    }

    private static String keyOf(JSONObject report) {
        return report.optString("code") + ":"
            + (report.optBoolean("duplicate") ? "dup" : "own");
    }

    private static String sigOf(JSONObject report) {
        return report.optString("status") + "|"
            + report.optString("parent_status") + "|"
            + report.optInt("affected", 1) + "|"
            + report.optLong("created_at") + "|"
            + report.optLong("seen_at");
    }

    void refresh() {
        QuantaLog.i("QuantaNative", "[viewreports] refresh tapped");
        load();
    }

    // Network + merge on a background thread; delta when a snapshot
    // exists, full list otherwise. Shared by load() and prefetch().
    private static MergeResult fetchReports(JSONArray snapshot,
            String account) throws Exception {
        long fetchStart = System.nanoTime();
        boolean delta = snapshot != null;
        String code = QuantaServerConfig.quantaId();
        if (code == null || QuantaClient.bugEndpoint.length() == 0) {
            throw new IllegalStateException("no identity or endpoint");
        }
        // Account scope: QNT is install-wide, so the server first
        // issues a one-time qv1_ token; silently inline-querying the
        // bot with it lets Telegram authenticate the current account,
        // and only that account's reports come back. No Telegram ID
        // is ever sent by the plugin.
        JSONObject response = null;
        long parseStart = fetchStart;
        String viewToken = "";
        for (int attempt = 0; attempt < 6; attempt++) {
            HttpURLConnection connection =
                QuantaClient.open(QuantaClient.bugEndpoint + "/mine");
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(15000);
            connection.setRequestProperty("Content-Type",
                "application/json");
            connection.setDoOutput(true);
            JSONObject body = new JSONObject();
            body.put("qnt_code", code);
            body.put("account_scope", true);
            if (viewToken.length() > 0) {
                body.put("view_token", viewToken);
            }
            if (delta) {
                JSONObject known = new JSONObject();
                for (int i = 0; i < snapshot.length(); i++) {
                    JSONObject report = snapshot.optJSONObject(i);
                    if (report != null) {
                        known.put(keyOf(report), sigOf(report));
                    }
                }
                body.put("known", known);
            }
            OutputStream out = connection.getOutputStream();
            out.write(body.toString().getBytes(StandardCharsets.UTF_8));
            out.close();
            int status = connection.getResponseCode();
            BufferedReader reader = new BufferedReader(
                new InputStreamReader(status >= 400
                    ? connection.getErrorStream()
                    : connection.getInputStream(), StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
            reader.close();
            if (status != 200) {
                throw new IllegalStateException("http " + status);
            }
            parseStart = System.nanoTime();
            response = new JSONObject(sb.toString());
            if (!response.optBoolean("need_bind")) {
                break;
            }
            String token = response.optString("view_token", "");
            if (token.length() > 0) {
                viewToken = token;
                int slot = 0;
                try {
                    slot = Integer.parseInt(
                        account.split("-")[0]);
                } catch (Throwable ignored) {
                }
                QuantaLog.i("QuantaNative",
                    "[viewreports] account bind start slot=" + slot);
                String bind = com.quanta.core.QuantaTelegram.BotStart
                    .inlineBind(slot, viewToken);
                QuantaLog.i("QuantaNative",
                    "[viewreports] account bind " + bind);
                if (!"ok".equals(bind)) {
                    throw new IllegalStateException(
                        "account bind " + bind);
                }
            } else {
                // Webhook bind may lag the inline answer; retry the
                // same token briefly instead of re-binding.
                Thread.sleep(700);
            }
            response = null;
        }
        if (response == null) {
            throw new IllegalStateException("account bind pending");
        }
        long mergeStart = System.nanoTime();
        MergeResult result = merge(response, snapshot);
        result.fetchMs = (parseStart - fetchStart) / 1000000L;
        result.parseMs = (mergeStart - parseStart) / 1000000L;
        result.mergeMs = (System.nanoTime() - mergeStart) / 1000000L;
        // Parsed snapshot built here, off the main thread, and shared
        // so the fragment/Others row never re-parse the cache JSON.
        if (result.changed > 0) {
            result.snapshot = buildSnapshot(account, result.cache,
                result.reports);
            sharedSnapshot = result.snapshot;
        }
        return result;
    }

    private void load() {
        if (loading || collectingSearch) {
            return;
        }
        loading = true;
        final JSONArray baseReports = reports;
        final boolean delta = baseReports != null;
        final String loadAccountKey = accountKey();
        final String loadCacheKey = cacheKey();
        QuantaLog.i("QuantaNative", "[viewreports] load start delta=" + delta);
        QuantaClient.newThread(new Runnable() {
            @Override
            public void run() {
                MergeResult result = null;
                try {
                    result = fetchReports(baseReports, loadAccountKey);
                    if (result.changed > 0) {
                        saveCache(loadCacheKey, result.cache);
                    }
                } catch (Throwable t) {
                    QuantaLog.w("QuantaNative", "[viewreports] load failed", t);
                }
                final MergeResult loaded = result;
                QuantaClient.post(new Runnable() {
                    @Override
                    public void run() {
                        loading = false;
                        if (destroyed) {
                            QuantaLog.i("QuantaNative",
                                "[viewreports] load dropped reason=destroy");
                            return;
                        }
                        if (!loadAccountKey.equals(accountKey())) {
                            QuantaLog.i("QuantaNative",
                                "[viewreports] load dropped account switched");
                            return;
                        }
                        if (loaded == null) {
                            failed = reports == null;
                            if (reports == null) {
                                reports = new JSONArray();
                                snapshot = buildSnapshot(loadAccountKey,
                                    null, reports);
                            }
                            QuantaLog.i("QuantaNative",
                                "[viewreports] load failed cached="
                                    + reports.length());
                            if (getParentActivity() != null) {
                                syncTabs();
                                updatePages();
                            }
                            return;
                        }
                        failed = false;
                        QuantaLog.i("QuantaNative",
                            "[viewreports] load success delta=" + loaded.delta
                                + " changed=" + loaded.changed
                                + " total=" + loaded.reports.length()
                                + " fetch_ms=" + loaded.fetchMs
                                + " parse_ms=" + loaded.parseMs
                                + " merge_ms=" + loaded.mergeMs);
                        if (loaded.delta && loaded.changed == 0) {
                            QuantaLog.i("QuantaNative",
                                "[viewreports] render skipped no changes");
                            return;
                        }
                        if (getParentActivity() == null) {
                            return;
                        }
                        long renderStart = System.nanoTime();
                        reports = loaded.reports;
                        if (loaded.snapshot != null) {
                            snapshot = loaded.snapshot;
                        }
                        cardsCreated = 0;
                        cardsBound = 0;
                        if (!tabsPopulated) {
                            syncTabs();
                        }
                        updatePages(loaded.pages);
                        QuantaLog.i("QuantaNative",
                            "[viewreports] render_ms="
                                + (System.nanoTime() - renderStart)
                                    / 1000000L
                                + " cards_created=" + cardsCreated
                                + " cards_bound=" + cardsBound);
                    }
                });
            }
        }).start();
    }

    // Background only: diffs incoming against the snapshot and reports
    // exactly which pages need a re-render.
    private static MergeResult merge(JSONObject response, JSONArray snapshot) {
        MergeResult result = new MergeResult();
        JSONArray incoming = response.optJSONArray("reports");
        if (incoming == null) {
            incoming = new JSONArray();
        }
        result.delta = response.optBoolean("delta") && snapshot != null;
        if (!result.delta) {
            result.reports = incoming;
            result.changed = incoming.length();
            for (int i = 0; i < result.pages.length; i++) {
                result.pages[i] = true;
            }
        } else {
            HashMap<String, JSONObject> byKey =
                new HashMap<String, JSONObject>();
            for (int i = 0; i < snapshot.length(); i++) {
                JSONObject report = snapshot.optJSONObject(i);
                if (report != null) {
                    byKey.put(keyOf(report), report);
                }
            }
            for (int i = 0; i < incoming.length(); i++) {
                JSONObject report = incoming.optJSONObject(i);
                if (report == null) {
                    continue;
                }
                JSONObject old = byKey.put(keyOf(report), report);
                result.changed++;
                result.pages[0] = true;
                result.pages[pageOf(report.optString("status"))] = true;
                if (old != null) {
                    result.pages[pageOf(old.optString("status"))] = true;
                }
            }
            JSONArray removed = response.optJSONArray("removed");
            if (removed != null) {
                for (int i = 0; i < removed.length(); i++) {
                    JSONObject old = byKey.remove(removed.optString(i));
                    if (old != null) {
                        result.changed++;
                        result.pages[0] = true;
                        result.pages[pageOf(
                            old.optString("status"))] = true;
                    }
                }
            }
            if (result.changed == 0) {
                result.reports = snapshot;
                return result;
            }
            ArrayList<JSONObject> all =
                new ArrayList<JSONObject>(byKey.values());
            Collections.sort(all, new Comparator<JSONObject>() {
                @Override
                public int compare(JSONObject a, JSONObject b) {
                    return Long.compare(b.optLong("created_at"),
                        a.optLong("created_at"));
                }
            });
            result.reports = new JSONArray();
            for (JSONObject report : all) {
                result.reports.put(report);
            }
        }
        result.cache = result.reports.toString();
        return result;
    }

    // ---------- layout: native pills + swipe pages ----------

    @Override
    public View createView(Context context) {
        destroyed = false;
        createStartNs = System.nanoTime();
        long superStart = createStartNs;
        View root = super.createView(context);
        long superMs = (System.nanoTime() - superStart) / 1000000L;
        try {
            if (!badgeCleared && !collectingSearch) {
                badgeCleared = true;
                if (!QuantaNewBadge.isSeen(context,
                        QuantaNewBadge.VIEW_REPORTS)) {
                    QuantaLog.i("QuantaNative",
                        "[viewreports] NEW badge cleared on page open");
                }
                QuantaNewBadge.hideNew(context, QuantaNewBadge.VIEW_REPORTS);
            }
            long cacheStart = System.nanoTime();
            loadCache();
            long cacheMs = (System.nanoTime() - cacheStart) / 1000000L;
            loadedAccountKey = accountKey();
            Object baseList = resolveListView();
            if (baseList instanceof View
                    && ((View) baseList).getParent() instanceof ViewGroup) {
                ViewGroup parent = (ViewGroup) ((View) baseList).getParent();
                topPad = ((View) baseList).getPaddingTop();
                ((View) baseList).setVisibility(View.GONE);
                LinearLayout container = new LinearLayout(context);
                container.setOrientation(LinearLayout.VERTICAL);
                container.setPadding(0, 0, 0, 0);
                container.setBackgroundColor(
                    themeColor("key_windowBackgroundGray"));
                long tabsStart = System.nanoTime();
                tabs = createTabsView(context);
                if (tabs instanceof View) {
                    tabsCall("setUnreadOnlyBannerVisible",
                        new Class<?>[]{boolean.class, boolean.class},
                        false, false);
                }
                long tabsMs = (System.nanoTime() - tabsStart) / 1000000L;
                FrameLayout body = new FrameLayout(context);
                long pagerStart = System.nanoTime();
                pager = new ViewPagerFixed(context) {
                    @Override
                    public void onTabAnimationUpdate(boolean manual) {
                        syncTabsSelection(getPositionAnimated());
                        int page = Math.round(getPositionAnimated());
                        if (page != currentPage) {
                            currentPage = page;
                            ensurePageFresh(page);
                            QuantaLog.i("QuantaNative",
                                "[viewreports] page swiped page="
                                    + FILTERS[page]);
                        }
                    }
                };
                pager.setAdapter(new ViewPagerFixed.Adapter() {
                    @Override
                    public int getItemCount() {
                        return FILTERS.length;
                    }

                    @Override
                    public int getItemViewType(int position) {
                        return position;
                    }

                    @Override
                    public View createView(int viewType) {
                        FrameLayout page = new FrameLayout(context);
                        page.setBackgroundColor(
                            themeColor("key_windowBackgroundGray"));
                        RecyclerListView list = buildPageList(viewType);
                        page.addView(list, new FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            FrameLayout.LayoutParams.MATCH_PARENT));
                        pageLists[viewType] = list;
                        // Late-created pages must join glass capture too.
                        if (glassCaptureRegistered) {
                            syncGlassCapture(container);
                        }
                        return page;
                    }

                    @Override
                    public void bindView(View view, int position, int viewType) {
                    }
                });
                body.addView(pager, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT));
                // Exact Plugin pills geometry (QuantaPills): wrap
                // 12dp side margins, FilterTabsView 50dp, folders
                // only, no banner row.
                if (tabs instanceof View) {
                    FrameLayout.LayoutParams scrollParams =
                        new FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            d(tabsHeightDp),
                            Gravity.TOP);
                    scrollParams.leftMargin = d(12);
                    scrollParams.rightMargin = d(12);
                    scrollParams.topMargin = topPad;
                    applyTabsBackground((View) tabs);
                    body.addView((View) tabs, scrollParams);
                }
                createReportPill(body, context);
                container.addView(body, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.MATCH_PARENT, 1f));
                parent.addView(container, 0);
                // Native glass registration, synchronously in
                // createView like BaseFragment.performCreateViewImpl /
                // BasePreferencesActivity: setViews + setCapture
                // before first frame, not posted after it.
                syncGlassCapture(container);
                long headerStart = System.nanoTime();
                syncTabs();
                long headerMs =
                    (System.nanoTime() - headerStart) / 1000000L;
                long pagerMs = (System.nanoTime() - pagerStart) / 1000000L
                    - headerMs;
                QuantaLog.i("QuantaNative",
                    "[viewreports] create_ms super=" + superMs
                        + " cache=" + cacheMs + " tabs=" + tabsMs
                        + " pager=" + pagerMs + " header=" + headerMs
                        + " total=" + (System.nanoTime() - createStartNs)
                            / 1000000L
                        + " since_tap_ms=" + (tapNs == 0 ? -1
                            : (System.nanoTime() - tapNs) / 1000000L)
                        + " cards_created=" + cardsCreated);
                container.getViewTreeObserver().addOnPreDrawListener(
                    new android.view.ViewTreeObserver.OnPreDrawListener() {
                        @Override
                        public boolean onPreDraw() {
                            container.getViewTreeObserver()
                                .removeOnPreDrawListener(this);
                            QuantaLog.i("QuantaNative",
                                "[viewreports] first_frame_ms="
                                    + (System.nanoTime() - createStartNs)
                                        / 1000000L
                                    + " cards_created=" + cardsCreated
                                    + " cards_bound=" + cardsBound);
                            return true;
                        }
                    });
                load();
            }
        } catch (Throwable t) {
            QuantaLog.e("QuantaNative", "[viewreports] pager failed", t);
        }
        return root;
    }

    private RecyclerListView buildPageList(final int page) {
        RecyclerListView list = new RecyclerListView(getParentActivity());
        list.setLayoutManager(new LinearLayoutManager(getParentActivity()));
        list.setRecycledViewPool(cardPool);
        list.setItemAnimator(null);
        ReportsAdapter adapter = new ReportsAdapter(page);
        pageAdapters[page] = adapter;
        list.setAdapter(adapter);
        adapter.submit(true);
        list.setSections();
        list.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(RecyclerView rv, int dx, int dy) {
                if (dy != 0) {
                    setPillShown(dy < 0 || !rv.canScrollVertically(1));
                }
            }
        });
        list.setClipToPadding(false);
        list.setPadding(0, topPad + d(tabsHeightDp + 7), 0, d(76));
        return list;
    }

    @Override
    protected void adapterUpdate(boolean animate) {
        syncTabs();
        updatePages();
    }

    private void updatePages() {
        boolean[] all = new boolean[FILTERS.length];
        java.util.Arrays.fill(all, true);
        updatePages(all);
    }

    private void updatePages(boolean[] pages) {
        for (int i = 0; i < pageLists.length; i++) {
            if (!pages[i]) {
                continue;
            }
            if (Math.abs(i - currentPage) > 1) {
                dirtyPages[i] = true;
                continue;
            }
            updatePage(i);
        }
    }

    private void updatePage(int page) {
        dirtyPages[page] = false;
        try {
            if (pageAdapters[page] != null) {
                pageAdapters[page].submit(false);
            }
        } catch (Throwable t) {
            QuantaLog.e("QuantaNative",
                "[viewreports] page update failed", t);
        }
    }

    private void ensurePageFresh(int page) {
        if (page >= 0 && page < FILTERS.length && dirtyPages[page]) {
            QuantaLog.i("QuantaNative",
                "[viewreports] dirty page render page=" + FILTERS[page]);
            updatePage(page);
        }
    }

    private void syncTabs() {
        if (tabs != null && !tabsPopulated) {
            populateTabs();
        }
    }

    // Exact chat-folder pills: native FilterTabsView, titles only,
    // action-bar tab colours, fill width, liquid-glass blurred
    // background (radius 18, padding 6.666, as DialogsActivity builds
    // it), 7dp vertical padding. No solid background.
    private Object createTabsView(Context context) {
        try {
            Class<?> cls = Class.forName(
                "org.telegram.ui.Components.FilterTabsView");
            Class<?> rpClass = Class.forName(
                "org.telegram.ui.ActionBar.Theme$ResourcesProvider");
            Object view = cls.getConstructor(Context.class, rpClass)
                .newInstance(context, null);
            cls.getMethod("setDelegate", Class.forName(
                "org.telegram.ui.Components.FilterTabsView"
                    + "$FilterTabsViewDelegate"))
                .invoke(view, tabsDelegate());
            try {
                Class<?> modeClass = Class.forName(
                    "com.exteragram.messenger.TabIconsMode");
                Object titlesOnly = modeClass.getField("TITLES_ONLY")
                    .get(null);
                cls.getMethod("setForcedTabIcons", modeClass)
                    .invoke(view, titlesOnly);
            } catch (Throwable t) {
                QuantaLog.w("QuantaNative",
                    "[viewreports] tabs titles-only failed", t);
            }
            try {
                cls.getMethod("setColors", int.class, int.class,
                    int.class, int.class, int.class).invoke(view,
                    Theme.class.getField("key_actionBarTabLine").getInt(null),
                    Theme.class.getField("key_actionBarTabActiveText")
                        .getInt(null),
                    Theme.class.getField("key_actionBarTabUnactiveText")
                        .getInt(null),
                    Theme.class.getField("key_actionBarTabSelector")
                        .getInt(null),
                    Theme.class.getField("key_actionBarDefault")
                        .getInt(null));
            } catch (Throwable t) {
                QuantaLog.w("QuantaNative",
                    "[viewreports] tabs colors failed", t);
            }
            try {
                cls.getMethod("setFillWidth", boolean.class)
                    .invoke(view, true);
            } catch (Throwable t) {
                try {
                    java.lang.reflect.Field fill =
                        findField(cls, "fillWidth");
                    if (fill == null) {
                        throw t;
                    }
                    fill.setBoolean(view, true);
                } catch (Throwable t2) {
                    QuantaLog.w("QuantaNative",
                        "[viewreports] tabs fillWidth failed", t2);
                }
            }
            detachNativeDrag(view);
            ((View) view).setPadding(0, d(7), 0, d(7));
            ((View) view).setVisibility(View.VISIBLE);
            QuantaLog.i("QuantaNative", "[viewreports] tabs created");
            return view;
        } catch (Throwable t) {
            QuantaLog.e("QuantaNative", "[viewreports] tabs failed", t);
            return null;
        }
    }


    // Exact Plugin Catalog floating pill (PluginsActivity):
    // ProfileActivity.Button2 (padding 11) with blurred background
    // radius 22 / padding 8, inner ButtonWithCounterView wrap
    // content, padding 16, round radius 19, icon span + text,
    // height 60 bottom-centre, ScaleStateListAnimator .02/1.2,
    // hides on scroll down / shows on scroll up (380ms quint).
    // Reflective so AyuGram's older base degrades with a log
    // instead of a class-load crash.
    private void createReportPill(FrameLayout body, Context context) {
        try {
            String title = QuantaStrings.get("report_bug_short",
                "Report bug");
            android.text.SpannableStringBuilder text =
                new android.text.SpannableStringBuilder("C " + title);
            int icon = drawableId("msg_psa_solar");
            if (icon != 0) {
                Object span = Class.forName(
                    "org.telegram.ui.Components.ColoredImageSpan")
                    .getConstructor(int.class).newInstance(icon);
                text.setSpan(span, 0, 1,
                    android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            ViewGroup pill = (ViewGroup) Class.forName(
                "org.telegram.ui.ProfileActivity$Button2")
                .getConstructor(Context.class).newInstance(context);
            try {
                Object source = Class.forName(
                    "org.telegram.utils.glass.source.GlassSourceColor")
                    .getConstructor().newInstance();
                source.getClass().getMethod("setColor", int.class)
                    .invoke(source,
                        themeColor("key_windowBackgroundWhite"));
                Class<?> providerClass = Class.forName(
                    "org.telegram.ui.Components.blur3.drawable.color"
                        + ".BlurredBackgroundColorProviderThemed");
                Object provider = providerClass.getConstructor(
                    Theme.ResourcesProvider.class, int.class)
                    .newInstance(getResourceProvider(),
                        Theme.class.getField(
                            "key_windowBackgroundWhite").getInt(null));
                Object factory = Class.forName(
                    "org.telegram.ui.Components.blur3"
                        + ".BlurredBackgroundDrawableViewFactory")
                    .getConstructor(Class.forName(
                        "org.telegram.utils.glass.source.GlassSource"))
                    .newInstance(source);
                Object bg = factory.getClass().getMethod("create",
                    View.class, Class.forName(
                        "org.telegram.ui.Components.blur3.drawable"
                            + ".color.BlurredBackgroundColorProvider"))
                    .invoke(factory, pill, provider);
                bg = bg.getClass().getMethod("setPadding", int.class)
                    .invoke(bg, d(8));
                bg = bg.getClass().getMethod("setRadius", float.class)
                    .invoke(bg, (float) d(22));
                pill.setBackground(
                    (android.graphics.drawable.Drawable) bg);
            } catch (Throwable t) {
                QuantaLog.w("QuantaNative",
                    "[viewreports] report pill blur failed, solid", t);
                GradientDrawable solid = new GradientDrawable();
                solid.setCornerRadius(d(22));
                solid.setColor(themeColor("key_windowBackgroundWhite"));
                solid.setStroke(d(1), themeColor("key_divider"));
                int pillInset = d(8);
                pill.setBackground(new android.graphics.drawable.InsetDrawable(
                    solid, pillInset, pillInset, pillInset, pillInset));
            }
            try {
                Class.forName(
                    "org.telegram.ui.Components.ScaleStateListAnimator")
                    .getMethod("apply", View.class, float.class,
                        float.class)
                    .invoke(null, pill, .02f, 1.2f);
            } catch (Throwable t) {
                QuantaLog.w("QuantaNative",
                    "[viewreports] report pill scale animator failed", t);
            }
            View button = (View) Class.forName(
                "org.telegram.ui.Stories.recorder.ButtonWithCounterView")
                .getConstructor(Context.class,
                    Theme.ResourcesProvider.class)
                .newInstance(context, getResourceProvider());
            button.getClass().getMethod("setUseWrapContent",
                boolean.class).invoke(button, true);
            button.setPadding(d(16), 0, d(16), 0);
            button.getClass().getMethod("setRoundRadius", int.class)
                .invoke(button, 19);
            button.getClass().getMethod("setText", CharSequence.class,
                boolean.class).invoke(button, text, false);
            button.setStateListAnimator(null);
            pill.addView(button, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER));
            pill.setContentDescription(title);
            pill.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    QuantaLog.i("QuantaNative",
                        "[viewreports] report pill tapped");
                    pythonCallback("nativeDebugAction", "reportBug",
                        getParentActivity());
                }
            });
            reportPill = pill;
            body.addView(pill, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, d(60),
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
            QuantaLog.i("QuantaNative",
                "[viewreports] report pill ready icon=" + icon);
        } catch (Throwable t) {
            QuantaLog.e("QuantaNative",
                "[viewreports] report pill failed", t);
        }
    }

    private void setPillShown(boolean shown) {
        if (reportPill == null || shown == pillShown || destroyed) {
            return;
        }
        pillShown = shown;
        reportPill.setVisibility(View.VISIBLE);
        reportPill.animate().alpha(shown ? 1f : 0f)
            .translationY(shown ? 0 : d(60)).setDuration(380)
            .setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT)
            .withEndAction(new Runnable() {
                @Override
                public void run() {
                    if (!pillShown && reportPill != null) {
                        reportPill.setVisibility(View.INVISIBLE);
                    }
                }
            }).start();
        QuantaLog.i("QuantaNative",
            "[viewreports] report pill shown=" + shown);
    }

    // Exact chat-folder glass: capture-fed simpleGlass.factory (the
    // factory whose render node syncGlassCapture feeds), topPanelTabs
    // provider, radius 18, padding 6.666, setBlurredBackground on the
    // FilterTabsView itself, as DialogsActivity builds it. Cards
    // genuinely blur through tabs + banner.
    // AyuGram's base may never initialise simpleGlass (its
    // BasePreferencesActivity does not run the exteraGram glass
    // setup), leaving the field null and every glass surface
    // transparent. Resolve through the lazy getter when needed.
    private Object resolveSimpleGlass() throws Exception {
        java.lang.reflect.Field glassField =
            findField(getClass(), "simpleGlass");
        Object glass = glassField == null ? null : glassField.get(this);
        if (glass == null) {
            for (Class<?> cls = getClass(); cls != null && glass == null;
                    cls = cls.getSuperclass()) {
                try {
                    java.lang.reflect.Method getter =
                        cls.getDeclaredMethod("getBaseSimpleGlass");
                    getter.setAccessible(true);
                    glass = getter.invoke(this);
                    QuantaLog.i("QuantaNative",
                        "[viewreports] glass resolved via getBaseSimpleGlass");
                } catch (NoSuchMethodException ignored) {
                }
            }
        }
        return glass;
    }

    private Object resolveGlassEngine() {
        try {
            java.lang.reflect.Field engineField =
                findField(getClass(), "glassEngine");
            Object engine = engineField == null ? null
                : engineField.get(this);
            return engine;
        } catch (Throwable t) {
            return null;
        }
    }

    // Power saving (LiteMode) blur/glass state, as the client glass
    // engine reads it: FLAG_CHAT_BLUR / FLAG_LIQUID_GLASS.
    private boolean[] glassSettings() {
        boolean blur = true;
        boolean liquid = true;
        try {
            Class<?> lite = Class.forName(
                "org.telegram.messenger.LiteMode");
            java.lang.reflect.Method isEnabled =
                lite.getMethod("isEnabled", int.class);
            blur = (Boolean) isEnabled.invoke(null,
                lite.getField("FLAG_CHAT_BLUR").getInt(null));
            liquid = (Boolean) isEnabled.invoke(null,
                lite.getField("FLAG_LIQUID_GLASS").getInt(null));
        } catch (Throwable t) {
            QuantaLog.w("QuantaNative",
                "[viewreports] glass settings read failed", t);
        }
        QuantaLog.i("QuantaNative",
            "[viewreports] glass settings blur=" + blur
                + " liquidGlass=" + liquid);
        return new boolean[]{blur, liquid};
    }

    // No glass (his order 31 Dec): solid theme background inset
    // 6.666dp radius 18, exact Plugin pills drawable geometry.
    private void applyTabsBackground(View target) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(d(18));
        bg.setColor(themeColor("key_windowBackgroundWhite"));
        int inset = d(6.666f);
        target.setBackground(new android.graphics.drawable.InsetDrawable(bg, inset, inset, inset, inset));
        QuantaLog.i("QuantaNative",
            "[viewreports] tabs background solid");
    }

    // Capture the pages under the tabs glass so cards are visible
    // blurred through it while scrolling (QuantaPills.syncGlassCapture).
    private void syncGlassCapture(final ViewGroup root) {
        if (destroyed) {
            QuantaLog.i("QuantaNative",
                "[viewreports] glass capture dropped reason=destroy");
            return;
        }
        try {
            Object glass = resolveSimpleGlass();
            if (glass == null) {
                QuantaLog.i("QuantaNative",
                    "[viewreports] glass capture skipped, no simpleGlass");
                return;
            }
            if (!glassCaptureRegistered
                    && root.getParent() instanceof FrameLayout) {
                // Native registration, as BaseFragment /
                // BasePreferencesActivity do it: setViews(content,
                // pager, header, rp) registers the pager as the
                // scrolled/clip view and puts the header on glass;
                // setCapture below then feeds it the page lists
                // (the multi-page path BaseFragmentSimpleGlass
                // documents). exteraGram's base already glassed the
                // action bar, so header is null there; AyuGram's
                // older base never did, so its header is passed.
                // Our old code hid the base list the capture was
                // registered on and replaced the capture late via
                // postView, so first frame captured nothing and
                // glass only appeared after a scroll invalidation.
                Class<?> rpClass = Class.forName(
                    "org.telegram.ui.ActionBar.Theme"
                        + "$ResourcesProvider");
                glass.getClass().getMethod("setViews",
                    FrameLayout.class, ViewPagerFixed.class,
                    View.class, rpClass).invoke(glass,
                    root.getParent(), pager,
                    null, null);
                QuantaLog.i("QuantaNative",
                    "[viewreports] glass setViews native pager header=false");
            }
            final WeakReference<ViewGroup> rootRef =
                new WeakReference<ViewGroup>(root);
            Class<?> captureClass = Class.forName(
                "org.telegram.ui.Components.blur3.capture.IBlur3Capture");
            Object capture = java.lang.reflect.Proxy.newProxyInstance(
                captureClass.getClassLoader(),
                new Class<?>[]{captureClass},
                new java.lang.reflect.InvocationHandler() {
                    @Override
                    public Object invoke(Object proxy,
                            java.lang.reflect.Method method, Object[] args)
                            throws Throwable {
                        Object objectResult =
                            QuantaClient.proxyObjectMethod(proxy, method, args);
                        if (objectResult != QuantaClient.proxyUnhandled) {
                            return objectResult;
                        }
                        if ("captureCalculateHash".equals(method.getName())) {
                            if (args != null && args.length > 0
                                    && args[0] != null) {
                                java.lang.reflect.Method unsupported =
                                    method.getParameterTypes()[0]
                                        .getMethod("unsupported");
                                unsupported.setAccessible(true);
                                unsupported.invoke(args[0]);
                            }
                            return QuantaClient.proxyDefault(method);
                        }
                        if (!"capture".equals(method.getName())) {
                            return QuantaClient.proxyDefault(method);
                        }
                        ViewGroup content = rootRef.get();
                        if (content == null) {
                            return QuantaClient.proxyDefault(method);
                        }
                        Canvas canvas = (Canvas) args[0];
                        RectF position = (RectF) args[1];
                        canvas.drawColor(themeColor(
                            "key_windowBackgroundGray"));
                        for (RecyclerListView list : pageLists) {
                            captureGlassList(list, canvas, position, content);
                        }
                        return QuantaClient.proxyDefault(method);
                    }
                });
            if (!glassCaptureRegistered) {
                glass.getClass().getMethod("setCapture", captureClass)
                    .invoke(glass, capture);
                glassCaptureRegistered = true;
            }
            Object engine = resolveGlassEngine();
            if (engine != null) {
                ArrayList<View> scrolled = new ArrayList<View>();
                if (pager != null) {
                    scrolled.add(pager);
                }
                for (RecyclerListView list : pageLists) {
                    if (list != null) {
                        scrolled.add(list);
                    }
                }
                for (View view : scrolled) {
                    if (!glassScrolledViews.add(view)) {
                        continue;
                    }
                    for (java.lang.reflect.Method method
                            : engine.getClass().getMethods()) {
                        if (method.getName().equals("addScrolledView")
                                && method.getParameterTypes().length == 1
                                && method.getParameterTypes()[0]
                                    .isAssignableFrom(view.getClass())) {
                            method.invoke(engine, view);
                            break;
                        }
                    }
                }
            }
            QuantaLog.i("QuantaNative",
                "[viewreports] glass capture registered topPad=" + topPad);
        } catch (Throwable t) {
            QuantaLog.w("QuantaNative",
                "[viewreports] glass capture failed", t);
        }
    }

    private void captureGlassList(View list, Canvas canvas, RectF position,
            ViewGroup root) throws Exception {
        if (list == null || list.getVisibility() != View.VISIBLE
                || !list.isAttachedToWindow()) {
            return;
        }
        java.lang.reflect.Method method = captureMethod;
        if (method == null) {
            Class<?> captureClass = Class.forName(
                "org.telegram.ui.Components.blur3.capture.IBlur3Capture");
            method = Class.forName(
                "org.telegram.ui.Components.blur3.utils.Blur3Utils")
                .getMethod("captureRelativeParent", captureClass,
                    Canvas.class, RectF.class, View.class, ViewGroup.class);
            captureMethod = method;
        }
        method.invoke(null, list, canvas, position, list, root);
    }

    private Object tabsDelegate() {
        try {
            Class<?> iface = Class.forName(
                "org.telegram.ui.Components.FilterTabsView"
                    + "$FilterTabsViewDelegate");
            return java.lang.reflect.Proxy.newProxyInstance(
                iface.getClassLoader(), new Class<?>[]{iface},
                new java.lang.reflect.InvocationHandler() {
                    @Override
                    public Object invoke(Object proxy,
                            java.lang.reflect.Method method, Object[] args) {
                        String name = method.getName();
                        if (name.equals("equals")) {
                            return proxy == args[0];
                        }
                        if (name.equals("hashCode")) {
                            return System.identityHashCode(proxy);
                        }
                        if (name.equals("toString")) {
                            return "ViewReportsTabsDelegate";
                        }
                        if (name.equals("getTabCounter")) {
                            return 0;
                        }
                        if (name.equals("canPerformActions")) {
                            return true;
                        }
                        if (name.equals("isTabMenuVisible")
                                || name.equals("didSelectTab")
                                || name.equals("onDeletePressed")
                                || name.equals("onPageReorder")) {
                            return false;
                        }
                        if (name.equals("onPageSelected")) {
                            try {
                                int id = args[0].getClass()
                                    .getField("id").getInt(args[0]);
                                QuantaLog.i("QuantaNative",
                                    "[viewreports] filter tapped filter="
                                        + FILTERS[id]);
                                tabsCall("stopAnimatingIndicator",
                                    new Class<?>[0]);
                                if (tabs instanceof View) {
                                    ((View) tabs).setEnabled(true);
                                }
                                ensurePageFresh(id);
                                if (pager != null
                                        && pager.getCurrentPosition() != id) {
                                    pager.scrollToPosition(id);
                                }
                            } catch (Throwable t) {
                                QuantaLog.w("QuantaNative",
                                    "[viewreports] filter tap failed", t);
                            }
                        }
                        return QuantaClient.proxyDefault(method);
                    }
                });
        } catch (Throwable t) {
            QuantaLog.e("QuantaNative",
                "[viewreports] tabs delegate failed", t);
            return null;
        }
    }

    private static java.lang.reflect.Field findField(Class<?> cls,
            String name) {
        for (Class<?> c = cls; c != null; c = c.getSuperclass()) {
            try {
                java.lang.reflect.Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private Object tabsCall(String name, Class<?>[] sig, Object... args) {
        try {
            StringBuilder key = new StringBuilder(name);
            for (Class<?> param : sig) {
                key.append('#').append(param.getName());
            }
            java.lang.reflect.Method method =
                tabsMethodCache.get(key.toString());
            if (method == null) {
                method = tabs.getClass().getMethod(name, sig);
                tabsMethodCache.put(key.toString(), method);
            }
            Object result = method.invoke(tabs, args);
            if ("selectTabWithId".equals(name) && tabs instanceof View
                    && ((View) tabs).getVisibility() != View.VISIBLE) {
                ((View) tabs).setVisibility(View.VISIBLE);
                QuantaLog.i("QuantaNative",
                    "[viewreports] tabs visibility restored");
            }
            return result;
        } catch (Throwable t) {
            QuantaLog.w("QuantaNative",
                "[viewreports] tabs " + name + " failed", t);
            return null;
        }
    }

    // Plugin folders detach FilterTabsView native long-press drag and
    // replace it with their own reorder; View Reports has no long-press
    // menu or reorder, so detach it and add nothing back.
    private void detachNativeDrag(Object tabsView) {
        try {
            Object listView = tabsView.getClass().getMethod("getListView")
                .invoke(tabsView);
            if (listView == null) {
                return;
            }
            java.lang.reflect.Field listenersField = findField(
                listView.getClass(), "mOnItemTouchListeners");
            if (listenersField == null) {
                return;
            }
            List listeners = (List) listenersField.get(listView);
            if (listeners == null) {
                return;
            }
            for (Object listener : new ArrayList<Object>(listeners)) {
                Object helper = listener;
                String listenerName = listener.getClass().getName();
                if (listenerName.startsWith(
                        "androidx.recyclerview.widget.ItemTouchHelper$")) {
                    java.lang.reflect.Field thisField = findField(
                        listener.getClass(), "this$0");
                    if (thisField == null) {
                        continue;
                    }
                    helper = thisField.get(listener);
                    if (helper == null) {
                        continue;
                    }
                } else if (!listenerName.equals(
                        "androidx.recyclerview.widget.ItemTouchHelper")) {
                    continue;
                }
                java.lang.reflect.Field callbackField = findField(
                    helper.getClass(), "mCallback");
                if (callbackField == null) {
                    continue;
                }
                Object callback = callbackField.get(helper);
                if (callback != null && callback.getClass().getName()
                        .contains("TouchHelperCallback")) {
                    listeners.remove(listener);
                    QuantaLog.i("QuantaNative",
                        "[viewreports] native pill drag detached");
                    return;
                }
            }
            QuantaLog.w("QuantaNative",
                "[viewreports] native pill drag detach not found");
        } catch (Throwable t) {
            QuantaLog.w("QuantaNative",
                "[viewreports] native pill drag detach failed", t);
        }
    }

    // Populate the exact client folder tabs with status filters.
    private void populateTabs() {
        if (tabs == null) {
            return;
        }
        tabsCall("removeTabs", new Class<?>[0]);
        for (int i = 0; i < FILTERS.length; i++) {
            tabsCall("addTab", new Class<?>[]{int.class, int.class,
                CharSequence.class, String.class, boolean.class,
                boolean.class, boolean.class},
                i, i, QuantaStrings.get(FILTER_LABELS[i][0],
                    FILTER_LABELS[i][1]), null, false, false, false);
        }
        tabsCall("finishAddingTabs", new Class<?>[]{boolean.class}, false);
        tabsCall("selectTabWithId", new Class<?>[]{int.class, float.class},
            currentPage, 1.0f);
        tabsPopulated = true;
        applyPillShape();
    }

    private void syncTabsSelection(float pos) {
        if (tabs == null) {
            return;
        }
        float clamped = Math.max(0f,
            Math.min(FILTERS.length - 1, pos));
        int from = (int) Math.floor(clamped);
        int to = (int) Math.ceil(clamped);
        tabsCall("selectTabWithId", new Class<?>[]{int.class, float.class},
            from, 1.0f);
        if (from != to) {
            tabsCall("selectTabWithId",
                new Class<?>[]{int.class, float.class},
                to, clamped - from);
        }
    }

    private void applyPillShape() {
        try {
            float rad = d(14);
            float[] radii = {rad, rad, rad, rad, rad, rad, rad, rad};
            Object selector = findField(tabs.getClass(),
                "selectorDrawable").get(tabs);
            selector.getClass()
                .getMethod("setCornerRadii", float[].class)
                .invoke(selector, (Object) radii);
            ((View) tabs).invalidate();
        } catch (Throwable t) {
            QuantaLog.w("QuantaNative",
                "[viewreports] tabs shape failed", t);
        }
    }

    @Override
    public boolean onBackPressed(boolean invoked) {
        if (pager != null && pager.getCurrentPosition() > 0
                && !hasShownSheet()) {
            if (invoked) {
                pager.scrollToPosition(0);
            }
            return false;
        }
        return super.onBackPressed(invoked);
    }

    @Override
    public boolean canBeginSlide() {
        return pager == null || pager.getCurrentPosition() == 0;
    }

    // ---------- report cards ----------

    static String statusLabel(String status) {
        if ("fixed".equals(status)) return QuantaStrings.get("view_reports_fixed", "Fixed");
        if ("closed".equals(status)) return QuantaStrings.get("view_reports_closed", "Closed");
        if ("duplicate".equals(status)) return QuantaStrings.get("view_reports_duplicate", "Duplicate");
        return QuantaStrings.get("view_reports_open", "Open");
    }

    static String latestLabel(JSONObject report) {
        String status = report.optString("status");
        if ("open".equals(status) && report.optLong("seen_at") > 0) {
            return QuantaStrings.get("view_reports_seen", "Seen");
        }
        return statusLabel(status);
    }

    static String latestColor(JSONObject report) {
        String status = report.optString("status");
        if ("open".equals(status) && report.optLong("seen_at") > 0) {
            return "key_windowBackgroundWhiteBlueText4";
        }
        return statusColor(status);
    }

    static String statusColor(String status) {
        if ("fixed".equals(status)) return "key_windowBackgroundWhiteGreenText";
        if ("closed".equals(status)) return "key_windowBackgroundWhiteGrayText";
        if ("duplicate".equals(status)) return "key_premiumGradient1";
        return "key_windowBackgroundWhiteBlueText4";
    }

    // Native Telegram pill: Theme round-rect drawable + selector ripple,
    // same components the client uses for its own chips/badges.
    private TextView pill(String value, String colorKey, boolean filled) {
        TextView pill = text(value, 11, filled
            ? "key_featuredStickers_buttonText" : colorKey, true);
        pill.setSingleLine(true);
        pill.setGravity(Gravity.CENTER);
        pill.setPadding(d(9), d(4), d(9), d(4));
        try {
            pill.setBackground(Theme.createRoundRectDrawable(d(999),
                themeColor(filled ? "key_chats_actionBackground"
                    : "key_windowBackgroundGray")));
        } catch (Throwable t) {
            pill.setBackground(round(filled ? "key_chats_actionBackground"
                : "key_windowBackgroundGray", 999));
        }
        return pill;
    }

    // "com.exteragram.messenger 13.4.6 (74219)" -> "exteraGram 13.4.6";
    // all three AyuGram packages map to AyuGram.
    private static String clientLabel(String app) {
        if (app == null || app.trim().length() == 0) {
            return "";
        }
        String[] parts = app.trim().split("\\s+");
        String pkg = parts[0];
        String name = null;
        if (pkg.contains("exteragram")) {
            name = "exteraGram";
        } else if (pkg.contains("ayugram")
                || pkg.equals("org.telegram.messenger")
                || pkg.equals("org.telegram.messenger.web")) {
            name = "AyuGram";
        } else if (pkg.contains("exteraless")) {
            name = "exteraLess";
        }
        if (name == null) {
            return app.trim();
        }
        return parts.length > 1 ? name + " " + parts[1] : name;
    }

    // Recycling adapter: cards are created once (~visible count) and
    // rebound from precomputed rows; DiffUtil applies delta changes.
    private class Holder extends RecyclerView.ViewHolder {
        Row row;
        int page;
        TextView codePill;
        TextView statusPill;
        View chevron;
        TextView title;
        TextView metaView;
        TextView[] badges = new TextView[4];
        LinearLayout detailWrap;
        ValueAnimator animator;
        String emptyState;

        Holder(View view) {
            super(view);
        }

        void stopAnimator() {
            if (animator != null) {
                ValueAnimator old = animator;
                animator = null;
                old.removeAllListeners();
                old.removeAllUpdateListeners();
                old.cancel();
            }
        }
    }

    private class ReportsAdapter extends RecyclerView.Adapter<Holder> {
        private static final int TYPE_CARD = 0;
        private static final int TYPE_EMPTY = 1;
        private static final int TYPE_SKELETON = 2;
        private static final int TYPE_SPACER = 3;
        private final int page;
        private ArrayList<Row> rows = new ArrayList<Row>();
        private int mode = -1;

        ReportsAdapter(int page) {
            this.page = page;
        }

        void submit(boolean force) {
            ArrayList<Row> newRows = snapshot == null
                ? new ArrayList<Row>() : snapshot.pages[page];
            int newMode = reports == null ? TYPE_SKELETON
                : newRows.isEmpty() ? TYPE_EMPTY : TYPE_CARD;
            if (force || mode != newMode) {
                rows = newRows;
                mode = newMode;
                notifyDataSetChanged();
                return;
            }
            if (mode != TYPE_CARD) {
                notifyItemChanged(0);
                return;
            }
            final ArrayList<Row> oldRows = rows;
            DiffUtil.DiffResult diff = DiffUtil.calculateDiff(
                new DiffUtil.Callback() {
                    @Override
                    public int getOldListSize() {
                        return oldRows.size();
                    }

                    @Override
                    public int getNewListSize() {
                        return newRows.size();
                    }

                    @Override
                    public boolean areItemsTheSame(int oldPos, int newPos) {
                        return oldRows.get(oldPos).key
                            .equals(newRows.get(newPos).key);
                    }

                    @Override
                    public boolean areContentsTheSame(int oldPos,
                            int newPos) {
                        return oldRows.get(oldPos).sig
                            .equals(newRows.get(newPos).sig);
                    }
                });
            boolean topChanged = !oldRows.isEmpty() && !newRows.isEmpty()
                && !oldRows.get(0).key.equals(newRows.get(0).key);
            RecyclerListView list = pageLists[page];
            boolean atTop = list == null || !list.canScrollVertically(-1);
            rows = newRows;
            diff.dispatchUpdatesTo(this);
            if (topChanged && atTop && list != null
                    && list.getLayoutManager() instanceof LinearLayoutManager) {
                ((LinearLayoutManager) list.getLayoutManager())
                    .scrollToPositionWithOffset(0, 0);
            }
        }

        int indexOfKey(String key) {
            for (int i = 0; i < rows.size(); i++) {
                if (rows.get(i).key.equals(key)) {
                    return i;
                }
            }
            return -1;
        }

        @Override
        public int getItemCount() {
            return mode == TYPE_CARD ? rows.size() + 1 : 2;
        }

        @Override
        public int getItemViewType(int position) {
            if (mode != TYPE_CARD) {
                return position == 0 ? mode : TYPE_SPACER;
            }
            return position < rows.size() ? TYPE_CARD : TYPE_SPACER;
        }

        @Override
        public Holder onCreateViewHolder(ViewGroup parent, int viewType) {
            if (viewType == TYPE_CARD) {
                cardsCreated++;
                return createCard(page);
            }
            if (viewType == TYPE_SPACER) {
                View spacer = new View(getParentActivity());
                spacer.setLayoutParams(new RecyclerView.LayoutParams(
                    RecyclerView.LayoutParams.MATCH_PARENT, d(12)));
                return new Holder(spacer);
            }
            FrameLayout wrap = new FrameLayout(getParentActivity());
            // RecyclerListView.TAG_NOT_SECTION: the sections
            // decoration must not draw its rounded card behind the
            // empty/skeleton state; lottie and texts sit directly
            // on the page background, transparent, no card.
            wrap.setTag(-33024);
            wrap.setLayoutParams(new RecyclerView.LayoutParams(
                RecyclerView.LayoutParams.MATCH_PARENT,
                RecyclerView.LayoutParams.WRAP_CONTENT));
            return new Holder(wrap);
        }

        @Override
        public void onBindViewHolder(Holder holder, int position) {
            int type = getItemViewType(position);
            if (type == TYPE_CARD) {
                cardsBound++;
                bindCard(holder, rows.get(position));
            } else if (type == TYPE_EMPTY || type == TYPE_SKELETON) {
                String state = type + ":" + failed + ":"
                    + (reports == null ? -1 : reports.length());
                if (!state.equals(holder.emptyState)) {
                    holder.emptyState = state;
                    FrameLayout wrap = (FrameLayout) holder.itemView;
                    wrap.removeAllViews();
                    wrap.addView(type == TYPE_SKELETON
                        ? skeleton() : empty(page),
                        new FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            FrameLayout.LayoutParams.WRAP_CONTENT));
                }
            } else if (type == TYPE_SPACER) {
                holder.itemView.setTag(mode == TYPE_CARD
                    ? null : -33024);
            }
        }

        @Override
        public void onViewRecycled(Holder holder) {
            holder.stopAnimator();
            holder.row = null;
        }
    }

    private Holder createCard(int page) {
        LinearLayout card = new LinearLayout(getParentActivity());
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(d(16), d(14), d(16), d(14));
        try {
            card.setBackground(Theme.createRoundRectDrawable(d(22),
                themeColor("key_windowBackgroundWhite")));
        } catch (Throwable t) {
            card.setBackground(round("key_windowBackgroundWhite", 22));
        }
        LinearLayout top = new LinearLayout(getParentActivity());
        top.setGravity(Gravity.CENTER_VERTICAL);
        final Holder holder;
        LinearLayout wrap = new LinearLayout(getParentActivity());
        wrap.setPadding(d(16), d(6), d(16), d(6));
        wrap.setLayoutParams(new RecyclerView.LayoutParams(
            RecyclerView.LayoutParams.MATCH_PARENT,
            RecyclerView.LayoutParams.WRAP_CONTENT));
        wrap.addView(card, lp(-1, -2));
        holder = new Holder(wrap);
        holder.page = page;
        holder.codePill = pill("", "key_windowBackgroundWhiteBlueText4",
            false);
        top.addView(holder.codePill);
        LinearLayout.LayoutParams pillParams = lp(-2, -2);
        pillParams.leftMargin = d(8);
        holder.statusPill = pill("", "key_windowBackgroundWhiteBlueText4",
            false);
        top.addView(holder.statusPill, pillParams);
        View spacer = new View(getParentActivity());
        LinearLayout.LayoutParams spacerParams = lp(0, 1);
        spacerParams.weight = 1;
        top.addView(spacer, spacerParams);
        // Real expand/collapse icon from Telegram's expandable switch
        // cell (TextCheckCell2 collapse arrow: arrow_more, 16dp,
        // MULTIPLY tint), not a text glyph.
        holder.chevron = new View(getParentActivity());
        try {
            android.graphics.drawable.Drawable arrow =
                getParentActivity().getResources()
                    .getDrawable(drawableId("arrow_more")).mutate();
            arrow.setColorFilter(themeColor(
                "key_windowBackgroundWhiteBlackText"),
                android.graphics.PorterDuff.Mode.MULTIPLY);
            holder.chevron.setBackground(arrow);
        } catch (Throwable t) {
            QuantaLog.e("QuantaNative",
                "[viewreports] arrow_more failed", t);
        }
        top.addView(holder.chevron, lp(d(16), d(16)));
        card.addView(top);
        holder.title = text("", 15,
            "key_windowBackgroundWhiteBlackText", true);
        holder.title.setPadding(0, d(10), 0, 0);
        holder.title.setMaxLines(2);
        holder.title.setEllipsize(TextUtils.TruncateAt.END);
        card.addView(holder.title);
        holder.metaView = text("", 12,
            "key_windowBackgroundWhiteGrayText", false);
        holder.metaView.setPadding(0, d(6), 0, 0);
        // No marquee/truncate: metadata wraps to the next line.
        holder.metaView.setSingleLine(false);
        holder.metaView.setGravity(Gravity.LEFT);
        holder.metaView.setLineSpacing(0, 1.15f);
        card.addView(holder.metaView);
        LinearLayout badges = new LinearLayout(getParentActivity());
        badges.setPadding(0, d(10), 0, 0);
        for (int i = 0; i < holder.badges.length; i++) {
            holder.badges[i] = badge("");
            badges.addView(holder.badges[i]);
        }
        card.addView(badges);
        holder.detailWrap = new LinearLayout(getParentActivity());
        holder.detailWrap.setOrientation(LinearLayout.VERTICAL);
        holder.detailWrap.setVisibility(View.GONE);
        card.addView(holder.detailWrap);
        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (holder.row == null) {
                    return;
                }
                QuantaLog.i("QuantaNative", "[viewreports] card tapped code="
                    + holder.row.report.optString("code"));
                toggleDetail(holder);
            }
        });
        return holder;
    }

    private void bindCard(Holder holder, Row row) {
        holder.stopAnimator();
        holder.row = row;
        JSONObject report = row.report;
        String status = report.optString("status", "open");
        holder.codePill.setText("#" + report.optString("code"));
        holder.statusPill.setText(
            statusLabel(status).toUpperCase(Locale.US));
        holder.statusPill.setTextColor(themeColor(statusColor(status)));
        holder.title.setText(report.optString("title"));
        holder.metaView.setText(row.meta);
        int badgeIndex = 0;
        holder.badges[badgeIndex++].setText(QuantaStrings.get(
            report.optBoolean("manual")
                ? "view_reports_manual" : "view_reports_auto",
            report.optBoolean("manual") ? "Manual" : "Auto"));
        if ("open".equals(status) && report.optLong("seen_at") > 0) {
            holder.badges[badgeIndex++].setText(QuantaStrings.get(
                "view_reports_seen", "Seen"));
        }
        int affected = report.optInt("affected", 1);
        if (affected > 1) {
            holder.badges[badgeIndex++].setText(affected + " "
                + QuantaStrings.get("view_reports_affected",
                    "people affected"));
        }
        if (report.optBoolean("duplicate")) {
            holder.badges[badgeIndex++].setText(QuantaStrings.get(
                "view_reports_duplicate_of", "Duplicate of") + " #"
                + report.optString("code") + " \u00b7 "
                + statusLabel(report.optString("parent_status", "open")));
        }
        for (int i = 0; i < holder.badges.length; i++) {
            holder.badges[i].setVisibility(
                i < badgeIndex ? View.VISIBLE : View.GONE);
        }
        boolean expanded = expandedKeys.contains(row.key);
        holder.detailWrap.removeAllViews();
        if (expanded) {
            holder.detailWrap.addView(detail(row));
        }
        LinearLayout.LayoutParams params =
            (LinearLayout.LayoutParams) holder.detailWrap.getLayoutParams();
        params.height = expanded
            ? LinearLayout.LayoutParams.WRAP_CONTENT : 0;
        holder.detailWrap.setLayoutParams(params);
        holder.detailWrap.setVisibility(
            expanded ? View.VISIBLE : View.GONE);
        holder.chevron.setRotation(expanded ? 180f : 0f);
    }

    // Smooth in-place expand: animate the detail height + chevron, never
    // rebuild the adapter (that reset scroll to top).
    private void toggleDetail(final Holder holder) {
        final Row row = holder.row;
        if (row == null) {
            return;
        }
        holder.stopAnimator();
        if (holder.detailWrap.getChildCount() == 0) {
            holder.detailWrap.addView(detail(row));
        }
        final boolean expanding = !expandedKeys.contains(row.key);
        if (expanding) {
            expandedKeys.add(row.key);
        } else {
            expandedKeys.remove(row.key);
        }
        QuantaLog.i("QuantaNative", "[viewreports] card "
            + (expanding ? "expand" : "collapse") + " key=" + row.key);
        // Same report on other pages rebinds to the new expanded state.
        for (int i = 0; i < pageAdapters.length; i++) {
            ReportsAdapter adapter = pageAdapters[i];
            if (adapter != null && i != holder.page) {
                int index = adapter.indexOfKey(row.key);
                if (index >= 0 && adapter.mode == ReportsAdapter.TYPE_CARD) {
                    adapter.notifyItemChanged(index);
                }
            }
        }
        int width = holder.detailWrap.getWidth();
        if (width <= 0 && holder.detailWrap.getParent() instanceof View) {
            width = ((View) holder.detailWrap.getParent()).getWidth()
                - d(32);
        }
        holder.detailWrap.measure(
            View.MeasureSpec.makeMeasureSpec(Math.max(width, 0),
                View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        final int target = holder.detailWrap.getMeasuredHeight();
        final int from = holder.detailWrap.getVisibility() == View.VISIBLE
            ? holder.detailWrap.getHeight() : 0;
        final int to = expanding ? target : 0;
        final float fromRotation = holder.chevron.getRotation();
        final float toRotation = expanding ? 180f : 0f;
        holder.detailWrap.setVisibility(View.VISIBLE);
        LinearLayout.LayoutParams params =
            (LinearLayout.LayoutParams) holder.detailWrap.getLayoutParams();
        params.height = from;
        holder.detailWrap.setLayoutParams(params);
        ValueAnimator animator = QuantaClient.valueAnimatorInt(from, to);
        holder.animator = animator;
        animator.setDuration(260);
        animator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
        animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                LinearLayout.LayoutParams p = (LinearLayout.LayoutParams)
                    holder.detailWrap.getLayoutParams();
                p.height = (Integer) animation.getAnimatedValue();
                holder.detailWrap.setLayoutParams(p);
                float fraction = animation.getAnimatedFraction();
                holder.chevron.setRotation(fromRotation
                    + (toRotation - fromRotation) * fraction);
            }
        });
        animator.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                if (holder.animator == animator) {
                    holder.animator = null;
                }
                LinearLayout.LayoutParams p = (LinearLayout.LayoutParams)
                    holder.detailWrap.getLayoutParams();
                p.height = expanding
                    ? LinearLayout.LayoutParams.WRAP_CONTENT : 0;
                holder.detailWrap.setLayoutParams(p);
                holder.detailWrap.setVisibility(expanding
                    ? View.VISIBLE : View.GONE);
                holder.chevron.setRotation(toRotation);
            }
        });
        animator.start();
    }
    private TextView badge(String value) {
        TextView badge = pill(value,
            "key_windowBackgroundWhiteGrayText", false);
        LinearLayout.LayoutParams p = lp(-2, -2);
        p.rightMargin = d(6);
        badge.setLayoutParams(p);
        return badge;
    }

    private View detail(final Row row) {
        final JSONObject report = row.report;
        LinearLayout detail = new LinearLayout(getParentActivity());
        detail.setOrientation(LinearLayout.VERTICAL);
        detail.setPadding(0, d(12), 0, 0);
        String body = report.optString("detail");
        if (body.length() == 0) {
            body = report.optString("close_reason");
        }
        if (body.length() > 0) {
            detail.addView(text(body, 13,
                "key_windowBackgroundWhiteGrayText", false));
        }
        String status = report.optString("status", "open");
        detail.addView(timeline(QuantaStrings.get(
            "view_reports_reported", "Reported"), row.reportedDate, true));
        long seenAt = report.optLong("seen_at");
        detail.addView(timeline(QuantaStrings.get(
            "view_reports_seen", "Seen"), row.seenDate,
            seenAt > 0 || !"open".equals(status)));
        detail.addView(timeline(statusLabel(status), "",
            !"open".equals(status)));
        LinearLayout actions = new LinearLayout(getParentActivity());
        actions.setPadding(0, d(12), 0, 0);
        TextView copy = action(QuantaStrings.get(
            "view_reports_copy_code", "Copy code"), false);
        copy.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                QuantaLog.i("QuantaNative", "[viewreports] copy code tapped code="
                    + report.optString("code"));
                try {
                    ClipboardManager clipboard = (ClipboardManager)
                        getParentActivity().getSystemService(
                            Context.CLIPBOARD_SERVICE);
                    clipboard.setPrimaryClip(ClipData.newPlainText(
                        "Quanta", "#" + report.optString("code")));
                    bulletin(QuantaStrings.get("view_reports_code_copied",
                        "Report code copied"));
                    QuantaLog.i("QuantaNative", "[viewreports] copy code success");
                } catch (Throwable t) {
                    QuantaLog.e("QuantaNative", "[viewreports] copy code failed", t);
                }
            }
        });
        LinearLayout.LayoutParams copyParams = lp(0, -2);
        copyParams.weight = 1;
        actions.addView(copy, copyParams);
        TextView add = action(QuantaStrings.get(
            "view_reports_add_info", "Add info"), true);
        add.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                QuantaLog.i("QuantaNative", "[viewreports] add info tapped code="
                    + report.optString("code"));
                pythonCallback("nativeDebugAction",
                    "reportBugAddInfo:" + report.optString("code") + ":"
                        + report.optString("status", "open") + ":"
                        + report.optString("title").replace("\n", " "),
                    getParentActivity());
            }
        });
        LinearLayout.LayoutParams p = lp(0, -2);
        p.weight = 1;
        p.leftMargin = d(8);
        actions.addView(add, p);
        detail.addView(actions);
        return detail;
    }

    private TextView action(String value, boolean primary) {
        TextView view = text(value, 13, primary
            ? "key_featuredStickers_buttonText"
            : "key_windowBackgroundWhiteBlackText", true);
        view.setGravity(Gravity.CENTER);
        view.setPadding(d(10), d(10), d(10), d(10));
        try {
            view.setBackground(Theme.createRoundRectDrawable(d(13),
                themeColor(primary ? "key_chats_actionBackground"
                    : "key_windowBackgroundGray")));
        } catch (Throwable t) {
            view.setBackground(round(primary ? "key_chats_actionBackground"
                : "key_windowBackgroundGray", 13));
        }
        return view;
    }

    private View timeline(String label, String when, boolean done) {
        LinearLayout row = new LinearLayout(getParentActivity());
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, d(5), 0, 0);
        row.addView(text(done ? "\u25cf" : "\u25cb", 12, done
            ? "key_windowBackgroundWhiteGreenText" : "key_windowBackgroundWhiteGrayText", true));
        TextView name = text("  " + label, 13,
            "key_windowBackgroundWhiteBlackText", true);
        LinearLayout.LayoutParams nameParams = lp(0, -2);
        nameParams.weight = 1;
        row.addView(name, nameParams);
        row.addView(text(when, 12, "key_windowBackgroundWhiteGrayText", false));
        return row;
    }

    private View skeleton() {
        LinearLayout wrap = new LinearLayout(getParentActivity());
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(d(16), d(14), d(16), d(14));
        wrap.addView(text(QuantaStrings.get("view_reports_loading",
            "Loading your reports\u2026"), 13,
            "key_windowBackgroundWhiteBlueText4", true));
        for (int i = 0; i < 4; i++) {
            LinearLayout card = new LinearLayout(getParentActivity());
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(d(16), d(16), d(16), d(16));
            card.setBackground(round("key_windowBackgroundWhite", 22));
            for (int w : new int[]{120, 260, 180}) {
                FlickerLoadingView flicker =
                    new FlickerLoadingView(getParentActivity());
                flicker.setItemsCount(1);
                flicker.setViewType(FlickerLoadingView.STAR_GIFT);
                LinearLayout.LayoutParams p = lp(d(w), d(16));
                p.bottomMargin = d(12);
                card.addView(flicker, p);
            }
            LinearLayout.LayoutParams p = lp(-1, -2);
            p.topMargin = d(12);
            wrap.addView(card, p);
        }
        return wrap;
    }

    private View empty(int page) {
        QuantaLog.i("QuantaNative",
            "[viewreports] empty transparent no-card page=" + page);
        LinearLayout wrap = new LinearLayout(getParentActivity());
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setGravity(Gravity.CENTER_HORIZONTAL);
        wrap.setPadding(d(32), d(36), d(32), d(32));
        // Real Telegram empty-state lottie (utyan_empty, same animation
        // the client uses for empty search/contacts), not a sticker.
        try {
            LinearLayout lottie = buildLottieColumn(getParentActivity(),
                "utyan_empty", false, null);
            if (lottie != null) {
                LinearLayout.LayoutParams lottieParams = lp(-2, -2);
                lottieParams.gravity = Gravity.CENTER_HORIZONTAL;
                wrap.addView(lottie, lottieParams);
                QuantaLog.i("QuantaNative",
                    "[viewreports] empty lottie=utyan_empty page=" + page);
            }
        } catch (Throwable t) {
            QuantaLog.e("QuantaNative", "[viewreports] empty lottie failed", t);
        }
        boolean filterEmpty = !failed && page > 0 && reports != null
            && reports.length() > 0;
        TextView title = text(failed
            ? QuantaStrings.get("view_reports_failed",
                "Couldn't load reports")
            : filterEmpty
                ? QuantaStrings.get("view_reports_none_status",
                    "No {status} reports").replace("{status}",
                    statusLabel(FILTERS[page]).toLowerCase(Locale.US))
                : QuantaStrings.get("view_reports_empty", "No reports yet"),
            18, "key_windowBackgroundWhiteBlackText", true);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, d(14), 0, d(7));
        LinearLayout.LayoutParams titleParams = lp(-1, -2);
        titleParams.gravity = Gravity.CENTER_HORIZONTAL;
        wrap.addView(title, titleParams);
        TextView body = text(failed
            ? QuantaStrings.get("view_reports_failed_info",
                "Check your connection and try again.")
            : filterEmpty
                ? QuantaStrings.get("view_reports_none_status_info",
                    "Reports with this status will show up here.")
                : QuantaStrings.get("view_reports_empty_info",
                    "When you send a bug report, it will show up here with its status."),
            14, "key_windowBackgroundWhiteGrayText", false);
        body.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams bodyParams = lp(-1, -2);
        bodyParams.gravity = Gravity.CENTER_HORIZONTAL;
        wrap.addView(body, bodyParams);
        if (!filterEmpty) {
            TextView button = action(QuantaStrings.get(failed
                ? "view_reports_retry" : "report_a_bug",
                failed ? "Retry" : "Report a bug"), true);
            LinearLayout.LayoutParams p = lp(-2, -2);
            p.topMargin = d(18);
            p.gravity = Gravity.CENTER_HORIZONTAL;
            button.setLayoutParams(p);
            button.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (failed) {
                        refresh();
                    } else {
                        QuantaLog.i("QuantaNative",
                            "[viewreports] empty report tapped");
                        pythonCallback("nativeDebugAction", "reportBug",
                            getParentActivity());
                    }
                }
            });
            wrap.addView(button);
        }
        return wrap;
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        // Base list is hidden; pages use recycling adapters. Search
        // collection still needs the row registered.
        if (fillSearchIfExpanded(items)) {
            return;
        }
        items.add(UItem.asShadow(null));
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        clickSearchIfExpanded(item);
    }
}
