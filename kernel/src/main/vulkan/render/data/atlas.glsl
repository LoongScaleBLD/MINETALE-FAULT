#ifndef DT_ATLAS_DATA_GLSL
#define DT_ATLAS_DATA_GLSL

// TextureAtlas.Region 经 ScenePacker 写入 Model.atlas：xy 为像素起点，zw 为像素尺寸
// 采样器由调用方提供，区域内重复 UV，并限制可访问的 Mipmap 层级
/** 计算当前纹理区域允许访问的最高 Mipmap 层级 */
int atlasMaxLevel(ivec4 region) {

    return findMSB(
        min(region.z, region.w) - 1
    ) + 1;
}

/** 采样单个 Mipmap 层级 */
vec4 atlasFetch(
    sampler2D atlas,
    ivec4 region,
    vec2 uv,
    int level
) {

    // 在模型自身的纹理空间内重复UV
    vec2 localUV = fract(uv);

    ivec2 texel = ivec2(
    localUV * vec2(region.zw)
    );

    texel = clamp(
        texel,
        ivec2(0),
        region.zw - ivec2(1)
    );

    ivec2 position =
        (region.xy + texel) >> level;

    return texelFetch(
        atlas,
        position,
        level
    );
}

/** 指定 LOD 采样图集，在线性空间插值 */
vec4 sampleAtlas(
    sampler2D atlas,
    ivec4 region,
    vec2 uv,
    float lod
) {

    int maxLevel = atlasMaxLevel(region);

    float level = clamp(
        lod,
        0.0,
        float(maxLevel)
    );

    int lower = int(floor(level));

    int upper = min(
        lower + 1,
        maxLevel
    );

    vec4 a = atlasFetch(
        atlas, region, uv, lower
    );

    if (lower == upper) {
        return a;
    }

    vec4 b = atlasFetch(
        atlas, region, uv, upper
    );

    return mix(
        a, b,
        fract(level)
    );
}

#endif