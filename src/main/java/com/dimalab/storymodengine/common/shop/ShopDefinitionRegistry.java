package com.dimalab.storymodengine.common.shop;

import com.dimalab.storymodengine.common.logging.EngineLog;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class ShopDefinitionRegistry {

    private static final Map<String, ShopDefinition> DEFINITIONS = new ConcurrentHashMap<>();

    private ShopDefinitionRegistry() {
    }

    public static void register(ShopDefinition definition) {
        if (DEFINITIONS.containsKey(definition.name())) {
            EngineLog.channel("Shop").warn("shop '{}' declared more than once — the later declaration replaces the earlier one", definition.name());
        }
        DEFINITIONS.put(definition.name(), definition);
    }

    public static ShopDefinition get(String name) {
        return DEFINITIONS.get(name);
    }

    public static Map<String, ShopDefinition> all() {
        return Map.copyOf(DEFINITIONS);
    }
}
