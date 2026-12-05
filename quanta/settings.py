from core.qlog import d, i, e, setDebug
from core.utils import getString


class AppSettings:
    def checkUpdates(self):
        i("quanta.settings: checking for updates")
        try:
            from widgets.updateSheet import showUpdateSheet
            showUpdateSheet(self)
        except Exception as ex:
            e(f"quanta.settings: update check failed: {ex}")

    def onShowLogsChanged(self, value):
        i(f"quanta.settings: debug logging set to {value}")
        try:
            setDebug(value)
        except Exception as ex:
            e(f"quanta.settings: failed to set debug: {ex}")

    def onMarqueeRowsChanged(self, value):
        try:
            from tweaks.customSwitch import reloadSettings
            reloadSettings()
        except Exception as ex:
            e(f"quanta.settings: marquee reload failed: {ex}")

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
            self.teardownRestartItem()
            if enabled:
                try:
                    self.restartMenuItem = self.add_menu_item(MenuItemData(
                        menu_type=MenuItemType.DRAWER_MENU,
                        text=getString("quanta_restart_drawer", "Restart App"),
                        icon="msg_retry",
                        priority=150,
                        on_click=self.onRestartClicked,
                    ))
                    i("quanta.settings: restart drawer item added")
                except Exception as ex:
                    e(f"quanta.settings: failed to add restart item: {ex}")
        except Exception as ex:
            e(f"quanta.settings: updateRestartItem failed: {ex}")

    def onRestartClicked(self, context):
        try:
            from widgets.multiSelector import restartApp
            restartApp()
        except Exception as ex:
            e(f"quanta.settings: restart failed: {ex}")

    def teardownRestartItem(self):
        try:
            if getattr(self, 'restartMenuItem', None):
                try:
                    self.remove_menu_item(self.restartMenuItem)
                except Exception as ex:
                    d(f"[settings] remove restart menu item failed: {ex}")
                    pass
                self.restartMenuItem = None
        except Exception as ex:
            e(f"[settings] teardown restart item failed: {ex}")
            pass
