#version 150

uniform sampler2D Sampler0;

in vec2 texCoord0;

uniform sampler2D Sampler1;
uniform vec2 SmeDir;
uniform float SmeRadius;
uniform vec2 SmeSize;
uniform float SmeStrength;

out vec4 fragColor;

void main() {
    vec2 texel = 1.0 / max(SmeSize, vec2(1.0));
    vec4 sum = vec4(0.0);
    float total = 0.0;
    for (int i = -12; i <= 12; i++) {
        float r = float(i);
        if (abs(r) > SmeRadius) continue;
        float w = 1.0 - abs(r) / (SmeRadius + 1.0);
        sum += texture(Sampler0, texCoord0 + texel * SmeDir * r) * w;
        total += w;
    }
    vec4 blurred = sum / max(total, 0.0001);
    vec3 orig = texture(Sampler1, texCoord0).rgb;
    fragColor = vec4(mix(orig, blurred.rgb, clamp(SmeStrength, 0.0, 1.0)), 1.0);
}
