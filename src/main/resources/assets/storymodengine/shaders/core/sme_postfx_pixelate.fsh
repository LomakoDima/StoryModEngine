#version 150

uniform sampler2D Sampler0;

in vec2 texCoord0;

uniform float SmeStrength;
uniform float SmeAmount;
uniform vec2 SmeSize;

out vec4 fragColor;

void main() {
    vec3 scene = texture(Sampler0, texCoord0).rgb;
    float columns = max(SmeAmount, 2.0);
    float rows = max(columns * max(SmeSize.y, 1.0) / max(SmeSize.x, 1.0), 2.0);
    vec2 grid = vec2(columns, rows);
    vec2 uv = (floor(texCoord0 * grid) + vec2(0.5)) / grid;
    vec3 blocky = texture(Sampler0, clamp(uv, 0.0, 1.0)).rgb;
    fragColor = vec4(mix(scene, blocky, clamp(SmeStrength, 0.0, 1.0)), 1.0);
}
