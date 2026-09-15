#version 150

in vec4 vFillColor;
in vec4 vBorderColor;
in vec4 vGradientColor;
in vec2 vLocalPos;
in vec4 vRectParams;
in vec2 vGradientDir;

out vec4 fragColor;

// Exact signed distance to a rounded box centred on the origin: negative inside, zero on the edge,
// positive outside. Being exact (not an approximation) is the whole point — it means a single
// smoothstep across one pixel produces correct anti-aliasing, and the same field also locates the
// inner edge for the border, so fill/border/rounding are one shape rather than three draws.
float roundedBoxDistance(vec2 point, vec2 halfSize, float radius) {
    vec2 q = abs(point) - halfSize + radius;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - radius;
}

void main() {
    vec2 halfSize = vRectParams.xy;
    float radius = clamp(vRectParams.z, 0.0, min(halfSize.x, halfSize.y));
    float borderWidth = vRectParams.w;

    float distance = roundedBoxDistance(vLocalPos, halfSize, radius);

    // fwidth() is the screen-space rate of change of the distance field, so this band is one pixel
    // wide no matter how the quad was transformed — the edge stays equally crisp when a node is
    // scaled up, rotated, or drawn at a fractional position.
    float edge = max(fwidth(distance), 0.0001);
    float coverage = 1.0 - smoothstep(-edge, edge, distance);
    if (coverage <= 0.0) {
        discard;
    }

    vec4 fill = vFillColor;
    if (vGradientDir != vec2(0.0)) {
        // Normalising by halfSize makes the ramp run corner-to-corner in the node's own proportions,
        // so a gradient angle means the same thing on a wide bar as on a tall one.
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
