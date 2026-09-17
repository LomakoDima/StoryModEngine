package com.dimalab.storymodengine.api.math;

import org.joml.Vector3f;

public final class Geometry {

    private Geometry() {
    }

    public static Vector3f closestPointOnSegment(Vector3f point, Vector3f a, Vector3f b) {
        Vector3f ab = new Vector3f(b).sub(a);
        float lengthSquared = ab.lengthSquared();
        if (lengthSquared < 1e-10f) {
            return new Vector3f(a);
        }
        float t = new Vector3f(point).sub(a).dot(ab) / lengthSquared;
        t = Math.min(Math.max(t, 0f), 1f);
        return a.fma(t, ab, new Vector3f());
    }

    public static Vector3f rayPlaneIntersection(Vector3f origin, Vector3f direction, Vector3f planePoint, Vector3f planeNormal) {
        float denom = direction.dot(planeNormal);
        if (Math.abs(denom) < 1e-6f) {
            return null;
        }
        float t = new Vector3f(planePoint).sub(origin).dot(planeNormal) / denom;
        if (t < 0f) {
            return null;
        }
        return origin.fma(t, direction, new Vector3f());
    }
}
