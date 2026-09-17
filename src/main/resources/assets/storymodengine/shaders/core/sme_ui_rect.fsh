#version 150

in vec4 vFillColor;
in vec4 vBorderColor;
in vec4 vGradientColor;
in vec2 vLocalPos;
in vec4 vRectParams;
in vec2 vGradientDir;
in vec4 vShadowBox;
in vec3 vShadowParams;

out vec4 fragColor;

float roundedBoxDistance(vec2 point, vec2 halfSize, float radius) {
    vec2 q = abs(point) - halfSize + radius;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - radius;
}

float shadowCoverage(float distance, float softness, float edge) {
    float band = max(softness, edge);
    return 1.0 - smoothstep(-band, band, distance);
}

void main() {
    int mode = int(vShadowParams.y + 0.5);
    if (mode != 0) {
        float edge = max(length(fwidth(vLocalPos)) * 0.7071, 0.0001);
        vec2 shapeHalf = vRectParams.xy;
        float shapeRadius = clamp(vRectParams.z, 0.0, min(shapeHalf.x, shapeHalf.y));
        float softness = vShadowParams.x;
        vec2 boxHalf = vShadowBox.zw;
        float boxRadius = clamp(vShadowParams.z, 0.0, min(boxHalf.x, boxHalf.y));
        float shape = roundedBoxDistance(vLocalPos, shapeHalf, shapeRadius);
        float box = roundedBoxDistance(vLocalPos - vShadowBox.xy, boxHalf, boxRadius);
        float alpha;
        if (mode == 1) {
            alpha = shadowCoverage(shape, softness, edge) * smoothstep(-edge, edge, box);
        } else {
            alpha = (1.0 - smoothstep(-edge, edge, box)) * (1.0 - shadowCoverage(shape, softness, edge));
        }
        alpha *= vFillColor.a;
        if (alpha <= 0.0) {
            discard;
        }
        fragColor = vec4(vFillColor.rgb, alpha);
        return;
    }

    vec2 halfSize = vRectParams.xy;
    float radius = clamp(vRectParams.z, 0.0, min(halfSize.x, halfSize.y));
    float borderWidth = vRectParams.w;

    float distance = roundedBoxDistance(vLocalPos, halfSize, radius);

    float edge = max(fwidth(distance), 0.0001);
    float coverage = 1.0 - smoothstep(-edge, edge, distance);
    if (coverage <= 0.0) {
        discard;
    }

    vec4 fill = vFillColor;
    if (vGradientDir != vec2(0.0)) {
        float t = clamp(dot(vLocalPos / max(halfSize, vec2(0.0001)), vGradientDir) * 0.5 + 0.5, 0.0, 1.0);
        fill = mix(vFillColor, vGradientColor, t);
    }

    vec4 color = fill;
    if (borderWidth > 0.0) {
        float interior = 1.0 - smoothstep(-edge, edge, distance + borderWidth);
        color = mix(vBorderColor, fill, interior);
    }

    fragColor = vec4(color.rgb, color.a * coverage);
}
