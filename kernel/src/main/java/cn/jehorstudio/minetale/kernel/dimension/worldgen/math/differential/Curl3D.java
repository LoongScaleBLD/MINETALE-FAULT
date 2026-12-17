package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.differential;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.field.VectorField;
import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.internal.ToolMath;

import org.joml.Vector3d;
import org.joml.Vector3dc;

/** 三维向量势旋度。通过六次向量场中心差分计算旋度，再乘以 strength 写入 dest。 */
public final class Curl3D {
    private Curl3D() {}

    /** 参数示例：step=0.01 世界坐标单位，strength=1；空间变化的 strength 会改变无散性质。 */
    public static Vector3d evaluate(
            Vector3dc position, VectorField field, double step, float strength, Vector3d dest) {
        double h = Math.max(Math.abs(step), .0001),
                x = position.x(),
                y = position.y(),
                z = position.z();
        Vector3d v = ToolMath.vector(field, x + h, y, z, dest);
        double xY = v.y, xZ = v.z;
        v = ToolMath.vector(field, x - h, y, z, dest);
        double dxY = (xY - v.y) / (2 * h), dxZ = (xZ - v.z) / (2 * h);
        v = ToolMath.vector(field, x, y + h, z, dest);
        double yX = v.x, yZ = v.z;
        v = ToolMath.vector(field, x, y - h, z, dest);
        double dyX = (yX - v.x) / (2 * h), dyZ = (yZ - v.z) / (2 * h);
        v = ToolMath.vector(field, x, y, z + h, dest);
        double zX = v.x, zY = v.y;
        v = ToolMath.vector(field, x, y, z - h, dest);
        double dzX = (zX - v.x) / (2 * h), dzY = (zY - v.y) / (2 * h);
        return dest.set((dyZ - dzY) * strength, (dzX - dxZ) * strength, (dxY - dyX) * strength);
    }
}
