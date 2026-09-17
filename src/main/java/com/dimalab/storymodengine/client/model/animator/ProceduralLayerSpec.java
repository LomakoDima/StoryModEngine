package com.dimalab.storymodengine.client.model.animator;

import com.dimalab.storymodengine.api.model.LayerBlendMode;
import com.dimalab.storymodengine.client.model.animator.expr.AnimationExpression;

import java.util.List;

public record ProceduralLayerSpec(
        String id,
        List<ProceduralBoneTransformSpec> transforms,
        AnimationExpression weight,
        int priority,
        LayerBlendMode blendMode,
        BoneMask mask,
        float fadeIn,
        float fadeOut
) implements AnimatorLayerSpec {

    public ProceduralLayerSpec {
        transforms = List.copyOf(transforms);
    }

    public static ProceduralLayerSpec of(String id, List<ProceduralBoneTransformSpec> transforms) {
        return new ProceduralLayerSpec(id, transforms, AnimationExpression.ONE, 0, LayerBlendMode.ADDITIVE, BoneMask.FULL, 0f, 0f);
    }

    public ProceduralLayerSpec withWeight(AnimationExpression weight) {
        return new ProceduralLayerSpec(id, transforms, weight, priority, blendMode, mask, fadeIn, fadeOut);
    }

    public ProceduralLayerSpec withPriority(int priority) {
        return new ProceduralLayerSpec(id, transforms, weight, priority, blendMode, mask, fadeIn, fadeOut);
    }

    public ProceduralLayerSpec withBlendMode(LayerBlendMode blendMode) {
        return new ProceduralLayerSpec(id, transforms, weight, priority, blendMode, mask, fadeIn, fadeOut);
    }

    public ProceduralLayerSpec withMask(BoneMask mask) {
        return new ProceduralLayerSpec(id, transforms, weight, priority, blendMode, mask, fadeIn, fadeOut);
    }

    public ProceduralLayerSpec withFadeIn(float fadeIn) {
        return new ProceduralLayerSpec(id, transforms, weight, priority, blendMode, mask, fadeIn, fadeOut);
    }

    public ProceduralLayerSpec withFadeOut(float fadeOut) {
        return new ProceduralLayerSpec(id, transforms, weight, priority, blendMode, mask, fadeIn, fadeOut);
    }
}
