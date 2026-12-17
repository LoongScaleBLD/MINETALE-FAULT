/* SPDX-FileCopyrightText: 2024 Blender Foundation
 * SPDX-License-Identifier: Apache-2.0
 */
package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.noise;

import org.joml.Vector3f;

/** 每格八个带符号脉冲的 Gabor 卷积核，使用 Hann 窗高斯包络累积复数相量。 */
final class NativeGaborKernel {
    private NativeGaborKernel() {}

    private static final float PI = (float) Math.PI;

    /** output 为 0、1、2 时分别返回数值、相位、强度；dest 非空时同时写入这三个量。 */
    static float sample(
            int dim,
            float x,
            float y,
            float z,
            float frequency,
            float anisotropy,
            float ox,
            float oy,
            float oz,
            int output,
            Vector3f dest) {
        frequency = Math.max(0.001f, frequency);
        float isotropy = 1 - Math.max(0, Math.min(1, anisotropy));
        float inclination = 0, azimuth = 0;
        if (dim == 3) {
            float length = (float) Math.sqrt(ox * ox + oy * oy + oz * oz);
            if (length == 0 || !Float.isFinite(length)) {
                ox = 1;
                oy = 0;
                oz = 0;
            } else {
                ox /= length;
                oy /= length;
                oz /= length;
            }
            if (isotropy != 0) {
                inclination = (float) Math.acos(Math.max(-1, Math.min(1, oz)));
                azimuth = (float) Math.atan2(oy, ox);
            }
        }
        float cx = (float) Math.floor(x), cy = (float) Math.floor(y), cz = (float) Math.floor(z);
        float lx = x - cx, ly = y - cy, lz = z - cz, real = 0, imaginary = 0;
        for (int k = dim == 2 ? 0 : -1; k <= (dim == 2 ? 0 : 1); k++)
            for (int j = -1; j <= 1; j++)
                for (int i = -1; i <= 1; i++) {
                    float cellX = cx + i,
                            cellY = cy + j,
                            cellZ = cz + k,
                            cellReal = 0,
                            cellImaginary = 0;
                    for (int impulse = 0; impulse < 8; impulse++) {
                        float seed = impulse * 3, centerSeed = seed + 1, weightSeed = seed + 2;
                        float dx, dy, dz, weight, vx, vy, vz;
                        if (dim == 2) {
                            float angle =
                                    ox
                                            + (NativeHash.hash(cellX, cellY, seed) - 0.5f)
                                                    * PI
                                                    * isotropy;
                            vx = frequency * (float) Math.cos(angle);
                            vy = frequency * (float) Math.sin(angle);
                            vz = 0;
                            dx = lx - i - NativeHash.hash(cellX, cellY, centerSeed);
                            dy = ly - j - NativeHash.hash(centerSeed, cellX, cellY);
                            dz = 0;
                            weight = NativeHash.hash(cellX, cellY, weightSeed) < 0.5f ? -1 : 1;
                        } else {
                            vx = ox;
                            vy = oy;
                            vz = oz;
                            if (isotropy != 0) {
                                float inc =
                                        inclination
                                                + NativeHash.hash(cellX, cellY, cellZ, seed)
                                                        * PI
                                                        * isotropy;
                                float azi =
                                        azimuth
                                                + NativeHash.hash(cellZ, cellX, seed, cellY)
                                                        * PI
                                                        * isotropy;
                                vx = (float) Math.sin(inc) * (float) Math.cos(azi);
                                vy = (float) Math.sin(inc) * (float) Math.sin(azi);
                                vz = (float) Math.cos(inc);
                            }
                            vx *= frequency;
                            vy *= frequency;
                            vz *= frequency;
                            dx = lx - i - NativeHash.hash(cellX, cellY, cellZ, centerSeed);
                            dy = ly - j - NativeHash.hash(cellZ, cellX, centerSeed, cellY);
                            dz = lz - k - NativeHash.hash(centerSeed, cellZ, cellY, cellX);
                            weight =
                                    NativeHash.hash(cellX, cellY, cellZ, weightSeed) < 0.5f
                                            ? -1
                                            : 1;
                        }
                        float squared = dx * dx + dy * dy + dz * dz;
                        if (squared >= 1) continue;
                        float envelope =
                                (float) Math.exp(-PI * squared)
                                        * (0.5f + 0.5f * (float) Math.cos(PI * squared));
                        float angle = 2 * PI * (dx * vx + dy * vy + dz * vz);
                        cellReal += weight * envelope * (float) Math.cos(angle);
                        cellImaginary += weight * envelope * (float) Math.sin(angle);
                    }
                    real += cellReal;
                    imaginary += cellImaginary;
                }
        float normalization = 6 * (dim == 2 ? 1 : (float) Math.sqrt(1 / (float) Math.sqrt(2)));
        float value = imaginary / normalization * 0.5f + 0.5f;
        if (dest == null && output == 0) return value;
        float phase = ((float) Math.atan2(imaginary, real) + PI) / (2 * PI);
        float intensity = (float) Math.sqrt(real * real + imaginary * imaginary) / normalization;
        if (dest != null) dest.set(value, phase, intensity);
        return output == 0 ? value : output == 1 ? phase : intensity;
    }
}
