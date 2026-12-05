import weakref
from base_plugin import MethodHook
from hook_utils import find_class, get_private_field
from android_utils import OnClickListener
from core.qlog import d, e
from tweaks.hooksChats import UsernameClickHook, UsernameRowHook
from tweaks.hooksMisc import DirectProfileHook, HiddenPhoneHook, UserPrivacy


class PrivacyHooks:
    def hookCustomPrivacy(self):
        try:
            if self._hookGuard("hookCustomPrivacyRef"):
                return
            ProfileActivityClass = find_class("org.telegram.ui.ProfileActivity")
            if not ProfileActivityClass:
                d("custom_privacy: ProfileActivity not found")
                return

            method = None
            for m in ProfileActivityClass.getClass().getDeclaredMethods():
                if m.getName() == "createActionBarMenu":
                    method = m
                    break

            if not method:
                return

            pluginRef = weakref.ref(self)

            class PrivacyMenuHook(MethodHook):
                def after_hooked_method(self, param):
                    plugin = pluginRef()
                    if not plugin or not plugin.gated("custom_privacy", False):
                        return
                    try:
                        profileActivity = param.thisObject
                        chatId = get_private_field(profileActivity, "chatId")
                        if chatId and chatId != 0:
                            return
                        userId = get_private_field(profileActivity, "userId")
                        if not userId or userId == 0:
                            return
                        currentAccount = get_private_field(profileActivity, "currentAccount")
                        otherItem = get_private_field(profileActivity, "otherItem")
                        if not otherItem:
                            return

                        try:
                            from org.telegram.messenger import MessagesController, R as R_tg, LocaleController
                            from com.exteragram.messenger.plugins.ui.components.templates import UniversalFragment
                            from core.utils import getString
                            user = MessagesController.getInstance(currentAccount).getUser(int(userId))
                        except Exception:
                            return
                        if not user or user.self:
                            return

                        def openPrivacy(v):
                            try:
                                user = MessagesController.getInstance(currentAccount).getUser(int(userId))
                                if not user:
                                    return
                                delegate = UserPrivacy(plugin, user, currentAccount)
                                fragment = UniversalFragment(delegate)
                                delegate.state.fragment = fragment
                                try:
                                    actionBar = fragment.getActionBar()
                                    if actionBar:
                                        actionBar.setAllowOverlayTitle(True)
                                except Exception as ex:
                                    e(f"[hook_setup] HookSetup.PrivacyMenuHook.hookCustomPrivacy.after_hooked_method.openPrivacy: overlay title failed: {ex}")
                                    pass
                                if not hasattr(plugin, "privacyDelegates"):
                                    plugin.privacyDelegates = []
                                plugin.privacyDelegates.append(delegate)
                                profileActivity.presentFragment(fragment)
                                otherItem.closeSubMenu()
                            except Exception as ex:
                                e(f"custom_privacy: click failed: {ex}")

                        popupLayout = get_private_field(otherItem, "popupLayout")
                        if popupLayout:
                            linearLayout = popupLayout.linearLayout
                            insertIndex = -1
                            for i in range(linearLayout.getChildCount()):
                                tag = linearLayout.getChildAt(i).getTag()
                                if tag is not None:
                                    try:
                                        tagVal = int(str(tag))
                                        if tagVal == 5:
                                            insertIndex = i + 1
                                            break
                                        elif tagVal == 1:
                                            insertIndex = i + 1
                                    except BaseException as ex:
                                        d(f"[hook_setup] HookSetup.PrivacyMenuHook.hookCustomPrivacy.after_hooked_method failed: {ex}")
                                        pass
                            ActionBarMenuSubItemClass = find_class("org.telegram.ui.ActionBar.ActionBarMenuSubItem")
                            AndroidUtilitiesClass = find_class("org.telegram.messenger.AndroidUtilities")
                            LinearLayoutParamsClass = find_class("android.widget.LinearLayout$LayoutParams")
                            subItem = ActionBarMenuSubItemClass(otherItem.getContext(), False, False, False, None)
                            subItem.setTextAndIcon(getString("custom_privacy_manage_privacy", "Manage Privacy"), R_tg.drawable.menu_privacy_policy, None)
                            subItem.setMinimumWidth(AndroidUtilitiesClass.dp(196))
                            subItem.setTag(plugin.customPrivacyItemId)
                            subItem.setOnClickListener(OnClickListener(openPrivacy))
                            subItem.setLayoutParams(LinearLayoutParamsClass(-1, AndroidUtilitiesClass.dp(48)))
                            if insertIndex >= 0:
                                linearLayout.addView(subItem, insertIndex)
                            else:
                                linearLayout.addView(subItem)
                        else:
                            subItem = otherItem.addSubItem(plugin.customPrivacyItemId, R_tg.drawable.menu_privacy_policy, LocaleController.getString(R_tg.string.PrivacyTitle))
                            subItem.setOnClickListener(OnClickListener(openPrivacy))
                    except BaseException as ex:
                        e(f"[hook_setup] HookSetup.PrivacyMenuHook.hookCustomPrivacy.after_hooked_method: class lookup failed: {ex}")
                        pass

            self.hookCustomPrivacyRef = self.trackHook(self.hook_method(method, PrivacyMenuHook()))
        except Exception as ex:
            e(f"[hook_setup] HookSetup.hookCustomPrivacy: hook install failed: {ex}")
            pass

    def hookHidePhone(self):
        try:
            self.hookByName("org.telegram.PhoneFormat.PhoneFormat", "format", HiddenPhoneHook(self), "hook_phone_number_ref", argCount=1)
        except BaseException as ex:
            e(f"[hook_setup] HookSetup.hookHidePhone failed: {ex}")
            pass

    def hookUnifyUsername(self):
        try:
            ProfileActivityClass = self.resolveClass("org.telegram.ui.ProfileActivity")
            if not ProfileActivityClass:
                return

            try:
                self.hookByName("org.telegram.ui.ProfileActivity", "processOnClickOrPress", UsernameClickHook(), "hook_unify_username_behavior_process_click_ref", argCount=5)
            except Exception as ex:
                e(f"[hook_setup] HookSetup.hookUnifyUsername: hook install failed: {ex}")
                pass

            ListAdapterClass = self.resolveClass("org.telegram.ui.ProfileActivity$ListAdapter")
            if not ListAdapterClass:
                return

            try:
                self.hookByName("org.telegram.ui.ProfileActivity$ListAdapter", "onBindViewHolder", UsernameRowHook(self), "hook_unify_username_behavior_bind_ref", argCount=2)
            except Exception as ex:
                e(f"[hook_setup] HookSetup.hookUnifyUsername: hook install failed: {ex}")
                pass

        except Exception as ex:
            e(f"[hook_setup] HookSetup.hookUnifyUsername: hook install failed: {ex}")
            pass

    def hookJoinProfile(self):
        try:
            self.hookByName("org.telegram.ui.Delegates.MemberRequestsDelegate", "onItemClick", DirectProfileHook(self), "hook_join_request_direct_profile_ref", argCount=2)

        except Exception as ex:
            e(f"[hook_setup] HookSetup.hookJoinProfile: hook install failed: {ex}")
            pass
