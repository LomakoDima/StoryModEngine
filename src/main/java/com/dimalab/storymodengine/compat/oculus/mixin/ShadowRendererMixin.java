package com.dimalab.storymodengine.compat.oculus.mixin;

import com.dimalab.storymodengine.client.vfx.render.VfxShadowPass;
import net.irisshaders.iris.mixin.LevelRendererAccessor;
import net.irisshaders.iris.shadows.ShadowRenderer;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ShadowRenderer.class, remap = false)
public abstract class ShadowRendererMixin {

    @Inject(
            method = "renderShadows",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/irisshaders/iris/shadows/ShadowRenderer;copyPreTranslucentDepth(Lnet/irisshaders/iris/mixin/LevelRendererAccessor;)V"
            )
    )
    private void sme$renderVfxShadows(LevelRendererAccessor levelRenderer, Camera camera, CallbackInfo ci) {
        try {
            VfxShadowPass.render(ShadowRenderer.MODELVIEW);
        } catch (Throwable ignored) {
        }
    }
}
