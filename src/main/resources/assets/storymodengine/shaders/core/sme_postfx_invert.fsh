#version 150

uniform sampler2D Sampler0;

in vec2 texCoord0;

uniform float SmeStrength;

out vec4 fragColor;

void main() {
    vec3 scene = texture(Sampler0, texCoord0).rgb;
    fragColor = vec4(mix(scene, vec3(1.0) - scene, clamp(SmeStrength, 0.0, 1.0)), 1.0);
}
