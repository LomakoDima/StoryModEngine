package com.dimalab.storymodengine.client.model.animator;

import com.dimalab.storymodengine.api.model.LayerBlendMode;
import com.dimalab.storymodengine.client.model.animator.expr.AnimEvalContext;
import com.dimalab.storymodengine.client.model.animator.expr.AnimExpr;

import java.util.Set;

public abstract class SpecLayer implements AnimationLayer {

    private AnimatorLayerSpec spec;
    private float age = 0f;

    protected SpecLayer(AnimatorLayerSpec initialSpec) {
        this.spec = initialSpec;
    }

    protected AnimatorLayerSpec spec() {
        return spec;
    }

    @Override
    public String id() {
        return spec.id();
    }

    @Override
    public int priority() {
        return spec.priority();
    }

    @Override
    public LayerBlendMode blendMode() {
        return spec.blendMode();
    }

    public float time() {
        return 0f;
    }

    public boolean reconfigure(AnimatorLayerSpec next) {
        if (!next.id().equals(spec.id()) || !accepts(next)) {
            return false;
        }
        spec = next;
        onReconfigured(next);
        return true;
    }

    @Override
    public float weight(AnimEvalContext context) {
        age += Math.max(0f, context.deltaTime);
        context.layerAge = age;
        context.layerTime = time();
        float declared = clamp01(AnimExpr.evalFloat(spec.weight(), context, 1f));
        context.layerWeight = declared;
        float fadeIn = spec.fadeIn() <= 0f ? 1f : clamp01(age / spec.fadeIn());
        return declared * fadeIn;
    }

    protected abstract boolean accepts(AnimatorLayerSpec spec);

    protected void onReconfigured(AnimatorLayerSpec spec) {
    }

    protected Set<Integer> mask(PoseTarget target) {
        return target.mask(spec.mask());
    }

    protected static float clamp01(float value) {
        return Math.min(1f, Math.max(0f, value));
    }
}
