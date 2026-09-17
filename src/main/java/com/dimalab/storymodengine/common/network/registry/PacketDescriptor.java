package com.dimalab.storymodengine.common.network.registry;

import com.dimalab.storymodengine.api.network.PacketDirection;
import com.dimalab.storymodengine.common.network.serialization.Serializer;

public record PacketDescriptor<T>(int id, Class<T> type, Serializer<T> serializer, PacketDirection direction) {
}
