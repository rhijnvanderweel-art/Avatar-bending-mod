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

// ------------------------------------------------------------------ pixels

const float GRAINS[8] = float[8](8.0, 12.0, 16.0, 24.0, 32.0, 48.0, 64.0, 96.0);

struct Spot {
    vec2 uv;      // blocks, at the middle of the texel
    vec2 p;       // x -1 to 1 across, y 0 to 1 along
    vec3 pos;     // camera-relative
    vec3 normal;
    float facing; // 1 looking straight at the surface, 0 along it; below 0 from behind
    vec2 half_;   // half the width and the length, in blocks
    float grain;  // texels to a block here
};

/**
 * Where this pixel lies, moved to the middle of its texel. Far away the texels grow, so a small shape never shimmers.
 * The position and the direction of the surface are carried along to the texel's middle by their slopes on the screen.
 */
Spot spot() {
    Spot s;
    vec2 dx = dFdx(vUv), dy = dFdy(vUv);
    float grain = GRAINS[(vCode.x >> 9) & 7];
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
    s.pos = vPos + dFdx(vPos) * move.x + dFdy(vPos) * move.y;
    vec3 n = vNormal + dFdx(vNormal) * move.x + dFdy(vNormal) * move.y;
    s.normal = normalize(dot(n, n) > 1e-6 ? n : vec3(0.0, 1.0, 0.0));
    s.facing = dot(s.normal, -normalize(s.pos));
    s.half_ = max(vSize, vec2(1e-3));
    s.p = vec2(s.uv.x / s.half_.x, s.uv.y / s.half_.y);
    return s;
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
