package com.dimalab.storymodengine.client.model.animator;

import com.dimalab.storymodengine.client.model.animator.expr.AnimationExpression;

import java.util.List;

public record BlendSpaceSpec(
        AnimationExpression x,
        AnimationExpression y,
        boolean wrapX,
        List<Sample> samples,
        AnimationExpression speed,
        float minRate,
        float maxRate
) {

    public record Sample(float x, float y, String animation) {
    }

    public BlendSpaceSpec {
        samples = List.copyOf(samples);
    }

    public static BlendSpaceSpec of(String x, String y, boolean wrapX, List<Sample> samples) {
        return new BlendSpaceSpec(AnimationExpression.of(x), y == null ? null : AnimationExpression.of(y), wrapX, samples,
                null, 1f, 1f);
    }

    public BlendSpaceSpec withSpeed(String speed, float minRate, float maxRate) {
        return new BlendSpaceSpec(x, y, wrapX, samples, AnimationExpression.of(speed), minRate, maxRate);
    }
}
