package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.sampling;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.field.ScalarField;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.internal.ToolMath;

import org.joml.Vector3dc;

/** 三维周期采样。对八个 XYZ 移位样本作五次平滑混合，返回按逐轴周期重复的场值。 */
public final class SeamlessTile3D {
    private SeamlessTile3D() {}

    /** 参数示例：period=(4,4,4)，单位与输入坐标一致。 */
    public static double evaluate(Vector3dc position, ScalarField field, Vector3dc period) {
        double lx = ToolMath.safe(period.x()),
                ly = ToolMath.safe(period.y()),
                lz = ToolMath.safe(period.z());
        double x = position.x() - Math.floor(position.x() / lx) * lx,
                y = position.y() - Math.floor(position.y() / ly) * ly,
                z = position.z() - Math.floor(position.z() / lz) * lz;
        double wx = ToolMath.smoother(x / lx),
                wy = ToolMath.smoother(y / ly),
                wz = ToolMath.smoother(z / lz);
        double result = 0;
        for (int i = 0; i < 8; i++) {
            int bx = i & 1, by = (i >> 1) & 1, bz = (i >> 2) & 1;
            double weight =
                    (bx == 0 ? 1 - wx : wx) * (by == 0 ? 1 - wy : wy) * (bz == 0 ? 1 - wz : wz);
            result += weight * ToolMath.scalar(field, x - bx * lx, y - by * ly, z - bz * lz);
        }
        return result;
    }
}
