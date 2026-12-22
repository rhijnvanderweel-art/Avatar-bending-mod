#ifndef SHIM_DYNAMICTRANSFORMS
#define SHIM_DYNAMICTRANSFORMS
layout(std140) uniform DynamicTransforms {
    mat4 ModelViewMat;
    vec4 ColorModulator;
};
#endif
