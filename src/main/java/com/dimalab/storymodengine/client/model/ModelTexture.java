package com.dimalab.storymodengine.client.model;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.server.packs.resources.ResourceManager;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL30;

import java.nio.ByteBuffer;

public final class ModelTexture extends AbstractTexture {

    public ModelTexture(NativeImage pixels, boolean compress) {
        RenderSystem.assertOnRenderThreadOrInit();
        this.bind();
        int internalFormat = compress ? GL13.GL_COMPRESSED_RGBA : GL11.GL_RGBA8;
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, internalFormat,
                pixels.getWidth(), pixels.getHeight(), 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
        pixels.upload(0, 0, 0, true);
        GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
        setFilter(true, true);
    }

    @Override
    public void load(ResourceManager resourceManager) {
    }

    @Override
    public void close() {
        releaseId();
    }
}
