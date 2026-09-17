package com.dimalab.storymodengine.common.model;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;

public final class ModelSpace {

    public static final int ROOT_INDEX = -1;

    private ModelSpace() {
    }

    public static boolean needsFacingCorrection(String generator) {
        return generator == null || !generator.toLowerCase(java.util.Locale.ROOT).contains("blockbench");
    }

    public static boolean needsFacingCorrection(String generator, ModelMetadata.Facing facing) {
        return switch (facing) {
            case GLTF -> true;
            case MINECRAFT -> false;
            case AUTO -> needsFacingCorrection(generator);
        };
    }

    public static List<ModelNode> place(List<ModelNode> roots, boolean facesPositiveZ, float unitsPerBlock) {
        if (roots.isEmpty() || (!facesPositiveZ && unitsPerBlock == 1f)) {
            return roots;
        }

        Quaternionf rotation = facesPositiveZ
                ? new Quaternionf().rotateY((float) Math.PI)
                : new Quaternionf();
        float s = 1f / unitsPerBlock;

        ModelNode correction = new ModelNode(ROOT_INDEX, "__model_space__",
                new Vector3f(), rotation, new Vector3f(s, s, s), null, null);
        for (ModelNode root : roots) {
            correction.addChild(root);
        }
        return List.of(correction);
    }
}
