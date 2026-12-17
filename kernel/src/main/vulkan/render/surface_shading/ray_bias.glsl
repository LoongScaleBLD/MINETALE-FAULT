#ifndef DT_RAY_BIAS_GLSL
#define DT_RAY_BIAS_GLSL

const float FLOAT_EPSILON = 1.1920929e-7;

float maxComponent(vec3 value) {

    return max(
        value.x,
        max(value.y, value.z)
    );
}

// === 射线起点偏移 ===

float rayBias(vec3 P, float errorScale) {

    float scale = max(
        maxComponent(abs(P)),
        errorScale
    );

    return max(
        0.000001,
        8.0 * FLOAT_EPSILON * scale
    );
}

vec3 offsetRayOrigin(
    vec3 P,
    vec3 N,
    float errorScale
) {

    return P + N * rayBias(P, errorScale);
}

// 根据着色法线计算反射方向
vec3 reflectionDirection(
    vec3 V,
    vec3 N,
    vec3 Ng
) {

    vec3 direction = normalize(
        reflect(-V, N)
    );

    // 防止扰动后的法线将射线反射至几何体内部
    if (dot(direction, Ng) <= 0.0) {

        direction = normalize(
            reflect(-V, Ng)
        );
    }

    return direction;
}

#endif
