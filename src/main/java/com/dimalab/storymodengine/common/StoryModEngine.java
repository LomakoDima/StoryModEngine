package com.dimalab.storymodengine.common;

import com.dimalab.storymodengine.client.ui.container.UiContainerScreens;
import com.dimalab.storymodengine.common.container.SmeMenus;
import com.dimalab.storymodengine.common.core.EngineBootstrap;
import com.dimalab.storymodengine.common.core.EventBusSubscriberBootstrap;
import com.dimalab.storymodengine.common.entity.ModEntities;
import com.dimalab.storymodengine.common.model.block.ModelBlocks;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;
import thedarkcolour.kotlinforforge.KotlinModLoadingContext;

@Mod(StoryModEngine.MODID)
public class StoryModEngine {

    public static final String MODID = "storymodengine";

    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);

    public static final RegistryObject<CreativeModeTab> EXAMPLE_TAB = CREATIVE_MODE_TABS.register("example_tab", () -> CreativeModeTab.builder()
            .withTabsBefore(CreativeModeTabs.COMBAT)
            .icon(() -> ModItems.BISMUTH.get().getDefaultInstance())
            .displayItems((parameters, output) -> {
                output.accept(ModItems.BISMUTH.get());
                output.accept(ModItems.BISMUTH_BLOCK.get());
            })
            .build());

    public StoryModEngine() {
        IEventBus modEventBus = KotlinModLoadingContext.Companion.get().getKEventBus();
        EventBusSubscriberBootstrap.inject(MODID, modEventBus, StoryModEngine.class.getClassLoader());
        EngineBootstrap.init(modEventBus);
        CREATIVE_MODE_TABS.register(modEventBus);
        ModEntities.register(modEventBus);
        ModelBlocks.register(modEventBus);
        SmeMenus.register(modEventBus);
        com.dimalab.storymodengine.common.item.ItemRegistration.init(modEventBus);
    }

    @Mod.EventBusSubscriber(modid = MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static class ClientModEvents {

        @SubscribeEvent
        public static void onClientSetup(FMLClientSetupEvent event) {
            event.enqueueWork(UiContainerScreens::registerBuiltins);
            event.enqueueWork(com.dimalab.storymodengine.client.runtime.SmeRuntimeDomains::install);
        }
    }
}
