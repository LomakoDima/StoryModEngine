package com.dimalab.storymodengine.common.quest;

import net.minecraft.resources.ResourceLocation;

import java.util.concurrent.ConcurrentHashMap;
import java.util.Map;

public final class QuestRegistry {

    private static final Map<ResourceLocation, QuestDefinition> DEFINITIONS = new ConcurrentHashMap<>();

    private QuestRegistry() {
    }

    public static void register(QuestDefinition definition) {
        DEFINITIONS.put(definition.id(), definition);
    }

    public static void unregister(ResourceLocation id) {
        DEFINITIONS.remove(id);
    }

    public static QuestDefinition get(ResourceLocation id) {
        return DEFINITIONS.get(id);
    }

    public static Map<ResourceLocation, QuestDefinition> all() {
        return Map.copyOf(DEFINITIONS);
    }
}
