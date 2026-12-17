#include "area_projection.glsl"
#include "../dtaa/coverage.glsl"

// 无法使用分桶时仍在本帧灯面上积分。
float areaTrace(Light light, vec3 origin, vec3 p, vec4 rect, vec3 normalL, sampler2D atlas) {
    const int COUNT = 8;
    int samples = rect.z > 0.0 ? COUNT : 1;
    float lit = 0.0, total = 0.0;
    for (int i=0; i<samples; ++i) {
        vec2 q = vec2(i, (i*3+1)%COUNT);
        vec2 site = rect.xy + ((q+0.5)/float(COUNT)-0.5)*rect.zw;
        vec3 local = vec3(site.x,0,site.y)-p;
        float d2 = max(dot(local,local),1e-16);
        float w = max(dot(normalL,local),0.0)/(d2*d2);
        float radius = p.y*light.slope;
        if (light.slope>0.0 && light.slope<FULL_SPREAD) w *= max(0.0,1.0-dot(local.xz,local.xz)/(radius*radius));
        vec3 L = rotateLight(light.rotation,local);
        float d = sqrt(d2);
        if (!traceAny(Ray(origin,L/d,1e-6),d,atlas,0.0)) lit += w;
        total += w;
    }
    return lit / max(total,1e-20);
}

vec3 areaLine(vec3 n, vec3 d, vec2 extent) {
    return vec3(-n.xz*extent,dot(n,d));
}

float alphaTap(ivec4 region, vec2 uv, int level, sampler2D atlas) {
    vec4 texel = atlasFetch(atlas,region,uv,level);
    return level == 0 ? float(surfaceVisible(texel)) : texel.a;
}

// 在纹素坐标中对足迹相交的区域积分。负 UV 及跨边界读取遵循图集的环绕规则
float alphaLevel(ivec4 region, vec2 pixel, vec2 extent, int level, sampler2D atlas) {
    float stride = exp2(float(level));
    vec2 anchor = round(pixel / stride)*stride;
    vec2 pct = clamp(0.5+(pixel-anchor)/max(extent,vec2(1e-7)),0.0,1.0);
    vec2 inv = 1.0/vec2(region.zw);
    vec2 a = (anchor-0.5*stride)*inv, b = (anchor+0.5*stride)*inv;
    float tl = alphaTap(region,a,level,atlas);
    float tr = alphaTap(region,vec2(b.x,a.y),level,atlas);
    float bl = alphaTap(region,vec2(a.x,b.y),level,atlas);
    float br = alphaTap(region,b,level,atlas);
    return mix(mix(tl,tr,pct.x),mix(bl,br,pct.x),pct.y);
}

float cutoutCoverage(ivec4 region, vec2 uv, vec2 width, sampler2D atlas) {
    vec2 pixel = uv*vec2(region.zw);
    float size = max(width.x,width.y);
    if (size<=1.0) return alphaLevel(region,pixel,width,0,atlas);
    float lod = min(log2(size),float(atlasMaxLevel(region)));
    int lo = int(lod);
    float a = alphaLevel(region,pixel,width,lo,atlas);
    if (lod==float(lo)) return a;
    return mix(a,alphaLevel(region,pixel,width,lo+1,atlas),fract(lod));
}

void areaCutout(Volume vol, vec3 w, vec3 u, vec3 v, inout mat4 cover, sampler2D atlas) {
    int id = vol.boxFace < 0 ? ~vol.boxFace : vol.boxFace;
    vec4 uv = boxes[id / BOX_FACE_COUNT].uv[id % BOX_FACE_COUNT];
    ivec4 region = models[vol.material & 0x7fffffff].atlas;
    vec2 scale = (uv.zw-uv.xy)*0.5;
    for (int j=0; j<4; ++j) for (int i=0; i<4; ++i) {
        if (cover[j][i] <= 0.0) continue;
        vec3 q = vec3((vec2(i,j)-1.5)*0.25,1);
        float z = max(1e-10,dot(w,q));
        vec2 st = vec2(dot(u,q),dot(v,q))/z;
        vec2 dx = vec2(u.x,v.x)-st*w.x;
        vec2 dy = vec2(u.y,v.y)-st*w.y;
        vec2 width = sqrt(dx*dx+dy*dy)*abs(scale)*vec2(region.zw)*(0.25/z);
        cover[j][i] *= cutoutCoverage(region,uv.xy+scale*(1.0+st),width,atlas);
    }
}

const vec4 SITES = vec4(-1.5,-0.5,0.5,1.5);

// 用主导分量记作横线或竖线。在四个条带处连续裁去被分离轴排除的区间
bool trimEdge(vec3 line, inout mat4 bands) {
    vec2 g = abs(line.xy);
    float span = 0.5*(g.x+g.y);
    if (line.z >= span) return true;
    if (line.z <= -span) return false;
    bool vertical = g.x >= g.y;
    float scale = 1.0 / max(max(g.x,g.y),1e-20);
    vec4 d = scale*(4.0*line.z+(vertical ? line.y : line.x)*SITES);
    if (vertical) {
        if (line.x >= 0.0) bands[0] = min(bands[0],d);
        else bands[1] = min(bands[1],d);
    } else {
        if (line.y >= 0.0) bands[2] = min(bands[2],d);
        else bands[3] = min(bands[3],d);
    }
    return true;
}

mat4 coverageOf(mat4 b, vec3 d, vec4 rect, float slope) {
    mat4 cover;
    for (int i=0; i<4; ++i) {
        vec4 a0 = min(b[0][i]+SITES,vec4(0.5)), a1 = min(b[1][i]-SITES,vec4(0.5));
        vec4 b0 = min(b[2]+SITES[i],vec4(0.5)), b1 = min(b[3]-SITES[i],vec4(0.5));
        vec4 x = max(a0+a1,vec4(0)), y = max(b0+b1,vec4(0));
        cover[i] = x*y;
        if (slope>0.0 && slope<4.0) {
            vec2 scale = 0.25*rect.zw/(slope*d.y);
            vec4 u = SITES*scale.x - d.x/(slope*d.y);
            float v = SITES[i]*scale.y - d.z/(slope*d.y);
            vec4 xp = u+0.5*(a1-a0)*scale.x;
            vec4 yp = v+0.5*(b1-b0)*scale.y;
            vec4 sx = x*scale.x, sy = y*scale.y;
            vec4 mean = (1.0-xp*xp-yp*yp) - (sx*sx+sy*sy)/12.0;
            vec4 total = 1.0-u*u-v*v-dot(scale,scale)/12.0;
            cover[i] = clamp(cover[i]*mean/max(total,vec4(1e-7)),0.0,1.0);
        }
    }
    return cover;
}

// 对单位立方体的三组平行平面求线段交集。消去射线参数，灯面上每条轮廓都是一次式
bool boxCoverage(uint id, vec3 p, vec4 rect, inout mat4 cover) {
    uint base = id*3u;
    mat4x3 cube = transpose(mat3x4(volumeRows[base],volumeRows[base+1u],volumeRows[base+2u]));
    vec3 o = cube*vec4(p,1);
    vec3 h = abs(o);
    bvec3 outside = greaterThan(h,vec3(1));
    if (!any(outside)) return false;
    vec3 s = mix(vec3(-1),vec3(1),greaterThanEqual(o,vec3(0)));
    vec3 a = s*cube[0], b = s*cube[2];
    vec3 from = s*cube[3] + a*rect.x + b*rect.y;
    vec3 dx = -a*rect.z, dy = -b*rect.w;
    vec3 width = 0.5*(abs(dx)+abs(dy));
    if (any(greaterThanEqual(mix(vec3(0),from-width,outside),vec3(1)))) return false;
    mat3 d = transpose(mat3(dx,dy,h-from));
    for (int i=0; i<3; ++i) {
        if (outside[i] && from[i]+width[i]>1.0 &&
            !trimEdge(vec3(dx[i],dy[i],1.0-from[i]),cover)) return false;
        int j = (i+1)%3;
        if (!outside[i] && !outside[j]) continue;
        vec3 lo = (h[j]+(outside[i] ? 1.0 : -1.0))*d[i] - (h[i]-1.0)*d[j];
        vec3 hi = (h[i]+(outside[j] ? 1.0 : -1.0))*d[j] - (h[j]-1.0)*d[i];
        if (!trimEdge(lo,cover) || !trimEdge(hi,cover)) return false;
    }
    return true;
}

// 只对朝外的同一世界实例跳过自遮挡。反向面朝内，允许对面投影
int receiverBox = -1;
float receiverOffset = 0.0;
#ifdef DT_COARSE
float blockRadius;
bool refineArea = false;
#endif

float areaVisibility(int lightIndex, Light light, vec3 origin, vec3 p, vec4 rect, vec3 normalL, sampler2D atlas) {
    // 掠射时能照到接收面的区域可能只有灯面边缘的一条窄带。将积分矩形收紧到正半空间的包围框。
    vec2 g = normalL.xz;
    float height = dot(normalL,vec3(rect.x,0,rect.y)-p)+0.5*dot(abs(g),rect.zw);
    if (height<=0.0) return 0.0;
    vec2 extent = min(rect.zw,height/max(abs(g),vec2(1e-15)));
    rect.xy += 0.5*sign(g)*(rect.zw-extent);
    rect.zw = extent;

#ifndef DT_VOLUMES_ONLY
    if (lightIndex >= uShadowGrid.y || volumeOverflow())
        return areaTrace(light,origin,p,rect,normalL,atlas);
#endif
    vec2 uv = areaCoord(p.xz,p.y);
    ivec2 cell = clamp(ivec2(uv*uShadowGrid.x),ivec2(0),ivec2(uShadowGrid.x-1));
    int slot = cellIndex(lightIndex*SHADOW_CUBE_FACES,cell);
    uint key = shadowDepthKey(max(0.0,p.y));
    uint range = entries[cellCountIndex(slot)];
    if ((range>>20) > key) return 1.0;
    uint cursor = entries[cellCursorIndex(slot)];
    uint blocked = cursor >> 25;
    if (blocked < SUBDIVIDED && (key>>4) >= blocked) return 0.0;
    uint start = cursor & CURSOR_MASK;
    int layer = 1 + areaBucket(key,light.positionRadius.w);
    uint end = entries[cellCursorIndex(slot + layer*uShadowGrid.x*uShadowGrid.x)];
    if (end > CURSOR_MASK) {
#ifdef DT_COARSE
        refineArea = true;
        return 0.0;
#else
        return areaTrace(light,origin,p,rect,normalL,atlas);
#endif
    }
    vec3 d = p-vec3(rect.x,0,rect.y);
    // 相同方向的覆盖取最大，互补边相加。重叠盒不会按独立透明度重复加深。
    mat4 darkness = mat4(0), other = mat4(0);
#ifdef DT_COARSE
    float side = min(rect.z,rect.w);
    float limit = p.y*side/(side+6.0*blockRadius);
#endif
    for (uint i=start; i<end; ++i) {
        uint record = entries[volumeReferenceIndex(i)];
        if (((record>>20)&4094u) > key) continue;
        vec4 bounds = volumeRows[3u*(record&VOLUME_MASK)+5u];
        if (floatBitsToInt(bounds.w) == receiverBox) continue;
#ifdef DT_COARSE
        if (bounds.z > limit) {
            bool contact = true;
            if ((record & (1u<<20)) != 0u) {
                uint base = 3u*(record&VOLUME_MASK);
                mat4x3 cube = transpose(mat3x4(volumeRows[base],volumeRows[base+1u],volumeRows[base+2u]));
                vec3 delta = max(abs(cube*vec4(p,1))-1.0,vec3(0));
                vec3 norm = cube[0]*cube[0]+cube[1]*cube[1]+cube[2]*cube[2];
                float near = 1.5*blockRadius + (length(d)+0.5*side)*(6.0*blockRadius)/(side+6.0*blockRadius);
                contact = all(lessThan(delta*delta,norm*(near*near)));
            }
            if (contact) {
                refineArea = true;
                return 0.0;
            }
        }
#endif
        mat4 cover = mat4(vec4(2),vec4(2),vec4(2),vec4(2));
        mat4 alpha;
        if ((record & (1u<<20)) != 0u) {
            if (!boxCoverage(record&VOLUME_MASK,p,rect,cover)) continue;
#ifndef DT_COARSE
            // 每个裁剪面都包含整灯时已处于本影。粗着色仍要检查后面的接触边界。
            if (min(min(cover[0],cover[1]),min(cover[2],cover[3])) == vec4(2)) return 0.0;
#endif
            alpha = coverageOf(cover,d,rect,light.slope);
        } else {
            Volume face = loadVolume(record & VOLUME_MASK);
            // P-C 与 U、V 张成的三个平面构成从灯面到遮挡面的单应变换。
            vec3 delta = p-face.cap;
            float signN = face.boxFace < 0 ? 1.0 : -1.0;
            vec3 normal = signN*cross(face.u,face.v);
            float height = dot(normal,delta);
            if (height <= 0.0) continue;
            vec3 w = areaLine(normal,d,rect.zw);
            vec3 u = areaLine(signN*cross(delta,face.v),d,rect.zw);
            vec3 v = areaLine(signN*cross(face.u,delta),d,rect.zw);
            vec3 cap = w-vec3(0,0,height);
            if (!trimEdge(cap,cover) || !trimEdge(w+u,cover) || !trimEdge(w-u,cover) ||
                !trimEdge(w+v,cover) || !trimEdge(w-v,cover)) continue;
#ifndef DT_COARSE
            if (face.material < 0 && min(min(cover[0],cover[1]),min(cover[2],cover[3])) == vec4(2)) return 0.0;
#endif
            alpha = coverageOf(cover,d,rect,light.slope);
            if (face.material >= 0) areaCutout(face,w,u,v,alpha,atlas);
        }
        for (int row=0;row<4;++row) {
            vec4 left = min(cover[0][row]+SITES,cover[2]+SITES[row]);
            vec4 right = min(cover[1][row]-SITES,cover[3]-SITES[row]);
            bvec4 side = lessThan(left,right);
            darkness[row] = max(darkness[row],mix(alpha[row],vec4(0),side));
            other[row] = max(other[row],mix(vec4(0),alpha[row],side));
        }
    }
    for(int i=0;i<4;++i) darkness[i] = min(darkness[i]+other[i],vec4(1));
    if (darkness[0]+darkness[1]+darkness[2]+darkness[3] == vec4(0)) return 1.0;
    vec4 lit = vec4(0), total = vec4(0);
    for (int i=0; i<4; ++i) {
        vec4 x = 0.25*rect.z*SITES - d.x;
        float z = 0.25*rect.w*SITES[i] - d.z;
        vec4 w = max(vec4(0),normalL.x*x + (normalL.z*z-normalL.y*d.y));
        vec4 r2 = x*x+(z*z+d.y*d.y);
        w /= max(r2*r2,vec4(1e-20));
        float radius = p.y*light.slope;
        if (light.slope>0.0 && light.slope<FULL_SPREAD) w *= max(vec4(0),1.0-(x*x+z*z)/(radius*radius));
        lit += (1.0-darkness[i])*w;
        total += w;
    }
    return dot(lit,vec4(1))/max(dot(total,vec4(1)),1e-20);
}
