package com.dimalab.storymodengine.common.raycast;

import com.dimalab.storymodengine.client.raycast.RaycastClientDebug;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

final class RaycastDebug {

    private static final int MAX_PARTICLES = 96;
    private static final double MIN_SPACING = 0.1;

    private RaycastDebug() {
    }

    static void visualize(Level level, Vec3 start, RaycastResult result, ParticleOptions particle, double spacing) {
        Vec3 end = result.position();
        List<Vec3> points = samplePoints(start, end, Math.max(spacing, MIN_SPACING));

        if (level instanceof ServerLevel serverLevel) {
            for (Vec3 point : points) {
                serverLevel.sendParticles(particle, point.x, point.y, point.z, 1, 0.0, 0.0, 0.0, 0.0);
            }
            if (result.isHit()) {
                serverLevel.sendParticles(particle, end.x, end.y, end.z, 8, 0.05, 0.05, 0.05, 0.0);
            }
        } else {
            RaycastClientDebug.spawn(level, points, particle, result.isHit() ? end : null);
        }
    }

    private static List<Vec3> samplePoints(Vec3 start, Vec3 end, double spacing) {
        double length = start.distanceTo(end);
        if (length < 1.0e-6) {
            return List.of(start);
        }
        int count = Math.min(MAX_PARTICLES, Math.max(1, (int) Math.ceil(length / spacing)));
        List<Vec3> points = new ArrayList<>(count + 1);
        for (int i = 0; i <= count; i++) {
            points.add(start.lerp(end, (double) i / count));
        }
        return points;
    }
}
