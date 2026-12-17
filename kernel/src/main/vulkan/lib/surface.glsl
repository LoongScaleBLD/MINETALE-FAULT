#ifndef DT_SURFACE_GLSL
#define DT_SURFACE_GLSL

#include "../render/data/atlas.glsl"

struct Surface {

    vec3 basecolor;

    float roughness;
    float metallic;
    float emission;
};

// Alpha Cutout
bool surfaceVisible(vec4 texel) {

    return texel.a >= 0.5;
}


vec4 decodePBR(vec4 texel) {

    texel.a = texel.a == 1.0
    ? 0.0
    : texel.a * (255.0 / 254.0);

    return texel;
}

vec4 samplePBR(
    sampler2D atlas,
    ivec4 region,
    vec2 uv,
    float lod
) {

    int maxLevel = atlasMaxLevel(region);

    float level = clamp(
        lod, 0.0, float(maxLevel)
    );

    int lower = int(floor(level));
    int upper = min(lower + 1, maxLevel);

    vec4 a = decodePBR(
        atlasFetch(atlas, region, uv, lower)
    );

    if (lower == upper) {
        return a;
    }

    vec4 b = decodePBR(
        atlasFetch(atlas, region, uv, upper)
    );

    return mix(a, b, fract(level));
}

// 根据纹理与Actor材质覆盖状态取得表面信息
Surface resolveSurface(
    vec4 texel,
    vec4 basecolor,
    vec4 properties,
    sampler2D pbrAtlas,
    ivec4 region,
    vec2 uv,
    float lod
) {

    Surface surface;

    // OVERRIDE
    if (int(basecolor.w) == 1) {

        surface.basecolor = basecolor.rgb;

        surface.roughness = properties.x;
        surface.metallic = properties.y;
        surface.emission = properties.z;

    } else {

        vec4 pbr = samplePBR(
            pbrAtlas,
            region,
            uv,
            lod
        );

        surface.basecolor = texel.rgb;

        surface.roughness = 1.0 - pbr.r;
        surface.metallic = pbr.g;
        surface.emission = pbr.a;
    }

    return surface;
}

// 将法线贴图转换为世界空间法线
vec3 resolveNormal(
    vec3 texel,
    mat3 TBN
) {

    // 沿用基线解码的乘加顺序，将 8 位法线从 128 附近映射至零
    vec2 xy = clamp(
        fma(texel.rg, vec2(255.0), vec2(-128.0)) / 127.0,
        -1.0,
        1.0
    );

    // 平坦法线直接使用几何法线
    if (all(equal(xy, vec2(0.0)))) {
        return TBN[2];
    }

    vec3 local = vec3(
    xy,
    max(texel.b * 2.0 - 1.0, 0.0)
    );

    vec3 normal = TBN * local;

    if (!(dot(normal, normal) > 0.0)) {
        return TBN[2];
    }

    return normalize(normal);
}

vec3 surfaceEmission(Surface surface) {

    return surface.basecolor
    * surface.emission;
}

#endif