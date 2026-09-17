package com.dimalab.storymodengine.common.entity.npc;

import com.dimalab.storymodengine.api.entity.NpcBehavior;
import com.dimalab.storymodengine.common.scripting.ast.NpcAttributeSpec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

import java.util.List;

public record NpcDefinition(String name, String model, String skin, NpcBehavior behavior, String displayName,
                             List<NpcAttributeSpec> attributes, Vec3 pos, ResourceLocation onInteractFlowId,
                             ResourceLocation onShiftInteractFlowId, int inventorySize) {
}
