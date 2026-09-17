package com.dimalab.storymodengine.client.model.animator.expr;

@FunctionalInterface
public interface QueryAccessor {
    float apply(AnimEvalContext context);
}
