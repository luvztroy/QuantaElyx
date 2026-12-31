package com.quanta.core;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Looper;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.net.HttpURLConnection;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;
import org.json.JSONArray;
import org.json.JSONObject;

public class QuantaServerConfig {
    private static final int TIMEOUT_MS = 60000;
    private static final String REMOTE_CONFIG_USERNAME = "QuantaConfig";
    private static final long REMOTE_CONFIG_CHANNEL_ID = 2549292030L;
    private static final int[] RETRY_DELAYS = {2, 5, 15};
    private static final Object lock = new Object();
    private static double fetchedAt = 0;
    private static boolean fetching = false;
    private static Thread fetchThread = null;
    private static final Object mirrorLock = new Object();
    private static int fetchGeneration = 0;
    private static int fetchOwner = 0;
    private static boolean telemetrySkipLogged = false;
    private static boolean fetchPending = false;
    private static boolean dev = false;
    private static final List<Integer> badBuilds = new ArrayList<Integer>();
    private static String targetedUpdate = null;
    private static String targetedSubtext = null;
    private static String targetedVersion = null;
    private static long targetedBuild = -1;
    private static long targetedDex = -1;
    private static long targetedFileSize = -1;
    private static JSONObject announcement = null;
    private static JSONObject config = new JSONObject();
    private static boolean badChanged = false;
    private static boolean fetchedOnce = false;
    private static boolean identityFetchedOnce = false;
    private static String lastError = null;
    private static boolean firstFetchChanged = false;
    private static double timeOffset = 0;
    static volatile boolean closed = false;
    private static final Object identityLock = new Object();

    public static void init(String json) {
        QuantaClient.init(json);
    }

    public static String configDir() {
        if (QuantaClient.filesDir == null || QuantaClient.filesDir.length() == 0) {
            return null;
        }
        return new File(QuantaClient.filesDir, "quanta/config").getPath();
    }

    public static String cachePath() {
        String dir = configDir();
        return dir == null ? null : new File(dir, "config.json").getPath();
    }

    private static File bootstrapFile() {
        return QuantaClient.filesDir == null
            || QuantaClient.filesDir.length() == 0 ? null
            : new File(QuantaClient.filesDir, "quanta/bootstrap.json");
    }

    public static void saveBootstrap() {
        try {
            File file = bootstrapFile();
            if (file == null) return;
            JSONObject data = new JSONObject();
            String code = quantaId();
            if (code != null) data.put("quanta_id", code);
            if (updateBranchExplicit()) {
                data.put("update_branch", updateBranch());
            } else if (file.exists()) {
                JSONObject old = new JSONObject(readFile(file));
                if (old.has("update_branch")) {
                    data.put("update_branch", old.optInt("update_branch"));
                }
            }
            if (data.length() == 0) return;
            file.getParentFile().mkdirs();
            atomicWrite(file.getPath(), data.toString());
        } catch (Throwable t) {
            QuantaClient.w("[identity] bootstrap save failed: " + t);
        }
    }

    public static void restoreBootstrap() {
        try {
            File file = bootstrapFile();
            if (file == null || !file.exists()) return;
            JSONObject data = new JSONObject(readFile(file));
            String code = normalizeQuantaId(
                data.optString("quanta_id", ""));
            boolean restoredCode = false;
            boolean restoredBranch = false;
            if (code != null && quantaId() == null) {
                QuantaClient.storeSet("quanta_id", code);
                restoredCode = true;
            }
            if (!updateBranchExplicit() && data.has("update_branch")) {
                SharedPreferences prefs = branchPrefs();
                if (prefs != null) {
                    restoredBranch = prefs.edit().putLong("update_branch",
                        Math.min(2, Math.max(0,
                            data.optInt("update_branch")))).commit();
                }
            }
            if (restoredCode || restoredBranch) {
                QuantaClient.i("[identity] bootstrap restored code="
                    + restoredCode + " branch=" + restoredBranch
                    + " codeMasked=" + maskedQuantaId(quantaId()));
            }
        } catch (Throwable t) {
            QuantaClient.w("[identity] bootstrap restore failed: " + t);
        }
    }

    private static String readFile(File file) throws Exception {
        InputStream input = new FileInputStream(file);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) > 0) {
                out.write(buffer, 0, read);
            }
            return new String(out.toByteArray(), "UTF-8");
        } finally {
            input.close();
        }
    }

    private static void atomicWrite(String path, String data) throws Exception {
        File tmp = new File(path + ".tmp");
        OutputStream out = new FileOutputStream(tmp);
        try {
            out.write(data.getBytes("UTF-8"));
        } finally {
            out.close();
        }
        File target = new File(path);
        if (!tmp.renameTo(target)) {
            target.delete();
            if (!tmp.renameTo(target)) {
                throw new IllegalStateException("rename failed: " + path);
            }
        }
    }

    public static void loadCache() {
        restoreBootstrap();
        try {
            String path = cachePath();
            if (path != null && !new File(path).exists()
                    && QuantaClient.filesDir != null) {
                File legacy = new File(QuantaClient.filesDir, "quanta/flags/flags.json");
                if (legacy.exists()) {
                    path = legacy.getPath();
                }
            }
            if (path == null || !new File(path).exists()) {
                QuantaClient.i("[config] cache file missing: " + path + ", starting empty");
                return;
            }
            JSONObject data = new JSONObject(readFile(new File(path)));
            JSONObject cachedConfig = data.optJSONObject("config");
            if (cachedConfig != null && cachedConfig.length() > 0) {
                config = cachedConfig;
            }
            boolean legacyCache = data.has("telegramId");
            String currentCode = quantaId();
            String cachedHash = data.optString("quantaIdHash", "");
            boolean codeMatch = cachedHash.length() == 0
                || (currentCode != null
                    && cachedHash.equals(sha256Hex(currentCode)));
            if (legacyCache || !codeMatch) {
                QuantaClient.i("[config] cache identity scrubbed legacy="
                    + legacyCache + " codeMatch=" + codeMatch
                    + ", dev/targeted reset");
                dev = false;
                synchronized (lock) { clearTargetedLocked(); }
            } else {
                Object devFlag = data.opt("isDev");
                if (devFlag instanceof Boolean) {
                    dev = (Boolean) devFlag;
                }
            }
            announcement = validAnnouncement(data.optJSONObject("announcement"));
            Object fetched = data.opt("fetchedAt");
            if (!legacyCache && codeMatch && fetched instanceof Number) {
                fetchedAt = ((Number) fetched).doubleValue();
                identityFetchedOnce = fetchedAt > 0
                    && data.opt("isDev") instanceof Boolean;
            }
            JSONArray bad = data.optJSONArray("badBuilds");
            if (bad != null) {
                synchronized (lock) {
                    badBuilds.clear();
                    for (int idx = 0; idx < bad.length(); idx++) {
                        Object value = bad.opt(idx);
                        if (value instanceof Number) {
                            badBuilds.add(((Number) value).intValue());
                        }
                    }
                }
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaServerConfig", "loadCache: caught Throwable", t);
            QuantaClient.e("[config] cache load failed, using defaults: " + t);
        }
    }


    public static void saveCache(boolean force) {
        try {
            String path = cachePath();
            if (path == null) {
                QuantaClient.e("[config] cache save failed: no cache path");
                return;
            }
            synchronized (lock) {
                JSONObject data = new JSONObject();
                data.put("fetchedAt", fetchedAt);
                data.put("isDev", dev);
                String code = quantaId();
                data.put("quantaIdHash", code == null
                    ? JSONObject.NULL : sha256Hex(code));
                data.put("badBuilds", new JSONArray(badBuilds));
                data.put("announcement",
                    announcement == null ? JSONObject.NULL : announcement);
                data.put("config", config);
                new File(path).getParentFile().mkdirs();
                atomicWrite(path, data.toString());
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaServerConfig", "saveCache: caught Throwable", t);
            QuantaClient.e("[config] cache save failed: " + t);
        }
    }

    public static boolean isDev() {
        return dev;
    }

    public static String deviceLocale() {
        try {
            Class<?> localeClass = QuantaClient.cls("org.telegram.messenger.LocaleController");
            Object instance = QuantaClient.call(localeClass, "getInstance", new Class<?>[0]);
            Object info = instance == null ? null
                : QuantaClient.call(instance, "getCurrentLocaleInfo", new Class<?>[0]);
            Object code = info == null ? null
                : QuantaClient.call(info, "getLangCode", new Class<?>[0]);
            String text = code == null ? "" : String.valueOf(code).trim();
            if (text.length() == 0) {
                text = Locale.getDefault().getLanguage();
            }
            return text == null || text.length() == 0 ? null : text;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaServerConfig", "deviceLocale: caught Throwable", t);
            QuantaClient.e("[config] locale read failed: " + t);
            String text = Locale.getDefault().getLanguage();
            return text == null || text.length() == 0 ? null : text;
        }
    }

    public static String normalizeQuantaId(String raw) {
        if (raw == null) {
            return null;
        }
        String compact = raw.replaceAll("[\\s-]", "")
            .toUpperCase(Locale.US);
        String body = compact.startsWith("QNT")
            ? compact.substring(3) : compact;
        if (!body.matches("[A-Z0-9]{8}")) {
            return null;
        }
        return "QNT-" + body.substring(0, 4) + "-"
            + body.substring(4);
    }

    public static String quantaId() {
        try {
            Object value = QuantaClient.storeGet("quanta_id");
            return value instanceof String
                ? normalizeQuantaId((String) value) : null;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaServerConfig",
                "quantaId: caught Throwable", t);
            return null;
        }
    }

    private static String maskedQuantaId(String code) {
        return code == null ? "none"
            : "QNT-****-" + code.substring(code.length() - 4);
    }

    private static void storeQuantaId(String code) {
        QuantaClient.storeSet("quanta_id", code);
        saveBootstrap();
        synchronized (lock) {
            clearTargetedLocked();
        }
    }

    private static JSONObject identityBody(String code) throws Exception {
        JSONObject body = new JSONObject();
        if (code != null) {
            body.put("p_qnt_code", code);
        }
        body.put("p_build", QuantaClient.build);
        String pkg = clientPackage();
        if (pkg != null) {
            body.put("client_package", pkg);
        }
        String version = clientVersion();
        if (version != null) {
            body.put("client_version", version);
        }
        String locale = deviceLocale();
        if (locale != null) {
            body.put("locale", locale);
        }
        return body;
    }

    private static JSONObject postIdentity(String action, String code) {
        try {
            String url = rpcUrl("identity/" + action);
            if (url == null) {
                QuantaClient.w("[identity] " + action
                    + " failed: no endpoint");
                return null;
            }
            return postRpcUrl(url, identityBody(code));
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaServerConfig",
                "postIdentity: caught Throwable", t);
            QuantaClient.w("[identity] " + action + " failed: " + t);
            return null;
        }
    }

    private static String applyIdentityResult(JSONObject result,
            String action) {
        if (result == null || result.optInt("_status", 0) != 200
                || !result.optBoolean("ok", false)) {
            QuantaClient.w("[identity] " + action + " rejected status="
                + (result == null ? "none"
                    : result.optInt("_status", 0)));
            return null;
        }
        String code = normalizeQuantaId(result.optString("code", ""));
        if (code == null) {
            QuantaClient.e("[identity] " + action
                + " failed: invalid code in response");
            return null;
        }
        String previous = quantaId();
        storeQuantaId(code);
        synchronized (lock) {
            dev = result.optBoolean("isDev", false);
            identityFetchedOnce = true;
        }
        saveCache(false);
        if (previous != null && !previous.equals(code)) {
            QuantaClient.i("[identity] code changed action=" + action
                + " from=" + maskedQuantaId(previous)
                + " to=" + maskedQuantaId(code)
                + " renamed=" + result.optBoolean("renamed", false));
        }
        QuantaClient.i("[identity] " + action + " ok code="
            + maskedQuantaId(code) + " isDev=" + dev
            + " claimed=" + result.optBoolean("claimed", false)
            + " justClaimed="
            + result.optBoolean("justClaimed", false));
        return code;
    }

    public static String ensureQuantaId() {
        synchronized (identityLock) {
            restoreBootstrap();
            String code = quantaId();
            if (code != null) {
                return code;
            }
            QuantaClient.i("[identity] enroll start state=none");
            String enrolled = applyIdentityResult(
                postIdentity("enroll", null), "enroll");
            if (enrolled == null) {
                QuantaClient.w("[identity] enroll failed, "
                    + "identity actions skipped until next fetch");
            }
            return enrolled;
        }
    }

    public static boolean adoptQuantaId(String raw, String source) {
        String code = normalizeQuantaId(raw);
        QuantaClient.i("[identity] adopt start source=" + source
            + " state=" + maskedQuantaId(quantaId())
            + " enteredValid=" + (code != null));
        if (code == null) {
            QuantaClient.w("[identity] adopt rejected source=" + source
                + ": malformed code");
            return false;
        }
        synchronized (identityLock) {
            if (code.equals(quantaId())) {
                QuantaClient.i("[identity] adopt ok source=" + source
                    + " code=" + maskedQuantaId(code)
                    + " unchanged=true");
                return true;
            }
            storeQuantaId(code);
            synchronized (lock) {
                dev = false;
            }
            saveCache(false);
        }
        QuantaClient.i("[identity] adopt ok source=" + source
            + " code=" + maskedQuantaId(code) + " local=true");
        Thread thread = QuantaClient.newThread(new Runnable() {
            public void run() {
                synchronized (identityLock) {
                    if (!code.equals(quantaId())) {
                        QuantaClient.i("[identity] adopt validate skipped "
                            + "source=" + source + ": code changed");
                        return;
                    }
                    JSONObject result = postIdentity("validate", code);
                    if (applyIdentityResult(result,
                            "adopt validate") == null) {
                        QuantaClient.w("[identity] adopt validate failed "
                            + "source=" + source + " status="
                            + (result == null ? "none"
                                : result.optInt("_status", 0))
                            + ", keeping local code");
                    }
                }
                fetchAsync();
            }
        });
        thread.setDaemon(true);
        thread.start();
        return true;
    }

    private static SharedPreferences branchPrefs() {
        try {
            Context context = QuantaClient.context();
            return context == null ? null
                : context.getSharedPreferences("quanta_config", Context.MODE_PRIVATE);
        } catch (Throwable t) {
            return null;
        }
    }

    private static Integer branchInt(Object value) {
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        if (value instanceof Boolean) {
            return ((Boolean) value).booleanValue() ? 1 : 0;
        }
        if (value instanceof String) {
            try {
                return Integer.parseInt(((String) value).trim());
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    public static int updateBranch() {
        try {
            SharedPreferences prefs = branchPrefs();
            if (prefs == null) {
                return 0;
            }
            Integer value = branchInt(prefs.getAll().get("update_branch"));
            return value == null ? 0 : value;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaServerConfig",
                "updateBranch: caught Throwable", t);
            return 0;
        }
    }

    public static boolean updateBranchExplicit() {
        try {
            SharedPreferences prefs = branchPrefs();
            return prefs != null && branchInt(
                prefs.getAll().get("update_branch")) != null;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaServerConfig",
                "updateBranchExplicit: caught Throwable", t);
            return false;
        }
    }

    public static boolean branchIdentityKnown() {
        return quantaId() != null || updateBranchExplicit();
    }

    public static void setUpdateBranch(int branch) {
        int oldBranch = updateBranch();
        try {
            SharedPreferences prefs = branchPrefs();
            if (prefs == null) {
                return;
            }
            boolean saved = prefs.edit()
                .putLong("update_branch", branch).commit();
            QuantaClient.i("[branch] saved value=" + branch
                + " committed=" + saved);
            if (saved) saveBootstrap();
            if (oldBranch != branch) {
                Telemetry.event("branch_switch", "ok", "",
                    branch == 1 ? "beta" : branch == 2 ? "canary"
                        : "stable", 0);
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaServerConfig",
                "setUpdateBranch: caught Throwable", t);
            Telemetry.event("branch_switch", "failed", "exception",
                branch == 1 ? "beta" : branch == 2 ? "canary"
                    : "stable", 0);
        }
    }

    static String sha256Hex(String text) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                .digest(text.getBytes("UTF-8"));
            StringBuilder hex = new StringBuilder();
            for (byte value : digest) {
                hex.append(String.format("%02x", value & 0xff));
            }
            return hex.toString();
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaServerConfig",
                "sha256Hex: caught Throwable", t);
            return null;
        }
    }

    private static void sweepLegacyIdentityFiles() {
        try {
            if (QuantaClient.filesDir == null
                    || QuantaClient.filesDir.length() == 0) {
                return;
            }
            File dir = new File(QuantaClient.filesDir, "quanta");
            File[] files = dir.listFiles();
            int removed = 0;
            if (files != null) {
                for (File file : files) {
                    String name = file.getName();
                    if ((name.startsWith("install_token_")
                            || name.equals("install_signing_secret"))
                            && file.delete()) {
                        removed++;
                    }
                }
            }
            if (removed > 0) {
                QuantaClient.i("[identity] legacy token files swept="
                    + removed);
            }
        } catch (Throwable t) {
            QuantaClient.w("[identity] legacy token file sweep failed: "
                + t);
        }
    }

    static String rpcUrl(String name) {
        String endpoint = QuantaClient.configEndpoint;
        if (endpoint == null || endpoint.length() == 0) {
            return null;
        }
        int slash = endpoint.lastIndexOf('/');
        if (slash < 0) {
            return null;
        }
        return endpoint.substring(0, slash + 1) + name;
    }

    static JSONObject postRpcUrl(String url, JSONObject body) {
        try {
            HttpURLConnection connection = QuantaClient.open(url);
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(TIMEOUT_MS);
            connection.setReadTimeout(TIMEOUT_MS);
            connection.setRequestProperty("Content-Type",
                "application/json");
            connection.setRequestProperty("User-Agent", "Quanta");
            connection.setDoOutput(true);
            OutputStream out = connection.getOutputStream();
            out.write(body.toString().getBytes("UTF-8"));
            out.close();
            int status = connection.getResponseCode();
            InputStream input = status >= 200 && status < 300
                ? connection.getInputStream()
                : connection.getErrorStream();
            JSONObject data = new JSONObject();
            if (input != null) {
                try {
                    ByteArrayOutputStream buffer =
                        new ByteArrayOutputStream();
                    byte[] chunk = new byte[8192];
                    int read;
                    while ((read = input.read(chunk)) > 0) {
                        buffer.write(chunk, 0, read);
                    }
                    String raw = new String(buffer.toByteArray(),
                        "UTF-8");
                    if (raw.trim().length() > 0) {
                        data = new JSONObject(raw);
                    }
                } finally {
                    input.close();
                }
            }
            data.put("_status", status);
            return data;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaServerConfig",
                "postRpc: caught Throwable", t);
            return null;
        }
    }

    static JSONObject dexIdentityBody(String branch, String dexBuild,
            String code) throws Exception {
        long ts = (long) (System.currentTimeMillis() / 1000.0
            + timeOffset);
        JSONObject body = new JSONObject();
        body.put("branch", branch);
        body.put("dex_build", dexBuild);
        body.put("p_build", QuantaClient.build);
        body.put("p_app_version", QuantaClient.version);
        body.put("p_qnt_code", code);
        body.put("p_update_branch", "dev".equals(branch) ? 2
            : "beta".equals(branch) ? 1
            : "auto".equals(branch)
                ? Math.min(2, Math.max(0, updateBranch())) : 0);
        body.put("p_timestamp", ts);
        return body;
    }

    static String postDexJson(String path, JSONObject body) {
        try {
            String endpoint = QuantaClient.configEndpoint;
            int rest = endpoint.indexOf("/api/");
            if (rest < 0) return "";
            String url = endpoint.substring(0, rest) + path;
            HttpURLConnection connection = QuantaClient.open(url);
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(30000);
            connection.setReadTimeout(30000);
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setRequestProperty("User-Agent", "Quanta");
            connection.setDoOutput(true);
            OutputStream out = connection.getOutputStream();
            out.write(body.toString().getBytes("UTF-8"));
            out.close();
            int status = connection.getResponseCode();
            if (status != 200) {
                QuantaClient.w("[dexstore] POST " + path + " HTTP " + status);
                return "";
            }
            InputStream input = connection.getInputStream();
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[8192];
            int read;
            while ((read = input.read(chunk)) > 0) buffer.write(chunk, 0, read);
            input.close();
            return new String(buffer.toByteArray(), "UTF-8");
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaServerConfig",
                "postDexJson failed " + path, t);
            return "";
        }
    }

    public static boolean reportDexTiming(String branch, String dexBuild,
            long totalMs, long manifestMs, JSONArray files) {
        QuantaClient.i("[dexstore] timing report start source=github"
            + " branch=" + branch
            + " dex=" + dexBuild + " totalMs=" + totalMs
            + " manifestMs=" + manifestMs + " files="
            + (files == null ? 0 : files.length()));
        try {
            String code = ensureQuantaId();
            if (code == null) {
                QuantaClient.w("[dexstore] timing report skipped: "
                    + "no Quanta ID, enroll failed");
                return false;
            }
            JSONObject body = dexIdentityBody(branch, dexBuild, code);
            body.put("source", "github");
            body.put("total_ms", Math.max(0L, totalMs));
            body.put("manifest_ms", Math.max(0L, manifestMs));
            body.put("files", files == null ? new JSONArray() : files);
            String raw = postDexJson("/api/v1/dex/timing", body);
            boolean ok = raw != null && raw.length() > 0
                && new JSONObject(raw).optBoolean("ok", false);
            if (ok) {
                QuantaClient.i("[dexstore] timing report ok branch=" + branch
                    + " dex=" + dexBuild);
            } else {
                QuantaClient.w("[dexstore] timing report failed branch=" + branch
                    + " dex=" + dexBuild + " response=" + raw);
            }
            return ok;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaServerConfig",
                "reportDexTiming failed", t);
            QuantaClient.w("[dexstore] timing report failed: " + t);
            return false;
        }
    }

    public static String clientVersion() {
        try {
            Class<?> buildVars = QuantaClient.cls("org.telegram.messenger.BuildVars");
            Object version = QuantaClient.field(buildVars, "BUILD_VERSION_STRING");
            String text = version == null ? "" : String.valueOf(version).trim();
            return text.length() == 0 ? null : text;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaServerConfig", "clientVersion: caught Throwable", t);
            QuantaClient.e("[config] client version read failed: " + t);
            return null;
        }
    }

    public static String clientPackage() {
        try {
            Context context = QuantaClient.context();
            String text = context == null ? "" : context.getPackageName().trim();
            return text.length() == 0 ? null : text;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaServerConfig", "clientPackage: caught Throwable", t);
            QuantaClient.e("[config] client package read failed: " + t);
            return null;
        }
    }

    public static boolean isBuildBad(int build) {
        synchronized (lock) {
            return badBuilds.contains(build);
        }
    }

    public static boolean badBuildsChanged() {
        return badChanged;
    }

    public static String pendingTargetedUpdate() {
        synchronized (lock) {
            return targetedUpdate;
        }
    }

    public static String pendingTargetedSubtext() {
        synchronized (lock) {
            return targetedUpdate != null ? targetedSubtext : null;
        }
    }

    public static String pendingTargetedVersion() {
        synchronized (lock) {
            return targetedUpdate != null ? targetedVersion : null;
        }
    }

    public static long pendingTargetedMeta(String kind) {
        synchronized (lock) {
            if (targetedUpdate == null) {
                return -1;
            }
            return "build".equals(kind) ? targetedBuild
                : "dex".equals(kind) ? targetedDex
                : "fileSize".equals(kind) ? targetedFileSize : -1;
        }
    }

    private static void clearTargetedLocked() {
        targetedUpdate = null;
        targetedSubtext = null;
        targetedVersion = null;
        targetedBuild = -1;
        targetedDex = -1;
        targetedFileSize = -1;
    }

    public static void clearTargetedUpdate(String filename) {
        synchronized (lock) {
            if (filename != null && filename.equals(targetedUpdate)) {
                clearTargetedLocked();
            }
        }
    }

    private static String sanitizeTargetedVersion(Object raw) {
        if (!(raw instanceof String)) {
            return null;
        }
        String result = ((String) raw).trim();
        return result.matches("[0-9A-Za-z][0-9A-Za-z.+_-]{0,31}")
            ? result : null;
    }

    private static long sanitizeTargetedMeta(Object raw, long max) {
        if (!(raw instanceof Number)) {
            return -1;
        }
        double value = ((Number) raw).doubleValue();
        return value == Math.floor(value) && value > 0 && value <= max
            ? (long) value : -1;
    }

    private static String sanitizeTargetedSubtext(Object raw) {
        if (!(raw instanceof String)) {
            return null;
        }
        StringBuilder clean = new StringBuilder();
        String text = (String) raw;
        for (int idx = 0; idx < text.length(); idx++) {
            char ch = text.charAt(idx);
            if (ch == '\r') {
                ch = '\n';
            }
            if (ch == '\n' || !Character.isISOControl(ch)) {
                clean.append(ch);
            }
        }
        String result = clean.toString().trim();
        if (result.length() > 1000) {
            int end = 1000;
            if (Character.isHighSurrogate(result.charAt(end - 1))) {
                end--;
            }
            result = result.substring(0, end).trim();
        }
        return result.length() == 0 ? null : result;
    }

    private static JSONObject validAnnouncement(JSONObject raw) {
        if (raw == null || raw.opt("id") == null || raw.opt("id") == JSONObject.NULL
                || raw.opt("version") == null || raw.opt("version") == JSONObject.NULL
                || raw.optString("title", "").trim().length() == 0
                || raw.optString("body", "").trim().length() == 0) {
            return null;
        }
        return raw;
    }

    public static String announcementJson() {
        synchronized (lock) {
            return announcement == null ? null : announcement.toString();
        }
    }

    static Object configRaw(String key) {
        Object value = config.opt(key);
        return value == JSONObject.NULL ? null : value;
    }

    public static String configString(String key) {
        if (key == null) {
            return null;
        }
        synchronized (lock) {
            Object value = configRaw(key);
            return value == null ? null : String.valueOf(value);
        }
    }

    public static String configJson() {
        return config.toString();
    }

    public static boolean syncToCoreConfig() {
        QuantaClient.i("[config] sync to core start");
        synchronized (lock) {
            if (config == null || config.length() == 0) {
                QuantaClient.i("[config] sync to core skipped: empty config");
                return false;
            }
        }
        if (!QuantaDexLoader.isReady(QuantaClient.dex)) {
            QuantaClient.i("[config] sync to core skipped: dex not ready");
            return false;
        }
        try {
            Class<?> cls = QuantaDexLoader.loadClass("runtime.dex",
                "com.quanta.core.QuantaConfig", null);
            cls.getMethod("setServerConfig", String.class)
                .invoke(null, configJson());
            QuantaClient.i("[config] sync to core ok source="
                + configString("configSource") + " settingsDesign="
                + configString("settingsDesign"));
            return true;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaServerConfig",
                "syncToCoreConfig failed", t);
            QuantaClient.e("[config] sync to core failed: " + t);
            return false;
        }
    }

    public static String serverJson() {
        try {
            JSONObject data = new JSONObject();
            synchronized (lock) {
                data.put("isDev", dev);
                data.put("branch", updateBranch());
                data.put("fetchedAt", fetchedAt);
                data.put("fetchedOnce", fetchedOnce);
                data.put("fetching", fetching);
                data.put("lastError", lastError == null ? JSONObject.NULL : lastError);
                data.put("badBuilds", new JSONArray(badBuilds));
                data.put("targetedUpdate", targetedUpdate == null ? JSONObject.NULL : targetedUpdate);
                data.put("targetedSubtextLength",
                    targetedSubtext == null ? 0 : targetedSubtext.length());
                data.put("targetedVersion",
                    targetedVersion == null ? JSONObject.NULL : targetedVersion);
                data.put("targetedBuild", targetedBuild);
                data.put("targetedDex", targetedDex);
                data.put("targetedFileSize", targetedFileSize);
                data.put("targetedSource", "server");
                data.put("identity", quantaId() == null ? "none" : quantaId());
                int branch = updateBranch();
                data.put("dexRoute", "GitHub");
                data.put("dexBranch", branch == 2 ? "canary"
                    : branch == 1 ? "beta" : "stable");
                data.put("configRoute", "GitHub");
                data.put("configBranch", "config");
                data.put("targetedRoute", "Server");
                data.put("localesRoute", "GitHub");
                data.put("localesBranch", "locales");
                if (announcement == null) {
                    data.put("announcement", JSONObject.NULL);
                } else {
                    JSONObject ann = new JSONObject();
                    ann.put("id", announcement.opt("id"));
                    ann.put("version", announcement.opt("version"));
                    ann.put("title", announcement.optString("title", ""));
                    data.put("announcement", ann);
                }
                JSONObject shown = new JSONObject(config.toString());
                shown.put("dexMirrorKey",
                    shown.optString("dexMirrorKey", "").length() > 0
                        ? "set" : "none");
                data.put("config", shown);
            }
            return data.toString();
        } catch (Throwable t) {
            return "{}";
        }
    }

    public static boolean fetchedOnce() {
        return fetchedOnce;
    }

    public static boolean identityFetchedOnce() {
        return identityFetchedOnce;
    }

    public static boolean firstFetchChanged() {
        return firstFetchChanged;
    }

    private static boolean fetchCurrent(int owner) {
        synchronized (lock) {
            return !closed && owner == fetchOwner
                && owner == fetchGeneration;
        }
    }

    public static void fetchAsync() {
        final int owner;
        synchronized (lock) {
            if (closed) {
                QuantaClient.w("[config] fetch skipped closed branch=" + updateBranch());
                return;
            }
            if (fetching) {
                fetchPending = true;
                QuantaClient.i("[config] fetch queued branch=" + updateBranch()
                    + " owner=" + fetchOwner);
                return;
            }
            fetching = true;
            owner = ++fetchGeneration;
            fetchOwner = owner;
        }
        try {
            Thread thread = QuantaClient.newThread(new Runnable() {
                public void run() {
                    boolean rerun = false;
                    try {
                        while (true) {
                            if (!fetchCurrent(owner)) {
                                QuantaClient.i("[config] fetch stale skipped owner=" + owner);
                                return;
                            }
                            if (rerun) {
                                QuantaClient.i("[config] fetch rerun branch="
                                    + updateBranch());
                            }
                            boolean ok = fetchNow(owner);
                            if (rerun) {
                                QuantaClient.i("[config] fetch rerun "
                                    + (ok ? "success" : "failure")
                                    + " branch=" + updateBranch());
                            }
                            synchronized (lock) {
                                if (owner != fetchOwner) {
                                    QuantaClient.i("[config] fetch stale finish skipped owner=" + owner);
                                    return;
                                }
                                if (fetchPending && !closed) {
                                    fetchPending = false;
                                    rerun = true;
                                    continue;
                                }
                                fetchPending = false;
                                fetching = false;
                                fetchThread = null;
                                fetchOwner = 0;
                                return;
                            }
                        }
                    } catch (Throwable t) {
                        com.quanta.core.QuantaLog.e("QuantaServerConfig",
                            "fetchAsync: caught Throwable", t);
                        QuantaClient.e("[config] fetch rerun failure: " + t);
                        synchronized (lock) {
                            if (owner == fetchOwner) {
                                fetchPending = false;
                                fetching = false;
                                fetchThread = null;
                                fetchOwner = 0;
                            }
                        }
                    }
                }
            });
            thread.setDaemon(true);
            synchronized (lock) { fetchThread = thread; }
            thread.start();
            QuantaClient.i("[config] fetch start owner=" + owner);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaServerConfig", "fetchAsync: caught Throwable", t);
            QuantaClient.e("[config] fetch spawn failed: " + t);
            synchronized (lock) {
                if (owner == fetchOwner) {
                    fetchPending = false;
                    fetching = false;
                    fetchThread = null;
                    fetchOwner = 0;
                }
            }
        }
    }

    public static void stop() {
        synchronized (lock) {
            fetchGeneration++;
            fetchOwner = 0;
            fetchPending = false;
            fetching = false;
            fetchThread = null;
            closed = true;
        }
        QuantaClient.closed = true;
        Branch.clearInstallPaths();
        com.quanta.core.QuantaLog.i("QuantaServerConfig",
            "[server] stop fetchGen=" + fetchGeneration);
    }

    private static Double serverTimeSeconds(JSONObject data) {
        try {
            Object value = data.opt("serverTime");
            if (value instanceof Number) {
                double number = ((Number) value).doubleValue();
                if (number > 1000000000000.0) {
                    number = number / 1000;
                }
                return number;
            }
            if (value instanceof String) {
                String text = ((String) value).trim();
                if (text.length() == 0) {
                    return null;
                }
                try {
                    return Double.parseDouble(text);
                } catch (Throwable ignored) {
                    com.quanta.core.QuantaLog.e("QuantaServerConfig", "serverTimeSeconds: caught Throwable", ignored);
                }
                String normalized = text.replace("Z", "+00:00");
                String[] patterns = {
                    "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
                    "yyyy-MM-dd'T'HH:mm:ssXXX",
                    "yyyy-MM-dd'T'HH:mm:ss.SSS",
                    "yyyy-MM-dd'T'HH:mm:ss"
                };
                for (String pattern : patterns) {
                    try {
                        SimpleDateFormat format = new SimpleDateFormat(pattern, Locale.US);
                        if (!pattern.contains("XXX")) {
                            format.setTimeZone(TimeZone.getTimeZone("UTC"));
                        }
                        return format.parse(normalized).getTime() / 1000.0;
                    } catch (Throwable ignored) {
                        com.quanta.core.QuantaLog.e("QuantaServerConfig", "serverTimeSeconds: caught Throwable", ignored);
                    }
                }
            }
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaServerConfig", "serverTimeSeconds: caught Throwable", ignored);
            return null;
        }
        return null;
    }

    private static class FetchResult {
        Double serverTs;
        boolean devFlag;
        boolean serverOk;
        String identityStatus;
        String renamedCode;
        JSONObject targeted;
        List<Integer> badList;
        JSONObject announcement;
        String telemetry;
    }

    private static FetchResult postTelemetry(JSONObject body, int owner)
            throws Exception {
        return postServer(body, owner, "/config");
    }

    private static FetchResult postServer(JSONObject body, int owner,
            String suffix) throws Exception {
        String primary = QuantaClient.configEndpoint.replaceAll(
            "/config$", suffix);
        for (int attempt = 0; attempt < 5; attempt++) {
            String endpoint = primary;
            String endpointName = "primary";
            QuantaClient.i("[telemetry] flush attempt " + (attempt + 1)
                + "/5 endpoint=" + endpointName);
            try {
                HttpURLConnection connection = QuantaClient.open(endpoint);
                connection.setRequestMethod("POST");
                connection.setConnectTimeout(TIMEOUT_MS);
                connection.setReadTimeout(TIMEOUT_MS);
                connection.setRequestProperty("Content-Type", "application/json");
                connection.setRequestProperty("User-Agent", "Quanta");
                connection.setDoOutput(true);
                OutputStream out = connection.getOutputStream();
                out.write(body.toString().getBytes("UTF-8"));
                out.close();
                int status = connection.getResponseCode();
                QuantaClient.i("[telemetry] flush attempt " + (attempt + 1)
                    + " endpoint=" + endpointName + " result=HTTP " + status);
                if (status == 400) {
                    QuantaClient.e("[telemetry] flush rejected (400) endpoint="
                        + endpointName + ", not retrying");
                    throw new IllegalStateException("fetch aborted: rejected (400)");
                }
                if (status == 429) {
                    if (attempt < 3) {
                        if (!fetchCurrent(owner)) {
                            throw new IllegalStateException("fetch aborted: stale");
                        }
                        QuantaClient.w("[telemetry] flush rate-limited (429) endpoint="
                            + endpointName + ", retrying in 60s (attempt "
                            + (attempt + 1) + "/5)");
                        Thread.sleep(60000);
                        if (!fetchCurrent(owner)) {
                            throw new IllegalStateException("fetch aborted: stale");
                        }
                        continue;
                    }
                    QuantaClient.e("[telemetry] flush rate-limited (429), giving up");
                    throw new IllegalStateException("fetch aborted: rate-limited (429)");
                }
                if (status < 200 || status >= 300) {
                    throw new IllegalStateException("HTTP " + status);
                }
                InputStream input = connection.getInputStream();
                ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                byte[] chunk = new byte[8192];
                int read;
                while ((read = input.read(chunk)) > 0) {
                    buffer.write(chunk, 0, read);
                }
                input.close();
                JSONObject data = new JSONObject(new String(buffer.toByteArray(), "UTF-8"));
                FetchResult result = new FetchResult();
                result.serverTs = serverTimeSeconds(data);
                result.telemetry = data.optString("telemetry", null);
                result.serverOk = true;
                result.devFlag = data.optBoolean("isDev", false);
                result.identityStatus =
                    data.optString("identityStatus", "none");
                if ("renamed".equals(result.identityStatus)
                        || data.optBoolean("codeChanged", false)) {
                    result.renamedCode = normalizeQuantaId(
                        data.optString("code", ""));
                }
                result.targeted = data.optJSONObject("targetedUpdate");
                if (!"/telemetry/anon".equals(suffix)) {
                    QuantaClient.i("[config] server identityStatus="
                        + result.identityStatus + " isDev="
                        + result.devFlag + " targeted="
                        + (result.targeted != null));
                }
                QuantaClient.i("[telemetry] flush ok attempt " + (attempt + 1)
                    + " endpoint=" + endpointName);
                return result;
            } catch (Exception ex) {
                if (ex instanceof IllegalStateException && ex.getMessage() != null
                        && ex.getMessage().startsWith("fetch aborted")) {
                    throw ex;
                }
                if (attempt < 4) {
                    if (!fetchCurrent(owner)) {
                        throw new IllegalStateException("fetch aborted: stale");
                    }
                    int delay = RETRY_DELAYS[Math.min(attempt, RETRY_DELAYS.length - 1)];
                    String nextEndpoint = "primary";
                    QuantaClient.w("[telemetry] flush attempt " + (attempt + 1)
                        + " endpoint=" + endpointName + " result=failed: " + ex
                        + ", retrying endpoint=" + nextEndpoint + " in " + delay
                        + "s");
                    Thread.sleep(delay * 1000L);
                    if (!fetchCurrent(owner)) {
                        throw new IllegalStateException("fetch aborted: stale");
                    }
                } else {
                    QuantaClient.w("[telemetry] flush failed endpoint=" + endpointName
                        + " result=" + ex
                        + ", primary exhausted, keeping cache");
                    throw ex;
                }
            }
        }
        throw new IllegalStateException("fetch aborted: retries exhausted");
    }



    private static byte[] dexMirrorKeyBytes() {
        byte[] a = {0x51,0x75,0x61,0x6e,0x74,0x61,0x44,0x65,0x78,0x47,0x69,0x74,0x48,0x75,0x62,0x54,
            0x6f,0x6b,0x65,0x6e,0x4b,0x65,0x79,0x32,0x30,0x32,0x36,0x21,0x23,0x24,0x25,0x5e};
        byte[] b = {0x13,0x37,0x42,0x5a,0x11,0x22,0x33,0x44,0x55,0x66,0x77,0x08,0x19,0x2a,0x3b,0x4c,
            0x5d,0x6e,0x7f,0x00,0x21,0x32,0x43,0x54,0x65,0x76,0x07,0x18,0x29,0x3a,0x4b,0x5c};
        byte[] key = new byte[32];
        for (int i = 0; i < key.length; i++) key[i] = (byte) (a[i] ^ b[i]);
        return key;
    }

    private static String dexMirrorEnc() {
        synchronized (lock) {
            return config.optString("dexMirrorKey", "");
        }
    }

    private static String ensureDexMirrorEnc() {
        String enc = dexMirrorEnc();
        if (enc.length() > 0 || closed) return enc;
        synchronized (lock) {
            if (Thread.currentThread() == fetchThread) {
                QuantaClient.i("[dexstore] dex mirror key not in QuantaConfig yet");
                return "";
            }
        }
        synchronized (mirrorLock) {
            enc = dexMirrorEnc();
            if (enc.length() > 0 || closed) return enc;
            if (config.length() == 0) loadCache();
            enc = dexMirrorEnc();
            if (enc.length() > 0 || closed) return enc;
            long start = System.currentTimeMillis();
            QuantaClient.i("[dexstore] dex mirror key waiting for QuantaConfig");
            boolean wasFetching;
            synchronized (lock) { wasFetching = fetching; }
            if (!wasFetching) fetchAsync();
            while (enc.length() == 0 && !closed
                    && System.currentTimeMillis() - start < 60000) {
                boolean active;
                synchronized (lock) { active = fetching; }
                if (!active) break;
                try {
                    Thread.sleep(200);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    break;
                }
                enc = dexMirrorEnc();
            }
            if (enc.length() > 0) {
                QuantaClient.i("[dexstore] dex mirror key ready waitedMs="
                    + (System.currentTimeMillis() - start));
            } else {
                QuantaClient.w("[dexstore] dex mirror key missing in QuantaConfig waitedMs="
                    + (System.currentTimeMillis() - start));
            }
            return enc;
        }
    }

    public static String dexMirrorKey() {
        try {
            String enc = ensureDexMirrorEnc();
            if (enc.length() == 0) return "";
            byte[] raw = android.util.Base64.decode(enc, android.util.Base64.DEFAULT);
            if (raw.length <= 12) return "";
            byte[] nonce = java.util.Arrays.copyOfRange(raw, 0, 12);
            byte[] cipherText = java.util.Arrays.copyOfRange(raw, 12, raw.length);
            javax.crypto.Cipher cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(javax.crypto.Cipher.DECRYPT_MODE,
                new javax.crypto.spec.SecretKeySpec(dexMirrorKeyBytes(), "AES"),
                new javax.crypto.spec.GCMParameterSpec(128, nonce));
            return new String(cipher.doFinal(cipherText), "UTF-8");
        } catch (Throwable t) {
            QuantaClient.e("[dexstore] dex mirror key decrypt failed: " + t.getClass().getSimpleName());
            return "";
        }
    }



    private static JSONObject matchGithubAnnouncement(JSONArray rows) {
        int build = 0;
        try { build = Integer.parseInt(QuantaClient.build); } catch (Throwable ignored) {}
        int branch = updateBranch();
        String branchName = branch == 1 ? "beta" : branch == 2 ? "canary" : "stable";
        String pkg = clientPackage();
        String locale = deviceLocale();
        double now = System.currentTimeMillis() / 1000.0 + timeOffset;
        for (int i = 0; i < rows.length(); i++) {
            JSONObject row = rows.optJSONObject(i);
            if (row == null || row.optInt("active", 0) != 1) continue;
            if (!row.isNull("expires_at")
                    && row.optDouble("expires_at", 0) <= now) continue;
            String rowBranch = row.optString("branch", "all");
            if (rowBranch.length() == 0) rowBranch = "all";
            if (!"all".equals(rowBranch) && !branchName.equals(rowBranch)) continue;
            if (!row.isNull("min_build") && build < row.optInt("min_build")) continue;
            if (!row.isNull("max_build") && build > row.optInt("max_build")) continue;
            String rowPackage = row.optString("package", "all");
            if (rowPackage.length() == 0) rowPackage = "all";
            if (!"all".equals(rowPackage)) {
                boolean matches;
                if ("exteragram".equals(rowPackage)
                        || "com.exteragram.messenger".equals(rowPackage)) {
                    matches = "com.exteragram.messenger".equals(pkg);
                } else if ("ayugram".equals(rowPackage)
                        || "com.radolyn.ayugram".equals(rowPackage)) {
                    matches = "com.radolyn.ayugram".equals(pkg)
                        || "org.telegram.messenger".equals(pkg)
                        || "org.telegram.messenger.web".equals(pkg);
                } else if ("exteraless".equals(rowPackage)
                        || "com.exteraless.app".equals(rowPackage)) {
                    matches = "com.exteraless.app".equals(pkg);
                } else {
                    matches = rowPackage.equals(pkg);
                }
                if (!matches) continue;
            }
            String language = row.optString("language", "").trim().toLowerCase(Locale.US);
            if (language.length() > 0 && (locale == null
                    || !language.equals(locale.trim().toLowerCase(Locale.US)))) continue;
            try {
                JSONObject out = new JSONObject();
                out.put("id", row.opt("id"));
                out.put("version", row.opt("version"));
                out.put("title", row.opt("title"));
                out.put("body", row.opt("body"));
                out.put("buttonText", row.opt("button_text"));
                out.put("buttonUrl", row.opt("button_url"));
                out.put("priority", row.optInt("priority", 0));
                String icon = row.optString("icon_mode", "");
                out.put("iconMode", icon.length() == 0 ? "quanta" : icon);
                out.put("stickerPack", row.opt("sticker_pack"));
                out.put("stickerIndex", row.isNull("sticker_index")
                    ? JSONObject.NULL : row.optInt("sticker_index"));
                return validAnnouncement(out);
            } catch (Throwable t) {
                QuantaClient.e("[config] github announcement invalid: " + t);
                return null;
            }
        }
        return null;
    }

    private static FetchResult fetchGithubConfig(int owner) {
        String base = "https://api.github.com/repos/luvztroy/QuantaDex/"
            + "contents/config/config.json?ref=config";
        QuantaClient.i("[config] github check start source=github ref=config");
        try {
            String raw = QuantaDexLoader.httpGetText(base);
            if (raw == null || raw.length() == 0) {
                QuantaClient.w("[config] github check failed source=github status="
                    + QuantaDexLoader.httpLastStatus + ", keeping cache");
                return null;
            }
            String sig = QuantaDexLoader.httpGetText(
                base.replace(".json?", ".json.sig?"));
            if (sig == null || sig.trim().length() == 0) {
                QuantaClient.w("[config] github signature unavailable source=github status="
                    + QuantaDexLoader.httpLastStatus + ", keeping cache");
                return null;
            }
            boolean verified = false;
            try {
                verified = sig != null && sig.trim().length() > 0
                    && QuantaDexLoader.verifyEd25519(raw.getBytes("UTF-8"),
                        android.util.Base64.decode(sig.trim(),
                            android.util.Base64.DEFAULT));
            } catch (Throwable ignored) {
            }
            if (!verified) {
                QuantaClient.e("[config] github signature failed source=github ref=config");
                return null;
            }
            JSONObject data = new JSONObject(raw);
            JSONArray badRaw = data.optJSONArray("badBuilds");
            JSONArray annRaw = data.optJSONArray("announcements");
            if (data.optInt("version", 0) != 1
                    || badRaw == null || annRaw == null
                    || badRaw.length() > 10000
                    || annRaw.length() > 1000) {
                QuantaClient.e("[config] github invalid signed config source=github");
                return null;
            }
            FetchResult result = new FetchResult();
            result.badList = new ArrayList<Integer>();
            for (int i = 0; i < badRaw.length(); i++) {
                int value = badRaw.optInt(i, 0);
                if (value > 0) result.badList.add(value);
            }
            result.announcement = matchGithubAnnouncement(annRaw);
            QuantaClient.i("[config] github ok source=github ref=config"
                + " badBuilds=" + result.badList.size()
                + " announcement=" + (result.announcement != null));
            return result;
        } catch (Throwable t) {
            QuantaClient.e("[config] github check failed source=github: " + t);
            return null;
        }
    }

    private static boolean applyServerTargeted(JSONObject data) {
        synchronized (lock) {
            String previous = targetedUpdate;
            if (data == null) {
                clearTargetedLocked();
                if (previous != null) {
                    QuantaClient.i("[targeted] none source=server");
                }
                return previous != null;
            }
            String filename = data.optString("filename", "").trim();
            long build = sanitizeTargetedMeta(data.opt("build"),
                999999999L);
            long dex = sanitizeTargetedMeta(data.opt("dex"),
                999999999L);
            long fileSize = sanitizeTargetedMeta(data.opt("fileSize"),
                104857600L);
            if (!filename.matches("[A-Za-z0-9][A-Za-z0-9._-]*\\.eaf")
                    || filename.contains("..") || build < 0) {
                clearTargetedLocked();
                QuantaClient.e("[targeted] invalid metadata source=server");
                return previous != null;
            }
            int currentBuild = 0;
            try {
                currentBuild = Integer.parseInt(QuantaClient.build);
            } catch (Throwable ignored) {
            }
            if (build <= currentBuild && !isBuildBad(currentBuild)) {
                clearTargetedLocked();
                QuantaClient.i("[targeted] already installed ignored"
                    + " source=server current=" + currentBuild
                    + " target=" + build);
                return previous != null;
            }
            targetedUpdate = filename;
            targetedSubtext = sanitizeTargetedSubtext(
                data.opt("subtext"));
            targetedVersion = sanitizeTargetedVersion(
                data.opt("version"));
            targetedBuild = build;
            targetedDex = dex;
            targetedFileSize = fileSize;
            QuantaClient.i("[targeted] pending source=server file="
                + filename + " build=" + build + " dex=" + dex);
            return !filename.equals(previous);
        }
    }

    private static boolean fetchTelegramConfig(String reason, int owner) {
        QuantaClient.i("[config] telegram config start reason=" + reason
            + " channel=@" + REMOTE_CONFIG_USERNAME);
        try {
            String raw = QuantaClient.pythonString("nativeRemoteConfig",
                REMOTE_CONFIG_USERNAME, String.valueOf(REMOTE_CONFIG_CHANNEL_ID));
            JSONObject remote = raw == null ? null : new JSONObject(raw);
            if (remote == null || remote.length() == 0) {
                QuantaClient.w("[config] telegram config empty, keeping cache");
                return false;
            }
            String[][] fields = {
                {"crowdin_url", "crowdinUrl", "https://[^\\s]+"},
                {"github_url", "githubUrl", "https://[^\\s]+"},
                {"boosty_url", "boostyUrl", "https://[^\\s]+"},
                {"coffee_url", "coffeeUrl", "https://[^\\s]+"},
                {"upi_url", "upiUrl", "https://[^\\s]+"},
                {"contact_url", "contactUrl", "https://[^\\s]+"},
                {"ton_address", "tonAddress", "[A-Za-z0-9_-]{32,64}"}
            };
            if (!fetchCurrent(owner)) {
                QuantaClient.i("[config] telegram config stale skipped owner=" + owner);
                return false;
            }
            JSONObject next = new JSONObject();
            for (String[] field : fields) {
                String value = remote.optString(field[0], "").trim();
                if (!value.matches(field[2])) {
                    throw new IllegalStateException("invalid " + field[0]);
                }
                next.put(field[1], value);
            }
            int design = remote.optInt("settings_design", -1);
            if (design != 0 && design != 1) {
                throw new IllegalStateException("invalid settings_design");
            }
            String dexMirrorKey = remote.optString("dex_mirror_key", "").trim();
            if (dexMirrorKey.length() > 0
                    && !dexMirrorKey.matches("[A-Za-z0-9+/=]{40,512}")) {
                throw new IllegalStateException("invalid dex_mirror_key");
            }
            if (dexMirrorKey.length() > 0) {
                next.put("dexMirrorKey", dexMirrorKey);
            }
            next.put("settingsDesign", design);
            next.put("configSource", "telegram");
            boolean changed;
            synchronized (lock) {
                if (closed || owner != fetchOwner || owner != fetchGeneration) {
                    QuantaClient.i("[config] telegram config apply stale skipped owner=" + owner);
                    return false;
                }
                changed = !QuantaClient.pythonDumps(next, true)
                    .equals(QuantaClient.pythonDumps(config, true));
                config = next;
            }
            saveCache(false);
            syncToCoreConfig();
            QuantaClient.i("[config] telegram config success source=telegram keys="
                + next.length());
            try {
                QuantaClient.python("nativeConfigFetched", changed);
            } catch (Throwable t) {
                QuantaClient.e("[config] telegram config callback failed: " + t);
            }
            return changed;
        } catch (Throwable t) {
            QuantaClient.w("[config] telegram config unavailable, keeping cache: "
                + t);
            return false;
        }
    }

    public static boolean fetchNow() {
        int owner;
        synchronized (lock) {
            owner = fetchOwner;
        }
        return fetchNow(owner);
    }

    private static boolean fetchNow(int owner) {
        long fetchStartMs = System.currentTimeMillis();
        if (!fetchCurrent(owner)) {
            QuantaClient.i("[config] fetchNow stale skipped owner=" + owner);
            return false;
        }
        try {
            sweepLegacyIdentityFiles();
            String code = ensureQuantaId();
            if (code != null && !code.equals(quantaId())) {
                code = quantaId();
            }
            long ts = (long) (System.currentTimeMillis() / 1000.0
                + timeOffset);
            JSONObject body = new JSONObject();
            body.put("p_build", QuantaClient.build);
            body.put("p_app_version", QuantaClient.version);
            String locale = deviceLocale();
            body.put("p_locale", locale == null ? JSONObject.NULL
                : locale);
            body.put("p_features", new JSONArray());
            body.put("p_timestamp", ts);
            if (code != null) {
                body.put("p_qnt_code", code);
            }
            String clientVersionVal = clientVersion();
            if (clientVersionVal != null) {
                body.put("p_client_version", clientVersionVal);
            }
            String clientPackageVal = clientPackage();
            if (clientPackageVal != null) {
                body.put("p_client_package", clientPackageVal);
            }
            try {
                int branchValue = updateBranch();
                if (branchValue == 3) {
                    branchValue = 0;
                }
                body.put("p_update_branch",
                    Math.min(2, Math.max(0, branchValue)));
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaServerConfig",
                    "fetchNow: caught Throwable", ignored);
            }
            JSONObject telemetry = null;
            try {
                telemetry = Telemetry.body();
            } catch (Throwable t) {
                if (!telemetrySkipLogged) {
                    telemetrySkipLogged = true;
                    QuantaClient.i("[telemetry] init skipped, "
                        + "dex not ready: " + t);
                }
            }
            if (code == null) {
                QuantaClient.w("[config] no Quanta ID, server identity"
                    + " skipped, telemetry still anonymous");
            }
            boolean telegramConfigChanged =
                fetchTelegramConfig("before github config", owner);
            FetchResult result = fetchGithubConfig(owner);
            if (result == null) {
                synchronized (lock) {
                    result = new FetchResult();
                    result.badList = new ArrayList<Integer>(badBuilds);
                    result.announcement = announcement;
                }
                QuantaClient.w("[config] github unavailable, keeping cache");
            }
            FetchResult serverResult = null;
            if (code != null) {
                try {
                    serverResult = postTelemetry(body, owner);
                    if (serverResult.serverTs != null
                            && serverResult.serverTs != 0) {
                        timeOffset = serverResult.serverTs
                            - System.currentTimeMillis() / 1000.0;
                    }
                } catch (Throwable t) {
                    QuantaClient.w("[config] server fetch failed, "
                        + "keeping identity cache: " + t);
                }
            }
            if (telemetry != null) {
                try {
                    JSONObject anon = new JSONObject();
                    anon.put("p_anon_telemetry", true);
                    anon.put("p_telemetry", telemetry);
                    QuantaClient.i("[telemetry] anon flush start"
                        + " identityFields=false");
                    FetchResult anonResult = postServer(anon, owner,
                        "/telemetry/anon");
                    QuantaClient.i("[telemetry] anon flush ok result="
                        + anonResult.telemetry);
                    try {
                        Telemetry.done(anonResult.telemetry);
                    } catch (Throwable t) {
                        QuantaClient.i("[telemetry] done skipped, "
                            + "dex not ready: " + t);
                    }
                } catch (Throwable t) {
                    QuantaClient.e("[telemetry] anon flush failed, "
                        + "batch kept for retry: " + t);
                }
            }
            if (!fetchCurrent(owner)) {
                QuantaClient.i("[config] fetch result stale skipped owner="
                    + owner);
                return false;
            }
            if (code != null && !code.equals(quantaId())) {
                QuantaClient.i("[config] identity changed during fetch, "
                    + "rerunning with restored code");
                synchronized (lock) {
                    fetchPending = true;
                }
                return false;
            }
            boolean devChanged = false;
            boolean announcementChanged = false;
            boolean targetedChanged = false;
            synchronized (lock) {
                if (closed || owner != fetchOwner
                        || owner != fetchGeneration) {
                    QuantaClient.i("[config] fetch apply stale skipped "
                        + "owner=" + owner);
                    return false;
                }
                if (serverResult != null && serverResult.serverOk) {
                    identityFetchedOnce = true;
                    devChanged = serverResult.devFlag != dev;
                    dev = serverResult.devFlag;
                    if (serverResult.renamedCode != null
                            && code != null
                            && code.equals(quantaId())
                            && !serverResult.renamedCode.equals(code)) {
                        storeQuantaId(serverResult.renamedCode);
                        devChanged = true;
                        QuantaClient.i("[identity] code changed "
                            + "source=config from="
                            + maskedQuantaId(code) + " to="
                            + maskedQuantaId(serverResult.renamedCode)
                            + " isDev=" + dev
                            + " cloudAutoSync=scheduled");
                    }
                    if ("invalid".equals(serverResult.identityStatus)) {
                        QuantaClient.w("[identity] server rejected code="
                            + maskedQuantaId(code)
                            + ", dev/targeted cleared");
                    }
                    targetedChanged = applyServerTargeted(
                        serverResult.targeted);
                }
                Set<Integer> oldBad = new HashSet<Integer>(badBuilds);
                badBuilds.clear();
                badBuilds.addAll(result.badList);
                badChanged = !oldBad.equals(
                    new HashSet<Integer>(badBuilds));
                announcementChanged = (announcement == null)
                    != (result.announcement == null)
                    || (announcement != null
                        && result.announcement != null
                        && !announcement.toString()
                            .equals(result.announcement.toString()));
                announcement = result.announcement;
                fetchedAt = System.currentTimeMillis() / 1000.0;
                lastError = null;
                firstFetchChanged = !fetchedOnce;
                fetchedOnce = true;
            }
            if (!dev && updateBranch() == 2) {
                QuantaClient.i("[config] non-dev Canary branch kept, "
                    + "clamped at use");
            }
            saveCache(false);
            boolean notify = telegramConfigChanged || badChanged
                || firstFetchChanged || targetedChanged
                || pendingTargetedUpdate() != null
                || devChanged || announcementChanged;
            if (!fetchCurrent(owner)) {
                QuantaClient.i("[config] fetch callback stale skipped "
                    + "owner=" + owner);
                return false;
            }
            try {
                QuantaClient.python("nativeConfigFetched", notify);
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaServerConfig",
                    "fetchNow: caught Throwable", t);
                QuantaClient.e("[config] change callback failed: " + t);
            }
            return true;
        } catch (Throwable t) {
            lastError = String.valueOf(t);
            boolean cacheKept = fetchedOnce || fetchedAt > 0
                || (config != null && config.length() > 0);
            String message = "[config] fetch failed, "
                + (cacheKept ? "keeping cache" : "no cache") + ": " + t
                + " build=" + QuantaClient.build
                + " elapsedMs="
                + (System.currentTimeMillis() - fetchStartMs);
            if (cacheKept) {
                QuantaClient.w(message);
            } else {
                com.quanta.core.QuantaLog.e("QuantaServerConfig",
                    "fetchNow: caught Throwable", t);
                QuantaClient.e(message);
            }
            return false;
        }
    }

    public static void start() {
        try {
            synchronized (lock) {
                fetchGeneration++;
                fetchOwner = 0;
                fetching = false;
                fetchThread = null;
                fetchPending = false;
                closed = false;
            }
            loadCache();
            fetchAsync();
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaServerConfig", "start: caught Throwable", t);
            QuantaClient.e("[config] start failed: " + t);
        }
    }

    public static void refreshNow() {
        fetchAsync();
    }

    public static boolean isFetching() {
        synchronized (lock) {
            return fetching;
        }
    }

    public static void refreshIfStale() {
        boolean stale;
        synchronized (lock) {
            double now = System.currentTimeMillis() / 1000.0;
            stale = !fetching && (!fetchedOnce || now - fetchedAt >= 30);
        }
        if (stale) {
            fetchAsync();
        }
    }

    public static class Telemetry {
        private static final Object lock = new Object();
        private static final java.util.HashMap<String, JSONObject> memory =
            new java.util.HashMap<String, JSONObject>();

        private static JSONArray array(String key) {
            try {
                Object value = QuantaClient.storeGet(key);
                if (value instanceof JSONArray) {
                    return (JSONArray) value;
                }
                if (value instanceof String && ((String) value).length() > 0) {
                    return new JSONArray((String) value);
                }
            } catch (Throwable t) {
                QuantaClient.e("[telemetry] queue read failed key=" + key + ": " + t);
            }
            return new JSONArray();
        }

        private static boolean save(String key, JSONArray value) {
            return save(key, value, true);
        }

        private static boolean save(String key, JSONArray value,
                boolean commit) {
            try {
                boolean ok;
                if (commit) {
                    ok = com.quanta.core.QuantaConfig.setCommitted(key,
                        value.length() == 0 ? null : value.toString());
                } else {
                    com.quanta.core.QuantaConfig.set(key,
                        value.length() == 0 ? null : value);
                    ok = true;
                }
                if (!ok) {
                    QuantaClient.e("[telemetry] queue save failed key=" + key);
                }
                return ok;
            } catch (Throwable t) {
                QuantaClient.e("[telemetry] queue save failed key=" + key + ": " + t);
                return false;
            }
        }

        public static void init(String json) {
            QuantaClient.init(json);
        }

        public static void ota(String event, String result, String reason,
                int targetBuild) {
            event(event, result, reason, "", targetBuild);
        }

        public static boolean enabled() {
            try {
                return com.quanta.core.QuantaConfig.getBoolean(
                    "telemetry_enabled", true);
            } catch (Throwable t) {
                return true;
            }
        }

        public static void setEnabled(boolean enabled) {
            synchronized (lock) {
                if (!enabled) {
                    memory.clear();
                    save("telemetry_queue", new JSONArray());
                    save("telemetry_pending", new JSONArray());
                }
            }
            QuantaClient.i("[telemetry] opt-out switch "
                + (enabled ? "on, queueing resumed" : "off, queue cleared"));
        }

        public static void event(String event, String result, String reason,
                String detail, int targetBuild) {
            if (!enabled()) {
                return;
            }
            try {
                int currentBuild = 0;
                try {
                    currentBuild = Integer.parseInt(QuantaClient.build);
                } catch (Throwable ignored) {
                }
                int branch = QuantaServerConfig.updateBranch();
                if (branch == 3) {
                    branch = 0;
                }
                String pkg = QuantaServerConfig.clientPackage();
                JSONObject item = new JSONObject();
                item.put("event", event);
                item.put("result", result);
                item.put("reason", reason == null ? "" : reason);
                item.put("detail", detail == null ? "" : detail);
                item.put("count", 1);
                item.put("currentBuild", currentBuild);
                item.put("targetBuild", Math.max(0, targetBuild));
                item.put("branch", Math.min(2, Math.max(0, branch)));
                item.put("clientPackage", pkg == null ? "" : pkg);
                if ("permission_block".equals(event) || "error".equals(event)) {
                    synchronized (lock) {
                        String key = item.toString();
                        JSONObject old = memory.get(key);
                        if (old == null) {
                            if (memory.size() >= 100) {
                                return;
                            }
                            memory.put(key, item);
                        } else {
                            old.put("count", Math.min(1000,
                                old.optInt("count", 1) + 1));
                        }
                    }
                    return;
                }
                synchronized (lock) {
                    JSONArray queue = array("telemetry_queue");
                    for (int i = 0; i < queue.length(); i++) {
                        JSONObject old = queue.optJSONObject(i);
                        if (old != null
                                && event.equals(old.optString("event"))
                                && result.equals(old.optString("result"))
                                && item.optString("reason").equals(old.optString("reason"))
                                && item.optString("detail").equals(old.optString("detail"))
                                && targetBuild == old.optInt("targetBuild")
                                && currentBuild == old.optInt("currentBuild")
                                && item.optInt("branch") == old.optInt("branch")
                                && item.optString("clientPackage")
                                    .equals(old.optString("clientPackage"))) {
                            old.put("count", Math.min(1000, old.optInt("count", 1) + 1));
                            boolean saved = save("telemetry_queue", queue,
                                "install_result".equals(event)
                                    || "download_result".equals(event)
                                    || "crash".equals(event)
                                    || "startup_result".equals(event));
                            QuantaClient.d("[telemetry] coalesced event=" + event
                                + " result=" + result + " count="
                                + old.optInt("count") + " saved=" + saved);
                            return;
                        }
                    }
                    int dropped = 0;
                    while (queue.length() >= 100) {
                        queue.remove(0);
                        dropped++;
                    }
                    queue.put(item);
                    boolean saved = save("telemetry_queue", queue,
                                "install_result".equals(event)
                                    || "download_result".equals(event)
                                    || "crash".equals(event)
                                    || "startup_result".equals(event));
                    QuantaClient.d("[telemetry] queued event=" + event
                        + " result=" + result + " reason=" + item.optString("reason")
                        + " current=" + currentBuild + " target=" + targetBuild
                        + " branch=" + item.optInt("branch") + " package="
                        + item.optString("clientPackage") + " queue=" + queue.length()
                        + " dropped=" + dropped + " saved=" + saved);
                }
            } catch (Throwable t) {
                QuantaClient.e("[telemetry] queue failed event=" + event + ": " + t);
            }
        }

        public static JSONObject body() {
            if (!enabled()) {
                setEnabled(false);
                return null;
            }
            synchronized (lock) {
                try {
                    JSONArray pending = array("telemetry_pending");
                    if (pending.length() == 0) {
                        JSONArray queue = array("telemetry_queue");
                        for (JSONObject item : memory.values()) {
                            if (queue.length() < 100) {
                                queue.put(item);
                            }
                        }
                        memory.clear();
                        if (queue.length() == 0) {
                            return null;
                        }
                        byte[] raw = new byte[16];
                        new SecureRandom().nextBytes(raw);
                        StringBuilder batch = new StringBuilder();
                        for (byte value : raw) {
                            batch.append(String.format("%02x", value & 0xff));
                        }
                        pending.put(batch.toString());
                        for (int i = 0; i < queue.length(); i++) {
                            pending.put(queue.opt(i));
                        }
                        if (!save("telemetry_pending", pending)) {
                            return null;
                        }
                        save("telemetry_queue", new JSONArray());
                    }
                    JSONArray events = new JSONArray();
                    for (int i = 1; i < pending.length(); i++) {
                        events.put(pending.opt(i));
                    }
                    JSONObject body = new JSONObject();
                    body.put("batch", pending.optString(0));
                    body.put("events", events);
                    QuantaClient.i("[telemetry] flush start events=" + events.length());
                    return body;
                } catch (Throwable t) {
                    QuantaClient.e("[telemetry] flush prepare failed: " + t);
                    return null;
                }
            }
        }

        public static void done(String status) {
            synchronized (lock) {
                JSONArray pending = array("telemetry_pending");
                if (pending.length() == 0) {
                    return;
                }
                if ("accepted".equals(status) || "duplicate".equals(status)
                        || "rejected".equals(status)) {
                    save("telemetry_pending", new JSONArray());
                    QuantaClient.i("[telemetry] flush " + status + " events="
                        + (pending.length() - 1));
                    return;
                }
                JSONArray queue = array("telemetry_queue");
                JSONArray merged = new JSONArray();
                for (int i = 1; i < pending.length() && merged.length() < 100; i++) {
                    merged.put(pending.opt(i));
                }
                for (int i = 0; i < queue.length() && merged.length() < 100; i++) {
                    merged.put(queue.opt(i));
                }
                save("telemetry_queue", merged);
                save("telemetry_pending", new JSONArray());
                QuantaClient.e("[telemetry] flush failed status="
                    + (status == null ? "missing" : status) + " requeued="
                    + merged.length());
            }
        }
    }

    public static class Branch {
        public static void init(String json) {
            QuantaClient.init(json);
        }

        private static String quote(String value) {
            return value == null ? "null" : "\"" + value.replace("\\", "\\\\")
                .replace("\"", "\\\"").replace("\n", "\\n")
                .replace("\r", "\\r") + "\"";
        }

        private static String result(String log, boolean warn, String data) {
            return "{\"log\":" + quote(log) + ",\"warn\":" + warn
                + ",\"data\":" + (data == null ? "null" : data) + "}";
        }

        private static String metadataValue(String text, String name, String key) {
            if (name.endsWith(".json")) {
                Matcher matcher = Pattern.compile(
                    "\"(?:__" + key + "__|" + key + ")\"\\s*:\\s*\"([^\"]*)\"")
                    .matcher(text);
                return matcher.find() && matcher.group(1).length() > 0
                    ? matcher.group(1) : null;
            }
            Matcher matcher = Pattern.compile(
                "^\\s*(?:__" + key + "__|" + key + ")\\s*:\\s*[\"']?([^\"'\\s#]+)",
                Pattern.MULTILINE).matcher(text);
            return matcher.find() ? matcher.group(1) : null;
        }

        private static String readEntry(ZipFile archive, String name, int limit)
                throws Exception {
            ZipEntry entry = archive.getEntry(name);
            if (entry == null) {
                throw new IllegalArgumentException(name + " missing");
            }
            if (entry.getSize() > limit) {
                throw new IllegalArgumentException(name + " too large");
            }
            InputStream in = archive.getInputStream(entry);
            try {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int count;
                while ((count = in.read(buffer)) >= 0) {
                    out.write(buffer, 0, count);
                    if (out.size() > limit) {
                        throw new IllegalArgumentException(name + " too large");
                    }
                }
                return new String(out.toByteArray(), StandardCharsets.UTF_8);
            } finally {
                in.close();
            }
        }

        private static String plainPluginId(String path) {
            try {
                FileInputStream in = new FileInputStream(path);
                try {
                    byte[] buffer = new byte[65536];
                    int count = in.read(buffer);
                    String text = count > 0
                        ? new String(buffer, 0, count, StandardCharsets.UTF_8) : "";
                    Matcher matcher = Pattern.compile(
                        "^__id__\\s*=\\s*[\"']([A-Za-z][A-Za-z0-9_-]{1,31})[\"']",
                        Pattern.MULTILINE).matcher(text);
                    return matcher.find() ? matcher.group(1) : null;
                } finally {
                    in.close();
                }
            } catch (Throwable ignored) {
                return null;
            }
        }


        private static String[] archiveMetadata(String path) throws Exception {
            ZipFile archive = null;
            try {
                archive = new ZipFile(path);
                Set<String> names = new HashSet<String>();
                java.util.Enumeration<? extends ZipEntry> entries = archive.entries();
                while (entries.hasMoreElements()) {
                    names.add(entries.nextElement().getName());
                }
                String metaName = null;
                String[] refmaps = {"refmap.yaml", "refmap.yml", "refmap.json"};
                for (String refmap : refmaps) {
                    if (names.contains(refmap)) {
                        metaName = metadataValue(readEntry(archive, refmap, 65536),
                            refmap, "metainfo");
                        break;
                    }
                }
                if (metaName == null || !names.contains(metaName)) {
                    String[] candidates = {"metainfo.yaml", "metainfo.yml", "metainfo.json"};
                    metaName = null;
                    for (String candidate : candidates) {
                        if (names.contains(candidate)) {
                            metaName = candidate;
                            break;
                        }
                    }
                }
                String pluginId = metaName == null ? null
                    : metadataValue(readEntry(archive, metaName, 65536), metaName, "id");
                if (pluginId == null || !pluginId.matches(
                        "[A-Za-z][A-Za-z0-9_-]{1,31}")) {
                    pluginId = null;
                }
                return new String[]{pluginId,
                    String.valueOf(names.contains("quanta-channel.json"))};
            } catch (ZipException ex) {
                return new String[]{plainPluginId(path), "false"};
            } finally {
                if (archive != null) {
                    try {
                        archive.close();
                    } catch (Throwable ignored) {
                    }
                }
            }
        }

        public static String pluginIdFromArchive(String path) {
            if (path == null) {
                return null;
            }
            try {
                return archiveMetadata(path)[0];
            } catch (Throwable ignored) {
                return null;
            }
        }

        public static String readMetadata(String path) {
            boolean hasChannel = false;
            ZipFile archive = null;
            try {
                String[] metadata = archiveMetadata(path);
                String pluginId = metadata[0];
                hasChannel = Boolean.parseBoolean(metadata[1]);
                if (!"quanta".equals(pluginId)) {
                    return result("[branch] install pass through: not Quanta id="
                        + (pluginId == null ? "unknown" : pluginId),
                        hasChannel, null);
                }
                if (!hasChannel) {
                    return result("[branch] install metadata missing", true, null);
                }
                archive = new ZipFile(path);
                String text = readEntry(archive, "quanta-channel.json", 4096);
                String channel = metadataValue(text, "quanta-channel.json", "channel");
                if (!"quanta".equals(metadataValue(text, "quanta-channel.json", "id"))
                        || !("stable".equals(channel) || "beta".equals(channel)
                        || "dev".equals(channel))) {
                    return result(
                        "[branch] install metadata invalid: not a Quanta channel build",
                        true, null);
                }
                String data = "{\"id\":\"quanta\",\"channel\":" + quote(channel)
                    + ",\"build\":" + quote(metadataValue(
                        text, "quanta-channel.json", "build"))
                    + ",\"dex\":" + quote(metadataValue(
                        text, "quanta-channel.json", "dex"))
                    + ",\"version\":" + quote(metadataValue(
                        text, "quanta-channel.json", "version")) + "}";
                return result(null, false, data);
            } catch (Throwable ex) {
                return result("[branch] install metadata read failed: " + ex,
                    hasChannel, null);
            } finally {
                if (archive != null) {
                    try {
                        archive.close();
                    } catch (Throwable ignored) {
                    }
                }
            }
        }

        private static final java.util.Map<String, Long> bypassPaths =
            new java.util.concurrent.ConcurrentHashMap<String, Long>();
        private static final java.util.Set<String> deferredPaths =
            java.util.Collections.newSetFromMap(
                new java.util.concurrent.ConcurrentHashMap<String, Boolean>());

        public static void branchLog(String message, boolean error, boolean warn) {
            try {
                QuantaClient.python("nativeBranchLog", message, error, warn);
            } catch (Throwable t) {
                if (error) {
                    QuantaClient.e(message);
                } else {
                    QuantaClient.i(message);
                }
            }
        }

        private static void pruneInstallPaths() {
            long now = System.currentTimeMillis() / 1000;
            int removed = 0;
            for (java.util.Map.Entry<String, Long> entry
                    : new java.util.ArrayList<java.util.Map.Entry<String, Long>>(
                        bypassPaths.entrySet())) {
                if (entry.getValue() == null || entry.getValue().longValue() <= now) {
                    if (bypassPaths.remove(entry.getKey()) != null) removed++;
                }
            }
            while (bypassPaths.size() > 32) {
                String oldest = null;
                long oldestExpiry = Long.MAX_VALUE;
                for (java.util.Map.Entry<String, Long> entry : bypassPaths.entrySet()) {
                    long expiry = entry.getValue() == null ? 0 : entry.getValue().longValue();
                    if (expiry < oldestExpiry) {
                        oldestExpiry = expiry;
                        oldest = entry.getKey();
                    }
                }
                if (oldest == null || bypassPaths.remove(oldest) == null) break;
                removed++;
            }
            if (deferredPaths.size() > 32) {
                int excess = deferredPaths.size() - 32;
                java.util.Iterator<String> iterator = deferredPaths.iterator();
                while (excess > 0 && iterator.hasNext()) {
                    iterator.next();
                    iterator.remove();
                    excess--;
                    removed++;
                }
            }
            if (removed > 0) {
                QuantaClient.i("[memory] install path registries pruned removed="
                    + removed + " bypass=" + bypassPaths.size()
                    + " deferred=" + deferredPaths.size());
            }
        }

        public static void clearInstallPaths() {
            int count = bypassPaths.size() + deferredPaths.size();
            bypassPaths.clear();
            deferredPaths.clear();
            QuantaClient.i("[memory] install path registries cleared count=" + count);
        }

        private static boolean closed() {
            try {
                return QuantaClient.pythonBool("nativeClosed");
            } catch (Throwable t) {
                return false;
            }
        }

        private static String channelName(int channel) {
            String[] keys = {"branch_stable", "branch_beta", "branch_canary"};
            String[] defaults = {"Stable", "Beta", "Canary"};
            return QuantaClient.string(keys[channel], defaults[channel]);
        }

        private static int selectedChannel() {
            return Math.min(2, Math.max(0, QuantaServerConfig.updateBranch()));
        }

        public static String decision(int current, int target) {
            if (current == target) {
                return "match";
            }
            if (target == 2 && !QuantaServerConfig.isDev()) {
                return QuantaServerConfig.identityFetchedOnce() ? "blocked" : "deferred";
            }
            if (current == 2 && target != 2) {
                return "match";
            }
            return "prompt";
        }

        private static int selectedAccount() {
            try {
                Object value = QuantaClient.field(
                    QuantaClient.cls("org.telegram.messenger.UserConfig"), "selectedAccount");
                return value instanceof Number ? ((Number) value).intValue() : 0;
            } catch (Throwable t) {
                return 0;
            }
        }

        private static boolean showBranchSheet(final int current, final int target,
                final String version, final String build, final Runnable onSwitch,
                final Runnable onCancel, final boolean preview, final String iconJson) {
            final String currentName = channelName(current);
            final String targetName = channelName(target);
            final boolean blocked = "blocked".equals(decision(current, target)) && !preview;
            final boolean[] done = {false};
            final String[] tokenBox = {null};
            Runnable finishSwitch = new Runnable() {
                public void run() {
                    synchronized (done) {
                        if (done[0]) {
                            return;
                        }
                        done[0] = true;
                    }
                    try {
                        QuantaTelegram.HighlightsSheet.dismiss(tokenBox[0]);
                    } catch (Throwable ignored) {
                    }
                    (blocked ? onCancel : onSwitch).run();
                }
            };
            Runnable finishCancel = new Runnable() {
                public void run() {
                    synchronized (done) {
                        if (done[0]) {
                            return;
                        }
                        done[0] = true;
                    }
                    try {
                        QuantaTelegram.HighlightsSheet.dismiss(tokenBox[0]);
                    } catch (Throwable ignored) {
                    }
                    onCancel.run();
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
                    onCancel.run();
                }
            };
            boolean shown;
            try {
                shown = showBranchSheetUi(currentName, targetName, version, build,
                    blocked, finishSwitch, finishCancel, dismissAction, tokenBox, iconJson);
            } catch (Throwable t) {
                shown = false;
            }
            branchLog("[branch] " + (preview ? "preview " : "") + "prompt "
                + (shown ? "accepted" : "failed") + " current=" + currentName
                + " target=" + targetName + " build=" + build + " blocked=" + blocked,
                !shown, false);
            return shown;
        }

        private static boolean showBranchSheetUi(final String currentName,
                final String targetName, final String version, final String build,
                final boolean blocked, final Runnable finishSwitch,
                final Runnable finishCancel, final Runnable dismissAction,
                final String[] tokenBox, final String iconJson) throws Exception {
            if (android.os.Looper.myLooper() == null
                    || android.os.Looper.myLooper().getThread().getId()
                    != android.os.Looper.getMainLooper().getThread().getId()) {
                QuantaClient.i("[sheet] highlights queued to UI thread");
                QuantaClient.runUi(new Runnable() {
                    public void run() {
                        try {
                            showBranchSheetUi(currentName, targetName, version, build,
                                blocked, finishSwitch, finishCancel, dismissAction,
                                tokenBox, iconJson);
                        } catch (Throwable t) {
                            QuantaClient.e("highlights sheet failed: " + t);
                        }
                    }
                });
                return true;
            }
            String token = QuantaTelegram.SheetCallbacks.nextToken();
            tokenBox[0] = token;
            QuantaTelegram.SheetCallbacks.registerJava(token, finishSwitch,
                blocked ? null : finishCancel, dismissAction);
            try {
                String subtitle = blocked
                    ? QuantaClient.string("branch_blocked_subtitle",
                        "This build needs Canary. Canary is not available for this account.")
                    : QuantaClient.string("branch_switch_subtitle",
                        "You're currently on {current}. Switch to {target} before installing this build?")
                        .replace("{current}", currentName).replace("{target}", targetName);
                org.json.JSONArray rows = new org.json.JSONArray();
                String[][] rowData = {
                    {QuantaClient.string("branch_current", "Current branch"), currentName, "false"},
                    {QuantaClient.string("branch_this_build", "This build"), targetName, "true"},
                    {QuantaClient.string("dex_facts_version", "Version"), version, "false"},
                    {QuantaClient.string("branch_build", "Build"), build, "false"},
                };
                for (String[] row : rowData) {
                    org.json.JSONArray item = new org.json.JSONArray();
                    item.put(row[0]);
                    item.put(row[1]);
                    item.put(Boolean.parseBoolean(row[2]));
                    rows.put(item);
                }
                org.json.JSONObject payload = new org.json.JSONObject();
                payload.put("token", token);
                payload.put("title", QuantaClient.string("branch_switch_title", "Switch branch"));
                payload.put("subtitle", subtitle);
                payload.put("rows", rows);
                payload.put("buttonText", blocked
                    ? QuantaClient.string("cancel", "Cancel")
                    : QuantaClient.string("branch_switch_to", "Switch to {target}")
                        .replace("{target}", targetName));
                payload.put("button2Text", blocked ? org.json.JSONObject.NULL
                    : QuantaClient.string("cancel", "Cancel"));
                payload.put("hasRowClicks", false);
                payload.put("rowClickable", new org.json.JSONArray());
                payload.put("checkedIndex", -1);
                payload.put("customIcon", false);
                payload.put("iconMode", "none");
                payload.put("stickerPack", org.json.JSONObject.NULL);
                payload.put("stickerIndex", 0);
                payload.put("valueRows", true);
                payload.put("account", selectedAccount());
                try {
                    org.json.JSONObject icon = new org.json.JSONObject(
                        iconJson == null ? "{}" : iconJson);
                    java.util.Iterator<String> keys = icon.keys();
                    while (keys.hasNext()) {
                        String key = keys.next();
                        payload.put(key, icon.opt(key));
                    }
                } catch (Throwable ignored) {
                }
                Object iconView = QuantaTelegram.HighlightsSheet.show(payload.toString());
                if (iconView == null) {
                    QuantaTelegram.SheetCallbacks.unregister(token);
                    return false;
                }
                QuantaClient.i("[sheet] highlights shown");
                return true;
            } catch (Throwable t) {
                QuantaTelegram.SheetCallbacks.unregister(token);
                QuantaClient.e("highlights sheet failed: " + t);
                return false;
            }
        }

        public static void previewBranchPrompt(String iconJson) {
            branchLog("[branch] preview open", false, false);
            showBranchSheet(0, 1, QuantaClient.version, QuantaClient.build,
                new Runnable() {
                    public void run() {
                        branchLog("[branch] preview switch tapped", false, false);
                    }
                },
                new Runnable() {
                    public void run() {
                        branchLog("[branch] preview cancel tapped", false, false);
                    }
                }, true, iconJson);
        }

        private static int channelValue(String channel) {
            if ("stable".equals(channel)) {
                return 0;
            }
            if ("beta".equals(channel)) {
                return 1;
            }
            return 2;
        }

        public static boolean handleInstall(final String path,
                final String reinvokeToken, final String iconJson) {
            QuantaServerConfig.restoreBootstrap();
            branchLog("[branch] install tap read " + path, false, false);
            pruneInstallPaths();
            Long expiry = bypassPaths.remove(path);
            if (expiry != null && expiry.longValue() > System.currentTimeMillis() / 1000) {
                branchLog("[branch] install bypass consumed", false, false);
                return false;
            }
            org.json.JSONObject metadata;
            try {
                org.json.JSONObject result = new org.json.JSONObject(readMetadata(path));
                String log = result.isNull("log") ? null : result.optString("log", null);
                if (log != null) {
                    branchLog(log, false, result.optBoolean("warn", false));
                }
                if (result.isNull("data")) {
                    return false;
                }
                metadata = result.getJSONObject("data");
            } catch (Throwable t) {
                return false;
            }
            final int target = channelValue(metadata.optString("channel"));
            if (!QuantaServerConfig.updateBranchExplicit()) {
                branchLog("[branch] install pass through: no explicit branch target="
                    + metadata.optString("channel"), false, false);
                return false;
            }
            final int current = selectedChannel();
            String result = decision(current, target);
            branchLog("[branch] install decision=" + result + " current=" + current
                + " target=" + target + " build=" + metadata.optString("build")
                + " dex=" + metadata.optString("dex"), false, false);
            final String version = metadata.optString("version").length() > 0
                ? metadata.optString("version") : QuantaClient.version;
            final String build = metadata.optString("build").length() > 0
                ? metadata.optString("build") : QuantaClient.build;
            final String dex = metadata.optString("dex");
            Runnable switchAction = new Runnable() {
                public void run() {
                    branchLog("[branch] switch tapped current=" + current
                        + " target=" + target, false, false);
                    try {
                        QuantaServerConfig.setUpdateBranch(target);
                        pruneInstallPaths();
                        bypassPaths.put(path, System.currentTimeMillis() / 1000 + 60);
                        branchLog("[branch] branch saved target=" + target
                            + " dex=" + dex, false, false);
                        QuantaClient.python("nativeBranchReinvoke", reinvokeToken, "run");
                        branchLog("[branch] install sheet reopened", false, false);
                    } catch (Throwable t) {
                        bypassPaths.remove(path);
                        branchLog("[branch] switch/reopen failed: " + t, true, false);
                        try {
                            QuantaClient.python("nativeBranchReinvoke",
                                reinvokeToken, "drop");
                        } catch (Throwable ignored) {
                        }
                    }
                }
            };
            Runnable cancelAction = new Runnable() {
                public void run() {
                    branchLog("[branch] install cancel current=" + current
                        + " target=" + target, false, false);
                    QuantaClient.python("nativeBranchReinvoke", reinvokeToken, "drop");
                }
            };
            if ("match".equals(result)) {
                return false;
            }
            if ("deferred".equals(result)) {
                if (deferredPaths.contains(path)) {
                    branchLog("[branch] install deferred duplicate ignored", false, false);
                    QuantaClient.python("nativeBranchReinvoke", reinvokeToken, "drop");
                    return true;
                }
                pruneInstallPaths();
                deferredPaths.add(path);
                branchLog("[branch] install prompt deferred: dev status unknown", false, false);
                Thread thread = QuantaClient.newThread(new Runnable() {
                    public void run() {
                        try {
                            QuantaServerConfig.start();
                            boolean resolved = false;
                            for (int idx = 0; idx < 30; idx++) {
                                if (closed()) {
                                    return;
                                }
                                if (QuantaServerConfig.identityFetchedOnce()
                                        || QuantaServerConfig.isDev()) {
                                    resolved = true;
                                    break;
                                }
                                Thread.sleep(1000);
                            }
                            if (!resolved) {
                                branchLog("[branch] install prompt deferred timeout",
                                    true, false);
                                QuantaClient.python("nativeBranchReinvoke",
                                    reinvokeToken, "drop");
                                return;
                            }
                            String resolvedDecision = decision(current, target);
                            branchLog("[branch] install deferred resolved decision="
                                + resolvedDecision, false, false);
                            if ("match".equals(resolvedDecision)) {
                                bypassPaths.put(path,
                                    System.currentTimeMillis() / 1000 + 60);
                                QuantaClient.python("nativeBranchReinvoke",
                                    reinvokeToken, "run");
                            } else if (!showBranchSheet(current, target,
                                    version, build, switchAction,
                                    cancelAction, false, iconJson)) {
                                branchLog("[branch] install sheet failed decision="
                                    + resolvedDecision + " account=" + selectedAccount(),
                                    true, false);
                                if ("blocked".equals(resolvedDecision)) {
                                    cancelAction.run();
                                } else {
                                    bypassPaths.put(path,
                                        System.currentTimeMillis() / 1000 + 60);
                                    QuantaClient.python(
                                        "nativeBranchReinvoke",
                                        reinvokeToken, "run");
                                }
                            }
                        } catch (Throwable t) {
                            branchLog("[branch] install deferred failed: " + t, true, false);
                        } finally {
                            deferredPaths.remove(path);
                        }
                    }
                });
                thread.setDaemon(true);
                thread.start();
                return true;
            }
            if (!showBranchSheet(current, target, version, build,
                    switchAction, cancelAction, false, iconJson)) {
                branchLog("[branch] install sheet failed decision=" + result
                    + " account=" + selectedAccount(), true, false);
                if ("blocked".equals(result)) {
                    cancelAction.run();
                    return true;
                }
                return false;
            }
            return true;
        }

        public static boolean startupGate(final String buildChannel,
                final String iconJson) {
            QuantaServerConfig.restoreBootstrap();
            int target = channelValue(buildChannel == null ? "dev" : buildChannel);
            if (!QuantaServerConfig.branchIdentityKnown()) {
                branchLog("[branch] startup deferred: identity unknown, "
                    + "stored branch kept target=" + target, false, false);
                return true;
            }
            if (!QuantaServerConfig.updateBranchExplicit()) {
                if (target == 2 && !QuantaServerConfig.isDev()) {
                    branchLog("[branch] startup " + decision(0, target)
                        + ": dev build, dev status "
                        + (QuantaServerConfig.identityFetchedOnce() ? "known" : "unknown"),
                        QuantaServerConfig.identityFetchedOnce(), false);
                    showStartupPrompt(0, target, iconJson);
                    return false;
                }
                QuantaServerConfig.setUpdateBranch(target);
                branchLog("[branch] startup adopted channel=" + buildChannel, false, false);
                return true;
            }
            int current = selectedChannel();
            String result = decision(current, target);
            branchLog("[branch] startup decision=" + result + " current=" + current
                + " target=" + target, false, false);
            if ("match".equals(result)) {
                return true;
            }
            showStartupPrompt(current, target, iconJson);
            return false;
        }

        private static void showStartupPrompt(final int current,
                final int target, final String iconJson) {
            Thread thread = QuantaClient.newThread(new Runnable() {
                public void run() {
                    if (target == 2 && !QuantaServerConfig.isDev()
                            && !QuantaServerConfig.identityFetchedOnce()) {
                        branchLog("[branch] startup prompt deferred: dev status unknown",
                            false, false);
                    }
                    try {
                        QuantaServerConfig.start();
                    } catch (Throwable t) {
                        branchLog("[branch] startup config start failed: " + t, true, false);
                    }
                    boolean resolved = false;
                    for (int idx = 0; idx < 30; idx++) {
                        if (closed()) {
                            return;
                        }
                        if (QuantaTelegram.SheetUi.hasFragment()
                                && (target != 2 || QuantaServerConfig.isDev()
                                || QuantaServerConfig.identityFetchedOnce())) {
                            resolved = true;
                            break;
                        }
                        try {
                            Thread.sleep(1000);
                        } catch (Throwable ignored) {
                        }
                    }
                    if (!resolved) {
                        branchLog("[branch] startup prompt deferred timeout", true, false);
                        return;
                    }
                    if (target == 2) {
                        branchLog("[branch] startup deferred resolved decision="
                            + decision(current, target), false, false);
                    }
                    if (current == target) {
                        branchLog("[branch] startup match current=" + current
                            + " target=" + target + " no sheet", false, false);
                        QuantaClient.pluginCall("initEngineState");
                        QuantaClient.pluginCall("setupEngine");
                        branchLog("[branch] startup setup resumed", false, false);
                        return;
                    }
                    if (current == 0 && target == 2 && QuantaServerConfig.isDev()
                            && !QuantaServerConfig.updateBranchExplicit()) {
                        QuantaServerConfig.setUpdateBranch(target);
                        branchLog("[branch] startup dev auto-adopted target=2",
                            false, false);
                        QuantaClient.pluginCall("initEngineState");
                        QuantaClient.pluginCall("setupEngine");
                        branchLog("[branch] startup setup resumed", false, false);
                        return;
                    }
                    Runnable switchAction = new Runnable() {
                        public void run() {
                            branchLog("[branch] startup switch tapped current=" + current
                                + " target=" + target, false, false);
                            try {
                                QuantaServerConfig.setUpdateBranch(target);
                                branchLog("[branch] startup branch saved target=" + target,
                                    false, false);
                                QuantaClient.pluginCall("initEngineState");
                                QuantaClient.pluginCall("setupEngine");
                                branchLog("[branch] startup setup resumed", false, false);
                            } catch (Throwable t) {
                                branchLog("[branch] startup switch failed: " + t, true, false);
                            }
                        }
                    };
                    Runnable cancelAction = new Runnable() {
                        public void run() {
                            branchLog("[branch] startup cancel current=" + current
                                + " target=" + target + " inactive", false, false);
                        }
                    };
                    showBranchSheet(current, target, QuantaClient.version, QuantaClient.build,
                        switchAction, cancelAction, false, iconJson);
                }
            });
            thread.setDaemon(true);
            thread.start();
        }
    }

    public static class Download {
        public static void init(String clientJson) {
        }

        private static Object call(Object target, String name, Class<?>[] sig,
                                   Object... args) throws Exception {
            Class<?> type = target instanceof Class ? (Class<?>) target : target.getClass();
            Method method = type.getMethod(name, sig);
            return method.invoke(target instanceof Class ? null : target, args);
        }

        private static void report(int target, long done, long total) {
            if (target == 0 || total <= 0) {
                return;
            }
            long capped = Math.min(done, total);
            try {
                if (target == 1) {
                    QuantaUpdater.downloadProgress(capped, total);
                } else {
                    QuantaClient.python("nativeDownloadProgress", capped, total);
                }
            } catch (Throwable ignored) {
            }
        }

        private static void cancelLoad(Object loader, Class<?> documentClass,
                Object document, String reason) {
            if (loader == null || document == null) return;
            try {
                call(loader, "cancelLoadFile",
                    new Class<?>[]{documentClass}, document);
                QuantaClient.i("[tgdownload] cancelLoadFile ok reason=" + reason);
                return;
            } catch (Throwable first) {
                try {
                    call(loader, "cancelLoadFile",
                        new Class<?>[]{documentClass, boolean.class},
                        document, Boolean.FALSE);
                    QuantaClient.i("[tgdownload] cancelLoadFile ok reason=" + reason);
                    return;
                } catch (Throwable second) {
                    QuantaClient.e("[tgdownload] cancelLoadFile unavailable reason="
                        + reason + ": " + second);
                }
            }
        }

        private static void removeObserver(Object controller, Object observer,
                String reason) {
            if (controller == null || observer == null) return;
            final Object downloadController = controller;
            final Object downloadObserver = observer;
            QuantaClient.postTeardown(new Runnable() {
                @Override
                public void run() {
                    try {
                        Class<?> listenerClass = Class.forName(
                            "org.telegram.messenger.DownloadController$FileDownloadProgressListener");
                        call(downloadController, "removeLoadingFileObserver",
                            new Class<?>[]{listenerClass}, downloadObserver);
                        QuantaClient.i("[tgdownload] observer removed reason=" + reason);
                    } catch (Throwable t) {
                        QuantaClient.e("[tgdownload] observer removal failed reason="
                            + reason + ": " + t);
                    }
                }
            });
        }

        public static String download(final Object document, String destPath,
                                      long timeoutSec, final String parent,
                                      final int progressTarget) {
            Object controller = null;
            Object observer = null;
            final int generation = QuantaClient.lifecycleGeneration();
            final Object[] loaderBox = new Object[1];
            final Class<?>[] documentClassBox = new Class<?>[1];
            final AtomicBoolean observerAdded = new AtomicBoolean(false);
            final AtomicBoolean loadStarted = new AtomicBoolean(false);
            final AtomicBoolean abandoned = new AtomicBoolean(false);
            if (Looper.myLooper() == Looper.getMainLooper()) {
                com.quanta.core.QuantaLog.e("QuantaDownload",
                    "[tgdownload] download called on main thread");
                return null;
            }
            try {
                Class<?> userConfig = Class.forName("org.telegram.messenger.UserConfig");
                int account = userConfig.getField("selectedAccount").getInt(null);
                Class<?> fileLoaderClass = Class.forName("org.telegram.messenger.FileLoader");
                final Object loader = call(fileLoaderClass, "getInstance",
                    new Class<?>[]{int.class}, account);
                loaderBox[0] = loader;
                Class<?> documentClass = Class.forName("org.telegram.tgnet.TLRPC$Document");
                documentClassBox[0] = documentClass;
                long total = 0;
                try {
                    Object size = documentClass.getField("size").get(document);
                    if (size instanceof Number) {
                        total = ((Number) size).longValue();
                    }
                } catch (Throwable ignored) {
                }
                final long expected = total > 0 ? total : 1;
                File path = completePath(loader, document, expected);
                if (path != null && path.exists() && path.length() >= expected) {
                    report(progressTarget, path.length(), total);
                } else {
                    Class<?> tlObject = Class.forName("org.telegram.tgnet.TLObject");
                    String fileName = String.valueOf(call(fileLoaderClass,
                        "getAttachFileName", new Class<?>[]{tlObject}, document));
                    Class<?> controllerClass = Class.forName(
                        "org.telegram.messenger.DownloadController");
                    controller = call(controllerClass, "getInstance",
                        new Class<?>[]{int.class}, account);
                    final int tag = ((Number) call(controller, "generateObserverTag",
                        new Class<?>[0])).intValue();
                    final CountDownLatch done = new CountDownLatch(1);
                    final AtomicBoolean success = new AtomicBoolean(false);
                    final AtomicBoolean canceled = new AtomicBoolean(false);
                    final long totalSize = total;
                    Class<?> listenerClass = Class.forName(
                        "org.telegram.messenger.DownloadController$FileDownloadProgressListener");
                    observer = Proxy.newProxyInstance(listenerClass.getClassLoader(),
                        new Class<?>[]{listenerClass}, new InvocationHandler() {
                            @Override
                            public Object invoke(Object proxy, Method method, Object[] args) {
                                String name = method.getName();
                                if ("getObserverTag".equals(name)) {
                                    return Integer.valueOf(tag);
                                }
                                if ("hashCode".equals(name)) {
                                    return Integer.valueOf(tag);
                                }
                                if ("equals".equals(name)) {
                                    return Boolean.valueOf(args != null && args.length > 0
                                        && proxy == args[0]);
                                }
                                if ("toString".equals(name)) {
                                    return "QuantaDownloadObserver(" + tag + ")";
                                }
                                if (!QuantaClient.lifecycleCurrent(generation)) {
                                    return com.quanta.core.QuantaClient.proxyDefault(method);
                                }
                                if ("onProgressDownload".equals(name) && args != null
                                        && args.length >= 3) {
                                    long loaded = args[1] instanceof Number
                                        ? ((Number) args[1]).longValue() : 0;
                                    long all = args[2] instanceof Number
                                        ? ((Number) args[2]).longValue() : totalSize;
                                    report(progressTarget, loaded, all > 0 ? all : totalSize);
                                } else if ("onSuccessDownload".equals(name)) {
                                    success.set(true);
                                    done.countDown();
                                } else if ("onFailedDownload".equals(name)) {
                                    canceled.set(args != null && args.length > 1
                                        && Boolean.TRUE.equals(args[1]));
                                    done.countDown();
                                }
                                return com.quanta.core.QuantaClient.proxyDefault(method);
                            }
                        });
                    final Object downloadController = controller;
                    final Object downloadObserver = observer;
                    final String downloadFileName = fileName;
                    final Class<?> downloadListener = listenerClass;
                    final CountDownLatch started = new CountDownLatch(1);
                    final AtomicBoolean startOk = new AtomicBoolean(false);
                    boolean posted = QuantaClient.post(new Runnable() {
                        @Override
                        public void run() {
                            try {
                                if (abandoned.get()
                                        || !QuantaClient.lifecycleCurrent(generation)) {
                                    QuantaClient.i("[tgdownload] start stale skipped");
                                    return;
                                }
                                call(downloadController, "addLoadingFileObserver",
                                    new Class<?>[]{String.class, downloadListener},
                                    downloadFileName, downloadObserver);
                                observerAdded.set(true);
                                call(loader, "loadFile",
                                    new Class<?>[]{documentClass, Object.class,
                                        int.class, int.class},
                                    document, parent, 3, 1);
                                loadStarted.set(true);
                                startOk.set(true);
                                if (abandoned.get()
                                        || !QuantaClient.lifecycleCurrent(generation)) {
                                    cancelLoad(loader, documentClass, document,
                                        "start-abandoned");
                                    removeObserver(downloadController,
                                        downloadObserver, "start-abandoned");
                                }
                            } catch (Throwable t) {
                                com.quanta.core.QuantaLog.e("QuantaDownload",
                                    "[tgdownload] loadFile failed: " + t, t);
                            } finally {
                                started.countDown();
                            }
                        }
                    });
                    if (!posted) {
                        abandoned.set(true);
                        QuantaClient.e("[tgdownload] start post rejected closed/stale");
                        return null;
                    }
                    if (!started.await(5, TimeUnit.SECONDS)) {
                        abandoned.set(true);
                        QuantaClient.e("[tgdownload] start timeout, cancelling");
                        if (loadStarted.get()) {
                            cancelLoad(loader, documentClass, document,
                                "start-timeout");
                        }
                    }
                    if (!startOk.get() || abandoned.get()
                            || !QuantaClient.lifecycleCurrent(generation)) {
                        com.quanta.core.QuantaLog.e("QuantaDownload",
                            "[tgdownload] failed to start download");
                        return null;
                    }
                    boolean finished;
                    try {
                        finished = done.await(Math.max(1, timeoutSec),
                            TimeUnit.SECONDS);
                    } catch (InterruptedException interrupted) {
                        abandoned.set(true);
                        cancelLoad(loader, documentClass, document, "interrupted");
                        Thread.currentThread().interrupt();
                        QuantaClient.e("[tgdownload] download interrupted, cancelled");
                        return null;
                    }
                    if (!finished) {
                        abandoned.set(true);
                        cancelLoad(loader, documentClass, document, "timeout");
                        com.quanta.core.QuantaLog.e("QuantaDownload",
                            "[tgdownload] download timeout, cancelled");
                        return null;
                    }
                    if (!QuantaClient.lifecycleCurrent(generation)) {
                        QuantaClient.i("[tgdownload] result stale skipped");
                        return null;
                    }
                    if (!success.get()) {
                        com.quanta.core.QuantaLog.e("QuantaDownload",
                            canceled.get() ? "[tgdownload] download canceled"
                                : "[tgdownload] download failed");
                        return null;
                    }
                    path = completePath(loader, document, expected);
                    if (path != null) {
                        report(progressTarget, path.length(), total);
                    }
                }
                if (path == null) {
                    com.quanta.core.QuantaLog.e("QuantaDownload",
                        "[tgdownload] resolve download path failed: null");
                    return null;
                }
                File dest = new File(destPath);
                File dir = dest.getParentFile();
                if (dir != null && !dir.exists()) {
                    dir.mkdirs();
                }
                if (!QuantaClient.lifecycleCurrent(generation)) {
                    QuantaClient.i("[tgdownload] copy stale skipped");
                    return null;
                }
                copy(path, dest);
                long got = dest.length();
                if ((total > 0 && got != expected) || (total <= 0 && got <= 0)) {
                    com.quanta.core.QuantaLog.e("QuantaDownload",
                        "[tgdownload] size mismatch: got " + got
                            + ", expected " + expected);
                    dest.delete();
                    return null;
                }
                return destPath;
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaDownload",
                    "[tgdownload] copy failed: " + t, t);
                return null;
            } finally {
                if (abandoned.get() && loadStarted.get()) {
                    cancelLoad(loaderBox[0], documentClassBox[0], document,
                        "finally-abandoned");
                }
                if (controller != null && observer != null && observerAdded.get()) {
                    removeObserver(controller, observer, "finally");
                }
            }
        }

        private static File completePath(Object loader, Object document, long expected) {
            File cache = path(loader, document, true);
            if (cache != null && cache.exists() && cache.length() >= expected) {
                return cache;
            }
            File stored = path(loader, document, false);
            if (stored != null && stored.exists() && stored.length() >= expected) {
                return stored;
            }
            return cache != null ? cache : stored;
        }

        private static File path(Object loader, Object document, boolean forceCache) {
            try {
                Class<?> tlObject = Class.forName("org.telegram.tgnet.TLObject");
                Object value = call(loader, "getPathToAttach",
                    new Class<?>[]{tlObject, boolean.class}, document, forceCache);
                return value instanceof File ? (File) value : null;
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaDownload",
                    "[tgdownload] resolve download path failed: " + t, t);
                return null;
            }
        }

        private static void copy(File from, File to) throws Exception {
            try (FileInputStream input = new FileInputStream(from);
                 FileOutputStream output = new FileOutputStream(to)) {
                byte[] buffer = new byte[65536];
                int read;
                while ((read = input.read(buffer)) >= 0) {
                    output.write(buffer, 0, read);
                }
            }
        }
    }
}
