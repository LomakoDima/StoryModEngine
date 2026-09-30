package com.dimalab.storymodengine.common.model;

import net.minecraft.resources.ResourceLocation;

import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class ModelRegistry {

    private static final Map<ResourceLocation, ModelDefinition> MODELS = new ConcurrentHashMap<>();
    private static volatile Set<ResourceLocation> knownIds = Set.of();
    private static volatile Runnable onReset;

    private ModelRegistry() {
    }

    public static void onReset(Runnable callback) {
        onReset = callback;
    }

    public static void reset() {
        Runnable callback = onReset;
        if (callback != null) {
            callback.run();
        }
        MODELS.clear();
    }

    public static void setKnownIds(Collection<ResourceLocation> ids) {
        knownIds = Set.copyOf(ids);
    }

    public static Set<ResourceLocation> knownIds() {
        return knownIds;
    }

    public static void forget(ResourceLocation id) {
        Runnable callback = onReset;
        if (callback != null) {
            callback.run();
        }
        MODELS.remove(id);
    }

    public static void register(ModelDefinition definition) {
        MODELS.put(definition.id(), definition);
    }

    public static ModelDefinition get(ResourceLocation id) {
        return MODELS.get(id);
    }

    public static Collection<ModelDefinition> all() {
        return MODELS.values();
    }
}
