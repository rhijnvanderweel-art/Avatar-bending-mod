#version 330
#extension GL_ARB_separate_shader_objects : require

// The symbols of the bending moves (decision 139) on the screen. They are finer than the slots they stand in, so a pixel of
// the screen covers one and a bit of theirs, or several: it takes the mean of just what it covers, weighed by how much of
// each, where the game's own way would skip whole rows of them. Drawn larger than they are they keep their hard edges.

#include <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;

layout(location = 0) in vec2 texCoord0;
layout(location = 1) in vec4 vertexColor;

layout(location = 0) out vec4 fragColor;

void main() {
    ivec2 size = textureSize(Sampler0, 0);
    vec2 at = texCoord0 * vec2(size);
    vec2 halfPixel = max(fwidth(at), vec2(0.001)) * 0.5;
    vec2 lo = at - halfPixel, hi = at + halfPixel;
    ivec2 first = ivec2(floor(lo + 0.0005)), last = min(ivec2(ceil(hi - 0.0005)) - 1, first + 11);
    vec4 sum = vec4(0.0);
    float all = 0.0;
    for (int y = first.y; y <= last.y; y++) {
        float h = min(hi.y, float(y + 1)) - max(lo.y, float(y));
        for (int x = first.x; x <= last.x; x++) {
            float share = h * (min(hi.x, float(x + 1)) - max(lo.x, float(x)));
            vec4 c = texelFetch(Sampler0, clamp(ivec2(x, y), ivec2(0), size - 1), 0);
            // the mean is taken of light, not of numbers, or thin bright lines would go grey
            sum += vec4(c.rgb * c.rgb * c.a, c.a) * share;
            all += share;
        }
    }
    if (sum.a <= 0.0) discard;
    fragColor = vec4(sqrt(sum.rgb / sum.a), sum.a / all) * vertexColor * ColorModulator;
}
