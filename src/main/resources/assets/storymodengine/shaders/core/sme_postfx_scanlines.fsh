#version 150

uniform sampler2D Sampler0;

in vec2 texCoord0;

uniform float SmeStrength;
uniform float SmeAmount;
uniform float SmeCount;

out vec4 fragColor;

void main() {
    vec3 scene = texture(Sampler0, texCoord0).rgb;
    float wave = 0.5 + 0.5 * sin(texCoord0.y * max(SmeCount, 1.0) * 3.14159265);
    float dark = 1.0 - clamp(SmeAmount, 0.0, 1.0) * clamp(SmeStrength, 0.0, 1.0) * wave;
    fragColor = vec4(scene * dark, 1.0);
}
