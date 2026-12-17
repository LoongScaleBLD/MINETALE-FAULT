package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.domain;

import org.joml.Vector3d;
import org.joml.Vector3dc;

/** 水平极坐标映射。将中心相对位置转换为角度圈数和缩放半径，分别写入结果向量的 X、Z 分量。 */
public final class PolarDomain2D {
    private PolarDomain2D() {}

    public record Result(Vector3d polarPosition, double radius, double angle) {}

    /** 参数示例：center=(0,0,0)，angleOffset=0 弧度，radialScale=1；极坐标 X 输出角度圈数。 */
    public static Result evaluate(
            Vector3dc position,
            Vector3dc center,
            double angleOffset,
            double radialScale,
            Vector3d dest) {
        double x = position.x() - center.x(),
                z = position.z() - center.z(),
                radius = Math.sqrt(x * x + z * z),
                angle = Math.atan2(z, x) + angleOffset;
        return new Result(dest.set(angle / (2 * Math.PI), 0, radius * radialScale), radius, angle);
    }
}
