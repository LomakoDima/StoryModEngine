package com.dimalab.storymodengine.client.model.pbr;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.util.FastColor;

public final class LabPbrConverter {

    private LabPbrConverter() {
    }

    public static NativeImage convertNormalMap(NativeImage gltfNormal, NativeImage occlusionOrNull) {
        int width = gltfNormal.getWidth();
        int height = gltfNormal.getHeight();
        NativeImage out = new NativeImage(width, height, false);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int src = gltfNormal.getPixelRGBA(x, y);
                int tangentX = FastColor.ABGR32.red(src);
                int tangentY = 255 - FastColor.ABGR32.green(src);
                int occlusion = occlusionOrNull != null
                        ? FastColor.ABGR32.red(sampleNearest(occlusionOrNull, x, y, width, height))
                        : 255;
                out.setPixelRGBA(x, y, FastColor.ABGR32.color(255, occlusion, tangentY, tangentX));
            }
        }
        return out;
    }

    public static NativeImage convertSpecularMap(NativeImage metallicRoughnessOrNull, float metallicFactor, float roughnessFactor,
                                                  NativeImage emissiveOrNull, float[] emissiveFactor,
                                                  int fallbackWidth, int fallbackHeight) {
        int width = metallicRoughnessOrNull != null ? metallicRoughnessOrNull.getWidth()
                : emissiveOrNull != null ? emissiveOrNull.getWidth() : fallbackWidth;
        int height = metallicRoughnessOrNull != null ? metallicRoughnessOrNull.getHeight()
                : emissiveOrNull != null ? emissiveOrNull.getHeight() : fallbackHeight;
        float er = emissiveFactor.length > 0 ? emissiveFactor[0] : 0f;
        float eg = emissiveFactor.length > 1 ? emissiveFactor[1] : 0f;
        float eb = emissiveFactor.length > 2 ? emissiveFactor[2] : 0f;

        NativeImage out = new NativeImage(width, height, false);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                float roughness = roughnessFactor;
                float metallic = metallicFactor;
                if (metallicRoughnessOrNull != null) {
                    int mr = sampleNearest(metallicRoughnessOrNull, x, y, width, height);
                    roughness *= FastColor.ABGR32.green(mr) / 255f;
                    metallic *= FastColor.ABGR32.blue(mr) / 255f;
                }
                float r = er;
                float g = eg;
                float b = eb;
                if (emissiveOrNull != null) {
                    int e = sampleNearest(emissiveOrNull, x, y, width, height);
                    r *= FastColor.ABGR32.red(e) / 255f;
                    g *= FastColor.ABGR32.green(e) / 255f;
                    b *= FastColor.ABGR32.blue(e) / 255f;
                }
                int smoothness = smoothnessByte(roughness);
                int f0 = f0Byte(metallic);
                int emission = emissionByte(r, g, b);
                out.setPixelRGBA(x, y, FastColor.ABGR32.color(emission, 0, f0, smoothness));
            }
        }
        return out;
    }

    public static int smoothnessByte(float roughness) {
        float smoothness = 1f - (float) Math.sqrt(clamp01(roughness));
        return Math.round(clamp01(smoothness) * 255f);
    }

    public static int f0Byte(float metallic) {
        if (metallic >= 0.5f) {
            return 255;
        }
        return Math.round(0.04f * 229f / 0.9f);
    }

    public static int emissionByte(float r, float g, float b) {
        float e = Math.max(r, Math.max(g, b));
        return Math.round(clamp01(e) * 254f);
    }

    private static float clamp01(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    private static int sampleNearest(NativeImage source, int x, int y, int width, int height) {
        int sx = Math.min(source.getWidth() - 1, x * source.getWidth() / width);
        int sy = Math.min(source.getHeight() - 1, y * source.getHeight() / height);
        return source.getPixelRGBA(sx, sy);
    }
}
