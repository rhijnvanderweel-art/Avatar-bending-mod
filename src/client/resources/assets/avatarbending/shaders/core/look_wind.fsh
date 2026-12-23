#version 330
#extension GL_ARB_separate_shader_objects : require

// Bending air (decision 139), painted in brush strokes as in the owner's symbols: white where the light falls, teal
// underneath, dry and streaked at the tail, and mostly see-through. Also mist and steam. Colour: r the light of the
// place, g how full the brush is, b how fast it runs; alpha: 1 whole .. 0 dried up.

#include <avatarbending:look.glsl>
#ifdef OIT
#include <minecraft:oit.glsl>
#endif

#ifndef OIT_ALPHA_ONLY
layout(location = 0) out vec4 fragColor;
#endif

const vec3 KEY = vec3(-0.500, 0.740, 0.450);
const float SHEER[4] = float[4](1.0, 0.62, 0.36, 0.17);

float sheer() { return SHEER[(vCode.x >> 13) & 3]; }

float lightOn(vec3 n) { return dot(normalize(mat3(ModelViewMat) * n), KEY); }

void put(int i, float alpha) {
    float a = clamp(alpha * sheer(), 0.0, 1.0);
    if (a < 0.02) discard;
#ifdef OIT_ALPHA_ONLY
    executeAlphaOnlyPhase(gl_FragCoord.z, a);
#else
    vec3 c = ink(i) * (0.34 + 0.66 * vColor.r);
    vec4 color = fogged(vec4(c, a));
#ifdef OIT_ACCUMULATE
    fragColor = sampleColorForAccumulation(color);
#else
    fragColor = color;
#endif
#endif
}

/** A brushed tone for a place lit {@code l}, on a stroke whose dark edge begins at {@code rim}. */
void brush(float l, float face, float rim, float k) {
    if (face < rim) put(l > 0.35 ? 3 : 1, 0.80 * k);
    else if (l > 0.40) put(5, 0.94 * k);
    else if (l > 0.02) put(4, 0.84 * k);
    else if (l > -0.36) put(3, 0.66 * k);
    else put(2, 0.60 * k);
}

void main() {
    Spot s = spot();
    float t = ticks(), sd = seed(), full = vColor.g, speed = vColor.b * 4.0, left = vColor.a * whole(s), gone = 1.0 - left;
    int f = form();
    vec3 eye = -normalize(s.pos);
    if (f == 0) {
        // a short dash of wind: pointed at both ends, its head (v = 1) thicker
        float y = s.p.y, w = pow(max(0.0, sin(3.14159 * pow(y, 1.5))), 0.8) * (1.0 - gone * 0.6);
        if (abs(s.p.x) > w) discard;
        put(abs(s.p.x) < w * 0.55 ? 5 : 3, 0.85 * left);
        return;
    }
    if (f == 1) {
        // a brush stroke along a line, lit as if it were round; v = 1 is where the brush is now
        float x = clamp(s.p.x, -1.0, 1.0), y = s.p.y;
        float bristle = noise2(vec2(x * 4.6 + sd * 3.1, s.uv.y * 0.55 - t * 0.10 * speed + sd));
        float fine = noise2(vec2(x * 11.0 + sd, s.uv.y * 1.3 - t * 0.16 * speed));
        // the tail runs dry: only some bristles still leave paint
        float dry = (1.0 - smoothstep(0.0, 0.55, y)) * (1.15 - full) + gone * 1.1;
        if (bristle * 0.65 + fine * 0.35 < dry * 0.92) discard;
        // frayed edges
        if (abs(x) > 0.90 - 0.16 * fine + 0.10) discard;
        vec3 n = s.normal * x + eye * sqrt(max(0.0, 1.0 - x * x));
        float rim = clamp(1.5 / (s.half_.x * s.grain), 0.0, 0.7);
        rim = sqrt(max(0.0, 1.0 - (1.0 - rim) * (1.0 - rim))) * 0.9;
        // (whitest at its head, where the brush is wet)
        brush(lightOn(n) * 0.85 + (bristle - 0.5) * 0.75 + 0.30 * smoothstep(0.62, 1.0, y), sqrt(max(0.0, 1.0 - x * x)), rim, mix(0.72, 1.0, full));
        return;
    }
    if (f == 2) {
        // a blade of air: x = 1 its keen edge, a hard white line; behind it the strokes thin out
        float x = s.p.x * 0.5 + 0.5;
        float along = s.uv.y;
        float n = noise2(vec2(along * 1.1 + sd, x * 2.0 - t * 0.14 * speed)) * 0.55 + noise2(vec2(along * 3.1 + sd, x * 2.6 - t * 0.22 * speed)) * 0.45;
        float ends = min(s.p.y, 1.0 - s.p.y);
        if (n + x * 0.95 < 0.62 + gone * 1.2 - full * 0.30 || ends < 0.004) discard;
        float px = 1.0 / (s.half_.x * 2.0 * s.grain);
        // leaving the hand, only its edge and a few strokes: what lies behind them would be a film over the view
        float film = smoothstep(0.9, 3.4, length(s.pos));
        if (x > 1.0 - max(0.12, px * 1.6)) put(5, 0.98);
        else if (x > 1.0 - max(0.26, px * 3.0)) put(4, 0.92 * mix(0.45, 1.0, film));
        else if (n > 0.66) put(5, 0.80 * mix(0.65, 1.0, film));
        else if (x > 0.45) put(3, 0.72 * film);
        else put(n > 0.5 ? 3 : 2, 0.50 * film);
        return;
    }
    if (f == 3) {
        // mist, steam, breath: heaped round lobes, flat tones, softly see-through, shrinking away one by one
        vec2 q = vec2(s.p.x, s.p.y * 2.0 - 1.0);
        float turn = sd * 2.7, best = -1.0;
        vec3 n = vec3(0.0, 0.0, 1.0);
        for (int i = 0; i < 6; i++) {
            float k = float(i), h = hash1(sd * 1.7 + k * 3.1), h2 = hash1(sd * 2.3 + k * 5.7);
            vec2 at = i == 0 ? vec2(0.0) : vec2(cos(turn + k * 1.2566), sin(turn + k * 1.2566)) * (0.40 + 0.18 * h);
            float r = i == 0 ? 0.54 : 0.25 + 0.17 * h2;
            r *= 1.0 - smoothstep(0.40 + 0.30 * h, 0.80 + 0.20 * h2, gone);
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
        float l = 0.50 + 0.38 * n.y - 0.16 * n.x + 0.16 * q.y;
        put(l > 0.70 ? 5 : l > 0.36 ? 4 : 3, (l > 0.70 ? 0.72 : l > 0.36 ? 0.58 : 0.44) * (1.0 - gone * gone) * (0.55 + 0.45 * full));
        return;
    }
    // a spinning shell (4): strokes of wind running round a closed body, nearly nothing between them
    float lanes = max(3.0, floor(s.half_.x * 1.5 + 0.5));
    float a = (s.p.x * 0.5 + 0.5) * lanes, y = s.uv.y;
    float n1 = ringNoise(vec2(a * 1.0, y * 2.1 + sd), lanes), n2 = ringNoise(vec2(a * 2.0 + 0.0, y * 5.2 + sd * 2.0), lanes * 2.0);
    float run = n1 * 0.62 + n2 * 0.38;
    float l = lightOn(s.normal);
    float px = 1.0 / s.grain;
    if (run < 0.12 + gone * 0.9) discard;
    float edge = 0.62 - full * 0.16;
    if (run > edge + 0.09) put(l > 0.30 ? 5 : l > -0.20 ? 4 : 3, 0.86);
    else if (run > edge) put(l > 0.25 ? 4 : l > -0.25 ? 3 : 2, 0.66);
    else if (s.facing < 0.22) put(l > 0.1 ? 4 : 2, 0.46);
    else put(l > 0.2 ? 4 : 3, 0.10 + 0.05 * full);
}
