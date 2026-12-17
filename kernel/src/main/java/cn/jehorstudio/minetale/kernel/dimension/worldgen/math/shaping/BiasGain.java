package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.shaping;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.internal.ToolMath;

/** 信号偏置和对比度调节。输入限制为 0..1，返回经有理偏置和增益变换的值。 */
public final class BiasGain {
    private BiasGain() {}

    private static double bias(double t, double b) {
        return t / ((1 / b - 2) * (1 - t) + 1);
    }

    /** 参数示例：value=0.5，bias=0.5，gain=0.5；bias/gain=0.5 为恒等变换。 */
    public static float evaluate(float value, float bias, float gain) {
        double b = ToolMath.clamp(bias, .0001, .9999),
                g = ToolMath.clamp(gain, .0001, .9999),
                u = bias(ToolMath.clamp(value), b);
        return (float) (u < .5 ? bias(2 * u, 1 - g) * .5 : 1 - bias(2 * (1 - u), 1 - g) * .5);
    }
}
