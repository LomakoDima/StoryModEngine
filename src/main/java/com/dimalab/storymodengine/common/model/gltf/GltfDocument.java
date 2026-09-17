package com.dimalab.storymodengine.common.model.gltf;

import java.util.List;
import java.util.Map;

public final class GltfDocument {
    public GltfAsset asset;
    public List<GltfBuffer> buffers;
    public List<GltfBufferView> bufferViews;
    public List<GltfAccessor> accessors;
    public List<GltfMesh> meshes;
    public List<GltfMaterial> materials;
    public List<GltfImage> images;
    public List<GltfTexture> textures;
    public List<GltfSkin> skins;
    public List<GltfAnimation> animations;
    public List<GltfNode> nodes;
    public List<GltfScene> scenes;
    public Integer scene;

    public static final class GltfAsset {
        public String version;
        public String generator;
    }

    public static final class GltfBuffer {
        public String uri;
        public int byteLength;
    }

    public static final class GltfBufferView {
        public int buffer;
        public Integer byteOffset;
        public int byteLength;
        public Integer byteStride;
    }

    public static final class GltfAccessor {
        public Integer bufferView;
        public Integer byteOffset;
        public int componentType;
        public boolean normalized;
        public int count;
        public String type;
        public GltfSparse sparse;
    }

    public static final class GltfSparse {
        public int count;
        public GltfSparseIndices indices;
        public GltfSparseValues values;
    }

    public static final class GltfSparseIndices {
        public int bufferView;
        public Integer byteOffset;
        public int componentType;
    }

    public static final class GltfSparseValues {
        public int bufferView;
        public Integer byteOffset;
    }

    public static final class GltfMesh {
        public String name;
        public List<GltfPrimitive> primitives;
        public float[] weights;
    }

    public static final class GltfPrimitive {
        public GltfAttributes attributes;
        public Integer indices;
        public Integer material;
        public Integer mode;
        public List<Map<String, Integer>> targets;
    }

    public static final class GltfAttributes {
        public Integer POSITION;
        public Integer NORMAL;
        public Integer TANGENT;
        public Integer TEXCOORD_0;
        public Integer TEXCOORD_1;
        public Integer JOINTS_0;
        public Integer WEIGHTS_0;
    }

    public static final class GltfMaterial {
        public String name;
        public GltfPbrMetallicRoughness pbrMetallicRoughness;
        public GltfTextureRef normalTexture;
        public GltfTextureRef occlusionTexture;
        public GltfTextureRef emissiveTexture;
        public float[] emissiveFactor;
        public String alphaMode;
        public Float alphaCutoff;
        public boolean doubleSided;
    }

    public static final class GltfPbrMetallicRoughness {
        public float[] baseColorFactor;
        public GltfTextureRef baseColorTexture;
        public Float metallicFactor;
        public Float roughnessFactor;
        public GltfTextureRef metallicRoughnessTexture;
    }

    public static final class GltfTextureRef {
        public int index;
        public Integer texCoord;
        public Float scale;
        public Float strength;
    }

    public static final class GltfImage {
        public String uri;
        public Integer bufferView;
        public String mimeType;
    }

    public static final class GltfTexture {
        public Integer source;
    }

    public static final class GltfSkin {
        public Integer inverseBindMatrices;
        public List<Integer> joints;
        public Integer skeleton;
    }

    public static final class GltfAnimation {
        public String name;
        public List<GltfAnimationChannel> channels;
        public List<GltfAnimationSampler> samplers;
    }

    public static final class GltfAnimationChannel {
        public int sampler;
        public GltfAnimationTarget target;
    }

    public static final class GltfAnimationTarget {
        public Integer node;
        public String path;
    }

    public static final class GltfAnimationSampler {
        public int input;
        public int output;
        public String interpolation;
    }

    public static final class GltfNode {
        public String name;
        public List<Integer> children;
        public Integer mesh;
        public Integer skin;
        public float[] translation;
        public float[] rotation;
        public float[] scale;
        public float[] matrix;
        public float[] weights;
    }

    public static final class GltfScene {
        public List<Integer> nodes;
    }
}
