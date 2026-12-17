#ifndef DT_PROJECT_GLSL
#define DT_PROJECT_GLSL

// X 的低两位为纹素行列奇偶性，最高位标记窄条，中间 29 位是全场景唯一面号
// 每个硬件实例至少占 64 字节，软件节点树的单位开销更大，单个 SSBO 的实例上限足够
const uint FACE_MASK = 0x7ffffffcu;
const uint STRIP = 0x80000000u;

// 常规窄条的两条距离编码都小于 128
// 第二个字的最高位可区分三条边交会的端点
bool isEndpoint(uvec2 data) {
    return (data.x & data.y & STRIP) != 0u;
}
const uint FACE_END = 180u << 8;
const uint TEXEL_START = 181u << 8;
const uint TEXEL_CUT = 206u << 8;
// 两条边都在编码范围外时，方向位空闲。全零方向仅用于 1×1 材质的面内区域
const uint CONSTANT_INTERIOR = FACE_END | (FACE_END << 16);

uint texelParity(vec2 texel) {
    ivec2 cell = ivec2(floor(texel));
    return uint((cell.x & 1) | ((cell.y & 1) << 1));
}

// 每条直线 16 位。法向量按 L1 归一化后只需两个符号和 |x|，半个像素的支撑半径恒为 0.5。
uint packEdge(float x, float y, float distanceCode) {
    uint slope = uint(round(clamp(abs(x), 0.0, 1.0) * 63.0));
    return (uint(round(distanceCode)) << 8) | (uint(y < 0.0) << 7) | (uint(x < 0.0) << 6) | slope;
}

vec3 unpackEdge(uint edge) {
    float x = float(edge & 63u) / 63.0;
    vec2 n = vec2(x, 1.0-x) * mix(vec2(1), vec2(-1), notEqual(uvec2(edge) & uvec2(64,128), uvec2(0)));
    float d = float(edge >> 8);
    float distance = d <= 180.0 ? d/120.0 : d >= 205.0 ? (255.0-d)/100.0 : (217.5-d)/25.0;
    return vec3(n, distance);
}

#endif
