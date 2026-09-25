package com.dimalab.storymodengine.common.cinematic.track;

import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class VfxTrack {

    private final List<Cue> cues;

    public VfxTrack(List<Cue> cues) {
        this.cues = List.copyOf(cues);
    }

    public List<Cue> cues() {
        return cues;
    }

    public List<Cue> at(int tick) {
        List<Cue> found = new ArrayList<>();
        for (Cue cue : cues) {
            if (cue.tick() == tick) {
                found.add(cue);
            }
        }
        return found;
    }

    public boolean isEmpty() {
        return cues.isEmpty();
    }

    public enum Action {
        PLAY,
        STOP,
        PARAM,
        COLOR
    }

    public record Cue(int tick, Action action, String name, ResourceLocation effect, String actor, String bone,
                      Vector3f position, Vector3f offset, boolean follow, Map<String, Double> params,
                      String param, double value, boolean immediate) {
    }
}
