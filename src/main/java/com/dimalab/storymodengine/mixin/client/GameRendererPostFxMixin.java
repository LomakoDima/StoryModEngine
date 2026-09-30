package com.dimalab.storymodengine.mixin.client;

import com.dimalab.storymodengine.client.postfx.PostFxHooks;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class GameRendererPostFxMixin {

    @Inject(
            method = "render(FJZ)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/LevelRenderer;doEntityOutline()V",
                    shift = At.Shift.AFTER
            )
    )
    private void sme$runPostFx(float partialTick, long nanos, boolean renderLevel, CallbackInfo ci) {
        PostFxHooks.runWorldPass(partialTick);
    }
}
