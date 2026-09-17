package com.dimalab.storymodengine.common.cinematic.json;

import com.dimalab.storymodengine.common.StoryModEngine;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = StoryModEngine.MODID)
public final class CinematicJsonBootstrap {

    private CinematicJsonBootstrap() {
    }

    @SubscribeEvent
    public static void onAddReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new CutsceneJsonLoader());
    }
}
