#version 150

uniform sampler2D Sampler0;

in vec2 texCoord0;

uniform float SmeStrength;
uniform float SmeAmount;
uniform vec2 SmeCenter;

out vec4 fragColor;

void main() {
    vec2 dir = SmeCenter - texCoord0;
    float k = SmeAmount * clamp(SmeStrength, 0.0, 1.0) * 0.06;
    vec3 sum = vec3(0.0);
    for (int i = 0; i < 12; i++) {
        float t = float(i) / 11.0;
        sum += texture(Sampler0, clamp(texCoord0 + dir * t * k, 0.0, 1.0)).rgb;
    }
    fragColor = vec4(sum / 12.0, 1.0);
}
