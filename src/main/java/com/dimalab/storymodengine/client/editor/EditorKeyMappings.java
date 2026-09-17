package com.dimalab.storymodengine.client.editor;

import com.dimalab.storymodengine.client.dialogue.DialogueContinueKeyMapping;
import com.dimalab.storymodengine.common.StoryModEngine;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.api.distmarker.Dist;
import com.dimalab.storymodengine.client.editor.assets.AssetIndex;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid = StoryModEngine.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class EditorKeyMappings {

    public static final KeyMapping OPEN = new KeyMapping(
            "key.storymodengine.editor", InputConstants.Type.KEYSYM, InputConstants.KEY_F7, DialogueContinueKeyMapping.CATEGORY);

    private EditorKeyMappings() {
    }

    @SubscribeEvent
    public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(OPEN);
    }

    @SubscribeEvent
    public static void onRegisterReloadListeners(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) manager -> {
            AssetIndex.invalidate();
            com.dimalab.storymodengine.client.ui.UiIcons.invalidate();
        });
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        EditorLogBuffer.install();
    }
}
