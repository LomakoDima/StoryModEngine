package com.dimalab.storymodengine.client.model.animator;

import com.dimalab.storymodengine.client.model.animator.expr.AnimationExpression;

public record AnimationControllerTransitionSpec(
        String from,
        String to,
        AnimationExpression condition,
        AnimationExpression duration,
        int priority,
        Float exitTime
) {
    public static final String ANY_STATE = "__any__";

    public static AnimationControllerTransitionSpec of(String from, String to) {
        return new AnimationControllerTransitionSpec(from, to, AnimationExpression.TRUE, AnimationExpression.ZERO, 0, null);
    }

    public AnimationControllerTransitionSpec withCondition(AnimationExpression condition) {
        return new AnimationControllerTransitionSpec(from, to, condition, duration, priority, exitTime);
    }

    public AnimationControllerTransitionSpec withDuration(AnimationExpression duration) {
        return new AnimationControllerTransitionSpec(from, to, condition, duration, priority, exitTime);
    }

    public AnimationControllerTransitionSpec withPriority(int priority) {
        return new AnimationControllerTransitionSpec(from, to, condition, duration, priority, exitTime);
    }

    public AnimationControllerTransitionSpec withExitTime(Float exitTime) {
        return new AnimationControllerTransitionSpec(from, to, condition, duration, priority, exitTime);
    }
}
