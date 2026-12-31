package com.quanta.core;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Shader;
import android.os.SystemClock;
import android.text.TextPaint;
import android.view.View;

import org.telegram.ui.Components.BlobDrawable;

public class QuantaDexHero extends View {
    private final Paint circle = new Paint(Paint.ANTI_ALIAS_FLAG), wave = new Paint(Paint.ANTI_ALIAS_FLAG), bar = new Paint(Paint.ANTI_ALIAS_FLAG),
        mask = new Paint(Paint.ANTI_ALIAS_FLAG), dot = new Paint(Paint.ANTI_ALIAS_FLAG), glyph = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint words = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final android.graphics.Path barPath = new android.graphics.Path();
    private final android.graphics.Path trayPath = new android.graphics.Path();
    private final android.graphics.Path headPath = new android.graphics.Path();
    private final Paint barStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int accent, textColor;
    private final boolean dayHero;

    private int wordsColor() {
        return dayHero ? blendArgb(0xFF000000, .18f)
            : blendArgb(0xFFFFFFFF, .22f);
    }

    private int blendArgb(int to, float ratio) {
        float inv = 1f - ratio;
        return Color.argb((int) (Color.alpha(accent) * inv + Color.alpha(to) * ratio),
            (int) (Color.red(accent) * inv + Color.red(to) * ratio),
            (int) (Color.green(accent) * inv + Color.green(to) * ratio),
            (int) (Color.blue(accent) * inv + Color.blue(to) * ratio));
    }

    private int setAlphaComponent(int alpha) {
        return (accent & 0x00FFFFFF) | (alpha << 24);
    }

    private LinearGradient fade, tint;
    private int fadeW;
    private final String text = QuantaDexLoader.strByKey("dex_step_download", "Downloading update") + " \u00b7 ";
    private static final int DOTS = 96;
    private final BlobDrawable big = new BlobDrawable(12, -1), tiny = new BlobDrawable(11, -1);
    private long lastMs;
    private static final float SPEED = 36.3f, WORDS_SPEED = 55;

    public QuantaDexHero(Context context, int accent, int textColor, int bgWhite) {
        super(context);
        this.accent = accent;
        this.textColor = textColor;
        dayHero = (Color.red(bgWhite) * 0.2126f + Color.green(bgWhite) * 0.7152f + Color.blue(bgWhite) * 0.0722f) / 255f >= .5f;
        circle.setColor(accent);
        wave.setStyle(Paint.Style.STROKE);
        wave.setStrokeWidth(dpf2(1.6f));
        bar.setColor(accent);
        bar.setStrokeCap(Paint.Cap.ROUND);
        bar.setStrokeWidth(dpf2(3f));
        glyph.setColor(0xFFFFFFFF);
        glyph.setStyle(Paint.Style.STROKE);
        glyph.setStrokeCap(Paint.Cap.ROUND);
        glyph.setStrokeJoin(Paint.Join.ROUND);
        words.setTextSize(dp(17));
        mask.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
    }

    private static float envelope(float x) {
        final float a = .5f + .5f * (float) Math.sin(x * .021f);
        final float b = .5f + .5f * (float) Math.sin(x * .053f + 1.7f);
        final float c = .5f + .5f * (float) Math.sin(x * .113f + .4f);
        return .18f + .82f * (a * .45f + b * .35f + c * .20f);
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private static float clamp01(float x) {
        return Math.max(0f, Math.min(1f, x));
    }

    private void drawDownloadGlyph(Canvas canvas, float cx, float cy, float t) {
        float sc = dp(30) / 24f;
        glyph.setStrokeWidth(dpf2(2f) / sc);
        canvas.save();
        canvas.translate(cx - 12f * sc, cy - 12f * sc);
        canvas.scale(sc, sc);
        trayPath.reset();
        trayPath.moveTo(4f, 16.5f);
        trayPath.lineTo(4f, 18f);
        trayPath.quadTo(4f, 20f, 6f, 20f);
        trayPath.lineTo(18f, 20f);
        trayPath.quadTo(20f, 20f, 20f, 18f);
        trayPath.lineTo(20f, 16.5f);
        glyph.setAlpha(255);
        canvas.drawPath(trayPath, glyph);
        float dlPhase = (t % 1.3f) / 1.3f;
        float dlY = lerp(-6f, 8f, dlPhase);
        float dlAlpha = clamp01(dlPhase / .15f) * clamp01((1f - dlPhase) / .25f);
        glyph.setAlpha((int) (255 * dlAlpha));
        canvas.save();
        canvas.translate(0f, dlY);
        headPath.reset();
        headPath.moveTo(7.5f, 10.5f);
        headPath.lineTo(12f, 15f);
        headPath.lineTo(16.5f, 10.5f);
        canvas.drawPath(headPath, glyph);
        canvas.drawLine(12f, 4f, 12f, 15f, glyph);
        canvas.restore();
        canvas.restore();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final int w = getWidth(), h = getHeight();
        if (w <= 0) return;
        final float t = (SystemClock.uptimeMillis() % 1000000L) / 1000f;
        final float cx = w / 2f, cy = h / 2f, r = dp(36);
        final float run = t * dp(SPEED);
        final float inEdge = cx - r - dp(6), outEdge = cx + r + dp(10);
        final int sc = canvas.saveLayer(0, 0, w, h, null);
        final float step = dp(6);
        final float shift = run % step;
        for (float x = inEdge - step + shift; x > -step; x -= step) {
            final float src = x - run;
            final float melt = Math.max(0f, Math.min(1f, (inEdge - x) / dp(34)));
            final float bh = (dp(5) + dp(24) * envelope(src)) * (.5f + .5f * melt);
            bar.setAlpha((int) (255 * (.2f + .8f * melt)));
            if (melt > .35f) {
                final float q = Math.max(0f, Math.min(1f, 1f - (inEdge - x) / dp(30)));
                final float bend = q * q * (3f - 2f * q);
                if (bend < .01f) {
                    canvas.drawLine(x, cy - bh / 2f, x, cy + bh / 2f, bar);
                } else {
                    final float R = Math.max(dp(8), cx - x);
                    barPath.rewind();
                    final int n = 8;
                    for (int i = 0; i <= n; i++) {
                        final float sv = (i / (float) n - .5f) * bh;
                        final float a = sv / R;
                        final float ax = cx - R * (float) Math.cos(a), ay = cy + R * (float) Math.sin(a);
                        final float px = x + (ax - x) * bend, py = cy + sv + (ay - cy - sv) * bend;
                        if (i == 0) barPath.moveTo(px, py); else barPath.lineTo(px, py);
                    }
                    barStroke.set(bar);
                    barStroke.setStyle(Paint.Style.STROKE);
                    barStroke.setStrokeCap(Paint.Cap.ROUND);
                    barStroke.setStrokeJoin(Paint.Join.ROUND);
                    canvas.drawPath(barPath, barStroke);
                }
            } else {
                final float split = 1f - melt / .35f;
                final float e = split * split * (3f - 2f * split);
                final int pieces = 5;
                final float baseA = bar.getAlpha();
                final float dotR = Math.max(dpf2(.8f), bar.getStrokeWidth() / 2f * (1f - .5f * e));
                for (int j = 0; j < pieces; j++) {
                    final float k = (j / (float) (pieces - 1)) * 2f - 1f;
                    final float side = Math.signum(k);
                    final float seedJ = (float) Math.sin((x - run) * .37f + j * 2.1f);
                    final float py = cy + k * bh / 2f + side * e * (dp(10) + dp(6) * Math.abs(k)) + seedJ * dp(1.5f) * e;
                    final float px = x + e * dp(4) * (.6f + .4f * Math.abs(k));
                    final float pa = k == 0 ? (1f - e) : (1f - .6f * e);
                    bar.setAlpha((int) (baseA * pa));
                    canvas.drawCircle(px, py, dotR, bar);
                }
                bar.setAlpha((int) baseA);
            }
        }
        if (tint == null || fadeW != w) {
            tint = new LinearGradient(outEdge, 0, outEdge + 1, 0, wordsColor(), wordsColor(), Shader.TileMode.CLAMP);
            words.setShader(tint);
        }
        canvas.save();
        canvas.clipRect(outEdge, 0, w, h);
        final float tw = words.measureText(text);
        final float base = cy - (words.ascent() + words.descent()) / 2f;
        final float wordsRun = t * dp(WORDS_SPEED);
        float tx = outEdge + dp(4) - (tw - wordsRun % tw);
        while (tx < w) {
            canvas.drawText(text, tx, base, words);
            tx += tw;
        }
        canvas.restore();
        if (fade == null || fadeW != w) {
            fadeW = w;
            fade = new LinearGradient(0, 0, w, 0, new int[]{0x00000000, 0xFF000000, 0xFF000000, 0x00000000}, new float[]{0f, .22f, .78f, 1f}, Shader.TileMode.CLAMP);
            mask.setShader(fade);
            tint = new LinearGradient(outEdge, 0, outEdge + 1, 0, wordsColor(), wordsColor(), Shader.TileMode.CLAMP);
            words.setShader(tint);
        }
        canvas.drawRect(0, 0, w, h, mask);
        canvas.restoreToCount(sc);
        final long nowMs = SystemClock.uptimeMillis();
        final long dtMs = lastMs == 0 ? 16 : Math.min(64, nowMs - lastMs);
        lastMs = nowMs;
        if (big.minRadius == 0) {
            tiny.minRadius = r + dp(1);
            tiny.maxRadius = r + dp(1) + dp(12) * BlobDrawable.FORM_SMALL_MAX;
            big.minRadius = r + dp(7);
            big.maxRadius = r + dp(7) + dp(12) * BlobDrawable.FORM_BIG_MAX;
            tiny.generateBlob();
            big.generateBlob();
            big.paint.setColor(setAlphaComponent(dayHero ? 0x14 : 0x30));
            tiny.paint.setColor(setAlphaComponent(dayHero ? 0x20 : 0x48));
        }
        final float amp = .25f + .6f * envelope(-run);
        big.setValue(amp, true);
        tiny.setValue(amp, false);
        big.updateAmplitude(dtMs);
        tiny.updateAmplitude(dtMs);
        big.update(big.amplitude, .5f);
        tiny.update(tiny.amplitude, .5f);
        canvas.save();
        float bs = BlobDrawable.SCALE_BIG_MIN + .5f * big.amplitude;
        canvas.scale(bs, bs, cx, cy);
        big.draw(cx, cy, canvas, big.paint);
        canvas.restore();
        canvas.save();
        bs = BlobDrawable.SCALE_SMALL_MIN + .5f * tiny.amplitude;
        canvas.scale(bs, bs, cx, cy);
        tiny.draw(cx, cy, canvas, tiny.paint);
        canvas.restore();
        for (int i = 0; i < DOTS; i++) {
            final float seed = (float) (Math.abs(Math.sin(i * 78.233) * 43758.5453) % 1.0);
            final float seed2 = (float) (Math.abs(Math.sin(i * 12.9898 + 4.1) * 43758.5453) % 1.0);
            final float life = 2.4f + 1.6f * seed;
            final float p = ((t + seed2 * 7f) / life) % 1f;
            final boolean over = seed2 > .5f;
            final float dir = over ? 1f : -1f;
            float px, py;
            if (p < .55f) {
                final float q = p / .55f, e = q * q;
                final float ang = (float) Math.PI + dir * (.15f + 1.25f * e) * (float) Math.PI * (.6f + .4f * seed);
                final float rad = r + dp(4) + (dp(34) + dp(18) * seed) * (1f - e);
                final float sx = cx + (float) Math.cos(ang) * rad, sy = cy - (float) Math.sin(ang) * rad * (.62f + .2f * seed);
                final float bx = inEdge - dp(2) - dp(10) * seed, by = cy + dir * (dp(2) + dp(12) * seed2);
                final float c = Math.min(1f, q / .35f), cc = c * c * (3f - 2f * c);
                px = bx + (sx - bx) * cc;
                py = by + (sy - by) * cc;
            } else {
                final float q = (p - .55f) / .45f, e = 1f - (1f - q) * (1f - q);
                final float ang = dir * (1f - e) * .55f * (float) Math.PI;
                final float rad = r + dp(3) + dp(16) * e;
                px = cx + (float) Math.cos(ang) * rad;
                py = cy - (float) Math.sin(ang) * rad * .7f;
                final float k = q * q;
                px += (outEdge + dp(8) + dp(26) * seed - px) * k;
                py += (base - dp(6) + dp(4) * (seed2 - .5f) - py) * k;
            }
            final float a = (float) Math.sin(Math.PI * p) * (p < .55f ? 1f : 1f - .5f * ((p - .55f) / .45f));
            dot.setColor(dayHero ? blendArgb(0xFF000000, .15f * seed2)
                : blendArgb(0xFFFFFFFF, .12f + .25f * seed2));
            final boolean star = seed > .87f;
            final float sz = star ? dpf2(1.1f) : dpf2(.5f) + dpf2(.6f) * seed;
            if (star) {
                final float twk = .6f + .4f * (float) Math.sin(t * 6f + i);
                if (!dayHero) {
                    dot.setAlpha((int) (70 * a * twk));
                    canvas.drawCircle(px, py, sz * 3.2f, dot);
                }
                dot.setAlpha((int) (255 * a * twk));
                dot.setStrokeWidth(dpf2(.6f));
                final float ray = sz * 3f * twk;
                canvas.drawLine(px - ray, py, px + ray, py, dot);
                canvas.drawLine(px, py - ray, px, py + ray, dot);
            }
            dot.setAlpha((int) (255 * a * (.45f + .55f * seed)));
            canvas.drawCircle(px, py, sz, dot);
        }
        canvas.drawCircle(cx, cy, r, circle);
        drawDownloadGlyph(canvas, cx, cy, t);
        invalidate();
    }
}
