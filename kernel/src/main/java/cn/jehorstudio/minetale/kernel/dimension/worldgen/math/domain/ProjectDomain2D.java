package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.domain;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.internal.ToolMath;

import org.joml.Vector3d;
import org.joml.Vector3dc;

/** 平面投影。plane 取整限制至 0..2，分别选择 XZ、XY、YZ，并将二维结果写入 dest 的 XZ 分量。 */
public final class ProjectDomain2D {
    private ProjectDomain2D() {}

    /** plane=0 选择 XZ，1 选择 XY，2 选择 YZ；offset 为投影原点，scale.x/z 缩放结果两轴，返回 (u,0,v)。 */
    public static Vector3d evaluate(
            Vector3dc position, float plane, Vector3dc offset, Vector3dc scale, Vector3d dest) {
        int i = (int) ToolMath.clamp(Math.floor(plane), 0, 2);
        double x = position.x() - offset.x(),
                y = position.y() - offset.y(),
                z = position.z() - offset.z();
        return dest.set((i == 2 ? y : x) * scale.x(), 0, (i == 1 ? y : z) * scale.z());
    }
}
