#ifndef DT_INTERSECTION_GLSL
#define DT_INTERSECTION_GLSL

#include "box_geometry.glsl"
#include "surface.glsl"

struct Ray {

    vec3 origin;
    vec3 direction;

    float tMin;
};

struct RayHit {

    float t;

    int actorIndex;
    int boxIndex;
    int faceIndex;

    vec3 normal;
    vec2 uv;

    vec4 texel;
};

RayHit emptyHit(float tMax) {

    return RayHit(
    tMax,
    -1, -1, -1,
    vec3(0.0),
    vec2(0.0),
    vec4(0.0)
    );
}

bool hasHit(RayHit hit) {

    return hit.actorIndex >= 0;
}

// 同距时按 Actor、模型内 Box、面号升序。相同 Actor 的 Box 共享模型起始偏移
bool precedesSurface(int actor, int boxFace, int otherActor, int otherBoxFace) {
    return actor < otherActor || (actor == otherActor && boxFace < otherBoxFace);
}

bool winsHit(float t, int actor, int box, int face, RayHit hit) {
    // 空命中的 t 是开区间上限，只有真实命中才参与同距竞争
    return t < hit.t || (t == hit.t && hasHit(hit)
        && precedesSurface(actor, box * 6 + face, hit.actorIndex, hit.boxIndex * 6 + hit.faceIndex));
}

vec3 rayPosition(Ray ray, float t) {

    return ray.origin + ray.direction * t;
}

Ray transformRay(Ray ray, mat4 transform) {

    return Ray(
    (transform * vec4(ray.origin, 1.0)).xyz,
    (transform * vec4(ray.direction, 0.0)).xyz,
    ray.tMin
    );
}

bool intersectAABB(
    Ray ray,
    vec3 lower,
    vec3 upper,
    float tMax,
out float tEnter,
out float tExit
) {

    bvec3 parallel = equal(ray.direction, vec3(0.0));
    // 一般射线直接求三个轴的区间，平行轴单独处理
    if (!any(parallel)) {
        vec3 a = (lower - ray.origin) / ray.direction;
        vec3 b = (upper - ray.origin) / ray.direction;
        vec3 n = min(a, b), f = max(a, b);
        tEnter = max(ray.tMin, max(n.x, max(n.y, n.z)));
        tExit = min(tMax, min(f.x, min(f.y, f.z)));
        return tEnter <= tExit;
    }
    vec3 divisor = mix(ray.direction, vec3(1.0), parallel);
    vec3 a = (lower - ray.origin) / divisor;
    vec3 b = (upper - ray.origin) / divisor;

    // 与平板平行且位于板内时，该轴保留整段射线区间
    vec3 nearT = mix(min(a, b), vec3(ray.tMin), parallel);
    vec3 farT = mix(max(a, b), vec3(tMax), parallel);
    tEnter = max(ray.tMin, max(nearT.x, max(nearT.y, nearT.z)));
    tExit = min(tMax, min(farT.x, min(farT.y, farT.z)));
    bvec3 outside = notEqual(ray.origin, clamp(ray.origin, lower, upper));
    return tEnter <= tExit && !(parallel.x && outside.x
                             || parallel.y && outside.y
                             || parallel.z && outside.z);
}

bool acceptBoxHit(
    int face,
    int actorIndex,
    int boxIndex,
    float t,
    vec2 coord,
    vec3 normal,
    sampler2D atlas,
    ivec4 atlasRegion,
    float lod,
inout RayHit hit
) {

    if (!(dot(normal, normal) > 0.0)) {
        return false;
    }

    vec2 uv = boxFaceUV(boxes[boxIndex].uv[face], clamp(coord, 0.0, 1.0));

#ifdef DT_OPAQUE_REFLECTION
    // 此变体的图集已通过全层不透明检查，遍历结束后由 shade.comp 读取最近面的颜色
    vec4 texel = vec4(0.0);
#else
    vec4 texel = sampleAtlas(
        atlas,
        atlasRegion,
        uv,
        lod
    );

    // 透明区域不阻挡射线
    if (!surfaceVisible(texel)) {
        return false;
    }
#endif

    hit.t = t;

    hit.actorIndex = actorIndex;
    hit.boxIndex = boxIndex;
    hit.faceIndex = face;

    hit.normal = normalize(normal);
    hit.uv = uv;
    hit.texel = texel;

    return true;
}

bool intersectBox(
    Ray modelRay,
    mat4 modelToBox,
    mat4 actorToWorld,
    Box box,
    int actorIndex,
    int boxIndex,
    sampler2D atlas,
    ivec4 atlasRegion,
    float lod,
inout RayHit hit
) {

    // 将模型空间射线转换至Box局部空间
    Ray ray = transformRay(
        modelRay, modelToBox
    );

    vec3 h = box.halfSize.xyz;

    bool reverse = inverted(box);
#ifdef DT_SHADOW_FROM_LIGHT
    // 从灯面向外追踪时，选取接收点向灯看见的那一侧
    reverse = !reverse;
#endif

    bool found = false;

    for (int axis = 0; axis < 3; axis++) {

        float D = ray.direction[axis];

        if (D == 0.0) continue;

        // 根据射线方向和Box是否反转，
        // 选择可能命中的正面
        bool negative = (D > 0.0) != reverse;

        int face = axis * 2
        + (negative ? 1 : 0);

        if (!faceVisible(box, face)) {
            continue;
        }

        // 当前面的另外两个轴
        int u = (axis + 1) % 3;
        int v = (axis + 2) % 3;

        // 排除面积为零的面，但允许Box厚度为零
        if (h[u] <= 0.0 || h[v] <= 0.0) {
            continue;
        }

        float plane =
        negative ? -h[axis] : h[axis];

        float t =
        (plane - ray.origin[axis]) / D;

        if (!(t >= ray.tMin && winsHit(t, actorIndex, boxIndex, face, hit))) {
            continue;
        }

        vec3 P = rayPosition(ray, t);

        // 判断交点是否位于矩形面范围内
        if (abs(P[u]) > h[u]
        || abs(P[v]) > h[v]) {

            continue;
        }

        vec2 coord = boxFaceCoord(
            box, face, P
        );

        mat3 linear = mat3(
        actorToWorld * box.transform
        );

        vec3 normal = boxFaceNormal(
            box, face, linear
        );

        if (acceptBoxHit(
            face,
            actorIndex,
            boxIndex,
            t,
            coord,
            normal,
            atlas,
            atlasRegion,
            lod,
            hit
        )) {

            found = true;
        }
    }

    return found;
}

bool intersectCollapsedBox(
    Ray ray,
    mat4 actorToWorld,
    Box box,
    int actorIndex,
    int boxIndex,
    sampler2D atlas,
    ivec4 atlasRegion,
    float lod,
inout RayHit hit
) {

    mat4 transform =
    actorToWorld * box.transform;

    mat3 linear = mat3(transform);

    bool reverse = boxFaceReversed(
        box, linear
    );

    bool found = false;

    for (int face = 0; face < 6; face++) {

        if (!faceVisible(box, face)) {
            continue;
        }

        vec3 center = (
        transform * vec4(
        boxFaceCenter(box, face),
        1.0
        )
        ).xyz;

        vec3 U = linear * boxFaceU(box, face);
        vec3 V = linear * boxFaceV(box, face);

        vec3 rawNormal = cross(V, U);

        float area2 = dot(
            rawNormal, rawNormal
        );

        if (!(area2 > 0.0)) continue;

        vec3 normal = reverse
        ? -rawNormal : rawNormal;

        float denominator = dot(
            normal, ray.direction
        );

        // 背面剔除，同时排除平行射线
        #ifdef DT_SHADOW_FROM_LIGHT
        if (denominator <= 0.0) continue;
#else
        if (denominator >= 0.0) continue;
#endif

        float t = dot(
            center - ray.origin,
            normal
        ) / denominator;

        if (!(t >= ray.tMin && winsHit(t, actorIndex, boxIndex, face, hit))) {
            continue;
        }

        vec3 delta =
        (ray.origin - center)
        + ray.direction * t;

        // 还原平行四边形内的两个坐标
        float u = dot(
            cross(V, delta),
            rawNormal
        ) / area2;

        float v = dot(
            cross(delta, U),
            rawNormal
        ) / area2;

        if (abs(u) > 1.0
        || abs(v) > 1.0) {

            continue;
        }

        vec2 coord =
        vec2(u, v) * 0.5 + 0.5;

        if (acceptBoxHit(
            face,
            actorIndex,
            boxIndex,
            t,
            coord,
            normal,
            atlas,
            atlasRegion,
            lod,
            hit
        )) {

            found = true;
        }
    }

    return found;
}

#endif
