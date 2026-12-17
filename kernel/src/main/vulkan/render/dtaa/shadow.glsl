#include "coverage.glsl"

// 将主画面的一个像素投到受光平面。反射命中点使用镜像相机的基向量和展开后的光程
// 在主画面重建镜像时仍以一个输出像素为单位，降采样只改变射线间距
mat2x3 receiverFootprint(vec3 Ng, vec3 V, float depth, ivec2 size, vec3 mirrorNormal) {
    mat3 axes = transpose(mat3(uView));
#ifndef DT_PRIMARY
    axes[0] = reflect(axes[0], mirrorNormal);
    axes[1] = reflect(axes[1], mirrorNormal);
#endif
    vec2 scale = 2.0*(isPerspective() ? depth : 1.0)/(vec2(size)*vec2(uProjection[0][0],uProjection[1][1]));
    vec3 parallel = V/max(dot(Ng,V),1e-5);
    return mat2x3((axes[0] - parallel*dot(Ng,axes[0]))*scale.x,
                  (axes[1] - parallel*dot(Ng,axes[1]))*scale.y);
}

// 四个象限共用同一个 4×4 掩码。UV 乘齐次分母后，纹素边界仍然是直线
bool solidTexel(ivec4 region, ivec2 pixel, sampler2D atlas) {
    ivec2 p = ivec2(mod(vec2(pixel)+0.5,vec2(region.zw)));
    return surfaceVisible(texelFetch(atlas,region.xy+p,0));
}

uint cutoutMask(Volume vol, vec2 st, float w, vec2 du, vec2 dv, vec2 dc, sampler2D atlas) {
    int face = vol.boxFace;
    vec4 rect = boxes[face/BOX_FACE_COUNT].uv[face%BOX_FACE_COUNT];
    ivec4 region = models[vol.material & 0x7fffffff].atlas;
    vec2 uv = boxFaceUV(rect,st*(0.5/w)+0.5);
    vec2 texel = uv*vec2(region.zw);
    vec2 anchor = round(texel);
    vec2 offset = texel-anchor;
    vec2 extent = (rect.zw-rect.xy)*vec2(region.zw)*0.5;
    vec2 start = rect.xy*vec2(region.zw)+extent-anchor;
    vec3 a = vec3(start.x*dc+extent.x*du,offset.x*w);
    vec3 b = vec3(start.y*dc+extent.y*dv,offset.y*w);
    vec2 width = 0.5*(abs(vec2(a.x,b.x))+abs(vec2(a.y,b.y)));
    vec2 distance = abs(vec2(a.z,b.z));
    bvec2 cut = lessThan(distance,width);
    uint mask = surfaceVisible(atlasFetch(atlas,region,uv,0)) ? 65535u : 0u;
    if (!any(cut)) return mask;
    if (any(greaterThanEqual(width,w-distance))) {
        // 跨过多条纹素边界时，分别在四个象限中心求齐次 UV。只查询裁切纹理
        mask = 0u;
        for (int i=0; i<4; ++i) {
            vec2 p = (vec2(i&1,i>>1)-0.5)*0.5;
            float z = w+dot(dc,p);
            vec2 at = anchor + vec2(dot(a,vec3(p,1)),dot(b,vec3(p,1)))/max(z,1e-6);
            if (surfaceVisible(atlasFetch(atlas,region,at/vec2(region.zw),0)))
                mask |= 0x33u << ((i&1)*2+(i>>1)*8);
        }
        return mask;
    }
    uint mx = cut.x ? halfMask(a.z >= 0.0 ? a : -a) : 65535u;
    uint my = cut.y ? halfMask(b.z >= 0.0 ? b : -b) : 65535u;
    ivec2 pixel = ivec2(floor(texel));
    ivec2 stepUV = ivec2(lessThan(offset,vec2(0)))*2-1;
    mask &= mx & my;
    if (cut.x && solidTexel(region,pixel+ivec2(stepUV.x,0),atlas)) mask |= ~mx & my;
    if (cut.y && solidTexel(region,pixel+ivec2(0,stepUV.y),atlas)) mask |= mx & ~my;
    if (all(cut) && solidTexel(region,pixel+stepUV,atlas)) mask |= ~(mx | my);
    return mask & 65535u;
}

float pointVisibility(int lightIndex, vec3 P, vec3 Ng, vec3 lightPosition,
                      float errorScale, sampler2D atlas, mat2x3 footprint) {
#ifndef DT_VOLUMES_ONLY
    if (lightIndex >= uShadowGrid.y || degenerate != 0 || volumeOverflow())
        return lightVisible(lightIndex,P,Ng,lightPosition,errorScale,atlas) ? 1.0 : 0.0;
#endif
    vec3 d = offsetRayOrigin(P,Ng,errorScale) - lightPosition;
    float distanceToLight = maxComponent(abs(d));
    if (distanceToLight <= 1e-6) return 1.0;
    uint sector;
    int slot = shadowCell(lightIndex,d,sector);
    uint key = shadowDepthKey(distanceToLight);
    uint range = entries[cellCountIndex(slot)];
    if ((range >> 20) > key) return 1.0;
    uint cursor = entries[cellCursorIndex(slot)];
    uint blocked = cursor >> 25;
    if (blocked < SUBDIVIDED) {
        // 要求整个像素都在遮挡平面后方，而且方向足迹没有离开构建时验证过的扩大格
        float radius = 0.5*maxComponent(abs(footprint[0])+abs(footprint[1]));
        float near = distanceToLight-radius;
        if (near > blockerDepth(blocked) && radius*uShadowGrid.x < near*(CELL_MARGIN-1.0)*0.49) return 0.0;
    }
    uvec2 list = shadowRange(cursor,range,sector);
    float minW = 1.0 + 1e-6/max(length(d),1e-6);
    const uint empty = 0xffffffffu, merged = 1u << 16;
    uint shadow = empty;
    float area = 0.0;
    for (uint i=list.x; i<list.y; ++i) {
        uint record = entries[volumeReferenceIndex(i)];
        if ((record >> 20) > key) continue;
        Volume vol = loadVolume(record & VOLUME_MASK);
        float w = dot(vol.cap,d);
        if (w <= minW) continue;
        vec2 st = vec2(dot(vol.u,d),dot(vol.v,d));
        vec2 dist = w - abs(st);
        if (!vol.opaque) {
            // 已验证面内不透明只省去 UV 查询，轮廓仍须裁剪。外扩范围与方向格细分一致
            float bound = max(abs(st.x),abs(st.y));
            if (bound > w*INTERIOR_SUPPORT) continue;
            if (vol.material < 0 && bound <= w && bound >= 0.9975*w &&
                    !shadowFaceHit(vol,d,w,atlas)) continue;
        }
        vec2 dc = vol.cap*footprint;
        vec2 du = vol.u*footprint;
        vec2 dv = vol.v*footprint;
        vec3 a = vec3(dc - (st.x<0.0 ? -du : du),dist.x);
        vec3 b = vec3(dc - (st.y<0.0 ? -dv : dv),dist.y);
        vec2 width = 0.5*(abs(vec2(a.x,b.x))+abs(vec2(a.y,b.y)));
        if (any(lessThan(dist,-width))) continue;

        // 端面和远侧边同样参与裁剪，避免共面 Box 内部产生虚假的暗线
        float capWidth = 0.5*(abs(dc.x)+abs(dc.y));
        bool crossesCap = w-minW < capWidth;
        bvec2 farSide = lessThan(w+abs(st)-width,vec2(2.0*capWidth));
        uint mask = vol.material < 0 ? 65535u : cutoutMask(vol,st,w,du,dv,dc,atlas);
        if (mask == 0u) continue;
        bool clipped = mask != 65535u;
        if (!clipped && !crossesCap && !any(farSide) && all(greaterThanEqual(dist,width))) return 0.0;
        bvec2 sides = lessThan(dist,width);
        vec3 line = sides.x ? a : b;
        if (any(sides)) mask &= halfMask(line);
        if (all(sides)) mask &= halfMask(b);
        if (crossesCap) mask &= halfMask(vec3(dc,w-minW));
        if (farSide.x) mask &= halfMask(vec3(2.0*dc-a.xy,w+abs(st.x)));
        if (farSide.y) mask &= halfMask(vec3(2.0*dc-b.xy,w+abs(st.y)));
        bool complex = clipped || crossesCap || any(farSide) || all(sides);
        if (complex && mask == 0u) continue;

        // 相同轮廓取最大解析覆盖率。不同轮廓在共同的 4×4 网格求并集，结果与分桶顺序无关
        if (shadow != mask && shadow != empty) {
            shadow |= mask | merged;
            area = float(bitCount(shadow)-1)/16.0;
        } else {
            shadow = mask;
            area = max(area,complex ? float(bitCount(mask))/16.0 : halfArea(line));
        }
        if (area >= 1.0) return 0.0;
    }
    return 1.0-area;
}
