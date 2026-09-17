package com.dimalab.storymodengine.common.entity.behavior;

import com.dimalab.storymodengine.common.StoryModEngine;
import com.dimalab.storymodengine.common.capabilities.Capabilities;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = StoryModEngine.MODID)
public final class GenericBehaviorSystem {

    private static final int REPATH_INTERVAL_TICKS = 20;
    private static final int CLOSE_REPATH_INTERVAL_TICKS = 5;
    private static final double CLOSE_REPATH_DISTANCE_SQR = 36.0D;
    private static final double STOP_DISTANCE_SQR = 4.0D;

    private GenericBehaviorSystem() {
    }

    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide) {
            return;
        }
        if (!(entity instanceof Mob mob)) {
            return;
        }
        tickFollow(mob);
        tickLookAt(mob);
    }

    private static void tickFollow(Mob mob) {
        FollowBehavior follow = Capabilities.get(mob, GenericBehaviorCapabilities.FOLLOW);
        if (follow == null || follow.targetId.isEmpty()) {
            return;
        }
        ServerLevel level = (ServerLevel) mob.level();
        Entity target = level.getEntity(follow.targetId.get());
        if (target == null || !target.isAlive()) {
            mob.getNavigation().stop();
            return;
        }
        if (follow.repathCooldown-- > 0) {
            return;
        }
        double distanceSqr = mob.distanceToSqr(target);
        follow.repathCooldown = distanceSqr <= CLOSE_REPATH_DISTANCE_SQR ? CLOSE_REPATH_INTERVAL_TICKS : REPATH_INTERVAL_TICKS;
        if (distanceSqr <= STOP_DISTANCE_SQR) {
            mob.getNavigation().stop();
            return;
        }
        PathNavigation navigation = mob.getNavigation();
        navigation.moveTo(target.getX(), target.getY(), target.getZ(), 1.0D);
    }

    private static void tickLookAt(Mob mob) {
        LookAtBehavior lookAt = Capabilities.get(mob, GenericBehaviorCapabilities.LOOK_AT);
        if (lookAt == null || !lookAt.enabled) {
            return;
        }
        AABB box = mob.getBoundingBox().inflate(lookAt.range);
        double rangeSq = (double) lookAt.range * lookAt.range;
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
        if (nearest != null) {
            mob.getLookControl().setLookAt(nearest.getX(), nearest.getEyeY(), nearest.getZ());
        }
    }
}
