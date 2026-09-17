package com.dimalab.storymodengine.api.math.interp;

@FunctionalInterface
public interface Interpolator<T> {

    T interpolate(T start, T end, float t);

    default T interpolate(T start, T end, float t, T dest) {
        return interpolate(start, end, t);
    }

    default Interpolator<T> eased(Easing easing) {
        Interpolator<T> self = this;
        return new Interpolator<T>() {
            @Override
            public T interpolate(T start, T end, float t) {
                return self.interpolate(start, end, easing.apply(t));
            }

            @Override
            public T interpolate(T start, T end, float t, T dest) {
                return self.interpolate(start, end, easing.apply(t), dest);
            }
        };
    }
}
