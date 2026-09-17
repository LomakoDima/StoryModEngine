package com.dimalab.storymodengine.common.cinematic.titlecard;

import com.dimalab.storymodengine.api.cinematic.PlaybackState;

public final class TitleCardInstance {

    private final TitleCard definition;
    private final TitleCardContext context;
    private int currentTick;
    private PlaybackState state = PlaybackState.NOT_STARTED;

    public TitleCardInstance(TitleCard definition, TitleCardContext context) {
        this.definition = definition;
        this.context = context;
    }

    public TitleCard definition() {
        return definition;
    }

    public TitleCardContext context() {
        return context;
    }

    public int currentTick() {
        return currentTick;
    }

    public PlaybackState state() {
        return state;
    }

    void start() {
        currentTick = 0;
        state = PlaybackState.PLAYING;
    }

    void advanceTick() {
        if (state != PlaybackState.PLAYING) {
            return;
        }
        currentTick++;
        if (currentTick >= definition.totalTicks()) {
            state = PlaybackState.COMPLETED;
        }
    }

    void cancel() {
        if (state == PlaybackState.PLAYING) {
            state = PlaybackState.CANCELLED;
        }
    }
}
