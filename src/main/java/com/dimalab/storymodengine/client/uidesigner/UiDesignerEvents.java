package com.dimalab.storymodengine.client.uidesigner;

import com.dimalab.storymodengine.client.dialogue.DialogueContinueKeyMapping;
import com.dimalab.storymodengine.client.uidesigner.designer.UiDesigner;
import com.dimalab.storymodengine.client.uidesigner.model.UiLayouts;
import com.dimalab.storymodengine.client.uidesigner.runtime.HudCustomLayer;
import com.dimalab.storymodengine.client.uidesigner.runtime.HudLayoutRuntime;
import com.dimalab.storymodengine.client.uidesigner.runtime.ScreenLayoutRuntime;
import com.dimalab.storymodengine.common.StoryModEngine;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

public final class UiDesignerEvents {

    public static final KeyMapping OPEN = new KeyMapping(
            "key.storymodengine.ui_designer", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F8, DialogueContinueKeyMapping.CATEGORY);

    private UiDesignerEvents() {
    }

    @Mod.EventBusSubscriber(modid = StoryModEngine.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Registration {

        private Registration() {
        }

        @SubscribeEvent
        public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
            event.register(OPEN);
        }

        @SubscribeEvent
        public static void onRegisterReloadListeners(RegisterClientReloadListenersEvent event) {
            event.registerReloadListener((ResourceManagerReloadListener) UiLayouts::reload);
        }
    }

    @Mod.EventBusSubscriber(modid = StoryModEngine.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
    public static final class Handlers {

        private Handlers() {
        }

        @SubscribeEvent
        public static void onInit(ScreenEvent.Init.Post event) {
            ScreenLayoutRuntime.onInit(event.getScreen());
        }

        @SubscribeEvent
        public static void onClosing(ScreenEvent.Closing event) {
            if (!UiDesigner.isDesignerTarget(event.getScreen())) {
                ScreenLayoutRuntime.dispose(event.getScreen());
            }
        }

        @SubscribeEvent
        public static void onBackground(ScreenEvent.BackgroundRendered event) {
            ScreenLayoutRuntime.renderBackgroundLayer(event.getScreen(), event.getGuiGraphics(), -10000, -10000);
        }

        @SubscribeEvent
        public static void onRender(ScreenEvent.Render.Post event) {
            ScreenLayoutRuntime.renderForeground(event.getScreen(), event.getGuiGraphics(), event.getMouseX(), event.getMouseY());
        }

        @SubscribeEvent
        public static void onMousePressed(ScreenEvent.MouseButtonPressed.Pre event) {
            if (ScreenLayoutRuntime.mouseClicked(event.getScreen(), event.getMouseX(), event.getMouseY(), event.getButton())) {
                event.setCanceled(true);
            }
        }

        @SubscribeEvent
        public static void onMouseReleased(ScreenEvent.MouseButtonReleased.Pre event) {
            if (ScreenLayoutRuntime.mouseReleased(event.getScreen(), event.getMouseX(), event.getMouseY(), event.getButton())) {
                event.setCanceled(true);
            }
        }

        @SubscribeEvent
        public static void onMouseDragged(ScreenEvent.MouseDragged.Pre event) {
            if (ScreenLayoutRuntime.mouseDragged(event.getScreen(), event.getMouseX(), event.getMouseY(), event.getMouseButton())) {
                event.setCanceled(true);
            }
        }

        @SubscribeEvent
        public static void onMouseScrolled(ScreenEvent.MouseScrolled.Pre event) {
            if (ScreenLayoutRuntime.mouseScrolled(event.getScreen(), event.getMouseX(), event.getMouseY(), event.getScrollDelta())) {
                event.setCanceled(true);
            }
        }

        @SubscribeEvent
        public static void onScreenKey(ScreenEvent.KeyPressed.Pre event) {
            if (OPEN.isActiveAndMatches(InputConstants.getKey(event.getKeyCode(), event.getScanCode()))
                    && !UiDesigner.isDesigner(event.getScreen())) {
                UiDesigner.open(event.getScreen());
                event.setCanceled(true);
            }
        }

        @SubscribeEvent
        public static void onKey(InputEvent.Key event) {
            Minecraft minecraft = Minecraft.getInstance();
            if (event.getAction() != GLFW.GLFW_PRESS || minecraft.screen != null || minecraft.level == null) {
                return;
            }
            if (OPEN.isActiveAndMatches(InputConstants.getKey(event.getKey(), event.getScanCode()))) {
                UiDesigner.open(null);
            }
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public static void onOverlayPre(RenderGuiOverlayEvent.Pre event) {
            if (HudLayoutRuntime.pre(event.getOverlay().id().toString(), event.getGuiGraphics(),
                    event.getWindow().getGuiScaledWidth(), event.getWindow().getGuiScaledHeight())) {
                event.setCanceled(true);
            }
        }

        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public static void onOverlayPost(RenderGuiOverlayEvent.Post event) {
            HudLayoutRuntime.post(event.getOverlay().id().toString(), event.getGuiGraphics());
        }

        @SubscribeEvent
        public static void onGuiPost(RenderGuiEvent.Post event) {
            HudCustomLayer.render(event.getGuiGraphics());
        }
    }
}
