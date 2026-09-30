#version 150

#moj_import <fog.glsl>

uniform sampler2D Sampler0;
uniform sampler2D Sampler3;

uniform vec4 ColorModulator;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;
uniform float SmeSoftFade;
uniform vec2 SmeScreenSize;
uniform vec2 SmeDepthParams;
uniform float SmeGlow;
uniform float SmeDebug;

in float vertexDistance;
in float viewDepth;
in vec2 texCoord0;
in vec4 vertexColor;

out vec4 fragColor;

void main() {
    vec4 color = texture(Sampler0, texCoord0) * vertexColor * ColorModulator;
    if (color.a < 0.01) {
        discard;
    }
    if (SmeSoftFade > 0.0) {
        float stored = texture(Sampler3, gl_FragCoord.xy / SmeScreenSize).r;
        float ndc = stored * 2.0 - 1.0;
        float sceneDepth = abs(SmeDepthParams.y / (ndc + SmeDepthParams.x));
        float fade = clamp((sceneDepth - viewDepth) / SmeSoftFade, 0.0, 1.0);
        if (SmeDebug > 1.5) {
            fragColor = vec4(vec3(clamp(sceneDepth / 64.0, 0.0, 1.0)), 1.0);
            return;
        }
        if (SmeDebug > 0.5) {
            fragColor = vec4(vec3(fade), 1.0);
            return;
        }
        color.a *= fade;
    }
    if (color.a < 0.004) {
        discard;
    }
    if (SmeGlow > 0.0) {
        color.rgb *= 1.0 + SmeGlow;
    }
    fragColor = linear_fog(color, vertexDistance, FogStart, FogEnd, FogColor);
}
