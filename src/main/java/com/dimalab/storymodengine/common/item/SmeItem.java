package com.dimalab.storymodengine.common.item;

import com.google.common.collect.Multimap;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.common.ToolAction;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Consumer;

public class SmeItem extends Item implements SmeDefinedItem {

    private final ResourceLocation definitionId;
    private final ItemDefinition initial;

    public SmeItem(ItemDefinition definition) {
        super(new Item.Properties().stacksTo(definition.maxStack()));
        this.definitionId = definition.id();
        this.initial = definition;
    }

    @Override
    public ItemDefinition definition() {
        ItemDefinition current = ItemDefinitions.get(definitionId);
        return current != null ? current : initial;
    }

    @Override
    public Component getName(ItemStack stack) {
        return SmeItemBehavior.name(definition());
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
        super.appendHoverText(stack, level, lines, flag);
        SmeItemBehavior.tooltip(definition(), lines);
    }

    @Override
    public Rarity getRarity(ItemStack stack) {
        return SmeItemBehavior.rarity(definition());
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return definition().foil() || super.isFoil(stack);
    }

    @Override
    public boolean isFireResistant() {
        return definition().fireResistant();
    }

    @Override
    public boolean canBeHurtBy(DamageSource source) {
        return !definition().fireResistant() || !source.is(DamageTypeTags.IS_FIRE);
    }

    @Override
    public int getMaxStackSize(ItemStack stack) {
        return definition().maxStack();
    }

    @Override
    public int getMaxDamage(ItemStack stack) {
        return Math.max(0, definition().durability());
    }

    @Override
    public boolean isDamageable(ItemStack stack) {
        return definition().durability() > 0;
    }

    @Override
    public boolean isEnchantable(ItemStack stack) {
        return definition().durability() > 0 && definition().enchantability() > 0;
    }

    @Override
    public int getEnchantmentValue(ItemStack stack) {
        return definition().enchantability();
    }

    @Override
    public Multimap<Attribute, AttributeModifier> getAttributeModifiers(EquipmentSlot slot, ItemStack stack) {
        return SmeItemBehavior.attributes(definition(), slot);
    }

    @Override
    public float getDestroySpeed(ItemStack stack, BlockState state) {
        return SmeItemBehavior.destroySpeed(definition(), state);
    }

    @Override
    public boolean isCorrectToolForDrops(ItemStack stack, BlockState state) {
        return SmeItemBehavior.correctTool(definition(), state);
    }

    @Override
    public boolean canPerformAction(ItemStack stack, ToolAction action) {
        return SmeItemBehavior.canPerform(definition(), action);
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        ItemDefinition definition = definition();
        if (definition.weapon() != null || definition.tool() != null) {
            SmeItemBehavior.wear(stack, attacker, definition.weapon() != null ? 1 : 2, EquipmentSlot.MAINHAND);
        }
        SmeItemBehavior.fire(ItemEvents.Event.HIT, attacker, stack, InteractionHand.MAIN_HAND, target, target.blockPosition());
        return true;
    }

    @Override
    public boolean mineBlock(ItemStack stack, Level level, BlockState state, BlockPos pos, LivingEntity entity) {
        if (!level.isClientSide && state.getDestroySpeed(level, pos) != 0.0f) {
            ItemDefinition definition = definition();
            if (definition.tool() != null || definition.weapon() != null) {
                SmeItemBehavior.wear(stack, entity, definition.tool() != null ? 1 : 2, EquipmentSlot.MAINHAND);
            }
        }
        if (!level.isClientSide) {
            SmeItemBehavior.fire(ItemEvents.Event.MINE, entity, stack, InteractionHand.MAIN_HAND, null, pos);
        }
        return true;
    }

    @Override
    public boolean isEdible() {
        return definition().food() != null;
    }

    @Override
    public @Nullable FoodProperties getFoodProperties(ItemStack stack, @Nullable LivingEntity entity) {
        return SmeItemBehavior.food(definition());
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        ItemDefinition.Food food = definition().food();
        if (food != null) return food.drink() ? UseAnim.DRINK : UseAnim.EAT;
        return super.getUseAnimation(stack);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (isEdible()) return super.use(level, player, hand);
        if (!ItemEvents.has(stack, ItemEvents.Event.USE)) return super.use(level, player, hand);
        if (player.getCooldowns().isOnCooldown(this)) return InteractionResultHolder.fail(stack);
        if (!level.isClientSide) SmeItemBehavior.fire(ItemEvents.Event.USE, player, stack, hand, null, player.blockPosition());
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        ItemStack eaten = stack.copy();
        ItemStack result = super.finishUsingItem(stack, level, entity);
        if (!level.isClientSide && isEdible()) {
            SmeItemBehavior.fire(ItemEvents.Event.EAT, entity, eaten, entity.getUsedItemHand(), null, entity.blockPosition());
        }
        return result;
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        super.inventoryTick(stack, level, entity, slot, selected);
        if (level.isClientSide || !(entity instanceof Player player)) return;
        boolean held = selected || player.getOffhandItem() == stack;
        if (!held || !ItemEvents.has(stack, ItemEvents.Event.TICK)) return;
        if (level.getGameTime() % ItemEvents.tickInterval(stack) != 0) return;
        InteractionHand hand = selected ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        SmeItemBehavior.fire(ItemEvents.Event.TICK, player, stack, hand, null, player.blockPosition());
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(com.dimalab.storymodengine.client.item.SmeItemRenderer.extensions());
    }
}
