#version 330
#extension GL_ARB_separate_shader_objects : require

// Puffs, crumbs and leaves (decision 139): round clouds shaded in three flat tones from above, crumbling into pixels as
// they age. Colour: a tint over the ink's tones (the ground's colour times the light); alpha: 1 whole .. 0 gone.

#include <avatarbending:look.glsl>

layout(location = 0) out vec4 fragColor;

void main() {
    Spot s = spot();
    float sd = seed(), gone = 1.0 - vColor.a * whole(s);
    int f = form();
    vec3 c;
    if (f <= 1) {
        // a drawn cloud: heaped round lobes, each lit from above, that shrink away one after the other. Form 1 is one of the
        // many that make a standing cloud: softer, or the whole would look like a heap of stones
        vec2 q = vec2(s.p.x, s.p.y * 2.0 - 1.0);
        float turn = sd * 2.7, best = -1.0;
        vec3 n = vec3(0.0, 0.0, 1.0);
        for (int i = 0; i < 7; i++) {
            float k = float(i), h = hash1(sd * 1.7 + k * 3.1), h2 = hash1(sd * 2.3 + k * 5.7);
            vec2 at = i == 0 ? vec2(0.0) : vec2(cos(turn + k * 1.0472), sin(turn + k * 1.0472)) * (0.40 + 0.16 * h);
            float r = i == 0 ? 0.56 : 0.26 + 0.17 * h2;
            r *= 1.0 - smoothstep(0.35 + 0.35 * h, 0.75 + 0.25 * h2, gone) - 0.25 * gone;
            vec2 d = q - at;
            float z2 = r * r - dot(d, d);
            if (r <= 0.0 || z2 < 0.0) continue;
            float z = sqrt(z2), high = z + (i == 0 ? 0.0 : 0.10 + 0.12 * h);
            if (high > best) {
                best = high;
                n = vec3(d, z) / r;
            }
        }
        if (best < 0.0) discard;
        float grit = fbm2(q * 4.0 + sd) - 0.5;
        float l = 0.46 + 0.40 * n.y - 0.14 * n.x + 0.16 * n.z + 0.16 * q.y + grit * 0.16;
        if (f == 1) c = ink(l > 0.92 ? 5 : l > 0.52 ? 4 : l > 0.16 ? 3 : 2);
        else c = ink(l > 0.86 ? 4 : l > 0.58 ? 3 : l > 0.30 ? 2 : 1);
    } else if (f == 2) {
        // a crumb's side
        float g = hash2(floor(s.uv * s.grain) + floor(vec2(sd * 3.0, sd * 7.0)));
        float side = s.normal.y > 0.5 ? 1.0 : s.normal.y < -0.5 ? 0.5 : 0.6 + 0.2 * abs(s.normal.z);
        c = vec3(side) * (0.82 + 0.3 * floor(g * 3.0) / 2.0);
    } else {
        // a leaf
        vec2 q = vec2(s.p.x, s.p.y * 2.0 - 1.0);
        if (abs(q.x) > (1.0 - q.y * q.y) * 0.8) discard;
        c = vec3(abs(q.x) < 0.2 ? 0.75 : 1.0);
    }
    fragColor = fogged(vec4(c * vColor.rgb, 1.0));
}
