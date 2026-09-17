package com.dimalab.storymodengine.common.cinematic;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.Map;

public final class CutsceneContext {

    private final Level level;
    private final Player viewer;
    private final Map<String, Integer> actorEntityIds;

    public CutsceneContext(Level level, Player viewer, Map<String, Integer> actorEntityIds) {
        this.level = level;
        this.viewer = viewer;
        this.actorEntityIds = Map.copyOf(actorEntityIds);
    }

    public Level level() {
        return level;
    }

    public Player viewer() {
        return viewer;
    }

    public Integer actorEntityId(String key) {
        return actorEntityIds.get(key);
    }
}
