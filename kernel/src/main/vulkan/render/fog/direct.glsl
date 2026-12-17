#ifndef DT_FOG_DIRECT_GLSL
#define DT_FOG_DIRECT_GLSL

layout(push_constant) uniform Parameters {
    vec4 uColorDensity;
    float uAnisotropy;
    int uRadiositySize;
    int uProjected;
    float uFar;
    int uReferenceLimit;
    int uLights[16];
};
#include "../../lib/camera.glsl"
// 候选表容量有保证时，只编译解析区间和镂空纹素所需的数据访问
#if defined(DT_SINGLE_LIGHT) || defined(DT_TWO_LIGHTS) || defined(DT_CLASSIFY)
#define DT_INTERVALS_ONLY
#include "../data/world.glsl"
#include "../data/actor.glsl"
#include "../data/model.glsl"
#include "../../lib/box_geometry.glsl"
#include "../../lib/surface.glsl"
#else
#include "../../lib/query.glsl"
#endif
#include "../data/light.glsl"
#include "../radiosity/radiosity_grid.glsl"

layout(set=0,binding=8) uniform sampler2D uAtlas;
layout(set=1,binding=4) uniform sampler2D uLinearDepth;
layout(set=1,binding=12) uniform sampler3D uRadiosity;
layout(rgba16f,set=1,binding=16) uniform writeonly image2D uOutput;
#include "planes.glsl"

#ifdef DT_SINGLE_LIGHT
#define FOG_LIGHT_COUNT 1
#elif defined(DT_TWO_LIGHTS)
#define FOG_LIGHT_COUNT 2
#else
#define FOG_LIGHT_COUNT lightCount
#endif

#ifndef DT_CLASSIFY
#include "intervals.glsl"

const float PI = 3.14159265;
float phaseHG(float cosine) {
    float g = uAnisotropy;
    float d = max(1e-8,1.0+g*g-2.0*g*clamp(cosine,-1.0,1.0));
    return (1.0-g*g)/(4.0*PI*d*sqrt(d));
}

// 灯面区域张开的立体角
// 近距离对四角求差，远处退化为投影面积除以距离平方
float cornerAngle(vec2 xz,float h) {
    return atan(xz.x*xz.y,h*sqrt(dot(xz,xz)+h*h));
}

float areaWeight(Light light,vec3 fromLamp,float h,out vec3 delta) {
    vec3 local = lightLocal(light,fromLamp);
    vec4 rect;
    if (!areaRect(light,local,rect)) return 0.0;
    float side = light.positionRadius.w;
    vec3 q = local-vec3(rect.x,0,rect.y);
    float d = max(length(q),1e-8);
    delta = rotateLight(light.rotation,-q);
    float solid;
    if (d>3.0*max(rect.z,rect.w)) {
        solid = rect.z*rect.w*h/(d*d*d);
    } else {
        vec2 lo = q.xz-0.5*rect.zw;
        vec2 hi = q.xz+0.5*rect.zw;
        solid = cornerAngle(hi,h)+cornerAngle(lo,h)
                -cornerAngle(vec2(lo.x,hi.y),h)-cornerAngle(vec2(hi.x,lo.y),h);
    }
    return max(solid,0.0)*light.gain/(side*side);
}

#ifndef DT_INTERVALS_ONLY
bool lightVisibleAt(Pencil lens,vec3 point,vec3 toLight) {
    vec3 d = lens.k*toLight-lens.d*lens.normal;
    if (lens.d>0.0) {
        float y = -dot(lens.normal,toLight);
        d *= y/max(y*lens.k+lens.d,1e-12);
    }
    float distance = length(d);
    if (distance<1e-6) return true;
    return !traceAny(Ray(point,d/distance,1e-6),distance,uAtlas,0.0);
}

#endif

// 沿视线剪出发光的半空间
// 有限扩散时以外接锥快速裁剪，圆形边缘由 areaRect 逐点处理
bool illuminated(Light light,Pencil lens,vec3 eye,vec3 ray,inout float a,inout float b) {
    vec3 delta = eye-light.positionRadius.xyz;
    vec2 h = vec2(dot(lens.normal,delta),dot(lens.normal,ray));
    clipRay(h,a,b);
    if (light.slope<FULL_SPREAD) {
        vec2 extent = vec2(0.5*light.positionRadius.w,0)+h*light.slope;
        vec2 p = lightLocal(light,delta).xz, d = lightLocal(light,ray).xz;
        clipRay(extent+vec2(p.x,d.x),a,b);
        clipRay(extent-vec2(p.x,d.x),a,b);
        clipRay(extent+vec2(p.y,d.y),a,b);
        clipRay(extent-vec2(p.y,d.y),a,b);
    }
    return a<b;
}

// 第 k 位的编号按二进制拆成五项
// 分别统计可见位，就能一次求出四段的可见部分重心
vec4 visibleCenter(uvec4 mask) {
    uvec4 m = ~mask;
    ivec4 sum = bitCount(m&0xAAAAAAAAu) + 2*bitCount(m&0xCCCCCCCCu) +
                4*bitCount(m&0xF0F0F0F0u) + 8*bitCount(m&0xFF00FF00u) + 16*bitCount(m&0xFFFF0000u);
    return (vec4(sum)/max(vec4(1),vec4(bitCount(m)))+0.5)/32.0;
}

// 点光和远处的全角面光有相同的距离权重，可以并行计算四段，面光另乘发光面余弦
float integrateDistant(Arc arc,float distance2,float scale2,bool area,vec2 height) {
    float g = uAnisotropy, density = uColorDensity.w;
    vec4 value = vec4(0);
    for (int j=0; j<4; ++j) {
        vec4 steps = vec4(0,1,2,3)+4*j+visibleCenter(hidden[j]);
        vec4 angle = arc.start+(arc.span/STEPS)*steps;
        vec4 radius = arc.offset/cos(angle);
        vec4 x = radius*sin(angle);
        vec4 distance = sqrt(x*x+distance2);
        vec4 inv = 1.0/max(distance,vec4(1e-8));
        vec4 a = max(vec4(1e-8),1.0+g*g+2.0*g*clamp(x*inv,-1.0,1.0));
        vec4 phase = (1.0-g*g)/(4.0*PI*a*sqrt(a));
        vec4 t = arc.projected+x;
        vec4 weight = exp(-density*(t+distance))*phase;
        weight *= radius*radius/(x*x+scale2);
        if (area) weight *= max(vec4(0),(height.x+t*height.y)*inv);
        value += weight*vec4(32-bitCount(hidden[j]));
    }
    return dot(value,vec4(1))*(arc.span*density/(COVERAGE*arc.offset));
}

#ifndef DT_INTERVALS_ONLY
// 光心与视线的夹角沿有效区间单调变化。按散射峰所在端估算相函数分母，
// 避免强各向异性让背向光束也用最高精度。灯强不参与采样预算
float samplingRisk(Light light,float along,float distance2) {
    float g = abs(uAnisotropy);
    float alignment = along*inversesqrt(max(1e-12,distance2+along*along));
    float denominator = 1.0+g*g-2.0*g*alignment;
    float phase = (1.0-smoothstep(0.03,0.12,denominator))*smoothstep(0.50,0.78,g);
    float beam = light.type == LIGHT_AREA ? 1.0-smoothstep(1.0/30.0,0.14,light.slope) : 0.0;
    return max(phase,beam);
}
#endif

float integrateLight(Light light,int slot,vec3 eye,vec3 ray,float limit) {
    vec3 origin = light.positionRadius.xyz;
    vec3 r = origin-eye;
    Pencil lens = lightPencil(light);
    bool area = light.type==LIGHT_AREA;
    float begin = 0, end = limit;
    if (area && !illuminated(light,lens,eye,ray,begin,end)) return 0.0;

    float density = uColorDensity.w;
    float y = dot(r,ray);
    vec3 perp = r-ray*y;
    float side = light.positionRadius.w;
    // 有限灯面在近处展开；小角度下扩大换元尺度，使取样覆盖狭长的照明区间
    float radius = area ? side*max(0.245,0.5/max(light.slope,1e-6)) : 0.0125;
    float distance2 = dot(perp,perp);
    float scale2 = distance2+radius*radius;
    // 强前向或后向散射的能量集中在积分区间的端部；调整张角尺度，衰减仍用实际距离
    float focus = max(0.0,(abs(uAnisotropy)-0.45)/0.55);
    float b = sqrt(scale2)/(1.0-focus*focus);
    bool parallel = area && light.slope==0.0;
    // 极窄角时两个反正切几乎相等，直接按距离积分可以保留有效位。
    bool linear = parallel || (area && b>4.0*max(abs(begin-y),abs(end-y)));
    float start = linear ? begin : atan(begin-y,b);
    float span = (linear ? end : atan(end-y,b))-start;
    if (span<=1e-7) return 0.0;
    Arc arc = Arc(begin,end,y,linear ? 0.0 : b,start,span);

    for (int j=0; j<4; ++j) hidden[j] = uvec4(0);
#ifdef DT_INTERVALS_ONLY
    collectIntervals(slot,lens,eye,ray,origin,arc,true);
    const bool projected = true;
    const int fallback = 0;
#else
    // 在灯具和投影槽不变时，调光只缩放积分值。窄束和强各向异性的能量更集中
    if (light.colorIntensity.w<=0.0) return 0.0;
    float risk = samplingRisk(light,uAnisotropy>=0.0 ? y-begin : end-y,distance2);
    bool detailed = lightCount<=2 || risk>0.25;
    bool projected = collectIntervals(slot,lens,eye,ray,origin,arc,detailed);
    // 有投影槽的灯在候选过多时使用 16～32 点，未分配槽的灯按散射方向调整下限
    int fallback = 64;
    if (lightCount>2) {
        if (slot>=0) {
            fallback = int(round(mix(16.0,32.0,risk)));
        } else {
            float minimum = mix(6.0,4.0,smoothstep(0.50,0.78,abs(uAnisotropy)));
            fallback = int(round(mix(minimum,32.0,risk)));
        }
    }
#endif
    if (projected && !linear && (!area || (lens.d==0.0 && scale2>9.0*side*side))) {
        vec2 height = vec2(-dot(r,lens.normal),dot(ray,lens.normal));
        return integrateDistant(arc,distance2,scale2,area,height);
    }

    // 光束边缘的过渡区极窄时，每个 32 位区间再拆四段
    int parts = area && light.slope>0.0 && light.slope<0.024 ? 4 : 1;
    int width = 32/parts;
    int samples = projected ? STEPS*parts : fallback;
    float sum = 0.0;
    for (int i=0; i<samples; ++i) {
        int visible = 1;
        if (projected) {
            int lane = i/parts;
            uint mask = hidden[lane>>2][lane&3];
            visible = width-bitCount(bitfieldExtract(mask,(i&(parts-1))*width,width));
            if (visible==0) continue;
        }
        float t = rayDistance(arc,(float(i)+0.5)/samples);
        vec3 delta = r-ray*t;
#ifndef DT_INTERVALS_ONLY
        if (!projected && !lightVisibleAt(lens,eye+ray*t,delta)) continue;
#endif

        float weight = 1.0;
        if (parallel) {
            delta = -lens.normal*max(-dot(lens.normal,delta),0.0);
            weight = PI/(side*side);
        } else if (area) {
            float h = max(0.0,-dot(lens.normal,delta));
            weight = areaWeight(light,-delta,h,delta);
            if (weight<=0.0) continue;
            if (!linear) weight *= (b*b+(t-y)*(t-y))/b;
        } else {
            weight = (b*b+(t-y)*(t-y))/(b*(scale2+(t-y)*(t-y)));
        }
        float distance = max(length(delta),1e-8);
        sum += float(visible)*weight*phaseHG(dot(ray,delta)/distance)*exp(-density*(t+distance));
    }
    return sum*(span*density/(projected ? COVERAGE : samples));
}

vec3 indirectSource(vec3 coord,float n,vec3 positive,vec3 negative) {
    // 延拓最外层格心的辐照度，用格外欧氏距离连续衰减，避免显出网格盒面
    vec3 sampleCell = clamp(coord, 0.5, n-0.5);
    vec3 outside = (coord-sampleCell)*0.5;
    float distance2 = dot(outside,outside);
    float fade = (1.0-smoothstep(36.0,64.0,distance2))/(1.0+distance2);
    if (fade <= 0.0) return vec3(0);
    vec3 uv = sampleCell/n;
    vec3 light = vec3(0);
    for (int axis=0; axis<3; ++axis) {
        vec3 at = vec3(uv.xy,(uv.z+2.0*axis)/6.0);
        light += positive[axis]*textureLod(uRadiosity,at,0.0).rgb;
        at.z += 1.0/6.0;
        light += negative[axis]*textureLod(uRadiosity,at,0.0).rgb;
    }
    return light*fade;
}

// 限定在辐照度网格及其衰减带内
// 由网格中心的张角分配采样，避开远离场景的空区
vec3 indirectScatter(vec3 eye,vec3 ray,float limit) {
    if (uRadiositySize==0) return vec3(0);
    vec3 origin;
    float spacing;
    radiosityGrid(uRadiositySize,origin,spacing);
    float n = float(uRadiositySize);
    vec3 center = origin+0.5*n*spacing;
    vec3 offset = center-eye;
    vec3 reach = vec3((0.5*n+16.0)*spacing);
    float a = 0.0, b = limit;
    for (int axis=0; axis<3; ++axis) {
        clipRay(vec2(reach[axis]-offset[axis],ray[axis]),a,b);
        clipRay(vec2(reach[axis]+offset[axis],-ray[axis]),a,b);
    }
    if (a>=b) return vec3(0);

    // 同一视线上的方向权重恒定
    // 总和归一化，保持均匀照明下的能量
    vec3 positive, negative;
    for (int axis=0; axis<3; ++axis) {
        positive[axis] = phaseHG(ray[axis]);
        negative[axis] = phaseHG(-ray[axis]);
    }
    float norm = dot(positive+negative,vec3(1));
    float sigma = uColorDensity.w;
    float w = 0.5*n*spacing;
    float t0 = dot(offset,ray);
    // 光学厚度较大时把取样中心移向能看清的近端
    t0 = mix(t0,a,smoothstep(0.8,2.0,sigma*w));
    w = min(w,1.5/sigma);
    const int SAMPLES = 24;
    float theta = atan(a-t0,w);
    float stepAngle = (atan(b-t0,w)-theta)/SAMPLES;
    vec3 sum = vec3(0);
    for (int i=0; i<SAMPLES; ++i) {
        float q = tan(theta+(float(i)+0.5)*stepAngle);
        float t = t0+w*q;
        vec3 coord = (eye-origin+ray*t)/spacing;
        sum += indirectSource(coord,n,positive,negative)*((1.0+q*q)*exp(-sigma*t));
    }
    return sum*(sigma*stepAngle*w/norm);
}

vec3 scatter(vec2 uv,float depth,float indirectWeight) {
    vec3 start = reconstructViewPosition(uv,0.0);
    vec3 slope = reconstructViewPosition(uv,1.0)-start;
    vec3 eye = viewToWorld(start);
    vec3 ray = transpose(mat3(uView))*normalize(slope);
    float limit = min((depth>0.0 ? depth : uFar)*length(slope),14.0/uColorDensity.w);
    vec3 color = vec3(0);
#ifndef DT_INTERVALS_ONLY
    int next = 0;
#endif
    for (int i=0; i<FOG_LIGHT_COUNT; ++i) {
#ifdef DT_INTERVALS_ONLY
        int slot = i;
#else
        int slot = -1;
        if (next<uProjected && sourceLight(next)==i) slot = next++;
#endif
        Light light = lights[i];
        color += light.colorIntensity.rgb*(light.colorIntensity.w*integrateLight(light,slot,eye,ray,limit));
    }
    if (indirectWeight>0.0) color += indirectWeight*indirectScatter(eye,ray,limit);
    return clamp(color*uColorDensity.rgb,vec3(0),vec3(65504));
}
#endif
#endif
