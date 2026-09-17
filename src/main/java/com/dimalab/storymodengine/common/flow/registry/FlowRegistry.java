package com.dimalab.storymodengine.common.flow.registry;

import com.dimalab.storymodengine.common.flow.Flow;
import com.dimalab.storymodengine.common.flow.FlowDefinition;
import net.minecraft.resources.ResourceLocation;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class FlowRegistry {

    private static final Map<ResourceLocation, Flow> FLOWS = new ConcurrentHashMap<>();

    private FlowRegistry() {
    }

    public static void register(ResourceLocation id, Flow flow) {
        FLOWS.put(id, flow);
    }

    public static void register(FlowDefinition definition) {
        register(definition.id(), definition.graph());
    }

    public static Flow get(ResourceLocation id) {
        return FLOWS.get(id);
    }
}
