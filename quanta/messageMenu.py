from base_plugin import BasePlugin
from java import jclass
from java.util import ArrayList
from java.lang import Integer
from org.telegram.ui import ChatActivity
from org.telegram.messenger import MessageObject, R as RTg

from core.qlog import d, i, e
import weakref


dexMenuRegistryClass = None
dexMenuInjectorClass = None

def dexClasses():
    global dexMenuRegistryClass, dexMenuInjectorClass
    if dexMenuRegistryClass is not None:
        return dexMenuRegistryClass, dexMenuInjectorClass
    try:
        from core.dexloader import dexBytes, makeLoader
        from org.telegram.messenger import ApplicationLoader
        context = ApplicationLoader.applicationContext

        def load(loader, fqcn):
            try:
                return loader.loadClass(fqcn)
            except Exception:
                return None

        for dexName in ["classes2.dex", "classes.dex"]:
            try:
                raw = dexBytes(dexName)
            except Exception:
                continue
            try:
                loader = makeLoader(raw, context.getClassLoader())
                if dexMenuRegistryClass is None:
                    dexMenuRegistryClass = load(loader, "com.quanta.menu.QuantaMenuRegistry")
                if dexMenuInjectorClass is None:
                    dexMenuInjectorClass = load(loader, "com.quanta.menu.QuantaMenuInjector")
                if dexMenuRegistryClass is not None and dexMenuInjectorClass is not None:
                    break
            except Exception:
                continue
    except Exception as ex:
        e(f"[message_menu] DEX load failed: {ex}")
        dexMenuRegistryClass = False
    return (dexMenuRegistryClass if dexMenuRegistryClass else None,
            dexMenuInjectorClass if dexMenuInjectorClass else None)

def dexRegistry():
    cls, _ = dexClasses()
    return cls



class MenuRegistry:
    def __init__(self):
        self.callbacks = {}
        self.unhookFill = None
        self.unhookProcess = None

    def installHooks(self, plugin: BasePlugin):
        specs = [
            ("unhookFill", "fillMessageMenu", (MessageObject, ArrayList, ArrayList, ArrayList), FillMenuHook),
            ("unhookProcess", "processSelectedOption", (Integer.TYPE,), SelectOptionHook),
        ]
        for attr, methodName, sig, hookCls in specs:
            try:
                if not getattr(self, attr):
                    method = ChatActivity.getClass().getDeclaredMethod(methodName, *sig)
                    setattr(self, attr, plugin.hook_method(method, hookCls(self)))
                    i(f"[message_menu] {methodName} hook registered")
            except Exception as ex:
                e(f"[message_menu] {methodName} hook error: {ex}")

    def addItem(self, *, text: str, option_id: int, icon_res: int, condition_predicate, on_click, insert_at_top: bool = False, position_before: int = -1, position_after: int = -1):
        import types

        def wrapCallback(callback):
            if callback is None:
                return None
            if isinstance(callback, types.MethodType):
                weakMethod = weakref.WeakMethod(callback)
                def weakWrapper(*args, **kwargs):
                    method = weakMethod()
                    if method is not None:
                        return method(*args, **kwargs)
                    return None
                return weakWrapper
            else:
                return callback

        oid = int(option_id)
        self.callbacks[oid] = {
            'condition': wrapCallback(condition_predicate),
            'on_click': wrapCallback(on_click),
        }
        dexCls = dexRegistry()
        if dexCls:
            try:
                String = jclass("java.lang.String")
                Integer = jclass("java.lang.Integer")
                Boolean = jclass("java.lang.Boolean")
                try:
                    m = dexCls.getDeclaredMethod("registerItem", String, Integer.TYPE, Integer.TYPE, Boolean.TYPE, Integer.TYPE, Integer.TYPE)
                    handleId = int(m.invoke(None, str(text), Integer(int(oid)), Integer(int(icon_res)), bool(insert_at_top), Integer(int(position_before)), Integer(int(position_after))))
                except Exception:
                    m = dexCls.getDeclaredMethod("registerItem", String, Integer.TYPE, Integer.TYPE, Boolean.TYPE)
                    handleId = int(m.invoke(None, str(text), Integer(int(oid)), Integer(int(icon_res)), bool(insert_at_top)))
                handle = {'dex_handle': handleId, 'option_id': oid, 'text': text}
                i(f"[message_menu] item registered via DEX: '{text}' id={oid} handle={handleId}")
                return handle
            except Exception as ex:
                e(f"[message_menu] DEX register failed, using fallback: {ex}")
                import traceback
                e(traceback.format_exc()[:500])
        handle = {'option_id': oid}
        i(f"[message_menu] item registered: '{text}' id={oid}")
        return handle

    def removeItem(self, handle):
        try:
            dexCls = dexRegistry()
            if dexCls and isinstance(handle, dict) and 'dex_handle' in handle:
                try:
                    ok = dexCls.getDeclaredMethod("unregisterItem", jclass("java.lang.Integer").TYPE).invoke(None, int(handle['dex_handle']))
                    if not ok:
                        e("[message_menu] DEX unregisterItem returned false, keeping condition guard")
                        return
                    i("[message_menu] item unregistered via DEX")
                except Exception as ex:
                    e(f"[message_menu] DEX unregister failed, keeping condition guard: {ex}")
                    return
            oid = handle.get('option_id') if isinstance(handle, dict) else None
            if oid in self.callbacks:
                del self.callbacks[oid]
        except Exception as ex:
            e(f"[message_menu] unregister_item failed: {ex}")

    def removeHooks(self, plugin: BasePlugin):
        for attr, methodName in (("unhookFill", "fillMessageMenu"), ("unhookProcess", "processSelectedOption")):
            try:
                handle = getattr(self, attr)
                if handle:
                    plugin.unhook_method(handle)
                    setattr(self, attr, None)
                    i(f"[message_menu] {methodName} hook removed")
            except Exception as ex:
                e(f"[message_menu] remove hook failed: {ex}")
                pass

        self.callbacks.clear()
        dexCls = dexRegistry()
        if dexCls:
            try:
                dexCls.getDeclaredMethod("clear").invoke(None)
            except Exception as ex:
                e(f"[message_menu] dex registry clear failed: {ex}")
                pass
        i("[message_menu] hooks cleaned up")


class FillMenuHook:
    def __init__(self, registry: MenuRegistry):
        self.registry = registry

    def after_hooked_method(self, param):
        try:
            primary = param.args[0]
            if primary is None:
                return
            self.registry.lastMessage = primary
            icons = param.args[1]
            items = param.args[2]
            options = param.args[3]

            injectorCls = dexClasses()[1]
            dexReg = dexRegistry()
            if not injectorCls or not dexReg:
                e("[message_menu] DEX not loaded, cannot inject menu")
                return
            allowedIds = []
            optionIds = dexReg.getDeclaredMethod("getEnabledItemOptionIds").invoke(None)
            for oid in optionIds:
                oid = int(oid)
                cb = self.registry.callbacks.get(oid)
                if cb is None:
                    continue
                cond = cb.get('condition')
                if cond and callable(cond):
                    try:
                        try:
                            if not cond(primary, param.thisObject):
                                continue
                        except TypeError:
                            if not cond(primary):
                                continue
                    except Exception:
                        continue
                allowedIds.append(oid)
            Array = jclass("java.lang.reflect.Array")
            intArr = Array.newInstance(jclass("java.lang.Integer").TYPE, len(allowedIds))
            for idx, oid in enumerate(allowedIds):
                Array.setInt(intArr, idx, oid)
            List = jclass("java.util.List")
            injectorCls.getDeclaredMethod("injectMenuItems", List, List, List, intArr.getClass()).invoke(None, icons, items, options, intArr)
        except Exception as ex:
            e(f"[message_menu] inject menu items failed: {ex}")
            pass


class SelectOptionHook:
    def __init__(self, registry: MenuRegistry):
        self.registry = registry

    def before_hooked_method(self, param):
        try:
            option = param.args[0]
            try:
                optVal = int(option)
            except Exception:
                try:
                    optVal = option.intValue()
                except Exception:
                    return

            cb = self.registry.callbacks.get(optVal)
            if cb and callable(cb.get('on_click')):
                try:
                    chatActivity = param.thisObject
                    message = getattr(chatActivity, 'selectedObject', None)
                    if message is None:
                        message = getattr(self.registry, 'lastMessage', None)
                    try:
                        chatActivity.closeMenu()
                    except Exception as ex:
                        d(f"[message_menu] close menu failed: {ex}")
                        pass
                    d(f"[message_menu] option {optVal} clicked (DEX)")
                    cb['on_click'](chatActivity, message)
                    param.setResult(None)
                except Exception as ex:
                    e(f"[message_menu] option click error: {ex}")
                finally:
                    return
        except Exception as ex:
            e(f"[message_menu] option click hook failed: {ex}")
            pass


messageMenuRegistry = MenuRegistry()


def ensureMenuHooks(plugin: BasePlugin):
    messageMenuRegistry.installHooks(plugin)


def cleanupMenuHooks(plugin: BasePlugin):
    messageMenuRegistry.removeHooks(plugin)


class MessageMenu:
    def registerItem(self, *, text: str, option_id: int, icon_res: int = RTg.drawable.msg_message_s, condition_predicate=None, on_click=None, insert_at_top: bool = False, position_before: int = -1, position_after: int = -1):
        try:
            return messageMenuRegistry.addItem(
                text=text,
                option_id=option_id,
                icon_res=icon_res,
                condition_predicate=condition_predicate,
                on_click=on_click,
                insert_at_top=insert_at_top,
                position_before=position_before,
                position_after=position_after,
            )
        except Exception as ex:
            e(f"[message_menu] register_message_menu_item error: {ex}")
            return None

    def unregisterItem(self, handle):
        try:
            if handle:
                messageMenuRegistry.removeItem(handle)
        except Exception as ex:
            e(f"[message_menu] unregister_message_menu_item error: {ex}")


utilities = MessageMenu()
