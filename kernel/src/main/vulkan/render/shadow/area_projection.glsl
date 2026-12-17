// 灯面所在的局部 XZ 平面为原点，Y 是到发光平面的距离。
// 对斜率作连续压缩，覆盖整个半球。格只筛选候选。
vec2 areaCoord(vec2 x, float h) {
    return 0.5 + 0.5*x/max(abs(x)+h,vec2(1e-15));
}

vec2 areaSlopes(vec2 x) {
    vec2 u = x*(2.0/uShadowGrid.x)-1.0;
    return u/max(1.0-abs(u),vec2(1e-15));
}

vec4 areaLimits(vec3 lo, vec3 hi, float r) {
    vec2 h = max(vec2(lo.y,hi.y),vec2(1e-15));
    vec2 a = (lo.xz-r)/mix(h.yy,h.xx,lessThan(lo.xz,vec2(r)));
    vec2 b = (hi.xz+r)/mix(h.xx,h.yy,lessThan(hi.xz,vec2(-r)));
    return vec4(a,b);
}

vec4 unionLimits(vec4 a, vec4 b) {
    return vec4(min(a.xy,b.xy),max(a.zw,b.zw));
}

uvec4 areaBounds(vec4 slopes) {
    vec4 uv = vec4(areaCoord(slopes.xy,1.0),areaCoord(slopes.zw,1.0));
    return min(uvec4(uv*uShadowGrid.x),uvec4(uShadowGrid.x-1));
}

// 面光只用第一层寻址方向，另外五层记录不同深度段的结束位置。
int areaBucket(uint depth, float side) {
    return clamp((int(depth)-int(shadowDepthKey(side)))>>8,0,4);
}
