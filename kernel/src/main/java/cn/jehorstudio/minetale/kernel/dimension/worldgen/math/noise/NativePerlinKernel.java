/* SPDX-FileCopyrightText: 2009-2010 Sony Pictures Imageworks Inc., et al. All Rights Reserved.
 * SPDX-FileCopyrightText: 2011-2022 Blender Foundation
 * SPDX-License-Identifier: BSD-3-Clause
 */
package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.noise;

/** 二阶、三阶格点梯度插值核，包含五次平滑曲线、坐标周期折返和有符号幅度缩放。 */
final class NativePerlinKernel {
    private NativePerlinKernel() {}

    private static float fade(float t) {
        return t * t * t * (t * (t * 6 - 15) + 10);
    }

    private static float wrap(float x) {
        return x % 100000.0f + (Math.abs(x) >= 1000000.0f ? 0.5f : 0);
    }

    private static float grad(int hash, float x, float y) {
        int h = hash & 7;
        float u = h < 4 ? x : y, v = 2 * (h < 4 ? y : x);
        return ((h & 1) != 0 ? -u : u) + ((h & 2) != 0 ? -v : v);
    }

    private static float grad(int hash, float x, float y, float z) {
        int h = hash & 15;
        float u = h < 8 ? x : y, v = h < 4 ? y : (h == 12 || h == 14 ? x : z);
        return ((h & 1) != 0 ? -u : u) + ((h & 2) != 0 ? -v : v);
    }

    static float sample(int dimension, float x, float y, float z) {
        x = wrap(x);
        y = wrap(y);
        z = wrap(z);
        int ix = (int) Math.floor(x), iy = (int) Math.floor(y), iz = (int) Math.floor(z);
        float fx = x - ix, fy = y - iy, fz = z - iz;
        float u = fade(fx), v = fade(fy), w = fade(fz), sum = 0;
        for (int k = 0; k < (dimension == 2 ? 1 : 2); k++) {
            float row0 =
                    (1 - u)
                                    * (dimension == 2
                                            ? grad(NativeHash.hash(ix, iy), fx, fy)
                                            : grad(NativeHash.hash(ix, iy, iz + k), fx, fy, fz - k))
                            + u
                                    * (dimension == 2
                                            ? grad(NativeHash.hash(ix + 1, iy), fx - 1, fy)
                                            : grad(
                                                    NativeHash.hash(ix + 1, iy, iz + k),
                                                    fx - 1,
                                                    fy,
                                                    fz - k));
            float row1 =
                    (1 - u)
                                    * (dimension == 2
                                            ? grad(NativeHash.hash(ix, iy + 1), fx, fy - 1)
                                            : grad(
                                                    NativeHash.hash(ix, iy + 1, iz + k),
                                                    fx,
                                                    fy - 1,
                                                    fz - k))
                            + u
                                    * (dimension == 2
                                            ? grad(NativeHash.hash(ix + 1, iy + 1), fx - 1, fy - 1)
                                            : grad(
                                                    NativeHash.hash(ix + 1, iy + 1, iz + k),
                                                    fx - 1,
                                                    fy - 1,
                                                    fz - k));
            sum += ((1 - v) * row0 + v * row1) * (dimension == 2 ? 1 : k == 0 ? 1 - w : w);
        }
        return sum * (dimension == 2 ? 0.6616f : 0.9820f);
    }
}
