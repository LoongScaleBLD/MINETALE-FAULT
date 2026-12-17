// 让同一对反射采样点之间的四个像素组成一块
shared uint blockCount, blockStart;
bool queued = false;
uint coordinate;

void enqueue(ivec2 p) {
    queued = true;
    coordinate = uint(p.x+1) | (uint(p.y+1)<<16);
}

const vec4 DX = vec4(-0.5,0.5,-0.5,0.5);
const vec4 DY = vec4(-0.5,-0.5,0.5,0.5);

vec4 atCenters(float value, vec2 slope) {
    return value+slope.x*DX+slope.y*DY;
}

// 四个像素共用直线方向，分别求出各自的解析面积
vec4 blockArea(vec2 slope, float distance) {
    vec4 d = atCenters(distance,slope);
    vec2 g = abs(slope);
    float hi = max(g.x,g.y), lo = min(g.x,g.y);
    vec4 t = max(0.5*(hi+lo)-abs(d),vec4(0));
    vec4 area = (t-0.5*min(t,lo))*min(t/max(lo,1e-20),vec4(1))/max(hi,1e-20);
    return mix(area,1.0-area,greaterThanEqual(d,vec4(0)));
}

// 只共享平面上的单条阴影边，负值表示要对四个像素分别查询
vec4 blockVisibility(int light, vec3 d, mat2x3 span, float radius) {
    float distance = maxComponent(abs(d));
    // 接近光源时透视和衰减在块内变化过快，保留逐像素计算
    if (radius*64.0 > distance) return vec4(-1);
    uint sector;
    int slot = shadowCell(light,d,sector);
    uint key = shadowDepthKey(distance+0.5*radius);
    uint range = entries[cellCountIndex(slot)];
    if ((range>>20) > key) return vec4(1);
    uint cursor = entries[cellCursorIndex(slot)];
    uint blocked = cursor>>25;
    if (blocked == SUBDIVIDED) return vec4(-1);
    float near = distance-radius;
    if (blocked < SUBDIVIDED && near > blockerDepth(blocked) &&
            radius*uShadowGrid.x < near*(CELL_MARGIN-1.0)*0.49) return vec4(0);

    uint end = cursor & CURSOR_MASK;
    float minW = 1.0+1e-6/max(length(d),1e-6);
    vec4 opacity = vec4(0);
    bool complex = false;
    for (uint i=end-(range & VOLUME_MASK); i<end; ++i) {
        uint record = entries[volumeReferenceIndex(i)];
        if ((record>>20) > key) continue;
        Volume vol = loadVolume(record & VOLUME_MASK);
        float w = dot(vol.cap,d);
        vec2 dc = vol.cap*span;
        float capWidth = abs(dc.x)+abs(dc.y);
        if (w+0.5*capWidth <= minW) continue;
        vec2 st = vec2(dot(vol.u,d),dot(vol.v,d));
        vec2 dist = w-abs(st);
        vec2 du = vol.u*span, dv = vol.v*span;
        vec2 a = dc-(st.x<0.0 ? -du : du);
        vec2 b = dc-(st.y<0.0 ? -dv : dv);
        vec2 width = abs(vec2(a.x,b.x))+abs(vec2(a.y,b.y));
        if (any(lessThan(dist,-width))) continue;

        if (!vol.opaque) {
            // 完整落在已验证的不透明内区才可共用
            // 镂空交给逐像素的纹素裁剪
            vec4 z = atCenters(w,dc);
            vec4 limit = max(abs(atCenters(st.x,du)),abs(atCenters(st.y,dv)));
            if (vol.material < 0 && all(lessThan(limit,0.9975*z)) && w-minW >= capWidth &&
                    all(greaterThanEqual(dist,width))) return vec4(0);
            complex = true;
            continue;
        }
        bool cap = w-minW < capWidth;
        bool farSide = any(lessThan(w+abs(st)-width,vec2(2.0*capWidth)));
        if (cap || farSide || all(lessThan(dist,width))) {
            complex = true;
            continue;
        }
        if (all(greaterThanEqual(dist,width))) return vec4(0);
        vec4 part = dist.x<width.x ? blockArea(a,dist.x) : blockArea(b,dist.y);
        if (opacity != vec4(0) && opacity != part) complex = true;
        opacity = part;
    }
    return complex ? vec4(-1) : 1.0-opacity;
}

void shadeTile() {
    // 线程按 Morton 码排列，使相邻小块的相机射线和阴影候选更接近
    uint lane = gl_LocalInvocationIndex;
    uvec2 local = (uvec2(lane,lane>>1) & 1u) |
                  (uvec2(lane>>1,lane>>2) & 2u) |
                  (uvec2(lane>>2,lane>>3) & 4u);
    ivec2 q = ivec2(gl_WorkGroupID.xy*gl_WorkGroupSize.xy + local);
    ivec2 size = imageSize(uHDR);
    ivec2 p = 2*q-1;
    if (q == ivec2(0)) { tileY = 2u; tileZ = 1u; }
    if (groups == 0u || any(greaterThanEqual(p,size))) return;
    vec2 uv = vec2(p+1)/vec2(size);
    uvec4 ids = textureGather(uFaceEdges,uv,0) & FACE_MASK;
    if (any(lessThan(p,ivec2(0))) || any(greaterThanEqual(p+1,size-(size&1))) || ids != ids.xxxx) {
        enqueue(p);
        return;
    }
    if (ids.x == 0u) {
        // 背景可以跳过材质着色，光束边界以输出像素为单位。
        for (int i=0; i<4; ++i) {
            ivec2 pixel = p + ivec2(i&1,i>>1);
            vec4 background = vec4(0);
            if (uFogEnabled) {
                vec4 fog = fogAtPixel(pixel);
                vec3 color = toneMap(fog.rgb/max(fog.a,1e-8),uExposure);
                background = vec4(color*fog.a,fog.a);
            }
            imageStore(uHDR,pixel,background);
        }
        return;
    }
    vec4 albedo = texelFetch(uAlbedo,p,0);
    vec4 normal = texelFetch(uNormal,p,0);
    vec4 geometric = texelFetch(uGeometryNormal,p,0);
    // 1×1 图集没有面内材质变化，其余情况需要比较所有着色属性
    bool constantMaterial = texelFetch(uFaceEdges,p,0).rg == uvec2(ids.x,CONSTANT_INTERIOR);
    for (int i=1; !constantMaterial && i<4; ++i) {
        ivec2 tap = p+ivec2(i&1,i>>1);
        if (texelFetch(uAlbedo,tap,0) != albedo || texelFetch(uNormal,tap,0) != normal ||
                texelFetch(uGeometryNormal,tap,0).w != geometric.w) {
            enqueue(p);
            return;
        }
    }
    vec3 N = normalize(normal.xyz), Ng = normalize(geometric.xyz);
    float z = texelFetch(uLinearDepth,p,0).r;
    vec3 view = reconstructViewPosition(uv,z);
    vec3 nv = mat3(uView)*Ng;
    float a = dot(nv,reconstructViewPosition((vec2(p)+0.5)/vec2(size),z));
    float b = dot(nv,view);
    if (isPerspective() ? a*b<=0.0 : abs(nv.z)<1e-7) {
        enqueue(p);
        return;
    }
    if (isPerspective()) view *= a/b;
    else view.z += (a-b)/nv.z;
    vec3 P = viewToWorld(view);
    vec3 V = viewDirection(view);
    if (dot(Ng,V) <= 1e-5) {
        enqueue(p);
        return;
    }
    Surface surface = Surface(albedo.rgb,albedo.a,normal.a,geometric.a);
    vec3 weight = reflectionWeight(surface,N,V);
    bool shiny = maxComponent(weight) >= MIN_REFLECTION;
    if (shiny) {
        vec2 grid = vec2(q)/vec2(textureSize(uReflection,0));
        uvec4 keys = textureGather(uReflectionFace,grid,0);
        uvec4 sources = textureGather(uReflectionFace,grid,1);
        uint receiver = ids.x >> 2;
        if (keys == uvec4(0) && sources == sources.xxxx && (sources.x & RECEIVER_ID) == receiver) {
            // 接收面和发射偏移一致，四条有效射线全部未命中，反射贡献为零
            shiny = false;
        } else if (dot(N-Ng,N-Ng) >= 1e-6 || sources != uvec4(receiver)) {
            enqueue(p);
            return;
        } else if (keys != keys.xxxx) {
            // 反射像跨越不同表面时，仅在曝光后的贡献相近时共用双线性采样
            vec4 r = textureGather(uReflection,grid,0)*weight.x;
            vec4 g = textureGather(uReflection,grid,1)*weight.y;
            vec4 b = textureGather(uReflection,grid,2)*weight.z;
            vec4 variation = max(max(abs(r-r.x),abs(g-g.x)),abs(b-b.x));
            if (any(greaterThan(variation*uExposure,vec4(1.0/1024.0)))) {
                enqueue(p);
                return;
            }
        }
    }

    mat2x3 span = receiverFootprint(Ng,V,-view.z,size,Ng);
    float radius = maxComponent(abs(span[0])+abs(span[1]));
    vec3 origin = offsetRayOrigin(P,Ng,max(length(view),maxComponent(abs(uCameraPosition.xyz))));
    mat4x3 direct = mat4x3(0);
    for (int i=0; i<pointLightEnd; ++i) {
        Light light = lights[i];
        vec3 d = light.positionRadius.xyz-P;
        if (light.colorIntensity.w<=0.0 || maxComponent(light.colorIntensity.rgb)<=0.0) continue;

        if (dot(Ng,d)<=0.0 || dot(N,d)<=0.0) continue;
        vec4 visible = blockVisibility(i,origin-light.positionRadius.xyz,span,radius);
        if (visible == vec4(0)) continue;
        float h = length(d);
        vec3 L = d/max(h,1e-6);
        // 高光附近保留逐像素的 GGX。平缓区域按 NL / r² 的一阶导数校正每个像素
        if (visible.x<0.0 || h<=0.0001 || (surface.roughness<0.33 && dot(N,normalize(L+V))>0.987)) {
            enqueue(p);
            return;
        }
        vec3 lit = ggxDirect(surface.basecolor,surface.roughness,surface.metallic,N,V,L,
                             light.colorIntensity.rgb,light.colorIntensity.w,h);
        vec2 slope = (3.0*L-N/max(dot(N,L),1e-3))*span/h;
        direct += outerProduct(lit,visible*max(atCenters(1.0,slope),vec4(0)));
    }
#ifdef DT_AREA_LIGHTING
    for (int i=pointLightEnd; i<lightCount; ++i) {
        Light light = lights[i];
        vec3 d = light.positionRadius.xyz-P;
        float h = length(d);
        vec3 fwd = rotateLight(light.rotation,vec3(0,1,0));
        float height = -dot(fwd,d);
        if (height < -radius*2.0) continue;
        if (height <= radius*4.0 || radius*16.0 > min(light.positionRadius.w,h) || light.slope < 0.5 || surface.roughness < 0.28) {
            enqueue(p);
            return;
        }
        receiverBox = int((ids.x >> 2)-1u)/BOX_FACE_COUNT;
        blockRadius = radius;
        vec3 lit = areaLighting(i,light,surface,P,N,Ng,V,
                max(length(view),maxComponent(abs(uCameraPosition.xyz))),uAtlas,surfaceEmission(surface));
        if (refineArea) {
            enqueue(p);
            return;
        }
        if (lit == vec3(0)) continue;
        vec3 gradient = 4.0*d/(h*h) - N/max(dot(N,d),0.1*h) + fwd/max(-dot(fwd,d),0.1*h);
        direct += outerProduct(lit,max(atCenters(1.0,gradient*span),vec4(0)));
    }
#endif
    vec3 ambient = surfaceEmission(surface)+indirectLighting(surface,P,Ng,N,V,true);
    for (int i=0; i<4; ++i) {
        ivec2 pixel = p+ivec2(i&1,i>>1);
        vec3 color = direct[i]+ambient;
        if (shiny) {
            vec2 pos = (vec2(pixel)+0.5)*0.5/vec2(textureSize(uReflection,0));
            color += weight*textureLod(uReflection,pos,0.0).rgb;
        }
        if (uFogEnabled) {
            vec4 fog = fogAtPixel(pixel);
            color = color*(1.0-fog.a)+fog.rgb;
        }
        imageStore(uHDR,pixel,vec4(toneMap(color,uExposure),1));
    }
}

void main() {
    // 组内收集需要逐像素处理的坐标。每组最多一次申请，缩短全局队列的竞争
    if (gl_LocalInvocationIndex == 0u) blockCount = 0u;
    barrier();
    shadeTile();
    uint offset = queued ? atomicAdd(blockCount,1u) : 0u;
    barrier();
    if (gl_LocalInvocationIndex == 0u && blockCount != 0u) {
        blockStart = atomicAdd(tileCount,blockCount);
        atomicMax(tileX,(blockStart+blockCount+31u)/32u);
    }
    barrier();
    if (queued) tileXY[blockStart+offset] = coordinate;
}
