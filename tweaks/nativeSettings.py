from core import const
from core.dexloader import isReady, loadClass, onDexReady
from core.javaClient import type as javaType
from core.killswitch import clientPackage
from core.qlog import e, i
from core.utils import assetBase64

def quantaIconBase64():
    return assetBase64("quantaIcon.svg")


def quantaChevronBase64():
    return assetBase64("quantaBackChevron.svg")


_waiting = False


def waitThenOpen(alias):
    global _waiting
    if _waiting:
        i("[native_settings] tap dex-not-ready already waiting")
        return
    _waiting = True
    onDexReady("nativeSettings", alias or "", timeout=60)


def clearWaiting():
    global _waiting
    _waiting = False


CLIENT_NAMES = {"com.radolyn.ayugram": "AyuGram", "org.telegram.messenger": "AyuGram",
                "org.telegram.messenger.web": "AyuGram",
                "com.exteragram.messenger": "exteraGram", "com.exteraless.app": "exteraLess"}


def clientName(pkg):
    return CLIENT_NAMES.get(pkg, "unknown")


def openNativeSettings(fragment=None, alias=None):
    try:
        if fragment is None:
            from client_utils import get_last_fragment
            fragment = get_last_fragment()
        if fragment is None:
            e("[native_settings] gate decision=blocked reason=no_fragment")
            return False
        pkg = clientPackage()
        appLoader = fragment.getClass().getClassLoader()
        try:
            appLoader.loadClass(
                "com.exteragram.messenger.preferences.BasePreferencesActivity")
            basePresent = True
        except Exception:
            basePresent = False
        i(f"[native_settings] gate decision=allow package={pkg} "
          f"client={clientName(pkg)} basePreferences={basePresent} "
          f"alias={alias or ''}")
        if not isReady(const.dex):
            i("[native_settings] tap dex-not-ready bulletin+ensure")
            try:
                from ui.bulletin import BulletinHelper
                from core.utils import getString
                BulletinHelper.show_info(getString("dex_setup_title", "Setting up Quanta"))
            except Exception as ex:
                e(f"[native_settings] dex bulletin failed: {ex}")
            try:
                from core.sheets import ensureDexWithSheet
                from android_utils import run_on_ui_thread
                import threading
                threading.Thread(target=ensureDexWithSheet, daemon=True).start()
            except Exception as ex:
                e(f"[native_settings] dex ensure failed: {ex}")
            waitThenOpen(alias)
            return True
        cls = loadClass("settings.dex", "com.quanta.settings.QuantaNativeSettings", appLoader)
        if alias:
            cls.getMethod(
                "open",
                javaType("java.lang.Object"),
                javaType("java.lang.String"),
            ).invoke(None, fragment, str(alias))
        else:
            cls.getMethod("open", javaType("java.lang.Object")).invoke(None, fragment)
        i(f"[native_settings] opened package={pkg} client={clientName(pkg)}")
        return True
    except Exception as ex:
        e(f"[native_settings] open failed: {ex}")
        return False
