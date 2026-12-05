import weakref
from base_plugin import hook_filters, HookFilter
from hook_utils import get_private_field
from java import jclass
from core.qlog import d, i, e
from core.utils import getString
from tweaks.hooksChats import FabSettingsHook, ActivityCleanupHook, DialogBotButtonHook, SwipePreventionHook, UpdateBotButtonHook, BackBadgeHook, BadgeCleanupHook
from tweaks.hooksMessages import StarReactionMenuHook, StarReactionListHook, StarBadgeClearHook, StarReactionCountsHook, DownloadVisibilityHook, TypingInsteadStickerHook
from tweaks.hooksMisc import ScheduleRefreshHook, SchedulePinHook, BirthdayAlertHook, ArticleSwipeHook, WebAppSwipeHook, ProcessExternalUrlHook


class ArticleViewerShareHook:
    def before_hooked_method(self, param):
        try:
            if not param.args:
                return
            dialog = param.args[0]
            if dialog is None:
                return
            if dialog.getClass().getName() != "org.telegram.ui.Components.ShareAlert":
                return
            viewer = param.thisObject
            if viewer is None:
                return
            pages = viewer.pages
            if pages is None or len(pages) == 0:
                return
            adapter = pages[0].adapter
            if adapter is None:
                return
            currentPage = get_private_field(adapter, "currentPage")
            if currentPage is None:
                return
            if currentPage.url != "logs.txt":
                return
            from quanta.logViewer import shareLogs
            shareLogs()
            param.setResult(None)
        except Exception as ex:
            e(f"[hook_setup] ArticleViewerShareHook failed: {ex}")
            pass


class DialogHooks:
    def hookDialogs(self):
        try:
            if not self.hookByName("org.telegram.ui.DialogsActivity", "onResume", FabSettingsHook(self), "hook_dialogs_ref", argCount=0):
                return

            try:
                self.hookByName("org.telegram.ui.DialogsActivity", "onDestroy", ActivityCleanupHook(self, "before"), "hook_dialogs_destroy_ref", argCount=0)
            except Exception as ex:
                e(f"[hook_setup] HookSetup.hookDialogs: hook install failed: {ex}")
                pass

        except Exception as ex:
            e(f"[hook_setup] HookSetup.hookDialogs: hook install failed: {ex}")
            pass

    def hookDialogCell(self):
        try:
            self.hookByName("org.telegram.ui.Cells.DialogCell", "setOpenBotButton", DialogBotButtonHook(self), "hook_dialog_cell_ref", argCount=1)
        except Exception as ex:
            e(f"[hook_setup] HookSetup.hookDialogCell: class resolve failed: {ex}")
            pass

    def hookSwipeGuard(self):
        try:
            if not self.hookByName("org.telegram.ui.ChatActivity", "isSwipeBackEnabled", SwipePreventionHook(self), "hook_swipe_prevention_ref", argCount=1):
                return
        except Exception as ex:
            e(f"[hook_setup] HookSetup.hookSwipeGuard: hook install failed: {ex}")
            pass

    def hookArticleViewer(self):
        try:
            self.hookByName("org.telegram.ui.ArticleViewer$WindowView", "handleTouchEvent", ArticleSwipeHook(self), "hook_article_viewer_ref", argCount=1)
        except Exception as ex:
            e(f"[hook_setup] HookSetup.hookArticleViewer: hook install failed: {ex}")
            pass

    def hookArticleViewerShare(self):
        try:
            self.hookByName("org.telegram.ui.ArticleViewer", "showDialog", ArticleViewerShareHook(), "hook_article_viewer_share_ref", argCount=1)
        except Exception as ex:
            e(f"[hook_setup] HookSetup.hookArticleViewerShare: hook install failed: {ex}")
            pass

    def hookWebAppSwipe(self):
        try:
            swipeCls = self.resolveClass("org.telegram.ui.bots.ChatAttachAlertBotWebViewLayout$WebViewSwipeContainer")
            contextClass = jclass("android.content.Context")
            method = swipeCls.getClass().getDeclaredConstructor(contextClass)
            if not self._hookGuard("hook_webapp_swipe_prevention_ref"):
                ref = self.trackHook(self.hook_method(method, WebAppSwipeHook(self)))
                self.hook_webapp_swipe_prevention_ref = ref
        except Exception as ex:
            e(f"[hook_setup] HookSetup.hookWebAppSwipe: hook install failed: {ex}")
            pass

    def hookDownloads(self):
        try:
            self.hookByName("org.telegram.messenger.DownloadController", "hasUnviewedDownloads", DownloadVisibilityHook(self), "hook_download_manager_ref", argCount=0)
        except Exception as ex:
            e(f"[hook_setup] HookSetup.hookDownloads failed: {ex}")
            pass

    def hookBirthdayAlert(self):
        try:
            self.hookByName("org.telegram.ui.DialogsActivity", "updateDialogsHint", BirthdayAlertHook(self), "hook_birthday_alert_ref", argCount=0)
        except Exception as ex:
            e(f"[hook_setup] HookSetup.hookBirthdayAlert failed: {ex}")
            pass

    def hookStarMenu(self):
        try:
            self.hookByName("org.telegram.ui.Components.ReactionsContainerLayout", "setMessage", StarReactionMenuHook(self), "hook_star_reaction_menu_ref", argCount=3)

            self.hookByName("org.telegram.ui.Components.ReactionsContainerLayout", "setVisibleReactionsList", StarReactionListHook(self), "hook_star_reaction_visible_list_ref", argCount=2)

            self.hookByName("org.telegram.ui.Components.ReactionsContainerLayout", "dispatchDraw", StarBadgeClearHook(self), "hook_star_reaction_gradient_ref", argCount=1)

        except Exception as ex:
            e(f"[hook_setup] HookSetup.hookStarMenu: hook install failed: {ex}")
            pass

    def hookStarLayout(self):
        try:
            self.hookByName("org.telegram.ui.Components.Reactions.ReactionsLayoutInBubble", "setMessage", StarReactionCountsHook(self), "hook_star_reaction_layout_draw_ref", argCount=4)
        except Exception as ex:
            e(f"[hook_setup] HookSetup.hookStarLayout: hook install failed: {ex}")
            pass

    def removeStarHooks(self):
        for refAttr in ("hook_star_reaction_menu_ref", "hook_star_reaction_visible_list_ref", "hook_star_reaction_gradient_ref", "hook_star_reaction_layout_draw_ref"):
            ref = getattr(self, refAttr, None)
            if ref:
                self.unhook_method(ref)
                setattr(self, refAttr, None)

    def hookSendTyping(self):
        try:
            if self._hookGuard("hook_send_typing_refs"):
                return
            method = self.findMethodByCount(jclass("org.telegram.messenger.MessagesController").getClass(), "sendTyping", 5)
            if method is None:
                return
            ref = self.trackHook(self.hook_method(method, TypingInsteadStickerHook(self)))

            if ref:
                if not getattr(self, 'hook_send_typing_refs', None):
                    self.hook_send_typing_refs = []
                self.hook_send_typing_refs.append(ref)
        except Exception as ex:
            e(f"[hook_setup] HookSetup.hookSendTyping: hook install failed: {ex}")
            pass

    def hookBotButton(self):
        try:
            self.hookByName("org.telegram.ui.Components.ChatActivityEnterView", "updateBotButton", UpdateBotButtonHook(self), "hook_update_bot_button_ref", argCount=1)
        except Exception as ex:
            e(f"[hook_setup] HookSetup.hookBotButton: class lookup failed: {ex}")
            pass

    def hookUnreadBadge(self):
        try:
            self.hookByName("org.telegram.ui.ChatActivity", "onFragmentDestroy", BadgeCleanupHook(self), "destroy_hook_ref", argCount=0)
            self.hookByName("org.telegram.ui.ChatActivity", "onResume", BackBadgeHook(self), "resume_hook_ref", argCount=0)
        except BaseException as ex:
            e(f"[hook_setup] HookSetup.hookUnreadBadge: hook install failed: {ex}")
            pass

    def hookExternalUrl(self):
        try:
            self.hookByName("org.telegram.ui.ChatActivity", "processExternalUrl", ProcessExternalUrlHook(self), "hook_process_external_url_ref", argCount=6)
        except Exception as ex:
            e(f"[hook_setup] HookSetup.hookExternalUrl: class resolve failed: {ex}")
            pass

    def hookScheduleButton(self):
        try:
            self.hookByName("org.telegram.ui.Components.ChatActivityEnterView", "updateScheduleButton", SchedulePinHook(self), "hook_always_visible_schedule_button_ref", argCount=1)
            self.hookByName("org.telegram.ui.Components.ChatActivityEnterView", "checkSendButton", ScheduleRefreshHook(self), "hook_check_send_button_ref", argCount=1)

        except Exception as ex:
            i(f"Error hooking always visible schedule button: {ex}")

    def hookSelectAllMedia(self):
        try:
            if self._hookGuard("hook_select_all_media_ref"):
                return
            SharedMediaLayoutClass = self.resolveClass("org.telegram.ui.Components.SharedMediaLayout")
            if not SharedMediaLayoutClass:
                return

            pluginRef = weakref.ref(self)

            class MediaSelectAllHook:
                @hook_filters(HookFilter.Condition("param.thisObject != null"))
                def after_hooked_method(self, param):
                    try:
                        plugin = pluginRef()
                        if plugin:
                            plugin.addSelectAllButton(param.thisObject)
                    except Exception as ex:
                        e(f"[hook_setup] HookSetup.MediaSelectAllHook.hookSelectAllMedia.after_hooked_method failed: {ex}")
                        pass
            self.hook_select_all_media_ref = []
            for constructor in SharedMediaLayoutClass.getClass().getDeclaredConstructors():
                if len(constructor.getParameterTypes()) >= 5:
                    constructor.setAccessible(True)
                    ref = self.trackHook(self.hook_method(constructor, MediaSelectAllHook()))
                    if ref:
                        self.hook_select_all_media_ref.append(ref)
        except BaseException as ex:
            e(f"[hook_setup] HookSetup.hookSelectAllMedia: hook install failed: {ex}")
            pass

    def hookSelectAllDialogs(self):
        try:
            from org.telegram.messenger import R as R_tg
            DialogsActivityCls = self.resolveClass("org.telegram.ui.DialogsActivity")
            if DialogsActivityCls is None:
                return
            CreateActionMode = self.findMethodByCount(DialogsActivityCls.getClass(), "createActionMode", 1)
            ActionBarMenuCls = self.resolveClass("org.telegram.ui.ActionBar.ActionBarMenu")
            if ActionBarMenuCls is None:
                return
            OnItemClick = self.findMethodByCount(ActionBarMenuCls.getClass(), "onItemClick", 1)
            if CreateActionMode is None or OnItemClick is None:
                return

            pluginRef = weakref.ref(self)

            class AddSelectAllMenuHook:
                @hook_filters(HookFilter.Condition("param.thisObject != null"))
                def after_hooked_method(self, param):
                    try:
                        plugin = pluginRef()
                        if plugin is None:
                            return
                        dlg = param.thisObject
                        actionBar = getattr(dlg, "actionBar", None)
                        if actionBar is None:
                            return
                        actionMode = actionBar.getActionMode()
                        if actionMode is None:
                            return
                        hc = actionMode.hashCode()
                        if hc in plugin.selectAllAddedModes:
                            return
                        otherItem = None
                        for i in range(actionMode.getChildCount()):
                            try:
                                child = actionMode.getChildAt(i)
                                if child is not None and child.getClass().getName().endswith("ActionBarMenuItem"):
                                    if hasattr(child, "hasSubMenu") and child.hasSubMenu():
                                        otherItem = child
                                        break
                            except Exception as ex:
                                e(f"[hook_setup] HookSetup.AddSelectAllMenuHook.hookSelectAllDialogs.after_hooked_method: class lookup failed: {ex}")
                                pass
                        if otherItem is None:
                            return
                        try:
                            popup = get_private_field(otherItem, "popupLayout")
                            if popup is not None:
                                for k in range(popup.getItemsCount()):
                                    v = popup.getItemAt(k)
                                    if v is not None and v.getTag() == plugin.selectAllId:
                                        plugin.selectAllAddedModes.add(hc)
                                        return
                        except Exception as ex:
                            e(f"[hook_setup] HookSetup.AddSelectAllMenuHook.hookSelectAllDialogs.after_hooked_method: field read failed: {ex}")
                            pass
                        title = getString("select_all", "Select all")
                        otherItem.addSubItem(plugin.selectAllId, R_tg.drawable.msg_select_between_solar, title)
                        plugin.selectAllAddedModes.add(hc)
                    except Exception as ex:
                        e(f"[hook_setup] HookSetup.AddSelectAllMenuHook.hookSelectAllDialogs.after_hooked_method: field read failed: {ex}")
                        pass

            class SelectAllClickHook:
                def before_hooked_method(self, param):
                    try:
                        plugin = pluginRef()
                        if plugin is None:
                            return
                        itemId = int(param.args[0])
                        if itemId != plugin.selectAllId:
                            return
                        menu = param.thisObject
                        actionBar = get_private_field(menu, "parentActionBar")
                        if actionBar is None:
                            return
                        fragment = get_private_field(actionBar, "parentFragment")
                        if fragment is None:
                            return
                        fname = fragment.getClass().getName()
                        if fname != "org.telegram.ui.DialogsActivity":
                            return
                        dlg = fragment
                        selected = get_private_field(dlg, "selectedDialogs")
                        if selected is None:
                            return
                        LongCls = plugin.resolveClass("java.lang.Long")
                        mc = dlg.getMessagesController()
                        dialogsDict = get_private_field(mc, "dialogs_dict")
                        if dialogsDict is None:
                            return
                        added = 0
                        try:
                            sz = dialogsDict.size()
                            for idx in range(sz):
                                try:
                                    dObj = dialogsDict.valueAt(idx)
                                    did = dObj.id
                                    lid = LongCls.valueOf(did)
                                    if not selected.contains(lid):
                                        selected.add(lid)
                                        added += 1
                                except Exception as ex:
                                    e(f"[hook_setup] HookSetup.SelectAllClickHook.hookSelectAllDialogs.before_hooked_method failed: {ex}")
                                    pass
                        except Exception as ex:
                            e(f"[hook_setup] HookSetup.SelectAllClickHook.hookSelectAllDialogs.before_hooked_method failed: {ex}")
                            pass
                        try:
                            BooleanCls = plugin.resolveClass("java.lang.Boolean")
                            updateCounters = plugin.declaredMethod(dlg.getClass(), "updateCounters", BooleanCls.TYPE)
                            if updateCounters is not None:
                                updateCounters.invoke(dlg, False)
                        except Exception as ex:
                            e(f"[hook_setup] HookSetup.SelectAllClickHook.hookSelectAllDialogs.before_hooked_method: class resolve failed: {ex}")
                            pass
                        try:
                            countTv = get_private_field(dlg, "selectedDialogsCountTextView")
                            if countTv is not None:
                                countTv.setNumber(selected.size(), True)
                        except Exception as ex:
                            d(f"[hook_setup] HookSetup.SelectAllClickHook.hookSelectAllDialogs.before_hooked_method: field read failed: {ex}")
                            pass
                        try:
                            viewPages = get_private_field(dlg, "viewPages")
                            if viewPages is not None:
                                vp0 = viewPages[0]
                                listView = get_private_field(vp0, "listView")
                                if listView is not None:
                                    adapter = listView.getAdapter()
                                    if adapter is not None:
                                        adapter.notifyDataSetChanged()
                        except Exception as ex:
                            e(f"[hook_setup] HookSetup.SelectAllClickHook.hookSelectAllDialogs.before_hooked_method: field read failed: {ex}")
                            pass
                    except Exception as ex:
                        e(f"[hook_setup] HookSetup.SelectAllClickHook.hookSelectAllDialogs.before_hooked_method: class resolve failed: {ex}")
                        pass

            if not self._hookGuard("hook_select_all_menu_ref"):
                r1 = self.trackHook(self.hook_method(CreateActionMode, AddSelectAllMenuHook()))
                self.hook_select_all_menu_ref = r1
            if not self._hookGuard("hook_select_all_click_ref"):
                r2 = self.trackHook(self.hook_method(OnItemClick, SelectAllClickHook(), priority=10))
                self.hook_select_all_click_ref = r2
        except Exception as ex:
            e(f"[hook_setup] HookSetup.hookSelectAllDialogs: hook install failed: {ex}")
            pass

    def selectAllMedia(self, sharedMediaLayout):
        try:
            mediaPages = get_private_field(sharedMediaLayout, "mediaPages")
            if not mediaPages:
                return
            scrollSlidingTab = get_private_field(sharedMediaLayout, "scrollSlidingTextTabStrip")
            currentTabId = scrollSlidingTab.getCurrentTabId() if scrollSlidingTab else 0
            currentPage = None
            for page in mediaPages:
                if page:
                    pt = get_private_field(page, "selectedType")
                    if pt == currentTabId:
                        currentPage = page
                        break
            if not currentPage:
                return
            listView = get_private_field(currentPage, "listView")
            selectedFiles = get_private_field(sharedMediaLayout, "selectedFiles")
            dialogId = get_private_field(sharedMediaLayout, "dialog_id")
            sharedMediaData = get_private_field(sharedMediaLayout, "sharedMediaData")
            if not listView or not selectedFiles or not sharedMediaData:
                return
            mediaType = get_private_field(currentPage, "selectedType")
            if mediaType >= len(sharedMediaData):
                return
            messages = get_private_field(sharedMediaData[mediaType], "messages")
            if not messages:
                return
            self.scrollSelect(sharedMediaLayout, currentPage, selectedFiles, dialogId, sharedMediaData, mediaType)
        except Exception as ex:
            e(f"[hook_setup] HookSetup.selectAllMedia: field read failed: {ex}")
            pass

    def scrollSelect(self, sharedMediaLayout, currentPage, selectedFiles, dialogId, sharedMediaData, mediaType):
        try:
            from android_utils import run_on_ui_thread
            listView = get_private_field(currentPage, "listView")
            if not listView:
                return
            data = sharedMediaData[mediaType]
            totalCountArr = get_private_field(data, "totalCount")
            totalCount = totalCountArr[0] if totalCountArr else 0
            state = {"index": 0, "load_attempts": 0}
            MAX_LOAD_ATTEMPTS = 30
            MAX_SELECTION = 100
            sharedMediaRef = weakref.ref(sharedMediaLayout)
            def atEnd():
                try:
                    er = get_private_field(data, "endReached")
                    return er[0] if er else True
                except:
                    return True
            def loadMore():
                try:
                    sml = sharedMediaRef()
                    if not sml:
                        return False
                    er = get_private_field(data, "endReached")
                    if er and er[0]:
                        return False
                    loading = get_private_field(data, "loading")
                    if loading:
                        return True
                    profileActivity = get_private_field(sml, "profileActivity")
                    if not profileActivity:
                        return False
                    mdc = profileActivity.getMediaDataController()
                    if not mdc:
                        return False
                    maxId = get_private_field(data, "max_id")
                    maxId0 = maxId[0] if maxId else 0
                    topicId = 0
                    try:
                        topicId = get_private_field(sml, "topicId") or 0
                    except BaseException as ex:
                        d(f"[hook_setup] HookSetup.scrollSelect.loadMore: field read failed: {ex}")
                        pass
                    classGuid = profileActivity.getClassGuid()
                    reqIdx = get_private_field(data, "requestIndex") or 0
                    mdc.loadMedia(dialogId, 100, maxId0, 0, mediaType, topicId, 1, classGuid, reqIdx, None, None)
                    return True
                except:
                    return False
            def finish():
                try:
                    sml = sharedMediaRef()
                    if not sml:
                        return
                    tv = get_private_field(sml, "selectedMessagesCountTextView")
                    if tv:
                        tv.setNumber(selectedFiles[0].size() + selectedFiles[1].size(), True)
                    adapter = listView.getAdapter()
                    if adapter:
                        adapter.notifyDataSetChanged()
                except BaseException as ex:
                    e(f"[hook_setup] HookSetup.scrollSelect.finish: field read failed: {ex}")
                    pass
            def step():
                try:
                    sml = sharedMediaRef()
                    if not sml:
                        return
                    messagesNow = get_private_field(data, "messages")
                    if not messagesNow:
                        return
                    countNow = messagesNow.size()
                    while state["index"] < countNow:
                        if selectedFiles[0].size() + selectedFiles[1].size() >= MAX_SELECTION:
                            break
                        i = state["index"]
                        try:
                            messageObj = messagesNow.get(i)
                            if messageObj:
                                loadIndex = 0 if messageObj.getDialogId() == dialogId else 1
                                if selectedFiles[loadIndex].indexOfKey(messageObj.getId()) < 0:
                                    selectedFiles[loadIndex].put(messageObj.getId(), messageObj)
                        except BaseException as ex:
                            e(f"[hook_setup] HookSetup.scrollSelect.step failed: {ex}")
                            pass
                        state["index"] = i + 1
                    totalSelected = selectedFiles[0].size() + selectedFiles[1].size()
                    if totalSelected >= MAX_SELECTION:
                        finish()
                        return
                    if totalCount and totalSelected >= totalCount:
                        finish()
                        return
                    if state["index"] >= countNow:
                        if atEnd():
                            finish()
                            return
                        if state["load_attempts"] >= MAX_LOAD_ATTEMPTS:
                            finish()
                            return
                        state["load_attempts"] += 1
                        loadMore()
                        def recheckEnd():
                            try:
                                newMessages = get_private_field(data, "messages")
                                newCount = newMessages.size() if newMessages else 0
                                if newCount > countNow:
                                    state["load_attempts"] = 0
                                run_on_ui_thread(step)
                            except BaseException as ex:
                                e(f"[hook_setup] HookSetup.scrollSelect.step.recheckEnd: field read failed: {ex}")
                                pass
                        run_on_ui_thread(recheckEnd, 800)
                        return
                    run_on_ui_thread(step)
                except BaseException as ex:
                    e(f"[hook_setup] HookSetup.scrollSelect.step: field read failed: {ex}")
                    pass
            run_on_ui_thread(step)
        except BaseException as ex:
            e(f"[hook_setup] HookSetup.scrollSelect: field read failed: {ex}")
            pass
