package com.dimalab.storymodengine.common.model;

import net.minecraft.resources.ResourceLocation;

public record MaterialData(ResourceLocation textureKey, byte[] baseColorImage, float[] baseColorFactor,
                            int baseColorTexCoord,
                            TextureSlot normal,
                            TextureSlot metallicRoughness, float metallicFactor, float roughnessFactor,
                            TextureSlot occlusion, float occlusionStrength,
                            TextureSlot emissive, float[] emissiveFactor,
                            AlphaMode alphaMode, float alphaCutoff,
                            String name,
                            ResourceLocation normalKey, ResourceLocation specularKey) {

    public static final float[] WHITE = {1f, 1f, 1f, 1f};
    public static final float[] BLACK = {0f, 0f, 0f};

    public static final String SKIN_MATERIAL_NAME = "skin";

    public record TextureSlot(byte[] image, int texCoord) {
    }

    public static MaterialData untextured() {
        return new MaterialData(null, null, WHITE, 0, null, null, 1f, 1f, null, 1f, null, BLACK, AlphaMode.OPAQUE, 0.5f, "", null, null);
    }

    public boolean hasTexture() {
        return baseColorImage != null && textureKey != null;
    }

    public static ResourceLocation textureKeyFor(ResourceLocation modelId, int index) {
        String path = modelId.getPath();
        int dot = path.lastIndexOf('.');
        if (dot > 0) {
            path = path.substring(0, dot);
        }
        StringBuilder sanitized = new StringBuilder(path.length());
        for (char c : path.toLowerCase(java.util.Locale.ROOT).toCharArray()) {
            sanitized.append((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '/' || c == '.' || c == '_' || c == '-' ? c : '_');
        }
        return new ResourceLocation(modelId.getNamespace(), "model/" + sanitized + "/material_" + index);
    }

    public static ResourceLocation normalKeyFor(ResourceLocation textureKey) {
        return textureKey == null ? null : new ResourceLocation(textureKey.getNamespace(), textureKey.getPath() + "_n");
    }

    public static ResourceLocation specularKeyFor(ResourceLocation textureKey) {
        return textureKey == null ? null : new ResourceLocation(textureKey.getNamespace(), textureKey.getPath() + "_s");
    }
}
