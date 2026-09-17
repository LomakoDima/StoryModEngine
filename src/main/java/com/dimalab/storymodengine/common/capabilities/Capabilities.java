package com.dimalab.storymodengine.common.capabilities;

import com.dimalab.storymodengine.common.capabilities.registry.CapabilityDescriptor;
import com.dimalab.storymodengine.common.capabilities.registry.CapabilityRegistry;
import com.dimalab.storymodengine.common.capabilities.storage.CapabilityStorage;
import com.dimalab.storymodengine.common.capabilities.sync.CapabilitySyncPacket;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.common.network.Network;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.common.capabilities.ICapabilityProvider;

public final class Capabilities {

    private Capabilities() {
    }

    public static <T> T get(ICapabilityProvider owner, Class<T> dataType) {
        CapabilityStorage storage = storageOf(owner);
        return storage == null ? null : storage.get(dataType);
    }

    public static void markDirty(ICapabilityProvider owner, Class<?> dataType) {
        if (get(owner, dataType) == null) {
            EngineLog.channel("Capabilities").warn(
                    "markDirty({}) — no such data attached to {}", dataType.getSimpleName(), owner);
        }
    }

    public static <T> T get(ICapabilityProvider owner, CapabilityData<T> handle) {
        return get(owner, handle.descriptor().dataType());
    }

    public static void markDirty(ICapabilityProvider owner, CapabilityData<?> handle) {
        markDirty(owner, handle.descriptor().dataType());
    }

    public static void sync(ICapabilityProvider owner, CapabilityData<?> handle) {
        sync(owner, handle.descriptor().dataType());
    }

    public static void sync(ICapabilityProvider owner, Class<?> dataType) {
        CapabilityDescriptor<?> descriptor = CapabilityRegistry.forType(dataType);
        if (descriptor == null) {
            EngineLog.channel("Capabilities").warn("sync({}) — not a registered @Capability type", dataType.getSimpleName());
            return;
        }
        if (!descriptor.sync()) {
            EngineLog.channel("Capabilities").warn(
                    "sync({}) — not declared @Capability(sync = true)", dataType.getSimpleName());
            return;
        }
        Object value = get(owner, dataType);
        if (value == null) {
            return;
        }
        switch (descriptor.ownerKind()) {
            case ENTITY -> syncEntity(descriptor, (Entity) owner, value);
            case BLOCK_ENTITY, LEVEL -> EngineLog.channel("Capabilities").warn(
                    "sync({}) — {} owners aren't wired to a Network distribution target yet "
                            + "(extension point — see ARCHITECTURE.md)",
                    dataType.getSimpleName(), descriptor.ownerKind());
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> void syncEntity(CapabilityDescriptor<T> descriptor, Entity entity, Object value) {
        byte[] payload = descriptor.serializer().toBytes((T) value);
        CapabilitySyncPacket packet = new CapabilitySyncPacket(descriptor.id(), entity.getId(), payload);

        switch (descriptor.audience()) {
            case OWNER -> {
                if (entity instanceof ServerPlayer player) {
                    Network.sendToPlayer(player, packet);
                }
            }
            case TRACKING -> Network.sendToTracking(entity, packet);
            case AUTO -> {
                if (entity instanceof ServerPlayer player) {
                    Network.sendToPlayer(player, packet);
                } else {
                    Network.sendToTracking(entity, packet);
                }
            }
        }
        EngineLog.channel("Capabilities").debug("Synchronized {} → {}", descriptor.id(), entity);
    }

    private static CapabilityStorage storageOf(ICapabilityProvider owner) {
        return owner.getCapability(CapabilityLifecycle.CAPABILITY).resolve().orElse(null);
    }
}
