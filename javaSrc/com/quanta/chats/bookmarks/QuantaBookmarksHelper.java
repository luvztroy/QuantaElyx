package com.quanta.chats.bookmarks;

import com.quanta.core.QuantaLog;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import org.telegram.messenger.ApplicationLoader;

public class QuantaBookmarksHelper {
    private static final String TAG = "QuantaBookmarks";
    public static final String KEY_PREFIX = "quanta_bookmarks_";
    public static final int MAX_PER_CHAT = 30;

    private static ConcurrentHashMap<String, int[]> cache = new ConcurrentHashMap<>();
    private static SharedPreferences prefs;

    public static int resId(String tag, String kind, String name) {
        try {
            Context ctx = ApplicationLoader.applicationContext;
            if (ctx == null) return 0;
            return ctx.getResources().getIdentifier(name, kind, ctx.getPackageName());
        } catch (Throwable t) {
            QuantaLog.d(tag, "resId: caught Throwable", t);
            return 0;
        }
    }

    public static void clearCache() {
        int count = cache.size();
        cache.clear();
        prefs = null;
        QuantaLog.i(TAG, "[memory] bookmarks cache cleared count=" + count);
    }

    private static void putCache(String key, int[] ids) {
        if (!cache.containsKey(key) && cache.size() >= 200) {
            int count = cache.size();
            cache.clear();
            QuantaLog.i(TAG, "[memory] bookmarks cache cap cleared count=" + count);
        }
        cache.put(key, ids);
    }

    public static void init(Context context) {
        try {
            if (prefs == null) {
                prefs = context.getApplicationContext().getSharedPreferences("quanta_bookmarks", Context.MODE_PRIVATE);
                QuantaLog.i(TAG, "initialized");
            }
        } catch (Exception e) {
            QuantaLog.e(TAG, "init: " + e);
        }
    }

    private static String key(int accountId, long dialogId) {
        return KEY_PREFIX + accountId + "_" + dialogId;
    }

    private static int[] getIds(String k) {
        int[] cached = cache.get(k);
        if (cached != null) return cached;
        try {
            String raw = prefs != null ? prefs.getString(k, null) : null;
            if (raw == null || raw.isEmpty()) {
                return new int[0];
            }
            ArrayList<Integer> result = new ArrayList<>(MAX_PER_CHAT);
            HashSet<Integer> seen = new HashSet<>(MAX_PER_CHAT);
            for (String part : raw.split(",")) {
                try {
                    int id = Integer.parseInt(part.trim());
                    if (id != 0 && seen.add(id)) {
                        result.add(id);
                    }
                } catch (NumberFormatException e) {
                    com.quanta.core.QuantaLog.e("QuantaBookmarksHelper", "getIds: caught NumberFormatException", e);}
            }
            int start = Math.max(0, result.size() - MAX_PER_CHAT);
            int[] ids = new int[result.size() - start];
            for (int i = 0; i < ids.length; i++) ids[i] = result.get(start + i);
            if (ids.length > 0) {
                putCache(k, ids);
            }
            return ids;
        } catch (Exception e) {
            com.quanta.core.QuantaLog.e("QuantaBookmarksHelper", "getIds: caught Exception", e);
            return new int[0];
        }
    }

    private static void persist(String k, List<Integer> ids) {
        try {
            if (ids.isEmpty()) {
                if (prefs != null) prefs.edit().remove(k).apply();
                cache.remove(k);
                return;
            }
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < ids.size(); i++) {
                if (i > 0) sb.append(",");
                sb.append(ids.get(i));
            }
            if (prefs != null) prefs.edit().putString(k, sb.toString()).apply();
            int[] arr = new int[ids.size()];
            for (int i = 0; i < ids.size(); i++) arr[i] = ids.get(i);
            putCache(k, arr);
        } catch (Exception e) {
            QuantaLog.e(TAG, "persist: " + e);
        }
    }

    public static int[] getBookmarkedMessageIds(int accountId, long dialogId) {
        try {
            return getIds(key(accountId, dialogId)).clone();
        } catch (Exception e) {
            com.quanta.core.QuantaLog.e("QuantaBookmarksHelper", "getBookmarkedMessageIds: caught Exception", e);
            return new int[0];
        }
    }

    private static ArrayList<Integer> dedup(int[] messageIds) {
        ArrayList<Integer> ids = new ArrayList<>();
        HashSet<Integer> seen = new HashSet<>();
        for (int id : messageIds) {
            if (id != 0 && seen.add(id)) ids.add(id);
        }
        return ids;
    }

    public static int toggleBookmarks(int accountId, long dialogId, int[] messageIds) {
        try {
            ArrayList<Integer> ids = dedup(messageIds);
            if (ids.isEmpty()) return 1; // REMOVED

            String k = key(accountId, dialogId);
            int[] currentArr = getIds(k);
            ArrayList<Integer> current = new ArrayList<>();
            for (int id : currentArr) current.add(id);
            HashSet<Integer> currentSet = new HashSet<>(current);

            boolean allBookmarked = true;
            for (int id : ids) {
                if (!currentSet.contains(id)) { allBookmarked = false; break; }
            }
            if (allBookmarked) {
                current.removeAll(ids);
                persist(k, current);
                return 1; // REMOVED
            }
            int missingCount = 0;
            for (int id : ids) {
                if (!currentSet.contains(id)) missingCount++;
            }
            if (current.size() + missingCount > MAX_PER_CHAT) {
                return 2; // LIMIT_REACHED
            }
            for (int id : ids) {
                if (currentSet.add(id)) current.add(id);
            }
            persist(k, current);
            return 0; // ADDED
        } catch (Exception e) {
            QuantaLog.e(TAG, "toggleBookmarks: " + e);
            return 1;
        }
    }

    public static boolean removeBookmarks(int accountId, long dialogId, int[] messageIds) {
        try {
            ArrayList<Integer> ids = dedup(messageIds);
            if (ids.isEmpty()) return false;
            String k = key(accountId, dialogId);
            int[] currentArr = getIds(k);
            ArrayList<Integer> current = new ArrayList<>();
            for (int id : currentArr) current.add(id);
            boolean removed = current.removeAll(ids);
            if (removed) persist(k, current);
            return removed;
        } catch (Exception e) {
            com.quanta.core.QuantaLog.e("QuantaBookmarksHelper", "removeBookmarks: caught Exception", e);
            return false;
        }
    }

}
