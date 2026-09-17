package com.dimalab.storymodengine.common.cinematic.titlecard;

import com.dimalab.storymodengine.api.cinematic.PlaybackState;
import com.dimalab.storymodengine.common.logging.EngineLog;

public final class TitleCardRuntime {

    private final TitleCardInstance instance;

    public TitleCardRuntime(TitleCard definition, TitleCardContext context) {
        this.instance = new TitleCardInstance(definition, context);
    }

    public TitleCardInstance instance() {
        return instance;
    }

    public void play() {
        instance.start();
        EngineLog.channel("Cinematic").info("TitleCard '{}' started", instance.definition().title().getString());
    }

    public void cancel() {
        if (instance.state() == PlaybackState.PLAYING) {
            instance.cancel();
            EngineLog.channel("Cinematic").info("TitleCard '{}' cancelled", instance.definition().title().getString());
        }
    }

    public boolean isComplete() {
        PlaybackState state = instance.state();
        return state == PlaybackState.COMPLETED || state == PlaybackState.CANCELLED;
    }

    public void tickOnce() {
        PlaybackState before = instance.state();
        instance.advanceTick();
        if (before != PlaybackState.COMPLETED && instance.state() == PlaybackState.COMPLETED) {
            EngineLog.channel("Cinematic").info("TitleCard '{}' completed", instance.definition().title().getString());
        }
    }
}
