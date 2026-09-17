package com.dimalab.storymodengine.common.entity.data;

import com.dimalab.storymodengine.common.network.serialization.Serializer;
import com.dimalab.storymodengine.common.network.serialization.SerializerRegistry;
import net.minecraft.nbt.CompoundTag;

public final class EntityDataSerializers {

    private EntityDataSerializers() {
    }

    public static void registerSerializer() {
        SerializerRegistry.register(CompoundTag.class, Serializer.of(
                (CompoundTag value, net.minecraft.network.FriendlyByteBuf buf) -> buf.writeNbt(value),
                buf -> {
                    CompoundTag tag = buf.readNbt();
                    return tag != null ? tag : new CompoundTag();
                }));
    }
}
