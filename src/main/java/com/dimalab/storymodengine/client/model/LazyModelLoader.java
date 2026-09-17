package com.dimalab.storymodengine.client.model;

import com.dimalab.storymodengine.common.concurrent.Async;
import com.dimalab.storymodengine.common.concurrent.StateFlow;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.common.model.ModelDefinition;
import com.dimalab.storymodengine.common.model.ModelLoadState;
import com.dimalab.storymodengine.common.model.ModelLoading;
import com.dimalab.storymodengine.common.model.ModelRegistry;
import com.dimalab.storymodengine.common.model.physics.ModelPhysics;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public final class LazyModelLoader {

    private static final String[] EXTENSIONS = {".gltf", ".glb"};

    private static final Map<ResourceLocation, StateFlow<ModelLoadState>> STATES = new ConcurrentHashMap<>();

    private static final Map<String, ResourceLocation> NAME_TO_ID_CACHE = new ConcurrentHashMap<>();

    private LazyModelLoader() {
    }

    public static void clearStates() {
        STATES.clear();
        NAME_TO_ID_CACHE.clear();
    }

    public static void requestByName(String name) {
        ResourceLocation cached = NAME_TO_ID_CACHE.get(name);
        if (cached != null) {
            request(cached);
            return;
        }
        for (String extension : EXTENSIONS) {
            ResourceLocation candidate = ModelPhysics.idFor(name, extension);
            if (Minecraft.getInstance().getResourceManager().getResource(candidate).isPresent()) {
                NAME_TO_ID_CACHE.put(name, candidate);
                request(candidate);
                return;
            }
        }
    }

    public static ModelDefinition resolveOrRequestByName(String name) {
        ResourceLocation cached = NAME_TO_ID_CACHE.get(name);
        if (cached != null) {
            return resolveOrRequest(cached);
        }
        for (String extension : EXTENSIONS) {
            ResourceLocation candidate = ModelPhysics.idFor(name, extension);
            if (Minecraft.getInstance().getResourceManager().getResource(candidate).isPresent()) {
                NAME_TO_ID_CACHE.put(name, candidate);
                return resolveOrRequest(candidate);
            }
        }
        return null;
    }

    public static StateFlow<ModelLoadState> stateFor(ResourceLocation id) {
        return STATES.computeIfAbsent(id, k -> new StateFlow<>(ModelLoadState.NOT_LOADED));
    }

    public static void request(ResourceLocation id) {
        StateFlow<ModelLoadState> state = stateFor(id);
        ModelLoadState current = state.value();
        if (current == ModelLoadState.LOADING || current == ModelLoadState.LOADED) {
            return;
        }
        state.set(ModelLoadState.LOADING);
        ResourceManager resourceManager = Minecraft.getInstance().getResourceManager();
        Async.io()
                .supply(() -> readBytes(id, resourceManager))
                .thenApply(bytes -> ModelLoading.load(id, bytes, readSidecarBytes(id, resourceManager), resourceManager))
                .thenMain(definition -> {
                    ModelRegistry.register(definition);
                    state.set(ModelLoadState.LOADED);
                })
                .onFailure(throwable -> {
                    EngineLog.channel("Model").error("Failed to load " + id, throwable);
                    state.set(ModelLoadState.FAILED);
                });
    }

    public static ModelDefinition resolveOrRequest(ResourceLocation id) {
        ModelDefinition registered = ModelRegistry.get(id);
        if (registered != null) {
            return registered;
        }
        request(id);
        return null;
    }

    private static byte[] readBytes(ResourceLocation id, ResourceManager resourceManager) {
        try (InputStream in = resourceManager.open(id)) {
            return in.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read " + id, e);
        }
    }

    private static byte[] readSidecarBytes(ResourceLocation id, ResourceManager resourceManager) {
        ResourceLocation sidecarId = ModelLoading.metadataIdFor(id);
        Optional<Resource> sidecar = resourceManager.getResource(sidecarId);
        if (sidecar.isEmpty()) {
            return null;
        }
        try (InputStream in = sidecar.get().open()) {
            return in.readAllBytes();
        } catch (IOException e) {
            EngineLog.channel("Model").error("Failed to read " + sidecarId, e);
            return null;
        }
    }
}
