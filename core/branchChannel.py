import json

from core.javaClient import javaCall
from core.sheets import iconFields

reinvokeCallbacks = {}
reinvokeCounter = 0


def previewBranchPrompt():
    javaCall("com.quanta.core.QuantaServerConfig$Branch", "previewBranchPrompt", ("java.lang.String",),
         json.dumps(iconFields()))


def handleInstall(path, reinvoke):
    global reinvokeCounter
    reinvokeCounter += 1
    token = f"branch{reinvokeCounter}"
    reinvokeCallbacks[token] = reinvoke
    try:
        handled = bool(javaCall("com.quanta.core.QuantaServerConfig$Branch", "handleInstall",
                            ("java.lang.String", "java.lang.String",
                             "java.lang.String"),
                            str(path), token, json.dumps(iconFields())))
    except Exception:
        reinvokeCallbacks.pop(token, None)
        raise
    if not handled:
        reinvokeCallbacks.pop(token, None)
    return handled


def reinvokeAction(token, action):
    reinvoke = reinvokeCallbacks.pop(str(token), None)
    if reinvoke is not None and str(action) == "run":
        reinvoke()


def clear():
    count = len(reinvokeCallbacks)
    reinvokeCallbacks.clear()
    from core.qlog import i
    i(f"[memory] branch reinvoke callbacks cleared count={count}")
