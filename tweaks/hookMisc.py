from base_plugin import hook_filters, HookFilter
import store as settings
from hook_utils import find_class, get_private_field
from java import jclass
from core.qlog import e
from core.utils import getString
from core.dexloader import loadClass
from tweaks.hooksMessages import ViaBotResendHook, EmojiUpdateBlockHook
from tweaks.hooksMisc import SendAsSetupHook, SendAsBlockHook, EditNameOptionsHook, DisableAutoWebLoginHook, DisableEmojiSuggestionsHook, RemoveHttpsHook, LinkPreviewFilter, EnterViewConstructorHook, SendMessageParamsHook, QuantaSettingsHeaderHook, ResetCloudButtonHook


FORWARD_SHEET_BEHAVIOURS = ("default", "classic", "share_alert")


class MiscHooks:
    def hookAccountSwitcher(self):
        try:
            if self._hookGuard("hook_account_switcher_update_send_as_ref", "hook_account_switcher_set_default_send_as_ref"):
                return
            self.hookByName("org.telegram.ui.Components.ChatActivityEnterView", "setDelegate", SendAsSetupHook(self), "hook_account_switcher_update_send_as_ref", argCount=1)
            self.hookByName("org.telegram.messenger.MessagesController", "setDefaultSendAs", SendAsBlockHook(self), "hook_account_switcher_set_default_send_as_ref", argCount=2)
        except BaseException as ex:
            e(f"[hook_setup] HookSetup.hookAccountSwitcher: hook install failed: {ex}")
            pass

    def forwardSheetBehaviour(self):
        try:
            idx = int(settings.get("forward_sheet_behaviour", 0))
        except Exception:
            idx = 0
        if 0 <= idx < len(FORWARD_SHEET_BEHAVIOURS):
            return FORWARD_SHEET_BEHAVIOURS[idx]
        return "default"

    def hookForwardButton(self):
        try:
            from core.qlog import d as logD, e as logE
            if getattr(self, 'fwdbtnHooked', False):
                self._markSeen("hook_forward_button_refs")
                self.reapplyForwardButtonProxy()
                return
            ChatActivityActionsButtonsLayoutClass = self.resolveClass(
                "org.telegram.ui.Components.chat.layouts.ChatActivityActionsButtonsLayout"
            )
            if ChatActivityActionsButtonsLayoutClass is None:
                logE("[fwdbtn] class not found")
                return
            appLoader = ChatActivityActionsButtonsLayoutClass.getClass().getClassLoader()
            fwdBtnClass = loadClass("classes4.dex", "com.quanta.forward.QuantaForwardButton", appLoader)
            loaderClass = jclass("java.lang.ClassLoader").getClass()
            layoutClass = ChatActivityActionsButtonsLayoutClass.getClass()
            setClick = self.findMethodByCount(layoutClass, "setForwardButtonOnClickListener", 1)
            setLong = self.findMethodByCount(layoutClass, "setForwardButtonOnLongClickListener", 1)
            pluginRef = self
            class ForwardClickHook:
                @hook_filters(HookFilter.ArgumentNotNull(0))
                def before_hooked_method(hookSelf, param):
                    try:
                        from core.qlog import d as logD, e as logE
                        logD("[fwdbtn] click setter intercepted!")
                        layout = param.thisObject
                        original = param.args[0]
                        plugin = pluginRef
                        param.args[0] = plugin.makeForwardProxies(original, layout, appLoader)[0]
                        logD("[fwdbtn] click proxy set")
                    except Exception as ex:
                        from core.qlog import e as logE
                        logE(f"[fwdbtn] click hook failed: {ex}")
            fwdBtnClass.getMethod("init", loaderClass).invoke(None, appLoader)
            class ForwardHoldHook:
                @hook_filters(HookFilter.ArgumentNotNull(0))
                def before_hooked_method(hookSelf, param):
                    try:
                        layout = param.thisObject
                        plugin = pluginRef
                        param.args[0] = plugin.makeForwardProxies(None, layout, appLoader)[1]
                    except Exception as ex:
                        e(f"[hook_setup] HookSetup.ForwardHoldHook.hookForwardButton.before_hooked_method failed: {ex}")
                        pass
            fwdbtnRefs = []
            fwdbtnRefs.append(self.trackHook(self.hook_method(setClick, ForwardClickHook())))
            fwdbtnRefs.append(self.trackHook(self.hook_method(setLong, ForwardHoldHook())))
            chatActivityClass = self.resolveClass("org.telegram.ui.ChatActivity")
            if chatActivityClass is not None:
                addToSel = self.findMethodByCount(chatActivityClass.getClass(), "addToSelectedMessages", 3)
                if addToSel is not None:
                    class SelectHook:
                        def before_hooked_method(hookSelf, param):
                            try:
                                pluginRef.reapplyForwardButtonProxy()
                            except Exception:
                                pass
                    fwdbtnRefs.append(self.trackHook(self.hook_method(addToSel, SelectHook())))
            self.hook_forward_button_refs = [r for r in fwdbtnRefs if r]
            self.fwdbtnHooked = True
            logD("[fwdbtn] global hooks installed")
            self.reapplyForwardButtonProxy()
        except Exception as ex:
            from core.qlog import e as logE
            logE(f"[fwdbtn] hook failed: {ex}")

    def makeForwardProxies(self, original, layout, appLoader):
        from core.qlog import d as logD, e as logE
        from elyx import OnClickListener, gen
        from android.view import View
        from java.lang import String as JString
        fwdBtnClass = loadClass("classes4.dex", "com.quanta.forward.QuantaForwardButton", appLoader)
        objClass = jclass("java.lang.Object").getClass()
        loaderClass = jclass("java.lang.ClassLoader").getClass()
        fwdBtnClass.getMethod("init", loaderClass).invoke(None, appLoader)
        plugin = self
        jc = fwdBtnClass
        def forwardTap(v):
            try:
                logD("[fwdbtn] CLICK FIRED!")
                mode = getattr(plugin, 'forwardMode', 'forward')
                logD(f"[fwdbtn] mode={mode}")
                ca = None
                try:
                    from client_utils import get_last_fragment
                    ca = get_last_fragment()
                except Exception as ex:
                    logE(f"[fwdbtn] get fragment failed: {ex}")
                behaviour = plugin.forwardSheetBehaviour()
                jc.getMethod("onClick", View, objClass, View.OnClickListener, JString, JString).invoke(None, v, ca, original, mode, behaviour)
            except Exception as ex:
                logE(f"[fwdbtn] click proxy failed: {ex}")
        ForwardLongTap = gen(View.OnLongClickListener, "onLongClick", return_value=True, default_value=False)
        def forwardLongTap(v):
            try:
                plugin.showForwardModes(v, layout)
            except Exception as ex:
                logE(f"[fwdbtn] dialog failed: {ex}")
            return True
        try:
            plugin.updateForwardText(layout)
        except Exception:
            pass
        return OnClickListener(forwardTap), ForwardLongTap(forwardLongTap)

    def findFieldValue(self, obj, fieldName):
        cls = obj.getClass()
        while cls:
            try:
                f = cls.getDeclaredField(fieldName)
                f.setAccessible(True)
                return f.get(obj)
            except Exception:
                cls = cls.getSuperclass()
        return None

    def reapplyForwardButtonProxy(self):
        try:
            from core.qlog import d as logD, e as logE
            from client_utils import get_last_fragment
            ca = get_last_fragment()
            if ca is None:
                return
            layout = self.findFieldValue(ca, "actionsButtonsLayout")
            if layout is None:
                return
            holder = self.findFieldValue(layout, "forwardButton")
            if holder is None:
                return
            btn = self.findFieldValue(holder, "button")
            if btn is None:
                return
            appLoader = ca.getClass().getClassLoader()
            clickProxy, longProxy = self.makeForwardProxies(None, layout, appLoader)
            btn.setOnClickListener(clickProxy)
            btn.setOnLongClickListener(longProxy)
            logD("[fwdbtn] proxy reapplied to current chat")
        except Exception as ex:
            from core.qlog import e as logE
            logE(f"[fwdbtn] reapply failed: {ex}")

    def hookShareAlertForward(self):
        try:
            from core.qlog import e as logE
            if self._hookGuard("hook_share_alert_open_forward_ref", "hook_share_alert_process_option_ref"):
                return
            chatActivityClass = self.resolveClass("org.telegram.ui.ChatActivity")
            if chatActivityClass is None:
                logE("[sharealert] ChatActivity class not found")
                return
            appLoader = chatActivityClass.getClass().getClassLoader()
            shareAlertClass = loadClass("classes4.dex", "com.quanta.forward.QuantaShareAlert", appLoader)
            boolType = jclass("java.lang.Boolean").TYPE
            objClass = jclass("java.lang.Object").getClass()
            class OpenForwardShareHook:
                def before_hooked_method(hookSelf, param):
                    try:
                        if param.args and bool(param.args[0]):
                            forced = shareAlertClass.getMethod("shouldForceShareSheet", boolType).invoke(None, param.args[0])
                            param.args[0] = forced
                    except Exception as ex:
                        logE(f"[sharealert] openForward rewrite failed: {ex}")
            self.hookByName("org.telegram.ui.ChatActivity", "openForward", OpenForwardShareHook(), "hook_share_alert_open_forward_ref", argCount=1)
            class ProcessSelectedOptionShareHook:
                def before_hooked_method(hookSelf, param):
                    try:
                        if not param.args or int(str(param.args[0])) != 2:
                            return
                        handled = shareAlertClass.getMethod("handleForwardOption", objClass).invoke(None, param.thisObject)
                        if handled:
                            param.setResult(None)
                    except Exception as ex:
                        logE(f"[sharealert] processSelectedOption hook failed: {ex}")
            self.hookByName("org.telegram.ui.ChatActivity", "processSelectedOption", ProcessSelectedOptionShareHook(), "hook_share_alert_process_option_ref", argCount=1)
        except Exception as ex:
            from core.qlog import e as logE
            logE(f"[sharealert] hook install failed: {ex}")

    def showForwardModes(self, buttonView, layout):
        try:
            from core.qlog import d as logD, e as logE
            from org.telegram.ui.ActionBar import AlertDialog, Theme
            from org.telegram.ui.Cells import RadioColorCell
            from org.telegram.messenger import AndroidUtilities
            from android.widget import LinearLayout
            from elyx import OnClickListener
            context = buttonView.getContext()
            builder = AlertDialog.Builder(context)
            builder.setTitle("Forward Mode")
            linear = LinearLayout(context)
            linear.setOrientation(LinearLayout.VERTICAL)
            builder.setView(linear)
            options = ["Forward", "No Quote"]
            modes = ["forward", "no_quote"]
            current = getattr(self, 'forwardMode', 'forward')
            currentIndex = 0
            for i, m in enumerate(modes):
                if m == current:
                    currentIndex = i
                    break
            for i, opt in enumerate(options):
                cell = RadioColorCell(context)
                cell.setPadding(AndroidUtilities.dp(4), 0, AndroidUtilities.dp(4), 0)
                cell.setCheckColor(
                    Theme.getColor(Theme.key_radioBackground),
                    Theme.getColor(Theme.key_dialogRadioBackgroundChecked)
                )
                cell.setTextAndValue(opt, i == currentIndex)
                cell.setBackground(Theme.getSelectorDrawable(False))
                linear.addView(cell)
                def modeClick(index):
                    def chooseMode(v):
                        try:
                            self.forwardMode = modes[index]
                            logD(f"[fwdbtn] mode set: {modes[index]}")
                            self.updateForwardText(layout)
                            builder.getDismissRunnable().run()
                        except Exception as ex:
                            logE(f"[fwdbtn] click failed: {ex}")
                    return chooseMode
                cell.setOnClickListener(OnClickListener(modeClick(i)))
            builder.setNegativeButton("Cancel", None)
            builder.show()
            logD("[fwdbtn] dialog shown")
        except Exception as ex:
            from core.qlog import e as logE
            logE(f"[fwdbtn] dialog failed: {ex}")
            import traceback
            logE(traceback.format_exc())

    def updateForwardText(self, layout):
        try:
            mode = getattr(self, 'forwardMode', 'forward')
            text = getString("forward_button_forward", "Forward")
            if mode == "no_quote":
                text = getString("forward_button_no_quote", "No Quote")
            holder = self.findFieldValue(layout, "forwardButton")
            if not holder:
                return
            tv = self.findFieldValue(holder, "textView")
            if tv:
                tv.setText(text)
                tv.invalidate()
                tv.requestLayout()
        except Exception:
            pass
    def hookMutualContact(self):
        try:
            ProfileActivity = self.resolveClass("org.telegram.ui.ProfileActivity")
            if not ProfileActivity:
                return
            appLoader = ProfileActivity.getClass().getClassLoader()
            mutualClass = loadClass("classes14.dex", "com.quanta.profile.QuantaMutualContact", appLoader)
            objClass = jclass("java.lang.Object")
            longType = jclass("java.lang.Long").TYPE
            onUpdateRows = mutualClass.getMethod("onUpdateRowsIds", objClass)
            getViewType = mutualClass.getMethod("getItemViewType", objClass, longType)
            bindHolder = mutualClass.getMethod("onBindViewHolder", objClass, objClass, longType)

            class ProfileRowsHook:
                def after_hooked_method(hookSelf, param):
                    try:
                        onUpdateRows.invoke(None, param.thisObject)
                    except Exception as ex:
                        e(f"[hook_setup] HookSetup.ProfileRowsHook.hookMutualContact.after_hooked_method: method invoke failed: {ex}")
                        pass
            self.hookByName("org.telegram.ui.ProfileActivity", "updateRowsIds", ProfileRowsHook(), "contact_status_update_rows_hook", argCount=0, priority=0)

            class ProfileTypeHook:
                def before_hooked_method(hookSelf, param):
                    try:
                        vt = getViewType.invoke(None, param.thisObject, param.args[0])
                        vtInt = int(str(vt))
                        if vtInt != -1:
                            param.setResult(jclass("java.lang.Integer")(vtInt))
                            param.returnEarly = True
                    except Exception as ex:
                        e(f"[hook_setup] HookSetup.ProfileTypeHook.hookMutualContact.before_hooked_method: method invoke failed: {ex}")
                        pass
            self.hookByName("org.telegram.ui.ProfileActivity$ListAdapter", "getItemViewType", ProfileTypeHook(), "contact_status_get_item_view_type_hook", argCount=1, priority=0)

            class ProfileBindHook:
                def after_hooked_method(hookSelf, param):
                    try:
                        bindHolder.invoke(None, param.thisObject, param.args[0], param.args[1])
                    except Exception as ex:
                        e(f"[hook_setup] HookSetup.ProfileBindHook.hookMutualContact.after_hooked_method: method invoke failed: {ex}")
                        pass
            self.hookByName("org.telegram.ui.ProfileActivity$ListAdapter", "onBindViewHolder", ProfileBindHook(), "contact_status_bind_view_holder_hook", argCount=2, priority=0)
        except Exception as ex:
            e(f"[hook_setup] HookSetup.hookMutualContact: hook install failed: {ex}")
            pass

    def hookRowMarquee(self):
        try:
            engine = self
            class RowMarqueeHook:
                def after_hooked_method(hookSelf, param):
                    try:
                        engine.applyRowMarquee(param.args[0])
                    except Exception:
                        pass
            self.hookByName("org.telegram.ui.Components.UniversalAdapter", "onBindViewHolder", RowMarqueeHook(), "row_marquee_bind_ref", argCount=2, priority=0)
        except Exception as ex:
            e(f"[hook_setup] HookSetup.hookRowMarquee: hook install failed: {ex}")
            pass

    def hookCollapseArrowClamp(self):
        try:
            engine = self
            class CollapseArrowClampHook:
                def after_hooked_method(hookSelf, param):
                    try:
                        engine.clampCollapseArrow(param.thisObject)
                    except Exception:
                        pass
            self.hookByName("org.telegram.ui.Cells.TextCheckCell2", "onLayout", CollapseArrowClampHook(), "collapse_arrow_clamp_ref", argCount=5, priority=0)
        except Exception as ex:
            e(f"[hook_setup] HookSetup.hookCollapseArrowClamp: hook install failed: {ex}")
            pass

    def clampCollapseArrow(self, cell):
        try:
            from client_utils import get_last_fragment
            fragment = get_last_fragment()
            if fragment is None:
                return
            if "PluginSettingsActivity" not in fragment.getClass().getName():
                return
            plugin = get_private_field(fragment, "plugin")
            if plugin is None or str(plugin.getId()) != "quanta":
                return
            container = cell.getCollapseContainer()
            if container is None:
                return
            width = container.getMeasuredWidth()
            if width <= 0:
                return
            from org.telegram.messenger import AndroidUtilities, LocaleController
            textView = get_private_field(cell, "textView")
            if textView is None:
                return
            if LocaleController.isRTL:
                desired = textView.getLeft() - width - AndroidUtilities.dp(8)
                if desired < AndroidUtilities.dp(67):
                    container.setTranslationX(AndroidUtilities.dp(67))
            else:
                desired = textView.getRight() + AndroidUtilities.dp(8)
                maxX = cell.getWidth() - AndroidUtilities.dp(59) - width - AndroidUtilities.dp(8)
                if desired > maxX:
                    container.setTranslationX(maxX)
        except Exception:
            pass

    def applyRowMarquee(self, holder):
        try:
            from client_utils import get_last_fragment
            fragment = get_last_fragment()
            if fragment is None:
                return
            if "PluginSettingsActivity" not in fragment.getClass().getName():
                return
            plugin = get_private_field(fragment, "plugin")
            if plugin is None or str(plugin.getId()) != "quanta":
                return
            itemView = holder.getClass().getField("itemView").get(holder)
            if itemView is None:
                return
            enabled = bool(settings.get("marquee_rows", True))
            self.marqueeViews(itemView, enabled)
            self.marqueeSelectorValue(itemView, enabled)
        except Exception:
            pass

    def marqueeViews(self, view, enabled):
        try:
            self.marqueeTextView(view, enabled)
        except Exception:
            pass
        try:
            count = view.getChildCount()
        except Exception:
            return
        for idx in range(count):
            try:
                self.marqueeViews(view.getChildAt(idx), enabled)
            except Exception:
                pass

    def marqueeTextView(self, view, enabled):
        try:
            from android.text import TextUtils
            if enabled:
                view.setEllipsize(TextUtils.TruncateAt.MARQUEE)
                view.setMarqueeRepeatLimit(-1)
                view.setSelected(True)
            else:
                view.setEllipsize(TextUtils.TruncateAt.END)
                view.setSelected(False)
        except Exception:
            pass
        try:
            view.setScrollNonFitText(enabled)
        except Exception:
            pass

    def marqueeSelectorValue(self, itemView, enabled):
        try:
            if "TextSettingsCell" not in itemView.getClass().getName():
                return
            value = get_private_field(itemView, "valueTextView")
            if value is None:
                return
            View = jclass("android.view.View")
            overlay = None
            for idx in range(itemView.getChildCount()):
                try:
                    child = itemView.getChildAt(idx)
                    if str(child.getTag()) == "quanta_marquee_value":
                        overlay = child
                        break
                except Exception:
                    pass
            if enabled:
                if value.getVisibility() != View.VISIBLE:
                    if overlay is not None:
                        overlay.setVisibility(View.GONE)
                    return
                if overlay is None:
                    from org.telegram.messenger import LocaleController
                    Gravity = jclass("android.view.Gravity")
                    overlay = jclass("android.widget.TextView")(itemView.getContext())
                    overlay.setTag("quanta_marquee_value")
                    overlay.setLines(1)
                    overlay.setTextSize(jclass("android.util.TypedValue").COMPLEX_UNIT_DIP, 16)
                    overlay.setGravity((Gravity.LEFT if LocaleController.isRTL else Gravity.RIGHT) | Gravity.CENTER_VERTICAL)
                    itemView.addView(overlay, jclass("android.widget.FrameLayout$LayoutParams")(value.getLayoutParams()))
                overlay.setText(value.getText())
                overlay.setTextColor(value.getTextColor())
                self.marqueeTextView(overlay, True)
                value.setTextColor(0)
                overlay.setVisibility(View.VISIBLE)
            else:
                if overlay is not None:
                    overlay.setVisibility(View.GONE)
                    if value.getTextColor() == 0:
                        value.setTextColor(overlay.getCurrentTextColor())
        except Exception:
            pass

    def hookEditFileName(self):
        try:
            self.hookByName("org.telegram.ui.MessageSendPreview", "setItemOptions", EditNameOptionsHook(self), "hook_edit_file_name_ref", argCount=1)
        except Exception as ex:
            e(f"[hook_setup] HookSetup.hookEditFileName: hook install failed: {ex}")
            pass

    def hookForwardComments(self):
        from core.qlog import i as logD
        try:
            if self._hookGuard("hook_send_comments_after_forward_ref", "hook_fwd_after_ref", "hook_fwd_list_ref", "hook_fwd_list2_ref"):
                return
            from tweaks.hooksMessages import ForwardCommentCaptureHook, ForwardCommentSendHook, ForwardCommentFlushHook
            chatCls = self.resolveClass("org.telegram.ui.ChatActivity")
            if chatCls is None:
                logD("[fwdcomment] ERROR: ChatActivity class not found")
                return
            self.hookByName("org.telegram.ui.ChatActivity", "didSelectDialogs", ForwardCommentCaptureHook(self), "hook_send_comments_after_forward_ref", argCount=8)
            self.hookByName("org.telegram.ui.ChatActivity", "forwardMessages", ForwardCommentSendHook(self), "hook_fwd_after_ref", argCount=6)
            try:
                self.hookUnifiedSendMessage()
                try:
                    self.hookByName("org.telegram.messenger.SendMessagesHelper", "sendMessage", ForwardCommentFlushHook(self), "hook_fwd_list_ref", argCount=7)
                except Exception as ex:
                    logD(f"[fwdcomment] list hook failed: {ex}")
                try:
                    self.hookByName("org.telegram.messenger.SendMessagesHelper", "sendMessage", ForwardCommentFlushHook(self), "hook_fwd_list2_ref", argCount=12)
                except Exception as ex:
                    logD(f"[fwdcomment] list2 hook failed: {ex}")
            except Exception as ex:
                logD(f"[fwdcomment] sendMessage hook failed: {ex}")
        except Exception as ex:
            import traceback
            logD(f"[fwdcomment] setup FAILED: {ex}\n{traceback.format_exc()}")

    def hookHideViaBot(self):
        try:
            sendMessagesHelperClass = find_class("org.telegram.messenger.SendMessagesHelper")
            if sendMessagesHelperClass is None:
                return
            
            handler = ViaBotResendHook(self)
            if not self._hookGuard("hook_hide_via_bot_ref"):
                self.hook_hide_via_bot_ref = self.trackHook(self.hook_all_methods(sendMessagesHelperClass, "prepareSendingBotContextResult", handler))
        except Exception as ex:
            e(f"[hook_setup] HookSetup.hookHideViaBot: hook install failed: {ex}")
            pass

    def hookEmojiSuggestions(self):
        try:
            if getattr(self, 'emojiSuggestionsHooked', False):
                self._markSeen("hook_disable_emoji_suggestions_ref")
                self._markSeen("hook_emoji_suggestions_extra_refs")
                return
            suggestClass = self.resolveClass("org.telegram.ui.Components.SuggestEmojiView")
            if not suggestClass:
                return
            suggestJava = suggestClass.getClass()
            self.hookByName("org.telegram.ui.Components.SuggestEmojiView", "update", DisableEmojiSuggestionsHook(), "hook_disable_emoji_suggestions_ref", argCount=0)
            extraRefs = []
            fireUpdateMethod = self.findMethodByCount(suggestJava, "fireUpdate", 0)
            if fireUpdateMethod is not None:
                extraRefs.append(self.trackHook(self.hook_method(fireUpdateMethod, EmojiUpdateBlockHook())))
            searchKeywordsMethod = self.findMethodByCount(suggestJava, "searchKeywords", 1)
            if searchKeywordsMethod is not None:
                extraRefs.append(self.trackHook(self.hook_method(searchKeywordsMethod, DisableEmojiSuggestionsHook())))
            searchAnimatedMethod = self.findMethodByCount(suggestJava, "searchAnimated", 1)
            if searchAnimatedMethod is not None:
                extraRefs.append(self.trackHook(self.hook_method(searchAnimatedMethod, DisableEmojiSuggestionsHook())))
            self.hook_emoji_suggestions_extra_refs = extraRefs
            self.emojiSuggestionsHooked = True
        except Exception as ex:
            e(f"[hook_setup] HookSetup.hookEmojiSuggestions: hook install failed: {ex}")
            pass

    def hookRemoveHttps(self):
        try:
            self.hookByName("android.content.ClipboardManager", "setPrimaryClip", RemoveHttpsHook(), "hook_remove_https_from_links_ref", argCount=1)
        except Exception as ex:
            e(f"[hook_setup] HookSetup.hookRemoveHttps: hook install failed: {ex}")
            pass

    def hookLinkPreview(self):
        try:
            self.hookChatSearchLinks()
            self.hookEnterView()
            self.hookSendParams()
        except Exception as ex:
            e(f"[hook_setup] HookSetup.hookLinkPreview failed: {ex}")
            pass

    def hookChatSearchLinks(self):
        try:
            self.hookByName("org.telegram.ui.ChatActivity", "searchLinks", LinkPreviewFilter(self), "hook_search_links_ref", argCount=2)
        except Exception as ex:
            e(f"[hook_setup] HookSetup.hookChatSearchLinks: hook install failed: {ex}")
            pass

    def hookEnterView(self):
        try:
            if self._hookGuard("hook_enter_view_constructor_ref"):
                return
            ChatActivityEnterView = self.resolveClass("org.telegram.ui.Components.ChatActivityEnterView")
            if not ChatActivityEnterView:
                return

            constructors = ChatActivityEnterView.getClass().getDeclaredConstructors()
            self.hook_enter_view_constructor_ref = []
            for constructor in constructors:
                try:
                    constructor.setAccessible(True)
                    ref = self.trackHook(self.hook_method(constructor, EnterViewConstructorHook()))
                    if ref:
                        self.hook_enter_view_constructor_ref.append(ref)
                except:
                    continue
                    
        except Exception as ex:
            e(f"[hook_setup] HookSetup.hookEnterView: hook install failed: {ex}")
            pass

    def hookSendParams(self):
        try:
            if self._hookGuard("hook_send_message_params_ref"):
                return
            SendMessagesHelper = self.resolveClass("org.telegram.messenger.SendMessagesHelper")
            if not SendMessagesHelper:
                return

            innerClasses = SendMessagesHelper.getClass().getDeclaredClasses()
            SendMessageParams = None
            for innerClass in innerClasses:
                if innerClass.getSimpleName() == "SendMessageParams":
                    SendMessageParams = innerClass
                    break

            if not SendMessageParams:
                return

            methods = SendMessageParams.getDeclaredMethods()
            self.hook_send_message_params_ref = []
            for method in methods:
                try:
                    if method.getName() == "of" and method.getReturnType() == SendMessageParams:
                        method.setAccessible(True)
                        ref = self.trackHook(self.hook_method(method, SendMessageParamsHook()))
                        if ref:
                            self.hook_send_message_params_ref.append(ref)
                except:
                    continue
                    
        except Exception as ex:
            e(f"[hook_setup] HookSetup.hookSendParams: hook install failed: {ex}")
            pass

    def hookAutoLogin(self):
        try:
            if self._hookGuard("hook_disable_auto_web_login_ref"):
                return
            BrowserClass = find_class("org.telegram.messenger.browser.Browser")
            if not BrowserClass:
                return

            javaBrowserClass = BrowserClass.getClass()
            contextCls = find_class("android.content.Context")
            uriCls = find_class("android.net.Uri")
            stringCls = find_class("java.lang.String")
            progressCls = find_class("org.telegram.messenger.browser.Browser$Progress")
            boolType = jclass("java.lang.Boolean").TYPE
            if not all([contextCls, uriCls, stringCls, progressCls]):
                return

            hook = DisableAutoWebLoginHook(self)
            refs = []

            def hookCandidate(name, *paramTypes):
                try:
                    classes = []
                    for c in paramTypes:
                        if str(c.getClass().getName()) == "java.lang.Class":
                            classes.append(c)
                        else:
                            classes.append(c.getClass())
                    m = javaBrowserClass.getDeclaredMethod(name, *classes)
                    m.setAccessible(True)
                    refs.append(self.hook_method(m, hook))
                except Exception as ex:
                    e(f"[hook_setup] HookSetup.hookAutoLogin.hookCandidate: hook install failed: {ex}")
                    pass

            B = boolType
            hookCandidate("openUrlInSystemBrowser", contextCls, stringCls)
            hookCandidate("openUrl", contextCls, stringCls)
            hookCandidate("openUrl", contextCls, uriCls)
            hookCandidate("openUrl", contextCls, stringCls, B)
            hookCandidate("openUrl", contextCls, uriCls, B)
            hookCandidate("openUrl", contextCls, stringCls, B, B)
            hookCandidate("openUrl", contextCls, uriCls, B, B)
            hookCandidate("openUrl", contextCls, uriCls, B, B, progressCls)
            hookCandidate("openUrl", contextCls, uriCls,
                     B, B, B,
                     progressCls, stringCls,
                     B, B, B)

            if refs:
                self.hook_disable_auto_web_login_ref = [self.trackHook(r) for r in refs if r]
        except Exception as ex:
            e(f"[hook_setup] HookSetup.hookAutoLogin: hook install failed: {ex}")
            pass

    def hookSettingsHeader(self):
        try:
            if self._hookGuard("hook_settings_header_ref"):
                return
            self.hookByName("com.exteragram.messenger.plugins.ui.PluginSettingsActivity", "fillItems", QuantaSettingsHeaderHook(self), "hook_settings_header_ref", argCount=2)
        except Exception as ex:
            e(f"[settings] header hook failed: {ex}")

    def hookResetCloudButton(self):
        try:
            if self._hookGuard("hook_reset_cloud_ref"):
                return
            self.hookByName("com.exteragram.messenger.plugins.ui.PluginSettingsActivity", "createView", ResetCloudButtonHook(self), "hook_reset_cloud_ref", argCount=1)
        except Exception as ex:
            e(f"[settings] reset cloud hook failed: {ex}")

    def hookReplyPrivate(self):
        self.menuGate("enable_reply_private_chat", "_reply_private_menu_handle", self.updateReplyMenu)

    def unhookReplyPrivate(self):
        self.menuUnhook("_reply_private_menu_handle")

    def hookNoQuote(self):
        self.menuGate("enable_no_quote_forward", "_no_quote_menu_handle", self.updateNoQuoteMenu)

    def hookExpandedQuotes(self):
        try:
            if self._hookGuard("hookExpandedQuotesRef"):
                return
            QuoteSpanClass = self.resolveClass("org.telegram.ui.Components.QuoteSpan")
            if not QuoteSpanClass:
                return
            BooleanClass = jclass("java.lang.Boolean")

            class ExpandedQuotesHook:
                def before_hooked_method(hookSelf, param):
                    try:
                        if len(param.args) > 3:
                            param.args[3] = BooleanClass(False)
                    except Exception:
                        pass

            self.hookExpandedQuotesRef = self.trackHook(self.hook_all_methods(
                QuoteSpanClass,
                "putQuote",
                ExpandedQuotesHook()
            ))
        except BaseException as ex:
            e(f"[hook_setup] HookSetup.hookExpandedQuotes: hook install failed: {ex}")
            pass

    def hookFeedRemove(self):
        self.menuGate("enable_remove_from_feed", "_remove_from_feed_menu_handle", self.updateFeedMenu)

    def unhookFeedRemove(self):
        self.menuUnhook("_remove_from_feed_menu_handle")

    def updateFeedMenu(self):
        try:
            if getattr(self, '_remove_from_feed_menu_handle', None):
                return
            from core.utils import getString
            from org.telegram.messenger import R as R_tg
            icon = getattr(R_tg.drawable, 'menu_hide_gift', R_tg.drawable.msg_message_s)
            self.menuRegister("_remove_from_feed_menu_handle",
                text=getString("remove_from_feed", "Remove"),
                option_id=2046,
                icon_res=icon,
                condition_predicate=self.canRemoveFromFeed,
                on_click=self.removeFromFeed,
                insert_at_top=False
            )
        except BaseException as ex:
            e(f"[hook_setup] HookSetup.updateFeedMenu failed: {ex}")
            pass

    def canRemoveFromFeed(self, message, chat_activity=None):
        try:
            if message is None:
                return False
            if not self.gated("enable_remove_from_feed", False):
                return False
            if chat_activity is not None:
                try:
                    if not chat_activity.isFeedSearch():
                        return False
                except:
                    return False
            else:
                return False
            if message.getDialogId() >= 0:
                return False
            try:
                from com.exteragram.messenger.feed import FeedConfig
            except:
                return False
            return True
        except:
            return False

    def removeFromFeed(self, chat_activity, message):
        try:
            if not chat_activity or not message:
                return
            dialogId = message.getDialogId()
            if dialogId >= 0:
                return
            account = chat_activity.getCurrentAccount()
            from com.exteragram.messenger.feed import FeedConfig
            config = FeedConfig.getInstance(account)
            if config.isExcluded(dialogId):
                return
            try:
                chat = chat_activity.getMessagesController().getChat(-dialogId)
                title = chat.title if chat is not None else ""
                chat_activity.hideFeedChannelWithUndo(dialogId, title)
            except:
                config.setExcluded(dialogId, True)
                try:
                    from com.exteragram.messenger.feed import FeedController
                    FeedController.getInstance(account).markConfigApplied()
                except BaseException as ex:
                    e(f"[hook_setup] HookSetup.removeFromFeed failed: {ex}")
                    pass
        except BaseException as ex:
            e(f"[hook_setup] HookSetup.removeFromFeed: controller lookup failed: {ex}")
            pass

    def unhookNoQuote(self):
        self.menuUnhook("_no_quote_menu_handle")

    def updateNoQuoteMenu(self):
        try:
            if getattr(self, '_no_quote_menu_handle', None):
                return
            from core.utils import getString
            from org.telegram.messenger import R as R_tg
            self.menuRegister("_no_quote_menu_handle",
                text=getString("no_quote_forward", "NoQuote forward"),
                option_id=9999,
                icon_res=R_tg.drawable.media_share,
                condition_predicate=self.canNoQuote,
                on_click=self.forwardNoQuote,
                insert_at_top=True
            )
        except BaseException as ex:
            e(f"[hook_setup] HookSetup.updateNoQuoteMenu failed: {ex}")
            pass

    def canNoQuote(self, message):
        try:
            if message is None:
                return False
            if not self.gated("enable_no_quote_forward", False):
                return False
            from org.telegram.tgnet import TLRPC
            if hasattr(message, 'messageOwner') and isinstance(message.messageOwner, TLRPC.TL_messageService):
                return False
            if hasattr(message, 'messageOwner') and message.messageOwner:
                mo = message.messageOwner
                if (hasattr(mo, 'send_state') and mo.send_state == 2) or (hasattr(mo, 'id') and mo.id < 0):
                    return False
            if hasattr(message, 'scheduled') and message.scheduled:
                return False
            return True
        except:
            return False

    def forwardNoQuote(self, chat_activity, message):
        from core.qlog import e as logE
        try:
            if not chat_activity or not message:
                return
            from java.lang import String as JString
            appLoader = chat_activity.getClass().getClassLoader()
            cls = loadClass("classes4.dex", "com.quanta.forward.QuantaNoQuoteForward", appLoader)
            objClass = jclass("java.lang.Object").getClass()
            loaderClass = jclass("java.lang.ClassLoader").getClass()
            behaviour = self.forwardSheetBehaviour()
            result = cls.getMethod("forwardWithoutQuote", objClass, objClass, loaderClass, JString).invoke(None, chat_activity, message, appLoader, behaviour)
            logE(f"[noquote] java result: {result}")
        except Exception as ex:
            import traceback
            logE(f"[noquote] FAILED: {ex}\n{traceback.format_exc()}")

    def updateReplyMenu(self):
        try:
            if self.gated("enable_reply_private_chat", False):
                if getattr(self, '_reply_private_menu_handle', None):
                    return
                from core.utils import getString
                from org.telegram.messenger import R as R_tg
                self.menuRegister("_reply_private_menu_handle",
                    text=getString("reply_in_private_chat", "Reply in private chat"),
                    option_id=2033,
                    icon_res=R_tg.drawable.msg_reply_solar,
                    condition_predicate=self.canReplyPrivate,
                    on_click=self.replyPrivately,
                    insert_at_top=False,
                    position_before=13
                )
            else:
                self.unhookReplyPrivate()
        except BaseException as ex:
            e(f"[hook_setup] HookSetup.updateReplyMenu: settings read failed: {ex}")
            pass

    def canReplyPrivate(self, message):
        try:
            if message is None:
                return False
            if not self.gated("enable_reply_private_chat", False):
                return False
            if message.isOut():
                return False
            if not self.isGroupChat(message):
                return False
            fromId = getattr(message.messageOwner, 'from_id', None)
            return bool(fromId and getattr(fromId, 'user_id', 0))
        except:
            return False

    def isGroupChat(self, message):
        try:
            if not message or not message.messageOwner:
                return False
            peerId = message.messageOwner.peer_id
            chatId = getattr(peerId, 'channel_id', 0) or getattr(peerId, 'chat_id', 0) or 0
            return chatId != 0
        except:
            return False

    def replyPrivately(self, chat_activity, message, grouped_messages=None):
        try:
            if not message or not chat_activity:
                return
            senderId = message.messageOwner.from_id.user_id if message.messageOwner.from_id else 0
            if not senderId:
                return
            from android.os import Bundle
            from org.telegram.ui import ChatActivity
            chatArgs = Bundle()
            chatArgs.putLong("user_id", senderId)
            privateChat = ChatActivity(chatArgs)
            chat_activity.presentFragment(privateChat)
            try:
                if (getattr(privateChat, 'chatActivityEnterView', None) is not None and
                    getattr(chat_activity, 'chatActivityEnterView', None) is not None):
                    originalText = chat_activity.chatActivityEnterView.getFieldText()
                    if originalText:
                        privateChat.chatActivityEnterView.setFieldText(originalText)
                privateChat.replyingTopMessage = message
                privateChat.showFieldPanelForReplyQuote(message, None)
            except BaseException as ex:
                e(f"[hook_setup] HookSetup.replyPrivately failed: {ex}")
                pass
        except BaseException as ex:
            e(f"[hook_setup] HookSetup.replyPrivately: present fragment failed: {ex}")
            pass
