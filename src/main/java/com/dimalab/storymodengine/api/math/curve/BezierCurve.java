package com.dimalab.storymodengine.api.math.curve;

import com.dimalab.storymodengine.api.math.interp.Interpolator;

import java.util.List;

public final class BezierCurve<T> implements Curve<T> {

    private final List<T> controlPoints;
    private final Interpolator<T> interpolator;

    private BezierCurve(List<T> controlPoints, Interpolator<T> interpolator) {
        if (controlPoints.size() < 2) {
            throw new IllegalArgumentException("A Bezier curve needs at least 2 control points, got " + controlPoints.size());
        }
        this.controlPoints = List.copyOf(controlPoints);
        this.interpolator = interpolator;
    }

    public static <T> BezierCurve<T> of(Interpolator<T> interpolator, List<T> controlPoints) {
        return new BezierCurve<>(controlPoints, interpolator);
    }

    @SafeVarargs
    public static <T> BezierCurve<T> of(Interpolator<T> interpolator, T... controlPoints) {
        return of(interpolator, List.of(controlPoints));
    }

    public List<T> controlPoints() {
        return controlPoints;
    }

    @Override
    @SuppressWarnings("unchecked")
    public T sample(float t) {
        Object[] work = controlPoints.toArray();
        for (int remaining = work.length - 1; remaining > 0; remaining--) {
            for (int i = 0; i < remaining; i++) {
                work[i] = interpolator.interpolate((T) work[i], (T) work[i + 1], t);
            }
        }
        return (T) work[0];
    }
}
