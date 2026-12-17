#include "grid.glsl"

// 反射矩阵把接收面的另一侧展开到主相机的投影空间
mat4 mirrorView(vec3 point, vec3 n) {
    mat4 reflection = mat4(mat3(1.0)-2.0*outerProduct(n,n));
    reflection[3].xyz = 2.0*dot(point,n)*n;
    return uView*reflection;
}

// 各区域内部沿用双线性权重。边界正好落在采样点时，另一侧权重可能全为零
vec4 regionWeights(vec4 weights, vec4 region) {
    vec4 w = weights*region;
    if (dot(w,vec4(1)) == 0.0) w = region;
    return w/dot(w,vec4(1));
}

vec4 evaluate(vec3 line, vec4 x, vec4 y) {
    return line.x*x+line.y*y+line.z;
}

// 四条射线均落在同一面时，只在纹素网格确实分隔了样本的地方改变权重。
vec4 mirrorTexels(Grid g, vec4 x, vec4 y, uvec4 keys, vec4 weights) {
    if (g.w.z <= 0.0) return weights;
    uint oddU, oddV;
    vec3 u = texelLine(g.u,g.w,g.origin.x,g.span.x,oddU);
    vec3 v = texelLine(g.v,g.w,g.origin.y,g.span.y,oddV);
    vec4 denom = g.w.x*x+g.w.y*y+g.w.z;
    vec4 du = evaluate(u,x,y), dv = evaluate(v,x,y);
    if (any(greaterThanEqual(max(abs(du),abs(dv)),denom))) return weights;
    // 各轴只跨一条边时，用射线命中的纹素奇偶性分组。重投影误差可能把边界样本分到另一侧
    uvec4 change = keys ^ (oddU | (oddV<<1));
    vec4 a = 1.0-vec4(change&1u), b = 1.0-vec4((change>>1)&1u);
    bool cutU = any(notEqual(a,a.xxxx));
    bool cutV = any(notEqual(b,b.xxxx));
    if (!cutU && !cutV) return weights;
    if (cutU != cutV) {
        vec4 pos = cutU ? a : b;
        float area = halfArea(cutU ? u : v);
        return mix(regionWeights(weights,1.0-pos),regionWeights(weights,pos),area);
    }
    uint mu = halfMask(u), mv = halfMask(v);
    vec4 result = vec4(0);
    for (int k=0; k<4; ++k) {
        bool xPos = (k&1)!=0, yPos = (k&2)!=0;
        uint mask = (xPos ? mu : ~mu) & (yPos ? mv : ~mv) & 65535u;
        if (mask == 0u) continue;
        vec4 group = (xPos ? a : 1.0-a)*(yPos ? b : 1.0-b);
        // 没有代表样本时，仅按该象限的面积回退，保留其余象限的解析结果
        vec4 part = any(greaterThan(group,vec4(0))) ? regionWeights(weights,group) : weights;
        result += part*(float(bitCount(mask))/16.0);
    }
    return result;
}

// 命中面必须能解释实际发射点。透明裁切、极细轮廓和遮挡缺失会使平面预测失效
vec4 insideFace(Grid g, vec4 x, vec4 y) {
    vec4 bound = max(abs(evaluate(g.u,x,y)),abs(evaluate(g.v,x,y)));
    return step(bound,evaluate(g.w,x,y));
}

// 在读入四个 HDR 样本前确定其最终权重，减少投影计算期间需要保留的数据
vec4 resolveMirror(ivec2 pixel, ivec2 size, vec3 P, vec3 n, vec2 a, vec2 b,
                   uvec4 keys, vec4 weights) {
    uvec4 ids = keys>>2;
    bool single = all(equal(ids,ids.xxxx));
    if (single && ids.x == 0u) return weights;

    mat4 view = mirrorView(P,n);
    vec2 center = vec2(pixel)+0.5;
    vec4 x = vec4(a.x,b.x,a.x,b.x)-float(pixel.x);
    vec4 y = vec4(a.y,a.y,b.y,b.y)-float(pixel.y);
    if (single) {
        Grid g = projectGrid(ids.x,vec2(size),center,view);
        return mirrorTexels(g,x,y,keys,weights);
    }

    // 最多四个不同的面。遮挡用同一个子像素网格竞争，每个面只投影一次
    mat4x3 order;
    uvec4 masks = uvec4(0);
    vec4 observed = vec4(-1e24), nearest = vec4(-1e24);
    float firstSupport = 0.0, secondSupport = 0.0;
    for (int k=0; k<4; ++k) {
        uint id = ids[k];
        if ((k>0 && id==ids.x) || (k>1 && id==ids.y) || (k>2 && id==ids.z)) continue;
        vec4 group = vec4(equal(ids,uvec4(id)));
        float support = dot(weights,group);
        secondSupport = max(secondSupport,min(firstSupport,support));
        firstSupport = max(firstSupport,support);
        if (id == 0u) {
            // 未命中的背景也占面积，优先级最低
            masks[k] = 65535u;
            order[k] = vec3(0,0,-1e24);
            continue;
        }
        Grid g = projectGrid(id,vec2(size),center,view);
        masks[k] = coverageMask(g);
        order[k] = g.order;
        vec4 z = evaluate(g.order,x,y);
        nearest = max(nearest,mix(vec4(-1e24),z,greaterThan(insideFace(g,x,y),vec4(0.5))));
        observed = mix(observed,z,equal(ids,uvec4(id)));
    }
    for (int i=0; i<3; ++i) {
        for (int j=i+1; j<4; ++j) {
            uint overlap = masks[i] & masks[j];
            if (overlap == 0u) continue;
            vec3 line = order[i]-order[j];
            uint first = line == vec3(0) ? (ids[i] < ids[j] ? 65535u : 0u) : halfMask(line);
            masks[i] &= ~overlap | first;
            masks[j] &= ~overlap | ~first;
        }
    }
    vec4 areas = vec4(bitCount(masks))*(1.0/16.0);
    vec4 result = weights*(1.0-dot(areas,vec4(1)));
    for (int i=0; i<4; ++i) {
        result += areas[i]*regionWeights(weights,vec4(equal(ids,uvec4(ids[i]))));
    }
    // 双面交界保持解析权重。其余面的贡献逐渐变大时，连续降低对边界预测的信任
    float extra = 1.0-firstSupport-secondSupport;
    bvec4 wrong = greaterThan(nearest-observed,max(abs(observed),vec4(1e-6))*1e-4);
    float confidence = (1.0-0.42*smoothstep(0.0,0.20,extra))
                     * (1.0-smoothstep(0.0,0.7,dot(weights,vec4(wrong))));
    return mix(weights,result,confidence);
}

vec4 cornerWeights(vec2 f) {
    return vec4(1.0-f.x,f.x,1.0-f.x,f.x) * vec4(1.0-f.y,1.0-f.y,f.y,f.y);
}

vec3 mirrorColor(ivec2 pixel, float depth, vec3 Ng, vec3 P, vec3 N, vec3 localColor, vec3 weight) {
#ifdef DT_NATIVE
    // 主像素就是一条真实射线的发射点。先用两次聚集读取检查十字邻域。
    vec3 primary = toneMap(localColor+weight*texelFetch(uReflection,pixel,0).rgb,uExposure);
    ivec2 size = textureSize(uReflection,0);
    vec2 scale = 1.0/vec2(size);
    uvec4 lo = textureGather(uReflectionFace,vec2(pixel)*scale,0).wzxy;
    uvec4 hi = textureGather(uReflectionFace,vec2(pixel+1)*scale,0).wzxy;
    uint hit = lo.w;
    uvec4 adjacent = uvec4(lo.z,hi.y,lo.y,hi.z);
    if (hit == 0u || adjacent == uvec4(hit)) return primary;

    // 只向同一平面上出现不连续的方向取样。相反两侧同时变化时固定优先左、下
    uvec4 s = textureGather(uFaceEdges,vec2(pixel)*scale,0).wzxy & FACE_MASK;
    uvec4 t = textureGather(uFaceEdges,vec2(pixel+1)*scale,0).wzxy & FACE_MASK;
    uvec4 owner = uvec4(s.z,t.y,s.y,t.z);
    uvec4 valid = mix(uvec4(hit),adjacent,equal(owner,s.wwww));
    bvec4 edge = notEqual(mix(valid,uvec4(hit),equal(valid,uvec4(0))),uvec4(hit));
    if (!any(edge)) return primary;
    ivec2 far = pixel + ivec2(edge.x ? -1 : edge.y ? 1 : 0, edge.z ? -1 : edge.w ? 1 : 0);
    uint x = edge.x ? lo.z : edge.y ? hi.y : hit;
    uint y = edge.z ? lo.y : edge.w ? hi.z : hit;
    uint corner = texelFetch(uReflectionFace,far,0).x;
    bool missing = (texelFetch(uFaceEdges,far,0).x & FACE_MASK) != s.w || corner == 0u;
    uvec4 keys = uvec4(hit,x,y,missing ? hit : corner) & ~PLANAR_RAY;

    // 保持实际投影位置。每轴给邻居 15% 的初始权重，供区域内插值与投影失配时使用
    vec4 kernel = resolveMirror(pixel,size,P,Ng,vec2(pixel),vec2(far),keys,cornerWeights(vec2(0.15)));
    if (missing) {
        kernel.x += kernel.w;
        kernel.w = 0.0;
    }
    vec3 result = primary*kernel.x;
    if (kernel.y > 0.0) result += kernel.y*toneMap(localColor+weight*texelFetch(uReflection,ivec2(far.x,pixel.y),0).rgb,uExposure);
    if (kernel.z > 0.0) result += kernel.z*toneMap(localColor+weight*texelFetch(uReflection,ivec2(pixel.x,far.y),0).rgb,uExposure);
    if (kernel.w > 0.0) result += kernel.w*toneMap(localColor+weight*texelFetch(uReflection,far,0).rgb,uExposure);
    return result;
#else
    ivec2 size = textureSize(uReflection,0);
    ivec2 limit = textureSize(uGeometryNormal,0)-1;
    float offset = uStride == 2.0 ? 0.5 : 0.0;
    ivec2 base = ivec2(floor((vec2(pixel)+offset)/uStride-0.5));
    vec2 grid = (vec2(base)+1.0)/vec2(size);
    // 统一为左下、右下、左上、右上的顺序。边界采样器在末行和末列钳位
    uvec4 sources = textureGather(uReflectionFace,grid,1).wzxy;
    uvec4 keys = textureGather(uReflectionFace,grid,0).wzxy;
    vec2 lo = floor((vec2(base)+0.5)*uStride), hi = floor((vec2(base)+1.5)*uStride);
    vec2 a = min(lo-offset,vec2(limit)), b = min(hi-offset,vec2(limit));
    vec2 f = clamp((vec2(pixel)-a)/max(b-a,vec2(1e-6)),0.0,1.0);
    uint receiver = (texelFetch(uFaceEdges,pixel,0).x & FACE_MASK) >> 2;
    bool planar = dot(N-Ng,N-Ng) < 1e-6 && sources == uvec4(receiver);
    if (planar && keys == keys.xxxx) {
        vec3 sampleColor = textureLod(uReflection,(vec2(base)+0.5+f)/vec2(size),0.0).rgb;
        return toneMap(localColor+weight*sampleColor,uExposure);
    }

    vec4 weights = cornerWeights(f);
    if (!planar) {
        // 接收面不连续时按真实射线位置重建，跨面样本须同时满足深度和法线约束
        vec3 plane = mat3(uView)*Ng;
        vec3 origin = reconstructViewPosition((vec2(pixel)+0.5)/vec2(limit+1),depth);
        float total = 0.0;
        vec3 sum = vec3(0);
        [[unroll]] for (int i=0; i<4; ++i) {
            ivec2 q = clamp(base+ivec2(i&1,i>>1),ivec2(0),size-1);
            vec4 sampleValue = texelFetch(uReflection,q,0);
            if (sampleValue.a <= 0.0) continue;
            ivec2 tap = min(ivec2((vec2(q)+0.5)*uStride),limit);
            float w = weights[i];
            if (uStride == 2.0 && (sources[i] & ORIGINAL_SAMPLE) != 0u) {
                uint k = 3u-((sources[i]>>29)&3u);
                tap = min(q*2+ivec2(k&1u,k>>1),limit);
                vec2 distanceWeight = max(1.0-abs(vec2(pixel-tap))*0.5,vec2(0));
                // 射线移到块边缘时，保留少量原始支持，避免整组权重突然归零
                w = max(w*0.4,distanceWeight.x*distanceWeight.y);
            }
            if ((sources[i] & RECEIVER_ID) != receiver) {
                // 以距离接收面的法向偏差判定，斜视平面上的线性深度本身就有梯度
                vec3 candidate = reconstructViewPosition((vec2(tap)+0.5)/vec2(limit+1),sampleValue.a);
                float delta = abs(dot(plane,candidate)-dot(plane,origin))/max(depth,1e-4);
                float agreement = dot(Ng,texelFetch(uGeometryNormal,tap,0).xyz);
                w *= smoothstep(0.96,0.999,agreement)*(1.0-smoothstep(0.0015,0.012,delta));
            }
            sum += w*toneMap(localColor+weight*sampleValue.rgb,uExposure);
            total += w;
        }

        // 四邻域被剔除过多时，孤立的反射样本归一化后会铺满整个像素
        // 在半分辨率的 3×3 内只补读另外五个位置，且必须属于同一接收面
        if (uStride == 2.0 && total < 0.85) {
            float support = 1.0-smoothstep(0.125,0.85,total);
            ivec2 home = pixel/2;
            ivec2 signXY = mix(ivec2(-1),ivec2(1),equal(home,base));
            const ivec2 ring[5] = ivec2[5](ivec2(-1,0), ivec2(0,-1),
                                          ivec2(-1,1), ivec2(1,-1), ivec2(-1,-1));
            for (int i=0; i<5; ++i) {
                ivec2 q = home + ring[i]*signXY;
                if (any(lessThan(q,ivec2(0))) || any(greaterThanEqual(q,size))) continue;
                uint source = texelFetch(uReflectionFace,q,0).y;
                if ((source & RECEIVER_ID) != receiver) continue;
                vec2 center = 2.0*vec2(q)+0.5;
                if ((source & ORIGINAL_SAMPLE) != 0u) {
                    uint k = 3u-((source>>29)&3u);
                    center = vec2(q*2+ivec2(k&1u,k>>1));
                }
                vec2 d = vec2(pixel)-min(center,vec2(limit));
                float w = max(0.0,1.0-dot(d,d)/15.0)*0.6*support;
                sum += w*toneMap(localColor+weight*texelFetch(uReflection,q,0).rgb,uExposure);
                total += w;
            }
        }
        return total>1e-5 ? sum/total : toneMap(localColor,uExposure);
    }

    vec4 kernel = resolveMirror(pixel,limit+1,P,Ng,max(a,vec2(0)),b,keys,weights);
    vec3 result = vec3(0);
    [[unroll]] for (int i=0; i<4; ++i) {
        ivec2 q = clamp(base+ivec2(i&1,i>>1),ivec2(0),size-1);
        result += kernel[i] * toneMap(localColor+weight*texelFetch(uReflection,q,0).rgb,uExposure);
    }
    return result;
#endif
}
