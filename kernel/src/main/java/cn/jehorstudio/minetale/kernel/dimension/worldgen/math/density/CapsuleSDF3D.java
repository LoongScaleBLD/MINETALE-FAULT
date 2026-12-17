package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.density;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.internal.ToolMath;

import org.joml.Vector3dc;

/** 胶囊体有符号距离。以线段 A 到 B 为中心线，返回位置到半径外壳的距离；端点重合时形成球体。 */
public final class CapsuleSDF3D {
    private CapsuleSDF3D() {}

    /** 参数示例：a=(0,-1,0)，b=(0,1,0)，radius=0.3；半径与端点使用相同单位。 */
    public static double evaluate(Vector3dc position, Vector3dc a, Vector3dc b, double radius) {
        double ux = b.x() - a.x(),
                uy = b.y() - a.y(),
                uz = b.z() - a.z(),
                x = position.x() - a.x(),
                y = position.y() - a.y(),
                z = position.z() - a.z();
        double t =
                ToolMath.clamp(
                        (x * ux + y * uy + z * uz) / Math.max(ux * ux + uy * uy + uz * uz, 1e-12));
        return ToolMath.length(x - t * ux, y - t * uy, z - t * uz) - Math.max(radius, 0);
    }
}
