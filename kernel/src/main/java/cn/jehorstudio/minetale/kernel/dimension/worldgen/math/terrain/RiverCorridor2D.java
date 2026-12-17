package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.terrain;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.internal.ToolMath;

import org.joml.Vector3dc;

/** 水平线段河槽。以 XZ 线段距离生成河槽和河岸遮罩，并返回到线段的距离；重合端点形成圆形区域。 */
public final class RiverCorridor2D {
    private RiverCorridor2D() {}

    public record Result(float channelMask, float bankMask, double distance) {}

    /** 参数示例：segmentA=(-1,0,0)，segmentB=(1,0,0)，width=0.1，bankWidth=0.05；宽度使用世界坐标单位。 */
    public static Result evaluate(
            Vector3dc position,
            Vector3dc segmentA,
            Vector3dc segmentB,
            double width,
            double bankWidth) {
        double x = position.x() - segmentA.x(),
                z = position.z() - segmentA.z(),
                ux = segmentB.x() - segmentA.x(),
                uz = segmentB.z() - segmentA.z();
        double t = ToolMath.clamp((x * ux + z * uz) / Math.max(ux * ux + uz * uz, 1e-12)),
                dx = x - t * ux,
                dz = z - t * uz,
                d = Math.sqrt(dx * dx + dz * dz);
        width = Math.max(width, 0);
        bankWidth = Math.max(bankWidth, 0);
        double safeBank = Math.max(bankWidth, ToolMath.EPS);
        double channel =
                bankWidth < ToolMath.EPS
                        ? (d < width ? 1 : 0)
                        : 1 - ToolMath.smooth(width, width + safeBank, d);
        double bank =
                bankWidth < ToolMath.EPS
                        ? 0
                        : ToolMath.smooth(
                                        Math.max(width - safeBank, 0),
                                        Math.max(width, ToolMath.EPS),
                                        d)
                                * channel;
        return new Result((float) channel, (float) bank, d);
    }
}
