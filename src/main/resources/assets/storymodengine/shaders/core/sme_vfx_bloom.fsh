#version 150

uniform sampler2D Sampler0;
uniform float SmeIntensity;

in vec2 texCoord0;

out vec4 fragColor;

void main() {
    vec4 value = texture(Sampler0, texCoord0);
    fragColor = vec4(value.rgb * value.a * SmeIntensity, 1.0);
}
