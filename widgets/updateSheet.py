import time

from android_utils import run_on_ui_thread
from client_utils import get_last_fragment
import core.const as const
from core.qlog import d, e
from core.utils import getString
from elyx import OnClickListener, Runnable
from widgets.dexSheet import loadQuantaIcon
import store as settings

STATE_CHECKING = 0
STATE_LATEST = 1
STATE_AVAILABLE = 2
STATE_FAILED = 3

BRANCH_KEYS = ("branch_off", "branch_main", "branch_beta")
BRANCH_DEFAULTS = ("Off", "Main", "Beta")
BRANCH_INFOS = (
    ("branch_off_info", "Automatic update checks are off."),
    ("branch_main_info", "Stable releases from the main branch."),
    ("update_branch_info", "Beta may contain experimental features and bugs."),
)
BRANCH_VALUES = (3, 0, 1)


def branchKeys():
    from core import flags
    keys = list(BRANCH_KEYS)
    if flags.isDev():
        keys.append("branch_dev")
    return keys


def branchValues():
    from core import flags
    values = list(BRANCH_VALUES)
    if flags.isDev():
        values.append(2)
    return values


def branchDefaults():
    from core import flags
    defaults = list(BRANCH_DEFAULTS)
    if flags.isDev():
        defaults.append("Dev")
    return defaults


def branchInfos():
    from core import flags
    infos = list(BRANCH_INFOS)
    if flags.isDev():
        infos.append(("branch_dev_info", "Development builds from the dev branch."))
    return infos

activeSheet = None


def _alpha(color, alpha):
    return (int(color) & 0xFFFFFF) | ((int(alpha) & 0xFF) << 24)


def _fmtSize(size):
    try:
        size = float(size)
    except Exception:
        return ""
    if size < 1024:
        return f"{int(size)} B"
    if size < 1024 * 1024:
        return f"{size / 1024:.1f} KB"
    return f"{size / (1024 * 1024):.1f} MB"


def _checkedText():
    try:
        last = int(settings.get("update_last_checked", 0) or 0)
    except Exception:
        last = 0
    if last <= 0:
        return None
    now = int(time.time())
    if abs(now - last) < 60:
        return getString("checked_just_now", "Checked just now")
    try:
        text = time.strftime("%I:%M %p", time.localtime(last)).lstrip("0")
    except Exception:
        return None
    return getString("checked_at", "Checked at %s") % text


def showUpdateSheet(plugin, runCheck=True):
    global activeSheet
    if activeSheet is not None and not activeSheet.dismissed:
        return True
    try:
        fragment = get_last_fragment()
        if fragment is None:
            return False
        activity = fragment.getParentActivity()
        if activity is None:
            return False
        sheet = UpdateSheet(fragment, activity, plugin)
        activeSheet = sheet
        sheet.show()
        if runCheck:
            sheet.check()
        return True
    except Exception as ex:
        e(f"[update_sheet] show failed: {ex}")
        return False


def onCheckResult(plugin, newer, failed=False, showOnLoad=False):
    sheet = activeSheet
    if sheet is not None and not sheet.dismissed:
        if failed:
            sheet.setFailed()
        elif newer:
            sheet.applyAvailable()
        else:
            sheet.applyLatest()
        return
    if failed:
        if not showOnLoad:
            from ui.bulletin import BulletinHelper
            BulletinHelper.show_error(getString("update_failed", "Update failed"))
        return
    if newer:
        try:
            from quanta.updater import pendingUpdate
            if pendingUpdate(plugin) is None:
                return
        except Exception:
            return
        if showOnLoad:
            showStartupUpdateSheet(plugin)
            return
        if showUpdateSheet(plugin, runCheck=False):
            sh = activeSheet
            if sh is not None:
                sh.applyAvailable()
    elif not showOnLoad:
        from ui.bulletin import BulletinHelper
        BulletinHelper.show_info(getString("already_uptodate", "Already up to date"))


def showStartupUpdateSheet(plugin):
    try:
        fragment = get_last_fragment()
        if fragment is None:
            return False
        activity = fragment.getParentActivity()
        if activity is None:
            return False
        sheet = StartupUpdateSheet(fragment, activity, plugin)
        sheet.show()
        return True
    except Exception as ex:
        e(f"[update_sheet] startup show failed: {ex}")
        return False


def buildChangelogSpannable(plugin, fm):
    raw = getattr(plugin, "changelog", "") or ""
    if not raw.strip():
        return None, None
    entities = getattr(plugin, "changelogEntities", None)
    try:
        from org.telegram.messenger import Emoji, MessageObject
        from com.exteragram.messenger.utils.text import LocaleUtils
        from android.text import SpannableString
        if entities:
            LocaleUtils.parseCustomEmojis(raw, entities)
        text = Emoji.replaceEmoji(SpannableString(raw), fm, False)
        if entities:
            MessageObject.addEntitiesToText(text, entities, False, False, False, False)
            text = MessageObject.replaceAnimatedEmoji(text, entities, fm)
        try:
            from org.telegram.ui.Components import AnimatedEmojiSpan
            spans = text.getSpans(0, text.length(), AnimatedEmojiSpan)
            d(f"[update_sheet] changelog animated spans: {len(spans)}")
        except Exception as ex:
            d(f"[update_sheet] changelog span count failed: {ex}")
            pass
        return text, entities
    except Exception as ex:
        d(f"[update_sheet] changelog spans failed: {ex}")
        try:
            from android.text import SpannableString
            return SpannableString(raw), entities
        except Exception:
            return raw, entities


class StartupUpdateSheet:
    def __init__(self, fragment, activity, plugin):
        from org.telegram.messenger import AndroidUtilities
        from org.telegram.ui.ActionBar import BottomSheet, Theme
        from org.telegram.ui.Components import LayoutHelper, BackupImageView
        from android.widget import LinearLayout, TextView, FrameLayout
        from android.view import Gravity, View
        from android.util import TypedValue
        from android.text import TextUtils
        from androidx.core.widget import NestedScrollView
        from android.graphics.drawable import GradientDrawable

        self.fragment = fragment
        self.activity = activity
        self.plugin = plugin
        self.dismissed = False
        self.installing = False
        ctx = activity

        blackText = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText)
        grayText = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText)
        self.blue = Theme.getColor(Theme.key_featuredStickers_addButton)
        self.buttonTextColor = Theme.getColor(Theme.key_featuredStickers_buttonText)
        cardBg = Theme.getColor(Theme.key_windowBackgroundWhite)
        grayBg = Theme.getColor(Theme.key_windowBackgroundGray)

        sheet = BottomSheet(ctx, False, fragment.getResourceProvider())
        sheet.setApplyBottomPadding(False)
        sheet.setApplyTopPadding(False)
        sheet.fixNavigationBar(grayBg)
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
        content.setPadding(0, 0, 0, AndroidUtilities.dp(96))

        handle = View(ctx)
        handleBg = GradientDrawable()
        handleBg.setCornerRadius(AndroidUtilities.dp(2))
        handleBg.setColor(Theme.getColor(Theme.key_dialogTextGray3))
        handle.setBackground(handleBg)
        content.addView(handle, LayoutHelper.createLinear(36, 4, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 10, 0, 16))

        pack = getattr(plugin, "stickerPack", None)
        index = getattr(plugin, "stickerIndex", 0) or 0
        if pack:
            stickerView = BackupImageView(ctx)
            stickerView.setRoundRadius(AndroidUtilities.dp(0))
            content.addView(stickerView, LayoutHelper.createLinear(160, 160, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 0, 0, 0))
            try:
                from widgets.bottomSheet import BottomSheet as InfoSheet
                InfoSheet(ctx, activity, fragment).loadStickerAvatar(stickerView, pack, index)
            except Exception as ex:
                d(f"[update_sheet] startup sticker failed: {ex}")
                pass

        version = getattr(plugin, "latestVersion", "") or ""
        title = TextView(ctx)
        title.setText(getString("update_available", "Update Available"))
        title.setTypeface(AndroidUtilities.bold())
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20)
        title.setTextColor(blackText)
        title.setGravity(Gravity.CENTER)
        title.setSingleLine(True)
        content.addView(title, LayoutHelper.createLinear(-1, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 16, 12, 16, 0))

        if version:
            subtitle = TextView(ctx)
            subtitle.setText(f"Quanta! {version}")
            subtitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14)
            subtitle.setTextColor(grayText)
            subtitle.setGravity(Gravity.CENTER)
            subtitle.setSingleLine(True)
            content.addView(subtitle, LayoutHelper.createLinear(-1, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 16, 2, 16, 0))

        from org.telegram.ui.Components.spoilers import SpoilersTextView
        descView = SpoilersTextView(ctx)
        descView.setGravity(Gravity.LEFT | Gravity.TOP)
        descView.setTextColor(blackText)
        descView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15)
        notes, entities = self.changelogSpannable(descView.getPaint().getFontMetricsInt())
        if notes is not None:
            card = LinearLayout(ctx)
            card.setOrientation(LinearLayout.VERTICAL)
            cardBgDrawable = GradientDrawable()
            cardBgDrawable.setCornerRadius(AndroidUtilities.dp(16))
            cardBgDrawable.setColor(cardBg)
            card.setBackground(cardBgDrawable)
            card.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(14), AndroidUtilities.dp(16), AndroidUtilities.dp(14))
            content.addView(card, LayoutHelper.createLinear(-1, -2, 0, 16, 20, 16, 0))
            try:
                descView.setText(notes, TextView.BufferType.SPANNABLE)
            except Exception:
                descView.setText(str(notes))
            try:
                descView.setMovementMethod(AndroidUtilities.LinkMovementMethodMy())
            except Exception as ex:
                d(f"[update_sheet] startup link movement failed: {ex}")
                pass
            descView.setLinkTextColor(Theme.getColor(Theme.key_dialogTextLink))
            card.addView(descView, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 0))

        self.footer = LinearLayout(ctx)
        self.footer.setOrientation(LinearLayout.HORIZONTAL)
        self.footer.setGravity(Gravity.CENTER_VERTICAL)
        self.footer.setBackgroundColor(grayBg)
        self.footer.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(12), AndroidUtilities.dp(16), AndroidUtilities.dp(28))
        root.addView(self.footer, LayoutHelper.createFrame(-1, -2, Gravity.BOTTOM, 0, 0, 0, 0))

        self.actionBtn = TextView(ctx)
        self.actionBtn.setText(getString("update_now", "Update Now"))
        self.actionBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16)
        self.actionBtn.setTypeface(AndroidUtilities.bold())
        self.actionBtn.setGravity(Gravity.CENTER)
        self.actionBtn.setSingleLine(True)
        self.actionBtn.setEllipsize(TextUtils.TruncateAt.END)
        self.actionBtn.setPadding(AndroidUtilities.dp(12), 0, AndroidUtilities.dp(12), 0)
        self.actionBtn.setTextColor(self.buttonTextColor)
        self.actionBtn.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(25), self.blue))
        try:
            self.actionBtn.setForeground(Theme.AdaptiveRipple.rect(self.blue, float(AndroidUtilities.dp(25))))
        except Exception:
            pass
        sheetSelf = self
        self.actionBtn.setOnClickListener(OnClickListener(lambda v: sheetSelf.onUpdateNow()))
        self.footer.addView(self.actionBtn, LayoutHelper.createLinear(-1, 50, Gravity.CENTER_VERTICAL, 0, 0, 0, 0))

        sheet.setCustomView(root)
        sheet.setOnDismissListener(Runnable(lambda: self._onDismissed()))

    def changelogSpannable(self, fm):
        return buildChangelogSpannable(self.plugin, fm)

    def onUpdateNow(self):
        if self.dismissed or self.installing:
            return
        self.installing = True
        try:
            from quanta.updater import downloadAndInstall
            downloadAndInstall(self.plugin)
        except Exception as ex:
            e(f"[update_sheet] startup download failed: {ex}")
            self.installing = False
            return
        self.dismiss()

    def show(self):
        self.sheet.show()

    def dismiss(self):
        if self.dismissed:
            return
        self.dismissed = True
        try:
            self.sheet.dismiss()
        except Exception as ex:
            d(f"[update_sheet] startup dismiss failed: {ex}")
            pass

    def _onDismissed(self):
        try:
            if not self.installing:
                build = getattr(self.plugin, "updateBuild", 0) or 0
                if build:
                    try:
                        settings.set("update_dismissed_build", int(build))
                    except Exception:
                        pass
        except Exception:
            pass
        self.dismissed = True


class UpdateSheet:
    def __init__(self, fragment, activity, plugin):
        from org.telegram.messenger import AndroidUtilities
        from org.telegram.ui.ActionBar import BottomSheet, Theme
        from org.telegram.ui.Components import LayoutHelper, BackupImageView, RadialProgressView
        from org.telegram.messenger import R as R_tg
        from android.widget import LinearLayout, TextView, FrameLayout, ImageView
        from android.view import Gravity, View
        from android.util import TypedValue
        from android.text import TextUtils
        from androidx.core.widget import NestedScrollView
        from android.graphics.drawable import GradientDrawable
        from android.graphics import PorterDuff, PorterDuffColorFilter

        self.fragment = fragment
        self.activity = activity
        self.plugin = plugin
        self.dismissed = False
        self.downloading = False
        self.installed = False
        self.state = STATE_CHECKING
        self.barW = 0
        ctx = activity

        blackText = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText)
        grayText = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText)
        self.blue = Theme.getColor(Theme.key_featuredStickers_addButton)
        self.buttonTextColor = Theme.getColor(Theme.key_featuredStickers_buttonText)
        self.accent = self.blue
        cardBg = Theme.getColor(Theme.key_windowBackgroundWhite)
        grayBg = Theme.getColor(Theme.key_windowBackgroundGray)
        self.red = Theme.getColor(Theme.key_text_RedRegular)
        self.R_tg = R_tg

        sheet = BottomSheet(ctx, False, fragment.getResourceProvider())
        sheet.setApplyBottomPadding(False)
        sheet.setApplyTopPadding(False)
        sheet.fixNavigationBar(grayBg)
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
        content.setPadding(0, 0, 0, AndroidUtilities.dp(96))

        handle = View(ctx)
        handleBg = GradientDrawable()
        handleBg.setCornerRadius(AndroidUtilities.dp(2))
        handleBg.setColor(Theme.getColor(Theme.key_dialogTextGray3))
        handle.setBackground(handleBg)
        content.addView(handle, LayoutHelper.createLinear(36, 4, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 10, 0, 16))

        iconView = BackupImageView(ctx)
        iconView.setRoundRadius(AndroidUtilities.dp(16))
        content.addView(iconView, LayoutHelper.createLinear(64, 64, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 0, 0, 0))
        loadQuantaIcon(iconView)

        title = TextView(ctx)
        title.setText("Quanta!")
        title.setTypeface(AndroidUtilities.bold())
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20)
        title.setTextColor(blackText)
        title.setGravity(Gravity.CENTER)
        title.setSingleLine(True)
        content.addView(title, LayoutHelper.createLinear(-1, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 16, 12, 16, 0))

        version = TextView(ctx)
        version.setText(f"v{const.__version__} (build {const.__build__})")
        version.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14)
        version.setTextColor(grayText)
        version.setGravity(Gravity.CENTER)
        version.setSingleLine(True)
        content.addView(version, LayoutHelper.createLinear(-1, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 16, 2, 16, 0))

        statusCard = LinearLayout(ctx)
        statusCard.setOrientation(LinearLayout.VERTICAL)
        statusCardBg = GradientDrawable()
        statusCardBg.setCornerRadius(AndroidUtilities.dp(16))
        statusCardBg.setColor(cardBg)
        statusCard.setBackground(statusCardBg)
        statusCard.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(14), AndroidUtilities.dp(16), AndroidUtilities.dp(14))
        content.addView(statusCard, LayoutHelper.createLinear(-1, -2, 0, 16, 20, 16, 0))

        row = LinearLayout(ctx)
        row.setOrientation(LinearLayout.HORIZONTAL)
        row.setGravity(Gravity.CENTER_VERTICAL)
        statusCard.addView(row, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 0, 0))

        iconWrap = FrameLayout(ctx)
        row.addView(iconWrap, LayoutHelper.createLinear(44, 44, Gravity.CENTER_VERTICAL, 0, 0, 14, 0))
        self.iconWrap = iconWrap

        self.statusImage = ImageView(ctx)
        self.statusImage.setScaleType(ImageView.ScaleType.CENTER)
        iconWrap.addView(self.statusImage, LayoutHelper.createFrame(44, 44, Gravity.CENTER))

        self.statusProgress = None
        try:
            progress = RadialProgressView(ctx, fragment.getResourceProvider())
            progress.setSize(AndroidUtilities.dp(22))
            progress.setProgressColor(self.blue)
            iconWrap.addView(progress, LayoutHelper.createFrame(44, 44, Gravity.CENTER))
            self.statusProgress = progress
        except Exception as ex:
            d(f"[update_sheet] radial progress failed: {ex}")
            pass

        texts = LinearLayout(ctx)
        texts.setOrientation(LinearLayout.VERTICAL)
        row.addView(texts, LayoutHelper.createLinear(0, -2, 1.0, Gravity.CENTER_VERTICAL))

        self.statusTitle = TextView(ctx)
        self.statusTitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16)
        self.statusTitle.setTypeface(AndroidUtilities.bold())
        self.statusTitle.setTextColor(blackText)
        texts.addView(self.statusTitle, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 0, 0))

        self.statusSubtitle = TextView(ctx)
        self.statusSubtitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14)
        self.statusSubtitle.setTextColor(grayText)
        texts.addView(self.statusSubtitle, LayoutHelper.createLinear(-1, -2, 0, 0, 2, 0, 0))

        self.notesScroll = NestedScrollView(ctx)
        self.notesScroll.setVerticalScrollBarEnabled(False)
        self.notesScroll.setVisibility(View.GONE)
        statusCard.addView(self.notesScroll, LayoutHelper.createLinear(-1, -2, 0, 12, 0, 0))

        self.notesView = TextView(ctx)
        self.notesView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14)
        self.notesView.setLineSpacing(AndroidUtilities.dp(2), 1.0)
        self.notesView.setTextColor(blackText)
        self.notesScroll.addView(self.notesView, LayoutHelper.createFrame(-1, -2, Gravity.TOP, 0, 0, 0, 0))

        self.barRoot = FrameLayout(ctx)
        barBg = GradientDrawable()
        barBg.setCornerRadius(AndroidUtilities.dp(3))
        barBg.setColor(cardBg)
        self.barRoot.setBackground(barBg)
        self.barRoot.setVisibility(View.GONE)
        content.addView(self.barRoot, LayoutHelper.createLinear(-1, 6, 0, 16, 12, 16, 0))

        self.barFill = View(ctx)
        fillBg = GradientDrawable()
        fillBg.setCornerRadius(AndroidUtilities.dp(3))
        fillBg.setColor(self.blue)
        self.barFill.setBackground(fillBg)
        self.barRoot.addView(self.barFill, LayoutHelper.createFrame(0, -1, Gravity.LEFT))

        self.footer = LinearLayout(ctx)
        self.footer.setOrientation(LinearLayout.HORIZONTAL)
        self.footer.setGravity(Gravity.CENTER_VERTICAL)
        self.footer.setBackgroundColor(grayBg)
        self.footer.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(12), AndroidUtilities.dp(16), AndroidUtilities.dp(28))
        root.addView(self.footer, LayoutHelper.createFrame(-1, -2, Gravity.BOTTOM, 0, 0, 0, 0))

        self.actionBtn = TextView(ctx)
        self.actionBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16)
        self.actionBtn.setTypeface(AndroidUtilities.bold())
        self.actionBtn.setGravity(Gravity.CENTER)
        self.actionBtn.setSingleLine(True)
        self.actionBtn.setEllipsize(TextUtils.TruncateAt.END)
        self.actionBtn.setPadding(AndroidUtilities.dp(12), 0, AndroidUtilities.dp(12), 0)
        try:
            self.actionBtn.setForeground(Theme.AdaptiveRipple.rect(self.blue, float(AndroidUtilities.dp(25))))
        except Exception:
            pass
        sheetSelf = self
        self.actionBtn.setOnClickListener(OnClickListener(lambda v: sheetSelf.onAction()))
        self.footer.addView(self.actionBtn, LayoutHelper.createLinear(-1, 50, Gravity.CENTER_VERTICAL, 0, 0, 0, 0))

        channelLabel = TextView(ctx)
        channelLabel.setText(getString("update_branch", "Update Branch"))
        channelLabel.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12)
        channelLabel.setTypeface(AndroidUtilities.bold())
        channelLabel.setTextColor(grayText)
        content.addView(channelLabel, LayoutHelper.createLinear(-1, -2, 0, 20, 24, 20, 0))

        segments = LinearLayout(ctx)
        segments.setOrientation(LinearLayout.HORIZONTAL)
        segments.setPadding(AndroidUtilities.dp(3), AndroidUtilities.dp(3), AndroidUtilities.dp(3), AndroidUtilities.dp(3))
        segBg = GradientDrawable()
        segBg.setCornerRadius(AndroidUtilities.dp(22))
        segBg.setStroke(AndroidUtilities.dp(1), _alpha(Theme.getColor(Theme.key_dialogTextGray2), 0x55))
        segments.setBackground(segBg)
        self.channelSegments = []
        keys = branchKeys()
        defaults = branchDefaults()
        for idx in range(len(keys)):
            segment = TextView(ctx)
            segment.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14)
            segment.setGravity(Gravity.CENTER)
            segment.setSingleLine(True)
            segment.setEllipsize(TextUtils.TruncateAt.END)
            segment.setText(getString(keys[idx], defaults[idx]))
            segSelf = self
            segIdx = idx
            segment.setOnClickListener(OnClickListener(lambda v, i=segIdx: segSelf.selectBranch(i)))
            self.channelSegments.append(segment)
            segments.addView(segment, LayoutHelper.createLinear(0, -1, 1.0))
        content.addView(segments, LayoutHelper.createLinear(-1, 44, 0, 16, 10, 16, 0))

        self.channelInfo = TextView(ctx)
        self.channelInfo.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13)
        self.channelInfo.setTextColor(grayText)
        content.addView(self.channelInfo, LayoutHelper.createLinear(-1, -2, 0, 20, 8, 20, 0))

        sheet.setCustomView(root)
        sheet.setOnDismissListener(Runnable(lambda: self._onDismissed()))
        self.updateSegments()
        self.setChecking()

    def _setStatusIcon(self, drawableName, iconColor, bgColor):
        try:
            from org.telegram.messenger import AndroidUtilities
            from org.telegram.ui.ActionBar import Theme
            from android.graphics import PorterDuff, PorterDuffColorFilter
            resId = int(getattr(self.R_tg.drawable, drawableName))
            drawable = self.activity.getResources().getDrawable(resId)
            self.statusImage.setImageDrawable(drawable)
            self.statusImage.setColorFilter(PorterDuffColorFilter(iconColor, PorterDuff.Mode.SRC_IN))
            try:
                self.iconWrap.setBackground(Theme.createCircleDrawable(AndroidUtilities.dp(44), bgColor))
            except Exception:
                from android.graphics.drawable import GradientDrawable
                circle = GradientDrawable()
                circle.setShape(GradientDrawable.OVAL)
                circle.setColor(bgColor)
                self.iconWrap.setBackground(circle)
        except Exception as ex:
            d(f"[update_sheet] status icon failed: {ex}")
            pass

    def setChecking(self):
        from android.view import View
        self.state = STATE_CHECKING
        if self.statusProgress is not None:
            self.statusProgress.setVisibility(View.VISIBLE)
        self.statusImage.setVisibility(View.GONE)
        self.statusTitle.setText(getString("checking_updates", "Checking for updates…"))
        sub = _checkedText()
        self.statusSubtitle.setText(sub if sub else "")
        self.statusSubtitle.setVisibility(View.VISIBLE if sub else View.GONE)
        self.notesScroll.setVisibility(View.GONE)
        self.barRoot.setVisibility(View.GONE)
        self.updateAction()

    def applyLatest(self):
        from android.view import View
        if self.dismissed or self.downloading:
            return
        self.state = STATE_LATEST
        if self.statusProgress is not None:
            self.statusProgress.setVisibility(View.GONE)
        self.statusImage.setVisibility(View.VISIBLE)
        self._setStatusIcon("checkbig", self.accent, _alpha(self.accent, 0x26))
        self.statusTitle.setText(getString("latest_version", "You have the latest version"))
        sub = _checkedText()
        self.statusSubtitle.setText(sub if sub else "")
        self.statusSubtitle.setVisibility(View.VISIBLE if sub else View.GONE)
        self.notesScroll.setVisibility(View.GONE)
        self.updateAction()

    def applyAvailable(self):
        from android.view import View
        from org.telegram.messenger import AndroidUtilities
        from org.telegram.ui.Components import LayoutHelper
        if self.dismissed or self.downloading:
            return
        self.state = STATE_AVAILABLE
        if self.statusProgress is not None:
            self.statusProgress.setVisibility(View.GONE)
        self.statusImage.setVisibility(View.VISIBLE)
        self._setStatusIcon("msg_download", self.buttonTextColor, self.accent)
        version = getattr(self.plugin, "latestVersion", "") or ""
        build = getattr(self.plugin, "updateBuild", 0) or 0
        self.statusTitle.setText(getString("update_available_version", "Version %s is available") % version)
        self.statusSubtitle.setText(f"v{version} (build {build})")
        self.statusSubtitle.setVisibility(View.VISIBLE)
        notes, entities = buildChangelogSpannable(self.plugin, self.notesView.getPaint().getFontMetricsInt())
        if notes is not None:
            try:
                from android.widget import TextView
                self.notesView.setText(notes, TextView.BufferType.SPANNABLE)
            except Exception:
                self.notesView.setText(str(notes))
            try:
                self.notesView.setMovementMethod(AndroidUtilities.LinkMovementMethodMy())
            except Exception:
                pass
            if len(notes) > 500:
                try:
                    dpH = int(AndroidUtilities.displaySize.y / AndroidUtilities.density * 0.32)
                    self.notesScroll.setLayoutParams(LayoutHelper.createLinear(-1, dpH, 0, 12, 0, 0))
                except Exception:
                    pass
            self.notesScroll.setVisibility(View.VISIBLE)
            try:
                self.notesScroll.scrollTo(0, 0)
            except Exception:
                pass
        else:
            self.notesScroll.setVisibility(View.GONE)
        self.updateAction()

    def setFailed(self):
        from android.view import View
        if self.dismissed or self.downloading:
            return
        self.state = STATE_FAILED
        if self.statusProgress is not None:
            self.statusProgress.setVisibility(View.GONE)
        self.statusImage.setVisibility(View.VISIBLE)
        self._setStatusIcon("msg_warning", self.red, _alpha(self.red, 0x26))
        self.statusTitle.setText(getString("update_check_failed", "Couldn't check for updates"))
        self.statusSubtitle.setText(getString("update_failed_info", "Check your connection and try again"))
        self.statusSubtitle.setVisibility(View.VISIBLE)
        self.notesScroll.setVisibility(View.GONE)
        self.updateAction()

    def updateAction(self):
        from android.view import View
        from org.telegram.messenger import AndroidUtilities
        from org.telegram.ui.ActionBar import Theme
        self.actionBtn.setVisibility(View.VISIBLE)
        if self.downloading:
            self.actionBtn.setEnabled(False)
            self.actionBtn.setAlpha(0.5)
            self.actionBtn.setText(getString("downloading_update", "Downloading update..."))
            self.actionBtn.setTextColor(self.buttonTextColor)
            self.actionBtn.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(25), self.blue))
            return
        filled = self.state == STATE_AVAILABLE
        self.actionBtn.setEnabled(self.state != STATE_CHECKING)
        self.actionBtn.setAlpha(0.5 if self.state == STATE_CHECKING else 1.0)
        if self.state == STATE_AVAILABLE:
            self.actionBtn.setText(getString("update_now", "Update Now"))
        elif self.state == STATE_FAILED:
            self.actionBtn.setText(getString("try_again", "Try again"))
        else:
            self.actionBtn.setText(getString("check_again", "Check again"))
        if filled:
            self.actionBtn.setTextColor(self.buttonTextColor)
            self.actionBtn.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(25), self.blue))
        else:
            self.actionBtn.setTextColor(self.accent)
            self.actionBtn.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(25), _alpha(self.accent, 0x1F)))

    def check(self):
        if self.dismissed or self.downloading:
            return
        try:
            if getattr(self.plugin, "checkingUpdate", False):
                return
        except Exception:
            pass
        self.setChecking()
        try:
            from quanta.updater import checkUpdates
            checkUpdates(self.plugin)
        except Exception as ex:
            e(f"[update_sheet] check failed: {ex}")
            self.setFailed()

    def selectBranch(self, index):
        try:
            value = branchValues()[index]
        except Exception:
            return
        try:
            current = int(settings.get("update_branch", 0) or 0)
        except Exception:
            current = 0
        if value == current:
            return
        try:
            settings.set("update_branch", value)
        except Exception as ex:
            e(f"[update_sheet] branch save failed: {ex}")
            return
        self.updateSegments()
        if value != 3 and not self.downloading:
            self.check()

    def updateSegments(self):
        from org.telegram.ui.ActionBar import Theme
        from org.telegram.messenger import AndroidUtilities
        from android.graphics.drawable import GradientDrawable
        try:
            stored = int(settings.get("update_branch", 0) or 0)
        except Exception:
            stored = 0
        try:
            selected = branchValues().index(stored)
        except Exception:
            selected = 1
        for idx, segment in enumerate(self.channelSegments):
            on = idx == selected
            segment.setTypeface(AndroidUtilities.bold() if on else None)
            segment.setTextColor(self.accent if on else Theme.getColor(Theme.key_windowBackgroundWhiteBlackText))
            if on:
                bg = GradientDrawable()
                bg.setCornerRadius(AndroidUtilities.dp(19))
                bg.setColor(_alpha(self.accent, 0x26))
                segment.setBackground(bg)
            else:
                segment.setBackground(None)
        try:
            key, default = branchInfos()[selected]
        except Exception:
            key, default = branchInfos()[1]
        self.channelInfo.setText(getString(key, default))

    def onAction(self):
        if self.dismissed:
            return
        if self.state == STATE_AVAILABLE:
            if not self.downloading:
                self.startDownload()
        elif self.state in (STATE_LATEST, STATE_FAILED):
            self.check()

    def startDownload(self):
        from android.view import View
        self.downloading = True
        self.barRoot.setVisibility(View.VISIBLE)
        self.setDownloadProgress(0, 0)
        self.updateAction()
        try:
            from quanta.updater import downloadAndInstall
            sheetSelf = self

            def _onProgress(done, total):
                run_on_ui_thread(lambda: sheetSelf.setDownloadProgress(done, total))

            def _onFinished(success):
                from android.os import Looper
                if Looper.myLooper() == Looper.getMainLooper():
                    sheetSelf.onDownloadFinished(success)
                else:
                    run_on_ui_thread(lambda: sheetSelf.onDownloadFinished(success))

            downloadAndInstall(self.plugin, onProgress=_onProgress, onFinished=_onFinished)
        except Exception as ex:
            e(f"[update_sheet] download start failed: {ex}")
            self.downloading = False
            self.barRoot.setVisibility(View.GONE)
            self.applyAvailable()

    def barWidth(self):
        try:
            w = self.barRoot.getMeasuredWidth()
            if w and w > 0:
                self.barW = w
        except Exception:
            pass
        if not self.barW:
            try:
                from org.telegram.messenger import AndroidUtilities
                self.barW = AndroidUtilities.displaySize.x - AndroidUtilities.dp(32)
            except Exception:
                self.barW = 0
        return self.barW

    def setDownloadProgress(self, done, total):
        try:
            from android.view import Gravity
            from android.widget import FrameLayout
            if total and total > 0:
                fraction = max(0.0, min(1.0, float(done) / float(total)))
                w = self.barWidth()
                if w:
                    fw = int(w * fraction)
                    params = FrameLayout.LayoutParams(fw, -1)
                    params.gravity = Gravity.LEFT
                    self.barFill.setLayoutParams(params)
                self.statusSubtitle.setText(f"{_fmtSize(done)} of {_fmtSize(total)}")
        except Exception as ex:
            d(f"[update_sheet] download progress failed: {ex}")
            pass

    def onDownloadFinished(self, success):
        from android.view import View
        self.downloading = False
        self.barRoot.setVisibility(View.GONE)
        if self.dismissed:
            return
        if success:
            self.installed = True
            self.dismiss()
        else:
            self.applyAvailable()

    def show(self):
        self.sheet.show()

    def dismiss(self):
        if self.dismissed:
            return
        self.dismissed = True
        try:
            self.sheet.dismiss()
        except Exception as ex:
            d(f"[update_sheet] dismiss failed: {ex}")
            pass

    def _onDismissed(self):
        global activeSheet
        try:
            if not self.installed and self.state == STATE_AVAILABLE:
                build = getattr(self.plugin, "updateBuild", 0) or 0
                if build:
                    try:
                        settings.set("update_dismissed_build", int(build))
                    except Exception:
                        pass
        except Exception:
            pass
        self.dismissed = True
        if activeSheet is self:
            activeSheet = None
