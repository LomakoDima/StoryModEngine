package com.dimalab.storymodengine.common.model.track;

import java.util.Arrays;

public abstract class Track<T> {

    protected final float[] times;
    private final float duration;

    protected Track(float[] times) {
        this.times = times;
        this.duration = times.length == 0 ? 0f : times[times.length - 1];
    }

    public float duration() {
        return duration;
    }

    public boolean isEmpty() {
        return times.length == 0;
    }

    protected final int indexAt(float time) {
        int index = Arrays.binarySearch(times, time);
        return index >= 0 ? index : Math.max(-index - 2, 0);
    }

    protected final float localT(int i, float time) {
        float span = times[i + 1] - times[i];
        return span <= 0f ? 0f : Math.min(1f, Math.max(0f, (time - times[i]) / span));
    }

    public abstract T sample(float time);
}
