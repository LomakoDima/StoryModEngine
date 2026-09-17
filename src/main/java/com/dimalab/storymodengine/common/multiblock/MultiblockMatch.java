package com.dimalab.storymodengine.common.multiblock;

import net.minecraft.core.BlockPos;

import java.util.List;

public record MultiblockMatch(Multiblock multiblock, BlockPos origin, PatternRotation rotation, List<BlockPos> positions) {

    public MultiblockMatch {
        positions = List.copyOf(positions);
    }
}
