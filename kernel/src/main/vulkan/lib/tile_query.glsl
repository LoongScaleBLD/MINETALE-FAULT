#ifdef DT_RAY_QUERY
RayHit traceTile(Ray ray,int face,int size) {
    return traceClosest(ray,AABB_INF,uAtlas,0.0);
}
#else
const uint MAX_TILE_LEAVES = 96u;
shared uint leafCount;
shared int tileLeaves[MAX_TILE_LEAVES];

// 一个 8×8 方向块的射线共用光源。用四个侧平面保守筛选整束可能命中的叶子
RayHit traceTile(Ray ray,int face,int size) {
    if (degenerate != 0u) return traceClosest(ray,AABB_INF,uAtlas,0.0);
    if (gl_LocalInvocationIndex == 0u) leafCount = 0u;
    barrier();
    vec2 lo = vec2(gl_WorkGroupID.xy)*(16.0/size)-1.0;
    vec2 hi = lo+16.0/size;
    vec3 forward = fogCubeRay(face,vec2(0));
    vec3 right = fogCubeRay(face,vec2(1,0))-forward;
    vec3 up = fogCubeRay(face,vec2(0,1))-forward;
    mat4x3 sides = mat4x3(right-lo.x*forward,hi.x*forward-right,up-lo.y*forward,hi.y*forward-up);
    mat4x3 radii = mat4x3(abs(sides[0]),abs(sides[1]),abs(sides[2]),abs(sides[3]));

    // 把 世界树 的前六层分给 64 个线程。提早遇到叶子时只让一个线程接手
    int lane = int(gl_LocalInvocationIndex);
    int index = getBVHRoot();
    int depth = 0;
    while (depth < 6 && index >= 0 && !isLeaf(bvhNodes[index])) {
        index = bvhNodes[index].links[(lane >> depth)&1];
        ++depth;
    }
    if (index >= 0 && (lane >> depth) == 0) {
        int stop = bvhNodes[index].escape;
        while (index != stop) {
            int leaf = index;
            BVHNode node = bvhNodes[index];
            index = node.escape;
            vec3 center = node.upper.xyz*0.5+node.lower*0.5-ray.origin;
            vec3 extent = node.upper.xyz*0.5-node.lower*0.5;
            extent += 1e-5*(abs(center)+abs(ray.origin)+1.0);
            if (any(lessThan(center*sides+extent*radii,vec4(0)))) continue;
            if (isLeaf(node)) {
                uint slot = atomicAdd(leafCount,1u);
                if (slot >= MAX_TILE_LEAVES) break;
                tileLeaves[slot] = leaf;
            } else {
                index = node.links.x;
            }
        }
    }
    barrier();
    // 过密方向块沿完整层次逐射线求交
    if (leafCount > MAX_TILE_LEAVES) return traceScene(ray,AABB_INF,uAtlas,0.0,false,true);
    RayHit hit = emptyHit(AABB_INF);
    for (uint i=0u;i<leafCount;++i) {
        BVHNode node = bvhNodes[tileLeaves[i]];
        float lo, hi;
        if (intersectAABB(ray,node.lower,node.upper.xyz,hit.t,lo,hi))
            intersectLeaf(ray,node.links.zw,uAtlas,0.0,true,hit);
    }
    return hit;
}

#endif
