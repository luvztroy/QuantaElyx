package com.quanta.others;

import org.telegram.tlgen.*;
import com.quanta.core.QuantaClient;
import com.quanta.core.QuantaConfig;
import com.quanta.core.QuantaDexLoader;
import com.quanta.core.QuantaEngineSequence;
import com.quanta.core.QuantaLog;
import com.quanta.core.QuantaStrings;
import com.quanta.settings.QuantaMorphMenu;
import com.quanta.settings.QuantaNativeSettings;
import com.quanta.settings.QuantaNewBadge;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.Window;
import android.view.ViewTreeObserver;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.widget.NestedScrollView;


import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.MediaDataController;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Cells.RadioColorCell;
import org.telegram.ui.Components.CheckBox2;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public class QuantaPresets {

    private static final String TAG = "QuantaPresets";
    private static boolean backdropDrawFailed;
    private static final int MAX_PRESETS = 5;
    private static final int MAX_BYTES = 2000000;
    private static final int MAX_VALUE_BYTES = 262144;
    private static final int[] COLORS = {
        0xFF7C4DFF, 0xFF0095F6, 0xFF00A884, 0xFFFF8A00,
        0xFFE91E63, 0xFFD32F2F, 0xFF607D8B, 0xFF111111
    };
    private static final String[] GLOBAL_EXACT = {
        "plugin_permissions_enabled", "perm_install_warn",
        "perm_disable_access_by_default", "permGrandfatheredV1",
        "permRegrantV1", "telemetry_enabled", "cloud_auto_sync",
        "show_logs", "settings_design", "plugin_presets_enabled",
        "selected_language", "store_json_migrated_v1",
        "in_chat_vibration_percent_v1", "quanta_id",
        "plugin_presets_v1"
    };
    private static final String[] GLOBAL_PREFIXES = {
        "perm_", "install_source_", "cloud_", "telemetry_",
        "update_", "announcement_seen_", "crash_report_", "new_seen_"
    };
    private static final String[] SENSITIVE_WORDS = {
        "api", "key", "token", "secret", "password", "auth", "credential"
    };

    private static JSONObject cachedRoot;
    private static volatile boolean switching;
    private static WeakReference<Activity> headerActivity;
    private static WeakReference<View> titleMenu;
    private static WeakReference<View> presetMenu;
    private static WeakReference<Runnable> pageRefresh;
    private static final java.util.HashMap<Long, TLRPC.Document> stickerCache =
        new java.util.HashMap<Long, TLRPC.Document>();
    private static final java.util.HashMap<Long, ArrayList<Object[]>>
        stickerWaiters = new java.util.HashMap<Long, ArrayList<Object[]>>();
    private static ArrayList<JSONObject> cachedStickerChoices;
    private static int cachedStickerAccount = -1;
    private static final java.util.HashMap<String, Bitmap> iconBitmapCache =
        new java.util.HashMap<String, Bitmap>();
    private static final java.util.HashMap<String, Integer> iconPackHash =
        new java.util.HashMap<String, Integer>();
    private static String iconPreloadSignature;

    private static String str(String key, String fallback) {
        return QuantaStrings.get(key, fallback);
    }

    private static void log(String message) {
        QuantaLog.i(TAG, "[presets] " + message);
    }

    private static Context appContext(Context context) {
        if (context != null) {
            return context.getApplicationContext();
        }
        Context client = QuantaClient.context();
        return client == null ? null : client.getApplicationContext();
    }

    private static Activity activityContext(Context context) {
        Context current = context;
        while (current instanceof ContextWrapper
                && !(current instanceof Activity)) {
            current = ((ContextWrapper) current).getBaseContext();
        }
        if (current instanceof Activity) {
            headerActivity = new WeakReference<Activity>((Activity) current);
            return (Activity) current;
        }
        return headerActivity == null ? null : headerActivity.get();
    }

    private static SharedPreferences prefs(Context context) {
        Context app = appContext(context);
        return app == null ? null
            : app.getSharedPreferences("quanta_presets", Context.MODE_PRIVATE);
    }

    public static synchronized JSONObject root(Context context) {
        if (cachedRoot != null) {
            return cachedRoot;
        }
        SharedPreferences prefs = prefs(context);
        String raw = prefs == null ? null : prefs.getString("data", null);
        if (raw != null && raw.length() > 0) {
            try {
                cachedRoot = new JSONObject(raw);
                if (cachedRoot.has("journal")
                        && !cachedRoot.isNull("journal")) {
                    log("journal recovered " + cachedRoot.optJSONObject("journal"));
                    cachedRoot.remove("journal");
                    saveRoot(context, cachedRoot, "journal-recovery");
                }
                JSONObject normal = presetById(cachedRoot, "p1");
                if (normal != null && isDefaultName(
                        normal.optString("name"))) {
                    normal.put("name", defaultName());
                    saveRoot(context, cachedRoot, "default-name");
                    log("migration preset renamed Default");
                }
                return cachedRoot;
            } catch (Throwable t) {
                QuantaLog.e(TAG, "[presets] store parse failed", t);
            }
        }
        JSONObject preset = newPreset("p1", defaultName(),
            "initial", COLORS[0]);
        captureLive(preset);
        cachedRoot = new JSONObject();
        try {
            cachedRoot.put("v", 1);
            cachedRoot.put("active", "p1");
            cachedRoot.put("presets", new JSONArray().put(preset));
        } catch (Throwable t) {
            QuantaLog.e(TAG, "[presets] migration build failed", t);
        }
        saveRoot(context, cachedRoot, "migration");
        log("migration Default created enabled=" + enabledCount(preset));
        return cachedRoot;
    }

    private static synchronized boolean saveRoot(Context context,
            JSONObject root, String reason) {
        try {
            String raw = root.toString();
            if (raw.length() > MAX_BYTES) {
                log("save rejected size=" + raw.length()
                    + " limit=" + MAX_BYTES + " reason=" + reason);
                return false;
            }
            SharedPreferences prefs = prefs(context);
            boolean ok = prefs != null
                && prefs.edit().putString("data", raw).commit();
            if (ok) {
                cachedRoot = root;
            }
            log("save reason=" + reason + " bytes=" + raw.length()
                + " ok=" + ok);
            if (ok) {
                preloadIcons(context);
            }
            if (ok && !reason.equals("cloud-export-capture")
                    && !reason.equals("cloud-import")
                    && !reason.equals("migration")
                    && com.quanta.core.QuantaConfig.getBoolean(
                        "cloud_auto_sync", false)
                    && com.quanta.core.QuantaDexLoader.isReady(
                        com.quanta.core.QuantaDexLoader.dexBuild())) {
                com.quanta.core.QuantaDexLoader.extrasCall(
                    "com.quanta.others.QuantaCloud", "settingsChanged",
                    new Class<?>[]{String.class}, "plugin_presets");
            }
            return ok;
        } catch (Throwable t) {
            QuantaLog.e(TAG, "[presets] save failed reason=" + reason, t);
            return false;
        }
    }

    private static JSONObject newPreset(String id, String name,
            String icon, int color) {
        JSONObject preset = new JSONObject();
        try {
            preset.put("id", id);
            preset.put("name", name);
            preset.put("icon", icon);
            preset.put("color", color);
            preset.put("enabled", new JSONObject());
            preset.put("quanta", new JSONObject());
            preset.put("plugins", new JSONObject());
            preset.put("updatedAt", System.currentTimeMillis());
        } catch (Throwable t) {
            QuantaLog.e(TAG, "[presets] new preset failed", t);
        }
        return preset;
    }

    private static JSONArray presets(JSONObject root) {
        JSONArray presets = root.optJSONArray("presets");
        if (presets == null) {
            presets = new JSONArray();
            try {
                root.put("presets", presets);
            } catch (Throwable ignored) {
            }
        }
        return presets;
    }

    private static JSONObject presetById(JSONObject root, String id) {
        JSONArray presets = presets(root);
        for (int i = 0; i < presets.length(); i++) {
            JSONObject preset = presets.optJSONObject(i);
            if (preset != null && id != null
                    && id.equals(preset.optString("id"))) {
                return preset;
            }
        }
        return null;
    }

    private static JSONObject activePreset(JSONObject root) {
        JSONObject active = presetById(root, root.optString("active", "p1"));
        if (active == null && presets(root).length() > 0) {
            active = presets(root).optJSONObject(0);
        }
        return active;
    }

    private static JSONObject mainPreset(JSONObject root) {
        JSONObject main = presetById(root, "p1");
        return main != null ? main : activePreset(root);
    }

    private static String defaultName() {
        return "Plugins";
    }

    private static boolean isDefaultName(String name) {
        String[] old = {"Main", "Normal", "Default", "\u0639\u0627\u062f\u064a",
            "\u0417\u0432\u044b\u0447\u0430\u0439\u043d\u044b",
            "\u0639\u0627\u062f\u06cc", "\u901a\u5e38", "Normal",
            "\u666e\u901a", "\u041e\u0431\u044b\u0447\u043d\u044b\u0439",
            "\u0417\u0432\u0438\u0447\u0430\u0439\u043d\u0438\u0439",
            "Oddiy"};
        for (String value : old) {
            if (value.equals(name)) return true;
        }
        return defaultName().equals(name);
    }

    public static String presetName(JSONObject preset) {
        if (preset == null) return defaultName();
        String name = preset.optString("name", "");
        if ("p1".equals(preset.optString("id"))
                && isDefaultName(name)) {
            return defaultName();
        }
        return name.length() > 0 ? name : "Preset";
    }

    private static String normalizedName(String name) {
        return name == null ? "" : name.trim().toLowerCase(Locale.ROOT);
    }

    private static boolean nameExists(JSONObject root, String name,
            String excludeId) {
        String wanted = normalizedName(name);
        JSONArray presets = presets(root);
        for (int i = 0; i < presets.length(); i++) {
            JSONObject preset = presets.optJSONObject(i);
            if (preset != null && !preset.optString("id")
                    .equals(excludeId)
                    && normalizedName(presetName(preset)).equals(wanted)) {
                return true;
            }
        }
        return false;
    }

    private static String uniqueCopyName(JSONObject root, String source) {
        String base = source + " " + str("preset_copy_suffix", "copy");
        String name = base;
        int suffix = 2;
        while (nameExists(root, name, null)) {
            name = base + " " + suffix++;
        }
        return name;
    }

    public static String activeName(Context context) {
        return presetName(activePreset(root(context)));
    }

    public static int enabledCount(JSONObject preset) {
        JSONObject enabled = preset == null ? null
            : preset.optJSONObject("enabled");
        int count = 0;
        if (enabled != null) {
            Iterator<String> keys = enabled.keys();
            while (keys.hasNext()) {
                if (enabled.optBoolean(keys.next(), false)) {
                    count++;
                }
            }
        }
        return count;
    }

    private static boolean globalKey(String key) {
        for (String exact : GLOBAL_EXACT) {
            if (exact.equals(key)) {
                return true;
            }
        }
        for (String prefix : GLOBAL_PREFIXES) {
            if (key.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    private static JSONObject filteredQuanta(JSONObject snapshot) {
        JSONObject out = new JSONObject();
        if (snapshot == null) {
            return out;
        }
        Iterator<String> keys = snapshot.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            Object value = snapshot.opt(key);
            if (!globalKey(key) && value != null
                    && value != JSONObject.NULL) {
                try {
                    out.put(key, deepCopy(value));
                } catch (Throwable t) {
                    QuantaLog.e(TAG, "[presets] quanta capture failed key="
                        + key, t);
                }
            }
        }
        return out;
    }

    private static Object deepCopy(Object value) throws Exception {
        if (value instanceof JSONObject) {
            return new JSONObject(value.toString());
        }
        if (value instanceof JSONArray) {
            return new JSONArray(value.toString());
        }
        return value;
    }

    private static Object serialize(Object value) {
        if (value == null || value == JSONObject.NULL) {
            return JSONObject.NULL;
        }
        if (value instanceof Boolean || value instanceof Number
                || value instanceof String) {
            if (value instanceof String
                    && ((String) value).length() > MAX_VALUE_BYTES) {
                log("capture skipped oversized value bytes="
                    + ((String) value).length());
                return null;
            }
            return value;
        }
        if (value instanceof JSONObject || value instanceof JSONArray) {
            try {
                return deepCopy(value);
            } catch (Throwable t) {
                return String.valueOf(value);
            }
        }
        if (value instanceof Map) {
            JSONObject out = new JSONObject();
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) value).entrySet()) {
                Object item = serialize(entry.getValue());
                if (item != null) {
                    try {
                        out.put(String.valueOf(entry.getKey()), item);
                    } catch (Throwable ignored) {
                    }
                }
            }
            return out;
        }
        if (value instanceof Iterable) {
            JSONArray out = new JSONArray();
            for (Object item : (Iterable<?>) value) {
                Object serialized = serialize(item);
                out.put(serialized == null ? JSONObject.NULL : serialized);
            }
            return out;
        }
        if (value.getClass().isArray()) {
            JSONArray out = new JSONArray();
            int length = java.lang.reflect.Array.getLength(value);
            for (int i = 0; i < length; i++) {
                Object item = serialize(
                    java.lang.reflect.Array.get(value, i));
                out.put(item == null ? JSONObject.NULL : item);
            }
            return out;
        }
        String text = String.valueOf(value);
        return text.length() > MAX_VALUE_BYTES ? null : text;
    }

    private static Object deserialize(Object value) {
        if (value == null || value == JSONObject.NULL) {
            return null;
        }
        if (value instanceof JSONArray) {
            JSONArray array = (JSONArray) value;
            ArrayList<Object> out = new ArrayList<Object>();
            for (int i = 0; i < array.length(); i++) {
                out.add(deserialize(array.opt(i)));
            }
            return out;
        }
        if (value instanceof JSONObject) {
            JSONObject object = (JSONObject) value;
            LinkedHashMap<String, Object> out =
                new LinkedHashMap<String, Object>();
            Iterator<String> keys = object.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                out.put(key, deserialize(object.opt(key)));
            }
            return out;
        }
        return value;
    }

    private static Object controller() throws Exception {
        Class<?> cls = Class.forName(
            "com.exteragram.messenger.plugins.PluginsController");
        return cls.getMethod("getInstance").invoke(null);
    }

    private static Map<?, ?> pluginMap(Object controller) {
        try {
            Object plugins = controller.getClass()
                .getMethod("getPlugins").invoke(controller);
            if (plugins instanceof Map) {
                return (Map<?, ?>) plugins;
            }
        } catch (Throwable t) {
            QuantaLog.e(TAG, "[presets] getPlugins failed", t);
        }
        try {
            java.lang.reflect.Field field =
                controller.getClass().getDeclaredField("plugins");
            field.setAccessible(true);
            Object plugins = field.get(controller);
            if (plugins instanceof Map) {
                return (Map<?, ?>) plugins;
            }
        } catch (Throwable t) {
            QuantaLog.e(TAG, "[presets] plugins field failed", t);
        }
        return new LinkedHashMap<Object, Object>();
    }

    private static Object pluginCall(Object plugin, String method) {
        if (plugin == null) {
            return null;
        }
        try {
            return plugin.getClass().getMethod(method).invoke(plugin);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String pluginString(Object plugin, String method,
            String fallback) {
        Object value = pluginCall(plugin, method);
        return value == null ? fallback : String.valueOf(value);
    }

    private static boolean pluginEnabled(Object plugin) {
        return Boolean.TRUE.equals(pluginCall(plugin, "isEnabled"));
    }

    private static JSONObject readPluginSettings(Object controller,
            String pluginId) {
        try {
            Object settings = controller.getClass()
                .getMethod("getPluginSettingsPreferences", String.class)
                .invoke(controller, pluginId);
            if (settings instanceof Map) {
                Object serialized = serialize(settings);
                return serialized instanceof JSONObject
                    ? (JSONObject) serialized : new JSONObject();
            }
        } catch (Throwable t) {
            log("settings read fallback plugin=" + pluginId + " cause=" + t);
        }
        try {
            Object engine = controller.getClass()
                .getMethod("getPluginEngine", String.class)
                .invoke(controller, pluginId);
            if (engine != null) {
                Object settings = engine.getClass()
                    .getMethod("getAllPluginSettings", String.class)
                    .invoke(engine, pluginId);
                if (settings instanceof Map) {
                    Object serialized = serialize(settings);
                    return serialized instanceof JSONObject
                        ? (JSONObject) serialized : new JSONObject();
                }
            }
        } catch (Throwable t) {
            log("engine settings read failed plugin=" + pluginId
                + " cause=" + t);
        }
        try {
            Object dir = controller.getClass()
                .getMethod("getPluginsDir").invoke(controller);
            if (dir instanceof File) {
                File file = new File((File) dir, "plugin_settings.json");
                if (file.isFile()) {
                    InputStream input = new FileInputStream(file);
                    try {
                        ByteArrayOutputStream buffer =
                            new ByteArrayOutputStream();
                        byte[] chunk = new byte[8192];
                        int read;
                        while ((read = input.read(chunk)) > 0) {
                            buffer.write(chunk, 0, read);
                        }
                        JSONObject all = new JSONObject(
                            new String(buffer.toByteArray(), "UTF-8"));
                        JSONObject settings = all.optJSONObject(pluginId);
                        return settings == null ? new JSONObject()
                            : new JSONObject(settings.toString());
                    } finally {
                        input.close();
                    }
                }
            }
        } catch (Throwable t) {
            log("file settings read failed plugin=" + pluginId
                + " cause=" + t);
        }
        return new JSONObject();
    }

    private static void captureLive(JSONObject preset) {
        if (preset != null && preset.optBoolean("switchFailed", false)) {
            log("capture skipped switchFailed preset="
                + preset.optString("id"));
            return;
        }
        try {
            Object controller = controller();
            Map<?, ?> plugins = pluginMap(controller);
            JSONObject enabled = new JSONObject();
            JSONObject settings = new JSONObject();
            for (Map.Entry<?, ?> entry : plugins.entrySet()) {
                String pluginId = String.valueOf(entry.getKey());
                if ("quanta".equals(pluginId)) {
                    continue;
                }
                enabled.put(pluginId, pluginEnabled(entry.getValue()));
                settings.put(pluginId,
                    readPluginSettings(controller, pluginId));
            }
            preset.put("enabled", enabled);
            preset.put("plugins", settings);
            preset.put("quanta", filteredQuanta(QuantaConfig.snapshot()));
            preset.put("updatedAt", System.currentTimeMillis());
            log("capture preset=" + preset.optString("id")
                + " plugins=" + enabled.length()
                + " enabled=" + enabledCount(preset));
        } catch (Throwable t) {
            QuantaLog.e(TAG, "[presets] capture failed", t);
            try {
                preset.put("quanta",
                    filteredQuanta(QuantaConfig.snapshot()));
            } catch (Throwable ignored) {
            }
        }
    }

    private static boolean jsonEqual(Object a, Object b) {
        if (a == null || a == JSONObject.NULL) {
            return b == null || b == JSONObject.NULL;
        }
        return String.valueOf(a).equals(String.valueOf(b));
    }

    private static int applyPluginSettings(Object controller,
            String pluginId, JSONObject target, JSONObject live) {
        int changed = 0;
        int failed = 0;
        try {
            Object engine = controller.getClass()
                .getMethod("getPluginEngine", String.class)
                .invoke(controller, pluginId);
            if (engine == null) {
                log("settings apply rejected no engine plugin=" + pluginId);
                return -1;
            }
            Method setter = null;
            for (Method method : engine.getClass().getMethods()) {
                if ("setPluginSetting".equals(method.getName())
                        && method.getParameterTypes().length == 3) {
                    setter = method;
                    break;
                }
            }
            if (setter == null) {
                log("settings apply rejected no setter plugin=" + pluginId);
                return -1;
            }
            HashSet<String> keys = new HashSet<String>();
            Iterator<String> targetKeys = target.keys();
            while (targetKeys.hasNext()) {
                keys.add(targetKeys.next());
            }
            Iterator<String> liveKeys = live.keys();
            while (liveKeys.hasNext()) {
                keys.add(liveKeys.next());
            }
            for (String key : keys) {
                Object targetValue = target.has(key)
                    ? target.opt(key) : JSONObject.NULL;
                Object liveValue = live.has(key)
                    ? live.opt(key) : JSONObject.NULL;
                if (jsonEqual(targetValue, liveValue)) {
                    continue;
                }
                if (targetValue == JSONObject.NULL) {
                    changed++;
                    continue;
                }
                try {
                    setter.invoke(engine, pluginId, key,
                        deserialize(targetValue));
                    changed++;
                } catch (Throwable t) {
                    failed++;
                    QuantaLog.e(TAG, "[presets] setting apply failed plugin="
                        + pluginId + " key=" + key, t);
                }
            }
            if (changed > 0) {
                try {
                    controller.getClass()
                        .getMethod("loadPluginSettings", String.class)
                        .invoke(controller, pluginId);
                } catch (Throwable t) {
                    log("loadPluginSettings failed plugin=" + pluginId
                        + " cause=" + t);
                }
                notifySettings(pluginId);
                JSONObject verify = readPluginSettings(controller, pluginId);
                int stale = 0;
                Iterator<String> verifyKeys = verify.keys();
                while (verifyKeys.hasNext()) {
                    String key = verifyKeys.next();
                    if (!target.has(key)) {
                        stale++;
                        sweepPreference(controller, engine, pluginId, key);
                    }
                }
                if (stale > 0) {
                    log("settings delete stale plugin=" + pluginId
                        + " count=" + stale + " sweep attempted");
                }
            }
        } catch (Throwable t) {
            QuantaLog.e(TAG, "[presets] settings apply failed plugin="
                + pluginId, t);
            return -1;
        }
        log("settings applied plugin=" + pluginId + " changed=" + changed
            + " failed=" + failed);
        return failed > 0 ? -changed - 1 : changed;
    }

    private static void sweepPreference(Object controller, Object engine,
            String pluginId, String key) {
        Object[] owners = {controller, engine};
        for (Object owner : owners) {
            if (owner == null) {
                continue;
            }
            try {
                java.lang.reflect.Field field =
                    owner.getClass().getDeclaredField("preferences");
                field.setAccessible(true);
                Object prefs = field.get(owner);
                if (prefs instanceof SharedPreferences) {
                    ((SharedPreferences) prefs).edit()
                        .remove("plugin_setting_" + pluginId + "_" + key)
                        .apply();
                    log("settings preference swept plugin=" + pluginId
                        + " key=" + key);
                    return;
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private static void notifySettings(final String pluginId) {
        if (android.os.Looper.myLooper()
                != android.os.Looper.getMainLooper()) {
            log("settings notify queued main plugin=" + pluginId
                + " thread=" + Thread.currentThread().getName());
            QuantaClient.post(new Runnable() {
                public void run() {
                    notifySettings(pluginId);
                }
            });
            return;
        }
        try {
            Class<?> center = Class.forName(
                "org.telegram.messenger.NotificationCenter");
            Object global = center.getMethod("getGlobalInstance")
                .invoke(null);
            int id = center.getField("pluginSettingsRegistered")
                .getInt(null);
            center.getMethod("postNotificationName", int.class,
                Object[].class).invoke(global, id,
                new Object[]{pluginId});
        } catch (Throwable t) {
            log("settings notify failed plugin=" + pluginId + " cause=" + t);
        }
    }

    private static boolean setEnabledAwait(final Object controller,
            final String pluginId, final boolean enabled) {
        final CountDownLatch latch = new CountDownLatch(1);
        final String[] callbackError = new String[1];
        try {
            Class<?> callbackClass = Class.forName(
                "org.telegram.messenger.Utilities$Callback");
            Object callback = Proxy.newProxyInstance(
                callbackClass.getClassLoader(),
                new Class<?>[]{callbackClass}, new InvocationHandler() {
                    public Object invoke(Object proxy, Method method,
                            Object[] args) {
                        if ("equals".equals(method.getName())) {
                            return proxy == args[0];
                        }
                        if ("hashCode".equals(method.getName())) {
                            return System.identityHashCode(proxy);
                        }
                        if ("toString".equals(method.getName())) {
                            return "QuantaPresetCallback";
                        }
                        if (args != null && args.length > 0
                                && args[0] != null) {
                            callbackError[0] = String.valueOf(args[0]);
                        }
                        latch.countDown();
                        return QuantaClient.proxyDefault(method);
                    }
                });
            Method setter = null;
            for (Method method : controller.getClass().getMethods()) {
                if ("setPluginEnabled".equals(method.getName())
                        && method.getParameterTypes().length == 3) {
                    setter = method;
                    break;
                }
            }
            if (setter == null) {
                log("enable rejected no setter plugin=" + pluginId);
                return false;
            }
            setter.invoke(controller, pluginId, enabled, callback);
            boolean finished = latch.await(15, TimeUnit.SECONDS);
            Object plugin = pluginMap(controller).get(pluginId);
            boolean actual = pluginEnabled(plugin);
            boolean error = Boolean.TRUE.equals(
                pluginCall(plugin, "hasError"));
            log("enable plugin=" + pluginId + " target=" + enabled
                + " actual=" + actual + " finished=" + finished
                + " error=" + error
                + " callbackError=" + callbackError[0]);
            return actual == enabled && !error;
        } catch (Throwable t) {
            QuantaLog.e(TAG, "[presets] enable failed plugin=" + pluginId
                + " target=" + enabled, t);
            return false;
        }
    }

    private static ArrayList<String> applyQuantaSettings(JSONObject target) {
        ArrayList<String> changed = new ArrayList<String>();
        JSONObject live = filteredQuanta(QuantaConfig.snapshot());
        HashSet<String> keys = new HashSet<String>();
        Iterator<String> targetKeys = target.keys();
        while (targetKeys.hasNext()) {
            keys.add(targetKeys.next());
        }
        Iterator<String> liveKeys = live.keys();
        while (liveKeys.hasNext()) {
            keys.add(liveKeys.next());
        }
        for (String key : keys) {
            if (globalKey(key)) {
                continue;
            }
            Object targetValue = target.has(key)
                ? target.opt(key) : JSONObject.NULL;
            Object liveValue = live.has(key)
                ? live.opt(key) : JSONObject.NULL;
            if (jsonEqual(targetValue, liveValue)) {
                continue;
            }
            if (targetValue == JSONObject.NULL) {
                QuantaConfig.remove(key);
            } else {
                QuantaConfig.set(key, deserialize(targetValue));
            }
            changed.add(key);
        }
        log("quanta settings applied changed=" + changed.size());
        return changed;
    }

    private static void refreshUi(final Context context) {
        new android.os.Handler(android.os.Looper.getMainLooper())
            .post(new Runnable() {
                public void run() {
                    try {
                        controller().getClass()
                            .getMethod("notifyPluginsChanged")
                            .invoke(controller());
                        log("plugin list notifyPluginsChanged posted");
                    } catch (Throwable t) {
                        log("plugin list notifyPluginsChanged failed cause="
                            + t);
                    }
                    QuantaClient.refreshPluginList();
                    Runnable refresh = pageRefresh == null
                        ? null : pageRefresh.get();
                    if (refresh != null) {
                        try {
                            refresh.run();
                        } catch (Throwable t) {
                            QuantaLog.e(TAG,
                                "[presets] page refresh failed", t);
                        }
                    }
                }
            });
    }

    public static void setPageRefresh(Runnable refresh) {
        pageRefresh = refresh == null ? null
            : new WeakReference<Runnable>(refresh);
    }

    public static void teardown() {
        headerActivity = null;
        titleMenu = null;
        presetMenu = null;
        pageRefresh = null;
        log("teardown refs cleared switching=" + switching);
    }

    private static long enabledGeneration = -1;
    private static boolean enabledCache;

    public static boolean enabled(Context context) {
        QuantaConfig.load(appContext(context));
        long generation = QuantaConfig.generation();
        if (generation == enabledGeneration) {
            return enabledCache;
        }
        boolean enabled = QuantaConfig.getBoolean(
            "plugin_presets_enabled", true);
        enabledCache = enabled;
        enabledGeneration = generation;
        return enabled;
    }

    public static void setEnabled(final Context context,
            final boolean value) {
        log("experimental toggle tap enabled=" + value
            + " current=" + enabled(context));
        if (enabled(context) == value) {
            log("experimental toggle rejected unchanged enabled=" + value);
            return;
        }
        if (!value) {
            JSONObject active = activePreset(root(context));
            if (active != null && !"p1".equals(active.optString("id"))) {
                log("experimental disable restore Default start active="
                    + active.optString("id"));
                switchTo(context, "p1", true, "experimental-off",
                    new Runnable() {
                        public void run() {
                            QuantaConfig.set("plugin_presets_enabled",
                                Boolean.FALSE);
                            log("experimental disabled after Default restore");
                            refreshUi(context);
                        }
                    });
                return;
            }
        }
        QuantaConfig.set("plugin_presets_enabled", Boolean.valueOf(value));
        log("experimental toggle success enabled=" + value);
        refreshUi(context);
    }

    public static boolean isSwitching() {
        return switching;
    }

    public static void switchTo(Context context, String id,
            boolean captureCurrent, String source) {
        switchTo(context, id, captureCurrent, source, null);
    }

    private static void switchTo(final Context context, final String id,
            final boolean captureCurrent, final String source,
            final Runnable onSuccess) {
        log("switch tap target=" + id + " source=" + source);
        if (switching) {
            log("switch rejected busy target=" + id);
            QuantaClient.bulletinUi("error",
                str("preset_switch_busy", "Preset switch already running"));
            return;
        }
        switching = true;
        Thread thread = QuantaClient.newThread(new Runnable() {
            public void run() {
                long started = System.currentTimeMillis();
                int disabled = 0;
                int enabled = 0;
                int failed = 0;
                int settingsChanged = 0;
                try {
                    JSONObject root = root(context);
                    JSONObject target = presetById(root, id);
                    JSONObject active = activePreset(root);
                    if (target == null) {
                        log("switch rejected missing target=" + id);
                        failed++;
                        QuantaClient.bulletinUi("error",
                            str("preset_switch_failed",
                                "Preset switch failed"));
                        return;
                    }
                    if (captureCurrent && active != null) {
                        captureLive(active);
                        if (!"p1".equals(active.optString("id"))) {
                            log("capture custom active=" 
                                + active.optString("id")
                                + " Default manual preserved");
                        }
                    }
                    JSONObject journal = new JSONObject();
                    journal.put("from", active == null ? ""
                        : active.optString("id"));
                    journal.put("to", id);
                    root.put("journal", journal);
                    if (!saveRoot(context, root, "switch-journal")) {
                        log("switch rejected save failed target=" + id);
                        failed++;
                        QuantaClient.bulletinUi("error",
                            str("preset_switch_failed",
                                "Preset switch failed"));
                        return;
                    }
                    Object controller = controller();
                    Map<?, ?> plugins = pluginMap(controller);
                    ArrayList<String> pluginIds =
                        new ArrayList<String>();
                    for (Object key : plugins.keySet()) {
                        String pluginId = String.valueOf(key);
                        if (!"quanta".equals(pluginId)) {
                            pluginIds.add(pluginId);
                        }
                    }
                    JSONObject targetEnabled =
                        target.optJSONObject("enabled");
                    JSONObject targetSettings =
                        target.optJSONObject("plugins");
                    if (targetEnabled == null) {
                        targetEnabled = new JSONObject();
                    }
                    if (targetSettings == null) {
                        targetSettings = new JSONObject();
                    }
                    LinkedHashMap<String, JSONObject> liveSettings =
                        new LinkedHashMap<String, JSONObject>();
                    for (String pluginId : pluginIds) {
                        liveSettings.put(pluginId,
                            readPluginSettings(controller, pluginId));
                    }
                    for (String pluginId : pluginIds) {
                        Object plugin = plugins.get(pluginId);
                        boolean want = targetEnabled.optBoolean(
                            pluginId, false);
                        JSONObject wantedSettings =
                            targetSettings.optJSONObject(pluginId);
                        if (wantedSettings == null) {
                            wantedSettings = new JSONObject();
                        }
                        boolean settingsDiffer = !jsonEqual(
                            wantedSettings, liveSettings.get(pluginId));
                        if (pluginEnabled(plugin)
                                && (!want || settingsDiffer)) {
                            if (setEnabledAwait(controller, pluginId,
                                    false)) {
                                disabled++;
                            } else {
                                failed++;
                            }
                        }
                    }
                    for (String pluginId : pluginIds) {
                        JSONObject wantedSettings =
                            targetSettings.optJSONObject(pluginId);
                        if (wantedSettings == null) {
                            wantedSettings = new JSONObject();
                        }
                        int result = applyPluginSettings(controller,
                            pluginId, wantedSettings,
                            liveSettings.get(pluginId));
                        if (result < 0) {
                            failed++;
                            settingsChanged += Math.abs(result) - 1;
                        } else {
                            settingsChanged += result;
                        }
                    }
                    JSONObject targetQuanta =
                        target.optJSONObject("quanta");
                    ArrayList<String> changedKeys = applyQuantaSettings(
                        targetQuanta == null ? new JSONObject()
                            : targetQuanta);
                    try {
                        QuantaEngineSequence.applyHooks();
                    } catch (Throwable t) {
                        QuantaLog.e(TAG,
                            "[presets] applyHooks failed", t);
                        failed++;
                    }
                    for (String key : changedKeys) {
                        if (key.startsWith("pill_")
                                || "marquee_rows".equals(key)
                                || "show_restart_menu".equals(key)) {
                            Object value = QuantaConfig.get(key);
                            QuantaClient.applyToggle(key,
                                Boolean.TRUE.equals(value));
                        }
                    }
                    notifySettings("quanta");
                    for (String pluginId : pluginIds) {
                        if (!targetEnabled.optBoolean(pluginId, false)) {
                            continue;
                        }
                        Object plugin = pluginMap(controller).get(pluginId);
                        if (pluginEnabled(plugin)) {
                            enabled++;
                            continue;
                        }
                        boolean ok = setEnabledAwait(controller, pluginId,
                            true);
                        if (!ok) {
                            log("enable retry plugin=" + pluginId);
                            ok = setEnabledAwait(controller, pluginId,
                                true);
                        }
                        if (ok) {
                            enabled++;
                        } else {
                            failed++;
                        }
                    }
                    int mismatch = 0;
                    for (String pluginId : pluginIds) {
                        boolean want = targetEnabled.optBoolean(
                            pluginId, false);
                        Object plugin = pluginMap(controller).get(pluginId);
                        if (pluginEnabled(plugin) != want) {
                            mismatch++;
                            log("switch verify mismatch plugin=" + pluginId
                                + " want=" + want + " actual="
                                + pluginEnabled(plugin) + " reconcile");
                            if (!setEnabledAwait(controller, pluginId,
                                    want)) {
                                failed++;
                            }
                        }
                    }
                    mismatch = 0;
                    for (String pluginId : pluginIds) {
                        boolean want = targetEnabled.optBoolean(
                            pluginId, false);
                        Object plugin = pluginMap(controller).get(pluginId);
                        if (pluginEnabled(plugin) != want) {
                            mismatch++;
                            log("switch verify still mismatch plugin="
                                + pluginId + " want=" + want
                                + " actual=" + pluginEnabled(plugin));
                        }
                    }
                    root.put("active", id);
                    target.put("updatedAt", System.currentTimeMillis());
                    if (mismatch > 0) {
                        target.put("switchFailed", true);
                    } else {
                        target.remove("switchFailed");
                    }
                    root.remove("journal");
                    saveRoot(context, root, "switch-done");
                    long elapsed = System.currentTimeMillis() - started;
                    log("switch " + (mismatch > 0 ? "failed" : "success")
                        + " target=" + id + " disabled="
                        + disabled + " enabled=" + enabled
                        + " settingsChanged=" + settingsChanged
                        + " failed=" + failed + " mismatch=" + mismatch
                        + " timeMs=" + elapsed);
                    if (mismatch > 0) {
                        QuantaClient.bulletinUi("error",
                            str("preset_switch_failed",
                                "Preset switch failed"));
                    } else {
                        String bulletin = str("preset_switched",
                            "Switched to {name}").replace("{name}",
                                presetName(target));
                        log("switch bulletin name=" + presetName(target)
                            + " source=" + source + " text=" + bulletin);
                        QuantaClient.bulletinUi(
                            failed > 0 ? "error" : "success", bulletin);
                        if (onSuccess != null) {
                            log("switch success callback target=" + id);
                            onSuccess.run();
                        }
                    }
                } catch (Throwable t) {
                    failed++;
                    QuantaLog.e(TAG, "[presets] switch failed target="
                        + id, t);
                    QuantaClient.bulletinUi("error",
                        str("preset_switch_failed", "Preset switch failed"));
                } finally {
                    switching = false;
                    refreshUi(context);
                }
            }
        }, "quanta-preset-switch");
        thread.setDaemon(true);
        thread.start();
    }

    private static JSONObject filteredSettings(JSONObject settings,
            boolean includeSensitive) {
        JSONObject out = new JSONObject();
        if (settings == null) {
            return out;
        }
        Iterator<String> keys = settings.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            if ("quanta_id".equals(key)) {
                continue;
            }
            String lower = key.toLowerCase(Locale.ROOT);
            boolean sensitive = false;
            for (String word : SENSITIVE_WORDS) {
                if (lower.contains(word)) {
                    sensitive = true;
                    break;
                }
            }
            if (sensitive && !includeSensitive) {
                continue;
            }
            Object value = settings.opt(key);
            try {
                if (value instanceof JSONObject) {
                    out.put(key, filteredSettings((JSONObject) value,
                        includeSensitive));
                } else if (value != null && value != JSONObject.NULL) {
                    out.put(key, deepCopy(value));
                }
            } catch (Throwable t) {
                QuantaLog.e(TAG, "[presets] settings filter failed key="
                    + key, t);
            }
        }
        return out;
    }

    public static JSONObject exportForCloud(Context context) {
        return exportForCloud(context, false);
    }

    public static JSONObject exportForCloud(Context context,
            boolean includeSensitive) {
        try {
            JSONObject root = root(context);
            JSONObject active = activePreset(root);
            if (active != null && !switching) {
                captureLive(active);
                saveRoot(context, root, "cloud-export-capture");
            }
            JSONObject out = new JSONObject(root.toString());
            out.remove("journal");
            JSONArray presets = presets(out);
            for (int i = 0; i < presets.length(); i++) {
                JSONObject preset = presets.optJSONObject(i);
                if (preset == null) {
                    continue;
                }
                preset.put("quanta", filteredSettings(
                    preset.optJSONObject("quanta"), includeSensitive));
                JSONObject plugins = preset.optJSONObject("plugins");
                JSONObject filteredPlugins = new JSONObject();
                if (plugins != null) {
                    Iterator<String> ids = plugins.keys();
                    while (ids.hasNext()) {
                        String pluginId = ids.next();
                        filteredPlugins.put(pluginId, filteredSettings(
                            plugins.optJSONObject(pluginId),
                            includeSensitive));
                    }
                }
                preset.put("plugins", filteredPlugins);
            }
            log("cloud export presets=" + presets.length()
                + " bytes=" + out.toString().length()
                + " sensitive="
                + (includeSensitive ? "included" : "excluded"));
            return out;
        } catch (Throwable t) {
            QuantaLog.e(TAG, "[presets] cloud export failed", t);
            return null;
        }
    }

    public static boolean importFromCloud(Context context,
            JSONObject imported, String source) {
        log("cloud import start source=" + source);
        if (imported == null || switching) {
            log("cloud import rejected empty=" + (imported == null)
                + " switching=" + switching);
            return false;
        }
        try {
            JSONArray presets = imported.optJSONArray("presets");
            if (presets == null || presets.length() == 0
                    || presets.length() > MAX_PRESETS) {
                log("cloud import rejected count="
                    + (presets == null ? -1 : presets.length()));
                return false;
            }
            JSONObject root = new JSONObject(imported.toString());
            root.remove("journal");
            if (presetById(root, root.optString("active")) == null) {
                root.put("active",
                    presets.optJSONObject(0).optString("id", "p1"));
            }
            if (!saveRoot(context, root, "cloud-import")) {
                return false;
            }
            log("cloud import success presets=" + presets.length()
                + " active=" + root.optString("active"));
            switchTo(context, root.optString("active"), false, source);
            return true;
        } catch (Throwable t) {
            QuantaLog.e(TAG, "[presets] cloud import failed", t);
            return false;
        }
    }

    private static int dp(float value) {
        return AndroidUtilities.dp(value);
    }

    private static LinearLayout.LayoutParams linearLp(int width, int height,
            int gravity, int left, int top, int right, int bottom) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            width < 0 ? width : dp(width),
            height < 0 ? height : dp(height));
        params.gravity = gravity;
        params.setMargins(dp(left), dp(top), dp(right), dp(bottom));
        return params;
    }

    private static LinearLayout.LayoutParams linearWeight(int height,
            float weight, int left, int top, int right, int bottom) {
        LinearLayout.LayoutParams params = linearLp(0, height,
            Gravity.CENTER_VERTICAL, left, top, right, bottom);
        params.weight = weight;
        return params;
    }

    private static FrameLayout.LayoutParams frameLp(int width, int height,
            int gravity, int left, int top, int right, int bottom) {
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
            width < 0 ? width : dp(width),
            height < 0 ? height : dp(height), gravity);
        params.setMargins(dp(left), dp(top), dp(right), dp(bottom));
        return params;
    }

    private static TextView text(Context context, String value, int size,
            String colorKey, boolean bold) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
        view.setTextColor(Theme.getColor(
            themeKey(colorKey)));
        if (bold) {
            view.setTypeface(AndroidUtilities.bold());
        }
        return view;
    }

    private static int themeKey(String name) {
        try {
            return Theme.class.getField(name).getInt(null);
        } catch (Throwable t) {
            QuantaLog.e(TAG, "[presets] theme key failed " + name, t);
            return Theme.key_dialogTextBlack;
        }
    }

    private static int drawableId(Context context, String name) {
        try {
            Class<?> drawable = Class.forName(
                "org.telegram.messenger.R$drawable");
            return drawable.getField(name).getInt(null);
        } catch (Throwable t) {
            log("drawable missing name=" + name);
            return 0;
        }
    }

    private static JSONObject stickerChoice(TLRPC.Document document,
            TLRPC.TL_messages_stickerSet set, int index) {
        JSONObject choice = new JSONObject();
        try {
            choice.put("docId", document == null ? 0 : document.id);
            choice.put("index", index);
            if (set != null && set.set != null) {
                choice.put("packId", set.set.id);
                choice.put("packAccess", set.set.access_hash);
                choice.put("packName", set.set.short_name == null
                    ? "" : set.set.short_name);
            }
        } catch (Throwable t) {
            QuantaLog.e(TAG, "[presets] sticker choice failed", t);
        }
        return choice;
    }

    private static JSONObject stickerChoice(JSONObject preset) {
        if (preset == null || preset.optLong("stickerDocId", 0) == 0) {
            return null;
        }
        JSONObject choice = new JSONObject();
        try {
            choice.put("docId", preset.optLong("stickerDocId", 0));
            choice.put("packId", preset.optLong("stickerPackId", 0));
            choice.put("packAccess",
                preset.optLong("stickerPackAccess", 0));
            choice.put("packName",
                preset.optString("stickerPackName", ""));
            choice.put("index", preset.optInt("stickerIndex", -1));
        } catch (Throwable t) {
            QuantaLog.e(TAG, "[presets] sticker choice read failed", t);
        }
        return choice;
    }

    private static void applySticker(JSONObject preset,
            JSONObject choice) {
        try {
            if (choice == null || choice.optLong("docId", 0) == 0) {
                preset.put("icon", "initial");
                preset.remove("stickerDocId");
                preset.remove("stickerPackId");
                preset.remove("stickerPackAccess");
                preset.remove("stickerPackName");
                preset.remove("stickerIndex");
                return;
            }
            preset.put("icon", "sticker");
            preset.put("stickerDocId", choice.optLong("docId", 0));
            preset.put("stickerPackId", choice.optLong("packId", 0));
            preset.put("stickerPackAccess",
                choice.optLong("packAccess", 0));
            preset.put("stickerPackName",
                choice.optString("packName", ""));
            preset.put("stickerIndex", choice.optInt("index", -1));
        } catch (Throwable t) {
            QuantaLog.e(TAG, "[presets] sticker apply failed", t);
        }
    }

    private static TLRPC.Document findSticker(
            TLRPC.TL_messages_stickerSet set, long docId, int index) {
        if (set == null || set.documents == null) {
            return null;
        }
        for (TLRPC.Document document : set.documents) {
            if (document != null && document.id == docId) {
                return document;
            }
        }
        if (index >= 0 && index < set.documents.size()) {
            TLRPC.Document document = set.documents.get(index);
            if (document != null && docId == 0) {
                return document;
            }
        }
        return null;
    }

    private static ArrayList<TLRPC.TL_messages_stickerSet> installedSets() {
        ArrayList<TLRPC.TL_messages_stickerSet> out =
            new ArrayList<TLRPC.TL_messages_stickerSet>();
        try {
            MediaDataController media = MediaDataController.getInstance(
                UserConfig.selectedAccount);
            if (media == null) {
                log("sticker installed failed reason=no-controller");
                return out;
            }
            media.checkStickers(0);
            ArrayList<TLRPC.TL_messages_stickerSet> sets =
                media.getStickerSets(0);
            if (sets != null) {
                for (TLRPC.TL_messages_stickerSet set : sets) {
                    if (set != null && set.documents != null
                            && !set.documents.isEmpty()
                            && (set.set == null
                                || (!set.set.emojis && !set.set.masks))) {
                        out.add(set);
                    }
                }
            }
        } catch (Throwable t) {
            QuantaLog.e(TAG, "[presets] sticker installed failed", t);
        }
        return out;
    }

    private static ArrayList<JSONObject> installedStickers(int limit) {
        if (cachedStickerChoices != null
                && cachedStickerAccount == UserConfig.selectedAccount
                && cachedStickerChoices.size() >= limit) {
            log("sticker installed cache hit memory shown=" + limit);
            return new ArrayList<JSONObject>(
                cachedStickerChoices.subList(0, limit));
        }
        ArrayList<JSONObject> out = new ArrayList<JSONObject>();
        HashSet<Long> seen = new HashSet<Long>();
        ArrayList<TLRPC.TL_messages_stickerSet> sets = installedSets();
        ArrayList<JSONObject> pool = new ArrayList<JSONObject>();
        for (TLRPC.TL_messages_stickerSet set : sets) {
            for (int index = 0; index < set.documents.size(); index++) {
                TLRPC.Document document = set.documents.get(index);
                if (document == null || document.id == 0
                        || !seen.add(document.id)) {
                    continue;
                }
                stickerCache.put(document.id, document);
                pool.add(stickerChoice(document, set, index));
            }
        }
        Collections.shuffle(pool);
        out.addAll(pool.subList(0, Math.min(limit, pool.size())));
        log("sticker installed random shown=" + out.size()
            + " pool=" + pool.size() + " packs=" + sets.size()
            + " limit=" + limit);
        if (out.size() >= limit) {
            cachedStickerChoices = new ArrayList<JSONObject>(out);
            cachedStickerAccount = UserConfig.selectedAccount;
            log("sticker installed random cached shown=" + out.size());
        }
        return out;
    }

    private static JSONObject choiceForDocument(
            TLRPC.Document document, Object parent) {
        if (document == null) {
            return null;
        }
        stickerCache.put(document.id, document);
        if (parent instanceof TLRPC.TL_messages_stickerSet) {
            TLRPC.TL_messages_stickerSet set =
                (TLRPC.TL_messages_stickerSet) parent;
            int index = set.documents == null ? -1
                : set.documents.indexOf(document);
            return stickerChoice(document, set, index);
        }
        for (TLRPC.TL_messages_stickerSet set : installedSets()) {
            int index = set.documents.indexOf(document);
            if (index >= 0) {
                return stickerChoice(document, set, index);
            }
        }
        JSONObject choice = stickerChoice(document, null, -1);
        try {
            if (document.attributes != null) {
                for (TLRPC.DocumentAttribute attribute
                        : document.attributes) {
                    if (attribute != null
                            && attribute.stickerset != null) {
                        choice.put("packName",
                            attribute.stickerset.short_name == null
                                ? "" : attribute.stickerset.short_name);
                        choice.put("packId", attribute.stickerset.id);
                        choice.put("packAccess",
                            attribute.stickerset.access_hash);
                        break;
                    }
                }
            }
        } catch (Throwable t) {
            QuantaLog.e(TAG, "[presets] sticker pack derive failed", t);
        }
        return choice;
    }


    private static String iconKey(JSONObject choice) {
        return UserConfig.selectedAccount + "|"
            + choice.optLong("docId", 0) + "|"
            + choice.optLong("packId", 0) + "|"
            + choice.optString("packName", "") + "|"
            + choice.optInt("index", -1);
    }

    private static String iconPackKey(JSONObject choice) {
        return UserConfig.selectedAccount + "|"
            + choice.optLong("packId", 0) + "|"
            + choice.optString("packName", "");
    }

    private static void notePackHash(JSONObject choice,
            TLRPC.TL_messages_stickerSet set) {
        if (set == null || set.set == null) {
            return;
        }
        String packKey = iconPackKey(choice);
        Integer previous = iconPackHash.put(packKey, set.set.hash);
        if (previous != null && previous.intValue() != set.set.hash) {
            java.util.Iterator<String> keys =
                iconBitmapCache.keySet().iterator();
            int dropped = 0;
            while (keys.hasNext()) {
                String key = keys.next();
                String[] parts = key.split("\\|", -1);
                if (parts.length == 5 && packKey.equals(
                        parts[0] + "|" + parts[2] + "|" + parts[3])) {
                    keys.remove();
                    dropped++;
                }
            }
            iconPreloadSignature = null;
            log("icon cache invalidated pack="
                + choice.optString("packName", "")
                + " hash=" + previous + "->" + set.set.hash
                + " dropped=" + dropped);
        }
    }

    public static void preloadIcons(final Context context) {
        try {
            Context app = appContext(context);
            if (app == null) {
                log("icon preload skipped reason=no-context");
                return;
            }
            JSONArray presets = presets(root(app));
            StringBuilder signature = new StringBuilder();
            ArrayList<JSONObject> choices = new ArrayList<JSONObject>();
            for (int i = 0; i < presets.length(); i++) {
                JSONObject preset = presets.optJSONObject(i);
                JSONObject choice = stickerChoice(preset);
                if (choice != null) {
                    choices.add(choice);
                    signature.append(iconKey(choice)).append(';');
                }
            }
            String sig = signature.toString();
            if (sig.equals(iconPreloadSignature)) {
                return;
            }
            iconPreloadSignature = sig;
            int loaded = 0;
            int hits = 0;
            for (JSONObject choice : choices) {
                if (iconBitmapCache.containsKey(iconKey(choice))) {
                    hits++;
                    continue;
                }
                BackupImageView image = new BackupImageView(app);
                image.getImageReceiver()
                    .setAllowLoadingOnAttachedOnly(false);
                loadStickerImage(image, choice, 28, null);
                loaded++;
            }
            log("icon preload start icons=" + choices.size()
                + " loading=" + loaded + " hits=" + hits);
        } catch (Throwable t) {
            QuantaLog.e(TAG, "[presets] icon preload failed", t);
        }
    }

    private static void setStickerImage(BackupImageView image,
            TLRPC.Document document) {
        TLRPC.PhotoSize thumb = null;
        if (document.thumbs != null) {
            for (TLRPC.PhotoSize size : document.thumbs) {
                if (size != null && !"s".equals(size.type)
                        && (thumb == null
                            || size.w * size.h > thumb.w * thumb.h)) {
                    thumb = size;
                }
            }
        }
        String mime = document.mime_type == null
            ? "" : document.mime_type;
        boolean animated = mime.contains("tgsticker")
            || mime.contains("webm");
        log("sticker image doc=" + document.id + " mime=" + mime
            + " thumb=" + (thumb == null ? "none" : thumb.type));
        if (animated && thumb != null) {
            image.setImage(ImageLocation.getForDocument(document),
                "160_160",
                ImageLocation.getForDocument(thumb, document),
                null, null, document);
        } else if (thumb != null) {
            image.setImage(
                ImageLocation.getForDocument(thumb, document),
                "160_160", "webp", null, document);
        } else {
            image.setImage(ImageLocation.getForDocument(document),
                "160_160", mime.contains("tgsticker") ? "tgs" : "webp",
                null, document);
        }
    }

    private static void loadStickerImage(final BackupImageView image,
            final JSONObject choice, final int size,
            final FrameLayout avatar) {
        final long docId = choice == null ? 0
            : choice.optLong("docId", 0);
        if (docId == 0) {
            log("sticker fallback reason=no-doc-id");
            return;
        }
        image.setTag(docId);
        final String key = iconKey(choice);
        Bitmap bitmap = iconBitmapCache.get(key);
        if (bitmap != null && !bitmap.isRecycled()) {
            image.setImageBitmap(bitmap);
            applyStickerBackground(avatar, bitmap, docId);
            log("icon cache hit doc=" + docId);
            return;
        }
        try {
            image.getImageReceiver().setDelegate(
                new org.telegram.messenger.ImageReceiver
                        .ImageReceiverDelegate() {
                    public void didSetImage(
                            org.telegram.messenger.ImageReceiver receiver,
                            boolean set, boolean thumb, boolean memCache) {
                        Bitmap loaded = receiver.getBitmap();
                        if (set && !thumb && loaded != null
                                && !loaded.isRecycled()) {
                            iconBitmapCache.put(key, loaded);
                            applyStickerBackground(avatar, loaded,
                                docId);
                            log("icon cached doc=" + docId
                                + " size=" + loaded.getWidth() + "x"
                                + loaded.getHeight());
                        }
                    }
                });
        } catch (Throwable t) {
            QuantaLog.e(TAG, "[presets] icon delegate failed", t);
        }
        String packEarly = choice.optString("packName", "");
        int indexEarly = choice.optInt("index", -1);
        if (packEarly.length() > 0 && indexEarly >= 0) {
            try {
                // Same loading method exteraGram PluginCell uses for
                // plugin icon stickers.
                image.getImageReceiver().setAutoRepeat(1);
                MediaDataController.getInstance(UserConfig.selectedAccount)
                    .setPlaceholderImageByIndex(image, packEarly,
                        indexEarly, "160_160");
                log("sticker load start doc=" + docId + " pack=" + packEarly
                    + " index=" + indexEarly + " method=placeholder");
                return;
            } catch (Throwable t) {
                QuantaLog.e(TAG, "[presets] sticker placeholder failed doc="
                    + docId, t);
            }
        }
        TLRPC.Document cached = stickerCache.get(docId);
        if (cached != null) {
            setStickerImage(image, cached);
            return;
        }
        String packName = choice.optString("packName", "");
        int index = choice.optInt("index", -1);
        try {
            MediaDataController media = MediaDataController.getInstance(
                UserConfig.selectedAccount);
            if (media != null && packName.length() > 0) {
                TLRPC.TL_messages_stickerSet installed =
                    media.getStickerSetByName(packName);
                notePackHash(choice, installed);
                TLRPC.Document found = findSticker(
                    installed, docId, index);
                if (found != null) {
                    stickerCache.put(docId, found);
                    setStickerImage(image, found);
                    log("sticker loaded doc=" + docId
                        + " source=installed-pack");
                    return;
                }
            }
            TLGen_InputStickerSet input;
            if (packName.length() > 0) {
                TLGen_InputStickerSet_inputStickerSetShortName shortName =
                    new TLGen_InputStickerSet_inputStickerSetShortName();
                shortName.short_name = packName;
                input = shortName;
            } else if (choice.optLong("packId", 0) != 0) {
                TLGen_InputStickerSet_inputStickerSetID byId =
                    new TLGen_InputStickerSet_inputStickerSetID();
                byId.id = choice.optLong("packId", 0);
                byId.access_hash = choice.optLong("packAccess", 0);
                input = byId;
            } else {
                log("sticker fallback doc=" + docId
                    + " reason=no-pack");
                return;
            }
            if (media == null) {
                log("sticker fallback doc=" + docId
                    + " reason=no-controller");
                return;
            }
            synchronized (stickerWaiters) {
                ArrayList<Object[]> waiters = stickerWaiters.get(docId);
                if (waiters != null) {
                    waiters.add(new Object[]{image, avatar});
                    log("sticker wait doc=" + docId
                        + " queued=" + waiters.size());
                    return;
                }
                waiters = new ArrayList<Object[]>();
                waiters.add(new Object[]{image, avatar});
                stickerWaiters.put(docId, waiters);
            }
            media.getStickerSet(input, null, false,
                new org.telegram.messenger.Utilities.Callback<
                        TLRPC.TL_messages_stickerSet>() {
                    public void run(
                            TLRPC.TL_messages_stickerSet result) {
                        final ArrayList<Object[]> waiters;
                        synchronized (stickerWaiters) {
                            waiters = stickerWaiters.remove(docId);
                        }
                        notePackHash(choice, result);
                        final TLRPC.Document found = findSticker(result,
                            docId, index);
                        if (found == null) {
                            log("sticker fallback doc=" + docId
                                + " reason=pack-missing waiters="
                                + (waiters == null ? 0 : waiters.size()));
                            return;
                        }
                        stickerCache.put(docId, found);
                        QuantaClient.post(new Runnable() {
                            public void run() {
                                int applied = 0;
                                if (waiters != null) {
                                    for (Object[] waiter : waiters) {
                                        BackupImageView target =
                                            (BackupImageView) waiter[0];
                                        if (Long.valueOf(docId)
                                                .equals(target.getTag())) {
                                            setStickerImage(target, found);
                                            applied++;
                                        }
                                    }
                                }
                                log("sticker loaded doc=" + docId
                                    + " source=pack-fetch applied="
                                    + applied);
                            }
                        });
                    }
                });
        } catch (Throwable t) {
            synchronized (stickerWaiters) {
                stickerWaiters.remove(docId);
            }
            QuantaLog.e(TAG, "[presets] sticker load failed doc="
                + docId, t);
            log("sticker fallback doc=" + docId + " reason=error");
        }
    }

    private static GradientDrawable tintedCircle() {
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(Theme.getColor(Theme.key_windowBackgroundGray));
        return bg;
    }

    private static boolean hasTransparentEdge(Bitmap bitmap) {
        if (bitmap == null || !bitmap.hasAlpha()) {
            return false;
        }
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        int stepX = Math.max(1, width / 32);
        int stepY = Math.max(1, height / 32);
        for (int x = 0; x < width; x += stepX) {
            if ((bitmap.getPixel(x, 0) >>> 24) < 245
                    || (bitmap.getPixel(x, height - 1) >>> 24) < 245) {
                return true;
            }
        }
        for (int y = 0; y < height; y += stepY) {
            if ((bitmap.getPixel(0, y) >>> 24) < 245
                    || (bitmap.getPixel(width - 1, y) >>> 24) < 245) {
                return true;
            }
        }
        return false;
    }

    private static void applyStickerBackground(final FrameLayout avatar,
            final Bitmap bitmap, final long docId) {
        if (avatar == null || bitmap == null || bitmap.isRecycled()) {
            return;
        }
        final boolean transparent = hasTransparentEdge(bitmap);
        Runnable apply = new Runnable() {
            public void run() {
                avatar.setBackground(transparent ? tintedCircle() : null);
                log("icon background doc=" + docId
                    + " transparent=" + transparent);
            }
        };
        if (avatar.isAttachedToWindow()
                && android.os.Looper.myLooper()
                    == android.os.Looper.getMainLooper()) {
            apply.run();
        } else {
            QuantaClient.postView(avatar, apply);
        }
    }

    public static FrameLayout avatarView(Context context,
            JSONObject preset, int size) {
        FrameLayout avatar = new FrameLayout(context);
        avatar.setBackground(tintedCircle());
        String icon = preset == null ? "initial"
            : preset.optString("icon", "initial");
        if (preset != null && "p1".equals(preset.optString("id"))
                && stickerChoice(preset) == null) {
            icon = "drawable:msg_plugins_solar";
        }
        String name = preset == null ? "M" : presetName(preset);
        JSONObject sticker = stickerChoice(preset);
        if (sticker != null) {
            BackupImageView image = new BackupImageView(context);
            image.setRoundRadius(dp(size / 2));
            avatar.addView(image, frameLp(size, size,
                Gravity.CENTER, 0, 0, 0, 0));
            loadStickerImage(image, sticker, size, avatar);
        } else if (icon.startsWith("drawable:")) {
            ImageView image = new ImageView(context);
            int id = drawableId(context, icon.substring(9));
            if (id != 0) {
                image.setImageResource(id);
                image.setColorFilter(Theme.getColor(
                    Theme.key_windowBackgroundWhiteBlackText));
            }
            int iconSize = Math.max(16, size * 55 / 100);
            avatar.addView(image, frameLp(iconSize, iconSize,
                Gravity.CENTER, 0, 0, 0, 0));
        } else {
            String label = icon.startsWith("emoji:")
                ? icon.substring(6)
                : name.length() > 0
                    ? name.substring(0, 1).toUpperCase(Locale.US) : "P";
            TextView labelView = text(context, label,
                Math.max(14, size * 42 / 100),
                "key_featuredStickers_buttonText", true);
            labelView.setGravity(Gravity.CENTER);
            labelView.setTextColor(Theme.getColor(
                Theme.key_windowBackgroundWhiteGrayText));
            avatar.addView(labelView, frameLp(-1, -1,
                Gravity.CENTER, 0, 0, 0, 0));
        }
        return avatar;
    }



    private static void drawMorphBackdrop(ViewGroup decor, Canvas canvas,
            View menu, View anchorToSkip) {
        canvas.drawColor(Theme.getColor(
            Theme.key_windowBackgroundGray));
        if (decor == null) {
            return;
        }
        for (int i = 0; i < decor.getChildCount(); i++) {
            View child = decor.getChildAt(i);
            if (child == menu || child == anchorToSkip
                    || child.getVisibility() != View.VISIBLE) {
                continue;
            }
            canvas.save();
            canvas.translate(child.getLeft(), child.getTop());
            try {
                child.draw(canvas);
            } catch (Throwable t) {
                if (!backdropDrawFailed) {
                    backdropDrawFailed = true;
                    QuantaLog.e(TAG, "[presets] morph backdrop child draw"
                        + " failed child=" + child.getClass().getName(), t);
                }
            }
            canvas.restore();
        }
    }

    // First glass selector open used to pay class loading, proxy class
    // generation and every reflective lookup synchronously on the tap,
    // which the client selectors never do. Resolve and cache all of it
    // once, prewarmed shortly after a Quanta settings page opens.
    private static Class<?> morphClass;
    private static Class<?> morphBackdropClass;
    private static java.lang.reflect.Constructor<?> morphCtor;
    private static final java.util.HashMap<String, Method> morphMethods =
        new java.util.HashMap<>();
    private static Method checkRowMethod;
    private static boolean rowFactoryResolved;
    private static java.lang.reflect.Constructor<?> subItemCtor;
    private static Method subItemTextIcon;
    private static Method subItemChecked;
    private static boolean glassPrewarmed;

    private static Method morphMethod(Class<?> cls, String name,
            Class<?>... types) throws Exception {
        Method method = morphMethods.get(name);
        if (method == null
                || !method.getDeclaringClass().isAssignableFrom(cls)) {
            method = cls.getMethod(name, types);
            morphMethods.put(name, method);
        }
        return method;
    }

    private static void resolveMorph() {
        if (morphClass != null) {
            return;
        }
        try {
            morphClass = Class.forName(
                "org.telegram.ui.Gifts.GiftMarketMorphMenu");
            morphBackdropClass = Class.forName(
                "org.telegram.ui.Gifts.GiftMarketMorphMenu$Backdrop");
            morphCtor = morphClass.getConstructor(Context.class,
                View.class, Theme.ResourcesProvider.class,
                morphBackdropClass);
        } catch (Throwable t) {
            morphClass = QuantaMorphMenu.class;
            morphBackdropClass = null;
            morphCtor = null;
        }
    }

    private static void resolveRowFactory() throws Exception {
        if (subItemCtor != null) {
            return;
        }
        if (!rowFactoryResolved) {
            rowFactoryResolved = true;
            try {
                checkRowMethod = Class.forName(
                    "org.telegram.ui.Dictation.DictationController")
                    .getMethod("makeCheckRow", Context.class,
                        CharSequence.class, int.class, boolean.class);
            } catch (Throwable t) {
                checkRowMethod = null;
            }
        }
        Class<?> rowClass = Class.forName(
            "org.telegram.ui.ActionBar.ActionBarMenuSubItem");
        subItemCtor = rowClass.getConstructor(Context.class,
            int.class, boolean.class, boolean.class,
            Theme.ResourcesProvider.class);
        subItemTextIcon = rowClass.getMethod("setTextAndIcon",
            CharSequence.class, int.class);
        subItemChecked = rowClass.getMethod("setChecked",
            boolean.class);
    }

    private static View makeSelectorRow(Context context,
            CharSequence text, int icon, int textColor,
            boolean checked) throws Exception {
        resolveRowFactory();
        if (icon == 0 && checkRowMethod != null) {
            try {
                return (View) checkRowMethod.invoke(null, context,
                    text, textColor, checked);
            } catch (Throwable t) {
                checkRowMethod = null;
            }
        }
        Object item = subItemCtor.newInstance(context,
            icon != 0 ? 0 : 2, false, false, null);
        subItemTextIcon.invoke(item, text, icon);
        if (icon == 0) {
            subItemChecked.invoke(item, checked);
        }
        return (View) item;
    }

    public static void prewarmGlassSelector(Context context) {
        if (glassPrewarmed || context == null) {
            return;
        }
        glassPrewarmed = true;
        QuantaClient.postDelayed(new Runnable() {
            public void run() {
                long start = System.nanoTime();
                try {
                    resolveMorph();
                    resolveRowFactory();
                    String[] names = {"setMinWidth", "setMaxHeight",
                        "setAnchorFill", "setKeepAnchorBackground",
                        "setAnchorSync", "setOnClosed", "addRow",
                        "open", "close", "isClosing"};
                    Class<?>[][] types = {{int.class}, {int.class},
                        {int.class}, {boolean.class}, {Runnable.class},
                        {Runnable.class},
                        {View.class, int.class, Runnable.class}, {},
                        {Runnable.class}, {}};
                    for (int i = 0; i < names.length; i++) {
                        try {
                            morphMethod(morphClass, names[i], types[i]);
                        } catch (Throwable ignored) {
                        }
                    }
                    if (morphCtor != null) {
                        Proxy.newProxyInstance(
                            morphBackdropClass.getClassLoader(),
                            new Class<?>[]{morphBackdropClass},
                            new InvocationHandler() {
                                public Object invoke(Object proxy,
                                        Method method, Object[] args) {
                                    Object objectResult =
                                        QuantaClient.proxyObjectMethod(
                                            proxy, method, args);
                                    return objectResult
                                            != QuantaClient.proxyUnhandled
                                        ? objectResult
                                        : QuantaClient.proxyDefault(method);
                                }
                            });
                    }
                    log("glass selector prewarm ms="
                        + (System.nanoTime() - start) / 1000000
                        + " client=" + (morphCtor != null));
                } catch (Throwable t) {
                    log("glass selector prewarm failed reason="
                        + t.getClass().getSimpleName());
                }
            }
        }, 300);
    }

    private static Object createMorphMenu(final Context context,
            final View anchor, final ViewGroup decor,
            final View[] menuHolder, final boolean excludeAnchor,
            final String[] selectorHolder, String source) {
        resolveMorph();
        if (morphCtor != null) {
            try {
                Object backdrop = Proxy.newProxyInstance(
                    morphBackdropClass.getClassLoader(),
                    new Class<?>[]{morphBackdropClass},
                    new InvocationHandler() {
                        public Object invoke(Object proxy, Method method,
                                Object[] args) {
                            Object objectResult =
                                QuantaClient.proxyObjectMethod(
                                    proxy, method, args);
                            if (objectResult
                                    != QuantaClient.proxyUnhandled) {
                                return objectResult;
                            }
                            if ("draw".equals(method.getName())
                                    && args != null && args.length == 1
                                    && args[0] instanceof Canvas) {
                                drawMorphBackdrop(decor,
                                    (Canvas) args[0], menuHolder[0],
                                    excludeAnchor ? anchor : null);
                            }
                            return QuantaClient.proxyDefault(method);
                        }
                    });
                Object menu = morphCtor.newInstance(context, anchor,
                    null, backdrop);
                selectorHolder[0] = "GiftMarketMorphMenu";
                log(source + " selector client=GiftMarketMorphMenu");
                return menu;
            } catch (Throwable t) {
                Throwable cause =
                    t instanceof java.lang.reflect.InvocationTargetException
                    && ((java.lang.reflect.InvocationTargetException) t)
                        .getTargetException() != null
                    ? ((java.lang.reflect.InvocationTargetException) t)
                        .getTargetException() : t;
                log(source + " selector bundled=QuantaMorphMenu"
                    + " clientMissing="
                    + cause.getClass().getSimpleName());
                morphClass = QuantaMorphMenu.class;
                morphBackdropClass = null;
                morphCtor = null;
                morphMethods.clear();
            }
        } else {
            log(source + " selector bundled=QuantaMorphMenu"
                + " clientMissing=cached");
        }
        selectorHolder[0] = "QuantaMorphMenu";
        return new QuantaMorphMenu(context, anchor, null,
            new QuantaMorphMenu.Backdrop() {
                public void draw(Canvas canvas) {
                    drawMorphBackdrop(decor, canvas, menuHolder[0],
                        excludeAnchor ? anchor : null);
                }
            });
    }

    private static WeakReference<View> selectorMenu;
    private static final java.util.List<View> selectorRows =
        new java.util.ArrayList<>();
    private static View selectorDragSelected;

    private static View openGlassMenu() {
        View menu = titleMenu == null ? null : titleMenu.get();
        if (menu != null && menu.isAttachedToWindow()) {
            return menu;
        }
        menu = selectorMenu == null ? null : selectorMenu.get();
        return menu != null && menu.isAttachedToWindow() ? menu : null;
    }

    public static boolean isGlassMenuOpen() {
        return openGlassMenu() != null;
    }

    public static boolean handleGlassBack(boolean invoked, String label) {
        View menu = openGlassMenu();
        if (menu == null) {
            return false;
        }
        String kind = titleMenu != null && titleMenu.get() == menu
            ? "title" : "selector";
        try {
            Object closing = morphMethod(menu.getClass(), "isClosing")
                .invoke(menu);
            if (Boolean.TRUE.equals(closing)) {
                log(label + " glass back kind=" + kind
                    + " invoked=" + invoked + " already-closing");
                return true;
            }
        } catch (Throwable ignored) {
        }
        log(label + " glass back kind=" + kind + " invoked=" + invoked);
        if (invoked) {
            try {
                morphMethod(menu.getClass(), "close", Runnable.class)
                    .invoke(menu, (Runnable) null);
                log(label + " glass back close success");
            } catch (Throwable t) {
                QuantaLog.e(TAG, label + " glass back close failed", t);
            }
        }
        return true;
    }

    // Glass menus live on the decor view, so fragment navigation (swipe
    // gesture, back, row action opening a fragment) never removes them:
    // they stay visible over the new fragment, and a cancelled close
    // animation never runs its removal either. Watch the real anchor (or
    // the current fragment view when there is no anchor row); when it
    // detaches or stops being shown, force-remove menu + synthetic anchor
    // and run the closed cleanup exactly once, whichever path gets there
    // first. Hidden, not only detached: closing message selection with a
    // back gesture hides the bottom Forward button inside the same chat
    // fragment, so it never detaches and the menu outlived selection.
    private static void guardGlassMenu(final Object menu,
            final View anchor, final ViewGroup decor,
            View anchorTarget, Activity activity, final String label,
            final Runnable onClosed) throws Exception {
        View watch = anchorTarget != null
            && anchorTarget.isAttachedToWindow() ? anchorTarget : null;
        if (watch == null) {
            try {
                Object fragment = Class.forName(
                    "org.telegram.ui.LaunchActivity")
                    .getMethod("getLastFragment").invoke(null);
                Object view = fragment == null ? null : fragment
                    .getClass().getMethod("getFragmentView")
                    .invoke(fragment);
                if (view instanceof View
                        && ((View) view).isAttachedToWindow()) {
                    watch = (View) view;
                }
            } catch (Throwable t) {
                log(label + " glass guard watch failed reason="
                    + t.getClass().getSimpleName());
            }
        }
        final View watchView = watch;
        final boolean[] done = new boolean[1];
        final View.OnAttachStateChangeListener[] listener =
            new View.OnAttachStateChangeListener[1];
        final ViewTreeObserver.OnGlobalLayoutListener[] layoutListener =
            new ViewTreeObserver.OnGlobalLayoutListener[1];
        final Runnable teardown = new Runnable() {
            public void run() {
                if (done[0]) {
                    return;
                }
                done[0] = true;
                if (watchView != null && listener[0] != null) {
                    watchView.removeOnAttachStateChangeListener(
                        listener[0]);
                }
                if (layoutListener[0] != null) {
                    ViewTreeObserver observer = decor.getViewTreeObserver();
                    if (observer.isAlive()) {
                        observer.removeOnGlobalLayoutListener(
                            layoutListener[0]);
                    }
                }
                if (onClosed != null) {
                    onClosed.run();
                }
            }
        };
        morphMethod(menu.getClass(), "setOnClosed", Runnable.class)
            .invoke(menu, teardown);
        if (watchView == null) {
            log(label + " glass guard watch=none");
            return;
        }
        // Deferred: both callers run inside detach/layout dispatch,
        // where removing decor children mid-traversal can leave a
        // null child in the decor for the next layout pass.
        final Runnable forceRemove = new Runnable() {
            public void run() {
                QuantaClient.postView(decor, new Runnable() {
                    public void run() {
                        if (done[0]) {
                            return;
                        }
                        if (menu instanceof View
                                && ((View) menu).getParent() == decor) {
                            decor.removeView((View) menu);
                        }
                        if (anchor.getParent() == decor) {
                            decor.removeView(anchor);
                        }
                        teardown.run();
                    }
                });
            }
        };
        listener[0] = new View.OnAttachStateChangeListener() {
            public void onViewAttachedToWindow(View view) {
            }

            public void onViewDetachedFromWindow(View view) {
                log(label + " glass teardown anchor-detached");
                forceRemove.run();
            }
        };
        watchView.addOnAttachStateChangeListener(listener[0]);
        // isShown walks the visibility chain, so a parent container going
        // GONE (selection bottom bar, keyboard closing over it) counts.
        // Layout passes fire for both, unlike attach state.
        layoutListener[0] =
            new ViewTreeObserver.OnGlobalLayoutListener() {
                public void onGlobalLayout() {
                    if (!done[0] && !watchView.isShown()) {
                        log(label + " glass teardown anchor-hidden");
                        forceRemove.run();
                    }
                }
            };
        decor.getViewTreeObserver().addOnGlobalLayoutListener(
            layoutListener[0]);
        log(label + " glass guard watch="
            + (watchView == anchorTarget ? "anchor" : "fragment"));
    }

    // The IME window sits above the activity decor, so a full-height
    // glass menu anchored near the bottom (Forward button in selection
    // mode) extends behind the keyboard. Size the menu container to the
    // visible window frame instead: client and bundled menus both clamp
    // their rect to their own height, keeping every row above the IME.
    private static int visibleMenuHeight(ViewGroup decor, String label) {
        Rect visible = new Rect();
        decor.getWindowVisibleDisplayFrame(visible);
        int[] decorLoc = new int[2];
        decor.getLocationInWindow(decorLoc);
        int height = visible.bottom - decorLoc[1];
        if (height <= 0 || height > decor.getHeight()) {
            height = decor.getHeight();
        }
        if (height < decor.getHeight()) {
            log(label + " glass visibleHeight=" + height
                + " decorHeight=" + decor.getHeight()
                + " keyboardInset=" + (decor.getHeight() - height));
        }
        return height;
    }

    private static int selectorTextWidth(View view, boolean subtitle) {
        try {
            Object width = view.getClass().getMethod(
                subtitle ? "getTextWidth" : "finalWidth").invoke(view);
            if (width instanceof Number
                    && ((Number) width).intValue() > 0) {
                return ((Number) width).intValue();
            }
        } catch (Throwable ignored) {
        }
        return view.getWidth();
    }

    private static int[] placeSelectorAnchor(View decor, View cell,
            View valueView, boolean subtitle) {
        int[] decorLoc = new int[2];
        int[] cellLoc = new int[2];
        decor.getLocationInWindow(decorLoc);
        cell.getLocationInWindow(cellLoc);
        int textWidth = selectorTextWidth(valueView, subtitle);
        int height = dp(subtitle ? 26 : 34);
        int left = cellLoc[0] - decorLoc[0] - dp(6) + (subtitle
            ? valueView.getLeft()
            : org.telegram.messenger.LocaleController.isRTL
                ? valueView.getLeft()
                : valueView.getRight() - textWidth);
        int top = cellLoc[1] - decorLoc[1] + (subtitle
            ? valueView.getTop() : (cell.getHeight() - height) / 2);
        return new int[]{left, top, textWidth + dp(12), height};
    }

    public static boolean showGlassSelector(final Context context,
            final View anchorTarget, final String title,
            final CharSequence[] options, final int current,
            final boolean skipSame, final String label,
            final int[] icons,
            final java.util.function.IntConsumer onPick,
            final Runnable onCancel) {
        final long selectorStart = System.nanoTime();
        log(label + " selector tap title=" + title + " current=" + current
            + " options=" + (options == null ? 0 : options.length));
        Activity activity = activityContext(context);
        if (activity == null || activity.isFinishing()
                || activity.isDestroyed() || options == null
                || options.length == 0) {
            log(label + " selector rejected reason=no-activity-or-empty");
            return false;
        }
        if (selectorMenu != null && selectorMenu.get() != null
                && selectorMenu.get().getParent() != null) {
            log(label + " selector rejected already-open");
            return true;
        }
        final ViewGroup decor = (ViewGroup) activity.getWindow()
            .getDecorView();
        final View anchor = new View(activity);
        final View[] menuHolder = new View[1];
        final boolean[] picked = new boolean[1];
        try {
            int[] decorLoc = new int[2];
            decor.getLocationInWindow(decorLoc);
            int anchorLeft;
            int anchorTop;
            int anchorWidth;
            int anchorHeight = dp(34);
            View valueView = null;
            boolean subtitle = false;
            if (anchorTarget != null
                    && anchorTarget.isAttachedToWindow()) {
                for (String field : new String[]{"valueTextView",
                        "subtitleView"}) {
                    try {
                        java.lang.reflect.Field f = anchorTarget.getClass()
                            .getField(field);
                        Object value = f.get(anchorTarget);
                        if (value instanceof View
                                && ((View) value).getVisibility()
                                    == View.VISIBLE
                                && ((View) value).getWidth() > 0) {
                            valueView = (View) value;
                            subtitle = "subtitleView".equals(field);
                            break;
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
            final View selectorValueView = valueView;
            final boolean selectorSubtitle = subtitle;
            if (valueView != null) {
                int[] rect = placeSelectorAnchor(decor, anchorTarget,
                    valueView, subtitle);
                anchorLeft = rect[0];
                anchorTop = rect[1];
                anchorWidth = rect[2];
                anchorHeight = rect[3];
                log(label + " selector anchor kind="
                    + (subtitle ? "subtitle" : "value")
                    + " width=" + anchorWidth + " height=" + anchorHeight
                    + " left=" + anchorLeft + " top=" + anchorTop);
            } else if (anchorTarget != null
                    && anchorTarget.isAttachedToWindow()) {
                int[] targetLoc = new int[2];
                anchorTarget.getLocationInWindow(targetLoc);
                anchorWidth = Math.min(anchorTarget.getWidth(), dp(160));
                anchorLeft = targetLoc[0] - decorLoc[0]
                    + anchorTarget.getWidth() - anchorWidth;
                anchorTop = targetLoc[1] - decorLoc[1]
                    + (anchorTarget.getHeight() - anchorHeight) / 2;
            } else {
                anchorWidth = dp(160);
                anchorLeft = (decor.getWidth() - anchorWidth) / 2;
                anchorTop = decor.getHeight() / 3;
            }
            FrameLayout.LayoutParams anchorLp =
                new FrameLayout.LayoutParams(anchorWidth, anchorHeight,
                    Gravity.TOP | Gravity.LEFT);
            anchorLp.leftMargin = anchorLeft;
            anchorLp.topMargin = anchorTop;
            decor.addView(anchor, anchorLp);
            anchor.layout(anchorLeft, anchorTop,
                anchorLeft + anchorWidth, anchorTop + anchorHeight);
            final String[] selectorHolder = {"GiftMarketMorphMenu"};
            Object menu = createMorphMenu(activity, anchor, decor,
                menuHolder, false, selectorHolder, label + " selector");
            Class<?> menuClass = menu.getClass();
            menuHolder[0] = (View) menu;
            selectorMenu = new WeakReference<View>(menuHolder[0]);
            morphMethod(menuClass, "setMinWidth", int.class).invoke(menu, 220);
            final int menuHeight = visibleMenuHeight(decor,
                label + " selector");
            int maxHeight = menuHeight > dp(16)
                ? (int) ((menuHeight - dp(16))
                    / AndroidUtilities.density) : 400;
            morphMethod(menuClass, "setMaxHeight", int.class)
                .invoke(menu, maxHeight);
            morphMethod(menuClass, "setAnchorFill", int.class).invoke(menu, 0);
            morphMethod(menuClass, "setKeepAnchorBackground", boolean.class)
                .invoke(menu, true);
            if (selectorValueView != null) {
                try {
                    morphMethod(menuClass, "setAnchorSync", Runnable.class)
                        .invoke(menu, new Runnable() {
                            public void run() {
                                if (anchorTarget == null
                                        || !anchorTarget
                                            .isAttachedToWindow()
                                        || anchor.getParent() != decor) {
                                    return;
                                }
                                int[] rect = placeSelectorAnchor(decor,
                                    anchorTarget, selectorValueView,
                                    selectorSubtitle);
                                FrameLayout.LayoutParams lp =
                                    (FrameLayout.LayoutParams)
                                        anchor.getLayoutParams();
                                lp.leftMargin = rect[0];
                                lp.topMargin = rect[1];
                                lp.width = rect[2];
                                lp.height = rect[3];
                                anchor.setLayoutParams(lp);
                                anchor.layout(rect[0], rect[1],
                                    rect[0] + rect[2], rect[1] + rect[3]);
                            }
                        });
                    log(label + " selector anchorSync=true");
                } catch (Throwable t) {
                    log(label + " selector anchorSync=false reason="
                        + t.getClass().getSimpleName());
                }
            }
            guardGlassMenu(menu, anchor, decor, anchorTarget, activity,
                label + " selector", new Runnable() {
                    public void run() {
                        if (anchor.getParent() == decor) {
                            decor.removeView(anchor);
                        }
                        if (selectorMenu != null
                                && selectorMenu.get() == menuHolder[0]) {
                            selectorMenu = null;
                        }
                        selectorRows.clear();
                        selectorDragSelected = null;
                        log(label + " selector closed selector="
                            + selectorHolder[0] + " picked=" + picked[0]);
                        if (!picked[0]) {
                            log(label + " selector cancelled");
                            if (onCancel != null) {
                                onCancel.run();
                            }
                        }
                    }
                });
            int textColor = Theme.getColor(
                Theme.key_windowBackgroundWhiteBlackText);
            selectorRows.clear();
            selectorDragSelected = null;
            for (int i = 0; i < options.length; i++) {
                final int index = i;
                View row = makeSelectorRow(activity, options[i],
                    icons != null && i < icons.length ? icons[i] : 0,
                    textColor, index == current);
                int icon = icons != null && i < icons.length
                    ? icons[i] : 0;
                selectorRows.add(row);
                morphMethod(menuClass, "addRow", View.class, int.class,
                    Runnable.class).invoke(menu, row,
                        icon != 0 ? 48 : 44, new Runnable() {
                        public void run() {
                            picked[0] = true;
                            log(label + " selector picked index=" + index
                                + " current=" + current
                                + " selector=" + selectorHolder[0]);
                            if (skipSame && index == current) {
                                log(label + " selector same value skipped");
                                return;
                            }
                            if (onPick != null) {
                                onPick.accept(index);
                            }
                        }
                    });
            }
            decor.addView(menuHolder[0], new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                menuHeight));
            morphMethod(menuClass, "open").invoke(menu);
            log(label + " selector shown selector=" + selectorHolder[0]
                + " title=" + title + " current=" + current
                + " ms=" + (System.nanoTime() - selectorStart)
                    / 1000000);
            return true;
        } catch (Throwable t) {
            if (anchor.getParent() == decor) {
                decor.removeView(anchor);
            }
            if (menuHolder[0] != null
                    && menuHolder[0].getParent() == decor) {
                decor.removeView(menuHolder[0]);
            }
            selectorMenu = null;
            QuantaLog.e(TAG, "[presets] " + label
                + " selector failed selector=glass", t);
            return false;
        }
    }

    private static final java.util.List<View> titleMenuRows =
        new java.util.ArrayList<>();
    private static View titleDragSelected;

    public static View showTitleMenu(final Context context,
            final View anchorTarget, final boolean drag) {
        log("title menu " + (drag ? "long-press drag" : "tap"));
        if (!enabled(context)) {
            log("title menu rejected experimental off");
            return null;
        }
        final Activity activity = activityContext(context);
        if (activity == null || activity.isFinishing()
                || activity.isDestroyed() || anchorTarget == null
                || !anchorTarget.isAttachedToWindow()) {
            log("title menu failed reason=no-activity-or-detached");
            QuantaClient.bulletinUi("error",
                str("plugin_presets", "Plugin Presets"));
            return null;
        }
        if (titleMenu != null && titleMenu.get() != null
                && titleMenu.get().getParent() != null) {
            log("title menu rejected already-open");
            return null;
        }
        clearBadge(activity, "title");
        final ViewGroup decor = (ViewGroup) activity.getWindow()
            .getDecorView();
        final View[] menuHolder = new View[1];
        final View anchor = new View(activity);
        try {
            int[] decorLoc = new int[2];
            int[] targetLoc = new int[2];
            decor.getLocationInWindow(decorLoc);
            anchorTarget.getLocationInWindow(targetLoc);
            int anchorWidth = Math.max(dp(80), anchorTarget.getWidth());
            int anchorHeight = Math.max(dp(34), anchorTarget.getHeight());
            int anchorLeft = targetLoc[0] - decorLoc[0];
            int anchorTop = targetLoc[1] - decorLoc[1]
                + anchorHeight + dp(4);
            FrameLayout.LayoutParams anchorLp =
                new FrameLayout.LayoutParams(anchorWidth, anchorHeight,
                    Gravity.TOP | Gravity.LEFT);
            anchorLp.leftMargin = anchorLeft;
            anchorLp.topMargin = anchorTop;
            decor.addView(anchor, anchorLp);
            anchor.layout(anchorLeft, anchorTop,
                anchorLeft + anchorWidth, anchorTop + anchorHeight);
            final String[] selectorHolder = {"GiftMarketMorphMenu"};
            final Object menu = createMorphMenu(activity, anchor, decor,
                menuHolder, true, selectorHolder, "title menu");
            Class<?> menuClass = menu.getClass();
            menuHolder[0] = (View) menu;
            titleMenu = new WeakReference<View>(menuHolder[0]);
            morphMethod(menuClass, "setMinWidth", int.class).invoke(menu, 220);
            morphMethod(menuClass, "setMaxHeight", int.class).invoke(menu, 400);
            morphMethod(menuClass, "setAnchorFill", int.class).invoke(menu, 0);
            morphMethod(menuClass, "setKeepAnchorBackground", boolean.class)
                .invoke(menu, true);
            guardGlassMenu(menu, anchor, decor, anchorTarget, activity,
                "title menu", new Runnable() {
                    public void run() {
                        if (anchor.getParent() == decor) {
                            decor.removeView(anchor);
                        }
                        if (titleMenu != null
                                && titleMenu.get() == menuHolder[0]) {
                            titleMenu = null;
                        }
                        titleMenuRows.clear();
                        titleDragSelected = null;
                        log("title menu closed selector=" + selectorHolder[0]);
                    }
                });
            titleMenuRows.clear();
            titleDragSelected = null;
            JSONObject root = root(activity);
            JSONArray presets = presets(root);
            String activeId = root.optString("active", "p1");
            Class<?> rowClass = Class.forName(
                "org.telegram.ui.ActionBar.ActionBarMenuSubItem");
            for (int i = 0; i < presets.length(); i++) {
                final JSONObject preset = presets.optJSONObject(i);
                if (preset == null) continue;
                final String id = preset.optString("id");
                boolean active = id.equals(activeId);
                Object row = rowClass.getConstructor(Context.class,
                    int.class, boolean.class, boolean.class,
                    Theme.ResourcesProvider.class).newInstance(
                        activity, 0, false, false, null);
                if ("p1".equals(id)) {
                    rowClass.getMethod("setTextAndIcon",
                        CharSequence.class, int.class).invoke(row,
                            presetName(preset),
                            drawableId(activity, "msg_plugins_solar"));
                    log("title menu row icon preset=" + id
                        + " icon=msg_plugins_solar");
                } else {
                    rowClass.getMethod("setTextAndIcon",
                        CharSequence.class, int.class).invoke(row,
                            presetName(preset), 0);
                    FrameLayout avatar = avatarView(activity, preset, 28);
                    ((ViewGroup) row).addView(avatar, frameLp(28, 28,
                        Gravity.CENTER_VERTICAL | Gravity.LEFT,
                        0, 0, 0, 0));
                    TextView rowText = (TextView) rowClass
                        .getMethod("getTextView").invoke(row);
                    rowText.setPadding(dp(43), 0,
                        active ? dp(43) : 0, 0);
                    log("title menu row icon preset=" + id + " icon="
                        + (stickerChoice(preset) != null
                            ? "sticker" : "letter-fallback"));
                }
                if (active) {
                    rowClass.getMethod("setRightIcon", int.class)
                        .invoke(row, drawableId(activity, "msg_check_s"));
                }
                titleMenuRows.add((View) row);
                morphMethod(menuClass, "addRow", View.class, int.class,
                    Runnable.class).invoke(menu, row, 48, new Runnable() {
                        public void run() {
                            log("title menu preset tap preset=" + id
                                + " active=" + id.equals(activeId));
                            if (id.equals(activeId)) {
                                log("title menu switch rejected already-active"
                                    + " preset=" + id);
                                return;
                            }
                            switchTo(activity, id, true, "plugins-title");
                        }
                    });
            }
            Object create = rowClass.getConstructor(Context.class,
                int.class, boolean.class, boolean.class,
                Theme.ResourcesProvider.class).newInstance(
                    activity, 0, false, false, null);
            rowClass.getMethod("setTextAndIcon", CharSequence.class,
                int.class).invoke(create,
                    str("preset_create", "Create preset"),
                    drawableId(activity, "msg_add"));
            titleMenuRows.add((View) create);
            morphMethod(menuClass, "addRow", View.class, int.class,
                Runnable.class).invoke(menu, create, 48, new Runnable() {
                    public void run() {
                        log("title menu create tap count="
                            + presets(root(activity)).length());
                        if (presets(root(activity)).length()
                                >= MAX_PRESETS) {
                            log("title menu create rejected max="
                                + MAX_PRESETS);
                            QuantaClient.bulletinUi("error",
                                str("preset_max", "Maximum 5 presets"));
                            return;
                        }
                        new EditSheet(activity, null, null).show();
                    }
                });
            Object manage = rowClass.getConstructor(Context.class,
                int.class, boolean.class, boolean.class,
                Theme.ResourcesProvider.class).newInstance(
                    activity, 0, false, false, null);
            rowClass.getMethod("setTextAndIcon", CharSequence.class,
                int.class).invoke(manage,
                    str("manage_presets", "Manage presets"),
                    drawableId(activity, "msg_settings"));
            titleMenuRows.add((View) manage);
            morphMethod(menuClass, "addRow", View.class, int.class,
                Runnable.class).invoke(menu, manage, 48, new Runnable() {
                    public void run() {
                        log("title menu manage tap");
                        openManage(activity);
                    }
                });
            decor.addView(menuHolder[0], new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                visibleMenuHeight(decor, "title menu")));
            morphMethod(menuClass, "open").invoke(menu);
            log("title menu shown selector=" + selectorHolder[0] + " presets="
                + presets.length() + " active=" + activeId
                + " widthDp=220 belowTitle=true drag=" + drag);
            return menuHolder[0];
        } catch (Throwable t) {
            if (anchor.getParent() == decor) decor.removeView(anchor);
            if (menuHolder[0] != null
                    && menuHolder[0].getParent() == decor) {
                decor.removeView(menuHolder[0]);
            }
            titleMenu = null;
            QuantaLog.e(TAG, "[presets] title menu failed"
                + " selector=glass", t);
            QuantaClient.bulletinUi("error",
                str("plugin_presets", "Plugin Presets"));
            return null;
        }
    }

    // The glass morph menu has no drag-selection API. Selection is the
    // rows' own pressed state, release runs the row click.
    private static View dragRows(View menu, java.util.List<View> rows,
            View selected, float rawX, float rawY, int phase,
            String label, View keepInside) {
        if (menu == null) {
            log(label + " drag rejected reason=no-menu phase=" + phase);
            return null;
        }
        View hit = null;
        int[] loc = new int[2];
        for (View row : rows) {
            if (!row.isAttachedToWindow()) continue;
            row.getLocationInWindow(loc);
            if (rawX >= loc[0] && rawX <= loc[0] + row.getWidth()
                    && rawY >= loc[1]
                    && rawY <= loc[1] + row.getHeight()) {
                hit = row;
                break;
            }
        }
        if (phase == 0) {
            if (hit != selected) {
                if (selected != null) selected.setPressed(false);
                selected = hit;
                if (hit != null) {
                    hit.setPressed(true);
                    hit.performHapticFeedback(
                        android.view.HapticFeedbackConstants.CLOCK_TICK);
                }
                log(label + " drag selection index=" + rows.indexOf(hit));
            }
            return selected;
        }
        for (View row : rows) row.setPressed(false);
        if (phase == 3 || (phase == 2 && keepInside != null)) {
            log(label + " drag " + (phase == 3
                ? "release no-drag keep open" : "cancel keep open"));
            return null;
        }
        if (phase == 1 && hit != null && hit.isAttachedToWindow()) {
            log(label + " drag release select index="
                + rows.indexOf(hit));
            hit.performClick();
            return null;
        }
        if (phase == 1 && keepInside != null) {
            int[] sourceLoc = new int[2];
            keepInside.getLocationOnScreen(sourceLoc);
            if (rawX >= sourceLoc[0]
                    && rawX < sourceLoc[0] + keepInside.getWidth()
                    && rawY >= sourceLoc[1]
                    && rawY < sourceLoc[1] + keepInside.getHeight()) {
                log(label + " drag release inside source keep open");
                return null;
            }
        }
        log(label + " drag " + (phase == 1
            ? "release no-selection close" : "cancel close"));
        try {
            morphMethod(menu.getClass(), "close", Runnable.class)
                .invoke(menu, (Runnable) null);
        } catch (Throwable t) {
            QuantaLog.e(TAG, label + " drag close failed", t);
        }
        return null;
    }

    public static void dragTitleMenu(View menu, float rawX, float rawY,
            int phase) {
        titleDragSelected = dragRows(menu, titleMenuRows,
            titleDragSelected, rawX, rawY, phase, "title", null);
    }

    public static void dragGlassSelector(String label, float rawX,
            float rawY, int phase, View keepInside) {
        selectorDragSelected = dragRows(
            selectorMenu == null ? null : selectorMenu.get(),
            selectorRows, selectorDragSelected, rawX, rawY, phase, label,
            keepInside);
    }

    // A long-press opens the menu mid-touch, so the menu never joins
    // that touch stream and drag-select cannot reach its rows. Watch
    // the rest of the stream at the window callback, consume it so the
    // row underneath neither scrolls nor clicks, and restore the
    // original callback on release.
    public static boolean trackGlassDrag(final Activity activity,
            final String label, final View source) {
        if (activity == null || activity.getWindow() == null) {
            log(label + " drag rejected reason=no-window");
            return false;
        }
        final Window window = activity.getWindow();
        final Window.Callback original = window.getCallback();
        if (original == null) {
            log(label + " drag rejected reason=no-callback");
            return false;
        }
        final Window.Callback[] holder = new Window.Callback[1];
        Window.Callback proxy = (Window.Callback) Proxy.newProxyInstance(
            Window.Callback.class.getClassLoader(),
            new Class<?>[]{Window.Callback.class},
            new InvocationHandler() {
                private float startX = Float.NaN;
                private float startY = Float.NaN;
                private boolean armed;
                private boolean sourceCancelled;

                private void cancelSource(MotionEvent event) {
                    if (sourceCancelled) return;
                    sourceCancelled = true;
                    MotionEvent cancel = MotionEvent.obtain(event);
                    cancel.setAction(MotionEvent.ACTION_CANCEL);
                    try {
                        original.dispatchTouchEvent(cancel);
                    } catch (Throwable t) {
                        QuantaLog.e(TAG, label
                            + " drag source cancel failed", t);
                    } finally {
                        cancel.recycle();
                    }
                    if (source != null) {
                        source.setPressed(false);
                        source.jumpDrawablesToCurrentState();
                    }
                    log(label + " drag source ripple cleared");
                }

                public Object invoke(Object proxy, Method method,
                        Object[] args) throws Throwable {
                    Object objectResult = QuantaClient.proxyObjectMethod(
                        proxy, method, args);
                    if (objectResult != QuantaClient.proxyUnhandled) {
                        return objectResult;
                    }
                    if ("dispatchTouchEvent".equals(method.getName())
                            && args != null && args.length == 1
                            && args[0] instanceof MotionEvent) {
                        MotionEvent event = (MotionEvent) args[0];
                        int action = event.getActionMasked();
                        if (action == MotionEvent.ACTION_MOVE) {
                            cancelSource(event);
                            if (Float.isNaN(startX)) {
                                startX = event.getRawX();
                                startY = event.getRawY();
                            } else if (!armed && Math.hypot(
                                    event.getRawX() - startX,
                                    event.getRawY() - startY)
                                    > ViewConfiguration.get(activity)
                                        .getScaledTouchSlop()) {
                                armed = true;
                                log(label + " drag armed");
                            }
                            if (armed) {
                                dragGlassSelector(label, event.getRawX(),
                                    event.getRawY(), 0, source);
                            }
                            return true;
                        }
                        if (action == MotionEvent.ACTION_UP
                                || action == MotionEvent.ACTION_CANCEL) {
                            cancelSource(event);
                            if (window.getCallback() == holder[0]) {
                                window.setCallback(original);
                            } else {
                                log(label + " drag callback replaced,"
                                    + " not restoring");
                            }
                            dragGlassSelector(label, event.getRawX(),
                                event.getRawY(),
                                action == MotionEvent.ACTION_CANCEL ? 2
                                    : armed ? 1 : 3, source);
                            log(label + " drag tracking ended action="
                                + action);
                            return true;
                        }
                        if (action == MotionEvent.ACTION_POINTER_DOWN
                                || action
                                    == MotionEvent.ACTION_POINTER_UP) {
                            return true;
                        }
                    }
                    try {
                        return method.invoke(original, args);
                    } catch (java.lang.reflect.InvocationTargetException e) {
                        throw e.getTargetException() != null
                            ? e.getTargetException() : e;
                    }
                }
            });
        holder[0] = proxy;
        window.setCallback(proxy);
        log(label + " drag tracking installed");
        return true;
    }

    public static void clearBadge(Context context, String source) {
        if (!QuantaNewBadge.isSeen(context,
                QuantaNewBadge.PLUGIN_PRESETS)) {
            log("NEW badge cleared source=" + source);
        }
        QuantaNewBadge.hideNew(context, QuantaNewBadge.PLUGIN_PRESETS);
    }

    private static FrameLayout sheetRoot(Context context) {
        FrameLayout root = new FrameLayout(context);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadii(new float[]{dp(24), dp(24), dp(24), dp(24),
            0, 0, 0, 0});
        bg.setColor(Theme.getColor(Theme.key_windowBackgroundGray));
        root.setBackground(bg);
        return root;
    }

    private static View dragHandle(Context context) {
        View handle = new View(context);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(2));
        bg.setColor(Theme.getColor(Theme.key_dialogTextGray3));
        handle.setBackground(bg);
        return handle;
    }

    private static LinearLayout whiteCard(Context context) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Theme.createRoundRectDrawable(dp(14),
            Theme.getColor(Theme.key_windowBackgroundWhite)));
        return card;
    }

    private static TextView primaryButton(Context context, String label) {
        TextView button = text(context, label, 16,
            "key_featuredStickers_buttonText", true);
        button.setGravity(Gravity.CENTER);
        button.setBackground(Theme.createRoundRectDrawable(dp(25),
            Theme.getColor(Theme.key_featuredStickers_addButton)));
        try {
            button.setForeground(Theme.AdaptiveRipple.rect(
                Theme.getColor(Theme.key_featuredStickers_addButton),
                (float) dp(25)));
        } catch (Throwable t) {
            QuantaLog.e(TAG, "[presets] button ripple failed", t);
        }
        button.setClickable(true);
        return button;
    }

    private static LinearLayout pinnedFooter(Context context) {
        LinearLayout footer = new LinearLayout(context);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        footer.setBackgroundColor(
            Theme.getColor(Theme.key_windowBackgroundGray));
        footer.setPadding(dp(16), dp(12), dp(16), dp(28));
        return footer;
    }

    private static LinearLayout sheetContent(Context context,
            FrameLayout root, String title) {
        NestedScrollView scroll = new NestedScrollView(context);
        root.addView(scroll, frameLp(-1, -1, Gravity.TOP, 0, 0, 0, 0));
        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(0, 0, 0, dp(100));
        scroll.addView(content, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT));
        content.addView(dragHandle(context), linearLp(36, 4,
            Gravity.CENTER_HORIZONTAL, 0, 10, 0, 14));
        if (title != null) {
            content.addView(text(context, title, 20,
                "key_dialogTextBlack", true),
                linearLp(-1, -2, Gravity.TOP, 16, 0, 16, 0));
        }
        return content;
    }

    public static void openManage(Context context) {
        log("manage open fragment");
        if (!enabled(context)) {
            log("manage rejected experimental off");
            return;
        }
        Activity activity = activityContext(context);
        if (activity == null || activity.isFinishing()
                || activity.isDestroyed()) {
            log("manage show failed reason=no-activity context="
                + (context == null ? "null"
                    : context.getClass().getName()));
            QuantaClient.bulletinUi("error",
                str("manage_presets", "Manage presets"));
            return;
        }
        try {
            clearBadge(activity, "manage");
            Class<?> launchClass = Class.forName(
                "org.telegram.ui.LaunchActivity");
            Object fragment = launchClass.getMethod("getLastFragment")
                .invoke(null);
            if (fragment == null) {
                log("manage show failed reason=no-last-fragment");
                QuantaClient.bulletinUi("error",
                    str("manage_presets", "Manage presets"));
                return;
            }
            if (fragment instanceof
                    QuantaNativeSettings.ManagePresetsPage) {
                log("manage rejected already-open");
                return;
            }
            boolean opened = ((org.telegram.ui.ActionBar.BaseFragment)
                fragment).presentFragment(
                    new QuantaNativeSettings.ManagePresetsPage());
            log("manage fragment shown opened=" + opened);
            if (!opened) {
                QuantaClient.bulletinUi("error",
                    str("manage_presets", "Manage presets"));
            }
        } catch (Throwable t) {
            QuantaLog.e(TAG, "[presets] manage fragment failed", t);
            QuantaClient.bulletinUi("error",
                str("manage_presets", "Manage presets"));
        }
    }

    public static JSONArray managePresets(Context context) {
        return presets(root(context));
    }

    public static String manageActiveId(Context context) {
        return root(context).optString("active", "p1");
    }

    public static void manageCreate(Context context) {
        log("manage create tap count="
            + presets(root(context)).length());
        if (presets(root(context)).length() >= MAX_PRESETS) {
            log("manage create rejected max=" + MAX_PRESETS);
            QuantaClient.bulletinUi("error",
                str("preset_max", "Maximum 5 presets"));
            return;
        }
        new EditSheet(context, null, null).show();
    }

    public static boolean reorderPresets(Context context,
            ArrayList<String> ids) {
        JSONObject root = root(context);
        JSONArray current = presets(root);
        log("manage reorder start order=" + ids);
        if (ids == null || ids.size() != current.length()) {
            log("manage reorder rejected size="
                + (ids == null ? -1 : ids.size())
                + " presets=" + current.length());
            return false;
        }
        JSONArray reordered = new JSONArray();
        HashSet<String> seen = new HashSet<String>();
        for (String id : ids) {
            JSONObject preset = presetById(root, id);
            if (preset == null || !seen.add(id)) {
                log("manage reorder rejected id=" + id);
                return false;
            }
            reordered.put(preset);
        }
        try {
            root.put("presets", reordered);
        } catch (Throwable t) {
            QuantaLog.e(TAG, "[presets] manage reorder failed", t);
            return false;
        }
        boolean ok = saveRoot(context, root, "reorder");
        log("manage reorder done ok=" + ok + " order=" + ids);
        if (ok) {
            refreshUi(context);
        }
        return ok;
    }

    public static void showPresetMenu(final Context context,
            final JSONObject preset, View anchorTarget) {
        log("preset menu open preset=" + preset.optString("id")
            + " selector=glass client=showListMenu");
        if (presetMenu != null && presetMenu.get() != null
                && presetMenu.get().getParent() != null) {
            log("preset menu rejected already-open preset="
                + preset.optString("id"));
            return;
        }
        final View[] menuHolder = new View[1];
        final View anchor = new View(context);
        Activity activity = activityContext(context);
        if (activity == null || anchorTarget == null
                || !anchorTarget.isAttachedToWindow()) {
            log("preset menu failed reason=no-activity-or-detached preset="
                + preset.optString("id"));
            return;
        }
        final ViewGroup decor = (ViewGroup) activity.getWindow()
            .getDecorView();
        try {
            int[] rootLocation = new int[2];
            int[] targetLocation = new int[2];
            decor.getLocationInWindow(rootLocation);
            anchorTarget.getLocationInWindow(targetLocation);
            int anchorWidth = anchorTarget.getWidth() + dp(12);
            int anchorHeight = dp(34);
            int anchorLeft = targetLocation[0] - rootLocation[0]
                - dp(6);
            int anchorTop = targetLocation[1] - rootLocation[1]
                + (anchorTarget.getHeight() - anchorHeight) / 2;
            FrameLayout.LayoutParams anchorLp =
                new FrameLayout.LayoutParams(anchorWidth,
                    anchorHeight, Gravity.TOP | Gravity.LEFT);
            anchorLp.leftMargin = anchorLeft;
            anchorLp.topMargin = anchorTop;
            decor.addView(anchor, anchorLp);
            anchor.layout(anchorLeft, anchorTop,
                anchorLeft + anchorWidth, anchorTop + anchorHeight);

            final String[] selectorHolder = {"GiftMarketMorphMenu"};
            Object menu = createMorphMenu(context, anchor, decor,
                menuHolder, false, selectorHolder, "preset menu");
            Class<?> menuClass = menu.getClass();
            menuHolder[0] = (View) menu;
            presetMenu = new WeakReference<View>(menuHolder[0]);
            morphMethod(menuClass, "setMinWidth", int.class)
                .invoke(menu, 180);
            final int menuHeight = visibleMenuHeight(decor,
                "preset menu");
            int maxHeight = menuHeight > dp(16)
                ? (int) ((menuHeight - dp(16))
                    / AndroidUtilities.density) : 400;
            morphMethod(menuClass, "setMaxHeight", int.class)
                .invoke(menu, maxHeight);
            morphMethod(menuClass, "setAnchorFill", int.class)
                .invoke(menu, 0);
            morphMethod(menuClass, "setKeepAnchorBackground",
                boolean.class).invoke(menu, true);
            guardGlassMenu(menu, anchor, decor, anchorTarget, activity,
                "preset menu", new Runnable() {
                    public void run() {
                        if (anchor.getParent() == decor) {
                            decor.removeView(anchor);
                        }
                        if (presetMenu != null
                                && presetMenu.get() == menuHolder[0]) {
                            presetMenu = null;
                        }
                        log("preset menu closed selector="
                            + selectorHolder[0] + " preset="
                            + preset.optString("id"));
                    }
                });
            Class<?> rowClass = Class.forName(
                "org.telegram.ui.ActionBar.ActionBarMenuSubItem");
            boolean isDefault = "p1".equals(
                preset.optString("id"));
            String[] labels = isDefault ? new String[]{
                str("preset_edit", "Edit"),
                str("preset_duplicate", "Duplicate")}
                : new String[]{str("preset_edit", "Edit"),
                    str("preset_duplicate", "Duplicate"),
                    str("delete", "Delete")};
            int[] icons = isDefault ? new int[]{
                drawableId(context, "msg_edit"),
                drawableId(context, "msg_copy")}
                : new int[]{drawableId(context, "msg_edit"),
                    drawableId(context, "msg_copy"),
                    drawableId(context, "msg_delete")};
            for (int i = 0; i < labels.length; i++) {
                final int which = i;
                Object row = rowClass.getConstructor(Context.class,
                    int.class, boolean.class, boolean.class,
                    Theme.ResourcesProvider.class).newInstance(
                        context, 0, false, false, null);
                rowClass.getMethod("setTextAndIcon",
                    CharSequence.class, int.class).invoke(row,
                        labels[i], icons[i]);
                if (i == 2) {
                    int red = Theme.getColor(
                        Theme.key_text_RedRegular);
                    rowClass.getMethod("setColors", int.class,
                        int.class).invoke(row, red, red);
                }
                morphMethod(menuClass, "addRow", View.class,
                    int.class, Runnable.class).invoke(menu, row, 48,
                        new Runnable() {
                            public void run() {
                                log("preset menu tap preset="
                                    + preset.optString("id")
                                    + " which=" + which
                                    + " selector="
                                    + selectorHolder[0]);
                                if (which == 0) {
                                    new EditSheet(context, preset,
                                        selectedFromPreset(preset))
                                        .show();
                                } else if (which == 1) {
                                    duplicatePreset(context, preset);
                                } else {
                                    confirmDelete(context, preset);
                                }
                            }
                        });
            }
            decor.addView(menuHolder[0],
                new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, menuHeight));
            morphMethod(menuClass, "open").invoke(menu);
            log("preset menu shown selector=" + selectorHolder[0]
                + " preset=" + preset.optString("id")
                + " widthDp=180 anchor=" + anchorWidth + "x" + anchorHeight);
        } catch (Throwable t) {
            if (anchor.getParent() == decor) {
                decor.removeView(anchor);
            }
            if (menuHolder[0] != null
                    && menuHolder[0].getParent() == decor) {
                decor.removeView(menuHolder[0]);
            }
            presetMenu = null;
            QuantaLog.e(TAG, "[presets] preset menu failed"
                + " selector=glass", t);
            QuantaClient.bulletinUi("error",
                str("plugin_presets", "Plugin Presets"));
        }
    }

    private static void confirmDelete(final Context context,
            final JSONObject preset) {
        JSONObject root = root(context);
        if ("p1".equals(preset.optString("id"))) {
            log("delete rejected Default preset="
                + preset.optString("id"));
            QuantaClient.bulletinUi("error",
                str("preset_delete_blocked",
                    "Default preset cannot be deleted"));
            return;
        }
        if (switching) {
            log("delete rejected busy preset="
                + preset.optString("id"));
            QuantaClient.bulletinUi("error",
                str("preset_switch_busy",
                    "Preset switch already running"));
            return;
        }
        log("delete confirm open preset=" + preset.optString("id")
            + " active=" + preset.optString("id")
                .equals(root.optString("active")));
        new ConfirmSheet(context, preset).show();
    }

    private static class ConfirmSheet extends BottomSheet {
        ConfirmSheet(final Context context, final JSONObject preset) {
            super(context, true);
            fixNavigationBar();
            setApplyTopPadding(false);
            setApplyBottomPadding(false);
            FrameLayout sheet = sheetRoot(context);
            LinearLayout content = sheetContent(context, sheet,
                str("delete", "Delete"));
            boolean active = preset.optString("id")
                .equals(root(context).optString("active"));
            TextView message = text(context,
                str(active ? "preset_delete_active_confirm"
                        : "preset_delete_confirm",
                    active ? "Delete active preset {name}? "
                        + "Default preset will be restored."
                        : "Delete preset {name}?")
                    .replace("{name}", presetName(preset)),
                15, "key_dialogTextGray3", false);
            content.addView(message, linearLp(-1, -2, Gravity.TOP,
                16, 12, 16, 0));
            LinearLayout footer = pinnedFooter(context);
            sheet.addView(footer, frameLp(-1, -2, Gravity.BOTTOM,
                0, 0, 0, 0));
            TextView cancel = primaryButton(context,
                str("cancel", "Cancel"));
            cancel.setOnClickListener(new View.OnClickListener() {
                public void onClick(View view) {
                    log("delete cancelled preset="
                        + preset.optString("id"));
                    dismiss();
                }
            });
            footer.addView(cancel, linearWeight(50, 1f, 0, 0, 6, 0));
            TextView delete = primaryButton(context,
                str("delete", "Delete"));
            delete.setBackground(Theme.createRoundRectDrawable(dp(25),
                Theme.getColor(Theme.key_text_RedRegular)));
            delete.setOnClickListener(new View.OnClickListener() {
                public void onClick(View view) {
                    dismiss();
                    deletePreset(context, preset.optString("id"));
                }
            });
            footer.addView(delete, linearWeight(50, 1f, 6, 0, 0, 0));
            setCustomView(sheet);
        }
    }

    private static void deletePreset(final Context context,
            final String id) {
        JSONObject root = root(context);
        if (id.equals(root.optString("active"))
                && !"p1".equals(id)) {
            if (presetById(root, "p1") == null) {
                log("delete active rejected Default missing preset=" + id);
                QuantaClient.bulletinUi("error",
                    str("preset_delete_failed", "Preset delete failed"));
                return;
            }
            log("delete active restore Default start preset=" + id);
            switchTo(context, "p1", true, "delete-active",
                new Runnable() {
                    public void run() {
                        log("delete active Default restored preset=" + id);
                        deletePreset(context, id);
                    }
                });
            return;
        }
        JSONArray presets = presets(root);
        JSONArray next = new JSONArray();
        boolean removed = false;
        for (int i = 0; i < presets.length(); i++) {
            JSONObject preset = presets.optJSONObject(i);
            if (preset != null && id.equals(preset.optString("id"))) {
                removed = true;
            } else if (preset != null) {
                next.put(preset);
            }
        }
        try {
            root.put("presets", next);
        } catch (Throwable ignored) {
        }
        boolean ok = removed && saveRoot(context, root, "delete");
        log("delete preset=" + id + " ok=" + ok);
        QuantaClient.bulletinUi(ok ? "success" : "error",
            ok ? str("preset_deleted", "Preset deleted")
                : str("preset_delete_failed", "Preset delete failed"));
        refreshUi(context);
    }

    private static HashSet<String> selectedFromPreset(
            JSONObject preset) {
        HashSet<String> selected = new HashSet<String>();
        JSONObject enabled = preset == null ? null
            : preset.optJSONObject("enabled");
        if (enabled != null) {
            Iterator<String> keys = enabled.keys();
            while (keys.hasNext()) {
                String pluginId = keys.next();
                if (enabled.optBoolean(pluginId, false)) {
                    selected.add(pluginId);
                }
            }
        }
        return selected;
    }

    private static void duplicatePreset(Context context,
            JSONObject source) {
        JSONObject root = root(context);
        if (presets(root).length() >= MAX_PRESETS) {
            log("duplicate rejected max=" + MAX_PRESETS);
            QuantaClient.bulletinUi("error",
                str("preset_max", "Maximum 5 presets"));
            return;
        }
        JSONObject active = activePreset(root);
        if (active != null && active.optString("id")
                .equals(source.optString("id"))) {
            captureLive(active);
            source = active;
        }
        try {
            JSONObject copy = new JSONObject(source.toString());
            copy.put("id", "p" + System.currentTimeMillis());
            copy.put("name", uniqueCopyName(root, presetName(source)));
            copy.put("updatedAt", System.currentTimeMillis());
            presets(root).put(copy);
            boolean ok = saveRoot(context, root, "duplicate");
            log("duplicate source=" + source.optString("id")
                + " target=" + copy.optString("id") + " ok=" + ok);
            QuantaClient.bulletinUi(ok ? "success" : "error",
                ok ? str("preset_duplicated", "Preset duplicated")
                    : str("preset_duplicate_failed",
                        "Preset duplicate failed"));
        } catch (Throwable t) {
            QuantaLog.e(TAG, "[presets] duplicate failed", t);
        }
        refreshUi(context);
    }

    private static class EditSheet extends BottomSheet {
        private final JSONObject editing;
        private final HashSet<String> selected;
        private EditText nameField;
        private String selectedIcon;
        private int selectedColor;
        private int mode;
        private TextView pickerValue;
        private final ArrayList<RadioColorCell> modeRows =
            new ArrayList<RadioColorCell>();
        private final ArrayList<String> modeTitles =
            new ArrayList<String>();
        private final ArrayList<String> modeSubtitles =
            new ArrayList<String>();
        private final ArrayList<FrameLayout> iconViews =
            new ArrayList<FrameLayout>();
        private final ArrayList<JSONObject> iconChoices =
            new ArrayList<JSONObject>();
        private JSONObject selectedSticker;
        private LinearLayout iconCard;
        private Object stickerObserver;
        private int stickerEventId;
        private int stickerGridBuilds;
        private boolean stickerLoadRequested;
        private boolean stickerRefreshPosted;

        EditSheet(Context context, JSONObject editing,
                HashSet<String> selected) {
            super(context, true);
            this.editing = editing;
            this.selected = selected == null
                ? new HashSet<String>() : selected;
            this.selectedIcon = editing == null ? "initial"
                : editing.optString("icon", "initial");
            this.selectedColor = editing == null ? COLORS[0]
                : editing.optInt("color", COLORS[0]);
            this.selectedSticker = stickerChoice(editing);
            if (this.selectedSticker != null) {
                this.selectedIcon = "sticker";
            }
            this.mode = 0;
            fixNavigationBar();
            setApplyTopPadding(false);
            setApplyBottomPadding(false);
            waitingKeyboard = true;
            smoothKeyboardAnimationEnabled = true;
            setCustomView(createView(context));
        }

        @Override
        public void dismiss() {
            removeStickerObserver();
            super.dismiss();
        }

        private View createView(final Context context) {
            FrameLayout sheet = sheetRoot(context);
            LinearLayout content = sheetContent(context, sheet,
                editing == null
                    ? str("preset_create", "Create preset")
                    : str("preset_edit", "Edit"));
            LinearLayout nameCard = whiteCard(context);
            content.addView(nameCard, linearLp(-1, -2, Gravity.TOP,
                16, 16, 16, 0));
            nameField = new EditText(context);
            nameField.setInputType(InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                | InputType.TYPE_TEXT_FLAG_AUTO_CORRECT);
            nameField.setImeOptions(EditorInfo.IME_ACTION_DONE);
            nameField.setHint(str("preset_name", "Preset name"));
            nameField.setHintTextColor(
                Theme.getColor(Theme.key_dialogTextGray3));
            nameField.setTextColor(
                Theme.getColor(Theme.key_dialogTextBlack));
            nameField.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
            nameField.setSingleLine(true);
            nameField.setPadding(dp(14), 0, dp(14), 0);
            nameField.setBackground(null);
            if (editing != null) {
                nameField.setText(presetName(editing));
                nameField.setSelection(nameField.length());
            }
            nameCard.addView(nameField, linearLp(-1, 52, Gravity.TOP,
                0, 0, 0, 0));

            content.addView(text(context,
                str("preset_icon", "Icon"), 13,
                "key_dialogTextGray3", true),
                linearLp(-1, -2, Gravity.TOP, 16, 18, 16, 8));
            iconCard = whiteCard(context);
            iconCard.setPadding(dp(12), dp(12), dp(12), dp(12));
            content.addView(iconCard, linearLp(-1, -2, Gravity.TOP,
                16, 0, 16, 0));
            buildIconGrid(context);

            if (editing == null) {
                LinearLayout modeCard = whiteCard(context);
                content.addView(modeCard, linearLp(-1, -2, Gravity.TOP,
                    16, 18, 16, 0));
                addModeRow(context, modeCard, 0,
                    str("preset_start_empty", "Start empty"),
                    str("preset_start_empty_info",
                        "No plugins enabled"));
                addModeRow(context, modeCard, 1,
                    str("preset_choose_plugins", "Choose plugins"),
                    null);
                addModeRow(context, modeCard, 2,
                    str("preset_copy_current", "Copy current"),
                    str("preset_copy_current_info",
                        "Copy enabled plugins and settings"));
                refreshModeRows(context);
            } else {
                LinearLayout editCard = whiteCard(context);
                content.addView(editCard, linearLp(-1, -2, Gravity.TOP,
                    16, 18, 16, 0));
                LinearLayout choose = new LinearLayout(context);
                choose.setOrientation(LinearLayout.HORIZONTAL);
                choose.setGravity(Gravity.CENTER_VERTICAL);
                choose.setPadding(dp(14), dp(10), dp(14), dp(10));
                choose.setBackground(Theme.getSelectorDrawable(false));
                LinearLayout chooseTexts = new LinearLayout(context);
                chooseTexts.setOrientation(LinearLayout.VERTICAL);
                chooseTexts.addView(text(context,
                    str("preset_choose_plugins", "Choose plugins"), 15,
                    "key_dialogTextBlack", false),
                    linearLp(-1, -2, Gravity.TOP, 0, 0, 0, 0));
                pickerValue = text(context, pickerSummary(context), 13,
                    "key_dialogTextGray3", false);
                chooseTexts.addView(pickerValue, linearLp(-1, -2,
                    Gravity.TOP, 0, 2, 0, 0));
                choose.addView(chooseTexts,
                    linearWeight(-2, 1f, 0, 0, 0, 0));
                choose.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View view) {
                        log("edit choose plugins tap preset="
                            + editing.optString("id")
                            + " selected=" + selected.size());
                        new PickerSheet(context, selected,
                            new Runnable() {
                                public void run() {
                                    if (pickerValue != null) {
                                        pickerValue.setText(
                                            pickerSummary(context));
                                    }
                                    log("edit picker done selected="
                                        + selected.size());
                                }
                            }).show();
                    }
                });
                editCard.addView(choose, linearLp(-1, -2, Gravity.TOP,
                    0, 0, 0, 0));
                if (!"p1".equals(editing.optString("id"))) {
                    TextView delete = text(context,
                        str("delete", "Delete"), 15,
                        "key_text_RedRegular", false);
                    delete.setGravity(Gravity.CENTER_VERTICAL);
                    delete.setPadding(dp(14), 0, dp(14), 0);
                    delete.setBackground(
                        Theme.getSelectorDrawable(false));
                    delete.setOnClickListener(
                        new View.OnClickListener() {
                            public void onClick(View view) {
                                log("edit delete tap preset="
                                    + editing.optString("id"));
                                dismiss();
                                confirmDelete(context, editing);
                            }
                        });
                    editCard.addView(delete, linearLp(-1, 52,
                        Gravity.TOP, 0, 0, 0, 0));
                }
            }

            LinearLayout footer = pinnedFooter(context);
            sheet.addView(footer, frameLp(-1, -2, Gravity.BOTTOM,
                0, 0, 0, 0));
            TextView submit = primaryButton(context,
                editing == null ? str("create_pill", "Create")
                    : str("save", "Save"));
            submit.setOnClickListener(new View.OnClickListener() {
                public void onClick(View view) {
                    submit(context);
                }
            });
            nameField.setOnEditorActionListener(
                new TextView.OnEditorActionListener() {
                    public boolean onEditorAction(TextView view,
                            int actionId, android.view.KeyEvent event) {
                        if (actionId == EditorInfo.IME_ACTION_DONE) {
                            submit(context);
                            return true;
                        }
                        return false;
                    }
                });
            footer.addView(submit, linearLp(-1, 50,
                Gravity.CENTER_VERTICAL, 0, 0, 0, 0));
            return sheet;
        }

        private void buildIconGrid(final Context context) {
            if (iconCard == null) {
                return;
            }
            iconCard.removeAllViews();
            iconViews.clear();
            iconChoices.clear();
            ArrayList<JSONObject> installed = installedStickers(14);
            ArrayList<JSONObject> choices =
                new ArrayList<JSONObject>(installed);
            if (stickerGridBuilds == 0) {
                log("sticker grid first-open installed="
                    + installed.size() + " selected="
                    + (selectedSticker != null));
            }
            stickerGridBuilds++;
            if (selectedSticker != null) {
                boolean present = false;
                for (JSONObject choice : choices) {
                    if (choice.optLong("docId", 0)
                            == selectedSticker.optLong("docId", 0)) {
                        present = true;
                        break;
                    }
                }
                if (!present) {
                    int slot = choices.isEmpty() ? 0 : (int) (
                        (selectedSticker.optLong("docId", 0)
                            & Long.MAX_VALUE)
                            % Math.min(14, choices.size()));
                    if (choices.size() >= 14) {
                        choices.set(slot, selectedSticker);
                    } else {
                        choices.add(slot, selectedSticker);
                    }
                    log("sticker selected inserted slot=" + slot);
                }
            }
            int cells = choices.size() + 1;
            LinearLayout row = null;
            for (int i = 0; i < cells; i++) {
                if (i % 5 == 0) {
                    row = new LinearLayout(context);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER);
                    iconCard.addView(row, linearLp(-1, -2,
                        Gravity.TOP, 0, i == 0 ? 0 : 8, 0, 0));
                }
                FrameLayout cell = new FrameLayout(context);
                if (i < choices.size()) {
                    final JSONObject choice = choices.get(i);
                    iconChoices.add(choice);
                    JSONObject preview = newPreset("preview",
                        nameField == null
                            || nameField.getText().length() == 0
                            ? "P" : nameField.getText().toString(),
                        "sticker", selectedColor);
                    applySticker(preview, choice);
                    FrameLayout iconView = avatarView(context,
                        preview, 44);
                    iconViews.add(iconView);
                    cell.addView(iconView, frameLp(48, 48,
                        Gravity.CENTER, 0, 0, 0, 0));
                    iconView.setOnClickListener(
                        new View.OnClickListener() {
                            public void onClick(View view) {
                                selectedSticker = choice;
                                selectedIcon = "sticker";
                                log("sticker icon selected doc="
                                    + choice.optLong("docId", 0)
                                    + " pack="
                                    + choice.optString("packName", "")
                                    + " index="
                                    + choice.optInt("index", -1));
                                refreshIconSelection(context);
                            }
                        });
                } else {
                    FrameLayout plus = new FrameLayout(context);
                    GradientDrawable bg = new GradientDrawable();
                    bg.setShape(GradientDrawable.OVAL);
                    bg.setColor(Theme.getColor(
                        Theme.key_windowBackgroundGray));
                    plus.setBackground(bg);
                    TextView plusText = text(context, "+", 28,
                        "key_dialogTextGray3", false);
                    plusText.setGravity(Gravity.CENTER);
                    plus.addView(plusText, frameLp(-1, -1,
                        Gravity.CENTER, 0, 0, 0, 0));
                    plus.setContentDescription(
                        str("item_stickers", "Stickers"));
                    plus.setOnClickListener(
                        new View.OnClickListener() {
                            public void onClick(View view) {
                                log("sticker plus tap");
                                openStickerPanel(context);
                            }
                        });
                    cell.addView(plus, frameLp(48, 48,
                        Gravity.CENTER, 0, 0, 0, 0));
                }
                row.addView(cell, linearWeight(52, 1f, 0, 0, 0, 0));
            }
            log("sticker grid built shown=" + choices.size()
                + " installed=" + installed.size() + " plus=true");
            refreshIconSelection(context);
            if (installed.size() < 14) {
                requestStickerLoad(context, installed.size());
            } else {
                removeStickerObserver();
            }
        }

        private void removeStickerObserver() {
            if (stickerObserver == null) {
                return;
            }
            try {
                Class<?> center = Class.forName(
                    "org.telegram.messenger.NotificationCenter");
                Object instance = center.getMethod("getInstance",
                    int.class).invoke(null, UserConfig.selectedAccount);
                QuantaClient.removeObserverMain(instance, stickerObserver,
                    stickerEventId, "sticker load");
            } catch (Throwable t) {
                log("sticker load observer remove failed cause=" + t);
            }
            stickerObserver = null;
        }

        private void requestStickerLoad(final Context context,
                int installedCount) {
            if (stickerLoadRequested) {
                log("sticker load request skipped already-requested"
                    + " installed=" + installedCount);
                return;
            }
            stickerLoadRequested = true;
            log("sticker load request installed=" + installedCount
                + " observer=" + (stickerObserver != null));
            try {
                if (stickerObserver == null) {
                    Class<?> center = Class.forName(
                        "org.telegram.messenger.NotificationCenter");
                    stickerEventId = center.getField("stickersDidLoad")
                        .getInt(null);
                    Class<?> delegate = Class.forName(
                        "org.telegram.messenger.NotificationCenter"
                        + "$NotificationCenterDelegate");
                    stickerObserver = Proxy.newProxyInstance(
                        delegate.getClassLoader(),
                        new Class<?>[]{delegate},
                        new InvocationHandler() {
                            public Object invoke(Object proxy,
                                    Method method, Object[] args) {
                                Object objectResult =
                                    QuantaClient.proxyObjectMethod(
                                        proxy, method, args);
                                if (objectResult
                                        != QuantaClient.proxyUnhandled) {
                                    return objectResult;
                                }
                                if ("didReceivedNotification".equals(
                                        method.getName())
                                        && args != null
                                        && args.length >= 3
                                        && args[2] instanceof Object[]) {
                                    Object[] values = (Object[]) args[2];
                                    int type = values.length > 0
                                        && values[0] instanceof Number
                                        ? ((Number) values[0]).intValue()
                                        : -1;
                                    log("sticker load notification type="
                                        + type + " showing="
                                        + isShowing());
                                    if (type == 0 && isShowing()
                                            && iconCard != null
                                            && !stickerRefreshPosted) {
                                        stickerRefreshPosted = true;
                                        QuantaClient.postView(iconCard, new Runnable() {
                                            public void run() {
                                                stickerRefreshPosted = false;
                                                if (isShowing()) {
                                                    log("sticker grid"
                                                        + " refresh"
                                                        + " after-load");
                                                    buildIconGrid(context);
                                                }
                                            }
                                        });
                                    }
                                }
                                return QuantaClient.proxyDefault(method);
                            }
                        });
                    Object instance = center.getMethod("getInstance",
                        int.class).invoke(null,
                            UserConfig.selectedAccount);
                    center.getMethod("addObserver", delegate, int.class)
                        .invoke(instance, stickerObserver,
                            stickerEventId);
                    log("sticker load observer added event="
                        + stickerEventId);
                }
                MediaDataController media =
                    MediaDataController.getInstance(
                        UserConfig.selectedAccount);
                Class<?> callbackClass = Class.forName(
                    "org.telegram.messenger.Utilities$Callback");
                Object callback = Proxy.newProxyInstance(
                    callbackClass.getClassLoader(),
                    new Class<?>[]{callbackClass},
                    new InvocationHandler() {
                        public Object invoke(Object proxy, Method method,
                                Object[] args) {
                            Object objectResult =
                                QuantaClient.proxyObjectMethod(
                                    proxy, method, args);
                            if (objectResult
                                    != QuantaClient.proxyUnhandled) {
                                return objectResult;
                            }
                            int count = args != null && args.length > 0
                                && args[0] instanceof java.util.List
                                ? ((java.util.List<?>) args[0]).size()
                                : -1;
                            log("sticker load callback packs=" + count
                                + " showing=" + isShowing());
                            if (isShowing() && iconCard != null
                                    && !stickerRefreshPosted) {
                                stickerRefreshPosted = true;
                                QuantaClient.postView(iconCard, new Runnable() {
                                    public void run() {
                                        stickerRefreshPosted = false;
                                        if (isShowing()) {
                                            log("sticker grid refresh"
                                                + " after-callback");
                                            buildIconGrid(context);
                                        }
                                    }
                                });
                            }
                            return QuantaClient.proxyDefault(method);
                        }
                    });
                media.getClass().getMethod("loadStickers", int.class,
                    boolean.class, boolean.class, boolean.class,
                    callbackClass).invoke(media, 0, true, false, true,
                        callback);
                log("sticker load started cache=true schedule=true");
            } catch (Throwable t) {
                QuantaLog.e(TAG, "[presets] sticker load request failed",
                    t);
            }
        }

        private void openStickerPanel(final Context context) {
            final Activity activity = activityContext(context);
            if (activity == null || activity.isFinishing()
                    || activity.isDestroyed()) {
                log("sticker panel failed reason=no-activity");
                QuantaClient.bulletinUi("error",
                    str("item_stickers", "Stickers"));
                return;
            }
            try {
                final boolean[] picked = new boolean[1];
                final BottomSheet[] sheetRef = new BottomSheet[1];
                Class<?> emojiClass = Class.forName(
                    "org.telegram.ui.Components.EmojiView");
                Class<?> fragmentClass = Class.forName(
                    "org.telegram.ui.ActionBar.BaseFragment");
                Class<?> providerClass = Class.forName(
                    "org.telegram.ui.ActionBar.Theme$ResourcesProvider");
                java.lang.reflect.Constructor<?> constructor =
                    emojiClass.getConstructor(fragmentClass,
                        boolean.class, boolean.class, boolean.class,
                        Context.class, boolean.class,
                        TLGen_ChatFull.class, ViewGroup.class,
                        boolean.class, providerClass, boolean.class,
                        boolean.class);
                final View emojiView = (View) constructor.newInstance(
                    null, false, true, false, activity, true, null,
                    null, true, null, false, false);
                Class<?> delegateClass = Class.forName(
                    "org.telegram.ui.Components.EmojiView$EmojiViewDelegate");
                Object delegate = Proxy.newProxyInstance(
                    delegateClass.getClassLoader(),
                    new Class<?>[]{delegateClass},
                    new InvocationHandler() {
                        public Object invoke(Object proxy, Method method,
                                Object[] args) {
                            if ("onStickerSelected".equals(
                                    method.getName())
                                    && args != null && args.length > 1
                                    && args[1] instanceof TLRPC.Document) {
                                TLRPC.Document document =
                                    (TLRPC.Document) args[1];
                                Object parent = args.length > 3
                                    ? args[3] : null;
                                JSONObject choice =
                                    choiceForDocument(document, parent);
                                if (choice != null) {
                                    picked[0] = true;
                                    selectedSticker = choice;
                                    selectedIcon = "sticker";
                                    log("sticker panel selected doc="
                                        + choice.optLong("docId", 0)
                                        + " pack="
                                        + choice.optString(
                                            "packName", "")
                                        + " index="
                                        + choice.optInt("index", -1));
                                    buildIconGrid(activity);
                                } else {
                                    log("sticker panel selected failed");
                                }
                                if (sheetRef[0] != null) {
                                    sheetRef[0].dismiss();
                                }
                                return null;
                            }
                            Class<?> type = method.getReturnType();
                            if (type == boolean.class) {
                                return false;
                            }
                            if (type == int.class) {
                                return 0;
                            }
                            if (type == long.class) {
                                return 0L;
                            }
                            if (type == float.class) {
                                return 0f;
                            }
                            return null;
                        }
                    });
                emojiClass.getMethod("setDelegate", delegateClass)
                    .invoke(emojiView, delegate);
                try {
                    emojiClass.getMethod("setAllow", boolean.class,
                        boolean.class, boolean.class, boolean.class)
                        .invoke(emojiView, false, true, false, false);
                } catch (Throwable t) {
                    log("sticker panel setAllow unavailable");
                }
                for (String method : new String[]{
                        "forceHideBackspaceButton",
                        "forceHideSettingsButton", "updateColors",
                        "setDisableStickerEditor"}) {
                    try {
                        emojiClass.getMethod(method).invoke(emojiView);
                    } catch (Throwable t) {
                        log("sticker panel method unavailable "
                            + method);
                    }
                }
                FrameLayout root = sheetRoot(activity);
                int height = Math.max(dp(420),
                    activity.getResources().getDisplayMetrics()
                        .heightPixels * 68 / 100);
                root.addView(emojiView, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, height));
                BottomSheet sheet = new BottomSheet(activity, true) {
                    @Override
                    public void dismiss() {
                        if (!picked[0]) {
                            log("sticker panel cancelled");
                        }
                        try {
                            emojiView.getClass().getMethod("onDestroy")
                                .invoke(emojiView);
                        } catch (Throwable t) {
                            log("sticker panel destroy failed");
                        }
                        super.dismiss();
                    }
                };
                sheetRef[0] = sheet;
                sheet.fixNavigationBar();
                sheet.setApplyTopPadding(false);
                sheet.setApplyBottomPadding(false);
                sheet.setCustomView(root);
                sheet.show();
                QuantaClient.post(new Runnable() {
                    public void run() {
                        try {
                            emojiView.getClass()
                                .getMethod("openStickers")
                                .invoke(emojiView);
                            log("sticker panel shown stickers=true"
                                + " solid=true");
                        } catch (Throwable t) {
                            QuantaLog.e(TAG,
                                "[presets] sticker panel open failed",
                                t);
                        }
                    }
                });
            } catch (Throwable t) {
                QuantaLog.e(TAG, "[presets] sticker panel failed", t);
                QuantaClient.bulletinUi("error",
                    str("item_stickers", "Stickers"));
            }
        }

        private void refreshIconSelection(Context context) {
            for (int i = 0; i < iconViews.size(); i++) {
                FrameLayout view = iconViews.get(i);
                JSONObject choice = i < iconChoices.size()
                    ? iconChoices.get(i) : null;
                boolean selectedIconView = selectedSticker != null
                    && choice != null
                    && choice.optLong("docId", 0)
                        == selectedSticker.optLong("docId", 0);
                view.setAlpha(selectedSticker == null
                    || selectedIconView ? 1f : 0.45f);
                if (selectedIconView) {
                    GradientDrawable ring = new GradientDrawable();
                    ring.setShape(GradientDrawable.OVAL);
                    ring.setColor(0x00000000);
                    ring.setStroke(dp(3), Theme.getColor(
                        Theme.key_windowBackgroundWhiteBlueText));
                    view.setForeground(ring);
                } else {
                    view.setForeground(null);
                }
            }
        }

        private void addModeRow(final Context context,
                LinearLayout card, final int rowMode, String title,
                String subtitle) {
            modeTitles.add(title);
            modeSubtitles.add(subtitle);
            RadioColorCell row = new RadioColorCell(context);
            row.setPadding(dp(4), 0, dp(4), 0);
            row.setCheckColor(
                Theme.getColor(Theme.key_radioBackground),
                Theme.getColor(themeKey("key_dialogRadioBackgroundChecked")));
            row.setBackground(Theme.createSelectorDrawable(
                Theme.getColor(Theme.key_listSelector),
                2));
            modeRows.add(row);
            row.setOnClickListener(new View.OnClickListener() {
                public void onClick(View view) {
                    mode = rowMode;
                    log("create mode selected=" + mode
                        + " selectedPlugins=" + selected.size());
                    refreshModeRows(context);
                    if (mode == 1) {
                        new PickerSheet(context, selected,
                            new Runnable() {
                                public void run() {
                                    refreshModeRows(context);
                                    log("picker done selected="
                                        + selected.size());
                                }
                            }).show();
                    }
                }
            });
            card.addView(row, linearLp(-1, -2, Gravity.TOP,
                0, 0, 0, 0));
        }

        private String pickerSummary(Context context) {
            int total = pickerPlugins(context).size();
            return str("preset_selected_count",
                "{selected} of {total} selected")
                .replace("{selected}", String.valueOf(selected.size()))
                .replace("{total}", String.valueOf(total));
        }

        private void refreshModeRows(Context context) {
            for (int i = 0; i < modeRows.size(); i++) {
                String subtitle = i == 1 ? pickerSummary(context)
                    : modeSubtitles.get(i);
                if (subtitle == null) {
                    modeRows.get(i).setTextAndValue(
                        modeTitles.get(i), i == mode);
                } else {
                    modeRows.get(i).setTextAndText2AndValue(
                        modeTitles.get(i), subtitle, i == mode);
                }
            }
        }

        private void submit(Context context) {
            String name = nameField.getText().toString().trim();
            log("create submit editing=" + (editing != null)
                + " mode=" + mode + " selected=" + selected.size()
                + " nameLength=" + name.length());
            if (name.length() == 0) {
                log("create rejected empty name");
                AndroidUtilities.shakeView(nameField);
                QuantaClient.bulletinUi("error",
                    str("name_cannot_be_empty",
                        "Name cannot be empty."));
                return;
            }
            if (nameExists(root(context), name,
                    editing == null ? null : editing.optString("id"))) {
                log("create rejected duplicate name editing="
                    + (editing != null));
                AndroidUtilities.shakeView(nameField);
                QuantaClient.bulletinUi("error",
                    str("preset_name_exists",
                        "Preset name already exists"));
                return;
            }
            dismiss();
            if (editing != null) {
                JSONObject root = root(context);
                JSONObject preset = presetById(root,
                    editing.optString("id"));
                if (preset == null) {
                    log("rename rejected missing preset="
                        + editing.optString("id"));
                    return;
                }
                boolean active = preset.optString("id")
                    .equals(root.optString("active"));
                try {
                    preset.put("name", name);
                    preset.put("icon", selectedIcon);
                    applySticker(preset, selectedSticker);
                    preset.put("color", selectedColor);
                    JSONObject enabled = new JSONObject();
                    JSONObject settings = preset.optJSONObject("plugins");
                    if (settings == null) {
                        settings = new JSONObject();
                    }
                    JSONObject normal = mainPreset(root);
                    JSONObject normalSettings = normal == null ? null
                        : normal.optJSONObject("plugins");
                    for (Object[] plugin : pickerPlugins(context)) {
                        String pluginId = String.valueOf(plugin[0]);
                        boolean chosen = selected.contains(pluginId);
                        enabled.put(pluginId, chosen);
                        if (chosen && !settings.has(pluginId)
                                && normalSettings != null
                                && normalSettings.has(pluginId)) {
                            settings.put(pluginId, new JSONObject(
                                normalSettings.optJSONObject(pluginId)
                                    .toString()));
                        } else if (!settings.has(pluginId)) {
                            settings.put(pluginId, new JSONObject());
                        }
                    }
                    preset.put("enabled", enabled);
                    preset.put("plugins", settings);
                    preset.put("updatedAt", System.currentTimeMillis());
                } catch (Throwable t) {
                    QuantaLog.e(TAG, "[presets] edit build failed", t);
                }
                boolean ok = saveRoot(context, root, "edit");
                log("edit preset=" + preset.optString("id")
                    + " selected=" + selected.size()
                    + " active=" + active + " ok=" + ok);
                QuantaClient.bulletinUi(ok ? "success" : "error",
                    ok ? str("preset_saved", "Preset saved")
                        : str("preset_save_failed",
                            "Preset save failed"));
                if (ok && active) {
                    switchTo(context, preset.optString("id"), false,
                        "edit-active");
                } else {
                    refreshUi(context);
                }
                return;
            }
            createPreset(context, name, selectedIcon, selectedColor,
                mode, selected, selectedSticker);
        }

        @Override
        public void onOpenAnimationEnd() {
            super.onOpenAnimationEnd();
            if (nameField != null) {
                nameField.requestFocus();
                try {
                    android.view.inputmethod.InputMethodManager imm =
                        (android.view.inputmethod.InputMethodManager)
                            nameField.getContext().getSystemService(
                                Context.INPUT_METHOD_SERVICE);
                    imm.showSoftInput(nameField,
                        android.view.inputmethod.InputMethodManager
                            .SHOW_IMPLICIT);
                } catch (Throwable t) {
                    QuantaLog.e(TAG,
                        "[presets] keyboard show failed", t);
                }
            }
        }
    }

    private static ArrayList<Object[]> pickerPlugins(Context context) {
        ArrayList<Object[]> out = new ArrayList<Object[]>();
        try {
            JSONObject root = root(context);
            JSONObject main = mainPreset(root);
            JSONObject active = activePreset(root);
            if (main != null && active != null
                    && main.optString("id")
                        .equals(active.optString("id"))
                    && !switching) {
                captureLive(main);
                saveRoot(context, root, "picker-main-capture");
            }
            Object controller = controller();
            Map<?, ?> plugins = pluginMap(controller);
            for (Map.Entry<?, ?> entry : plugins.entrySet()) {
                String pluginId = String.valueOf(entry.getKey());
                if ("quanta".equals(pluginId)) {
                    continue;
                }
                Object plugin = entry.getValue();
                out.add(new Object[]{pluginId,
                    pluginString(plugin, "getName", pluginId),
                    pluginString(plugin, "getAuthor", ""),
                    pluginCall(plugin, "getPack"),
                    pluginCall(plugin, "getIndex")});
            }
            java.util.Collections.sort(out,
                new java.util.Comparator<Object[]>() {
                    public int compare(Object[] a, Object[] b) {
                        return String.valueOf(a[1]).compareToIgnoreCase(
                            String.valueOf(b[1]));
                    }
                });
        } catch (Throwable t) {
            QuantaLog.e(TAG, "[presets] picker list failed", t);
        }
        return out;
    }

    private static class PickerSheet extends BottomSheet {
        private final HashSet<String> selected;
        private final Runnable onDone;
        private final ArrayList<Object[]> plugins;
        private final ArrayList<CheckBox2> checkboxes =
            new ArrayList<CheckBox2>();
        private TextView subtitle;
        private TextView selectAllPill;
        private final ArrayList<View> rowViews = new ArrayList<View>();
        private String query = "";

        PickerSheet(Context context, HashSet<String> selected,
                Runnable onDone) {
            super(context, true);
            this.selected = selected;
            this.onDone = onDone;
            this.plugins = pickerPlugins(context);
            fixNavigationBar();
            setApplyTopPadding(false);
            setApplyBottomPadding(false);
            log("picker open source=main total=" + plugins.size()
                + " selected=" + selected.size());
            setCustomView(createView(context));
        }

        private void refreshHeader() {
            if (subtitle != null) {
                subtitle.setText(selected.size() + " / "
                    + plugins.size());
            }
            if (selectAllPill != null) {
                boolean all = visibleCount() > 0
                    && visibleSelectedCount() == visibleCount();
                selectAllPill.setText(all
                    ? str("deselect_all", "Deselect All")
                    : str("select_all", "Select all"));
            }
        }

        private boolean matches(Object[] plugin) {
            if (query.length() == 0) {
                return true;
            }
            String haystack = (String.valueOf(plugin[0]) + " "
                + String.valueOf(plugin[1]) + " "
                + String.valueOf(plugin[2])).toLowerCase(Locale.US);
            return haystack.contains(query);
        }

        private int visibleCount() {
            int count = 0;
            for (Object[] plugin : plugins) {
                if (matches(plugin)) {
                    count++;
                }
            }
            return count;
        }

        private int visibleSelectedCount() {
            int count = 0;
            for (Object[] plugin : plugins) {
                if (matches(plugin)
                        && selected.contains(String.valueOf(plugin[0]))) {
                    count++;
                }
            }
            return count;
        }

        private void applySearch() {
            int visible = 0;
            for (int i = 0; i < plugins.size()
                    && i < rowViews.size(); i++) {
                boolean show = matches(plugins.get(i));
                rowViews.get(i).setVisibility(
                    show ? View.VISIBLE : View.GONE);
                if (show) {
                    visible++;
                }
            }
            log("picker search queryLength=" + query.length()
                + " visible=" + visible + " total=" + plugins.size());
            refreshHeader();
        }

        private View createView(final Context context) {
            FrameLayout sheet = sheetRoot(context);
            LinearLayout content = sheetContent(context, sheet, null);
            int screenDp = (int) (AndroidUtilities.displaySize.y
                / AndroidUtilities.density);
            int sheetDp = Math.min(258 + plugins.size() * 58,
                (int) (screenDp * 0.75f));
            sheet.getChildAt(0).setLayoutParams(
                frameLp(-1, sheetDp, Gravity.TOP, 0, 0, 0, 0));
            log("picker sheet heightDp=" + sheetDp
                + " screenDp=" + screenDp
                + " plugins=" + plugins.size());
            LinearLayout header = new LinearLayout(context);
            header.setOrientation(LinearLayout.HORIZONTAL);
            header.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout titles = new LinearLayout(context);
            titles.setOrientation(LinearLayout.VERTICAL);
            titles.addView(text(context,
                str("preset_choose_plugins", "Choose plugins"), 20,
                "key_dialogTextBlack", true),
                linearLp(-1, -2, Gravity.TOP, 0, 0, 0, 0));
            subtitle = text(context, "", 13,
                "key_dialogTextGray3", false);
            titles.addView(subtitle, linearLp(-1, -2, Gravity.TOP,
                0, 0, 0, 0));
            header.addView(titles, linearWeight(-2, 1f, 0, 0, 0, 0));
            selectAllPill = text(context,
                str("select_all", "Select all"), 13,
                "key_windowBackgroundWhiteBlueText", true);
            selectAllPill.setGravity(Gravity.CENTER);
            selectAllPill.setPadding(dp(12), 0, dp(12), 0);
            selectAllPill.setBackground(
                Theme.createRoundRectDrawable(dp(18),
                    Theme.getColor(Theme.key_windowBackgroundWhite)));
            selectAllPill.setOnClickListener(
                new View.OnClickListener() {
                    public void onClick(View view) {
                        boolean all = visibleCount() > 0
                            && visibleSelectedCount() == visibleCount();
                        for (Object[] plugin : plugins) {
                            if (!matches(plugin)) {
                                continue;
                            }
                            if (all) {
                                selected.remove(
                                    String.valueOf(plugin[0]));
                            } else {
                                selected.add(String.valueOf(plugin[0]));
                            }
                        }
                        for (int i = 0; i < checkboxes.size(); i++) {
                            checkboxes.get(i).setChecked(selected
                                .contains(String.valueOf(
                                    plugins.get(i)[0])), true);
                        }
                        log("picker select " + (all ? "none" : "all")
                            + " visible=" + visibleCount()
                            + " selected=" + selected.size());
                        refreshHeader();
                    }
                });
            header.addView(selectAllPill, linearLp(-2, 36,
                Gravity.CENTER_VERTICAL, 0, 0, 0, 0));
            content.addView(header, linearLp(-1, -2, Gravity.TOP,
                16, 0, 16, 0));
            LinearLayout searchCard = whiteCard(context);
            content.addView(searchCard, linearLp(-1, -2, Gravity.TOP,
                16, 14, 16, 0));
            EditText search = new EditText(context);
            search.setInputType(InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
            search.setHint(str("search", "Search"));
            search.setHintTextColor(
                Theme.getColor(Theme.key_dialogTextGray3));
            search.setTextColor(
                Theme.getColor(Theme.key_dialogTextBlack));
            search.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
            search.setSingleLine(true);
            search.setPadding(dp(14), 0, dp(14), 0);
            search.setBackground(null);
            search.addTextChangedListener(new TextWatcher() {
                public void beforeTextChanged(CharSequence text,
                        int start, int count, int after) {
                }

                public void onTextChanged(CharSequence text,
                        int start, int before, int count) {
                    query = text == null ? ""
                        : text.toString().trim()
                            .toLowerCase(Locale.US);
                    applySearch();
                }

                public void afterTextChanged(Editable text) {
                }
            });
            searchCard.addView(search, linearLp(-1, 52, Gravity.TOP,
                0, 0, 0, 0));
            LinearLayout card = whiteCard(context);
            content.addView(card, linearLp(-1, -2, Gravity.TOP,
                16, 16, 16, 0));
            if (plugins.isEmpty()) {
                TextView empty = text(context,
                    str("preset_no_plugins", "No plugins installed"),
                    14, "key_dialogTextGray3", false);
                empty.setGravity(Gravity.CENTER);
                card.addView(empty, linearLp(-1, 52, Gravity.CENTER,
                    16, 0, 16, 0));
            }
            for (final Object[] plugin : plugins) {
                final String pluginId = String.valueOf(plugin[0]);
                LinearLayout row = new LinearLayout(context);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(14), 0, dp(14), 0);
                row.setBackground(Theme.getSelectorDrawable(false));
                BackupImageView image = new BackupImageView(context);
                image.setRoundRadius(dp(10));
                if (plugin[3] instanceof String
                        && plugin[4] instanceof Number) {
                    try {
                        MediaDataController.getInstance(0)
                            .setPlaceholderImageByIndex(image,
                                (String) plugin[3],
                                ((Number) plugin[4]).intValue(),
                                "100_100");
                    } catch (Throwable t) {
                        log("picker icon failed plugin=" + pluginId);
                    }
                }
                row.addView(image, linearLp(42, 42,
                    Gravity.CENTER_VERTICAL, 0, 0, 12, 0));
                LinearLayout texts = new LinearLayout(context);
                texts.setOrientation(LinearLayout.VERTICAL);
                texts.setGravity(Gravity.CENTER_VERTICAL);
                TextView name = text(context,
                    String.valueOf(plugin[1]), 15,
                    "key_dialogTextBlack", false);
                name.setSingleLine(true);
                name.setEllipsize(TextUtils.TruncateAt.END);
                texts.addView(name, linearLp(-1, -2, Gravity.TOP,
                    0, 0, 0, 0));
                String author = String.valueOf(plugin[2]);
                if (author.length() > 0) {
                    TextView authorView = text(context, author, 13,
                        "key_dialogTextGray", false);
                    authorView.setSingleLine(true);
                    authorView.setEllipsize(TextUtils.TruncateAt.END);
                    texts.addView(authorView,
                        linearLp(-1, -2, Gravity.TOP, 0, 0, 0, 0));
                }
                row.addView(texts, linearWeight(-2, 1f, 0, 0, 8, 0));
                final CheckBox2 checkBox = new CheckBox2(context, 21,
                    null);
                checkBox.setColor(Theme.key_dialogRoundCheckBox,
                    Theme.key_checkboxDisabled,
                    Theme.key_dialogRoundCheckBoxCheck);
                checkBox.setDrawUnchecked(true);
                checkBox.setDrawBackgroundAsArc(10);
                checkBox.setChecked(selected.contains(pluginId), false);
                checkboxes.add(checkBox);
                row.addView(checkBox, linearLp(24, 24,
                    Gravity.CENTER_VERTICAL, 0, 0, 0, 0));
                row.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View view) {
                        boolean next = !selected.contains(pluginId);
                        if (next) {
                            selected.add(pluginId);
                        } else {
                            selected.remove(pluginId);
                        }
                        checkBox.setChecked(next, true);
                        log("picker toggle plugin=" + pluginId
                            + " selected=" + next
                            + " count=" + selected.size());
                        refreshHeader();
                    }
                });
                rowViews.add(row);
                card.addView(row, linearLp(-1, 58, Gravity.TOP,
                    0, 0, 0, 0));
            }
            refreshHeader();
            LinearLayout footer = pinnedFooter(context);
            sheet.addView(footer, frameLp(-1, -2, Gravity.BOTTOM,
                0, 0, 0, 0));
            TextView done = primaryButton(context,
                str("filter_done", "Done"));
            done.setOnClickListener(new View.OnClickListener() {
                public void onClick(View view) {
                    log("picker done tap selected=" + selected.size());
                    dismiss();
                    if (onDone != null) {
                        onDone.run();
                    }
                }
            });
            footer.addView(done, linearLp(-1, 50,
                Gravity.CENTER_VERTICAL, 0, 0, 0, 0));
            return sheet;
        }
    }

    private static void createPreset(Context context, String name,
            String icon, int color, int mode,
            HashSet<String> selected, JSONObject sticker) {
        JSONObject root = root(context);
        if (nameExists(root, name, null)) {
            log("create rejected duplicate name");
            QuantaClient.bulletinUi("error",
                str("preset_name_exists",
                    "Preset name already exists"));
            return;
        }
        if (presets(root).length() >= MAX_PRESETS) {
            log("create rejected max=" + MAX_PRESETS);
            QuantaClient.bulletinUi("error",
                str("preset_max", "Maximum 5 presets"));
            return;
        }
        JSONObject active = activePreset(root);
        if (active != null && !switching) {
            captureLive(active);
        }
        JSONObject preset = newPreset("p" + System.currentTimeMillis(),
            name, icon, color);
        applySticker(preset, sticker);
        try {
            JSONObject enabled = new JSONObject();
            JSONObject settings = new JSONObject();
            ArrayList<Object[]> installed = pickerPlugins(context);
            if (mode == 2 && active != null) {
                preset.put("enabled", new JSONObject(
                    active.optJSONObject("enabled") == null ? "{}"
                        : active.optJSONObject("enabled").toString()));
                preset.put("plugins", new JSONObject(
                    active.optJSONObject("plugins") == null ? "{}"
                        : active.optJSONObject("plugins").toString()));
                preset.put("quanta", new JSONObject(
                    active.optJSONObject("quanta") == null ? "{}"
                        : active.optJSONObject("quanta").toString()));
            } else {
                JSONObject main = mainPreset(root);
                JSONObject mainSettings = main == null ? null
                    : main.optJSONObject("plugins");
                for (Object[] plugin : installed) {
                    String pluginId = String.valueOf(plugin[0]);
                    boolean chosen = mode == 1
                        && selected.contains(pluginId);
                    enabled.put(pluginId, chosen);
                    JSONObject copied = chosen && mainSettings != null
                        ? mainSettings.optJSONObject(pluginId) : null;
                    settings.put(pluginId, copied == null
                        ? new JSONObject()
                        : new JSONObject(copied.toString()));
                }
                preset.put("enabled", enabled);
                preset.put("plugins", settings);
                preset.put("quanta", mode == 1 && main != null
                    && main.optJSONObject("quanta") != null
                    ? new JSONObject(
                        main.optJSONObject("quanta").toString())
                    : new JSONObject());
            }
            presets(root).put(preset);
            boolean ok = saveRoot(context, root, "create");
            log("create preset=" + preset.optString("id")
                + " mode=" + mode + " selected=" + selected.size()
                + " enabled=" + enabledCount(preset) + " ok=" + ok);
            if (!ok) {
                QuantaClient.bulletinUi("error",
                    str("preset_create_failed",
                        "Preset create failed"));
                return;
            }
            log("create saved only no auto-switch preset="
                + preset.optString("id") + " active="
                + root.optString("active"));
            QuantaClient.bulletinUi("success",
                str("preset_saved", "Preset saved"));
            refreshUi(context);
        } catch (Throwable t) {
            QuantaLog.e(TAG, "[presets] create failed", t);
            QuantaClient.bulletinUi("error",
                str("preset_create_failed", "Preset create failed"));
        }
    }
}
