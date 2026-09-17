package com.dimalab.storymodengine.common.model;

import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class ModelDefinition {

    private final ResourceLocation id;
    private final List<ModelNode> roots;
    private final List<AnimationClip> animations;
    private final List<ModelNode> allNodes;
    private final Map<Integer, ModelNode> nodesByIndex;
    private final ModelMetadata metadata;
    private RenderPath cachedRenderPath;

    public ModelDefinition(ResourceLocation id, List<ModelNode> roots, List<AnimationClip> animations) {
        this(id, roots, animations, ModelMetadata.EMPTY);
    }

    public ModelDefinition(ResourceLocation id, List<ModelNode> roots, List<AnimationClip> animations, ModelMetadata metadata) {
        this.id = id;
        this.roots = List.copyOf(roots);
        this.animations = List.copyOf(animations);
        this.metadata = metadata;

        List<ModelNode> flattened = new ArrayList<>();
        for (ModelNode root : roots) {
            flatten(root, flattened);
        }
        this.allNodes = List.copyOf(flattened);

        Map<Integer, ModelNode> byIndex = new LinkedHashMap<>();
        for (ModelNode node : flattened) {
            byIndex.put(node.index(), node);
        }
        this.nodesByIndex = Map.copyOf(byIndex);
    }

    private static void flatten(ModelNode node, List<ModelNode> out) {
        out.add(node);
        for (ModelNode child : node.children()) {
            flatten(child, out);
        }
    }

    public ResourceLocation id() {
        return id;
    }

    public ModelMetadata metadata() {
        return metadata;
    }

    public List<ModelNode> roots() {
        return roots;
    }

    public List<ModelNode> allNodes() {
        return allNodes;
    }

    public ModelNode node(int index) {
        return nodesByIndex.get(index);
    }

    public ModelNode nodeByName(String name) {
        for (ModelNode node : allNodes) {
            if (name.equals(node.name())) {
                return node;
            }
        }
        return null;
    }

    public List<AnimationClip> animations() {
        return animations;
    }

    public AnimationClip animation(String name) {
        for (AnimationClip clip : animations) {
            if (clip.name().equals(name)) {
                return clip;
            }
        }
        return null;
    }

    public boolean hasSkin() {
        for (ModelNode node : allNodes) {
            if (node.skin() != null) {
                return true;
            }
        }
        return false;
    }

    public int meshCount() {
        int count = 0;
        for (ModelNode node : allNodes) {
            if (node.mesh() != null) {
                count++;
            }
        }
        return count;
    }

    public RenderPath renderPath() {
        if (metadata.hasForceRenderPath()) {
            return metadata.forceRenderPath();
        }
        if (cachedRenderPath == null) {
            cachedRenderPath = computeRenderPath();
        }
        return cachedRenderPath;
    }

    private RenderPath computeRenderPath() {
        int count = 0;
        int totalCubes = 0;
        for (ModelNode node : allNodes) {
            if (node.mesh() == null || node.skin() != null) {
                continue;
            }
            for (Primitive primitive : node.mesh().primitives()) {
                if (!primitive.morphTargets().isEmpty()) {
                    continue;
                }
                count++;
                totalCubes += primitive.estimatedCubeCount();
            }
        }
        if (count == 0) {
            return RenderPath.PIPELINE;
        }
        double avgCubes = (double) totalCubes / count;
        boolean batching = count >= 48
                || (count >= 24 && avgCubes <= 4)
                || (count >= 16 && totalCubes >= 128 && avgCubes <= 8);
        return batching ? RenderPath.BATCHING : RenderPath.PIPELINE;
    }
}
