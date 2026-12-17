#version 450
layout(push_constant) uniform Parameters { vec4 uMetrics; };
layout(set = 1, binding = 0) uniform sampler2D uEdges;
layout(set = 0, binding = 15) uniform sampler2D uArea;
layout(set = 0, binding = 16) uniform sampler2D uSearch;
layout(location=0) out vec4 weights;
#define SMAA_GLSL_4
#define SMAA_PRESET_HIGH
#define SMAA_RT_METRICS uMetrics
#include "SMAA.hlsl"

void main() {
    vec2 uv = gl_FragCoord.xy * uMetrics.xy;
    vec2 pixel;
    vec4 offsets[3];
    SMAABlendingWeightCalculationVS(uv, pixel, offsets);
    weights = SMAABlendingWeightCalculationPS(uv, pixel, offsets, uEdges, uArea, uSearch, vec4(0));
}
