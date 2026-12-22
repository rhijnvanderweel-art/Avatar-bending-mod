#ifndef SHIM_FOG
#define SHIM_FOG
// Stand-in for the game's include of the same name: the same names, written for the preview.
layout(std140) uniform Fog {
    vec4 FogColor;
    float FogEnvironmentalStart;
    float FogEnvironmentalEnd;
    float FogRenderDistanceStart;
    float FogRenderDistanceEnd;
    float FogSkyEnd;
    float FogCloudsEnd;
};
float total_fog_value(float s, float c, float es, float ee, float rs, float re) {
    return max(clamp((s - es) / max(ee - es, 1e-3), 0.0, 1.0), clamp((c - rs) / max(re - rs, 1e-3), 0.0, 1.0));
}
vec4 apply_fog(vec4 color, float s, float c, float es, float ee, float rs, float re, vec4 fog) {
    return vec4(mix(color.rgb, fog.rgb, total_fog_value(s, c, es, ee, rs, re) * fog.a), color.a);
}
float fog_spherical_distance(vec3 p) { return length(p); }
float fog_cylindrical_distance(vec3 p) { return max(length(p.xz), abs(p.y)); }
#endif
