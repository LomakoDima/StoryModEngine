package com.dimalab.storymodengine.client.model.animator;

import com.dimalab.storymodengine.client.model.animator.expr.AnimationExpression;

public record AnimationControllerTransitionSpec(
        String from,
        String to,
        AnimationExpression condition,
        AnimationExpression duration,
        int priority,
        Float exitTime,
        boolean inertial
) {
    public static final String ANY_STATE = "__any__";

    public AnimationControllerTransitionSpec(String from, String to, AnimationExpression condition, AnimationExpression duration,
                                             int priority, Float exitTime) {
        this(from, to, condition, duration, priority, exitTime, false);
    }

    public static AnimationControllerTransitionSpec of(String from, String to) {
        return new AnimationControllerTransitionSpec(from, to, AnimationExpression.TRUE, AnimationExpression.ZERO, 0, null, false);
    }

    public AnimationControllerTransitionSpec withCondition(AnimationExpression condition) {
        return new AnimationControllerTransitionSpec(from, to, condition, duration, priority, exitTime, inertial);
    }

    public AnimationControllerTransitionSpec withDuration(AnimationExpression duration) {
        return new AnimationControllerTransitionSpec(from, to, condition, duration, priority, exitTime, inertial);
    }

    public AnimationControllerTransitionSpec withPriority(int priority) {
        return new AnimationControllerTransitionSpec(from, to, condition, duration, priority, exitTime, inertial);
    }

    public AnimationControllerTransitionSpec withExitTime(Float exitTime) {
        return new AnimationControllerTransitionSpec(from, to, condition, duration, priority, exitTime, inertial);
    }

    public AnimationControllerTransitionSpec withInertial(boolean inertial) {
        return new AnimationControllerTransitionSpec(from, to, condition, duration, priority, exitTime, inertial);
    }
}
