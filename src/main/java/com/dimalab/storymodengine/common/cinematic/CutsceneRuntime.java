package com.dimalab.storymodengine.common.cinematic;

import com.dimalab.storymodengine.api.cinematic.SkipPolicy;
import com.dimalab.storymodengine.api.cinematic.PlaybackState;
import com.dimalab.storymodengine.common.logging.EngineLog;

public final class CutsceneRuntime {

    private final CutsceneInstance instance;

    public CutsceneRuntime(CutsceneDefinition definition, CutsceneContext context) {
        this.instance = new CutsceneInstance(definition, context);
    }

    public CutsceneInstance instance() {
        return instance;
    }

    public void play() {
        instance.start();
        EngineLog.channel("Cinematic").info("Cutscene '{}' started", instance.definition().id());
    }

    public void pause() {
        instance.pause();
    }

    public void resume() {
        instance.resume();
    }

    public void stop() {
        if (instance.state() == PlaybackState.PLAYING || instance.state() == PlaybackState.PAUSED) {
            instance.cancel();
            EngineLog.channel("Cinematic").info("Cutscene '{}' cancelled", instance.definition().id());
        }
    }

    public boolean isPlaying() {
        return instance.state() == PlaybackState.PLAYING;
    }

    public PlaybackState state() {
        return instance.state();
    }

    public void setSpeed(float speed) {
        instance.setSpeed(speed);
    }

    public void seek(int tick) {
        instance.seek(tick);
    }

    public void jumpTo(String markerName) {
        Integer tick = instance.definition().timeline().markerTick(markerName);
        if (tick == null) {
            EngineLog.channel("Cinematic").warn(
                    "jumpTo('{}'): no such marker on cutscene '{}'", markerName, instance.definition().id());
            return;
        }
        instance.seek(tick);
    }

    public void restart() {
        instance.seek(0);
    }

    public void skip() {
        Timeline timeline = instance.definition().timeline();
        SkipPolicy policy = timeline.skipPolicy();
        switch (policy) {
            case NON_SKIPPABLE -> EngineLog.channel("Cinematic").debug(
                    "skip(): cutscene '{}' is NON_SKIPPABLE, ignoring", instance.definition().id());
            case SKIP_TO_MARKER -> {
                String marker = timeline.defaultSkipMarker();
                if (marker != null && timeline.markerTick(marker) != null) {
                    jumpTo(marker);
                } else {
                    instance.seek(timeline.durationTicks() - 1);
                }
            }
            default -> instance.seek(timeline.durationTicks() - 1);
        }
    }

    public void tickOnce() {
        PlaybackState before = instance.state();
        instance.advanceTick();
        if (before != PlaybackState.COMPLETED && instance.state() == PlaybackState.COMPLETED) {
            EngineLog.channel("Cinematic").info("Cutscene '{}' completed", instance.definition().id());
        }
    }
}
