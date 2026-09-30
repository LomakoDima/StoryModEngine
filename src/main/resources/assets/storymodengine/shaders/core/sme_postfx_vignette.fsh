#version 150

uniform sampler2D Sampler0;

in vec2 texCoord0;

uniform vec4 SmeColor;
uniform float SmeStrength;
uniform float SmeSoftness;
uniform float SmeRoundness;
uniform vec2 SmeSize;

out vec4 fragColor;

void main() {
    vec4 scene = texture(Sampler0, texCoord0);
    vec2 d = texCoord0 - vec2(0.5);
    float aspect = max(SmeSize.x, 1.0) / max(SmeSize.y, 1.0);
    float wide = mix(1.0, aspect, clamp(SmeRoundness, 0.0, 1.0));
    float corner = length(vec2(0.5 * wide, 0.5));
    float r = length(vec2(d.x * wide, d.y)) / max(corner, 0.0001);
    float edge = clamp(SmeSoftness, 0.001, 1.0);
    float v = smoothstep(1.0 - edge, 1.0, r);
    float amount = clamp(v * SmeStrength * SmeColor.a, 0.0, 1.0);
    fragColor = vec4(mix(scene.rgb, SmeColor.rgb, amount), 1.0);
}
