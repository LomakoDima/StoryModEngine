package com.dimalab.storymodengine.api.math.interp;

import com.dimalab.storymodengine.api.math.transform.Transform;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.joml.Vector4f;

public final class Interpolators {

    public static final Interpolator<Float> FLOAT = new Interpolator<>() {
        @Override
        public Float interpolate(Float start, Float end, float t) {
            return Mth.lerp(t, start, end);
        }
    };

    public static final Interpolator<Double> DOUBLE = new Interpolator<>() {
        @Override
        public Double interpolate(Double start, Double end, float t) {
            return Mth.lerp((double) t, start, end);
        }
    };

    public static final Interpolator<Float> ANGLE_DEGREES = new Interpolator<>() {
        @Override
        public Float interpolate(Float start, Float end, float t) {
            return Mth.rotLerp(t, start, end);
        }
    };

    public static final Interpolator<Vector2f> VECTOR2F = new Interpolator<>() {
        @Override
        public Vector2f interpolate(Vector2f start, Vector2f end, float t) {
            return start.lerp(end, t, new Vector2f());
        }

        @Override
        public Vector2f interpolate(Vector2f start, Vector2f end, float t, Vector2f dest) {
            return start.lerp(end, t, dest);
        }
    };

    public static final Interpolator<Vector3f> VECTOR3F = new Interpolator<>() {
        @Override
        public Vector3f interpolate(Vector3f start, Vector3f end, float t) {
            return start.lerp(end, t, new Vector3f());
        }

        @Override
        public Vector3f interpolate(Vector3f start, Vector3f end, float t, Vector3f dest) {
            return start.lerp(end, t, dest);
        }
    };

    public static final Interpolator<Vector4f> VECTOR4F = new Interpolator<>() {
        @Override
        public Vector4f interpolate(Vector4f start, Vector4f end, float t) {
            return start.lerp(end, t, new Vector4f());
        }

        @Override
        public Vector4f interpolate(Vector4f start, Vector4f end, float t, Vector4f dest) {
            return start.lerp(end, t, dest);
        }
    };

    public static final Interpolator<Quaternionf> QUATERNION_SLERP = new Interpolator<>() {
        @Override
        public Quaternionf interpolate(Quaternionf start, Quaternionf end, float t) {
            return start.slerp(end, t, new Quaternionf());
        }

        @Override
        public Quaternionf interpolate(Quaternionf start, Quaternionf end, float t, Quaternionf dest) {
            return start.slerp(end, t, dest);
        }
    };

    public static final Interpolator<Quaternionf> QUATERNION_NLERP = new Interpolator<>() {
        @Override
        public Quaternionf interpolate(Quaternionf start, Quaternionf end, float t) {
            return start.nlerp(end, t, new Quaternionf());
        }

        @Override
        public Quaternionf interpolate(Quaternionf start, Quaternionf end, float t, Quaternionf dest) {
            return start.nlerp(end, t, dest);
        }
    };

    public static final Interpolator<Integer> ARGB_COLOR = new Interpolator<>() {
        @Override
        public Integer interpolate(Integer start, Integer end, float t) {
            return FastColor.ARGB32.lerp(t, start, end);
        }
    };

    public static final Interpolator<Transform> TRANSFORM = new Interpolator<>() {
        @Override
        public Transform interpolate(Transform start, Transform end, float t) {
            return Transform.from(start.toMojang().slerp(end.toMojang(), t));
        }
    };

    public static <T> Interpolator<T> step() {
        return (start, end, t) -> t >= 1f ? end : start;
    }

    private Interpolators() {
    }
}
