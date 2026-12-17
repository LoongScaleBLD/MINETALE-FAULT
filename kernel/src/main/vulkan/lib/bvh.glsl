#include "../render/data/bvh.glsl"
RayHit traceScene(Ray ray, float tMax, sampler2D atlas, float lod,
                  bool anyHit, bool allInvertible) {
    RayHit hit = emptyHit(tMax);
    if (tMax <= ray.tMin) return hit;

    int index = getBVHRoot();
    while (index >= 0) {
        BVHNode node = bvhNodes[index];
        index = node.escape;
        float nearT, farT;
        if (!intersectAABB(ray, node.lower, node.upper.xyz, hit.t, nearT, farT)) continue;
        if (!isLeaf(node)) {
            index = node.links.x;
        } else if (intersectLeaf(ray, node.links.zw, atlas, lod, allInvertible, hit) && anyHit) {
            break;
        }
    }
    return hit;
}
