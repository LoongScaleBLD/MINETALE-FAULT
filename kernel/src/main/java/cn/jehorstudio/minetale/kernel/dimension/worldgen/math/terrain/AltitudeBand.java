package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.terrain;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.internal.ToolMath;

/** 海拔区间遮罩。给定高度与两个边界，返回带羽化的 0..1 区间权重，自动排序边界。 */
public final class AltitudeBand {
    private AltitudeBand() {}

    /** 参数示例：height=0.5，minHeight=0.2，maxHeight=0.8，feather=0.1；feather 与高度同单位。 */
    public static float evaluate(
            double height, double minHeight, double maxHeight, double feather) {
        return (float) ToolMath.band(height, minHeight, maxHeight, feather);
    }
}
