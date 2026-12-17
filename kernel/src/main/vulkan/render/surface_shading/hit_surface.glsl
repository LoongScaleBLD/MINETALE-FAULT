Surface hitSurface(RayHit hit,Actor actor,ivec4 region,out vec3 normal) {
    vec3 tex=sampleAtlas(uNormalAtlas,region,hit.uv,0.0).rgb;
    normal=hit.normal;
    if(any(notEqual(tex.rg,vec2(128.0/255.0)))) {
        Box box=boxes[hit.boxIndex];
        mat3 tbn=boxFaceTBN(box,hit.faceIndex,mat3(actor.transform*box.transform),hit.normal);
        normal=resolveNormal(tex,tbn);
    }
    return resolveSurface(hit.texel,actor.basecolor,actor.material,uPBRAtlas,region,hit.uv,0.0);
}
