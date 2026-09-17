package com.dimalab.storymodengine.client.model.gpu;

import com.dimalab.storymodengine.common.logging.EngineLog;
import com.mojang.blaze3d.systems.RenderSystem;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.HashMap;
import java.util.Map;

public final class BatchTangentBuffers {

    private static final int MIN_SAFE_LOCATION = 7;

    private static final Map<Integer, Integer> LOCATION_CACHE = new HashMap<>();

    private static int vbo = -1;
    private static int vboCapacityBytes;

    private static FloatBuffer uploadScratch;

    private static float[] pendingData;
    private static int pendingVertexCount;

    private static boolean bound;

    private BatchTangentBuffers() {
    }

    static void stagePending(float[] tangents, int vertexCount) {
        pendingData = tangents;
        pendingVertexCount = vertexCount;
    }

    public static void bindPendingIfMatches(int currentIndexCount) {
        if (pendingData == null) {
            return;
        }
        float[] data = pendingData;
        int vertexCount = pendingVertexCount;
        pendingData = null;
        pendingVertexCount = 0;

        if (currentIndexCount != vertexCount) {
            warnIndexMismatchOnce(currentIndexCount, vertexCount);
            return;
        }

        var shader = RenderSystem.getShader();
        if (shader == null) {
            return;
        }
        int programId = shader.getId();
        int location = LOCATION_CACHE.computeIfAbsent(programId, id -> GL20.glGetAttribLocation(id, "at_tangent"));
        if (location < 0) {
            return;
        }
        if (location < MIN_SAFE_LOCATION) {
            warnUnsafeLocationOnce(location);
            return;
        }

        uploadAndBind(data, location);
        bound = true;
    }

    public static void unbindIfBound() {
        if (!bound) {
            return;
        }
        bound = false;
        GL20.glDisableVertexAttribArray(boundLocation);
    }

    private static int boundLocation = -1;

    private static void uploadAndBind(float[] data, int location) {
        if (vbo < 0) {
            vbo = GL15.glGenBuffers();
        }
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
        int neededBytes = data.length * 4;
        if (uploadScratch == null || uploadScratch.capacity() < data.length) {
            uploadScratch = ByteBuffer.allocateDirect(neededBytes).order(ByteOrder.nativeOrder()).asFloatBuffer();
        }
        FloatBuffer buffer = uploadScratch;
        buffer.clear();
        buffer.put(data).flip();
        if (neededBytes > vboCapacityBytes) {
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, buffer, GL15.GL_STREAM_DRAW);
            vboCapacityBytes = neededBytes;
        } else {
            GL15.glBufferSubData(GL15.GL_ARRAY_BUFFER, 0L, buffer);
        }
        GL20.glVertexAttribPointer(location, 4, GL11.GL_FLOAT, false, 0, 0L);
        GL20.glEnableVertexAttribArray(location);
        boundLocation = location;
    }

    private static boolean warnedAboutIndexMismatch;

    private static void warnIndexMismatchOnce(int currentIndexCount, int stagedVertexCount) {
        if (warnedAboutIndexMismatch) {
            return;
        }
        warnedAboutIndexMismatch = true;
        EngineLog.channel("Model").warn("BATCHING tangent bridge: staged {} vertices but the draw about "
                        + "to fire has {} indices — discarding instead of binding to an unrelated draw. "
                        + "This should never happen on the render thread.",
                stagedVertexCount, currentIndexCount);
    }

    private static boolean warnedAboutUnsafeLocation;

    private static void warnUnsafeLocationOnce(int location) {
        if (warnedAboutUnsafeLocation) {
            return;
        }
        warnedAboutUnsafeLocation = true;
        EngineLog.channel("Model").warn("BATCHING tangent bridge: 'at_tangent' resolved to location {}, "
                        + "which collides with DefaultVertexFormat.NEW_ENTITY's own attributes (0-6) — "
                        + "refusing to bind it, since that would corrupt position/color/uv/normal for "
                        + "every entity sharing this VAO, not just ours.", location);
    }

    public static void clearCache() {
        if (vbo >= 0) {
            GL15.glDeleteBuffers(vbo);
            vbo = -1;
        }
        vboCapacityBytes = 0;
        uploadScratch = null;
        pendingData = null;
        pendingVertexCount = 0;
        bound = false;
        boundLocation = -1;
        LOCATION_CACHE.clear();
    }
}
