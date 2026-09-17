#version 150

in vec3 Position;
in vec4 FillColor;
in vec4 BorderColor;
in vec4 GradientColor;
in vec2 LocalPos;
in vec4 RectParams;
in vec2 GradientDir;
in vec4 ShadowBox;
in vec3 ShadowParams;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec4 vFillColor;
out vec4 vBorderColor;
out vec4 vGradientColor;
out vec2 vLocalPos;
out vec4 vRectParams;
out vec2 vGradientDir;
out vec4 vShadowBox;
out vec3 vShadowParams;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    vFillColor = FillColor;
    vBorderColor = BorderColor;
    vGradientColor = GradientColor;
    vLocalPos = LocalPos;
    vRectParams = RectParams;
    vGradientDir = GradientDir;
    vShadowBox = ShadowBox;
    vShadowParams = ShadowParams;
}
