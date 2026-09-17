package com.dimalab.storymodengine.client.model;

import com.dimalab.storymodengine.common.model.Skin;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Map;

public final class CpuSkinner {

    private CpuSkinner() {
    }

    public static Matrix4f[] computeSkinMatrices(Skin skin, Map<Integer, RuntimeNode> nodes, Matrix4f[] out) {
        int count = skin.jointCount();
        if (out == null || out.length != count) {
            out = new Matrix4f[count];
            for (int i = 0; i < count; i++) {
                out[i] = new Matrix4f();
            }
        }
        for (int i = 0; i < count; i++) {
            RuntimeNode joint = nodes.get(skin.jointNodeIndices()[i]);
            if (joint == null) {
                out[i].identity();
                continue;
            }
            joint.globalMatrix().mul(skin.inverseBindMatrices()[i], out[i]);
        }
        return out;
    }

    public static void skinPosition(Matrix4f[] skinMatrices, Vector3f bindPosition, int[] joints, float[] weights, int vertexIndex, Vector3f dest, Vector3f scratch) {
        dest.zero();
        for (int i = 0; i < 4; i++) {
            float weight = weights[vertexIndex * 4 + i];
            if (weight <= 0f) {
                continue;
            }
            int joint = joints[vertexIndex * 4 + i];
            if (joint < 0 || joint >= skinMatrices.length) {
                continue;
            }
            skinMatrices[joint].transformPosition(bindPosition, scratch);
            dest.add(scratch.mul(weight));
        }
    }

    public static void skinNormal(Matrix4f[] skinMatrices, Vector3f bindNormal, int[] joints, float[] weights, int vertexIndex, Vector3f dest, Vector3f scratch) {
        dest.zero();
        for (int i = 0; i < 4; i++) {
            float weight = weights[vertexIndex * 4 + i];
            if (weight <= 0f) {
                continue;
            }
            int joint = joints[vertexIndex * 4 + i];
            if (joint < 0 || joint >= skinMatrices.length) {
                continue;
            }
            skinMatrices[joint].transformDirection(bindNormal, scratch);
            dest.add(scratch.mul(weight));
        }
        if (dest.lengthSquared() > 1.0e-12f) {
            dest.normalize();
        } else {
            dest.set(0f, 1f, 0f);
        }
    }
}
