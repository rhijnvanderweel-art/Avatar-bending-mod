#version 330
#extension GL_ARB_separate_shader_objects : require

// The one vertex shader of every bending look (decision 139): it only passes on what client/look/Mesh.java wrote.

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>

layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Color;
layout(location = 2) in vec2 UV0;
layout(location = 3) in ivec2 UV1;
layout(location = 4) in ivec2 UV2;
layout(location = 5) in vec3 Normal;

layout(location = 0) out vec3 vPos;
layout(location = 1) out vec4 vColor;
layout(location = 2) out vec2 vUv;
layout(location = 3) out vec2 vSize;
layout(location = 4) flat out ivec2 vCode;
layout(location = 5) out vec3 vNormal;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    vPos = Position;
    vColor = Color;
    vUv = UV0;
    vSize = vec2(UV1) / 256.0;
    vCode = UV2;
    vNormal = Normal;
}
