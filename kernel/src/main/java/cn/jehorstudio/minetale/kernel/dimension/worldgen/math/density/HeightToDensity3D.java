package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.density;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.internal.ToolMath;

import org.joml.Vector3dc;

/** 高度转体密度。计算当前位置 Y 与地表高度之差并缩放，地表以下为负，地表以上为正。 */
public final class HeightToDensity3D {
    private HeightToDensity3D() {}

    /** 参数示例：height=0，verticalScale=1；height 与 Position.y 使用相同单位。 */
    public static double evaluate(Vector3dc position, double height, double verticalScale) {
        return (position.y() - height) * Math.max(verticalScale, ToolMath.EPS);
    }
}
