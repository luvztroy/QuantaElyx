import threading

from core.qlog import e


class Cleanup:
    def __init__(self):
        self.hooks = []
        self.lock = threading.Lock()

    def trackHook(self, unhookObj):
        with self.lock:
            if not unhookObj:
                return
            try:
                nested = list(unhookObj)
            except Exception:
                nested = None
            if nested is not None:
                for u in nested:
                    if u:
                        self.hooks.append(u)
                return
            self.hooks.append(unhookObj)

    def cleanup(self, plugin):
        with self.lock:
            hooks = self.hooks[:]
            self.hooks.clear()

        for unhook in hooks:
            try:
                plugin.unhook_method(unhook)
            except Exception as ex:
                e(f"[resources] unhook method failed: {ex}")
