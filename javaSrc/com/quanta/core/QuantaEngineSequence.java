package com.quanta.core;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

public class QuantaEngineSequence {

    private static final Object applyLock = new Object();
    private static boolean applyRunning = false;
    private static boolean applyPending = false;
    private static int applyOwner = 0;
    private static int applyGeneration = 0;
    private static long lastSettingsReloadAt = 0L;
    private static boolean settingsReloadPending = false;
    private static int settingsReloadOwner = 0;
    private static int settingsReloadGeneration = 0;
    private static int sequenceGeneration = 0;
    private static long lastConfigApplyGeneration = -1L;

    private static boolean current(int gen, int clientGen) {
        return !QuantaClient.closed && QuantaClient.lifecycleCurrent(clientGen)
            && QuantaClient.pluginInt("engineGen", -1) == gen
            && !QuantaClient.pluginBool("closed");
    }

    public static void init(String json) {
        QuantaClient.init(json);
    }

    public static void reset() {
        synchronized (applyLock) {
            sequenceGeneration++;
            applyGeneration++;
            applyOwner = 0;
            applyRunning = false;
            applyPending = false;
            settingsReloadGeneration++;
            settingsReloadOwner = 0;
            settingsReloadPending = false;
        }
        lastSettingsReloadAt = 0L;
        lastConfigApplyGeneration = -1L;
        QuantaClient.i("[PluginEngine] sequence reset gen=" + sequenceGeneration);
    }

    private static long ms(long start) {
        return (System.nanoTime() - start) / 1000000L;
    }

    private static boolean storeBool(String key) {
        Object value = QuantaClient.storeGet(key);
        return value instanceof Boolean ? (Boolean) value
            : value instanceof Number && ((Number) value).doubleValue() != 0;
    }

    public static long setup(String buildChannel,
            String iconJson) {
        QuantaClient.i("[PluginEngine] setting up");
        long phaseStart = System.nanoTime();
        QuantaClient.pluginCall("engineStart");
        QuantaClient.i("[startup] engineStart " + ms(phaseStart) + "ms");
        final int gen = QuantaClient.pluginInt("engineGen", 0);
        final int clientGen = QuantaClient.lifecycleGeneration();
        phaseStart = System.nanoTime();
        QuantaClient.pluginCall("registerInstallHook");
        QuantaClient.pluginCall("registerClientApis");
        QuantaClient.i("[startup] installHooks " + ms(phaseStart) + "ms");
        try {
            if (!QuantaServerConfig.Branch.startupGate(buildChannel, iconJson)) {
                QuantaClient.i("[PluginEngine] setup blocked by branch channel");
                return -1L;
            }
        } catch (Throwable t) {
            QuantaClient.e("[branch] startup gate failed: " + t);
        }
        phaseStart = System.nanoTime();
        try {
            QuantaClient.pluginCall("installPermissionGate");
        } catch (Throwable t) {
            QuantaClient.e("[PluginEngine] permission gate failed: " + t);
        }
        QuantaClient.i("[startup] permissionGate " + ms(phaseStart) + "ms");
        long token = -1L;
        try {
            QuantaClient.pluginCall("bindConfigChanged");
            try {
                QuantaServerConfig.start();
            } catch (Throwable t) {
                QuantaClient.e("[PluginEngine] server start failed: " + t);
            }
            token = QuantaDexLoader.onDexReady("hooks", String.valueOf(gen), 0L);
            startDexBootstrap(gen, clientGen);
        } catch (Throwable t) {
            QuantaClient.e("[PluginEngine] background warmup threads failed: " + t);
            try {
                startDexBootstrap(gen, clientGen);
            } catch (Throwable ex) {
                QuantaClient.e("[PluginEngine] dex bootstrap start failed: " + ex);
            }
        }
        QuantaClient.i("[PluginEngine] setup complete");
        return token;
    }

    private static void startDexBootstrap(final int gen, final int clientGen) {
        Thread thread = QuantaClient.newThread(new Runnable() {
            public void run() {
                if (!current(gen, clientGen)) {
                    QuantaClient.i("[PluginEngine] dex bootstrap stale skipped");
                    return;
                }
                QuantaClient.pluginCall("dexBootstrap");
            }
        });
        thread.setDaemon(true);
        thread.start();
    }

    public static void configChanged() {
        final int gen = QuantaClient.pluginInt("engineGen", -1);
        final int clientGen = QuantaClient.lifecycleGeneration();
        if (!current(gen, clientGen)) {
            QuantaClient.i("[PluginEngine] configChanged stale skipped");
            return;
        }
        try {
            long generation = com.quanta.core.QuantaConfig.generation();
            if (current(gen, clientGen) && QuantaDexLoader.isReady(QuantaClient.dex)
                    && generation != lastConfigApplyGeneration) {
                QuantaClient.pluginCall("applyHooks");
                lastConfigApplyGeneration = generation;
            } else if (current(gen, clientGen)
                    && generation == lastConfigApplyGeneration) {
                QuantaClient.i("[PluginEngine] configChanged applyHooks duplicate skipped gen="
                    + generation);
            }
        } catch (Throwable ignored) {
        }
        try {
            if (current(gen, clientGen) && QuantaServerConfig.firstFetchChanged()) {
                reloadPluginSettings("firstFetch");
            }
        } catch (Throwable ignored) {
        }
        try {
            if (current(gen, clientGen)
                    && QuantaServerConfig.pendingTargetedUpdate() != null) {
                QuantaClient.runUi(new Runnable() {
                    public void run() {
                        if (current(gen, clientGen)) {
                            QuantaUpdater.maybeShowTargetedUpdate();
                        }
                    }
                });
            }
        } catch (Throwable ignored) {
        }
        try {
            if (current(gen, clientGen) && QuantaServerConfig.badBuildsChanged()
                    && QuantaServerConfig.isBuildBad(
                        Integer.parseInt(QuantaClient.build))) {
                QuantaClient.python("nativeUpdateRegister");
                QuantaUpdater.checkUpdates(true, false);
            }
        } catch (Throwable ignored) {
        }
        try {
            if (current(gen, clientGen)) QuantaClient.python("nativeMaybeAnnouncement");
        } catch (Throwable ignored) {
        }
        try {
            if (current(gen, clientGen)) QuantaUpdateFlow.refresh();
        } catch (Throwable ignored) {
        }
    }

    public static void reloadPluginSettings(final String reason) {
        final int gen = QuantaClient.pluginInt("engineGen", -1);
        final int clientGen = QuantaClient.lifecycleGeneration();
        if (!current(gen, clientGen)) {
            QuantaClient.i("[startup] settings reload stale skipped reason=" + reason);
            return;
        }
        long now = System.currentTimeMillis();
        long wait = 10000L - (now - lastSettingsReloadAt);
        if (wait > 0) {
            final int owner;
            synchronized (applyLock) {
                if (settingsReloadPending) return;
                settingsReloadPending = true;
                owner = ++settingsReloadGeneration;
                settingsReloadOwner = owner;
            }
            QuantaClient.i("[startup] settings reload coalesced (" + reason
                + "), trailing in " + (wait / 1000L) + "s owner=" + owner);
            QuantaClient.postDelayed(new Runnable() {
                public void run() {
                    synchronized (applyLock) {
                        if (settingsReloadOwner != owner) {
                            QuantaClient.i("[startup] settings reload trailing stale skipped owner="
                                + owner);
                            return;
                        }
                        settingsReloadPending = false;
                        settingsReloadOwner = 0;
                    }
                    if (!current(gen, clientGen)) {
                        QuantaClient.i("[startup] settings reload trailing stale skipped");
                        return;
                    }
                    reloadPluginSettings(reason + "+trailing");
                }
            }, wait + 500L);
            return;
        }
        lastSettingsReloadAt = now;
        try {
            Class<?> controller = QuantaClient.cls(
                "com.exteragram.messenger.plugins.PluginsController");
            Object instance = QuantaClient.call(controller, "getInstance",
                new Class<?>[0]);
            if (!current(gen, clientGen)) return;
            QuantaClient.i("[PluginEngine] reloading settings (" + reason + ")");
            QuantaClient.call(instance, "loadPluginSettings",
                new Class<?>[]{String.class}, "quanta");
            if (!current(gen, clientGen)) return;
            Class<?> center = QuantaClient.cls(
                "org.telegram.messenger.NotificationCenter");
            Object global = QuantaClient.call(center, "getGlobalInstance",
                new Class<?>[0]);
            Object name = QuantaClient.field(center, "pluginSettingsRegistered");
            QuantaClient.call(global, "postNotificationName",
                new Class<?>[]{int.class, Object[].class},
                name, new Object[]{"quanta"});
        } catch (Throwable t) {
            throw new RuntimeException(t);
        }
    }

    public static void applyHooks() {
        final int gen = QuantaClient.pluginInt("engineGen", -1);
        final int clientGen = QuantaClient.lifecycleGeneration();
        final int owner;
        synchronized (applyLock) {
            if (!current(gen, clientGen)) {
                QuantaClient.i("[PluginEngine] applyHooks stale skipped");
                return;
            }
            if (applyRunning) {
                applyPending = true;
                QuantaClient.i("[PluginEngine] applyHooks queued owner=" + applyOwner);
                return;
            }
            applyRunning = true;
            applyPending = false;
            owner = ++applyGeneration;
            applyOwner = owner;
        }
        try {
            while (true) {
                if (!current(gen, clientGen)) {
                    QuantaClient.i("[PluginEngine] applyHooks stale stopped owner=" + owner);
                    return;
                }
                QuantaClient.pluginCall("applyHooksOnce");
                synchronized (applyLock) {
                    if (applyOwner != owner) {
                        QuantaClient.i("[PluginEngine] applyHooks stale finish kept owner="
                            + applyOwner);
                        return;
                    }
                    if (!applyPending) {
                        applyRunning = false;
                        applyOwner = 0;
                        break;
                    }
                    applyPending = false;
                }
            }
        } catch (Throwable t) {
            synchronized (applyLock) {
                if (applyOwner == owner) {
                    applyRunning = false;
                    applyPending = false;
                    applyOwner = 0;
                }
            }
            throw new RuntimeException(t);
        } finally {
            synchronized (applyLock) {
                if (applyOwner == owner && applyRunning) {
                    applyRunning = false;
                    applyPending = false;
                    applyOwner = 0;
                }
            }
        }
    }

    public static void applyRest() {
        final int gen = QuantaClient.pluginInt("engineGen", 0);
        final int clientGen = QuantaClient.lifecycleGeneration();
        if (!current(gen, clientGen)) return;
        if (QuantaClient.pluginInt("restHooksGen", -1) == gen) {
            return;
        }
        QuantaClient.pluginCall("setAttr", "restHooksGen", gen);
        Thread thread = QuantaClient.newThread(new Runnable() {
            public void run() {
                if (!current(gen, clientGen)) {
                    QuantaClient.i("[hook_setup] applyRest stale skipped");
                    return;
                }
                long phaseStart = System.nanoTime();
                try {
                    QuantaClient.pluginCall("applyRestNow");
                } catch (Throwable t) {
                    QuantaClient.e("[hook_setup] applyRest failed: " + t);
                    return;
                }
                QuantaClient.i("[startup] applyRest " + ms(phaseStart) + "ms");
            }
        });
        thread.setDaemon(true);
        thread.start();
    }

    public static void deferredHookInstall(final int gen) {
        final int clientGen = QuantaClient.lifecycleGeneration();
        if (!current(gen, clientGen)) {
            QuantaClient.i("[PluginEngine] deferred install stale skipped gen=" + gen);
            return;
        }
        if (QuantaClient.pluginInt("dexHooksGen", -1) == gen) {
            QuantaClient.i("[PluginEngine] dex ready callback duplicate ignored");
            return;
        }
        QuantaClient.pluginCall("setAttr", "dexHooksGen", gen);
        Thread thread = QuantaClient.newThread(new Runnable() {
            public void run() {
                installDeferredHooks(gen, clientGen);
            }
        });
        thread.setDaemon(true);
        thread.start();
    }

    private static void installDeferredHooks(int gen, int clientGen) {
        try {
            if (!current(gen, clientGen)) {
                QuantaClient.i("[PluginEngine] deferred hooks stale skipped");
                return;
            }
            QuantaClient.i("[PluginEngine] dex ready callback fired, installing hooks");
            QuantaEngine.markPhase("dexReady");
            long phaseStart = System.nanoTime();
            try {
                List<String> dexNames = new ArrayList<String>();
                try {
                    String raw = QuantaDexLoader.storedManifestJson();
                    if (raw != null && raw.length() > 0) {
                        JSONObject manifest = new JSONObject(raw);
                        JSONObject dexes = manifest.optJSONObject("dexes");
                        if (dexes != null) {
                            Iterator<String> keys = dexes.keys();
                            while (keys.hasNext()) {
                                dexNames.add(keys.next());
                            }
                        }
                    }
                } catch (Throwable ignored) {
                }
                Collections.sort(dexNames);
                StringBuilder joined = new StringBuilder();
                for (String name : dexNames) {
                    if (joined.length() > 0) {
                        joined.append(", ");
                    }
                    joined.append(name);
                }
                QuantaClient.i("[dexlazy] startup preload skipped, " + dexNames.size()
                    + " dexes load on demand: " + joined.toString());
                long gateStart = System.nanoTime();
                try {
                    boolean grandfathered = storeBool("permGrandfatheredV1");
                    boolean regranted = storeBool("permRegrantV1")
                        || storeBool("perm_disable_access_by_default");
                    if (grandfathered && regranted) {
                        QuantaClient.i("[PluginEngine] grandfather/regrant skipped, one-time flags done");
                    } else {
                        if (!grandfathered) {
                            QuantaClient.pluginCall("maybeGrandfatherPermissions");
                        }
                        if (!regranted) {
                            QuantaClient.pluginCall("maybeRegrantIsolated");
                        }
                    }
                } catch (Throwable t) {
                    QuantaClient.e("[PluginEngine] grandfather failed: " + t);
                }
                if (!current(gen, clientGen)) return;
                QuantaClient.pluginCall("installPermissionGate");
                if (!current(gen, clientGen)) return;
                QuantaClient.python("nativeSyncStore");
                if (!current(gen, clientGen)) return;
                QuantaServerConfig.syncToCoreConfig();
                QuantaClient.i("[startup] gate+settingsSync " + ms(gateStart) + "ms");
            } catch (Throwable t) {
                QuantaClient.e("[PluginEngine] gate+settingsSync failed: " + t);
            } finally {
                QuantaClient.runUi(new Runnable() {
                    public void run() {
                        try {
                            if (!current(gen, clientGen)) return;
                            QuantaClient.pluginCall("updateRestartItem");
                        } catch (Throwable t) {
                            QuantaClient.e("[PluginEngine] restart item update failed: " + t);
                        }
                    }
                });
            }
            if (!current(gen, clientGen)) return;
            if (!current(gen, clientGen)) return;
            phaseStart = System.nanoTime();
            try {
                QuantaClient.pluginCall("applyHooks");
                QuantaClient.i("[PluginEngine] tweak hooks setup done "
                    + ms(phaseStart) + "ms");
                QuantaEngine.featureActivated("tweakHooks");
            } catch (Throwable t) {
                QuantaClient.e("[PluginEngine] tweak hooks setup failed: " + t);
            }
            try {
                if (current(gen, clientGen)) {
                    QuantaClient.python("nativeLocalesCheck");
                }
                QuantaClient.i("[startup] locales ota started after featureActivated");
            } catch (Throwable t) {
                QuantaClient.e("[PluginEngine] locales ota failed: " + t);
            }
            try {
                if (current(gen, clientGen)) {
                    QuantaDexLoader.changelogRefresh(false, null);
                }
            } catch (Throwable t) {
                QuantaClient.w("[changelog] startup fetch failed: " + t);
            }
            if (!current(gen, clientGen)) return;
            try {
                QuantaClient.runUi(new Runnable() {
                    public void run() {
                        if (current(gen, clientGen)) {
                            reloadPluginSettings("dexReady");
                        }
                    }
                });
            } catch (Throwable t) {
                QuantaClient.e("[PluginEngine] dex ready settings reload failed: " + t);
            }
            QuantaClient.i("[dexlazy] pills warm skipped at startup, plugins.dex loads on demand");
            if (!current(gen, clientGen)) return;
            try {
                QuantaDexSheet.finishSheet();
            } catch (Throwable ignored) {
            }
        } catch (Throwable t) {
            QuantaClient.e("[PluginEngine] deferred hook install failed: " + t);
        }
    }
}
