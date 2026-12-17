// 以当前像素中心为原点，逆投影到面的两个局部坐标。第三行是公共齐次分母
struct Grid {
    vec3 u, v, w;
    vec2 origin, span;
    vec3 order;
};

Grid projectGrid(uint id, vec2 size, vec2 pixelCenter, mat4 viewMatrix) {
    WorldBox owner = worldBoxes[(id-1u)/6u];
    int face = int((id-1u)%6u);
    Actor actor = actors[owner.actor];
    // 单独索引 UV，避免在局部变量里生成六面的动态数组
    Box box;
    box.halfSize = boxes[owner.box].halfSize;
    box.transform = boxes[owner.box].transform;
    mat4 m = uProjection * (viewMatrix * (actor.transform * box.transform));
    vec3 c = (m*vec4(boxFaceCenter(box,face),1)).xyw;
    vec3 a = (m*vec4(boxFaceU(box,face),0)).xyw;
    vec3 b = (m*vec4(boxFaceV(box,face),0)).xyw;
    vec2 offset = size*0.5 - pixelCenter;
    c.xy = c.xy*(size*0.5) + c.z*offset;
    a.xy = a.xy*(size*0.5) + a.z*offset;
    b.xy = b.xy*(size*0.5) + b.z*offset;
    vec3 w = cross(a,b);
    float orientation = sign(dot(w,c));
    vec4 uv = boxes[owner.box].uv[face];
    vec2 extent = vec2(models[actor.model.x].atlas.zw);
    vec3 u = cross(b,c)*orientation, v = cross(c,a)*orientation;
    w *= orientation;
    // 透视的倒深度与正交的负深度都是屏幕线性函数，值较大者胜出
    vec3 order = w;
    if (uCameraForwardAndMode.w != 1.0) {
        mat4 view = viewMatrix * (actor.transform * box.transform);
        order = w*(view*vec4(boxFaceCenter(box,face),1)).z
              + u*(view*vec4(boxFaceU(box,face),0)).z
              + v*(view*vec4(boxFaceV(box,face),0)).z;
    }
    return Grid(u,v,w,uv.xy*extent,(uv.zw-uv.xy)*extent,order/max(dot(w,c),1e-25));
}

uint coverageMask(Grid g) {
    // 接近射线间距的小面容易随采样位置进出视野；只需要平滑轮廓覆盖，保留原深度平面与实际发射点
    float rate = max(abs(g.u.x)+abs(g.u.y),abs(g.v.x)+abs(g.v.y))/max(abs(g.w.z),1e-16);
    float aperture = 1.0+0.3*smoothstep(0.1,0.8,rate);
    g.u.xy *= aperture;
    g.v.xy *= aperture;
    g.w.xy *= aperture;
    uint mask = 65535u;
    for (int k=0; k<4; ++k) {
        vec3 axis = k<2 ? g.u : g.v;
        vec3 line = (k&1)==0 ? g.w+axis : g.w-axis;
        float width = 0.5*(abs(line.x)+abs(line.y));
        if (line.z >= width) continue;
        if (line.z <= -width) return 0u;
        mask &= halfMask(line);
    }
    return mask;
}

// 距中心最近的纹素分界
// 正侧的纹素序号等于边界序号，负侧比它小一。
vec3 texelLine(vec3 axis, vec3 w, float origin, float span, out uint odd) {
    vec3 scaled = 0.5*span*axis+(origin+0.5*span)*w;
    float edge = round(scaled.z/w.z);
    odd = uint(int(edge)) & 1u;
    return scaled-edge*w;
}
