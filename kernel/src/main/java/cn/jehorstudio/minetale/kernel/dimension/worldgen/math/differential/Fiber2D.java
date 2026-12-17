package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.differential;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.field.ScalarField;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.internal.ToolMath;

import org.joml.Vector3dc;

/** 水平纤维遮罩。固定 Y=0，使用九个 XZ 样本的 Hessian 特征值提取线状脊，返回 0..1 响应。 */
public final class Fiber2D {
    private Fiber2D() {}

    /**
     * 参数示例：step=1 输入坐标单位，gain=10，dark=false；step 应匹配目标纤维宽度，gain 为非负响应倍率；dark=true 提取暗纤维，false
     * 提取亮纤维。
     */
    public static float evaluate(
            Vector3dc position, ScalarField field, double step, float gain, boolean dark) {
        double h = Math.max(Math.abs(step), .0001),
                x = position.x(),
                y = 0,
                z = position.z(),
                polarity = dark ? -1 : 1;
        double center = ToolMath.scalar(field, x, y, z);
        double xx =
                (ToolMath.scalar(field, x + h, y, z)
                                + ToolMath.scalar(field, x - h, y, z)
                                - 2 * center)
                        * polarity;
        double zz =
                (ToolMath.scalar(field, x, y, z + h)
                                + ToolMath.scalar(field, x, y, z - h)
                                - 2 * center)
                        * polarity;
        double xz =
                (ToolMath.scalar(field, x + h, y, z + h)
                                - ToolMath.scalar(field, x + h, y, z - h)
                                - ToolMath.scalar(field, x - h, y, z + h)
                                + ToolMath.scalar(field, x - h, y, z - h))
                        * .25
                        * polarity;
        double mid = (xx + zz) * .5,
                d = (xx - zz) * .5,
                radius = Math.sqrt(d * d + xz * xz),
                a = mid - radius,
                b = mid + radius;
        double response = Math.max(-a - Math.abs(b), 0);
        return (float) ToolMath.clamp(response * Math.max(gain, 0));
    }
}
