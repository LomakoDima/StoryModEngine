package com.dimalab.storymodengine.common.cinematic.registry;

import com.dimalab.storymodengine.common.cinematic.CutsceneDefinition;
import net.minecraft.resources.ResourceLocation;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class CutsceneRegistry {

    private static final Map<ResourceLocation, CutsceneDefinition> DEFINITIONS = new ConcurrentHashMap<>();

    private CutsceneRegistry() {
    }

    public static void register(CutsceneDefinition definition) {
        DEFINITIONS.put(definition.id(), definition);
    }

    public static void unregister(ResourceLocation id) {
        DEFINITIONS.remove(id);
    }

    public static CutsceneDefinition get(ResourceLocation id) {
        return DEFINITIONS.get(id);
    }

    public static java.util.Set<ResourceLocation> ids() {
        return DEFINITIONS.keySet();
    }
}
