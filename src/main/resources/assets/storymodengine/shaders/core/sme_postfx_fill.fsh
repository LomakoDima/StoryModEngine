#version 150

uniform sampler2D Sampler0;

in vec2 texCoord0;

uniform vec4 SmeColor;
uniform float SmeStrength;

out vec4 fragColor;

void main() {
    vec4 scene = texture(Sampler0, texCoord0);
    float amount = clamp(SmeStrength * SmeColor.a, 0.0, 1.0);
    fragColor = vec4(mix(scene.rgb, SmeColor.rgb, amount), 1.0);
}
