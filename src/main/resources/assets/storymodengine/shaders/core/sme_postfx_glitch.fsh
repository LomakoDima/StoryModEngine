#version 150

uniform sampler2D Sampler0;

in vec2 texCoord0;

uniform float SmeStrength;
uniform float SmeAmount;
uniform float SmeBlocks;
uniform float SmeTime;

out vec4 fragColor;

float smeHash(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

void main() {
    vec3 scene = texture(Sampler0, texCoord0).rgb;
    float power = clamp(SmeStrength, 0.0, 1.0);
    float step_time = floor(SmeTime * 14.0);
    float rows = max(SmeBlocks, 2.0);
    float row = floor(texCoord0.y * rows);
    float pick = smeHash(vec2(row, step_time));
    float shift = 0.0;
    if (pick > 0.62) {
        shift = (smeHash(vec2(row * 3.7, step_time)) - 0.5) * SmeAmount * 0.12 * power;
    }
    vec2 uv = vec2(clamp(texCoord0.x + shift, 0.0, 1.0), texCoord0.y);
    float split = SmeAmount * power * 0.006;
    vec3 shifted;
    shifted.r = texture(Sampler0, clamp(uv + vec2(split, 0.0), 0.0, 1.0)).r;
    shifted.g = texture(Sampler0, uv).g;
    shifted.b = texture(Sampler0, clamp(uv - vec2(split, 0.0), 0.0, 1.0)).b;
    float block = smeHash(vec2(floor(texCoord0.x * rows), row + step_time * 5.0));
    if (block > 0.985) {
        shifted = mix(shifted, vec3(block), power * 0.7);
    }
    fragColor = vec4(mix(scene, shifted, power), 1.0);
}
