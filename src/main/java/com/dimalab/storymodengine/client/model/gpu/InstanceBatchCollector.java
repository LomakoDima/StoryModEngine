package com.dimalab.storymodengine.client.model.gpu;

import com.dimalab.storymodengine.client.model.RenderFrameClock;
import com.dimalab.storymodengine.common.model.Primitive;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

public final class InstanceBatchCollector {

    public static final class InstanceData {
        private static final int FLOATS_PER_INSTANCE = 16 + 9;

        private float[] matrixData = new float[FLOATS_PER_INSTANCE * 8];
        private int[] overlayLight = new int[2 * 8];
        private int count;
        private long frame = -1;

        private void add(long currentFrame, Matrix4f modelView, Matrix3f normalMatrix, int overlay, int light) {
            if (currentFrame != frame) {
                frame = currentFrame;
                count = 0;
            }
            ensureCapacity(count + 1);
            int offset = count * FLOATS_PER_INSTANCE;
            modelView.get(matrixData, offset);
            normalMatrix.get(matrixData, offset + 16);
            overlayLight[count * 2] = overlay;
            overlayLight[count * 2 + 1] = light;
            count++;
        }

        private void ensureCapacity(int needed) {
            if (needed * FLOATS_PER_INSTANCE <= matrixData.length) {
                return;
            }
            int newCount = Math.max(needed, count * 2);
            matrixData = Arrays.copyOf(matrixData, newCount * FLOATS_PER_INSTANCE);
            overlayLight = Arrays.copyOf(overlayLight, newCount * 2);
        }

        long frame() {
            return frame;
        }

        public int count() {
            return count;
        }

        public float[] matrixData() {
            return matrixData;
        }

        public int[] overlayLight() {
            return overlayLight;
        }
    }

    public record Batch(Primitive primitive, ResourceLocation texture, InstanceData data) {
    }

    private static final Map<Primitive, Map<ResourceLocation, InstanceData>> SUBMISSIONS = new IdentityHashMap<>();

    private InstanceBatchCollector() {
    }

    public static void submit(Primitive primitive, ResourceLocation texture, Matrix4f modelView, Matrix3f normalMatrix, int overlay, int light) {
        long currentFrame = RenderFrameClock.currentFrame();
        SUBMISSIONS.computeIfAbsent(primitive, p -> new HashMap<>())
                .computeIfAbsent(texture, t -> new InstanceData())
                .add(currentFrame, modelView, normalMatrix, overlay, light);
    }

    public static List<Batch> drainAndClear() {
        if (SUBMISSIONS.isEmpty()) {
            return List.of();
        }
        long currentFrame = RenderFrameClock.currentFrame();
        List<Batch> drained = new ArrayList<>();
        for (Map.Entry<Primitive, Map<ResourceLocation, InstanceData>> entry : SUBMISSIONS.entrySet()) {
            for (Map.Entry<ResourceLocation, InstanceData> byTexture : entry.getValue().entrySet()) {
                InstanceData data = byTexture.getValue();
                if (data.frame() == currentFrame && data.count() > 0) {
                    drained.add(new Batch(entry.getKey(), byTexture.getKey(), data));
                    data.frame = -1;
                }
            }
        }
        return drained;
    }

    public static void clearCache() {
        SUBMISSIONS.clear();
    }
}
