package com.dimalab.storymodengine.common.item;

import com.dimalab.storymodengine.common.logging.EngineLog;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegisterEvent;

import java.util.LinkedHashMap;
import java.util.Map;

public final class ItemRegistration {

    private static Map<ResourceLocation, ItemDefinition> startup = Map.of();

    private ItemRegistration() {
    }

    public static void init(IEventBus modEventBus) {
        startup = new LinkedHashMap<>(ItemDefinitionLoader.loadAtStartup());
        ItemDefinitions.replaceAll(startup.values());
        EngineLog.channel("Items").info("Предметов проекта найдено: {}", startup.size());
        modEventBus.addListener(ItemRegistration::onRegister);
    }

    private static void onRegister(RegisterEvent event) {
        event.register(ForgeRegistries.Keys.ITEMS, helper -> {
            for (ItemDefinition definition : startup.values()) {
                try {
                    helper.register(definition.id(), create(definition));
                    ItemDefinitions.markRegistered(definition.id(), definition.kind());
                } catch (Exception e) {
                    EngineLog.channel("Items").error("Не удалось зарегистрировать предмет " + definition.id(), e);
                }
            }
        });
    }

    private static Item create(ItemDefinition definition) {
        return definition.isArmor() ? new SmeArmorItem(definition) : new SmeItem(definition);
    }
}
