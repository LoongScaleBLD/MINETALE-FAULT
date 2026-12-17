#ifndef DT_GGX_GLSL
#define DT_GGX_GLSL

const float PI = 3.141592653589793;

// GGX法线分布函数
float ggxD(float alpha, float NH) {

    float a2 = alpha * alpha;
    float NH2 = NH * NH;

    float t = (1.0 - NH2) + NH2 * a2;

    return a2 / (PI * t * t);
}

// Schlick Fresnel
vec3 ggxF(float m, vec3 C, float VH) {

    vec3 F0 = mix(vec3(0.04), C, m);

    return F0 + (1.0 - F0)
    * pow(1.0 - VH, 5.0);
}

// Smith单方向几何函数
float ggxG1(float x, float alpha) {

    return 2.0 * x / (
    x + sqrt(
        alpha * alpha
        + (1.0 - alpha * alpha) * x * x
    )
    );
}

float ggxG(float NL, float NV, float alpha) {

    return ggxG1(NL, alpha)
    * ggxG1(NV, alpha);
}

// 镜面反射BRDF
vec3 ggxSpecular(
    float D,
    vec3 F,
    float G,
    float NL,
    float NV
) {

    return (D * F * G)
    / max(4.0 * NL * NV, 0.0001);
}

// 漫反射BRDF
vec3 ggxDiffuse(vec3 F, float m, vec3 C) {

    return (1.0 - F)
    * (1.0 - m) * C / PI;
}

// 计算给定入射方向与观察方向的BRDF
vec3 ggxBRDF(
    vec3 C,
    float roughness,
    float metallic,
    vec3 N,
    vec3 V,
    vec3 L
) {

    float NL = clamp(dot(N, L), 0.0, 1.0);
    float NV = clamp(dot(N, V), 0.0, 1.0);

    // NV 为零时 Smith 项已将镜面贡献置零，受光的漫反射仍然有效。
    if (NL <= 0.0) {
        return vec3(0.0);
    }

    vec3 H = normalize(L + V);

    float NH = clamp(dot(N, H), 0.0, 1.0);
    float VH = clamp(dot(V, H), 0.0, 1.0);

    float alpha = max(
        roughness * roughness,
        0.0001
    );

    float D = ggxD(alpha, NH);
    vec3 F = ggxF(metallic, C, VH);
    float G = ggxG(NL, NV, alpha);

    return ggxSpecular(D, F, G, NL, NV)
    + ggxDiffuse(F, metallic, C);
}

// 点光源直接光照
vec3 ggxDirect(
    vec3 C,
    float roughness,
    float metallic,
    vec3 N,
    vec3 V,
    vec3 L,
    vec3 lightColor,
    float intensity,
    float distance
) {

    vec3 brdf = ggxBRDF(
        C, roughness, metallic,
        N, V, L
    );

    float NL = max(dot(N, L), 0.0);

    vec3 radiance =
    intensity * lightColor
    / max(distance * distance, 0.0001);

    return brdf * radiance * NL;
}

#endif