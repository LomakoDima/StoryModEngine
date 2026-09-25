package com.dimalab.storymodengine.client.model;

import com.dimalab.storymodengine.client.model.animator.expr.AnimEvalContext;
import com.dimalab.storymodengine.client.vfx.EffectHandle;
import com.dimalab.storymodengine.client.vfx.VfxEngine;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.common.model.AnimationEventDef;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class AnimationEvents {

    private static final Set<String> WARNED = new HashSet<>();
    private static final Vector3d SCRATCH = new Vector3d();

    private AnimationEvents() {
    }

    public static void scan(AnimEvalContext context, String clip, float before, float rawAfter, float after, float duration, boolean looping) {
        if (context.eventEntity == null || context.events.isEmpty() || context.deltaTime <= 0f || duration <= 0f) {
            return;
        }
        List<AnimationEventDef> events = context.events.get(clip);
        if (events == null) {
            return;
        }
        boolean fromStart = before <= 0f;
        if (rawAfter >= before) {
            if (looping && rawAfter > duration) {
                fire(context.eventEntity, events, before, duration, fromStart);
                fire(context.eventEntity, events, 0f, after, true);
            } else {
                fire(context.eventEntity, events, before, Math.min(rawAfter, duration), fromStart);
            }
        } else if (looping && rawAfter < 0f) {
            fire(context.eventEntity, events, 0f, before, true);
            fire(context.eventEntity, events, after, duration, false);
        } else {
            fire(context.eventEntity, events, Math.max(0f, rawAfter), before, false);
        }
    }

    private static void fire(Entity entity, List<AnimationEventDef> events, float from, float to, boolean inclusive) {
        for (AnimationEventDef event : events) {
            float t = event.time();
            if ((t > from || (inclusive && t == from)) && t <= to) {
                dispatch(entity, event);
            }
        }
    }

    private static void dispatch(Entity entity, AnimationEventDef event) {
        try {
            if (event.vfx() != null) {
                ResourceLocation id = ResourceLocation.tryParse(event.vfx());
                if (id != null) {
                    EffectHandle handle = VfxEngine.playAtBone(id, entity, event.bone(), event.follow(),
                            new Vec3(event.offsetX(), event.offsetY(), event.offsetZ()), event.params());
                    if (event.duration() > 0f) {
                        handle.stopAfter(event.duration());
                    }
                } else if (WARNED.add(event.vfx())) {
                    EngineLog.channel("Model").warn("Animation event: '{}' is not a valid VFX id", event.vfx());
                }
            }
            if (event.sound() != null) {
                playSound(entity, event);
            }
        } catch (RuntimeException e) {
            if (WARNED.add("error:" + event)) {
                EngineLog.channel("Model").error("Animation event failed: " + event, e);
            }
        }
    }

    private static void playSound(Entity entity, AnimationEventDef event) {
        var level = Minecraft.getInstance().level;
        ResourceLocation id = ResourceLocation.tryParse(event.sound());
        if (level == null || id == null) {
            return;
        }
        SoundEvent sound = BuiltInRegistries.SOUND_EVENT.getOptional(id).orElseGet(() -> SoundEvent.createVariableRangeEvent(id));
        double x = entity.getX();
        double y = entity.getY() + entity.getBbHeight() * 0.5;
        double z = entity.getZ();
        if (event.bone() != null && ModelPoses.boneWorld(entity.getId(), event.bone(), SCRATCH)) {
            x = SCRATCH.x;
            y = SCRATCH.y;
            z = SCRATCH.z;
        }
        level.playLocalSound(x, y, z, sound, entity.getSoundSource(), event.volume(), event.pitch(), false);
    }
}
