from client_utils import get_last_fragment
from android_utils import run_on_ui_thread
from core.qlog import d, i, w, e
from core.utils import getString
from elyx import OnClickListener
import store as settings


def restartApp(fragment=None):
    try:
        from android.os import Process
        from android.content import Intent
        if fragment is None:
            fragment = get_last_fragment()
        if not fragment:
            return
        context = fragment.getContext()
        intent = context.getPackageManager().getLaunchIntentForPackage(context.getPackageName())
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK)
        context.startActivity(intent)
        Process.killProcess(Process.myPid())
    except Exception as ex:
        e(f"Error restarting app: {ex}")


def showMultiSelector(items, title, subtitle, setting_keys, plugin_instance, on_selection_change=None, action_text=None, show_count=True, on_action_click=None, show_select_all=False):
    try:
        d(f"MultiSelector: {title} with {len(items)} items")
        fragment = get_last_fragment()
        if not fragment:
            w("MultiSelector: no fragment")
            return

        context = fragment.getContext()

        if not hasattr(plugin_instance, 'multiSelectorSettings'):
            plugin_instance.multiSelectorSettings = set()
        plugin_instance.multiSelectorSettings.update(setting_keys)

        from org.telegram.ui.ActionBar import BottomSheet
        from org.telegram.ui.Components import LayoutHelper
        from org.telegram.messenger import AndroidUtilities
        from android.widget import LinearLayout, TextView, FrameLayout
        from android.view import Gravity, View, HapticFeedbackConstants
        from android.util import TypedValue
        from androidx.core.widget import NestedScrollView
        from org.telegram.ui.ActionBar import Theme
        from org.telegram.ui.Components import CheckBox2
        from android.graphics.drawable import GradientDrawable

        bottomSheet = BottomSheet(context, False, fragment.getResourceProvider())
        bottomSheet.setApplyBottomPadding(False)
        bottomSheet.setApplyTopPadding(False)
        bottomSheet.fixNavigationBar(Theme.getColor(Theme.key_windowBackgroundWhite))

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
        titleTextView = TextView(context)
        titleTextView.setText(title)
        titleTextView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20)
        titleTextView.setTypeface(AndroidUtilities.bold())
        titleTextView.setTextColor(Theme.getColor(Theme.key_dialogTextBlack))
        titleBlock.addView(titleTextView, LayoutHelper.createLinear(-2, -2, Gravity.TOP, 0, 0, 0, 0))
        subtitleTextView = TextView(context)
        subtitleTextView.setText(subtitle)
        subtitleTextView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13)
        subtitleTextView.setTextColor(Theme.getColor(Theme.key_dialogTextGray3))
        titleBlock.addView(subtitleTextView, LayoutHelper.createLinear(-2, -2, Gravity.TOP, 0, 2, 0, 0))

        selectedItems = set()
        checkboxes = {}
        selectAllButton = [None]

        def updateActionText():
            if action_text:
                count = len(selectedItems)
                if show_count:
                    actionButton.setText(f"{action_text} ({count})")
                else:
                    actionButton.setText(action_text)
            actionButton.setEnabled(True)

        def saveSelection(indices):
            for idx, key in enumerate(setting_keys):
                settings.set(key, idx in indices)

        def onSelectionChanged(selectedIndices):
            saveSelection(selectedIndices)

            if on_selection_change:
                selectedKeys = [setting_keys[idx] for idx in selectedIndices]
                shouldRestart = on_selection_change(selectedKeys)
                if shouldRestart:
                    actionButton.setText(getString("restart_to_apply_changes", "Restart to apply changes"))
                else:
                    updateActionText()

        if show_select_all:
            selectAllView = TextView(context)
            selectAllView.setText(getString("select_all", "Select all"))
            selectAllView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13)
            selectAllView.setTypeface(AndroidUtilities.bold())
            selectAllView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText))
            selectAllView.setGravity(Gravity.CENTER)
            selectAllView.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(18), Theme.getColor(Theme.key_windowBackgroundWhite)))
            selectAllView.setClickable(True)
            selectAllButton[0] = selectAllView

            def onSelectAll(v):
                if len(selectedItems) == len(items):
                    selectedItems.clear()
                    for checkbox in checkboxes.values():
                        checkbox.setChecked(False, True)
                    selectAllView.setText(getString("select_all", "Select all"))
                else:
                    selectedItems.clear()
                    for idx in range(len(items)):
                        selectedItems.add(idx)
                        checkboxes[idx].setChecked(True, True)
                    selectAllView.setText(getString("deselect_all", "Deselect All"))

                updateActionText()

                if onSelectionChanged:
                    onSelectionChanged(list(selectedItems))

            selectAllView.setOnClickListener(OnClickListener(onSelectAll))
            headerRow.addView(selectAllView, LayoutHelper.createLinear(-2, 36, Gravity.CENTER_VERTICAL, 8, 0, 0, 0))
            selectAllView.setPadding(AndroidUtilities.dp(14), 0, AndroidUtilities.dp(14), 0)

        card = LinearLayout(context)
        card.setOrientation(LinearLayout.VERTICAL)
        card.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(14), Theme.getColor(Theme.key_windowBackgroundWhite)))
        contentLayout.addView(card, LayoutHelper.createLinear(-1, -2, Gravity.TOP, 16, 16, 16, 0))

        def onItemClick(v, itemIndex):
            try:
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            except Exception:
                pass
            checkbox = checkboxes.get(itemIndex)
            if checkbox:
                if itemIndex in selectedItems:
                    selectedItems.remove(itemIndex)
                    checkbox.setChecked(False, True)
                else:
                    selectedItems.add(itemIndex)
                    checkbox.setChecked(True, True)

                updateActionText()

                if show_select_all and selectAllButton[0]:
                    if len(selectedItems) == len(items):
                        selectAllButton[0].setText(getString("deselect_all", "Deselect All"))
                    else:
                        selectAllButton[0].setText(getString("select_all", "Select all"))

                if onSelectionChanged:
                    onSelectionChanged(list(selectedItems))

        for idx, itemText in enumerate(items):
            row = LinearLayout(context)
            row.setOrientation(LinearLayout.HORIZONTAL)
            row.setGravity(Gravity.CENTER_VERTICAL)
            row.setClickable(True)
            row.setPadding(AndroidUtilities.dp(14), 0, AndroidUtilities.dp(14), 0)
            card.addView(row, LayoutHelper.createLinear(-1, 44, Gravity.TOP, 0, 0, 0, 0))

            textView = TextView(context)
            textView.setText(itemText)
            textView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15)
            textView.setTextColor(Theme.getColor(Theme.key_dialogTextBlack))
            textView.setGravity(Gravity.CENTER_VERTICAL)
            row.addView(textView, LayoutHelper.createLinear(0, -1, 1.0, Gravity.CENTER_VERTICAL, 0, 0, 0, 0))

            checkbox = CheckBox2(context, 21, fragment.getResourceProvider())
            checkbox.setColor(Theme.key_dialogRoundCheckBox, Theme.key_checkboxDisabled, Theme.key_dialogRoundCheckBoxCheck)
            checkbox.setDrawUnchecked(True)
            checkbox.setDrawBackgroundAsArc(10)
            checkbox.setChecked(False, False)
            checkbox.setVisibility(1)
            checkboxes[idx] = checkbox
            row.addView(checkbox, LayoutHelper.createLinear(24, 24, Gravity.CENTER_VERTICAL, 0, 0, 0, 0))

            row.setOnClickListener(OnClickListener(lambda v, itemIndex=idx: onItemClick(v, itemIndex)))

        contentLayout.setPadding(0, 0, 0, AndroidUtilities.dp(100))

        footer = LinearLayout(context)
        footer.setOrientation(LinearLayout.HORIZONTAL)
        footer.setGravity(Gravity.CENTER_VERTICAL)
        footer.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray))
        footer.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(12), AndroidUtilities.dp(16), AndroidUtilities.dp(28))
        root.addView(footer, LayoutHelper.createFrame(-1, -2, Gravity.BOTTOM, 0, 0, 0, 0))

        actionButton = TextView(context)
        actionButton.setTextColor(Theme.getColor(Theme.key_featuredStickers_buttonText))
        actionButton.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16)
        actionButton.setTypeface(AndroidUtilities.bold())
        actionButton.setGravity(Gravity.CENTER)
        actionButton.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(25), Theme.getColor(Theme.key_featuredStickers_addButton)))
        try:
            actionButton.setForeground(Theme.AdaptiveRipple.rect(Theme.getColor(Theme.key_featuredStickers_addButton), float(AndroidUtilities.dp(25))))
        except Exception:
            pass
        actionButton.setClickable(True)
        actionButton.setSingleLine(True)
        updateActionText()
        actionButton.setEnabled(True)

        def onActionClick(v):
            d(f"MultiSelector action clicked: {sorted(selectedItems)}")
            if on_action_click:
                selectedKeys = [setting_keys[idx] for idx in selectedItems]
                on_action_click(selectedKeys)
                run_on_ui_thread(lambda: bottomSheet.dismiss())
                return

            saveSelection(selectedItems)

            if on_selection_change:
                selectedKeys = [setting_keys[idx] for idx in selectedItems]
                shouldRestart = on_selection_change(selectedKeys)
                if shouldRestart:
                    frag = get_last_fragment()
                    if frag:
                        restartApp(frag)
                    return

            run_on_ui_thread(lambda: bottomSheet.dismiss())

        actionButton.setOnClickListener(OnClickListener(onActionClick))
        footer.addView(actionButton, LayoutHelper.createLinear(-1, 50, Gravity.CENTER_VERTICAL, 0, 0, 0, 0))

        for idx, key in enumerate(setting_keys):
            isSelected = False

            settingValue = settings.get(key)
            if settingValue is not None:
                isSelected = bool(settingValue)

            if isSelected:
                selectedItems.add(idx)
                checkboxes[idx].setChecked(True, False)

        updateActionText()
        i(f"MultiSelector shown: {title}")

        bottomSheet.setCustomView(root)
        bottomSheet.show()

    except Exception as ex:
        e(f"MultiSelector failed: {ex}")
