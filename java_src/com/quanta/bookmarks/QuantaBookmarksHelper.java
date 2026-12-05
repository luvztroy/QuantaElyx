package com.quanta.bookmarks;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

public class QuantaBookmarksHelper {
    private static final String TAG = "QuantaBookmarks";
    public static final String KEY_PREFIX = "quanta_bookmarks_";
    public static final int MAX_PER_CHAT = 30;

    private static ConcurrentHashMap<String, int[]> cache = new ConcurrentHashMap<>();
    private static SharedPreferences prefs;

    public static void init(Context context) {
        try {
            if (prefs == null) {
                prefs = context.getApplicationContext().getSharedPreferences("quanta_bookmarks", Context.MODE_PRIVATE);
                Log.i(TAG, "initialized");
            }
        } catch (Exception e) {
            Log.e(TAG, "init: " + e);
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
                int[] empty = new int[0];
                cache.put(k, empty);
                return empty;
            }
            ArrayList<Integer> result = new ArrayList<>(MAX_PER_CHAT);
            HashSet<Integer> seen = new HashSet<>(MAX_PER_CHAT);
            for (String part : raw.split(",")) {
                try {
                    int id = Integer.parseInt(part.trim());
                    if (id != 0 && seen.add(id)) {
                        result.add(id);
                    }
                } catch (NumberFormatException e) {}
            }
            int[] ids;
            if (result.size() <= MAX_PER_CHAT) {
                ids = new int[result.size()];
                for (int i = 0; i < result.size(); i++) ids[i] = result.get(i);
            } else {
                ids = new int[MAX_PER_CHAT];
                int start = result.size() - MAX_PER_CHAT;
                for (int i = 0; i < MAX_PER_CHAT; i++) ids[i] = result.get(start + i);
            }
            cache.put(k, ids);
            return ids;
        } catch (Exception e) {
            return new int[0];
        }
    }

    private static void persist(String k, List<Integer> ids) {
        try {
            if (ids.isEmpty()) {
                if (prefs != null) prefs.edit().remove(k).apply();
                cache.put(k, new int[0]);
                return;
            }
            LinkedHashMap<Integer, Boolean> distinct = new LinkedHashMap<>();
            for (int id : ids) distinct.put(id, true);
            ArrayList<Integer> normalized = new ArrayList<>(distinct.keySet());
            if (normalized.size() > MAX_PER_CHAT) {
                normalized = new ArrayList<>(normalized.subList(normalized.size() - MAX_PER_CHAT, normalized.size()));
            }
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < normalized.size(); i++) {
                if (i > 0) sb.append(",");
                sb.append(normalized.get(i));
            }
            if (prefs != null) prefs.edit().putString(k, sb.toString()).apply();
            int[] arr = new int[normalized.size()];
            for (int i = 0; i < normalized.size(); i++) arr[i] = normalized.get(i);
            cache.put(k, arr);
        } catch (Exception e) {
            Log.e(TAG, "persist: " + e);
        }
    }

    public static boolean isBookmarked(int accountId, long dialogId, int messageId) {
        if (messageId == 0) return false;
        try {
            int[] ids = getIds(key(accountId, dialogId));
            for (int id : ids) {
                if (id == messageId) return true;
            }
        } catch (Exception e) {
        }
        return false;
    }

    public static int[] getBookmarkedMessageIds(int accountId, long dialogId) {
        try {
            return getIds(key(accountId, dialogId)).clone();
        } catch (Exception e) {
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
            Log.e(TAG, "toggleBookmarks: " + e);
            return 1;
        }
    }

    public static boolean removeBookmark(int accountId, long dialogId, int messageId) {
        return removeBookmarks(accountId, dialogId, new int[]{messageId});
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
            return false;
        }
    }

}
