package com.dimalab.storymodengine.common.model;

import com.dimalab.storymodengine.common.model.track.QuatTrack;
import com.dimalab.storymodengine.common.model.track.Vec3Track;

public final class AnimationData {

    public Vec3Track translation;
    public QuatTrack rotation;
    public Vec3Track scale;

    public float duration() {
        float max = 0f;
        if (translation != null) {
            max = Math.max(max, translation.duration());
        }
        if (rotation != null) {
            max = Math.max(max, rotation.duration());
        }
        if (scale != null) {
            max = Math.max(max, scale.duration());
        }
        return max;
    }
}
