package com.dimalab.storymodengine.client.dialogue;

import com.dimalab.storymodengine.common.StoryModEngine;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = StoryModEngine.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class DialogueContinueKeyMapping {

    public static final String CATEGORY = "key.categories.storymodengine";

    public static final KeyMapping CONTINUE = new KeyMapping(
            "key.storymodengine.dialogue_continue", InputConstants.Type.KEYSYM, InputConstants.KEY_G, CATEGORY);

    private DialogueContinueKeyMapping() {
    }

    @SubscribeEvent
    public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(CONTINUE);
    }
}
