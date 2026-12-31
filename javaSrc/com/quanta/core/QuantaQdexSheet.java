package com.quanta.core;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Iterator;
import java.util.concurrent.atomic.AtomicInteger;

public class QuantaQdexSheet {

    private static final AtomicInteger stateGeneration = new AtomicInteger(0);

    public static void init(String json) {
        QuantaClient.init(json);
    }

    public static void clear() {
        int gen = stateGeneration.incrementAndGet();
        QuantaClient.i("[qdex] clear gen=" + gen);
    }

    private static boolean current(int stateGen, int clientGen) {
        return stateGen == stateGeneration.get()
            && QuantaClient.lifecycleCurrent(clientGen);
    }

    public static void show(final String path, final String iconJson) {
        final int stateGen = stateGeneration.get();
        final int clientGen = QuantaClient.lifecycleGeneration();
        QuantaClient.post(new Runnable() {
            public void run() {
                if (!current(stateGen, clientGen)) {
                    QuantaDexLoader.qdexLog("[qdex] show stale skipped", false);
                    return;
                }
                showNow(path, iconJson, stateGen, clientGen);
            }
        });
    }

    private static void showNow(final String path, final String iconJson,
            final int stateGen, final int clientGen) {
        if (!current(stateGen, clientGen)) return;
        QuantaDexLoader.qdexLog("[qdex] file tapped, inspecting", false);
        JSONObject manifest = null;
        String error = "";
        try {
            JSONObject result = new JSONObject(QuantaDexLoader.inspectQdexJson(path));
            manifest = result.optJSONObject("manifest");
            error = result.optString("error", "");
        } catch (Throwable t) {
            error = "Invalid .qdex file: " + t;
        }
        if (manifest == null) {
            QuantaDexLoader.qdexLog("[qdex] import rejected: " + error, true);
            invalidSheet(error, iconJson, stateGen, clientGen);
            return;
        }
        String branch = manifest.optString("branch", "");
        if ("dev".equals(branch)) {
            branch = "Canary";
        } else if ("beta".equals(branch)) {
            branch = "Beta";
        } else if ("stable".equals(branch)) {
            branch = "Stable";
        }
        final String label = "Dex " + manifest.opt("build") + " \u00b7 " + branch;
        final String inspectError = error;
        QuantaDexLoader.qdexLog("[qdex] valid file: " + label, false);
        final String token = QuantaTelegram.SheetCallbacks.nextToken();
        QuantaTelegram.SheetCallbacks.registerJava(token,
            new Runnable() {
                public void run() {
                    if (current(stateGen, clientGen)) install(token, path, label, inspectError, iconJson, stateGen, clientGen);
                }
            },
            new Runnable() {
                public void run() {
                    QuantaDexLoader.qdexLog("[qdex] import cancelled: " + label, false);
                    QuantaTelegram.HighlightsSheet.dismiss(token);
                }
            },
            null);
        try {
            JSONObject payload = payload(token, iconJson);
            payload.put("title", QuantaClient.string("dex_qdex_title", "Import dex"));
            payload.put("subtitle", " ");
            payload.put("rows", rows(QuantaClient.string("dex_qdex_detail",
                "Install this dex into Quanta?"), label));
            payload.put("buttonText", QuantaClient.string("dex_qdex_install", "Install"));
            payload.put("button2Text", QuantaClient.string("cancel", "Cancel"));
            payload.put("hasButton2", true);
            if (!current(stateGen, clientGen)
                    || !QuantaTelegram.HighlightsSheet.showHighlights(payload.toString())) {
                QuantaTelegram.SheetCallbacks.unregister(token);
            }
        } catch (Throwable t) {
            QuantaTelegram.SheetCallbacks.unregister(token);
            QuantaClient.e("highlights sheet failed: " + t);
        }
    }

    private static JSONObject payload(String token, String iconJson) throws Exception {
        JSONObject payload = new JSONObject();
        payload.put("token", token);
        JSONObject icon = new JSONObject(iconJson == null ? "{}" : iconJson);
        Iterator<String> keys = icon.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            payload.put(key, icon.opt(key));
        }
        return payload;
    }

    private static JSONArray rows(String title, String subtitle) throws Exception {
        JSONArray row = new JSONArray();
        row.put("msg_info");
        row.put(title);
        row.put(subtitle);
        JSONArray rows = new JSONArray();
        rows.put(row);
        return rows;
    }

    private static void invalidSheet(String error, String iconJson, final int stateGen, final int clientGen) {
        if (!current(stateGen, clientGen)) return;
        final String token = QuantaTelegram.SheetCallbacks.nextToken();
        QuantaTelegram.SheetCallbacks.registerJava(token,
            new Runnable() {
                public void run() {
                    QuantaTelegram.HighlightsSheet.dismiss(token);
                }
            },
            null,
            null);
        try {
            JSONObject payload = payload(token, iconJson);
            payload.put("title", QuantaClient.string("dex_qdex_invalid_title",
                "Invalid .qdex file"));
            payload.put("subtitle", error);
            payload.put("rows", rows(QuantaClient.string("dex_qdex_invalid_detail",
                "This file cannot be imported."), error));
            payload.put("buttonText", QuantaClient.string("ok", "OK"));
            if (!current(stateGen, clientGen)
                    || !QuantaTelegram.HighlightsSheet.showHighlights(payload.toString())) {
                QuantaTelegram.SheetCallbacks.unregister(token);
            }
        } catch (Throwable t) {
            QuantaTelegram.SheetCallbacks.unregister(token);
            QuantaClient.e("highlights sheet failed: " + t);
        }
    }

    private static void install(String token, final String path, final String label,
            final String inspectError, final String iconJson,
            final int stateGen, final int clientGen) {
        if (!current(stateGen, clientGen)) return;
        QuantaDexLoader.qdexLog("[qdex] install tapped: " + label, false);
        QuantaTelegram.HighlightsSheet.dismiss(token);
        final Object[] loading = QuantaClient.showLoading(null, "qdex import");
        final int gen = stateGen;
        QuantaClient.newThread(new Runnable() {
            public void run() {
                QuantaDexLoader.qdexLog("[qdex] importing " + label, false);
                boolean ok;
                try {
                    if (!current(gen, clientGen)) {
                        QuantaDexLoader.qdexLog("[qdex] import stale skipped", false);
                        ok = false;
                    } else {
                        ok = QuantaDexLoader.importQdexState(path) != 0;
                    }
                    if (ok && current(gen, clientGen)) {
                        QuantaClient.python("nativeSyncStore");
                        QuantaDexLoader.qdexLog("[qdex] applied " + label
                            + ": config synced, hooks installing", false);
                    }
                } catch (Throwable t) {
                    QuantaDexLoader.qdexLog("[qdex] import crashed: " + label
                        + ": " + t, true);
                    ok = false;
                }
                final boolean imported = ok;
                QuantaClient.dismissLoading(loading, "qdex import", new Runnable() {
                    public void run() {
                        if (!current(gen, clientGen)) {
                            QuantaDexLoader.qdexLog(
                                "[qdex] import result ignored: stale or closed", false);
                            return;
                        }
                        if (imported) {
                            QuantaDexLoader.qdexLog("[qdex] import success: installed "
                                + label + ", applying", false);
                            QuantaDexSheet.finishSheet();
                            try {
                                QuantaClient.pluginCall("teardownRestartItem");
                                QuantaClient.pluginCall("updateRestartItem");
                            } catch (Throwable t) {
                                QuantaDexLoader.qdexLog(
                                    "[qdex] restart item refresh failed: " + t, true);
                            }
                            QuantaDexSheet.bulletin("qdex import " + label);
                        } else {
                            String reason = QuantaDexLoader.dexFailReason();
                            if (reason == null || reason.length() == 0) {
                                reason = inspectError;
                            }
                            QuantaDexLoader.qdexLog("[qdex] import failed: " + label
                                + ": " + reason, true);
                            invalidSheet(reason, iconJson, gen, clientGen);
                        }
                    }
                });
            }
        }).start();
    }
}
