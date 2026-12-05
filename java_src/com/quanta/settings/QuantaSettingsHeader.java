package com.quanta.settings;

import android.content.Context;
import android.graphics.Typeface;
import android.text.Html;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import com.quanta.core.QuantaStrings;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

public class QuantaSettingsHeader {


    private static View cachedHeader = null;
    private static View cachedFooter = null;
    private static String cachedVersion = null;
    private static int cachedMonth = -1;
    private static Runnable iconClickRunnable = null;

    private static int currentMonth() {
        try {
            return java.util.Calendar.getInstance().get(java.util.Calendar.MONTH);
        } catch (Throwable ignored) {
            return -1;
        }
    }

    public static void setIconClickRunnable(Runnable r) {
        iconClickRunnable = r;
    }

    private static void detachFromParent(View v) {
        try {
            Object parent = v.getParent();
            if (parent instanceof android.view.ViewGroup) {
                ((android.view.ViewGroup) parent).removeView(v);
            }
        } catch (Throwable ignored) {}
    }

    private static int getThemeKey(String name) {
        try {
            Class<?> themeClass = Class.forName("org.telegram.ui.ActionBar.Theme");
            Field f = themeClass.getField(name);
            return f.getInt(null);
        } catch (Throwable t) {
            return 0;
        }
    }

    private static int getThemeColor(String name) {
        try {
            Class<?> themeClass = Class.forName("org.telegram.ui.ActionBar.Theme");
            int key = getThemeKey(name);
            Method m = themeClass.getMethod("getColor", int.class);
            return (Integer) m.invoke(null, key);
        } catch (Throwable t) {
            return 0xff000000;
        }
    }

    private static int dp(float value) {
        try {
            Class<?> au = Class.forName("org.telegram.messenger.AndroidUtilities");
            Method m = au.getMethod("dp", float.class);
            return (Integer) m.invoke(null, value);
        } catch (Throwable t) {
            return (int) value;
        }
    }

    private static Object createFrame(float w, float h, int gravity, float lm, float tm, float rm, float bm) {
        try {
            Class<?> lh = Class.forName("org.telegram.ui.Components.LayoutHelper");
            Method m = lh.getMethod("createFrame", float.class, float.class, int.class, float.class, float.class, float.class, float.class);
            return m.invoke(null, w, h, gravity, lm, tm, rm, bm);
        } catch (Throwable t) {
            return null;
        }
    }

    public static View createHeader(Object contextObj) {
        try {
            int month = currentMonth();
            if (cachedHeader != null) {
                if (month < 0 || month == cachedMonth) {
                    android.util.Log.i("QuantaHeader", "header cache HIT");
                    detachFromParent(cachedHeader);
                    return cachedHeader;
                }
                cachedHeader = null;
            }
            android.util.Log.i("QuantaHeader", "header cache MISS, building");
            Context context = (Context) contextObj;
            FrameLayout container = new FrameLayout(context);

            try {
                Class<?> bivClass = Class.forName("org.telegram.ui.Components.BackupImageView");
                Object imageView = bivClass.getConstructor(Context.class).newInstance(context);
                Method setRound = bivClass.getMethod("setRoundRadius", int.class);
                setRound.invoke(imageView, dp(54));
                final Object iv = imageView;
                if (!tryLoadSticker(iv)) {
                    try {
                        Class<?> mdc = Class.forName("org.telegram.messenger.MediaDataController");
                        Method getInst = mdc.getMethod("getInstance", int.class);
                        Object inst = getInst.invoke(null, 0);
                        mdc.getMethod("loadStickersByEmojiOrName", String.class, boolean.class, boolean.class).invoke(inst, "luvztroyIcons", false, false);
                        Class<?> au = Class.forName("org.telegram.messenger.AndroidUtilities");
                        au.getMethod("runOnUIThread", Runnable.class, long.class).invoke(null, new Runnable() {
                            public void run() {
                                tryLoadSticker(iv);
                            }
                        }, 1500L);
                    } catch (Throwable ignored) {}
                }
                Object lp = createFrame(108, 108, Gravity.CENTER | Gravity.TOP, 0, 20, 0, 0);
                container.addView((View) imageView, (FrameLayout.LayoutParams) lp);
                ((View) imageView).setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        try {
                            Runnable r = iconClickRunnable;
                            if (r != null) {
                                r.run();
                            }
                        } catch (Throwable ignored) {}
                    }
                });
            } catch (Throwable ignored) {}

            TextView title = new TextView(context);
            title.setTextColor(getThemeColor("key_windowBackgroundWhiteBlackText"));
            try {
                Class<?> au = Class.forName("org.telegram.messenger.AndroidUtilities");
                Method getTypeface = au.getMethod("getTypeface", String.class);
                Field tfField = au.getField("TYPEFACE_ROBOTO_MEDIUM");
                Object tf = getTypeface.invoke(null, tfField.get(null));
                title.setTypeface((Typeface) tf);
            } catch (Throwable ignored) {}
            title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 22);
            title.setText("Quanta!");
            title.setSingleLine(true);
            title.setGravity(Gravity.CENTER);
            Object titleLp = createFrame(-2, -2, Gravity.CENTER | Gravity.TOP, 50, 145, 50, 0);
            container.addView(title, (FrameLayout.LayoutParams) titleLp);

            TextView subtitle = new TextView(context);
            subtitle.setTextColor(getThemeColor("key_windowBackgroundWhiteGrayText"));
            subtitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            String subtitleHtml = QuantaStrings.get("settings_header_subtitle", "Tweak your client as <strike>god</strike> we intended!");
            try {
                subtitle.setText(Html.fromHtml(subtitleHtml));
            } catch (Throwable t) {
                subtitle.setText(subtitleHtml);
            }
            subtitle.setGravity(Gravity.CENTER);
            Object subLp = createFrame(-2, -2, Gravity.CENTER | Gravity.TOP, 60, 180, 60, 27);
            container.addView(subtitle, (FrameLayout.LayoutParams) subLp);

            cachedHeader = container;
            cachedMonth = month;
            return container;
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean tryLoadSticker(Object imageView) {
        try {
            Class<?> mdc = Class.forName("org.telegram.messenger.MediaDataController");
            Method getInst = mdc.getMethod("getInstance", int.class);
            Object inst = getInst.invoke(null, 0);
            Object set = null;
            try {
                set = mdc.getMethod("getStickerSetByName", String.class).invoke(inst, "luvztroyIcons");
            } catch (Throwable ignored) {}
            if (set == null) {
                try {
                    set = mdc.getMethod("getStickerSetByEmojiOrName", String.class).invoke(inst, "luvztroyIcons");
                } catch (Throwable ignored) {}
            }
            if (set != null) {
                Field docsField = set.getClass().getField("documents");
                Object docs = docsField.get(set);
                Method sizeM = docs.getClass().getMethod("size");
                int size = (Integer) sizeM.invoke(docs);
                if (size > 0) {
                    int idx = 0;
                    if (currentMonth() == java.util.Calendar.DECEMBER) {
                        idx = 1;
                    }
                    idx = Math.min(idx, size - 1);
                    Object doc = docs.getClass().getMethod("get", int.class).invoke(docs, idx);
                    Class<?> ilClass = Class.forName("org.telegram.messenger.ImageLocation");
                    Object loc = ilClass.getMethod("getForDocument", Class.forName("org.telegram.tgnet.TLRPC$Document")).invoke(null, doc);
                    imageView.getClass().getMethod("setImage", ilClass, String.class, android.graphics.drawable.Drawable.class, Object.class).invoke(imageView, loc, "108_108", null, null);
                    return true;
                }
            }
        } catch (Throwable ignored) {}
        return false;
    }

    public static View createFooter(Object contextObj, String versionText) {
        try {
            if (cachedFooter != null) {
                android.util.Log.i("QuantaHeader", "footer cache HIT");
                detachFromParent(cachedFooter);
                if (versionText != null && !versionText.equals(cachedVersion)) {
                    ((TextView) cachedFooter).setText(versionText);
                    cachedVersion = versionText;
                }
                return cachedFooter;
            }
            Context context = (Context) contextObj;
            TextView footer = new TextView(context);
            footer.setTextColor(getThemeColor("key_windowBackgroundWhiteGrayText"));
            footer.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            footer.setText(versionText);
            footer.setGravity(Gravity.CENTER);
            footer.setPadding(0, 16, 0, 16);
            cachedFooter = footer;
            cachedVersion = versionText;
            return footer;
        } catch (Throwable t) {
            return null;
        }
    }
}
