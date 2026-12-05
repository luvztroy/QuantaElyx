import store as settings
from core.qlog import d, e

_welcomeQueued = False


def showHighlightsSheet(title, subtitle, highlights, buttonText, onButton, onDismiss=None, button2Text=None, onButton2=None, loadIcon=None, rowClicks=None, checkedIndex=-1):
    try:
        from client_utils import get_last_fragment
        from android_utils import OnClickListener
        from org.telegram.ui.ActionBar import BottomSheet, Theme
        from org.telegram.ui.Components import LayoutHelper
        from org.telegram.messenger import AndroidUtilities, R as RTg
        from android.widget import LinearLayout, TextView, FrameLayout, ImageView
        from android.view import Gravity, View
        from android.util import TypedValue
        from androidx.core.widget import NestedScrollView
        from android.graphics.drawable import GradientDrawable
        fragment = get_last_fragment()
        if fragment is None:
            return False
        context = fragment.getContext()
        bottomSheet = BottomSheet(context, False, fragment.getResourceProvider())
        bottomSheet.setApplyBottomPadding(False)
        bottomSheet.setApplyTopPadding(False)
        bottomSheet.fixNavigationBar(Theme.getColor(Theme.key_windowBackgroundGray))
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
        from org.telegram.ui.Components import BackupImageView
        iconView = BackupImageView(context)
        iconView.setRoundRadius(AndroidUtilities.dp(36))
        try:
            if loadIcon is not None:
                loadIcon(iconView)
            else:
                from widgets.dexSheet import loadQuantaIcon
                loadQuantaIcon(iconView)
        except Exception:
            try:
                from widgets.dexSheet import loadQuantaIcon
                loadQuantaIcon(iconView)
            except Exception:
                pass
        contentLayout.addView(iconView, LayoutHelper.createLinear(72, 72, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 8, 0, 0))
        titleView = TextView(context)
        titleView.setText(title)
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20)
        titleView.setTypeface(AndroidUtilities.bold())
        titleView.setTextColor(Theme.getColor(Theme.key_dialogTextBlack))
        titleView.setGravity(Gravity.CENTER)
        contentLayout.addView(titleView, LayoutHelper.createLinear(-1, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 16, 16, 16, 0))
        subtitleView = TextView(context)
        subtitleView.setText(subtitle)
        subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13)
        subtitleView.setTextColor(Theme.getColor(Theme.key_dialogTextGray3))
        subtitleView.setGravity(Gravity.CENTER)
        contentLayout.addView(subtitleView, LayoutHelper.createLinear(-1, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 16, 4, 16, 0))
        card = LinearLayout(context)
        card.setOrientation(LinearLayout.VERTICAL)
        card.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(14), Theme.getColor(Theme.key_windowBackgroundWhite)))
        contentLayout.addView(card, LayoutHelper.createLinear(-1, -2, Gravity.TOP, 16, 16, 16, 0))
        for index, (iconName, highlightTitle, highlightSub) in enumerate(highlights):
            row = LinearLayout(context)
            row.setOrientation(LinearLayout.HORIZONTAL)
            row.setGravity(Gravity.CENTER_VERTICAL)
            row.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12), AndroidUtilities.dp(14), AndroidUtilities.dp(12))
            card.addView(row, LayoutHelper.createLinear(-1, -2, Gravity.TOP, 0, 0, 0, 0))
            iconBox = FrameLayout(context)
            iconBoxBg = GradientDrawable()
            iconBoxBg.setCornerRadius(AndroidUtilities.dp(10))
            iconBoxBg.setColor(Theme.getColor(Theme.key_windowBackgroundGray))
            iconBox.setBackground(iconBoxBg)
            rowIcon = ImageView(context)
            try:
                drawableId = getattr(RTg.drawable, iconName, 0)
                if drawableId:
                    rowIcon.setImageResource(drawableId)
                    rowIcon.setColorFilter(Theme.getColor(Theme.key_windowBackgroundWhiteGrayIcon))
            except Exception:
                pass
            iconBox.addView(rowIcon, LayoutHelper.createFrame(24, 24, Gravity.CENTER, 0, 0, 0, 0))
            row.addView(iconBox, LayoutHelper.createLinear(40, 40, Gravity.CENTER_VERTICAL, 0, 0, 0, 0))
            textBlock = LinearLayout(context)
            textBlock.setOrientation(LinearLayout.VERTICAL)
            row.addView(textBlock, LayoutHelper.createLinear(0, -2, 1.0, Gravity.CENTER_VERTICAL, 12, 0, 0, 0))
            rowTitle = TextView(context)
            rowTitle.setText(highlightTitle)
            rowTitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15)
            rowTitle.setTextColor(Theme.getColor(Theme.key_dialogTextBlack))
            textBlock.addView(rowTitle, LayoutHelper.createLinear(-2, -2, Gravity.TOP, 0, 0, 0, 0))
            rowSub = TextView(context)
            rowSub.setText(highlightSub)
            rowSub.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13)
            rowSub.setTextColor(Theme.getColor(Theme.key_dialogTextGray3))
            textBlock.addView(rowSub, LayoutHelper.createLinear(-2, -2, Gravity.TOP, 0, 2, 0, 0))
            if rowClicks is not None:
                try:
                    from org.telegram.ui.Components import RadioButton
                    radioView = RadioButton(context)
                    radioView.setSize(AndroidUtilities.dp(20))
                    radioView.setColor(Theme.getColor(Theme.key_radioBackground), Theme.getColor(Theme.key_radioBackgroundChecked))
                    radioView.setChecked(index == checkedIndex, False)
                    row.addView(radioView, LayoutHelper.createLinear(20, 20, Gravity.CENTER_VERTICAL, 12, 0, 0, 0))
                except Exception:
                    pass
            if rowClicks is not None and index < len(rowClicks) and rowClicks[index] is not None:
                row.setClickable(True)
                try:
                    row.setForeground(Theme.getSelectorDrawable(False))
                except Exception:
                    pass
                def onRowClick(v, _index=index):
                    try:
                        rowClicks[_index](bottomSheet)
                    except Exception:
                        pass
                row.setOnClickListener(OnClickListener(onRowClick))
        if buttonText is None:
            contentLayout.setPadding(0, 0, 0, AndroidUtilities.dp(28))
        else:
            bottomPad = 90 + 12
            if button2Text is not None and onButton2 is not None:
                bottomPad += 12 + 20
            contentLayout.setPadding(0, 0, 0, AndroidUtilities.dp(bottomPad))
            footer = LinearLayout(context)
            footer.setOrientation(LinearLayout.VERTICAL)
            footer.setGravity(Gravity.CENTER_VERTICAL)
            footer.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray))
            footer.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(12), AndroidUtilities.dp(16), AndroidUtilities.dp(28))
            root.addView(footer, LayoutHelper.createFrame(-1, -2, Gravity.BOTTOM, 0, 0, 0, 0))
            exploreView = TextView(context)
            exploreView.setText(buttonText)
            exploreView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16)
            exploreView.setTypeface(AndroidUtilities.bold())
            exploreView.setTextColor(Theme.getColor(Theme.key_featuredStickers_buttonText))
            exploreView.setGravity(Gravity.CENTER)
            exploreView.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(25), Theme.getColor(Theme.key_featuredStickers_addButton)))
            try:
                exploreView.setForeground(Theme.AdaptiveRipple.rect(Theme.getColor(Theme.key_featuredStickers_addButton), float(AndroidUtilities.dp(25))))
            except Exception:
                pass
            exploreView.setClickable(True)
            def onClick(v):
                try:
                    onButton(bottomSheet)
                except Exception:
                    pass
            exploreView.setOnClickListener(OnClickListener(onClick))
            footer.addView(exploreView, LayoutHelper.createLinear(-1, 50, Gravity.CENTER_VERTICAL, 0, 0, 0, 0))
            if button2Text is not None and onButton2 is not None:
                secondView = TextView(context)
                secondView.setText(button2Text)
                secondView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15)
                secondView.setTextColor(Theme.getColor(Theme.key_dialogTextGray3))
                secondView.setGravity(Gravity.CENTER)
                secondView.setClickable(True)
                def onSecondClick(v):
                    try:
                        onButton2(bottomSheet)
                    except Exception:
                        pass
                secondView.setOnClickListener(OnClickListener(onSecondClick))
                footer.addView(secondView, LayoutHelper.createLinear(-1, -2, Gravity.CENTER_HORIZONTAL, 0, 12, 0, 0))
        if onDismiss is not None:
            try:
                bottomSheet.setOnDismissListener(onDismiss)
            except Exception:
                pass
        bottomSheet.setCustomView(root)
        bottomSheet.show()
        return True
    except Exception as ex:
        e(f"highlights sheet failed: {ex}")
        return False


def showWelcomeSheet():
    isExteraLess = False
    try:
        from org.telegram.messenger import ApplicationLoader
        isExteraLess = ApplicationLoader.applicationContext.getPackageName() == "com.exteraless.app"
    except Exception:
        pass
    from core.utils import getString
    subtitle = getString("welcome_subtitle_exteraless", "Built on exteraGram APIs. Some features may not work on exteraLess.") if isExteraLess else getString("welcome_subtitle", "Rebuilt from scratch")
    def onSetup(sheet):
        try:
            settings.set("onboarding_shown", True)
        except Exception:
            pass
        try:
            import threading
            from widgets.dexSheet import ensureDexWithSheet
            threading.Thread(target=ensureDexWithSheet, daemon=True).start()
        except Exception:
            pass
        try:
            sheet.dismiss()
        except Exception:
            pass
    def onWelcomeDismiss(dialog):
        try:
            settings.set("onboarding_shown", True)
        except Exception:
            pass
        try:
            from core.dexstore import isReady
            from core.const import dex
            if isReady(dex):
                return
            import threading
            from widgets.dexSheet import ensureDexWithSheet
            threading.Thread(target=ensureDexWithSheet, daemon=True).start()
        except Exception:
            pass
    showHighlightsSheet(getString("welcome_title", "Welcome to the new Quanta!"), subtitle, [
        ("msg_photo_curve_solar", getString("welcome_made_for_you", "Made for you"), getString("welcome_made_for_you_sub", "Tweak it like we intended")),
        ("msg_theme", getString("welcome_fresh_look", "A fresh new look"), getString("welcome_fresh_look_sub", "Cleaner design, thoughtfully rebuilt")),
        ("msg_reactions_solar", getString("welcome_built_to_last", "Built to last"), getString("welcome_built_to_last_sub", "Stays reliable through Telegram updates")),
    ], getString("welcome_setup", "Setup"), onSetup, onWelcomeDismiss)


def permissionRows():
    from core.utils import getString
    return [
        ("msg_policy", getString("perm_explainer_control", "You're in control"), getString("perm_explainer_control_sub", "Each plugin lists what it needs: network, files, messages, hooks, native code. Switch off anything you don't trust.")),
        ("msg_stories_stealth", getString("perm_explainer_hidden", "Hidden code"), getString("perm_explainer_hidden_sub", "A plugin can download or decrypt code while running, and the scan will never see it.")),
        ("msg_info", getString("perm_explainer_sandbox", "No sandbox"), getString("perm_explainer_sandbox_sub", "Plugins run inside the app, so this controls access. It can't fully isolate a plugin you don't trust.")),
    ]


def showPermissionsSheet():
    from core.utils import getString
    def onGotIt(sheet):
        try:
            sheet.dismiss()
        except Exception:
            pass
    showHighlightsSheet(
        getString("perm_explainer_title", "Permissions are on"),
        getString("perm_explainer_subtitle", "Here's what this protects, and what it can't."),
        permissionRows(),
        getString("perm_explainer_got_it", "Got it"),
        onGotIt,
    )


def pluginIconLoader(iconPack, iconIndex):
    def loadPluginIcon(iconView):
        loaded = False
        try:
            if iconPack is not None and iconIndex is not None and iconIndex >= 0:
                from client_utils import get_last_fragment
                from org.telegram.messenger import MediaDataController, UserConfig
                fragment = get_last_fragment()
                if fragment is not None:
                    media = MediaDataController.getInstance(UserConfig.selectedAccount)
                    media.setPlaceholderImageByIndex(iconView, iconPack, iconIndex, "150_150", fragment.getResourceProvider())
                    loaded = True
        except Exception:
            loaded = False
        if not loaded:
            from widgets.dexSheet import loadQuantaIcon
            loadQuantaIcon(iconView)
    return loadPluginIcon


def showLevelSheet(iconPack, iconIndex, pluginName, checkedIndex, onPick):
    from core.utils import getString
    def pick(choice):
        def onRow(sheet):
            try:
                sheet.dismiss()
            except Exception:
                pass
            onPick(choice)
        return onRow
    showHighlightsSheet(
        getString("perm_grant_access", "Grant access"),
        pluginName,
        [
            ("msg_policy", getString("perm_trust_plugin", "Trust plugin"), getString("perm_trust_sub", "Full access to everything it asks for")),
            ("outline_header_lock_24", getString("perm_isolate_plugin", "Isolate plugin"), getString("perm_isolate_sub", "No access, runs with nothing")),
        ],
        None,
        None,
        rowClicks=[pick("trust"), pick("isolate")],
        checkedIndex=checkedIndex,
        loadIcon=pluginIconLoader(iconPack, iconIndex),
    )


def showInstallPromptSheet(iconPack, iconIndex, onEnable, onNeverAgain):
    from core.utils import getString
    def onEnableTap(sheet):
        try:
            sheet.dismiss()
        except Exception:
            pass
        onEnable()
    def onNeverTap(sheet):
        try:
            sheet.dismiss()
        except Exception:
            pass
        onNeverAgain()
    showHighlightsSheet(
        getString("perm_install_title", "Permissions are disabled"),
        getString("perm_explainer_subtitle", "Here's what this protects, and what it can't."),
        permissionRows(),
        getString("perm_install_enable", "Enable"),
        onEnableTap,
        button2Text=getString("perm_install_never", "Don't show this again"),
        onButton2=onNeverTap,
        loadIcon=pluginIconLoader(iconPack, iconIndex),
    )


def maybeShowWelcome():
    global _welcomeQueued
    try:
        if settings.get("onboarding_shown", False) or _welcomeQueued:
            return
        from android_utils import run_on_ui_thread
        _welcomeQueued = True
        run_on_ui_thread(showWelcomeSheet)
    except Exception as ex:
        e(f"welcome sheet trigger failed: {ex}")
