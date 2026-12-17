package cn.jehorstudio.minetale.kernel.engine.actor.collision;

final class CollisionMath {
    static final int WORLD_STRIDE = 20;

    private CollisionMath(){}

    static float[] world(CollisionBatch b) {
        float[] out = new float[
                Math.multiplyExact(b.boxCount(), WORLD_STRIDE)
                ];

        for (int i = 0; i < b.boxCount(); i++) {
            int ref = i * 4;

            transform(
                    b.local,
                    b.refs[ref + 1] * 16,
                    b.transforms,
                    b.refs[ref] * 12,
                    out,
                    i * WORLD_STRIDE
            );
        }

        return out;
    }

    static void transform(
            float[] local,
            int l,
            float[] t,
            int k,
            float[] out,
            int w
    ) {
        float sx = t[k + 8];
        float sy = t[k + 9];
        float sz = t[k + 10];

        float qx = t[k + 4];
        float qy = t[k + 5];
        float qz = t[k + 6];
        float qw = t[k + 7];

        for (int j = 0; j < 4; j++) {
            int a = l + j * 4;
            int d = w + j * 4;

            float x = local[a] * sx;
            float y = local[a + 1] * sy;
            float z = local[a + 2] * sz;

            // 使用单位四元数旋转向量
            float ux = 2 * (qy * z - qz * y);
            float uy = 2 * (qz * x - qx * z);
            float uz = 2 * (qx * y - qy * x);

            out[d] = x + qw * ux + (qy * uz - qz * uy);
            out[d + 1] = y + qw * uy + (qz * ux - qx * uz);
            out[d + 2] = z + qw * uz + (qx * uy - qy * ux);

            // 只有中心点需要应用位移
            if (j == 0) {
                out[d] += t[k];
                out[d + 1] += t[k + 1];
                out[d + 2] += t[k + 2];
            }
        }

        // 求世界空间 AABB 的三个半径
        for (int j = 0; j < 3; j++) {
            out[w + 16 + j] =
                    Math.abs(out[w + 4 + j])
                            + Math.abs(out[w + 8 + j])
                            + Math.abs(out[w + 12 + j]);
        }

        // 排除零体积以及非有限数值
        boolean valid = sx != 0 && sy != 0 && sz != 0
                && maxAbs(out, w + 4) > 0
                && maxAbs(out, w + 8) > 0
                && maxAbs(out, w + 12) > 0;

        for (int j = 0; j < 20; j++) {
            valid &= Float.isFinite(out[w + j]);
        }

        out[w + 3] = valid ? 1 : 0;
    }

    static boolean cpu(CollisionBatch b) {
        if (b.pairs() == 0) return false;

        float[] w = world(b);

        for (int i = 0; i < b.left; i++) {
            for (int j = b.sameGroup ? i + 1 : 0;
                 j < b.right;
                 j++) {

                int r = b.rightOffset + j;

                // 不检测同一个 Actor 的碰撞盒
                if (b.refs[i * 4 + 2] != b.refs[r * 4 + 2]
                        && intersects(
                        w,
                        i * WORLD_STRIDE,
                        r * WORLD_STRIDE
                )) {
                    return true;
                }
            }
        }

        return false;
    }

    static boolean intersects(float[] w, int a, int b) {

        if (w[a + 3] == 0 || w[b + 3] == 0) {
            return false;
        }

        float dx = w[b] - w[a];
        float dy = w[b + 1] - w[a + 1];
        float dz = w[b + 2] - w[a + 2];

        if (!Float.isFinite(dx)
                || !Float.isFinite(dy)
                || !Float.isFinite(dz)) {
            return false;
        }

        // AABB 粗检测：边界接触不算碰撞
        if (Math.abs(dx) >= w[a + 16] + w[b + 16]
                || Math.abs(dy) >= w[a + 17] + w[b + 17]
                || Math.abs(dz) >= w[a + 18] + w[b + 18]) {
            return false;
        }

        // SAT：6 个边方向两两叉乘，共 15 个候选分离轴
        for (int i = 0; i < 6; i++) {
            int u = edge(a, b, i);

            for (int j = i + 1; j < 6; j++) {
                int v = edge(a, b, j);

                // 降低叉乘过程中上溢、下溢的可能
                float su = maxAbs(w, u);
                float sv = maxAbs(w, v);

                if (su == 0 || sv == 0) continue;

                float ux = w[u] / su;
                float uy = w[u + 1] / su;
                float uz = w[u + 2] / su;

                float vx = w[v] / sv;
                float vy = w[v + 1] / sv;
                float vz = w[v + 2] / sv;

                float nx = uy * vz - uz * vy;
                float ny = uz * vx - ux * vz;
                float nz = ux * vy - uy * vx;

                float m = Math.max(
                        Math.abs(nx),
                        Math.max(Math.abs(ny), Math.abs(nz))
                );

                // 平行边无法构造有效的分离轴
                if (m == 0) continue;

                nx /= m;
                ny /= m;
                nz /= m;

                float distance = Math.abs(
                        dx * nx + dy * ny + dz * nz
                );

                float reach =
                        projection(w, a, nx, ny, nz)
                                + projection(w, b, nx, ny, nz);

                // 严格重叠，同时排除 NaN
                if (!(distance < reach)) return false;
            }
        }

        return true;
    }

    private static int edge(int a, int b, int i) {
        return i < 3
                ? a + 4 + i * 4
                : b + 4 + (i - 3) * 4;
    }

    private static float maxAbs(float[] w, int p) {
        return Math.max(
                Math.abs(w[p]),
                Math.max(
                        Math.abs(w[p + 1]),
                        Math.abs(w[p + 2])
                )
        );
    }

    private static float projection(
            float[] w,
            int p,
            float x,
            float y,
            float z
    ) {
        return Math.abs(
                w[p + 4] * x
                        + w[p + 5] * y
                        + w[p + 6] * z
        )
                + Math.abs(
                w[p + 8] * x
                        + w[p + 9] * y
                        + w[p + 10] * z
        )
                + Math.abs(
                w[p + 12] * x
                        + w[p + 13] * y
                        + w[p + 14] * z
        );
    }
}
