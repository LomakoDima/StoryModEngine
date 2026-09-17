package com.dimalab.storymodengine.common.model;

import org.joml.Matrix4f;

public record Skin(int[] jointNodeIndices, Matrix4f[] inverseBindMatrices) {

    public int jointCount() {
        return jointNodeIndices.length;
    }
}
