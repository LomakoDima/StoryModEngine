package com.dimalab.storymodengine.client.editor.gizmo;

import com.dimalab.storymodengine.common.StoryModEngine;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Forwards the Forge events the transform gizmo needs to {@code PropGizmo}. Kept in Java so Forge's static-listener
 * requirement stays out of the Kotlin object.
 */
@Mod.EventBusSubscriber(modid = StoryModEngine.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class GizmoEventHooks {

    private GizmoEventHooks() {
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            PropGizmo.INSTANCE.onClientTick();
        }
    }

    /** After this frame's packets and ticks, before the world draws — so the dragged prop is drawn where the gizmo holds it. */
    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            PropGizmo.INSTANCE.onRenderTickStart();
        }
    }

    /**
     * The camera as the world was just drawn with it — what the overlay projects through a moment later. AFTER_WEATHER is
     * the last stage handed LevelRenderer's camera-rotation stack; AFTER_LEVEL is handed GameRenderer's projection stack
     * as its pose instead, which would apply the projection twice.
     */
    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_WEATHER) {
            PropGizmo.INSTANCE.captureCamera(event.getPoseStack().last().pose(), event.getProjectionMatrix(), event.getCamera().getPosition());
        }
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        PropGizmo.INSTANCE.renderOverlay(event.getGuiGraphics());
    }

    /** No crosshair while the free mouse cursor is the pointer. */
    @SubscribeEvent
    public static void onRenderGuiOverlay(RenderGuiOverlayEvent.Pre event) {
        if (event.getOverlay().id().equals(VanillaGuiOverlay.CROSSHAIR.id()) && PropGizmo.INSTANCE.hidesCrosshair()) {
            event.setCanceled(true);
        }
    }

    /** Cancelled before vanilla sees the button, so the gizmo's clicks never swing the hand, break a block or recapture the mouse. */
    @SubscribeEvent
    public static void onMouseButton(InputEvent.MouseButton.Pre event) {
        if (PropGizmo.INSTANCE.onMouseButton(event.getButton(), event.getAction())) {
            event.setCanceled(true);
        }
    }
}
