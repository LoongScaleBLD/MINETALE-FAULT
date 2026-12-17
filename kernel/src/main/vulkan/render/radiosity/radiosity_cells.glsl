#include "radiosity_grid.glsl"

// 每个方向占七个分量：漫反射率 RGB、投影面积、自发光 RGB
// 材质与光照结果分区保存，单独移动光源时复用注入结果
layout(std430, set = 1, binding = 26) buffer RadiosityCells { uint components[]; };
const float FIXED_SCALE = 65536.0;

int cellBase(ivec3 p) {
    return 42 * (p.x + uGridSize * (p.y + uGridSize * p.z));
}

// 六个方向的出射辐亮度和面积各占两个打包的半精度数对
int litBase(ivec3 p) {
    int cells = uGridSize*uGridSize*uGridSize;
    return 42*cells + 12*(p.x + uGridSize*(p.y + uGridSize*p.z));
}

// 每组 4³ 个细格另存六组浮点颜色和面积，供远距离传递使用
int coarseBase(ivec3 p) {
    int side = uGridSize / 4;
    return 54*uGridSize*uGridSize*uGridSize + 24*(p.x + side*(p.y + side*p.z));
}

float coverage(ivec3 cell, vec3 direction) {
    int base = cellBase(cell);
    vec3 projected;
    for (int a = 0; a < 3; ++a) {
        int i = base + 14*a + 3;
        projected[a] = min(1.0, float(max(components[i], components[i+7])) / FIXED_SCALE);
    }
    return clamp(dot(projected, abs(direction)), 0.0, 1.0);
}
