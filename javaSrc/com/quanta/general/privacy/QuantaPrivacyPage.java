package com.quanta.general.privacy;

import org.telegram.tlgen.*;
import com.quanta.chats.bookmarks.QuantaBookmarksHelper;
import com.quanta.core.QuantaClient;
import com.quanta.core.QuantaLog;
import com.quanta.core.QuantaStrings;


import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.View;

import com.exteragram.messenger.preferences.BasePreferencesActivity;

import org.telegram.messenger.ContactsController;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.RequestDelegate;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Cells.ProfileSearchCell;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;

import java.util.ArrayList;
import java.util.HashMap;

public class QuantaPrivacyPage extends BasePreferencesActivity {

    private static final int stateDefault = 0;
    private static final int stateAlways = 1;
    private static final int stateNever = 2;
    private static final int maxSaveAttempts = 3;

    private static final int[] privacyTypes = {0, 1, 2, 3, 4, 5, 6, 8, 9, 11, 14};
    private static final int[] seeTypes = {0, 4, 6, 9, 11, 14};
    private static final int[] doTypes = {1, 2, 3, 5, 8};

    private final TLGen_User user;
    private final int account;
    private final HashMap<Integer, Integer> currentStates = new HashMap<Integer, Integer>();
    private final HashMap<Integer, Integer> saveAttempts = new HashMap<Integer, Integer>();
    private boolean loading = true;
    private int pendingFetches = privacyTypes.length;
    private UniversalAdapter adapter;
    private ProfileSearchCell userCell;
    private Handler fetchHandler;
    private Runnable fetchRunnable;
    private final ArrayList<Integer> requestTokens = new ArrayList<Integer>();
    private boolean destroyed;

    public QuantaPrivacyPage(TLGen_User user, int account) {
        this.user = user;
        this.account = account;
    }

    public static void open(Object clientFragment, long userId, int account) {
        TLGen_User user = MessagesController.getInstance(account).getUser(userId);
        if (user == null || user.self) {
            return;
        }
        QuantaPrivacyPage page = new QuantaPrivacyPage(user, account);
        page.setCurrentAccount(account);
        ((BaseFragment) clientFragment).presentFragment(page);
    }

    private static String tgString(String key, String field) {
        return LocaleController.getString(key, QuantaBookmarksHelper.resId("QuantaPrivacyPage", "string", field));
    }

    private static String typeLabel(int type) {
        switch (type) {
            case 0: return tgString("PrivacyLastSeen", "PrivacyLastSeen");
            case 1: return tgString("PrivacyInvites", "PrivacyInvites");
            case 2: return tgString("Calls", "Calls");
            case 3: return tgString("PrivacyP2PHeader", "PrivacyP2PHeader");
            case 4: return tgString("PrivacyProfilePhoto", "PrivacyProfilePhoto");
            case 5: return tgString("PrivacyForwards", "PrivacyForwards");
            case 6: return tgString("PrivacyPhone", "PrivacyPhone");
            case 8: return tgString("PrivacyVoiceMessages", "PrivacyVoiceMessages");
            case 9: return tgString("PrivacyBio", "PrivacyBio");
            case 11: return tgString("PrivacyBirthday", "PrivacyBirthday");
            case 14: return tgString("PrivacyMusic", "PrivacyMusic");
            default: return "";
        }
    }

    private static TLGen_InputPrivacyKey inputKey(int type) {
        switch (type) {
            case 0: return TLGen_InputPrivacyKey.inputPrivacyKeyStatusTimestamp;
            case 1: return TLGen_InputPrivacyKey.inputPrivacyKeyChatInvite;
            case 2: return TLGen_InputPrivacyKey.inputPrivacyKeyPhoneCall;
            case 3: return TLGen_InputPrivacyKey.inputPrivacyKeyPhoneP2P;
            case 4: return TLGen_InputPrivacyKey.inputPrivacyKeyProfilePhoto;
            case 5: return TLGen_InputPrivacyKey.inputPrivacyKeyForwards;
            case 6: return TLGen_InputPrivacyKey.inputPrivacyKeyPhoneNumber;
            case 8: return TLGen_InputPrivacyKey.inputPrivacyKeyVoiceMessages;
            case 9: return TLGen_InputPrivacyKey.inputPrivacyKeyAbout;
            case 11: return TLGen_InputPrivacyKey.inputPrivacyKeyBirthday;
            case 14: return TLGen_InputPrivacyKey.inputPrivacyKeySavedMusic;
            default: return null;
        }
    }

    private static boolean isPrivacyType(int type) {
        for (int candidate : privacyTypes) {
            if (candidate == type) {
                return true;
            }
        }
        return false;
    }

    private String stateLabel(int state) {
        if (state == stateAlways) {
            return QuantaStrings.getString(QuantaStrings.CUSTOM_PRIVACY_STATE_ENABLED, "Enabled");
        }
        if (state == stateNever) {
            return QuantaStrings.getString(QuantaStrings.CUSTOM_PRIVACY_STATE_DISABLED, "Disabled");
        }
        return tgString("Default", "Default");
    }

    @Override
    public String getTitle() {
        return tgString("PrivacyTitle", "PrivacyTitle");
    }

    @Override
    public boolean onFragmentCreate() {
        boolean result = super.onFragmentCreate();
        fetchHandler = new Handler(Looper.getMainLooper());
        fetchRunnable = new Runnable() {
            @Override
            public void run() {
                fetchAllPrivacy();
            }
        };
        QuantaClient.postDelayed(fetchHandler, fetchRunnable, 1200);
        return result;
    }

    @Override
    public void onFragmentDestroy() {
        destroyed = true;
        if (fetchHandler != null && fetchRunnable != null) {
            QuantaClient.removeCallbacks(fetchHandler, fetchRunnable);
        }
        fetchHandler = null;
        fetchRunnable = null;
        try {
            for (int i = 0; i < requestTokens.size(); i++) {
                ConnectionsManager.getInstance(account).cancelRequest(requestTokens.get(i), false);
            }
        } catch (Throwable ignored) {
        }
        requestTokens.clear();
        super.onFragmentDestroy();
    }

    private void fetchAllPrivacy() {
        pendingFetches = privacyTypes.length;
        for (int type : privacyTypes) {
            fetchPrivacy(type);
        }
    }

    private void fetchPrivacy(final int type) {
        TLGen_InputPrivacyKey key = inputKey(type);
        if (key == null) {
            return;
        }
        TLMethod_account_getPrivacy request = new TLMethod_account_getPrivacy();
        request.key = key;
        int token = ConnectionsManager.getInstance(account).sendRequest(request, new RequestDelegate() {
            @Override
            public void run(final TLObject response, final TLRPC.TL_error error) {
                QuantaClient.post(new Runnable() {
                    @Override
                    public void run() {
                        onFetchResponse(type, response, error);
                    }
                });
            }
        });
        requestTokens.add(token);
    }

    private void onFetchResponse(int type, TLObject response, TLRPC.TL_error error) {
        if (destroyed) {
            return;
        }
        if (error != null || !(response instanceof TLGen_account_PrivacyRules)) {
            com.quanta.core.QuantaLog.w("QuantaNative",
                "custom_privacy: fetch failed for type " + type + ", error=" + error);
            pendingFetches--;
            if (pendingFetches <= 0) {
                loading = false;
                if (adapter != null) {
                    adapter.update(true);
                }
            }
            return;
        }
        TLGen_account_PrivacyRules rules = (TLGen_account_PrivacyRules) response;
        MessagesController.getInstance(account).putUsers(rules.users, false);
        MessagesController.getInstance(account).putChats(rules.chats, false);
        ContactsController.getInstance(account).setPrivacyRules(rules.rules, type);
        int state = stateDefault;
        for (TLGen_PrivacyRule rule : rules.rules) {
            if (rule instanceof TLGen_PrivacyRule_privacyValueAllowUsers
                    && ((TLGen_PrivacyRule_privacyValueAllowUsers) rule).users.contains(user.id)) {
                state = stateAlways;
                break;
            }
            if (rule instanceof TLGen_PrivacyRule_privacyValueDisallowUsers
                    && ((TLGen_PrivacyRule_privacyValueDisallowUsers) rule).users.contains(user.id)) {
                state = stateNever;
                break;
            }
        }
        currentStates.put(type, state);
        pendingFetches--;
        if (pendingFetches <= 0) {
            loading = false;
        }
        if (adapter != null) {
            if (!loading && pendingFetches <= 0) {
                adapter.update(true);
            } else {
                refreshPrivacyItem(type, state, rules.rules);
            }
        }
    }

    private void refreshPrivacyItem(int type, int state, ArrayList<TLGen_PrivacyRule> rules) {
        if (adapter == null) {
            return;
        }
        int searchId = type == 0 ? 1000 : type;
        for (int i = 0; i < adapter.getItemCount(); i++) {
            UItem item = adapter.getItem(i);
            if (item != null && item.id == searchId) {
                item.subtext = stateLabel(state);
                item.checked = isAllowed(rules, state);
                adapter.notifyItemChanged(i);
                break;
            }
        }
    }

    private void setPrivacyState(int type, int newState) {
        Integer current = currentStates.get(type);
        if (current != null && current == newState) {
            return;
        }
        currentStates.put(type, newState);
        ArrayList<TLGen_PrivacyRule> rules =
            ContactsController.getInstance(account).getPrivacyRules(type);
        refreshPrivacyItem(type, newState, rules);
        savePrivacy(type, newState);
    }

    private void onPrivacySaved(int type, int newState, boolean success) {
        if (destroyed) {
            return;
        }
        if (success) {
            saveAttempts.remove(type);
            return;
        }
        Integer boxed = saveAttempts.get(type);
        int attempts = boxed == null ? 0 : boxed;
        attempts++;
        if (attempts < maxSaveAttempts) {
            saveAttempts.put(type, attempts);
            savePrivacy(type, newState);
            return;
        }
        saveAttempts.remove(type);
        com.quanta.core.QuantaLog.w("QuantaNative",
            "custom_privacy: save failed for type " + type
                + " after " + maxSaveAttempts + " attempts");
        fetchPrivacy(type);
        if (adapter != null) {
            adapter.update(true);
        }
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        this.adapter = adapter;
        try {
            Context context = getParentActivity();
            if (context == null) {
                return;
            }
            if (userCell == null) {
                userCell = new ProfileSearchCell(context);
            }
            userCell.setData(user, null, null, null, false, false);
            items.add(UItem.asCustom(-1, userCell));
            boolean isContact =
                ContactsController.getInstance(account).contactsDict.get(user.id) != null;
            if (isContact) {
                items.add(UItem.asButton(100, QuantaBookmarksHelper.resId("QuantaPrivacyPage", "drawable", "msg_delete"),
                    tgString("DeleteContactTitle", "DeleteContactTitle")).red());
                String name = UserObject.getFirstName(user);
                items.add(UItem.asShadow(QuantaStrings.getString(QuantaStrings.CUSTOM_PRIVACY_ALSO_ADDED_YOU,
                    "Also {name} added you to their contacts.").replace("{name}", name)));
            }
            if (loading) {
                items.add(UItem.asHeader(QuantaStrings.get(
                    "custom_privacy_section_see", "What can they see?")));
                for (int i = 0; i < 6; i++) {
                    items.add(UItem.asFlicker(6));
                }
                items.add(UItem.asHeader(QuantaStrings.get(
                    "custom_privacy_section_do", "What can they do?")));
                for (int i = 0; i < 5; i++) {
                    items.add(UItem.asFlicker(6));
                }
                return;
            }
            items.add(UItem.asHeader(QuantaStrings.get(
                "custom_privacy_section_see", "What can they see?")));
            for (int type : seeTypes) {
                addPrivacyItem(items, type);
            }
            items.add(UItem.asHeader(QuantaStrings.get(
                "custom_privacy_section_do", "What can they do?")));
            for (int type : doTypes) {
                addPrivacyItem(items, type);
            }
            items.add(UItem.asShadow(null));
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNative", "privacy fill items failed", t);
        }
    }

    private boolean premiumRequired(int type) {
        return type == 8;
    }

    private boolean isPremium() {
        try {
            return UserConfig.getInstance(account).isPremium();
        } catch (Throwable t) {
            QuantaLog.e("QuantaPrivacyPage", "isPremium failed", t);
            return false;
        }
    }

    private void addPrivacyItem(ArrayList<UItem> items, int type) {
        Integer boxed = currentStates.get(type);
        int state = boxed != null ? boxed : stateDefault;
        ArrayList<TLGen_PrivacyRule> rules =
            ContactsController.getInstance(account).getPrivacyRules(type);
        boolean gated = premiumRequired(type) && !isPremium();
        UItem item = null;
        if (gated) {
            try {
                item = (UItem) UItem.class
                    .getMethod("asSwitch", int.class, CharSequence.class)
                    .invoke(null, type, typeLabel(type));
                item.getClass().getField("locked").setBoolean(item, true);
                QuantaLog.i("QuantaPrivacyPage",
                    "[custom-privacy] premium switch locked type=" + type);
            } catch (Throwable t) {
                QuantaLog.w("QuantaPrivacyPage",
                    "[custom-privacy] premium switch unavailable type=" + type
                        + " cause=" + t);
                item = null;
            }
        }
        if (item == null) {
            item = UItem.asButtonCheck(type == 0 ? 1000 : type,
                typeLabel(type), stateLabel(state));
        }
        item.checked = isAllowed(rules, state);
        items.add(item);
    }

    private void showPremiumBulletin(View view, int type) {
        QuantaLog.i("QuantaPrivacyPage",
            "[custom-privacy] premium required tap rejected type=" + type);
        try {
            Class<?> rawClass = Class.forName("org.telegram.messenger.R$raw");
            int icon = rawClass.getField("star_premium_2").getInt(null);
            Class<?> factoryClass =
                Class.forName("org.telegram.ui.Components.BulletinFactory");
            Object factory = factoryClass.getMethod("of", BaseFragment.class)
                .invoke(null, this);
            CharSequence message = (CharSequence) Class
                .forName("org.telegram.messenger.AndroidUtilities")
                .getMethod("replaceTags", CharSequence.class)
                .invoke(null, tgString("OptionPremiumRequiredMessage",
                    "OptionPremiumRequiredMessage"));
            Object bulletin = factory.getClass().getMethod(
                    "createSimpleBulletin", int.class, CharSequence.class,
                    CharSequence.class, CharSequence.class, Runnable.class)
                .invoke(factory, icon,
                    tgString("OptionPremiumRequiredTitle",
                        "OptionPremiumRequiredTitle"),
                    message,
                    tgString("OptionPremiumRequiredButton",
                        "OptionPremiumRequiredButton"),
                    new Runnable() {
                        @Override
                        public void run() {
                            try {
                                Object fragment = Class.forName(
                                        "org.telegram.ui.PremiumPreviewFragment")
                                    .getConstructor(String.class)
                                    .newInstance("settings");
                                presentFragment((BaseFragment) fragment);
                                QuantaLog.i("QuantaPrivacyPage",
                                    "[custom-privacy] premium preview opened");
                            } catch (Throwable t) {
                                QuantaLog.e("QuantaPrivacyPage",
                                    "[custom-privacy] premium preview failed", t);
                            }
                        }
                    });
            bulletin.getClass().getMethod("show").invoke(bulletin);
            QuantaLog.i("QuantaPrivacyPage",
                "[custom-privacy] premium bulletin shown type=" + type);
        } catch (Throwable t) {
            QuantaLog.e("QuantaPrivacyPage",
                "[custom-privacy] premium bulletin failed type=" + type, t);
        }
        try {
            Class<?> vibration = Class.forName(
                "org.telegram.messenger.BotWebViewVibrationEffect");
            Object appError = vibration.getField("APP_ERROR").get(null);
            vibration.getMethod("vibrate").invoke(appError);
            Class.forName("org.telegram.messenger.AndroidUtilities")
                .getMethod("shakeViewSpring", View.class, float.class)
                .invoke(null, view, -2f);
        } catch (Throwable ignored) {
        }
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        if (item.id == 100) {
            confirmDeleteContact();
            return;
        }
        int type = item.id == 1000 ? 0 : item.id;
        if (!isPrivacyType(type)) {
            return;
        }
        if (premiumRequired(type) && !isPremium()) {
            showPremiumBulletin(view, type);
            return;
        }
        QuantaLog.i("QuantaPrivacyPage",
            "[custom-privacy] tap type=" + type);
        Integer boxed = currentStates.get(type);
        int currentState = boxed != null ? boxed : stateDefault;
        ArrayList<TLGen_PrivacyRule> rules =
            ContactsController.getInstance(account).getPrivacyRules(type);
        boolean globalAllows = isAllowed(rules, stateDefault);
        int newState;
        if (globalAllows) {
            newState = currentState == stateNever ? stateDefault : stateNever;
        } else {
            newState = currentState == stateAlways ? stateDefault : stateAlways;
        }
        setPrivacyState(type, newState);
    }

    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }

    private void confirmDeleteContact() {
        try {
            Context context = getParentActivity();
            if (context == null) {
                return;
            }
            Class<?> builderClass =
                Class.forName("org.telegram.ui.ActionBar.AlertDialog$Builder");
            Object builder = builderClass.getConstructor(Context.class).newInstance(context);
            builderClass.getMethod("setTitle", CharSequence.class).invoke(builder,
                tgString("DeleteContactTitle", "DeleteContactTitle"));
            builderClass.getMethod("setMessage", CharSequence.class).invoke(builder,
                tgString("DeleteContactSubtitle", "DeleteContactSubtitle"));
            Class<?> listenerClass = Class.forName(
                "org.telegram.ui.ActionBar.AlertDialog$OnButtonClickListener");
            Object listener = java.lang.reflect.Proxy.newProxyInstance(
                listenerClass.getClassLoader(), new Class<?>[]{listenerClass},
                new java.lang.reflect.InvocationHandler() {
                    @Override
                    public Object invoke(Object proxy, java.lang.reflect.Method method,
                                         Object[] args) {
                        Object objectResult = com.quanta.core.QuantaClient.proxyObjectMethod(proxy, method, args);
                        if (objectResult != com.quanta.core.QuantaClient.proxyUnhandled) return objectResult;
                        if (method.getName().equals("onClick")) {
                            deleteContact();
                        }
                        return com.quanta.core.QuantaClient.proxyDefault(method);
                    }
                });
            builderClass.getMethod("setPositiveButton", CharSequence.class, listenerClass)
                .invoke(builder, tgString("Delete", "Delete"), listener);
            builderClass.getMethod("setNegativeButton", CharSequence.class, listenerClass)
                .invoke(builder, tgString("Cancel", "Cancel"), null);
            Object dialog = builderClass.getMethod("create").invoke(builder);
            try {
                getClass().getMethod("showDialog", android.app.Dialog.class)
                    .invoke(this, dialog);
            } catch (Throwable ignored) {
                com.quanta.core.QuantaLog.e("QuantaPrivacyPage", "confirmDeleteContact: caught Throwable", ignored);
                dialog.getClass().getMethod("show").invoke(dialog);
            }
        } catch (Throwable t) {
            com.quanta.core.QuantaLog.e("QuantaNative", "delete contact confirm failed", t);
        }
    }

    private void deleteContact() {
        ArrayList<TLGen_User> users = new ArrayList<TLGen_User>();
        users.add(user);
        ContactsController.getInstance(account).deleteContact(users, true);
        QuantaClient.post(new Runnable() {
            @Override
            public void run() {
                finishFragment();
            }
        });
    }

    private boolean isAllowed(ArrayList<TLGen_PrivacyRule> rules, int state) {
        if (state == stateAlways) {
            return true;
        }
        if (state == stateNever) {
            return false;
        }
        if (rules == null) {
            return true;
        }
        for (TLGen_PrivacyRule rule : rules) {
            if (rule instanceof TLGen_PrivacyRule_privacyValueAllowUsers
                    && ((TLGen_PrivacyRule_privacyValueAllowUsers) rule).users.contains(user.id)) {
                return true;
            }
            if (rule instanceof TLGen_PrivacyRule_privacyValueDisallowUsers
                    && ((TLGen_PrivacyRule_privacyValueDisallowUsers) rule).users.contains(user.id)) {
                return false;
            }
        }
        for (TLGen_PrivacyRule rule : rules) {
            if (rule instanceof TLGen_PrivacyRule_privacyValueAllowAll) {
                return true;
            }
            if (rule instanceof TLGen_PrivacyRule_privacyValueDisallowAll) {
                return false;
            }
            if (rule instanceof TLGen_PrivacyRule_privacyValueAllowContacts) {
                return user.contact;
            }
            if (rule instanceof TLGen_PrivacyRule_privacyValueDisallowContacts) {
                return !user.contact;
            }
        }
        return true;
    }

    private void savePrivacy(final int type, int newState) {
        ContactsController contacts = ContactsController.getInstance(account);
        ArrayList<TLGen_PrivacyRule> rules = contacts.getPrivacyRules(type);
        ArrayList<TLGen_InputPrivacyRule> inputRules = new ArrayList<TLGen_InputPrivacyRule>();
        TLGen_InputPrivacyRule_inputPrivacyValueAllowUsers foundAllow = null;
        TLGen_InputPrivacyRule_inputPrivacyValueDisallowUsers foundDisallow = null;
        if (rules != null) {
            for (TLGen_PrivacyRule rule : rules) {
                TLGen_InputPrivacyRule inputRule = toInputRule(rule);
                if (inputRule == null) {
                    continue;
                }
                if (inputRule instanceof TLGen_InputPrivacyRule_inputPrivacyValueAllowUsers) {
                    if (foundAllow == null) {
                        foundAllow = new TLGen_InputPrivacyRule_inputPrivacyValueAllowUsers();
                    }
                    copyUsersExceptTarget(
                        ((TLGen_InputPrivacyRule_inputPrivacyValueAllowUsers) inputRule).users,
                        foundAllow.users);
                } else if (inputRule instanceof TLGen_InputPrivacyRule_inputPrivacyValueDisallowUsers) {
                    if (foundDisallow == null) {
                        foundDisallow = new TLGen_InputPrivacyRule_inputPrivacyValueDisallowUsers();
                    }
                    copyUsersExceptTarget(
                        ((TLGen_InputPrivacyRule_inputPrivacyValueDisallowUsers) inputRule).users,
                        foundDisallow.users);
                } else {
                    inputRules.add(inputRule);
                }
            }
        }
        if (foundAllow != null) {
            inputRules.add(0, foundAllow);
        }
        if (foundDisallow != null) {
            inputRules.add(0, foundDisallow);
        }
        TLGen_InputUser inputUser = MessagesController.getInstance(account).getInputUser(user);
        if (newState == stateAlways) {
            if (foundAllow == null) {
                foundAllow = new TLGen_InputPrivacyRule_inputPrivacyValueAllowUsers();
                inputRules.add(0, foundAllow);
            }
            foundAllow.users.add(inputUser);
        } else if (newState == stateNever) {
            if (foundDisallow == null) {
                foundDisallow = new TLGen_InputPrivacyRule_inputPrivacyValueDisallowUsers();
                inputRules.add(0, foundDisallow);
            }
            foundDisallow.users.add(inputUser);
        }
        for (int i = inputRules.size() - 1; i >= 0; i--) {
            TLGen_InputPrivacyRule rule = inputRules.get(i);
            if (rule instanceof TLGen_InputPrivacyRule_inputPrivacyValueAllowUsers
                    && ((TLGen_InputPrivacyRule_inputPrivacyValueAllowUsers) rule).users.isEmpty()) {
                inputRules.remove(i);
            } else if (rule instanceof TLGen_InputPrivacyRule_inputPrivacyValueDisallowUsers
                    && ((TLGen_InputPrivacyRule_inputPrivacyValueDisallowUsers) rule).users.isEmpty()) {
                inputRules.remove(i);
            }
        }
        TLMethod_account_setPrivacy request = new TLMethod_account_setPrivacy();
        request.key = inputKey(type);
        request.rules = inputRules;
        int token = ConnectionsManager.getInstance(account).sendRequest(request, new RequestDelegate() {
            @Override
            public void run(final TLObject response, final TLRPC.TL_error error) {
                QuantaClient.post(new Runnable() {
                    @Override
                    public void run() {
                        if (error != null
                                || !(response instanceof TLGen_account_PrivacyRules)) {
                            onPrivacySaved(type, newState, false);
                        } else {
                            ContactsController.getInstance(account).setPrivacyRules(
                                ((TLGen_account_PrivacyRules) response).rules, type);
                            onPrivacySaved(type, newState, true);
                        }
                    }
                });
            }
        });
        requestTokens.add(token);
    }

    private void copyUsersExceptTarget(ArrayList<TLGen_InputUser> from,
                                       ArrayList<TLGen_InputUser> to) {
        for (TLGen_InputUser candidate : from) {
            boolean isTarget = candidate instanceof TLGen_InputUser_inputUser
                && ((TLGen_InputUser_inputUser) candidate).user_id == user.id;
            if (!isTarget) {
                to.add(candidate);
            }
        }
    }

    private TLGen_InputPrivacyRule toInputRule(TLGen_PrivacyRule rule) {
        MessagesController messages = MessagesController.getInstance(account);
        if (rule instanceof TLGen_PrivacyRule_privacyValueAllowAll) {
            return new TLGen_InputPrivacyRule_inputPrivacyValueAllowAll();
        }
        if (rule instanceof TLGen_PrivacyRule_privacyValueAllowContacts) {
            return new TLGen_InputPrivacyRule_inputPrivacyValueAllowContacts();
        }
        if (rule instanceof TLGen_PrivacyRule_privacyValueDisallowAll) {
            return new TLGen_InputPrivacyRule_inputPrivacyValueDisallowAll();
        }
        if (rule instanceof TLGen_PrivacyRule_privacyValueDisallowContacts) {
            return new TLGen_InputPrivacyRule_inputPrivacyValueDisallowContacts();
        }
        if (rule instanceof TLGen_PrivacyRule_privacyValueAllowUsers) {
            TLGen_InputPrivacyRule_inputPrivacyValueAllowUsers result =
                new TLGen_InputPrivacyRule_inputPrivacyValueAllowUsers();
            for (Long id : ((TLGen_PrivacyRule_privacyValueAllowUsers) rule).users) {
                TLGen_User found = messages.getUser(id);
                if (found != null) {
                    result.users.add(messages.getInputUser(found));
                }
            }
            return result;
        }
        if (rule instanceof TLGen_PrivacyRule_privacyValueDisallowUsers) {
            TLGen_InputPrivacyRule_inputPrivacyValueDisallowUsers result =
                new TLGen_InputPrivacyRule_inputPrivacyValueDisallowUsers();
            for (Long id : ((TLGen_PrivacyRule_privacyValueDisallowUsers) rule).users) {
                TLGen_User found = messages.getUser(id);
                if (found != null) {
                    result.users.add(messages.getInputUser(found));
                }
            }
            return result;
        }
        if (rule instanceof TLGen_PrivacyRule_privacyValueAllowChatParticipants) {
            TLGen_InputPrivacyRule_inputPrivacyValueAllowChatParticipants result =
                new TLGen_InputPrivacyRule_inputPrivacyValueAllowChatParticipants();
            result.chats.addAll(((TLGen_PrivacyRule_privacyValueAllowChatParticipants) rule).chats);
            return result;
        }
        if (rule instanceof TLGen_PrivacyRule_privacyValueDisallowChatParticipants) {
            TLGen_InputPrivacyRule_inputPrivacyValueDisallowChatParticipants result =
                new TLGen_InputPrivacyRule_inputPrivacyValueDisallowChatParticipants();
            result.chats.addAll(
                ((TLGen_PrivacyRule_privacyValueDisallowChatParticipants) rule).chats);
            return result;
        }
        return null;
    }
}
