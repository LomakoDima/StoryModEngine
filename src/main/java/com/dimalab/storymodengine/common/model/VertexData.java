package com.dimalab.storymodengine.common.model;

public record VertexData(float[] positions, float[] normals, float[] tangents, float[] uv0, float[] uv1,
                          int[] joints, float[] weights, int vertexCount) {

    public boolean hasNormals() {
        return normals.length > 0;
    }

    public boolean hasTangents() {
        return tangents.length > 0;
    }

    public boolean hasUv() {
        return uv0.length > 0;
    }

    public boolean hasUv1() {
        return uv1.length > 0;
    }

    public boolean hasSkin() {
        return joints.length > 0 && weights.length > 0;
    }
}
