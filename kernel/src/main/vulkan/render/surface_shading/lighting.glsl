#ifndef DT_LIGHTING_GLSL
#define DT_LIGHTING_GLSL

#include "../data/light.glsl"

#include "ggx.glsl"
#include "../../lib/query.glsl"
#include "../shadow/volume.glsl"

#include "ray_bias.glsl"

// === 阴影 ===

bool lightVisible(
    int lightIndex,
    vec3 P,
    vec3 N,
    vec3 lightPosition,
    float errorScale,
    sampler2D atlas
) {

    vec3 origin = offsetRayOrigin(
        P, N, errorScale
    );

    vec3 offset = lightPosition - origin;

    float distance = length(offset);

    if (distance <= 0.000001) {
        return true;
    }

#ifndef DT_VOLUMES_ONLY
    if (lightIndex >= uShadowGrid.y || degenerate != 0 || volumeOverflow()) {
        Ray ray = Ray(origin, offset / distance, 0.000001);
        return !traceAny(ray, distance, atlas, 0.0);
    }
#endif
    // 方向只负责查找候选。使用每个像素自己的三维位置求交
    vec3 d = -offset;
    uint sector;
    int slot = shadowCell(lightIndex, d, sector);
    uint key = shadowDepthKey(maxComponent(abs(d)));
    uint range = entries[cellCountIndex(slot)];
    if ((range >> 20) > key) return true;
    uint cursor = entries[cellCursorIndex(slot)];
    uint blocked = cursor >> 25;
    if (blocked < SUBDIVIDED && (key >> 4) >= blocked) return false;
    uvec2 list = shadowRange(cursor, range, sector);
    for (uint i = list.x; i < list.y; ++i) {
        uint record = entries[volumeReferenceIndex(i)];
        if ((record >> 20) > key) continue;
        Volume vol = loadVolume(record & VOLUME_MASK);
        // 交点距接收点 distance * (1 - 1/w)，沿用射线查询的最小距离
        float w = dot(vol.cap, d);
        if (w <= 1.0 || (w - 1.0) * distance < 0.000001 * w) continue;
        if (shadowFaceHit(vol, d, w, atlas)) {
            return false;
        }
    }
    return true;
}

#ifdef DT_AREA_LIGHTING
#include "../shadow/area_shadow.glsl"
#include "area_light.glsl"
#endif

#if defined(DT_DTAA) || defined(DT_MIRROR)
#define DT_SHADOW_COVERAGE
#include "../dtaa/shadow.glsl"
#endif

// === 直接光照 ===

vec3 pointLighting(int i, Surface surface, vec3 P, vec3 N, vec3 Ng, vec3 V,
                   float errorScale, sampler2D atlas, mat2x3 footprint) {
    Light light = lights[i];
    float intensity = light.colorIntensity.w;
    vec3 lightColor = light.colorIntensity.xyz;
    if (intensity <= 0.0 || maxComponent(lightColor) <= 0.0) return vec3(0);
    vec3 lightPosition = light.positionRadius.xyz;
    vec3 offset = lightPosition - P;
    float distance = length(offset);
    if (distance <= 0.0001) return vec3(0);
    vec3 L = offset / distance;
    if (dot(N,L) <= 0.0 || dot(Ng,L) <= 0.0) return vec3(0);
#ifdef DT_SHADOW_COVERAGE
    float visibility = pointVisibility(i,P,Ng,lightPosition,errorScale,atlas,footprint);
    if (visibility <= 0.0) return vec3(0);
    intensity *= visibility;
#else
    if (!lightVisible(i,P,Ng,lightPosition,errorScale,atlas)) return vec3(0);
#endif
    return ggxDirect(surface.basecolor,surface.roughness,surface.metallic,N,V,L,lightColor,intensity,distance);
}

vec3 directLighting(
    Surface surface,
    vec3 P,
    vec3 N,
    vec3 Ng,
    vec3 V,
    float errorScale,
    sampler2D atlas,
    mat2x3 footprint
) {

    vec3 color = surfaceEmission(surface);

    // 仅按几何法线剔除背面。法线贴图可能让可见片元的着色法线背向观察者
    if (dot(Ng, V) <= 0.0) {
        return color;
    }

#ifdef DT_LIGHT_TILES
    // 只用于全屏主着色。按原灯号累加，面光的对比度判定依赖此前的光照
    uvec2 tile = gl_GlobalInvocationID.xy / uint(LIGHT_TILE_SIZE);
    uint columns = (gl_NumWorkGroups.x * gl_WorkGroupSize.x + LIGHT_TILE_SIZE-1u) / LIGHT_TILE_SIZE;
    int layers = (lightCount+LIGHTS_PER_MASK-1)/LIGHTS_PER_MASK;
    int base = int(tile.y*columns+tile.x)*layers;
    // 点光与面光分别扫描，只在分界字裁掉另一类灯，避免在逐灯循环内选择着色路径
    for (int word=0; word<(pointLightEnd+31)/32; ++word) {
        uint pending = lightMasks[base+word/4][word&3];
        if (word == pointLightEnd/32) pending &= (1u << (pointLightEnd&31))-1u;
        while (pending != 0u) {
            int i = word*32 + findLSB(pending);
            pending &= pending-1u;
            color += pointLighting(i,surface,P,N,Ng,V,errorScale,atlas,footprint);
        }
    }
#ifdef DT_AREA_LIGHTING
    for (int word=pointLightEnd/32; word<(lightCount+31)/32; ++word) {
        uint pending = lightMasks[base+word/4][word&3];
        if (word == pointLightEnd/32) pending &= 0xffffffffu << (pointLightEnd&31);
        while (pending != 0u) {
            int i = word*32 + findLSB(pending);
            pending &= pending-1u;
            color += areaLighting(i,lights[i],surface,P,N,Ng,V,errorScale,atlas,color);
        }
    }
#endif
#else
    for (int i=0; i<pointLightEnd; ++i) {
        color += pointLighting(i,surface,P,N,Ng,V,errorScale,atlas,footprint);
    }
#ifdef DT_AREA_LIGHTING
    for (int i = pointLightEnd; i < lightCount; ++i) {
        color += areaLighting(i, lights[i], surface, P, N, Ng, V, errorScale, atlas, color);
    }
#endif
#endif
    return color;
}

// === 镜面反射 ===

vec3 reflectionWeight(
    Surface surface,
    vec3 N,
    vec3 V
) {

    float NV = clamp(
        dot(N, V), 0.0, 1.0
    );

    if (NV <= 0.0) {
        return vec3(0.0);
    }

    vec3 F = ggxF(
        clamp(surface.metallic, 0.0, 1.0),
        clamp(surface.basecolor, 0.0, 1.0),
        NV
    );

    // 粗糙度越高，清晰镜面成像的贡献越低
    float visibility = 1.0 - smoothstep(
        0.15,
        0.65,
        surface.roughness
    );

    return F * visibility;
}

#endif
