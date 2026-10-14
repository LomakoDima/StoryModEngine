package com.dimalab.storymodengine.client.model;

import com.dimalab.storymodengine.client.model.gpu.BatchTangentCollector;
import com.dimalab.storymodengine.client.model.gpu.GpuSkinBuffers;
import com.dimalab.storymodengine.client.model.gpu.InstanceBatchCollector;
import com.dimalab.storymodengine.client.model.gpu.ShaderUniforms;
import com.dimalab.storymodengine.client.model.pbr.PbrUniformBinder;
import com.dimalab.storymodengine.common.model.MaterialData;
import com.dimalab.storymodengine.common.model.Mesh;
import com.dimalab.storymodengine.common.model.Primitive;
import com.dimalab.storymodengine.common.model.RenderPath;
import com.dimalab.storymodengine.common.model.Skin;
import com.dimalab.storymodengine.common.model.VertexData;
import com.dimalab.storymodengine.common.model.attachment.MaterialOverride;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.List;
import java.util.Map;

public final class ModelRenderer {

    public static final String TEXTURE_PREFIX = "texture:";

    private final Vector3f bindPosition = new Vector3f();
    private final Vector3f bindNormal = new Vector3f();
    private final Vector3f morphedPosition = new Vector3f();
    private final Vector3f morphedNormal = new Vector3f();
    private final Vector3f transformedPosition = new Vector3f();
    private final Vector3f transformedNormal = new Vector3f();
    private final Vector3f bindTangent = new Vector3f();
    private final Vector3f transformedTangent = new Vector3f();
    private final Matrix4f nodeMatrix = new Matrix4f();
    private final Matrix4f instanceModelView = new Matrix4f();
    private final Matrix3f instanceNormalMatrix = new Matrix3f();
    private final Matrix3f nodeMatrix3 = new Matrix3f();
    private Matrix4f[] skinMatrices;
    private Skin lastComputedSkin;
    private String skinOwner = "";
    private Map<String, MaterialOverride> materialOverrides = Map.of();
    private boolean cachedShadowPass;
    private Map<String, NodeOverride> nodeOverrides = Map.of();
    private NodeOverride currentNode;

    public record NodeOverride(boolean hidden, boolean subtree, ResourceLocation texture, int tint) {
        public static final NodeOverride HIDDEN = new NodeOverride(true, false, null, 0xFFFFFF);
        public static final NodeOverride HIDDEN_TREE = new NodeOverride(true, true, null, 0xFFFFFF);

        public static NodeOverride textured(ResourceLocation texture, int tint) {
            return new NodeOverride(false, false, texture, tint);
        }

        public boolean tinted() {
            return (tint & 0xFFFFFF) != 0xFFFFFF;
        }
    }

    public void setNodeOverrides(Map<String, NodeOverride> overrides) {
        this.nodeOverrides = overrides == null ? Map.of() : overrides;
    }

    public void render(ModelInstance instance, PoseStack poseStack, MultiBufferSource bufferSource, int packedLight, int overlay,
                        String skinOwner, Map<String, MaterialOverride> materialOverrides) {
        this.skinOwner = skinOwner == null ? "" : skinOwner;
        this.materialOverrides = materialOverrides == null ? Map.of() : materialOverrides;
        this.lastComputedSkin = null;
        this.cachedShadowPass = IrisCompat.isRenderingShadowPass();
        PoseStack.Pose pose = poseStack.last();
        for (RuntimeNode root : instance.roots()) {
            renderNode(root, instance, pose, bufferSource, packedLight, overlay);
        }
    }

    private void renderNode(RuntimeNode node, ModelInstance instance, PoseStack.Pose pose, MultiBufferSource bufferSource, int packedLight, int overlay) {
        Mesh mesh = node.definition().mesh();
        NodeOverride override = nodeOverrides.isEmpty() ? null : nodeOverrides.get(node.name());
        if (override != null && override.hidden()) {
            if (override.subtree()) {
                return;
            }
            mesh = null;
        }
        currentNode = override;
        if (mesh != null) {
            Skin skin = node.definition().skin();
            if (skin != null) {
                if (skin != lastComputedSkin) {
                    skinMatrices = CpuSkinner.computeSkinMatrices(skin, instance.nodesByIndex(), skinMatrices);
                    lastComputedSkin = skin;
                }
                for (Primitive primitive : mesh.primitives()) {
                    renderSkinnedPrimitive(instance, primitive, skin, node.morphWeights(), pose, packedLight, overlay);
                }
            } else {
                nodeMatrix.set(node.globalMatrix());
                RenderPath renderPath = instance.definition().renderPath();
                if (renderPath == RenderPath.PIPELINE
                        && (!LevelRenderState.active()
                        || (IrisCompat.isShaderPackActive() && !IrisCompat.hasReadyOverride())
                        || this.cachedShadowPass || (override != null && override.tinted()))) {
                    renderPath = RenderPath.BATCHING;
                }
                for (Primitive primitive : mesh.primitives()) {
                    if (primitive.morphTargets().isEmpty() && renderPath == RenderPath.PIPELINE) {
                        submitInstanced(primitive, pose, packedLight, overlay);
                    } else {
                        ResourceLocation texture = resolveTexture(primitive.material());
                        RenderType type = ModelRenderTypes.entityTriangles(texture, primitive.material());
                        VertexConsumer consumer = bufferSource.getBuffer(type);
                        emitPrimitive(consumer, type, primitive, node.morphWeights(), pose.pose(), pose.normal(), packedLight, overlay);
                    }
                }
            }
        }
        currentNode = null;
        for (RuntimeNode child : node.children()) {
            renderNode(child, instance, pose, bufferSource, packedLight, overlay);
        }
    }

    private void renderSkinnedPrimitive(ModelInstance instance, Primitive primitive, Skin skin, float[] morphWeights, PoseStack.Pose pose, int packedLight, int overlay) {
        GpuSkinBuffers buffers = instance.gpuSkinBuffersFor(primitive, skin);
        buffers.updateAndSkin(skinMatrices, primitive.morphTargets().isEmpty() ? null : morphWeights, pose.pose(), pose.normal());

        RenderType type = ModelRenderTypes.entityTriangles(resolveTexture(primitive.material()), primitive.material());
        type.setupRenderState();
        ShaderInstance shader = RenderSystem.getShader();
        ShaderUniforms.populate(shader);
        PbrUniformBinder.bindAfterApply(shader, primitive.material());
        buffers.draw(type, overlay, packedLight);
        type.clearRenderState();
    }

    private void submitInstanced(Primitive primitive, PoseStack.Pose pose, int packedLight, int overlay) {
        instanceModelView.set(pose.pose()).mul(nodeMatrix);
        nodeMatrix3.set(nodeMatrix);
        instanceNormalMatrix.set(pose.normal()).mul(nodeMatrix3);
        ResourceLocation texture = resolveTexture(primitive.material());
        InstanceBatchCollector.submit(primitive, texture, instanceModelView, instanceNormalMatrix, overlay, packedLight);
    }

    private ResourceLocation resolveTexture(MaterialData material) {
        if (currentNode != null && currentNode.texture() != null) {
            return currentNode.texture();
        }
        MaterialOverride override = materialOverrides.get(material.name());
        if (override != null) {
            if (!override.texture.isEmpty()) {
                ResourceLocation parsed = ResourceLocation.tryParse(override.texture);
                if (parsed != null) {
                    return parsed;
                }
            } else if (!override.skinPlayer.isEmpty()) {
                return PlayerSkinSource.textureFor(override.skinPlayer);
            }
        }
        if (!skinOwner.isEmpty() && MaterialData.SKIN_MATERIAL_NAME.equals(material.name())) {
            if (skinOwner.startsWith(TEXTURE_PREFIX)) {
                ResourceLocation direct = ResourceLocation.tryParse(skinOwner.substring(TEXTURE_PREFIX.length()));
                if (direct != null) {
                    return direct;
                }
            }
            return PlayerSkinSource.textureFor(skinOwner);
        }
        return ModelTextureLoader.textureFor(material);
    }

    public void emitPrimitive(VertexConsumer consumer, RenderType renderType, Primitive primitive, float[] morphWeights, Matrix4f poseMatrix, Matrix3f normalMatrix, int packedLight, int overlay) {
        VertexData vertices = primitive.vertices();
        if (vertices.vertexCount() == 0) {
            return;
        }
        boolean useUv1 = primitive.material().baseColorTexCoord() == 1 && vertices.hasUv1();

        float[] factor = primitive.material().baseColorFactor();
        int r = clamp255(factor[0]);
        int g = clamp255(factor[1]);
        int b = clamp255(factor[2]);
        if (currentNode != null && currentNode.tinted()) {
            int tint = currentNode.tint();
            r = r * ((tint >> 16) & 0xFF) / 255;
            g = g * ((tint >> 8) & 0xFF) / 255;
            b = b * (tint & 0xFF) / 255;
        }
        int a = clamp255(factor.length > 3 ? factor[3] : 1f);

        int[] indices = primitive.indices();
        List<Primitive.MorphTarget> morphTargets = primitive.morphTargets();

        for (int index : indices) {
            emitVertex(consumer, renderType, vertices, morphTargets, morphWeights, index, useUv1, poseMatrix, normalMatrix, r, g, b, a, packedLight, overlay);
        }
    }

    private void emitVertex(VertexConsumer consumer, RenderType renderType, VertexData vertices, List<Primitive.MorphTarget> morphTargets, float[] morphWeights,
                            int index, boolean useUv1,
                            Matrix4f poseMatrix, Matrix3f normalMatrix,
                            int r, int g, int b, int a, int packedLight, int overlay) {
        float[] positions = vertices.positions();
        float[] normals = vertices.normals();
        float[] uv = useUv1 ? vertices.uv1() : vertices.uv0();

        bindPosition.set(positions[index * 3], positions[index * 3 + 1], positions[index * 3 + 2]);
        if (vertices.hasNormals()) {
            bindNormal.set(normals[index * 3], normals[index * 3 + 1], normals[index * 3 + 2]);
        } else {
            bindNormal.set(0f, 1f, 0f);
        }

        applyMorph(morphTargets, morphWeights, index);

        nodeMatrix.transformPosition(morphedPosition, transformedPosition);
        nodeMatrix.transformDirection(morphedNormal, transformedNormal);

        poseMatrix.transformPosition(transformedPosition, transformedPosition);
        normalMatrix.transform(transformedNormal, transformedNormal);

        boolean hasUv = useUv1 || vertices.hasUv();
        float u = hasUv ? uv[index * 2] : 0f;
        float v = hasUv ? uv[index * 2 + 1] : 0f;

        consumer.vertex(transformedPosition.x, transformedPosition.y, transformedPosition.z)
                .color(r, g, b, a)
                .uv(u, v)
                .overlayCoords(overlay)
                .uv2(packedLight)
                .normal(transformedNormal.x, transformedNormal.y, transformedNormal.z)
                .endVertex();

        submitTangent(renderType, vertices, index, normalMatrix);
    }

    private void submitTangent(RenderType renderType, VertexData vertices, int index, Matrix3f normalMatrix) {
        if (renderType == null) {
            return;
        }
        float tw;
        if (vertices.hasTangents()) {
            float[] tangents = vertices.tangents();
            bindTangent.set(tangents[index * 4], tangents[index * 4 + 1], tangents[index * 4 + 2]);
            tw = tangents[index * 4 + 3];
        } else {
            bindTangent.set(1f, 0f, 0f);
            tw = 1f;
        }
        nodeMatrix.transformDirection(bindTangent, transformedTangent);
        normalMatrix.transform(transformedTangent, transformedTangent);
        BatchTangentCollector.submit(renderType, transformedTangent.x, transformedTangent.y, transformedTangent.z, tw);
    }

    private void applyMorph(List<Primitive.MorphTarget> morphTargets, float[] morphWeights, int index) {
        morphedPosition.set(bindPosition);
        morphedNormal.set(bindNormal);
        if (morphTargets.isEmpty() || morphWeights == null) {
            return;
        }
        for (int t = 0; t < morphTargets.size() && t < morphWeights.length; t++) {
            float weight = morphWeights[t];
            if (weight == 0f) {
                continue;
            }
            Primitive.MorphTarget target = morphTargets.get(t);
            float[] positionDeltas = target.positionDeltas();
            if (positionDeltas.length > 0) {
                morphedPosition.add(positionDeltas[index * 3] * weight, positionDeltas[index * 3 + 1] * weight, positionDeltas[index * 3 + 2] * weight);
            }
            if (target.hasNormalDeltas()) {
                float[] normalDeltas = target.normalDeltas();
                morphedNormal.add(normalDeltas[index * 3] * weight, normalDeltas[index * 3 + 1] * weight, normalDeltas[index * 3 + 2] * weight);
            }
        }
        if (morphedNormal.lengthSquared() > 1.0e-12f) {
            morphedNormal.normalize();
        }
    }

    private static int clamp255(float value) {
        return Math.max(0, Math.min(255, (int) (value * 255f)));
    }
}
