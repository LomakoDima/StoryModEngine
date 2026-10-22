package com.dimalab.storymodengine.client.model.animator;

import com.dimalab.storymodengine.common.logging.EngineLog;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

public final class AnimatorPresets {

    private static final Map<String, Supplier<List<AnimatorLayerSpec>>> REGISTRY = new ConcurrentHashMap<>();

    static {
        register(StandardPlayerAnimatorPreset.ID, StandardPlayerAnimatorPreset::create);
        register(AlsHumanoidPreset.ID, AlsHumanoidPreset::create);
    }

    private AnimatorPresets() {
    }

    public static void register(String id, Supplier<List<AnimatorLayerSpec>> factory) {
        REGISTRY.put(id, factory);
    }

    public static List<AnimatorLayerSpec> get(String id) {
        Supplier<List<AnimatorLayerSpec>> factory = REGISTRY.get(id);
        if (factory == null) {
            EngineLog.channel("Model").warn("Unknown animation controller preset '{}' — model will load with no attached layers", id);
            return List.of();
        }
        return factory.get();
    }
}
