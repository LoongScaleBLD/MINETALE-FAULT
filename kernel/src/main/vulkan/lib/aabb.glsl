#ifndef DT_AABB_GLSL
#define DT_AABB_GLSL

const float AABB_INF = 3.402823e38;

struct AABB {

    vec3 lower;
    vec3 upper;
};

AABB emptyAABB() {

    return AABB(
    vec3(AABB_INF),
    vec3(-AABB_INF)
    );
}

AABB mergeAABB(AABB a, AABB b) {

    return AABB(
    min(a.lower, b.lower),
    max(a.upper, b.upper)
    );
}

vec3 aabbCenter(AABB bounds) {

    return bounds.lower * 0.5
    + bounds.upper * 0.5;
}

// 仿射变换后的保守AABB
AABB transformAABB(
    AABB bounds,
    mat4 transform
) {

    vec3 center = aabbCenter(bounds);

    vec3 extent =
    bounds.upper * 0.5
    - bounds.lower * 0.5;

    mat3 linear = mat3(transform);

    mat3 absolute = mat3(
    abs(linear[0]),
    abs(linear[1]),
    abs(linear[2])
    );

    vec3 transformedCenter =
    linear * center + transform[3].xyz;

    vec3 xy = fma(absolute[0], vec3(extent.x), absolute[1] * extent.y);
    vec3 transformedExtent = fma(absolute[2], vec3(extent.z), xy);

    // 浮点误差的保守余量
    vec3 padding = max(
        vec3(0.0000001),
        0.000001 * (
        abs(transform[3].xyz)
        + absolute * (abs(center) + extent)
        )
    );

    return AABB(
    fma(vec3(-1.0), padding, transformedCenter - transformedExtent),
    transformedCenter
    + transformedExtent + padding
    );
}

#endif