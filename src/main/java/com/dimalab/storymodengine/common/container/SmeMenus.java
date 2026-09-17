package com.dimalab.storymodengine.common.container;

import com.dimalab.storymodengine.common.StoryModEngine;
import net.minecraft.world.inventory.MenuType;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class SmeMenus {

    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(ForgeRegistries.MENU_TYPES, StoryModEngine.MODID);

    public static final RegistryObject<MenuType<SmeContainerMenu>> CONTAINER =
            MENUS.register("container", () -> IForgeMenuType.create(SmeContainerMenu::fromNetwork));

    public static final RegistryObject<MenuType<SmeTradeMenu>> TRADE =
            MENUS.register("trade", () -> IForgeMenuType.create(SmeTradeMenu::fromNetwork));

    private SmeMenus() {
    }

    public static void register(IEventBus modEventBus) {
        MENUS.register(modEventBus);
    }
}
