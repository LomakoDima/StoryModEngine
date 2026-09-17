package com.dimalab.storymodengine.common.concurrent.integration;

import com.dimalab.storymodengine.common.concurrent.schedule.TickScheduler;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.concurrent.atomic.AtomicBoolean;

public final class ConcurrencyTickBridge {

    private static final AtomicBoolean REGISTERED = new AtomicBoolean(false);

    private ConcurrencyTickBridge() {
    }

    public static void registerOnce() {
        if (REGISTERED.compareAndSet(false, true)) {
            MinecraftForge.EVENT_BUS.register(ConcurrencyTickBridge.class);
        }
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            FlowResumeQueue.drain();
            TickScheduler.tick();
        }
    }
}
