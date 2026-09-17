#version 150

#moj_import <fog.glsl>

uniform sampler2D Sampler0;
uniform sampler2D normals;
uniform sampler2D specular;

uniform vec4 ColorModulator;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;
uniform float AlphaCutoff;
uniform vec3 Light0_Direction;
uniform vec3 Light1_Direction;

in float vertexDistance;
in vec4 vertexColor;
in vec4 lightMapColor;
in vec4 overlayColor;
in vec2 texCoord0;
in vec3 vNormal;
in vec3 vViewDir;

out vec4 fragColor;

void main() {
    vec4 albedo = texture(Sampler0, texCoord0);
    if (albedo.a < AlphaCutoff) {
        discard;
    }

    vec4 normalSample = texture(normals, texCoord0);
    vec4 specSample = texture(specular, texCoord0);
    float occlusion = normalSample.b;
    float smoothness = specSample.r;
    bool isMetal = specSample.g >= (230.0 / 255.0);
    float metalness = isMetal ? 1.0 : 0.0;
    float emission = specSample.a;

    vec3 tintedAlbedo = albedo.rgb * vertexColor.rgb * ColorModulator.rgb;
    const float METAL_AMBIENT_FLOOR = 0.35;
    vec3 diffuse = tintedAlbedo * mix(1.0, METAL_AMBIENT_FLOOR, metalness) * occlusion;

    vec3 N = normalize(vNormal);
    vec3 V = normalize(vViewDir);
    vec3 specularTint = isMetal ? albedo.rgb : vec3(specSample.g);
    float shininess = mix(4.0, 300.0, smoothness);
    float specStrength = mix(0.1, 1.0, smoothness);
    float spec0 = pow(max(dot(N, normalize(Light0_Direction + V)), 0.0), shininess);
    float spec1 = pow(max(dot(N, normalize(Light1_Direction + V)), 0.0), shininess);
    vec3 specularColor = specularTint * (spec0 + spec1) * specStrength;

    vec3 emissiveColor = albedo.rgb * emission;

    vec4 color = vec4(diffuse + specularColor + emissiveColor, albedo.a * vertexColor.a * ColorModulator.a);
    color.rgb = mix(overlayColor.rgb, color.rgb, overlayColor.a);
    color *= lightMapColor;
    fragColor = linear_fog(color, vertexDistance, FogStart, FogEnd, FogColor);
}
