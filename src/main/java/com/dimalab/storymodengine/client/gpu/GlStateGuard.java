package com.dimalab.storymodengine.client.gpu;

import com.mojang.blaze3d.vertex.BufferUploader;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;
import org.lwjgl.opengl.GL40;
import org.lwjgl.opengl.GL43;

public final class GlStateGuard implements AutoCloseable {

    private final int program;
    private final int vao;
    private final int arrayBuffer;
    private final int storageBuffer;
    private final int indirectBuffer;
    private final int activeTexture;
    private final int[] storageBases;
    private final int[] textureUnits;
    private final int[] textureBuffers;
    private final int[] texture2dUnits;
    private final int[] textures2d;

    private GlStateGuard(int storageBindings, int[] units, int[] units2d) {
        program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        vao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        arrayBuffer = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        storageBuffer = GL11.glGetInteger(GL43.GL_SHADER_STORAGE_BUFFER_BINDING);
        indirectBuffer = GL11.glGetInteger(GL40.GL_DRAW_INDIRECT_BUFFER_BINDING);
        activeTexture = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        storageBases = new int[storageBindings];
        for (int i = 0; i < storageBindings; i++) storageBases[i] = GL30.glGetIntegeri(GL43.GL_SHADER_STORAGE_BUFFER_BINDING, i);
        textureUnits = units;
        textureBuffers = new int[units.length];
        for (int i = 0; i < units.length; i++) {
            GL13.glActiveTexture(GL13.GL_TEXTURE0 + units[i]);
            textureBuffers[i] = GL11.glGetInteger(GL31.GL_TEXTURE_BINDING_BUFFER);
        }
        texture2dUnits = units2d;
        textures2d = new int[units2d.length];
        for (int i = 0; i < units2d.length; i++) {
            GL13.glActiveTexture(GL13.GL_TEXTURE0 + units2d[i]);
            textures2d[i] = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        }
        GL13.glActiveTexture(activeTexture);
    }

    public static GlStateGuard save(int storageBindings, int... textureUnits) {
        return new GlStateGuard(storageBindings, textureUnits, new int[0]);
    }

    public static GlStateGuard saveWith2d(int storageBindings, int[] bufferUnits, int[] texture2dUnits) {
        return new GlStateGuard(storageBindings, bufferUnits, texture2dUnits);
    }

    public static int boundBuffer(int target) {
        int query = switch (target) {
            case GL43.GL_SHADER_STORAGE_BUFFER -> GL43.GL_SHADER_STORAGE_BUFFER_BINDING;
            case GL15.GL_ARRAY_BUFFER -> GL15.GL_ARRAY_BUFFER_BINDING;
            case GL40.GL_DRAW_INDIRECT_BUFFER -> GL40.GL_DRAW_INDIRECT_BUFFER_BINDING;
            case GL31.GL_TEXTURE_BUFFER -> GL31.GL_TEXTURE_BINDING_BUFFER;
            default -> 0;
        };
        return query == 0 ? 0 : GL11.glGetInteger(query);
    }

    @Override
    public void close() {
        for (int i = 0; i < textureUnits.length; i++) {
            GL13.glActiveTexture(GL13.GL_TEXTURE0 + textureUnits[i]);
            GL11.glBindTexture(GL31.GL_TEXTURE_BUFFER, textureBuffers[i]);
        }
        for (int i = 0; i < texture2dUnits.length; i++) {
            GL13.glActiveTexture(GL13.GL_TEXTURE0 + texture2dUnits[i]);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, textures2d[i]);
        }
        GL13.glActiveTexture(activeTexture);
        for (int i = 0; i < storageBases.length; i++) GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, i, storageBases[i]);
        GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, storageBuffer);
        GL15.glBindBuffer(GL40.GL_DRAW_INDIRECT_BUFFER, indirectBuffer);
        GL30.glBindVertexArray(vao);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, arrayBuffer);
        GL20.glUseProgram(program);
        BufferUploader.invalidate();
    }
}
