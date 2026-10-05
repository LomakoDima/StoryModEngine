package com.dimalab.storymodengine.common.cinematic.track;

import java.util.List;
import java.util.Set;

public record TakeTrack(List<Clip> clips) {

    public static final TakeTrack EMPTY = new TakeTrack(List.of());

    public TakeTrack {
        clips = List.copyOf(clips);
    }

    public boolean isEmpty() {
        return clips.isEmpty();
    }

    public record Pivot(double x, double y, double z, float yaw) {
    }

    public record Clip(String take, int startTick, int durationTicks, int offsetTicks, boolean followOrigin, Pivot pivot,
                       Set<Integer> excluded, boolean blocks, boolean sounds, boolean particles, boolean environment,
                       boolean hideLive, float volume) {

        public Clip {
            excluded = Set.copyOf(excluded);
        }

        public boolean isActiveAt(int tick) {
            return tick >= startTick && tick < startTick + durationTicks;
        }

        public int endTick() {
            return startTick + durationTicks;
        }

        public int takeTick(int tick) {
            return offsetTicks + Math.max(0, Math.min(tick, endTick() - 1) - startTick);
        }
    }
}
