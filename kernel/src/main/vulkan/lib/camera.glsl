#ifndef DT_CAMERA_LIB_GLSL
#define DT_CAMERA_LIB_GLSL

#include "../render/data/camera.glsl"

bool isPerspective() {

    return uCameraForwardAndMode.w == 1.0;
}

// 根据UV与线性深度重建相机空间坐标
vec3 reconstructViewPosition(
    vec2 uv,
    float depth
) {

    vec2 ndc = uv * 2.0 - 1.0;

    vec2 scale = vec2(
    uProjection[0][0],
    uProjection[1][1]
    );

    vec2 xy;

    if (isPerspective()) {

        xy = ndc * depth / scale;

    } else {

        xy = (
        ndc - uProjection[3].xy
        ) / scale;
    }

    return vec3(xy, -depth);
}

// 相机空间转换到世界空间
vec3 viewToWorld(vec3 position) {

    return uCameraPosition.xyz
    + transpose(mat3(uView)) * position;
}

// 根据相机空间位置计算观察方向
vec3 viewDirection(vec3 viewPosition) {

    if (isPerspective()) {

        return normalize(
            transpose(mat3(uView))
            * -viewPosition
        );
    }

    return normalize(
        -uCameraForwardAndMode.xyz
    );
}

#endif