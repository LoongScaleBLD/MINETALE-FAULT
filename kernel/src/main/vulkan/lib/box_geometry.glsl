#ifndef DT_BOX_GEOMETRY_GLSL
#define DT_BOX_GEOMETRY_GLSL

#include "../render/data/box.glsl"

const vec3 NORMALS[6] = vec3[6](
vec3( 1, 0, 0),
vec3(-1, 0, 0),
vec3( 0, 1, 0),
vec3( 0,-1, 0),
vec3( 0, 0, 1),
vec3( 0, 0,-1)
);

const vec3 U_AXES[6] = vec3[6](
vec3( 0, 1, 0),
vec3( 0,-1, 0),
vec3(-1, 0, 0),
vec3( 1, 0, 0),
vec3( 1, 0, 0),
vec3( 1, 0, 0)
);

const vec3 V_AXES[6] = vec3[6](
vec3(0, 0,-1),
vec3(0, 0,-1),
vec3(0, 0,-1),
vec3(0, 0,-1),
vec3(0,-1, 0),
vec3(0, 1, 0)
);

vec3 boxFaceCenter(Box box, int face) {

    return NORMALS[face] * box.halfSize.xyz;
}

vec3 boxFaceU(Box box, int face) {

    return U_AXES[face] * box.halfSize.xyz;
}

vec3 boxFaceV(Box box, int face) {

    return V_AXES[face] * box.halfSize.xyz;
}

// 判断是否需要反转绕序
bool boxFaceReversed(Box box, mat3 linear) {

    bool mirrored = determinant(linear) < 0.0;

    return inverted(box) != mirrored;
}

// 根据面内坐标生成局部位置
vec3 boxFacePosition(
    Box box,
    int face,
    vec2 coord
) {

    vec2 p = coord * 2.0 - 1.0;

    return boxFaceCenter(box, face)
    + boxFaceU(box, face) * p.x
    + boxFaceV(box, face) * p.y;
}

// 取得变换后的几何法线
// 不进行归一化，以便调用方判断面是否退化
vec3 boxFaceNormal(
    Box box,
    int face,
    mat3 linear
) {

    vec3 U = linear * boxFaceU(box, face);
    vec3 V = linear * boxFaceV(box, face);

    vec3 N = cross(V, U);

    return boxFaceReversed(box, linear)
    ? -N : N;
}

// 根据面内坐标取得纹理UV
vec2 boxFaceUV(vec4 uv, vec2 coord) {
    return mix(uv.xy, uv.zw, coord);
}

// 根据局部空间中的命中点还原面内坐标
vec2 boxFaceCoord(
    Box box,
    int face,
    vec3 position
) {

    vec3 U = boxFaceU(box, face);
    vec3 V = boxFaceV(box, face);

    vec3 delta =
    position - boxFaceCenter(box, face);

    float u = dot(delta, U) / dot(U, U);
    float v = dot(delta, V) / dot(V, V);

    return vec2(u, v) * 0.5 + 0.5;
}

// 根据几何面与UV方向构建切线空间
mat3 boxFaceTBN(
    Box box,
    int face,
    mat3 linear,
    vec3 N
) {

    vec4 uv = box.uv[face];

    vec2 span = uv.zw - uv.xy;

    // UV退化时不进行法线扰动
    if (span.x == 0.0 || span.y == 0.0) {
        return mat3(vec3(0.0), vec3(0.0), N);
    }

    vec3 T = linear * boxFaceU(box, face);
    vec3 B = linear * boxFaceV(box, face);

    // 处理UV翻转
    T *= sign(span.x);
    B *= sign(span.y);

    // 正交化，处理非均匀缩放
    T = normalize(T - N * dot(N, T));

    B = normalize(
        B - N * dot(N, B) - T * dot(T, B)
    );

    return mat3(T, B, N);
}

#endif