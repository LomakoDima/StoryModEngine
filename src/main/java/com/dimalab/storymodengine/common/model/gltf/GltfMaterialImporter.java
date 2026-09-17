package com.dimalab.storymodengine.common.model.gltf;

import com.dimalab.storymodengine.api.model.ModelFormatException;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.common.model.AlphaMode;
import com.dimalab.storymodengine.common.model.MaterialData;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

public final class GltfMaterialImporter {

    private final GltfDocument document;
    private final GltfBufferResolver buffers;
    private final ResourceLocation source;
    private final Integer skinMaterialIndex;

    public GltfMaterialImporter(GltfDocument document, GltfBufferResolver buffers, ResourceLocation source) {
        this(document, buffers, source, null);
    }

    public GltfMaterialImporter(GltfDocument document, GltfBufferResolver buffers, ResourceLocation source, Integer skinMaterialIndex) {
        this.document = document;
        this.buffers = buffers;
        this.source = source;
        this.skinMaterialIndex = skinMaterialIndex;
    }

    public List<MaterialData> importAll() {
        List<MaterialData> out = new ArrayList<>();
        if (document.materials == null) {
            return out;
        }
        for (int i = 0; i < document.materials.size(); i++) {
            out.add(importOne(document.materials.get(i), i));
        }
        return out;
    }

    private MaterialData importOne(GltfDocument.GltfMaterial raw, int index) {
        float[] factor = MaterialData.WHITE;
        byte[] texture = null;
        int texCoord = 0;
        float metallicFactor = 1f;
        float roughnessFactor = 1f;
        MaterialData.TextureSlot metallicRoughness = null;
        if (raw.pbrMetallicRoughness != null) {
            GltfDocument.GltfPbrMetallicRoughness pbr = raw.pbrMetallicRoughness;
            if (pbr.baseColorFactor != null) {
                factor = sanitizeColorFactor(pbr.baseColorFactor);
            }
            if (pbr.baseColorTexture != null) {
                GltfDocument.GltfTextureRef ref = pbr.baseColorTexture;
                texture = imageBytesFor(ref.index);
                texCoord = ref.texCoord == null ? 0 : ref.texCoord;
            }
            metallicFactor = pbr.metallicFactor != null ? pbr.metallicFactor : 1f;
            roughnessFactor = pbr.roughnessFactor != null ? pbr.roughnessFactor : 1f;
            metallicRoughness = slotFor(pbr.metallicRoughnessTexture);
        }
        MaterialData.TextureSlot normal = slotFor(raw.normalTexture);
        MaterialData.TextureSlot occlusion = slotFor(raw.occlusionTexture);
        float occlusionStrength = raw.occlusionTexture != null && raw.occlusionTexture.strength != null
                ? raw.occlusionTexture.strength : 1f;
        MaterialData.TextureSlot emissive = slotFor(raw.emissiveTexture);
        float[] emissiveFactor = raw.emissiveFactor != null ? sanitizeColorFactor(raw.emissiveFactor) : MaterialData.BLACK;
        AlphaMode alphaMode = parseAlphaMode(raw.alphaMode);
        float alphaCutoff = raw.alphaCutoff != null ? raw.alphaCutoff : 0.5f;

        ResourceLocation key = MaterialData.textureKeyFor(source, index);
        String name = (skinMaterialIndex != null && skinMaterialIndex == index)
                ? MaterialData.SKIN_MATERIAL_NAME
                : (raw.name == null ? "" : raw.name);
        return new MaterialData(key, texture, factor, texCoord,
                normal,
                metallicRoughness, metallicFactor, roughnessFactor,
                occlusion, occlusionStrength,
                emissive, emissiveFactor,
                alphaMode, alphaCutoff,
                name,
                MaterialData.normalKeyFor(key), MaterialData.specularKeyFor(key));
    }

    private AlphaMode parseAlphaMode(String raw) {
        if (raw == null) {
            return AlphaMode.OPAQUE;
        }
        try {
            return AlphaMode.valueOf(raw.toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            EngineLog.channel("Model").warn("{}: unrecognized alphaMode '{}' — treating as OPAQUE", source, raw);
            return AlphaMode.OPAQUE;
        }
    }

    private static float[] sanitizeColorFactor(float[] factor) {
        float[] sanitized = new float[factor.length];
        for (int i = 0; i < factor.length; i++) {
            float value = factor[i];
            sanitized[i] = Float.isFinite(value) ? Math.max(0f, Math.min(1f, value)) : (i == 3 ? 1f : 0f);
        }
        return sanitized;
    }

    private MaterialData.TextureSlot slotFor(GltfDocument.GltfTextureRef ref) {
        if (ref == null) {
            return null;
        }
        byte[] bytes = imageBytesFor(ref.index);
        if (bytes == null) {
            return null;
        }
        return new MaterialData.TextureSlot(bytes, ref.texCoord == null ? 0 : ref.texCoord);
    }

    private byte[] imageBytesFor(int textureIndex) {
        if (document.textures == null || textureIndex >= document.textures.size()) {
            EngineLog.channel("Model").warn("{}: texture index {} out of range — material will render untextured", source, textureIndex);
            return null;
        }
        GltfDocument.GltfTexture texture = document.textures.get(textureIndex);
        if (texture.source == null || document.images == null) {
            return null;
        }
        try {
            return imageBytes(document.images.get(texture.source));
        } catch (Exception e) {
            EngineLog.channel("Model").error("{}: failed to read image for texture {} — material will render untextured", source, textureIndex, e);
            return null;
        }
    }

    private byte[] imageBytes(GltfDocument.GltfImage image) {
        if (image.uri != null) {
            if (image.uri.startsWith("data:")) {
                int comma = image.uri.indexOf(',');
                return Base64.getDecoder().decode(image.uri.substring(comma + 1));
            }
            return buffers.readSibling(image.uri);
        }
        if (image.bufferView != null) {
            GltfDocument.GltfBufferView view = document.bufferViews.get(image.bufferView);
            byte[] bufferBytes = buffers.resolve(view.buffer);
            int offset = view.byteOffset == null ? 0 : view.byteOffset;
            byte[] slice = new byte[view.byteLength];
            System.arraycopy(bufferBytes, offset, slice, 0, view.byteLength);
            return slice;
        }
        throw new ModelFormatException(source, "image has neither uri nor bufferView");
    }
}
