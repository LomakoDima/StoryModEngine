package com.dimalab.storymodengine.client.model;

import com.dimalab.storymodengine.client.model.pbr.LabPbrConverter;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.common.model.AlphaMode;
import com.dimalab.storymodengine.common.model.MaterialData;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.LinkedHashSet;
import java.util.Set;

public final class ModelTextureLoader {

    private static final Set<ResourceLocation> REGISTERED = new LinkedHashSet<>();
    private static ResourceLocation whiteTexture;
    private static ResourceLocation flatNormalTexture;
    private static ResourceLocation defaultSpecularTexture;

    private ModelTextureLoader() {
    }

    public static ResourceLocation textureFor(MaterialData material) {
        if (!material.hasTexture()) {
            return whiteTexture();
        }
        ResourceLocation key = material.textureKey();
        if (REGISTERED.contains(key)) {
            return key;
        }
        return upload(key, material);
    }

    public static ResourceLocation normalTextureFor(MaterialData material) {
        if (material.normal() == null) {
            return flatNormalTexture();
        }
        ResourceLocation key = material.normalKey();
        if (REGISTERED.contains(key)) {
            return key;
        }
        return uploadNormal(key, material);
    }

    public static ResourceLocation specularTextureFor(MaterialData material) {
        boolean hasAnySource = material.metallicRoughness() != null || material.emissive() != null
                || material.metallicFactor() != 1f || material.roughnessFactor() != 1f
                || material.emissiveFactor()[0] != 0f || material.emissiveFactor()[1] != 0f || material.emissiveFactor()[2] != 0f;
        if (!hasAnySource) {
            return defaultSpecularTexture();
        }
        ResourceLocation key = material.specularKey();
        if (REGISTERED.contains(key)) {
            return key;
        }
        return uploadSpecular(key, material);
    }

    private static ResourceLocation upload(ResourceLocation key, MaterialData material) {
        try (NativeImage image = NativeImage.read(new ByteArrayInputStream(material.baseColorImage()))) {
            if (material.alphaMode() == AlphaMode.MASK) {
                binarizeAlpha(image, material.alphaCutoff());
            }
            Minecraft.getInstance().getTextureManager().register(key, new ModelTexture(image, true));
            REGISTERED.add(key);
            return key;
        } catch (IOException e) {
            EngineLog.channel("Model").error("Failed to decode base color texture " + key + " — material will render untextured", e);
            return whiteTexture();
        }
    }

    private static void binarizeAlpha(NativeImage image, float cutoff) {
        int threshold = Math.round(cutoff * 255f);
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                int argb = image.getPixelRGBA(x, y);
                int a = FastColor.ABGR32.alpha(argb) >= threshold ? 255 : 0;
                image.setPixelRGBA(x, y, FastColor.ABGR32.color(a,
                        FastColor.ABGR32.blue(argb), FastColor.ABGR32.green(argb), FastColor.ABGR32.red(argb)));
            }
        }
    }

    private static ResourceLocation uploadNormal(ResourceLocation key, MaterialData material) {
        try (NativeImage gltfNormal = NativeImage.read(new ByteArrayInputStream(material.normal().image()));
             NativeImage occlusion = material.occlusion() != null ? NativeImage.read(new ByteArrayInputStream(material.occlusion().image())) : null) {
            NativeImage converted = LabPbrConverter.convertNormalMap(gltfNormal, occlusion);
            Minecraft.getInstance().getTextureManager().register(key, new ModelTexture(converted, false));
            REGISTERED.add(key);
            return key;
        } catch (IOException e) {
            EngineLog.channel("Model").error("Failed to decode normal map " + key + " — material will render with no normal detail", e);
            return flatNormalTexture();
        }
    }

    private static ResourceLocation uploadSpecular(ResourceLocation key, MaterialData material) {
        NativeImage metallicRoughness = null;
        NativeImage emissive = null;
        try {
            if (material.metallicRoughness() != null) {
                metallicRoughness = NativeImage.read(new ByteArrayInputStream(material.metallicRoughness().image()));
            }
            if (material.emissive() != null) {
                emissive = NativeImage.read(new ByteArrayInputStream(material.emissive().image()));
            }
            NativeImage converted = LabPbrConverter.convertSpecularMap(metallicRoughness, material.metallicFactor(), material.roughnessFactor(),
                    emissive, material.emissiveFactor(), 1, 1);
            Minecraft.getInstance().getTextureManager().register(key, new ModelTexture(converted, false));
            REGISTERED.add(key);
            return key;
        } catch (IOException e) {
            EngineLog.channel("Model").error("Failed to decode metallic-roughness/emissive map " + key + " — material will render with no PBR response", e);
            return defaultSpecularTexture();
        } finally {
            if (metallicRoughness != null) {
                metallicRoughness.close();
            }
            if (emissive != null) {
                emissive.close();
            }
        }
    }

    private static synchronized ResourceLocation whiteTexture() {
        if (whiteTexture == null) {
            NativeImage image = new NativeImage(1, 1, false);
            image.setPixelRGBA(0, 0, 0xFFFFFFFF);
            DynamicTexture texture = new DynamicTexture(image);
            whiteTexture = new ResourceLocation("storymodengine", "model/white");
            Minecraft.getInstance().getTextureManager().register(whiteTexture, texture);
        }
        return whiteTexture;
    }

    private static synchronized ResourceLocation flatNormalTexture() {
        if (flatNormalTexture == null) {
            NativeImage image = new NativeImage(1, 1, false);
            image.setPixelRGBA(0, 0, FastColor.ABGR32.color(255, 255, 128, 128));
            DynamicTexture texture = new DynamicTexture(image);
            flatNormalTexture = new ResourceLocation("storymodengine", "model/flat_normal");
            Minecraft.getInstance().getTextureManager().register(flatNormalTexture, texture);
        }
        return flatNormalTexture;
    }

    private static synchronized ResourceLocation defaultSpecularTexture() {
        if (defaultSpecularTexture == null) {
            NativeImage image = new NativeImage(1, 1, false);
            int smoothness = LabPbrConverter.smoothnessByte(1f);
            int f0 = LabPbrConverter.f0Byte(0f);
            image.setPixelRGBA(0, 0, FastColor.ABGR32.color(0, 0, f0, smoothness));
            DynamicTexture texture = new DynamicTexture(image);
            defaultSpecularTexture = new ResourceLocation("storymodengine", "model/default_specular");
            Minecraft.getInstance().getTextureManager().register(defaultSpecularTexture, texture);
        }
        return defaultSpecularTexture;
    }

    public static void releaseAll() {
        for (ResourceLocation id : REGISTERED) {
            Minecraft.getInstance().getTextureManager().release(id);
        }
        REGISTERED.clear();
        ModelRenderTypes.clearCache();
    }
}
