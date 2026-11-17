package com.dimalab.storymodengine.common.scripting.registry;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class ZoneRegistry {

    private static final Map<String, Zone> ZONES = new ConcurrentHashMap<>();
    private static volatile boolean worldZonesReady;

    private ZoneRegistry() {
    }

    public static boolean worldZonesReady() {
        return worldZonesReady;
    }

    public static void worldZonesReady(boolean ready) {
        worldZonesReady = ready;
    }

    public static void register(String name, Vec3 center, double radius) {
        ZONES.put(name, new Zone(center, radius));
    }

    public static void register(String name, BlockPos center, double radius) {
        register(name, Vec3.atCenterOf(center), radius);
    }

    public static void register(String name, Zone zone) {
        ZONES.put(name, zone);
    }

    public static void unregister(String name) {
        ZONES.remove(name);
    }

    public static java.util.Set<String> names() {
        return java.util.Set.copyOf(ZONES.keySet());
    }

    public static Zone get(String name) {
        return ZONES.get(name);
    }

    public record Zone(Vec3 center, double radius, AABB box) {

        public Zone(Vec3 center, double radius) {
            this(center, radius, null);
        }

        public static Zone box(AABB box) {
            return new Zone(box.getCenter(), Math.max(box.getXsize(), Math.max(box.getYsize(), box.getZsize())) / 2.0, box);
        }

        public boolean contains(Vec3 pos) {
            if (box != null) {
                return box.contains(pos);
            }
            return pos.distanceToSqr(center) <= radius * radius;
        }
    }
}
