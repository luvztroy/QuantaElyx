package com.quanta.core;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

public final class QuantaHookEngine {

    public interface Chain {
        Member getMember();
        Object getThisObject();
        List<Object> getArgs();
        Object arg(int index);
        Object proceed() throws Throwable;
        Object proceed(Object[] args) throws Throwable;
        Void throwToCaller(Throwable throwable) throws Throwable;
    }

    public interface Interceptor {
        Object intercept(Chain chain) throws Throwable;
    }

    public interface Handle {
        void unhook();
    }

    public static class Param {
        public Member method;
        public Object thisObject;
        public Object[] args;
        public Object result;
        public Throwable throwable;
        public boolean resultSet;
        public Object attachment;

        Param(Member m, Object t, Object[] a) {
            method = m; thisObject = t; args = a;
        }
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

    public interface PhaseHook {
        void before(Param param);
        void after(Param param);
    }

    private static volatile Boolean direct;
    private static volatile boolean logged;

    private QuantaHookEngine() {
    }

    public static Handle hook(String name, Member target, int priority,
            Interceptor body) throws Throwable {
        boolean useDirect = direct();
        logEngine(name, useDirect);
        return useDirect
            ? Direct.hook(name, target, priority, body)
            : Xposed.hook(name, target, priority, body);
    }

    public static Handle hookPhases(String name, Member target,
            int priority, PhaseHook body) throws Throwable {
        boolean useDirect = direct();
        logEngine(name, useDirect);
        return useDirect
            ? Direct.hookPhases(name, target, priority, body)
            : Xposed.hookPhases(name, target, priority, body);
    }

    private static void logEngine(String name, boolean useDirect) {
        if (!logged) {
            logged = true;
            QuantaLog.i("QuantaHooks", "[hooks] engine="
                + (useDirect ? "exteraHook" : "xposedBridge")
                + " first=" + name);
        }
    }

    private static boolean direct() {
        Boolean value = direct;
        if (value == null) {
            synchronized (QuantaHookEngine.class) {
                value = direct;
                if (value == null) {
                    try {
                        Class.forName("com.exteragram.hook.ExteraHook",
                            false, QuantaHookEngine.class.getClassLoader());
                        value = Boolean.TRUE;
                    } catch (Throwable t) {
                        value = Boolean.FALSE;
                    }
                    direct = value;
                }
            }
        }
        return value.booleanValue();
    }

    private static void registerCleanup(String name, String methodName,
            Class<?> handleType, Object handle) {
        try {
            Class<?> controller = Class.forName(
                "com.exteragram.messenger.plugins.PluginsController");
            Method instance = controller.getMethod("getInstance");
            controller.getMethod(methodName, String.class, handleType)
                .invoke(instance.invoke(null), "quanta", handle);
        } catch (Throwable t) {
            QuantaLog.e("QuantaHooks",
                "cleanup register failed " + name, t);
        }
    }

    private static final class Direct {
        static Handle hook(String name, Member target, int priority,
                final Interceptor body) {
            final com.exteragram.hook.HookHandle handle =
                com.exteragram.hook.ExteraHook.hook(target)
                    .priority(priority)
                    .intercept(chain -> body.intercept(new Chain() {
                        public Member getMember() {
                            return chain.getMember();
                        }
                        public Object getThisObject() {
                            return chain.getThisObject();
                        }
                        public List<Object> getArgs() {
                            return chain.getArgs();
                        }
                        public Object arg(int index) {
                            return chain.arg(index);
                        }
                        public Object proceed() throws Throwable {
                            return chain.proceed();
                        }
                        public Object proceed(Object[] args)
                                throws Throwable {
                            return chain.proceed(args);
                        }
                        public Void throwToCaller(Throwable throwable)
                                throws Throwable {
                            return chain.throwToCaller(throwable);
                        }
                    }));
            registerCleanup(name, "addPartialHook",
                com.exteragram.hook.HookHandle.class, handle);
            return () -> handle.unhook();
        }

        static Handle hookPhases(String name, Member target, int priority,
                final PhaseHook body) {
            return hook(name, target, priority, chain -> {
                Param param = new Param(chain.getMember(),
                    chain.getThisObject(), chain.getArgs().toArray());
                body.before(param);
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
                body.after(param);
                if (param.throwable != null) {
                    if (param.throwable == thrown) throw thrown;
                    return chain.throwToCaller(param.throwable);
                }
                return param.result;
            });
        }
    }

    private static final class Xposed {
        static Handle hook(String name, Member target, int priority,
                Interceptor body) throws Throwable {
            de.robv.android.xposed.XC_MethodHook.Unhook unhook =
                de.robv.android.xposed.XposedBridge.hookMethod(target,
                    new de.robv.android.xposed.XC_MethodHook(priority) {
                        @Override
                        protected void beforeHookedMethod(
                                MethodHookParam param) {
                            try {
                                param.setResult(body.intercept(
                                    new Chain() {
                                        public Member getMember() {
                                            return target;
                                        }
                                        public Object getThisObject() {
                                            return param.thisObject;
                                        }
                                        public List<Object> getArgs() {
                                            return Arrays.asList(
                                                param.args.clone());
                                        }
                                        public Object arg(int index) {
                                            return param.args[index];
                                        }
                                        public Object proceed()
                                                throws Throwable {
                                            return proceed(param.args);
                                        }
                                        public Object proceed(
                                                Object[] args)
                                                throws Throwable {
                                            try {
                                                return de.robv.android.xposed
                                                    .XposedBridge
                                                    .invokeOriginalMethod(
                                                        target,
                                                        param.thisObject,
                                                        args);
                                            } catch (
                                                    InvocationTargetException e) {
                                                throw e.getCause() != null
                                                    ? e.getCause() : e;
                                            }
                                        }
                                        public Void throwToCaller(
                                                Throwable throwable)
                                                throws Throwable {
                                            throw throwable;
                                        }
                                    }));
                            } catch (Throwable t) {
                                param.setThrowable(t);
                            }
                        }
                    });
            registerCleanup(name, "addXposedHook",
                de.robv.android.xposed.XC_MethodHook.Unhook.class, unhook);
            return () -> unhook.unhook();
        }

        static Handle hookPhases(String name, final Member target,
                int priority, final PhaseHook body) throws Throwable {
            final Map<Object, Param> pending = Collections.synchronizedMap(
                new IdentityHashMap<Object, Param>());
            de.robv.android.xposed.XC_MethodHook.Unhook unhook =
                de.robv.android.xposed.XposedBridge.hookMethod(target,
                    new de.robv.android.xposed.XC_MethodHook(priority) {
                        @Override
                        protected void beforeHookedMethod(
                                MethodHookParam param) {
                            Param phase = new Param(target,
                                param.thisObject, param.args);
                            pending.put(param, phase);
                            try {
                                body.before(phase);
                            } catch (Throwable t) {
                                phase.setThrowable(t);
                            }
                            param.args = phase.args;
                            if (phase.throwable != null) {
                                param.setThrowable(phase.throwable);
                            } else if (phase.resultSet) {
                                param.setResult(phase.result);
                            }
                        }

                        @Override
                        protected void afterHookedMethod(
                                MethodHookParam param) {
                            Param phase = pending.remove(param);
                            if (phase == null) {
                                phase = new Param(target,
                                    param.thisObject, param.args);
                            }
                            phase.result = param.getResult();
                            phase.throwable = param.getThrowable();
                            phase.resultSet = true;
                            try {
                                body.after(phase);
                            } catch (Throwable t) {
                                phase.setThrowable(t);
                            }
                            if (phase.throwable != null) {
                                param.setThrowable(phase.throwable);
                            } else {
                                param.setResult(phase.result);
                            }
                        }
                    });
            registerCleanup(name, "addXposedHook",
                de.robv.android.xposed.XC_MethodHook.Unhook.class, unhook);
            return () -> unhook.unhook();
        }
    }
}
