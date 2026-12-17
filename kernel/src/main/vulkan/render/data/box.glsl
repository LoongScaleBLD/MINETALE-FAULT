#ifndef DT_BOX_DATA_GLSL
#define DT_BOX_DATA_GLSL

// ScenePacker 上传：SSBO binding 6，std430，只读。无头部，元素步幅 192 字节，按 16 字节对齐
const int BOX_FACE_COUNT = 6;

struct Box {
    mat4 transform; // Box 到模型空间的列主序变换
    vec4 halfSize; // xyz 为局部半尺寸，w 保留为 0
    ivec4 flags; // x 的各位表示面可见性，y 表示反转朝向，z 的各位表示整个面第零级不透明，w 保留为 0
    vec4 uv[BOX_FACE_COUNT]; // 按下列面编号排列，每面保存 u0、v0、u1、v1
};

layout(std430, set = 0, binding = 6) readonly buffer BoxBuffer {
    Box boxes[];
};

vec4 transformColumn(mat4 m, vec4 v) {
    vec4 xy = fma(m[0], vec4(v.x), m[1] * v.y);
    return fma(m[3], vec4(v.w), fma(m[2], vec4(v.z), xy));
}

mat4 boxTransform(mat4 actor, mat4 box) {
    return mat4(transformColumn(actor, box[0]), transformColumn(actor, box[1]),
                transformColumn(actor, box[2]), transformColumn(actor, box[3]));
}

const int POSITIVE_X = 0;
const int NEGATIVE_X = 1;
const int POSITIVE_Y = 2;
const int NEGATIVE_Y = 3;
const int POSITIVE_Z = 4;
const int NEGATIVE_Z = 5;

bool faceVisible(Box box, int face) {
    return (box.flags.x & (1 << face)) != 0;
}

bool inverted(Box box) {
    return box.flags.y != 0;
}

#endif