#version 150

uniform sampler2D Sampler0;

in vec2 texCoord0;

uniform float SmeStrength;
uniform float SmeAmplitude;
uniform float SmeFrequency;
uniform float SmeSpeed;
uniform float SmeTime;

out vec4 fragColor;

void main() {
    float phase = SmeTime * SmeSpeed;
    float scale = SmeAmplitude * clamp(SmeStrength, 0.0, 1.0) * 0.01;
    vec2 uv = texCoord0;
    uv.x += sin(texCoord0.y * SmeFrequency * 6.2831853 + phase) * scale;
    uv.y += cos(texCoord0.x * SmeFrequency * 6.2831853 + phase * 1.3) * scale;
    fragColor = vec4(texture(Sampler0, clamp(uv, 0.0, 1.0)).rgb, 1.0);
}
