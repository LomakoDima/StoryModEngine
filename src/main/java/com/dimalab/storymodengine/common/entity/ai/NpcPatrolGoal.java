package com.dimalab.storymodengine.common.entity.ai;

import com.dimalab.storymodengine.common.entity.npc.NpcEntity;
import com.dimalab.storymodengine.common.entity.npc.template.NpcTemplate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.List;

public class NpcPatrolGoal extends Goal {

    private static final double ARRIVAL = 1.5D;
    private static final int REPATH_TICKS = 40;

    private final NpcEntity npc;
    private final List<NpcTemplate.PatrolPoint> points;
    private final boolean loop;
    private final double speed;
    private int index;
    private int waitTicks;
    private int repathTicks;
    private boolean finished;

    public NpcPatrolGoal(NpcEntity npc, NpcTemplate.Patrol patrol) {
        this.npc = npc;
        this.points = List.copyOf(patrol.points());
        this.loop = patrol.loop();
        this.speed = patrol.speed();
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return !finished && !points.isEmpty() && npc.getTarget() == null && npc.followTarget() == null && !npc.isScriptNavigationActive();
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public void start() {
        waitTicks = 0;
        repathTicks = 0;
        moveToCurrent();
    }

    @Override
    public void stop() {
        npc.getNavigation().stop();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        Vec3 target = target(index);
        if (npc.position().distanceToSqr(target) <= ARRIVAL * ARRIVAL) {
            if (waitTicks < points.get(index).waitTicks()) {
                waitTicks++;
                npc.getNavigation().stop();
                return;
            }
            waitTicks = 0;
            index++;
            if (index >= points.size()) {
                if (!loop) {
                    finished = true;
                    return;
                }
                index = 0;
            }
            moveToCurrent();
            return;
        }
        if (--repathTicks <= 0 || npc.getNavigation().isDone()) {
            moveToCurrent();
        }
    }

    private void moveToCurrent() {
        Vec3 target = target(index);
        npc.getNavigation().moveTo(target.x, target.y, target.z, speed);
        npc.getLookControl().setLookAt(target.x, target.y + npc.getEyeHeight(), target.z);
        repathTicks = REPATH_TICKS;
    }

    private Vec3 target(int i) {
        BlockPos home = npc.home();
        NpcTemplate.PatrolPoint point = points.get(i);
        return new Vec3(home.getX() + 0.5D + point.x(), home.getY() + point.y(), home.getZ() + 0.5D + point.z());
    }
}
