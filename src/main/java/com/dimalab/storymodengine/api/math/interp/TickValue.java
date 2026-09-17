package com.dimalab.storymodengine.api.math.interp;

public final class TickValue<T> {

    private final Interpolator<T> interpolator;
    private T previous;
    private T current;

    private TickValue(Interpolator<T> interpolator, T initial) {
        this.interpolator = interpolator;
        this.previous = initial;
        this.current = initial;
    }

    public static <T> TickValue<T> of(Interpolator<T> interpolator, T initial) {
        return new TickValue<>(interpolator, initial);
    }

    public void tick(T value) {
        previous = current;
        current = value;
    }

    public void reset(T value) {
        previous = value;
        current = value;
    }

    public T get(float partialTick) {
        return interpolator.interpolate(previous, current, partialTick);
    }

    public T current() {
        return current;
    }

    public T previous() {
        return previous;
    }
}
