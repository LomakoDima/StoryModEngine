package com.dimalab.storymodengine.common.event;

import com.dimalab.storymodengine.common.event.bridge.MinecraftEventBridge;
import com.dimalab.storymodengine.common.event.discovery.EventListenerDiscovery;
import net.minecraftforge.fml.ModLoadingContext;

public final class EventBootstrap {

    private EventBootstrap() {
    }

    public static void init() {
        String modId = ModLoadingContext.get().getContainer().getModId();
        EventListenerDiscovery.run(modId, Events.bus());
        Events.post(new AnnotationProcessorEvent(modId));
        MinecraftEventBridge.registerOnce();
    }
}
