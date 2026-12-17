package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.noise;

import org.joml.Vector3d;

/** 三次值插值、单元距离和 OpenSimplex2S 的分段计算；通过小型辅助方法复用格点与角点运算。 */
final class NoiseOtherKernels {
    private NoiseOtherKernels() {}

    private static double mod(double x, double divisor) {
        return x - Math.floor(x / divisor) * divisor;
    }

    private static double permute(double x, double addition) {
        return mod((34 * x + addition) * x, 289);
    }

    private static double signedHash(int dim, double x, double y, double z) {
        double h = permute(mod(x, 289), 1);
        h = permute(h + mod(y, 289), 1);
        if (dim == 3) h = permute(h + mod(z, 289), 1);
        return 2 * (h / 288) - 1;
    }

    private static double cubic(double a, double b, double c, double d, double t) {
        double p = (d - c) - (a - b);
        return t * t * t * p + t * t * ((a - b) - p) + t * (c - a) + b;
    }

    private static double cubicRow(int dim, double ix, double iy, double iz, double tx) {
        return cubic(
                signedHash(dim, ix - 1, iy, iz),
                signedHash(dim, ix, iy, iz),
                signedHash(dim, ix + 1, iy, iz),
                signedHash(dim, ix + 2, iy, iz),
                tx);
    }

    private static double cubicPlane(
            int dim, double ix, double iy, double iz, double tx, double ty) {
        return cubic(
                cubicRow(dim, ix, iy - 1, iz, tx),
                cubicRow(dim, ix, iy, iz, tx),
                cubicRow(dim, ix, iy + 1, iz, tx),
                cubicRow(dim, ix, iy + 2, iz, tx),
                ty);
    }

    static double valueCubic(int dim, double x, double y, double z) {
        double ix = Math.floor(x), iy = Math.floor(y), iz = Math.floor(z);
        double tx = x - ix, ty = y - iy, tz = z - iz;
        if (dim == 2) return cubicPlane(dim, ix, iy, 0, tx, ty) / 2.25;
        return cubic(
                        cubicPlane(dim, ix, iy, iz - 1, tx, ty),
                        cubicPlane(dim, ix, iy, iz, tx, ty),
                        cubicPlane(dim, ix, iy, iz + 1, tx, ty),
                        cubicPlane(dim, ix, iy, iz + 2, tx, ty),
                        tz)
                / 3.375;
    }

    /** 依次遍历 x、y、z 轴的相邻格点；距离相等时保留先出现的单元。 */
    static double cellular(int dim, double x, double y, double z, double jitter, Vector3d out) {
        double ix = mod(Math.floor(x), 289),
                iy = mod(Math.floor(y), 289),
                iz = mod(Math.floor(z), 289);
        double fx = x - Math.floor(x) - 0.5,
                fy = y - Math.floor(y) - 0.5,
                fz = z - Math.floor(z) - 0.5;
        jitter = Math.min(Math.max(jitter, 0), 1);
        double nearest = Double.POSITIVE_INFINITY, second = 1e10, cell = 0;
        boolean firstCandidate = true;
        for (int cx = -1; cx <= 1; cx++) {
            double hx = permute(ix + cx, 10);
            for (int cy = -1; cy <= 1; cy++) {
                double hxy = permute(hx + iy + cy, 10);
                for (int cz = dim == 2 ? 0 : -1; cz <= (dim == 2 ? 0 : 1); cz++) {
                    double h = dim == 2 ? hxy : permute(hxy + iz + cz, 10);
                    double k = 0.142857142857, ko = 0.428571428571;
                    double hk = h * k;
                    double ox = hk - Math.floor(hk) - ko;
                    double oy = mod(Math.floor(hk), 7) * k - ko;
                    double oz =
                            dim == 2
                                    ? 0
                                    : Math.floor(h * 0.020408163265306) * 0.166666666667
                                            - 0.416666666667;
                    double dx = fx - cx + jitter * ox, dy = fy - cy + jitter * oy;
                    double dz = dim == 2 ? 0 : fz - cz + jitter * oz;
                    double distance = dx * dx + dy * dy + dz * dz;
                    if (firstCandidate) {
                        nearest = distance;
                        cell = h / 288;
                        firstCandidate = false;
                        continue;
                    }
                    // 合并最近两个距离；距离相等时保留先出现的单元值。
                    if (distance < nearest) cell = h / 288;
                    second = Math.min(second, Math.max(nearest, distance));
                    nearest = Math.min(nearest, distance);
                }
            }
        }
        double f1 = Math.sqrt(Math.max(nearest, 0));
        if (out != null) {
            double f2 = Math.sqrt(Math.max(second, 0));
            out.set(f2, f2 - f1, cell);
        }
        return f1;
    }

    private static final class Scratch {
        final Vector3d corner = new Vector3d();
        final Vector3d half = new Vector3d();
    }

    private static final ThreadLocal<Scratch> SCRATCH = ThreadLocal.withInitial(Scratch::new);

    private static double osPermute(double t) {
        return t * (t * 34 + 133);
    }

    /** OpenSimplex2S 单角：48 方向梯度与 a^4 紧支撑核。 */
    private static double osCorner(
            double x, double y, double z, double vx, double vy, double vz, Vector3d out) {
        double h = osPermute(mod(vx, 289));
        h = osPermute(mod(h + vy, 289));
        h = mod(osPermute(mod(h + vz, 289)), 48);
        double cx = mod(Math.floor(h), 2) * 2 - 1;
        double cy = mod(Math.floor(h / 2), 2) * 2 - 1;
        double cz = mod(Math.floor(h / 4), 2) * 2 - 1;
        double index = Math.floor(h / 16);
        double ux = cx * (Math.abs(index) >= 0.5 ? 1 : 0);
        double uy = cy * (Math.abs(index - 1) >= 0.5 ? 1 : 0);
        double uz = cz * (Math.abs(index - 2) >= 0.5 ? 1 : 0);
        double kind = mod(Math.floor(h / 8), 2);
        double rx = cx * (1 - kind) + (ux + (cy * uz - cz * uy)) * kind;
        double ry = cy * (1 - kind) + (uy + (cz * ux - cx * uz)) * kind;
        double rz = cz * (1 - kind) + (uz + (cx * uy - cy * ux)) * kind;
        double factor = 1 - 0.042942436724648037 * kind;
        double gx = ((ux * 1.22474487139 + rx) * factor) * 3.5946317686139184;
        double gy = ((uy * 1.22474487139 + ry) * factor) * 3.5946317686139184;
        double gz = ((uz * 1.22474487139 + rz) * factor) * 3.5946317686139184;
        double dx = x - vx, dy = y - vy, dz = z - vz;
        double a = Math.max(0.75 - (dx * dx + dy * dy + dz * dz), 0);
        double aa = a * a, a4 = aa * aa;
        double e = dx * gx + dy * gy + dz * gz;
        if (out != null) {
            double derivative = 8 * aa * a * e;
            out.set(
                    gx * a4 - dx * derivative,
                    gy * a4 - dy * derivative,
                    gz * a4 - dz * derivative);
        }
        return a4 * e;
    }

    /** 半晶格四角按 (v1+v2)+(v3+v4) 累加。 */
    private static double osHalf(double x, double y, double z, Vector3d out, Vector3d corner) {
        double bx = Math.floor(x), by = Math.floor(y), bz = Math.floor(z);
        double fx = x - bx, fy = y - by, fz = z - bz;
        double s = Math.floor((fx + fy + fz + 2.5) * 0.25);
        double v1 = osCorner(x, y, z, bx + s, by + s, bz + s, corner);
        double g1x = corner == null ? 0 : corner.x,
                g1y = corner == null ? 0 : corner.y,
                g1z = corner == null ? 0 : corner.z;
        s = Math.floor((-fx + fy + fz) * 0.25 + 0.875);
        double v2 = osCorner(x, y, z, bx + 1 - s, by + s, bz + s, corner);
        double g12x = corner == null ? 0 : g1x + corner.x,
                g12y = corner == null ? 0 : g1y + corner.y,
                g12z = corner == null ? 0 : g1z + corner.z;
        s = Math.floor((fx - fy + fz) * 0.25 + 0.875);
        double v3 = osCorner(x, y, z, bx + s, by + 1 - s, bz + s, corner);
        double g3x = corner == null ? 0 : corner.x,
                g3y = corner == null ? 0 : corner.y,
                g3z = corner == null ? 0 : corner.z;
        s = Math.floor((fx + fy - fz) * 0.25 + 0.875);
        double v4 = osCorner(x, y, z, bx + s, by + s, bz + 1 - s, corner);
        if (out != null)
            out.set(g12x + (g3x + corner.x), g12y + (g3y + corner.y), g12z + (g3z + corner.z));
        return (v1 + v2) + (v3 + v4);
    }

    static double openSimplex2S(double x, double y, double z, Vector3d out) {
        double projection = x * (2.0 / 3) + y * (2.0 / 3) + z * (2.0 / 3);
        double rx = projection - x, ry = projection - y, rz = projection - z;
        if (out == null)
            return osHalf(rx, ry, rz, null, null)
                    + osHalf(rx + 144.5, ry + 144.5, rz + 144.5, null, null);
        Scratch scratch = SCRATCH.get();
        double a = osHalf(rx, ry, rz, out, scratch.corner);
        double b = osHalf(rx + 144.5, ry + 144.5, rz + 144.5, scratch.half, scratch.corner);
        out.add(scratch.half);
        projection = out.x * (2.0 / 3) + out.y * (2.0 / 3) + out.z * (2.0 / 3);
        out.set(projection - out.x, projection - out.y, projection - out.z);
        return a + b;
    }
}
