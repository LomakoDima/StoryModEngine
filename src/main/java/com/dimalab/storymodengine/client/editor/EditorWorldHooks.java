package com.dimalab.storymodengine.client.editor;

import com.dimalab.storymodengine.client.editor.viewport.CameraPreview;
import com.dimalab.storymodengine.client.editor.viewport.EditorCamera;
import com.dimalab.storymodengine.client.editor.viewport.EditorViewport;
import com.dimalab.storymodengine.client.editor.viewport.PropPlacement;
import com.dimalab.storymodengine.client.ui.UiFrameStats;
import com.dimalab.storymodengine.common.StoryModEngine;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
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
            CameraPreview.onRenderTickStart(event.renderTickTime);
            com.dimalab.storymodengine.client.editor.cutscene.CutsceneEditing.INSTANCE.onRenderTick();
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES && EditorViewport.INSTANCE.isOpen() && !CameraPreview.getRendering()) {
            long start = System.nanoTime();
            PropPlacement.INSTANCE.renderGhost(event.getPoseStack(), event.getCamera().getPosition(), event.getPartialTick());
            com.dimalab.storymodengine.client.editor.viewport.NpcOverlay.render(event.getPoseStack(), event.getCamera().getPosition());
            UiFrameStats.INSTANCE.addWorld(System.nanoTime() - start);
        }
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        if (!EditorViewport.INSTANCE.isOpen()) {
            return;
        }
        long start = System.nanoTime();
        EditorViewport.INSTANCE.renderOverlay(event.getGuiGraphics());
        UiFrameStats.INSTANCE.addWorld(System.nanoTime() - start);
    }

    @SubscribeEvent
    public static void onRenderLiving(RenderLivingEvent.Pre<?, ?> event) {
        if (EditorViewport.INSTANCE.isOpen() && !CameraPreview.getRendering() && EditorSceneState.INSTANCE.isHidden(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onComputeFov(ViewportEvent.ComputeFov event) {
        Double fov = CameraPreview.fovOverride();
        if (fov != null) {
            event.setFOV(fov);
        }
    }

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        if (EditorCamera.INSTANCE.getActive()) {
            event.setCanceled(true);
        }
    }
}
