#version 150

uniform sampler2D Sampler0;

in vec2 texCoord0;

uniform vec4 SmeColor;
uniform float SmeStrength;

out vec4 fragColor;

void main() {
    vec4 scene = texture(Sampler0, texCoord0);
    fragColor = vec4(scene.rgb + SmeColor.rgb * clamp(SmeStrength * SmeColor.a, 0.0, 1.0), 1.0);
}
