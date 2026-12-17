#ifndef DT_WORLD_DATA
#define DT_WORLD_DATA
struct WorldBox { vec3 lower; int box; vec3 upper; int actor; };
#ifdef DT_BUILD_WORLD
#define DT_WORLD_ACCESS coherent
#else
#define DT_WORLD_ACCESS readonly
#endif
layout(std430,set=0,binding=1) DT_WORLD_ACCESS buffer WorldBuffer {
    vec3 worldLower; int worldCount;
    vec3 worldUpper; uint degenerate;
    WorldBox worldBoxes[];
};
// 先存 Actor 再存模型池中的 Box，避免软件查询增加每阶段 SSBO 需求
layout(std430,set=0,binding=2) DT_WORLD_ACCESS buffer InverseBuffer { mat4 inverses[]; };
#undef DT_WORLD_ACCESS
bool validInverse(mat4 m) { return m[3][3] == 1.0; }
#endif
