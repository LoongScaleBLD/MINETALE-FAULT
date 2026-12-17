package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.differential;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.field.ScalarField;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.internal.ToolMath;

import org.joml.Vector3d;
import org.joml.Vector3dc;

/** 三维标量场梯度。通过六次 XYZ 中心差分，返回各轴导数向量及其长度。 */
public final class Gradient3D {
    private Gradient3D() {}

    public record Result(Vector3d gradient, double magnitude) {}

    /** 只求梯度并写入 dest，step 使用坐标单位。 */
    public static Vector3d gradient(
            Vector3dc position, ScalarField field, double step, Vector3d dest) {
        double h = Math.max(Math.abs(step), .0001),
                x = position.x(),
                y = position.y(),
                z = position.z();
        return dest.set(
                ToolMath.partial(field, x, y, z, h, 0),
                ToolMath.partial(field, x, y, z, h, 1),
                ToolMath.partial(field, x, y, z, h, 2));
    }

    /** step 使用坐标单位，内部至少 0.0001；返回梯度向量和梯度长度，向量写入 dest。 */
    public static Result evaluate(
            Vector3dc position, ScalarField field, double step, Vector3d dest) {
        gradient(position, field, step, dest);
        return new Result(dest, dest.length());
    }
}
