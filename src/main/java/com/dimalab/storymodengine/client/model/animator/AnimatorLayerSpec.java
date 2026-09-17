package com.dimalab.storymodengine.client.model.animator;

import com.dimalab.storymodengine.api.model.LayerBlendMode;
import com.dimalab.storymodengine.client.model.animator.expr.AnimationExpression;

public sealed interface AnimatorLayerSpec permits ClipAnimationLayerSpec, AnimationControllerLayerSpec, ProceduralLayerSpec {
    String id();

    AnimationExpression weight();

    int priority();

    LayerBlendMode blendMode();

    BoneMask mask();

    float fadeIn();

    float fadeOut();
}
