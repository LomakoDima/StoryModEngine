package com.dimalab.storymodengine.api.math.curve;

import java.util.ArrayList;
import java.util.List;

@FunctionalInterface
public interface Curve<T> {

    T sample(float t);

    default List<T> sample(int steps) {
        List<T> result = new ArrayList<>(steps + 1);
        for (int i = 0; i <= steps; i++) {
            result.add(sample((float) i / steps));
        }
        return result;
    }
}
