package com.dimalab.storymodengine.common.cinematic;

import com.dimalab.storymodengine.common.cinematic.track.CameraSource;

public record Shot(int startTick, int durationTicks, CameraSource camera, Transition transition, int transitionTicks) {

    public boolean isActiveAt(int tick) {
        return tick >= startTick && tick < startTick + durationTicks;
    }

    public enum Transition {
        CUT,
        CROSSFADE,
        FADE
    }
}
