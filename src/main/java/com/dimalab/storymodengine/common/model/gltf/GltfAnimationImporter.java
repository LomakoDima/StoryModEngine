package com.dimalab.storymodengine.common.model.gltf;

import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.common.model.AnimationClip;
import com.dimalab.storymodengine.common.model.AnimationData;
import com.dimalab.storymodengine.common.model.ModelNode;
import com.dimalab.storymodengine.common.model.track.QuatTrack;
import com.dimalab.storymodengine.common.model.track.TrackInterpolation;
import com.dimalab.storymodengine.common.model.track.Vec3Track;
import net.minecraft.resources.ResourceLocation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class GltfAnimationImporter {

    private final GltfDocument document;
    private final GltfAccessorReader accessors;
    private final Map<Integer, ModelNode> nodesByIndex;
    private final ResourceLocation source;

    public GltfAnimationImporter(GltfDocument document, GltfAccessorReader accessors, Map<Integer, ModelNode> nodesByIndex, ResourceLocation source) {
        this.document = document;
        this.accessors = accessors;
        this.nodesByIndex = nodesByIndex;
        this.source = source;
    }

    public List<AnimationClip> importAll() {
        List<AnimationClip> clips = new ArrayList<>();
        if (document.animations == null) {
            return clips;
        }
        for (int i = 0; i < document.animations.size(); i++) {
            GltfDocument.GltfAnimation raw = document.animations.get(i);
            if (raw.channels == null || raw.samplers == null) {
                continue;
            }
            String name = raw.name != null ? raw.name : ("animation_" + i);
            Map<Integer, AnimationData> nodes = importChannels(raw, name);
            if (!nodes.isEmpty()) {
                clips.add(AnimationClip.of(name, nodes));
            }
        }
        return clips;
    }

    private Map<Integer, AnimationData> importChannels(GltfDocument.GltfAnimation raw, String clipName) {
        Map<Integer, AnimationData> byNode = new LinkedHashMap<>();
        for (GltfDocument.GltfAnimationChannel channel : raw.channels) {
            if (channel.target == null || channel.target.node == null || channel.target.node < 0) {
                continue;
            }
            ModelNode node = nodesByIndex.get(channel.target.node);
            if (node == null) {
                EngineLog.channel("Model").debug("{}: animation '{}' targets node {}, which isn't in the imported hierarchy — skipped", source, clipName, channel.target.node);
                continue;
            }

            GltfDocument.GltfAnimationSampler sampler = raw.samplers.get(channel.sampler);
            float[] times = accessors.readFloats(sampler.input);
            if (times.length == 0) {
                continue;
            }

            boolean cubicSpline = "CUBICSPLINE".equals(sampler.interpolation);
            boolean step = "STEP".equals(sampler.interpolation);
            float[] values = accessors.readFloats(sampler.output);

            AnimationData data = byNode.computeIfAbsent(node.index(), k -> new AnimationData());
            switch (channel.target.path) {
                case "translation" -> data.translation = translationTrack(values, times, cubicSpline, step, node);
                case "rotation" -> data.rotation = rotationTrack(values, times, cubicSpline, step, node);
                case "scale" -> data.scale = scaleTrack(values, times, cubicSpline, step, node);
                default -> {
                }
            }
        }
        return byNode;
    }

    private static int stride(int componentCount, boolean cubicSpline) {
        return cubicSpline ? componentCount * 3 : componentCount;
    }

    private static int offset(int componentCount, boolean cubicSpline) {
        return cubicSpline ? componentCount : 0;
    }

    private Vec3Track translationTrack(float[] values, float[] times, boolean cubicSpline, boolean step, ModelNode node) {
        int count = times.length;
        int stride = stride(3, cubicSpline);
        int offset = offset(3, cubicSpline);
        Vector3f bind = node.bindTranslation();
        Vector3f[] deltas = new Vector3f[count];
        Vector3f[] inTangents = cubicSpline ? new Vector3f[count] : null;
        Vector3f[] outTangents = cubicSpline ? new Vector3f[count] : null;
        for (int i = 0; i < count; i++) {
            int base = i * stride + offset;
            deltas[i] = new Vector3f(values[base] - bind.x, values[base + 1] - bind.y, values[base + 2] - bind.z);
            if (cubicSpline) {
                int keyframeBase = i * stride;
                inTangents[i] = new Vector3f(values[keyframeBase], values[keyframeBase + 1], values[keyframeBase + 2]);
                int outBase = keyframeBase + 2 * 3;
                outTangents[i] = new Vector3f(values[outBase], values[outBase + 1], values[outBase + 2]);
            }
        }
        return cubicSpline
                ? new Vec3Track(times, deltas, inTangents, outTangents, TrackInterpolation.CUBICSPLINE)
                : new Vec3Track(times, deltas, step);
    }

    private QuatTrack rotationTrack(float[] values, float[] times, boolean cubicSpline, boolean step, ModelNode node) {
        int count = times.length;
        int stride = stride(4, cubicSpline);
        int offset = offset(4, cubicSpline);
        Quaternionf bindInverse = new Quaternionf(node.bindRotation()).invert();
        Quaternionf[] deltas = new Quaternionf[count];
        Quaternionf[] inTangents = cubicSpline ? new Quaternionf[count] : null;
        Quaternionf[] outTangents = cubicSpline ? new Quaternionf[count] : null;
        for (int i = 0; i < count; i++) {
            int base = i * stride + offset;
            Quaternionf absolute = new Quaternionf(values[base], values[base + 1], values[base + 2], values[base + 3]);
            deltas[i] = new Quaternionf(bindInverse).mul(absolute).normalize();
            if (cubicSpline) {
                int keyframeBase = i * stride;
                Quaternionf inRaw = new Quaternionf(values[keyframeBase], values[keyframeBase + 1], values[keyframeBase + 2], values[keyframeBase + 3]);
                inTangents[i] = new Quaternionf(bindInverse).mul(inRaw);
                int outBase = keyframeBase + 2 * 4;
                Quaternionf outRaw = new Quaternionf(values[outBase], values[outBase + 1], values[outBase + 2], values[outBase + 3]);
                outTangents[i] = new Quaternionf(bindInverse).mul(outRaw);
            }
        }
        return cubicSpline
                ? new QuatTrack(times, deltas, inTangents, outTangents, TrackInterpolation.CUBICSPLINE)
                : new QuatTrack(times, deltas, step);
    }

    private Vec3Track scaleTrack(float[] values, float[] times, boolean cubicSpline, boolean step, ModelNode node) {
        int count = times.length;
        int stride = stride(3, cubicSpline);
        int offset = offset(3, cubicSpline);
        Vector3f bind = node.bindScale();
        Vector3f[] deltas = new Vector3f[count];
        Vector3f[] inTangents = cubicSpline ? new Vector3f[count] : null;
        Vector3f[] outTangents = cubicSpline ? new Vector3f[count] : null;
        for (int i = 0; i < count; i++) {
            int base = i * stride + offset;
            deltas[i] = new Vector3f(safeDivide(values[base], bind.x), safeDivide(values[base + 1], bind.y), safeDivide(values[base + 2], bind.z));
            if (cubicSpline) {
                int keyframeBase = i * stride;
                inTangents[i] = new Vector3f(safeDivide(values[keyframeBase], bind.x), safeDivide(values[keyframeBase + 1], bind.y), safeDivide(values[keyframeBase + 2], bind.z));
                int outBase = keyframeBase + 2 * 3;
                outTangents[i] = new Vector3f(safeDivide(values[outBase], bind.x), safeDivide(values[outBase + 1], bind.y), safeDivide(values[outBase + 2], bind.z));
            }
        }
        return cubicSpline
                ? new Vec3Track(times, deltas, inTangents, outTangents, TrackInterpolation.CUBICSPLINE)
                : new Vec3Track(times, deltas, step);
    }

    private static float safeDivide(float value, float bind) {
        return Math.abs(bind) < 1.0e-6f ? 1f : value / bind;
    }
}
