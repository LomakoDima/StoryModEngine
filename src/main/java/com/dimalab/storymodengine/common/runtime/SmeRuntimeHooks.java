package com.dimalab.storymodengine.common.runtime;

import com.dimalab.storymodengine.common.StoryModEngine;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = StoryModEngine.MODID)
public final class SmeRuntimeHooks {

    private SmeRuntimeHooks() {
    }

    @SubscribeEvent
    public static void onServerStarting(net.minecraftforge.event.server.ServerStartedEvent event) {
        SmeServerRuntime.INSTANCE.install(event.getServer());
    }

    @SubscribeEvent
    public static void onServerStopping(net.minecraftforge.event.server.ServerStoppingEvent event) {
        SmeServerRuntime.INSTANCE.shutdown();
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            SmeRuntime.INSTANCE.pump(SmeSide.SERVER);
        }
    }

    @Mod.EventBusSubscriber(modid = StoryModEngine.MODID, value = Dist.CLIENT)
    public static final class Client {

        private Client() {
        }

        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase == TickEvent.Phase.END) {
                com.dimalab.storymodengine.client.runtime.SmeRuntimeClient.INSTANCE.pump();
            }
        }
    }
}
