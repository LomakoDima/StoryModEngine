package com.dimalab.storymodengine.client.model.animator;

import com.dimalab.storymodengine.client.model.AnimationPose;

public final class LayerPose {

    public final AnimationPose pose;
    public final float weightScale;
    public final AnimationPose reference;

    public LayerPose(AnimationPose pose) {
        this(pose, 1f, null);
    }

    public LayerPose(AnimationPose pose, float weightScale, AnimationPose reference) {
        this.pose = pose;
        this.weightScale = weightScale;
        this.reference = reference;
    }
}
