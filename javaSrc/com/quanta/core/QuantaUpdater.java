package com.quanta.core;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public class QuantaUpdater {

    private static volatile boolean checking = false;
    private static volatile boolean closed = false;
    private static String latestVersion = null;
    private static boolean hasDocument = false;
    private static int updateBuild = 0;
    private static String changelog = "";
    private static String stickerPack = null;
    private static int stickerIndex = 0;
    private static String targetedShownFor = null;
    private static String targetedBusyFor = null;
    private static int updaterGeneration = 0;
    private static int checkingOwner = 0;
    private static int targetedShownOwner = 0;
    private static int targetedBusyOwner = 0;
    private static int nextOwner = 0;

    private static boolean current(int owner, int clientGen) {
        synchronized (QuantaUpdater.class) {
            return !closed && owner == updaterGeneration
                && QuantaClient.lifecycleCurrent(clientGen);
        }
    }

    private static void clearChecking(int owner) {
        synchronized (QuantaUpdater.class) {
            if (checkingOwner == owner) {
                checkingOwner = 0;
                checking = false;
            } else {
                QuantaClient.i("quanta.updater: stale checking clear skipped owner="
                    + owner + " current=" + checkingOwner);
            }
        }
    }

    public static void init(String json) {
        QuantaClient.init(json);
    }

    public static void setClosed(boolean value) {
        synchronized (QuantaUpdater.class) {
            if (closed == value) {
                QuantaClient.i("quanta.updater: closed rebind no-op gen="
                    + updaterGeneration);
                return;
            }
            closed = value;
            updaterGeneration++;
            if (value) {
                targetedShownFor = null;
                targetedShownOwner = 0;
                checking = false;
                checkingOwner = 0;
            }
            QuantaClient.i("quanta.updater: closed=" + value + " gen="
                + updaterGeneration + " targetedBusy=" + targetedBusyFor
                + " owner=" + targetedBusyOwner);
        }
    }

    public static boolean isChecking() {
        return checking;
    }

    public static boolean isClosed() {
        return closed;
    }

    public static String updateState() {
        try {
            JSONObject state = new JSONObject();
            state.put("version", latestVersion == null ? JSONObject.NULL : latestVersion);
            state.put("build", updateBuild);
            state.put("changelog", changelog);
            state.put("stickerPack", stickerPack == null ? JSONObject.NULL : stickerPack);
            state.put("stickerIndex", stickerIndex);
            state.put("hasDocument", hasDocument);
            return state.toString();
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaUpdater", "updateState: caught Throwable", t);
            return "{}";
        }
    }

    private static void ota(String event, String result, String reason,
            int targetBuild) {
        QuantaServerConfig.Telemetry.ota(event, result, reason, targetBuild);
    }

    private static void fail() {
        QuantaClient.runUi(new Runnable() {
            public void run() {
                QuantaClient.bulletinUi("error",
                    QuantaClient.string("update_failed", "Update failed"));
            }
        });
    }

    private static boolean currentBuildBad() {
        try {
            return QuantaServerConfig.isBuildBad(Integer.parseInt(QuantaClient.build));
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaUpdater", "currentBuildBad: caught Throwable", t);
            return false;
        }
    }

    static int compareVersion(String latest, String current) {
        int[][] latestParts = normalizeVersion(latest);
        int[][] currentParts = normalizeVersion(current);
        if (latestParts == null || currentParts == null) {
            return 0;
        }
        int[] leftRelease = latestParts[0];
        int[] rightRelease = currentParts[0];
        int length = Math.max(leftRelease.length, rightRelease.length);
        for (int idx = 0; idx < length; idx++) {
            int left = idx < leftRelease.length ? leftRelease[idx] : 0;
            int right = idx < rightRelease.length ? rightRelease[idx] : 0;
            if (left != right) {
                return left > right ? 1 : -1;
            }
        }
        for (int part = 1; part < latestParts.length; part++) {
            for (int idx = 0; idx < latestParts[part].length; idx++) {
                if (latestParts[part][idx] != currentParts[part][idx]) {
                    return latestParts[part][idx] > currentParts[part][idx] ? 1 : -1;
                }
            }
        }
        return 0;
    }

    private static int[][] normalizeVersion(String raw) {
        try {
            String text = raw.trim().toLowerCase();
            if (text.length() == 0) {
                return null;
            }
            int plus = text.indexOf('+');
            if (plus >= 0) {
                text = text.substring(0, plus);
            }
            java.util.regex.Matcher match = java.util.regex.Pattern.compile(
                "^(?:(\\d+)!)?(\\d+(?:\\.\\d+)*)"
                + "(?:[-_.]?(a|b|c|rc|alpha|beta|pre|preview)[-_.]?(\\d*))?"
                + "(?:[-_.]?post[-_.]?(\\d*))?"
                + "(?:[-_.]?dev[-_.]?(\\d*))?$").matcher(text);
            if (!match.matches()) {
                return null;
            }
            if (match.group(1) != null) {
                Integer.parseInt(match.group(1));
            }
            String[] segments = match.group(2).split("\\.");
            int[] release = new int[segments.length];
            for (int idx = 0; idx < segments.length; idx++) {
                release[idx] = Integer.parseInt(segments[idx]);
            }
            int rank;
            int preNum = 0;
            String pre = match.group(3);
            String devDigits = match.group(6);
            if (pre != null) {
                if (pre.startsWith("alpha") || pre.equals("a")) {
                    rank = 0;
                } else if (pre.startsWith("beta") || pre.equals("b")) {
                    rank = 1;
                } else {
                    rank = 2;
                }
                String digits = match.group(4);
                preNum = digits == null || digits.length() == 0 ? 0 : Integer.parseInt(digits);
            } else if (devDigits != null) {
                rank = -1;
            } else {
                rank = 3;
            }
            String postDigits = match.group(5);
            int postPresent = postDigits == null ? 0 : 1;
            int postNum = postDigits == null || postDigits.length() == 0
                ? 0 : Integer.parseInt(postDigits);
            int devPresent = devDigits == null ? 0 : 1;
            int devNum = devDigits == null || devDigits.length() == 0
                ? 0 : Integer.parseInt(devDigits);
            return new int[][]{release, {rank, preNum}, {postPresent, postNum},
                {devPresent == 1 ? 0 : 1, devNum}};
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaUpdater", "normalizeVersion: caught Throwable", t);
            return null;
        }
    }

    public static boolean isNewer(String latest, String current) {
        try {
            return compareVersion(latest, current) > 0;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaUpdater", "isNewer: caught Throwable", t);
            return false;
        }
    }

    public static String pendingUpdate() {
        if (latestVersion == null || latestVersion.length() == 0 || !hasDocument) {
            return null;
        }
        int dismissed = QuantaClient.storeInt("update_dismissed_build", 0);
        if (updateBuild != 0 && updateBuild <= dismissed && !currentBuildBad()) {
            return null;
        }
        try {
            JSONObject state = new JSONObject();
            state.put("version", latestVersion);
            state.put("build", updateBuild);
            return state.toString();
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaUpdater", "pendingUpdate: caught Throwable", t);
            return null;
        }
    }

    public static void checkUpdates(final boolean showOnLoad, final boolean preview) {
        final int owner;
        final int clientGen = QuantaClient.lifecycleGeneration();
        synchronized (QuantaUpdater.class) {
            if (closed) {
                QuantaClient.i("quanta.updater: check skipped closed");
                return;
            }
            if (checking) {
                QuantaClient.i("quanta.updater: check duplicate skipped owner="
                    + checkingOwner);
                return;
            }
            checking = true;
            owner = updaterGeneration;
            checkingOwner = owner;
        }
        try {
            Thread thread = QuantaClient.newThread(new Runnable() {
                public void run() {
                    fetchAndReport(showOnLoad, preview, owner, clientGen);
                }
            });
            thread.setDaemon(true);
            thread.start();
        } catch (Throwable t) {
            clearChecking(owner);
            QuantaClient.e("quanta.updater: check spawn failed: " + t);
        }
    }

    private static void fetchAndReport(boolean showOnLoad, boolean preview, int owner, int clientGen) {
        int branchSetting = QuantaServerConfig.updateBranch();
        int branch = branchSetting == 3 ? 0 : branchSetting;
        try {
            if (branch == 2 && !QuantaServerConfig.isDev()) {
                branch = 0;
            }
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaUpdater", "fetchAndReport: caught Throwable", ignored);
        }
        String[] branchTags = {"update_stable", "update_beta", "update_dev"};
        String tag = branchTags[Math.min(2, Math.max(0, branch))];
        final boolean showOnLoadFinal = showOnLoad;
        final boolean previewFinal = preview;
        try {
            fetchUpdate(tag, showOnLoadFinal, previewFinal, owner, clientGen);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaUpdater", "fetchAndReport: caught Throwable", t);
            QuantaClient.e("quanta.updater: fetch failed: " + t);
            clearChecking(owner);
        }
    }

    private static void fetchUpdate(String tag, boolean showOnLoad, boolean preview, int owner, int clientGen) {
        try {
            String channel = "QuantaConfig";
            if (!current(owner, clientGen)) {
                QuantaClient.i("quanta.updater: fetch stale skipped");
                clearChecking(owner);
                return;
            }
            String raw = QuantaClient.pythonString("nativeResolveUpdate", channel, tag);
            if (!current(owner, clientGen)) {
                QuantaClient.i("quanta.updater: fetch result stale skipped");
                clearChecking(owner);
                return;
            }
            JSONObject info = raw == null ? new JSONObject() : new JSONObject(raw);
            String version = info.optString("version", null);
            if (version == null || version.length() == 0) {
                clearChecking(owner);
                if (!preview) {
                    ota("check_result", "failed", "resolve_failed", 0);
                }
                reportError(showOnLoad, owner, clientGen);
                return;
            }
            int sticker = 0;
            try {
                sticker = info.optInt("sticker", 0);
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaUpdater", "fetchUpdate: caught Throwable", ignored);
            }
            onInfo(version, info.optString("text", null),
                info.has("pack") && !info.isNull("pack") ? info.optString("pack") : null,
                sticker, info.optInt("build", 0), showOnLoad, preview,
                info.optBoolean("hasDocument", false), owner, clientGen);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaUpdater", "fetchUpdate: caught Throwable", t);
            QuantaClient.e("quanta.updater: fetch failed: " + t);
            clearChecking(owner);
            if (!preview && current(owner, clientGen)) {
                ota("check_result", "failed", "exception", 0);
            }
            reportError(showOnLoad, owner, clientGen);
        }
    }

    private static void onInfo(String version, String textMsgId, String pack, int sticker,
            int build, boolean showOnLoad, boolean preview, boolean hasDoc,
            final int owner, final int clientGen) {
        try {
            if (!current(owner, clientGen)) {
                QuantaClient.i("quanta.updater: info stale skipped");
                return;
            }
            String changelogText = "";
            try {
                String raw = QuantaClient.pythonString("nativeChangelog", textMsgId);
                if (raw != null) {
                    changelogText = new JSONObject(raw).optString("text", "");
                }
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaUpdater", "onInfo: caught Throwable", t);
                QuantaClient.e("[updater] extract changelog failed: " + t);
            }
            int curBuild = 0;
            try {
                curBuild = Integer.parseInt(QuantaClient.build);
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaUpdater", "onInfo: caught Throwable", ignored);
            }
            boolean newerVer = version != null && version.length() > 0
                && isNewer(version, QuantaClient.version);
            boolean newerBuild = build != 0
                && (build > curBuild || (currentBuildBad() && build != curBuild));
            boolean newer = newerVer || newerBuild;
            if (!current(owner, clientGen)) return;
            try {
                QuantaClient.storeSet("update_last_checked",
                    (int) (System.currentTimeMillis() / 1000));
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaUpdater", "onInfo: caught Throwable", ignored);
            }
            if (preview) {
                latestVersion = version;
                hasDocument = hasDoc;
                updateBuild = build;
                changelog = changelogText;
                stickerPack = pack;
                stickerIndex = sticker;
                QuantaClient.runUi(new Runnable() {
                    public void run() {
                        try {
                            if (!current(owner, clientGen)) return;
                            QuantaClient.python("nativeUpdatePreview");
                        } catch (Throwable t) {
                            com.quanta.core.QuantaLog.e("QuantaUpdater", "run: caught Throwable", t);
                            QuantaClient.e("quanta.updater: preview sheet failed: " + t);
                        }
                    }
                });
                return;
            }
            if (newer) {
                latestVersion = version;
                hasDocument = hasDoc;
                updateBuild = build;
                changelog = changelogText;
                stickerPack = pack;
                stickerIndex = sticker;
                QuantaClient.i("quanta.updater: update available: " + QuantaClient.version
                    + " (build " + curBuild + ") -> " + version + " (build " + build + ")");
                ota("check_result", "update_available",
                    hasDoc ? "" : "no_document", build);
            } else {
                QuantaClient.i("quanta.updater: already up to date");
                hasDocument = false;
                ota("check_result", "up_to_date", "", build);
            }
            final boolean newerFinal = newer;
            final boolean showOnLoadFinal = showOnLoad;
            QuantaClient.runUi(new Runnable() {
                public void run() {
                    try {
                        if (!current(owner, clientGen)) return;
                        QuantaClient.python("nativeUpdateCheckResult", newerFinal, false,
                            showOnLoadFinal);
                    } catch (Throwable t) {
                        com.quanta.core.QuantaLog.e("QuantaUpdater", "run: caught Throwable", t);
                        Throwable cause = t.getCause();
                        QuantaClient.e("quanta.updater: sheet result failed: " + t
                            + " cause: " + cause
                            + " root: " + (cause == null ? null : cause.getCause()));
                    }
                }
            });
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaUpdater", "onInfo: caught Throwable", t);
            QuantaClient.e("quanta.updater: " + t);
        } finally {
            clearChecking(owner);
        }
    }

    private static void reportError(boolean showOnLoad) {
        reportError(showOnLoad, updaterGeneration, QuantaClient.lifecycleGeneration());
    }

    private static void reportError(boolean showOnLoad, final int owner,
            final int clientGen) {
        if (!current(owner, clientGen)) return;
        final boolean showOnLoadFinal = showOnLoad;
        QuantaClient.runUi(new Runnable() {
            public void run() {
                try {
                    if (!current(owner, clientGen)) return;
                    QuantaClient.python("nativeUpdateCheckResult", false, true, showOnLoadFinal);
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.e("QuantaUpdater", "run: caught Throwable", t);
                    QuantaClient.e("quanta.updater: sheet failure failed: " + t);
                }
            }
        });
        try {
            QuantaClient.storeSet("update_last_checked",
                (int) (System.currentTimeMillis() / 1000));
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaUpdater", "reportError: caught Throwable", ignored);
        }
    }

    static boolean isEngineReady() {
        try {
            Class<?> controllerClass = QuantaClient.cls(
                "com.exteragram.messenger.plugins.PluginsController");
            Object available = QuantaClient.call(controllerClass,
                "isPluginEngineAvailable", new Class<?>[0]);
            if (!QuantaClient.truthy(available)) {
                return false;
            }
            Object controller = QuantaClient.call(controllerClass, "getInstance",
                new Class<?>[0]);
            Object initialized = QuantaClient.call(controller, "isInitialized",
                new Class<?>[0]);
            return QuantaClient.truthy(initialized);
        } catch (ClassNotFoundException | NoSuchMethodException ex) {
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean waitForEngine(int owner, int clientGen) {
        long deadline = System.currentTimeMillis() + 60000;
        while (!isEngineReady()) {
            if (!current(owner, clientGen) || System.currentTimeMillis() >= deadline) {
                return false;
            }
            try {
                Thread.sleep(500);
            } catch (InterruptedException ex) {
                return false;
            }
        }
        return true;
    }

    public static void downloadAndInstall(final boolean hasProgress, final boolean hasFinished) {
        if (latestVersion == null || latestVersion.length() == 0 || !hasDocument) {
            ota("download_result", "failed", "no_document", updateBuild);
            fail();
            if (hasFinished) {
                QuantaClient.python("nativeUpdateFinished", false);
            }
            return;
        }
        QuantaClient.i("quanta.updater: downloading v" + latestVersion + " from channel");
        if (!hasProgress) {
            QuantaClient.runUi(new Runnable() {
                public void run() {
                    QuantaClient.bulletin("info",
                        QuantaClient.string("downloading_update", "Downloading update..."));
                }
            });
        }
        final String versionFinal = latestVersion;
        final int owner;
        final int clientGen = QuantaClient.lifecycleGeneration();
        synchronized (QuantaUpdater.class) {
            if (closed) return;
            owner = updaterGeneration;
        }
        Thread thread = QuantaClient.newThread(new Runnable() {
            public void run() {
                try {
                    if (!waitForEngine(owner, clientGen)) {
                        if (!current(owner, clientGen)) {
                            return;
                        }
                        QuantaClient.e("quanta.updater: engine not ready, download aborted");
                        ota("download_result", "failed", "engine_not_ready",
                            updateBuild);
                        fail();
                        finishExternal(hasFinished, false);
                        return;
                    }
                    File cacheDir = new File(QuantaClient.cacheDir, "quanta");
                    cacheDir.mkdirs();
                    String tmpPath = new File(cacheDir,
                        "quanta_update." + owner + "-" + clientGen + ".eaf").getPath();
                    boolean got = QuantaClient.pythonBool("nativeDownloadUpdate", tmpPath,
                        hasProgress);
                    if (!current(owner, clientGen)) {
                        QuantaClient.i("quanta.updater: download result stale skipped");
                        return;
                    }
                    if (!got) {
                        QuantaClient.e("quanta.updater: download failed");
                        ota("download_result", "failed", "download_failed",
                            updateBuild);
                        fail();
                        finishExternal(hasFinished, false);
                        return;
                    }
                    QuantaClient.i("quanta.updater: copied to " + tmpPath);
                    ota("download_result", "ok", "", updateBuild);
                    QuantaClient.i("quanta.updater: install start v"
                        + versionFinal);
                    installInternal(tmpPath, versionFinal, 1, null, 0,
                        owner, clientGen);
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.e("QuantaUpdater", "run: caught Throwable", t);
                    QuantaClient.e("quanta.updater: download failed: " + t);
                    ota("download_result", "failed", "exception", updateBuild);
                    if (current(owner, clientGen)) {
                        fail();
                        finishExternal(hasFinished, false);
                    }
                }
            }
        });
        thread.setDaemon(true);
        thread.start();
    }

    public static void downloadProgress(long done, long total) {
        try {
            QuantaClient.python("nativeUpdateProgress", done, total);
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaUpdater", "downloadProgress: caught Throwable", ignored);
        }
    }

    private static void finishExternal(boolean hasFinished, boolean ok) {
        if (hasFinished) {
            QuantaClient.python("nativeUpdateFinished", ok);
        }
    }

    private static void finishTargeted(boolean ok, String filename) {
        finishTargeted(ok, filename, targetedBusyOwner,
            updaterGeneration, QuantaClient.lifecycleGeneration());
    }

    private static void finishTargeted(boolean ok, String filename, int busyOwner,
            int owner, int clientGen) {
        boolean owned;
        synchronized (QuantaUpdater.class) {
            owned = busyOwner != 0 && busyOwner == targetedBusyOwner
                && filename != null && filename.equals(targetedBusyFor);
            if (owned) {
                targetedBusyFor = null;
                targetedBusyOwner = 0;
            }
            if (!ok && filename != null && filename.equals(targetedShownFor)
                    && targetedShownOwner == owner) {
                targetedShownFor = null;
                targetedShownOwner = 0;
            }
        }
        if (!owned) {
            QuantaClient.i("quanta.updater: targeted finish stale skipped file="
                + filename + " owner=" + busyOwner);
            return;
        }
        if (!current(owner, clientGen)) {
            QuantaClient.i("quanta.updater: targeted finish stale"
                + " busyCleared=true ok=" + ok + " file=" + filename);
            return;
        }
        try {
            QuantaClient.python("nativeTargetedFinished", ok, filename);
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaUpdater", "finishTargeted: caught Throwable", ignored);
        }
        if (!ok && current(owner, clientGen)) {
            QuantaClient.i("quanta.updater: targeted install failed, reshowing sheet "
                + filename);
            maybeShowTargetedUpdate();
        }
    }

    public static JSONObject parseMetainfo(String text) {
        JSONObject info = new JSONObject();
        for (String line : text.split("\n")) {
            if (line.length() == 0 || Character.isWhitespace(line.charAt(0))
                    || !line.contains(":")) {
                continue;
            }
            int colon = line.indexOf(':');
            String key = line.substring(0, colon).trim();
            String value = line.substring(colon + 1).trim();
            if (value.length() == 0) {
                continue;
            }
            if (value.length() >= 2 && value.charAt(0) == value.charAt(value.length() - 1)
                    && (value.charAt(0) == '"' || value.charAt(0) == '\'')) {
                value = value.substring(1, value.length() - 1);
            }
            try {
                info.put(key, value);
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaUpdater", "parseMetainfo: caught Throwable", ignored);
            }
        }
        return info;
    }

    private static Object findEngineForFile(String tmpPath) throws Exception {
        Class<?> controllerClass = QuantaClient.cls(
            "com.exteragram.messenger.plugins.PluginsController");
        Object engines = QuantaClient.call(controllerClass, "getEngines", new Class<?>[0]);
        Map<?, ?> map = (Map<?, ?>) engines;
        Class<?> messageObjectClass = QuantaClient.cls(
            "org.telegram.messenger.MessageObject");
        File file = new File(tmpPath);
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            try {
                Object engine = entry.getValue();
                if (engine == null) {
                    continue;
                }
                Object claimed = QuantaClient.call(engine, "isPlugin",
                    new Class<?>[]{File.class, messageObjectClass}, file, null);
                if (QuantaClient.truthy(claimed)) {
                    return new Object[]{String.valueOf(entry.getKey()), engine};
                }
            } catch (Throwable t) {
                QuantaClient.d("[updater] isPlugin check failed for " + entry.getKey() + ": " + t);
            }
        }
        return null;
    }

    private static boolean hasDotDotSegment(String name) {
        for (String segment : name.split("/")) {
            if (segment.equals("..")) {
                return true;
            }
        }
        return false;
    }

    public static void install(String tmpPath, String version, int finishedMode) {
        installInternal(tmpPath, version, finishedMode, null, 0,
            updaterGeneration, QuantaClient.lifecycleGeneration());
    }

    private static void finishInstall(int finishedMode, boolean ok,
            String filename, String reason, int busyOwner, int owner, int clientGen) {
        boolean stale = !current(owner, clientGen);
        int target = updateBuild;
        if (filename != null) {
            try {
                target = Integer.parseInt(targetedBuild(filename));
            } catch (Throwable ignored) {
            }
        }
        QuantaClient.i("quanta.updater: install finish mode=" + finishedMode
            + " ok=" + ok + " reason=" + reason + " stale=" + stale
            + " target=" + target);
        ota("install_result", ok ? "ok" : "failed", reason, target);
        finishInstall(finishedMode, ok, filename, busyOwner, owner, clientGen);
    }

    private static void finishInstall(int finishedMode, boolean ok, String filename,
            int busyOwner, int owner, int clientGen) {
        if (finishedMode == 1) {
            if (current(owner, clientGen)) {
                finishExternal(true, ok);
            } else {
                QuantaClient.i("quanta.updater: install finish stale-ui"
                    + " via teardown mode=1 ok=" + ok);
                final boolean result = ok;
                QuantaClient.postTeardown(new Runnable() {
                    public void run() {
                        QuantaUpdateFlow.downloadFinishedUi(result);
                        QuantaClient.bulletin(result ? "success" : "error",
                            QuantaClient.string(result
                                ? "update_installed" : "update_failed",
                                result ? "Update installed" : "Update failed"));
                    }
                });
            }
        } else if (finishedMode == 2) {
            finishTargeted(ok, filename, busyOwner, owner, clientGen);
        }
    }

    private static void installInternal(final String tmpPath, final String version,
            final int finishedMode, final String filename, final int busyOwner,
            final int owner, final int clientGen) {
        if (!current(owner, clientGen)) {
            QuantaClient.i("quanta.updater: install stale_at_entry file="
                + filename + " mode=" + finishedMode);
            finishInstall(finishedMode, false, filename, "stale_at_entry",
                busyOwner, owner, clientGen);
            return;
        }
        try {
            File tmpFile = new File(tmpPath);
            if (!tmpFile.exists() || tmpFile.length() == 0) {
                QuantaClient.e("quanta.updater: tmp file missing or empty");
                fail();
                finishInstall(finishedMode, false, filename, "missing_file", busyOwner, owner, clientGen);
                return;
            }
            final JSONObject info;
            final List<String> staleTargets = new ArrayList<String>();
            try {
                ZipFile zip = new ZipFile(tmpFile);
                List<String> names = new ArrayList<String>();
                java.util.Enumeration<? extends ZipEntry> entries = zip.entries();
                while (entries.hasMoreElements()) {
                    names.add(entries.nextElement().getName());
                }
                if (!names.contains("main.py") && !names.contains("metainfo.yml")) {
                    QuantaClient.e("quanta.updater: not a valid elyx zip");
                    zip.close();
                    fail();
                    finishInstall(finishedMode, false, filename, "invalid_zip", busyOwner, owner, clientGen);
                    return;
                }
                if (!names.contains("metainfo.yml")) {
                    QuantaClient.e("quanta.updater: metainfo.yml missing");
                    zip.close();
                    fail();
                    finishInstall(finishedMode, false, filename, "metainfo_missing", busyOwner, owner, clientGen);
                    return;
                }
                ZipEntry metaEntry = zip.getEntry("metainfo.yml");
                info = parseMetainfo(new String(QuantaClient.readAll(
                    zip.getInputStream(metaEntry), 8192, 0), "UTF-8"));
                Class<?> controllerClass = QuantaClient.cls(
                    "com.exteragram.messenger.plugins.PluginsController");
                Object controller = QuantaClient.call(controllerClass, "getInstance",
                    new Class<?>[0]);
                File pluginsDir = (File) QuantaClient.call(controller, "getPluginsDir",
                    new Class<?>[0]);
                String pluginsPath = pluginsDir.getAbsolutePath();
                for (String name : names) {
                    if (name.equals("metainfo.yml") || name.equals("refmap.yml")
                            || name.startsWith("/") || hasDotDotSegment(name)) {
                        continue;
                    }
                    String top = name.equals("main.py") ? "quanta.py"
                        : name.split("/")[0];
                    String target = new File(pluginsPath, top).getPath();
                    if (!staleTargets.contains(target)) {
                        staleTargets.add(target);
                    }
                }
                zip.close();
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaUpdater", "installInternal: caught Throwable", t);
                QuantaClient.e("quanta.updater: zip validation failed: " + t);
                fail();
                finishInstall(finishedMode, false, filename, "zip_exception", busyOwner, owner, clientGen);
                return;
            }
            String metaId = info.optString("id", "");
            String metaName = info.optString("name", "");
            if (metaId.length() == 0 || metaName.length() == 0) {
                QuantaClient.e("quanta.updater: metainfo.yml missing id or name");
                fail();
                finishInstall(finishedMode, false, filename, "metainfo_invalid", busyOwner, owner, clientGen);
                return;
            }
            final Class<?> pluginClass = QuantaClient.cls(
                "com.exteragram.messenger.plugins.Plugin");
            final Object metadata = pluginClass
                .getConstructor(String.class, String.class).newInstance(metaId, metaName);
            String[][] setters = {
                {"description", "setDescription"},
                {"author", "setAuthor"},
                {"version", "setVersion"},
                {"icon", "setIcon"},
                {"app_version", "setAppVersion"},
                {"sdk_version", "setSdkVersion"}
            };
            for (String[] setter : setters) {
                if (info.has(setter[0])) {
                    QuantaClient.call(metadata, setter[1],
                        new Class<?>[]{String.class}, info.optString(setter[0]));
                }
            }
            final java.util.concurrent.atomic.AtomicBoolean callbackDone =
                new java.util.concurrent.atomic.AtomicBoolean();
            final Utilities.Callback<String> callback = new Utilities.Callback<String>() {
                public void run(String error) {
                    if (!callbackDone.compareAndSet(false, true)) {
                        QuantaClient.w("quanta.updater: duplicate install callback ignored"
                            + " owner=" + owner + " error=" + error);
                        return;
                    }
                    try {
                        File tmp = new File(tmpPath);
                        if (tmp.exists()) {
                            tmp.delete();
                        }
                    } catch (Throwable t) {
                        com.quanta.core.QuantaLog.e("QuantaUpdater", "run: caught Throwable", t);
                        QuantaClient.d("[updater] remove temp file failed: " + t);
                    }
                    boolean callbackOk = error == null || error.length() == 0;
                    boolean callbackStale = !current(owner, clientGen);
                    QuantaClient.i("quanta.updater: install callback ok="
                        + callbackOk + " mode=" + finishedMode
                        + " stale=" + callbackStale + " owner=" + owner
                        + " gen=" + updaterGeneration
                        + " error=" + error);
                    try {
                        if (callbackStale) {
                            QuantaClient.i("quanta.updater: stale cleanup"
                                + " skipped targets=" + staleTargets.size());
                        } else if (!callbackOk) {
                            QuantaClient.e("quanta.updater: install failed: " + error);
                            fail();
                        } else {
                            QuantaClient.i("quanta.updater: installed v" + version);
                            for (String target : staleTargets) {
                                try {
                                    QuantaClient.deleteRecursive(new File(target));
                                } catch (Throwable t) {
                                    com.quanta.core.QuantaLog.e("QuantaUpdater", "run: caught Throwable", t);
                                    QuantaClient.d("[updater] stale cleanup failed "
                                        + target + ": " + t);
                                }
                            }
                            QuantaClient.runUi(new Runnable() {
                                public void run() {
                                    QuantaClient.bulletin("success",
                                        QuantaClient.string("update_installed",
                                            "Update installed"));
                                }
                            });
                        }
                    } catch (Throwable t) {
                        com.quanta.core.QuantaLog.e("QuantaUpdater", "run: caught Throwable", t);
                        QuantaClient.e("quanta.updater: callback failed: " + t);
                    }
                    boolean ok = error == null || error.length() == 0;
                    if (ok && finishedMode == 2) {
                        QuantaServerConfig.clearTargetedUpdate(filename);
                        try { new File(targetedUpdateFile(filename)).delete(); }
                        catch (Throwable ignored) {}
                        QuantaClient.i("quanta.updater: targeted consumed " + filename);
                    }
                    finishInstall(finishedMode, ok, filename,
                        ok ? "" : "callback_error", busyOwner, owner, clientGen);
                }
            };
            Thread thread = QuantaClient.newThread(new Runnable() {
                public void run() {
                    if (!current(owner, clientGen)) {
                        finishInstall(finishedMode, false, filename, "stale",
                            busyOwner, owner, clientGen);
                        return;
                    }
                    try {
                        Object[] found = (Object[]) findEngineForFile(tmpPath);
                        if (found == null) {
                            Class<?> controllerClass = QuantaClient.cls(
                                "com.exteragram.messenger.plugins.PluginsController");
                            Object engines = QuantaClient.call(controllerClass, "getEngines",
                                new Class<?>[0]);
                            List<String> keys = new ArrayList<String>();
                            for (Object key : ((Map<?, ?>) engines).keySet()) {
                                keys.add(String.valueOf(key));
                            }
                            QuantaClient.e("quanta.updater: no engine claims file engines="
                                + keys);
                            fail();
                            finishInstall(finishedMode, false, filename, "engine_missing", busyOwner, owner, clientGen);
                            return;
                        }
                        final String engineKey = (String) found[0];
                        final Object engine = found[1];
                        QuantaClient.call(metadata, "setEngine",
                            new Class<?>[]{String.class}, engineKey);
                        Runnable loadFromEngine = new Runnable() {
                            public void run() {
                                if (!current(owner, clientGen)) {
                                    try {
                                        File tmp = new File(tmpPath);
                                        if (tmp.exists()) {
                                            tmp.delete();
                                        }
                                    } catch (Throwable ignored) {
                                        com.quanta.core.QuantaLog.e("QuantaUpdater", "run: caught Throwable", ignored);
                                    }
                                    finishInstall(finishedMode, false, filename,
                                        "stale_before_invoke", busyOwner,
                                        owner, clientGen);
                                    return;
                                }
                                try {
                                    Class<?> callbackClass = QuantaClient.cls(
                                        "org.telegram.messenger.Utilities$Callback");
                                    Class<?> delegateClass = null;
                                    java.lang.reflect.Method loadMethod = null;
                                    for (java.lang.reflect.Method method : engine.getClass()
                                            .getMethods()) {
                                        if (!method.getName().equals("loadPluginFromFile")) {
                                            continue;
                                        }
                                        Class<?>[] params = method.getParameterTypes();
                                        if (params.length != 3
                                                && params.length != 4) {
                                            continue;
                                        }
                                        if (!params[0].equals(String.class)
                                                || !params[1].equals(pluginClass)
                                                || !params[2].isAssignableFrom(callbackClass)) {
                                            continue;
                                        }
                                        loadMethod = method;
                                        delegateClass = params.length == 4
                                            ? params[3] : null;
                                        if (params.length == 4) {
                                            break;
                                        }
                                    }
                                    if (loadMethod == null) {
                                        throw new IllegalStateException(
                                            "loadPluginFromFile not found");
                                    }
                                    QuantaClient.i("quanta.updater: load invoke engine="
                                        + engineKey + " args="
                                        + loadMethod.getParameterTypes().length);
                                    if (loadMethod.getParameterTypes().length == 3) {
                                        loadMethod.invoke(engine, tmpPath,
                                            metadata, callback);
                                    } else {
                                        loadMethod.invoke(engine, tmpPath,
                                            metadata, callback, null);
                                    }
                                } catch (Throwable t) {
                                    com.quanta.core.QuantaLog.e("QuantaUpdater", "run: caught Throwable", t);
                                    callback.run(String.valueOf(t));
                                }
                            }
                        };
                        QuantaClient.i("quanta.updater: engine found key="
                            + engineKey);
                        loadFromEngine.run();
                    } catch (Throwable t) {
                        com.quanta.core.QuantaLog.e("QuantaUpdater", "run: caught Throwable", t);
                        QuantaClient.e("quanta.updater: install failed: " + t);
                        fail();
                        finishInstall(finishedMode, false, filename, "exception", busyOwner, owner, clientGen);
                    }
                }
            });
            thread.setDaemon(true);
            thread.start();
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaUpdater", "installInternal: caught Throwable", t);
            QuantaClient.e("quanta.updater: install failed: " + t);
            fail();
            finishInstall(finishedMode, false, filename, "exception", busyOwner, owner, clientGen);
        }
    }

    public static void previewStartupSheet() {
        try {
            checkUpdates(false, true);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaUpdater", "previewStartupSheet: caught Throwable", t);
            QuantaClient.e("[updater] preview check failed: " + t);
        }
    }

    public static void autoCheck() {
        try {
            checkUpdates(true, false);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaUpdater", "autoCheck: caught Throwable", t);
            QuantaClient.e("[updater] auto update check failed: " + t);
        }
    }

    public static void maybeShowTargetedUpdate() {
        String pending = null;
        final int owner;
        final int clientGen = QuantaClient.lifecycleGeneration();
        synchronized (QuantaUpdater.class) {
            owner = updaterGeneration;
        }
        try {
            final String filename = QuantaServerConfig.pendingTargetedUpdate();
            pending = filename;
            if (filename == null || !current(owner, clientGen)) {
                return;
            }
            long targetMeta = QuantaServerConfig.pendingTargetedMeta("build");
            int targetBuild = targetMeta > 0 ? (int) targetMeta
                : Integer.parseInt(targetedBuild(filename));
            int currentBuild = Integer.parseInt(QuantaClient.build);
            if (targetBuild <= currentBuild
                    && !(currentBuildBad() && targetBuild < currentBuild)) {
                QuantaClient.i("quanta.updater: targeted already installed current="
                    + currentBuild + " target=" + targetBuild);
                QuantaServerConfig.clearTargetedUpdate(filename);
                return;
            }
            synchronized (QuantaUpdater.class) {
                if ((filename.equals(targetedShownFor)
                        && targetedShownOwner == owner)
                        || targetedBusyFor != null) {
                    QuantaClient.i("quanta.updater: targeted show duplicate/busy skipped");
                    return;
                }
                targetedShownFor = filename;
                targetedShownOwner = owner;
            }
            QuantaClient.i("quanta.updater: targeted sheet show start " + filename);
            if (android.os.Looper.myLooper() == null
                    || android.os.Looper.myLooper().getThread().getId()
                    != android.os.Looper.getMainLooper().getThread().getId()) {
                QuantaClient.runUi(new Runnable() {
                    public void run() {
                        if (current(owner, clientGen)) {
                            showTargetedSheet(filename, owner, clientGen);
                        }
                    }
                });
                return;
            }
            showTargetedSheet(filename, owner, clientGen);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaUpdater",
                "maybeShowTargetedUpdate: caught Throwable", t);
            QuantaClient.e("quanta.updater: targeted sheet show failed: " + t);
            otaTarget("sheet_show_failed", "failed", "exception", pending);
            synchronized (QuantaUpdater.class) {
                if (pending != null && pending.equals(targetedShownFor)
                        && targetedShownOwner == owner) {
                    targetedShownFor = null;
                    targetedShownOwner = 0;
                }
            }
        }
    }

    private static void otaTarget(String event, String result, String reason,
            String filename) {
        int target = 0;
        try {
            long meta = QuantaServerConfig.pendingTargetedMeta("build");
            target = meta > 0 ? (int) meta
                : Integer.parseInt(targetedBuild(filename));
        } catch (Throwable ignored) {
        }
        ota(event, result, reason, target);
    }

    private static String targetedBuild(String filename) {
        String name = new File(String.valueOf(filename)).getName();
        String stem = name.toLowerCase(java.util.Locale.US).endsWith(".eaf")
            ? name.substring(0, name.length() - 4) : name;
        java.util.regex.Matcher match = java.util.regex.Pattern.compile(
            "(?:^|[-_])(\\d+)$").matcher(stem);
        return match.find() ? match.group(1) : filename;
    }

    private static void showTargetedSheet(final String filename, final int owner, final int clientGen) {
        final boolean[] done = {false};
        final String[] tokenBox = {null};
        Runnable installAction = new Runnable() {
            public void run() {
                synchronized (done) {
                    if (done[0]) {
                        return;
                    }
                    done[0] = true;
                }
                if (!current(owner, clientGen)) {
                    QuantaClient.i("quanta.updater: targeted install tap stale skipped");
                    return;
                }
                QuantaClient.i("quanta.updater: targeted sheet install tapped "
                    + filename);
                otaTarget("update_tapped", "ok", "targeted", filename);
                QuantaTelegram.HighlightsSheet.dismiss(tokenBox[0]);
                installTargetedUpdate(filename);
            }
        };
        Runnable dismissAction = new Runnable() {
            public void run() {
                synchronized (done) {
                    if (done[0]) {
                        return;
                    }
                    done[0] = true;
                }
                QuantaClient.i("quanta.updater: targeted sheet dismissed "
                    + filename);
                otaTarget("sheet_dismissed", "ok", "targeted", filename);
            }
        };
        String token = QuantaTelegram.SheetCallbacks.nextToken();
        tokenBox[0] = token;
        QuantaTelegram.SheetCallbacks.registerJava(token, installAction, null,
            dismissAction);
        try {
            String subtext = QuantaServerConfig.pendingTargetedSubtext();
            String subtitle = subtext != null && subtext.trim().length() > 0
                ? subtext : QuantaClient.string("targeted_update_subtitle",
                    "This update was sent only to you. Install this build?");
            String targetVersion = QuantaServerConfig.pendingTargetedVersion();
            long targetBuild = QuantaServerConfig.pendingTargetedMeta("build");
            long targetDex = QuantaServerConfig.pendingTargetedMeta("dex");
            long targetFileSize = QuantaServerConfig.pendingTargetedMeta("fileSize");
            String buildValue = targetBuild > 0
                ? String.valueOf(targetBuild) : targetedBuild(filename);
            String fileSizeValue = targetFileSize > 0
                ? String.format(java.util.Locale.US, "%.1f KB",
                    targetFileSize / 1024.0) : "\u2014";
            JSONArray rows = new JSONArray();
            String[][] rowData = {
                {QuantaClient.string("dex_facts_version", "Version"),
                    targetVersion == null ? "\u2014" : targetVersion, "false"},
                {QuantaClient.string("branch_build", "Build"),
                    buildValue, "false"},
                {QuantaClient.string("update_dex_version", "Dex version"),
                    targetDex > 0 ? String.valueOf(targetDex) : "\u2014", "false"},
                {QuantaClient.string("update_file_size", "File size"),
                    fileSizeValue, "true"},
            };
            for (String[] row : rowData) {
                JSONArray item = new JSONArray();
                item.put(row[0]);
                item.put(row[1]);
                item.put(Boolean.parseBoolean(row[2]));
                rows.put(item);
            }
            JSONObject payload = new JSONObject();
            payload.put("token", token);
            payload.put("title", QuantaClient.string("targeted_update_title",
                "Targeted update"));
            payload.put("subtitle", subtitle);
            payload.put("rows", rows);
            payload.put("buttonText", QuantaClient.string("dex_qdex_install",
                "Install"));
            payload.put("button2Text", JSONObject.NULL);
            payload.put("hasRowClicks", false);
            payload.put("rowClickable", new JSONArray());
            payload.put("checkedIndex", -1);
            payload.put("customIcon", false);
            payload.put("iconMode", "none");
            payload.put("stickerPack", JSONObject.NULL);
            payload.put("stickerIndex", 0);
            payload.put("valueRows", true);
            payload.put("account", UserConfig.selectedAccount);
            if (!current(owner, clientGen)) {
                throw new IllegalStateException("stale targeted sheet");
            }
            if (QuantaTelegram.HighlightsSheet.show(payload.toString()) == null) {
                throw new IllegalStateException("sheet not shown");
            }
            otaTarget("sheet_shown", "ok", "targeted", filename);
            QuantaClient.i("quanta.updater: targeted sheet shown " + filename
                + " version=" + (targetVersion == null
                    ? "unknown" : targetVersion)
                + " build=" + buildValue
                + " dex=" + (targetDex > 0
                    ? String.valueOf(targetDex) : "unknown")
                + " fileSize=" + (targetFileSize > 0
                    ? String.valueOf(targetFileSize) : "unknown")
                + " fileSizeLabel=" + fileSizeValue
                + " buttons=install-only alignment=start inset=12");
        } catch (Throwable t) {
            QuantaTelegram.SheetCallbacks.unregister(token);
            synchronized (QuantaUpdater.class) {
                if (filename.equals(targetedShownFor)
                        && targetedShownOwner == owner) {
                    targetedShownFor = null;
                    targetedShownOwner = 0;
                }
            }
            com.quanta.core.QuantaLog.e("QuantaUpdater",
                "showTargetedSheet: caught Throwable", t);
            QuantaClient.e("quanta.updater: targeted sheet show failed "
                + filename + ": " + t);
            otaTarget("sheet_show_failed", "failed",
                t instanceof IllegalStateException ? "show_false" : "exception",
                filename);
        }
    }

    public static String targetedUpdateFile(String filename) {
        if (QuantaClient.filesDir == null || QuantaClient.filesDir.length() == 0) {
            return null;
        }
        String name = new File(String.valueOf(filename)).getName();
        if (name.length() == 0) {
            return null;
        }
        return new File(new File(new File(QuantaClient.filesDir, "quanta"), "targeted"),
            name).getPath();
    }

    private static boolean targetedLocalValid(File local, String filename) {
        try {
            long expectedSize = QuantaServerConfig.pendingTargetedMeta("fileSize");
            if (expectedSize > 0 && local.length() != expectedSize) {
                QuantaClient.i("quanta.updater: targeted local stale size="
                    + local.length() + " expected=" + expectedSize);
                return false;
            }
            ZipFile zip = new ZipFile(local);
            ZipEntry metaEntry = zip.getEntry("quanta-channel.json");
            if (metaEntry == null) {
                zip.close();
                QuantaClient.i("quanta.updater: targeted local stale no channel stamp");
                return false;
            }
            JSONObject meta = new JSONObject(new String(QuantaClient.readAll(
                zip.getInputStream(metaEntry), 8192, 0), "UTF-8"));
            zip.close();
            long targetBuild = QuantaServerConfig.pendingTargetedMeta("build");
            long targetDex = QuantaServerConfig.pendingTargetedMeta("dex");
            String channel = meta.optString("channel");
            boolean valid = (targetBuild <= 0
                    || meta.optLong("build", -1) == targetBuild)
                && (targetDex <= 0 || meta.optLong("dex", -1) == targetDex)
                && ("stable".equals(channel) || "beta".equals(channel)
                    || "dev".equals(channel));
            if (!valid) {
                QuantaClient.i("quanta.updater: targeted local stale stamp build="
                    + meta.optLong("build", -1) + " dex=" + meta.optLong("dex", -1)
                    + " channel=" + meta.optString("channel"));
            }
            return valid;
        } catch (Throwable t) {
            QuantaClient.i("quanta.updater: targeted local stale invalid: " + t);
            return false;
        }
    }

    public static void installTargetedUpdate(final String filename) {
        final int owner;
        final int clientGen = QuantaClient.lifecycleGeneration();
        final int busyOwner;
        synchronized (QuantaUpdater.class) {
            if (closed) {
                QuantaClient.i("quanta.updater: targeted install skipped closed");
                return;
            }
            if (targetedBusyFor != null) {
                QuantaClient.i("quanta.updater: targeted install already running "
                    + targetedBusyFor + ", ignoring " + filename);
                return;
            }
            owner = updaterGeneration;
            busyOwner = ++nextOwner;
            targetedBusyFor = filename;
            targetedBusyOwner = busyOwner;
        }
        QuantaClient.i("quanta.updater: targeted install started " + filename);
        final String localPath = targetedUpdateFile(filename);
        if (localPath == null) {
            QuantaClient.e("quanta.updater: targeted update has no local path");
            otaTarget("download_result", "failed", "no_local_path", filename);
            fail();
            finishTargeted(false, filename, busyOwner, owner, clientGen);
            return;
        }
        File local = new File(localPath);
        if (local.exists() && local.length() > 0 && !targetedLocalValid(local, filename)) {
            local.delete();
        }
        if (local.exists() && local.length() > 0) {
            QuantaClient.i("quanta.updater: installing targeted update from local file "
                + filename);
            otaTarget("download_result", "ok", "local", filename);
            startTargetedInstall(localPath, filename, busyOwner, owner, clientGen);
            return;
        }
        QuantaClient.runUi(new Runnable() {
            public void run() {
                QuantaClient.bulletin("info",
                    QuantaClient.string("downloading_update", "Downloading update..."));
            }
        });
        Thread thread = QuantaClient.newThread(new Runnable() {
            public void run() {
                try {
                    String code = QuantaServerConfig.quantaId();
                    if (code == null) {
                        throw new IllegalStateException("no Quanta ID");
                    }
                    String endpoint = QuantaClient.configEndpoint;
                    if (endpoint == null
                            || !endpoint.endsWith("/config")) {
                        throw new IllegalStateException(
                            "no targeted endpoint");
                    }
                    String url = endpoint.substring(0,
                        endpoint.length() - "/config".length())
                        + "/updates/targeted?qnt_code=" + code
                        + "&ack=1";
                    File parent = new File(localPath).getParentFile();
                    if (parent != null) parent.mkdirs();
                    File tmpLocal = new File(localPath + "." + busyOwner + ".tmp");
                    long expectedSize = QuantaServerConfig.pendingTargetedMeta("fileSize");
                    QuantaClient.i("quanta.updater: targeted download start source=server "
                        + filename);
                    String downloadError = QuantaDexLoader.httpDownload(
                        url, tmpLocal.getPath(), expectedSize > 0 ? expectedSize : 104857600L);
                    int status = QuantaDexLoader.httpLastStatus;
                    if (status == 404) {
                        tmpLocal.delete();
                        QuantaClient.i("quanta.updater: targeted update no longer available "
                            + "source=server " + filename);
                        otaTarget("download_result", "failed", "not_found", filename);
                        QuantaServerConfig.clearTargetedUpdate(filename);
                        synchronized (QuantaUpdater.class) {
                            if (targetedShownOwner == owner) {
                                targetedShownFor = null;
                                targetedShownOwner = 0;
                            }
                            if (targetedBusyOwner == busyOwner) {
                                targetedBusyFor = null;
                                targetedBusyOwner = 0;
                            }
                        }
                        if (current(owner, clientGen)) {
                            QuantaClient.runUi(new Runnable() {
                                public void run() {
                                    QuantaClient.bulletin("info", QuantaClient.string(
                                        "update_check_failed", "Couldn't check for updates"));
                                }
                            });
                        }
                        return;
                    }
                    if (downloadError != null && downloadError.length() > 0) {
                        tmpLocal.delete();
                        throw new IllegalStateException("download source=server " + downloadError);
                    }
                    if (!current(owner, clientGen)) {
                        tmpLocal.delete();
                        QuantaClient.i("quanta.updater: targeted download write stale skipped");
                        finishTargeted(false, filename, busyOwner, owner, clientGen);
                        return;
                    }
                    if (!targetedLocalValid(tmpLocal, filename)) {
                        tmpLocal.delete();
                        throw new IllegalStateException("download damaged source=server");
                    }
                    if (!tmpLocal.renameTo(new File(localPath))) {
                        new File(localPath).delete();
                        if (!tmpLocal.renameTo(new File(localPath))) {
                            throw new IllegalStateException("targeted move failed");
                        }
                    }
                    QuantaClient.i("quanta.updater: targeted update downloaded source=server "
                        + filename + " (" + new File(localPath).length() + " bytes)");
                    otaTarget("download_result", "ok", "server", filename);
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.e("QuantaUpdater", "run: caught Throwable", t);
                    QuantaClient.e("quanta.updater: targeted download failed: " + t);
                    otaTarget("download_result", "failed", "exception", filename);
                    if (current(owner, clientGen)) {
                        fail();
                    }
                    finishTargeted(false, filename, busyOwner, owner, clientGen);
                    return;
                }
                if (!current(owner, clientGen)) {
                    finishTargeted(false, filename, busyOwner, owner, clientGen);
                    return;
                }
                startTargetedInstall(localPath, filename, busyOwner, owner, clientGen);
            }
        });
        thread.setDaemon(true);
        thread.start();
    }

    private static void startTargetedInstall(String localPath, final String filename, final int busyOwner, final int owner, final int clientGen) {
        try {
            File cacheDir = new File(QuantaClient.cacheDir, "quanta");
            cacheDir.mkdirs();
            if (!current(owner, clientGen)) {
                finishTargeted(false, filename, busyOwner, owner, clientGen);
                return;
            }
            File tmpPath = new File(cacheDir,
                "quanta_update." + busyOwner + ".eaf");
            InputStream input = new FileInputStream(localPath);
            OutputStream out = new FileOutputStream(tmpPath);
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) > 0) {
                out.write(buffer, 0, read);
            }
            input.close();
            out.close();
            final String path = tmpPath.getPath();
            final String versionFinal = filename;
            QuantaClient.runUi(new Runnable() {
                public void run() {
                    installInternal(path, versionFinal, 2, filename, busyOwner,
                        owner, clientGen);
                }
            });
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaUpdater", "startTargetedInstall: caught Throwable", t);
            QuantaClient.e("quanta.updater: targeted copy failed: " + t);
            otaTarget("install_result", "failed", "copy_failed", filename);
            if (current(owner, clientGen)) fail();
            finishTargeted(false, filename, busyOwner, owner, clientGen);
        }
    }
}
