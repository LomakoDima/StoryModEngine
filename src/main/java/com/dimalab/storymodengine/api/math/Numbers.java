package com.dimalab.storymodengine.api.math;

public final class Numbers {

    private Numbers() {
    }

    public static float saturate(float v) {
        return v < 0f ? 0f : Math.min(v, 1f);
    }

    public static float smootherstep(float t) {
        float x = saturate(t);
        return x * x * x * (x * (x * 6f - 15f) + 10f);
    }

    public static boolean nearlyEqual(float a, float b, float epsilon) {
        return Math.abs(a - b) <= epsilon;
    }
}
