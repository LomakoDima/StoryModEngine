package com.dimalab.storymodengine.common.content;

import net.minecraftforge.registries.RegistryObject;

import java.util.function.Supplier;

public interface ExpansionContext<T> {

    String modId();

    String id();

    Supplier<T> primary();

    <C> RegistryObject<C> register(Class<C> type, String id, Supplier<C> factory);
}
