package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.shaping;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.internal.ToolMath;

/** 平滑阈值遮罩。返回 0..1 权重，width 指阈值两侧的过渡半宽，接近零时使用硬阈值。 */
public final class SmoothThreshold {
    private SmoothThreshold() {}

    /** 参数示例：value=0.5，threshold=0.5，width=0.1；width 是阈值两侧各自的过渡半宽。 */
    public static float evaluate(double value, double threshold, double width) {
        return (float) ToolMath.threshold(value, threshold, width);
    }
}
