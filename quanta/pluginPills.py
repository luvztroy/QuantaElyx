import json

from android_utils import run_on_ui_thread
from client_utils import get_last_fragment
from ui.bulletin import BulletinHelper
from hook_utils import find_class, get_private_field
from java import jclass
from org.telegram.messenger import AndroidUtilities
from org.telegram.ui.ActionBar import Theme
from android.view import Gravity
from android.widget import LinearLayout, TextView

from core.qlog import d, i, w, e
from core.utils import getString
from elyx import Callback, gen
import store as settings
from widgets.multiSelector import showMultiSelector
from quanta.pluginHelpers import performHaptic


class PillHooks:
    def onPillShapeChanged(self, value=None):
        try:
            i(f"[PluginEngine] pill shape changed to {value}")
            self.pillsContainer = None
            self.filterPills = []
            if self.storedActivity:
                self.addPills()
                self.refreshPluginList(self.storedActivity)
            self.refreshPreview("PillsPreview", bool(settings.get("pill_shape_style", 0)))
        except Exception as ex:
            e(f"[PluginEngine] pill shape change failed: {ex}")

    def defaultPills(self):
        return [
            (getString("filter_all", "All"), 0),
            (getString("filter_recently_updated", "Recently Updated"), 3),
            (getString("filter_quanta", "Quanta!"), 6),
            (getString("filter_enabled", "Enabled"), 1),
            (getString("filter_disabled", "Disabled"), 2)
        ]

    def customPills(self):
        try:
            pills = settings.get("custom_pills", [])
            if isinstance(pills, str):
                pills = json.loads(pills)
            out = []
            for p in pills or []:
                if isinstance(p, dict) and isinstance(p.get("id"), int) and p.get("name"):
                    out.append({"id": p["id"], "name": str(p["name"]), "plugins": [str(x) for x in (p.get("plugins") or [])]})
            return out
        except Exception:
            return []

    def saveCustomPills(self, pills):
        settings.set("custom_pills", pills)

    def allPills(self):
        filters = self.defaultPills()
        for p in self.customPills():
            filters.append((p["name"], p["id"]))
        return filters

    def nextPillId(self):
        ids = [p["id"] for p in self.customPills()]
        return max(ids + [999]) + 1

    def buildPillView(self, context, text, textSize, hPadding):
        from android.graphics.drawable import GradientDrawable
        from android.util import TypedValue
        pill = TextView(context)
        pill.setText(text)
        pill.setTextSize(TypedValue.COMPLEX_UNIT_DIP, textSize)
        pill.setGravity(Gravity.CENTER)
        pill.setPadding(int(AndroidUtilities.dp(hPadding)), int(AndroidUtilities.dp(6)), int(AndroidUtilities.dp(hPadding)), int(AndroidUtilities.dp(6)))
        margin = int(AndroidUtilities.dp(4))
        lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        lp.setMargins(margin, 0, margin, 0)
        pill.setLayoutParams(lp)
        drawable = GradientDrawable()
        pillShape = settings.get("pill_shape_style", 0)
        cornerRadius = AndroidUtilities.dp(16) if pillShape == 0 else AndroidUtilities.dp(8)
        drawable.setCornerRadius(cornerRadius)
        pill.setBackground(drawable)
        return pill, drawable

    def createPlusPill(self, context):
        from android_utils import OnClickListener
        pill, drawable = self.buildPillView(context, "+", 16, 14)
        drawable.setColor(Theme.getColor(Theme.key_windowBackgroundWhite))
        drawable.setStroke(int(AndroidUtilities.dp(1)), Theme.getColor(Theme.key_divider))
        pill.setTextColor(Theme.getColor(Theme.key_actionBarTabUnactiveText))
        plugin = self
        pill.setOnClickListener(OnClickListener(lambda v=None: plugin.showPillSheet()))
        return pill

    def rebuildPills(self):
        try:
            self.pillsContainer = None
            self.filterPills = []
            self.addPills()
            if self.storedActivity:
                self.refreshPluginList(self.storedActivity)
        except Exception as ex:
            e(f"[PluginEngine] pill rebuild failed: {ex}")

    def syncPillMembers(self, filterId):
        try:
            members = ""
            for p in self.customPills():
                if p["id"] == filterId:
                    members = ",".join(p["plugins"])
                    break
            loader = self.loadJavaClasses()
            if loader is not None and hasattr(self, 'setMembersMethod'):
                self.setMembersMethod.invoke(None, members)
        except Exception as ex:
            e(f"[PluginEngine] sync custom members failed: {ex}")

    def showPillSheet(self, editId=None):
        try:
            from com.exteragram.messenger.plugins import PluginsController
            loader = self.loadJavaClasses()
            if loader is None or not hasattr(self, 'showSheetMethod'):
                w("[PluginEngine] custom pill sheet unavailable: classes not loaded")
                return
            fragment = get_last_fragment()
            if not fragment:
                return
            context = fragment.getParentActivity()
            if not context:
                return
            pluginsController = PluginsController.getInstance()
            allPlugins = pluginsController.plugins
            entries = []
            for key in allPlugins.keySet().toArray():
                plugin = allPlugins.get(key)
                if not plugin:
                    continue
                pack = None
                index = -1
                try:
                    gp = plugin.getPack()
                    pack = str(gp) if gp is not None else None
                    index = int(plugin.getIndex())
                except Exception as ex:
                    e(f"[PluginEngine] pill sheet pack read failed: {ex}")
                    pass
                entries.append({
                    "id": str(plugin.getId()),
                    "name": str(plugin.getName()),
                    "author": str(plugin.getAuthor() or ""),
                    "pack": pack,
                    "index": index
                })
            try:
                from org.telegram.messenger import UserConfig
                account = int(UserConfig.selectedAccount)
            except Exception:
                account = 0
            editing = None
            if editId is not None:
                for p in self.customPills():
                    if p["id"] == editId:
                        editing = p
                        break
            data = {
                "title": getString("edit_pill", "Edit pill") if editing else getString("new_pill", "New pill"),
                "nameHint": getString("pill_name", "Pill name"),
                "addPlugins": getString("add_plugins", "Add plugins"),
                "doneText": getString("save", "Save") if editing else getString("create_pill", "Create"),
                "nameCannotBeEmpty": getString("name_cannot_be_empty", "Name cannot be empty."),
                "selectAll": getString("select_all", "Select all"),
                "deselectAll": getString("deselect_all", "Deselect All"),
                "pickerDone": getString("filter_done", "Done"),
                "initialName": editing["name"] if editing else "",
                "preselected": ",".join(editing["plugins"]) if editing else "",
                "account": account,
                "plugins": entries
            }
            payload = json.dumps(data, ensure_ascii=False)
            plugin = self
            from elyx import Runnable
            def pillSheetResult():
                try:
                    result = plugin.pollResultMethod.invoke(None)
                    if not result:
                        return
                    name, _, idsCsv = str(result).partition("\n")
                    ids = [x for x in (idsCsv or "").split(",") if x]
                    pills = plugin.customPills()
                    if editing is not None:
                        for p in pills:
                            if p["id"] == editId:
                                p["name"] = name
                                p["plugins"] = ids
                                break
                    else:
                        pills.append({"id": plugin.nextPillId(), "name": name, "plugins": ids})
                    plugin.saveCustomPills(pills)
                    def after():
                        plugin.rebuildPills()
                        if editing is not None and plugin.currentFilter == editId:
                            plugin.syncPillMembers(editId)
                    run_on_ui_thread(after)
                except Exception as ex:
                    e(f"[PluginEngine] custom pill done failed: {ex}")
            self.showSheetMethod.invoke(None, context, payload, Runnable(pillSheetResult))
        except Exception as ex:
            e(f"[PluginEngine] show custom pill sheet failed: {ex}")

    def confirmAction(self, title, message, positiveText, action, errorLabel):
        try:
            from org.telegram.ui.ActionBar import AlertDialog
            fragment = get_last_fragment()
            if not fragment:
                action()
                return
            context = fragment.getParentActivity()
            builder = AlertDialog.Builder(context)
            builder.setTitle(title)
            builder.setMessage(message)
            OnButtonClick = gen(find_class("org.telegram.ui.ActionBar.AlertDialog$OnButtonClickListener"), "onClick")
            builder.setPositiveButton(positiveText, OnButtonClick(lambda dialog, which: action()))
            builder.setNegativeButton(getString("cancel", "Cancel"), None)
            run_on_ui_thread(lambda: builder.show())
        except Exception as ex:
            e(f"[PluginEngine] {errorLabel} failed: {ex}")

    def confirmDeletePill(self, filterId):
        self.confirmAction(getString("delete_pill", "Delete pill"), getString("delete_pill_confirm", "Delete this pill? Installed plugins are not affected."), getString("delete", "Delete"), lambda: self.deletePill(filterId), "delete pill confirm")

    def deletePill(self, filterId):
        try:
            pills = [p for p in self.customPills() if p["id"] != filterId]
            self.saveCustomPills(pills)
            order = settings.get("pill_order", None)
            if order:
                try:
                    if isinstance(order, str):
                        order = json.loads(order)
                    order = [x for x in order if int(x) != filterId]
                    settings.set("pill_order", order)
                except Exception as ex:
                    e(f"[PluginEngine] delete pill order setting failed: {ex}")
                    pass
            self.rebuildPills()
        except Exception as ex:
            e(f"[PluginEngine] delete custom pill failed: {ex}")

    def populatePillRow(self, layout, filters):
        self.filterPills = []
        self.filterBaseTexts = {}
        for text, filterId in filters:
            self.filterBaseTexts[filterId] = text
            pill = self.createPill(text, filterId, self.storedContext)
            layout.addView(pill)
            self.filterPills.append((pill, filterId))
        edit_pill = self.createEditResetPill(self.storedContext)
        layout.addView(edit_pill)
        self.editPill = edit_pill
        plus_pill = self.createPlusPill(self.storedContext)
        layout.addView(plus_pill)
        self.plusPill = plus_pill
        if self.filterPills:
            self.currentFilter = self.filterPills[0][1]

    def addPills(self):
        try:
            if self.pillsContainer:
                if self.filterPills:
                    self.currentFilter = self.filterPills[0][1]
                self.updatePillStates()
                self.updateResetVisibility()
                return
            if not self.storedContext:
                w("[PluginEngine] cannot add filter pills: no stored context")
                return
            context = self.storedContext
            from android.widget import HorizontalScrollView
            scrollView = HorizontalScrollView(context)
            scrollView.setHorizontalScrollBarEnabled(False)
            scrollView.setClipToPadding(False)
            pillsLayout = LinearLayout(context)
            pillsLayout.setOrientation(LinearLayout.HORIZONTAL)
            pillsLayout.setPadding(int(AndroidUtilities.dp(12)), int(AndroidUtilities.dp(15)), int(AndroidUtilities.dp(12)), int(AndroidUtilities.dp(8)))
            filters = self.allPills()
            savedOrder = settings.get("pill_order", None)
            if savedOrder:
                try:
                    if isinstance(savedOrder, str):
                        try:
                            savedOrder = json.loads(savedOrder)
                        except Exception:
                            savedOrder = []
                    orderIds = []
                    for x in savedOrder:
                        try:
                            orderIds.append(int(x))
                        except Exception:
                            d(f"[PluginEngine] skipped non-int pill id in order: {x!r}")
                            pass
                    idToFilter = {fid: (t, fid) for t, fid in filters}
                    ordered = [idToFilter[fid] for fid in orderIds if fid in idToFilter]
                    for t, fid in filters:
                        if fid not in orderIds:
                            ordered.append((t, fid))
                    filters = ordered
                except Exception as ex:
                    e(f"[PluginEngine] add pills order failed: {ex}")
                    pass
            self.populatePillRow(pillsLayout, filters)
            scrollView.addView(pillsLayout)
            self.pillsContainer = scrollView
            self.pillsLayout = pillsLayout
            self.updateResetVisibility()
            self.updatePillCounts()
            self.updatePillStates()
            i("[PluginEngine] filter pills added")
        except Exception as ex:
            e(f"[PluginEngine] failed to add filter pills: {ex}")

    def createPill(self, text, filterId, context):
        pill, drawable = self.buildPillView(context, text, 14, 16)
        pill.setOnClickListener(self.pillClickListener(filterId))
        pill.setOnLongClickListener(self.pillLongClickListener(filterId, pill))
        return pill

    def pillClickListener(self, filterId):
        plugin = self
        def onClick(view=None):
            try:
                plugin.currentFilter = filterId
                if int(filterId) >= 1000:
                    plugin.syncPillMembers(int(filterId))
                try:
                    loader = plugin.loadJavaClasses()
                    if loader is not None and hasattr(plugin, 'pillsClass'):
                        pillsClass = plugin.pillsClass
                        intType = jclass("java.lang.Integer").TYPE
                        Integer = jclass("java.lang.Integer")
                        method = pillsClass.getMethod("setCurrentFilter", intType)
                        method.invoke(None, Integer(int(filterId)))
                except Exception as jex:
                    e(f"[PluginEngine] Java setCurrentFilter failed: {jex}")
                plugin.updatePillStates()
                plugin.refreshPluginList(plugin.storedActivity)
                d(f"[PluginEngine] filter pill {filterId} selected")
            except Exception as ex:
                e(f"[PluginEngine] pill click failed: {ex}")
        from android_utils import OnClickListener
        return OnClickListener(onClick)

    def pillLongClickListener(self, filterId, pillView):
        plugin = self
        def onLongClick(view=None):
            try:
                performHaptic()
                plugin.showPillMenu(filterId, pillView)
                return True
            except Exception as ex:
                e(f"[PluginEngine] pill long click failed: {ex}")
                return False
        from android_utils import OnLongClickListener
        return OnLongClickListener(onLongClick)

    def createEditResetPill(self, context):
        from android.widget import ImageView
        from android.view import View
        from android.graphics.drawable import GradientDrawable
        from android.util import TypedValue
        from android_utils import OnClickListener
        from org.telegram.messenger import R as RTg
        container = LinearLayout(context)
        container.setOrientation(LinearLayout.HORIZONTAL)
        container.setGravity(Gravity.CENTER_VERTICAL)
        margin = int(AndroidUtilities.dp(4))
        lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        lp.setMargins(margin, 0, margin, 0)
        container.setLayoutParams(lp)
        drawable = GradientDrawable()
        drawable.setCornerRadius(AndroidUtilities.dp(16))
        drawable.setStroke(AndroidUtilities.dp(1), Theme.getColor(Theme.key_divider))
        drawable.setColor(Theme.getColor(Theme.key_windowBackgroundWhite))
        container.setBackground(drawable)
        edit_text = TextView(context)
        edit_text.setText(getString("filter_edit", "Edit"))
        edit_text.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14)
        edit_text.setTextColor(Theme.getColor(Theme.key_actionBarTabUnactiveText))
        edit_text.setGravity(Gravity.CENTER)
        edit_text.setPadding(int(AndroidUtilities.dp(16)), int(AndroidUtilities.dp(6)), int(AndroidUtilities.dp(16)), int(AndroidUtilities.dp(6)))
        edit_text.setLayoutParams(LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        edit_text.setOnClickListener(OnClickListener(lambda v=None: self.toggleReorder()))
        container.addView(edit_text)
        self.editText = edit_text
        reset_half = LinearLayout(context)
        reset_half.setOrientation(LinearLayout.HORIZONTAL)
        reset_half.setGravity(Gravity.CENTER_VERTICAL)
        reset_half.setLayoutParams(LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.MATCH_PARENT))
        divider = View(context)
        divider.setBackgroundColor(Theme.getColor(Theme.key_divider))
        dlp = LinearLayout.LayoutParams(int(AndroidUtilities.dp(1)), LinearLayout.LayoutParams.MATCH_PARENT)
        dmargin = int(AndroidUtilities.dp(7))
        dlp.setMargins(0, dmargin, 0, dmargin)
        divider.setLayoutParams(dlp)
        reset_half.addView(divider)
        icon = ImageView(context)
        icon.setImageResource(RTg.drawable.msg_reset_solar)
        icon.setColorFilter(Theme.getColor(Theme.key_actionBarTabUnactiveText))
        icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE)
        icon.setPadding(int(AndroidUtilities.dp(8)), 0, int(AndroidUtilities.dp(12)), 0)
        icon.setLayoutParams(LinearLayout.LayoutParams(int(AndroidUtilities.dp(36)), LinearLayout.LayoutParams.MATCH_PARENT))
        reset_half.addView(icon)
        reset_half.setOnClickListener(OnClickListener(lambda v=None: self.confirmResetOrder()))
        container.addView(reset_half)
        self.resetHalf = reset_half
        return container

    def isPillOrderCustom(self):
        try:
            defaultIds = [fid for _, fid in self.defaultPills()]
            saved = settings.get("pill_order", None)
            if isinstance(saved, str):
                saved = json.loads(saved)
            if not saved:
                return False
            return [int(x) for x in saved] != defaultIds
        except Exception:
            return False

    def updateResetVisibility(self):
        try:
            reset_half = getattr(self, 'resetHalf', None)
            if reset_half:
                from android.view import View
                reset_half.setVisibility(View.VISIBLE if self.isPillOrderCustom() else View.GONE)
        except Exception as ex:
            d(f"[PluginEngine] reset visibility update failed: {ex}")
            pass

    def toggleReorder(self):
        try:
            performHaptic()
            if self.pillReorderMode:
                self.exitReorder()
            else:
                self.enterReorder()
        except Exception as ex:
            e(f"[PluginEngine] pill reorder toggle failed: {ex}")

    def enterReorder(self):
        try:
            self.pillReorderMode = True
            if hasattr(self, 'editText') and self.editText:
                self.editText.setText(getString("filter_done", "Done"))
            for pill, _ in self.filterPills:
                try:
                    pill.setOnLongClickListener(None)
                except Exception as ex:
                    d(f"[PluginEngine] reorder long-click clear failed: {ex}")
                    pass
                pill.setOnTouchListener(self.pillDragListener(pill))
            i("[PluginEngine] pill reorder mode entered")
        except Exception as ex:
            e(f"[PluginEngine] enter pill reorder failed: {ex}")

    def exitReorder(self):
        try:
            self.pillReorderMode = False
            self.pillDragState = None
            if hasattr(self, 'editText') and self.editText:
                self.editText.setText(getString("filter_edit", "Edit"))
            for pill, fid in self.filterPills:
                try:
                    pill.setOnTouchListener(None)
                    pill.setOnLongClickListener(self.pillLongClickListener(fid, pill))
                    pill.setTranslationX(0)
                    pill.setTranslationZ(0)
                    pill.setScaleX(1)
                    pill.setScaleY(1)
                except Exception as ex:
                    d(f"[PluginEngine] reorder pill restore failed: {ex}")
                    pass
            self.savePillOrder()
            i("[PluginEngine] pill reorder mode exited, order saved")
        except Exception as ex:
            e(f"[PluginEngine] exit pill reorder failed: {ex}")

    def savePillOrder(self):
        try:
            order = []
            for pill, fid in self.filterPills:
                order.append(fid)
            settings.set("pill_order", order)
            self.updateResetVisibility()
        except Exception as ex:
            e(f"[PluginEngine] save pill order failed: {ex}")

    def confirmResetOrder(self):
        self.confirmAction(getString("reset_pill_order_title", "Reset Pill Order"), getString("reset_pill_order_message", "Restore the default pill order?"), getString("reset", "Reset"), self.resetPillOrder, "reset confirm")

    def resetPillOrder(self):
        try:
            if self.pillReorderMode:
                self.exitReorder()
            settings.set("pill_order", [fid for _, fid in self.defaultPills()])
            layout = self.pillsLayout
            context = self.storedContext
            if not layout or not context:
                return
            try:
                layout.removeAllViews()
            except Exception as ex:
                d(f"[PluginEngine] reset pill layout clear failed: {ex}")
                pass
            self.populatePillRow(layout, self.defaultPills())
            self.updateResetVisibility()
            self.updatePillCounts()
            self.updatePillStates()
            self.refreshPluginList(self.storedActivity)
            i("[PluginEngine] pill order reset to default")
        except Exception as ex:
            e(f"[PluginEngine] reset pill order failed: {ex}")

    def pillDragListener(self, pill):
        plugin = self
        def onTouch(view, event):
            try:
                from android.view import MotionEvent
                from android.view import ViewConfiguration
                action = event.getActionMasked()
                if action == MotionEvent.ACTION_DOWN:
                    try:
                        scrollX0 = plugin.pillsContainer.getScrollX() if plugin.pillsContainer else 0
                    except Exception:
                        scrollX0 = 0
                    plugin.pillDragState = {
                        "pill": pill,
                        "start_x": event.getRawX(),
                        "last_raw_x": event.getRawX(),
                        "down_time": event.getDownTime(),
                        "scroll_x0": scrollX0,
                        "dragging": False,
                        "slop": ViewConfiguration.get(plugin.storedContext).getScaledTouchSlop(),
                        "longpress_timeout": ViewConfiguration.getLongPressTimeout(),
                        "origin_idx": plugin.pillIndex(pill),
                        "target_idx": plugin.pillIndex(pill),
                        "scroll_dir": 0,
                        "scroll_handler": None,
                        "scroll_tick": None,
                        "scroll_loop": None,
                        "scroll_gen": 0,
                    }
                    return False
                state = plugin.pillDragState
                if not state or state.get("pill") != pill:
                    return False
                if action == MotionEvent.ACTION_MOVE:
                    rawX = event.getRawX()
                    if not state["dragging"]:
                        elapsed = event.getEventTime() - state["down_time"]
                        dxRaw = rawX - state["start_x"]
                        if abs(dxRaw) > state["slop"]:
                            plugin.pillDragState = None
                            return False
                        if elapsed < state["longpress_timeout"]:
                            return False
                        state["dragging"] = True
                        performHaptic()
                        try:
                            pill.setTranslationZ(int(AndroidUtilities.dp(8)))
                            pill.setScaleX(1.05)
                            pill.setScaleY(1.05)
                        except Exception as ex:
                            d(f"[PluginEngine] drag pill lift failed: {ex}")
                            pass
                        try:
                            parent = pill.getParent()
                            while parent:
                                parent.requestDisallowInterceptTouchEvent(True)
                                parent = parent.getParent()
                        except Exception as ex:
                            d(f"[PluginEngine] drag disallow intercept failed: {ex}")
                            pass
                    state["last_raw_x"] = rawX
                    try:
                        scrollX = plugin.pillsContainer.getScrollX() if plugin.pillsContainer else 0
                    except Exception:
                        scrollX = 0
                    dx = (rawX - state["start_x"]) + (scrollX - state["scroll_x0"])
                    pill.setTranslationX(dx)
                    plugin.updateDragTarget(pill, dx, state)
                    plugin.dragAutoscroll(pill, rawX, state)
                    return True
                if action in (MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL):
                    wasDragging = state.get("dragging", False)
                    plugin.stopDragScroll(state)
                    if wasDragging:
                        plugin.commitDrag(pill, state)
                    plugin.pillDragState = None
                    return wasDragging
                return False
            except Exception as ex:
                e(f"[PluginEngine] pill drag failed: {ex}")
                return False
        OnTouchListenerClass = jclass("android.view.View$OnTouchListener")
        PillTouchListener = gen(OnTouchListenerClass, "onTouch", return_value=True, default_value=False)
        return PillTouchListener(onTouch)

    def pillIndex(self, pill):
        try:
            layout = self.pillsLayout
            if layout:
                for idx in range(layout.getChildCount()):
                    if layout.getChildAt(idx) == pill:
                        return idx
        except Exception as ex:
            d(f"[PluginEngine] pill index scan failed: {ex}")
            pass
        return -1

    def updateDragTarget(self, draggedPill, dx, state):
        try:
            layout = self.pillsLayout
            if not layout:
                return
            edit_pill = getattr(self, 'editPill', None)
            plus_pill = getattr(self, 'plusPill', None)
            draggedCenter = draggedPill.getLeft() + dx + draggedPill.getWidth() / 2
            targetIdx = 0
            for idx in range(layout.getChildCount()):
                child = layout.getChildAt(idx)
                if child == draggedPill or child == edit_pill or child == plus_pill:
                    continue
                if child.getLeft() + child.getWidth() / 2 < draggedCenter:
                    targetIdx += 1
            state["target_idx"] = targetIdx
        except Exception as ex:
            e(f"[PluginEngine] drag targets failed: {ex}")

    def dragAutoscroll(self, draggedPill, rawX, state):
        try:
            scrollView = self.pillsContainer
            if not scrollView:
                return
            loc = [0, 0]
            scrollView.getLocationOnScreen(loc)
            viewLeft = loc[0]
            viewRight = loc[0] + scrollView.getWidth()
            edge = int(AndroidUtilities.dp(48))
            if rawX < viewLeft + edge:
                direction = -1
            elif rawX > viewRight - edge:
                direction = 1
            else:
                direction = 0
            state["scroll_dir"] = direction
            if direction != 0 and not state.get("scroll_loop"):
                self.startDragScroll(draggedPill, state)
            elif direction == 0 and state.get("scroll_loop"):
                self.stopDragScroll(state)
        except Exception as ex:
            e(f"[PluginEngine] drag autoscroll failed: {ex}")

    def startDragScroll(self, draggedPill, state):
        try:
            from android.os import Handler, Looper
            from elyx import Runnable
            if state.get("scroll_loop"):
                return
            state["scroll_gen"] = state.get("scroll_gen", 0) + 1
            gen = state["scroll_gen"]
            plugin = self
            def tick():
                st = plugin.pillDragState
                if st is not state or not st.get("dragging") or st.get("scroll_gen") != gen:
                    if st is state:
                        st["scroll_loop"] = None
                    return
                try:
                    view = plugin.pillsContainer
                    direction = st.get("scroll_dir", 0)
                    if not view or direction == 0 or draggedPill.getParent() != plugin.pillsLayout:
                        st["scroll_loop"] = None
                        return
                    view.scrollBy(direction * int(AndroidUtilities.dp(24)), 0)
                    scrollX = view.getScrollX()
                    rawX = st.get("last_raw_x", st["start_x"])
                    dx = (rawX - st["start_x"]) + (scrollX - st["scroll_x0"])
                    draggedPill.setTranslationX(dx)
                    plugin.updateDragTarget(draggedPill, dx, st)
                except Exception as ex:
                    e(f"[PluginEngine] drag scroll tick failed: {ex}")
                    st["scroll_loop"] = None
                    return
                h = st.get("scroll_handler")
                if h and plugin.pillDragState is state and st.get("scroll_loop") and st.get("scroll_gen") == gen:
                    try:
                        runnable = Runnable(tick)
                        st["scroll_tick"] = runnable
                        h.postDelayed(runnable, 48)
                        return
                    except Exception as ex:
                        d(f"[PluginEngine] drag scroll tick post failed: {ex}")
                        pass
                st["scroll_loop"] = None
            handler = Handler(Looper.getMainLooper())
            state["scroll_handler"] = handler
            state["scroll_loop"] = True
            runnable = Runnable(tick)
            state["scroll_tick"] = runnable
            handler.post(runnable)
        except Exception as ex:
            e(f"[PluginEngine] drag autoscroll start failed: {ex}")

    def stopDragScroll(self, state):
        try:
            state["scroll_gen"] = state.get("scroll_gen", 0) + 1
            handler = state.get("scroll_handler")
            tick = state.get("scroll_tick")
            if handler and tick:
                try:
                    handler.removeCallbacks(tick)
                except Exception as ex:
                    d(f"[PluginEngine] drag scroll callbacks clear failed: {ex}")
                    pass
        except Exception as ex:
            d(f"[PluginEngine] drag scroll stop failed: {ex}")
            pass
        state["scroll_handler"] = None
        state["scroll_tick"] = None
        state["scroll_loop"] = None
        state["scroll_dir"] = 0

    def commitDrag(self, draggedPill, state):
        try:
            layout = self.pillsLayout
            originIdx = state.get("origin_idx", -1)
            targetIdx = state.get("target_idx", originIdx)
            try:
                draggedPill.setTranslationZ(0)
                draggedPill.setScaleX(1)
                draggedPill.setScaleY(1)
                draggedPill.setTranslationX(0)
            except Exception as ex:
                d(f"[PluginEngine] drag pill reset failed: {ex}")
                pass
            edit_pill = getattr(self, 'editPill', None)
            plus_pill = getattr(self, 'plusPill', None)
            fidForView = {}
            try:
                for pillView, fid in self.filterPills:
                    fidForView[pillView] = fid
            except Exception as ex:
                d(f"[PluginEngine] drag pill map failed: {ex}")
                pass
            if layout and originIdx >= 0 and targetIdx != originIdx:
                try:
                    views = []
                    for idx in range(layout.getChildCount()):
                        child = layout.getChildAt(idx)
                        if child != edit_pill and child != plus_pill:
                            views.append(child)
                    if draggedPill in views:
                        views.remove(draggedPill)
                        insertAt = max(0, min(targetIdx, len(views)))
                        views.insert(insertAt, draggedPill)
                        for v in views:
                            try:
                                if v.getParent() == layout:
                                    layout.removeView(v)
                            except Exception as ex:
                                d(f"[PluginEngine] drag view remove failed: {ex}")
                                pass
                        for v in views:
                            try:
                                layout.addView(v)
                            except Exception:
                                try:
                                    p = v.getParent()
                                    if p is not None:
                                        p.removeView(v)
                                    layout.addView(v)
                                except Exception as ex2:
                                    e(f"[PluginEngine] pill re-add failed: {ex2}")
                        for anchor in (edit_pill, plus_pill):
                            if anchor is not None:
                                try:
                                    if anchor.getParent() == layout:
                                        layout.removeView(anchor)
                                    layout.addView(anchor)
                                except Exception as ex:
                                    d(f"[PluginEngine] drag anchor re-add failed: {ex}")
                                    pass
                        newOrder = []
                        for v in views:
                            if v in fidForView:
                                newOrder.append((v, fidForView[v]))
                        if newOrder:
                            self.filterPills = newOrder
                except Exception as ex:
                    e(f"[PluginEngine] pill reorder failed: {ex}")
            self.savePillOrder()
            self.updatePillStates()
        except Exception as ex:
            e(f"[PluginEngine] commit drag failed: {ex}")

    def showPillMenu(self, filterId, anchorView):
        try:
            from org.telegram.ui.ActionBar import ActionBarPopupWindow, ActionBarMenuSubItem
            from org.telegram.messenger import R as RTg
            from android_utils import OnClickListener
            from android.view import Gravity

            popupLayout = ActionBarPopupWindow.ActionBarPopupWindowLayout(self.storedContext, RTg.drawable.popup_fixed_alert2, None)
            popupWindow = [None]

            if filterId >= 1000:
                editPillItem = ActionBarMenuSubItem(self.storedContext, True, False, None)
                editPillItem.setTextAndIcon(getString("edit_pill", "Edit pill"), RTg.drawable.msg_edit)
                editPillItem.setOnClickListener(OnClickListener(lambda v=None: (popupWindow[0].dismiss(), self.showPillSheet(editId=filterId))))
                popupLayout.addView(editPillItem)

                shareItem = ActionBarMenuSubItem(self.storedContext, False, False, None)
                shareItem.setTextAndIcon(getString("share_pill", "Share"), RTg.drawable.msg_shareout)
                shareItem.setOnClickListener(OnClickListener(lambda v=None: (popupWindow[0].dismiss(), self.exportPillPlugins(filterId))))
                popupLayout.addView(shareItem)

                deletePillItem = ActionBarMenuSubItem(self.storedContext, False, True, None)
                deletePillItem.setTextAndIcon(getString("delete_pill", "Delete pill"), RTg.drawable.msg_delete)
                deletePillItem.setColors(Theme.getColor(Theme.key_text_RedBold), Theme.getColor(Theme.key_text_RedRegular))
                deletePillItem.setOnClickListener(OnClickListener(lambda v=None: (popupWindow[0].dismiss(), self.confirmDeletePill(filterId))))
                popupLayout.addView(deletePillItem)
            else:
                exportItem = ActionBarMenuSubItem(self.storedContext, True, False, None)
                exportItem.setTextAndIcon(getString("export_plugins_in_filter", "Export Plugins"), RTg.drawable.msg_shareout)
                exportItem.setOnClickListener(OnClickListener(lambda v=None: (popupWindow[0].dismiss(), self.exportPillPlugins(filterId))))
                popupLayout.addView(exportItem)

                deleteItem = ActionBarMenuSubItem(self.storedContext, False, True, None)
                deleteItem.setTextAndIcon(getString("delete_plugins_in_filter", "Delete Plugins"), RTg.drawable.msg_delete)
                deleteItem.setColors(Theme.getColor(Theme.key_text_RedBold), Theme.getColor(Theme.key_text_RedRegular))
                deleteItem.setOnClickListener(OnClickListener(lambda v=None: (popupWindow[0].dismiss(), self.pickPluginsToDelete(filterId))))
                popupLayout.addView(deleteItem)

            popupWindow[0] = ActionBarPopupWindow(popupLayout, -2, -2)
            popupWindow[0].setOutsideTouchable(True)
            popupWindow[0].setClippingEnabled(True)
            popupWindow[0].setAnimationStyle(RTg.style.PopupContextAnimation)
            popupWindow[0].setFocusable(True)

            location = [0, 0]
            anchorView.getLocationInWindow(location)
            popupWindow[0].showAtLocation(anchorView, Gravity.LEFT | Gravity.TOP, location[0], location[1] + anchorView.getHeight())
            d(f"[PluginEngine] filter menu shown for filter {filterId}")
        except Exception as ex:
            e(f"[PluginEngine] error showing filter menu: {ex}")

    def exportPillPlugins(self, filterId):
        try:
            from com.exteragram.messenger.plugins import PluginsController

            pluginIds = self.pluginsInFilter(filterId)
            if not pluginIds:
                run_on_ui_thread(lambda: BulletinHelper.show_info(getString("no_plugins_in_filter", "No plugins in this filter")))
                return

            filterName = self.filterBaseTexts.get(filterId, "")
            pluginsController = PluginsController.getInstance()
            allPlugins = pluginsController.plugins

            pillData = None
            if filterId >= 1000:
                for p in self.customPills():
                    if p["id"] == filterId:
                        pillData = {"type": "quanta-pill", "v": 1, "name": p["name"], "plugins": list(p["plugins"])}
                        break

            pluginEntries = []

            for pluginId in pluginIds:
                plugin = allPlugins.get(pluginId)
                if plugin:
                    pid = str(pluginId)
                    pluginEntries.append((pid, str(plugin.getName())))

            def onExportClicked(selected_ids):
                if selected_ids:
                    self.exportPlugins(selected_ids, f"{pillData['name']} pill" if pillData else filterName, pillData)

            def showSelector():
                showMultiSelector(
                    items=[e[1] for e in pluginEntries],
                    title=getString("share_pill", "Share") if pillData else getString("export_plugins_in_filter", "Export Plugins"),
                    subtitle=getString("select_plugins_subtitle", "Choose which plugins to export from {filter}").format(filter=filterName),
                    setting_keys=[e[0] for e in pluginEntries],
                    plugin_instance=self,
                    on_action_click=onExportClicked,
                    action_text=getString("share", "Share") if pillData else getString("export", "Export"),
                    show_count=False,
                    show_select_all=True
                )

            run_on_ui_thread(showSelector)
            i(f"[PluginEngine] export selector shown for {len(pluginIds)} plugins")
        except Exception as ex:
            e(f"[PluginEngine] error showing export selector: {ex}")

    def pickPluginsToDelete(self, filterId):
        try:
            from com.exteragram.messenger.plugins import PluginsController

            filterName = self.filterBaseTexts.get(filterId, "")
            pluginIds = self.pluginsInFilter(filterId)

            if not pluginIds:
                run_on_ui_thread(lambda: BulletinHelper.show_info(getString("no_plugins_in_filter", "No plugins in this filter")))
                return

            pluginsController = PluginsController.getInstance()
            allPlugins = pluginsController.plugins

            pluginEntries = []

            for pluginId in pluginIds:
                plugin = allPlugins.get(pluginId)
                if plugin:
                    pluginEntries.append((str(pluginId), str(plugin.getName())))

            def onDeleteClicked(selected_ids):
                if selected_ids:
                    self.deletePlugins(selected_ids)

            def showSelector():
                showMultiSelector(
                    items=[e[1] for e in pluginEntries],
                    title=getString("select_plugins_to_delete", "Select Plugins to Delete"),
                    subtitle=getString("select_plugins_to_delete_subtitle", "Choose which plugins to remove from {filter}").format(filter=filterName),
                    setting_keys=[e[0] for e in pluginEntries],
                    plugin_instance=self,
                    on_action_click=onDeleteClicked,
                    action_text=getString("delete", "Delete"),
                    show_count=False,
                    show_select_all=True
                )

            run_on_ui_thread(showSelector)
            i(f"[PluginEngine] delete confirmation shown for {len(pluginIds)} plugins")
        except Exception as ex:
            e(f"[PluginEngine] error showing delete selector: {ex}")

    def pluginsInFilter(self, filterId):
        try:
            from com.exteragram.messenger.plugins import PluginsController
            pluginsController = PluginsController.getInstance()
            allPlugins = pluginsController.plugins
            filteredPlugins = []

            for key in allPlugins.keySet().toArray():
                plugin = allPlugins.get(key)
                if plugin and self.matchesFilter(plugin, filterId):
                    filteredPlugins.append(str(plugin.getId()))

            return filteredPlugins
        except Exception as ex:
            e(f"[PluginEngine] error getting plugins in filter: {ex}")
            return []

    def matchesFilter(self, plugin, filterId):
        try:
            from com.exteragram.messenger.plugins import PluginsController
            pluginsController = PluginsController.getInstance()

            if filterId == 0:
                return True
            elif filterId == 1:
                return plugin.isEnabled()
            elif filterId == 2:
                return not plugin.isEnabled()
            elif filterId == 3:
                return self.isRecentlyUpdated(plugin)
            elif filterId == 6:
                return self.isQuantaPlugin(plugin)
            elif filterId >= 1000:
                for p in self.customPills():
                    if p["id"] == filterId:
                        return str(plugin.getId()) in p["plugins"]
                return False
            return False
        except:
            return False

    def deletePlugins(self, pluginIds):
        try:
            from com.exteragram.messenger.plugins import PluginsController
            import time

            pluginsController = PluginsController.getInstance()
            ids = list(pluginIds)
            count = len(ids)
            i(f"[PluginEngine] deleting {count} plugins")
            t0 = time.time()
            state = {"index": 0, "error": None}
            run_on_ui_thread(lambda: BulletinHelper.show_info(getString("deleting_plugins", "Deleting {count} plugins…").format(count=count)))

            def finish():
                if self.storedActivity:
                    listView = get_private_field(self.storedActivity, "listView")
                    if listView and listView.adapter:
                        listView.adapter.update(True)
                if state["error"]:
                    BulletinHelper.show_error(str(state["error"]))
                    e(f"[PluginEngine] plugin delete error: {state['error']}")
                else:
                    msg = getString("deleted_plugins_count", "Deleted {count} plugins").format(count=count)
                    BulletinHelper.show_success(msg)
                    i(f"[PluginEngine] deleted {count} plugins in {int((time.time() - t0) * 1000)}ms")
                self.updatePillCounts()
                self.updatePillStates()

            def deleteNext():
                idx = state["index"]
                if idx >= len(ids):
                    run_on_ui_thread(finish)
                    return
                pid = ids[idx]
                state["index"] = idx + 1
                def onOneDone(error):
                    if error and state["error"] is None:
                        state["error"] = str(error)
                    deleteNext()
                pluginsController.deletePlugin(pid, Callback(onOneDone))

            deleteNext()
        except Exception as ex:
            e(f"[PluginEngine] error deleting plugins: {ex}")
            run_on_ui_thread(lambda: BulletinHelper.show_error(getString("failed_to_delete_plugins", "Failed to delete plugins")))

    def pluginCounts(self):
        counts = {0: 0, 1: 0, 2: 0, 3: 0, 4: 0, 5: 0, 6: 0}
        try:
            loader = self.loadJavaClasses()
            if loader is not None and hasattr(self, 'invalidateCountsMethod'):
                self.invalidateCountsMethod.invoke(None)
        except Exception as ex:
            e(f"[PluginEngine] pill counts invalidate failed: {ex}")
        try:
            loader = self.loadJavaClasses()
            if loader is not None and hasattr(self, 'countsMethod'):
                javaCounts = self.countsMethod.invoke(None)
                for i in range(7):
                    counts[i] = int(javaCounts[i])
        except Exception as ex:
            e(f"[PluginEngine] Java getCounts failed: {ex}")
        try:
            customs = self.customPills()
            if customs:
                from com.exteragram.messenger.plugins import PluginsController
                installed = set()
                allPlugins = PluginsController.getInstance().plugins
                for key in allPlugins.keySet().toArray():
                    installed.add(str(key))
                for p in customs:
                    counts[p["id"]] = sum(1 for pid in p["plugins"] if pid in installed)
        except Exception as ex:
            e(f"[PluginEngine] custom pill counts failed: {ex}")
        return counts

    def requestPillCounts(self):
        if getattr(self, "_pillCountsComputing", False):
            return
        self._pillCountsComputing = True
        def compute():
            try:
                import time
                t0 = time.time()
                counts = self.pluginCounts()
                self._pillCountsCache = counts
                d(f"[plist] counts computed in {int((time.time() - t0) * 1000)}ms")
                run_on_ui_thread(lambda: self.animatePillCounts(counts))
            except Exception as ex:
                e(f"[PluginEngine] pill counts background failed: {ex}")
            finally:
                self._pillCountsComputing = False
        import threading
        threading.Thread(target=compute, daemon=True).start()

    def applyPillCounts(self, counts):
        self._pillCountsGen = getattr(self, "_pillCountsGen", 0) + 1
        try:
            for pill, filterId in self.filterPills:
                baseText = self.filterBaseTexts.get(filterId, "")
                count = counts.get(filterId, 0)
                pill.setText(f"{baseText} - {count}")
        except Exception as ex:
            d(f"[PluginEngine] pill counts set text failed: {ex}")

    def updatePillCounts(self, counts=None):
        try:
            if not hasattr(self, 'filterBaseTexts'):
                return
            if counts is not None:
                self._pillCountsCache = counts
                self.animatePillCounts(counts)
                return
            try:
                searching = bool(get_private_field(self.storedActivity, "searching"))
            except Exception:
                searching = False
            if searching:
                return
            cached = getattr(self, "_pillCountsCache", None)
            if cached is not None:
                self.applyPillCounts(cached)
            self.requestPillCounts()
        except Exception as ex:
            e(f"[PluginEngine] failed to update pill counts: {ex}")

    def animatePillCounts(self, counts):
        try:
            self._pillCountsGen = getattr(self, "_pillCountsGen", 0) + 1
            gen = self._pillCountsGen
            if getattr(self, 'pillAnimDone', False):
                self.applyPillCounts(counts)
                return
            self.pillAnimDone = True
            import threading
            pills = list(self.filterPills)
            baseTexts = dict(self.filterBaseTexts)
            targets = {fid: counts.get(fid, 0) for _, fid in pills}
            def animate():
                try:
                    import time
                    steps = 15
                    for s in range(1, steps + 1):
                        if getattr(self, "closed", False):
                            return
                        if getattr(self, "_pillCountsGen", 0) != gen:
                            return
                        def update(s=s):
                            if getattr(self, "closed", False):
                                return
                            if getattr(self, "_pillCountsGen", 0) != gen:
                                return
                            try:
                                for pill, fid in pills:
                                    base = baseTexts.get(fid, "")
                                    target = targets.get(fid, 0)
                                    cur = int(target * s / steps)
                                    pill.setText(f"{base} - {cur}")
                            except Exception as ex:
                                d(f"[PluginEngine] pill counts animate update failed: {ex}")
                                pass
                        run_on_ui_thread(update)
                        time.sleep(0.016)
                    def final():
                        if getattr(self, "closed", False):
                            return
                        if getattr(self, "_pillCountsGen", 0) != gen:
                            return
                        try:
                            for pill, fid in pills:
                                base = baseTexts.get(fid, "")
                                pill.setText(f"{base} - {targets.get(fid, 0)}")
                        except Exception as ex:
                            d(f"[PluginEngine] pill counts animate final failed: {ex}")
                            pass
                    run_on_ui_thread(final)
                except Exception as ex:
                    d(f"[PluginEngine] pill counts animate setup failed: {ex}")
                    pass
            threading.Thread(target=animate, daemon=True).start()
        except Exception:
            self.applyPillCounts(counts)

    def updatePillStates(self):
        try:
            from android.graphics.drawable import GradientDrawable
            from androidx.core.graphics import ColorUtils
            pillShape = settings.get("pill_shape_style", 0)
            cornerRadius = AndroidUtilities.dp(16) if pillShape == 0 else AndroidUtilities.dp(8)
            for pill, filterId in self.filterPills:
                isSelected = (filterId == self.currentFilter)
                if isSelected:
                    pill.setTextColor(Theme.getColor(Theme.key_actionBarTabActiveText))
                    drawable = pill.getBackground()
                    if isinstance(drawable, GradientDrawable):
                        drawable.setCornerRadius(cornerRadius)
                        baseColor = Theme.getColor(Theme.key_actionBarTabLine)
                        drawable.setColor(ColorUtils.setAlphaComponent(baseColor, 0x1F))
                else:
                    pill.setTextColor(Theme.getColor(Theme.key_actionBarTabUnactiveText))
                    drawable = pill.getBackground()
                    if isinstance(drawable, GradientDrawable):
                        drawable.setCornerRadius(cornerRadius)
                        drawable.setColor(Theme.getColor(Theme.key_windowBackgroundWhite))
                        drawable.setStroke(AndroidUtilities.dp(1), Theme.getColor(Theme.key_divider))
        except Exception as ex:
            e(f"[PluginEngine] failed to update pill states: {ex}")

    def addEmptyView(self, items, activity):
        try:
            try:
                searching = bool(get_private_field(activity, "searching"))
            except Exception:
                searching = False
            if searching:
                return
            filterId = int(self.currentFilter)
            if filterId == 0:
                return
            counts = getattr(self, "_pillCountsCache", None)
            if counts is None:
                self.requestPillCounts()
                return None
            if counts.get(filterId, 0) != 0:
                return counts
            from org.telegram.ui.Components import UItem, StickerEmptyView
            context = self.storedContext
            if not context:
                return
            emptyView = StickerEmptyView(context, None, 1)
            try:
                emptyView.title.setText(getString("no_plugins_in_filter", "No plugins in this filter"))
            except Exception as ex:
                d(f"[PluginEngine] empty view title failed: {ex}")
                pass
            item = UItem.asFullscreenCustom(emptyView, int(AndroidUtilities.dp(148)), True)
            try:
                item.setTransparent(True)
            except Exception as ex:
                d(f"[PluginEngine] empty view transparency failed: {ex}")
                pass
            items.add(item)
            d(f"[PluginEngine] empty filter view added for filter {filterId}")
            return counts
        except Exception as ex:
            e(f"[PluginEngine] add empty filter view failed: {ex}")
            return None

    def refreshPluginList(self, activity):
        try:
            self.updatePillCounts()
            listView = get_private_field(activity, "listView")
            if listView and listView.adapter:
                run_on_ui_thread(lambda: listView.adapter.update(True))
                d("[PluginEngine] plugins list refreshed")
        except Exception as ex:
            e(f"[PluginEngine] failed to refresh plugins list: {ex}")

