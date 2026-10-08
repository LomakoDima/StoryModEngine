package com.dimalab.storymodengine.client.model.animator;

import com.dimalab.storymodengine.client.model.animator.expr.AnimationExpression;

public record AnimationControllerStateSpec(String id, String animation, AnimationPlayMode playMode, AnimationExpression speed,
                                           AnimationExpression phase) {

    public AnimationControllerStateSpec(String id, String animation, AnimationPlayMode playMode, AnimationExpression speed) {
        this(id, animation, playMode, speed, null);
    }

    public static AnimationControllerStateSpec of(String id, String animation) {
        return new AnimationControllerStateSpec(id, animation, AnimationPlayMode.LOOP, AnimationExpression.ONE, null);
    }

    public AnimationControllerStateSpec withPlayMode(AnimationPlayMode playMode) {
        return new AnimationControllerStateSpec(id, animation, playMode, speed, phase);
    }

    public AnimationControllerStateSpec withSpeed(AnimationExpression speed) {
        return new AnimationControllerStateSpec(id, animation, playMode, speed, phase);
    }

    public AnimationControllerStateSpec withPhase(AnimationExpression phase) {
        return new AnimationControllerStateSpec(id, animation, playMode, speed, phase);
    }
}
