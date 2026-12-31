package com.quanta.chats.sendpreview;

import com.quanta.core.QuantaClient;
import com.quanta.core.QuantaLog;
import com.quanta.core.QuantaStrings;

import android.content.Context;
import android.view.View;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;

public class QuantaEditFileName {
    private static final String TAG = "QuantaEditFileName";

    private static Object getField(Object obj, String name) {
        Class<?> c = obj.getClass();
        while (c != null) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(obj);
            } catch (NoSuchFieldException ignored) {
            } catch (Exception e) {
                com.quanta.core.QuantaLog.e("QuantaEditFileName", "getField: caught Exception", e);
                return null;
            }
            c = c.getSuperclass();
        }
        QuantaLog.i(TAG, "[edit-file-name] field absent class=" + obj.getClass().getName() + " name=" + name);
        return null;
    }

    private static Object call(Object obj, String name, Class<?>[] types, Object[] args) {
        try {
            Method m = obj.getClass().getMethod(name, types);
            m.setAccessible(true);
            return m.invoke(obj, args);
        } catch (Exception e) {
            com.quanta.core.QuantaLog.e("QuantaEditFileName", "call: caught Exception", e);
            return null;
        }
    }

    private static int getDrawableId(String name) {
        try {
            Class<?> rDrawable = Class.forName("org.telegram.messenger.R$drawable");
            Field f = rDrawable.getField(name);
            return f.getInt(null);
        } catch (Exception e) {
            com.quanta.core.QuantaLog.e("QuantaEditFileName", "getDrawableId: caught Exception", e);
            return 0;
        }
    }

    public static void onSetItemOptions(Object preview, Object options) {
        try {
            if (preview == null || options == null) return;
            if (!hasDocumentSelected(preview)) return;

            int iconId = getDrawableId("msg_edit");
            final Object previewRef = preview;
            Runnable action = new Runnable() {
                @Override
                public void run() {
                    onEditFilenameClick(previewRef);
                }
            };

            if (iconId > 0) {
                call(options, "add", new Class[]{int.class, CharSequence.class, Runnable.class},
                        new Object[]{iconId, com.quanta.core.QuantaStrings.getString(com.quanta.core.QuantaStrings.EDIT_FILE_NAME, "Edit File Name"), action});
            } else {
                call(options, "add", new Class[]{CharSequence.class, Runnable.class},
                        new Object[]{com.quanta.core.QuantaStrings.getString(com.quanta.core.QuantaStrings.EDIT_FILE_NAME, "Edit File Name"), action});
            }
        } catch (Exception e) {
            QuantaLog.w(TAG, "onSetItemOptions failed", e);
        }
    }

    private static ArrayList<?> getSelectedFilesOrder(Object preview) {
        try {
            Object chatAttachAlert = getOuterInstance(preview, "org.telegram.ui.Components.ChatAttachAlert");
            if (chatAttachAlert == null) return null;
            Object currentLayout = getField(chatAttachAlert, "currentAttachLayout");
            if (currentLayout == null) return null;
            Class<?> docLayoutClass = Class.forName("org.telegram.ui.Components.ChatAttachAlertDocumentLayout");
            if (docLayoutClass.isInstance(currentLayout)) {
                Object selectedFiles = getField(currentLayout, "selectedFilesOrder");
                if (selectedFiles instanceof ArrayList) {
                    return (ArrayList<?>) selectedFiles;
                }
            }
        } catch (Exception e) {
            QuantaLog.w(TAG, "getSelectedFilesOrder failed", e);
        }
        return null;
    }

    private static boolean hasDocumentSelected(Object preview) {
        ArrayList<?> selectedFiles = getSelectedFilesOrder(preview);
        return selectedFiles != null && !selectedFiles.isEmpty();
    }

    private static Object getOuterInstance(Object inner, String outerClassName) {
        try {
            Class<?> innerClass = inner.getClass();
            Class<?> outerClass = Class.forName(outerClassName);
            Class<?> c = innerClass;
            while (c != null) {
                for (Field f : c.getDeclaredFields()) {
                    if (f.getName().equals("this$0") && outerClass.isAssignableFrom(f.getType())) {
                        f.setAccessible(true);
                        return f.get(inner);
                    }
                }
                c = c.getSuperclass();
            }
        } catch (Exception e) {
            QuantaLog.w(TAG, "getOuterInstance failed", e);
        }
        return null;
    }

    private static void onEditFilenameClick(Object preview) {
        try {
            try {
                call(preview, "dismiss", new Class[0], new Object[0]);
            } catch (Exception ignored) {
                com.quanta.core.QuantaLog.e("QuantaEditFileName", "onEditFilenameClick: caught Exception", ignored);}

            String filePath = getFirstDocumentPath(preview);
            if (filePath == null) return;

            String filename = new File(filePath).getName();
            showRenameDialog(preview, filePath, filename);
        } catch (Exception e) {
            QuantaLog.w(TAG, "onEditFilenameClick failed", e);
        }
    }

    private static String getFirstDocumentPath(Object preview) {
        ArrayList<?> list = getSelectedFilesOrder(preview);
        if (list != null && !list.isEmpty() && list.get(0) instanceof String) {
            return (String) list.get(0);
        }
        return null;
    }

    private static void showRenameDialog(Object preview, String filePath, String currentName) {
        try {
            Object alert = getOuterInstance(preview, "org.telegram.ui.Components.ChatAttachAlert");
            Context context = null;
            try {
                if (alert != null) {
                    Object ctx = call(alert, "getContext", new Class[0], new Object[0]);
                    if (ctx instanceof Context) context = (Context) ctx;
                }
            } catch (Exception ignored) {
                com.quanta.core.QuantaLog.e("QuantaEditFileName", "showRenameDialog: caught Exception", ignored);}
            if (context == null) {
                try {
                    Object ctx = call(preview, "getContext", new Class[0], new Object[0]);
                    if (ctx instanceof Context) context = (Context) ctx;
                } catch (Exception ignored) {
                    com.quanta.core.QuantaLog.e("QuantaEditFileName", "showRenameDialog: caught Exception", ignored);}
            }
            if (context == null) return;

            final String pathRef = filePath;
            final Object previewRef = preview;

            Class<?> builderClass = Class.forName("org.telegram.ui.ActionBar.AlertDialog$Builder");
            Object builder = null;
            try {
                Class<?> resourcesProviderClass = Class.forName("org.telegram.ui.ActionBar.Theme$ResourcesProvider");
                Object resourcesProvider = null;
                try {
                    if (alert != null) {
                        Object rp = getField(alert, "resourcesProvider");
                        if (rp != null && resourcesProviderClass.isInstance(rp)) {
                            resourcesProvider = rp;
                        }
                    }
                } catch (Exception ignored) {
                    com.quanta.core.QuantaLog.e("QuantaEditFileName", "showRenameDialog: caught Exception", ignored);}
                if (resourcesProvider != null) {
                    builder = builderClass.getConstructor(Context.class, resourcesProviderClass).newInstance(context, resourcesProvider);
                } else {
                    builder = builderClass.getConstructor(Context.class).newInstance(context);
                }
            } catch (Exception e) {
                com.quanta.core.QuantaLog.e("QuantaEditFileName", "showRenameDialog: caught Exception", e);
                builder = builderClass.getConstructor(Context.class).newInstance(context);
            }

            Method setTitle = builderClass.getMethod("setTitle", CharSequence.class);
            setTitle.invoke(builder, com.quanta.core.QuantaStrings.getString(com.quanta.core.QuantaStrings.EDIT_FILE_NAME, "Edit File Name"));

            Class<?> editTextBoldCursorClass = Class.forName("org.telegram.ui.Components.EditTextBoldCursor");
            Object editText = editTextBoldCursorClass.getConstructor(Context.class).newInstance(context);

            call(editText, "setTextSize", new Class[]{int.class, float.class}, new Object[]{2, 18.0f});
            call(editText, "setSingleLine", new Class[]{boolean.class}, new Object[]{true});
            call(editText, "setFocusable", new Class[]{boolean.class}, new Object[]{true});

            try {
                Class<?> themeClass = Class.forName("org.telegram.ui.ActionBar.Theme");
                Method getColor = themeClass.getMethod("getColor", int.class);
                int dialogTextBlack = (int) getColor.invoke(null, themeClass.getField("key_dialogTextBlack").getInt(null));
                int inputField = (int) getColor.invoke(null, themeClass.getField("key_windowBackgroundWhiteInputField").getInt(null));
                int inputFieldActivated = (int) getColor.invoke(null, themeClass.getField("key_windowBackgroundWhiteInputFieldActivated").getInt(null));
                int redRegular = (int) getColor.invoke(null, themeClass.getField("key_text_RedRegular").getInt(null));
                int blueHeader = (int) getColor.invoke(null, themeClass.getField("key_windowBackgroundWhiteBlueHeader").getInt(null));

                call(editText, "setTextColor", new Class[]{int.class}, new Object[]{dialogTextBlack});
                call(editText, "setCursorColor", new Class[]{int.class}, new Object[]{inputFieldActivated});
                call(editText, "setHintText", new Class[]{CharSequence.class}, new Object[]{com.quanta.core.QuantaStrings.getString(com.quanta.core.QuantaStrings.FILE_NAME_HINT, "File Name")});
                call(editText, "setHeaderHintColor", new Class[]{int.class}, new Object[]{blueHeader});
                call(editText, "setTransformHintToHeader", new Class[]{boolean.class}, new Object[]{true});
                call(editText, "setLineColors", new Class[]{int.class, int.class, int.class}, new Object[]{inputField, inputFieldActivated, redRegular});
                call(editText, "setBackground", new Class[]{android.graphics.drawable.Drawable.class}, new Object[]{null});
                call(editText, "setPadding", new Class[]{int.class, int.class, int.class, int.class}, new Object[]{0, 0, 0, 0});
            } catch (Exception ignored) {
                com.quanta.core.QuantaLog.e("QuantaEditFileName", "showRenameDialog: caught Exception", ignored);}

            Method setText = editText.getClass().getMethod("setText", CharSequence.class);
            setText.invoke(editText, currentName);

            Object text = call(editText, "getText", new Class[0], new Object[0]);
            if (text != null) {
                Integer len = (Integer) call(text, "length", new Class[0], new Object[0]);
                if (len != null) {
                    call(editText, "setSelection", new Class[]{int.class, int.class}, new Object[]{0, len});
                }
            }

            Method setView = builderClass.getMethod("setView", View.class);
            Object containerView = null;
            try {
                Class<?> frameLayoutClass = Class.forName("android.widget.FrameLayout");
                containerView = frameLayoutClass.getConstructor(Context.class).newInstance(context);
                Class<?> layoutHelperClass = Class.forName("org.telegram.ui.Components.LayoutHelper");
                Method createFrame = layoutHelperClass.getMethod("createFrame",
                    int.class, float.class, int.class, float.class, float.class, float.class, float.class);
                Object lp = createFrame.invoke(null, -1, 64.0f, 1, 24.0f, 0.0f, 24.0f, 0.0f);
                Method addView = frameLayoutClass.getMethod("addView", View.class, android.view.ViewGroup.LayoutParams.class);
                addView.invoke(containerView, editText, lp);
            } catch (Exception e) {
                QuantaLog.w(TAG, "container failed", e);
            }
            if (containerView != null) {
                setView.invoke(builder, containerView);
            } else {
                setView.invoke(builder, editText);
            }

            try {
                Class<?> androidUtilitiesClass = Class.forName("org.telegram.messenger.AndroidUtilities");
                Method dpMethod = androidUtilitiesClass.getMethod("dp", float.class);
                int dp292 = (int) dpMethod.invoke(null, 292.0f);
                Method setWidth = builderClass.getMethod("setWidth", int.class);
                setWidth.invoke(builder, dp292);
            } catch (Exception ignored) {
                com.quanta.core.QuantaLog.e("QuantaEditFileName", "showRenameDialog: caught Exception", ignored);}

            final Object editTextRef = editText;

            Class<?> onClickListenerClass = Class.forName("org.telegram.ui.ActionBar.AlertDialog$OnButtonClickListener");
            Object positiveListener = java.lang.reflect.Proxy.newProxyInstance(
                onClickListenerClass.getClassLoader(),
                new Class[]{onClickListenerClass},
                new java.lang.reflect.InvocationHandler() {
                    @Override
                    public Object invoke(Object proxy, Method method, Object[] args) {
                        Object objectResult = com.quanta.core.QuantaClient.proxyObjectMethod(proxy, method, args);
                        if (objectResult != com.quanta.core.QuantaClient.proxyUnhandled) return objectResult;
                        try {
                            Method getText = editTextRef.getClass().getMethod("getText");
                            Object text = getText.invoke(editTextRef);
                            String newName = text.toString().trim();
                            if (!newName.isEmpty() && !newName.equals(currentName)) {
                                applyFilenameChange(previewRef, pathRef, newName);
                            }
                        } catch (Exception ignored) {
                            com.quanta.core.QuantaLog.e("QuantaEditFileName", "invoke: caught Exception", ignored);}
                        return com.quanta.core.QuantaClient.proxyDefault(method);
                    }
                });

            Method setPositiveButton = builderClass.getMethod("setPositiveButton", CharSequence.class, onClickListenerClass);
            setPositiveButton.invoke(builder, com.quanta.core.QuantaStrings.getString(com.quanta.core.QuantaStrings.SAVE, "Save"), positiveListener);
            Method setNegativeButton = builderClass.getMethod("setNegativeButton", CharSequence.class, onClickListenerClass);
            setNegativeButton.invoke(builder, com.quanta.core.QuantaStrings.getString(com.quanta.core.QuantaStrings.CANCEL, "Cancel"), null);

            Method create = builderClass.getMethod("create");
            Object dialog = create.invoke(builder);
            Method show = dialog.getClass().getMethod("show");
            show.invoke(dialog);
        } catch (Exception e) {
            QuantaLog.w(TAG, "showRenameDialog failed", e);
        }
    }

    private static void applyFilenameChange(Object preview, String oldPath, String newName) {
        try {
            File oldFile = new File(oldPath);
            File parent = oldFile.getParentFile();
            if (parent == null) return;
            File newFile = new File(parent, newName);

            Files.move(oldFile.toPath(), newFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
            String newPath = newFile.getAbsolutePath();

            Object chatAttachAlert = getOuterInstance(preview, "org.telegram.ui.Components.ChatAttachAlert");
            if (chatAttachAlert == null) return;

            Object currentLayout = getField(chatAttachAlert, "currentAttachLayout");
            if (currentLayout == null) return;

            Class<?> docLayoutClass = Class.forName("org.telegram.ui.Components.ChatAttachAlertDocumentLayout");
            if (!docLayoutClass.isInstance(currentLayout)) return;

            Object selectedFilesOrder = getField(currentLayout, "selectedFilesOrder");
            if (selectedFilesOrder instanceof ArrayList) {
                ArrayList list = (ArrayList) selectedFilesOrder;
                int idx = list.indexOf(oldPath);
                if (idx >= 0) {
                    list.set(idx, newPath);
                }
            }

            Object selectedFiles = getField(currentLayout, "selectedFiles");
            if (selectedFiles instanceof HashMap) {
                HashMap map = (HashMap) selectedFiles;
                Object item = map.remove(oldPath);
                if (item != null) {
                    map.put(newPath, item);
                    setField(item, "file", newFile);
                    setField(item, "title", newName);
                }
            }

            Object listAdapter = getField(currentLayout, "listAdapter");
            if (listAdapter != null) {
                try {
                    call(listAdapter, "notifyDataSetChanged", new Class[0], new Object[0]);
                } catch (Exception ignored) {
                    com.quanta.core.QuantaLog.e("QuantaEditFileName", "applyFilenameChange: caught Exception", ignored);}
            }
        } catch (Exception e) {
            QuantaLog.w(TAG, "applyFilenameChange failed", e);
        }
    }

    private static void setField(Object obj, String name, Object value) {
        Class<?> c = obj.getClass();
        while (c != null) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                f.set(obj, value);
                return;
            } catch (NoSuchFieldException ignored) {
            } catch (Exception e) {
                com.quanta.core.QuantaLog.e("QuantaEditFileName", "setField: caught Exception", e);
                return;
            }
            c = c.getSuperclass();
        }
        QuantaLog.i(TAG, "[edit-file-name] field absent class=" + obj.getClass().getName() + " name=" + name);
    }
}
