package com.dimalab.storymodengine.common.concurrent;

import com.dimalab.storymodengine.common.event.Subscription;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

public final class StateFlow<T> {

    private final List<Consumer<T>> listeners = new CopyOnWriteArrayList<>();
    private volatile T value;

    public StateFlow(T initial) {
        this.value = Objects.requireNonNull(initial);
    }

    public T value() {
        return value;
    }

    public synchronized Subscription subscribe(Consumer<T> listener) {
        listeners.add(listener);
        listener.accept(value);
        return () -> listeners.remove(listener);
    }

    public synchronized void set(T newValue) {
        Objects.requireNonNull(newValue);
        if (newValue.equals(value)) {
            return;
        }
        value = newValue;
        for (Consumer<T> listener : listeners) {
            listener.accept(newValue);
        }
    }
}
