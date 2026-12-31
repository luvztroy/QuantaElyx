package com.quanta.appearance;

import com.quanta.core.QuantaClient;
import com.quanta.core.QuantaConfig;
import com.quanta.core.QuantaLog;
import com.quanta.core.QuantaStrings;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.TreeSet;
import java.util.WeakHashMap;

public class QuantaHiddenFolders {

    private static volatile boolean configLoaded;
    private static volatile long cachedGeneration = -1;
    private static volatile String cachedAccount;
    private static volatile Set<Integer> cachedHidden = Collections.emptySet();
    private static volatile boolean cachedEnabled = true;
    private static volatile String cachedSignature;
    private static volatile String pendingRebuild;
    private static volatile String appliedRebuild;
    private static volatile long appliedFingerprint;
    private static volatile boolean appliedFingerprintValid;
    private static final WeakHashMap<Object, Long> appliedFingerprints =
        new WeakHashMap<Object, Long>();
    private static volatile int fingerprintCount;
    private static volatile Field localIdField;
    private static volatile boolean localIdFieldMiss;
    private static volatile Field emoticonField;
    private static volatile Field lockedField;
    private static volatile Field noanimateField;
    private static volatile Field entitiesField;
    private static volatile int filterFieldMisses;
    private static volatile Method clientHideMethod;
    private static volatile boolean clientHideMiss;
    private static volatile Method updateTabsMethod;
    private static volatile Method lastFragmentMethod;
    private static volatile Method dialogsActivityMethod;
    private static final Set<View> externalHiddenItems =
        Collections.newSetFromMap(new WeakHashMap<View, Boolean>());
    private static final WeakHashMap<View, RemovedBarItem> removedBarItems =
        new WeakHashMap<View, RemovedBarItem>();

    private static final class RemovedBarItem {
        final WeakReference<ViewGroup> parent;
        final int index;
        final ViewGroup.LayoutParams params;

        RemovedBarItem(ViewGroup parent, int index,
                ViewGroup.LayoutParams params) {
            this.parent = new WeakReference<ViewGroup>(parent);
            this.index = index;
            this.params = params;
        }
    }

    private static void loadConfig() {
        if (configLoaded) {
            return;
        }
        try {
            Class<?> loader = Class.forName("org.telegram.messenger.ApplicationLoader");
            Object context = loader.getField("applicationContext").get(null);
            if (context instanceof Context) {
                QuantaConfig.load((Context) context);
                configLoaded = true;
            }
        } catch (Throwable t) {
            QuantaLog.e("QuantaHiddenFolders", "[hiddenfolders] config load failed", t);
        }
    }

    private static String accountKey() {
        return "_all";
    }

    public static String accountSignature() {
        return accountKey();
    }

    private static JSONObject jsonObject(String key) {
        loadConfig();
        Object value = QuantaConfig.get(key);
        if (value instanceof JSONObject) {
            try {
                return new JSONObject(value.toString());
            } catch (Throwable ignored) {
                return new JSONObject();
            }
        }
        if (value instanceof String) {
            try {
                return new JSONObject((String) value);
            } catch (Throwable ignored) {
            }
        }
        return new JSONObject();
    }

    private static JSONObject jsonObjectReadOnly(String key) {
        loadConfig();
        Object value = QuantaConfig.get(key);
        if (value instanceof JSONObject) {
            return (JSONObject) value;
        }
        return jsonObject(key);
    }

    public static ArrayList<MessagesController.DialogFilter> dialogFilters() {
        try {
            ArrayList<MessagesController.DialogFilter> filters =
                MessagesController.getInstance(UserConfig.selectedAccount).getDialogFilters();
            return filters == null
                ? new ArrayList<MessagesController.DialogFilter>() : filters;
        } catch (Throwable t) {
            QuantaLog.e("QuantaHiddenFolders", "[hiddenfolders] folder list failed", t);
            return new ArrayList<MessagesController.DialogFilter>();
        }
    }

    public static ArrayList<MessagesController.DialogFilter> folders() {
        return new ArrayList<MessagesController.DialogFilter>(dialogFilters());
    }

    private static void refreshCache() {
        loadConfig();
        long generation = QuantaConfig.generation();
        String account = accountKey();
        if (generation == cachedGeneration && account.equals(cachedAccount)) {
            return;
        }
        synchronized (QuantaHiddenFolders.class) {
            if (generation == cachedGeneration && account.equals(cachedAccount)) {
                return;
            }
            Set<Integer> hidden = new TreeSet<Integer>();
            try {
                JSONArray ids = jsonObjectReadOnly("hidefolders_data").optJSONArray(account);
                for (int i = 0; ids != null && i < ids.length(); i++) {
                    int id = ids.optInt(i, 0);
                    if (id != 0) {
                        hidden.add(Integer.valueOf(id));
                    }
                }
                if (jsonObjectReadOnly("hidefolders_allchats").optBoolean(account, false)) {
                    hidden.add(Integer.valueOf(0));
                }
            } catch (Throwable t) {
                QuantaLog.e("QuantaHiddenFolders", "[hiddenfolders] hidden ids failed", t);
            }
            cachedHidden = new HashSet<Integer>(hidden);
            cachedEnabled = QuantaConfig.getBoolean("hidefolders_enabled", true);
            cachedSignature = !cachedEnabled || hidden.isEmpty() ? null
                : account + hidden;
            cachedAccount = account;
            cachedGeneration = generation;
        }
    }

    public static Set<Integer> hiddenIds() {
        refreshCache();
        return new HashSet<Integer>(cachedHidden);
    }

    public static int hiddenCount() {
        refreshCache();
        if (cachedHidden.isEmpty()) {
            return 0;
        }
        ArrayList<MessagesController.DialogFilter> filters = dialogFilters();
        if (filters.isEmpty()) {
            return cachedHidden.size();
        }
        int count = 0;
        for (MessagesController.DialogFilter filter : filters) {
            if (cachedHidden.contains(Integer.valueOf(
                    filter.isDefault() ? 0 : filter.id))) {
                count++;
            }
        }
        return count;
    }

    public static int activeHiddenCount() {
        refreshCache();
        if (!cachedEnabled || cachedHidden.isEmpty()) {
            return 0;
        }
        ArrayList<MessagesController.DialogFilter> filters = dialogFilters();
        if (filters.isEmpty()) {
            return cachedHidden.size();
        }
        int count = 0;
        for (MessagesController.DialogFilter filter : filters) {
            if (cachedHidden.contains(Integer.valueOf(
                    filter.isDefault() ? 0 : filter.id))) {
                count++;
            }
        }
        return count;
    }

    public static boolean enabled() {
        refreshCache();
        return cachedEnabled;
    }

    private static String rebuildSignature() {
        refreshCache();
        return cachedSignature;
    }

    private static long mix(long hash, long value) {
        return (hash ^ value) * 1099511628211L;
    }

    private static Object filterField(
            MessagesController.DialogFilter filter, String name) {
        try {
            int bit = "emoticon".equals(name) ? 1
                : "locked".equals(name) ? 2
                : "title_noanimate".equals(name) ? 4 : 8;
            Field field = bit == 1 ? emoticonField
                : bit == 2 ? lockedField
                : bit == 4 ? noanimateField : entitiesField;
            if (field == null) {
                if ((filterFieldMisses & bit) != 0) {
                    return null;
                }
                field = filter.getClass().getField(name);
                if ("emoticon".equals(name)) {
                    emoticonField = field;
                } else if ("locked".equals(name)) {
                    lockedField = field;
                } else if ("title_noanimate".equals(name)) {
                    noanimateField = field;
                } else {
                    entitiesField = field;
                }
            }
            return field.get(filter);
        } catch (Throwable ignored) {
            filterFieldMisses |= "emoticon".equals(name) ? 1
                : "locked".equals(name) ? 2
                : "title_noanimate".equals(name) ? 4 : 8;
            return null;
        }
    }

    private static long tabFingerprint() {
        refreshCache();
        long hash = mix(1469598103934665603L,
            cachedAccount == null ? 0 : cachedAccount.hashCode());
        hash = mix(hash, cachedEnabled ? 1 : 0);
        hash = mix(hash, java.util.Locale.getDefault().hashCode());
        hash = mix(hash, clientHidesAllChats() ? 1 : 0);
        long hiddenHash = 0;
        for (Integer id : cachedHidden) {
            hiddenHash += mix(1469598103934665603L, id.intValue());
        }
        hash = mix(hash, hiddenHash);
        int count = 0;
        for (MessagesController.DialogFilter filter : dialogFilters()) {
            int id = filter.isDefault() ? 0 : filter.id;
            if (cachedHidden.contains(Integer.valueOf(id))) {
                count++;
            }
            hash = mix(hash, id);
            hash = mix(hash, localId(filter));
            hash = mix(hash, filter.name == null ? 0 : filter.name.hashCode());
            Object emoticon = filterField(filter, "emoticon");
            hash = mix(hash, emoticon == null ? 0 : emoticon.hashCode());
            hash = mix(hash, Boolean.TRUE.equals(
                filterField(filter, "locked")) ? 1 : 0);
            hash = mix(hash, Boolean.TRUE.equals(
                filterField(filter, "title_noanimate")) ? 1 : 0);
            Object entities = filterField(filter, "entities");
            hash = mix(hash, entities == null ? 0 : entities.hashCode());
        }
        fingerprintCount = count;
        return hash;
    }

    public static int tabState() {
        return tabState(null);
    }

    public static int tabState(Object dialogs) {
        refreshCache();
        if (!cachedEnabled || cachedHidden.isEmpty()) {
            return -1;
        }
        long fingerprint = tabFingerprint();
        Long applied;
        synchronized (appliedFingerprints) {
            applied = dialogs == null ? null
                : appliedFingerprints.get(dialogs);
        }
        boolean current = dialogs == null
            ? appliedFingerprintValid && fingerprint == appliedFingerprint
            : applied != null && applied.longValue() == fingerprint;
        return current ? fingerprintCount + 1 : 0;
    }

    public static boolean hasActiveHidden() {
        refreshCache();
        return cachedEnabled && !cachedHidden.isEmpty();
    }

    public static void resetRebuildState() {
        synchronized (QuantaHiddenFolders.class) {
            pendingRebuild = null;
            appliedRebuild = null;
            appliedFingerprintValid = false;
            synchronized (appliedFingerprints) {
                appliedFingerprints.clear();
            }
        }
    }

    public static void restoreExternalBar() {
        final ArrayList<View> hidden;
        synchronized (externalHiddenItems) {
            hidden = new ArrayList<View>(externalHiddenItems);
        }
        Runnable restore = new Runnable() {
            @Override public void run() {
                int restored = 0;
                int skipped = 0;
                View root = null;
                synchronized (externalHiddenItems) {
                    for (View item : hidden) {
                        if (item.getVisibility() == View.GONE) {
                            item.setVisibility(View.VISIBLE);
                            restored++;
                            root = item;
                        } else {
                            skipped++;
                        }
                    }
                    externalHiddenItems.clear();
                    restored += restoreRemovedBarItems(
                        Collections.<View>emptySet());
                    removedBarItems.clear();
                }
                if (root != null) {
                    while (root.getParent() instanceof View) {
                        root = (View) root.getParent();
                    }
                    resyncExternalBarSelection(root);
                }
                QuantaLog.i("QuantaHiddenFolders",
                    "[hiddenfolders] external bar restored=" + restored
                    + " skipped=" + skipped);
            }
        };
        if (android.os.Looper.myLooper()
                == android.os.Looper.getMainLooper()) {
            restore.run();
        } else {
            com.quanta.core.QuantaClient.postTeardown(restore);
        }
    }

    public static void teardown() {
        restoreExternalBar();
        synchronized (QuantaHiddenFolders.class) {
            pendingRebuild = null;
            appliedRebuild = null;
            appliedFingerprintValid = false;
            cachedGeneration = -1;
            cachedAccount = null;
            cachedHidden = Collections.emptySet();
            cachedSignature = null;
            synchronized (appliedFingerprints) {
                appliedFingerprints.clear();
            }
        }
        QuantaLog.i("QuantaHiddenFolders", "[hiddenfolders] teardown state cleared");
    }

    public static void requestRebuild(String source) {
        requestRebuild(source, null);
    }

    public static void requestRebuild(final String source, Object dialogs) {
        final WeakReference<Object> dialogsRef =
            dialogs == null ? null : new WeakReference<Object>(dialogs);
        final String signature;
        final int hidden;
        final int account;
        synchronized (QuantaHiddenFolders.class) {
            signature = rebuildSignature();
            if (signature == null) {
                pendingRebuild = null;
                appliedRebuild = null;
                appliedFingerprintValid = false;
                return;
            }
            if (signature.equals(appliedRebuild) && tabState() > 0) {
                return;
            }
            if (signature.equals(pendingRebuild) && !"resume".equals(source)) {
                QuantaLog.i("QuantaHiddenFolders",
                    "[hiddenfolders] startup rebuild duplicate skipped source="
                        + source);
                return;
            }
            pendingRebuild = signature;
            hidden = cachedHidden.size();
            account = UserConfig.selectedAccount;
        }
        QuantaLog.i("QuantaHiddenFolders",
            "[hiddenfolders] startup rebuild check source=" + source
                + " hidden=" + hidden + " account=" + cachedAccount
                + " folders=" + dialogFilters().size());
        final int clientGen = com.quanta.core.QuantaClient.lifecycleGeneration();
        com.quanta.core.QuantaClient.post(new Runnable() {
            @Override
            public void run() {
                if (!com.quanta.core.QuantaClient.lifecycleCurrent(clientGen)) {
                    QuantaLog.i("QuantaHiddenFolders",
                        "[hiddenfolders] rebuild stale skipped source=" + source);
                    return;
                }
                long start = System.nanoTime();
                try {
                    Object target = dialogsRef == null ? null : dialogsRef.get();
                    if (target == null) {
                        target = mainDialogs();
                    }
                    if (target != null) {
                        Method update = updateTabsMethod;
                        if (update == null) {
                            update = target.getClass().getDeclaredMethod(
                                "updateFilterTabs", boolean.class, boolean.class);
                            update.setAccessible(true);
                            updateTabsMethod = update;
                        }
                        update.invoke(target, Boolean.TRUE, Boolean.FALSE);
                    } else {
                        NotificationCenter.getInstance(account)
                            .postNotificationName(
                                NotificationCenter.dialogFiltersUpdated);
                    }
                    QuantaLog.i("QuantaHiddenFolders",
                        "[hiddenfolders] startup rebuild posted source=" + source
                            + " hidden=" + hidden + " direct=" + (target != null)
                            + " ms=" + (System.nanoTime() - start) / 1000000);
                } catch (Throwable t) {
                    QuantaLog.e("QuantaHiddenFolders",
                        "[hiddenfolders] startup rebuild failed source=" + source, t);
                }
            }
        });
    }

    private static Object mainDialogs() {
        try {
            Method lastFragment = lastFragmentMethod;
            if (lastFragment == null) {
                lastFragment = Class.forName("org.telegram.ui.LaunchActivity")
                    .getMethod("getLastFragment");
                lastFragmentMethod = lastFragment;
            }
            Object fragment = lastFragment.invoke(null);
            if (fragment == null) {
                return null;
            }
            String name = fragment.getClass().getName();
            if ("org.telegram.ui.MainTabsActivity".equals(name)) {
                Method dialogsActivity = dialogsActivityMethod;
                if (dialogsActivity == null) {
                    dialogsActivity = fragment.getClass()
                        .getMethod("getDialogsActivity");
                    dialogsActivityMethod = dialogsActivity;
                }
                return dialogsActivity.invoke(fragment);
            }
            return "org.telegram.ui.DialogsActivity".equals(name) ? fragment : null;
        } catch (Throwable t) {
            QuantaLog.e("QuantaHiddenFolders",
                "[hiddenfolders] main dialogs resolve failed", t);
            return null;
        }
    }

    public static int markRebuildApplied() {
        return markRebuildApplied(null);
    }

    public static int markRebuildApplied(Object dialogs) {
        String signature = rebuildSignature();
        if (signature == null) {
            synchronized (QuantaHiddenFolders.class) {
                appliedRebuild = null;
                pendingRebuild = null;
                appliedFingerprintValid = false;
            }
            return 0;
        }
        long fingerprint = tabFingerprint();
        int count = fingerprintCount;
        synchronized (QuantaHiddenFolders.class) {
            if (!signature.equals(appliedRebuild)
                    || !appliedFingerprintValid
                    || fingerprint != appliedFingerprint) {
                QuantaLog.i("QuantaHiddenFolders",
                    "[hiddenfolders] startup rebuild applied hidden=" + count);
            }
            appliedRebuild = signature;
            appliedFingerprint = fingerprint;
            appliedFingerprintValid = true;
            if (dialogs != null) {
                synchronized (appliedFingerprints) {
                    appliedFingerprints.put(dialogs, Long.valueOf(fingerprint));
                }
            }
            if (signature.equals(pendingRebuild)) {
                pendingRebuild = null;
            }
        }
        return count;
    }

    public static boolean isHidden(MessagesController.DialogFilter filter) {
        refreshCache();
        return filter != null && cachedHidden.contains(
            Integer.valueOf(filter.isDefault() ? 0 : filter.id));
    }

    private static int localId(MessagesController.DialogFilter filter) {
        try {
            Field field = localIdField;
            if (field == null) {
                if (localIdFieldMiss) {
                    return Integer.MIN_VALUE;
                }
                field = filter.getClass().getField("localId");
                localIdField = field;
            }
            return field.getInt(filter);
        } catch (Throwable ignored) {
            localIdFieldMiss = true;
            return Integer.MIN_VALUE;
        }
    }

    public static boolean isHiddenTab(int index, int stableId, Object name,
            boolean isDefault) {
        refreshCache();
        if (!cachedEnabled || cachedHidden.isEmpty()) {
            return false;
        }
        if (isDefault) {
            return cachedHidden.contains(Integer.valueOf(0));
        }
        ArrayList<MessagesController.DialogFilter> filters = dialogFilters();
        if (index >= 0 && index < filters.size()) {
            MessagesController.DialogFilter filter = filters.get(index);
            int localId = localId(filter);
            if (!filter.isDefault() && (localId == stableId
                    || localId == Integer.MIN_VALUE
                        && name != null
                        && String.valueOf(name).equals(filter.name))) {
                return cachedHidden.contains(Integer.valueOf(filter.id));
            }
        }
        for (MessagesController.DialogFilter filter : filters) {
            if (!filter.isDefault() && localId(filter) == stableId) {
                return cachedHidden.contains(Integer.valueOf(filter.id));
            }
        }
        return false;
    }

    private static boolean clientHidesAllChats() {
        try {
            Method method = clientHideMethod;
            if (method == null) {
                if (clientHideMiss) {
                    return false;
                }
                method = Class.forName(
                    "com.exteragram.messenger.ExteraConfig")
                    .getMethod("getHideAllChats");
                clientHideMethod = method;
            }
            return Boolean.TRUE.equals(method.invoke(null));
        } catch (Throwable ignored) {
            clientHideMiss = true;
            return false;
        }
    }

    public static boolean resetHidden() {
        try {
            String account = accountKey();
            int hidden = hiddenIds().size();
            JSONObject data = jsonObject("hidefolders_data");
            JSONObject allChats = jsonObject("hidefolders_allchats");
            data.put(account, new JSONArray());
            allChats.put(account, false);
            loadConfig();
            QuantaConfig.set("hidefolders_data", data);
            QuantaConfig.set("hidefolders_allchats", allChats);
            QuantaConfig.setBoolean("hidefolders_enabled", true);
            NotificationCenter.getInstance(UserConfig.selectedAccount)
                .postNotificationName(NotificationCenter.dialogFiltersUpdated);
            QuantaLog.i("QuantaHiddenFolders",
                "[hiddenfolders] reset shown=" + hidden
                    + " account=" + account);
            com.quanta.core.QuantaClient.applyToggle("hidefolders_data", true);
            return true;
        } catch (Throwable t) {
            QuantaLog.e("QuantaHiddenFolders",
                "[hiddenfolders] reset failed", t);
            return false;
        }
    }

    public static boolean setHidden(int folderId, boolean isDefault, boolean hide) {
        String label = isDefault ? "All Chats" : "folder id=" + folderId;
        try {
            ArrayList<MessagesController.DialogFilter> filters = folders();
            if (filters.isEmpty()) {
                QuantaLog.e("QuantaHiddenFolders",
                    "[hiddenfolders] " + (hide ? "hide" : "show")
                        + " failed " + label + ": no folders loaded");
                return false;
            }
            Set<Integer> hidden = hiddenIds();
            int key = isDefault ? 0 : folderId;
            if (hide) {
                hidden.add(Integer.valueOf(key));
            } else {
                hidden.remove(Integer.valueOf(key));
            }
            int visible = 0;
            for (MessagesController.DialogFilter filter : filters) {
                int id = filter.isDefault() ? 0 : filter.id;
                if (hidden.contains(Integer.valueOf(id))) {
                    continue;
                }
                if (filter.isDefault() && clientHidesAllChats()) {
                    continue;
                }
                visible++;
            }
            if (visible == 0) {
                QuantaLog.e("QuantaHiddenFolders",
                    "[hiddenfolders] hide rejected " + label
                        + ": last visible folder");
                return false;
            }
            String account = accountKey();
            JSONObject data = jsonObject("hidefolders_data");
            JSONObject allChats = jsonObject("hidefolders_allchats");
            JSONArray ids = new JSONArray();
            for (Integer id : hidden) {
                if (id.intValue() != 0) {
                    ids.put(id.intValue());
                }
            }
            data.put(account, ids);
            allChats.put(account, hidden.contains(Integer.valueOf(0)));
            loadConfig();
            QuantaConfig.set("hidefolders_data", data);
            QuantaConfig.set("hidefolders_allchats", allChats);
            QuantaConfig.setBoolean("hidefolders_enabled", true);
            NotificationCenter.getInstance(UserConfig.selectedAccount)
                .postNotificationName(NotificationCenter.dialogFiltersUpdated);
            QuantaLog.i("QuantaHiddenFolders",
                "[hiddenfolders] " + (hide ? "hidden " : "shown ") + label
                    + " account=" + account + " hidden=" + hidden.size());
            com.quanta.core.QuantaClient.applyToggle("hidefolders_data", true);
            return true;
        } catch (Throwable t) {
            QuantaLog.e("QuantaHiddenFolders",
                "[hiddenfolders] " + (hide ? "hide" : "show")
                    + " failed " + label, t);
            return false;
        }
    }

    public static void applyExternalBarVisibility(Object rootObject,
            String source) {
        try {
            if (!(rootObject instanceof View)) {
                return;
            }
            refreshCache();
            boolean active = cachedEnabled && !cachedHidden.isEmpty();
            synchronized (externalHiddenItems) {
                if (!active && externalHiddenItems.isEmpty()
                        && removedBarItems.isEmpty()) {
                    return;
                }
            }
            for (View v = (View) rootObject; v != null;
                    v = v.getParent() instanceof View
                        ? (View) v.getParent() : null) {
                if (v.getClass().getName()
                        .endsWith("FilterTabsPreviewCell")) {
                    QuantaLog.i("QuantaHiddenFolders",
                        "[hiddenfolders] external bar skipped preview source="
                            + source);
                    return;
                }
            }
            View root = (View) rootObject;
            while (root.getParent() instanceof View) {
                root = (View) root.getParent();
            }
            Set<String> names = new HashSet<String>();
            if (active) {
                for (MessagesController.DialogFilter filter : dialogFilters()) {
                    if (!isHidden(filter)) {
                        continue;
                    }
                    if (filter.isDefault()) {
                        names.add("All");
                        names.add(QuantaStrings.getString(
                            QuantaStrings.ALL_CHATS, "All Chats"));
                    } else if (filter.name != null) {
                        names.add(filter.name.trim());
                    }
                }
            }
            Set<View> matched = new HashSet<View>();
            Set<View> tagged = new HashSet<View>();
            int[] counts = new int[2];
            if (active) {
                scanTaggedBar(root, tagged);
                matched.addAll(tagged);
            }
            if (active && matched.isEmpty() && !names.isEmpty()) {
                scanExternalBar(root, root, names, matched, counts, 0);
            }
            int restored = 0;
            int removed = 0;
            synchronized (externalHiddenItems) {
                if (!active || !matched.isEmpty()) {
                    for (View item
                            : new ArrayList<View>(externalHiddenItems)) {
                        if (!matched.contains(item)
                                && item.getVisibility() == View.GONE) {
                            item.setVisibility(View.VISIBLE);
                            restored++;
                        }
                    }
                    externalHiddenItems.retainAll(matched);
                    restored += restoreRemovedBarItems(matched);
                }
                for (View item : matched) {
                    if (!tagged.contains(item)
                            && externalHiddenItems.add(item)) {
                        item.setVisibility(View.GONE);
                    }
                }
                removed = removeTaggedBarItems(tagged);
            }
            if (removed > 0 || restored > 0) {
                resyncExternalBarSelection(root);
            }
            QuantaLog.i("QuantaHiddenFolders",
                "[hiddenfolders] external bar source=" + source
                    + " names=" + names.size()
                    + " hiddenItems=" + matched.size()
                    + " removed=" + removed
                    + " restored=" + restored);
        } catch (Throwable t) {
            QuantaLog.e("QuantaHiddenFolders",
                "[hiddenfolders] external bar failed source=" + source, t);
        }
    }

    private static int removeTaggedBarItems(Set<View> tagged) {
        java.util.Map<View, RemovedBarItem> pending =
            new java.util.HashMap<View, RemovedBarItem>();
        for (View item : tagged) {
            if (removedBarItems.containsKey(item)
                    || !(item.getParent() instanceof ViewGroup)) {
                continue;
            }
            ViewGroup parent = (ViewGroup) item.getParent();
            pending.put(item, new RemovedBarItem(parent,
                parent.indexOfChild(item), item.getLayoutParams()));
        }
        for (java.util.Map.Entry<View, RemovedBarItem> entry
                : pending.entrySet()) {
            ViewGroup parent = entry.getValue().parent.get();
            if (parent != null) {
                parent.removeView(entry.getKey());
                removedBarItems.put(entry.getKey(), entry.getValue());
            }
        }
        return pending.size();
    }

    private static int restoreRemovedBarItems(Set<View> matched) {
        ArrayList<View> items = new ArrayList<View>(removedBarItems.keySet());
        Collections.sort(items, new java.util.Comparator<View>() {
            @Override
            public int compare(View a, View b) {
                RemovedBarItem ra = removedBarItems.get(a);
                RemovedBarItem rb = removedBarItems.get(b);
                return (ra == null ? 0 : ra.index)
                    - (rb == null ? 0 : rb.index);
            }
        });
        int restored = 0;
        for (View item : items) {
            if (matched.contains(item)) {
                continue;
            }
            RemovedBarItem removed = removedBarItems.remove(item);
            ViewGroup parent = removed == null ? null : removed.parent.get();
            if (parent == null || item.getParent() != null
                    || barHasTag(parent, item.getTag())) {
                continue;
            }
            item.setVisibility(View.VISIBLE);
            parent.addView(item,
                Math.min(removed.index, parent.getChildCount()),
                removed.params);
            restored++;
        }
        return restored;
    }

    private static boolean barHasTag(ViewGroup parent, Object tag) {
        if (tag == null) {
            return false;
        }
        for (int i = 0; i < parent.getChildCount(); i++) {
            if (tag.equals(parent.getChildAt(i).getTag())) {
                return true;
            }
        }
        return false;
    }

    private static void resyncExternalBarSelection(View root) {
        try {
            View tabs = findFilterTabsView(root, 0, new int[1]);
            if (tabs == null) {
                return;
            }
            Object selected = fieldValue(tabs, "selectedTabId");
            if (!(selected instanceof Integer)) {
                return;
            }
            Method select = tabs.getClass().getMethod("selectTabWithId",
                int.class, float.class);
            select.invoke(tabs, selected, 1f);
            QuantaLog.i("QuantaHiddenFolders",
                "[hiddenfolders] external bar selection resynced tab="
                    + selected);
        } catch (Throwable t) {
            QuantaLog.i("QuantaHiddenFolders",
                "[hiddenfolders] external bar selection resync skipped: "
                    + t.getClass().getSimpleName());
        }
    }

    private static View findFilterTabsView(View view, int depth,
            int[] count) {
        if (view == null || depth > 8 || count[0]++ > 2000) {
            return null;
        }
        String cls = view.getClass().getName();
        if (cls.endsWith("FilterTabsView")) {
            return view;
        }
        if (cls.contains("RecyclerView")
                || "IOS_BOTTOM_BAR".equals(view.getTag())) {
            return null;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findFilterTabsView(group.getChildAt(i),
                    depth + 1, count);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static Object fieldValue(Object target, String name)
            throws Exception {
        for (Class<?> cls = target.getClass(); cls != null;
                cls = cls.getSuperclass()) {
            try {
                Field field = cls.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(target);
            } catch (NoSuchFieldException e) {
            }
        }
        throw new NoSuchFieldException(name);
    }

    private static void scanTaggedBar(View root, Set<View> matched) {
        View bar = root.findViewWithTag("IOS_BOTTOM_BAR");
        if (!(bar instanceof ViewGroup)) {
            return;
        }
        java.util.ArrayList<MessagesController.DialogFilter> filters =
            dialogFilters();
        collectTaggedItems((ViewGroup) bar, filters, matched, 0);
    }

    private static void collectTaggedItems(ViewGroup group,
            java.util.ArrayList<MessagesController.DialogFilter> filters,
            Set<View> matched, int depth) {
        if (depth > 4) {
            return;
        }
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            Object tag = child.getTag();
            if (tag instanceof Integer) {
                int index = ((Integer) tag).intValue();
                if (index >= 0 && index < filters.size()
                        && isHidden(filters.get(index))) {
                    matched.add(child);
                    continue;
                }
            }
            if (child instanceof ViewGroup) {
                collectTaggedItems((ViewGroup) child, filters, matched,
                    depth + 1);
            }
        }
    }

    private static void scanExternalBar(View root, View view,
            Set<String> names, Set<View> matched, int[] counts, int depth) {
        if (view == null || depth > 14 || counts[1]++ > 6000) {
            return;
        }
        String cls = view.getClass().getName();
        if (cls.contains("RecyclerView")
                || cls.endsWith("FilterTabsView")
                || cls.endsWith("FilterTabsPreviewCell")) {
            return;
        }
        if (view instanceof TextView) {
            CharSequence text = ((TextView) view).getText();
            if (text != null && names.contains(text.toString().trim())
                    && inBottomRegion(root, view)) {
                matched.add(externalBarItem(root, view));
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                scanExternalBar(root, group.getChildAt(i), names, matched, counts,
                    depth + 1);
            }
        }
    }

    private static boolean inBottomRegion(View root, View view) {
        int rootHeight = root.getHeight();
        if (rootHeight <= 0) {
            return true;
        }
        int top = 0;
        for (View v = view; v != null && v != root;
                v = v.getParent() instanceof View
                    ? (View) v.getParent() : null) {
            top += v.getTop();
        }
        return top <= 0 || top > rootHeight * 0.7f;
    }

    private static View externalBarItem(View root, View label) {
        View item = label;
        int rootWidth = root.getWidth();
        while (item.getParent() instanceof ViewGroup) {
            ViewGroup parent = (ViewGroup) item.getParent();
            if (parent.getChildCount() > 3
                    || parent.getHeight() > AndroidUtilities.dp(96)
                    || rootWidth > 0
                        && parent.getWidth() > rootWidth * 0.6f) {
                break;
            }
            item = parent;
        }
        return item;
    }
}
