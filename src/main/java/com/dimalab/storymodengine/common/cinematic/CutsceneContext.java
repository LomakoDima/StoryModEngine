package com.dimalab.storymodengine.common.cinematic;

import com.dimalab.storymodengine.common.cinematic.anchor.CutsceneAnchor;
import com.dimalab.storymodengine.common.cinematic.anchor.CutsceneFrame;
import com.dimalab.storymodengine.common.cinematic.anchor.CutsceneOrigin;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.Map;

public final class CutsceneContext {

    private final Level level;
    private final Player viewer;
    private final Map<String, Integer> actorEntityIds;
    private final CutsceneOrigin origin;
    private final CutsceneAnchor anchor;
    private CutsceneFrame frame;

    public CutsceneContext(Level level, Player viewer, Map<String, Integer> actorEntityIds) {
        this(level, viewer, actorEntityIds, CutsceneOrigin.IDENTITY, CutsceneAnchor.RECORDED);
    }

    public CutsceneContext(Level level, Player viewer, Map<String, Integer> actorEntityIds,
                           CutsceneOrigin origin, CutsceneAnchor anchor) {
        this.level = level;
        this.viewer = viewer;
        this.actorEntityIds = Map.copyOf(actorEntityIds);
        this.origin = origin == null ? CutsceneOrigin.IDENTITY : origin;
        this.anchor = anchor == null ? CutsceneAnchor.RECORDED : anchor;
        this.frame = this.anchor.resolve(this.origin, level, viewer);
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

    public CutsceneAnchor anchor() {
        return anchor;
    }

    public CutsceneFrame frame() {
        return frame;
    }

    public void refreshFrame() {
        if (anchor.follows()) {
            frame = anchor.resolve(origin, level, viewer);
        }
    }
}
