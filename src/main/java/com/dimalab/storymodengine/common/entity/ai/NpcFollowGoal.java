package com.dimalab.storymodengine.common.entity.ai;

import com.dimalab.storymodengine.common.entity.npc.NpcEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;

import java.util.EnumSet;
import java.util.UUID;

public final class NpcFollowGoal extends Goal {

    private static final int REPATH_INTERVAL_TICKS = 20;
    private static final int CLOSE_REPATH_INTERVAL_TICKS = 5;
    private static final double CLOSE_REPATH_DISTANCE_SQR = 36.0D;
    private static final double STOP_DISTANCE_SQR = 4.0D;
    private static final double SPRINT_START_DISTANCE_SQR = 36.0D;
    private static final double SPRINT_STOP_DISTANCE_SQR = 16.0D;

    private final NpcEntity npc;
    private int repathCooldown;

    public NpcFollowGoal(NpcEntity npc) {
        this.npc = npc;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        return npc.followTarget() != null;
    }

    @Override
    public boolean canContinueToUse() {
        return npc.followTarget() != null;
    }

    @Override
    public void stop() {
        npc.setSprinting(false);
        npc.getNavigation().stop();
    }

    @Override
    public void tick() {
        if (repathCooldown-- > 0) {
            return;
        }

        UUID targetId = npc.followTarget();
        Player player = targetId == null ? null : npc.level().getPlayerByUUID(targetId);
        if (player == null || !player.isAlive()) {
            repathCooldown = REPATH_INTERVAL_TICKS;
            npc.setSprinting(false);
            npc.getNavigation().stop();
            return;
        }
        double distanceSqr = npc.distanceToSqr(player);
        repathCooldown = distanceSqr <= CLOSE_REPATH_DISTANCE_SQR ? CLOSE_REPATH_INTERVAL_TICKS : REPATH_INTERVAL_TICKS;
        if (distanceSqr <= STOP_DISTANCE_SQR) {
            npc.setSprinting(false);
            npc.getNavigation().stop();
            return;
        }
        if (distanceSqr >= SPRINT_START_DISTANCE_SQR) {
            npc.setSprinting(true);
        } else if (distanceSqr <= SPRINT_STOP_DISTANCE_SQR) {
            npc.setSprinting(false);
        }
        npc.getNavigation().moveTo(player, 1.0D);
    }
}
