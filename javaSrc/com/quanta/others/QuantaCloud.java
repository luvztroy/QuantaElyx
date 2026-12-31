package com.quanta.others;

import com.quanta.core.QuantaClient;
import com.quanta.core.QuantaConfig;
import com.quanta.core.QuantaDexLoader;
import com.quanta.core.QuantaLog;
import com.quanta.core.QuantaServerConfig;
import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.ConcurrentModificationException;
import java.util.Date;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

public class QuantaCloud {

    private static final String BOT_USERNAME = "quantacloudbot";
    private static final String[] SENSITIVE_WORDS = {
        "api", "key", "token", "secret", "password", "auth", "credential"
    };
    private static final String[] QUANTA_PREFS_FILES = {
        "quanta_bookmarks", "quanta_recent_chats", "quanta_search"
    };
    private static final String[] CLIENT_PREFS_FILES = {
        "exteraconfig", "aiConfig", "pillstackconfig", "custompills", "mainconfig",
        "mainconfig1", "mainconfig2", "mainconfig3", "mainconfig4"
    };
    private static final String[] CLIENT_HARD_DENY = {"pushString2", "pushAuthKey"};
    private static final String[] CLIENT_DENY_PREFIXES = {"proxy"};
    private static final Set<String> EXTERA_EXCLUDED_KEYS = new HashSet<String>(Arrays.asList(
        "pluginsUnknownSources", "editingIconPackId", "iconPacksLayout", "iconPacksHidden",
        "updateScheduleTimestamp", "sdkUpdateScheduleTimestamp", "selectedService",
        "selectedServiceId", "lastActivePillId", "customWeatherLocation",
        "customWeatherAddress", "debugCameraMetrics", "forceCompactSavedMusic",
        "disableApiRequests", "disableChatFadeWallpaperBlend",
        "chatFadeUseWhiteBackground", "heapMonitorEnabled", "heapMonitorLimitMb"));
    private static final Map<String, Set<String>> CLIENT_ALLOW = new java.util.HashMap<String, Set<String>>();

    private static Class<?> backendClass = null;
    private static boolean backendInited = false;
    private static int backendAccount = -1;
    private static String pendingAutoSync = null;
    private static int autoSyncGeneration = 0;
    private static boolean autoSyncDirty = false;
    private static Object connectionObserver = null;
    private static Object connectionCenter = null;
    private static int connectionObserverAccount = -1;
    private static boolean loadFailed = false;
    private static boolean backendFetchFailed = false;

    private static String pendingPluginHash = null;
    private static String pendingClientHash = null;
    private static boolean cloudInfoFetched = false;
    private static boolean cloudInfoDone = false;
    private static String cloudInfoError = null;
    private static double cloudInfoStartedAt = 0;
    private static double cloudInfoRetryAt = 0;
    private static boolean cloudClientInfoFetched = false;
    private static boolean cloudClientInfoDone = false;
    private static String cloudClientInfoError = null;
    private static double cloudClientInfoStartedAt = 0;
    private static double cloudClientInfoRetryAt = 0;
    private static String cloudStatusLogged = null;
    private static String cloudContentsState = "idle";
    private static JSONObject cloudContents = new JSONObject();
    private static boolean cloudContentsPluginError = false;
    private static int cloudInspectRetries = 0;
    private static boolean restorePluginApplied = false;
    private static String restorePluginError = null;
    private static boolean deletePluginDeleted = false;
    private static Object[] cloudDeleteLoading;
    private static final java.util.concurrent.atomic.AtomicBoolean cloudDeleteRunning =
        new java.util.concurrent.atomic.AtomicBoolean();
    private static final java.util.concurrent.atomic.AtomicInteger cloudOwnerSeq =
        new java.util.concurrent.atomic.AtomicInteger();
    private static volatile int cloudDeleteOwner;
    private static volatile int cloudGeneration;

    private static int claimCloud(java.util.concurrent.atomic.AtomicBoolean running) {
        if (!running.compareAndSet(false, true)) return 0;
        int owner = cloudOwnerSeq.incrementAndGet();
        cloudDeleteOwner = owner;
        return owner;
    }

    private static void releaseCloud(java.util.concurrent.atomic.AtomicBoolean running,
            int owner, String label) {
        synchronized (QuantaCloud.class) {
            int current = cloudDeleteOwner;
            if (owner != 0 && owner == current) {
                running.set(false);
                cloudDeleteOwner = 0;
                QuantaClient.i("[memory] cloud flag released label=" + label
                    + " owner=" + owner);
            } else {
                QuantaClient.i("[memory] cloud flag stale release skipped label="
                    + label + " owner=" + owner + " current=" + current);
            }
        }
    }

    static {
        CLIENT_ALLOW.put("aiConfig", new HashSet<String>(Arrays.asList("roles")));
        CLIENT_ALLOW.put("pillstackconfig",
            new HashSet<String>(Arrays.asList("activePills", "hiddenPills")));
        CLIENT_ALLOW.put("custompills", new HashSet<String>(Arrays.asList("pills")));
        CLIENT_ALLOW.put("mainconfig", new HashSet<String>(Arrays.asList(
            "ChatSwipeAction", "mediaColumnsCount", "bubbleRadius", "fons_size")));
    }

    public static void init(String json) {
        QuantaClient.init(json);
    }

    public static boolean configured() {
        return BOT_USERNAME.length() > 0;
    }

    private static final String OWN_BOT_PREFS = "quanta_cloud_bot_private";
    private static final String OWN_BOT_KEY = "quanta_cloud_bot_token";
    private static volatile boolean ownBotValidating;
    private static volatile int ownBotValidationGen;
    private static volatile String ownBotStage = "";
    private static volatile String ownBotResult = "";
    private static volatile String ownBotResultUsername = "";

    private static Context appContext() {
        try {
            Class<?> launchClass = QuantaClient.cls("org.telegram.ui.LaunchActivity");
            Object activity = QuantaClient.field(launchClass, "instance");
            return activity instanceof Context ? (Context) activity : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static SharedPreferences ownBotPrefs() {
        Context context = appContext();
        return context == null ? null
            : context.getSharedPreferences(OWN_BOT_PREFS, Context.MODE_PRIVATE);
    }

    public static String activeBotUsername() {
        SharedPreferences prefs = ownBotPrefs();
        String username = prefs == null ? "" : prefs.getString("username", "");
        return username == null || username.isEmpty() ? BOT_USERNAME : username;
    }

    private static javax.crypto.SecretKey ownBotKey() throws Exception {
        java.security.KeyStore store = java.security.KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        java.security.Key key = store.getKey(OWN_BOT_KEY, null);
        if (key instanceof javax.crypto.SecretKey) {
            return (javax.crypto.SecretKey) key;
        }
        android.security.keystore.KeyGenParameterSpec spec =
            new android.security.keystore.KeyGenParameterSpec.Builder(OWN_BOT_KEY,
                android.security.keystore.KeyProperties.PURPOSE_ENCRYPT
                    | android.security.keystore.KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(android.security.keystore.KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(
                    android.security.keystore.KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build();
        javax.crypto.KeyGenerator generator = javax.crypto.KeyGenerator.getInstance(
            android.security.keystore.KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(spec);
        return generator.generateKey();
    }

    private static void saveOwnBot(String username, String token) throws Exception {
        javax.crypto.Cipher cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(javax.crypto.Cipher.ENCRYPT_MODE, ownBotKey());
        byte[] encrypted = cipher.doFinal(token.getBytes("UTF-8"));
        SharedPreferences prefs = ownBotPrefs();
        if (prefs == null || !prefs.edit().putString("username", username)
                .putString("token_cipher", android.util.Base64.encodeToString(
                    encrypted, android.util.Base64.NO_WRAP))
                .putString("token_iv", android.util.Base64.encodeToString(
                    cipher.getIV(), android.util.Base64.NO_WRAP)).commit()) {
            throw new Exception("save failed");
        }
    }

    private static void clearOwnBot() {
        SharedPreferences prefs = ownBotPrefs();
        if (prefs != null) {
            prefs.edit().clear().commit();
        }
        backendInited = false;
        cloudInfoFetched = false;
        cloudClientInfoFetched = false;
        cloudInfoDone = false;
        cloudClientInfoDone = false;
    }

    private static String normalizeBotUsername(String value) {
        String username = value == null ? "" : value.trim();
        if (username.startsWith("@")) {
            username = username.substring(1);
        }
        return username.matches("[A-Za-z][A-Za-z0-9_]{4,31}")
            && username.toLowerCase(Locale.US).endsWith("bot") ? username : "";
    }

    private static void validateOwnBot(final String token) {
        if (ownBotValidating) {
            QuantaClient.i("[cloud] own bot validation ignored: already running");
            return;
        }
        ownBotValidating = true;
        ownBotStage = "validating";
        ownBotResult = "";
        ownBotResultUsername = "";
        final int validationGen = ++ownBotValidationGen;
        QuantaClient.i("[cloud] own bot validation start");
        QuantaClient.newThread(new Runnable() {
            public void run() {
                try {
                    Thread.sleep(60000);
                } catch (Throwable ignored) {
                }
                if (ownBotValidating
                        && validationGen == ownBotValidationGen) {
                    ownBotValidating = false;
                    ownBotStage = "";
                    ownBotResult = "cloud_bot_storage_failed";
                    ownBotValidationGen++;
QuantaClient.w("[cloud] own bot validation timeout");
                    clearOwnBot();
                    QuantaClient.bulletinUi("error", QuantaClient.string(
                        "cloud_bot_storage_failed",
                        "This bot cannot store cloud backups"));
                }
            }
        }, "QuantaCloud-ownBotTimeout").start();
        QuantaClient.newThread(new Runnable() {
            public void run() {
                String failure = "cloud_bot_invalid";
                String detail = "format";
                String username = "";
                boolean asyncStarted = false;
                try {
                    if (!token.matches("[0-9]{6,}:[A-Za-z0-9_-]{30,}")) {
                        throw new Exception("format");
                    }
                    JSONObject result = null;
                    for (int attempt = 1; attempt <= 3 && result == null;
                            attempt++) {
                        ownBotStage = "validating " + attempt + "/3";
                        QuantaClient.i("[cloud] own bot getMe attempt=" + attempt
                            + " route=" + QuantaClient.networkState());
                        try {
                            java.net.HttpURLConnection connection =
                                QuantaClient.open("https://api.telegram.org/bot"
                                    + token + "/getMe");
                            connection.setConnectTimeout(10000);
                            connection.setReadTimeout(10000);
                            int code = connection.getResponseCode();
                            InputStream input = code >= 200 && code < 300
                                ? connection.getInputStream()
                                : connection.getErrorStream();
                            StringBuilder body = new StringBuilder();
                            if (input != null) {
                                byte[] buffer = new byte[4096];
                                int read;
                                while ((read = input.read(buffer)) != -1) {
                                    body.append(new String(buffer, 0, read,
                                        "UTF-8"));
                                }
                                input.close();
                            }
                            connection.disconnect();
                            JSONObject response =
                                new JSONObject(body.toString());
                            JSONObject found = response.optJSONObject("result");
                            if (code != 200 || !response.optBoolean("ok")
                                    || found == null
                                    || !found.optBoolean("is_bot")) {
                                detail = "getMe http=" + code;
                                throw new Exception("getMe");
                            }
                            result = found;
                        } catch (java.io.IOException e) {
                            detail = "network " + e.getClass().getSimpleName();
                            QuantaClient.w("[cloud] own bot getMe attempt="
                                + attempt + " failed detail=" + detail);
                            if (attempt == 3) {
                                failure = "update_failed_info";
                                throw e;
                            }
                        }
                    }
                    username = normalizeBotUsername(
                        result.optString("username"));
                    if (username.isEmpty()) {
                        detail = "getMe username";
                        throw new Exception("username");
                    }
                    final String botUsername = username;
                    detail = "save";
                    saveOwnBot(username, token);
                    backendInited = false;
                    cloudInfoFetched = false;
                    cloudClientInfoFetched = false;
                    ownBotStage = "storage";
                    if (!backendReady()) {
                        failure = "cloud_bot_storage_failed";
                        throw new Exception("backend");
                    }
                    asyncStarted = true;
                    backendCall("validateBot", new Class<?>[]{Runnable.class},
                        new Runnable() {
                            public void run() {
                                if (validationGen != ownBotValidationGen) {
                                    return;
                                }
                                ownBotValidating = false;
                                ownBotStage = "";
                                Boolean ok = backendBool("lastOk");
                                if (ok != null && ok) {
                                    ownBotResult = "cloud_bot_saved";
                                    ownBotResultUsername = botUsername;
                                    QuantaClient.i("[cloud] own bot saved username="
                                        + botUsername);
                                    QuantaClient.bulletinUi("success",
                                        QuantaClient.string("cloud_bot_saved",
                                            "Own bot saved"));
                                } else {
                                    ownBotResult = "cloud_bot_storage_failed";
                                    ownBotResultUsername = botUsername;
                                    String error = backendString("lastError");
                                    QuantaClient.w("[cloud] own bot storage failed username="
                                        + botUsername + " error=" + error);
                                    clearOwnBot();
                                    QuantaClient.bulletinUi("error",
                                        QuantaClient.string("cloud_bot_storage_failed",
                                            "This bot cannot store cloud backups"));
                                }
                            }
                        });
                    return;
                } catch (Throwable t) {
                    asyncStarted = false;
                    ownBotStage = "";
                    ownBotResult = failure;
                    ownBotResultUsername = username;
                    QuantaClient.w("[cloud] own bot validation failed username=" + username
                        + " reason=" + failure + " detail=" + detail);
                    if ("cloud_bot_storage_failed".equals(failure)) {
                        clearOwnBot();
                    }
                    QuantaClient.bulletinUi("error", QuantaClient.string(failure,
                        "update_failed_info".equals(failure)
                            ? "Check your connection and try again"
                            : "Bot username or token is invalid")
                        .replace("{username}", username));
                } finally {
                    if (!asyncStarted) {
                        ownBotValidating = false;
                    }
                }
            }
        }, "QuantaCloud-ownBot").start();
    }

    public static void nativeConfigureBot(String token) {
        QuantaClient.i("[cloud] configure bot validate requested");
        validateOwnBot(token == null ? "" : token.replaceAll("\\s+", ""));
    }

    public static void nativeRemoveOwnBot() {
        ownBotValidationGen++;
        ownBotValidating = false;
        ownBotStage = "";
        ownBotResult = "";
        ownBotResultUsername = "";
        clearOwnBot();
        QuantaClient.i("[cloud] own bot removed, default restored");
        QuantaClient.bulletinUi("success", QuantaClient.string(
            "cloud_bot_removed", "Own bot removed"));
    }

    public static void teardown() {
        ownBotValidationGen++;
        ownBotValidating = false;
        ownBotStage = "";
        ownBotResult = "";
        ownBotResultUsername = "";
        synchronized (QuantaCloud.class) {
            pendingAutoSync = null;
            pendingPluginHash = null;
            pendingClientHash = null;
        }
        removeConnectionObserver();
        try {
            if (backendClass != null) {
                backendClass.getMethod("teardown").invoke(null);
            }
        } catch (Throwable t) {
            QuantaClient.e("[memory] cloud backup teardown failed: " + t);
        }
        resetBackend();
        Object[] loading = cloudDeleteLoading;
        cloudDeleteLoading = null;
        cloudGeneration++;
        cloudDeleteRunning.set(false);
        cloudDeleteOwner = 0;
        if (loading != null) {
            QuantaClient.dismissLoading(loading, "cloud delete", null);
        }
        QuantaClient.i("[memory] cloud teardown observer/backend/flags cleared");
    }

    static void resetBackend() {
        backendClass = null;
        backendInited = false;
        backendAccount = -1;
        loadFailed = false;
        backendFetchFailed = false;
    }

    public static void accountSwitched() {
        backendInited = false;
        backendAccount = -1;
        cloudInfoFetched = false;
        cloudInfoDone = false;
        cloudInfoError = null;
        cloudClientInfoFetched = false;
        cloudClientInfoDone = false;
        cloudClientInfoError = null;
        cloudInfoStartedAt = 0;
        cloudInfoRetryAt = 0;
        cloudClientInfoStartedAt = 0;
        cloudClientInfoRetryAt = 0;
        cloudStatusLogged = null;
        QuantaClient.i("[cloud] account switch, backend account refresh pending");
        synchronized (QuantaCloud.class) {
            if (pendingAutoSync == null) {
                return;
            }
        }
        QuantaClient.runUi(new Runnable() {
            public void run() {
                connectionChanged();
            }
        });
    }

    private static int selectedAccount() {
        try {
            Class<?> userConfig = QuantaClient.cls("org.telegram.messenger.UserConfig");
            return ((Number) QuantaClient.field(userConfig, "selectedAccount")).intValue();
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaCloud", "selectedAccount failed", t);
            return -1;
        }
    }

    private static int connectionState(int account) {
        try {
            Class<?> manager = QuantaClient.cls("org.telegram.tgnet.ConnectionsManager");
            Object instance = QuantaClient.call(manager, "getInstance",
                new Class<?>[]{int.class}, account);
            Object state = QuantaClient.call(instance, "getConnectionState",
                new Class<?>[0]);
            return state instanceof Number ? ((Number) state).intValue() : -1;
        } catch (Throwable t) {
            QuantaClient.w("[cloud] connection state unavailable, autosync not gated: " + t);
            return 3;
        }
    }

    private static boolean autoSyncConnected(String pending) {
        int account = selectedAccount();
        int state = account < 0 ? 3 : connectionState(account);
        if (state == 3) {
            return true;
        }
        synchronized (QuantaCloud.class) {
            pendingAutoSync = pending;
        }
        QuantaClient.i("[cloud] autosync waiting for connection account=" + account
            + " state=" + state + " pending=" + pending);
        registerConnectionObserver(account);
        return false;
    }

    private static void registerConnectionObserver(final int account) {
        QuantaClient.runUi(new Runnable() {
            public void run() {
                try {
                    synchronized (QuantaCloud.class) {
                        if (pendingAutoSync == null
                                || (connectionObserver != null
                                    && connectionObserverAccount == account)) {
                            return;
                        }
                    }
                    removeConnectionObserver();
                    Class<?> centerClass = QuantaClient.cls(
                        "org.telegram.messenger.NotificationCenter");
                    final Object center = QuantaClient.call(centerClass, "getInstance",
                        new Class<?>[]{int.class}, account);
                    final int event = centerClass.getField("didUpdateConnectionState")
                        .getInt(null);
                    Class<?> delegateClass = QuantaClient.cls(
                        "org.telegram.messenger.NotificationCenter$NotificationCenterDelegate");
                    Object observer = java.lang.reflect.Proxy.newProxyInstance(
                        delegateClass.getClassLoader(), new Class<?>[]{delegateClass},
                        new java.lang.reflect.InvocationHandler() {
                            public Object invoke(Object proxy,
                                    java.lang.reflect.Method method, Object[] args) {
                                if ("equals".equals(method.getName())) {
                                    return proxy == args[0];
                                }
                                if ("hashCode".equals(method.getName())) {
                                    return System.identityHashCode(proxy);
                                }
                                if ("toString".equals(method.getName())) {
                                    return "QuantaCloudConnectionObserver";
                                }
                                if ("didReceivedNotification".equals(method.getName())) {
                                    connectionChanged();
                                }
                                return com.quanta.core.QuantaClient.proxyDefault(method);
                            }
                        });
                    synchronized (QuantaCloud.class) {
                        connectionObserver = observer;
                        connectionCenter = center;
                        connectionObserverAccount = account;
                    }
                    QuantaClient.call(center, "addObserver",
                        new Class<?>[]{delegateClass, int.class}, observer, event);
                    connectionChanged();
                } catch (Throwable t) {
                    QuantaClient.w("[cloud] connection observer failed, autosync deferred: " + t);
                }
            }
        });
    }

    private static void removeConnectionObserver() {
        Object observer;
        Object center;
        synchronized (QuantaCloud.class) {
            observer = connectionObserver;
            center = connectionCenter;
            connectionObserver = null;
            connectionCenter = null;
            connectionObserverAccount = -1;
        }
        if (observer == null || center == null) {
            return;
        }
        try {
            Class<?> centerClass = QuantaClient.cls(
                "org.telegram.messenger.NotificationCenter");
            int event = centerClass.getField("didUpdateConnectionState").getInt(null);
            QuantaClient.removeObserverMain(center, observer, event,
                "cloud connection");
        } catch (Throwable t) {
            QuantaClient.e("[memory] cloud connection observer remove failed: " + t);
        }
    }

    private static void connectionChanged() {
        String pending;
        synchronized (QuantaCloud.class) {
            pending = pendingAutoSync;
        }
        if (pending == null) {
            removeConnectionObserver();
            return;
        }
        int account = selectedAccount();
        if (account >= 0 && connectionObserverAccount >= 0
                && account != connectionObserverAccount) {
            removeConnectionObserver();
            if (!autoSyncConnected(pending)) {
                return;
            }
        } else if (account >= 0 && connectionState(account) != 3) {
            return;
        }
        synchronized (QuantaCloud.class) {
            if (!pending.equals(pendingAutoSync)) {
                return;
            }
            pendingAutoSync = null;
        }
        removeConnectionObserver();
        QuantaClient.i("[cloud] autosync connection ready account=" + account
            + " pending=" + pending);
        if ("upload".equals(pending)) {
            synchronized (QuantaCloud.class) {
                autoSyncDirty = false;
            }
            autoSyncUpload();
        }
    }

    public static boolean backendReady() {
        if (backendClass == null) {
            try {
                if (!QuantaDexLoader.isReady(QuantaClient.dex)) {
                    return false;
                }
                Class<?> launchClass = QuantaClient.cls("org.telegram.ui.LaunchActivity");
                Object activity = QuantaClient.field(launchClass, "instance");
                if (activity == null) {
                    return false;
                }
                backendClass = QuantaDexLoader.loadClass("plugins.dex",
                    "com.quanta.others.plugins.QuantaCloudBackup",
                    activity.getClass().getClassLoader());
                QuantaClient.i("cloud backup: backend loaded");
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaCloud", "backendReady: caught Throwable", t);
                if (!backendFetchFailed) {
                    backendFetchFailed = true;
                    QuantaClient.e("cloud backup: backend fetch failed: " + t
                        + " cause: " + t.getCause());
                }
            }
        }
        if (backendClass == null) {
            return false;
        }
        int account = selectedAccount();
        if (!backendInited || account != backendAccount) {
            try {
                Class<?> launchClass = QuantaClient.cls("org.telegram.ui.LaunchActivity");
                Object activity = QuantaClient.field(launchClass, "instance");
                if (activity == null) {
                    return false;
                }
                QuantaClient.call(backendClass, "init",
                    new Class<?>[]{Context.class, int.class, String.class},
                    activity, account, activeBotUsername());
                if (backendInited) {
                    QuantaClient.i("[cloud] backend account refreshed account=" + account);
                }
                backendAccount = account;
                backendInited = true;
                loadFailed = false;
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaCloud", "backendReady: caught Throwable", t);
                if (!loadFailed) {
                    loadFailed = true;
                    QuantaClient.e("cloud backup: backend load failed: " + t);
                }
                return false;
            }
        }
        return true;
    }

    private static java.lang.reflect.Method backendMethod(String name, Class<?>... sig) {
        if (backendClass == null) {
            return null;
        }
        try {
            return backendClass.getMethod(name, sig);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaCloud", "backendMethod: caught Throwable", t);
            return null;
        }
    }

    private static Object backendInvoke(String name, Object... args) throws Exception {
        if (backendClass == null && !backendReady()) {
            return null;
        }
        java.lang.reflect.Method method = backendClass.getMethod(name,
            sigOf(args));
        return method.invoke(null, args);
    }

    private static Class<?>[] sigOf(Object[] args) {
        Class<?>[] sig = new Class<?>[args.length];
        for (int idx = 0; idx < args.length; idx++) {
            sig[idx] = args[idx] == null ? Object.class : args[idx].getClass();
        }
        return sig;
    }

    static Object backendCall(String name, Class<?>[] sig, Object... args) throws Exception {
        if (!backendReady()) {
            throw new IllegalStateException("backend not ready");
        }
        java.lang.reflect.Method method = backendClass.getMethod(name, sig);
        return method.invoke(null, args);
    }

    static Long backendLong(String name, Object... args) {
        try {
            Object value = backendInvoke(name, args);
            return value instanceof Number ? ((Number) value).longValue() : null;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaCloud", "backendLong: caught Throwable", t);
            return null;
        }
    }

    static Integer backendInt(String name, Object... args) {
        Long value = backendLong(name, args);
        return value == null ? null : value.intValue();
    }

    static Boolean backendBool(String name, Object... args) {
        try {
            Object value = backendInvoke(name, args);
            return value instanceof Boolean ? (Boolean) value : null;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaCloud", "backendBool: caught Throwable", t);
            return null;
        }
    }

    static String backendString(String name, Object... args) {
        try {
            Object value = backendInvoke(name, args);
            return value == null ? null : String.valueOf(value);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaCloud", "backendString: caught Throwable", t);
            return null;
        }
    }

    private static Runnable cloudDone(final String op) {
        final int gen = cloudGeneration;
        final int clientGen = QuantaClient.lifecycleGeneration();
        final int deleteOwner = cloudDeleteOwner;
        return new Runnable() {
            public void run() {
                if (gen != cloudGeneration
                        || !QuantaClient.lifecycleCurrent(clientGen)) {
                    QuantaClient.i("[memory] cloud op done stale skipped op=" + op);
                    if ("delete".equals(op) || "client_delete".equals(op)) {
                        releaseCloud(cloudDeleteRunning, deleteOwner,
                            "delete-stale");
                    }
                    return;
                }
                cloudOpDone(op, deleteOwner);
            }
        };
    }

    private static boolean clientOpsReady() {
        return backendReady() && backendMethod("uploadClient", String.class, String.class,
            Runnable.class) != null;
    }

    static boolean cloudInclude(String key) {
        Object value = QuantaClient.storeGet(key);
        return !(value instanceof Boolean) || (Boolean) value;
    }

    private static boolean pluginBackupSelected() {
        return cloudInclude("cloud_include_quanta")
            || cloudInclude("cloud_include_plugins")
            || cloudInclude("cloud_include_presets");
    }

    private static String selectiveBackupLog() {
        return "[cloud] selective backup quanta="
            + cloudInclude("cloud_include_quanta")
            + " plugins=" + cloudInclude("cloud_include_plugins")
            + " presets=" + cloudInclude("cloud_include_presets")
            + " app=" + cloudInclude("cloud_include_app");
    }

    private static boolean clientUploadWanted() {
        return clientOpsReady() && cloudInclude("cloud_include_app");
    }

    private static boolean startClientUpload(String op) {
        try {
            if (!clientUploadWanted()) {
                return false;
            }
            JSONObject payload = gatherClientSettings();
            if (payload == null) {
                return false;
            }
            String payloadHash = payloadHash(payload);
            Object storedHash = QuantaClient.storeGet("cloud_last_client_hash");
            if (payloadHash != null && storedHash instanceof String
                    && payloadHash.equals(storedHash)) {
                QuantaClient.i("[PluginEngine] client upload skipped: no changes ("
                    + clientSlug() + ")");
                return false;
            }
            pendingClientHash = payloadHash;
            String payloadJson = QuantaClient.pythonDumps(payload, false);
            QuantaClient.i("[PluginEngine] client upload started: " + clientSlug()
                + " " + payloadJson.length() + " bytes");
            backendCall("uploadClient",
                new Class<?>[]{String.class, String.class, Runnable.class},
                clientSlug(), payloadJson, cloudDone(op));
            return true;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaCloud", "startClientUpload: caught Throwable", t);
            QuantaClient.e("[PluginEngine] client upload start failed: " + t);
            return false;
        }
    }

    private static boolean startClientDownload(String op) {
        try {
            if (!clientOpsReady()) {
                return false;
            }
            backendCall("downloadClient",
                new Class<?>[]{String.class, Runnable.class},
                clientSlug(), cloudDone(op));
            return true;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaCloud", "startClientDownload: caught Throwable", t);
            QuantaClient.e("[PluginEngine] client download start failed: " + t);
            return false;
        }
    }

    private static boolean startClientDelete(String op) {
        try {
            if (!clientOpsReady()) {
                return false;
            }
            backendCall("deleteClientBackup",
                new Class<?>[]{String.class, Runnable.class},
                clientSlug(), cloudDone(op));
            return true;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaCloud", "startClientDelete: caught Throwable", t);
            QuantaClient.e("[PluginEngine] client delete start failed: " + t);
            return false;
        }
    }

    static void cloudLog(String op, boolean ok, String detail) {
        try {
            String msg = "[PluginEngine] cloud " + op + ": " + (ok ? "ok" : "failed");
            if (detail != null && detail.length() > 0) {
                msg += " (" + detail + ")";
            }
            boolean timeout = detail != null && detail.contains("timeout");
            QuantaServerConfig.Telemetry.event("cloud_result",
                ok ? "ok" : "failed", ok ? "" : timeout ? "timeout" : "failed", op, 0);
            if (ok || "busy".equals(detail)
                    || (detail != null && detail.endsWith("error=busy"))) {
                QuantaClient.i(msg);
            } else if (timeout) {
                QuantaClient.w(msg);
            } else {
                QuantaClient.e(msg);
            }
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaCloud", "cloudLog: caught Throwable", ignored);
        }
    }

    public static String payloadHash(JSONObject payload) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] raw = QuantaClient.pythonDumps(payload, true).getBytes("UTF-8");
            byte[] hash = digest.digest(raw);
            StringBuilder hex = new StringBuilder();
            for (byte value : hash) {
                hex.append(String.format("%02x", value & 0xff));
            }
            return hex.toString();
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaCloud", "payloadHash: caught Throwable", t);
            return null;
        }
    }

    private static JSONObject pluginPayloadForHash(JSONObject payload) {
        try {
            JSONObject data = new JSONObject(payload.toString());
            stripInternalKeys(data);
            JSONObject plugins = data.optJSONObject("plugins");
            if (plugins != null) {
                JSONObject quanta = plugins.optJSONObject("quanta");
                if (quanta != null) {
                    JSONObject settings = quanta.optJSONObject("settings");
                    if (settings != null) {
                        settings.remove("cloud_last_plugin_hash");
                        settings.remove("cloud_last_client_hash");
                    }
                }
            }
            return data;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaCloud", "pluginPayloadForHash: caught Throwable", t);
            return payload;
        }
    }

    private static void stripInternalKeys(Object node) {
        try {
            if (node instanceof JSONObject) {
                JSONObject object = (JSONObject) node;
                java.util.List<String> remove = new java.util.ArrayList<String>();
                Iterator<String> keys = object.keys();
                while (keys.hasNext()) {
                    String key = keys.next();
                    if (com.quanta.core.QuantaConfig.isInternalKey(key)) {
                        remove.add(key);
                    } else {
                        stripInternalKeys(object.opt(key));
                    }
                }
                for (String key : remove) {
                    object.remove(key);
                }
            } else if (node instanceof JSONArray) {
                JSONArray array = (JSONArray) node;
                for (int i = 0; i < array.length(); i++) {
                    stripInternalKeys(array.opt(i));
                }
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaCloud", "stripInternalKeys: caught Throwable", t);
        }
    }

    private static void storeHash(String key, String value) {
        try {
            if (value != null && value.length() > 0) {
                QuantaClient.storeSet(key, value);
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaCloud", "storeHash: caught Throwable", t);
            QuantaClient.e("[PluginEngine] store hash setting failed: " + t);
        }
    }

    private static String cloudDateText(long tsMs) {
        if (tsMs <= 0) {
            return QuantaClient.string("cloud_never", "Never");
        }
        return new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US)
            .format(new Date(tsMs));
    }

    public static String backupStatusText() {
        long localTs = -1;
        long remoteTs = -1;
        long clientLast = -1;
        boolean pluginKnown = false;
        boolean clientKnown = backendReady() && backendMethod("fetchClientInfo",
            String.class, Runnable.class) == null;
        boolean ready = backendReady();
        if (ready) {
            try {
                Long local = backendLong("localUpdatedAt");
                Long remote = backendLong("cloudUpdatedAt");
                if (local != null) {
                    localTs = local;
                }
                if (remote != null) {
                    remoteTs = remote;
                }
                if (backendMethod("cloudInfoKnown") != null) {
                    Boolean known = backendBool("cloudInfoKnown");
                    pluginKnown = known != null && known;
                }
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaCloud", "backupStatusText: caught Throwable", t);
                QuantaClient.e("[PluginEngine] backup status timestamps failed: " + t);
            }
            if (backendMethod("clientUpdatedAt") != null) {
                try {
                    Long cRemote = backendLong("clientUpdatedAt");
                    Long cLocal = backendLong("clientLocalUpdatedAt", clientSlug());
                    Boolean known = backendBool("clientInfoKnown");
                    clientKnown = known != null && known;
                    long remoteValue = cRemote == null ? -1 : cRemote;
                    long localValue = cLocal == null ? -1 : cLocal;
                    clientLast = remoteValue > 0 ? remoteValue : localValue;
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.e("QuantaCloud", "backupStatusText: caught Throwable", t);
                    QuantaClient.e("[PluginEngine] backup status client timestamps failed: " + t);
                }
            }
        }
        long lastTs = remoteTs > 0 ? remoteTs : localTs;
        long combined = Math.max(lastTs, clientLast);
        String error = cloudInfoError != null ? cloudInfoError : cloudClientInfoError;
        String text;
        if (combined > 0) {
            text = QuantaClient.string("cloud_last_backup", "Last back up at {time}")
                .replace("{time}", cloudDateText(combined));
        } else if (!ready) {
            error = error == null ? "backend not ready" : error;
            text = QuantaClient.string("cloud_failed", "Cloud backup failed") + ": " + error;
        } else if (pluginKnown && clientKnown) {
            text = QuantaClient.string("cloud_no_backup", "No cloud backup found");
        } else if (error != null) {
            text = cloudErrorText(error) + ": " + error;
        } else if (cloudInfoStartedAt != 0
                && System.currentTimeMillis() / 1000.0 - cloudInfoStartedAt > 70) {
            error = "timeout";
            text = QuantaClient.string("cloud_failed", "Cloud backup failed") + ": " + error;
        } else {
            text = QuantaClient.string("cloud_checking", "Checking\u2026");
        }
        if (!text.equals(cloudStatusLogged)) {
            cloudStatusLogged = text;
            QuantaClient.d("[cloud] status: " + text + " remote=" + remoteTs + " local="
                + localTs + " client=" + clientLast + " known=" + pluginKnown + "/"
                + clientKnown + " error=" + error);
        }
        return text;
    }

    public static String nativeCloudData() {
        boolean backend = configured() && backendReady();
        boolean busyUpload = false;
        boolean busyRestore = false;
        if (backend) {
            try {
                if (backendMethod("currentOp") != null) {
                    String op = backendString("currentOp");
                    op = op == null ? "" : op;
                    busyUpload = op.equals("upload") || op.equals("uploadClient");
                    busyRestore = op.equals("download") || op.equals("downloadClient");
                } else {
                    Boolean busy = backendBool("isBusy");
                    if (busy != null && busy) {
                        busyUpload = true;
                        busyRestore = true;
                    }
                }
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaCloud", "nativeCloudData: caught Throwable", t);
                QuantaClient.e("[PluginEngine] cloud page busy status failed: " + t);
            }
            double now = System.currentTimeMillis() / 1000.0;
            if (cloudInfoFetched && !cloudInfoDone && cloudInfoStartedAt != 0
                    && now - cloudInfoStartedAt > 70) {
                cloudInfoDone = true;
                cloudInfoError = "timeout";
                cloudInfoRetryAt = now + 30;
                QuantaClient.w("[cloud] info fetch timeout, retry in 30s");
            }
            if (cloudClientInfoFetched && !cloudClientInfoDone
                    && cloudClientInfoStartedAt != 0
                    && now - cloudClientInfoStartedAt > 70) {
                cloudClientInfoDone = true;
                cloudClientInfoError = "timeout";
                cloudClientInfoRetryAt = now + 30;
                QuantaClient.w("[cloud] client info fetch timeout, retry in 30s");
            }
            boolean infoDue = !cloudInfoFetched || (cloudInfoDone && cloudInfoError != null
                && now >= cloudInfoRetryAt);
            boolean clientDue = backendMethod("fetchClientInfo", String.class,
                Runnable.class) != null
                && (!cloudClientInfoFetched || (cloudClientInfoDone
                    && cloudClientInfoError != null && now >= cloudClientInfoRetryAt));
            if (infoDue && now >= cloudInfoRetryAt) {
                cloudInfoFetched = true;
                cloudInfoDone = false;
                cloudInfoError = null;
                cloudInfoStartedAt = now;
                QuantaClient.d("[cloud] info fetch start");
                try {
                    backendCall("fetchInfo", new Class<?>[]{Runnable.class},
                        cloudDone("info"));
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.e("QuantaCloud", "nativeCloudData: caught Throwable", t);
                    cloudInfoDone = true;
                    cloudInfoError = String.valueOf(t);
                    cloudInfoRetryAt = now + 30;
                    QuantaClient.e("[PluginEngine] cloud page fetch info failed: " + t);
                }
            } else if (cloudInfoDone && clientDue && now >= cloudClientInfoRetryAt) {
                cloudClientInfoFetched = true;
                cloudClientInfoDone = false;
                cloudClientInfoError = null;
                cloudClientInfoStartedAt = now;
                QuantaClient.d("[cloud] client info fetch start " + clientSlug());
                try {
                    backendCall("fetchClientInfo",
                        new Class<?>[]{String.class, Runnable.class},
                        clientSlug(), cloudDone("client_info"));
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.e("QuantaCloud", "nativeCloudData: caught Throwable", t);
                    cloudClientInfoDone = true;
                    cloudClientInfoError = String.valueOf(t);
                    cloudClientInfoRetryAt = now + 30;
                    QuantaClient.e("[PluginEngine] cloud page fetch client info failed: " + t);
                }
            }
        }
        try {
            JSONObject data = new JSONObject();
            data.put("configured", configured());
            boolean busyInspect = "loading".equals(cloudContentsState);
            data.put("busyUpload", busyUpload);
            data.put("busyRestore", busyRestore && !busyInspect);
            data.put("busyInspect", busyInspect);
            data.put("contentsState", cloudContentsState);
            data.put("contents", new JSONObject(cloudContents.toString()));
            boolean clientPending = backendMethod("fetchClientInfo", String.class,
                Runnable.class) != null && (!cloudClientInfoDone
                || cloudClientInfoError != null);
            data.put("scanPending", ownBotValidating || !backend || busyUpload || busyRestore
                || busyInspect
                || !cloudInfoDone || cloudInfoError != null || clientPending);
            data.put("status", backupStatusText());
            long localSyncAt = -1;
            long cloudAt = -1;
            if (backend) {
                try {
                    Long local = backendLong("localUpdatedAt");
                    Long remote = backendLong("cloudUpdatedAt");
                    if (local != null) localSyncAt = Math.max(localSyncAt, local);
                    if (remote != null) cloudAt = Math.max(cloudAt, remote);
                    if (backendMethod("clientUpdatedAt") != null) {
                        Long cRemote = backendLong("clientUpdatedAt");
                        Long cLocal = backendLong("clientLocalUpdatedAt", clientSlug());
                        if (cLocal != null) localSyncAt = Math.max(localSyncAt, cLocal);
                        if (cRemote != null) cloudAt = Math.max(cloudAt, cRemote);
                    }
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.e("QuantaCloud", "cloud timestamps failed", t);
                }
            }
            data.put("localSyncAt", localSyncAt);
            data.put("cloudAt", cloudAt);
            data.put("botUsername", activeBotUsername());
            data.put("ownBot", !BOT_USERNAME.equals(activeBotUsername()));
            data.put("ownBotValidating", ownBotValidating);
            data.put("ownBotStage", ownBotStage);
            data.put("ownBotResult", ownBotResult);
            data.put("ownBotResultUsername", ownBotResultUsername);
            return data.toString();
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaCloud", "nativeCloudData: caught Throwable", t);
            return "{\"scanPending\":true}";
        }
    }

    public static void nativeCloudAction(String action) {
        if (action == null) {
            return;
        }
        if (action.equals("upload")) {
            cloudUpload();
        } else if (action.equals("restore")) {
            cloudRestoreStart();
        } else if (action.equals("inspect")) {
            cloudInspectStart();
        } else if (action.equals("delete")) {
            cloudDeleteStart();
        } else if (action.equals("exportPlugins")) {
            exportAllPlugins(false, false);
        } else if (action.equals("exportPluginsWithSettings")) {
            exportAllPlugins(true, false);
        } else if (action.equals("exportPluginsWithSettingsSensitive")) {
            exportAllPlugins(true, true);
        } else if (action.equals("removeOwnBot")) {
            nativeRemoveOwnBot();
        }
    }

    private static void exportAllPlugins(final boolean includeSettings,
            final boolean includeSensitive) {
        QuantaClient.i("[PluginEngine] export all plugins tapped"
            + " includeSettings=" + includeSettings
            + " includeSensitive=" + includeSensitive);
        QuantaClient.newThread(new Runnable() {
            public void run() {
                try {
                    if (!QuantaDexLoader.isReady(QuantaClient.dex)) {
                        QuantaClient.e("[PluginEngine] export plugins failed: dex not ready");
                        QuantaClient.bulletinUi("error", QuantaClient.string(
                            "failed_to_export_plugins", "Failed to export plugins"));
                        return;
                    }
                    Class<?> launchClass = QuantaClient.cls("org.telegram.ui.LaunchActivity");
                    Object activity = QuantaClient.field(launchClass, "instance");
                    if (activity == null) {
                        QuantaClient.e("[PluginEngine] export plugins failed: no activity");
                        return;
                    }
                    Class<?> pills = QuantaDexLoader.loadClass("plugins.dex",
                        "com.quanta.others.plugins.QuantaPills",
                        activity.getClass().getClassLoader());
                    String settingsJson = includeSettings
                        ? settingsBackupJson(includeSensitive) : null;
                    if (includeSettings) {
                        QuantaClient.i("[PluginEngine] export settings"
                            + " gathered bytes=" + settingsJson.length());
                    }
                    pills.getMethod("exportAllPlugins", String.class)
                        .invoke(null, settingsJson);
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.e("QuantaCloud", "exportAllPlugins failed", t);
                    QuantaClient.e("[PluginEngine] error exporting plugins: " + t);
                    QuantaClient.bulletinUi("error", QuantaClient.string(
                        "failed_to_export_plugins", "Failed to export plugins"));
                }
            }
        }, "QuantaCloud-exportPlugins").start();
    }

    private static String settingsBackupJson(boolean includeSensitive)
            throws Exception {
        JSONObject payload = gatherSettings(includeSensitive);
        JSONObject plugins = payload.optJSONObject("plugins");
        if (plugins == null) {
            plugins = new JSONObject();
        }
        enrichPluginMetadata(plugins);
        JSONObject backup = new JSONObject();
        backup.put("exported_at", new SimpleDateFormat(
            "yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date()));
        backup.put("plugin_count", plugins.length());
        backup.put("plugins", plugins);
        if (payload.has("pinnedPlugins")) {
            backup.put("pinnedPlugins", payload.opt("pinnedPlugins"));
        }
        if (payload.has("quantaPrefs")) {
            backup.put("quantaPrefs", payload.opt("quantaPrefs"));
        }
        if (payload.has("pluginPresets")) {
            backup.put("pluginPresets", payload.opt("pluginPresets"));
        }
        QuantaClient.i("[PluginEngine] export settings gathered for "
            + plugins.length() + " plugins sensitive="
            + (includeSensitive ? "included" : "excluded"));
        return backup.toString(2);
    }

    private static void enrichPluginMetadata(JSONObject plugins) {
        try {
            Class<?> controllerClass = QuantaClient.cls(
                "com.exteragram.messenger.plugins.PluginsController");
            Object controller = QuantaClient.call(controllerClass, "getInstance",
                new Class<?>[0]);
            Map<?, ?> installed = (Map<?, ?>) QuantaClient.call(controller, "getPlugins",
                new Class<?>[0]);
            Iterator<String> ids = plugins.keys();
            while (ids.hasNext()) {
                String pluginId = ids.next();
                JSONObject entry = plugins.optJSONObject(pluginId);
                Object plugin = installed == null ? null : installed.get(pluginId);
                if (entry == null || plugin == null) {
                    continue;
                }
                try {
                    entry.put("name", String.valueOf(QuantaClient.call(plugin, "getName",
                        new Class<?>[0])));
                    entry.put("version", String.valueOf(QuantaClient.call(plugin,
                        "getVersion", new Class<?>[0])));
                    entry.put("enabled", Boolean.TRUE.equals(QuantaClient.call(plugin,
                        "isEnabled", new Class<?>[0])));
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.e("QuantaCloud",
                        "export metadata failed for " + pluginId, t);
                }
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaCloud", "export metadata failed", t);
            QuantaClient.e("[PluginEngine] export metadata failed: " + t);
        }
    }

    public static void cloudRestoreStart() {
        if (!backendReady() || !configured()) {
            QuantaClient.bulletin("error", QuantaClient.string("cloud_not_configured",
                "Cloud backup is not available yet"));
            return;
        }
        try {
            Boolean busy = backendBool("isBusy");
            if (busy != null && busy) {
                return;
            }
            QuantaClient.i("[PluginEngine] cloud restore started");
            backendCall("download", new Class<?>[]{Runnable.class}, cloudDone("restore"));
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaCloud", "cloudRestoreStart: caught Throwable", t);
            QuantaClient.e("[PluginEngine] cloud restore failed: " + t);
            QuantaClient.bulletin("error",
                QuantaClient.string("cloud_failed", "Cloud backup failed"));
        }
    }

    public static void cloudInspectStart() {
        QuantaClient.i("[cloud] contents inspect tapped");
        if (!backendReady() || !configured()) {
            cloudContentsState = "error";
            QuantaClient.e("[cloud] contents inspect failed: not configured");
            return;
        }
        try {
            Boolean busy = backendBool("isBusy");
            if (busy != null && busy) {
                if (cloudInspectRetries++ < 20) {
                    cloudContentsState = "loading";
                    QuantaClient.i("[cloud] contents inspect busy, retry "
                        + cloudInspectRetries);
                    QuantaClient.postDelayed(new Runnable() {
                        public void run() { cloudInspectStart(); }
                    }, 1000);
                } else {
                    cloudInspectRetries = 0;
                    cloudContentsState = "error";
                    QuantaClient.w("[cloud] contents inspect rejected: busy");
                }
                return;
            }
            cloudInspectRetries = 0;
            cloudContents = new JSONObject();
            cloudContents.put("quanta", -1);
            cloudContents.put("plugins", -1);
            cloudContents.put("presets", -1);
            cloudContents.put("app", -1);
            cloudContentsPluginError = false;
            cloudContentsState = "loading";
            QuantaClient.i("[cloud] contents inspect started");
            backendCall("download", new Class<?>[]{Runnable.class},
                cloudDone("inspect"));
        } catch (Throwable t) {
            cloudContentsState = "error";
            com.quanta.core.QuantaLog.e("QuantaCloud",
                "cloudInspectStart: caught Throwable", t);
            QuantaClient.e("[cloud] contents inspect failed: " + t);
        }
    }

    private static void inspectPluginPayload(String payload) throws Exception {
        JSONObject data = new JSONObject(payload);
        JSONObject plugins = data.optJSONObject("plugins");
        int pluginCount = 0;
        if (plugins != null) {
            JSONObject quanta = plugins.optJSONObject("quanta");
            JSONObject settings = quanta == null ? null
                : quanta.optJSONObject("settings");
            if (settings != null) {
                cloudContents.put("quanta", settings.length());
            }
            java.util.Iterator<String> ids = plugins.keys();
            while (ids.hasNext()) {
                String id = ids.next();
                if (!"quanta".equals(id)
                        && plugins.optJSONObject(id) != null) {
                    pluginCount++;
                }
            }
        }
        if (cloudContents.optInt("quanta", -1) < 0) {
            JSONObject prefs = data.optJSONObject("quantaPrefs");
            if (prefs != null) {
                int count = 0;
                java.util.Iterator<String> names = prefs.keys();
                while (names.hasNext()) {
                    JSONObject entries = prefs.optJSONObject(names.next());
                    if (entries != null) {
                        count += entries.length();
                    }
                }
                cloudContents.put("quanta", count);
            }
        }
        cloudContents.put("plugins", pluginCount > 0 ? pluginCount : -1);
        JSONObject presets = data.optJSONObject("pluginPresets");
        JSONArray presetList = presets == null ? null
            : presets.optJSONArray("presets");
        if (presetList != null && presetList.length() > 0) {
            cloudContents.put("presets", presetList.length());
        }
    }

    private static void inspectClientPayload(String payload) throws Exception {
        JSONObject data = new JSONObject(payload);
        JSONObject files = data.optJSONObject("files");
        int count = 0;
        if (files != null) {
            java.util.Iterator<String> names = files.keys();
            while (names.hasNext()) {
                JSONObject entries = files.optJSONObject(names.next());
                if (entries != null) {
                    count += entries.length();
                }
            }
        }
        cloudContents.put("app", count > 0 ? count : -1);
    }

    private static void finishCloudInspect(boolean clientError) {
        cloudContentsState = cloudContentsPluginError && clientError
            ? "error" : "done";
        cloudLog("inspect", !"error".equals(cloudContentsState),
            "quanta=" + cloudContents.optInt("quanta", -1)
            + " plugins=" + cloudContents.optInt("plugins", -1)
            + " presets=" + cloudContents.optInt("presets", -1)
            + " app=" + cloudContents.optInt("app", -1)
            + " state=" + cloudContentsState);
    }

    private static void finishCloudDelete(final String type, final String text, int owner) {
        Object[] loading = cloudDeleteLoading;
        cloudDeleteLoading = null;
        releaseCloud(cloudDeleteRunning, owner, "delete");
        QuantaClient.dismissLoading(loading, "cloud delete", new Runnable() {
            public void run() {
                if (text != null) {
                    QuantaClient.bulletin(type, text);
                }
            }
        });
    }

    public static void cloudDeleteStart() {
        int deleteOwner = 0;
        if (!backendReady() || !configured()) {
            QuantaClient.bulletin("error", QuantaClient.string("cloud_not_configured",
                "Cloud backup is not available yet"));
            return;
        }
        try {
            Boolean busy = backendBool("isBusy");
            if (busy != null && busy) {
                QuantaClient.i("[PluginEngine] cloud delete ignored: busy");
                return;
            }
            deleteOwner = claimCloud(cloudDeleteRunning);
            if (deleteOwner == 0) {
                QuantaClient.i("[PluginEngine] cloud delete ignored: already running");
                return;
            }
            cloudContents = new JSONObject();
            cloudContentsState = "idle";
            synchronized (QuantaCloud.class) {
                autoSyncDirty = false;
                autoSyncGeneration++;
            }
            QuantaClient.i("[PluginEngine] cloud delete started contentsCleared=true autoSyncCancelled=true");
            cloudDeleteLoading = QuantaClient.showLoading(null, "cloud delete");
            backendCall("deleteBackup", new Class<?>[]{Runnable.class}, cloudDone("delete"));
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaCloud", "cloudDeleteStart: caught Throwable", t);
            QuantaClient.e("[PluginEngine] cloud delete failed: " + t);
            finishCloudDelete("error",
                QuantaClient.string("cloud_failed", "Cloud backup failed"),
                deleteOwner);
        }
    }

    public static String cloudErrorText(String error) {
        if ("CORRUPT_BACKUP".equals(error)) {
            return QuantaClient.string("cloud_backup_damaged",
                "Cloud backup is damaged. Sync again to repair it");
        }
        if ("BOT_NOT_FOUND".equals(error)) {
            return QuantaClient.string("cloud_bot_missing", "Cloud bot not found");
        }
        return QuantaClient.string("cloud_failed", "Cloud backup failed");
    }

    public static void cloudUpload() {
        if (!backendReady() || !configured()) {
            QuantaClient.bulletin("error", QuantaClient.string("cloud_not_configured",
                "Cloud backup is not available yet"));
            return;
        }
        try {
            Boolean busy = backendBool("isBusy");
            if (busy != null && busy) {
                QuantaClient.i("[cloud] selective backup rejected busy=true");
                return;
            }
            QuantaClient.i(selectiveBackupLog());
            if (!pluginBackupSelected()) {
                if (startClientUpload("client_upload")) {
                    return;
                }
                QuantaClient.bulletin("info",
                    QuantaClient.string("already_uptodate", "Already up to date"));
                return;
            }
            JSONObject payloadDict = gatherSettings();
            String payloadHash = payloadHash(pluginPayloadForHash(payloadDict));
            Object stored = QuantaClient.storeGet("cloud_last_plugin_hash");
            if (payloadHash != null && stored instanceof String
                    && payloadHash.equals(stored)) {
                if (startClientUpload("client_upload")) {
                    return;
                }
                QuantaClient.bulletin("info",
                    QuantaClient.string("already_uptodate", "Already up to date"));
                return;
            }
            pendingPluginHash = payloadHash;
            String payload = QuantaClient.pythonDumps(payloadDict, false);
            QuantaClient.i("[PluginEngine] cloud upload started: plugin " + payload.length()
                + " bytes");
            backendCall("upload", new Class<?>[]{String.class, Runnable.class},
                payload, cloudDone("upload"));
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaCloud", "cloudUpload: caught Throwable", t);
            QuantaClient.e("[PluginEngine] cloud upload failed: " + t);
            QuantaClient.bulletin("error",
                QuantaClient.string("cloud_failed", "Cloud backup failed"));
        }
    }

    public static void cloudRestartAuto() {
        try {
            QuantaClient.bulletin("info",
                QuantaClient.string("cloud_restarting", "Your client will restart now!"));
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaCloud", "cloudRestartAuto: caught Throwable", t);
            QuantaClient.d("[PluginEngine] cloud restart bulletin failed: " + t);
        }
        try {
            QuantaClient.python("nativeCloudRestart");
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaCloud", "cloudRestartAuto: caught Throwable", t);
            QuantaClient.e("[PluginEngine] cloud restart schedule failed: " + t);
        }
    }

    private static boolean opErrorLogged(String op) {
        return op.equals("info") || op.equals("auto")
            || op.equals("client_info") || op.equals("client_auto");
    }

    public static void cloudOpDone(String op) {
        cloudOpDone(op, cloudDeleteOwner);
    }

    private static void cloudOpDone(String op, int deleteOwner) {
        if (!backendReady()) {
            if (op.equals("delete") || op.equals("client_delete")) {
                QuantaClient.e("[PluginEngine] cloud delete failed: backend reset");
                finishCloudDelete("error",
                    QuantaClient.string("cloud_failed", "Cloud backup failed"),
                    deleteOwner);
            }
            return;
        }
        boolean ok;
        String error;
        try {
            boolean clientOp = op.startsWith("client_");
            Boolean okValue = backendBool(clientOp ? "clientLastOk" : "lastOk");
            ok = okValue != null && okValue;
            error = backendString(clientOp ? "clientLastError" : "lastError");
            if (error != null && error.length() == 0) {
                error = null;
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaCloud", "cloudOpDone: caught Throwable", t);
            ok = false;
            error = null;
        }
        if (error != null && !"NO_BACKUP".equals(error) && !"busy".equals(error)
                && !opErrorLogged(op)) {
            if ("timeout".equals(error) || "CORRUPT_BACKUP".equals(error)) {
                QuantaClient.w("[PluginEngine] cloud " + op + " error: " + error);
            } else {
                QuantaClient.e("[PluginEngine] cloud " + op + " error: " + error);
            }
        }
        if (op.equals("info")) {
            if (ok) {
                cloudInfoDone = true;
                cloudInfoError = null;
            } else if ("busy".equals(error)) {
                cloudInfoFetched = false;
                cloudInfoDone = false;
                cloudInfoRetryAt = System.currentTimeMillis() / 1000.0 + 3;
            } else {
                cloudInfoDone = true;
                cloudInfoError = error == null ? "unknown" : error;
                cloudInfoRetryAt = System.currentTimeMillis() / 1000.0 + 30;
            }
            cloudLog("info", ok, "remote=" + backendLong("cloudUpdatedAt")
                + " local=" + backendLong("localUpdatedAt")
                + " chunks=" + backendInt("cloudChunks") + " error=" + error);
            return;
        }
        if (op.equals("client_info")) {
            if (ok) {
                cloudClientInfoDone = true;
                cloudClientInfoError = null;
            } else if ("busy".equals(error)) {
                cloudClientInfoFetched = false;
                cloudClientInfoDone = false;
                cloudClientInfoRetryAt = System.currentTimeMillis() / 1000.0 + 3;
            } else {
                cloudClientInfoDone = true;
                cloudClientInfoError = error == null ? "unknown" : error;
                cloudClientInfoRetryAt = System.currentTimeMillis() / 1000.0 + 30;
            }
            cloudLog("client_info", ok, clientSlug() + " remote="
                + backendLong("clientUpdatedAt") + " local="
                + backendLong("clientLocalUpdatedAt", clientSlug()) + " chunks="
                + backendInt("clientChunks") + " error=" + error);
            return;
        }
        if (op.equals("auto")) {
            if (ok) {
                storeHash("cloud_last_plugin_hash", pendingPluginHash);
            }
            if (!ok) {
                cloudLog("auto", false, error);
            } else if (startClientUpload("client_auto")) {
                cloudLog("auto", true, "plugin " + backendInt("cloudChunks")
                    + " chunks; client auto upload starting");
            } else {
                cloudLog("auto", true, "plugin " + backendInt("cloudChunks") + " chunks");
            }
            return;
        }
        if (op.equals("client_auto")) {
            if (ok) {
                storeHash("cloud_last_client_hash", pendingClientHash);
                cloudLog("client_auto", true, clientSlug() + " "
                    + backendInt("clientChunks") + " chunks");
            } else {
                cloudLog("client_auto", false, error);
            }
            return;
        }
        if (op.equals("inspect")) {
            if ("busy".equals(error) && cloudInspectRetries++ < 20) {
                QuantaClient.i("[cloud] contents inspect busy, retry "
                    + cloudInspectRetries);
                QuantaClient.postDelayed(new Runnable() {
                    public void run() { cloudInspectStart(); }
                }, 1000);
                return;
            }
            if (ok) {
                try {
                    inspectPluginPayload(backendString("lastPayload"));
                } catch (Throwable t) {
                    cloudContentsPluginError = true;
                    com.quanta.core.QuantaLog.e("QuantaCloud",
                        "contents inspect parse failed", t);
                    QuantaClient.e("[cloud] contents inspect parse failed: " + t);
                }
            } else if (!"NO_BACKUP".equals(error)) {
                cloudContentsPluginError = true;
            }
            if (startClientDownload("client_inspect")) {
                QuantaClient.i("[cloud] contents inspect client starting");
                return;
            }
            finishCloudInspect(true);
            return;
        }
        if (op.equals("client_inspect")) {
            if ("busy".equals(error) && cloudInspectRetries++ < 20) {
                QuantaClient.i("[cloud] contents client inspect busy, retry "
                    + cloudInspectRetries);
                QuantaClient.postDelayed(new Runnable() {
                    public void run() {
                        if (!startClientDownload("client_inspect")) {
                            finishCloudInspect(true);
                        }
                    }
                }, 1000);
                return;
            }
            cloudInspectRetries = 0;
            boolean clientError = false;
            if (ok) {
                try {
                    inspectClientPayload(backendString("clientLastPayload"));
                } catch (Throwable t) {
                    clientError = true;
                    com.quanta.core.QuantaLog.e("QuantaCloud",
                        "contents client inspect parse failed", t);
                    QuantaClient.e("[cloud] contents client inspect parse failed: "
                        + t);
                }
            } else if (!"NO_BACKUP".equals(error)) {
                clientError = true;
            }
            finishCloudInspect(clientError);
            return;
        }
        if (op.equals("restore")) {
            boolean pluginApplied = false;
            boolean applyFailed = false;
            String applyError = null;
            if (ok) {
                try {
                    String payload = backendString("lastPayload");
                    pluginApplied = applyPayload(payload) > 0;
                    storeHash("cloud_last_plugin_hash", payloadHash(pluginPayloadForHash(
                        new JSONObject(payload))));
                    try {
                        QuantaClient.storeSet("cloud_last_applied",
                            backendLong("cloudUpdatedAt"));
                    } catch (Throwable t) {
                        com.quanta.core.QuantaLog.e("QuantaCloud", "cloudOpDone: caught Throwable", t);
                        QuantaClient.e("[PluginEngine] cloud last applied setting failed: " + t);
                    }
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.e("QuantaCloud", "cloudOpDone: caught Throwable", t);
                    applyFailed = true;
                    applyError = String.valueOf(t);
                    QuantaClient.e("[PluginEngine] cloud restore apply failed: " + t);
                }
            }
            restorePluginApplied = pluginApplied;
            restorePluginError = applyError != null ? applyError : error;
            if (startClientDownload("client_restore")) {
                cloudLog("restore", true, pluginApplied
                    ? "plugin applied; client restore starting"
                    : "client restore starting");
                return;
            }
            if (pluginApplied) {
                cloudLog("restore", true, "plugin applied");
            } else if ("NO_BACKUP".equals(error)) {
                cloudLog("restore", true, "no plugin backup");
            } else if (applyFailed) {
                cloudLog("restore", false, applyError);
            } else if (ok) {
                cloudLog("restore", true, "already up to date");
            } else {
                cloudLog("restore", false, error);
            }
            if (pluginApplied) {
                QuantaClient.bulletin("success",
                    QuantaClient.string("cloud_restored", "Settings restored"));
                QuantaClient.runUi(new Runnable() {
                    public void run() {
                        cloudRestartAuto();
                    }
                });
            } else if ("NO_BACKUP".equals(error)) {
                QuantaClient.bulletin("info",
                    QuantaClient.string("cloud_no_backup", "No cloud backup found"));
            } else if (applyFailed || !ok) {
                QuantaClient.bulletin("error", cloudErrorText(applyError != null ? applyError : error));
            } else if (ok) {
                QuantaClient.bulletin("info",
                    QuantaClient.string("already_uptodate", "Already up to date"));
            }
            return;
        }
        if (op.equals("client_restore")) {
            boolean clientApplied = false;
            boolean applyFailed = false;
            String applyError = null;
            if (ok) {
                try {
                    String payload = backendString("clientLastPayload");
                    clientApplied = applyClientSettings(payload) > 0;
                    storeHash("cloud_last_client_hash",
                        payloadHash(new JSONObject(payload)));
                    try {
                        QuantaClient.storeSet("cloud_client_last_applied",
                            backendLong("clientUpdatedAt"));
                    } catch (Throwable t) {
                        com.quanta.core.QuantaLog.e("QuantaCloud", "cloudOpDone: caught Throwable", t);
                        QuantaClient.e("[PluginEngine] cloud client last applied setting failed: " + t);
                    }
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.e("QuantaCloud", "cloudOpDone: caught Throwable", t);
                    applyFailed = true;
                    applyError = String.valueOf(t);
                    QuantaClient.e("[PluginEngine] client restore apply failed: " + t);
                }
            }
            if (clientApplied || restorePluginApplied) {
                cloudLog("client_restore", true, "plugin applied=" + restorePluginApplied
                    + " client applied=" + clientApplied);
            } else if ("NO_BACKUP".equals(error)) {
                cloudLog("client_restore", true, "no client backup");
            } else if (applyFailed) {
                cloudLog("client_restore", false, applyError);
            } else if (ok) {
                cloudLog("client_restore", true, "already up to date");
            } else {
                cloudLog("client_restore", false, error);
            }
            if ("CORRUPT_BACKUP".equals(restorePluginError)
                    || "CORRUPT_BACKUP".equals(error)) {
                QuantaClient.bulletin("error", cloudErrorText("CORRUPT_BACKUP"));
                if (restorePluginApplied || clientApplied) {
                    QuantaClient.runUi(new Runnable() {
                        public void run() {
                            cloudRestartAuto();
                        }
                    });
                }
            } else if (restorePluginApplied || clientApplied) {
                QuantaClient.bulletin("success",
                    QuantaClient.string("cloud_restored", "Settings restored"));
                QuantaClient.runUi(new Runnable() {
                    public void run() {
                        cloudRestartAuto();
                    }
                });
            } else if ("NO_BACKUP".equals(error)) {
                QuantaClient.bulletin("info",
                    QuantaClient.string("cloud_no_backup", "No cloud backup found"));
            } else if (applyFailed || !ok) {
                QuantaClient.bulletin("error", cloudErrorText(applyError != null ? applyError : error));
            } else if (ok) {
                QuantaClient.bulletin("info",
                    QuantaClient.string("already_uptodate", "Already up to date"));
            }
            return;
        }
        if (op.equals("upload")) {
            if (ok) {
                storeHash("cloud_last_plugin_hash", pendingPluginHash);
            }
            if (ok && startClientUpload("client_upload")) {
                cloudLog("upload", true, "plugin " + backendInt("cloudChunks")
                    + " chunks; client upload starting");
                return;
            }
            cloudLog("upload", ok, ok ? "plugin " + backendInt("cloudChunks") + " chunks"
                : error);
            if (ok) {
                QuantaClient.bulletin("success",
                    QuantaClient.string("cloud_uploaded", "Settings backed up"));
            } else {
                QuantaClient.bulletin("error", cloudErrorText(error));
            }
            return;
        }
        if (op.equals("client_upload")) {
            if (ok) {
                storeHash("cloud_last_client_hash", pendingClientHash);
            }
            cloudLog("client_upload", ok, ok ? clientSlug() + " "
                + backendInt("clientChunks") + " chunks" : error);
            if (ok) {
                QuantaClient.bulletin("success",
                    QuantaClient.string("cloud_uploaded", "Settings backed up"));
            } else {
                QuantaClient.bulletin("error", cloudErrorText(error));
            }
            return;
        }
        if (op.equals("delete")) {
            deletePluginDeleted = ok;
            if ((ok || "NO_BACKUP".equals(error)) && startClientDelete("client_delete")) {
                cloudLog("delete", true, ok ? "plugin deleted; client delete starting"
                    : "no plugin backup; client delete starting");
                return;
            }
            if (ok) {
                cloudLog("delete", true, "plugin deleted");
            } else if ("NO_BACKUP".equals(error)) {
                cloudLog("delete", true, "no plugin backup");
            } else {
                cloudLog("delete", false, error);
            }
            if (ok) {
                finishCloudDelete("success",
                    QuantaClient.string("cloud_deleted", "Cloud backup deleted"),
                    deleteOwner);
            } else if ("NO_BACKUP".equals(error)) {
                finishCloudDelete("info",
                    QuantaClient.string("cloud_no_backup", "No cloud backup found"),
                    deleteOwner);
            } else {
                finishCloudDelete("error", cloudErrorText(error), deleteOwner);
            }
            return;
        }
        if (op.equals("client_delete")) {
            if (ok) {
                cloudLog("client_delete", true, clientSlug() + " deleted");
            } else if ("NO_BACKUP".equals(error)) {
                cloudLog("client_delete", true, "no client backup");
            } else {
                cloudLog("client_delete", false, error);
            }
            if (ok || ("NO_BACKUP".equals(error) && deletePluginDeleted)) {
                finishCloudDelete("success",
                    QuantaClient.string("cloud_deleted", "Cloud backup deleted"),
                    deleteOwner);
            } else if ("NO_BACKUP".equals(error)) {
                finishCloudDelete("info",
                    QuantaClient.string("cloud_no_backup", "No cloud backup found"),
                    deleteOwner);
            } else {
                finishCloudDelete("error", cloudErrorText(error), deleteOwner);
            }
        }
    }

    public static void settingsChanged(String key) {
        if (key == null || com.quanta.core.QuantaConfig.isInternalKey(key)) {
            return;
        }
        final int generation;
        synchronized (QuantaCloud.class) {
            if (!QuantaClient.gated("cloud_auto_sync")) {
                return;
            }
            autoSyncDirty = true;
            generation = ++autoSyncGeneration;
        }
        QuantaClient.i("[cloud] auto sync scheduled key=" + key
            + " generation=" + generation);
        QuantaClient.postDelayed(new Runnable() {
            public void run() {
                synchronized (QuantaCloud.class) {
                    if (generation != autoSyncGeneration || !autoSyncDirty) {
                        return;
                    }
                    autoSyncDirty = false;
                }
                autoSyncUpload();
            }
        }, 3000L);
    }

    private static void autoSyncUpload() {
        if (cloudDeleteRunning.get()) {
            QuantaClient.i("[cloud] auto sync skipped deleteRunning=true");
            return;
        }
        if (QuantaClient.gated("cloud_auto_sync")
                && !autoSyncConnected("upload")) {
            synchronized (QuantaCloud.class) {
                autoSyncDirty = true;
            }
            return;
        }
        try {
            if (!QuantaClient.gated("cloud_auto_sync")) {
                return;
            }
            if (!configured()) {
                return;
            }
            if (!backendReady()) {
                return;
            }
            Boolean busy = backendBool("isBusy");
            if (busy != null && busy) {
                return;
            }
            QuantaClient.i(selectiveBackupLog() + " auto=true");
            if (!pluginBackupSelected()) {
                if (!startClientUpload("client_auto")) {
                    QuantaClient.i("[PluginEngine] cloud auto backup skipped: no changes");
                }
                return;
            }
            JSONObject payloadDict = gatherSettings();
            String payloadHash = payloadHash(pluginPayloadForHash(payloadDict));
            Object stored = QuantaClient.storeGet("cloud_last_plugin_hash");
            if (payloadHash == null || !(stored instanceof String)
                    || !payloadHash.equals(stored)) {
                pendingPluginHash = payloadHash;
                String payload = QuantaClient.pythonDumps(payloadDict, false);
                QuantaClient.i("[PluginEngine] cloud auto backup started: plugin "
                    + payload.length() + " bytes");
                backendCall("upload", new Class<?>[]{String.class, Runnable.class},
                    payload, cloudDone("auto"));
            } else if (!startClientUpload("client_auto")) {
                QuantaClient.i("[PluginEngine] cloud auto backup skipped: no changes");
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaCloud", "autoSyncUpload: caught Throwable", t);
            QuantaClient.e("[PluginEngine] cloud auto sync upload failed: " + t);
        }
    }

    public static String chunkInfo(boolean client) {
        try {
            JSONObject data = new JSONObject();
            Integer chunks = backendInt(client ? "clientChunks" : "cloudChunks");
            Boolean known = backendBool(client ? "clientInfoKnown" : "cloudInfoKnown");
            boolean infoKnown = known != null && known;
            data.put("chunks", infoKnown && chunks != null && chunks >= 0
                ? chunks : JSONObject.NULL);
            data.put("known", known == null ? JSONObject.NULL : known);
            return data.toString();
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaCloud", "chunkInfo: caught Throwable", t);
            return "{}";
        }
    }

    private static ArrayList<String> snapshotKeys(JSONObject object) {
        for (int attempt = 0; attempt < 3; attempt++) {
            try {
                ArrayList<String> keys = new ArrayList<String>();
                Iterator<String> iterator = object.keys();
                while (iterator.hasNext()) {
                    keys.add(iterator.next());
                }
                return keys;
            } catch (ConcurrentModificationException retry) {
                com.quanta.core.QuantaLog.i("QuantaCloud",
                    "[cloud] gather snapshot retry keys attempt=" + attempt);
            }
        }
        return new ArrayList<String>();
    }

    private static ArrayList<Map.Entry<?, ?>> snapshotEntries(
            Map<?, ?> map) {
        for (int attempt = 0; attempt < 3; attempt++) {
            try {
                return new ArrayList<Map.Entry<?, ?>>(map.entrySet());
            } catch (ConcurrentModificationException retry) {
                com.quanta.core.QuantaLog.i("QuantaCloud",
                    "[cloud] gather snapshot retry entries attempt="
                        + attempt);
            }
        }
        return new ArrayList<Map.Entry<?, ?>>();
    }

    private static Object snapshotValue(Object value, int depth) {
        if (value == null || depth > 32 || value instanceof Boolean
                || value instanceof String || value instanceof Number) {
            return value;
        }
        if (value instanceof JSONObject) {
            JSONObject source = (JSONObject) value;
            JSONObject copy = new JSONObject();
            for (String key : snapshotKeys(source)) {
                try {
                    copy.put(key, snapshotValue(source.opt(key), depth + 1));
                } catch (Throwable ignored) {
                    com.quanta.core.QuantaLog.e("QuantaCloud",
                        "snapshotValue: caught Throwable", ignored);
                }
            }
            return copy;
        }
        if (value instanceof JSONArray) {
            JSONArray source = (JSONArray) value;
            JSONArray copy = new JSONArray();
            for (int attempt = 0; attempt < 3; attempt++) {
                try {
                    copy = new JSONArray();
                    int length = source.length();
                    for (int i = 0; i < length; i++) {
                        copy.put(snapshotValue(source.opt(i), depth + 1));
                    }
                    return copy;
                } catch (ConcurrentModificationException retry) {
                    com.quanta.core.QuantaLog.i("QuantaCloud",
                        "[cloud] gather snapshot retry array attempt="
                            + attempt);
                }
            }
            return copy;
        }
        if (value instanceof Map) {
            JSONObject copy = new JSONObject();
            for (Map.Entry<?, ?> entry : snapshotEntries((Map<?, ?>) value)) {
                try {
                    copy.put(String.valueOf(entry.getKey()),
                        snapshotValue(entry.getValue(), depth + 1));
                } catch (Throwable ignored) {
                    com.quanta.core.QuantaLog.e("QuantaCloud",
                        "snapshotValue: caught Throwable", ignored);
                }
            }
            return copy;
        }
        if (value instanceof Collection) {
            JSONArray copy = new JSONArray();
            for (int attempt = 0; attempt < 3; attempt++) {
                try {
                    copy = new JSONArray();
                    for (Object item
                            : new ArrayList<Object>((Collection<?>) value)) {
                        copy.put(snapshotValue(item, depth + 1));
                    }
                    return copy;
                } catch (ConcurrentModificationException retry) {
                    com.quanta.core.QuantaLog.i("QuantaCloud",
                        "[cloud] gather snapshot retry list attempt="
                            + attempt);
                }
            }
            return copy;
        }
        if (value.getClass().isArray()) {
            JSONArray copy = new JSONArray();
            int length = java.lang.reflect.Array.getLength(value);
            for (int i = 0; i < length; i++) {
                copy.put(snapshotValue(
                    java.lang.reflect.Array.get(value, i), depth + 1));
            }
            return copy;
        }
        return value;
    }

    static Object toSerializable(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Boolean || value instanceof String) {
            return value;
        }
        if (value instanceof Number) {
            if (value instanceof Double) {
                return String.valueOf(((Double) value).doubleValue());
            }
            if (value instanceof Float) {
                return ((Float) value).floatValue();
            }
            if (value instanceof Long) {
                long number = ((Long) value).longValue();
                if (number >= Integer.MIN_VALUE && number <= Integer.MAX_VALUE) {
                    return (int) number;
                }
                return number;
            }
            return value;
        }
        return String.valueOf(snapshotValue(value, 0));
    }

    public static JSONObject gatherSettings() {
        return gatherSettings("cloud", true);
    }

    private static JSONObject gatherSettings(boolean includeSensitive) {
        return gatherSettings(includeSensitive ? "sensitive" : "plain",
            false);
    }

    private static JSONObject gatherSettings(String mode,
            boolean selective) {
        boolean includeSensitive = "sensitive".equals(mode);
        boolean includeQuantaId = !"plain".equals(mode);
        QuantaClient.i("[cloud] gather start mode=" + mode
            + " selective=" + selective);
        boolean includeQuanta = !selective
            || cloudInclude("cloud_include_quanta");
        boolean includePlugins = !selective
            || cloudInclude("cloud_include_plugins");
        boolean includePresets = !selective
            || cloudInclude("cloud_include_presets");
        JSONObject allSettings = new JSONObject();
        try {
            Class<?> controllerClass = QuantaClient.cls(
                "com.exteragram.messenger.plugins.PluginsController");
            Object controller = QuantaClient.call(controllerClass, "getInstance",
                new Class<?>[0]);
            Map<?, ?> plugins = (Map<?, ?>) QuantaClient.call(controller, "getPlugins",
                new Class<?>[0]);
            JSONObject storeAll = QuantaClient.storeAll();
            for (Map.Entry<?, ?> entry : snapshotEntries(plugins)) {
                String pluginId = String.valueOf(entry.getKey());
                try {
                    if (pluginId.equals("quanta") ? !includeQuanta
                            : !includePlugins) {
                        continue;
                    }
                    if (pluginId.equals("quanta")) {
                        JSONObject pluginSettings = new JSONObject();
                        for (String key : snapshotKeys(storeAll)) {
                            if (com.quanta.core.QuantaConfig.isDeadKey(key)
                                    || com.quanta.core.QuantaConfig
                                        .isInternalKey(key)
                                    || (!includeSensitive && isSensitive(key)
                                        && !(includeQuantaId
                                            && "quanta_id".equals(key)))) {
                                continue;
                            }
                            Object value = toSerializable(storeAll.opt(key));
                            if (value != null) {
                                pluginSettings.put(key, value);
                            }
                        }
                        if (pluginSettings.length() > 0) {
                            JSONObject wrapped = new JSONObject();
                            wrapped.put("settings", pluginSettings);
                            allSettings.put(pluginId, wrapped);
                        }
                        continue;
                    }
                    JSONObject pluginSettings = new JSONObject();
                    try {
                        Map<?, ?> settings = (Map<?, ?>) QuantaClient.call(controller,
                            "getPluginSettingsPreferences",
                            new Class<?>[]{String.class}, pluginId);
                        if (settings == null || settings.isEmpty()) {
                            continue;
                        }
                        for (Map.Entry<?, ?> setting : snapshotEntries(settings)) {
                            String key = String.valueOf(setting.getKey());
                            if (!includeSensitive && isSensitive(key)) {
                                continue;
                            }
                            Object value = toSerializable(setting.getValue());
                            if (value != null) {
                                pluginSettings.put(key, value);
                            }
                        }
                    } catch (Throwable clientFailure) {
                        JSONObject fileSettings = fileSettings(controller, pluginId);
                        if (fileSettings == null) {
                            throw clientFailure;
                        }
                        QuantaClient.i("[cloud] gather fallback " + pluginId
                            + " client settings failed: " + clientFailure);
                        for (String key : snapshotKeys(fileSettings)) {
                            if (!includeSensitive && isSensitive(key)) {
                                continue;
                            }
                            Object raw = fileSettings.opt(key);
                            if (raw == null || raw == JSONObject.NULL) {
                                continue;
                            }
                            Object value = toSerializable(raw);
                            if (value != null) {
                                pluginSettings.put(key, value);
                            }
                        }
                    }
                    if (pluginSettings.length() > 0) {
                        JSONObject wrapped = new JSONObject();
                        wrapped.put("settings", pluginSettings);
                        allSettings.put(pluginId, wrapped);
                    }
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.e("QuantaCloud", "gatherSettings: caught Throwable", t);
                    QuantaClient.e("cloud backup: gather failed for " + pluginId + ": " + t);
                }
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaCloud", "gatherSettings: caught Throwable", t);
            QuantaClient.e("cloud backup: gather failed: " + t);
        }
        try {
            JSONObject payload = new JSONObject();
            payload.put("plugins", allSettings);
            JSONArray pins = includePlugins ? readPinnedPlugins() : null;
            if (pins != null) {
                payload.put("pinnedPlugins", pins);
            }
            JSONObject quantaPrefs = includeQuanta
                ? gatherQuantaPrefs() : null;
            if (quantaPrefs != null) {
                payload.put("quantaPrefs", quantaPrefs);
            }
            if (!includePresets) {
                return payload;
            }
            try {
                Class<?> presetsClass = QuantaDexLoader.loadClass(
                    "settings.dex", "com.quanta.others.QuantaPresets",
                    QuantaClient.context() == null
                        ? QuantaCloud.class.getClassLoader()
                        : QuantaClient.context().getClass().getClassLoader());
                Object presets = presetsClass.getMethod("exportForCloud",
                    android.content.Context.class, boolean.class)
                    .invoke(null, QuantaClient.context(),
                        includeSensitive);
                if (presets instanceof JSONObject) {
                    payload.put("pluginPresets", presets);
                }
            } catch (Throwable t) {
                QuantaClient.e("[presets] cloud export failed: " + t);
            }
            return payload;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaCloud", "gatherSettings: caught Throwable", t);
            return new JSONObject();
        }
    }

    private static JSONObject fileSettings(Object controller, String pluginId) {
        try {
            Object dir = QuantaClient.call(controller, "getPluginsDir",
                new Class<?>[0]);
            if (!(dir instanceof File)) {
                return null;
            }
            File file = new File((File) dir, "plugin_settings.json");
            if (!file.isFile()) {
                return null;
            }
            InputStream input = new FileInputStream(file);
            try {
                java.io.ByteArrayOutputStream buffer =
                    new java.io.ByteArrayOutputStream();
                byte[] chunk = new byte[8192];
                int read;
                while ((read = input.read(chunk)) > 0) {
                    buffer.write(chunk, 0, read);
                }
                JSONObject all = new JSONObject(
                    new String(buffer.toByteArray(), "UTF-8"));
                return all.optJSONObject(pluginId);
            } finally {
                input.close();
            }
        } catch (Throwable t) {
            QuantaClient.w("[cloud] gather fallback read failed " + pluginId
                + ": " + t);
            return null;
        }
    }

    private static boolean isSensitive(String key) {
        if ("quanta_id".equals(key)) {
            return true;
        }
        String lower = key.toLowerCase(Locale.US);
        for (String word : SENSITIVE_WORDS) {
            if (lower.contains(word)) {
                return true;
            }
        }
        return false;
    }

    private static Document parseXml(File file) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        DocumentBuilder builder = factory.newDocumentBuilder();
        InputStream input = new FileInputStream(file);
        try {
            return builder.parse(input);
        } finally {
            input.close();
        }
    }

    public static JSONArray readPinnedPlugins() {
        try {
            File path = new File(clientPrefsDir(), "exteraconfig.xml");
            Document document = parseXml(path);
            Element root = document.getDocumentElement();
            NodeList children = root.getChildNodes();
            for (int idx = 0; idx < children.getLength(); idx++) {
                Node child = children.item(idx);
                if (child.getNodeType() != Node.ELEMENT_NODE) {
                    continue;
                }
                Element element = (Element) child;
                if (!element.getTagName().equals("set")
                        || !element.getAttribute("name").equals("pinnedPlugins")) {
                    continue;
                }
                TreeSet<String> pins = new TreeSet<String>();
                NodeList items = element.getChildNodes();
                for (int j = 0; j < items.getLength(); j++) {
                    Node item = items.item(j);
                    if (item.getNodeType() == Node.ELEMENT_NODE) {
                        pins.add(item.getTextContent() == null ? "" : item.getTextContent());
                    }
                }
                return new JSONArray(pins);
            }
            return null;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaCloud", "readPinnedPlugins: caught Throwable", t);
            return null;
        }
    }

    public static void applyPinnedPlugins(JSONArray pins) {
        try {
            Class<?> configKt = QuantaClient.cls(
                "com.exteragram.messenger.ExteraConfig");
            Set<String> set = new HashSet<String>();
            if (pins != null) {
                for (int idx = 0; idx < pins.length(); idx++) {
                    set.add(String.valueOf(pins.opt(idx)));
                }
            }
            QuantaClient.call(configKt, "setPinnedPlugins",
                new Class<?>[]{Set.class}, set);
        } catch (Throwable t) {
            throw new RuntimeException(t);
        }
    }

    private static JSONObject gatherQuantaPrefs() {
        Context context = QuantaClient.context();
        if (context == null) {
            return null;
        }
        JSONObject files = new JSONObject();
        for (String name : QUANTA_PREFS_FILES) {
            try {
                Map<String, ?> all = context
                    .getSharedPreferences(name, Context.MODE_PRIVATE).getAll();
                JSONObject entries = new JSONObject();
                for (Map.Entry<?, ?> entry : snapshotEntries(all)) {
                    if (entry.getValue() instanceof String) {
                        entries.put(String.valueOf(entry.getKey()),
                            entry.getValue());
                    }
                }
                if (entries.length() > 0) {
                    files.put(name, entries);
                }
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaCloud", "gatherQuantaPrefs: caught Throwable", t);
            }
        }
        return files.length() > 0 ? files : null;
    }

    private static int applyQuantaPrefs(JSONObject files) {
        Context context = QuantaClient.context();
        if (context == null || files == null) {
            return 0;
        }
        int applied = 0;
        for (String name : QUANTA_PREFS_FILES) {
            JSONObject entries = files.optJSONObject(name);
            if (entries == null) {
                continue;
            }
            try {
                SharedPreferences.Editor editor = context
                    .getSharedPreferences(name, Context.MODE_PRIVATE).edit();
                editor.clear();
                Iterator<String> keys = entries.keys();
                while (keys.hasNext()) {
                    String key = keys.next();
                    Object value = entries.opt(key);
                    if (value instanceof String) {
                        editor.putString(key, (String) value);
                        applied += 1;
                    }
                }
                editor.apply();
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaCloud", "applyQuantaPrefs: caught Throwable", t);
            }
        }
        boolean bookmarksCleared = QuantaDexLoader.teardownDexClass(
            "bookmarks-privacy.dex",
            "com.quanta.chats.bookmarks.QuantaBookmarksHelper", "clearCache");
        boolean recentCleared = QuantaDexLoader.teardownDexClass(
            "chat-features.dex",
            "com.quanta.general.recent.QuantaRecentChats", "clearCache");
        com.quanta.core.QuantaLog.i("QuantaCloud",
            "[cloud] prefs cache clear bookmarks=" + bookmarksCleared
                + " recent=" + recentCleared + " applied=" + applied);
        return applied;
    }

    public static int applyPayload(String payload) {
        try {
            JSONObject data = new JSONObject(payload);
            File path = new File(QuantaClient.cacheDir, "cloud_restore.backup");
            OutputStream out = new FileOutputStream(path);
            out.write(QuantaClient.pythonDumpsIndent(data).getBytes("UTF-8"));
            out.close();
            int imported = QuantaBackup.importSettings(path.getPath(), true);
            JSONObject plugins = data.optJSONObject("plugins");
            JSONObject quanta = plugins == null ? null : plugins.optJSONObject("quanta");
            JSONObject settings = quanta == null ? null : quanta.optJSONObject("settings");
            if (settings != null) {
                JSONObject scalars = new JSONObject();
                Iterator<String> keys = settings.keys();
                while (keys.hasNext()) {
                    String key = keys.next();
                    Object value = settings.opt(key);
                    if ("quanta_id".equals(key)
                            || com.quanta.core.QuantaConfig
                                .isDeadKey(key)) {
                        continue;
                    }
                    if (value instanceof Boolean || value instanceof Number
                            || value instanceof String) {
                        scalars.put(key, value);
                    }
                }
                if (scalars.length() > 0) {
                    com.quanta.core.QuantaConfig.load(QuantaClient.context());
                    com.quanta.core.QuantaConfig.syncFrom(scalars);
                }
            }
            JSONObject quantaPrefs = data.optJSONObject("quantaPrefs");
            if (quantaPrefs != null) {
                imported += applyQuantaPrefs(quantaPrefs);
            }
            JSONObject pluginPresets = data.optJSONObject("pluginPresets");
            if (pluginPresets != null) {
                try {
                    Class<?> presetsClass = QuantaDexLoader.loadClass(
                        "settings.dex", "com.quanta.others.QuantaPresets",
                        QuantaClient.context() == null
                            ? QuantaCloud.class.getClassLoader()
                            : QuantaClient.context().getClass()
                                .getClassLoader());
                    Object ok = presetsClass.getMethod("importFromCloud",
                        android.content.Context.class, JSONObject.class,
                        String.class).invoke(null, QuantaClient.context(),
                        pluginPresets, "cloud-restore");
                    if (Boolean.TRUE.equals(ok)) {
                        imported += 1;
                    }
                } catch (Throwable t) {
                    QuantaClient.e("[presets] cloud import failed: " + t);
                }
            }
            JSONArray pins = data.optJSONArray("pinnedPlugins");
            if (pins != null) {
                try {
                    applyPinnedPlugins(pins);
                    imported += 1;
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.e("QuantaCloud", "applyPayload: caught Throwable", t);
                    QuantaClient.e("cloud backup: pinned plugins apply failed: " + t);
                }
            }
            return imported;
        } catch (Throwable t) {
            throw new RuntimeException(t);
        }
    }

    public static String clientSlug() {
        try {
            Context context = QuantaClient.context();
            String pkg = context == null ? "" : context.getPackageName();
            if (pkg.equals("com.exteragram.messenger")) {
                return "extera";
            }
            if (pkg.equals("org.telegram.messenger.web")
                    || pkg.equals("org.telegram.messenger")
                    || pkg.equals("com.radolyn.ayugram")) {
                return "ayu";
            }
            StringBuilder slug = new StringBuilder();
            for (int idx = 0; idx < pkg.length(); idx++) {
                char ch = pkg.charAt(idx);
                if ((ch >= 'a' && ch <= 'z') || (ch >= '0' && ch <= '9') || ch == '_') {
                    slug.append(ch);
                } else if (ch >= 'A' && ch <= 'Z') {
                    slug.append(Character.toLowerCase(ch));
                } else {
                    slug.append('_');
                }
            }
            return slug.length() == 0 ? "unknown" : slug.toString();
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaCloud", "clientSlug: caught Throwable", t);
            return "unknown";
        }
    }

    public static String clientPrefsDir() {
        Context context = QuantaClient.context();
        String dataDir;
        try {
            dataDir = context == null ? null : context.getApplicationInfo().dataDir;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaCloud", "clientPrefsDir: caught Throwable", t);
            dataDir = null;
        }
        if (dataDir == null || dataDir.length() == 0) {
            dataDir = "/data/data/" + (context == null ? "" : context.getPackageName());
        }
        return new File(dataDir, "shared_prefs").getPath();
    }

    static boolean clientKeyInScope(String name, String key, String kind) {
        String base = name.replaceAll("\\d+$", "");
        if (base.equals("exteraconfig")) {
            return !EXTERA_EXCLUDED_KEYS.contains(key) && !"long".equals(kind);
        }
        Set<String> allowed = CLIENT_ALLOW.get(base);
        return allowed != null && allowed.contains(key);
    }

    public static JSONObject gatherClientSettings() {
        File prefsDir = new File(clientPrefsDir());
        JSONObject files = new JSONObject();
        for (String name : CLIENT_PREFS_FILES) {
            File path = new File(prefsDir, name + ".xml");
            if (!path.exists()) {
                continue;
            }
            try {
                Document document = parseXml(path);
                Element root = document.getDocumentElement();
                JSONObject entries = new JSONObject();
                NodeList children = root.getChildNodes();
                for (int idx = 0; idx < children.getLength(); idx++) {
                    Node child = children.item(idx);
                    if (child.getNodeType() != Node.ELEMENT_NODE) {
                        continue;
                    }
                    Element element = (Element) child;
                    String key = element.getAttribute("name");
                    if (key.length() == 0) {
                        continue;
                    }
                    try {
                        String kind;
                        Object value;
                        String tag = element.getTagName();
                        if (tag.equals("string")) {
                            kind = "string";
                            value = element.getTextContent() == null ? ""
                                : element.getTextContent();
                        } else if (tag.equals("int")) {
                            kind = "int";
                            value = Integer.parseInt(element.getAttribute("value"));
                        } else if (tag.equals("long")) {
                            kind = "long";
                            value = Long.parseLong(element.getAttribute("value"));
                        } else if (tag.equals("float")) {
                            kind = "float";
                            value = Float.parseFloat(element.getAttribute("value"));
                        } else if (tag.equals("boolean")) {
                            kind = "boolean";
                            value = element.getAttribute("value").equals("true");
                        } else if (tag.equals("set")) {
                            kind = "set";
                            TreeSet<String> set = new TreeSet<String>();
                            NodeList items = element.getChildNodes();
                            for (int j = 0; j < items.getLength(); j++) {
                                Node item = items.item(j);
                                if (item.getNodeType() == Node.ELEMENT_NODE) {
                                    set.add(item.getTextContent() == null
                                        ? "" : item.getTextContent());
                                }
                            }
                            value = new JSONArray(set);
                        } else {
                            continue;
                        }
                        if (Arrays.asList(CLIENT_HARD_DENY).contains(key)) {
                            continue;
                        }
                        boolean denied = false;
                        for (String prefix : CLIENT_DENY_PREFIXES) {
                            if (key.startsWith(prefix)) {
                                denied = true;
                                break;
                            }
                        }
                        if (denied) {
                            continue;
                        }
                        if (isSensitive(key)) {
                            continue;
                        }
                        if (!clientKeyInScope(name, key, kind)) {
                            continue;
                        }
                        JSONObject tagged = new JSONObject();
                        tagged.put("t", kind);
                        tagged.put("v", value);
                        entries.put(key, tagged);
                    } catch (Throwable ignored) {
                        com.quanta.core.QuantaLog.e("QuantaCloud", "gatherClientSettings: caught Throwable", ignored);
                        continue;
                    }
                }
                if (entries.length() > 0) {
                    files.put(name, entries);
                }
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaCloud", "gatherClientSettings: caught Throwable", t);
                QuantaClient.e("cloud backup: client prefs parse failed for " + name + ": " + t);
            }
        }
        if (files.length() == 0) {
            return null;
        }
        try {
            JSONObject payload = new JSONObject();
            Context context = QuantaClient.context();
            String pkg = context == null ? "unknown" : context.getPackageName();
            String version = "unknown";
            try {
                Object info = context.getPackageManager()
                    .getPackageInfo(pkg, 0);
                String name = String.valueOf(QuantaClient.field(info, "versionName"));
                int code = ((Number) QuantaClient.field(info, "versionCode")).intValue();
                version = name + " (" + code + ")";
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaCloud", "gatherClientSettings: caught Throwable", ignored);
            }
            payload.put("client", clientSlug());
            payload.put("package", pkg);
            payload.put("app_version", version);
            payload.put("files", files);
            return payload;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaCloud", "gatherClientSettings: caught Throwable", t);
            return null;
        }
    }

    public static int applyClientSettings(String payload) {
        JSONObject data;
        try {
            data = new JSONObject(payload);
        } catch (Throwable t) {
            throw new RuntimeException(t);
        }
        String slug = clientSlug();
        if (!slug.equals(data.optString("client", null))) {
            throw new IllegalArgumentException("Client mismatch");
        }
        Context context = QuantaClient.context();
        int applied = 0;
        JSONObject files = data.optJSONObject("files");
        if (files == null) {
            return 0;
        }
        Iterator<String> names = files.keys();
        while (names.hasNext()) {
            String name = names.next();
            boolean known = false;
            for (String candidate : CLIENT_PREFS_FILES) {
                if (candidate.equals(name)) {
                    known = true;
                    break;
                }
            }
            if (!known) {
                continue;
            }
            SharedPreferences.Editor editor = context
                .getSharedPreferences(name, Context.MODE_PRIVATE).edit();
            JSONObject entries = files.optJSONObject(name);
            if (entries == null) {
                continue;
            }
            Iterator<String> keys = entries.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                JSONObject tagged = entries.optJSONObject(key);
                if (tagged == null) {
                    continue;
                }
                String kind = tagged.optString("t", null);
                Object value = tagged.opt("v");
                if (!clientKeyInScope(name, key, kind)) {
                    continue;
                }
                try {
                    if (kind != null && kind.equals("string")) {
                        editor.putString(key, String.valueOf(value));
                    } else if (kind.equals("int")) {
                        editor.putInt(key, ((Number) value).intValue());
                    } else if (kind.equals("long")) {
                        editor.putLong(key, ((Number) value).longValue());
                    } else if (kind.equals("float")) {
                        editor.putFloat(key, ((Number) value).floatValue());
                    } else if (kind.equals("boolean")) {
                        editor.putBoolean(key, (Boolean) value);
                    } else if (kind.equals("set")) {
                        Set<String> set = new HashSet<String>();
                        JSONArray array = (JSONArray) value;
                        for (int idx = 0; idx < array.length(); idx++) {
                            set.add(String.valueOf(array.opt(idx)));
                        }
                        editor.putStringSet(key, set);
                    }
                    applied += 1;
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.e("QuantaCloud", "applyClientSettings: caught Throwable", t);
                    QuantaClient.e("cloud backup: client apply failed for " + name
                        + "/" + key + ": " + t);
                }
            }
            editor.apply();
        }
        return applied;
    }
}
