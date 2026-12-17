package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.differential;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.field.ScalarField;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.internal.ToolMath;

import org.joml.Vector3dc;

/** 三维纤维遮罩。使用十九个 XYZ 样本的 Hessian 特征值提取管状脊，返回 0..1 响应。 */
public final class Fiber3D {
    private Fiber3D() {}

    /**
     * 参数示例：step=1 输入坐标单位，gain=10，dark=false；step 应匹配目标纤维宽度，gain 为非负响应倍率；dark=true 提取暗纤维，false
     * 提取亮纤维。
     */
    public static float evaluate(
            Vector3dc position, ScalarField field, double step, float gain, boolean dark) {
        double h = Math.max(Math.abs(step), .0001),
                x = position.x(),
                y = position.y(),
                z = position.z(),
                polarity = dark ? -1 : 1;
        double center = ToolMath.scalar(field, x, y, z);
        double xx =
                (ToolMath.scalar(field, x + h, y, z)
                                + ToolMath.scalar(field, x - h, y, z)
                                - 2 * center)
                        * polarity;
        double yy =
                (ToolMath.scalar(field, x, y + h, z)
                                + ToolMath.scalar(field, x, y - h, z)
                                - 2 * center)
                        * polarity;
        double zz =
                (ToolMath.scalar(field, x, y, z + h)
                                + ToolMath.scalar(field, x, y, z - h)
                                - 2 * center)
                        * polarity;
        double xy =
                (ToolMath.scalar(field, x + h, y + h, z)
                                - ToolMath.scalar(field, x + h, y - h, z)
                                - ToolMath.scalar(field, x - h, y + h, z)
                                + ToolMath.scalar(field, x - h, y - h, z))
                        * .25
                        * polarity;
        double xz =
                (ToolMath.scalar(field, x + h, y, z + h)
                                - ToolMath.scalar(field, x + h, y, z - h)
                                - ToolMath.scalar(field, x - h, y, z + h)
                                + ToolMath.scalar(field, x - h, y, z - h))
                        * .25
                        * polarity;
        double yz =
                (ToolMath.scalar(field, x, y + h, z + h)
                                - ToolMath.scalar(field, x, y + h, z - h)
                                - ToolMath.scalar(field, x, y - h, z + h)
                                + ToolMath.scalar(field, x, y - h, z - h))
                        * .25
                        * polarity;
        double q = (xx + yy + zz) / 3, dx = xx - q, dy = yy - q, dz = zz - q;
        double radius =
                Math.sqrt((dx * dx + dy * dy + dz * dz + 2 * (xy * xy + xz * xz + yz * yz)) / 6);
        double inv = 1 / Math.max(radius, 1e-8),
                u = dx * inv,
                v = dy * inv,
                w = dz * inv,
                e = xy * inv,
                f = xz * inv,
                k = yz * inv;
        double det = u * v * w + 2 * e * f * k - u * k * k - v * f * f - w * e * e,
                phi = Math.acos(ToolMath.clamp(det * .5, -1, 1)) / 3;
        double c = q + 2 * radius * Math.cos(phi),
                a = q + 2 * radius * Math.cos(phi + 2 * Math.PI / 3),
                b = 3 * q - a - c;
        double response = Math.max(-b - Math.abs(c), 0) * ToolMath.clamp((-b) / Math.max(-a, 1e-8));
        return (float) ToolMath.clamp(response * Math.max(gain, 0));
    }
}
