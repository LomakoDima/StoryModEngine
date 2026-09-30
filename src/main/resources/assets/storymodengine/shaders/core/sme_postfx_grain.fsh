#version 150

uniform sampler2D Sampler0;

in vec2 texCoord0;

uniform float SmeStrength;
uniform float SmeAmount;
uniform float SmeTime;
uniform vec2 SmeSize;

out vec4 fragColor;

float smeHash(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

void main() {
    vec3 scene = texture(Sampler0, texCoord0).rgb;
    vec2 p = texCoord0 * max(SmeSize, vec2(1.0)) + vec2(fract(SmeTime * 73.0), fract(SmeTime * 31.0));
    float n = smeHash(p) - 0.5;
    float power = clamp(SmeStrength, 0.0, 1.0) * SmeAmount * 0.3;
    fragColor = vec4(clamp(scene + vec3(n * power), 0.0, 1.0), 1.0);
}
