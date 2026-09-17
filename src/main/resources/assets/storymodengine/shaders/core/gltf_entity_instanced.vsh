#version 150
#extension GL_ARB_explicit_attrib_location : enable

#moj_import <light.glsl>
#moj_import <fog.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in vec3 Normal;

layout(location = 7) in mat4 InstanceModelView;
layout(location = 11) in mat3 InstanceNormalMatrix;
layout(location = 14) in ivec2 InstanceOverlay;
layout(location = 15) in ivec2 InstanceLight;

uniform sampler2D Sampler1;
uniform sampler2D Sampler2;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform int FogShape;

uniform vec3 Light0_Direction;
uniform vec3 Light1_Direction;

out float vertexDistance;
out vec4 vertexColor;
out vec4 lightMapColor;
out vec4 overlayColor;
out vec2 texCoord0;
out vec3 vNormal;
out vec3 vViewDir;

void main() {
    vec4 worldPosition = InstanceModelView * vec4(Position, 1.0);
    vec3 viewPosition = (ModelViewMat * worldPosition).xyz;

    gl_Position = ProjMat * vec4(viewPosition, 1.0);
    vertexDistance = fog_distance(mat4(1.0), viewPosition, FogShape);

    vec3 worldNormal = normalize(InstanceNormalMatrix * Normal);
    vertexColor = minecraft_mix_light(Light0_Direction, Light1_Direction, worldNormal, Color);
    lightMapColor = texelFetch(Sampler2, InstanceLight / 16, 0);
    overlayColor = texelFetch(Sampler1, InstanceOverlay, 0);
    texCoord0 = UV0;
    vNormal = worldNormal;
    vViewDir = normalize(-worldPosition.xyz);
}
