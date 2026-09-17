package com.dimalab.storymodengine.common.network.registry;

import com.dimalab.storymodengine.api.network.PacketDirection;
import com.dimalab.storymodengine.common.network.serialization.PacketSerializer;

import java.util.ArrayList;
import java.util.List;

public final class PacketRegistry {

    private static final int MAX_PACKETS = 256;

    private final List<PacketDescriptor<?>> descriptors = new ArrayList<>();

    public <T> PacketDescriptor<T> register(Class<T> type, PacketDirection direction) {
        if (descriptors.size() >= MAX_PACKETS) {
            throw new IllegalStateException(
                    "Cannot register " + type.getName() + " — this channel already has "
                            + MAX_PACKETS + " packets, the maximum SimpleChannel's single-byte "
                            + "discriminator supports");
        }
        PacketDescriptor<T> descriptor = new PacketDescriptor<>(
                descriptors.size(), type, PacketSerializer.forRecord(type), direction);
        descriptors.add(descriptor);
        return descriptor;
    }

    public List<PacketDescriptor<?>> all() {
        return List.copyOf(descriptors);
    }
}
