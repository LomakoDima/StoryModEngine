package com.dimalab.storymodengine.common.entity.ai;

import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.NodeEvaluator;
import net.minecraft.world.level.pathfinder.PathFinder;

public class NpcPathFinder extends PathFinder {

    private static final float JUMP_COST_MALUS_PER_BLOCK = 0.5f;

    public NpcPathFinder(NodeEvaluator nodeEvaluator, int maxVisitedNodes) {
        super(nodeEvaluator, maxVisitedNodes);
    }

    @Override
    public float distance(Node from, Node to) {
        float base = super.distance(from, to);
        if (to.y > from.y) {
            base += JUMP_COST_MALUS_PER_BLOCK * (to.y - from.y);
        }
        return base;
    }
}
