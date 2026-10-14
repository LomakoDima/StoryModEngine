package com.dimalab.storymodengine.common.scripting.compiler;

import com.dimalab.storymodengine.common.flow.Flow;
import com.dimalab.storymodengine.common.flow.registry.FlowRegistry;
import com.dimalab.storymodengine.common.item.ItemEvents;
import com.dimalab.storymodengine.common.scripting.ast.ItemDeclNode;
import com.dimalab.storymodengine.common.scripting.ast.StmtNode;
import com.dimalab.storymodengine.common.scripting.registry.ScriptingRegistryFacade;
import net.minecraft.resources.ResourceLocation;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public final class SmeItemCompiler {

    private SmeItemCompiler() {
    }

    public static void compile(ItemDeclNode node, CompileContext ctx) {
        ResourceLocation itemId = ScriptingRegistryFacade.storyId(node.id());
        Map<ItemEvents.Event, ResourceLocation> flows = new EnumMap<>(ItemEvents.Event.class);
        for (Map.Entry<String, List<StmtNode>> handler : node.handlers().entrySet()) {
            ItemEvents.Event event = ItemEvents.Event.byKeyword(handler.getKey());
            if (event == null) continue;
            Flow flow = new SequenceCompiler(ctx).compile(handler.getValue());
            ResourceLocation flowId = ItemEvents.flowId(itemId, event);
            FlowRegistry.register(flowId, flow);
            flows.put(event, flowId);
        }
        ItemEvents.register(itemId, node.cooldown(), node.tickInterval(), flows);
    }
}
