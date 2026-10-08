package com.dimalab.storymodengine.common.model.anim;

import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.common.model.AnimationClip;
import com.dimalab.storymodengine.common.model.ModelDefinition;
import com.dimalab.storymodengine.common.model.gltf.ExternalModelIO;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public final class AnimationLibraryLoader {

    private static final Map<ModelDefinition, Map<String, ResourceLocation>> SOURCES = Collections.synchronizedMap(new WeakHashMap<>());

    private AnimationLibraryLoader() {
    }

    public static AnimationLibrary read(ResourceLocation libraryId, ResourceManager resourceManager) {
        ResourceLocation file = AnimationLibrary.fileFor(libraryId);
        byte[] bytes = resourceManager != null ? fromResources(file, resourceManager) : fromClasspath(file);
        if (bytes == null) {
            EngineLog.channel("Model").warn("Animation library {} not found at {}", libraryId, file);
            return null;
        }
        try {
            JsonObject root = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
            return AnimationLibrary.parse(libraryId, root);
        } catch (Exception e) {
            EngineLog.channel("Model").error("Failed to parse animation library " + file, e);
            return null;
        }
    }

    public static ModelDefinition merge(ModelDefinition definition, List<ResourceLocation> libraries, ResourceManager resourceManager) {
        if (libraries.isEmpty()) {
            return definition;
        }
        Set<String> names = new HashSet<>();
        for (AnimationClip clip : definition.animations()) {
            names.add(clip.name());
        }
        List<AnimationClip> merged = new ArrayList<>(definition.animations());
        Map<String, ResourceLocation> sources = new HashMap<>();
        int added = 0;
        for (ResourceLocation libraryId : libraries) {
            AnimationLibrary library = read(libraryId, resourceManager);
            if (library == null) {
                continue;
            }
            for (AnimationLibrary.Clip clip : library.clips().values()) {
                if (!names.add(clip.name())) {
                    continue;
                }
                merged.add(AnimationLibrary.bake(clip, definition));
                sources.put(clip.name(), libraryId);
                added++;
            }
        }
        if (added == 0) {
            return definition;
        }
        EngineLog.channel("Model").debug("{}: {} clip(s) merged from animation libraries", definition.id(), added);
        ModelDefinition result = new ModelDefinition(definition.id(), definition.roots(), merged, definition.metadata());
        SOURCES.put(result, Map.copyOf(sources));
        return result;
    }

    public static ResourceLocation sourceOf(ModelDefinition definition, String clip) {
        Map<String, ResourceLocation> sources = SOURCES.get(definition);
        return sources == null ? null : sources.get(clip);
    }

    private static byte[] fromResources(ResourceLocation file, ResourceManager resourceManager) {
        Optional<Resource> resource = resourceManager.getResource(file);
        if (resource.isEmpty()) {
            return null;
        }
        try (InputStream in = resource.get().open()) {
            return in.readAllBytes();
        } catch (IOException e) {
            EngineLog.channel("Model").error("Failed to read " + file, e);
            return null;
        }
    }

    private static byte[] fromClasspath(ResourceLocation file) {
        byte[] external = ExternalModelIO.read(file);
        if (external != null) {
            return external;
        }
        String path = "/assets/" + file.getNamespace() + "/" + file.getPath();
        try (InputStream in = AnimationLibraryLoader.class.getResourceAsStream(path)) {
            return in == null ? null : in.readAllBytes();
        } catch (IOException e) {
            EngineLog.channel("Model").error("Failed to read " + path + " from the classpath", e);
            return null;
        }
    }
}
