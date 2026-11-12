package com.dimalab.storymodengine.common.entity.npc.template;

import com.dimalab.storymodengine.common.entity.npc.NpcEntity;
import net.minecraft.resources.ResourceLocation;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class NpcLogicRegistry {

    public static final String INTERACT = "interact";
    public static final String SHIFT_INTERACT = "shift_interact";
    public static final String HIT = "hit";
    public static final String DEATH = "death";
    public static final String NEAR = "near";

    public record Logic(Map<String, ResourceLocation> events, double nearRadius) {

        public ResourceLocation onInteract() {
            return events.get(INTERACT);
        }

        public ResourceLocation onShiftInteract() {
            return events.get(SHIFT_INTERACT);
        }

        public ResourceLocation event(String name) {
            return events.get(name);
        }

        public boolean has(String name) {
            return events.containsKey(name);
        }
    }

    private static final Map<String, Logic> LOGIC = new ConcurrentHashMap<>();

    private NpcLogicRegistry() {
    }

    public static void reset() {
        LOGIC.clear();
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

    public static Logic forNpc(NpcEntity npc) {
        Logic logic = forTemplate(npc.templateId());
        if (logic != null) return logic;
        String name = npc.scriptName();
        return name == null || name.isEmpty() ? null : LOGIC.get(name);
    }
}
