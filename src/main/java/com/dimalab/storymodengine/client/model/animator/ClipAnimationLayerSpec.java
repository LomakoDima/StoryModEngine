package com.dimalab.storymodengine.client.model.animator;

import com.dimalab.storymodengine.api.model.LayerBlendMode;
import com.dimalab.storymodengine.client.model.animator.expr.AnimationExpression;

public record ClipAnimationLayerSpec(
        String id,
        String animation,
        AnimationPlayMode playMode,
        AnimationExpression speed,
        AnimationExpression weight,
        int priority,
        LayerBlendMode blendMode,
        BoneMask mask,
        float fadeIn,
        float fadeOut,
        String referencePose,
        boolean removeOnEnd,
        AnimationExpression phase
) implements AnimatorLayerSpec {

    public static ClipAnimationLayerSpec of(String id, String animation) {
        return new ClipAnimationLayerSpec(id, animation, AnimationPlayMode.ONCE, AnimationExpression.ONE,
                AnimationExpression.ONE, 0, LayerBlendMode.OVERRIDE, BoneMask.FULL, 0f, 0f, null, true, null);
    }

    public ClipAnimationLayerSpec withPlayMode(AnimationPlayMode playMode) {
        return new ClipAnimationLayerSpec(id, animation, playMode, speed, weight, priority, blendMode, mask, fadeIn, fadeOut, referencePose, removeOnEnd, phase);
    }

    public ClipAnimationLayerSpec withSpeed(AnimationExpression speed) {
        return new ClipAnimationLayerSpec(id, animation, playMode, speed, weight, priority, blendMode, mask, fadeIn, fadeOut, referencePose, removeOnEnd, phase);
    }

    public ClipAnimationLayerSpec withWeight(AnimationExpression weight) {
        return new ClipAnimationLayerSpec(id, animation, playMode, speed, weight, priority, blendMode, mask, fadeIn, fadeOut, referencePose, removeOnEnd, phase);
    }

    public ClipAnimationLayerSpec withPriority(int priority) {
        return new ClipAnimationLayerSpec(id, animation, playMode, speed, weight, priority, blendMode, mask, fadeIn, fadeOut, referencePose, removeOnEnd, phase);
    }

    public ClipAnimationLayerSpec withBlendMode(LayerBlendMode blendMode) {
        return new ClipAnimationLayerSpec(id, animation, playMode, speed, weight, priority, blendMode, mask, fadeIn, fadeOut, referencePose, removeOnEnd, phase);
    }

    public ClipAnimationLayerSpec withMask(BoneMask mask) {
        return new ClipAnimationLayerSpec(id, animation, playMode, speed, weight, priority, blendMode, mask, fadeIn, fadeOut, referencePose, removeOnEnd, phase);
    }

    public ClipAnimationLayerSpec withFadeIn(float fadeIn) {
        return new ClipAnimationLayerSpec(id, animation, playMode, speed, weight, priority, blendMode, mask, fadeIn, fadeOut, referencePose, removeOnEnd, phase);
    }

    public ClipAnimationLayerSpec withFadeOut(float fadeOut) {
        return new ClipAnimationLayerSpec(id, animation, playMode, speed, weight, priority, blendMode, mask, fadeIn, fadeOut, referencePose, removeOnEnd, phase);
    }

    public ClipAnimationLayerSpec withReferencePose(String referencePose) {
        return new ClipAnimationLayerSpec(id, animation, playMode, speed, weight, priority, blendMode, mask, fadeIn, fadeOut, referencePose, removeOnEnd, phase);
    }

    public ClipAnimationLayerSpec withPhase(AnimationExpression phase) {
        return new ClipAnimationLayerSpec(id, animation, playMode, speed, weight, priority, blendMode, mask, fadeIn, fadeOut, referencePose, removeOnEnd, phase);
    }

    public ClipAnimationLayerSpec withRemoveOnEnd(boolean removeOnEnd) {
        return new ClipAnimationLayerSpec(id, animation, playMode, speed, weight, priority, blendMode, mask, fadeIn, fadeOut, referencePose, removeOnEnd, phase);
    }
}
