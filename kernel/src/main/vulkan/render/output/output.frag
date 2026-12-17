#version 450
layout(push_constant) uniform Parameters { bool uFogEnabled; float uExposure; };

#include "fog.glsl"
#include "color.glsl"

layout(set = 1, binding = 0) uniform sampler2D uInput;
layout(location = 0) in vec2 uv;
layout(location = 0) out vec4 fragColor;

void main() {
    vec4 hdr = texture(uInput, uv);
    if (uFogEnabled) {
        vec4 fog = fogAtPixel(ivec2(gl_FragCoord.xy));
        float transmission = 1.0-fog.a;
        hdr.a = fog.a+hdr.a*transmission;
        hdr.rgb = (transmission*hdr.rgb+fog.rgb)/max(hdr.a,1e-8);
    }
    fragColor = displayOutput(vec4(toneMap(hdr.rgb, uExposure), hdr.a), gl_FragCoord.xy);
}
