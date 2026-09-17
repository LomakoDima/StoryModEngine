package com.dimalab.storymodengine.common.capabilities;

import com.dimalab.storymodengine.common.capabilities.registry.CapabilityDescriptor;
import net.minecraftforge.common.capabilities.ICapabilityProvider;

import java.util.function.Supplier;

public final class CapabilityData<T> {

    private final Supplier<T> factory;
    private volatile CapabilityDescriptor<T> descriptor;

    private CapabilityData(Supplier<T> factory) {
        this.factory = factory;
    }

    public static <T> CapabilityData<T> of(Supplier<T> factory) {
        return new CapabilityData<>(factory);
    }

    public Supplier<T> factory() {
        return factory;
    }

    public void bind(CapabilityDescriptor<T> descriptor) {
        this.descriptor = descriptor;
    }

    public CapabilityDescriptor<T> descriptor() {
        CapabilityDescriptor<T> resolved = descriptor;
        if (resolved == null) {
            throw new IllegalStateException(
                    "Not yet discovered — was this field found by CapabilityDiscovery.run(...)?");
        }
        return resolved;
    }

    public T get(ICapabilityProvider owner) {
        return Capabilities.get(owner, descriptor().dataType());
    }

    public void sync(ICapabilityProvider owner) {
        Capabilities.sync(owner, descriptor().dataType());
    }

    public void markDirty(ICapabilityProvider owner) {
        Capabilities.markDirty(owner, descriptor().dataType());
    }
}
