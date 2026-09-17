package com.dimalab.storymodengine.common.multiblock;

import com.dimalab.storymodengine.api.multiblock.matcher.PatternMatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public final class Multiblock {

    private final String name;
    private final MultiblockPattern pattern;

    private Multiblock(String name, MultiblockPattern pattern) {
        this.name = name;
        this.pattern = pattern;
    }

    public static Builder define(String name) {
        return new Builder(Objects.requireNonNull(name, "name"));
    }

    public String name() {
        return name;
    }

    public MultiblockPattern pattern() {
        return pattern;
    }

    public Optional<MultiblockMatch> find(BlockGetter level, BlockPos origin) {
        return MultiblockDetector.find(this, level, origin);
    }

    public Optional<MultiblockMatch> find(BlockGetter level, BlockPos origin, PatternRotation rotation) {
        return MultiblockDetector.find(this, level, origin, rotation);
    }

    @Override
    public String toString() {
        return "Multiblock[" + name + "]";
    }

    public static final class Builder {

        private final String name;
        private final List<String[]> layers = new ArrayList<>();
        private final Map<Character, PatternMatcher> matchers = new HashMap<>();

        private Builder(String name) {
            this.name = name;
        }

        public Builder layer(String... rows) {
            layers.add(rows);
            return this;
        }

        public Builder where(char symbol, PatternMatcher matcher) {
            matchers.put(symbol, Objects.requireNonNull(matcher, "matcher"));
            return this;
        }

        public Multiblock build() {
            MultiblockPattern pattern = MultiblockPattern.compile(name, layers, matchers);
            return new Multiblock(name, pattern);
        }
    }
}
