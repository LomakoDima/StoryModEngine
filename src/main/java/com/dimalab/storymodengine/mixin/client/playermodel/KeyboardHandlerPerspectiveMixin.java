package com.dimalab.storymodengine.mixin.client.playermodel;

import com.dimalab.storymodengine.client.playermodel.PerspectiveSwitcherScreen;
import net.minecraft.client.KeyboardHandler;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(KeyboardHandler.class)
public abstract class KeyboardHandlerPerspectiveMixin {

    @Inject(method = "handleDebugKeys", at = @At("HEAD"), cancellable = true)
    private void storymodengine$perspectiveSwitcher(int key, CallbackInfoReturnable<Boolean> cir) {
        if (key == GLFW.GLFW_KEY_F5) {
            PerspectiveSwitcherScreen.open();
            cir.setReturnValue(true);
        }
    }
}
