package com.dimalab.storymodengine.client.model;

import com.dimalab.storymodengine.client.model.gpu.InstancedShader;
import com.dimalab.storymodengine.client.model.pbr.PbrUniformBinder;
import com.dimalab.storymodengine.common.model.AlphaMode;
import com.dimalab.storymodengine.common.model.MaterialData;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class ModelRenderTypes extends RenderType {

    private static final Map<ResourceLocation, RenderType> CACHE = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, RenderType> INSTANCED_CACHE = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, RenderType> TRANSLUCENT_CACHE = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, RenderType> INSTANCED_TRANSLUCENT_CACHE = new ConcurrentHashMap<>();

    private ModelRenderTypes() {
        super("", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.TRIANGLES, 0, false, false, () -> {
        }, () -> {
        });
    }

    public static RenderType entityTriangles(ResourceLocation texture, MaterialData material) {
        if (material.alphaMode() == AlphaMode.BLEND) {
            return TRANSLUCENT_CACHE.computeIfAbsent(texture, t -> createTranslucent(t, material));
        }
        return CACHE.computeIfAbsent(texture, t -> create(t, material));
    }

    private static RenderType create(ResourceLocation texture, MaterialData material) {
        RenderType.CompositeState state = RenderType.CompositeState.builder()
                .setShaderState(RENDERTYPE_ENTITY_CUTOUT_NO_CULL_SHADER)
                .setTextureState(new TextureStateShard(texture, false, false))
                .setTexturingState(pbrTexturingShard(material))
                .setTransparencyState(NO_TRANSPARENCY)
                .setCullState(NO_CULL)
                .setLightmapState(LIGHTMAP)
                .setOverlayState(OVERLAY)
                .createCompositeState(true);
        return RenderType.create("storymodengine_model_triangles",
                DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.TRIANGLES, 256, true, false, state);
    }

    private static RenderType createTranslucent(ResourceLocation texture, MaterialData material) {
        RenderType.CompositeState state = RenderType.CompositeState.builder()
                .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_SHADER)
                .setTextureState(new TextureStateShard(texture, false, false))
                .setTexturingState(pbrTexturingShard(material))
                .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                .setCullState(NO_CULL)
                .setLightmapState(LIGHTMAP)
                .setOverlayState(OVERLAY)
                .createCompositeState(true);
        return RenderType.create("storymodengine_model_triangles_translucent",
                DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.TRIANGLES, 256, true, false, state);
    }

    private static TexturingStateShard pbrTexturingShard(MaterialData material) {
        return new TexturingStateShard("model_pbr",
                () -> PbrUniformBinder.bindAfterApply(RenderSystem.getShader(), material), () -> {
        });
    }

    public static RenderType instancedEntityTriangles(ResourceLocation texture, MaterialData material) {
        if (material.alphaMode() == AlphaMode.BLEND) {
            return INSTANCED_TRANSLUCENT_CACHE.computeIfAbsent(texture, ModelRenderTypes::createInstancedTranslucent);
        }
        return INSTANCED_CACHE.computeIfAbsent(texture, ModelRenderTypes::createInstanced);
    }

    private static RenderType createInstanced(ResourceLocation texture) {
        RenderType.CompositeState state = RenderType.CompositeState.builder()
                .setShaderState(new ShaderStateShard(InstancedShader::get))
                .setTextureState(new TextureStateShard(texture, false, false))
                .setTransparencyState(NO_TRANSPARENCY)
                .setCullState(NO_CULL)
                .setLightmapState(LIGHTMAP)
                .setOverlayState(OVERLAY)
                .createCompositeState(true);
        return RenderType.create("storymodengine_model_triangles_instanced",
                DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.TRIANGLES, 256, true, false, state);
    }

    private static RenderType createInstancedTranslucent(ResourceLocation texture) {
        RenderType.CompositeState state = RenderType.CompositeState.builder()
                .setShaderState(new ShaderStateShard(InstancedShader::get))
                .setTextureState(new TextureStateShard(texture, false, false))
                .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                .setCullState(NO_CULL)
                .setLightmapState(LIGHTMAP)
                .setOverlayState(OVERLAY)
                .createCompositeState(true);
        return RenderType.create("storymodengine_model_triangles_instanced_translucent",
                DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.TRIANGLES, 256, true, false, state);
    }

    public static void clearCache() {
        CACHE.clear();
        INSTANCED_CACHE.clear();
        TRANSLUCENT_CACHE.clear();
        INSTANCED_TRANSLUCENT_CACHE.clear();
    }
}
