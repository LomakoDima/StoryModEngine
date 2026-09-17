package com.dimalab.storymodengine.common.capabilities;

import com.dimalab.storymodengine.common.capabilities.discovery.CapabilityDiscovery;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;

public final class CapabilityBootstrap {

    private CapabilityBootstrap() {
    }

    public static void init(IEventBus modEventBus) {
        String modId = ModLoadingContext.get().getContainer().getModId();
        CapabilityDiscovery.run(modId);
        CapabilityLifecycle.registerOnce(modEventBus);
    }
}
