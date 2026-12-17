// RGB 为沿视线积分的散射，A 为到当前表面的不透明度。每个输出像素独立合成。
layout(set = 1, binding = 14) uniform sampler2D uFog;

vec4 fogAtPixel(ivec2 pixel) {
    return texelFetch(uFog,pixel,0);
}
