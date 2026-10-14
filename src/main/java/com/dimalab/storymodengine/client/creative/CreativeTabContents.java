package com.dimalab.storymodengine.client.creative;

import com.dimalab.storymodengine.common.item.ItemDefinitions;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackLinkedSet;
import net.minecraft.world.item.Items;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class CreativeTabContents {

    private CreativeTabContents() {
    }

    public static List<ItemStack> manual(List<CreativeTabDefinition.Entry> entries, FeatureFlagSet features) {
        List<ItemStack> out = new ArrayList<>();
        for (CreativeTabDefinition.Entry entry : entries) {
            ItemStack stack = entry.toStack();
            if (stack != null && (features == null || stack.getItem().isEnabled(features))) out.add(stack);
        }
        return out;
    }

    public static List<ItemStack> rule(CreativeTabDefinition.Rule rule, FeatureFlagSet features, HolderLookup.Provider holders) {
        List<ItemStack> out = new ArrayList<>();
        switch (rule.type()) {
            case CreativeTabDefinition.RULE_PROJECT_ITEMS -> ItemDefinitions.registeredIds().stream()
                    .sorted(Comparator.comparing(ResourceLocation::toString))
                    .map(ForgeRegistries.ITEMS::getValue)
                    .forEach(item -> add(out, item, features));
            case CreativeTabDefinition.RULE_NAMESPACE -> {
                String namespace = rule.value().trim();
                if (namespace.isEmpty()) break;
                ForgeRegistries.ITEMS.getEntries().stream()
                        .filter(entry -> entry.getKey().location().getNamespace().equals(namespace))
                        .sorted(Comparator.comparing(entry -> entry.getKey().location().toString()))
                        .map(Map.Entry::getValue)
                        .forEach(item -> add(out, item, features));
            }
            case CreativeTabDefinition.RULE_TAG -> {
                ResourceLocation id = ResourceLocation.tryParse(rule.value().trim().replaceFirst("^#", ""));
                if (id == null) break;
                TagKey<Item> tag = TagKey.create(Registries.ITEM, id);
                if (holders != null) {
                    holders.lookup(Registries.ITEM).flatMap(lookup -> lookup.get(tag)).ifPresent(set -> {
                        for (Holder<Item> holder : set) add(out, holder.value(), features);
                    });
                } else {
                    ForgeRegistries.ITEMS.getValues().stream()
                            .filter(item -> item.builtInRegistryHolder().is(tag))
                            .forEach(item -> add(out, item, features));
                }
            }
            default -> {
            }
        }
        return out;
    }

    public static Set<ItemStack> all(CreativeTabDefinition definition, FeatureFlagSet features, HolderLookup.Provider holders) {
        Set<ItemStack> out = ItemStackLinkedSet.createTypeAndTagSet();
        out.addAll(manual(definition.items(), features));
        for (CreativeTabDefinition.Rule rule : definition.rules()) out.addAll(rule(rule, features, holders));
        return out;
    }

    private static void add(List<ItemStack> out, Item item, FeatureFlagSet features) {
        if (item == null || item == Items.AIR) return;
        if (features != null && !item.isEnabled(features)) return;
        out.add(new ItemStack(item));
    }
}
