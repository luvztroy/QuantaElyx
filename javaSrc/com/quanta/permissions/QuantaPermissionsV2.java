package com.quanta.permissions;

import com.quanta.core.QuantaClient;
import com.quanta.core.QuantaLog;


import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;


import java.net.URLDecoder;
import java.net.URLEncoder;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import javax.crypto.KeyGenerator;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

public class QuantaPermissionsV2 {

    public static final int BIT_UI = 1;
    public static final int BIT_MESSAGES_READ = 2;
    public static final int BIT_MESSAGES_SEND = 4;
    public static final int BIT_NETWORK = 8;
    public static final int BIT_FILES = 16;
    public static final int BIT_INTENTS = 32;
    public static final int BIT_HOOKS = 64;
    public static final int BIT_NATIVE = 128;
    public static final int DANGEROUS = BIT_HOOKS | BIT_NATIVE;
    public static final int GATED_MAX = BIT_UI | BIT_MESSAGES_READ
        | BIT_MESSAGES_SEND | BIT_NETWORK | BIT_FILES | BIT_INTENTS;

    private static final String PREFS = "quanta_plugin_perms_v2";
    private static final String OLD_PREFS = "quanta_plugin_perms";
    private static final String KEY_ALIAS = "quanta_perm_hmac_v2";
    private static final String FALLBACK_SECRET = "fallback_secret";
    private static final String[] NAMES = {
        QuantaPermissions.UI, QuantaPermissions.MESSAGES_READ,
        QuantaPermissions.MESSAGES_SEND, QuantaPermissions.NETWORK,
        QuantaPermissions.FILES, QuantaPermissions.INTENTS,
        QuantaPermissions.HOOKS, QuantaPermissions.NATIVE
    };

    private static final ConcurrentHashMap<String, Record> snapshot =
        new ConcurrentHashMap<String, Record>();
    private static final ConcurrentHashMap<String, Record> unverifiable =
        new ConcurrentHashMap<String, Record>();
    private static final ExecutorService executor = new ThreadPoolExecutor(
        1, 1, 60, TimeUnit.SECONDS, new LinkedBlockingQueue<Runnable>());
    private static volatile boolean masterOn;
    private static volatile boolean ready;
    private static volatile long generation;
    private static volatile int lifecycleGeneration;
    private static volatile Context appContext;
    private static final ConcurrentHashMap<String, Record> pendingWrites =
        new ConcurrentHashMap<String, Record>();
    private static final java.util.Set<String> pendingRemovals =
        ConcurrentHashMap.newKeySet();
    private static final java.util.Set<String> pendingRecovery =
        ConcurrentHashMap.newKeySet();
    private static final java.util.Set<String> keyMigrationAttempted =
        ConcurrentHashMap.newKeySet();
    private static volatile boolean startDeferred;
    private static volatile long lastTamperBulletin;
    private static SecretKey fallbackKey;

    static {
        ((ThreadPoolExecutor) executor).allowCoreThreadTimeOut(true);
    }

    private QuantaPermissionsV2() {
    }

    private static void executeGuarded(final Runnable task) {
        final int gen = lifecycleGeneration;
        final int clientGen = QuantaClient.lifecycleGeneration();
        QuantaClient.execute(executor, new Runnable() {
            @Override public void run() {
                if (gen != lifecycleGeneration
                        || !QuantaClient.lifecycleCurrent(clientGen)) {
                    QuantaLog.i("QuantaPermissionsV2",
                        "[memory] queued permission work stale skipped gen=" + gen);
                    return;
                }
                task.run();
            }
        });
    }

    public static void teardown() {
        lifecycleGeneration++;
        int flushed = 0;
        if (appContext != null) {
            for (Map.Entry<String, Record> entry : snapshot.entrySet()) {
                if (!pendingRemovals.contains(entry.getKey())) {
                    writeRecord(entry.getKey(), entry.getValue());
                    flushed++;
                }
            }
            for (String pid : pendingRemovals) {
                prefs().edit().remove("rec_" + pid).commit();
                flushed++;
            }
        }
        generation++;
        ready = false;
        startDeferred = false;
        int records = snapshot.size();
        snapshot.clear();
        unverifiable.clear();
        pendingWrites.clear();
        pendingRemovals.clear();
        pendingRecovery.clear();
        keyMigrationAttempted.clear();
        appContext = null;
        fallbackKey = null;
        QuantaClient.trackExecutor(executor);
        QuantaLog.i("QuantaPermissionsV2",
            "[memory] permissions teardown records=" + records
                + " flushed=" + flushed + " gen=" + generation);
    }

    static final class Record {
        final int mask;
        final int deniedMask;
        final boolean isolated;
        final String fingerprint;
        final long generation;
        final long updatedAt;
        final int analyzerMask;
        final int pendingMask;
        final int level;
        final boolean migratedFull;

        Record(int mask, int deniedMask, boolean isolated, String fingerprint,
                long generation, long updatedAt) {
            this(mask, deniedMask, isolated, fingerprint, generation, updatedAt,
                0, 0);
        }

        Record(int mask, int deniedMask, boolean isolated, String fingerprint,
                long generation, long updatedAt, int analyzerMask,
                int pendingMask) {
            this.mask = mask;
            this.deniedMask = deniedMask;
            this.isolated = isolated;
            this.fingerprint = fingerprint == null ? "" : fingerprint;
            this.generation = generation;
            this.updatedAt = updatedAt;
            this.analyzerMask = analyzerMask;
            this.pendingMask = pendingMask;
            this.level = isolated ? QuantaPermissions.ISOLATED
                : (mask & DANGEROUS) != 0 ? QuantaPermissions.TRUSTED
                : mask == BIT_UI ? QuantaPermissions.ISOLATED
                : QuantaPermissions.GATED;
            this.migratedFull = false;
        }

        Record(int mask, int deniedMask, boolean isolated, String fingerprint,
                long generation, long updatedAt, int analyzerMask,
                int pendingMask, int level) {
            this.mask = mask;
            this.deniedMask = deniedMask;
            this.isolated = isolated;
            this.fingerprint = fingerprint == null ? "" : fingerprint;
            this.generation = generation;
            this.updatedAt = updatedAt;
            this.analyzerMask = analyzerMask;
            this.pendingMask = pendingMask;
            int clamped = Math.max(QuantaPermissions.ISOLATED,
                Math.min(QuantaPermissions.TRUSTED, level));
            this.migratedFull = clamped == QuantaPermissions.TRUSTED
                && (mask & DANGEROUS) == 0 && !isolated;
            this.level = isolated ? QuantaPermissions.ISOLATED
                : (mask & DANGEROUS) != 0 ? QuantaPermissions.TRUSTED
                : this.migratedFull ? QuantaPermissions.GATED : clamped;
        }

        int effectiveMask() {
            if (isolated) {
                return BIT_UI;
            }
            return (mask | BIT_UI) & ~deniedMask & ~pendingMask;
        }
    }

    public static int bitFor(String perm) {
        for (int i = 0; i < NAMES.length; i++) {
            if (NAMES[i].equals(perm)) {
                return 1 << i;
            }
        }
        return 0;
    }

    public static boolean active() {
        return masterOn && ready;
    }

    static Record record(String pluginId) {
        return pluginId == null ? null : snapshot.get(pluginId);
    }

    static void update(String pluginId, int mask, int deniedMask, int level,
            String fingerprint) {
        update(pluginId, mask, deniedMask, level, fingerprint, -1);
    }

    static void update(String pluginId, int mask, int deniedMask, int level,
            String fingerprint, int pendingMask) {
        Record base = snapshot.get(pluginId);
        final Record next = new Record(mask, deniedMask,
            level == QuantaPermissions.ISOLATED,
            fingerprint == null ? base == null ? "" : base.fingerprint
                : fingerprint,
            generation + 1, System.currentTimeMillis(),
            base == null ? 0 : base.analyzerMask,
            pendingMask < 0 ? base == null ? 0 : base.pendingMask
                : pendingMask & DANGEROUS, level);
        snapshot.put(pluginId, next);
        executeGuarded(new Runnable() {
            @Override
            public void run() {
                writeRecord(pluginId, next);
            }
        });
    }

    static void initContext(Context context) {
        if (context == null) {
            return;
        }
        synchronized (pendingWrites) {
            if (appContext != null) {
                return;
            }
            Context app = context.getApplicationContext();
            appContext = app == null ? context : app;
        }
        if (pendingWrites.isEmpty() && pendingRemovals.isEmpty()
                && !startDeferred) {
            return;
        }
        QuantaLog.i("PermV2", "[permv2] context ready, flushing deferred"
            + " writes=" + pendingWrites.size() + " removals="
            + pendingRemovals.size() + " start=" + startDeferred);
        executeGuarded(new Runnable() {
            @Override
            public void run() {
                if (startDeferred) {
                    startDeferred = false;
                    loadAll();
                }
                for (String pid : pendingRemovals) {
                    if (pendingRemovals.remove(pid)) {
                        prefs().edit().remove("rec_" + pid).commit();
                        QuantaLog.i("PermV2", "[permv2] deferred remove ok "
                            + pid);
                    }
                }
                for (Map.Entry<String, Record> entry
                        : pendingWrites.entrySet()) {
                    if (pendingWrites.remove(entry.getKey(),
                            entry.getValue())) {
                        writeRecord(entry.getKey(), entry.getValue());
                    }
                }
            }
        });
    }

    public static String maskCsv(int mask) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < NAMES.length; i++) {
            if ((mask & (1 << i)) != 0) {
                if (out.length() > 0) {
                    out.append(",");
                }
                out.append(NAMES[i]);
            }
        }
        return out.toString();
    }

    public static int csvMask(String csv) {
        int mask = 0;
        if (csv != null) {
            for (String perm : csv.split(",")) {
                mask |= bitFor(perm.trim());
            }
        }
        return mask;
    }

    public static int blockedPluginCount() {
        if (!masterOn || !ready) {
            return 0;
        }
        int count = 0;
        for (Record record : snapshot.values()) {
            if (record.pendingMask != 0) {
                count++;
            }
        }
        return count;
    }

    public static int[] analysis(String pluginId) {
        Record record = pluginId == null ? null : snapshot.get(pluginId);
        return record == null ? new int[]{0, 0} : new int[]{
            record.analyzerMask, record.pendingMask};
    }

    public static void recordAnalysisAsync(final String pluginId,
            int analyzerMask, int pendingMask, String fingerprint) {
        if (pluginId == null) {
            return;
        }
        if (unverifiable.containsKey(pluginId)) {
            QuantaLog.e("PermV2", "[permv2] analysis blocked unverifiable "
                + pluginId + " recovery needed");
            return;
        }
        QuantaLog.i("PermV2", "[permv2] analysis record start " + pluginId
            + " analyzer=" + maskCsv(analyzerMask) + " pending="
            + maskCsv(pendingMask));
        try {
            Record base = snapshot.get(pluginId);
            if (base == null) {
                base = new Record(BIT_UI, 0, true, "", generation,
                    System.currentTimeMillis());
            }
            final Record next = new Record(base.mask, base.deniedMask,
                base.isolated,
                fingerprint == null || fingerprint.isEmpty()
                    ? base.fingerprint : fingerprint,
                generation + 1, System.currentTimeMillis(), analyzerMask,
                pendingMask & DANGEROUS, base.level);
            snapshot.put(pluginId, next);
            executeGuarded(new Runnable() {
                @Override
                public void run() {
                    writeRecord(pluginId, next);
                }
            });
            QuantaLog.i("PermV2", "[permv2] analysis record ok " + pluginId
                + " pending=" + maskCsv(next.pendingMask));
        } catch (Throwable t) {
            QuantaLog.e("PermV2", "[permv2] analysis record failed "
                + pluginId, t);
        }
    }

    public static void setPendingAsync(String pluginId, int pendingMask) {
        if (pluginId == null || (pendingMask & DANGEROUS) == 0) {
            return;
        }
        int[] current = analysis(pluginId);
        recordAnalysisAsync(pluginId, current[0],
            current[1] | (pendingMask & DANGEROUS), null);
    }

    public static void consentAsync(String pluginId, int bits) {
        if (pluginId == null || (bits & DANGEROUS) == 0) {
            return;
        }
        QuantaLog.i("PermV2", "[permv2] consent start " + pluginId
            + " bits=" + maskCsv(bits & DANGEROUS));
        int[] current = analysis(pluginId);
        if ((current[1] & bits) == 0) {
            QuantaLog.i("PermV2", "[permv2] consent ok nothing pending "
                + pluginId);
            return;
        }
        recordAnalysisAsync(pluginId, current[0], current[1] & ~bits, null);
        QuantaLog.i("PermV2", "[permv2] consent ok " + pluginId
            + " pending=" + maskCsv(current[1] & ~bits));
    }

    public static boolean check(String pluginId, int bit) {
        if (bit == BIT_UI || "quanta".equals(pluginId)) {
            return true;
        }
        if (pluginId == null || bit == 0 || !ready) {
            return false;
        }
        Record record = snapshot.get(pluginId);
        if (record == null) {
            return false;
        }
        return (record.effectiveMask() & bit) != 0;
    }

    public static void startAsync(Context context, boolean master) {
        lifecycleGeneration++;
        QuantaClient.trackExecutor(executor);
        long started = System.nanoTime();
        QuantaLog.i("PermV2", "[permv2] start master=" + master);
        masterOn = master;
        if (context == null && appContext == null) {
            startDeferred = true;
            QuantaLog.w("PermV2", "[permv2] start deferred, context"
                + " not ready, isolated until context");
            return;
        }
        try {
            boolean deferred = startDeferred;
            initContext(context);
            if (deferred) {
                QuantaLog.i("PermV2", "[permv2] start deferred flush queued");
                return;
            }
            loadAll();
            QuantaLog.i("PermV2", "[permv2] start ok ready=" + ready
                + " ms=" + (System.nanoTime() - started) / 1000000L);
        } catch (Throwable t) {
            ready = false;
            snapshot.clear();
            QuantaLog.e("PermV2", "[permv2] start failed, isolated", t);
        }
    }

    private static boolean isolateUnverifiable(String pid, String raw) {
        Record stored = parseBody(raw);
        if (stored != null && stored.mask == BIT_UI && stored.isolated
                && stored.pendingMask == 0
                && stored.level == QuantaPermissions.ISOLATED) {
            Record repaired = new Record(BIT_UI, stored.deniedMask, true,
                "", generation + 1,
                System.currentTimeMillis(), 0, 0,
                QuantaPermissions.ISOLATED);
            snapshot.put(pid, repaired);
            unverifiable.remove(pid);
            writeRecord(pid, repaired);
            QuantaLog.i("PermV2", "[permv2] ui-only record auto-repaired "
                + pid + " stored=ui no access restored");
            return true;
        }
        unverifiable.put(pid, stored == null
            ? new Record(BIT_UI, 0, true, "", generation,
                System.currentTimeMillis()) : stored);
        snapshot.put(pid, new Record(BIT_UI, 0, true, "",
            generation, System.currentTimeMillis()));
        QuantaLog.e("PermV2", "[permv2] record unverifiable kept "
            + pid + " isolated until recovery stored="
            + maskCsv(unverifiable.get(pid).mask));
        return false;
    }

    public static void tamperBulletin(String detail) {
        long now = System.currentTimeMillis();
        if (now - lastTamperBulletin < 3600000L) {
            return;
        }
        lastTamperBulletin = now;
        try {
            com.quanta.core.QuantaClient.bulletinUi("error",
                com.quanta.core.QuantaClient.string("perm_tamper_detected",
                    "Permission tampering detected: {detail}")
                    .replace("{detail}", detail));
        } catch (Throwable t) {
            QuantaLog.e("PermV2", "[permv2] tamper bulletin failed", t);
        }
    }

    public static void verifyRecordsAsync() {
        if (appContext == null) {
            return;
        }
        executeGuarded(new Runnable() {
            @Override
            public void run() {
                long started = System.nanoTime();
                int checked = 0;
                int bad = 0;
                try {
                    for (Map.Entry<String, ?> entry
                            : prefs().getAll().entrySet()) {
                        String key = entry.getKey();
                        if (!key.startsWith("rec_")
                                || !(entry.getValue() instanceof String)) {
                            continue;
                        }
                        checked++;
                        String pid = key.substring(4);
                        if (decode(pid, (String) entry.getValue()) != null
                                || unverifiable.containsKey(pid)) {
                            continue;
                        }
                        if (!isolateUnverifiable(pid,
                                (String) entry.getValue())) {
                            bad++;
                            tamperBulletin(pid);
                        }
                    }
                    QuantaLog.i("PermV2", "[permv2] integrity records"
                        + " checked=" + checked + " tampered=" + bad
                        + " snapshot=" + snapshot.size() + " ms="
                        + (System.nanoTime() - started) / 1000000L
                        + " residual reflection/native-trusted"
                        + " not containable in-process");
                } catch (Throwable t) {
                    QuantaLog.e("PermV2", "[permv2] integrity records"
                        + " failed", t);
                }
            }
        });
    }

    public static void removeAsync(final String pluginId) {
        if (pluginId == null) {
            return;
        }
        snapshot.remove(pluginId);
        unverifiable.remove(pluginId);
        pendingWrites.remove(pluginId);
        pendingRecovery.remove(pluginId);
        for (String attempt : keyMigrationAttempted) {
            if (attempt.startsWith(pluginId + "\n")) {
                keyMigrationAttempted.remove(attempt);
            }
        }
        if (appContext == null) {
            pendingRemovals.add(pluginId);
            QuantaLog.w("PermV2", "[permv2] remove deferred, context"
                + " not ready " + pluginId);
            return;
        }
        try {
            executeGuarded(new Runnable() {
                @Override
                public void run() {
                    try {
                        prefs().edit().remove("rec_" + pluginId).commit();
                        QuantaLog.i("PermV2", "[permv2] remove ok " + pluginId);
                    } catch (Throwable t) {
                        QuantaLog.e("PermV2", "[permv2] remove failed " + pluginId, t);
                    }
                }
            });
        } catch (Throwable t) {
            QuantaLog.e("PermV2", "[permv2] remove queue failed " + pluginId, t);
        }
    }

    public static String removeAllData() {
        int records = snapshot.size() + unverifiable.size();
        snapshot.clear();
        unverifiable.clear();
        pendingWrites.clear();
        pendingRemovals.clear();
        pendingRecovery.clear();
        keyMigrationAttempted.clear();
        fallbackKey = null;
        boolean prefsOk = false;
        boolean keyOk = false;
        try {
            prefsOk = prefs().edit().clear().commit();
        } catch (Throwable t) {
            QuantaLog.e("PermV2", "[permv2] remove-data v2 prefs failed", t);
        }
        try {
            KeyStore store = KeyStore.getInstance("AndroidKeyStore");
            store.load(null);
            if (store.containsAlias(KEY_ALIAS)) {
                store.deleteEntry(KEY_ALIAS);
            }
            keyOk = !store.containsAlias(KEY_ALIAS);
        } catch (Throwable t) {
            QuantaLog.e("PermV2", "[permv2] remove-data keystore failed", t);
        }
        String result = "records=" + records + " v2Prefs=" + prefsOk
            + " keystore=" + keyOk;
        QuantaLog.i("PermV2", "[permv2] remove-data v2 " + result);
        return result;
    }

    private static void loadAll() {
        long started = System.nanoTime();
        QuantaLog.i("PermV2", "[permv2] load start");
        try {
            int loaded = 0;
            int bad = 0;
            int fullMigrated = 0;
            for (Map.Entry<String, ?> entry : prefs().getAll().entrySet()) {
                String key = entry.getKey();
                if (!key.startsWith("rec_") || !(entry.getValue() instanceof String)) {
                    continue;
                }
                String pid = key.substring(4);
                Record record = decode(pid, (String) entry.getValue());
                if (record == null) {
                    if (!isolateUnverifiable(pid,
                            (String) entry.getValue())) {
                        bad++;
                    }
                    continue;
                }
                snapshot.put(pid, record);
                loaded++;
                if (record.migratedFull) {
                    fullMigrated++;
                    QuantaLog.i("PermV2", "[permv2] full access migrated "
                        + pid + " level=2 -> 1 grants="
                        + maskCsv(record.mask & ~BIT_UI));
                    writeRecord(pid, record);
                }
            }
            int migrated = migrateOld();
            ready = true;
            generation++;
            QuantaLog.i("PermV2", "[permv2] load ok records=" + loaded
                + " unverifiable=" + bad + " migrated=" + migrated
                + " fullMigrated=" + fullMigrated
                + " ms="
                + (System.nanoTime() - started) / 1000000L);
        } catch (Throwable t) {
            ready = false;
            snapshot.clear();
            QuantaLog.e("PermV2", "[permv2] load failed, isolated", t);
        }
    }

    private static int migrateOld() {
        int count = 0;
        boolean unverifiableOld = false;
        try {
            SharedPreferences old = appContext.getSharedPreferences(
                OLD_PREFS, Context.MODE_PRIVATE);
            if (old.getAll().isEmpty()) {
                return 0;
            }
            java.util.Set<String> ids = new java.util.HashSet<String>();
            for (String key : old.getAll().keySet()) {
                for (String prefix : new String[]{"plugin_perms_",
                        "plugin_denied_", "plugin_level_", "plugin_fp_"}) {
                    if (key.startsWith(prefix)) {
                        ids.add(key.substring(prefix.length()));
                    }
                }
            }
            for (String pid : ids) {
                if (snapshot.containsKey(pid)) {
                    continue;
                }
                Record record = convertOld(old, pid);
                if (record == null) {
                    unverifiableOld = true;
                    snapshot.put(pid, new Record(BIT_UI, 0, true, "",
                        generation, System.currentTimeMillis()));
                    QuantaLog.e("PermV2", "[permv2] migration unverifiable "
                        + pid + " isolated, old prefs kept");
                    continue;
                }
                count++;
                writeRecord(pid, record);
                QuantaLog.i("PermV2", "[permv2] migration written " + pid
                    + " mask=" + record.effectiveMask()
                    + " level=" + record.level
                    + (record.migratedFull ? " fullMigrated=1 grants="
                        + maskCsv(record.mask & ~BIT_UI) : ""));
            }
            if (!unverifiableOld) {
                boolean oldOk = old.edit().clear().commit();
                boolean secretOk = appContext.getSharedPreferences(
                    "quanta_perm_secret", Context.MODE_PRIVATE)
                    .edit().clear().commit();
                QuantaLog.i("PermV2", "[permv2] old prefs deleted old="
                    + oldOk + " secret=" + secretOk);
            }
        } catch (Throwable t) {
            QuantaLog.e("PermV2", "[permv2] migration failed", t);
        }
        return count;
    }

    private static Record convertOld(SharedPreferences old, String pid) {
        try {
            if (!oldVerified(old, pid)) {
                return null;
            }
            int mask = BIT_UI | csvMask(old.getString(
                "plugin_perms_" + pid, ""));
            int denied = csvMask(old.getString(
                "plugin_denied_" + pid, ""));
            int level;
            if (old.contains("plugin_level_" + pid)) {
                level = Math.max(QuantaPermissions.ISOLATED, Math.min(
                    QuantaPermissions.TRUSTED,
                    old.getInt("plugin_level_" + pid,
                        QuantaPermissions.ISOLATED)));
            } else {
                level = (mask & DANGEROUS) != 0
                    ? QuantaPermissions.TRUSTED
                    : mask == BIT_UI ? QuantaPermissions.ISOLATED
                    : QuantaPermissions.GATED;
            }
            if (level == QuantaPermissions.GATED) {
                mask &= ~DANGEROUS;
            }
            if (level == QuantaPermissions.ISOLATED) {
                mask = BIT_UI;
            }
            return new Record(mask, denied,
                level == QuantaPermissions.ISOLATED,
                old.getString("plugin_fp_" + pid, ""), generation + 1,
                System.currentTimeMillis(), 0, 0, level);
        } catch (Throwable t) {
            QuantaLog.e("PermV2", "[permv2] convert failed " + pid, t);
            return null;
        }
    }

    private static boolean oldVerified(SharedPreferences old, String pid) {
        try {
            String stored = old.getString("plugin_tag_" + pid, null);
            String secret = appContext.getSharedPreferences(
                "quanta_perm_secret", Context.MODE_PRIVATE)
                .getString("secret", null);
            if (stored == null || secret == null) {
                return false;
            }
            for (boolean withFp : new boolean[]{true, false}) {
                String payload = pid + "\n"
                    + old.getString("plugin_perms_" + pid, "<none>") + "\n"
                    + old.getString("plugin_denied_" + pid, "<none>") + "\n"
                    + (old.contains("plugin_level_" + pid)
                        ? String.valueOf(old.getInt("plugin_level_" + pid, 0))
                        : "<none>")
                    + (withFp ? "\n" + old.getString(
                        "plugin_fp_" + pid, "<none>") : "");
                Mac mac = Mac.getInstance("HmacSHA256");
                mac.init(new SecretKeySpec(
                    Base64.decode(secret, Base64.NO_WRAP), "HmacSHA256"));
                if (stored.equals(Base64.encodeToString(
                        mac.doFinal(payload.getBytes("UTF-8")),
                        Base64.NO_WRAP))) {
                    return true;
                }
            }
            return false;
        } catch (Throwable t) {
            QuantaLog.e("PermV2", "[permv2] old verify failed " + pid, t);
            return false;
        }
    }

    private static SharedPreferences prefs() {
        return appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static void writeRecord(String pluginId, Record record) {
        synchronized (pendingWrites) {
            if (appContext == null) {
                pendingWrites.put(pluginId, record);
                pendingRemovals.remove(pluginId);
                QuantaLog.w("PermV2", "[permv2] write deferred, context"
                    + " not ready " + pluginId);
                return;
            }
        }
        try {
            String encoded = encode(record);
            if (encoded == null) {
                QuantaLog.e("PermV2", "[permv2] write failed encode " + pluginId);
                return;
            }
            boolean ok = prefs().edit().putString("rec_" + pluginId, encoded).commit();
            if (ok) {
                Record current = snapshot.get(pluginId);
                if (current == null || record.updatedAt >= current.updatedAt) {
                    snapshot.put(pluginId, record);
                }
                generation++;
                if (pendingRecovery.remove(pluginId)) {
                    unverifiable.remove(pluginId);
                    QuantaPermissionsPage.refreshPermissionsPage();
                }
            }
            QuantaLog.i("PermV2", "[permv2] write " + (ok ? "ok " : "failed ")
                + pluginId + " generation=" + generation);
        } catch (Throwable t) {
            QuantaLog.e("PermV2", "[permv2] write failed " + pluginId, t);
        }
    }

    private static String encode(Record record) {
        try {
            String body = "4|" + record.mask + "|" + record.deniedMask + "|"
                + (record.isolated ? 1 : 0) + "|"
                + URLEncoder.encode(record.fingerprint, "UTF-8") + "|"
                + record.generation + "|" + record.updatedAt + "|"
                + record.analyzerMask + "|" + record.pendingMask + "|0|0|"
                + record.level;
            return body + "|" + Base64.encodeToString(
                hmac(body), Base64.NO_WRAP);
        } catch (Throwable t) {
            QuantaLog.e("PermV2", "[permv2] encode failed", t);
            return null;
        }
    }

    private static Record decode(String pid, String encoded) {
        try {
            int cut = encoded == null ? -1 : encoded.lastIndexOf('|');
            if (cut <= 0) {
                QuantaLog.w("PermV2", "[permv2] decode failed " + pid
                    + " reason=malformed-no-tag unverifiable");
                return null;
            }
            String body = encoded.substring(0, cut);
            byte[] tag;
            try {
                tag = Base64.decode(encoded.substring(cut + 1),
                    Base64.NO_WRAP);
            } catch (Throwable t) {
                QuantaLog.w("PermV2", "[permv2] decode failed " + pid
                    + " reason=malformed-tag unverifiable", t);
                return null;
            }
            SecretKey keyStoreKey = null;
            String keyStoreReason;
            try {
                keyStoreKey = keyStoreKey(false);
                keyStoreReason = keyStoreKey == null ? "key-missing" : null;
            } catch (Throwable t) {
                keyStoreReason = "unavailable:" + reason(t);
            }
            if (keyStoreKey != null) {
                try {
                    if (MessageDigest.isEqual(tag, hmac(body, keyStoreKey))) {
                        return verifiedRecord(pid, encoded, "keystore");
                    }
                    keyStoreReason = "tag-mismatch";
                } catch (Throwable t) {
                    keyStoreReason = "verify-failed:" + reason(t);
                    keyStoreKey = null;
                }
            }
            String fallbackReason;
            try {
                SecretKey fallback = existingFallbackKey();
                if (fallback == null) {
                    fallbackReason = "no-stored-secret";
                } else if (MessageDigest.isEqual(tag, hmac(body, fallback))) {
                    Record record = verifiedRecord(pid, encoded, "fallback");
                    if (record != null) {
                        QuantaLog.i("PermV2", "[permv2] decode ok " + pid
                            + " keySource=fallback keystore="
                            + keyStoreReason);
                        if (keyStoreKey != null) {
                            migrateToKeyStore(pid, encoded, body,
                                keyStoreKey);
                        }
                    }
                    return record;
                } else {
                    fallbackReason = "tag-mismatch";
                }
            } catch (Throwable t) {
                fallbackReason = "unavailable:" + reason(t);
            }
            QuantaLog.w("PermV2", "[permv2] decode failed " + pid
                + " keystore=" + keyStoreReason + " fallback="
                + fallbackReason + " unverifiable");
            return null;
        } catch (Throwable t) {
            QuantaLog.w("PermV2", "[permv2] decode failed " + pid, t);
            return null;
        }
    }

    private static Record verifiedRecord(String pid, String encoded,
            String keySource) {
        Record record = parseBody(encoded);
        if (record == null) {
            QuantaLog.w("PermV2", "[permv2] decode failed " + pid
                + " reason=malformed-body keySource=" + keySource
                + " unverifiable");
        }
        return record;
    }

    private static void migrateToKeyStore(String pid, String encoded,
            String body, SecretKey keyStoreKey) {
        String attempt = pid + "\n" + encoded;
        if (!keyMigrationAttempted.add(attempt)) {
            QuantaLog.w("PermV2", "[permv2] key migration skipped " + pid
                + " already attempted this process, fallback record kept");
            return;
        }
        try {
            String resigned = body + "|" + Base64.encodeToString(
                hmac(body, keyStoreKey), Base64.NO_WRAP);
            synchronized (pendingWrites) {
                if (!encoded.equals(prefs().getString("rec_" + pid, null))) {
                    QuantaLog.w("PermV2", "[permv2] key migration skipped "
                        + pid + " record changed, newer record kept");
                    return;
                }
                if (prefs().edit().putString("rec_" + pid, resigned)
                        .commit()) {
                    keyMigrationAttempted.remove(attempt);
                    QuantaLog.i("PermV2", "[permv2] key migration ok " + pid
                        + " keySource=fallback->keystore");
                } else {
                    QuantaLog.e("PermV2", "[permv2] key migration failed "
                        + pid + " commit=false fallback record kept");
                }
            }
        } catch (Throwable t) {
            QuantaLog.e("PermV2", "[permv2] key migration failed " + pid
                + " fallback record kept", t);
        }
    }

    private static String reason(Throwable t) {
        String message = t.getMessage();
        return t.getClass().getSimpleName()
            + (message == null || message.isEmpty() ? "" : ": " + message);
    }

    private static Record parseBody(String encoded) {
        try {
            int cut = encoded.lastIndexOf('|');
            String[] parts = (cut <= 0 ? encoded
                : encoded.substring(0, cut)).split("\\|", -1);
            if (parts.length == 7 && "2".equals(parts[0])) {
                return new Record(Integer.parseInt(parts[1]),
                    Integer.parseInt(parts[2]), "1".equals(parts[3]),
                    URLDecoder.decode(parts[4], "UTF-8"),
                    Long.parseLong(parts[5]), Long.parseLong(parts[6]));
            }
            if (parts.length == 11 && "3".equals(parts[0])) {
                return new Record(Integer.parseInt(parts[1]),
                    Integer.parseInt(parts[2]), "1".equals(parts[3]),
                    URLDecoder.decode(parts[4], "UTF-8"),
                    Long.parseLong(parts[5]), Long.parseLong(parts[6]),
                    Integer.parseInt(parts[7]), Integer.parseInt(parts[8]));
            }
            if (parts.length != 12 || !"4".equals(parts[0])) {
                return null;
            }
            return new Record(Integer.parseInt(parts[1]),
                Integer.parseInt(parts[2]), "1".equals(parts[3]),
                URLDecoder.decode(parts[4], "UTF-8"),
                Long.parseLong(parts[5]), Long.parseLong(parts[6]),
                Integer.parseInt(parts[7]), Integer.parseInt(parts[8]),
                Integer.parseInt(parts[11]));
        } catch (Throwable t) {
            QuantaLog.w("PermV2", "[permv2] stored record parse failed", t);
            return null;
        }
    }

    public static boolean isUnverifiable(String pluginId) {
        return pluginId != null && unverifiable.containsKey(pluginId);
    }

    public static int unverifiableMask(String pluginId) {
        Record record = pluginId == null ? null : unverifiable.get(pluginId);
        return record == null ? 0 : record.mask & ~BIT_UI;
    }

    public static void confirmRecoveryAsync(final String pluginId) {
        QuantaLog.i("PermV2", "[permv2] recovery confirm tapped " + pluginId);
        final Record stored = pluginId == null ? null
            : unverifiable.get(pluginId);
        if (stored == null) {
            QuantaLog.e("PermV2", "[permv2] recovery confirm failed "
                + pluginId + " nothing unverifiable");
            return;
        }
        final Record next = new Record(stored.mask, stored.deniedMask,
            stored.isolated, stored.fingerprint, generation + 1,
            System.currentTimeMillis(), stored.analyzerMask,
            stored.pendingMask, stored.level);
        executeGuarded(new Runnable() {
            @Override
            public void run() {
                writeRecord(pluginId, next);
                if (pendingWrites.get(pluginId) == next) {
                    pendingRecovery.add(pluginId);
                    QuantaLog.w("PermV2", "[permv2] recovery confirm"
                        + " deferred, context not ready " + pluginId);
                } else if (next.equals(snapshot.get(pluginId))) {
                    unverifiable.remove(pluginId);
                    QuantaLog.i("PermV2", "[permv2] recovery confirm ok "
                        + pluginId + " mask=" + maskCsv(next.mask));
                    QuantaPermissionsPage.refreshPermissionsPage();
                } else {
                    QuantaLog.e("PermV2", "[permv2] recovery confirm failed "
                        + pluginId + " record kept unverifiable");
                }
            }
        });
    }

    private static byte[] hmac(String body) throws Exception {
        return hmac(body, key());
    }

    private static byte[] hmac(String body, SecretKey key) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(key);
        return mac.doFinal(body.getBytes("UTF-8"));
    }

    private static SecretKey key() throws Exception {
        try {
            SecretKey keyStoreKey = keyStoreKey(true);
            if (keyStoreKey != null) {
                return keyStoreKey;
            }
            QuantaLog.e("PermV2", "[permv2] keystore key null,"
                + " fallback secret");
        } catch (Throwable t) {
            QuantaLog.e("PermV2", "[permv2] keystore unavailable, fallback secret", t);
        }
        SecretKey fallback = existingFallbackKey();
        if (fallback != null) {
            return fallback;
        }
        byte[] fresh = new byte[32];
        new SecureRandom().nextBytes(fresh);
        String saved = Base64.encodeToString(fresh, Base64.NO_WRAP);
        prefs().edit().putString(FALLBACK_SECRET, saved).commit();
        fallbackKey = new SecretKeySpec(fresh, "HmacSHA256");
        QuantaLog.i("PermV2", "[permv2] fallback secret created"
            + " keySource=fallback");
        return fallbackKey;
    }

    private static SecretKey keyStoreKey(boolean create) throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if (!store.containsAlias(KEY_ALIAS)) {
            if (!create) {
                return null;
            }
            KeyGenerator generator = KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_HMAC_SHA256, "AndroidKeyStore");
            generator.init(new KeyGenParameterSpec.Builder(KEY_ALIAS,
                KeyProperties.PURPOSE_SIGN | KeyProperties.PURPOSE_VERIFY)
                .build());
            generator.generateKey();
            QuantaLog.i("PermV2", "[permv2] keystore key created");
        }
        return (SecretKey) store.getKey(KEY_ALIAS, null);
    }

    private static SecretKey existingFallbackKey() {
        if (fallbackKey != null) {
            return fallbackKey;
        }
        String saved = prefs().getString(FALLBACK_SECRET, null);
        if (saved == null) {
            return null;
        }
        fallbackKey = new SecretKeySpec(
            Base64.decode(saved, Base64.NO_WRAP), "HmacSHA256");
        return fallbackKey;
    }
}
