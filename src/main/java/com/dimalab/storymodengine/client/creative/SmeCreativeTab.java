package com.dimalab.storymodengine.client.creative;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackLinkedSet;
import net.minecraft.world.item.Items;

import java.util.Collection;
import java.util.Set;

public final class SmeCreativeTab extends CreativeModeTab {

    private final ResourceLocation id;
    private CreativeTabDefinition definition;
    private Set<ItemStack> contents = ItemStackLinkedSet.createTypeAndTagSet();
    private ItemStack icon;

    private SmeCreativeTab(Builder builder, CreativeTabDefinition definition) {
        super(builder);
        this.id = definition.id();
        this.definition = definition;
    }

    static SmeCreativeTab create(CreativeTabDefinition definition) {
        return (SmeCreativeTab) CreativeModeTab.builder()
                .title(Component.literal(definition.title()))
                .withTabFactory(builder -> new SmeCreativeTab(builder, definition))
                .build();
    }

    public ResourceLocation id() {
        return id;
    }

    public CreativeTabDefinition definition() {
        return definition;
    }

    void setDefinition(CreativeTabDefinition next) {
        definition = next;
        icon = null;
    }

    void rebuild(ItemDisplayParameters parameters) {
        contents = CreativeTabContents.all(definition, parameters.enabledFeatures(), parameters.holders());
        icon = null;
    }

    public ResourceLocation iconTexture() {
        return definition.usesTexture() ? ResourceLocation.tryParse(definition.iconTexture()) : null;
    }

    @Override
    public Component getDisplayName() {
        return Component.literal(definition.title().isBlank() ? id.getPath() : definition.title());
    }

    @Override
    public ItemStack getIconItem() {
        if (icon == null) icon = computeIcon();
        return icon;
    }

    private ItemStack computeIcon() {
        if (definition.usesTexture()) return ItemStack.EMPTY;
        if (!definition.iconItem().isBlank()) {
            ItemStack stack = CreativeTabDefinition.Entry.of(definition.iconItem()).toStack();
            if (stack != null) return stack;
        }
        for (ItemStack stack : contents) return stack.copy();
        return new ItemStack(Items.CHEST);
    }

    @Override
    public void buildContents(ItemDisplayParameters parameters) {
    }

    @Override
    public Collection<ItemStack> getDisplayItems() {
        return contents;
    }

    @Override
    public Collection<ItemStack> getSearchTabDisplayItems() {
        return contents;
    }

    @Override
    public boolean hasAnyItems() {
        return !contents.isEmpty();
    }

    @Override
    public boolean contains(ItemStack stack) {
        return contents.contains(stack);
    }
}
