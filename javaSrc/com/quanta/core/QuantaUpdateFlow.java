package com.quanta.core;

import com.quanta.settings.QuantaUpdateSheet;

import android.app.Activity;
import android.content.Context;

import com.chaquo.python.PyObject;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Iterator;
import java.util.Locale;

public class QuantaUpdateFlow {

    private static boolean updatePlugin = false;
    private static boolean updateDownloading = false;
    private static boolean startupPlugin = false;
    private static boolean startupPreview = false;
    private static Class<?> sheetCls = null;
    private static String sheetDex = null;

    public static void init(String json) {
        QuantaClient.init(json);
    }

    public static void clear() {
        removeEngineObserver();
        updatePlugin = false;
        updateDownloading = false;
        startupPlugin = false;
        startupPreview = false;
        sheetCls = null;
        sheetDex = null;
    }

    private static void removeEngineObserver() {
        Object observer = engineObserver;
        engineObserver = null;
        if (observer == null) return;
        try {
            Class<?> ncClass = QuantaClient.cls(
                "org.telegram.messenger.NotificationCenter");
            Object center = QuantaClient.call(ncClass, "getGlobalInstance",
                new Class<?>[0]);
            int event = ncClass.getField("pluginsUpdated").getInt(null);
            QuantaClient.removeObserverMain(center, observer, event,
                "update engine");
        } catch (Throwable t) {
            QuantaClient.e("[memory] update engine observer remove failed: " + t);
        }
    }

    private static Class<?> sheetClass(Activity activity) throws Exception {
        if (sheetCls != null && QuantaClient.dex.equals(sheetDex)) {
            return sheetCls;
        }
        ClassLoader loader;
        if (activity != null) {
            loader = activity.getClass().getClassLoader();
        } else {
            Context ctx = QuantaClient.context();
            loader = ctx == null ? QuantaUpdateFlow.class.getClassLoader()
                : ctx.getClass().getClassLoader();
        }
        sheetCls = QuantaDexLoader.loadClass("settings.dex",
            "com.quanta.settings.QuantaUpdateSheet", loader);
        sheetDex = QuantaClient.dex;
        return sheetCls;
    }

    private static Object sheetCall(Activity activity, String name,
            Class<?>[] sig, Object... args) throws Exception {
        return sheetClass(activity).getMethod(name, sig).invoke(null, args);
    }

    private static boolean sheetBool(String name) throws Exception {
        return Boolean.TRUE.equals(sheetCall(null, name, new Class<?>[0]));
    }

    private static Activity launchActivity(Activity activity) throws Exception {
        if (activity != null) {
            return activity;
        }
        Object instance = QuantaClient.field(
            QuantaClient.cls("org.telegram.ui.LaunchActivity"), "instance");
        return instance instanceof Activity ? (Activity) instance : null;
    }

    private static int[] branchValues() {
        return QuantaServerConfig.isDev() ? new int[]{0, 1, 2} : new int[]{0, 1};
    }

    private static String checkedText() {
        long last = QuantaClient.storeLong("update_last_checked", 0);
        if (last <= 0) {
            return null;
        }
        if (Math.abs(System.currentTimeMillis() / 1000 - last) < 60) {
            return QuantaClient.string("checked_just_now", "Checked just now");
        }
        String text = new SimpleDateFormat("hh:mm a", Locale.US)
            .format(new Date(last * 1000));
        if (text.startsWith("0")) {
            text = text.substring(1);
        }
        return QuantaClient.string("checked_at", "Checked at %s").replace("%s", text);
    }

    private static JSONObject updateStrings() throws Exception {
        String[][] pairs = {
            {"updateSheetTitle", "update_sheet_title", "Update Branch"},
            {"updateSheetIntro", "update_sheet_intro", "Pick how early you get new builds."},
            {"updateTier", "update_tier", "Tier"},
            {"updateCurrentVersion", "update_current_version", "Current version"},
            {"updateFactsTitle", "update_facts_title", "Your Updates"},
            {"channel", "channel", "Channel"},
            {"channelDev", "channel_dev", "Dev channel"},
            {"channelReleaseName", "channel_release_name", "QuantaDex"},
            {"devShort", "dev_short", "Dev"},
            {"checkForUpdates", "check_for_updates", "Check for updates"},
            {"checkingUpdates", "checking_updates", "Checking for updates\u2026"},
            {"latestVersion", "latest_version", "Up to date"},
            {"updateAvailableVersion", "update_available_version", "Version %s is available"},
            {"updateCheckFailed", "update_check_failed", "Couldn't check for updates"},
            {"updateFailedInfo", "update_failed_info", "Check your connection and try again"},
            {"downloadingUpdate", "downloading_update", "Downloading update..."},
            {"updateNow", "update_now", "Update Now"},
            {"tryAgain", "try_again", "Try again"},
            {"updateAvailable", "update_available", "Update Available"},
        };
        JSONObject out = new JSONObject();
        for (String[] pair : pairs) {
            out.put(pair[0], QuantaClient.string(pair[1], pair[2]));
        }
        return out;
    }

    private static void mergeIcon(JSONObject payload, String iconJson) {
        try {
            JSONObject icon = new JSONObject(iconJson == null ? "{}" : iconJson);
            Iterator<String> keys = icon.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                payload.put(key, icon.opt(key));
            }
        } catch (Throwable ignored) {
        }
    }

    private static void ota(String event, String result, String reason) {
        int target = 0;
        try {
            target = new JSONObject(QuantaUpdater.updateState()).optInt("build", 0);
        } catch (Throwable ignored) {
        }
        QuantaServerConfig.Telemetry.ota(event, result, reason, target);
    }

    public static boolean showUpdateSheet(boolean plugin, boolean runCheck,
            Activity activity, String iconJson) {
        try {
            if (updatePlugin && sheetBool("hasActive") && sheetBool("isShowing")) {
                return true;
            }
            activity = launchActivity(activity);
            if (activity == null) {
                QuantaClient.e("[update_sheet] show failed: no activity");
                return false;
            }
            int[] values = branchValues();
            int stored;
            try {
                stored = QuantaServerConfig.updateBranch();
            } catch (Throwable t) {
                stored = 0;
            }
            int selected = -1;
            for (int idx = 0; idx < values.length; idx++) {
                if (values[idx] == stored) {
                    selected = idx;
                }
            }
            if (selected < 0) {
                QuantaClient.i("[update_sheet] branch kept value=" + stored
                    + ", not offered for this account");
                stored = 0;
                selected = 0;
            }
            String[] keys = {"branch_stable", "branch_beta", "branch_canary"};
            String[] defaults = {"Stable", "Beta", "Canary"};
            String[] tagKeys = {"branch_stable_tag", "branch_beta_tag", "branch_canary_tag"};
            String[] tagDefaults = {"Tested and ready for everyone",
                "New features a little earlier", "Builds the moment they are ready"};
            JSONArray labels = new JSONArray();
            JSONArray tags = new JSONArray();
            JSONArray branchValues = new JSONArray();
            for (int idx = 0; idx < values.length; idx++) {
                labels.put(QuantaClient.string(keys[idx], defaults[idx]));
                tags.put(QuantaClient.string(tagKeys[idx], tagDefaults[idx]));
                branchValues.put(values[idx]);
            }
            JSONObject payload = new JSONObject();
            payload.put("version", QuantaClient.version);
            payload.put("strings", updateStrings());
            payload.put("branchLabels", labels);
            payload.put("branchTags", tags);
            payload.put("branchValues", branchValues);
            payload.put("selectedBranch", selected);
            String checked = checkedText();
            payload.put("checkedText", checked == null ? JSONObject.NULL : checked);
            mergeIcon(payload, iconJson);
            updatePlugin = plugin;
            updateDownloading = false;
            Object shown = sheetCall(activity, "show",
                new Class<?>[]{Activity.class, String.class},
                activity, payload.toString());
            if (!Boolean.TRUE.equals(shown)) {
                return false;
            }
            if (runCheck) {
                checkUpdate();
            }
            return true;
        } catch (Throwable t) {
            QuantaClient.e("[update_sheet] show failed: " + t);
            return false;
        }
    }

    public static void refresh() {
        try {
            if (!QuantaDexLoader.isReady(QuantaClient.dex)) {
                return;
            }
            if (sheetBool("hasActive")) {
                QuantaClient.runUi(new Runnable() {
                    public void run() {
                        try {
                            sheetCall(null, "refreshAction", new Class<?>[0]);
                        } catch (Throwable t) {
                            QuantaClient.e("[update_sheet] refresh failed: " + t);
                        }
                    }
                });
            }
        } catch (Throwable t) {
            QuantaClient.e("[update_sheet] refresh failed: " + t);
        }
    }

    public static void checkUpdate() {
        if (!updatePlugin || updateDownloading) {
            return;
        }
        if (QuantaUpdater.isChecking()) {
            return;
        }
        try {
            sheetCall(null, "setChecking", new Class<?>[]{String.class}, checkedText());
        } catch (Throwable t) {
            QuantaClient.e("[update_sheet] check failed: " + t);
            return;
        }
        try {
            QuantaClient.python("nativeUpdateRegister");
            QuantaUpdater.checkUpdates(false, false);
        } catch (Throwable t) {
            QuantaClient.e("[update_sheet] check failed: " + t);
            try {
                sheetCall(null, "setFailed", new Class<?>[0]);
            } catch (Throwable ignored) {
            }
        }
    }

    private static Object changelogEntities() {
        try {
            PyObject result = QuantaClient.python("nativeChangelogEntities");
            return result == null ? null : result.toJava(Object.class);
        } catch (Throwable t) {
            return null;
        }
    }

    private static void applyAvailable() throws Exception {
        JSONObject state = new JSONObject(QuantaUpdater.updateState());
        JSONObject payload = new JSONObject();
        payload.put("version", state.optString("version", ""));
        payload.put("build", state.optInt("build", 0));
        payload.put("changelog", state.optString("changelog", ""));
        sheetCall(null, "applyAvailable",
            new Class<?>[]{String.class, Object.class},
            payload.toString(), changelogEntities());
    }

    public static void onCheckResult(boolean plugin, boolean newer,
            boolean failed, boolean showOnLoad, String iconJson) {
        try {
            if (!QuantaDexLoader.isReady(QuantaClient.dex)) {
                if (newer) {
                    QuantaClient.i("[updater] update sheet skipped: dex not ready");
                    ota("sheet_show_failed", "failed", "dex_not_ready");
                }
                return;
            }
            if (sheetBool("hasActive")) {
                if (newer && showOnLoad) {
                    QuantaClient.i("[updater] startup sheet skipped: update sheet already active");
                    ota("sheet_show_failed", "failed", "already_active");
                }
                if (failed) {
                    sheetCall(null, "setFailed", new Class<?>[0]);
                } else if (newer) {
                    updatePlugin = plugin;
                    applyAvailable();
                    ota("sheet_shown", "ok", "manual");
                } else {
                    sheetCall(null, "applyLatest", new Class<?>[]{String.class},
                        checkedText());
                }
                return;
            }
            if (failed) {
                if (!showOnLoad) {
                    QuantaClient.bulletin("error",
                        QuantaClient.string("update_failed", "Update failed"));
                }
                return;
            }
            if (newer) {
                try {
                    if (!plugin || QuantaUpdater.pendingUpdate() == null) {
                        JSONObject state = new JSONObject(QuantaUpdater.updateState());
                        QuantaClient.i("[updater] startup sheet skipped: no pending update"
                            + " build=" + state.optInt("build", 0)
                            + " dismissed=" + QuantaClient.storeInt("update_dismissed_build", 0)
                            + " hasDocument=" + state.optBoolean("hasDocument", false));
                        ota("sheet_show_failed", "failed",
                            !state.optBoolean("hasDocument", false) ? "no_document"
                                : state.optInt("build", 0) != 0
                                    && state.optInt("build", 0)
                                        <= QuantaClient.storeInt(
                                            "update_dismissed_build", 0)
                                    ? "dismissed" : "no_pending");
                        return;
                    }
                } catch (Throwable t) {
                    QuantaClient.i("[updater] startup sheet skipped: pending check failed: " + t);
                    ota("sheet_show_failed", "failed", "pending_failed");
                    return;
                }
                if (showOnLoad) {
                    showStartupWhenEngineReady(plugin);
                    return;
                }
                if (showUpdateSheet(plugin, false, null, iconJson)) {
                    applyAvailable();
                    ota("sheet_shown", "ok", "manual");
                } else {
                    ota("sheet_show_failed", "failed", "show_false");
                }
            } else if (!showOnLoad) {
                QuantaClient.bulletin("info",
                    QuantaClient.string("already_uptodate", "Already up to date"));
            }
        } catch (Throwable t) {
            QuantaClient.e("[update_sheet] check result failed: " + t);
        }
    }

    private static Object engineObserver;

    private static void showStartupWhenEngineReady(final boolean plugin) {
        if (QuantaUpdater.isEngineReady()) {
            QuantaClient.i("[updater] engine ready, showing startup sheet");
            showStartup(plugin, null, false);
            return;
        }
        if (engineObserver != null) {
            QuantaClient.i("[updater] engine ready observer already registered");
            return;
        }
        QuantaClient.i("[updater] waiting engine ready wakeup for startup sheet");
        try {
            Class<?> ncClass = QuantaClient.cls(
                "org.telegram.messenger.NotificationCenter");
            final Object center = QuantaClient.call(ncClass, "getGlobalInstance",
                new Class<?>[0]);
            final int event = ncClass.getField("pluginsUpdated").getInt(null);
            Class<?> delegateClass = QuantaClient.cls(
                "org.telegram.messenger.NotificationCenter$NotificationCenterDelegate");
            final Object[] self = new Object[1];
            self[0] = java.lang.reflect.Proxy.newProxyInstance(
                delegateClass.getClassLoader(), new Class<?>[]{delegateClass},
                new java.lang.reflect.InvocationHandler() {
                    public Object invoke(Object proxy,
                            java.lang.reflect.Method method, Object[] args) {
                        Object objectResult = com.quanta.core.QuantaClient.proxyObjectMethod(proxy, method, args);
                        if (objectResult != com.quanta.core.QuantaClient.proxyUnhandled) return objectResult;
                        if (!"didReceivedNotification".equals(method.getName())
                                || !QuantaUpdater.isEngineReady()) {
                            return com.quanta.core.QuantaClient.proxyDefault(method);
                        }
                        QuantaClient.removeObserverMain(center, self[0],
                            event, "update engine");
                        if (engineObserver == self[0]) engineObserver = null;
                        QuantaClient.i("[updater] engine ready after wakeup, showing startup sheet");
                        QuantaClient.runUi(new Runnable() {
                            public void run() {
                                showStartup(plugin, null, false);
                            }
                        });
                        return com.quanta.core.QuantaClient.proxyDefault(method);
                    }
                });
            engineObserver = self[0];
            QuantaClient.call(center, "addObserver",
                new Class<?>[]{delegateClass, int.class}, self[0], event);
            try {
                Class<?> controllerClass = QuantaClient.cls(
                    "com.exteragram.messenger.plugins.PluginsController");
                Object controller = QuantaClient.call(controllerClass,
                    "getInstance", new Class<?>[0]);
                java.lang.reflect.Field stoppingField =
                    controllerClass.getDeclaredField("stopping");
                stoppingField.setAccessible(true);
                if (stoppingField.getBoolean(controller)) {
                    QuantaClient.call(controller, "init",
                        new Class<?>[]{Runnable.class}, new Runnable() {
                            public void run() {
                                QuantaClient.i("[updater] engine init callback, showing startup sheet");
                                QuantaClient.runUi(new Runnable() {
                                    public void run() {
                                        showStartup(plugin, null, false);
                                    }
                                });
                            }
                        });
                }
            } catch (Throwable t) {
                QuantaClient.i("[updater] engine init callback unavailable: " + t);
            }
            if (QuantaUpdater.isEngineReady()) {
                QuantaClient.removeObserverMain(center, self[0], event,
                    "update engine");
                if (engineObserver == self[0]) engineObserver = null;
                QuantaClient.i("[updater] engine ready, showing startup sheet");
                showStartup(plugin, null, false);
            }
        } catch (Throwable t) {
            QuantaClient.e("[updater] engine ready wakeup failed: " + t);
            ota("sheet_show_failed", "failed", "engine_callback");
        }
    }

    public static boolean showStartup(boolean plugin, Activity activity,
            boolean preview) {
        try {
            activity = launchActivity(activity);
            if (activity == null) {
                QuantaClient.e("[update_sheet] startup show failed: no activity");
                if (!preview) {
                    ota("sheet_show_failed", "failed", "no_activity");
                }
                return false;
            }
            JSONObject state = new JSONObject(QuantaUpdater.updateState());
            JSONObject payload = new JSONObject();
            payload.put("version", state.optString("version", ""));
            payload.put("build", state.optInt("build", 0));
            payload.put("stickerPack", state.isNull("stickerPack")
                ? JSONObject.NULL : state.optString("stickerPack"));
            payload.put("stickerIndex", state.optInt("stickerIndex", 0));
            payload.put("changelog", state.optString("changelog", ""));
            payload.put("strings", updateStrings());
            startupPlugin = plugin;
            startupPreview = preview;
            Object shown = sheetCall(activity, "showStartup",
                new Class<?>[]{Activity.class, String.class, Object.class},
                activity, payload.toString(), changelogEntities());
            boolean result = Boolean.TRUE.equals(shown);
            QuantaClient.i("[updater] startup sheet show result: " + result
                + " preview=" + preview);
            if (!preview) {
                ota(result ? "sheet_shown" : "sheet_show_failed",
                    result ? "ok" : "failed", result ? "startup" : "show_false");
            }
            return result;
        } catch (Throwable t) {
            QuantaClient.e("[update_sheet] startup show failed: " + t);
            if (!preview) {
                ota("sheet_show_failed", "failed", "exception");
            }
            return false;
        }
    }

    private static void saveDismissedBuild() {
        try {
            int build = new JSONObject(QuantaUpdater.updateState()).optInt("build", 0);
            if (build != 0) {
                QuantaClient.storeSet("update_dismissed_build", build);
            }
        } catch (Throwable ignored) {
        }
    }

    public static void downloadProgressUi(final long done, final long total) {
        QuantaClient.runUi(new Runnable() {
            public void run() {
                try {
                    sheetCall(null, "downloadProgress",
                        new Class<?>[]{long.class, long.class}, done, total);
                } catch (Throwable ignored) {
                }
            }
        });
    }

    public static void downloadFinishedUi(final boolean success) {
        updateDownloading = false;
        QuantaClient.i("[update_sheet] download finished ui success="
            + success);
        QuantaClient.postTeardown(new Runnable() {
            public void run() {
                try {
                    sheetCall(null, "downloadFinished",
                        new Class<?>[]{boolean.class}, success);
                } catch (Throwable t) {
                    QuantaClient.e("[update_sheet] download finished"
                        + " sheet call failed: " + t);
                }
            }
        });
    }

    public static void updateAction(String action, String value) {
        try {
            if ("check".equals(action)) {
                checkUpdate();
            } else if ("download".equals(action)) {
                QuantaClient.i("[update_sheet] download start");
                ota("update_tapped", "ok", "manual");
                updateDownloading = true;
                try {
                    QuantaClient.python("nativeUpdateFlowDownload", true);
                } catch (Throwable t) {
                    QuantaClient.e("[update_sheet] download start failed: " + t);
                    updateDownloading = false;
                    sheetCall(null, "downloadStartFailed", new Class<?>[0]);
                }
            } else if ("branch".equals(action)) {
                int index = Integer.parseInt(value);
                int[] values = branchValues();
                if (index < 0 || index >= values.length) {
                    return;
                }
                int branchValue = values[index];
                int current;
                try {
                    current = QuantaServerConfig.updateBranch();
                } catch (Throwable t) {
                    current = 0;
                }
                if (branchValue == current) {
                    QuantaClient.i("[update_sheet] branch unchanged value=" + branchValue);
                    return;
                }
                try {
                    QuantaServerConfig.setUpdateBranch(branchValue);
                } catch (Throwable t) {
                    QuantaClient.e("[update_sheet] branch save failed: " + t);
                    return;
                }
                try {
                    if (!QuantaUpdater.isClosed()) {
                        QuantaServerConfig.fetchAsync();
                    }
                } catch (Throwable ignored) {
                }
                QuantaClient.i("[update_sheet] branch changed value=" + branchValue);
                sheetCall(null, "branchSelected", new Class<?>[]{int.class}, index);
                if (!updateDownloading) {
                    checkUpdate();
                }
            } else if ("dismiss".equals(action)) {
                String installed = value;
                String state = "";
                int colon = value == null ? -1 : value.indexOf(':');
                if (colon >= 0) {
                    installed = value.substring(0, colon);
                    state = value.substring(colon + 1);
                }
                if (updatePlugin && !"1".equals(installed) && "2".equals(state)) {
                    saveDismissedBuild();
                    ota("sheet_dismissed", "ok", "manual");
                }
                updatePlugin = false;
                updateDownloading = false;
            }
        } catch (Throwable t) {
            throw new RuntimeException(t);
        }
    }

    public static void startupAction(String action, String value) {
        try {
            if ("update".equals(action)) {
                ota("update_tapped", "ok", "startup");
                try {
                    QuantaClient.python("nativeUpdateFlowDownload", false);
                } catch (Throwable t) {
                    QuantaClient.e("[update_sheet] startup download failed: " + t);
                    sheetCall(null, "startupInstallFailed", new Class<?>[0]);
                    return;
                }
                sheetCall(null, "dismissStartup", new Class<?>[0]);
            } else if ("dismiss".equals(action)) {
                if (startupPlugin && !"1".equals(value) && !startupPreview) {
                    saveDismissedBuild();
                    ota("sheet_dismissed", "ok", "startup");
                }
                startupPlugin = false;
                startupPreview = false;
            }
        } catch (Throwable t) {
            throw new RuntimeException(t);
        }
    }
}
