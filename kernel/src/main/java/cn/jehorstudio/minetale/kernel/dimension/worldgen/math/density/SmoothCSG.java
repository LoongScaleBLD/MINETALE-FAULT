package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.density;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.internal.ToolMath;

/** 平滑密度布尔组合。对负内正外的两场返回并集、交集和 A 减 B 的差集，平滑宽度为零时使用硬边界。 */
public final class SmoothCSG {
    private SmoothCSG() {}

    public record Result(double union, double intersection, double difference) {}

    /** 求平滑并集；smoothness 与输入距离同单位。 */
    public static double union(double a, double b, double smoothness) {
        return ToolMath.smin(a, b, smoothness);
    }

    /** 求平滑交集；smoothness 与输入距离同单位。 */
    public static double intersection(double a, double b, double smoothness) {
        return ToolMath.smax(a, b, smoothness);
    }

    /** 求平滑差集 A 减 B；smoothness 与输入距离同单位。 */
    public static double difference(double a, double b, double smoothness) {
        return ToolMath.smax(a, -b, smoothness);
    }

    /** 参数示例：distanceA/distanceB=0，smoothness=0.1；平滑宽度与输入距离使用相同单位。 */
    public static Result evaluate(double distanceA, double distanceB, double smoothness) {
        return new Result(
                union(distanceA, distanceB, smoothness),
                intersection(distanceA, distanceB, smoothness),
                difference(distanceA, distanceB, smoothness));
    }
}
