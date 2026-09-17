package com.dimalab.storymodengine.common.content;

import java.util.function.Supplier;

public final class ContentHolder<T> implements Supplier<T> {

    private final Supplier<T> factory;
    private volatile Supplier<T> resolved;

    private ContentHolder(Supplier<T> factory) {
        this.factory = factory;
    }

    public static <T> ContentHolder<T> of(Supplier<T> factory) {
        return new ContentHolder<>(factory);
    }

    @Override
    public T get() {
        Supplier<T> current = resolved;
        if (current == null) {
            throw new IllegalStateException(
                    "Content not yet registered — was this field discovered by ContentDiscovery.run(...)?");
        }
        return current.get();
    }

    Supplier<T> factory() {
        return factory;
    }

    void resolve(Supplier<T> resolvedSupplier) {
        this.resolved = resolvedSupplier;
    }
}
