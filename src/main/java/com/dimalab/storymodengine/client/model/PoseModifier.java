package com.dimalab.storymodengine.client.model;

import com.dimalab.storymodengine.client.model.animator.expr.AnimEvalContext;

@FunctionalInterface
public interface PoseModifier {

    void apply(ModelInstance instance, AnimEvalContext context);
}
