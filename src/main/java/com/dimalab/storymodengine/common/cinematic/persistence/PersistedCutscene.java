package com.dimalab.storymodengine.common.cinematic.persistence;

import com.dimalab.storymodengine.common.cinematic.anchor.CutsceneAnchor;
import net.minecraft.resources.ResourceLocation;

import java.util.Map;

public record PersistedCutscene(ResourceLocation definitionId, int tick, Map<String, Integer> actorEntityIds,
                                CutsceneAnchor anchor) {

    public PersistedCutscene(ResourceLocation definitionId, int tick, Map<String, Integer> actorEntityIds) {
        this(definitionId, tick, actorEntityIds, CutsceneAnchor.RECORDED);
    }
}
