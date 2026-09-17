package com.dimalab.storymodengine.common.cinematic.state;

public record Subtitle(String text, int startTick, int endTick, String speaker,
                        int fadeInTicks, int fadeOutTicks, int rgbColor, Position position) {

    public Subtitle(String text, int startTick, int endTick, String speaker) {
        this(text, startTick, endTick, speaker, 0, 0, 0xFFFFFF, Position.BOTTOM);
    }

    public boolean isActiveAt(int tick) {
        return tick >= startTick && tick < endTick;
    }

    public float opacityAt(int tick) {
        if (!isActiveAt(tick)) {
            return 0f;
        }
        float elapsed = tick - startTick;
        float remaining = endTick - tick;
        float in = fadeInTicks <= 0 ? 1f : Math.min(1f, elapsed / fadeInTicks);
        float out = fadeOutTicks <= 0 ? 1f : Math.min(1f, remaining / fadeOutTicks);
        return Math.min(in, out);
    }

    public enum Position {
        BOTTOM, TOP
    }
}
