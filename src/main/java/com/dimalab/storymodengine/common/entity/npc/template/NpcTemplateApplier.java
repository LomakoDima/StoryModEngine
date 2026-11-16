package com.dimalab.storymodengine.common.entity.npc.template;

import com.dimalab.storymodengine.api.entity.NpcAnimationMode;
import com.dimalab.storymodengine.api.entity.NpcBehavior;
import com.dimalab.storymodengine.api.entity.NpcHitboxMode;
import com.dimalab.storymodengine.common.container.SmeContainers;
import com.dimalab.storymodengine.common.dialogue.DialogueSystem;
import com.dimalab.storymodengine.common.dialogue.registry.DialogueRegistry;
import com.dimalab.storymodengine.common.entity.npc.NpcEntity;
import com.dimalab.storymodengine.common.flow.FlowManager;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.common.scripting.registry.ScriptingRegistryFacade;
import com.dimalab.storymodengine.common.shop.ShopSystem;
import com.google.gson.JsonElement;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class NpcTemplateApplier {

    private NpcTemplateApplier() {
    }

    public static NpcTemplate effective(NpcEntity npc) {
        NpcTemplate template = NpcTemplates.get(npc.templateId());
        return template == null ? null : template.withOverrides(npc.overrides());
    }

    public static boolean apply(NpcEntity npc, boolean firstSpawn) {
        NpcTemplate effective = effective(npc);
        if (effective == null) return false;
        NpcTemplate.Appearance a = effective.appearance();
        if (!a.model().isBlank()) npc.setModelName(a.model());
        npc.setSkinOwner(a.skin());
        npc.setCustomName(a.displayName().isBlank() ? null : Component.literal(a.displayName()));
        npc.setCustomNameVisible(a.nameVisible() && !a.displayName().isBlank());
        npc.setNpcScale(a.scale());
        if (a.bodyWidth() > 0f) npc.setBodyWidth(Math.min(a.bodyWidth(), 4f)); else npc.resetBodyWidth();
        npc.setHitboxMode(NpcHitboxMode.valueOf(a.hitbox().toUpperCase(Locale.ROOT)));
        npc.setAnimation(a.animation());
        npc.setAnimationMode(NpcAnimationMode.valueOf(a.animationMode().toUpperCase(Locale.ROOT)));
        npc.setGlowingTag(a.glowing());

        NpcTemplate.Stats s = effective.stats();
        AttributeInstance maxHealth = npc.getAttribute(Attributes.MAX_HEALTH);
        if (maxHealth != null) maxHealth.setBaseValue(s.health());
        Set<String> applied = new LinkedHashSet<>();
        for (Map.Entry<String, Double> entry : s.attributes().entrySet()) {
            if (setAttribute(npc, entry.getKey(), entry.getValue())) applied.add(entry.getKey());
        }
        for (String previous : npc.appliedAttributes()) {
            if (!applied.contains(previous)) resetAttribute(npc, previous);
        }
        npc.setAppliedAttributes(applied);
        npc.setInvulnerable(s.invulnerable());
        npc.setSilent(s.silent());
        npc.setNoGravity(s.noGravity());
        if (firstSpawn) npc.setHealth(npc.getMaxHealth());
        else if (npc.getHealth() > npc.getMaxHealth()) npc.setHealth(npc.getMaxHealth());

        String equipmentJson = effective.toJson().get("equipment").toString();
        if (firstSpawn || !equipmentJson.equals(npc.appliedEquipment())) {
            for (String slot : NpcTemplate.SLOTS) {
                npc.setItemSlot(slotOf(slot), effective.equipment().slot(slot).toStack());
            }
            npc.setAppliedEquipment(equipmentJson);
        }
        String weapon = effective.equipment().combatWeapon();
        npc.setCombatWeapon(weapon.isBlank() ? null : weapon, true);

        npc.setInventorySize(effective.inventory().size());
        if (firstSpawn) {
            for (int i = 0; i < effective.inventory().items().size() && i < npc.inventory().getContainerSize(); i++) {
                ItemStack stack = effective.inventory().items().get(i).toStack();
                if (!stack.isEmpty()) npc.inventory().setItem(i, stack);
            }
        }

        npc.setEffectiveTemplate(effective);
        NpcBehavior mode = NpcBehavior.valueOf(effective.behavior().mode().toUpperCase(Locale.ROOT));
        npc.setBehaviorConfig(mode, effective.behavior());
        return true;
    }

    public static void refreshAll(ResourceLocation templateId) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        if (!server.isSameThread()) {
            server.execute(() -> refreshAll(templateId));
            return;
        }
        int count = 0;
        for (ServerLevel level : server.getAllLevels()) {
            for (Entity entity : level.getAllEntities()) {
                if (!(entity instanceof NpcEntity npc) || npc.templateId() == null) continue;
                if (templateId != null && !templateId.equals(npc.templateId())) continue;
                if (apply(npc, false)) count++;
            }
        }
        if (count > 0) EngineLog.channel("Npc").info("Template {} applied to {} NPCs", templateId == null ? "*" : templateId, count);
    }

    public static boolean interact(NpcEntity npc, ServerPlayer player, boolean shift) {
        NpcTemplate effective = npc.effectiveTemplate();
        if (effective == null) return false;
        NpcTemplate.Action action = effective.interaction().onInteract();
        if (shift && !effective.interaction().onShiftInteract().isNone()) action = effective.interaction().onShiftInteract();
        String target = action.target().trim();
        if (action.isNone()) {
            return runLogic(npc, player, shift);
        }
        switch (action.type()) {
            case "dialogue" -> {
                var definition = ScriptingRegistryFacade.dialogue(target);
                if (definition == null) {
                    ResourceLocation id = ResourceLocation.tryParse(target);
                    definition = id == null ? null : DialogueRegistry.get(id);
                }
                if (definition == null) return warn(npc, "dialogue", target);
                DialogueSystem.start(player, definition);
                return true;
            }
            case "shop" -> {
                if (target.isEmpty()) return warn(npc, "shop", target);
                ShopSystem.open(player, target);
                return true;
            }
            case "trade" -> {
                if (target.isEmpty()) return warn(npc, "trade", target);
                SmeContainers.openTrade(player, npc, target);
                return true;
            }
            case "inventory" -> {
                SmeContainers.openNpcInventory(player, npc);
                return true;
            }
            case "flow" -> {
                ResourceLocation flow = target.isEmpty() ? null : ScriptingRegistryFacade.storyId(target);
                if (flow == null) return warn(npc, "flow", target);
                FlowManager.start(flow, player);
                return true;
            }
            case "script" -> {
                if (!runLogic(npc, player, shift)) return warn(npc, ".sme logic", effective.id().toString());
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    private static boolean runLogic(NpcEntity npc, ServerPlayer player, boolean shift) {
        NpcLogicRegistry.Logic logic = NpcLogicRegistry.forNpc(npc);
        if (logic == null) return false;
        ResourceLocation flow = shift && logic.onShiftInteract() != null ? logic.onShiftInteract() : logic.onInteract();
        if (flow == null) return false;
        FlowManager.start(flow, player, com.dimalab.storymodengine.common.scripting.api.SmeContext.of(com.dimalab.storymodengine.common.scripting.api.SmeContext.SELF, npc));
        return true;
    }

    private static boolean warn(NpcEntity npc, String what, String target) {
        EngineLog.channel("Npc").warn("NPC {}: '{}' {} not found", npc.templateId(), what, target);
        return false;
    }

    public static EquipmentSlot slotOf(String slot) {
        return switch (slot) {
            case "head" -> EquipmentSlot.HEAD;
            case "chest" -> EquipmentSlot.CHEST;
            case "legs" -> EquipmentSlot.LEGS;
            case "feet" -> EquipmentSlot.FEET;
            case "offhand" -> EquipmentSlot.OFFHAND;
            default -> EquipmentSlot.MAINHAND;
        };
    }

    private static Attribute attribute(String id) {
        ResourceLocation location = ResourceLocation.tryParse(id.contains(":") ? id : "minecraft:" + id);
        return location == null ? null : ForgeRegistries.ATTRIBUTES.getValue(location);
    }

    private static boolean setAttribute(NpcEntity npc, String id, double value) {
        Attribute attribute = attribute(id);
        AttributeInstance instance = attribute == null ? null : npc.getAttribute(attribute);
        if (instance == null || !Double.isFinite(value)) {
            EngineLog.channel("Npc").warn("NPC {}: attribute {} is unavailable", npc.templateId(), id);
            return false;
        }
        instance.setBaseValue(value);
        return true;
    }

    private static void resetAttribute(NpcEntity npc, String id) {
        Attribute attribute = attribute(id);
        AttributeInstance instance = attribute == null ? null : npc.getAttribute(attribute);
        if (instance == null) return;
        var supplier = DefaultAttributes.getSupplier(com.dimalab.storymodengine.common.entity.ModEntities.NPC.get());
        instance.setBaseValue(supplier.hasAttribute(attribute) ? supplier.getBaseValue(attribute) : attribute.getDefaultValue());
    }

    public static String describe(JsonElement element) {
        return element == null ? "" : element.isJsonPrimitive() ? element.getAsString() : element.toString();
    }
}
