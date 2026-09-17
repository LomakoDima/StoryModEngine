package com.dimalab.storymodengine.client.model.animator;

import com.dimalab.storymodengine.api.model.LayerBlendMode;
import com.dimalab.storymodengine.client.model.animator.expr.AnimEvalContext;

public interface AnimationLayer {

    String id();

    default int priority() {
        return 0;
    }

    default LayerBlendMode blendMode() {
        return LayerBlendMode.OVERRIDE;
    }

    default boolean finished() {
        return false;
    }

    default float weight(AnimEvalContext context) {
        return 1f;
    }

    default String clipName() {
        return null;
    }

    LayerPose sample(PoseTarget target, AnimEvalContext context);

    static AnimationLayer forSpec(AnimatorLayerSpec spec) {
        if (spec instanceof ClipAnimationLayerSpec clipSpec) {
            return new ClipLayer(clipSpec);
        }
        if (spec instanceof AnimationControllerLayerSpec controllerSpec) {
            return new ControllerLayer(controllerSpec);
        }
        if (spec instanceof ProceduralLayerSpec proceduralSpec) {
            return new ProceduralLayer(proceduralSpec);
        }
        throw new IllegalArgumentException("unhandled spec type: " + spec.getClass());
    }
}
