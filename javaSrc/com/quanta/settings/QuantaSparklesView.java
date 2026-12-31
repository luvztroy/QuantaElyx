package com.quanta.settings;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.CornerPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

import org.telegram.messenger.SharedConfig;

import java.util.Random;

// Adapted from exteraGram StarParticlesView (SupportBannerCell config: white,
// no gradient, no blur, round effect, slow rotation, distribution placement),
// stripped of premium/client dependencies so older clients render it too.
public class QuantaSparklesView extends View {

    private static final int COUNT = 35;
    private final Bitmap[] stars = new Bitmap[3];
    private final Particle[] particles = new Particle[COUNT];
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Random random = new Random();
    private final boolean rtl;
    private float rotation;
    private long prevTime;
    private boolean placed;

    private static class Particle {
        float x, y, vecX, vecY, inProgress;
        int starIndex, alpha;
        long lifeTime;
    }

    public QuantaSparklesView(Context context, boolean rtl) {
        super(context);
        this.rtl = rtl;
        int[] sizes = {4, 12, 10};
        for (int i = 0; i < stars.length; i++) {
            stars[i] = starBitmap(dp(sizes[i]));
        }
        for (int i = 0; i < COUNT; i++) {
            particles[i] = new Particle();
        }
    }

    private int dp(float value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private Bitmap starBitmap(int size) {
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        int half = size >> 1;
        int mid = (int) (half * 0.98f);
        Path path = new Path();
        path.moveTo(0, half);
        path.lineTo(mid, mid);
        path.lineTo(half, 0);
        path.lineTo(size - mid, mid);
        path.lineTo(size, half);
        path.lineTo(size - mid, size - mid);
        path.lineTo(half, size);
        path.lineTo(mid, size - mid);
        path.close();
        Paint starPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        starPaint.setColor(0xFFFFFFFF);
        starPaint.setPathEffect(new CornerPathEffect(dp(1)));
        canvas.drawPath(path, starPaint);
        return bitmap;
    }

    private void genPosition(Particle particle, long time) {
        float width = getWidth();
        float height = getHeight();
        float zoneWidth = width * 0.55f;
        float zoneLeft = rtl ? 0 : width - zoneWidth;
        float bestX = zoneLeft + random.nextFloat() * zoneWidth;
        float bestY = random.nextFloat() * height;
        float bestDistance = 0;
        for (int k = 0; k < 10; k++) {
            float rx = zoneLeft + random.nextFloat() * zoneWidth;
            float ry = random.nextFloat() * height;
            float minDistance = Float.MAX_VALUE;
            for (Particle other : particles) {
                float dx = other.x - rx;
                float dy = other.y - ry;
                minDistance = Math.min(minDistance, dx * dx + dy * dy);
            }
            if (minDistance > bestDistance) {
                bestDistance = minDistance;
                bestX = rx;
                bestY = ry;
            }
        }
        particle.x = bestX;
        particle.y = bestY;
        double angle = Math.atan2(bestY - height / 2f, bestX - width / 2f);
        particle.vecX = (float) Math.cos(angle);
        particle.vecY = (float) Math.sin(angle);
        particle.starIndex = random.nextInt(stars.length);
        particle.alpha = (int) (255 * (0.5f + random.nextFloat() * 0.5f));
        particle.lifeTime = time + 2000 + random.nextInt(1000);
        particle.inProgress = 0;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w > 0 && h > 0) {
            long time = System.currentTimeMillis();
            for (Particle particle : particles) {
                genPosition(particle, time);
                particle.inProgress = random.nextFloat();
                particle.lifeTime += random.nextInt(2000);
            }
            placed = true;
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (!placed) {
            return;
        }
        long time = System.currentTimeMillis();
        long diff = Math.max(4, Math.min(50, time - prevTime));
        prevTime = time;
        boolean animated = false;
        try {
            animated = SharedConfig.animationsEnabled();
        } catch (Throwable ignored) {
        }
        if (animated) {
            rotation += 360f * (diff / 40000f);
        }
        float cx = rtl ? getWidth() * 0.27f : getWidth() * 0.73f;
        float cy = getHeight() / 2f;
        float cos = (float) Math.cos(Math.toRadians(rotation));
        float sin = (float) Math.sin(Math.toRadians(rotation));
        for (Particle particle : particles) {
            float dx = particle.x - cx;
            float dy = particle.y - cy;
            float drawX = cx + dx * cos - dy * sin;
            float drawY = cy + dx * sin + dy * cos;
            float outProgress = 0f;
            if (particle.lifeTime - time < 200) {
                outProgress = Math.max(0f, Math.min(1f,
                    1f - (particle.lifeTime - time) / 150f));
            }
            float scale = particle.inProgress;
            scale = 1f + 2.7f * (scale - 1f) * (scale - 1f) * (scale - 1f)
                + 1.7f * (scale - 1f) * (scale - 1f);
            Bitmap bitmap = stars[particle.starIndex];
            paint.setAlpha((int) (particle.alpha * (1f - outProgress)));
            canvas.save();
            canvas.translate(drawX, drawY);
            canvas.scale(scale, scale);
            canvas.drawBitmap(bitmap, -(bitmap.getWidth() >> 1),
                -(bitmap.getHeight() >> 1), paint);
            canvas.restore();
            if (animated) {
                float speed = dp(4) * (diff / 660f);
                particle.x += particle.vecX * speed;
                particle.y += particle.vecY * speed;
                if (particle.inProgress < 1f) {
                    particle.inProgress = Math.min(1f,
                        particle.inProgress + diff / 200f);
                }
                if (time > particle.lifeTime
                        || drawX < -dp(15) || drawX > getWidth() + dp(15)
                        || drawY < -dp(15) || drawY > getHeight() + dp(15)) {
                    genPosition(particle, time);
                }
            }
        }
        if (animated && isAttachedToWindow()) {
            postInvalidateOnAnimation();
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        prevTime = System.currentTimeMillis();
        invalidate();
    }
}
