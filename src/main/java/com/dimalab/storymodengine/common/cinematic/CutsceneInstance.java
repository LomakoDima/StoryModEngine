package com.dimalab.storymodengine.common.cinematic;

import com.dimalab.storymodengine.api.cinematic.PlaybackState;
import net.minecraft.util.Mth;

public final class CutsceneInstance {

    private final CutsceneDefinition definition;
    private final CutsceneContext context;
    private float cinematicTime;
    private int currentTick;
    private float speed = 1f;
    private PlaybackState state = PlaybackState.NOT_STARTED;

    public CutsceneInstance(CutsceneDefinition definition, CutsceneContext context) {
        this.definition = definition;
        this.context = context;
    }

    public CutsceneDefinition definition() {
        return definition;
    }

    public CutsceneContext context() {
        return context;
    }

    public int currentTick() {
        return currentTick;
    }

    public PlaybackState state() {
        return state;
    }

    public float speed() {
        return speed;
    }

    void start() {
        cinematicTime = 0f;
        currentTick = 0;
        state = PlaybackState.PLAYING;
    }

    void advanceTick() {
        if (state != PlaybackState.PLAYING) {
            return;
        }
        int duration = definition.timeline().durationTicks();
        cinematicTime += speed;
        currentTick = Math.min((int) cinematicTime, duration);
        if (currentTick >= duration) {
            state = PlaybackState.COMPLETED;
        }
    }

    void pause() {
        if (state == PlaybackState.PLAYING) {
            state = PlaybackState.PAUSED;
        }
    }

    void resume() {
        if (state == PlaybackState.PAUSED) {
            state = PlaybackState.PLAYING;
        }
    }

    void cancel() {
        if (state == PlaybackState.PLAYING || state == PlaybackState.PAUSED) {
            state = PlaybackState.CANCELLED;
        }
    }

    void setSpeed(float speed) {
        this.speed = Math.max(0.01f, speed);
    }

    void seek(int tick) {
        if (state != PlaybackState.PLAYING && state != PlaybackState.PAUSED) {
            return;
        }
        int lastTick = Math.max(0, definition.timeline().durationTicks() - 1);
        currentTick = Mth.clamp(tick, 0, lastTick);
        cinematicTime = currentTick;
    }
}
