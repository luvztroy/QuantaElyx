package com.quanta.plugins;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.RequestDelegate;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_bots;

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
    private static TLRPC.InputUser botInputUser;

    private static volatile boolean busy;
    private static volatile String busyOp;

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
        return new Keys(count, count + "_", count + "_updated_at", count + "_encoding", "client_updated_at_" + clean);
    }

    private QuantaCloudBackup() {
    }

    public static void init(Context context, int accountNum, String username) {
        if (context != null) {
            appContext = context.getApplicationContext();
        }
        account = accountNum;
        botUsername = username != null ? username : "";
    }

    public static boolean isBusy() {
        return busy;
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
        state.ok = false;
        state.error = null;
        state.payload = null;
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    job.run();
                    state.ok = true;
                } catch (Throwable t) {
                    state.ok = false;
                    state.error = t.getMessage() != null ? t.getMessage() : "error";
                } finally {
                    busy = false;
                    busyOp = null;
                    if (done != null) {
                        done.run();
                    }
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
                for (int i = 0; i < numChunks; i++) {
                    int from = i * CHUNK_SIZE;
                    int to = Math.min(from + CHUNK_SIZE, payload.length());
                    invokeStorage("saveStorageValue", saveParams(keys.chunk + i, payload.substring(from, to)));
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
                StringBuilder sb = new StringBuilder();
                int offset = 0;
                while (offset < numChunks) {
                    int end = Math.min(offset + BATCH_SIZE, numChunks);
                    ArrayList<String> batchKeys = new ArrayList<>();
                    for (int i = offset; i < end; i++) {
                        batchKeys.add(keys.chunk + i);
                    }
                    HashMap<String, String> batch = parseObject(invokeStorage("getStorageValues", keysParams(batchKeys)));
                    for (int i = offset; i < end; i++) {
                        String chunk = batch.get(keys.chunk + i);
                        if (chunk == null) {
                            throw new Exception("Chunk " + i + " is missing");
                        }
                        sb.append(chunk);
                    }
                    offset = end;
                }
                String payload = sb.toString();
                String decoded = ENCODING.equals(meta.get(keys.encoding)) ? gunzipBase64(payload) : payload;
                state.payload = decoded;
            }
        });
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
                if (value != null) {
                    try {
                        parsed = Long.parseLong(value.trim());
                    } catch (Exception ignored) {
                    }
                }
                String countValue = result.get(keys.count);
                int parsedChunks = -1;
                if (countValue != null) {
                    try {
                        parsedChunks = Integer.parseInt(countValue.trim());
                    } catch (Exception ignored) {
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

    private static String invokeStorage(String method, String params) throws Exception {
        TL_bots.invokeWebViewCustomMethod req = new TL_bots.invokeWebViewCustomMethod();
        req.bot = botInputUser();
        req.custom_method = method;
        req.params = new TLRPC.TL_dataJSON();
        req.params.data = params;
        TLObject res = sendSync(req);
        if (res instanceof TLRPC.TL_dataJSON) {
            return ((TLRPC.TL_dataJSON) res).data;
        }
        throw new Exception("unexpected response");
    }

    private static TLRPC.InputUser botInputUser() throws Exception {
        if (botInputUser != null) {
            return botInputUser;
        }
        TLRPC.TL_contacts_resolveUsername req = new TLRPC.TL_contacts_resolveUsername();
        req.username = botUsername;
        TLObject res = sendSync(req);
        if (!(res instanceof TLRPC.TL_contacts_resolvedPeer)) {
            throw new Exception("BOT_NOT_FOUND");
        }
        TLRPC.TL_contacts_resolvedPeer resolved = (TLRPC.TL_contacts_resolvedPeer) res;
        if (!(resolved.peer instanceof TLRPC.TL_peerUser)) {
            throw new Exception("BOT_NOT_FOUND");
        }
        long userId = ((TLRPC.TL_peerUser) resolved.peer).user_id;
        TLRPC.User found = null;
        if (resolved.users != null) {
            for (TLRPC.User candidate : resolved.users) {
                if (candidate != null && candidate.id == userId) {
                    found = candidate;
                    break;
                }
            }
        }
        if (found == null) {
            throw new Exception("BOT_NOT_FOUND");
        }
        TLRPC.TL_inputUser input = new TLRPC.TL_inputUser();
        input.user_id = found.id;
        input.access_hash = found.access_hash;
        botInputUser = input;
        return botInputUser;
    }

    private static TLObject sendSync(TLObject request) throws Exception {
        final TLObject[] responseBox = new TLObject[1];
        final String[] errorBox = new String[1];
        final CountDownLatch latch = new CountDownLatch(1);
        ConnectionsManager.getInstance(account).sendRequest(request, new RequestDelegate() {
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
