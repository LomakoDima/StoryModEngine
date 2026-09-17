package com.dimalab.storymodengine.common.capabilities.storage;

import com.dimalab.storymodengine.common.capabilities.CapabilityLifecycle;
import com.dimalab.storymodengine.api.capabilities.OwnerKind;
import com.dimalab.storymodengine.common.capabilities.registry.CapabilityDescriptor;
import com.dimalab.storymodengine.common.capabilities.registry.CapabilityRegistry;
import com.dimalab.storymodengine.common.logging.EngineLog;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;
import net.minecraftforge.common.util.LazyOptional;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;

public final class CapabilityStorage implements ICapabilitySerializable<CompoundTag> {

    private final OwnerKind ownerKind;
    private final Map<Class<?>, Object> instances = new LinkedHashMap<>();
    private LazyOptional<CapabilityStorage> self = LazyOptional.of(() -> this);

    public CapabilityStorage(OwnerKind ownerKind) {
        this.ownerKind = ownerKind;
        for (CapabilityDescriptor<?> descriptor : CapabilityRegistry.forOwner(ownerKind)) {
            instances.put(descriptor.dataType(), descriptor.factory().get());
        }
    }

    public OwnerKind ownerKind() {
        return ownerKind;
    }

    @SuppressWarnings("unchecked")
    public <T> T get(Class<T> dataType) {
        return (T) instances.get(dataType);
    }

    public <T> void set(Class<T> dataType, T value) {
        instances.put(dataType, value);
    }

    public void copyFrom(CapabilityStorage other) {
        instances.putAll(other.instances);
    }

    public void invalidate() {
        self.invalidate();
    }

    @Override
    @NotNull
    public <T> LazyOptional<T> getCapability(net.minecraftforge.common.capabilities.@NotNull Capability<T> cap, @Nullable Direction side) {
        if (!self.isPresent()) {
            self = LazyOptional.of(() -> this);
        }
        return CapabilityLifecycle.CAPABILITY.orEmpty(cap, self);
    }

    @Override
    public CompoundTag serializeNBT() {
        CompoundTag root = new CompoundTag();
        for (CapabilityDescriptor<?> descriptor : CapabilityRegistry.forOwner(ownerKind)) {
            Object value = instances.get(descriptor.dataType());
            if (value == null) {
                continue;
            }
            try {
                root.putByteArray(descriptor.id().toString(), encode(descriptor, value));
            } catch (Exception e) {
                EngineLog.channel("Capabilities").error(
                        "Failed to serialize {} to NBT: {}", descriptor.id(), e.toString());
            }
        }
        return root;
    }

    @Override
    public void deserializeNBT(CompoundTag nbt) {
        for (CapabilityDescriptor<?> descriptor : CapabilityRegistry.forOwner(ownerKind)) {
            String key = descriptor.id().toString();
            if (!nbt.contains(key)) {
                continue;
            }
            try {
                instances.put(descriptor.dataType(), descriptor.serializer().fromBytes(nbt.getByteArray(key)));
                EngineLog.channel("Capabilities").trace("Loaded {}", descriptor.id());
            } catch (Exception e) {
                EngineLog.channel("Capabilities").error(
                        "Failed to deserialize {}, keeping default value: {}", descriptor.id(), e.toString());
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> byte[] encode(CapabilityDescriptor<T> descriptor, Object value) {
        return descriptor.serializer().toBytes((T) value);
    }
}
