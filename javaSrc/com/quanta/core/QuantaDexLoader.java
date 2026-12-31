package com.quanta.core;

import android.content.Context;
import android.util.Base64;

import dalvik.system.DexClassLoader;
import dalvik.system.InMemoryDexClassLoader;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.math.BigInteger;
import java.net.HttpURLConnection;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.Provider;
import java.security.PublicKey;
import java.security.Security;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.GZIPInputStream;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletionService;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

public class QuantaDexLoader {

    static String filesDir = "";
    static String dex = "";
    static String language = "en";
    static boolean languageObserverRegistered = false;
    static boolean languageObserverPending = false;
    static boolean languageObserverWanted = false;
    static int languageObserverGeneration = 0;
    static final Object languageObserverLock = new Object();
    static Object languageObserver = null;
    static String lastClientLang = null;
    static String currentDex = null;
    static ClassLoader assetLoaderCache = null;
    static Class stringsClass = null;
    static Method stringsGetMethod = null;
    static Method stringsGetByKeyMethod = null;
    static final Map<String, ClassLoader> loaderCache = new HashMap<String, ClassLoader>();
    static final Map<String, Class> classCache = new HashMap<String, Class>();
    static ClassLoader unionLoader = null;
    static volatile int dexGeneration = 0;
    static final Map<ClassLoader, ByteBuffer> liveBuffers =
        Collections.synchronizedMap(new WeakHashMap<ClassLoader, ByteBuffer>());
    static final Map<String, String> readyDexShas =
        new ConcurrentHashMap<String, String>();
    static volatile String readyFingerprint = null;
    static volatile String readyBuild = null;
    static volatile boolean readyResult = false;
    static volatile String readyManifestStamp = null;
    static final String K2 =
        "inpUM1sXOzfKG6o3G0fbdoNXBt27ySBBvre9OTNRwnw=";
    static volatile long lastManifestMs = 0L;
    static volatile String lastManifestBranch = "";
    static JSONObject cachedManifest = null;
    static String cachedManifestKey = "";
    static long cachedManifestAt = 0L;
    private static final Map<String, byte[]> dexBytesCache =
        new ConcurrentHashMap<String, byte[]>();
    static final Map<String, long[]> hookFireCounters =
        new ConcurrentHashMap<String, long[]>();

    public static long[] hookFireCounter(String name) {
        long[] count = hookFireCounters.get(name);
        if (count == null) {
            long[] fresh = new long[1];
            count = hookFireCounters.putIfAbsent(name, fresh);
            if (count == null) {
                count = fresh;
            }
        }
        return count;
    }

    public static Map<String, Long> hookFireCounts() {
        Map<String, Long> out = new HashMap<String, Long>();
        for (Map.Entry<String, long[]> entry : hookFireCounters.entrySet()) {
            out.put(entry.getKey(), Long.valueOf(entry.getValue()[0]));
        }
        return out;
    }
    public static final AtomicLong httpBytes = new AtomicLong();

    public static long httpBytesValue() {
        return httpBytes.get();
    }

    public static volatile int httpLastStatus = 0;


    public static void httpResetBytes() {
        httpBytes.set(0L);
        httpLastStatus = 0;
    }

    private static String safeUrl(String url) {
        if (url == null) {
            return "";
        }
        int query = url.indexOf('?');
        return query < 0 ? url : url.substring(0, query);
    }

    public static String httpDownload(String url, String path, long maxBytes) {
        long count = 0L;
        InputStream input = null;
        try {
            HttpURLConnection connection = QuantaClient.open(url);
            connection.setConnectTimeout(30000);
            connection.setReadTimeout(60000);
            connection.setRequestProperty("User-Agent", "Quanta");
            githubAuth(connection, url);
            int status = connection.getResponseCode();
            httpLastStatus = status;
            if (status < 200 || status >= 300) {
                return "HTTP " + status;
            }
            input = connection.getInputStream();
            FileOutputStream output = new FileOutputStream(new File(path));
            byte[] chunk = new byte[65536];
            int read;
            while ((read = input.read(chunk)) > 0) {
                count += read;
                httpBytes.addAndGet(read);
                if (maxBytes > 0 && count > maxBytes) {
                    output.close();
                    input.close();
                    return "too large";
                }
                output.write(chunk, 0, read);
            }
            output.close();
            input.close();
            return "";
        } catch (Throwable t) {
            if (input != null) {
                try { input.close(); } catch (Throwable ignored) {}
            }
            httpBytes.addAndGet(-count);
            if (t instanceof java.io.IOException) {
                com.quanta.core.QuantaLog.w("QuantaDexLoader",
                    "httpDownload network failed: " + safeUrl(url) + ": " + t);
            } else {
                com.quanta.core.QuantaLog.e("QuantaDexLoader",
                    "httpDownload failed: " + safeUrl(url), t);
            }
            return String.valueOf(t);
        }
    }

    public static String networkState() {
        return QuantaClient.networkState();
    }

    public static String httpGetText(String url) {
        httpLastStatus = 0;
        try {
            HttpURLConnection connection = QuantaClient.open(url);
            connection.setConnectTimeout(30000);
            connection.setReadTimeout(30000);
            connection.setRequestProperty("User-Agent", "Quanta");
            githubAuth(connection, url);
            int status = connection.getResponseCode();
            httpLastStatus = status;
            if (status < 200 || status >= 300) {
                if (status == 404) {
                    com.quanta.core.QuantaLog.i(
                        "QuantaDexLoader", "httpGetText HTTP 404: " + safeUrl(url));
                } else {
                    com.quanta.core.QuantaLog.w(
                        "QuantaDexLoader", "httpGetText HTTP " + status + ": " + safeUrl(url));
                }
                return "";
            }
            byte[] raw = QuantaClient.readAll(connection.getInputStream(), 32768, 1048576);
            return raw == null ? "" : new String(raw, "UTF-8");
        } catch (Throwable t) {
            if (t instanceof java.io.IOException) {
                com.quanta.core.QuantaLog.w("QuantaDexLoader",
                    "httpGetText network failed: " + safeUrl(url) + ": " + t);
            } else {
                com.quanta.core.QuantaLog.e("QuantaDexLoader",
                    "httpGetText failed: " + safeUrl(url), t);
            }
            return "";
        }
    }

    static volatile String dexReason = null;
    private static volatile boolean dexDownloadCancelled;

    public static void cancelDexDownload() {
        dexDownloadCancelled = true;
        QuantaClient.i("[dexstore] download cancel requested");
    }

    public static void resetDexDownloadCancel() {
        dexDownloadCancelled = false;
    }

    public static boolean dexDownloadCancelled() {
        return dexDownloadCancelled;
    }
    static volatile boolean decryptableCache = false;

    public static String dexFailReason() {
        return dexReason == null || dexReason.length() == 0
            ? QuantaClient.string("dex_download_failed", "Download failed") : dexReason;
    }



    public static boolean cachedDecryptable() {
        if (decryptableCache) {
            return true;
        }
        boolean result = dexDecryptable();
        decryptableCache = result;
        return result;
    }

    static void qdexLog(String msg, boolean error) {
        try {
            QuantaClient.python("nativeQdexLog", msg, Boolean.valueOf(error));
        } catch (Throwable ignored) {
            if (error) {
                QuantaClient.e(msg);
            } else {
                QuantaClient.i(msg);
            }
        }
    }

    public static String connectionReason(String title) {
        try {
            if (networkState().contains("MTPROTO")) {
                return title + "\nMTProto proxy can't be used for downloads. Use a SOCKS5 proxy or VPN.";
            }
        } catch (Throwable ignored) {
        }
        return title;
    }

    public static String branchName() {
        int branch;
        try {
            branch = QuantaServerConfig.updateBranch();
        } catch (Throwable ignored) {
            branch = 0;
        }
        if (branch == 2) {
            try {
                if (!QuantaServerConfig.isDev()) {
                    branch = 0;
                }
            } catch (Throwable ignored) {
                branch = 0;
            }
        }
        return branch == 1 ? "beta" : branch == 2 ? "dev" : "stable";
    }

    static void githubAuth(HttpURLConnection connection, String url) {
        if (url != null && url.startsWith("https://api.github.com/")) {
            String token = QuantaServerConfig.dexMirrorKey();
            if (token != null && token.length() > 0) {
                connection.setRequestProperty("Authorization", "Bearer " + token);
            }
            connection.setRequestProperty("Accept", "application/vnd.github.raw+json");
            connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");
        }
    }

    static String githubRef(String branch) {
        return "dev".equals(branch) ? "canary" : branch;
    }

    static String githubDexUrl(String branch, String key) {
        return "https://api.github.com/repos/luvztroy/QuantaDex/contents/dex/"
            + key + "?ref=" + githubRef(branch);
    }

    static String dexFileUrl(String key) {
        int slash = key == null ? -1 : key.indexOf('/');
        String branch = slash > 0 ? key.substring(0, slash) : branchName();
        return githubDexUrl(branch, key);
    }

    static String fetchManifest(String branch, String dexBuild) {
        String base = branch + "/" + dexBuild + "/manifest.json";
        String raw = httpGetText(githubDexUrl(branch, base));
        if (raw == null || raw.length() == 0) {
            String message = "[dexstore] no GitHub manifest for " + branch + "/" + dexBuild
                + " ref=" + githubRef(branch) + " status=" + httpLastStatus;
            if (httpLastStatus == 404) {
                QuantaClient.i(message);
            } else {
                QuantaClient.w(message);
            }
            dexReason = httpLastStatus == 404 ? QuantaClient.string("dex_no_update_found", "No update found")
                : httpLastStatus == 401 || httpLastStatus == 403
                ? QuantaClient.string("dex_update_not_available", "Update not available") : connectionReason(QuantaClient.string("dex_no_connection", "No connection"));
            return null;
        }
        String sig = httpGetText(githubDexUrl(branch, base + ".sig"));
        if (sig == null || sig.trim().length() == 0) {
            QuantaClient.w("[dexstore] GitHub manifest signature unavailable "
                + branch + "/" + dexBuild + " status=" + httpLastStatus);
            dexReason = connectionReason(QuantaClient.string("dex_no_connection", "No connection"));
            return null;
        }
        boolean ok = false;
        try {
            ok = sig != null && verifyEd25519(raw.getBytes("UTF-8"),
                Base64.decode(sig.trim(), Base64.DEFAULT));
        } catch (Throwable ignored) {
        }
        if (!ok) {
            QuantaClient.e("[dexstore] GitHub manifest signature failed "
                + branch + "/" + dexBuild);
            dexReason = QuantaClient.string("dex_download_damaged", "Download damaged");
            return null;
        }
        QuantaClient.i("[dexstore] manifest source=github verified " + branch
            + "/" + dexBuild + " ref=" + githubRef(branch));
        return raw;
    }

    public static String downloadLocalesGithub(String tmpPath, long cachedVersion) {
        String base = "https://api.github.com/repos/luvztroy/QuantaDex"
            + "/contents/locales/";
        QuantaClient.i("[locales] github check start source=github ref=locales cached="
            + cachedVersion);
        try {
            String raw = httpGetText(base + "locales.json?ref=locales");
            if (raw == null || raw.length() == 0) {
                QuantaClient.w("[locales] github manifest unavailable source=github"
                    + " ref=locales status=" + httpLastStatus + ", keeping cache");
                return "";
            }
            String sig = httpGetText(base + "locales.json.sig?ref=locales");
            if (sig == null || sig.trim().length() == 0) {
                QuantaClient.w("[locales] github signature unavailable source=github"
                    + " ref=locales status=" + httpLastStatus + ", keeping cache");
                return "";
            }
            boolean ok = false;
            try {
                ok = verifyEd25519(raw.getBytes("UTF-8"),
                    Base64.decode(sig.trim(), Base64.DEFAULT));
            } catch (Throwable ignored) {
            }
            if (!ok) {
                QuantaClient.e("[locales] github signature failed source=github"
                    + " ref=locales");
                return "";
            }
            JSONObject manifest = new JSONObject(raw);
            long version = manifest.optLong("version", 0L);
            long size = manifest.optLong("size", 0L);
            String sha = manifest.optString("sha256", "");
            if (version <= 0 || size <= 0 || size > 8388608L
                    || !"locales.dex".equals(manifest.optString("file", ""))
                    || sha.length() != 64) {
                QuantaClient.e("[locales] github manifest invalid source=github"
                    + " ref=locales version=" + version);
                return "";
            }
            if (version <= cachedVersion) {
                QuantaClient.i("[locales] github current source=github ref=locales"
                    + " version=" + version);
                return "current";
            }
            String error = httpDownload(base + "locales.dex?ref=locales",
                tmpPath, size);
            File tmp = new File(tmpPath);
            if (error == null || error.length() > 0 || !tmp.isFile()
                    || tmp.length() != size || !sha.equals(sha256Hex(tmp))) {
                QuantaClient.e("[locales] github download failed source=github"
                    + " ref=locales version=" + version + " error=" + error);
                return "";
            }
            QuantaClient.i("[locales] github downloaded source=github ref=locales"
                + " version=" + version + " size=" + size);
            return String.valueOf(version);
        } catch (Throwable t) {
            QuantaClient.e("[locales] github check failed source=github"
                + " ref=locales: " + t);
            return "";
        }
    }

    private static volatile boolean changelogFetching = false;
    private static volatile String changelogCache = null;

    private static File changelogFile() {
        String base = QuantaClient.filesDir;
        if (base == null || base.length() == 0) {
            base = filesDir;
        }
        return base == null || base.length() == 0 ? null
            : new File(new File(base, "quanta"), "changelog.txt");
    }

    public static String changelogCached() {
        if (changelogCache != null) {
            return changelogCache;
        }
        try {
            File file = changelogFile();
            if (file != null && file.isFile() && file.length() > 0
                    && file.length() <= 1048576L) {
                changelogCache = new String(Files.readAllBytes(file.toPath()),
                    "UTF-8");
                return changelogCache;
            }
        } catch (Throwable t) {
            QuantaClient.w("[changelog] cache read failed: " + t);
        }
        return "";
    }

    public static boolean changelogFetching() {
        return changelogFetching;
    }

    public static void changelogRefresh(final boolean force,
            final Runnable done) {
        String build = QuantaClient.build == null ? "" : QuantaClient.build;
        String fetchedFor = com.quanta.core.QuantaConfig.getString(
            "changelog_for_build", "");
        if (!force && build.length() > 0 && build.equals(fetchedFor)
                && changelogCached().length() > 0) {
            QuantaClient.i("[changelog] fetch skipped, current build=" + build);
            if (done != null) {
                QuantaClient.post(done);
            }
            return;
        }
        if (changelogFetching) {
            QuantaClient.i("[changelog] fetch duplicate ignored build=" + build);
            if (done != null) {
                QuantaClient.post(done);
            }
            return;
        }
        changelogFetching = true;
        QuantaClient.i("[changelog] fetch start build=" + build
            + " fetchedFor=" + fetchedFor + " force=" + force);
        QuantaClient.newThread(new Runnable() {
            @Override
            public void run() {
                try {
                    String text = httpGetText(
                        "https://api.github.com/repos/luvztroy/QuantaDex"
                        + "/contents/changelog?ref=changelog");
                    if (text == null || text.trim().length() == 0
                            || !text.trim().startsWith("Build ")) {
                        QuantaClient.w("[changelog] fetch failed status="
                            + httpLastStatus
                            + ", will retry next startup");
                        return;
                    }
                    File file = changelogFile();
                    if (file == null) {
                        QuantaClient.w("[changelog] fetch failed, no files dir"
                            + ", will retry next startup");
                        return;
                    }
                    file.getParentFile().mkdirs();
                    File tmp = new File(file.getParentFile(),
                        "changelog.txt.tmp");
                    Files.write(tmp.toPath(), text.getBytes("UTF-8"));
                    Files.move(tmp.toPath(), file.toPath(),
                        StandardCopyOption.REPLACE_EXISTING);
                    changelogCache = text;
                    com.quanta.core.QuantaConfig.setString(
                        "changelog_for_build", QuantaClient.build);
                    QuantaClient.i("[changelog] fetch ok build="
                        + QuantaClient.build + " chars=" + text.length());
                } catch (Throwable t) {
                    QuantaClient.w("[changelog] fetch failed: " + t
                        + ", will retry next startup");
                } finally {
                    changelogFetching = false;
                    if (done != null) {
                        QuantaClient.post(done);
                    }
                }
            }
        }, "quanta-changelog").start();
    }

    static boolean entryTruthy(JSONObject entry, String key) {
        Object value = entry == null ? null : entry.opt(key);
        if (value == null || value == JSONObject.NULL) {
            return false;
        }
        if (value instanceof Number) {
            return ((Number) value).doubleValue() != 0;
        }
        if (value instanceof Boolean) {
            return ((Boolean) value).booleanValue();
        }
        return String.valueOf(value).length() > 0;
    }

    static synchronized JSONObject fetchRemoteManifestObj(boolean consume) {
        long manifestStartMs = System.currentTimeMillis();
        String branch = branchName();
        String cacheKey = branch + "/" + dex;
        if (cachedManifest != null && cacheKey.equals(cachedManifestKey)
                && branch.equals(cachedManifest.opt("branch"))
                && (!"dev".equals(branch) || QuantaServerConfig.isDev())
                && manifestStartMs - cachedManifestAt < 120000L) {
            JSONObject manifest = cachedManifest;
            if (consume) cachedManifest = null;
            lastManifestBranch = manifest.optString("branch", branch);
            lastManifestMs = 0L;
            QuantaClient.i("[dexstore] manifest cache hit branch=" + branch
                + " dex=" + dex + " ageMs="
                + (manifestStartMs - cachedManifestAt));
            return manifest;
        }
        lastManifestBranch = branch;
        if ("dev".equals(branch) && !QuantaServerConfig.isDev()) {
            qdexLog("[dexstore] dex " + dex
                + " dev branch rejected reason=non-dev identity", false);
            dexReason = QuantaClient.string("dex_update_not_available",
                "Update not available");
            return null;
        }
        String raw = fetchManifest(branch, dex);
        if ((raw == null || raw.length() == 0) && httpLastStatus == 404) {
            qdexLog("[dexstore] dex " + dex + " not on " + branch
                + ", own-branch only, no cross-branch fallback"
                + " targetedExact=" + dex.equals(String.valueOf(
                    QuantaServerConfig.pendingTargetedMeta("dex"))), false);
            dexReason = QuantaClient.string("dex_no_update_found",
                "No update found");
            return null;
        }
        if (raw == null || raw.length() == 0) {
            lastManifestMs = System.currentTimeMillis() - manifestStartMs;
            String timing = "[dexstore] manifest timing branch=" + branch
                + " dex=" + dex + " ms=" + lastManifestMs + " ok=false"
                + " status=" + httpLastStatus;
            if (httpLastStatus == 403) {
                QuantaClient.i(timing + " unverified");
            } else {
                QuantaClient.w(timing);
            }
            return null;
        }
        JSONObject manifest;
        try {
            manifest = new JSONObject(raw);
        } catch (Throwable ex) {
            QuantaClient.e("[dexstore] manifest parse failed: " + ex);
            dexReason = QuantaClient.string("dex_download_damaged", "Download damaged");
            return null;
        }
        if (!branch.equals(manifest.opt("branch"))) {
            QuantaClient.e("[dexstore] manifest branch mismatch");
            dexReason = QuantaClient.string("dex_download_damaged", "Download damaged");
            return null;
        }
        String[] groups = {"dexes", "assets", "locales"};
        for (String group : groups) {
            JSONObject entries = manifest.optJSONObject(group);
            if (entries == null) {
                if (manifest.has(group) && !manifest.isNull(group)) {
                    dexReason = QuantaClient.string("dex_download_damaged", "Download damaged");
                    return null;
                }
                continue;
            }
            Iterator<String> names = entries.keys();
            while (names.hasNext()) {
                String name = names.next();
                JSONObject entry = entries.optJSONObject(name);
                String key = entry == null ? null : entry.optString("key", null);
                JSONObject patch = entry == null ? null : entry.optJSONObject("patch");
                String patchKey = patch == null ? null : patch.optString("key", null);
                boolean patchBad = patch != null && (!"dexes".equals(group)
                        || patchKey == null
                        || !patchKey.startsWith(branch + "/files/")
                        || !patchKey.endsWith(".patch") || patchKey.contains("..")
                        || !entryTruthy(patch, "sha256")
                        || !entryTruthy(patch, "size")
                        || !entryTruthy(patch, "from_plain_sha256")
                        || !entryTruthy(patch, "from_size")
                        || !entryTruthy(patch, "plain_size")
                        || !"qdp1-gzip-aesgcm".equals(patch.optString("format", "")));
                if (name.length() == 0 || name.contains("/") || name.contains("\\")
                        || ".".equals(name) || "..".equals(name)
                        || key == null || !key.startsWith(branch + "/files/")
                        || key.contains("..")
                        || !entryTruthy(entry, "sha256")
                        || !entryTruthy(entry, "size") || patchBad) {
                    QuantaClient.e("[dexstore] bad manifest entry: " + group + "/" + name);
                    dexReason = QuantaClient.string("dex_download_damaged", "Download damaged");
                    return null;
                }
            }
        }
        lastManifestBranch = branch;
        lastManifestMs = System.currentTimeMillis() - manifestStartMs;
        QuantaClient.i("[dexstore] manifest timing branch=" + branch
            + " dex=" + dex + " ms=" + lastManifestMs + " ok=true");
        if (!consume) {
            cachedManifest = manifest;
            cachedManifestKey = cacheKey;
            cachedManifestAt = manifestStartMs;
        }
        return manifest;
    }


    static File assetDir() {
        if (filesDir == null || filesDir.length() == 0) {
            return null;
        }
        return new File(filesDir, "quanta/assets");
    }



    public static String localesDirPath() {
        File dir = localesDir();
        return dir == null ? null : dir.getPath();
    }

    static boolean verifyGroup(File dir, JSONObject entries) {
        if (entries == null) {
            return true;
        }
        Iterator<String> names = entries.keys();
        while (names.hasNext()) {
            String name = names.next();
            if (!verifyFile(dir, name, entries.optJSONObject(name))) {
                return false;
            }
        }
        return true;
    }

    public static int adoptIfMatchingState() {
        if (isReady(dex)) {
            cleanStaleDexFiles();
            return 1;
        }
        try {
            JSONObject manifest = fetchRemoteManifestObj(false);
            if (manifest == null || !dex.equals(manifest.opt("build"))) {
                return 0;
            }
            JSONObject dexes = manifest.optJSONObject("dexes");
            if (dexes == null || dexes.length() == 0) {
                return 0;
            }
            if (!verifyGroup(dexDir(), dexes)) {
                return 0;
            }
            if (!verifyGroup(assetDir(), manifest.optJSONObject("assets"))) {
                return 0;
            }
            JSONObject locales = manifest.optJSONObject("locales");
            if (locales != null) {
                Iterator<String> names = locales.keys();
                while (names.hasNext()) {
                    String name = names.next();
                    JSONObject entry = locales.optJSONObject(name);
                    if (entry == null || !entryTruthy(entry, "sha256")
                            || !entryTruthy(entry, "size")) {
                        continue;
                    }
                    if (!localesEntryOk(localesDir(), name, entry)) {
                        return 0;
                    }
                }
            }
            File dir = dexDir();
            if (dir == null) {
                return 0;
            }
            dir.mkdirs();
            writeManifest(manifest.toString());
            cleanStaleDexFiles();
            QuantaClient.i("[dexstore] dex adopted for build " + dex);
            notifyDexReady("adopt");
            return 2;
        } catch (Throwable ex) {
            QuantaClient.e("[dexstore] adopt failed: " + ex);
            return 0;
        }
    }

    static void mkdirsChecked(File dir) throws Exception {
        if (!dir.isDirectory()) {
            dir.mkdirs();
            if (!dir.isDirectory()) {
                throw new java.io.IOException("cannot create " + dir.getPath());
            }
        }
    }

    static void dexProgress(long doneBytes, long total, String name,
            int doneFiles, int count) {
        QuantaClient.python("nativeDexProgress", Long.valueOf(doneBytes),
            Long.valueOf(total), name, Integer.valueOf(doneFiles),
            Integer.valueOf(count));
    }

    static void recordLocalesVersion(long version) {
        if (version <= 0) {
            return;
        }
        File dir = localesDir();
        if (dir == null) {
            return;
        }
        try {
            mkdirsChecked(dir);
            File tmp = new File(dir, "locales.json.tmp");
            FileOutputStream out = new FileOutputStream(tmp);
            out.write(("{\"version\": " + version + "}").getBytes("UTF-8"));
            out.close();
            Files.move(tmp.toPath(), new File(dir, "locales.json").toPath(),
                StandardCopyOption.REPLACE_EXISTING);
        } catch (Throwable ex) {
            QuantaClient.e("[locales] bundled sidecar failed: " + ex);
        }
    }

    static String neededMode(JSONObject localEntries, String name,
            JSONObject entry, File dir) {
        JSONObject local = localEntries == null ? null
            : localEntries.optJSONObject(name);
        if (!new File(dir, name).isFile()) {
            return "repair";
        }
        if (local != null && entry.optString("sha256", "")
                .equals(local.optString("sha256", ""))) {
            return "repair";
        }
        if (local != null && !verifyFile(dir, name, local)) {
            return "repair";
        }
        return "full";
    }

    static int readVarint(byte[] data, int[] pos) throws Exception {
        long value = 0;
        int shift = 0;
        while (pos[0] < data.length && shift < 35) {
            int b = data[pos[0]++] & 0xff;
            value |= (long) (b & 0x7f) << shift;
            if ((b & 0x80) == 0) {
                if (value > Integer.MAX_VALUE) {
                    throw new java.io.IOException("patch varint too large");
                }
                return (int) value;
            }
            shift += 7;
        }
        throw new java.io.IOException("patch varint truncated");
    }

    static byte[] applyDexPatch(byte[] oldPlain, byte[] patchGzip,
            int plainSize) throws Exception {
        GZIPInputStream input = new GZIPInputStream(
            new java.io.ByteArrayInputStream(patchGzip));
        ByteArrayOutputStream patchOut = new ByteArrayOutputStream();
        byte[] chunk = new byte[65536];
        int read;
        long cap = (long) plainSize * 4L + 1024L;
        while ((read = input.read(chunk)) > 0) {
            patchOut.write(chunk, 0, read);
            if (patchOut.size() > cap) {
                input.close();
                throw new java.io.IOException("patch too large");
            }
        }
        input.close();
        byte[] patch = patchOut.toByteArray();
        if (patch.length < 5 || patch[0] != 'Q' || patch[1] != 'D'
                || patch[2] != 'P' || patch[3] != '1') {
            throw new java.io.IOException("patch magic bad");
        }
        int[] pos = new int[]{4};
        int newSize = readVarint(patch, pos);
        if (newSize != plainSize) {
            throw new java.io.IOException("patch size mismatch");
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream(plainSize);
        while (pos[0] < patch.length) {
            int op = patch[pos[0]++] & 0xff;
            if (op == 'C') {
                int offset = readVarint(patch, pos);
                int length = readVarint(patch, pos);
                if (offset < 0 || length < 0
                        || offset > oldPlain.length - length
                        || out.size() > plainSize - length) {
                    throw new java.io.IOException("patch copy out of range");
                }
                out.write(oldPlain, offset, length);
            } else if (op == 'I') {
                int length = readVarint(patch, pos);
                if (length < 0 || length > patch.length - pos[0]
                        || out.size() > plainSize - length) {
                    throw new java.io.IOException("patch insert out of range");
                }
                out.write(patch, pos[0], length);
                pos[0] += length;
            } else {
                throw new java.io.IOException("patch op bad");
            }
        }
        byte[] result = out.toByteArray();
        if (result.length != plainSize) {
            throw new java.io.IOException("patch result size bad");
        }
        return result;
    }

    static String[] downloadOneDexFile(String group, String name,
            JSONObject entry, File destDir, String initialMode, String token) {
        long startMs = System.currentTimeMillis();
        String mode = initialMode;
        String transfer = "full";
        long bytes = 0L;
        String error = "";
        String damaged = "";
        String tmpName = name + "." + token + ".tmp";
        String patchTmpName = name + "." + token + ".patch.tmp";
        File tmp = new File(destDir, tmpName);
        File patchTmp = new File(destDir, patchTmpName);
        JSONObject patch = "dex".equals(group)
            ? entry.optJSONObject("patch") : null;
        File baseFile = new File(destDir, name);
        if (patch != null && !baseFile.isFile()) {
            mode = "repair";
            QuantaClient.i("[dexstore] patch skipped " + name
                + " base missing, full repair");
            patch = null;
        }
        if (patch != null) {
            try {
                QuantaClient.i("[dexstore] patch start " + name
                    + " patchBytes=" + patch.optLong("size", 0)
                    + " fullBytes=" + entry.optLong("size", 0));
                byte[] oldStored = Files.readAllBytes(baseFile.toPath());
                byte[] oldPlain = decryptDexBytes(oldStored);
                if (oldPlain == null
                        || oldPlain.length != patch.optLong("from_size", -1)
                        || !sha256Hex(oldPlain).equals(
                            patch.optString("from_plain_sha256", ""))) {
                    throw new java.io.IOException("patch base mismatch");
                }
                if (encryptDexBytes(new byte[0]) == null) {
                    throw new java.io.IOException("patch encrypt unavailable");
                }
                String patchUrl = dexFileUrl(patch.optString("key", ""));
                String patchError = httpDownload(patchUrl, patchTmp.getPath(),
                    patch.optLong("size", 0));
                bytes += patch.optLong("size", 0);
                if (patchError != null && patchError.length() > 0) {
                    throw new java.io.IOException("patch download " + patchError);
                }
                if (!verifyFile(destDir, patchTmpName, patch)) {
                    throw new java.io.IOException("patch hash mismatch");
                }
                byte[] patchPlain = decryptDexBytes(
                    Files.readAllBytes(patchTmp.toPath()));
                if (patchPlain == null) {
                    throw new java.io.IOException("patch decrypt failed");
                }
                int plainSize = (int) patch.optLong("plain_size", -1);
                byte[] newPlain = applyDexPatch(oldPlain, patchPlain, plainSize);
                if (!sha256Hex(newPlain).equals(
                        entry.optString("plain_sha256", ""))) {
                    throw new java.io.IOException("patch result hash mismatch");
                }
                byte[] encrypted = encryptDexBytes(newPlain);
                if (encrypted == null) {
                    throw new java.io.IOException("patch encrypt failed");
                }
                FileOutputStream output = new FileOutputStream(tmp);
                output.write(encrypted);
                output.close();
                if (!verifyFile(destDir, tmpName, entry)) {
                    throw new java.io.IOException("patch encrypted hash mismatch");
                }
                transfer = "patch";
                if (!"repair".equals(mode)) {
                    mode = "patch";
                }
                QuantaClient.i("[dexstore] patch ok " + name
                    + " patchBytes=" + patch.optLong("size", 0)
                    + " savedBytes=" + (entry.optLong("size", 0)
                        - patch.optLong("size", 0))
                    + " ms=" + (System.currentTimeMillis() - startMs));
            } catch (Throwable t) {
                if (t instanceof java.nio.file.NoSuchFileException
                        || "patch base mismatch".equals(t.getMessage())) {
                    mode = "repair";
                    QuantaClient.i("[dexstore] patch skipped " + name
                        + " base missing/mismatch, full repair");
                } else {
                    QuantaClient.w("[dexstore] patch failed " + name + ": " + t
                        + ", downloading full file");
                }
                try { tmp.delete(); } catch (Throwable ignored) {}
                transfer = "full";
            } finally {
                try { patchTmp.delete(); } catch (Throwable ignored) {}
            }
        }
        if (!"patch".equals(transfer)) {
            for (int attempt = 1; attempt <= 2; attempt++) {
                String url = dexFileUrl(entry.optString("key", ""));
                QuantaClient.i("[dexstore] file download start " + name
                    + " source=github"
                    + " mode=" + mode + " attempt=" + attempt + "/2"
                    + " bytes=" + entry.optLong("size", 0));
                error = httpDownload(url, tmp.getPath(),
                    entry.optLong("size", 0));
                if (error == null) {
                    error = "";
                }
                bytes += error.length() == 0 ? entry.optLong("size", 0) : 0L;
                damaged = error.length() == 0
                    && !verifyFile(destDir, tmpName, entry)
                    ? "damaged" : "";
                if (error.length() == 0 && damaged.length() == 0) {
                    break;
                }
                String failMsg = "[dexstore] file download failed " + name
                    + " attempt=" + attempt + "/2 error=" + error
                    + " damaged=" + damaged.length();
                if (damaged.length() > 0) QuantaClient.e(failMsg);
                else QuantaClient.w(failMsg);
                try { tmp.delete(); } catch (Throwable ignored) {}
                if (attempt == 1) {
                    QuantaClient.i("[dexstore] repair retry only " + name);
                }
            }
        }
        long ms = System.currentTimeMillis() - startMs;
        boolean ok = error.length() == 0 && damaged.length() == 0;
        if (ok) {
            QuantaClient.i("[dexstore] file timing " + name + " mode=" + mode
                + " transfer=" + transfer + " bytes=" + bytes
                + " ms=" + ms + " ok=true");
        } else {
            String timingMsg = "[dexstore] file timing " + name + " mode=" + mode
                + " transfer=" + transfer + " bytes=" + bytes
                + " ms=" + ms + " ok=false error=" + error
                + " damaged=" + damaged.length();
            if (damaged.length() > 0) QuantaClient.e(timingMsg);
            else QuantaClient.w(timingMsg);
        }
        return new String[]{name, error, damaged, mode,
            String.valueOf(ms), String.valueOf(bytes), transfer,
            ok ? "true" : "false"};
    }

    static void reportDexTimingAsync(final String branch,
            final long totalMs, final JSONArray files) {
        QuantaClient.newThread(new Runnable() {
            @Override
            public void run() {
                QuantaServerConfig.reportDexTiming(branch, dex, totalMs,
                    lastManifestMs, files);
            }
        }).start();
    }

    static boolean downloadDelta(JSONObject manifest, JSONObject dexes, File dexDirFile) {
        long downloadStartMs = System.currentTimeMillis();
        decryptableCache = false;
        List<String[]> needed = new ArrayList<String[]>();
        List<JSONObject> neededEntries = new ArrayList<JSONObject>();
        List<File> neededDirs = new ArrayList<File>();
        List<String> neededModes = new ArrayList<String>();
        JSONObject localManifest = readManifest();
        JSONObject localDexes = localManifest == null ? null
            : localManifest.optJSONObject("dexes");
        JSONObject localAssets = localManifest == null ? null
            : localManifest.optJSONObject("assets");
        JSONObject localLocales = localManifest == null ? null
            : localManifest.optJSONObject("locales");
        Iterator<String> names = dexes.keys();
        while (names.hasNext()) {
            String name = names.next();
            JSONObject entry = dexes.optJSONObject(name);
            if (!verifyFile(dexDirFile, name, entry)) {
                needed.add(new String[]{"dex", name});
                neededEntries.add(entry);
                neededDirs.add(dexDirFile);
                neededModes.add(neededMode(localDexes, name, entry, dexDirFile));
            }
        }
        JSONObject assets = manifest.optJSONObject("assets");
        if (assets == null) {
            assets = new JSONObject();
        }
        File ad = assetDir();
        if (assets.length() > 0 && ad != null) {
            try {
                mkdirsChecked(ad);
            } catch (Throwable ex) {
                throw new RuntimeException(ex);
            }
            names = assets.keys();
            while (names.hasNext()) {
                String name = names.next();
                JSONObject entry = assets.optJSONObject(name);
                if (!verifyFile(ad, name, entry)) {
                    needed.add(new String[]{"asset", name});
                    neededEntries.add(entry);
                    neededDirs.add(ad);
                    neededModes.add(neededMode(localAssets, name, entry, ad));
                }
            }
        }
        JSONObject localesAll = manifest.optJSONObject("locales");
        JSONObject locales = new JSONObject();
        if (localesAll != null) {
            names = localesAll.keys();
            while (names.hasNext()) {
                String name = names.next();
                JSONObject entry = localesAll.optJSONObject(name);
                if (entry != null && entryTruthy(entry, "sha256")
                        && entryTruthy(entry, "size")) {
                    try {
                        locales.put(name, entry);
                    } catch (Throwable ignored) {
                    }
                }
            }
        }
        File ld = localesDir();
        if (locales.length() > 0 && ld != null) {
            try {
                mkdirsChecked(ld);
            } catch (Throwable ex) {
                throw new RuntimeException(ex);
            }
            names = locales.keys();
            while (names.hasNext()) {
                String name = names.next();
                JSONObject entry = locales.optJSONObject(name);
                if (!localesEntryOk(ld, name, entry)) {
                    needed.add(new String[]{"locales", name});
                    neededEntries.add(entry);
                    neededDirs.add(ld);
                    neededModes.add(neededMode(localLocales, name, entry, ld));
                }
            }
        }
        for (int idx = 0; idx < needed.size(); idx++) {
            JSONObject entry = neededEntries.get(idx);
            if (entry == null || entry.optString("key", "").length() == 0) {
                QuantaClient.e("[dexstore] manifest entry has no key: "
                    + needed.get(idx)[1]);
                dexReason = QuantaClient.string("dex_update_file_missing", "Update file missing");
                return false;
            }
        }
        long total = 0;
        for (JSONObject entry : neededEntries) {
            total += entry.optLong("size", 0);
        }
        int count = needed.size();
        int allCount = dexes.length() + assets.length() + locales.length();
        StringBuilder neededLog = new StringBuilder();
        for (int idx = 0; idx < count; idx++) {
            if (idx > 0) neededLog.append(",");
            neededLog.append(needed.get(idx)[1]).append(":")
                .append(neededModes.get(idx));
        }
        qdexLog("[dexstore] delta dex " + dex + ": " + count + "/" + allCount
            + " files, " + total + " full bytes; reused " + (allCount - count)
            + "; parallelLimit=4; needed=" + neededLog, false);
        final int lifecycleGen = QuantaClient.lifecycleGeneration();
        final String downloadToken = lifecycleGen + "-"
            + Long.toString(System.nanoTime(), 36);
        List<File> tmps = new ArrayList<File>();
        for (int idx = 0; idx < needed.size(); idx++) {
            tmps.add(new File(neededDirs.get(idx),
                needed.get(idx)[1] + "." + downloadToken + ".tmp"));
            tmps.add(new File(neededDirs.get(idx),
                needed.get(idx)[1] + "." + downloadToken + ".patch.tmp"));
        }
        dexProgress(0, total, count > 0 ? needed.get(0)[1] : "", 0, count);
        ExecutorService pool = null;
        JSONArray timingFiles = new JSONArray();
        boolean timingReported = false;
        try {
            try {
                httpResetBytes();
            } catch (Throwable ignored) {
            }
            pool = Executors.newFixedThreadPool(4);
            QuantaClient.trackExecutor(pool);
            CompletionService<String[]> completion =
                new ExecutorCompletionService<String[]>(pool);
            List<Future<String[]>> futures = new ArrayList<Future<String[]>>();
            for (int idx = 0; idx < needed.size(); idx++) {
                final String group = needed.get(idx)[0];
                final String name = needed.get(idx)[1];
                final JSONObject entry = neededEntries.get(idx);
                final File destDir = neededDirs.get(idx);
                final String mode = neededModes.get(idx);
                futures.add(QuantaClient.submit(completion, new Callable<String[]>() {
                    public String[] call() {
                        return downloadOneDexFile(group, name, entry,
                            destDir, mode, downloadToken);
                    }
                }));
            }
            int done = 0;
            List<String[]> results = new ArrayList<String[]>();
            while (done < count) {
                if (dexDownloadCancelled
                        || !QuantaClient.lifecycleCurrent(lifecycleGen)) {
                    for (Future<String[]> future : futures) {
                        future.cancel(true);
                    }
                    QuantaClient.i("[dexstore] download cancelled phase=delta"
                        + " lifecycle=" + QuantaClient.lifecycleCurrent(lifecycleGen));
                    return false;
                }
                Future<String[]> finished =
                    completion.poll(200, TimeUnit.MILLISECONDS);
                if (finished != null) {
                    done++;
                    results.add(finished.get());
                    while ((finished = completion.poll()) != null) {
                        done++;
                        results.add(finished.get());
                    }
                }
                String current = "";
                for (int idx = 0; idx < futures.size(); idx++) {
                    if (!futures.get(idx).isDone()) {
                        current = needed.get(idx)[1];
                        break;
                    }
                }
                if (current.length() == 0 && count > 0) {
                    current = needed.get(count - 1)[1];
                }
                dexProgress(Math.min(total, httpBytesValue()), total, current,
                    done, count);
            }
            long transferBytes = 0L;
            for (String[] result : results) {
                JSONObject timing = new JSONObject();
                timing.put("name", result[0]);
                timing.put("mode", result[3]);
                timing.put("ms", Long.parseLong(result[4]));
                timing.put("bytes", Long.parseLong(result[5]));
                timing.put("ok", Boolean.parseBoolean(result[7]));
                timingFiles.put(timing);
                transferBytes += Long.parseLong(result[5]);
            }
            for (String[] result : results) {
                if (result[1].length() > 0) {
                    QuantaClient.w("[dexstore] delta download failed: "
                        + result[0] + ": " + result[1]);
                    dexReason = connectionReason(QuantaClient.string("dex_download_failed", QuantaClient.string("dex_download_failed", "Download failed")));
                    return false;
                }
                if (result[2].length() > 0) {
                    QuantaClient.e("[dexstore] bad delta download: " + result[0]);
                    dexReason = QuantaClient.string("dex_download_damaged", "Download damaged");
                    return false;
                }
            }
            dexProgress(total, total, count > 0 ? needed.get(count - 1)[1] : "",
                count, count);
            if (!QuantaClient.lifecycleCurrent(lifecycleGen)) {
                QuantaClient.i("[dexstore] delta move stale skipped token="
                    + downloadToken);
                return false;
            }
            for (int idx = 0; idx < needed.size(); idx++) {
                Files.move(new File(neededDirs.get(idx),
                        needed.get(idx)[1] + "." + downloadToken + ".tmp").toPath(),
                    new File(neededDirs.get(idx), needed.get(idx)[1]).toPath(),
                    StandardCopyOption.REPLACE_EXISTING);
                if ("locales".equals(needed.get(idx)[0])) {
                    recordLocalesVersion(neededEntries.get(idx).optLong("version", 0));
                }
            }
            writeManifest(manifest.toString());
            cleanStaleDexFiles();
            long totalMs = System.currentTimeMillis() - downloadStartMs;
            QuantaClient.i("[dexstore] dex ready for build " + dex + " (delta "
                + count + " files, transferBytes=" + transferBytes
                + ", fullBytes=" + total + ", totalMs=" + totalMs
                + ", manifestMs=" + lastManifestMs + ", parallelLimit=4)");
            return true;
        } catch (Throwable ex) {
            QuantaClient.w("[dexstore] delta download failed: " + ex);
            dexReason = QuantaClient.string("dex_download_failed", "Download failed");
            return false;
        } finally {
            if (pool != null) {
                pool.shutdown();
                try {
                    if (!pool.awaitTermination(2, TimeUnit.SECONDS)) {
                        java.util.List<Runnable> queued = pool.shutdownNow();
                        QuantaClient.e("[dexstore] delta pool bounded stop queued="
                            + queued.size() + " token=" + downloadToken);
                        if (!pool.awaitTermination(5, TimeUnit.SECONDS)) {
                            QuantaClient.e("[dexstore] delta pool still active after bounded wait token="
                                + downloadToken);
                        }
                    }
                } catch (InterruptedException interrupted) {
                    pool.shutdownNow();
                    Thread.currentThread().interrupt();
                    QuantaClient.e("[dexstore] delta pool wait interrupted token="
                        + downloadToken);
                }
            }
            for (File tmp : tmps) {
                try {
                    tmp.delete();
                } catch (Throwable ignored) {
                }
            }
            if (!timingReported) {
                timingReported = true;
                reportDexTimingAsync(manifest.optString("branch",
                    lastManifestBranch),
                    System.currentTimeMillis() - downloadStartMs, timingFiles);
            }
        }
    }
    private static int dexTelemetry(int state, String reason) {
        QuantaServerConfig.Telemetry.event("dex_result",
            state == 0 ? "failed" : state == 2 ? "repair" : "ok",
            reason, state == 1 ? "cached" : state == 2 ? "repair"
                : state == 3 ? "download" : "ensure", 0);
        return state;
    }

    public static int ensureDownloadedState() {
        dexReason = null;
        if (isReady(dex)) {
            if (cachedDecryptable()) {
                cleanStaleDexFiles();
                notifyDexReady("cached");
                return dexTelemetry(1, "");
            }
            QuantaClient.e("[dexstore] dex files ready but not decryptable, retrying download");
            decryptableCache = false;
            if (cachedDecryptable()) {
                cleanStaleDexFiles();
                notifyDexReady("repair");
                return dexTelemetry(2, "not_decryptable");
            }
        }
        try {
            if (dexDownloadCancelled) {
                QuantaClient.i("[dexstore] download cancelled phase=manifest");
                return dexTelemetry(0, "cancelled");
            }
            JSONObject manifest = fetchRemoteManifestObj(true);
            if (manifest == null) {
                return dexTelemetry(0, "manifest_failed");
            }
            if (!dex.equals(manifest.opt("build"))) {
                QuantaClient.e("[dexstore] manifest build mismatch");
                dexReason = QuantaClient.string("dex_wrong_version", "Wrong update version");
                return dexTelemetry(0, "manifest_mismatch");
            }
            JSONObject dexes = manifest.optJSONObject("dexes");
            if (dexes == null || dexes.length() == 0) {
                QuantaClient.e("[dexstore] empty manifest");
                dexReason = QuantaClient.string("dex_no_files", "Update has no files");
                return dexTelemetry(0, "empty_manifest");
            }
            File dir = dexDir();
            if (dir == null) {
                dexReason = QuantaClient.string("dex_storage_unavailable", "Storage unavailable");
                return dexTelemetry(0, "storage_unavailable");
            }
            mkdirsChecked(dir);
            if (dexDownloadCancelled) {
                QuantaClient.i("[dexstore] download cancelled phase=pre-delta");
                return dexTelemetry(0, "cancelled");
            }
            if (!downloadDelta(manifest, dexes, dir)) {
                return dexTelemetry(0, "download_failed");
            }
            if (!cachedDecryptable()) {
                QuantaClient.e("[dexstore] downloaded dex not decryptable, retrying");
                decryptableCache = false;
                if (!cachedDecryptable()) {
                    QuantaClient.e("[dexstore] downloaded dex not decryptable");
                    dexReason = QuantaClient.string("dex_verify_failed", "Couldn't verify download");
                    return dexTelemetry(0, "not_decryptable");
                }
            }
            notifyDexReady("download");
            return dexTelemetry(3, "");
        } catch (Throwable ex) {
            QuantaClient.w("[dexstore] download failed: " + ex);
            dexReason = QuantaClient.string("dex_download_failed", "Download failed");
            return dexTelemetry(0, "exception");
        }
    }

    static String valueText(Object value) {
        if (value == null || value == JSONObject.NULL
                || Boolean.FALSE.equals(value)
                || (value instanceof Number && ((Number) value).doubleValue() == 0)
                || "".equals(value)) {
            return "unknown";
        }
        return String.valueOf(value);
    }

    static byte[] readZipCapped(ZipFile zip, ZipEntry entry, long cap,
            String tooLarge) throws Exception {
        InputStream input = zip.getInputStream(entry);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] chunk = new byte[65536];
        long total = 0;
        int read;
        while ((read = input.read(chunk)) > 0) {
            total += read;
            if (total > cap) {
                input.close();
                throw new java.io.IOException(tooLarge);
            }
            out.write(chunk, 0, read);
        }
        input.close();
        return out.toByteArray();
    }

    static String utf8Strict(byte[] data) throws Exception {
        return java.nio.charset.StandardCharsets.UTF_8.newDecoder()
            .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
            .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(data)).toString();
    }

    static Map<String, String> qdexEntries(ZipFile zip, String[] errorOut) {
        Map<String, String> entries = new HashMap<String, String>();
        java.util.Enumeration<? extends ZipEntry> zipEntries = zip.entries();
        while (zipEntries.hasMoreElements()) {
            String name = zipEntries.nextElement().getName();
            String normalized = name.replace('\\', '/');
            while (normalized.startsWith("./")) {
                normalized = normalized.substring(2);
            }
            if (normalized.endsWith("/")) {
                continue;
            }
            boolean invalid = normalized.length() == 0 || normalized.startsWith("/");
            for (String part : normalized.split("/")) {
                invalid |= part.length() == 0 || "..".equals(part);
            }
            if (invalid || entries.put(normalized.toLowerCase(java.util.Locale.US), name) != null) {
                errorOut[0] = "Invalid archive";
                return null;
            }
        }
        return entries;
    }

    static String qdexManifestKey(Map<String, String> entries) {
        String found = "";
        int depth = Integer.MAX_VALUE;
        for (String name : entries.keySet()) {
            String base = name.substring(name.lastIndexOf('/') + 1);
            if (!"manifest.json".equals(base) && !"dex_manifest.json".equals(base)) {
                continue;
            }
            int currentDepth = name.split("/").length;
            if (currentDepth < depth) {
                found = name;
                depth = currentDepth;
            } else if (currentDepth == depth) {
                return null;
            }
        }
        return found;
    }

    static JSONObject inspectQdexObj(String path, String[] errorOut) {
        JSONObject manifest;
        try {
            if (path == null || path.length() == 0) {
                errorOut[0] = "File is too large";
                return null;
            }
            File file = new File(path);
            if (!file.exists()) {
                throw new java.io.FileNotFoundException(path);
            }
            if (file.length() > 10L * 1024 * 1024) {
                errorOut[0] = "File is too large";
                return null;
            }
            ZipFile zip = new ZipFile(file);
            try {
                Map<String, String> entries = qdexEntries(zip, errorOut);
                if (entries == null) {
                    return null;
                }
                String manifestKey = qdexManifestKey(entries);
                if (manifestKey == null || manifestKey.length() == 0) {
                    java.util.List<String> names =
                        new ArrayList<String>(entries.keySet());
                    Collections.sort(names);
                    String listed = String.valueOf(names);
                    qdexLog("[qdex] manifest missing entries="
                        + listed.substring(0, Math.min(500, listed.length())), true);
                    errorOut[0] = "Manifest missing";
                    return null;
                }
                qdexLog("[qdex] manifest entry=" + entries.get(manifestKey)
                    + " entries=" + entries.size(), false);
                String text = utf8Strict(readZipCapped(zip,
                    zip.getEntry(entries.get(manifestKey)), 1024L * 1024,
                    "manifest too large"));
                if (!text.trim().startsWith("{")) {
                    errorOut[0] = "Invalid manifest";
                    return null;
                }
                manifest = new JSONObject(text);
            } finally {
                zip.close();
            }
        } catch (Throwable ex) {
            errorOut[0] = "Invalid .qdex file: " + ex;
            return null;
        }
        Object branch = manifest.opt("branch");
        if (!"stable".equals(branch) && !"beta".equals(branch)
                && !"dev".equals(branch)) {
            errorOut[0] = "Wrong branch: " + valueText(branch);
            return null;
        }
        Object build = manifest.opt("build");
        if (!dex.equals(String.valueOf(build))) {
            errorOut[0] = "Wrong dex version: " + valueText(build);
            return null;
        }
        String selected = branchName();
        if (!branch.equals(selected)) {
            qdexLog("[qdex] dex " + dex + " branch " + branch
                + " selected " + selected, false);
        }
        JSONObject dexes = manifest.optJSONObject("dexes");
        String[] expected = {"bookmarks-privacy.dex", "chat-features.dex",
            "runtime.dex", "extras.dex", "folders.dex", "gates.dex", "hooks.dex",
            "menu.dex", "permissions.dex", "plugins.dex", "previews.dex",
            "settings.dex"};
        if (dexes == null || dexes.length() != expected.length) {
            errorOut[0] = "Dex set incomplete";
            return null;
        }
        for (String name : expected) {
            if (!dexes.has(name)) {
                errorOut[0] = "Dex set incomplete";
                return null;
            }
        }
        long total = 0;
        String[] groups = {"dexes", "assets", "locales"};
        for (String group : groups) {
            JSONObject groupEntries = manifest.optJSONObject(group);
            if (groupEntries == null) {
                if (manifest.has(group) && !manifest.isNull(group)
                        && entryTruthy(manifest, group)) {
                    errorOut[0] = "Invalid manifest";
                    return null;
                }
                continue;
            }
            Iterator<String> names = groupEntries.keys();
            while (names.hasNext()) {
                String name = names.next();
                JSONObject entry = groupEntries.optJSONObject(name);
                Object size = entry == null ? null : entry.opt("size");
                Object sha = entry == null ? null : entry.opt("sha256");
                if (name.length() == 0 || name.contains("/") || name.contains("\\")
                        || ".".equals(name) || "..".equals(name)
                        || entry == null
                        || !(size instanceof Integer || size instanceof Long)
                        || ((Number) size).longValue() <= 0
                        || !(sha instanceof String)
                        || ((String) sha).length() != 64) {
                    errorOut[0] = "Invalid manifest entry: " + name;
                    return null;
                }
                total += ((Number) size).longValue();
            }
        }
        if (total > 10L * 1024 * 1024) {
            errorOut[0] = "Dex set is too large";
            return null;
        }
        errorOut[0] = "";
        return manifest;
    }

    public static String inspectQdexJson(String path) {
        String[] error = {""};
        JSONObject manifest = inspectQdexObj(path, error);
        JSONObject out = new JSONObject();
        try {
            out.put("manifest", manifest == null ? JSONObject.NULL : manifest);
            out.put("error", error[0]);
        } catch (Throwable ignored) {
        }
        return out.toString();
    }

    static boolean validArcName(String arcName) {
        if (arcName == null || arcName.length() == 0 || arcName.startsWith("/")
                || arcName.endsWith("/") || arcName.contains("\\")
                || "manifest.json".equals(arcName)
                || "dex_manifest.json".equals(arcName)) {
            return false;
        }
        for (String part : arcName.split("/")) {
            if (part.length() == 0 || "..".equals(part) || ".".equals(part)) {
                return false;
            }
        }
        return true;
    }

    public static int importQdexState(String path) {
        decryptableCache = false;
        String[] error = {""};
        JSONObject manifest = inspectQdexObj(path, error);
        if (manifest == null) {
            dexReason = error[0];
            return 0;
        }
        List<File[]> staged = new ArrayList<File[]>();
        List<String> stagedGroups = new ArrayList<String>();
        List<JSONObject> stagedEntries = new ArrayList<JSONObject>();
        List<File[]> backups = new ArrayList<File[]>();
        JSONObject oldManifest = readManifest();
        try {
            ZipFile zip = new ZipFile(new File(path));
            try {
                String[] entryError = {""};
                Map<String, String> zipEntries = qdexEntries(zip, entryError);
                String manifestKey = zipEntries == null ? null : qdexManifestKey(zipEntries);
                if (manifestKey == null || manifestKey.length() == 0) {
                    throw new RuntimeException("Manifest missing");
                }
                String prefix = manifestKey.substring(0,
                    manifestKey.lastIndexOf('/') + 1);
                String[] groups = {"dexes", "assets", "locales"};
                File[] dirs = {dexDir(), assetDir(), localesDir()};
                for (int g = 0; g < groups.length; g++) {
                    JSONObject entries = manifest.optJSONObject(groups[g]);
                    if (entries == null || entries.length() == 0) {
                        continue;
                    }
                    if (dirs[g] == null) {
                        throw new RuntimeException("storage unavailable");
                    }
                    mkdirsChecked(dirs[g]);
                    Iterator<String> entryNames = entries.keys();
                    while (entryNames.hasNext()) {
                        String name = entryNames.next();
                        JSONObject entry = entries.optJSONObject(name);
                        Object pathValue = entry.opt("path");
                        String arcName = pathValue == null
                            || pathValue == JSONObject.NULL
                            || "".equals(pathValue) || Boolean.FALSE.equals(pathValue)
                            ? name
                            : pathValue instanceof String ? (String) pathValue : null;
                        if (!validArcName(arcName)) {
                            throw new RuntimeException("invalid archive path: " + name);
                        }
                        String entryName = zipEntries.get((prefix + arcName)
                            .toLowerCase(java.util.Locale.US));
                        if (entryName == null) {
                            throw new RuntimeException("missing " + name);
                        }
                        File tmp = new File(dirs[g], name + ".import.tmp");
                        long size = entry.optLong("size", 0);
                        MessageDigest digest = MessageDigest.getInstance("SHA-256");
                        byte[] head = new byte[4];
                        int headLen = 0;
                        long count = 0;
                        boolean verified = false;
                        try {
                            InputStream input = zip.getInputStream(zip.getEntry(entryName));
                            FileOutputStream output = new FileOutputStream(tmp);
                            byte[] chunk = new byte[65536];
                            int read;
                            while ((read = input.read(chunk)) > 0) {
                                count += read;
                                if (count > size) {
                                    output.close();
                                    input.close();
                                    throw new RuntimeException("hash mismatch: " + name);
                                }
                                if (headLen < 4) {
                                    int take = Math.min(4 - headLen, read);
                                    System.arraycopy(chunk, 0, head, headLen, take);
                                    headLen += take;
                                }
                                digest.update(chunk, 0, read);
                                output.write(chunk, 0, read);
                            }
                            output.close();
                            input.close();
                            StringBuilder hex = new StringBuilder();
                            for (byte b : digest.digest()) {
                                hex.append(String.format("%02x", b & 0xff));
                            }
                            if (count != size
                                    || !hex.toString().equals(entry.optString("sha256", ""))) {
                                throw new RuntimeException("hash mismatch: " + name);
                            }
                            if ("dexes".equals(groups[g]) && headLen == 4
                                    && head[0] == 'd' && head[1] == 'e'
                                    && head[2] == 'x' && head[3] == '\n') {
                                throw new RuntimeException("unencrypted dex: " + name);
                            }
                            verified = true;
                        } finally {
                            if (!verified) {
                                try {
                                    tmp.delete();
                                } catch (Throwable ignored) {
                                }
                            }
                        }
                        staged.add(new File[]{tmp, new File(dirs[g], name)});
                        stagedGroups.add(groups[g]);
                        stagedEntries.add(entry);
                    }
                }
            } finally {
                zip.close();
            }
            for (File[] item : staged) {
                File tmp = item[0];
                File dest = item[1];
                File backup = new File(dest.getPath() + ".import.bak");
                try {
                    backup.delete();
                } catch (Throwable ignored) {
                }
                if (dest.exists()) {
                    Files.move(dest.toPath(), backup.toPath(),
                        StandardCopyOption.REPLACE_EXISTING);
                    backups.add(new File[]{backup, dest});
                } else {
                    backups.add(new File[]{null, dest});
                }
                Files.move(tmp.toPath(), dest.toPath(),
                    StandardCopyOption.REPLACE_EXISTING);
            }
            writeManifest(manifest.toString());
            if (!isReady(String.valueOf(manifest.opt("build")))) {
                throw new RuntimeException("imported dex not recognized as ready");
            }
            qdexLog("[qdex] dex " + manifest.opt("build")
                + " ready after import", false);
            if (!cachedDecryptable()) {
                decryptableCache = false;
                if (!cachedDecryptable()) {
                    throw new RuntimeException("dex could not be verified");
                }
            }
            for (int idx = 0; idx < staged.size(); idx++) {
                if ("locales".equals(stagedGroups.get(idx))) {
                    recordLocalesVersion(stagedEntries.get(idx).optLong("version", 0));
                }
            }
            cleanStaleDexFiles();
            qdexLog("[qdex] installed dex " + manifest.opt("build")
                + " branch " + manifest.opt("branch"), false);
            notifyDexReady("import");
            return 1;
        } catch (Throwable ex) {
            String message = ex.getMessage() == null
                ? String.valueOf(ex) : ex.getMessage();
            qdexLog("[qdex] import failed branch " + manifest.opt("branch")
                + " dex " + manifest.opt("build") + ": " + message, true);
            dexReason = message;
            try {
                if (oldManifest != null) {
                    writeManifest(oldManifest.toString());
                } else if (dexDir() != null) {
                    new File(dexDir(), "manifest.json").delete();
                }
            } catch (Throwable rollbackEx) {
                QuantaClient.e("[qdex] manifest rollback failed: " + rollbackEx);
            }
            for (int idx = backups.size() - 1; idx >= 0; idx--) {
                File backup = backups.get(idx)[0];
                File dest = backups.get(idx)[1];
                try {
                    if (backup != null && backup.exists()) {
                        Files.move(backup.toPath(), dest.toPath(),
                            StandardCopyOption.REPLACE_EXISTING);
                    } else if (dest.exists()) {
                        dest.delete();
                    }
                } catch (Throwable ignored) {
                }
            }
            return 0;
        } finally {
            for (File[] item : staged) {
                try {
                    item[0].delete();
                } catch (Throwable ignored) {
                }
                try {
                    new File(item[1].getPath() + ".import.bak").delete();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    static class ReadyEntry {
        long id;
        String kind;
        String arg;
        java.util.Timer timer;
    }

    static final Object readyLock = new Object();
    static final List<ReadyEntry> readyCallbacks = new ArrayList<ReadyEntry>();
    static long readyNextId = 0;

    static boolean dexUsable() {
        try {
            return isReady(dex) && cachedDecryptable();
        } catch (Throwable ignored) {
            return false;
        }
    }

    static void dispatchDexReady(String kind, String arg) {
        QuantaClient.python("nativeDexReady", kind, arg == null ? "" : arg);
    }

    static boolean claimReady(ReadyEntry entry) {
        synchronized (readyLock) {
            return readyCallbacks.remove(entry);
        }
    }

    public static long onDexReady(String kind, String arg, long timeoutMs) {
        if (dexUsable()) {
            QuantaClient.i("[dexstore] dex ready callback fired immediately");
            dispatchDexReady(kind, arg);
            return 0;
        }
        ReadyEntry entry = new ReadyEntry();
        entry.kind = kind;
        entry.arg = arg;
        synchronized (readyLock) {
            entry.id = ++readyNextId;
            readyCallbacks.add(entry);
            QuantaClient.i("[dexstore] dex ready callback registered waiting="
                + readyCallbacks.size());
        }
        if (timeoutMs > 0) {
            entry.timer = new java.util.Timer(true);
            final long id = entry.id;
            final String timeoutKind = kind;
            final String timeoutArg = arg;
            entry.timer.schedule(new java.util.TimerTask() {
                public void run() {
                    if (cancelDexReady(id)) {
                        QuantaClient.e("[dexstore] dex ready callback timed out");
                        try {
                            dispatchDexReady(timeoutKind + "Timeout", timeoutArg);
                        } catch (Throwable ex) {
                            QuantaClient.e("[dexstore] dex ready callback failed source=timeout: " + ex);
                        }
                    }
                }
            }, timeoutMs);
        }
        if (dexUsable() && claimReady(entry)) {
            if (entry.timer != null) {
                entry.timer.cancel();
            }
            QuantaClient.i("[dexstore] dex ready callback fired immediately");
            dispatchDexReady(kind, arg);
        }
        return entry.id;
    }

    public static boolean cancelDexReady(long id) {
        if (id == 0) {
            return false;
        }
        ReadyEntry found = null;
        synchronized (readyLock) {
            for (ReadyEntry entry : readyCallbacks) {
                if (entry.id == id) {
                    found = entry;
                    break;
                }
            }
            if (found != null) {
                readyCallbacks.remove(found);
            }
        }
        if (found == null) {
            return false;
        }
        if (found.timer != null) {
            found.timer.cancel();
        }
        return true;
    }

    public static void cancelAllDexReady() {
        List<ReadyEntry> entries;
        synchronized (readyLock) {
            entries = new ArrayList<ReadyEntry>(readyCallbacks);
            readyCallbacks.clear();
        }
        for (ReadyEntry entry : entries) {
            if (entry.timer != null) {
                entry.timer.cancel();
            }
        }
    }

    public static void notifyDexFailed(String source) {
        List<ReadyEntry> failed = new ArrayList<ReadyEntry>();
        synchronized (readyLock) {
            java.util.Iterator<ReadyEntry> it = readyCallbacks.iterator();
            while (it.hasNext()) {
                ReadyEntry entry = it.next();
                if ("nativeSettings".equals(entry.kind)) {
                    failed.add(entry);
                    it.remove();
                }
            }
        }
        QuantaClient.i("[dexstore] dex ready callback failed"
            + " kind=nativeSettings source=" + source
            + " count=" + failed.size());
        for (ReadyEntry entry : failed) {
            if (entry.timer != null) {
                entry.timer.cancel();
            }
            try {
                dispatchDexReady("nativeSettingsFailed", entry.arg);
            } catch (Throwable ex) {
                QuantaClient.e("[dexstore] dex failed callback error: " + ex);
            }
        }
    }

    public static boolean notifyDexReady(String source) {
        if (!dexUsable()) {
            int waiting;
            synchronized (readyLock) {
                waiting = readyCallbacks.size();
            }
            if (waiting > 0) {
                QuantaClient.i("[dexstore] dex not usable after " + source
                    + ", callbacks waiting=" + waiting);
            }
            return false;
        }
        List<ReadyEntry> entries;
        synchronized (readyLock) {
            entries = new ArrayList<ReadyEntry>(readyCallbacks);
            readyCallbacks.clear();
        }
        for (ReadyEntry entry : entries) {
            if (entry.timer != null) {
                entry.timer.cancel();
            }
            try {
                QuantaClient.i("[dexstore] dex ready callback fired source=" + source);
                dispatchDexReady(entry.kind, entry.arg);
            } catch (Throwable ex) {
                QuantaClient.e("[dexstore] dex ready callback failed source="
                    + source + ": " + ex);
            }
        }
        return true;
    }

    private static String s(int[] c) {
        byte[] b = new byte[c.length];
        for (int i = 0; i < c.length; i++) {
            b[i] = (byte) c[i];
        }
        return new String(b, java.nio.charset.StandardCharsets.UTF_8);
    }

    public static void init(String json) {
        QuantaClient.init(json);
        try {
            JSONObject data = new JSONObject(json);
            filesDir = data.optString("filesDir", "");
            dex = data.optString("dex", "");
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaDexLoader", "init: caught Throwable", ignored);
        }
        resetDexCaches();
    }

    public static void setLanguage(String code) {
        language = code == null ? "en" : code;
        try {
            Class<?> cls = stringsClass;
            if (cls != null) {
                cls.getMethod("setLanguage", String.class).invoke(null, language);
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaDexLoader", "setLanguage failed", t);
        }
    }

    public static void registerLanguageObserver() {
        registerLanguageObserver(-1);
    }

    private static void registerLanguageObserver(final int generation) {
        synchronized (languageObserverLock) {
        if (generation >= 0 && generation != languageObserverGeneration) {
            com.quanta.core.QuantaLog.i("QuantaDexLoader",
                "language observer stale register skipped gen=" + generation
                    + " current=" + languageObserverGeneration);
            return;
        }
        languageObserverWanted = true;
        if (languageObserverRegistered) {
            return;
        }
        if (android.os.Looper.myLooper()
                != android.os.Looper.getMainLooper()) {
            if (languageObserverPending) return;
            languageObserverPending = true;
            final int posted = languageObserverGeneration;
            boolean ok = QuantaClient.post(
                new Runnable() {
                    @Override
                    public void run() {
                        registerLanguageObserver(posted);
                    }
                });
            if (!ok) languageObserverPending = false;
            com.quanta.core.QuantaLog.i("QuantaDexLoader",
                "language observer posted to main thread ok=" + ok
                    + " gen=" + posted);
            return;
        }
        languageObserverPending = false;
        languageObserverRegistered = true;
        try {
            lastClientLang = clientLangCode();
            Class<?> ncClass = Class.forName("org.telegram.messenger.NotificationCenter");
            Object center = ncClass.getMethod("getGlobalInstance").invoke(null);
            int eventId = ncClass.getField("reloadInterface").getInt(null);
            Class<?> delegateClass = Class.forName(
                "org.telegram.messenger.NotificationCenter$NotificationCenterDelegate");
            Object observer = java.lang.reflect.Proxy.newProxyInstance(
                delegateClass.getClassLoader(), new Class<?>[]{delegateClass},
                new java.lang.reflect.InvocationHandler() {
                    @Override
                    public Object invoke(Object proxy, java.lang.reflect.Method method,
                                         Object[] methodArgs) {
                        if (method.getName().equals("equals")) {
                            return proxy == methodArgs[0];
                        }
                        if (method.getName().equals("hashCode")) {
                            return System.identityHashCode(proxy);
                        }
                        if (method.getName().equals("toString")) {
                            return "QuantaLanguageObserver";
                        }
                        if (!method.getName().equals("didReceivedNotification")) {
                            return com.quanta.core.QuantaClient.proxyDefault(method);
                        }
                        onClientLanguageChanged();
                        return com.quanta.core.QuantaClient.proxyDefault(method);
                    }
                });
            languageObserver = observer;
            center.getClass().getMethod("addObserver", delegateClass, int.class)
                .invoke(center, observer, eventId);
            com.quanta.core.QuantaLog.i("QuantaDexLoader",
                "language observer registered gen=" + languageObserverGeneration);
        } catch (Throwable t) {
            languageObserver = null;
            languageObserverRegistered = false;
            com.quanta.core.QuantaLog.e("QuantaDexLoader", "language observer failed", t);
        }
        }
    }

    private static void removeLanguageObserver(final Object observer) {
        if (android.os.Looper.myLooper()
                != android.os.Looper.getMainLooper()) {
            boolean ok = QuantaClient.postTeardown(new Runnable() {
                @Override public void run() { removeLanguageObserver(observer); }
            });
            com.quanta.core.QuantaLog.i("QuantaDexLoader",
                "language observer remove posted to main thread ok=" + ok);
            return;
        }
        synchronized (languageObserverLock) {
            try {
                Class<?> ncClass = Class.forName("org.telegram.messenger.NotificationCenter");
                Object center = ncClass.getMethod("getGlobalInstance").invoke(null);
                int eventId = ncClass.getField("reloadInterface").getInt(null);
                Class<?> delegateClass = Class.forName(
                    "org.telegram.messenger.NotificationCenter$NotificationCenterDelegate");
                center.getClass().getMethod("removeObserver", delegateClass, int.class)
                    .invoke(center, observer, eventId);
                if (languageObserver == observer) {
                    languageObserver = null;
                    languageObserverRegistered = false;
                }
                QuantaClient.i("[memory] language observer removed gen="
                    + languageObserverGeneration);
                if (languageObserverWanted && !languageObserverRegistered) {
                    registerLanguageObserver();
                }
            } catch (Throwable t) {
                if (languageObserver == null) {
                    languageObserver = observer;
                    languageObserverRegistered = true;
                }
                com.quanta.core.QuantaLog.e("QuantaDexLoader",
                    "language observer remove failed, retained for retry", t);
            }
        }
    }

    public static void unregisterLanguageObserver() {
        Object observer;
        synchronized (languageObserverLock) {
            languageObserverGeneration++;
            languageObserverPending = false;
            languageObserverWanted = false;
            observer = languageObserver;
        }
        if (observer == null) {
            QuantaClient.i("[memory] language observer teardown skipped gen="
                + languageObserverGeneration);
            return;
        }
        removeLanguageObserver(observer);
    }

    private static String clientLangCode() {
        try {
            Class<?> lcClass = Class.forName("org.telegram.messenger.LocaleController");
            Object lc = lcClass.getMethod("getInstance").invoke(null);
            Object info = lcClass.getMethod("getCurrentLocaleInfo").invoke(lc);
            if (info == null) {
                return null;
            }
            return (String) info.getClass().getMethod("getLangCode").invoke(info);
        } catch (Throwable t) {
            return null;
        }
    }

    private static void onClientLanguageChanged() {
        try {
            String code = clientLangCode();
            if (code == null) {
                return;
            }
            if (lastClientLang == null) {
                lastClientLang = code;
                return;
            }
            if (code.equals(lastClientLang)) {
                return;
            }
            lastClientLang = code;
            QuantaClient.python("nativeLanguageChanged", code);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaDexLoader", "language change failed", t);
        }
    }

    public static String str(int id, String def) {
        try {
            Class<?> cls = stringsClass;
            if (cls == null) {
                return def;
            }
            if (stringsGetMethod == null || stringsGetMethod.getDeclaringClass() != cls) {
                stringsGetMethod = cls.getMethod("getString", int.class, String.class);
            }
            Object out = stringsGetMethod.invoke(null, id, def);
            return out == null ? def : (String) out;
        } catch (Throwable t) {
            return def;
        }
    }

    public static String strByKey(String key, String def) {
        try {
            Class<?> cls = stringsClass;
            if (cls == null) {
                return def;
            }
            if (stringsGetByKeyMethod == null
                    || stringsGetByKeyMethod.getDeclaringClass() != cls) {
                stringsGetByKeyMethod = cls.getMethod("get", String.class, String.class);
            }
            Object out = stringsGetByKeyMethod.invoke(null, key, def);
            return out == null ? def : (String) out;
        } catch (Throwable t) {
            return def;
        }
    }

    static synchronized void pruneStaleDex() {
        if (currentDex != null && currentDex.equals(dex)) {
            return;
        }
        resetDexCaches();
    }

    static synchronized void resetDexCaches() {
        currentDex = dex;
        dexGeneration++;
        int loaders = loaderCache.size();
        int classes = classCache.size();
        int buffers = liveBuffers.size();
        int byteEntries = dexBytesCache.size();
        long byteCount = 0;
        for (byte[] bytes : dexBytesCache.values()) {
            if (bytes != null) byteCount += bytes.length;
        }
        classCache.clear();
        loaderCache.clear();
        liveBuffers.clear();
        dexBytesCache.clear();
        hookFireCounters.clear();
        assetLoaderCache = null;
        unionLoader = null;
        stringsClass = null;
        stringsGetMethod = null;
        stringsGetByKeyMethod = null;
        invalidateReady();
        QuantaClient.i("[memory] dex generation cleanup gen=" + dexGeneration
            + " loaders=" + loaders + " classes=" + classes
            + " buffers=" + buffers + " dexBytes=" + byteCount
            + " dexByteEntries=" + byteEntries);
        QuantaClient.i("[extras] backend state dropped with dex loader");
    }

    public static void clearCaches() {
        int ready;
        synchronized (readyLock) {
            ready = readyCallbacks.size();
        }
        unregisterLanguageObserver();
        cancelAllDexReady();
        synchronized (QuantaDexLoader.class) {
            resetDexCaches();
            currentDex = null;
            lastClientLang = null;
            decryptableCache = false;
            invalidateReady();
        }
        QuantaClient.i("[memory] dex caches cleared on unload gen=" + dexGeneration
            + " readyCallbacks=" + ready);
    }

    public static String assetPath(String name) {
        File dir = assetDir();
        if (dir == null || name == null || name.contains("/") || name.contains("\\")) {
            return null;
        }
        File file = new File(dir, name);
        return file.isFile() ? file.getPath() : null;
    }

    static String sha256Hex(File file) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            InputStream input = new FileInputStream(file);
            byte[] buf = new byte[65536];
            int read;
            while ((read = input.read(buf)) > 0) {
                digest.update(buf, 0, read);
            }
            input.close();
            StringBuilder out = new StringBuilder();
            for (byte b : digest.digest()) {
                out.append(String.format(java.util.Locale.US, "%02x", b & 0xFF));
            }
            return out.toString();
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaDexLoader", "sha256Hex: caught Throwable", ignored);
            return null;
        }
    }

    public static Object extrasCall(String className, String method,
            Class<?>[] sig, Object... args) {
        Object[] box = new Object[1];
        return extrasCallOk(className, method, sig, box, args) ? box[0] : null;
    }

    public static boolean extrasCallOk(String className, String method,
            Class<?>[] sig, Object[] outBox, Object... args) {
        QuantaClient.i("[extras] call start " + className + "." + method);
        try {
            Class<?> cls = loadClass("extras.dex", className, assetLoader());
            Object out = cls.getMethod(method, sig).invoke(null, args);
            if (outBox != null && outBox.length > 0) outBox[0] = out;
            QuantaClient.i("[extras] call ok " + className + "." + method);
            return true;
        } catch (Throwable t) {
            QuantaClient.e("[extras] call failed " + className + "." + method + ": " + t);
            return false;
        }
    }


    public static ClassLoader assetLoader() {
        if (assetLoaderCache == null) {
            assetLoaderCache = QuantaDexLoader.class.getClassLoader();
        }
        return assetLoaderCache;
    }

    static File dexDir() {
        if (filesDir == null || filesDir.length() == 0) {
            return null;
        }
        return new File(filesDir, "quanta/dex");
    }

    static File localesDir() {
        if (filesDir == null || filesDir.length() == 0) {
            return null;
        }
        return new File(filesDir, "quanta/locales");
    }

    static byte[] readManifestBytes() {
        File dir = dexDir();
        if (dir == null) {
            return null;
        }
        try {
            return Files.readAllBytes(new File(dir, "manifest.json").toPath());
        } catch (java.nio.file.NoSuchFileException ignored) {
            return null;
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaDexLoader", "readManifestBytes: caught Throwable", ignored);
            return null;
        }
    }

    static JSONObject readManifest() {
        byte[] raw = readManifestBytes();
        if (raw == null) {
            return null;
        }
        try {
            return new JSONObject(new String(raw, "UTF-8"));
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaDexLoader", "readManifest: caught Throwable", ignored);
            return null;
        }
    }

    public static String dexBuild() {
        return dex;
    }

    public static String storedManifestJson() {
        byte[] raw = readManifestBytes();
        if (raw == null) {
            return null;
        }
        try {
            return new String(raw, "UTF-8");
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaDexLoader", "storedManifestJson: caught Throwable", ignored);
            return null;
        }
    }

    static boolean verifyFile(File dir, String name, JSONObject entry) {
        if (dir == null || entry == null) {
            return false;
        }
        File path = new File(dir, name);
        try {
            if (path.length() != entry.optLong("size", -1)) {
                return false;
            }
            String sha = sha256Hex(path);
            return sha != null && sha.equals(entry.optString("sha256", ""));
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaDexLoader", "verifyFile: caught Throwable", ignored);
            return false;
        }
    }

    public static boolean verifyFile(String dirPath, String name, String entryJson) {
        if (dirPath == null || dirPath.length() == 0) {
            return false;
        }
        try {
            return verifyFile(new File(dirPath), name, new JSONObject(entryJson));
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaDexLoader", "verifyFile: caught Throwable", ignored);
            return false;
        }
    }


    static String fingerprint(String text, JSONObject dexes, File dir) {
        try {
            List<String> names = new ArrayList<String>();
            Iterator<String> it = dexes.keys();
            while (it.hasNext()) {
                names.add(it.next());
            }
            Collections.sort(names);
            StringBuilder out = new StringBuilder(text);
            for (String name : names) {
                BasicFileAttributes attrs = Files.readAttributes(
                    new File(dir, name).toPath(), BasicFileAttributes.class);
                out.append("|").append(name).append(":").append(attrs.size()).append(":")
                    .append(attrs.lastModifiedTime().toInstant().toString()).append(":")
                    .append(attrs.creationTime().toInstant().toString()).append(":")
                    .append(attrs.fileKey() == null ? "" : attrs.fileKey().toString());
            }
            return out.toString();
        } catch (java.nio.file.NoSuchFileException ignored) {
            return null;
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaDexLoader", "fingerprint: caught Throwable", ignored);
            return null;
        }
    }

    static boolean looksEncrypted(File file) {
        FileInputStream in = null;
        try {
            in = new FileInputStream(file);
            byte[] head = new byte[4];
            int n = 0;
            while (n < 4) {
                int r = in.read(head, n, 4 - n);
                if (r < 0) {
                    break;
                }
                n += r;
            }
            if (n != 4) {
                return false;
            }
            return head[0] != 'd' || head[1] != 'e' || head[2] != 'x' || head[3] != '\n';
        } catch (Throwable ignored) {
            return false;
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    static long installedLocalesVersion(File ld) {
        try {
            byte[] raw = Files.readAllBytes(new File(ld, "locales.json").toPath());
            return new JSONObject(new String(raw, "UTF-8")).optLong("version", 0);
        } catch (Throwable ignored) {
            return 0;
        }
    }

    static boolean localesEntryOk(File ld, String name, JSONObject entry) {
        if (entry == null) {
            return false;
        }
        if (installedLocalesVersion(ld) > entry.optLong("version", 0)) {
            return true;
        }
        return verifyFile(ld, name, entry);
    }

    static void invalidateReady() {
        readyFingerprint = null;
        readyBuild = null;
        readyResult = false;
        readyManifestStamp = null;
        readyDexShas.clear();
    }

    static String manifestStamp() {
        File dir = dexDir();
        if (dir == null) {
            return null;
        }
        File manifest = new File(dir, "manifest.json");
        return manifest.length() + ":" + manifest.lastModified();
    }

    public static boolean isReady(String build) {
        String stamp = manifestStamp();
        if (readyResult && build != null && build.equals(readyBuild)
                && stamp != null && stamp.equals(readyManifestStamp)) {
            return true;
        }
        return isReadySlow(build);
    }

    static boolean verifiedCacheHit(String build, String manifestSha, String print) {
        try {
            File dir = dexDir();
            if (dir == null) {
                return false;
            }
            File cacheFile = new File(dir, "verified.json");
            if (!cacheFile.isFile()) {
                com.quanta.core.QuantaLog.i("QuantaDexLoader",
                    "[dexcache] miss: no cache build=" + build);
                return false;
            }
            JSONObject cache = new JSONObject(
                new String(Files.readAllBytes(cacheFile.toPath()), "UTF-8"));
            boolean hit = build.equals(cache.optString("build", ""))
                && manifestSha != null
                && manifestSha.equals(cache.optString("manifestSha256", ""))
                && print.equals(cache.optString("fingerprint", ""));
            com.quanta.core.QuantaLog.i("QuantaDexLoader", hit
                ? "[dexcache] hit build=" + build
                : "[dexcache] invalidated build=" + build);
            return hit;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaDexLoader", "[dexcache] read failed", t);
            return false;
        }
    }

    static void storeVerifiedCache(String build, String manifestSha, String print) {
        try {
            File dir = dexDir();
            if (dir == null) {
                return;
            }
            JSONObject cache = new JSONObject();
            cache.put("build", build);
            cache.put("manifestSha256", manifestSha);
            cache.put("fingerprint", print);
            cache.put("verifiedAt", System.currentTimeMillis());
            File tmp = new File(dir, "verified.json.tmp");
            FileOutputStream out = new FileOutputStream(tmp);
            out.write(cache.toString().getBytes("UTF-8"));
            out.close();
            Files.move(tmp.toPath(), new File(dir, "verified.json").toPath(),
                StandardCopyOption.REPLACE_EXISTING);
            com.quanta.core.QuantaLog.i("QuantaDexLoader",
                "[dexcache] stored build=" + build);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaDexLoader", "[dexcache] store failed", t);
        }
    }

    static void fillReadyDexShas(JSONObject dexes) {
        Iterator<String> names = dexes.keys();
        while (names.hasNext()) {
            String name = names.next();
            JSONObject entry = dexes.optJSONObject(name);
            if (entry != null) {
                readyDexShas.put(name, entry.optString("sha256", ""));
            }
        }
    }

    static synchronized boolean isReadySlow(String build) {
        pruneStaleDex();
        byte[] raw = readManifestBytes();
        if (raw == null) {
            return false;
        }
        JSONObject manifest;
        String text;
        try {
            text = new String(raw, "UTF-8");
            manifest = new JSONObject(text);
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaDexLoader", "isReady: caught Throwable", ignored);
            return false;
        }
        if (!build.equals(manifest.optString("build", ""))) {
            return false;
        }
        JSONObject dexes = manifest.optJSONObject("dexes");
        if (dexes == null || dexes.length() == 0) {
            return false;
        }
        File dir = dexDir();
        if (dir == null) {
            return false;
        }
        String print = fingerprint(text, dexes, dir);
        if (print == null) {
            return false;
        }
        JSONObject locales = manifest.optJSONObject("locales");
        File ld = localesDir();
        if (locales != null && locales.length() > 0) {
            if (ld == null) {
                return false;
            }
            String lprint = fingerprint(text, locales, ld);
            if (lprint == null) {
                return false;
            }
            print += "|L" + lprint;
        }
        if (print.equals(readyFingerprint) && build.equals(readyBuild)) {
            return readyResult;
        }
        String manifestSha = sha256Hex(raw);
        if (verifiedCacheHit(build, manifestSha, print)) {
            fillReadyDexShas(dexes);
            readyFingerprint = print;
            readyBuild = build;
            readyResult = true;
            readyManifestStamp = manifestStamp();
            return true;
        }
        boolean result = true;
        Iterator<String> names = dexes.keys();
        while (names.hasNext()) {
            String name = names.next();
            if (!verifyFile(dir, name, dexes.optJSONObject(name))) {
                result = false;
                break;
            }
            if (!looksEncrypted(new File(dir, name))) {
                result = false;
                break;
            }
        }
        if (result && locales != null && locales.length() > 0) {
            Iterator<String> ln = locales.keys();
            while (ln.hasNext()) {
                String name = ln.next();
                if (!localesEntryOk(ld, name, locales.optJSONObject(name))) {
                    result = false;
                    break;
                }
            }
        }
        if (result) {
            fillReadyDexShas(dexes);
            storeVerifiedCache(build, manifestSha, print);
        }
        readyFingerprint = print;
        readyBuild = build;
        readyResult = result;
        readyManifestStamp = result ? manifestStamp() : null;
        return result;
    }

    public static void cleanStaleDexFiles() {
        JSONObject manifest = readManifest();
        JSONObject dexes = manifest == null ? null : manifest.optJSONObject("dexes");
        File dir = dexDir();
        if (dexes == null || dexes.length() == 0 || dir == null || !dir.isDirectory()) {
            return;
        }
        File[] files = dir.listFiles();
        if (files == null) {
            return;
        }
        for (File file : files) {
            String name = file.getName();
            if (name.endsWith(".dex") && dexes.opt(name) == null) {
                try {
                    file.delete();
                } catch (Throwable ignored) {
                    com.quanta.core.QuantaLog.e("QuantaDexLoader", "cleanStaleDexFiles: caught Throwable", ignored);
                }
            }
        }
    }

    public static void writeManifest(String jsonText) throws Exception {
        decryptableCache = false;
        File dir = dexDir();
        if (dir == null) {
            throw new RuntimeException("no dex dir");
        }
        File tmp = new File(dir, "manifest.json.tmp");
        File target = new File(dir, "manifest.json");
        FileOutputStream out = new FileOutputStream(tmp);
        out.write(jsonText.getBytes("UTF-8"));
        out.close();
        Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
        synchronized (QuantaDexLoader.class) {
            classCache.clear();
            loaderCache.clear();
            liveBuffers.clear();
            dexBytesCache.clear();
            assetLoaderCache = null;
            unionLoader = null;
        }
        invalidateReady();
    }


    public static byte[] dexBytes(String dexName) {
        String stamp = manifestStamp();
        if (readyResult && dex != null && dex.equals(readyBuild)
                && stamp != null && stamp.equals(readyManifestStamp)) {
            String readySha = readyDexShas.get(dexName);
            if (readySha != null) {
                byte[] hit = dexBytesCache.get(dexName + "|" + readySha);
                if (hit != null) {
                    return hit;
                }
            }
        }
        try {
            JSONObject manifest = readManifest();
            if (manifest == null || !dex.equals(manifest.optString("build", ""))) {
                return null;
            }
            JSONObject dexes = manifest.optJSONObject("dexes");
            JSONObject entry = dexes == null ? null : dexes.optJSONObject(dexName);
            if (entry == null) {
                return null;
            }
            String sha = entry.optString("sha256", "");
            String cacheKey = dexName + "|" + sha;
            byte[] cached = dexBytesCache.get(cacheKey);
            if (cached != null) {
                com.quanta.core.QuantaLog.d("QuantaDexLoader",
                    "[dexcache] bytes cache hit " + dexName);
                return cached;
            }
            boolean trusted = readyResult && dex.equals(readyBuild)
                && sha.equals(readyDexShas.get(dexName));
            if (!trusted && !verifyFile(dexDir(), dexName, entry)) {
                return null;
            }
            if (trusted) {
                com.quanta.core.QuantaLog.d("QuantaDexLoader",
                    "[dexcache] single-pass trust readiness " + dexName);
            }
            readyDexShas.put(dexName, sha);
            byte[] stored = Files.readAllBytes(new File(dexDir(), dexName).toPath());
            byte[] plain = decryptDexBytes(stored);
            if (plain != null) {
                String prefix = dexName + "|";
                for (String key : new ArrayList<String>(dexBytesCache.keySet())) {
                    if (key.startsWith(prefix) && !key.equals(cacheKey)) {
                        dexBytesCache.remove(key);
                    }
                }
                dexBytesCache.put(cacheKey, plain);
            }
            return plain;
        } catch (Throwable ex) {
            com.quanta.core.QuantaLog.e("QuantaDexLoader", "dexBytes: caught Throwable", ex);
            QuantaClient.e("[dexloader] stored dex bytes failed: " + ex);
            return null;
        }
    }

    public static boolean dexDecryptable() {
        return dexBytes("runtime.dex") != null;
    }

    static ClassLoader makeLoader(byte[] data, ClassLoader parent, boolean populateStrings) {
        try {
            ByteBuffer buf = ByteBuffer.wrap(data);
            ClassLoader loader = new InMemoryDexClassLoader(buf, parent);
            liveBuffers.put(loader, buf);
            if (populateStrings) {
                populateStrings(loader);
            }
            return loader;
        } catch (Throwable ex) {
            com.quanta.core.QuantaLog.e("QuantaDexLoader", "makeLoader: caught Throwable", ex);
            QuantaClient.d("dexloader: in-memory failed (" + ex + "), file fallback");
        }
        File tmp = null;
        try {
            tmp = File.createTempFile("quanta-", ".dex");
            FileOutputStream out = new FileOutputStream(tmp);
            out.write(data);
            out.close();
            ClassLoader loader = new DexClassLoader(
                tmp.getAbsolutePath(), tmp.getParent(), null, parent);
            if (populateStrings) {
                populateStrings(loader);
            }
            return loader;
        } catch (Throwable ex) {
            throw new RuntimeException(ex);
        } finally {
            if (tmp != null) {
                try {
                    tmp.delete();
                } catch (Throwable ignored) {
                    com.quanta.core.QuantaLog.e("QuantaDexLoader", "makeLoader: caught Throwable", ignored);
                }
            }
        }
    }

    static void populateStrings(ClassLoader loader) {
        try {
            Class<?> cls = loader.loadClass("com.quanta.core.QuantaStrings");
            Method method = cls.getMethod("setLanguage", String.class);
            method.invoke(null, language);
            stringsClass = cls;
        } catch (Throwable ex) {
            com.quanta.core.QuantaLog.e("QuantaDexLoader", "populateStrings: caught Throwable", ex);
            QuantaClient.e("[dexloader] set language failed: " + ex);
        }
    }

    public static void refreshStrings() {
        ClassLoader loader;
        synchronized (QuantaDexLoader.class) {
            loader = loaderCache.get("runtime.dex");
        }
        if (loader != null) {
            populateStrings(loader);
        }
    }

    public static Class stringsClass() {
        return stringsClass;
    }


    static String parentDex(String dexName) {
        if ("chat-features.dex".equals(dexName) || "bookmarks-privacy.dex".equals(dexName)
                || "menu.dex".equals(dexName) || "folders.dex".equals(dexName)
                || "plugins.dex".equals(dexName) || "permissions.dex".equals(dexName)) {
            return "runtime.dex";
        }
        if ("previews.dex".equals(dexName)) {
            return "chat-features.dex";
        }
        if ("settings.dex".equals(dexName)) {
            return "previews.dex";
        }
        if ("gates.dex".equals(dexName)) {
            return "permissions.dex";
        }
        return null;
    }

    static synchronized ClassLoader unionLoader(ClassLoader parentLoader) throws Exception {
        if (unionLoader != null) {
            return unionLoader;
        }
        String[] names = {"settings.dex", "chat-features.dex", "previews.dex",
            "menu.dex", "bookmarks-privacy.dex", "folders.dex", "plugins.dex",
            "gates.dex", "permissions.dex", "runtime.dex", "extras.dex"};
        unionLoader = new QuantaUnionLoader(assetLoader(), names, parentLoader);
        QuantaClient.i("[dexlazy] union loader ready, delegates load on demand");
        return unionLoader;
    }

    public static synchronized ClassLoader preloadDex(String dexName, ClassLoader parentLoader)
            throws Exception {
        pruneStaleDex();
        ClassLoader loader = loaderCache.get(dexName);
        if (loader != null) {
            return loader;
        }
        ClassLoader parent = parentLoader;
        String parentDex = parentDex(dexName);
        if ("hooks.dex".equals(dexName)) {
            parent = unionLoader(parentLoader);
        } else if (parentDex != null) {
            parent = preloadDex(parentDex, parentLoader);
        } else if ("runtime.dex".equals(dexName) || "extras.dex".equals(dexName)) {
            parent = assetLoader();
        }
        long startedAt = System.currentTimeMillis();
        byte[] raw = dexBytes(dexName);
        if (raw == null) {
            invalidateReady();
            throw new RuntimeException("dex not ready: " + dexName);
        }
        loader = makeLoader(raw, parent, "runtime.dex".equals(dexName));
        loaderCache.put(dexName, loader);
        QuantaClient.i("[dexlazy] loaded " + dexName + " " + raw.length + "B in "
            + (System.currentTimeMillis() - startedAt) + "ms");
        return loader;
    }

    public static synchronized Class loadClass(String dexName, String className,
            ClassLoader parentLoader) throws Exception {
        pruneStaleDex();
        String key = dexName + "\n" + className;
        Class cls = classCache.get(key);
        if (cls != null) {
            return cls;
        }
        ClassLoader loader = preloadDex(dexName, parentLoader);
        cls = loader.loadClass(className);
        classCache.put(key, cls);
        return cls;
    }

    public static String loadedDexNames() {
        List<String> names = new ArrayList<String>();
        names.add("core.dex");
        synchronized (QuantaDexLoader.class) {
            for (String key : classCache.keySet()) {
                String dexName = key.split("\n", 2)[0];
                if (!names.contains(dexName)) {
                    names.add(dexName);
                }
            }
        }
        Collections.sort(names);
        return new JSONArray(names).toString();
    }

    public static boolean teardownDexClass(String dexName, String className,
            String methodName) {
        ClassLoader loader;
        synchronized (QuantaDexLoader.class) {
            loader = loaderCache.get(dexName);
        }
        if (loader == null) {
            QuantaClient.i("[memory] teardown skip unloaded " + dexName
                + " " + className);
            return false;
        }
        try {
            Class<?> cls = loader.loadClass(className);
            cls.getMethod(methodName).invoke(null);
            QuantaClient.i("[memory] teardown ok " + dexName + " " + className
                + "." + methodName + " gen=" + dexGeneration);
            return true;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaDexLoader",
                "teardownDexClass failed " + className, t);
            return false;
        }
    }

    public static boolean hasLoadedClass(String dexName, String className) {
        synchronized (QuantaDexLoader.class) {
            return classCache.containsKey(dexName + "\n" + className);
        }
    }

    private static byte[] dexKey() {
        int[] masked = new int[]{200, 122, 120, 63, 171, 78, 238, 184, 40, 98, 232, 121, 241, 224, 188, 10, 148, 60, 68, 146, 118, 94, 80, 99, 136, 55, 174, 208, 110, 198, 175, 216};
        byte[] key = new byte[masked.length];
        for (int i = 0; i < masked.length; i++) {
            key[i] = (byte) (masked[i] ^ 0xA5);
        }
        return key;
    }

    static byte[] decryptDexBytes(byte[] data) {
        try {
            if (data == null || data.length <= 12) return null;
            javax.crypto.Cipher cipher =
                javax.crypto.Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(javax.crypto.Cipher.DECRYPT_MODE,
                new javax.crypto.spec.SecretKeySpec(dexKey(), "AES"),
                new javax.crypto.spec.GCMParameterSpec(128, data, 0, 12));
            return cipher.doFinal(data, 12, data.length - 12);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaDexLoader", "decrypt failed", t);
            return null;
        }
    }

    static byte[] encryptDexBytes(byte[] data) {
        if (data == null) return null;
        try {
            byte[] key = dexKey();
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(key);
            byte[] nonceHash = digest.digest(data);
            byte[] nonce = new byte[12];
            System.arraycopy(nonceHash, 0, nonce, 0, 12);
            javax.crypto.Cipher cipher =
                javax.crypto.Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(javax.crypto.Cipher.ENCRYPT_MODE,
                new javax.crypto.spec.SecretKeySpec(key, "AES"),
                new javax.crypto.spec.GCMParameterSpec(128, nonce));
            byte[] cipherText = cipher.doFinal(data);
            byte[] out = new byte[12 + cipherText.length];
            System.arraycopy(nonce, 0, out, 0, 12);
            System.arraycopy(cipherText, 0, out, 12, cipherText.length);
            return out;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaDexLoader", "encrypt failed", t);
            QuantaClient.e("[dexstore] patch encrypt failed: " + t);
            return null;
        }
    }

    static String sha256Hex(byte[] data) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(data);
            StringBuilder out = new StringBuilder();
            for (byte b : hash) {
                out.append(String.format("%02x", b & 0xff));
            }
            return out.toString();
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaDexLoader", "sha256 failed", t);
            return null;
        }
    }

    static boolean verifyEd25519(byte[] dex, byte[] signature) {
        if (dex == null || signature == null || signature.length != 64) {
            com.quanta.core.QuantaLog.w("QuantaDexLoader",
                "signature check path=none result=false reason=bad-input");
            return false;
        }
        byte[] raw = Base64.decode(K2, Base64.DEFAULT);
        try {
            byte[] prefix = {0x30, 0x2a, 0x30, 0x05, 0x06, 0x03,
                0x2b, 0x65, 0x70, 0x03, 0x21, 0x00};
            byte[] spki = new byte[prefix.length + raw.length];
            System.arraycopy(prefix, 0, spki, 0, prefix.length);
            System.arraycopy(raw, 0, spki, prefix.length, raw.length);
            boolean providerSeen = false;
            for (Provider provider : Security.getProviders()) {
                if ("AndroidKeyStore".equals(provider.getName())
                        || provider.getService("KeyFactory", "Ed25519") == null) {
                    continue;
                }
                providerSeen = true;
                try {
                    PublicKey key = KeyFactory.getInstance("Ed25519", provider)
                        .generatePublic(new X509EncodedKeySpec(spki));
                    Signature verifier;
                    try {
                        verifier = Signature.getInstance("Ed25519", provider);
                    } catch (NoSuchAlgorithmException e) {
                        verifier = Signature.getInstance("Ed25519");
                    }
                    verifier.initVerify(key);
                    verifier.update(dex);
                    boolean ok = verifier.verify(signature);
                    com.quanta.core.QuantaLog.i("QuantaDexLoader",
                        "signature check path=provider result=" + ok);
                    return ok;
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.w("QuantaDexLoader",
                        "signature check path=provider result=error reason="
                            + t.getClass().getSimpleName());
                }
            }
            boolean ok = verifyEd25519Pure(raw, dex, signature);
            com.quanta.core.QuantaLog.i("QuantaDexLoader",
                "signature check path=pure result=" + ok + " reason="
                    + (providerSeen ? "provider-failed" : "provider-absent"));
            return ok;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaDexLoader", "signature check failed", t);
            return false;
        }
    }

    private static final BigInteger ED_P = BigInteger.ONE.shiftLeft(255)
        .subtract(BigInteger.valueOf(19));
    private static final BigInteger ED_L = BigInteger.ONE.shiftLeft(252)
        .add(new BigInteger("27742317777372353535851937790883648493"));
    private static final BigInteger ED_D = new BigInteger(
        "37095705934669439343138083508754565189542113879843219016388785533085940283555");
    private static final BigInteger ED_I = new BigInteger(
        "19681161376707505956807079304988542015446066515923890162744021073123829784752");

    static boolean verifyEd25519Pure(byte[] key, byte[] msg, byte[] signature) {
        try {
            if (key == null || key.length != 32 || msg == null
                    || signature == null || signature.length != 64) {
                return false;
            }
            byte[] rEnc = new byte[32];
            System.arraycopy(signature, 0, rEnc, 0, 32);
            BigInteger s = edInt(signature, 32, 32);
            if (s.compareTo(ED_L) >= 0) {
                return false;
            }
            BigInteger[] a = edDecode(key);
            BigInteger[] r = edDecode(rEnc);
            byte[] baseEnc = new byte[32];
            baseEnc[0] = 0x58;
            for (int i = 1; i < 32; i++) {
                baseEnc[i] = 0x66;
            }
            BigInteger[] base = edDecode(baseEnc);
            if (a == null || r == null || base == null
                    || edSmallOrder(a) || edSmallOrder(r)) {
                return false;
            }
            MessageDigest sha = MessageDigest.getInstance("SHA-512");
            sha.update(rEnc);
            sha.update(key);
            byte[] hash = sha.digest(msg);
            BigInteger k = edInt(hash, 0, 64).mod(ED_L);
            BigInteger[] left = edMul(base, s);
            BigInteger[] right = edAdd(r, edMul(a, k));
            return left[0].multiply(right[3]).mod(ED_P)
                    .equals(right[0].multiply(left[3]).mod(ED_P))
                && left[1].multiply(right[3]).mod(ED_P)
                    .equals(right[1].multiply(left[3]).mod(ED_P));
        } catch (Throwable t) {
            return false;
        }
    }

    private static BigInteger edInt(byte[] bytes, int offset, int length) {
        byte[] reversed = new byte[length + 1];
        for (int i = 0; i < length; i++) {
            reversed[length - i] = bytes[offset + i];
        }
        return new BigInteger(reversed);
    }

    private static BigInteger[] edDecode(byte[] enc) {
        BigInteger y = edInt(enc, 0, 32).clearBit(255);
        if (y.compareTo(ED_P) >= 0) {
            return null;
        }
        boolean xSign = (enc[31] & 0x80) != 0;
        BigInteger y2 = y.multiply(y).mod(ED_P);
        BigInteger xx = y2.subtract(BigInteger.ONE)
            .multiply(ED_D.multiply(y2).add(BigInteger.ONE).modInverse(ED_P))
            .mod(ED_P);
        BigInteger x = xx.modPow(ED_P.add(BigInteger.valueOf(3))
            .shiftRight(3), ED_P);
        if (!x.multiply(x).mod(ED_P).equals(xx)) {
            x = x.multiply(ED_I).mod(ED_P);
        }
        if (!x.multiply(x).mod(ED_P).equals(xx)
                || (x.signum() == 0 && xSign)) {
            return null;
        }
        if (x.testBit(0) != xSign) {
            x = ED_P.subtract(x);
        }
        return new BigInteger[]{x, y, x.multiply(y).mod(ED_P), BigInteger.ONE};
    }

    private static boolean edSmallOrder(BigInteger[] point) {
        BigInteger[] p = edDouble(edDouble(edDouble(point)));
        return p[0].signum() == 0 && p[1].equals(p[3]);
    }

    private static BigInteger edMod(BigInteger value) {
        BigInteger result = value.mod(ED_P);
        return result;
    }

    private static BigInteger[] edAdd(BigInteger[] p, BigInteger[] q) {
        BigInteger a = edMod(p[1].subtract(p[0]).multiply(q[1].subtract(q[0])));
        BigInteger b = edMod(p[1].add(p[0]).multiply(q[1].add(q[0])));
        BigInteger c = edMod(ED_D.multiply(p[2]).multiply(q[2])
            .shiftLeft(1));
        BigInteger d = edMod(p[3].multiply(q[3]).shiftLeft(1));
        BigInteger e = b.subtract(a);
        BigInteger f = d.subtract(c);
        BigInteger g = d.add(c);
        BigInteger h = b.add(a);
        return new BigInteger[]{edMod(e.multiply(f)), edMod(g.multiply(h)),
            edMod(e.multiply(h)), edMod(f.multiply(g))};
    }

    private static BigInteger[] edDouble(BigInteger[] p) {
        BigInteger a = edMod(p[0].multiply(p[0]));
        BigInteger b = edMod(p[1].multiply(p[1]));
        BigInteger c = edMod(p[3].multiply(p[3]).shiftLeft(1));
        BigInteger d = a.negate();
        BigInteger e = edMod(p[0].add(p[1]).multiply(p[0].add(p[1]))
            .subtract(a).subtract(b));
        BigInteger g = d.add(b);
        BigInteger f = g.subtract(c);
        BigInteger h = d.subtract(b);
        return new BigInteger[]{edMod(e.multiply(f)), edMod(g.multiply(h)),
            edMod(e.multiply(h)), edMod(f.multiply(g))};
    }

    private static BigInteger[] edMul(BigInteger[] point, BigInteger scalar) {
        BigInteger[] result = {BigInteger.ZERO, BigInteger.ONE,
            BigInteger.ZERO, BigInteger.ONE};
        BigInteger[] addend = point;
        for (int i = 0; i < 256; i++) {
            if (scalar.testBit(i)) {
                result = edAdd(result, addend);
            }
            addend = edDouble(addend);
        }
        return result;
    }

    static Context activityContext(Object fragment) {
        try {
            if (fragment != null) {
                Object activity = fragment.getClass().getMethod("getParentActivity").invoke(fragment);
                if (activity instanceof Context) {
                    return (Context) activity;
                }
                Object ctx = fragment.getClass().getMethod("getContext").invoke(fragment);
                if (ctx instanceof Context) {
                    return (Context) ctx;
                }
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaDexLoader", "activityContext failed", t);
        }
        return appContext();
    }

    static Context appContext() {
        try {
            Class<?> loader = Class.forName("org.telegram.messenger.ApplicationLoader");
            Object ctx = loader.getField("applicationContext").get(null);
            if (ctx instanceof Context) {
                return (Context) ctx;
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaDexLoader", "appContext failed", t);
        }
        return null;
    }

    static Object lastFragment() {
        try {
            return Class.forName("org.telegram.ui.LaunchActivity")
                .getMethod("getLastFragment").invoke(null);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaDexLoader", "lastFragment failed", t);
            return null;
        }
    }
}
