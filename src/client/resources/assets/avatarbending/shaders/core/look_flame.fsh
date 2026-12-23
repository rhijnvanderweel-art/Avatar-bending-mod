#version 330
#extension GL_ARB_separate_shader_objects : require

// Living fire (decision 139). Cut out of its shape in crisp tones, white at the heart to a deep red rim, on the game's
// own pixel grid; the flames run along v. Colour: r how hot, g how ragged, b how fast; alpha: 1 burning .. 0 gone.

#include <avatarbending:look.glsl>

layout(location = 0) out vec4 fragColor;

vec3 heatTone(float h) {
    if (h > 0.84) return ink(5);
    if (h > 0.62) return ink(4);
    if (h > 0.36) return ink(3);
    if (h > 0.14) return ink(2);
    return ink(1);
}

void main() {
    Spot s = spot();
    float t = ticks(), sd = seed();
    float hot = vColor.r * 2.0 - 1.0, rag = vColor.g * 2.0, speed = vColor.b * 4.0;
    float left = vColor.a * whole(s), gone = 1.0 - left;
    float h;
    int f = form();
    if (f == 0 || f == 6 || f == 7) {
        // a closed body, hottest where it faces you, with a rim of deep red; long flames run along it (6: and its end
        // is torn into tongues of all lengths; 7: a coat, torn in front as well)
        // (on a big body the flames are bigger, not more)
        float fit = max(1.0, s.half_.x / (f == 0 ? 7.0 : 4.2));
        float around = max(5.0, floor(s.half_.x * 2.0 * 1.9 / fit + 0.5));
        float a = (s.p.x * 0.5 + 0.5) * around;
        float len = (f == 0 ? 1.6 : 0.85) / fit;
        speed /= sqrt(fit);
        a += sin(s.uv.y * 1.7 - t * 0.21 * speed + sd) * 0.45 * min(1.0, s.uv.y);
        float n = ringNoise(vec2(a, s.uv.y * len - t * 0.17 * speed + sd), around) * 0.6
                + ringNoise(vec2(a * 2.0, s.uv.y * len * 2.1 - t * 0.33 * speed + sd * 1.7), around * 2.0) * 0.4;
        float edge = 1.0;
        if (f != 0) {
            float k = fract(a), id = mod(floor(a), around);
            float lone = noise2(vec2(id * 7.3 + sd, t * 0.13 * speed));
            float tongue = 1.0 - pow(abs(2.0 * k - 1.0), 1.35);
            edge = 1.0 - rag * (0.18 + 0.62 * lone) * (1.0 - tongue) - rag * 0.30 * lone;
            edge = max(edge, 0.26 + 0.30 * lone);
            if (s.p.y > edge) discard;
            if (f == 7 && s.p.y < 0.07 + rag * 0.34 * hash1(id + sd * 3.1) * tongue + 0.05 * lone) discard;
        }
        if (gone > 0.0 && n < gone * 1.12 - 0.06) discard;
        if (!gl_FrontFacing) {
            // its inside is where it burns: white hot at the root, going over into red towards its end
            h = 0.92 - s.p.y * 0.70 + (n - 0.5) * 0.85 + hot * 0.6 - gone * 0.5;
            fragColor = fogged(vec4(heatTone(max(h, 0.16)), 1.0));
            return;
        }
        // (looking into its end every side lies along the view: there the flames burn as bright as they are)
        float end = smoothstep(0.60, 0.94, s.end), face = mix(clamp(s.facing, 0.0, 1.0), 0.62, end);
        h = sqrt(face) * 1.12 - 0.22 + (n - 0.5) * (0.35 + 0.75 * rag) + hot - gone * 0.55;
        if (f != 0) h -= s.p.y * mix(0.62, 0.34, end) + smoothstep(0.16, 0.0, edge - s.p.y) * 0.25;
        if (gone > 0.0 && n < gone * 1.12 + 0.03) h = min(h, 0.1);
        fragColor = fogged(vec4(heatTone(h), 1.0));
        return;
    }
    vec2 p = s.p;
    if (f == 1) {
        // a tongue: fat above its root, bending as it climbs, its tip breaking into licks
        float bend = sin(p.y * 3.4 - t * 0.33 * speed + sd) * 0.30 * p.y + sin(p.y * 7.1 - t * 0.55 * speed + sd * 2.3) * 0.12 * p.y;
        float w = pow(max(0.0, 1.0 - p.y), 0.72) * (0.62 + 0.38 * smoothstep(0.0, 0.22, p.y));
        float n = fbm2(vec2(p.x * 1.5 + sd, s.uv.y / max(0.25, s.half_.x) * 0.45 - t * 0.20 * speed));
        float d = abs(p.x - bend) / max(w, 1e-3);
        float cut = d + (n - 0.5) * (0.4 + 1.6 * p.y) * rag + gone * 1.1;
        if (cut > 1.0 || p.y < 0.0) discard;
        h = 1.0 - cut * 0.80 - p.y * 0.46 + hot;
    } else if (f == 2) {
        // a blade or crescent: hot along its leading edge (x = 1), tearing into licks behind
        float n = fbm2(vec2(p.x * 1.4 - t * 0.10 * speed + sd, s.uv.y * clamp(0.62 / s.half_.x, 0.9, 6.0) + sd * 0.7 - t * 0.05 * speed));
        float ends = sin(clamp(p.y, 0.0, 1.0) * 3.14159);
        float back = 1.0 - 2.0 * pow(ends, 0.55) * (0.62 + 0.55 * n * rag) * (1.0 - gone);
        if (p.x < back || p.x > 1.0) discard;
        float k = (p.x - back) / max(1e-3, 1.0 - back);
        h = k * 1.15 - 0.12 + hot - gone * 0.4;
    } else if (f == 3) {
        // an ember: a little diamond, white in the middle
        float d = abs(p.x) + abs(p.y * 2.0 - 1.0);
        if (d > left) discard;
        h = 1.0 - d * 0.9 + hot;
    } else if (f == 4) {
        // a puff seen as a round flame, rolling: noise eats it from its edge inwards
        vec2 q = vec2(p.x, p.y * 2.0 - 1.0);
        float r = length(q);
        float n = fbm2(q * 1.9 + vec2(sd, sd * 0.7 - t * 0.12 * speed));
        float cut = r + (n - 0.5) * 0.9 * rag + gone * 0.9;
        if (cut > 0.95) discard;
        h = 1.05 - cut * 1.05 + hot;
    } else if (f == 8) {
        // a cut blade of solid fire: a dark ridge (x = -1) to a white edge (x = 1), light running along it
        float k = p.x * 0.5 + 0.5;
        float n = fbm2(vec2(k * 1.6 + sd, s.uv.y * 2.6 - t * 0.22 * speed));
        if (gone > 0.0 && n < gone * 1.2 - 0.1) discard;
        float run = smoothstep(0.86, 1.0, sin(s.uv.y * 4.2 - t * 0.55 * speed + sd));
        h = 0.34 + 0.62 * smoothstep(0.40, 0.92, k) + 0.34 * smoothstep(0.34, 0.06, k) + (n - 0.5) * 0.7 * rag + run * 0.35 + hot + 0.12 * p.y;
    } else if (f == 11) {
        // a mane: licks standing off a hot root (x = 1), leaning back along v and running with it
        float q = (1.0 - p.x) * 0.5, fq = 0.62 / s.half_.x;
        float along = s.uv.y * fq - q * 0.95 - t * 0.055 * speed + sd, id = floor(along), k = fract(along);
        float lone = noise2(vec2(id * 5.3 + sd, t * 0.11 * speed)), ends = sin(clamp(p.y, 0.0, 1.0) * 3.14159);
        float reach = (0.30 + 0.75 * lone) * pow(1.0 - abs(2.0 * k - 1.0), 0.75) * (0.35 + 0.65 * ends) + 0.10;
        reach *= left;
        if (q > reach || p.y > 1.0 || p.y < 0.0) discard;
        h = 0.98 - q / max(reach, 1e-3) * 0.55 - q * 0.5 + hot;
    } else if (f == 9) {
        // a plain strand of light: strings, shafts, the hearts of beams; it breaks up as it goes
        float n = noise2(vec2(s.uv.y * 2.4 + sd, 3.0));
        if (gone > 0.0 && n < gone * 1.15) discard;
        h = 1.0 - min(1.0, abs(vUv.x) / max(vSize.x, 1e-3)) * 0.45 + hot;
    } else if (f == 10) {
        // the four-pointed star of the ability symbols: a white heart and golden arms, solid; the hotter, the more of it white
        vec2 z = abs(vec2(p.x, p.y * 2.0 - 1.0));
        float d = pow(z.x, 0.5) + pow(z.y, 0.5);
        if (d > 1.0) discard;
        fragColor = fogged(vec4(d < 0.66 + 0.4 * hot ? ink(5) : ink(d < 0.90 ? 6 : 3), 1.0));
        return;
    } else {
        // a flat sheet of fire running along v (rings and carpets): licks on its outer edge (x = 1)
        float n = fbm2(vec2(p.x * 1.5 - t * 0.14 * speed + sd, s.uv.y * 1.9 + sd));
        float edge = 1.0 - gone * 1.9 - n * 1.1 * rag * 0.5;
        if (p.x > edge || p.x < -1.0 + gone * 1.6 * n) discard;
        h = 0.95 - max(0.0, (p.x - edge + 1.0)) * 0.9 + hot;
    }
    fragColor = fogged(vec4(heatTone(h), 1.0));
}
