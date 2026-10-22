package com.dimalab.storymodengine.common.model;

import com.dimalab.storymodengine.common.cinematic.curve.CurveChannel;

import java.util.Map;

public record ClipMeta(float stride, float speed, Map<String, Float> markers, Map<String, CurveChannel> curves) {

    public static final ClipMeta NONE = new ClipMeta(0f, 0f, Map.of(), Map.of());

    public ClipMeta {
        markers = Map.copyOf(markers);
        curves = Map.copyOf(curves);
    }

    public boolean isEmpty() {
        return stride <= 0f && speed <= 0f && markers.isEmpty() && curves.isEmpty();
    }

    public float marker(String name, float fallback) {
        Float value = markers.get(name);
        return value != null ? value : fallback;
    }

    public float curve(String name, float time, float fallback) {
        CurveChannel channel = curves.get(name);
        return channel == null || channel.isEmpty() ? fallback : channel.sample(time, fallback);
    }
}
