package com.dimalab.storymodengine.common.entity.ai;

import com.dimalab.storymodengine.common.entity.npc.NpcEntity;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.UUID;

public class NpcLookAtGoal extends Goal {

    private static final float HEAD_LIMIT_MARGIN_DEGREES = 15.0F;
    private static final float BODY_TURN_DEGREES_PER_TICK = 6.0F;

    private final Mob mob;
    private final float range;
    private LivingEntity target;

    public NpcLookAtGoal(Mob mob, float range) {
        this.mob = mob;
        this.range = range;
        setFlags(EnumSet.of(Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (hasScriptedOverride()) {
            return true;
        }
        LivingEntity combatTarget = mob.getTarget();
        if (combatTarget != null && combatTarget.isAlive()) {
            target = combatTarget;
            return true;
        }
        LivingEntity nearest = findNearestVisibleLiving();
        if (nearest == null) {
            return false;
        }
        target = nearest;
        return true;
    }

    private LivingEntity findNearestVisibleLiving() {
        AABB box = mob.getBoundingBox().inflate(range);
        double rangeSq = (double) range * range;
        LivingEntity nearest = null;
        double nearestDistSq = Double.MAX_VALUE;
        for (LivingEntity candidate : mob.level().getEntitiesOfClass(LivingEntity.class, box,
                e -> e != mob && e.isAlive() && mob.distanceToSqr(e) <= rangeSq)) {
            double distSq = mob.distanceToSqr(candidate);
            if (distSq < nearestDistSq && mob.getSensing().hasLineOfSight(candidate)) {
                nearest = candidate;
                nearestDistSq = distSq;
            }
        }
        return nearest;
    }

    @Override
    public boolean canContinueToUse() {
        if (hasScriptedOverride()) {
            return true;
        }
        return target != null && target.isAlive() && mob.distanceToSqr(target) <= range * range;
    }

    @Override
    public void stop() {
        target = null;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    private boolean hasScriptedOverride() {
        return mob instanceof NpcEntity npc && (npc.lookOverridePos() != null || npc.lookOverridePlayer() != null);
    }

    @Override
    public void tick() {
        if (mob instanceof NpcEntity npc) {
            Vec3 overridePos = npc.lookOverridePos();
            if (overridePos != null) {
                mob.getLookControl().setLookAt(overridePos.x, overridePos.y, overridePos.z);
                return;
            }
            UUID overridePlayerId = npc.lookOverridePlayer();
            if (overridePlayerId != null) {
                Player overridePlayer = mob.level().getPlayerByUUID(overridePlayerId);
                if (overridePlayer != null) {
                    mob.getLookControl().setLookAt(overridePlayer.getX(), overridePlayer.getEyeY(), overridePlayer.getZ());
                    return;
                }
            }
        }
        if (target == null) {
            return;
        }
        mob.getLookControl().setLookAt(target.getX(), target.getEyeY(), target.getZ());
        turnBodyIfHeadCannotReach();
    }

    private void turnBodyIfHeadCannotReach() {
        if (!mob.getNavigation().isDone()) {
            return;
        }
        double dx = target.getX() - mob.getX();
        double dz = target.getZ() - mob.getZ();
        if (dx * dx + dz * dz < 1.0e-4) {
            return;
        }
        float desired = (float) (Mth.atan2(dz, dx) * (180D / Math.PI)) - 90.0F;
        float needed = Math.abs(Mth.degreesDifference(mob.yBodyRot, desired));
        if (needed <= mob.getMaxHeadYRot() - HEAD_LIMIT_MARGIN_DEGREES) {
            return;
        }
        float turned = Mth.approachDegrees(mob.yBodyRot, desired, BODY_TURN_DEGREES_PER_TICK);
        mob.yBodyRot = turned;
        mob.setYRot(turned);
    }
}
