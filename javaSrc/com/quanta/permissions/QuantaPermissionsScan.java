package com.quanta.permissions;

import com.quanta.core.QuantaClient;
import com.quanta.core.QuantaLog;


import android.content.Context;


import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class QuantaPermissionsScan {

    private static final Map<String, String> STATEMENT_PERMS =
        new HashMap<String, String>();
    private static final Map<String, List<String[]>> scanCache =
        new ConcurrentHashMap<String, List<String[]>>();
    private static final Map<String, Object[]> inflight =
        new ConcurrentHashMap<String, Object[]>();
    private static final Map<String, Object[]> sigMemo =
        new ConcurrentHashMap<String, Object[]>();
    private static volatile boolean cacheLoaded = false;
    private static volatile Thread saveTimer = null;
    private static final int ENGINE_TIMEOUT_SECONDS = 60;
    private static final ExecutorService v2Executor = new ThreadPoolExecutor(
        2, 2, 60, TimeUnit.SECONDS, new LinkedBlockingQueue<Runnable>());
    private static final Map<String, Future<?>> v2Inflight =
        new ConcurrentHashMap<String, Future<?>>();
    private static final Map<String, List<AnalysisCallback>> v2Callbacks =
        new ConcurrentHashMap<String, List<AnalysisCallback>>();
    private static final Map<String, Future<?>> trackedJobs =
        new ConcurrentHashMap<String, Future<?>>();
    private static volatile int scanGeneration;
    private static volatile int saveOwner;
    private static volatile Method cachedReportMethod;
    private static volatile boolean cachedReportMissing;

    private static boolean scanCurrent(int gen, int clientGen) {
        return gen == scanGeneration && QuantaClient.lifecycleCurrent(clientGen);
    }

    private static Future<?> trackJob(String key, Future<?> future) {
        Future<?> previous = trackedJobs.put(key, future);
        if (previous != null && previous != future && !previous.isDone()) {
            previous.cancel(true);
            logI("[permissions] tracked job replaced key=" + key);
        }
        return future;
    }

    private static void untrackJob(String key, Future<?> future) {
        if (future == null || !trackedJobs.remove(key, future)) {
            logI("[permissions] tracked job stale finish kept key=" + key);
        }
    }
    private static final Map<String, Object[]> failCache =
        new ConcurrentHashMap<String, Object[]>();
    private static final long FAIL_TTL_MS = 24L * 60 * 60 * 1000;
    private static volatile boolean analyserUnavailable = false;
    private static final java.util.concurrent.atomic.AtomicInteger
        breakerSkipped = new java.util.concurrent.atomic.AtomicInteger();
    private static final java.util.concurrent.atomic.AtomicInteger
        negativeSkipped = new java.util.concurrent.atomic.AtomicInteger();

    static {
        ((ThreadPoolExecutor) v2Executor).allowCoreThreadTimeOut(true);
        STATEMENT_PERMS.put("network", QuantaPermissions.NETWORK);
        STATEMENT_PERMS.put("webview_bridge", QuantaPermissions.NETWORK);
        STATEMENT_PERMS.put("device_id_upload", QuantaPermissions.NETWORK);
        STATEMENT_PERMS.put("traffic_interception", QuantaPermissions.NETWORK);
        STATEMENT_PERMS.put("files", QuantaPermissions.FILES);
        STATEMENT_PERMS.put("telegram_files", QuantaPermissions.FILES);
        STATEMENT_PERMS.put("exfiltrate_files", QuantaPermissions.FILES);
        STATEMENT_PERMS.put("media_library", QuantaPermissions.FILES);
        STATEMENT_PERMS.put("messages_read", QuantaPermissions.MESSAGES_READ);
        STATEMENT_PERMS.put("exfiltrate_messages", QuantaPermissions.MESSAGES_READ);
        STATEMENT_PERMS.put("telegram_leak", QuantaPermissions.MESSAGES_READ);
        STATEMENT_PERMS.put("contacts", QuantaPermissions.MESSAGES_READ);
        STATEMENT_PERMS.put("typed_text", QuantaPermissions.MESSAGES_READ);
        STATEMENT_PERMS.put("notifications", QuantaPermissions.MESSAGES_READ);
        STATEMENT_PERMS.put("session_data", QuantaPermissions.MESSAGES_READ);
        STATEMENT_PERMS.put("telegram_api", QuantaPermissions.MESSAGES_READ);
        STATEMENT_PERMS.put("sensitive_requests", QuantaPermissions.MESSAGES_READ);
        STATEMENT_PERMS.put("intercepts_requests", QuantaPermissions.MESSAGES_READ);
        STATEMENT_PERMS.put("session_via_telegram", QuantaPermissions.MESSAGES_READ);
        STATEMENT_PERMS.put("messages_send", QuantaPermissions.MESSAGES_SEND);
        STATEMENT_PERMS.put("messages_delete", QuantaPermissions.MESSAGES_SEND);
        STATEMENT_PERMS.put("forward_messages", QuantaPermissions.MESSAGES_SEND);
        STATEMENT_PERMS.put("java_hooks", QuantaPermissions.HOOKS);
        STATEMENT_PERMS.put("intents", QuantaPermissions.INTENTS);
        STATEMENT_PERMS.put("native_code", QuantaPermissions.NATIVE);
    }

    private QuantaPermissionsScan() {
    }

    public interface AnalysisCallback {
        void done(String signature, int[] result, int status,
            String message, long elapsedMs, boolean skipped);
    }

    public static boolean analyserUnavailable() {
        return analyserUnavailable;
    }

    private static boolean tripBreaker() {
        synchronized (QuantaPermissionsScan.class) {
            if (analyserUnavailable) {
                return false;
            }
            analyserUnavailable = true;
            return true;
        }
    }

    private static void clearBreaker(String trigger) {
        synchronized (QuantaPermissionsScan.class) {
            if (!analyserUnavailable) {
                return;
            }
            analyserUnavailable = false;
        }
        logI("[permissions] analyser unavailable breaker cleared trigger="
            + trigger + " skipped=" + breakerSkipped.getAndSet(0));
    }

    public static void clearBreakerForPage() {
        clearBreaker("page");
    }

    public static void noteBreakerSkip(String trigger) {
        int skipped = breakerSkipped.incrementAndGet();
        if (skipped == 1) {
            logI("[permissions] analyser unavailable status=1"
                + " background scans skipped this session skipped="
                + skipped + " trigger=" + trigger
                + " further skips silent");
        }
    }

    private static String failKey(String pid, String signature) {
        return pid + "\n" + signature;
    }

    private static void recordFailure(String pid, String signature,
            int status) {
        if (pid == null || signature == null) {
            return;
        }
        scanCacheLoad();
        failCache.put(failKey(pid, signature),
            new Object[]{status, System.currentTimeMillis()});
        scheduleScanSave();
    }

    private static Object[] freshFailure(String pid, String signature) {
        scanCacheLoad();
        Object[] failure = failCache.get(failKey(pid, signature));
        if (failure == null
                || System.currentTimeMillis() - (Long) failure[1]
                    >= FAIL_TTL_MS) {
            return null;
        }
        return failure;
    }

    private static void clearFailure(String pid, String signature) {
        if (pid != null && signature != null
                && failCache.remove(failKey(pid, signature)) != null) {
            scheduleScanSave();
        }
    }

    public interface SignatureCallback {
        void done(String signature);
    }

    public static String statementPerm(String statementId) {
        return STATEMENT_PERMS.get(statementId);
    }

    private static void logI(String msg) {
        QuantaLog.i("permissions", msg);
    }

    private static void logE(String msg) {
        QuantaLog.e("permissions", msg);
    }

    private static void logW(String msg) {
        QuantaLog.w("permissions", msg);
    }

    private static void logD(String msg) {
        QuantaLog.d("permissions", msg);
    }

    private static List<File> scanFiles(File path) {
        List<File> out = new ArrayList<File>();
        if (path.isDirectory()) {
            if (!"__pycache__".equals(path.getName())) {
                collect(path, out);
            }
        } else if (path.isFile() && !path.getPath().contains(
                File.separator + "__pycache__" + File.separator)
                && !path.getName().endsWith(".pyc")) {
            out.add(path);
        }
        return out;
    }

    private static void collect(File dir, List<File> out) {
        File[] files = dir.listFiles();
        if (files == null) {
            return;
        }
        for (File file : files) {
            if (file.isDirectory()) {
                if (!"__pycache__".equals(file.getName())) {
                    collect(file, out);
                }
            } else if (file.isFile()
                    && !file.getName().endsWith(".pyc")) {
                out.add(file);
            }
        }
    }

    private static String statKey(File path, List<File> files) {
        List<String> parts = new ArrayList<String>();
        for (File file : files) {
            String rel = path.isDirectory()
                ? path.toURI().relativize(file.toURI()).getPath() : file.getName();
            parts.add(rel + ":" + file.length() + ":" + file.lastModified());
        }
        Collections.sort(parts);
        StringBuilder out = new StringBuilder();
        for (String part : parts) {
            out.append(part).append(";");
        }
        return out.toString();
    }

    public static String scanSignature(String pathText) {
        return hashSignature(pathText);
    }

    private static Context appContext() {
        try {
            Class<?> loader = Class.forName("org.telegram.messenger.ApplicationLoader");
            Object ctx = loader.getField("applicationContext").get(null);
            return ctx instanceof Context ? (Context) ctx : null;
        } catch (Throwable t) {
            QuantaLog.e("QuantaPermissionsScan", "appContext failed", t);
            return null;
        }
    }

    private static File scanCachePath() {
        try {
            Class<?> loader = Class.forName("org.telegram.messenger.ApplicationLoader");
            Object fixed = loader.getMethod("getFilesDirFixed").invoke(null);
            if (fixed instanceof File) {
                return new File(new File((File) fixed, "quanta"), "scan_cache.json");
            }
        } catch (Throwable ignored) {
            QuantaLog.e("QuantaPermissionsScan", "getFilesDirFixed failed", ignored);
        }
        Context ctx = appContext();
        if (ctx == null) {
            return null;
        }
        return new File(new File(ctx.getFilesDir(), "quanta"), "scan_cache.json");
    }

    private static String sigKey(String path, String signature) {
        return path + "\n" + signature;
    }

    private static String signatureFromJson(JSONArray sig) {
        try {
            if (sig.length() > 0 && sig.optJSONArray(0) != null) {
                StringBuilder out = new StringBuilder();
                for (int idx = 0; idx < sig.length(); idx++) {
                    JSONArray entry = sig.optJSONArray(idx);
                    if (entry == null || entry.length() != 3) {
                        return null;
                    }
                    if (out.length() > 0) {
                        out.append(";");
                    }
                    out.append(entry.optString(0)).append(":")
                        .append(entry.optLong(1)).append(":")
                        .append(entry.optString(2));
                }
                return out.toString();
            }
            if (sig.length() == 2) {
                return ("v2".equals(sig.optString(0)) ? "v2" : sig.optLong(0)) + ":" + sig.optString(1);
            }
        } catch (Throwable t) {
            QuantaLog.e("QuantaPermissionsScan", "signatureFromJson failed", t);
        }
        return null;
    }

    private static JSONArray signatureToJson(String signature) throws Exception {
        String[] entries = signature.split(";");
        if (entries.length == 1 && entries[0].split(":", -1).length == 2) {
            String[] parts = entries[0].split(":", -1);
            JSONArray sig = new JSONArray();
            sig.put("v2".equals(parts[0]) ? parts[0] : Long.parseLong(parts[0]));
            sig.put(parts[1]);
            return sig;
        }
        JSONArray sig = new JSONArray();
        for (String entry : entries) {
            int last = entry.lastIndexOf(':');
            int mid = last < 0 ? -1 : entry.lastIndexOf(':', last - 1);
            if (mid < 0) {
                continue;
            }
            JSONArray row = new JSONArray();
            row.put(entry.substring(0, mid));
            row.put(Long.parseLong(entry.substring(mid + 1, last)));
            row.put(entry.substring(last + 1));
            sig.put(row);
        }
        return sig;
    }

    private static synchronized void scanCacheLoad() {
        if (cacheLoaded) {
            return;
        }
        try {
            File path = scanCachePath();
            if (path == null || !path.exists()) {
                return;
            }
            StringBuilder text = new StringBuilder();
            BufferedReader reader = new BufferedReader(new InputStreamReader(
                new FileInputStream(path), "UTF-8"));
            try {
                char[] buffer = new char[8192];
                int read;
                while ((read = reader.read(buffer)) > 0) {
                    text.append(buffer, 0, read);
                }
            } finally {
                reader.close();
            }
            JSONObject data = new JSONObject(text.toString());
            JSONArray failures = data.optJSONArray("failures");
            if (failures != null) {
                long now = System.currentTimeMillis();
                for (int idx = 0; idx < failures.length(); idx++) {
                    JSONObject failure = failures.optJSONObject(idx);
                    if (failure == null) {
                        continue;
                    }
                    String failPid = failure.optString("pid", null);
                    String failSig = failure.optString("sig", null);
                    long failAt = failure.optLong("at", 0);
                    if (failPid != null && failSig != null && failAt > 0
                            && now - failAt < FAIL_TTL_MS) {
                        failCache.put(failKey(failPid, failSig),
                            new Object[]{failure.optInt("status", -1),
                                failAt});
                    }
                }
            }
            JSONArray entries = data.optJSONArray("entries");
            if (entries == null) {
                return;
            }
            int loaded = 0;
            for (int idx = 0; idx < entries.length(); idx++) {
                JSONObject entry = entries.optJSONObject(idx);
                if (entry == null) {
                    continue;
                }
                String entryPath = entry.optString("path", null);
                JSONArray sig = entry.optJSONArray("sig");
                JSONArray rows = entry.optJSONArray("rows");
                if (entryPath == null || sig == null || rows == null) {
                    continue;
                }
                String signature = signatureFromJson(sig);
                if (signature != null) {
                    signature = signature.replaceAll("\\|a\\d+$", "");
                }
                if (signature == null) {
                    continue;
                }
                List<String[]> parsed = new ArrayList<String[]>();
                for (int rowIdx = 0; rowIdx < rows.length(); rowIdx++) {
                    JSONArray row = rows.optJSONArray(rowIdx);
                    if (row != null && row.length() == 4) {
                        parsed.add(new String[]{row.optString(0),
                            String.valueOf(row.optInt(1)), row.optString(2),
                            row.optString(3)});
                    }
                }
                scanCache.put(sigKey(entryPath, signature), parsed);
                loaded++;
            }
        } catch (Throwable t) {
            QuantaLog.e("QuantaPermissionsScan", "scan cache load failed", t);
            logE("[permissions] scan cache load failed, starting empty: " + t);
        } finally {
            cacheLoaded = true;
        }
    }

    private static synchronized void scanCacheSave(int gen, int clientGen) {
        if (!cacheLoaded || !scanCurrent(gen, clientGen)) {
            logI("[permissions] scan cache save stale skipped gen=" + gen);
            return;
        }
        try {
            File path = scanCachePath();
            if (path == null) {
                return;
            }
            JSONArray entries = new JSONArray();
            for (Map.Entry<String, List<String[]>> item : scanCache.entrySet()) {
                String[] key = item.getKey().split("\n", 2);
                JSONObject entry = new JSONObject();
                entry.put("path", key[0]);
                entry.put("sig", signatureToJson(key[1].replaceAll("\\|a\\d+$", "")));
                JSONArray rows = new JSONArray();
                for (String[] row : item.getValue()) {
                    JSONArray parsed = new JSONArray();
                    parsed.put(row[0]);
                    parsed.put(Integer.parseInt(row[1]));
                    parsed.put(row[2]);
                    parsed.put(row[3]);
                    rows.put(parsed);
                }
                entry.put("rows", rows);
                entries.put(entry);
            }
            JSONArray failures = new JSONArray();
            long now = System.currentTimeMillis();
            for (Map.Entry<String, Object[]> item : failCache.entrySet()) {
                if (now - (Long) item.getValue()[1] >= FAIL_TTL_MS) {
                    failCache.remove(item.getKey());
                    continue;
                }
                String[] key = item.getKey().split("\n", 2);
                JSONObject failure = new JSONObject();
                failure.put("pid", key[0]);
                failure.put("sig", key[1]);
                failure.put("status", item.getValue()[0]);
                failure.put("at", item.getValue()[1]);
                failures.put(failure);
            }
            JSONObject data = new JSONObject();
            data.put("entries", entries);
            data.put("failures", failures);
            File parent = path.getParentFile();
            if (parent != null) {
                parent.mkdirs();
            }
            File tmp = new File(path.getPath() + "." + gen + "-" + clientGen + ".tmp");
            FileOutputStream out = new FileOutputStream(tmp);
            try {
                out.write(data.toString().getBytes("UTF-8"));
            } finally {
                out.close();
            }
            if (!scanCurrent(gen, clientGen)) {
                tmp.delete();
                logI("[permissions] scan cache save replace stale skipped gen=" + gen);
                return;
            }
            Files.move(tmp.toPath(), path.toPath(),
                StandardCopyOption.REPLACE_EXISTING);
            logI("[permissions] scan cache saved: " + entries.length()
                + " entries failures=" + failures.length() + " @ " + path);
        } catch (Throwable t) {
            QuantaLog.e("QuantaPermissionsScan", "scan cache save failed", t);
            logE("[permissions] scan cache save failed: " + t);
        }
    }

    private static void scheduleScanSave() {
        final int gen = scanGeneration;
        final int clientGen = QuantaClient.lifecycleGeneration();
        synchronized (QuantaPermissionsScan.class) {
            if (saveTimer != null && saveTimer.isAlive()
                    && saveOwner == gen) {
                return;
            }
            saveOwner = gen;
            saveTimer = QuantaClient.newThread(new Runnable() {
                public void run() {
                    try {
                        Thread.sleep(500);
                    } catch (InterruptedException interrupted) {
                        logI("[permissions] scan cache save cancelled gen=" + gen);
                        return;
                    }
                    if (scanCurrent(gen, clientGen)) {
                        scanCacheSave(gen, clientGen);
                    } else {
                        logI("[permissions] scan cache save stale skipped gen=" + gen);
                    }
                }
            }, "QuantaPermScan-save");
            saveTimer.setDaemon(true);
            saveTimer.start();
        }
    }

    private static void scanCachePut(String key, List<String[]> rows) {
        if (scanCache.size() > 512) scanCache.clear();
        scanCache.put(key, new ArrayList<String[]>(rows));
        String path = key.split("\n", 2)[0];
        for (String oldKey : new ArrayList<String>(scanCache.keySet())) {
            if (!oldKey.equals(key) && oldKey.startsWith(path + "\n")) {
                scanCache.remove(oldKey);
            }
        }
        scheduleScanSave();
    }

    private static Set<String> rowsToNeeds(List<String[]> rows) {
        Set<String> needs = new HashSet<String>();
        for (String[] row : rows) {
            String perm = STATEMENT_PERMS.get(row[0]);
            if (perm != null) {
                needs.add(perm);
            }
        }
        return needs;
    }

    private static String needsCsv(Set<String> needs) {
        List<String> sorted = new ArrayList<String>(needs);
        Collections.sort(sorted);
        StringBuilder out = new StringBuilder();
        for (String need : sorted) {
            if (out.length() > 0) {
                out.append(",");
            }
            out.append(need);
        }
        return out.toString();
    }

    private static Object callAny(Object target, String name, Object... args)
            throws Exception {
        Class<?> type = target instanceof Class ? (Class<?>) target : target.getClass();
        for (Method method : type.getMethods()) {
            if (method.getName().equals(name)
                    && method.getParameterTypes().length == args.length) {
                method.setAccessible(true);
                return method.invoke(target instanceof Class ? null : target, args);
            }
        }
        for (Method method : type.getDeclaredMethods()) {
            if (method.getName().equals(name)
                    && method.getParameterTypes().length == args.length) {
                method.setAccessible(true);
                return method.invoke(target instanceof Class ? null : target, args);
            }
        }
        throw new NoSuchMethodException(type.getName() + "." + name);
    }

    private static Object bundledCatalog(Object companion) throws Exception {
        try {
            Field bundled = companion.getClass().getDeclaredField("bundled");
            bundled.setAccessible(true);
            return bundled.get(companion);
        } catch (NoSuchFieldException absent) {
            for (Method method : companion.getClass().getMethods()) {
                if ((method.getName().equals("getBundled")
                        || method.getName().startsWith("getBundled$"))
                        && method.getParameterTypes().length == 0) {
                    method.setAccessible(true);
                    return method.invoke(companion);
                }
            }
            throw absent;
        }
    }

    private static Object[] engineReportRows(Object result) {
        try {
            if (result == null) {
                return new Object[]{null, -1, "no-result"};
            }
            Object status = callAny(result, "getStatus");
            Object message = null;
            try {
                message = callAny(result, "getMessage");
            } catch (Throwable ignored) {
            }
            int code = status instanceof Number
                ? ((Number) status).intValue() : -1;
            if (code != 0) {
                return new Object[]{null, code,
                    message == null ? "" : String.valueOf(message)};
            }
            List<String[]> rows = reportRows(callAny(result, "getReport"));
            return new Object[]{rows, 0,
                rows == null ? "report-null"
                    : message == null ? "" : String.valueOf(message)};
        } catch (Throwable t) {
            QuantaLog.e("QuantaPermissionsScan", "engine report parse failed", t);
            logE("[permissions] engine report parse failed: " + t);
            return new Object[]{null, -1, "parse-failed: " + t};
        }
    }

    private static List<String[]> reportRows(Object report) {
        try {
            if (report == null) {
                logW("[permissions] engine analysis done but report is None");
                return null;
            }
            Object catalog = null;
            try {
                catalog = callAny(report, "getCatalog");
            } catch (Throwable ignored) {
            }
            if (catalog == null) {
                try {
                    Class<?> catalogClass = Class.forName(
                        "com.exteragram.messenger.plugins.analyzer.AnalysisCatalog");
                    Field companion = catalogClass.getField("Companion");
                    catalog = bundledCatalog(companion.get(null));
                } catch (Throwable ignored) {
                }
            }
            Object statements = callAny(report, "getStatements");
            int size = ((Number) callAny(statements, "size")).intValue();
            List<String[]> rows = new ArrayList<String[]>();
            for (int idx = 0; idx < size; idx++) {
                Object stmt = callAny(statements, "get", idx);
                String name;
                String desc;
                if (catalog != null) {
                    try {
                        name = String.valueOf(callAny(catalog, "name", stmt));
                        desc = String.valueOf(callAny(catalog, "description", stmt));
                    } catch (Throwable ignored) {
                        name = String.valueOf(callAny(stmt, "getTitle"));
                        desc = "";
                    }
                } else {
                    name = String.valueOf(callAny(stmt, "getTitle"));
                    desc = "";
                }
                rows.add(new String[]{String.valueOf(callAny(stmt, "getId")),
                    String.valueOf(((Number) callAny(stmt, "getSeverity")).intValue()),
                    name, desc});
            }
            return rows;
        } catch (Throwable t) {
            QuantaLog.e("QuantaPermissionsScan", "engine report parse failed", t);
            logE("[permissions] engine report parse failed: " + t);
            return null;
        }
    }

    private static String zipPluginDir(File path) {
        try {
            Context ctx = appContext();
            if (ctx == null) {
                return null;
            }
            File cacheDir = ctx.getExternalCacheDir();
            if (cacheDir == null) {
                cacheDir = ctx.getCacheDir();
            }
            File outFile = new File(cacheDir,
                "quanta-scan-" + path.getName() + ".elyx");
            ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(outFile));
            try {
                zip.setLevel(java.util.zip.Deflater.DEFAULT_COMPRESSION);
                for (File file : scanFiles(path)) {
                    String rel = path.toURI().relativize(file.toURI()).getPath();
                    zip.putNextEntry(new ZipEntry(rel));
                    InputStream input = new FileInputStream(file);
                    try {
                        byte[] buffer = new byte[65536];
                        int read;
                        while ((read = input.read(buffer)) > 0) {
                            zip.write(buffer, 0, read);
                        }
                    } finally {
                        input.close();
                    }
                    zip.closeEntry();
                }
            } finally {
                zip.close();
            }
            return outFile.getPath();
        } catch (Throwable t) {
            QuantaLog.e("QuantaPermissionsScan", "zipPluginDir failed", t);
            return null;
        }
    }

    private static Object[] outcome(String needs, int status,
            String message, long startedAt, boolean skipped) {
        return new Object[]{needs, status, message,
            System.currentTimeMillis() - startedAt, skipped};
    }

    private static Object[] engineAnalysisOutcome(String pid,
            String pathText, String signature, int level, String trigger) {
        boolean explicit = level >= 2;
        long startedAt = System.currentTimeMillis();
        if (pid == null || pid.isEmpty() || pathText == null
                || !new File(pathText).exists()) {
            logD("[permissions] engine analysis skipped, no file for " + pid
                + ": " + pathText);
            return outcome(null, -4, "no-file", startedAt, false);
        }
        File path = new File(pathText);
        scanCacheLoad();
        if (signature == null) {
            signature = scanSignature(pathText);
        }
        if (signature == null) {
            logD("[permissions] engine analysis skipped, no signature for "
                + pid);
            return outcome(null, -4, "no-signature", startedAt, false);
        }
        String key = sigKey(pathText, signature);
        List<String[]> cached = scanCache.get(key);
        if (cached != null) {
            clearFailure(pid, signature);
            return outcome(needsCsv(rowsToNeeds(cached)), 0, "cache",
                startedAt, false);
        }
        if (!explicit && analyserUnavailable) {
            noteBreakerSkip(trigger);
            return outcome(null, 1, "analyser-unavailable-skipped",
                startedAt, true);
        }
        if (explicit) {
            clearBreaker(trigger);
        }
        String analysisPath = pathText;
        if (path.isDirectory()) {
            analysisPath = zipPluginDir(path);
            if (analysisPath == null) {
                logD("[permissions] engine analysis skipped, cannot zip "
                    + pid);
                return outcome(null, -4, "zip-failed", startedAt, false);
            }
        }
        Object[] holder;
        boolean owner;
        synchronized (inflight) {
            holder = inflight.get(key);
            if (holder == null) {
                holder = new Object[]{new CountDownLatch(1), null, -1,
                    "", false, false};
                inflight.put(key, holder);
                owner = true;
            } else {
                owner = false;
            }
        }
        if (!owner) {
            long deadline = System.currentTimeMillis()
                + (ENGINE_TIMEOUT_SECONDS * 3L + 10) * 1000;
            try {
                while (!((CountDownLatch) holder[0]).await(5,
                        TimeUnit.SECONDS)) {
                    if (System.currentTimeMillis() >= deadline) {
                        logI("[permissions] engine analysis wait timed out "
                            + pid + " trigger=" + trigger);
                        return outcome(null, -2, "wait-timeout", startedAt,
                            false);
                    }
                }
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                return outcome(null, -5, "interrupted", startedAt, false);
            }
            synchronized (holder) {
                return outcome((String) holder[1], (Integer) holder[2],
                    (String) holder[3], startedAt, (Boolean) holder[5]);
            }
        }
        logI("[permissions] engine analysis start " + pid
            + " trigger=" + trigger + " explicit=" + explicit
            + " timeoutSeconds=60");
        int status = -1;
        String message = "";
        String needs = null;
        try {
            for (int attempt = 0; attempt < 3; attempt++) {
                final CountDownLatch attemptLatch = new CountDownLatch(1);
                final Object[] attemptHolder = new Object[]{null, -1, ""};
                try {
                    Class<?> analyzer = Class.forName(
                        "com.exteragram.messenger.plugins.analyzer.PluginAnalyzer");
                    Class<?> requestClass = Class.forName(
                        "com.exteragram.messenger.plugins.analyzer.PluginAnalyzer$Request");
                    Constructor<?> constructor = null;
                    for (Constructor<?> candidate
                            : requestClass.getConstructors()) {
                        Class<?>[] types = candidate.getParameterTypes();
                        if ((types.length == 3 || types.length == 4)
                                && types[0] == String.class
                                && types[1] == String.class
                                && types[2] == String.class
                                && (types.length == 3
                                    || types[3] == boolean.class)) {
                            constructor = candidate;
                            break;
                        }
                    }
                    if (constructor == null) {
                        throw new NoSuchMethodException(
                            "PluginAnalyzer.Request(3|4)");
                    }
                    int arity = constructor.getParameterTypes().length;
                    Object request = arity == 3
                        ? constructor.newInstance(analysisPath,
                            new File(analysisPath).getName(), null)
                        : constructor.newInstance(analysisPath,
                            new File(analysisPath).getName(), null, true);
                    Class<?> functionClass = Class.forName(
                        "kotlin.jvm.functions.Function1");
                    final String keyFinal = key;
                    final String pidFinal = pid;
                    Object callback = Proxy.newProxyInstance(
                        functionClass.getClassLoader(),
                        new Class<?>[]{functionClass},
                        new java.lang.reflect.InvocationHandler() {
                            public Object invoke(Object proxy, Method method,
                                    Object[] args) {
                                Object objectResult = com.quanta.core.QuantaClient.proxyObjectMethod(proxy, method, args);
                                if (objectResult != com.quanta.core.QuantaClient.proxyUnhandled) return objectResult;
                                if ("invoke".equals(method.getName())) {
                                    try {
                                        Object[] parsed = engineReportRows(
                                            args == null || args.length == 0
                                                ? null : args[0]);
                                        List<String[]> rows =
                                            (List<String[]>) parsed[0];
                                        synchronized (attemptHolder) {
                                            attemptHolder[1] = parsed[1];
                                            attemptHolder[2] = parsed[2];
                                            if (rows != null) {
                                                scanCachePut(keyFinal, rows);
                                                attemptHolder[0] = needsCsv(
                                                    rowsToNeeds(rows));
                                                logI("[permissions] engine"
                                                    + " analysis cached for "
                                                    + pidFinal + ": "
                                                    + attemptHolder[0]);
                                            }
                                        }
                                    } catch (Throwable t) {
                                        QuantaLog.e("QuantaPermissionsScan",
                                            "analyzer callback failed", t);
                                    } finally {
                                        attemptLatch.countDown();
                                    }
                                }
                                return com.quanta.core.QuantaClient.proxyDefault(method);
                            }
                        });
                    Object instance = analyzer.getField("INSTANCE").get(null);
                    callAny(instance, "analyze", request, callback);
                } catch (Throwable t) {
                    status = -3;
                    message = "analyser-unavailable: " + t;
                    logI("[permissions] engine analyzer unavailable for "
                        + pid + " status=" + status + " trigger=" + trigger
                        + " elapsedMs="
                        + (System.currentTimeMillis() - startedAt)
                        + ": " + t);
                    break;
                }
                boolean finished;
                try {
                    finished = attemptLatch.await(ENGINE_TIMEOUT_SECONDS,
                        TimeUnit.SECONDS);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    status = -5;
                    message = "interrupted";
                    break;
                }
                if (!finished) {
                    status = -2;
                    message = "timeout";
                    logI("[permissions] engine analysis timed out for " + pid
                        + " status=" + status + " trigger=" + trigger
                        + " elapsedMs="
                        + (System.currentTimeMillis() - startedAt));
                    break;
                }
                synchronized (attemptHolder) {
                    needs = (String) attemptHolder[0];
                    status = (Integer) attemptHolder[1];
                    message = (String) attemptHolder[2];
                }
                if (needs != null || status != 4 || attempt >= 2) {
                    if (needs == null) {
                        logI("[permissions] engine analysis for " + pid
                            + " finished with no result status=" + status
                            + " message=" + message + " trigger=" + trigger
                            + " attempt=" + attempt + "/3 elapsedMs="
                            + (System.currentTimeMillis() - startedAt)
                            + (status == 4
                                ? " retries exhausted, grants unchanged"
                                : ""));
                    }
                    break;
                }
                long backoffMs = attempt == 0 ? 500 : 1000;
                logI("[permissions] engine analysis retrying for " + pid
                    + " attempt=" + (attempt + 1) + "/3 backoffMs="
                    + backoffMs + " status=4 trigger=" + trigger
                    + " after analyzer service did not start");
                try {
                    Thread.sleep(backoffMs);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    status = -5;
                    message = "interrupted";
                    logW("[permissions] engine analysis retry interrupted"
                        + " for " + pid + " attempt=" + attempt + "/3");
                    break;
                }
            }
        } finally {
            boolean skipped = false;
            if (needs != null) {
                clearFailure(pid, signature);
                clearBreaker(trigger);
            } else {
                if (status != -5) {
                    recordFailure(pid, signature, status);
                }
                if (status == 1 && !tripBreaker() && !explicit) {
                    skipped = true;
                    breakerSkipped.incrementAndGet();
                } else if (status != 1 && status != -3) {
                    clearBreaker(trigger);
                }
            }
            synchronized (holder) {
                holder[1] = needs;
                holder[2] = status;
                holder[3] = message;
                holder[4] = true;
                holder[5] = skipped;
            }
            synchronized (inflight) {
                if (inflight.get(key) == holder) {
                    inflight.remove(key);
                }
            }
            ((CountDownLatch) holder[0]).countDown();
            if (needs != null) {
                logI("[permissions] engine analysis complete for " + pid
                    + ": " + needs + " status=" + status + " trigger="
                    + trigger + " elapsedMs="
                    + (System.currentTimeMillis() - startedAt));
            }
            return outcome(needs, status, message, startedAt, skipped);
        }
    }

    public static String cachedRowsJson(String pathText, String signature) {
        if (signature == null) {
            return null;
        }
        scanCacheLoad();
        List<String[]> cached = scanCache.get(sigKey(pathText, signature));
        if (cached == null) {
            return null;
        }
        try {
            JSONArray rows = new JSONArray();
            for (String[] row : cached) {
                JSONArray parsed = new JSONArray();
                parsed.put(row[0]);
                parsed.put(Integer.parseInt(row[1]));
                parsed.put(row[2]);
                parsed.put(row[3]);
                rows.put(parsed);
            }
            return rows.toString();
        } catch (Throwable t) {
            QuantaLog.e("QuantaPermissionsScan", "cachedRowsJson failed", t);
            return null;
        }
    }

    private static List<String[]> clientCachedRows(String sha,
            String installName, String installPath) {
        if (sha == null) {
            return null;
        }
        Set<String> names = new HashSet<String>();
        if (installName != null && !installName.isEmpty()) {
            names.add(installName);
        }
        if (installPath != null) {
            names.add(new File(installPath).getName());
        }
        if (cachedReportMissing) {
            return null;
        }
        try {
            Class<?> analyzer = Class.forName(
                "com.exteragram.messenger.plugins.analyzer.PluginAnalyzer");
            Object instance = analyzer.getField("INSTANCE").get(null);
            if (cachedReportMethod == null) {
                for (Method method : analyzer.getDeclaredMethods()) {
                    if (method.getName().equals("cachedReport")
                            && method.getParameterTypes().length == 2) {
                        method.setAccessible(true);
                        cachedReportMethod = method;
                        break;
                    }
                }
                if (cachedReportMethod == null) {
                    cachedReportMissing = true;
                    logW("[permissions] install scan client cache unavailable: "
                        + "PluginAnalyzer.cachedReport missing");
                    return null;
                }
            }
            for (String name : names) {
                Object report = cachedReportMethod.invoke(instance, sha, name);
                if (report != null) {
                    List<String[]> rows = reportRows(report);
                    if (rows != null) {
                        logI("[permissions] install scan client cache hit name="
                            + name + " rows=" + rows.size());
                        return rows;
                    }
                }
            }
            logI("[permissions] install scan client cache miss names=" + names);
        } catch (Throwable t) {
            logW("[permissions] install scan client cache unavailable: " + t);
        }
        return null;
    }

    private static String sha256File(String pathText) {
        try {
            File file = new File(pathText);
            if (!file.isFile()) {
                return null;
            }
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            InputStream input = new FileInputStream(file);
            try {
                byte[] buffer = new byte[65536];
                int read;
                while ((read = input.read(buffer)) > 0) {
                    digest.update(buffer, 0, read);
                }
            } finally {
                input.close();
            }
            StringBuilder hex = new StringBuilder();
            for (byte b : digest.digest()) {
                hex.append(String.format(Locale.US, "%02x", b & 0xFF));
            }
            return hex.toString();
        } catch (Throwable t) {
            logW("[permissions] install file hash failed " + pathText
                + ": " + t);
            return null;
        }
    }

    public static void analyzeInstallAsync(final String pid,
            final String installedPath, final String installPath,
            final String installName, final AnalysisCallback callback) {
        final int gen = scanGeneration;
        final int clientGen = QuantaClient.lifecycleGeneration();
        final String jobKey = "install\n" + pid;
        final Future<?>[] futureBox = new Future<?>[1];
        try {
            futureBox[0] = trackJob(jobKey, QuantaClient.submit(v2Executor, new Runnable() {
                public void run() {
                    String signature = null;
                    int[] result = null;
                    int status = -4;
                    String message = "no-signature";
                    long elapsedMs = 0;
                    boolean skipped = false;
                    long scanStart = System.currentTimeMillis();
                    try {
                        if (!scanCurrent(gen, clientGen)) {
                            logI("[permissions] install scan stale skipped " + pid);
                            return;
                        }
                        String resolvedPath = QuantaPermissionsPage
                            .pluginPath(pid);
                        if (resolvedPath == null) {
                            resolvedPath = installedPath;
                        }
                        signature = resolvedPath == null ? null
                            : hashSignature(resolvedPath);
                        for (int attempt = 1; signature == null
                                && attempt <= 20; attempt++) {
                            if (attempt == 1) {
                                logI("[permissions] install scan path "
                                    + "retry start " + pid + " path="
                                    + resolvedPath);
                            }
                            Thread.sleep(250);
                            if (!scanCurrent(gen, clientGen)) {
                                logI("[permissions] install scan stale stopped " + pid);
                                return;
                            }
                            String nextPath = QuantaPermissionsPage
                                .pluginPath(pid);
                            if (nextPath != null) {
                                resolvedPath = nextPath;
                            }
                            signature = resolvedPath == null ? null
                                : hashSignature(resolvedPath);
                            if (signature != null) {
                                logI("[permissions] install scan path "
                                    + "resolved " + pid + " attempt="
                                    + attempt + " path=" + resolvedPath);
                            }
                        }
                        String sha = installPath == null ? null
                            : sha256File(installPath);
                        List<String[]> rows = clientCachedRows(sha,
                            installName, installPath);
                        if (!scanCurrent(gen, clientGen)) {
                            logI("[permissions] install scan result stale skipped " + pid);
                            return;
                        }
                        if (signature != null && rows != null) {
                            scanCacheLoad();
                            scanCachePut(sigKey(resolvedPath, signature),
                                rows);
                            int mask = QuantaPermissionsV2.csvMask(
                                needsCsv(rowsToNeeds(rows)))
                                | QuantaPermissionsV2.BIT_UI;
                            result = new int[]{mask};
                            status = 0;
                            message = "client-cache";
                            clearFailure(pid, signature);
                            logI("[permissions] install scan reused " + pid
                                + " rows=" + rows.size() + " mask="
                                + QuantaPermissionsV2.maskCsv(mask));
                        } else if (signature != null) {
                            logI("[permissions] install scan no client "
                                + "cache result " + pid
                                + ", background client scan");
                            Object[] outcome = engineAnalysisOutcome(pid,
                                resolvedPath, signature, 2, "install");
                            String needs = (String) outcome[0];
                            status = (Integer) outcome[1];
                            message = (String) outcome[2];
                            elapsedMs = (Long) outcome[3];
                            skipped = (Boolean) outcome[4];
                            if (needs != null) {
                                result = new int[]{
                                    QuantaPermissionsV2.csvMask(needs)
                                        | QuantaPermissionsV2.BIT_UI};
                            }
                        } else {
                            logW("[permissions] install scan failed no "
                                + "installed path/hash " + pid
                                + " attempts=20 path=" + resolvedPath
                                + " clientCache=" + (rows != null));
                        }
                    } catch (Throwable t) {
                        status = -1;
                        message = "exception: " + t;
                        QuantaLog.e("QuantaPermissionsScan",
                            "install scan failed", t);
                        logE("[permissions] install scan failed " + pid
                            + ": " + t);
                    }
                    if (elapsedMs == 0) {
                        elapsedMs = System.currentTimeMillis() - scanStart;
                    }
                    untrackJob(jobKey, futureBox[0]);
                    if (callback != null && scanCurrent(gen, clientGen)) {
                        callback.done(signature, result, status, message,
                            elapsedMs, skipped);
                    } else if (callback != null) {
                        logI("[permissions] install scan callback stale skipped " + pid);
                    }
                }
            }));
        } catch (Throwable t) {
            logE("[permissions] install scan queue failed " + pid + ": " + t);
            if (callback != null && scanCurrent(gen, clientGen)) {
                callback.done(null, null, -1, "queue-failed: " + t, 0,
                    false);
            }
        }
    }

    public static String hashSignature(String pathText) {
        if (pathText == null) {
            return null;
        }
        try {
            File path = new File(pathText);
            List<File> files = scanFiles(path);
            if (files.isEmpty()) {
                return null;
            }
            String key = statKey(path, files);
            Object[] memo = sigMemo.get(pathText + "\nv2");
            if (memo != null && key.equals(memo[0])) {
                return (String) memo[1];
            }
            Collections.sort(files, new Comparator<File>() {
                public int compare(File a, File b) {
                    return a.getPath().compareTo(b.getPath());
                }
            });
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (File file : files) {
                if (Thread.currentThread().isInterrupted()) {
                    logW("[permissions] hash signature cancelled " + pathText);
                    return null;
                }
                String rel = path.isDirectory()
                    ? path.toURI().relativize(file.toURI()).getPath()
                    : file.getName();
                digest.update((rel + ":" + file.length() + "\n")
                    .getBytes("UTF-8"));
                try {
                    InputStream input = new FileInputStream(file);
                    try {
                        byte[] buffer = new byte[65536];
                        int read;
                        while ((read = input.read(buffer)) > 0) {
                            digest.update(buffer, 0, read);
                        }
                    } finally {
                        input.close();
                    }
                } catch (java.io.FileNotFoundException missing) {
                    logW("[permissions] hash signature skipped vanished "
                        + file.getPath());
                }
            }
            StringBuilder hex = new StringBuilder("v2:");
            for (byte b : digest.digest()) {
                hex.append(String.format(Locale.US, "%02x", b & 0xFF));
            }
            if (!Thread.currentThread().isInterrupted()) {
                if (sigMemo.size() > 256) sigMemo.clear();
                sigMemo.put(pathText + "\nv2", new Object[]{key, hex.toString()});
            }
            return hex.toString();
        } catch (Throwable t) {
            QuantaLog.e("QuantaPermissionsScan", "hashSignature failed", t);
            logE("[permissions] hash signature failed " + pathText + ": " + t);
            return null;
        }
    }

    public static void hashV2Async(final String pid, final String pathText,
            final SignatureCallback callback) {
        final int gen = scanGeneration;
        final int clientGen = QuantaClient.lifecycleGeneration();
        final String jobKey = "hash\n" + pid + "\n" + pathText;
        final Future<?>[] futureBox = new Future<?>[1];
        try {
            futureBox[0] = trackJob(jobKey, QuantaClient.submit(v2Executor, new Runnable() {
                public void run() {
                    String signature = null;
                    try {
                        if (!scanCurrent(gen, clientGen)) {
                            logI("[permissions] hash stale skipped " + pid);
                            return;
                        }
                        signature = hashSignature(pathText);
                        if (signature == null) {
                            logW("[permissions] hash v2 failed " + pid);
                        }
                    } catch (Throwable t) {
                        QuantaLog.e("QuantaPermissionsScan", "hash v2 failed", t);
                        logE("[permissions] hash v2 failed " + pid + ": " + t);
                    }
                    untrackJob(jobKey, futureBox[0]);
                    if (callback != null && scanCurrent(gen, clientGen)) {
                        callback.done(signature);
                    } else if (callback != null) {
                        logI("[permissions] hash callback stale skipped " + pid);
                    }
                }
            }));
        } catch (Throwable t) {
            QuantaLog.e("QuantaPermissionsScan", "hash v2 queue failed", t);
            logE("[permissions] hash v2 queue failed " + pid + ": " + t);
            if (callback != null && scanCurrent(gen, clientGen)) {
                callback.done(null);
            }
        }
    }

    public static void analyzeV2Async(final String pid,
            final String pathText, final int mode, final int level,
            final AnalysisCallback callback) {
        final String key = pid + "\n" + pathText + "\n" + level;
        final String trigger = level >= 2 ? "page"
            : level == 1 ? "page-batch" : "background-mode-" + mode;
        final int gen = scanGeneration;
        final int clientGen = QuantaClient.lifecycleGeneration();
        final Future<?>[] futureBox = new Future<?>[1];
        synchronized (v2Inflight) {
            Future<?> prior = v2Inflight.get(key);
            if (prior != null && !prior.isDone()) {
                if (callback != null) {
                    synchronized (v2Callbacks) {
                        List<AnalysisCallback> list = v2Callbacks.get(key);
                        if (list == null) {
                            list = new ArrayList<AnalysisCallback>();
                            v2Callbacks.put(key, list);
                        }
                        list.add(callback);
                    }
                }
                logI("[permissions] analyzer v2 dedupe in-flight " + pid
                    + " trigger=" + trigger + " callback queued");
                return;
            }
            try {
                Future<?> future = QuantaClient.submit(v2Executor, new Runnable() {
                    public void run() {
                        String signature = null;
                        int[] result = null;
                        int status = -4;
                        String message = "no-signature";
                        long elapsedMs = 0;
                        boolean skipped = false;
                        long scanStart = System.currentTimeMillis();
                        try {
                            if (!scanCurrent(gen, clientGen)) {
                                logI("[permissions] analyzer stale skipped " + pid);
                                return;
                            }
                            signature = hashSignature(pathText);
                            scanCacheLoad();
                            long hashMs = System.currentTimeMillis()
                                - scanStart;
                            if (signature == null) {
                                logW("[permissions] analyzer v2 failed"
                                    + " no hash " + pid + " trigger="
                                    + trigger);
                            } else if (level < 2 && analyserUnavailable
                                    && scanCache.get(sigKey(pathText,
                                        signature)) == null) {
                                status = 1;
                                message = "analyser-unavailable-skipped";
                                skipped = true;
                                noteBreakerSkip(trigger);
                            } else if (level == 0 && (mode == 1 || mode == 2)
                                    && scanCache.get(sigKey(pathText,
                                        signature)) == null
                                    && freshFailure(pid, signature)
                                        != null) {
                                Object[] failure = freshFailure(pid,
                                    signature);
                                status = (Integer) failure[0];
                                message = "negative-cache-skipped";
                                skipped = true;
                                int count = negativeSkipped
                                    .incrementAndGet();
                                if (count == 1) {
                                    logI("[permissions] scan negative"
                                        + " cache skip " + pid + " status="
                                        + status + " mode=" + mode
                                        + " ageMs="
                                        + (System.currentTimeMillis()
                                            - (Long) failure[1])
                                        + " skipped=" + count
                                        + " further skips silent"
                                        + " this session");
                                }
                            } else {
                                long clientStart = System.currentTimeMillis();
                                Object[] outcome = engineAnalysisOutcome(pid,
                                    pathText, signature, level, trigger);
                                String needs = (String) outcome[0];
                                status = (Integer) outcome[1];
                                message = (String) outcome[2];
                                elapsedMs = (Long) outcome[3];
                                skipped = (Boolean) outcome[4];
                                long clientMs = System.currentTimeMillis()
                                    - clientStart;
                                logI("[permissions] rescan phases " + pid
                                    + " hashMs=" + hashMs + " clientMs="
                                    + clientMs + " totalMs="
                                    + (System.currentTimeMillis()
                                        - scanStart) + " status=" + status
                                    + " trigger=" + trigger);
                                if (needs != null) {
                                    int mask = QuantaPermissionsV2
                                        .csvMask(needs)
                                        | QuantaPermissionsV2.BIT_UI;
                                    result = new int[]{mask};
                                    logI("[permissions] analyzer v2 ok "
                                        + pid + " status=" + status
                                        + " trigger=" + trigger + " mask="
                                        + QuantaPermissionsV2
                                            .maskCsv(mask));
                                }
                            }
                        } catch (Throwable t) {
                            status = -1;
                            message = "exception: " + t;
                            QuantaLog.e("QuantaPermissionsScan",
                                "analyzer v2 failed", t);
                            logE("[permissions] analyzer v2 failed " + pid
                                + " trigger=" + trigger + ": " + t);
                        } finally {
                            if (elapsedMs == 0) {
                                elapsedMs = System.currentTimeMillis()
                                    - scanStart;
                            }
                            synchronized (v2Inflight) {
                                if (futureBox[0] == null
                                        || !v2Inflight.remove(key, futureBox[0])) {
                                    logI("[permissions] analyzer stale inflight kept "
                                        + pid);
                                }
                            }
                            untrackJob("analyze\n" + key, futureBox[0]);
                            List<AnalysisCallback> queued;
                            synchronized (v2Callbacks) {
                                queued = scanCurrent(gen, clientGen)
                                    ? v2Callbacks.remove(key) : null;
                            }
                            if (!scanCurrent(gen, clientGen)) {
                                logI("[permissions] analyzer callbacks stale skipped "
                                    + pid);
                                return;
                            }
                            if (callback != null) {
                                callback.done(signature, result, status,
                                    message, elapsedMs, skipped);
                            }
                            if (queued != null) {
                                for (AnalysisCallback cb : queued) {
                                    cb.done(signature, result, status,
                                        message, elapsedMs, skipped);
                                }
                            }
                        }
                    }
                });
                futureBox[0] = future;
                v2Inflight.put(key, future);
                trackJob("analyze\n" + key, future);
            } catch (Throwable t) {
                QuantaLog.e("QuantaPermissionsScan",
                    "analyzer v2 queue failed", t);
                logE("[permissions] analyzer v2 queue failed " + pid
                    + " trigger=" + trigger + ": " + t);
                if (callback != null && scanCurrent(gen, clientGen)) {
                    callback.done(null, null, -1, "queue-failed: " + t, 0,
                        false);
                }
            }
        }
    }

    public static synchronized int removeScanCachePath(String path,
            String pid) {
        scanCacheLoad();
        int removed = 0;
        if (path != null) {
            for (String key : new ArrayList<String>(scanCache.keySet())) {
                if (key.startsWith(path + "\n")) {
                    scanCache.remove(key);
                    removed++;
                }
            }
        }
        int failures = 0;
        if (pid != null) {
            for (String key : new ArrayList<String>(failCache.keySet())) {
                if (key.startsWith(pid + "\n")) {
                    failCache.remove(key);
                    failures++;
                }
            }
        }
        if (removed > 0 || failures > 0) {
            scanCacheSave(scanGeneration, QuantaClient.lifecycleGeneration());
        }
        logI("[permv2] scan cache entries removed=" + removed
            + " failuresRemoved=" + failures + " path=" + path);
        return removed;
    }

    public static synchronized String clearScanCache() {
        scanCacheLoad();
        int entries = scanCache.size();
        int failures = failCache.size();
        scanCache.clear();
        failCache.clear();
        clearBreaker("remove-data");
        boolean fileOk = true;
        try {
            File path = scanCachePath();
            if (path != null && path.exists()) {
                fileOk = path.delete();
            }
            File tmp = path == null ? null : new File(path.getPath() + ".tmp");
            if (tmp != null && tmp.exists()) {
                fileOk = tmp.delete() && fileOk;
            }
        } catch (Throwable t) {
            fileOk = false;
            QuantaLog.e("QuantaPermissionsScan",
                "[permv2] remove-data scan cache failed", t);
        }
        String result = "scanEntries=" + entries + " scanFailures=" + failures
            + " scanFile=" + fileOk;
        logI("[permv2] remove-data " + result);
        return result;
    }

    public static void teardown() {
        clearTransientState();
        Thread timer = saveTimer;
        saveTimer = null;
        if (timer != null && timer.isAlive()) timer.interrupt();
        int cached = scanCache.size();
        scanCache.clear();
        sigMemo.clear();
        failCache.clear();
        cacheLoaded = false;
        QuantaClient.trackExecutor(v2Executor);
        logI("[memory] permissions scan teardown cached=" + cached);
    }

    public static void clearTransientState() {
        int gen = ++scanGeneration;
        int legacy;
        synchronized (inflight) {
            legacy = inflight.size();
            inflight.clear();
        }
        int jobs = 0;
        for (Future<?> future : new ArrayList<Future<?>>(trackedJobs.values())) {
            if (future.cancel(true)) jobs++;
        }
        trackedJobs.clear();
        synchronized (v2Inflight) {
            for (Future<?> future : v2Inflight.values()) {
                future.cancel(true);
            }
            v2Inflight.clear();
        }
        int callbacks = 0;
        synchronized (v2Callbacks) {
            for (List<AnalysisCallback> list : v2Callbacks.values()) {
                callbacks += list.size();
            }
            v2Callbacks.clear();
        }
        Thread timer = saveTimer;
        saveTimer = null;
        saveOwner = 0;
        if (timer != null && timer.isAlive()) timer.interrupt();
        QuantaClient.trackExecutor(v2Executor);
        clearBreaker("transient-clear");
        negativeSkipped.set(0);
        logI("[permissions] transient cleared gen=" + gen + " legacy=" + legacy
            + " jobsCancelled=" + jobs + " callbacksDropped=" + callbacks);
    }
}
