package com.dimalab.storymodengine.common.multiblock;

import com.dimalab.storymodengine.common.logging.EngineLog;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class MultiblockDetector {

    private MultiblockDetector() {
    }

    public static Optional<MultiblockMatch> find(Multiblock multiblock, BlockGetter level, BlockPos origin) {
        for (PatternRotation rotation : PatternRotation.values()) {
            Optional<MultiblockMatch> match = find(multiblock, level, origin, rotation);
            if (match.isPresent()) {
                return match;
            }
        }
        return Optional.empty();
    }

    public static Optional<MultiblockMatch> find(Multiblock multiblock, BlockGetter level, BlockPos origin, PatternRotation rotation) {
        EngineLog.channel("Multiblock").debug("Checking multiblock '{}' at {} ({})", multiblock.name(), origin, rotation);

        MultiblockPattern pattern = multiblock.pattern();
        List<BlockPos> positions = new ArrayList<>(pattern.width() * pattern.height() * pattern.depth());
        for (int y = 0; y < pattern.height(); y++) {
            for (int z = 0; z < pattern.depth(); z++) {
                for (int x = 0; x < pattern.width(); x++) {
                    BlockPos worldPos = rotation.toWorldPos(origin, x, y, z);
                    BlockState state = level.getBlockState(worldPos);
                    if (!pattern.matcherAt(x, y, z).matches(level, worldPos, state)) {
                        return Optional.empty();
                    }
                    positions.add(worldPos);
                }
            }
        }

        MultiblockMatch match = new MultiblockMatch(multiblock, origin, rotation, positions);
        EngineLog.channel("Multiblock").info("Multiblock '{}' matched at {} ({})", multiblock.name(), origin, rotation);
        return Optional.of(match);
    }
}
