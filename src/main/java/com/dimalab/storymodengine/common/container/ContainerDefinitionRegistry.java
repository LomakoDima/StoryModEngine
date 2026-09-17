package com.dimalab.storymodengine.common.container;

import com.dimalab.storymodengine.common.logging.EngineLog;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class ContainerDefinitionRegistry {

    private static final Map<String, ContainerDefinition> DEFINITIONS = new ConcurrentHashMap<>();

    private ContainerDefinitionRegistry() {
    }

    public static void register(ContainerDefinition definition) {
        if (DEFINITIONS.containsKey(definition.name())) {
            EngineLog.channel("Container").warn("container '{}' declared more than once — the later declaration replaces the earlier one", definition.name());
        }
        DEFINITIONS.put(definition.name(), definition);
    }

    public static ContainerDefinition get(String name) {
        return DEFINITIONS.get(name);
    }
}
