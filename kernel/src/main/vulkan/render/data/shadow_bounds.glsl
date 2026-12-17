#ifndef DT_SHADOW_BOUNDS_GLSL
#define DT_SHADOW_BOUNDS_GLSL

// TraceStorage 对应 set 1 binding 24，std430。Shadow 初始化和清零，
// DT_BUILD_RAY_BOUNDS 变体可读写，其余变体只读
// uShadowGrid 由 ShadowPass 通过推送常量设置，x 为每个立方体面的格边长，y 为缓存灯数
const int SHADOW_CUBE_FACES = 6;
const uint LAYER_BITS = 8u; // 32 盏灯 × 6 层
const uint LAYER_MASK = (1u << LAYER_BITS) - 1u;
const int LIGHT_TILE_SIZE = 16;
const int LIGHTS_PER_MASK = 128;
const uint MAX_VOLUMES = 786432u;
const uint PROJECTIONS_PER_GROUP = 16u;
const uint MAX_PROJECTIONS = 65535u * PROJECTIONS_PER_GROUP;
const int REFERENCES_PER_CELL = 14;
const int REFERENCE_ALLOCATOR_WORDS = 1;

// 阴影体池上限 786432，格内计数和阴影体索引各用 20 位
// 每档最多 6 × 204800 格，每格 14 引用，结束游标占低 25 位。
const uint VOLUME_MASK = (1u << 20) - 1u;
const uint CURSOR_MASK = (1u << 25) - 1u;
const uint SUBDIVIDED = 126u;
const uint NO_BLOCKER = 127u;
// 2 份共享数组和计数器共 7688 字节。包含缩小方向格后更密集的投影。
const uint DENSE_LIMIT = 960u;
const uint AREA_LIMIT = 96u; // 每个面光方向格的最大引用数，超出部分用几何查询
const float CELL_MARGIN = 2.5;
// 局部坐标的半宽为 1。细分时额外保留 1/8 半宽用于轮廓与透明裁切边界。
const float INTERIOR_SUPPORT = 1.125;

// 对 1 + L∞ 距离截取有序浮点高位，近界向下取整。接收点用同一把尺子
// 远界再舍去 4 位并向上取整，只有不透明面覆盖扩大的整格时才有效
uint shadowDepthKey(float distanceToLight) {
    return (floatBitsToUint(1.0 + distanceToLight) - 0x3f800000u) >> 15;
}

float blockerDepth(uint key) {
    return uintBitsToFloat(0x3f800000u + (key << 19)) - 1.0;
}

// 点光每个有效面占一槽，每槽三行，每行 16 字节。
// 面光每个遮挡物占两槽。首槽是灯空间到单位盒的逆变换或面中心及半轴。
// 次槽记录轴向与对角方向的范围、深度区间与实例编号。
// cap、u、v 为 [C U V] 的逆矩阵行，boxFace = 模型池中的 Box 索引 × 6 + 面号。
struct Volume {
    vec3 cap;
    int actor;
    vec3 u;
    int boxFace;
    vec3 v;
    bool opaque;
    int material; // 低 31 位为模型索引，最高位表示面内第零级不透明
};

#ifdef DT_FOG_PLANES
// 跳过队列头和扇区计数器。裁剪面、引用从前往后分配，补算任务从尾部倒序写入。
const uint FOG_STORAGE = 2u * MAX_PROJECTIONS - 4u - uint(COUNTERS);
#endif

#ifdef DT_BUILD_RAY_BOUNDS
layout(std430, set = 1, binding = 24) buffer RayBounds {
#else
layout(std430, set = 1, binding = 24) readonly buffer RayBounds {
#endif
    // 0..15：分桶命令 xyz、阴影体申请量。16..31：投影任务申请量、细分任务申请量、空位、溢出位（位 0 任务池，位 1 引用池）
    // 两次分桶完成后 select_primary 将 xyz 改写为主着色和回退着色命令
    // count 与 dispatch2.w 有效至下一次构建
    uint groups, groupsY, groupsZ, count;
    uvec4 dispatch2;
    // 以 vec4 连续存储，避免编译器展开大型定长结构体数组。
    // 首行 w 的低 31 位为非负 Actor 索引，最高位为全层不透明标记。第二行 w 为 boxFace。
    vec4 volumeRows[MAX_VOLUMES * 3u];
    // 仅构建使用。x 最高位标记实心盒，第 8..27 位为阴影体编号，低 8 位为灯号 × 6 + 方向面。
    // y 从低到高各 8 位为最小 x、最小 y、最大 x、最大 y，包含两端。
    // 细分任务从表尾反向分配。构建完成后整段可供主着色复用
#ifdef DT_FOG_PLANES
    uvec4 fogWork;
    uint fogWords[COUNTERS];
#ifdef DT_CLASSIFY
    uint fogJobs[FOG_STORAGE];
#else
    uvec4 fogRows[FOG_STORAGE/4u];
#endif
#elif defined(DT_LIGHT_TILES)
    uvec4 lightMasks[MAX_PROJECTIONS/2u];
#elif defined(DT_COARSE) || defined(DT_QUEUED)
    uint tileX, tileY, tileZ, tileCount;
    uint tileXY[2u * MAX_PROJECTIONS - 4u];
#else
    uvec2 projections[MAX_PROJECTIONS];
#endif
    // 格计数及最近深度、全局分配计数、格游标及整格遮挡深度、引用池、反射射线束
    uint entries[];
};

#if !defined(DT_FOG_PLANES) && !defined(DT_BUILD_LIGHT_TILES)
Volume loadVolume(uint q) {
    uint base = 3u * q;
    vec4 cap = volumeRows[base];
    vec4 u = volumeRows[base + 1u];
    vec4 v = volumeRows[base + 2u];
    int tag = floatBitsToInt(cap.w);
    return Volume(cap.xyz, tag & 0x7fffffff, u.xyz, floatBitsToInt(u.w), v.xyz, tag < 0, floatBitsToInt(v.w));
}

bool volumeOverflow() {
    return count > MAX_VOLUMES || dispatch2.w != 0u;
}

int shadowCells() {
    return uShadowGrid.y * SHADOW_CUBE_FACES * uShadowGrid.x * uShadowGrid.x;
}

// 各索引以 entries 的 uint 元素为单位
int cellCountIndex(int slot) {
    return slot;
}

int referenceAllocatorIndex() {
    return shadowCells();
}

// 分配阶段写入区间起点，填充阶段原子递增，填充结束后是末尾后一位
int cellCursorIndex(int slot) {
    return referenceAllocatorIndex() + REFERENCE_ALLOCATOR_WORDS + slot;
}

int volumeReferenceStart() {
    return cellCursorIndex(shadowCells());
}

uint volumeReferenceIndex(uint index) {
    return uint(volumeReferenceStart()) + index;
}

int volumeReferenceCapacity() {
    return shadowCells() * REFERENCES_PER_CELL;
}

// 细分格内最多 16 + 16×960 个字。相对偏移和数量各 16 位，单次读取取得区间。
uvec2 shadowRange(uint cursor, uint range, uint sector) {
    uint end = cursor & CURSOR_MASK;
    if ((cursor >> 25) != SUBDIVIDED) return uvec2(end - (range & VOLUME_MASK), end);
    uint header = entries[volumeReferenceIndex(end + sector)];
    uint first = end + (header & 65535u);
    return uvec2(first, first + (header >> 16));
}

int cellIndex(int layer, ivec2 q) {
    return (layer * uShadowGrid.x + q.y) * uShadowGrid.x + q.x;
}
#endif
#endif
