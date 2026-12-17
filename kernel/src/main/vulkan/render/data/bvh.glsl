#include "world.glsl"
#ifndef DT_BVH_DATA_GLSL
#define DT_BVH_DATA_GLSL

// DtResources 准备，LBVH 写入。节点 SSBO binding 17，std430，头部 16 字节
// 节点步幅 48 字节，按 16 字节对齐。escape 占 lower 所在对齐单元的第 4 个字
struct BVHNode {

    vec3 lower; // 世界空间包围盒最小坐标
    int escape; // 按左优先顺序，该子树之后的下一个节点，若不存在则为 -1
    vec4 upper; // xyz 为包围盒最大坐标，w 保留为 0

    // 左子节点、右子节点、Box 索引、Actor 索引（内部节点均为 -1）
    ivec4 links;
};

// 构建变体使用 coherent 读写，其余变体只读
#ifdef DT_BUILD_BVH
#define DT_NODE_ACCESS coherent
#else
#define DT_NODE_ACCESS readonly
#endif
layout(std430, set = 0, binding = 17) DT_NODE_ACCESS buffer BVHBuffer {

    // 根索引、节点总数、实例数、保留
    ivec4 bvhHeader;

    BVHNode bvhNodes[];
};


#undef DT_NODE_ACCESS

bool isLeaf(BVHNode node) {

    return node.links.z >= 0;
}

int getBVHRoot() {

    return bvhHeader.x;
}

#endif
