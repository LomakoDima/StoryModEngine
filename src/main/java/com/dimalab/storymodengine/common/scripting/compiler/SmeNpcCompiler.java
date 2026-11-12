package com.dimalab.storymodengine.common.scripting.compiler;

import com.dimalab.storymodengine.api.entity.NpcBehavior;
import com.dimalab.storymodengine.common.entity.npc.NpcDefinition;
import com.dimalab.storymodengine.common.flow.Flow;
import com.dimalab.storymodengine.common.flow.registry.FlowRegistry;
import com.dimalab.storymodengine.common.entity.npc.template.NpcLogicRegistry;
import com.dimalab.storymodengine.common.scripting.ast.NpcDeclNode;
import com.dimalab.storymodengine.common.scripting.ast.NpcHandlerNode;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

import java.util.Locale;

public final class SmeNpcCompiler {

    private SmeNpcCompiler() {
    }

    public static boolean isLogicOnly(NpcDeclNode node) {
        return node.model() == null && node.skin() == null && node.behavior() == null && node.displayName() == null
                && node.attributes().isEmpty() && node.inventorySize() == 0 && node.x() == 0 && node.y() == 0 && node.z() == 0;
    }

    public static void compileLogic(NpcDeclNode node, CompileContext ctx) {
        java.util.Map<String, ResourceLocation> events = new java.util.HashMap<>();
        String base = "npc_logic/" + sanitize(node.name());
        if (!node.onInteract().isEmpty()) {
            ResourceLocation id = new ResourceLocation("storymodengine", base);
            FlowRegistry.register(id, new SequenceCompiler(ctx).compile(node.onInteract()));
            events.put(NpcLogicRegistry.INTERACT, id);
        }
        if (!node.onShiftInteract().isEmpty()) {
            ResourceLocation id = new ResourceLocation("storymodengine", base + "_shift");
            FlowRegistry.register(id, new SequenceCompiler(ctx).compile(node.onShiftInteract()));
            events.put(NpcLogicRegistry.SHIFT_INTERACT, id);
        }
        double nearRadius = 0;
        for (NpcHandlerNode handler : node.handlers()) {
            if (events.containsKey(handler.event())) {
                continue;
            }
            ResourceLocation id = new ResourceLocation("storymodengine", base + "_" + handler.event());
            FlowRegistry.register(id, new SequenceCompiler(ctx).compile(handler.body()));
            events.put(handler.event(), id);
            if (handler.event().equals(NpcLogicRegistry.NEAR)) {
                nearRadius = handler.radius();
            }
        }
        NpcLogicRegistry.register(node.name(), new NpcLogicRegistry.Logic(java.util.Map.copyOf(events), nearRadius));
    }

    public static NpcDefinition compile(NpcDeclNode node, CompileContext ctx) {
        compileLogic(node, ctx);
        ResourceLocation onInteractFlowId = null;
        if (!node.onInteract().isEmpty()) {
            Flow flow = new SequenceCompiler(ctx).compile(node.onInteract());
            onInteractFlowId = new ResourceLocation("storymodengine", "npc_interact/" + sanitize(node.name()));
            FlowRegistry.register(onInteractFlowId, flow);
        }
        ResourceLocation onShiftInteractFlowId = null;
        if (!node.onShiftInteract().isEmpty()) {
            Flow flow = new SequenceCompiler(ctx).compile(node.onShiftInteract());
            onShiftInteractFlowId = new ResourceLocation("storymodengine", "npc_interact/" + sanitize(node.name()) + "_shift");
            FlowRegistry.register(onShiftInteractFlowId, flow);
        }
        return new NpcDefinition(
                node.name(),
                node.model(),
                node.skin(),
                parseBehavior(node.behavior()),
                node.displayName() != null ? node.displayName() : node.name(),
                node.attributes(),
                new Vec3(node.x(), node.y(), node.z()),
                onInteractFlowId,
                onShiftInteractFlowId,
                node.inventorySize());
    }

    private static NpcBehavior parseBehavior(String text) {
        if (text == null) {
            return NpcBehavior.PASSIVE;
        }
        try {
            return NpcBehavior.valueOf(text.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return NpcBehavior.PASSIVE;
        }
    }

    private static String sanitize(String raw) {
        StringBuilder sanitized = new StringBuilder(raw.length());
        for (char c : raw.toLowerCase(Locale.ROOT).toCharArray()) {
            sanitized.append((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_' || c == '.' || c == '-' || c == '/' ? c : '_');
        }
        return sanitized.length() == 0 ? "npc" : sanitized.toString();
    }
}
