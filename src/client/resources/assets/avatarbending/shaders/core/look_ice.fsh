#version 330
#extension GL_ARB_separate_shader_objects : require

// Bending ice (decision 139): cut crystals, as in the owner's symbols. Every flat side is one clean tone, white where it
// faces the light and deep blue where it turns away, with a bright line down each ridge, cracks of light inside and a
// glint wandering along it. Colour: r the light of the place, g frost at the foot, b glints; alpha: how much is left.

#include <avatarbending:look.glsl>

layout(location = 0) out vec4 fragColor;

/** The light comes from the left: a crystal shows a white side and a blue one from wherever it is seen. */
const vec3 KEY = vec3(-0.860, 0.440, 0.260);

void put(vec3 c) {
    fragColor = fogged(vec4(c * (0.28 + 0.72 * vColor.r), 1.0));
}

void main() {
    Spot s = spot();
    float t = ticks(), sd = seed(), gone = 1.0 - vColor.a * whole(s);
    int f = form();
    if (f == 1) {
        // a snowflake: six feathered arms round a white heart; g: how far it has opened
        vec2 q = vec2(s.p.x, s.p.y * 2.0 - 1.0);
        float r = length(q), a = atan(q.y, q.x) + sd, wide = 1.0 / (s.half_.x * s.grain);
        float k = mod(a + TAU / 12.0, TAU / 6.0) - TAU / 12.0;
        float x = r * cos(k), y = abs(r * sin(k));
        float open = vColor.g;
        if (r > open || hash2(floor(s.uv * s.grain)) < gone * 1.2 - 0.05) discard;
        // the arm, its three pairs of side arms, the six-sided ring and the heart: how far outside the nearest of them
        float thin = max(0.030, wide * 0.9), d = y - max(0.052 * (1.0 - 0.45 * x), wide);
        for (int i = 0; i < 2; i++) {
            float at = i == 0 ? 0.36 : 0.63, len = i == 0 ? 0.30 : 0.23;
            vec2 e = vec2(x - at, y);
            float along = e.x * 0.5 + e.y * 0.866, off = abs(e.x * 0.866 - e.y * 0.5);
            d = min(d, max(off - thin, max(along - len, -along)));
        }
        d = min(d, r - 0.17);
        d = max(d, x - 0.97);
        if (d > wide * 1.05) discard;
        if (d > 0.0) put(ink(1));
        else if (r < 0.24) put(ink(5));
        else put(ink(sin(k) > 0.0 ? 2 : r < 0.60 ? 5 : r < 0.80 ? 4 : 3));
        return;
    }
    // one flat side of a crystal
    vec3 n = normalize(mat3(ModelViewMat) * s.normal);
    // both faces of a side are lit the same way (a broken shard shows its inside)
    if (s.facing < 0.0) n = -n;
    float l = dot(n, KEY), x = s.uv.x, y = s.p.y;
    vec2 w = cells(vec2(x * 2.3, s.uv.y * 1.25) + sd);
    if (gone > 0.0) {
        vec2 h = cells(vec2(x * 5.0, s.uv.y * 4.0) + sd);
        if (h.x < gone * 1.05) discard;
    }
    // clean planes: the light, a slow change along it, and large flaws inside
    l += (y - 0.60) * 0.26 + (0.40 - w.x) * 0.22;
    int tone = l > 0.62 ? 5 : l > 0.36 ? 4 : l > 0.08 ? 3 : l > -0.36 ? 2 : 1;
    float px = 1.0 / s.grain, edge = s.half_.x - abs(x);
    // the ridges: a line of light where the sides meet, on the lit side of each
    if (edge < px * 1.05) tone = x < 0.0 ? min(5, tone + 2) : max(0, tone - 1);
    else if (w.y < 0.045 && w.x > 0.25) tone = min(5, tone + 1);
    // frost over the foot
    float frost = vColor.g;
    if (frost > 0.0 && y < 0.34 * frost && hash2(floor(s.uv * s.grain) + sd) > y / (0.34 * frost)) tone = max(tone, 4);
    // a glint wandering up it
    float g = fract(t * 0.013 + sd * 0.37) * 2.6 - 0.8;
    if (vColor.b > 0.0 && abs(y + x * 0.55 - g) < 0.030 + 0.012 * vColor.b) tone = 5;
    put(ink(tone));
}
