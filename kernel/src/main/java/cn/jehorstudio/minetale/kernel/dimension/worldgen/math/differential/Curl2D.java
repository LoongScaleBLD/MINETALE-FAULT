package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.differential;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.field.ScalarField;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.internal.ToolMath;

import org.joml.Vector3d;
import org.joml.Vector3dc;

/** 水平势场流向。固定 Y=0，返回 strength*(dF/dz,0,-dF/dx)，向量长度保留导数幅度。 */
public final class Curl2D {
    private Curl2D() {}

    /** step 使用坐标单位，内部至少 0.0001；strength 为幅度倍率，返回 (dF/dz,0,-dF/dx) 乘该倍率。 */
    public static Vector3d evaluate(
            Vector3dc position, ScalarField field, double step, float strength, Vector3d dest) {
        double h = Math.max(Math.abs(step), .0001), x = position.x(), z = position.z();
        double dx = ToolMath.partial(field, x, 0, z, h, 0),
                dz = ToolMath.partial(field, x, 0, z, h, 2);
        return dest.set(dz * strength, 0, -dx * strength);
    }
}
