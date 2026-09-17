package com.dimalab.storymodengine.common;

import com.dimalab.storymodengine.api.content.AutoContent;
import com.dimalab.storymodengine.common.content.ContentHolder;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

import java.util.function.Supplier;

public class ModItems {

    @AutoContent
    public static final Supplier<Item> BISMUTH = ContentHolder.of(() -> new Item(new Item.Properties()));

    @AutoContent
    public static final Supplier<Block> BISMUTH_BLOCK = ContentHolder.of(() -> new Block(BlockBehaviour.Properties.of()
            .mapColor(MapColor.COLOR_RED)
            .requiresCorrectToolForDrops()
            .strength(5.0f, 6.0f)));
}
