package com.dimalab.storymodengine.client.actor;

import com.dimalab.storymodengine.common.actor.ActorKind;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.opengl.GL11;

import java.util.EnumMap;
import java.util.Map;

public final class ActorVolumeTextures {

    private static final int SIZE = 64;
    private static final Map<ActorKind, ResourceLocation> TEXTURES = new EnumMap<>(ActorKind.class);

    private ActorVolumeTextures() {
    }

    public static ResourceLocation texture(ActorKind kind) {
        ResourceLocation existing = TEXTURES.get(kind);
        if (existing != null) {
            return existing;
        }
        NativeImage image = new NativeImage(NativeImage.Format.RGBA, SIZE, SIZE, false);
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                int alpha = kind == ActorKind.TRIGGER ? stripes(x, y) : grid(x, y);
                image.setPixelRGBA(x, y, (alpha << 24) | 0x00FFFFFF);
            }
        }
        DynamicTexture texture = new DynamicTexture(image);
        texture.setFilter(true, false);
        ResourceLocation id = new ResourceLocation("storymodengine", "dynamic/actor_volume_" + kind.id());
        Minecraft.getInstance().getTextureManager().register(id, texture);
        texture.bind();
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_REPEAT);
        TEXTURES.put(kind, id);
        return id;
    }

    public static float tilesPerBlock(ActorKind kind) {
        return kind == ActorKind.TRIGGER ? 0.5f : 0.25f;
    }

    private static int stripes(int x, int y) {
        float period = SIZE / 2f;
        float phase = ((x + y) % period + period) % period;
        float band = period * 0.45f;
        float edge = Math.min(Math.abs(phase - band), Math.min(phase, period - phase));
        float inside = phase < band ? 1f : 0f;
        float soft = Math.max(0f, 1f - edge) * 0.5f;
        float strength = inside > 0f ? Math.max(1f - soft, 0.5f) : soft;
        return Math.round(26 + strength * (120 - 26));
    }

    private static int grid(int x, int y) {
        int cell = SIZE / 4;
        int dx = Math.min(x % cell, cell - x % cell);
        int dy = Math.min(y % cell, cell - y % cell);
        int distance = Math.min(dx, dy);
        int line = distance == 0 ? 150 : distance == 1 ? 70 : 0;
        int cx = x % cell - cell / 2;
        int cy = y % cell - cell / 2;
        int dot = cx * cx + cy * cy <= 2 ? 90 : 0;
        return Math.max(22, Math.max(line, dot));
    }
}
