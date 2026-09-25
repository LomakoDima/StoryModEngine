package com.dimalab.storymodengine.mixin.client.uidesigner;

import com.dimalab.storymodengine.client.uidesigner.model.ButtonSkin;
import com.dimalab.storymodengine.client.uidesigner.runtime.LayoutPaint;
import com.dimalab.storymodengine.client.uidesigner.runtime.ScreenLayoutRuntime;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractButton.class)
public abstract class AbstractButtonMixin extends AbstractWidget {

    private AbstractButtonMixin(int x, int y, int width, int height, Component message) {
        super(x, y, width, height, message);
    }

    @Inject(method = "renderWidget", at = @At("HEAD"), cancellable = true)
    private void storymodengine$customSkin(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        ButtonSkin skin = ScreenLayoutRuntime.skinFor(this);
        if (skin == null) {
            return;
        }
        LayoutPaint.button(graphics, (AbstractButton) (Object) this, skin, this.alpha);
        ci.cancel();
    }
}
