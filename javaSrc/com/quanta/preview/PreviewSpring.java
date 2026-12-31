package com.quanta.preview;

import com.quanta.core.QuantaClient;
import com.quanta.core.QuantaLog;

import android.view.View;

import org.telegram.messenger.SharedConfig;

public class PreviewSpring {

    private final View owner;
    private final String logPrefix;
    private final Runnable apply;
    private final float[] pos;
    private final float[] vel;
    private final float[] target;
    private final float[] stiffness;
    private final float[] damping;
    private boolean frameRunning;
    private int frameGeneration;
    private long lastFrameTime;

    public PreviewSpring(View owner, String logPrefix, Runnable apply,
            float[] initial, float[] stiffness, float[] damping) {
        this.owner = owner;
        this.logPrefix = logPrefix;
        this.apply = apply;
        this.pos = initial.clone();
        this.target = initial.clone();
        this.vel = new float[initial.length];
        this.stiffness = stiffness;
        this.damping = damping;
    }

    public float pos(int channel) {
        return pos[channel];
    }

    public float target(int channel) {
        return target[channel];
    }

    public void setTargets(float[] newTargets, boolean animate,
            String detail) {
        boolean same = true;
        for (int i = 0; i < target.length; i++) {
            if (newTargets[i] != target[i]) {
                same = false;
                break;
            }
        }
        if (same && (frameRunning || settled())) {
            return;
        }
        System.arraycopy(newTargets, 0, target, 0, target.length);
        if (!animate || !SharedConfig.animationsEnabled()
                || !owner.isAttachedToWindow()) {
            snap();
            QuantaLog.i("QuantaNative", logPrefix + " snap " + detail
                + " animate=" + animate);
            return;
        }
        StringBuilder state = new StringBuilder();
        for (int i = 0; i < pos.length; i++) {
            state.append(" pos").append(i).append('=').append(pos[i])
                .append(" vel").append(i).append('=').append(vel[i]);
        }
        QuantaLog.i("QuantaNative", logPrefix + " start " + detail + state);
        scheduleFrame();
    }

    public void cancelDetach() {
        if (frameRunning) {
            QuantaLog.i("QuantaNative", logPrefix + " cancelled detach");
            snap();
        }
    }

    private boolean settled() {
        for (int i = 0; i < pos.length; i++) {
            if (pos[i] != target[i] || vel[i] != 0f) {
                return false;
            }
        }
        return true;
    }

    private void snap() {
        frameRunning = false;
        frameGeneration++;
        System.arraycopy(target, 0, pos, 0, pos.length);
        java.util.Arrays.fill(vel, 0f);
        apply.run();
    }

    private void scheduleFrame() {
        if (frameRunning) {
            return;
        }
        frameRunning = true;
        lastFrameTime = 0L;
        final int generation = ++frameGeneration;
        boolean posted = QuantaClient.postViewAnimation(owner, new Runnable() {
            @Override
            public void run() {
                if (generation == frameGeneration) {
                    runFrame();
                }
            }
        });
        if (!posted) {
            QuantaLog.w("QuantaNative",
                logPrefix + " frame post failed, snapping");
            snap();
        }
    }

    private void runFrame() {
        if (!frameRunning) {
            return;
        }
        if (!owner.isAttachedToWindow()
                || !SharedConfig.animationsEnabled()) {
            QuantaLog.i("QuantaNative", logPrefix + " cancelled"
                + " attached=" + owner.isAttachedToWindow());
            snap();
            return;
        }
        long now = System.nanoTime();
        float dt = lastFrameTime == 0L ? 1f / 60f
            : (now - lastFrameTime) / 1000000000f;
        lastFrameTime = now;
        dt = Math.max(1f / 240f, Math.min(1f / 30f, dt));
        int substeps = Math.max(1, (int) Math.ceil(dt / (1f / 240f)));
        float h = dt / substeps;
        for (int step = 0; step < substeps; step++) {
            for (int i = 0; i < pos.length; i++) {
                float accel = stiffness[i] * (target[i] - pos[i])
                    - 2f * damping[i] * (float) Math.sqrt(stiffness[i])
                        * vel[i];
                vel[i] += accel * h;
                pos[i] += vel[i] * h;
            }
        }
        apply.run();
        boolean active = false;
        for (int i = 0; i < pos.length; i++) {
            if (Math.abs(target[i] - pos[i]) > 0.001f
                    || Math.abs(vel[i]) > 0.01f) {
                active = true;
                break;
            }
        }
        if (!active) {
            snap();
            StringBuilder state = new StringBuilder();
            for (int i = 0; i < target.length; i++) {
                state.append(" target").append(i).append('=')
                    .append(target[i]);
            }
            QuantaLog.i("QuantaNative", logPrefix + " settled" + state);
            return;
        }
        final int generation = frameGeneration;
        boolean posted = QuantaClient.postViewAnimation(owner, new Runnable() {
            @Override
            public void run() {
                if (generation == frameGeneration) {
                    runFrame();
                }
            }
        });
        if (!posted) {
            QuantaLog.w("QuantaNative",
                logPrefix + " frame repost failed, snapping");
            snap();
        }
    }
}
