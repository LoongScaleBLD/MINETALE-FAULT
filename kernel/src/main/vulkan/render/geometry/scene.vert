#version 450
layout(push_constant) uniform Parameters { int uFirstActor; float uFar; };

#include "../data/camera.glsl"
#include "../data/actor.glsl"
#include "../data/model.glsl"
#include "../../lib/box_geometry.glsl"


layout(location = 0) out vec2 vUV;

layout(location = 1) flat out vec3 vNormal;
layout(location = 2) flat out vec4 vBasecolor;
layout(location = 3) flat out vec4 vProperties;
layout(location = 4) flat out ivec4 vAtlasRegion;
layout(location = 5) flat out vec3 vTangent;
layout(location = 6) flat out vec3 vBitangent;

layout(location = 7) out float vViewDepth;

#ifdef DT_DTAA
layout(location = 8) flat out uint vFaceId;
layout(location = 9) out vec2 vCoord;
layout(location = 10) flat out vec4 vBounds;
#endif
invariant gl_Position;
void main() {

    int faceIndex = gl_InstanceIndex % 6;

    int localBox = gl_InstanceIndex / 6;

    int modelIndex =
    actors[uFirstActor].model.x;

    Model model = models[modelIndex];

    int firstBox = model.geometry.x;
    int boxCount = model.geometry.y;

    int actorIndex =
    uFirstActor + localBox / boxCount;

    int boxIndex =
    firstBox + localBox % boxCount;

    Actor actor = actors[actorIndex];
    Box box = boxes[boxIndex];
#ifdef DT_DTAA
    // 世界实例索引已区分共享模型的不同 Actor，零留给背景
    vFaceId = uint(actor.model.y + boxIndex - firstBox) * 6u + uint(faceIndex) + 1u;
#endif

    if (!faceVisible(box, faceIndex)) {

        gl_Position = vec4(2.0, 2.0, 2.0, 1.0);
        return;
    }

    mat4 transform =
    actor.transform * box.transform;

    mat3 linear = mat3(transform);

    int corner = gl_VertexIndex;

    if (boxFaceReversed(box, linear)) {
        corner ^= 1;
    }

    vec2 coord = vec2(
    float(corner >> 1),
    float(corner & 1)
    );

#ifdef DT_DTAA
    vCoord = coord;
    vBounds = box.uv[faceIndex];
#endif
    vec3 position=boxFacePosition(box,faceIndex,coord);

    vec3 normal = boxFaceNormal(
        box, faceIndex, linear
    );

    if (!(dot(normal, normal) > 0.0)) {

        gl_Position = vec4(2.0, 2.0, 2.0, 1.0);
        return;
    }

    vNormal = normalize(normal);

    mat3 TBN = boxFaceTBN(
        box,
        faceIndex,
        linear,
        vNormal
    );

    vTangent = TBN[0];
    vBitangent = TBN[1];

    vUV = boxFaceUV(
        box.uv[faceIndex], coord
    );

    vBasecolor = actor.basecolor;
    vProperties = actor.material;
    vAtlasRegion = model.atlas;

    vec4 worldPosition =
    transform * vec4(position, 1.0);

    vec4 viewPosition =
    uView * worldPosition;

    vViewDepth = -viewPosition.z;

    gl_Position =
    uProjection * viewPosition;
    float scale = uCameraForwardAndMode.w == 1.0 ? uProjection[3][2] / uFar : uProjection[2][2];
    gl_Position.z = (vViewDepth - uFar) * (0.5 * scale);
}