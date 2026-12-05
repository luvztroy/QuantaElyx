from android_utils import run_on_ui_thread
from client_utils import get_last_fragment
from elyx import Callback, OnClickListener, gen
from hook_utils import find_class
from org.telegram.messenger import AndroidUtilities, MediaDataController, ImageLocation, R as R_tg

from core.qlog import d, w, e
from core.utils import getString


def resolve(name):
    for mod in ("quanta.localization", "quanta.updater", "quanta.settings"):
        try:
            m = __import__(mod, fromlist=[name])
            fn = getattr(m, name, None)
            if fn:
                return fn
        except Exception as ex:
            d(f"[bottom_sheet] resolve import failed: {ex}")
            pass
    return None


def getRestartApp():
    try:
        from widgets.multiSelector import restartApp
        return restartApp
    except Exception as ex:
        d(f"[bottom_sheet] restart app import failed: {ex}")
        pass
    fn = resolve("restartApp")
    if fn:
        return fn
    def fallback(fragment=None):
        try:
            from org.telegram.messenger import ApplicationLoader
            from android.content import Intent
            ctx = ApplicationLoader.applicationContext
            pm = ctx.getPackageManager()
            intent = pm.getLaunchIntentForPackage(ctx.getPackageName())
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(intent)
            import os
            os._exit(0)
        except Exception as ex:
            e(f"restart fallback failed: {ex}")
    return fallback


class BottomSheet:
    def __init__(self, context, activity, fragment):
        self.context = context
        self.activity = activity
        self.fragment = fragment
        self.bottomSheet = None
        self.downloadButton = None

    def loadStickerAvatar(self, avatarView, packName, index):
        try:
            account = self.fragment.getCurrentAccount() if hasattr(self.fragment, 'getCurrentAccount') else 0
            media = MediaDataController.getInstance(account)
            if not media:
                return

            stickerSet = media.getStickerSetByName(packName)
            if stickerSet and stickerSet.documents and stickerSet.documents.size() > index:
                doc = stickerSet.documents.get(index)
                avatarView.setImage(ImageLocation.getForDocument(doc), "90_90", None, 0, doc)
                return

            from org.telegram.tgnet import TLRPC
            inputSet = TLRPC.TL_inputStickerSetShortName()
            inputSet.short_name = packName

            def onResponse(result):
                try:
                    if result and result.documents and result.documents.size() > index:
                        doc = result.documents.get(index)
                        run_on_ui_thread(lambda: avatarView.setImage(ImageLocation.getForDocument(doc), "90_90", None, 0, doc))
                except BaseException as ex:
                    d(f"[bottom_sheet] sticker avatar response failed: {ex}")
                    pass

            media.getStickerSet(inputSet, None, False, Callback(onResponse))
        except BaseException as ex:
            d(f"[bottom_sheet] load sticker avatar failed: {ex}")
            pass

    def build(self, title, subtitle=None, description=None, descriptionEntities=None, githubUrl=None, pluginName=None,
                           stickerPack=None, stickerIndex=None, buttonText=None,
                           button2Text=None, showCloseButton=True,
                           stickerCircle=True, stickerSize=90, descriptionCentered=False,
                           onButtonClick=None, onButton2Click=None,
                           titleSubtitleGap=15, lottieRaw=None):
        from org.telegram.ui.ActionBar import BottomSheet, Theme
        from org.telegram.ui.Components import LayoutHelper, BackupImageView
        from android.widget import LinearLayout, TextView, ImageView, FrameLayout
        from android.view import Gravity
        from android.util import TypedValue
        from androidx.core.widget import NestedScrollView

        if buttonText is None:
            buttonText = getString("download", "Download")

        self.bottomSheet = BottomSheet(self.context, False, self.fragment.getResourceProvider())
        self.bottomSheet.setApplyBottomPadding(False)
        self.bottomSheet.setApplyTopPadding(False)
        self.bottomSheet.fixNavigationBar(Theme.getColor(Theme.key_windowBackgroundWhite))
        self.bottomSheet.setCanDismissWithSwipe(False)

        btnHeight = (48 * (2 if button2Text and onButton2Click else 1)) + (10 if button2Text and onButton2Click else 0) + 28

        mainContainer = FrameLayout(self.context)

        linearLayout = LinearLayout(self.context)
        linearLayout.setOrientation(LinearLayout.VERTICAL)
        linearLayout.setClickable(True)

        frameLayout = FrameLayout(self.context)
        frameLayout.addView(linearLayout)

        scrollView = NestedScrollView(self.context)
        scrollView.addView(frameLayout)
        scrollView.setClipToPadding(False)
        scrollView.setPadding(0, 0, 0, AndroidUtilities.dp(btnHeight))
        scrollView.setFillViewport(False)

        maxScrollPx = int(AndroidUtilities.displaySize.y * 0.9 - AndroidUtilities.dp(btnHeight))
        Enforcer = gen(find_class("android.view.ViewTreeObserver$OnGlobalLayoutListener"), "onGlobalLayout")
        enforcerRef = []
        def enforce():
            try:
                if scrollView.getHeight() > maxScrollPx:
                    lp = scrollView.getLayoutParams()
                    lp.height = maxScrollPx
                    scrollView.setLayoutParams(lp)
                scrollView.getViewTreeObserver().removeOnGlobalLayoutListener(enforcerRef[0])
            except Exception as ex:
                d(f"[bottom_sheet] max height enforce failed: {ex}")
                pass
        enforcerRef.append(Enforcer(enforce))
        scrollView.getViewTreeObserver().addOnGlobalLayoutListener(enforcerRef[0])

        mainContainer.addView(scrollView, LayoutHelper.createFrame(-1, -2, Gravity.TOP))

        if showCloseButton:
            closeView = ImageView(self.context)
            closeView.setBackground(Theme.createSelectorDrawable(Theme.getColor(Theme.key_listSelector)))
            closeView.setColorFilter(Theme.getColor(Theme.key_sheet_other))
            closeView.setImageResource(R_tg.drawable.ic_layer_close)
            bs = self.bottomSheet
            closeView.setOnClickListener(OnClickListener(lambda v: bs.dismiss()))
            pad = AndroidUtilities.dp(8)
            closeView.setPadding(pad, pad, pad, pad)
            frameLayout.addView(closeView, LayoutHelper.createFrame(36, 36, Gravity.TOP | Gravity.END, 6, 8, 8, 0))

        if lottieRaw:
            from org.telegram.ui.Components import RLottieImageView
            avatarView = RLottieImageView(self.context)
            lottieSize = AndroidUtilities.dp(stickerSize)
            avatarView.setAnimation(lottieRaw, lottieSize, lottieSize)
            avatarView.playAnimation()
        else:
            avatarView = BackupImageView(self.context)
            avatarView.setRoundRadius(AndroidUtilities.dp(45 if stickerCircle else 0))

        linearLayout.addView(avatarView, LayoutHelper.createLinear(stickerSize, stickerSize, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 17, 20, 17, 0))

        try:
            if stickerPack and not lottieRaw:
                self.loadStickerAvatar(avatarView, stickerPack, stickerIndex or 0)
        except Exception as ex:
            d(f"[bottom_sheet] load sticker avatar call failed: {ex}")
            pass

        titleView = TextView(self.context)
        titleView.setTypeface(AndroidUtilities.bold())
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20)
        titleView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText))
        titleView.setText(title)
        titleView.setGravity(Gravity.CENTER_HORIZONTAL)
        linearLayout.addView(titleView, LayoutHelper.createLinear(-1, -2, 0, 40, 20, 40, 0))

        if subtitle:
            subView = TextView(self.context)
            subView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14)
            subView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText))
            subView.setText(subtitle)
            subView.setGravity(Gravity.CENTER_HORIZONTAL)
            linearLayout.addView(subView, LayoutHelper.createLinear(-1, -2, 0, 21, titleSubtitleGap, 21, 8))

        if description:
            from org.telegram.ui.Components.spoilers import SpoilersTextView
            from org.telegram.messenger import MessageObject
            descView = SpoilersTextView(self.context)
            descView.setGravity((Gravity.CENTER_HORIZONTAL if descriptionCentered else Gravity.LEFT) | Gravity.TOP)
            try:
                if hasattr(description, 'toString'):
                    if descriptionEntities and descriptionEntities.size() > 0:
                        MessageObject.replaceAnimatedEmoji(description, descriptionEntities, descView.getPaint().getFontMetricsInt())
                    descView.setText(description)
                else:
                    descView.setText(AndroidUtilities.replaceTags(str(description).replace("\\n", "\n")))
            except:
                descView.setText(str(description))
            descView.setTextColor(Theme.getColor(Theme.key_dialogTextBlack))
            descView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15)
            try: descView.setMovementMethod(AndroidUtilities.LinkMovementMethodMy())
            except Exception as ex:
                d(f"[bottom_sheet] link movement method failed: {ex}")
                pass
            descView.setLinkTextColor(Theme.getColor(Theme.key_dialogTextLink))
            linearLayout.addView(descView, LayoutHelper.createLinear(-1, -2, Gravity.LEFT | Gravity.TOP, 23, 15, 23, 20))

        buttonContainer = LinearLayout(self.context)
        buttonContainer.setOrientation(LinearLayout.VERTICAL)
        buttonContainer.setClickable(True)
        buttonContainer.setBackgroundColor(Theme.getColor(Theme.key_dialogBackground))
        buttonContainer.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(14), AndroidUtilities.dp(14), AndroidUtilities.dp(14))

        self.downloadButton = TextView(self.context)
        self.downloadButton.setBackground(Theme.createSimpleSelectorRoundRectDrawable(
            AndroidUtilities.dp(24), Theme.getColor(Theme.key_featuredStickers_addButton),
            Theme.getColor(Theme.key_featuredStickers_addButtonPressed)))
        self.downloadButton.setGravity(Gravity.CENTER)
        self.downloadButton.setSingleLine(True)

        self.downloadButton.setText(buttonText)
        self.downloadButton.setTextColor(Theme.getColor(Theme.key_featuredStickers_buttonText))
        self.downloadButton.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14)
        self.downloadButton.setTypeface(AndroidUtilities.bold())

        sheet = self
        def downloadClick(v):
            if onButtonClick:
                onButtonClick()
            if sheet.bottomSheet: sheet.bottomSheet.dismiss()
        self.downloadButton.setOnClickListener(OnClickListener(downloadClick))
        buttonContainer.addView(self.downloadButton, LayoutHelper.createLinear(-1, 48, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 0))

        if button2Text and onButton2Click:
            from org.telegram.ui.Stories.recorder import ButtonWithCounterView
            btn2 = ButtonWithCounterView(self.context, False, self.fragment.getResourceProvider())
            btn2.setText(button2Text, False)
            try:
                btn2.setRoundRadius(24)
            except Exception as ex:
                d(f"[bottom_sheet] button round radius failed: {ex}")
                pass
            try:
                btn2.setBackground(Theme.createSimpleSelectorRoundRectDrawable(
                    AndroidUtilities.dp(24), Theme.getColor(Theme.key_buttonNeutral),
                    Theme.getColor(Theme.key_buttonNeutral)))
            except Exception as ex:
                d(f"[bottom_sheet] button background failed: {ex}")
                pass
            def btn2Click(v):
                onButton2Click()
                if sheet.bottomSheet: sheet.bottomSheet.dismiss()
            btn2.setOnClickListener(OnClickListener(btn2Click))
            buttonContainer.addView(btn2, LayoutHelper.createLinear(-1, 48, Gravity.CENTER_HORIZONTAL, 0, 10, 0, 0))

        mainContainer.addView(buttonContainer, LayoutHelper.createFrame(-1, -2, Gravity.BOTTOM))

        self.bottomSheet.setCustomView(mainContainer)
        try:
            nestedScrollField = self.bottomSheet.getClass().getDeclaredField("nestedScrollChild")
            nestedScrollField.setAccessible(True)
            nestedScrollField.set(self.bottomSheet, scrollView)
        except Exception as ex:
            d(f"[bottom_sheet] nested scroll field failed: {ex}")
            pass

    def show(self):
        try:
            if self.bottomSheet:
                self.bottomSheet.show()
        except Exception as ex:
            e(f"BottomSheet show failed: {ex}")


def showBottomSheet(title, subtitle=None, description=None, description_entities=None, github_url=None, plugin_name=None, sticker_pack=None, sticker_index=None, button_text=None, button2_text=None, show_close_button=True, sticker_circle=True, sticker_size=90, description_centered=False, on_button_click=None, on_button2_click=None, title_subtitle_gap=15, lottie_raw=None):
    try:
        def createAndShow():
            try:
                currentFragment = get_last_fragment()
                if not currentFragment:
                    w("Cannot show bottom sheet, no current fragment.")
                    return

                activity = currentFragment.getParentActivity()
                if not activity:
                    w("Cannot show bottom sheet, no activity.")
                    return

                bottomSheet = BottomSheet(activity, activity, currentFragment)
                bottomSheet.build(title, subtitle, description, description_entities, github_url, plugin_name, sticker_pack, sticker_index, button_text, button2_text, show_close_button, sticker_circle, sticker_size, description_centered, on_button_click, on_button2_click, title_subtitle_gap, lottieRaw=lottie_raw)
                bottomSheet.show()
                d(f"BottomSheet shown: {title}")

            except Exception as ex:
                e(f"Error showing bottom sheet: {str(ex)}")

        run_on_ui_thread(createAndShow)

    except Exception as ex:
        e(f"Error in BottomSheet: {str(ex)}")
