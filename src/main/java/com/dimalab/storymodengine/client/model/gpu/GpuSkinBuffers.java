package com.dimalab.storymodengine.client.model.gpu;

import com.dimalab.storymodengine.common.model.Primitive;
import com.dimalab.storymodengine.common.model.Skin;
import com.dimalab.storymodengine.common.model.VertexData;
import com.mojang.blaze3d.vertex.BufferUploader;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;
import org.lwjgl.opengl.GL33;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

public final class GpuSkinBuffers {

    private static final int POSITION_LOC = 2;
    private static final int NORMAL_LOC = 3;
    private static final int JOINT_LOC = 0;
    private static final int WEIGHT_LOC = 1;
    private static final int TANGENT_LOC = 4;

    private final int vertexCount;
    private final int indexCount;
    private final int morphCount;

    private final int skinVao;
    private final int jointsVbo;
    private final int weightsVbo;
    private final int srcPositionVbo;
    private final int srcNormalVbo;
    private final int srcTangentVbo;

    private final int morphPosBuffer;
    private final int morphPosTexture;
    private final int morphNorBuffer;
    private final int morphNorTexture;

    private final int jointMatrixBuffer;
    private final int jointMatrixTexture;

    private final int outPositionVbo;
    private final int outNormalVbo;
    private final int outTangentVbo;

    private final int drawVao;
    private final int uv0Vbo;
    private final int colorVbo;
    private final int overlayVbo;
    private final int lightVbo;
    private final int indexVbo;

    private final int drawPositionLoc;
    private final int drawNormalLoc;
    private final int drawColorLoc;
    private final int drawUv0Loc;
    private final int drawUv1Loc;
    private final int drawUv2Loc;
    private final int drawTangentLoc;

    private final int builtForProgramId;

    private int lastOverlay = Integer.MIN_VALUE;
    private int lastLight = Integer.MIN_VALUE;

    private final FloatBuffer poseScratch = ByteBuffer.allocateDirect(64).order(ByteOrder.nativeOrder()).asFloatBuffer();
    private final FloatBuffer poseNormalScratch = ByteBuffer.allocateDirect(36).order(ByteOrder.nativeOrder()).asFloatBuffer();
    private final FloatBuffer jointMatrixScratch;
    private final float[] jointMatrixColumn = new float[16];
    private final java.nio.ShortBuffer overlayLightScratch;
    private final float[] morphWeightsScratch = new float[64];

    public GpuSkinBuffers(Primitive primitive, Skin skin) {
        VertexData vertices = primitive.vertices();
        vertexCount = vertices.vertexCount();
        indexCount = primitive.indices().length;
        morphCount = primitive.morphTargets().size();
        jointMatrixScratch = ByteBuffer.allocateDirect(skin.jointCount() * 64).order(ByteOrder.nativeOrder()).asFloatBuffer();
        overlayLightScratch = ByteBuffer.allocateDirect(vertexCount * 2 * 2).order(ByteOrder.nativeOrder()).asShortBuffer();

        skinVao = GL33.glGenVertexArrays();
        GL33.glBindVertexArray(skinVao);

        srcPositionVbo = uploadFloats(vertices.positions(), 3, POSITION_LOC);
        srcNormalVbo = uploadFloats(vertices.normals(), 3, NORMAL_LOC);
        jointsVbo = uploadJoints(vertices.joints());
        weightsVbo = uploadFloats(vertices.weights(), 4, WEIGHT_LOC);
        srcTangentVbo = uploadFloats(vertices.hasTangents() ? vertices.tangents() : new float[vertexCount * 4], 4, TANGENT_LOC);

        if (morphCount > 0) {
            int[] textures = createMorphTextures(primitive.morphTargets(), vertexCount);
            morphPosBuffer = textures[0];
            morphPosTexture = textures[1];
            morphNorBuffer = textures[2];
            morphNorTexture = textures[3];
        } else {
            morphPosBuffer = -1;
            morphPosTexture = -1;
            morphNorBuffer = -1;
            morphNorTexture = -1;
        }

        jointMatrixBuffer = GL33.glGenBuffers();
        GL33.glBindBuffer(GL31.GL_TEXTURE_BUFFER, jointMatrixBuffer);
        GL33.glBufferData(GL31.GL_TEXTURE_BUFFER, (long) skin.jointCount() * 64L, GL33.GL_DYNAMIC_DRAW);
        jointMatrixTexture = createTextureBuffer(jointMatrixBuffer);

        GL33.glBindVertexArray(0);

        outPositionVbo = allocateOutput(vertexCount * 3L * 4L);
        outNormalVbo = allocateOutput(vertexCount * 3L * 4L);
        outTangentVbo = allocateOutput(vertexCount * 4L * 4L);

        ShaderInstance entityShader = GameRenderer.getRendertypeEntityCutoutNoCullShader();
        if (entityShader == null) {
            throw new IllegalStateException("vanilla's entity-cutout shader is not loaded yet");
        }
        int shaderProgram = entityShader.getId();
        builtForProgramId = shaderProgram;
        drawPositionLoc = GL20.glGetAttribLocation(shaderProgram, "Position");
        drawNormalLoc = GL20.glGetAttribLocation(shaderProgram, "Normal");
        drawColorLoc = GL20.glGetAttribLocation(shaderProgram, "Color");
        drawUv0Loc = GL20.glGetAttribLocation(shaderProgram, "UV0");
        drawUv1Loc = GL20.glGetAttribLocation(shaderProgram, "UV1");
        drawUv2Loc = GL20.glGetAttribLocation(shaderProgram, "UV2");
        drawTangentLoc = GL20.glGetAttribLocation(shaderProgram, "at_tangent");
        drawVao = GL33.glGenVertexArrays();
        GL33.glBindVertexArray(drawVao);

        bindFloatAttribute(outPositionVbo, drawPositionLoc, 3, 0L);
        bindFloatAttribute(outNormalVbo, drawNormalLoc, 3, 0L);
        bindFloatAttribute(outTangentVbo, drawTangentLoc, 4, 0L);
        uv0Vbo = createStaticFloatBuffer(vertices.hasUv() ? vertices.uv0() : new float[vertexCount * 2]);
        bindFloatAttribute(uv0Vbo, drawUv0Loc, 2, 0L);
        colorVbo = createConstantColorBuffer(primitive.material().baseColorFactor(), vertexCount);
        bindFloatAttribute(colorVbo, drawColorLoc, 4, 0L);
        overlayVbo = createShortPairBuffer(vertexCount);
        bindShortAttribute(overlayVbo, drawUv1Loc);
        lightVbo = createShortPairBuffer(vertexCount);
        bindShortAttribute(lightVbo, drawUv2Loc);

        indexVbo = GL33.glGenBuffers();
        GL33.glBindBuffer(GL33.GL_ELEMENT_ARRAY_BUFFER, indexVbo);
        java.nio.IntBuffer indexData = java.nio.ByteBuffer.allocateDirect(indexCount * 4)
                .order(ByteOrder.nativeOrder()).asIntBuffer();
        indexData.put(primitive.indices()).flip();
        GL33.glBufferData(GL33.GL_ELEMENT_ARRAY_BUFFER, indexData, GL33.GL_STATIC_DRAW);

        GL33.glBindVertexArray(0);
    }

    public void updateAndSkin(Matrix4f[] skinMatrices, float[] morphWeights, Matrix4f pose, Matrix3f poseNormal) {
        updateJointMatrices(skinMatrices);
        if (GpuSkinBackend.useCompute()) {
            try {
                skinCompute(morphWeights, pose, poseNormal);
                return;
            } catch (RuntimeException e) {
                GpuSkinBackend.failed(e);
            }
        }
        skinTransformFeedback(morphWeights, pose, poseNormal);
    }

    public void skinCompute(float[] morphWeights, Matrix4f pose, Matrix3f poseNormal) {
        com.dimalab.storymodengine.client.gpu.ComputeProgram program = GpuSkinBackend.program();
        boolean verifying = GpuSkinBackend.verifying();
        if (verifying) GpuSkinBackend.clearErrors();
        try (com.dimalab.storymodengine.client.gpu.GlStateGuard ignored = com.dimalab.storymodengine.client.gpu.GlStateGuard.save(8, 0, 1, 2)) {
            program.use();
            poseScratch.clear();
            pose.get(poseScratch);
            GL20.glUniformMatrix4fv(program.uniform("poseMatrix"), false, poseScratch);
            poseNormalScratch.clear();
            poseNormal.get(poseNormalScratch);
            GL20.glUniformMatrix3fv(program.uniform("poseNormalMatrix"), false, poseNormalScratch);

            GL13.glActiveTexture(GL13.GL_TEXTURE0);
            GL11.glBindTexture(GL31.GL_TEXTURE_BUFFER, jointMatrixTexture);
            GL20.glUniform1i(program.uniform("jointMatrices"), 0);
            int activeMorphCount = 0;
            if (morphCount > 0) {
                GL13.glActiveTexture(GL13.GL_TEXTURE1);
                GL11.glBindTexture(GL31.GL_TEXTURE_BUFFER, morphPosTexture);
                GL20.glUniform1i(program.uniform("morphDeltasPosition"), 1);
                GL13.glActiveTexture(GL13.GL_TEXTURE2);
                GL11.glBindTexture(GL31.GL_TEXTURE_BUFFER, morphNorTexture);
                GL20.glUniform1i(program.uniform("morphDeltasNormal"), 2);
                activeMorphCount = morphCount;
                if (morphWeights != null && morphWeights.length > 0) {
                    GL20.glUniform1fv(program.uniform("morphWeights"), padWeights(morphWeights));
                }
            }
            GL20.glUniform1i(program.uniform("activeMorphCount"), activeMorphCount);
            GL20.glUniform1i(program.uniform("vertexCount"), vertexCount);

            GL30.glBindBufferBase(org.lwjgl.opengl.GL43.GL_SHADER_STORAGE_BUFFER, 0, jointsVbo);
            GL30.glBindBufferBase(org.lwjgl.opengl.GL43.GL_SHADER_STORAGE_BUFFER, 1, weightsVbo);
            GL30.glBindBufferBase(org.lwjgl.opengl.GL43.GL_SHADER_STORAGE_BUFFER, 2, srcPositionVbo);
            GL30.glBindBufferBase(org.lwjgl.opengl.GL43.GL_SHADER_STORAGE_BUFFER, 3, srcNormalVbo);
            GL30.glBindBufferBase(org.lwjgl.opengl.GL43.GL_SHADER_STORAGE_BUFFER, 4, srcTangentVbo);
            GL30.glBindBufferBase(org.lwjgl.opengl.GL43.GL_SHADER_STORAGE_BUFFER, 5, outPositionVbo);
            GL30.glBindBufferBase(org.lwjgl.opengl.GL43.GL_SHADER_STORAGE_BUFFER, 6, outNormalVbo);
            GL30.glBindBufferBase(org.lwjgl.opengl.GL43.GL_SHADER_STORAGE_BUFFER, 7, outTangentVbo);

            com.dimalab.storymodengine.client.gpu.GpuDispatch.dispatch(program, vertexCount);
            com.dimalab.storymodengine.client.gpu.GpuDispatch.vertexBarrier();
        }
        if (verifying) GpuSkinBackend.verify();
    }

    public void skinTransformFeedback(float[] morphWeights, Matrix4f pose, Matrix3f poseNormal) {
        GpuSkinProgram program = GpuSkinProgram.get();
        GL20.glUseProgram(program.programId());

        poseScratch.clear();
        pose.get(poseScratch);
        GL20.glUniformMatrix4fv(program.poseMatrixUniform(), false, poseScratch);

        poseNormalScratch.clear();
        poseNormal.get(poseNormalScratch);
        GL20.glUniformMatrix3fv(program.poseNormalMatrixUniform(), false, poseNormalScratch);

        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        GL11.glBindTexture(GL31.GL_TEXTURE_BUFFER, jointMatrixTexture);
        GL20.glUniform1i(program.jointMatricesUniform(), 0);

        int activeMorphCount = 0;
        if (morphCount > 0) {
            GL13.glActiveTexture(GL13.GL_TEXTURE1);
            GL11.glBindTexture(GL31.GL_TEXTURE_BUFFER, morphPosTexture);
            GL20.glUniform1i(program.morphDeltasPositionUniform(), 1);

            GL13.glActiveTexture(GL13.GL_TEXTURE2);
            GL11.glBindTexture(GL31.GL_TEXTURE_BUFFER, morphNorTexture);
            GL20.glUniform1i(program.morphDeltasNormalUniform(), 2);

            activeMorphCount = morphCount;
            if (morphWeights != null && morphWeights.length > 0) {
                GL20.glUniform1fv(program.morphWeightsUniform(), padWeights(morphWeights));
            }
        }
        GL20.glUniform1i(program.activeMorphCountUniform(), activeMorphCount);
        GL20.glUniform1i(program.vertexCountUniform(), vertexCount);

        GL33.glBindVertexArray(skinVao);
        GL30.glBindBufferBase(GL30.GL_TRANSFORM_FEEDBACK_BUFFER, 0, outPositionVbo);
        GL30.glBindBufferBase(GL30.GL_TRANSFORM_FEEDBACK_BUFFER, 1, outNormalVbo);
        GL30.glBindBufferBase(GL30.GL_TRANSFORM_FEEDBACK_BUFFER, 2, outTangentVbo);

        GL11.glEnable(GL30.GL_RASTERIZER_DISCARD);
        GL30.glBeginTransformFeedback(GL11.GL_POINTS);
        GL11.glDrawArrays(GL11.GL_POINTS, 0, vertexCount);
        GL30.glEndTransformFeedback();
        GL11.glDisable(GL30.GL_RASTERIZER_DISCARD);

        GL30.glBindBufferBase(GL30.GL_TRANSFORM_FEEDBACK_BUFFER, 0, 0);
        GL30.glBindBufferBase(GL30.GL_TRANSFORM_FEEDBACK_BUFFER, 1, 0);
        GL30.glBindBufferBase(GL30.GL_TRANSFORM_FEEDBACK_BUFFER, 2, 0);
        GL33.glBindVertexArray(0);
        GL20.glUseProgram(0);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
    }

    public void draw(RenderType renderType, int packedOverlay, int packedLight) {
        if (packedOverlay != lastOverlay) {
            writeShortPair(overlayVbo, packedOverlay);
            lastOverlay = packedOverlay;
        }
        if (packedLight != lastLight) {
            writeShortPair(lightVbo, packedLight);
            lastLight = packedLight;
        }

        GL33.glBindVertexArray(drawVao);
        GL33.glBindBuffer(GL33.GL_ELEMENT_ARRAY_BUFFER, indexVbo);
        GL11.glDrawElements(GL11.GL_TRIANGLES, indexCount, GL11.GL_UNSIGNED_INT, 0L);
        GL33.glBindVertexArray(0);
        BufferUploader.invalidate();
    }

    public int outPositionBufferId() {
        return outPositionVbo;
    }

    public int outNormalBufferId() {
        return outNormalVbo;
    }

    public int outTangentBufferId() {
        return outTangentVbo;
    }

    public int vertexCount() {
        return vertexCount;
    }

    public int builtForProgramId() {
        return builtForProgramId;
    }

    public void destroy() {
        GL33.glDeleteVertexArrays(skinVao);
        GL33.glDeleteVertexArrays(drawVao);
        GL33.glDeleteBuffers(new int[]{jointsVbo, weightsVbo, srcPositionVbo, srcNormalVbo, srcTangentVbo,
                jointMatrixBuffer, outPositionVbo, outNormalVbo, outTangentVbo, uv0Vbo, colorVbo, overlayVbo, lightVbo, indexVbo});
        GL11.glDeleteTextures(jointMatrixTexture);
        if (morphCount > 0) {
            GL33.glDeleteBuffers(new int[]{morphPosBuffer, morphNorBuffer});
            GL11.glDeleteTextures(new int[]{morphPosTexture, morphNorTexture});
        }
    }

    private static int uploadFloats(float[] data, int components, int location) {
        int vbo = GL33.glGenBuffers();
        GL33.glBindBuffer(GL33.GL_ARRAY_BUFFER, vbo);
        FloatBuffer buffer = ByteBuffer.allocateDirect(data.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        buffer.put(data).flip();
        GL33.glBufferData(GL33.GL_ARRAY_BUFFER, buffer, GL33.GL_STATIC_DRAW);
        GL33.glVertexAttribPointer(location, components, GL11.GL_FLOAT, false, 0, 0L);
        GL33.glEnableVertexAttribArray(location);
        return vbo;
    }

    private static int uploadJoints(int[] joints) {
        int vbo = GL33.glGenBuffers();
        GL33.glBindBuffer(GL33.GL_ARRAY_BUFFER, vbo);
        java.nio.IntBuffer buffer = ByteBuffer.allocateDirect(joints.length * 4).order(ByteOrder.nativeOrder()).asIntBuffer();
        buffer.put(joints).flip();
        GL33.glBufferData(GL33.GL_ARRAY_BUFFER, buffer, GL33.GL_STATIC_DRAW);
        GL30.glVertexAttribIPointer(JOINT_LOC, 4, GL11.GL_INT, 0, 0L);
        GL33.glEnableVertexAttribArray(JOINT_LOC);
        return vbo;
    }

    private static int[] createMorphTextures(java.util.List<Primitive.MorphTarget> targets, int vertexCount) {
        int count = targets.size();
        FloatBuffer posBuffer = ByteBuffer.allocateDirect(vertexCount * count * 4 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        FloatBuffer norBuffer = ByteBuffer.allocateDirect(vertexCount * count * 4 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        for (Primitive.MorphTarget target : targets) {
            float[] pos = target.positionDeltas();
            float[] nor = target.normalDeltas();
            for (int i = 0; i < vertexCount; i++) {
                posBuffer.put(pos.length > 0 ? pos[i * 3] : 0f).put(pos.length > 0 ? pos[i * 3 + 1] : 0f).put(pos.length > 0 ? pos[i * 3 + 2] : 0f).put(0f);
                norBuffer.put(nor.length > 0 ? nor[i * 3] : 0f).put(nor.length > 0 ? nor[i * 3 + 1] : 0f).put(nor.length > 0 ? nor[i * 3 + 2] : 0f).put(0f);
            }
        }
        posBuffer.flip();
        norBuffer.flip();

        int posVbo = GL33.glGenBuffers();
        GL33.glBindBuffer(GL31.GL_TEXTURE_BUFFER, posVbo);
        GL33.glBufferData(GL31.GL_TEXTURE_BUFFER, posBuffer, GL33.GL_STATIC_DRAW);
        int posTex = createTextureBuffer(posVbo);

        int norVbo = GL33.glGenBuffers();
        GL33.glBindBuffer(GL31.GL_TEXTURE_BUFFER, norVbo);
        GL33.glBufferData(GL31.GL_TEXTURE_BUFFER, norBuffer, GL33.GL_STATIC_DRAW);
        int norTex = createTextureBuffer(norVbo);

        return new int[]{posVbo, posTex, norVbo, norTex};
    }

    private static int createTextureBuffer(int bufferId) {
        int textureId = GL11.glGenTextures();
        GL11.glBindTexture(GL31.GL_TEXTURE_BUFFER, textureId);
        GL31.glTexBuffer(GL31.GL_TEXTURE_BUFFER, GL30.GL_RGBA32F, bufferId);
        return textureId;
    }

    private static int allocateOutput(long bytes) {
        int vbo = GL33.glGenBuffers();
        GL33.glBindBuffer(GL33.GL_ARRAY_BUFFER, vbo);
        GL33.glBufferData(GL33.GL_ARRAY_BUFFER, bytes, GL33.GL_DYNAMIC_COPY);
        return vbo;
    }

    private static void bindFloatAttribute(int vbo, int location, int components, long offset) {
        if (location < 0) {
            return;
        }
        GL33.glBindBuffer(GL33.GL_ARRAY_BUFFER, vbo);
        GL33.glVertexAttribPointer(location, components, GL11.GL_FLOAT, false, 0, offset);
        GL33.glEnableVertexAttribArray(location);
    }

    private static void bindShortAttribute(int vbo, int location) {
        if (location < 0) {
            return;
        }
        GL33.glBindBuffer(GL33.GL_ARRAY_BUFFER, vbo);
        GL30.glVertexAttribIPointer(location, 2, GL11.GL_SHORT, 0, 0L);
        GL33.glEnableVertexAttribArray(location);
    }

    private static int createStaticFloatBuffer(float[] data) {
        int vbo = GL33.glGenBuffers();
        GL33.glBindBuffer(GL33.GL_ARRAY_BUFFER, vbo);
        FloatBuffer buffer = ByteBuffer.allocateDirect(Math.max(data.length, 1) * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        buffer.put(data).flip();
        GL33.glBufferData(GL33.GL_ARRAY_BUFFER, buffer, GL33.GL_STATIC_DRAW);
        return vbo;
    }

    private static int createConstantColorBuffer(float[] factor, int vertexCount) {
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
        return vbo;
    }

    private static int createShortPairBuffer(int vertexCount) {
        int vbo = GL33.glGenBuffers();
        GL33.glBindBuffer(GL33.GL_ARRAY_BUFFER, vbo);
        GL33.glBufferData(GL33.GL_ARRAY_BUFFER, (long) vertexCount * 4L, GL33.GL_DYNAMIC_DRAW);
        return vbo;
    }

    private void writeShortPair(int vbo, int packed) {
        short u = (short) (packed & 0xFFFF);
        short v = (short) (packed >> 16 & 0xFFFF);
        overlayLightScratch.clear();
        for (int i = 0; i < vertexCount; i++) {
            overlayLightScratch.put(u).put(v);
        }
        overlayLightScratch.flip();
        GL33.glBindBuffer(GL33.GL_ARRAY_BUFFER, vbo);
        GL33.glBufferSubData(GL33.GL_ARRAY_BUFFER, 0L, overlayLightScratch);
    }

    public void updateJointMatrices(Matrix4f[] matrices) {
        jointMatrixScratch.clear();
        for (Matrix4f matrix : matrices) {
            matrix.get(jointMatrixColumn);
            jointMatrixScratch.put(jointMatrixColumn);
        }
        jointMatrixScratch.flip();
        GL33.glBindBuffer(GL31.GL_TEXTURE_BUFFER, jointMatrixBuffer);
        GL33.glBufferSubData(GL31.GL_TEXTURE_BUFFER, 0L, jointMatrixScratch);
    }

    private float[] padWeights(float[] weights) {
        int count = Math.min(weights.length, 64);
        System.arraycopy(weights, 0, morphWeightsScratch, 0, count);
        java.util.Arrays.fill(morphWeightsScratch, count, 64, 0f);
        return morphWeightsScratch;
    }
}
