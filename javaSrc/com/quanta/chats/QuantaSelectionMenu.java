package com.quanta.chats;

import com.quanta.core.QuantaConfig;

import android.content.Context;
import android.view.Menu;
import android.view.MenuItem;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;

public class QuantaSelectionMenu {
    public static final String ORDER_KEY = "selection_menu_order";
    public static final String HIDDEN_KEY = "selection_menu_hidden";

    private static final String[][] OPTIONS = {
        {"select_all", "selectAll", "selectAll", null, null, "Select all"},
        {"cut", "cut", "cut", null, null, "Cut"},
        {"quote", null, null, "menu_quote", "Quote", "Quote"},
        {"copy", "copy", "copy", null, null, "Copy"},
        {"spoiler", null, null, "menu_spoiler", "Spoiler", "Spoiler"},
        {"paste", "paste", "paste", null, null, "Paste"},
        {"paste_plain", "pasteAsPlainText", null, null, null, "Clipboard"},
        {"bold", null, null, "menu_bold", "Bold", "Bold"},
        {"italic", null, null, "menu_italic", "Italic", "Italic"},
        {"bold_italic", null, null, "menu_bold_italic", "BoldItalic", "Bold Italic"},
        {"mono", null, null, "menu_mono", "Mono", "Mono"},
        {"code", null, null, "menu_code", "CodeBlock", "Code"},
        {"strike", null, null, "menu_strike", "Strike", "Strikethrough"},
        {"underline", null, null, "menu_underline", "Underline", "Underline"},
        {"link", null, null, "menu_link", "CreateLink", "Create Link"},
        {"date", null, null, "menu_date", "FormattedDate", "Date"},
        {"regular", null, null, "menu_regular", "Regular", "Regular"},
        {"markdown", null, null, "menu_markdown", "DisableMarkdown", "Disable Markdown"}
    };

    private static final Map<String, Integer> idCache = new HashMap<String, Integer>();
    private static Map<Integer, String> keyById;

    private static String[] rowFor(String key) {
        for (String[] row : OPTIONS) {
            if (row[0].equals(key)) {
                return row;
            }
        }
        return null;
    }

    public static ArrayList<String> defaultVisibleList() {
        ArrayList<String> keys = new ArrayList<String>();
        for (String[] row : OPTIONS) {
            keys.add(row[0]);
        }
        return keys;
    }

    public static int resolveId(String key) {
        Integer cached = idCache.get(key);
        if (cached != null) {
            return cached.intValue();
        }
        int id = 0;
        String[] row = rowFor(key);
        if (row != null) {
            try {
                if (row[1] != null) {
                    Class<?> rId = Class.forName("android.R$id");
                    id = rId.getField(row[1]).getInt(null);
                } else if (row[3] != null) {
                    Class<?> rId = Class.forName("org.telegram.messenger.R$id");
                    id = rId.getField(row[3]).getInt(null);
                }
            } catch (Throwable ignored) {
            }
        }
        idCache.put(key, Integer.valueOf(id));
        return id;
    }

    public static String keyForId(int id) {
        if (keyById == null) {
            keyById = new HashMap<Integer, String>();
            for (String[] row : OPTIONS) {
                int resolved = resolveId(row[0]);
                if (resolved != 0) {
                    keyById.put(Integer.valueOf(resolved), row[0]);
                }
            }
        }
        return keyById.get(Integer.valueOf(id));
    }

    public static String label(Context context, String key) {
        String[] row = rowFor(key);
        if (row == null) {
            return key;
        }
        if (row[2] != null) {
            try {
                Class<?> rString = Class.forName("android.R$string");
                int resId = rString.getField(row[2]).getInt(null);
                if (context != null) {
                    return context.getString(resId);
                }
            } catch (Throwable ignored) {
            }
        }
        if (row[4] != null) {
            try {
                Class<?> localeController = Class.forName("org.telegram.messenger.LocaleController");
                Method getString = localeController.getMethod("getString", String.class, int.class);
                Object instance = localeController.getMethod("getInstance").invoke(null);
                Class<?> rString = Class.forName("org.telegram.messenger.R$string");
                int resId = rString.getField(row[4]).getInt(null);
                Object text = getString.invoke(instance, row[4], Integer.valueOf(resId));
                if (text != null) {
                    return String.valueOf(text);
                }
            } catch (Throwable ignored) {
            }
        }
        return row[5];
    }

    private static ArrayList<String> parseList(String json) {
        if (json == null || json.isEmpty()) {
            return null;
        }
        try {
            JSONArray array = new JSONArray(json);
            ArrayList<String> keys = new ArrayList<String>();
            for (int i = 0; i < array.length(); i++) {
                String key = array.optString(i, null);
                if (key != null && rowFor(key) != null) {
                    keys.add(key);
                }
            }
            return keys;
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static ArrayList<String> readSavedList(String key) {
        return parseList(QuantaConfig.getString(key, null));
    }

    private static long modifiedGeneration = -1;
    private static boolean modifiedCache;

    public static boolean modified() {
        long generation = QuantaConfig.generation();
        if (generation == modifiedGeneration) {
            return modifiedCache;
        }
        ArrayList<String> visible = readSavedList(ORDER_KEY);
        ArrayList<String> hidden = readSavedList(HIDDEN_KEY);
        modifiedCache = (visible != null
                && !visible.equals(defaultVisibleList()))
            || (hidden != null && !hidden.isEmpty());
        modifiedGeneration = generation;
        return modifiedCache;
    }

    public static ArrayList<String> visibleKeys(JSONObject store) {
        ArrayList<String> keys = parseList(store.optString(ORDER_KEY, null));
        return keys != null ? keys : defaultVisibleList();
    }

    public static ArrayList<String> hiddenKeys(JSONObject store) {
        ArrayList<String> keys = parseList(store.optString(HIDDEN_KEY, null));
        return keys != null ? keys : new ArrayList<String>();
    }

    public static boolean applyToMenu(Menu menu) {
        if (menu == null) {
            return false;
        }
        ArrayList<String> visible = readSavedList(ORDER_KEY);
        ArrayList<String> hidden = readSavedList(HIDDEN_KEY);
        if (visible == null && hidden == null) {
            return false;
        }
        if (visible == null) {
            visible = defaultVisibleList();
        }
        if (hidden == null) {
            hidden = new ArrayList<String>();
        }
        int count = menu.size();
        ArrayList<MenuItem> current = new ArrayList<MenuItem>();
        for (int i = 0; i < count; i++) {
            MenuItem item = menu.getItem(i);
            if (item == null) {
                return false;
            }
            if (item.getSubMenu() != null) {
                return false;
            }
            current.add(item);
        }
        HashMap<Integer, MenuItem> byId = new HashMap<Integer, MenuItem>();
        for (MenuItem item : current) {
            byId.put(Integer.valueOf(item.getItemId()), item);
        }
        HashSet<Integer> hiddenIds = new HashSet<Integer>();
        for (String key : hidden) {
            int id = resolveId(key);
            if (id != 0) {
                hiddenIds.add(Integer.valueOf(id));
            }
        }
        ArrayList<Integer> desired = new ArrayList<Integer>();
        for (String key : visible) {
            int id = resolveId(key);
            if (id != 0 && byId.containsKey(Integer.valueOf(id))
                && !hiddenIds.contains(Integer.valueOf(id))) {
                desired.add(Integer.valueOf(id));
            }
        }
        for (MenuItem item : current) {
            Integer id = Integer.valueOf(item.getItemId());
            if (!desired.contains(id) && !hiddenIds.contains(id)) {
                desired.add(id);
            }
        }
        ArrayList<Integer> currentIds = new ArrayList<Integer>();
        for (MenuItem item : current) {
            currentIds.add(Integer.valueOf(item.getItemId()));
        }
        if (currentIds.equals(desired)) {
            return false;
        }
        ArrayList<Object[]> snapshot = new ArrayList<Object[]>();
        for (MenuItem item : current) {
            snapshot.add(new Object[]{Integer.valueOf(item.getGroupId()),
                Integer.valueOf(item.getItemId()), item.getTitle(), item.getIcon(),
                Boolean.valueOf(item.isEnabled()), Boolean.valueOf(item.isVisible())});
        }
        for (MenuItem item : current) {
            menu.removeItem(item.getItemId());
        }
        int order = 0;
        for (Integer id : desired) {
            Object[] row = null;
            for (Object[] candidate : snapshot) {
                if (candidate[1].equals(id)) {
                    row = candidate;
                    break;
                }
            }
            if (row == null) {
                continue;
            }
            MenuItem added = menu.add(((Integer) row[0]).intValue(), id.intValue(),
                order++, (CharSequence) row[2]);
            if (row[3] != null) {
                added.setIcon((android.graphics.drawable.Drawable) row[3]);
            }
            added.setEnabled(((Boolean) row[4]).booleanValue());
            added.setVisible(((Boolean) row[5]).booleanValue());
        }
        return true;
    }
}
