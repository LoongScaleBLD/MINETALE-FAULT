package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.terrain;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.internal.ToolMath;

import org.joml.Vector3dc;

/** 水平陨石坑剖面。根据 XZ 径向距离组合凹坑与环形隆起，返回高度偏移及覆盖权重。 */
public final class CraterProfile2D {
    private CraterProfile2D() {}

    public record Result(double height, float footprint) {}

    /** 参数示例：center=(0,0,0)，radius=1，depth=0.25，rimHeight=0.1，rimWidth=0.12；rimWidth 相对于半径。 */
    public static Result evaluate(
            Vector3dc position,
            Vector3dc center,
            double radius,
            double depth,
            double rimHeight,
            float rimWidth) {
        double x = position.x() - center.x(),
                z = position.z() - center.z(),
                d = Math.sqrt(x * x + z * z) / ToolMath.safe(radius),
                w = ToolMath.safe(rimWidth);
        double bowl = Math.max(1 - d * d, 0),
                r = (d - 1) / w,
                footprint = 1 - ToolMath.smooth(1 + 2 * w, 1 + 3 * w, d);
        return new Result(
                (-Math.max(depth, 0) * bowl * bowl + Math.max(rimHeight, 0) * Math.exp(-r * r))
                        * footprint,
                (float) footprint);
    }
}
