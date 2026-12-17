#include "coverage.glsl"
#include "project.glsl"

// 面内坐标乘以倒深度后在屏幕上线性变化。先算上下界，再保留最近两条边
// 极薄的面经常由同一轴的两个相反边界同时切入一个像素
uvec2 faceEdges(vec2 extent, vec2 dx, vec2 dy, float footprint) {
    vec3 f = vec3(vCoord, 1) * gl_FragCoord.w;
    vec3 ax = dFdx(f), ay = dFdy(f);
    vec2 bx = ax.z - ax.xy, by = ay.z - ay.xy;
    vec2 lower = 1.0 / max(abs(ax.xy)+abs(ay.xy), vec2(1e-25));
    vec2 upper = 1.0 / max(abs(bx)+abs(by), vec2(1e-25));
    vec2 lo = f.xy*lower, hi = (f.z-f.xy)*upper;
    bvec2 top = lessThan(hi, lo);
    vec2 x = mix(ax.xy*lower, bx*upper, top);
    vec2 y = mix(ay.xy*lower, by*upper, top);
    vec2 nearEdge = min(lo, hi), farEdge = max(lo, hi);
    // 窄面端点有三条近边。共享一对相对边的方向，存两个 8 位法向和三个 5 位距离
    vec2 uv = vUV * extent;
    bool constantMaterial = extent == vec2(1);
    uint id = (vFaceId << 2) | (constantMaterial ? 0u : texelParity(uv));
    if (min(farEdge.x,farEdge.y) < 1.0 && max(nearEdge.x,nearEdge.y) < 1.5) {
        if (farEdge.y < farEdge.x) {
            x = x.yx;
            y = y.yx;
            nearEdge = nearEdge.yx;
            farEdge = farEdge.yx;
        }
        vec3 distance = vec3(nearEdge.x,farEdge.x,nearEdge.y);
        uvec3 d = uvec3(round(clamp(distance*vec3(31,31,20),0.0,31.0)));
        uint axes = packEdge(x.x,y.x,0.0) | (packEdge(x.y,y.y,0.0)<<8);
        return uvec2(id | STRIP,axes | (d.x<<16) | (d.y<<21) | (d.z<<26) | STRIP);
    }
    bvec2 swapAxis = lessThan(farEdge.yx, nearEdge);
    x = mix(x, mix(bx*upper, ax.xy*lower, top).yx, swapAxis);
    y = mix(y, mix(by*upper, ay.xy*lower, top).yx, swapAxis);
    bool strip = min(farEdge.x, farEdge.y) <= 0.72 && max(nearEdge.x, nearEdge.y) > 2.45;
    vec2 face = min(nearEdge, farEdge.yx);
    vec2 code = clamp(face*120.0, 0.0, 180.0);

    if (constantMaterial) {
        if (code == vec2(180)) return uvec2(id,CONSTANT_INTERIOR);
        uint edges = packEdge(x.x,y.x,code.x) | (packEdge(x.y,y.y,code.y)<<16);
        return uvec2(id | (strip ? STRIP : 0u),edges);
    }

    // 几何边界优先
    // 透明裁切的边界还要覆盖相邻的背景像素，所以额外保留一像素
    vec2 phase = fract(uv);
    vec2 width = abs(dx) + abs(dy);
    vec2 invWidth = 1.0 / max(width, vec2(1e-25));
    vec2 tex = min(phase, 1.0-phase) * invWidth;
#ifdef DT_OPAQUE
    const float radius = 0.5;
#else
    const float radius = 1.5;
#endif
    bvec2 pick = bvec2(footprint <= 1.0 && face.x > 1.5 && width.x > 0.0 && tex.x < radius,
                       footprint <= 1.0 && face.y > 1.5 && width.y > 0.0 && tex.y < radius);
    vec2 signScale = mix(invWidth, -invWidth, greaterThan(phase, vec2(0.5)));
    x = mix(x, dx*signScale, pick);
    y = mix(y, dy*signScale, pick);
    vec2 texCode = mix(255.0-tex*100.0, 217.5-tex*25.0, greaterThan(tex, vec2(0.5)));
    code = mix(code, max(texCode, vec2(181.0)), pick);
    uint key = id | (strip ? STRIP : 0u);
    uint edges = packEdge(x.x,y.x,code.x) | (packEdge(x.y,y.y,code.y)<<16);
    return uvec2(key,edges == CONSTANT_INTERIOR ? edges+1u : edges);
}

// 斜视时像素可能只沿一个纹理轴跨过多个纹素；按每条分界的精确截面积积分，
// 保持短轴的细节，缩小程度更高时平滑交回已有 Mipmap。深度和裁切继续用原采样。
vec3 filterStripe(vec2 extent, vec2 dx, vec2 dy, float footprint, vec3 original) {
    vec2 width = abs(dx) + abs(dy);
    bool alongV = width.y > width.x;
    float major = max(width.x, width.y), minor = min(width.x, width.y);
    if (footprint <= 1.0 || major <= minor*2.0 || major >= 12.0) return original;
    vec2 n = alongV ? vec2(dx.y, dy.y) : vec2(dx.x, dy.x);
    float scale = alongV ? extent.y : extent.x;
    float center = (alongV ? vUV.y : vUV.x) * scale;
    vec2 endpoints = (alongV ? vBounds.yw : vBounds.xz) * scale;
    float lo = max(center - 0.5*major, min(endpoints.x, endpoints.y));
    float hi = min(center + 0.5*major, max(endpoints.x, endpoints.y));
    float remaining = halfArea(vec3(n, center-lo));
    vec4 sum = vec4(0);
    float start = floor(lo);
    int cells = int(clamp(ceil(hi) - start, 0.0, 13.0));
    for (int i = 0; i < cells; ++i) {
        float cell = start + float(i);
        float next = halfArea(vec3(n, center-min(cell+1.0, hi)));
        float t = (cell + 0.5) / scale;
        vec2 uv = alongV ? vec2(vUV.x, t) : vec2(t, vUV.y);
        vec4 texel = atlasFetch(uAtlas, vAtlasRegion, uv, 0);
        if (surfaceVisible(texel)) sum += (remaining-next) * vec4(texel.rgb, 1);
        remaining = next;
    }
    if (sum.a <= 1e-6) return original;
    float blend = smoothstep(1.0, 1.4, footprint) * (1.0-smoothstep(8.0,12.0,major))
                * smoothstep(2.0, 4.0, major/max(minor, 1e-5));
    return mix(original, sum.rgb/sum.a, blend);
}
