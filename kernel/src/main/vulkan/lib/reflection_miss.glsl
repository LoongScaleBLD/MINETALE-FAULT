#ifdef DT_RAY_QUERY
bool reflectionMiss(Ray ray, ivec2 pixel) { return false; }
#else
bool reflectionMiss(Ray ray, ivec2 pixel) {
    ivec2 tile = pixel / REFLECTION_TILE;
    int base = reflectionIndex(tile, textureSize(uAlbedo, 0));
    vec2 last = readBound(base, REFLECTION_DIRECTION_Z_SPREAD);
    if (last.y <= 0.0) return false;
    vec2 position = readBound(base, REFLECTION_ORIGIN_Z_RADIUS);
    vec3 origin = vec3(readBound(base, REFLECTION_ORIGIN_XY), position.x);
    vec3 direction = vec3(readBound(base, REFLECTION_DIRECTION_XY), last.x);
    return all(lessThanEqual(abs(ray.origin - origin), vec3(position.y)))
        && all(lessThanEqual(abs(ray.direction - direction), vec3(last.y)));
}

#endif
