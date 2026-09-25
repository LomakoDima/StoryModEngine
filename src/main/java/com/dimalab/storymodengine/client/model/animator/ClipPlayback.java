package com.dimalab.storymodengine.client.model.animator;

public final class ClipPlayback {

    private float time = 0f;
    private boolean reversed = false;
    private boolean ended = false;
    private float endElapsed = 0f;

    public float time() {
        return time;
    }

    public boolean reversed() {
        return reversed;
    }

    public boolean ended() {
        return ended;
    }

    public float endElapsed() {
        return endElapsed;
    }

    public float advance(float duration, AnimationPlayMode playMode, float speed, float deltaTime) {
        if (duration <= 0f) {
            return 0f;
        }
        if (ended && playMode == AnimationPlayMode.ONCE) {
            endElapsed += Math.max(0f, deltaTime) * Math.abs(speed);
            return duration;
        }
        float rawTime = time + speed * deltaTime * (reversed ? -1f : 1f);
        WrappedTime result = wrapTime(rawTime, duration, playMode, reversed);
        time = result.time();
        reversed = result.reversed();
        ended = result.ended();
        endElapsed = (playMode == AnimationPlayMode.ONCE && result.ended()) ? Math.max(0f, rawTime - duration) : 0f;
        return result.sampleTime();
    }

    public record WrappedTime(float time, float sampleTime, boolean reversed, boolean ended) {
    }

    public static WrappedTime wrapTime(float time, float duration, AnimationPlayMode playMode, boolean reversed) {
        return switch (playMode) {
            case ONCE -> {
                float clamped = clamp(time, 0f, duration);
                yield new WrappedTime(clamped, clamped, false, time >= duration);
            }
            case LOOP -> {
                float wrapped = modPositive(time, duration);
                yield new WrappedTime(wrapped, wrapped, false, false);
            }
            case CLAMP_FOREVER -> {
                float clamped = clamp(time, 0f, duration);
                yield new WrappedTime(clamped, clamped, false, false);
            }
            case PING_PONG -> {
                float t = time;
                boolean r = reversed;
                while (t < 0f || t > duration) {
                    if (t > duration) {
                        t = duration - (t - duration);
                        r = !r;
                    } else {
                        t = -t;
                        r = !r;
                    }
                }
                yield new WrappedTime(t, t, r, false);
            }
        };
    }

    private static float modPositive(float value, float divisor) {
        return ((value % divisor) + divisor) % divisor;
    }

    private static float clamp(float value, float lo, float hi) {
        return Math.min(hi, Math.max(lo, value));
    }
}
