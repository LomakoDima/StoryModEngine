#version 150

uniform sampler2D Sampler0;
uniform mat4 SmeInvProj;

in vec2 texCoord0;

out vec4 fragColor;

void main() {
    float depth = texture(Sampler0, texCoord0).r;
    vec4 view = SmeInvProj * vec4(texCoord0 * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    fragColor = vec4(length(view.xyz / view.w), 0.0, 0.0, 1.0);
}
