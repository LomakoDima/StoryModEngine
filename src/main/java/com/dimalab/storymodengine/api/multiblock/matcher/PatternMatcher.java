package com.dimalab.storymodengine.api.multiblock.matcher;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

@FunctionalInterface
public interface PatternMatcher {

    boolean matches(BlockGetter level, BlockPos pos, BlockState state);
}
