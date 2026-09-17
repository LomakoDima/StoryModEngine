package com.dimalab.storymodengine.common.voxel;

import com.dimalab.storymodengine.common.logging.EngineLog;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

final class ShapeCache {

    private record RotatedKey(ResourceLocation model, Direction rotation) {
    }

    private static final Map<ResourceLocation, ShapeDefinition> DEFINITIONS = new ConcurrentHashMap<>();
    private static final Map<RotatedKey, VoxelShape> ROTATED_SHAPES = new ConcurrentHashMap<>();

    private ShapeCache() {
    }

    static ShapeDefinition definition(ResourceLocation modelId) {
        return DEFINITIONS.computeIfAbsent(modelId, id -> {
            EngineLog.channel("Voxel").debug("Loading model {} (cache miss).", id);
            return ModelShapeLoader.load(id);
        });
    }

    static VoxelShape shape(ResourceLocation modelId, Direction rotation) {
        return ROTATED_SHAPES.computeIfAbsent(new RotatedKey(modelId, rotation),
                key -> definition(key.model()).rotated(key.rotation()).toVoxelShape());
    }

    static void clear() {
        DEFINITIONS.clear();
        ROTATED_SHAPES.clear();
    }
}
