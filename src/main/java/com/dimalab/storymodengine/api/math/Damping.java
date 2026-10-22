package com.dimalab.storymodengine.api.math;

public final class Damping {

    private static final float LN2 = 0.69314718f;
    private static final float EPSILON = 1e-5f;

    private Damping() {
    }

    public static float negExp(float x) {
        return 1f / (1f + x + 0.48f * x * x + 0.235f * x * x * x);
    }

    public static float decay(float current, float target, float halfLife, float dt) {
        if (halfLife <= EPSILON) {
            return target;
        }
        return target + (current - target) * negExp(LN2 * dt / halfLife);
    }

    public static float decayAngle(float current, float target, float halfLife, float dt) {
        if (halfLife <= EPSILON) {
            return target;
        }
        return current + wrapDegrees(target - current) * (1f - negExp(LN2 * dt / halfLife));
    }

    public static float wrapDegrees(float degrees) {
        float wrapped = degrees % 360f;
        if (wrapped >= 180f) {
            wrapped -= 360f;
        }
        if (wrapped < -180f) {
            wrapped += 360f;
        }
        return wrapped;
    }

    public static final class Spring {

        public float value;
        public float velocity;

        public Spring() {
        }

        public Spring(float value) {
            this.value = value;
        }

        public void reset(float value) {
            this.value = value;
            this.velocity = 0f;
        }

        public float update(float target, float halfLife, float dt) {
            float y = 2f * LN2 / (halfLife + EPSILON);
            float j0 = value - target;
            float j1 = velocity + j0 * y;
            float eydt = negExp(y * dt);
            value = eydt * (j0 + j1 * dt) + target;
            velocity = eydt * (velocity - j1 * y * dt);
            return value;
        }

        public float updateAngle(float target, float halfLife, float dt) {
            update(value + wrapDegrees(target - value), halfLife, dt);
            value = wrapDegrees(value);
            return value;
        }
    }
}
