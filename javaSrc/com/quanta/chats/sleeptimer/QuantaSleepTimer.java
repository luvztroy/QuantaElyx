package com.quanta.chats.sleeptimer;

import com.quanta.core.QuantaClient;
import com.quanta.core.QuantaDexLoader;
import com.quanta.core.QuantaLog;
import com.quanta.core.QuantaStrings;
import com.quanta.others.QuantaPresets;



import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

public class QuantaSleepTimer {
    private static final String TAG = "QuantaSleepTimer";
    private static final String PREFS_NAME = "quanta_sleep_timer";
    private static final String KEY_GENERATION = "timer_generation";
    private static Handler handler;
    private static Runnable timerRunnable;
    private static boolean timerActive = false;

    private static Context appContext() {
        try {
            Class<?> loader = Class.forName("org.telegram.messenger.ApplicationLoader");
            Object ctx = loader.getField("applicationContext").get(null);
            if (ctx instanceof Context) {
                return (Context) ctx;
            }
        } catch (Exception ignored) {
            com.quanta.core.QuantaLog.e("QuantaSleepTimer", "appContext: caught Exception", ignored);
        }
        return null;
    }

    private static int readGeneration() {
        try {
            Context ctx = appContext();
            if (ctx == null) {
                return 0;
            }
            return ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getInt(KEY_GENERATION, 0);
        } catch (Exception ignored) {
            com.quanta.core.QuantaLog.e("QuantaSleepTimer", "readGeneration: caught Exception", ignored);
            return 0;
        }
    }

    private static int bumpGeneration() {
        int next = readGeneration() + 1;
        try {
            Context ctx = appContext();
            if (ctx != null) {
                ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putInt(KEY_GENERATION, next).apply();
            }
        } catch (Exception ignored) {
            com.quanta.core.QuantaLog.e("QuantaSleepTimer", "bumpGeneration: caught Exception", ignored);
        }
        return next;
    }

    private static Object getField(Object obj, String name) {
        Class<?> c = obj.getClass();
        while (c != null) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(obj);
            } catch (Exception ignored) {
                com.quanta.core.QuantaLog.e("QuantaSleepTimer", "getField: caught Exception", ignored);}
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
            com.quanta.core.QuantaLog.e("QuantaSleepTimer", "call: caught Exception", e);
            return null;
        }
    }

    private static int getDrawableId(String name) {
        try {
            Class<?> rDrawable = Class.forName("org.telegram.messenger.R$drawable");
            Field f = rDrawable.getField(name);
            return f.getInt(null);
        } catch (Exception e) {
            com.quanta.core.QuantaLog.e("QuantaSleepTimer", "getDrawableId: caught Exception", e);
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
                        new Object[]{iconId, com.quanta.core.QuantaStrings.getString(com.quanta.core.QuantaStrings.SLEEP_TIMER, "Music Sleep Timer"), action});
            } else {
                call(options, "add", new Class[]{CharSequence.class, Runnable.class},
                        new Object[]{com.quanta.core.QuantaStrings.getString(com.quanta.core.QuantaStrings.SLEEP_TIMER, "Music Sleep Timer"), action});
            }
        } catch (Exception e) {
            QuantaLog.w(TAG, "onItemOptionsShowing failed", e);
        }
    }

    private static void onMenuItemClick(Object alert) {
        try {
            Context context = null;
            try {
                Object ctx = call(alert, "getContext", new Class[0], new Object[0]);
                if (ctx instanceof Context) context = (Context) ctx;
            } catch (Exception ignored) {
                com.quanta.core.QuantaLog.e("QuantaSleepTimer", "onMenuItemClick: caught Exception", ignored);}
            if (context == null) return;

            final Object alertRef = alert;
            String[] glassPresets = {com.quanta.core.QuantaStrings.getString(com.quanta.core.QuantaStrings.SLEEP_TIMER_DISABLE, "Disable"), com.quanta.core.QuantaStrings.getString(com.quanta.core.QuantaStrings.SLEEP_TIMER_1MIN, "1 minute"), com.quanta.core.QuantaStrings.getString(com.quanta.core.QuantaStrings.SLEEP_TIMER_5MIN, "5 minutes"), com.quanta.core.QuantaStrings.getString(com.quanta.core.QuantaStrings.SLEEP_TIMER_10MIN, "10 minutes"), com.quanta.core.QuantaStrings.getString(com.quanta.core.QuantaStrings.SLEEP_TIMER_20MIN, "20 minutes"), com.quanta.core.QuantaStrings.getString(com.quanta.core.QuantaStrings.SLEEP_TIMER_40MIN, "40 minutes"), com.quanta.core.QuantaStrings.getString(com.quanta.core.QuantaStrings.SLEEP_TIMER_1HOUR, "1 hour"), com.quanta.core.QuantaStrings.getString(com.quanta.core.QuantaStrings.SLEEP_TIMER_CUSTOM, "Custom")};
            final int[] glassSeconds = {0, 60, 300, 600, 1200, 2400, 3600, -1};
            try {
                Class<?> cls = com.quanta.core.QuantaDexLoader.loadClass(
                    "settings.dex", "com.quanta.others.QuantaPresets",
                    context.getClass().getClassLoader());
                Object shown = cls.getMethod("showGlassSelector",
                    Context.class, android.view.View.class, String.class,
                    CharSequence[].class, int.class, boolean.class,
                    String.class, java.util.function.IntConsumer.class,
                    Runnable.class).invoke(null, context, null,
                    com.quanta.core.QuantaStrings.getString(
                        com.quanta.core.QuantaStrings.SLEEP_TIMER,
                        "Music Sleep Timer"),
                    glassPresets, -1, false, "sleep-timer",
                    new java.util.function.IntConsumer() {
                        @Override public void accept(int which) {
                            int seconds = glassSeconds[which];
                            com.quanta.core.QuantaLog.i(TAG,
                                "[sleep] glass picked index=" + which
                                    + " seconds=" + seconds);
                            if (seconds == -1) {
                                showCustomTimePicker(alertRef);
                            } else {
                                setSleepTimer(alertRef, seconds);
                            }
                        }
                    }, new Runnable() {
                        @Override public void run() {
                            com.quanta.core.QuantaLog.i(TAG,
                                "[sleep] glass selector cancelled");
                        }
                    });
                if (Boolean.TRUE.equals(shown)) {
                    com.quanta.core.QuantaLog.i(TAG,
                        "[sleep] glass selector shown");
                    return;
                }
            } catch (Throwable t) {
                com.quanta.core.QuantaLog.e(TAG,
                    "[sleep] glass selector failed, alert fallback", t);
            }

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
                com.quanta.core.QuantaLog.e("QuantaSleepTimer", "onMenuItemClick: caught Exception", e);
                builder = builderClass.getConstructor(Context.class).newInstance(context);
            }

            Method setTitle = builderClass.getMethod("setTitle", CharSequence.class);
            setTitle.invoke(builder, com.quanta.core.QuantaStrings.getString(com.quanta.core.QuantaStrings.SLEEP_TIMER, "Music Sleep Timer"));

            String[] presets = {com.quanta.core.QuantaStrings.getString(com.quanta.core.QuantaStrings.SLEEP_TIMER_DISABLE, "Disable"), com.quanta.core.QuantaStrings.getString(com.quanta.core.QuantaStrings.SLEEP_TIMER_1MIN, "1 minute"), com.quanta.core.QuantaStrings.getString(com.quanta.core.QuantaStrings.SLEEP_TIMER_5MIN, "5 minutes"), com.quanta.core.QuantaStrings.getString(com.quanta.core.QuantaStrings.SLEEP_TIMER_10MIN, "10 minutes"), com.quanta.core.QuantaStrings.getString(com.quanta.core.QuantaStrings.SLEEP_TIMER_20MIN, "20 minutes"), com.quanta.core.QuantaStrings.getString(com.quanta.core.QuantaStrings.SLEEP_TIMER_40MIN, "40 minutes"), com.quanta.core.QuantaStrings.getString(com.quanta.core.QuantaStrings.SLEEP_TIMER_1HOUR, "1 hour"), com.quanta.core.QuantaStrings.getString(com.quanta.core.QuantaStrings.SLEEP_TIMER_CUSTOM, "Custom")};
            final int[] presetSeconds = {0, 60, 300, 600, 1200, 2400, 3600, -1};

            Class<?> onClickListenerClass = Class.forName("android.content.DialogInterface$OnClickListener");
            Object itemListener = java.lang.reflect.Proxy.newProxyInstance(
                onClickListenerClass.getClassLoader(),
                new Class[]{onClickListenerClass},
                new java.lang.reflect.InvocationHandler() {
                    @Override
                    public Object invoke(Object proxy, Method method, Object[] args) {
                        Object objectResult = com.quanta.core.QuantaClient.proxyObjectMethod(proxy, method, args);
                        if (objectResult != com.quanta.core.QuantaClient.proxyUnhandled) return objectResult;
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
                        } catch (Exception ignored) {
                            com.quanta.core.QuantaLog.e("QuantaSleepTimer", "invoke: caught Exception", ignored);}
                        return com.quanta.core.QuantaClient.proxyDefault(method);
                    }
                });

            Method setItems = builderClass.getMethod("setItems", CharSequence[].class, onClickListenerClass);
            setItems.invoke(builder, presets, itemListener);

            Class<?> onButtonClickListenerClass = Class.forName("org.telegram.ui.ActionBar.AlertDialog$OnButtonClickListener");
            Method setNegativeButton = builderClass.getMethod("setNegativeButton", CharSequence.class, onButtonClickListenerClass);
            setNegativeButton.invoke(builder, com.quanta.core.QuantaStrings.getString(com.quanta.core.QuantaStrings.CANCEL, "Cancel"), null);

            Method create = builderClass.getMethod("create");
            Object dialog = create.invoke(builder);
            Method show = dialog.getClass().getMethod("show");
            show.invoke(dialog);
        } catch (Exception e) {
            QuantaLog.w(TAG, "onMenuItemClick failed", e);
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
                        Object objectResult = com.quanta.core.QuantaClient.proxyObjectMethod(proxy, method, args);
                        if (objectResult != com.quanta.core.QuantaClient.proxyUnhandled) return objectResult;
                        try {
                            int minutes = (int) args[0];
                            setSleepTimer(alertRef, minutes * 60);
                        } catch (Exception ignored) {
                            com.quanta.core.QuantaLog.e("QuantaSleepTimer", "invoke: caught Exception", ignored);}
                        return com.quanta.core.QuantaClient.proxyDefault(method);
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
                createTimePicker.invoke(null, context, com.quanta.core.QuantaStrings.getString(com.quanta.core.QuantaStrings.SLEEP_TIMER, "Music Sleep Timer"), 0, 0, 12 * 60, callback);
            }
        } catch (Exception e) {
            QuantaLog.w(TAG, "showCustomTimePicker failed", e);
        }
    }

    private static void setSleepTimer(Object alert, int seconds) {
        try {
            if (handler == null) {
                handler = new Handler(Looper.getMainLooper());
            }
            boolean wasActive = timerActive;
            cancelTimer();
            if (seconds > 0) {
                final int generation = readGeneration();
                timerRunnable = new Runnable() {
                    @Override
                    public void run() {
                        timerRunnable = null;
                        timerActive = false;
                        if (readGeneration() != generation) {
                            return;
                        }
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
                            QuantaLog.w(TAG, "timer pause failed", e);
                        }
                    }
                };
                QuantaClient.postDelayed(handler, timerRunnable, seconds * 1000L);
                timerActive = true;
                String timeStr = formatDuration(seconds);
                showBulletin(alert, com.quanta.core.QuantaStrings.getString(com.quanta.core.QuantaStrings.SLEEP_TIMER_SET_TO, "Sleep timer is set to ") + timeStr);
            } else {
                if (wasActive) {
                    showBulletin(alert, com.quanta.core.QuantaStrings.getString(com.quanta.core.QuantaStrings.SLEEP_TIMER_DISABLED, "Sleep timer disabled"));
                }
            }
        } catch (Exception e) {
            QuantaLog.w(TAG, "setSleepTimer failed", e);
        }
    }

    private static String formatDuration(int seconds) {
        try {
            Class<?> localeControllerClass = Class.forName("org.telegram.messenger.LocaleController");
            Method formatPlural = localeControllerClass.getMethod("formatPluralString", String.class, int.class, Object[].class);
            if (seconds < 3600) {
                int minutes = seconds / 60;
                return (String) formatPlural.invoke(null, "Minutes", minutes, new Object[]{minutes});
            } else {
                int hours = seconds / 3600;
                return (String) formatPlural.invoke(null, "Hours", hours, new Object[]{hours});
            }
        } catch (Exception e) {
            com.quanta.core.QuantaLog.e("QuantaSleepTimer", "formatDuration: caught Exception", e);
            if (seconds < 3600) {
                return QuantaStrings.getString(QuantaStrings.DURATION_MINUTES, "{count} minutes").replace("{count}", String.valueOf(seconds / 60));
            } else {
                return QuantaStrings.getString(QuantaStrings.DURATION_HOURS, "{count} hours").replace("{count}", String.valueOf(seconds / 3600));
            }
        }
    }

    private static void showBulletin(Object alert, String message) {
        try {
            Object containerView = getField(alert, "containerView");
            Object resourcesProvider = getField(alert, "resourcesProvider");
            if (containerView == null) return;

            Class<?> bulletinFactoryClass = Class.forName("org.telegram.ui.Components.BulletinFactory");
            Method ofMethod = bulletinFactoryClass.getMethod("of",
                    Class.forName("android.widget.FrameLayout"),
                    Class.forName("org.telegram.ui.ActionBar.Theme$ResourcesProvider"));
            Object factory = ofMethod.invoke(null, containerView, resourcesProvider);
            if (factory == null) return;

            Class<?> rRawClass = Class.forName("org.telegram.messenger.R$raw");
            int doneIcon = rRawClass.getField("done").getInt(null);

            Method createSimple = factory.getClass().getMethod("createSimpleBulletin", int.class, CharSequence.class);
            Object bulletin = createSimple.invoke(factory, doneIcon, message);
            if (bulletin != null) {
                Method showMethod = bulletin.getClass().getMethod("show");
                showMethod.invoke(bulletin);
            }
        } catch (Exception e) {
            QuantaLog.w(TAG, "showBulletin failed", e);
        }
    }

    public static void cancelTimer() {
        try {
            if (handler != null && timerRunnable != null) {
                QuantaClient.removeCallbacks(handler, timerRunnable);
                timerRunnable = null;
            }
            timerActive = false;
            bumpGeneration();
        } catch (Exception e) {
            QuantaLog.w(TAG, "cancelTimer failed", e);
        }
    }
}
