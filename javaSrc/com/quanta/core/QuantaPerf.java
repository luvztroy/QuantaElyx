package com.quanta.core;

import android.app.Activity;
import android.app.Application;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Display;
import android.view.FrameMetrics;
import android.view.Window;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLongArray;

public class QuantaPerf {

    public static volatile boolean enabled;

    private static final Map<String, AtomicLongArray> stats =
        new ConcurrentHashMap<String, AtomicLongArray>();

    private static final int[] phaseMetrics = {
        FrameMetrics.UNKNOWN_DELAY_DURATION,
        FrameMetrics.INPUT_HANDLING_DURATION,
        FrameMetrics.ANIMATION_DURATION,
        FrameMetrics.LAYOUT_MEASURE_DURATION,
        FrameMetrics.DRAW_DURATION,
        FrameMetrics.SYNC_DURATION,
        FrameMetrics.COMMAND_ISSUE_DURATION,
        FrameMetrics.SWAP_BUFFERS_DURATION,
        FrameMetrics.GPU_DURATION
    };
    private static final String[] phaseNames = {
        "unknown", "input", "anim", "layout", "draw", "sync",
        "command", "swap", "gpu"
    };
    private static final Object frameLock = new Object();
    private static final long[] phaseTotals = new long[phaseMetrics.length];
    private static final long[] phaseMax = new long[phaseMetrics.length];
    private static final long[] phaseScratch = new long[phaseMetrics.length];
    private static long frameCount;
    private static long frameOverCount;
    private static long frameDropped;
    private static long frameTotalNs;
    private static long frameWorstNs;
    private static long frameOverrunNs;
    private static long frameDeadlineNs;
    private static long settleCount;
    private static long settleTotalNs;
    private static long settleWorstNs;
    private static long settleStartNs;
    private static int settleGoodStreak;
    private static boolean settling;
    private static boolean frameWarned;
    private static Handler frameHandler;
    private static FrameListener frameListener;
    private static FrameCallbacks frameCallbacks;
    private static WeakReference<Application> frameApp =
        new WeakReference<Application>(null);
    private static WeakReference<Window> frameWindow =
        new WeakReference<Window>(null);
    private static long attachDeadlineNs = 16666667L;

    public static void setEnabled(boolean value) {
        if (value == enabled) {
            return;
        }
        if (value) {
            stats.clear();
            resetFrames();
            frameWarned = false;
            enabled = true;
            startFrames();
        } else {
            enabled = false;
            stopFrames();
            flush();
            flushFrames();
        }
    }

    public static void record(String name, long elapsedNs) {
        AtomicLongArray entry = stats.get(name);
        if (entry == null) {
            AtomicLongArray fresh = new AtomicLongArray(3);
            entry = stats.putIfAbsent(name, fresh);
            if (entry == null) {
                entry = fresh;
            }
        }
        entry.incrementAndGet(0);
        entry.addAndGet(1, elapsedNs);
        long max = entry.get(2);
        while (elapsedNs > max
                && !entry.compareAndSet(2, max, elapsedNs)) {
            max = entry.get(2);
        }
        if (elapsedNs > 50000000L) {
            QuantaLog.i("QuantaPerf", "[perf] " + name + " took "
                + (elapsedNs / 1000000L) + "ms");
        }
    }

    public static void recordFrame(long totalNs, long deadlineNs) {
        recordFrame(totalNs, deadlineNs,
            System.nanoTime() - totalNs, null, 0);
    }

    private static void recordFrame(long totalNs, long deadlineNs,
            long startNs, long[] phases, int dropped) {
        if (!enabled || totalNs < 0 || deadlineNs <= 0) {
            return;
        }
        synchronized (frameLock) {
            frameCount++;
            frameDropped += dropped;
            frameTotalNs += totalNs;
            frameDeadlineNs = deadlineNs;
            if (totalNs > frameWorstNs) {
                frameWorstNs = totalNs;
            }
            if (phases != null) {
                for (int i = 0; i < phaseTotals.length; i++) {
                    long phase = phases[i];
                    if (phase > 0) {
                        phaseTotals[i] += phase;
                        if (phase > phaseMax[i]) {
                            phaseMax[i] = phase;
                        }
                    }
                }
            }
            if (!settling) {
                settling = true;
                settleStartNs = startNs;
                settleGoodStreak = 0;
            }
            if (totalNs > deadlineNs) {
                frameOverCount++;
                frameOverrunNs += totalNs - deadlineNs;
                settleStartNs = startNs;
                settleGoodStreak = 0;
            } else if (++settleGoodStreak >= 3) {
                long settleNs = startNs + totalNs - settleStartNs;
                if (settleNs > 0) {
                    settleCount++;
                    settleTotalNs += settleNs;
                    if (settleNs > settleWorstNs) {
                        settleWorstNs = settleNs;
                    }
                }
                settling = false;
                settleGoodStreak = 0;
            }
        }
    }

    private static void resetFrames() {
        synchronized (frameLock) {
            frameCount = 0;
            frameOverCount = 0;
            frameDropped = 0;
            frameTotalNs = 0;
            frameWorstNs = 0;
            frameOverrunNs = 0;
            frameDeadlineNs = 0;
            settleCount = 0;
            settleTotalNs = 0;
            settleWorstNs = 0;
            settleStartNs = 0;
            settleGoodStreak = 0;
            settling = false;
            for (int i = 0; i < phaseTotals.length; i++) {
                phaseTotals[i] = 0;
                phaseMax[i] = 0;
            }
        }
    }

    private static String ms(long ns) {
        return String.valueOf((ns / 100000L) / 10.0);
    }

    private static void flushFrames() {
        long count;
        long over;
        long dropped;
        long total;
        long worst;
        long overrun;
        long deadline;
        long settles;
        long settleTotal;
        long settleWorst;
        long[] totals = new long[phaseTotals.length];
        long[] maxes = new long[phaseMax.length];
        synchronized (frameLock) {
            count = frameCount;
            over = frameOverCount;
            dropped = frameDropped;
            total = frameTotalNs;
            worst = frameWorstNs;
            overrun = frameOverrunNs;
            deadline = frameDeadlineNs;
            settles = settleCount;
            settleTotal = settleTotalNs;
            settleWorst = settleWorstNs;
            System.arraycopy(phaseTotals, 0, totals, 0, totals.length);
            System.arraycopy(phaseMax, 0, maxes, 0, maxes.length);
        }
        resetFrames();
        if (count == 0) {
            QuantaLog.i("QuantaPerf",
                "[perf] frames=0 frame metrics unavailable or no frames drawn");
            return;
        }
        QuantaLog.i("QuantaPerf", "[perf] frames=" + count
            + " overDeadline=" + over
            + " (" + ((over * 1000L / count) / 10.0) + "%)"
            + " dropped=" + dropped
            + " deadline=" + ms(deadline) + "ms"
            + " avg=" + ms(total / count) + "ms"
            + " worst=" + ms(worst) + "ms"
            + " overrunTotal=" + ms(overrun) + "ms"
            + " settle count=" + settles
            + " avg=" + (settles == 0 ? "0"
                : ms(settleTotal / settles)) + "ms"
            + " worst=" + ms(settleWorst) + "ms");
        StringBuilder phases = new StringBuilder("[perf] frame phases avg/max ms");
        for (int i = 0; i < phaseNames.length; i++) {
            phases.append(' ').append(phaseNames[i]).append('=')
                .append(ms(totals[i] / count)).append('/')
                .append(ms(maxes[i]));
        }
        QuantaLog.i("QuantaPerf", phases.toString());
    }

    private static void warnFrames(String message, Throwable t) {
        if (frameWarned) {
            return;
        }
        frameWarned = true;
        QuantaLog.w("QuantaPerf", "[perf] frame metrics " + message
            + (t == null ? "" : ": " + t));
    }

    private static void startFrames() {
        if (Build.VERSION.SDK_INT < 24) {
            warnFrames("unavailable api=" + Build.VERSION.SDK_INT, null);
            return;
        }
        try {
            Class<?> loader = Class.forName(
                "org.telegram.messenger.ApplicationLoader");
            Object context = loader.getField("applicationContext").get(null);
            if (!(context instanceof Application)) {
                warnFrames("unavailable reason=no-application", null);
                return;
            }
            Application app = (Application) context;
            if (frameHandler == null) {
                frameHandler = new Handler(Looper.getMainLooper());
            }
            if (frameListener == null) {
                frameListener = new FrameListener();
            }
            if (frameCallbacks == null) {
                frameCallbacks = new FrameCallbacks();
                app.registerActivityLifecycleCallbacks(frameCallbacks);
                frameApp = new WeakReference<Application>(app);
            }
            Object activity = null;
            try {
                activity = Class.forName("org.telegram.ui.LaunchActivity")
                    .getField("instance").get(null);
            } catch (Throwable ignored) {
            }
            if (activity instanceof Activity) {
                attachWindow((Activity) activity);
            }
            QuantaLog.i("QuantaPerf", "[perf] frame metrics started"
                + " attached=" + (frameWindow.get() != null)
                + " deadline=" + ms(attachDeadlineNs) + "ms");
        } catch (Throwable t) {
            warnFrames("start failed, hook perf only", t);
        }
    }

    private static void stopFrames() {
        try {
            Window window = frameWindow.get();
            if (window != null && frameListener != null) {
                window.removeOnFrameMetricsAvailableListener(frameListener);
            }
        } catch (Throwable t) {
            warnFrames("listener remove failed", t);
        }
        frameWindow = new WeakReference<Window>(null);
        try {
            Application app = frameApp.get();
            if (app != null && frameCallbacks != null) {
                app.unregisterActivityLifecycleCallbacks(frameCallbacks);
            }
        } catch (Throwable t) {
            warnFrames("callbacks unregister failed", t);
        }
        frameCallbacks = null;
        frameApp = new WeakReference<Application>(null);
    }

    private static void attachWindow(Activity activity) {
        if (!enabled || activity == null || frameListener == null) {
            return;
        }
        try {
            Window window = activity.getWindow();
            if (window == null) {
                return;
            }
            Window current = frameWindow.get();
            if (current == window) {
                return;
            }
            if (current != null) {
                current.removeOnFrameMetricsAvailableListener(frameListener);
            }
            Display display = window.getDecorView() == null ? null
                : window.getDecorView().getDisplay();
            float refresh = display == null ? 0 : display.getRefreshRate();
            if (refresh > 0) {
                attachDeadlineNs = (long) (1000000000.0 / refresh);
            }
            window.addOnFrameMetricsAvailableListener(
                frameListener, frameHandler);
            frameWindow = new WeakReference<Window>(window);
        } catch (Throwable t) {
            warnFrames("attach failed, hook perf only", t);
        }
    }

    private static void detachWindow(Activity activity) {
        try {
            Window window = frameWindow.get();
            if (window != null && activity != null
                    && activity.getWindow() == window
                    && frameListener != null) {
                window.removeOnFrameMetricsAvailableListener(frameListener);
                frameWindow = new WeakReference<Window>(null);
            }
        } catch (Throwable t) {
            warnFrames("detach failed", t);
        }
    }

    private static class FrameListener
            implements Window.OnFrameMetricsAvailableListener {
        @Override
        public void onFrameMetricsAvailable(Window window,
                FrameMetrics metrics, int dropCountSinceLastInvocation) {
            if (!enabled) {
                return;
            }
            long total = metrics.getMetric(FrameMetrics.TOTAL_DURATION);
            long start = metrics.getMetric(
                FrameMetrics.INTENDED_VSYNC_TIMESTAMP);
            long deadline = attachDeadlineNs;
            if (Build.VERSION.SDK_INT >= 31) {
                long deadlineAt = metrics.getMetric(13);
                long span = deadlineAt - start;
                if (span > 0 && span < 100000000L) {
                    deadline = span;
                }
            }
            for (int i = 0; i < phaseMetrics.length; i++) {
                phaseScratch[i] = i == phaseMetrics.length - 1
                        && Build.VERSION.SDK_INT < 26
                    ? 0 : metrics.getMetric(phaseMetrics[i]);
            }
            recordFrame(total, deadline, start, phaseScratch,
                dropCountSinceLastInvocation);
        }
    }

    private static class FrameCallbacks
            implements Application.ActivityLifecycleCallbacks {
        @Override
        public void onActivityCreated(Activity activity, Bundle state) {
        }

        @Override
        public void onActivityStarted(Activity activity) {
        }

        @Override
        public void onActivityResumed(Activity activity) {
            attachWindow(activity);
        }

        @Override
        public void onActivityPaused(Activity activity) {
            detachWindow(activity);
        }

        @Override
        public void onActivityStopped(Activity activity) {
        }

        @Override
        public void onActivitySaveInstanceState(Activity activity,
                Bundle state) {
        }

        @Override
        public void onActivityDestroyed(Activity activity) {
            detachWindow(activity);
        }
    }

    private static void flush() {
        List<Map.Entry<String, AtomicLongArray>> entries =
            new ArrayList<Map.Entry<String, AtomicLongArray>>(
                stats.entrySet());
        Collections.sort(entries,
            new Comparator<Map.Entry<String, AtomicLongArray>>() {
            @Override
            public int compare(Map.Entry<String, AtomicLongArray> a,
                    Map.Entry<String, AtomicLongArray> b) {
                return Long.compare(b.getValue().get(1),
                    a.getValue().get(1));
            }
        });
        for (Map.Entry<String, AtomicLongArray> entry : entries) {
            AtomicLongArray value = entry.getValue();
            if (value.get(0) == 0) {
                continue;
            }
            QuantaLog.i("QuantaPerf", "[perf] " + entry.getKey() + ": "
                + value.get(0) + " calls, "
                + (value.get(1) / 1000000L)
                + "ms total, " + (value.get(2) / 1000000L) + "ms max");
        }
        stats.clear();
    }
}
