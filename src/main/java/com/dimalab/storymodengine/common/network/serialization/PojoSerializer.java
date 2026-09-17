package com.dimalab.storymodengine.common.network.serialization;

import net.minecraft.network.FriendlyByteBuf;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class PojoSerializer {

    private static final Map<Class<?>, Serializer<?>> CACHE = new ConcurrentHashMap<>();

    private PojoSerializer() {
    }

    @SuppressWarnings("unchecked")
    public static <T> Serializer<T> forClass(Class<T> type) {
        Serializer<?> cached = CACHE.get(type);
        if (cached != null) {
            return (Serializer<T>) cached;
        }
        Serializer<?> built = build(type);
        Serializer<?> existing = CACHE.putIfAbsent(type, built);
        return (Serializer<T>) (existing != null ? existing : built);
    }

    public static boolean supports(Class<?> type) {
        if (type.isRecord() || type.isInterface() || type.isEnum() || type.isArray() || Modifier.isAbstract(type.getModifiers())) {
            return false;
        }
        try {
            type.getConstructor();
            return true;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    private static Serializer<?> build(Class<?> type) {
        List<Field> fields = new ArrayList<>();
        for (Field field : type.getFields()) {
            int modifiers = field.getModifiers();
            if (!Modifier.isStatic(modifiers) && !Modifier.isFinal(modifiers)) {
                fields.add(field);
            }
        }

        int count = fields.size();
        Serializer<Object>[] fieldSerializers = new Serializer[count];
        MethodHandle[] getters = new MethodHandle[count];
        MethodHandle[] setters = new MethodHandle[count];

        MethodHandles.Lookup lookup = MethodHandles.publicLookup();
        try {
            for (int i = 0; i < count; i++) {
                Field field = fields.get(i);
                fieldSerializers[i] = SerializerRegistry.resolve(field.getGenericType());
                getters[i] = lookup.unreflectGetter(field);
                setters[i] = lookup.unreflectSetter(field);
            }
            Constructor<?> noArgs = type.getConstructor();
            MethodHandle constructor = lookup.unreflectConstructor(noArgs);

            return Serializer.of(
                    (Object value, FriendlyByteBuf buf) -> {
                        try {
                            for (int i = 0; i < count; i++) {
                                Object fieldValue = getters[i].invoke(value);
                                fieldSerializers[i].write(fieldValue, buf);
                            }
                        } catch (Throwable t) {
                            throw new IllegalStateException("Failed to encode " + type.getName(), t);
                        }
                    },
                    buf -> {
                        try {
                            Object instance = constructor.invoke();
                            for (int i = 0; i < count; i++) {
                                Object fieldValue = fieldSerializers[i].read(buf);
                                setters[i].invoke(instance, fieldValue);
                            }
                            return instance;
                        } catch (Throwable t) {
                            throw new IllegalStateException("Failed to decode " + type.getName(), t);
                        }
                    });
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot build a serializer for " + type.getName()
                    + " — needs a public no-arg constructor and only public, non-final instance fields", e);
        }
    }
}
