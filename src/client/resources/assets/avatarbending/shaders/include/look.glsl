#ifndef AVATARBENDING_LOOK_GLSL
#define AVATARBENDING_LOOK_GLSL

// What every look of the bending abilities shares (decision 139): where a pixel lies on its shape, the snapping that
// turns every surface into pixel art of the game's own grain, noise, and the inks. See client/look/Layer.java.

#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>
#include <minecraft:globals.glsl>

uniform sampler2D Sampler0; // the inks: a row per ink, six tones and an accent (client/look/Ink.java)

layout(location = 0) in vec3 vPos;
layout(location = 1) in vec4 vColor;
layout(location = 2) in vec2 vUv;
layout(location = 3) in vec2 vSize;
layout(location = 4) flat in ivec2 vCode;
layout(location = 5) in vec3 vNormal;

const float TAU = 6.28318530718;

float ticks() { return GameTime * 24000.0; }
int inkRow() { return vCode.x & 15; }
int form() { return (vCode.x >> 4) & 31; }
bool closedShape() { return ((vCode.x >> 12) & 1) != 0; }
float seed() { return float(vCode.y) * 0.173; }

// ------------------------------------------------------------------ noise

float hash1(float n) { return fract(sin(n) * 43758.5453); }

float hash2(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * 0.1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

float noise2(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash2(i), hash2(i + vec2(1.0, 0.0)), f.x), mix(hash2(i + vec2(0.0, 1.0)), hash2(i + vec2(1.0, 1.0)), f.x), f.y);
}

/** Two octaves, 0 to 1 round 0.5. */
float fbm2(vec2 p) { return noise2(p) * 0.66 + noise2(p * 2.07 + 17.3) * 0.34; }

/** The same, wrapping round after {@code wrap} steps in x, for closed shapes. */
float ringNoise(vec2 p, float wrap) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float x0 = mod(i.x, wrap), x1 = mod(i.x + 1.0, wrap);
    return mix(mix(hash2(vec2(x0, i.y)), hash2(vec2(x1, i.y)), f.x), mix(hash2(vec2(x0, i.y + 1.0)), hash2(vec2(x1, i.y + 1.0)), f.x), f.y);
}

/** Distance to the nearest cell point (x) and how much further the next one is (y): cells, scales, cracks. */
vec2 cells(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    float a = 8.0, b = 8.0;
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            vec2 g = vec2(float(x), float(y));
            vec2 o = vec2(hash2(i + g), hash2(i + g + 41.7));
            float d = length(g + o - f);
            if (d < a) { b = a; a = d; } else if (d < b) { b = d; }
        }
    }
    return vec2(a, b - a);
}

/** The distance to the nearest border between two cells: cracks as wide everywhere as they should be. */
float borders(vec2 p) {
    vec2 i = floor(p), f = fract(p), home = vec2(0.0), at = vec2(0.0);
    float a = 8.0;
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            vec2 g = vec2(float(x), float(y)), r = g + vec2(hash2(i + g), hash2(i + g + 41.7)) - f;
            float d = dot(r, r);
            if (d < a) { a = d; at = r; home = g; }
        }
    }
    a = 8.0;
    for (int y = -2; y <= 2; y++) {
        for (int x = -2; x <= 2; x++) {
            vec2 g = home + vec2(float(x), float(y)), r = g + vec2(hash2(i + g), hash2(i + g + 41.7)) - f, way = r - at;
            if (dot(way, way) > 1e-5) a = min(a, dot(0.5 * (at + r), normalize(way)));
        }
    }
    return a;
}

// ------------------------------------------------------------------ pixels

const float GRAINS[8] = float[8](8.0, 12.0, 16.0, 24.0, 32.0, 48.0, 64.0, 96.0);

struct Spot {
    vec2 uv;      // blocks, at the middle of the texel
    vec2 p;       // x -1 to 1 across, y 0 to 1 along
    vec3 pos;     // camera-relative
    vec3 normal;
    float facing; // 1 looking straight at the surface, 0 along it; below 0 from behind
    float end;    // 1 looking along the way v runs (into the end of a stream), 0 across it
    vec2 half_;   // half the width and the length, in blocks
    float grain;  // texels to a block here
};

/**
 * Where this pixel lies, moved to the middle of its texel. Far away the texels grow, so a small shape never shimmers;
 * very near they shrink (BLOCKS keeps those of the world's own pictures).
 * The position and the direction of the surface are carried along to the texel's middle by their slopes on the screen.
 */
Spot spot() {
    Spot s;
    vec2 dx = dFdx(vUv), dy = dFdy(vUv);
    float grain = GRAINS[(vCode.x >> 9) & 7];
#ifndef BLOCKS
    // right before the eye a texel would be as big as a tile: the nearer, the finer
    float tile = 1.0 / (grain * max(0.05, length(vPos)) * 0.028);
    if (tile > 1.0) grain *= exp2(ceil(log2(tile)));
#endif
    float foot = max(length(vec2(dx.x, dy.x)), length(vec2(dx.y, dy.y))) * grain;
    if (foot > 1.0) grain /= exp2(ceil(log2(foot)));
    s.grain = grain;
    s.uv = (floor(vUv * grain) + 0.5) / grain;
    vec2 off = s.uv - vUv;
    float det = dx.x * dy.y - dy.x * dx.y;
    vec2 move = vec2(0.0);
    if (abs(det) > 1e-12) {
        move = vec2(dy.y * off.x - dy.x * off.y, dx.x * off.y - dx.y * off.x) / det;
        float len = length(move);
        float most = 48.0;
        if (len > most) move *= most / len;
    }
    vec3 px = dFdx(vPos), py = dFdy(vPos), run = py * dx.x - px * dy.x;
    s.pos = vPos + px * move.x + py * move.y;
    float far = length(run) * length(vPos);
    s.end = far > 1e-12 ? abs(dot(run, vPos)) / far : 0.0;
    vec3 n = vNormal + dFdx(vNormal) * move.x + dFdy(vNormal) * move.y;
    s.normal = normalize(dot(n, n) > 1e-6 ? n : vec3(0.0, 1.0, 0.0));
    s.facing = dot(s.normal, -normalize(s.pos));
    s.half_ = max(vSize, vec2(1e-3));
    s.p = vec2(s.uv.x / s.half_.x, s.uv.y / s.half_.y);
    return s;
}

/**
 * 1 whole .. 0 gone: what comes too near the eye for its size breaks up, so nothing ever lies over the view like a sheet.
 * What a hand holds (bit 15) never does.
 */
float whole(Spot s) {
    if (((vCode.x >> 15) & 1) != 0) return 1.0;
    float r = min(0.55, closedShape() ? s.half_.x / 3.14159 : s.half_.x);
    return smoothstep(0.10 + 0.9 * r, 0.30 + 2.1 * r, length(s.pos));
}

// ------------------------------------------------------------------ inks

/** A tone of this shape's ink: 0 the outline to 5 white, 6 the accent. */
vec3 ink(int tone) { return texelFetch(Sampler0, ivec2(clamp(tone, 0, 7), inkRow()), 0).rgb; }

vec4 fogged(vec4 color) {
    return apply_fog(color, fog_spherical_distance(vPos), fog_cylindrical_distance(vPos), FogEnvironmentalStart, FogEnvironmentalEnd,
            FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
}

float fogAmount() {
    return total_fog_value(fog_spherical_distance(vPos), fog_cylindrical_distance(vPos), FogEnvironmentalStart, FogEnvironmentalEnd,
            FogRenderDistanceStart, FogRenderDistanceEnd) * FogColor.a;
}

#endif
