#version 150

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;

in vec2 texCoord0;

uniform vec2 SmeSize;
uniform float SmeFocus;
uniform float SmeRange;
uniform float SmeRadius;

out vec4 fragColor;

const float GOLDEN_ANGLE = 2.39996323;

float blurOf(float distance) {
    float nearEdge = max(SmeFocus - SmeRange * 0.5, 0.05);
    float farEdge = SmeFocus + SmeRange * 0.5;
    float amount = 0.0;
    if (distance < nearEdge) {
        amount = (nearEdge - distance) / nearEdge;
    } else if (distance > farEdge) {
        amount = 1.0 - farEdge / distance;
    }
    return clamp(amount, 0.0, 1.0) * SmeRadius;
}

void main() {
    vec2 texel = 1.0 / max(SmeSize, vec2(1.0));
    vec3 color = texture(Sampler0, texCoord0).rgb;
    float centerDistance = texture(Sampler1, texCoord0).r;
    float centerSize = blurOf(centerDistance);
    float stride = max(0.5, SmeRadius * SmeRadius / 360.0);
    float total = 1.0;
    float radius = stride;
    float angle = 0.0;
    for (int i = 0; i < 256; i++) {
        if (radius >= SmeRadius) break;
        vec2 uv = texCoord0 + vec2(cos(angle), sin(angle)) * texel * radius;
        vec3 sampleColor = texture(Sampler0, uv).rgb;
        float sampleDistance = texture(Sampler1, uv).r;
        float sampleSize = blurOf(sampleDistance);
        if (sampleDistance > centerDistance) sampleSize = clamp(sampleSize, 0.0, centerSize * 2.0);
        float weight = smoothstep(radius - 0.5, radius + 0.5, sampleSize);
        color += mix(color / total, sampleColor, weight);
        total += 1.0;
        radius += stride / radius;
        angle += GOLDEN_ANGLE;
    }
    fragColor = vec4(color / total, 1.0);
}
