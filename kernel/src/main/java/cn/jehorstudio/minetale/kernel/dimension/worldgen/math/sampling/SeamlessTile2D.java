package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.sampling;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.field.ScalarField;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.internal.ToolMath;

import org.joml.Vector3dc;

/** 水平周期采样。固定 Y=0，对四个 XZ 移位样本作五次平滑混合，返回按 period.x/z 重复的场值。 */
public final class SeamlessTile2D {
    private SeamlessTile2D() {}

    /** 参数示例：period=(4,4,4)，单位与输入坐标一致；period.y 忽略。 */
    public static double evaluate(Vector3dc position, ScalarField field, Vector3dc period) {
        double lx = ToolMath.safe(period.x()), lz = ToolMath.safe(period.z());
        double x = position.x() - Math.floor(position.x() / lx) * lx,
                z = position.z() - Math.floor(position.z() / lz) * lz;
        double wx = ToolMath.smoother(x / lx), wz = ToolMath.smoother(z / lz);
        double result = 0;
        for (int i = 0; i < 4; i++) {
            int bx = i & 1, bz = (i >> 1) & 1;
            double weight = (bx == 0 ? 1 - wx : wx) * (bz == 0 ? 1 - wz : wz);
            result += weight * ToolMath.scalar(field, x - bx * lx, 0, z - bz * lz);
        }
        return result;
    }
}
