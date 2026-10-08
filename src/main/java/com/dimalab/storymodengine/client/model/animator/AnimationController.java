package com.dimalab.storymodengine.client.model.animator;

import com.dimalab.storymodengine.client.model.AnimationEvents;
import com.dimalab.storymodengine.client.model.AnimationPose;
import com.dimalab.storymodengine.client.model.animator.expr.AnimEvalContext;
import com.dimalab.storymodengine.client.model.animator.expr.AnimExpr;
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
    private Transition transition;
    private String stateId;

    public AnimationController(AnimationControllerLayerSpec initialSpec) {
        this.spec = initialSpec;
    }

    public String stateId() {
        return stateId;
    }

    public float stateTime() {
        return stateId == null ? 0f : stateTimes.getOrDefault(stateId, 0f);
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
        if (stateId != null && !ids.contains(stateId)) {
            stateId = null;
            transition = null;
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
        AnimationControllerStateSpec current = findState(stateId);
        beginTransition(current, context);

        if (transition == null) {
            return sampleState(current, target, allowed, context);
        }

        transition.elapsed += context.deltaTime;
        float factor = transition.duration <= 0f ? 1f : clamp01(transition.elapsed / transition.duration);
        AnimationPose fromPose = sampleState(findState(transition.from), target, allowed, context);
        AnimationPose toPose = sampleState(findState(transition.to), target, allowed, context);

        if (factor >= 1f) {
            stateId = transition.to;
            transition = null;
        }
        return AnimationPose.mix(fromPose, toPose, factor);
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
        transition = new Transition(current.id(), selected.to(), duration);
        stateTimes.put(selected.to(), 0f);
        stateReversed.put(selected.to(), false);
    }

    private AnimationControllerStateSpec findState(String id) {
        for (AnimationControllerStateSpec state : spec.states()) {
            if (state.id().equals(id)) {
                return state;
            }
        }
        return spec.states().get(0);
    }

    private AnimationPose sampleState(AnimationControllerStateSpec state, PoseTarget target, Set<Integer> allowed, AnimEvalContext context) {
        AnimationClip animation = target.animation(state.animation());
        if (animation == null) {
            return new AnimationPose();
        }
        context.stateTime = stateTimes.getOrDefault(state.id(), 0f);
        if (state.phase() != null) {
            float previous = stateTimes.containsKey(state.id()) ? stateTimes.get(state.id()) : -1f;
            float sampleTime = PhaseSampling.time(state.phase(), state.playMode(), animation.duration(), context);
            PhaseSampling.scanEvents(context, state.animation(), previous, sampleTime, animation.duration(), state.playMode() == AnimationPlayMode.LOOP);
            stateTimes.put(state.id(), sampleTime);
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

        return AnimationPose.sample(animation, result.sampleTime(), allowed);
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
