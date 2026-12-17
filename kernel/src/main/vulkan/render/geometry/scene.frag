#version 450

#include "../../lib/surface.glsl"

layout(location = 0) in vec2 vUV;

layout(location = 1) flat in vec3 vNormal;
layout(location = 5) flat in vec3 vTangent;
layout(location = 6) flat in vec3 vBitangent;

layout(location = 2) flat in vec4 vBasecolor;
layout(location = 3) flat in vec4 vProperties;
layout(location = 4) flat in ivec4 vAtlasRegion;

layout(location = 7) in float vViewDepth;

layout(set = 0, binding = 8) uniform sampler2D uAtlas;
layout(set = 0, binding = 9) uniform sampler2D uNormalAtlas;
layout(set = 0, binding = 10) uniform sampler2D uPBRAtlas;

#ifdef DT_DTAA
layout(location = 8) flat in uint vFaceId;
layout(location = 9) in vec2 vCoord;
layout(location = 10) flat in vec4 vBounds;
layout(location = 4) out uvec2 gFaceEdges;
#include "../dtaa/raster.glsl"
#endif
layout(location = 0) out vec4 gAlbedo;
layout(location = 1) out vec4 gNormal;
layout(location = 2) out float gLinearDepth;
layout(location = 3) out vec4 gGeometryNormal;

#if defined(DT_DEPTH_ONLY) && defined(DT_OPAQUE)
void main() {}
#else
void main() {

    vec2 textureSize = vec2(vAtlasRegion.zw);

    vec2 dx = dFdx(vUV) * textureSize;
    vec2 dy = dFdy(vUV) * textureSize;

    float footprint = max(
        length(dx),
        length(dy)
    );

    float lod = log2(
        max(footprint, 1.0)
    );

#ifdef DT_DTAA
    // 导数必须在裁切片元退出之前计算
    uvec2 edges = faceEdges(textureSize, dx, dy, footprint);
#endif
    vec2 uv = vUV;
    vec4 texel = sampleAtlas(
        uAtlas,
        vAtlasRegion,
        uv,
        lod
    );

#ifndef DT_OPAQUE
    if (!surfaceVisible(texel)) discard;
#endif

#ifndef DT_DEPTH_ONLY
#ifdef DT_DTAA
    if (lod > 0.0 && textureSize != vec2(1) && vBasecolor.w != 1.0) {
        texel.rgb = filterStripe(textureSize, dx, dy, footprint, texel.rgb);
    }
#endif
    Surface surface = resolveSurface(
        texel,
        vBasecolor,
        vProperties,
        uPBRAtlas,
        vAtlasRegion,
        uv,
        lod
    );

    // 法线贴图
    vec3 normalTexel = sampleAtlas(
        uNormalAtlas,
        vAtlasRegion,
        uv,
        lod
    ).rgb;

    vec3 Ng = normalize(vNormal);

    mat3 TBN = mat3(vTangent, vBitangent, Ng);
    gAlbedo = vec4(surface.basecolor, surface.roughness);
    gNormal = vec4(resolveNormal(normalTexel, TBN), surface.metallic);
    gLinearDepth = vViewDepth;
    gGeometryNormal = vec4(Ng, surface.emission);
#ifdef DT_DTAA
    gFaceEdges = edges;
#endif
#endif
}
#endif
