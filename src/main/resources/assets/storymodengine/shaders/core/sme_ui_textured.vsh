#version 150

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in vec2 LocalPos;
in vec4 RectParams;
in vec4 GlyphParams;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec4 vColor;
out vec2 vUv;
out vec2 vLocalPos;
out vec4 vRectParams;
out vec4 vGlyphParams;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    vColor = Color;
    vUv = UV0;
    vLocalPos = LocalPos;
    vRectParams = RectParams;
    vGlyphParams = GlyphParams;
}
