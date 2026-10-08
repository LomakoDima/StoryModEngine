package com.dimalab.storymodengine.client.model.animator;

import com.dimalab.storymodengine.client.model.AnimationEvents;
import com.dimalab.storymodengine.client.model.AnimationPose;
import com.dimalab.storymodengine.client.model.animator.expr.AnimEvalContext;
import com.dimalab.storymodengine.client.model.animator.expr.AnimExpr;
import com.dimalab.storymodengine.common.model.AnimationClip;

import java.util.Set;

public final class ClipLayer extends SpecLayer {

    private final ClipPlayback playback = new ClipPlayback();
    private boolean finished = false;
    private float phaseTime = -1f;

    public ClipLayer(ClipAnimationLayerSpec spec) {
        super(spec);
    }

    private ClipAnimationLayerSpec clipSpec() {
        return (ClipAnimationLayerSpec) spec();
    }

    @Override
    public float time() {
        return phaseTime >= 0f ? phaseTime : playback.time();
    }

    @Override
    public boolean finished() {
        return finished;
    }

    @Override
    public String clipName() {
        return clipSpec().animation();
    }

    @Override
    protected boolean accepts(AnimatorLayerSpec spec) {
        return spec instanceof ClipAnimationLayerSpec;
    }

    @Override
    public LayerPose sample(PoseTarget target, AnimEvalContext context) {
        ClipAnimationLayerSpec spec = clipSpec();
        AnimationClip animation = target.animation(spec.animation());
        if (animation == null) {
            return null;
        }
        if (spec.phase() != null) {
            return samplePhase(spec, animation, target, context);
        }
        float speed = AnimExpr.evalFloat(spec.speed(), context, 1f);
        float before = playback.time();
        boolean wasEnded = playback.ended();
        float rawAfter = before + speed * context.deltaTime * (playback.reversed() ? -1f : 1f);
        float sampleTime = playback.advance(animation.duration(), spec.playMode(), speed, context.deltaTime);
        if (!wasEnded) {
            AnimationEvents.scan(context, spec.animation(), before, rawAfter, playback.time(), animation.duration(),
                    spec.playMode() == AnimationPlayMode.LOOP);
        }

        float fadeOut = fadeOutScale(spec);
        if (playback.ended() && spec.removeOnEnd() && fadeOut <= 0f) {
            finished = true;
            return null;
        }

        Set<Integer> allowed = mask(target);
        AnimationPose reference = null;
        if (spec.referencePose() != null) {
            AnimationClip referenceClip = target.animation(spec.referencePose());
            if (referenceClip != null) {
                reference = AnimationPose.sample(referenceClip, 0f, allowed);
            }
        }
        return new LayerPose(AnimationPose.sample(animation, sampleTime, allowed), fadeOut, reference);
    }

    private LayerPose samplePhase(ClipAnimationLayerSpec spec, AnimationClip animation, PoseTarget target, AnimEvalContext context) {
        float duration = animation.duration();
        float sampleTime = PhaseSampling.time(spec.phase(), spec.playMode(), duration, context);
        PhaseSampling.scanEvents(context, spec.animation(), phaseTime, sampleTime, duration, spec.playMode() == AnimationPlayMode.LOOP);
        phaseTime = sampleTime;
        return new LayerPose(AnimationPose.sample(animation, sampleTime, mask(target)));
    }

    private float fadeOutScale(ClipAnimationLayerSpec spec) {
        if (spec.playMode() != AnimationPlayMode.ONCE || spec.fadeOut() <= 0f || !playback.ended()) {
            return 1f;
        }
        return Math.min(1f, Math.max(0f, 1f - playback.endElapsed() / spec.fadeOut()));
    }
}
