package com.quanta.permissions.gates;
import com.quanta.core.QuantaHookEngine.Handle;
import com.quanta.core.QuantaHookEngine.Chain;

import com.quanta.core.QuantaClient;
import com.quanta.core.QuantaConfig;
import com.quanta.core.QuantaDexLoader;
import com.quanta.core.QuantaHookEngine;
import com.quanta.core.QuantaLog;
import com.quanta.core.QuantaPerf;
import com.quanta.others.QuantaDebug;
import com.quanta.others.plugins.QuantaPills;
import com.quanta.permissions.QuantaPermissions;
import com.quanta.permissions.QuantaPermissionsLog;
import com.quanta.permissions.QuantaPermissionsPage;
import com.quanta.permissions.QuantaPermissionsV2;


import android.content.Context;
import android.content.Intent;

import com.chaquo.python.PyObject;
import com.chaquo.python.Python;

import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;


public class QuantaGates {

    private static final Set<String> registered = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static final Map<String, Handle> unhooks = new java.util.concurrent.ConcurrentHashMap<String, Handle>();
    private static final Map<String, Set<String>> loggedUses = new HashMap<String, Set<String>>();
    private static final Map<String, Integer> gateErrorCounts = new HashMap<String, Integer>();
    private static volatile boolean masterSwitchOn;
    private static volatile int expectedGates;
    private static volatile boolean integrityRunning;
    private static volatile int generation;
    private static volatile Thread integrityThread;
    private static volatile int integrityOwner;
    private static final Object integrityLock = new Object();
    private static final Set<String> unattributedSeen =
        java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static final Map<String, Integer> unattributedCounts =
        new java.util.concurrent.ConcurrentHashMap<String, Integer>();
    private static final Map<String, Long> unattributedSummaryAt =
        new java.util.concurrent.ConcurrentHashMap<String, Long>();
    private static Context appContext;

    private QuantaGates() {
    }

    public static synchronized String[] hookNames() {
        java.util.ArrayList<String> names =
            new java.util.ArrayList<String>(registered);
        java.util.Collections.sort(names);
        return names.toArray(new String[0]);
    }

    public static void install(boolean master) {
        Thread oldIntegrity;
        synchronized (integrityLock) {
            generation++;
            masterSwitchOn = master;
            oldIntegrity = integrityThread;
            integrityThread = null;
            integrityRunning = false;
            integrityOwner = 0;
        }
        if (oldIntegrity != null) oldIntegrity.interrupt();
        QuantaLog.i("PluginEngine", "[permv2] integrity owner reset gen="
            + generation + " master=" + master);
        com.quanta.permissions.QuantaPermissionsLog.setMaster(master);
        clearLoggedUses();
        loadConfig();
        QuantaPermissions.init(appContext);
        com.quanta.permissions.QuantaPermissionsV2.startAsync(appContext, master);
        try {
            reapply();
            com.quanta.permissions.QuantaPermissionsPage.scanInstalledPlugins();
            startIntegrity();
        } catch (Throwable t) {
            QuantaLog.e("PluginEngine", "permission gate install failed,"
                + " isolated", t);
        }
    }

    public static void reapply() {
        installCore();
        installUpdateReset();
        if (masterOn()) {
            register("gateSendSink", "org.telegram.messenger.SendMessagesHelper",
                "sendMessage", 1, sendSinkGate(10000));
            installIntentNative();
            installTl();
            installJava();
        } else {
            for (String name : new String[]{"gateSendSink", "gateIntentActivity1",
                    "gateIntentActivity2", "gateIntentWrapper1",
                    "gateNativeLoadLibrary", "gateNativeLoad", "gateTlSend",
                    "gateTlSendSync", "gateTlInternal", "gateTlNative"}) {
                unhook(name);
            }
            for (int i = 0; i < 40; i++) {
                unhook("gateJava" + i);
            }
        }
        expectedGates = masterOn() ? registered.size() : 0;
    }

    private static void startIntegrity() {
        final int gen;
        Thread oldThread = null;
        synchronized (integrityLock) {
            if (!masterOn()) return;
            gen = generation;
            if (integrityRunning && integrityOwner == gen
                    && integrityThread != null && integrityThread.isAlive()) {
                return;
            }
            if (integrityRunning || integrityThread != null) {
                oldThread = integrityThread;
                QuantaLog.i("PluginEngine",
                    "[permv2] integrity stale owner replaced old="
                    + integrityOwner + " new=" + gen);
            }
            integrityRunning = true;
            integrityOwner = gen;
            integrityThread = null;
        }
        if (oldThread != null) oldThread.interrupt();
        Thread thread = QuantaClient.newThread(new Runnable() {
            @Override
            public void run() {
                QuantaLog.i("PluginEngine", "[permv2] integrity start gen=" + gen
                    + " gates=" + registered.size()
                    + " expected=" + expectedGates);
                try {
                    while (masterOn() && gen == generation) {
                        try {
                            Thread.sleep(45000L
                                + (long) (Math.random() * 45000L));
                        } catch (InterruptedException ignored) {
                            break;
                        }
                        if (!masterOn() || gen != generation) break;
                        try {
                            integrityCycle(gen);
                        } catch (Throwable t) {
                            QuantaLog.e("PluginEngine",
                                "[permv2] integrity cycle failed", t);
                        }
                    }
                } finally {
                    synchronized (integrityLock) {
                        if (integrityOwner == gen) {
                            integrityRunning = false;
                            integrityThread = null;
                            integrityOwner = 0;
                        } else {
                            QuantaLog.i("PluginEngine",
                                "[permv2] integrity stale stop kept owner gen=" + gen
                                + " current=" + integrityOwner);
                        }
                    }
                    QuantaLog.i("PluginEngine", "[permv2] integrity stop gen=" + gen
                        + " master=" + masterOn());
                }
            }
        }, "quanta-perm-integrity");
        thread.setDaemon(true);
        synchronized (integrityLock) {
            if (integrityOwner != gen || !masterOn() || gen != generation) {
                QuantaLog.i("PluginEngine",
                    "[permv2] integrity spawn stale skipped gen=" + gen);
                return;
            }
            integrityThread = thread;
        }
        thread.start();
    }

    private static void integrityCycle(int gen) {
        long started = System.nanoTime();
        com.quanta.permissions.QuantaPermissionsV2.verifyRecordsAsync();
        String sinks = "";
        try {
            PyObject result = python("nativePermSinkState");
            sinks = result == null ? "" : result.toJava(String.class);
        } catch (Throwable t) {
            QuantaLog.e("PluginEngine",
                "[permv2] integrity sink check failed", t);
        }
        if (sinks != null && !sinks.isEmpty()) {
            QuantaLog.e("PluginEngine", "[permv2] integrity python sinks"
                + " replaced=" + sinks + " re-armed, offender unknown"
                + " so no plugin isolated");
            com.quanta.permissions.QuantaPermissionsV2.tamperBulletin(sinks);
        }
        if (!masterOn() || gen != generation) {
            return;
        }
        int count = registered.size();
        if (expectedGates > 0 && count < expectedGates) {
            QuantaLog.e("PluginEngine", "[permv2] integrity gates missing"
                + " registered=" + count + " expected=" + expectedGates
                + " re-registering, offender unknown so no plugin"
                + " isolated");
            com.quanta.permissions.QuantaPermissionsV2.tamperBulletin(
                "gates " + count + "/" + expectedGates);
            reapply();
        }
        com.quanta.core.QuantaClient.ensureSourceDir("integrity");
        QuantaLog.i("PluginEngine", "[permv2] integrity ok gates="
            + registered.size() + " expected=" + expectedGates
            + " sinks=" + (sinks == null || sinks.isEmpty()
                ? "ok" : sinks)
            + " ms=" + (System.nanoTime() - started) / 1000000L);
    }

    public static synchronized boolean unhook(String name) {
        Handle handle = unhooks.get(name);
        if (handle == null) {
            registered.remove(name);
            return false;
        }
        try {
            handle.unhook();
            unhooks.remove(name);
            registered.remove(name);
            return true;
        } catch (Throwable t) {
            QuantaLog.e("PluginEngine", "permission gate unhook failed " + name
                + " retained for retry", t);
            return false;
        }
    }

    public static void teardown() {
        Thread thread;
        synchronized (integrityLock) {
            generation++;
            masterSwitchOn = false;
            expectedGates = 0;
            thread = integrityThread;
            integrityThread = null;
            integrityRunning = false;
            integrityOwner = 0;
        }
        if (thread != null) thread.interrupt();
        int count = 0;
        int failed = 0;
        for (String name : new java.util.ArrayList<String>(registered)) {
            if (unhook(name)) {
                count++;
            } else {
                failed++;
            }
        }
        com.quanta.permissions.QuantaPermissionsLog.setMaster(false);
        clearLoggedUses();
        synchronized (gateErrorCounts) { gateErrorCounts.clear(); }
        unattributedSeen.clear();
        unattributedCounts.clear();
        unattributedSummaryAt.clear();
        synchronized (hookIds) { hookIds.clear(); }
        tlPermCache.clear();
        tlShortCache.clear();
        QuantaLog.i("PluginEngine", "[permv2] gates teardown unhooked="
            + count + " failed=" + failed + " remaining=" + registered.size());
    }

    public static void applyHookToggle(String hookName, boolean disabled) {
        if (disabled) {
            if (registered.contains(hookName) && expectedGates > 0) {
                expectedGates--;
            }
            unhook(hookName);
            return;
        }
        if (hookName != null && hookName.startsWith("gate") && !registered.contains(hookName)) {
            reapply();
        }
    }

    private static void loadConfig() {
        if (appContext == null) {
            try {
                Class<?> loader = Class.forName("org.telegram.messenger.ApplicationLoader");
                appContext = (Context) loader.getField("applicationContext").get(null);
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaGates", "loadConfig: caught Throwable", ignored);
            }
        }
        if (!QuantaConfig.ready()) {
            QuantaConfig.load(appContext);
        }
    }

    public static boolean masterOn() {
        return masterSwitchOn;
    }

    private static boolean checkPermission(String pid, String perm) {
        if (!masterOn()) {
            return true;
        }
        try {
            return QuantaPermissions.check(pid, perm);
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaGates", "checkPermission: caught Throwable", ignored);
            return QuantaPermissions.UI.equals(perm);
        }
    }

    private static int getLevel(String pid) {
        if (!masterOn()) {
            return QuantaPermissions.TRUSTED;
        }
        try {
            return QuantaPermissions.getLevel(pid);
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaGates", "getLevel: caught Throwable", ignored);
            return QuantaPermissions.ISOLATED;
        }
    }

    private static PyObject python(String name, Object... args) {
        return Python.getInstance().getModule("ElyxPlugins.quanta.main")
            .callAttr(name, args);
    }

    private static boolean gateInfra(String name) {
        return name.startsWith("com.quanta.permissions.gates.")
            || name.equals("com.quanta.permissions.QuantaPermissions")
            || name.startsWith("com.quanta.core.QuantaHookEngine")
            || name.startsWith("com.quanta.core.QuantaLog")
            || name.startsWith("com.quanta.core.QuantaPerf");
    }

    private static String attributedPid() {
        String current = QuantaPermissions.currentPlugin();
        if (current != null) {
            return current;
        }
        boolean python = false;
        for (StackTraceElement el : Thread.currentThread().getStackTrace()) {
            String name = el.getClassName();
            if (name.startsWith("com.quanta.") && !gateInfra(name)) return "quanta";
            if (name.startsWith("com.chaquo.python.")
                    || name.contains("PythonPluginsEngine")
                    || name.contains("Elyx")) {
                python = true;
                break;
            }
        }
        if (!python) {
            return null;
        }
        try {
            PyObject result = python("nativeGatePid");
            if (result == null) {
                return null;
            }
            String value = result.toJava(String.class);
            if (value != null && !value.isEmpty()) {
                return value;
            }
            return null;
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaGates", "attributedPid: caught Throwable", ignored);
            return null;
        }
    }

    private static boolean blockSelfDefence(Param param,
            int callbackIndex, String action) {
        String pid = attributedPid();
        if (pid == null || pid.isEmpty() || "quanta".equals(pid)) {
            return false;
        }
        notifyBlocked(pid, QuantaPermissions.HOOKS, action + " quanta");
        Object callback = param.args.length > callbackIndex
            ? param.args[callbackIndex] : null;
        if (callback != null) {
            try {
                callback.getClass().getMethod("run", Object.class)
                    .invoke(callback, "Blocked by Quanta");
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaGates", "blockSelfDefence: caught Throwable", ignored);
            }
        }
        param.setResult(null);
        return true;
    }

    private static void notifyBlocked(String pid, String perm, String detail) {
        try {
            com.quanta.permissions.QuantaPermissionsLog.gateBlocked(pid, perm, detail);
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaGates", "notifyBlocked: caught Throwable", ignored);
        }
    }

    public static void clearLoggedUses() {
        synchronized (loggedUses) {
            loggedUses.clear();
        }
    }

    private static boolean needsLog(String pid, String perm) {
        synchronized (loggedUses) {
            Set<String> perms = loggedUses.get(pid);
            return perms == null || !perms.contains(perm);
        }
    }

    private static void logUse(String pid, String perm, String detail) {
        synchronized (loggedUses) {
            Set<String> perms = loggedUses.get(pid);
            if (perms == null) {
                perms = new HashSet<String>();
                loggedUses.put(pid, perms);
            }
            if (!perms.add(perm)) {
                return;
            }
        }
        try {
            com.quanta.permissions.QuantaPermissionsLog.gateUsed(pid, perm, detail);
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaGates", "logUse: caught Throwable", ignored);
        }
    }

    private static void gateError(String name, Throwable ex) {
        int count;
        synchronized (gateErrorCounts) {
            Integer old = gateErrorCounts.get(name);
            count = old == null ? 1 : old + 1;
            gateErrorCounts.put(name, count);
        }
        QuantaLog.e("PluginEngine", name + " gate failed (" + count + "x): " + ex);
    }

    private static boolean guardCap(String perm, String detail) {
        if (!masterOn()) {
            return true;
        }
        String pid = null;
        try {
            pid = attributedPid();
            if (pid == null || "quanta".equals(pid)) {
                if (pid == null) {
                    auditUnattributed(perm, detail);
                }
                return true;
            }
            if (!checkPermission(pid, perm)) {
                notifyBlocked(pid, perm, detail);
                return false;
            }
            logUse(pid, perm, detail);
            return true;
        } catch (Throwable ex) {
            com.quanta.core.QuantaLog.e("QuantaGates", "guardCap: caught Throwable", ex);
            gateError("guard", ex);
            return pid == null || "quanta".equals(pid);
        }
    }

    private static void auditUnattributed(String perm, String detail) {
        int count = unattributedCounts.merge(perm, 1, Integer::sum);
        if (unattributedSeen.add(perm)) {
            unattributedSummaryAt.put(perm, System.currentTimeMillis());
            QuantaLog.i("PluginEngine", "[permv2] unattributed pass perm="
                + perm + " detail=" + detail
                + " client/async caller unknown, documented residual"
                + " repeats suppressed");
        } else if (count % 10000 == 0
                && System.currentTimeMillis()
                    - unattributedSummaryAt.getOrDefault(perm, 0L) >= 900000L) {
            unattributedSummaryAt.put(perm, System.currentTimeMillis());
            QuantaLog.i("PluginEngine", "[permv2] unattributed pass summary perm="
                + perm + " count=" + count + " repeats suppressed");
        }
    }

    private static Method findMethod(Class<?> cls, String name, int argCount) {
        return findMethod(cls, name, argCount, null);
    }

    private static Method findMethod(Class<?> cls, String name, int argCount,
            Class<?> lastType) {
        for (Class<?> c = cls; c != null; c = c.getSuperclass()) {
            Method found = null;
            for (Method m : c.getDeclaredMethods()) {
                if (m.getName().equals(name)) {
                    Class<?>[] types = m.getParameterTypes();
                    if (types.length == argCount
                            && (lastType == null
                                || (argCount > 0
                                    && types[argCount - 1] == lastType))) {
                        m.setAccessible(true);
                        return m;
                    }
                    found = m;
                }
            }
            if (found != null) {
                return null;
            }
        }
        return null;
    }

    private static Object fieldValue(Object target, String name) throws Exception {
        for (Class<?> c = target.getClass(); c != null; c = c.getSuperclass()) {
            try {
                Field field = c.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(target);
            } catch (NoSuchFieldException ignored) {
            }
        }
        throw new NoSuchFieldException(name);
    }

    private static class Param {
        public Object thisObject;
        public Object[] args;
        Object result; Throwable throwable; boolean resultSet;
        Param(Object t, Object[] a) { thisObject = t; args = a; }
        public Object getResult() { return result; }
        public void setResult(Object v) {
            result = v; resultSet = true; throwable = null;
        }
        public Throwable getThrowable() { return throwable; }
        public boolean hasThrowable() { return throwable != null; }
        public void setThrowable(Throwable v) {
            throwable = v; result = null; resultSet = false;
        }
    }

    private static abstract class Hook {
        final int priority;
        boolean hasBefore, hasAfter;
        Hook(int priority) { this.priority = priority; }
        protected void beforeHookedMethod(Param param) throws Throwable {}
        protected void afterHookedMethod(Param param) throws Throwable {}
    }

    private static final Map<String, Integer> hookIds =
        new java.util.concurrent.ConcurrentHashMap<String, Integer>();
    private static volatile long hookDisabledMask;
    private static volatile long hookDisabledGeneration = -1;

    private static int hookId(String name) {
        Integer id = hookIds.get(name);
        if (id != null) return id.intValue();
        synchronized (hookIds) {
            id = hookIds.get(name);
            if (id == null) {
                id = Integer.valueOf(hookIds.size());
                hookIds.put(name, id);
                hookDisabledGeneration = -1;
            }
            return id.intValue();
        }
    }

    private static void refreshHookDisabled() {
        long generation = QuantaConfig.generation();
        if (generation == hookDisabledGeneration) return;
        synchronized (hookIds) {
            if (generation == hookDisabledGeneration) return;
            loadConfig();
            long mask = 0;
            for (Map.Entry<String, Integer> entry : hookIds.entrySet()) {
                if (entry.getValue().intValue() < 64
                        && QuantaConfig.getBoolean(
                            "hook_disabled_" + entry.getKey(), false)) {
                    mask |= 1L << entry.getValue().intValue();
                }
            }
            hookDisabledMask = mask;
            hookDisabledGeneration = generation;
        }
    }

    private static boolean hookDisabled(String name) {
        int id = hookId(name);
        refreshHookDisabled();
        return id < 64 && (hookDisabledMask & (1L << id)) != 0;
    }

    private static boolean overridesHookPhase(Hook hook, String phase) {
        for (Class<?> cls = hook.getClass(); cls != null && cls != Hook.class;
                cls = cls.getSuperclass()) {
            try {
                cls.getDeclaredMethod(phase, Param.class);
                return true;
            } catch (NoSuchMethodException ignored) {
            }
        }
        return false;
    }

    private static void phase(String name, Hook hook, Param param,
            boolean before) {
        long start = com.quanta.core.QuantaPerf.enabled
            ? System.nanoTime() : 0L;
        try {
            if (before) hook.beforeHookedMethod(param);
            else hook.afterHookedMethod(param);
        } catch (Throwable t) {
            QuantaLog.e("PluginEngine", "gate "
                + (before ? "before" : "after") + " failed " + name, t);
        } finally {
            if (start != 0L) {
                com.quanta.core.QuantaPerf.record("gate:" + name,
                    System.nanoTime() - start);
            }
        }
    }

    private static Object run(String name, int id, Chain chain, Hook hook)
            throws Throwable {
        refreshHookDisabled();
        if ((hookDisabledMask & (1L << id)) != 0) return chain.proceed();
        Param param = new Param(chain.getThisObject(),
            chain.getArgs().toArray());
        if (hook.hasBefore) phase(name, hook, param, true);
        Throwable thrown = null;
        if (!param.resultSet && param.throwable == null) {
            try {
                param.result = chain.proceed(param.args);
                param.resultSet = true;
            } catch (Throwable t) {
                param.throwable = t;
                thrown = t;
            }
        }
        if (hook.hasAfter) phase(name, hook, param, false);
        if (param.throwable != null) {
            if (param.throwable == thrown) throw thrown;
            return chain.throwToCaller(param.throwable);
        }
        return param.result;
    }

    private static synchronized boolean hookMember(String name, Member target, Hook hook) {
        if (target == null || registered.contains(name)) {
            return target != null;
        }
        if (hookDisabled(name)) {
            return false;
        }
        try {
            hook.hasBefore = overridesHookPhase(hook, "beforeHookedMethod");
            hook.hasAfter = overridesHookPhase(hook, "afterHookedMethod");
            final int id = hookId(name);
            Handle handle = QuantaHookEngine.hook(name, target,
                hook.priority, chain -> run(name, id, chain, hook));
            Handle previous = unhooks.put(name, handle);
            if (previous != null && previous != handle) {
                try {
                    previous.unhook();
                    QuantaLog.i("PluginEngine",
                        "[hooks] duplicate gate handle unhooked name=" + name);
                } catch (Throwable t) {
                    QuantaLog.e("PluginEngine",
                        "[hooks] duplicate gate handle unhook failed name="
                        + name, t);
                }
            }
            registered.add(name);
            return true;
        } catch (Throwable t) {
            if (name.startsWith("gateJava")) {
                QuantaLog.w("PluginEngine", "permission gate register skipped " + name, t);
            } else {
                QuantaLog.e("PluginEngine", "permission gate register failed " + name, t);
            }
            return false;
        }
    }

    private static boolean register(String name, String className, String methodName,
            int argCount, Hook hook) {
        return register(name, className, methodName, argCount, null, hook);
    }

    private static boolean register(String name, String className, String methodName,
            int argCount, Class<?> lastType, Hook hook) {
        if (registered.contains(name)) {
            return true;
        }
        try {
            return hookMember(name,
                findMethod(Class.forName(className), methodName, argCount, lastType),
                hook);
        } catch (Throwable t) {
            QuantaLog.e("PluginEngine", "permission gate register failed " + name, t);
            return false;
        }
    }

    private static String argString(Object[] args, int index) {
        if (args == null || index >= args.length || args[index] == null) {
            return null;
        }
        return String.valueOf(args[index]);
    }

    private static final Object markToken = new Object();

    private static boolean selfEventStack() {
        return "quanta".equals(attributedPid());
    }

    private static Hook markGate(int priority, final boolean first) {
        return new Hook(priority) {
            @Override
            protected void beforeHookedMethod(Param param) {
                if (!masterOn()) return;
                try {
                    QuantaPermissions.pushCurrent(markToken,
                        argString(param.args,
                            first ? 0 : param.args.length - 1));
                } catch (Throwable ex) {
                    QuantaLog.e("PluginEngine",
                        "permission gate mark push failed: " + ex);
                }
            }

            @Override
            protected void afterHookedMethod(Param param) {
                try {
                    QuantaPermissions.popCurrent(markToken);
                } catch (Throwable ex) {
                    QuantaLog.e("PluginEngine", "mark pop failed: " + ex);
                }
            }
        };
    }

    private static void installCore() {
        int priority = 10000;
        Hook eventGate = new Hook(priority) {
            @Override
            protected void beforeHookedMethod(Param param) {
                String pid = null;
                try {
                    pid = argString(param.args, 0);
                    if (pid == null || pid.isEmpty()) {
                        return;
                    }
                    String name = argString(param.args, 1);
                    if ("quanta".equals(pid)) {
                        if (("send_message_hook".equals(name)
                                || "TLMethod_messages_setTyping".equals(name))
                                && selfEventStack()) {
                            QuantaLog.i("PluginEngine",
                                "[client-api] self event hook allowed name=" + name);
                            return;
                        }
                        notifyBlocked(pid, QuantaPermissions.MESSAGES_READ, "spoofed quanta event hook");
                        param.setResult(null);
                        return;
                    }
                    if (name == null) {
                        name = "";
                    }
                    String perm = "send_message_hook".equals(name)
                        ? QuantaPermissions.MESSAGES_SEND : QuantaPermissions.MESSAGES_READ;
                    if (!checkPermission(pid, perm)) {
                        notifyBlocked(pid, perm, name);
                        param.setResult(null);
                        return;
                    }
                    if (masterOn()) {
                        logUse(pid, perm, name);
                    }
                } catch (Throwable ex) {
                    com.quanta.core.QuantaLog.e("QuantaGates", "beforeHookedMethod: caught Throwable", ex);
                    gateError("event", ex);
                    if (pid != null) {
                        param.setResult(null);
                    }
                }
            }
        };
        register("gateEvent", "com.exteragram.messenger.plugins.PluginsController",
            "addEventHook", 4, eventGate);
        register("gateXposed", "com.exteragram.messenger.plugins.PluginsController",
            "addXposedHook", 2, xposedGate(priority, false));
        register("gateXposedMulti", "com.exteragram.messenger.plugins.PluginsController",
            "addXposedHooks", 2, xposedGate(priority, true));
        register("gatePartial", "com.exteragram.messenger.plugins.PluginsController",
            "addPartialHook", 2, partialGate(priority));
        if (masterOn()) {
            register("gateMenu", "com.exteragram.messenger.plugins.PluginsController",
                "addMenuItem", 2, new Hook(priority) {
                    @Override
                    protected void beforeHookedMethod(Param param) {
                        String pid = argString(param.args, 0);
                        if (pid == null || pid.isEmpty()
                                || "quanta".equals(pid)) {
                            return;
                        }
                        if (!checkPermission(pid, QuantaPermissions.UI)) {
                            notifyBlocked(pid, QuantaPermissions.UI,
                                "add menu item");
                            param.setResult(null);
                        }
                    }
                });
            Hook mark = markGate(priority, false);
            Hook markFirst = markGate(priority, true);
            String engine = "com.exteragram.messenger.plugins.PythonPluginsEngine";
            register("gateMarkPre", engine, "executePreRequestHook", 4, mark);
            register("gateMarkPost", engine, "executePostRequestHook", 5,
                String.class, mark);
            register("gateMarkUpdate", engine, "executeUpdateHook", 4, mark);
            register("gateMarkUpdates", engine, "executeUpdatesHook", 4, mark);
            register("gateMarkSend", engine, "executeSendMessageHook", 3, mark);
            register("gateMarkLoad", engine, "loadPlugin", 4, markFirst);
            register("gateMarkSettings", engine, "loadPluginSettings", 1, markFirst);
        } else {
            for (String name : new String[]{"gateMenu", "gateMarkPre", "gateMarkPost",
                    "gateMarkUpdate", "gateMarkUpdates", "gateMarkSend",
                    "gateMarkLoad", "gateMarkSettings"}) {
                unhook(name);
            }
        }
        register("gateSelfDisable", "com.exteragram.messenger.plugins.PluginsController",
            "setPluginEnabled", 3, new Hook(priority) {
                @Override
                protected void beforeHookedMethod(Param param) {
                    try {
                        if ("quanta".equals(argString(param.args, 0))
                                && Boolean.FALSE.equals(param.args[1])
                                && !blockSelfDefence(param, 2, "disable")) {
                            boolean sourceOk = com.quanta.core.QuantaClient
                                .ensureSourceDir("disable");
                            QuantaLog.i("PluginEngine",
                                "[source] disable check ok=" + sourceOk);
                        }
                    } catch (Throwable ex) {
                        com.quanta.core.QuantaLog.e("QuantaGates", "beforeHookedMethod: caught Throwable", ex);
                        gateError("selfDisable", ex);
                    }
                }
            });
        register("gateDeleteWipe", "com.exteragram.messenger.plugins.PluginsController",
            "deletePlugin", 2, new Hook(priority) {
                @Override
                protected void beforeHookedMethod(Param param) {
                    try {
                        if ("quanta".equals(argString(param.args, 0))
                                && !blockSelfDefence(param, 1, "delete")) {
                            try {
                                com.quanta.core.QuantaClient.python("nativeWipeLocalData");
                                QuantaLog.i("PluginEngine", "[wipe] python state cleared before delete");
                            } catch (Throwable t) {
                                QuantaLog.e("PluginEngine", "[wipe] python clear failed", t);
                            }
                            com.quanta.core.QuantaConfig.set("cloud_new_device_pending", true);
                            QuantaLog.i("PluginEngine", "[cloud] new device pending marked on delete");
                        }
                    } catch (Throwable ex) {
                        com.quanta.core.QuantaLog.e("QuantaGates", "beforeHookedMethod: caught Throwable", ex);
                        gateError("selfDelete", ex);
                    }
                }

                @Override
                protected void afterHookedMethod(Param param) {
                    try {
                        String pid = argString(param.args, 0);
                        if (pid == null || pid.isEmpty()) {
                            return;
                        }
                        if ("quanta".equals(pid)) {
                            final long deleteRequestedAt =
                                System.currentTimeMillis();
                            Runnable wipe = new Runnable() {
                                @Override
                                public void run() {
                                    com.quanta.core.QuantaDexLoader.extrasCall("com.quanta.others.QuantaDebug", "wipeAllLocalData", new Class<?>[]{long.class}, deleteRequestedAt);
                                }
                            };
                            try {
                                Class.forName("com.exteragram.messenger.plugins.PluginsController")
                                    .getMethod("runOnPluginsQueue", Runnable.class)
                                    .invoke(null, wipe);
                                QuantaLog.i("PluginEngine", "[wipe] queued after client delete");
                            } catch (Throwable t) {
                                QuantaLog.e("PluginEngine", "[wipe] queue failed, wipe now", t);
                                wipe.run();
                            }
                            return;
                        }
                        com.quanta.permissions.QuantaPermissionsPage.gatePluginDeleted(pid);
                    } catch (Throwable ex) {
                        QuantaLog.e("PluginEngine", "permission wipe failed: " + ex);
                    }
                }
            });
        QuantaLog.i("PluginEngine", "permission gate installed");
    }

    private static Hook xposedGate(int priority, final boolean multi) {
        return new Hook(priority) {
            @Override
            protected void beforeHookedMethod(Param param) {
                String pid = null;
                List<Object> handles = new ArrayList<Object>();
                try {
                    pid = argString(param.args, 0);
                    if (multi) {
                        Object unhooks = param.args.length > 1 ? param.args[1] : null;
                        if (unhooks instanceof List) {
                            handles.addAll((List<?>) unhooks);
                        }
                    } else if (param.args.length > 1) {
                        handles.add(param.args[1]);
                    }
                    for (Object handle : handles) {
                        if (handle == null) {
                            continue;
                        }
                        Object callback;
                        try {
                            callback = handle.getClass().getMethod("getCallback").invoke(handle);
                        } catch (Throwable ignored) {
                            com.quanta.core.QuantaLog.e("QuantaGates", "beforeHookedMethod: caught Throwable", ignored);
                            callback = null;
                        }
                        if (callback == null) {
                            continue;
                        }
                        String callbackName = callback.getClass().getName();
                        if (!callbackName.contains("PyMethodHook")) {
                            continue;
                        }
                        Object callbackPid;
                        try {
                            callbackPid = fieldValue(callback, "pluginId");
                        } catch (Throwable ignored) {
                            com.quanta.core.QuantaLog.e("QuantaGates", "beforeHookedMethod: caught Throwable", ignored);
                            callbackPid = null;
                        }
                        if (callbackPid != null && !String.valueOf(callbackPid).equals(pid)) {
                            try {
                                invokeNoArg(handle, "unhook");
                            } catch (Throwable ignored) {
                                com.quanta.core.QuantaLog.e("QuantaGates", "beforeHookedMethod: caught Throwable", ignored);
                            }
                            String blockedPid = pid != null ? pid : String.valueOf(callbackPid);
                            notifyBlocked(blockedPid, QuantaPermissions.HOOKS, "forged hook registration");
                            param.setResult(null);
                            return;
                        }
                    }
                    if (pid == null || pid.isEmpty() || "quanta".equals(pid)) {
                        return;
                    }
                    for (Object handle : handles) {
                        String target = hookedTarget(handle);
                        if (target != null && (target.startsWith("com.quanta.")
                                || target.startsWith("com.exteragram.hook.")
                                || target.startsWith(
                                    "de.robv.android.xposed.XposedBridge"))) {
                            notifyBlocked(pid, QuantaPermissions.HOOKS,
                                "reflection denylist " + target);
                            unhookAll(handles);
                            param.setResult(null);
                            return;
                        }
                    }
                    if (!checkPermission(pid, QuantaPermissions.HOOKS)) {
                        notifyBlocked(pid, QuantaPermissions.HOOKS, "install hook");
                        unhookAll(handles);
                        param.setResult(null);
                        return;
                    }
                    if (masterOn()) {
                        logUse(pid, QuantaPermissions.HOOKS, "install hook");
                    }
                } catch (Throwable ex) {
                    com.quanta.core.QuantaLog.e("QuantaGates", "beforeHookedMethod: caught Throwable", ex);
                    gateError("xposed", ex);
                    if (pid != null && !"quanta".equals(pid)) {
                        unhookAll(handles);
                        param.setResult(null);
                    }
                }
            }
        };
    }

    private static Hook partialGate(int priority) {
        return new Hook(priority) {
            @Override
            protected void beforeHookedMethod(Param param) {
                String pid = argString(param.args, 0);
                if (pid == null || pid.isEmpty() || "quanta".equals(pid)) {
                    return;
                }
                Object handle = param.args.length > 1 ? param.args[1] : null;
                String target = hookedTarget(handle);
                boolean denied = target != null && (target.startsWith("com.quanta.")
                        || target.startsWith("de.robv.android.xposed.XposedBridge")
                        || target.startsWith("com.exteragram.hook."));
                if (denied || !checkPermission(pid, QuantaPermissions.HOOKS)) {
                    notifyBlocked(pid, QuantaPermissions.HOOKS, denied
                        ? "reflection denylist " + target : "install hook");
                    unhookAll(java.util.Collections.singletonList(handle));
                    param.setResult(null);
                    return;
                }
                if (masterOn()) {
                    logUse(pid, QuantaPermissions.HOOKS, "install hook");
                }
            }
        };
    }

    private static Object invokeNoArg(Object target, String name)
            throws Exception {
        Method method = target.getClass().getMethod(name);
        method.setAccessible(true);
        return method.invoke(target);
    }

    private static String hookedTarget(Object handle) {
        try {
            Object member = null;
            try {
                member = invokeNoArg(handle, "getHookedMethod");
            } catch (NoSuchMethodException absent) {
                Object target = invokeNoArg(handle, "getTarget");
                member = target == null ? null
                    : invokeNoArg(target, "getMember");
            }
            return member instanceof Member
                ? ((Member) member).getDeclaringClass().getName() : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void unhookAll(List<Object> handles) {
        for (Object handle : handles) {
            if (handle != null) {
                try {
                    invokeNoArg(handle, "unhook");
                } catch (Throwable ex) {
                    QuantaLog.e("PluginEngine", "permission gate unhook failed: " + ex);
                }
            }
        }
    }

    private static String peerTitle(Object peer) {
        try {
            Class<?> userConfig = Class.forName("org.telegram.messenger.UserConfig");
            int account = userConfig.getField("selectedAccount").getInt(null);
            Class<?> controllerClass = Class.forName("org.telegram.messenger.MessagesController");
            Object controller = controllerClass.getMethod("getInstance", int.class)
                .invoke(null, account);
            long channelId = peerLong(peer, "channel_id");
            long chatId = peerLong(peer, "chat_id");
            long userId = peerLong(peer, "user_id");
            if (channelId != 0) {
                String title = chatTitle(controller, channelId);
                if (title != null) {
                    return title;
                }
            }
            if (chatId != 0) {
                String title = chatTitle(controller, chatId);
                if (title != null) {
                    return title;
                }
            }
            if (userId != 0) {
                Object user = controllerClass.getMethod("getUser", Long.class)
                    .invoke(controller, userId);
                if (user != null) {
                    String name = "";
                    Object first = fieldValue(user, "first_name");
                    Object last = fieldValue(user, "last_name");
                    if (first != null) {
                        name = String.valueOf(first);
                    }
                    if (last != null) {
                        name = (name + " " + last).trim();
                    }
                    if (!name.isEmpty()) {
                        return name;
                    }
                    Object username = fieldValue(user, "username");
                    if (username != null && !String.valueOf(username).isEmpty()) {
                        return "@" + username;
                    }
                }
            }
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaGates", "peerTitle: caught Throwable", ignored);
        }
        return null;
    }

    private static long peerLong(Object peer, String name) {
        long id = 0;
        try {
            Object value = fieldValue(peer, name);
            id = value instanceof Number ? ((Number) value).longValue() : 0;
        } catch (NoSuchFieldException absent) {
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaGates", "peerLong: caught Throwable", ignored);
        }
        if (id == 0) {
            try {
                Object nested = fieldValue(peer, "peer");
                if (nested != null && nested != peer) {
                    return peerLong(nested, name);
                }
            } catch (Throwable ignored) {
            }
        }
        return id;
    }

    private static String chatTitle(Object controller, long id) {
        try {
            Object chat = controller.getClass().getMethod("getChat", Long.class)
                .invoke(controller, id);
            if (chat != null) {
                Object title = fieldValue(chat, "title");
                if (title != null && !String.valueOf(title).isEmpty()) {
                    return String.valueOf(title);
                }
            }
        } catch (Throwable ignored) {
            com.quanta.core.QuantaLog.e("QuantaGates", "chatTitle: caught Throwable", ignored);
        }
        return null;
    }

    private static Hook sendSinkGate(int priority) {
        return new Hook(priority) {
            @Override
            protected void beforeHookedMethod(Param param) {
                if (!masterOn()) {
                    return;
                }
                String pid = null;
                try {
                    pid = attributedPid();
                    if (pid == null || pid.isEmpty() || "quanta".equals(pid)) {
                        return;
                    }
                    boolean allowed = checkPermission(pid,
                        QuantaPermissions.MESSAGES_SEND);
                    if (allowed && !needsLog(pid,
                            QuantaPermissions.MESSAGES_SEND)) {
                        return;
                    }
                    String detail = "send message";
                    try {
                        Object params = param.args.length > 0 ? param.args[0] : null;
                        if (params != null) {
                            Object peer = fieldValue(params, "peer");
                            if (peer != null) {
                                String title = peerTitle(peer);
                                if (title != null) {
                                    detail = "send to " + title;
                                }
                            }
                        }
                    } catch (Throwable ignored) {
                        com.quanta.core.QuantaLog.e("QuantaGates", "beforeHookedMethod: caught Throwable", ignored);
                    }
                    if (!allowed) {
                        notifyBlocked(pid, QuantaPermissions.MESSAGES_SEND, detail);
                        param.setResult(null);
                        return;
                    }
                    logUse(pid, QuantaPermissions.MESSAGES_SEND, detail);
                } catch (Throwable ex) {
                    com.quanta.core.QuantaLog.e("QuantaGates", "beforeHookedMethod: caught Throwable", ex);
                    gateError("send", ex);
                    if (pid != null && !"quanta".equals(pid)) {
                        param.setResult(null);
                    }
                }
            }
        };
    }

    private static void installIntentNative() {
        int priority = 10000;
        Hook intentGate = new Hook(priority) {
            @Override
            protected void beforeHookedMethod(Param param) {
                if (!masterOn()) {
                    return;
                }
                try {
                    String detail = null;
                    try {
                        Object arg = param.args.length > 0 ? param.args[0] : null;
                        if (arg instanceof Intent) {
                            Intent intent = (Intent) arg;
                            if (intent.getData() != null) {
                                detail = String.valueOf(intent.getData());
                            } else if (intent.getAction() != null) {
                                detail = intent.getAction();
                            }
                        }
                    } catch (Throwable ignored) {
                        com.quanta.core.QuantaLog.e("QuantaGates", "beforeHookedMethod: caught Throwable", ignored);
                    }
                    if (!guardCap(QuantaPermissions.INTENTS, detail)) {
                        param.setResult(null);
                    }
                } catch (Throwable ex) {
                    com.quanta.core.QuantaLog.e("QuantaGates", "beforeHookedMethod: caught Throwable", ex);
                    gateError("intent", ex);
                }
            }
        };
        register("gateIntentActivity1", "android.app.Activity", "startActivity", 1, intentGate);
        register("gateIntentActivity2", "android.app.Activity", "startActivity", 2, intentGate);
        register("gateIntentWrapper1", "android.content.ContextWrapper", "startActivity", 1, intentGate);
        Hook nativeGate = new Hook(priority) {
            @Override
            protected void beforeHookedMethod(Param param) {
                if (!masterOn()) {
                    return;
                }
                try {
                    String detail = param.args.length > 0
                        ? argString(param.args, param.args.length - 1) : null;
                    if (!guardCap(QuantaPermissions.NATIVE, detail)) {
                        param.setResult(null);
                    }
                } catch (Throwable ex) {
                    com.quanta.core.QuantaLog.e("QuantaGates", "beforeHookedMethod: caught Throwable", ex);
                    gateError("native", ex);
                }
            }
        };
        try {
            Method loadLibrary = findMethod(Runtime.class, "loadLibrary0", 2);
            if (loadLibrary == null) {
                loadLibrary = findMethod(Runtime.class, "loadLibrary0", 3);
            }
            hookMember("gateNativeLoadLibrary", loadLibrary, nativeGate);
            hookMember("gateNativeLoad", findMethod(Runtime.class, "load0", 2), nativeGate);
        } catch (Throwable ex) {
            QuantaLog.e("PluginEngine", "permission gate native hook failed: " + ex);
        }
        QuantaLog.i("PluginEngine", "intent/native gates installed");
    }

    private static void backupBeforeInstall(Object engine, String filePath,
            Object metadata) throws Exception {
        loadConfig();
        Class<?> cls = com.quanta.core.QuantaDexLoader.loadClass("plugins.dex",
            "com.quanta.others.plugins.QuantaPills",
            appContext == null ? QuantaGates.class.getClassLoader()
                : appContext.getClass().getClassLoader());
        String pid = com.quanta.permissions.QuantaPermissionsPage.installPid(
            engine, filePath, metadata);
        QuantaLog.i("PluginEngine", "[rollback] backup start plugin=" + pid);
        cls.getMethod("backupBeforeInstall", String.class).invoke(null, pid);
    }

    private static void installUpdateReset() {
        register("gateUpdateReset", "com.exteragram.messenger.plugins.PythonPluginsEngine",
            "loadPlugin", 4, new Hook(10000) {
                @Override
                protected void afterHookedMethod(Param param) {
                    try {
                        String pid = argString(param.args, 0);
                        if (pid != null && !pid.isEmpty()) {
                            com.quanta.permissions.QuantaPermissionsPage.resetIfCodeChanged(pid, null);
                        }
                    } catch (Throwable ex) {
                        QuantaLog.e("PluginEngine", "update reset failed: " + ex);
                    }
                }
            });
        Hook installSourceHook = new Hook(10000) {
                @Override
                protected void beforeHookedMethod(Param param) {
                    try {
                        backupBeforeInstall(param.thisObject,
                            argString(param.args, 0),
                            param.args.length > 1 ? param.args[1] : null);
                    } catch (Throwable ex) {
                        QuantaLog.w("PluginEngine",
                            "[rollback] backup skipped: " + ex);
                    }
                    try {
                        com.quanta.permissions.QuantaPermissionsPage.recordInstall(
                            param.thisObject, argString(param.args, 0),
                            param.args.length > 1 ? param.args[1] : null,
                            attributedPid());
                    } catch (Throwable ex) {
                        QuantaLog.e("PluginEngine",
                            "install source record failed: " + ex);
                    }
                }
                @Override
                protected void afterHookedMethod(Param param) {
                    try {
                        if (!param.hasThrowable()) {
                            com.quanta.permissions.QuantaPermissionsPage
                                .scanAfterInstall(param.thisObject,
                                    argString(param.args, 0),
                                    param.args.length > 1
                                        ? param.args[1] : null);
                        } else {
                            com.quanta.permissions.QuantaPermissionsPage
                                .clearInstallScanSuppress(param.thisObject,
                                    argString(param.args, 0),
                                    param.args.length > 1
                                        ? param.args[1] : null);
                            QuantaLog.w("PluginEngine",
                                "[permissions] install scan skipped "
                                    + "install failed");
                        }
                    } catch (Throwable ex) {
                        QuantaLog.e("PluginEngine",
                            "[permissions] install scan queue failed: "
                                + ex);
                    }
                }
            };
        int loadArgs = 4;
        try {
            boolean hasFour = false;
            boolean hasThree = false;
            for (Method method : Class.forName(
                    "com.exteragram.messenger.plugins.PythonPluginsEngine")
                    .getDeclaredMethods()) {
                if (!"loadPluginFromFile".equals(method.getName())) continue;
                if (method.getParameterTypes().length == 4) hasFour = true;
                if (method.getParameterTypes().length == 3) hasThree = true;
            }
            loadArgs = hasFour ? 4 : hasThree ? 3 : 4;
            QuantaLog.i("PluginEngine",
                "[install] loadPluginFromFile hook args=" + loadArgs
                + " hasThree=" + hasThree + " hasFour=" + hasFour);
        } catch (Throwable t) {
            QuantaLog.w("PluginEngine",
                "[install] loadPluginFromFile variant check failed: " + t);
        }
        register("gateInstallSource",
            "com.exteragram.messenger.plugins.PythonPluginsEngine",
            "loadPluginFromFile", loadArgs, installSourceHook);
        QuantaLog.i("PluginEngine", "plugin update reset hook installed");
    }

    private static final Set<String> TL_READ_NS = new HashSet<String>();
    static {
        TL_READ_NS.add("messages");
        TL_READ_NS.add("users");
        TL_READ_NS.add("contacts");
        TL_READ_NS.add("channels");
        TL_READ_NS.add("stickers");
        TL_READ_NS.add("help");
        TL_READ_NS.add("updates");
        TL_READ_NS.add("photos");
    }

    private static final Map<String, String> tlPermCache =
        new java.util.concurrent.ConcurrentHashMap<String, String>();
    private static final Map<String, String> tlShortCache =
        new java.util.concurrent.ConcurrentHashMap<String, String>();

    private static String tlRequestPerm(String fullName) {
        String cached = tlPermCache.get(fullName);
        if (cached != null) {
            return cached.length() == 0 ? null : cached;
        }
        String result = tlRequestPermUncached(fullName);
        tlPermCache.put(fullName, result == null ? "" : result);
        return result;
    }

    private static String tlRequestPermUncached(String fullName) {
        String ns = null;
        String method = null;
        if (fullName.contains("$TL_")) {
            String tail = fullName.split("\\$TL_", 2)[1];
            int split = tail.indexOf('_');
            if (split >= 0) {
                ns = tail.substring(0, split);
                method = tail.substring(split + 1);
            }
        } else if (fullName.contains(".tl.TL_") && fullName.contains("$")) {
            int split = fullName.lastIndexOf('$');
            String outer = fullName.substring(0, split);
            method = fullName.substring(split + 1);
            ns = outer.split("\\.tl\\.TL_", 2)[1];
        }
        if (ns == null || method == null) {
            return null;
        }
        String verb = method.toLowerCase();
        if ("upload".equals(ns)) {
            if (verb.startsWith("get")) {
                return QuantaPermissions.MESSAGES_READ;
            }
            if (verb.startsWith("save")) {
                return QuantaPermissions.MESSAGES_SEND;
            }
            return null;
        }
        if (TL_READ_NS.contains(ns) && startsWithAny(verb, "get", "search", "read", "check", "view")) {
            return QuantaPermissions.MESSAGES_READ;
        }
        if ("messages".equals(ns)
                && startsWithAny(verb, "send", "forward", "edit", "delete", "update", "set", "mark")) {
            return QuantaPermissions.MESSAGES_SEND;
        }
        return null;
    }

    private static boolean startsWithAny(String value, String... prefixes) {
        for (String prefix : prefixes) {
            if (value.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    private static String tlShortName(String fullName) {
        String cached = tlShortCache.get(fullName);
        if (cached != null) {
            return cached;
        }
        String shortName = fullName.substring(fullName.lastIndexOf('.') + 1);
        if (shortName.contains("$")) {
            shortName = shortName.substring(shortName.lastIndexOf('$') + 1);
        }
        if (shortName.startsWith("TL_")) {
            shortName = shortName.substring(3);
        }
        int split = shortName.indexOf('_');
        if (split >= 0) {
            shortName = shortName.substring(0, split) + "." + shortName.substring(split + 1);
        }
        tlShortCache.put(fullName, shortName);
        return shortName;
    }

    private static final ThreadLocal<int[]> tlGateDepth =
        new ThreadLocal<int[]>();

    private static Hook tlGate(int priority, final boolean voidMethod) {
        return new Hook(priority) {
            @Override
            protected void beforeHookedMethod(Param param) {
                if (!masterOn()) {
                    return;
                }
                int[] depth = tlGateDepth.get();
                if (depth == null) {
                    depth = new int[1];
                    tlGateDepth.set(depth);
                }
                if (depth[0] > 0) {
                    depth[0]++;
                    return;
                }
                depth[0] = 1;
                String pid = null;
                try {
                    pid = attributedPid();
                    if (pid == null || pid.isEmpty() || "quanta".equals(pid)) {
                        return;
                    }
                    String name = "";
                    try {
                        if (param.args.length > 0 && param.args[0] != null) {
                            name = param.args[0].getClass().getName();
                        }
                    } catch (Throwable ex) {
                        QuantaLog.d("PluginEngine", "tl gate arg probe failed: " + ex);
                    }
                    String perm = tlRequestPerm(name);
                    String shortName = tlShortName(name);
                    if (perm != null) {
                        if (!checkPermission(pid, perm)) {
                            notifyBlocked(pid, perm, shortName);
                        } else {
                            logUse(pid, perm, shortName);
                            return;
                        }
                    } else {
                        if (getLevel(pid) == QuantaPermissions.TRUSTED) {
                            return;
                        }
                        notifyBlocked(pid, "full", shortName);
                    }
                    param.setResult(voidMethod ? null : Integer.valueOf(0));
                } catch (Throwable ex) {
                    com.quanta.core.QuantaLog.e("QuantaGates", "beforeHookedMethod: caught Throwable", ex);
                    gateError("tl", ex);
                    if (pid != null && !"quanta".equals(pid)) {
                        param.setResult(voidMethod ? null : Integer.valueOf(0));
                    }
                }
            }

            @Override
            protected void afterHookedMethod(Param param) {
                int[] depth = tlGateDepth.get();
                if (depth != null && depth[0] > 0) {
                    depth[0]--;
                }
            }
        };
    }

    private static void installTl() {
        int priority = 10000;
        String manager = "org.telegram.tgnet.ConnectionsManager";
        register("gateTlSend", manager, "sendRequest", 9, tlGate(priority, false));
        register("gateTlSendSync", manager, "sendRequestSync", 8, tlGate(priority, false));
        register("gateTlInternal", manager, "sendRequestInternal", 10, tlGate(priority, true));
        QuantaLog.i("PluginEngine", "TL gate installed");
        register("gateTlNative", manager, "native_sendRequest", 8, tlGate(priority, true));
        QuantaLog.i("PluginEngine", "TL native gate installed");
    }

    private static final String[] extRoots =
        {"/storage/", "/sdcard/", "/mnt/sdcard/", "/mnt/media_rw/"};

    private static boolean extPath(String path) {
        if (path == null) {
            return false;
        }
        String absolute = path;
        if (absolute.contains("..") || !absolute.startsWith("/")) {
            absolute = new File(absolute).getAbsolutePath();
        }
        for (String root : extRoots) {
            if (absolute.startsWith(root) || (absolute + "/").equals(root)) {
                return true;
            }
        }
        return false;
    }

    private static final java.util.concurrent.ConcurrentHashMap<String, Object[]>
        gateMethodCache =
            new java.util.concurrent.ConcurrentHashMap<String, Object[]>();

    private static Object callNoArg(Object target, String name)
            throws Exception {
        Object[] entry = gateMethodCache.get(name);
        Method method;
        if (entry != null && entry[0] == target.getClass()) {
            method = (Method) entry[1];
        } else {
            method = target.getClass().getMethod(name);
            gateMethodCache.put(name,
                new Object[]{target.getClass(), method});
        }
        return method.invoke(target);
    }

    private static Hook javaGate(int priority, final String perm,
            final String kind, final boolean ctor) {
        return new Hook(priority) {
            @Override
            protected void beforeHookedMethod(Param param) {
                if (!masterOn()) {
                    return;
                }
                try {
                    String detail = kind;
                    try {
                        if ("fileArg".equals(kind)) {
                            detail = param.args[0] == null ? null
                                : ((File) param.args[0]).getPath();
                        } else if ("filePathArg".equals(kind)) {
                            detail = argString(param.args, 0);
                        } else if ("fileThis".equals(kind)) {
                            detail = param.thisObject == null ? null
                                : ((File) param.thisObject).getPath();
                        } else if ("url".equals(kind)) {
                            detail = String.valueOf(
                                callNoArg(param.thisObject, "getHost"));
                        } else if ("okhttpArg".equals(kind)) {
                            Object url = param.args[0] == null ? null
                                : callNoArg(param.args[0], "url");
                            detail = url == null ? null : String.valueOf(
                                callNoArg(url, "host"));
                        } else if ("okhttpThis".equals(kind)) {
                            Object request = callNoArg(param.thisObject, "request");
                            Object url = callNoArg(request, "url");
                            detail = String.valueOf(callNoArg(url, "host"));
                        } else if (kind.startsWith("v2uri")) {
                            detail = argString(param.args, 0);
                        } else if (kind.startsWith("v2intent")) {
                            Intent intent = (Intent) param.args[0];
                            detail = intent == null ? null : intent.getData() != null
                                ? String.valueOf(intent.getData()) : intent.getAction();
                        }
                    } catch (Throwable ignored) {
                        com.quanta.core.QuantaLog.e("QuantaGates", "beforeHookedMethod: caught Throwable", ignored);
                        detail = null;
                    }
                    if (("fileArg".equals(kind) || "fileThis".equals(kind)
                            || "filePathArg".equals(kind))
                            && (detail == null || !extPath(detail))) {
                        return;
                    }
                    boolean allowed = guardCap(perm, detail);
                    if (!allowed) {
                        if (ctor || kind.startsWith("v2")) {
                            try {
                                param.setThrowable(new SecurityException(
                                    "Quanta: " + perm + " permission not granted"));
                            } catch (Throwable ignored) {
                                com.quanta.core.QuantaLog.e("QuantaGates", "beforeHookedMethod: caught Throwable", ignored);
                                param.setResult(null);
                            }
                        } else {
                            param.setResult(null);
                        }
                    }
                } catch (Throwable ex) {
                    com.quanta.core.QuantaLog.e("QuantaGates", "beforeHookedMethod: caught Throwable", ex);
                    gateError("java", ex);
                }
            }
        };
    }

    private static Class<?> sigClass(String name) throws Exception {
        if ("boolean".equals(name)) {
            return Boolean.TYPE;
        }
        if ("int".equals(name)) {
            return Integer.TYPE;
        }
        if ("long".equals(name)) {
            return Long.TYPE;
        }
        return Class.forName(name);
    }

    private static void installJava() {
        int priority = 10000;
        Object[][] gates = {
            {"java.io.FileInputStream", null, new String[]{"java.io.File"}, QuantaPermissions.FILES, "fileArg", true},
            {"java.io.FileInputStream", null, new String[]{"java.lang.String"}, QuantaPermissions.FILES, "filePathArg", true},
            {"java.io.FileOutputStream", null, new String[]{"java.lang.String"}, QuantaPermissions.FILES, "filePathArg", true},
            {"java.io.FileOutputStream", null, new String[]{"java.lang.String", "boolean"}, QuantaPermissions.FILES, "filePathArg", true},
            {"java.io.RandomAccessFile", null, new String[]{"java.lang.String", "java.lang.String"}, QuantaPermissions.FILES, "filePathArg", true},
            {"java.io.FileOutputStream", null, new String[]{"java.io.File", "boolean"}, QuantaPermissions.FILES, "fileArg", true},
            {"java.io.RandomAccessFile", null, new String[]{"java.io.File", "java.lang.String"}, QuantaPermissions.FILES, "fileArg", true},
            {"java.io.File", "list", new String[]{}, QuantaPermissions.FILES, "fileThis", false},
            {"java.io.File", "listFiles", new String[]{}, QuantaPermissions.FILES, "fileThis", false},
            {"java.net.Socket", "connect", new String[]{"java.net.SocketAddress"}, QuantaPermissions.NETWORK, "socket connect", false},
            {"java.net.Socket", "connect", new String[]{"java.net.SocketAddress", "int"}, QuantaPermissions.NETWORK, "socket connect", false},
            {"java.net.DatagramSocket", "send", new String[]{"java.net.DatagramPacket"}, QuantaPermissions.NETWORK, "datagram send", false},
            {"java.net.URL", "openConnection", new String[]{}, QuantaPermissions.NETWORK, "url", false},
            {"java.net.URL", "openConnection", new String[]{"java.net.Proxy"}, QuantaPermissions.NETWORK, "url", false},
            {"okhttp3.OkHttpClient", "newCall", new String[]{"okhttp3.Request"}, QuantaPermissions.NETWORK, "okhttpArg", false},
            {"okhttp3.internal.connection.RealCall", "execute", new String[]{}, QuantaPermissions.NETWORK, "okhttpThis", false},
            {"okhttp3.internal.connection.RealCall", "enqueue", new String[]{"okhttp3.Callback"}, QuantaPermissions.NETWORK, "okhttpThis", false},
            {"java.nio.channels.SocketChannel", "connect", new String[]{"java.net.SocketAddress"}, QuantaPermissions.NETWORK, "v2 socket channel connect", false},
            {"android.content.ContentResolver", "openInputStream", new String[]{"android.net.Uri"}, QuantaPermissions.FILES, "v2uri open input", false},
            {"android.content.ContentResolver", "openOutputStream", new String[]{"android.net.Uri"}, QuantaPermissions.FILES, "v2uri open output", false},
            {"android.content.ContentResolver", "openOutputStream", new String[]{"android.net.Uri", "java.lang.String"}, QuantaPermissions.FILES, "v2uri open output", false},
            {"android.content.ContextWrapper", "sendBroadcast", new String[]{"android.content.Intent"}, QuantaPermissions.INTENTS, "v2intent send broadcast", false},
            {"android.content.ContextWrapper", "startService", new String[]{"android.content.Intent"}, QuantaPermissions.INTENTS, "v2intent start service", false},
            {"android.content.ContextWrapper", "startForegroundService", new String[]{"android.content.Intent"}, QuantaPermissions.INTENTS, "v2intent start foreground service", false},
            {"java.lang.ProcessBuilder", "start", new String[]{}, QuantaPermissions.NATIVE, "v2 process start", false},
            {"android.app.ContextImpl", "sendBroadcast", new String[]{"android.content.Intent"}, QuantaPermissions.INTENTS, "v2intent send broadcast", false},
            {"android.app.ContextImpl", "startService", new String[]{"android.content.Intent"}, QuantaPermissions.INTENTS, "v2intent start service", false},
            {"android.app.ContextImpl", "startForegroundService", new String[]{"android.content.Intent"}, QuantaPermissions.INTENTS, "v2intent start foreground service", false},
            {"org.telegram.messenger.MessagesStorage", "getInstance", new String[]{"int"}, QuantaPermissions.MESSAGES_READ, "v2 storage instance", false},
            {"org.telegram.messenger.MessagesStorage", "getDatabase", new String[]{}, QuantaPermissions.MESSAGES_READ, "v2 storage database", false},
            {"org.telegram.messenger.MessagesStorage", "getMessages", new String[]{"long", "long", "boolean", "int", "int", "int", "int", "int", "int", "int", "long", "int", "boolean", "boolean", "org.telegram.messenger.Timer"}, QuantaPermissions.MESSAGES_READ, "v2 storage messages", false},
            {"org.telegram.messenger.MessagesStorage", "getDialogs", new String[]{"int", "int", "int", "boolean"}, QuantaPermissions.MESSAGES_READ, "v2 storage dialogs", false},
        };
        int installed = 0;
        for (int index = 0; index < gates.length; index++) {
            Object[] gate = gates[index];
            String className = (String) gate[0];
            String methodName = (String) gate[1];
            String[] sigNames = (String[]) gate[2];
            try {
                Class<?> cls = Class.forName(className);
                Class<?>[] sig = new Class<?>[sigNames.length];
                for (int i = 0; i < sigNames.length; i++) {
                    sig[i] = sigClass(sigNames[i]);
                }
                Member member;
                if (methodName == null) {
                    Constructor<?> ctor = cls.getDeclaredConstructor(sig);
                    ctor.setAccessible(true);
                    member = ctor;
                } else {
                    Method method;
                    try {
                        method = cls.getDeclaredMethod(methodName, sig);
                    } catch (NoSuchMethodException missing) {
                        method = null;
                        for (Method candidate : cls.getDeclaredMethods()) {
                            if (candidate.getName().equals(methodName)) {
                                if (method != null) {
                                    throw missing;
                                }
                                method = candidate;
                            }
                        }
                        if (method == null) {
                            throw missing;
                        }
                        QuantaLog.w("PluginEngine", "java gate variant resolved "
                            + className + "." + methodName + " args="
                            + method.getParameterTypes().length);
                    }
                    if (Modifier.isAbstract(method.getModifiers())) {
                        if (!"java.nio.channels.SocketChannel".equals(className)) {
                            throw new IllegalStateException("abstract gate target");
                        }
                        java.nio.channels.SocketChannel probe =
                            java.nio.channels.SocketChannel.open();
                        try {
                            method = probe.getClass()
                                .getDeclaredMethod(methodName, sig);
                        } finally {
                            probe.close();
                        }
                        QuantaLog.i("PluginEngine", "java gate concrete resolved "
                            + className + "." + methodName + " -> "
                            + method.getDeclaringClass().getName());
                    }
                    method.setAccessible(true);
                    member = method;
                }
                String name = "gateJava" + index;
                if (hookMember(name, member, javaGate(priority, (String) gate[3],
                        (String) gate[4], (Boolean) gate[5]))) {
                    installed++;
                }
            } catch (Throwable ex) {
                QuantaLog.w("PluginEngine", "java gate skipped for "
                    + className + "." + methodName + ": " + ex);
            }
        }
        QuantaLog.i("PluginEngine", "java gates installed (" + installed + "/" + gates.length
            + ")");
    }
}
