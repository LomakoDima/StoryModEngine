#version 150

uniform sampler2D Sampler0;

in vec2 texCoord0;

uniform float SmeStrength;
uniform float SmeAmount;
uniform vec2 SmeCenter;

out vec4 fragColor;

void main() {
    vec4 scene = texture(Sampler0, texCoord0);
    vec2 dir = texCoord0 - SmeCenter;
    float k = SmeAmount * clamp(SmeStrength, 0.0, 1.0) * 0.02;
    float r = texture(Sampler0, clamp(texCoord0 - dir * k, 0.0, 1.0)).r;
    float b = texture(Sampler0, clamp(texCoord0 + dir * k, 0.0, 1.0)).b;
    fragColor = vec4(r, scene.g, b, 1.0);
}
