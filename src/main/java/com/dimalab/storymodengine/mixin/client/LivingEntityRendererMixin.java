package com.dimalab.storymodengine.mixin.client;

import com.dimalab.storymodengine.client.model.ModelAttachmentRenderer;
import com.dimalab.storymodengine.common.capabilities.Capabilities;
import com.dimalab.storymodengine.common.entity.ModEntities;
import com.dimalab.storymodengine.common.model.attachment.ModelAttachCapabilities;
import com.dimalab.storymodengine.common.model.attachment.ModelAttachment;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin<T extends LivingEntity> {

    @Inject(
            method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"),
            cancellable = true)
    private void storymodengine$renderAttachedModel(T entity, float entityYaw, float partialTick, PoseStack poseStack,
                                                      MultiBufferSource bufferSource, int packedLight, CallbackInfo ci) {
        if (entity.getType() == ModEntities.NPC.get()) {
            return;
        }
        ModelAttachment attachment = Capabilities.get(entity, ModelAttachCapabilities.MODEL_ATTACHMENT);
        if (attachment == null || attachment.modelName.isEmpty()) {
            return;
        }
        ci.cancel();
        if (entity.isInvisible()) {
            return;
        }

        boolean shouldSit = entity.isPassenger() && entity.getVehicle() != null && entity.getVehicle().shouldRiderSit();
        float limbSwing = 0.0F;
        float limbSwingAmount = 0.0F;
        if (!shouldSit && entity.isAlive()) {
            limbSwingAmount = Math.min(entity.walkAnimation.speed(partialTick), 1.0F);
            limbSwing = entity.walkAnimation.position(partialTick);
            if (entity.isBaby()) {
                limbSwing *= 3.0F;
            }
        }
        float bodyYaw = Mth.rotLerp(partialTick, entity.yBodyRotO, entity.yBodyRot);
        float headYaw = Mth.rotLerp(partialTick, entity.yHeadRotO, entity.yHeadRot);
        float netHeadYaw = headYaw - bodyYaw;
        float headPitch = Mth.lerp(partialTick, entity.xRotO, entity.getXRot());
        float ageInTicks = entity.tickCount + partialTick;

        ModelAttachmentRenderer.draw(entity, attachment.modelName, poseStack, bufferSource, packedLight,
                limbSwing, limbSwingAmount, partialTick, ageInTicks, bodyYaw, netHeadYaw, headPitch);
    }
}
