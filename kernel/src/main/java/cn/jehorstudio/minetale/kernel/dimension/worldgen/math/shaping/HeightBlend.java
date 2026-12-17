package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.shaping;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.internal.ToolMath;

/** 双高度层混合。根据高度差及 control 生成权重，返回混合高度和 B 层权重。 */
public final class HeightBlend {
    private HeightBlend() {}

    public record Result(double height, float blendMask) {}

    /** 参数示例：heightA=0，heightB=1，control=0，blendWidth=0.1；正 control 偏向 B。 */
    public static Result evaluate(
            double heightA, double heightB, double control, double blendWidth) {
        double w = ToolMath.threshold(heightB - heightA + control, 0, blendWidth);
        return new Result(heightA * (1 - w) + heightB * w, (float) w);
    }
}
