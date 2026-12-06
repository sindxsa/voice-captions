#version 330

in vec2 localPosition;
flat in vec2 halfSize;
flat in vec2 shape;
in vec4 vertexColor;

out vec4 fragColor;

void main() {
    float radius = min(shape.x, min(halfSize.x, halfSize.y));
    vec2 corner = abs(localPosition) - halfSize + radius;
    float distanceToEdge = length(max(corner, 0.0)) + min(max(corner.x, corner.y), 0.0) - radius;
    float aa = clamp(fwidth(distanceToEdge) * 0.5, 0.15, 1.0);
    float coverage = 1.0 - smoothstep(-aa, aa, distanceToEdge);
    if (shape.y > 0.0) {
        coverage *= smoothstep(-shape.y - aa, -shape.y + aa, distanceToEdge);
    }
    fragColor = vec4(vertexColor.rgb, vertexColor.a * coverage);
}
