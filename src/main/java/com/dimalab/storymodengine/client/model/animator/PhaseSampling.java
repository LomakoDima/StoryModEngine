package com.dimalab.storymodengine.client.model.animator;

import com.dimalab.storymodengine.client.model.AnimationEvents;
import com.dimalab.storymodengine.client.model.animator.expr.AnimEvalContext;
import com.dimalab.storymodengine.client.model.animator.expr.AnimExpr;
import com.dimalab.storymodengine.client.model.animator.expr.AnimationExpression;

final class PhaseSampling {

    private PhaseSampling() {
    }

    static float time(AnimationExpression phase, AnimationPlayMode playMode, float duration, AnimEvalContext context) {
        float raw = AnimExpr.evalFloat(phase, context, 0f);
        float wrapped = playMode == AnimationPlayMode.LOOP ? raw - (float) Math.floor(raw) : Math.min(1f, Math.max(0f, raw));
        return wrapped * duration;
    }

    static void scanEvents(AnimEvalContext context, String clip, float previous, float current, float duration, boolean loop) {
        if (previous < 0f || duration <= 0f) {
            return;
        }
        if (current > previous) {
            AnimationEvents.scan(context, clip, previous, current, current, duration, false);
        } else if (loop && current < previous && previous - current > duration * 0.5f) {
            AnimationEvents.scan(context, clip, previous, current + duration, current, duration, true);
        }
    }
}
