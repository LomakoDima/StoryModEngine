package com.dimalab.storymodengine.common.model;

import org.joml.Vector3f;

public final class GeometryUtils {

    private GeometryUtils() {
    }

    public static float[] recalculateNormals(float[] positions, int[] indices) {
        float[] normals = new float[positions.length];
        Vector3f a = new Vector3f();
        Vector3f b = new Vector3f();
        Vector3f c = new Vector3f();
        Vector3f edge1 = new Vector3f();
        Vector3f edge2 = new Vector3f();
        Vector3f faceNormal = new Vector3f();

        for (int i = 0; i + 2 < indices.length; i += 3) {
            int i0 = indices[i];
            int i1 = indices[i + 1];
            int i2 = indices[i + 2];
            a.set(positions[i0 * 3], positions[i0 * 3 + 1], positions[i0 * 3 + 2]);
            b.set(positions[i1 * 3], positions[i1 * 3 + 1], positions[i1 * 3 + 2]);
            c.set(positions[i2 * 3], positions[i2 * 3 + 1], positions[i2 * 3 + 2]);

            b.sub(a, edge1);
            c.sub(a, edge2);
            edge1.cross(edge2, faceNormal);

            for (int index : new int[]{i0, i1, i2}) {
                normals[index * 3] += faceNormal.x;
                normals[index * 3 + 1] += faceNormal.y;
                normals[index * 3 + 2] += faceNormal.z;
            }
        }

        for (int i = 0; i + 2 < normals.length; i += 3) {
            faceNormal.set(normals[i], normals[i + 1], normals[i + 2]);
            if (faceNormal.lengthSquared() > 1.0e-12f) {
                faceNormal.normalize();
            } else {
                faceNormal.set(0f, 1f, 0f);
            }
            normals[i] = faceNormal.x;
            normals[i + 1] = faceNormal.y;
            normals[i + 2] = faceNormal.z;
        }
        return normals;
    }

    private static final float TANGENT_EPSILON = 1.0e-8f;

    public static float[] recalculateTangents(float[] positions, float[] normals, float[] uv, int[] indices) {
        int vertexCount = positions.length / 3;
        float[] tangents = new float[vertexCount * 4];
        if (vertexCount == 0) {
            return tangents;
        }

        Vector3f[] accumulatedTangents = new Vector3f[vertexCount];
        Vector3f[] accumulatedBitangents = new Vector3f[vertexCount];
        for (int i = 0; i < vertexCount; i++) {
            accumulatedTangents[i] = new Vector3f();
            accumulatedBitangents[i] = new Vector3f();
        }

        for (int e = 0; e + 2 < indices.length; e += 3) {
            int i0 = indices[e];
            int i1 = indices[e + 1];
            int i2 = indices[e + 2];

            float p0x = positions[i0 * 3], p0y = positions[i0 * 3 + 1], p0z = positions[i0 * 3 + 2];
            float p1x = positions[i1 * 3], p1y = positions[i1 * 3 + 1], p1z = positions[i1 * 3 + 2];
            float p2x = positions[i2 * 3], p2y = positions[i2 * 3 + 1], p2z = positions[i2 * 3 + 2];

            float uv0x = uv[i0 * 2], uv0y = uv[i0 * 2 + 1];
            float uv1x = uv[i1 * 2], uv1y = uv[i1 * 2 + 1];
            float uv2x = uv[i2 * 2], uv2y = uv[i2 * 2 + 1];

            float e1x = p1x - p0x, e1y = p1y - p0y, e1z = p1z - p0z;
            float e2x = p2x - p0x, e2y = p2y - p0y, e2z = p2z - p0z;

            float du1 = uv1x - uv0x, dv1 = uv1y - uv0y;
            float du2 = uv2x - uv0x, dv2 = uv2y - uv0y;

            float determinant = du1 * dv2 - du2 * dv1;
            if (!Float.isFinite(determinant) || Math.abs(determinant) <= TANGENT_EPSILON) {
                continue;
            }

            float faceX = e1y * e2z - e1z * e2y;
            float faceY = e1z * e2x - e1x * e2z;
            float faceZ = e1x * e2y - e1y * e2x;
            float areaWeight = (float) Math.sqrt(faceX * faceX + faceY * faceY + faceZ * faceZ);
            if (!Float.isFinite(areaWeight) || areaWeight <= TANGENT_EPSILON) {
                continue;
            }

            float invDet = 1f / determinant;
            float tx = (dv2 * e1x - dv1 * e2x) * invDet;
            float ty = (dv2 * e1y - dv1 * e2y) * invDet;
            float tz = (dv2 * e1z - dv1 * e2z) * invDet;
            float bx = (du1 * e2x - du2 * e1x) * invDet;
            float by = (du1 * e2y - du2 * e1y) * invDet;
            float bz = (du1 * e2z - du2 * e1z) * invDet;

            if (!Float.isFinite(tx) || !Float.isFinite(ty) || !Float.isFinite(tz)
                    || !Float.isFinite(bx) || !Float.isFinite(by) || !Float.isFinite(bz)) {
                continue;
            }

            for (int i : new int[]{i0, i1, i2}) {
                accumulatedTangents[i].add(tx * areaWeight, ty * areaWeight, tz * areaWeight);
                accumulatedBitangents[i].add(bx * areaWeight, by * areaWeight, bz * areaWeight);
            }
        }

        Vector3f normal = new Vector3f();
        Vector3f tangent = new Vector3f();
        for (int i = 0; i < vertexCount; i++) {
            normal.set(normals[i * 3], normals[i * 3 + 1], normals[i * 3 + 2]);
            if (normal.lengthSquared() <= TANGENT_EPSILON) {
                normal.set(0f, 1f, 0f);
            } else {
                normal.normalize();
            }

            tangent.set(accumulatedTangents[i]);
            orthogonalizeOrFallback(normal, tangent);

            float handedness = normal.cross(tangent, new Vector3f()).dot(accumulatedBitangents[i]) < 0f ? -1f : 1f;

            tangents[i * 4] = tangent.x;
            tangents[i * 4 + 1] = tangent.y;
            tangents[i * 4 + 2] = tangent.z;
            tangents[i * 4 + 3] = handedness;
        }
        return tangents;
    }

    private static void orthogonalizeOrFallback(Vector3f normal, Vector3f tangent) {
        if (!Float.isFinite(normal.x) || !Float.isFinite(normal.y) || !Float.isFinite(normal.z)
                || normal.lengthSquared() <= TANGENT_EPSILON) {
            normal.set(0f, 1f, 0f);
        } else {
            normal.normalize();
        }

        if (Float.isFinite(tangent.x) && Float.isFinite(tangent.y) && Float.isFinite(tangent.z)) {
            float normalDotTangent = normal.dot(tangent);
            tangent.sub(new Vector3f(normal).mul(normalDotTangent));
        } else {
            tangent.set(0f, 0f, 0f);
        }

        if (!Float.isFinite(tangent.x) || !Float.isFinite(tangent.y) || !Float.isFinite(tangent.z)
                || tangent.lengthSquared() <= TANGENT_EPSILON) {
            if (Math.abs(normal.x) < 0.9f) {
                tangent.set(0f, -normal.z, normal.y);
            } else {
                tangent.set(normal.z, 0f, -normal.x);
            }
        }
        tangent.normalize();
    }

    public static boolean hasDegenerateTangent(float[] tangents) {
        int vertexCount = tangents.length / 4;
        for (int i = 0; i < vertexCount; i++) {
            float x = tangents[i * 4], y = tangents[i * 4 + 1], z = tangents[i * 4 + 2];
            if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(z)
                    || (x * x + y * y + z * z) <= TANGENT_EPSILON) {
                return true;
            }
        }
        return false;
    }

    public static float[] sanitizeTangents(float[] tangents, float[] normals) {
        int vertexCount = tangents.length / 4;
        Vector3f normal = new Vector3f();
        Vector3f tangent = new Vector3f();
        for (int i = 0; i < vertexCount; i++) {
            normal.set(normals[i * 3], normals[i * 3 + 1], normals[i * 3 + 2]);
            tangent.set(tangents[i * 4], tangents[i * 4 + 1], tangents[i * 4 + 2]);
            orthogonalizeOrFallback(normal, tangent);

            float w = tangents[i * 4 + 3];
            tangents[i * 4] = tangent.x;
            tangents[i * 4 + 1] = tangent.y;
            tangents[i * 4 + 2] = tangent.z;
            tangents[i * 4 + 3] = Float.isFinite(w) ? Math.signum(w != 0f ? w : 1f) : 1f;
        }
        return tangents;
    }

    public static void sanitizeSkinning(int[] joints, float[] weights, int jointCount) {
        int vertexCount = weights.length / 4;
        for (int i = 0; i < vertexCount; i++) {
            float w0 = Float.isFinite(weights[i * 4]) ? Math.max(0f, weights[i * 4]) : 0f;
            float w1 = Float.isFinite(weights[i * 4 + 1]) ? Math.max(0f, weights[i * 4 + 1]) : 0f;
            float w2 = Float.isFinite(weights[i * 4 + 2]) ? Math.max(0f, weights[i * 4 + 2]) : 0f;
            float w3 = Float.isFinite(weights[i * 4 + 3]) ? Math.max(0f, weights[i * 4 + 3]) : 0f;
            float sum = w0 + w1 + w2 + w3;
            if (!(sum > 1.0e-6f)) {
                joints[i * 4] = 0;
                joints[i * 4 + 1] = 0;
                joints[i * 4 + 2] = 0;
                joints[i * 4 + 3] = 0;
                weights[i * 4] = 1f;
                weights[i * 4 + 1] = 0f;
                weights[i * 4 + 2] = 0f;
                weights[i * 4 + 3] = 0f;
                continue;
            }
            weights[i * 4] = w0 / sum;
            weights[i * 4 + 1] = w1 / sum;
            weights[i * 4 + 2] = w2 / sum;
            weights[i * 4 + 3] = w3 / sum;
            for (int c = 0; c < 4; c++) {
                int idx = joints[i * 4 + c];
                joints[i * 4 + c] = jointCount > 0 ? Math.max(0, Math.min(jointCount - 1, idx)) : 0;
            }
        }
    }

    public static float[] recalculateMidUv(float[] uv, int[] indices) {
        int vertexCount = uv.length / 2;
        float[] accumulated = new float[vertexCount * 2];
        int[] contributions = new int[vertexCount];

        for (int e = 0; e + 2 < indices.length; e += 3) {
            int i0 = indices[e];
            int i1 = indices[e + 1];
            int i2 = indices[e + 2];
            float midU = (uv[i0 * 2] + uv[i1 * 2] + uv[i2 * 2]) / 3f;
            float midV = (uv[i0 * 2 + 1] + uv[i1 * 2 + 1] + uv[i2 * 2 + 1]) / 3f;
            for (int i : new int[]{i0, i1, i2}) {
                accumulated[i * 2] += midU;
                accumulated[i * 2 + 1] += midV;
                contributions[i]++;
            }
        }

        float[] result = new float[vertexCount * 2];
        for (int i = 0; i < vertexCount; i++) {
            float factor = contributions[i] > 0 ? contributions[i] : 1f;
            result[i * 2] = accumulated[i * 2] / factor;
            result[i * 2 + 1] = accumulated[i * 2 + 1] / factor;
        }
        return result;
    }
}
