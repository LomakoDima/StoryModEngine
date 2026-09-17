package com.dimalab.storymodengine.mixin.client;

import com.dimalab.storymodengine.client.model.gpu.BatchTangentBuffers;
import com.mojang.blaze3d.vertex.VertexBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(VertexBuffer.class)
public abstract class VertexBufferMixin {

    @Shadow
    private int indexCount;

    @Inject(method = "draw()V", at = @At("HEAD"))
    private void storymodengine$bindTangent(CallbackInfo ci) {
        BatchTangentBuffers.bindPendingIfMatches(this.indexCount);
    }

    @Inject(method = "draw()V", at = @At("TAIL"))
    private void storymodengine$unbindTangent(CallbackInfo ci) {
        BatchTangentBuffers.unbindIfBound();
    }
}
