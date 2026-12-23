#version 330
#extension GL_ARB_separate_shader_objects : require

// Bending water (decision 139), painted like the owner's symbols: a dark rim, a blue body, a band of cyan and a white edge
// where the light falls, all of it running along v, with white foam. A little can be seen through it. Colour: r the light
// of the place, g how much foam, b how fast it runs; alpha: 1 whole .. 0 broken up into drops.

#include <avatarbending:look.glsl>
#ifdef OIT
#include <minecraft:oit.glsl>
#endif

#ifndef OIT_ALPHA_ONLY
layout(location = 0) out vec4 fragColor;
#endif

/** The light stands where the symbols have it: up and to the left, a little in front of the picture. */
const vec3 KEY = vec3(-0.500, 0.740, 0.450);
const float SHEER[4] = float[4](1.0, 0.62, 0.36, 0.17);

float sheer() { return SHEER[(vCode.x >> 13) & 3]; }

float lightOn(vec3 n) { return dot(normalize(mat3(ModelViewMat) * n), KEY); }

/** Writes tone {@code i}; the darker a tone, the more is seen through it. */
void put(int i, float alpha) {
    float a = clamp(alpha, 0.0, 1.0);
    if (a < 0.01) discard;
#ifdef OIT_ALPHA_ONLY
    executeAlphaOnlyPhase(gl_FragCoord.z, a);
#else
    // it never goes black at night: bent water has a shimmer of its own
    vec3 c = ink(i) * (0.24 + 0.76 * vColor.r);
    vec4 color = fogged(vec4(c, a));
#ifdef OIT_ACCUMULATE
    fragColor = sampleColorForAccumulation(color);
#else
    fragColor = color;
#endif
#endif
}

/** The tone and how solid it is for a place lit {@code l} (-1 to 1). */
void shade(float l) {
    float sh = sheer();
    if (l > 0.80) put(5, mix(1.0, 0.85, 1.0 - sh));
    else if (l > 0.64) put(4, 0.96 * mix(0.55, 1.0, sh));
    else if (l > 0.34) put(3, 0.90 * sh);
    else if (l > -0.16) put(2, 0.86 * sh);
    else put(1, 0.88 * sh);
}

/** True where the water is already gone while it breaks up into drops. */
bool broken(vec2 p, float gone) {
    if (gone <= 0.0) return false;
    vec2 w = cells(p);
    return w.x > (1.0 - gone) * 0.92;
}

void main() {
    Spot s = spot();
    float t = ticks(), sd = seed(), sh = sheer();
    float foam = vColor.g, speed = vColor.b * 4.0;
    int f = form();
    // (the shields are held right before the eye)
    float left = vColor.a * (f == 10 || f == 11 ? 1.0 : whole(s)), gone = 1.0 - left;
    vec3 eye = -normalize(s.pos);
    if (f == 0 || f == 1) {
        // a stream: a closed body (0), or a flat band that is lit as if it were round (1)
        float wide = max(s.half_.x, 1e-3), lanes, a, face;
        vec3 n;
        if (f == 0) {
            lanes = max(4.0, floor(wide * 2.0 * 2.2 + 0.5));
            a = (s.p.x * 0.5 + 0.5) * lanes;
            n = s.normal;
            face = s.facing;
        } else {
            lanes = 64.0;
            float x = clamp(s.p.x, -1.0, 1.0);
            a = asin(x) * 1.1 + 8.0;
            n = s.normal * x + eye * sqrt(1.0 - x * x);
            face = sqrt(1.0 - x * x);
        }
        if (broken(vec2(a * 1.3 + sd, s.uv.y * 3.2 - t * 0.08 * speed), gone)) discard;
        a += sin(s.uv.y * 2.3 - t * 0.16 * speed + sd) * 0.35;
        // long streaks running along it, and finer ones faster over them
        float n1 = ringNoise(vec2(a + sd * 0.0, s.uv.y * 0.62 - t * 0.13 * speed + sd), lanes);
        float n2 = ringNoise(vec2(a * 2.0, s.uv.y * 1.05 - t * 0.26 * speed + sd * 2.3), lanes * 2.0);
        float run = n1 * 0.55 + n2 * 0.45 - 0.5;
        float l = lightOn(n) + run * 0.95;
        // the thin dark rim round it
        float rim = f == 0 ? 0.30 : clamp(1.3 / (wide * s.grain), 0.0, 0.8);
        // (looking into the end of a stream there is no rim to see)
        rim = f == 0 ? rim * (1.0 - smoothstep(0.62, 0.95, s.end)) : sqrt(max(0.0, 1.0 - (1.0 - rim) * (1.0 - rim))) * 0.92;
        if (foam > 0.0) {
            vec2 w = cells(vec2(a * 1.5, s.uv.y * 1.9 - t * 0.17 * speed) + sd);
            float froth = foam * 1.35 + run * 0.9 - 0.34 + 0.12 * l;
            if (froth > 0.36 + w.x * 0.42) {
                put(face < rim ? 3 : l > 0.05 || w.x < 0.32 ? 5 : 4, mix(0.98, 0.7, 1.0 - sh));
                return;
            }
        }
        if (face < rim) {
            put(l > 0.62 ? 3 : l > 0.1 ? 1 : 0, 0.94 * mix(0.6, 1.0, sh));
            return;
        }
        shade(l);
        return;
    }
    if (f == 2) {
        // the face of a wave; v runs from its heel over the crest (0.31), round the lip (0.5) and down the hollow to its toe
        float big = pow(max(0.4, s.half_.y / 7.5), 0.6);
        float y = s.p.y, x = s.uv.x / big, v = s.uv.y / big;
        if (broken(vec2(x * 1.4 + sd, v * 1.6 + t * 0.05), gone)) discard;
        // long lines drawn up it and back over it, as the wave runs on under the water
        float bend = noise2(vec2(x * 0.9 + sd, v * 0.35)) * 1.1;
        float n1 = noise2(vec2(x * 2.6 + bend + sd, v * 0.24 + t * 0.050 * speed)), n2 = noise2(vec2(x * 6.4 + bend * 2.0 + sd, v * 0.42 + t * 0.09 * speed));
        float run = n1 * 0.58 + n2 * 0.42 - 0.5;
        vec2 w = cells(vec2(x * 2.4 + sd, v * 2.1 + t * 0.06 * speed));
        // the crest breaks white: tongues of foam hang down its back and drip off the lip
        float tongue = noise2(vec2(x * 2.9 + sd * 2.0, t * 0.04)) * 0.60 + noise2(vec2(x * 7.7 + sd, 3.0 + t * 0.03)) * 0.40;
        float l = lightOn(s.normal), ends = abs(s.p.x);
        // (down its back it ends in round heaps, not in fingers: whoever rides it has that under their feet)
        float heaps = noise2(vec2(x * 1.7 + sd * 3.0, t * 0.03)), back = 0.418 - heaps * heaps * 0.17 - tongue * tongue * 0.05, under = 0.500 + tongue * tongue * 0.10;
        if (y > back && y < under) {
            // heaps of foam, each white on top and blue in its folds
            float heap = l * 0.45 + 0.40 - w.x * 0.95 + run * 0.4;
            put(heap > 0.02 ? 5 : heap > -0.30 ? 4 : 3, 0.98);
            return;
        }
        if (y > 0.950 - tongue * 0.030 || y < 0.020 + tongue * 0.030 || ends > 0.985) {
            put(w.x < 0.50 ? 5 : 4, 0.97);
            return;
        }
        if (s.facing < 0.12) {
            put(y < back ? 0 : 1, 0.94);
            return;
        }
        if (y <= back) {
            // its back: rings of light falling behind the crest, long swelling bands of two blues bowed as the water runs, and
            // a few pointed strokes left behind
            float near = back - y, up = y / 0.432, sway = 0.55 * sin(v * 0.95 + sd + x * 0.35) + bend * 0.55;
            if (near < 0.018) { put(4, 0.95); return; }
            // (the rings follow the foam's edge, further off and thinner each time, and break up)
            float ring = near + 0.020 * n2 + 0.012 * sin(x * 3.1 + sd), torn = noise2(vec2(x * 1.35 + sd * 1.9, t * 0.02));
            bool first = abs(ring - 0.066) < 0.0085 && torn > 0.36, second = abs(ring - 0.128) < 0.0065 && torn < 0.52;
            if (first || second) { put(first && abs(ring - 0.066) < 0.0045 ? 5 : 4, 0.95); return; }
            float lane = x * 0.80 + sway, body = noise2(vec2(lane * 1.7 + sd, v * 0.16 + t * 0.020 * speed));
            int tone = near < 0.040 + 0.03 * run ? 3 : body < 0.42 - 0.12 * up ? 1 : body > 0.86 - 0.16 * up ? 3 : 2;
            for (int k = 0; k < 2; k++) {
                float at = lane * (k == 0 ? 1.0 : 1.7) + float(k) * 7.3, id = floor(at), h1 = hash1(id * 5.31 + sd + float(k)), h2 = hash1(id * 9.17 + sd * 1.7);
                if (h1 < 0.16) continue;
                // each starts under the crest and is left behind; then another one comes
                float go = fract(h2 + t * 0.0065 * speed * (0.8 + 0.4 * h1)), long_ = 0.20 + 0.16 * h1, mid = 1.02 - 1.25 * go, d = (up - mid) / long_;
                if (abs(d) > 1.0) continue;
                float wide = (k == 0 ? 0.20 : 0.13) * (1.0 - d * d) * (0.6 + 0.6 * h1), off = fract(at) - 0.5 - 0.22 * d;
                if (abs(off) < wide) tone = k == 1 && h1 > 0.66 ? 5 : abs(off) < wide * 0.35 && h1 > 0.5 ? 4 : 3;
            }
            put(tone, tone == 5 ? 0.96 : 0.93);
            return;
        }
        // the hollow: lit through under the lip, blue where it is deepest, white lines drawn up into the crest
        float deep = clamp(1.0 - abs(y - 0.79) / 0.15, 0.0, 1.0);
        float up = 0.30 - deep * 0.42 + run * 1.75;
        if (y < under + 0.016) put(3, 0.95);
        else if (up > 0.56) put(5, 0.95);
        else if (up > 0.42) put(4, 0.93);
        else if (up > 0.06) put(3, 0.92);
        else put(up > -0.36 ? 2 : 1, 0.92);
        return;
    }
    if (f == 3) {
        // a drop: a fat head (v = 1) and a thin tail
        float y = s.p.y, w = y > 0.68 ? sqrt(max(0.0, 1.0 - pow((y - 0.68) / 0.32, 2.0))) : pow(max(0.0, y / 0.68), 1.25);
        float x = s.p.x / max(w, 1e-3);
        if (abs(x) > 1.0 || w < 0.04) discard;
        put(x < -0.05 && y > 0.45 ? 5 : x < 0.45 ? 3 : 2, 0.96);
        return;
    }
    if (f == 4) {
        // a clot of foam: a few bubbles, shrinking away
        vec2 q = vec2(s.p.x, s.p.y * 2.0 - 1.0);
        float best = 9.0;
        for (int i = 0; i < 4; i++) {
            float k = float(i), a = sd + k * 1.7;
            vec2 at = i == 0 ? vec2(0.0) : vec2(cos(a), sin(a)) * 0.45;
            float r = (i == 0 ? 0.62 : 0.30 + 0.18 * hash1(sd + k)) * (1.0 - gone * (0.55 + 0.45 * hash1(sd * 1.3 + k)));
            best = min(best, length(q - at) - r);
        }
        if (best > 0.0) discard;
        put(q.y - q.x * 0.5 > -0.25 ? 5 : 4, 0.97);
        return;
    }
    if (f == 5) {
        // a crown of splashed water: a sheet along x, torn into fingers at its top (v = 1), a drop flying off each
        float fit = max(2.0, floor(s.half_.x * 2.0 * 2.3 + 0.5)), a = (s.p.x * 0.5 + 0.5) * fit, id = floor(a), k = fract(a);
        float h1 = hash1(id * 7.7 + sd * 1.3), h2 = hash1(id * 3.1 + sd * 2.9);
        float tall = 0.42 + 0.44 * h1, tongue = 1.0 - pow(abs(2.0 * k - 1.0), 1.7);
        float edge = tall * (0.45 + 0.55 * tongue) * (1.0 - gone * 0.55);
        float y = s.p.y;
        if (y > edge) {
            // the drop above the finger
            vec2 d = vec2((k - 0.5) * s.half_.x * 2.0 / fit, (y - (tall + 0.10 + 0.08 * h2)) * s.half_.y);
            float r = min(0.075, 0.26 * s.half_.x * 2.0 / fit) * (1.0 - gone * 0.6);
            if (length(d) > r) discard;
            put(d.x < 0.0 ? 5 : 3, 0.96);
            return;
        }
        if (gone > 0.0 && y < gone * 0.9 * (0.6 + 0.4 * h2)) discard;
        float run = noise2(vec2(a * 2.0 + sd, y * 2.2 - t * 0.10 * speed)) - 0.5;
        float lip = (edge - y) * s.half_.y;
        if (lip < 0.09) put(5, 0.98);
        else if (lip < 0.17) put(4, 0.95 * mix(0.6, 1.0, sh));
        else shade(0.30 + run * 1.3 - (1.0 - y) * 0.25 + (gl_FrontFacing ? 0.12 : -0.25));
        return;
    }
    if (f == 6) {
        // the swash behind a wave: a thin sheet running out over the ground, with a scalloped edge of foam where it turns
        float x = s.uv.x, y = s.p.y, long_ = s.half_.y * 2.0, side = abs(s.p.x);
        float bow = 0.150 * abs(sin(x * 1.15 + sd)) + 0.055 * abs(sin(x * 2.7 + sd * 2.3)) + 0.42 * side * side * side;
        float front = 0.985 - bow, back = 0.05 + 0.38 * noise2(vec2(x * 2.6 + sd, 1.7)) + 0.30 * side * side + 0.60 * gone * gone;
        float far = (front - y) * long_;
        if (far < 0.0 || y < back) discard;
        vec2 w = cells(vec2(x, y * long_) * 4.6 + sd);
        bool whole_ = w.x < (1.0 - gone) * 0.95;
        float lace = 0.085 + 0.130 * noise2(vec2(x * 2.1 + sd, 4.0));
        // the foam itself, and the thin line an earlier reach of it left
        if (far < lace && whole_) {
            put(far < lace * 0.72 ? 5 : 4, 0.95);
            return;
        }
        float old = far - 0.42 - 0.10 * sin(x * 1.9 + sd * 1.3);
        if (abs(old) < 0.032 && whole_ && noise2(vec2(x * 1.6 + sd, 9.0)) > 0.42) {
            put(4, 0.72);
            return;
        }
        float run = noise2(vec2(x * 5.4 + sd, y * long_ * 0.55 - t * 0.02));
        put(run > 0.70 ? 3 : run > 0.34 ? 2 : 1, (run > 0.70 ? 0.42 : 0.34) * left);
        return;
    }
    if (f == 8) {
        // foam swirling on the surface: arms winding out of the middle
        vec2 q = vec2(s.p.x, s.p.y * 2.0 - 1.0);
        float r = length(q), an = atan(q.y, q.x);
        float edge = 0.93 - 0.10 * noise2(vec2(an * 3.0 + sd, t * 0.05 * speed));
        if (r > edge || broken(q * 5.0 + sd, gone)) discard;
        float arm = fract((an / TAU) * 3.0 + log(max(r, 0.05)) * 0.75 - t * 0.030 * speed);
        float wide = 0.20 + 0.16 * noise2(vec2(an * 2.0 + sd, r * 5.0));
        bool white = arm < wide * (0.5 + foam) || r > edge - 0.07;
        if (!white && arm < wide + 0.18) put(3, 0.85 * sh);
        else if (white) put(5, 0.95);
        else if (r > 0.25) put(2, 0.55 * sh);
        else put(1, 0.75 * sh);
        return;
    }
    if (f == 9) {
        // a side of clear ice: a clean blue tone one can see through, a white ridge on its lit edge and a dark one opposite
        float edge = s.half_.x - abs(s.uv.x), px = 1.0 / s.grain;
        vec3 n = normalize(mat3(ModelViewMat) * s.normal);
        float l = dot(s.facing < 0.0 ? -n : n, vec3(-0.860, 0.440, 0.260)) + (s.p.y - 0.55) * 0.30;
        if (gone > 0.0 && cells(vec2(s.uv.x * 3.0, s.uv.y * 2.4) + sd).x < gone * 1.05) discard;
        float slant = s.uv.x * 0.9 + s.uv.y * 0.55, streak = fract(slant * 0.50 + sd * 0.61 + floor(l * 3.0) * 0.37);
        vec2 w = cells(vec2(s.uv.x * 1.6, s.uv.y * 0.9) + sd);
        int tone = l > 0.52 ? 5 : l > 0.24 ? 4 : l > -0.08 ? 3 : l > -0.52 ? 2 : 1;
        float thick = (tone == 5 ? 0.46 : tone == 4 ? 0.50 : tone == 3 ? 0.52 : 0.58) * sh;
        if (edge < px * 1.2) {
            tone = s.uv.x < 0.0 ? 5 : max(1, tone - 1);
            thick = s.uv.x < 0.0 ? 0.96 : 0.85;
        } else if (s.p.y < 0.20 && hash2(floor(s.uv * s.grain) + sd) > s.p.y / 0.20) {
            tone = 5;
            thick = 0.90;
        } else if (streak < 0.055 || (streak > 0.11 && streak < 0.135)) {
            tone = 5;
            thick = 0.72;
        } else if (w.y < 0.045) {
            tone = min(5, tone + 1);
            thick = 0.80;
        }
        put(tone, thick);
        return;
    }
    if (f == 10) {
        // the Tide Shield: the symbol's five-cornered plate, a white rim round a curling wave
        vec2 q = vec2(s.p.x, s.p.y * 2.0 - 1.0) * 1.03;
        vec2 m = vec2(abs(q.x), q.y);
        // (its corners rounded, as water has them)
        float d = -0.075 * log2(exp2(-(0.865 - dot(m, vec2(0.502, 0.865))) / 0.075) + exp2(-(0.769 - dot(m, vec2(0.962, -0.273))) / 0.075)
                + exp2(-(0.761 - dot(m, vec2(0.649, -0.761))) / 0.075));
        d = -d;
        float ripple = 0.012 * sin(atan(q.y, q.x) * 9.0 - t * 0.35);
        float px = 1.0 / (s.half_.x * s.grain), rim = max(0.085, px * 2.2) + 0.02 * foam;
        if (d + ripple > 0.0) discard;
        // blows tear holes in it, with foam round them
        vec2 h = cells(q * 2.1 + sd + vec2(0.0, t * 0.006));
        float hole = gone * 0.78;
        if (gone > 0.02 && h.x < hole && d < -rim) {
            if (h.x < hole - 0.07) discard;
            put(5, 0.95);
            return;
        }
        float l = lightOn(s.normal);
        if (d + ripple > -rim) {
            put(d + ripple > -px * 1.2 ? 3 : 5, 0.98);
            return;
        }
        // the wave of the symbol: its back rises from the left, the lip breaks over to the right and curls in
        float bob = 0.035 * sin(t * 0.11), clear = mix(1.0, smoothstep(0.05, 0.80, length(q)), 1.0 - sh);
        float grit = (noise2(q * 6.0 + vec2(sd - t * 0.05 * speed, 0.0)) - 0.5) * 0.11;
        vec2 c = q - vec2(0.30, 0.06 + bob);
        float r = length(c), a = atan(c.y, c.x);
        // the hollow winds inwards: its edge is a spiral
        float wind = r - 0.30 + 0.055 * (a + 0.6) + grit * 0.4;
        float back = 0.62 + bob - 1.05 * (q.x + 0.02) * (q.x + 0.02) * (q.x < 0.0 ? 1.0 : 1.35) + grit;
        float foot = -0.56 + 0.05 * sin(q.x * 6.0 - t * 0.14 * speed) + grit;
        bool wave = q.y < back && (wind > 0.0 || a < -1.9);
        if (q.y < foot - 0.10) put(1, 0.86 * sh * clear);
        else if (q.y < foot) put(5, 0.90 * mix(0.5, 1.0, sh) * clear);
        else if (!wave) {
            // behind it: calm deep water, lines of light sliding over
            float line = noise2(vec2(q.x * 2.0 - t * 0.03 * speed, q.y * 11.0 + sd));
            put(line > 0.80 ? 3 : r < 0.30 ? 1 : 2, (r < 0.30 ? 0.80 : 0.74) * sh * clear);
        } else {
            float under = back - q.y, lip = 0.17 + 0.10 * smoothstep(-0.4, 0.3, q.x) + grit * 1.6;
            if (under < lip || (wind < 0.075 && a > -0.5)) put(5, 0.96 * mix(0.5, 1.0, sh) * clear);
            else if (wind < 0.23 && a > -2.6) put(3, 0.88 * sh * clear);
            else if (under < lip + 0.08) put(4, 0.90 * mix(0.45, 1.0, sh) * clear);
            else if (q.x < -0.30 && under < lip + 0.34) put(3, 0.86 * sh * clear);
            else put(2, 0.84 * sh * clear);
        }
        return;
    }
    if (f == 12) {
        // a puddle: a thin film with a light rim, shrinking as it dries
        vec2 q = vec2(s.p.x, s.p.y * 2.0 - 1.0);
        float r = length(q), a = atan(q.y, q.x);
        vec2 round_ = vec2(cos(a), sin(a));
        float edge = (0.36 + 0.44 * noise2(round_ * 1.25 + sd) + 0.20 * noise2(round_ * 3.1 + sd * 1.7)) * (1.0 - gone * gone * 0.7);
        if (r > edge) discard;
        float line = noise2(vec2(q.x * 3.0 + sd, q.y * 13.0 - t * 0.02));
        if (r > edge - 1.4 / (s.half_.x * s.grain)) put(4, 0.62 * left);
        else if (line > 0.84) put(4, 0.60 * left);
        else put(line > 0.60 ? 2 : 1, 0.40 * left);
        return;
    }
    if (f == 11) {
        // the thin skin of water between the arms of the full moon's shield
        vec2 q = vec2(s.p.x, s.p.y * 2.0 - 1.0);
        float r = length(q), a = atan(q.y, q.x);
        float edge = 0.965 + 0.022 * sin(a * 12.0 + t * 0.3), px = 1.0 / (s.half_.x * s.grain);
        if (r > edge) discard;
        vec2 h = cells(q * 2.6 + sd);
        if (gone > 0.02 && h.x < gone * 0.8) discard;
        float run = ringNoise(vec2((a / TAU + 0.5) * 12.0 + r * 5.0, r * 6.0 - t * 0.05 * speed), 12.0);
        if (r > edge - max(0.030, px * 1.5)) put(5, 0.92);
        else if (r > edge - max(0.085, px * 3.0)) put(4, 0.62 * mix(0.6, 1.0, sh));
        else if (run > 0.70) put(4, 0.40 * sh);
        else put(run > 0.42 ? 3 : 2, (0.20 + 0.18 * r) * sh);
        return;
    }
    // a body of foam (7): white heaps, blue in their shade
    vec2 w = cells(vec2((s.p.x * 0.5 + 0.5) * max(3.0, floor(s.half_.x * 3.4 + 0.5)), s.uv.y * 1.7 - t * 0.09 * speed) + sd);
    if (gone > 0.0 && w.x > (1.0 - gone) * 1.0) discard;
    float l = lightOn(s.normal) + 0.35 - w.x * 0.55;
    if (s.facing < 0.20) put(l > 0.3 ? 4 : 2, 0.95);
    else put(l > 0.12 ? 5 : l > -0.22 ? 4 : l > -0.55 ? 3 : 2, 0.98);
}
