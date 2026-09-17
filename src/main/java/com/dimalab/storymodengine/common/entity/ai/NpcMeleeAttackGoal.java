package com.dimalab.storymodengine.common.entity.ai;

import com.dimalab.storymodengine.common.entity.npc.NpcEntity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;

public class NpcMeleeAttackGoal extends MeleeAttackGoal {

    private static final double SPRINT_START_DISTANCE_SQR = 36.0D;
    private static final double SPRINT_STOP_DISTANCE_SQR = 16.0D;

    private final NpcEntity npc;

    public NpcMeleeAttackGoal(NpcEntity npc, double speedModifier, boolean followingTargetEvenIfNotSeen) {
        super(npc, speedModifier, followingTargetEvenIfNotSeen);
        this.npc = npc;
    }

    @Override
    public void start() {
        super.start();
        npc.noteExternalMovementTakeover();
    }

    @Override
    public void stop() {
        super.stop();
        npc.setSprinting(false);
    }

    @Override
    public void tick() {
        LivingEntity target = npc.getTarget();
        if (target != null) {
            double distanceSqr = npc.distanceToSqr(target);
            if (distanceSqr >= SPRINT_START_DISTANCE_SQR) {
                npc.setSprinting(true);
            } else if (distanceSqr <= SPRINT_STOP_DISTANCE_SQR) {
                npc.setSprinting(false);
            }
        }
        super.tick();
    }
}
