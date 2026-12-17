/* SPDX-FileCopyrightText: 2011-2022 Blender Foundation
 * SPDX-License-Identifier: Apache-2.0
 */
package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.noise;

/** 多重分形累积核，实现乘法、异质地形与混合加权递推，并插值小数层数。 */
final class NativeFractalKernel {
    private NativeFractalKernel() {}

    static float sample(
            int kind,
            int dimension,
            float x,
            float y,
            float z,
            float detail,
            float roughness,
            float lacunarity,
            float offset,
            float gain) {
        detail = Math.max(0, Math.min(15, detail));
        roughness = Math.max(0, roughness);
        float remainder = detail - (float) Math.floor(detail);
        if (kind == 0) return NativePerlinKernel.sample(dimension, x, y, z);
        float power = 1, value = kind == 1 ? 1 : 0, weight = 1;
        int start = 0;
        if (kind == 2) {
            value = offset + NativePerlinKernel.sample(dimension, x, y, z);
            power = roughness;
            x *= lacunarity;
            y *= lacunarity;
            z *= lacunarity;
            start = 1;
        }
        for (int i = start; i <= (int) detail && (kind != 3 || weight > 0.001f); i++) {
            float n = NativePerlinKernel.sample(dimension, x, y, z);
            if (kind == 1) value *= power * n + 1;
            else if (kind == 2) value += (n + offset) * power * value;
            else {
                weight = Math.min(weight, 1);
                float signal = (n + offset) * power;
                value += weight * signal;
                weight *= gain * signal;
            }
            power *= roughness;
            x *= lacunarity;
            y *= lacunarity;
            z *= lacunarity;
        }
        if (remainder != 0 && (kind != 3 || weight > 0.001f)) {
            float n = NativePerlinKernel.sample(dimension, x, y, z);
            if (kind == 1) value *= remainder * power * n + 1;
            else if (kind == 2) value += remainder * (n + offset) * power * value;
            else value += remainder * Math.min(weight, 1) * (n + offset) * power;
        }
        return value;
    }
}
