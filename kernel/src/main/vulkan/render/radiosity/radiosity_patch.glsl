// 每个模型缓存六个面积加权面片。首片的 areaVector、diffuse、emission 的 w 分别保存模型尺寸 xyz。
struct ModelPatch {
    vec4 center;
    vec4 areaVector;
    vec4 diffuse;
    vec4 emission;
};
layout(std430, set = 1, binding = 27) buffer ModelPatches { ModelPatch patches[]; };
