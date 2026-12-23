#version 330
#extension GL_ARB_separate_shader_objects : require

// Light (decision 139): laid over the picture like a thin bright veil, so gold light on grass stays gold (simply added it
// turned lime). Stepped like pixel art. Colour: rgb a tint over the ink's tones; alpha: how strong.

#include <avatarbending:look.glsl>
#ifdef OIT
#include <minecraft:oit.glsl>
#endif

#ifndef OIT_ALPHA_ONLY
layout(location = 0) out vec4 fragColor;
#endif

void main() {
    Spot s = spot();
    vec2 q = vec2(s.p.x, s.p.y * 2.0 - 1.0);
    float r = length(q), a = 0.0;
    int f = form();
    vec3 tone = ink(3);
    if (f == 0) {
        // a soft round halo in steps
        a = max(0.0, 0.97 - r);
        a = a * a * 0.95;
        a = floor(a * 14.0 + 0.45 * hash2(floor(s.uv * s.grain))) / 14.0;
        tone = mix(mix(ink(2), ink(3), 0.6), ink(4), smoothstep(0.45, 0.95, 1.0 - r));
    } else if (f == 1) {
        // a four-pointed star, the glint of the ability symbols
        vec2 z = abs(q);
        float d = pow(z.x, 0.52) + pow(z.y, 0.52);
        a = d < 0.62 ? 1.0 : d < 1.0 ? 0.55 : 0.0;
        tone = d < 0.62 ? ink(5) : ink(6);
    } else if (f == 2) {
        // a ring
        float d = abs(r - 0.86);
        a = d < 0.05 ? 1.0 : d < 0.12 ? 0.35 : 0.0;
        tone = ink(4);
    } else if (f == 3) {
        // a streak along v, brightest at its head (y = 1)
        float w = 1.0 - abs(s.p.x);
        a = clamp(w * 1.4, 0.0, 1.0) * smoothstep(0.0, 1.0, s.p.y);
        a = floor(a * 5.0 + 0.5) / 5.0;
        tone = mix(ink(3), ink(5), a);
    } else {
        // light lying on the ground
        a = max(0.0, 1.0 - r);
        a = floor(a * a * 8.0 + 0.5) / 8.0 * 0.7;
        tone = ink(3);
    }
    a *= vColor.a * whole(s) * (1.0 - fogAmount());
    if (a < 0.004) discard;
#ifdef OIT_ALPHA_ONLY
    executeAlphaOnlyPhase(gl_FragCoord.z, a);
#else
    vec4 color = vec4(tone * vColor.rgb, a);
#ifdef OIT_ACCUMULATE
    fragColor = sampleColorForAccumulation(color);
#else
    fragColor = vec4(color.rgb * a, a * 0.72);
#endif
#endif
}
