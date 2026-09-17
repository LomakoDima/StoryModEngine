package com.dimalab.storymodengine.common.content;

import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.IForgeRegistry;

@FunctionalInterface
public interface ContentRegistryBinding<T> {

    DeferredRegister<T> createRegister(String modId);

    static <T> ContentRegistryBinding<T> forgeRegistry(IForgeRegistry<T> registry) {
        return modId -> DeferredRegister.create(registry, modId);
    }

    static <T> ContentRegistryBinding<T> vanillaRegistry(ResourceKey<? extends Registry<T>> key) {
        return modId -> DeferredRegister.create(key, modId);
    }
}
