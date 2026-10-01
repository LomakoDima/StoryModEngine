#version 150

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform sampler2D Sampler2;

in vec2 texCoord0;

uniform float SmeLayout;
uniform float SmeFullRange;
uniform vec2 SmeCoefficients;
uniform float SmeRotation;

out vec4 fragColor;

vec2 sourceUv(vec2 uv) {
    if (SmeRotation > 225.0) return vec2(1.0 - uv.y, uv.x);
    if (SmeRotation > 135.0) return vec2(1.0 - uv.x, 1.0 - uv.y);
    if (SmeRotation > 45.0) return vec2(uv.y, 1.0 - uv.x);
    return uv;
}

void main() {
    vec2 uv = sourceUv(texCoord0);
    float y = texture(Sampler0, uv).r;
    vec2 c = SmeLayout > 0.5 ? texture(Sampler1, uv).rg : vec2(texture(Sampler1, uv).r, texture(Sampler2, uv).r);
    if (SmeFullRange < 0.5) {
        y = (y - 16.0 / 255.0) * (255.0 / 219.0);
        c = (c - 128.0 / 255.0) * (255.0 / 224.0);
    } else {
        c = c - 128.0 / 255.0;
    }
    float kr = SmeCoefficients.x;
    float kb = SmeCoefficients.y;
    float kg = 1.0 - kr - kb;
    float r = y + 2.0 * (1.0 - kr) * c.y;
    float b = y + 2.0 * (1.0 - kb) * c.x;
    float g = (y - kr * r - kb * b) / kg;
    fragColor = vec4(clamp(vec3(r, g, b), 0.0, 1.0), 1.0);
}
