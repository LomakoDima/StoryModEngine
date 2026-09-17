package com.dimalab.storymodengine.api.math.curve;

import com.dimalab.storymodengine.api.math.interp.Interpolator;

import java.util.List;

public final class CatmullRomSpline<T> implements Curve<T> {

    private static final float MIN_KNOT_SPAN = 1e-4f;

    private final List<T> points;
    private final Interpolator<T> interpolator;
    private final float alpha;
    private final DistanceMetric<T> distanceMetric;

    private CatmullRomSpline(List<T> points, Interpolator<T> interpolator, float alpha, DistanceMetric<T> distanceMetric) {
        if (points.size() < 2) {
            throw new IllegalArgumentException("A Catmull-Rom spline needs at least 2 control points, got " + points.size());
        }
        this.points = List.copyOf(points);
        this.interpolator = interpolator;
        this.alpha = alpha;
        this.distanceMetric = distanceMetric;
    }

    public static <T> CatmullRomSpline<T> uniform(Interpolator<T> interpolator, List<T> points) {
        return new CatmullRomSpline<>(points, interpolator, 0f, null);
    }

    @SafeVarargs
    public static <T> CatmullRomSpline<T> uniform(Interpolator<T> interpolator, T... points) {
        return uniform(interpolator, List.of(points));
    }

    public static <T> CatmullRomSpline<T> centripetal(Interpolator<T> interpolator, DistanceMetric<T> distanceMetric, List<T> points) {
        return new CatmullRomSpline<>(points, interpolator, 0.5f, distanceMetric);
    }

    public static <T> CatmullRomSpline<T> chordal(Interpolator<T> interpolator, DistanceMetric<T> distanceMetric, List<T> points) {
        return new CatmullRomSpline<>(points, interpolator, 1f, distanceMetric);
    }

    public List<T> points() {
        return points;
    }

    private int segmentCount() {
        return points.size() - 1;
    }

    @Override
    public T sample(float t) {
        int segments = segmentCount();
        float scaled = Math.min(Math.max(t, 0f), 1f) * segments;
        int segment = Math.min((int) scaled, segments - 1);
        float u = scaled - segment;
        return sampleSegment(segment, u);
    }

    private T sampleSegment(int segment, float u) {
        T p0 = points.get(Math.max(segment - 1, 0));
        T p1 = points.get(segment);
        T p2 = points.get(segment + 1);
        T p3 = points.get(Math.min(segment + 2, points.size() - 1));

        float t0 = 0f;
        float t1 = t0 + knotSpan(p0, p1);
        float t2 = t1 + knotSpan(p1, p2);
        float t3 = t2 + knotSpan(p2, p3);
        float t = t1 + u * (t2 - t1);

        T a1 = interpolator.interpolate(p0, p1, (t - t0) / (t1 - t0));
        T a2 = interpolator.interpolate(p1, p2, (t - t1) / (t2 - t1));
        T a3 = interpolator.interpolate(p2, p3, (t - t2) / (t3 - t2));
        T b1 = interpolator.interpolate(a1, a2, (t - t0) / (t2 - t0));
        T b2 = interpolator.interpolate(a2, a3, (t - t1) / (t3 - t1));
        return interpolator.interpolate(b1, b2, (t - t1) / (t2 - t1));
    }

    private float knotSpan(T a, T b) {
        if (distanceMetric == null) {
            return 1f;
        }
        float distance = distanceMetric.distance(a, b);
        return Math.max((float) Math.pow(distance, alpha), MIN_KNOT_SPAN);
    }

    @FunctionalInterface
    public interface DistanceMetric<T> {
        float distance(T a, T b);
    }
}
