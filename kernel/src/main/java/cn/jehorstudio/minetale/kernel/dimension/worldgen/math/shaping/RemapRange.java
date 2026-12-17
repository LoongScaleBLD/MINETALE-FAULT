package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.shaping;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.internal.ToolMath;

/** 线性区间映射。将 value 从输入区间转换到输出区间，可用 clamp 限制插值比例至 0..1。 */
public final class RemapRange {
    private RemapRange() {}

    /** 参数示例：value=0.5，源区间及目标区间均为 [0,1]，clamp=true。 */
    public static double evaluate(
            double value,
            double fromMin,
            double fromMax,
            double toMin,
            double toMax,
            boolean clamp) {
        double span = fromMax - fromMin,
                t = Math.abs(span) < ToolMath.EPS ? 0 : (value - fromMin) / span;
        return toMin + (clamp ? ToolMath.clamp(t) : t) * (toMax - toMin);
    }
}
