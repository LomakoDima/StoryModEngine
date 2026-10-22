package com.dimalab.storymodengine.client.model.animator;

import com.dimalab.storymodengine.api.math.Damping;
import com.dimalab.storymodengine.client.model.AnimationPose;
import com.dimalab.storymodengine.client.model.animator.expr.AnimEvalContext;
import com.dimalab.storymodengine.client.model.animator.expr.AnimExpr;
import com.dimalab.storymodengine.common.cinematic.curve.CurveChannel;
import com.dimalab.storymodengine.common.model.AnimationClip;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

public final class BlendSpaceSampler {

    public static final String STRIDE_WARP = "strideWarp";
    public static final String CLIP_SPEED = "clipSpeed";
    public static final String CYCLE_PHASE = "cyclePhase";

    public record Weighted(BlendSpaceSpec.Sample sample, float weight) {
    }

    private BlendSpaceSampler() {
    }

    public static List<Weighted> weights(BlendSpaceSpec spec, float vx, float vy) {
        List<Weighted> out = new ArrayList<>();
        if (spec.samples().isEmpty()) {
            return out;
        }
        float[] xs = distinct(spec.samples(), true);
        float[] ys = distinct(spec.samples(), false);

        int x0;
        int x1;
        float tx;
        if (xs.length == 1) {
            x0 = 0;
            x1 = 0;
            tx = 0f;
        } else {
            float value = spec.wrapX() ? Damping.wrapDegrees(vx) : Math.max(xs[0], Math.min(xs[xs.length - 1], vx));
            int found = -1;
            for (int i = 0; i < xs.length - 1; i++) {
                if (value >= xs[i] && value <= xs[i + 1]) {
                    found = i;
                    break;
                }
            }
            if (found >= 0) {
                x0 = found;
                x1 = found + 1;
                float span = xs[x1] - xs[x0];
                tx = span <= 0f ? 0f : (value - xs[x0]) / span;
            } else {
                x0 = xs.length - 1;
                x1 = 0;
                float span = xs[0] + 360f - xs[x0];
                float offset = value >= xs[x0] ? value - xs[x0] : value + 360f - xs[x0];
                tx = span <= 0f ? 0f : offset / span;
            }
        }

        int y0 = 0;
        int y1 = 0;
        float ty = 0f;
        if (ys.length > 1) {
            float value = Math.max(ys[0], Math.min(ys[ys.length - 1], vy));
            for (int j = 0; j < ys.length - 1; j++) {
                if (value >= ys[j] && value <= ys[j + 1]) {
                    y0 = j;
                    y1 = j + 1;
                    float span = ys[y1] - ys[y0];
                    ty = span <= 0f ? 0f : (value - ys[y0]) / span;
                    break;
                }
            }
        }

        add(out, spec, xs[x0], ys[y0], (1f - tx) * (1f - ty));
        add(out, spec, xs[x1], ys[y0], tx * (1f - ty));
        add(out, spec, xs[x0], ys[y1], (1f - tx) * ty);
        add(out, spec, xs[x1], ys[y1], tx * ty);

        float total = 0f;
        for (Weighted weighted : out) {
            total += weighted.weight();
        }
        if (total <= 0f) {
            out.clear();
            BlendSpaceSpec.Sample nearest = spec.samples().get(0);
            out.add(new Weighted(nearest, 1f));
            return out;
        }
        List<Weighted> normalized = new ArrayList<>(out.size());
        for (Weighted weighted : out) {
            normalized.add(new Weighted(weighted.sample(), weighted.weight() / total));
        }
        return normalized;
    }

    public static AnimationPose sample(BlendSpaceSpec spec, PoseTarget target, Set<Integer> allowed, AnimEvalContext context,
                                       float[] phase) {
        float vx = AnimExpr.evalFloat(spec.x(), context, 0f);
        float vy = spec.y() == null ? 0f : AnimExpr.evalFloat(spec.y(), context, 0f);
        List<Weighted> weights = weights(spec, vx, vy);

        float duration = 0f;
        float clipSpeed = 0f;
        float weightSum = 0f;
        List<AnimationClip> clips = new ArrayList<>(weights.size());
        for (Weighted weighted : weights) {
            AnimationClip clip = target.animation(weighted.sample().animation());
            clips.add(clip);
            if (clip == null) {
                continue;
            }
            duration += clip.duration() * weighted.weight();
            clipSpeed += clip.meta().speed() * weighted.weight();
            weightSum += weighted.weight();
        }
        if (weightSum <= 0f) {
            return new AnimationPose();
        }
        duration /= weightSum;
        clipSpeed /= weightSum;

        float rate = 1f;
        float actualSpeed = spec.speed() == null ? 0f : AnimExpr.evalFloat(spec.speed(), context, 0f);
        if (spec.speed() != null && clipSpeed > 0f) {
            rate = Math.max(spec.minRate(), Math.min(spec.maxRate(), actualSpeed / clipSpeed));
        }
        if (duration > 0f) {
            phase[0] += context.deltaTime * rate / duration;
            phase[0] -= (float) Math.floor(phase[0]);
        }

        AnimationPose result = null;
        float accumulated = 0f;
        for (int i = 0; i < weights.size(); i++) {
            AnimationClip clip = clips.get(i);
            float weight = weights.get(i).weight();
            if (clip == null || weight <= 0f) {
                continue;
            }
            float time = phase[0] * clip.duration();
            AnimationPose pose = AnimationPose.sample(clip, time, allowed);
            accumulated += weight;
            result = result == null ? pose : AnimationPose.mix(result, pose, weight / accumulated);
            for (Map.Entry<String, CurveChannel> curve : clip.meta().curves().entrySet()) {
                context.writeCurve(curve.getKey(), weight / weightSum * curve.getValue().sample(time, 0f));
            }
        }
        context.writeCurve(CYCLE_PHASE, phase[0]);
        if (clipSpeed > 0f && spec.speed() != null) {
            context.writeCurve(STRIDE_WARP, actualSpeed / (clipSpeed * rate));
            context.writeCurve(CLIP_SPEED, clipSpeed * rate);
        } else {
            context.writeCurve(STRIDE_WARP, 1f);
        }
        return result == null ? new AnimationPose() : result;
    }

    private static void add(List<Weighted> out, BlendSpaceSpec spec, float x, float y, float weight) {
        if (weight <= 1e-6f) {
            return;
        }
        for (BlendSpaceSpec.Sample sample : spec.samples()) {
            if (sample.x() == x && sample.y() == y) {
                for (int i = 0; i < out.size(); i++) {
                    if (out.get(i).sample() == sample) {
                        out.set(i, new Weighted(sample, out.get(i).weight() + weight));
                        return;
                    }
                }
                out.add(new Weighted(sample, weight));
                return;
            }
        }
    }

    private static float[] distinct(List<BlendSpaceSpec.Sample> samples, boolean x) {
        TreeSet<Float> values = new TreeSet<>();
        for (BlendSpaceSpec.Sample sample : samples) {
            values.add(x ? sample.x() : sample.y());
        }
        float[] out = new float[values.size()];
        int i = 0;
        for (Float value : values) {
            out[i++] = value;
        }
        return out;
    }
}
