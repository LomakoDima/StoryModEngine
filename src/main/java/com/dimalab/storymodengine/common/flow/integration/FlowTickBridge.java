package com.dimalab.storymodengine.common.flow.integration;

import com.dimalab.storymodengine.common.flow.FlowManager;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.concurrent.atomic.AtomicBoolean;

public final class FlowTickBridge {

    private static final AtomicBoolean REGISTERED = new AtomicBoolean(false);

    private FlowTickBridge() {
    }

    public static void registerOnce() {
        if (REGISTERED.compareAndSet(false, true)) {
            MinecraftForge.EVENT_BUS.register(FlowTickBridge.class);
        }
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            FlowManager.tick();
        }
    }
}
