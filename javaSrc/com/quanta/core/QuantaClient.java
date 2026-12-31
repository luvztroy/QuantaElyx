package com.quanta.core;

import com.quanta.hooks.QuantaHookSetup;
import com.quanta.others.plugins.QuantaPills;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.animation.Animator;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewPropertyAnimator;

import com.chaquo.python.PyObject;
import com.chaquo.python.Python;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.Socket;
import java.net.URL;
import java.util.Locale;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLPeerUnverifiedException;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.Callable;
import java.util.concurrent.Executor;
import java.util.concurrent.CompletionService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadPoolExecutor;
import java.lang.ref.WeakReference;

public class QuantaClient {

    public static String filesDir = "";
    public static String legacyFilesDir = "";
    public static String cacheDir = "";
    private static boolean storageMigrated = false;
    public static String version = "";
    public static String build = "";
    public static String dex = "";
    public static String channel = "";
    static String configEndpoint = "";
    public static String bugEndpoint = "";
    public static volatile boolean closed = false;

    public static void init(String json) {
        beginLifecycle();
        try {
            JSONObject data = new JSONObject(json);
            filesDir = data.optString("filesDir", "");
            legacyFilesDir = data.optString("legacyFilesDir", "");
            cacheDir = data.optString("cacheDir", "");
            version = data.optString("version", "");
            build = data.optString("build", "");
            dex = data.optString("dex", "");
            channel = data.optString("channel", "");
            configEndpoint = data.optString("configEndpoint", "");
            bugEndpoint = data.optString("bugEndpoint", "");
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaClient", "init: caught Throwable", ignored);
        }
        migrateStorage();
    }

    private static synchronized void migrateStorage() {
        if (storageMigrated || filesDir.isEmpty() || legacyFilesDir.isEmpty()
                || filesDir.equals(legacyFilesDir)) {
            return;
        }
        File source = new File(legacyFilesDir, "quanta");
        File target = new File(filesDir, "quanta");
        File marker = new File(target, ".storage_migrated_v1");
        if (!source.isDirectory() || marker.isFile()) {
            storageMigrated = true;
            return;
        }
        long started = System.currentTimeMillis();
        int[] counts = new int[3];
        long[] bytes = new long[1];
        com.quanta.core.QuantaLog.i("QuantaClient",
            "[storage] migration started legacy=" + source + " permanent=" + target);
        boolean ok = copyStorage(source, target, counts, bytes);
        if (ok) {
            try {
                target.mkdirs();
                ok = marker.createNewFile() || marker.isFile();
            } catch (Throwable t) {
                ok = false;
                com.quanta.core.QuantaLog.e("QuantaClient",
                    "[storage] migration marker failed", t);
            }
        }
        storageMigrated = ok;
        com.quanta.core.QuantaLog.i("QuantaClient",
            "[storage] migration " + (ok ? "complete" : "incomplete, will retry")
                + " copied=" + counts[0] + " skipped=" + counts[1]
                + " failed=" + counts[2] + " bytes=" + bytes[0]
                + " ms=" + (System.currentTimeMillis() - started));
    }

    private static boolean copyStorage(File source, File target, int[] counts,
                                       long[] bytes) {
        if (source.isDirectory()) {
            if (!target.isDirectory() && !target.mkdirs()) {
                counts[2]++;
                com.quanta.core.QuantaLog.e("QuantaClient",
                    "[storage] migration mkdir failed: " + target);
                return false;
            }
            File[] children = source.listFiles();
            if (children == null) {
                counts[2]++;
                return false;
            }
            boolean ok = true;
            for (File child : children) {
                ok = copyStorage(child, new File(target, child.getName()),
                    counts, bytes) && ok;
            }
            return ok;
        }
        if (target.isFile() && target.length() > 0
                && target.lastModified() >= source.lastModified()) {
            counts[1]++;
            return true;
        }
        File tmp = new File(target.getParentFile(), target.getName() + ".migrate.tmp");
        try (InputStream in = new BufferedInputStream(
                    new java.io.FileInputStream(source));
             OutputStream out = new java.io.FileOutputStream(tmp)) {
            byte[] buffer = new byte[65536];
            int read;
            while ((read = in.read(buffer)) > 0) {
                out.write(buffer, 0, read);
            }
        } catch (Throwable t) {
            counts[2]++;
            tmp.delete();
            com.quanta.core.QuantaLog.e("QuantaClient",
                "[storage] migration copy failed: " + source, t);
            return false;
        }
        if (target.exists() && !target.delete()) {
            counts[2]++;
            tmp.delete();
            com.quanta.core.QuantaLog.e("QuantaClient",
                "[storage] migration replace failed: " + target);
            return false;
        }
        if (!tmp.renameTo(target)) {
            counts[2]++;
            tmp.delete();
            com.quanta.core.QuantaLog.e("QuantaClient",
                "[storage] migration rename failed: " + target);
            return false;
        }
        target.setLastModified(source.lastModified());
        counts[0]++;
        bytes[0] += target.length();
        return true;
    }

    public static void log(String level, String msg) {
        QuantaTelegram.SheetUi.log(level, msg);
    }

    public static void d(String msg) {
        log("DEBUG", msg);
    }

    public static void i(String msg) {
        log("INFO", msg);
    }

    public static void w(String msg) {
        log("WARN", msg);
    }

    public static void e(String msg) {
        log("ERROR", msg);
    }

    public static PyObject python(String name, Object... args) {
        return Python.getInstance().getModule("ElyxPlugins.quanta.main").callAttr(name, args);
    }

    public static String pythonString(String name, Object... args) {
        if (closed) {
            com.quanta.core.QuantaLog.i("QuantaClient",
                "pythonString " + name + " skipped: plugin closed, no Python import");
            return null;
        }
        PyObject result = python(name, args);
        if (result == null) {
            return null;
        }
        Object value = result.toJava(Object.class);
        return value == null ? null : String.valueOf(value);
    }

    public static boolean pythonBool(String name, Object... args) {
        if (closed) {
            com.quanta.core.QuantaLog.i("QuantaClient",
                "pythonBool " + name + " skipped: plugin closed, no Python import");
            return false;
        }
        PyObject result = python(name, args);
        if (result == null) {
            return false;
        }
        Object value = result.toJava(Object.class);
        return value instanceof Boolean && (Boolean) value;
    }

    public static void pluginCall(String name, Object... args) {
        if (closed) {
            com.quanta.core.QuantaLog.i("QuantaClient",
                "pluginCall " + name + " skipped: plugin closed, no Python import");
            return;
        }
        Object[] call = new Object[args.length + 1];
        call[0] = name;
        System.arraycopy(args, 0, call, 1, args.length);
        python("nativePluginCall", call);
    }

    public static int pluginInt(String name, int fallback) {
        if (closed) {
            return fallback;
        }
        try {
            PyObject result = python("nativePluginInt", name, fallback);
            Object value = result == null ? null : result.toJava(Object.class);
            return value instanceof Number ? ((Number) value).intValue() : fallback;
        } catch (Throwable t) {
            return fallback;
        }
    }

    public static boolean pluginBool(String name) {
        try {
            return pythonBool("nativePluginBool", name);
        } catch (Throwable t) {
            return false;
        }
    }

    public static String string(String key, String fallback) {
        return QuantaDexLoader.strByKey(key, fallback);
    }

    public static void bulletin(String kind, String text) {
        try {
            python("nativeBulletin", kind, text);
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaClient", "bulletin: caught Throwable", ignored);
        }
    }

    public static void bulletinUi(final String kind, final String text) {
        runUi(new Runnable() {
            public void run() {
                bulletin(kind, text);
            }
        });
    }

    public static boolean gated(String key) {
        return com.quanta.core.QuantaConfig.getPrefBoolean(key, false);
    }

    public static Object storeGet(String key) {
        return com.quanta.core.QuantaConfig.get(key);
    }

    public static void storeSet(String key, Object value) {
        Object stored = value == JSONObject.NULL ? null : value;
        if ("plugin_permissions_enabled".equals(key)) {
            com.quanta.core.QuantaConfig.setCommitted(key,
                stored == null ? null : String.valueOf(stored));
        } else {
            com.quanta.core.QuantaConfig.set(key, stored);
        }
    }

    private static ClassLoader appLoader() throws Exception {
        Class<?> loader = cls("org.telegram.messenger.ApplicationLoader");
        Object context = field(loader, "applicationContext");
        return context.getClass().getClassLoader();
    }

    private static boolean dexCall(String dex, String className, String method,
                                Class<?>[] sig, Object... args) throws Exception {
        Class<?> cls;
        try {
            cls = QuantaDexLoader.loadClass(dex, className, appLoader());
        } catch (RuntimeException t) {
            if (t.getMessage() != null
                    && t.getMessage().startsWith("dex not ready:")) {
                com.quanta.core.QuantaLog.i("QuantaClient",
                    "[dex] call deferred " + dex + " " + method
                    + " reason=not-ready");
                return false;
            }
            throw t;
        }
        if (cls == null) {
            throw new ClassNotFoundException(className);
        }
        cls.getMethod(method, sig).invoke(null, args);
        return true;
    }

    private static void applyHook(String key) {
        try {
            dexCall("hooks.dex", "com.quanta.hooks.QuantaHookSetup",
                "applyToggle", new Class<?>[]{String.class}, key);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaClient",
                "[hook_setup] applyNativeToggle failed: " + t, t);
        }
    }

    public static void marqueeSettings(Object page, int kind) {
        try {
            dexCall("hooks.dex", "com.quanta.hooks.QuantaHookSetup",
                "marqueeSettings", new Class<?>[]{Object.class, int.class},
                page, Integer.valueOf(kind));
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaClient",
                "[marquee] settings lifecycle failed kind=" + kind, t);
        }
    }

    private static void applyPills(String key) {
        com.quanta.core.QuantaLog.i("QuantaClient",
            "[PluginEngine] pill settings changed key=" + key);
        try {
            boolean applied = dexCall("plugins.dex",
                "com.quanta.others.plugins.QuantaPills",
                "pill_show_counts".equals(key) ? "countsChanged" : "settingsChanged",
                new Class<?>[0]);
            com.quanta.core.QuantaLog.i("QuantaClient",
                "[PluginEngine] pill settings "
                + (applied ? "applied" : "deferred dex-not-ready"));
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaClient",
                "[PluginEngine] pill settings apply failed: " + t, t);
        }
    }

    public static void refreshPluginList() {
        com.quanta.core.QuantaLog.i("QuantaClient",
            "[presets] plugin list refresh requested");
        try {
            boolean routed = dexCall("plugins.dex",
                "com.quanta.others.plugins.QuantaPills",
                "pluginsChanged", new Class<?>[0]);
            com.quanta.core.QuantaLog.i("QuantaClient",
                "[presets] plugin list refresh "
                + (routed ? "routed" : "deferred dex-not-ready"));
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaClient",
                "[presets] plugin list refresh failed: " + t, t);
        }
    }

    private static void forceReloadSettings() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            com.quanta.core.QuantaLog.i("QuantaClient",
                "quanta.settings: force reload queued main thread="
                    + Thread.currentThread().getName());
            post(new Runnable() {
                @Override public void run() {
                    forceReloadSettings();
                }
            });
            return;
        }
        try {
            Class<?> controller = cls(
                "com.exteragram.messenger.plugins.PluginsController");
            Object instance = call(controller, "getInstance", new Class<?>[0]);
            call(instance, "loadPluginSettings",
                new Class<?>[]{String.class}, "quanta");
            Class<?> center = cls("org.telegram.messenger.NotificationCenter");
            Object global = call(center, "getGlobalInstance", new Class<?>[0]);
            call(global, "postNotificationName",
                new Class<?>[]{int.class, Object[].class},
                field(center, "pluginSettingsRegistered"),
                new Object[]{"quanta"});
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaClient",
                "quanta.settings: force reload failed: " + t, t);
        }
    }

    public static void previewVibration(int percent) {
        try {
            int value = Math.max(0, Math.min(100, percent));
            if (value == 0) {
                return;
            }
            Class<?> loader = cls("org.telegram.messenger.ApplicationLoader");
            Context context = (Context) field(loader, "applicationContext");
            Object vibrator = context.getSystemService("vibrator");
            long duration = 10 + Math.round(value * 1.9);
            try {
                Class<?> effect = cls("android.os.VibrationEffect");
                boolean amplitudeControl = Boolean.TRUE.equals(
                    call(vibrator, "hasAmplitudeControl", new Class<?>[0]));
                int amplitude = amplitudeControl
                    ? Math.max(1, Math.round(value * 2.55f)) : -1;
                call(vibrator, "cancel", new Class<?>[0]);
                Object oneShot = call(effect, "createOneShot",
                    new Class<?>[]{long.class, int.class}, duration, amplitude);
                call(vibrator, "vibrate",
                    new Class<?>[]{cls("android.os.VibrationEffect")}, oneShot);
            } catch (Throwable ignored) {
                call(vibrator, "vibrate", new Class<?>[]{long.class}, duration);
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.d("QuantaClient",
                "quanta.settings: [vibration] preview failed strength="
                    + percent + "%: " + t);
        }
    }

    private static void syncClientApis(String key) {
        if (key != null && (key.startsWith("confirm_")
                || key.startsWith("hook_disabled_")
                || "typing_instead_sticker".equals(key)
                || "enable_gif_spoiler".equals(key))) {
            pluginCall("syncClientApis", "toggle:" + key);
        }
    }

    public static void applyToggle(String key, boolean value) {
        syncClientApis(key);
        if ("show_logs".equals(key)) {
            com.quanta.core.QuantaLog.setDebug(value);
            com.quanta.core.QuantaLog.i("QuantaClient",
                "quanta.settings: debug logging set to " + value);
        } else if ("show_restart_menu".equals(key)) {
            python("nativeRestartToggleChanged", value);
        } else if ("marquee_rows".equals(key)) {
            applyHook(key);
            forceReloadSettings();
        } else if ("plugin_presets_enabled".equals(key)) {
            refreshPluginList();
        } else if ("pill_remember_last".equals(key)
                || "pill_hide_empty".equals(key)
                || "pill_show_counts".equals(key)) {
            applyPills(key);
        } else if (!"perm_disable_access_by_default".equals(key)
                && !"perm_install_warn".equals(key)) {
            applyHook(key);
        }
    }

    public static void applyToggles(String keys, boolean value) {
        if (keys == null) {
            return;
        }
        for (String key : keys.split(",")) {
            if (key.length() > 0) {
                syncClientApis(key);
                applyHook(key);
            }
        }
    }

    public static void applySelector(String key, int value) {
        if ("pill_default_filter".equals(key)) {
            applyPills(key);
            return;
        }
        if ("in_chat_vibration".equals(key)) {
            previewVibration(value);
            try {
                QuantaEngineSequence.applyHooks();
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaClient",
                    "quanta.settings: apply hooks after vibration change failed: "
                        + t, t);
            }
        }
        applyHook(key);
    }

    public static void applyText(String key, String value) {
        if ("pinned_reactions_enabled_chats".equals(key)
                || "pinned_reactions_enabled_channels".equals(key)
                || "pinned_emojis".equals(key)
                || "context_menu_order".equals(key)
                || "context_menu_bar".equals(key)) {
            applyHook(key);
        }
    }

    static int storeInt(String key, int fallback) {
        Object value = storeGet(key);
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        if (value instanceof Boolean) {
            return (Boolean) value ? 1 : 0;
        }
        if (value instanceof String) {
            try {
                return Integer.parseInt(((String) value).trim());
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaClient", "storeInt: caught Throwable", ignored);
            }
        }
        return fallback;
    }

    public static long storeLong(String key, long fallback) {
        Object value = storeGet(key);
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        if (value instanceof Boolean) {
            return (Boolean) value ? 1 : 0;
        }
        if (value instanceof String) {
            try {
                return Long.parseLong(((String) value).trim());
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaClient", "storeLong: caught Throwable", ignored);
            }
        }
        return fallback;
    }

    public static JSONObject storeAll() {
        return com.quanta.core.QuantaConfig.snapshot();
    }

    public static void runUi(Runnable runnable) {
        post(runnable);
    }


    private static volatile int lifecycleGeneration;
    private static volatile boolean lifecycleStarted;
    private static final Object lifecycleToken = new Object();
    private static final Handler lifecycleHandler =
        new Handler(Looper.getMainLooper());
    private static final Set<Thread> lifecycleThreads =
        Collections.synchronizedSet(Collections.newSetFromMap(
            new WeakHashMap<Thread, Boolean>()));
    private static final Set<Animator> lifecycleAnimators =
        Collections.synchronizedSet(Collections.newSetFromMap(
            new WeakHashMap<Animator, Boolean>()));
    private static final Set<View> lifecycleAnimatedViews =
        Collections.synchronizedSet(Collections.newSetFromMap(
            new WeakHashMap<View, Boolean>()));
    private static final Set<Executor> lifecycleExecutors =
        Collections.synchronizedSet(Collections.newSetFromMap(
            new WeakHashMap<Executor, Boolean>()));
    private static final Map<Runnable, Map<Object, WeakReference<Runnable>>>
        lifecycleWrappers = Collections.synchronizedMap(
            new WeakHashMap<Runnable, Map<Object, WeakReference<Runnable>>>());
    private static final Map<String, List<Runnable>> lifecycleCleanups =
        Collections.synchronizedMap(new HashMap<String, List<Runnable>>());
    private static final Set<Handler> lifecycleHandlers =
        Collections.synchronizedSet(Collections.newSetFromMap(
            new WeakHashMap<Handler, Boolean>()));
    private static final Set<View> lifecycleCallbackViews =
        Collections.synchronizedSet(Collections.newSetFromMap(
            new WeakHashMap<View, Boolean>()));
    private static final Map<Object[], LoadingEntry> loadingDialogs =
        Collections.synchronizedMap(new WeakHashMap<Object[], LoadingEntry>());
    private static final Set<Object[]> dismissedLoading =
        Collections.synchronizedSet(Collections.newSetFromMap(
            new WeakHashMap<Object[], Boolean>()));
    private static final List<ListenerRestore> listenerRestores =
        Collections.synchronizedList(new ArrayList<ListenerRestore>());
    private static final List<InjectedView> injectedViews =
        Collections.synchronizedList(new ArrayList<InjectedView>());

    private static final class LoadingEntry {
        final String label;
        final int generation;
        boolean dismissed;
        Runnable finish;
        LoadingEntry(String label, int generation) {
            this.label = label;
            this.generation = generation;
        }
    }

    private static final class ListenerRestore {
        final WeakReference<View> view;
        final String label;
        WeakReference<Object> click;
        WeakReference<Object> longClick;
        final WeakReference<Object> touch;
        final WeakReference<Drawable> foreground;
        final boolean hasForeground;
        WeakReference<Object> installedClick;
        WeakReference<Object> installedLongClick;
        WeakReference<Object> installedTouch;
        WeakReference<Drawable> installedForeground;
        boolean installedMarked;
        View.OnAttachStateChangeListener detachListener;
        ListenerRestore(View view, String label, Object click, Object longClick,
                Object touch, Drawable foreground, boolean hasForeground) {
            this.view = new WeakReference<View>(view);
            this.label = label;
            this.click = new WeakReference<Object>(click);
            this.longClick = new WeakReference<Object>(longClick);
            this.touch = new WeakReference<Object>(touch);
            this.foreground = new WeakReference<Drawable>(foreground);
            this.hasForeground = hasForeground;
        }
    }

    private static final class InjectedView {
        final WeakReference<View> view;
        final WeakReference<List> clientList;
        final String label;
        InjectedView(View view, List clientList, String label) {
            this.view = new WeakReference<View>(view);
            this.clientList = new WeakReference<List>(clientList);
            this.label = label;
        }
    }

    public static int lifecycleGeneration() {
        return lifecycleGeneration;
    }

    public static boolean lifecycleCurrent(int generation) {
        return !closed && generation == lifecycleGeneration;
    }

    public static void beginLifecycle() {
        if (lifecycleStarted && !closed) {
            return;
        }
        if (closed || !listenerRestores.isEmpty() || !injectedViews.isEmpty()
                || !lifecycleCleanups.isEmpty() || !loadingDialogs.isEmpty()) {
            teardownLifecycle();
        }
        closed = false;
        lifecycleStarted = true;
        lifecycleGeneration++;
        com.quanta.core.QuantaLog.initLog();
        com.quanta.core.QuantaLog.i("QuantaClient",
            "[memory] lifecycle begin gen=" + lifecycleGeneration);
    }

    public static Runnable guarded(final Runnable action) {
        if (action == null) return null;
        final int generation = lifecycleGeneration;
        return new Runnable() {
            @Override public void run() {
                if (!lifecycleCurrent(generation)) {
                    com.quanta.core.QuantaLog.i("QuantaClient",
                        "[memory] stale callback skipped gen=" + generation
                            + " current=" + lifecycleGeneration);
                    return;
                }
                Thread current = Thread.currentThread();
                if (current != Looper.getMainLooper().getThread()) {
                    lifecycleThreads.add(current);
                }
                action.run();
            }
        };
    }

    private static final Map<Runnable, Integer> wrapperGenerations =
        Collections.synchronizedMap(new WeakHashMap<Runnable, Integer>());

    private static Runnable wrapper(Object target, Runnable action) {
        if (action == null) return null;
        synchronized (lifecycleWrappers) {
            Map<Object, WeakReference<Runnable>> byTarget =
                lifecycleWrappers.get(action);
            if (byTarget == null) {
                byTarget = Collections.synchronizedMap(
                    new WeakHashMap<Object, WeakReference<Runnable>>());
                lifecycleWrappers.put(action, byTarget);
            }
            WeakReference<Runnable> ref = byTarget.get(target);
            Runnable wrapped = ref == null ? null : ref.get();
            Integer generation = wrapped == null ? null
                : wrapperGenerations.get(wrapped);
            if (wrapped == null || generation == null
                    || generation.intValue() != lifecycleGeneration) {
                wrapped = guarded(action);
                wrapperGenerations.put(wrapped,
                    Integer.valueOf(lifecycleGeneration));
                byTarget.put(target, new WeakReference<Runnable>(wrapped));
            }
            return wrapped;
        }
    }

    public static boolean post(Runnable action) {
        return post(lifecycleHandler, action);
    }

    public static boolean post(Handler handler, Runnable action) {
        return postDelayed(handler, action, 0);
    }

    public static boolean postDelayed(Runnable action, long delayMs) {
        return postDelayed(lifecycleHandler, action, delayMs);
    }

    public static boolean postDelayed(Handler handler, Runnable action,
            long delayMs) {
        if (handler == null || action == null || closed) {
            com.quanta.core.QuantaLog.i("QuantaClient",
                "[memory] post skipped closed=" + closed
                    + " gen=" + lifecycleGeneration);
            return false;
        }
        lifecycleHandlers.add(handler);
        Runnable wrapped = wrapper(handler, action);
        handler.removeCallbacks(wrapped);
        boolean ok = handler.postAtTime(wrapped, lifecycleToken,
            android.os.SystemClock.uptimeMillis() + Math.max(0, delayMs));
        if (!ok) {
            com.quanta.core.QuantaLog.e("QuantaClient",
                "[memory] post failed gen=" + lifecycleGeneration);
        }
        return ok;
    }

    public static boolean postTeardown(Runnable action) {
        if (action == null) return false;
        boolean ok = lifecycleHandler.post(action);
        com.quanta.core.QuantaLog.i("QuantaClient",
            "[memory] teardown post ok=" + ok + " gen=" + lifecycleGeneration);
        return ok;
    }

    public static boolean removeObserverMain(final Object center,
            final Object observer, final int event, final String label) {
        if (center == null || observer == null) return false;
        if (Looper.myLooper() != Looper.getMainLooper()) {
            boolean ok = postTeardown(new Runnable() {
                @Override public void run() {
                    removeObserverMain(center, observer, event, label);
                }
            });
            com.quanta.core.QuantaLog.i("QuantaClient",
                "[memory] " + label + " observer remove posted to main thread ok=" + ok);
            return ok;
        }
        try {
            Class<?> delegate = cls(
                "org.telegram.messenger.NotificationCenter$NotificationCenterDelegate");
            call(center, "removeObserver",
                new Class<?>[]{delegate, int.class}, observer, event);
            com.quanta.core.QuantaLog.i("QuantaClient",
                "[memory] " + label + " observer removed");
            return true;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaClient",
                "[memory] " + label + " observer remove failed", t);
            return false;
        }
    }

    public static boolean postView(View view, Runnable action) {
        return postViewDelayed(view, action, 0);
    }

    public static boolean postViewDelayed(View view, Runnable action,
            long delayMs) {
        if (view == null || action == null || closed) {
            com.quanta.core.QuantaLog.i("QuantaClient",
                "[memory] view post skipped closed=" + closed);
            return false;
        }
        lifecycleCallbackViews.add(view);
        Runnable wrapped = wrapper(view, action);
        view.removeCallbacks(wrapped);
        boolean ok = delayMs <= 0 ? view.post(wrapped)
            : view.postDelayed(wrapped, delayMs);
        if (!ok) {
            com.quanta.core.QuantaLog.e("QuantaClient",
                "[memory] view post failed gen=" + lifecycleGeneration);
        }
        return ok;
    }

    public static boolean postViewAnimation(View view, Runnable action) {
        if (view == null || action == null || closed) {
            com.quanta.core.QuantaLog.i("QuantaClient",
                "[memory] view animation post skipped closed=" + closed);
            return false;
        }
        lifecycleCallbackViews.add(view);
        view.postOnAnimation(wrapper(view, action));
        return true;
    }

    public static void removeCallbacks(Handler handler, Runnable action) {
        if (handler == null || action == null) return;
        handler.removeCallbacks(action);
        Map<Object, WeakReference<Runnable>> byTarget;
        synchronized (lifecycleWrappers) {
            byTarget = lifecycleWrappers.get(action);
        }
        WeakReference<Runnable> ref = byTarget == null ? null
            : byTarget.get(handler);
        Runnable wrapped = ref == null ? null : ref.get();
        if (wrapped != null) handler.removeCallbacks(wrapped);
    }

    public static void removeViewCallbacks(View view, Runnable action) {
        if (view == null || action == null) return;
        view.removeCallbacks(action);
        Map<Object, WeakReference<Runnable>> byTarget;
        synchronized (lifecycleWrappers) {
            byTarget = lifecycleWrappers.get(action);
        }
        WeakReference<Runnable> ref = byTarget == null ? null
            : byTarget.get(view);
        Runnable wrapped = ref == null ? null : ref.get();
        if (wrapped != null) view.removeCallbacks(wrapped);
    }

    public static Thread newThread(Runnable action) {
        return newThread(action, "quanta");
    }

    public static Thread newThread(Runnable action, String label) {
        Thread thread = new Thread(guarded(action),
            label == null ? "quanta" : label);
        lifecycleThreads.add(thread);
        return thread;
    }

    public static void trackExecutor(Executor executor) {
        if (executor != null) lifecycleExecutors.add(executor);
    }

    public static void execute(Executor executor, Runnable action) {
        if (executor == null || action == null || closed) {
            com.quanta.core.QuantaLog.i("QuantaClient",
                "[memory] executor work skipped closed=" + closed);
            return;
        }
        trackExecutor(executor);
        executor.execute(guarded(action));
    }

    public static Future<?> submit(ExecutorService executor, Runnable action) {
        if (executor == null || action == null || closed) {
            com.quanta.core.QuantaLog.i("QuantaClient",
                "[memory] executor submit skipped closed=" + closed);
            return null;
        }
        trackExecutor(executor);
        return executor.submit(guarded(action));
    }

    public static <T> Future<T> submit(ExecutorService executor,
            final Callable<T> action) {
        if (executor == null || action == null || closed) {
            com.quanta.core.QuantaLog.i("QuantaClient",
                "[memory] executor submit skipped closed=" + closed);
            return null;
        }
        trackExecutor(executor);
        final int generation = lifecycleGeneration;
        return executor.submit(new Callable<T>() {
            @Override public T call() throws Exception {
                if (!lifecycleCurrent(generation)) {
                    com.quanta.core.QuantaLog.i("QuantaClient",
                        "[memory] stale executor work skipped gen=" + generation);
                    return null;
                }
                return action.call();
            }
        });
    }

    public static <T> Future<T> submit(
            CompletionService<T> completion, final Callable<T> action) {
        if (completion == null || action == null || closed) {
            com.quanta.core.QuantaLog.i("QuantaClient",
                "[memory] completion submit skipped closed=" + closed);
            return null;
        }
        final int generation = lifecycleGeneration;
        return completion.submit(new Callable<T>() {
            @Override public T call() throws Exception {
                if (!lifecycleCurrent(generation)) {
                    com.quanta.core.QuantaLog.i("QuantaClient",
                        "[memory] stale completion work skipped gen=" + generation);
                    return null;
                }
                return action.call();
            }
        });
    }

    public static ValueAnimator valueAnimator(float... values) {
        ValueAnimator animator = ValueAnimator.ofFloat(values);
        lifecycleAnimators.add(animator);
        return animator;
    }

    public static ValueAnimator valueAnimatorInt(int... values) {
        ValueAnimator animator = ValueAnimator.ofInt(values);
        lifecycleAnimators.add(animator);
        return animator;
    }

    public static ObjectAnimator objectAnimator(Object target, String property,
            float... values) {
        ObjectAnimator animator = ObjectAnimator.ofFloat(target, property, values);
        lifecycleAnimators.add(animator);
        return animator;
    }

    public static <T> ObjectAnimator objectAnimator(T target,
            android.util.Property<T, Float> property, float... values) {
        ObjectAnimator animator = ObjectAnimator.ofFloat(target, property,
            values);
        lifecycleAnimators.add(animator);
        return animator;
    }

    public static ViewPropertyAnimator animate(View view) {
        if (view != null) lifecycleAnimatedViews.add(view);
        return view == null ? null : view.animate();
    }

    private static volatile Method listenerInfoMethod;
    private static final Map<String, Field> listenerFields =
        new HashMap<String, Field>();

    private static Object listenerValue(View view, String fieldName) {
        try {
            Method getInfo = listenerInfoMethod;
            if (getInfo == null) {
                getInfo = View.class.getDeclaredMethod("getListenerInfo");
                getInfo.setAccessible(true);
                listenerInfoMethod = getInfo;
            }
            Object info = getInfo.invoke(view);
            if (info == null) return null;
            Field field;
            synchronized (listenerFields) {
                field = listenerFields.get(fieldName);
                if (field == null) {
                    field = info.getClass().getDeclaredField(fieldName);
                    field.setAccessible(true);
                    listenerFields.put(fieldName, field);
                }
            }
            return field.get(info);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaClient",
                "[memory] listener capture failed " + fieldName, t);
            return null;
        }
    }

    private static boolean quantaListener(Object listener) {
        if (listener == null) return false;
        Class<?> cls = listener.getClass();
        while (cls != null) {
            if (cls.getName().startsWith("com.quanta.")) return true;
            cls = cls.getEnclosingClass();
        }
        return false;
    }

    public static void captureListeners(View view, String label) {
        if (view == null) return;
        synchronized (listenerRestores) {
            for (int i = listenerRestores.size() - 1; i >= 0; i--) {
                ListenerRestore old = listenerRestores.get(i);
                if (old.view.get() == null) {
                    listenerRestores.remove(i);
                } else if (old.view.get() == view) {
                    return;
                }
            }
            Object click = listenerValue(view, "mOnClickListener");
            Object longClick = listenerValue(view, "mOnLongClickListener");
            Object touch = listenerValue(view, "mOnTouchListener");
            final ListenerRestore restore = new ListenerRestore(view, label,
                quantaListener(click) ? null : click,
                quantaListener(longClick) ? null : longClick,
                quantaListener(touch) ? null : touch,
                view.getForeground(), true);
            restore.detachListener = new View.OnAttachStateChangeListener() {
                public void onViewAttachedToWindow(View v) {
                }
                public void onViewDetachedFromWindow(View v) {
                    if (restoreListeners(v)) {
                        com.quanta.core.QuantaLog.i("QuantaClient",
                            "[memory] client listeners restored on detach label="
                                + label);
                    }
                }
            };
            view.addOnAttachStateChangeListener(restore.detachListener);
            listenerRestores.add(restore);
        }
    }

    public static void rememberOriginalListener(View view, Object listener,
            boolean longClick) {
        if (view == null || listener == null || quantaListener(listener)) return;
        captureListeners(view, "forward-button");
        synchronized (listenerRestores) {
            for (ListenerRestore restore : listenerRestores) {
                if (restore.view.get() == view) {
                    if (longClick) {
                        restore.longClick = new WeakReference<Object>(listener);
                    } else {
                        restore.click = new WeakReference<Object>(listener);
                    }
                    break;
                }
            }
        }
    }

    public static Object originalListener(View view, boolean longClick) {
        if (view == null) return null;
        synchronized (listenerRestores) {
            for (ListenerRestore restore : listenerRestores) {
                if (restore.view.get() == view) {
                    return longClick ? restore.longClick.get()
                        : restore.click.get();
                }
            }
        }
        return null;
    }

    public static void markListenersInstalled(View view) {
        if (view == null) return;
        synchronized (listenerRestores) {
            for (ListenerRestore restore : listenerRestores) {
                if (restore.view.get() == view) {
                    restore.installedClick = new WeakReference<Object>(
                        listenerValue(view, "mOnClickListener"));
                    restore.installedLongClick = new WeakReference<Object>(
                        listenerValue(view, "mOnLongClickListener"));
                    restore.installedTouch = new WeakReference<Object>(
                        listenerValue(view, "mOnTouchListener"));
                    restore.installedForeground =
                        new WeakReference<Drawable>(view.getForeground());
                    restore.installedMarked = true;
                    com.quanta.core.QuantaLog.i("QuantaClient",
                        "[memory] client listeners marked installed label="
                            + restore.label);
                    return;
                }
            }
        }
        com.quanta.core.QuantaLog.i("QuantaClient",
            "[memory] client listeners mark skipped, no capture");
    }

    public static boolean quantaListenersInstalled(View view) {
        return view != null
            && quantaListener(listenerValue(view, "mOnLongClickListener"))
            && quantaListener(listenerValue(view, "mOnTouchListener"));
    }

    public static boolean restoreListeners(View view) {
        if (view == null) return false;
        ListenerRestore restore = null;
        synchronized (listenerRestores) {
            for (int i = listenerRestores.size() - 1; i >= 0; i--) {
                if (listenerRestores.get(i).view.get() == view) {
                    restore = listenerRestores.remove(i);
                    break;
                }
            }
        }
        if (restore == null) return false;
        return restoreListeners(view, restore);
    }

    private static boolean restoreListeners(View view, ListenerRestore restore) {
        int restored = 0;
        int skipped = 0;
        try {
            if (restore.detachListener != null) {
                view.removeOnAttachStateChangeListener(restore.detachListener);
                restore.detachListener = null;
            }
            Object currentClick = listenerValue(view, "mOnClickListener");
            Object installedClick = restore.installedClick == null ? null
                : restore.installedClick.get();
            if (restore.installedMarked && currentClick == installedClick
                    && currentClick != restore.click.get()) {
                view.setOnClickListener(
                    (View.OnClickListener) restore.click.get());
                restored++;
            } else if (currentClick != restore.click.get()) {
                skipped++;
            }
            Object currentLong = listenerValue(view, "mOnLongClickListener");
            Object installedLong = restore.installedLongClick == null ? null
                : restore.installedLongClick.get();
            if (restore.installedMarked && currentLong == installedLong
                    && currentLong != restore.longClick.get()) {
                view.setOnLongClickListener(
                    (View.OnLongClickListener) restore.longClick.get());
                restored++;
            } else if (currentLong != restore.longClick.get()) {
                skipped++;
            }
            Object currentTouch = listenerValue(view, "mOnTouchListener");
            Object installedTouch = restore.installedTouch == null ? null
                : restore.installedTouch.get();
            if (restore.installedMarked && currentTouch == installedTouch
                    && currentTouch != restore.touch.get()) {
                view.setOnTouchListener(
                    (View.OnTouchListener) restore.touch.get());
                restored++;
            } else if (currentTouch != restore.touch.get()) {
                skipped++;
            }
            if (restore.hasForeground) {
                Drawable installedForeground = restore.installedForeground == null
                    ? null : restore.installedForeground.get();
                if (restore.installedMarked
                        && view.getForeground() == installedForeground
                        && installedForeground != restore.foreground.get()) {
                    view.setForeground(restore.foreground.get());
                    restored++;
                } else if (view.getForeground() != restore.foreground.get()) {
                    skipped++;
                }
            }
            com.quanta.core.QuantaLog.i("QuantaClient",
                "[memory] client listeners restored label=" + restore.label
                    + " restored=" + restored + " clientReplacedSkipped=" + skipped);
            return true;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaClient",
                "[memory] client listener restore failed label=" + restore.label, t);
            return false;
        }
    }

    public static void registerInjectedView(View view, List clientList,
            String label) {
        if (view == null) return;
        synchronized (injectedViews) {
            for (int i = injectedViews.size() - 1; i >= 0; i--) {
                View old = injectedViews.get(i).view.get();
                if (old == null) injectedViews.remove(i);
                else if (old == view) return;
            }
            injectedViews.add(new InjectedView(view, clientList, label));
        }
        com.quanta.core.QuantaLog.i("QuantaClient",
            "[memory] injected view registered label=" + label
                + " count=" + injectedViews.size());
    }

    public static void registerCleanup(String label, Runnable action) {
        if (label == null || action == null) return;
        int count;
        synchronized (lifecycleCleanups) {
            List<Runnable> list = lifecycleCleanups.get(label);
            if (list == null) {
                list = new ArrayList<Runnable>();
                lifecycleCleanups.put(label, list);
            }
            if (!list.contains(action)) list.add(action);
            count = 0;
            for (List<Runnable> value : lifecycleCleanups.values()) {
                count += value.size();
            }
        }
        com.quanta.core.QuantaLog.i("QuantaClient",
            "[memory] cleanup registered label=" + label + " count=" + count);
    }

    public static void teardownLifecycle() {
        int generation = ++lifecycleGeneration;
        closed = true;
        lifecycleStarted = false;
        lifecycleHandler.removeCallbacksAndMessages(lifecycleToken);
        synchronized (lifecycleHandlers) {
            for (Handler handler : new ArrayList<Handler>(lifecycleHandlers)) {
                try { handler.removeCallbacksAndMessages(lifecycleToken); }
                catch (Throwable ignored) { }
            }
            lifecycleHandlers.clear();
        }
        synchronized (lifecycleWrappers) {
            for (Map<Object, WeakReference<Runnable>> byTarget
                    : lifecycleWrappers.values()) {
                for (Map.Entry<Object, WeakReference<Runnable>> entry
                        : byTarget.entrySet()) {
                    Runnable wrapped = entry.getValue() == null ? null
                        : entry.getValue().get();
                    if (wrapped == null) continue;
                    try {
                        if (entry.getKey() instanceof View) {
                            ((View) entry.getKey()).removeCallbacks(wrapped);
                        } else if (entry.getKey() instanceof Handler) {
                            ((Handler) entry.getKey()).removeCallbacks(wrapped);
                        }
                    } catch (Throwable ignored) { }
                }
            }
        }
        lifecycleCallbackViews.clear();
        dismissAllLoading();
        int cleanups = 0;
        List<Runnable> cleanupCopy = new ArrayList<Runnable>();
        synchronized (lifecycleCleanups) {
            for (List<Runnable> list : lifecycleCleanups.values()) {
                cleanupCopy.addAll(list);
            }
            lifecycleCleanups.clear();
        }
        for (Runnable cleanup : cleanupCopy) {
            try {
                cleanup.run();
                cleanups++;
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaClient",
                    "[memory] cleanup failed gen=" + generation, t);
            }
        }
        int restored = 0;
        List<ListenerRestore> restoreCopy;
        synchronized (listenerRestores) {
            restoreCopy = new ArrayList<ListenerRestore>(listenerRestores);
            listenerRestores.clear();
        }
        for (ListenerRestore restore : restoreCopy) {
            View view = restore.view.get();
            if (view != null && restoreListeners(view, restore)) restored++;
        }
        int removedViews = 0;
        List<InjectedView> injectedCopy;
        synchronized (injectedViews) {
            injectedCopy = new ArrayList<InjectedView>(injectedViews);
            injectedViews.clear();
        }
        for (InjectedView injected : injectedCopy) {
            View view = injected.view.get();
            if (view == null) continue;
            try {
                view.setOnClickListener(null);
                view.setOnLongClickListener(null);
                view.setOnTouchListener(null);
                ViewParent parent = view.getParent();
                if (parent instanceof ViewGroup) {
                    ((ViewGroup) parent).removeView(view);
                }
                List clientList = injected.clientList.get();
                if (clientList != null) clientList.remove(view);
                removedViews++;
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e("QuantaClient",
                    "[memory] injected view removal failed label="
                        + injected.label, t);
            }
        }
        int animators = 0;
        synchronized (lifecycleAnimators) {
            for (Animator animator : new ArrayList<Animator>(lifecycleAnimators)) {
                try { animator.cancel(); animators++; }
                catch (Throwable t) {
                    com.quanta.core.QuantaLog.e("QuantaClient",
                        "[memory] animator cancel failed", t);
                }
            }
            lifecycleAnimators.clear();
        }
        synchronized (lifecycleAnimatedViews) {
            for (View view : new ArrayList<View>(lifecycleAnimatedViews)) {
                try { view.animate().cancel(); animators++; }
                catch (Throwable t) {
                    com.quanta.core.QuantaLog.e("QuantaClient",
                        "[memory] view animator cancel failed", t);
                }
            }
            lifecycleAnimatedViews.clear();
        }
        int executors = 0;
        synchronized (lifecycleExecutors) {
            for (Executor executor : new ArrayList<Executor>(lifecycleExecutors)) {
                try {
                    if (executor instanceof ThreadPoolExecutor) {
                        ThreadPoolExecutor pool = (ThreadPoolExecutor) executor;
                        int queued = pool.getQueue().size();
                        int active = pool.getActiveCount();
                        pool.getQueue().clear();
                        pool.purge();
                        com.quanta.core.QuantaLog.i("QuantaClient",
                            "[memory] executor queue cleared queued=" + queued
                                + " active=" + active
                                + " activeInterrupt=lifecycle-threads");
                    }
                    executors++;
                } catch (Throwable t) {
                    com.quanta.core.QuantaLog.e("QuantaClient",
                        "[memory] executor teardown failed", t);
                }
            }
            lifecycleExecutors.clear();
        }
        int threads = 0;
        synchronized (lifecycleThreads) {
            for (Thread thread : new ArrayList<Thread>(lifecycleThreads)) {
                if (thread.isAlive() && thread != Thread.currentThread()) {
                    thread.interrupt();
                    threads++;
                }
            }
            lifecycleThreads.clear();
        }
        synchronized (lifecycleWrappers) {
            lifecycleWrappers.clear();
            wrapperGenerations.clear();
        }
        clearPermScanListeners();
        com.quanta.core.QuantaLog.i("QuantaClient",
            "[memory] lifecycle teardown gen=" + generation
                + " cleanups=" + cleanups + " restored=" + restored
                + " removedViews=" + removedViews + " animators=" + animators
                + " executors=" + executors + " threadsInterrupted=" + threads);
        com.quanta.core.QuantaLog.stopFlusher();
    }

    private static final Map<String, Runnable> permScanListeners =
        new java.util.concurrent.ConcurrentHashMap<String, Runnable>();

    public static void registerPermScanListener(String pid, Runnable listener) {
        if (pid != null && listener != null) {
            permScanListeners.put(pid, listener);
            i("[permv2] scan listener registered " + pid);
        }
    }

    public static void unregisterPermScanListener(String pid) {
        if (pid != null) {
            permScanListeners.remove(pid);
        }
    }

    public static void clearPermScanListeners() {
        int count = permScanListeners.size();
        permScanListeners.clear();
        i("[memory] perm scan listeners cleared count=" + count);
    }

    public static void notifyPermScanDone(final String pid, String state) {
        final Runnable listener = pid == null ? null : permScanListeners.get(pid);
        if (listener != null || (!"result".equals(state)
                && !"skipped".equals(state))) {
            i("[permv2] scan done notify " + pid + " state=" + state
                + " listener=" + (listener != null));
        }
        if (listener != null) {
            runUi(listener);
        }
    }

    public static Object[] showLoading(final Context preferred, final String label) {
        final Object[] loading = new Object[1];
        final LoadingEntry entry = new LoadingEntry(label, lifecycleGeneration);
        if (closed) {
            entry.dismissed = true;
            dismissedLoading.add(loading);
            i("[loading] " + label + " show rejected closed");
            return loading;
        }
        synchronized (loadingDialogs) {
            loadingDialogs.put(loading, entry);
        }
        i("[loading] " + label + " registered gen=" + entry.generation
            + " count=" + loadingDialogs.size());
        runUi(new Runnable() {
            public void run() {
                synchronized (loadingDialogs) {
                    if (entry.dismissed || loadingDialogs.get(loading) != entry) {
                        i("[loading] " + label + " show stale skipped");
                        return;
                    }
                }
                try {
                    Context context = preferred;
                    while (context instanceof ContextWrapper
                            && !(context instanceof Activity)) {
                        context = ((ContextWrapper) context).getBaseContext();
                    }
                    if (!(context instanceof Activity)
                            || ((Activity) context).isFinishing()
                            || ((Activity) context).isDestroyed()) {
                        Class<?> launch = cls("org.telegram.ui.LaunchActivity");
                        Object activity = field(launch, "instance");
                        context = activity instanceof Context
                            ? (Context) activity : null;
                    }
                    if (!(context instanceof Activity)
                            || ((Activity) context).isFinishing()
                            || ((Activity) context).isDestroyed()) {
                        throw new IllegalStateException("no activity context");
                    }
                    Class<?> dialogClass = cls(
                        "org.telegram.ui.ActionBar.AlertDialog");
                    Object dialog = dialogClass.getConstructor(Context.class, int.class)
                        .newInstance(context, 3);
                    loading[0] = dialog;
                    for (String method : new String[]{"setCanCancel",
                            "setCancelable", "setCanceledOnTouchOutside"}) {
                        try {
                            dialogClass.getMethod(method, boolean.class)
                                .invoke(dialog, false);
                        } catch (Throwable ignored) {
                            i("[loading] " + label + " " + method
                                + " unavailable: " + ignored);
                        }
                    }
                    synchronized (loadingDialogs) {
                        if (entry.dismissed || loadingDialogs.get(loading) != entry) {
                            loading[0] = null;
                            i("[loading] " + label + " show cancelled before display");
                            return;
                        }
                    }
                    dialogClass.getMethod("show").invoke(dialog);
                    i("[loading] " + label + " shown style=3");
                } catch (Throwable t) {
                    i("[loading] " + label + " unavailable: " + t);
                }
            }
        });
        return loading;
    }

    public static void dismissLoading(final Object[] loading, final String label,
            final Runnable action) {
        LoadingEntry entry;
        synchronized (loadingDialogs) {
            entry = loading == null ? null : loadingDialogs.get(loading);
            if (entry != null && entry.finish == null) entry.finish = action;
        }
        if (entry == null || !lifecycleCurrent(entry.generation)) {
            i("[loading] " + label + " dismiss stale, teardown-safe dismiss");
            postTeardown(new Runnable() {
                public void run() {
                    dismissLoadingNow(loading, label, action);
                }
            });
            return;
        }
        runUi(new Runnable() {
            public void run() {
                dismissLoadingNow(loading, label, action);
            }
        });
    }

    public static void dismissLoadingNow(Object[] loading, String label, Runnable action) {
        LoadingEntry entry;
        synchronized (loadingDialogs) {
            if (loading != null && dismissedLoading.contains(loading)) {
                i("[loading] " + label + " dismiss duplicate skipped");
                return;
            }
            if (loading != null) dismissedLoading.add(loading);
            entry = loading == null ? null : loadingDialogs.remove(loading);
            if (entry != null) {
                entry.dismissed = true;
                if (action == null) action = entry.finish;
            }
        }
        try {
            if (loading != null && loading[0] != null) {
                Object dialog = loading[0];
                loading[0] = null;
                dialog.getClass().getMethod("dismiss").invoke(dialog);
                i("[loading] " + label + " dismissed");
            } else {
                i("[loading] " + label + " dismiss no dialog");
            }
        } catch (Throwable t) {
            i("[loading] " + label + " dismiss unavailable: " + t);
        }
        if (action != null) {
            try {
                action.run();
            } catch (Throwable t) {
                e("[loading] " + label + " finish action failed: " + t);
            }
        }
    }

    public static void dismissAllLoading() {
        java.util.List<java.util.Map.Entry<Object[], LoadingEntry>> copy;
        synchronized (loadingDialogs) {
            copy = new ArrayList<java.util.Map.Entry<Object[], LoadingEntry>>(
                loadingDialogs.entrySet());
        }
        if (copy.isEmpty()) return;
        i("[loading] teardown dismiss start count=" + copy.size());
        for (java.util.Map.Entry<Object[], LoadingEntry> item : copy) {
            final Object[] loading = item.getKey();
            final LoadingEntry entry = item.getValue();
            postTeardown(new Runnable() {
                public void run() {
                    dismissLoadingNow(loading, entry.label, entry.finish);
                }
            });
        }
    }

    public static Context context() {
        try {
            Class<?> loader = Class.forName("org.telegram.messenger.ApplicationLoader");
            Object value = loader.getField("applicationContext").get(null);
            return value instanceof Context ? (Context) value : null;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaClient", "context: caught Throwable", t);
            return null;
        }
    }

    public static Class<?> cls(String name) throws Exception {
        return Class.forName(name);
    }

    public static final Object proxyUnhandled = new Object();

    public static Object proxyObjectMethod(Object proxy, Method method, Object[] args) {
        String name = method.getName();
        if ("equals".equals(name)) {
            return Boolean.valueOf(args != null && args.length > 0 && proxy == args[0]);
        }
        if ("hashCode".equals(name)) {
            return Integer.valueOf(System.identityHashCode(proxy));
        }
        if ("toString".equals(name)) {
            return "QuantaProxy";
        }
        return proxyUnhandled;
    }

    public static Object proxyDefault(Method method) {
        Class<?> type = method.getReturnType();
        if (type == boolean.class) return Boolean.FALSE;
        if (type == int.class) return Integer.valueOf(0);
        if (type == long.class) return Long.valueOf(0L);
        if (type == float.class) return Float.valueOf(0f);
        if (type == double.class) return Double.valueOf(0d);
        if (type == short.class) return Short.valueOf((short) 0);
        if (type == byte.class) return Byte.valueOf((byte) 0);
        if (type == char.class) return Character.valueOf((char) 0);
        return null;
    }


    public static HttpURLConnection open(String url) throws Exception {
        Proxy proxy = socksProxy();
        if (proxy == null) {
            return (HttpURLConnection) new URL(url).openConnection();
        }
        return new SocksConnection(new URL(url), proxyAddressValue, proxyPortValue,
            proxyUserValue, proxyPasswordValue);
    }

    private static volatile boolean proxyResolved;
    private static volatile boolean proxyBroken;
    private static Field currentProxyField;
    private static Method proxyEnabledMethod;
    private static Method globalSettingsMethod;
    private static Method prefsBooleanMethod;
    private static Field proxySettingsField;
    private static Method proxyTypeMethod;
    private static Method proxyAddressMethod;
    private static Method proxyPortMethod;
    private static Method proxyUserMethod;
    private static Method proxyPasswordMethod;
    private static volatile String proxyAddressValue;
    private static volatile int proxyPortValue;
    private static volatile String proxyUserValue;
    private static volatile String proxyPasswordValue;
    private static volatile String proxyLoggedKey;
    private static volatile String networkState = "direct";

    public static String networkState() {
        socksProxy();
        return networkState;
    }

    private static Proxy socksProxy() {
        try {
            if (proxyBroken) {
                networkState = "direct (proxy lookup unavailable)";
                return null;
            }
            if (!proxyResolved) {
                resolveProxyHandles();
                if (proxyBroken) {
                    networkState = "direct (proxy lookup unavailable)";
                    return null;
                }
            }
            if (!proxyEnabled()) {
                networkState = "direct";
                return null;
            }
            Object current = currentProxyField.get(null);
            if (current == null) {
                networkState = "direct";
                return null;
            }
            String address;
            int port;
            String user;
            String password;
            Object settings = proxySettingsField.get(current);
            if (settings == null) {
                networkState = "direct";
                return null;
            }
            Object type = proxyTypeMethod.invoke(settings);
            if (type == null || !"SOCKS5".equals(String.valueOf(type))) {
                networkState = "direct (" + String.valueOf(type) + " proxy ignored)";
                return null;
            }
            address = (String) proxyAddressMethod.invoke(settings);
            port = ((Number) proxyPortMethod.invoke(settings)).intValue();
            user = (String) proxyUserMethod.invoke(settings);
            password = (String) proxyPasswordMethod.invoke(settings);
            if (address == null || address.length() == 0 || port < 1 || port > 65535) {
                networkState = "direct";
                return null;
            }
            proxyAddressValue = address;
            proxyPortValue = port;
            proxyUserValue = user;
            proxyPasswordValue = password;
            boolean local = "127.0.0.1".equals(address)
                || "localhost".equalsIgnoreCase(address) || "::1".equals(address);
            networkState = "via SOCKS5 proxy" + (local ? " (local)" : "");
            String key = address + ":" + port;
            if (!key.equals(proxyLoggedKey)) {
                proxyLoggedKey = key;
                i("[net] via SOCKS5 proxy" + (local ? " (local)" : ""));
            }
            return new Proxy(Proxy.Type.SOCKS,
                InetSocketAddress.createUnresolved(address, port));
        } catch (Throwable t) {
            networkState = "direct (proxy lookup failed)";
            return null;
        }
    }

    private static synchronized void resolveProxyHandles() {
        if (proxyResolved || proxyBroken) {
            return;
        }
        try {
            Class<?> shared = Class.forName("org.telegram.messenger.SharedConfig");
            currentProxyField = shared.getField("currentProxy");
            try {
                proxyEnabledMethod = shared.getMethod("isProxyEnabled");
            } catch (Throwable ignored) {
                Class<?> messages = Class.forName("org.telegram.messenger.MessagesController");
                globalSettingsMethod = messages.getMethod("getGlobalMainSettings");
                prefsBooleanMethod = Class.forName("android.content.SharedPreferences")
                    .getMethod("getBoolean", String.class, boolean.class);
            }
            Class<?> info = Class.forName("org.telegram.messenger.SharedConfig$ProxyInfo");
            proxySettingsField = info.getField("settings");
            Class<?> settings = Class.forName("org.telegram.utils.proxy.ProxySettings");
            proxyTypeMethod = settings.getMethod("getType");
            proxyAddressMethod = settings.getMethod("getAddress");
            proxyPortMethod = settings.getMethod("getPort");
            proxyUserMethod = settings.getMethod("getUser");
            proxyPasswordMethod = settings.getMethod("getPassword");
            proxyResolved = true;
        } catch (Throwable t) {
            proxyBroken = true;
            i("[net] proxy lookup unavailable, direct connections");
        }
    }

    private static boolean proxyEnabled() throws Exception {
        if (proxyEnabledMethod != null) {
            return Boolean.TRUE.equals(proxyEnabledMethod.invoke(null));
        }
        Object prefs = globalSettingsMethod.invoke(null);
        if (prefs == null) {
            return false;
        }
        return Boolean.TRUE.equals(prefsBooleanMethod.invoke(prefs, "proxy_enabled", false));
    }


    static class SocksConnection extends HttpURLConnection {
        private final String proxyAddress;
        private final int proxyPort;
        private final String proxyUser;
        private final String proxyPassword;
        private final ByteArrayOutputStream body = new ByteArrayOutputStream();
        private final Map<String, String> headers = new HashMap<>();
        private Socket socket;
        private InputStream input;
        private boolean sent;

        SocksConnection(URL url, String proxyAddress, int proxyPort, String proxyUser, String proxyPassword) {
            super(url);
            this.proxyAddress = proxyAddress;
            this.proxyPort = proxyPort;
            this.proxyUser = proxyUser;
            this.proxyPassword = proxyPassword;
        }

        @Override
        public void connect() throws IOException {
            if (connected) {
                return;
            }
            int timeout = getConnectTimeout() > 0 ? getConnectTimeout() : 30000;
            socket = new Socket();
            socket.connect(new InetSocketAddress(proxyAddress, proxyPort), timeout);
            socket.setSoTimeout(getReadTimeout() > 0 ? getReadTimeout() : 30000);
            InputStream in = socket.getInputStream();
            OutputStream out = socket.getOutputStream();
            boolean auth = proxyUser != null && proxyUser.length() > 0;
            out.write(auth ? new byte[]{5, 2, 0, 2} : new byte[]{5, 1, 0});
            out.flush();
            byte[] greeting = readFully(in, 2);
            if (greeting[0] != 5) {
                throw new IOException("SOCKS5 proxy greeting failed");
            }
            if (greeting[1] == 2) {
                byte[] user = (proxyUser == null ? "" : proxyUser).getBytes("UTF-8");
                byte[] pass = (proxyPassword == null ? "" : proxyPassword).getBytes("UTF-8");
                ByteArrayOutputStream authBytes = new ByteArrayOutputStream();
                authBytes.write(1);
                authBytes.write(user.length);
                authBytes.write(user);
                authBytes.write(pass.length);
                authBytes.write(pass);
                out.write(authBytes.toByteArray());
                out.flush();
                byte[] authReply = readFully(in, 2);
                if (authReply[1] != 0) {
                    throw new IOException("SOCKS5 proxy authentication failed");
                }
            } else if (greeting[1] != 0) {
                throw new IOException("SOCKS5 proxy has no acceptable auth method");
            }
            String authority = url.getHost();
            int port = url.getPort() > 0 ? url.getPort() : url.getDefaultPort();
            byte[] authorityBytes = authority.getBytes("UTF-8");
            ByteArrayOutputStream request = new ByteArrayOutputStream();
            request.write(new byte[]{5, 1, 0, 3, (byte) authorityBytes.length});
            request.write(authorityBytes);
            request.write((port >> 8) & 0xff);
            request.write(port & 0xff);
            out.write(request.toByteArray());
            out.flush();
            byte[] reply = readFully(in, 4);
            if (reply[1] != 0) {
                throw new IOException("SOCKS5 proxy connect failed: " + (reply[1] & 0xff));
            }
            int boundLength;
            if (reply[3] == 1) {
                boundLength = 4;
            } else if (reply[3] == 3) {
                boundLength = readFully(in, 1)[0] & 0xff;
            } else if (reply[3] == 4) {
                boundLength = 16;
            } else {
                throw new IOException("SOCKS5 proxy reply invalid");
            }
            readFully(in, boundLength + 2);
            if ("https".equalsIgnoreCase(url.getProtocol())) {
                SSLSocket ssl = (SSLSocket) ((SSLSocketFactory) SSLSocketFactory.getDefault())
                    .createSocket(socket, authority, port, true);
                ssl.setSoTimeout(socket.getSoTimeout());
                ssl.startHandshake();
                if (!HttpsURLConnection.getDefaultHostnameVerifier()
                        .verify(authority, ssl.getSession())) {
                    throw new SSLPeerUnverifiedException("Hostname verification failed: " + authority);
                }
                socket = ssl;
            }
            connected = true;
        }

        private static byte[] readFully(InputStream in, int length) throws IOException {
            byte[] data = new byte[length];
            int offset = 0;
            while (offset < length) {
                int read = in.read(data, offset, length - offset);
                if (read < 0) {
                    throw new IOException("SOCKS5 proxy closed connection");
                }
                offset += read;
            }
            return data;
        }

        @Override
        public OutputStream getOutputStream() {
            return body;
        }

        private void send() throws IOException {
            if (sent) {
                return;
            }
            sent = true;
            Map<String, List<String>> properties = getRequestProperties();
            connect();
            String path = url.getFile();
            if (path == null || path.length() == 0) {
                path = "/";
            }
            StringBuilder head = new StringBuilder();
            head.append(getRequestMethod()).append(' ').append(path).append(" HTTP/1.1\r\n");
            head.append("Host: ").append(url.getHost());
            if (url.getPort() > 0) {
                head.append(':').append(url.getPort());
            }
            head.append("\r\nConnection: close\r\n");
            for (Map.Entry<String, List<String>> entry : properties.entrySet()) {
                for (String value : entry.getValue()) {
                    head.append(entry.getKey()).append(": ").append(value).append("\r\n");
                }
            }
            byte[] payload = body.toByteArray();
            if (getDoOutput() || payload.length > 0) {
                head.append("Content-Length: ").append(payload.length).append("\r\n");
            }
            head.append("\r\n");
            OutputStream out = socket.getOutputStream();
            out.write(head.toString().getBytes("UTF-8"));
            out.write(payload);
            out.flush();
            input = new BufferedInputStream(socket.getInputStream());
            String statusLine = readLine(input);
            String[] parts = statusLine.split(" ", 3);
            if (parts.length < 2) {
                throw new IOException("Invalid HTTP response: " + statusLine);
            }
            responseCode = Integer.parseInt(parts[1]);
            String line;
            while ((line = readLine(input)).length() > 0) {
                int colon = line.indexOf(':');
                if (colon > 0) {
                    headers.put(line.substring(0, colon).trim().toLowerCase(Locale.US),
                        line.substring(colon + 1).trim());
                }
            }
        }

        private static String readLine(InputStream in) throws IOException {
            ByteArrayOutputStream line = new ByteArrayOutputStream();
            int b;
            while ((b = in.read()) >= 0) {
                if (b == '\n') {
                    break;
                }
                if (b != '\r') {
                    line.write(b);
                }
            }
            return new String(line.toByteArray(), "UTF-8");
        }

        @Override
        public int getResponseCode() throws IOException {
            send();
            return responseCode;
        }

        @Override
        public String getHeaderField(String name) {
            try {
                send();
            } catch (IOException ignored) {
            }
            return name == null ? null : headers.get(name.toLowerCase(Locale.US));
        }

        @Override
        public InputStream getInputStream() throws IOException {
            send();
            String encoding = headers.get("transfer-encoding");
            if (encoding != null && encoding.toLowerCase(Locale.US).contains("chunked")) {
                return new ChunkedInputStream(input);
            }
            String length = headers.get("content-length");
            if (length != null) {
                return new LimitedInputStream(input, Long.parseLong(length.trim()));
            }
            return input;
        }

        @Override
        public InputStream getErrorStream() {
            try {
                return getInputStream();
            } catch (IOException e) {
                return null;
            }
        }

        @Override
        public void disconnect() {
            try {
                if (socket != null) {
                    socket.close();
                }
            } catch (IOException ignored) {
            }
        }

        @Override
        public boolean usingProxy() {
            return true;
        }

        static class LimitedInputStream extends InputStream {
            private final InputStream in;
            private long remaining;

            LimitedInputStream(InputStream in, long length) {
                this.in = in;
                remaining = length;
            }

            @Override
            public int read() throws IOException {
                if (remaining <= 0) {
                    return -1;
                }
                int value = in.read();
                if (value >= 0) {
                    remaining--;
                }
                return value;
            }

            @Override
            public int read(byte[] buffer, int offset, int length) throws IOException {
                if (remaining <= 0) {
                    return -1;
                }
                int read = in.read(buffer, offset, (int) Math.min(length, remaining));
                if (read > 0) {
                    remaining -= read;
                }
                return read;
            }

            @Override
            public void close() throws IOException {
                in.close();
            }
        }

        static class ChunkedInputStream extends InputStream {
            private final InputStream in;
            private long remaining;
            private boolean done;

            ChunkedInputStream(InputStream in) {
                this.in = in;
            }

            private boolean nextChunk() throws IOException {
                if (done) {
                    return false;
                }
                String line = readLine(in).trim();
                int semicolon = line.indexOf(';');
                if (semicolon >= 0) {
                    line = line.substring(0, semicolon);
                }
                remaining = Long.parseLong(line, 16);
                if (remaining == 0) {
                    while (readLine(in).length() > 0) {
                    }
                    done = true;
                    return false;
                }
                return true;
            }

            @Override
            public int read() throws IOException {
                if (remaining == 0 && !nextChunk()) {
                    return -1;
                }
                int value = in.read();
                if (value >= 0 && --remaining == 0) {
                    readLine(in);
                }
                return value;
            }

            @Override
            public int read(byte[] buffer, int offset, int length) throws IOException {
                if (remaining == 0 && !nextChunk()) {
                    return -1;
                }
                int read = in.read(buffer, offset, (int) Math.min(length, remaining));
                if (read > 0) {
                    remaining -= read;
                    if (remaining == 0) {
                        readLine(in);
                    }
                }
                return read;
            }

            @Override
            public void close() throws IOException {
                in.close();
            }
        }
    }

    public static Object call(Object target, String name, Class<?>[] sig, Object... args) throws Exception {
        Class<?> type = target instanceof Class ? (Class<?>) target : target.getClass();
        Method method = type.getMethod(name, sig);
        try {
            return method.invoke(target instanceof Class ? null : target, args);
        } catch (InvocationTargetException ex) {
            Throwable cause = ex.getCause();
            if (cause instanceof Exception) {
                throw (Exception) cause;
            }
            throw ex;
        }
    }

    public static Object field(Object target, String name) throws Exception {
        Class<?> type = target instanceof Class ? (Class<?>) target : target.getClass();
        Field field = type.getField(name);
        return field.get(target instanceof Class ? null : target);
    }

    static boolean truthy(Object value) {
        if (value == null || value == JSONObject.NULL) {
            return false;
        }
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        if (value instanceof Number) {
            return ((Number) value).doubleValue() != 0;
        }
        if (value instanceof String) {
            return ((String) value).length() > 0;
        }
        if (value instanceof JSONArray) {
            return ((JSONArray) value).length() > 0;
        }
        if (value instanceof JSONObject) {
            return ((JSONObject) value).length() > 0;
        }
        return true;
    }

    public static String pythonDumps(Object value, boolean sortKeys) {
        StringBuilder out = new StringBuilder();
        writeJson(out, value, sortKeys, -1);
        return out.toString();
    }

    public static String pythonDumpsIndent(Object value) {
        StringBuilder out = new StringBuilder();
        writeJson(out, value, false, 0);
        return out.toString();
    }

    private static void writeJson(StringBuilder out, Object value, boolean sortKeys, int indent) {
        if (value == null || value == JSONObject.NULL) {
            out.append("null");
            return;
        }
        if (value instanceof Boolean) {
            out.append((Boolean) value ? "true" : "false");
            return;
        }
        if (value instanceof Number) {
            out.append(numberText((Number) value));
            return;
        }
        if (value instanceof JSONObject) {
            JSONObject object = (JSONObject) value;
            List<String> keys = new ArrayList<String>();
            Iterator<String> it = object.keys();
            while (it.hasNext()) {
                keys.add(it.next());
            }
            if (sortKeys) {
                Collections.sort(keys);
            }
            if (keys.isEmpty()) {
                out.append("{}");
                return;
            }
            out.append("{");
            for (int idx = 0; idx < keys.size(); idx++) {
                if (idx > 0) {
                    out.append(",");
                }
                if (indent >= 0) {
                    out.append("\n");
                    spaces(out, (indent + 1) * 2);
                } else if (idx > 0) {
                    out.append(" ");
                }
                writeString(out, keys.get(idx));
                out.append(": ");
                writeJson(out, object.opt(keys.get(idx)), sortKeys,
                    indent >= 0 ? indent + 1 : -1);
            }
            if (indent >= 0) {
                out.append("\n");
                spaces(out, indent * 2);
            }
            out.append("}");
            return;
        }
        if (value instanceof JSONArray) {
            JSONArray array = (JSONArray) value;
            if (array.length() == 0) {
                out.append("[]");
                return;
            }
            out.append("[");
            for (int idx = 0; idx < array.length(); idx++) {
                if (idx > 0) {
                    out.append(",");
                }
                if (indent >= 0) {
                    out.append("\n");
                    spaces(out, (indent + 1) * 2);
                } else if (idx > 0) {
                    out.append(" ");
                }
                writeJson(out, array.opt(idx), sortKeys, indent >= 0 ? indent + 1 : -1);
            }
            if (indent >= 0) {
                out.append("\n");
                spaces(out, indent * 2);
            }
            out.append("]");
            return;
        }
        writeString(out, String.valueOf(value));
    }

    private static void spaces(StringBuilder out, int count) {
        for (int idx = 0; idx < count; idx++) {
            out.append(" ");
        }
    }

    private static String numberText(Number value) {
        if (value instanceof Double || value instanceof Float) {
            double number = value.doubleValue();
            if (Double.isNaN(number)) {
                return "NaN";
            }
            if (Double.isInfinite(number)) {
                return number > 0 ? "Infinity" : "-Infinity";
            }
            String text = Double.toString(number);
            int exp = text.indexOf('E');
            if (exp >= 0) {
                String mantissa = text.substring(0, exp);
                int exponent = Integer.parseInt(text.substring(exp + 1));
                String sign = exponent < 0 ? "-" : "+";
                int abs = Math.abs(exponent);
                text = mantissa + "e" + sign + (abs < 10 ? "0" : "") + abs;
            }
            return text;
        }
        return String.valueOf(value.longValue());
    }

    private static void writeString(StringBuilder out, String text) {
        out.append('"');
        for (int idx = 0; idx < text.length(); idx++) {
            char ch = text.charAt(idx);
            switch (ch) {
                case '"':
                    out.append("\\\"");
                    break;
                case '\\':
                    out.append("\\\\");
                    break;
                case '\n':
                    out.append("\\n");
                    break;
                case '\r':
                    out.append("\\r");
                    break;
                case '\t':
                    out.append("\\t");
                    break;
                case '\b':
                    out.append("\\b");
                    break;
                case '\f':
                    out.append("\\f");
                    break;
                default:
                    if (ch < 0x20 || ch > 0x7e) {
                        out.append(String.format("\\u%04x", (int) ch));
                    } else {
                        out.append(ch);
                    }
            }
        }
        out.append('"');
    }

    static byte[] readAll(InputStream input, int chunkSize, int cap) throws Exception {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] chunk = new byte[chunkSize];
        int read;
        while ((read = input.read(chunk)) > 0) {
            buffer.write(chunk, 0, read);
            if (cap > 0 && buffer.size() > cap) {
                input.close();
                return null;
            }
        }
        input.close();
        return buffer.toByteArray();
    }

    public static boolean ensureSourceDir(String reason) {
        try {
            if (filesDir.isEmpty()) {
                return false;
            }
            File plugins = new File(filesDir, "plugins");
            File elyx = new File(plugins, "ElyxPlugins");
            File source = new File(elyx, "quanta");
            if (new File(source, "metainfo.yml").isFile()) {
                if ("disable".equals(reason)) {
                    snapshotSourceArchive(elyx, source);
                }
                return true;
            }
            e("[source] missing ElyxPlugins/quanta reason=" + reason
                + ", recovering");
            File backup = new File(elyx, "quanta_backup");
            if (new File(backup, "metainfo.yml").isFile()
                    && copyTree(backup, source)
                    && new File(source, "metainfo.yml").isFile()) {
                i("[source] recovered from quanta_backup reason=" + reason);
                return true;
            }
            File[] archives = {
                new File(new File(elyx, "archives"), "quanta.elyx"),
                new File(new File(plugins, "archives"), "quanta.elyx")};
            for (File archive : archives) {
                if (archive.isFile() && extractZip(archive, source)
                        && new File(source, "metainfo.yml").isFile()) {
                    i("[source] recovered from " + archive.getPath()
                        + " reason=" + reason);
                    return true;
                }
            }
            e("[source] recovery failed reason=" + reason
                + ", reinstall .eaf needed");
            return false;
        } catch (Throwable t) {
            e("[source] recovery failed reason=" + reason + ": " + t);
            return false;
        }
    }

    private static void snapshotSourceArchive(File elyx, File source) {
        try {
            File archives = new File(elyx, "archives");
            File archive = new File(archives, "quanta.elyx");
            if (archive.isFile()
                    && archive.lastModified() >= source.lastModified()) {
                return;
            }
            if (!archives.isDirectory() && !archives.mkdirs()) {
                e("[source] snapshot failed, archives dir not created");
                return;
            }
            File tmp = new File(archives, "quanta.elyx.tmp");
            ZipOutputStream zip = new ZipOutputStream(
                new FileOutputStream(tmp));
            try {
                zipTree(source, source, zip);
            } finally {
                zip.close();
            }
            if (tmp.renameTo(archive)) {
                i("[source] snapshot archive written bytes=" + archive.length());
            } else {
                tmp.delete();
                e("[source] snapshot failed, rename rejected");
            }
        } catch (Throwable t) {
            e("[source] snapshot failed: " + t);
        }
    }

    private static void zipTree(File root, File file, ZipOutputStream zip)
            throws IOException {
        File[] children = file.listFiles();
        if (children == null) {
            return;
        }
        for (File child : children) {
            if (child.isDirectory()) {
                zipTree(root, child, zip);
            } else if (child.isFile()) {
                String name = root.toURI().relativize(child.toURI()).getPath();
                zip.putNextEntry(new ZipEntry(name));
                InputStream input = new FileInputStream(child);
                try {
                    byte[] chunk = new byte[8192];
                    int read;
                    while ((read = input.read(chunk)) > 0) {
                        zip.write(chunk, 0, read);
                    }
                } finally {
                    input.close();
                }
                zip.closeEntry();
            }
        }
    }

    private static boolean copyTree(File from, File to) {
        try {
            if (!to.isDirectory() && !to.mkdirs()) {
                return false;
            }
            File[] children = from.listFiles();
            if (children == null) {
                return false;
            }
            for (File child : children) {
                File target = new File(to, child.getName());
                if (child.isDirectory()) {
                    if (!copyTree(child, target)) {
                        return false;
                    }
                } else if (child.isFile()) {
                    InputStream input = new FileInputStream(child);
                    try {
                        OutputStream output = new FileOutputStream(target);
                        try {
                            byte[] chunk = new byte[8192];
                            int read;
                            while ((read = input.read(chunk)) > 0) {
                                output.write(chunk, 0, read);
                            }
                        } finally {
                            output.close();
                        }
                    } finally {
                        input.close();
                    }
                }
            }
            return true;
        } catch (Throwable t) {
            e("[source] copy failed " + from.getPath() + ": " + t);
            return false;
        }
    }

    private static boolean extractZip(File archive, File target) {
        try {
            if (!target.isDirectory() && !target.mkdirs()) {
                return false;
            }
            String root = target.getCanonicalPath() + File.separator;
            ZipInputStream zip = new ZipInputStream(
                new FileInputStream(archive));
            try {
                ZipEntry entry;
                while ((entry = zip.getNextEntry()) != null) {
                    File out = new File(target, entry.getName());
                    if (!out.getCanonicalPath().startsWith(root)) {
                        e("[source] extract rejected entry " + entry.getName());
                        return false;
                    }
                    if (entry.isDirectory()) {
                        out.mkdirs();
                        continue;
                    }
                    File parent = out.getParentFile();
                    if (parent != null) {
                        parent.mkdirs();
                    }
                    OutputStream output = new FileOutputStream(out);
                    try {
                        byte[] chunk = new byte[8192];
                        int read;
                        while ((read = zip.read(chunk)) > 0) {
                            output.write(chunk, 0, read);
                        }
                    } finally {
                        output.close();
                    }
                }
            } finally {
                zip.close();
            }
            return true;
        } catch (Throwable t) {
            e("[source] extract failed " + archive.getPath() + ": " + t);
            return false;
        }
    }

    public static boolean deleteRecursive(File file) {
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) {
                    deleteRecursive(child);
                }
            }
        }
        return file.delete();
    }
}
