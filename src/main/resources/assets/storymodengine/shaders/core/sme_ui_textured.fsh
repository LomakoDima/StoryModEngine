#version 150

uniform sampler2D Sampler0;

in vec4 vColor;
in vec2 vUv;
in vec2 vLocalPos;
in vec4 vRectParams;
in vec4 vGlyphParams;

out vec4 fragColor;

float roundedBoxDistance(vec2 point, vec2 halfSize, float radius) {
    vec2 q = abs(point) - halfSize + radius;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - radius;
}

float median(vec3 v) {
    return max(min(v.r, v.g), min(max(v.r, v.g), v.b));
}

float msdfCoverage(vec2 uv, float screenPxRange, float ramp) {
    float distance = median(texture(Sampler0, uv).rgb) - 0.5 + vGlyphParams.z;
    return clamp(distance * screenPxRange / ramp + 0.5, 0.0, 1.0);
}

void main() {
    vec4 sampled;
    if (vGlyphParams.x > 0.5) {
        vec2 uvDx = dFdx(vUv);
        vec2 uvDy = dFdy(vUv);
        vec2 screenTexSize = vec2(1.0) / max(abs(uvDx) + abs(uvDy), vec2(1.0e-6));
        float screenPxRange = max(0.5 * vGlyphParams.y * (screenTexSize.x + screenTexSize.y), 1.0);
        float ramp = max(vGlyphParams.w * screenPxRange, 1.0);
        float coverage = 0.0;
        coverage += msdfCoverage(vUv + uvDx * 0.125 + uvDy * 0.375, screenPxRange, ramp);
        coverage += msdfCoverage(vUv - uvDx * 0.375 + uvDy * 0.125, screenPxRange, ramp);
        coverage += msdfCoverage(vUv - uvDx * 0.125 - uvDy * 0.375, screenPxRange, ramp);
        coverage += msdfCoverage(vUv + uvDx * 0.375 - uvDy * 0.125, screenPxRange, ramp);
        coverage *= 0.25;
        sampled = vec4(vColor.rgb, vColor.a * coverage);
    } else {
        sampled = texture(Sampler0, vUv) * vColor;
    }

    vec2 halfSize = vRectParams.xy;
    float radius = clamp(vRectParams.z, 0.0, min(halfSize.x, halfSize.y));
    float distance = roundedBoxDistance(vLocalPos, halfSize, radius);
    float edge = max(fwidth(distance), 0.0001);
    float alpha = sampled.a * (1.0 - smoothstep(-edge, edge, distance));

    if (alpha < 0.01) {
        discard;
    }
    fragColor = vec4(sampled.rgb, alpha);
}
