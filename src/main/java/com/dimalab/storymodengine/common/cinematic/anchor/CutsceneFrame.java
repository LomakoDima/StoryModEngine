package com.dimalab.storymodengine.common.cinematic.anchor;

import com.dimalab.storymodengine.api.math.Angles;
import com.dimalab.storymodengine.common.cinematic.state.CameraState;
import org.joml.Vector3f;

public record CutsceneFrame(float x, float y, float z, float yaw) {

    public static final CutsceneFrame IDENTITY = new CutsceneFrame(0f, 0f, 0f, 0f);

    public boolean isIdentity() {
        return x == 0f && y == 0f && z == 0f && yaw == 0f;
    }

    public Vector3f toWorld(Vector3f local) {
        if (local == null) {
            return null;
        }
        if (isIdentity()) {
            return new Vector3f(local);
        }
        double radians = Math.toRadians(yaw);
        float cos = (float) Math.cos(radians);
        float sin = (float) Math.sin(radians);
        return new Vector3f(
                x + local.x * cos - local.z * sin,
                y + local.y,
                z + local.x * sin + local.z * cos);
    }

    public Vector3f toLocal(Vector3f world) {
        if (world == null) {
            return null;
        }
        double radians = Math.toRadians(-yaw);
        float cos = (float) Math.cos(radians);
        float sin = (float) Math.sin(radians);
        float dx = world.x - x;
        float dz = world.z - z;
        return new Vector3f(dx * cos - dz * sin, world.y - y, dx * sin + dz * cos);
    }

    public CameraState apply(CameraState state) {
        if (state == null || isIdentity()) {
            return state;
        }
        float[] yawPitch = Angles.toYawPitch(state.rotation());
        return new CameraState(
                toWorld(state.position()),
                Angles.fromYawPitch(yawPitch[0] + yaw, yawPitch[1]),
                state.fov(),
                state.roll());
    }
}
