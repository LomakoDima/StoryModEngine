package com.dimalab.storymodengine.common.cinematic.track;

import java.util.ArrayList;
import java.util.List;

public record PostFxTrack(List<Clip> clips) {

    public static final PostFxTrack EMPTY = new PostFxTrack(List.of());

    public PostFxTrack {
        clips = List.copyOf(clips);
    }

    public boolean isEmpty() {
        return clips.isEmpty();
    }

    public List<Clip> activeAt(int tick) {
        List<Clip> result = new ArrayList<>();
        for (Clip clip : clips) {
            if (clip.isActiveAt(tick)) {
                result.add(clip);
            }
        }
        return result;
    }

    public record Clip(String preset, int startTick, int durationTicks, float strength) {

        public boolean isActiveAt(int tick) {
            return tick >= startTick && tick < startTick + durationTicks;
        }

        public int endTick() {
            return startTick + durationTicks;
        }
    }
}
