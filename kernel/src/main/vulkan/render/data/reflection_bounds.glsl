#ifndef DT_REFLECTION_BOUNDS_GLSL
#define DT_REFLECTION_BOUNDS_GLSL

#include "../../lib/camera.glsl"
#include "shadow_bounds.glsl"

// SurfacePass 以 8×8 像素为块，按行存入 TraceStorage 的尾区
// 每块 32 字节，由四对 float 组成，按位打包到 std430 的 uint 数组
const int REFLECTION_TILE = 8;
const int REFLECTION_PAIRS_PER_TILE = 4;
const int REFLECTION_WORDS_PER_PAIR = 2;

const int REFLECTION_ORIGIN_XY = 0;
const int REFLECTION_ORIGIN_Z_RADIUS = 1;
const int REFLECTION_DIRECTION_XY = 2;
const int REFLECTION_DIRECTION_Z_SPREAD = 3; // spread <= 0 表示该块没有可用射线束

int reflectionIndex(ivec2 tile, ivec2 size) {
    int columns = (size.x + REFLECTION_TILE - 1) / REFLECTION_TILE;
    return REFLECTION_PAIRS_PER_TILE * (tile.y * columns + tile.x);
}

// 以 entries 的 uint 元素为单位，紧接阴影引用池
int reflectionBoundsStart() {
    return volumeReferenceStart() + volumeReferenceCapacity();
}

int reflectionPairIndex(int tileBase, int field) {
    return reflectionBoundsStart() + (tileBase + field) * REFLECTION_WORDS_PER_PAIR;
}

vec2 readBound(int tileBase, int field) {
    int offset = reflectionPairIndex(tileBase, field);
    return uintBitsToFloat(uvec2(entries[offset], entries[offset + 1]));
}

#ifdef DT_BUILD_RAY_BOUNDS
void writeBound(int tileBase, int field, vec2 value) {
    int offset = reflectionPairIndex(tileBase, field);
    entries[offset] = floatBitsToUint(value.x);
    entries[offset + 1] = floatBitsToUint(value.y);
}
#endif

#endif
