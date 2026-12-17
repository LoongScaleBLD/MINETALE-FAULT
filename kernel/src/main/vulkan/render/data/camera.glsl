#ifndef DT_CAMERA_DATA_GLSL
#define DT_CAMERA_DATA_GLSL

// ScenePacker 上传：UBO binding 0，std140，只读。整个块 224 字节
// 矩阵列主序，每列 16 字节，后接两个按 16 字节对齐的 vec4
layout(std140, set = 0, binding = 0) uniform CameraBuffer {
    mat4 uView; // 世界到观察空间
    mat4 uProjection; // 观察到裁剪空间
    mat4 uInverseViewProjection; // 逆视图投影矩阵，用于重建世界坐标

    vec4 uCameraPosition; // xyz 为世界位置，w 固定为 1
    vec4 uCameraForwardAndMode; // xyz 为世界空间前向，w 为投影模式（1 透视，0 正交）
};

#endif