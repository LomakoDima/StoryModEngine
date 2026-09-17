package com.dimalab.storymodengine.common.entity.npc;

import com.dimalab.storymodengine.common.logging.EngineLog;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class NpcDefinitionRegistry {

    private static final Map<String, NpcDefinition> DEFINITIONS = new ConcurrentHashMap<>();

    private NpcDefinitionRegistry() {
    }

    public static void register(NpcDefinition definition) {
        if (DEFINITIONS.containsKey(definition.name())) {
            EngineLog.channel("Npc").warn("npc '{}' declared more than once — the later declaration replaces the earlier one", definition.name());
        }
        DEFINITIONS.put(definition.name(), definition);
    }

    public static NpcDefinition get(String name) {
        return DEFINITIONS.get(name);
    }

    public static Map<String, NpcDefinition> all() {
        return Map.copyOf(DEFINITIONS);
    }
}
