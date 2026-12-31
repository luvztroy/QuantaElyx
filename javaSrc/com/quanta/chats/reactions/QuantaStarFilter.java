package com.quanta.chats.reactions;

import com.quanta.core.QuantaLog;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

public class QuantaStarFilter {
    private static final String TAG = "QuantaStarFilter";
    private static boolean enabled = false;
    private static Field visibleReactionsListField = null;
    private static Field hasStarField = null;
    private static Field innerItemReactionField = null;
    private static Field visibleReactionIsStarField = null;
    private static Field itemsField = null;
    private static Field paidReactionField = null;
    private static Field listAdapterField = null;
    private static Method notifyMethod = null;

    public static void setEnabled(boolean value) {
        enabled = value;
    }

    public static boolean isEnabled() {
        return enabled;
    }

    private static Field declaredField(Class<?> type, String name) throws NoSuchFieldException {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            try {
                Field field = c.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException ignored) {
            }
        }
        throw new NoSuchFieldException(name);
    }

    private static boolean isStarVisibleReaction(Object visibleReaction) {
        if (visibleReaction == null) return false;
        try {
            if (visibleReactionIsStarField == null) {
                visibleReactionIsStarField = visibleReaction.getClass().getField("isStar");
            }
            return visibleReactionIsStarField.getBoolean(visibleReaction);
        } catch (Exception e) {
            com.quanta.core.QuantaLog.e("QuantaStarFilter", "isStarVisibleReaction: caught Exception", e);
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
            com.quanta.core.QuantaLog.e("QuantaStarFilter", "getInnerItemReaction: caught Exception", e);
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
            if (itemsField == null) {
                itemsField = container.getClass().getField("items");
            }
            Object itemsObj = itemsField.get(container);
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
                    itemsField.set(container, filtered);
                    try {
                        if (listAdapterField == null) {
                            listAdapterField = declaredField(
                                container.getClass(), "listAdapter");
                        }
                        Object listAdapter = listAdapterField.get(container);
                        if (listAdapter != null) {
                            if (notifyMethod == null) {
                                notifyMethod = listAdapter.getClass()
                                    .getMethod("notifyDataSetChanged");
                                notifyMethod.setAccessible(true);
                            }
                            notifyMethod.invoke(listAdapter);
                        }
                    } catch (Exception ignored) {
                        com.quanta.core.QuantaLog.e("QuantaStarFilter", "filterContainer: caught Exception", ignored);}
                }
            }
        } catch (Exception e) {
            QuantaLog.e(TAG, "filterContainer items: " + e);
        }
        try {
            if (visibleReactionsListField == null) {
                visibleReactionsListField = declaredField(container.getClass(), "visibleReactionsList");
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
            QuantaLog.e(TAG, "filterContainer visibleReactionsList: " + e);
        }
    }

    private static boolean isPaidReaction(Object rc) {
        try {
            if (rc == null) return false;
            if (paidReactionField == null) {
                paidReactionField = rc.getClass().getField("reaction");
            }
            Object reaction = paidReactionField.get(rc);
            return reaction != null && reaction.getClass().getName().contains("TL_reactionPaid");
        } catch (Exception ignored) {
            com.quanta.core.QuantaLog.e("QuantaStarFilter", "isPaidReaction: caught Exception", ignored);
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
                com.quanta.core.QuantaLog.e("QuantaStarFilter", "filterReactionCounts: caught Exception", ignored);
                filtered.add(results.get(i));
            }
        }
        return filtered;
    }

    public static void clearHasStar(Object container) {
        if (!enabled || container == null) return;
        try {
            if (hasStarField == null) {
                hasStarField = declaredField(container.getClass(), "hasStar");
            }
            hasStarField.setBoolean(container, false);
        } catch (Exception e) {
            QuantaLog.e(TAG, "clearHasStar: " + e);
        }
    }
}
