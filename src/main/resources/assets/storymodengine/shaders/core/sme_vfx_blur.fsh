#version 150

uniform sampler2D Sampler0;

uniform vec2 SmeBlurDir;
uniform vec2 SmeTexel;
uniform float SmeThreshold;

in vec2 texCoord0;

out vec4 fragColor;

const float WEIGHTS[5] = float[5](0.227027, 0.194595, 0.121622, 0.054054, 0.016216);

vec4 tap(vec2 uv) {
    vec4 value = texture(Sampler0, uv);
    if (SmeThreshold > 0.0) {
        float luma = max(value.r, max(value.g, value.b)) * value.a;
        value *= smoothstep(SmeThreshold, SmeThreshold + 0.35, luma);
    }
    return value;
}

void main() {
    vec2 step = SmeBlurDir * SmeTexel;
    vec4 sum = tap(texCoord0) * WEIGHTS[0];
    for (int i = 1; i < 5; i++) {
        sum += tap(texCoord0 + step * float(i)) * WEIGHTS[i];
        sum += tap(texCoord0 - step * float(i)) * WEIGHTS[i];
    }
    fragColor = sum;
}
