package com.quanta.others.plugins;

import org.telegram.tlgen.*;
import com.quanta.core.QuantaClient;
import com.quanta.core.QuantaLog;


import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.RequestDelegate;
import org.telegram.tgnet.TLMethod;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

public class QuantaCloudBackup {

    private static final String PREFS_NAME = "quanta_cloud_backup";
    private static final String COUNT_KEY = "quanta_settings";
    private static final String CHUNK_PREFIX = "quanta_settings_";
    private static final String UPDATED_KEY = "quanta_settings_updated_at";
    private static final String ENCODING_KEY = "quanta_settings_encoding";
    private static final String ENCODING = "gzip_base64_v1";
    private static final int CHUNK_SIZE = 3000;
    private static final int BATCH_SIZE = 50;
    private static final long REQUEST_TIMEOUT_MS = 30000;

    private static Context appContext;
    private static int account;
    private static String botUsername = "";
    private static TLGen_InputUser botInputUser;

    private static volatile boolean busy;
    private static volatile String busyOp;
    private static volatile int busyGeneration;
    private static volatile int busyOwner;

    private static class State {
        volatile boolean ok;
        volatile String error;
        volatile String payload;
        volatile long updatedAt = -1;
        volatile int chunks = -1;
        volatile boolean infoKnown = false;
    }

    private static final State pluginState = new State();
    private static final State clientState = new State();

    private static class Keys {
        final String count;
        final String chunk;
        final String updated;
        final String encoding;
        final String local;

        Keys(String count, String chunk, String updated, String encoding, String local) {
            this.count = count;
            this.chunk = chunk;
            this.updated = updated;
            this.encoding = encoding;
            this.local = local;
        }
    }

    private static final Keys PLUGIN_KEYS = new Keys(COUNT_KEY, CHUNK_PREFIX, UPDATED_KEY, ENCODING_KEY, "updated_at");

    private static String cleanSlug(String slug) {
        if (slug == null) {
            return "unknown";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < slug.length(); i++) {
            char c = slug.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_') {
                sb.append(c);
            } else if (c >= 'A' && c <= 'Z') {
                sb.append(Character.toLowerCase(c));
            }
        }
        return sb.length() == 0 ? "unknown" : sb.toString();
    }

    private static Keys clientKeys(String slug) {
        String clean = cleanSlug(slug);
        String count = "quanta_client_" + clean;
        return new Keys(count, count + "_", count + "updated_atLocal", count + "encodingLocal", "client_updated_at_" + clean);
    }

    private QuantaCloudBackup() {
    }

    public static void init(Context context, int accountNum, String username) {
        if (context != null) {
            appContext = context.getApplicationContext();
        }
        String next = username != null ? username : "";
        if (account != accountNum || !next.equals(botUsername)) {
            botInputUser = null;
        }
        account = accountNum;
        botUsername = next;
    }

    public static boolean isBusy() {
        return busy;
    }

    public static synchronized void teardown() {
        busyGeneration++;
        boolean wasBusy = busy;
        String op = busyOp;
        busy = false;
        busyOp = null;
        busyOwner = 0;
        appContext = null;
        botInputUser = null;
        pluginState.payload = null;
        clientState.payload = null;
        QuantaClient.i("[memory] cloud backup teardown busy=" + wasBusy
            + " op=" + op + " gen=" + busyGeneration);
    }

    public static String currentOp() {
        return busyOp;
    }

    public static boolean lastOk() {
        return pluginState.ok;
    }

    public static String lastError() {
        return pluginState.error;
    }

    public static String lastPayload() {
        return pluginState.payload;
    }

    public static long cloudUpdatedAt() {
        return pluginState.updatedAt;
    }

    public static int cloudChunks() {
        return pluginState.chunks;
    }

    public static boolean cloudInfoKnown() {
        return pluginState.infoKnown;
    }

    public static long localUpdatedAt() {
        SharedPreferences p = prefs();
        return p == null ? -1 : p.getLong(PLUGIN_KEYS.local, -1);
    }

    public static boolean clientLastOk() {
        return clientState.ok;
    }

    public static String clientLastError() {
        return clientState.error;
    }

    public static String clientLastPayload() {
        return clientState.payload;
    }

    public static long clientUpdatedAt() {
        return clientState.updatedAt;
    }

    public static int clientChunks() {
        return clientState.chunks;
    }

    public static boolean clientInfoKnown() {
        return clientState.infoKnown;
    }

    public static long clientLocalUpdatedAt(String slug) {
        SharedPreferences p = prefs();
        return p == null ? -1 : p.getLong(clientKeys(slug).local, -1);
    }

    private static SharedPreferences prefs() {
        if (appContext == null) {
            return null;
        }
        return appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    private interface Job {
        void run() throws Exception;
    }

    private static void start(final String opName, final State state, final Runnable done, final Job job) {
        final int owner;
        synchronized (QuantaCloudBackup.class) {
            if (busy) {
                state.ok = false;
                state.error = "busy";
                if (done != null) {
                    done.run();
                }
                return;
            }
            busy = true;
            busyOp = opName;
            owner = ++busyGeneration;
            busyOwner = owner;
        }
        QuantaClient.i("[cloud] backup op start op=" + opName + " owner=" + owner);
        state.ok = false;
        state.error = null;
        state.payload = null;
        QuantaClient.newThread(new Runnable() {
            @Override
            public void run() {
                try {
                    job.run();
                    state.ok = true;
                } catch (Throwable t) {
                    String message = t.getMessage() != null ? t.getMessage() : "error";
                    if ("timeout".equals(message)) {
                        com.quanta.core.QuantaLog.w("QuantaCloudBackup",
                            "run: timeout op=" + opName);
                    } else if ("CORRUPT_BACKUP".equals(message)) {
                        com.quanta.core.QuantaLog.w("QuantaCloudBackup",
                            "run: corrupt backup op=" + opName);
                    } else if (!"NO_BACKUP".equals(message)) {
                        com.quanta.core.QuantaLog.e("QuantaCloudBackup", "run: caught Throwable", t);
                    }
                    state.ok = false;
                    state.error = message;
                } finally {
                    boolean current;
                    synchronized (QuantaCloudBackup.class) {
                        current = busyOwner == owner;
                        if (current) {
                            busy = false;
                            busyOp = null;
                            busyOwner = 0;
                        }
                    }
                    if (!current) {
                        QuantaClient.i("[memory] cloud backup stale finish skipped op="
                            + opName + " owner=" + owner);
                    } else if (done != null) {
                        done.run();
                    }
                    state.payload = null;
                }
            }
        }).start();
    }

    private static void uploadWith(final Keys keys, final State state, final String opName, final String json, final Runnable done) {
        start(opName, state, done, new Job() {
            @Override
            public void run() throws Exception {
                String payload = gzipBase64(json);
                int numChunks = (int) Math.ceil((double) payload.length() / CHUNK_SIZE);
                for (int attempt = 1; ; attempt++) {
                    for (int i = 0; i < numChunks; i++) {
                        int from = i * CHUNK_SIZE;
                        int to = Math.min(from + CHUNK_SIZE, payload.length());
                        invokeStorage("saveStorageValue", saveParams(keys.chunk + i, payload.substring(from, to)));
                    }
                    try {
                        if (payload.equals(readChunks(keys, numChunks))) {
                            QuantaClient.i("[cloud] upload verified chunks=" + numChunks
                                + " attempt=" + attempt);
                            break;
                        }
                        com.quanta.core.QuantaLog.w("QuantaCloudBackup",
                            "upload verify mismatch attempt=" + attempt);
                    } catch (Exception e) {
                        com.quanta.core.QuantaLog.w("QuantaCloudBackup",
                            "upload verify failed attempt=" + attempt + " reason=" + e.getMessage());
                    }
                    if (attempt == 2) {
                        throw new Exception("upload verify failed");
                    }
                }
                invokeStorage("saveStorageValue", saveParams(keys.count, String.valueOf(numChunks)));
                long now = System.currentTimeMillis();
                invokeStorage("saveStorageValue", saveParams(keys.updated, String.valueOf(now)));
                invokeStorage("saveStorageValue", saveParams(keys.encoding, ENCODING));
                SharedPreferences p = prefs();
                if (p != null) {
                    p.edit().putLong(keys.local, now).apply();
                }
                state.updatedAt = now;
                state.chunks = numChunks;
                state.infoKnown = true;
            }
        });
    }

    public static void upload(final String json, final Runnable done) {
        uploadWith(PLUGIN_KEYS, pluginState, "upload", json, done);
    }

    public static void uploadClient(final String slug, final String json, final Runnable done) {
        uploadWith(clientKeys(slug), clientState, "uploadClient", json, done);
    }

    private static void downloadWith(final Keys keys, final State state, final String opName, final Runnable done) {
        start(opName, state, done, new Job() {
            @Override
            public void run() throws Exception {
                ArrayList<String> metaKeys = new ArrayList<>();
                metaKeys.add(keys.count);
                metaKeys.add(keys.encoding);
                HashMap<String, String> meta = parseObject(invokeStorage("getStorageValues", keysParams(metaKeys)));
                String countStr = meta.get(keys.count);
                int numChunks;
                try {
                    numChunks = Integer.parseInt(countStr == null ? "" : countStr.trim());
                } catch (Exception e) {
                    throw new Exception("NO_BACKUP");
                }
                state.chunks = numChunks;
                state.infoKnown = true;
                String payload = readChunks(keys, numChunks);
                try {
                    state.payload = ENCODING.equals(meta.get(keys.encoding))
                        || payload.startsWith("H4sI") ? gunzipBase64(payload) : payload;
                } catch (Exception e) {
                    com.quanta.core.QuantaLog.w("QuantaCloudBackup",
                        "corrupt payload chunks=" + numChunks + " length=" + payload.length()
                            + " reason=" + e.getClass().getSimpleName() + ": " + e.getMessage());
                    throw new Exception("CORRUPT_BACKUP");
                }
            }
        });
    }

    private static String readChunks(Keys keys, int numChunks) throws Exception {
        if (numChunks <= 0) {
            throw new Exception("CORRUPT_BACKUP");
        }
        StringBuilder sb = new StringBuilder();
        for (int offset = 0; offset < numChunks; offset += BATCH_SIZE) {
            int end = Math.min(offset + BATCH_SIZE, numChunks);
            ArrayList<String> batchKeys = new ArrayList<>();
            for (int i = offset; i < end; i++) {
                batchKeys.add(keys.chunk + i);
            }
            HashMap<String, String> batch = parseObject(
                invokeStorage("getStorageValues", keysParams(batchKeys)));
            for (int i = offset; i < end; i++) {
                String chunk = batch.get(keys.chunk + i);
                if (chunk == null || chunk.isEmpty()
                        || (i + 1 < numChunks && chunk.length() != CHUNK_SIZE)
                        || chunk.length() > CHUNK_SIZE) {
                    com.quanta.core.QuantaLog.w("QuantaCloudBackup",
                        "corrupt chunk index=" + i + " chunks=" + numChunks
                            + " length=" + (chunk == null ? -1 : chunk.length()));
                    throw new Exception("CORRUPT_BACKUP");
                }
                sb.append(chunk);
            }
        }
        return sb.toString();
    }

    public static void download(final Runnable done) {
        downloadWith(PLUGIN_KEYS, pluginState, "download", done);
    }

    public static void downloadClient(final String slug, final Runnable done) {
        downloadWith(clientKeys(slug), clientState, "downloadClient", done);
    }

    private static void fetchInfoWith(final Keys keys, final State state, final String opName, final Runnable done) {
        start(opName, state, done, new Job() {
            @Override
            public void run() throws Exception {
                ArrayList<String> fetchKeys = new ArrayList<>();
                fetchKeys.add(keys.updated);
                fetchKeys.add(keys.count);
                HashMap<String, String> result = parseObject(invokeStorage("getStorageValues", keysParams(fetchKeys)));
                String value = result.get(keys.updated);
                long parsed = -1;
                if (value != null && !value.trim().isEmpty()) {
                    try {
                        parsed = Long.parseLong(value.trim());
                    } catch (Exception ignored) {
                        com.quanta.core.QuantaLog.e("QuantaCloudBackup", "run: caught Exception", ignored);
                    }
                }
                String countValue = result.get(keys.count);
                int parsedChunks = -1;
                if (countValue != null && !countValue.trim().isEmpty()) {
                    try {
                        parsedChunks = Integer.parseInt(countValue.trim());
                    } catch (Exception ignored) {
                        com.quanta.core.QuantaLog.e("QuantaCloudBackup", "run: caught Exception", ignored);
                    }
                }
                state.updatedAt = parsed;
                state.chunks = parsedChunks;
                state.infoKnown = true;
            }
        });
    }

    public static void fetchInfo(final Runnable done) {
        fetchInfoWith(PLUGIN_KEYS, pluginState, "fetchInfo", done);
    }

    public static void fetchClientInfo(final String slug, final Runnable done) {
        fetchInfoWith(clientKeys(slug), clientState, "fetchClientInfo", done);
    }

    private static void deleteWith(final Keys keys, final State state, final String opName, final Runnable done) {
        start(opName, state, done, new Job() {
            @Override
            public void run() throws Exception {
                ArrayList<String> all = parseArray(invokeStorage("getStorageKeys", "{}"));
                ArrayList<String> ours = new ArrayList<>();
                for (String key : all) {
                    if (key == null) {
                        continue;
                    }
                    if (key.equals(keys.count) || key.equals(keys.updated) || key.equals(keys.encoding) || key.startsWith(keys.chunk)) {
                        ours.add(key);
                    }
                }
                if (ours.isEmpty()) {
                    state.updatedAt = -1;
                    state.chunks = -1;
                    state.infoKnown = true;
                    SharedPreferences p = prefs();
                    if (p != null) {
                        p.edit().remove(keys.local).apply();
                    }
                    throw new Exception("NO_BACKUP");
                }
                invokeStorage("deleteStorageValues", keysParams(ours));
                state.updatedAt = -1;
                state.chunks = -1;
                state.infoKnown = true;
                SharedPreferences p = prefs();
                if (p != null) {
                    p.edit().remove(keys.local).apply();
                }
            }
        });
    }

    public static void deleteBackup(final Runnable done) {
        deleteWith(PLUGIN_KEYS, pluginState, "deleteBackup", done);
    }

    public static void deleteClientBackup(final String slug, final Runnable done) {
        deleteWith(clientKeys(slug), clientState, "deleteClientBackup", done);
    }

    public static void validateBot(final Runnable done) {
        start("validateBot", pluginState, done, new Job() {
            @Override
            public void run() throws Exception {
                parseArray(invokeStorage("getStorageKeys", "{}"));
                QuantaClient.i("[cloud] own bot storage validated username=" + botUsername);
            }
        });
    }

    private static String invokeStorage(String method, String params) throws Exception {
        TLMethod_bots_invokeWebViewCustomMethod req = new TLMethod_bots_invokeWebViewCustomMethod();
        req.bot = botInputUser();
        req.custom_method = method;
        req.params = new TLGen_DataJSON();
        req.params.data = params;
        TLObject res = sendSync(req);
        if (res instanceof TLGen_DataJSON) {
            return ((TLGen_DataJSON) res).data;
        }
        throw new Exception("unexpected response");
    }

    private static TLGen_InputUser botInputUser() throws Exception {
        if (botInputUser != null) {
            return botInputUser;
        }
        TLMethod_contacts_resolveUsername req = new TLMethod_contacts_resolveUsername();
        req.username = botUsername;
        TLObject res = sendSync(req);
        if (!(res instanceof TLGen_contacts_ResolvedPeer)) {
            throw new Exception("BOT_NOT_FOUND");
        }
        TLGen_contacts_ResolvedPeer resolved = (TLGen_contacts_ResolvedPeer) res;
        if (!(resolved.peer instanceof TLGen_Peer_peerUser)) {
            throw new Exception("BOT_NOT_FOUND");
        }
        long userId = ((TLGen_Peer_peerUser) resolved.peer).user_id;
        TLGen_User found = null;
        if (resolved.users != null) {
            for (TLGen_User candidate : resolved.users) {
                if (candidate != null && candidate.id == userId) {
                    found = candidate;
                    break;
                }
            }
        }
        boolean isBot = botUsername.toLowerCase(java.util.Locale.US).endsWith("bot");
        try {
            java.lang.reflect.Field botField = found == null ? null
                : found.getClass().getField("bot");
            if (botField != null) {
                isBot = botField.getBoolean(found);
            }
        } catch (Throwable ignored) {
        }
        if (found == null || !isBot) {
            throw new Exception("BOT_NOT_FOUND");
        }
        TLGen_InputUser_inputUser input = new TLGen_InputUser_inputUser();
        input.user_id = found.id;
        input.access_hash = found.access_hash;
        botInputUser = input;
        return botInputUser;
    }

    private static TLObject sendSync(TLMethod request) throws Exception {
        final TLObject[] responseBox = new TLObject[1];
        final String[] errorBox = new String[1];
        final CountDownLatch latch = new CountDownLatch(1);
        int token = ConnectionsManager.getInstance(account).sendRequest(request, new RequestDelegate() {
            @Override
            public void run(TLObject response, TLRPC.TL_error error) {
                if (error != null) {
                    errorBox[0] = error.text;
                } else {
                    responseBox[0] = response;
                }
                latch.countDown();
            }
        });
        if (!latch.await(REQUEST_TIMEOUT_MS, TimeUnit.MILLISECONDS)) {
            ConnectionsManager.getInstance(account).cancelRequest(token, false);
            throw new Exception("timeout");
        }
        if (errorBox[0] != null) {
            throw new Exception(errorBox[0]);
        }
        if (responseBox[0] == null) {
            throw new Exception("empty response");
        }
        return responseBox[0];
    }

    private static String saveParams(String key, String value) throws Exception {
        JSONObject obj = new JSONObject();
        obj.put("key", key);
        obj.put("value", value);
        return obj.toString();
    }

    private static String keysParams(ArrayList<String> keys) throws Exception {
        JSONObject obj = new JSONObject();
        obj.put("keys", new JSONArray(keys));
        return obj.toString();
    }

    private static HashMap<String, String> parseObject(String json) throws Exception {
        HashMap<String, String> out = new HashMap<>();
        if (json == null) {
            return out;
        }
        JSONObject obj = new JSONObject(json);
        Iterator<String> keys = obj.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            Object value = obj.get(key);
            if (value instanceof String) {
                out.put(key, (String) value);
            }
        }
        return out;
    }

    private static ArrayList<String> parseArray(String json) throws Exception {
        ArrayList<String> out = new ArrayList<>();
        if (json == null) {
            return out;
        }
        JSONArray arr = new JSONArray(json);
        for (int i = 0; i < arr.length(); i++) {
            Object value = arr.get(i);
            if (value instanceof String) {
                out.add((String) value);
            }
        }
        return out;
    }

    private static String gzipBase64(String input) throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        GZIPOutputStream gzip = new GZIPOutputStream(baos);
        gzip.write(input.getBytes(StandardCharsets.UTF_8));
        gzip.close();
        return Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP);
    }

    private static String gunzipBase64(String input) throws Exception {
        byte[] compressed = Base64.decode(input, Base64.DEFAULT);
        GZIPInputStream gzip = new GZIPInputStream(new ByteArrayInputStream(compressed));
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int read;
        while ((read = gzip.read(buffer)) != -1) {
            baos.write(buffer, 0, read);
        }
        gzip.close();
        return new String(baos.toByteArray(), StandardCharsets.UTF_8);
    }
}
