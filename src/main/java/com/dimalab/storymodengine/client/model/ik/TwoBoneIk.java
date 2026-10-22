package com.dimalab.storymodengine.client.model.ik;

import com.dimalab.storymodengine.client.model.RuntimeNode;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class TwoBoneIk {

    private static final float EPSILON = 1e-4f;
    private static final float FOLD_LIMIT = 0.12f;

    private TwoBoneIk() {
    }

    public static void solveLocal(Vector3f upper, Vector3f lower, Vector3f target, Vector3f pole,
                                  Quaternionf upperOut, Quaternionf lowerOut) {
        float a = upper.length();
        float b = lower.length();
        float distance = clamp(target.length(), Math.abs(a - b) + EPSILON, a + b - EPSILON);
        Vector3f u = new Vector3f(target).normalize();
        Vector3f v = new Vector3f(pole).sub(new Vector3f(u).mul(pole.dot(u)));
        if (v.lengthSquared() < 1e-8f) {
            v.set(0f, -1f, 0f);
        }
        v.normalize();
        float cosA = clamp((a * a + distance * distance - b * b) / (2f * a * distance), -1f, 1f);
        float angle = (float) Math.acos(cosA);
        Vector3f elbow = new Vector3f(u).mul(a * (float) Math.cos(angle)).add(new Vector3f(v).mul(a * (float) Math.sin(angle)));
        Vector3f reach = new Vector3f(u).mul(distance);
        upperOut.rotationTo(new Vector3f(upper).normalize(), new Vector3f(elbow).normalize());
        Vector3f currentLower = upperOut.transform(new Vector3f(lower).normalize());
        Vector3f wantedLower = new Vector3f(reach).sub(elbow).normalize();
        Quaternionf lowerWorld = new Quaternionf().rotationTo(currentLower, wantedLower);
        lowerOut.set(upperOut).conjugate().mul(lowerWorld).mul(upperOut);
    }

    public static boolean solveChain(RuntimeNode upper, RuntimeNode lower, Vector3f effectorLocal, Vector3f target,
                                     Vector3f pole, float weight) {
        return solveChain(upper, lower, effectorLocal, target, pole, weight, 0f);
    }

    public static boolean solveChain(RuntimeNode upper, RuntimeNode lower, Vector3f effectorLocal, Vector3f target,
                                     Vector3f pole, float weight, float softness) {
        if (weight <= 0f || lower.parent() != upper) {
            return false;
        }
        Vector3f a = upper.globalMatrix().getTranslation(new Vector3f());
        Vector3f b = lower.globalMatrix().getTranslation(new Vector3f());
        Vector3f c = lower.globalMatrix().transformPosition(new Vector3f(effectorLocal));
        float upperLength = b.distance(a);
        float lowerLength = c.distance(b);
        if (upperLength < EPSILON || lowerLength < EPSILON) {
            return false;
        }

        Vector3f toTarget = new Vector3f(target).sub(a);
        float distance = soften(toTarget.length(), upperLength + lowerLength, softness);
        distance = clamp(distance, Math.max(Math.abs(upperLength - lowerLength) + EPSILON, FOLD_LIMIT * (upperLength + lowerLength)),
                upperLength + lowerLength - EPSILON);
        if (toTarget.lengthSquared() < 1e-8f) {
            return false;
        }
        Vector3f u = new Vector3f(toTarget).normalize();

        Vector3f hint = new Vector3f(b).sub(a);
        hint.sub(new Vector3f(u).mul(hint.dot(u)));
        if (pole != null) {
            Vector3f polePerp = new Vector3f(pole).sub(new Vector3f(u).mul(pole.dot(u)));
            if (polePerp.lengthSquared() > 1e-4f) {
                hint.set(polePerp);
            }
        }
        if (hint.lengthSquared() < 1e-8f) {
            return false;
        }
        Vector3f v = hint.normalize();

        float cosA = clamp((upperLength * upperLength + distance * distance - lowerLength * lowerLength)
                / (2f * upperLength * distance), -1f, 1f);
        float angle = (float) Math.acos(cosA);
        Vector3f knee = new Vector3f(a)
                .add(new Vector3f(u).mul(upperLength * (float) Math.cos(angle)))
                .add(new Vector3f(v).mul(upperLength * (float) Math.sin(angle)));
        Vector3f effector = new Vector3f(a).add(new Vector3f(u).mul(distance));

        Quaternionf upperDelta = new Quaternionf().rotationTo(
                new Vector3f(b).sub(a).normalize(), new Vector3f(knee).sub(a).normalize());
        Vector3f movedEffector = upperDelta.transform(new Vector3f(c).sub(a)).add(a);
        Quaternionf lowerDelta = new Quaternionf().rotationTo(
                new Vector3f(movedEffector).sub(knee).normalize(), new Vector3f(effector).sub(knee).normalize());

        Quaternionf parentRotation = parentRotation(upper);
        Quaternionf upperGlobal = new Quaternionf(parentRotation).mul(upper.rotation()).normalize();
        Quaternionf newUpperLocal = new Quaternionf(parentRotation).conjugate()
                .mul(upperDelta).mul(parentRotation).mul(upper.rotation()).normalize();
        Quaternionf newUpperGlobal = new Quaternionf(upperDelta).mul(upperGlobal).normalize();
        Quaternionf newLowerLocal = new Quaternionf(newUpperGlobal).conjugate()
                .mul(lowerDelta).mul(newUpperGlobal).mul(lower.rotation()).normalize();

        float w = Math.min(1f, weight);
        upper.rotation().slerp(newUpperLocal, w).normalize();
        lower.rotation().slerp(newLowerLocal, w).normalize();
        upper.updateHierarchy();
        return true;
    }

    public static float soften(float distance, float length, float softness) {
        if (softness <= 0f) {
            return distance;
        }
        float start = length - softness;
        if (distance <= start) {
            return distance;
        }
        return start + softness * (1f - (float) Math.exp(-(distance - start) / softness));
    }

    private static Quaternionf parentRotation(RuntimeNode node) {
        RuntimeNode parent = node.parent();
        if (parent == null) {
            return new Quaternionf();
        }
        Matrix4f global = parent.globalMatrix();
        return global.getUnnormalizedRotation(new Quaternionf()).normalize();
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
