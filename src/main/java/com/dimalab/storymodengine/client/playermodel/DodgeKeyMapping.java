package com.dimalab.storymodengine.client.playermodel;

import com.dimalab.storymodengine.common.StoryModEngine;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = StoryModEngine.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class DodgeKeyMapping {

    public static final KeyMapping DODGE = new KeyMapping(
            "key.storymodengine.dodge", InputConstants.Type.KEYSYM, InputConstants.KEY_LALT, "key.categories.storymodengine");

    private DodgeKeyMapping() {
    }

    @SubscribeEvent
    public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(DODGE);
    }
}
