package com.quanta.sleeptimer;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

public class QuantaSleepTimer {
    private static final String TAG = "QuantaSleepTimer";
    private static Handler handler;
    private static Runnable timerRunnable;
    private static boolean timerActive = false;

    private static Object getField(Object obj, String name) {
        Class<?> c = obj.getClass();
        while (c != null) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(obj);
            } catch (Exception ignored) {}
            c = c.getSuperclass();
        }
        return null;
    }

    private static Object call(Object obj, String name, Class<?>[] types, Object[] args) {
        try {
            Method m = obj.getClass().getMethod(name, types);
            m.setAccessible(true);
            return m.invoke(obj, args);
        } catch (Exception e) {
            return null;
        }
    }

    private static int getDrawableId(String name) {
        try {
            Class<?> rDrawable = Class.forName("org.telegram.messenger.R$drawable");
            Field f = rDrawable.getField(name);
            return f.getInt(null);
        } catch (Exception e) {
            return 0;
        }
    }

    public static void onItemOptionsShowing(Object alert, Object options) {
        try {
            if (alert == null || options == null) return;

            int iconId = getDrawableId("menu_premium_clock");
            final Object alertRef = alert;
            Runnable action = new Runnable() {
                @Override
                public void run() {
                    onMenuItemClick(alertRef);
                }
            };

            if (iconId > 0) {
                call(options, "add", new Class[]{int.class, CharSequence.class, Runnable.class},
                        new Object[]{iconId, com.quanta.core.QuantaStrings.get("sleep_timer", "Music Sleep Timer"), action});
            } else {
                call(options, "add", new Class[]{CharSequence.class, Runnable.class},
                        new Object[]{com.quanta.core.QuantaStrings.get("sleep_timer", "Music Sleep Timer"), action});
            }
        } catch (Exception e) {
            Log.w(TAG, "onItemOptionsShowing failed", e);
        }
    }

    private static void onMenuItemClick(Object alert) {
        try {
            Context context = null;
            try {
                Object ctx = call(alert, "getContext", new Class[0], new Object[0]);
                if (ctx instanceof Context) context = (Context) ctx;
            } catch (Exception ignored) {}
            if (context == null) return;

            final Object alertRef = alert;

            Class<?> builderClass = Class.forName("org.telegram.ui.ActionBar.AlertDialog$Builder");
            Object builder = null;
            try {
                Class<?> resourcesProviderClass = Class.forName("org.telegram.ui.ActionBar.Theme$ResourcesProvider");
                Object resourcesProvider = getField(alert, "resourcesProvider");
                if (resourcesProvider != null && resourcesProviderClass.isInstance(resourcesProvider)) {
                    builder = builderClass.getConstructor(Context.class, resourcesProviderClass).newInstance(context, resourcesProvider);
                } else {
                    builder = builderClass.getConstructor(Context.class).newInstance(context);
                }
            } catch (Exception e) {
                builder = builderClass.getConstructor(Context.class).newInstance(context);
            }

            Method setTitle = builderClass.getMethod("setTitle", CharSequence.class);
            setTitle.invoke(builder, com.quanta.core.QuantaStrings.get("sleep_timer", "Music Sleep Timer"));

            String[] presets = {com.quanta.core.QuantaStrings.get("sleep_timer_disable", "Disable"), com.quanta.core.QuantaStrings.get("sleep_timer_1min", "1 minute"), com.quanta.core.QuantaStrings.get("sleep_timer_5min", "5 minutes"), com.quanta.core.QuantaStrings.get("sleep_timer_10min", "10 minutes"), com.quanta.core.QuantaStrings.get("sleep_timer_20min", "20 minutes"), com.quanta.core.QuantaStrings.get("sleep_timer_40min", "40 minutes"), com.quanta.core.QuantaStrings.get("sleep_timer_1hour", "1 hour"), com.quanta.core.QuantaStrings.get("sleep_timer_custom", "Custom")};
            final int[] presetSeconds = {0, 60, 300, 600, 1200, 2400, 3600, -1};

            Class<?> onClickListenerClass = Class.forName("android.content.DialogInterface$OnClickListener");
            Object itemListener = java.lang.reflect.Proxy.newProxyInstance(
                onClickListenerClass.getClassLoader(),
                new Class[]{onClickListenerClass},
                new java.lang.reflect.InvocationHandler() {
                    @Override
                    public Object invoke(Object proxy, Method method, Object[] args) {
                        try {
                            int which = (int) args[1];
                            if (which >= 0 && which < presetSeconds.length) {
                                int seconds = presetSeconds[which];
                                if (seconds == -1) {
                                    showCustomTimePicker(alertRef);
                                } else {
                                    setSleepTimer(alertRef, seconds);
                                }
                            }
                        } catch (Exception ignored) {}
                        return null;
                    }
                });

            Method setItems = builderClass.getMethod("setItems", CharSequence[].class, onClickListenerClass);
            setItems.invoke(builder, presets, itemListener);

            Class<?> onButtonClickListenerClass = Class.forName("org.telegram.ui.ActionBar.AlertDialog$OnButtonClickListener");
            Method setNegativeButton = builderClass.getMethod("setNegativeButton", CharSequence.class, onButtonClickListenerClass);
            setNegativeButton.invoke(builder, com.quanta.core.QuantaStrings.get("cancel", "Cancel"), null);

            Method create = builderClass.getMethod("create");
            Object dialog = create.invoke(builder);
            Method show = dialog.getClass().getMethod("show");
            show.invoke(dialog);
        } catch (Exception e) {
            Log.w(TAG, "onMenuItemClick failed", e);
        }
    }

    private static void showCustomTimePicker(Object alert) {
        try {
            Context context = (Context) call(alert, "getContext", new Class[0], new Object[0]);
            if (context == null) return;

            final Object alertRef = alert;
            Class<?> alertsCreatorClass = Class.forName("org.telegram.ui.Components.AlertsCreator");
            Class<?> callbackClass = Class.forName("org.telegram.messenger.Utilities$Callback");

            Object callback = java.lang.reflect.Proxy.newProxyInstance(
                callbackClass.getClassLoader(),
                new Class[]{callbackClass},
                new java.lang.reflect.InvocationHandler() {
                    @Override
                    public Object invoke(Object proxy, Method method, Object[] args) {
                        try {
                            int minutes = (int) args[0];
                            setSleepTimer(alertRef, minutes * 60);
                        } catch (Exception ignored) {}
                        return null;
                    }
                });

            Method createTimePicker = null;
            for (Method m : alertsCreatorClass.getDeclaredMethods()) {
                if (m.getName().equals("createTimePickerDialog")) {
                    createTimePicker = m;
                    break;
                }
            }
            if (createTimePicker != null) {
                createTimePicker.setAccessible(true);
                createTimePicker.invoke(null, context, com.quanta.core.QuantaStrings.get("sleep_timer", "Music Sleep Timer"), 0, 0, 12 * 60, callback);
            }
        } catch (Exception e) {
            Log.w(TAG, "showCustomTimePicker failed", e);
        }
    }

    private static void setSleepTimer(Object alert, int seconds) {
        try {
            if (handler == null) {
                handler = new Handler(Looper.getMainLooper());
            }
            if (timerRunnable != null) {
                handler.removeCallbacks(timerRunnable);
                timerRunnable = null;
            }

            if (seconds > 0) {
                timerRunnable = new Runnable() {
                    @Override
                    public void run() {
                        try {
                            Class<?> mediaControllerClass = Class.forName("org.telegram.messenger.MediaController");
                            Method getInstance = mediaControllerClass.getMethod("getInstance");
                            Object controller = getInstance.invoke(null);
                            Method isPaused = mediaControllerClass.getMethod("isMessagePaused");
                            boolean paused = (boolean) isPaused.invoke(controller);
                            if (!paused) {
                                Method getPlaying = mediaControllerClass.getMethod("getPlayingMessageObject");
                                Object messageObject = getPlaying.invoke(controller);
                                Method pauseMessage = mediaControllerClass.getMethod("pauseMessage", Class.forName("org.telegram.messenger.MessageObject"));
                                pauseMessage.invoke(controller, messageObject);
                            }
                        } catch (Exception e) {
                            Log.w(TAG, "timer pause failed", e);
                        }
                        timerActive = false;
                    }
                };
                handler.postDelayed(timerRunnable, seconds * 1000L);
                timerActive = true;
                String timeStr = formatDuration(seconds);
                showBulletin(alert, com.quanta.core.QuantaStrings.get("sleep_timer_set_to", "Sleep timer is set to ") + timeStr);
            } else {
                if (timerActive) {
                    showBulletin(alert, com.quanta.core.QuantaStrings.get("sleep_timer_disabled", "Sleep timer disabled"));
                }
                timerActive = false;
            }
        } catch (Exception e) {
            Log.w(TAG, "setSleepTimer failed", e);
        }
    }

    private static String formatDuration(int seconds) {
        try {
            Class<?> localeControllerClass = Class.forName("org.telegram.messenger.LocaleController");
            Method formatPlural = localeControllerClass.getMethod("formatPluralString", String.class, int.class);
            if (seconds < 3600) {
                int minutes = seconds / 60;
                return (String) formatPlural.invoke(null, "Minutes", minutes);
            } else {
                int hours = seconds / 3600;
                return (String) formatPlural.invoke(null, "Hours", hours);
            }
        } catch (Exception e) {
            if (seconds < 3600) {
                return (seconds / 60) + " minutes";
            } else {
                return (seconds / 3600) + " hours";
            }
        }
    }

    private static void showBulletin(Object alert, String message) {
        try {
            Object containerView = getField(alert, "containerView");
            Object resourcesProvider = getField(alert, "resourcesProvider");
            if (containerView == null) return;

            Class<?> bulletinFactoryClass = Class.forName("org.telegram.ui.Components.BulletinFactory");
            Method ofMethod = null;
            for (Method m : bulletinFactoryClass.getDeclaredMethods()) {
                if (m.getName().equals("of")) {
                    ofMethod = m;
                    break;
                }
            }
            if (ofMethod == null) return;
            ofMethod.setAccessible(true);
            Object factory = ofMethod.invoke(null, containerView, resourcesProvider);
            if (factory == null) return;

            Class<?> rRawClass = Class.forName("org.telegram.messenger.R$raw");
            int doneIcon = rRawClass.getField("done").getInt(null);

            Method createSimple = null;
            for (Method m : factory.getClass().getMethods()) {
                if (m.getName().equals("createSimpleBulletin") && m.getParameterCount() == 2) {
                    createSimple = m;
                    break;
                }
            }
            if (createSimple == null) return;
            Object bulletin = createSimple.invoke(factory, doneIcon, message);
            if (bulletin != null) {
                Method showMethod = bulletin.getClass().getMethod("show");
                showMethod.invoke(bulletin);
            }
        } catch (Exception e) {
            Log.w(TAG, "showBulletin failed", e);
        }
    }

    public static boolean isTimerActive() {
        return timerActive;
    }

    public static void cancelTimer() {
        try {
            if (handler != null && timerRunnable != null) {
                handler.removeCallbacks(timerRunnable);
                timerRunnable = null;
            }
            timerActive = false;
        } catch (Exception e) {
            Log.w(TAG, "cancelTimer failed", e);
        }
    }
}
