package com.dimalab.storymodengine.mixin.client;

import com.dimalab.storymodengine.client.model.gpu.BatchTangentCollector;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.renderer.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.LocalCapture;

@Mixin(RenderType.class)
public abstract class RenderTypeMixin {

    @Inject(
            method = "end(Lcom/mojang/blaze3d/vertex/BufferBuilder;Lcom/mojang/blaze3d/vertex/VertexSorting;)V",
            at = @At(value = "INVOKE",
                    target = "Lcom/mojang/blaze3d/vertex/BufferUploader;drawWithShader(Lcom/mojang/blaze3d/vertex/BufferBuilder$RenderedBuffer;)V"),
            locals = LocalCapture.CAPTURE_FAILSOFT)
    private void storymodengine$stageTangents(BufferBuilder buffer, VertexSorting sorting, CallbackInfo ci,
                                               BufferBuilder.RenderedBuffer rendered) {
        BatchTangentCollector.stage((RenderType) (Object) this, rendered.drawState().vertexCount());
    }
}
