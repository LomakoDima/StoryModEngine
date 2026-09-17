package com.dimalab.storymodengine.common.cinematic;

import com.dimalab.storymodengine.common.cinematic.track.CameraTrack;

public record Shot(int startTick, int durationTicks, CameraTrack camera, Transition transition, int transitionTicks) {

    public boolean isActiveAt(int tick) {
        return tick >= startTick && tick < startTick + durationTicks;
    }

    public enum Transition {
        CUT,
        CROSSFADE,
        FADE
    }
}
