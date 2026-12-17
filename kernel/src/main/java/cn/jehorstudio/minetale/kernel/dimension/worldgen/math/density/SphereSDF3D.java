package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.density;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.internal.ToolMath;

import org.joml.Vector3dc;

/** 球体有符号距离。返回位置到球面的距离，内部为负，外部为正。 */
public final class SphereSDF3D {
    private SphereSDF3D() {}

    /** 参数示例：center=(0,0,0)，radius=1；半径与坐标使用相同单位。 */
    public static double evaluate(Vector3dc position, Vector3dc center, double radius) {
        return ToolMath.length(
                        position.x() - center.x(),
                        position.y() - center.y(),
                        position.z() - center.z())
                - Math.max(radius, 0);
    }
}
