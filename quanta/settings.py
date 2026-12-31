from core.qlog import d, i, e, setDebug
from core.utils import getString


class AppSettings:
    def checkUpdates(self, activity=None):
        i("quanta.settings: checking for updates")
        try:
            from core.sheets import showUpdateSheet
            showUpdateSheet(self, activity=activity)
        except Exception as ex:
            e(f"quanta.settings: update check failed: {ex}")

    def onShowLogsChanged(self, value):
        try:
            setDebug(value)
        except Exception as ex:
            e(f"quanta.settings: failed to set debug: {ex}")
        i(f"quanta.settings: debug logging set to {value}")

    def onMarqueeRowsChanged(self, value):
        try:
            self.applyNativeToggle("marquee_rows")
        except Exception as ex:
            e(f"quanta.settings: marquee apply failed: {ex}")
        try:
            self.forceReload()
        except Exception as ex:
            e(f"quanta.settings: marquee reload failed: {ex}")

    def forceReload(self):
        try:
            from com.exteragram.messenger.plugins import PluginsController
            from org.telegram.messenger import NotificationCenter
            PluginsController.getInstance().loadPluginSettings("quanta")
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.pluginSettingsRegistered, "quanta")
        except Exception as ex:
            e(f"quanta.settings: force reload failed: {ex}")

    def vibrationChanged(self, value):
        try:
            self.previewVibration(value)
        except Exception as ex:
            d(f"quanta.settings: [vibration] preview failed: {ex}")
        try:
            self.applyHooks()
        except Exception as ex:
            e(f"quanta.settings: apply hooks after vibration change failed: {ex}")

    def previewVibration(self, percent):
        try:
            percent = max(0, min(100, int(percent)))
            if percent == 0:
                return
            vibrator = getattr(self, "vibratorLocal", None)
            if vibrator is None:
                ApplicationLoader = self.resolveClass("org.telegram.messenger.ApplicationLoader")
                vibrator = self.vibratorLocal = ApplicationLoader.applicationContext.getSystemService("vibrator")
            duration = 10 + round(percent * 1.9)
            try:
                effect = getattr(self, "vibrationEffectLocal", None)
                if effect is None:
                    from java import jclass
                    effect = self.vibrationEffectLocal = jclass("android.os.VibrationEffect")
                amplitude = max(1, round(percent * 2.55)) if vibrator.hasAmplitudeControl() else -1
                vibrator.cancel()
                vibrator.vibrate(effect.createOneShot(duration, amplitude))
            except Exception:
                vibrator.vibrate(duration)
        except Exception as ex:
            d(f"quanta.settings: [vibration] preview failed strength={percent}%: {ex}")

    def resetWithUndo(self):
        try:
            from java import jclass
            from org.telegram.messenger import UserConfig
            from client_utils import get_last_fragment
            account = UserConfig.selectedAccount
            prefs = jclass("org.telegram.messenger.MessagesController").getInstance(account).getMainSettings()
            count = prefs.getAll().size()
            i(f"quanta.settings: total preferences: {count}")

            def applyReset():
                prefs.edit().clear().apply()
                jclass("org.telegram.messenger.BirthdayController").getInstance(account).check()
                i(f"quanta.settings: cleared {count} preferences")
                self.onRestartClicked(None)

            def cancelReset():
                i("quanta.settings: reset cancelled")

            from ui.bulletin import BulletinHelper
            BulletinHelper.show_undo(
                getString("shared_preferences_reset_success", "Reset {count} preferences? App will restart.").format(count=count),
                on_undo=cancelReset,
                on_action=applyReset,
                fragment=get_last_fragment()
            )
        except Exception as ex:
            e(f"quanta.settings: resetWithUndo failed: {ex}")
            try:
                from ui.bulletin import BulletinHelper
                BulletinHelper.show_error(getString("reset_failed", "Reset failed"))
            except BaseException as ex:
                d(f"quanta.settings: reset error bulletin failed: {ex}")

    def onRestartToggleChanged(self, value):
        d(f"quanta.settings: restart menu toggle: {value}")
        try:
            self.updateRestartItem()
        except Exception as ex:
            e(f"quanta.settings: restart toggle failed: {ex}")

    def updateRestartItem(self):
        try:
            from base_plugin import MenuItemData, MenuItemType
            enabled = self.gated("show_restart_menu", False)
            if enabled and getattr(self, 'restartItemAdded', False):
                return
            if not enabled:
                import store
                if not store.configReady():
                    return
            self.teardownRestartItem()
            if enabled:
                try:
                    self.restartMenuItem = self.add_menu_item(MenuItemData(
                        item_id="quanta_restart",
                        menu_type=MenuItemType.DRAWER_MENU,
                        text=getString("quanta_restart_drawer", "Restart App"),
                        icon="msg_retry",
                        priority=150,
                        on_click=self.onRestartClicked,
                    ))
                    self.restartItemAdded = True
                    i("quanta.settings: restart drawer item added")
                except Exception as ex:
                    e(f"quanta.settings: failed to add restart item: {ex}")
        except Exception as ex:
            e(f"quanta.settings: updateRestartItem failed: {ex}")

    def onRestartClicked(self, context):
        try:
            from core.javaClient import javaCall
            javaCall("com.quanta.core.QuantaTelegram$Deeplink", "restartApp", ())
        except Exception as ex:
            e(f"quanta.settings: restart failed: {ex}")

    def teardownRestartItem(self):
        for ref in (getattr(self, 'restartMenuItem', None), "quanta_restart"):
            if ref:
                try:
                    self.remove_menu_item(ref)
                except Exception:
                    pass
        self.restartMenuItem = None
        self.restartItemAdded = False
