package com.dimalab.storymodengine.client.model.gpu;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.renderer.ShaderInstance;
import org.jetbrains.annotations.Nullable;

/**
 * Copies {@code RenderSystem}'s current state into a shader's standard uniforms — what vanilla's own {@code
 * VertexBuffer._drawWithShader} does before every draw it makes (verified directly in {@code VertexBuffer.java}).
 *
 * <p>{@code RenderSystem.setShader} and {@code ShaderInstance.apply()} only store and upload whatever the {@code Uniform}
 * objects already hold, so any draw that bypasses {@code _drawWithShader} — the instanced flush, the GPU-skinned draw —
 * has to populate them itself. Otherwise the program keeps the matrices of whichever vanilla draw last used it: right in
 * the world by coincidence, wrong the moment the target differs (a UI portrait, a layer with its own projection).
 */
public final class ShaderUniforms {

    /** Precomputed once instead of concatenating {@code "Sampler" + i} on every draw, every frame. */
    private static final String[] SAMPLER_NAMES = {
            "Sampler0", "Sampler1", "Sampler2", "Sampler3", "Sampler4", "Sampler5",
            "Sampler6", "Sampler7", "Sampler8", "Sampler9", "Sampler10", "Sampler11"
    };

    private ShaderUniforms() {
    }

    /**
     * Populates samplers, model-view and projection matrices, colour modulator, fog and lights from {@code RenderSystem}.
     * Deliberately does not call {@code apply()} — callers route that through {@code PbrUniformBinder.bindAfterApply}. A
     * no-op for a {@code null} shader.
     */
    public static void populate(@Nullable ShaderInstance shader) {
        if (shader == null) {
            return;
        }
        for (int i = 0; i < SAMPLER_NAMES.length; i++) {
            shader.setSampler(SAMPLER_NAMES[i], RenderSystem.getShaderTexture(i));
        }
        if (shader.MODEL_VIEW_MATRIX != null) {
            shader.MODEL_VIEW_MATRIX.set(RenderSystem.getModelViewMatrix());
        }
        if (shader.PROJECTION_MATRIX != null) {
            shader.PROJECTION_MATRIX.set(RenderSystem.getProjectionMatrix());
        }
        if (shader.COLOR_MODULATOR != null) {
            shader.COLOR_MODULATOR.set(RenderSystem.getShaderColor());
        }
        if (shader.FOG_START != null) {
            shader.FOG_START.set(RenderSystem.getShaderFogStart());
        }
        if (shader.FOG_END != null) {
            shader.FOG_END.set(RenderSystem.getShaderFogEnd());
        }
        if (shader.FOG_COLOR != null) {
            shader.FOG_COLOR.set(RenderSystem.getShaderFogColor());
        }
        if (shader.FOG_SHAPE != null) {
            shader.FOG_SHAPE.set(RenderSystem.getShaderFogShape().getIndex());
        }
        RenderSystem.setupShaderLights(shader);
    }
}
