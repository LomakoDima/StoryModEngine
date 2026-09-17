package com.dimalab.storymodengine.client.editor;

import com.dimalab.storymodengine.client.editor.viewport.EditorCamera;
import com.dimalab.storymodengine.client.editor.viewport.EditorViewport;
import com.dimalab.storymodengine.client.editor.viewport.PropPlacement;
import com.dimalab.storymodengine.common.StoryModEngine;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = StoryModEngine.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class EditorWorldHooks {

    private EditorWorldHooks() {
    }

    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            EditorCamera.INSTANCE.onRenderTick();
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES && EditorViewport.INSTANCE.isOpen()) {
            PropPlacement.INSTANCE.renderGhost(event.getPoseStack(), event.getCamera().getPosition(), event.getPartialTick());
        }
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        EditorViewport.INSTANCE.renderOverlay(event.getGuiGraphics());
    }

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        if (EditorCamera.INSTANCE.getActive()) {
            event.setCanceled(true);
        }
    }
}
