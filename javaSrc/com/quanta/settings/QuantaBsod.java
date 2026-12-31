package com.quanta.settings;

import com.quanta.core.QuantaClient;
import com.quanta.core.QuantaStrings;
import com.quanta.core.QuantaTelegram;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.Components.LayoutHelper;

public class QuantaBsod {
    public static String stopCode(String error) {
        String e = error == null ? "" : error.toLowerCase(Locale.US);
        if (e.contains("getsettings") || e.contains("rendersettings")
                || e.contains("dust")) return "QUANTA_UI_NOT_RESPONDING";
        if (e.contains("framelay") || e.contains("getvisibility"))
            return "GLASS_MENU_TEARDOWN";
        if (e.contains("dex") || e.contains("classnotfound")
                || e.contains("nosuch")) return "DEX_CLASS_MISMATCH";
        return "QUANTA_UNHANDLED_ERROR";
    }

    private static TextView text(Context c, String value, int size,
            boolean bold) {
        TextView v = new TextView(c);
        v.setText(value);
        v.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
        v.setTextColor(Color.WHITE);
        if (bold) v.setTypeface(AndroidUtilities.bold());
        return v;
    }

    private static TextView button(Context c, String label,
            boolean primary, final String action,
            final Runnable run) {
        TextView v = text(c, label, 14, true);
        v.setGravity(Gravity.CENTER);
        v.setClickable(true);
        v.setTextColor(primary ? Color.rgb(0, 93, 168) : Color.WHITE);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(AndroidUtilities.dp(14));
        bg.setColor(primary ? Color.WHITE : Color.argb(38, 255, 255, 255));
        bg.setStroke(AndroidUtilities.dp(1), Color.argb(120, 255, 255, 255));
        v.setBackground(bg);
        v.setOnClickListener(view -> {
            QuantaClient.i("[bsod] " + action + " tapped");
            try {
                run.run();
                QuantaClient.i("[bsod] " + action + " ok");
            } catch (Throwable t) {
                QuantaClient.e("[bsod] " + action + " failed: " + t);
            }
        });
        return v;
    }

    private static final String QR_PAYLOAD =
        "https://www.youtube.com/watch?v=dQw4w9WgXcQ";

    private static View qr(Context c) {
        final byte[][] modules;
        try {
            Class<?> levelClass = Class.forName(
                "com.google.zxing.qrcode.decoder.ErrorCorrectionLevel");
            Object level = Enum.valueOf((Class) levelClass, "M");
            Class<?> hintClass = Class.forName(
                "com.google.zxing.EncodeHintType");
            HashMap<Object, Object> hints = new HashMap<>();
            hints.put(Enum.valueOf((Class) hintClass, "CHARACTER_SET"),
                "UTF-8");
            Object code = Class.forName(
                "com.google.zxing.qrcode.encoder.Encoder")
                .getMethod("encode", String.class, levelClass, Map.class)
                .invoke(null, QR_PAYLOAD, level, hints);
            Object matrix = code.getClass().getMethod("getMatrix")
                .invoke(code);
            int width = (Integer) matrix.getClass()
                .getMethod("getWidth").invoke(matrix);
            int height = (Integer) matrix.getClass()
                .getMethod("getHeight").invoke(matrix);
            Method get = matrix.getClass().getMethod("get",
                int.class, int.class);
            modules = new byte[height][width];
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    modules[y][x] = (Byte) get.invoke(matrix, x, y);
                }
            }
            QuantaClient.i("[bsod] qr encode ok payload=" + QR_PAYLOAD
                + " modules=" + width + "x" + height);
        } catch (Throwable t) {
            QuantaClient.e("[bsod] qr encode failed payload=" + QR_PAYLOAD
                + ": " + t);
            View fallback = new View(c);
            fallback.setBackgroundColor(Color.WHITE);
            fallback.setContentDescription(QR_PAYLOAD);
            return fallback;
        }
        View v = new View(c) {
            @Override protected void onDraw(Canvas canvas) {
                super.onDraw(canvas);
                Paint paint = new Paint();
                paint.setColor(Color.WHITE);
                canvas.drawRect(0, 0, getWidth(), getHeight(), paint);
                paint.setColor(Color.BLACK);
                int n = modules.length;
                float cell = Math.min(getWidth(), getHeight()) / (float) n;
                float left = (getWidth() - cell * n) / 2f;
                float top = (getHeight() - cell * n) / 2f;
                for (int y = 0; y < modules.length; y++) {
                    for (int x = 0; x < modules[y].length; x++) {
                        if (modules[y][x] == 1) {
                            float px = left + x * cell;
                            float py = top + y * cell;
                            canvas.drawRect(px, py, px + cell + 0.5f,
                                py + cell + 0.5f, paint);
                        }
                    }
                }
            }
        };
        v.setContentDescription(QR_PAYLOAD);
        return v;
    }

    private static void alignQr(final View qr, final LinearLayout stopBox) {
        stopBox.addOnLayoutChangeListener(
            (v, l, t, r, b, ol, ot, or, ob) -> {
                if (stopBox.getChildCount() == 0) return;
                TextView first = (TextView) stopBox.getChildAt(0);
                TextView last = (TextView) stopBox.getChildAt(
                    stopBox.getChildCount() - 1);
                if (first.getLayout() == null || last.getLayout() == null) {
                    return;
                }
                int firstTop = first.getTop() + first.getPaddingTop()
                    + first.getLayout().getLineBaseline(0)
                    + Math.round(first.getPaint().ascent());
                int lastLine = last.getLayout().getLineCount() - 1;
                int lastBottom = last.getTop() + last.getPaddingTop()
                    + last.getLayout().getLineBaseline(lastLine)
                    + Math.round(last.getPaint().descent());
                int size = Math.max(1, lastBottom - firstTop);
                LinearLayout.LayoutParams lp =
                    (LinearLayout.LayoutParams) qr.getLayoutParams();
                if (lp.width == size && lp.height == size
                        && lp.topMargin == firstTop) return;
                lp.width = size;
                lp.height = size;
                lp.topMargin = firstTop;
                qr.setLayoutParams(lp);
                QuantaClient.i("[bsod] qr aligned top=" + firstTop
                    + " bottom=" + lastBottom + " size=" + size);
            });
    }

    public static View create(final Context context, String headline,
            String copy, String error, final Runnable report,
            final Runnable close) {
        final String stop = stopCode(error);
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(0, 120, 215));
        int pad = AndroidUtilities.dp(34);
        root.setPadding(pad, AndroidUtilities.dp(42), pad,
            AndroidUtilities.dp(28));
        root.setMinimumHeight(AndroidUtilities.dp(640));
        root.addView(text(context, ":(", 88, false),
            LayoutHelper.createLinear(-1, -2, 0, 0, 0, 0, 24));
        root.addView(text(context, headline, 27, false),
            LayoutHelper.createLinear(-1, -2, 0, 0, 0, 0, 12));
        TextView copyView = text(context, copy, 15, false);
        copyView.setLineSpacing(AndroidUtilities.dp(3), 1f);
        root.addView(copyView, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 0, 18));
        final TextView progress = text(context, "0% "
            + QuantaStrings.get("bsod_complete", "complete"), 16, false);
        root.addView(progress, LayoutHelper.createLinear(-1, -2));
        FrameLayout bar = new FrameLayout(context);
        bar.setBackgroundColor(Color.argb(60, 255, 255, 255));
        final View fill = new View(context);
        fill.setBackgroundColor(Color.WHITE);
        bar.addView(fill, new FrameLayout.LayoutParams(0, -1));
        root.addView(bar, LayoutHelper.createLinear(-1, 5, 0, 0, 8, 0, 20));
        final android.animation.ValueAnimator animator =
            QuantaClient.valueAnimator(0f, 100f);
        animator.setDuration(1800);
        animator.addUpdateListener(a -> {
            int value = Math.round((Float) a.getAnimatedValue());
            progress.setText(value + "% "
                + QuantaStrings.get("bsod_complete", "complete"));
            FrameLayout.LayoutParams lp =
                (FrameLayout.LayoutParams) fill.getLayoutParams();
            lp.width = bar.getWidth() * value / 100;
            fill.setLayoutParams(lp);
        });
        root.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            public void onViewAttachedToWindow(View v) { animator.start(); }
            public void onViewDetachedFromWindow(View v) { animator.cancel(); }
        });
        LinearLayout actions = new LinearLayout(context);
        actions.setOrientation(LinearLayout.VERTICAL);
        LinearLayout row1 = new LinearLayout(context);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        row1.addView(button(context,
            QuantaStrings.get("bsod_copy_log", "Copy log"), false,
            "copy-log", () -> {
                ClipboardManager clipboard = (ClipboardManager)
                    context.getSystemService(Context.CLIPBOARD_SERVICE);
                if (clipboard == null) throw new IllegalStateException("no clipboard");
                clipboard.setPrimaryClip(ClipData.newPlainText("Quanta log",
                    "Stop code: " + stop + "\n" + error));
                QuantaClient.bulletin("success",
                    QuantaStrings.get("bsod_copied", "Log copied"));
            }), new LinearLayout.LayoutParams(0, AndroidUtilities.dp(48), 1f));
        if (report != null) {
            TextView reportButton = button(context,
                QuantaStrings.get("report_a_bug", "Report a bug"), true,
                "report-bug", report);
            LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(0, AndroidUtilities.dp(48), 1f);
            lp.leftMargin = AndroidUtilities.dp(10);
            row1.addView(reportButton, lp);
        }
        actions.addView(row1, LayoutHelper.createLinear(-1, -2));
        LinearLayout row2 = new LinearLayout(context);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        row2.addView(button(context,
            QuantaStrings.get("bsod_restart_quanta", "Restart Quanta"),
            false, "restart", () -> com.quanta.core.QuantaTelegram.Deeplink.restartApp()),
            new LinearLayout.LayoutParams(0, AndroidUtilities.dp(48), 1f));
        if (close != null) {
            TextView closeButton = button(context,
                QuantaStrings.get("bsod_close", "Close"), false,
                "close", close);
            LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(0, AndroidUtilities.dp(48), 1f);
            lp.leftMargin = AndroidUtilities.dp(10);
            row2.addView(closeButton, lp);
        }
        actions.addView(row2, LayoutHelper.createLinear(-1, -2, 0, 0, 10, 0, 0));
        root.addView(actions, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 0, 22));
        LinearLayout meta = new LinearLayout(context);
        meta.setOrientation(LinearLayout.HORIZONTAL);
        meta.setGravity(Gravity.TOP);
        int qrSize = 92;
        View qrView = qr(context);
        meta.addView(qrView,
            LayoutHelper.createLinear(qrSize, qrSize, 0, 0, 0, 0, 0));
        LinearLayout stopBox = new LinearLayout(context);
        stopBox.setOrientation(LinearLayout.VERTICAL);
        stopBox.addView(text(context, QuantaStrings.get("bsod_more_info",
            "For more information, scan the code or send the log."), 13, true));
        stopBox.addView(text(context, QuantaStrings.get("bsod_stop_code",
            "Stop code") + ": " + stop, 12, false));
        TextView errorView = text(context, error == null ? "" : error, 12, false);
        errorView.setTypeface(Typeface.MONOSPACE);
        errorView.setMaxLines(2);
        errorView.setEllipsize(TextUtils.TruncateAt.END);
        stopBox.addView(errorView);
        stopBox.addView(text(context, "Quanta " + QuantaClient.version
            + " \u00B7 build " + QuantaClient.build + " \u00B7 dex " + QuantaClient.dex,
            12, false));
        int screenDp = context.getResources().getConfiguration().screenWidthDp;
        int textWidth = Math.min(186, Math.max(150, screenDp - 178));
        LinearLayout.LayoutParams stopLp = new LinearLayout.LayoutParams(
            AndroidUtilities.dp(textWidth), -2);
        stopLp.leftMargin = AndroidUtilities.dp(16);
        meta.addView(stopBox, stopLp);
        alignQr(qrView, stopBox);
        LinearLayout.LayoutParams metaLp =
            LayoutHelper.createLinear(-1, -2);
        metaLp.leftMargin = -AndroidUtilities.dp(10);
        metaLp.rightMargin = -AndroidUtilities.dp(10);
        root.addView(meta, metaLp);
        QuantaClient.i("[bsod] qr shown payload=" + QR_PAYLOAD);
        QuantaClient.i("[bsod] overlay shown stop=" + stop);
        return root;
    }
}
