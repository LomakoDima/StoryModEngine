package com.dimalab.storymodengine.common.trigger.persistence;

import com.dimalab.storymodengine.api.capabilities.LevelCapability;
import net.minecraft.resources.ResourceLocation;

import java.util.HashSet;
import java.util.Set;

public final class TriggerGlobalStateData implements LevelCapability {

    public Set<ResourceLocation> fired = new HashSet<>();
}
