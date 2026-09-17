package com.dimalab.storymodengine.common.cinematic.clip;

import com.dimalab.storymodengine.common.cinematic.track.Track;

public record Clip<S>(int startTick, int durationTicks, Track<S> content) {

    public boolean isActiveAt(int tick) {
        return tick >= startTick && tick < startTick + durationTicks;
    }

    public S evaluate(int tick, float partialTick) {
        return content.evaluate(tick - startTick, partialTick);
    }
}
