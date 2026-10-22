package com.dimalab.storymodengine.client.model.animator.expr;

import com.dimalab.storymodengine.client.model.locomotion.LocomotionState;
import com.dimalab.storymodengine.common.model.AnimationEventDef;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class AnimEvalContext {

    public LivingEntity entity;

    public Entity eventEntity;

    public Map<String, List<AnimationEventDef>> events = Map.of();

    public float partialTick;
    public float gameTime;
    public float time;
    public float deltaTime;

    public float layerTime;
    public float layerAge;
    public float layerWeight;
    public float stateTime;

    public float horizontalSpeed;
    public float localForwardSpeed;
    public float localSideSpeed;
    public float signedHorizontalSpeed;

    public float limbSwing;
    public float limbSwingAmount;

    public float bodyYaw;
    public float headYaw;
    public float headPitch;
    public float headBodyYawDelta;

    public final Map<String, Float> variables = new HashMap<>();

    public final Map<String, Float> temporaries = new HashMap<>();

    public Map<String, Float> data = Map.of();

    public final Map<String, Float> curves = new HashMap<>();

    public final Map<String, Float> previousCurves = new HashMap<>();

    public float curveWeight = 1f;

    public LocomotionState locomotion;

    public void beginCurves() {
        previousCurves.clear();
        previousCurves.putAll(curves);
        curves.clear();
        curveWeight = 1f;
    }

    public float curve(String name) {
        Float current = curves.get(name);
        if (current != null) {
            return current;
        }
        Float previous = previousCurves.get(name);
        return previous != null ? previous : 0f;
    }

    public void writeCurve(String name, float value) {
        curves.merge(name, value * curveWeight, Float::sum);
    }

    float override(String name) {
        Float value = variables.get(name);
        return value != null ? value : 0f;
    }
}
