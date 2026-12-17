package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.shaping;

import cn.jehorstudio.minetale.kernel.dimension.worldgen.math.internal.ToolMath;

/** 山脊信号塑形。在有符号输入的零等值线处形成峰值，使用 offset 控制幅度、sharpness 控制尖锐度。 */
public final class RidgeShape {
    private RidgeShape() {}

    /** 参数示例：signedValue=0，offset=1，sharpness=2；sharpness 为幂指数。 */
    public static double evaluate(double signedValue, double offset, float sharpness) {
        return Math.pow(
                Math.max(offset - Math.abs(signedValue), 0), Math.max(sharpness, ToolMath.EPS));
    }
}
