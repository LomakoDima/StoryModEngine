package com.dimalab.storymodengine.common.scripting.compiler;

import com.dimalab.storymodengine.api.entity.NpcBehavior;
import com.dimalab.storymodengine.common.entity.npc.NpcDefinition;
import com.dimalab.storymodengine.common.flow.Flow;
import com.dimalab.storymodengine.common.flow.registry.FlowRegistry;
import com.dimalab.storymodengine.common.scripting.ast.NpcDeclNode;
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
        ResourceLocation onInteract = null;
        if (!node.onInteract().isEmpty()) {
            onInteract = new ResourceLocation("storymodengine", "npc_logic/" + sanitize(node.name()));
            FlowRegistry.register(onInteract, new SequenceCompiler(ctx).compile(node.onInteract()));
        }
        ResourceLocation onShift = null;
        if (!node.onShiftInteract().isEmpty()) {
            onShift = new ResourceLocation("storymodengine", "npc_logic/" + sanitize(node.name()) + "_shift");
            FlowRegistry.register(onShift, new SequenceCompiler(ctx).compile(node.onShiftInteract()));
        }
        com.dimalab.storymodengine.common.entity.npc.template.NpcLogicRegistry.register(node.name(),
                new com.dimalab.storymodengine.common.entity.npc.template.NpcLogicRegistry.Logic(onInteract, onShift));
    }

    public static NpcDefinition compile(NpcDeclNode node, CompileContext ctx) {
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
