package com.dimalab.storymodengine.common.cinematic;

import com.dimalab.storymodengine.common.cinematic.discovery.CutsceneDiscovery;
import com.dimalab.storymodengine.common.cinematic.integration.CinematicTickBridge;
import net.minecraftforge.fml.ModLoadingContext;

public final class CinematicBootstrap {

    private CinematicBootstrap() {
    }

    public static void init() {
        String modId = ModLoadingContext.get().getContainer().getModId();
        CutsceneDiscovery.run(modId);
        CinematicTickBridge.registerOnce();
    }
}
