import threading
import time

from android_utils import run_on_ui_thread
from client_utils import get_last_fragment
from java import jclass
import core.const as const
from core.qlog import d, e, i
from core.utils import getString
from elyx import OnClickListener

activeSheet = None


def _toJavaInt(value):
    value = int(value)
    if value > 0x7FFFFFFF:
        value -= 0x100000000
    return value


def _toJavaInteger(value):
    Integer = jclass("java.lang.Integer")
    return Integer(_toJavaInt(value))


def _createCheckIn(cls, parent, ctx, color, doneColor):
    ViewGroup = jclass("android.view.ViewGroup")
    Context = jclass("android.content.Context")
    intType = jclass("java.lang.Integer").TYPE
    m = cls.getMethod("createIn", ViewGroup, Context, intType, intType)
    return m.invoke(None, parent, ctx, _toJavaInteger(color), _toJavaInteger(doneColor))


def _setCheckStateById(cls, viewId, state):
    intType = jclass("java.lang.Integer").TYPE
    m = cls.getMethod("setStateById", intType, intType)
    m.invoke(None, _toJavaInteger(viewId), _toJavaInteger(state))


def _setCheckVisibleById(cls, viewId, visible):
    intType = jclass("java.lang.Integer").TYPE
    boolType = jclass("java.lang.Boolean").TYPE
    Boolean = jclass("java.lang.Boolean")
    m = cls.getMethod("setVisibleById", intType, boolType)
    m.invoke(None, _toJavaInteger(viewId), Boolean(bool(visible)))


def _loadDecemberSticker(avatarView):
    try:
        from org.telegram.messenger import MediaDataController, ImageLocation, UserConfig
        from org.telegram.tgnet import TLRPC
        from elyx import Callback
        media = MediaDataController.getInstance(UserConfig.selectedAccount)
        if not media:
            return False
        stickerSet = media.getStickerSetByName(const.iconPack)
        if stickerSet is not None and stickerSet.documents is not None and stickerSet.documents.size() > 1:
            doc = stickerSet.documents.get(1)
            avatarView.setImage(ImageLocation.getForDocument(doc), "216_216", None, 0, doc)
            return True
        inputSet = TLRPC.TL_inputStickerSetShortName()
        inputSet.short_name = const.iconPack

        def onResponse(result):
            try:
                if result is not None and result.documents is not None and result.documents.size() > 1:
                    doc = result.documents.get(1)
                    run_on_ui_thread(lambda: avatarView.setImage(ImageLocation.getForDocument(doc), "216_216", None, 0, doc))
            except BaseException as ex:
                d(f"[dex_sheet] december sticker response failed: {ex}")
                pass

        media.getStickerSet(inputSet, None, False, Callback(onResponse))
        return False
    except BaseException as ex:
        d(f"[dex_sheet] december sticker failed: {ex}")
        return False


def loadQuantaIcon(avatarView):
    try:
        import datetime
        if datetime.datetime.now().month == 12 and _loadDecemberSticker(avatarView):
            return
        from elyx import assets
        data = assets["quanta_icon.svg"].content_bytes()
        if not data:
            return
        if isinstance(data, bytes):
            raw = data
        else:
            raw = str(data).encode("utf-8")
        from android.graphics import Bitmap, Canvas
        from java import jclass
        from org.telegram.messenger import AndroidUtilities
        size = int(AndroidUtilities.dp(216))
        stream = jclass("java.io.ByteArrayInputStream")(raw)
        svg = jclass("com.caverock.androidsvg.SVG").getFromInputStream(stream)
        svg.setDocumentWidth(float(size))
        svg.setDocumentHeight(float(size))
        bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        svg.renderToCanvas(Canvas(bitmap))
        avatarView.setImageBitmap(bitmap)
    except Exception as ex:
        d(f"[dex_sheet] load quanta icon failed: {ex}")
        pass


def ensureDexWithSheet():
    from core.const import dex
    from core.dexstore import isReady, adoptIfMatching
    if isReady(dex):
        return
    if adoptIfMatching():
        return
    try:
        import store as settings
        if not settings.get("onboarding_shown", False):
            return
    except Exception:
        pass
    global activeSheet
    if activeSheet is not None and not activeSheet.dismissed:
        return
    fragment = None
    for _ in range(120):
        if const.closed:
            return
        fragment = get_last_fragment()
        if fragment is not None:
            break
        time.sleep(1)
    if fragment is None:
        e("[dexsheet] no fragment after 120s, giving up until next start")
        return
    run_on_ui_thread(showSheet)


def showSheet():
    global activeSheet
    if const.closed:
        return
    if activeSheet is not None and not activeSheet.dismissed:
        return
    try:
        fragment = get_last_fragment()
        if fragment is None:
            return
        activity = fragment.getParentActivity()
        if activity is None:
            return
        sheet = DexSheet(fragment, activity)
        activeSheet = sheet
        sheet.show()
        sheet.startDownload()
    except Exception as ex:
        e(f"[dexsheet] show failed: {ex}")


def _dexClassesLoaded():
    try:
        from core.dexloader import classCache
        from core.const import dex
        key = ("classes11.dex", "com.quanta.plugins.QuantaPluginList", dex)
        return key in classCache
    except Exception:
        return False


def updateSheetStep(index, state, detail=None):
    sheet = activeSheet
    if sheet is None or sheet.dismissed:
        return
    run_on_ui_thread(lambda: sheet.setStep(index, state, detail))


def updateSheetProgress(fraction):
    sheet = activeSheet
    if sheet is None or sheet.dismissed:
        return
    run_on_ui_thread(lambda: sheet.setProgress(fraction))


def finishSheet():
    sheet = activeSheet
    if sheet is None or sheet.dismissed:
        return
    run_on_ui_thread(lambda: sheet.finishAll())


class DexSheet:
    STEP_LABELS = ("Download update", "Verify archive", "Extract dex files", "Load dex files", "Apply method hooks", "Warm cache", "Finish")

    def __init__(self, fragment, activity):
        from core.qlog import i as _ilog
        _ilog(f"[dex_sheet] DexSheet init start, fragment={fragment} activity={activity}")
        from org.telegram.messenger import AndroidUtilities
        from org.telegram.ui.ActionBar import BottomSheet, Theme
        from org.telegram.ui.Components import LayoutHelper, BackupImageView
        from android.widget import LinearLayout, TextView, FrameLayout, ImageView
        from android.view import Gravity, View
        from android.util import TypedValue
        from androidx.core.widget import NestedScrollView
        from android.graphics.drawable import GradientDrawable

        self.fragment = fragment
        self.activity = activity
        self.dismissed = False
        self.downloading = True
        self.barW = 0
        self.lastName = ""
        self.lastUiMs = 0
        self.progress = 0.0
        self.shownAt = 0.0
        self.stepStates = ["waiting"] * len(self.STEP_LABELS)
        ctx = activity

        blackText = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText)
        grayText = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText)
        blue = Theme.getColor(Theme.key_featuredStickers_addButton)
        buttonTextColor = Theme.getColor(Theme.key_featuredStickers_buttonText)
        cardBg = Theme.getColor(Theme.key_windowBackgroundWhite)
        grayBg = Theme.getColor(Theme.key_windowBackgroundGray)
        dividerColor = Theme.getColor(Theme.key_divider)

        self.checkCls = None
        try:
            from core.dexloader import loadAssetClass
            parentLoader = activity.getClass().getClassLoader()
            self.checkCls = loadAssetClass("animation.dex", "com.quanta.DownloadCheckView", parentLoader)
        except Exception as ex:
            import traceback
            e(f"[dex_sheet] DownloadCheckView load failed: {ex}")
            e(f"[dex_sheet] load traceback: {traceback.format_exc()}")
            pass

        sheet = BottomSheet(ctx, False, fragment.getResourceProvider())
        sheet.setApplyBottomPadding(False)
        sheet.setApplyTopPadding(False)
        sheet.fixNavigationBar(Theme.getColor(Theme.key_windowBackgroundGray))
        sheet.setCanDismissWithSwipe(False)
        sheet.setCanDismissWithTouchOutside(False)
        self.sheet = sheet

        root = FrameLayout(ctx)
        sheetBg = GradientDrawable()
        sheetBg.setCornerRadii([AndroidUtilities.dp(24), AndroidUtilities.dp(24), AndroidUtilities.dp(24), AndroidUtilities.dp(24), 0, 0, 0, 0])
        sheetBg.setColor(grayBg)
        root.setBackground(sheetBg)

        scrollView = NestedScrollView(ctx)
        root.addView(scrollView, LayoutHelper.createFrame(-1, -1, Gravity.TOP, 0, 0, 0, 0))
        content = LinearLayout(ctx)
        content.setOrientation(LinearLayout.VERTICAL)
        content.setClickable(True)
        scrollView.addView(content, LayoutHelper.createFrame(-1, -2, Gravity.TOP, 0, 0, 0, 0))
        content.setPadding(0, 0, 0, AndroidUtilities.dp(32))

        handle = View(ctx)
        handleBg = GradientDrawable()
        handleBg.setCornerRadius(AndroidUtilities.dp(2))
        handleBg.setColor(Theme.getColor(Theme.key_dialogTextGray3))
        handle.setBackground(handleBg)
        content.addView(handle, LayoutHelper.createLinear(36, 4, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 10, 0, 16))

        header = LinearLayout(ctx)
        header.setOrientation(LinearLayout.HORIZONTAL)
        header.setGravity(Gravity.CENTER_VERTICAL)
        content.addView(header, LayoutHelper.createLinear(-1, -2, 0, 16, 8, 16, 0))

        iconView = BackupImageView(ctx)
        iconView.setRoundRadius(AndroidUtilities.dp(16))
        header.addView(iconView, LayoutHelper.createLinear(56, 56, Gravity.CENTER_VERTICAL, 0, 0, 0, 0))
        loadQuantaIcon(iconView)

        titles = LinearLayout(ctx)
        titles.setOrientation(LinearLayout.VERTICAL)
        header.addView(titles, LayoutHelper.createLinear(0, -2, 1.0, Gravity.CENTER_VERTICAL, 12, 0, 8, 0))

        title = TextView(ctx)
        title.setText(getString("dex_setup_title", "Setting up Quanta"))
        title.setTypeface(AndroidUtilities.bold())
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17)
        title.setTextColor(blackText)
        title.setSingleLine(True)
        titles.addView(title, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 0, 0))

        subtitle = TextView(ctx)
        subtitle.setText("One-time · no action needed")
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13)
        subtitle.setTextColor(grayText)
        subtitle.setSingleLine(True)
        titles.addView(subtitle, LayoutHelper.createLinear(-1, -2, 0, 0, 2, 0, 0))

        self.pctView = TextView(ctx)
        self.pctView.setText("0%")
        self.pctView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16)
        self.pctView.setTextColor(blackText)
        self.pctView.setGravity(Gravity.CENTER_VERTICAL | Gravity.END)
        header.addView(self.pctView, LayoutHelper.createLinear(-2, -2, Gravity.CENTER_VERTICAL, 0, 0, 0, 0))

        self.barRoot = FrameLayout(ctx)
        barBg = GradientDrawable()
        barBg.setCornerRadius(AndroidUtilities.dp(3))
        barBg.setColor(cardBg)
        self.barRoot.setBackground(barBg)
        content.addView(self.barRoot, LayoutHelper.createLinear(-1, 6, 0, 16, 16, 16, 0))

        self.barFill = View(ctx)
        fillBg = GradientDrawable()
        fillBg.setCornerRadius(AndroidUtilities.dp(3))
        fillBg.setColor(blue)
        self.barFill.setBackground(fillBg)
        self.barRoot.addView(self.barFill, LayoutHelper.createFrame(0, -1, Gravity.LEFT))

        stepsCard = LinearLayout(ctx)
        stepsCard.setOrientation(LinearLayout.VERTICAL)
        stepsCardBg = GradientDrawable()
        stepsCardBg.setCornerRadius(AndroidUtilities.dp(16))
        stepsCardBg.setColor(cardBg)
        stepsCard.setBackground(stepsCardBg)
        content.addView(stepsCard, LayoutHelper.createLinear(-1, -2, 0, 16, 16, 16, 0))

        self.stepCheck = []
        self.stepDetail = []
        self.stepIconWrap = []
        self.stepBlue = blue
        for idx, label in enumerate(self.STEP_LABELS):
            row = LinearLayout(ctx)
            row.setOrientation(LinearLayout.HORIZONTAL)
            row.setGravity(Gravity.CENTER_VERTICAL)
            stepsCard.addView(row, LayoutHelper.createLinear(-1, 52, 0, 0, 0, 0, 0))

            iconWrap = FrameLayout(ctx)
            row.addView(iconWrap, LayoutHelper.createLinear(24, 24, Gravity.CENTER_VERTICAL, 16, 0, 0, 0))
            self.stepIconWrap.append(iconWrap)

            check = None
            if self.checkCls is not None:
                try:
                    check = _createCheckIn(self.checkCls, iconWrap, ctx, blue, blue)
                except Exception as ex:
                    import traceback
                    e(f"[dex_sheet] row {idx} DownloadCheckView create failed: {ex}")
                    e(f"[dex_sheet] row {idx} create traceback: {traceback.format_exc()}")
                    check = None
            self.stepCheck.append(check)

            labelView = TextView(ctx)
            labelView.setText(label)
            labelView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15)
            labelView.setTextColor(blackText)
            labelView.setSingleLine(True)
            row.addView(labelView, LayoutHelper.createLinear(0, -2, 1.0, Gravity.CENTER_VERTICAL, 12, 0, 0, 0))

            detail = TextView(ctx)
            detail.setText("waiting")
            detail.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13)
            detail.setTextColor(grayText)
            detail.setSingleLine(True)
            row.addView(detail, LayoutHelper.createLinear(-2, -2, Gravity.CENTER_VERTICAL, 0, 0, 16, 0))
            self.stepDetail.append(detail)

            if idx < len(self.STEP_LABELS) - 1:
                div = View(ctx)
                div.setBackgroundColor(dividerColor)
                stepsCard.addView(div, LayoutHelper.createLinear(-1, 1, 0, 56, 0, 0, 0))

        self.footer = LinearLayout(ctx)
        self.footer.setOrientation(LinearLayout.HORIZONTAL)
        self.footer.setGravity(Gravity.CENTER_VERTICAL)
        self.footer.setBackgroundColor(grayBg)
        self.footer.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(12), AndroidUtilities.dp(16), AndroidUtilities.dp(28))
        self.footer.setVisibility(View.GONE)
        root.addView(self.footer, LayoutHelper.createFrame(-1, -2, Gravity.BOTTOM, 0, 0, 0, 0))

        retryBtn = TextView(ctx)
        retryBtn.setText(getString("dex_setup_retry", "Retry"))
        retryBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16)
        retryBtn.setTypeface(AndroidUtilities.bold())
        retryBtn.setTextColor(buttonTextColor)
        retryBtn.setGravity(Gravity.CENTER)
        retryBtn.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(25), blue))
        try:
            retryBtn.setForeground(Theme.AdaptiveRipple.rect(blue, float(AndroidUtilities.dp(25))))
        except Exception:
            pass
        sheetSelf = self
        retryBtn.setOnClickListener(OnClickListener(lambda v: sheetSelf.onRetryClick()))
        self.footer.addView(retryBtn, LayoutHelper.createLinear(-1, 50, Gravity.CENTER_VERTICAL, 0, 0, 0, 0))

        for idx in range(len(self.STEP_LABELS)):
            self.setStep(idx, "waiting")

        sheet.setCustomView(root)

    def barWidth(self):
        try:
            w = self.barRoot.getMeasuredWidth()
            if w and w > 0:
                self.barW = w
        except Exception as ex:
            d(f"[dex_sheet] bar width probe failed: {ex}")
            pass
        if not self.barW:
            try:
                from org.telegram.messenger import AndroidUtilities
                self.barW = AndroidUtilities.displaySize.x - AndroidUtilities.dp(32)
            except Exception:
                self.barW = 0
        return self.barW

    def setProgress(self, fraction):
        try:
            from android.view import Gravity
            from android.widget import FrameLayout
            fraction = max(0.0, min(1.0, float(fraction)))
            self.progress = fraction
            self.pctView.setText(f"{int(fraction * 100)}%")
            w = self.barWidth()
            if not w:
                return
            fw = int(w * fraction)
            fillParams = FrameLayout.LayoutParams(fw, -1)
            fillParams.gravity = Gravity.LEFT
            self.barFill.setLayoutParams(fillParams)
        except Exception as ex:
            d(f"[dex_sheet] set progress failed: {ex}")
            pass

    def _ensureCheck(self, index):
        if self.stepCheck[index] is not None:
            return self.stepCheck[index]
        try:
            if self.checkCls is None:
                from core.dexloader import loadAssetClass
                parentLoader = self.activity.getClass().getClassLoader()
                self.checkCls = loadAssetClass("animation.dex", "com.quanta.DownloadCheckView", parentLoader)
            viewId = _createCheckIn(self.checkCls, self.stepIconWrap[index], self.activity, self.stepBlue, self.stepBlue)
            self.stepCheck[index] = viewId
            return viewId
        except Exception as ex:
            return None

    def setStep(self, index, state, detail=None):
        try:
            from android.view import View
            if index < 0 or index >= len(self.STEP_LABELS):
                return
            self.stepStates[index] = state
            check = self._ensureCheck(index)
            if state == "done":
                if check is not None:
                    try:
                        _setCheckStateById(self.checkCls, check, 2)
                        _setCheckVisibleById(self.checkCls, check, True)
                    except Exception as ex:
                        e(f"[dex_sheet] setStep {index} check setState(2) failed: {ex}")
                self.stepDetail[index].setText("done" if detail is None else detail)
            elif state == "active":
                if check is not None:
                    try:
                        _setCheckStateById(self.checkCls, check, 1)
                        _setCheckVisibleById(self.checkCls, check, True)
                    except Exception as ex:
                        e(f"[dex_sheet] setStep {index} check setState(1) failed: {ex}")
                if detail is not None:
                    self.stepDetail[index].setText(detail)
            else:
                if check is not None:
                    try:
                        _setCheckStateById(self.checkCls, check, 0)
                        _setCheckVisibleById(self.checkCls, check, True)
                    except Exception:
                        pass
                self.stepDetail[index].setText("waiting" if detail is None else detail)
        except Exception as ex:
            d(f"[dex_sheet] set step failed: {ex}")
            pass

    def finishAll(self):
        try:
            for idx in range(len(self.STEP_LABELS)):
                self.setStep(idx, "done")
            self.setProgress(1.0)
        except Exception as ex:
            d(f"[dex_sheet] finish all failed: {ex}")
            pass

        def finish():
            global activeSheet
            self.dismiss()
            activeSheet = None

        try:
            elapsedMs = int((time.time() - self.shownAt) * 1000) if self.shownAt else 0
            delayMs = max(600, 3000 - elapsedMs)
        except Exception:
            delayMs = 600
        run_on_ui_thread(finish, delayMs)

    def show(self):
        try:
            self.shownAt = time.time()
        except Exception:
            pass
        self.sheet.show()

    def dismiss(self):
        if self.dismissed:
            return
        self.dismissed = True
        try:
            if self.checkCls is not None:
                self.checkCls.getMethod("releaseAll").invoke(None)
        except Exception:
            pass
        try:
            self.sheet.dismiss()
        except Exception as ex:
            d(f"[dex_sheet] dismiss sheet failed: {ex}")
            pass

    def startDownload(self):
        threading.Thread(target=self.download, daemon=True).start()

    def download(self):
        from core.dexstore import ensureDownloaded

        def cb(doneBytes, total, name, doneFiles, count):
            if const.closed:
                return
            run_on_ui_thread(lambda d=doneBytes, t=total, n=name, df=doneFiles, c=count: self.updateUi(d, t, n, df, c))

        try:
            ok = ensureDownloaded(cb)
        except Exception as ex:
            e(f"[dexsheet] download error: {ex}")
            ok = False
        if const.closed:
            return
        if ok:
            run_on_ui_thread(self.onDone)
        else:
            run_on_ui_thread(self.onFailed)

    def updateUi(self, doneBytes, total, name, doneFiles, count):
        if self.dismissed:
            return
        import time
        now = time.time() * 1000
        phaseDone = doneFiles > 0 or (total and doneBytes >= total)
        if not phaseDone and now - self.lastUiMs < 100:
            return
        self.lastUiMs = now
        if name:
            self.lastName = name
        if doneFiles == 0:
            fraction = (doneBytes / total) if total else 0.0
            if fraction >= 1.0:
                self.setStep(0, "done")
                self.setStep(1, "active", "verifying")
                self.setProgress(0.30)
            else:
                self.setStep(0, "active", "downloading")
                self.setProgress(0.30 * min(fraction, 1.0))
        else:
            self.setStep(1, "done")
            self.setStep(2, "active", name if name else "unpacking")
            self.setProgress(0.35 + 0.15 * (doneFiles / count if count else 0.0))

    def onDone(self):
        if self.dismissed:
            return
        try:
            self.setStep(2, "done")
            self.setProgress(0.5)
        except Exception as ex:
            d(f"[dex_sheet] done step failed: {ex}")
            pass
        if _dexClassesLoaded():
            self.finishAll()

    def onFailed(self):
        if self.dismissed:
            return
        self.downloading = False
        try:
            from android.view import View
            self.setStep(0, "active", "failed")
            self.footer.setVisibility(View.VISIBLE)
        except Exception as ex:
            e(f"[dexsheet] show download failed state failed: {ex}")
            pass

    def onRetryClick(self):
        if self.downloading:
            return
        self.downloading = True
        try:
            from android.view import View
            self.footer.setVisibility(View.GONE)
            self.setStep(0, "active", "downloading")
            self.setProgress(0.0)
        except Exception as ex:
            d(f"[dex_sheet] retry state failed: {ex}")
            pass
        self.startDownload()
