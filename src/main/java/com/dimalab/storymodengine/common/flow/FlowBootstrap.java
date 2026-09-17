package com.dimalab.storymodengine.common.flow;

import com.dimalab.storymodengine.common.flow.discovery.FlowDiscovery;
import com.dimalab.storymodengine.common.flow.integration.FlowTickBridge;
import net.minecraftforge.fml.ModLoadingContext;

public final class FlowBootstrap {

    private FlowBootstrap() {
    }

    public static void init() {
        String modId = ModLoadingContext.get().getContainer().getModId();
        FlowDiscovery.run(modId);
        FlowTickBridge.registerOnce();
    }
}
