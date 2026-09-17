package com.dimalab.storymodengine.client.model.gpu;

import com.dimalab.storymodengine.common.logging.EngineLog;
import net.minecraft.client.renderer.RenderType;

import java.util.IdentityHashMap;
import java.util.Map;

public final class BatchTangentCollector {

    private static final int MAX_VERTICES_PER_BUCKET = 65_536;

    private static final Map<RenderType, FloatList> PENDING = new IdentityHashMap<>();

    private BatchTangentCollector() {
    }

    public static void submit(RenderType type, float x, float y, float z, float w) {
        if (type == null) {
            return;
        }
        FloatList list = PENDING.computeIfAbsent(type, t -> new FloatList());
        if (list.vertexCount() >= MAX_VERTICES_PER_BUCKET) {
            warnOverflowOnce();
            list.clear();
        }
        list.add(x, y, z, w);
    }

    private static boolean warnedAboutOverflow;

    private static void warnOverflowOnce() {
        if (warnedAboutOverflow) {
            return;
        }
        warnedAboutOverflow = true;
        EngineLog.channel("Model").warn("BATCHING tangent accumulator for one texture exceeded {} "
                        + "vertices without ever flushing — dropping it instead of growing further. This "
                        + "previously caused an OutOfMemoryError (see BatchTangentCollector's own doc); "
                        + "if this fires during normal play rather than at world disconnect, something is "
                        + "preventing this RenderType's buffer from ever flushing.",
                MAX_VERTICES_PER_BUCKET);
    }

    public static void clearCache() {
        PENDING.clear();
    }

    public static void stage(RenderType type, int expectedVertexCount) {
        FloatList pending = PENDING.get(type);
        if (pending == null || pending.vertexCount() == 0) {
            return;
        }
        if (pending.vertexCount() != expectedVertexCount) {
            warnMismatchOnce(pending.vertexCount(), expectedVertexCount);
            pending.clear();
            return;
        }
        BatchTangentBuffers.stagePending(pending.toArray(), expectedVertexCount);
        pending.clear();
    }

    private static boolean warnedAboutMismatch;

    private static void warnMismatchOnce(int accumulated, int expected) {
        if (warnedAboutMismatch) {
            return;
        }
        warnedAboutMismatch = true;
        EngineLog.channel("Model").warn("BATCHING tangent accumulator held {} vertices but {} were "
                        + "flushed for the same RenderType — dropping this draw's tangent data instead "
                        + "of guessing. This should never happen on the render thread; if it recurs, "
                        + "something is emitting vertices for this RenderType outside ModelRenderer.",
                accumulated, expected);
    }

    private static final class FloatList {
        private float[] data = new float[64];
        private int size;

        void add(float x, float y, float z, float w) {
            if (size + 4 > data.length) {
                float[] grown = new float[Math.max(data.length * 2, size + 4)];
                System.arraycopy(data, 0, grown, 0, size);
                data = grown;
            }
            data[size++] = x;
            data[size++] = y;
            data[size++] = z;
            data[size++] = w;
        }

        int vertexCount() {
            return size / 4;
        }

        void clear() {
            size = 0;
        }

        float[] toArray() {
            float[] result = new float[size];
            System.arraycopy(data, 0, result, 0, size);
            return result;
        }
    }
}
