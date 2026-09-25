package com.dimalab.storymodengine.client.model;

import com.dimalab.storymodengine.common.entity.custom.ModelEntity;
import com.dimalab.storymodengine.common.model.ModelDefinition;
import com.dimalab.storymodengine.common.model.physics.ModelPhysics;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;


public class ModelEntityRenderer extends EntityRenderer<ModelEntity> {

    private final ModelRenderer renderer = new ModelRenderer();
    private final ModelInstanceStore instances = new ModelInstanceStore();
    private final Vector3f centerScratch = new Vector3f();

    public ModelEntityRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(ModelEntity entity, float entityYaw, float partialTick, PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        String name = entity.modelName();
        if (name.isEmpty()) {
            return;
        }
        if (com.dimalab.storymodengine.client.editor.viewport.EditorViewport.INSTANCE.isOpen()
                && com.dimalab.storymodengine.client.editor.EditorSceneState.INSTANCE.isHidden(entity)) {
            return;
        }
        ModelInstance instance = instances.instanceFor(entity, ModelPhysics.resolve(name));
        if (instance == null) {
            return;
        }
        float delta = instances.deltaSeconds(entity, entity.tickCount + partialTick);
        ModelPreviewControl control = ModelPreviewControl.of(entity);
        instance.animContext().eventEntity = UiModelRenderContext.isActive() || control != null ? null : entity;
        if (control != null) {
            control.drive(instance);
        } else {
            instance.advance(delta);
        }

        var bounds = ModelPhysics.bounds(name);
        Vector3f center = bounds.center(centerScratch);

        poseStack.pushPose();
        poseStack.mulPose(entity.modelRotation());
        Vector3f scale = entity.modelScale();
        poseStack.scale(scale.x, scale.y, scale.z);
        poseStack.translate(-center.x, -bounds.min().y, -center.z);
        ModelPoses.record(entity, instance, poseStack.last().pose());
        renderer.render(instance, poseStack, bufferSource, packedLight, OverlayTexture.NO_OVERLAY, "", java.util.Map.of());
        poseStack.popPose();

        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(ModelEntity entity) {
        return new ResourceLocation("storymodengine", "model/white");
    }
}
