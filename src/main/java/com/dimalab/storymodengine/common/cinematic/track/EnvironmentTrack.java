package com.dimalab.storymodengine.common.cinematic.track;

import com.dimalab.storymodengine.common.cinematic.curve.CurveChannel;

public record EnvironmentTrack(CurveChannel time, CurveChannel weather) {

    public static final EnvironmentTrack EMPTY = new EnvironmentTrack(CurveChannel.EMPTY, CurveChannel.EMPTY);

    public static final int CLEAR = 0;
    public static final int RAIN = 1;
    public static final int THUNDER = 2;

    private static final float TICKS_PER_SECOND = 20f;
    public static final float DAY_LENGTH = 24000f;

    public boolean isEmpty() {
        return time.isEmpty() && weather.isEmpty();
    }

    public boolean hasTime() {
        return !time.isEmpty();
    }

    public boolean hasWeather() {
        return !weather.isEmpty();
    }

    public long timeAt(int tick, float partialTick) {
        float value = time.sample((tick + partialTick) / TICKS_PER_SECOND, 0f);
        long wrapped = (long) Math.floor(value) % (long) DAY_LENGTH;
        return wrapped < 0 ? wrapped + (long) DAY_LENGTH : wrapped;
    }

    public int weatherAt(int tick, float partialTick) {
        int value = Math.round(weather.sample((tick + partialTick) / TICKS_PER_SECOND, 0f));
        return Math.max(CLEAR, Math.min(THUNDER, value));
    }
}
