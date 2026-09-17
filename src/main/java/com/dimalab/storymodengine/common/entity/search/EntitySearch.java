package com.dimalab.storymodengine.common.entity.search;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

public final class EntitySearch {

    private EntitySearch() {
    }

    public static UUID findNearest(ServerLevel level, Vec3 origin, EntityType<?> type, double radius) {
        AABB box = AABB.ofSize(origin, radius * 2, radius * 2, radius * 2);
        double radiusSq = radius * radius;
        Entity nearest = null;
        double nearestDistSq = Double.MAX_VALUE;
        for (Entity candidate : level.getEntities(type, box, e -> e.isAlive() && e.distanceToSqr(origin) <= radiusSq)) {
            double distSq = candidate.distanceToSqr(origin);
            if (distSq < nearestDistSq) {
                nearest = candidate;
                nearestDistSq = distSq;
            }
        }
        return nearest != null ? nearest.getUUID() : null;
    }
}
