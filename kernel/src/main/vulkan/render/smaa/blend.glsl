layout(set = 1, binding = 0) uniform sampler2D uColor;
layout(set = 1, binding = 1) uniform sampler2D uWeights;

vec4 sampleColor(ivec2 p) {
    vec4 c = texelFetch(uColor, p, 0);
#ifndef DT_DEPTH_IN_ALPHA
    // 主画面按预乘颜色混合，写回时还原直通 alpha
    c.rgb *= c.a;
#endif
    return c;
}

vec4 neighborDelta(ivec2 p, vec4 center) {
    vec4 tap = sampleColor(clamp(p, ivec2(0), textureSize(uColor, 0)-1));
#ifdef DT_DEPTH_IN_ALPHA
    if (tap.a <= 0.0) return vec4(0);
    float relative = abs(tap.a-center.a) / max(center.a, 0.0001);
    return vec4((tap.rgb-center.rgb) * (1.0-smoothstep(0.02, 0.1, relative)), 0);
#else
    return tap-center;
#endif
}

vec4 blendColor(ivec2 p) {
    ivec2 limit = textureSize(uColor, 0)-1;
    vec4 center = sampleColor(p);
#ifdef DT_DEPTH_IN_ALPHA
    if (center.a <= 0.0) return center;
#endif
    const ivec2 x = ivec2(1,0), y = ivec2(0,1);
    vec4 here = texelFetch(uWeights, p, 0);
    vec2 horizontal = vec2(texelFetch(uWeights, min(p+x,limit), 0).a, here.b);
    vec2 vertical = vec2(texelFetch(uWeights, min(p+y,limit), 0).g, here.r);
    bool alongX = max(horizontal.x,horizontal.y) > max(vertical.x,vertical.y);
    vec2 pair = alongX ? horizontal : vertical;
    if (pair.x+pair.y > 0.0) {
        ivec2 axis = alongX ? x : y;
        vec2 w = pair * pair / (pair.x+pair.y);
        center += w.x*neighborDelta(p+axis, center) + w.y*neighborDelta(p-axis, center);
    }
#ifndef DT_DEPTH_IN_ALPHA
    if (center.a > 0.0) center.rgb /= center.a;
#endif
    return center;
}
