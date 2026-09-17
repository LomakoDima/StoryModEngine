package com.dimalab.storymodengine.common.entity.ai;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.phys.Vec3;

public class SmoothGroundNavigation extends GroundPathNavigation {

    private static final int MAX_LOOKAHEAD_NODES = 4;
    private static final double HEIGHT_EPSILON = 1.0e-3;
    private static final double MAX_SAFE_DROP = 3.0;

    public SmoothGroundNavigation(Mob mob, Level level) {
        super(mob, level);
    }

    @Override
    protected PathFinder createPathFinder(int maxVisitedNodes) {
        this.nodeEvaluator = new NpcNodeEvaluator();
        this.nodeEvaluator.setCanPassDoors(true);
        return new NpcPathFinder(this.nodeEvaluator, maxVisitedNodes);
    }

    @Override
    public void tick() {
        super.tick();
        if (isDone() || !this.mob.onGround()) {
            return;
        }
        Path current = getPath();
        if (current == null || current.isDone()) {
            return;
        }
        steerPastNodes(current);
    }

    private void steerPastNodes(Path path) {
        Vec3 from = this.mob.position();
        int first = path.getNextNodeIndex();
        int last = Math.min(first + MAX_LOOKAHEAD_NODES, path.getNodeCount() - 1);

        for (int index = last; index > first; index--) {
            if (!everyNodeCuttable(path, first, index)) {
                continue;
            }
            Vec3 target = path.getEntityPosAtNode(this.mob, index);
            if (!canMoveDirectly(from, target)) {
                continue;
            }
            this.mob.getMoveControl().setWantedPosition(target.x, target.y, target.z, this.speedModifier);
            return;
        }

        if (last <= first && canCutCorner(path.getNode(first).type)) {
            Vec3 target = path.getEntityPosAtNode(this.mob, first);
            if (canMoveDirectly(from, target)) {
                this.mob.getMoveControl().setWantedPosition(target.x, target.y, target.z, this.speedModifier);
            }
        }
    }

    private boolean everyNodeCuttable(Path path, int fromIndex, int toIndex) {
        for (int index = fromIndex; index <= toIndex; index++) {
            if (!canCutCorner(path.getNode(index).type)) {
                return false;
            }
        }
        return true;
    }

    @Override
    protected boolean canMoveDirectly(Vec3 from, Vec3 to) {
        if (!this.mob.onGround()) {
            return false;
        }
        double dy = to.y - from.y;
        double step = this.mob.getStepHeight() + HEIGHT_EPSILON;
        if (Math.abs(dy) <= step) {
            return NpcNavigationGeometry.canWalkDirectly(this.mob, this.level, from, to);
        }
        if (dy > 0) {
            return NpcNavigationGeometry.canJumpTo(this.mob, this.level, from, to);
        }
        return NpcNavigationGeometry.canDropTo(this.mob, this.level, from, to, MAX_SAFE_DROP);
    }
}
