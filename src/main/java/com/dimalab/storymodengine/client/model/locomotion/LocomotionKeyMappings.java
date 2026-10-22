package com.dimalab.storymodengine.client.model.locomotion;

import com.dimalab.storymodengine.common.StoryModEngine;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = StoryModEngine.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class LocomotionKeyMappings {

    public static final KeyMapping WALK = new KeyMapping(
            "key.storymodengine.walk", InputConstants.Type.KEYSYM, InputConstants.KEY_CAPSLOCK, "key.categories.storymodengine");

    public static final KeyMapping ROTATION_MODE = new KeyMapping(
            "key.storymodengine.rotation_mode", InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), "key.categories.storymodengine");

    private LocomotionKeyMappings() {
    }

    @SubscribeEvent
    public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(WALK);
        event.register(ROTATION_MODE);
    }
}
