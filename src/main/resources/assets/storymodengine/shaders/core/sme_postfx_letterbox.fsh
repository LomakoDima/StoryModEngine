#version 150

uniform sampler2D Sampler0;

in vec2 texCoord0;

uniform float SmeStrength;
uniform float SmeAmount;
uniform vec4 SmeColor;

out vec4 fragColor;

void main() {
    vec3 scene = texture(Sampler0, texCoord0).rgb;
    float bar = clamp(SmeAmount, 0.0, 0.5) * clamp(SmeStrength, 0.0, 1.0);
    float inside = step(bar, texCoord0.y) * step(texCoord0.y, 1.0 - bar);
    fragColor = vec4(mix(SmeColor.rgb, scene, inside), 1.0);
}
