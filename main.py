import functools
import json
from typing import Any, List
from core.lru import SyncLRU

from base_plugin import BasePlugin
import store as settings
from ui.settings import Header, Custom

import core.qlog as qlog
import core.const as const
from core.const import __version__
from core.resources import Cleanup
from core.migration import migrateLegacy
from core.utils import getString

from tweaks.settingsUi import SettingsPages
from tweaks.hookSetup import HookSetup
from quanta.pluginEngine import PluginEngine
from quanta.settings import AppSettings
import quanta.messageMenu as messageMenuMod


class QuantaPlugin(BasePlugin, SettingsPages, PluginEngine, AppSettings, HookSetup):

    def __init__(self):
        super().__init__()
        self.resources = Cleanup()
        self.classCache = SyncLRU(256)
        self.fieldCache = SyncLRU(512)
        self.methodCache = SyncLRU(512)
        self.unhookDeeplink = None
        self.unhookSetCommand = None
        self.unhookLayout = None
        self.hookChatActivityCleanupRef = None
        self.hookRecentChatsPopupLongclickRef = None
        self.hookRecentChatsMenuInjectRef = None
        self.hookRecentChatsFragmentActivityResumeRefs = None
        self.gotoMessageMenuId = 2047
        self.chatActionBarHookedActivities = set()
        self.customSavedRedirectId = 0
        self.hookChatActionBarClickRef = None
        self.lastSoundPlay = 0
        self.iosSoundId = 0
        self.customPrivacyItemId = 100
        self.hookCustomPrivacyRef = None
        self.hookDeeplinkRef = None
        self.removeFromFoldersState = {}
        self.hookRemoveFromFoldersRef = None
        self.selectAllAddedLayouts = set()
        self.selectAllId = 1000
        self.selectAllAddedModes = set()
        self.hookInstallResults = {}

    def hookLabel(self, target, name):
        try:
            if isinstance(target, str):
                return f"{target}.{name}"
            try:
                return f"{target.getName()}.{name}"
            except Exception:
                return f"{target}.{name}"
        except Exception:
            return str(name)

    def methodLabel(self, method):
        try:
            if isinstance(method, (tuple, list)) and len(method) == 2:
                return self.hookLabel(method[0], method[1])
            try:
                return f"{method.getDeclaringClass().getName()}.{method.getName()}"
            except Exception:
                return str(method)
        except Exception:
            return "hook"

    def crashWrap(self, label, methodName, fn):
        if getattr(fn, "quantaCrashWrapped", False):
            return fn
        @functools.wraps(fn)
        def wrapper(*args, **kwargs):
            try:
                return fn(*args, **kwargs)
            except Exception as ex:
                try:
                    qlog.recordCrash(f"{label}.{methodName}", ex)
                except Exception:
                    pass
                raise
        wrapper.quantaCrashWrapped = True
        return wrapper

    def wrapHookHandler(self, label, handler):
        for attr in ("before_hooked_method", "after_hooked_method", "replace_hooked_method"):
            try:
                orig = getattr(handler, attr, None)
            except Exception:
                continue
            if orig is None:
                continue
            try:
                setattr(handler, attr, self.crashWrap(label, attr, orig))
            except Exception:
                pass
        return handler

    def recordHookInstall(self, label, result):
        try:
            results = getattr(self, "hookInstallResults", None)
            if results is None:
                results = self.hookInstallResults = {}
            ok = result is not None
            try:
                if hasattr(result, "__len__"):
                    ok = len(result) > 0
            except Exception as ex:
                qlog.d(f"[main] hook result length check failed: {ex}")
                pass
            results[label] = ok
            qlog.i(f"[hooks] applied: {label} {'OK' if ok else 'FAILED'}")
        except Exception as ex:
            qlog.d(f"[main] record hook install failed: {ex}")
            pass

    def wrapHookArgs(self, tag, label, args, kwargs, handlerIndex):
        try:
            handler = args[handlerIndex] if len(args) > handlerIndex else kwargs.get("handler")
            if handler is not None:
                handler = self.wrapHookHandler(label, handler)
                if len(args) > handlerIndex:
                    args = args[:handlerIndex] + (handler,) + args[handlerIndex + 1:]
                else:
                    kwargs["handler"] = handler
            if kwargs.get("before") is not None:
                kwargs["before"] = self.crashWrap(label, "before_hooked_method", kwargs["before"])
            if kwargs.get("after") is not None:
                kwargs["after"] = self.crashWrap(label, "after_hooked_method", kwargs["after"])
        except Exception as ex:
            qlog.e(f"[main] {tag} wrap failed: {ex}")
        return args, kwargs

    def runHook(self, label, runner, args, kwargs):
        try:
            result = runner(*args, **kwargs)
        except Exception:
            result = None
        self.recordHookInstall(label, result)
        return result

    def hook_method(self, *args, **kwargs):
        method = args[0] if args else kwargs.get("method")
        label = self.methodLabel(method) if method is not None else "hook"
        args, kwargs = self.wrapHookArgs("hook_method", label, args, kwargs, 1)
        return self.runHook(label, super().hook_method, args, kwargs)

    def hook_all_methods(self, *args, **kwargs):
        clazz = args[0] if args else kwargs.get("clazz")
        methodName = args[1] if len(args) > 1 else kwargs.get("method_name")
        label = self.hookLabel(clazz, methodName) if clazz is not None else "hook"
        args, kwargs = self.wrapHookArgs("hook_all_methods", label, args, kwargs, 2)
        return self.runHook(label, super().hook_all_methods, args, kwargs)

    def hook_all_constructors(self, *args, **kwargs):
        clazz = args[0] if args else kwargs.get("clazz")
        label = self.hookLabel(clazz, "<init>") if clazz is not None else "hook"
        args, kwargs = self.wrapHookArgs("hook_all_constructors", label, args, kwargs, 1)
        return self.runHook(label, super().hook_all_constructors, args, kwargs)

    def getPinnedReactions(self, isChannel):
        try:
            key = "pinned_reactions_channels" if isChannel else "pinned_reactions_chats"
            data = settings.get(key, "[]")
            return json.loads(data) if data else []
        except:
            return []

    def savePinnedReactions(self, isChannel, reactions):
        try:
            key = "pinned_reactions_channels" if isChannel else "pinned_reactions_chats"
            settings.set(key, json.dumps(reactions))
        except BaseException as ex:
            qlog.e(f"[main] save pinned reactions failed: {ex}")
            pass

    def on_plugin_load(self):
        self.closed = False
        const.closed = False
        qlog.init(self)
        qlog.setDebug(settings.get("show_logs", False))
        qlog.i(f"Quanta! v{__version__} loading")

        migrateLegacy(self)
        qlog.i("settings migration done")

        try:
            self.updateRestartItem()
        except Exception as ex:
            qlog.e(f"[main] update restart item failed: {ex}")
            pass

        self.expandedStates = {}

        try:
            self.initEngineState()
            self.setupEngine()
            qlog.i("plugin engine setup done")
        except Exception as ex:
            qlog.e(f"plugin engine setup failed: {ex}")

        try:
            from quanta.updater import autoCheck
            autoCheck(self)
        except Exception as ex:
            qlog.e(f"[main] auto update check failed: {ex}")
            pass

        qlog.i(f"Quanta! v{__version__} loaded")

    def on_plugin_unload(self):
        self.closed = True
        const.closed = True
        try:
            from core.flags import stop as stopFlags
            stopFlags()
        except Exception:
            pass
        qlog.i("Quanta! unloading")

        try:
            self.teardownRestartItem()
        except Exception as ex:
            qlog.d(f"[main] teardown restart item failed: {ex}")
            pass

        try:
            messageMenuMod.cleanupMenuHooks(self)
        except Exception as ex:
            qlog.d(f"[main] cleanup menu hooks failed: {ex}")
            pass

        try:
            self.teardownEngine()
        except Exception as ex:
            qlog.e(f"[main] teardown engine failed: {ex}")
            pass

        self.resources.cleanup(self)

        try:
            qlog.clear()
        except Exception as ex:
            qlog.e(f"[main] clear log failed: {ex}")
            pass

        qlog.i("Quanta! unloaded")

    def trackHook(self, unhook):
        if unhook:
            self.resources.trackHook(unhook)
        return unhook

    def openCategoryPage(self, alias, view=None):
        try:
            pages = {
                "general": ("general", "General", self.generalSettings),
                "appearance": ("appearance", "Appearance", self.appearanceSettings),
                "chats": ("chats", "Chats", self.chatsSettings),
                "plugin_permissions": ("plugin_permissions", "Permissions", self.pluginPermissionsPicker),
                "others": ("others", "Others", self.createOthersSettings),
            }
            entry = pages.get(alias)
            if entry is None:
                return
            labelKey, labelFallback, builder = entry
            if self.isExteraLess():
                self.openExteraLessPage(alias, getString(labelKey, labelFallback))
                return
            from client_utils import get_last_fragment
            from android_utils import run_on_ui_thread
            from org.telegram.ui.Components import UItem
            fragment = get_last_fragment()
            if fragment is None:
                return
            if view is None:
                try:
                    view = fragment.getFragmentView()
                except Exception:
                    view = None
            if view is None:
                return
            item = UItem.asCustom(view)
            try:
                from app.exteraless.plugins.models import CustomSetting
            except Exception:
                from com.exteragram.messenger.plugins.models import CustomSetting
            CustomSetting(item, None, builder, None, alias)
            item.text = getString(labelKey, labelFallback)
            run_on_ui_thread(lambda: fragment.onClick(item, view, 0, 0.0, 0.0))
        except Exception as ex:
            qlog.e(f"open category {alias} failed: {ex}")

    def isExteraLess(self):
        try:
            from org.telegram.messenger import ApplicationLoader
            return ApplicationLoader.applicationContext.getPackageName() == "com.exteraless.app"
        except Exception:
            return False

    def openExteraLessPage(self, alias, title):
        try:
            from client_utils import get_last_fragment
            from java import jarray, jint, jclass
            fragment = get_last_fragment()
            index = (getattr(self, "exteraLessPageIndex", None) or {}).get(alias)
            if fragment is None or index is None:
                return
            PluginSettingsActivity = jclass("app.exteraless.plugins.ui.PluginSettingsActivity")
            page = PluginSettingsActivity.newSubPage("quanta", None, title, jarray(jint)([index]), None)
            fragment.presentFragment(page)
        except Exception as ex:
            qlog.e(f"open exteraLess page {alias} failed: {ex}")

    def pressableTile(self, card, cardBg, radius=16):
        try:
            from org.telegram.messenger import AndroidUtilities
            from org.telegram.ui.ActionBar import Theme
            from org.telegram.messenger.utils import ViewOutlineProviderImpl
            from android.graphics.drawable import Drawable, LayerDrawable
            from java import jarray
            ripple = Theme.getRoundRectSelectorDrawable(AndroidUtilities.dp(radius), Theme.getColor(Theme.key_listSelector))
            ripple.setForceSoftware(True)
            card.setBackground(LayerDrawable(jarray(Drawable)([cardBg, ripple])))
            card.setOutlineProvider(ViewOutlineProviderImpl.boundsWithRoundRect(AndroidUtilities.dp(radius)))
            card.setClipToOutline(True)
        except Exception as ex:
            qlog.e(f"pressable tile failed: {ex}")

    def rowRipple(self, radius=16, top=False, bottom=False):
        try:
            from android.content.res import ColorStateList
            from android.graphics.drawable import GradientDrawable, RippleDrawable
            from org.telegram.messenger import AndroidUtilities
            from org.telegram.ui.ActionBar import Theme
            from java import jarray, jfloat
            r = float(AndroidUtilities.dp(radius))
            radii = [0.0] * 8
            if top:
                radii[0] = r
                radii[1] = r
                radii[2] = r
                radii[3] = r
            if bottom:
                radii[4] = r
                radii[5] = r
                radii[6] = r
                radii[7] = r
            mask = GradientDrawable()
            mask.setCornerRadii(jarray(jfloat)(radii))
            mask.setColor(-1)
            content = GradientDrawable()
            content.setColor(0)
            ripple = RippleDrawable(ColorStateList.valueOf(Theme.getColor(Theme.key_listSelector)), content, mask)
            ripple.setForceSoftware(True)
            return ripple
        except Exception as ex:
            qlog.e(f"row ripple failed: {ex}")
            return None

    def makeCategoryCard(self, ctx, iconName, label, alias):
        try:
            from android.widget import LinearLayout, TextView, ImageView, FrameLayout
            from android.view import Gravity
            from android.util import TypedValue
            from org.telegram.messenger import AndroidUtilities, R as R_tg
            from org.telegram.ui.ActionBar import Theme
            from org.telegram.ui.Components import LayoutHelper
            from android.graphics.drawable import GradientDrawable
            from android_utils import OnClickListener
            card = LinearLayout(ctx)
            card.setOrientation(LinearLayout.VERTICAL)
            card.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(16), AndroidUtilities.dp(16), AndroidUtilities.dp(16))
            card.setMinimumHeight(AndroidUtilities.dp(108))
            cardBg = GradientDrawable()
            cardBg.setCornerRadius(AndroidUtilities.dp(16))
            cardBg.setColor(Theme.getColor(Theme.key_windowBackgroundWhite))
            card.setBackground(cardBg)
            card.setClickable(True)
            self.pressableTile(card, cardBg)
            iconBox = FrameLayout(ctx)
            iconBoxBg = GradientDrawable()
            iconBoxBg.setCornerRadius(AndroidUtilities.dp(12))
            iconBoxBg.setColor(Theme.getColor(Theme.key_windowBackgroundGray))
            iconBox.setBackground(iconBoxBg)
            iconView = ImageView(ctx)
            try:
                drawableId = getattr(R_tg.drawable, iconName, 0)
                if drawableId:
                    iconView.setImageResource(drawableId)
                    iconView.setColorFilter(Theme.getColor(Theme.key_windowBackgroundWhiteGrayIcon))
            except Exception:
                pass
            iconBox.addView(iconView, LayoutHelper.createFrame(24, 24, Gravity.CENTER, 0, 0, 0, 0))
            card.addView(iconBox, LayoutHelper.createLinear(44, 44, Gravity.TOP | Gravity.LEFT, 0, 0, 0, 0))
            labelView = TextView(ctx)
            labelView.setText(label)
            labelView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16)
            labelView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText))
            labelView.setMaxLines(1)
            card.addView(labelView, LayoutHelper.createLinear(-2, -2, Gravity.TOP | Gravity.LEFT, 0, 12, 0, 0))
            def onCardClick(v):
                self.openCategoryPage(alias, v)
            card.setOnClickListener(OnClickListener(onCardClick))
            return card
        except Exception as ex:
            qlog.e(f"category card failed for {alias}: {ex}")
            return None

    def makeCategoriesGrid(self):
        try:
            from client_utils import get_last_fragment
            from android.widget import LinearLayout, TextView, ImageView, FrameLayout
            from android.view import Gravity, View
            from android.util import TypedValue
            from org.telegram.messenger import AndroidUtilities, R as R_tg
            from org.telegram.ui.ActionBar import Theme
            from org.telegram.ui.Components import LayoutHelper, UItem
            from android.graphics.drawable import GradientDrawable
            from android_utils import OnClickListener
            fragment = get_last_fragment()
            if not fragment:
                return None
            ctx = fragment.getParentActivity()
            if not ctx:
                return None
            grid = LinearLayout(ctx)
            grid.setOrientation(LinearLayout.VERTICAL)
            grid.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(4), AndroidUtilities.dp(16), 0)
            grid.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray))
            def gridRow(cardA, cardB):
                row = LinearLayout(ctx)
                row.setOrientation(LinearLayout.HORIZONTAL)
                row.addView(cardA, LayoutHelper.createLinear(0, -2, 1.0, Gravity.TOP, 0, 0, 0, 0))
                row.addView(cardB, LayoutHelper.createLinear(0, -2, 1.0, Gravity.TOP, 12, 0, 0, 0))
                return row
            general = self.makeCategoryCard(ctx, "msg_media_solar", getString("general", "General"), "general")
            appearance = self.makeCategoryCard(ctx, "msg_theme", getString("appearance", "Appearance"), "appearance")
            chats = self.makeCategoryCard(ctx, "msg_msgbubble3_solar", getString("chats", "Chats"), "chats")
            perms = self.makeCategoryCard(ctx, "msg_permissions", getString("plugin_permissions", "Permissions"), "plugin_permissions")
            if not all([general, appearance, chats, perms]):
                return None
            grid.addView(gridRow(general, appearance), LayoutHelper.createLinear(-1, -2, Gravity.TOP, 0, 0, 0, 0))
            grid.addView(gridRow(chats, perms), LayoutHelper.createLinear(-1, -2, Gravity.TOP, 0, 12, 0, 0))
            othersCard = LinearLayout(ctx)
            othersCard.setOrientation(LinearLayout.HORIZONTAL)
            othersCard.setGravity(Gravity.CENTER_VERTICAL)
            othersCard.setPadding(AndroidUtilities.dp(16), 0, AndroidUtilities.dp(16), 0)
            othersCard.setMinimumHeight(AndroidUtilities.dp(64))
            othersBg = GradientDrawable()
            othersBg.setCornerRadius(AndroidUtilities.dp(16))
            othersBg.setColor(Theme.getColor(Theme.key_windowBackgroundWhite))
            othersCard.setBackground(othersBg)
            othersCard.setClickable(True)
            self.pressableTile(othersCard, othersBg)
            othersIconBox = FrameLayout(ctx)
            othersIconBg = GradientDrawable()
            othersIconBg.setCornerRadius(AndroidUtilities.dp(12))
            othersIconBg.setColor(Theme.getColor(Theme.key_windowBackgroundGray))
            othersIconBox.setBackground(othersIconBg)
            othersIcon = ImageView(ctx)
            try:
                drawableId = getattr(R_tg.drawable, "msg_fave_solar", 0)
                if drawableId:
                    othersIcon.setImageResource(drawableId)
                    othersIcon.setColorFilter(Theme.getColor(Theme.key_windowBackgroundWhiteGrayIcon))
            except Exception:
                pass
            othersIconBox.addView(othersIcon, LayoutHelper.createFrame(24, 24, Gravity.CENTER, 0, 0, 0, 0))
            othersCard.addView(othersIconBox, LayoutHelper.createLinear(44, 44, Gravity.CENTER_VERTICAL, 0, 0, 0, 0))
            othersLabel = TextView(ctx)
            othersLabel.setText(getString("others", "Others"))
            othersLabel.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16)
            othersLabel.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText))
            othersCard.addView(othersLabel, LayoutHelper.createLinear(-2, -2, Gravity.CENTER_VERTICAL, 16, 0, 0, 0))
            def onOthersClick(v):
                self.openCategoryPage("others", v)
            othersCard.setOnClickListener(OnClickListener(onOthersClick))
            grid.addView(othersCard, LayoutHelper.createLinear(-1, -2, Gravity.TOP, 0, 12, 0, 0))
            try:
                from tweaks.settingsFilter import deriveFragmentKey
                from core.flags import fetchedOnce
                debugKey = deriveFragmentKey(self.debugPage)
                if fetchedOnce() and (not debugKey or self.serverEnabled(debugKey)):
                    debugCard = LinearLayout(ctx)
                    debugCard.setOrientation(LinearLayout.HORIZONTAL)
                    debugCard.setGravity(Gravity.CENTER_VERTICAL)
                    debugCard.setPadding(AndroidUtilities.dp(16), 0, AndroidUtilities.dp(16), 0)
                    debugCard.setMinimumHeight(AndroidUtilities.dp(64))
                    debugBg = GradientDrawable()
                    debugBg.setCornerRadius(AndroidUtilities.dp(16))
                    debugBg.setColor(Theme.getColor(Theme.key_windowBackgroundWhite))
                    debugCard.setBackground(debugBg)
                    debugCard.setClickable(True)
                    self.pressableTile(debugCard, debugBg)
                    debugIconBox = FrameLayout(ctx)
                    debugIconBg = GradientDrawable()
                    debugIconBg.setCornerRadius(AndroidUtilities.dp(12))
                    debugIconBg.setColor(Theme.getColor(Theme.key_windowBackgroundGray))
                    debugIconBox.setBackground(debugIconBg)
                    debugIcon = ImageView(ctx)
                    try:
                        drawableId = getattr(R_tg.drawable, "msg_info_solar", 0)
                        if drawableId:
                            debugIcon.setImageResource(drawableId)
                            debugIcon.setColorFilter(Theme.getColor(Theme.key_windowBackgroundWhiteGrayIcon))
                    except Exception:
                        pass
                    debugIconBox.addView(debugIcon, LayoutHelper.createFrame(24, 24, Gravity.CENTER, 0, 0, 0, 0))
                    debugCard.addView(debugIconBox, LayoutHelper.createLinear(44, 44, Gravity.CENTER_VERTICAL, 0, 0, 0, 0))
                    debugLabel = TextView(ctx)
                    debugLabel.setText(getString("debug", "Debug"))
                    debugLabel.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16)
                    debugLabel.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText))
                    debugCard.addView(debugLabel, LayoutHelper.createLinear(-2, -2, Gravity.CENTER_VERTICAL, 16, 0, 0, 0))
                    def onDebugClick(v):
                        self.openDebugPage()
                    debugCard.setOnClickListener(OnClickListener(onDebugClick))
                    grid.addView(debugCard, LayoutHelper.createLinear(-1, -2, Gravity.TOP, 0, 12, 0, 0))
            except Exception as ex:
                qlog.e(f"debug tile failed: {ex}")
            item = UItem.asCustom(grid)
            try:
                item.setTransparent(True)
            except Exception:
                pass
            return Custom(item=item)
        except Exception as ex:
            qlog.e(f"categories grid failed: {ex}")
            return None

    def makeCommunityCardRow(self, ctx, fragment):
        try:
            from android.widget import LinearLayout, TextView, ImageView, FrameLayout
            from android.view import Gravity
            from android.util import TypedValue
            from android.text import TextUtils
            from java import jclass
            from org.telegram.messenger import AndroidUtilities, R as R_tg
            from org.telegram.ui.ActionBar import Theme
            from org.telegram.ui.Components import LayoutHelper
            from android_utils import OnClickListener
            from elyx import Runnable
            MessagesController = jclass("org.telegram.messenger.MessagesController")
            UserConfig = jclass("org.telegram.messenger.UserConfig")
            mc = MessagesController.getInstance(UserConfig.selectedAccount)
            Chat = jclass("org.telegram.tgnet.TLRPC$Chat")
            Long = jclass("java.lang.Long")
            community = None
            chat = None
            linkedId = 0
            try:
                found = mc.getUserOrChat(const.groupUsername)
                if found is not None and isinstance(found, Chat):
                    linkedId = found.linked_community_id
                    if linkedId != 0:
                        community = mc.getChat(Long(linkedId))
                    chat = community if community is not None else found
            except Exception as ex:
                qlog.e(f"[community] resolve failed: {ex}")
                community = None
                chat = None
            qlog.d(f"[community] account={UserConfig.selectedAccount} linkedId={linkedId} community={community.id if community is not None else None} title={chat.title if chat is not None else None}")
            title = chat.title if chat is not None and chat.title else "Quanta!"
            subtitle = f"@{const.channelUsername} · @{const.groupUsername}"
            if community is not None:
                try:
                    chatFull = mc.getChatFull(community.id)
                    peers = chatFull.linked_peers if chatFull is not None else None
                    count = peers.size() if peers is not None else 0
                    qlog.d(f"[community] chatFull={chatFull is not None} peers={count}")
                    if count > 0:
                        try:
                            LocaleController = jclass("org.telegram.messenger.LocaleController")
                            pluralText = LocaleController.formatPluralString("CommunityWithChats", count)
                            if pluralText and "CommunityWithChats" not in pluralText and not pluralText.startswith("LOC_ERR"):
                                subtitle = pluralText
                            else:
                                raise ValueError("plural unresolved")
                        except Exception:
                            subtitle = "Community with 1 chat" if count == 1 else f"Community with {count} chats"
                    else:
                        qlog.d(f"[community] no peers cached, loading source {found.id} and community {community.id}")
                        try:
                            mc.loadFullChat(found.id, 0, False)
                        except Exception:
                            pass
                        try:
                            mc.loadFullChat(community.id, 0, False)
                        except Exception:
                            pass
                        if not getattr(self, "communityFullRequested", False):
                            self.communityFullRequested = True
                            try:
                                from android.os import Handler, Looper
                                def doCommunityReload():
                                    try:
                                        from com.exteragram.messenger.plugins import PluginsController
                                        from org.telegram.messenger import NotificationCenter
                                        PluginsController.getInstance().loadPluginSettings("quanta")
                                        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.pluginSettingsRegistered, "quanta")
                                    except Exception as ex:
                                        qlog.e(f"community reload failed: {ex}")
                                Handler(Looper.getMainLooper()).postDelayed(Runnable(doCommunityReload), 1500)
                            except Exception as ex:
                                qlog.e(f"community reload schedule failed: {ex}")
                except Exception:
                    pass
            BackupImageView = jclass("org.telegram.ui.Components.BackupImageView")
            AvatarDrawable = jclass("org.telegram.ui.Components.AvatarDrawable")
            avatarView = BackupImageView(ctx)
            try:
                ExteraConfigKt = jclass("com.exteragram.messenger.ExteraConfigKt")
                AvatarCornerType = jclass("com.exteragram.messenger.AvatarCornerType")
                radius = ExteraConfigKt.getAvatarCorners(30.0, False, AvatarCornerType.COMMUNITY, False)
            except Exception:
                radius = AndroidUtilities.dp(8)
            avatarView.setRoundRadius(radius)
            if chat is not None:
                avatarView.setForUserOrChat(chat, AvatarDrawable(chat))
            else:
                drawable = AvatarDrawable()
                try:
                    drawable.setInfo(0, title, None)
                except Exception:
                    pass
                avatarView.setImageDrawable(drawable)
            row = LinearLayout(ctx)
            row.setOrientation(LinearLayout.HORIZONTAL)
            row.setGravity(Gravity.CENTER_VERTICAL)
            row.setMinimumHeight(AndroidUtilities.dp(60))
            row.setClickable(True)
            communityRipple = self.rowRipple(top=True)
            if communityRipple is not None:
                row.setBackground(communityRipple)
            avatarBox = FrameLayout(ctx)
            try:
                art = None
                artId = getattr(R_tg.drawable, "community_cards", 0)
                if artId:
                    from android.graphics import PorterDuff, PorterDuffColorFilter
                    art = ctx.getResources().getDrawable(artId).mutate()
                    art.setColorFilter(PorterDuffColorFilter(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText), PorterDuff.Mode.MULTIPLY))
                if art is None:
                    art = getattr(Theme, "dialogs_communityCardsDrawable", None)
                if art is not None:
                    artView = ImageView(ctx)
                    artView.setImageDrawable(art)
                    artView.setScaleType(ImageView.ScaleType.FIT_XY)
                    avatarBox.addView(artView, LayoutHelper.createFrame(15, 27, Gravity.TOP | Gravity.LEFT, 0, 2, 0, 0))
            except Exception:
                pass
            avatarBox.addView(avatarView, LayoutHelper.createFrame(30, 30, Gravity.TOP | Gravity.LEFT, 11, 0, 0, 0))
            row.addView(avatarBox, LayoutHelper.createLinear(41, 30, Gravity.CENTER_VERTICAL, 7, 0, 0, 0))
            textBlock = LinearLayout(ctx)
            textBlock.setOrientation(LinearLayout.VERTICAL)
            textBlock.setGravity(Gravity.CENTER_VERTICAL)
            titleView = TextView(ctx)
            titleView.setText(title)
            titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16)
            titleView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText))
            titleView.setMaxLines(1)
            titleView.setEllipsize(TextUtils.TruncateAt.END)
            textBlock.addView(titleView, LayoutHelper.createLinear(-1, -2, Gravity.TOP, 0, 0, 0, 0))
            subtitleView = TextView(ctx)
            subtitleView.setText(subtitle)
            subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13)
            subtitleView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2))
            subtitleView.setMaxLines(1)
            subtitleView.setEllipsize(TextUtils.TruncateAt.END)
            textBlock.addView(subtitleView, LayoutHelper.createLinear(-1, -2, Gravity.TOP, 0, 2, 0, 0))
            row.addView(textBlock, LayoutHelper.createLinear(0, -2, 1.0, Gravity.CENTER_VERTICAL, 23, 0, 8, 0))
            arrowView = ImageView(ctx)
            try:
                arrowId = getattr(R_tg.drawable, "msg_inputarrow", 0)
                if arrowId:
                    arrowView.setImageResource(arrowId)
                    arrowView.setColorFilter(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2))
            except Exception:
                pass
            row.addView(arrowView, LayoutHelper.createLinear(24, 24, Gravity.CENTER_VERTICAL, 0, 0, 16, 0))
            def onCommunityClick(v):
                try:
                    from client_utils import get_last_fragment
                    tapFragment = get_last_fragment() or fragment
                    qlog.d(f"[community] tap community={community.id if community is not None else None} fragment={tapFragment.getClass().getSimpleName() if tapFragment is not None else None}")
                    if community is not None:
                        try:
                            CommunitySheet = jclass("org.telegram.ui.community.CommunitySheet")
                            sheet = CommunitySheet(tapFragment, community.id)
                            try:
                                tapFragment.showDialog(sheet)
                            except Exception:
                                sheet.show()
                            qlog.d("[community] sheet opened")
                            return
                        except Exception as ex:
                            qlog.e(f"[community] sheet open failed: {ex}")
                    qlog.d("[community] menu fallback")
                    ItemOptions = jclass("org.telegram.ui.Components.ItemOptions")
                    options = ItemOptions.makeOptions(tapFragment, v)
                    channelIcon = getattr(R_tg.drawable, "msg_channel_solar", 0)
                    groupsIcon = getattr(R_tg.drawable, "msg_groups_solar", 0)
                    options.add(channelIcon, getString("channel", "Channel"), Runnable(lambda: self.openByUsername(const.channelUsername)))
                    options.add(groupsIcon, getString("chats", "Chats"), Runnable(lambda: self.openByUsername(const.groupUsername)))
                    options.setDismissOnMoveOutside(True)
                    options.show()
                except Exception as ex:
                    qlog.e(f"community card tap failed: {ex}")
            row.setOnClickListener(OnClickListener(onCommunityClick))
            return row
        except Exception as ex:
            qlog.e(f"community card failed: {ex}")
            return None

    def githubIconBitmap(self):
        try:
            from elyx import assets
            from java import jclass
            from android.graphics import Bitmap, Canvas, Paint
            from org.telegram.messenger import AndroidUtilities
            data = assets["github-mark.svg"].content_bytes()
            if not data:
                return None
            raw = data if isinstance(data, bytes) else str(data).encode("utf-8")
            size = int(AndroidUtilities.dp(28))
            stream = jclass("java.io.ByteArrayInputStream")(raw)
            svg = jclass("com.caverock.androidsvg.SVG").getFromInputStream(stream)
            svg.setDocumentWidth(float(size))
            svg.setDocumentHeight(float(size))
            bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            canvas = Canvas(bitmap)
            paint = Paint()
            paint.setARGB(255, 0, 0, 0)
            canvas.drawPaint(paint)
            svg.renderToCanvas(canvas)
            return bitmap
        except Exception as ex:
            qlog.e(f"github icon failed: {ex}")
            return None

    def makeLinksCard(self):
        try:
            from client_utils import get_last_fragment
            from android.widget import LinearLayout, TextView, ImageView
            from android.view import Gravity, View
            from android.util import TypedValue
            from org.telegram.messenger import AndroidUtilities, R as R_tg
            from org.telegram.ui.ActionBar import Theme
            from org.telegram.ui.Components import LayoutHelper, UItem
            from android.graphics.drawable import GradientDrawable
            from android_utils import OnClickListener
            from android.view import ViewGroup
            WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
            fragment = get_last_fragment()
            if not fragment:
                return None
            ctx = fragment.getParentActivity()
            if not ctx:
                return None
            wrap = LinearLayout(ctx)
            wrap.setOrientation(LinearLayout.VERTICAL)
            wrap.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(4), AndroidUtilities.dp(16), 0)
            wrap.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray))
            card = LinearLayout(ctx)
            card.setOrientation(LinearLayout.VERTICAL)
            cardBg = GradientDrawable()
            cardBg.setCornerRadius(AndroidUtilities.dp(16))
            cardBg.setColor(Theme.getColor(Theme.key_windowBackgroundWhite))
            card.setBackground(cardBg)
            communityRow = self.makeCommunityCardRow(ctx, fragment)
            if communityRow is not None:
                card.addView(communityRow, LayoutHelper.createLinear(-1, -2, Gravity.TOP, 0, 0, 0, 0))
            links = [
                (getString("translate", "Translate"), "msg_translate_solar", "Crowdin", lambda v: self.openUrl(const.crowdinUrl)),
                (getString("source_code", "Source code"), "msg_link_1_solar", "GitHub", lambda v: self.openUrl(const.githubUrl)),
            ]
            for idx, (label, iconName, value, onClick) in enumerate(links):
                row = LinearLayout(ctx)
                row.setOrientation(LinearLayout.HORIZONTAL)
                row.setGravity(Gravity.CENTER_VERTICAL)
                row.setMinimumHeight(AndroidUtilities.dp(52))
                row.setPadding(AndroidUtilities.dp(16), 0, AndroidUtilities.dp(16), 0)
                row.setClickable(True)
                linkRipple = self.rowRipple(top=(idx == 0 and communityRow is None), bottom=(idx == len(links) - 1))
                if linkRipple is not None:
                    row.setBackground(linkRipple)
                iconView = None
                if idx == 1:
                    bitmap = self.githubIconBitmap()
                    if bitmap is not None:
                        from org.telegram.ui.Components import BackupImageView
                        iconView = BackupImageView(ctx)
                        iconView.setRoundRadius(AndroidUtilities.dp(8))
                        iconView.setImageBitmap(bitmap)
                        row.addView(iconView, LayoutHelper.createLinear(28, 28, Gravity.CENTER_VERTICAL, 0, 0, 16, 0))
                if iconView is None:
                    iconView = ImageView(ctx)
                    try:
                        drawableId = getattr(R_tg.drawable, iconName, 0)
                        if drawableId:
                            iconView.setImageResource(drawableId)
                            iconView.setColorFilter(Theme.getColor(Theme.key_windowBackgroundWhiteGrayIcon))
                    except Exception:
                        pass
                    row.addView(iconView, LayoutHelper.createLinear(24, 24, Gravity.CENTER_VERTICAL, 0, 0, 16, 0))
                labelView = TextView(ctx)
                labelView.setText(label)
                labelView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16)
                labelView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText))
                labelView.setMaxLines(1)
                row.addView(labelView, LayoutHelper.createLinear(0, WRAP, 1.0, Gravity.CENTER_VERTICAL))
                valueView = TextView(ctx)
                valueView.setText(value)
                valueView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15)
                valueView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText))
                valueView.setMaxLines(1)
                valueView.setGravity(Gravity.END | Gravity.CENTER_VERTICAL)
                row.addView(valueView, LayoutHelper.createLinear(WRAP, WRAP, Gravity.CENTER_VERTICAL, 0, 0, 0, 0))
                row.setOnClickListener(OnClickListener(onClick))
                card.addView(row, LayoutHelper.createLinear(-1, -2, Gravity.TOP, 0, 0, 0, 0))
            wrap.addView(card, LayoutHelper.createLinear(-1, -2, Gravity.TOP, 0, 0, 0, 0))
            item = UItem.asCustom(wrap)
            try:
                item.setTransparent(True)
            except Exception:
                pass
            return Custom(item=item)
        except Exception as ex:
            qlog.e(f"links card failed: {ex}")
            return None

    def create_settings(self) -> List[Any]:
        qlog.d("creating settings")
        gridRow = self.makeCategoriesGrid()
        linksRow = self.makeLinksCard()
        items = [
            gridRow,
            Header(text=getString("links", "Links")),
            linksRow,
        ]
        items = [r for r in items if r is not None]
        if self.isExteraLess():
            carriers = [
                ("general", self.generalSettings),
                ("appearance", self.appearanceSettings),
                ("chats", self.chatsSettings),
                ("plugin_permissions", self.pluginPermissionsPicker),
                ("others", self.createOthersSettings),
                ("debug", self.debugPage),
                ("perm_settings", self.pluginPermissionsSettingsPage),
                ("cloud_backup", self.cloudBackupPage),
            ]
            self.exteraLessPageIndex = {}
            for alias, builder in carriers:
                self.exteraLessPageIndex[alias] = len(items)
                items.append(Custom(create_sub_fragment=builder, link_alias=alias))
        qlog.d(f"settings created: {len(items)} items")
        try:
            import onboarding
            onboarding.maybeShowWelcome()
        except Exception as ex:
            qlog.e(f"welcome sheet trigger failed: {ex}")
        return items

    def openByUsername(self, username):
        try:
            from client_utils import get_last_fragment
            from java import jclass
            fragment = get_last_fragment()
            if fragment:
                MessagesController = jclass("org.telegram.messenger.MessagesController")
                UserConfig = jclass("org.telegram.messenger.UserConfig")
                MessagesController.getInstance(UserConfig.selectedAccount).openByUserName(username, fragment, 1)
        except Exception as ex:
            qlog.e(f"open by username failed: {ex}")

    def createOthersSettings(self):
        return SettingsPages.othersSettings(self)

    def openUrl(self, url):
        try:
            from org.telegram.messenger.browser import Browser
            from org.telegram.messenger import ApplicationLoader
            Browser.openUrl(ApplicationLoader.applicationContext, url)
        except Exception as ex:
            qlog.e(f"failed to open URL {url}: {ex}")
