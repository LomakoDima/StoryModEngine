package com.dimalab.storymodengine.common.entity.npc;

import com.dimalab.storymodengine.api.entity.NpcAnimationMode;
import com.dimalab.storymodengine.api.scripting.annotation.StoryCommand;
import com.dimalab.storymodengine.common.entity.ModEntities;
import com.dimalab.storymodengine.common.entity.npc.template.NpcTemplate;
import com.dimalab.storymodengine.common.entity.npc.template.NpcTemplateApplier;
import com.dimalab.storymodengine.common.entity.npc.template.NpcTemplates;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.common.model.ModelDefinition;
import com.dimalab.storymodengine.common.model.physics.ModelPhysics;
import com.dimalab.storymodengine.common.scripting.ast.NpcAttributeSpec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;

public final class NpcScriptCommands {

    private NpcScriptCommands() {
    }

    @StoryCommand("npc_spawn")
    public static void npcSpawn(ServerPlayer player, String name) {
        spawnFromTemplate(player, name, name);
    }

    @StoryCommand("npc_spawn_as")
    public static void npcSpawnAs(ServerPlayer player, String templateName, String instanceName) {
        spawnFromTemplate(player, templateName, instanceName);
    }

    private static void spawnFromTemplate(ServerPlayer player, String templateName, String instanceName) {
        NpcDefinition template = NpcDefinitionRegistry.get(templateName);
        spawnTemplateAt(player.serverLevel(), templateName, instanceName, template == null ? player.position() : template.pos(), 0f);
    }

    public static NpcEntity spawnTemplateAt(ServerLevel level, String templateName, String instanceName, Vec3 pos, float yaw) {
        if (NpcLookup.resolve(level, instanceName) != null) {
            EngineLog.channel("Npc").warn("npc_spawn: '{}' is already alive in this level — not spawning a duplicate", instanceName);
            return null;
        }
        NpcDefinition definition = NpcDefinitionRegistry.get(templateName);
        if (definition == null) {
            NpcTemplate json = NpcTemplates.resolve(templateName);
            if (json != null) {
                return spawnJsonTemplate(level, json, instanceName, pos, yaw);
            }
        }
        if (definition == null) {
            EngineLog.channel("Npc").warn("npc_spawn: no npc declared under the name '{}'", templateName);
            return null;
        }
        ModelDefinition model = ModelPhysics.resolve(definition.model());
        if (model == null) {
            EngineLog.channel("Npc").warn("npc_spawn: '{}': no model named '{}'", templateName, definition.model());
            return null;
        }
        NpcEntity npc = ModEntities.NPC.get().create(level);
        if (npc == null) {
            EngineLog.channel("Npc").error("npc_spawn: '{}': could not create the entity", templateName);
            return null;
        }
        npc.moveTo(pos.x, pos.y, pos.z, yaw, 0f);
        npc.setYHeadRot(yaw);
        npc.setYBodyRot(yaw);
        npc.setModelName(definition.model());
        npc.setBehavior(definition.behavior());
        npc.setScriptName(instanceName);
        npc.setCustomName(Component.literal(definition.displayName()));
        npc.setCustomNameVisible(true);
        if (definition.skin() != null) {
            npc.setSkinOwner(definition.skin());
        }
        for (NpcAttributeSpec spec : definition.attributes()) {
            applyAttribute(npc, spec.attributeId(), spec.value(), "npc_spawn");
        }
        npc.setInventorySize(definition.inventorySize());
        level.addFreshEntity(npc);
        NpcLookup.register(level, instanceName, npc.getUUID());
        return npc;
    }

    public static NpcEntity spawnJsonTemplate(ServerLevel level, NpcTemplate template, String instanceName, Vec3 pos, float yaw) {
        NpcEntity npc = ModEntities.NPC.get().create(level);
        if (npc == null) {
            EngineLog.channel("Npc").error("npc_spawn: '{}': could not create the entity", template.id());
            return null;
        }
        npc.moveTo(pos.x, pos.y, pos.z, yaw, 0f);
        npc.setYHeadRot(yaw);
        npc.setYBodyRot(yaw);
        npc.setTemplateId(template.id());
        npc.setScriptName(instanceName);
        npc.setHome(BlockPos.containing(pos));
        NpcTemplateApplier.apply(npc, true);
        level.addFreshEntity(npc);
        NpcLookup.register(level, instanceName, npc.getUUID());
        return npc;
    }

    @StoryCommand("npc_despawn")
    public static void npcDespawn(ServerPlayer player, String name) {
        NpcEntity npc = resolve(player, name, "npc_despawn");
        if (npc == null) {
            return;
        }
        NpcLookup.unregister(player.serverLevel(), name);
        npc.discard();
    }

    @StoryCommand("npc_move_to")
    public static void npcMoveTo(ServerPlayer player, String name, double x, double y, double z) {
        NpcEntity npc = resolve(player, name, "npc_move_to");
        if (npc == null) {
            return;
        }
        npc.beginMovementChannel();
        npc.getNavigation().moveTo(x, y, z, 1.0D);
        npc.markScriptNavigationActive();
    }

    @StoryCommand("npc_follow_player")
    public static void npcFollowPlayer(ServerPlayer player, String name) {
        NpcEntity npc = resolve(player, name, "npc_follow_player");
        if (npc == null) {
            return;
        }
        npc.beginMovementChannel();
        npc.setFollowTarget(player.getUUID());
        npc.ensureFollowGoal();
    }

    @StoryCommand("npc_stop_move")
    public static void npcStopMove(ServerPlayer player, String name) {
        NpcEntity npc = resolve(player, name, "npc_stop_move");
        if (npc == null) {
            return;
        }
        npc.setFollowTarget(null);
        npc.beginMovementChannel();
    }

    @StoryCommand("npc_look_at_player")
    public static void npcLookAtPlayer(ServerPlayer player, String name) {
        NpcEntity npc = resolve(player, name, "npc_look_at_player");
        if (npc == null) {
            return;
        }
        npc.setLookOverridePlayer(player.getUUID());
    }

    @StoryCommand("npc_look_at_pos")
    public static void npcLookAtPos(ServerPlayer player, String name, double x, double y, double z) {
        NpcEntity npc = resolve(player, name, "npc_look_at_pos");
        if (npc == null) {
            return;
        }
        npc.setLookOverridePos(new Vec3(x, y, z));
    }

    @StoryCommand("npc_stop_look")
    public static void npcStopLook(ServerPlayer player, String name) {
        NpcEntity npc = resolve(player, name, "npc_stop_look");
        if (npc == null) {
            return;
        }
        npc.clearLookOverride();
    }

    @StoryCommand("npc_set_name")
    public static void npcSetName(ServerPlayer player, String name, String displayName) {
        NpcEntity npc = resolve(player, name, "npc_set_name");
        if (npc == null) {
            return;
        }
        npc.setCustomName(Component.literal(displayName));
        npc.setCustomNameVisible(true);
    }

    @StoryCommand("npc_set_attribute")
    public static void npcSetAttribute(ServerPlayer player, String name, String attributeId, double value) {
        NpcEntity npc = resolve(player, name, "npc_set_attribute");
        if (npc == null) {
            return;
        }
        applyAttribute(npc, attributeId, value, "npc_set_attribute");
    }

    private static void applyAttribute(NpcEntity npc, String attributeId, double value, String command) {
        Attribute attribute = ForgeRegistries.ATTRIBUTES.getValue(id(attributeId));
        if (attribute == null) {
            EngineLog.channel("Npc").warn("{}: unknown attribute id '{}'", command, attributeId);
            return;
        }
        AttributeInstance instance = npc.getAttribute(attribute);
        if (instance == null) {
            EngineLog.channel("Npc").warn("{}: '{}' is not a valid attribute for an npc", command, attributeId);
            return;
        }
        instance.setBaseValue(value);
    }

    @StoryCommand("npc_teleport")
    public static void npcTeleport(ServerPlayer player, String name, double x, double y, double z) {
        NpcEntity npc = resolve(player, name, "npc_teleport");
        if (npc == null) {
            return;
        }
        npc.beginMovementChannel();
        npc.teleportTo(x, y, z);
    }

    @StoryCommand("npc_teleport_rotated")
    public static void npcTeleportRotated(ServerPlayer player, String name, double x, double y, double z, double yaw, double pitch) {
        NpcEntity npc = resolve(player, name, "npc_teleport_rotated");
        if (npc == null) {
            return;
        }
        npc.beginMovementChannel();
        npc.teleportTo(x, y, z);
        npc.setYRot((float) yaw);
        npc.setXRot((float) pitch);
        npc.setYHeadRot((float) yaw);
        npc.yBodyRot = (float) yaw;
    }

    @StoryCommand("npc_teleport_dimension")
    public static void npcTeleportDimension(ServerPlayer player, String name, String dimensionId, double x, double y, double z) {
        NpcEntity npc = resolve(player, name, "npc_teleport_dimension");
        if (npc == null) {
            return;
        }
        ResourceLocation dimensionRl = ResourceLocation.tryParse(dimensionId);
        if (dimensionRl == null) {
            EngineLog.channel("Npc").warn("npc_teleport_dimension: '{}' is not a valid dimension id", dimensionId);
            return;
        }
        ServerLevel targetLevel = player.getServer().getLevel(ResourceKey.create(Registries.DIMENSION, dimensionRl));
        if (targetLevel == null) {
            EngineLog.channel("Npc").warn("npc_teleport_dimension: no loaded dimension '{}'", dimensionId);
            return;
        }
        ServerLevel sourceLevel = player.serverLevel();
        Entity moved = npc.changeDimension(targetLevel);
        if (moved instanceof NpcEntity movedNpc) {
            NpcLookup.unregister(sourceLevel, name);
            NpcLookup.register(targetLevel, name, movedNpc.getUUID());
            movedNpc.teleportTo(x, y, z);
        } else {
            EngineLog.channel("Npc").error("npc_teleport_dimension: '{}': dimension change did not return the moved entity", name);
        }
    }

    @StoryCommand("npc_give_main_hand")
    public static void npcGiveMainHand(ServerPlayer player, String name, String itemId, int count) {
        giveHand(player, name, itemId, count, EquipmentSlot.MAINHAND);
    }

    @StoryCommand("npc_give_off_hand")
    public static void npcGiveOffHand(ServerPlayer player, String name, String itemId, int count) {
        giveHand(player, name, itemId, count, EquipmentSlot.OFFHAND);
    }

    private static void giveHand(ServerPlayer player, String name, String itemId, int count, EquipmentSlot slot) {
        NpcEntity npc = resolve(player, name, "npc_give_" + slot.getName());
        if (npc == null) {
            return;
        }
        Item item = ForgeRegistries.ITEMS.getValue(id(itemId));
        if (item == null) {
            EngineLog.channel("Npc").warn("npc_give_{}: unknown item id '{}'", slot.getName(), itemId);
            return;
        }
        npc.setItemSlot(slot, new ItemStack(item, count));
    }

    @StoryCommand("npc_drop_item")
    public static void npcDropItem(ServerPlayer player, String name, String itemId, int count) {
        NpcEntity npc = resolve(player, name, "npc_drop_item");
        if (npc == null) {
            return;
        }
        Item item = ForgeRegistries.ITEMS.getValue(id(itemId));
        if (item == null) {
            EngineLog.channel("Npc").warn("npc_drop_item: unknown item id '{}'", itemId);
            return;
        }
        ItemStack stack = new ItemStack(item, count);
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
    }

    @StoryCommand("npc_destroy_block")
    public static void npcDestroyBlock(ServerPlayer player, String name, double x, double y, double z) {
        NpcEntity npc = resolve(player, name, "npc_destroy_block");
        if (npc == null) {
            return;
        }
        BlockPos pos = BlockPos.containing(x, y, z);
        if (!player.serverLevel().destroyBlock(pos, true, npc, Block.UPDATE_ALL)) {
            EngineLog.channel("Npc").warn("npc_destroy_block: nothing at {} (already air) — nothing to destroy", pos);
        }
    }

    @StoryCommand("npc_use_block")
    public static void npcUseBlock(ServerPlayer player, String name, double x, double y, double z) {
        NpcEntity npc = resolve(player, name, "npc_use_block");
        if (npc == null) {
            return;
        }
        ServerLevel level = player.serverLevel();
        BlockPos pos = BlockPos.containing(x, y, z);
        BlockState state = level.getBlockState(pos);
        Block block = state.getBlock();
        if (block instanceof LeverBlock lever) {
            lever.pull(state, level, pos);
        } else if (block instanceof ButtonBlock button) {
            button.press(state, level, pos);
        } else if (block instanceof DoorBlock door) {
            door.setOpen(npc, level, state, pos, !state.getValue(DoorBlock.OPEN));
        } else {
            EngineLog.channel("Npc").warn("npc_use_block: block at {} is not a lever/button/door — unsupported", pos);
        }
    }

    @StoryCommand("npc_break_block")
    public static void npcBreakBlock(ServerPlayer player, String name, double x, double y, double z, boolean requireCorrectTool) {
        NpcEntity npc = resolve(player, name, "npc_break_block");
        if (npc == null) {
            return;
        }
        npc.beginMovementChannel();
        npc.setDestroyBlockRequireTool(requireCorrectTool);
        npc.setDestroyBlockTarget(BlockPos.containing(x, y, z));
        npc.ensureDestroyBlockGoal();
    }

    @StoryCommand("npc_place_block")
    public static void npcPlaceBlock(ServerPlayer player, String name, double x, double y, double z, String facing) {
        NpcEntity npc = resolve(player, name, "npc_place_block");
        if (npc == null) {
            return;
        }
        Direction direction = facing.isEmpty() ? Direction.UP : Direction.byName(facing);
        if (direction == null) {
            EngineLog.channel("Npc").warn("npc_place_block: unknown facing '{}'", facing);
            return;
        }
        npc.beginMovementChannel();
        npc.setPlaceBlockFacing(direction);
        npc.setPlaceBlockTarget(BlockPos.containing(x, y, z));
        npc.ensurePlaceBlockGoal();
    }

    @StoryCommand("npc_set_combat_weapon")
    public static void npcSetCombatWeapon(ServerPlayer player, String name, String itemId, boolean restorePrevious) {
        NpcEntity npc = resolve(player, name, "npc_set_combat_weapon");
        if (npc == null) {
            return;
        }
        npc.setCombatWeapon(itemId, restorePrevious);
    }

    @StoryCommand("npc_clear_combat_weapon")
    public static void npcClearCombatWeapon(ServerPlayer player, String name) {
        NpcEntity npc = resolve(player, name, "npc_clear_combat_weapon");
        if (npc == null) {
            return;
        }
        npc.clearCombatWeapon();
    }

    @StoryCommand("npc_set_target")
    public static void npcSetTarget(ServerPlayer player, String name, String targetPlayerName) {
        NpcEntity npc = resolve(player, name, "npc_set_target");
        if (npc == null) {
            return;
        }
        LivingEntity target = targetPlayerName.isEmpty() ? player : player.getServer().getPlayerList().getPlayerByName(targetPlayerName);
        if (target == null) {
            EngineLog.channel("Npc").warn("npc_set_target: no online player named '{}'", targetPlayerName);
            return;
        }
        npc.ensureAttackGoal();
        npc.setTarget(target);
    }

    @StoryCommand("npc_clear_target")
    public static void npcClearTarget(ServerPlayer player, String name) {
        NpcEntity npc = resolve(player, name, "npc_clear_target");
        if (npc == null) {
            return;
        }
        npc.setTarget(null);
    }

    @StoryCommand("npc_set_pickup")
    public static void npcSetPickup(ServerPlayer player, String name, boolean enabled) {
        NpcEntity npc = resolve(player, name, "npc_set_pickup");
        if (npc == null) {
            return;
        }
        npc.setCanPickUpLoot(enabled);
    }

    @StoryCommand("npc_collect_items")
    public static void npcCollectItems(ServerPlayer player, String name, String itemId, double radius) {
        NpcEntity npc = resolve(player, name, "npc_collect_items");
        if (npc == null) {
            return;
        }
        npc.beginMovementChannel();
        npc.setCanPickUpLoot(true);
        npc.setCollectRadius(radius);
        npc.setCollectFilter(itemId);
        npc.ensureCollectGoal();
    }

    @StoryCommand("npc_stop_collect")
    public static void npcStopCollect(ServerPlayer player, String name) {
        NpcEntity npc = resolve(player, name, "npc_stop_collect");
        if (npc == null) {
            return;
        }
        npc.setCollectFilter(null);
        npc.beginMovementChannel();
    }

    @StoryCommand("npc_play_once")
    public static void npcPlayOnce(ServerPlayer player, String name, String clip) {
        playClip(player, name, "npc_play_once", clip, NpcAnimationMode.ONCE);
    }

    @StoryCommand("npc_play_freeze")
    public static void npcPlayFreeze(ServerPlayer player, String name, String clip) {
        playClip(player, name, "npc_play_freeze", clip, NpcAnimationMode.FREEZE);
    }

    @StoryCommand("npc_play_looped")
    public static void npcPlayLooped(ServerPlayer player, String name, String clip) {
        playClip(player, name, "npc_play_looped", clip, NpcAnimationMode.LOOP);
    }

    @StoryCommand("npc_stop_animation")
    public static void npcStopAnimation(ServerPlayer player, String name) {
        NpcEntity npc = resolve(player, name, "npc_stop_animation");
        if (npc == null) {
            return;
        }
        npc.setAnimation("");
    }

    private static void playClip(ServerPlayer player, String name, String command, String clip, NpcAnimationMode mode) {
        NpcEntity npc = resolve(player, name, command);
        if (npc == null) {
            return;
        }
        ModelDefinition definition = ModelPhysics.resolve(npc.modelName());
        if (definition == null || definition.animation(clip) == null) {
            EngineLog.channel("Npc").warn("{}: '{}' has no animation named '{}'", command, name, clip);
            return;
        }
        npc.setAnimationMode(mode);
        npc.setAnimation(clip);
    }

    private static ResourceLocation id(String raw) {
        return raw.contains(":") ? new ResourceLocation(raw) : new ResourceLocation("minecraft", raw);
    }

    private static NpcEntity resolve(ServerPlayer player, String name, String command) {
        NpcEntity npc = NpcLookup.resolve(player.serverLevel(), name);
        if (npc == null) {
            EngineLog.channel("Npc").warn("{}: no live npc named '{}' in this level", command, name);
        }
        return npc;
    }
}
