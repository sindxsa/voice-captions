#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

in vec3 Position;
in vec2 UV0;
in vec4 Color;
in ivec2 UV1;

out vec2 localPosition;
flat out vec2 halfSize;
flat out vec2 shape;
out vec4 vertexColor;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    localPosition = UV0;
    halfSize = abs(UV0) - vec2(1.0);
    shape = vec2(float(UV1.x), float(UV1.y) / 16.0);
    vertexColor = Color * ColorModulator;
}
