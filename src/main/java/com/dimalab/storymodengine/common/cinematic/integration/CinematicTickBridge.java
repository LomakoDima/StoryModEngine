package com.dimalab.storymodengine.common.cinematic.integration;

import com.dimalab.storymodengine.common.cinematic.CinematicManager;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.concurrent.atomic.AtomicBoolean;

public final class CinematicTickBridge {

    private static final AtomicBoolean REGISTERED = new AtomicBoolean(false);

    private CinematicTickBridge() {
    }

    public static void registerOnce() {
        if (REGISTERED.compareAndSet(false, true)) {
            MinecraftForge.EVENT_BUS.register(CinematicTickBridge.class);
        }
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            CinematicManager.tick();
        }
    }
}
