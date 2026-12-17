#version 450

#include "../../lib/camera.glsl"
#include "../output/color.glsl"
#include "coverage.glsl"
#include "project.glsl"

layout(set=1,binding=0) uniform sampler2D uColor;
layout(set=1,binding=1) uniform sampler2D uAlbedo;
layout(set=1,binding=2) uniform sampler2D uNormal;
layout(set=1,binding=4) uniform sampler2D uDepth;
layout(set=1,binding=5) uniform usampler2D uFaceEdges;
layout(set=1,binding=7) uniform sampler2D uGeometryNormal;
layout(location=0) out vec4 fragColor;

const ivec2 taps[9] = ivec2[9](ivec2(0), ivec2(1,0), ivec2(-1,0), ivec2(0,1), ivec2(0,-1),
    ivec2(1,1), ivec2(-1,-1), ivec2(-1,1), ivec2(1,-1));

bool materialChange(ivec2 p, ivec2 q) {
    return texelFetch(uAlbedo,p,0) != texelFetch(uAlbedo,q,0)
        || texelFetch(uNormal,p,0) != texelFetch(uNormal,q,0)
        || texelFetch(uGeometryNormal,p,0).w != texelFetch(uGeometryNormal,q,0).w;
}

// 近似平行的两侧直接相减，第三条边限制端点的长度
// 遮挡竞争时另取三条边的公共掩码
uint endpoint(uint field, vec2 delta, out float area) {
    vec3 a = unpackEdge(field & 255u);
    vec3 c = unpackEdge((field>>8) & 255u);
    vec3 d = vec3((uvec3(field)>>uvec3(16,21,26)) & 31u) / vec3(31,31,20);
    float shift = dot(delta,a.xy);
    a.z = d.x + shift;
    vec3 b = vec3(-a.xy,d.y-shift);
    c.z = d.z + dot(delta,c.xy);
    area = max(halfArea(a)+halfArea(b)-1.0,0.0)*halfArea(c);
    return halfMask(a) & halfMask(b) & halfMask(c);
}

// 把样本中心处的两条边平移到待解析的像素；窄条的两个外半平面互斥，可以直接扣除面积
float faceArea(uvec2 data, vec2 delta) {
    if (isEndpoint(data)) {
        float area;
        endpoint(data.y,delta,area);
        return area;
    }
    uint u = data.y & 65535u, v = data.y >> 16;
    vec3 a = unpackEdge(u), b = unpackEdge(v);
    a.z += dot(delta,a.xy);
    b.z += dot(delta,b.xy);
    bool cutU = u < FACE_END && a.z < 0.5;
    bool cutV = v < FACE_END && b.z < 0.5;
    if (!cutU && !cutV) return 1.0;
    if (cutU && cutV) {
        if ((data.x & STRIP) != 0u) return max(halfArea(a) + halfArea(b) - 1.0, 0.0);
        return float(bitCount(halfMask(a) & halfMask(b))) / 16.0;
    }
    return halfArea(cutU ? a : b);
}

uint faceMask(uvec2 data, vec2 delta) {
    uint code = data.y;
    if (isEndpoint(data)) {
        float area;
        return endpoint(code,delta,area);
    }
    uint u = code & 65535u, v = code >> 16;
    vec3 a = unpackEdge(u), b = unpackEdge(v);
    a.z += dot(delta,a.xy);
    b.z += dot(delta,b.xy);
    uint mask = 65535u;
    if (u < FACE_END && a.z < 0.5) mask &= halfMask(a);
    if (v < FACE_END && b.z < 0.5) mask &= halfMask(b);
    return mask;
}

// 前景面本身连续，但另一采样点透出了后面的物体。仅接受确实隔开两点的纹素分界
float cutoutArea(ivec2 p, uvec2 fg, vec2 delta, vec2 direction, float fallback) {
    uint a = fg.y & 65535u, b = fg.y >> 16;
    if ((fg.x & STRIP) != 0u || max(a,b) < TEXEL_START) return fallback;
    vec3 u = unpackEdge(a), v = unpackEdge(b);
    // 若面的实际轮廓已经分隔了两个采样点，纹素变化不能再解释成透明裁切
    if ((a < FACE_END && u.z+dot(u.xy,direction) <= 0.01) ||
        (b < FACE_END && v.z+dot(v.xy,direction) <= 0.01)) return fallback;
    bool crossU = a >= TEXEL_START && u.z+dot(u.xy,direction) <= 0.01;
    bool crossV = b >= TEXEL_START && v.z+dot(v.xy,direction) <= 0.01;
    if (!crossU && !crossV) return fallback;
    u.z += dot(u.xy,delta);
    v.z += dot(v.xy,delta);
    if (!crossU) return halfArea(v);
    if (!crossV) return halfArea(u);

    // 斜向越过两条纹素线时，用同面相邻样本确认另两个象限是否也不透明
    ivec2 hi = textureSize(uFaceEdges,0)-1;
    bool opaqueU = false, opaqueV = false;
    for (int j=1; j<=4; ++j) {
        uint change = texelFetch(uFaceEdges,clamp(p+taps[j],ivec2(0),hi),0).r ^ fg.x;
        opaqueU = opaqueU || change == 1u;
        opaqueV = opaqueV || change == 2u;
    }
    if (opaqueU && opaqueV) return float(bitCount(halfMask(u) | halfMask(v)))/16.0;
    if (opaqueU) return halfArea(v);
    if (opaqueV) return halfArea(u);
    return float(bitCount(halfMask(u) & halfMask(v)))/16.0;
}

// 透视下是倒深度的相对斜率，正交下是负深度的斜率
vec2 depthGradient(ivec2 p, vec2 size, vec2 scale) {
    vec3 normal = mat3(uView) * texelFetch(uGeometryNormal,p,0).xyz;
    float denom = normal.z;
    if (isPerspective()) denom -= dot(normal.xy, (vec2(p)+0.5-0.5*size)*scale);
    return normal.xy * scale / (abs(denom) > 1e-6 ? -denom : 1.0);
}

vec2 pixelScale(ivec2 size) {
    return 2.0 / (vec2(uProjection[0][0],uProjection[1][1]) * vec2(size));
}

float centerWeight(ivec2 p, ivec2 q, ivec2 size, uvec2 center, uvec2 other) {
    vec2 d = vec2(q-p);
    float a = faceArea(center,vec2(0)), b = faceArea(other,-d);
    if (center.x == 0u) return 1.0 - (b <= 0.51 ? b : cutoutArea(q,other,-d,-d,0.0));
    if (other.x == 0u) return a < 1.0 ? a : cutoutArea(p,center,vec2(0),d,1.0);
    if (b == 0.0) return a;

    // 同一 Box 两个相邻面的投影在棱上互补。距离分别量化过，取两次解析结果的均值
    uint id0 = (center.x & FACE_MASK)>>2, id1 = (other.x & FACE_MASK)>>2;
    if ((id0-1u)/6u == (id1-1u)/6u && abs(a+b-1.0) <= 0.08) return 0.5*(a+1.0-b);

    float z0 = texelFetch(uDepth,p,0).r, z1 = texelFetch(uDepth,q,0).r;
    vec2 scale = pixelScale(size);
    vec2 da = depthGradient(p,vec2(size),scale), db = depthGradient(q,vec2(size),scale);
    // 两个倒深度之差同乘 z0*z1，避免相近倒数相减的精度损失
    if (isPerspective()) { da *= z1; db *= z0; }
    vec3 plane = vec3(da-db, z1-z0+dot(db,d));
    if (a == 1.0 && b == 1.0) {
        if (plane.z < 0.0) return 1.0-cutoutArea(q,other,-d,-d,0.0);
        if (dot(plane,vec3(d,1)) >= 0.0) return cutoutArea(p,center,vec2(0),d,1.0);
        return halfArea(plane);
    }
    // 邻面比中心更近却覆盖了大半像素时，它的外推与实际可见性矛盾。使用中心自己的边
    if (abs(plane.z) < 0.5*(abs(plane.x)+abs(plane.y)) && (a < 1.0 || b <= 0.51)) {
        uint ca = faceMask(center,vec2(0)), cb = faceMask(other,-d), closer = halfMask(-plane);
        uint mask = cb & (~ca | closer);
        // 竞争结果只受一条边限制时，保留该边的连续覆盖率
        if (mask == cb) return 1.0-b;
        if (mask == (~ca & 65535u)) return a;
        if (mask == closer) return halfArea(plane);
        return 1.0 - float(bitCount(mask))/16.0;
    }
    return plane.z >= 0.0 || b > 0.51 ? a : 1.0-b;
}

vec3 planeAt(ivec2 p, ivec2 q, vec2 size, vec2 scale) {
    float z = texelFetch(uDepth,q,0).r;
    if (z <= 0.0) return vec3(0,0,-1e20);
    float w = isPerspective() ? 1.0/z : 1.0;
    vec2 slope = depthGradient(q,size,scale)*w;
    return vec3(slope, (isPerspective() ? w : -z) + dot(slope,vec2(p-q)));
}

uint visiblePart(uint mask, uint center, vec3 plane, vec2 delta) {
    bool consistent = bitCount(mask) <= 8 || (plane.z <= 0.0 && dot(plane,vec3(delta,1)) > 0.0);
    if (center == 0u && bitCount(mask) > 8) return 0u;
    return mask & (~center | (consistent ? halfMask(plane) : 0u));
}

// 三面交界处，在同一子像素网格求解覆盖和遮挡，重叠区域只分配给最近面
vec4 junction(ivec2 p, ivec2 q, ivec2 r, ivec2 size, uvec2 center, uvec2 left, vec4 value) {
    uvec2 right = texelFetch(uFaceEdges,r,0).rg;
    vec2 scale = pixelScale(size);
    vec3 c = planeAt(p,p,vec2(size),scale);
    vec3 a = planeAt(p,q,vec2(size),scale);
    vec3 b = planeAt(p,r,vec2(size),scale);
    uint mc = center.x == 0u ? 0u : faceMask(center,vec2(0));
    uint ma = left.x == 0u ? 65535u : faceMask(left,vec2(p-q));
    uint mb = right.x == 0u ? 65535u : faceMask(right,vec2(p-r));
    ma = visiblePart(ma,mc,a-c,vec2(q-p));
    mb = visiblePart(mb,mc,b-c,vec2(r-p));
    uint overlap = ma & mb;
    if (overlap != 0u) {
        uint win = halfMask(a-b);
        ma &= ~overlap | win;
        mb &= ~overlap | ~win;
    }
    vec2 area = vec2(bitCount(ma),bitCount(mb))/16.0;
    return value + (texelFetch(uColor,q,0)-value)*area.x + (texelFetch(uColor,r,0)-value)*area.y;
}

vec4 texels(ivec2 p, ivec2 size, uvec2 data, uvec2 fields, vec4 center) {
    bool cutU = fields.x >= TEXEL_CUT, cutV = fields.y >= TEXEL_CUT;
    vec3 u = unpackEdge(fields.x), v = unpackEdge(fields.y);
    if (cutU != cutV) {
        vec3 line = cutU ? u : v;
        uint axis = cutU ? 1u : 2u;
        ivec2 dir = abs(line.x)>abs(line.y) ? ivec2(-sign(line.x),0) : ivec2(0,-sign(line.y));
        ivec2 q = clamp(p+dir,ivec2(0),size-1);
        if (((texelFetch(uFaceEdges,q,0).r ^ data.x) & ~STRIP) == axis) {
            if (!materialChange(p,q)) return center;
            return mix(texelFetch(uColor,q,0),center,halfArea(line));
        }
    }

    // 邻点可能同时越过两个方向的分界。奇偶性验证纹素，距离用于挑选同象限的代表色
    vec4 weights;
    if (cutU && cutV) {
        uint a = halfMask(u), b = halfMask(v);
        weights = vec4(0,bitCount(~a & b),bitCount(a & ~b),bitCount(~(a|b) & 65535u))/16.0;
    } else {
        float other = 1.0 - halfArea(cutU ? u : v);
        weights = vec4(0,cutU ? other : 0.0,cutV ? other : 0.0,0);
    }
    ivec4 choice = ivec4(0);
    vec4 best = vec4(-1);
    for (int k=1; k<=8; ++k) {
        ivec2 q = clamp(p+taps[k],ivec2(0),size-1);
        uint key = texelFetch(uFaceEdges,q,0).r;
        vec3 offset = vec3(q-p,1);
        float du = cutU ? dot(u,offset) : 1.0;
        float dv = cutV ? dot(v,offset) : 1.0;
        int region = int(du<0.0) + 2*int(dv<0.0);
        if (((key^data.x) & ~STRIP) != uint(region)) continue;
        float score = min(abs(du),abs(dv)) - (k>4 ? 0.2 : 0.0);
        if (score > best[region]) {
            best[region] = score;
            choice[region] = k;
        }
    }
    vec4 sum = center;
    for (int i=1; i<=3; ++i) {
        if (choice[i] == 0 || weights[i] <= 0.0) continue;
        ivec2 q = clamp(p+taps[choice[i]],ivec2(0),size-1);
        if (materialChange(p,q)) sum += (texelFetch(uColor,q,0)-center)*weights[i];
    }
    return sum;
}

vec4 resolve(ivec2 p, ivec2 size) {
    vec4 value = texelFetch(uColor,p,0);
    uvec2 data = texelFetch(uFaceEdges,p,0).rg;

    // 旋转布置四组 2×2 采样，同时得到十字邻域、四角及第二圈的八个位置
    vec2 inv = 1.0/vec2(size);
    uvec4 e = textureGather(uFaceEdges,(vec2(p)+vec2( 2, 1))*inv,0);
    uvec4 w = textureGather(uFaceEdges,(vec2(p)+vec2(-1, 0))*inv,0);
    uvec4 n = textureGather(uFaceEdges,(vec2(p)+vec2( 0, 2))*inv,0);
    uvec4 s = textureGather(uFaceEdges,(vec2(p)+vec2( 1,-1))*inv,0);
    uvec4 ids = uvec4(e.w,w.y,n.z,s.x) & FACE_MASK;
    uvec4 bits = uvec4(1,2,4,8) * uvec4(notEqual(ids,uvec4(data.x & FACE_MASK)));
    uint mask = bits.x | bits.y | bits.z | bits.w;
    if (mask == 0u) {
        // 窄条的中心样本可能不在十字邻域。沿投影的两条边补回确有覆盖的部分。
        uvec4 diagonal = uvec4(e.x,w.z,n.w,s.y);
        uvec4 axial = uvec4(w.x,e.z,s.w,n.y);
        uvec4 outer = uvec4(w.w,e.y,s.z,n.x);
        if (any(notEqual((diagonal|axial|outer) & STRIP, uvec4(0)))) {
            const ivec2 offsets[12] = ivec2[12](ivec2(1,1),ivec2(-1,-1),ivec2(-1,1),ivec2(1,-1),
                ivec2(-2,0),ivec2(2,0),ivec2(0,-2),ivec2(0,2),ivec2(-2,-1),ivec2(2,1),ivec2(1,-2),ivec2(-1,2));
            uvec4 flags = (diagonal>>31) | ((axial>>31)<<4) | ((outer>>31)<<8);
            uint candidates = flags.x | (flags.y<<1) | (flags.z<<2) | (flags.w<<3);
            ivec2 q = clamp(p+offsets[findLSB(candidates)],ivec2(0),size-1);
            uvec2 other = texelFetch(uFaceEdges,q,0).rg;
            float z = texelFetch(uDepth,p,0).r;
            if (((other.x^data.x) & FACE_MASK) != 0u && (z == 0.0 || texelFetch(uDepth,q,0).r < z)) {
                float area = faceArea(other,vec2(p-q));
                if (area > 0.0 && area <= 0.53) return mix(value,texelFetch(uColor,q,0),area);
            }
        }
        // 更细的斜线可能连续两格都没有中心采样。只接受足够长的直段，避免越过端点
        uvec4 distant = uvec4(texelFetch(uFaceEdges,min(p+ivec2(3,0),size-1),0).r,
                              texelFetch(uFaceEdges,max(p-ivec2(3,0),ivec2(0)),0).r,
                              texelFetch(uFaceEdges,min(p+ivec2(0,3),size-1),0).r,
                              texelFetch(uFaceEdges,max(p-ivec2(0,3),ivec2(0)),0).r);
        if (any(notEqual(distant & STRIP,uvec4(0)))) {
            uvec4 b = (distant>>31)*uvec4(1,2,4,8);
            ivec2 q = clamp(p+3*taps[findLSB(b.x|b.y|b.z|b.w)+1],ivec2(0),size-1);
            uvec2 other = texelFetch(uFaceEdges,q,0).rg;
            float z = texelFetch(uDepth,p,0).r;
            if (!isEndpoint(other) && ((other.x^data.x) & FACE_MASK) != 0u && (z == 0.0 || texelFetch(uDepth,q,0).r < z)) {
                float area = faceArea(other,vec2(p-q));
                if (area > 0.0 && area <= 0.53) return mix(value,texelFetch(uColor,q,0),area);
            }
        }
    }
    // 同一像素可以同时含纹素边和几何边。先求本面颜色，再处理遮挡
    uvec2 fields = uvec2(data.y & 65535u,data.y >> 16);
    if ((data.x & STRIP) == 0u && max(fields.x,fields.y) >= TEXEL_CUT) {
        value = texels(p,size,data,fields,value);
    }
    if (mask == 0u) return value;
    ivec2 q = p + taps[findLSB(mask)+1];
    uvec2 other = texelFetch(uFaceEdges,q,0).rg;
    bits *= uvec4(notEqual(ids,uvec4(other.x & FACE_MASK)));
    uint rest = bits.x | bits.y | bits.z | bits.w;
    if (rest != 0u) return junction(p,q,p+taps[findLSB(rest)+1],size,data,other,value);
    vec4 neighbor = texelFetch(uColor,q,0);
    if (bitCount(mask)==2 && (mask&3u)!=0u && (mask&12u)!=0u) {
        // 同一个相邻面从拐角两侧进入时，避免固定偏向横向样本
        neighbor = 0.5*(neighbor+texelFetch(uColor,p+taps[findMSB(mask)+1],0));
    }
    return mix(neighbor,value,centerWeight(p,q,size,data,other));
}

void main() {
    vec4 sum = resolve(ivec2(gl_FragCoord.xy),textureSize(uFaceEdges,0));
    // 输入为色调映射后的预乘线性颜色。覆盖率积分完成后，只做一次 sRGB 编码与抖动
    vec3 rgb = max(sum.rgb,vec3(0)) / max(sum.a,1e-8);
    fragColor = displayOutput(vec4(rgb,sum.a),gl_FragCoord.xy);
}
