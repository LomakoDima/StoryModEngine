package com.dimalab.storymodengine.common.capabilities.registry;

import com.dimalab.storymodengine.api.capabilities.OwnerKind;
import net.minecraft.resources.ResourceLocation;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

public final class CapabilityRegistry {

    private static final List<CapabilityDescriptor<?>> ALL = new CopyOnWriteArrayList<>();
    private static final Map<Class<?>, CapabilityDescriptor<?>> BY_TYPE = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, CapabilityDescriptor<?>> BY_ID = new ConcurrentHashMap<>();
    private static final Map<OwnerKind, List<CapabilityDescriptor<?>>> BY_OWNER = new ConcurrentHashMap<>();

    private CapabilityRegistry() {
    }

    public static synchronized void register(CapabilityDescriptor<?> descriptor) {
        ALL.add(descriptor);
        BY_TYPE.put(descriptor.dataType(), descriptor);
        BY_ID.put(descriptor.id(), descriptor);
        BY_OWNER.computeIfAbsent(descriptor.ownerKind(), k -> new CopyOnWriteArrayList<>()).add(descriptor);
    }

    public static List<CapabilityDescriptor<?>> all() {
        return Collections.unmodifiableList(ALL);
    }

    public static List<CapabilityDescriptor<?>> forOwner(OwnerKind kind) {
        return BY_OWNER.getOrDefault(kind, List.of());
    }

    @SuppressWarnings("unchecked")
    public static <T> CapabilityDescriptor<T> forType(Class<T> dataType) {
        return (CapabilityDescriptor<T>) BY_TYPE.get(dataType);
    }

    public static CapabilityDescriptor<?> byId(ResourceLocation id) {
        return BY_ID.get(id);
    }

    public static boolean isEmpty() {
        return ALL.isEmpty();
    }
}
