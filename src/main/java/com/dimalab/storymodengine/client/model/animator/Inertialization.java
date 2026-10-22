package com.dimalab.storymodengine.client.model.animator;

import com.dimalab.storymodengine.client.model.AnimationPose;
import com.dimalab.storymodengine.client.model.BonePose;
import org.joml.AxisAngle4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

public final class Inertialization {

    private static final float EPSILON = 1e-5f;

    private final AnimationPose source;
    private final AnimationPose previous;
    private final float previousDelta;
    private final float duration;
    private final Map<Integer, BoneOffset> offsets = new LinkedHashMap<>();
    private boolean initialized;
    private float elapsed;
    private float length;

    public Inertialization(AnimationPose source, AnimationPose previous, float previousDelta, float duration) {
        this.source = source;
        this.previous = previous;
        this.previousDelta = previousDelta;
        this.duration = duration;
    }

    public boolean finished() {
        return initialized && elapsed >= length;
    }

    public AnimationPose apply(AnimationPose target, float deltaTime) {
        if (!initialized) {
            initialize(target);
        } else {
            elapsed += deltaTime;
        }
        if (offsets.isEmpty()) {
            return target;
        }
        AnimationPose result = copy(target);
        for (Map.Entry<Integer, BoneOffset> entry : offsets.entrySet()) {
            BoneOffset offset = entry.getValue();
            BonePose bone = result.bone(entry.getKey());
            if (offset.rotation != null) {
                float angle = offset.rotation.at(elapsed);
                Quaternionf base = bone.rotation != null ? bone.rotation : new Quaternionf();
                if (Math.abs(angle) > EPSILON) {
                    Quaternionf delta = new Quaternionf(new AxisAngle4f(angle, offset.rotationAxis));
                    bone.rotation = delta.mul(base, new Quaternionf()).normalize();
                } else if (bone.rotation == null) {
                    bone.rotation = base;
                }
            }
            if (offset.translation != null) {
                float distance = offset.translation.at(elapsed);
                Vector3f base = bone.translation != null ? bone.translation : new Vector3f();
                bone.translation = new Vector3f(offset.translationAxis).mul(distance).add(base);
            }
        }
        return result;
    }

    private void initialize(AnimationPose target) {
        initialized = true;
        elapsed = 0f;
        length = 0f;
        if (source == null || duration <= EPSILON) {
            return;
        }
        Set<Integer> ids = new LinkedHashSet<>();
        collect(source, ids);
        collect(target, ids);
        for (int id : ids) {
            BonePose from = source.get(id);
            BonePose to = target.get(id);
            BonePose before = previous != null ? previous.get(id) : null;
            BoneOffset offset = new BoneOffset();

            Quaternionf fromR = from != null && from.rotation != null ? from.rotation : new Quaternionf();
            Quaternionf toR = to != null && to.rotation != null ? to.rotation : new Quaternionf();
            if ((from != null && from.rotation != null) || (to != null && to.rotation != null)) {
                Quaternionf delta = new Quaternionf(fromR).mul(new Quaternionf(toR).invert()).normalize();
                if (delta.w < 0f) {
                    delta.set(-delta.x, -delta.y, -delta.z, -delta.w);
                }
                float angle = 2f * (float) Math.acos(Math.min(1f, delta.w));
                if (angle > 1e-4f) {
                    Vector3f axis = new Vector3f(delta.x, delta.y, delta.z).normalize();
                    float velocity = 0f;
                    if (before != null && before.rotation != null && previousDelta > EPSILON) {
                        Quaternionf motion = new Quaternionf(fromR).mul(new Quaternionf(before.rotation).invert()).normalize();
                        if (motion.w < 0f) {
                            motion.set(-motion.x, -motion.y, -motion.z, -motion.w);
                        }
                        float motionAngle = 2f * (float) Math.acos(Math.min(1f, motion.w));
                        if (motionAngle > 1e-5f) {
                            Vector3f motionAxis = new Vector3f(motion.x, motion.y, motion.z).normalize();
                            velocity = motionAxis.dot(axis) * motionAngle / previousDelta;
                        }
                    }
                    offset.rotation = Quintic.of(angle, velocity, duration);
                    offset.rotationAxis = axis;
                    length = Math.max(length, offset.rotation.end);
                }
            }

            Vector3f fromT = from != null && from.translation != null ? from.translation : new Vector3f();
            Vector3f toT = to != null && to.translation != null ? to.translation : new Vector3f();
            if ((from != null && from.translation != null) || (to != null && to.translation != null)) {
                Vector3f delta = new Vector3f(fromT).sub(toT);
                float distance = delta.length();
                if (distance > 1e-5f) {
                    Vector3f axis = delta.div(distance);
                    float velocity = 0f;
                    if (before != null && before.translation != null && previousDelta > EPSILON) {
                        velocity = new Vector3f(fromT).sub(before.translation).dot(axis) / previousDelta;
                    }
                    offset.translation = Quintic.of(distance, velocity, duration);
                    offset.translationAxis = axis;
                    length = Math.max(length, offset.translation.end);
                }
            }
            if (offset.rotation != null || offset.translation != null) {
                offsets.put(id, offset);
            }
        }
    }

    private static void collect(AnimationPose pose, Set<Integer> out) {
        if (pose == null) {
            return;
        }
        out.addAll(pose.boneIds());
    }

    private static AnimationPose copy(AnimationPose pose) {
        AnimationPose out = new AnimationPose();
        for (int id : pose.boneIds()) {
            BonePose from = pose.get(id);
            BonePose to = out.bone(id);
            to.translation = from.translation != null ? new Vector3f(from.translation) : null;
            to.rotation = from.rotation != null ? new Quaternionf(from.rotation) : null;
            to.scale = from.scale != null ? new Vector3f(from.scale) : null;
        }
        return out;
    }

    private static final class BoneOffset {
        Quintic rotation;
        Vector3f rotationAxis;
        Quintic translation;
        Vector3f translationAxis;
    }

    static final class Quintic {
        final float x0;
        final float v0;
        final float a0;
        final float a;
        final float b;
        final float c;
        final float end;

        private Quintic(float x0, float v0, float a0, float a, float b, float c, float end) {
            this.x0 = x0;
            this.v0 = v0;
            this.a0 = a0;
            this.a = a;
            this.b = b;
            this.c = c;
            this.end = end;
        }

        static Quintic of(float x0, float v0, float duration) {
            float velocity = Math.min(0f, v0);
            float end = duration;
            if (velocity < 0f) {
                end = Math.min(end, -5f * x0 / velocity);
            }
            if (end <= EPSILON) {
                return new Quintic(0f, 0f, 0f, 0f, 0f, 0f, 0f);
            }
            float t2 = end * end;
            float t3 = t2 * end;
            float t4 = t3 * end;
            float t5 = t4 * end;
            float a0 = Math.max(0f, (-8f * velocity * end - 20f * x0) / t2);
            float a = -(a0 * t2 + 6f * velocity * end + 12f * x0) / (2f * t5);
            float b = (3f * a0 * t2 + 16f * velocity * end + 30f * x0) / (2f * t4);
            float c = -(3f * a0 * t2 + 12f * velocity * end + 20f * x0) / (2f * t3);
            return new Quintic(x0, velocity, a0, a, b, c, end);
        }

        float at(float t) {
            if (t >= end) {
                return 0f;
            }
            float t2 = t * t;
            float t3 = t2 * t;
            return a * t3 * t2 + b * t2 * t2 + c * t3 + 0.5f * a0 * t2 + v0 * t + x0;
        }
    }
}
