package com.dimalab.storymodengine.mixin.client.uidesigner;

import com.dimalab.storymodengine.client.uidesigner.runtime.ScreenLayoutRuntime;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screen.class)
public abstract class ScreenBackgroundMixin {

    @Inject(method = "renderBackground(Lnet/minecraft/client/gui/GuiGraphics;)V", at = @At("HEAD"), cancellable = true)
    private void storymodengine$customBackground(GuiGraphics graphics, CallbackInfo ci) {
        if (ScreenLayoutRuntime.drawCustomBackground((Screen) (Object) this, graphics)) {
            ci.cancel();
        }
    }
}
