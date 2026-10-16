package com.dimalab.storymodengine.common.entity.npc.template;

import net.minecraft.resources.ResourceLocation;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class NpcLogicRegistry {

    public record Logic(ResourceLocation onInteract, ResourceLocation onShiftInteract) {
    }

    private static final Map<String, Logic> LOGIC = new ConcurrentHashMap<>();

    private NpcLogicRegistry() {
    }

    public static void register(String name, Logic logic) {
        LOGIC.put(name, logic);
    }

    public static Logic get(String name) {
        return name == null ? null : LOGIC.get(name);
    }

    public static Logic forTemplate(ResourceLocation templateId) {
        if (templateId == null) return null;
        Logic logic = LOGIC.get(templateId.toString());
        return logic != null ? logic : LOGIC.get(templateId.getPath());
    }
}
