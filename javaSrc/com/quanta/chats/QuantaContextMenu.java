package com.quanta.chats;

import com.quanta.core.QuantaConfig;
import com.quanta.core.QuantaLog;
import com.quanta.core.QuantaStrings;

import android.view.View;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;

public class QuantaContextMenu {
    public static final String ORDER_KEY = "context_menu_order";
    public static final String BAR_KEY = "context_menu_bar";
    public static final int BAR_CAP = 4;
    private static final String[] DEFAULT_BAR = {
        "reply", "delete", "copy", "forward"
    };

    private static final String[][] OPTIONS = {
        {"reply", "8", null, "Reply", "Reply", "menu_reply"},
        {"reply_private", "2033", "reply_in_private_chat", null,
            "Reply in Private Chat", "msg_reply_solar"},
        {"copy", "3", null, "Copy", "Copy", "msg_copy"},
        {"copy_link", "22", null, "CopyLink", "Copy Link", "msg_link"},
        {"save_downloads", "10", null, "SaveToDownloads",
            "Save to Downloads", "msg_download"},
        {"clear_cache", "202", "clear_from_cache", null,
            "Clear from cache", "msg_clear"},
        {"save_gallery", "4,7", null, "SaveToGallery",
            "Save to Gallery", "msg_gallery"},
        {"share", "6", null, "ShareFile", "Share", "msg_shareout"},
        {"copy_photo", "203", null, "CopyPhoto", "Copy photo",
            "msg_copy_photo"},
        {"forward", "2", null, "Forward", "Forward", "msg_forward"},
        {"no_quote_forward", "9999", "no_quote_forward", null,
            "NoQuote Forward", "media_share"},
        {"save", "200", null, "Save", "Save message", "msg_saved"},
        {"unpin", "14", null, "UnpinMessage", "Unpin", "msg_unpin"},
        {"pin", "13", null, "PinMessage", "Pin", "msg_pin"},
        {"translate", "29", null, "TranslateMessage", "Translate",
            "msg_translate"},
        {"edit", "12", null, "Edit", "Edit", "msg_edit"},
        {"report", "23", null, "ReportChat", "Report", "msg_report"},
        {"delete", "1", null, "Delete", "Delete", "msg_delete"},
        {"details", "204", null, "Details", "Details", "msg_info"}
    };

    private static Map<Integer, String> keyByOption;
    private static final Map<String, Integer> iconCache =
        new HashMap<String, Integer>();
    private static long modifiedGeneration = -1;
    private static boolean modifiedCache;
    private static WeakReference<Object> plannedChat;
    private static ArrayList<Object[]> plannedBottom;
    private static long plannedAt;

    private static String[] rowFor(String key) {
        for (String[] row : OPTIONS) {
            if (row[0].equals(key)) {
                return row;
            }
        }
        return null;
    }

    public static ArrayList<String> defaultOrder() {
        ArrayList<String> keys = new ArrayList<String>();
        for (String[] row : OPTIONS) {
            keys.add(row[0]);
        }
        return keys;
    }

    public static ArrayList<String> defaultBar() {
        ArrayList<String> keys = new ArrayList<String>();
        for (String key : DEFAULT_BAR) {
            keys.add(key);
        }
        return keys;
    }

    public static ArrayList<String> defaultMain() {
        ArrayList<String> keys = defaultOrder();
        keys.removeAll(defaultBar());
        return keys;
    }

    public static boolean canBar(String key) {
        String[] row = rowFor(key);
        return row != null && !"details".equals(key)
            && !"translate".equals(key) && barIconId(key) != 0;
    }

    public static int barIconId(String key) {
        String[] row = rowFor(key);
        if (row == null) {
            return 0;
        }
        int id = drawableId(row[5]);
        if (id == 0 && row[5].endsWith("_solar")) {
            id = drawableId(row[5].substring(0, row[5].length() - 6));
        }
        return id;
    }

    private static Map<Integer, String> keyByOption() {
        if (keyByOption == null) {
            keyByOption = new HashMap<Integer, String>();
            for (String[] row : OPTIONS) {
                for (String id : row[1].split(",")) {
                    if (!keyByOption.containsKey(Integer.valueOf(id))) {
                        keyByOption.put(Integer.valueOf(id), row[0]);
                    }
                }
            }
        }
        return keyByOption;
    }

    public static String keyForOption(int optionId) {
        return keyByOption().get(Integer.valueOf(optionId));
    }

    public static int itemId(String key) {
        ArrayList<String> defaults = defaultOrder();
        int index = defaults.indexOf(key);
        return index < 0 ? 0 : 1000 + index;
    }

    public static String keyForItemId(int itemId) {
        int index = itemId - 1000;
        return index >= 0 && index < OPTIONS.length ? OPTIONS[index][0] : null;
    }

    public static String label(String key) {
        String[] row = rowFor(key);
        if (row == null) {
            return key;
        }
        if (row[2] != null) {
            return QuantaStrings.get(row[2], row[4]);
        }
        if (row[3] != null) {
            try {
                Class<?> localeController = Class.forName(
                    "org.telegram.messenger.LocaleController");
                Method getString = localeController.getMethod(
                    "getString", String.class, int.class);
                Object instance = localeController.getMethod("getInstance")
                    .invoke(null);
                Class<?> rString = Class.forName(
                    "org.telegram.messenger.R$string");
                int resId = rString.getField(row[3]).getInt(null);
                Object text = getString.invoke(instance, row[3],
                    Integer.valueOf(resId));
                if (text != null && !String.valueOf(text).isEmpty()) {
                    return String.valueOf(text);
                }
            } catch (Throwable ignored) {
            }
        }
        return row[4];
    }

    public static int iconId(String key) {
        Integer cached = iconCache.get(key);
        if (cached != null) {
            return cached.intValue();
        }
        int id = 0;
        String[] row = rowFor(key);
        if (row != null) {
            id = drawableId(row[5]);
            if (id == 0 && row[5].endsWith("_solar")) {
                id = drawableId(row[5].substring(0, row[5].length() - 6));
            }
            if (id == 0) {
                id = drawableId("msg_list");
            }
        }
        iconCache.put(key, Integer.valueOf(id));
        return id;
    }

    public static int drawableId(String name) {
        try {
            return Class.forName("org.telegram.messenger.R$drawable")
                .getField(name).getInt(null);
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private static ArrayList<String> parseKeys(String json) {
        if (json == null || json.isEmpty()) {
            return null;
        }
        try {
            JSONArray array = new JSONArray(json);
            ArrayList<String> keys = new ArrayList<String>();
            for (int i = 0; i < array.length(); i++) {
                String key = array.optString(i, null);
                if ("copy_link_private".equals(key)) {
                    key = "copy_link";
                }
                if (key != null && rowFor(key) != null
                        && !keys.contains(key)) {
                    keys.add(key);
                }
            }
            return keys;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static ArrayList<String> completeMain(
            ArrayList<String> main, ArrayList<String> bar) {
        ArrayList<String> keys = new ArrayList<String>();
        if (main != null) {
            for (String key : main) {
                if (!bar.contains(key) && !keys.contains(key)) {
                    keys.add(key);
                }
            }
        }
        for (String key : defaultOrder()) {
            if (!bar.contains(key) && !keys.contains(key)) {
                keys.add(key);
            }
        }
        return keys;
    }

    private static ArrayList<String>[] normalized(
            ArrayList<String> order, ArrayList<String> bar) {
        ArrayList<String> main = completeMain(order, bar);
        for (String key : main) {
            if (bar.size() >= BAR_CAP) {
                break;
            }
            if (canBar(key)) {
                bar.add(key);
            }
        }
        for (String key : defaultBar()) {
            if (bar.size() >= BAR_CAP) {
                break;
            }
            if (!bar.contains(key) && canBar(key)) {
                bar.add(key);
            }
        }
        if (bar.size() < BAR_CAP) {
            QuantaLog.w("QuantaHooks",
                "[context-menu] bar fill failed count=" + bar.size()
                + " bar=" + bar);
        }
        return new ArrayList[]{completeMain(order, bar), bar};
    }

    private static ArrayList<String>[] lists(String orderJson,
            String barJson) {
        ArrayList<String> bar = parseKeys(barJson);
        ArrayList<String> order = parseKeys(orderJson);
        if (bar != null) {
            ArrayList<String> cleanBar = new ArrayList<String>();
            for (String key : bar) {
                if (canBar(key) && cleanBar.size() < BAR_CAP) {
                    cleanBar.add(key);
                }
            }
            return normalized(order, cleanBar);
        }
        if (order == null || order.equals(defaultOrder())) {
            return new ArrayList[]{defaultMain(), defaultBar()};
        }
        ArrayList<String> legacyBar = new ArrayList<String>();
        for (int i = order.size() - 1; i >= 0
                && legacyBar.size() < BAR_CAP; i--) {
            String key = order.get(i);
            if (canBar(key)) {
                legacyBar.add(0, key);
            }
        }
        return normalized(order, legacyBar);
    }

    public static ArrayList<String> mainKeys(JSONObject store) {
        return lists(store == null ? null
            : store.optString(ORDER_KEY, null), store == null ? null
            : store.optString(BAR_KEY, null))[0];
    }

    public static ArrayList<String> barKeys(JSONObject store) {
        return lists(store == null ? null
            : store.optString(ORDER_KEY, null), store == null ? null
            : store.optString(BAR_KEY, null))[1];
    }

    public static ArrayList<String> order(JSONObject store) {
        ArrayList<String>[] lists = lists(store == null ? null
            : store.optString(ORDER_KEY, null), store == null ? null
            : store.optString(BAR_KEY, null));
        ArrayList<String> keys = new ArrayList<String>(lists[0]);
        keys.addAll(lists[1]);
        return keys;
    }

    public static boolean modified() {
        long generation = QuantaConfig.generation();
        if (generation == modifiedGeneration) {
            return modifiedCache;
        }
        ArrayList<String>[] lists = lists(
            QuantaConfig.getString(ORDER_KEY, null),
            QuantaConfig.getString(BAR_KEY, null));
        modifiedCache = !lists[0].equals(defaultMain())
            || !lists[1].equals(defaultBar());
        modifiedGeneration = generation;
        return modifiedCache;
    }

    public static boolean applyToMenu(List icons, List items, List options,
            Object chatActivity, Object message) {
        plannedChat = null;
        plannedBottom = null;
        plannedAt = 0;
        if (icons == null || items == null || options == null
                || icons.size() != items.size()
                || items.size() != options.size()) {
            QuantaLog.w("QuantaHooks",
                "[context-menu] apply rejected list mismatch icons="
                + (icons == null ? -1 : icons.size())
                + " items=" + (items == null ? -1 : items.size())
                + " options=" + (options == null ? -1 : options.size()));
            return false;
        }
        if (!modified()) {
            return false;
        }
        ArrayList<String>[] lists = lists(
            QuantaConfig.getString(ORDER_KEY, null),
            QuantaConfig.getString(BAR_KEY, null));
        ArrayList<Integer> slots = new ArrayList<Integer>();
        ArrayList<Object[]> entries = new ArrayList<Object[]>();
        HashMap<String, Object[]> byKey = new HashMap<String, Object[]>();
        int unknown = 0;
        for (int i = 0; i < options.size(); i++) {
            Object option = options.get(i);
            String key = option instanceof Number
                ? keyForOption(((Number) option).intValue()) : null;
            if (key == null || byKey.containsKey(key)) {
                unknown++;
                continue;
            }
            Object[] entry = new Object[]{key, icons.get(i), items.get(i),
                option, Integer.valueOf(i)};
            slots.add(Integer.valueOf(i));
            entries.add(entry);
            byKey.put(key, entry);
        }
        if (entries.size() < 2) {
            QuantaLog.i("QuantaHooks",
                "[context-menu] apply skipped known=" + entries.size()
                + " unknown=" + unknown);
            return false;
        }
        ArrayList<Object[]> bottom = planBottom(byKey, lists,
            options.size(), chatActivity, message);
        HashSet<String> bottomKeys = new HashSet<String>(bottomKeys(bottom));
        ArrayList<String> mainOrder = new ArrayList<String>(lists[0]);
        for (String key : lists[1]) {
            if (!bottomKeys.contains(key)) {
                mainOrder.add(key);
            }
        }
        HashMap<String, Integer> rank = new HashMap<String, Integer>();
        for (int i = 0; i < mainOrder.size(); i++) {
            rank.put(mainOrder.get(i), Integer.valueOf(i));
        }
        for (int i = 0; i < bottom.size(); i++) {
            rank.put((String) bottom.get(i)[0],
                Integer.valueOf(mainOrder.size() + i));
        }
        java.util.Collections.sort(entries,
            new java.util.Comparator<Object[]>() {
                @Override
                public int compare(Object[] left, Object[] right) {
                    Integer leftRank = rank.get((String) left[0]);
                    Integer rightRank = rank.get((String) right[0]);
                    int byRank = Integer.compare(
                        leftRank == null ? Integer.MAX_VALUE
                            : leftRank.intValue(),
                        rightRank == null ? Integer.MAX_VALUE
                            : rightRank.intValue());
                    return byRank != 0 ? byRank
                        : ((Integer) left[4]).compareTo((Integer) right[4]);
                }
            });
        boolean changed = false;
        for (int i = 0; i < slots.size(); i++) {
            int slot = slots.get(i).intValue();
            Object[] entry = entries.get(i);
            if (((Integer) entry[4]).intValue() != slot) {
                changed = true;
            }
            icons.set(slot, entry[1]);
            items.set(slot, entry[2]);
            options.set(slot, entry[3]);
        }
        QuantaLog.i("QuantaHooks",
            "[context-menu] apply ok changed=" + changed
            + " known=" + entries.size() + " unknownPreserved=" + unknown
            + " main=" + mainOrder + " bottom=" + bottomKeys(bottom));
        return changed;
    }

    private static ArrayList<Object[]> planBottom(
            HashMap<String, Object[]> byKey, ArrayList<String>[] lists,
            int total, Object chatActivity, Object message) {
        ArrayList<Object[]> bottom = new ArrayList<Object[]>();
        if (total <= 5 || chatActivity == null) {
            return bottom;
        }
        boolean hiddenSensitive = false;
        if (message != null) {
            try {
                Object value = message.getClass()
                    .getMethod("isHiddenSensitive").invoke(message);
                hiddenSensitive = Boolean.TRUE.equals(value);
            } catch (Throwable t) {
                QuantaLog.w("QuantaHooks",
                    "[context-menu] hidden sensitive check failed cause=" + t);
            }
        }
        ArrayList<String> specialPreserved = new ArrayList<String>();
        for (String key : new String[]{"details", "translate"}) {
            if (byKey.containsKey(key)) {
                specialPreserved.add(key);
            }
        }
        ArrayList<String> filled = new ArrayList<String>();
        for (String key : lists[1]) {
            Object[] entry = byKey.get(key);
            if (entry != null && barEligible(key, hiddenSensitive)) {
                bottom.add(entry);
            }
        }
        for (String key : lists[0]) {
            if (bottom.size() >= BAR_CAP) {
                break;
            }
            Object[] entry = byKey.get(key);
            if (entry != null && barEligible(key, hiddenSensitive)) {
                bottom.add(entry);
                filled.add(key);
            }
        }
        if (bottom.size() < BAR_CAP) {
            QuantaLog.w("QuantaHooks",
                "[context-menu] bottom plan rejected count="
                + bottom.size() + " chosen=" + lists[1]
                + " filled=" + filled);
            return new ArrayList<Object[]>();
        }
        plannedBottom = bottom;
        plannedChat = new WeakReference<Object>(chatActivity);
        plannedAt = System.currentTimeMillis();
        QuantaLog.i("QuantaHooks",
            "[context-menu] bottom plan ok bottom=" + bottomKeys(bottom)
            + " chosen=" + lists[1] + " filled=" + filled
            + " specialPreservedMain=" + specialPreserved);
        return bottom;
    }

    private static boolean barEligible(String key,
            boolean hiddenSensitive) {
        return canBar(key) && !(hiddenSensitive
            && ("reply".equals(key) || "forward".equals(key)
                || "share".equals(key) || "save_gallery".equals(key)
                || "save_downloads".equals(key)));
    }

    private static ArrayList<String> bottomKeys(
            ArrayList<Object[]> entries) {
        ArrayList<String> keys = new ArrayList<String>();
        if (entries != null) {
            for (Object[] entry : entries) {
                keys.add((String) entry[0]);
            }
        }
        return keys;
    }


    public static List applyToActionRow(List items) {
        if (items == null || items.size() < 2) {
            return null;
        }
        if (!modified()) {
            return null;
        }
        ArrayList<String>[] lists = lists(
            QuantaConfig.getString(ORDER_KEY, null),
            QuantaConfig.getString(BAR_KEY, null));
        ArrayList<String> saved = new ArrayList<String>(lists[1]);
        saved.addAll(lists[0]);
        ArrayList<Object[]> plan = plannedBottom;
        Object chat = plannedChat == null ? null : plannedChat.get();
        long age = plannedAt == 0 ? -1 : System.currentTimeMillis() - plannedAt;
        plannedChat = null;
        plannedBottom = null;
        plannedAt = 0;
        if (plan == null || chat == null || age < 0 || age > 5000
                || !isMessageActionRow(items)) {
            QuantaLog.i("QuantaHooks",
                "[context-menu] action row global plan unavailable age="
                + age + " plan=" + bottomKeys(plan)
                + " fallback=grouped-sort");
            return sortActionRow(items, saved) ? items : null;
        }
        HashMap<Integer, Boolean> candidateEnabled =
            new HashMap<Integer, Boolean>();
        try {
            for (Object item : items) {
                candidateEnabled.put(Integer.valueOf(actionIcon(item)),
                    Boolean.valueOf(actionEnabled(item)));
            }
        } catch (Throwable t) {
            QuantaLog.w("QuantaHooks",
                "[context-menu] action row candidate check failed cause=" + t);
            return sortActionRow(items, saved) ? items : null;
        }
        ArrayList<Object> replacement = new ArrayList<Object>();
        ArrayList<String> applied = new ArrayList<String>();
        ArrayList<String> dropped = new ArrayList<String>();
        for (Object[] entry : plan) {
            String key = (String) entry[0];
            int icon = entry[1] instanceof Number
                ? ((Number) entry[1]).intValue() : iconId(key);
            Boolean candidate = candidateEnabled.get(Integer.valueOf(icon));
            final boolean enabled = candidate == null
                || candidate.booleanValue();
            if (replacement.size() >= items.size()) {
                dropped.add(key);
                continue;
            }
            Object actionItem = items.get(replacement.size());
            final int option = ((Number) entry[3]).intValue();
            final WeakReference<Object> chatRef =
                new WeakReference<Object>(chat);
            try {
                setActionField(actionItem, "icon",
                    Integer.valueOf(icon));
                setActionField(actionItem, "enabled", Boolean.valueOf(enabled));
                setActionField(actionItem, "action",
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View view) {
                            if (!enabled) {
                                QuantaLog.w("QuantaHooks",
                                    "[context-menu] bottom action rejected disabled key="
                                    + key);
                                return;
                            }
                            invokeChatOption(chatRef.get(),
                                "processSelectedOption", option, key);
                        }
                    });
                final int longOption = "copy".equals(key)
                    || "copy_photo".equals(key) ? 22 : option;
                setActionField(actionItem, "longAction",
                    new View.OnLongClickListener() {
                        @Override
                        public boolean onLongClick(View view) {
                            if (!enabled) {
                                QuantaLog.w("QuantaHooks",
                                    "[context-menu] bottom action rejected disabled long key="
                                    + key);
                                return false;
                            }
                            Object result = invokeChatOption(chatRef.get(),
                                "handleContextMenuLongClick", longOption, key);
                            return Boolean.TRUE.equals(result);
                        }
                    });
            } catch (Throwable t) {
                QuantaLog.w("QuantaHooks",
                    "[context-menu] action row item failed key=" + key
                    + " cause=" + t);
                return replacement.isEmpty()
                    ? (sortActionRow(items, saved) ? items : null)
                    : replacement;
            }
            replacement.add(actionItem);
            applied.add(enabled ? key : key + "(disabled)");
        }
        if (replacement.isEmpty()) {
            QuantaLog.w("QuantaHooks",
                "[context-menu] action row global plan empty dropped="
                + dropped + " fallback=grouped-sort");
            return sortActionRow(items, saved) ? items : null;
        }
        QuantaLog.i("QuantaHooks",
            "[context-menu] action row global apply ok bottom=" + applied
            + " dropped=" + dropped + " age=" + age);
        return replacement;
    }

    private static boolean isMessageActionRow(List items) {
        if (items.size() != 6) {
            return false;
        }
        String[][] expected = {
            {"reply"}, {"delete"}, {"copy", "copy_photo"}, {"edit"},
            {"copy_link"}, {"forward"}
        };
        try {
            for (int i = 0; i < expected.length; i++) {
                int icon = actionIcon(items.get(i));
                boolean match = false;
                for (String key : expected[i]) {
                    if (icon != 0 && icon == iconId(key)) {
                        match = true;
                    }
                }
                if (!match) {
                    return false;
                }
            }
            return true;
        } catch (Throwable t) {
            QuantaLog.w("QuantaHooks",
                "[context-menu] action row signature failed cause=" + t);
            return false;
        }
    }

    private static int actionIcon(Object item) throws Exception {
        return item.getClass().getField("icon").getInt(item);
    }

    private static boolean actionEnabled(Object item) throws Exception {
        return item.getClass().getField("enabled").getBoolean(item);
    }

    private static void setActionField(Object item, String name,
            Object value) throws Exception {
        Field field = item.getClass().getField(name);
        field.setAccessible(true);
        field.set(item, value);
    }

    private static Object invokeChatOption(Object chat, String methodName,
            int option, String key) {
        QuantaLog.i("QuantaHooks",
            "[context-menu] bottom action tap key=" + key
            + " option=" + option + " method=" + methodName);
        if (chat == null) {
            QuantaLog.w("QuantaHooks",
                "[context-menu] bottom action rejected chat=null key=" + key);
            return null;
        }
        try {
            Method method = null;
            for (Class<?> c = chat.getClass(); c != null && method == null;
                    c = c.getSuperclass()) {
                try {
                    method = c.getDeclaredMethod(methodName, int.class);
                } catch (NoSuchMethodException ignored) {
                }
            }
            if (method == null) {
                throw new NoSuchMethodException(methodName);
            }
            method.setAccessible(true);
            Object result = method.invoke(chat, Integer.valueOf(option));
            QuantaLog.i("QuantaHooks",
                "[context-menu] bottom action ok key=" + key
                + " option=" + option + " method=" + methodName);
            return result;
        } catch (Throwable t) {
            QuantaLog.e("QuantaHooks",
                "[context-menu] bottom action failed key=" + key
                + " option=" + option + " method=" + methodName, t);
            return null;
        }
    }

    private static boolean sortActionRow(List items,
            ArrayList<String> saved) {
        final HashMap<String, Integer> rank = new HashMap<String, Integer>();
        for (int i = 0; i < saved.size(); i++) {
            rank.put(saved.get(i), Integer.valueOf(i));
        }
        final HashMap<Integer, String> keyByIcon =
            new HashMap<Integer, String>();
        for (String key : new String[]{"reply", "delete", "copy",
                "copy_photo", "edit", "copy_link", "forward"}) {
            int icon = iconId(key);
            if (icon != 0) {
                keyByIcon.put(Integer.valueOf(icon), key);
            }
        }
        ArrayList<Object> before = new ArrayList<Object>(items);
        try {
            java.util.Collections.sort(items,
                new java.util.Comparator<Object>() {
                    @Override
                    public int compare(Object left, Object right) {
                        return Integer.compare(actionRank(left, keyByIcon, rank),
                            actionRank(right, keyByIcon, rank));
                    }
                });
        } catch (Throwable t) {
            QuantaLog.w("QuantaHooks",
                "[context-menu] action row apply failed cause=" + t);
            return false;
        }
        boolean changed = !before.equals(items);
        QuantaLog.i("QuantaHooks",
            "[context-menu] action row apply ok changed=" + changed
            + " count=" + items.size());
        return changed;
    }

    private static int actionRank(Object item,
            HashMap<Integer, String> keyByIcon,
            HashMap<String, Integer> rank) {
        try {
            int icon = item.getClass().getField("icon").getInt(item);
            String key = keyByIcon.get(Integer.valueOf(icon));
            Integer value = key == null ? null : rank.get(key);
            return value == null ? Integer.MAX_VALUE : value.intValue();
        } catch (Throwable ignored) {
            return Integer.MAX_VALUE;
        }
    }
}
