package com.quanta.reactions;

import android.util.Log;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

public class QuantaStarFilter {
    private static final String TAG = "QuantaStarFilter";
    private static boolean enabled = false;
    private static Field visibleReactionsListField = null;
    private static Field hasStarField = null;
    private static Field innerItemReactionField = null;
    private static Field visibleReactionIsStarField = null;

    public static void setEnabled(boolean value) {
        enabled = value;
    }

    public static boolean isEnabled() {
        return enabled;
    }

    private static boolean isStarVisibleReaction(Object visibleReaction) {
        if (visibleReaction == null) return false;
        try {
            if (visibleReactionIsStarField == null) {
                visibleReactionIsStarField = visibleReaction.getClass().getField("isStar");
            }
            return visibleReactionIsStarField.getBoolean(visibleReaction);
        } catch (Exception e) {
            return false;
        }
    }

    private static Object getInnerItemReaction(Object innerItem) {
        if (innerItem == null) return null;
        try {
            if (innerItemReactionField == null) {
                innerItemReactionField = innerItem.getClass().getDeclaredField("reaction");
                innerItemReactionField.setAccessible(true);
            }
            return innerItemReactionField.get(innerItem);
        } catch (Exception e) {
            return null;
        }
    }

    public static List filterVisibleReactions(List reactions) {
        if (!enabled || reactions == null || reactions.isEmpty()) return reactions;
        boolean hasStar = false;
        for (int i = 0; i < reactions.size(); i++) {
            if (isStarVisibleReaction(reactions.get(i))) {
                hasStar = true;
                break;
            }
        }
        if (!hasStar) return reactions;
        List filtered = new ArrayList(reactions.size());
        for (int i = 0; i < reactions.size(); i++) {
            Object r = reactions.get(i);
            if (!isStarVisibleReaction(r)) filtered.add(r);
        }
        return filtered;
    }

    public static void filterContainer(Object container) {
        if (!enabled || container == null) return;
        try {
            Object itemsObj = container.getClass().getField("items").get(container);
            if (itemsObj instanceof List) {
                List items = (List) itemsObj;
                boolean hasStar = false;
                for (int i = 0; i < items.size(); i++) {
                    Object reaction = getInnerItemReaction(items.get(i));
                    if (isStarVisibleReaction(reaction)) {
                        hasStar = true;
                        break;
                    }
                }
                if (hasStar) {
                    List filtered = new ArrayList(items.size());
                    for (int i = 0; i < items.size(); i++) {
                        Object item = items.get(i);
                        Object reaction = getInnerItemReaction(item);
                        if (!isStarVisibleReaction(reaction)) filtered.add(item);
                    }
                    container.getClass().getField("items").set(container, filtered);
                    try {
                        container.getClass().getMethod("notifyDataSetChanged").invoke(container);
                    } catch (Exception ignored) {}
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "filterContainer items: " + e);
        }
        try {
            if (visibleReactionsListField == null) {
                visibleReactionsListField = container.getClass().getDeclaredField("visibleReactionsList");
                visibleReactionsListField.setAccessible(true);
            }
            Object vrObj = visibleReactionsListField.get(container);
            if (vrObj instanceof List) {
                List vr = (List) vrObj;
                List filtered = filterVisibleReactions(vr);
                if (filtered != vr) {
                    visibleReactionsListField.set(container, new ArrayList(filtered));
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "filterContainer visibleReactionsList: " + e);
        }
    }

    private static boolean isPaidReaction(Object rc) {
        try {
            if (rc == null) return false;
            Object reaction = rc.getClass().getField("reaction").get(rc);
            return reaction != null && reaction.getClass().getName().contains("TL_reactionPaid");
        } catch (Exception ignored) {
            return false;
        }
    }

    public static List filterReactionCounts(List results) {
        if (!enabled || results == null || results.isEmpty()) return results;
        boolean hasStar = false;
        for (int i = 0; i < results.size(); i++) {
            if (isPaidReaction(results.get(i))) {
                hasStar = true;
                break;
            }
        }
        if (!hasStar) return results;
        List filtered = new ArrayList(results.size());
        for (int i = 0; i < results.size(); i++) {
            try {
                if (!isPaidReaction(results.get(i))) filtered.add(results.get(i));
            } catch (Exception ignored) {
                filtered.add(results.get(i));
            }
        }
        return filtered;
    }

    public static void clearHasStar(Object container) {
        if (!enabled || container == null) return;
        try {
            if (hasStarField == null) {
                hasStarField = container.getClass().getDeclaredField("hasStar");
                hasStarField.setAccessible(true);
            }
            hasStarField.setBoolean(container, false);
        } catch (Exception e) {
            Log.e(TAG, "clearHasStar: " + e);
        }
    }
}
