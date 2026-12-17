vec3 toneMap(vec3 color, float exposure) {
    color = max(color, vec3(0.0)) * exposure;

    return clamp(
        (color * (2.51 * color + 0.03)) /
        (color * (2.43 * color + 0.59) + 0.14),
        0.0, 1.0
    );
}

vec3 encodeSRGB(vec3 color) {
    vec3 low = 12.92 * color;

    vec3 high = 1.055 *
    pow(color, vec3(1.0 / 2.4)) - 0.055;

    return mix(
        low, high,
        greaterThan(color, vec3(0.0031308))
    );
}

float noise(vec2 p) {
    return fract(
        // 固定与基线相同的点积舍入顺序，避免微小误差被 fract 放大
        sin(fma(p.y, 78.233, p.x * 12.9898))
        * 43758.5453
    );
}


vec4 displayOutput(vec4 linear, vec2 pixel) {
    float dither = (noise(pixel) - 0.5) / 255.0;
    return vec4(clamp(encodeSRGB(linear.rgb) + dither, 0.0, 1.0), linear.a);
}
