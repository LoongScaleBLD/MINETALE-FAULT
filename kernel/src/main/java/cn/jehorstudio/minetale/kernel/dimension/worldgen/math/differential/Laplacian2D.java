package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.differential;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.field.ScalarField;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.internal.ToolMath;

import org.joml.Vector3dc;

/** 水平标量场拉普拉斯值。固定 Y=0，使用中心与四个 XZ 邻点计算二阶差分。 */
public final class Laplacian2D {
    private Laplacian2D() {}

    /** 参数示例：step=0.01 世界坐标单位；输出单位为标量值单位除以坐标单位平方。 */
    public static double evaluate(Vector3dc position, ScalarField field, double step) {
        double h = Math.max(Math.abs(step), .0001), x = position.x(), z = position.z();
        double sum = -4 * ToolMath.scalar(field, x, 0, z);
        sum += ToolMath.scalar(field, x + h, 0, z);
        sum += ToolMath.scalar(field, x - h, 0, z);
        sum += ToolMath.scalar(field, x, 0, z + h);
        sum += ToolMath.scalar(field, x, 0, z - h);
        return sum / (h * h);
    }
}
