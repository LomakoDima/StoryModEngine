package com.dimalab.storymodengine.client.cinematic;

import com.dimalab.storymodengine.common.cinematic.state.ActorState;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.api.math.Angles;
import net.minecraft.world.entity.Entity;
import org.joml.Quaternionf;
import org.joml.Vector3f;

final class ActorApplier {

    private ActorApplier() {
    }

    static void apply(Entity entity, ActorState state) {
        if (entity == null) {
            EngineLog.channel("Cinematic").debug("ActorApplier: binding did not resolve to an entity, skipping this tick");
            return;
        }
        state.position().ifPresent(pos -> setPosition(entity, pos));
        state.rotation().ifPresent(rot -> setRotation(entity, rot));
        state.visible().ifPresent(visible -> entity.setInvisible(!visible));
    }

    private static void setPosition(Entity entity, Vector3f pos) {
        entity.setPosRaw(pos.x, pos.y, pos.z);
    }

    private static void setRotation(Entity entity, Quaternionf rotation) {
        float[] yawPitch = Angles.toYawPitch(rotation);
        entity.setYRot(yawPitch[0]);
        entity.setXRot(yawPitch[1]);
        entity.setYHeadRot(yawPitch[0]);
    }
}
