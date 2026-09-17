package com.dimalab.storymodengine.api.math;

import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class Angles {

    private Angles() {
    }

    public static Quaternionf fromYawPitch(float yawDegrees, float pitchDegrees) {
        return fromYawPitchRoll(yawDegrees, pitchDegrees, 0f);
    }

    public static Quaternionf fromYawPitchRoll(float yawDegrees, float pitchDegrees, float rollDegrees) {
        return new Quaternionf()
                .rotateY((float) Math.toRadians(-yawDegrees))
                .rotateX((float) Math.toRadians(pitchDegrees))
                .rotateZ((float) Math.toRadians(rollDegrees));
    }

    public static Quaternionf lookAt(Vector3f from, Vector3f to) {
        Vector3f direction = new Vector3f(to).sub(from);
        if (direction.lengthSquared() < 1e-8f) {
            return new Quaternionf();
        }
        direction.normalize();
        float pitch = (float) Math.toDegrees(Math.asin(Mth.clamp(-direction.y(), -1f, 1f)));
        float yaw = (float) Math.toDegrees(Math.atan2(-direction.x(), direction.z()));
        return fromYawPitch(yaw, pitch);
    }

    public static float[] toYawPitch(Quaternionf rotation) {
        Vec3Direction forward = Vec3Direction.rotate(0, 0, 1, rotation);
        float pitch = (float) Math.toDegrees(Math.asin(Mth.clamp(-forward.y(), -1f, 1f)));
        float yaw = (float) Math.toDegrees(Math.atan2(-forward.x(), forward.z()));
        return new float[]{yaw, pitch};
    }

    private record Vec3Direction(float x, float y, float z) {
        static Vec3Direction rotate(float x, float y, float z, Quaternionf q) {
            org.joml.Vector3f v = q.transform(new org.joml.Vector3f(x, y, z));
            return new Vec3Direction(v.x, v.y, v.z);
        }
    }
}
