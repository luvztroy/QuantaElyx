package com.quanta.permissions;

import com.quanta.core.QuantaClient;
import com.quanta.core.QuantaDexLoader;
import com.quanta.core.QuantaLog;
import com.quanta.core.QuantaServerConfig;
import com.quanta.settings.QuantaNativeSettings;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.text.Layout;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;


import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RLottieDrawable;
import org.telegram.ui.Components.RLottieImageView;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public class QuantaPermissionsPage {

    private static void telemetry(String event, String result, String reason,
            String detail) {
        com.quanta.core.QuantaServerConfig.Telemetry.event(event, result, reason,
            detail, 0);
    }

    private static final String MASTER_KEY = "plugin_permissions_enabled";
    private static final String DISABLE_BY_DEFAULT_KEY =
        "perm_disable_access_by_default";
    private static final List<String> REQUESTABLE = QuantaPermissions.ALL.subList(
        1, QuantaPermissions.ALL.size());
    private static final Map<String, String> scanStates =
        new ConcurrentHashMap<String, String>();
    private static final Map<String, String> pageReadStates =
        new ConcurrentHashMap<String, String>();
    private static final Set<String> pluginPathDiagLogged =
        Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());
    private static final Set<String> fingerprintDiagLogged =
        Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());
    private static final Map<String, String> pluginPathMemo =
        new ConcurrentHashMap<String, String>();
    private static final Map<String, String> pluginIconResolveCache =
        new ConcurrentHashMap<String, String>();
    private static final Pattern ICON_PACK_PATTERN = Pattern.compile(
        "^[a-zA-Z][a-zA-Z0-9_]*/\\d+$");
    private static final Object pluginIconLock = new Object();
    private static final Map<String, Object> analysisTokens =
        new ConcurrentHashMap<String, Object>();
    private static final Map<String, Long> resetSuppressUntil =
        new ConcurrentHashMap<String, Long>();
    private static final Set<String> permissionReloading =
        Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());
    private static final ArrayDeque<Object[]> installConsentQueue =
        new ArrayDeque<Object[]>();
    private static boolean installConsentShowing;
    private static RLottieDrawable consentLottieCache;
    private static int consentLottieResId;
    private static int consentLottieSize;
    private static String installConsentShowingPid;
    private static final Set<String> installScanPids =
        Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());
    private static final Map<String, Long> recentInstallScans =
        new ConcurrentHashMap<String, Long>();
    private static final Map<String, Long> pageRetryAt =
        new ConcurrentHashMap<String, Long>();
    private static volatile long pageBatchRetryAt = 0;
    private static final Set<String> installPidLogged =
        Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());
    private static volatile String pendingInstallSource;
    private static volatile String pendingInstallTarget;
    private static volatile String pendingInstallFileName;
    private static volatile String pendingInstallPid;
    private static volatile long pendingInstallAt;
    private static final Map<Integer, String> GROUP_TITLES =
        new HashMap<Integer, String>();
    private static final Map<Integer, String> GROUP_FALLBACK =
        new HashMap<Integer, String>();
    private static final Map<String, String> SUMMARY_PHRASES =
        new HashMap<String, String>();

    static {
        GROUP_TITLES.put(3, "PluginAnalysisGroupCritical");
        GROUP_TITLES.put(2, "PluginAnalysisGroupDanger");
        GROUP_TITLES.put(1, "PluginAnalysisGroupCaution");
        GROUP_TITLES.put(0, "PluginAnalysisGroupInfo");
        GROUP_FALLBACK.put(3, "Critical");
        GROUP_FALLBACK.put(2, "Dangerous");
        GROUP_FALLBACK.put(1, "Needs attention");
        GROUP_FALLBACK.put(0, "Other");
        SUMMARY_PHRASES.put("hooks", "modify the app");
        SUMMARY_PHRASES.put("native", "run native code");
        SUMMARY_PHRASES.put("network", "use the network");
        SUMMARY_PHRASES.put("files", "read and write files");
        SUMMARY_PHRASES.put("messages.read", "read messages");
        SUMMARY_PHRASES.put("messages.send", "send messages");
        SUMMARY_PHRASES.put("intents", "open other apps");
    }

    private QuantaPermissionsPage() {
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
        Class<?> cls = Class.forName(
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
        }
        Object value = fieldAny(controller, "plugins");
        return value instanceof Map ? (Map<?, ?>) value : Collections.emptyMap();
    }

    private static boolean storeBool(String key, boolean fallback) {
        Object value = QuantaClient.storeGet(key);
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        if (value instanceof Number) {
            return ((Number) value).doubleValue() != 0;
        }
        return fallback;
    }

    private static boolean masterEnabled() {
        boolean stored = storeBool(MASTER_KEY, false);
        try {
            android.content.Context context = QuantaClient.context();
            if (context == null) {
                QuantaClient.w("[PluginEngine] permission master read failed: no context stored=" + stored);
                return stored;
            }
            android.content.SharedPreferences prefs = context
                .getSharedPreferences("quanta_config", 0);
            boolean enabled = prefs.getBoolean(MASTER_KEY, false);
            if (enabled != stored) {
                QuantaClient.i("[PluginEngine] permission master read enabled=" + enabled
                    + " source=quanta_config staleStore=" + stored);
            }
            return enabled;
        } catch (Throwable t) {
            QuantaClient.e("[PluginEngine] permission master read failed: " + t);
            return stored;
        }
    }

    private static android.content.SharedPreferences installPrefs() {
        android.content.Context context = QuantaClient.context();
        return context == null ? null
            : context.getSharedPreferences("quanta_config", 0);
    }

    private static boolean commitInstallPending() {
        try {
            android.content.SharedPreferences prefs = installPrefs();
            if (prefs == null) {
                return false;
            }
            android.content.SharedPreferences.Editor editor = prefs.edit();
            if (pendingInstallSource == null) {
                editor.remove("install_source_pending");
                editor.remove("install_source_pending_target");
                if (pendingInstallAt == 0) {
                    editor.remove("install_source_pending_at");
                } else {
                    editor.putLong("install_source_pending_at",
                        pendingInstallAt);
                }
            } else {
                editor.putString("install_source_pending", pendingInstallSource);
                if (pendingInstallTarget == null) {
                    editor.remove("install_source_pending_target");
                } else {
                    editor.putString("install_source_pending_target",
                        pendingInstallTarget);
                }
                editor.putLong("install_source_pending_at", pendingInstallAt);
            }
            if (pendingInstallFileName == null) {
                editor.remove("install_source_pending_file");
            } else {
                editor.putString("install_source_pending_file",
                    pendingInstallFileName);
            }
            if (pendingInstallPid == null) {
                editor.remove("install_source_pending_pid");
            } else {
                editor.putString("install_source_pending_pid",
                    pendingInstallPid);
            }
            return editor.commit();
        } catch (Throwable t) {
            QuantaClient.e("[install] source pending persist failed: " + t);
            return false;
        }
    }

    private static void restoreInstallPending() {
        if (pendingInstallSource != null) {
            return;
        }
        try {
            android.content.SharedPreferences prefs = installPrefs();
            if (prefs == null) {
                return;
            }
            pendingInstallSource = prefs.getString(
                "install_source_pending", null);
            pendingInstallTarget = prefs.getString(
                "install_source_pending_target", null);
            pendingInstallFileName = prefs.getString(
                "install_source_pending_file", null);
            pendingInstallPid = prefs.getString(
                "install_source_pending_pid", null);
            pendingInstallAt = prefs.getLong("install_source_pending_at", 0);
            if (pendingInstallSource != null) {
                QuantaClient.i("[install] source pending restored "
                    + pendingInstallSource + " pid=" + pendingInstallPid
                    + " target=" + pendingInstallTarget
                    + " ageMs=" + (System.currentTimeMillis()
                    - pendingInstallAt));
            }
        } catch (Throwable t) {
            QuantaClient.e("[install] source pending restore failed: " + t);
        }
    }

    private static void clearInstallPending(boolean keepFile) {
        pendingInstallSource = null;
        pendingInstallTarget = null;
        if (!keepFile) {
            pendingInstallAt = 0;
            pendingInstallFileName = null;
            pendingInstallPid = null;
        }
        commitInstallPending();
    }

    public static void captureInstallSource(Object messageObject,
            String filePath) {
        try {
            pendingInstallTarget = null;
            String label = installSourceLabel(messageObject);
            pendingInstallFileName = filePath == null ? null
                : new File(filePath).getName();
            pendingInstallPid = installPid(pythonEngine(), filePath, null);
            pendingInstallAt = System.currentTimeMillis();
            watchInstall(filePath);
            if (label == null || label.isEmpty()) {
                pendingInstallSource = null;
                pendingInstallTarget = null;
                commitInstallPending();
                QuantaClient.i("[install] source unknown file="
                    + pendingInstallFileName);
                return;
            }
            pendingInstallSource = label;
            boolean committed = commitInstallPending();
            QuantaClient.i("[install] source captured " + label
                + " pid=" + pendingInstallPid
                + " target=" + pendingInstallTarget
                + " committed=" + committed);
            if (!committed) {
                QuantaClient.e("[install] source capture persistence failed "
                    + label);
            }
        } catch (Throwable t) {
            clearInstallPending(false);
            com.quanta.core.QuantaLog.e("QuantaPermissionsPage",
                "captureInstallSource failed", t);
            QuantaClient.e("[install] source capture failed: " + t);
        }
    }

    public static void captureInstallSourceUnknown(String filePath) {
        try {
            pendingInstallSource = null;
            pendingInstallTarget = null;
            pendingInstallFileName = filePath == null ? null
                : new File(filePath).getName();
            pendingInstallPid = installPid(pythonEngine(), filePath, null);
            pendingInstallAt = System.currentTimeMillis();
            boolean committed = commitInstallPending();
            QuantaClient.i("[install] source unknown captured pid="
                + pendingInstallPid + " file=" + pendingInstallFileName
                + " committed=" + committed);
            watchInstall(filePath);
        } catch (Throwable t) {
            clearInstallPending(false);
            QuantaClient.e("[install] source unknown capture failed: " + t);
        }
    }

    private static Object pythonEngine() {
        try {
            Class<?> cls = Class.forName(
                "com.exteragram.messenger.plugins.PluginsController");
            Object engines = callAny(cls, "getEngines");
            return engines instanceof Map
                ? ((Map<?, ?>) engines).get("python") : null;
        } catch (Throwable t) {
            QuantaClient.w("[install] engine resolve failed: " + t);
            return null;
        }
    }

    private static void watchInstall(final String filePath) {
        try {
            final Object engine = pythonEngine();
            final String pid = installPid(engine, filePath, null);
            if (pid == null || "quanta".equals(pid)) {
                String msg = "[install] watch skipped pid=" + pid
                    + " file=" + filePath;
                if (pid == null) QuantaClient.w(msg); else QuantaClient.i(msg);
                return;
            }
            final Object baseline = pluginsMap(controller()).get(pid);
            String installed = pluginPath(pid);
            final long baselineMtime = installed == null ? 0
                : new File(installed).lastModified();
            QuantaClient.i("[install] watch start " + pid
                + " existing=" + (baseline != null));
            Thread thread = QuantaClient.newThread(new Runnable() {
                public void run() {
                    for (int i = 0; i < 360; i++) {
                        try {
                            Thread.sleep(500);
                            Object current = pluginsMap(controller())
                                .get(pid);
                            String path = pluginPath(pid);
                            long mtime = path == null ? 0
                                : new File(path).lastModified();
                            if (current != null && (baseline == null
                                    || current != baseline
                                    || mtime > baselineMtime)) {
                                QuantaClient.i("[install] watch detected "
                                    + pid + " attempt=" + i);
                                Long recent = recentInstallScans.get(pid);
                                if (recent != null && System
                                        .currentTimeMillis()
                                        - recent.longValue() < 30000) {
                                    QuantaClient.i("[install] watch dedupe "
                                        + pid + " hook already scanned");
                                    return;
                                }
                                recordInstall(engine, filePath, null, null);
                                scanAfterInstall(engine, filePath, null);
                                return;
                            }
                        } catch (Throwable t) {
                            QuantaClient.w("[install] watch failed " + pid
                                + ": " + t);
                            return;
                        }
                    }
                    QuantaClient.i("[install] watch timeout " + pid
                        + " not installed");
                }
            }, "quanta-install-watch");
            thread.setDaemon(true);
            thread.start();
        } catch (Throwable t) {
            QuantaClient.e("[install] watch start failed: " + t);
        }
    }

    private static String installSourceLabel(Object messageObject)
            throws Exception {
        Object owner = fieldAny(messageObject, "messageOwner");
        if (owner == null) {
            return null;
        }
        int account = 0;
        try {
            Object value = fieldAny(messageObject, "currentAccount");
            account = value instanceof Number ? ((Number) value).intValue() : 0;
        } catch (Throwable ignored) {
        }
        long currentDialogId = 0;
        boolean saved = false;
        try {
            Object value = callAny(messageObject, "getDialogId");
            currentDialogId = value instanceof Number
                ? ((Number) value).longValue() : 0;
        } catch (Throwable ignored) {
        }
        try {
            saved = Boolean.TRUE.equals(fieldAny(messageObject, "isSaved"));
        } catch (Throwable ignored) {
        }
        if (currentDialogId == 0) {
            currentDialogId = peerLong(owner, "dialog_id");
        }
        if (currentDialogId == 0) {
            Object currentPeer = fieldAny(owner, "peer_id");
            currentDialogId = peerLong(currentPeer, "user_id");
            if (currentDialogId == 0) {
                currentDialogId = -Math.max(peerLong(currentPeer, "channel_id"),
                    peerLong(currentPeer, "chat_id"));
            }
        }
        long selfId = 0;
        try {
            Class<?> userConfig = Class.forName(
                "org.telegram.messenger.UserConfig");
            Object config = callAny(userConfig, "getInstance", account);
            Object value = callAny(config, "getClientUserId");
            selfId = value instanceof Number ? ((Number) value).longValue() : 0;
            if (selfId == 0) {
                value = fieldAny(config, "clientUserId");
                selfId = value instanceof Number
                    ? ((Number) value).longValue() : 0;
            }
        } catch (Throwable t) {
            QuantaClient.w("[install] source self id failed: " + t);
        }
        if (saved || selfId != 0 && currentDialogId == selfId) {
            long dialogId = selfId != 0 ? selfId : currentDialogId;
            pendingInstallTarget = dialogId == 0 ? null
                : account + "|" + dialogId + "|0|" + peerLong(owner, "id");
            QuantaClient.i("[install] source saved messages dialog=" + dialogId
                + " via=" + (saved ? "isSaved" : "dialogId")
                + " target=" + pendingInstallTarget);
            return savedMessagesLabel();
        }
        Object fwd = fieldAny(owner, "fwd_from");
        Object peer = fwd == null ? null : fieldAny(fwd, "from_id");
        boolean forwarded = peer != null;
        if (peer == null) {
            peer = fieldAny(owner, "peer_id");
        }
        if (peer == null) {
            peer = fieldAny(owner, "from_id");
        }
        if (peer == null) {
            return null;
        }
        long dialogId = peerLong(peer, "user_id");
        if (dialogId == 0) {
            dialogId = -Math.max(peerLong(peer, "channel_id"),
                peerLong(peer, "chat_id"));
        }
        long topicId = 0;
        long messageId = forwarded ? peerLong(fwd, "channel_post")
            : peerLong(owner, "id");
        if (!forwarded && dialogId < 0) {
            try {
                Object topic = callAny(messageObject, "getTopicId");
                topicId = topic instanceof Number
                    ? ((Number) topic).longValue() : 0;
            } catch (Throwable t) {
                QuantaClient.w("[install] source topic failed: " + t);
            }
        }
        pendingInstallTarget = dialogId == 0 ? null
            : account + "|" + dialogId + "|" + topicId + "|" + messageId;
        Class<?> controllerClass = Class.forName(
            "org.telegram.messenger.MessagesController");
        Object controller = controllerClass.getMethod("getInstance",
            int.class).invoke(null, account);
        long channelId = peerLong(peer, "channel_id");
        long chatId = peerLong(peer, "chat_id");
        long userId = peerLong(peer, "user_id");
        if (channelId != 0 || chatId != 0) {
            Object chat = callAny(controller, "getChat",
                channelId != 0 ? channelId : chatId);
            return chat == null ? null : peerName(chat, "title");
        }
        if (userId != 0) {
            Object user = controllerClass.getMethod("getUser", Long.class)
                .invoke(controller, Long.valueOf(userId));
            return user == null ? null : peerName(user, "first_name");
        }
        return null;
    }

    private static String savedMessagesLabel() {
        try {
            Class<?> rString = Class.forName("org.telegram.messenger.R$string");
            Object id = fieldAny(rString, "SavedMessages");
            Class<?> locale = Class.forName(
                "org.telegram.messenger.LocaleController");
            Object value = locale.getMethod("getString", int.class)
                .invoke(null, ((Number) id).intValue());
            if (value != null && !String.valueOf(value).isEmpty()) {
                return String.valueOf(value);
            }
        } catch (Throwable ignored) {
        }
        return "Saved Messages";
    }

    private static long peerLong(Object peer, String name) {
        try {
            Object value = fieldAny(peer, name);
            return value instanceof Number ? ((Number) value).longValue() : 0;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private static String peerName(Object peer, String nameField)
            throws Exception {
        Object username = fieldAny(peer, "username");
        if (username != null && !String.valueOf(username).isEmpty()) {
            return "@" + username;
        }
        Object name = fieldAny(peer, nameField);
        if (name == null || String.valueOf(name).isEmpty()) {
            return null;
        }
        Object last = "first_name".equals(nameField)
            ? fieldAny(peer, "last_name") : null;
        return String.valueOf(name) + (last == null
            || String.valueOf(last).isEmpty() ? "" : " " + last);
    }

    private static String pluginName(String pid) {
        try {
            Object plugin = pluginsMap(controller()).get(pid);
            Object name = plugin == null ? null : callAny(plugin, "getName");
            return name == null || String.valueOf(name).isEmpty()
                ? pid : String.valueOf(name);
        } catch (Throwable t) {
            QuantaClient.w("[install] plugin name failed " + pid + ": " + t);
            return pid;
        }
    }

    public static String installPid(Object engine, String filePath,
            Object metadata) {
        String reason = "no-id";
        try {
            if (metadata != null) {
                Object id = callAny(metadata, "getId");
                if (id != null && String.valueOf(id).matches(
                        "[A-Za-z][A-Za-z0-9_-]{1,31}")) {
                    return String.valueOf(id);
                }
                reason = "metadata-no-id";
            }
        } catch (Throwable t) {
            reason = installPidReason(t);
        }
        String archiveId = com.quanta.core.QuantaServerConfig.Branch.pluginIdFromArchive(filePath);
        if (archiveId != null) {
            return archiveId;
        }
        try {
            if (engine != null && filePath != null) {
                Object map = callAny(engine, "parsePluginMetadata", filePath);
                if (map instanceof Map) {
                    Object id = ((Map<?, ?>) map).get("id");
                    if (id != null && String.valueOf(id).matches(
                            "[A-Za-z][A-Za-z0-9_-]{1,31}")) {
                        return String.valueOf(id);
                    }
                }
                reason = "client-no-id";
            }
        } catch (Throwable t) {
            reason = installPidReason(t);
        }
        String fallback = archiveId;
        String key = filePath + "\n" + fallback + "\n" + reason;
        if (installPidLogged.add(key)) {
            if (fallback != null) {
                QuantaClient.i("[install] plugin id fallback archive id="
                    + fallback + " reason=" + reason + " file=" + filePath);
            } else {
                QuantaClient.w("[install] plugin id failed reason=" + reason
                    + " file=" + filePath);
            }
        }
        return fallback;
    }

    private static String installPidReason(Throwable t) {
        Throwable cause = t instanceof java.lang.reflect.InvocationTargetException
            && ((java.lang.reflect.InvocationTargetException) t).getCause() != null
            ? ((java.lang.reflect.InvocationTargetException) t).getCause() : t;
        String[] lines = cause.getMessage() == null ? new String[0]
            : cause.getMessage().split("\\R");
        String message = "";
        for (int i = lines.length - 1; i >= 0; i--) {
            if (!lines[i].trim().isEmpty()) {
                message = lines[i].trim();
                break;
            }
        }
        String reason = cause.getClass().getName()
            + (message.isEmpty() ? "" : ": " + message);
        return reason.length() > 180 ? reason.substring(0, 180) : reason;
    }

    private static boolean persistInstallSource(String pid, String source,
            String target) {
        boolean committed = false;
        boolean readBack = false;
        try {
            android.content.SharedPreferences prefs = installPrefs();
            if (prefs != null) {
                android.content.SharedPreferences.Editor editor = prefs.edit()
                    .putString("install_source_" + pid, source);
                if (target == null) {
                    editor.remove("install_source_target_" + pid);
                } else {
                    editor.putString("install_source_target_" + pid, target);
                }
                committed = editor.commit();
                readBack = source.equals(prefs.getString(
                    "install_source_" + pid, null))
                    && (target == null ? prefs.getString(
                    "install_source_target_" + pid, null) == null
                    : target.equals(prefs.getString(
                    "install_source_target_" + pid, null)));
            }
        } catch (Throwable t) {
            QuantaClient.e("[install] source persist failed " + pid + ": " + t);
        }
        QuantaClient.storeSet("install_source_" + pid, source);
        QuantaClient.storeSet("install_source_target_" + pid, target);
        if (!committed || !readBack) {
            QuantaClient.e("[install] source persistence failed " + pid
                + " committed=" + committed + " readBack=" + readBack);
        }
        return committed && readBack;
    }

    private static boolean clearInstallSource(String pid) {
        boolean committed = false;
        try {
            android.content.SharedPreferences prefs = installPrefs();
            committed = prefs != null && prefs.edit()
                .remove("install_source_" + pid)
                .remove("install_source_target_" + pid).commit();
        } catch (Throwable t) {
            QuantaClient.e("[install] source clear failed " + pid + ": " + t);
        }
        QuantaClient.storeSet("install_source_" + pid, null);
        QuantaClient.storeSet("install_source_target_" + pid, null);
        QuantaClient.i("[install] source cleared " + pid
            + " committed=" + committed);
        return committed;
    }

    public static void recordInstall(Object engine, String filePath,
            Object metadata, String attributedPid) {
        try {
            restoreInstallPending();
            String pid = installPid(engine, filePath, metadata);
            if (pid != null && !"quanta".equals(pid)) {
                resetSuppressUntil.put(pid,
                    System.currentTimeMillis() + 30000);
            }
            if ("quanta".equals(pid)) {
                QuantaClient.i("[install] source record skipped quanta"
                    + " pendingPreserved=" + (pendingInstallSource != null));
                return;
            }
            boolean fromPlugin = attributedPid != null
                && !"quanta".equals(attributedPid);
            long pendingAge = System.currentTimeMillis() - pendingInstallAt;
            boolean pendingFresh = pendingInstallAt > 0
                && pendingAge < 900000;
            boolean pendingMatches = pendingFresh && pid != null
                && pid.equals(pendingInstallPid);
            if (pendingFresh && !pendingMatches && !fromPlugin) {
                QuantaClient.i("[install] source pending mismatch pid="
                    + pid + " pendingPid=" + pendingInstallPid
                    + " pendingSource=" + pendingInstallSource);
            }
            String source = fromPlugin ? pluginName(attributedPid)
                : pendingMatches ? pendingInstallSource : null;
            String target = !fromPlugin && pendingMatches
                ? pendingInstallTarget : null;
            if (pid == null || pid.isEmpty()) {
                QuantaClient.w("[install] source record failed pid=" + pid
                    + " source=" + source + " attributed=" + attributedPid
                    + " pendingAgeMs=" + pendingAge
                    + " pendingFile=" + pendingInstallFileName);
                return;
            }
            if (source == null || source.isEmpty()) {
                QuantaClient.i("[install] source unknown " + pid
                    + " file=" + pendingInstallFileName
                    + " pendingMatches=" + pendingMatches);
                if (!fromPlugin && pendingMatches) {
                    clearInstallSource(pid);
                    clearInstallPending(false);
                }
                return;
            }
            boolean persisted = persistInstallSource(pid, source, target);
            if (!fromPlugin) {
                clearInstallPending(true);
            }
            QuantaClient.i("[install] source recorded " + pid + " from "
                + source + " target=" + target
                + " persisted=" + persisted);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaPermissionsPage",
                "recordInstall failed", t);
            QuantaClient.e("[install] source record failed: " + t);
        }
    }

    private static String installSourceValue(String key) {
        try {
            android.content.SharedPreferences prefs = installPrefs();
            String value = prefs == null ? null : prefs.getString(key, null);
            if (value != null && !value.isEmpty()) {
                return value;
            }
        } catch (Throwable t) {
            QuantaClient.e("[install] source read failed " + key + ": " + t);
        }
        Object stored = QuantaClient.storeGet(key);
        String value = stored == null ? "" : String.valueOf(stored);
        if (!value.isEmpty()) {
            try {
                android.content.SharedPreferences prefs = installPrefs();
                boolean committed = prefs != null && prefs.edit()
                    .putString(key, value).commit();
                QuantaClient.i("[install] source read migrated " + key
                    + " committed=" + committed);
            } catch (Throwable t) {
                QuantaClient.e("[install] source read migration failed "
                    + key + ": " + t);
            }
        }
        return value;
    }

    public static String installSource(String pid) {
        return installSourceValue("install_source_" + pid);
    }

    public static String installSourceTarget(String pid) {
        return installSourceValue("install_source_target_" + pid);
    }

    private static File pluginIconDir() {
        String base = QuantaClient.filesDir;
        if (base == null || base.isEmpty()) {
            Context context = QuantaClient.context();
            if (context == null) {
                return null;
            }
            base = context.getFilesDir().getAbsolutePath();
        }
        return new File(new File(base, "quanta"), "plugin-icons");
    }

    private static File storedPluginIcon(String pid) {
        File dir = pluginIconDir();
        return dir == null ? null : new File(dir,
            pid.replaceAll("[^A-Za-z0-9_-]", "_") + ".png");
    }

    private static String rawIconValue(Object owner) {
        try {
            Object icon = owner == null ? null : callAny(owner, "getIcon");
            return icon == null ? null : String.valueOf(icon).trim();
        } catch (Throwable t) {
            QuantaClient.w("[permissions] plugin icon value failed: " + t);
            return null;
        }
    }

    private static boolean customIconValue(String icon) {
        return icon != null && !icon.isEmpty()
            && !ICON_PACK_PATTERN.matcher(icon).matches();
    }

    private static String metadataIconValue(String text) {
        if (text == null) {
            return null;
        }
        Matcher yaml = Pattern.compile(
            "(?m)^\\s*icon\\s*:\\s*[\\\"']?([^\\\"'\\r\\n]+)")
            .matcher(text);
        if (yaml.find()) {
            return yaml.group(1).trim();
        }
        Matcher json = Pattern.compile(
            "\\\"icon\\\"\\s*:\\s*\\\"([^\\\"]+)\\\"").matcher(text);
        if (json.find()) {
            return json.group(1).trim();
        }
        Matcher py = Pattern.compile(
            "(?m)^__icon__\\s*=\\s*[\\\"']([^\\\"']+)[\\\"']")
            .matcher(text);
        return py.find() ? py.group(1).trim() : null;
    }

    private static byte[] readBounded(InputStream input, int limit)
            throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[65536];
        int read;
        while ((read = input.read(buffer)) > 0) {
            if (out.size() + read > limit) {
                throw new IllegalArgumentException("icon too large");
            }
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }

    private static byte[] readFileBounded(File file, int limit)
            throws Exception {
        InputStream input = new FileInputStream(file);
        try {
            return readBounded(input, limit);
        } finally {
            input.close();
        }
    }

    private static String iconValueFromSource(String sourcePath) {
        if (sourcePath == null) {
            return null;
        }
        File source = new File(sourcePath);
        try {
            if (source.isDirectory()) {
                for (String name : new String[]{"metainfo.yml",
                        "metainfo.yaml", "metainfo.json"}) {
                    File meta = new File(source, name);
                    if (meta.isFile()) {
                        return metadataIconValue(new String(
                            readFileBounded(meta, 262144), "UTF-8"));
                    }
                }
                return null;
            }
            if (!source.isFile()) {
                return null;
            }
            try {
                ZipFile zip = new ZipFile(source);
                try {
                    for (String name : new String[]{"metainfo.yml",
                            "metainfo.yaml", "metainfo.json"}) {
                        ZipEntry entry = zip.getEntry(name);
                        if (entry != null) {
                            InputStream input = zip.getInputStream(entry);
                            try {
                                return metadataIconValue(new String(
                                    readBounded(input, 262144), "UTF-8"));
                            } finally {
                                input.close();
                            }
                        }
                    }
                } finally {
                    zip.close();
                }
            } catch (java.util.zip.ZipException ignored) {
                return metadataIconValue(new String(
                    readFileBounded(source, 1048576), "UTF-8"));
            }
        } catch (Throwable t) {
            QuantaClient.w("[permissions] plugin icon metadata failed "
                + sourcePath + ": " + t);
        }
        return null;
    }

    private static byte[] iconBytesFromSource(String sourcePath, String icon)
            throws Exception {
        if (sourcePath == null || !customIconValue(icon)) {
            return null;
        }
        File source = new File(sourcePath);
        if (source.isDirectory()) {
            File child = new File(source, icon);
            String root = source.getCanonicalPath() + File.separator;
            if (!child.getCanonicalPath().startsWith(root)
                    || !child.isFile()) {
                return null;
            }
            return readFileBounded(child, 4194304);
        }
        if (!source.isFile()) {
            return null;
        }
        try {
            ZipFile zip = new ZipFile(source);
            try {
                ZipEntry entry = zip.getEntry(icon);
                if (entry == null || entry.isDirectory()) {
                    return null;
                }
                InputStream input = zip.getInputStream(entry);
                try {
                    return readBounded(input, 4194304);
                } finally {
                    input.close();
                }
            } finally {
                zip.close();
            }
        } catch (java.util.zip.ZipException ignored) {
            File parent = source.getParentFile();
            if (parent == null) {
                return null;
            }
            File child = new File(parent, icon);
            String root = parent.getCanonicalPath() + File.separator;
            return child.getCanonicalPath().startsWith(root) && child.isFile()
                ? readFileBounded(child, 4194304) : null;
        }
    }

    private static List<String> installedIconSources(String pid) {
        List<String> sources = new ArrayList<String>();
        String path = pluginPath(pid);
        if (path != null) {
            sources.add(path);
            File file = new File(path);
            File parent = file.getParentFile();
            if (parent != null) {
                File elyx = "ElyxPlugins".equals(parent.getName())
                    ? parent : new File(parent, "ElyxPlugins");
                for (String ext : new String[]{".elyx", ".eaf",
                        ".plugins"}) {
                    sources.add(new File(new File(elyx, "archives"),
                        pid + ext).getPath());
                    sources.add(new File(new File(parent, "archives"),
                        pid + ext).getPath());
                }
            }
        }
        return sources;
    }

    private static boolean storePluginIcon(String pid, byte[] bytes,
            String origin) {
        File target = storedPluginIcon(pid);
        if (target == null || bytes == null || bytes.length == 0) {
            return false;
        }
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0
                    || bounds.outWidth > 4096 || bounds.outHeight > 4096) {
                throw new IllegalArgumentException("invalid icon "
                    + bounds.outWidth + "x" + bounds.outHeight);
            }
            int sample = 1;
            while (Math.max(bounds.outWidth, bounds.outHeight) / sample
                    > 512) {
                sample *= 2;
            }
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = sample;
            Bitmap bitmap = BitmapFactory.decodeByteArray(
                bytes, 0, bytes.length, options);
            if (bitmap == null) {
                throw new IllegalArgumentException("icon decode failed");
            }
            File dir = target.getParentFile();
            if (!dir.isDirectory() && !dir.mkdirs()) {
                throw new IllegalStateException("icon dir create failed");
            }
            File tmp = new File(dir, target.getName() + ".tmp");
            FileOutputStream out = new FileOutputStream(tmp);
            try {
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                    throw new IllegalStateException("icon encode failed");
                }
            } finally {
                out.close();
                bitmap.recycle();
            }
            if (target.exists() && !target.delete()) {
                tmp.delete();
                throw new IllegalStateException("icon replace failed");
            }
            if (!tmp.renameTo(target)) {
                tmp.delete();
                throw new IllegalStateException("icon rename failed");
            }
            pluginIconResolveCache.remove(pid);
            QuantaClient.i("[permissions] plugin icon stored " + pid
                + " origin=" + origin + " bytes=" + target.length()
                + " size=" + bounds.outWidth + "x" + bounds.outHeight);
            return true;
        } catch (Throwable t) {
            QuantaClient.e("[permissions] plugin icon store failed " + pid
                + " origin=" + origin + ": " + t);
            return false;
        }
    }

    private static boolean clearStoredPluginIcon(String pid, String reason) {
        synchronized (pluginIconLock) {
            return clearStoredPluginIconLocked(pid, reason);
        }
    }

    private static boolean clearStoredPluginIconLocked(String pid,
            String reason) {
        File target = storedPluginIcon(pid);
        boolean existed = target != null && target.isFile();
        boolean cleared = !existed || target.delete();
        pluginIconResolveCache.remove(pid);
        QuantaClient.i("[permissions] plugin icon cleared " + pid
            + " reason=" + reason + " existed=" + existed
            + " cleared=" + cleared);
        return cleared;
    }

    private static String capturePluginIcon(String pid, String sourcePath,
            String icon, String origin) {
        synchronized (pluginIconLock) {
            return capturePluginIconLocked(pid, sourcePath, icon, origin);
        }
    }

    private static String capturePluginIconLocked(String pid,
            String sourcePath, String icon, String origin) {
        QuantaClient.i("[permissions] plugin icon capture start " + pid
            + " origin=" + origin + " icon=" + icon
            + " source=" + sourcePath);
        try {
            if (icon == null) {
                icon = iconValueFromSource(sourcePath);
            }
            if (!customIconValue(icon)) {
                clearStoredPluginIcon(pid, icon == null
                    ? "no-custom-icon" : "pack-icon");
                QuantaClient.i("[permissions] plugin icon capture fallback "
                    + pid + " origin=" + origin + " icon=" + icon);
                return null;
            }
            byte[] bytes = iconBytesFromSource(sourcePath, icon);
            if (bytes == null) {
                for (String candidate : installedIconSources(pid)) {
                    bytes = iconBytesFromSource(candidate, icon);
                    if (bytes != null) {
                        sourcePath = candidate;
                        break;
                    }
                }
            }
            if (bytes == null) {
                QuantaClient.w("[permissions] plugin icon capture failed "
                    + pid + " origin=" + origin + " icon=" + icon
                    + " source=" + sourcePath);
                return null;
            }
            if (!storePluginIcon(pid, bytes, origin)) {
                return null;
            }
            File stored = storedPluginIcon(pid);
            QuantaClient.i("[permissions] plugin icon capture ok " + pid
                + " origin=" + origin + " source=" + sourcePath
                + " stored=" + stored.getPath());
            return stored.getPath();
        } catch (Throwable t) {
            QuantaClient.e("[permissions] plugin icon capture failed " + pid
                + " origin=" + origin + ": " + t);
            return null;
        }
    }

    private static void captureInstallIconAsync(final String pid,
            final String installPath, final Object metadata) {
        Thread worker = QuantaClient.newThread(new Runnable() {
            @Override
            public void run() {
                capturePluginIcon(pid, installPath,
                    rawIconValue(metadata), "install");
            }
        }, "QuantaPluginIcon");
        worker.setDaemon(true);
        worker.start();
    }

    private static String resolvePluginIcon(String pid, Object plugin) {
        String icon = rawIconValue(plugin);
        if (!customIconValue(icon)) {
            File stored = storedPluginIcon(pid);
            if (stored != null && stored.isFile()) {
                clearStoredPluginIcon(pid, icon == null
                    ? "no-custom-icon" : "pack-icon");
            }
            return null;
        }
        File stored = storedPluginIcon(pid);
        String signature = icon;
        String sourcePath = null;
        for (String candidate : installedIconSources(pid)) {
            File source = new File(candidate);
            File stat = source.isDirectory() ? new File(source, icon)
                : source;
            if (stat.isFile()) {
                signature += "|" + candidate + "|" + stat.lastModified()
                    + "|" + stat.length();
                if (sourcePath == null) {
                    sourcePath = candidate;
                }
            }
        }
        if (stored != null && stored.isFile()
                && signature.equals(pluginIconResolveCache.get(pid))) {
            return stored.getPath();
        }
        String captured = capturePluginIcon(pid, sourcePath, icon,
            "installed");
        if (captured != null) {
            pluginIconResolveCache.put(pid, signature);
            return captured;
        }
        return stored != null && stored.isFile() ? stored.getPath() : null;
    }

    private static long pluginIconVersion(String path) {
        if (path == null) {
            return 0;
        }
        File file = new File(path);
        return file.isFile() ? file.lastModified() ^ file.length() : 0;
    }

    private static List<String> parseCsv(String csv) {
        List<String> out = new ArrayList<String>();
        if (csv == null) {
            return out;
        }
        for (String part : csv.split(",")) {
            String key = part.trim();
            if (!key.isEmpty() && !out.contains(key)) {
                out.add(key);
            }
        }
        return out;
    }

    private static String toCsv(List<String> values) {
        StringBuilder out = new StringBuilder();
        for (String value : values) {
            if (out.length() > 0) {
                out.append(",");
            }
            out.append(value);
        }
        return out.toString();
    }

    private static int levelForGrants(List<String> grants) {
        if (grants.contains(QuantaPermissions.HOOKS)
                || grants.contains(QuantaPermissions.NATIVE)) {
            return QuantaPermissions.TRUSTED;
        }
        return grants.isEmpty() ? QuantaPermissions.ISOLATED
            : QuantaPermissions.GATED;
    }

    private static int deniedMask(String pid) {
        int denied = 0;
        for (String perm : REQUESTABLE) {
            if (QuantaPermissions.isDenied(pid, perm)) {
                denied |= QuantaPermissionsV2.bitFor(perm);
            }
        }
        return denied;
    }

    private static boolean firstRecord(String pid) {
        String stored = QuantaPermissions.getStoredCsv(pid);
        return QuantaPermissions.getFingerprint(pid) == null
            && (stored == null || stored.isEmpty()
                && QuantaPermissionsV2.analysis(pid)[0] == 0);
    }

    private static void queueAnalysisV2(final String pid, final String path,
            final int mode, final int level) {
        if (level < 2 && QuantaPermissionsScan.analyserUnavailable()) {
            if ("pending".equals(scanStates.get(pid))) {
                scanStates.put(pid, "failed");
            }
            QuantaPermissionsScan.noteBreakerSkip(level == 1
                ? "page-batch" : "background-mode-" + mode);
            QuantaClient.notifyPermScanDone(pid, "skipped");
            return;
        }
        if (installScanPids.contains(pid)) {
            QuantaClient.i("[permissions] background scan dedupe " + pid
                + " install scan in progress mode=" + mode);
            return;
        }
        if (path == null || !new File(path).exists()) {
            scanStates.remove(pid);
            QuantaClient.i("[permissions] background scan skipped no path "
                + pid + " path=" + path + " exists=false mode=" + mode
                + " status=no-path");
            QuantaClient.notifyPermScanDone(pid, "skipped");
            return;
        }
        final Object token = new Object();
        analysisTokens.put(pid, token);
        scanStates.put(pid, "pending");
        final String trigger = level >= 2 ? "page"
            : level == 1 ? "page-batch" : "background-mode-" + mode;
        QuantaClient.i("[permissions] background scan start " + pid
            + " mode=" + mode + " trigger=" + trigger);
        QuantaPermissionsScan.analyzeV2Async(pid, path, mode, level,
            new QuantaPermissionsScan.AnalysisCallback() {
                public void done(String signature, int[] result, int status,
                        String message, long elapsedMs, boolean skipped) {
                    if (analysisTokens.get(pid) != token) {
                        QuantaClient.i("[PermissionGate] analyzer v2 stale "
                            + "result dropped " + pid);
                        return;
                    }
                    analysisTokens.remove(pid);
                    applyAnalysisV2(pid, path, signature, result, mode,
                        status, message, elapsedMs, skipped, trigger);
                }
            });
    }

    private static void applyAnalysisV2(String pid, String path,
            String signature, int[] result, int mode, int status,
            String message, long elapsedMs, boolean skipped,
            String trigger) {
        try {
            if (result == null || signature == null) {
                scanStates.put(pid, "failed");
                if (skipped) {
                    QuantaClient.notifyPermScanDone(pid, "skipped");
                    return;
                }
                String scanFail = "[permissions] background scan failed " + pid
                    + " path=" + path + " exists="
                    + (path != null && new File(path).exists())
                    + " mode=" + mode + " status="
                    + (signature == null ? "no-signature" : status)
                    + " message=" + message + " elapsedMs=" + elapsedMs
                    + " trigger=" + trigger + " grants unchanged";
                if (signature == null) QuantaClient.e(scanFail);
                else QuantaClient.w(scanFail);
                QuantaPermissionsLog.recordEvent(pid, "scan", "failed");
                telemetry("permission_scan", "failed",
                    signature == null ? "no_signature"
                        : status == 1 ? "no_result_unavailable"
                        : status == 4 ? "no_result_crashed"
                        : status == -2 ? "no_result_timeout"
                        : status == 0 ? "no_result_empty"
                        : "no_result",
                    "mode_" + mode);
                QuantaClient.notifyPermScanDone(pid, "failed");
                return;
            }
            int detected = result[0];
            int granted = QuantaPermissionsV2.csvMask(
                QuantaPermissions.getStoredCsv(pid));
            int[] prior = QuantaPermissionsV2.analysis(pid);
            int pending;
            int grants;
            int effectiveMode = mode == 3 || mode == 1 && firstRecord(pid)
                ? 0 : mode;
            QuantaClient.i("[permissions] background scan apply " + pid
                + " mode=" + mode + " effectiveMode=" + effectiveMode
                + " detected=" + QuantaPermissionsV2.maskCsv(detected)
                + " granted=" + QuantaPermissionsV2.maskCsv(granted)
                + " denied=" + QuantaPermissionsV2.maskCsv(deniedMask(pid))
                + " prior=" + QuantaPermissionsV2.maskCsv(prior[0])
                + " disableByDefault="
                + storeBool(DISABLE_BY_DEFAULT_KEY, false)
                + " level=" + QuantaPermissions.getLevel(pid));
            if (effectiveMode == 0) {
                boolean userChanged = granted != 0
                    || QuantaPermissions.getLevel(pid)
                        == QuantaPermissions.TRUSTED;
                grants = userChanged ? granted
                    : detected & QuantaPermissionsV2.GATED_MAX
                        & ~QuantaPermissionsV2.BIT_UI & ~deniedMask(pid);
                if (storeBool(DISABLE_BY_DEFAULT_KEY, false) && !userChanged) {
                    grants = 0;
                }
                pending = detected & QuantaPermissionsV2.DANGEROUS & ~granted;
                if (!userChanged) {
                    QuantaPermissions.applyState(pid, grants == 0
                        ? QuantaPermissions.ISOLATED
                        : QuantaPermissions.GATED, grants, pending);
                }
            } else if (effectiveMode == 2) {
                grants = granted;
                pending = detected & QuantaPermissionsV2.DANGEROUS
                    & ~granted;
            } else {
                int newDangerous = detected
                    & QuantaPermissionsV2.DANGEROUS & ~prior[0] & ~granted;
                int removed = prior[0] & ~detected
                    & QuantaPermissionsV2.GATED_MAX
                    & ~QuantaPermissionsV2.BIT_UI;
                int added = storeBool(DISABLE_BY_DEFAULT_KEY, false)
                        || prior[0] == 0 ? 0
                    : detected & ~prior[0]
                        & QuantaPermissionsV2.GATED_MAX
                        & ~QuantaPermissionsV2.BIT_UI & ~deniedMask(pid);
                grants = (granted & ~removed) | added;
                pending = newDangerous | (prior[1] & detected
                    & QuantaPermissionsV2.DANGEROUS & ~granted);
                int level = (grants & QuantaPermissionsV2.DANGEROUS) != 0
                    ? QuantaPermissions.TRUSTED
                    : grants == 0 ? QuantaPermissions.ISOLATED
                    : QuantaPermissions.GATED;
                QuantaPermissions.applyState(pid, level, grants, pending);
                QuantaClient.i("[PermissionGate] code-change diff " + pid
                    + " newDangerous="
                    + QuantaPermissionsV2.maskCsv(newDangerous)
                    + " removed=" + QuantaPermissionsV2.maskCsv(removed));
            }
            String stamp = signature;
            boolean scanChanged = !stamp.equals(
                    QuantaPermissions.getFingerprint(pid))
                || prior[0] != detected || prior[1] != pending;
            QuantaPermissionsV2.recordAnalysisAsync(pid, detected, pending,
                stamp);
            if (scanChanged) {
                QuantaPermissionsLog.recordEvent(pid, "scan",
                    QuantaPermissionsV2.maskCsv(pending));
            }
            scanStates.remove(pid);
            QuantaClient.notifyPermScanDone(pid, "result");
            telemetry("permission_scan", "ok", "", "mode_" + mode);
            QuantaClient.i("[permissions] background scan complete " + pid
                + " grants=" + QuantaPermissionsV2.maskCsv(grants)
                + " pending=" + QuantaPermissionsV2.maskCsv(pending));
            if (mode == 0 || mode == 1) {
                maybeShowInstallConsent(pid, detected
                    & QuantaPermissionsV2.DANGEROUS & ~grants);
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaPermissionsPage",
                "applyAnalysisV2 failed", t);
            telemetry("permission_scan", "failed", "exception", "mode_" + mode);
            QuantaClient.e("[PermissionGate] analyzer v2 apply failed " + pid
                + ": " + t);
        }
    }

    private static void handleResetV2(String pid, String path,
            String signature, int level) {
        try {
            if (signature == null) {
                scanStates.put(pid, "failed");
                QuantaClient.e("[permissions] background scan failed no hash "
                    + pid + " path=" + path + " exists="
                    + (path != null && new File(path).exists())
                    + " status=no-hash");
                QuantaClient.notifyPermScanDone(pid, "failed");
                return;
            }
            String stamped = QuantaPermissions.getFingerprint(pid);
            if (signature.equals(stamped)) {
                if (path != null && QuantaPermissionsScan.cachedRowsJson(
                        path, signature) != null) {
                    scanStates.remove(pid);
                    QuantaClient.notifyPermScanDone(pid, "result");
                } else {
                    QuantaClient.i("[permissions] scan cache miss " + pid
                        + " code unchanged, background scan");
                    queueAnalysisV2(pid, path, 2, level);
                }
                return;
            }
            if (stamped != null && (signature.equals(stamped)
                    || stamped.startsWith(signature + "|a"))) {
                QuantaClient.i("[PermissionGate] analyzer version changed, rescan "
                    + pid);
                queueAnalysisV2(pid, path, 2, level);
                return;
            }
            boolean isNew = firstRecord(pid);
            if (isNew) {
                QuantaPermissions.applyState(pid, QuantaPermissions.ISOLATED,
                    0, 0);
            } else {
                int granted = QuantaPermissionsV2.csvMask(
                    QuantaPermissions.getStoredCsv(pid));
                QuantaPermissionsV2.setPendingAsync(pid,
                    granted & QuantaPermissionsV2.DANGEROUS);
            }
            QuantaClient.i("[PermissionGate] code changed v2 " + pid
                + " new=" + isNew + " dangerous pending consent");
            queueAnalysisV2(pid, path, isNew ? 0 : 1, level);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaPermissionsPage",
                "resetV2 failed", t);
            QuantaClient.e("[PermissionGate] code-change check v2 failed " + pid
                + ": " + t);
        }
    }

    private static void resetV2(final String pid) {
        resetV2(pid, 0);
    }

    private static void resetV2(final String pid, final int level) {
        if (level < 2 && QuantaPermissionsScan.analyserUnavailable()) {
            QuantaPermissionsScan.noteBreakerSkip(level == 1
                ? "page-batch" : "background");
            return;
        }
        final String path = pluginPath(pid);
        if (path == null) {
            scanStates.remove(pid);
            QuantaClient.i("[permissions] background scan skipped no path "
                + pid + " path=null exists=false status=no-path");
            QuantaClient.notifyPermScanDone(pid, "skipped");
            return;
        }
        scanStates.put(pid, "pending");
        QuantaPermissionsScan.hashV2Async(pid, path,
            new QuantaPermissionsScan.SignatureCallback() {
                public void done(String signature) {
                    handleResetV2(pid, path, signature, level);
                }
            });
    }

    public static void scanInstalledPlugins() {
        preloadConsentSticker(QuantaClient.context());
        scanInstalledPlugins(0);
    }

    private static void scanInstalledPlugins(int level) {
        try {
            int queued = 0;
            for (Object id : new ArrayList<Object>(
                    pluginsMap(controller()).keySet())) {
                String pid = String.valueOf(id);
                if (!"quanta".equals(pid)) {
                    if (level == 0) {
                        resetIfCodeChanged(pid, null);
                    } else {
                        resetV2(pid, level);
                    }
                    queued++;
                }
            }
            QuantaClient.i("[permissions] background scan queued installed="
                + queued + " level=" + level + " analyserUnavailable="
                + QuantaPermissionsScan.analyserUnavailable());
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaPermissionsPage",
                "scanInstalledPlugins failed", t);
            QuantaClient.e("[permissions] background scan installed failed: "
                + t);
        }
    }

    public static void clearInstallScanSuppress(Object engine,
            String installPath, Object metadata) {
        String pid = installPid(engine, installPath, metadata);
        if (pid != null) {
            resetSuppressUntil.remove(pid);
            QuantaClient.i("[permissions] install scan suppress cleared "
                + pid);
        }
    }

    public static void scanAfterInstall(Object engine, String installPath,
            Object metadata) {
        final String pid = installPid(engine, installPath, metadata);
        if (pid == null || "quanta".equals(pid)) {
            QuantaClient.w("[permissions] install scan skipped pid=" + pid);
            return;
        }
        long now = System.currentTimeMillis();
        Long recent = recentInstallScans.put(pid, now);
        if (recent != null && now - recent.longValue() < 30000) {
            QuantaClient.i("[permissions] install scan dedupe " + pid);
            return;
        }
        resetSuppressUntil.put(pid, now + 30000);
        captureInstallIconAsync(pid, installPath, metadata);
        installScanPids.add(pid);
        final boolean isNew = firstRecord(pid);
        if (isNew) {
            QuantaPermissions.applyState(pid, QuantaPermissions.ISOLATED,
                0, 0);
        } else {
            int granted = QuantaPermissionsV2.csvMask(
                QuantaPermissions.getStoredCsv(pid));
            QuantaPermissionsV2.setPendingAsync(pid,
                granted & QuantaPermissionsV2.DANGEROUS);
        }
        final Object token = new Object();
        analysisTokens.put(pid, token);
        scanStates.put(pid, "pending");
        restoreInstallPending();
        String installName = pendingInstallAt > 0
                && System.currentTimeMillis() - pendingInstallAt < 900000
                ? pendingInstallFileName : null;
        pendingInstallFileName = null;
        commitInstallPending();
        QuantaClient.i("[permissions] background install scan start " + pid
            + " new=" + isNew + " installName=" + installName);
        final String installedPath = pluginPath(pid);
        QuantaPermissionsScan.analyzeInstallAsync(pid, installedPath,
            installPath, installName, new QuantaPermissionsScan.AnalysisCallback() {
                public void done(String signature, int[] result, int status,
                        String message, long elapsedMs, boolean skipped) {
                    if (analysisTokens.get(pid) != token) {
                        installScanPids.remove(pid);
                        resetSuppressUntil.remove(pid);
                        QuantaClient.i("[permissions] install scan stale "
                            + "result dropped " + pid);
                        return;
                    }
                    analysisTokens.remove(pid);
                    installScanPids.remove(pid);
                    applyAnalysisV2(pid, installedPath, signature, result,
                        isNew ? 0 : 1, status, message, elapsedMs, skipped,
                        "install");
                    resetSuppressUntil.remove(pid);
                    QuantaClient.i("[permissions] install scan suppress "
                        + "released " + pid);
                }
            });
    }

    private static void maybeShowInstallConsent(String pid, int bits) {
        try {
            boolean master = masterEnabled();
            if (bits == 0 || !master) {
                QuantaClient.i("[permissions] install consent skipped " + pid
                    + " bits=" + QuantaPermissionsV2.maskCsv(bits)
                    + " master=" + master);
                return;
            }
            synchronized (installConsentQueue) {
                if (pid.equals(installConsentShowingPid)) {
                    QuantaClient.i("[permissions] install consent dedupe "
                        + pid + " showing");
                    return;
                }
                for (Object[] queued : installConsentQueue) {
                    if (pid.equals(queued[0])) {
                        QuantaClient.i("[permissions] install consent dedupe "
                            + pid + " bits="
                            + QuantaPermissionsV2.maskCsv(bits));
                        return;
                    }
                }
                installConsentQueue.add(new Object[]{pid, bits, 0});
            }
            QuantaClient.i("[permissions] install consent queued " + pid
                + " bits=" + QuantaPermissionsV2.maskCsv(bits));
            QuantaClient.runUi(new Runnable() {
                public void run() {
                    showNextInstallConsent();
                }
            });
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaPermissionsPage",
                "install consent queue failed", t);
            QuantaClient.e("[permissions] install consent failed " + pid
                + ": " + t);
        }
    }

    private static TextView installConsentButton(Context context,
            String label, boolean primary) {
        TextView button = new TextView(context);
        int background = Theme.getColor(primary
            ? Theme.key_featuredStickers_addButton
            : Theme.key_windowBackgroundWhite);
        button.setBackground(Theme.createSimpleSelectorRoundRectDrawable(
            AndroidUtilities.dp(25), background, Theme.getColor(primary
                ? Theme.key_featuredStickers_addButtonPressed
                : Theme.key_windowBackgroundWhite)));
        button.setGravity(Gravity.CENTER);
        button.setSingleLine(true);
        button.setText(label);
        button.setTextColor(Theme.getColor(primary
            ? Theme.key_featuredStickers_buttonText
            : Theme.key_dialogTextBlack));
        button.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        button.setTypeface(AndroidUtilities.bold());
        button.setClickable(true);
        return button;
    }

    private static boolean[] lockConsentSheet(BottomSheet sheet,
            String label) {
        boolean[] locked = new boolean[]{true};
        sheet.setCanDismissWithSwipe(false);
        sheet.setCanDismissWithTouchOutside(false);
        sheet.setCancelable(false);
        sheet.setCanceledOnTouchOutside(false);
        try {
            sheet.setDelegate(
                new BottomSheet.BottomSheetDelegateInterface() {
                    public void onOpenAnimationStart() {
                    }

                    public void onOpenAnimationEnd() {
                    }

                    public boolean canDismiss() {
                        return !locked[0];
                    }
                });
        } catch (Throwable t) {
            QuantaClient.e("[permissions] " + label
                + " sheet guard install failed: " + t);
        }
        QuantaClient.i("[permissions] " + label
            + " sheet locked non-closable");
        return locked;
    }


    public static void preloadConsentSticker(Context context) {
        try {
            int resId = Class.forName("org.telegram.messenger.R$raw")
                .getField("media_forbidden").getInt(null);
            int size = AndroidUtilities.dp(120);
            if (consentLottieCache != null
                    && consentLottieResId == resId
                    && consentLottieSize == size) {
                QuantaClient.i("[permissions] consent sticker preload"
                    + " cache hit");
                return;
            }
            consentLottieCache = new RLottieDrawable(resId, size, size,
                true, null);
            consentLottieResId = resId;
            consentLottieSize = size;
            QuantaClient.i("[permissions] consent sticker preload start"
                + " size=" + size);
        } catch (Throwable t) {
            QuantaClient.w("[permissions] consent sticker preload"
                + " failed: " + t);
        }
    }

    private static RLottieImageView consentStickerView(Context context) {
        preloadConsentSticker(context);
        RLottieImageView lottie = new RLottieImageView(context);
        if (consentLottieCache != null) {
            lottie.setAnimation(consentLottieCache);
            QuantaClient.i("[permissions] consent sticker cache hit");
        } else {
            int size = AndroidUtilities.dp(120);
            lottie.setAnimation(consentLottieResId, size, size);
        }
        lottie.playAnimation();
        return lottie;
    }

    public static void showBatchConsentPreview(BaseFragment fragment) {
        QuantaClient.i("[permissions] batch consent preview start");
        try {
            Activity activity = fragment == null ? null
                : fragment.getParentActivity();
            if (activity == null || activity.isFinishing()
                    || activity.isDestroyed()) {
                throw new IllegalStateException("no activity");
            }
            Context context = activity;
            BottomSheet sheet = new BottomSheet(context, false,
                fragment.getResourceProvider());
            sheet.setApplyBottomPadding(false);
            sheet.setApplyTopPadding(false);
            sheet.fixNavigationBar(
                Theme.getColor(Theme.key_windowBackgroundGray));
            final boolean[] sheetLocked =
                lockConsentSheet(sheet, "batch consent");
            FrameLayout sheetRoot = new FrameLayout(context);
            LinearLayout root = new LinearLayout(context);
            root.setOrientation(LinearLayout.VERTICAL);
            GradientDrawable background = new GradientDrawable();
            float radius = AndroidUtilities.dp(24);
            background.setCornerRadii(new float[]{radius, radius, radius,
                radius, 0, 0, 0, 0});
            background.setColor(
                Theme.getColor(Theme.key_windowBackgroundGray));
            root.setBackground(background);
            View handle = new View(context);
            GradientDrawable handleBackground = new GradientDrawable();
            handleBackground.setCornerRadius(AndroidUtilities.dp(2));
            handleBackground.setColor(
                Theme.getColor(Theme.key_dialogTextGray3));
            handle.setBackground(handleBackground);
            root.addView(handle, LayoutHelper.createLinear(36, 4,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 10, 0, 4));
            try {
                root.addView(consentStickerView(context),
                    LayoutHelper.createLinear(120, 120,
                    Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 16, 0, 4));
            } catch (Throwable t) {
                QuantaClient.w("[permissions] batch consent preview lottie "
                    + "failed: " + t);
            }
            String[][] plugins = {
                {"Plugin A", "perm_batch_hooks_native", "Hooks + Native"},
                {"Plugin B", "perm_batch_native_code", "Native code"},
                {"Plugin C", "perm_batch_hooks", "Hooks"},
                {"Plugin D", "perm_batch_hooks", "Hooks"},
                {"Plugin E", "perm_batch_native_code", "Native code"},
                {"Plugin F", "perm_batch_hooks", "Hooks"}
            };
            int red = Theme.getColor(Theme.key_text_RedRegular);
            TextView pill = new TextView(context);
            pill.setText(QuantaClient.string("perm_batch_need_review",
                "{count} need review").replace("{count}",
                String.valueOf(plugins.length)));
            pill.setTextColor(red);
            pill.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            pill.setGravity(Gravity.CENTER);
            pill.setPadding(AndroidUtilities.dp(12),
                AndroidUtilities.dp(6), AndroidUtilities.dp(16),
                AndroidUtilities.dp(6));
            pill.setBackground(Theme.createRoundRectDrawable(
                AndroidUtilities.dp(20),
                androidx.core.graphics.ColorUtils.compositeColors(
                    androidx.core.graphics.ColorUtils.setAlphaComponent(red,
                        (int) (Color.alpha(red) * 0.1f)),
                    Theme.getColor(Theme.key_windowBackgroundWhite))));
            pill.setCompoundDrawablePadding(AndroidUtilities.dp(6));
            setUnknownMiniIcon(context, pill, red, "batch need-review pill");
            root.addView(pill, LayoutHelper.createLinear(-2, -2,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 12, 0, 0));
            final Object[] hooksTooltip = new Object[1];
            pill.setClickable(true);
            pill.setOnClickListener(new View.OnClickListener() {
                public void onClick(View view) {
                    QuantaClient.i("[permissions] batch need-review pill "
                        + "tooltip tap");
                    showHooksTooltip(context, sheetRoot, view, "batch",
                        false, hooksTooltip);
                }
            });
            maybeAutoShowHooksTooltip(pill, context, sheetRoot, "batch",
                hooksTooltip);
            TextView title = new TextView(context);
            title.setGravity(Gravity.CENTER);
            title.setText(QuantaClient.string("perm_batch_title",
                "Allow these plugins to use hooks and native code?"));
            title.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
            title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
            title.setTypeface(AndroidUtilities.bold());
            root.addView(title, LayoutHelper.createLinear(-1, -2,
                Gravity.TOP, 24, 16, 24, 0));
            TextView subtitle = new TextView(context);
            subtitle.setGravity(Gravity.CENTER);
            subtitle.setText(QuantaClient.string("perm_batch_subtitle",
                "Quanta noticed several plugins were installed together "
                    + "and flagged them for review. Only allow plugins "
                    + "you fully trust."));
            subtitle.setTextColor(
                Theme.getColor(Theme.key_dialogTextGray3));
            subtitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            root.addView(subtitle, LayoutHelper.createLinear(-1, -2,
                Gravity.TOP, 24, 8, 24, 12));
            LinearLayout summary = new LinearLayout(context);
            summary.setOrientation(LinearLayout.HORIZONTAL);
            summary.setGravity(Gravity.CENTER_VERTICAL);
            TextView imported = new TextView(context);
            imported.setText(QuantaClient.string(
                "perm_batch_imported_ready",
                "{imported} imported \u00b7 {ready} ready")
                .replace("{imported}", "12").replace("{ready}", "6"));
            imported.setTextColor(
                Theme.getColor(Theme.key_dialogTextGray3));
            imported.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            summary.addView(imported, LayoutHelper.createLinear(0, -2,
                1f, Gravity.CENTER_VERTICAL, 0, 0, 0, 0));
            TextView selectAll = new TextView(context);
            selectAll.setText(QuantaClient.string("perm_batch_select_all",
                "Select all"));
            selectAll.setTextColor(Theme.getColor(
                Theme.key_featuredStickers_addButton));
            selectAll.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            selectAll.setTypeface(AndroidUtilities.bold());
            selectAll.setClickable(true);
            summary.addView(selectAll, LayoutHelper.createLinear(-2, -2,
                Gravity.CENTER_VERTICAL, 0, 0, 0, 0));
            root.addView(summary, LayoutHelper.createLinear(-1, -2,
                Gravity.TOP, 16, 0, 16, 8));
            final boolean[] checked = new boolean[plugins.length];
            final int[] selected = new int[1];
            final TextView allow = installConsentButton(context, "", true);
            final Runnable refresh = new Runnable() {
                public void run() {
                    int count = 0;
                    for (boolean value : checked) {
                        if (value) count++;
                    }
                    selected[0] = count;
                    allow.setText(QuantaClient.string(
                        "perm_batch_allow_selected",
                        "Allow selected ({count})").replace("{count}",
                        String.valueOf(count)));
                    allow.setAlpha(count == 0 ? 0.55f : 1f);
                }
            };
            final org.telegram.ui.Components.UniversalRecyclerView list =
                new org.telegram.ui.Components.UniversalRecyclerView(
                    fragment,
                    new org.telegram.messenger.Utilities.Callback2<
                        ArrayList<org.telegram.ui.Components.UItem>,
                        org.telegram.ui.Components.UniversalAdapter>() {
                        public void run(
                                ArrayList<org.telegram.ui.Components.UItem>
                                    items,
                                org.telegram.ui.Components.UniversalAdapter
                                    adapter) {
                            adapter.whiteSectionStart();
                            int iconId = 0;
                            try {
                                iconId = Class.forName(
                                    "org.telegram.messenger.R$drawable")
                                    .getField("msg_plugins").getInt(null);
                            } catch (Throwable t) {
                                QuantaClient.w("[permissions] batch consent "
                                    + "preview plugin icon failed: " + t);
                            }
                            for (int i = 0; i < plugins.length; i++) {
                                org.telegram.ui.Components.UItem item =
                                    org.telegram.ui.Components.UItem.asCheck(
                                        i + 1, plugins[i][0],
                                        QuantaClient.string(plugins[i][1],
                                            plugins[i][2]), false)
                                        .setChecked(checked[i]);
                                item.iconResId = iconId;
                                items.add(item);
                            }
                            adapter.whiteSectionEnd();
                        }
                    },
                    new org.telegram.messenger.Utilities.Callback5<
                        org.telegram.ui.Components.UItem, View, Integer,
                        Float, Float>() {
                        public void run(
                                org.telegram.ui.Components.UItem item,
                                View view, Integer position, Float x,
                                Float y) {
                            int index = item.id - 1;
                            if (index < 0 || index >= checked.length) {
                                return;
                            }
                            checked[index] = !checked[index];
                            item.checked = checked[index];
                            if (view instanceof
                                    org.telegram.ui.Cells.TextCheckCell) {
                                ((org.telegram.ui.Cells.TextCheckCell) view)
                                    .setChecked(checked[index]);
                            }
                            QuantaClient.i("[permissions] batch consent "
                                + "preview toggle " + plugins[index][0]
                                + " checked=" + checked[index]);
                            refresh.run();
                        }
                    },
                    new org.telegram.messenger.Utilities.Callback5Return<
                        org.telegram.ui.Components.UItem, View, Integer,
                        Float, Float, Boolean>() {
                        public Boolean run(
                                org.telegram.ui.Components.UItem item,
                                View view, Integer position, Float x,
                                Float y) {
                            return false;
                        }
                    });
            list.setSections();
            list.setClipToPadding(false);
            list.setOverScrollMode(View.OVER_SCROLL_NEVER);
            int screenDp = (int) (AndroidUtilities.displaySize.y
                / AndroidUtilities.density);
            int listHeight = Math.max(192,
                Math.min(340, screenDp - 574));
            QuantaClient.i("[permissions] batch consent preview layout "
                + "screenDp=" + screenDp + " listHeight=" + listHeight);
            root.addView(list, LayoutHelper.createLinear(-1, listHeight,
                Gravity.TOP, 0, 0, 0, 0));
            LinearLayout buttons = new LinearLayout(context);
            buttons.setOrientation(LinearLayout.VERTICAL);
            buttons.setPadding(AndroidUtilities.dp(16),
                AndroidUtilities.dp(20), AndroidUtilities.dp(16),
                AndroidUtilities.dp(28));
            TextView deny = installConsentButton(context,
                QuantaClient.string("perm_batch_deny_all",
                    "Don't allow all"), false);
            deny.setOnClickListener(new View.OnClickListener() {
                public void onClick(View view) {
                    QuantaClient.i("[permissions] batch consent preview "
                        + "action ignored deny-all");
                    sheetLocked[0] = false;
                    sheet.dismiss();
                }
            });
            buttons.addView(deny, LayoutHelper.createLinear(-1, 50,
                Gravity.CENTER_HORIZONTAL, 0, 0, 0, 0));
            allow.setOnClickListener(new View.OnClickListener() {
                public void onClick(View view) {
                    QuantaClient.i("[permissions] batch consent preview "
                        + "action ignored allow-selected selected="
                        + selected[0]);
                    sheetLocked[0] = false;
                    sheet.dismiss();
                }
            });
            buttons.addView(allow, LayoutHelper.createLinear(-1, 50,
                Gravity.CENTER_HORIZONTAL, 0, 12, 0, 0));
            root.addView(buttons, LayoutHelper.createLinear(-1, -2,
                Gravity.TOP, 0, 0, 0, 0));
            selectAll.setOnClickListener(new View.OnClickListener() {
                public void onClick(View view) {
                    QuantaClient.i("[permissions] batch consent preview "
                        + "select all");
                    for (int i = 0; i < checked.length; i++) {
                        checked[i] = true;
                    }
                    list.adapter.update(false);
                    refresh.run();
                }
            });
            refresh.run();
            sheet.setOnDismissListener(
                new android.content.DialogInterface.OnDismissListener() {
                    public void onDismiss(
                            android.content.DialogInterface dialog) {
                        hideHooksTooltip(hooksTooltip, "batch");
                        QuantaClient.i("[permissions] batch consent preview "
                            + "dismissed");
                    }
                });
            androidx.core.widget.NestedScrollView springScroll =
                new androidx.core.widget.NestedScrollView(context);
            springScroll.addView(root);
            sheetRoot.addView(springScroll, LayoutHelper.createFrame(-1, -2,
                Gravity.TOP));
            sheet.setCustomView(sheetRoot);
            sheet.show();
            sheet.setAllowNestedScroll(true);
            QuantaClient.i("[permissions] batch consent preview shown");
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaPermissionsPage",
                "batch consent preview failed", t);
            QuantaClient.e("[permissions] batch consent preview failed: "
                + t);
        }
    }

    private static void showNextInstallConsent() {
        final String pid;
        final int bits;
        final int attempt;
        synchronized (installConsentQueue) {
            if (installConsentShowing || installConsentQueue.isEmpty()) {
                return;
            }
            Object[] next = installConsentQueue.poll();
            pid = (String) next[0];
            bits = (Integer) next[1];
            attempt = next.length > 2 ? (Integer) next[2] : 0;
            installConsentShowing = true;
            installConsentShowingPid = pid;
        }
        try {
            BaseFragment fragment = null;
            try {
                Class<?> launch = Class.forName(
                    "org.telegram.ui.LaunchActivity");
                Method method = null;
                for (Method candidate : launch.getDeclaredMethods()) {
                    if ("getSafeLastFragment".equals(candidate.getName())) {
                        method = candidate;
                        break;
                    }
                    if ("getLastFragment".equals(candidate.getName())) {
                        method = candidate;
                    }
                }
                if (method != null) {
                    method.setAccessible(true);
                    Object value = method.invoke(null);
                    fragment = value instanceof BaseFragment
                        ? (BaseFragment) value : null;
                }
            } catch (Throwable t) {
                QuantaClient.w("[permissions] install consent fragment failed "
                    + pid + ": " + t);
            }
            Activity activity = fragment == null ? null
                : fragment.getParentActivity();
            if (activity == null || activity.isFinishing()
                    || activity.isDestroyed()) {
                throw new IllegalStateException("no activity");
            }
            Context context = activity;
            BottomSheet sheet = new BottomSheet(context, false,
                fragment.getResourceProvider());
            sheet.setApplyBottomPadding(false);
            sheet.setApplyTopPadding(false);
            sheet.fixNavigationBar(
                Theme.getColor(Theme.key_windowBackgroundGray));
            final boolean[] sheetLocked =
                lockConsentSheet(sheet, "install consent " + pid);
            final boolean[] decided = new boolean[1];
            FrameLayout sheetRoot = new FrameLayout(context);
            LinearLayout root = new LinearLayout(context);
            root.setOrientation(LinearLayout.VERTICAL);
            GradientDrawable background = new GradientDrawable();
            float radius = AndroidUtilities.dp(24);
            background.setCornerRadii(new float[]{radius, radius, radius,
                radius, 0, 0, 0, 0});
            background.setColor(
                Theme.getColor(Theme.key_windowBackgroundGray));
            root.setBackground(background);
            View handle = new View(context);
            GradientDrawable handleBackground = new GradientDrawable();
            handleBackground.setCornerRadius(AndroidUtilities.dp(2));
            handleBackground.setColor(
                Theme.getColor(Theme.key_dialogTextGray3));
            handle.setBackground(handleBackground);
            root.addView(handle, LayoutHelper.createLinear(36, 4,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 10, 0, 4));
            try {
                root.addView(consentStickerView(context),
                    LayoutHelper.createLinear(120, 120,
                    Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 16, 0, 4));
            } catch (Throwable t) {
                QuantaClient.w("[permissions] install consent lottie failed "
                    + pid + ": " + t);
            }
            int viewAccessColor = Theme.getColor(
                Theme.key_text_RedRegular);
            TextView viewAccess = new TextView(context);
            viewAccess.setText(QuantaClient.string("perm_request_view_access",
                "View access"));
            viewAccess.setTextColor(viewAccessColor);
            viewAccess.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            viewAccess.setTypeface(AndroidUtilities.regular());
            viewAccess.setGravity(Gravity.CENTER);
            viewAccess.setSingleLine(true);
            viewAccess.setPadding(AndroidUtilities.dp(12),
                AndroidUtilities.dp(6), AndroidUtilities.dp(16),
                AndroidUtilities.dp(6));
            viewAccess.setCompoundDrawablePadding(AndroidUtilities.dp(6));
            setUnknownMiniIcon(context, viewAccess, viewAccessColor,
                "view access pill " + pid);
            viewAccess.setBackground(Theme.createRoundRectDrawable(
                AndroidUtilities.dp(20),
                androidx.core.graphics.ColorUtils.compositeColors(
                    androidx.core.graphics.ColorUtils.setAlphaComponent(
                        viewAccessColor,
                        (int) (Color.alpha(viewAccessColor) * 0.1f)),
                    Theme.getColor(Theme.key_windowBackgroundWhite))));
            viewAccess.setClickable(true);
            final BaseFragment consentFragment = fragment;
            viewAccess.setOnClickListener(new View.OnClickListener() {
                public void onClick(View view) {
                    QuantaClient.i("[permissions] install consent view access "
                        + "tapped " + pid);
                    try {
                        Object plugin = pluginsMap(controller()).get(pid);
                        String iconPath = resolvePluginIcon(pid, plugin);
                        QuantaClient.i("[permissions] install consent view "
                            + "access icon resolved " + pid + " path="
                            + iconPath);
                        Class<?> pageClass = com.quanta.core.QuantaDexLoader
                            .loadClass("settings.dex",
                                "com.quanta.settings.QuantaNativeSettings$PluginPermPage",
                                context.getClass().getClassLoader());
                        Object page = pageClass.getConstructor(String.class,
                            String.class).newInstance(pid, pluginName(pid));
                        decided[0] = true;
                        sheetLocked[0] = false;
                    sheet.dismiss();
                        consentFragment.presentFragment((BaseFragment) page);
                        QuantaClient.i("[permissions] install consent view "
                            + "access open ok " + pid);
                    } catch (Throwable t) {
                        com.quanta.core.QuantaLog.e("QuantaPermissionsPage",
                            "install consent view access failed", t);
                        QuantaClient.e("[permissions] install consent view "
                            + "access open failed " + pid + ": " + t);
                    }
                }
            });
            root.addView(viewAccess, LayoutHelper.createLinear(-2, -2,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 12, 0, 0));
            boolean hooks = (bits & QuantaPermissionsV2.BIT_HOOKS) != 0;
            boolean nativeCode = (bits & QuantaPermissionsV2.BIT_NATIVE) != 0;
            String titleKey = hooks && nativeCode
                ? "perm_request_title_both" : hooks
                ? "perm_request_title_hooks" : "perm_request_title_native";
            String titleFallback = hooks && nativeCode
                ? "Allow {name} to use hooks and native code?" : hooks
                ? "Allow {name} to use hooks?"
                : "Allow {name} to run native code?";
            TextView title = new TextView(context);
            title.setGravity(Gravity.CENTER);
            title.setText(QuantaClient.string(titleKey, titleFallback)
                .replace("{name}", pluginName(pid)));
            title.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
            title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
            title.setTypeface(AndroidUtilities.bold());
            root.addView(title, LayoutHelper.createLinear(-1, -2,
                Gravity.TOP, 24, 16, 24, 0));
            TextView subtitle = new TextView(context);
            subtitle.setGravity(Gravity.CENTER);
            subtitle.setText(QuantaClient.string("perm_request_subtitle",
                "This gives it Special access. Only allow plugins you "
                    + "fully trust."));
            subtitle.setTextColor(
                Theme.getColor(Theme.key_dialogTextGray3));
            subtitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            root.addView(subtitle, LayoutHelper.createLinear(-1, -2,
                Gravity.TOP, 24, 8, 24, 20));
            final Object[] hooksTooltip = new Object[1];
            if (hooks) {
                viewAccess.setOnTouchListener(new View.OnTouchListener() {
                    public boolean onTouch(View view, MotionEvent event) {
                        if (event.getAction() == MotionEvent.ACTION_UP
                                && event.getX() < AndroidUtilities.dp(32)) {
                            QuantaClient.i("[permissions] view access pill "
                                + "icon tooltip tap " + pid);
                            showHooksTooltip(context, sheetRoot, view, pid,
                                false, hooksTooltip);
                            return true;
                        }
                        return false;
                    }
                });
                viewAccess.setOnLongClickListener(
                    new View.OnLongClickListener() {
                        public boolean onLongClick(View view) {
                            QuantaClient.i("[permissions] view access pill "
                                + "tooltip long-press " + pid);
                            showHooksTooltip(context, sheetRoot, view, pid,
                                false, hooksTooltip);
                            return true;
                        }
                    });
                maybeAutoShowHooksTooltip(viewAccess, context, sheetRoot,
                    pid, hooksTooltip);
            }
            LinearLayout buttons = new LinearLayout(context);
            buttons.setOrientation(LinearLayout.VERTICAL);
            buttons.setPadding(AndroidUtilities.dp(16), 0,
                AndroidUtilities.dp(16), AndroidUtilities.dp(28));
            TextView deny = installConsentButton(context,
                QuantaClient.string("perm_request_deny", "Don't allow"),
                false);
            deny.setOnClickListener(new View.OnClickListener() {
                public void onClick(View view) {
                    decided[0] = true;
                    QuantaClient.i("[permissions] install consent choice "
                        + pid + " deny bits="
                        + QuantaPermissionsV2.maskCsv(bits));
                    telemetry("permission_consent", "denied", "",
                        QuantaPermissionsV2.maskCsv(bits).replace(',', '_'));
                    applyInstallConsent(pid, bits, false);
                    sheetLocked[0] = false;
                    sheet.dismiss();
                }
            });
            buttons.addView(deny, LayoutHelper.createLinear(-1, 50,
                Gravity.CENTER_HORIZONTAL, 0, 0, 0, 0));
            TextView allow = installConsentButton(context,
                QuantaClient.string("perm_request_allow", "Allow"), true);
            allow.setOnClickListener(new View.OnClickListener() {
                public void onClick(View view) {
                    decided[0] = true;
                    QuantaClient.i("[permissions] install consent choice "
                        + pid + " allow bits="
                        + QuantaPermissionsV2.maskCsv(bits));
                    telemetry("permission_consent", "allowed", "",
                        QuantaPermissionsV2.maskCsv(bits).replace(',', '_'));
                    applyInstallConsent(pid, bits, true);
                    sheetLocked[0] = false;
                    sheet.dismiss();
                }
            });
            buttons.addView(allow, LayoutHelper.createLinear(-1, 50,
                Gravity.CENTER_HORIZONTAL, 0, 12, 0, 0));
            root.addView(buttons, LayoutHelper.createLinear(-1, -2,
                Gravity.TOP, 0, 0, 0, 0));
            sheet.setOnDismissListener(
                new android.content.DialogInterface.OnDismissListener() {
                    public void onDismiss(
                            android.content.DialogInterface dialog) {
                        hideHooksTooltip(hooksTooltip, pid);
                        if (!decided[0]) {
                            QuantaClient.i("[permissions] install consent "
                                + "choice " + pid + " dismiss-deny bits="
                                + QuantaPermissionsV2.maskCsv(bits));
                            telemetry("permission_consent", "dismissed", "",
                                QuantaPermissionsV2.maskCsv(bits).replace(',', '_'));
                            applyInstallConsent(pid, bits, false);
                        }
                        synchronized (installConsentQueue) {
                            installConsentShowing = false;
                            installConsentShowingPid = null;
                        }
                        showNextInstallConsent();
                    }
                });
            androidx.core.widget.NestedScrollView springScroll =
                new androidx.core.widget.NestedScrollView(context);
            springScroll.addView(root);
            sheetRoot.addView(springScroll, LayoutHelper.createFrame(-1, -2,
                Gravity.TOP));
            sheet.setCustomView(sheetRoot);
            sheet.show();
            sheet.setAllowNestedScroll(true);
            telemetry("permission_consent", "shown", "",
                QuantaPermissionsV2.maskCsv(bits).replace(',', '_'));
            QuantaClient.i("[permissions] install consent shown " + pid
                + " bits=" + QuantaPermissionsV2.maskCsv(bits));
        } catch (Throwable t) {
            synchronized (installConsentQueue) {
                installConsentShowing = false;
                installConsentShowingPid = null;
                if (attempt < 5) {
                    installConsentQueue.addFirst(
                        new Object[]{pid, bits, attempt + 1});
                }
            }
            com.quanta.core.QuantaLog.e("QuantaPermissionsPage",
                "install consent show failed", t);
            QuantaClient.e("[permissions] install consent show failed " + pid
                + " bits=" + QuantaPermissionsV2.maskCsv(bits)
                + " attempt=" + attempt + "/5"
                + (attempt < 5 ? " retry=2s" : " dropped") + ": " + t);
            if (attempt < 5) {
                QuantaClient.postDelayed(new Runnable() {
                        public void run() {
                            showNextInstallConsent();
                        }
                    }, 2000);
            } else {
                showNextInstallConsent();
            }
        }
    }


    private static void setUnknownMiniIcon(Context context, TextView pill,
            int color, String where) {
        try {
            int iconId = Class.forName("org.telegram.messenger.R$drawable")
                .getField("unknown_mini").getInt(null);
            Drawable icon = context.getResources().getDrawable(iconId)
                .mutate();
            icon.setColorFilter(new PorterDuffColorFilter(color,
                PorterDuff.Mode.SRC_IN));
            int iconSize = AndroidUtilities.dp(14);
            icon.setBounds(0, 0, iconSize, iconSize);
            pill.setCompoundDrawables(icon, null, null, null);
        } catch (Throwable t) {
            QuantaClient.w("[permissions] " + where
                + " unknown_mini failed, fallback msg_permissions: " + t);
            try {
                int iconId = Class.forName(
                    "org.telegram.messenger.R$drawable")
                    .getField("msg_permissions").getInt(null);
                Drawable icon = context.getResources().getDrawable(iconId)
                    .mutate();
                icon.setColorFilter(new PorterDuffColorFilter(color,
                    PorterDuff.Mode.SRC_IN));
                int iconSize = AndroidUtilities.dp(14);
                icon.setBounds(0, 0, iconSize, iconSize);
                pill.setCompoundDrawables(icon, null, null, null);
            } catch (Throwable fallback) {
                QuantaClient.w("[permissions] " + where
                    + " icon fallback failed: " + fallback);
            }
        }
    }

    private static void maybeAutoShowHooksTooltip(final View pill,
            final Context context, final FrameLayout parent,
            final String pid, final Object[] holder) {
        boolean seen = false;
        try {
            android.content.SharedPreferences prefs = installPrefs();
            seen = prefs != null && prefs.getBoolean(
                "perm_hooks_hint_seen", false);
        } catch (Throwable t) {
            QuantaClient.w("[permissions] hooks hint seen read failed "
                + pid + ": " + t);
        }
        if (!seen) {
            QuantaClient.postViewDelayed(pill, new Runnable() {
                public void run() {
                    showHooksTooltip(context, parent, pill, pid, true,
                        holder);
                }
            }, 600);
        }
    }

    private static int themeColorByName(String name) throws Exception {
        int key = Theme.class.getField(name).getInt(null);
        return Theme.getColor(key);
    }

    private static void showHooksTooltip(Context context,
            final FrameLayout parent, final View anchor, final String pid,
            final boolean auto, Object[] holder) {
        try {
            hideHooksTooltip(holder, pid);
            Class<?> hintClass = Class.forName(
                "org.telegram.ui.Stories.recorder.HintView2");
            final Object hint = hintClass.getConstructor(Context.class,
                int.class).newInstance(context, 3);
            hintClass.getMethod("setMultilineText", boolean.class)
                .invoke(hint, true);
            hintClass.getMethod("setBgColor", int.class).invoke(hint,
                themeColorByName("key_undo_background"));
            hintClass.getMethod("setTextColor", int.class).invoke(hint,
                themeColorByName("key_undo_infoColor"));
            CharSequence text = AndroidUtilities.replaceTags(
                QuantaClient.string("perm_request_hooks_tooltip",
                    "Hooks let this plugin change how the app works. "
                        + "Only allow plugins you fully trust."));
            hintClass.getMethod("setText", CharSequence.class)
                .invoke(hint, text);
            hintClass.getMethod("setTextAlign", Layout.Alignment.class)
                .invoke(hint, Layout.Alignment.ALIGN_CENTER);
            hintClass.getMethod("allowBlur", boolean.class)
                .invoke(hint, true);
            hintClass.getMethod("setRounding", float.class)
                .invoke(hint, 12f);
            Object hintText = hintClass.getMethod("getText").invoke(hint);
            Object paint = hintClass.getMethod("getTextPaint").invoke(hint);
            int maxWidth = (Integer) hintClass.getMethod("cutInFancyHalf",
                CharSequence.class, android.text.TextPaint.class)
                .invoke(null, hintText, paint);
            hintClass.getMethod("setMaxWidthPx", int.class)
                .invoke(hint, maxWidth);
            try {
                hintClass.getMethod("setOnHiddenListener", Runnable.class)
                    .invoke(hint, new Runnable() {
                        public void run() {
                            QuantaClient.i("[permissions] hooks hint "
                                + "dismiss " + pid + " auto=" + auto);
                        }
                    });
            } catch (Throwable t) {
                QuantaClient.w("[permissions] hooks hint hidden listener "
                    + "failed " + pid + ": " + t);
            }
            parent.addView((View) hint, LayoutHelper.createFrame(-1, 100,
                Gravity.TOP | Gravity.FILL_HORIZONTAL, 32, 0, 32, 0));
            holder[0] = hint;
            QuantaClient.postView(parent, new Runnable() {
                public void run() {
                    try {
                        int[] badgeLoc = new int[2];
                        anchor.getLocationInWindow(badgeLoc);
                        int[] parentLoc = new int[2];
                        parent.getLocationInWindow(parentLoc);
                        badgeLoc[0] -= parentLoc[0];
                        badgeLoc[1] -= parentLoc[1];
                        int yPos = badgeLoc[1] - AndroidUtilities.dp(100)
                            - AndroidUtilities.dp(6);
                        float jointX = badgeLoc[0]
                            + anchor.getMeasuredWidth() / 2f;
                        ((View) hint).setTranslationY(yPos);
                        hint.getClass().getMethod("setJointPx", float.class,
                            float.class).invoke(hint, 0f,
                            -AndroidUtilities.dp(32) + jointX);
                        hint.getClass().getMethod("setDuration", long.class)
                            .invoke(hint, 5500L);
                        hint.getClass().getMethod("show").invoke(hint);
                        if (auto) {
                            android.content.SharedPreferences prefs =
                                installPrefs();
                            if (prefs != null) {
                                prefs.edit().putBoolean(
                                    "perm_hooks_hint_seen", true).apply();
                            }
                        }
                        QuantaClient.i("[permissions] hooks hint shown "
                            + pid + " auto=" + auto
                            + " component=HintView2 direction=3");
                    } catch (Throwable t) {
                        QuantaClient.e("[permissions] hooks hint show failed "
                            + pid + " auto=" + auto + ": " + t);
                    }
                }
            });
        } catch (Throwable t) {
            QuantaClient.e("[permissions] hooks hint show failed " + pid
                + " auto=" + auto + ": " + t);
        }
    }

    private static void hideHooksTooltip(Object[] holder, String pid) {
        try {
            if (holder[0] != null) {
                holder[0].getClass().getMethod("hide").invoke(holder[0]);
                holder[0] = null;
                QuantaClient.i("[permissions] hooks hint hide " + pid);
            }
        } catch (Throwable t) {
            QuantaClient.w("[permissions] hooks hint hide failed " + pid
                + ": " + t);
        }
    }

    private static void applyInstallConsent(String pid, int bits,
            boolean allow) {
        String csv = QuantaPermissionsV2.maskCsv(bits);
        try {
            if (mutationBlocked(pid, "install consent")) {
                QuantaPermissionsLog.recordEvent(pid, "consent",
                    (allow ? "approve:" : "deny:") + csv + ":failed");
                QuantaClient.e("[permissions] install consent apply failed "
                    + pid + " unverifiable");
                return;
            }
            int mask = QuantaPermissionsV2.csvMask(
                QuantaPermissions.getStoredCsv(pid));
            int pending = QuantaPermissionsV2.analysis(pid)[1] & ~bits;
            mask = allow ? mask | bits : mask & ~bits;
            int level = allow ? QuantaPermissions.TRUSTED
                : levelForGrants(parseCsv(
                    QuantaPermissionsV2.maskCsv(mask)));
            if (!QuantaPermissions.applyState(pid, level, mask, pending,
                    allow ? 0 : bits)) {
                QuantaPermissionsLog.recordEvent(pid, "consent",
                    (allow ? "approve:" : "deny:") + csv + ":failed");
                QuantaClient.e("[permissions] install consent apply failed "
                    + pid + " allow=" + allow + " bits=" + csv);
                return;
            }
            QuantaPermissionsLog.recordEvent(pid, "consent",
                (allow ? "approve:" : "deny:") + csv);
            if (allow) {
                reloadPluginForPermissions(pid);
            } else {
                enforcePermissionRevocation(pid);
            }
            refreshPermissionsPage();
            QuantaClient.i("[permissions] install consent applied " + pid
                + " allow=" + allow + " bits=" + csv
                + " level=" + level);
        } catch (Throwable t) {
            QuantaPermissionsLog.recordEvent(pid, "consent",
                (allow ? "approve:" : "deny:") + csv + ":failed");
            com.quanta.core.QuantaLog.e("QuantaPermissionsPage",
                "install consent apply failed", t);
            QuantaClient.e("[permissions] install consent apply failed " + pid
                + " allow=" + allow + " bits=" + csv + ": " + t);
        }
    }

    public static void maybeGrandfatherPermissions() {
        try {
            if (storeBool("permGrandfatheredV1", false)) {
                return;
            }
            Object controller = controller();
            int done = 0;
            int failed = 0;
            for (Object id : new ArrayList<Object>(pluginsMap(controller).keySet())) {
                String pid = String.valueOf(id);
                if ("quanta".equals(pid)) {
                    continue;
                }
                try {
                    if (QuantaPermissions.getStoredCsv(pid) != null
                            || QuantaPermissions.getFingerprint(pid) != null) {
                        continue;
                    }
                    boolean denied = false;
                    for (String perm : REQUESTABLE) {
                        if (QuantaPermissions.isDenied(pid, perm)) {
                            denied = true;
                            break;
                        }
                    }
                    if (denied) {
                        continue;
                    }
                    String path = pluginPath(pid);
                    if (path == null) {
                        failed++;
                        QuantaClient.w("[permissions] grandfather scan "
                            + "skipped " + pid
                            + " path=null exists=false status=no-path "
                            + "retry=next-start");
                        continue;
                    }
                    QuantaPermissions.setLevel(pid,
                        QuantaPermissions.ISOLATED);
                    QuantaPermissions.setGranted(pid, "");
                    queueAnalysisV2(pid, path, 3, 0);
                    done++;
                } catch (Throwable t) {
                    failed++;
                    com.quanta.core.QuantaLog.e("QuantaPermissionsPage",
                        "grandfather failed", t);
                    QuantaClient.e("[PluginEngine] grandfather failed for " + pid
                        + ": " + t);
                }
            }
            if (failed == 0) {
                QuantaClient.storeSet("permGrandfatheredV1", true);
            }
            QuantaClient.i("[PluginEngine] grandfathered permissions for " + done
                + " existing plugins failed=" + failed
                + (failed == 0 ? "" : " retry=next-start"));
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaPermissionsPage",
                "grandfather failed", t);
            QuantaClient.e("[PluginEngine] permission grandfathering failed: " + t);
        }
    }

    public static void maybeRegrantIsolated() {
        try {
            if (storeBool("permRegrantV1", false)) {
                return;
            }
            if (storeBool(DISABLE_BY_DEFAULT_KEY, false)) {
                return;
            }
            Object controller = controller();
            int done = 0;
            int failed = 0;
            List<String> regranted = new ArrayList<String>();
            for (Object id : new ArrayList<Object>(pluginsMap(controller).keySet())) {
                String pid = String.valueOf(id);
                if ("quanta".equals(pid)) {
                    continue;
                }
                try {
                    if (QuantaPermissions.getLevel(pid)
                            != QuantaPermissions.ISOLATED) {
                        continue;
                    }
                    String stored = QuantaPermissions.getStoredCsv(pid);
                    if (stored != null && !stored.isEmpty()) {
                        continue;
                    }
                    boolean denied = false;
                    for (String perm : REQUESTABLE) {
                        if (QuantaPermissions.isDenied(pid, perm)) {
                            denied = true;
                            break;
                        }
                    }
                    if (denied) {
                        continue;
                    }
                    String path = pluginPath(pid);
                    if (path == null) {
                        failed++;
                        QuantaClient.w("[permissions] regrant scan skipped "
                            + pid + " path=null exists=false "
                            + "status=no-path retry=next-start");
                        continue;
                    }
                    queueAnalysisV2(pid, path, 3, 0);
                    done++;
                    regranted.add(pid);
                } catch (Throwable t) {
                    failed++;
                    com.quanta.core.QuantaLog.e("QuantaPermissionsPage",
                        "regrant failed", t);
                    QuantaClient.e("[PluginEngine] re-grant failed for " + pid
                        + ": " + t);
                }
            }
            if (failed == 0) {
                QuantaClient.storeSet("permRegrantV1", true);
            }
            QuantaClient.i("[PluginEngine] re-granted permissions for " + done
                + " plugins failed=" + failed
                + (failed == 0 ? "" : " retry=next-start") + ": "
                + toCsv(regranted).replace(",", ", "));
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaPermissionsPage", "regrant failed", t);
            QuantaClient.e("[PluginEngine] permission re-grant failed: " + t);
        }
    }

    public static String pluginPath(String pid) {
        try {
            Object controller = controller();
            Object dirRaw;
            try {
                dirRaw = callAny(controller, "getPluginsDir");
            } catch (Throwable ignored) {
                dirRaw = fieldAny(controller, "pluginsDir");
            }
            String base = dirRaw instanceof File
                ? ((File) dirRaw).getAbsolutePath()
                : dirRaw == null ? null : String.valueOf(dirRaw);
            if (base == null || base.isEmpty()) {
                return null;
            }
            File refDir = new File(new File(base, "ElyxPlugins"), pid);
            if (refDir.isDirectory()) {
                pluginPathDiagLogged.remove(pid);
                return refDir.getPath();
            }
            File pyFile = new File(base, pid + ".py");
            if (pyFile.isFile()) {
                pluginPathDiagLogged.remove(pid);
                return pyFile.getPath();
            }
            String memo = pluginPathMemo.get(pid);
            if (memo != null && new File(memo).exists()) {
                return memo;
            }
            pluginPathMemo.remove(pid);
            for (String ext : new String[]{".elyx", ".eaf", ".plugins",
                    ".elyx.zip", ".eaf.zip"}) {
                File archive = new File(new File(base, "archives"),
                    pid + ext);
                if (archive.isFile()) {
                    pluginPathDiagLogged.remove(pid);
                    return archive.getPath();
                }
                archive = new File(new File(new File(base, "ElyxPlugins"),
                    "archives"), pid + ext);
                if (archive.isFile()) {
                    pluginPathDiagLogged.remove(pid);
                    return archive.getPath();
                }
            }
            String metaPath = pluginPathFromMetainfo(pid, base);
            if (metaPath != null) {
                pluginPathDiagLogged.remove(pid);
                pluginPathMemo.put(pid, metaPath);
                return metaPath;
            }
            if (!pluginPathDiagLogged.contains(pid)) {
                pluginPathDiagLogged.add(pid);
                QuantaClient.d("[PluginEngine] pluginPath " + pid + ": base=" + base
                    + " refDir=" + refDir.getPath() + " isdir=" + refDir.isDirectory()
                    + " pyFile=" + pyFile.getPath() + " isfile=" + pyFile.isFile()
                    + " metainfo=" + metaPath);
            }
            return null;
        } catch (Throwable t) {
            if (!pluginPathDiagLogged.contains(pid)) {
                pluginPathDiagLogged.add(pid);
                QuantaClient.d("[PluginEngine] pluginPath " + pid + " failed: " + t);
            }
            return null;
        }
    }

    private static String pluginPathFromMetainfo(String pid, String base) {
        try {
            File elyxDir = new File(base, "ElyxPlugins");
            File[] names = elyxDir.listFiles();
            if (names == null) {
                return null;
            }
            for (File candidate : names) {
                if (!candidate.isDirectory()) {
                    continue;
                }
                java.util.List<File> metas = new ArrayList<File>();
                for (String name : new String[]{"metainfo.yml",
                        "metainfo.yaml", "metainfo.json"}) {
                    metas.add(new File(candidate, name));
                }
                for (String name : new String[]{"refmap.yml",
                        "refmap.yaml", "refmap.json"}) {
                    File refmap = new File(candidate, name);
                    if (!refmap.isFile()) {
                        continue;
                    }
                    BufferedReader refReader =
                        new BufferedReader(new FileReader(refmap));
                    try {
                        String refLine;
                        while ((refLine = refReader.readLine()) != null) {
                            String stripped = refLine.trim();
                            if (stripped.startsWith("metainfo:")
                                    || stripped.startsWith("\"metainfo\"")) {
                                int colon = stripped.indexOf(':');
                                String rel = stripped.substring(colon + 1)
                                    .trim().replaceAll(
                                        "^[\"']|[\"',]$", "");
                                File nested = new File(candidate, rel);
                                String root = candidate.getCanonicalPath()
                                    + File.separator;
                                if (nested.getCanonicalPath()
                                        .startsWith(root)) {
                                    metas.add(nested);
                                }
                                break;
                            }
                        }
                    } finally {
                        refReader.close();
                    }
                    break;
                }
                for (File meta : metas) {
                    if (!meta.isFile()) {
                        continue;
                    }
                    BufferedReader reader =
                        new BufferedReader(new FileReader(meta));
                    try {
                        String line;
                        while ((line = reader.readLine()) != null) {
                            String stripped = line.trim();
                            String value = null;
                            if (stripped.startsWith("id:")) {
                                value = stripped.substring(3).trim()
                                    .replaceAll("^[\"']|[\"']$", "");
                            } else if (stripped.startsWith("\"id\"")) {
                                int colon = stripped.indexOf(':');
                                if (colon > 0) {
                                    value = stripped.substring(colon + 1)
                                        .trim()
                                        .replaceAll("^[\"']|[\"',]$", "");
                                }
                            }
                            if (value != null) {
                                if (value.equals(pid)) {
                                    return candidate.getPath();
                                }
                                break;
                            }
                        }
                    } finally {
                        reader.close();
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    public static String pluginCodeSignature(String pid) {
        try {
            String path = pluginPath(pid);
            if (path == null) {
                if (!fingerprintDiagLogged.contains(pid)) {
                    fingerprintDiagLogged.add(pid);
                    QuantaClient.d("[PermissionGate] no plugin file for " + pid
                        + "; fingerprint unavailable");
                }
                return null;
            }
            fingerprintDiagLogged.remove(pid);
            return QuantaPermissionsScan.scanSignature(path);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaPermissionsPage",
                "pluginCodeSignature failed", t);
            return null;
        }
    }

    public static void resetIfCodeChanged(String pid, String sig) {
        if (installScanPids.contains(pid)) {
            return;
        }
        Long suppressUntil = resetSuppressUntil.get(pid);
        if (suppressUntil != null
                && suppressUntil > System.currentTimeMillis()) {
            return;
        }
        if (!"quanta".equals(pid)) {
            if (sig != null) {
                handleResetV2(pid, pluginPath(pid), sig, 0);
            } else {
                resetV2(pid);
            }
            return;
        }
        String current = sig == null ? pluginCodeSignature(pid) : sig;
        if (current != null
                && !current.equals(QuantaPermissions.getFingerprint(pid))) {
            QuantaPermissions.setLevel(pid, QuantaPermissions.TRUSTED);
            QuantaPermissions.setGranted(pid, toCsv(REQUESTABLE));
            QuantaPermissions.setFingerprint(pid, current);
        }
    }

    public static void clearTransientPermState() {
        int count = scanStates.size() + pageReadStates.size()
            + analysisTokens.size() + installScanPids.size();
        scanStates.clear();
        pageReadStates.clear();
        pluginPathDiagLogged.clear();
        fingerprintDiagLogged.clear();
        pluginPathMemo.clear();
        analysisTokens.clear();
        installScanPids.clear();
        pluginIconResolveCache.clear();
        resetSuppressUntil.clear();
        permissionReloading.clear();
        recentInstallScans.clear();
        pageRetryAt.clear();
        installPidLogged.clear();
        synchronized (installConsentQueue) {
            installConsentQueue.clear();
            installConsentShowing = false;
            installConsentShowingPid = null;
        }
        QuantaClient.i("[PluginEngine] permission transient state cleared count=" + count);
    }

    private static void grantPermission(String pid, String perm) {
        QuantaPermissions.grant(pid, perm);
        int need = QuantaPermissions.HOOKS.equals(perm)
            || QuantaPermissions.NATIVE.equals(perm)
            ? QuantaPermissions.TRUSTED : QuantaPermissions.GATED;
        if (QuantaPermissions.getLevel(pid) < need) {
            QuantaPermissions.setLevel(pid, need);
        }
    }

    private static void syncLevelFromGrants(String pid, boolean explicitOff) {
        if (!masterEnabled()) {
            return;
        }
        String stored = QuantaPermissions.getStoredCsv(pid);
        if (stored == null) {
            return;
        }
        int level = levelForGrants(parseCsv(stored));
        int current = QuantaPermissions.getLevel(pid);
        if (level < current && !explicitOff) {
            QuantaClient.i("[PluginEngine] permission level kept " + pid
                    + " level=" + current + " grants empty without explicit off");
        } else if (current != level) {
            QuantaPermissions.setLevel(pid, level);
        }
    }

    private static void enforcePermissionRevocation(String pid) {
        try {
            if (QuantaPermissions.getEffective(pid)
                    .contains(QuantaPermissions.HOOKS)) {
                return;
            }
            callAny(controller(), "removeHooksByPluginId", pid);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaPermissionsPage",
                "revocation enforce failed", t);
            QuantaClient.e("[PluginEngine] permission revocation enforce failed: "
                + t);
        }
    }

    private static Object toggleRefreshCallback() throws Exception {
        Class<?> callbackClass = Class.forName(
            "org.telegram.messenger.Utilities$Callback");
        return Proxy.newProxyInstance(callbackClass.getClassLoader(),
            new Class<?>[]{callbackClass},
            new java.lang.reflect.InvocationHandler() {
                public Object invoke(Object proxy, Method method, Object[] args) {
                    Object objectResult = com.quanta.core.QuantaClient.proxyObjectMethod(proxy, method, args);
                    if (objectResult != com.quanta.core.QuantaClient.proxyUnhandled) return objectResult;
                    if ("run".equals(method.getName())) {
                        refreshPermissionsPage();
                    }
                    return com.quanta.core.QuantaClient.proxyDefault(method);
                }
            });
    }

    private static void setPluginBlocked(String pid, boolean blocked) {
        QuantaClient.i("[PluginEngine] " + (blocked ? "block" : "unblock")
            + " plugin tapped " + pid);
        try {
            if (blocked) {
                QuantaPermissions.applyState(pid, QuantaPermissions.ISOLATED,
                    0, QuantaPermissionsV2.analysis(pid)[1]);
                enforcePermissionRevocation(pid);
            }
            boolean changed = false;
            try {
                callAny(controller(), "setPluginEnabled", pid, !blocked,
                    toggleRefreshCallback());
                changed = true;
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaPermissionsPage",
                    "setPluginBlocked failed", t);
                QuantaClient.e("[PluginEngine] " + (blocked ? "block" : "unblock")
                    + ": engine " + (blocked ? "disable" : "enable")
                    + " failed: " + t);
            }
            if (changed) {
                QuantaClient.bulletinUi("success", QuantaClient.string(
                    blocked ? "perm_blocked" : "perm_unblocked",
                    blocked ? "Plugin blocked" : "Plugin unblocked"));
                QuantaPermissionsLog.recordEvent(pid,
                    blocked ? "block" : "unblock", "ok");
                QuantaClient.i("[PluginEngine] plugin " + pid + " "
                    + (blocked ? "blocked" : "unblocked"));
            } else {
                QuantaPermissionsLog.recordEvent(pid,
                    blocked ? "block" : "unblock", "failed");
                QuantaClient.bulletinUi("error", QuantaClient.string(
                    blocked ? "perm_block_failed" : "perm_unblock_failed",
                    blocked ? "Could not disable the plugin"
                        : "Could not enable the plugin"));
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaPermissionsPage",
                "setPluginBlocked failed", t);
            QuantaClient.e("[PluginEngine] " + (blocked ? "block" : "unblock")
                + " plugin failed: " + t);
        }
    }

    public static void forceReload() {
        try {
            callAny(controller(), "loadPluginSettings", "quanta");
            Class<?> centerClass = Class.forName(
                "org.telegram.messenger.NotificationCenter");
            Object center = callAny(centerClass, "getGlobalInstance");
            Object id = fieldAny(centerClass, "pluginSettingsRegistered");
            centerClass.getMethod("postNotificationName", int.class, Object[].class)
                .invoke(center, ((Number) id).intValue(), new Object[]{"quanta"});
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaPermissionsPage",
                "forceReload failed", t);
            QuantaClient.e("quanta.settings: force reload failed: " + t);
        }
    }

    public static void refreshPermissionsPage() {
        QuantaClient.runUi(new Runnable() {
            public void run() {
                forceReload();
            }
        });
    }

    private static String reloadErrorText(Object error) {
        if (error == null) {
            return "null";
        }
        String text = error instanceof Throwable
            ? installPidReason((Throwable) error) : String.valueOf(error);
        String[] lines = text.split("\\R");
        text = lines.length == 0 ? "" : lines[lines.length - 1].trim();
        if (text.length() > 180) {
            text = text.substring(0, 180);
        }
        return error.getClass().getName() + ":" + text;
    }

    private static Object reloadCallback(final String pid,
            final boolean enablePhase, final int attempt) throws Exception {
        Class<?> callbackClass = Class.forName(
            "org.telegram.messenger.Utilities$Callback");
        return Proxy.newProxyInstance(callbackClass.getClassLoader(),
            new Class<?>[]{callbackClass},
            new java.lang.reflect.InvocationHandler() {
                public Object invoke(Object proxy, Method method,
                        Object[] args) {
                    if ("hashCode".equals(method.getName())) {
                        return System.identityHashCode(proxy);
                    }
                    if ("equals".equals(method.getName())) {
                        return proxy == (args == null || args.length == 0
                            ? null : args[0]);
                    }
                    if ("toString".equals(method.getName())) {
                        return "QuantaReloadCallback";
                    }
                    if (!"run".equals(method.getName())) {
                        return com.quanta.core.QuantaClient.proxyDefault(method);
                    }
                    Object error = args == null || args.length == 0
                        ? null : args[0];
                    try {
                        Object controller = controller();
                        Object plugin = pluginsMap(controller).get(pid);
                        boolean enabled = plugin != null && Boolean.TRUE.equals(
                            callAny(plugin, "isEnabled"));
                        boolean hasError = plugin != null && Boolean.TRUE.equals(
                            callAny(plugin, "hasError"));
                        Object pluginError = plugin == null ? null
                            : callAny(plugin, "getError");
                        if (!enablePhase) {
                            QuantaClient.i("[PluginEngine] permission reload"
                                + " disable done " + pid + " enabled=" + enabled
                                + " hasError=" + hasError + " callback="
                                + reloadErrorText(error));
                            resetSuppressUntil.put(pid,
                                System.currentTimeMillis() + 10000);
                            callAny(controller, "setPluginEnabled", pid, true,
                                reloadCallback(pid, true, 0));
                            return com.quanta.core.QuantaClient.proxyDefault(method);
                        }
                        if (enabled) {
                            permissionReloading.remove(pid);
                            QuantaClient.i("[PluginEngine] plugin reloaded"
                                + " for permissions " + pid
                                + " enabled=true blocked=false attempt=" + attempt
                                + " hasError=" + hasError + " callback="
                                + reloadErrorText(error));
                            telemetry("permission_reload", "ok", "", "");
                            refreshPermissionsPage();
                        } else if (attempt == 0) {
                            QuantaClient.w("[PluginEngine] permission reload"
                                + " enable retry " + pid + " enabled=false"
                                + " hasError=" + hasError + " callback="
                                + reloadErrorText(error) + " pluginError="
                                + reloadErrorText(pluginError));
                            resetSuppressUntil.put(pid,
                                System.currentTimeMillis() + 10000);
                            QuantaClient.postDelayed(
                                new Runnable() {
                                    public void run() {
                                        try {
                                            callAny(controller(),
                                                "setPluginEnabled", pid, true,
                                                reloadCallback(pid, true, 1));
                                        } catch (Throwable t) {
                                            permissionReloading.remove(pid);
                                            QuantaClient.e("[PluginEngine]"
                                                + " permission reload retry"
                                                + " failed " + pid + ": "
                                                + reloadErrorText(t));
                                            refreshPermissionsPage();
                                        }
                                    }
                                }, 1000);
                        } else {
                            permissionReloading.remove(pid);
                            telemetry("permission_reload", "failed",
                                "enable_failed", "");
                            QuantaClient.e("[PluginEngine] permission reload"
                                + " enable failed " + pid
                                + " enabled=false blocked=true attempt=" + attempt
                                + " hasError=" + hasError + " callback="
                                + reloadErrorText(error) + " pluginError="
                                + reloadErrorText(pluginError));
                            refreshPermissionsPage();
                        }
                    } catch (Throwable t) {
                        permissionReloading.remove(pid);
                        com.quanta.core.QuantaLog.e("QuantaPermissionsPage",
                            "reload callback failed", t);
                        QuantaClient.e("[PluginEngine] permission reload"
                            + " callback failed " + pid + ": "
                            + reloadErrorText(t));
                        refreshPermissionsPage();
                    }
                    return com.quanta.core.QuantaClient.proxyDefault(method);
                }
            });
    }

    private static void reloadPluginForPermissions(final String pid) {
        try {
            Object controller = controller();
            Object plugin = pluginsMap(controller).get(pid);
            if (plugin == null
                    || !Boolean.TRUE.equals(callAny(plugin, "isEnabled"))) {
                telemetry("permission_reload", "skipped", "disabled", "");
                QuantaClient.i("[PluginEngine] permission reload skipped " + pid
                    + " enabled=false blocked status preserved");
                return;
            }
            if (!permissionReloading.add(pid)) {
                QuantaClient.i("[PluginEngine] permission reload dedupe " + pid);
                return;
            }
            resetSuppressUntil.put(pid, System.currentTimeMillis() + 10000);
            QuantaClient.i("[PluginEngine] permission reload start " + pid
                + " enabled=true blocked=false");
            callAny(controller, "setPluginEnabled", pid, false,
                reloadCallback(pid, false, 0));
        } catch (Throwable t) {
            permissionReloading.remove(pid);
            com.quanta.core.QuantaLog.e("QuantaPermissionsPage",
                "reload plugin failed", t);
            QuantaClient.e("[PluginEngine] permission reload failed: "
                + reloadErrorText(t));
            refreshPermissionsPage();
        }
    }

    public static void applyMasterEnabled(boolean enabled) {
        QuantaClient.i("[PluginEngine] permission master tapped enabled=" + enabled);
        try {
            android.content.Context context = QuantaClient.context();
            boolean committed = context != null && context
                .getSharedPreferences("quanta_config", 0).edit()
                .putBoolean(MASTER_KEY, enabled).commit();
            boolean readBack = context != null && context
                .getSharedPreferences("quanta_config", 0)
                .getBoolean(MASTER_KEY, !enabled);
            QuantaClient.i("[PluginEngine] permission master write enabled=" + enabled
                + " committed=" + committed + " readBack=" + readBack);
            if (!committed || readBack != enabled) {
                QuantaClient.e("[PluginEngine] permission master persistence failed enabled=" + enabled);
            }
            QuantaClient.storeSet(MASTER_KEY, enabled);
            QuantaClient.python("nativeMasterSync", enabled);
            forceReload();
            if (!enabled) {
                reloadHooksBlockedPlugins();
            }
            QuantaClient.i("[PluginEngine] permission master applied enabled="
                + enabled);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaPermissionsPage",
                "applyMasterEnabled failed", t);
            QuantaClient.e("[PluginEngine] permission master failed: " + t);
        }
    }

    private static void reloadHooksBlockedPlugins() {
        try {
            Object controller = controller();
            for (Object id : new ArrayList<Object>(pluginsMap(controller).keySet())) {
                String pid = String.valueOf(id);
                if ("quanta".equals(pid)) {
                    continue;
                }
                try {
                    boolean hooksBlocked = false;
                    for (String[] entry : QuantaPermissionsLog.blockedRecords(pid)) {
                        if (QuantaPermissions.HOOKS.equals(entry[0])) {
                            hooksBlocked = true;
                            break;
                        }
                    }
                    if (!hooksBlocked) {
                        continue;
                    }
                } catch (Throwable ignored) {
                    continue;
                }
                reloadPluginForPermissions(pid);
                QuantaPermissionsLog.clearBlocked(pid, QuantaPermissions.HOOKS);
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaPermissionsPage",
                "reload hooks blocked failed", t);
            QuantaClient.e("[PluginEngine] hooks blocked reload failed: " + t);
        }
    }

    private static String[] permLevelNames() {
        return new String[]{
            QuantaClient.string("perm_level_isolated", "Isolated"),
            QuantaClient.string("perm_level_limited", "Limited"),
            QuantaClient.string("perm_level_special", "Special access")};
    }

    private static String permNames(String csv) {
        StringBuilder out = new StringBuilder();
        for (String perm : parseCsv(csv)) {
            if (out.length() > 0) {
                out.append(", ");
            }
            out.append("full".equals(perm)
                ? QuantaClient.string("perm_level_special", "Special access")
                : QuantaClient.string(
                    "perm_" + perm.replace(".", "_"), perm));
        }
        return out.toString();
    }

    private static String levelLabel(String pid, int level, String[] names) {
        return names[Math.max(0, Math.min(names.length - 1, level))];
    }

    private static String auditLabel(String action, String result) {
        if ("failed".equals(result) || result.endsWith(":failed")) {
            String stripped = "level".equals(action) ? "-1"
                : "consent".equals(action) ? result.replace(":failed", "")
                : result.replace(":failed", ":off");
            String base = "scan".equals(action)
                ? QuantaClient.string("perm_scan_failed",
                    "Couldn't analyse this plugin's permissions")
                : auditLabel(action, stripped.equals(result) ? "ok" : stripped);
            return base + " \u00b7 "
                + QuantaClient.string("perm_audit_blocked", "Blocked");
        }
        if ("level".equals(action)) {
            String[] names = permLevelNames();
            int level = -1;
            try { level = Integer.parseInt(result); } catch (Throwable ignored) { }
            return QuantaClient.string("perm_grant_access", "Grant access")
                + ": " + (level == 3 ? names[2]
                    : level == 2 ? names[1]
                    : level >= 0 && level < names.length ? names[level] : result);
        }
        if ("consent".equals(action)) {
            boolean approve = result.startsWith("approve:");
            return QuantaClient.string(approve ? "perm_pending_approve"
                : "perm_pending_deny", approve ? "Approve" : "Deny")
                + ": " + permNames(result.substring(result.indexOf(':') + 1));
        }
        if ("scan".equals(action)) {
            return "failed".equals(result) ? QuantaClient.string(
                "perm_scan_failed", "Couldn't analyse this plugin's permissions")
                : result.replaceFirst("^[0-9]+:", "").isEmpty()
                    ? QuantaClient.string("perm_none_needed",
                    "This plugin doesn't need any permissions")
                : QuantaClient.string("perm_pending_title",
                    "New access needs approval") + ": "
                    + permNames(result.replaceFirst("^[0-9]+:", ""));
        }
        if ("block".equals(action) || "unblock".equals(action)) {
            return QuantaClient.string("block".equals(action)
                ? "perm_block_plugin" : "perm_unblock_plugin",
                "block".equals(action) ? "Block plugin" : "Unblock plugin");
        }
        if ("customize".equals(action)) {
            String[] parts = result.split(":", 2);
            return QuantaClient.string("perm_customize", "Customize permissions")
                + ": " + permNames(parts[0]) + " "
                + QuantaClient.string(parts.length > 1 && "off".equals(parts[1])
                    ? "perm_audit_blocked" : "perm_audit_allowed",
                    parts.length > 1 && "off".equals(parts[1])
                    ? "Blocked" : "Allowed");
        }
        return action + ": " + result;
    }

    private static JSONArray auditJson(String pid) {
        List<JSONObject> rows = new ArrayList<JSONObject>();
        try {
            for (String[] entry : QuantaPermissionsLog.eventRecords(pid)) {
                String[] parts = entry[0].split("\n", 2);
                JSONObject row = new JSONObject();
                row.put("action", parts[0]);
                row.put("result", parts.length > 1 ? parts[1] : "");
                row.put("label", auditLabel(parts[0],
                    parts.length > 1 ? parts[1] : ""));
                row.put("blocked", "failed".equals(parts.length > 1 ? parts[1] : "")
                    || (parts.length > 1 && parts[1].endsWith(":off")));
                row.put("count", 1);
                row.put("at", Long.parseLong(entry[2]));
                rows.add(row);
            }
            for (int kind = 0; kind < 2; kind++) {
                List<String[]> entries = kind == 0
                    ? QuantaPermissionsLog.blockedRecords(pid)
                    : QuantaPermissionsLog.usedRecords(pid);
                for (String[] entry : entries) {
                    JSONObject row = new JSONObject();
                    row.put("perm", entry[0]);
                    row.put("label", permNames(entry[0]));
                    row.put("blocked", kind == 0);
                    row.put("count", Integer.parseInt(entry[1]));
                    row.put("at", Long.parseLong(entry[2]));
                    rows.add(row);
                }
            }
            Collections.sort(rows, new Comparator<JSONObject>() {
                public int compare(JSONObject a, JSONObject b) {
                    return Long.compare(b.optLong("at"), a.optLong("at"));
                }
            });
            while (rows.size() > 20) {
                rows.remove(rows.size() - 1);
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaPermissionsPage",
                "audit data failed", t);
        }
        JSONArray out = new JSONArray();
        for (JSONObject row : rows) {
            out.put(row);
        }
        return out;
    }

    private static String analyzerGroupTitle(int severity) {
        try {
            Class<?> rString = Class.forName("org.telegram.messenger.R$string");
            Object id = fieldAny(rString, GROUP_TITLES.get(severity));
            Class<?> locale = Class.forName(
                "org.telegram.messenger.LocaleController");
            Object value = locale.getMethod("getString", int.class)
                .invoke(null, ((Number) id).intValue());
            return String.valueOf(value);
        } catch (Throwable ignored) {
            return GROUP_FALLBACK.get(severity);
        }
    }

    private static String analyzerLimitations() {
        try {
            Class<?> rString = Class.forName("org.telegram.messenger.R$string");
            Object id = fieldAny(rString, "PluginAnalysisLimitations");
            Class<?> locale = Class.forName(
                "org.telegram.messenger.LocaleController");
            return String.valueOf(locale.getMethod("getString", int.class)
                .invoke(null, ((Number) id).intValue()));
        } catch (Throwable ignored) {
            return "Static analysis can't see code that a plugin downloads or"
                + " decrypts while running.";
        }
    }

    private static Object[] nativePermIcon(Object plugin) {
        try {
            Object icon = plugin == null ? null : callAny(plugin, "getIcon");
            if (icon != null && !String.valueOf(icon).isEmpty()) {
                String text = String.valueOf(icon);
                int sep = text.lastIndexOf('/');
                if (sep >= 0 && sep > 0) {
                    return new Object[]{text.substring(0, sep),
                        Integer.parseInt(text.substring(sep + 1).trim())};
                }
            }
        } catch (Throwable ignored) {
        }
        return new Object[]{null, -1};
    }

    public static String nativePermissionsData() {
        boolean batchRetry = false;
        synchronized (QuantaPermissionsPage.class) {
            if (QuantaPermissionsScan.analyserUnavailable()
                    && System.currentTimeMillis() - pageBatchRetryAt
                        >= 60000) {
                pageBatchRetryAt = System.currentTimeMillis();
                batchRetry = true;
            }
        }
        if (batchRetry) {
            QuantaClient.i("[permissions] permissions data analyser retry"
                + " batch start trigger=page-batch");
            QuantaPermissionsScan.clearBreakerForPage();
            scanInstalledPlugins(1);
        }
        JSONArray plugins = new JSONArray();
        try {
            Object controller = controller();
            Map<?, ?> pluginMap = pluginsMap(controller);
            String[] levelNames = permLevelNames();
            List<JSONObject> rows = new ArrayList<JSONObject>();
            for (Object id : pluginMap.keySet()) {
                String pid = String.valueOf(id);
                if ("quanta".equals(pid)) {
                    continue;
                }
                Object plugin = pluginMap.get(id);
                String name = pid;
                boolean enabled = false;
                try {
                    Object rawName = callAny(plugin, "getName");
                    name = rawName == null ? pid : String.valueOf(rawName);
                    enabled = Boolean.TRUE.equals(callAny(plugin, "isEnabled"));
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.e("QuantaPermissionsPage",
                        "plugin info failed", t);
                    QuantaClient.e("[PluginEngine] native permission plugin info"
                        + " failed: " + t);
                }
                Object[] pack = nativePermIcon(plugin);
                String iconPath = resolvePluginIcon(pid, plugin);
                int level = QuantaPermissions.getLevel(pid);
                JSONObject row = new JSONObject();
                row.put("id", pid);
                row.put("name", name);
                row.put("enabled", enabled);
                row.put("level", level);
                row.put("levelName", levelLabel(pid, level, levelNames));
                row.put("iconPack", pack[0] == null ? JSONObject.NULL : pack[0]);
                row.put("iconIndex", pack[1]);
                row.put("iconPath", iconPath == null
                    ? JSONObject.NULL : iconPath);
                row.put("iconVersion", pluginIconVersion(iconPath));
                rows.add(row);
            }
            Collections.sort(rows, new Comparator<JSONObject>() {
                public int compare(JSONObject a, JSONObject b) {
                    boolean enabledA = a.optBoolean("enabled");
                    boolean enabledB = b.optBoolean("enabled");
                    if (enabledA != enabledB) {
                        return enabledA ? -1 : 1;
                    }
                    return a.optString("name").toLowerCase()
                        .compareTo(b.optString("name").toLowerCase());
                }
            });
            for (JSONObject row : rows) {
                plugins.put(row);
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaPermissionsPage",
                "permissions data failed", t);
            QuantaClient.e("[PluginEngine] native permissions data failed: " + t);
        }
        try {
            JSONObject data = new JSONObject();
            data.put("master", masterEnabled());
            data.put("plugins", plugins);
            return data.toString();
        } catch (Throwable t) {
            return "{}";
        }
    }

    public static String nativePermissionPluginData(final String pid) {
        String pluginPath = pluginPath(pid);
        String fingerprint = QuantaPermissions.getFingerprint(pid);
        String state = scanStates.get(pid);
        List<String[]> rows = null;
        if (pluginPath != null && state == null) {
            String rowsJson = QuantaPermissionsScan.cachedRowsJson(
                pluginPath, fingerprint);
            if (rowsJson != null) {
                try {
                    rows = new ArrayList<String[]>();
                    JSONArray parsed = new JSONArray(rowsJson);
                    for (int idx = 0; idx < parsed.length(); idx++) {
                        JSONArray row = parsed.optJSONArray(idx);
                        rows.add(new String[]{row.optString(0),
                            String.valueOf(row.optInt(1)), row.optString(2),
                            row.optString(3)});
                    }
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.e("QuantaPermissionsPage",
                        "cached rows parse failed", t);
                    rows = null;
                }
            }
        }
        if (rows == null && pluginPath != null) {
            synchronized (scanStates) {
                state = scanStates.get(pid);
                long lastRetry = pageRetryAt.containsKey(pid)
                    ? pageRetryAt.get(pid) : 0;
                boolean retryDue = !"failed".equals(state)
                    || System.currentTimeMillis() - lastRetry >= 60000;
                if (!"pending".equals(state)
                        && !installScanPids.contains(pid) && retryDue) {
                    pageRetryAt.put(pid, System.currentTimeMillis());
                    QuantaClient.i("[permissions] page read self-heal scan start "
                        + pid + " state=" + state + " trigger=page");
                    resetV2(pid, 2);
                    state = scanStates.get(pid);
                }
            }
        }
        boolean scanPending = rows == null && pluginPath != null
            && ("pending".equals(state) || installScanPids.contains(pid));
        boolean scanFailed = rows == null && !scanPending;
        String readState = rows != null ? "cache-hit"
            : scanPending ? "cache-miss-pending" : "cache-miss-failed";
        if (!readState.equals(pageReadStates.get(pid))) {
            pageReadStates.put(pid, readState);
            QuantaClient.i("[permissions] page read " + pid + " " + readState);
        }
        String name = pid;
        Object plugin = null;
        boolean enabled = false;
        try {
            plugin = pluginsMap(controller()).get(pid);
            if (plugin != null) {
                Object rawName = callAny(plugin, "getName");
                name = rawName == null ? pid : String.valueOf(rawName);
                enabled = Boolean.TRUE.equals(callAny(plugin, "isEnabled"))
                    || permissionReloading.contains(pid);
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaPermissionsPage",
                "plugin info failed", t);
            QuantaClient.e("[PluginEngine] native permission plugin info failed: "
                + t);
        }
        Set<String> storedSet = new HashSet<String>(
            parseCsv(QuantaPermissions.getStoredCsv(pid)));
        String[] levelNames = permLevelNames();
        List<String[]> switchRows = null;
        if (rows != null) {
            switchRows = new ArrayList<String[]>();
            for (String[] row : rows) {
                if (QuantaPermissionsScan.statementPerm(row[0]) != null) {
                    switchRows.add(row);
                }
            }
        }
        String summary = null;
        if (switchRows != null && !switchRows.isEmpty()) {
            Set<String> found = new HashSet<String>();
            for (String[] row : switchRows) {
                found.add(QuantaPermissionsScan.statementPerm(row[0]));
            }
            List<String> parts = new ArrayList<String>();
            for (Map.Entry<String, String> entry : SUMMARY_PHRASES.entrySet()) {
                if (found.contains(entry.getKey())) {
                    parts.add(QuantaClient.string(
                        "perm_summary_" + entry.getKey().replace(".", "_"),
                        entry.getValue()));
                }
            }
            if (!parts.isEmpty()) {
                StringBuilder actions = new StringBuilder();
                for (String part : parts) {
                    if (actions.length() > 0) {
                        actions.append(", ");
                    }
                    actions.append(part);
                }
                summary = QuantaClient.string("perm_summary", "Can {actions}")
                    .replace("{actions}", actions.toString());
            }
        }
        int level = QuantaPermissions.getLevel(pid);
        int total = switchRows == null ? 0 : switchRows.size();
        int granted = 0;
        if (switchRows != null) {
            for (String[] row : switchRows) {
                if (storedSet.contains(
                        QuantaPermissionsScan.statementPerm(row[0]))) {
                    granted++;
                }
            }
        }
        String status = total > 0
            ? QuantaClient.string("perm_status_line",
                "{count} of {total} permissions")
                .replace("{count}", String.valueOf(granted))
                .replace("{total}", String.valueOf(total))
            : "";
        JSONArray groups = new JSONArray();
        try {
            if (switchRows != null) {
                for (int severity : new int[]{3, 2, 1, 0}) {
                    JSONArray groupRows = new JSONArray();
                    for (String[] row : switchRows) {
                        if (Integer.parseInt(row[1]) != severity) {
                            continue;
                        }
                        String perm = QuantaPermissionsScan.statementPerm(row[0]);
                        if (perm == null) {
                            continue;
                        }
                        JSONObject item = new JSONObject();
                        item.put("perm", perm);
                        item.put("title", QuantaClient.string(
                            "perm_stmt_" + row[0], row[2]));
                        item.put("info", row[3] == null ? "" : row[3]);
                        item.put("granted", storedSet.contains(perm));
                        groupRows.put(item);
                    }
                    if (groupRows.length() > 0) {
                        JSONObject group = new JSONObject();
                        group.put("title", analyzerGroupTitle(severity));
                        group.put("rows", groupRows);
                        groups.put(group);
                    }
                }
            }
            Object[] pack = nativePermIcon(plugin);
            String iconPath = resolvePluginIcon(pid, plugin);
            JSONObject data = new JSONObject();
            data.put("id", pid);
            data.put("name", name);
            data.put("enabled", enabled);
            data.put("level", level);
            data.put("levelName", levelLabel(pid, level, levelNames));
            data.put("status", status);
            data.put("summary", summary == null ? JSONObject.NULL : summary);
            data.put("scanPending", scanPending);
            data.put("scanFailed", scanFailed);
            data.put("iconPack", pack[0] == null ? JSONObject.NULL : pack[0]);
            data.put("iconIndex", pack[1]);
            data.put("iconPath", iconPath == null
                ? JSONObject.NULL : iconPath);
            data.put("iconVersion", pluginIconVersion(iconPath));
            data.put("groups", groups);
            data.put("granted", granted);
            data.put("total", total);
            data.put("limitations", analyzerLimitations());
            int[] analysis = QuantaPermissionsV2.analysis(pid);
            data.put("analyzerMask",
                QuantaPermissionsV2.maskCsv(analysis[0]));
            data.put("audit", auditJson(pid));
            String source = installSource(pid);
            String sourceTarget = installSourceTarget(pid);
            data.put("installSource", source);
            data.put("installSourceTarget", sourceTarget);
            QuantaClient.i("[install] source read " + pid + " from="
                + (source.isEmpty() ? "unknown" : source)
                + " target=" + (sourceTarget.isEmpty()
                ? "none" : sourceTarget));
            boolean unverifiable =
                QuantaPermissionsV2.isUnverifiable(pid);
            data.put("unverifiable", unverifiable);
            data.put("storedNames", unverifiable ? permNames(
                QuantaPermissionsV2.maskCsv(
                    QuantaPermissionsV2.unverifiableMask(pid))) : "");
            return data.toString();
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaPermissionsPage",
                "plugin data failed", t);
            return "{}";
        }
    }

    public static void nativePermMaster(boolean enabled) {
        applyMasterEnabled(enabled);
    }

    public static void nativePermLevel(String pid, int level) {
        QuantaClient.i("[PluginEngine] permission level tapped " + pid
            + " level=" + level);
        try {
            if (mutationBlocked(pid, "permission level")) {
                QuantaPermissionsLog.recordEvent(pid, "level", "failed");
                return;
            }
            int storedLevel = level == 2 ? QuantaPermissions.TRUSTED : level;
            int safeMask = QuantaPermissionsV2.csvMask(toCsv(REQUESTABLE))
                & ~QuantaPermissionsV2.DANGEROUS;
            int mask = level == 2
                ? QuantaPermissionsV2.csvMask(toCsv(REQUESTABLE))
                : level == QuantaPermissions.ISOLATED ? 0 : safeMask;
            int pending = level == 2 || level == QuantaPermissions.ISOLATED
                ? 0 : QuantaPermissionsV2.analysis(pid)[0]
                    & QuantaPermissionsV2.DANGEROUS;
            int currentMask = QuantaPermissionsV2.csvMask(
                QuantaPermissions.getStoredCsv(pid));
            int currentPending = QuantaPermissionsV2.analysis(pid)[1];
            if (QuantaPermissions.getLevel(pid) == storedLevel
                    && currentMask == mask && currentPending == pending) {
                QuantaClient.i("[permv2] level dedupe " + pid + " level=" + level
                    + " no write/hash/reload");
                return;
            }
            if (!QuantaPermissions.applyState(pid, storedLevel, mask, pending)) {
                QuantaPermissionsLog.recordEvent(pid, "level", "failed");
                return;
            }
            QuantaPermissionsLog.recordEvent(pid, "level",
                String.valueOf(level == 2 ? 3 : level));
            enforcePermissionRevocation(pid);
            reloadPluginForPermissions(pid);
            QuantaClient.i("[PluginEngine] permission level applied " + pid
                + " level=" + level + " writes=1");
        } catch (Throwable t) {
            QuantaPermissionsLog.recordEvent(pid, "level", "failed");
            com.quanta.core.QuantaLog.e("QuantaPermissionsPage",
                "nativePermLevel failed", t);
            QuantaClient.e("[PluginEngine] permission level failed for " + pid
                + ": " + t);
        }
    }

    public static void nativePermToggle(String pid, String perm, boolean value) {
        QuantaClient.i("[PluginEngine] permission toggle tapped " + pid + " "
            + perm + "=" + value);
        try {
            if (mutationBlocked(pid, "permission toggle")) {
                QuantaPermissionsLog.recordEvent(pid, "customize",
                    perm + ":failed");
                return;
            }
            int bit = QuantaPermissionsV2.bitFor(perm);
            int mask = QuantaPermissionsV2.csvMask(
                QuantaPermissions.getStoredCsv(pid));
            mask = value ? mask | bit : mask & ~bit;
            int pending = QuantaPermissionsV2.analysis(pid)[1] & ~bit;
            int need = (bit & QuantaPermissionsV2.DANGEROUS) != 0
                ? QuantaPermissions.TRUSTED : QuantaPermissions.GATED;
            int level = value ? Math.max(QuantaPermissions.getLevel(pid), need)
                : levelForGrants(parseCsv(QuantaPermissionsV2.maskCsv(mask)));
            if (!QuantaPermissions.applyState(pid, level, mask, pending)) {
                QuantaPermissionsLog.recordEvent(pid, "customize",
                    perm + ":failed");
                return;
            }
            QuantaPermissionsLog.recordEvent(pid, "customize",
                perm + ":" + (value ? "on" : "off"));
            if (!value) {
                enforcePermissionRevocation(pid);
            }
            reloadPluginForPermissions(pid);
            QuantaClient.i("[PluginEngine] permission toggle applied " + pid + " "
                + perm + "=" + value + " writes=1");
        } catch (Throwable t) {
            QuantaPermissionsLog.recordEvent(pid, "customize", perm + ":failed");
            com.quanta.core.QuantaLog.e("QuantaPermissionsPage",
                "nativePermToggle failed", t);
            QuantaClient.e("[PluginEngine] permission toggle failed for " + pid
                + ": " + t);
        }
    }

    public static void nativePermCustomizeAll(String pid, String permsCsv,
            boolean value) {
        QuantaClient.i("[PluginEngine] permission customize-all tapped " + pid
            + " value=" + value);
        try {
            if (mutationBlocked(pid, "permission customize-all")) {
                QuantaPermissionsLog.recordEvent(pid, "customize",
                    permsCsv + ":failed");
                return;
            }
            int bits = QuantaPermissionsV2.csvMask(permsCsv);
            int mask = QuantaPermissionsV2.csvMask(
                QuantaPermissions.getStoredCsv(pid));
            mask = value ? mask | bits : mask & ~bits;
            int pending = QuantaPermissionsV2.analysis(pid)[1] & ~bits;
            int level = value
                ? Math.max(QuantaPermissions.getLevel(pid),
                    levelForGrants(parseCsv(QuantaPermissionsV2.maskCsv(mask))))
                : levelForGrants(parseCsv(QuantaPermissionsV2.maskCsv(mask)));
            if (!QuantaPermissions.applyState(pid, level, mask, pending)) {
                QuantaPermissionsLog.recordEvent(pid, "customize",
                    permsCsv + ":failed");
                return;
            }
            QuantaPermissionsLog.recordEvent(pid, "customize",
                permsCsv + ":" + (value ? "on" : "off"));
            if (!value) {
                enforcePermissionRevocation(pid);
            }
            reloadPluginForPermissions(pid);
            QuantaClient.i("[PluginEngine] permission customize-all applied " + pid
                + " value=" + value + " writes=1");
        } catch (Throwable t) {
            QuantaPermissionsLog.recordEvent(pid, "customize",
                permsCsv + ":failed");
            com.quanta.core.QuantaLog.e("QuantaPermissionsPage",
                "nativePermCustomizeAll failed", t);
            QuantaClient.e("[PluginEngine] permission customize-all failed for "
                + pid + ": " + t);
        }
    }

    private static boolean mutationBlocked(String pid, String action) {
        if (!QuantaPermissionsV2.isUnverifiable(pid)) {
            return false;
        }
        QuantaClient.e("[permv2] " + action + " blocked unverifiable " + pid
            + " recovery needed");
        return true;
    }

    public static void nativePermRecover(String pid) {
        QuantaClient.i("[permv2] recovery tapped " + pid);
        try {
            if (!QuantaPermissionsV2.isUnverifiable(pid)) {
                QuantaClient.e("[permv2] recovery failed " + pid
                    + " nothing unverifiable");
                return;
            }
            if (QuantaPermissions.getStoredCsv(pid) == null) {
                int mask = QuantaPermissionsV2.unverifiableMask(pid);
                QuantaPermissions.setGranted(pid,
                    QuantaPermissionsV2.maskCsv(mask));
                QuantaPermissions.setLevel(pid,
                    (mask & QuantaPermissionsV2.DANGEROUS) != 0
                        ? QuantaPermissions.TRUSTED
                        : mask != 0 ? QuantaPermissions.GATED
                        : QuantaPermissions.ISOLATED);
                QuantaClient.i("[permv2] recovery old record restored "
                    + pid + " mask=" + QuantaPermissionsV2.maskCsv(mask));
            }
            QuantaPermissionsV2.confirmRecoveryAsync(pid);
            reloadPluginForPermissions(pid);
            QuantaClient.i("[permv2] recovery confirm queued " + pid);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaPermissionsPage",
                "nativePermRecover failed", t);
            QuantaClient.e("[permv2] recovery failed " + pid + ": " + t);
        }
    }

    public static void nativePermBlock(String pid, boolean blocked) {
        setPluginBlocked(pid, blocked);
    }

    private static int removeMirrorKeys(String pid) {
        int removed = 0;
        for (String perm : REQUESTABLE) {
            QuantaClient.storeSet("perm_" + pid + "_" + perm, null);
            removed++;
        }
        QuantaClient.storeSet("perm_level_" + pid, null);
        return removed + 1;
    }

    public static void gatePluginDeleted(String pid) {
        QuantaClient.i("[permv2] deleted plugin cleanup start " + pid);
        try {
            String path = pluginPathMemo.get(pid);
            if (path == null) {
                path = pluginPath(pid);
            }
            QuantaPermissions.clear(pid);
            boolean sourceCleared = clearInstallSource(pid);
            boolean iconCleared = clearStoredPluginIcon(pid, "deleted");
            QuantaPermissionsLog.clearPluginState(pid);
            int mirrors = removeMirrorKeys(pid);
            int scan = QuantaPermissionsScan.removeScanCachePath(path, pid);
            scanStates.remove(pid);
            pageReadStates.remove(pid);
            pluginPathMemo.remove(pid);
            analysisTokens.remove(pid);
            installScanPids.remove(pid);
            synchronized (installConsentQueue) {
                java.util.Iterator<Object[]> queued =
                    installConsentQueue.iterator();
                while (queued.hasNext()) {
                    if (pid.equals(queued.next()[0])) {
                        queued.remove();
                    }
                }
            }
            QuantaClient.i("[permv2] deleted plugin cleanup ok " + pid
                + " mirrors=" + mirrors + " audit=2 scanEntries=" + scan
                + " sourceCleared=" + sourceCleared
                + " iconCleared=" + iconCleared);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaPermissionsPage",
                "gatePluginDeleted failed", t);
            QuantaClient.e("[permv2] deleted plugin cleanup failed for "
                + pid + ": " + t);
        }
    }

    public static void removePermissionData() {
        QuantaClient.i("[permv2] remove-data start");
        Thread worker = QuantaClient.newThread(new Runnable() {
            @Override
            public void run() {
                try {
                    String v2 = QuantaPermissionsV2.removeAllData();
                    String old = QuantaPermissions.clearAllData();
                    String scan = QuantaPermissionsScan.clearScanCache();
                    QuantaPermissionsLog.clearAllActivity();
                    int storeKeys = 0;
                    int sourceKeys = 0;
                    boolean sourceCommitted = false;
                    try {
                        android.content.SharedPreferences prefs =
                            installPrefs();
                        if (prefs != null) {
                            android.content.SharedPreferences.Editor editor =
                                prefs.edit();
                            for (String key : prefs.getAll().keySet()) {
                                if (key.startsWith("install_source_")) {
                                    editor.remove(key);
                                    sourceKeys++;
                                }
                            }
                            sourceCommitted = editor.commit();
                        }
                    } catch (Throwable t) {
                        QuantaClient.e("[install] source remove-data failed: "
                            + t);
                    }
                    clearInstallPending(false);
                    int iconFiles = 0;
                    File iconDir = pluginIconDir();
                    File[] icons = iconDir == null ? null
                        : iconDir.listFiles();
                    if (icons != null) {
                        for (File icon : icons) {
                            if (icon.isFile() && icon.delete()) {
                                iconFiles++;
                            }
                        }
                    }
                    pluginIconResolveCache.clear();
                    QuantaClient.i("[permissions] plugin icons removed"
                        + " files=" + iconFiles);
                    JSONObject store = QuantaClient.storeAll();
                    java.util.Iterator<String> keys = store.keys();
                    while (keys.hasNext()) {
                        String key = keys.next();
                        if (key.startsWith("perm_level_")
                                || key.startsWith("perm_blocked_")
                                || key.startsWith("perm_used_")
                        || key.startsWith("perm_event_")
                                || key.startsWith("install_source_")
                                || isMirrorKey(key)) {
                            QuantaClient.storeSet(key, null);
                            storeKeys++;
                        }
                    }
                    analysisTokens.clear();
                    pageReadStates.clear();
                    try {
                        for (Object id : pluginsMap(controller()).keySet()) {
                            scanStates.put(String.valueOf(id), "failed");
                        }
                    } catch (Throwable ignored) {
                        scanStates.clear();
                    }
                    pluginPathMemo.clear();
                    refreshPermissionsPage();
                    QuantaClient.i("[permv2] remove-data ok " + v2 + " " + old
                        + " " + scan + " storeKeys=" + storeKeys
                        + " sourceKeys=" + sourceKeys
                        + " sourceCommitted=" + sourceCommitted);
                    QuantaClient.bulletinUi("success", QuantaClient.string(
                        "perm_remove_data_done", "Permission data removed"));
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.e("QuantaPermissionsPage",
                        "removePermissionData failed", t);
                    QuantaClient.e("[permv2] remove-data failed: " + t);
                    QuantaClient.bulletinUi("error", QuantaClient.string(
                        "perm_remove_data_failed",
                        "Could not remove permission data"));
                }
            }
        }, "QuantaPermRemoveData");
        worker.setDaemon(true);
        worker.start();
    }

    private static boolean isMirrorKey(String key) {
        if (!key.startsWith("perm_")) {
            return false;
        }
        for (String perm : REQUESTABLE) {
            if (key.endsWith("_" + perm) && key.length() > perm.length() + 6) {
                return true;
            }
        }
        return false;
    }
}
