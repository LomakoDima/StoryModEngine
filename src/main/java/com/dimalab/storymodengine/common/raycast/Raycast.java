package com.dimalab.storymodengine.common.raycast;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class Raycast {

    private Raycast() {
    }

    public static RaycastQuery from(Entity entity) {
        return new RaycastQuery(entity.level(), entity.getEyePosition(), entity)
                .direction(entity.getViewVector(1.0F));
    }

    public static RaycastQuery from(Level level, Vec3 start) {
        return new RaycastQuery(level, start, null);
    }

    public static RaycastQuery from(Level level, Vec3 start, Vec3 direction) {
        return new RaycastQuery(level, start, null).direction(direction);
    }

    public static boolean hasLineOfSight(Level level, Vec3 from, Vec3 to) {
        return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, null))
                .getType() == HitResult.Type.MISS;
    }

    public static boolean hasLineOfSight(Entity from, Entity to) {
        if (from.level() != to.level()) {
            return false;
        }
        Vec3 eyeFrom = from.getEyePosition();
        Vec3 eyeTo = to.getEyePosition();
        return from.level().clip(new ClipContext(eyeFrom, eyeTo, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, from))
                .getType() == HitResult.Type.MISS;
    }
}
