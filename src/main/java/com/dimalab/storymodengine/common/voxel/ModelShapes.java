package com.dimalab.storymodengine.common.voxel;

import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class ModelShapes {

    private ModelShapes() {
    }

    public static ShapeDefinition load(ResourceLocation modelId) {
        return ShapeCache.definition(modelId);
    }

    public static ShapeDefinition load(String modelId) {
        return load(new ResourceLocation(modelId));
    }

    public static VoxelShape get(ResourceLocation modelId, Direction facing) {
        return ShapeCache.shape(modelId, facing);
    }

    public static VoxelShape get(String modelId, Direction facing) {
        return get(new ResourceLocation(modelId), facing);
    }

    public static void clearCache() {
        ShapeCache.clear();
    }
}
