package com.dimalab.storymodengine.common.cinematic.persistence;

import net.minecraft.resources.ResourceLocation;

import java.util.Map;

public record PersistedCutscene(ResourceLocation definitionId, int tick, Map<String, Integer> actorEntityIds) {
}
