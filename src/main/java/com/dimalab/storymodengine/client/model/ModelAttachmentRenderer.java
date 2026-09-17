package com.dimalab.storymodengine.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Quaternionf;

public final class ModelAttachmentRenderer {

    private static final ModelRenderer MODEL_RENDERER = new ModelRenderer();
    private static final ModelInstanceStore INSTANCES = new ModelInstanceStore();
    private static final Quaternionf bodyYawRotationScratch = new Quaternionf();

    private ModelAttachmentRenderer() {
    }

    public static void draw(LivingEntity entity, String modelName, PoseStack poseStack, MultiBufferSource bufferSource,
                             int packedLight, float limbSwing, float limbSwingAmount, float partialTick,
                             float ageInTicks, float bodyYaw, float netHeadYaw, float headPitch) {
        poseStack.pushPose();
        poseStack.mulPose(bodyYawRotationScratch.identity().rotateY((float) Math.toRadians(180.0F - bodyYaw)));
        poseStack.scale(-1.0F, -1.0F, 1.0F);
        poseStack.translate(0.0F, -1.501F, 0.0F);
        GltfModelLayer.draw(MODEL_RENDERER, INSTANCES, Minecraft.getInstance().getEntityRenderDispatcher().getItemInHandRenderer(),
                entity, modelName, "", ModelAttachmentRenderer::pose,
                poseStack, bufferSource, packedLight, limbSwing, limbSwingAmount, partialTick, ageInTicks, netHeadYaw, headPitch);
        poseStack.popPose();
    }

    private static void pose(ModelInstance instance, LivingEntity entity, float limbSwing, float limbSwingAmount,
                              float ageInTicks, float netHeadYaw, float headPitch, float partialTick) {
        if (instance.definition().metadata().hasAnimationController()) {
            return;
        }
        HumanoidPoser.pose(instance, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch, entity.getAttackAnim(partialTick));
    }
}
