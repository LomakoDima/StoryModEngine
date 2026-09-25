package com.dimalab.storymodengine.client.ui;

import com.dimalab.storymodengine.client.dialogue.DialogueContinueKeyMapping;
import com.dimalab.storymodengine.common.StoryModEngine;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.client.settings.KeyModifier;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

public final class UiScaleKeys {

    public static final KeyMapping SCALE_UP = new KeyMapping(
            "key.storymodengine.ui_scale_up", KeyConflictContext.UNIVERSAL, KeyModifier.CONTROL,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_EQUAL, DialogueContinueKeyMapping.CATEGORY);
    public static final KeyMapping SCALE_DOWN = new KeyMapping(
            "key.storymodengine.ui_scale_down", KeyConflictContext.UNIVERSAL, KeyModifier.CONTROL,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_MINUS, DialogueContinueKeyMapping.CATEGORY);
    public static final KeyMapping SCALE_RESET = new KeyMapping(
            "key.storymodengine.ui_scale_reset", KeyConflictContext.UNIVERSAL, KeyModifier.CONTROL,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_0, DialogueContinueKeyMapping.CATEGORY);

    private UiScaleKeys() {
    }

    static boolean handle(int keyCode, int scanCode) {
        InputConstants.Key key = InputConstants.getKey(keyCode, scanCode);
        boolean control = Screen.hasControlDown();
        if (SCALE_UP.isActiveAndMatches(key) || (control && keyCode == GLFW.GLFW_KEY_KP_ADD)) {
            UiScale.increase();
            return true;
        }
        if (SCALE_DOWN.isActiveAndMatches(key) || (control && keyCode == GLFW.GLFW_KEY_KP_SUBTRACT)) {
            UiScale.decrease();
            return true;
        }
        if (SCALE_RESET.isActiveAndMatches(key) || (control && keyCode == GLFW.GLFW_KEY_KP_0)) {
            UiScale.reset();
            return true;
        }
        return false;
    }

    @Mod.EventBusSubscriber(modid = StoryModEngine.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Registration {

        private Registration() {
        }

        @SubscribeEvent
        public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
            event.register(SCALE_UP);
            event.register(SCALE_DOWN);
            event.register(SCALE_RESET);
        }
    }

    @Mod.EventBusSubscriber(modid = StoryModEngine.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
    public static final class Handlers {

        private Handlers() {
        }

        @SubscribeEvent
        public static void onScreenKey(ScreenEvent.KeyPressed.Pre event) {
            if (handle(event.getKeyCode(), event.getScanCode())) {
                event.setCanceled(true);
            }
        }

        @SubscribeEvent
        public static void onKey(InputEvent.Key event) {
            if (event.getAction() != GLFW.GLFW_PRESS || Minecraft.getInstance().screen != null) {
                return;
            }
            handle(event.getKey(), event.getScanCode());
        }
    }
}
