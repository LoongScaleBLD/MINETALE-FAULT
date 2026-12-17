package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.terrain;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.internal.ToolMath;

import org.joml.Vector3dc;

/** 水平椭圆岛屿遮罩。以 X、Z 半径归一化位置距离，按岸宽和幂指数生成 0..1 衰减。 */
public final class IslandFalloff2D {
    private IslandFalloff2D() {}

    /** 参数示例：center=(0,0,0)，radiusX/radiusZ=1，shoreWidth=0.2，exponent=1；岸宽是归一化半径比例。 */
    public static float evaluate(
            Vector3dc position,
            Vector3dc center,
            double radiusX,
            double radiusZ,
            float shoreWidth,
            float exponent) {
        double x = (position.x() - center.x()) / ToolMath.safe(radiusX),
                z = (position.z() - center.z()) / ToolMath.safe(radiusZ),
                d = Math.sqrt(x * x + z * z),
                w = ToolMath.clamp(shoreWidth);
        double m = w < ToolMath.EPS ? (d < 1 ? 1 : 0) : 1 - ToolMath.smooth(1 - w, 1, d);
        return (float) Math.pow(m, Math.max(exponent, ToolMath.EPS));
    }
}
