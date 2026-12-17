#ifndef DT_QUERY_GLSL
#define DT_QUERY_GLSL

#include "../render/data/world.glsl"
#include "../render/data/actor.glsl"
#include "../render/data/model.glsl"

#include "aabb.glsl"
#include "intersection.glsl"

bool intersectLeaf(Ray ray, ivec2 owner, sampler2D atlas, float lod,
                   bool allInvertible, inout RayHit hit) {
    int boxIndex = owner.x;
    int actorIndex = owner.y;
    Actor actor = actors[actorIndex];
    Model model = models[actor.model.x];
    mat4 invActor = inverses[actorIndex];
    mat4 invBox = inverses[getActorCount()+boxIndex];
    if (allInvertible || (validInverse(invActor) && validInverse(invBox))) {
        return intersectBox(transformRay(ray, invActor), invBox, actor.transform,
                            boxes[boxIndex], actorIndex, boxIndex, atlas, model.atlas, lod, hit);
    }
    return intersectCollapsedBox(ray, actor.transform, boxes[boxIndex],
                                 actorIndex, boxIndex, atlas, model.atlas, lod, hit);
}

#ifdef DT_RAY_QUERY
#include "ray_query.glsl"
#else
#include "bvh.glsl"
#endif

// 在遍历外选择常量参数，让常规内核省去世界空间退化面求交
RayHit traceClosest(Ray ray, float tMax, sampler2D atlas, float lod) {
#ifdef DT_VOLUMES_ONLY
    // 调度器已确认常规变体的全部逆矩阵有效
    return traceScene(ray, tMax, atlas, lod, false, true);
#else
    if (degenerate == 0) {
        return traceScene(ray, tMax, atlas, lod, false, true);
    }
    return traceScene(ray, tMax, atlas, lod, false, false);
#endif
}

bool traceAny(Ray ray, float tMax, sampler2D atlas, float lod) {
    if (degenerate == 0) {
        return hasHit(traceScene(ray, tMax, atlas, lod, true, true));
    }
    return hasHit(traceScene(ray, tMax, atlas, lod, true, false));
}

#endif
