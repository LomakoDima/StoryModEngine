package com.dimalab.storymodengine.mixin.client.playermodel;

import com.dimalab.storymodengine.client.model.LevelRenderState;
import com.dimalab.storymodengine.client.playermodel.FirstPersonBody;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public abstract class LevelRendererFirstPersonMixin {

    @Shadow
    @Final
    private RenderBuffers renderBuffers;

    @Shadow
    protected abstract void renderEntity(Entity entity, double camX, double camY, double camZ, float partialTick,
                                         PoseStack poseStack, MultiBufferSource bufferSource);

    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void storymodengine$levelRenderBegin(PoseStack poseStack, float partialTick, long finishNanoTime,
                                                 boolean renderBlockOutline, Camera camera, GameRenderer gameRenderer,
                                                 LightTexture lightTexture, Matrix4f projection, CallbackInfo ci) {
        LevelRenderState.enter();
    }

    @Inject(method = "renderLevel", at = @At("RETURN"))
    private void storymodengine$levelRenderEnd(PoseStack poseStack, float partialTick, long finishNanoTime,
                                               boolean renderBlockOutline, Camera camera, GameRenderer gameRenderer,
                                               LightTexture lightTexture, Matrix4f projection, CallbackInfo ci) {
        LevelRenderState.exit();
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;checkPoseStack(Lcom/mojang/blaze3d/vertex/PoseStack;)V", ordinal = 0))
    private void storymodengine$renderFirstPersonBody(PoseStack poseStack, float partialTick, long finishNanoTime,
                                                      boolean renderBlockOutline, Camera camera, GameRenderer gameRenderer,
                                                      LightTexture lightTexture, Matrix4f projection, CallbackInfo ci) {
        if (camera.isDetached() || !FirstPersonBody.active()) {
            return;
        }
        Entity entity = camera.getEntity();
        Vec3 position = camera.getPosition();
        FirstPersonBody.begin(entity, partialTick);
        try {
            renderEntity(entity, position.x, position.y, position.z, partialTick, poseStack, renderBuffers.bufferSource());
        } finally {
            FirstPersonBody.end(entity);
        }
    }
}
