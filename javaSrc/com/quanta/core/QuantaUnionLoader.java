package com.quanta.core;

import com.quanta.others.QuantaBackup;
import com.quanta.others.QuantaCloud;
import com.quanta.others.QuantaDebug;
import com.quanta.permissions.QuantaPermissions;
public class QuantaUnionLoader extends ClassLoader {

    private final String[] names;
    private final ClassLoader appLoader;
    private final ClassLoader[] delegates;

    public QuantaUnionLoader(ClassLoader parent, String[] names, ClassLoader appLoader) {
        super(parent);
        this.names = names;
        this.appLoader = appLoader;
        this.delegates = new ClassLoader[names.length];
    }

    private int route(String name) {
        String root = name.split("\\$")[0];
        if (name.startsWith("com.quanta.settings.")
                || root.equals("com.quanta.others.QuantaPresets")) {
            return 0;
        }
        if (name.startsWith("com.quanta.preview.")) {
            return 2;
        }
        if (name.startsWith("com.quanta.chats.menu.")
                || name.startsWith("com.quanta.chats.gif.")) {
            return 3;
        }
        if (name.startsWith("com.quanta.chats.bookmarks.")
                || name.startsWith("com.quanta.general.privacy.")) {
            return 4;
        }
        if (name.startsWith("com.quanta.appearance.folders.")) {
            return 5;
        }
        if (name.startsWith("com.quanta.permissions.gates.")) {
            return 7;
        }
        if (name.startsWith("com.quanta.permissions.QuantaPermissions")) {
            return 8;
        }
        if (name.startsWith("com.quanta.others.plugins.")) {
            return 6;
        }
        if (root.equals("com.quanta.core.QuantaHookEngine")
                || root.equals("com.quanta.core.QuantaPerf")
                || root.equals("com.quanta.core.QuantaStrings")
                || root.startsWith("com.quanta.core.Strings")
                || root.equals("com.quanta.chats.QuantaContextMenu")
                || root.equals("com.quanta.chats.QuantaSelectionMenu")
                || root.equals("com.quanta.appearance.QuantaHiddenFolders")) {
            return 9;
        }
        if (root.equals("com.quanta.others.QuantaCloud")
                || root.equals("com.quanta.others.QuantaDebug")
                || root.equals("com.quanta.others.QuantaBackup")) {
            return 10;
        }
        if (!name.startsWith("com.quanta.") || name.startsWith("com.quanta.hooks.")
                || name.startsWith("com.quanta.core.")) {
            return -1;
        }
        return 1;
    }

    private ClassLoader delegate(int index) throws ClassNotFoundException {
        synchronized (delegates) {
            if (delegates[index] == null) {
                try {
                    delegates[index] = QuantaDexLoader.preloadDex(names[index], appLoader);
                } catch (Exception ex) {
                    throw new ClassNotFoundException(names[index], ex);
                }
            }
            return delegates[index];
        }
    }

    @Override
    protected Class<?> findClass(String name) throws ClassNotFoundException {
        int routed = route(name);
        if (routed < 0) {
            throw new ClassNotFoundException(name);
        }
        try {
            return delegate(routed).loadClass(name);
        } catch (ClassNotFoundException ignored) {
        }
        for (int i = 0; i < delegates.length; i++) {
            if (i == routed || delegates[i] == null) {
                continue;
            }
            try {
                return delegates[i].loadClass(name);
            } catch (ClassNotFoundException ignored) {
            }
        }
        throw new ClassNotFoundException(name);
    }
}
