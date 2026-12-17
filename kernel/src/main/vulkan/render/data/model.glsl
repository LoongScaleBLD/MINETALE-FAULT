#ifndef DT_MODEL_DATA_GLSL
#define DT_MODEL_DATA_GLSL

// ScenePacker 上传：SSBO binding 4，std430。头部 16 字节，元素步幅 32 字节，按 16 字节对齐
struct Model {

    // 首个 Box 索引、Box 数量、图集全层不透明标记、保留
    ivec4 geometry;

    // 图集区域的像素起点 xy 和尺寸 zw
    ivec4 atlas;
};

layout(std430, set = 0, binding = 4) readonly buffer ModelBuffer {

    ivec4 modelHeader; // x 为模型数量，yzw 保留为 0

    Model models[];
};

int getModelCount() {
    return modelHeader.x;
}

#endif
