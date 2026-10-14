package com.dimalab.storymodengine.common.scripting.command;

import com.dimalab.storymodengine.api.scripting.annotation.StoryCommand;
import com.dimalab.storymodengine.common.item.ItemEvents;
import com.dimalab.storymodengine.common.logging.EngineLog;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;

public final class ItemStoryCommands {

    private ItemStoryCommands() {
    }

    private static ItemEvents.Context context(ServerPlayer player, String command) {
        ItemEvents.Context context = ItemEvents.context(player);
        if (context == null) {
            EngineLog.channel("SME").warn("{}: no item event for {} — use it inside an item onUse/onHit/onMine/onEat/onTick block", command, player.getGameProfile().getName());
        }
        return context;
    }

    private static LivingEntity target(ServerPlayer player, String command) {
        ItemEvents.Context context = context(player, command);
        if (context == null) return null;
        Entity target = context.target(player);
        if (target instanceof LivingEntity living && living.isAlive()) return living;
        return null;
    }

    private static MobEffect effect(String raw, String command) {
        ResourceLocation id = ResourceLocation.tryParse(raw.contains(":") ? raw : "minecraft:" + raw);
        MobEffect effect = id == null ? null : ForgeRegistries.MOB_EFFECTS.getValue(id);
        if (effect == null) EngineLog.channel("SME").warn("{}: unknown effect '{}'", command, raw);
        return effect;
    }

    @StoryCommand("damage_target")
    public static void damageTarget(ServerPlayer player, double amount) {
        LivingEntity target = target(player, "damage_target");
        if (target != null) target.hurt(player.damageSources().playerAttack(player), (float) amount);
    }

    @StoryCommand("ignite_target")
    public static void igniteTarget(ServerPlayer player, int seconds) {
        LivingEntity target = target(player, "ignite_target");
        if (target != null) target.setSecondsOnFire(seconds);
    }

    @StoryCommand("knockback_target")
    public static void knockbackTarget(ServerPlayer player, double strength) {
        LivingEntity target = target(player, "knockback_target");
        if (target == null) return;
        Vec3 away = target.position().subtract(player.position());
        target.knockback(strength, -away.x, -away.z);
    }

    @StoryCommand("effect_target")
    public static void effectTarget(ServerPlayer player, String effectId, int seconds, int level) {
        LivingEntity target = target(player, "effect_target");
        MobEffect effect = effect(effectId, "effect_target");
        if (target != null && effect != null) target.addEffect(new MobEffectInstance(effect, seconds * 20, Math.max(0, level - 1)), player);
    }

    @StoryCommand("effect_self")
    public static void effectSelf(ServerPlayer player, String effectId, int seconds, int level) {
        MobEffect effect = effect(effectId, "effect_self");
        if (effect != null) player.addEffect(new MobEffectInstance(effect, seconds * 20, Math.max(0, level - 1)));
    }

    @StoryCommand("heal_self")
    public static void healSelf(ServerPlayer player, double amount) {
        player.heal((float) amount);
    }

    @StoryCommand("damage_item")
    public static void damageItem(ServerPlayer player, int amount) {
        ItemEvents.Context context = context(player, "damage_item");
        if (context == null) return;
        ItemStack stack = context.stack();
        if (stack.isEmpty() || !stack.isDamageableItem()) return;
        EquipmentSlot slot = context.hand() == net.minecraft.world.InteractionHand.OFF_HAND ? EquipmentSlot.OFFHAND : EquipmentSlot.MAINHAND;
        stack.hurtAndBreak(amount, player, broken -> broken.broadcastBreakEvent(slot));
    }

    @StoryCommand("consume_item")
    public static void consumeItem(ServerPlayer player, int count) {
        ItemEvents.Context context = context(player, "consume_item");
        if (context == null || player.getAbilities().instabuild) return;
        context.stack().shrink(count);
    }

    @StoryCommand("item_cooldown")
    public static void itemCooldown(ServerPlayer player, int ticks) {
        ItemEvents.Context context = context(player, "item_cooldown");
        if (context != null && !context.stack().isEmpty()) player.getCooldowns().addCooldown(context.stack().getItem(), ticks);
    }
}
