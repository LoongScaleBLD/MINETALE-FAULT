#ifndef DT_RADIOSITY_GLSL
#define DT_RADIOSITY_GLSL
#include "radiosity_grid.glsl"

layout(set = 1, binding = 12) uniform sampler3D uRadiosity;

vec3 indirectLighting(Surface surface, vec3 P, vec3 Ng, vec3 N, vec3 V, bool traced) {
    if (uRadiositySize == 0) return vec3(0);
    vec3 origin;
    float spacing;
    radiosityGrid(uRadiositySize, origin, spacing);
    // 从接收面朝外取值，避免采入同一堵墙另一侧的中心格
    float size = float(uRadiositySize);
    vec3 uv = clamp(((P - origin) / spacing + 0.5 * Ng) / size, 0.5/size, 1.0-0.5/size);
    vec3 irradiance = vec3(0);
    vec3 reflected = vec3(0);
    vec3 R = reflectionDirection(V, N, Ng);
    float metal = clamp(surface.metallic, 0.0, 1.0);
    vec3 base = clamp(surface.basecolor, 0.0, 1.0);
    // 粗糙金属从反射方向接收低频环境光；清晰反射已追踪的份额只合成一次
    vec3 specular = ggxF(metal, base, clamp(dot(N,V), 0.0, 1.0));
    if (traced) specular = max(specular - reflectionWeight(surface,N,V), vec3(0));
    // 清晰镜面可能已用尽反射份额。此时只需要漫反射半球，纯金属连漫反射也为零
    if (specular == vec3(0)) {
        if (metal == 1.0 || base == vec3(0)) return vec3(0);
        for (int axis = 0; axis < 3; ++axis) {
            float weight = Ng[axis] * Ng[axis];
            if (weight == 0.0 || max(weight,R[axis]*R[axis]) < 0.0001) continue;
            int face = 2*axis + int(Ng[axis] < 0.0);
            irradiance += weight * textureLod(uRadiosity, vec3(uv.xy, (uv.z + float(face)) / 6.0), 0.0).rgb;
        }
        return irradiance * (0.96 * (1.0-metal)) * base;
    }
    for (int axis = 0; axis < 3; ++axis) {
        float weight = Ng[axis] * Ng[axis];
        if (max(weight, R[axis]*R[axis]) < 0.0001) continue;
        int face = 2*axis + int(Ng[axis] < 0.0);
        vec3 sampleLight = textureLod(uRadiosity, vec3(uv.xy, (uv.z + float(face)) / 6.0), 0.0).rgb;
        irradiance += weight * sampleLight;
        if (R[axis]*Ng[axis] < 0.0 || (Ng[axis] == 0.0 && R[axis] < 0.0)) {
            int other = 2*axis + int(R[axis] < 0.0);
            sampleLight = textureLod(uRadiosity, vec3(uv.xy,(uv.z+float(other))/6.0),0.0).rgb;
        }
        reflected += R[axis]*R[axis]*sampleLight;
    }
    return irradiance * (0.96 * (1.0-metal)) * base + reflected * specular;
}
#endif
