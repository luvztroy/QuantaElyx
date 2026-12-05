package com.quanta;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

public class DownloadCheckView extends View {

    public static final int STATE_LOADING = 0;
    public static final int STATE_DOWNLOAD = 1;
    public static final int STATE_DONE = 2;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path tray = new Path();
    private final Path head = new Path();
    private final RectF ring = new RectF(4f, 4f, 20f, 20f);

    private int color = Color.WHITE;
    private int doneColor = Color.WHITE;
    private float strokeDp = 2f;

    private float dampingRatio = 0.45f;
    private float stiffness = 140f;

    private int state = STATE_LOADING;

    private float p = 0f, v = 0f, pT = 0f;
    private float q = 0f, qv = 0f, qT = 0f;
    private float s = 1f, sv = 0f;
    private float curZeta = 0.45f, curK = 140f;
    private float rot = 0f, spinT = 0f;
    private float density = 1f;

    private boolean running = true;
    private long lastNanos = 0;

    public DownloadCheckView(Context context) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
    }

    public static android.view.View create(Context context) {
        return new DownloadCheckView(context);
    }

    private static final java.util.HashMap<Integer, DownloadCheckView> views = new java.util.HashMap<>();
    private static int nextId = 1;

    public static int createIn(android.view.ViewGroup parent, Context context, int color, int doneColor) {
        DownloadCheckView view = new DownloadCheckView(context);
        view.setColors(color, doneColor);
        view.setVisibility(android.view.View.GONE);
        float density = context.getResources().getDisplayMetrics().density;
        int size = (int) (24 * density + 0.5f);
        android.widget.FrameLayout.LayoutParams lp = new android.widget.FrameLayout.LayoutParams(size, size, android.view.Gravity.CENTER);
        parent.addView(view, lp);
        int id = nextId++;
        views.put(id, view);
        return id;
    }

    public static void setStateById(int id, int state) {
        DownloadCheckView view = views.get(id);
        if (view != null) {
            view.setState(state);
        }
    }

    public static void setColorsById(int id, int color, int doneColor) {
        DownloadCheckView view = views.get(id);
        if (view != null) {
            view.setColors(color, doneColor);
        }
    }

    public static void setVisibleById(int id, boolean visible) {
        DownloadCheckView view = views.get(id);
        if (view != null) {
            view.setVisibility(visible ? android.view.View.VISIBLE : android.view.View.GONE);
        }
    }

    public static void releaseAll() {
        views.clear();
    }

    public static void setViewState(android.view.View view, int state) {
        if (view instanceof DownloadCheckView) {
            ((DownloadCheckView) view).setState(state);
        }
    }

    public static void setViewColors(android.view.View view, int color, int doneColor) {
        if (view instanceof DownloadCheckView) {
            ((DownloadCheckView) view).setColors(color, doneColor);
        }
    }

    public void setColors(int color, int doneColor) {
        this.color = color;
        this.doneColor = doneColor;
        invalidate();
    }

    public void setIconColor(int color) {
        this.color = color;
        invalidate();
    }

    public void setDoneColor(int doneColor) {
        this.doneColor = doneColor;
        invalidate();
    }

    public void setStrokeWidthDp(float dp) {
        this.strokeDp = dp;
        invalidate();
    }

    public void setSpring(float dampingRatio, float stiffness) {
        this.dampingRatio = dampingRatio;
        this.stiffness = stiffness;
    }

    public int getState() {
        return state;
    }

    public void setState(int newState) {
        if (newState == state) return;
        boolean backwards = newState < state;
        state = newState;
        pT = (newState == STATE_DONE) ? 1f : 0f;
        qT = (newState == STATE_LOADING) ? 0f : 1f;
        if (backwards) {
            curZeta = 0.7f;
            curK = 200f;
        } else {
            curZeta = dampingRatio;
            curK = stiffness;
        }
        if (newState == STATE_DONE) {
            s = 0.82f;
            sv = 0f;
        }
        start();
    }

    public void setDone(boolean done) {
        setState(done ? STATE_DONE : STATE_DOWNLOAD);
    }

    public boolean isDone() {
        return state == STATE_DONE;
    }

    public void reset() {
        state = STATE_LOADING;
        p = v = pT = 0f;
        q = qv = qT = 0f;
        s = 1f; sv = 0f;
        start();
    }

    private void start() {
        lastNanos = 0;
        running = true;
        invalidate();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (running) start();
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        int def = (int) (64 * density);
        setMeasuredDimension(resolveSize(def, wSpec), resolveSize(def, hSpec));
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private static float clamp01(float x) {
        return Math.max(0f, Math.min(1f, x));
    }

    private static int lerpColor(int a, int b, float t) {
        return Color.argb(
                (int) lerp(Color.alpha(a), Color.alpha(b), t),
                (int) lerp(Color.red(a), Color.red(b), t),
                (int) lerp(Color.green(a), Color.green(b), t),
                (int) lerp(Color.blue(a), Color.blue(b), t));
    }

    private void stepPhysics() {
        long now = System.nanoTime();
        if (lastNanos == 0) lastNanos = now;
        float el = Math.min(0.05f, (now - lastNanos) / 1_000_000_000f);
        lastNanos = now;

        rot = (rot + el * 420f) % 360f;
        spinT += el;

        final float dt = 1f / 240f;
        final float c = 2f * curZeta * (float) Math.sqrt(curK);
        final float c2 = 2f * 0.5f * (float) Math.sqrt(200f);
        while (el > 0f) {
            v += (-curK * (p - pT) - c * v) * dt;
            p += v * dt;
            qv += (-curK * (q - qT) - c * qv) * dt;
            q += qv * dt;
            sv += (-200f * (s - 1f) - c2 * sv) * dt;
            s += sv * dt;
            el -= dt;
        }

        boolean settled = state != STATE_LOADING
                && Math.abs(p - pT) < 0.0005f && Math.abs(v) < 0.005f
                && Math.abs(q - qT) < 0.0005f && Math.abs(qv) < 0.005f
                && Math.abs(s - 1f) < 0.0005f && Math.abs(sv) < 0.005f;
        if (settled) {
            p = pT; v = 0f; q = qT; qv = 0f; s = 1f; sv = 0f;
            running = false;
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (running) stepPhysics();

        float w = getWidth(), h = getHeight();
        float sc = Math.min(w, h) / 24f;
        float pc = clamp01(p);
        float qc = clamp01(q);
        paint.setStrokeWidth(strokeDp * density / sc);

        canvas.save();
        canvas.translate((w - 24f * sc) / 2f, (h - 24f * sc) / 2f);
        canvas.scale(sc, sc);
        canvas.scale(s, s, 12f, 12f);

        float spinAlpha = clamp01(1f - qc * 1.6f);
        if (spinAlpha > 0f) {
            float ss = lerp(1f, 0.6f, qc);
            float sweep = 90f + 180f * (0.5f + 0.5f * (float) Math.sin(spinT * 4.5f));
            canvas.save();
            canvas.scale(ss, ss, 12f, 12f);
            paint.setColor(color);
            paint.setAlpha((int) (Color.alpha(color) * spinAlpha));
            canvas.drawArc(ring, rot, sweep, false, paint);
            canvas.restore();
        }

        if (q > 0.01f) {
            float qa = clamp01(q * 1.5f);
            canvas.save();
            canvas.scale(q, q, 12f, 12f);

            float trayAlpha = clamp01(1f - pc * 1.4f) * qa;
            if (trayAlpha > 0f) {
                tray.reset();
                tray.moveTo(4f, 16.5f);
                tray.lineTo(4f, 18f);
                tray.quadTo(4f, 20f, 6f, 20f);
                tray.lineTo(18f, 20f);
                tray.quadTo(20f, 20f, 20f, 18f);
                tray.lineTo(20f, 16.5f);
                canvas.save();
                canvas.translate(0f, lerp(0f, 3f, pc));
                paint.setColor(color);
                paint.setAlpha((int) (Color.alpha(color) * trayAlpha));
                canvas.drawPath(tray, paint);
                canvas.restore();
            }

            int c = lerpColor(color, doneColor, pc);
            paint.setColor(c);
            paint.setAlpha((int) (Color.alpha(c) * qa));

            head.reset();
            head.moveTo(lerp(7.5f, 6f, p), lerp(10.5f, 12.5f, p));
            head.lineTo(lerp(12f, 10.5f, p), lerp(15f, 17f, p));
            head.lineTo(lerp(16.5f, 18f, p), lerp(10.5f, 8f, p));
            canvas.drawPath(head, paint);

            if (pc < 0.98f) {
                float x = lerp(12f, 10.5f, p);
                canvas.drawLine(x, lerp(4f, 17f, Math.min(p, 1f)), x, lerp(15f, 17f, p), paint);
            }
            canvas.restore();
        }

        canvas.restore();

        if (running) postInvalidateOnAnimation();
    }
}
