package com.dimalab.storymodengine.common;

import com.dimalab.storymodengine.client.ui.container.UiContainerScreens;
import com.dimalab.storymodengine.common.container.SmeMenus;
import com.dimalab.storymodengine.common.core.EngineBootstrap;
import com.dimalab.storymodengine.common.entity.ModEntities;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(StoryModEngine.MODID)
public class StoryModEngine {

    public static final String MODID = "storymodengine";

    public StoryModEngine() {
        IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();
        EngineBootstrap.init(modEventBus);
        ModEntities.register(modEventBus);
        SmeMenus.register(modEventBus);
        com.dimalab.storymodengine.common.item.ItemRegistration.init(modEventBus);
    }

    @Mod.EventBusSubscriber(modid = MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static class ClientModEvents {

        @SubscribeEvent
        public static void onClientSetup(FMLClientSetupEvent event) {
            event.enqueueWork(UiContainerScreens::registerBuiltins);
            event.enqueueWork(com.dimalab.storymodengine.client.runtime.SmeRuntimeDomains::install);
            com.dimalab.storymodengine.compat.oculus.OculusCompat.init();
        }
    }
}
