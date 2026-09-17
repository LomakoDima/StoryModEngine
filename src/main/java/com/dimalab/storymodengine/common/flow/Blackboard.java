package com.dimalab.storymodengine.common.flow;

import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class Blackboard {

    private static final Map<String, Object> GLOBAL = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, Map<String, Object>> FLOW = new ConcurrentHashMap<>();

    private final ResourceLocation flowId;
    private final Map<String, Object> instance = new HashMap<>();
    private final Map<String, Object> node = new HashMap<>();

    public Blackboard(ResourceLocation flowId) {
        this.flowId = flowId;
    }

    @SuppressWarnings("unchecked")
    public <T> T get(Scope scope, String key) {
        return (T) mapFor(scope).get(key);
    }

    public <T> void set(Scope scope, String key, T value) {
        mapFor(scope).put(key, value);
    }

    private Map<String, Object> mapFor(Scope scope) {
        return switch (scope) {
            case GLOBAL -> GLOBAL;
            case FLOW -> FLOW.computeIfAbsent(flowId, id -> new ConcurrentHashMap<>());
            case INSTANCE -> instance;
            case NODE -> node;
        };
    }
}
