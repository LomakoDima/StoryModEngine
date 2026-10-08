package com.dimalab.storymodengine.mixin.client.playermodel;

import com.dimalab.storymodengine.client.playermodel.PlayerModelRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntityRenderer.class)
public abstract class PlayerModelRenderMixin<T extends LivingEntity, M extends EntityModel<T>> {

    private static final String RENDER = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V";

    @Inject(method = "setupRotations", at = @At("HEAD"), cancellable = true)
    private void storymodengine$playerRotations(T entity, PoseStack poseStack, float bob, float bodyYaw, float partialTick, CallbackInfo ci) {
        if (PlayerModelRenderer.rotations(entity, poseStack, bodyYaw, partialTick)) {
            ci.cancel();
        }
    }

    @Redirect(method = RENDER, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/model/EntityModel;setupAnim(Lnet/minecraft/world/entity/Entity;FFFFF)V"))
    private void storymodengine$captureAnim(EntityModel<T> model, Entity entity, float limbSwing, float limbSwingAmount,
                                            float ageInTicks, float netHeadYaw, float headPitch) {
        PlayerModelRenderer.captureAnim(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
        model.setupAnim((T) entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
    }

    @Redirect(method = RENDER, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/model/EntityModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;IIFFFF)V"))
    private void storymodengine$drawPlayerModel(EntityModel<T> model, PoseStack poseStack, VertexConsumer consumer, int packedLight,
                                                int overlay, float red, float green, float blue, float alpha,
                                                T entity, float entityYaw, float partialTick, PoseStack outerPoseStack,
                                                MultiBufferSource bufferSource, int outerLight) {
        if (!PlayerModelRenderer.draw(entity, poseStack, bufferSource, packedLight)) {
            model.renderToBuffer(poseStack, consumer, packedLight, overlay, red, green, blue, alpha);
        }
    }

    @Redirect(method = RENDER, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/layers/RenderLayer;render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/Entity;FFFFFF)V"))
    private void storymodengine$filterLayers(RenderLayer<T, M> layer, PoseStack poseStack, MultiBufferSource bufferSource, int packedLight,
                                             Entity entity, float limbSwing, float limbSwingAmount, float partialTick,
                                             float ageInTicks, float netHeadYaw, float headPitch) {
        if (PlayerModelRenderer.skipLayer(layer, entity)) {
            return;
        }
        layer.render(poseStack, bufferSource, packedLight, (T) entity, limbSwing, limbSwingAmount, partialTick, ageInTicks, netHeadYaw, headPitch);
    }
}
