package com.dimalab.storymodengine.common.multiblock;

import com.dimalab.storymodengine.common.multiblock.matcher.AirMatcher;
import com.dimalab.storymodengine.common.multiblock.matcher.AnyBlockMatcher;
import com.dimalab.storymodengine.common.multiblock.matcher.BlockStateMatcher;
import com.dimalab.storymodengine.common.multiblock.matcher.ExactBlockMatcher;
import com.dimalab.storymodengine.api.multiblock.matcher.PatternMatcher;
import com.dimalab.storymodengine.common.multiblock.matcher.TagBlockMatcher;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public final class PatternMatchers {

    private PatternMatchers() {
    }

    public static PatternMatcher block(Block block) {
        return new ExactBlockMatcher(block);
    }

    public static PatternMatcher state(BlockState state) {
        return new BlockStateMatcher(state);
    }

    public static PatternMatcher tag(TagKey<Block> tag) {
        return new TagBlockMatcher(tag);
    }

    public static PatternMatcher air() {
        return AirMatcher.INSTANCE;
    }

    public static PatternMatcher any() {
        return AnyBlockMatcher.INSTANCE;
    }
}
