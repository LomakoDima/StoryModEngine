package com.dimalab.storymodengine.common.network.serialization;

import net.minecraft.network.FriendlyByteBuf;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class PacketSerializer {

    private static final Map<Class<?>, Serializer<?>> CACHE = new ConcurrentHashMap<>();

    private PacketSerializer() {
    }

    @SuppressWarnings("unchecked")
    public static <T> Serializer<T> forRecord(Class<T> recordType) {
        Serializer<?> cached = CACHE.get(recordType);
        if (cached != null) {
            return (Serializer<T>) cached;
        }
        Serializer<?> built = build(recordType);
        Serializer<?> existing = CACHE.putIfAbsent(recordType, built);
        return (Serializer<T>) (existing != null ? existing : built);
    }

    private static Serializer<?> build(Class<?> recordType) {
        if (!recordType.isRecord()) {
            throw new IllegalArgumentException(recordType.getName() + " is not a record — "
                    + "@Packet types (and any nested field type without its own registered "
                    + "serializer) must be records, since a record's components are its entire "
                    + "enumerable state");
        }

        RecordComponent[] components = recordType.getRecordComponents();
        int count = components.length;
        Serializer<Object>[] componentSerializers = new Serializer[count];
        MethodHandle[] accessors = new MethodHandle[count];
        Class<?>[] componentTypes = new Class<?>[count];

        MethodHandles.Lookup lookup = MethodHandles.publicLookup();
        try {
            for (int i = 0; i < count; i++) {
                RecordComponent component = components[i];
                componentTypes[i] = component.getType();
                componentSerializers[i] = SerializerRegistry.resolve(component.getGenericType());
                Method accessor = component.getAccessor();
                accessors[i] = lookup.unreflect(accessor);
            }
            Constructor<?> canonical = recordType.getDeclaredConstructor(componentTypes);
            MethodHandle constructor = lookup.unreflectConstructor(canonical);

            return Serializer.of(
                    (Object value, FriendlyByteBuf buf) -> {
                        try {
                            for (int i = 0; i < count; i++) {
                                Object component = accessors[i].invoke(value);
                                componentSerializers[i].write(component, buf);
                            }
                        } catch (Throwable t) {
                            throw new IllegalStateException("Failed to encode " + recordType.getName(), t);
                        }
                    },
                    buf -> {
                        try {
                            Object[] args = new Object[count];
                            for (int i = 0; i < count; i++) {
                                args[i] = componentSerializers[i].read(buf);
                            }
                            return constructor.invokeWithArguments(args);
                        } catch (Throwable t) {
                            throw new IllegalStateException("Failed to decode " + recordType.getName(), t);
                        }
                    });
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot build a serializer for record " + recordType.getName(), e);
        }
    }
}
