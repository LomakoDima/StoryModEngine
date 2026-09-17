package com.dimalab.storymodengine.client.raycast;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;

public final class RaycastClientDebug {

    private RaycastClientDebug() {
    }

    public static void spawn(Level level, List<Vec3> points, ParticleOptions particle, Vec3 hitPoint) {
        ClientLevel clientLevel = (ClientLevel) level;
        for (Vec3 point : points) {
            clientLevel.addParticle(particle, point.x, point.y, point.z, 0.0, 0.0, 0.0);
        }
        if (hitPoint != null) {
            for (int i = 0; i < 8; i++) {
                clientLevel.addParticle(particle, hitPoint.x, hitPoint.y, hitPoint.z, 0.0, 0.0, 0.0);
            }
        }
    }
}
