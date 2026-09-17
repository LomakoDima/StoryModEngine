package com.dimalab.storymodengine.client.model.pbr;

import com.dimalab.storymodengine.client.model.ModelTextureLoader;
import com.dimalab.storymodengine.common.model.MaterialData;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class PbrUniformBinder {

    private static final Map<Integer, Map<String, Integer>> LOCATION_CACHE = new ConcurrentHashMap<>();

    private PbrUniformBinder() {
    }

    private static int uniformLocation(int programId, String uniformName) {
        return LOCATION_CACHE.computeIfAbsent(programId, id -> new ConcurrentHashMap<>())
                .computeIfAbsent(uniformName, name -> GL20.glGetUniformLocation(programId, name));
    }

    public static void clearCache() {
        LOCATION_CACHE.clear();
    }

    public static void bindAfterApply(ShaderInstance shader, MaterialData material) {
        if (shader == null) {
            return;
        }
        shader.apply();
        bind(shader.getId(), material);
    }

    public static void bind(int programId, MaterialData material) {
        if (programId == 0) {
            return;
        }
        bindIfDeclared(programId, "normals", ModelTextureLoader.normalTextureFor(material), 3);
        bindIfDeclared(programId, "specular", ModelTextureLoader.specularTextureFor(material), 4);
        bindFloatIfDeclared(programId, "AlphaCutoff", alphaCutoffFor(material));
    }

    private static void bindIfDeclared(int programId, String uniformName, ResourceLocation textureKey, int fallbackUnit) {
        int location = uniformLocation(programId, uniformName);
        if (location < 0) {
            return;
        }
        int unit = GL20.glGetUniformi(programId, location);
        if (unit == 0) {
            unit = fallbackUnit;
            GL20.glUniform1i(location, unit);
        }
        int glTextureId = Minecraft.getInstance().getTextureManager().getTexture(textureKey).getId();
        RenderSystem.activeTexture(GL13.GL_TEXTURE0 + unit);
        RenderSystem.bindTexture(glTextureId);
        RenderSystem.activeTexture(GL13.GL_TEXTURE0);
    }

    private static void bindFloatIfDeclared(int programId, String uniformName, float value) {
        int location = uniformLocation(programId, uniformName);
        if (location < 0) {
            return;
        }
        GL20.glUniform1f(location, value);
    }

    private static float alphaCutoffFor(MaterialData material) {
        return switch (material.alphaMode()) {
            case MASK -> material.alphaCutoff();
            case BLEND -> 0.0f;
            case OPAQUE -> 0.1f;
        };
    }
}
