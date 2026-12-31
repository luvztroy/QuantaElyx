package com.quanta.core;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;

import org.json.JSONObject;

import java.lang.reflect.Method;
import java.util.Iterator;

public class QuantaEngine {

    static String build = "";
    static String dex = "";
    static volatile boolean running = false;
    static volatile int generation = 0;
    static long startedAt = 0L;
    static JSONObject settings = null;
    static Application application = null;
    static Application.ActivityLifecycleCallbacks lifecycle = null;
    static int featureCount = 0;

    public static void init(String json) {
        try {
            JSONObject data = new JSONObject(json);
            build = data.optString("build", "");
            dex = data.optString("dex", "");
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaEngine", "[engine] init failed", t);
        }
    }

    public static synchronized boolean start(String settingsJson) {
        QuantaClient.closed = false;
        com.quanta.core.QuantaConfig.resetWiped();
        if (running) {
            com.quanta.core.QuantaLog.i("QuantaEngine",
                "[engine] start duplicate ignored gen=" + generation);
            return false;
        }
        long t0 = System.nanoTime();
        try {
            settings = settingsJson == null || settingsJson.length() == 0
                ? new JSONObject() : new JSONObject(settingsJson);
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaEngine",
                "[engine] settings snapshot parse failed", t);
            settings = new JSONObject();
        }
        if (settings.length() <= 3 && !com.quanta.core.QuantaConfig.getBoolean(
                "cloud_new_device_checked", false)) {
            com.quanta.core.QuantaConfig.set("cloud_new_device_pending", true);
            com.quanta.core.QuantaLog.i("QuantaEngine",
                "[cloud] new device pending marked on fresh load settings="
                    + settings.length());
        }
        int enabled = 0;
        Iterator<String> keys = settings.keys();
        while (keys.hasNext()) {
            if (settings.optBoolean(keys.next(), false)) {
                enabled++;
            }
        }
        generation++;
        featureCount = 0;
        startedAt = t0;
        running = true;
        boolean lifecycleOk = registerLifecycle();
        com.quanta.core.QuantaLog.i("QuantaEngine",
            "[engine] start gen=" + generation + " build=" + build + " dex=" + dex
                + " settings=" + settings.length() + " enabled=" + enabled
                + " lifecycle=" + lifecycleOk
                + " ms=" + (System.nanoTime() - t0) / 1000000L);
        return true;
    }

    public static synchronized void stop() {
        QuantaClient.closed = true;
        if (!running) {
            com.quanta.core.QuantaLog.i("QuantaEngine",
                "[engine] stop skipped: not running gen=" + generation);
            return;
        }
        running = false;
        unregisterLifecycle();
        settings = null;
        com.quanta.core.QuantaLog.i("QuantaEngine",
            "[engine] stop gen=" + generation + " features=" + featureCount
                + " upMs=" + (System.nanoTime() - startedAt) / 1000000L);
    }

    public static boolean isRunning() {
        return running;
    }

    public static int generation() {
        return generation;
    }


    public static void markPhase(String phase) {
        com.quanta.core.QuantaLog.i("QuantaEngine",
            "[engine] phase " + phase + " gen=" + generation
                + " ms=" + (System.nanoTime() - startedAt) / 1000000L);
    }

    public static synchronized void featureActivated(String name) {
        featureCount++;
        com.quanta.core.QuantaLog.i("QuantaEngine",
            "[engine] feature active " + name + " count=" + featureCount
                + " ms=" + (System.nanoTime() - startedAt) / 1000000L);
    }

    static boolean registerLifecycle() {
        try {
            Class<?> loader = Class.forName("org.telegram.messenger.ApplicationLoader");
            Object context = loader.getField("applicationContext").get(null);
            if (!(context instanceof Application)) {
                Method getApp = context.getClass().getMethod("getApplicationContext");
                context = getApp.invoke(context);
            }
            if (!(context instanceof Application)) {
                com.quanta.core.QuantaLog.e("QuantaEngine",
                    "[engine] lifecycle failed: no Application");
                return false;
            }
            application = (Application) context;
            lifecycle = new Application.ActivityLifecycleCallbacks() {
                @Override public void onActivityCreated(Activity activity, Bundle state) {
                    com.quanta.core.QuantaLog.d("QuantaEngine",
                        "[engine] activity created " + activity.getClass().getSimpleName());
                }
                @Override public void onActivityStarted(Activity activity) {}
                @Override public void onActivityResumed(Activity activity) {
                    com.quanta.core.QuantaLog.d("QuantaEngine",
                        "[engine] activity resumed " + activity.getClass().getSimpleName());
                }
                @Override public void onActivityPaused(Activity activity) {}
                @Override public void onActivityStopped(Activity activity) {}
                @Override public void onActivitySaveInstanceState(Activity activity, Bundle state) {}
                @Override public void onActivityDestroyed(Activity activity) {}
            };
            application.registerActivityLifecycleCallbacks(lifecycle);
            return true;
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaEngine", "[engine] lifecycle failed", t);
            application = null;
            lifecycle = null;
            return false;
        }
    }

    static void unregisterLifecycle() {
        try {
            if (application != null && lifecycle != null) {
                application.unregisterActivityLifecycleCallbacks(lifecycle);
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaEngine",
                "[engine] lifecycle unregister failed", t);
        }
        application = null;
        lifecycle = null;
    }
}
