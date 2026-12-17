#ifndef DT_COVERAGE_GLSL
#define DT_COVERAGE_GLSL

// 直线 ax + by + c = 0 正半平面在单位像素内的精确面积，原点为像素中心
float halfArea(vec3 line) {
    vec2 g = abs(line.xy);
    float hi = max(g.x,g.y), lo = min(g.x,g.y);
    float t = max(0.5*(hi + lo) - abs(line.z), 0.0);
    float small = (t - 0.5*min(t,lo)) * min(t/max(lo,1e-20),1.0) / max(hi,1e-20);
    return line.z >= 0.0 ? 1.0-small : small;
}

// 多条边相交时在同一像素内保留空间关系
uint halfMask(vec3 line) {
    vec4 y = vec4(-0.375,-0.125,0.125,0.375);
    // x 负向时先颠倒行序，合并后只需一次位反转
    vec4 t = line.z + y*(line.x < 0.0 ? -line.y : line.y);
    uvec4 columns = uvec4(clamp(ceil(1.5-4.0*t/max(abs(line.x),1e-20)),0.0,4.0));
    const uvec4 rows = uvec4(0xf,0xf0,0xf00,0xf000);
    uvec4 bits = (rows<<columns) & rows;
    uint mask = bits.x | bits.y | bits.z | bits.w;
    return line.x < 0.0 ? bitfieldReverse(mask)>>16 : mask;
}

#endif
