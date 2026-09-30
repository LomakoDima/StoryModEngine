package com.dimalab.storymodengine.client.cinematic;

import com.dimalab.storymodengine.client.vfx.EffectHandle;
import com.dimalab.storymodengine.client.vfx.VfxEngine;
import com.dimalab.storymodengine.common.cinematic.CutsceneContext;
import com.dimalab.storymodengine.common.cinematic.track.VfxTrack;
import com.dimalab.storymodengine.common.logging.EngineLog;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.LinkedHashMap;
import java.util.Map;

public final class VfxCueApplier {

    private static final Map<String, EffectHandle> HANDLES = new LinkedHashMap<>();

    private VfxCueApplier() {
    }

    public static void apply(VfxTrack.Cue cue, CutsceneContext context) {
        switch (cue.action()) {
            case PLAY -> play(cue, context);
            case STOP -> stop(cue);
            case PARAM -> {
                EffectHandle handle = HANDLES.get(cue.name());
                if (handle != null) {
                    handle.setParam(cue.param(), (float) cue.value());
                }
            }
            case COLOR -> {
                EffectHandle handle = HANDLES.get(cue.name());
                if (handle != null) {
                    handle.setColor(cue.param(), (int) cue.value());
                }
            }
        }
    }

    private static void play(VfxTrack.Cue cue, CutsceneContext context) {
        if (cue.effect() == null) {
            EngineLog.channel("Cinematic").warn("VFX cue at tick {} has no effect id", cue.tick());
            return;
        }
        Vector3f offset = cue.offset() == null ? new Vector3f() : cue.offset();
        EffectHandle handle;
        if (!cue.actor().isEmpty()) {
            Integer entityId = context.actorEntityId(cue.actor());
            Entity entity = entityId == null ? null : context.level().getEntity(entityId);
            if (entity == null) {
                EngineLog.channel("Cinematic").warn("VFX cue at tick {}: no actor '{}'", cue.tick(), cue.actor());
                return;
            }
            handle = VfxEngine.playAtBone(cue.effect(), entity, cue.bone().isEmpty() ? null : cue.bone(), cue.follow(),
                    new Vec3(offset.x, offset.y, offset.z), cue.params());
        } else {
            Vector3f position = cue.position();
            if (position == null) {
                EngineLog.channel("Cinematic").warn("VFX cue at tick {} needs \"actor\" or \"position\"", cue.tick());
                return;
            }
            Vector3f world = context.frame().toWorld(new Vector3f(position).add(offset));
            handle = VfxEngine.play(cue.effect(), world.x, world.y, world.z, cue.params());
        }
        if (!cue.name().isEmpty()) {
            EffectHandle previous = HANDLES.put(cue.name(), handle);
            if (previous != null) {
                previous.stop();
            }
        }
    }

    private static void stop(VfxTrack.Cue cue) {
        if (cue.name().isEmpty()) {
            clear(cue.immediate());
            return;
        }
        EffectHandle handle = HANDLES.remove(cue.name());
        if (handle == null) {
            return;
        }
        if (cue.immediate()) {
            handle.kill();
        } else {
            handle.stop();
        }
    }

    public static void clear(boolean immediate) {
        for (EffectHandle handle : HANDLES.values()) {
            if (immediate) {
                handle.kill();
            } else {
                handle.stop();
            }
        }
        HANDLES.clear();
    }
}
