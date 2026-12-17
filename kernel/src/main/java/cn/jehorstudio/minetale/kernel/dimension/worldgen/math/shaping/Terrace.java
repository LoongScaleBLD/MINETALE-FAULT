package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.shaping;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.internal.ToolMath;

/** 台阶高度塑形。按 stepHeight 划分高度，在每级末端按 transition 比例平滑连接。 */
public final class Terrace {
    private Terrace() {}

    /** 参数示例：value=0.5，stepHeight=0.2，offset=0，transition=0.1；transition 是每级末端过渡比例。 */
    public static double evaluate(
            double value, double stepHeight, double offset, float transition) {
        double h = ToolMath.safe(stepHeight),
                q = (value - offset) / h,
                i = Math.floor(q),
                f = q - i,
                t = ToolMath.clamp(transition);
        return offset + h * (i + (t < ToolMath.EPS ? 0 : ToolMath.smooth(1 - t, 1, f)));
    }
}
