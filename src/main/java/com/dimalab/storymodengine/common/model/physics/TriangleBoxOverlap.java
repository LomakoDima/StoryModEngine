package com.dimalab.storymodengine.common.model.physics;

import org.joml.Vector3f;

final class TriangleBoxOverlap {

    private TriangleBoxOverlap() {
    }

    static boolean test(Vector3f a, Vector3f b, Vector3f c, Vector3f boxCenter, float halfX, float halfY, float halfZ) {
        float v0x = a.x - boxCenter.x, v0y = a.y - boxCenter.y, v0z = a.z - boxCenter.z;
        float v1x = b.x - boxCenter.x, v1y = b.y - boxCenter.y, v1z = b.z - boxCenter.z;
        float v2x = c.x - boxCenter.x, v2y = c.y - boxCenter.y, v2z = c.z - boxCenter.z;

        float e0x = v1x - v0x, e0y = v1y - v0y, e0z = v1z - v0z;
        float e1x = v2x - v1x, e1y = v2y - v1y, e1z = v2z - v1z;
        float e2x = v0x - v2x, e2y = v0y - v2y, e2z = v0z - v2z;

        if (!axisTest(e0z, e0y, v0y, v0z, v2y, v2z, halfY, halfZ)) return false;
        if (!axisTest(e0z, e0x, v0x, v0z, v2x, v2z, halfX, halfZ)) return false;
        if (!axisTest(e0y, e0x, v1x, v1y, v2x, v2y, halfX, halfY)) return false;

        if (!axisTest(e1z, e1y, v0y, v0z, v2y, v2z, halfY, halfZ)) return false;
        if (!axisTest(e1z, e1x, v0x, v0z, v2x, v2z, halfX, halfZ)) return false;
        if (!axisTest(e1y, e1x, v0x, v0y, v1x, v1y, halfX, halfY)) return false;

        if (!axisTest(e2z, e2y, v0y, v0z, v1y, v1z, halfY, halfZ)) return false;
        if (!axisTest(e2z, e2x, v0x, v0z, v1x, v1z, halfX, halfZ)) return false;
        if (!axisTest(e2y, e2x, v1x, v1y, v2x, v2y, halfX, halfY)) return false;

        if (Math.min(v0x, Math.min(v1x, v2x)) > halfX || Math.max(v0x, Math.max(v1x, v2x)) < -halfX) return false;
        if (Math.min(v0y, Math.min(v1y, v2y)) > halfY || Math.max(v0y, Math.max(v1y, v2y)) < -halfY) return false;
        if (Math.min(v0z, Math.min(v1z, v2z)) > halfZ || Math.max(v0z, Math.max(v1z, v2z)) < -halfZ) return false;

        float nx = e0y * e1z - e0z * e1y;
        float ny = e0z * e1x - e0x * e1z;
        float nz = e0x * e1y - e0y * e1x;
        float d = -(nx * v0x + ny * v0y + nz * v0z);
        float radius = Math.abs(nx) * halfX + Math.abs(ny) * halfY + Math.abs(nz) * halfZ;
        return Math.abs(d) <= radius;
    }

    private static boolean axisTest(float aComponent, float bComponent,
                                    float p1u, float p1v, float p2u, float p2v,
                                    float halfU, float halfV) {
        float p1 = aComponent * p1u - bComponent * p1v;
        float p2 = aComponent * p2u - bComponent * p2v;
        float min = Math.min(p1, p2);
        float max = Math.max(p1, p2);
        float radius = Math.abs(aComponent) * halfU + Math.abs(bComponent) * halfV;
        return min <= radius && max >= -radius;
    }
}
