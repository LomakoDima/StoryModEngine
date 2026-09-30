#version 150

uniform sampler2D Sampler0;

in vec2 texCoord0;

uniform float SmeStrength;
uniform vec4 SmeColor;
uniform float SmeSaturation;

out vec4 fragColor;

void main() {
    vec3 scene = texture(Sampler0, texCoord0).rgb;
    float l = dot(scene, vec3(0.2126, 0.7152, 0.0722));
    vec3 base = mix(vec3(l), scene, clamp(SmeSaturation, 0.0, 1.0));
    vec3 tinted = clamp(base * SmeColor.rgb, 0.0, 1.0);
    fragColor = vec4(mix(scene, tinted, clamp(SmeStrength * SmeColor.a, 0.0, 1.0)), 1.0);
}
