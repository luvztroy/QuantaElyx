from core.qlog import i, e

rowGateMap = {
    "disable_link_preview_exclude_pattern": "disable_link_preview",
}

neverHidePrefixes = ("perm_level_",)

pageMethods = [
    "create_settings",
    "generalSettings",
    "appearanceSettings",
    "chatsSettings",
    "createOthersSettings",
    "othersSettings",
    "languageSettings",
    "pinnedReactionsSettings",
    "debugPage",
    "cloudBackupPage",
    "pluginPermissionsPicker",
    "pluginPermissionsSettingsPage",
]


def dropReason(key):
    try:
        from core.flags import stateReason
        return stateReason(key)
    except Exception:
        return "killed"


def camelToSnake(name):
    try:
        import re
        s = re.sub(r"([A-Z]+)([A-Z][a-z])", r"\1_\2", name)
        s = re.sub(r"([a-z0-9])([A-Z])", r"\1_\2", s)
        return s.lower()
    except Exception:
        return str(name).lower()


def deriveFragmentKey(fn):
    try:
        name = getattr(fn, "__name__", None)
        if isinstance(name, str) and name and name != "<lambda>":
            return camelToSnake(name)
    except Exception:
        pass
    return None


def customSwitchChildIdMap():
    try:
        from tweaks.customSwitch import customSwitchChildMeta
        childIdMap = {}
        for childKey in customSwitchChildMeta:
            try:
                childIdMap[hash(childKey) & 0x7FFFFFFF] = childKey
            except Exception:
                pass
        return childIdMap
    except Exception:
        return {}


def _attrStr(row, name):
    try:
        value = getattr(row, name, None)
    except Exception:
        return None
    return value if isinstance(value, str) and value else None


def _supportKey(row):
    try:
        item = getattr(row, "item", None)
        if item is not None:
            itemId = getattr(item, "id", None)
            if itemId is not None:
                if itemId == (hash("support_boosty") & 0x7FFFFFFF):
                    return "support_boosty"
                if itemId == (hash("support_tonkeeper") & 0x7FFFFFFF):
                    return "support_tonkeeper"
                if itemId == (hash("support_buymeacoffee") & 0x7FFFFFFF):
                    return "support_buymeacoffee"
        icon = getattr(row, "icon", None)
        if icon == "boosty_icon":
            return "support_boosty"
        if icon == "keeper_icon":
            return "support_tonkeeper"
    except Exception:
        pass
    return None


def deriveRowKey(pageSnake, row, index, childIdMap):
    if type(row).__name__ in ("Header", "Divider"):
        return None, False
    for attr in ("key", "esKey", "link_alias"):
        value = _attrStr(row, attr)
        if value:
            return value, False
    try:
        item = getattr(row, "item", None)
        itemId = getattr(item, "id", None) if item is not None else None
        if itemId is not None and itemId in childIdMap:
            return childIdMap[itemId], False
    except Exception:
        pass
    supportKey = _supportKey(row)
    if supportKey:
        return supportKey, True
    try:
        frag = getattr(row, "create_sub_fragment", None)
        if frag is not None:
            fragKey = deriveFragmentKey(frag)
            if fragKey:
                return fragKey, True
    except Exception:
        pass
    return None, False


def registerPageRows(pageName, rows):
    try:
        from core.flags import recordKey
    except Exception:
        return
    childIdMap = customSwitchChildIdMap()
    pageSnake = camelToSnake(pageName)
    for index, row in enumerate(rows):
        if row is None:
            continue
        key, setKey = deriveRowKey(pageSnake, row, index, childIdMap)
        if key is None:
            continue
        if setKey:
            try:
                row.key = key
            except Exception:
                pass
        recordKey(key)


def enumeratePageKeys(plugin):
    for name in pageMethods:
        try:
            method = getattr(plugin, name, None)
            if method is not None:
                rows = method()
                if isinstance(rows, list):
                    registerPageRows(name, rows)
        except Exception:
            pass
    try:
        fragKey = deriveFragmentKey(getattr(plugin, "debugPage", None))
        if fragKey:
            from core.flags import recordKey
            recordKey(fragKey)
    except Exception as ex:
        e(f"[settings_filter] page key enumeration failed: {ex}")
    try:
        from quanta.permissions import MASTER_KEY
        if MASTER_KEY:
            from core.flags import recordKey
            recordKey(MASTER_KEY)
    except Exception:
        pass


def _hidden(plugin, key):
    try:
        if key.startswith(neverHidePrefixes):
            return False
        if not plugin.serverEnabled(key):
            i(f"[flags] hiding row {key} ({dropReason(key)})")
            return True
    except Exception:
        pass
    return False


def filterSettingsRows(plugin, rows):
    try:
        from tweaks.customSwitch import customSwitchChildMeta
        childIdMap = customSwitchChildIdMap()
        out = []
        for row in rows:
            if row is None:
                out.append(row)
                continue
            key = getattr(row, "key", None)
            if key is None:
                key = getattr(row, "esKey", None)
            if isinstance(key, str):
                if _hidden(plugin, rowGateMap.get(key, key)):
                    continue
                out.append(row)
                continue
            if key is not None:
                out.append(row)
                continue
            item = getattr(row, "item", None)
            if item is not None:
                try:
                    itemId = item.id
                except Exception:
                    itemId = None
                childKey = childIdMap.get(itemId) if itemId is not None else None
                if childKey is not None:
                    parentKey = customSwitchChildMeta[childKey][2]
                    if _hidden(plugin, childKey):
                        continue
                    if parentKey and _hidden(plugin, parentKey):
                        continue
                    out.append(row)
                    continue
            linkAlias = getattr(row, "link_alias", None)
            if isinstance(linkAlias, str) and linkAlias:
                if _hidden(plugin, linkAlias):
                    continue
            out.append(row)
        return dropOrphanHeadersDividers(out)
    except Exception as ex:
        e(f"[settings_filter] filter failed: {ex}")
        return rows


def _rowKind(row):
    if row is None:
        return "none"
    name = type(row).__name__
    if name in ("Header", "Divider"):
        return name.lower()
    return "content"


def _dividerText(row):
    try:
        return getattr(row, "text", None)
    except Exception:
        return None


def dropOrphanHeadersDividers(rows):
    groups = []
    current = []
    currentIsSeparator = False
    for row in rows:
        kind = _rowKind(row)
        if kind == "header":
            groups.append((current, currentIsSeparator))
            current = [row]
            currentIsSeparator = False
        elif kind == "divider" and not _dividerText(row):
            groups.append((current, currentIsSeparator))
            current = [row]
            currentIsSeparator = True
        else:
            if currentIsSeparator:
                groups.append((current, True))
                current = []
                currentIsSeparator = False
            current.append(row)
    groups.append((current, currentIsSeparator))
    kept = []
    for group, isSeparator in groups:
        if isSeparator:
            kept.append(None)
            continue
        hasContent = any(_rowKind(r) == "content" for r in group)
        kept.append(group if hasContent else None)
    out = []
    for idx, group in enumerate(kept):
        if group is None:
            continue
        if isinstance(group, list):
            while group and _rowKind(group[0]) == "divider":
                group = group[1:]
            out.extend(group)
        else:
            out.append(group)
        if idx + 1 < len(kept) and kept[idx + 1] is None:
            nxt = next((g for g in kept[idx + 1:] if g is not None), None)
            if nxt is not None:
                for g, isSep in groups:
                    if isSep and g:
                        out.append(g[0])
                        break
    return out


def _wrapPage(orig, pageName):
    def wrapper(self, *args, **kwargs):
        rows = orig(self, *args, **kwargs)
        if not isinstance(rows, list):
            return rows
        registerPageRows(pageName, rows)
        try:
            from core.flags import fetchAsync
            fetchAsync()
        except Exception:
            pass
        return filterSettingsRows(self, rows)
    wrapper.__name__ = getattr(orig, "__name__", pageName)
    wrapper.__qualname__ = getattr(orig, "__qualname__", wrapper.__name__)
    wrapper.settingsFilterWrapped = True
    return wrapper


def installSettingsFilter(plugin):
    try:
        if getattr(plugin, "settingsFilterInstalled", False):
            return
        plugin.settingsFilterInstalled = True
        enumeratePageKeys(plugin)
        for name in pageMethods:
            for klass in type(plugin).__mro__:
                if name in klass.__dict__:
                    original = klass.__dict__[name]
                    if getattr(original, "settingsFilterWrapped", False):
                        break
                    setattr(klass, name, _wrapPage(original, name))
                    break
    except Exception as ex:
        e(f"[settings_filter] install failed: {ex}")
