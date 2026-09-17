package com.dimalab.storymodengine.common.flow;

public final class Timeout {

    public static final Timeout NONE = new Timeout(-1);

    private final int ticks;
    private int elapsed;

    private Timeout(int ticks) {
        this.ticks = ticks;
    }

    public static Timeout ticks(int ticks) {
        if (ticks < 0) {
            throw new IllegalArgumentException("ticks must be >= 0");
        }
        return new Timeout(ticks);
    }

    public boolean isEnabled() {
        return ticks >= 0;
    }

    public boolean tick() {
        return isEnabled() && ++elapsed == ticks;
    }
}
