package com.dimalab.storymodengine.client.ui.hud;

import com.dimalab.storymodengine.client.ui.hud.builtin.ClientDialogueHud;
import com.dimalab.storymodengine.common.StoryModEngine;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Forwards the Forge events the HUD layer needs to {@code UiHudHost} and the engine's own HUD state. Kept in Java so
 * Forge's static-listener requirement stays out of the Kotlin objects. The GUI overlays themselves are registered by
 * {@link UiHudOverlayRegistration} on the mod bus.
 */
@Mod.EventBusSubscriber(modid = StoryModEngine.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class UiHudEvents {

    private UiHudEvents() {
    }

    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            UiHudHost.onRenderTickStart();
        } else {
            UiHudHost.renderTop();
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            UiHudHost.onClientTickStart();
        } else {
            ClientDialogueHud.onClientTick();
        }
    }

    /** Ahead of other listeners, so a HUD holding the pointer takes the button before anything acts on it. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onMouseButton(InputEvent.MouseButton.Pre event) {
        if (UiHudHost.onMouseButton(event.getButton(), event.getAction())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onMouseScroll(InputEvent.MouseScrollingEvent event) {
        if (UiHudHost.onScroll(event.getScrollDelta())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRenderOverlay(RenderGuiOverlayEvent.Pre event) {
        if (HudSuppression.shouldCancel(event.getOverlay())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        UiHudHost.onLogout();
    }
}
