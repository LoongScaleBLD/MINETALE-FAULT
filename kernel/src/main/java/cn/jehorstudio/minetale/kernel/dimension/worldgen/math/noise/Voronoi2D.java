package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.noise;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.internal.ToolMath;
import org.joml.Vector3d;
import org.joml.Vector3dc;

public final class Voronoi2D {
    private final double spacing, randomness, shiftX, shiftZ;

    public Voronoi2D(double spacing, long seed, Vector3dc offset, double randomness) {
        this.spacing = spacing;
        this.randomness = ToolMath.clamp(randomness);
        shiftX = offset.x() / spacing + seedOffset(seed, 0);
        shiftZ = offset.z() / spacing + seedOffset(seed, 2);
    }

    public Result sample(Vector3dc position) {
        double x = position.x() / spacing + shiftX;
        double z = position.z() / spacing + shiftZ;
        int ix = (int) Math.floor(x), iz = (int) Math.floor(z);
        double fx = x - ix, fz = z - iz;
        double nearest = Double.POSITIVE_INFINITY, pointX = 0, pointZ = 0;
        int nearestX = ix, nearestZ = iz;
        for (int j = -1; j <= 1; j++) {
            for (int i = -1; i <= 1; i++) {
                int hx = (ix + i) * 1664525 + 1013904223;
                int hz = (iz + j) * 1664525 + 1013904223;
                hx += hz * 1664525;
                hz += hx * 1664525;
                hx ^= hx >> 16;
                hz ^= hz >> 16;
                hx += hz * 1664525;
                hz += hx * 1664525;
                double px = i + unit(hx) * randomness;
                double pz = j + unit(hz) * randomness;
                double dx = px - fx, dz = pz - fz;
                double distance = dx * dx + dz * dz;
                if (distance < nearest) {
                    nearest = distance;
                    pointX = px;
                    pointZ = pz;
                    nearestX = ix + i;
                    nearestZ = iz + j;
                }
            }
        }
        int r = nearestX * 1664525 + 1013904223;
        int g = nearestZ * 1664525 + 1013904223;
        int b = 1013904223;
        r += g * b;
        g += b * r;
        b += r * g;
        r ^= r >> 16;
        g ^= g >> 16;
        b ^= b >> 16;
        r += g * b;
        g += b * r;
        b += r * g;
        return new Result(Math.sqrt(nearest) * spacing,
                new Vector3d(unit(r), unit(g), unit(b)),
                new Vector3d((ix + pointX - shiftX) * spacing, 0,
                        (iz + pointZ - shiftZ) * spacing));
    }

    private static double seedOffset(long seed, int axis) {
        long gamma = 0x9E3779B97F4A7C15L;
        long mixed = seed + gamma * (axis + 2L);
        mixed = (mixed ^ (mixed >>> 30)) * 0xBF58476D1CE4E5B9L;
        mixed = (mixed ^ (mixed >>> 27)) * 0x94D049BB133111EBL;
        mixed ^= mixed >>> 31;
        return (mixed >>> 11) * 0x1.0p-53 * 289;
    }

    private static double unit(int value) {
        return (float) (value & 0x7fffffff) * (1f / 2147483647f);
    }

    public record Result(double distance, Vector3dc color, Vector3dc center) {}
}
