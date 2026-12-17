#ifndef DT_RADIOSITY_GRID
#define DT_RADIOSITY_GRID
#include "../data/world.glsl"

// 网格覆盖场景世界包围盒，六个方向共享立方体格长。两侧各留一格用于表面插值
void radiosityGrid(int size, out vec3 origin, out float spacing) {
    vec3 extent = worldUpper - worldLower;
    spacing = max(max(extent.x, max(extent.y, extent.z)) / float(size - 2), 0.0001);
    origin = worldLower + 0.5 * (extent - float(size) * spacing);
}
#endif
