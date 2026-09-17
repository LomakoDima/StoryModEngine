package com.dimalab.storymodengine.common.multiblock.example;

import com.dimalab.storymodengine.common.multiblock.Multiblock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import static com.dimalab.storymodengine.common.multiblock.PatternMatchers.air;
import static com.dimalab.storymodengine.common.multiblock.PatternMatchers.block;

public final class MultiblockExamples {

    public static final String[] DEMO_LAYER = {"OOO", "DAO", "OOO"};

    public static final Multiblock DEMO = Multiblock.define("demo_ring")
            .layer(DEMO_LAYER)
            .where('O', block(Blocks.OBSIDIAN))
            .where('D', block(Blocks.DIAMOND_BLOCK))
            .where('A', air())
            .build();

    private MultiblockExamples() {
    }

    public static Block blockFor(char symbol) {
        return switch (symbol) {
            case 'O' -> Blocks.OBSIDIAN;
            case 'D' -> Blocks.DIAMOND_BLOCK;
            case 'A' -> Blocks.AIR;
            default -> throw new IllegalArgumentException("No demo block registered for symbol '" + symbol + "'");
        };
    }
}
