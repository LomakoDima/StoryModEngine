#version 150

// Every per-rect parameter travels as a vertex attribute rather than a uniform, so an entire UI
// tree's boxes batch into one draw call instead of one call per box. The quad's own corners are
// already in screen space (the layout transform is applied on the CPU in UiRectBatch), which is
// what lets a rotated or scaled node batch alongside an untransformed one.
in vec3 Position;
in vec4 FillColor;
in vec4 BorderColor;
in vec4 GradientColor;
in vec2 LocalPos;
in vec4 RectParams;
in vec2 GradientDir;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec4 vFillColor;
out vec4 vBorderColor;
out vec4 vGradientColor;
out vec2 vLocalPos;
out vec4 vRectParams;
out vec2 vGradientDir;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    vFillColor = FillColor;
    vBorderColor = BorderColor;
    vGradientColor = GradientColor;
    vLocalPos = LocalPos;
    vRectParams = RectParams;
    vGradientDir = GradientDir;
}
