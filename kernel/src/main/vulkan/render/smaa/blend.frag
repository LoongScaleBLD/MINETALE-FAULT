#version 450
layout(location = 0) out vec4 color;
#include "blend.glsl"

void main() {
    color = blendColor(ivec2(gl_FragCoord.xy));
}
