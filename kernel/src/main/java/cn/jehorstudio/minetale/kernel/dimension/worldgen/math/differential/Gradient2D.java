package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.differential;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.field.ScalarField;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.internal.ToolMath;

import org.joml.Vector3d;
import org.joml.Vector3dc;

/** 水平标量场梯度。固定 Y=0 进行四次 XZ 中心差分，返回梯度、长度以及以场值作为 Y 高度的朝上法线。 */
public final class Gradient2D {
    private Gradient2D() {}

    public record Result(Vector3d gradient, double magnitude, Vector3d heightNormal) {}

    /** 在 XZ 平面求梯度并写入 dest；step 使用坐标单位，建议从 0.01 开始。 */
    public static Vector3d gradient(
            Vector3dc position, ScalarField field, double step, Vector3d dest) {
        double h = Math.max(Math.abs(step), .0001), x = position.x(), z = position.z();
        return dest.set(
                ToolMath.partial(field, x, 0, z, h, 0), 0, ToolMath.partial(field, x, 0, z, h, 2));
    }

    /** step 使用坐标单位，内部至少 0.0001；两个输出目标必须不同，结果包含水平梯度、梯度长度和 Y 向上高度法线。 */
    public static Result evaluate(
            Vector3dc position,
            ScalarField field,
            double step,
            Vector3d gradientDest,
            Vector3d normalDest) {
        if (gradientDest == normalDest) throw new IllegalArgumentException("输出向量必须不同");
        gradient(position, field, step, gradientDest);
        double x = gradientDest.x,
                z = gradientDest.z,
                m = Math.sqrt(x * x + z * z),
                n = Math.sqrt(x * x + z * z + 1);
        return new Result(gradientDest, m, normalDest.set(-x / n, 1 / n, -z / n));
    }
}
