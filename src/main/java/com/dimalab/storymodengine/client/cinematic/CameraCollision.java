package com.dimalab.storymodengine.client.cinematic;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

final class CameraCollision {

    private static final double MAX_CORRECTION_DISTANCE = 16.0;
    private static final double MAX_CORRECTION_DISTANCE_SQR = MAX_CORRECTION_DISTANCE * MAX_CORRECTION_DISTANCE;

    private CameraCollision() {
    }

    static Vector3f correct(Level level, Player anchor, Vector3f desired) {
        if (level == null || anchor == null) {
            return desired;
        }
        Vec3 from = anchor.getEyePosition();
        Vec3 to = new Vec3(desired.x, desired.y, desired.z);
        double distanceSqr = from.distanceToSqr(to);
        if (distanceSqr < 1.0E-4 || distanceSqr > MAX_CORRECTION_DISTANCE_SQR) {
            return desired;
        }
        HitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, anchor));
        if (hit.getType() == HitResult.Type.MISS) {
            return desired;
        }
        Vec3 hitPos = hit.getLocation();
        return new Vector3f((float) hitPos.x, (float) hitPos.y, (float) hitPos.z);
    }
}
