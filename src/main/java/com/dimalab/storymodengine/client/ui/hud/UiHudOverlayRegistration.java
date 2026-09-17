package com.dimalab.storymodengine.client.ui.hud;

import com.dimalab.storymodengine.common.StoryModEngine;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = StoryModEngine.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class UiHudOverlayRegistration {

    private UiHudOverlayRegistration() {
    }

    @SubscribeEvent
    public static void onRegisterOverlays(RegisterGuiOverlaysEvent event) {
        event.registerBelowAll(HudSuppression.OVERLAY_PREFIX + "_below",
                (gui, graphics, partialTick, width, height) -> UiHudHost.renderLayer(UiHudLayer.BELOW_HUD, graphics));
        event.registerBelow(VanillaGuiOverlay.CHAT_PANEL.id(), HudSuppression.OVERLAY_PREFIX,
                (gui, graphics, partialTick, width, height) -> {
                    UiHudHost.updateSafeArea(gui.leftHeight, gui.rightHeight, width, height);
                    UiHudHost.renderLayer(UiHudLayer.HUD, graphics);
                });
        event.registerAboveAll(HudSuppression.OVERLAY_PREFIX + "_above",
                (gui, graphics, partialTick, width, height) -> UiHudHost.renderLayer(UiHudLayer.ABOVE_HUD, graphics));
    }
}
