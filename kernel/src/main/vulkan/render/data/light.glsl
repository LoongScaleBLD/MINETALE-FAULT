#ifndef DT_LIGHT_DATA_GLSL
#define DT_LIGHT_DATA_GLSL

const int LIGHT_AREA = 1;
const float FULL_SPREAD = 1e7; // 180° 在 ScenePacker 中的有限编码

vec3 rotateLight(vec4 q, vec3 v) {
    return v + 2.0 * cross(q.xyz, cross(q.xyz, v) + q.w * v);
}

// ScenePacker 上传：SSBO binding 5，std430，只读。元素步幅 64 字节，按 16 字节对齐
struct Light {
    vec4 positionRadius; // xyz 为世界位置，w 为 Java 的 radius，面光源按边长使用
    vec4 colorIntensity; // rgb 为光色，w 为强度
    vec4 rotation; // xyzw 四元数，将灯的局部方向旋转到世界空间
    int type;
    float slope; // 扩散半角的正切
    float gain; // 发光方向受限后保持总通量
    float correction; // 完整圆盘的积分补偿
};

vec3 lightLocal(Light light, vec3 v) {
    return rotateLight(vec4(-light.rotation.xyz, light.rotation.w), v);
}

// 灯面位于局部 XZ 平面。返回可向 p 发光的矩形中心和边长。
bool areaRect(inout Light light, vec3 p, out vec4 rect) {
    float r = 0.5*light.positionRadius.w;
    if (p.y <= 0.0) return false;
    if (light.slope == 0.0) {
        rect = vec4(p.xz,0,0);
        return all(lessThanEqual(abs(p.xz),vec2(r)));
    }
    if (light.slope >= FULL_SPREAD) {
        rect = vec4(0,0,light.positionRadius.ww);
        return true;
    }
    float span = p.y*light.slope;
    // 扩散圆盘完整落在灯面上，直接求中心与直径。窄角下先加减再相减会丢失有效位。
    if (max(abs(p.x),abs(p.z))+span <= r) {
        rect = vec4(p.xz,vec2(2.0*span));
        float t = 0.125*light.slope*light.slope;
        vec3 q = 1.0/(1.0+t*vec3(1,5,9));
        vec3 w = q*q;
        light.gain *= light.correction*dot(w.xy,vec2(0.875,0.75))/dot(w,vec3(1,2,1));
        return true;
    }
    vec2 near = max(abs(p.xz)-r,0.0);
    if (dot(near,near) >= span*span) return false;
    vec2 support = sqrt(max(vec2(0),span*span-near.yx*near.yx));
    vec2 a = max(p.xz-support,vec2(-r));
    vec2 b = min(p.xz+support,vec2(r));
    rect = vec4(0.5*(a+b),b-a);
    if (any(lessThanEqual(b,a))) return false;
    vec2 q = (rect.xy-p.xz)/span;
    vec2 extent = rect.zw/span;
    const vec4 centers = vec4(-0.375,-0.125,0.125,0.375);
    vec4 x = q.x + extent.x*centers;
    vec4 y = q.y + extent.y*centers;
    vec4 w = vec4(0), total = vec4(0);
    for (int i=0; i<4; ++i) {
        vec4 r2 = x*x+y[i]*y[i];
        vec4 power = 1.0/(1.0+r2*light.slope*light.slope);
        power *= power;
        w += power*max(vec4(0),1.0-r2);
        total += power;
    }
    float factor = dot(w,vec4(1))/max(dot(total,vec4(1)),1e-19);
    float full = min(1.0,0.25*extent.x*extent.y);
    light.gain *= factor*mix(1.0,light.correction,full*full);
    return true;
}

layout(std430, set = 0, binding = 5) readonly buffer LightBuffer {
    // 头部 16 字节：两个 int 后补齐 8 字节，使首个 Light 按 16 字节对齐
    int lightCount; // 光源总数
    int pointLightEnd; // 最后一盏点光源的索引加一
    Light lights[];
};

#endif