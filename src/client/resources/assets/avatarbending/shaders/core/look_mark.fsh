#version 330
#extension GL_ARB_separate_shader_objects : require

// Marks on the ground (decision 139): scorches, frost, cracks, rings. They lie flat and are cut out in pixels; as they
// fade they crumble away. Colour: r light, g how far it has spread (0 to 1), b how hot it still is; alpha: how much is left.
// From form 5 on the mark is laid over the blocks (client/look/Decal.java): uv is the place in blocks from its middle.

#include <avatarbending:look.glsl>

layout(location = 0) out vec4 fragColor;

/** The same random numbers as client/look/Rand.java, bit for bit. */
float rnd(int seed, int i) {
    uint h = uint(seed) * 0x9E3779B9u + uint(i) * 0x6C8E9CF5u + 0x1234567u;
    h ^= h >> 16;
    h *= 0x85EBCA6Bu;
    h ^= h >> 13;
    h *= 0xC2B2AE35u;
    h ^= h >> 16;
    return float(h >> 8) / 16777216.0;
}

/** How far off its straight line a crack runs {@code d} blocks out (client/look/Rift.java). */
float bend(int sd, int row, float d) {
    float at = d / 0.8;
    int i = int(floor(at));
    return mix(rnd(sd, row + i), rnd(sd, row + i + 1), at - float(i)) * 2.0 - 1.0;
}

/**
 * The rift of client/look/Rift.java at a place: x how far inside a crack it is (in blocks, below 0 outside), y how far out
 * along that crack, 0 to 1.
 */
vec2 rift(vec2 w, float reach, float spread) {
    int sd = vCode.y;
    float a = atan(w.y, w.x), thick = 0.05 + 0.011 * reach;
    if (a < 0.0) a += TAU;
    int near = int(floor(a / TAU * 8.0));
    vec2 best = vec2(-1.0, 1.0);
    for (int n = -1; n <= 1; n++) {
        int k = (near + n + 8) % 8;
        float ang = (float(k) + 0.5 + (rnd(sd, k) - 0.5) * 0.6) / 8.0 * TAU, len = reach * (0.74 + 0.26 * rnd(sd, k + 16));
        vec2 d = vec2(cos(ang), sin(ang)), side = vec2(-d.y, d.x);
        float along = dot(w, d), across = dot(w, side), out_ = along / len;
        if (along > 0.0 && out_ < min(1.0, spread * 1.04)) {
            float in_ = thick * (1.0 - out_ * 0.85) - abs(across - bend(sd, 64 + k * 40, along) * min(0.45, along * 0.30));
            if (in_ > best.x) best = vec2(in_, out_);
        }
        // it forks twice, to either side
        for (int m = 0; m < 2; m++) {
            float from = len * (0.24 + 0.36 * rnd(sd, 400 + k * 2 + m)), turn = (m == 0 ? 1.0 : -1.0) * (0.55 + 0.45 * rnd(sd, 440 + k * 2 + m));
            vec2 root = d * from + side * bend(sd, 64 + k * 40, from) * min(0.45, from * 0.30);
            float l2 = len * (0.22 + 0.18 * rnd(sd, 480 + k * 2 + m));
            vec2 e = d * cos(turn) + side * sin(turn), v = w - root;
            float al = dot(v, e), f2 = al / l2;
            if (al < 0.0 || f2 > 1.0 || from + al > len * spread * 1.04) continue;
            float in_ = thick * 0.62 * (1.0 - f2 * 0.8) - abs(dot(v, vec2(-e.y, e.x)) - bend(sd, 600 + (k * 2 + m) * 20, al) * min(0.30, al * 0.4));
            if (in_ > best.x) best = vec2(in_, (from + al) / len);
        }
    }
    return best;
}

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
    } else if (f == 5) {
        // ground broken open: dark cracks with a chipped lip, whatever is under it shining through while it is hot
        vec2 w = s.uv, k = rift(w, s.half_.x, spread);
        if (abs(s.normal.y) < 0.5) {
            // down the face of a step only where it runs across that edge, not where it follows it
            vec2 n = s.normal.xz * 0.20;
            k.x = min(k.x, min(rift(w + n, s.half_.x, spread).x, rift(w - n, s.half_.x, spread).x) + 0.03);
        }
        float far = length(w), px = 1.0 / s.grain;
        // the plates right in the middle have come loose
        vec2 plate = cells(w * 0.95 + sd);
        float heart = (0.55 + 0.10 * s.half_.x) * min(1.0, spread * 2.5);
        if (far < heart * (0.8 + 0.4 * noise2(vec2(a * 2.0 + sd, 1.0)))) k.x = max(k.x, 0.055 * (1.0 - far / heart * 0.6) - plate.y * 0.55);
        k.x -= gone * (0.06 + 0.012 * s.half_.x);
        if (k.x < -px * 1.05 || (k.x < 0.0 && grit > 0.42)) discard;
        if (k.x < 0.0) c = vec3(0.30, 0.25, 0.20) * light;
        else if (hot > 0.02 && k.y < hot * 1.15 && k.x > px * 0.5) c = ink(k.x > px * 1.6 ? 5 : k.x > px * 1.0 ? 4 : 3);
        else c = vec3(0.085, 0.070, 0.075) * light;
    } else if (f == 6) {
        // a ring of broken ground: a crack that wanders round the circle, short ones branching off to both sides
        vec2 w = s.uv;
        float far = length(w), at = spread * s.half_.x, turn = atan(w.y, w.x) / TAU + 0.5, px = 1.0 / s.grain, thick = 0.075 + 0.012 * at;
        float steps = floor(at * 4.0) + 5.0, wander = (ringNoise(vec2(turn * steps, sd), steps) - 0.5) * min(0.7, 0.18 + 0.12 * at);
        float in_ = thick * (0.6 + 0.8 * ringNoise(vec2(turn * steps * 2.0, sd + 9.0), steps * 2.0)) - abs(far - at - wander);
        float arms = floor(at * 2.5) + 6.0, arm = floor(turn * arms), h = hash1(arm * 7.13 + sd), h2 = hash1(arm * 3.71 + sd * 2.0);
        float ang = (arm + 0.3 + 0.4 * h - 0.5 * arms) / arms * TAU, long_ = (h2 > 0.42 ? 1.0 : -1.0) * (0.25 + 0.55 * h) * min(1.2, 0.35 + 0.22 * at);
        float along = (far - at - wander) / long_, off = far * sin(turn * TAU - 0.5 * TAU - ang) + 0.16 * (noise2(vec2(far * 3.0, arm + sd)) - 0.5);
        if (along > 0.0 && along < 1.0) in_ = max(in_, thick * 0.75 * (1.0 - along * 0.8) - abs(off));
        in_ -= gone * 0.14;
        if (abs(s.normal.y) < 0.5) in_ -= 0.03;
        if (in_ < -px * 1.05 || (in_ < 0.0 && grit > 0.42)) discard;
        if (in_ < 0.0) c = vec3(0.30, 0.25, 0.20) * light;
        else if (hot > 0.02 && in_ > px * 0.4) c = ink(in_ > px * 1.4 ? 5 : in_ > px * 0.9 ? 4 : 3);
        else c = vec3(0.085, 0.070, 0.075) * light;
    } else {
        // a wet patch
        float edge = spread * (0.66 + 0.34 * noise2(vec2(a * 2.6 + sd, 4.0)));
        if (r > edge || (r > edge * 0.8 && grit < 0.3) || grit < gone * 1.15 - 0.05) discard;
        c = ink(r > edge * 0.86 ? 4 : 2) * light;
    }
    fragColor = fogged(vec4(c, 1.0));
}
