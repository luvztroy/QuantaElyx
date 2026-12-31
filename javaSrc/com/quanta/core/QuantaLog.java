package com.quanta.core;


import com.chaquo.python.Python;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.RandomAccessFile;
import java.io.Writer;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

public class QuantaLog {

    private static final Object lock = new Object();
    private static final ArrayDeque<String> logLines = new ArrayDeque<String>();
    private static final ArrayDeque<Object[]> errorLines = new ArrayDeque<Object[]>();
    private static ArrayList<String> pending = new ArrayList<String>();
    private static final SimpleDateFormat stampFormat =
        new SimpleDateFormat("HH:mm:ss", Locale.US);
    private static long stampSecond = -1;
    private static String stampText = "";
    private static volatile boolean debugEnabled;
    private static volatile boolean disabled;
    private static volatile boolean stopped;
    private static volatile int flusherGeneration;
    private static volatile boolean flusherStarted;
    private static volatile Thread flusherThread;
    private static String filesDir = "";
    private static String legacyFilesDir = "";
    private static File logPath;

    public static void init(String clientJson) {
        try {
            JSONObject client = new JSONObject(clientJson == null ? "{}" : clientJson);
            filesDir = client.optString("filesDir", "");
            legacyFilesDir = client.optString("legacyFilesDir", "");
        } catch (Throwable ignored) {
        }
        synchronized (lock) {
            logPath = null;
        }
    }

    public static void initLog() {
        synchronized (lock) {
            disabled = false;
            stopped = false;
            flusherGeneration++;
        }
    }

    public static void setDebug(boolean enabled) {
        debugEnabled = enabled;
    }

    public static boolean debugEnabled() {
        return debugEnabled;
    }

    public static void d(String tag, String msg) {
        if (!debugEnabled) {
            return;
        }
        emit("DEBUG", tag, msg, null);
    }

    public static void d(String tag, String msg, Throwable t) {
        if (!debugEnabled) {
            return;
        }
        emit("DEBUG", tag, msg, t);
    }

    public static void i(String tag, String msg) {
        emit("INFO", tag, msg, null);
    }

    public static void w(String tag, String msg) {
        emit("WARN", tag, msg, null);
    }

    public static void w(String tag, String msg, Throwable t) {
        emit("WARN", tag, msg, t);
    }

    public static void e(String tag, String msg) {
        emit("ERROR", tag, msg, null);
    }

    public static void e(String tag, String msg, Throwable t) {
        emit("ERROR", tag, msg, t);
    }

    private static void emit(String level, String tag, String msg, Throwable t) {
        String text = "[" + tag + "] " + msg;
        if (t != null) {
            StringBuilder trace = new StringBuilder();
            for (Throwable cur = t; cur != null; cur = cur.getCause()) {
                trace.append(cur).append('\n');
                StackTraceElement[] frames = cur.getStackTrace();
                for (int i = 0; i < frames.length && i < 60; i++) {
                    trace.append("\tat ").append(frames[i]).append('\n');
                }
                if (frames.length > 60) {
                    trace.append("\t... ").append(frames.length - 60)
                        .append(" more\n");
                }
                if (cur.getCause() == cur) {
                    break;
                }
            }
            text += "\n" + trace;
        }
        emitRaw(level, text);
    }

    public static void emitRaw(String level, String msg) {
        if ("DEBUG".equals(level) && !debugEnabled) {
            return;
        }
        if (disabled || stopped) {
            return;
        }
        String safeLevel = level == null ? "INFO" : level;
        String safeMsg = msg == null ? "" : msg;
        long nowMs = System.currentTimeMillis();
        String line;
        boolean debug;
        synchronized (lock) {
            if (disabled || stopped) {
                return;
            }
            long second = nowMs / 1000;
            if (second != stampSecond) {
                stampSecond = second;
                stampText = stampFormat.format(new Date(nowMs));
            }
            line = stampText + " [" + safeLevel + "] " + safeMsg;
            logLines.addLast(line);
            while (logLines.size() > 20000) {
                logLines.removeFirst();
            }
            if ("ERROR".equals(safeLevel)) {
                errorLines.addLast(new Object[]{Double.valueOf(nowMs / 1000.0), safeMsg});
                while (errorLines.size() > 50) {
                    errorLines.removeFirst();
                }
            }
            pending.add(line);
            if (pending.size() >= 200) {
                lock.notifyAll();
            }
            debug = debugEnabled;
        }
        ensureFlusher();
        if (("ERROR".equals(safeLevel) || "CRASH".equals(safeLevel))
                && !safeMsg.startsWith("[community]")
                && !safeMsg.startsWith("[crashreport]")
                && !safeMsg.startsWith("[telemetry]")) {
            if (!safeMsg.startsWith("[dexstore]")
                    && !safeMsg.startsWith("[dexsheet]")) {
                python("nativeCrashLog", line);
            }
            try {
                String detail = "unknown";
                int end = safeMsg.indexOf(']');
                if (safeMsg.startsWith("[") && end > 1) {
                    detail = safeMsg.substring(1, end).toLowerCase(Locale.US)
                        .replaceAll("[^a-z0-9_]", "_");
                    if (detail.length() > 64) {
                        detail = detail.substring(0, 64);
                    }
                }
                com.quanta.core.QuantaServerConfig.Telemetry.event(
                    "CRASH".equals(safeLevel) ? "crash" : "error",
                    "failed", "", detail, 0);
            } catch (Throwable ignored) {
            }
        }
        if (debug) {
            python("nativeDebugLog", "[Quanta!][" + safeLevel + "] " + safeMsg);
        }
    }

    private static void python(String method, String arg) {
        try {
            Python.getInstance().getModule("ElyxPlugins.quanta.main")
                .callAttr(method, arg);
        } catch (Throwable ignored) {
            if ("nativeDebugLog".equals(method)) {
                System.out.println(arg);
            }
        }
    }

    private static void ensureFlusher() {
        final int generation;
        synchronized (lock) {
            if (disabled || stopped || flusherStarted) {
                return;
            }
            flusherStarted = true;
            generation = flusherGeneration;
        }
        Thread thread = new Thread(new Runnable() {
            @Override
            public void run() {
                while (flusherStarted && !stopped && !disabled
                        && generation == flusherGeneration) {
                    synchronized (lock) {
                        try {
                            lock.wait(3000);
                        } catch (InterruptedException ignored) {
                        }
                    }
                    try {
                        flush();
                    } catch (Throwable ignored) {
                    }
                }
            }
        }, "QuantaLog");
        synchronized (lock) {
            if (stopped || disabled || generation != flusherGeneration) {
                flusherStarted = false;
                return;
            }
            flusherThread = thread;
        }
        thread.setDaemon(true);
        try {
            thread.start();
        } catch (Throwable t) {
            synchronized (lock) {
                if (generation == flusherGeneration) {
                    flusherStarted = false;
                    flusherThread = null;
                }
            }
            System.out.println("[QuantaLog] flusher start failed: " + t);
        }
    }

    public static void stopFlusher() {
        Thread thread;
        synchronized (lock) {
            stopped = true;
            flusherGeneration++;
            flusherStarted = false;
            thread = flusherThread;
            flusherThread = null;
        }
        if (thread != null && thread.isAlive()
                && thread != Thread.currentThread()) {
            thread.interrupt();
        }
        flush();
        System.out.println("[QuantaLog] flusher stopped gen=" + flusherGeneration);
    }

    public static void flush() {
        ArrayList<String> lines;
        synchronized (lock) {
            if (pending.isEmpty()) {
                return;
            }
            lines = pending;
            pending = new ArrayList<String>();
        }
        appendFile(lines);
    }

    public static String logFilePath() {
        File file = logFile();
        return file == null ? "" : file.getAbsolutePath();
    }

    private static File logFile() {
        synchronized (lock) {
            if (logPath != null) {
                return logPath;
            }
        }
        try {
            String base = filesDir;
            if (base == null || base.length() == 0) {
                Class<?> loader = Class.forName("org.telegram.messenger.ApplicationLoader");
                Object fixed = loader.getMethod("getFilesDirFixed").invoke(null);
                base = fixed == null ? "" : String.valueOf(fixed);
            }
            if (base.length() == 0) {
                return null;
            }
            File dir = new File(base, "quanta");
            if (!dir.exists()) {
                dir.mkdirs();
            }
            File file = new File(dir, "logs.txt");
            if (!file.exists() && legacyFilesDir != null && legacyFilesDir.length() > 0) {
                File legacy = new File(new File(legacyFilesDir, "quanta"), "logs.txt");
                if (legacy.isFile()) {
                    copy(legacy, file);
                }
            }
            File old = new File(dir, "latestlog.txt");
            if (old.exists() && !file.exists()) {
                old.renameTo(file);
            }
            synchronized (lock) {
                logPath = file;
            }
            return file;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void copy(File from, File to) throws Exception {
        FileInputStream input = new FileInputStream(from);
        FileOutputStream output = new FileOutputStream(to);
        byte[] buffer = new byte[8192];
        int read;
        while ((read = input.read(buffer)) >= 0) {
            output.write(buffer, 0, read);
        }
        input.close();
        output.close();
    }

    private static void appendFile(ArrayList<String> lines) {
        if (disabled) {
            return;
        }
        try {
            File file = logFile();
            if (file == null) {
                return;
            }
            long size = file.exists() ? file.length() : 0;
            if (file.exists()
                    && System.currentTimeMillis() - file.lastModified() > 86400000L) {
                file.delete();
                size = 0;
            }
            if (size > 1000000) {
                RandomAccessFile input = new RandomAccessFile(file, "r");
                input.seek(size - 500000);
                byte[] tail = new byte[500000];
                input.readFully(tail);
                input.close();
                FileOutputStream output = new FileOutputStream(file, false);
                output.write("[log rotated]\n".getBytes("UTF-8"));
                output.write(tail);
                output.close();
            }
            Writer writer = new OutputStreamWriter(
                new FileOutputStream(file, true), "UTF-8");
            for (String line : lines) {
                writer.write(line);
                writer.write("\n");
            }
            writer.close();
        } catch (Throwable ignored) {
        }
    }

    public static String logLinesJson() {
        JSONArray out = new JSONArray();
        synchronized (lock) {
            for (String line : logLines) {
                out.put(line);
            }
        }
        return out.toString();
    }

    public static String errorLinesJson() {
        JSONArray out = new JSONArray();
        synchronized (lock) {
            for (Object[] entry : errorLines) {
                JSONArray pair = new JSONArray();
                pair.put(entry[0]);
                pair.put(entry[1]);
                out.put(pair);
            }
        }
        return out.toString();
    }

    private static void resetBuffers() {
        synchronized (lock) {
            pending = new ArrayList<String>();
            logLines.clear();
            errorLines.clear();
        }
    }

    public static void disable() {
        synchronized (lock) {
            disabled = true;
            stopped = true;
            flusherGeneration++;
            flusherStarted = false;
        }
        Thread thread = flusherThread;
        flusherThread = null;
        if (thread != null && thread.isAlive()
                && thread != Thread.currentThread()) thread.interrupt();
        resetBuffers();
        synchronized (lock) {
            logPath = null;
        }
    }

    public static void clearLog() {
        if (stopped) {
            System.out.println("[QuantaLog] clear skipped while stopped");
            return;
        }
        disabled = false;
        resetBuffers();
        try {
            File file = logFile();
            if (file != null) {
                new FileOutputStream(file, false).close();
            }
        } catch (Throwable ignored) {
        }
    }
}
