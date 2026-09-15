package com.dimalab.storymodengine.client.ui.hud;

import com.dimalab.storymodengine.common.StoryModEngine;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Registers the three GUI overlays the HUD layers below {@link UiHudLayer#TOP} draw from, placed in vanilla's order:
 * under everything, over the HUD but under chat, and over everything. The {@code HUD} overlay runs after the health,
 * food and armour rows, so it is also where vanilla's current HUD height is read for the safe area.
 */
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
