package com.dimalab.storymodengine.client.model;

import com.dimalab.storymodengine.common.model.AnimationClip;
import net.minecraft.world.entity.Entity;

import java.util.Map;
import java.util.Objects;
import java.util.WeakHashMap;

public final class ModelPreviewControl {

    private static final Map<Entity, ModelPreviewControl> CONTROLS = new WeakHashMap<>();

    public volatile String clip;
    public volatile boolean loop = true;
    public volatile boolean playing = true;
    public volatile float speed = 1f;

    private volatile float seekTarget = -1f;
    private volatile float time;
    private volatile float duration;

    private ModelInstance boundInstance;
    private String appliedClip;
    private boolean appliedLoop;
    private long lastNanos;

    public static ModelPreviewControl attach(Entity entity) {
        synchronized (CONTROLS) {
            return CONTROLS.computeIfAbsent(entity, e -> new ModelPreviewControl());
        }
    }

    public static void detach(Entity entity) {
        synchronized (CONTROLS) {
            CONTROLS.remove(entity);
        }
    }

    public static ModelPreviewControl of(Entity entity) {
        synchronized (CONTROLS) {
            return CONTROLS.isEmpty() ? null : CONTROLS.get(entity);
        }
    }

    public void seek(float seconds) {
        seekTarget = Math.max(0f, seconds);
    }

    public float time() {
        return time;
    }

    public float duration() {
        return duration;
    }

    public void drive(ModelInstance instance) {
        long now = System.nanoTime();
        float real = lastNanos == 0L ? 0f : Math.min((now - lastNanos) / 1_000_000_000f, 0.25f);
        lastNanos = now;
        String wanted = clip;
        boolean wantedLoop = loop;
        if (instance != boundInstance || !Objects.equals(wanted, appliedClip) || wantedLoop != appliedLoop) {
            boundInstance = instance;
            appliedClip = wanted;
            appliedLoop = wantedLoop;
            time = 0f;
            restart(instance);
        }
        AnimationClip definition = wanted == null ? null : instance.definition().animation(wanted);
        duration = definition == null ? 0f : definition.duration();
        float target = seekTarget;
        if (target >= 0f) {
            seekTarget = -1f;
            time = duration > 0f ? Math.min(target, duration) : 0f;
            restart(instance);
            instance.seek(time);
            return;
        }
        float step = playing && definition != null ? real * speed : 0f;
        if (step > 0f && duration > 0f) {
            float next = time + step;
            if (next >= duration) {
                if (wantedLoop) {
                    next = next % duration;
                } else {
                    next = duration;
                    playing = false;
                }
            }
            time = next;
        }
        instance.advance(step);
    }

    private void restart(ModelInstance instance) {
        if (appliedClip == null) {
            instance.animator().removeLayer(ModelInstance.PLAY_LAYER_ID);
        } else {
            instance.play(appliedClip, appliedLoop);
        }
    }
}
