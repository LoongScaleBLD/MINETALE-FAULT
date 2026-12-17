#extension GL_EXT_ray_query : require
layout(set=0,binding=18) uniform accelerationStructureEXT uScene;

RayHit traceScene(Ray ray, float tMax, sampler2D atlas, float lod,
                  bool anyHit, bool allInvertible) {
    RayHit hit=emptyHit(tMax);
    if(tMax<=ray.tMin) return hit;
    rayQueryEXT query;
    rayQueryInitializeEXT(query,uScene,0u,255u,ray.origin,ray.tMin,ray.direction,tMax);
    while(rayQueryProceedEXT(query)) {
        int index=rayQueryGetIntersectionInstanceIdEXT(query,false);
        WorldBox box=worldBoxes[index];
        float previous=hit.t;
        if(!intersectLeaf(ray,ivec2(box.box,box.actor),atlas,lod,allInvertible,hit)) continue;
        if(anyHit) { rayQueryTerminateEXT(query); break; }
        // 命中信息由解析求交器保留，硬件只负责收紧遍历上限，给同距候选留出一个 ULP
        if(hit.t<previous) rayQueryGenerateIntersectionEXT(query,min(tMax,uintBitsToFloat(floatBitsToUint(hit.t)+1u)));
    }
    return hit;
}
