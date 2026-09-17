package com.dimalab.storymodengine.client.model.gpu;

import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.common.model.Primitive;
import com.dimalab.storymodengine.common.model.VertexData;
import com.mojang.blaze3d.vertex.BufferUploader;
import net.minecraft.client.renderer.ShaderInstance;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL33;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;

public final class InstanceBatchBuffers {

    private static final int BYTES_PER_INSTANCE = 16 * 4 + 9 * 4 + 2 * 4 + 2 * 4;

    private final int vao;
    private final int positionVbo;
    private final int colorVbo;
    private final int uv0Vbo;
    private final int normalVbo;
    private final int tangentVbo;
    private final int indexVbo;
    private final int indexCount;

    private final int instanceModelViewLoc;
    private final int instanceNormalMatrixLoc;

    private final int instanceOverlayLoc;

    private final int instanceLightLoc;

    private final int irisEntityInfoLoc;

    private int instanceVbo = -1;
    private int instanceCapacity = 0;

    private ByteBuffer instanceDataScratch;

    public InstanceBatchBuffers(Primitive primitive) {
        VertexData vertices = primitive.vertices();
        int vertexCount = vertices.vertexCount();
        indexCount = primitive.indices().length;

        ShaderInstance shader = InstancedShader.get();
        if (shader == null) {
            throw new IllegalStateException("instanced shader is not loaded yet");
        }
        int programId = shader.getId();
        int positionLoc = resolveAttribute(programId, "Position", "iris_Position");
        int colorLoc = resolveAttribute(programId, "Color", "iris_Color");
        int uv0Loc = resolveAttribute(programId, "UV0", "iris_UV0");
        int normalLoc = resolveAttribute(programId, "Normal", "iris_Normal");
        int tangentLoc = GL20.glGetAttribLocation(programId, "at_tangent");
        instanceModelViewLoc = GL20.glGetAttribLocation(programId, "InstanceModelView");
        instanceNormalMatrixLoc = GL20.glGetAttribLocation(programId, "InstanceNormalMatrix");
        instanceOverlayLoc = resolveAttribute(programId, "InstanceOverlay", "iris_UV1");
        instanceLightLoc = GL20.glGetAttribLocation(programId, "InstanceLight");
        irisEntityInfoLoc = GL20.glGetAttribLocation(programId, "iris_entityInfo");

        warnAboutUnresolvedAttributes(positionLoc, colorLoc, uv0Loc, normalLoc);

        vao = GL33.glGenVertexArrays();
        GL33.glBindVertexArray(vao);

        positionVbo = uploadFloats(vertices.positions(), 3, positionLoc);
        normalVbo = uploadFloats(vertices.normals(), 3, normalLoc);
        uv0Vbo = uploadFloats(vertices.hasUv() ? vertices.uv0() : new float[vertexCount * 2], 2, uv0Loc);
        colorVbo = uploadConstantColor(primitive.material().baseColorFactor(), vertexCount, colorLoc);
        tangentVbo = uploadFloats(vertices.hasTangents() ? vertices.tangents() : new float[vertexCount * 4], 4, tangentLoc);

        indexVbo = GL33.glGenBuffers();
        GL33.glBindBuffer(GL33.GL_ELEMENT_ARRAY_BUFFER, indexVbo);
        IntBuffer indexData = ByteBuffer.allocateDirect(indexCount * 4).order(ByteOrder.nativeOrder()).asIntBuffer();
        indexData.put(primitive.indices()).flip();
        GL33.glBufferData(GL33.GL_ELEMENT_ARRAY_BUFFER, indexData, GL33.GL_STATIC_DRAW);

        GL33.glBindVertexArray(0);
    }

    public void draw(InstanceBatchCollector.InstanceData instanceData) {
        int count = instanceData.count();
        int neededBytes = count * BYTES_PER_INSTANCE;
        if (instanceDataScratch == null || instanceDataScratch.capacity() < neededBytes) {
            instanceDataScratch = ByteBuffer.allocateDirect(neededBytes).order(ByteOrder.nativeOrder());
        }
        ByteBuffer data = instanceDataScratch;
        data.clear();
        float[] matrixData = instanceData.matrixData();
        int[] overlayLight = instanceData.overlayLight();
        for (int i = 0; i < count; i++) {
            int offset = i * 25;
            for (int j = 0; j < 25; j++) {
                data.putFloat(matrixData[offset + j]);
            }
            int overlay = overlayLight[i * 2];
            int light = overlayLight[i * 2 + 1];
            data.putInt(overlay & 0xFFFF);
            data.putInt(overlay >> 16 & 0xFFFF);
            data.putInt(light & 0xFFFF);
            data.putInt(light >> 16 & 0xFFFF);
        }
        data.flip();

        GL33.glBindVertexArray(vao);
        boolean freshBuffer = instanceVbo < 0;
        if (freshBuffer) {
            instanceVbo = GL33.glGenBuffers();
        }
        GL33.glBindBuffer(GL33.GL_ARRAY_BUFFER, instanceVbo);
        if (freshBuffer || count > instanceCapacity) {
            GL33.glBufferData(GL33.GL_ARRAY_BUFFER, data, GL33.GL_STREAM_DRAW);
            instanceCapacity = count;
        } else {
            GL33.glBufferSubData(GL33.GL_ARRAY_BUFFER, 0L, data);
        }
        if (freshBuffer) {
            bindInstanceAttributes();
        }

        if (irisEntityInfoLoc >= 0) {
            GL30.glVertexAttribI4i(irisEntityInfoLoc, 0, 0, 0, 0);
        }

        GL33.glBindBuffer(GL33.GL_ELEMENT_ARRAY_BUFFER, indexVbo);
        GL33.glDrawElementsInstanced(GL11.GL_TRIANGLES, indexCount, GL11.GL_UNSIGNED_INT, 0L, count);
        GL33.glBindVertexArray(0);
        BufferUploader.invalidate();
    }

    public void destroy() {
        GL33.glDeleteVertexArrays(vao);
        int[] buffers = instanceVbo >= 0
                ? new int[]{positionVbo, normalVbo, uv0Vbo, colorVbo, tangentVbo, indexVbo, instanceVbo}
                : new int[]{positionVbo, normalVbo, uv0Vbo, colorVbo, tangentVbo, indexVbo};
        GL33.glDeleteBuffers(buffers);
    }

    private void bindInstanceAttributes() {
        for (int col = 0; col < 4 && instanceModelViewLoc >= 0; col++) {
            int loc = instanceModelViewLoc + col;
            GL33.glVertexAttribPointer(loc, 4, GL11.GL_FLOAT, false, BYTES_PER_INSTANCE, col * 16L);
            GL33.glEnableVertexAttribArray(loc);
            GL33.glVertexAttribDivisor(loc, 1);
        }
        for (int col = 0; col < 3 && instanceNormalMatrixLoc >= 0; col++) {
            int loc = instanceNormalMatrixLoc + col;
            GL33.glVertexAttribPointer(loc, 3, GL11.GL_FLOAT, false, BYTES_PER_INSTANCE, 64L + col * 12L);
            GL33.glEnableVertexAttribArray(loc);
            GL33.glVertexAttribDivisor(loc, 1);
        }
        if (instanceOverlayLoc >= 0) {
            GL33.glVertexAttribIPointer(instanceOverlayLoc, 2, GL11.GL_INT, BYTES_PER_INSTANCE, 100L);
            GL33.glEnableVertexAttribArray(instanceOverlayLoc);
            GL33.glVertexAttribDivisor(instanceOverlayLoc, 1);
        }
        if (instanceLightLoc >= 0) {
            GL33.glVertexAttribIPointer(instanceLightLoc, 2, GL11.GL_INT, BYTES_PER_INSTANCE, 108L);
            GL33.glEnableVertexAttribArray(instanceLightLoc);
            GL33.glVertexAttribDivisor(instanceLightLoc, 1);
        }
    }

    private static int resolveAttribute(int programId, String engineName, String irisName) {
        int location = GL20.glGetAttribLocation(programId, engineName);
        return location >= 0 ? location : GL20.glGetAttribLocation(programId, irisName);
    }

    private static boolean warnedAboutUnresolvedAttributes;

    private static void warnAboutUnresolvedAttributes(int positionLoc, int colorLoc, int uv0Loc, int normalLoc) {
        if (warnedAboutUnresolvedAttributes || (positionLoc >= 0 && colorLoc >= 0 && uv0Loc >= 0 && normalLoc >= 0)) {
            return;
        }
        warnedAboutUnresolvedAttributes = true;
        EngineLog.channel("Model").warn("Instanced draw: some per-vertex attributes were not found in the bound program "
                        + "(Position={}, Color={}, UV0={}, Normal={}; -1 means not found under this engine's own name or Iris's). "
                        + "Those inputs will read a stale constant instead of real data, which shows up as wrong colour or texturing.",
                positionLoc, colorLoc, uv0Loc, normalLoc);
    }

    private static int uploadFloats(float[] data, int components, int location) {
        int vbo = GL33.glGenBuffers();
        GL33.glBindBuffer(GL33.GL_ARRAY_BUFFER, vbo);
        FloatBuffer buffer = ByteBuffer.allocateDirect(Math.max(data.length, 1) * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        buffer.put(data).flip();
        GL33.glBufferData(GL33.GL_ARRAY_BUFFER, buffer, GL33.GL_STATIC_DRAW);
        if (location >= 0) {
            GL33.glVertexAttribPointer(location, components, GL11.GL_FLOAT, false, 0, 0L);
            GL33.glEnableVertexAttribArray(location);
        }
        return vbo;
    }

    private static int uploadConstantColor(float[] factor, int vertexCount, int location) {
        float r = factor.length > 0 ? factor[0] : 1f;
        float g = factor.length > 1 ? factor[1] : 1f;
        float b = factor.length > 2 ? factor[2] : 1f;
        float a = factor.length > 3 ? factor[3] : 1f;
        FloatBuffer buffer = ByteBuffer.allocateDirect(vertexCount * 4 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        for (int i = 0; i < vertexCount; i++) {
            buffer.put(r).put(g).put(b).put(a);
        }
        buffer.flip();
        int vbo = GL33.glGenBuffers();
        GL33.glBindBuffer(GL33.GL_ARRAY_BUFFER, vbo);
        GL33.glBufferData(GL33.GL_ARRAY_BUFFER, buffer, GL33.GL_STATIC_DRAW);
        if (location >= 0) {
            GL33.glVertexAttribPointer(location, 4, GL11.GL_FLOAT, false, 0, 0L);
            GL33.glEnableVertexAttribArray(location);
        }
        return vbo;
    }
}
