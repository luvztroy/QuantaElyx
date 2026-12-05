from ui.settings import Custom
from android_utils import OnClickListener

from core.qlog import d, e
from core.utils import getString
import store as settings

customSwitchChildMeta = {}
customSwitchParentKeys = set()
customSwitchHeaderSwitches = {}


def refreshHeaderSwitch(key, checked):
    try:
        sw = customSwitchHeaderSwitches.get(key)
        if sw is not None:
            sw.setChecked(checked, True)
    except Exception:
        pass


def reloadSettings():
    from com.exteragram.messenger.plugins import PluginsController
    PluginsController.getInstance().loadPluginSettings("quanta")


def invalidateSearchCache(ui):
    try:
        cache = getattr(ui, "searchCollectCache", None)
        if cache is not None:
            cache.clear()
    except Exception:
        pass


def customSwitch(ui, key, text, children, link_alias=None):
    try:
        customSwitchParentKeys.add(key)
        checkedCount = 0
        for childKey, childDefault in children:
            if settings.get(childKey, childDefault):
                checkedCount += 1
        stateText = getString("tap_to_choose", "Tap to choose")
        from client_utils import get_last_fragment
        from org.telegram.ui.Cells import TextCheckCell
        from org.telegram.ui.ActionBar import Theme
        from org.telegram.messenger import AndroidUtilities
        fragment = get_last_fragment()
        if fragment is None:
            return None
        context = fragment.getContext()
        cell = TextCheckCell(context)
        cell.setHeight(56)
        cell.setTextAndValueAndCheck(text, stateText, checkedCount > 0, False, True)
        switch = cell.getCheckBox()
        customSwitchHeaderSwitches[key] = switch
        switch.setOnClickListener(OnClickListener(lambda v: toggleAll(ui, key, children)))
        row = Custom(view=cell, on_click=lambda v: showCustomSwitchSheet(ui, key, text, children), link_alias=link_alias)
        row.esKey = key
        row.text = text
        return row
    except Exception as ex:
        e(f"customSwitch failed for {key}: {ex}")
        return None


def customSwitchChild(ui, key, text, default=False, parentKey=None, siblings=None):
    try:
        customSwitchChildMeta[key] = (text, default, parentKey)
    except Exception:
        pass
    return None


def showCustomSwitchSheet(ui, key, text, children):
    try:
        if key == "enable_confirmation_settings":
            groups = [
                ("MEDIA", ["confirm_stickers", "confirm_photo", "confirm_gif", "confirm_video_file", "confirm_document"]),
                ("VOICE & VIDEO", ["confirm_voice", "confirm_round_video"]),
                ("ACTIONS", ["confirm_commands", "confirm_forward", "confirm_join_chat", "confirm_external_links"]),
            ]
            showConfirmationSheet(ui, key, text, children, groups=groups, subtitle="Ask before sending")
        else:
            showConfirmationSheet(ui, key, text, children)
    except Exception as ex:
        e(f"customSwitch sheet failed for {key}: {ex}")


def showConfirmationSheet(ui, key, text, children, groups=None, subtitle=None):
    try:
        from client_utils import get_last_fragment
        from org.telegram.ui.ActionBar import BottomSheet, Theme
        from org.telegram.ui.Components import LayoutHelper, Switch
        from org.telegram.messenger import AndroidUtilities
        from android.widget import LinearLayout, TextView, FrameLayout
        from android.view import Gravity, View, HapticFeedbackConstants
        from android.util import TypedValue
        from androidx.core.widget import NestedScrollView
        from android.graphics.drawable import GradientDrawable
        fragment = get_last_fragment()
        if fragment is None:
            return
        context = fragment.getContext()
        bottomSheet = BottomSheet(context, False, fragment.getResourceProvider())
        bottomSheet.setApplyBottomPadding(False)
        bottomSheet.setApplyTopPadding(False)
        bottomSheet.fixNavigationBar(Theme.getColor(Theme.key_windowBackgroundGray))
        if groups is None:
            groups = [(None, [ck for ck, _ in children])]
        if subtitle is None:
            subtitle = getString("tap_to_choose", "Tap to choose")
        pending = {}
        for childKey, childDefault in children:
            pending[childKey] = bool(settings.get(childKey, childDefault))
        switchViews = {}
        root = FrameLayout(context)
        sheetBg = GradientDrawable()
        sheetBg.setCornerRadii([AndroidUtilities.dp(24), AndroidUtilities.dp(24), AndroidUtilities.dp(24), AndroidUtilities.dp(24), 0, 0, 0, 0])
        sheetBg.setColor(Theme.getColor(Theme.key_windowBackgroundGray))
        root.setBackground(sheetBg)
        scrollView = NestedScrollView(context)
        root.addView(scrollView, LayoutHelper.createFrame(-1, -1, Gravity.TOP, 0, 0, 0, 0))
        contentLayout = LinearLayout(context)
        contentLayout.setOrientation(LinearLayout.VERTICAL)
        scrollView.addView(contentLayout, LayoutHelper.createFrame(-1, -2, Gravity.TOP, 0, 0, 0, 0))
        handle = View(context)
        handleBg = GradientDrawable()
        handleBg.setCornerRadius(AndroidUtilities.dp(2))
        handleBg.setColor(Theme.getColor(Theme.key_dialogTextGray3))
        handle.setBackground(handleBg)
        contentLayout.addView(handle, LayoutHelper.createLinear(36, 4, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 10, 0, 14))
        headerRow = LinearLayout(context)
        headerRow.setOrientation(LinearLayout.HORIZONTAL)
        headerRow.setGravity(Gravity.CENTER_VERTICAL)
        contentLayout.addView(headerRow, LayoutHelper.createLinear(-1, -2, Gravity.TOP, 16, 0, 16, 0))
        titleBlock = LinearLayout(context)
        titleBlock.setOrientation(LinearLayout.VERTICAL)
        headerRow.addView(titleBlock, LayoutHelper.createLinear(0, -2, 1.0, Gravity.CENTER_VERTICAL, 0, 0, 0, 0))
        titleView = TextView(context)
        titleView.setText(text)
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20)
        titleView.setTypeface(AndroidUtilities.bold())
        titleView.setTextColor(Theme.getColor(Theme.key_dialogTextBlack))
        titleBlock.addView(titleView, LayoutHelper.createLinear(-2, -2, Gravity.TOP, 0, 0, 0, 0))
        subtitleView = TextView(context)
        subtitleView.setText(subtitle)
        subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13)
        subtitleView.setTextColor(Theme.getColor(Theme.key_dialogTextGray3))
        titleBlock.addView(subtitleView, LayoutHelper.createLinear(-2, -2, Gravity.TOP, 0, 2, 0, 0))
        selectAllView = TextView(context)
        selectAllView.setText(getString("select_all", "Select all"))
        selectAllView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13)
        selectAllView.setTypeface(AndroidUtilities.bold())
        selectAllView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText))
        selectAllView.setGravity(Gravity.CENTER)
        selectAllView.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(18), Theme.getColor(Theme.key_windowBackgroundWhite)))
        selectAllView.setClickable(True)
        def onSelectAll(v):
            try:
                allOn = all(pending.values())
                for ck in pending:
                    pending[ck] = not allOn
                    sw = switchViews.get(ck)
                    if sw is not None:
                        sw.setChecked(not allOn, True)
            except Exception as ex:
                e(f"confirmation select all failed: {ex}")
        selectAllView.setOnClickListener(OnClickListener(onSelectAll))
        headerRow.addView(selectAllView, LayoutHelper.createLinear(-2, 36, Gravity.CENTER_VERTICAL, 8, 0, 0, 0))
        selectAllView.setPadding(AndroidUtilities.dp(14), 0, AndroidUtilities.dp(14), 0)
        for groupName, groupKeys in groups:
            if groupName is not None:
                groupLabel = TextView(context)
                groupLabel.setText(groupName)
                groupLabel.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12)
                groupLabel.setTypeface(AndroidUtilities.bold())
                groupLabel.setTextColor(Theme.getColor(Theme.key_dialogTextGray3))
                try:
                    groupLabel.setLetterSpacing(0.06)
                except Exception:
                    pass
                contentLayout.addView(groupLabel, LayoutHelper.createLinear(-1, -2, Gravity.TOP, 20, 14, 20, 8))
            card = LinearLayout(context)
            card.setOrientation(LinearLayout.VERTICAL)
            card.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(14), Theme.getColor(Theme.key_windowBackgroundWhite)))
            cardTop = 16 if groupName is None else 0
            contentLayout.addView(card, LayoutHelper.createLinear(-1, -2, Gravity.TOP, 16, cardTop, 16, 0))
            for rowIdx, childKey in enumerate(groupKeys):
                childText, childDefault, _parent = customSwitchChildMeta.get(childKey, (childKey, False, key))
                row = LinearLayout(context)
                row.setOrientation(LinearLayout.HORIZONTAL)
                row.setGravity(Gravity.CENTER_VERTICAL)
                row.setClickable(True)
                row.setPadding(AndroidUtilities.dp(14), 0, AndroidUtilities.dp(14), 0)
                card.addView(row, LayoutHelper.createLinear(-1, 44, Gravity.TOP, 0, 0, 0, 0))
                label = TextView(context)
                label.setText(childText)
                label.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15)
                label.setTextColor(Theme.getColor(Theme.key_dialogTextBlack))
                label.setGravity(Gravity.CENTER_VERTICAL)
                row.addView(label, LayoutHelper.createLinear(0, -1, 1.0, Gravity.CENTER_VERTICAL, 0, 0, 0, 0))
                sw = Switch(context)
                sw.setColors(Theme.key_switchTrack, Theme.key_switchTrackChecked, Theme.key_windowBackgroundWhite, Theme.key_windowBackgroundWhite)
                sw.setChecked(pending[childKey], False)
                switchViews[childKey] = sw
                row.addView(sw, LayoutHelper.createLinear(46, 28, Gravity.CENTER_VERTICAL, 0, 0, 0, 0))
                def makeToggle(ck):
                    def toggle():
                        pending[ck] = not pending[ck]
                        s = switchViews.get(ck)
                        if s is not None:
                            s.setChecked(pending[ck], True)
                    return toggle
                toggleFn = makeToggle(childKey)
                def onRowClick(v, ck=childKey, fn=toggleFn):
                    try:
                        v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    except Exception:
                        pass
                    fn()
                row.setOnClickListener(OnClickListener(onRowClick))
                sw.setOnClickListener(OnClickListener(lambda v, fn=toggleFn: fn()))
        contentLayout.setPadding(0, 0, 0, AndroidUtilities.dp(100))
        footer = LinearLayout(context)
        footer.setOrientation(LinearLayout.HORIZONTAL)
        footer.setGravity(Gravity.CENTER_VERTICAL)
        footer.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray))
        footer.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(12), AndroidUtilities.dp(16), AndroidUtilities.dp(28))
        root.addView(footer, LayoutHelper.createFrame(-1, -2, Gravity.BOTTOM, 0, 0, 0, 0))
        saveView = TextView(context)
        saveView.setText(getString("save", "Save"))
        saveView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16)
        saveView.setTypeface(AndroidUtilities.bold())
        saveView.setTextColor(Theme.getColor(Theme.key_featuredStickers_buttonText))
        saveView.setGravity(Gravity.CENTER)
        saveView.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(25), Theme.getColor(Theme.key_featuredStickers_addButton)))
        try:
            saveView.setForeground(Theme.AdaptiveRipple.rect(Theme.getColor(Theme.key_featuredStickers_addButton), float(AndroidUtilities.dp(25))))
        except Exception:
            pass
        saveView.setClickable(True)
        def onSave(v):
            try:
                for ck, val in pending.items():
                    settings.set(ck, bool(val), reload_settings=False)
                anyOn = any(pending.values())
                settings.set(key, anyOn, reload_settings=False)
                refreshHeaderSwitch(key, anyOn)
                if key == "hide_star_reaction":
                    ui.refreshPreview("ReactionPreview", bool(settings.get("star_reaction_hide_menu", False)), bool(settings.get("star_reaction_hide_cells", False)))
                ui.applyHooks()
                invalidateSearchCache(ui)
            except Exception as ex:
                e(f"confirmation save failed: {ex}")
            try:
                bottomSheet.dismiss()
            except Exception:
                pass
        saveView.setOnClickListener(OnClickListener(onSave))
        footer.addView(saveView, LayoutHelper.createLinear(-1, 50, Gravity.CENTER_VERTICAL, 0, 0, 0, 0))
        def refreshHeader():
            try:
                anyOn = any(settings.get(sk, sd) for sk, sd in children)
                settings.set(key, anyOn)
                refreshHeaderSwitch(key, anyOn)
            except Exception:
                pass
        try:
            bottomSheet.setOnDismissListener(lambda dialog: refreshHeader())
        except Exception:
            pass
        bottomSheet.setCustomView(root)
        bottomSheet.show()
    except Exception as ex:
        e(f"confirmation sheet failed for {key}: {ex}")


def toggleAll(ui, key, children):
    newVal = not any(settings.get(ck, cd) for ck, cd in children)
    for ck, _ in children:
        settings.set(ck, newVal, reload_settings=False)
    if key == "hide_star_reaction":
        ui.refreshPreview("ReactionPreview", bool(settings.get("star_reaction_hide_menu", False)), bool(settings.get("star_reaction_hide_cells", False)))
    ui.applyHooks()
    invalidateSearchCache(ui)
    settings.set(key, newVal)
    refreshHeaderSwitch(key, newVal)


