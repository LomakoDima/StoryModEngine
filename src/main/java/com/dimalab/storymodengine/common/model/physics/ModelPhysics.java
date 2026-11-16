package com.dimalab.storymodengine.common.model.physics;

import com.dimalab.storymodengine.common.StoryModEngine;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.common.model.ModelDefinition;
import com.dimalab.storymodengine.common.model.ModelRegistry;
import com.dimalab.storymodengine.common.model.ModelLoading;
import com.dimalab.storymodengine.common.model.gltf.ExternalModelIO;
import com.dimalab.storymodengine.common.voxel.ShapeDefinition;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class ModelPhysics {

    private static final String DIRECTORY = "storymodengine/models";
    private static final String[] EXTENSIONS = {".gltf", ".glb"};

    private static final Map<ResourceLocation, ModelDefinition> CLASSPATH_CACHE = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, String> CACHE_STAMPS = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, ModelBounds> BOUNDS_CACHE = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, ModelBounds> FOOTPRINT_CACHE = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, Map<Integer, ModelBounds>> PER_NODE_BOUNDS_CACHE = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, ShapeDefinition> SHAPE_CACHE = new ConcurrentHashMap<>();

    private ModelPhysics() {
    }

    public static ResourceLocation idFor(String name, String extension) {
        return new ResourceLocation(StoryModEngine.MODID, DIRECTORY + "/" + name + extension);
    }

    public static ModelDefinition resolve(String name) {
        for (String extension : EXTENSIONS) {
            ResourceLocation id = idFor(name, extension);
            ModelDefinition registered = ModelRegistry.get(id);
            if (registered != null) {
                return registered;
            }
            ModelDefinition fromClasspath = fromClasspath(id);
            if (fromClasspath != null) {
                return fromClasspath;
            }
        }
        return null;
    }

    private static ModelDefinition fromClasspath(ResourceLocation id) {
        String stamp = com.dimalab.storymodengine.common.model.gltf.ExternalModelIO.stamp(id);
        ModelDefinition cached = CLASSPATH_CACHE.get(id);
        if (cached != null && java.util.Objects.equals(stamp, CACHE_STAMPS.get(id))) {
            return cached;
        }
        if (cached != null) {
            forget(id);
        }
        byte[] bytes = readClasspath(id);
        if (bytes == null) {
            return null;
        }
        try {
            ModelDefinition definition = ModelLoading.load(id, bytes, readClasspath(ModelLoading.metadataIdFor(id)), null);
            CLASSPATH_CACHE.put(id, definition);
            if (stamp != null) {
                CACHE_STAMPS.put(id, stamp);
            }
            return definition;
        } catch (Exception e) {
            EngineLog.channel("Model").error("Failed to parse " + id + " from the classpath", e);
            return null;
        }
    }

    private static byte[] readClasspath(ResourceLocation id) {
        byte[] external = ExternalModelIO.read(id);
        if (external != null) {
            return external;
        }
        String path = "/assets/" + id.getNamespace() + "/" + id.getPath();
        try (InputStream in = ModelPhysics.class.getResourceAsStream(path)) {
            return in == null ? null : in.readAllBytes();
        } catch (IOException e) {
            EngineLog.channel("Model").error("Failed to read " + path + " from the classpath", e);
            return null;
        }
    }

    public static ModelBounds bounds(String name) {
        ModelDefinition definition = resolve(name);
        if (definition == null) {
            return ModelBounds.EMPTY;
        }
        return BOUNDS_CACHE.computeIfAbsent(definition.id(), k -> ModelBounds.of(definition));
    }

    public static ModelBounds footprint(String name) {
        ModelDefinition definition = resolve(name);
        if (definition == null) {
            return ModelBounds.EMPTY;
        }
        return FOOTPRINT_CACHE.computeIfAbsent(definition.id(), k -> ModelBounds.footprint(definition));
    }

    public static Map<Integer, ModelBounds> perNodeBounds(ModelDefinition definition) {
        return PER_NODE_BOUNDS_CACHE.computeIfAbsent(definition.id(), id -> ModelBounds.perNode(definition));
    }

    public static ShapeDefinition blockShape(String name) {
        ModelDefinition definition = resolve(name);
        if (definition == null) {
            return ShapeDefinition.EMPTY;
        }
        return SHAPE_CACHE.computeIfAbsent(definition.id(), k -> ModelVoxelizer.forBlock(definition));
    }

    private static void forget(ResourceLocation id) {
        CLASSPATH_CACHE.remove(id);
        CACHE_STAMPS.remove(id);
        BOUNDS_CACHE.remove(id);
        FOOTPRINT_CACHE.remove(id);
        PER_NODE_BOUNDS_CACHE.remove(id);
        SHAPE_CACHE.remove(id);
    }

    public static void clearCache() {
        CACHE_STAMPS.clear();
        CLASSPATH_CACHE.clear();
        BOUNDS_CACHE.clear();
        FOOTPRINT_CACHE.clear();
        PER_NODE_BOUNDS_CACHE.clear();
        SHAPE_CACHE.clear();
    }
}
