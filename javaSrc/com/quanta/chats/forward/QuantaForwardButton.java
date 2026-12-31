package com.quanta.chats.forward;

import com.quanta.core.QuantaLog;

import android.view.View;

public class QuantaForwardButton {
    private static final String TAG = "QuantaFwdBtn";
    private static volatile Class<?> cachedClass;
    private static volatile java.lang.reflect.Method cachedSetParams;
    private static volatile java.lang.reflect.Method cachedOpenForward;

    public static void doNoQuoteForward(Object chatActivity) {
        QuantaLog.i(TAG, "doNoQuoteForward");
        try {
            forward(chatActivity, true, false);
        } catch (Exception e) {
            QuantaLog.e(TAG, "doNoQuoteForward failed", e);
        }
    }

    public static boolean doClassicForward(Object chatActivity) {
        QuantaLog.i(TAG, "doClassicForward");
        try {
            if (chatActivity == null) {
                return false;
            }
            return forward(chatActivity, false, true);
        } catch (Exception e) {
            QuantaLog.e(TAG, "doClassicForward failed", e);
            return false;
        }
    }

    public static boolean doClassicNoQuoteForward(Object chatActivity) {
        QuantaLog.i(TAG, "doClassicNoQuoteForward");
        try {
            if (chatActivity == null) {
                return false;
            }
            return forward(chatActivity, true, true);
        } catch (Exception e) {
            QuantaLog.e(TAG, "doClassicNoQuoteForward failed", e);
            return false;
        }
    }

    public static boolean doStockForward(Object chatActivity) {
        QuantaLog.i(TAG, "doStockForward");
        try {
            if (chatActivity == null) {
                return false;
            }
            return forward(chatActivity, false, false);
        } catch (Exception e) {
            QuantaLog.e(TAG, "doStockForward failed", e);
            return false;
        }
    }

    private static boolean forward(Object chatActivity, boolean noQuote, boolean openArg) throws Exception {
        Class<?> cls = chatActivity.getClass();
        java.lang.reflect.Method setParams = null;
        java.lang.reflect.Method openM = null;
        if (cachedClass == cls) {
            setParams = cachedSetParams;
            openM = cachedOpenForward;
        }
        if (setParams == null) {
            setParams = cls.getMethod("setForwardParams", boolean.class);
            openM = findMethod(cls, "openForward", boolean.class);
            if (openM != null) {
                openM.setAccessible(true);
            }
            cachedSetParams = setParams;
            cachedOpenForward = openM;
            cachedClass = cls;
        }
        setParams.invoke(chatActivity, noQuote);
        QuantaLog.i(TAG, "setForwardParams(" + noQuote + ") ok");
        if (openM != null) {
            openM.invoke(chatActivity, openArg);
            QuantaLog.i(TAG, "openForward(" + openArg + ") ok");
            return true;
        }
        QuantaLog.e(TAG, "openForward not found!");
        return false;
    }

    public static void onClick(View view, Object chatActivity, View.OnClickListener original, String mode, String behaviour) {
        QuantaLog.i(TAG, "onClick mode=" + mode + " behaviour=" + behaviour);
        try {
            if (chatActivity != null) {
                if ("no_quote".equals(mode)) {
                    if ("classic".equals(behaviour)) {
                        if (doClassicNoQuoteForward(chatActivity)) {
                            return;
                        }
                        doNoQuoteForward(chatActivity);
                        return;
                    }
                    doNoQuoteForward(chatActivity);
                    return;
                } else if ("hide_caption".equals(mode)) {
                    QuantaLog.i(TAG, "hide caption not implemented");
                } else if ("classic".equals(behaviour)) {
                    if (doClassicForward(chatActivity)) {
                        return;
                    }
                }
            }
            if (original != null) {
                original.onClick(view);
            } else if (chatActivity != null) {
                doStockForward(chatActivity);
            }
        } catch (Exception e) {
            QuantaLog.e(TAG, "click failed", e);
            if (original != null) {
                original.onClick(view);
            } else if (chatActivity != null) {
                doStockForward(chatActivity);
            }
        }
    }

    private static java.lang.reflect.Method findMethod(Class<?> cls, String name, Class<?>... params) {
        while (cls != null) {
            try {
                return cls.getDeclaredMethod(name, params);
            } catch (NoSuchMethodException e) {
                cls = cls.getSuperclass();
            }
        }
        return null;
    }

}
