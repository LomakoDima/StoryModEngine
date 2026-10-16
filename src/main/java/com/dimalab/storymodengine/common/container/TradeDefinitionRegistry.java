package com.dimalab.storymodengine.common.container;

import com.dimalab.storymodengine.common.logging.EngineLog;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class TradeDefinitionRegistry {

    private static final Map<String, TradeDefinition> DEFINITIONS = new ConcurrentHashMap<>();

    private TradeDefinitionRegistry() {
    }

    public static void register(TradeDefinition definition) {
        if (DEFINITIONS.containsKey(definition.name())) {
            EngineLog.channel("Container").warn("trade '{}' declared more than once — the later declaration replaces the earlier one", definition.name());
        }
        DEFINITIONS.put(definition.name(), definition);
    }

    public static TradeDefinition get(String name) {
        return DEFINITIONS.get(name);
    }

    public static java.util.Set<String> names() {
        return java.util.Set.copyOf(DEFINITIONS.keySet());
    }
}
