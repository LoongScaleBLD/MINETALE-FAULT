#ifndef DT_FOG_INTERVALS_GLSL
#define DT_FOG_INTERVALS_GLSL

// 相机射线到光源的垂距 b、沿射线的投影 t0。以 θ=atan((t-t0)/b) 换元，
// 逆平方衰减与 dt 合并为 dθ/b；平行光束单独使用线性距离
struct Arc {
    float nearT;
    float farT;
    float projected;
    float offset;
    float start;
    float span;
};

float rayPositionInArc(Arc arc,float distance) {
    float a = arc.offset>0.0 ? atan(distance-arc.projected,arc.offset) : distance;
    return clamp((a-arc.start)/arc.span,0.0,1.0);
}

float rayDistance(Arc arc,float t) {
    float a = arc.start+t*arc.span;
    return arc.offset>0.0 ? arc.projected+arc.offset*tan(a) : a;
}

// 一个面只可能遮挡视线上的连续区间。按张角记录并集，细分条带只在寄存器内存在
// 16 个积分区间各有 32 位覆盖信息，多个面重复覆盖的部分只扣一次
const int STEPS = 16;
const int COVERAGE = 32*STEPS;
uvec4 hidden[4];

// 相邻视线各偏移四分之一格，避免所有像素在同一张角舍入。相位只取决于当前像素。
#ifdef DT_SPARSE
uvec2 sampleIndex;
#endif
float phaseOffset() {
#ifdef DT_SPARSE
    uvec2 p = sampleIndex;
#else
    uvec2 p = gl_GlobalInvocationID.xy;
#endif
    return ((p.x+p.y)&1u)==0u ? -0.25 : 0.25;
}

int boundary(Arc arc,float distance) {
    return int(round(rayPositionInArc(arc,distance)*COVERAGE+phaseOffset()));
}

uvec4 preceding(int index) {
    ivec4 count = clamp(index-ivec4(0,32,64,96),ivec4(0),ivec4(32));
    return mix((uvec4(1)<<(count&31))-1u,uvec4(~0u),equal(count,ivec4(32)));
}

void occlude(int begin,int end) {
    if (end<=begin) return;
    for (int i=0; i<4; ++i) {
        hidden[i] |= preceding(end-128*i)&~preceding(begin-128*i);
    }
}

void clipRay(vec2 equation,inout float a,inout float b) {
    // 截取满足 x+t*y >= 0 的部分。平行时常数项决定取舍
    float t = -equation.x/(abs(equation.y)>1e-20 ? equation.y : (equation.y<0.0 ? -1e-20 : 1e-20));
    if (equation.y<0.0) b = min(b,t);
    else a = max(a,t);
}

// 视线与遮挡面的交点在 UV 空间沿一条直线运动，跨过纹素边界才须重查透明度
// 把纹素边界参数按齐次分母还原到视线距离，镜像和负 UV 沿用图集寻址
void cutAlpha(int task,vec2 u,vec2 v,vec2 w,float a,float b,Arc arc) {
    WorldBox owner = worldBoxes[task/BOX_FACE_COUNT];
    vec4 tex = boxes[owner.box].uv[task%BOX_FACE_COUNT];
    ivec4 region = models[actors[owner.actor].model.x].atlas;
    float wa = w.x+a*w.y, wb = w.x+b*w.y;
    vec2 p = vec2(u.x,v.x), q = vec2(u.y,v.y);
    vec2 uv0 = boxFaceUV(tex,clamp(0.5+0.5*(p+a*q)/wa,0.0,1.0));
    vec2 uv1 = boxFaceUV(tex,clamp(0.5+0.5*(p+b*q)/wb,0.0,1.0));
    vec2 start = uv0*vec2(region.zw), delta = (uv1-uv0)*vec2(region.zw);
    vec2 stride = 1.0/max(abs(delta),vec2(1e-25));
    vec2 c = mix(floor(start)+1.0,ceil(start)-1.0,lessThan(delta,vec2(0)));
    vec2 edge = abs(c-start)*stride;
    edge = mix(edge,vec2(2),equal(delta,vec2(0)));
    int first = boundary(arc,a);
    int last = boundary(arc,b);
    if (last<=first) return;
    // 大面积重复平铺时，直接取被覆盖的各子区间中心，限制单个面的成本
    if (abs(delta.x)+abs(delta.y)>float(last-first)) {
        for (int i=first; i<last; ++i) {
            float t = rayDistance(arc,(float(i)+0.5-phaseOffset())/COVERAGE);
            vec2 uv = boxFaceUV(tex,clamp(0.5+0.5*(p+t*q)/(w.x+w.y*t),0.0,1.0));
            if (surfaceVisible(atlasFetch(uAtlas,region,uv,0))) hidden[i>>7][(i>>5)&3] |= 1u<<(i&31);
        }
        return;
    }
    float t = 0.0;
    for (int i=0; i<COVERAGE+3; ++i) {
        float next = min(1.0,min(edge.x,edge.y));
        float distance = mix(a,b,next*wa/mix(wb,wa,next));
        int end = next>=1.0 ? last : boundary(arc,distance);
        if (end>first && surfaceVisible(atlasFetch(uAtlas,region,mix(uv0,uv1,0.5*(t+next)),0))) {
            occlude(first,end);
        }
        if (next>=1.0 || end>=last) break;
        edge += mix(vec2(0),stride,lessThanEqual(edge,vec2(next)));
        first = end;
        t = next;
    }
}

vec4 fogPlane(int address) {
    return uintBitsToFloat(fogRows[address]);
}

vec2 planeRay(int address,vec3 offset,vec3 ray) {
    vec4 plane = fogPlane(address);
    return vec2(plane.w+dot(plane.xyz,offset),dot(plane.xyz,ray));
}

void storeInterval(vec2 interval,Arc arc) {
    if (interval.y>interval.x) occlude(boundary(arc,interval.x),boundary(arc,interval.y));
}

void clipBox(int base,uint entry,vec3 offset,vec3 ray,Arc arc,inout float lo,inout float hi) {
    vec3 v = isPerspective() ? ray : vec3((mat3(uView)*offset).xy,1);
    float lower = isPerspective() ? 0.0 : lo;
    float upper = isPerspective() ? 1e23 : hi;
    for (int i=0; i<9; ++i) {
        vec4 plane = fogPlane(base+i);
        float h = dot(v,plane.xyz);
        if (plane.w<0.0) upper = min(upper,h);
        else lower = max(lower,h);
    }
    if (upper<=lower) {
        hi = lo;
        return;
    }
    lo = max(lo,isPerspective() ? 1.0/upper : lower);
    hi = min(hi,isPerspective() ? 1.0/max(lower,1e-23) : upper);
    // 封闭外壳的中心视线截于外壁。补采样共用中心深度，擦过壁板时保留壳内的遮挡。
    if (lo>=hi || (entry&EXTERIOR_SHELL)!=0u) return;

    vec2 x = planeRay(base+9,offset,ray);
    vec2 y = planeRay(base+10,offset,ray);
    vec2 z = planeRay(base+11,offset,ray);
    // 延伸体也包含盒内部。视线穿过盒时，从并集中扣掉盒内距离，保留两侧有效阴影。
    vec3 p = vec3(x.x,y.x,z.x), r = vec3(x.y,y.y,z.y);
    vec3 inv = 1.0/mix(r,vec3(1e-20),lessThan(abs(r),vec3(1e-20)));
    vec3 begin = (-1.0-p)*inv, end = (1.0-p)*inv;
    vec3 a = min(begin,end), b = max(begin,end);
    float enter = max(a.x,max(a.y,a.z)), leave = min(b.x,min(b.y,b.z));
    if (leave<=enter || leave<=lo || enter>=hi) return;
    if (enter>lo && leave<hi) storeInterval(vec2(lo,enter),arc);
    if (leave<hi) lo = leave;
    else hi = min(hi,enter);
}

// 扇区溢出或多灯下的几何开销过大时，改用有次数上限的直接遮挡查询。
bool collectIntervals(int slot,Pencil lens,vec3 eye,vec3 ray,vec3 origin,Arc arc,bool detailed) {
    if (worldCount==0) return true;
#ifndef DT_INTERVALS_ONLY
    if (slot<0) return false;
#endif
    vec2 uv = projectAxis(lens,isPerspective() ? ray : lens.k*(eye-origin)+lens.d*lens.normal);
    int sectors = sectorCount();
    int bin = slot*sectors+(int(floor(polar(uv)*sectors))&(sectors-1));
    uint header = fogWords[bin];
    int count = int(header&COUNT_MASK);
#ifndef DT_INTERVALS_ONLY
    // 短列表优先保留精确的纹素遮挡。长列表按投影时记录的几何类型决定开销。
    int cost = count+int(header>>COUNT_BITS);
    if (count>uReferenceLimit || (!detailed && count>24 && cost>144)) return false;
#endif
    vec3 offset = eye-uCameraPosition.xyz;
    vec2 opening = vec2(dot(lens.normal,eye-origin),dot(lens.normal,ray));
    // 相邻面常遮挡同一段视线。先合并两段相交区间，遇到第三段才把较短的一段写入掩码。
    vec2 first = vec2(1,-1), second = first;
    uint firstWord = referenceWord(bin);
    for (int j=0; j<count; ++j) {
        uint word = firstWord+uint(j);
        uint entry = fogRows[word>>2][word&3u];
        int index = int(entry&FACE_MASK);
        int p = 3*index;
        float a = arc.nearT, b = arc.farT;
        if ((entry&WHOLE_BOX)!=0u) {
            clipBox(p,entry,offset,ray,arc,a,b);
        } else {
            vec2 cap = planeRay(p,offset,ray);
            vec2 u = planeRay(p+1,offset,ray);
            vec2 v = planeRay(p+2,offset,ray);
            vec2 w = vec2(1,0)+lens.k*cap;
            clipRay(cap,a,b);
            clipRay(w-u,a,b);
            clipRay(w+u,a,b);
            clipRay(w-v,a,b);
            clipRay(w+v,a,b);
            if (lens.d>0.0) clipRay(opening-lens.d*cap,a,b);
            if (a<b && (entry&CUTOUT_FACE)!=0u) {
                cutAlpha(index-slot*worldCount*BOX_FACE_COUNT,u,v,w,a,b,arc);
                continue;
            }
        }
        if (a>=b) continue;
        if (a<=first.y && b>=first.x) {
            first = vec2(min(first.x,a),max(first.y,b));
        } else if (a<=second.y && b>=second.x) {
            second = vec2(min(second.x,a),max(second.y,b));
        } else {
            if (second.y-second.x < first.y-first.x) {
                vec2 swap = first;
                first = second;
                second = swap;
            }
            storeInterval(first,arc);
            first = vec2(a,b);
        }
    }
    storeInterval(first,arc);
    storeInterval(second,arc);
    return true;
}
#endif
