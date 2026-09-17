package com.dimalab.storymodengine.common.capabilities.registry;

import com.dimalab.storymodengine.api.capabilities.OwnerKind;
import com.dimalab.storymodengine.api.capabilities.SyncAudience;
import com.dimalab.storymodengine.common.network.serialization.Serializer;
import net.minecraft.resources.ResourceLocation;

import java.util.function.Supplier;

public record CapabilityDescriptor<T>(
        ResourceLocation id,
        Class<T> dataType,
        Supplier<T> factory,
        OwnerKind ownerKind,
        boolean sync,
        SyncAudience audience,
        Serializer<T> serializer
) {
}
