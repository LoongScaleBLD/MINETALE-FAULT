#ifndef DT_ACTOR_DATA_GLSL
#define DT_ACTOR_DATA_GLSL

// ScenePacker 上传：SSBO binding 7，std430，只读。头部 16 字节，元素步幅 112 字节，按 16 字节对齐
struct Actor {

    mat4 transform; // 模型到世界的列主序变换

    vec4 basecolor; // rgb 为覆盖色，w 以浮点值存 INHERIT 或 OVERRIDE
    vec4 material; // 粗糙度、金属度、自发光强度、透明度

    ivec4 model; // x 为模型索引，y 为首个世界 Box 实例序号，z 标记不透明六壁外壳，w 保留为 0
};

layout(std430, set = 0, binding = 7) readonly buffer ActorBuffer {

    ivec4 actorHeader; // x 为 Actor 数量，yzw 保留为 0

    Actor actors[];
};

const int INHERIT = 0;
const int OVERRIDE = 1;

int getActorCount() {
    return actorHeader.x;
}

#endif