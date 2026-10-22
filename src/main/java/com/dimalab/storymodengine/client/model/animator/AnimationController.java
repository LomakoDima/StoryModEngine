package com.dimalab.storymodengine.client.model.animator;

import com.dimalab.storymodengine.client.model.AnimationEvents;
import com.dimalab.storymodengine.client.model.AnimationPose;
import com.dimalab.storymodengine.client.model.animator.expr.AnimEvalContext;
import com.dimalab.storymodengine.client.model.animator.expr.AnimExpr;
import com.dimalab.storymodengine.common.cinematic.curve.CurveChannel;
import com.dimalab.storymodengine.common.model.AnimationClip;

import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

public final class AnimationController {

    private AnimationControllerLayerSpec spec;
    private final Map<String, Float> stateTimes = new LinkedHashMap<>();
    private final Map<String, Boolean> stateReversed = new LinkedHashMap<>();
    private final Map<String, float[]> blendPhases = new LinkedHashMap<>();
    private Transition transition;
    private Inertialization inertia;
    private String stateId;
    private AnimationPose lastOutput;
    private AnimationPose previousOutput;
    private float lastDelta;

    public AnimationController(AnimationControllerLayerSpec initialSpec) {
        this.spec = initialSpec;
    }

    public String stateId() {
        return stateId;
    }

    public float stateTime() {
        return stateId == null ? 0f : stateTimes.getOrDefault(stateId, 0f);
    }

    public boolean blending() {
        return transition != null || inertia != null;
    }

    public void configure(AnimationControllerLayerSpec next) {
        if (spec.equals(next)) {
            return;
        }
        spec = next;
        Set<String> ids = new HashSet<>();
        for (AnimationControllerStateSpec state : next.states()) {
            ids.add(state.id());
        }
        stateTimes.keySet().retainAll(ids);
        stateReversed.keySet().retainAll(ids);
        blendPhases.keySet().retainAll(ids);
        if (stateId != null && !ids.contains(stateId)) {
            stateId = null;
            transition = null;
            inertia = null;
        } else if (transition != null && (!ids.contains(transition.from) || !ids.contains(transition.to))) {
            transition = null;
        }
    }

    public AnimationPose sample(PoseTarget target, Set<Integer> allowed, AnimEvalContext context) {
        if (spec.states().isEmpty()) {
            return null;
        }
        if (stateId == null) {
            stateId = spec.entryState() != null ? spec.entryState() : spec.states().get(0).id();
        }
        beginTransition(findState(stateId), context);

        AnimationPose output;
        if (transition == null) {
            output = sampleState(findState(stateId), target, allowed, context, 1f);
        } else {
            transition.elapsed += context.deltaTime;
            float factor = transition.duration <= 0f ? 1f : clamp01(transition.elapsed / transition.duration);
            AnimationPose fromPose = sampleState(findState(transition.from), target, allowed, context, 1f - factor);
            AnimationPose toPose = sampleState(findState(transition.to), target, allowed, context, factor);
            if (factor >= 1f) {
                stateId = transition.to;
                transition = null;
            }
            output = AnimationPose.mix(fromPose, toPose, factor);
        }
        context.curveWeight = 1f;

        if (inertia != null) {
            output = inertia.apply(output, context.deltaTime);
            if (inertia.finished()) {
                inertia = null;
            }
        }
        previousOutput = lastOutput;
        lastOutput = output;
        lastDelta = context.deltaTime;
        return output;
    }

    private void beginTransition(AnimationControllerStateSpec current, AnimEvalContext context) {
        if (transition != null) {
            return;
        }
        float currentTime = stateTimes.getOrDefault(current.id(), 0f);
        context.stateTime = currentTime;

        Comparator<AnimationControllerTransitionSpec> order = Comparator
                .comparingInt(AnimationControllerTransitionSpec::priority).reversed()
                .thenComparing(AnimationControllerTransitionSpec::to);

        AnimationControllerTransitionSpec selected = spec.transitions().stream()
                .filter(t -> t.from().equals(current.id()) || t.from().equals(AnimationControllerTransitionSpec.ANY_STATE))
                .filter(t -> t.exitTime() == null || currentTime >= t.exitTime())
                .filter(t -> AnimExpr.evalBool(t.condition(), context, false))
                .sorted(order)
                .findFirst()
                .orElse(null);
        if (selected == null || selected.to().equals(current.id())) {
            return;
        }

        float duration = Math.max(0f, AnimExpr.evalFloat(selected.duration(), context, 0f));
        stateTimes.put(selected.to(), 0f);
        stateReversed.put(selected.to(), false);
        if (selected.inertial()) {
            inertia = lastOutput == null ? null : new Inertialization(lastOutput, previousOutput, lastDelta, duration);
            stateId = selected.to();
        } else {
            transition = new Transition(current.id(), selected.to(), duration);
        }
    }

    private AnimationControllerStateSpec findState(String id) {
        for (AnimationControllerStateSpec state : spec.states()) {
            if (state.id().equals(id)) {
                return state;
            }
        }
        return spec.states().get(0);
    }

    private AnimationPose sampleState(AnimationControllerStateSpec state, PoseTarget target, Set<Integer> allowed,
                                      AnimEvalContext context, float curveWeight) {
        context.curveWeight = curveWeight;
        context.stateTime = stateTimes.getOrDefault(state.id(), 0f);
        if (state.blendSpace() != null) {
            float[] phase = blendPhases.computeIfAbsent(state.id(), k -> new float[1]);
            stateTimes.put(state.id(), context.stateTime + context.deltaTime);
            return BlendSpaceSampler.sample(state.blendSpace(), target, allowed, context, phase);
        }
        AnimationClip animation = target.animation(state.animation());
        if (animation == null) {
            return new AnimationPose();
        }
        if (state.distanceMatch() != null && animation.meta().curves().containsKey(state.distanceMatch().curve())) {
            float previousTime = stateTimes.getOrDefault(state.id(), 0f);
            float value = AnimExpr.evalFloat(state.distanceMatch().value(), context, 0f);
            float matched = DistanceMatching.timeFor(animation, state.distanceMatch().curve(), value);
            float time = matched < previousTime
                    ? previousTime + context.deltaTime
                    : Math.min(matched, previousTime + context.deltaTime * DistanceMatching.MAX_RATE);
            time = Math.min(time, animation.duration());
            stateTimes.put(state.id(), time);
            writeCurves(animation, time, context);
            return AnimationPose.sample(animation, time, allowed);
        }
        if (state.phase() != null) {
            float previous = stateTimes.containsKey(state.id()) ? stateTimes.get(state.id()) : -1f;
            float sampleTime = PhaseSampling.time(state.phase(), state.playMode(), animation.duration(), context);
            PhaseSampling.scanEvents(context, state.animation(), previous, sampleTime, animation.duration(), state.playMode() == AnimationPlayMode.LOOP);
            stateTimes.put(state.id(), sampleTime);
            writeCurves(animation, sampleTime, context);
            return AnimationPose.sample(animation, sampleTime, allowed);
        }
        float speed = AnimExpr.evalFloat(state.speed(), context, 1f);

        float previousTime = stateTimes.getOrDefault(state.id(), 0f);
        boolean previousReversed = stateReversed.getOrDefault(state.id(), false);
        float rawTime = previousTime + speed * context.deltaTime * (previousReversed ? -1f : 1f);
        ClipPlayback.WrappedTime result = ClipPlayback.wrapTime(rawTime, animation.duration(), state.playMode(), previousReversed);
        stateTimes.put(state.id(), result.time());
        stateReversed.put(state.id(), result.reversed());
        AnimationEvents.scan(context, state.animation(), previousTime, rawTime, result.time(), animation.duration(),
                state.playMode() == AnimationPlayMode.LOOP);
        writeCurves(animation, result.sampleTime(), context);

        return AnimationPose.sample(animation, result.sampleTime(), allowed);
    }

    private static void writeCurves(AnimationClip animation, float time, AnimEvalContext context) {
        for (Map.Entry<String, CurveChannel> curve : animation.meta().curves().entrySet()) {
            context.writeCurve(curve.getKey(), curve.getValue().sample(time, 0f));
        }
    }

    private static float clamp01(float value) {
        return Math.min(1f, Math.max(0f, value));
    }

    private static final class Transition {
        final String from;
        final String to;
        final float duration;
        float elapsed = 0f;

        Transition(String from, String to, float duration) {
            this.from = from;
            this.to = to;
            this.duration = duration;
        }
    }
}
