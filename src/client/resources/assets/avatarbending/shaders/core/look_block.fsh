#version 330
#extension GL_ARB_separate_shader_objects : require

// Bent earth (decision 139): new shapes wearing the pictures of the world's own blocks, pixel for pixel as big as those of
// the ground, shaded like blocks from every side. Cut edges catch the light, dressed faces are pale, and while it is being
// bent light shines out of its cracks. Colour: the light of the place times the block's tint; alpha: how much is left before it crumbles.
// UV1 is the first pixel of the picture; the seed's lowest four bits are the picture's width (as a power of two).

#include <avatarbending:look.glsl>

uniform sampler2D Sampler1; // the game's one big picture of all blocks

layout(location = 0) out vec4 fragColor;

void main() {
    Spot s = spot();
    float size = float(1 << (vCode.y & 15)), sd = float(vCode.y >> 4) * 0.173, t = ticks();
    float heat = float((vCode.x >> 13) & 3) / 3.0, gone = 1.0 - vColor.a;
    int f = form();
    vec2 cell = floor(s.uv * s.grain);
    if (gone > 0.0 && hash2(cell + floor(sd * 9.0)) < gone * 1.15 - 0.05) discard;
    // the block's own picture, repeated every block; further off its smaller copies
    vec2 k = fract(s.uv);
    vec2 at = floor(vSize * 256.0 + 0.5) + vec2(k.x, 1.0 - k.y) * size;
    vec4 own = textureLod(Sampler1, at / vec2(textureSize(Sampler1, 0)), max(0.0, log2(size / s.grain)));
    if (own.a < 0.1) discard;
    vec3 n = s.normal, c = own.rgb;
    // lit like the game's blocks: full from above, half from below, the sides between them
    float flat_ = max(1e-4, n.x * n.x + n.z * n.z), side = (0.80 * n.z * n.z + 0.62 * n.x * n.x) / flat_;
    float shade = mix(side, n.y > 0.0 ? 1.0 : 0.5, n.y * n.y);
    if (f == 1) {
        // a cut edge: fresh stone that catches the light, chipped here and there
        float chip = hash2(cell + 3.0 + floor(sd * 5.0));
        c = mix(c, vec3(dot(c, vec3(0.34, 0.42, 0.24))) * vec3(1.10, 1.04, 0.90) + 0.05, chip < 0.75 ? 0.45 : 0.15);
        shade = min(1.12, shade * 1.30 + 0.06);
    } else if (f == 2) {
        // the broken inside: rougher and darker
        c *= 0.70 + 0.34 * hash2(cell + 11.0);
    } else if (f == 3) {
        // a dressed face, pale as cream like the tops in the symbols, the stone's own grain still in it
        float own_ = dot(c, vec3(0.34, 0.42, 0.24));
        c = mix(c, vec3(1.0, 0.945, 0.735) * (0.62 + 0.62 * own_), 0.72);
        shade = min(1.10, shade * 1.10 + 0.04);
    }
    c *= vColor.rgb * shade;
    if (heat > 0.0) {
        // cracks right through it, and the light of the bending in them
        vec2 at2 = s.uv + 0.22 * vec2(noise2(s.uv * 3.0 + sd), noise2(s.uv * 3.0 + sd + 31.0)), w = cells(at2 * 1.45 + sd * vec2(1.7, 2.3));
        float beat = 0.82 + 0.18 * sin(t * 0.22 + sd * 4.0), px = 1.0 / s.grain;
        float wide = (0.026 + 0.080 * heat) * beat * clamp(noise2(s.uv * 1.9 + sd + 57.0) * 4.0 - 1.55, 0.0, 1.25);
        if (wide < 0.012) w.y = 1.0;
        if (w.y < wide) c = ink(w.y < wide * 0.42 ? 5 : w.y < wide * 0.76 ? 4 : 3);
        else if (w.y < wide + px * 1.6) c *= 0.55;
    }
    fragColor = fogged(vec4(c, 1.0));
}
