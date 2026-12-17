package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.density;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.internal.ToolMath;

import org.joml.Vector3dc;

/** 轴对齐圆角盒有符号距离。halfSize 表示外包围盒半尺寸，圆角半径限制到最小半尺寸。 */
public final class BoxSDF3D {
    private BoxSDF3D() {}

    /** 参数示例：center=(0,0,0)，halfSize=(1,1,1)，roundness=0；圆角半径限制到最小半尺寸。 */
    public static double evaluate(
            Vector3dc position, Vector3dc center, Vector3dc halfSize, double roundness) {
        double bx = Math.abs(halfSize.x()),
                by = Math.abs(halfSize.y()),
                bz = Math.abs(halfSize.z()),
                r = ToolMath.clamp(roundness, 0, Math.min(bx, Math.min(by, bz)));
        double x = Math.abs(position.x() - center.x()) - (bx - r),
                y = Math.abs(position.y() - center.y()) - (by - r),
                z = Math.abs(position.z() - center.z()) - (bz - r);
        return ToolMath.length(Math.max(x, 0), Math.max(y, 0), Math.max(z, 0))
                + Math.min(Math.max(x, Math.max(y, z)), 0)
                - r;
    }
}
