package com.dimalab.storymodengine.common.item;

import com.google.common.collect.Multimap;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Consumer;

public class SmeArmorItem extends ArmorItem implements SmeDefinedItem {

    private final ResourceLocation definitionId;
    private final ItemDefinition initial;

    public SmeArmorItem(ItemDefinition definition) {
        super(new Material(definition), type(definition), new Item.Properties());
        this.definitionId = definition.id();
        this.initial = definition;
    }

    private static ArmorItem.Type type(ItemDefinition definition) {
        return switch (definition.armorSlot()) {
            case "head" -> ArmorItem.Type.HELMET;
            case "legs" -> ArmorItem.Type.LEGGINGS;
            case "feet" -> ArmorItem.Type.BOOTS;
            default -> ArmorItem.Type.CHESTPLATE;
        };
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
    public @Nullable String getArmorTexture(ItemStack stack, Entity entity, EquipmentSlot slot, String type) {
        return SmeItemBehavior.armorTexture(definition(), slot);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        super.inventoryTick(stack, level, entity, slot, selected);
        if (level.isClientSide || !(entity instanceof Player player)) return;
        if (player.getItemBySlot(getEquipmentSlot()) != stack || !ItemEvents.has(stack, ItemEvents.Event.TICK)) return;
        if (level.getGameTime() % ItemEvents.tickInterval(stack) != 0) return;
        SmeItemBehavior.fire(ItemEvents.Event.TICK, player, stack, InteractionHand.MAIN_HAND, null, player.blockPosition());
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(com.dimalab.storymodengine.client.item.SmeItemRenderer.extensions());
    }

    private record Material(ItemDefinition definition) implements ArmorMaterial {

        @Override
        public int getDurabilityForType(ArmorItem.Type type) {
            return Math.max(0, definition.durability());
        }

        @Override
        public int getDefenseForType(ArmorItem.Type type) {
            return definition.armor() == null ? 0 : definition.armor().defense();
        }

        @Override
        public int getEnchantmentValue() {
            return definition.enchantability();
        }

        @Override
        public SoundEvent getEquipSound() {
            return SoundEvents.ARMOR_EQUIP_GENERIC;
        }

        @Override
        public Ingredient getRepairIngredient() {
            return Ingredient.EMPTY;
        }

        @Override
        public String getName() {
            return definition.id().toString();
        }

        @Override
        public float getToughness() {
            return definition.armor() == null ? 0f : definition.armor().toughness();
        }

        @Override
        public float getKnockbackResistance() {
            return definition.armor() == null ? 0f : definition.armor().knockbackResistance();
        }
    }
}
