#ifndef DT_VOLUME_GLSL
#define DT_VOLUME_GLSL
#include "../data/shadow_bounds.glsl"

// d 从灯指向采样位置，按最大绝对分量选方向层。格只负责筛选候选。
int shadowCell(int light, vec3 d, out uint sector) {
    vec3 a = abs(d);
    int axis = a.x >= max(a.y,a.z) ? 0 : (a.y >= a.z ? 1 : 2);
    vec3 dir = axis == 0 ? d : (axis == 1 ? d.yzx : d.zxy);
    int face = axis*2 + int(dir.x < 0.0);
    vec2 pos = (dir.yz / abs(dir.x) * 0.5 + 0.5) * uShadowGrid.x;
    ivec2 cell = min(ivec2(pos),ivec2(uShadowGrid.x-1));
    uvec2 sub = uvec2(clamp((pos-vec2(cell))*4.0,0.0,3.0));
    sector = sub.x + 4u*sub.y;
    return cellIndex(light * SHADOW_CUBE_FACES + face, cell);
}

// d = w*C + x*U + y*V。调用方先按线段端点或当前最近平面筛选正的 w。
bool shadowFaceHit(Volume vol, vec3 d, float w, sampler2D atlas) {
    vec2 xy = vec2(dot(vol.u, d), dot(vol.v, d));
    if (any(greaterThan(abs(xy), vec2(w)))) return false;
    if (vol.opaque) return true;
    int id = vol.boxFace;
    vec2 uv = boxFaceUV(boxes[id / BOX_FACE_COUNT].uv[id % BOX_FACE_COUNT], xy * (0.5 / w) + 0.5);
    ivec4 region = models[vol.material & 0x7fffffff].atlas;
    return surfaceVisible(atlasFetch(atlas, region, uv, 0));
}
#endif
