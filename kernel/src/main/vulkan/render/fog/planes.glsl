#ifndef DT_FOG_PLANES_GLSL
#define DT_FOG_PLANES_GLSL

// 对应 TraceLayout.fogGrid。扇区数只影响候选筛选，区间端点使用实际视线
const int COUNTERS = 8192;
int sectorCount() {
#if defined(DT_SINGLE_LIGHT) || defined(DT_TWO_LIGHTS)
    return 512;
#else
    return uProjected > 16 ? 256 : 512;
#endif
}

int sourceLight(int slot) {
    if (uProjected <= 16) return uLights[slot];
    return (uLights[slot>>1] >> ((slot&1)*16)) & 65535;
}

// 即便所有裁剪面落入同一扇区，面数也小于投影区字数 / 12，低 18 位足够。
// 仅在候选数不超过 144 时需要精确代价，此时最大为 144 × 24，不会溢出高 14 位。
const uint COUNT_BITS = 18u;
const uint COUNT_MASK = (1u<<COUNT_BITS)-1u;
const uint WHOLE_BOX = 1u<<31;
const uint CUTOUT_FACE = 1u<<30;
const uint EXTERIOR_SHELL = 1u<<29;
const uint FACE_MASK = EXTERIOR_SHELL-1u;

// 表面分桶结束后借用投影表，主着色开始前归还。
#define DT_FOG_PLANES
#include "../data/shadow_bounds.glsl"
// 每对灯与世界盒占六个面，每面三行 vec4。紧随其后的引用区按单字寻址。
uint referenceWord(int bin) {
#if defined(DT_SINGLE_LIGHT) || defined(DT_TWO_LIGHTS)
    // FogGrid.coversAll 保证引用步长等于每盏灯的面数。每面 12 字，省去逐视线读取世界盒数。
    return uint((bin + 12*uProjected)*uReferenceLimit);
#else
    return uint(worldCount*uProjected)*72u + uint(bin*uReferenceLimit);
#endif
}
#if defined(DT_CLASSIFY) || defined(DT_SPARSE)
uint jobCapacity() {
    return FOG_STORAGE-referenceWord(uProjected*sectorCount());
}
#endif

// 面光的散射能量取自实际灯面。雾中遮挡用光束的代表方向 k*(P-L)+d*N，
// 保留集中光束的轮廓。k=1、d=0 时从灯心发散，k=0 时平行。用齐次形式避免窄角产生极远的虚拟光心。
struct Pencil {
    vec3 normal;
    float k;
    float d;
    vec3 axisX;
    vec3 axisY;
};

Pencil lightPencil(Light light) {
    vec3 n = rotateLight(light.rotation,vec3(0,1,0));
    bool directed = light.type==LIGHT_AREA && light.slope<FULL_SPREAD;
    float k = directed ? light.slope/(1.0+light.slope) : 1.0;
    float d = directed ? 0.5*light.positionRadius.w/(1.0+light.slope) : 0.0;
    vec3 axis = isPerspective() ? k*(uCameraPosition.xyz-light.positionRadius.xyz)+d*n : uCameraForwardAndMode.xyz;
    axis = dot(axis,axis)>1e-15 ? normalize(axis) : uCameraForwardAndMode.xyz;
    vec3 x = normalize(cross(axis,abs(axis.z)<0.8 ? vec3(0,0,1) : vec3(0,1,0)));
    return Pencil(n,k,d,x,cross(axis,x));
}

vec2 projectAxis(Pencil lens,vec3 v) {
    return vec2(dot(lens.axisX,v),dot(lens.axisY,v));
}

// 将平面上的方向连续映射到菱形周长。扇区只决定检查哪些面，区间端点使用真实相机射线。
float polar(vec2 v) {
    float w = v.x/max(1e-20,abs(v.x)+abs(v.y));
    return v.y>=0.0 ? 0.25-0.25*w : 0.75+0.25*w;
}
#endif
