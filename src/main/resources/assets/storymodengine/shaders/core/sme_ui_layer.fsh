#version 150

uniform sampler2D Sampler0;
uniform float OpaqueSource;

in vec4 vColor;
in vec2 vUv;
in vec2 vLocalPos;
in vec4 vRectParams;

out vec4 fragColor;

float roundedBoxDistance(vec2 point, vec2 halfSize, float radius) {
    vec2 q = abs(point) - halfSize + radius;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - radius;
}

void main() {
    vec4 sampled = texture(Sampler0, vUv);
    if (OpaqueSource > 0.5) {
        sampled.a = 1.0;
    }

    vec2 halfSize = vRectParams.xy;
    float radius = clamp(vRectParams.z, 0.0, min(halfSize.x, halfSize.y));
    float distance = roundedBoxDistance(vLocalPos, halfSize, radius);
    float edge = max(fwidth(distance), 0.0001);
    float coverage = 1.0 - smoothstep(-edge, edge, distance);

    float fade = vColor.a * coverage;
    float alpha = sampled.a * fade;
    if (alpha <= 0.0) {
        discard;
    }
    fragColor = vec4(sampled.rgb * fade, alpha);
}
