package com.quanta.forward;

import android.util.Log;
import android.view.View;

public class QuantaForwardButton {
    private static final String TAG = "QuantaFwdBtn";

    public static void init(ClassLoader loader) {
    }

    public static void doNoQuoteForward(Object chatActivity) {
        Log.e(TAG, "doNoQuoteForward");
        try {
            forward(chatActivity, true, false);
        } catch (Exception e) {
            Log.e(TAG, "doNoQuoteForward failed", e);
        }
    }

    public static void doHideCaptionForward(Object chatActivity) {
        Log.e(TAG, "doHideCaptionForward");
        try {
            java.lang.reflect.Field mppField = findField(chatActivity.getClass(), "messagePreviewParams");
            if (mppField != null) {
                mppField.setAccessible(true);
                Object mpp = mppField.get(chatActivity);
                Log.e(TAG, "messagePreviewParams: " + mpp);
                if (mpp != null) {
                    java.lang.reflect.Field hcField = findField(mpp.getClass(), "hideCaption");
                    if (hcField != null) {
                        hcField.setAccessible(true);
                        hcField.setBoolean(mpp, true);
                        Log.e(TAG, "hideCaption set to true");
                    }
                }
            }
            java.lang.reflect.Method openM = findMethod(chatActivity.getClass(), "openForward", boolean.class);
            if (openM != null) {
                openM.setAccessible(true);
                openM.invoke(chatActivity, false);
                Log.e(TAG, "openForward called");
            }
        } catch (Exception e) {
            Log.e(TAG, "doHideCaptionForward failed", e);
        }
    }

    public static boolean doClassicForward(Object chatActivity) {
        Log.e(TAG, "doClassicForward");
        try {
            if (chatActivity == null) {
                return false;
            }
            return forward(chatActivity, false, true);
        } catch (Exception e) {
            Log.e(TAG, "doClassicForward failed", e);
            return false;
        }
    }

    public static boolean doClassicNoQuoteForward(Object chatActivity) {
        Log.e(TAG, "doClassicNoQuoteForward");
        try {
            if (chatActivity == null) {
                return false;
            }
            return forward(chatActivity, true, true);
        } catch (Exception e) {
            Log.e(TAG, "doClassicNoQuoteForward failed", e);
            return false;
        }
    }

    public static boolean doStockForward(Object chatActivity) {
        Log.e(TAG, "doStockForward");
        try {
            if (chatActivity == null) {
                return false;
            }
            return forward(chatActivity, false, false);
        } catch (Exception e) {
            Log.e(TAG, "doStockForward failed", e);
            return false;
        }
    }

    private static boolean forward(Object chatActivity, boolean noQuote, boolean openArg) throws Exception {
        chatActivity.getClass().getMethod("setForwardParams", boolean.class).invoke(chatActivity, noQuote);
        Log.e(TAG, "setForwardParams(" + noQuote + ") ok");
        java.lang.reflect.Method openM = findMethod(chatActivity.getClass(), "openForward", boolean.class);
        if (openM != null) {
            openM.setAccessible(true);
            openM.invoke(chatActivity, openArg);
            Log.e(TAG, "openForward(" + openArg + ") ok");
            return true;
        }
        Log.e(TAG, "openForward not found!");
        return false;
    }

    public static void onClick(View view, Object chatActivity, View.OnClickListener original, String mode, String behaviour) {
        Log.e(TAG, "onClick mode=" + mode + " behaviour=" + behaviour);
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
                    Log.e(TAG, "hide caption not implemented");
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
            Log.e(TAG, "click failed", e);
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

    private static java.lang.reflect.Field findField(Class<?> cls, String name) {
        while (cls != null) {
            try {
                return cls.getDeclaredField(name);
            } catch (NoSuchFieldException e) {
                cls = cls.getSuperclass();
            }
        }
        return null;
    }
}
