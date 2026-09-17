package com.dimalab.storymodengine.common.entity.ai;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;

public class NpcNodeEvaluator extends WalkNodeEvaluator {

    @Override
    protected boolean isDiagonalValid(Node node, Node neighborA, Node neighborB, Node diagonal) {
        if (super.isDiagonalValid(node, neighborA, neighborB, diagonal)) {
            return true;
        }
        if (diagonal == null || diagonal.closed || diagonal.costMalus < 0.0F) {
            return false;
        }
        return NpcNavigationGeometry.canSqueezeDiagonally(this.mob, this.level,
                new BlockPos(node.x, node.y, node.z), new BlockPos(diagonal.x, diagonal.y, diagonal.z));
    }
}
