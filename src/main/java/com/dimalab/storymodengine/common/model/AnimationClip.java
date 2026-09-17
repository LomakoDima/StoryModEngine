package com.dimalab.storymodengine.common.model;

import java.util.Map;

public record AnimationClip(String name, Map<Integer, AnimationData> nodes, float duration) {

    public static AnimationClip of(String name, Map<Integer, AnimationData> nodes) {
        float duration = 0f;
        for (AnimationData data : nodes.values()) {
            duration = Math.max(duration, data.duration());
        }
        return new AnimationClip(name, nodes, duration);
    }
}
