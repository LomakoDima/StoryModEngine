package com.dimalab.storymodengine.common.trigger;

import com.dimalab.storymodengine.common.trigger.discovery.TriggerDiscovery;
import com.dimalab.storymodengine.common.trigger.integration.TriggerTickBridge;
import net.minecraftforge.fml.ModLoadingContext;

public final class TriggerBootstrap {

    private TriggerBootstrap() {
    }

    public static void init() {
        String modId = ModLoadingContext.get().getContainer().getModId();
        TriggerDiscovery.run(modId);
        TriggerTickBridge.registerOnce();
    }
}
