package com.dimalab.storymodengine.client.cinematic;

import com.dimalab.storymodengine.common.cinematic.state.CameraState;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.api.math.Angles;
import com.dimalab.storymodengine.api.math.interp.Interpolators;
import com.dimalab.storymodengine.api.math.interp.TickValue;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.level.Level;
import org.joml.Quaternionf;
import org.joml.Vector3f;

final class CameraRig {

    private final TickValue<Vector3f> position = TickValue.of(Interpolators.VECTOR3F, new Vector3f());
    private final TickValue<Quaternionf> rotation = TickValue.of(Interpolators.QUATERNION_SLERP, new Quaternionf());
    private final TickValue<Float> fov = TickValue.of(Interpolators.FLOAT, 70f);
    private final TickValue<Float> roll = TickValue.of(Interpolators.FLOAT, 0f);

    private Marker marker;
    private Entity previousCameraEntity;
    private Level level;
    private boolean active;

    void start(Level level) {
        Minecraft minecraft = Minecraft.getInstance();
        previousCameraEntity = minecraft.getCameraEntity();
        this.level = level;
        marker = new Marker(EntityType.MARKER, level);
        position.reset(new Vector3f());
        rotation.reset(new Quaternionf());
        fov.reset(70f);
        roll.reset(0f);
        active = true;
        minecraft.setCameraEntity(marker);
        EngineLog.channel("Cinematic").debug("Camera rig engaged");
    }

    void stop() {
        if (!active) {
            return;
        }
        active = false;
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.setCameraEntity(previousCameraEntity != null ? previousCameraEntity : minecraft.player);
        marker = null;
        level = null;
        EngineLog.channel("Cinematic").debug("Camera rig released");
    }

    boolean isActive() {
        return active;
    }

    void tick(CameraState state) {
        if (!active) {
            return;
        }
        position.tick(state.position());
        rotation.tick(state.rotation());
        fov.tick(state.fov());
        roll.tick(state.roll());
    }

    void snap(CameraState state) {
        if (!active) {
            return;
        }
        position.reset(state.position());
        rotation.reset(state.rotation());
        fov.reset(state.fov());
        roll.reset(state.roll());
    }

    float renderFrame(float partialTick) {
        if (!active || marker == null) {
            return fov.current();
        }
        Vector3f pos = CameraCollision.correct(level, Minecraft.getInstance().player, position.get(partialTick));
        float[] yawPitch = Angles.toYawPitch(rotation.get(partialTick));
        marker.setPosRaw(pos.x, pos.y, pos.z);
        marker.setYRot(yawPitch[0]);
        marker.setXRot(yawPitch[1]);
        marker.setOldPosAndRot();
        return fov.get(partialTick);
    }

    float roll(float partialTick) {
        return active ? roll.get(partialTick) : 0f;
    }
}
