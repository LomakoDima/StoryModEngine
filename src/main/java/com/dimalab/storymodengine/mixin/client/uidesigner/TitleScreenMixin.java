package com.dimalab.storymodengine.mixin.client.uidesigner;

import com.dimalab.storymodengine.client.uidesigner.model.UiLayout;
import com.dimalab.storymodengine.client.uidesigner.runtime.LayoutPaint;
import com.dimalab.storymodengine.client.uidesigner.runtime.ScreenLayoutRuntime;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.LogoRenderer;
import net.minecraft.client.gui.components.SplashRenderer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.renderer.PanoramaRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin extends Screen {

    @Unique
    private GuiGraphics storymodengine$graphics;
    @Unique
    private int storymodengine$mouseX;
    @Unique
    private int storymodengine$mouseY;

    private TitleScreenMixin(Component title) {
        super(title);
    }

    @Inject(method = "render", at = @At("HEAD"))
    private void storymodengine$captureGraphics(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        this.storymodengine$graphics = graphics;
        this.storymodengine$mouseX = mouseX;
        this.storymodengine$mouseY = mouseY;
    }

    @Redirect(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/PanoramaRenderer;render(FF)V"))
    private void storymodengine$panorama(PanoramaRenderer panorama, float partialTick, float alpha) {
        UiLayout layout = ScreenLayoutRuntime.layoutOf(this);
        GuiGraphics graphics = this.storymodengine$graphics;
        if (layout != null && layout.getBackground().getEnabled() && graphics != null) {
            LayoutPaint.INSTANCE.background(graphics, layout.getBackground(), this.width, this.height);
        } else {
            panorama.render(partialTick, alpha);
        }
    }

    @Redirect(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;blit(Lnet/minecraft/resources/ResourceLocation;IIIIFFIIII)V", ordinal = 0))
    private void storymodengine$panoramaOverlay(GuiGraphics graphics, ResourceLocation texture, int x, int y, int width, int height, float u, float v, int uWidth, int vHeight, int textureWidth, int textureHeight) {
        UiLayout layout = ScreenLayoutRuntime.layoutOf(this);
        boolean hidden = layout != null && (layout.getHidePanoramaOverlay() || layout.getBackground().getEnabled());
        if (!hidden) {
            graphics.blit(texture, x, y, width, height, u, v, uWidth, vHeight, textureWidth, textureHeight);
        }
        ScreenLayoutRuntime.renderBackgroundLayer(this, graphics, this.storymodengine$mouseX, this.storymodengine$mouseY);
    }

    @Redirect(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/LogoRenderer;renderLogo(Lnet/minecraft/client/gui/GuiGraphics;IF)V"))
    private void storymodengine$logo(LogoRenderer renderer, GuiGraphics graphics, int screenWidth, float alpha) {
        UiLayout layout = ScreenLayoutRuntime.layoutOf(this);
        if (layout == null) {
            renderer.renderLogo(graphics, screenWidth, alpha);
            return;
        }
        if (layout.getHideLogo()) {
            return;
        }
        String logo = layout.getLogo();
        if (logo != null && !logo.isBlank()) {
            int tint = (Math.round(alpha * 255f) << 24) | 0xFFFFFF;
            LayoutPaint.INSTANCE.image(graphics, logo, screenWidth / 2 - 128, 30, 256, 44, com.dimalab.storymodengine.client.uidesigner.model.ImageFit.STRETCH, tint);
            return;
        }
        renderer.renderLogo(graphics, screenWidth, alpha);
    }

    @Redirect(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/SplashRenderer;render(Lnet/minecraft/client/gui/GuiGraphics;ILnet/minecraft/client/gui/Font;I)V"))
    private void storymodengine$splash(SplashRenderer splash, GuiGraphics graphics, int screenWidth, Font font, int color) {
        UiLayout layout = ScreenLayoutRuntime.layoutOf(this);
        if (layout != null && layout.getHideSplash()) {
            return;
        }
        splash.render(graphics, screenWidth, font, color);
    }
}
