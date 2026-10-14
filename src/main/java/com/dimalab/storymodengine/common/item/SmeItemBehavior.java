package com.dimalab.storymodengine.common.item;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.TierSortingRegistry;
import net.minecraftforge.common.ToolAction;
import net.minecraftforge.common.ToolActions;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

public final class SmeItemBehavior {

    public static final UUID ATTACK_DAMAGE = UUID.fromString("CB3F55D3-645C-4F38-A497-9C13A33DB5CF");
    public static final UUID ATTACK_SPEED = UUID.fromString("FA233E1C-4180-4865-B01B-BCCE9785ACA3");
    private static final Map<String, UUID> ARMOR = Map.of(
            "feet", UUID.fromString("845DB27C-C624-495F-8C9F-6020A9A58B6B"),
            "legs", UUID.fromString("D8499B04-0E66-4726-AB29-64469D734E0D"),
            "chest", UUID.fromString("9F3D476D-C118-4544-8365-64846904B48E"),
            "head", UUID.fromString("2AD3F246-FEE1-4E67-B886-69FD380BB150"));

    private static final Map<ItemDefinition, FoodProperties> FOODS = new WeakHashMap<>();

    private SmeItemBehavior() {
    }

    public static Component name(ItemDefinition definition) {
        return Component.literal(definition.name());
    }

    public static void tooltip(ItemDefinition definition, List<Component> lines) {
        for (String line : definition.description()) {
            lines.add(Component.literal(line).withStyle(ChatFormatting.GRAY));
        }
    }

    public static Rarity rarity(ItemDefinition definition) {
        return switch (definition.rarity()) {
            case "uncommon" -> Rarity.UNCOMMON;
            case "rare" -> Rarity.RARE;
            case "epic" -> Rarity.EPIC;
            default -> Rarity.COMMON;
        };
    }

    public static EquipmentSlot armorSlot(ItemDefinition definition) {
        return switch (definition.armorSlot()) {
            case "head" -> EquipmentSlot.HEAD;
            case "chest" -> EquipmentSlot.CHEST;
            case "legs" -> EquipmentSlot.LEGS;
            case "feet" -> EquipmentSlot.FEET;
            default -> null;
        };
    }

    public static Multimap<Attribute, AttributeModifier> attributes(ItemDefinition definition, EquipmentSlot slot) {
        ImmutableMultimap.Builder<Attribute, AttributeModifier> builder = ImmutableMultimap.builder();
        if (slot == EquipmentSlot.MAINHAND && definition.weapon() != null) {
            builder.put(Attributes.ATTACK_DAMAGE, new AttributeModifier(ATTACK_DAMAGE, "Weapon modifier",
                    definition.weapon().damage() - 1.0, AttributeModifier.Operation.ADDITION));
            builder.put(Attributes.ATTACK_SPEED, new AttributeModifier(ATTACK_SPEED, "Weapon modifier",
                    definition.weapon().speed() - 4.0, AttributeModifier.Operation.ADDITION));
        }
        ItemDefinition.Armor armor = definition.armor();
        EquipmentSlot armorSlot = armorSlot(definition);
        if (armor != null && armorSlot == slot) {
            UUID uuid = ARMOR.get(definition.armorSlot());
            builder.put(Attributes.ARMOR, new AttributeModifier(uuid, "Armor modifier", armor.defense(), AttributeModifier.Operation.ADDITION));
            builder.put(Attributes.ARMOR_TOUGHNESS, new AttributeModifier(uuid, "Armor toughness", armor.toughness(), AttributeModifier.Operation.ADDITION));
            if (armor.knockbackResistance() > 0f) {
                builder.put(Attributes.KNOCKBACK_RESISTANCE, new AttributeModifier(uuid, "Armor knockback resistance",
                        armor.knockbackResistance(), AttributeModifier.Operation.ADDITION));
            }
        }
        return builder.build();
    }

    private static TagKey<Block> mineable(String type) {
        return switch (type) {
            case "pickaxe" -> BlockTags.MINEABLE_WITH_PICKAXE;
            case "axe" -> BlockTags.MINEABLE_WITH_AXE;
            case "shovel" -> BlockTags.MINEABLE_WITH_SHOVEL;
            case "hoe" -> BlockTags.MINEABLE_WITH_HOE;
            case "sword" -> BlockTags.SWORD_EFFICIENT;
            default -> null;
        };
    }

    private static boolean matches(ItemDefinition definition, BlockState state) {
        ItemDefinition.Tool tool = definition.tool();
        if (tool == null) return false;
        for (String type : tool.types()) {
            TagKey<Block> tag = mineable(type);
            if (tag != null && state.is(tag)) return true;
            if (type.equals("sword") && state.is(net.minecraft.world.level.block.Blocks.COBWEB)) return true;
        }
        return false;
    }

    public static float destroySpeed(ItemDefinition definition, BlockState state) {
        if (!matches(definition, state)) return 1.0f;
        if (definition.tool().types().size() == 1 && definition.tool().types().get(0).equals("sword")) {
            return state.is(net.minecraft.world.level.block.Blocks.COBWEB) ? 15.0f : 1.5f;
        }
        return definition.tool().speed();
    }

    public static boolean correctTool(ItemDefinition definition, BlockState state) {
        if (!matches(definition, state)) return false;
        if (definition.tool().types().contains("sword") && state.is(net.minecraft.world.level.block.Blocks.COBWEB)) return true;
        return TierSortingRegistry.isCorrectTierForDrops(tier(definition.tool().tier()), state);
    }

    private static Tiers tier(String name) {
        return switch (name) {
            case "wood" -> Tiers.WOOD;
            case "stone" -> Tiers.STONE;
            case "gold" -> Tiers.GOLD;
            case "diamond" -> Tiers.DIAMOND;
            case "netherite" -> Tiers.NETHERITE;
            default -> Tiers.IRON;
        };
    }

    public static boolean canPerform(ItemDefinition definition, ToolAction action) {
        if (definition.tool() == null) return false;
        for (String type : definition.tool().types()) {
            boolean match = switch (type) {
                case "pickaxe" -> ToolActions.DEFAULT_PICKAXE_ACTIONS.contains(action);
                case "axe" -> ToolActions.DEFAULT_AXE_ACTIONS.contains(action);
                case "shovel" -> ToolActions.DEFAULT_SHOVEL_ACTIONS.contains(action);
                case "hoe" -> ToolActions.DEFAULT_HOE_ACTIONS.contains(action);
                case "sword" -> ToolActions.DEFAULT_SWORD_ACTIONS.contains(action);
                default -> false;
            };
            if (match) return true;
        }
        return false;
    }

    public static FoodProperties food(ItemDefinition definition) {
        ItemDefinition.Food food = definition.food();
        if (food == null) return null;
        synchronized (FOODS) {
            return FOODS.computeIfAbsent(definition, key -> {
                FoodProperties.Builder builder = new FoodProperties.Builder().nutrition(food.nutrition()).saturationMod(food.saturation());
                if (food.always()) builder.alwaysEat();
                if (food.fast()) builder.fast();
                for (ItemDefinition.FoodEffect effect : food.effects()) {
                    ResourceLocation id = ResourceLocation.tryParse(effect.effect());
                    MobEffect mobEffect = id == null ? null : ForgeRegistries.MOB_EFFECTS.getValue(id);
                    if (mobEffect == null) continue;
                    builder.effect(() -> new MobEffectInstance(mobEffect, effect.seconds() * 20, effect.amplifier()), effect.chance());
                }
                return builder.build();
            });
        }
    }

    public static String armorTexture(ItemDefinition definition, EquipmentSlot slot) {
        ItemDefinition.Armor armor = definition.armor();
        if (armor == null) return null;
        String raw = armor.texture();
        if (raw.contains("textures/")) return raw;
        ResourceLocation base = ResourceLocation.tryParse(raw);
        if (base == null) return null;
        int layer = slot == EquipmentSlot.LEGS ? 2 : 1;
        return String.format(Locale.ROOT, "%s:textures/models/armor/%s_layer_%d.png", base.getNamespace(), base.getPath(), layer);
    }

    public static void wear(ItemStack stack, LivingEntity entity, int amount, EquipmentSlot slot) {
        if (amount <= 0 || !stack.isDamageableItem()) return;
        stack.hurtAndBreak(amount, entity, broken -> broken.broadcastBreakEvent(slot));
    }

    public static void fire(ItemEvents.Event event, LivingEntity entity, ItemStack stack, InteractionHand hand, LivingEntity target, BlockPos pos) {
        if (entity instanceof ServerPlayer player) {
            ItemEvents.fire(event, player, stack, hand, target, pos);
        }
    }
}
