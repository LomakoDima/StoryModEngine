package com.dimalab.storymodengine.common.cinematic.track;

import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.function.Consumer;

public final class ActionTrack {

    private final List<ActionCue> cues;

    public ActionTrack(List<ActionCue> cues) {
        this.cues = List.copyOf(cues);
    }

    public List<ActionCue> cues() {
        return cues;
    }

    public record ActionCue(int tick, Consumer<ServerPlayer> action) {
    }
}
