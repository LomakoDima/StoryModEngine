package com.dimalab.storymodengine.client.model;

import com.dimalab.storymodengine.client.model.animator.AnimationLayer;
import com.dimalab.storymodengine.client.model.animator.LayerPose;
import com.dimalab.storymodengine.client.model.animator.PoseTarget;
import com.dimalab.storymodengine.client.model.animator.expr.AnimEvalContext;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class ModelAnimator {

    private final List<AnimationLayer> layers = new ArrayList<>();

    public List<AnimationLayer> layers() {
        return layers;
    }

    public AnimationLayer addLayer(AnimationLayer layer) {
        layers.add(layer);
        return layer;
    }

    public AnimationLayer layer(String id) {
        for (AnimationLayer layer : layers) {
            if (layer.id().equals(id)) {
                return layer;
            }
        }
        return null;
    }

    public void removeLayer(String id) {
        layers.removeIf(l -> l.id().equals(id));
    }

    public void clear() {
        layers.clear();
    }

    public void applyTo(PoseTarget target, AnimEvalContext context) {
        if (layers.isEmpty()) {
            return;
        }
        List<AnimationLayer> ordered = new ArrayList<>(layers);
        ordered.sort(Comparator.comparingInt(AnimationLayer::priority));
        for (AnimationLayer layer : ordered) {
            float weight = layer.weight(context);
            if (weight <= 0f) {
                continue;
            }
            LayerPose sampled = layer.sample(target, context);
            if (sampled == null) {
                continue;
            }
            float finalWeight = weight * sampled.weightScale;
            if (finalWeight <= 0f) {
                continue;
            }
            sampled.pose.applyTo(target.nodesByIndex(), layer.blendMode(), finalWeight, sampled.reference);
        }
        layers.removeIf(AnimationLayer::finished);
    }
}
