package com.dimalab.storymodengine.common.model;

import java.util.List;

public record Primitive(VertexData vertices, int[] indices, MaterialData material, List<MorphTarget> morphTargets) {

    private static final int VERTICES_PER_CUBE = 24;
    private static final int INDICES_PER_CUBE = 36;

    public int estimatedCubeCount() {
        int vertexEstimate = vertices.vertexCount() / VERTICES_PER_CUBE;
        int indexEstimate = indices.length / INDICES_PER_CUBE;
        return Math.max(vertexEstimate, indexEstimate);
    }

    public record MorphTarget(float[] positionDeltas, float[] normalDeltas) {

        public boolean hasNormalDeltas() {
            return normalDeltas.length > 0;
        }
    }
}
