package com.quanta.preview;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.RectF;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import com.quanta.core.QuantaLog;

import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.Theme;

import java.lang.reflect.Method;

public class PluginPresetPreview extends FrameLayout {

    private final View actionBar;
    private final boolean download;
    private final boolean showDownloadIcon;
    private final String title;

    public PluginPresetPreview(Context context) {
        this(context, false, false);
    }

    public PluginPresetPreview(Context context, boolean download,
            boolean showDownloadIcon) {
        super(context);
        this.download = download;
        this.showDownloadIcon = showDownloadIcon;
        title = download ? clientName(context) : "Plugins";
        setWillNotDraw(false);
        actionBar = buildActionBar(context);
        if (actionBar != null) {
            FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER);
            params.setMargins(dp(21), dp(21), dp(21), dp(21));
            addView(actionBar, params);
            QuantaLog.i("QuantaNative",
                "[actionbar] preview built title=" + title + " icon="
                    + (download ? (showDownloadIcon
                        ? "DownloadProgressIcon" : "none") : "msg_psa_solar")
                    + " arrow=" + (download ? "none" : "ic_arrow_drop_down_solar"));
        }
    }

    private View buildActionBar(Context context) {
        try {
            Class<?> barClass = Class.forName("org.telegram.ui.ActionBar.ActionBar");
            View bar = (View) barClass.getConstructor(Context.class).newInstance(context);
            call(bar, "setItemsColor",
                new Class<?>[]{int.class, boolean.class},
                Theme.getColor(Theme.key_windowBackgroundWhiteBlackText), false);
            call(bar, "setOccupyStatusBar", new Class<?>[]{boolean.class}, false);
            Object menu = call(bar, "createMenu", new Class<?>[0]);
            if (download) {
                if (showDownloadIcon) {
                    addDownloadIcon(context, menu);
                } else {
                    QuantaLog.i("QuantaNative",
                        "[actionbar] download icon hidden preview off");
                }
            } else {
                int bugIcon = drawableId(context, "msg_psa_solar");
                if (menu != null && bugIcon != 0) {
                    call(menu, "addItem", new Class<?>[]{int.class, int.class}, 0, bugIcon);
                } else {
                    QuantaLog.w("QuantaNative",
                        "[presets] preview bug icon missing menu=" + (menu != null));
                }
            }
            bar.setBackground(new PreviewBackground());
            call(bar, "setSupportsHolidayImage", new Class<?>[]{boolean.class}, true);
            call(bar, "setTitle", new Class<?>[]{CharSequence.class},
                download ? title : titleText(context, title));
            return bar;
        } catch (Throwable t) {
            QuantaLog.e("QuantaNative", "[presets] preview build failed", t);
            return null;
        }
    }

    private static String clientName(Context context) {
        try {
            CharSequence label = context.getPackageManager()
                .getApplicationLabel(context.getApplicationInfo());
            if (label != null && label.length() > 0) {
                QuantaLog.i("QuantaNative",
                    "[actionbar] client name api label=" + label
                        + " package=" + context.getPackageName());
                return label.toString();
            }
        } catch (Throwable t) {
            QuantaLog.e("QuantaNative", "[actionbar] client name api failed", t);
        }
        QuantaLog.w("QuantaNative",
            "[actionbar] client name api empty package=" + context.getPackageName());
        return context.getPackageName();
    }

    private static void addDownloadIcon(Context context, Object menu) {
        try {
            Object item = call(menu, "addItem",
                new Class<?>[]{int.class, Drawable.class}, 0,
                new ColorDrawable(Color.TRANSPARENT));
            View icon = (View) Class.forName("org.telegram.ui.DownloadProgressIcon")
                .getConstructor(int.class, Context.class)
                .newInstance(UserConfig.selectedAccount, context);
            stopLottieLoop(icon);
            ((ViewGroup) item).addView(icon);
            QuantaLog.i("QuantaNative",
                "[actionbar] download icon ok class=DownloadProgressIcon account="
                    + UserConfig.selectedAccount);
        } catch (Throwable t) {
            QuantaLog.w("QuantaNative",
                "[actionbar] download icon fallback msg_download: " + t);
            int fallback = drawableId(context, "msg_download");
            if (menu != null && fallback != 0) {
                call(menu, "addItem", new Class<?>[]{int.class, int.class}, 0, fallback);
            }
        }
    }

    private static void stopLottieLoop(View icon) {
        int stopped = 0;
        for (String field : new String[]{"downloadImageReceiver",
                "downloadCompleteImageReceiver", "downloadDrawable",
                "downloadCompleteDrawable"}) {
            try {
                java.lang.reflect.Field declared =
                    icon.getClass().getDeclaredField(field);
                declared.setAccessible(true);
                Object target = declared.get(icon);
                if (target != null) {
                    target.getClass().getMethod("setAutoRepeat", int.class)
                        .invoke(target, 0);
                    stopped++;
                }
            } catch (Throwable t) {
                QuantaLog.w("QuantaNative",
                    "[actionbar] download lottie no-loop skipped field="
                        + field + ": " + t);
            }
        }
        QuantaLog.i("QuantaNative",
            "[actionbar] download lottie no-loop stopped=" + stopped + "/4");
    }

    private static CharSequence titleText(Context context, String name) {
        String text = name + " \uFFFC";
        try {
            int id = drawableId(context, "ic_arrow_drop_down_solar");
            if (id == 0) {
                QuantaLog.w("QuantaNative",
                    "[presets] preview title arrow missing drawable");
                return name + " \u25be";
            }
            Drawable drawable = context.getResources().getDrawable(id).mutate();
            drawable.setColorFilter(Theme.getColor(
                Theme.key_windowBackgroundWhiteBlackText),
                PorterDuff.Mode.SRC_IN);
            int size = dp(20);
            drawable.setBounds(0, 0, size, size);
            android.text.SpannableString spanned =
                new android.text.SpannableString(text);
            spanned.setSpan(new android.text.style.ImageSpan(drawable,
                android.text.style.ImageSpan.ALIGN_CENTER),
                text.length() - 1, text.length(),
                android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            QuantaLog.i("QuantaNative",
                "[actionbar] preview title arrow ok title=" + name);
            return spanned;
        } catch (Throwable t) {
            QuantaLog.e("QuantaNative",
                "[presets] preview title arrow failed", t);
            return name + " \u25be";
        }
    }

    private static Object call(Object target, String name, Class<?>[] types,
            Object... args) {
        try {
            Method method = target.getClass().getMethod(name, types);
            return method.invoke(target, args);
        } catch (Throwable t) {
            QuantaLog.w("QuantaNative",
                "[presets] preview call skipped " + name + ": " + t);
            return null;
        }
    }

    private static int drawableId(Context context, String name) {
        try {
            return context.getResources().getIdentifier(name, "drawable",
                context.getPackageName());
        } catch (Throwable t) {
            QuantaLog.e("QuantaNative", "[presets] preview drawable failed " + name, t);
            return 0;
        }
    }

    @Override
    public void invalidate() {
        super.invalidate();
        if (actionBar != null) {
            actionBar.invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.drawLine(0, getMeasuredHeight() - 1, getMeasuredWidth(),
            getMeasuredHeight() - 1, Theme.dividerPaint);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec,
            MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), getMeasuredHeight());
    }

    private static class PreviewBackground extends Drawable {
        private final Paint backgroundPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();

        PreviewBackground() {
            strokePaint.setStyle(Paint.Style.STROKE);
        }

        @Override
        public void draw(Canvas canvas) {
            int base = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText);
            float alpha = Theme.isCurrentThemeDark() ? 0.05f : 0.035f;
            backgroundPaint.setColor(Theme.multAlpha(base, alpha));
            strokePaint.setColor(Theme.multAlpha(base, alpha + 0.085f));
            strokePaint.setStrokeWidth(dp(0.5f));
            float inset = strokePaint.getStrokeWidth() / 2f;
            rect.set(getBounds().left + inset, getBounds().top + inset,
                getBounds().right - inset, getBounds().bottom - inset);
            canvas.drawRoundRect(rect, dp(12), dp(12), backgroundPaint);
            canvas.drawRoundRect(rect, dp(12), dp(12), strokePaint);
        }

        @Override
        public void setAlpha(int alpha) {
            backgroundPaint.setAlpha(alpha);
            strokePaint.setAlpha(alpha);
            invalidateSelf();
        }

        @Override
        public void setColorFilter(android.graphics.ColorFilter colorFilter) {
            backgroundPaint.setColorFilter(colorFilter);
            strokePaint.setColorFilter(colorFilter);
            invalidateSelf();
        }

        @Override
        public int getOpacity() {
            return android.graphics.PixelFormat.TRANSLUCENT;
        }
    }
}
