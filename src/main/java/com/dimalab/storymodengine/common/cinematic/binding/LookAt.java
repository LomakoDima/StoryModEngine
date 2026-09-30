package com.dimalab.storymodengine.common.cinematic.binding;

import com.dimalab.storymodengine.common.cinematic.CutsceneContext;
import com.dimalab.storymodengine.common.cinematic.actor.ActorBinding;
import com.dimalab.storymodengine.common.logging.EngineLog;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public final class LookAt implements Binding<Vector3f> {

    private final Binding<Vector3f> delegate;

    private LookAt(Binding<Vector3f> delegate) {
        this.delegate = delegate;
    }

    public static LookAt position(Vector3f position) {
        return new LookAt(context -> context.frame().toWorld(position));
    }

    public static LookAt entity(String bindingName) {
        ActorBinding actor = ActorBinding.named(bindingName);
        return new LookAt(context -> {
            Entity entity = actor.resolve(context.level(), context);
            if (entity == null) {
                EngineLog.channel("Cinematic").debug("LookAt: binding '{}' did not resolve to an entity", bindingName);
                return null;
            }
            Vec3 eye = entity.getEyePosition();
            return new Vector3f((float) eye.x, (float) eye.y, (float) eye.z);
        });
    }

    @Override
    public Vector3f resolve(CutsceneContext context) {
        return delegate.resolve(context);
    }
}
