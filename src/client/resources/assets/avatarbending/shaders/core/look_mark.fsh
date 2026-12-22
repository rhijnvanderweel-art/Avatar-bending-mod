#version 330
#extension GL_ARB_separate_shader_objects : require

// Marks on the ground (decision 139): scorches, frost, cracks, rings. They lie flat and are cut out in pixels; as they
// fade they crumble away. Colour: r light, g how far it has spread (0 to 1), b how hot it still is; alpha: how much is left.

#include <avatarbending:look.glsl>

layout(location = 0) out vec4 fragColor;

void main() {
    Spot s = spot();
    vec2 q = vec2(s.p.x, s.p.y * 2.0 - 1.0);
    float r = length(q), sd = seed(), gone = 1.0 - vColor.a, a = atan(q.y, q.x);
    float light = vColor.r, spread = max(0.05, vColor.g), hot = vColor.b;
    float grit = hash2(floor(s.uv * s.grain) + floor(sd * 5.0));
    int f = form();
    vec3 c;
    if (f == 0) {
        // a scorch: a star of soot with a grey heart, glowing in its cracks at first
        float rays = noise2(vec2(a * 3.4 + sd, 2.0)) * 0.5 + noise2(vec2(a * 9.0 + sd * 3.0, 5.0)) * 0.35;
        float edge = (0.42 + rays * 0.75) * spread;
        if (r > edge || grit < gone * 1.15 - 0.05 || (r > edge * 0.72 && grit < 0.35)) discard;
        vec2 w = cells(q * 3.2 + sd);
        c = r < edge * 0.45 ? ink(1) : ink(0);
        c *= light;
        if (w.y < 0.09 && hot > r * 0.9) c = ink(hot > r * 0.9 + 0.35 ? 6 : 6) * (0.6 + 0.4 * hot);
    } else if (f == 1) {
        // frost: ferns of ice reaching out from the middle
        float arm = abs(sin(a * 3.0 + sd + sin(r * 7.0) * 0.12));
        float fern = abs(sin(r * 22.0 - abs(sin(a * 3.0 + sd)) * 6.0));
        float edge = spread * (0.72 + 0.28 * noise2(vec2(a * 4.0 + sd, 1.0)));
        if (r > edge || grit < gone * 1.15 - 0.05) discard;
        float k = 1.0 - r / edge;
        bool line = arm < 0.10 + 0.05 * k || (fern < 0.34 && arm < 0.55 * k + 0.12);
        if (!line && grit > 0.25 + k * 0.75) discard;
        c = (line ? ink(5) : ink(grit > 0.6 * k ? 4 : 3)) * light;
    } else if (f == 2) {
        // cracks: a net of dark lines, widest in the middle
        vec2 w = cells(q * 3.6 + sd * 1.7);
        float edge = spread * (0.75 + 0.35 * noise2(vec2(a * 5.0 + sd, 3.0)));
        if (r > edge || w.y > 0.16 * (1.0 - r / edge) + 0.035 || grit < gone * 1.15 - 0.05) discard;
        c = ink(0) * light;
        if (hot > r * 0.8 + 0.1) c = ink(hot > r * 0.8 + 0.4 ? 4 : 3);
    } else if (f == 3) {
        // a ring running outwards, thinning
        float n = noise2(vec2(a * 6.0 + sd, spread * 4.0));
        float mid = spread * 0.94, d = (r - mid) / (0.11 * (1.0 - spread * 0.7) + 0.012);
        if (abs(d + (n - 0.5) * 1.1) > 1.0 || grit < gone * 1.3 - 0.1) discard;
        c = ink(d > 0.35 ? 5 : d > -0.3 ? 4 : 3) * max(light, hot);
    } else {
        // a wet patch
        float edge = spread * (0.66 + 0.34 * noise2(vec2(a * 2.6 + sd, 4.0)));
        if (r > edge || (r > edge * 0.8 && grit < 0.3) || grit < gone * 1.15 - 0.05) discard;
        c = ink(r > edge * 0.86 ? 4 : 2) * light;
    }
    fragColor = fogged(vec4(c, 1.0));
}
