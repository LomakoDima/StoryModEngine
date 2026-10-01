package com.dimalab.storymodengine.common.cinematic.track;

import java.util.List;

public record VideoTrack(List<Clip> clips) {

    public static final VideoTrack EMPTY = new VideoTrack(List.of());

    public VideoTrack {
        clips = List.copyOf(clips);
    }

    public boolean isEmpty() {
        return clips.isEmpty();
    }

    public record Clip(String video, int startTick, int durationTicks, double offset, float volume, String fit,
                       float opacity, int fadeInTicks, int fadeOutTicks) {

        public boolean isActiveAt(int tick) {
            return tick >= startTick && tick < startTick + durationTicks;
        }

        public int endTick() {
            return startTick + durationTicks;
        }

        public double mediaTime(int tick, float partialTick) {
            return offset + (tick + partialTick - startTick) / 20.0;
        }

        public float opacityAt(int tick, float partialTick) {
            float local = tick + partialTick - startTick;
            float value = opacity;
            if (fadeInTicks > 0 && local < fadeInTicks) {
                value *= Math.max(0f, local / fadeInTicks);
            }
            float remaining = startTick + durationTicks - (tick + partialTick);
            if (fadeOutTicks > 0 && remaining < fadeOutTicks) {
                value *= Math.max(0f, remaining / fadeOutTicks);
            }
            return Math.max(0f, Math.min(1f, value));
        }
    }
}
