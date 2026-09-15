#version 150

uniform sampler2D Sampler0;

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
    vec4 sampled = texture(Sampler0, vUv) * vColor;

    // Rounded-corner mask in the owning node's box. Glyphs pass a box far larger than themselves, so
    // for them this is always fully inside and costs nothing visible.
    vec2 halfSize = vRectParams.xy;
    float radius = clamp(vRectParams.z, 0.0, min(halfSize.x, halfSize.y));
    float distance = roundedBoxDistance(vLocalPos, halfSize, radius);
    float edge = max(fwidth(distance), 0.0001);
    float alpha = sampled.a * (1.0 - smoothstep(-edge, edge, distance));

    // Glyph atlases and image margins are mostly empty; dropping those texels keeps them from writing
    // anything at all rather than relying on the blend to hide them.
    if (alpha < 0.01) {
        discard;
    }
    fragColor = vec4(sampled.rgb, alpha);
}
