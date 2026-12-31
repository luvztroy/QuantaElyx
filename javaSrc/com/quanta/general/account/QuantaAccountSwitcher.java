package com.quanta.general.account;

import com.quanta.core.QuantaClient;
import com.quanta.core.QuantaLog;
import com.quanta.core.QuantaStrings;


import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class QuantaAccountSwitcher {
    private static long dialogId;
    private static long targetUserId;
    private static Object targetUser;
    private static boolean hasChatInfo;
    private static final Map<Long, Integer> userToAccount = new HashMap<>();
    private static Object popup;
    private static final Map<Long, Integer> chatViewAccounts = new HashMap<>();

    public static boolean shouldBlockSetDefaultSendAs() {
        return hasChatInfo;
    }

    public static void reset() {
        hasChatInfo = false;
        targetUser = null;
        userToAccount.clear();
        chatViewAccounts.clear();
        if (popup != null) {
            try {
                popup.getClass().getMethod("dismiss").invoke(popup);
            } catch (Exception ignored) {
                com.quanta.core.QuantaLog.e("QuantaAccountSwitcher", "reset: caught Exception", ignored);}
            popup = null;
        }
    }

    private static Object getField(Object obj, String name) {
        Class<?> c = obj.getClass();
        while (c != null) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(obj);
            } catch (NoSuchFieldException missing) {
            } catch (Exception ignored) {
                com.quanta.core.QuantaLog.w("QuantaAccountSwitcher", "getField: caught Exception", ignored);}
            c = c.getSuperclass();
        }
        return null;
    }

    private static void setField(Object obj, String name, Object value) {
        Class<?> c = obj.getClass();
        while (c != null) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                f.set(obj, value);
                return;
            } catch (NoSuchFieldException missing) {
            } catch (Exception ignored) {
                com.quanta.core.QuantaLog.w("QuantaAccountSwitcher", "setField: caught Exception", ignored);}
            c = c.getSuperclass();
        }
    }

    private static Object call(Object obj, String name, Class<?>[] types, Object[] args) {
        try {
            Method m = obj.getClass().getMethod(name, types);
            m.setAccessible(true);
            return m.invoke(obj, args);
        } catch (Exception e) {
            com.quanta.core.QuantaLog.e("QuantaAccountSwitcher", "call: caught Exception", e);
            return null;
        }
    }

    private static Class<?> cls(String name) {
        try {
            return Class.forName(name);
        } catch (Exception e) {
            com.quanta.core.QuantaLog.e("QuantaAccountSwitcher", "cls: caught Exception", e);
            return null;
        }
    }

    public static List<long[]> getAccounts() {
        List<long[]> result = new ArrayList<>();
        try {
            Class<?> userConfigClass = cls("org.telegram.messenger.UserConfig");
            Method getInstance = userConfigClass.getDeclaredMethod("getInstance", int.class);
            getInstance.setAccessible(true);
            Method isActivated = userConfigClass.getDeclaredMethod("isClientActivated");
            isActivated.setAccessible(true);
            Method getUser = userConfigClass.getDeclaredMethod("getCurrentUser");
            getUser.setAccessible(true);
            for (int i = 0; i < 16; i++) {
                Object cfg = getInstance.invoke(null, i);
                if (cfg == null) continue;
                Boolean activated = (Boolean) isActivated.invoke(cfg);
                if (activated == null || !activated) continue;
                Object user = getUser.invoke(cfg);
                if (user == null) continue;
                Field idField = user.getClass().getField("id");
                long uid = idField.getLong(user);
                result.add(new long[]{i, uid});
            }
        } catch (Exception ignored) {
            com.quanta.core.QuantaLog.e("QuantaAccountSwitcher", "getAccounts: caught Exception", ignored);}
        return result;
    }

    private static Object getUserById(long uid) {
        try {
            Class<?> userConfigClass = cls("org.telegram.messenger.UserConfig");
            Method getInstance = userConfigClass.getDeclaredMethod("getInstance", int.class);
            getInstance.setAccessible(true);
            Method getUser = userConfigClass.getDeclaredMethod("getCurrentUser");
            getUser.setAccessible(true);
            for (int i = 0; i < 16; i++) {
                Object cfg = getInstance.invoke(null, i);
                if (cfg == null) continue;
                Object user = getUser.invoke(cfg);
                if (user == null) continue;
                Field idField = user.getClass().getField("id");
                if (idField.getLong(user) == uid) return user;
            }
        } catch (Exception ignored) {
            com.quanta.core.QuantaLog.e("QuantaAccountSwitcher", "getUserById: caught Exception", ignored);}
        return null;
    }

    private static int getSelectedAccount() {
        try {
            Class<?> userConfigClass = cls("org.telegram.messenger.UserConfig");
            Field f = userConfigClass.getField("selectedAccount");
            return f.getInt(null);
        } catch (Exception e) {
            com.quanta.core.QuantaLog.e("QuantaAccountSwitcher", "getSelectedAccount: caught Exception", e);
            return 0;
        }
    }

    public static void setupForPrivateChat(Object enterView) {
        try {
            Object pf = getField(enterView, "parentFragment");
            if (pf == null) return;
            Object cu = getField(pf, "currentUser");
            if (cu == null) return;
            Field botField = cu.getClass().getField("bot");
            boolean isBot = botField.getBoolean(cu);
            if (isBot) return;
            Class<?> userConfigClass = cls("org.telegram.messenger.UserConfig");
            Method getInstance = userConfigClass.getDeclaredMethod("getInstance", int.class);
            getInstance.setAccessible(true);
            int selected = getSelectedAccount();
            Field cuIdField = cu.getClass().getField("id");
            long cuId = cuIdField.getLong(cu);
            List<long[]> accounts = getAccounts();
            Object ssv = getField(enterView, "senderSelectView");
            if (ssv != null) {
                Method getDialogId = pf.getClass().getMethod("getDialogId");
                long did = (Long) getDialogId.invoke(pf);
                Object fragAccount = getField(pf, "currentAccount");
                int viewAccount = selected;
                if (fragAccount != null) {
                    viewAccount = (Integer) fragAccount;
                } else if (chatViewAccounts.containsKey(did)) {
                    viewAccount = chatViewAccounts.get(did);
                }
                Object viewCfg = getInstance.invoke(null, viewAccount);
                Method getUser = userConfigClass.getDeclaredMethod("getCurrentUser");
                getUser.setAccessible(true);
                Object viewUser = getUser.invoke(viewCfg);
                if (viewUser != null) {
                    call(ssv, "setAvatar", new Class[]{cls("org.telegram.tgnet.TLObject")}, new Object[]{viewUser});
                }
            }
            Method getDialogId = pf.getClass().getMethod("getDialogId");
            dialogId = (Long) getDialogId.invoke(pf);
            targetUserId = cuId;
            targetUser = cu;
            hasChatInfo = true;
            userToAccount.clear();
            for (long[] acc : accounts) {
                userToAccount.put(acc[1], (int) acc[0]);
            }
            if (ssv == null) {
                Object ctx = call(enterView, "getContext", new Class[]{}, new Object[]{});
                Class<?> ssvClass = cls("org.telegram.ui.Components.SenderSelectView");
                Constructor<?> ctor = ssvClass.getConstructor(cls("android.content.Context"));
                Object newSsv = ctor.newInstance(ctx);
                call(newSsv, "setVisibility", new Class[]{int.class}, new Object[]{0});
                Object container = getField(enterView, "messageEditTextContainer");
                if (container != null) {
                    Class<?> lhClass = cls("org.telegram.ui.Components.LayoutHelper");
                    Method createFrame = lhClass.getDeclaredMethod("createFrame", int.class, float.class, int.class, float.class, float.class, float.class, float.class);
                    createFrame.setAccessible(true);
                    Class<?> gravityClass = cls("android.view.Gravity");
                    int bottom = gravityClass.getField("BOTTOM").getInt(null);
                    int left = gravityClass.getField("LEFT").getInt(null);
                    Object lp = createFrame.invoke(null, 32, 32f, bottom | left, 8f, 8f, 8f, 8f);
                    call(container, "addView", new Class[]{cls("android.view.View"), cls("android.view.ViewGroup$LayoutParams")}, new Object[]{newSsv, lp});
                    setField(enterView, "senderSelectView", newSsv);
                    try {
                        Object myCfg2 = getInstance.invoke(null, selected);
                        Method getUser2 = userConfigClass.getDeclaredMethod("getCurrentUser");
                        getUser2.setAccessible(true);
                        Object myUser = getUser2.invoke(myCfg2);
                        if (myUser != null) {
                            call(newSsv, "setAvatar", new Class[]{cls("org.telegram.tgnet.TLObject")}, new Object[]{myUser});
                        }
                    } catch (Exception ignored2) {
                        com.quanta.core.QuantaLog.e("QuantaAccountSwitcher", "setupForPrivateChat: caught Exception", ignored2);}
                    final Object evFinal = enterView;
                    final Object pfFinal = pf;
                    final Object anchorFinal = newSsv;
                    Object listener = Proxy.newProxyInstance(
                        enterView.getClass().getClassLoader(),
                        new Class[]{cls("android.view.View$OnClickListener")},
                        (proxy, method, args) -> {
                            Object objectResult = com.quanta.core.QuantaClient.proxyObjectMethod(proxy, method, args);
                            if (objectResult != com.quanta.core.QuantaClient.proxyUnhandled) return objectResult;
                            if (method.getName().equals("onClick")) {
                                showPopup(evFinal, pfFinal, anchorFinal);
                            }
                            return com.quanta.core.QuantaClient.proxyDefault(method);
                        });
                    call(newSsv, "setOnClickListener", new Class[]{cls("android.view.View$OnClickListener")}, new Object[]{listener});
                }
            }
        } catch (Exception ignored) {
            com.quanta.core.QuantaLog.e("QuantaAccountSwitcher", "setupForPrivateChat: caught Exception", ignored);}
    }

    public static void showPopup(Object enterView, Object parentFragment, Object anchorView) {
        try {
            try {
                Class<?> hapticClass = cls("android.view.HapticFeedbackConstants");
                int tap = hapticClass.getField("KEYBOARD_TAP").getInt(null);
                int ignore = hapticClass.getField("FLAG_IGNORE_GLOBAL_SETTING").getInt(null);
                call(anchorView, "performHapticFeedback", new Class[]{int.class, int.class}, new Object[]{tap, ignore});
            } catch (Exception ignored) {
                com.quanta.core.QuantaLog.e("QuantaAccountSwitcher", "showPopup: caught Exception", ignored);}
            Object ctx = call(enterView, "getContext", new Class[]{}, new Object[]{});
            Class<?> themeClass = cls("org.telegram.ui.ActionBar.Theme");
            Method themeGetColor = themeClass.getDeclaredMethod("getColor", int.class);
            themeGetColor.setAccessible(true);
            int selected = getSelectedAccount();
            Class<?> frameLayoutClass = cls("android.widget.FrameLayout");
            Constructor<?> flCtor = frameLayoutClass.getConstructor(cls("android.content.Context"));
            Object container = flCtor.newInstance(ctx);
            Class<?> lhClass = cls("org.telegram.ui.Components.LayoutHelper");
            Method createFrame2 = null;
            for (Method m : lhClass.getDeclaredMethods()) {
                if (m.getName().equals("createFrame") && m.getParameterTypes().length == 2) {
                    createFrame2 = m;
                    break;
                }
            }
            createFrame2.setAccessible(true);
            Object lpWrap = createFrame2.invoke(null, -2, -2f);
            call(container, "setLayoutParams", new Class[]{cls("android.view.ViewGroup$LayoutParams")}, new Object[]{lpWrap});
            Class<?> rClass = cls("org.telegram.messenger.R$drawable");
            int popupBgRes = rClass.getField("popup_fixed_alert4").getInt(null);
            Object resources = call(ctx, "getResources", new Class[]{}, new Object[]{});
            Object bg = call(resources, "getDrawable", new Class[]{int.class}, new Object[]{popupBgRes});
            bg = call(bg, "mutate", new Class[]{}, new Object[]{});
            int submenuBgKey = themeClass.getField("key_actionBarDefaultSubmenuBackground").getInt(null);
            int submenuBgColor = (Integer) themeGetColor.invoke(null, submenuBgKey);
            Class<?> pdcfClass = cls("android.graphics.PorterDuffColorFilter");
            Class<?> pdModeClass = cls("android.graphics.PorterDuff$Mode");
            Object multiply = pdModeClass.getField("MULTIPLY").get(null);
            Constructor<?> pdcfCtor = pdcfClass.getConstructor(int.class, pdModeClass);
            Object cf = pdcfCtor.newInstance(submenuBgColor, multiply);
            call(bg, "setColorFilter", new Class[]{cls("android.graphics.ColorFilter")}, new Object[]{cf});
            call(container, "setBackground", new Class[]{cls("android.graphics.drawable.Drawable")}, new Object[]{bg});
            Object padding = cls("android.graphics.Rect").newInstance();
            call(bg, "getPadding", new Class[]{cls("android.graphics.Rect")}, new Object[]{padding});
            Field leftF = padding.getClass().getField("left");
            Field topF = padding.getClass().getField("top");
            Field rightF = padding.getClass().getField("right");
            Field bottomF = padding.getClass().getField("bottom");
            call(container, "setPadding", new Class[]{int.class, int.class, int.class, int.class},
                new Object[]{leftF.getInt(padding), topF.getInt(padding), rightF.getInt(padding), bottomF.getInt(padding)});
            Class<?> linearClass = cls("android.widget.LinearLayout");
            Constructor<?> llCtor = linearClass.getConstructor(cls("android.content.Context"));
            Object linear = llCtor.newInstance(ctx);
            call(linear, "setOrientation", new Class[]{int.class}, new Object[]{1});
            call(container, "addView", new Class[]{cls("android.view.View")}, new Object[]{linear});
            Class<?> textViewClass = cls("android.widget.TextView");
            Constructor<?> tvCtor = textViewClass.getConstructor(cls("android.content.Context"));
            Object header = tvCtor.newInstance(ctx);
            int blueKey = themeClass.getField("key_dialogTextBlue").getInt(null);
            int blueColor = (Integer) themeGetColor.invoke(null, blueKey);
            call(header, "setTextColor", new Class[]{int.class}, new Object[]{blueColor});
            call(header, "setTextSize", new Class[]{int.class, float.class}, new Object[]{2, 14f});
            call(header, "setText", new Class[]{CharSequence.class}, new Object[]{com.quanta.core.QuantaStrings.getString(com.quanta.core.QuantaStrings.SWITCH_ACCOUNT, "Switch Account")});
            Class<?> auClass = cls("org.telegram.messenger.AndroidUtilities");
            Method getTypeface = auClass.getDeclaredMethod("getTypeface", String.class);
            getTypeface.setAccessible(true);
            Field tfField = auClass.getField("TYPEFACE_ROBOTO_MEDIUM");
            Object typeface = getTypeface.invoke(null, tfField.get(null));
            call(header, "setTypeface", new Class[]{cls("android.graphics.Typeface")}, new Object[]{typeface});
            Method dpMethod = auClass.getDeclaredMethod("dp", float.class);
            dpMethod.setAccessible(true);
            int dp18 = (Integer) dpMethod.invoke(null, 18f);
            int dp10 = (Integer) dpMethod.invoke(null, 10f);
            call(header, "setPadding", new Class[]{int.class, int.class, int.class, int.class},
                new Object[]{dp18, dp10, dp18, dp10});
            call(linear, "addView", new Class[]{cls("android.view.View")}, new Object[]{header});
            List<long[]> accounts = getAccounts();
            int avatarSize = 40;
            Class<?> ssv2Class = cls("org.telegram.ui.Components.SimpleAvatarView");
            Constructor<?> avatarCtor = ssv2Class.getConstructor(cls("android.content.Context"));
            Class<?> userObjectClass = cls("org.telegram.messenger.UserObject");
            Method getUserName = userObjectClass.getDeclaredMethod("getUserName", cls("org.telegram.tlgen.TLGen_User"));
            getUserName.setAccessible(true);
            Method createLinear = lhClass.getDeclaredMethod("createLinear",
                int.class, int.class, float.class, int.class, int.class, int.class, int.class);
            createLinear.setAccessible(true);
            Method createSelectorDrawable = themeClass.getDeclaredMethod("createSelectorDrawable", int.class, int.class);
            createSelectorDrawable.setAccessible(true);
            int listSelectorKey = themeClass.getField("key_listSelector").getInt(null);
            int listSelectorColor = (Integer) themeGetColor.invoke(null, listSelectorKey);
            Class<?> gravityClass = cls("android.view.Gravity");
            int centerVert = gravityClass.getField("CENTER_VERTICAL").getInt(null);
            int submenuItemKey = themeClass.getField("key_actionBarDefaultSubmenuItem").getInt(null);
            int submenuItemColor = (Integer) themeGetColor.invoke(null, submenuItemKey);
            for (long[] acc : accounts) {
                int accNum = (int) acc[0];
                Object user = getUserById(acc[1]);
                if (user == null) continue;
                boolean isCurrent = (accNum == selected);
                Object item = llCtor.newInstance(ctx);
                call(item, "setOrientation", new Class[]{int.class}, new Object[]{0});
                call(item, "setGravity", new Class[]{int.class}, new Object[]{centerVert});
                int dp14 = (Integer) dpMethod.invoke(null, 14f);
                int dp7 = (Integer) dpMethod.invoke(null, 7f);
                call(item, "setPadding", new Class[]{int.class, int.class, int.class, int.class},
                    new Object[]{dp14, dp7, dp14, dp7});
                if (!isCurrent) {
                    Object selector = createSelectorDrawable.invoke(null, listSelectorColor, 2);
                    call(item, "setBackgroundDrawable", new Class[]{cls("android.graphics.drawable.Drawable")}, new Object[]{selector});
                }
                Object avatar = avatarCtor.newInstance(ctx);
                try {
                    call(avatar, "setAvatarCorners", new Class[]{int.class}, new Object[]{20});
                } catch (Exception ignored) {
                    com.quanta.core.QuantaLog.e("QuantaAccountSwitcher", "showPopup: caught Exception", ignored);}
                call(avatar, "setAvatar", new Class[]{cls("org.telegram.tgnet.TLObject")}, new Object[]{user});
                Object avatarLp = createLinear.invoke(null, avatarSize, avatarSize, 0f, 0, 0, 0, 0);
                call(item, "addView", new Class[]{cls("android.view.View"), cls("android.view.ViewGroup$LayoutParams")}, new Object[]{avatar, avatarLp});
                Object textContainer = llCtor.newInstance(ctx);
                call(textContainer, "setOrientation", new Class[]{int.class}, new Object[]{1});
                int dp8 = (Integer) dpMethod.invoke(null, 6f);
                Object tcLp = createLinear.invoke(null, 0, -1, 1.0f, dp8, 0, 0, 0);
                call(item, "addView", new Class[]{cls("android.view.View"), cls("android.view.ViewGroup$LayoutParams")}, new Object[]{textContainer, tcLp});
                Object name = tvCtor.newInstance(ctx);
                call(name, "setTextColor", new Class[]{int.class}, new Object[]{submenuItemColor});
                call(name, "setTextSize", new Class[]{int.class, float.class}, new Object[]{2, 16f});
                call(name, "setMaxLines", new Class[]{int.class}, new Object[]{1});
                call(name, "setTypeface", new Class[]{cls("android.graphics.Typeface")}, new Object[]{typeface});
                String userName = (String) getUserName.invoke(null, user);
                call(name, "setText", new Class[]{CharSequence.class}, new Object[]{userName});
                call(textContainer, "addView", new Class[]{cls("android.view.View")}, new Object[]{name});
                Object phoneText = tvCtor.newInstance(ctx);
                try {
                    Class<?> colorUtils = cls("androidx.core.graphics.ColorUtils");
                    Method setAlpha = colorUtils.getDeclaredMethod("setAlphaComponent", int.class, int.class);
                    setAlpha.setAccessible(true);
                    int faded = (Integer) setAlpha.invoke(null, submenuItemColor, 0x66);
                    call(phoneText, "setTextColor", new Class[]{int.class}, new Object[]{faded});
                } catch (Exception ignored) {
                    com.quanta.core.QuantaLog.e("QuantaAccountSwitcher", "showPopup: caught Exception", ignored);
                    call(phoneText, "setTextColor", new Class[]{int.class}, new Object[]{submenuItemColor});
                }
                call(phoneText, "setTextSize", new Class[]{int.class, float.class}, new Object[]{2, 14f});
                call(phoneText, "setMaxLines", new Class[]{int.class}, new Object[]{1});
                try {
                    Class<?> tuClass = cls("android.text.TextUtils");
                    Class<?> taClass = cls("android.text.TextUtils$TruncateAt");
                    Object end = taClass.getField("END").get(null);
                    call(phoneText, "setEllipsize", new Class[]{taClass}, new Object[]{end});
                } catch (Exception ignored) {
                    com.quanta.core.QuantaLog.e("QuantaAccountSwitcher", "showPopup: caught Exception", ignored);}
                Field usernameField = user.getClass().getField("username");
                String username = (String) usernameField.get(user);
                String sub = (username != null && !username.isEmpty()) ? "@" + username : QuantaStrings.getString(QuantaStrings.ACCOUNT_NUMBER, "Account {count}").replace("{count}", String.valueOf(accNum));
                call(phoneText, "setText", new Class[]{CharSequence.class}, new Object[]{sub});
                call(textContainer, "addView", new Class[]{cls("android.view.View")}, new Object[]{phoneText});
                Object itemLp = createLinear.invoke(null, -1, -2, 0f, 0, 0, 0, 0);
                call(linear, "addView", new Class[]{cls("android.view.View"), cls("android.view.ViewGroup$LayoutParams")}, new Object[]{item, itemLp});
                final int capturedAcc = accNum;
                Object clickListener = Proxy.newProxyInstance(
                    ctx.getClass().getClassLoader(),
                    new Class[]{cls("android.view.View$OnClickListener")},
                    (proxy, method, args) -> {
                        Object objectResult = com.quanta.core.QuantaClient.proxyObjectMethod(proxy, method, args);
                        if (objectResult != com.quanta.core.QuantaClient.proxyUnhandled) return objectResult;
                        if (method.getName().equals("onClick")) {
                            onAccountClick(capturedAcc);
                        }
                        return com.quanta.core.QuantaClient.proxyDefault(method);
                    });
                call(item, "setOnClickListener", new Class[]{cls("android.view.View$OnClickListener")}, new Object[]{clickListener});
            }
            if (popup != null) {
                try {
                    call(popup, "dismiss", new Class[]{}, new Object[]{});
                } catch (Exception ignored) {
                    com.quanta.core.QuantaLog.e("QuantaAccountSwitcher", "showPopup: caught Exception", ignored);}
                popup = null;
            }
            Class<?> popupClass = cls("org.telegram.ui.ActionBar.ActionBarPopupWindow");
            Constructor<?> popupCtor = popupClass.getConstructor(cls("android.view.View"), int.class, int.class);
            popup = popupCtor.newInstance(container, -2, -2);
            call(popup, "setDismissAnimationDuration", new Class[]{int.class}, new Object[]{220});
            call(popup, "setOutsideTouchable", new Class[]{boolean.class}, new Object[]{true});
            call(popup, "setClippingEnabled", new Class[]{boolean.class}, new Object[]{true});
            call(popup, "setFocusable", new Class[]{boolean.class}, new Object[]{true});
            Field imnField = popupClass.getField("INPUT_METHOD_NOT_NEEDED");
            call(popup, "setInputMethodMode", new Class[]{int.class}, new Object[]{imnField.getInt(null)});
            call(popup, "setAnimationEnabled", new Class[]{boolean.class}, new Object[]{false});
            final Object ssvRef = getField(enterView, "senderSelectView");
            final Object popupRef = popup;
            Object dismissListener = Proxy.newProxyInstance(
                ctx.getClass().getClassLoader(),
                new Class[]{cls("android.widget.PopupWindow$OnDismissListener")},
                (proxy, method, args) -> {
                    Object objectResult = com.quanta.core.QuantaClient.proxyObjectMethod(proxy, method, args);
                    if (objectResult != com.quanta.core.QuantaClient.proxyUnhandled) return objectResult;
                    if (method.getName().equals("onDismiss")) {
                        if (popup == popupRef) {
                            popup = null;
                        }
                        if (ssvRef != null) {
                            call(ssvRef, "setProgress", new Class[]{float.class}, new Object[]{0f});
                        }
                    }
                    return com.quanta.core.QuantaClient.proxyDefault(method);
                });
            call(popup, "setOnDismissListener", new Class[]{cls("android.widget.PopupWindow$OnDismissListener")}, new Object[]{dismissListener});
            Class<?> viewClass = cls("android.view.View");
            Class<?> msClass = cls("android.view.View$MeasureSpec");
            Method makeMs = msClass.getDeclaredMethod("makeMeasureSpec", int.class, int.class);
            makeMs.setAccessible(true);
            Field atMostField = msClass.getField("AT_MOST");
            int atMost = atMostField.getInt(null);
            int spec = (Integer) makeMs.invoke(null, (Integer) dpMethod.invoke(null, 1000f), atMost);
            call(container, "measure", new Class[]{int.class, int.class}, new Object[]{spec, spec});
            int[] location = new int[2];
            call(anchorView, "getLocationInWindow", new Class[]{int[].class}, new Object[]{location});
            int height = (Integer) call(container, "getMeasuredHeight", new Class[]{}, new Object[]{});
            int x = location[0] - (Integer) dpMethod.invoke(null, 4f);
            int y = location[1] - height - (Integer) dpMethod.invoke(null, 4f);
            Object ssv2 = getField(enterView, "senderSelectView");
            if (ssv2 != null) {
                call(ssv2, "setProgress", new Class[]{float.class}, new Object[]{1f});
            }
            int leftTop = gravityClass.getField("LEFT").getInt(null) | gravityClass.getField("TOP").getInt(null);
            call(popup, "showAtLocation", new Class[]{cls("android.view.View"), int.class, int.class, int.class}, new Object[]{anchorView, leftTop, x, y});

            return;
        } catch (Exception e) {
            com.quanta.core.QuantaLog.e("QuantaAccountSwitcher", "showPopup: caught Exception", e);
            if (popup != null) {
                call(popup, "dismiss", new Class[]{}, new Object[]{});
                popup = null;
            }
            return;
        }
    }

    public static void onAccountClick(int acc) {
        if (popup != null) {
            try {
                call(popup, "dismiss", new Class[]{}, new Object[]{});
            } catch (Exception ignored) {
                com.quanta.core.QuantaLog.e("QuantaAccountSwitcher", "onAccountClick: caught Exception", ignored);}
            popup = null;
        }
        switchToAccount(acc);
    }

    public static void switchToAccount(int acc) {
        try {
            if (!hasChatInfo) return;
            if (chatViewAccounts.size() >= 100) {
                chatViewAccounts.clear();
            }
            chatViewAccounts.put(dialogId, acc);
            Object lastFragment = null;
            try {
                Class<?> laClass = Class.forName("org.telegram.ui.LaunchActivity");
                Method glm = laClass.getDeclaredMethod("getLastFragment");
                glm.setAccessible(true);
                lastFragment = glm.invoke(null);
            } catch (Exception ignored) {
                com.quanta.core.QuantaLog.e("QuantaAccountSwitcher", "switchToAccount: caught Exception", ignored);}
            if (lastFragment == null) return;
            if (targetUser != null) {
                Class<?> mcClass = cls("org.telegram.messenger.MessagesController");
                Method getMc = mcClass.getDeclaredMethod("getInstance", int.class);
                getMc.setAccessible(true);
                Object targetMc = getMc.invoke(null, acc);
                Method putUser = null;
                for (Method m : mcClass.getDeclaredMethods()) {
                    if (m.getName().equals("putUser") && m.getParameterTypes().length == 2) {
                        putUser = m;
                        break;
                    }
                }
                if (putUser != null) {
                    putUser.setAccessible(true);
                    putUser.invoke(targetMc, targetUser, false);
                }
            }
            Class<?> bundleClass = cls("android.os.Bundle");
            Object args = bundleClass.newInstance();
            call(args, "putLong", new Class[]{String.class, long.class}, new Object[]{"user_id", targetUserId});
            Class<?> chatActivityClass = cls("org.telegram.ui.ChatActivity");
            Constructor<?> chatCtor = chatActivityClass.getConstructor(bundleClass);
            Object newChat = chatCtor.newInstance(args);
            call(newChat, "setCurrentAccount", new Class[]{int.class}, new Object[]{acc});
            try {
                Class<?> cmClass = cls("org.telegram.tgnet.ConnectionsManager");
                Method getCm = cmClass.getDeclaredMethod("getInstance", int.class);
                getCm.setAccessible(true);
                Object cm = getCm.invoke(null, acc);
                Method setPaused = null;
                for (Method m : cmClass.getDeclaredMethods()) {
                    if (m.getName().equals("setAppPaused") && m.getParameterTypes().length == 2) {
                        setPaused = m;
                        break;
                    }
                }
                if (setPaused != null) {
                    setPaused.setAccessible(true);
                    setPaused.invoke(cm, false, false);
                }
            } catch (Exception ignored) {
                com.quanta.core.QuantaLog.e("QuantaAccountSwitcher", "switchToAccount: caught Exception", ignored);}
            call(lastFragment, "presentFragment", new Class[]{cls("org.telegram.ui.ActionBar.BaseFragment"), boolean.class}, new Object[]{newChat, true});
        } catch (Exception ignored) {
            com.quanta.core.QuantaLog.e("QuantaAccountSwitcher", "switchToAccount: caught Exception", ignored);}
    }
}
