package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.internal;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.field.ScalarField;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.field.VectorField;

import org.joml.Vector3d;
import org.joml.Vector3dc;

/** 工具内部共享的区间插值、平滑布尔运算和场采样函数。 */
public final class ToolMath {
    public static final double EPS = 1e-6;

    private ToolMath() {}

    public static double clamp(double x) {
        return clamp(x, 0, 1);
    }

    public static double clamp(double x, double lo, double hi) {
        return Math.min(Math.max(x, lo), hi);
    }

    public static double safe(double x) {
        return Math.max(Math.abs(x), EPS);
    }

    public static double smooth(double lo, double hi, double x) {
        double t = clamp((x - lo) / Math.max(hi - lo, 1e-8));
        return t * t * (3 - 2 * t);
    }

    public static double smoother(double t) {
        return t * t * t * (t * (t * 6 - 15) + 10);
    }

    public static double threshold(double x, double center, double width) {
        double w = Math.abs(width);
        return w < EPS ? (x >= center ? 1 : 0) : smooth(center - w, center + w, x);
    }

    public static double band(double x, double a, double b, double feather) {
        double lo = Math.min(a, b), hi = Math.max(a, b), w = Math.abs(feather);
        return w < EPS
                ? (x >= lo && x <= hi ? 1 : 0)
                : threshold(x, lo, w) * (1 - threshold(x, hi, w));
    }

    public static double smin(double a, double b, double k) {
        k = Math.max(k, 0);
        double h = Math.max(k - Math.abs(a - b), 0) / Math.max(k, EPS);
        return Math.min(a, b) - h * h * k * .25;
    }

    public static double smax(double a, double b, double k) {
        return -smin(-a, -b, k);
    }

    public static double length(double x, double y, double z) {
        return Math.sqrt(x * x + y * y + z * z);
    }

    public static Vector3d normal(Vector3dc v, Vector3dc fallback, Vector3d dest) {
        double len = length(v.x(), v.y(), v.z());
        return len < EPS ? dest.set(fallback) : dest.set(v).div(len);
    }

    public static double scalar(ScalarField f, double x, double y, double z) {
        return f == null ? 0 : f.sample(x, y, z);
    }

    public static Vector3d vector(VectorField f, double x, double y, double z, Vector3d dest) {
        return f == null ? dest.zero() : f.sample(x, y, z, dest);
    }

    public static double partial(ScalarField f, double x, double y, double z, double h, int axis) {
        double dx = axis == 0 ? h : 0, dy = axis == 1 ? h : 0, dz = axis == 2 ? h : 0;
        return (scalar(f, x + dx, y + dy, z + dz) - scalar(f, x - dx, y - dy, z - dz)) / (2 * h);
    }
}
