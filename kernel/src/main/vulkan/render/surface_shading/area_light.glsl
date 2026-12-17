#ifndef DT_AREA_LIGHT_GLSL
#define DT_AREA_LIGHT_GLSL

layout(set = 0, binding = 11) uniform sampler2D uLtcMatrix;
layout(set = 0, binding = 12) uniform sampler2D uLtcAmplitude;

// LTC 边积分的有理近似，论文及许可见 ltc/README.md 和 LICENSE.txt
vec3 ltcEdge(vec3 a, vec3 b) {
    float x = clamp(dot(a,b), -1.0, 1.0);
    float y = abs(x);
    float v = (0.8543985 + (0.4965155 + 0.0145206*y)*y)
            / (3.4175940 + (4.1616724 + y)*y);
    float weight = x >= 0.0 ? v : 0.5*inversesqrt(max(1.0-x*x, 1e-7))-v;
    return cross(a,b)*weight;
}

// 跨地平线时使用振幅表的 alpha 通道近似裁剪积分
float squareIrradiance(mat3 rays) {
    vec3 a = normalize(rays[2]-rays[0]-rays[1]);
    vec3 b = normalize(rays[2]+rays[0]-rays[1]);
    vec3 c = normalize(rays[2]+rays[0]+rays[1]);
    vec3 d = normalize(rays[2]-rays[0]+rays[1]);
    vec3 sum = ltcEdge(a,b)+ltcEdge(b,c)+ltcEdge(c,d)+ltcEdge(d,a);
    if (min(min(a.z,b.z),min(c.z,d.z)) >= 0.0) return max(sum.z, 0.0);
    if (max(max(a.z,b.z),max(c.z,d.z)) <= 0.0) return 0.0;
    float magnitude = length(sum);
    vec2 uv = vec2(0.5+0.5*sum.z/max(magnitude,1e-10), magnitude);
    return magnitude * textureLod(uLtcAmplitude,(uv*63.0+0.5)/64.0,0.0).w;
}

vec3 integrateArea(Light light, Surface s, vec3 p, vec4 rect, vec3 N, vec3 Ng, vec3 V) {
    float side = light.positionRadius.w;
    vec3 center = rotateLight(light.rotation, vec3(rect.x,0,rect.y)-p);
    vec3 u = rotateLight(light.rotation,vec3(0.5*rect.z,0,0));
    vec3 v = rotateLight(light.rotation,vec3(0,0,0.5*rect.w));
    if (dot(center,Ng)+abs(dot(u,Ng))+abs(dot(v,Ng)) <= 0.0 || dot(center,N)+abs(dot(u,N))+abs(dot(v,N)) <= 0.0)
        return vec3(0);
    float power = light.colorIntensity.w/(side*side);
    if (light.slope == 0.0) {
        return ggxDirect(s.basecolor,s.roughness,s.metallic,N,V,center/p.y,
                light.colorIntensity.rgb,power*PI,1.0);
    }
    power *= light.gain;
    float distance = length(center);
    if (max(rect.z,rect.w) < 0.0005 * distance) {
        return ggxDirect(s.basecolor, s.roughness, s.metallic, N, V, center/distance,
                         light.colorIntensity.rgb, power*rect.z*rect.w, distance)
             * (p.y / distance);
    }
    float nv = clamp(dot(N,V),0.0,1.0);
    vec3 tangent = V-N*dot(N,V);
    if (dot(tangent,tangent)<1e-9)
        tangent = cross(N,abs(N.z)<0.9 ? vec3(0,0,1) : vec3(0,1,0));
    tangent = normalize(tangent);
    mat3 local = transpose(mat3(tangent,cross(N,tangent),N))*mat3(u,v,center);
    vec3 base = clamp(s.basecolor,0.0,1.0);
    float metallic = clamp(s.metallic,0.0,1.0);
    vec3 f0 = mix(vec3(0.04),base,metallic);
    vec3 energy = (1.0-f0)*(1.0-metallic)*base*squareIrradiance(local);
    if (nv > 0.0) {
        vec2 uv = (vec2(clamp(s.roughness,0.0,1.0),sqrt(1.0-nv))*63.0+0.5)/64.0;
        vec4 t = textureLod(uLtcMatrix,uv,0.0);
        vec2 amplitude = textureLod(uLtcAmplitude,uv,0.0).xy;
        mat3 inverseLtc = mat3(t.x,0,t.y, 0,1,0, t.z,0,t.w);
        energy += (f0*amplitude.x+(1.0-f0)*amplitude.y)*squareIrradiance(inverseLtc*local);
    }
    return energy*light.colorIntensity.rgb*power;
}

vec3 areaLighting(int index, Light light, Surface s, vec3 P, vec3 N, vec3 Ng,
                  vec3 V, float errorScale, sampler2D atlas, vec3 accumulated) {
    vec3 p = lightLocal(light,P-light.positionRadius.xyz);
    vec4 rect;
    if (!areaRect(light,p,rect)) return vec3(0);
    vec3 energy = integrateArea(light,s,p,rect,N,Ng,V);
    // 低对比度贡献仅作中心查询，最弱部分保留未遮挡能量。
    float contrast = maxComponent(energy/(vec3(0.02)+accumulated));
    if (contrast < 0.012) return energy;
    vec3 origin = P+Ng*max(rayBias(P,errorScale),receiverOffset);
    vec3 fromLight = lightLocal(light,origin-light.positionRadius.xyz);
    // 偏移射线起点后，窄角光束的截面随起点平移，并限制在物理灯面内。
    if (light.slope < FULL_SPREAD) {
        vec2 extent = max(0.5*(light.positionRadius.w-rect.zw),vec2(0));
        rect.xy = clamp(fromLight.xz+(rect.xy-p.xz),-extent,extent);
    }
#ifndef DT_COARSE
    if (contrast < 0.076) {
        vec3 L = rotateLight(light.rotation,vec3(rect.x,0,rect.y)-fromLight);
        float d = length(L);
        return traceAny(Ray(origin,L/max(d,1e-8),1e-6),d,atlas,0.0) ? vec3(0) : energy;
    }
#endif
    float visibility = areaVisibility(index,light,origin,fromLight,rect,lightLocal(light,Ng),atlas);
    return energy*visibility;
}
#endif
