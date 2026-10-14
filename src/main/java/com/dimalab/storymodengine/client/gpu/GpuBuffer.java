package com.dimalab.storymodengine.client.gpu;

import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL43;

import java.nio.ByteBuffer;

public final class GpuBuffer {

    private int id;
    private long size;
    private final int usage;

    public GpuBuffer(long size, int usage) {
        this.usage = usage;
        this.id = GL15.glGenBuffers();
        allocate(Math.max(16L, size));
    }

    public static GpuBuffer dynamic(long size) {
        return new GpuBuffer(size, GL15.GL_DYNAMIC_DRAW);
    }

    public static GpuBuffer staticCopy(long size) {
        return new GpuBuffer(size, GL15.GL_DYNAMIC_COPY);
    }

    private void allocate(long bytes) {
        int previous = GlStateGuard.boundBuffer(GL43.GL_SHADER_STORAGE_BUFFER);
        GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, id);
        GL15.glBufferData(GL43.GL_SHADER_STORAGE_BUFFER, bytes, usage);
        GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, previous);
        size = bytes;
    }

    public int id() {
        return id;
    }

    public long size() {
        return size;
    }

    public boolean ensureCapacity(long bytes) {
        if (bytes <= size) return false;
        long next = Math.max(bytes, size + size / 2);
        allocate(next);
        return true;
    }

    public void upload(long offset, ByteBuffer data) {
        int previous = GlStateGuard.boundBuffer(GL43.GL_SHADER_STORAGE_BUFFER);
        GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, id);
        GL15.glBufferSubData(GL43.GL_SHADER_STORAGE_BUFFER, offset, data);
        GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, previous);
    }

    public void upload(long offset, int[] data) {
        int previous = GlStateGuard.boundBuffer(GL43.GL_SHADER_STORAGE_BUFFER);
        GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, id);
        GL15.glBufferSubData(GL43.GL_SHADER_STORAGE_BUFFER, offset, data);
        GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, previous);
    }

    public void read(long offset, ByteBuffer target) {
        int previous = GlStateGuard.boundBuffer(GL43.GL_SHADER_STORAGE_BUFFER);
        GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, id);
        GL15.glGetBufferSubData(GL43.GL_SHADER_STORAGE_BUFFER, offset, target);
        GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, previous);
    }

    public void bindStorage(int index) {
        GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, index, id);
    }

    public void delete() {
        if (id != 0) GL15.glDeleteBuffers(id);
        id = 0;
        size = 0;
    }
}
