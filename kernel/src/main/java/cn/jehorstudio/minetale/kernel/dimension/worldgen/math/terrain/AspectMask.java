package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.terrain;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.internal.ToolMath;

import org.joml.Vector3dc;

/** 坡面朝向遮罩。比较法线和目标方向在水平面上的投影，返回点积对齐度及阈值权重；零 up 使用 Y 轴。 */
public final class AspectMask {
    private AspectMask() {}

    public record Result(float mask, float alignment) {}

    /** 参数示例：normal/up=(0,1,0)，direction=(1,0,0)，threshold=0.5，feather=0.1；阈值和羽化作用于点积值域。 */
    public static Result evaluate(
            Vector3dc normal, Vector3dc up, Vector3dc direction, float threshold, float feather) {
        double ul = ToolMath.length(up.x(), up.y(), up.z()),
                ux = ul < ToolMath.EPS ? 0 : up.x() / ul,
                uy = ul < ToolMath.EPS ? 1 : up.y() / ul,
                uz = ul < ToolMath.EPS ? 0 : up.z() / ul;
        double nd = normal.x() * ux + normal.y() * uy + normal.z() * uz,
                dd = direction.x() * ux + direction.y() * uy + direction.z() * uz;
        double hx = normal.x() - ux * nd,
                hy = normal.y() - uy * nd,
                hz = normal.z() - uz * nd,
                dx = direction.x() - ux * dd,
                dy = direction.y() - uy * dd,
                dz = direction.z() - uz * dd;
        double hl = ToolMath.length(hx, hy, hz), dl = ToolMath.length(dx, dy, dz);
        if (hl < ToolMath.EPS || dl < ToolMath.EPS) return new Result(0, 0);
        double alignment = ToolMath.clamp((hx * dx + hy * dy + hz * dz) / (hl * dl), -1, 1);
        return new Result(
                (float) ToolMath.threshold(alignment, threshold, feather), (float) alignment);
    }
}
