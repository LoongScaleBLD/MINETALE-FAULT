/* SPDX-FileCopyrightText: 2011-2022 Blender Foundation
 * SPDX-FileCopyrightText: 2013 Inigo Quilez
 * SPDX-License-Identifier: Apache-2.0 AND MIT
 */
package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.noise;

/** 欧氏细胞距离核，以 PCG 随机特征点计算平滑最近点距离或最近分界面距离。 */
final class NativeVoronoiKernel {
    private NativeVoronoiKernel() {}

    private static float random(int dim, int x, int y, int z, int axis) {
        return dim == 2 ? NativeHash.pcg(x, y, axis) : NativeHash.pcg(x, y, z, axis);
    }

    static float smooth(int dim, float x, float y, float z, float randomness, float smoothness) {
        randomness = Math.max(0, Math.min(1, randomness));
        smoothness = Math.max(0, Math.min(0.5f, smoothness / 2));
        int ix = (int) Math.floor(x), iy = (int) Math.floor(y), iz = (int) Math.floor(z);
        float fx = x - ix, fy = y - iy, fz = z - iz, distance = 0;
        boolean first = true;
        int radius = smoothness == 0 ? 1 : 2;
        for (int k = dim == 2 ? 0 : -radius; k <= (dim == 2 ? 0 : radius); k++)
            for (int j = -radius; j <= radius; j++)
                for (int i = -radius; i <= radius; i++) {
                    float dx = i + random(dim, ix + i, iy + j, iz + k, 0) * randomness - fx;
                    float dy = j + random(dim, ix + i, iy + j, iz + k, 1) * randomness - fy;
                    float dz =
                            dim == 2
                                    ? 0
                                    : k + random(dim, ix + i, iy + j, iz + k, 2) * randomness - fz;
                    float d = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
                    float h =
                            first
                                    ? 1
                                    : smoothness == 0
                                            ? (d < distance ? 1 : 0)
                                            : Math.max(
                                                    0,
                                                    Math.min(
                                                            1,
                                                            0.5f
                                                                    + 0.5f
                                                                            * (distance - d)
                                                                            / smoothness));
                    first = false;
                    h = h * h * (3 - 2 * h);
                    distance = (1 - h) * distance + h * d - smoothness * h * (1 - h);
                }
        return distance;
    }

    static float edge(int dim, float x, float y, float z, float randomness) {
        randomness = Math.max(0, Math.min(1, randomness));
        int ix = (int) Math.floor(x), iy = (int) Math.floor(y), iz = (int) Math.floor(z);
        float fx = x - ix, fy = y - iy, fz = z - iz, closestX = 0, closestY = 0, closestZ = 0;
        float minimum = Float.MAX_VALUE;
        for (int pass = 0; pass < 2; pass++) {
            minimum = Float.MAX_VALUE;
            for (int k = dim == 2 ? 0 : -1; k <= (dim == 2 ? 0 : 1); k++)
                for (int j = -1; j <= 1; j++)
                    for (int i = -1; i <= 1; i++) {
                        float dx = i + random(dim, ix + i, iy + j, iz + k, 0) * randomness - fx;
                        float dy = j + random(dim, ix + i, iy + j, iz + k, 1) * randomness - fy;
                        float dz =
                                dim == 2
                                        ? 0
                                        : k
                                                + random(dim, ix + i, iy + j, iz + k, 2)
                                                        * randomness
                                                - fz;
                        if (pass == 0) {
                            float d = dx * dx + dy * dy + dz * dz;
                            if (d < minimum) {
                                minimum = d;
                                closestX = dx;
                                closestY = dy;
                                closestZ = dz;
                            }
                        } else {
                            float px = dx - closestX, py = dy - closestY, pz = dz - closestZ;
                            float squared = px * px + py * py + pz * pz;
                            if (squared > 0.0001f) {
                                float d =
                                        ((closestX + dx) * px
                                                        + (closestY + dy) * py
                                                        + (closestZ + dz) * pz)
                                                * 0.5f
                                                / (float) Math.sqrt(squared);
                                minimum = Math.min(minimum, d);
                            }
                        }
                    }
        }
        return minimum;
    }
}
