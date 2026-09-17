package com.dimalab.storymodengine.api.math.curve;

import org.joml.Vector3f;

public final class ArcLengthTable {

    private final float[] cumulativeLength;
    private final float[] parameter;
    private final float totalLength;

    private ArcLengthTable(float[] cumulativeLength, float[] parameter) {
        this.cumulativeLength = cumulativeLength;
        this.parameter = parameter;
        this.totalLength = cumulativeLength[cumulativeLength.length - 1];
    }

    public static ArcLengthTable build(Curve<Vector3f> curve, int samples) {
        if (samples < 2) {
            throw new IllegalArgumentException("An arc-length table needs at least 2 samples, got " + samples);
        }
        float[] length = new float[samples];
        float[] param = new float[samples];
        Vector3f previous = curve.sample(0f);
        length[0] = 0f;
        param[0] = 0f;
        for (int i = 1; i < samples; i++) {
            float t = (float) i / (samples - 1);
            Vector3f current = curve.sample(t);
            length[i] = length[i - 1] + previous.distance(current);
            param[i] = t;
            previous = current;
        }
        return new ArcLengthTable(length, param);
    }

    public float totalLength() {
        return totalLength;
    }

    public float parameterAtDistance(float distance) {
        float d = Math.min(Math.max(distance, 0f), totalLength);
        int index = java.util.Arrays.binarySearch(cumulativeLength, d);
        if (index >= 0) {
            return parameter[index];
        }
        int insertion = -index - 1;
        if (insertion <= 0) {
            return parameter[0];
        }
        if (insertion >= cumulativeLength.length) {
            return parameter[parameter.length - 1];
        }
        float lo = cumulativeLength[insertion - 1];
        float hi = cumulativeLength[insertion];
        float segmentT = hi > lo ? (d - lo) / (hi - lo) : 0f;
        return net.minecraft.util.Mth.lerp(segmentT, parameter[insertion - 1], parameter[insertion]);
    }

    public float parameterAtFraction(float fraction) {
        return parameterAtDistance(fraction * totalLength);
    }
}
