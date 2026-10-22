package com.dimalab.storymodengine.client.model.animator;

import com.dimalab.storymodengine.client.model.animator.expr.AnimationExpression;

public record AnimationControllerStateSpec(String id, String animation, AnimationPlayMode playMode, AnimationExpression speed,
                                           AnimationExpression phase, BlendSpaceSpec blendSpace, DistanceMatch distanceMatch) {

    public record DistanceMatch(String curve, AnimationExpression value) {
    }

    public AnimationControllerStateSpec(String id, String animation, AnimationPlayMode playMode, AnimationExpression speed,
                                        AnimationExpression phase) {
        this(id, animation, playMode, speed, phase, null, null);
    }

    public AnimationControllerStateSpec(String id, String animation, AnimationPlayMode playMode, AnimationExpression speed) {
        this(id, animation, playMode, speed, null, null, null);
    }

    public static AnimationControllerStateSpec of(String id, String animation) {
        return new AnimationControllerStateSpec(id, animation, AnimationPlayMode.LOOP, AnimationExpression.ONE, null, null, null);
    }

    public static AnimationControllerStateSpec ofBlendSpace(String id, BlendSpaceSpec blendSpace) {
        return new AnimationControllerStateSpec(id, null, AnimationPlayMode.LOOP, AnimationExpression.ONE, null, blendSpace, null);
    }

    public AnimationControllerStateSpec withPlayMode(AnimationPlayMode playMode) {
        return new AnimationControllerStateSpec(id, animation, playMode, speed, phase, blendSpace, distanceMatch);
    }

    public AnimationControllerStateSpec withSpeed(AnimationExpression speed) {
        return new AnimationControllerStateSpec(id, animation, playMode, speed, phase, blendSpace, distanceMatch);
    }

    public AnimationControllerStateSpec withPhase(AnimationExpression phase) {
        return new AnimationControllerStateSpec(id, animation, playMode, speed, phase, blendSpace, distanceMatch);
    }

    public AnimationControllerStateSpec withBlendSpace(BlendSpaceSpec blendSpace) {
        return new AnimationControllerStateSpec(id, animation, playMode, speed, phase, blendSpace, distanceMatch);
    }

    public AnimationControllerStateSpec withDistanceMatch(String curve, String value) {
        return new AnimationControllerStateSpec(id, animation, playMode, speed, phase, blendSpace,
                new DistanceMatch(curve, AnimationExpression.of(value)));
    }
}
