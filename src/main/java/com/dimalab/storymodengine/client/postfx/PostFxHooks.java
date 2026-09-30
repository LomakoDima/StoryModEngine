package com.dimalab.storymodengine.client.postfx;

import com.dimalab.storymodengine.common.StoryModEngine;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = StoryModEngine.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class PostFxHooks {

    private PostFxHooks() {
    }

    public static void runWorldPass(float partialTick) {
        PostFxMode mode = PostFxCapabilities.INSTANCE.mode();
        PostFxStack.INSTANCE.collect();
        if (mode == PostFxMode.DISABLED) {
            PostFxStack.INSTANCE.fallbackAll();
            return;
        }
        if (mode != PostFxMode.WORLD_PASS) {
            return;
        }
        apply(partialTick);
    }

    @SubscribeEvent
    public static void onRenderTick(net.minecraftforge.event.TickEvent.RenderTickEvent event) {
        if (event.phase == net.minecraftforge.event.TickEvent.Phase.START) {
            DepthCapture.INSTANCE.beginFrame();
        } else {
            PostFxStack.INSTANCE.probeAfterGui("конец кадра");
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRenderLevelStage(net.minecraftforge.client.event.RenderLevelStageEvent event) {
        if (event.getStage() != net.minecraftforge.client.event.RenderLevelStageEvent.Stage.AFTER_LEVEL
                || com.dimalab.storymodengine.client.editor.viewport.CameraPreview.getRendering()) {
            return;
        }
        DepthCapture.INSTANCE.capture(event.getProjectionMatrix());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRenderGuiPre(RenderGuiEvent.Pre event) {
        if (PostFxCapabilities.INSTANCE.mode() != PostFxMode.AFTER_COMPOSITE) {
            return;
        }
        apply(Minecraft.getInstance().getFrameTime());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRenderGuiPost(RenderGuiEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.options.hideGui) {
            return;
        }
        PostFxFallback.INSTANCE.draw(event.getGuiGraphics());
        PostFxStack.INSTANCE.probeAfterGui("после интерфейса");
    }

    @Mod.EventBusSubscriber(modid = StoryModEngine.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Registration {

        private Registration() {
        }

        @SubscribeEvent
        public static void onRegisterReloadListeners(net.minecraftforge.client.event.RegisterClientReloadListenersEvent event) {
            event.registerReloadListener((net.minecraft.server.packs.resources.ResourceManagerReloadListener) manager -> {
                PostFxChain.Companion.reload();
                PostFxDiscovery.INSTANCE.rescan();
                PostFxPresets.INSTANCE.rescan();
                PostFxPlayer.INSTANCE.install();
                LensFocus.INSTANCE.install();
            });
        }
    }

    private static void apply(float partialTick) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || !PostFxStack.INSTANCE.hasWork()) {
            return;
        }
        PostFxStack.INSTANCE.runOn(minecraft.getMainRenderTarget(), partialTick);
    }
}
