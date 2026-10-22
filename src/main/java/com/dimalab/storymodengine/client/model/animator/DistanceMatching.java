package com.dimalab.storymodengine.client.model.animator;

import com.dimalab.storymodengine.common.cinematic.curve.CurveChannel;
import com.dimalab.storymodengine.common.model.AnimationClip;

import java.util.Map;
import java.util.WeakHashMap;

public final class DistanceMatching {

    public static final float MAX_RATE = 2.5f;

    private static final float SAMPLE_RATE = 120f;
    private static final Map<CurveChannel, float[]> CACHE = new WeakHashMap<>();

    private DistanceMatching() {
    }

    public static float timeFor(AnimationClip clip, String curveName, float value) {
        CurveChannel channel = clip.meta().curves().get(curveName);
        if (channel == null || channel.isEmpty()) {
            return -1f;
        }
        float[] samples = CACHE.computeIfAbsent(channel, c -> sample(c, clip.duration()));
        float step = clip.duration() / (samples.length - 1);
        for (int i = 0; i < samples.length - 1; i++) {
            float a = samples[i];
            float b = samples[i + 1];
            if (value >= Math.min(a, b) && value <= Math.max(a, b)) {
                float span = b - a;
                float local = Math.abs(span) < 1e-6f ? 0f : (value - a) / span;
                return (i + local) * step;
            }
        }
        return -1f;
    }

    private static float[] sample(CurveChannel channel, float duration) {
        int count = Math.max(2, (int) Math.ceil(duration * SAMPLE_RATE) + 1);
        float[] out = new float[count];
        for (int i = 0; i < count; i++) {
            out[i] = channel.sample(duration * i / (count - 1), 0f);
        }
        return out;
    }
}
