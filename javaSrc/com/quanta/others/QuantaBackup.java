package com.quanta.others;

import com.quanta.core.QuantaClient;
import com.quanta.core.QuantaConfig;
import com.quanta.core.QuantaDexLoader;
import com.quanta.core.QuantaLog;
import com.quanta.core.QuantaServerConfig;
import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public class QuantaBackup {

    private static final Map<String, Runnable> sheetCallbacks =
        new ConcurrentHashMap<String, Runnable>();
    private static final AtomicInteger sheetSeq = new AtomicInteger();
    private static final AtomicBoolean backupCheckRunning = new AtomicBoolean();
    private static final AtomicBoolean backupApplyRunning = new AtomicBoolean();
    private static final AtomicBoolean pluginsCheckRunning = new AtomicBoolean();
    private static final AtomicBoolean pluginsImportRunning = new AtomicBoolean();
    private static final java.util.concurrent.atomic.AtomicInteger backupOwnerSeq =
        new java.util.concurrent.atomic.AtomicInteger();
    private static final java.util.concurrent.atomic.AtomicInteger backupCheckOwner =
        new java.util.concurrent.atomic.AtomicInteger();
    private static final java.util.concurrent.atomic.AtomicInteger backupApplyOwner =
        new java.util.concurrent.atomic.AtomicInteger();
    private static final java.util.concurrent.atomic.AtomicInteger pluginsCheckOwner =
        new java.util.concurrent.atomic.AtomicInteger();
    private static final java.util.concurrent.atomic.AtomicInteger pluginsImportOwner =
        new java.util.concurrent.atomic.AtomicInteger();
    private static volatile int backupGeneration;

    private static int claimBackup(AtomicBoolean running,
            java.util.concurrent.atomic.AtomicInteger ownerRef) {
        if (!running.compareAndSet(false, true)) return 0;
        int owner = backupOwnerSeq.incrementAndGet();
        ownerRef.set(owner);
        return owner;
    }

    private static void releaseBackup(AtomicBoolean running,
            java.util.concurrent.atomic.AtomicInteger ownerRef, int owner,
            String label) {
        if (owner != 0 && ownerRef.compareAndSet(owner, 0)) {
            running.set(false);
            QuantaClient.i("[memory] backup flag released label=" + label
                + " owner=" + owner);
        } else {
            QuantaClient.i("[memory] backup flag stale release skipped label="
                + label + " owner=" + owner + " current=" + ownerRef.get());
        }
    }

    private QuantaBackup() {
    }

    public static void clear() {
        int count = sheetCallbacks.size();
        sheetCallbacks.clear();
        backupGeneration++;
        backupCheckRunning.set(false);
        backupApplyRunning.set(false);
        pluginsCheckRunning.set(false);
        pluginsImportRunning.set(false);
        backupCheckOwner.set(0);
        backupApplyOwner.set(0);
        pluginsCheckOwner.set(0);
        pluginsImportOwner.set(0);
        QuantaClient.i("[memory] backup teardown callbacks=" + count
            + " runningFlagsReset=true");
    }

    public static boolean handleSheetAction(String token, String action) {
        if (token == null || !token.startsWith("backup-")) {
            return false;
        }
        Runnable callback = sheetCallbacks.remove(token);
        QuantaClient.i("[hooks_backup] sheet action " + action + " token=" + token);
        if ("button".equals(action) && callback != null) {
            callback.run();
        }
        return true;
    }

    private static Object callAny(Object target, String name, Object... args)
            throws Exception {
        Class<?> type = target instanceof Class ? (Class<?>) target : target.getClass();
        Method found = null;
        for (Method method : type.getMethods()) {
            if (methodMatches(method, name, args)) {
                found = method;
                break;
            }
        }
        if (found == null) {
            for (Method method : type.getDeclaredMethods()) {
                if (methodMatches(method, name, args)) {
                    found = method;
                    break;
                }
            }
        }
        if (found == null) {
            throw new NoSuchMethodException(type.getName() + "." + name);
        }
        found.setAccessible(true);
        return found.invoke(target instanceof Class ? null : target, args);
    }

    private static boolean methodMatches(Method method, String name, Object[] args) {
        if (!method.getName().equals(name)
                || method.getParameterTypes().length != args.length) {
            return false;
        }
        Class<?>[] params = method.getParameterTypes();
        for (int idx = 0; idx < params.length; idx++) {
            Object arg = args[idx];
            if (arg == null) {
                if (params[idx].isPrimitive()) {
                    return false;
                }
                continue;
            }
            Class<?> param = params[idx];
            if (param.isPrimitive()) {
                param = param == boolean.class ? Boolean.class
                    : param == int.class ? Integer.class
                    : param == long.class ? Long.class
                    : param == float.class ? Float.class
                    : param == double.class ? Double.class : param;
            }
            if (!param.isAssignableFrom(arg.getClass())) {
                return false;
            }
        }
        return true;
    }

    private static Object fieldAny(Object target, String name) throws Exception {
        Class<?> type = target instanceof Class ? (Class<?>) target : target.getClass();
        Field field;
        try {
            field = type.getField(name);
        } catch (NoSuchFieldException ex) {
            field = type.getDeclaredField(name);
        }
        field.setAccessible(true);
        return field.get(target instanceof Class ? null : target);
    }

    private static Object controller() throws Exception {
        Class<?> cls = QuantaClient.cls(
            "com.exteragram.messenger.plugins.PluginsController");
        return callAny(cls, "getInstance");
    }

    private static Map<?, ?> pluginsMap(Object controller) throws Exception {
        try {
            Object value = callAny(controller, "getPlugins");
            if (value instanceof Map) {
                return (Map<?, ?>) value;
            }
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaBackup", "getPlugins failed", ignored);
        }
        Object value = fieldAny(controller, "plugins");
        return value instanceof Map ? (Map<?, ?>) value : Collections.emptyMap();
    }

    private static File pluginsDir(Object controller) throws Exception {
        try {
            Object value = callAny(controller, "getPluginsDir");
            if (value instanceof File) {
                return (File) value;
            }
            if (value != null) {
                return new File(String.valueOf(value));
            }
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaBackup", "getPluginsDir failed", ignored);
        }
        Object value = fieldAny(controller, "pluginsDir");
        return value instanceof File ? (File) value : new File(String.valueOf(value));
    }

    private static String pathFromMessage(Object messageObject) {
        try {
            Class<?> cls = QuantaClient.cls(
                "com.exteragram.messenger.utils.chats.ChatUtils");
            Object utils = callAny(cls, "getInstance");
            Object path = callAny(utils, "getPathToMessage", messageObject);
            return path == null ? null : String.valueOf(path);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaBackup", "pathFromMessage failed", t);
            QuantaClient.e("settings_tools: could not resolve file path from message: " + t);
            return null;
        }
    }

    private static String readText(File file) throws Exception {
        StringBuilder out = new StringBuilder();
        BufferedReader reader = new BufferedReader(new InputStreamReader(
            new FileInputStream(file), "UTF-8"));
        try {
            char[] buffer = new char[8192];
            int read;
            while ((read = reader.read(buffer)) > 0) {
                out.append(buffer, 0, read);
            }
        } finally {
            reader.close();
        }
        return out.toString();
    }

    private static JSONObject allSettingsOf(JSONObject backupData) throws Exception {
        JSONObject plugins = backupData.optJSONObject("plugins");
        if (plugins != null && plugins.length() > 0) {
            return plugins;
        }
        String pluginId = backupData.optString("plugin", "");
        if (!pluginId.isEmpty() && backupData.has("settings")) {
            JSONObject entry = new JSONObject();
            entry.put("settings", backupData.optJSONObject("settings"));
            JSONObject wrapped = new JSONObject();
            wrapped.put(pluginId, entry);
            return wrapped;
        }
        return plugins == null ? new JSONObject() : plugins;
    }

    private static boolean valuesEqual(Object current, Object value) {
        if (current == null || value == null || value == JSONObject.NULL) {
            return current == null && (value == null || value == JSONObject.NULL);
        }
        if (current instanceof Number && value instanceof Number) {
            return ((Number) current).doubleValue() == ((Number) value).doubleValue();
        }
        return current.equals(value) || String.valueOf(current).equals(String.valueOf(value));
    }

    private static void showSheet(String title, String subtitle, String description,
            String buttonText, String button2Text, final Runnable onButton) {
        final String token = "backup-" + sheetSeq.incrementAndGet();
        sheetCallbacks.put(token, onButton);
        QuantaClient.runUi(new Runnable() {
            public void run() {
                try {
                    JSONObject payload = new JSONObject();
                    payload.put("token", token);
                    payload.put("title", title);
                    payload.put("subtitle", subtitle);
                    if (description != null) {
                        payload.put("description", description);
                    }
                    payload.put("stickerPack", "exteraGramPlaceholders");
                    payload.put("stickerIndex", 6);
                    payload.put("buttonText", buttonText);
                    payload.put("button2Text", button2Text);
                    payload.put("hasButton2", true);
                    payload.put("showCloseButton", false);
                    payload.put("stickerCircle", true);
                    payload.put("stickerSize", 90);
                    payload.put("descriptionCentered", false);
                    payload.put("titleSubtitleGap", 15);
                    payload.put("lottieRaw", 0);
                    int account = 0;
                    try {
                        Object value = fieldAny(
                            QuantaClient.cls("org.telegram.messenger.UserConfig"),
                            "selectedAccount");
                        if (value instanceof Number) {
                            account = ((Number) value).intValue();
                        }
                    } catch (Throwable ignored) {
                        com.quanta.core.QuantaLog.e("QuantaBackup",
                            "selectedAccount failed", ignored);
                    }
                    payload.put("account", account);
                    Class<?> launch = QuantaClient.cls("org.telegram.ui.LaunchActivity");
                    Object activity = QuantaClient.field(launch, "instance");
                    if (activity == null) {
                        sheetCallbacks.remove(token);
                        QuantaClient.e("[hooks_backup] sheet failed: no activity");
                        return;
                    }
                    Class<?> sheet = QuantaDexLoader.loadClass("settings.dex",
                        "com.quanta.settings.QuantaInfoSheet",
                        activity.getClass().getClassLoader());
                    Object shown = sheet.getMethod("show", String.class, Object.class,
                        Object.class).invoke(null, payload.toString(), null, null);
                    if (!Boolean.TRUE.equals(shown)) {
                        sheetCallbacks.remove(token);
                        QuantaClient.e("[hooks_backup] sheet not shown");
                    } else {
                        QuantaClient.i("[hooks_backup] import sheet shown");
                    }
                } catch (Throwable t) {
                    sheetCallbacks.remove(token);
                    com.quanta.core.QuantaLog.e("QuantaBackup", "showSheet failed", t);
                    QuantaClient.e("[hooks_backup] sheet failed: " + t);
                }
            }
        });
    }

    public static void showBackupImportSheet(final Object messageObject) {
        QuantaClient.i("[hooks_backup] backup import tapped");
        final int checkOwner = claimBackup(backupCheckRunning, backupCheckOwner);
        if (checkOwner == 0) {
            QuantaClient.i("[hooks_backup] backup import ignored: already running");
            return;
        }
        QuantaClient.newThread(new Runnable() {
            public void run() {
                try {
                    Map<String, List<String>> changes = new TreeMap<String, List<String>>();
                    try {
                        String filePath = pathFromMessage(messageObject);
                        if (filePath != null) {
                            String content = readText(new File(filePath));
                            if (!content.isEmpty()) {
                                JSONObject allSettings = allSettingsOf(
                                    new JSONObject(content));
                                Object controller = controller();
                                Map<?, ?> installed = pluginsMap(controller);
                                Iterator<String> ids = allSettings.keys();
                                while (ids.hasNext()) {
                                    String pluginId = ids.next();
                                    if (!installed.containsKey(pluginId)) {
                                        continue;
                                    }
                                    JSONObject entry = allSettings.optJSONObject(pluginId);
                                    JSONObject settings = entry == null ? null
                                        : entry.optJSONObject("settings");
                                    Object engine = callAny(controller, "getPluginEngine",
                                        pluginId);
                                    if (engine == null || settings == null) {
                                        continue;
                                    }
                                    Object currentRaw = callAny(engine,
                                        "getAllPluginSettings", pluginId);
                                    Map<?, ?> current = currentRaw instanceof Map
                                        ? (Map<?, ?>) currentRaw : Collections.emptyMap();
                                    Iterator<String> keys = settings.keys();
                                    while (keys.hasNext()) {
                                        String key = keys.next();
                                        Object value = settings.opt(key);
                                        if (!valuesEqual(current.get(key), value)) {
                                            String label = key;
                                            if ("disable_link_preview_exclude_pattern"
                                                    .equals(key)) {
                                                String text = String.valueOf(value);
                                                label = key + " = " + text.substring(0,
                                                    Math.min(60, text.length()));
                                            }
                                            List<String> list = changes.get(pluginId);
                                            if (list == null) {
                                                list = new ArrayList<String>();
                                                changes.put(pluginId, list);
                                            }
                                            list.add(label);
                                        }
                                    }
                                }
                            }
                        }
                    } catch (Throwable t) {
                        com.quanta.core.QuantaLog.e("QuantaBackup",
                            "backup changes failed", t);
                        changes.clear();
                        List<String> unknown = new ArrayList<String>();
                        unknown.add("?");
                        changes.put("?", unknown);
                    }
                    int count = 0;
                    for (List<String> list : changes.values()) {
                        count += list.size();
                    }
                    if (count == 0) {
                        releaseBackup(backupCheckRunning, backupCheckOwner, checkOwner, "backup-check");
                        QuantaClient.i("[hooks_backup] backup same as current");
                        QuantaClient.bulletinUi("error", QuantaClient.string(
                            "settings_same_as_current",
                            "It looks like the settings are the same as the current ones."));
                        return;
                    }
                    String subtitle = count == 1
                        ? QuantaClient.string("changes_will_be_applied_singular",
                            "{count} change will be applied to the current settings.")
                            .replace("{count}", String.valueOf(count))
                        : QuantaClient.string("changes_will_be_applied_plural",
                            "{count} changes will be applied to the current settings.")
                            .replace("{count}", String.valueOf(count));
                    releaseBackup(backupCheckRunning, backupCheckOwner, checkOwner, "backup-check");
                    showSheet(QuantaClient.string("apply_settings_confirmation",
                            "Are you sure you want to apply these settings?"),
                        subtitle, null,
                        QuantaClient.string("yes_apply", "Yes, apply"),
                        QuantaClient.string("no_leave_as_is", "No, leave as is"),
                        new Runnable() {
                            public void run() {
                                QuantaClient.i("[hooks_backup] backup import confirmed");
                                final int applyOwner = claimBackup(
                                    backupApplyRunning, backupApplyOwner);
                                if (applyOwner == 0) {
                                    QuantaClient.i("[hooks_backup] backup apply ignored: already running");
                                    return;
                                }
                                final Object[] applyLoading = QuantaClient.showLoading(
                                    null, "backup import apply");
                                QuantaClient.newThread(new Runnable() {
                                    public void run() {
                                        try {
                                            if (importFromMessage(messageObject) > 0) {
                                                try {
                                                    QuantaClient.python("nativeApplyHooks");
                                                    QuantaClient.i(
                                                        "[hooks_backup] hooks re-applied");
                                                } catch (Throwable t) {
                                                    com.quanta.core.QuantaLog.e(
                                                        "QuantaBackup",
                                                        "applyHooks failed", t);
                                                    QuantaClient.e(
                                                        "[hooks_backup] failed to re-apply"
                                                        + " hooks after import: " + t);
                                                }
                                            }
                                        } finally {
                                            releaseBackup(backupApplyRunning, backupApplyOwner, applyOwner, "backup-apply");
                                            QuantaClient.dismissLoading(applyLoading,
                                                "backup import apply", null);
                                        }
                                    }
                                }, "QuantaBackup-apply").start();
                            }
                        });
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.e("QuantaBackup",
                        "showBackupImportSheet failed", t);
                    QuantaClient.e("[hooks_backup] error showing backup sheet: " + t);
                    releaseBackup(backupCheckRunning, backupCheckOwner, checkOwner, "backup-check");
                }
            }
        }, "QuantaBackup-sheet").start();
    }

    private static boolean isPluginEntry(ZipEntry entry) {
        if (entry.isDirectory()) {
            return false;
        }
        String name = entry.getName();
        return name.endsWith(".py") || name.endsWith(".elyx");
    }

    private static String destWithin(File pluginsDir, String entryName) {
        try {
            String base = pluginsDir.getCanonicalPath() + "/";
            String clean = entryName.replace("\\", "/");
            while (clean.startsWith("/")) {
                clean = clean.substring(1);
            }
            String dest = new File(pluginsDir, clean).getCanonicalPath();
            return dest.startsWith(base) ? dest : null;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaBackup", "destWithin failed", t);
            return null;
        }
    }

    private static String readZipText(ZipFile zip, ZipEntry entry, int maxLines)
            throws Exception {
        BufferedReader reader = new BufferedReader(new InputStreamReader(
            zip.getInputStream(entry), "UTF-8"));
        StringBuilder out = new StringBuilder();
        try {
            String line;
            int lines = 0;
            while ((line = reader.readLine()) != null
                    && (maxLines < 0 || lines < maxLines)) {
                out.append(line).append("\n");
                lines++;
            }
        } finally {
            reader.close();
        }
        return out.toString();
    }

    public static void showPluginsImportSheet(final Object messageObject) {
        QuantaClient.i("[hooks_backup] plugins import tapped");
        final int pluginsCheckOwnerValue = claimBackup(
            pluginsCheckRunning, pluginsCheckOwner);
        if (pluginsCheckOwnerValue == 0) {
            QuantaClient.i("[hooks_backup] plugins import ignored: already running");
            return;
        }
        QuantaClient.newThread(new Runnable() {
            public void run() {
                try {
                    String filePath = pathFromMessage(messageObject);
                    if (filePath == null) {
                        releaseBackup(pluginsCheckRunning, pluginsCheckOwner, pluginsCheckOwnerValue, "plugins-check");
                        QuantaClient.e("[hooks_backup] plugins import check failed: no file");
                        return;
                    }
                    Object controller = controller();
                    File dir = pluginsDir(controller);
                    int pluginCount = 0;
                    boolean hasSettings = false;
                    JSONObject pillData = null;
                    ZipFile zip = new ZipFile(new File(filePath));
                    try {
                        Enumeration<? extends ZipEntry> entries = zip.entries();
                        while (entries.hasMoreElements()) {
                            ZipEntry entry = entries.nextElement();
                            String name = entry.getName();
                            if (isPluginEntry(entry)) {
                                if (destWithin(dir, name) != null) {
                                    pluginCount++;
                                }
                            } else if ("plugin-settings.backup".equals(name)
                                    && !entry.isDirectory()) {
                                hasSettings = true;
                            } else if ("pill.json".equals(name) && !entry.isDirectory()) {
                                try {
                                    JSONObject data = new JSONObject(
                                        readZipText(zip, entry, -1));
                                    String pillName = data.optString("name", "").trim();
                                    if ("quanta-pill".equals(data.optString("type"))
                                            && !pillName.isEmpty()
                                            && data.optJSONArray("plugins") != null) {
                                        pillData = new JSONObject();
                                        pillData.put("name", pillName);
                                        JSONArray members = new JSONArray();
                                        JSONArray raw = data.optJSONArray("plugins");
                                        for (int idx = 0; idx < raw.length(); idx++) {
                                            String member = raw.optString(idx, "");
                                            if (!member.isEmpty()) {
                                                members.put(member);
                                            }
                                        }
                                        pillData.put("plugins", members);
                                    }
                                } catch (Throwable t) {
                                    com.quanta.core.QuantaLog.d("QuantaBackup",
                                        "bad pill.json: " + t);
                                }
                            }
                        }
                    } finally {
                        zip.close();
                    }
                    if (pluginCount == 0 && pillData == null) {
                        releaseBackup(pluginsCheckRunning, pluginsCheckOwner, pluginsCheckOwnerValue, "plugins-check");
                        QuantaClient.i("[hooks_backup] no plugins in file");
                        QuantaClient.bulletinUi("error", QuantaClient.string(
                            "no_plugins_in_file",
                            "No plugins found in file"));
                        return;
                    }
                    String subtitle;
                    if (pillData != null) {
                        if (pluginCount == 0) {
                            subtitle = QuantaClient.string("import_pill_alone",
                                "1 pill will be imported.");
                        } else if (pluginCount == 1) {
                            subtitle = QuantaClient.string("import_pill_with_plugin",
                                "1 pill with 1 plugin will be imported.");
                        } else {
                            subtitle = QuantaClient.string("import_pill_with_plugins",
                                "1 pill with {count} plugins will be imported.")
                                .replace("{count}", String.valueOf(pluginCount));
                        }
                    } else if (pluginCount == 1) {
                        subtitle = QuantaClient.string("plugins_will_be_imported_singular",
                            "{count} plugin will be imported.")
                            .replace("{count}", String.valueOf(pluginCount));
                    } else {
                        subtitle = QuantaClient.string("plugins_will_be_imported_plural",
                            "{count} plugins will be imported.")
                            .replace("{count}", String.valueOf(pluginCount));
                    }
                    if (hasSettings) {
                        subtitle += "\n" + QuantaClient.string(
                            "include_plugin_settings",
                            "Include plugin settings");
                        QuantaClient.i("[hooks_backup] plugins file"
                            + " includes settings");
                    }
                    final JSONObject pillFinal = pillData;
                    releaseBackup(pluginsCheckRunning, pluginsCheckOwner, pluginsCheckOwnerValue, "plugins-check");
                    showSheet(pillData != null
                            ? QuantaClient.string("import_pill_confirmation", "Import Pill?")
                            : QuantaClient.string("import_plugins_confirmation",
                                "Import Plugins?"),
                        subtitle, null,
                        QuantaClient.string("yes_import", "Yes, import"),
                        QuantaClient.string("cancel", "Cancel"),
                        new Runnable() {
                            public void run() {
                                QuantaClient.i("[hooks_backup] plugins import confirmed");
                                importPlugins(messageObject, pillFinal);
                            }
                        });
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.e("QuantaBackup",
                        "showPluginsImportSheet failed", t);
                    QuantaClient.e("[hooks_backup] error showing plugins sheet: " + t);
                    releaseBackup(pluginsCheckRunning, pluginsCheckOwner, pluginsCheckOwnerValue, "plugins-check");
                    QuantaClient.bulletinUi("error", QuantaClient.string(
                        "failed_to_read_plugins_file",
                        "Failed to read plugins file"));
                }
            }
        }, "QuantaBackup-pluginsSheet").start();
    }

    private static boolean installSharedPill(JSONObject pillData) {
        try {
            if (!QuantaDexLoader.isReady(QuantaClient.dex)) {
                QuantaClient.e("[hooks_backup] pill import failed: dex not ready");
                return false;
            }
            Class<?> launch = QuantaClient.cls("org.telegram.ui.LaunchActivity");
            Object activity = QuantaClient.field(launch, "instance");
            if (activity == null) {
                QuantaClient.e("[hooks_backup] pill import failed: no activity");
                return false;
            }
            Class<?> pills = QuantaDexLoader.loadClass("plugins.dex",
                "com.quanta.others.plugins.QuantaPills", activity.getClass().getClassLoader());
            Object result = pills.getMethod("importPill", String.class, String.class)
                .invoke(null, pillData.optString("name"),
                    pillData.optJSONArray("plugins").toString());
            boolean installed = Boolean.TRUE.equals(result);
            QuantaClient.i("[hooks_backup] pill import installed=" + installed
                + " name=" + pillData.optString("name"));
            return installed;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaBackup", "installSharedPill failed", t);
            QuantaClient.e("[hooks_backup] install shared pill failed: " + t);
            return false;
        }
    }

    private static void importPlugins(final Object messageObject,
            final JSONObject pillData) {
        final int importOwner = claimBackup(
            pluginsImportRunning, pluginsImportOwner);
        if (importOwner == 0) {
            QuantaClient.i("[hooks_backup] plugins import ignored: already running");
            return;
        }
        final Object[] dialog = new Object[1];
        final Object[] loadingView = new Object[1];
        QuantaClient.runUi(new Runnable() {
            public void run() {
                dialog[0] = QuantaClient.showLoading(null, "plugins import");
                QuantaClient.i("[hooks_backup] plugins import loading shown");
            }
        });
        QuantaClient.newThread(new Runnable() {
            public void run() {
                try {
                    String filePath = pathFromMessage(messageObject);
                    if (filePath == null) {
                        dismissDialog(dialog);
                        return;
                    }
                    Object controller = controller();
                    File dir = pluginsDir(controller);
                    Map<?, ?> installed = pluginsMap(controller);
                    List<ZipEntry> pluginEntries = new ArrayList<ZipEntry>();
                    String settingsText = null;
                    ZipFile zip = new ZipFile(new File(filePath));
                    try {
                        Enumeration<? extends ZipEntry> entries = zip.entries();
                        while (entries.hasMoreElements()) {
                            ZipEntry entry = entries.nextElement();
                            if (isPluginEntry(entry)) {
                                pluginEntries.add(entry);
                            } else if ("plugin-settings.backup".equals(
                                    entry.getName()) && !entry.isDirectory()) {
                                settingsText = readZipText(zip, entry, -1);
                            }
                        }
                        int total = pluginEntries.size();
                        int imported = 0;
                        int skipped = 0;
                        for (int idx = 0; idx < pluginEntries.size(); idx++) {
                            ZipEntry entry = pluginEntries.get(idx);
                            try {
                                String entryName = entry.getName();
                                String dest = destWithin(dir, entryName);
                                if (dest == null) {
                                    skipped++;
                                    QuantaClient.e("[hooks_backup] skipped unsafe entry "
                                        + entryName);
                                    continue;
                                }
                                String pluginId = entryName.replace(".elyx", "")
                                    .replace(".plugin", "").replace(".py", "");
                                Object existing = installed.get(pluginId);
                                if (existing != null && entryName.endsWith(".py")) {
                                    String head = readZipText(zip, entry, 20);
                                    String backupVer = null;
                                    for (String line : head.split("\n")) {
                                        if (line.contains("__version__")
                                                && line.contains("=")) {
                                            backupVer = line.split("=", 2)[1]
                                                .trim().replaceAll("^[\"']|[\"']$", "");
                                            break;
                                        }
                                    }
                                    if (backupVer != null) {
                                        Object version = callAny(existing, "getVersion");
                                        if (version != null && String.valueOf(version)
                                                .compareTo(backupVer) >= 0) {
                                            skipped++;
                                            QuantaClient.i("[hooks_backup] skipped "
                                                + pluginId
                                                + " (same or newer version)");
                                            continue;
                                        }
                                    }
                                }
                                InputStream input = zip.getInputStream(entry);
                                try {
                                    Files.copy(input, new File(dest).toPath(),
                                        StandardCopyOption.REPLACE_EXISTING);
                                } finally {
                                    input.close();
                                }
                                imported++;
                                QuantaClient.i("[hooks_backup] imported " + pluginId);
                            } catch (Throwable t) {
                                com.quanta.core.QuantaLog.e("QuantaBackup",
                                    "import entry failed", t);
                                QuantaClient.e("[hooks_backup] error importing "
                                    + entry.getName() + ": " + t);
                            } finally {
                                if (loadingView[0] != null && total > 0) {
                                    updateProgress(loadingView[0],
                                        (float) (idx + 1) / (float) total);
                                }
                            }
                        }
                        if (loadingView[0] != null) {
                            updateProgress(loadingView[0], 1.0f);
                        }
                        boolean pillInstalled = pillData != null
                            && installSharedPill(pillData);
                        if (imported > 0) {
                            reloadPythonEngine(controller, imported);
                        }
                        int settingsImported = 0;
                        if (settingsText != null && !settingsText.isEmpty()) {
                            File settingsFile = null;
                            try {
                                settingsFile = File.createTempFile(
                                    "quanta-plugin-settings-", ".backup",
                                    new File(QuantaClient.cacheDir));
                                java.io.FileWriter writer =
                                    new java.io.FileWriter(settingsFile);
                                try {
                                    writer.write(settingsText);
                                } finally {
                                    writer.close();
                                }
                                settingsImported = importSettings(
                                    settingsFile.getPath(), true);
                                QuantaClient.i("[hooks_backup] imported"
                                    + " settings count=" + settingsImported);
                            } catch (Throwable t) {
                                com.quanta.core.QuantaLog.e("QuantaBackup",
                                    "import embedded settings failed", t);
                                QuantaClient.e("[hooks_backup] embedded"
                                    + " settings import failed: " + t);
                            } finally {
                                if (settingsFile != null) {
                                    settingsFile.delete();
                                }
                            }
                        }
                        if (imported > 0) {
                            dismissDialog(dialog);
                            String message = QuantaClient.string(
                                "imported_plugins_count_reloaded",
                                "Imported {count} plugins successfully!")
                                .replace("{count}", String.valueOf(imported));
                            if (skipped > 0) {
                                message += " " + QuantaClient.string(
                                    "plugins_skipped_count", "({count} skipped)")
                                    .replace("{count}", String.valueOf(skipped));
                            }
                            QuantaClient.bulletinUi("success", message);
                            com.quanta.core.QuantaServerConfig.Telemetry.event(
                                "backup_result", "ok", "", "import_plugins", 0);
                            QuantaClient.i("[hooks_backup] import done imported="
                                + imported + " skipped=" + skipped);
                        } else {
                            dismissDialog(dialog);
                            if (settingsImported > 0) {
                                QuantaClient.bulletinUi("success", QuantaClient.string(
                                    "imported_settings_from_plugins",
                                    "Imported settings from {count} plugins")
                                    .replace("{count}",
                                        String.valueOf(settingsImported)));
                            } else if (pillInstalled) {
                                QuantaClient.bulletinUi("success", QuantaClient.string(
                                    "pill_imported", "Pill imported"));
                            } else if (skipped > 0) {
                                QuantaClient.bulletinUi("info", QuantaClient.string(
                                    "plugins_skipped_count", "({count} skipped)")
                                    .replace("{count}", String.valueOf(skipped)));
                            } else {
                                QuantaClient.bulletinUi("error", QuantaClient.string(
                                    "no_plugins_imported",
                                    "No plugins were imported"));
                            }
                            com.quanta.core.QuantaServerConfig.Telemetry.event(
                                "backup_result",
                                pillInstalled ? "ok" : "failed",
                                pillInstalled ? "" : "nothing_imported",
                                "import_plugins", 0);
                            QuantaClient.i("[hooks_backup] import done imported=0"
                                + " skipped=" + skipped + " pill=" + pillInstalled);
                        }
                    } finally {
                        zip.close();
                    }
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.e("QuantaBackup", "importPlugins failed", t);
                    QuantaClient.e("[hooks_backup] failed to import plugins: " + t);
                    dismissDialog(dialog);
                    QuantaClient.bulletinUi("error", QuantaClient.string(
                        "failed_to_import_plugins", "Failed to import plugins"));
                } finally {
                    releaseBackup(pluginsImportRunning, pluginsImportOwner, importOwner, "plugins-import");
                }
            }
        }, "QuantaBackup-import").start();
    }

    private static void dismissDialog(final Object[] dialog) {
        QuantaClient.runUi(new Runnable() {
            public void run() {
                try {
                    if (dialog[0] instanceof Object[]) {
                        QuantaClient.dismissLoadingNow((Object[]) dialog[0],
                            "plugins import", null);
                        dialog[0] = null;
                    } else if (dialog[0] != null
                            && Boolean.TRUE.equals(callAny(dialog[0], "isShowing"))) {
                        callAny(dialog[0], "dismiss");
                        QuantaClient.i("[hooks_backup] plugins import loading dismissed");
                    }
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.d("QuantaBackup",
                        "dismiss dialog failed: " + t);
                }
            }
        });
    }

    private static void updateProgress(final Object view, final float progress) {
        QuantaClient.runUi(new Runnable() {
            public void run() {
                try {
                    callAny(view, "setProgress", progress);
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.d("QuantaBackup",
                        "update progress failed: " + t);
                }
            }
        });
    }

    private static void reloadPythonEngine(Object controller, int imported) {
        QuantaClient.i("[hooks_backup] engine reload start imported=" + imported);
        try {
            Object enginesRaw = callAny(controller.getClass(), "getEngines");
            Object engine = enginesRaw instanceof Map
                ? ((Map<?, ?>) enginesRaw).get("python") : null;
            if (engine == null) {
                QuantaClient.e("[hooks_backup] python engine not found, skipping reload");
                return;
            }
            final CountDownLatch done = new CountDownLatch(1);
            callAny(engine, "loadPlugins", new Runnable() {
                public void run() {
                    done.countDown();
                }
            });
            if (!done.await(30, TimeUnit.SECONDS)) {
                QuantaClient.e("[hooks_backup] engine reload timed out imported="
                    + imported);
                return;
            }
            QuantaClient.i("[hooks_backup] engine reloaded after importing "
                + imported + " plugins");
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaBackup", "engine reload failed", t);
            QuantaClient.e("[hooks_backup] error reloading plugins: " + t);
        }
    }

    private static boolean isSafeExcludePattern(Object value) {
        if (!(value instanceof String) || ((String) value).length() > 500) {
            return false;
        }
        try {
            Pattern.compile((String) value);
        } catch (Throwable t) {
            return false;
        }
        return !Pattern.compile("\\)\\s*[+*{]").matcher((String) value).find();
    }

    private static Object jsonToJava(Object value) {
        if (value == null || value == JSONObject.NULL) {
            return null;
        }
        if (value instanceof JSONArray) {
            JSONArray array = (JSONArray) value;
            List<Object> out = new ArrayList<Object>();
            for (int idx = 0; idx < array.length(); idx++) {
                out.add(jsonToJava(array.opt(idx)));
            }
            return out;
        }
        if (value instanceof JSONObject) {
            JSONObject object = (JSONObject) value;
            Map<String, Object> out = new HashMap<String, Object>();
            Iterator<String> keys = object.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                out.put(key, jsonToJava(object.opt(key)));
            }
            return out;
        }
        return value;
    }

    public static int importSettings(String filePath, boolean quiet) {
        int imported = 0;
        JSONObject quantaSettings = new JSONObject();
        try {
            QuantaClient.i("settings_tools: importing settings from " + filePath);
            String content = readText(new File(filePath));
            if (content.isEmpty()) {
                QuantaClient.e("settings_tools: import file is empty or unreadable");
                if (!quiet) {
                    QuantaClient.bulletinUi("error", QuantaClient.string(
                        "failed_to_import_settings", "Failed to import settings"));
                }
                return 0;
            }
            JSONObject backupRoot = new JSONObject(content);
            JSONObject allSettings = allSettingsOf(backupRoot);
            Object controller = controller();
            Map<?, ?> installed = pluginsMap(controller);
            Iterator<String> ids = allSettings.keys();
            while (ids.hasNext()) {
                String pluginId = ids.next();
                try {
                    if (!installed.containsKey(pluginId)) {
                        QuantaClient.i("settings_tools: skipping " + pluginId
                            + ", not installed");
                        continue;
                    }
                    JSONObject entry = allSettings.optJSONObject(pluginId);
                    JSONObject settings = entry == null ? null
                        : entry.optJSONObject("settings");
                    Object engine = callAny(controller, "getPluginEngine", pluginId);
                    int pluginImported = 0;
                    if (engine != null && settings != null) {
                        Iterator<String> keys = settings.keys();
                        while (keys.hasNext()) {
                            String key = keys.next();
                            Object value = settings.opt(key);
                            try {
                                if ("quanta".equals(pluginId)
                                        && com.quanta.core.QuantaConfig
                                            .isDeadKey(key)) {
                                    QuantaClient.i("settings_tools: skipped dead key "
                                        + key);
                                    continue;
                                }
                                if ("quanta".equals(pluginId)
                                        && "quanta_id".equals(key)) {
                                    boolean adopted =
                                        QuantaServerConfig.adoptQuantaId(
                                            value instanceof String
                                                ? (String) value : null,
                                            "settings-import");
                                    QuantaClient.i("settings_tools: "
                                        + "Quanta ID import adopted="
                                        + adopted);
                                    if (adopted) {
                                        imported++;
                                        pluginImported++;
                                    }
                                    continue;
                                }
                                if ("disable_link_preview_exclude_pattern".equals(key)
                                        && !isSafeExcludePattern(value)) {
                                    QuantaClient.e("settings_tools: rejected unsafe regex"
                                        + " for " + pluginId + "." + key);
                                    continue;
                                }
                                if ("quanta".equals(pluginId)) {
                                    QuantaClient.storeSet(key, value);
                                    if (value instanceof Boolean || value instanceof Number
                                            || value instanceof String) {
                                        quantaSettings.put(key, value);
                                    }
                                } else {
                                    callAny(engine, "setPluginSetting", pluginId, key,
                                        jsonToJava(value));
                                }
                                imported++;
                                pluginImported++;
                            } catch (Throwable t) {
                                com.quanta.core.QuantaLog.e("QuantaBackup",
                                    "set setting failed", t);
                                QuantaClient.e("settings_tools: failed to set "
                                    + pluginId + "." + key + ": " + t);
                            }
                        }
                        callAny(controller, "loadPluginSettings", pluginId);
                        if (pluginImported > 0) {
                            final String notifyPluginId = pluginId;
                            QuantaClient.i("settings_tools: notify settings queued"
                                + " main thread plugin=" + notifyPluginId);
                            QuantaClient.post(new Runnable() {
                                @Override
                                public void run() {
                                    try {
                                        Class<?> centerClass = QuantaClient.cls(
                                            "org.telegram.messenger.NotificationCenter");
                                        Object center = callAny(centerClass,
                                            "getGlobalInstance");
                                        Object id = fieldAny(centerClass,
                                            "pluginSettingsRegistered");
                                        Method post = centerClass.getMethod(
                                            "postNotificationName", int.class,
                                            Object[].class);
                                        post.invoke(center,
                                            ((Number) id).intValue(),
                                            new Object[]{notifyPluginId});
                                        QuantaClient.i("settings_tools: notify"
                                            + " settings done plugin="
                                            + notifyPluginId);
                                    } catch (Throwable t) {
                                        com.quanta.core.QuantaLog.e(
                                            "QuantaBackup",
                                            "notify settings failed", t);
                                        QuantaClient.e("settings_tools: failed to"
                                            + " notify settings refresh for "
                                            + notifyPluginId + ": " + t);
                                    }
                                }
                            });
                        }
                        QuantaClient.i("settings_tools: imported " + pluginId);
                    }
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.e("QuantaBackup",
                        "import plugin settings failed", t);
                    QuantaClient.e("settings_tools: failed to import " + pluginId
                        + ": " + t);
                }
            }
            if (quantaSettings.length() > 0) {
                try {
                    com.quanta.core.QuantaConfig.load(QuantaClient.context());
                    com.quanta.core.QuantaConfig.syncFrom(quantaSettings);
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.e("QuantaBackup",
                        "java config sync failed", t);
                    QuantaClient.e("settings_tools: java config sync failed: " + t);
                }
            }
            JSONObject pluginPresets =
                backupRoot.optJSONObject("pluginPresets");
            if (pluginPresets != null) {
                try {
                    Class<?> presetsClass = QuantaDexLoader.loadClass(
                        "settings.dex", "com.quanta.others.QuantaPresets",
                        QuantaClient.context() == null
                            ? QuantaBackup.class.getClassLoader()
                            : QuantaClient.context().getClass()
                                .getClassLoader());
                    Object ok = presetsClass.getMethod("importFromCloud",
                        android.content.Context.class, JSONObject.class,
                        String.class).invoke(null, QuantaClient.context(),
                        pluginPresets, "settings-import");
                    if (Boolean.TRUE.equals(ok)) {
                        imported += 1;
                    }
                } catch (Throwable t) {
                    QuantaClient.e("[presets] settings import failed: " + t);
                }
            }
            com.quanta.core.QuantaServerConfig.Telemetry.event("backup_result",
                imported > 0 ? "ok" : "failed",
                imported > 0 ? "" : "nothing_imported", "import_settings", 0);
            if (imported > 0) {
                QuantaClient.i("settings_tools: imported " + imported
                    + " settings from " + allSettings.length() + " plugins");
                if (!quiet) {
                    QuantaClient.bulletinUi("success", QuantaClient.string(
                        "imported_settings_from_plugins",
                        "Imported settings from {count} plugins")
                        .replace("{count}", String.valueOf(allSettings.length())));
                }
            } else {
                QuantaClient.e("settings_tools: nothing was imported");
                if (!quiet) {
                    QuantaClient.bulletinUi("error", QuantaClient.string(
                        "failed_to_import_settings", "Failed to import settings"));
                }
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaBackup", "importSettings failed", t);
            QuantaClient.e("settings_tools: importSettings failed: " + t);
            if (!quiet) {
                QuantaClient.bulletinUi("error", QuantaClient.string(
                    "failed_to_import_settings", "Failed to import settings"));
            }
        }
        return imported;
    }

    public static int importFromMessage(Object messageObject) {
        String filePath = pathFromMessage(messageObject);
        if (filePath == null) {
            return 0;
        }
        QuantaClient.i("settings_tools: resolved import path " + filePath);
        return importSettings(filePath, false);
    }
}
