package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.terrain;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.internal.ToolMath;

import org.joml.Vector3dc;

/** 坡度角与遮罩。根据法线和上方向计算弧度坡角，再按角度区间生成权重；零 up 使用 Y 轴。 */
public final class SlopeMask {
    private SlopeMask() {}

    public record Result(float mask, double slopeAngle) {}

    /** 参数示例：normal/up=(0,1,0)，minAngle=0，maxAngle=π/4，feather=π/36；角度均为弧度。 */
    public static Result evaluate(
            Vector3dc normal, Vector3dc up, double minAngle, double maxAngle, double feather) {
        double ul = ToolMath.length(up.x(), up.y(), up.z()),
                ux = ul < ToolMath.EPS ? 0 : up.x() / ul,
                uy = ul < ToolMath.EPS ? 1 : up.y() / ul,
                uz = ul < ToolMath.EPS ? 0 : up.z() / ul;
        double nl = ToolMath.length(normal.x(), normal.y(), normal.z());
        double dot =
                nl < ToolMath.EPS ? 1 : (normal.x() * ux + normal.y() * uy + normal.z() * uz) / nl;
        double angle = Math.acos(ToolMath.clamp(dot, -1, 1));
        return new Result((float) ToolMath.band(angle, minAngle, maxAngle, feather), angle);
    }
}
